package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.tts.TtsModelSpec
import com.example.util.LocalAppStrings
import com.example.util.PhoneNumberUtilsExt
import com.example.util.TtsPlaybackSource
import com.example.util.TtsPlaybackState
import com.example.util.VoiceLocale
import com.example.voice.ModelDownloadError
import com.example.voice.ModelInstallState
import java.util.Locale

@Composable
fun TtsLivePlaybackBar(
    state: TtsPlaybackState,
    onCycleSpeed: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val visible = (state.isSpeaking || state.isSynthesizing) &&
        state.activeSource !is TtsPlaybackSource.Sample &&
        state.activeSource !is TtsPlaybackSource.ModelPreview

    val sourceLabel = when (val src = state.activeSource) {
        is TtsPlaybackSource.Message -> if (src.isIncoming) strings.ttsSourceIncoming else strings.ttsSourceSent
        is TtsPlaybackSource.Draft -> strings.ttsSourceDraft
        else -> ""
    }
    val langLabel = if (state.detectedLocale == VoiceLocale.PERSIAN) strings.voiceLangFa else "EN"
    val speedLabel = formatSpeedTag(state.speechRate, strings.isPersian)
    val voiceName = if (strings.isPersian) state.activeVoiceNameFa else state.activeVoiceNameEn
    val personaLabel = strings.ttsPersonaLabel(state.activePersona)
    val engineTag = if (state.usingNeuralEngine) {
        if (voiceName.isNotBlank()) "$voiceName • $personaLabel" else "${strings.ttsBadgeNeural} • $personaLabel"
    } else {
        "${strings.ttsBadgeSystem} • $personaLabel"
    }

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(tween(180)),
        exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut(tween(150)),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            tonalElevation = 3.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("tts_live_playback_bar")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.isSynthesizing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        TtsEqualizerBars()
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (state.isSynthesizing) strings.ttsSynthesizing else sourceLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = engineTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = langLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }

                        if (state.previewText.isNotBlank()) {
                            Text(
                                text = state.previewText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onCycleSpeed)
                            .testTag("tts_speed_cycle_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Speed,
                                contentDescription = strings.settingsTtsSpeed,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = speedLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    IconButton(
                        onClick = onStop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.errorContainer)
                            .testTag("tts_stop_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Stop,
                            contentDescription = strings.ttsStopSpeaking,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                if (state.isSynthesizing) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { state.progressFraction.coerceIn(0.05f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    )
                }
            }
        }
    }
}

@Composable
private fun TtsEqualizerBars() {
    val infinite = rememberInfiniteTransition(label = "ttsEq")
    val anim by infinite.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ttsEqPulse"
    )
    val weights = listOf(0.55f, 1.0f, 0.72f, 0.9f)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        modifier = Modifier.height(20.dp)
    ) {
        weights.forEachIndexed { idx, w ->
            val phase = if (idx % 2 == 0) anim else (1.2f - anim)
            val height by animateDpAsState(
                targetValue = (5f + 14f * (w * phase).coerceIn(0f, 1f)).dp,
                animationSpec = tween(110),
                label = "eqBar_$idx"
            )
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(height)
                    .clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}

@Composable
fun DraftTtsPreviewChip(
    isSpeakingDraft: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val bgColor by animateColorAsState(
        targetValue = if (isSpeakingDraft) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.8f)
        },
        animationSpec = tween(160),
        label = "draftTtsBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSpeakingDraft) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onTertiaryContainer
        },
        animationSpec = tween(160),
        label = "draftTtsContent"
    )

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("composer_draft_tts_button")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (isSpeakingDraft) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = if (isSpeakingDraft) strings.ttsStopSpeaking else strings.ttsPreviewDraft,
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (isSpeakingDraft) strings.voiceStop else strings.ttsPreviewDraft,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
fun MessageBubbleSpeakButton(
    messageId: Long,
    isSpeakingThis: Boolean,
    isIncoming: Boolean,
    baseTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val bg = when {
        isSpeakingThis && isIncoming -> MaterialTheme.colorScheme.primary
        isSpeakingThis -> MaterialTheme.colorScheme.onPrimary
        isIncoming -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
        else -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f)
    }
    val iconColor = when {
        isSpeakingThis && isIncoming -> MaterialTheme.colorScheme.onPrimary
        isSpeakingThis -> MaterialTheme.colorScheme.primary
        else -> baseTint
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .testTag("message_tts_button_$messageId")
    ) {
        Icon(
            imageVector = if (isSpeakingThis) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
            contentDescription = if (isSpeakingThis) strings.ttsStopSpeaking else strings.ttsSpeakMessage,
            tint = iconColor,
            modifier = Modifier.size(16.dp)
        )
    }
}

/**
 * Shown in ConversationScreen when the user tries to speak a Persian/English message using
 * the Built-in Neural Offline engine (or Hybrid without system support) before downloading
 * a free Piper VITS neural voice model. Offers 1-tap quick download with live progress,
 * full Settings model browser, or fallback to Android System TTS.
 */
