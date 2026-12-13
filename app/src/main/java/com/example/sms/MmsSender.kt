package com.example.sms

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.FileProvider
import com.example.data.telephony.DefaultSmsHelper
import com.example.data.telephony.SimManagerHelper
import com.example.util.PhoneNumberUtilsExt
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicInteger

data class MmsMediaPart(
    val contentType: String,
    val fileName: String,
    val bytes: ByteArray
)

/**
 * Stages incoming shared images safely in app cache and dispatches standards-compliant
 * OMA MMS 1.2 (m-send-req) messages via Android's [SmsManager.sendMultimediaMessage].
 */
object MmsSender {

    const val ACTION_MMS_SENT = "com.example.ava_sms.ACTION_MMS_SENT"
    const val EXTRA_PDU_FILE_PATH = "extra_pdu_file_path"

    private const val SHARED_MEDIA_DIR = "shared_media"
    private const val MMS_PDU_DIR = "mms_pdu"
    private const val MAX_STAGED_DIMENSION = 1600
    private const val MAX_MMS_IMAGE_DIMENSION = 1024
    private const val MAX_TOTAL_MMS_BYTES = 280 * 1024

    private val requestCodeCounter = AtomicInteger(50_000)

    /**
     * Copies transient shared `content://` image URIs from external apps into internal app cache
     * immediately while the Intent's temporary read permission is active, returning stable
     * FileProvider URIs for preview and sending.
     */
    fun stageSharedImages(context: Context, rawUris: List<Uri>): List<String> {
        if (rawUris.isEmpty()) return emptyList()
        val mediaDir = File(context.cacheDir, SHARED_MEDIA_DIR).apply { mkdirs() }
        pruneOldCacheFiles(mediaDir, maxAgeMs = 12L * 60L * 60L * 1000L)

        val authority = "${context.packageName}.fileprovider"
        val staged = mutableListOf<String>()
        rawUris.take(6).forEachIndexed { index, uri ->
            val savedFile = copyAndNormalizeImage(
                context = context,
                sourceUri = uri,
                outputDir = mediaDir,
                index = index
            )
            if (savedFile != null) {
                val contentUri = runCatching {
                    FileProvider.getUriForFile(context, authority, savedFile)
                }.getOrElse { Uri.fromFile(savedFile) }
                staged.add(contentUri.toString())
            }
        }
        return staged
    }

    fun sendMms(
        context: Context,
        address: String,
        body: String,
        imageUris: List<String>,
        subscriptionId: Int = SubscriptionManager.INVALID_SUBSCRIPTION_ID
    ): Result<Unit> {
        val dialAddress = PhoneNumberUtilsExt.sanitizeForSmsSend(address)
        val cleanBody = body.trim()
        if (cleanBody.isEmpty() && imageUris.isEmpty()) {
            return Result.failure(
                SmsSendException(SmsSendFailureReason.INVALID_RECIPIENT, "Empty message")
            )
        }
        if (!PhoneNumberUtilsExt.isSendableSmsAddress(dialAddress)) {
            return Result.failure(
                SmsSendException(
                    SmsSendFailureReason.INVALID_RECIPIENT,
                    "Invalid or receive-only recipient address"
                )
            )
        }
        if (!DefaultSmsHelper.hasSendSmsPermission(context)) {
            return Result.failure(
                SmsSendException(
                    SmsSendFailureReason.PERMISSION_DENIED,
                    "SEND_SMS permission not granted"
                )
            )
        }

        // If no images remain, delegate cleanly to standard SMS
        if (imageUris.isEmpty()) {
            return SmsSender.sendSms(context, dialAddress, cleanBody, subscriptionId).map { Unit }
        }

        return runCatching {
            val perImageBudget = (MAX_TOTAL_MMS_BYTES / imageUris.size.coerceAtLeast(1))
                .coerceAtLeast(45 * 1024)
            val mediaParts = mutableListOf<MmsMediaPart>()
            imageUris.forEachIndexed { idx, uriStr ->
                val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return@forEachIndexed
                val compressed = compressImageForMms(context, uri, perImageBudget)
                if (compressed != null && compressed.isNotEmpty()) {
                    mediaParts.add(
                        MmsMediaPart(
                            contentType = "image/jpeg",
                            fileName = "image_${idx + 1}.jpg",
                            bytes = compressed
                        )
                    )
                }
            }

            if (mediaParts.isEmpty()) {
                if (cleanBody.isNotEmpty()) {
                    SmsSender.sendSms(context, dialAddress, cleanBody, subscriptionId).getOrThrow()
                    return@runCatching Unit
                }
                throw SmsSendException(
                    SmsSendFailureReason.GENERIC_FAILURE,
                    "Unable to read shared image attachment"
                )
            }

            val pduBytes = buildMmsSendReqPdu(
                recipientAddress = dialAddress,
                textBody = cleanBody,
                imageParts = mediaParts
            )

            val pduDir = File(context.cacheDir, MMS_PDU_DIR).apply { mkdirs() }
            pruneOldCacheFiles(pduDir, maxAgeMs = 2L * 60L * 60L * 1000L)
            val pduFile = File(pduDir, "mms_${System.currentTimeMillis()}_${nextRequestCode()}.pdu")
            FileOutputStream(pduFile).use { out ->
                out.write(pduBytes)
                out.flush()
            }

            val authority = "${context.packageName}.fileprovider"
            val pduContentUri = FileProvider.getUriForFile(context, authority, pduFile)

            val effectiveSubId = resolveEffectiveSubscriptionId(context, subscriptionId)
            val smsManager = resolveSmsManager(context, effectiveSubId)

            val reqCode = nextRequestCode()
            val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val sentIntent = Intent(context, SmsStatusReceiver::class.java).apply {
                action = ACTION_MMS_SENT
                data = Uri.parse("avasms://mms-sent/$reqCode")
                putExtra(EXTRA_PDU_FILE_PATH, pduFile.absolutePath)
            }
            val sentPendingIntent = PendingIntent.getBroadcast(
                context,
                reqCode,
                sentIntent,
                pendingFlags
            )

            smsManager.sendMultimediaMessage(
                context,
                pduContentUri,
                null,
                null,
                sentPendingIntent
            )
        }
    }

