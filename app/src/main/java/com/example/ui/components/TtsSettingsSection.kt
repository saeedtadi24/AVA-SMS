package com.example.ui.components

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
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Man
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.Woman
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.TtsEngineType
import com.example.model.TtsVoiceGenderPreference
import com.example.model.TtsVoicePersona
import com.example.model.UserPreferences
import com.example.tts.TtsModelCatalog
import com.example.tts.TtsModelSpec
import com.example.tts.TtsVoiceGender
import com.example.util.LocalAppStrings
import com.example.util.ModelFormatUtils
import com.example.util.OfflineVoiceInputController
import com.example.util.PhoneNumberUtilsExt
import com.example.util.SmsTtsController
import com.example.util.TtsPlaybackSource
import com.example.util.VoiceLocale
import com.example.voice.ModelDownloadError
import com.example.voice.ModelInstallState
import kotlin.math.abs

private enum class TtsModelFilterTab { ALL, PERSIAN, ENGLISH }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TtsSettingsSection(
    preferences: UserPreferences,
    ttsModelStates: Map<String, ModelInstallState>,
    ttsModelsStorageBytes: Long,
    onTtsEngineChange: (TtsEngineType) -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onSpeechPitchChange: (Float) -> Unit,
    onVoiceGenderChange: (TtsVoiceGenderPreference) -> Unit,
    onVoicePersonaChange: (TtsVoicePersona) -> Unit,
    onConversationalModeChange: (Boolean) -> Unit,
    onDownloadTtsModel: (TtsModelSpec) -> Unit,
    onPauseTtsModelDownload: (String) -> Unit,
    onCancelTtsModelDownload: (String) -> Unit,
    onActivateTtsModel: (TtsModelSpec) -> Unit,
    onDeleteTtsModel: (TtsModelSpec) -> Unit,
    onShareTtsModel: (TtsModelSpec) -> Unit,
    onOpenReceiveModel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current

    var selectedFilter by rememberSaveable { mutableStateOf(TtsModelFilterTab.PERSIAN) }
    var modelPendingDelete by remember { mutableStateOf<TtsModelSpec?>(null) }
    var missingSystemLocale by remember { mutableStateOf<VoiceLocale?>(null) }
    var missingNeuralLocale by remember { mutableStateOf<VoiceLocale?>(null) }

    val previewTts = remember(context) {
        SmsTtsController(
            context = context,
            initialPreferences = preferences,
            defaultLocale = if (strings.isPersian) VoiceLocale.PERSIAN else VoiceLocale.ENGLISH,
            onMissingNeuralModel = { locale -> missingNeuralLocale = locale },
            onMissingSystemVoicePack = { locale -> missingSystemLocale = locale }
        )
    }
    val ttsState by previewTts.state.collectAsStateWithLifecycle()

    LaunchedEffect(preferences) {
        previewTts.updatePreferences(preferences)
    }

    DisposableEffect(previewTts) {
        onDispose { previewTts.destroy() }
    }

    val genderFilteredPool = remember(preferences.ttsVoiceGender) {
        when (preferences.ttsVoiceGender) {
            TtsVoiceGenderPreference.AUTO -> TtsModelCatalog.models
            TtsVoiceGenderPreference.FEMALE -> TtsModelCatalog.models.filter { it.gender == TtsVoiceGender.FEMALE }
            TtsVoiceGenderPreference.MALE -> TtsModelCatalog.models.filter { it.gender == TtsVoiceGender.MALE }
        }
    }

    val filteredModels = remember(selectedFilter, genderFilteredPool) {
        when (selectedFilter) {
            TtsModelFilterTab.ALL -> genderFilteredPool
            TtsModelFilterTab.PERSIAN -> genderFilteredPool.filter { it.locale == VoiceLocale.PERSIAN }
            TtsModelFilterTab.ENGLISH -> genderFilteredPool.filter { it.locale == VoiceLocale.ENGLISH }
        }
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_tts_section")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header + Storage Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = strings.settingsTtsTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Storage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = ModelFormatUtils.formatBytes(ttsModelsStorageBytes, strings.isPersian),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Text(
                text = strings.settingsTtsSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // TTS Engine / Method Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.settingsTtsEngineTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                TtsEngineOptionCard(
                    title = strings.settingsTtsEngineNeural,
                    subtitle = strings.settingsTtsEngineNeuralDesc,
                    selected = preferences.ttsEngineType == TtsEngineType.NEURAL_OFFLINE,
                    onClick = { onTtsEngineChange(TtsEngineType.NEURAL_OFFLINE) },
                    testTag = "tts_engine_neural"
                )
                TtsEngineOptionCard(
                    title = strings.settingsTtsEngineHybrid,
                    subtitle = strings.settingsTtsEngineHybridDesc,
                    selected = preferences.ttsEngineType == TtsEngineType.AUTO_HYBRID,
                    onClick = { onTtsEngineChange(TtsEngineType.AUTO_HYBRID) },
                    testTag = "tts_engine_hybrid"
                )
                TtsEngineOptionCard(
                    title = strings.settingsTtsEngineSystem,
                    subtitle = strings.settingsTtsEngineSystemDesc,
                    selected = preferences.ttsEngineType == TtsEngineType.ANDROID_SYSTEM,
                    onClick = { onTtsEngineChange(TtsEngineType.ANDROID_SYSTEM) },
                    testTag = "tts_engine_system"
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Voice Gender Selector (Auto / Female / Male)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.settingsTtsGenderTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TtsGenderOptionTile(
                        label = strings.settingsTtsGenderAuto,
                        icon = Icons.Filled.AutoAwesome,
                        selected = preferences.ttsVoiceGender == TtsVoiceGenderPreference.AUTO,
                        onClick = { onVoiceGenderChange(TtsVoiceGenderPreference.AUTO) },
                        testTag = "tts_gender_auto",
                        modifier = Modifier.weight(1f)
                    )
                    TtsGenderOptionTile(
                        label = strings.settingsTtsGenderFemale,
                        icon = Icons.Filled.Woman,
                        selected = preferences.ttsVoiceGender == TtsVoiceGenderPreference.FEMALE,
                        onClick = { onVoiceGenderChange(TtsVoiceGenderPreference.FEMALE) },
                        testTag = "tts_gender_female",
                        modifier = Modifier.weight(1f)
                    )
                    TtsGenderOptionTile(
                        label = strings.settingsTtsGenderMale,
                        icon = Icons.Filled.Man,
                        selected = preferences.ttsVoiceGender == TtsVoiceGenderPreference.MALE,
                        onClick = { onVoiceGenderChange(TtsVoiceGenderPreference.MALE) },
                        testTag = "tts_gender_male",
                        modifier = Modifier.weight(1f)
                    )
                }

                // Helpful 1-tap suggestion when Female is selected without the native Persian female model installed yet
                val femaleFaSpec = remember {
                    TtsModelCatalog.recommendedForLocale(VoiceLocale.PERSIAN, TtsVoiceGenderPreference.FEMALE)
                }
                val femaleFaState = ttsModelStates[femaleFaSpec.id] ?: ModelInstallState.NotInstalled
                if (preferences.ttsVoiceGender == TtsVoiceGenderPreference.FEMALE &&
                    preferences.ttsEngineType != TtsEngineType.ANDROID_SYSTEM &&
                    femaleFaState is ModelInstallState.NotInstalled
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = strings.settingsTtsFemaleModelHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(
                                onClick = { onDownloadTtsModel(femaleFaSpec) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("tts_quick_download_female_fa")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = strings.settingsTtsDownloadFemaleAction,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Voice Personality & Style Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.settingsTtsPersonaTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TtsVoicePersona.entries.forEach { persona ->
                        val selected = preferences.ttsVoicePersona == persona
                        val icon = when (persona) {
                            TtsVoicePersona.CONVERSATIONAL -> Icons.Filled.RecordVoiceOver
                            TtsVoicePersona.FRIENDLY -> Icons.Filled.Favorite
                            TtsVoicePersona.FORMAL -> Icons.Filled.BusinessCenter
                            TtsVoicePersona.CALM -> Icons.Filled.Spa
                            TtsVoicePersona.ENERGETIC -> Icons.Filled.Bolt
                        }
                        FilterChip(
                            selected = selected,
                            onClick = { onVoicePersonaChange(persona) },
                            leadingIcon = {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(strings.ttsPersonaLabel(persona)) },
                            modifier = Modifier.testTag("tts_persona_${persona.name.lowercase()}")
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.ttsPersonaDescription(preferences.ttsVoicePersona),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Conversational & Smart Number / Clock / Date Normalization Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = strings.settingsTtsConversationalModeTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = strings.settingsTtsConversationalModeDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = preferences.ttsConversationalMode,
                    onCheckedChange = onConversationalModeChange,
                    modifier = Modifier.testTag("settings_tts_conversational_switch")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Speed & Pitch Controls
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.settingsTtsSpeed,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = formatSpeedTag(preferences.ttsSpeechRate, strings.isPersian),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Slider(
                    value = preferences.ttsSpeechRate,
                    onValueChange = { raw ->
                        val stepped = (kotlin.math.round(raw * 20f) / 20f).coerceIn(0.5f, 2.0f)
                        onSpeechRateChange(stepped)
                    },
                    valueRange = 0.5f..2.0f,
                    modifier = Modifier.testTag("settings_tts_speed_slider")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SmsTtsController.SPEED_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = abs(preferences.ttsSpeechRate - preset) < 0.03f,
                            onClick = { onSpeechRateChange(preset) },
                            label = { Text(formatSpeedTag(preset, strings.isPersian)) },
                            modifier = Modifier.testTag("settings_tts_speed_${(preset * 100).toInt()}")
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.settingsTtsPitch,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = formatPitchTag(preferences.ttsSpeechPitch, strings.isPersian),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                Slider(
                    value = preferences.ttsSpeechPitch,
                    onValueChange = { raw ->
                        val stepped = (kotlin.math.round(raw * 20f) / 20f).coerceIn(0.7f, 1.4f)
                        onSpeechPitchChange(stepped)
                    },
                    valueRange = 0.7f..1.4f,
                    modifier = Modifier.testTag("settings_tts_pitch_slider")
                )
            }

            // Live Sample Playback Buttons + Reset
            val speakingFaSample = (ttsState.isSpeaking || ttsState.isSynthesizing) &&
                ttsState.activeSource is TtsPlaybackSource.Sample &&
                ttsState.detectedLocale == VoiceLocale.PERSIAN
            val speakingEnSample = (ttsState.isSpeaking || ttsState.isSynthesizing) &&
                ttsState.activeSource is TtsPlaybackSource.Sample &&
                ttsState.detectedLocale == VoiceLocale.ENGLISH

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        previewTts.speakSample(strings.settingsTtsSampleFa, VoiceLocale.PERSIAN)
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_tts_test_fa")
                ) {
                    if (speakingFaSample && ttsState.isSynthesizing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = if (speakingFaSample) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (speakingFaSample) strings.ttsStopSpeaking else strings.settingsTtsTestPersian,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }

                FilledTonalButton(
                    onClick = {
                        previewTts.speakSample(strings.settingsTtsSampleEn, VoiceLocale.ENGLISH)
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_tts_test_en")
                ) {
                    if (speakingEnSample && ttsState.isSynthesizing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = if (speakingEnSample) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (speakingEnSample) strings.ttsStopSpeaking else strings.settingsTtsTestEnglish,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }
            }

            // Live preview status bar inside Settings
            if (ttsState.isSpeaking || ttsState.isSynthesizing) {
                val activeVoice = if (strings.isPersian) ttsState.activeVoiceNameFa else ttsState.activeVoiceNameEn
                val personaLabel = strings.ttsPersonaLabel(ttsState.activePersona)
                val badge = if (ttsState.usingNeuralEngine) {
                    if (activeVoice.isNotBlank()) "$activeVoice • $personaLabel" else "${strings.ttsBadgeNeural} • $personaLabel"
                } else {
                    "${strings.ttsBadgeSystem} • $personaLabel"
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_tts_live_preview_bar")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                if (ttsState.isSynthesizing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.GraphicEq,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = if (ttsState.isSynthesizing) {
                                        "${strings.ttsSynthesizing} ($badge)"
                                    } else {
                                        badge
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1
                                )
                            }
                            TextButton(
                                onClick = { previewTts.stop() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text(strings.voiceStop, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (ttsState.isSynthesizing) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        } else {
                            LinearProgressIndicator(
                                progress = { ttsState.progressFraction.coerceIn(0.05f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }
                }
            }

            // Explicit inline error feedback if TTS synthesis/playback fails
            ttsState.lastErrorMessage?.let { errDetail ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_tts_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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
                            text = "${strings.ttsUnavailable} ($errDetail)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { previewTts.clearError() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = strings.cancel,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            if (abs(preferences.ttsSpeechRate - 1.0f) > 0.02f || abs(preferences.ttsSpeechPitch - 1.0f) > 0.02f) {
                TextButton(
                    onClick = {
                        onSpeechRateChange(1.0f)
                        onSpeechPitchChange(1.0f)
                    },
                    modifier = Modifier
                        .align(Alignment.End)
                        .testTag("settings_tts_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.settingsTtsReset)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Free Offline Neural Voice Models Catalog (Sherpa-ONNX / Piper VITS)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.settingsTtsModelsCatalogTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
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

                Text(
                    text = strings.settingsTtsModelsCatalogSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val faCount = PhoneNumberUtilsExt.localizeDigits(
                    genderFilteredPool.count { it.locale == VoiceLocale.PERSIAN }.toString(),
                    strings.isPersian
                )
                val enCount = PhoneNumberUtilsExt.localizeDigits(
                    genderFilteredPool.count { it.locale == VoiceLocale.ENGLISH }.toString(),
                    strings.isPersian
                )
                val allCount = PhoneNumberUtilsExt.localizeDigits(
                    genderFilteredPool.size.toString(),
                    strings.isPersian
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedFilter == TtsModelFilterTab.PERSIAN,
                        onClick = { selectedFilter = TtsModelFilterTab.PERSIAN },
                        label = { Text("${strings.voiceLangFa} ($faCount)") },
                        modifier = Modifier.testTag("tts_model_filter_fa")
                    )
                    FilterChip(
                        selected = selectedFilter == TtsModelFilterTab.ENGLISH,
                        onClick = { selectedFilter = TtsModelFilterTab.ENGLISH },
                        label = { Text("English ($enCount)") },
                        modifier = Modifier.testTag("tts_model_filter_en")
                    )
                    FilterChip(
                        selected = selectedFilter == TtsModelFilterTab.ALL,
                        onClick = { selectedFilter = TtsModelFilterTab.ALL },
                        label = { Text("${strings.settingsVoiceFilterAll} ($allCount)") },
                        modifier = Modifier.testTag("tts_model_filter_all")
                    )
                }

                FilledTonalButton(
                    onClick = onOpenReceiveModel,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tts_receive_model_p2p_button")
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

                if (filteredModels.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (strings.isPersian) {
                                    "مدل صوتی برای این ترکیب زبان و جنسیت موجود نیست."
                                } else {
                                    "No voice model matches this language and gender filter."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = { onVoiceGenderChange(TtsVoiceGenderPreference.AUTO) },
                                modifier = Modifier.testTag("tts_reset_gender_filter_button")
                            ) {
                                Text(
                                    text = if (strings.isPersian) "نمایش همه صداها" else "Show all voices"
                                )
                            }
                        }
                    }
                }

                filteredModels.forEach { spec ->
                    val installState = ttsModelStates[spec.id] ?: ModelInstallState.NotInstalled
                    val isActiveForLocale = if (spec.locale == VoiceLocale.PERSIAN) {
                        preferences.activeTtsPersianModelId == spec.id
                    } else {
                        preferences.activeTtsEnglishModelId == spec.id
                    }
                    val isPreviewingThis = (ttsState.isSpeaking || ttsState.isSynthesizing) &&
                        (ttsState.activeSource as? TtsPlaybackSource.ModelPreview)?.modelId == spec.id
                    val sampleText = if (spec.locale == VoiceLocale.PERSIAN) {
                        strings.settingsTtsSampleFa
                    } else {
                        strings.settingsTtsSampleEn
                    }

                    TtsVoiceModelCard(
                        spec = spec,
                        installState = installState,
                        isActive = isActiveForLocale && installState is ModelInstallState.Installed,
                        isPreviewing = isPreviewingThis,
                        isSynthesizingPreview = isPreviewingThis && ttsState.isSynthesizing,
                        onDownload = { onDownloadTtsModel(spec) },
                        onPause = { onPauseTtsModelDownload(spec.id) },
                        onCancel = { onCancelTtsModelDownload(spec.id) },
                        onActivate = { onActivateTtsModel(spec) },
                        onPreview = { previewTts.previewSpecificNeuralModel(spec, sampleText) },
                        onShare = { onShareTtsModel(spec) },
                        onDeleteRequest = { modelPendingDelete = spec }
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Optional Android System TTS Shortcuts
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.settingsTtsSystemToolsTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { SmsTtsController.openTtsSettings(context) },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_tts_open_android")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.ttsOpenSystemSettings,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }

                    OutlinedButton(
                        onClick = { SmsTtsController.openInstallTtsData(context) },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_tts_install_system_data")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SystemUpdate,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.ttsInstallVoiceData,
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
            title = { Text(strings.settingsTtsDeleteModelTitle) },
            text = {
                Text(
                    "${if (strings.isPersian) spec.nameFa else spec.nameEn}\n\n${strings.settingsTtsDeleteModelMessage}"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        previewTts.stop()
                        onDeleteTtsModel(spec)
                        modelPendingDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_tts_model")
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

    missingNeuralLocale?.let { missingLoc ->
        val recModel = remember(missingLoc, preferences.ttsVoiceGender) {
            TtsModelCatalog.recommendedForLocale(missingLoc, preferences.ttsVoiceGender)
        }
        val recState = ttsModelStates[recModel.id] ?: ModelInstallState.NotInstalled
        TtsMissingNeuralModelDialog(
            missingLocale = missingLoc,
            recommendedModel = recModel,
            installState = recState,
            onQuickDownload = { onDownloadTtsModel(recModel) },
            onCancelDownload = { onCancelTtsModelDownload(recModel.id) },
            onOpenTtsSettings = {
                selectedFilter = if (missingLoc == VoiceLocale.PERSIAN) {
                    TtsModelFilterTab.PERSIAN
                } else {
                    TtsModelFilterTab.ENGLISH
                }
                missingNeuralLocale = null
            },
            onSwitchToSystemTts = {
                onTtsEngineChange(TtsEngineType.ANDROID_SYSTEM)
                missingNeuralLocale = null
            },
            onDismiss = { missingNeuralLocale = null }
        )
    }

    missingSystemLocale?.let { missingLoc ->
        TtsMissingVoiceDialog(
            missingLocale = missingLoc,
            onInstallTtsData = {
                missingSystemLocale = null
                SmsTtsController.openInstallTtsData(context)
            },
            onOpenTtsSettings = {
                missingSystemLocale = null
                SmsTtsController.openTtsSettings(context)
            },
            onOpenGoogleSpeechStore = {
                missingSystemLocale = null
                OfflineVoiceInputController.openGoogleSpeechPlayStore(context)
            },
            onDismiss = { missingSystemLocale = null }
        )
    }
}

@Composable
private fun TtsGenderOptionTile(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = modifier.testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TtsEngineOptionCard(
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
private fun TtsVoiceModelCard(
    spec: TtsModelSpec,
    installState: ModelInstallState,
    isActive: Boolean,
    isPreviewing: Boolean,
    isSynthesizingPreview: Boolean,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onCancel: () -> Unit,
    onActivate: () -> Unit,
    onPreview: () -> Unit,
    onShare: () -> Unit,
    onDeleteRequest: () -> Unit
) {
    val strings = LocalAppStrings.current
    val name = if (strings.isPersian) spec.nameFa else spec.nameEn
    val description = if (strings.isPersian) spec.descriptionFa else spec.descriptionEn
    val styleLabel = if (strings.isPersian) spec.styleLabelFa else spec.styleLabelEn
    val qualityLabel = if (strings.isPersian) spec.qualityLabelFa else spec.qualityLabelEn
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
            .testTag("tts_model_card_${spec.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (spec.isRecommended) {
                    TtsSpecPill(
                        text = strings.settingsVoiceRecommended,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        showStar = true
                    )
                }
                TtsSpecPill(
                    text = if (spec.gender == TtsVoiceGender.FEMALE) {
                        strings.ttsGenderBadgeFemale
                    } else {
                        strings.ttsGenderBadgeMale
                    },
                    containerColor = if (spec.gender == TtsVoiceGender.FEMALE) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    contentColor = if (spec.gender == TtsVoiceGender.FEMALE) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    }
                )
                TtsSpecPill(
                    text = sizeText,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TtsSpecPill(
                    text = styleLabel,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TtsSpecPill(
                    text = qualityLabel,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            when (installState) {
                is ModelInstallState.NotInstalled -> {
                    Button(
                        onClick = onDownload,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("download_tts_model_${spec.id}")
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
                                    modifier = Modifier.testTag("pause_tts_download_${spec.id}")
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
                                    modifier = Modifier.testTag("cancel_tts_download_${spec.id}")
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
                        Text(
                            text = "${strings.downloadPausedLabel} • $progressText",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.SemiBold
                        )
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
                                    .testTag("resume_tts_download_${spec.id}")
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
                                modifier = Modifier.testTag("cancel_paused_tts_${spec.id}")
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
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isActive) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = strings.settingsVoiceActiveModel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        } else {
                            FilledTonalButton(
                                onClick = onActivate,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("activate_tts_model_${spec.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.GraphicEq,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = strings.settingsVoiceSelectModel,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                        }

                        // 1-tap voice sample preview button right on the model card
                        OutlinedButton(
                            onClick = onPreview,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("preview_tts_model_${spec.id}")
                        ) {
                            if (isSynthesizingPreview) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = if (isPreviewing) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                    contentDescription = strings.settingsTtsVoicePreview,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = if (isPreviewing) strings.voiceStop else strings.settingsTtsVoicePreview,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }

                        IconButton(
                            onClick = onShare,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("share_tts_model_${spec.id}")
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
                                .testTag("delete_tts_model_${spec.id}")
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
                            .testTag("retry_tts_model_${spec.id}")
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
private fun TtsSpecPill(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    showStar: Boolean = false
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
            if (showStar) {
                Icon(
                    imageVector = Icons.Filled.Star,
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

private fun formatPitchTag(pitch: Float, isPersian: Boolean): String {
    val pct = kotlin.math.round(pitch * 100f).toInt()
    return PhoneNumberUtilsExt.localizeDigits("$pct%", isPersian)
}
