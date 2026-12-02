package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.util.LocalAppStrings
import com.example.util.PhoneNumberUtilsExt
import com.example.util.VoiceInputState
import com.example.util.VoiceLocale
import com.example.util.VoiceModelDownloadState
import kotlin.math.abs

@Composable
fun VoiceLanguageChip(
    voiceLocale: VoiceLocale,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val label = if (voiceLocale == VoiceLocale.PERSIAN) strings.voiceLangFa else strings.voiceLangEn

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onToggle)
            .testTag("voice_language_toggle")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Language,
                contentDescription = strings.voiceInput,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1
            )
        }
    }
}

@Composable
fun VoiceDictationOverlay(
    state: VoiceInputState,
    isCancelZone: Boolean,
    onToggleLocale: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val layoutDirection = LocalLayoutDirection.current
    val isVisible = state.isListening || state.isFinalizing

    val containerColor by animateColorAsState(
        targetValue = if (isCancelZone) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(180),
        label = "voiceOverlayBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isCancelZone) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        },
        animationSpec = tween(180),
        label = "voiceOverlayBorder"
    )

    AnimatedVisibility(
        visible = isVisible,
        enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(tween(180)),
        exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut(tween(150)),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            tonalElevation = 3.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("voice_dictation_overlay")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isCancelZone) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(22.dp)
                        )
                    } else {
                        AudioWaveformBars(
                            rmsLevel = state.rmsDb,
                            isListening = state.isListening
                        )
                    }

                    Text(
                        text = when {
                            isCancelZone -> strings.voiceReleaseToCancel
                            state.isFinalizing -> strings.voiceFinalizing
                            else -> strings.voiceListening
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isCancelZone) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    // Offline / Standard mode status pill
                    if (!isCancelZone) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = if (state.useStandardFallback) {
                                        Icons.Filled.RecordVoiceOver
                                    } else {
                                        Icons.Filled.CloudOff
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = if (state.useStandardFallback) {
                                        strings.voiceStandardBadge
                                    } else {
                                        strings.voiceOfflineBadge
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        VoiceLanguageChip(
                            voiceLocale = state.voiceLocale,
                            onToggle = onToggleLocale
                        )
                    }
                }

                if (state.partialText.isNotBlank() && !isCancelZone) {
                    Text(
                        text = state.partialText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("voice_partial_transcript")
                    )
                } else if (state.isListening && !isCancelZone) {
                    val slideHint = if (layoutDirection == LayoutDirection.Rtl) {
                        "${strings.voiceSlideToCancel} ←"
                    } else {
                        "← ${strings.voiceSlideToCancel}"
                    }
                    Text(
                        text = slideHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioWaveformBars(
    rmsLevel: Float,
    isListening: Boolean
) {
    val infiniteTransition = rememberInfiniteTransition(label = "voiceWave")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "voicePulse"
    )

    val multipliers = listOf(0.55f, 0.9f, 1.0f, 0.8f, 0.5f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.height(22.dp)
    ) {
        multipliers.forEachIndexed { idx, weight ->
            val phase = if (idx % 2 == 0) pulse else (1.25f - pulse)
            val energy = if (isListening) {
                (0.22f + rmsLevel * 0.78f) * weight * (0.65f + 0.35f * phase)
            } else {
                0.25f
            }
            val barHeight by animateDpAsState(
                targetValue = (5f + 17f * energy.coerceIn(0f, 1f)).dp,
                animationSpec = tween(durationMillis = 90),
                label = "bar_$idx"
            )
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height(barHeight)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}

@Composable
fun HoldToTalkMicButton(
    isListening: Boolean,
    isCancelZone: Boolean,
    hasMicPermission: Boolean,
    onRequestPermission: () -> Unit,
    onHoldStart: () -> Unit,
    onCancelZoneChange: (Boolean) -> Unit,
    onHoldRelease: () -> Unit,
    onHoldCancel: () -> Unit,
    onShortTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val cancelThresholdPx = with(density) { 72.dp.toPx() }

    val latestHasPermission by rememberUpdatedState(hasMicPermission)
    val latestRequestPermission by rememberUpdatedState(onRequestPermission)
    val latestHoldStart by rememberUpdatedState(onHoldStart)
    val latestCancelZoneChange by rememberUpdatedState(onCancelZoneChange)
    val latestHoldRelease by rememberUpdatedState(onHoldRelease)
    val latestHoldCancel by rememberUpdatedState(onHoldCancel)
    val latestShortTap by rememberUpdatedState(onShortTap)

    val scale by animateFloatAsState(
        targetValue = if (isListening) 1.16f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "micScale"
    )

    val bgColor by animateColorAsState(
        targetValue = when {
            isListening && isCancelZone -> MaterialTheme.colorScheme.error
            isListening -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.secondaryContainer
        },
        animationSpec = tween(150),
        label = "micBg"
    )

    val iconTint by animateColorAsState(
        targetValue = when {
            isListening && isCancelZone -> MaterialTheme.colorScheme.onError
            isListening -> MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.onSecondaryContainer
        },
        animationSpec = tween(150),
        label = "micIconTint"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(bgColor)
            .semantics {
                contentDescription = strings.voiceInput
                role = Role.Button
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!latestHasPermission) {
                        // Wait for finger up then request RECORD_AUDIO permission cleanly
                        do {
                            val event = awaitPointerEvent()
                        } while (event.changes.any { it.pressed })
                        latestRequestPermission()
                        return@awaitEachGesture
                    }

                    val downTime = System.currentTimeMillis()
                    val startX = down.position.x
                    var inCancelZone = false

                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    latestCancelZoneChange(false)
                    latestHoldStart()

                    while (true) {
                        val event = awaitPointerEvent()
                        val activeChange = event.changes.firstOrNull { it.id == down.id }
                            ?: event.changes.firstOrNull()
                        if (activeChange == null || !activeChange.pressed) {
                            break
                        }
                        val dragDistanceX = abs(activeChange.position.x - startX)
                        val nowInCancel = dragDistanceX >= cancelThresholdPx
                        if (nowInCancel != inCancelZone) {
                            inCancelZone = nowInCancel
                            latestCancelZoneChange(inCancelZone)
                            if (inCancelZone) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    }

                    val heldDurationMs = System.currentTimeMillis() - downTime
                    latestCancelZoneChange(false)
                    when {
                        inCancelZone -> latestHoldCancel()
                        heldDurationMs < 240L -> latestShortTap()
                        else -> latestHoldRelease()
                    }
                }
            }
            .testTag("composer_voice_mic_button")
    ) {
        Icon(
            imageVector = if (isListening && isCancelZone) Icons.Filled.Delete else Icons.Filled.Mic,
            contentDescription = strings.voiceInput,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
fun OfflineVoicePackDialog(
    voiceLocale: VoiceLocale,
    downloadState: VoiceModelDownloadState,
    canAutoDownload: Boolean,
    onAutoDownload: () -> Unit,
    onUseStandardRecognizer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGoogleSpeechPlayStore: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val langLabel = if (voiceLocale == VoiceLocale.PERSIAN) strings.voiceLangFa else "English"
    val isBusy = downloadState is VoiceModelDownloadState.CheckingSupport ||
        downloadState is VoiceModelDownloadState.Downloading

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            val icon = when (downloadState) {
                is VoiceModelDownloadState.Success -> Icons.Filled.CheckCircle
                is VoiceModelDownloadState.Scheduled -> Icons.Filled.Schedule
                is VoiceModelDownloadState.Error -> Icons.Filled.ErrorOutline
                else -> Icons.Filled.CloudOff
            }
            val tint = when (downloadState) {
                is VoiceModelDownloadState.Success -> MaterialTheme.colorScheme.primary
                is VoiceModelDownloadState.Error -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.tertiary
            }
            Icon(imageVector = icon, contentDescription = null, tint = tint)
        },
        title = {
            Text(text = "${strings.voiceOfflineDialogTitle} ($langLabel)")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (downloadState) {
                    is VoiceModelDownloadState.Idle -> {
                        Text(
                            text = strings.voiceOfflineDialogBody,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    is VoiceModelDownloadState.CheckingSupport -> {
                        Text(
                            text = strings.voiceCheckingSupport,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                        )
                    }

                    is VoiceModelDownloadState.Downloading -> {
                        val pct = downloadState.progressPercent
                        val statusText = if (pct != null) {
                            val pctStr = PhoneNumberUtilsExt.localizeDigits("$pct%", strings.isPersian)
                            "${strings.voiceDownloadingPack} ($pctStr)"
                        } else {
                            strings.voiceDownloadingPack
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (pct != null) {
                            LinearProgressIndicator(
                                progress = { pct / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        }
                    }

                    is VoiceModelDownloadState.Scheduled -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = strings.voiceDownloadScheduled,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    is VoiceModelDownloadState.Success -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = strings.voiceDownloadSuccess,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    is VoiceModelDownloadState.UnsupportedOffline -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = strings.voiceOfflineNotSupportedByDevice,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    is VoiceModelDownloadState.Error -> {
                        val errMsg = if (downloadState.isNetworkError) {
                            strings.voiceDownloadNetworkError
                        } else {
                            String.format(strings.voiceDownloadFailedGeneric, downloadState.errorCode)
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errMsg,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                // Action buttons based on current download state
                if (downloadState is VoiceModelDownloadState.Success) {
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("offline_pack_ready_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.confirm)
                    }
                } else {
                    if (canAutoDownload && downloadState !is VoiceModelDownloadState.UnsupportedOffline) {
                        Button(
                            onClick = onAutoDownload,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("offline_pack_download_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                if (downloadState is VoiceModelDownloadState.Error) {
                                    strings.voiceRetryDownload
                                } else {
                                    strings.voiceDownloadPackButton
                                }
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = onUseStandardRecognizer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("offline_pack_standard_fallback_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RecordVoiceOver,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.voiceUseStandardRecognizer)
                    }

                    OutlinedButton(
                        onClick = onOpenSettings,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("offline_pack_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.voiceOpenSpeechSettings)
                    }

                    TextButton(
                        onClick = onOpenGoogleSpeechPlayStore,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("offline_pack_update_speech_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SystemUpdate,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.voiceUpdateSpeechServices)
                    }
                }
            }
        },
        confirmButton = {
            if (downloadState !is VoiceModelDownloadState.Success) {
                TextButton(onClick = onDismiss) {
                    Text(strings.cancel)
                }
            }
        }
    )
}