    /**
     * Encodes an OMA MMS 1.2 binary `m-send-req` PDU (`application/vnd.wap.multipart.mixed`)
     * containing an optional UTF-8 text part and one or more JPEG image parts.
     */
    internal fun buildMmsSendReqPdu(
        recipientAddress: String,
        textBody: String,
        imageParts: List<MmsMediaPart>,
        transactionId: String = "ava-${System.currentTimeMillis()}"
    ): ByteArray {
        val out = ByteArrayOutputStream()

        // X-Mms-Message-Type (0x8C) = m-send-req (0x80)
        out.write(0x8C)
        out.write(0x80)

        // X-Mms-Transaction-Id (0x98) = Text-string (null-terminated)
        out.write(0x98)
        out.write(transactionId.toByteArray(Charsets.US_ASCII))
        out.write(0x00)

        // X-Mms-MMS-Version (0x8D) = v1.2 (0x92 = 0x80 | 0x12)
        out.write(0x8D)
        out.write(0x92)

        // From (0x89) = Insert-address-token (Length=1, 0x81)
        out.write(0x89)
        out.write(0x01)
        out.write(0x81)

        // To (0x97) = "<address>/TYPE=PLMN\0"
        out.write(0x97)
        val normalizedRecipient = if (recipientAddress.contains("/TYPE=")) {
            recipientAddress
        } else {
            "$recipientAddress/TYPE=PLMN"
        }
        out.write(normalizedRecipient.toByteArray(Charsets.UTF_8))
        out.write(0x00)

        // Content-Type (0x84) = application/vnd.wap.multipart.mixed (0x23 | 0x80 = 0xA3)
        out.write(0x84)
        out.write(0xA3)

        // Build multipart entries
        val hasText = textBody.isNotBlank()
        val totalParts = (if (hasText) 1 else 0) + imageParts.size
        writeUintvar(out, totalParts)

        if (hasText) {
            val textBytes = textBody.toByteArray(Charsets.UTF_8)
            val partHeader = ByteArrayOutputStream().apply {
                // Content-Type: text/plain; charset=utf-8
                // Value-length = 3, well-known text/plain (0x83), charset param (0x81), UTF-8 (0xEA)
                write(0x03)
                write(0x83)
                write(0x81)
                write(0xEA)
                // Content-Location (0x8E) = "text_0.txt\0"
                write(0x8E)
                write("text_0.txt".toByteArray(Charsets.US_ASCII))
                write(0x00)
            }.toByteArray()

            writeUintvar(out, partHeader.size)
            writeUintvar(out, textBytes.size)
            out.write(partHeader)
            out.write(textBytes)
        }

        imageParts.forEach { part ->
            val partHeader = ByteArrayOutputStream().apply {
                // Content-Type: image/jpeg well-known code (0x1E | 0x80 = 0x9E)
                write(0x9E)
                // Content-Location (0x8E) = "<fileName>\0"
                write(0x8E)
                write(part.fileName.toByteArray(Charsets.US_ASCII))
                write(0x00)
            }.toByteArray()

            writeUintvar(out, partHeader.size)
            writeUintvar(out, part.bytes.size)
            out.write(partHeader)
            out.write(part.bytes)
        }

        return out.toByteArray()
    }

