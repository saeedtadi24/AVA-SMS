package com.example.util

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.BlockedNumberContract
import android.provider.Telephony
import android.telephony.SubscriptionManager
import com.example.data.telephony.DefaultSmsHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class GoogleMessagesMigrationResult(
    val blockedNumbersImported: Int,
    val draftsImported: Int,
    val archivedThreadsImported: Int,
    val defaultSimApplied: Boolean,
    val appliedSwipeDefaults: Boolean
)

/**
 * Detects when the user switches to AVA SMS from Google Messages and migrates all
 * system-shared SMS data and settings accessible to the Default SMS App on Android 8-16:
 * - System-exposed archived threads (Telephony.Threads.ARCHIVED when present on ROM/OS)
 * - Android's shared BlockedNumberContract block list (used by Google Messages)
 * - Unsaved SMS drafts stored in Telephony.Sms.Draft
 * - System default SMS SIM subscription ID
 * - Optional Google Messages-like swipe & privacy defaults
 */
object GoogleMessagesMigrationHelper {

    const val GOOGLE_MESSAGES_PACKAGE = "com.google.android.apps.messaging"

    fun getCurrentDefaultSmsPackage(context: Context): String {
        return runCatching {
            Telephony.Sms.getDefaultSmsPackage(context).orEmpty()
        }.getOrDefault("")
    }

    @Suppress("DEPRECATION")
    fun isGoogleMessagesInstalled(context: Context): Boolean {
        return runCatching {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(GOOGLE_MESSAGES_PACKAGE, PackageManager.PackageInfoFlags.of(0))
            } else {
                pm.getPackageInfo(GOOGLE_MESSAGES_PACKAGE, 0)
            }
            true
        }.getOrDefault(false)
    }

    fun shouldOfferMigration(
        context: Context,
        isDefaultSmsApp: Boolean,
        previousDefaultPackage: String,
        alreadyHandled: Boolean
    ): Boolean {
        if (!isDefaultSmsApp || alreadyHandled) return false
        return previousDefaultPackage.equals(GOOGLE_MESSAGES_PACKAGE, ignoreCase = true) ||
            isGoogleMessagesInstalled(context)
    }

    suspend fun readSystemBlockedNumbers(context: Context): List<String> =
        withContext(Dispatchers.IO) {
            if (!DefaultSmsHelper.isDefaultSmsApp(context)) return@withContext emptyList()
            val results = LinkedHashSet<String>()
            runCatching {
                val projection = arrayOf(
                    BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER,
                    BlockedNumberContract.BlockedNumbers.COLUMN_E164_NUMBER
                )
                context.contentResolver.query(
                    BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                    projection,
                    null,
                    null,
                    null
                )?.use { cursor ->
                    val idxOrig = cursor.getColumnIndex(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER)
                    val idxE164 = cursor.getColumnIndex(BlockedNumberContract.BlockedNumbers.COLUMN_E164_NUMBER)
                    while (cursor.moveToNext()) {
                        val orig = if (idxOrig >= 0) cursor.getString(idxOrig).orEmpty().trim() else ""
                        val e164 = if (idxE164 >= 0) cursor.getString(idxE164).orEmpty().trim() else ""
                        val chosen = orig.ifBlank { e164 }
                        if (chosen.isNotBlank()) results.add(chosen)
                    }
                }
            }
            results.toList()
        }

    suspend fun readSystemDrafts(context: Context): List<Triple<Long, String, String>> =
        withContext(Dispatchers.IO) {
            if (!DefaultSmsHelper.hasReadSmsPermission(context)) return@withContext emptyList()
            val results = mutableListOf<Triple<Long, String, String>>()
            runCatching {
                val projection = arrayOf(
                    Telephony.Sms.THREAD_ID,
                    Telephony.Sms.ADDRESS,
                    Telephony.Sms.BODY
                )
                context.contentResolver.query(
                    Telephony.Sms.Draft.CONTENT_URI,
                    projection,
                    null,
                    null,
                    "${Telephony.Sms.DATE} DESC"
                )?.use { cursor ->
                    val idxThread = cursor.getColumnIndex(Telephony.Sms.THREAD_ID)
                    val idxAddr = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                    val idxBody = cursor.getColumnIndex(Telephony.Sms.BODY)
                    while (cursor.moveToNext()) {
                        val threadId = if (idxThread >= 0) cursor.getLong(idxThread) else -1L
                        val address = if (idxAddr >= 0) cursor.getString(idxAddr).orEmpty().trim() else ""
                        val body = if (idxBody >= 0) cursor.getString(idxBody).orEmpty().trim() else ""
                        if (body.isNotEmpty() && (address.isNotEmpty() || threadId > 0L)) {
                            results.add(Triple(threadId, address, body))
                        }
                    }
                }
            }
            results
        }

    /**
     * Queries `content://mms-sms/conversations?simple=true` for any system-exposed `archived = 1`
     * thread rows and resolves their addresses via `content://mms-sms/canonical-addresses`.
     * Note: Google Messages' private `bugle_db` Archive/Trash flags are sandboxed by Android,
     * so this only returns threads where the OS Telephony provider itself exposes `archived`.
     */
    suspend fun readSystemArchivedThreadAddresses(context: Context): List<Pair<Long, String>> =
        withContext(Dispatchers.IO) {
            if (!DefaultSmsHelper.hasReadSmsPermission(context)) return@withContext emptyList()
            val results = mutableListOf<Pair<Long, String>>()
            val canonicalMap = mutableMapOf<Long, String>()

            runCatching {
                val canonicalUri = android.net.Uri.parse("content://mms-sms/canonical-addresses")
                context.contentResolver.query(
                    canonicalUri,
                    arrayOf("_id", "address"),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex("_id")
                    val addrIdx = cursor.getColumnIndex("address")
                    while (cursor.moveToNext()) {
                        val id = if (idIdx >= 0) cursor.getLong(idIdx) else continue
                        val addr = if (addrIdx >= 0) cursor.getString(addrIdx).orEmpty().trim() else ""
                        if (addr.isNotBlank()) canonicalMap[id] = addr
                    }
                }
            }

            runCatching {
                val convUri = android.net.Uri.parse("content://mms-sms/conversations?simple=true")
                context.contentResolver.query(
                    convUri,
                    null,
                    null,
                    null,
                    null
                )?.use { cursor ->
                    val idxId = cursor.getColumnIndex(Telephony.Threads._ID)
                    val idxArchived = cursor.getColumnIndex(Telephony.Threads.ARCHIVED)
                    val idxRecipientIds = cursor.getColumnIndex(Telephony.Threads.RECIPIENT_IDS)
                    if (idxId < 0 || idxArchived < 0) return@use
                    while (cursor.moveToNext()) {
                        val isArchived = cursor.getInt(idxArchived) == 1
                        if (!isArchived) continue
                        val threadId = cursor.getLong(idxId)
                        val recIdsRaw = if (idxRecipientIds >= 0) cursor.getString(idxRecipientIds).orEmpty() else ""
                        val firstAddr = recIdsRaw
                            .split(" ")
                            .mapNotNull { it.trim().toLongOrNull() }
                            .firstNotNullOfOrNull { canonicalMap[it] }
                            .orEmpty()
                        if (threadId > 0L || firstAddr.isNotBlank()) {
                            results.add(threadId to firstAddr)
                        }
                    }
                }
            }

            results
        }

    fun readSystemDefaultSmsSubscriptionId(): Int {
        return runCatching {
            val subId = SubscriptionManager.getDefaultSmsSubscriptionId()
            if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && subId > 0) subId else -1
        }.getOrDefault(-1)
    }
}
