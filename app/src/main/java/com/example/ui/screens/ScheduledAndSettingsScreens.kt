package com.example.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Swipe
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.security.BiometricCapability
import com.example.security.BiometricLockManager
import com.example.model.ScheduledSmsItem
import com.example.model.ScheduledSmsStatus
import com.example.model.SimInfo
import com.example.model.SwipeRowAction
import com.example.model.TtsEngineType
import com.example.model.TtsVoiceGenderPreference
import com.example.model.TtsVoicePersona
import com.example.model.UserPreferences
import com.example.model.VoiceDefaultLocale
import com.example.model.VoiceEngineType
import com.example.tts.TtsModelSpec
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ScheduleSmsBottomSheet
import com.example.ui.components.SimPillBadge
import com.example.ui.components.SmartEntityActionDialog
import com.example.ui.components.SmsLinkLauncher
import com.example.ui.components.TtsSettingsSection
import com.example.ui.components.VoiceModelSettingsSection
import com.example.ui.components.buildInteractiveMessageText
import com.example.ui.sos.SosScreen
import com.example.util.JalaliCalendar
import com.example.util.LocalAppStrings
import com.example.util.PhoneNumberUtilsExt
import com.example.util.SmartEntityType
import com.example.util.SmartTextSpan
import com.example.voice.ModelInstallState
import com.example.voice.VoiceModelSpec

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScheduledScreen(
    scheduledItems: List<ScheduledSmsItem>,
    activeSims: List<SimInfo>,
    onSendNow: (ScheduledSmsItem) -> Unit,
    onCancel: (Long) -> Unit,
    onEditScheduled: (Long, String, Long) -> Unit = { _, _, _ -> },
    onOpenConversation: (ScheduledSmsItem) -> Unit = {},
    onCopyMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val simsById = remember(activeSims) { activeSims.associateBy { it.subscriptionId } }

    var selectedDetailItem by remember { mutableStateOf<ScheduledSmsItem?>(null) }
    var editingItem by remember { mutableStateOf<ScheduledSmsItem?>(null) }
    var activeSmartSpan by remember { mutableStateOf<SmartTextSpan?>(null) }

    val handleCopy: (String) -> Unit = { text ->
        clipboard.setText(AnnotatedString(text))
        onCopyMessage(text)
    }

    val handleSpanClick: (SmartTextSpan) -> Unit = { span ->
        when (span.type) {
            SmartEntityType.URL -> SmsLinkLauncher.openWebUrl(context, span.cleanValue, strings.isPersian)
            SmartEntityType.GEO_URI -> SmsLinkLauncher.openGeoUri(context, span.cleanValue, strings.isPersian)
            SmartEntityType.PHONE_NUMBER,
            SmartEntityType.USSD,
            SmartEntityType.EMAIL -> activeSmartSpan = span
            else -> handleCopy(span.cleanValue)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                title = {
                    Text(
                        text = strings.scheduled,
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
            )
        }
    ) { innerPadding ->
        if (scheduledItems.isEmpty()) {
            EmptyStateView(
                title = strings.emptyScheduledTitle,
                subtitle = strings.emptyScheduledSubtitle,
                icon = Icons.Outlined.Schedule,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .testTag("scheduled_sms_list"),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(scheduledItems, key = { it.id }) { item ->
                    val simInfo = simsById[item.subscriptionId]
                    ScheduledSmsCard(
                        item = item,
                        simInfo = simInfo,
                        onOpenDetail = { selectedDetailItem = item },
                        onCopy = { handleCopy(item.body) },
                        onEdit = { editingItem = item },
                        onSendNow = { onSendNow(item) },
                        onCancel = { onCancel(item.id) },
                        onSpanClick = handleSpanClick
                    )
                }
            }
        }
    }

    selectedDetailItem?.let { detail ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val simInfo = simsById[detail.subscriptionId]
        val linkColor = MaterialTheme.colorScheme.primary
        val secondaryColor = MaterialTheme.colorScheme.tertiary
        val interactiveText = remember(detail.body, linkColor, secondaryColor) {
            buildInteractiveMessageText(
                body = detail.body,
                otpCode = null,
                searchQuery = "",
                highlightBackground = Color.Transparent,
                highlightForeground = Color.Unspecified,
                linkColor = linkColor,
                secondaryEntityColor = secondaryColor,
                isIncoming = false,
                onSpanClick = handleSpanClick
            )
        }
        ModalBottomSheet(
            onDismissRequest = { selectedDetailItem = null },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
                    .testTag("scheduled_detail_sheet"),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = detail.recipientName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (detail.recipientName != detail.recipientAddress) {
                            Text(
                                text = detail.recipientAddress,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (simInfo != null) {
                        SimPillBadge(simInfo = simInfo, compact = true)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = JalaliCalendar.formatFullDateTime(detail.scheduledAtMillis, strings.isPersian),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SelectionContainer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp)
                    ) {
                        Text(
                            text = interactiveText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { handleCopy(detail.body) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("scheduled_detail_copy")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (strings.isPersian) "کپی" else "Copy")
                    }
                    FilledTonalButton(
                        onClick = {
                            SmsLinkLauncher.shareText(context, detail.body, strings.isPersian)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("scheduled_detail_share")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (strings.isPersian) "اشتراک" else "Share")
                    }
                    FilledTonalButton(
                        onClick = {
                            selectedDetailItem = null
                            editingItem = detail
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("scheduled_detail_edit")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (strings.isPersian) "ویرایش" else "Edit")
                    }
                    OutlinedButton(
                        onClick = {
                            selectedDetailItem = null
                            onOpenConversation(detail)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("scheduled_detail_open_chat")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (strings.isPersian) "باز کردن گفتگو" else "Open Chat")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            selectedDetailItem = null
                            onCancel(detail.id)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("scheduled_detail_delete")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.delete, color = MaterialTheme.colorScheme.error)
                    }
                    Button(
                        onClick = {
                            selectedDetailItem = null
                            onSendNow(detail)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("scheduled_detail_send_now")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.sendNow)
                    }
                }
            }
        }
    }

    editingItem?.let { item ->
        ScheduleSmsBottomSheet(
            initialMillis = item.scheduledAtMillis,
            initialBody = item.body,
            showBodyEditor = true,
            titleOverride = if (strings.isPersian) "ویرایش پیامک زمان‌بندی‌شده" else "Edit scheduled message",
            confirmLabelOverride = if (strings.isPersian) "ذخیره تغییرات" else "Save changes",
            onScheduleConfirmed = {},
            onScheduleWithBodyConfirmed = { newBody, newMillis ->
                onEditScheduled(item.id, newBody, newMillis)
                editingItem = null
            },
            onDismiss = { editingItem = null }
        )
    }

    activeSmartSpan?.let { span ->
        SmartEntityActionDialog(
            span = span,
            onCopy = handleCopy,
            onDismiss = { activeSmartSpan = null }
        )
    }
}

