package com.example.sms

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import com.example.data.telephony.DefaultSmsHelper
import com.example.data.telephony.SimManagerHelper
import com.example.util.PhoneNumberUtilsExt
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.concurrent.atomic.AtomicInteger

enum class SmsSendFailureReason {
    PERMISSION_DENIED,
    INVALID_RECIPIENT,
    NO_SERVICE,
    RADIO_OFF,
    LIMIT_EXCEEDED,
    SHORT_CODE_BLOCKED,
    GENERIC_FAILURE
}

data class SmsSendStatusEvent(
    val success: Boolean,
    val failureReason: SmsSendFailureReason? = null,
    val resultCode: Int = 0,
    val errorCode: Int = -1
)

class SmsSendException(
    val reason: SmsSendFailureReason,
    message: String
) : Exception(message)

data class SmsDeliveryStatusPatch(
    val messageUri: String,
    val status: com.example.model.DeliveryStatus
)

object SmsSender {

    const val ACTION_SMS_SENT = "com.example.ava_sms.ACTION_SMS_SENT"
    const val ACTION_SMS_DELIVERED = "com.example.ava_sms.ACTION_SMS_DELIVERED"
    const val EXTRA_MESSAGE_URI = "extra_message_uri"
    const val EXTRA_PART_INDEX = "extra_part_index"
    const val EXTRA_TOTAL_PARTS = "extra_total_parts"

    private val requestCodeCounter = AtomicInteger(1000)

    private val _statusEvents = MutableSharedFlow<SmsSendStatusEvent>(extraBufferCapacity = 16)
    val statusEvents: SharedFlow<SmsSendStatusEvent> = _statusEvents.asSharedFlow()

    private val _deliveryPatches = MutableSharedFlow<SmsDeliveryStatusPatch>(extraBufferCapacity = 32)
    val deliveryPatches: SharedFlow<SmsDeliveryStatusPatch> = _deliveryPatches.asSharedFlow()

    internal fun emitStatusEvent(event: SmsSendStatusEvent) {
        _statusEvents.tryEmit(event)
    }

    internal fun emitDeliveryPatch(patch: SmsDeliveryStatusPatch) {
        _deliveryPatches.tryEmit(patch)
    }