    internal fun writeUintvar(out: ByteArrayOutputStream, value: Int) {
        var v = value.coerceAtLeast(0)
        val buffer = ByteArray(5)
        var idx = 0
        buffer[idx++] = (v and 0x7F).toByte()
        v = v ushr 7
        while (v > 0) {
            buffer[idx++] = ((v and 0x7F) or 0x80).toByte()
            v = v ushr 7
        }
        for (i in idx - 1 downTo 0) {
            out.write(buffer[i].toInt() and 0xFF)
        }
    }

    private fun copyAndNormalizeImage(
        context: Context,
        sourceUri: Uri,
        outputDir: File,
        index: Int
    ): File? = runCatching {
        val bitmap = decodeScaledBitmap(context, sourceUri, MAX_STAGED_DIMENSION)
            ?: return@runCatching null
        val target = File(outputDir, "shared_${System.currentTimeMillis()}_$index.jpg")
        try {
            FileOutputStream(target).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
                out.flush()
            }
        } finally {
            bitmap.recycle()
        }
        target.takeIf { it.exists() && it.length() > 0L }
    }.getOrNull()

    private fun compressImageForMms(
        context: Context,
        sourceUri: Uri,
        maxBytes: Int
    ): ByteArray? = runCatching {
        val bitmap = decodeScaledBitmap(context, sourceUri, MAX_MMS_IMAGE_DIMENSION)
            ?: return@runCatching null
        try {
            var current = bitmap
            var quality = 82
            val stream = ByteArrayOutputStream()
            while (true) {
                stream.reset()
                current.compress(Bitmap.CompressFormat.JPEG, quality, stream)
                if (stream.size() <= maxBytes || quality <= 36) {
                    break
                }
                quality -= 12
                if (quality <= 46 && (current.width > 640 || current.height > 640)) {
                    val scale = 0.72f
                    val nextW = (current.width * scale).toInt().coerceAtLeast(240)
                    val nextH = (current.height * scale).toInt().coerceAtLeast(240)
                    val resized = Bitmap.createScaledBitmap(current, nextW, nextH, true)
                    if (current !== bitmap) current.recycle()
                    current = resized
                }
            }
            val result = stream.toByteArray()
            if (current !== bitmap) current.recycle()
            result
        } finally {
            bitmap.recycle()
        }
    }.getOrNull()

    private fun decodeScaledBitmap(
        context: Context,
        uri: Uri,
        maxDimension: Int
    ): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, boundsOpts)
        } ?: return null

        val srcW = boundsOpts.outWidth
        val srcH = boundsOpts.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        var sampleSize = 1
        while ((srcW / sampleSize) > maxDimension || (srcH / sampleSize) > maxDimension) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOpts)
        } ?: return null

        val maxSide = maxOf(decoded.width, decoded.height)
        if (maxSide <= maxDimension) return decoded

        val scale = maxDimension.toFloat() / maxSide.toFloat()
        val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
        val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    private fun pruneOldCacheFiles(dir: File, maxAgeMs: Long) {
        val cutoff = System.currentTimeMillis() - maxAgeMs
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoff) {
                runCatching { file.delete() }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun resolveEffectiveSubscriptionId(context: Context, requestedSubId: Int): Int {
        val activeIds = if (DefaultSmsHelper.hasPhoneStatePermission(context)) {
            runCatching {
                val sm = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE)
                    as? SubscriptionManager
                sm?.activeSubscriptionInfoList
                    ?.sortedBy { it.simSlotIndex }
                    ?.map { it.subscriptionId }
                    ?.filter { SimManagerHelper.isValidSubscriptionId(it) }
                    .orEmpty()
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        if (SimManagerHelper.isValidSubscriptionId(requestedSubId) &&
            (activeIds.isEmpty() || requestedSubId in activeIds)
        ) {
            return requestedSubId
        }
        val defaultSmsSubId = SimManagerHelper.defaultSubscriptionId()
        if (SimManagerHelper.isValidSubscriptionId(defaultSmsSubId) &&
            (activeIds.isEmpty() || defaultSmsSubId in activeIds)
        ) {
            return defaultSmsSubId
        }
        return activeIds.firstOrNull() ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
    }

    @Suppress("DEPRECATION")
    private fun resolveSmsManager(context: Context, subscriptionId: Int): SmsManager {
        val validSub = SimManagerHelper.isValidSubscriptionId(subscriptionId)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val base = context.getSystemService(SmsManager::class.java)
            if (validSub) {
                runCatching { base.createForSubscriptionId(subscriptionId) }.getOrDefault(base)
            } else {
                base
            }
        } else {
            if (validSub) {
                runCatching { SmsManager.getSmsManagerForSubscriptionId(subscriptionId) }
                    .getOrDefault(SmsManager.getDefault())
            } else {
                SmsManager.getDefault()
            }
        }
    }

    private fun nextRequestCode(): Int {
        val next = requestCodeCounter.incrementAndGet()
        if (next > 2_000_000) requestCodeCounter.set(50_000)
        return next
    }
}
