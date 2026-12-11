package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Swipe
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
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
import com.example.ui.components.SimPillBadge
import com.example.ui.components.TtsSettingsSection
import com.example.ui.components.VoiceModelSettingsSection
import com.example.util.JalaliCalendar
import com.example.util.LocalAppStrings
import com.example.util.PhoneNumberUtilsExt
import com.example.voice.ModelInstallState
import com.example.voice.VoiceModelSpec

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduledScreen(
    scheduledItems: List<ScheduledSmsItem>,
    activeSims: List<SimInfo>,
    onSendNow: (ScheduledSmsItem) -> Unit,
    onCancel: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val simsById = remember(activeSims) { activeSims.associateBy { it.subscriptionId } }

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
                        onSendNow = { onSendNow(item) },
                        onCancel = { onCancel(item.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ScheduledSmsCard(
    item: ScheduledSmsItem,
    simInfo: SimInfo?,
    onSendNow: () -> Unit,
    onCancel: () -> Unit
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

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier
            .fillMaxWidth()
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

            Text(
                text = item.body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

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
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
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
                    Spacer(modifier = Modifier.width(8.dp))
                }
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("scheduled_delete_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = strings.delete,
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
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
    onSwipeStartToEndActionChange: (SwipeRowAction) -> Unit = {},
    onSwipeEndToStartActionChange: (SwipeRowAction) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val fStrings = remember(strings.isPersian) { com.example.util.smartFeatureStrings(strings.isPersian) }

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
                        text = strings.settings,
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Default SMS App Status Section
            SettingsSectionCard(
                title = strings.settingsDefaultSmsStatus,
                icon = Icons.Filled.Shield
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isDefaultSmsApp) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = if (isDefaultSmsApp) strings.defaultSmsActive
                            else strings.defaultSmsBannerSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (!isDefaultSmsApp) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onSetDefaultSmsClick,
                            modifier = Modifier.testTag("settings_set_default_sms_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(strings.setAsDefault)
                        }
                    }
                }
            }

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

            // Customizable Inbox Swipe Gestures Section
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

            // Offline Voice Typing & Free Multi-Model Manager Section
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
                onOpenReceiveModel = onOpenReceiveModel
            )

            // Offline Voice Playback (TTS) Engine Selector, Gender, Personality, Speed/Pitch & Free Neural Voice Models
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
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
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
