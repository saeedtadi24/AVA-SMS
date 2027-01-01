package com.example.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.telephony.DefaultSmsHelper
import com.example.model.ConversationThread
import com.example.model.CustomCategoryRule
import com.example.model.ScheduledSmsStatus
import com.example.model.SmsCategory
import com.example.model.TtsEngineType
import com.example.model.VoiceEngineType
import com.example.ui.components.ArchiveFeedbackBanner
import com.example.ui.components.ArchiveFeedbackBannerState
import com.example.ui.accounting.PersonalAccountingScreen
import com.example.security.BiometricCapability
import com.example.security.BiometricLockManager
import com.example.ui.components.BackupImportReportDialog
import com.example.ui.components.BatchProgressDialog
import com.example.ui.components.CustomCategoryManagerSheet
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ExpiredOtpCleanerSheet
import com.example.ui.components.IncomingSmsHeadsUpBanner
import com.example.ui.components.LockedConversationPlaceholder
import com.example.ui.components.ManageLockedConversationsDialog
import com.example.ui.components.ModelShareDialog
import com.example.ui.components.OfflineBackupSheet
import com.example.ui.components.OfflineToolsHubSheet
import com.example.ui.components.SpamBlockerSheet
import com.example.ui.components.StarredMessagesBottomSheet
import com.example.ui.screens.ArchivedScreen
import com.example.ui.screens.ConversationScreen
import com.example.ui.screens.GoogleMessagesMigrationDialog
import com.example.ui.screens.InboxScreen
import com.example.ui.screens.NewMessageScreen
import com.example.ui.screens.ScheduledScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SettingsTab
import com.example.ui.screens.TrashScreen
import com.example.ui.viewmodel.AvaSmsViewModel
import com.example.util.BackupFormat
import com.example.util.BackupImportReport
import com.example.util.LocalAppStrings
import com.example.util.OfflineBackupExporter
import com.example.util.OfflineSmsBackupManager
import com.example.util.PhoneNumberUtilsExt
import com.example.util.smartFeatureStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MainDestination {
    INBOX,
    SCHEDULED,
    ARCHIVED,
    TRASH
}

private enum class NavOverlay {
    NONE,
    NEW_MESSAGE,
    TRASH,
    SETTINGS,
    BANK_INSIGHTS,
    OFFLINE_TOOLS,
    STARRED,
    CATEGORY_MANAGER,
    SPAM_BLOCKER,
    OTP_CLEANER
}

private data class NavSnapshot(
    val destination: MainDestination,
    val settingsTab: SettingsTab,
    val overlay: NavOverlay = NavOverlay.NONE,
    val conversationAddress: String? = null,
    val conversationDisplayName: String? = null,
    val conversationThreadId: Long? = null
)

