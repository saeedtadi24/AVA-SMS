package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.zIndex
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import com.example.model.DeliveryStatus
import com.example.model.MessageReaction
import com.example.model.QuickTemplateItem
import com.example.model.ScheduledSmsItem
import com.example.model.SimInfo
import com.example.model.SmsCategory
import com.example.model.SmsMessage
import com.example.model.StarredMessageItem
import com.example.model.UserPreferences
import com.example.model.VoiceDefaultLocale
import com.example.model.VoiceEngineType
import com.example.tts.TtsModelCatalog
import com.example.tts.TtsModelSpec
import com.example.ui.components.AppleTapbackSpotlightOverlay
import com.example.ui.components.CategoryBadge
import com.example.ui.components.CategoryPickerDialog
import com.example.ui.components.ContactAvatar
import com.example.ui.components.HoldToTalkMicButton
import com.example.ui.components.MessageBubbleSpeakButton
import com.example.ui.components.MessageReactionBadgesRow
import com.example.ui.components.OfflineVoicePackDialog
import com.example.ui.components.QuickTemplatesBottomSheet
import com.example.ui.components.ScheduleSmsBottomSheet
import com.example.ui.components.SimPillBadge
import com.example.ui.components.StarredMessagesBottomSheet
import com.example.ui.components.TtsLivePlaybackBar
import com.example.ui.components.TtsMissingNeuralModelDialog
import com.example.ui.components.TtsMissingVoiceDialog
import com.example.ui.components.VoiceDictationOverlay
import com.example.ui.components.MessageDetailsDialog
import com.example.ui.components.MessageTextSelectionDialog
import com.example.ui.components.SmartEntityActionDialog
import com.example.ui.components.SmsLinkLauncher
import com.example.ui.components.buildInteractiveMessageText
import com.example.ui.theme.Sim1Accent
import com.example.ui.theme.Sim2Accent
import com.example.ui.viewmodel.ActiveConversationUiState
import com.example.util.ContactIntentHelper
import com.example.util.JalaliCalendar
import com.example.util.LocalAppStrings
import com.example.util.OfflineBackupExporter
import com.example.util.OfflineVoiceInputController
import com.example.util.OpenContactResult
import com.example.util.PhoneNumberUtilsExt
import com.example.util.ReactionKind
import com.example.util.SmartEntityExtractor
import com.example.util.SmartEntityType
import com.example.util.SmartSmsEntity
import com.example.util.SmartTextSpan
import com.example.util.SmsClassifier
import com.example.util.SmsReactionParser
import com.example.util.SmsTtsController
import com.example.util.TtsPlaybackSource
import com.example.util.VoiceErrorType
import com.example.util.VoiceInputState
import com.example.util.VoiceLocale
import androidx.compose.material.icons.filled.Block
import com.example.model.CustomCategoryRule
import com.example.util.smartFeatureStrings
import com.example.voice.ModelInstallState
import com.example.voice.VoiceModelCatalog
import com.example.voice.VoiceModelSpec

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationScreen(
    state: ActiveConversationUiState,
    preferences: UserPreferences,
    voiceModelStates: Map<String, ModelInstallState>,
    ttsModelStates: Map<String, ModelInstallState>,
    quickTemplates: List<QuickTemplateItem>,
    starredMessageIds: Set<Long>,
    starredMessagesInChat: List<StarredMessageItem>,
    activeSims: List<SimInfo>,
    selectedSimId: Int,
    showBackButton: Boolean = true,
    onBack: () -> Unit,
    onSelectSim: (Int) -> Unit,
    onSendMessage: (String) -> Unit,
    onSendReactionMessage: (String) -> Unit = onSendMessage,
    onScheduleMessage: (String, Long) -> Unit,
    onCancelScheduled: (Long) -> Unit,
    onSendScheduledNow: (ScheduledSmsItem) -> Unit,
    onTogglePin: () -> Unit,
    onToggleArchive: () -> Unit,
    onSetCategory: (SmsCategory?) -> Unit,
    categoryRules: List<CustomCategoryRule> = emptyList(),
    onSetCustomCategory: (String?) -> Unit = {},
    onToggleBlockSender: () -> Unit = {},
    isConversationLocked: Boolean = false,
    onToggleConversationLock: () -> Unit = {},
    onDeleteThread: () -> Unit,
    onDeleteMessage: (Long) -> Unit,
    onDeleteMessages: (List<Long>) -> Unit = { ids -> ids.forEach(onDeleteMessage) },
    onSetMessagesStarred: (List<SmsMessage>, Boolean) -> Unit = { _, _ -> },
    onQuickDownloadVoiceModel: (VoiceModelSpec) -> Unit,
    onCancelVoiceModelDownload: (String) -> Unit,
    onSwitchToStandardVoiceEngine: () -> Unit,
    onQuickDownloadTtsModel: (TtsModelSpec) -> Unit,
    onCancelTtsModelDownload: (String) -> Unit,
    onSwitchToSystemTtsEngine: () -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onTtsSpeechRateChange: (Float) -> Unit,
    onMessageTextScaleChange: (Float) -> Unit,
    onSaveDraft: (String) -> Unit,
    onAddQuickTemplate: (String, String) -> Unit,
    onUpdateQuickTemplate: (Long, String, String) -> Unit,
    onDeleteQuickTemplate: (Long) -> Unit,
    onToggleStarMessage: (SmsMessage) -> Unit,
    onRemoveStarredMessage: (Long) -> Unit,
    onJumpToMessageConsumed: () -> Unit,
    onDraftConsumed: () -> Unit,
    onFeedback: (String) -> Unit,
    attachedImageUris: List<String> = emptyList(),
    onRemoveAttachment: (String) -> Unit = {},
    onSendMmsMessage: (String, List<String>) -> Unit = { _, _ -> },
    onForwardMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val fStrings = remember(strings.isPersian) { smartFeatureStrings(strings.isPersian) }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    var isMultiSelectActive by remember(state.address) { mutableStateOf(false) }
    var selectedMessageIds by remember(state.address) { mutableStateOf<Set<Long>>(emptySet()) }
    var showBatchDeleteMessagesDialog by remember { mutableStateOf(false) }
    val inMessageSelectionMode = isMultiSelectActive || selectedMessageIds.isNotEmpty()

    if (showBackButton || inMessageSelectionMode) {
        BackHandler {
            if (inMessageSelectionMode) {
                isMultiSelectActive = false
                selectedMessageIds = emptySet()
            } else {
                onBack()
            }
        }
    }

    var messageInputValue by rememberSaveable(state.address, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    val messageInput = messageInputValue.text
    val composerFocusRequester = remember { FocusRequester() }
    var draftHydrated by rememberSaveable(state.address) { mutableStateOf(false) }
    var userModifiedDraft by remember(state.address) { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var showDeleteThreadDialog by remember { mutableStateOf(false) }
    var showScheduleSheet by remember { mutableStateOf(false) }
    var showQuickTemplatesSheet by remember { mutableStateOf(false) }
    var showChatStarredSheet by remember { mutableStateOf(false) }
    var showSimDropdown by remember { mutableStateOf(false) }
    var showOfflinePackDialog by remember { mutableStateOf(false) }
    var missingNeuralTtsLocale by remember { mutableStateOf<VoiceLocale?>(null) }
    var missingTtsVoiceLocale by remember { mutableStateOf<VoiceLocale?>(null) }
    var isVoiceCancelZone by remember { mutableStateOf(false) }
    var selectedMessageForActions by remember { mutableStateOf<SmsMessage?>(null) }
    var quickReactionTargetMessage by remember { mutableStateOf<SmsMessage?>(null) }
    var messageForTextSelection by remember { mutableStateOf<SmsMessage?>(null) }
    var messageForDetails by remember { mutableStateOf<SmsMessage?>(null) }
    var activeSmartSpanForDialog by remember { mutableStateOf<SmartTextSpan?>(null) }
    // Optimistic per-message reaction override so tapped reactions appear instantly before Telephony reload
    var optimisticMyReactions by remember(state.address) { mutableStateOf<Map<Long, String?>>(emptyMap()) }

    // Offline in-conversation search state
    var isSearchOpen by rememberSaveable(state.address) { mutableStateOf(false) }
    var chatSearchQuery by rememberSaveable(state.address) { mutableStateOf("") }
    var currentSearchMatchPos by remember(state.address, chatSearchQuery) { mutableIntStateOf(0) }
    var highlightedMessageId by remember(state.address) { mutableStateOf<Long?>(null) }

    var hasMicPermission by remember(context) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var hasSendSmsPermission by remember(context) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.SEND_SMS
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var pendingSendBody by remember { mutableStateOf<String?>(null) }
    var pendingSendAttachments by remember { mutableStateOf<List<String>>(emptyList()) }

    val latestStrings by rememberUpdatedState(strings)
    val latestOnFeedback by rememberUpdatedState(onFeedback)
    val latestOnSendMessage by rememberUpdatedState(onSendMessage)
    val latestOnSendMmsMessage by rememberUpdatedState(onSendMmsMessage)
    val latestOnSendReactionMessage by rememberUpdatedState(onSendReactionMessage)
    val latestOnMessageTextScaleChange by rememberUpdatedState(onMessageTextScaleChange)
    val latestOnSaveDraft by rememberUpdatedState(onSaveDraft)
    val latestMessageInput by rememberUpdatedState(messageInput)
    val latestUserModifiedDraft by rememberUpdatedState(userModifiedDraft)

    val exportChatLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val transcript = OfflineBackupExporter.buildConversationTranscript(
                    displayName = state.displayName,
                    address = state.address,
                    messages = state.messages,
                    isPersian = latestStrings.isPersian
                )
                val success = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(transcript.toByteArray(Charsets.UTF_8))
                            out.flush()
                        } != null
                    }.getOrDefault(false)
                }
                latestOnFeedback(
                    if (success) fStrings.exportConversationSuccess else fStrings.exportConversationError
                )
            }
        }
    }

    // Hydrate persisted Room draft once when opening a conversation
    LaunchedEffect(state.address, state.savedDraftText) {
        if (!draftHydrated && !userModifiedDraft && messageInput.isEmpty() && state.savedDraftText.isNotEmpty()) {
            messageInputValue = TextFieldValue(
                text = state.savedDraftText,
                selection = TextRange(state.savedDraftText.length)
            )
            draftHydrated = true
        }
    }

    // Debounced automatic draft persistence while typing
    LaunchedEffect(messageInput, state.address, userModifiedDraft) {
        if (userModifiedDraft) {
            delay(250L)
            latestOnSaveDraft(messageInput)
        }
    }

    // Immediate draft flush when leaving conversation, pausing, or backgrounding the app
    DisposableEffect(lifecycleOwner, state.address) {
        val observer = LifecycleEventObserver { _, event ->
            if ((event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) && latestUserModifiedDraft) {
                latestOnSaveDraft(latestMessageInput)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (latestUserModifiedDraft) {
                latestOnSaveDraft(latestMessageInput)
            }
        }
    }

    // Two-finger pinch-to-zoom text scale state (synced with DataStore)
    var localTextScale by remember { mutableFloatStateOf(preferences.messageTextScale.coerceIn(0.75f, 2.0f)) }
    var isPinching by remember { mutableStateOf(false) }
    var showZoomIndicator by remember { mutableStateOf(false) }
    var zoomHideTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(preferences.messageTextScale) {
        if (!isPinching) {
            localTextScale = preferences.messageTextScale.coerceIn(0.75f, 2.0f)
        }
    }

    LaunchedEffect(zoomHideTrigger, isPinching) {
        if (!isPinching && showZoomIndicator) {
            delay(2_200L)
            showZoomIndicator = false
        }
    }

    val sendSmsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasSendSmsPermission = granted
        val queued = pendingSendBody
        val queuedImages = pendingSendAttachments
        pendingSendBody = null
        pendingSendAttachments = emptyList()
        if (granted && (!queued.isNullOrBlank() || queuedImages.isNotEmpty())) {
            if (queuedImages.isNotEmpty()) {
                latestOnSendMmsMessage(queued.orEmpty(), queuedImages)
                messageInputValue = TextFieldValue("")
                userModifiedDraft = true
                latestOnSaveDraft("")
            } else if (messageInput.trim() == queued) {
                latestOnSendMessage(queued)
                messageInputValue = TextFieldValue("")
                userModifiedDraft = true
                latestOnSaveDraft("")
            } else if (!queued.isNullOrBlank()) {
                latestOnSendReactionMessage(queued)
            }
        } else if (!granted) {
            latestOnFeedback(latestStrings.smsErrorPermission)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            latestOnFeedback(latestStrings.voiceHoldToSpeakHint)
        } else {
            latestOnFeedback(latestStrings.voiceMicPermissionDenied)
        }
    }

    val latestPreferences by rememberUpdatedState(preferences)
    val latestVoiceModelStates by rememberUpdatedState(voiceModelStates)
    val latestOnQuickDownloadVoiceModel by rememberUpdatedState(onQuickDownloadVoiceModel)
    val latestOnVoiceTranscript by rememberUpdatedState<(String) -> Unit> { transcript ->
        val updated = OfflineVoiceInputController.appendTranscript(latestMessageInput, transcript)
        messageInputValue = TextFieldValue(
            text = updated,
            selection = TextRange(updated.length)
        )
        userModifiedDraft = true
        runCatching { composerFocusRequester.requestFocus() }
    }

    val voiceController = remember(context) {
        val defaultLocale = when (preferences.defaultVoiceLocale) {
            VoiceDefaultLocale.PERSIAN -> VoiceLocale.PERSIAN
            VoiceDefaultLocale.ENGLISH -> VoiceLocale.ENGLISH
            VoiceDefaultLocale.FOLLOW_APP -> if (strings.isPersian) VoiceLocale.PERSIAN else VoiceLocale.ENGLISH
        }
        OfflineVoiceInputController(
            context = context,
            initialLocale = defaultLocale,
            initialPreferences = preferences,
            onFinalTranscript = { transcript ->
                latestOnVoiceTranscript(transcript)
            },
            onError = { errorType ->
                when (errorType) {
                    VoiceErrorType.OFFLINE_PACK_MISSING -> {
                        val currentVoiceLocale = when (latestPreferences.defaultVoiceLocale) {
                            VoiceDefaultLocale.PERSIAN -> VoiceLocale.PERSIAN
                            VoiceDefaultLocale.ENGLISH -> VoiceLocale.ENGLISH
                            VoiceDefaultLocale.FOLLOW_APP -> if (latestStrings.isPersian) VoiceLocale.PERSIAN else VoiceLocale.ENGLISH
                        }
                        val isTinyAsr = latestPreferences.voiceEngineType == VoiceEngineType.TELEGRAM_TINY_ASR
                        val primarySpec = if (isTinyAsr) {
                            VoiceModelCatalog.modelsForFormat(
                                currentVoiceLocale,
                                com.example.voice.ModelEngineFormat.TINY_ASR_ONNX
                            ).firstOrNull()
                        } else {
                            VoiceModelCatalog.modelsForFormat(
                                currentVoiceLocale,
                                com.example.voice.ModelEngineFormat.VOSK_ZIP
                            ).firstOrNull { it.isBundledOffline || it.isRecommended }
                        }
                        val isPrimaryBundledAvailable = primarySpec != null &&
                            com.example.voice.VoiceModelManager.getInstance(context)
                                .isBundledAssetAvailable(primarySpec.id)
                        if (primarySpec != null && isPrimaryBundledAvailable) {
                            latestOnQuickDownloadVoiceModel(primarySpec)
                            latestOnFeedback(
                                if (latestStrings.isPersian) {
                                    "در حال آماده‌سازی اولیه مدل آفلاین فارسی (بدون دانلود)… چند لحظه بعد دوباره امتحان کنید."
                                } else {
                                    "Preparing bundled Persian offline model (no download)… please try again in a moment."
                                }
                            )
                        } else {
                            if (isTinyAsr && primarySpec != null) {
                                val st = latestVoiceModelStates[primarySpec.id]
                                if (st !is ModelInstallState.Downloading &&
                                    st !is ModelInstallState.Extracting &&
                                    st !is ModelInstallState.Installed
                                ) {
                                    latestOnQuickDownloadVoiceModel(primarySpec)
                                }
                            }
                            showOfflinePackDialog = true
                        }
                    }
                    VoiceErrorType.UNAVAILABLE -> latestOnFeedback(latestStrings.voiceUnavailable)
                    VoiceErrorType.NO_MATCH -> latestOnFeedback(latestStrings.voiceNoMatch)
                    VoiceErrorType.MODEL_OUT_OF_MEMORY -> latestOnFeedback(
                        if (latestStrings.isPersian) {
                            "حافظه رم گوشی برای مدل بزرگ فارسی کافی نیست. لطفاً مدل «فارسی هوشمند موبایل» را انتخاب کنید."
                        } else {
                            "Not enough RAM for the large Persian model. Please switch to Persian Mobile Smart."
                        }
                    )
                    VoiceErrorType.MODEL_LOAD_FAILED -> latestOnFeedback(
                        if (latestStrings.isPersian) {
                            "بارگذاری مدل صوتی ناموفق بود؛ از تنظیمات صدا مدل را بازیابی کنید."
                        } else {
                            "Failed to load the voice model. Please restore it in Voice Settings."
                        }
                    )
                    VoiceErrorType.GENERIC -> latestOnFeedback(latestStrings.voiceGenericError)
                }
            },
            onAutoFallback = { fallbackEngine ->
                if (fallbackEngine == VoiceEngineType.VOSK_OFFLINE) {
                    latestOnFeedback(
                        if (latestStrings.isPersian) {
                            "جابجایی خودکار به موتور پایدار Vosk (آفلاین)"
                        } else {
                            "Automatically switched to reliable offline Vosk engine"
                        }
                    )
                }
            }
        )
    }

    val voiceState by voiceController.state.collectAsStateWithLifecycle()

    LaunchedEffect(preferences, strings.isPersian) {
        val appLocale = if (strings.isPersian) VoiceLocale.PERSIAN else VoiceLocale.ENGLISH
        voiceController.updatePreferences(preferences, appLocale)
    }

    val activeVoiceModelId = if (voiceState.voiceLocale == VoiceLocale.PERSIAN) {
        preferences.activePersianModelId
    } else {
        preferences.activeEnglishModelId
    }
    val activeVoiceModelInstalled = voiceModelStates[activeVoiceModelId] is ModelInstallState.Installed
    LaunchedEffect(
        preferences.voiceEngineType,
        activeVoiceModelId,
        voiceState.voiceLocale,
        activeVoiceModelInstalled
    ) {
        voiceController.preloadActiveModel(voiceState.voiceLocale)
    }

    DisposableEffect(voiceController) {
        onDispose {
            voiceController.destroy()
        }
    }

    val ttsController = remember(context) {
        SmsTtsController(
            context = context,
            initialPreferences = preferences,
            defaultLocale = if (strings.isPersian) VoiceLocale.PERSIAN else VoiceLocale.ENGLISH,
            onMissingNeuralModel = { locale -> missingNeuralTtsLocale = locale },
            onMissingSystemVoicePack = { locale -> missingTtsVoiceLocale = locale },
            onTtsUnavailable = { detail ->
                val msg = if (!detail.isNullOrBlank()) {
                    "${latestStrings.ttsUnavailable} ($detail)"
                } else {
                    latestStrings.ttsUnavailable
                }
                latestOnFeedback(msg)
            }
        )
    }

    val ttsState by ttsController.state.collectAsStateWithLifecycle()

    LaunchedEffect(preferences) {
        ttsController.updatePreferences(preferences)
    }

    LaunchedEffect(state.threadId, state.address) {
        ttsController.stop()
    }

    DisposableEffect(ttsController) {
        onDispose {
            ttsController.destroy()
        }
    }

    LaunchedEffect(state.initialDraftText) {
        if (state.initialDraftText.isNotBlank()) {
            val updated = if (messageInput.isBlank()) {
                state.initialDraftText
            } else if (messageInput.contains(state.initialDraftText)) {
                messageInput
            } else {
                "${messageInput.trimEnd()}\n${state.initialDraftText}"
            }
            messageInputValue = TextFieldValue(
                text = updated,
                selection = TextRange(updated.length)
            )
            draftHydrated = true
            userModifiedDraft = true
            onDraftConsumed()
        }
    }

    // Fold standard SMS reaction messages (Apple Tapbacks, Google Messages, Persian AVA SMS) onto their target bubbles
    val foldedMessages = remember(state.messages) {
        SmsReactionParser.foldThreadReactions(state.messages)
    }
    val visibleMessages = remember(foldedMessages.visibleMessages) {
        foldedMessages.visibleMessages.distinctBy { it.id }
    }

    // Only clear an optimistic reaction entry once Telephony confirms the exact state, avoiding flicker
    LaunchedEffect(foldedMessages.reactionsByMessageId) {
        if (optimisticMyReactions.isNotEmpty()) {
            val remaining = optimisticMyReactions.filter { (msgId, expectedEmoji) ->
                val actualMine = foldedMessages.reactionsByMessageId[msgId]
                    ?.firstOrNull { it.isFromMe }
                    ?.emoji
                val matches = if (expectedEmoji == null) {
                    actualMine == null
                } else {
                    actualMine != null &&
                        ReactionKind.normalizeEmoji(actualMine) == ReactionKind.normalizeEmoji(expectedEmoji)
                }
                !matches
            }
            if (remaining.size != optimisticMyReactions.size) {
                optimisticMyReactions = remaining
            }
        }
    }

    val effectiveReactionsByMessageId = remember(foldedMessages.reactionsByMessageId, optimisticMyReactions) {
        if (optimisticMyReactions.isEmpty()) {
            foldedMessages.reactionsByMessageId
        } else {
            val merged = HashMap(foldedMessages.reactionsByMessageId)
            optimisticMyReactions.forEach { (msgId, myEmoji) ->
                val baseList = merged[msgId].orEmpty()
                val withoutMine = baseList.mapNotNull { r ->
                    if (!r.isFromMe) r
                    else if (r.count > 1) r.copy(count = r.count - 1, isFromMe = false)
                    else null
                }.toMutableList()
                if (myEmoji != null) {
                    val idx = withoutMine.indexOfFirst {
                        ReactionKind.normalizeEmoji(it.emoji) == ReactionKind.normalizeEmoji(myEmoji)
                    }
                    if (idx >= 0) {
                        val existing = withoutMine[idx]
                        withoutMine[idx] = existing.copy(count = existing.count + 1, isFromMe = true)
                    } else {
                        withoutMine.add(MessageReaction(emoji = myEmoji, count = 1, isFromMe = true))
                    }
                }
                if (withoutMine.isEmpty()) merged.remove(msgId) else merged[msgId] = withoutMine
            }
            merged
        }
    }

    fun sendSmsReaction(targetMessage: SmsMessage, kind: ReactionKind) {
        val currentReactions = effectiveReactionsByMessageId[targetMessage.id].orEmpty()
        val alreadyMySameReaction = currentReactions.any {
            it.isFromMe && ReactionKind.normalizeEmoji(it.emoji) == ReactionKind.normalizeEmoji(kind.emoji)
        }
        val reactionSmsBody = SmsReactionParser.buildOutgoingReactionSms(
            targetBody = targetMessage.body,
            reaction = kind,
            isRemoval = alreadyMySameReaction,
            isPersian = strings.isPersian
        )
        val grantedNow = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED
        hasSendSmsPermission = grantedNow
        if (grantedNow) {
            optimisticMyReactions = optimisticMyReactions + (
                targetMessage.id to if (alreadyMySameReaction) null else kind.emoji
            )
            latestOnSendReactionMessage(reactionSmsBody)
            val feedbackText = if (alreadyMySameReaction) {
                String.format(strings.reactionRemovedFormat, kind.emoji)
            } else {
                String.format(strings.reactionSentFormat, kind.emoji)
            }
            onFeedback(feedbackText)
        } else {
            pendingSendBody = reactionSmsBody
            sendSmsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
        }
    }

    val listState = rememberLazyListState()
    var hasScrolledInitial by remember(state.threadId, state.address) { mutableStateOf(false) }
    var lastObservedCount by remember(state.threadId, state.address) { mutableStateOf(0) }

    val matchedSearchIndices = remember(visibleMessages, chatSearchQuery, isSearchOpen) {
        val q = chatSearchQuery.trim()
        if (!isSearchOpen || q.isEmpty()) {
            emptyList()
        } else {
            visibleMessages.mapIndexedNotNull { index, msg ->
                if (msg.body.contains(q, ignoreCase = true)) index else null
            }
        }
    }

    val currentSearchMatchMessageId = remember(matchedSearchIndices, currentSearchMatchPos, visibleMessages) {
        val idx = matchedSearchIndices.getOrNull(currentSearchMatchPos)
        idx?.let { visibleMessages.getOrNull(it)?.id }
    }

    LaunchedEffect(matchedSearchIndices, currentSearchMatchPos) {
        val targetIndex = matchedSearchIndices.getOrNull(currentSearchMatchPos)
        if (targetIndex != null) {
            listState.animateScrollToItem(targetIndex)
        }
    }

    LaunchedEffect(state.jumpToMessageId, visibleMessages) {
        val targetId = state.jumpToMessageId ?: return@LaunchedEffect
        val targetIndex = visibleMessages.indexOfFirst { it.id == targetId }
        if (targetIndex >= 0) {
            hasScrolledInitial = true
            lastObservedCount = visibleMessages.size
            highlightedMessageId = targetId
            listState.animateScrollToItem(targetIndex)
            onJumpToMessageConsumed()
            delay(2_400L)
            if (highlightedMessageId == targetId) {
                highlightedMessageId = null
            }
        }
    }

    LaunchedEffect(state.threadId, state.address, visibleMessages.size, state.firstUnreadMessageId) {
        if (visibleMessages.isEmpty()) return@LaunchedEffect
        if (state.jumpToMessageId != null) return@LaunchedEffect
        if (!hasScrolledInitial) {
            hasScrolledInitial = true
            lastObservedCount = visibleMessages.size
            val firstUnreadIndex = state.firstUnreadMessageId?.let { targetId ->
                visibleMessages.indexOfFirst { it.id == targetId }
            } ?: -1
            if (firstUnreadIndex >= 0) {
                listState.scrollToItem(index = firstUnreadIndex, scrollOffset = -28)
            } else {
                listState.scrollToItem(visibleMessages.lastIndex)
            }
        } else if (visibleMessages.size > lastObservedCount) {
            lastObservedCount = visibleMessages.size
            listState.animateScrollToItem(visibleMessages.lastIndex)
        } else {
            lastObservedCount = visibleMessages.size
        }
    }

    val simsById = remember(activeSims) { activeSims.associateBy { it.subscriptionId } }
    val currentSim = simsById[selectedSimId] ?: activeSims.firstOrNull()

    val isTapbackSpotlightOpen = quickReactionTargetMessage != null || selectedMessageForActions != null
    val spotlightBackdropModifier = if (isTapbackSpotlightOpen && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.blur(14.dp)
    } else {
        Modifier
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .then(spotlightBackdropModifier),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (inMessageSelectionMode) {
                val allVisibleMsgSelected = visibleMessages.isNotEmpty() &&
                    visibleMessages.all { it.id in selectedMessageIds }
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                isMultiSelectActive = false
                                selectedMessageIds = emptySet()
                            },
                            modifier = Modifier.testTag("conversation_clear_selection_button")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = strings.cancel)
                        }
                    },
                    title = {
                        val countStr = PhoneNumberUtilsExt.localizeDigits(
                            selectedMessageIds.size.toString(),
                            strings.isPersian
                        )
                        Text(
                            text = if (selectedMessageIds.isEmpty()) {
                                if (strings.isPersian) "پیام‌ها را انتخاب کنید" else "Select messages"
                            } else {
                                "$countStr ${strings.selectedCountSuffix}"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                selectedMessageIds = if (allVisibleMsgSelected) {
                                    emptySet()
                                } else {
                                    visibleMessages.map { it.id }.toSet()
                                }
                                if (visibleMessages.isEmpty()) isMultiSelectActive = false
                            },
                            modifier = Modifier.testTag("conversation_select_all_button")
                        ) {
                            Icon(
                                imageVector = if (allVisibleMsgSelected) Icons.Filled.Deselect
                                else Icons.Filled.SelectAll,
                                contentDescription = if (allVisibleMsgSelected) {
                                    if (strings.isPersian) "لغو انتخاب همه" else "Deselect all"
                                } else {
                                    if (strings.isPersian) "انتخاب همه" else "Select all"
                                },
                                tint = if (allVisibleMsgSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                )
            } else {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                navigationIcon = {
                    if (showBackButton) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("conversation_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = strings.back
                            )
                        }
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .minimumInteractiveComponentSize()
                            .clickable(
                                onClickLabel = fStrings.openContactContentDesc,
                                onClick = {
                                    when (
                                        ContactIntentHelper.openOrAddContact(
                                            context = context,
                                            address = state.address,
                                            displayName = state.displayName
                                        )
                                    ) {
                                        OpenContactResult.NonDialableSender -> {
                                            onFeedback(fStrings.nonDialableSenderContactHint)
                                        }
                                        OpenContactResult.Failed -> {
                                            onFeedback(fStrings.openContactFailedToast)
                                        }
                                        OpenContactResult.OpenedExisting,
                                        OpenContactResult.OpenedAddContact -> Unit
                                    }
                                }
                            )
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag("conversation_contact_avatar_button")
                    ) {
                        ContactAvatar(
                            displayName = state.displayName,
                            address = state.address,
                            photoUri = state.photoUri,
                            category = state.effectiveCategory,
                            size = 40.dp
                        )
                        Column {
                            Text(
                                text = state.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (state.displayName != state.address) {
                                    Text(
                                        text = state.address,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                CategoryBadge(category = state.effectiveCategory)
                            }
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            isSearchOpen = !isSearchOpen
                            if (!isSearchOpen) {
                                chatSearchQuery = ""
                            }
                        },
                        modifier = Modifier.testTag("conversation_search_button")
                    ) {
                        Icon(
                            imageVector = if (isSearchOpen) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = strings.searchInChat,
                            tint = if (isSearchOpen) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (state.address.any { it.isDigit() }) {
                        IconButton(
                            onClick = {
                                val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${state.address}"))
                                runCatching { context.startActivity(dialIntent) }
                            },
                            modifier = Modifier.testTag("conversation_call_button")
                        ) {
                            Icon(Icons.Filled.Call, contentDescription = strings.callContact)
                        }
                    }
                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier.testTag("conversation_more_button")
                        ) {
                            Icon(Icons.Filled.MoreVert, contentDescription = strings.moreOptions)
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(if (strings.isPersian) "انتخاب پیام‌ها" else "Select messages")
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    isMultiSelectActive = true
                                },
                                modifier = Modifier.testTag("conversation_select_messages_menu_item")
                            )
                            DropdownMenuItem(
                                text = {
                                    val countLabel = if (starredMessagesInChat.isNotEmpty()) {
                                        val c = PhoneNumberUtilsExt.localizeDigits(
                                            starredMessagesInChat.size.toString(),
                                            strings.isPersian
                                        )
                                        "${strings.starredInThisChat} ($c)"
                                    } else {
                                        strings.starredInThisChat
                                    }
                                    Text(countLabel)
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Star,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showChatStarredSheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (state.isPinned) strings.unpin else strings.pin) },
                                leadingIcon = { Icon(Icons.Filled.PushPin, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onTogglePin()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (state.isArchived) strings.unarchive else strings.archive) },
                                leadingIcon = {
                                    Icon(
                                        if (state.isArchived) Icons.Filled.Unarchive else Icons.Filled.Archive,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onToggleArchive()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (isConversationLocked) {
                                            if (strings.isPersian) "حذف قفل اثر انگشت گفتگو" else "Unlock chat"
                                        } else {
                                            if (strings.isPersian) "قفل گفتگو با اثر انگشت" else "Lock chat with biometrics"
                                        }
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isConversationLocked) Icons.Filled.LockOpen else Icons.Filled.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onToggleConversationLock()
                                },
                                modifier = Modifier.testTag("conversation_toggle_lock_menu_item")
                            )
                            DropdownMenuItem(
                                text = { Text(strings.changeCategory) },
                                leadingIcon = { Icon(Icons.Filled.Category, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showCategoryDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(fStrings.exportConversationMenu) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Download,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    val fileName = OfflineBackupExporter.buildSuggestedChatFileName(
                                        displayName = state.displayName,
                                        address = state.address
                                    )
                                    runCatching { exportChatLauncher.launch(fileName) }
                                        .onFailure { onFeedback(fStrings.exportConversationError) }
                                },
                                modifier = Modifier.testTag("conversation_export_chat_menu_item")
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (state.isBlocked) fStrings.unblockSenderAction
                                        else fStrings.blockSenderAction
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Block,
                                        contentDescription = null,
                                        tint = if (state.isBlocked) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onToggleBlockSender()
                                }
                            )
                            if (state.threadId > 0L) {
                                DropdownMenuItem(
                                    text = {
                                        Text(strings.delete, color = MaterialTheme.colorScheme.error)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        showDeleteThreadDialog = true
                                    }
                                )
                            }
                        }
                    }
                }
            )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .navigationBarsPadding()
        ) {
            // Offline in-conversation search bar
            AnimatedVisibility(visible = isSearchOpen, enter = fadeIn(), exit = fadeOut()) {
                InChatSearchBar(
                    query = chatSearchQuery,
                    onQueryChange = {
                        chatSearchQuery = it
                        currentSearchMatchPos = 0
                    },
                    matchCount = matchedSearchIndices.size,
                    currentMatchIndex = currentSearchMatchPos,
                    onPrevMatch = {
                        if (matchedSearchIndices.isNotEmpty()) {
                            currentSearchMatchPos =
                                (currentSearchMatchPos - 1 + matchedSearchIndices.size) % matchedSearchIndices.size
                        }
                    },
                    onNextMatch = {
                        if (matchedSearchIndices.isNotEmpty()) {
                            currentSearchMatchPos = (currentSearchMatchPos + 1) % matchedSearchIndices.size
                        }
                    },
                    onClose = {
                        isSearchOpen = false
                        chatSearchQuery = ""
                    }
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var didPinch = false
                            var snappedHundred = false
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount >= 2) {
                                    val zoomChange = event.calculateZoom()
                                    if (zoomChange != 1f) {
                                        val prev = localTextScale
                                        val next = (prev * zoomChange).coerceIn(0.75f, 2.0f)
                                        if (abs(next - prev) > 0.001f) {
                                            didPinch = true
                                            isPinching = true
                                            localTextScale = next
                                            showZoomIndicator = true
                                            if (!snappedHundred &&
                                                ((prev < 1f && next >= 1f) || (prev > 1f && next <= 1f))
                                            ) {
                                                snappedHundred = true
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    }
                                    event.changes.forEach { change ->
                                        if (change.positionChanged()) {
                                            change.consume()
                                        }
                                    }
                                }
                            } while (event.changes.any { it.pressed })

                            if (didPinch) {
                                val finalScale = if (abs(localTextScale - 1.0f) <= 0.03f) 1.0f else localTextScale
                                localTextScale = finalScale
                                isPinching = false
                                latestOnMessageTextScaleChange(finalScale)
                                zoomHideTrigger++
                            }
                        }
                    }
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("message_list"),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(visibleMessages, key = { _, msg -> msg.id }) { index, message ->
                        val showDateHeader = index == 0 ||
                            !JalaliCalendar.isSameDay(visibleMessages[index - 1].dateMillis, message.dateMillis)
                        if (showDateHeader) {
                            DateDividerHeader(
                                text = JalaliCalendar.formatDateHeader(message.dateMillis, strings.isPersian)
                            )
                        }

                        if (state.firstUnreadMessageId != null && message.id == state.firstUnreadMessageId) {
                            UnreadMessagesDivider(unreadCount = state.unreadMessageIds.size)
                        }

                        val msgSim = if (activeSims.size > 1) simsById[message.subscriptionId] else null
                        val isUnreadHighlight = message.id in state.unreadMessageIds
                        val isSpeakingThis = ttsState.isSpeaking &&
                            (ttsState.activeSource as? TtsPlaybackSource.Message)?.messageId == message.id
                        val isStarred = message.id in starredMessageIds
                        val isFocusedHighlight = (currentSearchMatchMessageId == message.id) ||
                            (highlightedMessageId == message.id)
                        val msgReactions = effectiveReactionsByMessageId[message.id].orEmpty()
                        val isSelectedInBatch = message.id in selectedMessageIds
                        val toggleThisMessageSelection: () -> Unit = {
                            val next = selectedMessageIds.toMutableSet()
                            if (!next.add(message.id)) {
                                next.remove(message.id)
                            }
                            selectedMessageIds = next
                        }
                        MessageBubbleRow(
                            message = message,
                            simInfo = msgSim,
                            textScale = localTextScale,
                            isUnreadHighlight = isUnreadHighlight,
                            isSpeakingThis = isSpeakingThis,
                            isStarred = isStarred,
                            reactions = msgReactions,
                            searchQuery = if (isSearchOpen) chatSearchQuery else "",
                            isSearchFocused = isFocusedHighlight,
                            selectionMode = inMessageSelectionMode,
                            isSelected = isSelectedInBatch,
                            onToggleSelect = toggleThisMessageSelection,
                            onToggleSpeak = {
                                voiceController.cancelListening()
                                ttsController.toggleMessage(
                                    messageId = message.id,
                                    text = message.body,
                                    isIncoming = message.isIncoming
                                )
                            },
                            onCopyOtp = { otp ->
                                clipboard.setText(AnnotatedString(otp))
                                onFeedback("${strings.codeCopied}: $otp")
                            },
                            onCopySmartEntity = { entity ->
                                clipboard.setText(AnnotatedString(entity.cleanValue))
                                val toast = when (entity.type) {
                                    SmartEntityType.BANK_CARD -> "${fStrings.copiedCardToast}: ${entity.displayLabel}"
                                    SmartEntityType.SHEBA -> "${fStrings.copiedShebaToast}: ${entity.displayLabel}"
                                    SmartEntityType.PHONE_NUMBER -> "${fStrings.copiedPhoneToast}: ${entity.cleanValue}"
                                    SmartEntityType.URL,
                                    SmartEntityType.EMAIL,
                                    SmartEntityType.GEO_URI,
                                    SmartEntityType.USSD,
                                    SmartEntityType.OTP -> "${strings.messageCopied}: ${entity.displayLabel}"
                                }
                                onFeedback(toast)
                            },
                            onSmartSpanClick = { span ->
                                when (span.type) {
                                    SmartEntityType.URL -> {
                                        val ok = SmsLinkLauncher.openWebUrl(context, span.cleanValue, strings.isPersian)
                                        if (!ok) {
                                            clipboard.setText(AnnotatedString(span.cleanValue))
                                            onFeedback(
                                                if (strings.isPersian) "مرورگری یافت نشد؛ لینک کپی شد"
                                                else "No browser found; link copied"
                                            )
                                        }
                                    }
                                    SmartEntityType.GEO_URI -> {
                                        val ok = SmsLinkLauncher.openGeoUri(context, span.cleanValue, strings.isPersian)
                                        if (!ok) {
                                            clipboard.setText(AnnotatedString(span.cleanValue))
                                            onFeedback(
                                                if (strings.isPersian) "برنامه نقشه یافت نشد؛ مختصات کپی شد"
                                                else "No map app found; location copied"
                                            )
                                        }
                                    }
                                    SmartEntityType.USSD -> {
                                        SmsLinkLauncher.dialNumberOrUssd(context, span.cleanValue)
                                    }
                                    SmartEntityType.PHONE_NUMBER,
                                    SmartEntityType.EMAIL -> {
                                        activeSmartSpanForDialog = span
                                    }
                                    SmartEntityType.BANK_CARD -> {
                                        clipboard.setText(AnnotatedString(span.cleanValue))
                                        onFeedback("${fStrings.copiedCardToast}: ${span.displayLabel}")
                                    }
                                    SmartEntityType.SHEBA -> {
                                        clipboard.setText(AnnotatedString(span.cleanValue))
                                        onFeedback("${fStrings.copiedShebaToast}: ${span.displayLabel}")
                                    }
                                    SmartEntityType.OTP -> {
                                        clipboard.setText(AnnotatedString(span.cleanValue))
                                        onFeedback("${strings.codeCopied}: ${span.cleanValue}")
                                    }
                                }
                            },
                            onDialSmartPhone = { phone ->
                                SmsLinkLauncher.dialNumberOrUssd(context, phone)
                            },
                            onOpenSmartUrl = { url ->
                                SmsLinkLauncher.openWebUrl(context, url, strings.isPersian)
                            },
                            onDoubleClick = {
                                if (inMessageSelectionMode) toggleThisMessageSelection()
                                else quickReactionTargetMessage = message
                            },
                            onReactionBadgeClick = {
                                if (inMessageSelectionMode) toggleThisMessageSelection()
                                else quickReactionTargetMessage = message
                            },
                            onLongClick = {
                                if (inMessageSelectionMode) toggleThisMessageSelection()
                                else selectedMessageForActions = message
                            }
                        )
                    }
                }

                // Floating pinch-to-zoom percentage pill + 1-tap reset to 100%
                androidx.compose.animation.AnimatedVisibility(
                    visible = showZoomIndicator,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 10.dp)
                ) {
                    val percentInt = (localTextScale * 100f).roundToInt()
                    val percentStr = PhoneNumberUtilsExt.localizeDigits("$percentInt%", strings.isPersian)
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.92f),
                        shadowElevation = 4.dp,
                        modifier = Modifier.testTag("message_text_zoom_indicator")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FormatSize,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.inverseOnSurface,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${strings.messageTextSizeLabel}: $percentStr",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.inverseOnSurface
                            )
                            if (percentInt != 100) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            localTextScale = 1.0f
                                            latestOnMessageTextScaleChange(1.0f)
                                            zoomHideTrigger++
                                        }
                                        .testTag("message_text_zoom_reset_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = strings.resetTextSize,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = strings.resetTextSize,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Pending Scheduled SMS Banner for this contact
            if (state.pendingScheduled.isNotEmpty()) {
                ScheduledInlineBanner(
                    items = state.pendingScheduled,
                    onSendNow = onSendScheduledNow,
                    onCancel = onCancelScheduled
                )
            }

            // Live TTS Voice Playback Bar (stop + quick speed cycle + progress)
            TtsLivePlaybackBar(
                state = ttsState,
                onCycleSpeed = {
                    val nextRate = SmsTtsController.nextSpeedPreset(ttsState.speechRate)
                    onTtsSpeechRateChange(nextRate)
                },
                onStop = { ttsController.stop() }
            )

            // Live Offline Voice Dictation Overlay
            VoiceDictationOverlay(
                state = voiceState,
                isCancelZone = isVoiceCancelZone,
                onToggleLocale = { voiceController.toggleVoiceLocale() }
            )

            val isSpeakingDraft = ttsState.isSpeaking && ttsState.activeSource is TtsPlaybackSource.Draft

            if (inMessageSelectionMode) {
                val selectedMessagesList = remember(visibleMessages, selectedMessageIds) {
                    visibleMessages.filter { it.id in selectedMessageIds }
                }
                val hasSelection = selectedMessagesList.isNotEmpty()
                val allSelectedAreStarred = hasSelection && selectedMessagesList.all { it.id in starredMessageIds }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("conversation_selection_bottom_bar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val buildFormattedSelectionText: () -> String = {
                            if (selectedMessagesList.size == 1) {
                                selectedMessagesList.firstOrNull()?.body.orEmpty()
                            } else {
                                selectedMessagesList.joinToString("\n\n") { it.body }
                            }
                        }

                        SelectionBottomActionItem(
                            icon = Icons.Filled.ContentCopy,
                            label = if (strings.isPersian) "کپی" else "Copy",
                            enabled = hasSelection,
                            tint = MaterialTheme.colorScheme.onSurface,
                            testTag = "conversation_batch_copy_button",
                            onClick = {
                                clipboard.setText(AnnotatedString(buildFormattedSelectionText()))
                                onFeedback(strings.messageCopied)
                                isMultiSelectActive = false
                                selectedMessageIds = emptySet()
                            }
                        )
                        SelectionBottomActionItem(
                            icon = Icons.AutoMirrored.Filled.Forward,
                            label = if (strings.isPersian) "بازارسال" else "Forward",
                            enabled = hasSelection && selectedMessagesList.any { it.body.isNotBlank() },
                            tint = MaterialTheme.colorScheme.primary,
                            testTag = "conversation_batch_forward_button",
                            onClick = {
                                val textToForward = buildFormattedSelectionText()
                                isMultiSelectActive = false
                                selectedMessageIds = emptySet()
                                onForwardMessage(textToForward)
                            }
                        )
                        SelectionBottomActionItem(
                            icon = Icons.Filled.Share,
                            label = if (strings.isPersian) "اشتراک" else "Share",
                            enabled = hasSelection,
                            tint = MaterialTheme.colorScheme.onSurface,
                            testTag = "conversation_batch_share_button",
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, buildFormattedSelectionText())
                                }
                                runCatching {
                                    context.startActivity(
                                        Intent.createChooser(
                                            sendIntent,
                                            if (strings.isPersian) "اشتراک‌گذاری پیام‌ها" else "Share messages"
                                        )
                                    )
                                }
                            }
                        )
                        SelectionBottomActionItem(
                            icon = if (allSelectedAreStarred) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            label = if (allSelectedAreStarred) {
                                if (strings.isPersian) "بی‌ستاره" else "Unstar"
                            } else {
                                if (strings.isPersian) "ستاره" else "Star"
                            },
                            enabled = hasSelection,
                            tint = MaterialTheme.colorScheme.tertiary,
                            testTag = "conversation_batch_star_button",
                            onClick = {
                                onSetMessagesStarred(selectedMessagesList, !allSelectedAreStarred)
                                isMultiSelectActive = false
                                selectedMessageIds = emptySet()
                            }
                        )
                        SelectionBottomActionItem(
                            icon = Icons.Filled.Delete,
                            label = strings.delete,
                            enabled = hasSelection,
                            tint = MaterialTheme.colorScheme.error,
                            testTag = "conversation_batch_delete_button",
                            onClick = { showBatchDeleteMessagesDialog = true }
                        )
                    }
                }
            } else {
            // Attached Shared Image Strip (for MMS sending)
            if (attachedImageUris.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("composer_attachments_strip")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Text(
                                    text = fStrings.mmsAttachmentBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            val countStr = PhoneNumberUtilsExt.localizeDigits(
                                attachedImageUris.size.toString(),
                                strings.isPersian
                            )
                            Text(
                                text = String.format(fStrings.shareImagesCountFormat, countStr),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(attachedImageUris.distinct(), key = { it }) { uriStr ->
                                Box(modifier = Modifier.size(68.dp)) {
                                    AsyncImage(
                                        model = uriStr,
                                        contentDescription = fStrings.shareContentPreviewTitle,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.72f),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(3.dp)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .clickable { onRemoveAttachment(uriStr) }
                                            .testTag("remove_attachment_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = fStrings.removeAttachmentDesc,
                                                tint = MaterialTheme.colorScheme.surface,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Full-width Minimal Icon Composer with Synchronized Text Scaling + Offline Quick Templates
            MessageComposerBar(
                value = messageInputValue,
                focusRequester = composerFocusRequester,
                hasAttachments = attachedImageUris.isNotEmpty(),
                textScale = localTextScale,
                onValueChange = { updated ->
                    if (ttsState.activeSource is TtsPlaybackSource.Draft && ttsState.isSpeaking && updated.text != messageInput) {
                        ttsController.stop()
                    }
                    if (updated.text != messageInput) {
                        userModifiedDraft = true
                    }
                    messageInputValue = updated
                },
                activeSims = activeSims,
                currentSim = currentSim,
                showSimDropdown = showSimDropdown,
                onToggleSimDropdown = { showSimDropdown = it },
                onSelectSim = {
                    onSelectSim(it)
                    showSimDropdown = false
                },
                isSpeakingDraft = isSpeakingDraft,
                onToggleDraftSpeak = {
                    voiceController.cancelListening()
                    ttsController.toggleDraft(messageInput)
                },
                onOpenTemplates = { showQuickTemplatesSheet = true },
                voiceState = voiceState,
                isVoiceCancelZone = isVoiceCancelZone,
                hasMicPermission = hasMicPermission,
                onRequestMicPermission = {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onToggleVoiceLocale = { voiceController.toggleVoiceLocale() },
                onVoiceHoldStart = {
                    val grantedNow = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    hasMicPermission = grantedNow
                    if (!grantedNow) {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        ttsController.stop()
                        voiceController.startListening()
                    }
                },
                onVoiceCancelZoneChange = { isVoiceCancelZone = it },
                onVoiceHoldRelease = { voiceController.stopListening() },
                onVoiceHoldCancel = {
                    voiceController.cancelListening()
                    onFeedback(strings.voiceCancelled)
                },
                onVoiceShortTap = {
                    val wasLoading = voiceState.isLoadingModel
                    voiceController.cancelListening()
                    onFeedback(
                        if (wasLoading && strings.isPersian) {
                            "مدل بزرگ صوتی چند لحظه زمان برای بارگذاری نیاز دارد؛ دکمه میکروفون را نگه دارید."
                        } else if (wasLoading) {
                            "Hold the mic button while the voice model loads."
                        } else {
                            strings.voiceHoldToSpeakHint
                        }
                    )
                },
                onScheduleClick = {
                    if (messageInput.isNotBlank()) {
                        showScheduleSheet = true
                    }
                },
                onSendClick = {
                    val body = messageInput.trim()
                    val currentImages = attachedImageUris
                    if (body.isNotEmpty() || currentImages.isNotEmpty()) {
                        voiceController.cancelListening()
                        ttsController.stop()
                        val grantedNow = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.SEND_SMS
                        ) == PackageManager.PERMISSION_GRANTED
                        hasSendSmsPermission = grantedNow
                        if (grantedNow) {
                            if (currentImages.isNotEmpty()) {
                                onSendMmsMessage(body, currentImages)
                            } else {
                                onSendMessage(body)
                            }
                            messageInputValue = TextFieldValue("")
                            userModifiedDraft = true
                            latestOnSaveDraft("")
                        } else {
                            pendingSendBody = body
                            pendingSendAttachments = currentImages
                            sendSmsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
                        }
                    }
                }
            )
            }
        }
    }

    if (showQuickTemplatesSheet) {
        QuickTemplatesBottomSheet(
            templates = quickTemplates,
            onSelectTemplate = { expandedBody ->
                val updated = if (messageInput.isBlank()) {
                    expandedBody
                } else {
                    "${messageInput.trimEnd()} $expandedBody"
                }
                messageInputValue = TextFieldValue(
                    text = updated,
                    selection = TextRange(updated.length)
                )
                userModifiedDraft = true
                showQuickTemplatesSheet = false
            },
            onAddTemplate = { title, body ->
                onAddQuickTemplate(title, body)
                onFeedback(strings.quickTemplatesSavedToast)
            },
            onUpdateTemplate = { id, title, body ->
                onUpdateQuickTemplate(id, title, body)
                onFeedback(strings.quickTemplatesSavedToast)
            },
            onDeleteTemplate = onDeleteQuickTemplate,
            onDismiss = { showQuickTemplatesSheet = false }
        )
    }

    if (showChatStarredSheet) {
        StarredMessagesBottomSheet(
            title = strings.starredInThisChat,
            starredItems = starredMessagesInChat,
            onCopyText = { text ->
                clipboard.setText(AnnotatedString(text))
                onFeedback(strings.messageCopied)
            },
            onRemoveStar = onRemoveStarredMessage,
            onOpenConversation = { starred ->
                showChatStarredSheet = false
                val targetIndex = visibleMessages.indexOfFirst { it.id == starred.messageId }
                if (targetIndex >= 0) {
                    highlightedMessageId = starred.messageId
                    coroutineScope.launch {
                        listState.animateScrollToItem(targetIndex)
                        delay(2_400L)
                        if (highlightedMessageId == starred.messageId) {
                            highlightedMessageId = null
                        }
                    }
                }
            },
            onDismiss = { showChatStarredSheet = false }
        )
    }

    if (showCategoryDialog) {
        CategoryPickerDialog(
            currentManualCategory = state.manualCategory,
            onSelect = { cat ->
                onSetCustomCategory(null)
                onSetCategory(cat)
            },
            customRules = categoryRules.filter { !it.isBuiltIn },
            currentCustomCategoryId = state.customCategoryId,
            onSelectCustom = { customId ->
                onSetCustomCategory(customId)
            },
            onDismiss = { showCategoryDialog = false }
        )
    }

    if (showDeleteThreadDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteThreadDialog = false },
            title = { Text(strings.deleteThreadTitle) },
            text = { Text(strings.deleteThreadMessage) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteThreadDialog = false
                        onDeleteThread()
                    }
                ) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteThreadDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showBatchDeleteMessagesDialog && selectedMessageIds.isNotEmpty()) {
        val countStr = PhoneNumberUtilsExt.localizeDigits(selectedMessageIds.size.toString(), strings.isPersian)
        AlertDialog(
            onDismissRequest = { showBatchDeleteMessagesDialog = false },
            title = {
                Text(
                    if (strings.isPersian) "حذف $countStr پیامک؟"
                    else "Delete $countStr message(s)?"
                )
            },
            text = {
                Text(
                    if (strings.isPersian) {
                        "پیامک‌های انتخاب‌شده به سطل زباله منتقل می‌شوند و تا قبل از پاک‌سازی خودکار قابل بازیابی هستند."
                    } else {
                        "Selected messages will move to Trash and can be restored before auto-deletion."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val idsToDelete = selectedMessageIds.toList()
                        showBatchDeleteMessagesDialog = false
                        isMultiSelectActive = false
                        selectedMessageIds = emptySet()
                        onDeleteMessages(idsToDelete)
                    },
                    modifier = Modifier.testTag("confirm_batch_delete_messages_button")
                ) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteMessagesDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showScheduleSheet) {
        ScheduleSmsBottomSheet(
            onScheduleConfirmed = { triggerAtMillis ->
                val body = messageInput.trim()
                if (body.isNotEmpty()) {
                    ttsController.stop()
                    onScheduleMessage(body, triggerAtMillis)
                    messageInputValue = TextFieldValue("")
                    userModifiedDraft = true
                    latestOnSaveDraft("")
                }
                showScheduleSheet = false
            },
            onDismiss = { showScheduleSheet = false }
        )
    }

    if (showOfflinePackDialog) {
        val isTinyAsrEngine = preferences.voiceEngineType == VoiceEngineType.TELEGRAM_TINY_ASR
        val recommendedModel = remember(voiceState.voiceLocale, isTinyAsrEngine) {
            if (isTinyAsrEngine) {
                VoiceModelCatalog.modelsForFormat(
                    voiceState.voiceLocale,
                    com.example.voice.ModelEngineFormat.TINY_ASR_ONNX
                ).firstOrNull()
            } else {
                VoiceModelCatalog.modelsForLocale(voiceState.voiceLocale)
                    .firstOrNull { it.isRecommended && it.format == com.example.voice.ModelEngineFormat.VOSK_ZIP }
                    ?: VoiceModelCatalog.modelsForLocale(voiceState.voiceLocale).firstOrNull()
            }
        }
        val recommendedInstallState = recommendedModel?.let { voiceModelStates[it.id] }
            ?: ModelInstallState.NotInstalled
        var sawNonInstalledState by remember(recommendedModel?.id) {
            mutableStateOf(recommendedInstallState !is ModelInstallState.Installed)
        }

        LaunchedEffect(isTinyAsrEngine, recommendedInstallState) {
            if (recommendedInstallState !is ModelInstallState.Installed) {
                sawNonInstalledState = true
            } else if (isTinyAsrEngine && sawNonInstalledState) {
                sawNonInstalledState = false
                showOfflinePackDialog = false
                voiceController.startListening(voiceState.voiceLocale)
            }
        }

        OfflineVoicePackDialog(
            voiceLocale = voiceState.voiceLocale,
            recommendedModel = recommendedModel,
            recommendedInstallState = recommendedInstallState,
            onQuickDownloadRecommended = {
                if (recommendedModel != null) {
                    onQuickDownloadVoiceModel(recommendedModel)
                }
            },
            onCancelQuickDownload = {
                if (recommendedModel != null) {
                    onCancelVoiceModelDownload(recommendedModel.id)
                }
            },
            onOpenAppVoiceSettings = {
                showOfflinePackDialog = false
                onOpenVoiceSettings()
            },
            onUseStandardRecognizer = {
                onSwitchToStandardVoiceEngine()
                showOfflinePackDialog = false
                onFeedback(strings.voiceStandardModeEnabled)
            },
            onDismiss = { showOfflinePackDialog = false }
        )
    }

    missingNeuralTtsLocale?.let { missingLocale ->
        val recModel = remember(missingLocale, preferences.ttsVoiceGender) {
            TtsModelCatalog.recommendedForLocale(missingLocale, preferences.ttsVoiceGender)
        }
        val recInstallState = ttsModelStates[recModel.id] ?: ModelInstallState.NotInstalled
        LaunchedEffect(recInstallState) {
            if (recInstallState is ModelInstallState.Installed) {
                missingNeuralTtsLocale = null
            }
        }
        TtsMissingNeuralModelDialog(
            missingLocale = missingLocale,
            recommendedModel = recModel,
            installState = recInstallState,
            onQuickDownload = { onQuickDownloadTtsModel(recModel) },
            onCancelDownload = { onCancelTtsModelDownload(recModel.id) },
            onOpenTtsSettings = {
                missingNeuralTtsLocale = null
                onOpenVoiceSettings()
            },
            onSwitchToSystemTts = {
                onSwitchToSystemTtsEngine()
                missingNeuralTtsLocale = null
                onFeedback(strings.ttsSystemModeEnabled)
            },
            onDismiss = { missingNeuralTtsLocale = null }
        )
    }

    missingTtsVoiceLocale?.let { missingLocale ->
        TtsMissingVoiceDialog(
            missingLocale = missingLocale,
            onInstallTtsData = {
                missingTtsVoiceLocale = null
                SmsTtsController.openInstallTtsData(context)
            },
            onOpenTtsSettings = {
                missingTtsVoiceLocale = null
                SmsTtsController.openTtsSettings(context)
            },
            onOpenGoogleSpeechStore = {
                missingTtsVoiceLocale = null
                OfflineVoiceInputController.openGoogleSpeechPlayStore(context)
            },
            onDismiss = { missingTtsVoiceLocale = null }
        )
    }

    val spotlightMessage = selectedMessageForActions ?: quickReactionTargetMessage
    spotlightMessage?.let { msg ->
        val showActions = selectedMessageForActions != null
        val isSpeakingSelected = ttsState.isSpeaking &&
            (ttsState.activeSource as? TtsPlaybackSource.Message)?.messageId == msg.id
        val isStarredMsg = msg.id in starredMessageIds
        val msgReactions = effectiveReactionsByMessageId[msg.id].orEmpty()
        val myActiveEmoji = msgReactions.firstOrNull { it.isFromMe }?.emoji
        AppleTapbackSpotlightOverlay(
            message = msg,
            reactions = msgReactions,
            activeMyEmoji = myActiveEmoji,
            textScale = localTextScale,
            showActionsMenu = showActions,
            isSpeakingSelected = isSpeakingSelected,
            isStarred = isStarredMsg,
            onSelectReaction = { kind ->
                quickReactionTargetMessage = null
                selectedMessageForActions = null
                sendSmsReaction(msg, kind)
            },
            onRetrySend = {
                val grantedNow = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.SEND_SMS
                ) == PackageManager.PERMISSION_GRANTED
                if (grantedNow) {
                    onSendMessage(msg.body)
                } else {
                    pendingSendBody = msg.body
                    sendSmsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
                }
                selectedMessageForActions = null
            },
            onToggleSpeak = {
                voiceController.cancelListening()
                ttsController.toggleMessage(
                    messageId = msg.id,
                    text = msg.body,
                    isIncoming = msg.isIncoming
                )
                selectedMessageForActions = null
            },
            onToggleStar = {
                onToggleStarMessage(msg)
                selectedMessageForActions = null
            },
            onCopy = {
                clipboard.setText(AnnotatedString(msg.body))
                onFeedback(strings.messageCopied)
                selectedMessageForActions = null
            },
            onForward = {
                quickReactionTargetMessage = null
                selectedMessageForActions = null
                onForwardMessage(msg.body)
            },
            onShowDetails = {
                messageForDetails = msg
                quickReactionTargetMessage = null
                selectedMessageForActions = null
            },
            onSelectText = {
                messageForTextSelection = msg
                quickReactionTargetMessage = null
                selectedMessageForActions = null
            },
            onSelectMultiple = {
                isMultiSelectActive = true
                selectedMessageIds = selectedMessageIds + msg.id
                quickReactionTargetMessage = null
                selectedMessageForActions = null
            },
            onDelete = {
                onDeleteMessage(msg.id)
                selectedMessageForActions = null
            },
            onDismiss = {
                quickReactionTargetMessage = null
                selectedMessageForActions = null
            }
        )
    }

    messageForDetails?.let { msg ->
        MessageDetailsDialog(
            message = msg,
            contactName = state.displayName,
            activeSims = activeSims,
            onCopyDetails = { summary ->
                clipboard.setText(AnnotatedString(summary))
                onFeedback(if (strings.isPersian) "جزئیات پیامک کپی شد" else "Message details copied")
            },
            onForward = {
                messageForDetails = null
                onForwardMessage(msg.body)
            },
            onDismiss = { messageForDetails = null }
        )
    }

    messageForTextSelection?.let { msg ->
        MessageTextSelectionDialog(
            messageBody = msg.body,
            otpCode = msg.otpCode,
            isIncoming = msg.isIncoming,
            onFeedback = onFeedback,
            onDismiss = { messageForTextSelection = null }
        )
    }

    activeSmartSpanForDialog?.let { span ->
        SmartEntityActionDialog(
            span = span,
            onCopy = { copied ->
                clipboard.setText(AnnotatedString(copied))
                val toast = if (span.type == SmartEntityType.PHONE_NUMBER) {
                    "${fStrings.copiedPhoneToast}: $copied"
                } else {
                    if (strings.isPersian) "ایمیل کپی شد: $copied" else "Email copied: $copied"
                }
                onFeedback(toast)
            },
            onDismiss = { activeSmartSpanForDialog = null }
        )
    }
}

@Composable
private fun DateDividerHeader(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun UnreadMessagesDivider(unreadCount: Int) {
    val strings = LocalAppStrings.current
    val countText = PhoneNumberUtilsExt.localizeDigits(unreadCount.coerceAtLeast(1).toString(), strings.isPersian)
    val label = if (unreadCount <= 1) {
        strings.unreadDividerSingle
    } else {
        String.format(strings.unreadDividerMultipleFormat, countText)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .testTag("unread_messages_divider"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun MessageBubbleRow(
    message: SmsMessage,
    simInfo: SimInfo?,
    textScale: Float = 1.0f,
    isUnreadHighlight: Boolean = false,
    isSpeakingThis: Boolean = false,
    isStarred: Boolean = false,
    reactions: List<MessageReaction> = emptyList(),
    searchQuery: String = "",
    isSearchFocused: Boolean = false,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onToggleSpeak: () -> Unit = {},
    onCopyOtp: (String) -> Unit,
    onCopySmartEntity: (SmartSmsEntity) -> Unit = {},
    onSmartSpanClick: (SmartTextSpan) -> Unit = {},
    onDialSmartPhone: (String) -> Unit = {},
    onOpenSmartUrl: (String) -> Unit = {},
    onDoubleClick: () -> Unit = {},
    onReactionBadgeClick: () -> Unit = {},
    onLongClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val fStrings = remember(strings.isPersian) { smartFeatureStrings(strings.isPersian) }
    val smartEntities = remember(message.body, message.otpCode) {
        SmartEntityExtractor.extract(body = message.body, otpCode = message.otpCode)
    }
    val isIncoming = message.isIncoming
    val highlightUnread = isIncoming && isUnreadHighlight
    val baseBodyStyle = MaterialTheme.typography.bodyLarge
    val scaledBodyStyle = remember(baseBodyStyle, textScale) {
        baseBodyStyle.copy(
            fontSize = baseBodyStyle.fontSize * textScale,
            lineHeight = baseBodyStyle.lineHeight * textScale
        )
    }

    val bubbleShape = if (isIncoming) {
        RoundedCornerShape(topStart = 6.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 20.dp)
    } else {
        RoundedCornerShape(topStart = 20.dp, topEnd = 6.dp, bottomEnd = 20.dp, bottomStart = 20.dp)
    }

    val bubbleColor = when {
        highlightUnread -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
        isIncoming -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> MaterialTheme.colorScheme.primary
    }
    val bubbleBorder = when {
        isSearchFocused -> BorderStroke(2.dp, MaterialTheme.colorScheme.tertiary)
        isSpeakingThis && isIncoming -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        isSpeakingThis -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.tertiaryContainer)
        highlightUnread -> BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
        else -> null
    }
    val textColor = when {
        highlightUnread -> MaterialTheme.colorScheme.onSurface
        isIncoming -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onPrimary
    }
    val matchHighlightBg = if (isIncoming) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.28f)
    }
    val matchHighlightFg = if (isIncoming) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onPrimary
    }
    val inlineLinkColor = if (isIncoming) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onPrimary
    }
    val secondaryEntityColor = if (isIncoming) {
        MaterialTheme.colorScheme.tertiary
    } else {
        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.92f)
    }
    val annotatedBody = remember(
        message.body,
        message.otpCode,
        searchQuery,
        matchHighlightBg,
        matchHighlightFg,
        inlineLinkColor,
        secondaryEntityColor,
        isIncoming
    ) {
        buildInteractiveMessageText(
            body = message.body,
            otpCode = message.otpCode,
            searchQuery = searchQuery,
            highlightBackground = matchHighlightBg,
            highlightForeground = matchHighlightFg,
            linkColor = inlineLinkColor,
            secondaryEntityColor = secondaryEntityColor,
            isIncoming = isIncoming,
            onSpanClick = { span ->
                if (selectionMode) onToggleSelect() else onSmartSpanClick(span)
            }
        )
    }

    val hasReactions = reactions.isNotEmpty()
    val rowHighlightBg = if (selectionMode && isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
    } else {
        Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(rowHighlightBg)
            .then(
                if (selectionMode) Modifier.clickable(onClick = onToggleSelect)
                else Modifier
            )
            .padding(top = if (hasReactions) 12.dp else 0.dp, start = 2.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selectionMode) {
            Icon(
                imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (isSelected) {
                    if (strings.isPersian) "انتخاب شده" else "Selected"
                } else {
                    if (strings.isPersian) "انتخاب نشده" else "Not selected"
                },
                tint = if (isSelected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(24.dp)
            )
        }
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = if (isIncoming) Alignment.CenterStart else Alignment.CenterEnd
        ) {
        Box {
            Surface(
                shape = bubbleShape,
                color = bubbleColor,
                border = bubbleBorder,
                modifier = Modifier
                    .padding(
                        end = if (hasReactions && isIncoming) 8.dp else 0.dp,
                        start = if (hasReactions && !isIncoming) 8.dp else 0.dp
                    )
                    .widthIn(max = 310.dp)
                    .clip(bubbleShape)
                    .combinedClickable(
                        onClick = { if (selectionMode) onToggleSelect() },
                        onDoubleClick = onDoubleClick,
                        onLongClick = onLongClick
                    )
            ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (highlightUnread) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(bottom = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Text(
                            text = strings.unreadBadgeNew,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    text = annotatedBody,
                    style = scaledBodyStyle,
                    color = textColor
                )

                if (message.otpCode != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FilledTonalButton(
                        onClick = { onCopyOtp(message.otpCode) },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("copy_otp_button_${message.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${strings.copyCode}: ${message.otpCode}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (smartEntities.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    val chipBg = if (isIncoming) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f)
                    }
                    val chipFg = if (isIncoming) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimary
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        smartEntities.forEachIndexed { idx, entity ->
                            when (entity.type) {
                                SmartEntityType.BANK_CARD,
                                SmartEntityType.SHEBA -> {
                                    val icon = if (entity.type == SmartEntityType.BANK_CARD) {
                                        Icons.Filled.CreditCard
                                    } else {
                                        Icons.Filled.AccountBalance
                                    }
                                    val prefix = if (entity.type == SmartEntityType.BANK_CARD) {
                                        fStrings.copyCardChipPrefix
                                    } else {
                                        fStrings.copyShebaChipPrefix
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = chipBg,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onCopySmartEntity(entity) }
                                            .testTag("smart_entity_chip_${message.id}_$idx")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = prefix,
                                                tint = chipFg,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "$prefix: ${entity.displayLabel}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = chipFg,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Icon(
                                                imageVector = Icons.Filled.ContentCopy,
                                                contentDescription = null,
                                                tint = chipFg.copy(alpha = 0.8f),
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                                SmartEntityType.PHONE_NUMBER -> {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = chipBg,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { onCopySmartEntity(entity) }
                                                .testTag("smart_phone_copy_${message.id}_$idx")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.ContentCopy,
                                                    contentDescription = fStrings.copyPhoneChipPrefix,
                                                    tint = chipFg,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    text = PhoneNumberUtilsExt.localizeDigits(
                                                        entity.displayLabel,
                                                        strings.isPersian
                                                    ),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = chipFg,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = chipBg,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { onDialSmartPhone(entity.cleanValue) }
                                                .testTag("smart_phone_dial_${message.id}_$idx")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Call,
                                                    contentDescription = fStrings.dialPhoneAction,
                                                    tint = chipFg,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                SmartEntityType.URL -> {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = chipBg,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onOpenSmartUrl(entity.cleanValue) }
                                            .testTag("smart_url_chip_${message.id}_$idx")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.OpenInNew,
                                                contentDescription = fStrings.openLinkChipLabel,
                                                tint = chipFg,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = entity.displayLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = chipFg,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                SmartEntityType.EMAIL,
                                SmartEntityType.GEO_URI,
                                SmartEntityType.USSD,
                                SmartEntityType.OTP -> Unit
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.align(Alignment.End)
                ) {
                    MessageBubbleSpeakButton(
                        messageId = message.id,
                        isSpeakingThis = isSpeakingThis,
                        isIncoming = isIncoming,
                        baseTint = textColor.copy(alpha = 0.8f),
                        onClick = onToggleSpeak
                    )
                    if (isStarred) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = strings.starMessage,
                            tint = if (isIncoming) MaterialTheme.colorScheme.tertiary else textColor,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    if (simInfo != null) {
                        SimPillBadge(simInfo = simInfo, compact = true)
                    }
                    Text(
                        text = JalaliCalendar.formatTime(message.dateMillis, strings.isPersian),
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor.copy(alpha = 0.72f)
                    )
                    if (!isIncoming) {
                        val statusIcon = when (message.deliveryStatus) {
                            DeliveryStatus.DELIVERED -> Icons.Filled.DoneAll
                            DeliveryStatus.SENT -> Icons.Filled.Done
                            DeliveryStatus.FAILED -> Icons.Filled.ErrorOutline
                            DeliveryStatus.PENDING -> Icons.Outlined.Schedule
                            DeliveryStatus.NONE -> null
                        }
                        if (statusIcon != null) {
                            Icon(
                                imageVector = statusIcon,
                                contentDescription = null,
                                tint = when (message.deliveryStatus) {
                                    DeliveryStatus.FAILED -> MaterialTheme.colorScheme.errorContainer
                                    DeliveryStatus.DELIVERED -> textColor
                                    else -> textColor.copy(alpha = 0.65f)
                                },
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
            }
            if (hasReactions) {
                MessageReactionBadgesRow(
                    reactions = reactions,
                    isIncoming = isIncoming,
                    onClick = onReactionBadgeClick,
                    modifier = Modifier
                        .align(if (isIncoming) Alignment.TopEnd else Alignment.TopStart)
                        .offset(y = (-14).dp)
                        .zIndex(2f)
                )
            }
        }
    }
    }
}

@Composable
private fun SelectionBottomActionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    tint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val contentAlpha = if (enabled) 1f else 0.38f
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint.copy(alpha = contentAlpha),
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint.copy(alpha = contentAlpha),
            maxLines = 1
        )
    }
}

@Composable
private fun ScheduledInlineBanner(
    items: List<ScheduledSmsItem>,
    onSendNow: (ScheduledSmsItem) -> Unit,
    onCancel: (Long) -> Unit
) {
    val strings = LocalAppStrings.current
    val nextItem = items.firstOrNull() ?: return
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Schedule,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${strings.scheduledBannerTitle} • ${JalaliCalendar.formatFullDateTime(nextItem.scheduledAtMillis, strings.isPersian)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = nextItem.body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(onClick = { onSendNow(nextItem) }) {
                Text(strings.sendNow)
            }
            IconButton(
                onClick = { onCancel(nextItem.id) }
            ) {
                Icon(
                    imageVector = Icons.Filled.Cancel,
                    contentDescription = strings.cancel,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun InChatSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    matchCount: Int,
    currentMatchIndex: Int,
    onPrevMatch: () -> Unit,
    onNextMatch: () -> Unit,
    onClose: () -> Unit
) {
    val strings = LocalAppStrings.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = strings.searchInChatHint,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("chat_search_input")
                        )
                    }
                    if (query.isNotBlank()) {
                        val counterText = if (matchCount == 0) {
                            strings.searchInChatNoMatch
                        } else {
                            PhoneNumberUtilsExt.localizeDigits(
                                "${currentMatchIndex + 1}/$matchCount",
                                strings.isPersian
                            )
                        }
                        Text(
                            text = counterText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (matchCount == 0) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            IconButton(
                onClick = onPrevMatch,
                enabled = matchCount > 1,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("chat_search_prev_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowUp,
                    contentDescription = strings.searchPrevMatch
                )
            }
            IconButton(
                onClick = onNextMatch,
                enabled = matchCount > 1,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("chat_search_next_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = strings.searchNextMatch
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("chat_search_close_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = strings.cancel
                )
            }
        }
    }
}

@Composable
private fun MessageComposerBar(
    value: TextFieldValue,
    focusRequester: FocusRequester,
    hasAttachments: Boolean = false,
    textScale: Float,
    onValueChange: (TextFieldValue) -> Unit,
    activeSims: List<SimInfo>,
    currentSim: SimInfo?,
    showSimDropdown: Boolean,
    onToggleSimDropdown: (Boolean) -> Unit,
    onSelectSim: (Int) -> Unit,
    isSpeakingDraft: Boolean,
    onToggleDraftSpeak: () -> Unit,
    onOpenTemplates: () -> Unit,
    voiceState: VoiceInputState,
    isVoiceCancelZone: Boolean,
    hasMicPermission: Boolean,
    onRequestMicPermission: () -> Unit,
    onToggleVoiceLocale: () -> Unit,
    onVoiceHoldStart: () -> Unit,
    onVoiceCancelZoneChange: (Boolean) -> Unit,
    onVoiceHoldRelease: () -> Unit,
    onVoiceHoldCancel: () -> Unit,
    onVoiceShortTap: () -> Unit,
    onScheduleClick: () -> Unit,
    onSendClick: () -> Unit
) {
    val text = value.text
    val strings = LocalAppStrings.current
    val lengthInfo = remember(text) { SmsClassifier.calculateLengthInfo(text) }
    val baseInputStyle = MaterialTheme.typography.bodyLarge
    val scaledInputStyle = remember(baseInputStyle, textScale) {
        baseInputStyle.copy(
            fontSize = baseInputStyle.fontSize * textScale,
            lineHeight = baseInputStyle.lineHeight * textScale
        )
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // Row 1: Full-width edge-to-edge typing area (only 4dp side margin) with synchronized text scaling
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (text.isEmpty()) {
                        Text(
                            text = strings.typeMessage,
                            style = scaledInputStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        maxLines = 6,
                        textStyle = scaledInputStyle.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .testTag("composer_message_input")
                    )
                }
            }

            // Row 2: Minimal icon-only action strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    // Offline Quick Templates icon
                    IconButton(
                        onClick = onOpenTemplates,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("composer_templates_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = strings.quickTemplatesTitle,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Minimal Dual-SIM icon with tiny slot number badge
                    if (currentSim != null) {
                        Box {
                            val accent = if (currentSim.slotIndex == 0) Sim1Accent else Sim2Accent
                            val slotStr = PhoneNumberUtilsExt.localizeDigits(
                                "${currentSim.slotIndex + 1}",
                                strings.isPersian
                            )
                            IconButton(
                                onClick = {
                                    if (activeSims.size > 1) onToggleSimDropdown(true)
                                },
                                enabled = activeSims.size > 1,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("composer_sim_selector")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.SimCard,
                                        contentDescription = strings.chooseSim,
                                        tint = accent,
                                        modifier = Modifier.size(21.dp)
                                    )
                                    Text(
                                        text = slotStr,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = showSimDropdown,
                                onDismissRequest = { onToggleSimDropdown(false) }
                            ) {
                                activeSims.forEach { sim ->
                                    val sNum = PhoneNumberUtilsExt.localizeDigits(
                                        "${sim.slotIndex + 1}",
                                        strings.isPersian
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "${if (strings.isPersian) "سیم $sNum" else "SIM $sNum"} — ${sim.carrierName}"
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.SimCard,
                                                contentDescription = null,
                                                tint = if (sim.slotIndex == 0) Sim1Accent else Sim2Accent
                                            )
                                        },
                                        onClick = { onSelectSim(sim.subscriptionId) }
                                    )
                                }
                            }
                        }
                    }

                    // Minimal Schedule icon
                    IconButton(
                        onClick = onScheduleClick,
                        enabled = text.isNotBlank(),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("composer_schedule_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = strings.scheduleMessage,
                            tint = if (text.isNotBlank()) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    // Minimal Draft TTS Preview icon (shown when text is non-blank)
                    if (text.isNotBlank()) {
                        IconButton(
                            onClick = onToggleDraftSpeak,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("draft_tts_preview_button")
                        ) {
                            Icon(
                                imageVector = if (isSpeakingDraft) Icons.Filled.Stop
                                else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (isSpeakingDraft) strings.ttsStopSpeaking
                                else strings.ttsPreviewDraft,
                                tint = if (isSpeakingDraft) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }

                    // Minimal Voice Language icon badge (FA / EN)
                    IconButton(
                        onClick = onToggleVoiceLocale,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("voice_language_toggle")
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = if (voiceState.voiceLocale == VoiceLocale.PERSIAN) "FA" else "EN",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (text.isNotEmpty()) {
                        val counterRaw = "${lengthInfo.remainingInCurrentSegment}/${lengthInfo.segmentCount}"
                        Text(
                            text = PhoneNumberUtilsExt.localizeDigits(counterRaw, strings.isPersian),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }

                    HoldToTalkMicButton(
                        isListening = voiceState.isListening || voiceState.isLoadingModel,
                        isCancelZone = isVoiceCancelZone,
                        hasMicPermission = hasMicPermission,
                        onRequestPermission = onRequestMicPermission,
                        onHoldStart = onVoiceHoldStart,
                        onCancelZoneChange = onVoiceCancelZoneChange,
                        onHoldRelease = onVoiceHoldRelease,
                        onHoldCancel = onVoiceHoldCancel,
                        onShortTap = onVoiceShortTap,
                        minimalStyle = true
                    )

                    FilledIconButton(
                        onClick = onSendClick,
                        enabled = text.isNotBlank() || hasAttachments,
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .padding(4.dp)
                            .testTag("composer_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = strings.send,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
