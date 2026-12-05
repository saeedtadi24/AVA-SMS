package com.example.data.telephony

import android.content.Context
import com.example.data.local.AvaSmsDatabase
import com.example.data.local.ScheduledSmsEntity
import com.example.data.local.ThreadMetadataEntity
import com.example.model.ConversationThread
import com.example.model.DeviceContact
import com.example.model.ScheduledSmsItem
import com.example.model.ScheduledSmsStatus
import com.example.model.SimInfo
import com.example.model.SmsCategory
import com.example.model.SmsMessage
import com.example.sms.ScheduledSmsScheduler
import com.example.sms.SmsNotificationHelper
import com.example.sms.SmsSender
import com.example.util.PhoneNumberUtilsExt
import com.example.util.SmsClassifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SmsRepository(private val context: Context) {

    private val database = AvaSmsDatabase.getInstance(context)
    private val metadataDao = database.threadMetadataDao()
    private val scheduledDao = database.scheduledSmsDao()
    private val telephonyDataSource = TelephonySmsDataSource(context)

    private val contactsCache = MutableStateFlow<List<DeviceContact>>(emptyList())
    private val contactsByKeyCache = MutableStateFlow<Map<String, DeviceContact>>(emptyMap())
    private val rawThreadsFlow = MutableStateFlow<List<RawThreadSummary>>(emptyList())
    private val _isInitialLoading = MutableStateFlow(DefaultSmsHelper.hasReadSmsPermission(context))

    val isInitialLoading: StateFlow<Boolean> = _isInitialLoading.asStateFlow()

    val smsChangesFlow: Flow<Unit> = telephonyDataSource.observeSmsChanges()

    val scheduledSmsFlow: Flow<List<ScheduledSmsItem>> = scheduledDao.observeAllScheduled().map { list ->
        list.map { entity ->
            ScheduledSmsItem(
                id = entity.id,
                recipientAddress = entity.recipientAddress,
                recipientName = entity.recipientName,
                body = entity.body,
                subscriptionId = entity.subscriptionId,
                scheduledAtMillis = entity.scheduledAtMillis,
                status = runCatching { ScheduledSmsStatus.valueOf(entity.status) }
                    .getOrDefault(ScheduledSmsStatus.PENDING),
                createdAtMillis = entity.createdAtMillis
            )
        }
    }

    val contactsFlow: Flow<List<DeviceContact>> = contactsCache

    val conversationsFlow: Flow<List<ConversationThread>> = combine(
        rawThreadsFlow,
        contactsByKeyCache,
        metadataDao.observeAllMetadata(),
        scheduledSmsFlow
    ) { rawThreads, contactByMatchKey, metadataList, scheduledList ->
        val metaByKey = metadataList.associateBy { it.threadKey }
        val pendingScheduledKeys = scheduledList
            .filter { it.status == ScheduledSmsStatus.PENDING }
            .map { PhoneNumberUtilsExt.matchKey(it.recipientAddress) }
            .toSet()

        rawThreads.map { raw ->
            val normAddr = PhoneNumberUtilsExt.normalize(raw.address)
            val matchKey = PhoneNumberUtilsExt.matchKey(raw.address)
            val matchedContact = contactByMatchKey[matchKey]
            val meta = metaByKey[matchKey] ?: metaByKey[raw.threadId.toString()]

            val autoCat = SmsClassifier.classify(
                address = raw.address,
                body = raw.snippet,
                hasContactMatch = matchedContact != null
            )
            val manualCat = meta?.manualCategory?.let { name ->
                runCatching { SmsCategory.valueOf(name) }.getOrNull()
            }

            ConversationThread(
                threadId = raw.threadId,
                address = raw.address,
                normalizedAddress = normAddr,
                displayName = matchedContact?.name ?: raw.address.ifBlank { "Unknown" },
                photoUri = matchedContact?.photoUri,
                snippet = raw.snippet,
                dateMillis = raw.dateMillis,
                unreadCount = raw.unreadCount,
                messageCount = raw.messageCount,
                autoCategory = autoCat,
                manualCategory = manualCat,
                isPinned = meta?.isPinned == true,
                pinnedAtMillis = meta?.pinnedAtMillis ?: 0L,
                isArchived = meta?.isArchived == true,
                lastSubscriptionId = raw.lastSubscriptionId,
                hasPendingScheduled = matchKey in pendingScheduledKeys
            )
        }.sortedWith(
            compareByDescending<ConversationThread> { it.isPinned }
                .thenByDescending { if (it.isPinned) it.pinnedAtMillis else 0L }
                .thenByDescending { it.dateMillis }
        )
    }.flowOn(Dispatchers.Default)

    suspend fun refreshAll() = coroutineScope {
        val emitEarly = rawThreadsFlow.value.isEmpty()
        launch {
            try {
                val fullThreads = telephonyDataSource.loadThreadSummaries(
                    onEarlyBatch = if (emitEarly) {
                        { earlyBatch ->
                            if (earlyBatch.isNotEmpty()) {
                                rawThreadsFlow.value = earlyBatch
                                _isInitialLoading.value = false
                            }
                        }
                    } else null
                )
                rawThreadsFlow.value = fullThreads
            } finally {
                _isInitialLoading.value = false
            }
        }
        launch {
            val loadedContacts = telephonyDataSource.loadDeviceContacts()
            val byKey = withContext(Dispatchers.Default) {
                loadedContacts.associateBy { PhoneNumberUtilsExt.matchKey(it.phoneNumber) }
            }
            contactsCache.value = loadedContacts
            contactsByKeyCache.value = byKey
        }
    }

    suspend fun refreshThreadsOnly() {
        val emitEarly = rawThreadsFlow.value.isEmpty()
        try {
            rawThreadsFlow.value = telephonyDataSource.loadThreadSummaries(
                onEarlyBatch = if (emitEarly) {
                    { earlyBatch ->
                        if (earlyBatch.isNotEmpty()) {
                            rawThreadsFlow.value = earlyBatch
                            _isInitialLoading.value = false
                        }
                    }
                } else null
            )
        } finally {
            _isInitialLoading.value = false
        }
    }

    suspend fun getMessagesForThread(threadId: Long, fallbackAddress: String?): List<SmsMessage> {
        return telephonyDataSource.loadMessagesForThread(threadId, fallbackAddress)
    }

    fun getActiveSims(): List<SimInfo> = SimManagerHelper.getActiveSims(context)

    suspend fun sendSms(address: String, body: String, subscriptionId: Int): Result<Unit> =
        withContext(Dispatchers.IO) {
            SmsSender.sendSms(context, address, body, subscriptionId).map { Unit }
        }

    suspend fun markThreadAsRead(threadId: Long) {
        telephonyDataSource.markThreadAsRead(threadId)
        SmsNotificationHelper.cancelThreadNotification(context, threadId)
        refreshThreadsOnly()
    }

    suspend fun togglePin(thread: ConversationThread) {
        val key = threadKey(thread.address, thread.threadId)
        val existing = metadataDao.getByKey(key)
        val newPinned = !(existing?.isPinned ?: thread.isPinned)
        metadataDao.upsert(
            ThreadMetadataEntity(
                threadKey = key,
                threadId = thread.threadId,
                isPinned = newPinned,
                pinnedAtMillis = if (newPinned) System.currentTimeMillis() else 0L,
                isArchived = existing?.isArchived ?: thread.isArchived,
                manualCategory = existing?.manualCategory
            )
        )
    }

    suspend fun setArchived(thread: ConversationThread, archived: Boolean) {
        val key = threadKey(thread.address, thread.threadId)
        val existing = metadataDao.getByKey(key)
        metadataDao.upsert(
            ThreadMetadataEntity(
                threadKey = key,
                threadId = thread.threadId,
                isPinned = if (archived) false else (existing?.isPinned ?: thread.isPinned),
                pinnedAtMillis = if (archived) 0L else (existing?.pinnedAtMillis ?: 0L),
                isArchived = archived,
                manualCategory = existing?.manualCategory
            )
        )
    }

    suspend fun setManualCategory(thread: ConversationThread, category: SmsCategory?) {
        val key = threadKey(thread.address, thread.threadId)
        val existing = metadataDao.getByKey(key)
        metadataDao.upsert(
            ThreadMetadataEntity(
                threadKey = key,
                threadId = thread.threadId,
                isPinned = existing?.isPinned ?: thread.isPinned,
                pinnedAtMillis = existing?.pinnedAtMillis ?: thread.pinnedAtMillis,
                isArchived = existing?.isArchived ?: thread.isArchived,
                manualCategory = category?.takeIf { it != SmsCategory.ALL }?.name
            )
        )
    }

    suspend fun deleteThread(thread: ConversationThread): Boolean {
        val deleted = telephonyDataSource.deleteThread(thread.threadId)
        if (deleted) {
            metadataDao.deleteByKey(threadKey(thread.address, thread.threadId))
            refreshThreadsOnly()
        }
        return deleted
    }

    suspend fun deleteMessage(messageId: Long): Boolean {
        val deleted = telephonyDataSource.deleteMessage(messageId)
        if (deleted) {
            refreshThreadsOnly()
        }
        return deleted
    }

    suspend fun scheduleSms(
        address: String,
        recipientName: String,
        body: String,
        subscriptionId: Int,
        scheduledAtMillis: Long
    ): Long {
        val id = scheduledDao.insert(
            ScheduledSmsEntity(
                recipientAddress = address.trim(),
                recipientName = recipientName.ifBlank { address.trim() },
                body = body.trim(),
                subscriptionId = subscriptionId,
                scheduledAtMillis = scheduledAtMillis,
                status = ScheduledSmsStatus.PENDING.name
            )
        )
        ScheduledSmsScheduler.schedule(context, id, scheduledAtMillis)
        return id
    }

    suspend fun cancelScheduledSms(id: Long) {
        ScheduledSmsScheduler.cancel(context, id)
        scheduledDao.deleteById(id)
    }

    suspend fun sendScheduledNow(item: ScheduledSmsItem): Result<Unit> {
        ScheduledSmsScheduler.cancel(context, item.id)
        val result = sendSms(item.recipientAddress, item.body, item.subscriptionId)
        if (result.isSuccess) {
            scheduledDao.updateStatus(item.id, ScheduledSmsStatus.SENT.name)
            refreshThreadsOnly()
        } else {
            scheduledDao.updateStatus(item.id, ScheduledSmsStatus.FAILED.name)
        }
        return result
    }

    private fun threadKey(address: String, threadId: Long): String {
        val key = PhoneNumberUtilsExt.matchKey(address)
        return key.ifBlank { threadId.toString() }
    }
}
