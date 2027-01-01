package com.example.data.telephony

import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.Telephony
import com.example.model.DeliveryStatus
import com.example.model.DeviceContact
import com.example.model.SmsMessage
import com.example.model.SmsMessageType
import com.example.util.PhoneNumberUtilsExt
import com.example.util.SmsClassifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext

data class RawThreadSummary(
    val threadId: Long,
    val address: String,
    val snippet: String,
    val dateMillis: Long,
    val unreadCount: Int,
    val messageCount: Int,
    val lastSubscriptionId: Int
)

class TelephonySmsDataSource(private val context: Context) {

    fun observeSmsChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }

            override fun onChange(selfChange: Boolean, uri: Uri?) {
                trySend(Unit)
            }
        }
        val registeredSms = runCatching {
            context.contentResolver.registerContentObserver(
                Telephony.Sms.CONTENT_URI,
                true,
                observer
            )
            true
        }.getOrDefault(false)
        val registeredMmsSms = runCatching {
            context.contentResolver.registerContentObserver(
                Telephony.MmsSms.CONTENT_URI,
                true,
                observer
            )
            true
        }.getOrDefault(false)

        awaitClose {
            if (registeredSms || registeredMmsSms) {
                runCatching { context.contentResolver.unregisterContentObserver(observer) }
            }
        }
    }

    suspend fun loadThreadSummaries(
        onEarlyBatch: ((List<RawThreadSummary>) -> Unit)? = null
    ): List<RawThreadSummary> = withContext(Dispatchers.IO) {
        if (!DefaultSmsHelper.hasReadSmsPermission(context)) return@withContext emptyList()

        val projection = arrayOf(
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.READ,
            Telephony.Sms.TYPE,
            Telephony.Sms.SUBSCRIPTION_ID
        )

        val map = LinkedHashMap<Long, MutableThreadAcc>(128)
        var earlyBatchEmitted = false
        var rowsScanned = 0

        runCatching {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                null,
                null,
                "${Telephony.Sms.DATE} DESC"
            )?.use { cursor ->
                val idxThread = cursor.getColumnIndex(Telephony.Sms.THREAD_ID)
                val idxAddr = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                val idxBody = cursor.getColumnIndex(Telephony.Sms.BODY)
                val idxDate = cursor.getColumnIndex(Telephony.Sms.DATE)
                val idxRead = cursor.getColumnIndex(Telephony.Sms.READ)
                val idxType = cursor.getColumnIndex(Telephony.Sms.TYPE)
                val idxSub = cursor.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID)

                while (cursor.moveToNext()) {
                    rowsScanned++
                    val threadId = if (idxThread >= 0) cursor.getLong(idxThread) else -1L
                    val existing = if (threadId > 0L) map[threadId] else null

                    if (existing != null) {
                        existing.messageCount += 1
                        val isRead = if (idxRead >= 0) cursor.getInt(idxRead) != 0 else true
                        if (!isRead) {
                            val type = if (idxType >= 0) cursor.getInt(idxType) else Telephony.Sms.MESSAGE_TYPE_INBOX
                            if (type == Telephony.Sms.MESSAGE_TYPE_INBOX) {
                                existing.unreadCount += 1
                            }
                        }
                        if (existing.address.isBlank() && idxAddr >= 0) {
                            val addr = cursor.getString(idxAddr).orEmpty()
                            if (addr.isNotBlank()) existing.address = addr
                        }
                    } else {
                        val address = if (idxAddr >= 0) cursor.getString(idxAddr).orEmpty() else ""
                        if (threadId <= 0L && address.isBlank()) continue

                        val key = if (threadId > 0L) threadId else address.hashCode().toLong()
                        val byFallbackKey = if (threadId <= 0L) map[key] else null
                        if (byFallbackKey != null) {
                            byFallbackKey.messageCount += 1
                            val isRead = if (idxRead >= 0) cursor.getInt(idxRead) != 0 else true
                            if (!isRead) {
                                val type = if (idxType >= 0) cursor.getInt(idxType) else Telephony.Sms.MESSAGE_TYPE_INBOX
                                if (type == Telephony.Sms.MESSAGE_TYPE_INBOX) {
                                    byFallbackKey.unreadCount += 1
                                }
                            }
                        } else {
                            val body = if (idxBody >= 0) cursor.getString(idxBody).orEmpty() else ""
                            val date = if (idxDate >= 0) cursor.getLong(idxDate) else 0L
                            val isRead = if (idxRead >= 0) cursor.getInt(idxRead) != 0 else true
                            val type = if (idxType >= 0) cursor.getInt(idxType) else Telephony.Sms.MESSAGE_TYPE_INBOX
                            val subId = if (idxSub >= 0) cursor.getInt(idxSub) else -1

                            map[key] = MutableThreadAcc(
                                threadId = key,
                                address = address,
                                snippet = body,
                                dateMillis = date,
                                unreadCount = if (!isRead && type == Telephony.Sms.MESSAGE_TYPE_INBOX) 1 else 0,
                                messageCount = 1,
                                lastSubscriptionId = subId
                            )
                        }
                    }

                    // Emit an instant first screenful of conversations so inbox renders immediately
                    if (!earlyBatchEmitted && onEarlyBatch != null && (map.size >= 35 || rowsScanned >= 250)) {
                        earlyBatchEmitted = true
                        onEarlyBatch(snapshotSummaries(map))
                    }
                }
            }
        }

        snapshotSummaries(map)
    }

    private fun snapshotSummaries(map: LinkedHashMap<Long, MutableThreadAcc>): List<RawThreadSummary> {
        return map.values.map {
            RawThreadSummary(
                threadId = it.threadId,
                address = it.address,
                snippet = it.snippet,
                dateMillis = it.dateMillis,
                unreadCount = it.unreadCount,
                messageCount = it.messageCount,
                lastSubscriptionId = it.lastSubscriptionId
            )
        }
    }

    suspend fun loadMessagesForThread(threadId: Long, fallbackAddress: String? = null): List<SmsMessage> =
        withContext(Dispatchers.IO) {
            if (!DefaultSmsHelper.hasReadSmsPermission(context)) return@withContext emptyList()

            val projection = arrayOf(
                Telephony.Sms._ID,
                Telephony.Sms.THREAD_ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE,
                Telephony.Sms.DATE_SENT,
                Telephony.Sms.READ,
                Telephony.Sms.SEEN,
                Telephony.Sms.TYPE,
                Telephony.Sms.STATUS,
                Telephony.Sms.SUBSCRIPTION_ID,
                Telephony.Sms.SERVICE_CENTER,
                Telephony.Sms.ERROR_CODE,
                Telephony.Sms.PROTOCOL,
                Telephony.Sms.LOCKED
            )

            val messages = LinkedHashMap<Long, SmsMessage>()
            val cleanFallback = fallbackAddress?.trim().orEmpty()
            val targetMatchKey = if (cleanFallback.isNotEmpty()) {
                PhoneNumberUtilsExt.matchKey(cleanFallback)
            } else {
                ""
            }

            fun readCursorIntoMap(selection: String?, selectionArgs: Array<String>?, filterByMatchKey: Boolean) {
                runCatching {
                    context.contentResolver.query(
                        Telephony.Sms.CONTENT_URI,
                        projection,
                        selection,
                        selectionArgs,
                        "${Telephony.Sms.DATE} ASC"
                    )?.use { cursor ->
                        val idxId = cursor.getColumnIndex(Telephony.Sms._ID)
                        val idxThread = cursor.getColumnIndex(Telephony.Sms.THREAD_ID)
                        val idxAddr = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                        val idxBody = cursor.getColumnIndex(Telephony.Sms.BODY)
                        val idxDate = cursor.getColumnIndex(Telephony.Sms.DATE)
                        val idxDateSent = cursor.getColumnIndex(Telephony.Sms.DATE_SENT)
                        val idxRead = cursor.getColumnIndex(Telephony.Sms.READ)
                        val idxSeen = cursor.getColumnIndex(Telephony.Sms.SEEN)
                        val idxType = cursor.getColumnIndex(Telephony.Sms.TYPE)
                        val idxStatus = cursor.getColumnIndex(Telephony.Sms.STATUS)
                        val idxSub = cursor.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID)
                        val idxSmsc = cursor.getColumnIndex(Telephony.Sms.SERVICE_CENTER)
                        val idxErr = cursor.getColumnIndex(Telephony.Sms.ERROR_CODE)
                        val idxProto = cursor.getColumnIndex(Telephony.Sms.PROTOCOL)
                        val idxLocked = cursor.getColumnIndex(Telephony.Sms.LOCKED)

                        while (cursor.moveToNext()) {
                            val addr = if (idxAddr >= 0) cursor.getString(idxAddr).orEmpty() else cleanFallback
                            if (filterByMatchKey && targetMatchKey.isNotEmpty()) {
                                val rowMatchKey = PhoneNumberUtilsExt.matchKey(addr)
                                if (rowMatchKey != targetMatchKey &&
                                    !addr.equals(cleanFallback, ignoreCase = true)
                                ) {
                                    continue
                                }
                            }
                            val id = if (idxId >= 0) cursor.getLong(idxId) else 0L
                            val tId = if (idxThread >= 0) cursor.getLong(idxThread) else threadId
                            val body = if (idxBody >= 0) cursor.getString(idxBody).orEmpty() else ""
                            val date = if (idxDate >= 0) cursor.getLong(idxDate) else 0L
                            val dateSent = if (idxDateSent >= 0) cursor.getLong(idxDateSent) else 0L
                            val isRead = if (idxRead >= 0) cursor.getInt(idxRead) != 0 else true
                            val isSeen = if (idxSeen >= 0) cursor.getInt(idxSeen) != 0 else true
                            val rawType = if (idxType >= 0) cursor.getInt(idxType) else Telephony.Sms.MESSAGE_TYPE_INBOX
                            val rawStatus = if (idxStatus >= 0) cursor.getInt(idxStatus) else Telephony.Sms.STATUS_NONE
                            val subId = if (idxSub >= 0) cursor.getInt(idxSub) else -1
                            val smsc = if (idxSmsc >= 0) cursor.getString(idxSmsc).orEmpty() else ""
                            val errCode = if (idxErr >= 0) cursor.getInt(idxErr) else 0
                            val protocol = if (idxProto >= 0 && !cursor.isNull(idxProto)) cursor.getInt(idxProto) else -1
                            val isLocked = if (idxLocked >= 0) cursor.getInt(idxLocked) != 0 else false

                            val type = mapMessageType(rawType)
                            val deliveryStatus = mapDeliveryStatus(type, rawStatus)
                            val otp = if (type == SmsMessageType.INBOX) SmsClassifier.extractOtp(body) else null

                            messages[id] = SmsMessage(
                                id = id,
                                threadId = tId,
                                address = addr,
                                body = body,
                                dateMillis = date,
                                isRead = isRead,
                                type = type,
                                deliveryStatus = deliveryStatus,
                                subscriptionId = subId,
                                otpCode = otp,
                                dateSentMillis = dateSent,
                                rawStatus = rawStatus,
                                serviceCenter = smsc,
                                errorCode = errCode,
                                isSeen = isSeen,
                                isLocked = isLocked,
                                protocol = protocol
                            )
                        }
                    }
                }
            }

            if (threadId > 0L) {
                readCursorIntoMap(
                    selection = "${Telephony.Sms.THREAD_ID} = ?",
                    selectionArgs = arrayOf(threadId.toString()),
                    filterByMatchKey = false
                )
            }

            if (messages.isEmpty() && cleanFallback.isNotEmpty()) {
                // Fast exact check first
                readCursorIntoMap(
                    selection = "${Telephony.Sms.ADDRESS} = ?",
                    selectionArgs = arrayOf(cleanFallback),
                    filterByMatchKey = false
                )

                // Try common Iranian / E.164 variants when launched from Contacts with +98 / 09 / spaces / dashes
                val digitsOnly = PhoneNumberUtilsExt.toEnglishDigits(cleanFallback).filter { it.isDigit() }
                if (messages.isEmpty() && digitsOnly.isNotEmpty()) {
                    val variants = LinkedHashSet<String>()
                    val normalized = PhoneNumberUtilsExt.normalize(cleanFallback)
                    if (normalized.isNotBlank()) variants.add(normalized)
                    if (digitsOnly.length >= 10) {
                        val last10 = digitsOnly.takeLast(10)
                        variants.add("0$last10")
                        variants.add("+98$last10")
                        variants.add("0098$last10")
                        variants.add("98$last10")
                        variants.add(last10)
                    }
                    variants.remove(cleanFallback)
                    if (variants.isNotEmpty()) {
                        val placeholders = variants.joinToString(",") { "?" }
                        readCursorIntoMap(
                            selection = "${Telephony.Sms.ADDRESS} IN ($placeholders)",
                            selectionArgs = variants.toTypedArray(),
                            filterByMatchKey = false
                        )
                    }

                    // Final fallback for addresses stored with spaces/hyphens/parentheses (e.g., "+98 912-345 6789")
                    if (messages.isEmpty() && digitsOnly.length >= 4) {
                        val tail = digitsOnly.takeLast(4)
                        readCursorIntoMap(
                            selection = "${Telephony.Sms.ADDRESS} LIKE ?",
                            selectionArgs = arrayOf("%$tail"),
                            filterByMatchKey = true
                        )
                    }
                }

                // If we found any message belonging to a real thread, fetch the entire thread history too
                val discoveredThreadIds = messages.values.map { it.threadId }.filter { it > 0L }.distinct()
                if (discoveredThreadIds.isNotEmpty()) {
                    val placeholders = discoveredThreadIds.joinToString(",") { "?" }
                    readCursorIntoMap(
                        selection = "${Telephony.Sms.THREAD_ID} IN ($placeholders)",
                        selectionArgs = discoveredThreadIds.map { it.toString() }.toTypedArray(),
                        filterByMatchKey = false
                    )
                }
            }

            messages.values.sortedBy { it.dateMillis }
        }

    suspend fun loadDeviceContacts(): List<DeviceContact> = withContext(Dispatchers.IO) {
        if (!DefaultSmsHelper.hasContactsPermission(context)) return@withContext emptyList()

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone._ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI
        )

        val result = mutableListOf<DeviceContact>()
        val seenKeys = HashSet<String>()
        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val idxId = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone._ID)
                val idxName = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val idxNum = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val idxPhoto = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)

                while (cursor.moveToNext()) {
                    val number = if (idxNum >= 0) cursor.getString(idxNum).orEmpty().trim() else ""
                    if (number.isBlank()) continue
                    val normalized = PhoneNumberUtilsExt.normalize(number)
                    val matchKey = PhoneNumberUtilsExt.matchKey(number)
                    if (!seenKeys.add(matchKey)) continue

                    val id = if (idxId >= 0) cursor.getLong(idxId) else 0L
                    val name = if (idxName >= 0) cursor.getString(idxName).orEmpty().trim() else number
                    val photo = if (idxPhoto >= 0) cursor.getString(idxPhoto) else null

                    result.add(
                        DeviceContact(
                            id = id,
                            name = name.ifBlank { number },
                            phoneNumber = number,
                            normalizedNumber = normalized,
                            photoUri = photo
                        )
                    )
                }
            }
        }
        result
    }

    suspend fun markThreadAsRead(threadId: Long): Boolean = withContext(Dispatchers.IO) {
        if (threadId <= 0L) return@withContext false
        runCatching {
            val values = ContentValues().apply {
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.SEEN, 1)
            }
            val updated = context.contentResolver.update(
                Telephony.Sms.CONTENT_URI,
                values,
                "${Telephony.Sms.THREAD_ID} = ? AND (${Telephony.Sms.READ} = 0 OR ${Telephony.Sms.SEEN} = 0)",
                arrayOf(threadId.toString())
            )
            updated > 0
        }.getOrDefault(false)
    }

    suspend fun markConversationAsRead(threadId: Long, address: String): Boolean = withContext(Dispatchers.IO) {
        val cleanAddress = address.trim()
        val targetMatchKey = if (cleanAddress.isNotEmpty()) {
            PhoneNumberUtilsExt.matchKey(cleanAddress)
        } else {
            ""
        }
        if (threadId <= 0L && cleanAddress.isEmpty()) return@withContext false

        runCatching {
            val candidateThreadIds = LinkedHashSet<Long>()
            val matchedMessageIds = LinkedHashSet<Long>()
            if (threadId > 0L) {
                candidateThreadIds.add(threadId)
            }

            if (cleanAddress.isNotEmpty()) {
                val resolvedThreadId = runCatching {
                    Telephony.Threads.getOrCreateThreadId(context, cleanAddress)
                }.getOrDefault(-1L)
                if (resolvedThreadId > 0L) {
                    candidateThreadIds.add(resolvedThreadId)
                }

                // Scan unread/unseen SMS rows and match by normalized phone key or exact sender
                context.contentResolver.query(
                    Telephony.Sms.CONTENT_URI,
                    arrayOf(Telephony.Sms._ID, Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS),
                    "${Telephony.Sms.READ} = 0 OR ${Telephony.Sms.SEEN} = 0",
                    null,
                    null
                )?.use { cursor ->
                    val idxId = cursor.getColumnIndex(Telephony.Sms._ID)
                    val idxThread = cursor.getColumnIndex(Telephony.Sms.THREAD_ID)
                    val idxAddr = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                    while (cursor.moveToNext()) {
                        val rowId = if (idxId >= 0) cursor.getLong(idxId) else -1L
                        val rowThread = if (idxThread >= 0) cursor.getLong(idxThread) else -1L
                        val rowAddr = if (idxAddr >= 0) cursor.getString(idxAddr).orEmpty().trim() else ""
                        val addrMatches = rowAddr.equals(cleanAddress, ignoreCase = true) ||
                            (targetMatchKey.isNotEmpty() && PhoneNumberUtilsExt.matchKey(rowAddr) == targetMatchKey)
                        if (addrMatches) {
                            if (rowThread > 0L) candidateThreadIds.add(rowThread)
                            if (rowId > 0L) matchedMessageIds.add(rowId)
                        }
                    }
                }
            }

            val values = ContentValues().apply {
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.SEEN, 1)
            }
            var totalUpdated = 0

            for (tid in candidateThreadIds) {
                totalUpdated += context.contentResolver.update(
                    Telephony.Sms.CONTENT_URI,
                    values,
                    "${Telephony.Sms.THREAD_ID} = ? AND (${Telephony.Sms.READ} = 0 OR ${Telephony.Sms.SEEN} = 0)",
                    arrayOf(tid.toString())
                )
            }

            if (matchedMessageIds.isNotEmpty()) {
                matchedMessageIds.chunked(80).forEach { batch ->
                    val placeholders = batch.joinToString(",") { "?" }
                    val args = batch.map { it.toString() }.toTypedArray()
                    totalUpdated += context.contentResolver.update(
                        Telephony.Sms.CONTENT_URI,
                        values,
                        "${Telephony.Sms._ID} IN ($placeholders)",
                        args
                    )
                }
            }

            totalUpdated > 0
        }.getOrDefault(false)
    }

    suspend fun markThreadAsUnread(threadId: Long): Boolean = withContext(Dispatchers.IO) {
        if (threadId <= 0L) return@withContext false
        runCatching {
            var latestId = -1L
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms._ID),
                "${Telephony.Sms.THREAD_ID} = ?",
                arrayOf(threadId.toString()),
                "${Telephony.Sms.DATE} DESC"
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    latestId = cursor.getLong(0)
                }
            }
            if (latestId <= 0L) return@withContext false
            val values = ContentValues().apply {
                put(Telephony.Sms.READ, 0)
            }
            val updated = context.contentResolver.update(
                Telephony.Sms.CONTENT_URI,
                values,
                "${Telephony.Sms._ID} = ?",
                arrayOf(latestId.toString())
            )
            updated > 0
        }.getOrDefault(false)
    }

    suspend fun deleteThread(threadId: Long): Boolean = withContext(Dispatchers.IO) {
        if (threadId <= 0L || !DefaultSmsHelper.isDefaultSmsApp(context)) return@withContext false
        runCatching {
            val deleted = context.contentResolver.delete(
                Telephony.Sms.CONTENT_URI,
                "${Telephony.Sms.THREAD_ID} = ?",
                arrayOf(threadId.toString())
            )
            deleted > 0
        }.getOrDefault(false)
    }

    suspend fun deleteMessage(messageId: Long): Boolean = withContext(Dispatchers.IO) {
        if (messageId <= 0L || !DefaultSmsHelper.isDefaultSmsApp(context)) return@withContext false
        runCatching {
            val deleted = context.contentResolver.delete(
                Telephony.Sms.CONTENT_URI,
                "${Telephony.Sms._ID} = ?",
                arrayOf(messageId.toString())
            )
            deleted > 0
        }.getOrDefault(false)
    }

    suspend fun deleteMessagesBatch(messageIds: List<Long>): Int = withContext(Dispatchers.IO) {
        if (messageIds.isEmpty() || !DefaultSmsHelper.isDefaultSmsApp(context)) return@withContext 0
        var totalDeleted = 0
        messageIds.chunked(80).forEach { batch ->
            val placeholders = batch.joinToString(",") { "?" }
            val args = batch.map { it.toString() }.toTypedArray()
            val deleted = runCatching {
                context.contentResolver.delete(
                    Telephony.Sms.CONTENT_URI,
                    "${Telephony.Sms._ID} IN ($placeholders)",
                    args
                )
            }.getOrDefault(0)
            totalDeleted += deleted
        }
        totalDeleted
    }

    data class SmsSnapshot(
        val originalMessageId: Long,
        val threadId: Long,
        val address: String,
        val body: String,
        val dateMillis: Long,
        val smsType: Int,
        val subscriptionId: Int
    )

    suspend fun loadSmsSnapshotsByThread(threadId: Long): List<SmsSnapshot> =
        withContext(Dispatchers.IO) {
            if (threadId <= 0L || !DefaultSmsHelper.hasReadSmsPermission(context)) return@withContext emptyList()
            querySmsSnapshots(
                selection = "${Telephony.Sms.THREAD_ID} = ?",
                selectionArgs = arrayOf(threadId.toString())
            )
        }

    suspend fun loadSmsSnapshotById(messageId: Long): SmsSnapshot? =
        withContext(Dispatchers.IO) {
            if (messageId <= 0L || !DefaultSmsHelper.hasReadSmsPermission(context)) return@withContext null
            querySmsSnapshots(
                selection = "${Telephony.Sms._ID} = ?",
                selectionArgs = arrayOf(messageId.toString())
            ).firstOrNull()
        }

    suspend fun loadSmsSnapshotsByIds(messageIds: List<Long>): List<SmsSnapshot> =
        withContext(Dispatchers.IO) {
            if (messageIds.isEmpty() || !DefaultSmsHelper.hasReadSmsPermission(context)) return@withContext emptyList()
            val out = mutableListOf<SmsSnapshot>()
            messageIds.chunked(80).forEach { batch ->
                val placeholders = batch.joinToString(",") { "?" }
                val args = batch.map { it.toString() }.toTypedArray()
                out.addAll(
                    querySmsSnapshots(
                        selection = "${Telephony.Sms._ID} IN ($placeholders)",
                        selectionArgs = args
                    )
                )
            }
            out
        }

    private fun querySmsSnapshots(selection: String, selectionArgs: Array<String>): List<SmsSnapshot> {
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.TYPE,
            Telephony.Sms.SUBSCRIPTION_ID
        )
        val result = mutableListOf<SmsSnapshot>()
        runCatching {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${Telephony.Sms.DATE} ASC"
            )?.use { cursor ->
                val idxId = cursor.getColumnIndex(Telephony.Sms._ID)
                val idxThread = cursor.getColumnIndex(Telephony.Sms.THREAD_ID)
                val idxAddr = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                val idxBody = cursor.getColumnIndex(Telephony.Sms.BODY)
                val idxDate = cursor.getColumnIndex(Telephony.Sms.DATE)
                val idxType = cursor.getColumnIndex(Telephony.Sms.TYPE)
                val idxSub = cursor.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID)
                while (cursor.moveToNext()) {
                    result.add(
                        SmsSnapshot(
                            originalMessageId = if (idxId >= 0) cursor.getLong(idxId) else 0L,
                            threadId = if (idxThread >= 0) cursor.getLong(idxThread) else -1L,
                            address = if (idxAddr >= 0) cursor.getString(idxAddr).orEmpty() else "",
                            body = if (idxBody >= 0) cursor.getString(idxBody).orEmpty() else "",
                            dateMillis = if (idxDate >= 0) cursor.getLong(idxDate) else System.currentTimeMillis(),
                            smsType = if (idxType >= 0) cursor.getInt(idxType) else Telephony.Sms.MESSAGE_TYPE_INBOX,
                            subscriptionId = if (idxSub >= 0) cursor.getInt(idxSub) else -1
                        )
                    )
                }
            }
        }
        return result
    }

    /**
     * Re-inserts a trashed SMS back into Android's Telephony SMS provider so it reappears
     * inside its original conversation across AVA SMS and any other SMS client.
     */
    suspend fun restoreSmsToProvider(
        address: String,
        body: String,
        dateMillis: Long,
        smsType: Int,
        subscriptionId: Int
    ): Pair<Long, Long>? = withContext(Dispatchers.IO) {
        if (!DefaultSmsHelper.isDefaultSmsApp(context)) return@withContext null
        runCatching {
            val resolvedType = when (smsType) {
                Telephony.Sms.MESSAGE_TYPE_SENT,
                Telephony.Sms.MESSAGE_TYPE_DRAFT,
                Telephony.Sms.MESSAGE_TYPE_OUTBOX,
                Telephony.Sms.MESSAGE_TYPE_FAILED,
                Telephony.Sms.MESSAGE_TYPE_QUEUED,
                Telephony.Sms.MESSAGE_TYPE_INBOX -> smsType
                else -> Telephony.Sms.MESSAGE_TYPE_INBOX
            }
            val values = android.content.ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, dateMillis)
                put(Telephony.Sms.DATE_SENT, dateMillis)
                put(Telephony.Sms.TYPE, resolvedType)
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.SEEN, 1)
                if (subscriptionId > 0) {
                    put(Telephony.Sms.SUBSCRIPTION_ID, subscriptionId)
                }
            }
            val insertedUri = context.contentResolver.insert(Telephony.Sms.CONTENT_URI, values)
                ?: return@runCatching null
            val newId = insertedUri.lastPathSegment?.toLongOrNull() ?: return@runCatching null
            var newThreadId = -1L
            context.contentResolver.query(
                insertedUri,
                arrayOf(Telephony.Sms.THREAD_ID),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) newThreadId = c.getLong(0)
            }
            newId to newThreadId
        }.getOrNull()
    }

    suspend fun loadAllMessagesForBackup(): List<SmsMessage> = withContext(Dispatchers.IO) {
        if (!DefaultSmsHelper.hasReadSmsPermission(context)) return@withContext emptyList()
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.DATE_SENT,
            Telephony.Sms.READ,
            Telephony.Sms.TYPE,
            Telephony.Sms.STATUS,
            Telephony.Sms.SUBSCRIPTION_ID,
            Telephony.Sms.SERVICE_CENTER
        )
        val result = ArrayList<SmsMessage>(256)
        runCatching {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                null,
                null,
                "${Telephony.Sms.DATE} ASC"
            )?.use { cursor ->
                val idxId = cursor.getColumnIndex(Telephony.Sms._ID)
                val idxThread = cursor.getColumnIndex(Telephony.Sms.THREAD_ID)
                val idxAddr = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                val idxBody = cursor.getColumnIndex(Telephony.Sms.BODY)
                val idxDate = cursor.getColumnIndex(Telephony.Sms.DATE)
                val idxDateSent = cursor.getColumnIndex(Telephony.Sms.DATE_SENT)
                val idxRead = cursor.getColumnIndex(Telephony.Sms.READ)
                val idxType = cursor.getColumnIndex(Telephony.Sms.TYPE)
                val idxStatus = cursor.getColumnIndex(Telephony.Sms.STATUS)
                val idxSub = cursor.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID)
                val idxSmsc = cursor.getColumnIndex(Telephony.Sms.SERVICE_CENTER)

                while (cursor.moveToNext()) {
                    val id = if (idxId >= 0) cursor.getLong(idxId) else 0L
                    val tId = if (idxThread >= 0) cursor.getLong(idxThread) else -1L
                    val addr = if (idxAddr >= 0) cursor.getString(idxAddr).orEmpty() else ""
                    if (addr.isBlank()) continue
                    val body = if (idxBody >= 0) cursor.getString(idxBody).orEmpty() else ""
                    val date = if (idxDate >= 0) cursor.getLong(idxDate) else 0L
                    val dateSent = if (idxDateSent >= 0) cursor.getLong(idxDateSent) else 0L
                    val isRead = if (idxRead >= 0) cursor.getInt(idxRead) != 0 else true
                    val rawType = if (idxType >= 0) cursor.getInt(idxType) else Telephony.Sms.MESSAGE_TYPE_INBOX
                    val rawStatus = if (idxStatus >= 0) cursor.getInt(idxStatus) else Telephony.Sms.STATUS_NONE
                    val subId = if (idxSub >= 0) cursor.getInt(idxSub) else -1
                    val smsc = if (idxSmsc >= 0) cursor.getString(idxSmsc).orEmpty() else ""
                    val type = mapMessageType(rawType)
                    result.add(
                        SmsMessage(
                            id = id,
                            threadId = tId,
                            address = addr,
                            body = body,
                            dateMillis = date,
                            isRead = isRead,
                            type = type,
                            deliveryStatus = mapDeliveryStatus(type, rawStatus),
                            subscriptionId = subId,
                            dateSentMillis = dateSent,
                            rawStatus = rawStatus,
                            serviceCenter = smsc
                        )
                    )
                }
            }
        }
        result
    }

    suspend fun insertBackupSmsRecord(
        address: String,
        body: String,
        dateMillis: Long,
        dateSentMillis: Long,
        type: SmsMessageType,
        isRead: Boolean,
        deliveryStatus: DeliveryStatus,
        subscriptionId: Int,
        serviceCenter: String
    ): Long? = withContext(Dispatchers.IO) {
        if (!DefaultSmsHelper.isDefaultSmsApp(context)) return@withContext null
        runCatching {
            val rawType = when (type) {
                SmsMessageType.INBOX -> Telephony.Sms.MESSAGE_TYPE_INBOX
                SmsMessageType.SENT -> Telephony.Sms.MESSAGE_TYPE_SENT
                SmsMessageType.OUTBOX -> Telephony.Sms.MESSAGE_TYPE_OUTBOX
                SmsMessageType.FAILED -> Telephony.Sms.MESSAGE_TYPE_FAILED
                SmsMessageType.DRAFT -> Telephony.Sms.MESSAGE_TYPE_DRAFT
                SmsMessageType.QUEUED -> Telephony.Sms.MESSAGE_TYPE_QUEUED
            }
            val rawStatus = when (deliveryStatus) {
                DeliveryStatus.DELIVERED -> Telephony.Sms.STATUS_COMPLETE
                DeliveryStatus.FAILED -> Telephony.Sms.STATUS_FAILED
                DeliveryStatus.PENDING -> Telephony.Sms.STATUS_PENDING
                DeliveryStatus.SENT -> Telephony.Sms.STATUS_PENDING
                DeliveryStatus.NONE -> Telephony.Sms.STATUS_NONE
            }
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, dateMillis)
                put(Telephony.Sms.DATE_SENT, if (dateSentMillis > 0L) dateSentMillis else dateMillis)
                put(Telephony.Sms.TYPE, rawType)
                put(Telephony.Sms.READ, if (isRead) 1 else 0)
                put(Telephony.Sms.SEEN, 1)
                put(Telephony.Sms.STATUS, rawStatus)
                if (subscriptionId > 0) {
                    put(Telephony.Sms.SUBSCRIPTION_ID, subscriptionId)
                }
                if (serviceCenter.isNotBlank()) {
                    put(Telephony.Sms.SERVICE_CENTER, serviceCenter)
                }
            }
            val insertedUri = context.contentResolver.insert(Telephony.Sms.CONTENT_URI, values)
                ?: return@runCatching null
            insertedUri.lastPathSegment?.toLongOrNull()
        }.getOrNull()
    }

    suspend fun loadRecentInboxMessagesForAnalysis(maxCount: Int = 800): List<SmsMessage> =
        withContext(Dispatchers.IO) {
            if (!DefaultSmsHelper.hasReadSmsPermission(context)) return@withContext emptyList()
            val projection = arrayOf(
                Telephony.Sms._ID,
                Telephony.Sms.THREAD_ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE,
                Telephony.Sms.READ,
                Telephony.Sms.TYPE,
                Telephony.Sms.SUBSCRIPTION_ID
            )
            val result = ArrayList<SmsMessage>(minOf(maxCount, 256))
            runCatching {
                context.contentResolver.query(
                    Telephony.Sms.Inbox.CONTENT_URI,
                    projection,
                    null,
                    null,
                    "${Telephony.Sms.DATE} DESC"
                )?.use { cursor ->
                    val idxId = cursor.getColumnIndex(Telephony.Sms._ID)
                    val idxThread = cursor.getColumnIndex(Telephony.Sms.THREAD_ID)
                    val idxAddr = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                    val idxBody = cursor.getColumnIndex(Telephony.Sms.BODY)
                    val idxDate = cursor.getColumnIndex(Telephony.Sms.DATE)
                    val idxRead = cursor.getColumnIndex(Telephony.Sms.READ)
                    val idxSub = cursor.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID)

                    while (cursor.moveToNext() && result.size < maxCount) {
                        val id = if (idxId >= 0) cursor.getLong(idxId) else 0L
                        val tId = if (idxThread >= 0) cursor.getLong(idxThread) else -1L
                        val addr = if (idxAddr >= 0) cursor.getString(idxAddr).orEmpty() else ""
                        val body = if (idxBody >= 0) cursor.getString(idxBody).orEmpty() else ""
                        val date = if (idxDate >= 0) cursor.getLong(idxDate) else 0L
                        val isRead = if (idxRead >= 0) cursor.getInt(idxRead) != 0 else true
                        val subId = if (idxSub >= 0) cursor.getInt(idxSub) else -1
                        result.add(
                            SmsMessage(
                                id = id,
                                threadId = tId,
                                address = addr,
                                body = body,
                                dateMillis = date,
                                isRead = isRead,
                                type = SmsMessageType.INBOX,
                                deliveryStatus = DeliveryStatus.NONE,
                                subscriptionId = subId,
                                otpCode = SmsClassifier.extractOtp(body)
                            )
                        )
                    }
                }
            }
            result
        }

    fun insertIncomingSmsSync(
        address: String,
        body: String,
        timestampMillis: Long,
        subscriptionId: Int,
        markRead: Boolean = false
    ): Pair<Uri?, Long> {
        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, timestampMillis)
            put(Telephony.Sms.DATE_SENT, timestampMillis)
            put(Telephony.Sms.READ, if (markRead) 1 else 0)
            put(Telephony.Sms.SEEN, if (markRead) 1 else 0)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
            if (subscriptionId > 0) {
                put(Telephony.Sms.SUBSCRIPTION_ID, subscriptionId)
            }
        }
        val uri = runCatching {
            context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
        }.getOrNull()

        var threadId = -1L
        if (uri != null) {
            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(Telephony.Sms.THREAD_ID),
                    null,
                    null,
                    null
                )?.use { c ->
                    if (c.moveToFirst()) {
                        threadId = c.getLong(0)
                    }
                }
            }
        }
        if (threadId <= 0L && address.isNotBlank()) {
            threadId = runCatching {
                Telephony.Threads.getOrCreateThreadId(context, address)
            }.getOrDefault(-1L)
        }
        runCatching {
            context.contentResolver.notifyChange(Telephony.Sms.CONTENT_URI, null)
            context.contentResolver.notifyChange(Telephony.MmsSms.CONTENT_URI, null)
        }
        return uri to threadId
    }

    fun hasUnreadMessagesInThreadSync(threadId: Long, address: String): Boolean {
        if (!DefaultSmsHelper.hasReadSmsPermission(context)) return true
        val selection: String
        val args: Array<String>
        if (threadId > 0L) {
            selection = "${Telephony.Sms.THREAD_ID} = ? AND ${Telephony.Sms.READ} = 0 AND ${Telephony.Sms.TYPE} = ?"
            args = arrayOf(threadId.toString(), Telephony.Sms.MESSAGE_TYPE_INBOX.toString())
        } else if (address.isNotBlank()) {
            selection = "${Telephony.Sms.ADDRESS} = ? AND ${Telephony.Sms.READ} = 0 AND ${Telephony.Sms.TYPE} = ?"
            args = arrayOf(address, Telephony.Sms.MESSAGE_TYPE_INBOX.toString())
        } else {
            return false
        }
        return runCatching {
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms._ID),
                selection,
                args,
                null
            )?.use { cursor -> cursor.count > 0 } ?: false
        }.getOrDefault(false)
    }

    data class UnreadSmsRow(
        val threadId: Long,
        val address: String,
        val body: String
    )

    fun loadUnreadInboxRowsSync(): List<UnreadSmsRow> {
        if (!DefaultSmsHelper.hasReadSmsPermission(context)) return emptyList()
        val results = mutableListOf<UnreadSmsRow>()
        val projection = arrayOf(
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY
        )
        val selection = "${Telephony.Sms.READ} = 0 AND ${Telephony.Sms.TYPE} = ?"
        val args = arrayOf(Telephony.Sms.MESSAGE_TYPE_INBOX.toString())
        runCatching {
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                projection,
                selection,
                args,
                null
            )?.use { cursor ->
                val idxThread = cursor.getColumnIndex(Telephony.Sms.THREAD_ID)
                val idxAddr = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                val idxBody = cursor.getColumnIndex(Telephony.Sms.BODY)
                while (cursor.moveToNext()) {
                    val tId = if (idxThread >= 0) cursor.getLong(idxThread) else -1L
                    val addr = if (idxAddr >= 0) cursor.getString(idxAddr).orEmpty() else ""
                    val body = if (idxBody >= 0) cursor.getString(idxBody).orEmpty() else ""
                    results.add(UnreadSmsRow(threadId = tId, address = addr, body = body))
                }
            }
        }
        return results
    }

    fun countUnreadInThreadSync(threadId: Long, address: String = ""): Int {
        if (!DefaultSmsHelper.hasReadSmsPermission(context)) return 0
        val selection: String
        val args: Array<String>
        if (threadId > 0L) {
            selection = "${Telephony.Sms.THREAD_ID} = ? AND ${Telephony.Sms.READ} = 0 AND ${Telephony.Sms.TYPE} = ?"
            args = arrayOf(threadId.toString(), Telephony.Sms.MESSAGE_TYPE_INBOX.toString())
        } else if (address.isNotBlank()) {
            selection = "${Telephony.Sms.ADDRESS} = ? AND ${Telephony.Sms.READ} = 0 AND ${Telephony.Sms.TYPE} = ?"
            args = arrayOf(address, Telephony.Sms.MESSAGE_TYPE_INBOX.toString())
        } else {
            return 0
        }
        return runCatching {
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms._ID),
                selection,
                args,
                null
            )?.use { cursor -> cursor.count } ?: 0
        }.getOrDefault(0)
    }

    fun lookupContactNameSync(address: String): String {
        if (!DefaultSmsHelper.hasContactsPermission(context) || address.isBlank()) return address
        return runCatching {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(address)
            )
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: address
        }.getOrDefault(address)
    }

    private fun mapMessageType(rawType: Int): SmsMessageType = when (rawType) {
        Telephony.Sms.MESSAGE_TYPE_INBOX -> SmsMessageType.INBOX
        Telephony.Sms.MESSAGE_TYPE_SENT -> SmsMessageType.SENT
        Telephony.Sms.MESSAGE_TYPE_OUTBOX -> SmsMessageType.OUTBOX
        Telephony.Sms.MESSAGE_TYPE_FAILED -> SmsMessageType.FAILED
        Telephony.Sms.MESSAGE_TYPE_DRAFT -> SmsMessageType.DRAFT
        Telephony.Sms.MESSAGE_TYPE_QUEUED -> SmsMessageType.QUEUED
        else -> SmsMessageType.INBOX
    }

    private fun mapDeliveryStatus(type: SmsMessageType, rawStatus: Int): DeliveryStatus {
        return when {
            type == SmsMessageType.FAILED -> DeliveryStatus.FAILED
            type == SmsMessageType.OUTBOX || type == SmsMessageType.QUEUED -> DeliveryStatus.PENDING
            type == SmsMessageType.SENT -> when (rawStatus) {
                Telephony.Sms.STATUS_COMPLETE -> DeliveryStatus.DELIVERED
                Telephony.Sms.STATUS_FAILED -> DeliveryStatus.FAILED
                Telephony.Sms.STATUS_PENDING -> DeliveryStatus.SENT
                else -> DeliveryStatus.SENT
            }
            else -> DeliveryStatus.NONE
        }
    }

    private data class MutableThreadAcc(
        val threadId: Long,
        var address: String,
        val snippet: String,
        val dateMillis: Long,
        var unreadCount: Int,
        var messageCount: Int,
        val lastSubscriptionId: Int
    )
}
