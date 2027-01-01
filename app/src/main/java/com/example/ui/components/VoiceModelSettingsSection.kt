package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.UserPreferences
import com.example.model.VoiceDefaultLocale
import com.example.model.VoiceEngineType
import com.example.util.LocalAppStrings
import com.example.util.ModelFormatUtils
import com.example.util.OfflineVoiceInputController
import com.example.util.PhoneNumberUtilsExt
import com.example.util.VoiceLocale
import com.example.voice.ModelDownloadError
import com.example.voice.ModelInstallState
import com.example.voice.VoiceModelCatalog
import com.example.voice.VoiceModelManager
import com.example.voice.VoiceModelSpec

private enum class ModelFilterTab { ALL, PERSIAN, ENGLISH }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceModelSettingsSection(
    preferences: UserPreferences,
    modelStates: Map<String, ModelInstallState>,
    totalStorageBytes: Long,
    onEngineChange: (VoiceEngineType) -> Unit,
    onDefaultVoiceLocaleChange: (VoiceDefaultLocale) -> Unit,
    onDownloadModel: (VoiceModelSpec) -> Unit,
    onPauseDownload: (String) -> Unit,
    onCancelDownload: (String) -> Unit,
    onActivateModel: (VoiceModelSpec) -> Unit,
    onDeleteModel: (VoiceModelSpec) -> Unit,
    onShareModel: (VoiceModelSpec) -> Unit,
    onOpenReceiveModel: () -> Unit,
    onImportTinyAsrZip: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var selectedFilter by rememberSaveable {
        mutableStateOf(
            when (preferences.defaultVoiceLocale) {
                VoiceDefaultLocale.PERSIAN -> ModelFilterTab.PERSIAN
                VoiceDefaultLocale.ENGLISH -> ModelFilterTab.ENGLISH
                VoiceDefaultLocale.FOLLOW_APP -> ModelFilterTab.ALL
            }
        )
    }
    var modelPendingDelete by remember { mutableStateOf<VoiceModelSpec?>(null) }

    var hasMicPermission by remember(context) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasMicPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
    }

    val filteredModels = remember(selectedFilter) {
        when (selectedFilter) {
            ModelFilterTab.ALL -> VoiceModelCatalog.models
            ModelFilterTab.PERSIAN -> VoiceModelCatalog.modelsForLocale(VoiceLocale.PERSIAN)
            ModelFilterTab.ENGLISH -> VoiceModelCatalog.modelsForLocale(VoiceLocale.ENGLISH)
        }
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_voice_models_section")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Section Title & Subtitle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Mic,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = strings.settingsVoiceSectionTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = strings.settingsVoiceSectionSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Status Strip: Microphone Permission & Storage Used
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (hasMicPermission) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    } else {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (hasMicPermission) Icons.Filled.Mic else Icons.Filled.MicOff,
                            contentDescription = null,
                            tint = if (hasMicPermission) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            },
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (hasMicPermission) strings.settingsVoiceMicGranted
                            else strings.settingsVoiceMicMissing,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasMicPermission) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (!hasMicPermission) {
                            TextButton(
                                onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.testTag("settings_grant_mic_button")
                            ) {
                                Text(
                                    text = strings.settingsVoiceMicGrantAction,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Storage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = ModelFormatUtils.formatBytes(totalStorageBytes, strings.isPersian),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Speech Engine Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.settingsVoiceEngineTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                VoiceEngineOptionCard(
                    title = strings.settingsVoiceEngineVosk,
                    subtitle = strings.settingsVoiceEngineVoskDesc,
                    selected = preferences.voiceEngineType == VoiceEngineType.VOSK_OFFLINE,
                    onClick = { onEngineChange(VoiceEngineType.VOSK_OFFLINE) },
                    testTag = "voice_engine_vosk"
                )
                VoiceEngineOptionCard(
                    title = if (strings.isPersian) "دو موتوره هوشمند: تلگرام TinyASR + Vosk (آفلاین)" else "Dual-Engine Auto: Telegram TinyASR + Vosk (Offline)",
                    subtitle = if (strings.isPersian) {
                        "ابتدا موتور عصبی Zipformer2 (مبتنی بر TinyASR تلگرام / sherpa-onnx) را به‌صورت کاملاً آفلاین اجرا می‌کند و در صورت خطا خودکار به Vosk جابجا می‌شود."
                    } else {
                        "Runs the Persian Zipformer2 (Telegram TinyASR / sherpa-onnx) neural engine 100% offline first and automatically fails over to Vosk if needed."
                    },
                    selected = preferences.voiceEngineType == VoiceEngineType.TELEGRAM_TINY_ASR,
                    onClick = { onEngineChange(VoiceEngineType.TELEGRAM_TINY_ASR) },
                    testTag = "voice_engine_telegram_tinyasr"
                )
                if (preferences.voiceEngineType == VoiceEngineType.TELEGRAM_TINY_ASR) {
                    val activeLocale = when (preferences.defaultVoiceLocale) {
                        VoiceDefaultLocale.PERSIAN -> VoiceLocale.PERSIAN
                        VoiceDefaultLocale.ENGLISH -> VoiceLocale.ENGLISH
                        VoiceDefaultLocale.FOLLOW_APP -> if (strings.isPersian) VoiceLocale.PERSIAN else VoiceLocale.ENGLISH
                    }
                    val tinySpec = VoiceModelCatalog.modelsForFormat(
                        activeLocale,
                        com.example.voice.ModelEngineFormat.TINY_ASR_ONNX
                    ).firstOrNull()
                    if (tinySpec != null) {
                        val tinyState = modelStates[tinySpec.id] ?: ModelInstallState.NotInstalled
                        TinyAsrInlineStatusStrip(
                            spec = tinySpec,
                            state = tinyState,
                            isPersian = strings.isPersian,
                            onPrepareOrRetry = { onDownloadModel(tinySpec) }
                        )
                    }
                }
                VoiceEngineOptionCard(
                    title = strings.settingsVoiceEngineAndroidOffline,
                    subtitle = strings.settingsVoiceEngineAndroidOfflineDesc,
                    selected = preferences.voiceEngineType == VoiceEngineType.ANDROID_ON_DEVICE,
                    onClick = { onEngineChange(VoiceEngineType.ANDROID_ON_DEVICE) },
                    testTag = "voice_engine_android_offline"
                )
                VoiceEngineOptionCard(
                    title = strings.settingsVoiceEngineAndroidStandard,
                    subtitle = strings.settingsVoiceEngineAndroidStandardDesc,
                    selected = preferences.voiceEngineType == VoiceEngineType.ANDROID_STANDARD,
                    onClick = { onEngineChange(VoiceEngineType.ANDROID_STANDARD) },
                    testTag = "voice_engine_android_standard"
                )
            }

            // Default Voice Dictation Language
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = strings.settingsVoiceDefaultLangTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = preferences.defaultVoiceLocale == VoiceDefaultLocale.FOLLOW_APP,
                        onClick = {
                            onDefaultVoiceLocaleChange(VoiceDefaultLocale.FOLLOW_APP)
                            selectedFilter = ModelFilterTab.ALL
                        },
                        label = { Text(strings.settingsVoiceDefaultLangFollowApp) },
                        modifier = Modifier.testTag("voice_default_lang_follow")
                    )
                    FilterChip(
                        selected = preferences.defaultVoiceLocale == VoiceDefaultLocale.PERSIAN,
                        onClick = {
                            onDefaultVoiceLocaleChange(VoiceDefaultLocale.PERSIAN)
                            selectedFilter = ModelFilterTab.PERSIAN
                        },
                        label = { Text(strings.voiceLangFa) },
                        modifier = Modifier.testTag("voice_default_lang_fa")
                    )
                    FilterChip(
                        selected = preferences.defaultVoiceLocale == VoiceDefaultLocale.ENGLISH,
                        onClick = {
                            onDefaultVoiceLocaleChange(VoiceDefaultLocale.ENGLISH)
                            selectedFilter = ModelFilterTab.ENGLISH
                        },
                        label = { Text("English") },
                        modifier = Modifier.testTag("voice_default_lang_en")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Free Offline Speech Models Catalog
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.settingsVoiceModelsCatalogTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = strings.settingsVoiceFreeOpenSource,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                // Filter Tabs: All / Persian / English
                val faCount = PhoneNumberUtilsExt.localizeDigits(
                    VoiceModelCatalog.modelsForLocale(VoiceLocale.PERSIAN).size.toString(),
                    strings.isPersian
                )
                val enCount = PhoneNumberUtilsExt.localizeDigits(
                    VoiceModelCatalog.modelsForLocale(VoiceLocale.ENGLISH).size.toString(),
                    strings.isPersian
                )
                val allCount = PhoneNumberUtilsExt.localizeDigits(
                    VoiceModelCatalog.models.size.toString(),
                    strings.isPersian
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedFilter == ModelFilterTab.ALL,
                        onClick = { selectedFilter = ModelFilterTab.ALL },
                        label = { Text("${strings.settingsVoiceFilterAll} ($allCount)") },
                        modifier = Modifier.testTag("voice_model_filter_all")
                    )
                    FilterChip(
                        selected = selectedFilter == ModelFilterTab.PERSIAN,
                        onClick = { selectedFilter = ModelFilterTab.PERSIAN },
                        label = { Text("${strings.voiceLangFa} ($faCount)") },
                        modifier = Modifier.testTag("voice_model_filter_fa")
                    )
                    FilterChip(
                        selected = selectedFilter == ModelFilterTab.ENGLISH,
                        onClick = { selectedFilter = ModelFilterTab.ENGLISH },
                        label = { Text("English ($enCount)") },
                        modifier = Modifier.testTag("voice_model_filter_en")
                    )
                }

                FilledTonalButton(
                    onClick = onOpenReceiveModel,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_receive_model_p2p_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Wifi,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.modelReceiveButton,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }

                // Model Cards
                filteredModels.forEach { spec ->
                    val installState = modelStates[spec.id] ?: ModelInstallState.NotInstalled
                    val isActiveForLocale = if (spec.locale == VoiceLocale.PERSIAN) {
                        preferences.activePersianModelId == spec.id
                    } else {
                        preferences.activeEnglishModelId == spec.id
                    }

                    VoiceModelItemCard(
                        spec = spec,
                        installState = installState,
                        isActive = isActiveForLocale && installState is ModelInstallState.Installed,
                        onDownload = { onDownloadModel(spec) },
                        onImportZip = onImportTinyAsrZip,
                        onPause = { onPauseDownload(spec.id) },
                        onCancel = { onCancelDownload(spec.id) },
                        onActivate = { onActivateModel(spec) },
                        onShare = { onShareModel(spec) },
                        onDeleteRequest = { modelPendingDelete = spec }
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Optional System Speech Tools
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.settingsVoiceSystemToolsTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { OfflineVoiceInputController.openSpeechSettings(context) },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_open_android_speech")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.voiceOpenSpeechSettings,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = { OfflineVoiceInputController.openGoogleSpeechPlayStore(context) },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_open_google_speech_store")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SystemUpdate,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Google Speech",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

    modelPendingDelete?.let { spec ->
        AlertDialog(
            onDismissRequest = { modelPendingDelete = null },
            title = { Text(strings.settingsVoiceDeleteModelTitle) },
            text = {
                Text(
                    "${if (strings.isPersian) spec.nameFa else spec.nameEn}\n\n${strings.settingsVoiceDeleteModelMessage}"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteModel(spec)
                        modelPendingDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_voice_model")
                ) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { modelPendingDelete = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun VoiceEngineOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoiceModelItemCard(
    spec: VoiceModelSpec,
    installState: ModelInstallState,
    isActive: Boolean,
    onDownload: () -> Unit,
    onImportZip: () -> Unit,
    onPause: () -> Unit,
    onCancel: () -> Unit,
    onActivate: () -> Unit,
    onShare: () -> Unit,
    onDeleteRequest: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val isBundledAvailable = remember(spec.id, context) {
        VoiceModelManager.getInstance(context).isBundledAssetAvailable(spec.id)
    }
    val name = if (strings.isPersian) spec.nameFa else spec.nameEn
    val description = if (strings.isPersian) spec.descriptionFa else spec.descriptionEn
    val speedLabel = if (strings.isPersian) spec.speedLabelFa else spec.speedLabelEn
    val accuracyLabel = if (strings.isPersian) spec.accuracyLabelFa else spec.accuracyLabelEn
    val langBadge = if (spec.locale == VoiceLocale.PERSIAN) strings.voiceLangFa else "English"
    val sizeText = ModelFormatUtils.formatModelSizeMb(spec.sizeMb, strings.isPersian)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isActive) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("voice_model_card_${spec.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header: Title + Language & Recommended/Active Pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = langBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Spec Metadata Pills
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isBundledAvailable) {
                    SpecBadge(
                        text = if (strings.isPersian) "داخل برنامه · بدون دانلود" else "Bundled · No download",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        icon = Icons.Filled.CloudOff
                    )
                }
                if (spec.isRecommended) {
                    SpecBadge(
                        text = strings.settingsVoiceRecommended,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        icon = Icons.Filled.Star
                    )
                }
                SpecBadge(
                    text = sizeText,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SpecBadge(
                    text = speedLabel,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SpecBadge(
                    text = accuracyLabel,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Dynamic State / Action Footer
            when (installState) {
                is ModelInstallState.NotInstalled -> {
                    if (isBundledAvailable) {
                        FilledTonalButton(
                            onClick = onDownload,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("restore_bundled_model_${spec.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                if (strings.isPersian) "آماده‌سازی از داخل برنامه (بدون اینترنت)"
                                else "Prepare from bundled app assets (offline)"
                            )
                        }
                    } else if (spec.isLocalImportOnly) {
                        FilledTonalButton(
                            onClick = onImportZip,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("import_model_zip_${spec.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                if (strings.isPersian) "انتخاب فایل ZIP مدل فارسی"
                                else "Import Persian TinyASR ZIP"
                            )
                        }
                    } else {
                        Button(
                            onClick = onDownload,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("download_model_${spec.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("${strings.settingsVoiceDownloadFree} ($sizeText)")
                        }
                    }
                }

                is ModelInstallState.Downloading -> {
                    val progressText = ModelFormatUtils.formatDownloadProgress(
                        bytesRead = installState.bytesRead,
                        totalBytes = installState.totalBytes,
                        percent = installState.percent,
                        isPersian = strings.isPersian
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = progressText,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                TextButton(
                                    onClick = onPause,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier.testTag("pause_download_${spec.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Pause,
                                        contentDescription = strings.downloadPause,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(strings.downloadPause, style = MaterialTheme.typography.labelSmall)
                                }
                                TextButton(
                                    onClick = onCancel,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier.testTag("cancel_download_${spec.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = strings.cancel,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(strings.cancel, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        LinearProgressIndicator(
                            progress = { (installState.percent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                    }
                }

                is ModelInstallState.Paused -> {
                    val progressText = ModelFormatUtils.formatDownloadProgress(
                        bytesRead = installState.bytesRead,
                        totalBytes = installState.totalBytes,
                        percent = installState.percent,
                        isPersian = strings.isPersian
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${strings.downloadPausedLabel} • $progressText",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (installState.percent / 100f).coerceIn(0f, 1f) },
                            color = MaterialTheme.colorScheme.secondary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onDownload,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("resume_download_${spec.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.downloadResume)
                            }
                            OutlinedButton(
                                onClick = onCancel,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("cancel_paused_${spec.id}")
                            ) {
                                Text(strings.cancel)
                            }
                        }
                    }
                }

                is ModelInstallState.Extracting -> {
                    val pctText = PhoneNumberUtilsExt.localizeDigits("${installState.percent}%", strings.isPersian)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "${strings.settingsVoiceExtracting} ($pctText)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.tertiary,
                            fontWeight = FontWeight.SemiBold
                        )
                        LinearProgressIndicator(
                            progress = { (installState.percent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                    }
                }

                is ModelInstallState.Installed -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isActive) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "${strings.settingsVoiceActiveModel} • ${ModelFormatUtils.formatBytes(installState.sizeOnDiskBytes, strings.isPersian)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        } else {
                            FilledTonalButton(
                                onClick = onActivate,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("activate_model_${spec.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CloudOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.settingsVoiceSelectModel)
                            }
                        }

                        IconButton(
                            onClick = onShare,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("share_voice_model_${spec.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = strings.modelShareAction,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        IconButton(
                            onClick = onDeleteRequest,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("delete_model_${spec.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = strings.delete,
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                is ModelInstallState.Error -> {
                    val errorMsg = when (installState.reason) {
                        ModelDownloadError.NO_INTERNET -> strings.settingsVoiceErrNoInternet
                        ModelDownloadError.HTTP_ERROR -> strings.settingsVoiceErrServer
                        ModelDownloadError.STORAGE_ERROR -> strings.settingsVoiceErrStorage
                        ModelDownloadError.EXTRACTION_ERROR -> strings.settingsVoiceErrExtract
                        ModelDownloadError.UNKNOWN -> strings.settingsVoiceErrUnknown
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = errorMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Button(
                        onClick = onDownload,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("retry_model_${spec.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.voiceRetryDownload)
                    }
                }
            }
        }
    }
}

@Composable
private fun SpecBadge(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(12.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun TinyAsrInlineStatusStrip(
    spec: VoiceModelSpec,
    state: ModelInstallState,
    isPersian: Boolean,
    onPrepareOrRetry: () -> Unit
) {
    val context = LocalContext.current
    val isBundledAvailable = remember(spec.id, context) {
        VoiceModelManager.getInstance(context).isBundledAssetAvailable(spec.id)
    }
    val langLabel = if (spec.locale == VoiceLocale.PERSIAN) {
        if (isPersian) "فارسی" else "Persian"
    } else {
        if (isPersian) "انگلیسی" else "English"
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = when (state) {
            is ModelInstallState.Installed -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
            is ModelInstallState.Error -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp)
            .testTag("tinyasr_auto_status_strip")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            when (state) {
                is ModelInstallState.Installed -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isBundledAvailable) {
                                if (isPersian) {
                                    "مدل $langLabel داخل برنامه آماده است · بدون نیاز به دانلود (پشتیبان خودکار: Vosk)"
                                } else {
                                    "$langLabel bundled offline model ready · no download (auto-failover: Vosk)"
                                }
                            } else {
                                if (isPersian) {
                                    "مدل $langLabel آماده استفاده آفلاین است (پشتیبان خودکار: Vosk)"
                                } else {
                                    "$langLabel model is ready for offline use (auto-failover: Vosk)"
                                }
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                is ModelInstallState.Downloading -> {
                    val pctText = PhoneNumberUtilsExt.localizeDigits("${state.percent}%", isPersian)
                    Text(
                        text = if (isPersian) {
                            "در حال آماده‌سازی خودکار مدل $langLabel… ($pctText)"
                        } else {
                            "Automatically preparing $langLabel model… ($pctText)"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    LinearProgressIndicator(
                        progress = { (state.percent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                }
                is ModelInstallState.Extracting -> {
                    Text(
                        text = if (isPersian) {
                            "در حال تکمیل راه‌اندازی مدل $langLabel…"
                        } else {
                            "Finalizing $langLabel model setup…"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                        fontWeight = FontWeight.SemiBold
                    )
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                }
                is ModelInstallState.Paused -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isPersian) {
                                "دریافت مدل $langLabel متوقف شده است"
                            } else {
                                "$langLabel model download paused"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onPrepareOrRetry,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.testTag("tinyasr_auto_resume_button")
                        ) {
                            Text(if (isPersian) "ادامه" else "Resume", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                is ModelInstallState.Error -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isBundledAvailable) {
                                if (isPersian) "خطا در آماده‌سازی مدل آفلاین داخل برنامه" else "Bundled model extraction failed"
                            } else if (state.reason == ModelDownloadError.NO_INTERNET) {
                                if (isPersian) "برای آماده‌سازی اولیه به اینترنت نیاز است" else "Internet needed for one-time setup"
                            } else {
                                if (isPersian) "آماده‌سازی خودکار ناموفق بود" else "Auto-setup failed"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onPrepareOrRetry,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.testTag("tinyasr_auto_retry_button")
                        ) {
                            Text(
                                text = if (isPersian) "تلاش مجدد" else "Retry",
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                is ModelInstallState.NotInstalled -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isBundledAvailable) {
                                if (isPersian) {
                                    "مدل $langLabel داخل برنامه موجود است (بدون دانلود)"
                                } else {
                                    "$langLabel model is bundled inside the app (no download)"
                                }
                            } else {
                                if (isPersian) {
                                    "مدل $langLabel آماده دانلود یک‌باره برای استفاده آفلاین است"
                                } else {
                                    "$langLabel model is ready for one-time offline download"
                                }
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onPrepareOrRetry,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.testTag("tinyasr_auto_prepare_button")
                        ) {
                            Text(if (isPersian) "آماده‌سازی" else "Prepare", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
