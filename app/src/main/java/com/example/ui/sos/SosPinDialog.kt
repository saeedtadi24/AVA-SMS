package com.example.ui.sos

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.util.PhoneNumberUtilsExt
import kotlinx.coroutines.launch

enum class SosPinMode {
    VERIFY,
    SETUP,
    REMOVE
}

@Composable
fun SosPinDialog(
    mode: SosPinMode,
    isPersian: Boolean,
    onVerifyPin: suspend (String) -> Boolean,
    onSuccess: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var entered by remember { mutableStateOf("") }
    var firstSetupPin by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val title = when (mode) {
        SosPinMode.VERIFY -> if (isPersian) "رمز ۴ رقمی سرپرست" else "Enter 4-Digit PIN"
        SosPinMode.REMOVE -> if (isPersian) "حذف قفل رمزدار" else "Remove PIN Lock"
        SosPinMode.SETUP -> if (firstSetupPin == null) {
            if (isPersian) "تعیین رمز ۴ رقمی" else "Set 4-Digit PIN"
        } else {
            if (isPersian) "تکرار رمز ۴ رقمی" else "Confirm 4-Digit PIN"
        }
    }

    val handleDigit: (String) -> Unit = { digit ->
        if (!busy && entered.length < 4) {
            errorMsg = null
            val next = entered + digit
            entered = next
            if (next.length == 4) {
                when (mode) {
                    SosPinMode.VERIFY, SosPinMode.REMOVE -> {
                        busy = true
                        scope.launch {
                            val ok = onVerifyPin(next)
                            busy = false
                            if (ok) {
                                onSuccess(next)
                            } else {
                                errorMsg = if (isPersian) "رمز اشتباه است" else "Incorrect PIN"
                                entered = ""
                            }
                        }
                    }
                    SosPinMode.SETUP -> {
                        val first = firstSetupPin
                        if (first == null) {
                            firstSetupPin = next
                            entered = ""
                        } else if (first == next) {
                            onSuccess(next)
                        } else {
                            errorMsg = if (isPersian) "رمزها یکسان نیستند، دوباره تلاش کنید" else "PINs do not match"
                            firstSetupPin = null
                            entered = ""
                        }
                    }
                }
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sos_pin_dialog")
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(20.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(14.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    repeat(4) { idx ->
                        val filled = idx < entered.length
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(
                                    if (filled) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = errorMsg.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.height(20.dp)
                )

                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("", "0", "DEL")
                )
                Spacer(modifier = Modifier.height(8.dp))
                rows.forEach { row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.padding(vertical = 5.dp)
                    ) {
                        row.forEach { key ->
                            when (key) {
                                "" -> Spacer(modifier = Modifier.size(62.dp))
                                "DEL" -> {
                                    Surface(
                                        onClick = {
                                            if (entered.isNotEmpty()) {
                                                entered = entered.dropLast(1)
                                            }
                                        },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        modifier = Modifier
                                            .size(62.dp)
                                            .testTag("pin_key_del")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Backspace,
                                                contentDescription = if (isPersian) "پاک کردن" else "Backspace",
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }
                                else -> {
                                    Surface(
                                        onClick = { handleDigit(key) },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surface,
                                        tonalElevation = 1.dp,
                                        modifier = Modifier
                                            .size(62.dp)
                                            .testTag("pin_key_$key")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = PhoneNumberUtilsExt.localizeDigits(key, isPersian),
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(if (isPersian) "انصراف" else "Cancel")
                }
            }
        }
    }
}