@Composable
private fun ScheduledSmsCard(
    item: ScheduledSmsItem,
    simInfo: SimInfo?,
    onOpenDetail: () -> Unit,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onSendNow: () -> Unit,
    onCancel: () -> Unit,
    onSpanClick: (SmartTextSpan) -> Unit
) {
    val strings = LocalAppStrings.current
    val statusLabel = when (item.status) {
        ScheduledSmsStatus.PENDING -> strings.statusPending
        ScheduledSmsStatus.SENT -> strings.statusSent
        ScheduledSmsStatus.FAILED -> strings.statusFailed
        ScheduledSmsStatus.CANCELLED -> strings.statusCancelled
    }
    val statusContainer = when (item.status) {
        ScheduledSmsStatus.PENDING -> MaterialTheme.colorScheme.tertiaryContainer
        ScheduledSmsStatus.SENT -> MaterialTheme.colorScheme.primaryContainer
        ScheduledSmsStatus.FAILED -> MaterialTheme.colorScheme.errorContainer
        ScheduledSmsStatus.CANCELLED -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val statusContent = when (item.status) {
        ScheduledSmsStatus.PENDING -> MaterialTheme.colorScheme.onTertiaryContainer
        ScheduledSmsStatus.SENT -> MaterialTheme.colorScheme.onPrimaryContainer
        ScheduledSmsStatus.FAILED -> MaterialTheme.colorScheme.onErrorContainer
        ScheduledSmsStatus.CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val linkColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.tertiary
    val annotatedBody = remember(item.body, linkColor, secondaryColor) {
        buildInteractiveMessageText(
            body = item.body,
            otpCode = null,
            searchQuery = "",
            highlightBackground = Color.Transparent,
            highlightForeground = Color.Unspecified,
            linkColor = linkColor,
            secondaryEntityColor = secondaryColor,
            isIncoming = false,
            onSpanClick = onSpanClick
        )
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onOpenDetail)
            .testTag("scheduled_card_${item.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.recipientName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.recipientName != item.recipientAddress) {
                        Text(
                            text = item.recipientAddress,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = statusContainer
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusContent,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            SelectionContainer {
                Text(
                    text = annotatedBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = JalaliCalendar.formatFullDateTime(item.scheduledAtMillis, strings.isPersian),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                if (simInfo != null) {
                    SimPillBadge(simInfo = simInfo, compact = true)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier.testTag("scheduled_copy_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = if (strings.isPersian) "کپی" else "Copy",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("scheduled_edit_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = if (strings.isPersian) "ویرایش" else "Edit",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("scheduled_delete_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = strings.delete,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                if (item.status == ScheduledSmsStatus.PENDING || item.status == ScheduledSmsStatus.FAILED) {
                    FilledTonalButton(
                        onClick = onSendNow,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("scheduled_send_now_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.sendNow)
                    }
                }
            }
        }
    }
}

enum class SettingsTab {
    GENERAL,
    ALERTS_GESTURES,
    VOICE_TYPING,
    TTS_PLAYBACK,
    SAFETY_SOS
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    activeSims: List<SimInfo>,
    isDefaultSmsApp: Boolean,
    voiceModelStates: Map<String, ModelInstallState>,
    voiceModelsStorageBytes: Long,
    ttsModelStates: Map<String, ModelInstallState>,
    ttsModelsStorageBytes: Long,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onDefaultSimChange: (Int) -> Unit,
    onVoiceEngineChange: (VoiceEngineType) -> Unit,
    onDefaultVoiceLocaleChange: (VoiceDefaultLocale) -> Unit,
    onDownloadVoiceModel: (VoiceModelSpec) -> Unit,
    onPauseVoiceModelDownload: (String) -> Unit,
    onCancelVoiceModelDownload: (String) -> Unit,
    onActivateVoiceModel: (VoiceModelSpec) -> Unit,
    onDeleteVoiceModel: (VoiceModelSpec) -> Unit,
    onShareVoiceModel: (VoiceModelSpec) -> Unit,
    onTtsEngineChange: (TtsEngineType) -> Unit,
    onTtsSpeechRateChange: (Float) -> Unit,
    onTtsSpeechPitchChange: (Float) -> Unit,
    onTtsVoiceGenderChange: (TtsVoiceGenderPreference) -> Unit,
    onTtsVoicePersonaChange: (TtsVoicePersona) -> Unit,
    onTtsConversationalModeChange: (Boolean) -> Unit,
    onDownloadTtsModel: (TtsModelSpec) -> Unit,
    onPauseTtsModelDownload: (String) -> Unit,
    onCancelTtsModelDownload: (String) -> Unit,
    onActivateTtsModel: (TtsModelSpec) -> Unit,
    onDeleteTtsModel: (TtsModelSpec) -> Unit,
    onShareTtsModel: (TtsModelSpec) -> Unit,
    onOpenReceiveModel: () -> Unit,
    onSetDefaultSmsClick: () -> Unit,
    onNotificationLockScreenPrivacyChange: (Boolean) -> Unit = {},
    onAppIconBadgeChange: (Boolean) -> Unit = {},
    onSwipeStartToEndActionChange: (SwipeRowAction) -> Unit = {},
    onSwipeEndToStartActionChange: (SwipeRowAction) -> Unit = {},
    initialTab: SettingsTab = SettingsTab.GENERAL,
    initialTabTrigger: Int = 0,
    onTabSelected: (SettingsTab) -> Unit = {},
    deviceContacts: List<Pair<String, String>> = emptyList(),
    trashCount: Int = 0,
    onTrashAutoDeleteChange: (Boolean) -> Unit = {},
    onTrashRetentionDaysChange: (Int) -> Unit = {},
    onOpenTrash: () -> Unit = {},
    onOpenGoogleMessagesMigration: () -> Unit = {},
    onAppBiometricLockChange: (Boolean) -> Unit = {},
    onAppLockHideAllNotificationsChange: (Boolean) -> Unit = {},
    onAppLockAutoLockTimeoutChange: (Int) -> Unit = {},
    onOpenManageLockedChats: () -> Unit = {},
    onImportTinyAsrZip: () -> Unit = {},
    isBackupBusy: Boolean = false,
    onExportBackupJson: () -> Unit = {},
    onExportBackupCsv: () -> Unit = {},
    onImportBackupFile: () -> Unit = {},
    showBackButton: Boolean = false,
    onBack: () -> Unit = {},
    onFeedback: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = showBackButton, onBack = onBack)
    val strings = LocalAppStrings.current
    val fStrings = remember(strings.isPersian) { com.example.util.smartFeatureStrings(strings.isPersian) }
    var selectedTab by rememberSaveable { mutableStateOf(initialTab) }

    LaunchedEffect(initialTabTrigger, initialTab) {
        if (initialTabTrigger > 0) {
            selectedTab = initialTab
        }
    }

    val isDarkSelected = preferences.themeMode == AppThemeMode.DARK

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    navigationIcon = {
                        if (showBackButton) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("settings_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = if (strings.isPersian) "بازگشت" else "Back"
                                )
                            }
                        }
                    },
                    title = {
                        Text(
                            text = strings.settings,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    actions = {
                        if (isDefaultSmsApp) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                modifier = Modifier.padding(end = 12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = strings.defaultSmsActive,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1
                                    )
                                }
                            }
                        } else {
                            FilledTonalButton(
                                onClick = onSetDefaultSmsClick,
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .padding(end = 10.dp)
                                    .testTag("settings_set_default_sms_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Shield,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = strings.setAsDefault,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                )

                // Quick 1-tap toggle bar (Dark Mode + Lock-Screen Privacy)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SettingsQuickTogglePill(
                        label = fStrings.settingsQuickDarkToggle,
                        icon = if (isDarkSelected) Icons.Filled.DarkMode else Icons.Filled.LightMode,
                        active = isDarkSelected,
                        onClick = {
                            onThemeModeChange(
                                if (isDarkSelected) AppThemeMode.LIGHT else AppThemeMode.DARK
                            )
                        },
                        testTag = "settings_quick_dark_toggle",
                        modifier = Modifier.weight(1f)
                    )
                    SettingsQuickTogglePill(
                        label = fStrings.settingsQuickPrivacyToggle,
                        icon = Icons.Filled.Lock,
                        active = preferences.notificationLockScreenPrivacy,
                        onClick = {
                            onNotificationLockScreenPrivacyChange(!preferences.notificationLockScreenPrivacy)
                        },
                        testTag = "settings_quick_privacy_toggle",
                        modifier = Modifier.weight(1f)
                    )
                }

                // Clean 4-Section Top Tab Bar
                SettingsTopTabBar(
                    selectedTab = selectedTab,
                    onSelectTab = { nextTab ->
                        if (nextTab != selectedTab) {
                            onTabSelected(nextTab)
                            selectedTab = nextTab
                        }
                    }
                )

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Crossfade(
                targetState = selectedTab,
                animationSpec = tween(durationMillis = 180),
                label = "settings_tab_crossfade",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { tab ->
            when (tab) {
                SettingsTab.GENERAL -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (!isDefaultSmsApp) {
                            SettingsSectionCard(
                                title = strings.settingsDefaultSmsStatus,
                                icon = Icons.Filled.Shield
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = strings.defaultSmsBannerSubtitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Button(
                                        onClick = onSetDefaultSmsClick,
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(strings.setAsDefault)
                                    }
                                }
                            }
                        }

                        // Biometric App Lock & Privacy Section
                        val biometricContext = LocalContext.current
                        val biometricCapability = remember(biometricContext) {
                            BiometricLockManager.checkCapability(biometricContext)
                        }
                        SettingsSectionCard(
                            title = if (strings.isPersian) "قفل بیومتریک و حریم خصوصی" else "Biometric Lock & Privacy",
                            icon = Icons.Filled.Fingerprint
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (strings.isPersian) "قفل برنامه با اثر انگشت / بیومتریک" else "App lock with biometrics",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (strings.isPersian) {
                                            "هنگام باز کردن AVA SMS تأیید هویت انجام می‌شود و پیش‌نمایش پیام‌ها در اعلان‌ها مخفی می‌گردد."
                                        } else {
                                            "Require biometrics to open AVA SMS and hide message previews everywhere."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Switch(
                                    checked = preferences.appBiometricLockEnabled,
                                    onCheckedChange = onAppBiometricLockChange,
                                    modifier = Modifier.testTag("settings_app_biometric_lock_switch")
                                )
                            }

                            if (biometricCapability != BiometricCapability.AVAILABLE) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = if (strings.isPersian) {
                                                "اثر انگشت یا قفل صفحه روی این گوشی تنظیم نشده است."
                                            } else {
                                                "No biometric or device screen lock is enrolled."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                        OutlinedButton(
                                            onClick = { BiometricLockManager.openSecurityEnrollSettings(biometricContext) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("settings_enroll_biometric_button")
                                        ) {
                                            Text(
                                                if (strings.isPersian) "تنظیم اثر انگشت در گوشی" else "Open Security Settings"
                                            )
                                        }
                                    }
                                }
                            }

                            if (preferences.appBiometricLockEnabled) {
                                Spacer(modifier = Modifier.height(12.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (strings.isPersian) "مخفی‌سازی کامل متن همه اعلان‌ها" else "Hide all notification content",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (strings.isPersian) {
                                                "فرستنده، متن پیام و کدهای یک‌بارمصرف در نوار اعلان نشان داده نمی‌شوند."
                                            } else {
                                                "Sender, message body, and OTP codes stay hidden in notifications."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Switch(
                                        checked = preferences.appLockHideAllNotifications,
                                        onCheckedChange = onAppLockHideAllNotificationsChange,
                                        modifier = Modifier.testTag("settings_app_lock_hide_notifs_switch")
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = if (strings.isPersian) "قفل خودکار پس از خروج از برنامه" else "Auto-lock timeout",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                val timeoutOptions = listOf(
                                    0 to if (strings.isPersian) "فوری" else "Immediately",
                                    30 to if (strings.isPersian) "۳۰ ثانیه" else "30s",
                                    60 to if (strings.isPersian) "۱ دقیقه" else "1 min",
                                    300 to if (strings.isPersian) "۵ دقیقه" else "5 min"
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    timeoutOptions.forEach { (seconds, label) ->
                                        FilterChip(
                                            selected = preferences.appLockAutoLockTimeoutSeconds == seconds,
                                            onClick = { onAppLockAutoLockTimeoutChange(seconds) },
                                            label = { Text(label) },
                                            modifier = Modifier.testTag("settings_lock_timeout_$seconds")
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            Spacer(modifier = Modifier.height(12.dp))
                            val lockedCountStr = PhoneNumberUtilsExt.localizeDigits(
                                preferences.lockedConversationKeys.size.toString(),
                                strings.isPersian
                            )
                            OutlinedButton(
                                onClick = onOpenManageLockedChats,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_manage_locked_chats_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    if (strings.isPersian) {
                                        "مدیریت گفتگوهای قفل‌شده ($lockedCountStr)"
                                    } else {
                                        "Manage locked chats ($lockedCountStr)"
                                    }
                                )
                            }
                        }

                        // Language & Calendar Section
                        SettingsSectionCard(
                            title = strings.settingsLanguage,
                            icon = Icons.Filled.Language
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = preferences.language == AppLanguage.SYSTEM,
                                    onClick = { onLanguageChange(AppLanguage.SYSTEM) },
                                    label = { Text(strings.settingsLanguageSystem) },
                                    modifier = Modifier.testTag("lang_chip_system")
                                )
                                FilterChip(
                                    selected = preferences.language == AppLanguage.PERSIAN,
                                    onClick = { onLanguageChange(AppLanguage.PERSIAN) },
                                    label = { Text(strings.settingsLanguagePersian) },
                                    modifier = Modifier.testTag("lang_chip_persian")
                                )
                                FilterChip(
                                    selected = preferences.language == AppLanguage.ENGLISH,
                                    onClick = { onLanguageChange(AppLanguage.ENGLISH) },
                                    label = { Text(strings.settingsLanguageEnglish) },
                                    modifier = Modifier.testTag("lang_chip_english")
                                )
                            }
                        }

                        // Appearance & Material You Section
                        SettingsSectionCard(
                            title = strings.settingsAppearance,
                            icon = Icons.Filled.Palette
                        ) {
                            Text(
                                text = strings.settingsTheme,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = preferences.themeMode == AppThemeMode.SYSTEM,
                                    onClick = { onThemeModeChange(AppThemeMode.SYSTEM) },
                                    label = { Text(strings.settingsThemeSystem) },
                                    modifier = Modifier.testTag("theme_chip_system")
                                )
                                FilterChip(
                                    selected = preferences.themeMode == AppThemeMode.LIGHT,
                                    onClick = { onThemeModeChange(AppThemeMode.LIGHT) },
                                    label = { Text(strings.settingsThemeLight) },
                                    modifier = Modifier.testTag("theme_chip_light")
                                )
                                FilterChip(
                                    selected = preferences.themeMode == AppThemeMode.DARK,
                                    onClick = { onThemeModeChange(AppThemeMode.DARK) },
                                    label = { Text(strings.settingsThemeDark) },
                                    modifier = Modifier.testTag("theme_chip_dark")
                                )
                            }

                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                Spacer(modifier = Modifier.height(14.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = strings.settingsDynamicColor,
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = strings.settingsDynamicColorDesc,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = preferences.dynamicColor,
                                        onCheckedChange = onDynamicColorChange,
                                        modifier = Modifier.testTag("dynamic_color_switch")
                                    )
                                }
                            }
                        }

                        // Dual-SIM Section
                        SettingsSectionCard(
                            title = strings.settingsMessaging,
                            icon = Icons.Filled.SimCard
                        ) {
                            Text(
                                text = strings.settingsDefaultSim,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = preferences.defaultSimSubscriptionId <= 0,
                                    onClick = { onDefaultSimChange(-1) },
                                    label = { Text(strings.settingsDefaultSimAsk) },
                                    modifier = Modifier.testTag("default_sim_chip_ask")
                                )
                                activeSims.forEach { sim ->
                                    val slotStr = PhoneNumberUtilsExt.localizeDigits(
                                        "${sim.slotIndex + 1}",
                                        strings.isPersian
                                    )
                                    val label = "${if (strings.isPersian) "سیم $slotStr" else "SIM $slotStr"} • ${sim.carrierName}"
                                    FilterChip(
                                        selected = preferences.defaultSimSubscriptionId == sim.subscriptionId,
                                        onClick = { onDefaultSimChange(sim.subscriptionId) },
                                        label = { Text(label) },
                                        modifier = Modifier.testTag("default_sim_chip_${sim.slotIndex}")
                                    )
                                }
                            }
                        }

                        // Trash & Auto-Delete Section
                        SettingsSectionCard(
                            title = if (strings.isPersian) "سطل زباله و حذف خودکار" else "Trash & Auto-Delete",
                            icon = Icons.Filled.AutoDelete
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (strings.isPersian) "حذف خودکار پیام‌های قدیمی" else "Auto-delete old messages",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (strings.isPersian) {
                                            "پیام‌های حذف‌شده ابتدا به سطل زباله منتقل می‌شوند."
                                        } else {
                                            "Deleted messages move to Trash before permanent removal."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Switch(
                                    checked = preferences.trashAutoDeleteEnabled,
                                    onCheckedChange = onTrashAutoDeleteChange,
                                    modifier = Modifier.testTag("settings_trash_auto_delete_switch")
                                )
                            }
                            if (preferences.trashAutoDeleteEnabled) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = if (strings.isPersian) "مدت نگهداری در سطل زباله:" else "Keep deleted messages for:",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    TRASH_RETENTION_DAY_OPTIONS.forEach { days ->
                                        val label = if (strings.isPersian) {
                                            val d = PhoneNumberUtilsExt.localizeDigits(days.toString(), true)
                                            if (days == 30) "$d روز (پیش‌فرض)" else "$d روز"
                                        } else {
                                            if (days == 30) "$days d (Default)" else "$days days"
                                        }
                                        FilterChip(
                                            selected = preferences.trashRetentionDays == days,
                                            onClick = { onTrashRetentionDaysChange(days) },
                                            label = { Text(label) },
                                            modifier = Modifier.testTag("trash_retention_chip_$days")
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            FilledTonalButton(
                                onClick = onOpenTrash,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_open_trash_button")
                            ) {
                                Icon(Icons.Filled.AutoDelete, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                val cnt = PhoneNumberUtilsExt.localizeDigits(trashCount.toString(), strings.isPersian)
                                Text(
                                    if (strings.isPersian) "باز کردن سطل زباله ($cnt)" else "Open Trash ($cnt)"
                                )
                            }
                        }

                        if (isDefaultSmsApp) {
                            SettingsSectionCard(
                                title = if (strings.isPersian) "انتقال از Google Messages" else "Google Messages Import",
                                icon = Icons.Filled.SyncAlt
                            ) {
                                Text(
                                    text = if (strings.isPersian) {
                                        "بازخوانی شماره‌های مسدودشده، پیش‌نویس‌ها، سیم‌کارت پیش‌فرض و ژست‌های سوایپ سازگار."
                                    } else {
                                        "Import system blocked numbers, SMS drafts, default SIM, and matching swipe gestures."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                FilledTonalButton(
                                    onClick = onOpenGoogleMessagesMigration,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_google_migration_button")
                                ) {
                                    Icon(Icons.Filled.SyncAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(if (strings.isPersian) "انتقال تنظیمات قابل دسترس" else "Import Available Settings")
                                }
                            }
                        }

                        // Offline JSON / CSV Backup & Restore Section
                        SettingsSectionCard(
                            title = if (strings.isPersian) "پشتیبان‌گیری و بازیابی (JSON / CSV)" else "Backup & Restore (JSON / CSV)",
                            icon = Icons.Filled.Download
                        ) {
                            Text(
                                text = if (strings.isPersian) {
                                    "خروجی و بازیابی آفلاین همه پیامک‌ها (همراه با زمان ارسال/تحویل) و پیام‌های زمان‌بندی‌شده بدون نیاز به اینترنت یا مجوز حافظه."
                                } else {
                                    "Export and restore all SMS conversations (with sent/delivery times) and scheduled messages offline with no storage permission."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            if (isBackupBusy) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(vertical = 6.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Text(
                                        text = if (strings.isPersian) "در حال پردازش فایل پشتیبان…" else "Processing backup file…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = onExportBackupJson,
                                    enabled = !isBackupBusy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_export_json_button")
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        if (strings.isPersian) "خروجی JSON" else "Export JSON",
                                        maxLines = 1
                                    )
                                }
                                FilledTonalButton(
                                    onClick = onExportBackupCsv,
                                    enabled = !isBackupBusy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_export_csv_button")
                                ) {
                                    Icon(Icons.Filled.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        if (strings.isPersian) "خروجی CSV" else "Export CSV",
                                        maxLines = 1
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = onImportBackupFile,
                                enabled = !isBackupBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_import_backup_button")
                            ) {
                                Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    if (strings.isPersian) "بازیابی / ورودی از فایل (JSON / CSV)" else "Import from file (JSON / CSV)",
                                    maxLines = 1
                                )
                            }
                        }

                        // About Section
                        SettingsSectionCard(
                            title = strings.settingsAbout,
                            icon = Icons.Outlined.Info
                        ) {
                            Text(
                                text = strings.settingsAboutDesc,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }

                SettingsTab.ALERTS_GESTURES -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Notifications & Lock-Screen Privacy Section
                        SettingsSectionCard(
                            title = fStrings.notificationPrivacySectionTitle,
                            icon = Icons.Filled.NotificationsActive
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = fStrings.lockScreenPrivacyTitle,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = fStrings.lockScreenPrivacySubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Switch(
                                    checked = preferences.notificationLockScreenPrivacy,
                                    onCheckedChange = onNotificationLockScreenPrivacyChange,
                                    modifier = Modifier.testTag("settings_lock_screen_privacy_switch")
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            Spacer(modifier = Modifier.height(12.dp))
                            val settingsContext = LocalContext.current
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (strings.isPersian) "شمارنده پیام روی آیکون برنامه" else "App icon unread badge",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (strings.isPersian) {
                                            "نمایش دقیق تعداد پیام‌های خوانده‌نشده کنار آیکون AVA SMS"
                                        } else {
                                            "Show exact unread SMS count on the launcher icon"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Switch(
                                    checked = preferences.appIconBadgeEnabled,
                                    onCheckedChange = onAppIconBadgeChange,
                                    modifier = Modifier.testTag("settings_app_icon_badge_switch")
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = {
                                    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                            putExtra(Settings.EXTRA_APP_PACKAGE, settingsContext.packageName)
                                        }
                                    } else {
                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                            data = android.net.Uri.parse("package:${settingsContext.packageName}")
                                        }
                                    }
                                    runCatching { settingsContext.startActivity(intent) }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_system_badge_button")
                            ) {
                                Text(
                                    if (strings.isPersian) "تنظیمات نشانگر در سیستم گوشی" else "System notification badge settings"
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                            ) {
                                Text(
                                    text = fStrings.notificationFeaturesBadge,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        // Customizable Inbox Swipe Gestures Section with Live Preview
                        SettingsSectionCard(
                            title = fStrings.swipeSectionTitle,
                            icon = Icons.Filled.Swipe
                        ) {
                            Text(
                                text = fStrings.swipeSectionSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))

                            // Interactive visual mini-preview of configured swipe directions
                            SwipeGestureVisualPreview(
                                rightAction = preferences.swipeStartToEndAction,
                                leftAction = preferences.swipeEndToStartAction
                            )

                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = fStrings.swipeStartToEndTitle,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            SwipeActionSelectorRow(
                                selected = preferences.swipeStartToEndAction,
                                onSelect = onSwipeStartToEndActionChange,
                                testTagPrefix = "swipe_right"
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = fStrings.swipeEndToStartTitle,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            SwipeActionSelectorRow(
                                selected = preferences.swipeEndToStartAction,
                                onSelect = onSwipeEndToStartActionChange,
                                testTagPrefix = "swipe_left"
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }

                SettingsTab.VOICE_TYPING -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        VoiceModelSettingsSection(
                            preferences = preferences,
                            modelStates = voiceModelStates,
                            totalStorageBytes = voiceModelsStorageBytes,
                            onEngineChange = onVoiceEngineChange,
                            onDefaultVoiceLocaleChange = onDefaultVoiceLocaleChange,
                            onDownloadModel = onDownloadVoiceModel,
                            onPauseDownload = onPauseVoiceModelDownload,
                            onCancelDownload = onCancelVoiceModelDownload,
                            onActivateModel = onActivateVoiceModel,
                            onDeleteModel = onDeleteVoiceModel,
                            onShareModel = onShareVoiceModel,
                            onOpenReceiveModel = onOpenReceiveModel,
                            onImportTinyAsrZip = onImportTinyAsrZip
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }

                SettingsTab.TTS_PLAYBACK -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        TtsSettingsSection(
                            preferences = preferences,
                            ttsModelStates = ttsModelStates,
                            ttsModelsStorageBytes = ttsModelsStorageBytes,
                            onTtsEngineChange = onTtsEngineChange,
                            onSpeechRateChange = onTtsSpeechRateChange,
                            onSpeechPitchChange = onTtsSpeechPitchChange,
                            onVoiceGenderChange = onTtsVoiceGenderChange,
                            onVoicePersonaChange = onTtsVoicePersonaChange,
                            onConversationalModeChange = onTtsConversationalModeChange,
                            onDownloadTtsModel = onDownloadTtsModel,
                            onPauseTtsModelDownload = onPauseTtsModelDownload,
                            onCancelTtsModelDownload = onCancelTtsModelDownload,
                            onActivateTtsModel = onActivateTtsModel,
                            onDeleteTtsModel = onDeleteTtsModel,
                            onShareTtsModel = onShareTtsModel,
                            onOpenReceiveModel = onOpenReceiveModel
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
                SettingsTab.SAFETY_SOS -> {
                    SosScreen(
                        deviceContacts = deviceContacts,
                        onFeedback = onFeedback,
                        embeddedInSettings = true
                    )
                }
            }
            }

            val versionLabel = remember(strings.isPersian) {
                if (strings.isPersian) {
                    "آوا پیامک • نسخه ${PhoneNumberUtilsExt.localizeDigits(BuildConfig.VERSION_NAME, true)} (ساخت ${PhoneNumberUtilsExt.localizeDigits(BuildConfig.VERSION_CODE.toString(), true)})"
                } else {
                    "AVA SMS • v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})"
                }
            }
            Text(
                text = versionLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("settings_app_version_footer")
            )
        }
    }
}

@Composable
private fun SettingsQuickTogglePill(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val bg by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(160),
        label = "quick_pill_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(160),
        label = "quick_pill_fg"
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)) else null,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsTopTabBar(
    selectedTab: SettingsTab,
    onSelectTab: (SettingsTab) -> Unit
) {
    val strings = LocalAppStrings.current
    val fStrings = remember(strings.isPersian) { com.example.util.smartFeatureStrings(strings.isPersian) }
    val tabs = remember(fStrings, strings.isPersian) {
        listOf(
            Triple(SettingsTab.GENERAL, fStrings.settingsTabGeneral, Icons.Filled.Tune),
            Triple(SettingsTab.ALERTS_GESTURES, fStrings.settingsTabAlertsGestures, Icons.Filled.NotificationsActive),
            Triple(SettingsTab.VOICE_TYPING, fStrings.settingsTabVoiceTyping, Icons.Filled.Mic),
            Triple(SettingsTab.TTS_PLAYBACK, fStrings.settingsTabReadAloud, Icons.AutoMirrored.Filled.VolumeUp),
            Triple(SettingsTab.SAFETY_SOS, if (strings.isPersian) "ایمنی و SOS" else "Safety / SOS", Icons.Filled.HealthAndSafety)
        )
    }

    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_top_tab_bar")
    ) {
        items(tabs, key = { it.first.name }) { (tab, label, icon) ->
            val selected = tab == selectedTab
            val bg by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                animationSpec = tween(160),
                label = "settings_tab_bg"
            )
            val fg by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = tween(160),
                label = "settings_tab_fg"
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = bg,
                border = if (!selected) {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                } else null,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelectTab(tab) }
                    .testTag("settings_tab_${tab.name.lowercase()}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = fg,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun SwipeGestureVisualPreview(
    rightAction: SwipeRowAction,
    leftAction: SwipeRowAction
) {
    val strings = LocalAppStrings.current
    val fStrings = remember(strings.isPersian) { com.example.util.smartFeatureStrings(strings.isPersian) }

    @Composable
    fun actionMeta(action: SwipeRowAction): Triple<String, ImageVector, Pair<Color, Color>> = when (action) {
        SwipeRowAction.ARCHIVE -> Triple(
            fStrings.swipeArchiveLabel,
            Icons.Filled.Archive,
            MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        )
        SwipeRowAction.DELETE -> Triple(
            fStrings.swipeDeleteLabel,
            Icons.Filled.Delete,
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        )
        SwipeRowAction.PIN -> Triple(
            fStrings.swipePinLabel,
            Icons.Filled.PushPin,
            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        )
        SwipeRowAction.MARK_READ -> Triple(
            fStrings.swipeMarkReadLabel,
            Icons.Filled.MarkChatRead,
            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        )
        SwipeRowAction.NONE -> Triple(
            fStrings.swipeNoneLabel,
            Icons.Filled.Block,
            MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    val (rightLabel, rightIcon, rightColors) = actionMeta(rightAction)
    val (leftLabel, leftIcon, leftColors) = actionMeta(leftAction)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = fStrings.settingsSwipePreviewHint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = rightColors.first,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = rightIcon,
                            contentDescription = null,
                            tint = rightColors.second,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "${fStrings.swipeStartToEndTitle}: $rightLabel",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = rightColors.second,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = leftColors.first,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = leftIcon,
                            contentDescription = null,
                            tint = leftColors.second,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "${fStrings.swipeEndToStartTitle}: $leftLabel",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = leftColors.second,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwipeActionSelectorRow(
    selected: SwipeRowAction,
    onSelect: (SwipeRowAction) -> Unit,
    testTagPrefix: String
) {
    val strings = LocalAppStrings.current
    val fStrings = remember(strings.isPersian) { com.example.util.smartFeatureStrings(strings.isPersian) }
    val options = remember(fStrings) {
        listOf(
            Triple(SwipeRowAction.ARCHIVE, fStrings.swipeArchiveLabel, Icons.Filled.Archive),
            Triple(SwipeRowAction.DELETE, fStrings.swipeDeleteLabel, Icons.Filled.Delete),
            Triple(SwipeRowAction.PIN, fStrings.swipePinLabel, Icons.Filled.PushPin),
            Triple(SwipeRowAction.MARK_READ, fStrings.swipeMarkReadLabel, Icons.Filled.MarkChatRead),
            Triple(SwipeRowAction.NONE, fStrings.swipeNoneLabel, Icons.Filled.Block)
        )
    }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        options.forEach { (action, label, icon) ->
            FilterChip(
                selected = selected == action,
                onClick = { onSelect(action) },
                label = { Text(label) },
                leadingIcon = {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.testTag("settings_${testTagPrefix}_${action.name.lowercase()}")
            )
        }
    }
}
