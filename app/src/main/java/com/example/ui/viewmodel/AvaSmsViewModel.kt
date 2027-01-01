package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.telephony.SubscriptionManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.PreferencesRepository
import com.example.data.telephony.DefaultSmsHelper
import com.example.data.telephony.SmsRepository
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.BankCurrencyUnit
import com.example.model.BankFinanceSummary
import com.example.model.BlockedRuleItem
import com.example.model.ConversationThread
import com.example.model.CustomCategoryRule
import com.example.model.DeliveryStatus
import com.example.model.DeviceContact
import com.example.model.ExpiredOtpMessage
import com.example.model.InboxSearchFilter
import com.example.model.QuickTemplateItem
import com.example.model.ScheduledSmsItem
import com.example.model.ScheduledSmsStatus
import com.example.model.SimInfo
import com.example.model.SmsCategory
import com.example.model.SmsMessage
import com.example.model.SmsMessageType
import com.example.model.StarredMessageItem
import com.example.model.TrashMessageItem
import com.example.model.TtsEngineType
import com.example.model.TtsVoiceGenderPreference
import com.example.model.TtsVoicePersona
import com.example.model.SwipeRowAction
import com.example.model.UserPreferences
import com.example.util.BackupExportSummary
import com.example.util.BackupFormat
import com.example.util.BackupImportReport
import com.example.util.GoogleMessagesMigrationHelper
import com.example.util.OfflineBackupExporter
import com.example.util.OfflineSmsBackupManager
import com.example.model.VoiceDefaultLocale
import com.example.model.VoiceEngineType
import com.example.share.BluetoothPeerDevice
import com.example.share.InstalledBundleResult
import com.example.share.ModelShareCoordinator
import com.example.share.ModelShareUiState
import com.example.share.ShareableModelInfo
import com.example.share.ShareableModelKind
import com.example.sms.IncomingSmsEventBus
import com.example.sms.IncomingSmsLiveEvent
import com.example.sms.SmsNotificationHelper
import com.example.sms.SmsSendException
import com.example.sms.SmsSendFailureReason
import com.example.sms.SmsSender
import com.example.sms.UnreadBadgeManager
import com.example.tts.SherpaNeuralTtsEngine
import com.example.tts.TtsModelCatalog
import com.example.tts.TtsModelManager
import com.example.tts.TtsModelSpec
import com.example.tts.TtsVoiceGender
import com.example.util.EnStrings
import com.example.util.FaStrings
import com.example.util.OfflineSmsAnalyzer
import com.example.util.PhoneNumberUtilsExt
import com.example.ui.components.BatchOperationProgress
import com.example.util.VoiceLocale
import com.example.voice.ModelEngineFormat
import com.example.voice.ModelInstallState
import com.example.voice.VoiceModelCatalog
import com.example.voice.VoiceModelManager
import com.example.voice.VoiceModelSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import java.util.Locale
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ActiveConversationKey(
    val threadId: Long,
    val address: String,
    val displayName: String,
    val photoUri: String? = null
)

data class PendingSharedContent(
    val text: String = "",
    val imageUris: List<String> = emptyList(),
    val isForward: Boolean = false,
    val eventId: Long = System.nanoTime()
) {
    val isEmpty: Boolean get() = text.isBlank() && imageUris.isEmpty()
}

data class ActiveConversationUiState(
    val threadId: Long,
    val address: String,
    val displayName: String,
    val photoUri: String?,
    val isPinned: Boolean,
    val isArchived: Boolean,
    val effectiveCategory: SmsCategory,
    val manualCategory: SmsCategory?,
    val customCategoryId: String? = null,
    val isBlocked: Boolean = false,
    val messages: List<SmsMessage>,
    val pendingScheduled: List<ScheduledSmsItem>,
    val initialDraftText: String = "",
    val savedDraftText: String = "",
    val unreadMessageIds: Set<Long> = emptySet(),
    val firstUnreadMessageId: Long? = null,
    val jumpToMessageId: Long? = null
)

private data class ActiveChatSession(
    val key: ActiveConversationKey?,
    val messages: List<SmsMessage>,
    val unreadIds: Set<Long>,
    val loadedDraft: String,
    val jumpToMessageId: Long?
)

class AvaSmsViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = SmsRepository(appContext)
    private val preferencesRepository = PreferencesRepository(appContext)
    private val voiceModelManager = VoiceModelManager.getInstance(appContext)
    private val ttsModelManager = TtsModelManager.getInstance(appContext)
    private val modelShareCoordinator = ModelShareCoordinator(
        context = appContext,
        voiceModelManager = voiceModelManager,
        ttsModelManager = ttsModelManager,
        onModelInstalledFromShare = { installed -> onSharedModelInstalled(installed) }
    )

    val voiceModelStates: StateFlow<Map<String, ModelInstallState>> = voiceModelManager.modelStates
    val voiceModelsStorageBytes: StateFlow<Long> = voiceModelManager.totalStorageBytes

    val ttsModelStates: StateFlow<Map<String, ModelInstallState>> = ttsModelManager.modelStates
    val ttsModelsStorageBytes: StateFlow<Long> = ttsModelManager.totalStorageBytes

    val modelShareState: StateFlow<ModelShareUiState> = modelShareCoordinator.state

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UserPreferences()
        )

    private val _isDefaultSmsApp = MutableStateFlow(DefaultSmsHelper.isDefaultSmsApp(appContext))
    val isDefaultSmsApp: StateFlow<Boolean> = _isDefaultSmsApp.asStateFlow()

    private val _hasReadSmsPermission = MutableStateFlow(DefaultSmsHelper.hasReadSmsPermission(appContext))
    val hasReadSmsPermission: StateFlow<Boolean> = _hasReadSmsPermission.asStateFlow()

    private val _selectedCategory = MutableStateFlow(SmsCategory.ALL)
    val selectedCategory: StateFlow<SmsCategory> = _selectedCategory.asStateFlow()

    private val _selectedCategoryKey = MutableStateFlow(SmsCategory.ALL.name)
    val selectedCategoryKey: StateFlow<String> = _selectedCategoryKey.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _activeSearchFilters = MutableStateFlow<Set<InboxSearchFilter>>(emptySet())
    val activeSearchFilters: StateFlow<Set<InboxSearchFilter>> = _activeSearchFilters.asStateFlow()

    private val _expiredOtps = MutableStateFlow<List<ExpiredOtpMessage>>(emptyList())
    val expiredOtps: StateFlow<List<ExpiredOtpMessage>> = _expiredOtps.asStateFlow()

    private val _isScanningOtps = MutableStateFlow(false)
    val isScanningOtps: StateFlow<Boolean> = _isScanningOtps.asStateFlow()

    private val _bankFinanceSummary = MutableStateFlow(BankFinanceSummary())
    val bankFinanceSummary: StateFlow<BankFinanceSummary> = _bankFinanceSummary.asStateFlow()

    private val _isLoadingBankSummary = MutableStateFlow(false)
    val isLoadingBankSummary: StateFlow<Boolean> = _isLoadingBankSummary.asStateFlow()

    private val _batchProgress = MutableStateFlow<BatchOperationProgress?>(null)
    val batchProgress: StateFlow<BatchOperationProgress?> = _batchProgress.asStateFlow()

    private val _activeSims = MutableStateFlow<List<SimInfo>>(emptyList())
    val activeSims: StateFlow<List<SimInfo>> = _activeSims.asStateFlow()

    private val _selectedSimId = MutableStateFlow(SubscriptionManager.INVALID_SUBSCRIPTION_ID)
    val selectedSimId: StateFlow<Int> = _selectedSimId.asStateFlow()

    private val _selectedThreadIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedThreadIds: StateFlow<Set<Long>> = _selectedThreadIds.asStateFlow()

    private val _activeConversationKey = MutableStateFlow<ActiveConversationKey?>(null)
    private val _activeMessages = MutableStateFlow<List<SmsMessage>>(emptyList())
    private val _sessionUnreadIds = MutableStateFlow<Set<Long>>(emptySet())
    private val _pendingDraftText = MutableStateFlow("")
    private val _loadedConversationDraft = MutableStateFlow("")
    private val _jumpToMessageId = MutableStateFlow<Long?>(null)

    private val _uiEvent = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val uiEvent: SharedFlow<String> = _uiEvent.asSharedFlow()

    private val _incomingBanner = MutableStateFlow<IncomingSmsLiveEvent?>(null)
    val incomingBanner: StateFlow<IncomingSmsLiveEvent?> = _incomingBanner.asStateFlow()

    private val _pendingExternalShare = MutableStateFlow<PendingSharedContent?>(null)
    val pendingExternalShare: StateFlow<PendingSharedContent?> = _pendingExternalShare.asStateFlow()

    private val _activeAttachments = MutableStateFlow<List<String>>(emptyList())
    val activeAttachments: StateFlow<List<String>> = _activeAttachments.asStateFlow()

    val isInitialInboxLoading: StateFlow<Boolean> = repository.isInitialLoading

    private var refreshAllJob: Job? = null
    private var incomingBannerDismissJob: Job? = null
    private var lastFullRefreshElapsedMs: Long = 0L

    val allConversations: StateFlow<List<ConversationThread>> = repository.conversationsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    val contacts: StateFlow<List<DeviceContact>> = repository.contactsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val scheduledMessages: StateFlow<List<ScheduledSmsItem>> = repository.scheduledSmsFlow
        .map { list -> list.filter { it.status != ScheduledSmsStatus.SENT } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val quickTemplates: StateFlow<List<QuickTemplateItem>> = repository.quickTemplatesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val starredMessages: StateFlow<List<StarredMessageItem>> = repository.starredMessagesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val starredMessageIds: StateFlow<Set<Long>> = repository.starredMessageIdsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptySet()
        )

    val trashMessages: StateFlow<List<TrashMessageItem>> = repository.trashMessagesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val trashCount: StateFlow<Int> = repository.trashCountFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 0
        )

    private val _showGoogleMessagesMigrationPrompt = MutableStateFlow(false)
    val showGoogleMessagesMigrationPrompt: StateFlow<Boolean> = _showGoogleMessagesMigrationPrompt.asStateFlow()

    val categoryRules: StateFlow<List<CustomCategoryRule>> = repository.categoryRulesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    val blockedRules: StateFlow<List<BlockedRuleItem>> = repository.blockedRulesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val blockedThreads: StateFlow<List<ConversationThread>> = allConversations
        .combine(blockedRules) { threads, _ ->
            threads.filter { it.isBlocked }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val inboxThreads: StateFlow<List<ConversationThread>> = combine(
        allConversations,
        _selectedCategoryKey,
        _searchQuery,
        _activeSearchFilters,
        preferences
    ) { threads, categoryKey, query, filters, prefs ->
        val active = threads.filter { !it.isArchived && !it.isBlocked }
        val byCategory = if (categoryKey == SmsCategory.ALL.name) {
            active
        } else {
            active.filter { it.effectiveCategoryKey == categoryKey }
        }
        val byFilters = if (filters.isEmpty()) {
            byCategory
        } else {
            byCategory.filter { thread ->
                var ok = true
                if (InboxSearchFilter.UNREAD in filters && thread.unreadCount <= 0) ok = false
                if (InboxSearchFilter.OTP in filters && thread.effectiveCategory != SmsCategory.OTP) ok = false
                if (InboxSearchFilter.PINNED in filters && !thread.isPinned) ok = false
                if (InboxSearchFilter.HAS_DRAFT in filters && thread.draftText.isBlank()) ok = false
                ok
            }
        }
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            byFilters
        } else {
            byFilters.filter { thread ->
                val isLockedThread = prefs.isAddressLocked(thread.address)
                thread.displayName.contains(trimmed, ignoreCase = true) ||
                    thread.address.contains(trimmed, ignoreCase = true) ||
                    (!isLockedThread && thread.snippet.contains(trimmed, ignoreCase = true))
            }
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val archivedThreads: StateFlow<List<ConversationThread>> = allConversations
        .combine(_searchQuery) { threads, _ ->
            threads.filter { it.isArchived && !it.isBlocked }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val categoryUnreadCounts: StateFlow<Map<SmsCategory, Int>> = allConversations
        .combine(_selectedCategory) { threads, _ ->
            val active = threads.filter { !it.isArchived && !it.isBlocked }
            mapOf(
                SmsCategory.ALL to active.sumOf { it.unreadCount },
                SmsCategory.PERSONAL to active.filter { it.effectiveCategoryKey == SmsCategory.PERSONAL.name }.sumOf { it.unreadCount },
                SmsCategory.OTP to active.filter { it.effectiveCategoryKey == SmsCategory.OTP.name }.sumOf { it.unreadCount },
                SmsCategory.BANKING to active.filter { it.effectiveCategoryKey == SmsCategory.BANKING.name }.sumOf { it.unreadCount },
                SmsCategory.PROMOTIONS to active.filter { it.effectiveCategoryKey == SmsCategory.PROMOTIONS.name }.sumOf { it.unreadCount }
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyMap()
        )

    val categoryUnreadCountsByKey: StateFlow<Map<String, Int>> = allConversations
        .combine(categoryRules) { threads, rules ->
            val active = threads.filter { !it.isArchived && !it.isBlocked }
            val result = LinkedHashMap<String, Int>()
            result[SmsCategory.ALL.name] = active.sumOf { it.unreadCount }
            rules.forEach { rule ->
                result[rule.id] = active.filter { it.effectiveCategoryKey == rule.id }.sumOf { it.unreadCount }
            }
            SmsCategory.entries.filter { it != SmsCategory.ALL }.forEach { cat ->
                if (cat.name !in result) {
                    result[cat.name] = active.filter { it.effectiveCategoryKey == cat.name }.sumOf { it.unreadCount }
                }
            }
            result
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyMap()
        )

    val draftThreadsCount: StateFlow<Int> = allConversations
        .map { threads -> threads.count { !it.isArchived && !it.isBlocked && it.draftText.isNotBlank() } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 0
        )

    private val activeChatSession = combine(
        _activeConversationKey,
        _activeMessages,
        _sessionUnreadIds,
        _loadedConversationDraft,
        _jumpToMessageId
    ) { key, messages, unreadIds, loadedDraft, jumpId ->
        ActiveChatSession(
            key = key,
            messages = messages,
            unreadIds = unreadIds,
            loadedDraft = loadedDraft,
            jumpToMessageId = jumpId
        )
    }

    val activeConversation: StateFlow<ActiveConversationUiState?> = combine(
        activeChatSession,
        allConversations,
        scheduledMessages,
        _pendingDraftText
    ) { session, threads, scheduled, draft ->
        val key = session.key ?: return@combine null
        val messages = session.messages
        val unreadIds = session.unreadIds
        val matchedThread = threads.firstOrNull {
            (key.threadId > 0L && it.threadId == key.threadId) ||
                PhoneNumberUtilsExt.matchKey(it.address) == PhoneNumberUtilsExt.matchKey(key.address)
        }
        val effectiveAddress = matchedThread?.address?.ifBlank { key.address } ?: key.address
        val matchKey = PhoneNumberUtilsExt.matchKey(effectiveAddress)
        val pendingForRecipient = scheduled.filter {
            it.status == ScheduledSmsStatus.PENDING &&
                PhoneNumberUtilsExt.matchKey(it.recipientAddress) == matchKey
        }
        val firstUnreadId = messages.firstOrNull { it.id in unreadIds }?.id
        val effectiveSavedDraft = matchedThread?.draftText?.takeIf { it.isNotEmpty() }
            ?: session.loadedDraft
        ActiveConversationUiState(
            threadId = matchedThread?.threadId ?: key.threadId,
            address = effectiveAddress,
            displayName = matchedThread?.displayName ?: key.displayName.ifBlank { effectiveAddress },
            photoUri = matchedThread?.photoUri ?: key.photoUri,
            isPinned = matchedThread?.isPinned == true,
            isArchived = matchedThread?.isArchived == true,
            effectiveCategory = matchedThread?.effectiveCategory ?: SmsCategory.PERSONAL,
            manualCategory = matchedThread?.manualCategory,
            customCategoryId = matchedThread?.customCategoryId,
            isBlocked = matchedThread?.isBlocked == true,
            messages = messages,
            pendingScheduled = pendingForRecipient,
            initialDraftText = draft,
            savedDraftText = effectiveSavedDraft,
            unreadMessageIds = unreadIds,
            firstUnreadMessageId = firstUnreadId,
            jumpToMessageId = session.jumpToMessageId
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null
    )

    init {
        refreshSystemState()
        observeSmsStoreChanges()
        observeLiveIncomingSms()
        observeActiveConversationTracking()
        observeDefaultSimPreference()
        observeSmsSendStatus()
        seedOfflineQuickTemplates()
        seedDefaultCategoryRules()
        purgeExpiredTrash()
        cleanupSentScheduledSms()
        checkGoogleMessagesMigrationEligibility()
        observeAppIconBadgeSync()
        autoPrepareTinyAsrIfSelected()
    }

    private fun autoPrepareTinyAsrIfSelected() {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            if (prefs.voiceEngineType == VoiceEngineType.TELEGRAM_TINY_ASR) {
                ensureTinyAsrModelsReady(prefs = prefs, emitStatusToast = false)
            }
        }
    }

    private fun resolvePreferredVoiceLocale(prefs: UserPreferences): VoiceLocale {
        return when (prefs.defaultVoiceLocale) {
            VoiceDefaultLocale.PERSIAN -> VoiceLocale.PERSIAN
            VoiceDefaultLocale.ENGLISH -> VoiceLocale.ENGLISH
            VoiceDefaultLocale.FOLLOW_APP -> {
                val isFa = when (prefs.language) {
                    AppLanguage.PERSIAN -> true
                    AppLanguage.ENGLISH -> false
                    AppLanguage.SYSTEM -> {
                        val lang = Locale.getDefault().language.lowercase(Locale.US)
                        lang == "fa" || lang == "per" || lang == "fas"
                    }
                }
                if (isFa) VoiceLocale.PERSIAN else VoiceLocale.ENGLISH
            }
        }
    }

    private fun ensureTinyAsrModelsReady(
        prefs: UserPreferences = preferences.value,
        overrideLocale: VoiceLocale? = null,
        emitStatusToast: Boolean = true
    ) {
        val targetLocale = overrideLocale ?: resolvePreferredVoiceLocale(prefs)
        val isFa = targetLocale == VoiceLocale.PERSIAN || prefs.language == AppLanguage.PERSIAN
        val spec = VoiceModelCatalog.modelsForFormat(targetLocale, ModelEngineFormat.TINY_ASR_ONNX)
            .firstOrNull() ?: return

        viewModelScope.launch {
            if (voiceModelManager.isModelInstalled(spec.id)) {
                if (spec.locale == VoiceLocale.PERSIAN) {
                    preferencesRepository.setActivePersianModelId(spec.id)
                } else {
                    preferencesRepository.setActiveEnglishModelId(spec.id)
                }
                return@launch
            }
            val currentState = voiceModelStates.value[spec.id]
            val alreadyBusy = currentState is ModelInstallState.Downloading ||
                currentState is ModelInstallState.Extracting
            if (!alreadyBusy && emitStatusToast) {
                _uiEvent.tryEmit(
                    if (voiceModelManager.isBundledAssetAvailable(spec.id)) {
                        if (isFa) {
                            "در حال آماده‌سازی آفلاین تلگرام TinyASR (بدون دانلود)…"
                        } else {
                            "Preparing bundled Telegram TinyASR offline (no download)…"
                        }
                    } else {
                        if (isFa) {
                            "در حال دانلود خودکار تلگرام TinyASR برای استفاده آفلاین…"
                        } else {
                            "Downloading Telegram TinyASR automatically for offline use…"
                        }
                    }
                )
            }
            voiceModelManager.ensureModelReady(spec) {
                viewModelScope.launch {
                    if (spec.locale == VoiceLocale.PERSIAN) {
                        preferencesRepository.setActivePersianModelId(spec.id)
                    } else {
                        preferencesRepository.setActiveEnglishModelId(spec.id)
                    }
                    _uiEvent.tryEmit(
                        if (isFa) {
                            "تلگرام TinyASR آماده استفاده آفلاین است"
                        } else {
                            "Telegram TinyASR is ready offline"
                        }
                    )
                }
            }
        }
    }

    private fun cleanupSentScheduledSms() {
        viewModelScope.launch {
            repository.cleanupSentScheduledSms()
        }
    }

    private fun observeAppIconBadgeSync() {
        viewModelScope.launch(Dispatchers.IO) {
            combine(
                isInitialInboxLoading,
                _hasReadSmsPermission,
                categoryUnreadCountsByKey.map { it[SmsCategory.ALL.name] ?: 0 },
                preferences.map { it.appIconBadgeEnabled to it.language }
            ) { isLoading, hasPerm, totalUnread, (badgeEnabled, lang) ->
                if (isLoading || !hasPerm) null
                else Triple(totalUnread, badgeEnabled, lang)
            }.collectLatest { state ->
                if (state == null) return@collectLatest
                val (totalUnread, badgeEnabled, lang) = state
                val isFa = when (lang) {
                    AppLanguage.PERSIAN -> true
                    AppLanguage.ENGLISH -> false
                    AppLanguage.SYSTEM -> {
                        val sysLang = Locale.getDefault().language.lowercase(Locale.US)
                        sysLang == "fa" || sysLang == "per" || sysLang == "fas"
                    }
                }
                UnreadBadgeManager.applyBadgeCount(
                    context = appContext,
                    count = totalUnread,
                    isPersian = isFa,
                    enabled = badgeEnabled
                )
            }
        }
    }

    private fun seedDefaultCategoryRules() {
        viewModelScope.launch {
            repository.ensureDefaultCategoryRulesSeeded()
        }
    }

    private fun seedOfflineQuickTemplates() {
        viewModelScope.launch {
            val isFa = when (preferences.value.language) {
                AppLanguage.PERSIAN -> true
                AppLanguage.ENGLISH -> false
                AppLanguage.SYSTEM -> {
                    val lang = Locale.getDefault().language.lowercase(Locale.US)
                    lang == "fa" || lang == "per" || lang == "fas"
                }
            }
            repository.ensureDefaultQuickTemplatesSeeded(isPersian = isFa)
        }
    }

    private fun observeSmsSendStatus() {
        viewModelScope.launch {
            SmsSender.deliveryPatches.collect { patch ->
                val targetId = patch.messageUri.substringAfterLast('/').toLongOrNull() ?: return@collect
                val current = _activeMessages.value
                if (current.any { it.id == targetId && it.deliveryStatus != patch.status }) {
                    _activeMessages.value = current.map { msg ->
                        if (msg.id == targetId) {
                            // Never regress DELIVERED back to SENT in UI
                            val merged = if (msg.deliveryStatus == DeliveryStatus.DELIVERED &&
                                patch.status != DeliveryStatus.FAILED
                            ) {
                                DeliveryStatus.DELIVERED
                            } else {
                                patch.status
                            }
                            msg.copy(deliveryStatus = merged)
                        } else {
                            msg
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            SmsSender.statusEvents.collect { event ->
                if (DefaultSmsHelper.hasReadSmsPermission(appContext)) {
                    reloadActiveConversationMessages()
                    repository.refreshThreadsOnly()
                }
                if (!event.success) {
                    val reason = event.failureReason ?: SmsSendFailureReason.GENERIC_FAILURE
                    _uiEvent.tryEmit(localizeSendFailure(reason))
                }
            }
        }
    }

    private fun localizeSendFailure(reason: SmsSendFailureReason): String {
        val isFa = when (preferences.value.language) {
            AppLanguage.PERSIAN -> true
            AppLanguage.ENGLISH -> false
            AppLanguage.SYSTEM -> {
                val lang = Locale.getDefault().language.lowercase(Locale.US)
                lang == "fa" || lang == "per" || lang == "fas"
            }
        }
        val strings = if (isFa) FaStrings else EnStrings
        return when (reason) {
            SmsSendFailureReason.PERMISSION_DENIED -> strings.smsErrorPermission
            SmsSendFailureReason.INVALID_RECIPIENT -> strings.smsErrorInvalidRecipient
            SmsSendFailureReason.NO_SERVICE -> strings.smsErrorNoService
            SmsSendFailureReason.RADIO_OFF -> strings.smsErrorRadioOff
            SmsSendFailureReason.LIMIT_EXCEEDED -> strings.smsErrorLimitExceeded
            SmsSendFailureReason.SHORT_CODE_BLOCKED -> strings.smsErrorShortCodeBlocked
            SmsSendFailureReason.GENERIC_FAILURE -> strings.smsErrorGeneric
        }
    }

    private fun observeSmsStoreChanges() {
        viewModelScope.launch {
            repository.smsChangesFlow.collectLatest {
                delay(60L)
                if (DefaultSmsHelper.hasReadSmsPermission(appContext)) {
                    reloadActiveConversationMessages()
                    repository.refreshThreadsOnly()
                }
            }
        }
    }

    private fun observeActiveConversationTracking() {
        viewModelScope.launch {
            _activeConversationKey.collect { key ->
                IncomingSmsEventBus.setActiveConversation(key?.threadId, key?.address)
            }
        }
    }

    private fun observeLiveIncomingSms() {
        // Direct store-change events from receivers (Reply, Mark Read, Copy OTP, Delivered, SMS_RECEIVED follow-up)
        viewModelScope.launch {
            IncomingSmsEventBus.storeChangedEvents.collectLatest {
                if (DefaultSmsHelper.hasReadSmsPermission(appContext)) {
                    // Refresh active conversation first so checkmarks & replies update immediately
                    // without waiting for the entire inbox scan.
                    reloadActiveConversationMessages()
                    repository.refreshThreadsOnly()
                }
            }
        }

        // Immediate live incoming SMS events while app is open
        viewModelScope.launch {
            IncomingSmsEventBus.incomingEvents.collect { event ->
                val isSameOpenChat = IncomingSmsEventBus.isViewingConversation(
                    threadId = event.threadId,
                    address = event.address
                )

                if (isSameOpenChat) {
                    // Optimistically append so the user sees the incoming SMS instantly even if DB commit lags
                    val existing = _activeMessages.value
                    val alreadyPresent = existing.any {
                        it.isIncoming &&
                            it.body == event.body &&
                            kotlin.math.abs(it.dateMillis - event.timestampMillis) <= 10_000L
                    }
                    if (!alreadyPresent) {
                        val synthetic = SmsMessage(
                            id = -System.nanoTime(),
                            threadId = event.threadId,
                            address = event.address,
                            body = event.body,
                            dateMillis = event.timestampMillis,
                            isRead = true,
                            type = SmsMessageType.INBOX,
                            subscriptionId = event.subscriptionId,
                            otpCode = event.otpCode
                        )
                        _activeMessages.value = existing + synthetic
                    }
                    SmsNotificationHelper.cancelThreadNotification(appContext, event.threadId, event.address)
                } else if (!event.isBlocked && !event.isAutoArchived && IncomingSmsEventBus.isAppInForeground.value) {
                    showIncomingBanner(event)
                }

                // Reconcile immediately + follow-up sync for OEMs / non-default SMS delay
                if (DefaultSmsHelper.hasReadSmsPermission(appContext)) {
                    repository.refreshThreadsOnly()
                    reloadActiveConversationMessages()
                    if (isSameOpenChat) {
                        repository.markConversationAsRead(event.threadId, event.address)
                    }
                    launch {
                        delay(500L)
                        repository.refreshThreadsOnly()
                        reloadActiveConversationMessages()
                        if (isSameOpenChat) {
                            repository.markConversationAsRead(event.threadId, event.address)
                        }
                    }
                }
            }
        }
    }

    private fun showIncomingBanner(event: IncomingSmsLiveEvent) {
        val safeEvent = if (preferences.value.isAddressLocked(event.address)) {
            event.copy(body = "", otpCode = null)
        } else {
            event
        }
        _incomingBanner.value = safeEvent
        incomingBannerDismissJob?.cancel()
        incomingBannerDismissJob = viewModelScope.launch {
            delay(4_500L)
            if (_incomingBanner.value == safeEvent) {
                _incomingBanner.value = null
            }
        }
    }

    fun dismissIncomingBanner() {
        incomingBannerDismissJob?.cancel()
        _incomingBanner.value = null
    }

    fun openConversationFromBanner(event: IncomingSmsLiveEvent) {
        dismissIncomingBanner()
        SmsNotificationHelper.cancelThreadNotification(appContext, event.threadId, event.address)
        openConversationFromNotification(event.threadId, event.address)
    }

    fun markThreadReadById(threadId: Long, address: String = "") {
        SmsNotificationHelper.cancelThreadNotification(appContext, threadId, address)
        if (threadId > 0L || address.isNotBlank()) {
            viewModelScope.launch {
                repository.markConversationAsRead(threadId, address)
            }
        }
    }

    private fun observeDefaultSimPreference() {
        viewModelScope.launch {
            preferences.collectLatest { prefs ->
                val sims = _activeSims.value
                if (prefs.defaultSimSubscriptionId > 0 &&
                    sims.any { it.subscriptionId == prefs.defaultSimSubscriptionId }
                ) {
                    _selectedSimId.value = prefs.defaultSimSubscriptionId
                } else if (_selectedSimId.value <= 0 && sims.isNotEmpty()) {
                    _selectedSimId.value = sims.first().subscriptionId
                }
            }
        }
    }

    fun refreshSystemState(forceReload: Boolean = false) {
        val hadReadPerm = _hasReadSmsPermission.value
        val wasDefault = _isDefaultSmsApp.value
        val hasReadNow = DefaultSmsHelper.hasReadSmsPermission(appContext)
        val isDefaultNow = DefaultSmsHelper.isDefaultSmsApp(appContext)
        if (!isDefaultNow) {
            val currentDefaultPkg = GoogleMessagesMigrationHelper.getCurrentDefaultSmsPackage(appContext)
            if (currentDefaultPkg.isNotBlank() && currentDefaultPkg != appContext.packageName) {
                viewModelScope.launch {
                    preferencesRepository.setPreviousDefaultSmsPackage(currentDefaultPkg)
                }
            }
        }
        _isDefaultSmsApp.value = isDefaultNow
        _hasReadSmsPermission.value = hasReadNow
        if (isDefaultNow && !wasDefault) {
            checkGoogleMessagesMigrationEligibility()
        }
        val sims = repository.getActiveSims()
        _activeSims.value = sims
        if (_selectedSimId.value <= 0 && sims.isNotEmpty()) {
            val prefSim = preferences.value.defaultSimSubscriptionId
            _selectedSimId.value = sims.firstOrNull { it.subscriptionId == prefSim }?.subscriptionId
                ?: sims.first().subscriptionId
        }
        if (hasReadNow) {
            val now = SystemClock.elapsedRealtime()
            val permissionJustGranted = !hadReadPerm
            val inFlight = refreshAllJob?.isActive == true
            val recentlyRefreshed = lastFullRefreshElapsedMs > 0L && (now - lastFullRefreshElapsedMs) < 2_000L
            if (!forceReload && !permissionJustGranted && (inFlight || recentlyRefreshed)) {
                return
            }
            lastFullRefreshElapsedMs = now
            refreshAllJob?.cancel()
            refreshAllJob = viewModelScope.launch {
                repository.refreshAll()
                reloadActiveConversationMessages()
            }
        }
    }

    fun selectCategory(category: SmsCategory) {
        _selectedCategory.value = category
        _selectedCategoryKey.value = category.name
    }

    fun selectCategoryKey(categoryKey: String) {
        _selectedCategoryKey.value = categoryKey
        runCatching { SmsCategory.valueOf(categoryKey) }.getOrNull()?.let {
            _selectedCategory.value = it
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleSearchFilter(filter: InboxSearchFilter) {
        val current = _activeSearchFilters.value.toMutableSet()
        if (!current.add(filter)) {
            current.remove(filter)
        }
        _activeSearchFilters.value = current
    }

    fun clearSearchFilters() {
        _activeSearchFilters.value = emptySet()
    }

    fun saveCategoryRule(rule: CustomCategoryRule, toastMessage: String? = null) {
        viewModelScope.launch {
            repository.saveCategoryRule(rule)
            if (!toastMessage.isNullOrBlank()) {
                _uiEvent.tryEmit(toastMessage)
            }
        }
    }

    fun deleteCustomCategoryRule(id: String, toastMessage: String? = null) {
        viewModelScope.launch {
            repository.deleteCustomCategoryRule(id)
            if (_selectedCategoryKey.value == id) {
                _selectedCategoryKey.value = SmsCategory.ALL.name
                _selectedCategory.value = SmsCategory.ALL
            }
            if (!toastMessage.isNullOrBlank()) {
                _uiEvent.tryEmit(toastMessage)
            }
        }
    }

    fun setManualCustomCategory(thread: ConversationThread, customCategoryId: String?) {
        viewModelScope.launch {
            repository.setManualCustomCategory(thread, customCategoryId)
        }
    }

    fun addBlockedRule(value: String, isKeyword: Boolean) {
        viewModelScope.launch {
            repository.addBlockedRule(value, isKeyword)
        }
    }

    fun removeBlockedRule(id: Long) {
        viewModelScope.launch {
            repository.removeBlockedRule(id)
        }
    }

    fun toggleBlockSender(address: String, blockedToast: String, unblockedToast: String) {
        viewModelScope.launch {
            val nowBlocked = repository.toggleBlockSender(address)
            _uiEvent.tryEmit(if (nowBlocked) blockedToast else unblockedToast)
        }
    }

    fun scanExpiredOtps(olderThanHours: Int) {
        viewModelScope.launch {
            _isScanningOtps.value = true
            try {
                _expiredOtps.value = repository.scanExpiredOtps(olderThanHours)
            } finally {
                _isScanningOtps.value = false
            }
        }
    }

    fun cleanExpiredOtps(
        messageIds: List<Long>,
        olderThanHours: Int,
        defaultSmsRequiredMsg: String,
        cleanedFormat: String,
        isPersian: Boolean
    ) {
        viewModelScope.launch {
            if (!DefaultSmsHelper.isDefaultSmsApp(appContext)) {
                _uiEvent.tryEmit(defaultSmsRequiredMsg)
                return@launch
            }
            val deleted = repository.deleteExpiredOtps(messageIds)
            _expiredOtps.value = repository.scanExpiredOtps(olderThanHours)
            val countStr = PhoneNumberUtilsExt.localizeDigits(deleted.toString(), isPersian)
            _uiEvent.tryEmit(String.format(cleanedFormat, countStr))
        }
    }

    private var lastBankSummaryDaysBack: Int = 30

    fun loadBankFinanceSummary(daysBack: Int = lastBankSummaryDaysBack) {
        lastBankSummaryDaysBack = daysBack
        viewModelScope.launch {
            _isLoadingBankSummary.value = true
            try {
                val prefs = preferencesRepository.preferencesFlow.first()
                _bankFinanceSummary.value = repository.loadBankFinanceSummary(
                    daysBack = daysBack,
                    ignoredMessageIds = prefs.ignoredBankMessageIds,
                    ignoredSenderKeys = prefs.ignoredBankSenders
                )
            } finally {
                _isLoadingBankSummary.value = false
            }
        }
    }

    fun setBankCurrencyUnit(unit: BankCurrencyUnit) {
        viewModelScope.launch {
            preferencesRepository.setBankCurrencyUnit(unit)
        }
    }

    fun ignoreBankMessage(messageId: Long) {
        viewModelScope.launch {
            preferencesRepository.addIgnoredBankMessage(messageId)
            loadBankFinanceSummary(lastBankSummaryDaysBack)
        }
    }

    fun restoreBankMessage(messageId: Long) {
        viewModelScope.launch {
            preferencesRepository.removeIgnoredBankMessage(messageId)
            loadBankFinanceSummary(lastBankSummaryDaysBack)
        }
    }

    fun ignoreBankSender(address: String) {
        val senderKey = OfflineSmsAnalyzer.computeBankSenderKey(address)
        if (senderKey.isBlank()) return
        viewModelScope.launch {
            preferencesRepository.addIgnoredBankSender(senderKey)
            loadBankFinanceSummary(lastBankSummaryDaysBack)
        }
    }

    fun restoreBankSender(senderKey: String) {
        viewModelScope.launch {
            preferencesRepository.removeIgnoredBankSender(senderKey)
            loadBankFinanceSummary(lastBankSummaryDaysBack)
        }
    }

    fun clearAllIgnoredBankItems() {
        viewModelScope.launch {
            preferencesRepository.clearAllIgnoredBankItems()
            loadBankFinanceSummary(lastBankSummaryDaysBack)
        }
    }

    fun selectSim(subscriptionId: Int) {
        _selectedSimId.value = subscriptionId
    }

    fun toggleThreadSelection(threadId: Long) {
        val current = _selectedThreadIds.value.toMutableSet()
        if (!current.add(threadId)) {
            current.remove(threadId)
        }
        _selectedThreadIds.value = current
    }

    fun toggleSelectAllThreads(visibleThreadIds: Collection<Long>) {
        val visibleSet = visibleThreadIds.toSet()
        if (visibleSet.isEmpty()) return
        val current = _selectedThreadIds.value
        val allSelected = visibleSet.all { it in current }
        _selectedThreadIds.value = if (allSelected) {
            current - visibleSet
        } else {
            current + visibleSet
        }
    }

    fun clearSelection() {
        _selectedThreadIds.value = emptySet()
    }

    fun openConversation(
        thread: ConversationThread,
        jumpToMessageId: Long? = null,
        forceMarkRead: Boolean = false
    ) {
        _pendingDraftText.value = ""
        _loadedConversationDraft.value = thread.draftText
        _jumpToMessageId.value = jumpToMessageId
        _sessionUnreadIds.value = emptySet()
        _activeMessages.value = emptyList()
        _activeConversationKey.value = ActiveConversationKey(
            threadId = thread.threadId,
            address = thread.address,
            displayName = thread.displayName,
            photoUri = thread.photoUri
        )
        if (thread.lastSubscriptionId > 0 &&
            _activeSims.value.any { it.subscriptionId == thread.lastSubscriptionId } &&
            preferences.value.defaultSimSubscriptionId <= 0
        ) {
            _selectedSimId.value = thread.lastSubscriptionId
        }
        viewModelScope.launch {
            if (thread.draftText.isEmpty()) {
                val storedDraft = repository.getDraft(thread.address, thread.threadId)
                if (storedDraft.isNotEmpty() && _activeConversationKey.value?.address == thread.address) {
                    _loadedConversationDraft.value = storedDraft
                }
            }
            val loadedMessages = repository.getMessagesForThread(thread.threadId, thread.address)
            val unreadIds = computeUnreadMessageIds(loadedMessages, thread.unreadCount)
            _sessionUnreadIds.value = unreadIds
            _activeMessages.value = loadedMessages
            if (forceMarkRead || thread.unreadCount > 0 || unreadIds.isNotEmpty()) {
                repository.markConversationAsRead(thread.threadId, thread.address)
                if (forceMarkRead) {
                    delay(350L)
                    repository.markConversationAsRead(thread.threadId, thread.address)
                }
            }
        }
    }

    fun openConversationByAddress(
        address: String,
        displayName: String? = null,
        draftBody: String = "",
        jumpToMessageId: Long? = null,
        rawImageUris: List<Uri> = emptyList(),
        stagedImageUris: List<String> = emptyList(),
        preferredThreadId: Long = -1L,
        forceMarkRead: Boolean = false
    ) {
        val cleanAddr = address.trim()
        if (cleanAddr.isEmpty() && preferredThreadId <= 0L) return
        val matchKey = if (cleanAddr.isNotEmpty()) PhoneNumberUtilsExt.matchKey(cleanAddr) else ""
        val existing = allConversations.value.firstOrNull {
            (preferredThreadId > 0L && it.threadId == preferredThreadId) ||
                (matchKey.isNotEmpty() && PhoneNumberUtilsExt.matchKey(it.address) == matchKey)
        }
        val matchedContact = if (matchKey.isNotEmpty()) {
            contacts.value.firstOrNull { PhoneNumberUtilsExt.matchKey(it.phoneNumber) == matchKey }
        } else {
            null
        }
        _pendingDraftText.value = draftBody
        _loadedConversationDraft.value = existing?.draftText.orEmpty()
        _jumpToMessageId.value = jumpToMessageId
        _sessionUnreadIds.value = emptySet()
        _activeMessages.value = emptyList()
        _activeAttachments.value = stagedImageUris
        val targetThreadId = existing?.threadId ?: preferredThreadId
        val targetAddress = existing?.address ?: cleanAddr
        _activeConversationKey.value = ActiveConversationKey(
            threadId = targetThreadId,
            address = targetAddress,
            displayName = existing?.displayName ?: displayName ?: matchedContact?.name ?: cleanAddr,
            photoUri = existing?.photoUri ?: matchedContact?.photoUri
        )
        viewModelScope.launch {
            if (rawImageUris.isNotEmpty()) {
                val staged = repository.stageSharedImages(rawImageUris)
                if (staged.isNotEmpty() && _activeConversationKey.value?.address == targetAddress) {
                    _activeAttachments.value = (stagedImageUris + staged).distinct()
                }
            }
            if (draftBody.isBlank() && _loadedConversationDraft.value.isEmpty()) {
                val storedDraft = repository.getDraft(targetAddress, targetThreadId)
                if (storedDraft.isNotEmpty() && _activeConversationKey.value?.address == targetAddress) {
                    _loadedConversationDraft.value = storedDraft
                }
            }
            val loadedMessages = repository.getMessagesForThread(targetThreadId, targetAddress)
            val resolvedThreadId = targetThreadId.takeIf { it > 0L }
                ?: loadedMessages.firstOrNull { it.threadId > 0L }?.threadId
                ?: -1L
            val resolvedAddress = targetAddress.ifBlank {
                loadedMessages.firstOrNull { it.address.isNotBlank() }?.address.orEmpty()
            }
            val currentKey = _activeConversationKey.value
            if (currentKey != null &&
                PhoneNumberUtilsExt.matchKey(currentKey.address) == PhoneNumberUtilsExt.matchKey(targetAddress)
            ) {
                val contactName = matchedContact?.name
                    ?: contacts.value.firstOrNull {
                        PhoneNumberUtilsExt.matchKey(it.phoneNumber) == matchKey
                    }?.name
                if (resolvedThreadId > 0L && currentKey.threadId != resolvedThreadId ||
                    (currentKey.displayName == currentKey.address && !contactName.isNullOrBlank())
                ) {
                    _activeConversationKey.value = currentKey.copy(
                        threadId = if (resolvedThreadId > 0L) resolvedThreadId else currentKey.threadId,
                        address = resolvedAddress.ifBlank { currentKey.address },
                        displayName = contactName?.takeIf { it.isNotBlank() } ?: currentKey.displayName
                    )
                }
            }
            val unreadIds = computeUnreadMessageIds(loadedMessages, existing?.unreadCount ?: 0)
            _sessionUnreadIds.value = unreadIds
            _activeMessages.value = loadedMessages
            if (forceMarkRead || (existing?.unreadCount ?: 0) > 0 || unreadIds.isNotEmpty()) {
                repository.markConversationAsRead(resolvedThreadId, resolvedAddress)
                if (forceMarkRead) {
                    delay(350L)
                    repository.markConversationAsRead(resolvedThreadId, resolvedAddress)
                }
            }
        }
    }

    fun receiveExternalShare(text: String, rawImageUris: List<Uri>) {
        val cleanText = text.trim()
        if (cleanText.isEmpty() && rawImageUris.isEmpty()) return
        // Close any open conversation so the recipient picker opens cleanly on top
        closeConversation()
        viewModelScope.launch {
            val stagedImages = if (rawImageUris.isNotEmpty()) {
                repository.stageSharedImages(rawImageUris)
            } else {
                emptyList()
            }
            if (cleanText.isNotEmpty() || stagedImages.isNotEmpty()) {
                _pendingExternalShare.value = PendingSharedContent(
                    text = cleanText,
                    imageUris = stagedImages
                )
            }
        }
    }

    fun applySharedContentToRecipient(address: String, displayName: String?) {
        val pending = _pendingExternalShare.value
        _pendingExternalShare.value = null
        openConversationByAddress(
            address = address,
            displayName = displayName,
            draftBody = pending?.text.orEmpty(),
            stagedImageUris = pending?.imageUris.orEmpty()
        )
    }

    fun startForwardMessage(text: String) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return
        closeConversation()
        _pendingExternalShare.value = PendingSharedContent(
            text = cleanText,
            isForward = true
        )
    }

    fun cancelPendingExternalShare() {
        _pendingExternalShare.value = null
    }

    fun removeActiveAttachment(uriString: String) {
        _activeAttachments.value = _activeAttachments.value.filterNot { it == uriString }
    }

    fun clearActiveAttachments() {
        _activeAttachments.value = emptyList()
    }

    fun openConversationFromStarred(item: StarredMessageItem) {
        val existing = allConversations.value.firstOrNull {
            (item.threadId > 0L && it.threadId == item.threadId) ||
                PhoneNumberUtilsExt.matchKey(it.address) == PhoneNumberUtilsExt.matchKey(item.address)
        }
        if (existing != null) {
            openConversation(existing, jumpToMessageId = item.messageId)
        } else {
            openConversationByAddress(
                address = item.address,
                displayName = item.displayName,
                jumpToMessageId = item.messageId
            )
        }
    }

    fun consumeJumpToMessage() {
        _jumpToMessageId.value = null
    }

    private fun computeUnreadMessageIds(
        messages: List<SmsMessage>,
        fallbackUnreadCount: Int
    ): Set<Long> {
        val explicitlyUnread = messages
            .filter { it.isIncoming && !it.isRead }
            .map { it.id }
            .toSet()
        if (explicitlyUnread.isNotEmpty()) return explicitlyUnread
        if (fallbackUnreadCount > 0) {
            return messages
                .filter { it.isIncoming }
                .takeLast(fallbackUnreadCount)
                .map { it.id }
                .toSet()
        }
        return emptySet()
    }

    fun openConversationFromNotification(threadId: Long, address: String) {
        SmsNotificationHelper.cancelThreadNotification(appContext, threadId, address)
        val existing = allConversations.value.firstOrNull {
            (threadId > 0L && it.threadId == threadId) ||
                (address.isNotBlank() && PhoneNumberUtilsExt.matchKey(it.address) == PhoneNumberUtilsExt.matchKey(address))
        }
        if (existing != null) {
            openConversation(existing, forceMarkRead = true)
        } else if (address.isNotBlank() || threadId > 0L) {
            openConversationByAddress(
                address = address,
                preferredThreadId = threadId,
                forceMarkRead = true
            )
        }
    }

    fun closeConversation() {
        _activeConversationKey.value = null
        _activeMessages.value = emptyList()
        _sessionUnreadIds.value = emptySet()
        _pendingDraftText.value = ""
        _loadedConversationDraft.value = ""
        _jumpToMessageId.value = null
        _activeAttachments.value = emptyList()
    }

    fun consumeInitialDraft() {
        _pendingDraftText.value = ""
    }

    fun saveConversationDraft(address: String, threadId: Long, draftText: String) {
        if (address.isBlank() && threadId <= 0L) return
        val normalized = if (draftText.isBlank()) "" else draftText
        if (_activeConversationKey.value?.address == address) {
            _loadedConversationDraft.value = normalized
        }
        viewModelScope.launch(NonCancellable) {
            repository.saveDraft(address, threadId, normalized)
        }
    }

    fun addQuickTemplate(title: String, body: String) {
        viewModelScope.launch {
            repository.addQuickTemplate(title, body)
        }
    }

    fun updateQuickTemplate(id: Long, title: String, body: String) {
        viewModelScope.launch {
            repository.updateQuickTemplate(id, title, body)
        }
    }

    fun deleteQuickTemplate(id: Long) {
        viewModelScope.launch {
            repository.deleteQuickTemplate(id)
        }
    }

    fun toggleStarMessage(
        message: SmsMessage,
        displayName: String,
        starredToast: String,
        unstarredToast: String
    ) {
        viewModelScope.launch {
            val nowStarred = repository.toggleStarMessage(message, displayName)
            _uiEvent.tryEmit(if (nowStarred) starredToast else unstarredToast)
        }
    }

    fun removeStarredMessage(messageId: Long) {
        viewModelScope.launch {
            repository.removeStarredMessage(messageId)
        }
    }

    private suspend fun reloadActiveConversationMessages() {
        val key = _activeConversationKey.value ?: return
        val matched = allConversations.value.firstOrNull {
            (key.threadId > 0L && it.threadId == key.threadId) ||
                PhoneNumberUtilsExt.matchKey(it.address) == PhoneNumberUtilsExt.matchKey(key.address)
        }
        val threadId = matched?.threadId ?: key.threadId
        val addr = matched?.address ?: key.address
        val loaded = repository.getMessagesForThread(threadId, addr)
        if (_activeConversationKey.value?.address != key.address &&
            _activeConversationKey.value?.threadId != key.threadId
        ) {
            return
        }
        val resolvedThreadId = threadId.takeIf { it > 0L }
            ?: loaded.firstOrNull { it.threadId > 0L }?.threadId
            ?: -1L
        val resolvedAddr = addr.ifBlank {
            loaded.firstOrNull { it.address.isNotBlank() }?.address.orEmpty()
        }
        if (resolvedThreadId > 0L && key.threadId != resolvedThreadId) {
            _activeConversationKey.value = key.copy(
                threadId = resolvedThreadId,
                address = resolvedAddr.ifBlank { key.address }
            )
        }
        _activeMessages.value = loaded
    }

    fun sendSms(
        address: String,
        body: String,
        errorFallbackMessage: String,
        clearDraft: Boolean = true
    ) {
        val cleanAddr = address.trim()
        val cleanBody = body.trim()
        if (cleanAddr.isEmpty() || cleanBody.isEmpty()) return
        val subId = _selectedSimId.value
        val activeThreadId = _activeConversationKey.value?.threadId ?: -1L
        if (clearDraft) {
            saveConversationDraft(cleanAddr, activeThreadId, "")
        }

        viewModelScope.launch {
            val result = repository.sendSms(cleanAddr, cleanBody, subId)
            if (result.isSuccess) {
                repository.refreshThreadsOnly()
                reloadActiveConversationMessages()
                delay(650L)
                repository.refreshThreadsOnly()
                reloadActiveConversationMessages()
            } else {
                val ex = result.exceptionOrNull()
                val msg = if (ex is SmsSendException) {
                    localizeSendFailure(ex.reason)
                } else {
                    ex?.localizedMessage ?: errorFallbackMessage
                }
                _uiEvent.tryEmit(msg)
            }
        }
    }

    fun sendMmsWithAttachments(
        address: String,
        body: String,
        imageUris: List<String>,
        sendingToast: String,
        sentToast: String,
        failedToast: String
    ) {
        val cleanAddr = address.trim()
        val cleanBody = body.trim()
        if (cleanAddr.isEmpty() || (cleanBody.isEmpty() && imageUris.isEmpty())) return
        if (imageUris.isEmpty()) {
            sendSms(cleanAddr, cleanBody, failedToast, clearDraft = true)
            return
        }
        val subId = _selectedSimId.value
        val activeThreadId = _activeConversationKey.value?.threadId ?: -1L
        saveConversationDraft(cleanAddr, activeThreadId, "")
        _activeAttachments.value = emptyList()
        _uiEvent.tryEmit(sendingToast)

        viewModelScope.launch {
            val result = repository.sendMms(cleanAddr, cleanBody, imageUris, subId)
            if (result.isSuccess) {
                _uiEvent.tryEmit(sentToast)
                repository.refreshThreadsOnly()
                reloadActiveConversationMessages()
            } else {
                val ex = result.exceptionOrNull()
                val msg = if (ex is SmsSendException) {
                    localizeSendFailure(ex.reason)
                } else {
                    failedToast
                }
                _uiEvent.tryEmit(msg)
            }
        }
    }

    fun scheduleSms(
        address: String,
        recipientName: String,
        body: String,
        scheduledAtMillis: Long,
        successMessage: String
    ) {
        val cleanAddr = address.trim()
        val cleanBody = body.trim()
        if (cleanAddr.isEmpty() || cleanBody.isEmpty()) return
        val subId = _selectedSimId.value
        val activeThreadId = _activeConversationKey.value?.threadId ?: -1L
        saveConversationDraft(cleanAddr, activeThreadId, "")

        viewModelScope.launch {
            repository.scheduleSms(
                address = cleanAddr,
                recipientName = recipientName,
                body = cleanBody,
                subscriptionId = subId,
                scheduledAtMillis = scheduledAtMillis
            )
            _uiEvent.tryEmit(successMessage)
        }
    }

    fun updateScheduledSms(id: Long, body: String, scheduledAtMillis: Long, successMessage: String) {
        viewModelScope.launch {
            repository.updateScheduledSms(id, body, scheduledAtMillis)
            _uiEvent.tryEmit(successMessage)
        }
    }

    fun cancelScheduledSms(id: Long) {
        viewModelScope.launch {
            repository.cancelScheduledSms(id)
        }
    }

    fun sendScheduledNow(item: ScheduledSmsItem, errorFallback: String) {
        viewModelScope.launch {
            val res = repository.sendScheduledNow(item)
            if (res.isFailure) {
                _uiEvent.tryEmit(errorFallback)
            } else {
                reloadActiveConversationMessages()
            }
        }
    }

    fun togglePin(thread: ConversationThread) {
        viewModelScope.launch {
            repository.togglePin(thread)
        }
    }

    fun setArchived(thread: ConversationThread, archived: Boolean) {
        viewModelScope.launch {
            repository.setArchived(thread, archived)
        }
    }

    fun markRead(thread: ConversationThread) {
        viewModelScope.launch {
            repository.markThreadAsRead(thread.threadId)
        }
    }

    fun toggleReadStatus(
        thread: ConversationThread,
        markedReadToast: String,
        markedUnreadToast: String,
        defaultSmsRequiredMsg: String
    ) {
        viewModelScope.launch {
            if (thread.unreadCount > 0) {
                repository.markThreadAsRead(thread.threadId)
                _uiEvent.tryEmit(markedReadToast)
            } else {
                val ok = repository.markThreadAsUnread(thread.threadId)
                _uiEvent.tryEmit(if (ok) markedUnreadToast else defaultSmsRequiredMsg)
            }
        }
    }

    fun buildOfflineBackupJson(): Pair<String, Int> {
        val threads = allConversations.value
        val rules = categoryRules.value
        val json = OfflineBackupExporter.buildAllConversationsBackupJson(
            threads = threads,
            customCategories = rules
        )
        return json to threads.size
    }

    suspend fun buildFullBackup(format: BackupFormat): Pair<String, BackupExportSummary> {
        val threads = allConversations.value
        val messages = repository.getAllMessagesForBackupEnriched()
        val scheduled = repository.getAllScheduledItemsSync()
        val rules = categoryRules.value
        val payload = when (format) {
            BackupFormat.JSON -> OfflineSmsBackupManager.buildFullBackupJson(
                threads = threads,
                messages = messages,
                scheduledMessages = scheduled,
                customCategories = rules
            )
            BackupFormat.CSV -> OfflineSmsBackupManager.buildFullBackupCsv(
                threads = threads,
                messages = messages,
                scheduledMessages = scheduled
            )
        }
        return payload to BackupExportSummary(
            format = format,
            conversationCount = threads.size,
            messageCount = messages.size,
            scheduledCount = scheduled.size
        )
    }

    suspend fun importFullBackup(
        rawContent: String,
        fileName: String? = null
    ): Result<BackupImportReport> {
        val parsed = OfflineSmsBackupManager.parseBackup(rawContent, fileName)
        return parsed.mapCatching { (format, bundle) ->
            repository.importFullBackupBundle(format, bundle)
        }
    }

    fun setManualCategory(thread: ConversationThread, category: SmsCategory?) {
        viewModelScope.launch {
            repository.setManualCategory(thread, category)
        }
    }

    private fun isCurrentLocalePersian(): Boolean {
        return when (preferences.value.language) {
            AppLanguage.PERSIAN -> true
            AppLanguage.ENGLISH -> false
            AppLanguage.SYSTEM -> {
                val lang = Locale.getDefault().language.lowercase(Locale.US)
                lang == "fa" || lang == "per" || lang == "fas"
            }
        }
    }

    fun deleteThread(thread: ConversationThread, defaultSmsRequiredMsg: String) {
        viewModelScope.launch {
            val deleted = repository.deleteThread(thread)
            if (!deleted) {
                _uiEvent.tryEmit(defaultSmsRequiredMsg)
            } else {
                if (_activeConversationKey.value?.threadId == thread.threadId) {
                    closeConversation()
                }
                _uiEvent.tryEmit(if (isCurrentLocalePersian()) "گفتگو به سطل زباله منتقل شد" else "Moved conversation to Trash")
            }
        }
    }

    fun deleteMessage(messageId: Long, defaultSmsRequiredMsg: String) {
        viewModelScope.launch {
            val displayName = activeConversation.value?.displayName.orEmpty()
            val deleted = repository.deleteMessage(messageId, fallbackDisplayName = displayName)
            if (!deleted) {
                _uiEvent.tryEmit(defaultSmsRequiredMsg)
            } else {
                reloadActiveConversationMessages()
                _uiEvent.tryEmit(if (isCurrentLocalePersian()) "پیامک به سطل زباله منتقل شد" else "Moved message to Trash")
            }
        }
    }

    fun deleteMessages(messageIds: Collection<Long>, defaultSmsRequiredMsg: String) {
        if (messageIds.isEmpty()) return
        val idsList = messageIds.toList()
        val isFa = isCurrentLocalePersian()
        viewModelScope.launch {
            val displayName = activeConversation.value?.displayName.orEmpty()
            var deletedCount = 0
            val showProgress = idsList.size >= 2
            try {
                if (showProgress) {
                    _batchProgress.value = BatchOperationProgress(
                        title = if (isFa) "در حال انتقال پیامک‌ها به سطل زباله..." else "Moving messages to Trash...",
                        current = 0,
                        total = idsList.size
                    )
                }
                idsList.forEachIndexed { idx, id ->
                    if (repository.deleteMessage(id, fallbackDisplayName = displayName)) {
                        deletedCount++
                    }
                    if (showProgress) {
                        _batchProgress.value = BatchOperationProgress(
                            title = if (isFa) "در حال انتقال پیامک‌ها به سطل زباله..." else "Moving messages to Trash...",
                            current = idx + 1,
                            total = idsList.size
                        )
                    }
                }
            } finally {
                if (showProgress) _batchProgress.value = null
            }
            if (deletedCount == 0) {
                _uiEvent.tryEmit(defaultSmsRequiredMsg)
            } else {
                reloadActiveConversationMessages()
                val c = PhoneNumberUtilsExt.localizeDigits(deletedCount.toString(), isFa)
                _uiEvent.tryEmit(
                    if (isFa) "$c پیامک به سطل زباله منتقل شد"
                    else "$c message(s) moved to Trash"
                )
            }
        }
    }

    fun setMessagesStarred(
        messages: List<SmsMessage>,
        shouldStar: Boolean,
        displayName: String,
        toastMsg: String
    ) {
        if (messages.isEmpty()) return
        val isFa = isCurrentLocalePersian()
        val showProgress = messages.size >= 2
        viewModelScope.launch {
            try {
                val currentlyStarred = starredMessageIds.value
                val title = if (shouldStar) {
                    if (isFa) "در حال نشان‌دار کردن پیامک‌ها..." else "Starring messages..."
                } else {
                    if (isFa) "در حال برداشتن نشان پیامک‌ها..." else "Unstarring messages..."
                }
                if (showProgress) {
                    _batchProgress.value = BatchOperationProgress(title = title, current = 0, total = messages.size)
                }
                messages.forEachIndexed { idx, msg ->
                    val isStarred = msg.id in currentlyStarred
                    if (isStarred != shouldStar) {
                        repository.toggleStarMessage(msg, displayName)
                    }
                    if (showProgress) {
                        _batchProgress.value = BatchOperationProgress(title = title, current = idx + 1, total = messages.size)
                    }
                }
            } finally {
                if (showProgress) _batchProgress.value = null
            }
            _uiEvent.tryEmit(toastMsg)
        }
    }

    fun setTrashAutoDeleteEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setTrashAutoDeleteEnabled(enabled)
            if (enabled) {
                repository.purgeExpiredTrash(true, preferencesRepository.preferencesFlow.first().trashRetentionDays)
            }
        }
    }

    fun setTrashRetentionDays(days: Int) {
        val safeDays = days.coerceIn(1, 365)
        viewModelScope.launch {
            preferencesRepository.setTrashRetentionDays(safeDays)
            val prefs = preferencesRepository.preferencesFlow.first()
            repository.purgeExpiredTrash(prefs.trashAutoDeleteEnabled, safeDays)
        }
    }

    fun purgeExpiredTrash() {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            repository.purgeExpiredTrash(prefs.trashAutoDeleteEnabled, prefs.trashRetentionDays)
        }
    }

    fun restoreTrashItem(item: TrashMessageItem, successMsg: String, failedMsg: String) {
        viewModelScope.launch {
            val ok = repository.restoreTrashItem(item)
            _uiEvent.tryEmit(if (ok) successMsg else failedMsg)
            if (ok) reloadActiveConversationMessages()
        }
    }

    fun restoreTrashGroup(groupId: String, successFormat: String, failedMsg: String) {
        val isFa = isCurrentLocalePersian()
        viewModelScope.launch {
            val groupItems = trashMessages.value.filter { it.trashGroupId == groupId }
            val showProgress = groupItems.size >= 2
            var count = 0
            try {
                if (showProgress) {
                    _batchProgress.value = BatchOperationProgress(
                        title = if (isFa) "در حال بازیابی پیامک‌ها..." else "Restoring messages...",
                        current = 0,
                        total = groupItems.size
                    )
                    groupItems.forEachIndexed { idx, item ->
                        if (repository.restoreTrashItem(item)) count++
                        _batchProgress.value = BatchOperationProgress(
                            title = if (isFa) "در حال بازیابی پیامک‌ها..." else "Restoring messages...",
                            current = idx + 1,
                            total = groupItems.size
                        )
                    }
                } else {
                    count = repository.restoreTrashGroup(groupId)
                }
            } finally {
                if (showProgress) _batchProgress.value = null
            }
            if (count > 0) {
                val countText = PhoneNumberUtilsExt.localizeDigits(count.toString(), isFa)
                _uiEvent.tryEmit(String.format(successFormat, countText))
                reloadActiveConversationMessages()
            } else {
                _uiEvent.tryEmit(failedMsg)
            }
        }
    }

    fun permanentlyDeleteTrashItem(id: Long) {
        viewModelScope.launch {
            repository.permanentlyDeleteTrashItem(id)
        }
    }

    fun emptyTrash(doneMsg: String) {
        val isFa = isCurrentLocalePersian()
        viewModelScope.launch {
            val snapshot = trashMessages.value
            val showProgress = snapshot.size >= 2
            try {
                if (showProgress) {
                    _batchProgress.value = BatchOperationProgress(
                        title = if (isFa) "در حال خالی کردن سطل زباله..." else "Emptying trash...",
                        current = 0,
                        total = snapshot.size
                    )
                    snapshot.forEachIndexed { idx, item ->
                        repository.permanentlyDeleteTrashItem(item.id)
                        _batchProgress.value = BatchOperationProgress(
                            title = if (isFa) "در حال خالی کردن سطل زباله..." else "Emptying trash...",
                            current = idx + 1,
                            total = snapshot.size
                        )
                    }
                } else {
                    repository.emptyTrash()
                }
            } finally {
                if (showProgress) _batchProgress.value = null
            }
            _uiEvent.tryEmit(doneMsg)
        }
    }

    fun rememberCurrentDefaultSmsPackageBeforeSwitch() {
        val pkg = GoogleMessagesMigrationHelper.getCurrentDefaultSmsPackage(appContext)
        if (pkg.isNotBlank() && pkg != appContext.packageName) {
            viewModelScope.launch {
                preferencesRepository.setPreviousDefaultSmsPackage(pkg)
            }
        }
    }

    fun checkGoogleMessagesMigrationEligibility() {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            val isDefaultNow = DefaultSmsHelper.isDefaultSmsApp(appContext)
            val shouldOffer = GoogleMessagesMigrationHelper.shouldOfferMigration(
                context = appContext,
                isDefaultSmsApp = isDefaultNow,
                previousDefaultPackage = prefs.previousDefaultSmsPackage,
                alreadyHandled = prefs.googleMessagesMigrationHandled
            )
            if (shouldOffer) {
                _showGoogleMessagesMigrationPrompt.value = true
            }
        }
    }

    fun triggerGoogleMessagesMigrationPrompt() {
        _showGoogleMessagesMigrationPrompt.value = true
    }

    fun dismissGoogleMessagesMigrationPrompt() {
        _showGoogleMessagesMigrationPrompt.value = false
        viewModelScope.launch {
            preferencesRepository.setGoogleMessagesMigrationHandled(true)
        }
    }

    fun runGoogleMessagesMigration(applySwipeDefaults: Boolean, isPersian: Boolean) {
        _showGoogleMessagesMigrationPrompt.value = false
        viewModelScope.launch {
            val title = if (isPersian) "در حال انتقال اطلاعات از Google Messages..." else "Importing from Google Messages..."
            try {
                _batchProgress.value = BatchOperationProgress(
                    title = title,
                    current = 1,
                    total = 5,
                    detail = if (isPersian) "خواندن شماره‌های مسدودشده..." else "Reading blocked numbers..."
                )
                val blocked = GoogleMessagesMigrationHelper.readSystemBlockedNumbers(appContext)

                _batchProgress.value = BatchOperationProgress(
                    title = title,
                    current = 2,
                    total = 5,
                    detail = if (isPersian) "خواندن پیش‌نویس‌ها..." else "Reading drafts..."
                )
                val drafts = GoogleMessagesMigrationHelper.readSystemDrafts(appContext)

                _batchProgress.value = BatchOperationProgress(
                    title = title,
                    current = 3,
                    total = 5,
                    detail = if (isPersian) "بررسی گفتگوهای بایگانی‌شده سیستم..." else "Checking system archived threads..."
                )
                val archivedThreads = GoogleMessagesMigrationHelper.readSystemArchivedThreadAddresses(appContext)
                val defaultSimId = GoogleMessagesMigrationHelper.readSystemDefaultSmsSubscriptionId()

                _batchProgress.value = BatchOperationProgress(
                    title = title,
                    current = 4,
                    total = 5,
                    detail = if (isPersian) "ذخیره و همگام‌سازی..." else "Applying imported items..."
                )
                val (blocksAdded, draftsAdded, archivedAdded) = repository.importSystemDraftsAndBlocks(
                    blockedNumbers = blocked,
                    drafts = drafts,
                    archivedThreads = archivedThreads
                )
                var simApplied = false
                if (defaultSimId > 0) {
                    preferencesRepository.setDefaultSimSubscriptionId(defaultSimId)
                    simApplied = true
                }
                if (applySwipeDefaults) {
                    preferencesRepository.setSwipeStartToEndAction(SwipeRowAction.ARCHIVE)
                    preferencesRepository.setSwipeEndToStartAction(SwipeRowAction.DELETE)
                }
                preferencesRepository.setGoogleMessagesMigrationHandled(true)
                _batchProgress.value = BatchOperationProgress(
                    title = title,
                    current = 5,
                    total = 5,
                    detail = if (isPersian) "تکمیل همگام‌سازی گفتگوها..." else "Finalizing sync..."
                )
                refreshSystemState(forceReload = true)
                val bText = PhoneNumberUtilsExt.localizeDigits(blocksAdded.toString(), isPersian)
                val dText = PhoneNumberUtilsExt.localizeDigits(draftsAdded.toString(), isPersian)
                val aText = PhoneNumberUtilsExt.localizeDigits(archivedAdded.toString(), isPersian)
                val summary = if (isPersian) {
                    buildString {
                        append("انتقال انجام شد: ")
                        append("$aText بایگانی، ")
                        append("$bText مسدود، ")
                        append("$dText پیش‌نویس")
                        if (simApplied) append("، سیم‌کارت پیش‌فرض")
                        if (applySwipeDefaults) append(" و ژست‌های سوایپ")
                    }
                } else {
                    buildString {
                        append("Imported: ")
                        append("$aText archived, ")
                        append("$bText blocked, ")
                        append("$dText drafts")
                        if (simApplied) append(", default SIM")
                        if (applySwipeDefaults) append(" & swipe gestures")
                    }
                }
                _uiEvent.tryEmit(summary)
            } finally {
                _batchProgress.value = null
            }
        }
    }

    fun performBatchPin() {
        val selected = selectedThreadsFromInbox()
        if (selected.isEmpty()) return
        val shouldPin = selected.any { !it.isPinned }
        val isFa = isCurrentLocalePersian()
        val showProgress = selected.size >= 2
        val title = if (shouldPin) {
            if (isFa) "در حال سنجاق کردن گفتگوها..." else "Pinning conversations..."
        } else {
            if (isFa) "در حال برداشتن سنجاق..." else "Unpinning conversations..."
        }
        viewModelScope.launch {
            try {
                if (showProgress) {
                    _batchProgress.value = BatchOperationProgress(title = title, current = 0, total = selected.size)
                }
                selected.forEachIndexed { idx, thread ->
                    if (thread.isPinned != shouldPin) {
                        repository.togglePin(thread)
                    }
                    if (showProgress) {
                        _batchProgress.value = BatchOperationProgress(
                            title = title,
                            current = idx + 1,
                            total = selected.size,
                            detail = thread.displayName
                        )
                    }
                }
            } finally {
                if (showProgress) _batchProgress.value = null
            }
            clearSelection()
        }
    }

    fun performBatchArchive() {
        val selected = selectedThreadsFromInbox()
        if (selected.isEmpty()) return
        val isFa = isCurrentLocalePersian()
        val showProgress = selected.size >= 2
        val title = if (isFa) "در حال بایگانی گفتگوها..." else "Archiving conversations..."
        viewModelScope.launch {
            try {
                if (showProgress) {
                    _batchProgress.value = BatchOperationProgress(title = title, current = 0, total = selected.size)
                }
                selected.forEachIndexed { idx, thread ->
                    repository.setArchived(thread, true)
                    if (showProgress) {
                        _batchProgress.value = BatchOperationProgress(
                            title = title,
                            current = idx + 1,
                            total = selected.size,
                            detail = thread.displayName
                        )
                    }
                }
            } finally {
                if (showProgress) _batchProgress.value = null
            }
            clearSelection()
        }
    }

    fun performBatchMarkRead() {
        val selected = selectedThreadsFromInbox()
        if (selected.isEmpty()) return
        val isFa = isCurrentLocalePersian()
        val showProgress = selected.size >= 2
        val title = if (isFa) "در حال خوانده‌شده کردن گفتگوها..." else "Marking conversations as read..."
        viewModelScope.launch {
            try {
                if (showProgress) {
                    _batchProgress.value = BatchOperationProgress(title = title, current = 0, total = selected.size)
                }
                selected.forEachIndexed { idx, thread ->
                    repository.markThreadAsRead(thread.threadId)
                    if (showProgress) {
                        _batchProgress.value = BatchOperationProgress(
                            title = title,
                            current = idx + 1,
                            total = selected.size,
                            detail = thread.displayName
                        )
                    }
                }
            } finally {
                if (showProgress) _batchProgress.value = null
            }
            clearSelection()
        }
    }

    fun performBatchDelete(defaultSmsRequiredMsg: String) {
        val selected = selectedThreadsFromInbox()
        if (selected.isEmpty()) return
        val isFa = isCurrentLocalePersian()
        val showProgress = selected.size >= 2
        val title = if (isFa) "در حال انتقال گفتگوها به سطل زباله..." else "Moving conversations to Trash..."
        viewModelScope.launch {
            var anyFailed = false
            var movedCount = 0
            val activeThreadId = _activeConversationKey.value?.threadId
            var deletedActiveThread = false
            try {
                if (showProgress) {
                    _batchProgress.value = BatchOperationProgress(title = title, current = 0, total = selected.size)
                }
                selected.forEachIndexed { idx, thread ->
                    if (showProgress) {
                        _batchProgress.value = BatchOperationProgress(
                            title = title,
                            current = idx,
                            total = selected.size,
                            detail = thread.displayName
                        )
                    }
                    if (!repository.deleteThread(thread)) {
                        anyFailed = true
                    } else {
                        movedCount++
                        if (activeThreadId != null && activeThreadId == thread.threadId) {
                            deletedActiveThread = true
                        }
                    }
                    if (showProgress) {
                        _batchProgress.value = BatchOperationProgress(
                            title = title,
                            current = idx + 1,
                            total = selected.size,
                            detail = thread.displayName
                        )
                    }
                }
            } finally {
                if (showProgress) _batchProgress.value = null
            }
            if (deletedActiveThread) {
                closeConversation()
            }
            if (anyFailed) {
                _uiEvent.tryEmit(defaultSmsRequiredMsg)
            } else if (movedCount > 0) {
                val c = PhoneNumberUtilsExt.localizeDigits(movedCount.toString(), isFa)
                _uiEvent.tryEmit(
                    if (isFa) "$c گفتگو به سطل زباله منتقل شد"
                    else "$c conversation(s) moved to Trash"
                )
            }
            clearSelection()
        }
    }

    private fun selectedThreadsFromInbox(): List<ConversationThread> {
        val ids = _selectedThreadIds.value
        return allConversations.value.filter { it.threadId in ids }
    }

    // Preferences mutations
    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { preferencesRepository.setLanguage(language) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setDynamicColor(enabled) }
    }

    fun setDefaultSimSubscriptionId(subId: Int) {
        viewModelScope.launch { preferencesRepository.setDefaultSimSubscriptionId(subId) }
    }

    fun setVoiceEngineType(engine: VoiceEngineType) {
        viewModelScope.launch {
            preferencesRepository.setVoiceEngineType(engine)
            if (engine == VoiceEngineType.TELEGRAM_TINY_ASR) {
                ensureTinyAsrModelsReady(emitStatusToast = true)
            }
        }
    }

    fun setDefaultVoiceLocale(locale: VoiceDefaultLocale) {
        viewModelScope.launch {
            preferencesRepository.setDefaultVoiceLocale(locale)
            val updatedPrefs = preferences.value.copy(defaultVoiceLocale = locale)
            if (updatedPrefs.voiceEngineType == VoiceEngineType.TELEGRAM_TINY_ASR) {
                ensureTinyAsrModelsReady(prefs = updatedPrefs, emitStatusToast = true)
            }
        }
    }

    fun setTtsEngineType(engine: TtsEngineType) {
        viewModelScope.launch { preferencesRepository.setTtsEngineType(engine) }
    }

    fun setTtsSpeechRate(rate: Float) {
        viewModelScope.launch { preferencesRepository.setTtsSpeechRate(rate) }
    }

    fun setTtsSpeechPitch(pitch: Float) {
        viewModelScope.launch { preferencesRepository.setTtsSpeechPitch(pitch) }
    }

    fun setTtsVoiceGender(gender: TtsVoiceGenderPreference) {
        viewModelScope.launch {
            preferencesRepository.setTtsVoiceGender(gender)
            val targetGender = when (gender) {
                TtsVoiceGenderPreference.FEMALE -> TtsVoiceGender.FEMALE
                TtsVoiceGenderPreference.MALE -> TtsVoiceGender.MALE
                TtsVoiceGenderPreference.AUTO -> null
            }
            if (targetGender != null) {
                // Auto-select an already installed model of the chosen gender for each language if available
                TtsModelCatalog.modelsForLocale(VoiceLocale.PERSIAN)
                    .firstOrNull { it.gender == targetGender && ttsModelManager.isModelInstalled(it.id) }
                    ?.let { preferencesRepository.setActiveTtsPersianModelId(it.id) }
                TtsModelCatalog.modelsForLocale(VoiceLocale.ENGLISH)
                    .firstOrNull { it.gender == targetGender && ttsModelManager.isModelInstalled(it.id) }
                    ?.let { preferencesRepository.setActiveTtsEnglishModelId(it.id) }
            }
        }
    }

    fun setTtsVoicePersona(persona: TtsVoicePersona) {
        viewModelScope.launch { preferencesRepository.setTtsVoicePersona(persona) }
    }

    fun setTtsConversationalMode(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setTtsConversationalMode(enabled) }
    }

    fun setMessageTextScale(scale: Float) {
        viewModelScope.launch { preferencesRepository.setMessageTextScale(scale) }
    }

    fun setNotificationLockScreenPrivacy(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setNotificationLockScreenPrivacy(enabled) }
    }

    fun setAppIconBadgeEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAppIconBadgeEnabled(enabled) }
    }

    fun setAppBiometricLockEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAppBiometricLockEnabled(enabled) }
    }

    fun setAppLockHideAllNotifications(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAppLockHideAllNotifications(enabled) }
    }

    fun setAppLockAutoLockTimeoutSeconds(seconds: Int) {
        viewModelScope.launch { preferencesRepository.setAppLockAutoLockTimeoutSeconds(seconds) }
    }

    fun setConversationLocked(address: String, locked: Boolean, toastMsg: String? = null) {
        viewModelScope.launch {
            preferencesRepository.setConversationLocked(address, locked)
            if (!toastMsg.isNullOrBlank()) _uiEvent.tryEmit(toastMsg)
        }
    }

    fun setConversationLockedByKey(matchKey: String, locked: Boolean, toastMsg: String? = null) {
        viewModelScope.launch {
            preferencesRepository.setConversationLocked(matchKey, locked)
            if (!toastMsg.isNullOrBlank()) _uiEvent.tryEmit(toastMsg)
        }
    }

    fun performBatchToggleLock(isPersian: Boolean) {
        val selected = selectedThreadsFromInbox()
        if (selected.isEmpty()) return
        val prefs = preferences.value
        val shouldLock = selected.any { !prefs.isAddressLocked(it.address) }
        viewModelScope.launch {
            preferencesRepository.setConversationsLocked(selected.map { it.address }, shouldLock)
            clearSelection()
            val msg = if (shouldLock) {
                if (isPersian) "گفتگوهای انتخاب‌شده قفل شدند" else "Selected chats locked"
            } else {
                if (isPersian) "قفل گفتگوهای انتخاب‌شده برداشته شد" else "Selected chats unlocked"
            }
            _uiEvent.tryEmit(msg)
        }
    }

    fun clearAllLockedConversations(toastMsg: String? = null) {
        viewModelScope.launch {
            preferencesRepository.clearAllLockedConversations()
            if (!toastMsg.isNullOrBlank()) _uiEvent.tryEmit(toastMsg)
        }
    }

    fun setSwipeStartToEndAction(action: SwipeRowAction) {
        viewModelScope.launch { preferencesRepository.setSwipeStartToEndAction(action) }
    }

    fun setSwipeEndToStartAction(action: SwipeRowAction) {
        viewModelScope.launch { preferencesRepository.setSwipeEndToStartAction(action) }
    }

    fun downloadTtsModel(spec: TtsModelSpec, installedToast: String) {
        ttsModelManager.downloadModel(spec) {
            viewModelScope.launch {
                if (spec.locale == VoiceLocale.PERSIAN) {
                    preferencesRepository.setActiveTtsPersianModelId(spec.id)
                } else {
                    preferencesRepository.setActiveTtsEnglishModelId(spec.id)
                }
                syncGenderIfExplicitlyLocked(spec.gender)
                if (preferences.value.ttsEngineType == TtsEngineType.ANDROID_SYSTEM) {
                    preferencesRepository.setTtsEngineType(TtsEngineType.NEURAL_OFFLINE)
                }
                _uiEvent.tryEmit(installedToast)
            }
        }
    }

    fun pauseTtsModelDownload(modelId: String) {
        ttsModelManager.pauseDownload(modelId)
    }

    fun cancelTtsModelDownload(modelId: String) {
        ttsModelManager.cancelDownload(modelId)
    }

    fun activateTtsModel(spec: TtsModelSpec, activatedToast: String) {
        viewModelScope.launch {
            if (spec.locale == VoiceLocale.PERSIAN) {
                preferencesRepository.setActiveTtsPersianModelId(spec.id)
            } else {
                preferencesRepository.setActiveTtsEnglishModelId(spec.id)
            }
            syncGenderIfExplicitlyLocked(spec.gender)
            if (preferences.value.ttsEngineType == TtsEngineType.ANDROID_SYSTEM) {
                preferencesRepository.setTtsEngineType(TtsEngineType.NEURAL_OFFLINE)
            }
            _uiEvent.tryEmit(activatedToast)
        }
    }

    private suspend fun syncGenderIfExplicitlyLocked(modelGender: TtsVoiceGender) {
        val currentPref = preferences.value.ttsVoiceGender
        if (currentPref == TtsVoiceGenderPreference.AUTO) return
        val desiredPref = if (modelGender == TtsVoiceGender.FEMALE) {
            TtsVoiceGenderPreference.FEMALE
        } else {
            TtsVoiceGenderPreference.MALE
        }
        if (currentPref != desiredPref) {
            preferencesRepository.setTtsVoiceGender(desiredPref)
        }
    }

    fun deleteTtsModel(spec: TtsModelSpec, deletedToast: String) {
        SherpaNeuralTtsEngine.getInstance().evictModel(spec.id)
        ttsModelManager.deleteModel(spec.id)
        _uiEvent.tryEmit(deletedToast)
    }

    fun downloadVoiceModel(spec: VoiceModelSpec, installedToast: String) {
        voiceModelManager.downloadModel(spec) {
            viewModelScope.launch {
                if (spec.locale == VoiceLocale.PERSIAN) {
                    preferencesRepository.setActivePersianModelId(spec.id)
                } else {
                    preferencesRepository.setActiveEnglishModelId(spec.id)
                }
                val engine = if (spec.format == ModelEngineFormat.TINY_ASR_ONNX) {
                    VoiceEngineType.TELEGRAM_TINY_ASR
                } else {
                    VoiceEngineType.VOSK_OFFLINE
                }
                preferencesRepository.setVoiceEngineType(engine)
                _uiEvent.tryEmit(installedToast)
            }
        }
    }

    fun importTinyAsrZip(uri: Uri, successToast: String, failedToast: String) {
        voiceModelManager.importTinyAsrZipFromUri(
            context = appContext,
            uri = uri,
            targetModelId = com.example.voice.VoiceModelCatalog.TINY_ASR_FA_LOCAL_MODEL_ID
        ) { ok ->
            viewModelScope.launch {
                if (ok) {
                    preferencesRepository.setActivePersianModelId(
                        com.example.voice.VoiceModelCatalog.TINY_ASR_FA_LOCAL_MODEL_ID
                    )
                    preferencesRepository.setVoiceEngineType(VoiceEngineType.TELEGRAM_TINY_ASR)
                    _uiEvent.tryEmit(successToast)
                } else {
                    _uiEvent.tryEmit(failedToast)
                }
            }
        }
    }

    fun pauseVoiceModelDownload(modelId: String) {
        voiceModelManager.pauseDownload(modelId)
    }

    fun cancelVoiceModelDownload(modelId: String) {
        voiceModelManager.cancelDownload(modelId)
    }

    fun activateVoiceModel(spec: VoiceModelSpec, activatedToast: String) {
        viewModelScope.launch {
            if (spec.locale == VoiceLocale.PERSIAN) {
                preferencesRepository.setActivePersianModelId(spec.id)
            } else {
                preferencesRepository.setActiveEnglishModelId(spec.id)
            }
            val engine = if (spec.format == ModelEngineFormat.TINY_ASR_ONNX) {
                VoiceEngineType.TELEGRAM_TINY_ASR
            } else {
                VoiceEngineType.VOSK_OFFLINE
            }
            preferencesRepository.setVoiceEngineType(engine)
            _uiEvent.tryEmit(activatedToast)
        }
    }

    fun deleteVoiceModel(spec: VoiceModelSpec, deletedToast: String) {
        voiceModelManager.deleteModel(spec.id)
        _uiEvent.tryEmit(deletedToast)
    }

    // Peer-to-Peer Model Sharing (Wi-Fi mDNS/HTTP, Bluetooth RFCOMM, FileProvider / .avamodel import)
    fun shareVoiceModel(spec: VoiceModelSpec) {
        modelShareCoordinator.startSendingModel(
            ShareableModelInfo(
                kind = ShareableModelKind.VOICE_STT,
                modelId = spec.id,
                nameFa = spec.nameFa,
                nameEn = spec.nameEn,
                sizeMb = spec.sizeMb
            )
        )
    }

    fun shareTtsModel(spec: TtsModelSpec) {
        modelShareCoordinator.startSendingModel(
            ShareableModelInfo(
                kind = ShareableModelKind.NEURAL_TTS,
                modelId = spec.id,
                nameFa = spec.nameFa,
                nameEn = spec.nameEn,
                sizeMb = spec.sizeMb
            )
        )
    }

    fun openReceiveModelSheet() {
        modelShareCoordinator.openReceiveSheet()
    }

    fun refreshReceivePeers() {
        modelShareCoordinator.refreshReceivePeers()
    }

    fun refreshBluetoothShareState() {
        modelShareCoordinator.refreshBluetoothHostingIfSending()
    }

    fun receiveModelFromWifi(host: String, port: Int, label: String = "") {
        modelShareCoordinator.receiveFromWifiPeer(host, port, label)
    }

    fun receiveModelFromBluetooth(device: BluetoothPeerDevice) {
        modelShareCoordinator.receiveFromBluetoothDevice(device)
    }

    fun importModelFromUri(uri: Uri) {
        modelShareCoordinator.importFromFileUri(uri)
    }

    fun buildSystemShareIntent(chooserTitle: String): Intent? {
        return modelShareCoordinator.buildSystemShareIntentForActiveBundle(chooserTitle)
    }

    fun cancelActiveShareTransfer() {
        modelShareCoordinator.cancelActiveTransfer()
    }

    fun closeModelShare() {
        modelShareCoordinator.close()
    }

    private fun onSharedModelInstalled(result: InstalledBundleResult) {
        viewModelScope.launch {
            when (result.kind) {
                ShareableModelKind.VOICE_STT -> {
                    val spec = VoiceModelCatalog.findById(result.modelId)
                    if (spec != null) {
                        if (spec.locale == VoiceLocale.PERSIAN) {
                            preferencesRepository.setActivePersianModelId(spec.id)
                        } else {
                            preferencesRepository.setActiveEnglishModelId(spec.id)
                        }
                        preferencesRepository.setVoiceEngineType(VoiceEngineType.VOSK_OFFLINE)
                    }
                }
                ShareableModelKind.NEURAL_TTS -> {
                    val spec = TtsModelCatalog.findById(result.modelId)
                    if (spec != null) {
                        if (spec.locale == VoiceLocale.PERSIAN) {
                            preferencesRepository.setActiveTtsPersianModelId(spec.id)
                        } else {
                            preferencesRepository.setActiveTtsEnglishModelId(spec.id)
                        }
                        syncGenderIfExplicitlyLocked(spec.gender)
                        if (preferences.value.ttsEngineType == TtsEngineType.ANDROID_SYSTEM) {
                            preferencesRepository.setTtsEngineType(TtsEngineType.NEURAL_OFFLINE)
                        }
                    }
                }
            }
            val isFa = when (preferences.value.language) {
                AppLanguage.PERSIAN -> true
                AppLanguage.ENGLISH -> false
                AppLanguage.SYSTEM -> {
                    val lang = Locale.getDefault().language.lowercase(Locale.US)
                    lang == "fa" || lang == "per" || lang == "fas"
                }
            }
            val strings = if (isFa) FaStrings else EnStrings
            _uiEvent.tryEmit(strings.modelShareReceivedToast)
        }
    }

    override fun onCleared() {
        modelShareCoordinator.close()
        super.onCleared()
    }

    fun emitFeedback(message: String) {
        _uiEvent.tryEmit(message)
    }
}
