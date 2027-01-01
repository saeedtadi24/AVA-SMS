package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.DeliveryStatus
import com.example.model.SimInfo
import com.example.model.SmsMessage
import com.example.model.SmsMessageType
import com.example.util.JalaliCalendar
import com.example.util.LocalAppStrings
import com.example.util.PhoneNumberUtilsExt
import com.example.util.SmsClassifier

@Composable
fun MessageDetailsDialog(
    message: SmsMessage,
    contactName: String,
    activeSims: List<SimInfo>,
    onCopyDetails: (String) -> Unit,
    onForward: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isPersian = strings.isPersian
    val isIncoming = message.isIncoming

    val typeLabel = remember(message.type, isPersian) {
        when (message.type) {
            SmsMessageType.INBOX -> if (isPersian) "پیام دریافتی" else "Received SMS"
            SmsMessageType.SENT -> if (isPersian) "پیام ارسالی" else "Sent SMS"
            SmsMessageType.OUTBOX -> if (isPersian) "در حال ارسال" else "Sending"
            SmsMessageType.QUEUED -> if (isPersian) "در صف ارسال" else "Queued"
            SmsMessageType.FAILED -> if (isPersian) "ارسال ناموفق" else "Failed"
            SmsMessageType.DRAFT -> if (isPersian) "پیش‌نویس" else "Draft"
        }
    }

    val badgeLabel = remember(message.type, isPersian) {
        when (message.type) {
            SmsMessageType.INBOX -> if (isPersian) "دریافتی" else "Incoming"
            SmsMessageType.SENT, SmsMessageType.OUTBOX, SmsMessageType.QUEUED -> if (isPersian) "ارسالی" else "Outgoing"
            SmsMessageType.FAILED -> if (isPersian) "ناموفق" else "Failed"
            SmsMessageType.DRAFT -> if (isPersian) "پیش‌نویس" else "Draft"
        }
    }

    val statusLabel = remember(message.type, message.deliveryStatus, message.isRead, isPersian) {
        if (isIncoming) {
            if (message.isRead) {
                if (isPersian) "خوانده‌شده" else "Read"
            } else {
                if (isPersian) "خوانده‌نشده" else "Unread"
            }
        } else {
            when (message.deliveryStatus) {
                DeliveryStatus.DELIVERED -> if (isPersian) "تحویل داده شده" else "Delivered"
                DeliveryStatus.SENT -> if (isPersian) "ارسال شده" else "Sent"
                DeliveryStatus.PENDING -> if (isPersian) "در انتظار تحویل" else "Pending"
                DeliveryStatus.FAILED -> if (isPersian) "ارسال ناموفق" else "Failed"
                DeliveryStatus.NONE -> when (message.type) {
                    SmsMessageType.FAILED -> if (isPersian) "ارسال ناموفق" else "Failed"
                    SmsMessageType.OUTBOX, SmsMessageType.QUEUED -> if (isPersian) "در صف ارسال" else "Queued"
                    SmsMessageType.DRAFT -> if (isPersian) "ذخیره‌شده" else "Saved"
                    else -> if (isPersian) "ثبت‌شده" else "Recorded"
                }
            }
        }
    }

    val matchedSim = remember(activeSims, message.subscriptionId) {
        if (message.subscriptionId >= 0) {
            activeSims.firstOrNull { it.subscriptionId == message.subscriptionId }
        } else {
            null
        }
    }

    val simLabel = remember(matchedSim, message.subscriptionId, isPersian) {
        if (matchedSim != null) {
            val slot = PhoneNumberUtilsExt.localizeDigits((matchedSim.slotIndex + 1).toString(), isPersian)
            val carrier = matchedSim.displayName.ifBlank { matchedSim.carrierName }
            if (carrier.isNotBlank()) {
                if (isPersian) "سیم‌کارت $slot · $carrier" else "SIM $slot · $carrier"
            } else {
                if (isPersian) "سیم‌کارت $slot" else "SIM $slot"
            }
        } else {
            null
        }
    }

    val dateTimeText = remember(message.dateMillis, isPersian) {
        JalaliCalendar.formatFullDateTime(message.dateMillis, isPersian)
    }

    val lengthInfo = remember(message.body) {
        SmsClassifier.calculateLengthInfo(message.body)
    }

    val lengthText = remember(message.body.length, lengthInfo, isPersian) {
        val charCount = PhoneNumberUtilsExt.localizeDigits(message.body.length.toString(), isPersian)
        val parts = PhoneNumberUtilsExt.localizeDigits(lengthInfo.segmentCount.toString(), isPersian)
        val encoding = if (lengthInfo.isUnicode) {
            if (isPersian) "یونیکد" else "Unicode"
        } else {
            "GSM-7"
        }
        if (isPersian) {
            "$charCount نویسه · $parts بخش ($encoding)"
        } else {
            val partWord = if (lengthInfo.segmentCount == 1) "part" else "parts"
            "$charCount chars · $parts $partWord ($encoding)"
        }
    }

    val displayAddress = message.address.trim()
    val hasDistinctName = contactName.isNotBlank() &&
        contactName.trim() != displayAddress

    val formattedDetailsSummary = remember(
        typeLabel, contactName, displayAddress, hasDistinctName,
        dateTimeText, statusLabel, simLabel, lengthText, message.body, isPersian
    ) {
        buildString {
            appendLine(if (isPersian) "نوع: $typeLabel" else "Type: $typeLabel")
            val partyLabel = if (isIncoming) {
                if (isPersian) "فرستنده" else "From"
            } else {
                if (isPersian) "گیرنده" else "To"
            }
            val partyValue = if (hasDistinctName) "$contactName ($displayAddress)" else displayAddress
            appendLine("$partyLabel: $partyValue")
            appendLine(if (isPersian) "تاریخ: $dateTimeText" else "Date: $dateTimeText")
            appendLine(if (isPersian) "وضعیت: $statusLabel" else "Status: $statusLabel")
            if (simLabel != null) {
                appendLine(if (isPersian) "سیم‌کارت: $simLabel" else "SIM: $simLabel")
            }
            appendLine(if (isPersian) "طول: $lengthText" else "Length: $lengthText")
            appendLine()
            append(message.body)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp,
            border = BorderStroke(
                width = 0.8.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 460.dp)
                .testTag("message_details_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .padding(9.dp)
                                .size(22.dp)
                        )
                    }
                    Text(
                        text = if (isPersian) "جزئیات پیامک" else "Message details",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (message.type == SmsMessageType.FAILED || message.deliveryStatus == DeliveryStatus.FAILED) {
                            MaterialTheme.colorScheme.errorContainer
                        } else if (isIncoming) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        }
                    ) {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (message.type == SmsMessageType.FAILED || message.deliveryStatus == DeliveryStatus.FAILED) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else if (isIncoming) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                // Scrollable metadata card + message body preview
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            width = 0.7.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            DetailInfoRow(
                                label = if (isPersian) "نوع" else "Type",
                                value = typeLabel
                            )
                            DetailRowDivider()
                            DetailInfoRow(
                                label = if (isIncoming) {
                                    if (isPersian) "فرستنده" else "From"
                                } else {
                                    if (isPersian) "گیرنده" else "To"
                                },
                                value = if (hasDistinctName) contactName else displayAddress,
                                secondaryLtrValue = if (hasDistinctName) displayAddress else null,
                                forceValueLtr = !hasDistinctName
                            )
                            DetailRowDivider()
                            DetailInfoRow(
                                label = if (isPersian) "تاریخ و زمان" else "Date & time",
                                value = dateTimeText
                            )
                            DetailRowDivider()
                            DetailInfoRow(
                                label = if (isPersian) "وضعیت" else "Status",
                                value = statusLabel,
                                valueIsError = message.type == SmsMessageType.FAILED ||
                                    message.deliveryStatus == DeliveryStatus.FAILED
                            )
                            if (simLabel != null) {
                                DetailRowDivider()
                                DetailInfoRow(
                                    label = if (isPersian) "سیم‌کارت" else "SIM",
                                    value = simLabel
                                )
                            }
                            DetailRowDivider()
                            DetailInfoRow(
                                label = if (isPersian) "طول و تعداد بخش" else "Length",
                                value = lengthText
                            )
                            if (!message.otpCode.isNullOrBlank()) {
                                DetailRowDivider()
                                DetailInfoRow(
                                    label = if (isPersian) "کد تأیید" else "OTP code",
                                    value = message.otpCode,
                                    forceValueLtr = true,
                                    useMonospace = true
                                )
                            }
                            if (message.id > 0L) {
                                DetailRowDivider()
                                DetailInfoRow(
                                    label = if (isPersian) "شناسه پیام" else "Message ID",
                                    value = PhoneNumberUtilsExt.localizeDigits(message.id.toString(), isPersian),
                                    forceValueLtr = true,
                                    subtle = true
                                )
                            }
                        }
                    }

                    // Message body preview
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            width = 0.7.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (isPersian) "متن پیامک" else "Message text",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            val bodyDirection = if (message.body.any { it in '\u0600'..'\u06FF' }) {
                                LayoutDirection.Rtl
                            } else {
                                LayoutDirection.Ltr
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides bodyDirection) {
                                SelectionContainer {
                                    Text(
                                        text = message.body.ifBlank { "—" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { onCopyDetails(formattedDetailsSummary) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("message_details_copy_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                text = if (isPersian) "کپی" else "Copy",
                                maxLines = 1
                            )
                        }
                        if (message.body.isNotBlank()) {
                            TextButton(
                                onClick = onForward,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("message_details_forward_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Forward,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = if (isPersian) "بازارسال" else "Forward",
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    FilledTonalButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("message_details_close_button")
                    ) {
                        Text(
                            text = if (isPersian) "بستن" else "Close",
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRowDivider() {
    HorizontalDivider(
        thickness = 0.6.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        modifier = Modifier.padding(horizontal = 14.dp)
    )
}

@Composable
private fun DetailInfoRow(
    label: String,
    value: String,
    secondaryLtrValue: String? = null,
    forceValueLtr: Boolean = false,
    useMonospace: Boolean = false,
    valueIsError: Boolean = false,
    subtle: Boolean = false
) {
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val valueColor = when {
        valueIsError -> MaterialTheme.colorScheme.error
        subtle -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = labelColor,
            modifier = Modifier.padding(end = 12.dp)
        )
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier.weight(1f, fill = false)
        ) {
            val renderValue: @Composable () -> Unit = {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = if (useMonospace) FontFamily.Monospace else FontFamily.Default
                    ),
                    fontWeight = if (subtle) FontWeight.Normal else FontWeight.Medium,
                    color = valueColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (forceValueLtr) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    renderValue()
                }
            } else {
                renderValue()
            }
            if (!secondaryLtrValue.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = secondaryLtrValue,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
