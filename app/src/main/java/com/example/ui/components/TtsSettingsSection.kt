package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.UserPreferences
import com.example.util.LocalAppStrings
import com.example.util.OfflineVoiceInputController
import com.example.util.PhoneNumberUtilsExt
import com.example.util.SmsTtsController
import com.example.util.VoiceLocale
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TtsSettingsSection(
    preferences: UserPreferences,
    onSpeechRateChange: (Float) -> Unit,
    onSpeechPitchChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var missingVoiceDialogLocale by remember { mutableStateOf<VoiceLocale?>(null) }

    val previewTts = remember(context) {
        SmsTtsController(
            context = context,
            initialSpeechRate = preferences.ttsSpeechRate,
            initialSpeechPitch = preferences.ttsSpeechPitch,
            defaultLocale = if (strings.isPersian) VoiceLocale.PERSIAN else VoiceLocale.ENGLISH,
            onMissingVoicePack = { locale -> missingVoiceDialogLocale = locale }
        )
    }
    val ttsState by previewTts.state.collectAsStateWithLifecycle()

    LaunchedEffect(preferences.ttsSpeechRate, preferences.ttsSpeechPitch) {
        previewTts.updateSpeechSettings(preferences.ttsSpeechRate, preferences.ttsSpeechPitch)
    }

    DisposableEffect(previewTts) {
        onDispose { previewTts.destroy() }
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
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

            Text(
                text = strings.settingsTtsSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Voice Pack Status Pills (Persian & English)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TtsVoiceStatusChip(
                    languageName = strings.voiceLangFa,
                    available = ttsState.isPersianVoiceAvailable,
                    onClickMissing = { missingVoiceDialogLocale = VoiceLocale.PERSIAN },
                    modifier = Modifier.weight(1f)
                )
                TtsVoiceStatusChip(
                    languageName = "English",
                    available = ttsState.isEnglishVoiceAvailable,
                    onClickMissing = { missingVoiceDialogLocale = VoiceLocale.ENGLISH },
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Speech Speed Slider + Presets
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
                        val snapped = (kotlin.math.round(raw * 20f) / 20f).coerceIn(0.5f, 2.0f)
                        onSpeechRateChange(snapped)
                    },
                    valueRange = 0.5f..2.0f,
                    modifier = Modifier.testTag("settings_tts_speed_slider")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SmsTtsController.SPEED_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = abs(preferences.ttsSpeechRate - preset) < 0.04f,
                            onClick = { onSpeechRateChange(preset) },
                            label = { Text(formatSpeedTag(preset, strings.isPersian)) },
                            modifier = Modifier.testTag("tts_speed_preset_$preset")
                        )
                    }
                }
            }

            // Voice Pitch / Tone Slider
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
                    val pitchLabel = PhoneNumberUtilsExt.localizeDigits(
                        String.format(Locale.US, "%.2fx", preferences.ttsSpeechPitch)
                            .replace("0x", "x")
                            .replace(".x", "x"),
                        strings.isPersian
                    )
                    Text(
                        text = pitchLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Slider(
                    value = preferences.ttsSpeechPitch,
                    onValueChange = { raw ->
                        val snapped = (kotlin.math.round(raw * 20f) / 20f).coerceIn(0.7f, 1.4f)
                        onSpeechPitchChange(snapped)
                    },
                    valueRange = 0.7f..1.4f,
                    modifier = Modifier.testTag("settings_tts_pitch_slider")
                )
            }

            // Live Sample Playback Buttons + Reset
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val isSpeakingFa = ttsState.isSpeaking && ttsState.detectedLocale == VoiceLocale.PERSIAN
                val isSpeakingEn = ttsState.isSpeaking && ttsState.detectedLocale == VoiceLocale.ENGLISH

                FilledTonalButton(
                    onClick = {
                        if (isSpeakingFa) {
                            previewTts.stop()
                        } else {
                            previewTts.speakSample(strings.settingsTtsSampleFa, VoiceLocale.PERSIAN)
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_tts_test_fa")
                ) {
                    Icon(
                        imageVector = if (isSpeakingFa) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.settingsTtsTestPersian, maxLines = 1)
                }

                FilledTonalButton(
                    onClick = {
                        if (isSpeakingEn) {
                            previewTts.stop()
                        } else {
                            previewTts.speakSample(strings.settingsTtsSampleEn, VoiceLocale.ENGLISH)
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_tts_test_en")
                ) {
                    Icon(
                        imageVector = if (isSpeakingEn) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.settingsTtsTestEnglish, maxLines = 1)
                }
            }

            // Bottom utilities: Open Phone TTS Settings + Reset Default
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { SmsTtsController.openTtsSettings(context) },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("settings_open_tts_system")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.ttsOpenSystemSettings,
                        style = MaterialTheme.typography.labelSmall
                    )
                }

                TextButton(
                    onClick = {
                        onSpeechRateChange(1.0f)
                        onSpeechPitchChange(1.0f)
                    },
                    modifier = Modifier.testTag("settings_tts_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = strings.settingsTtsReset,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }

    missingVoiceDialogLocale?.let { locale ->
        TtsMissingVoiceDialog(
            missingLocale = locale,
            onInstallTtsData = { SmsTtsController.openInstallTtsData(context) },
            onOpenTtsSettings = { SmsTtsController.openTtsSettings(context) },
            onOpenGoogleSpeechStore = { OfflineVoiceInputController.openGoogleSpeechPlayStore(context) },
            onDismiss = { missingVoiceDialogLocale = null }
        )
    }
}

@Composable
private fun TtsVoiceStatusChip(
    languageName: String,
    available: Boolean,
    onClickMissing: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    Surface(
        onClick = { if (!available) onClickMissing() },
        enabled = !available,
        shape = RoundedCornerShape(14.dp),
        color = if (available) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
        },
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (available) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = if (available) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onTertiaryContainer
                },
                modifier = Modifier.size(16.dp)
            )
            Column {
                Text(
                    text = languageName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (available) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    }
                )
                Text(
                    text = if (available) strings.settingsTtsVoiceReady else strings.settingsTtsVoiceMissing,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (available) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                    }
                )
            }
        }
    }
}
