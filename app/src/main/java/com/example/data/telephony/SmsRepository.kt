package com.example.data.telephony

import android.content.Context
import android.provider.Telephony
import com.example.data.local.AvaSmsDatabase
import com.example.data.local.BlockedRuleEntity
import com.example.data.local.QuickTemplateEntity
import com.example.data.local.ScheduledSmsEntity
import com.example.data.local.SmsMessageMetaEntity
import com.example.data.local.StarredMessageEntity
import com.example.data.local.ThreadMetadataEntity
import com.example.data.local.TrashMessageEntity
import com.example.model.BankFinanceSummary
import com.example.model.BlockedRuleItem
import com.example.model.ConversationThread
import com.example.model.CustomCategoryRule
import com.example.model.DeviceContact
import com.example.model.ExpiredOtpMessage
import com.example.model.QuickTemplateItem
import com.example.model.ScheduledSmsItem
import com.example.model.ScheduledSmsStatus
import com.example.model.SimInfo
import com.example.model.SmsCategory
import com.example.model.SmsMessage
import com.example.model.StarredMessageItem
import com.example.model.TrashMessageItem
import com.example.sms.ScheduledSmsScheduler
import com.example.sms.SmsNotificationHelper
import com.example.sms.SmsSender
import com.example.util.BackupFormat
import com.example.util.BackupImportReport
import com.example.util.OfflineSmsAnalyzer
import com.example.util.OfflineSmsAnalyzer.toDomain
import com.example.util.OfflineSmsAnalyzer.toEntity
import com.example.util.PhoneNumberUtilsExt
import com.example.util.SmsBackupBundle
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
    private val quickTemplateDao = database.quickTemplateDao()
    private val starredMessageDao = database.starredMessageDao()
    private val categoryRuleDao = database.categoryRuleDao()
    private val blockedRuleDao = database.blockedRuleDao()
    private val trashMessageDao = database.trashMessageDao()
    private val smsMessageMetaDao = database.smsMessageMetaDao()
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

    val quickTemplatesFlow: Flow<List<QuickTemplateItem>> = quickTemplateDao.observeAll().map { list ->
        list.map { entity ->
            QuickTemplateItem(
                id = entity.id,
                title = entity.title,
                body = entity.body,
                createdAtMillis = entity.createdAtMillis
            )
        }
    }

    val starredMessagesFlow: Flow<List<StarredMessageItem>> = starredMessageDao.observeAll().map { list ->
        list.map { entity ->
            StarredMessageItem(
                messageId = entity.messageId,
                threadId = entity.threadId,
                address = entity.address,
                displayName = entity.displayName,
                body = entity.body,
                dateMillis = entity.dateMillis,
                isIncoming = entity.isIncoming,
                starredAtMillis = entity.starredAtMillis
            )
        }
    }

    val starredMessageIdsFlow: Flow<Set<Long>> = starredMessageDao.observeStarredIds().map { it.toSet() }

    val trashMessagesFlow: Flow<List<TrashMessageItem>> = trashMessageDao.observeAll().map { list ->
        list.map { entity ->
            TrashMessageItem(
                id = entity.id,
                originalMessageId = entity.originalMessageId,
                threadId = entity.threadId,
                address = entity.address,
                displayName = entity.displayName,
                body = entity.body,
                dateMillis = entity.dateMillis,
                isIncoming = entity.isIncoming,
                subscriptionId = entity.subscriptionId,
                deletedAtMillis = entity.deletedAtMillis,
                smsType = entity.smsType,
                wasStarred = entity.wasStarred,
                trashGroupId = entity.trashGroupId,
                wasFromThreadDelete = entity.wasFromThreadDelete
            )
        }
    }

    val trashCountFlow: Flow<Int> = trashMessageDao.observeCount()

    val categoryRulesFlow: Flow<List<CustomCategoryRule>> = categoryRuleDao.observeAll().map { list ->
        val effective = if (list.isEmpty()) OfflineSmsAnalyzer.defaultBuiltInRuleEntities() else list
        effective.map { it.toDomain() }
    }

    val blockedRulesFlow: Flow<List<BlockedRuleItem>> = blockedRuleDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    private val threadRulesPairFlow = combine(
        categoryRulesFlow,
        blockedRulesFlow
    ) { rules, blocked -> rules to blocked }

    val conversationsFlow: Flow<List<ConversationThread>> = combine(
        rawThreadsFlow,
        contactsByKeyCache,
        metadataDao.observeAllMetadata(),
        scheduledSmsFlow,
        threadRulesPairFlow
    ) { rawThreads, contactByMatchKey, metadataList, scheduledList, rulesPair ->
        val (categoryRules, blockedRules) = rulesPair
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
            val matchedRule = OfflineSmsAnalyzer.matchCategoryRule(
                address = raw.address,
                body = raw.snippet,
                hasContactMatch = matchedContact != null,
                manualCustomCategoryId = meta?.manualCustomCategoryId,
                manualBuiltInCategory = manualCat,
                rules = categoryRules
            )
            val resolvedCustomCatId = matchedRule?.id?.takeIf { !matchedRule.isBuiltIn }
            val resolvedBuiltInCat = if (matchedRule?.isBuiltIn == true) {
                runCatching { SmsCategory.valueOf(matchedRule.id) }.getOrNull()
            } else {
                null
            }
            val blocked = OfflineSmsAnalyzer.isBlocked(raw.address, raw.snippet, blockedRules)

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
                autoCategory = resolvedBuiltInCat ?: autoCat,
                manualCategory = manualCat,
                isPinned = meta?.isPinned == true,
                pinnedAtMillis = meta?.pinnedAtMillis ?: 0L,
                isArchived = meta?.isArchived == true,
                lastSubscriptionId = raw.lastSubscriptionId,
                hasPendingScheduled = matchKey in pendingScheduledKeys,
                draftText = meta?.draftText.orEmpty(),
                customCategoryId = resolvedCustomCatId,
                isBlocked = blocked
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
        val messages = telephonyDataSource.loadMessagesForThread(threadId, fallbackAddress)
        if (messages.isEmpty()) return messages
        val ids = messages.map { it.id }.filter { it > 0L }
        if (ids.isEmpty()) return messages
        val metaById = runCatching {
            ids.chunked(200).flatMap { smsMessageMetaDao.getByIds(it) }.associateBy { it.messageId }
        }.getOrDefault(emptyMap())
        if (metaById.isEmpty()) return messages
        return messages.map { msg ->
            val meta = metaById[msg.id] ?: return@map msg
            msg.copy(
                sentAtMillis = meta.sentAtMillis,
                deliveredAtMillis = meta.deliveredAtMillis,
                failedAtMillis = meta.failedAtMillis,
                errorCode = if (meta.errorCode != 0) meta.errorCode else msg.errorCode,
                serviceCenter = msg.serviceCenter.ifBlank { meta.serviceCenter }
            )
        }
    }

    fun getActiveSims(): List<SimInfo> = SimManagerHelper.getActiveSims(context)

    suspend fun sendSms(address: String, body: String, subscriptionId: Int): Result<Unit> =
        withContext(Dispatchers.IO) {
            SmsSender.sendSms(context, address, body, subscriptionId).map { Unit }
        }

    suspend fun stageSharedImages(rawUris: List<android.net.Uri>): List<String> =
        withContext(Dispatchers.IO) {
            com.example.sms.MmsSender.stageSharedImages(context, rawUris)
        }

    suspend fun sendMms(
        address: String,
        body: String,
        imageUris: List<String>,
        subscriptionId: Int
    ): Result<Unit> = withContext(Dispatchers.IO) {
        com.example.sms.MmsSender.sendMms(context, address, body, imageUris, subscriptionId)
    }

    suspend fun markThreadAsRead(threadId: Long) {
        markConversationAsRead(threadId = threadId, address = "")
    }

    suspend fun markConversationAsRead(threadId: Long, address: String) {
        telephonyDataSource.markConversationAsRead(threadId, address)
        val targetMatchKey = address.trim().takeIf { it.isNotEmpty() }?.let { PhoneNumberUtilsExt.matchKey(it) }
        if (rawThreadsFlow.value.isNotEmpty()) {
            rawThreadsFlow.value = rawThreadsFlow.value.map { raw ->
                val matchesThread = threadId > 0L && raw.threadId == threadId
                val matchesAddr = !targetMatchKey.isNullOrEmpty() &&
                    PhoneNumberUtilsExt.matchKey(raw.address) == targetMatchKey
                if ((matchesThread || matchesAddr) && raw.unreadCount > 0) {
                    raw.copy(unreadCount = 0)
                } else {
                    raw
                }
            }
        }
        SmsNotificationHelper.cancelThreadNotification(context, threadId, address)
        refreshThreadsOnly()
    }

    suspend fun markThreadAsUnread(threadId: Long): Boolean {
        val updated = telephonyDataSource.markThreadAsUnread(threadId)
        if (updated) {
            refreshThreadsOnly()
        }
        return updated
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
                manualCategory = existing?.manualCategory,
                draftText = existing?.draftText ?: thread.draftText,
                draftUpdatedAtMillis = existing?.draftUpdatedAtMillis ?: 0L,
                manualCustomCategoryId = existing?.manualCustomCategoryId
            )
        )
    }

    suspend fun setArchived(thread: ConversationThread, archived: Boolean) {
        val key = threadKey(thread.address, thread.threadId)
        val fallbackKey = thread.threadId.toString()
        val existing = metadataDao.getByKey(key) ?: metadataDao.getByKey(fallbackKey)
        val updatedEntity = ThreadMetadataEntity(
            threadKey = key,
            threadId = thread.threadId,
            isPinned = if (archived) false else (existing?.isPinned ?: thread.isPinned),
            pinnedAtMillis = if (archived) 0L else (existing?.pinnedAtMillis ?: 0L),
            isArchived = archived,
            manualCategory = existing?.manualCategory,
            draftText = existing?.draftText ?: thread.draftText,
            draftUpdatedAtMillis = existing?.draftUpdatedAtMillis ?: 0L,
            manualCustomCategoryId = existing?.manualCustomCategoryId
        )
        metadataDao.upsert(updatedEntity)
        if (fallbackKey != key && metadataDao.getByKey(fallbackKey) != null) {
            metadataDao.upsert(updatedEntity.copy(threadKey = fallbackKey))
        }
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
                manualCategory = category?.takeIf { it != SmsCategory.ALL }?.name,
                draftText = existing?.draftText ?: thread.draftText,
                draftUpdatedAtMillis = existing?.draftUpdatedAtMillis ?: 0L,
                manualCustomCategoryId = null
            )
        )
    }

    suspend fun setManualCustomCategory(thread: ConversationThread, customCategoryId: String?) {
        val key = threadKey(thread.address, thread.threadId)
        val existing = metadataDao.getByKey(key)
        metadataDao.upsert(
            ThreadMetadataEntity(
                threadKey = key,
                threadId = thread.threadId,
                isPinned = existing?.isPinned ?: thread.isPinned,
                pinnedAtMillis = existing?.pinnedAtMillis ?: thread.pinnedAtMillis,
                isArchived = existing?.isArchived ?: thread.isArchived,
                manualCategory = if (customCategoryId != null) null else existing?.manualCategory,
                draftText = existing?.draftText ?: thread.draftText,
                draftUpdatedAtMillis = existing?.draftUpdatedAtMillis ?: 0L,
                manualCustomCategoryId = customCategoryId
            )
        )
    }

    suspend fun ensureDefaultCategoryRulesSeeded() {
        categoryRuleDao.insertAllIgnore(OfflineSmsAnalyzer.defaultBuiltInRuleEntities())
    }

    suspend fun saveCategoryRule(rule: CustomCategoryRule) {
        categoryRuleDao.upsert(rule.toEntity())
    }

    suspend fun deleteCustomCategoryRule(id: String) {
        categoryRuleDao.deleteCustomById(id)
    }

    suspend fun addBlockedRule(value: String, isKeyword: Boolean) {
        val clean = value.trim()
        if (clean.isEmpty()) return
        blockedRuleDao.insert(
            BlockedRuleEntity(
                value = clean,
                isKeyword = isKeyword,
                createdAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun removeBlockedRule(id: Long) {
        blockedRuleDao.deleteById(id)
    }

    suspend fun toggleBlockSender(address: String): Boolean {
        val clean = address.trim()
        if (clean.isEmpty()) return false
        val existing = blockedRuleDao.getAllSync()
        val addrKey = PhoneNumberUtilsExt.matchKey(clean)
        val matched = existing.firstOrNull { !it.isKeyword && (it.value == clean || (addrKey.length >= 6 && PhoneNumberUtilsExt.matchKey(it.value) == addrKey)) }
        return if (matched != null) {
            blockedRuleDao.deleteById(matched.id)
            false
        } else {
            blockedRuleDao.insert(
                BlockedRuleEntity(
                    value = clean,
                    isKeyword = false,
                    createdAtMillis = System.currentTimeMillis()
                )
            )
            true
        }
    }

    suspend fun scanExpiredOtps(olderThanHours: Int): List<ExpiredOtpMessage> = withContext(Dispatchers.Default) {
        val messages = telephonyDataSource.loadRecentInboxMessagesForAnalysis(maxCount = 900)
        OfflineSmsAnalyzer.findExpiredOtps(
            messages = messages,
            contactsByKey = contactsByKeyCache.value,
            olderThanHours = olderThanHours
        )
    }

    suspend fun deleteExpiredOtps(messageIds: List<Long>): Int {
        if (messageIds.isEmpty()) return 0
        val snapshots = telephonyDataSource.loadSmsSnapshotsByIds(messageIds)
        val now = System.currentTimeMillis()
        val contactsMap = contactsByKeyCache.value
        val trashEntities = snapshots.map { snap ->
            val key = PhoneNumberUtilsExt.matchKey(snap.address)
            TrashMessageEntity(
                originalMessageId = snap.originalMessageId,
                threadId = snap.threadId,
                address = snap.address,
                displayName = contactsMap[key]?.name ?: snap.address.ifBlank { "Unknown" },
                body = snap.body,
                dateMillis = snap.dateMillis,
                isIncoming = snap.smsType == Telephony.Sms.MESSAGE_TYPE_INBOX,
                subscriptionId = snap.subscriptionId,
                deletedAtMillis = now,
                smsType = snap.smsType,
                wasStarred = starredMessageDao.getByMessageId(snap.originalMessageId) != null,
                trashGroupId = "otp_$now",
                wasFromThreadDelete = false
            )
        }
        val deleted = telephonyDataSource.deleteMessagesBatch(messageIds)
        if (deleted > 0) {
            if (trashEntities.isNotEmpty()) {
                trashMessageDao.insertAll(trashEntities)
            }
            refreshThreadsOnly()
        }
        return deleted
    }

    suspend fun loadBankFinanceSummary(
        daysBack: Int,
        ignoredMessageIds: Set<Long> = emptySet(),
        ignoredSenderKeys: Set<String> = emptySet()
    ): BankFinanceSummary = withContext(Dispatchers.Default) {
        val messages = telephonyDataSource.loadRecentInboxMessagesForAnalysis(maxCount = 900)
        OfflineSmsAnalyzer.buildBankFinanceSummary(
            messages = messages,
            daysBack = daysBack,
            ignoredMessageIds = ignoredMessageIds,
            ignoredSenderKeys = ignoredSenderKeys
        )
    }

    suspend fun saveDraft(address: String, threadId: Long, draftText: String) {
        val key = threadKey(address, threadId)
        if (key.isBlank()) return
        val existing = metadataDao.getByKey(key)
        val normalizedDraft = if (draftText.isBlank()) "" else draftText
        if (existing == null && normalizedDraft.isEmpty()) return
        metadataDao.upsert(
            ThreadMetadataEntity(
                threadKey = key,
                threadId = if (threadId > 0L) threadId else (existing?.threadId ?: -1L),
                isPinned = existing?.isPinned ?: false,
                pinnedAtMillis = existing?.pinnedAtMillis ?: 0L,
                isArchived = existing?.isArchived ?: false,
                manualCategory = existing?.manualCategory,
                draftText = normalizedDraft,
                draftUpdatedAtMillis = if (normalizedDraft.isNotEmpty()) System.currentTimeMillis() else 0L,
                manualCustomCategoryId = existing?.manualCustomCategoryId
            )
        )
    }

    suspend fun getDraft(address: String, threadId: Long): String {
        val key = threadKey(address, threadId)
        if (key.isBlank()) return ""
        val byKey = metadataDao.getByKey(key)?.draftText.orEmpty()
        if (byKey.isNotEmpty()) return byKey
        if (threadId > 0L) {
            return metadataDao.getByKey(threadId.toString())?.draftText.orEmpty()
        }
        return ""
    }

    suspend fun ensureDefaultQuickTemplatesSeeded(isPersian: Boolean) {
        if (quickTemplateDao.count() > 0) return
        val now = System.currentTimeMillis()
        val defaults = if (isPersian) {
            listOf(
                QuickTemplateEntity(
                    title = "در جلسه هستم",
                    body = "سلام، الان در جلسه هستم؛ به‌محض اتمام با شما تماس می‌گیرم.",
                    createdAtMillis = now - 5_000L
                ),
                QuickTemplateEntity(
                    title = "در راهم",
                    body = "در راهم، حدود ۱۵ دقیقه دیگر می‌رسم.",
                    createdAtMillis = now - 4_000L
                ),
                QuickTemplateEntity(
                    title = "الان نمی‌تونم صحبت کنم",
                    body = "الان امکان مکالمه ندارم، لطفاً پیامک بفرستید.",
                    createdAtMillis = now - 3_000L
                ),
                QuickTemplateEntity(
                    title = "پیگیری با تاریخ و ساعت",
                    body = "سلام، پیام شما در تاریخ {date} ساعت {time} دریافت شد. بزودی پاسخ می‌دهم.",
                    createdAtMillis = now - 2_000L
                ),
                QuickTemplateEntity(
                    title = "تشکر",
                    body = "ممنون از اطلاع‌رسانی شما، بررسی می‌کنم و خبر می‌دهم.",
                    createdAtMillis = now - 1_000L
                )
            )
        } else {
            listOf(
                QuickTemplateEntity(
                    title = "In a meeting",
                    body = "Hi, I'm in a meeting right now. I'll call you back shortly.",
                    createdAtMillis = now - 5_000L
                ),
                QuickTemplateEntity(
                    title = "On my way",
                    body = "On my way, I'll be there in about 15 minutes.",
                    createdAtMillis = now - 4_000L
                ),
                QuickTemplateEntity(
                    title = "Can't talk now",
                    body = "Can't take a call right now—please text me.",
                    createdAtMillis = now - 3_000L
                ),
                QuickTemplateEntity(
                    title = "Timestamped reply",
                    body = "Received your message on {date} at {time}. I'll get back to you soon.",
                    createdAtMillis = now - 2_000L
                ),
                QuickTemplateEntity(
                    title = "Thanks",
                    body = "Thanks for the update! I'll check and let you know.",
                    createdAtMillis = now - 1_000L
                )
            )
        }
        quickTemplateDao.insertAll(defaults)
    }

    suspend fun addQuickTemplate(title: String, body: String) {
        val cleanBody = body.trim()
        if (cleanBody.isEmpty()) return
        val cleanTitle = title.trim().ifBlank { cleanBody.take(28) }
        quickTemplateDao.insert(
            QuickTemplateEntity(
                title = cleanTitle,
                body = cleanBody,
                createdAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateQuickTemplate(id: Long, title: String, body: String) {
        val cleanBody = body.trim()
        if (cleanBody.isEmpty()) return
        val cleanTitle = title.trim().ifBlank { cleanBody.take(28) }
        quickTemplateDao.update(id, cleanTitle, cleanBody)
    }

    suspend fun deleteQuickTemplate(id: Long) {
        quickTemplateDao.deleteById(id)
    }

    suspend fun toggleStarMessage(message: SmsMessage, displayName: String): Boolean {
        val existing = starredMessageDao.getByMessageId(message.id)
        return if (existing != null) {
            starredMessageDao.deleteByMessageId(message.id)
            false
        } else {
            starredMessageDao.upsert(
                StarredMessageEntity(
                    messageId = message.id,
                    threadId = message.threadId,
                    address = message.address,
                    displayName = displayName.ifBlank { message.address },
                    body = message.body,
                    dateMillis = message.dateMillis,
                    isIncoming = message.isIncoming,
                    starredAtMillis = System.currentTimeMillis()
                )
            )
            true
        }
    }

    suspend fun removeStarredMessage(messageId: Long) {
        starredMessageDao.deleteByMessageId(messageId)
    }

    suspend fun deleteThread(thread: ConversationThread): Boolean {
        val snapshots = telephonyDataSource.loadSmsSnapshotsByThread(thread.threadId)
        val now = System.currentTimeMillis()
        val groupId = "thread_${thread.threadId}_$now"
        val trashEntities = snapshots.map { snap ->
            TrashMessageEntity(
                originalMessageId = snap.originalMessageId,
                threadId = snap.threadId,
                address = snap.address.ifBlank { thread.address },
                displayName = thread.displayName.ifBlank { snap.address },
                body = snap.body,
                dateMillis = snap.dateMillis,
                isIncoming = snap.smsType == Telephony.Sms.MESSAGE_TYPE_INBOX,
                subscriptionId = snap.subscriptionId,
                deletedAtMillis = now,
                smsType = snap.smsType,
                wasStarred = starredMessageDao.getByMessageId(snap.originalMessageId) != null,
                trashGroupId = groupId,
                wasFromThreadDelete = true
            )
        }
        val deleted = telephonyDataSource.deleteThread(thread.threadId)
        if (deleted) {
            if (trashEntities.isNotEmpty()) {
                trashMessageDao.insertAll(trashEntities)
            }
            snapshots.forEach { starredMessageDao.deleteByMessageId(it.originalMessageId) }
            metadataDao.deleteByKey(threadKey(thread.address, thread.threadId))
            refreshThreadsOnly()
        }
        return deleted
    }

    suspend fun deleteMessage(messageId: Long, fallbackDisplayName: String = ""): Boolean {
        val snap = telephonyDataSource.loadSmsSnapshotById(messageId)
        val wasStarred = starredMessageDao.getByMessageId(messageId) != null
        val deleted = telephonyDataSource.deleteMessage(messageId)
        if (deleted) {
            if (snap != null) {
                val key = PhoneNumberUtilsExt.matchKey(snap.address)
                val resolvedName = fallbackDisplayName.ifBlank {
                    contactsByKeyCache.value[key]?.name ?: snap.address.ifBlank { "Unknown" }
                }
                trashMessageDao.insertAll(
                    listOf(
                        TrashMessageEntity(
                            originalMessageId = snap.originalMessageId,
                            threadId = snap.threadId,
                            address = snap.address,
                            displayName = resolvedName,
                            body = snap.body,
                            dateMillis = snap.dateMillis,
                            isIncoming = snap.smsType == Telephony.Sms.MESSAGE_TYPE_INBOX,
                            subscriptionId = snap.subscriptionId,
                            deletedAtMillis = System.currentTimeMillis(),
                            smsType = snap.smsType,
                            wasStarred = wasStarred,
                            trashGroupId = "msg_${messageId}_${System.currentTimeMillis()}",
                            wasFromThreadDelete = false
                        )
                    )
                )
            }
            starredMessageDao.deleteByMessageId(messageId)
            refreshThreadsOnly()
        }
        return deleted
    }

    suspend fun deleteMessages(messageIds: Collection<Long>, fallbackDisplayName: String = ""): Int {
        val uniqueIds = messageIds.filter { it > 0L }.distinct()
        if (uniqueIds.isEmpty()) return 0
        val snapsById = telephonyDataSource.loadSmsSnapshotsByIds(uniqueIds)
            .associateBy { it.originalMessageId }
        val groupId = "sel_${System.currentTimeMillis()}"
        val deletedAt = System.currentTimeMillis()
        val trashEntities = mutableListOf<TrashMessageEntity>()
        val deletedIds = mutableListOf<Long>()

        uniqueIds.forEach { messageId ->
            val wasStarred = starredMessageDao.getByMessageId(messageId) != null
            if (telephonyDataSource.deleteMessage(messageId)) {
                deletedIds.add(messageId)
                val snap = snapsById[messageId]
                if (snap != null) {
                    val key = PhoneNumberUtilsExt.matchKey(snap.address)
                    val resolvedName = fallbackDisplayName.ifBlank {
                        contactsByKeyCache.value[key]?.name ?: snap.address.ifBlank { "Unknown" }
                    }
                    trashEntities.add(
                        TrashMessageEntity(
                            originalMessageId = snap.originalMessageId,
                            threadId = snap.threadId,
                            address = snap.address,
                            displayName = resolvedName,
                            body = snap.body,
                            dateMillis = snap.dateMillis,
                            isIncoming = snap.smsType == Telephony.Sms.MESSAGE_TYPE_INBOX,
                            subscriptionId = snap.subscriptionId,
                            deletedAtMillis = deletedAt,
                            smsType = snap.smsType,
                            wasStarred = wasStarred,
                            trashGroupId = groupId,
                            wasFromThreadDelete = uniqueIds.size > 1
                        )
                    )
                }
            }
        }
        if (deletedIds.isNotEmpty()) {
            if (trashEntities.isNotEmpty()) {
                val finalized = if (trashEntities.size > 1) {
                    trashEntities
                } else {
                    trashEntities.map { it.copy(wasFromThreadDelete = false) }
                }
                trashMessageDao.insertAll(finalized)
            }
            deletedIds.forEach { starredMessageDao.deleteByMessageId(it) }
            refreshThreadsOnly()
        }
        return deletedIds.size
    }

    suspend fun restoreTrashItem(item: TrashMessageItem): Boolean {
        val restored = telephonyDataSource.restoreSmsToProvider(
            address = item.address,
            body = item.body,
            dateMillis = item.dateMillis,
            smsType = item.smsType,
            subscriptionId = item.subscriptionId
        ) ?: return false
        val (newMsgId, newThreadId) = restored
        if (item.wasStarred) {
            starredMessageDao.upsert(
                StarredMessageEntity(
                    messageId = newMsgId,
                    threadId = newThreadId,
                    address = item.address,
                    displayName = item.displayName,
                    body = item.body,
                    dateMillis = item.dateMillis,
                    isIncoming = item.isIncoming,
                    starredAtMillis = System.currentTimeMillis()
                )
            )
        }
        trashMessageDao.deleteById(item.id)
        refreshThreadsOnly()
        return true
    }

    suspend fun restoreTrashGroup(groupId: String): Int {
        if (groupId.isBlank()) return 0
        val entities = trashMessageDao.getByGroupId(groupId)
        var restoredCount = 0
        entities.forEach { entity ->
            val restored = telephonyDataSource.restoreSmsToProvider(
                address = entity.address,
                body = entity.body,
                dateMillis = entity.dateMillis,
                smsType = entity.smsType,
                subscriptionId = entity.subscriptionId
            )
            if (restored != null) {
                restoredCount++
                val (newMsgId, newThreadId) = restored
                if (entity.wasStarred) {
                    starredMessageDao.upsert(
                        StarredMessageEntity(
                            messageId = newMsgId,
                            threadId = newThreadId,
                            address = entity.address,
                            displayName = entity.displayName,
                            body = entity.body,
                            dateMillis = entity.dateMillis,
                            isIncoming = entity.isIncoming,
                            starredAtMillis = System.currentTimeMillis()
                        )
                    )
                }
                trashMessageDao.deleteById(entity.id)
            }
        }
        if (restoredCount > 0) {
            refreshThreadsOnly()
        }
        return restoredCount
    }

    suspend fun permanentlyDeleteTrashItem(id: Long) {
        trashMessageDao.deleteById(id)
    }

    suspend fun emptyTrash() {
        trashMessageDao.clearAll()
    }

    suspend fun purgeExpiredTrash(autoDeleteEnabled: Boolean, retentionDays: Int): Int {
        if (!autoDeleteEnabled || retentionDays <= 0) return 0
        val cutoffMillis = System.currentTimeMillis() - (retentionDays.toLong() * 24L * 60L * 60L * 1000L)
        return trashMessageDao.deleteOlderThan(cutoffMillis)
    }

    suspend fun getBlockedRulesSync(): List<BlockedRuleEntity> = blockedRuleDao.getAllSync()

    suspend fun importSystemDraftsAndBlocks(
        blockedNumbers: List<String>,
        drafts: List<Triple<Long, String, String>>,
        archivedThreads: List<Pair<Long, String>> = emptyList()
    ): Triple<Int, Int, Int> {
        val existingBlocked = blockedRuleDao.getAllSync()
        val existingKeys = existingBlocked
            .filter { !it.isKeyword }
            .map { PhoneNumberUtilsExt.matchKey(it.value).ifBlank { it.value.trim() } }
            .toMutableSet()

        var addedBlocks = 0
        blockedNumbers.forEach { rawNum ->
            val clean = rawNum.trim()
            if (clean.isEmpty()) return@forEach
            val key = PhoneNumberUtilsExt.matchKey(clean).ifBlank { clean }
            if (existingKeys.add(key)) {
                blockedRuleDao.insert(
                    BlockedRuleEntity(
                        value = clean,
                        isKeyword = false,
                        createdAtMillis = System.currentTimeMillis()
                    )
                )
                addedBlocks++
            }
        }

        var addedDrafts = 0
        drafts.forEach { (threadId, address, body) ->
            val cleanBody = body.trim()
            if (cleanBody.isEmpty()) return@forEach
            val existing = metadataDao.getByKey(threadKey(address, threadId))
            if (existing?.draftText.isNullOrBlank()) {
                saveDraft(address = address, threadId = threadId, draftText = cleanBody)
                addedDrafts++
            }
        }

        var addedArchived = 0
        archivedThreads.forEach { (threadId, address) ->
            val key = threadKey(address, threadId)
            val existing = metadataDao.getByKey(key)
            if (existing?.isArchived != true) {
                val updated = (existing ?: ThreadMetadataEntity(threadKey = key, threadId = threadId))
                    .copy(isArchived = true)
                metadataDao.upsert(updated)
                addedArchived++
            }
        }
        return Triple(addedBlocks, addedDrafts, addedArchived)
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

    suspend fun updateScheduledSms(id: Long, body: String, scheduledAtMillis: Long) {
        val cleanBody = body.trim()
        if (cleanBody.isEmpty()) return
        ScheduledSmsScheduler.cancel(context, id)
        scheduledDao.updateScheduled(id, cleanBody, scheduledAtMillis)
        ScheduledSmsScheduler.schedule(context, id, scheduledAtMillis)
    }

    suspend fun cleanupSentScheduledSms() {
        scheduledDao.deleteAllSent()
    }

    suspend fun cancelScheduledSms(id: Long) {
        ScheduledSmsScheduler.cancel(context, id)
        scheduledDao.deleteById(id)
    }

    suspend fun sendScheduledNow(item: ScheduledSmsItem): Result<Unit> {
        ScheduledSmsScheduler.cancel(context, item.id)
        val result = sendSms(item.recipientAddress, item.body, item.subscriptionId)
        if (result.isSuccess) {
            scheduledDao.deleteById(item.id)
            refreshThreadsOnly()
        } else {
            scheduledDao.updateStatus(item.id, ScheduledSmsStatus.FAILED.name)
        }
        return result
    }

    suspend fun getAllMessagesForBackupEnriched(): List<SmsMessage> = withContext(Dispatchers.IO) {
        val rawMessages = telephonyDataSource.loadAllMessagesForBackup()
        if (rawMessages.isEmpty()) return@withContext emptyList()
        val metaById = runCatching {
            smsMessageMetaDao.getAllSync().associateBy { it.messageId }
        }.getOrDefault(emptyMap())
        if (metaById.isEmpty()) return@withContext rawMessages
        rawMessages.map { msg ->
            val meta = metaById[msg.id] ?: return@map msg
            msg.copy(
                sentAtMillis = meta.sentAtMillis,
                deliveredAtMillis = meta.deliveredAtMillis,
                failedAtMillis = meta.failedAtMillis,
                errorCode = if (meta.errorCode != 0) meta.errorCode else msg.errorCode,
                serviceCenter = msg.serviceCenter.ifBlank { meta.serviceCenter }
            )
        }
    }

    suspend fun getAllScheduledItemsSync(): List<ScheduledSmsItem> = withContext(Dispatchers.IO) {
        scheduledDao.getAllSync().map { entity ->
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

    suspend fun importFullBackupBundle(
        detectedFormat: BackupFormat,
        bundle: SmsBackupBundle
    ): BackupImportReport = withContext(Dispatchers.IO) {
        // 1. Custom categories (skip duplicates by id)
        var categoriesImported = 0
        if (bundle.customCategories.isNotEmpty()) {
            val existingIds = categoryRuleDao.getAllSync().map { it.id }.toMutableSet()
            bundle.customCategories.forEach { rule ->
                if (existingIds.add(rule.id)) {
                    categoryRuleDao.upsert(rule.toEntity())
                    categoriesImported++
                }
            }
        }

        // 2. Thread metadata (apply only missing pins/archives/manual categories)
        var threadMetaImported = 0
        bundle.threadMetadata.forEach { meta ->
            val key = threadKey(meta.address, meta.threadId)
            val existing = metadataDao.getByKey(key)
            val shouldUpdate = existing == null && (meta.isPinned || meta.isArchived || meta.manualCategory != null)
            if (shouldUpdate) {
                metadataDao.upsert(
                    ThreadMetadataEntity(
                        threadKey = key,
                        threadId = meta.threadId,
                        isPinned = meta.isPinned,
                        pinnedAtMillis = if (meta.isPinned) System.currentTimeMillis() else 0L,
                        isArchived = meta.isArchived,
                        manualCategory = meta.manualCategory?.name
                    )
                )
                threadMetaImported++
            }
        }

        // 3. Scheduled messages (dedup by normalized address + scheduledAtMillis + body)
        var scheduledImported = 0
        var scheduledSkipped = 0
        if (bundle.scheduledMessages.isNotEmpty()) {
            val existingScheduledKeys = scheduledDao.getAllSync().map {
                Triple(
                    PhoneNumberUtilsExt.matchKey(it.recipientAddress).ifBlank { it.recipientAddress.trim() },
                    it.scheduledAtMillis,
                    it.body.trim()
                )
            }.toMutableSet()
            val now = System.currentTimeMillis()
            bundle.scheduledMessages.forEach { rec ->
                val dedupKey = Triple(
                    PhoneNumberUtilsExt.matchKey(rec.recipientAddress).ifBlank { rec.recipientAddress.trim() },
                    rec.scheduledAtMillis,
                    rec.body.trim()
                )
                if (!existingScheduledKeys.add(dedupKey)) {
                    scheduledSkipped++
                    return@forEach
                }
                val newId = scheduledDao.insert(
                    ScheduledSmsEntity(
                        recipientAddress = rec.recipientAddress.trim(),
                        recipientName = rec.recipientName.ifBlank { rec.recipientAddress.trim() },
                        body = rec.body.trim(),
                        subscriptionId = rec.subscriptionId,
                        scheduledAtMillis = rec.scheduledAtMillis,
                        status = rec.status.name,
                        createdAtMillis = rec.createdAtMillis
                    )
                )
                if (rec.status == ScheduledSmsStatus.PENDING && rec.scheduledAtMillis > now) {
                    ScheduledSmsScheduler.schedule(context, newId, rec.scheduledAtMillis)
                }
                scheduledImported++
            }
        }

        // 4. SMS messages (requires Default SMS app to write Telephony.Sms)
        var messagesImported = 0
        var messagesSkipped = 0
        val isDefault = DefaultSmsHelper.isDefaultSmsApp(context)
        val requiresDefault = bundle.messages.isNotEmpty() && !isDefault

        if (bundle.messages.isNotEmpty() && isDefault) {
            val existingBySignature = HashSet<String>()
            telephonyDataSource.loadAllMessagesForBackup().forEach { m ->
                val addrKey = PhoneNumberUtilsExt.matchKey(m.address).ifBlank { m.address.trim() }
                val bucket = m.dateMillis / 2000L
                existingBySignature.add("$addrKey|${m.type.name}|$bucket|${m.body}")
                existingBySignature.add("$addrKey|${m.type.name}|${bucket - 1}|${m.body}")
                existingBySignature.add("$addrKey|${m.type.name}|${bucket + 1}|${m.body}")
            }

            bundle.messages.forEach { rec ->
                val addrKey = PhoneNumberUtilsExt.matchKey(rec.address).ifBlank { rec.address.trim() }
                val bucket = rec.dateMillis / 2000L
                val sig = "$addrKey|${rec.type.name}|$bucket|${rec.body}"
                if (sig in existingBySignature) {
                    messagesSkipped++
                    return@forEach
                }
                val newMsgId = telephonyDataSource.insertBackupSmsRecord(
                    address = rec.address,
                    body = rec.body,
                    dateMillis = rec.dateMillis,
                    dateSentMillis = rec.dateSentMillis,
                    type = rec.type,
                    isRead = rec.isRead,
                    deliveryStatus = rec.deliveryStatus,
                    subscriptionId = rec.subscriptionId,
                    serviceCenter = rec.serviceCenter
                )
                if (newMsgId != null) {
                    existingBySignature.add(sig)
                    existingBySignature.add("$addrKey|${rec.type.name}|${bucket - 1}|${rec.body}")
                    existingBySignature.add("$addrKey|${rec.type.name}|${bucket + 1}|${rec.body}")
                    if (rec.sentAtMillis > 0L || rec.deliveredAtMillis > 0L || rec.serviceCenter.isNotBlank()) {
                        smsMessageMetaDao.upsert(
                            SmsMessageMetaEntity(
                                messageId = newMsgId,
                                sentAtMillis = rec.sentAtMillis,
                                deliveredAtMillis = rec.deliveredAtMillis,
                                serviceCenter = rec.serviceCenter
                            )
                        )
                    }
                    messagesImported++
                } else {
                    messagesSkipped++
                }
            }

            if (messagesImported > 0) {
                refreshThreadsOnly()
            }
        }

        BackupImportReport(
            detectedFormat = detectedFormat,
            messagesImported = messagesImported,
            messagesSkipped = messagesSkipped,
            scheduledImported = scheduledImported,
            scheduledSkipped = scheduledSkipped,
            categoriesImported = categoriesImported,
            threadMetaImported = threadMetaImported,
            requiresDefaultSmsForMessages = requiresDefault
        )
    }

    private fun threadKey(address: String, threadId: Long): String {
        val key = PhoneNumberUtilsExt.matchKey(address)
        return key.ifBlank { threadId.toString() }
    }
}
