package com.example.ui.sos

import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.SosSendProgress
import com.example.util.PhoneNumberUtilsExt
import kotlinx.coroutines.delay

/**
 * Large, high-contrast circular button that requires holding continuously for [holdDurationMs]
 * (default 2000ms) to trigger an emergency location SMS. Prevents accidental taps while staying
 * super easy to press for children, seniors, and Alzheimer's patients.
 */
@Composable
fun HoldToSendButton(
    isPersian: Boolean,
    progressState: SosSendProgress,
    onConfirmed: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 196.dp,
    holdDurationMs: Long = 2_000L,
    enabled: Boolean = true
) {
    val context = LocalContext.current
    var isHolding by remember { mutableStateOf(false) }
    var holdProgress by remember { mutableFloatStateOf(0f) }
    var releasedEarlyHint by remember { mutableStateOf(false) }

    val isBusy = progressState is SosSendProgress.Locating || progressState is SosSendProgress.Sending
    val isSuccess = progressState is SosSendProgress.Success

    val scale by animateFloatAsState(
        targetValue = if (isHolding) 0.94f else 1f,
        animationSpec = spring(stiffness = 400f, dampingRatio = 0.7f),
        label = "sos_hold_scale"
    )

    val ringColor = if (isSuccess) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.error
    }
    val ringTrackColor = ringColor.copy(alpha = 0.18f)
    val buttonBgColor = when {
        isSuccess -> MaterialTheme.colorScheme.primary
        isBusy -> MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
        !enabled -> MaterialTheme.colorScheme.surfaceContainerHighest
        else -> MaterialTheme.colorScheme.error
    }
    val contentColor = when {
        isSuccess -> MaterialTheme.colorScheme.onPrimary
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onError
    }

    LaunchedEffect(isHolding, enabled, isBusy) {
        if (!isHolding || !enabled || isBusy) {
            holdProgress = 0f
            return@LaunchedEffect
        }
        releasedEarlyHint = false
        val startMs = System.currentTimeMillis()
        var lastTickStep = 0
        triggerHaptic(context, durationMs = 24L)
        while (isHolding) {
            val elapsed = System.currentTimeMillis() - startMs
            val frac = (elapsed.toFloat() / holdDurationMs.toFloat()).coerceIn(0f, 1f)
            holdProgress = frac
            val step = (elapsed / 500L).toInt()
            if (step > lastTickStep && frac < 1f) {
                lastTickStep = step
                triggerHaptic(context, durationMs = 18L)
            }
            if (frac >= 1f) {
                isHolding = false
                holdProgress = 0f
                triggerHaptic(context, durationMs = 120L)
                onConfirmed()
                break
            }
            delay(16L)
        }
    }

    LaunchedEffect(releasedEarlyHint) {
        if (releasedEarlyHint) {
            delay(2_200L)
            releasedEarlyHint = false
        }
    }

    val accessibilityLabel = if (isPersian) {
        "دکمه ارسال اضطراری موقعیت؛ برای ارسال ۲ ثانیه نگه دارید"
    } else {
        "Emergency location button; hold for 2 seconds to send"
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size + 24.dp)
                .scale(scale)
                .semantics { contentDescription = accessibilityLabel }
                .testTag("sos_hold_button")
                .pointerInput(enabled, isBusy) {
                    if (!enabled || isBusy) return@pointerInput
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        isHolding = true
                        val up = waitForUpOrCancellation()
                        if (isHolding) {
                            if (holdProgress < 1f && holdProgress > 0.08f) {
                                releasedEarlyHint = true
                            }
                            isHolding = false
                            holdProgress = 0f
                        }
                        up?.consume()
                    }
                }
        ) {
            // Circular progress track + live fill
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = 12.dp.toPx()
                drawArc(
                    color = ringTrackColor,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
                val sweep = when {
                    isSuccess -> 360f
                    isHolding -> holdProgress * 360f
                    else -> 0f
                }
                if (sweep > 0f) {
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(buttonBgColor)
                    .padding(18.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    when {
                        isBusy -> {
                            CircularProgressIndicator(
                                color = contentColor,
                                strokeWidth = 4.dp,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = when (progressState) {
                                    is SosSendProgress.Locating ->
                                        if (isPersian) "در حال مکان‌یابی..." else "Locating..."
                                    is SosSendProgress.Sending ->
                                        if (isPersian) "در حال ارسال پیامک..." else "Sending SMS..."
                                    else -> ""
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = contentColor,
                                textAlign = TextAlign.Center
                            )
                        }
                        isSuccess -> {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (isPersian) "موقعیت ارسال شد" else "Location Sent",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = contentColor,
                                textAlign = TextAlign.Center
                            )
                        }
                        isHolding -> {
                            val remainingSec = (((1f - holdProgress) * holdDurationMs) / 1000f)
                                .coerceAtLeast(0.1f)
                            val formatted = String.format(java.util.Locale.US, "%.1f", remainingSec)
                            Icon(
                                imageVector = Icons.Filled.MyLocation,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = PhoneNumberUtilsExt.localizeDigits(formatted, isPersian) +
                                    if (isPersian) " ثانیه" else "s",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = contentColor
                            )
                            Text(
                                text = if (isPersian) "رها نکنید..." else "Keep holding...",
                                style = MaterialTheme.typography.labelLarge,
                                color = contentColor.copy(alpha = 0.9f)
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = Icons.Filled.LocationOn,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (isPersian) "ارسال موقعیت" else "Send SOS",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = contentColor,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isPersian) "۲ ثانیه نگه دارید" else "Hold 2 seconds",
                                style = MaterialTheme.typography.labelLarge,
                                color = contentColor.copy(alpha = 0.9f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        if (releasedEarlyHint) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isPersian) {
                    "برای جلوگیری از ارسال اشتباه، دکمه را کامل ۲ ثانیه نگه دارید."
                } else {
                    "Keep holding for 2 full seconds to prevent accidental sends."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }
}

@Suppress("DEPRECATION")
private fun triggerHaptic(context: android.content.Context, durationMs: Long) {
    runCatching {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(android.content.Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            context.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            vibrator.vibrate(durationMs)
        }
    }
}