@Composable
fun AvaSmsApp(
    viewModel: AvaSmsViewModel,
    onMarkAppUnlocked: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val strings = LocalAppStrings.current
    val fStrings = remember(strings.isPersian) { smartFeatureStrings(strings.isPersian) }
    val coroutineScope = rememberCoroutineScope()

    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val isDefaultSmsApp by viewModel.isDefaultSmsApp.collectAsStateWithLifecycle()
    val hasReadSmsPermission by viewModel.hasReadSmsPermission.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val selectedCategoryKey by viewModel.selectedCategoryKey.collectAsStateWithLifecycle()
    val categoryRules by viewModel.categoryRules.collectAsStateWithLifecycle()
    val categoryUnreadCounts by viewModel.categoryUnreadCounts.collectAsStateWithLifecycle()
    val categoryUnreadCountsByKey by viewModel.categoryUnreadCountsByKey.collectAsStateWithLifecycle()
    val activeSearchFilters by viewModel.activeSearchFilters.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val inboxThreads by viewModel.inboxThreads.collectAsStateWithLifecycle()
    val archivedThreads by viewModel.archivedThreads.collectAsStateWithLifecycle()
    val blockedRules by viewModel.blockedRules.collectAsStateWithLifecycle()
    val blockedThreads by viewModel.blockedThreads.collectAsStateWithLifecycle()
    val expiredOtps by viewModel.expiredOtps.collectAsStateWithLifecycle()
    val isScanningOtps by viewModel.isScanningOtps.collectAsStateWithLifecycle()
    val selectedThreadIds by viewModel.selectedThreadIds.collectAsStateWithLifecycle()
    val activeSims by viewModel.activeSims.collectAsStateWithLifecycle()
    val selectedSimId by viewModel.selectedSimId.collectAsStateWithLifecycle()
    val activeConversation by viewModel.activeConversation.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val scheduledMessages by viewModel.scheduledMessages.collectAsStateWithLifecycle()
    val quickTemplates by viewModel.quickTemplates.collectAsStateWithLifecycle()
    val starredMessages by viewModel.starredMessages.collectAsStateWithLifecycle()
    val starredMessageIds by viewModel.starredMessageIds.collectAsStateWithLifecycle()
    val voiceModelStates by viewModel.voiceModelStates.collectAsStateWithLifecycle()
    val voiceModelsStorageBytes by viewModel.voiceModelsStorageBytes.collectAsStateWithLifecycle()
    val ttsModelStates by viewModel.ttsModelStates.collectAsStateWithLifecycle()
    val ttsModelsStorageBytes by viewModel.ttsModelsStorageBytes.collectAsStateWithLifecycle()
    val modelShareState by viewModel.modelShareState.collectAsStateWithLifecycle()
    val isInitialInboxLoading by viewModel.isInitialInboxLoading.collectAsStateWithLifecycle()
    val incomingBanner by viewModel.incomingBanner.collectAsStateWithLifecycle()
    val pendingExternalShare by viewModel.pendingExternalShare.collectAsStateWithLifecycle()
    val draftThreadsCount by viewModel.draftThreadsCount.collectAsStateWithLifecycle()
    val trashMessages by viewModel.trashMessages.collectAsStateWithLifecycle()
    val trashCount by viewModel.trashCount.collectAsStateWithLifecycle()
    val showGoogleMessagesMigrationPrompt by viewModel.showGoogleMessagesMigrationPrompt.collectAsStateWithLifecycle()
    val allConversations by viewModel.allConversations.collectAsStateWithLifecycle()
    val batchProgress by viewModel.batchProgress.collectAsStateWithLifecycle()
    val hostActivity = context as? FragmentActivity

    val tinyAsrZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importTinyAsrZip(
                uri = uri,
                successToast = if (strings.isPersian) "مدل تلگرام TinyASR با موفقیت وارد و فعال شد" else "Telegram TinyASR model imported and activated",
                failedToast = if (strings.isPersian) "فایل ZIP معتبر نبود (نیازمند encoder/decoder/joiner و tokens.txt)" else "Invalid ZIP (needs encoder/decoder/joiner ONNX & tokens.txt)"
            )
        }
    }

    // Hoisted LazyListState so returning from any conversation preserves exact scroll position
    val inboxListState = rememberLazyListState()

    var currentDestination by rememberSaveable { mutableStateOf(MainDestination.INBOX) }
    var showNewMessage by rememberSaveable { mutableStateOf(false) }
    var showStarredVault by rememberSaveable { mutableStateOf(false) }
    var showOfflineToolsHub by rememberSaveable { mutableStateOf(false) }
    var showCategoryManager by rememberSaveable { mutableStateOf(false) }
    var showSpamBlocker by rememberSaveable { mutableStateOf(false) }
    var showOtpCleaner by rememberSaveable { mutableStateOf(false) }
    var showBankInsights by rememberSaveable { mutableStateOf(false) }
    var showTrashScreen by rememberSaveable { mutableStateOf(false) }
    var showSettingsScreen by rememberSaveable { mutableStateOf(false) }
    var showManageLockedChats by rememberSaveable { mutableStateOf(false) }
    var showBackupSheet by rememberSaveable { mutableStateOf(false) }
    var isBackupBusy by remember { mutableStateOf(false) }
    var backupImportReport by remember { mutableStateOf<BackupImportReport?>(null) }
    val unlockedConversationKeys = remember { mutableStateListOf<String>() }

    var archiveBannerState by remember { mutableStateOf<ArchiveFeedbackBannerState?>(null) }
    var highlightedInboxThreadId by remember { mutableStateOf<Long?>(null) }
    var requestedSettingsTab by remember { mutableStateOf(SettingsTab.GENERAL) }
    var requestedSettingsTabTrigger by remember { mutableStateOf(0) }
    val navBackStack = remember { mutableStateListOf<NavSnapshot>() }

    fun currentOverlay(): NavOverlay = when {
        showSettingsScreen -> NavOverlay.SETTINGS
        showBankInsights -> NavOverlay.BANK_INSIGHTS
        showTrashScreen -> NavOverlay.TRASH
        showNewMessage -> NavOverlay.NEW_MESSAGE
        showCategoryManager -> NavOverlay.CATEGORY_MANAGER
        showSpamBlocker -> NavOverlay.SPAM_BLOCKER
        showOtpCleaner -> NavOverlay.OTP_CLEANER
        showStarredVault -> NavOverlay.STARRED
        showOfflineToolsHub -> NavOverlay.OFFLINE_TOOLS
        else -> NavOverlay.NONE
    }

    fun applyOverlay(overlay: NavOverlay) {
        showNewMessage = overlay == NavOverlay.NEW_MESSAGE
        showTrashScreen = overlay == NavOverlay.TRASH
        showSettingsScreen = overlay == NavOverlay.SETTINGS
        showBankInsights = overlay == NavOverlay.BANK_INSIGHTS
        showOfflineToolsHub = overlay == NavOverlay.OFFLINE_TOOLS
        showStarredVault = overlay == NavOverlay.STARRED
        showCategoryManager = overlay == NavOverlay.CATEGORY_MANAGER
        showSpamBlocker = overlay == NavOverlay.SPAM_BLOCKER
        showOtpCleaner = overlay == NavOverlay.OTP_CLEANER
    }

    fun captureSnapshot(): NavSnapshot = NavSnapshot(
        destination = currentDestination,
        settingsTab = requestedSettingsTab,
        overlay = currentOverlay(),
        conversationAddress = activeConversation?.address,
        conversationDisplayName = activeConversation?.displayName,
        conversationThreadId = activeConversation?.threadId
    )

    fun pushBackSnapshot(snapshot: NavSnapshot = captureSnapshot()) {
        if (navBackStack.lastOrNull() != snapshot) {
            if (navBackStack.size >= 40) {
                navBackStack.removeAt(0)
            }
            navBackStack.add(snapshot)
        }
    }

    fun clearUnlockedKeyForAddress(address: String?) {
        if (!address.isNullOrBlank()) {
            val key = PhoneNumberUtilsExt.matchKey(address)
            unlockedConversationKeys.removeAll { it == key }
        }
    }

    fun markKeyUnlockedForAddress(address: String) {
        val key = PhoneNumberUtilsExt.matchKey(address)
        if (key.isNotBlank() && key !in unlockedConversationKeys) {
            unlockedConversationKeys.add(key)
        }
    }

    fun requireBiometric(
        title: String,
        subtitle: String,
        onSuccess: () -> Unit
    ) {
        val act = hostActivity
        if (act == null || BiometricLockManager.checkCapability(context) != BiometricCapability.AVAILABLE) {
            viewModel.emitFeedback(
                if (strings.isPersian) {
                    "ابتدا اثر انگشت یا قفل صفحه گوشی را در تنظیمات سیستم فعال کنید."
                } else {
                    "Please enroll biometrics or a screen lock in device settings first."
                }
            )
            return
        }
        BiometricLockManager.authenticate(
            activity = act,
            title = title,
            subtitle = subtitle,
            onSuccess = onSuccess,
            onError = { msg, cancelled ->
                if (!cancelled && !msg.isNullOrBlank()) {
                    viewModel.emitFeedback(msg)
                }
            }
        )
    }

    fun openConversationWithLockCheck(
        address: String,
        displayName: String,
        openAction: () -> Unit
    ) {
        val key = PhoneNumberUtilsExt.matchKey(address)
        val mustPrompt = address.isNotBlank() &&
            preferences.isAddressLocked(address) &&
            key !in unlockedConversationKeys
        if (mustPrompt) {
            requireBiometric(
                title = if (strings.isPersian) "گفتگوی قفل‌شده" else "Locked Conversation",
                subtitle = if (strings.isPersian) {
                    "برای مشاهده پیام‌های «$displayName» تأیید هویت کنید"
                } else {
                    "Authenticate to view \"$displayName\""
                },
                onSuccess = {
                    markKeyUnlockedForAddress(address)
                    pushBackSnapshot()
                    openAction()
                }
            )
        } else {
            pushBackSnapshot()
            openAction()
        }
    }

    val handleAppBiometricLockChange: (Boolean) -> Unit = { enabled ->
        if (enabled) {
            requireBiometric(
                title = if (strings.isPersian) "فعال‌سازی قفل برنامه" else "Enable App Lock",
                subtitle = if (strings.isPersian) {
                    "برای قفل کردن AVA SMS با اثر انگشت تأیید هویت کنید"
                } else {
                    "Verify your identity to enable biometric app lock"
                },
                onSuccess = {
                    onMarkAppUnlocked()
                    viewModel.setAppBiometricLockEnabled(true)
                    viewModel.emitFeedback(
                        if (strings.isPersian) {
                            "قفل برنامه فعال شد و نمایش متن اعلان‌ها مخفی می‌گردد"
                        } else {
                            "Biometric app lock enabled; notification previews hidden"
                        }
                    )
                }
            )
        } else {
            requireBiometric(
                title = if (strings.isPersian) "غیرفعال‌سازی قفل برنامه" else "Disable App Lock",
                subtitle = if (strings.isPersian) {
                    "برای برداشتن قفل برنامه تأیید هویت کنید"
                } else {
                    "Verify your identity to disable biometric app lock"
                },
                onSuccess = {
                    viewModel.setAppBiometricLockEnabled(false)
                    viewModel.emitFeedback(
                        if (strings.isPersian) "قفل برنامه غیرفعال شد" else "Biometric app lock disabled"
                    )
                }
            )
        }
    }

    val handleToggleConversationLock: (String, String) -> Unit = { address, _ ->
        val isLocked = preferences.isAddressLocked(address)
        if (isLocked) {
            requireBiometric(
                title = if (strings.isPersian) "حذف قفل گفتگو" else "Unlock Conversation",
                subtitle = if (strings.isPersian) {
                    "برای برداشتن قفل این گفتگو تأیید هویت کنید"
                } else {
                    "Verify your identity to remove the lock from this chat"
                },
                onSuccess = {
                    viewModel.setConversationLocked(
                        address = address,
                        locked = false,
                        toastMsg = if (strings.isPersian) "قفل گفتگو برداشته شد" else "Chat unlocked"
                    )
                }
            )
        } else {
            markKeyUnlockedForAddress(address)
            viewModel.setConversationLocked(
                address = address,
                locked = true,
                toastMsg = if (strings.isPersian) {
                    "گفتگو با اثر انگشت قفل شد"
                } else {
                    "Chat locked with biometrics"
                }
            )
        }
    }

    val handleBatchToggleLock: () -> Unit = {
        val selected = inboxThreads.filter { it.threadId in selectedThreadIds }
        val willLock = selected.any { !preferences.isAddressLocked(it.address) }
        if (willLock || selected.isEmpty()) {
            viewModel.performBatchToggleLock(strings.isPersian)
        } else {
            requireBiometric(
                title = if (strings.isPersian) "باز کردن گفتگوهای قفل‌شده" else "Unlock Selected Chats",
                subtitle = if (strings.isPersian) {
                    "برای برداشتن قفل گفتگوهای انتخاب‌شده تأیید هویت کنید"
                } else {
                    "Verify your identity to unlock the selected chats"
                },
                onSuccess = {
                    viewModel.performBatchToggleLock(strings.isPersian)
                }
            )
        }
    }

    fun navigateToDestination(dest: MainDestination, closeConvIfDifferent: Boolean = false) {
        val overlay = currentOverlay()
        if (dest != currentDestination || overlay != NavOverlay.NONE || (closeConvIfDifferent && activeConversation != null)) {
            pushBackSnapshot()
            currentDestination = dest
            applyOverlay(NavOverlay.NONE)
            if (closeConvIfDifferent && activeConversation != null) {
                clearUnlockedKeyForAddress(activeConversation?.address)
                viewModel.closeConversation()
            }
        }
    }

    fun openOverlay(overlay: NavOverlay) {
        if (currentOverlay() != overlay) {
            pushBackSnapshot()
            applyOverlay(overlay)
        }
    }

    fun navigateToSettingsTab(tab: SettingsTab) {
        if (showSettingsScreen && tab != requestedSettingsTab) {
            pushBackSnapshot()
            requestedSettingsTab = tab
        }
    }

    val openConversationTracked: (() -> Unit) -> Unit = { openAction ->
        pushBackSnapshot()
        openAction()
    }

    val navigateBack: () -> Unit = {
        val previousOpenAddress = activeConversation?.address
        if (pendingExternalShare != null) {
            viewModel.cancelPendingExternalShare()
            if (navBackStack.isNotEmpty()) {
                val prev = navBackStack.removeAt(navBackStack.lastIndex)
                currentDestination = prev.destination
                requestedSettingsTab = prev.settingsTab
                requestedSettingsTabTrigger += 1
                applyOverlay(prev.overlay)
                val addr = prev.conversationAddress
                if (!addr.isNullOrBlank()) {
                    if (PhoneNumberUtilsExt.matchKey(addr) != PhoneNumberUtilsExt.matchKey(previousOpenAddress.orEmpty())) {
                        clearUnlockedKeyForAddress(previousOpenAddress)
                    }
                    viewModel.openConversationByAddress(
                        address = addr,
                        displayName = prev.conversationDisplayName.orEmpty(),
                        preferredThreadId = prev.conversationThreadId ?: -1L
                    )
                } else if (activeConversation != null) {
                    clearUnlockedKeyForAddress(previousOpenAddress)
                    viewModel.closeConversation()
                }
            } else {
                applyOverlay(NavOverlay.NONE)
            }
        } else if (navBackStack.isNotEmpty()) {
            val prev = navBackStack.removeAt(navBackStack.lastIndex)
            currentDestination = prev.destination
            requestedSettingsTab = prev.settingsTab
            requestedSettingsTabTrigger += 1
            applyOverlay(prev.overlay)
            val addr = prev.conversationAddress
            if (!addr.isNullOrBlank()) {
                if (PhoneNumberUtilsExt.matchKey(addr) != PhoneNumberUtilsExt.matchKey(previousOpenAddress.orEmpty())) {
                    clearUnlockedKeyForAddress(previousOpenAddress)
                }
                viewModel.openConversationByAddress(
                    address = addr,
                    displayName = prev.conversationDisplayName.orEmpty(),
                    preferredThreadId = prev.conversationThreadId ?: -1L
                )
            } else if (activeConversation != null) {
                clearUnlockedKeyForAddress(previousOpenAddress)
                viewModel.closeConversation()
            }
        } else {
            when {
                currentOverlay() != NavOverlay.NONE -> applyOverlay(NavOverlay.NONE)
                activeConversation != null -> {
                    clearUnlockedKeyForAddress(previousOpenAddress)
                    viewModel.closeConversation()
                }
                currentDestination != MainDestination.INBOX -> currentDestination = MainDestination.INBOX
            }
        }
    }

    val canNavigateBack = navBackStack.isNotEmpty() ||
        currentOverlay() != NavOverlay.NONE ||
        pendingExternalShare != null ||
        activeConversation != null ||
        currentDestination != MainDestination.INBOX

    BackHandler(enabled = canNavigateBack) {
        navigateBack()
    }

    LaunchedEffect(pendingExternalShare?.eventId) {
        val pending = pendingExternalShare
        if (pending != null) {
            if (!pending.isForward) {
                pushBackSnapshot()
            }
            currentDestination = MainDestination.INBOX
            applyOverlay(NavOverlay.NONE)
        }
    }

    LaunchedEffect(highlightedInboxThreadId) {
        if (highlightedInboxThreadId != null) {
            delay(2600L)
            highlightedInboxThreadId = null
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.uiEvent.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val archiveThreadWithBanner: (ConversationThread) -> Unit = { thread ->
        viewModel.setArchived(thread, true)
        archiveBannerState = ArchiveFeedbackBannerState(
            threads = listOf(thread),
            movedToArchive = true
        )
    }

    val unarchiveThreadWithBanner: (ConversationThread) -> Unit = { thread ->
        viewModel.setArchived(thread, false)
        archiveBannerState = ArchiveFeedbackBannerState(
            threads = listOf(thread),
            movedToArchive = false
        )
    }

    val batchArchiveWithBanner: () -> Unit = {
        val selected = inboxThreads.filter { it.threadId in selectedThreadIds }
        viewModel.performBatchArchive()
        if (selected.isNotEmpty()) {
            archiveBannerState = ArchiveFeedbackBannerState(
                threads = selected,
                movedToArchive = true
            )
        }
    }

    val openVoiceSettingsTab: (Boolean) -> Unit = { shouldCloseConversation ->
        pushBackSnapshot()
        if (shouldCloseConversation) {
            viewModel.closeConversation()
        }
        applyOverlay(NavOverlay.SETTINGS)
        requestedSettingsTab = SettingsTab.VOICE_TYPING
        requestedSettingsTabTrigger += 1
    }

    val swipePinWithFeedback: (ConversationThread) -> Unit = { thread ->
        val wasPinned = thread.isPinned
        viewModel.togglePin(thread)
        viewModel.emitFeedback(if (wasPinned) fStrings.swipeUnpinnedToast else fStrings.swipePinnedToast)
    }

    val swipeToggleReadWithFeedback: (ConversationThread) -> Unit = { thread ->
        viewModel.toggleReadStatus(
            thread = thread,
            markedReadToast = fStrings.swipeMarkedReadToast,
            markedUnreadToast = fStrings.swipeMarkedUnreadToast,
            defaultSmsRequiredMsg = strings.defaultSmsRequiredAction
        )
    }

    val exportJsonBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(BackupFormat.JSON.mimeType)
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                isBackupBusy = true
                try {
                    val (json, summary) = viewModel.buildFullBackup(BackupFormat.JSON)
                    val ok = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(json.toByteArray(Charsets.UTF_8))
                                out.flush()
                            } != null
                        }.getOrDefault(false)
                    }
                    if (ok) {
                        val msgCount = PhoneNumberUtilsExt.localizeDigits(summary.messageCount.toString(), strings.isPersian)
                        val schCount = PhoneNumberUtilsExt.localizeDigits(summary.scheduledCount.toString(), strings.isPersian)
                        viewModel.emitFeedback(
                            if (strings.isPersian) {
                                "خروجی JSON ذخیره شد ($msgCount پیامک، $schCount زمان‌بندی‌شده)"
                            } else {
                                "JSON backup saved ($msgCount SMS, $schCount scheduled)"
                            }
                        )
                    } else {
                        viewModel.emitFeedback(fStrings.offlineBackupError)
                    }
                } finally {
                    isBackupBusy = false
                }
            }
        }
    }

    val exportCsvBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(BackupFormat.CSV.mimeType)
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                isBackupBusy = true
                try {
                    val (csv, summary) = viewModel.buildFullBackup(BackupFormat.CSV)
                    val ok = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(csv.toByteArray(Charsets.UTF_8))
                                out.flush()
                            } != null
                        }.getOrDefault(false)
                    }
                    if (ok) {
                        val msgCount = PhoneNumberUtilsExt.localizeDigits(summary.messageCount.toString(), strings.isPersian)
                        val schCount = PhoneNumberUtilsExt.localizeDigits(summary.scheduledCount.toString(), strings.isPersian)
                        viewModel.emitFeedback(
                            if (strings.isPersian) {
                                "خروجی CSV ذخیره شد ($msgCount پیامک، $schCount زمان‌بندی‌شده)"
                            } else {
                                "CSV backup saved ($msgCount SMS, $schCount scheduled)"
                            }
                        )
                    } else {
                        viewModel.emitFeedback(fStrings.offlineBackupError)
                    }
                } finally {
                    isBackupBusy = false
                }
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                isBackupBusy = true
                try {
                    val fileName = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.query(
                                uri,
                                arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                                null,
                                null,
                                null
                            )?.use { c ->
                                if (c.moveToFirst()) c.getString(0) else null
                            }
                        }.getOrNull()
                    }
                    val rawContent = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                                it.readText()
                            }
                        }.getOrNull()
                    }
                    if (rawContent.isNullOrBlank()) {
                        viewModel.emitFeedback(
                            if (strings.isPersian) "خواندن فایل پشتیبان ناموفق بود" else "Could not read backup file"
                        )
                        return@launch
                    }
                    val result = viewModel.importFullBackup(rawContent, fileName)
                    result.onSuccess { report ->
                        showBackupSheet = false
                        backupImportReport = report
                    }.onFailure {
                        viewModel.emitFeedback(
                            if (strings.isPersian) "قالب فایل پشتیبان معتبر نیست (JSON یا CSV)" else "Invalid backup file format (JSON or CSV)"
                        )
                    }
                } finally {
                    isBackupBusy = false
                }
            }
        }
    }

    val triggerExportJson: () -> Unit = {
        val fileName = OfflineSmsBackupManager.buildSuggestedBackupFileName(BackupFormat.JSON)
        runCatching { exportJsonBackupLauncher.launch(fileName) }
            .onFailure { viewModel.emitFeedback(fStrings.offlineBackupError) }
    }

    val triggerExportCsv: () -> Unit = {
        val fileName = OfflineSmsBackupManager.buildSuggestedBackupFileName(BackupFormat.CSV)
        runCatching { exportCsvBackupLauncher.launch(fileName) }
            .onFailure { viewModel.emitFeedback(fStrings.offlineBackupError) }
    }

    val triggerImportBackup: () -> Unit = {
        runCatching {
            importBackupLauncher.launch(
                arrayOf(
                    "application/json",
                    "text/csv",
                    "text/comma-separated-values",
                    "text/plain",
                    "*/*"
                )
            )
        }.onFailure {
            viewModel.emitFeedback(
                if (strings.isPersian) "باز کردن انتخاب‌گر فایل انجام نشد" else "Failed to open file picker"
            )
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshSystemState()
    }

    val defaultSmsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.refreshSystemState()
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.emitFeedback(strings.defaultSmsActive)
        }
    }

    val requestDefaultSms: () -> Unit = {
        viewModel.rememberCurrentDefaultSmsPackageBeforeSwitch()
        val intent = DefaultSmsHelper.createSetDefaultSmsIntent(context)
        if (intent != null) {
            runCatching { defaultSmsLauncher.launch(intent) }
        }
    }

    val requestPermissions: () -> Unit = {
        permissionLauncher.launch(DefaultSmsHelper.requiredRuntimePermissions())
    }

    val pendingScheduledCount = remember(scheduledMessages) {
        scheduledMessages.count { it.status == ScheduledSmsStatus.PENDING }
    }
    val totalUnread = categoryUnreadCountsByKey[SmsCategory.ALL.name]
        ?: categoryUnreadCounts[SmsCategory.ALL]
        ?: 0

    batchProgress?.let { progress ->
        BatchProgressDialog(progress = progress)
    }

    if (showGoogleMessagesMigrationPrompt) {
        GoogleMessagesMigrationDialog(
            onConfirmImport = { applySwipeDefaults ->
                viewModel.runGoogleMessagesMigration(
                    applySwipeDefaults = applySwipeDefaults,
                    isPersian = strings.isPersian
                )
            },
            onDismiss = viewModel::dismissGoogleMessagesMigrationPrompt
        )
    }

    if (showSettingsScreen) {
        SettingsScreen(
            preferences = preferences,
            activeSims = activeSims,
            isDefaultSmsApp = isDefaultSmsApp,
            voiceModelStates = voiceModelStates,
            voiceModelsStorageBytes = voiceModelsStorageBytes,
            ttsModelStates = ttsModelStates,
            ttsModelsStorageBytes = ttsModelsStorageBytes,
            onLanguageChange = viewModel::setLanguage,
            onThemeModeChange = viewModel::setThemeMode,
            onDynamicColorChange = viewModel::setDynamicColor,
            onDefaultSimChange = viewModel::setDefaultSimSubscriptionId,
            onVoiceEngineChange = viewModel::setVoiceEngineType,
            onDefaultVoiceLocaleChange = viewModel::setDefaultVoiceLocale,
            onDownloadVoiceModel = { spec ->
                viewModel.downloadVoiceModel(spec, strings.settingsVoiceModelInstalledToast)
            },
            onPauseVoiceModelDownload = viewModel::pauseVoiceModelDownload,
            onCancelVoiceModelDownload = viewModel::cancelVoiceModelDownload,
            onActivateVoiceModel = { spec ->
                viewModel.activateVoiceModel(spec, strings.settingsVoiceModelActivatedToast)
            },
            onDeleteVoiceModel = { spec ->
                viewModel.deleteVoiceModel(spec, strings.settingsVoiceModelDeletedToast)
            },
            onShareVoiceModel = viewModel::shareVoiceModel,
            onTtsEngineChange = viewModel::setTtsEngineType,
            onTtsSpeechRateChange = viewModel::setTtsSpeechRate,
            onTtsSpeechPitchChange = viewModel::setTtsSpeechPitch,
            onTtsVoiceGenderChange = viewModel::setTtsVoiceGender,
            onTtsVoicePersonaChange = viewModel::setTtsVoicePersona,
            onTtsConversationalModeChange = viewModel::setTtsConversationalMode,
            onDownloadTtsModel = { spec ->
                viewModel.downloadTtsModel(spec, strings.settingsTtsModelInstalledToast)
            },
            onPauseTtsModelDownload = viewModel::pauseTtsModelDownload,
            onCancelTtsModelDownload = viewModel::cancelTtsModelDownload,
            onActivateTtsModel = { spec ->
                viewModel.activateTtsModel(spec, strings.settingsTtsModelActivatedToast)
            },
            onDeleteTtsModel = { spec ->
                viewModel.deleteTtsModel(spec, strings.settingsTtsModelDeletedToast)
            },
            onShareTtsModel = viewModel::shareTtsModel,
            onOpenReceiveModel = viewModel::openReceiveModelSheet,
            onSetDefaultSmsClick = requestDefaultSms,
            onNotificationLockScreenPrivacyChange = viewModel::setNotificationLockScreenPrivacy,
            onAppIconBadgeChange = viewModel::setAppIconBadgeEnabled,
            onSwipeStartToEndActionChange = viewModel::setSwipeStartToEndAction,
            onSwipeEndToStartActionChange = viewModel::setSwipeEndToStartAction,
            initialTab = requestedSettingsTab,
            initialTabTrigger = requestedSettingsTabTrigger,
            onTabSelected = ::navigateToSettingsTab,
            deviceContacts = remember(contacts) { contacts.map { it.name to it.phoneNumber } },
            trashCount = trashCount,
            onTrashAutoDeleteChange = viewModel::setTrashAutoDeleteEnabled,
            onTrashRetentionDaysChange = viewModel::setTrashRetentionDays,
            onOpenTrash = {
                applyOverlay(NavOverlay.NONE)
                currentDestination = MainDestination.TRASH
            },
            onOpenGoogleMessagesMigration = viewModel::triggerGoogleMessagesMigrationPrompt,
            onAppBiometricLockChange = handleAppBiometricLockChange,
            onAppLockHideAllNotificationsChange = viewModel::setAppLockHideAllNotifications,
            onAppLockAutoLockTimeoutChange = viewModel::setAppLockAutoLockTimeoutSeconds,
            onOpenManageLockedChats = { showManageLockedChats = true },
            onImportTinyAsrZip = { tinyAsrZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*")) },
            isBackupBusy = isBackupBusy,
            onExportBackupJson = triggerExportJson,
            onExportBackupCsv = triggerExportCsv,
            onImportBackupFile = triggerImportBackup,
            showBackButton = true,
            onBack = navigateBack,
            onFeedback = viewModel::emitFeedback,
            modifier = modifier
        )
        backupImportReport?.let { report ->
            BackupImportReportDialog(
                report = report,
                onDismiss = { backupImportReport = null }
            )
        }
        return
    }

    if (showBankInsights) {
        PersonalAccountingScreen(
            onOpenOriginalSms = { entry ->
                val addr = entry.smsAddress
                val label = entry.bankOrAccountName.ifBlank { entry.title }
                if (!addr.isNullOrBlank()) {
                    openConversationWithLockCheck(addr, label) {
                        applyOverlay(NavOverlay.NONE)
                        currentDestination = MainDestination.INBOX
                        viewModel.openConversationByAddress(
                            address = addr,
                            displayName = label,
                            jumpToMessageId = entry.smsMessageId,
                            preferredThreadId = entry.smsThreadId ?: -1L
                        )
                    }
                } else {
                    pushBackSnapshot()
                    applyOverlay(NavOverlay.NONE)
                    currentDestination = MainDestination.INBOX
                }
            },
            onBack = navigateBack,
            modifier = modifier
        )
        return
    }

    if (showTrashScreen) {
        TrashScreen(
            items = trashMessages,
            autoDeleteEnabled = preferences.trashAutoDeleteEnabled,
            retentionDays = preferences.trashRetentionDays,
            isDefaultSmsApp = isDefaultSmsApp,
            lockedConversationKeys = preferences.lockedConversationKeys,
            onAutoDeleteChange = viewModel::setTrashAutoDeleteEnabled,
            onRetentionDaysChange = viewModel::setTrashRetentionDays,
            onRestoreItem = { item ->
                viewModel.restoreTrashItem(
                    item = item,
                    successMsg = if (strings.isPersian) "پیامک بازیابی شد" else "Message restored",
                    failedMsg = strings.defaultSmsRequiredAction
                )
            },
            onRestoreGroup = { groupId ->
                viewModel.restoreTrashGroup(
                    groupId = groupId,
                    successFormat = if (strings.isPersian) "%s پیامک بازیابی شد" else "Restored %s message(s)",
                    failedMsg = strings.defaultSmsRequiredAction
                )
            },
            onDeleteForever = viewModel::permanentlyDeleteTrashItem,
            onEmptyTrash = {
                viewModel.emptyTrash(
                    doneMsg = if (strings.isPersian) "سطل زباله خالی شد" else "Trash emptied"
                )
            },
            onBack = navigateBack,
            showBackButton = true,
            modifier = modifier
        )
        return
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp

        if (isExpanded) {
            // Adaptive Tablet / Foldable Layout: NavigationRail + Canonical List-Detail
            Scaffold(
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .navigationBarsPadding()
                            .imePadding()
                    )
                },
                containerColor = MaterialTheme.colorScheme.surface
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        MainDestination.entries.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navigateToDestination(dest)
                                },
                                icon = {
                                    DestinationIcon(
                                        destination = dest,
                                        selected = selected,
                                        totalUnread = totalUnread,
                                        pendingScheduled = pendingScheduledCount,
                                        archivedCount = archivedThreads.size,
                                        trashCount = trashCount
                                    )
                                },
                                label = { Text(destinationLabel(dest, strings)) },
                                modifier = Modifier.testTag("nav_rail_${dest.name.lowercase()}")
                            )
                        }
                    }

                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Primary pane
                    val showSplitDetail = currentDestination == MainDestination.INBOX ||
                        currentDestination == MainDestination.ARCHIVED

                    Box(
                        modifier = if (showSplitDetail) {
                            Modifier
                                .width(380.dp)
                                .fillMaxHeight()
                        } else {
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        }
                    ) {
                        when {
                            showNewMessage || pendingExternalShare != null -> NewMessageScreen(
                                contacts = contacts,
                                sharedContent = pendingExternalShare,
                                recentThreads = inboxThreads,
                                onBack = navigateBack,
                                onSelectRecipient = { addr, name ->
                                    applyOverlay(NavOverlay.NONE)
                                    if (pendingExternalShare != null) {
                                        viewModel.applySharedContentToRecipient(addr, name)
                                    } else {
                                        viewModel.openConversationByAddress(addr, name)
                                    }
                                }
                            )
                            currentDestination == MainDestination.INBOX -> InboxScreen(
                                threads = inboxThreads,
                                activeSims = activeSims,
                                selectedCategory = selectedCategory,
                                unreadCounts = categoryUnreadCounts,
                                searchQuery = searchQuery,
                                isDefaultSmsApp = isDefaultSmsApp,
                                hasReadSmsPermission = hasReadSmsPermission,
                                isInitialLoading = isInitialInboxLoading,
                                starredCount = starredMessages.size,
                                selectedThreadIds = selectedThreadIds,
                                activeThreadId = activeConversation?.threadId,
                                listState = inboxListState,
                                categoryRules = categoryRules,
                                selectedCategoryKey = selectedCategoryKey,
                                unreadCountsByKey = categoryUnreadCountsByKey,
                                draftThreadsCount = draftThreadsCount,
                                activeSearchFilters = activeSearchFilters,
                                onCategorySelected = viewModel::selectCategory,
                                onCategoryKeySelected = viewModel::selectCategoryKey,
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onToggleSearchFilter = viewModel::toggleSearchFilter,
                                onClearSearchFilters = viewModel::clearSearchFilters,
                                onThreadClick = { thread ->
                                    if (selectedThreadIds.isNotEmpty()) {
                                        viewModel.toggleThreadSelection(thread.threadId)
                                    } else {
                                        openConversationWithLockCheck(thread.address, thread.displayName) {
                                            viewModel.openConversation(thread)
                                        }
                                    }
                                },
                                onThreadLongClick = { viewModel.toggleThreadSelection(it.threadId) },
                                lockedConversationKeys = preferences.lockedConversationKeys,
                                onBatchToggleLock = handleBatchToggleLock,
                                swipeRightAction = preferences.swipeStartToEndAction,
                                swipeLeftAction = preferences.swipeEndToStartAction,
                                onSwipeArchive = archiveThreadWithBanner,
                                onSwipeDelete = { viewModel.deleteThread(it, strings.defaultSmsRequiredAction) },
                                onSwipePin = swipePinWithFeedback,
                                onSwipeToggleRead = swipeToggleReadWithFeedback,
                                onNewMessageClick = { openOverlay(NavOverlay.NEW_MESSAGE) },
                                onSetDefaultSmsClick = requestDefaultSms,
                                onGrantPermissionsClick = requestPermissions,
                                onClearSelection = viewModel::clearSelection,
                                onToggleSelectAll = {
                                    viewModel.toggleSelectAllThreads(inboxThreads.map { it.threadId })
                                },
                                onBatchPin = viewModel::performBatchPin,
                                onBatchArchive = batchArchiveWithBanner,
                                onBatchMarkRead = viewModel::performBatchMarkRead,
                                onBatchDelete = { viewModel.performBatchDelete(strings.defaultSmsRequiredAction) },
                                onOpenStarred = { openOverlay(NavOverlay.STARRED) },
                                onOpenOfflineTools = { openOverlay(NavOverlay.OFFLINE_TOOLS) },
                                onOpenCategoryManager = { openOverlay(NavOverlay.CATEGORY_MANAGER) },
                                onOpenSettings = { openOverlay(NavOverlay.SETTINGS) },
                                archivedCount = archivedThreads.size,
                                latestArchivedSender = archivedThreads.firstOrNull()?.displayName.orEmpty(),
                                highlightedThreadId = highlightedInboxThreadId,
                                onOpenArchived = { navigateToDestination(MainDestination.ARCHIVED) },
                                trashCount = trashCount,
                                onOpenTrash = { navigateToDestination(MainDestination.TRASH) }
                            )
                            currentDestination == MainDestination.ARCHIVED -> ArchivedScreen(
                                archivedThreads = archivedThreads,
                                activeSims = activeSims,
                                lockedConversationKeys = preferences.lockedConversationKeys,
                                onThreadClick = { thread ->
                                    openConversationWithLockCheck(thread.address, thread.displayName) {
                                        viewModel.openConversation(thread)
                                    }
                                },
                                onUnarchive = unarchiveThreadWithBanner
                            )
                            currentDestination == MainDestination.SCHEDULED -> ScheduledScreen(
                                scheduledItems = scheduledMessages,
                                activeSims = activeSims,
                                onSendNow = { viewModel.sendScheduledNow(it, strings.statusFailed) },
                                onCancel = viewModel::cancelScheduledSms,
                                onEditScheduled = { id, newBody, newMillis ->
                                    viewModel.updateScheduledSms(
                                        id = id,
                                        body = newBody,
                                        scheduledAtMillis = newMillis,
                                        successMessage = if (strings.isPersian) "پیامک زمان‌بندی‌شده ویرایش شد" else "Scheduled message updated"
                                    )
                                },
                                onOpenConversation = { item ->
                                    openConversationWithLockCheck(item.recipientAddress, item.recipientName) {
                                        currentDestination = MainDestination.INBOX
                                        viewModel.openConversationByAddress(item.recipientAddress, item.recipientName)
                                    }
                                },
                                onCopyMessage = {
                                    viewModel.emitFeedback(if (strings.isPersian) "متن پیامک کپی شد" else "Message copied")
                                }
                            )
                            currentDestination == MainDestination.TRASH -> TrashScreen(
                                items = trashMessages,
                                autoDeleteEnabled = preferences.trashAutoDeleteEnabled,
                                retentionDays = preferences.trashRetentionDays,
                                isDefaultSmsApp = isDefaultSmsApp,
                                lockedConversationKeys = preferences.lockedConversationKeys,
                                onAutoDeleteChange = viewModel::setTrashAutoDeleteEnabled,
                                onRetentionDaysChange = viewModel::setTrashRetentionDays,
                                onRestoreItem = { item ->
                                    viewModel.restoreTrashItem(
                                        item = item,
                                        successMsg = if (strings.isPersian) "پیامک بازیابی شد" else "Message restored",
                                        failedMsg = strings.defaultSmsRequiredAction
                                    )
                                },
                                onRestoreGroup = { groupId ->
                                    viewModel.restoreTrashGroup(
                                        groupId = groupId,
                                        successFormat = if (strings.isPersian) "%s پیامک بازیابی شد" else "Restored %s message(s)",
                                        failedMsg = strings.defaultSmsRequiredAction
                                    )
                                },
                                onDeleteForever = viewModel::permanentlyDeleteTrashItem,
                                onEmptyTrash = {
                                    viewModel.emptyTrash(
                                        doneMsg = if (strings.isPersian) "سطل زباله خالی شد" else "Trash emptied"
                                    )
                                },
                                onBack = navigateBack,
                                showBackButton = false
                            )
                        }
                    }

                    if (showSplitDetail) {
                        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center
                        ) {
                            val active = activeConversation
                            if (active != null) {
                                val isActiveLocked = preferences.isAddressLocked(active.address)
                                val isActiveSessionUnlocked = PhoneNumberUtilsExt.matchKey(active.address) in unlockedConversationKeys
                                if (isActiveLocked && !isActiveSessionUnlocked) {
                                    LockedConversationPlaceholder(
                                        displayName = active.displayName,
                                        onUnlockClick = {
                                            requireBiometric(
                                                title = if (strings.isPersian) "گفتگوی قفل‌شده" else "Locked Conversation",
                                                subtitle = if (strings.isPersian) {
                                                    "برای مشاهده پیام‌های «${active.displayName}» تأیید هویت کنید"
                                                } else {
                                                    "Authenticate to view \"${active.displayName}\""
                                                },
                                                onSuccess = { markKeyUnlockedForAddress(active.address) }
                                            )
                                        }
                                    )
                                } else {
                                    ConversationPaneHost(
                                        viewModel = viewModel,
                                        active = active,
                                        preferences = preferences,
                                        categoryRules = categoryRules,
                                        voiceModelStates = voiceModelStates,
                                        ttsModelStates = ttsModelStates,
                                        quickTemplates = quickTemplates,
                                        starredMessages = starredMessages,
                                        starredMessageIds = starredMessageIds,
                                        activeSims = activeSims,
                                        selectedSimId = selectedSimId,
                                        showBackButton = false,
                                        isConversationLocked = isActiveLocked,
                                        onToggleConversationLock = {
                                            handleToggleConversationLock(active.address, active.displayName)
                                        },
                                        onToggleArchiveThread = { thread ->
                                            if (thread.isArchived) {
                                                unarchiveThreadWithBanner(thread)
                                            } else {
                                                archiveThreadWithBanner(thread)
                                            }
                                        },
                                        onOpenVoiceSettings = {
                                            openVoiceSettingsTab(false)
                                        },
                                        onForwardMessage = { forwardedText ->
                                            if (forwardedText.isNotBlank()) {
                                                pushBackSnapshot()
                                                viewModel.startForwardMessage(forwardedText)
                                            }
                                        },
                                        onBack = navigateBack
                                    )
                                }
                            } else {
                                EmptyStateView(
                                    title = strings.appName,
                                    subtitle = strings.selectConversationPrompt,
                                    icon = Icons.Outlined.Forum
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Mobile Compact Layout
            val active = activeConversation
            Scaffold(
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .navigationBarsPadding()
                            .imePadding()
                    )
                },
                containerColor = MaterialTheme.colorScheme.surface,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (active == null && !showNewMessage && pendingExternalShare == null) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            MainDestination.entries.forEach { dest ->
                                val selected = currentDestination == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToDestination(dest, closeConvIfDifferent = true) },
                                    icon = {
                                        DestinationIcon(
                                            destination = dest,
                                            selected = selected,
                                            totalUnread = totalUnread,
                                            pendingScheduled = pendingScheduledCount,
                                            archivedCount = archivedThreads.size,
                                            trashCount = trashCount
                                        )
                                    },
                                    label = { Text(destinationLabel(dest, strings)) },
                                    modifier = Modifier.testTag("nav_bar_${dest.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = innerPadding.calculateBottomPadding())
                ) {
                    when {
                        active != null -> {
                            val isActiveLocked = preferences.isAddressLocked(active.address)
                            val isActiveSessionUnlocked = PhoneNumberUtilsExt.matchKey(active.address) in unlockedConversationKeys
                            if (isActiveLocked && !isActiveSessionUnlocked) {
                                LockedConversationPlaceholder(
                                    displayName = active.displayName,
                                    onUnlockClick = {
                                        requireBiometric(
                                            title = if (strings.isPersian) "گفتگوی قفل‌شده" else "Locked Conversation",
                                            subtitle = if (strings.isPersian) {
                                                "برای مشاهده پیام‌های «${active.displayName}» تأیید هویت کنید"
                                            } else {
                                                "Authenticate to view \"${active.displayName}\""
                                            },
                                            onSuccess = { markKeyUnlockedForAddress(active.address) }
                                        )
                                    }
                                )
                            } else {
                                ConversationPaneHost(
                                    viewModel = viewModel,
                                    active = active,
                                    preferences = preferences,
                                    categoryRules = categoryRules,
                                    voiceModelStates = voiceModelStates,
                                    ttsModelStates = ttsModelStates,
                                    quickTemplates = quickTemplates,
                                    starredMessages = starredMessages,
                                    starredMessageIds = starredMessageIds,
                                    activeSims = activeSims,
                                    selectedSimId = selectedSimId,
                                    showBackButton = true,
                                    isConversationLocked = isActiveLocked,
                                    onToggleConversationLock = {
                                        handleToggleConversationLock(active.address, active.displayName)
                                    },
                                    onToggleArchiveThread = { thread ->
                                        if (thread.isArchived) {
                                            unarchiveThreadWithBanner(thread)
                                        } else {
                                            archiveThreadWithBanner(thread)
                                        }
                                    },
                                    onOpenVoiceSettings = {
                                        openVoiceSettingsTab(true)
                                    },
                                    onForwardMessage = { forwardedText ->
                                        if (forwardedText.isNotBlank()) {
                                            pushBackSnapshot()
                                            viewModel.startForwardMessage(forwardedText)
                                        }
                                    },
                                    onBack = navigateBack
                                )
                            }
                        }
                        showNewMessage || pendingExternalShare != null -> NewMessageScreen(
                            contacts = contacts,
                            sharedContent = pendingExternalShare,
                            recentThreads = inboxThreads,
                            onBack = navigateBack,
                            onSelectRecipient = { addr, name ->
                                applyOverlay(NavOverlay.NONE)
                                if (pendingExternalShare != null) {
                                    viewModel.applySharedContentToRecipient(addr, name)
                                } else {
                                    viewModel.openConversationByAddress(addr, name)
                                }
                            }
                        )
                        currentDestination == MainDestination.INBOX -> InboxScreen(
                            threads = inboxThreads,
                            activeSims = activeSims,
                            selectedCategory = selectedCategory,
                            unreadCounts = categoryUnreadCounts,
                            searchQuery = searchQuery,
                            isDefaultSmsApp = isDefaultSmsApp,
                            hasReadSmsPermission = hasReadSmsPermission,
                            isInitialLoading = isInitialInboxLoading,
                            starredCount = starredMessages.size,
                            selectedThreadIds = selectedThreadIds,
                            listState = inboxListState,
                            categoryRules = categoryRules,
                            selectedCategoryKey = selectedCategoryKey,
                            unreadCountsByKey = categoryUnreadCountsByKey,
                            draftThreadsCount = draftThreadsCount,
                            activeSearchFilters = activeSearchFilters,
                            onCategorySelected = viewModel::selectCategory,
                            onCategoryKeySelected = viewModel::selectCategoryKey,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onToggleSearchFilter = viewModel::toggleSearchFilter,
                            onClearSearchFilters = viewModel::clearSearchFilters,
                            onThreadClick = { thread ->
                                if (selectedThreadIds.isNotEmpty()) {
                                    viewModel.toggleThreadSelection(thread.threadId)
                                } else {
                                    openConversationWithLockCheck(thread.address, thread.displayName) {
                                        viewModel.openConversation(thread)
                                    }
                                }
                            },
                            onThreadLongClick = { viewModel.toggleThreadSelection(it.threadId) },
                            lockedConversationKeys = preferences.lockedConversationKeys,
                            onBatchToggleLock = handleBatchToggleLock,
                            swipeRightAction = preferences.swipeStartToEndAction,
                            swipeLeftAction = preferences.swipeEndToStartAction,
                            onSwipeArchive = archiveThreadWithBanner,
                            onSwipeDelete = { viewModel.deleteThread(it, strings.defaultSmsRequiredAction) },
                            onSwipePin = swipePinWithFeedback,
                            onSwipeToggleRead = swipeToggleReadWithFeedback,
                            onNewMessageClick = { openOverlay(NavOverlay.NEW_MESSAGE) },
                            onSetDefaultSmsClick = requestDefaultSms,
                            onGrantPermissionsClick = requestPermissions,
                            onClearSelection = viewModel::clearSelection,
                            onToggleSelectAll = {
                                viewModel.toggleSelectAllThreads(inboxThreads.map { it.threadId })
                            },
                            onBatchPin = viewModel::performBatchPin,
                            onBatchArchive = batchArchiveWithBanner,
                            onBatchMarkRead = viewModel::performBatchMarkRead,
                            onBatchDelete = { viewModel.performBatchDelete(strings.defaultSmsRequiredAction) },
                            onOpenStarred = { openOverlay(NavOverlay.STARRED) },
                            onOpenOfflineTools = { openOverlay(NavOverlay.OFFLINE_TOOLS) },
                            onOpenCategoryManager = { openOverlay(NavOverlay.CATEGORY_MANAGER) },
                            onOpenSettings = { openOverlay(NavOverlay.SETTINGS) },
                            archivedCount = archivedThreads.size,
                            latestArchivedSender = archivedThreads.firstOrNull()?.displayName.orEmpty(),
                            highlightedThreadId = highlightedInboxThreadId,
                            onOpenArchived = { navigateToDestination(MainDestination.ARCHIVED) },
                            trashCount = trashCount,
                            onOpenTrash = { navigateToDestination(MainDestination.TRASH) }
                        )
                        currentDestination == MainDestination.SCHEDULED -> ScheduledScreen(
                            scheduledItems = scheduledMessages,
                            activeSims = activeSims,
                            onSendNow = { viewModel.sendScheduledNow(it, strings.statusFailed) },
                            onCancel = viewModel::cancelScheduledSms,
                            onEditScheduled = { id, newBody, newMillis ->
                                viewModel.updateScheduledSms(
                                    id = id,
                                    body = newBody,
                                    scheduledAtMillis = newMillis,
                                    successMessage = if (strings.isPersian) "پیامک زمان‌بندی‌شده ویرایش شد" else "Scheduled message updated"
                                )
                            },
                            onOpenConversation = { item ->
                                openConversationWithLockCheck(item.recipientAddress, item.recipientName) {
                                    currentDestination = MainDestination.INBOX
                                    viewModel.openConversationByAddress(item.recipientAddress, item.recipientName)
                                }
                            },
                            onCopyMessage = {
                                viewModel.emitFeedback(if (strings.isPersian) "متن پیامک کپی شد" else "Message copied")
                            }
                        )
                        currentDestination == MainDestination.ARCHIVED -> ArchivedScreen(
                            archivedThreads = archivedThreads,
                            activeSims = activeSims,
                            lockedConversationKeys = preferences.lockedConversationKeys,
                            onThreadClick = { thread ->
                                openConversationWithLockCheck(thread.address, thread.displayName) {
                                    viewModel.openConversation(thread)
                                }
                            },
                            onUnarchive = unarchiveThreadWithBanner
                        )
                        currentDestination == MainDestination.TRASH -> TrashScreen(
                            items = trashMessages,
                            autoDeleteEnabled = preferences.trashAutoDeleteEnabled,
                            retentionDays = preferences.trashRetentionDays,
                            isDefaultSmsApp = isDefaultSmsApp,
                            lockedConversationKeys = preferences.lockedConversationKeys,
                            onAutoDeleteChange = viewModel::setTrashAutoDeleteEnabled,
                            onRetentionDaysChange = viewModel::setTrashRetentionDays,
                            onRestoreItem = { item ->
                                viewModel.restoreTrashItem(
                                    item = item,
                                    successMsg = if (strings.isPersian) "پیامک بازیابی شد" else "Message restored",
                                    failedMsg = strings.defaultSmsRequiredAction
                                )
                            },
                            onRestoreGroup = { groupId ->
                                viewModel.restoreTrashGroup(
                                    groupId = groupId,
                                    successFormat = if (strings.isPersian) "%s پیامک بازیابی شد" else "Restored %s message(s)",
                                    failedMsg = strings.defaultSmsRequiredAction
                                )
                            },
                            onDeleteForever = viewModel::permanentlyDeleteTrashItem,
                            onEmptyTrash = {
                                viewModel.emptyTrash(
                                    doneMsg = if (strings.isPersian) "سطل زباله خالی شد" else "Trash emptied"
                                )
                            },
                            onBack = navigateBack,
                            showBackButton = false
                        )
                    }
                }
            }
        }

        // Live In-App Heads-Up Banner for incoming SMS from other conversations while AVA SMS is open
        IncomingSmsHeadsUpBanner(
            event = incomingBanner,
            lockedConversationKeys = preferences.lockedConversationKeys,
            onOpenConversation = { event ->
                openConversationWithLockCheck(event.address, event.senderName.ifBlank { event.address }) {
                    currentDestination = MainDestination.INBOX
                    applyOverlay(NavOverlay.NONE)
                    viewModel.openConversationFromBanner(event)
                }
            },
            onCopyOtp = { event, otp ->
                clipboard.setText(AnnotatedString(otp))
                viewModel.markThreadReadById(event.threadId, event.address)
                viewModel.dismissIncomingBanner()
                val localizedOtp = PhoneNumberUtilsExt.localizeDigits(otp, strings.isPersian)
                viewModel.emitFeedback(
                    if (strings.isPersian) "کد $localizedOtp کپی شد" else "Copied: $otp"
                )
            },
            onDismiss = viewModel::dismissIncomingBanner,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // High-contrast floating confirmation banner for Archive & Unarchive (never covered by FAB/bottom bar)
        ArchiveFeedbackBanner(
            state = if (incomingBanner == null) archiveBannerState else null,
            onUndo = { banner ->
                banner.threads.forEach { thread ->
                    viewModel.setArchived(thread, !banner.movedToArchive)
                }
                if (banner.movedToArchive) {
                    highlightedInboxThreadId = banner.primaryThread?.threadId
                }
                archiveBannerState = null
            },
            onViewDestination = { banner ->
                viewModel.closeConversation()
                showNewMessage = false
                if (banner.movedToArchive) {
                    currentDestination = MainDestination.ARCHIVED
                } else {
                    currentDestination = MainDestination.INBOX
                    highlightedInboxThreadId = banner.primaryThread?.threadId
                }
                archiveBannerState = null
            },
            onDismiss = { archiveBannerState = null },
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    if (showOfflineToolsHub) {
        OfflineToolsHubSheet(
            starredCount = starredMessages.size,
            blockedCount = blockedRules.size,
            onOpenCategories = {
                openOverlay(NavOverlay.CATEGORY_MANAGER)
            },
            onOpenBankInsights = {
                openOverlay(NavOverlay.BANK_INSIGHTS)
            },
            onOpenOtpCleaner = {
                openOverlay(NavOverlay.OTP_CLEANER)
            },
            onOpenSpamBlocker = {
                openOverlay(NavOverlay.SPAM_BLOCKER)
            },
            onOpenStarred = {
                openOverlay(NavOverlay.STARRED)
            },
            onExportOfflineBackup = {
                applyOverlay(NavOverlay.NONE)
                showBackupSheet = true
            },
            onDismiss = navigateBack
        )
    }

    if (showCategoryManager) {
        CustomCategoryManagerSheet(
            rules = categoryRules,
            onSaveRule = { rule ->
                viewModel.saveCategoryRule(rule, fStrings.categorySavedToast)
            },
            onDeleteCustomRule = { id ->
                viewModel.deleteCustomCategoryRule(id, fStrings.categoryDeletedToast)
            },
            onDismiss = navigateBack
        )
    }

    if (showSpamBlocker) {
        SpamBlockerSheet(
            blockedRules = blockedRules,
            blockedThreads = blockedThreads,
            lockedConversationKeys = preferences.lockedConversationKeys,
            onAddRule = { value, isKeyword ->
                viewModel.addBlockedRule(value, isKeyword)
            },
            onRemoveRule = viewModel::removeBlockedRule,
            onOpenBlockedThread = { thread ->
                openConversationWithLockCheck(thread.address, thread.displayName) {
                    applyOverlay(NavOverlay.NONE)
                    currentDestination = MainDestination.INBOX
                    viewModel.openConversation(thread)
                }
            },
            onDismiss = navigateBack
        )
    }

    if (showOtpCleaner) {
        ExpiredOtpCleanerSheet(
            expiredOtps = expiredOtps,
            isScanning = isScanningOtps,
            isDefaultSmsApp = isDefaultSmsApp,
            onScan = viewModel::scanExpiredOtps,
            onCleanAll = { ids, olderThanHours ->
                viewModel.cleanExpiredOtps(
                    messageIds = ids,
                    olderThanHours = olderThanHours,
                    defaultSmsRequiredMsg = strings.defaultSmsRequiredAction,
                    cleanedFormat = fStrings.otpCleanedToastFormat,
                    isPersian = strings.isPersian
                )
            },
            onDismiss = navigateBack
        )
    }

    if (showStarredVault) {
        StarredMessagesBottomSheet(
            title = strings.starredMessagesTitle,
            starredItems = starredMessages,
            lockedConversationKeys = preferences.lockedConversationKeys,
            onCopyText = { body ->
                clipboard.setText(AnnotatedString(body))
                viewModel.emitFeedback(strings.messageCopied)
            },
            onRemoveStar = viewModel::removeStarredMessage,
            onOpenConversation = { item ->
                openConversationWithLockCheck(item.address, item.displayName.ifBlank { item.address }) {
                    applyOverlay(NavOverlay.NONE)
                    currentDestination = MainDestination.INBOX
                    viewModel.openConversationFromStarred(item)
                }
            },
            onDismiss = navigateBack
        )
    }

    ModelShareDialog(
        state = modelShareState,
        onRefreshPeers = viewModel::refreshReceivePeers,
        onRefreshBluetoothState = viewModel::refreshBluetoothShareState,
        onReceiveFromWifi = viewModel::receiveModelFromWifi,
        onReceiveFromBluetooth = viewModel::receiveModelFromBluetooth,
        onImportFromUri = viewModel::importModelFromUri,
        onBuildSystemShareIntent = viewModel::buildSystemShareIntent,
        onCancelTransfer = viewModel::cancelActiveShareTransfer,
        onDismiss = viewModel::closeModelShare,
        onFeedback = viewModel::emitFeedback
    )

    if (showManageLockedChats) {
        ManageLockedConversationsDialog(
            lockedKeys = preferences.lockedConversationKeys,
            allThreads = allConversations,
            onUnlockKey = { key ->
                requireBiometric(
                    title = if (strings.isPersian) "حذف قفل گفتگو" else "Unlock Conversation",
                    subtitle = if (strings.isPersian) {
                        "برای برداشتن قفل این گفتگو تأیید هویت کنید"
                    } else {
                        "Verify your identity to remove this lock"
                    },
                    onSuccess = {
                        viewModel.setConversationLockedByKey(
                            matchKey = key,
                            locked = false,
                            toastMsg = if (strings.isPersian) "قفل گفتگو برداشته شد" else "Chat unlocked"
                        )
                    }
                )
            },
            onUnlockAll = {
                requireBiometric(
                    title = if (strings.isPersian) "باز کردن همه گفتگوها" else "Unlock All Chats",
                    subtitle = if (strings.isPersian) {
                        "برای برداشتن قفل همه گفتگوها تأیید هویت کنید"
                    } else {
                        "Verify your identity to unlock all chats"
                    },
                    onSuccess = {
                        viewModel.clearAllLockedConversations(
                            toastMsg = if (strings.isPersian) "قفل همه گفتگوها برداشته شد" else "All chats unlocked"
                        )
                        showManageLockedChats = false
                    }
                )
            },
            onDismiss = { showManageLockedChats = false }
        )
    }

    if (showBackupSheet) {
        OfflineBackupSheet(
            conversationCount = allConversations.size,
            scheduledCount = scheduledMessages.size,
            isDefaultSmsApp = isDefaultSmsApp,
            isBusy = isBackupBusy,
            onExportJson = {
                showBackupSheet = false
                triggerExportJson()
            },
            onExportCsv = {
                showBackupSheet = false
                triggerExportCsv()
            },
            onImportFile = {
                triggerImportBackup()
            },
            onDismiss = { showBackupSheet = false }
        )
    }

    backupImportReport?.let { report ->
        BackupImportReportDialog(
            report = report,
            onDismiss = { backupImportReport = null }
        )
    }
}

@Composable
private fun ConversationPaneHost(
    viewModel: AvaSmsViewModel,
    active: com.example.ui.viewmodel.ActiveConversationUiState,
    preferences: com.example.model.UserPreferences,
    categoryRules: List<CustomCategoryRule>,
    voiceModelStates: Map<String, com.example.voice.ModelInstallState>,
    ttsModelStates: Map<String, com.example.voice.ModelInstallState>,
    quickTemplates: List<com.example.model.QuickTemplateItem>,
    starredMessages: List<com.example.model.StarredMessageItem>,
    starredMessageIds: Set<Long>,
    activeSims: List<com.example.model.SimInfo>,
    selectedSimId: Int,
    showBackButton: Boolean,
    isConversationLocked: Boolean = false,
    onToggleConversationLock: () -> Unit = {},
    onToggleArchiveThread: (ConversationThread) -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onForwardMessage: (String) -> Unit = {},
    onBack: () -> Unit = viewModel::closeConversation
) {
    val strings = LocalAppStrings.current
    val fStrings = remember(strings.isPersian) { smartFeatureStrings(strings.isPersian) }
    val allConversations by viewModel.allConversations.collectAsStateWithLifecycle()
    val activeAttachments by viewModel.activeAttachments.collectAsStateWithLifecycle()
    val matchingThread = remember(allConversations, active.threadId, active.address) {
        allConversations.firstOrNull { it.threadId == active.threadId }
    }
    val starredInThisChat = remember(starredMessages, active.threadId, active.address) {
        val activeMatchKey = PhoneNumberUtilsExt.matchKey(active.address)
        starredMessages.filter {
            (active.threadId > 0L && it.threadId == active.threadId) ||
                PhoneNumberUtilsExt.matchKey(it.address) == activeMatchKey
        }
    }

    ConversationScreen(
        state = active,
        preferences = preferences,
        voiceModelStates = voiceModelStates,
        ttsModelStates = ttsModelStates,
        quickTemplates = quickTemplates,
        starredMessageIds = starredMessageIds,
        starredMessagesInChat = starredInThisChat,
        activeSims = activeSims,
        selectedSimId = selectedSimId,
        showBackButton = showBackButton,
        onBack = onBack,
        onSelectSim = viewModel::selectSim,
        onSendMessage = { body ->
            viewModel.sendSms(active.address, body, strings.statusFailed, clearDraft = true)
        },
        onSendReactionMessage = { body ->
            viewModel.sendSms(active.address, body, strings.statusFailed, clearDraft = false)
        },
        onScheduleMessage = { body, triggerAt ->
            viewModel.scheduleSms(
                address = active.address,
                recipientName = active.displayName,
                body = body,
                scheduledAtMillis = triggerAt,
                successMessage = strings.scheduledSuccess
            )
        },
        onCancelScheduled = viewModel::cancelScheduledSms,
        onSendScheduledNow = { viewModel.sendScheduledNow(it, strings.statusFailed) },
        onTogglePin = {
            matchingThread?.let { viewModel.togglePin(it) }
        },
        onToggleArchive = {
            matchingThread?.let(onToggleArchiveThread)
        },
        onSetCategory = { category ->
            matchingThread?.let { viewModel.setManualCategory(it, category) }
        },
        categoryRules = categoryRules,
        onSetCustomCategory = { customId ->
            matchingThread?.let { viewModel.setManualCustomCategory(it, customId) }
        },
        onToggleBlockSender = {
            viewModel.toggleBlockSender(
                address = active.address,
                blockedToast = fStrings.senderBlockedToast,
                unblockedToast = fStrings.senderUnblockedToast
            )
        },
        isConversationLocked = isConversationLocked,
        onToggleConversationLock = onToggleConversationLock,
        onDeleteThread = {
            matchingThread?.let { viewModel.deleteThread(it, strings.defaultSmsRequiredAction) }
        },
        onDeleteMessage = { msgId ->
            viewModel.deleteMessage(msgId, strings.defaultSmsRequiredAction)
        },
        onDeleteMessages = { ids ->
            viewModel.deleteMessages(ids, strings.defaultSmsRequiredAction)
        },
        onSetMessagesStarred = { msgs, shouldStar ->
            viewModel.setMessagesStarred(
                messages = msgs,
                shouldStar = shouldStar,
                displayName = active.displayName,
                toastMsg = if (shouldStar) strings.messageStarredToast else strings.messageUnstarredToast
            )
        },
        onQuickDownloadVoiceModel = { spec ->
            viewModel.downloadVoiceModel(spec, strings.settingsVoiceModelInstalledToast)
        },
        onCancelVoiceModelDownload = viewModel::cancelVoiceModelDownload,
        onSwitchToStandardVoiceEngine = {
            viewModel.setVoiceEngineType(VoiceEngineType.ANDROID_STANDARD)
        },
        onQuickDownloadTtsModel = { spec ->
            viewModel.downloadTtsModel(spec, strings.settingsTtsModelInstalledToast)
        },
        onCancelTtsModelDownload = viewModel::cancelTtsModelDownload,
        onSwitchToSystemTtsEngine = {
            viewModel.setTtsEngineType(TtsEngineType.ANDROID_SYSTEM)
        },
        onOpenVoiceSettings = onOpenVoiceSettings,
        onTtsSpeechRateChange = viewModel::setTtsSpeechRate,
        onMessageTextScaleChange = viewModel::setMessageTextScale,
        onSaveDraft = { draftText ->
            viewModel.saveConversationDraft(active.address, active.threadId, draftText)
        },
        onAddQuickTemplate = viewModel::addQuickTemplate,
        onUpdateQuickTemplate = viewModel::updateQuickTemplate,
        onDeleteQuickTemplate = viewModel::deleteQuickTemplate,
        onToggleStarMessage = { msg ->
            viewModel.toggleStarMessage(
                message = msg,
                displayName = active.displayName,
                starredToast = strings.messageStarredToast,
                unstarredToast = strings.messageUnstarredToast
            )
        },
        onRemoveStarredMessage = viewModel::removeStarredMessage,
        onJumpToMessageConsumed = viewModel::consumeJumpToMessage,
        onDraftConsumed = viewModel::consumeInitialDraft,
        onFeedback = viewModel::emitFeedback,
        attachedImageUris = activeAttachments,
        onRemoveAttachment = viewModel::removeActiveAttachment,
        onSendMmsMessage = { body, imageUris ->
            viewModel.sendMmsWithAttachments(
                address = active.address,
                body = body,
                imageUris = imageUris,
                sendingToast = fStrings.mmsSendingToast,
                sentToast = fStrings.mmsSentToast,
                failedToast = fStrings.mmsFailedToast
            )
        },
        onForwardMessage = onForwardMessage
    )
}

@Composable
private fun DestinationIcon(
    destination: MainDestination,
    selected: Boolean,
    totalUnread: Int,
    pendingScheduled: Int,
    archivedCount: Int,
    trashCount: Int
) {
    val strings = LocalAppStrings.current
    val icon = when (destination) {
        MainDestination.INBOX -> if (selected) Icons.Filled.Inbox else Icons.Outlined.Inbox
        MainDestination.SCHEDULED -> if (selected) Icons.Filled.Schedule else Icons.Outlined.Schedule
        MainDestination.ARCHIVED -> if (selected) Icons.Filled.Archive else Icons.Outlined.Archive
        MainDestination.TRASH -> if (selected) Icons.Filled.Delete else Icons.Outlined.Delete
    }
    val badgeCount = when (destination) {
        MainDestination.INBOX -> totalUnread
        MainDestination.SCHEDULED -> pendingScheduled
        MainDestination.ARCHIVED -> archivedCount
        MainDestination.TRASH -> trashCount
    }

    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    val label = if (badgeCount > 99) "99+" else badgeCount.toString()
                    Text(PhoneNumberUtilsExt.localizeDigits(label, strings.isPersian))
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = destinationLabel(destination, strings))
        }
    } else {
        Icon(imageVector = icon, contentDescription = destinationLabel(destination, strings))
    }
}

private fun destinationLabel(dest: MainDestination, strings: com.example.util.AppStrings): String =
    when (dest) {
        MainDestination.INBOX -> strings.inbox
        MainDestination.SCHEDULED -> strings.scheduled
        MainDestination.ARCHIVED -> strings.archived
        MainDestination.TRASH -> if (strings.isPersian) "سطل زباله" else "Trash"
    }
