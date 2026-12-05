package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt
import com.example.model.DeliveryStatus
import com.example.model.ScheduledSmsItem
import com.example.model.SimInfo
import com.example.model.SmsCategory
import com.example.model.SmsMessage
import com.example.model.UserPreferences
import com.example.model.VoiceDefaultLocale
import com.example.tts.TtsModelCatalog
import com.example.tts.TtsModelSpec
import com.example.ui.components.CategoryBadge
import com.example.ui.components.CategoryPickerDialog
import com.example.ui.components.ContactAvatar
import com.example.ui.components.DraftTtsPreviewChip
import com.example.ui.components.HoldToTalkMicButton
import com.example.ui.components.MessageBubbleSpeakButton
import com.example.ui.components.OfflineVoicePackDialog
import com.example.ui.components.ScheduleSmsBottomSheet
import com.example.ui.components.SimPillBadge
import com.example.ui.components.TtsLivePlaybackBar
import com.example.ui.components.TtsMissingNeuralModelDialog
import com.example.ui.components.TtsMissingVoiceDialog
import com.example.ui.components.VoiceDictationOverlay
import com.example.ui.components.VoiceLanguageChip
import com.example.ui.theme.Sim1Accent
import com.example.ui.theme.Sim2Accent
import com.example.ui.viewmodel.ActiveConversationUiState
import com.example.util.JalaliCalendar
import com.example.util.LocalAppStrings
import com.example.util.OfflineVoiceInputController
import com.example.util.PhoneNumberUtilsExt
import com.example.util.SmsClassifier
import com.example.util.SmsTtsController
import com.example.util.TtsPlaybackSource
import com.example.util.VoiceErrorType
import com.example.util.VoiceInputState
import com.example.util.VoiceLocale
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
    activeSims: List<SimInfo>,
    selectedSimId: Int,
    showBackButton: Boolean = true,
    onBack: () -> Unit,
    onSelectSim: (Int) -> Unit,
    onSendMessage: (String) -> Unit,
    onScheduleMessage: (String, Long) -> Unit,
    onCancelScheduled: (Long) -> Unit,
    onSendScheduledNow: (ScheduledSmsItem) -> Unit,
    onTogglePin: () -> Unit,
    onToggleArchive: () -> Unit,
    onSetCategory: (SmsCategory?) -> Unit,
    onDeleteThread: () -> Unit,
    onDeleteMessage: (Long) -> Unit,
    onQuickDownloadVoiceModel: (VoiceModelSpec) -> Unit,
    onCancelVoiceModelDownload: (String) -> Unit,
    onSwitchToStandardVoiceEngine: () -> Unit,
    onQuickDownloadTtsModel: (TtsModelSpec) -> Unit,
    onCancelTtsModelDownload: (String) -> Unit,
    onSwitchToSystemTtsEngine: () -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onTtsSpeechRateChange: (Float) -> Unit,
    onMessageTextScaleChange: (Float) -> Unit,
    onDraftConsumed: () -> Unit,
    onFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current

    if (showBackButton) {
        BackHandler(onBack = onBack)
    }

    var messageInput by rememberSaveable(state.address) { mutableStateOf("") }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var showDeleteThreadDialog by remember { mutableStateOf(false) }
    var showScheduleSheet by remember { mutableStateOf(false) }
    var showSimDropdown by remember { mutableStateOf(false) }
    var showOfflinePackDialog by remember { mutableStateOf(false) }
    var missingNeuralTtsLocale by remember { mutableStateOf<VoiceLocale?>(null) }
    var missingTtsVoiceLocale by remember { mutableStateOf<VoiceLocale?>(null) }
    var isVoiceCancelZone by remember { mutableStateOf(false) }
    var selectedMessageForActions by remember { mutableStateOf<SmsMessage?>(null) }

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

    val latestStrings by rememberUpdatedState(strings)
    val latestOnFeedback by rememberUpdatedState(onFeedback)
    val latestOnSendMessage by rememberUpdatedState(onSendMessage)
    val latestOnMessageTextScaleChange by rememberUpdatedState(onMessageTextScaleChange)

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
        pendingSendBody = null
        if (granted && !queued.isNullOrBlank()) {
            latestOnSendMessage(queued)
            if (messageInput.trim() == queued) {
                messageInput = ""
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
                messageInput = OfflineVoiceInputController.appendTranscript(messageInput, transcript)
            },
            onError = { errorType ->
                when (errorType) {
                    VoiceErrorType.OFFLINE_PACK_MISSING -> showOfflinePackDialog = true
                    VoiceErrorType.UNAVAILABLE -> latestOnFeedback(latestStrings.voiceUnavailable)
                    VoiceErrorType.NO_MATCH -> latestOnFeedback(latestStrings.voiceNoMatch)
                    VoiceErrorType.GENERIC -> latestOnFeedback(latestStrings.voiceGenericError)
                }
            }
        )
    }

    val voiceState by voiceController.state.collectAsStateWithLifecycle()

    LaunchedEffect(preferences) {
        voiceController.updatePreferences(preferences)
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
        if (state.initialDraftText.isNotBlank() && messageInput.isBlank()) {
            messageInput = state.initialDraftText
            onDraftConsumed()
        }
    }

    val listState = rememberLazyListState()
    var hasScrolledInitial by remember(state.threadId, state.address) { mutableStateOf(false) }
    var lastObservedCount by remember(state.threadId, state.address) { mutableStateOf(0) }

    LaunchedEffect(state.threadId, state.address, state.messages.size, state.firstUnreadMessageId) {
        if (state.messages.isEmpty()) return@LaunchedEffect
        if (!hasScrolledInitial) {
            hasScrolledInitial = true
            lastObservedCount = state.messages.size
            val firstUnreadIndex = state.firstUnreadMessageId?.let { targetId ->
                state.messages.indexOfFirst { it.id == targetId }
            } ?: -1
            if (firstUnreadIndex >= 0) {
                listState.scrollToItem(index = firstUnreadIndex, scrollOffset = -28)
            } else {
                listState.scrollToItem(state.messages.lastIndex)
            }
        } else if (state.messages.size > lastObservedCount) {
            lastObservedCount = state.messages.size
            listState.animateScrollToItem(state.messages.lastIndex)
        } else {
            lastObservedCount = state.messages.size
        }
    }

    val simsById = remember(activeSims) { activeSims.associateBy { it.subscriptionId } }
    val currentSim = simsById[selectedSimId] ?: activeSims.firstOrNull()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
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
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                                text = { Text(strings.changeCategory) },
                                leadingIcon = { Icon(Icons.Filled.Category, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showCategoryDialog = true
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
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .navigationBarsPadding()
        ) {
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
                    itemsIndexed(state.messages, key = { _, msg -> msg.id }) { index, message ->
                        val showDateHeader = index == 0 ||
                            !JalaliCalendar.isSameDay(state.messages[index - 1].dateMillis, message.dateMillis)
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
                        MessageBubbleRow(
                            message = message,
                            simInfo = msgSim,
                            textScale = localTextScale,
                            isUnreadHighlight = isUnreadHighlight,
                            isSpeakingThis = isSpeakingThis,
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
                            onLongClick = { selectedMessageForActions = message }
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

            // Message Composer with Dual-SIM Picker + Draft TTS Preview + Offline Hold-to-Talk Voice + Schedule + Length Counter
            MessageComposerBar(
                text = messageInput,
                onTextChange = { updated ->
                    if (ttsState.activeSource is TtsPlaybackSource.Draft && ttsState.isSpeaking) {
                        ttsController.stop()
                    }
                    messageInput = updated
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
                voiceState = voiceState,
                isVoiceCancelZone = isVoiceCancelZone,
                hasMicPermission = hasMicPermission,
                onRequestMicPermission = {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onToggleVoiceLocale = { voiceController.toggleVoiceLocale() },
                onVoiceHoldStart = {
                    ttsController.stop()
                    voiceController.startListening()
                },
                onVoiceCancelZoneChange = { isVoiceCancelZone = it },
                onVoiceHoldRelease = { voiceController.stopListening() },
                onVoiceHoldCancel = {
                    voiceController.cancelListening()
                    onFeedback(strings.voiceCancelled)
                },
                onVoiceShortTap = {
                    voiceController.cancelListening()
                    onFeedback(strings.voiceHoldToSpeakHint)
                },
                onScheduleClick = {
                    if (messageInput.isNotBlank()) {
                        showScheduleSheet = true
                    }
                },
                onSendClick = {
                    val body = messageInput.trim()
                    if (body.isNotEmpty()) {
                        voiceController.cancelListening()
                        ttsController.stop()
                        val grantedNow = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.SEND_SMS
                        ) == PackageManager.PERMISSION_GRANTED
                        hasSendSmsPermission = grantedNow
                        if (grantedNow) {
                            onSendMessage(body)
                            messageInput = ""
                        } else {
                            pendingSendBody = body
                            sendSmsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
                        }
                    }
                }
            )
        }
    }

    if (showCategoryDialog) {
        CategoryPickerDialog(
            currentManualCategory = state.manualCategory,
            onSelect = onSetCategory,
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

    if (showScheduleSheet) {
        ScheduleSmsBottomSheet(
            onScheduleConfirmed = { triggerAtMillis ->
                val body = messageInput.trim()
                if (body.isNotEmpty()) {
                    ttsController.stop()
                    onScheduleMessage(body, triggerAtMillis)
                    messageInput = ""
                }
                showScheduleSheet = false
            },
            onDismiss = { showScheduleSheet = false }
        )
    }

    if (showOfflinePackDialog) {
        val recommendedModel = remember(voiceState.voiceLocale) {
            VoiceModelCatalog.modelsForLocale(voiceState.voiceLocale)
                .firstOrNull { it.isRecommended }
                ?: VoiceModelCatalog.modelsForLocale(voiceState.voiceLocale).firstOrNull()
        }
        val recommendedInstallState = recommendedModel?.let { voiceModelStates[it.id] }
            ?: ModelInstallState.NotInstalled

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

    selectedMessageForActions?.let { msg ->
        val isSpeakingSelected = ttsState.isSpeaking &&
            (ttsState.activeSource as? TtsPlaybackSource.Message)?.messageId == msg.id
        AlertDialog(
            onDismissRequest = { selectedMessageForActions = null },
            title = { Text(JalaliCalendar.formatFullDateTime(msg.dateMillis, strings.isPersian)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!msg.isIncoming && msg.deliveryStatus == DeliveryStatus.FAILED) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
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
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                strings.retrySend,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                voiceController.cancelListening()
                                ttsController.toggleMessage(
                                    messageId = msg.id,
                                    text = msg.body,
                                    isIncoming = msg.isIncoming
                                )
                                selectedMessageForActions = null
                            }
                            .padding(12.dp)
                            .testTag("message_dialog_tts_action"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (isSpeakingSelected) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (isSpeakingSelected) strings.ttsStopSpeaking else strings.ttsSpeakMessage,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                clipboard.setText(AnnotatedString(msg.body))
                                onFeedback(strings.messageCopied)
                                selectedMessageForActions = null
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null)
                        Text(strings.copyText, style = MaterialTheme.typography.bodyLarge)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onDeleteMessage(msg.id)
                                selectedMessageForActions = null
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Text(
                            strings.deleteMessageTitle,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedMessageForActions = null }) {
                    Text(strings.cancel)
                }
            }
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubbleRow(
    message: SmsMessage,
    simInfo: SimInfo?,
    textScale: Float = 1.0f,
    isUnreadHighlight: Boolean = false,
    isSpeakingThis: Boolean = false,
    onToggleSpeak: () -> Unit = {},
    onCopyOtp: (String) -> Unit,
    onLongClick: () -> Unit
) {
    val strings = LocalAppStrings.current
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

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isIncoming) Alignment.Start else Alignment.End
    ) {
        Surface(
            shape = bubbleShape,
            color = bubbleColor,
            border = bubbleBorder,
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clip(bubbleShape)
                .combinedClickable(
                    onClick = {},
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
                    text = message.body,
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

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.align(Alignment.End)
                ) {
                    MessageBubbleSpeakButton(
                        messageId = message.id,
                        isSpeakingThis = isSpeakingThis,
                        isIncoming = isIncoming,
                        baseTint = textColor.copy(alpha = 0.8f),
                        onClick = onToggleSpeak
                    )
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
                                tint = if (message.deliveryStatus == DeliveryStatus.FAILED) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    textColor.copy(alpha = 0.85f)
                                },
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduledInlineBanner(
    items: List<ScheduledSmsItem>,
    onSendNow: (ScheduledSmsItem) -> Unit,
    onCancel: (Long) -> Unit
) {
    val strings = LocalAppStrings.current
    val nextItem = items.first()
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
                onClick = { onCancel(nextItem.id) },
                modifier = Modifier.size(36.dp)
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
private fun MessageComposerBar(
    text: String,
    onTextChange: (String) -> Unit,
    activeSims: List<SimInfo>,
    currentSim: SimInfo?,
    showSimDropdown: Boolean,
    onToggleSimDropdown: (Boolean) -> Unit,
    onSelectSim: (Int) -> Unit,
    isSpeakingDraft: Boolean,
    onToggleDraftSpeak: () -> Unit,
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
    val strings = LocalAppStrings.current
    val lengthInfo = remember(text) { SmsClassifier.calculateLengthInfo(text) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Top micro-bar: Dual SIM selector pill + Speech language chip + live SMS character/segment counter
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (currentSim != null) {
                        Box {
                            val accent = if (currentSim.slotIndex == 0) Sim1Accent else Sim2Accent
                            val slotStr = PhoneNumberUtilsExt.localizeDigits(
                                "${currentSim.slotIndex + 1}",
                                strings.isPersian
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = accent.copy(alpha = 0.14f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = activeSims.size > 1) {
                                        onToggleSimDropdown(true)
                                    }
                                    .testTag("composer_sim_selector")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SimCard,
                                        contentDescription = strings.chooseSim,
                                        tint = accent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "${if (strings.isPersian) "سیم $slotStr" else "SIM $slotStr"} • ${currentSim.carrierName}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = accent,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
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

                    VoiceLanguageChip(
                        voiceLocale = voiceState.voiceLocale,
                        onToggle = onToggleVoiceLocale
                    )

                    if (text.isNotBlank()) {
                        DraftTtsPreviewChip(
                            isSpeakingDraft = isSpeakingDraft,
                            onClick = onToggleDraftSpeak
                        )
                    }
                }

                if (text.isNotEmpty()) {
                    val counterRaw = "${lengthInfo.remainingInCurrentSegment} / ${lengthInfo.segmentCount}"
                    Text(
                        text = PhoneNumberUtilsExt.localizeDigits(counterRaw, strings.isPersian),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Input Row: Schedule + Text Input + Hold-to-Talk Mic + Send
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onScheduleClick,
                    enabled = text.isNotBlank(),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("composer_schedule_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = strings.scheduleMessage,
                        tint = if (text.isNotBlank()) MaterialTheme.colorScheme.tertiary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    )
                }

                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (text.isEmpty()) {
                            Text(
                                text = strings.typeMessage,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = text,
                            onValueChange = onTextChange,
                            maxLines = 5,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("composer_message_input")
                        )
                    }
                }

                HoldToTalkMicButton(
                    isListening = voiceState.isListening,
                    isCancelZone = isVoiceCancelZone,
                    hasMicPermission = hasMicPermission,
                    onRequestPermission = onRequestMicPermission,
                    onHoldStart = onVoiceHoldStart,
                    onCancelZoneChange = onVoiceCancelZoneChange,
                    onHoldRelease = onVoiceHoldRelease,
                    onHoldCancel = onVoiceHoldCancel,
                    onShortTap = onVoiceShortTap
                )

                FilledIconButton(
                    onClick = onSendClick,
                    enabled = text.isNotBlank(),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("composer_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = strings.send
                    )
                }
            }
        }
    }
}