@Composable
fun TtsMissingNeuralModelDialog(
    missingLocale: VoiceLocale,
    recommendedModel: TtsModelSpec,
    installState: ModelInstallState,
    onQuickDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenTtsSettings: () -> Unit,
    onSwitchToSystemTts: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val langLabel = if (missingLocale == VoiceLocale.PERSIAN) strings.voiceLangFa else "English"
    val bodyText = if (missingLocale == VoiceLocale.PERSIAN) {
        strings.ttsNeuralMissingBodyFa
    } else {
        strings.ttsNeuralMissingBodyEn
    }
    val modelName = if (strings.isPersian) recommendedModel.nameFa else recommendedModel.nameEn
    val sizeText = PhoneNumberUtilsExt.localizeDigits("${recommendedModel.sizeMb} MB", strings.isPersian)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.GraphicEq,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(text = "${strings.ttsNeuralMissingTitle} ($langLabel)")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = bodyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = modelName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        when (installState) {
                            is ModelInstallState.Downloading -> {
                                val pct = PhoneNumberUtilsExt.localizeDigits("${installState.percent}%", strings.isPersian)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${strings.settingsVoiceDownloadFree}... ($pct)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    TextButton(
                                        onClick = onCancelDownload,
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = strings.cancel,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(strings.cancel, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = { (installState.percent / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                )
                            }

                            is ModelInstallState.Paused -> {
                                val pct = PhoneNumberUtilsExt.localizeDigits("${installState.percent}%", strings.isPersian)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${strings.downloadPausedLabel} ($pct)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.secondary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    TextButton(
                                        onClick = onCancelDownload,
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) {
                                        Text(strings.cancel, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = { (installState.percent / 100f).coerceIn(0f, 1f) },
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                )
                                Button(
                                    onClick = onQuickDownload,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("tts_neural_resume_download_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.downloadResume)
                                }
                            }

                            is ModelInstallState.Extracting -> {
                                val pct = PhoneNumberUtilsExt.localizeDigits("${installState.percent}%", strings.isPersian)
                                Text(
                                    text = "${strings.settingsVoiceExtracting} ($pct)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                LinearProgressIndicator(
                                    progress = { (installState.percent / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                )
                            }

                            is ModelInstallState.Error -> {
                                val errMsg = when (installState.reason) {
                                    ModelDownloadError.NO_INTERNET -> strings.settingsVoiceErrNoInternet
                                    ModelDownloadError.HTTP_ERROR -> strings.settingsVoiceErrServer
                                    ModelDownloadError.STORAGE_ERROR -> strings.settingsVoiceErrStorage
                                    ModelDownloadError.EXTRACTION_ERROR -> strings.settingsVoiceErrExtract
                                    ModelDownloadError.UNKNOWN -> strings.settingsVoiceErrUnknown
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = errMsg,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                Button(
                                    onClick = onQuickDownload,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("tts_neural_retry_download_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.voiceRetryDownload)
                                }
                            }

                            else -> {
                                Button(
                                    onClick = onQuickDownload,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("tts_neural_quick_download_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("${strings.ttsNeuralQuickDownload} ($sizeText)")
                                }
                            }
                        }
                    }
                }

                FilledTonalButton(
                    onClick = onOpenTtsSettings,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tts_neural_open_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.ttsNeuralOpenSettings)
                }

                OutlinedButton(
                    onClick = onSwitchToSystemTts,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tts_switch_to_system_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.RecordVoiceOver,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.ttsSwitchToSystem)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}

@Composable
fun TtsMissingVoiceDialog(
    missingLocale: VoiceLocale,
    onInstallTtsData: () -> Unit,
    onOpenTtsSettings: () -> Unit,
    onOpenGoogleSpeechStore: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val langLabel = if (missingLocale == VoiceLocale.PERSIAN) strings.voiceLangFa else "English"
    val bodyText = if (missingLocale == VoiceLocale.PERSIAN) {
        strings.ttsMissingVoiceBodyFa
    } else {
        strings.ttsMissingVoiceBodyEn
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.RecordVoiceOver,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(text = "${strings.ttsMissingVoiceTitle} ($langLabel)")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = bodyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = onInstallTtsData,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tts_install_data_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.ttsInstallVoiceData)
                }

                FilledTonalButton(
                    onClick = onOpenTtsSettings,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tts_open_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.ttsOpenSystemSettings)
                }

                OutlinedButton(
                    onClick = onOpenGoogleSpeechStore,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tts_open_google_speech_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.SystemUpdate,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.voiceUpdateSpeechServices)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}

fun formatSpeedTag(rate: Float, isPersian: Boolean): String {
    val clean = String.format(Locale.US, "%.2f", rate)
        .trimEnd('0')
        .trimEnd('.')
    return PhoneNumberUtilsExt.localizeDigits("${clean}x", isPersian)
}