    fun sendSms(
        context: Context,
        address: String,
        body: String,
        subscriptionId: Int = SubscriptionManager.INVALID_SUBSCRIPTION_ID
    ): Result<Uri?> {
        val dialAddress = PhoneNumberUtilsExt.sanitizeForSmsSend(address)
        val cleanBody = body.trim()
        if (cleanBody.isEmpty()) {
            return Result.failure(
                SmsSendException(SmsSendFailureReason.INVALID_RECIPIENT, "Empty message body")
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

        return runCatching {
            val effectiveSubId = resolveEffectiveSubscriptionId(context, subscriptionId)
            val smsManager = resolveSmsManager(context, effectiveSubId)

            // When AVA SMS is the default SMS app, we must record the outgoing SMS in
            // Telephony.Sms ourselves. When another app is default, Android records it automatically.
            var insertedUri: Uri? = null
            if (DefaultSmsHelper.isDefaultSmsApp(context)) {
                insertedUri = insertOutgoingMessage(
                    context = context,
                    address = dialAddress,
                    body = cleanBody,
                    subscriptionId = effectiveSubId
                )
            }

            val rawParts = runCatching { smsManager.divideMessage(cleanBody) }.getOrNull()
            val parts = if (rawParts.isNullOrEmpty()) arrayListOf(cleanBody) else rawParts

            // Android 12+ SmsManager fills extras (errorCode, pdu, format) into sent/delivery
            // PendingIntents; explicit Intent + FLAG_MUTABLE is required so callbacks don't drop.
            val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0

            val digitsCount = dialAddress.count { it in '0'..'9' }
            val requestDeliveryReport = digitsCount >= 7

            val sentIntents = ArrayList<PendingIntent>(parts.size)
            val deliveredIntents = if (requestDeliveryReport) ArrayList<PendingIntent>(parts.size) else null

            parts.indices.forEach { idx ->
                val sentReqCode = nextRequestCode()
                val sentIntent = Intent(context, SmsStatusReceiver::class.java).apply {
                    action = ACTION_SMS_SENT
                    data = Uri.parse("avasms://sms-sent/$sentReqCode")
                    insertedUri?.let { putExtra(EXTRA_MESSAGE_URI, it.toString()) }
                    putExtra(EXTRA_PART_INDEX, idx)
                    putExtra(EXTRA_TOTAL_PARTS, parts.size)
                }
                sentIntents.add(
                    PendingIntent.getBroadcast(context, sentReqCode, sentIntent, pendingFlags)
                )

                if (deliveredIntents != null) {
                    val delivReqCode = nextRequestCode()
                    val deliveredIntent = Intent(context, SmsStatusReceiver::class.java).apply {
                        action = ACTION_SMS_DELIVERED
                        data = Uri.parse("avasms://sms-delivered/$delivReqCode")
                        insertedUri?.let { putExtra(EXTRA_MESSAGE_URI, it.toString()) }
                        putExtra(EXTRA_PART_INDEX, idx)
                        putExtra(EXTRA_TOTAL_PARTS, parts.size)
                    }
                    deliveredIntents.add(
                        PendingIntent.getBroadcast(context, delivReqCode, deliveredIntent, pendingFlags)
                    )
                }
            }

            try {
                dispatchViaSmsManager(
                    smsManager = smsManager,
                    address = dialAddress,
                    body = cleanBody,
                    parts = parts,
                    sentIntents = sentIntents,
                    deliveredIntents = deliveredIntents
                )
            } catch (firstError: Throwable) {
                // Retry once with default SmsManager without delivery reports in case the chosen
                // subscription ID or carrier delivery-report flag caused an immediate rejection.
                val fallbackManager = resolveSmsManager(context, SubscriptionManager.INVALID_SUBSCRIPTION_ID)
                try {
                    dispatchViaSmsManager(
                        smsManager = fallbackManager,
                        address = dialAddress,
                        body = cleanBody,
                        parts = parts,
                        sentIntents = sentIntents,
                        deliveredIntents = null
                    )
                } catch (_: Throwable) {
                    markMessageFailed(context, insertedUri)
                    throw firstError
                }
            }

            insertedUri
        }
    }

    private fun dispatchViaSmsManager(
        smsManager: SmsManager,
        address: String,
        body: String,
        parts: ArrayList<String>,
        sentIntents: ArrayList<PendingIntent>,
        deliveredIntents: ArrayList<PendingIntent>?
    ) {
        if (parts.size > 1) {
            smsManager.sendMultipartTextMessage(
                address,
                null,
                parts,
                sentIntents,
                deliveredIntents
            )
        } else {
            smsManager.sendTextMessage(
                address,
                null,
                body,
                sentIntents.first(),
                deliveredIntents?.firstOrNull()
            )
        }
    }

    private fun insertOutgoingMessage(
        context: Context,
        address: String,
        body: String,
        subscriptionId: Int
    ): Uri? {
        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, System.currentTimeMillis())
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.SEEN, 1)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_OUTBOX)
            put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_PENDING)
            if (SimManagerHelper.isValidSubscriptionId(subscriptionId)) {
                put(Telephony.Sms.SUBSCRIPTION_ID, subscriptionId)
            }
        }
        return runCatching {
            context.contentResolver.insert(Telephony.Sms.Outbox.CONTENT_URI, values)
        }.getOrNull() ?: runCatching {
            context.contentResolver.insert(Telephony.Sms.CONTENT_URI, values)
        }.getOrNull()
    }

    private fun markMessageFailed(context: Context, uri: Uri?) {
        if (uri == null) return
        val values = ContentValues().apply {
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_FAILED)
            put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_FAILED)
        }
        runCatching { context.contentResolver.update(uri, values, null, null) }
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

        if (SimManagerHelper.isValidSubscriptionId(requestedSubId)) {
            if (activeIds.isEmpty() || requestedSubId in activeIds) {
                return requestedSubId
            }
        }

        val defaultSmsSubId = SimManagerHelper.defaultSubscriptionId()
        if (SimManagerHelper.isValidSubscriptionId(defaultSmsSubId)) {
            if (activeIds.isEmpty() || defaultSmsSubId in activeIds) {
                return defaultSmsSubId
            }
        }

        if (activeIds.isNotEmpty()) {
            return activeIds.first()
        }

        return SubscriptionManager.INVALID_SUBSCRIPTION_ID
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
        if (next > 2_000_000) {
            requestCodeCounter.set(1000)
        }
        return next
    }
}
