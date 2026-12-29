package com.example.ui

import android.app.Activity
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
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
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
import com.example.ui.components.CustomCategoryManagerSheet
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ExpiredOtpCleanerSheet
import com.example.ui.components.IncomingSmsHeadsUpBanner
import com.example.ui.components.ModelShareDialog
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
import com.example.util.LocalAppStrings
import com.example.util.OfflineBackupExporter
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
    SETTINGS
}

@Composable
fun AvaSmsApp(
    viewModel: AvaSmsViewModel,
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

    // Hoisted LazyListState so returning from any conversation preserves exact scroll position
    val inboxListState = rememberLazyListState()

    var currentDestination by rememberSaveable { mutableStateOf(MainDestination.INBOX) }
    var showNewMessage by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(pendingExternalShare?.eventId) {
        if (pendingExternalShare != null) {
            currentDestination = MainDestination.INBOX
            showNewMessage = false
        }
    }
    var showStarredVault by rememberSaveable { mutableStateOf(false) }
    var showOfflineToolsHub by rememberSaveable { mutableStateOf(false) }
    var showCategoryManager by rememberSaveable { mutableStateOf(false) }
    var showSpamBlocker by rememberSaveable { mutableStateOf(false) }
    var showOtpCleaner by rememberSaveable { mutableStateOf(false) }
    var showBankInsights by rememberSaveable { mutableStateOf(false) }
    var showTrashScreen by rememberSaveable { mutableStateOf(false) }

    var archiveBannerState by remember { mutableStateOf<ArchiveFeedbackBannerState?>(null) }
    var highlightedInboxThreadId by remember { mutableStateOf<Long?>(null) }
    var requestedSettingsTab by remember { mutableStateOf(SettingsTab.GENERAL) }
    var requestedSettingsTabTrigger by remember { mutableStateOf(0) }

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
        if (shouldCloseConversation) {
            viewModel.closeConversation()
        }
        requestedSettingsTab = SettingsTab.VOICE_TYPING
        requestedSettingsTabTrigger += 1
        currentDestination = MainDestination.SETTINGS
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

    val offlineBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val (json, count) = viewModel.buildOfflineBackupJson()
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                            out.flush()
                        } != null
                    }.getOrDefault(false)
                }
                if (ok) {
                    val localizedCount = PhoneNumberUtilsExt.localizeDigits(count.toString(), strings.isPersian)
                    viewModel.emitFeedback(String.format(fStrings.offlineBackupSuccessFormat, localizedCount))
                } else {
                    viewModel.emitFeedback(fStrings.offlineBackupError)
                }
            }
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

    if (showBankInsights) {
        PersonalAccountingScreen(
            onOpenOriginalSms = { entry ->
                showBankInsights = false
                currentDestination = MainDestination.INBOX
                val addr = entry.smsAddress
                if (!addr.isNullOrBlank()) {
                    viewModel.openConversationByAddress(
                        address = addr,
                        displayName = entry.bankOrAccountName.ifBlank { entry.title },
                        jumpToMessageId = entry.smsMessageId,
                        preferredThreadId = entry.smsThreadId ?: -1L
                    )
                }
            },
            onBack = { showBankInsights = false },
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
            onBack = { showTrashScreen = false },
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
                                    currentDestination = dest
                                    showNewMessage = false
                                },
                                icon = {
                                    DestinationIcon(
                                        destination = dest,
                                        selected = selected,
                                        totalUnread = totalUnread,
                                        pendingScheduled = pendingScheduledCount,
                                        archivedCount = archivedThreads.size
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
                                onBack = {
                                    showNewMessage = false
                                    viewModel.cancelPendingExternalShare()
                                },
                                onSelectRecipient = { addr, name ->
                                    showNewMessage = false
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
                                        viewModel.openConversation(thread)
                                    }
                                },
                                onThreadLongClick = { viewModel.toggleThreadSelection(it.threadId) },
                                swipeRightAction = preferences.swipeStartToEndAction,
                                swipeLeftAction = preferences.swipeEndToStartAction,
                                onSwipeArchive = archiveThreadWithBanner,
                                onSwipeDelete = { viewModel.deleteThread(it, strings.defaultSmsRequiredAction) },
                                onSwipePin = swipePinWithFeedback,
                                onSwipeToggleRead = swipeToggleReadWithFeedback,
                                onNewMessageClick = { showNewMessage = true },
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
                                onOpenStarred = { showStarredVault = true },
                                onOpenOfflineTools = { showOfflineToolsHub = true },
                                onOpenCategoryManager = { showCategoryManager = true },
                                onOpenSettings = { currentDestination = MainDestination.SETTINGS },
                                archivedCount = archivedThreads.size,
                                latestArchivedSender = archivedThreads.firstOrNull()?.displayName.orEmpty(),
                                highlightedThreadId = highlightedInboxThreadId,
                                onOpenArchived = { currentDestination = MainDestination.ARCHIVED },
                                trashCount = trashCount,
                                onOpenTrash = { showTrashScreen = true }
                            )
                            currentDestination == MainDestination.ARCHIVED -> ArchivedScreen(
                                archivedThreads = archivedThreads,
                                activeSims = activeSims,
                                onThreadClick = { viewModel.openConversation(it) },
                                onUnarchive = unarchiveThreadWithBanner
                            )
                            currentDestination == MainDestination.SCHEDULED -> ScheduledScreen(
                                scheduledItems = scheduledMessages,
                                activeSims = activeSims,
                                onSendNow = { viewModel.sendScheduledNow(it, strings.statusFailed) },
                                onCancel = viewModel::cancelScheduledSms
                            )
                            currentDestination == MainDestination.SETTINGS -> SettingsScreen(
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
                                deviceContacts = remember(contacts) { contacts.map { it.name to it.phoneNumber } },
                                trashCount = trashCount,
                                onTrashAutoDeleteChange = viewModel::setTrashAutoDeleteEnabled,
                                onTrashRetentionDaysChange = viewModel::setTrashRetentionDays,
                                onOpenTrash = { showTrashScreen = true },
                                onOpenGoogleMessagesMigration = viewModel::triggerGoogleMessagesMigrationPrompt,
                                onFeedback = viewModel::emitFeedback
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
                                    onToggleArchiveThread = { thread ->
                                        if (thread.isArchived) {
                                            unarchiveThreadWithBanner(thread)
                                        } else {
                                            archiveThreadWithBanner(thread)
                                        }
                                    },
                                    onOpenVoiceSettings = {
                                        openVoiceSettingsTab(false)
                                    }
                                )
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
                                    onClick = { currentDestination = dest },
                                    icon = {
                                        DestinationIcon(
                                            destination = dest,
                                            selected = selected,
                                            totalUnread = totalUnread,
                                            pendingScheduled = pendingScheduledCount,
                                            archivedCount = archivedThreads.size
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
                        active != null -> ConversationPaneHost(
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
                            onToggleArchiveThread = { thread ->
                                if (thread.isArchived) {
                                    unarchiveThreadWithBanner(thread)
                                } else {
                                    archiveThreadWithBanner(thread)
                                }
                            },
                            onOpenVoiceSettings = {
                                openVoiceSettingsTab(true)
                            }
                        )
                        showNewMessage || pendingExternalShare != null -> NewMessageScreen(
                            contacts = contacts,
                            sharedContent = pendingExternalShare,
                            recentThreads = inboxThreads,
                            onBack = {
                                showNewMessage = false
                                viewModel.cancelPendingExternalShare()
                            },
                            onSelectRecipient = { addr, name ->
                                showNewMessage = false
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
                                    viewModel.openConversation(thread)
                                }
                            },
                            onThreadLongClick = { viewModel.toggleThreadSelection(it.threadId) },
                            swipeRightAction = preferences.swipeStartToEndAction,
                            swipeLeftAction = preferences.swipeEndToStartAction,
                            onSwipeArchive = archiveThreadWithBanner,
                            onSwipeDelete = { viewModel.deleteThread(it, strings.defaultSmsRequiredAction) },
                            onSwipePin = swipePinWithFeedback,
                            onSwipeToggleRead = swipeToggleReadWithFeedback,
                            onNewMessageClick = { showNewMessage = true },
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
                            onOpenStarred = { showStarredVault = true },
                            onOpenOfflineTools = { showOfflineToolsHub = true },
                            onOpenCategoryManager = { showCategoryManager = true },
                            onOpenSettings = { currentDestination = MainDestination.SETTINGS },
                            archivedCount = archivedThreads.size,
                            latestArchivedSender = archivedThreads.firstOrNull()?.displayName.orEmpty(),
                            highlightedThreadId = highlightedInboxThreadId,
                            onOpenArchived = { currentDestination = MainDestination.ARCHIVED },
                            trashCount = trashCount,
                            onOpenTrash = { showTrashScreen = true }
                        )
                        currentDestination == MainDestination.SCHEDULED -> ScheduledScreen(
                            scheduledItems = scheduledMessages,
                            activeSims = activeSims,
                            onSendNow = { viewModel.sendScheduledNow(it, strings.statusFailed) },
                            onCancel = viewModel::cancelScheduledSms
                        )
                        currentDestination == MainDestination.ARCHIVED -> ArchivedScreen(
                            archivedThreads = archivedThreads,
                            activeSims = activeSims,
                            onThreadClick = { viewModel.openConversation(it) },
                            onUnarchive = unarchiveThreadWithBanner
                        )
                        currentDestination == MainDestination.SETTINGS -> SettingsScreen(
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
                            deviceContacts = remember(contacts) { contacts.map { it.name to it.phoneNumber } },
                            trashCount = trashCount,
                            onTrashAutoDeleteChange = viewModel::setTrashAutoDeleteEnabled,
                            onTrashRetentionDaysChange = viewModel::setTrashRetentionDays,
                            onOpenTrash = { showTrashScreen = true },
                            onOpenGoogleMessagesMigration = viewModel::triggerGoogleMessagesMigrationPrompt,
                            onFeedback = viewModel::emitFeedback
                        )
                    }
                }
            }
        }

        // Live In-App Heads-Up Banner for incoming SMS from other conversations while AVA SMS is open
        IncomingSmsHeadsUpBanner(
            event = incomingBanner,
            onOpenConversation = { event ->
                currentDestination = MainDestination.INBOX
                showNewMessage = false
                viewModel.openConversationFromBanner(event)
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
                showOfflineToolsHub = false
                showCategoryManager = true
            },
            onOpenBankInsights = {
                showOfflineToolsHub = false
                showBankInsights = true
            },
            onOpenOtpCleaner = {
                showOfflineToolsHub = false
                showOtpCleaner = true
            },
            onOpenSpamBlocker = {
                showOfflineToolsHub = false
                showSpamBlocker = true
            },
            onOpenStarred = {
                showOfflineToolsHub = false
                showStarredVault = true
            },
            onExportOfflineBackup = {
                showOfflineToolsHub = false
                val fileName = OfflineBackupExporter.buildSuggestedBackupFileName()
                runCatching { offlineBackupLauncher.launch(fileName) }
                    .onFailure { viewModel.emitFeedback(fStrings.offlineBackupError) }
            },
            onDismiss = { showOfflineToolsHub = false }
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
            onDismiss = { showCategoryManager = false }
        )
    }

    if (showSpamBlocker) {
        SpamBlockerSheet(
            blockedRules = blockedRules,
            blockedThreads = blockedThreads,
            onAddRule = { value, isKeyword ->
                viewModel.addBlockedRule(value, isKeyword)
            },
            onRemoveRule = viewModel::removeBlockedRule,
            onOpenBlockedThread = { thread ->
                showSpamBlocker = false
                currentDestination = MainDestination.INBOX
                viewModel.openConversation(thread)
            },
            onDismiss = { showSpamBlocker = false }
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
            onDismiss = { showOtpCleaner = false }
        )
    }

    if (showStarredVault) {
        StarredMessagesBottomSheet(
            title = strings.starredMessagesTitle,
            starredItems = starredMessages,
            onCopyText = { body ->
                clipboard.setText(AnnotatedString(body))
                viewModel.emitFeedback(strings.messageCopied)
            },
            onRemoveStar = viewModel::removeStarredMessage,
            onOpenConversation = { item ->
                showStarredVault = false
                currentDestination = MainDestination.INBOX
                viewModel.openConversationFromStarred(item)
            },
            onDismiss = { showStarredVault = false }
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
    onToggleArchiveThread: (ConversationThread) -> Unit,
    onOpenVoiceSettings: () -> Unit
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
        onBack = viewModel::closeConversation,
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
        }
    )
}

@Composable
private fun DestinationIcon(
    destination: MainDestination,
    selected: Boolean,
    totalUnread: Int,
    pendingScheduled: Int,
    archivedCount: Int
) {
    val strings = LocalAppStrings.current
    val icon = when (destination) {
        MainDestination.INBOX -> if (selected) Icons.Filled.Inbox else Icons.Outlined.Inbox
        MainDestination.SCHEDULED -> if (selected) Icons.Filled.Schedule else Icons.Outlined.Schedule
        MainDestination.ARCHIVED -> if (selected) Icons.Filled.Archive else Icons.Outlined.Archive
        MainDestination.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
    }
    val badgeCount = when (destination) {
        MainDestination.INBOX -> totalUnread
        MainDestination.SCHEDULED -> pendingScheduled
        MainDestination.ARCHIVED -> archivedCount
        else -> 0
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
        MainDestination.SETTINGS -> strings.settings
    }
