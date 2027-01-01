package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.util.BackupFormat
import com.example.util.BackupImportReport
import com.example.util.LocalAppStrings
import com.example.util.PhoneNumberUtilsExt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineBackupSheet(
    conversationCount: Int,
    scheduledCount: Int,
    isDefaultSmsApp: Boolean,
    isBusy: Boolean,
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit,
    onImportFile: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isPersian = strings.isPersian
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isPersian) "پشتیبان‌گیری و بازیابی آفلاین" else "Offline backup & restore",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            val convLabel = PhoneNumberUtilsExt.localizeDigits(conversationCount.toString(), isPersian)
            val schLabel = PhoneNumberUtilsExt.localizeDigits(scheduledCount.toString(), isPersian)
            Text(
                text = if (isPersian) {
                    "$convLabel گفتگو و $schLabel پیامک زمان‌بندی‌شده آماده خروجی محلی (بدون اینترنت و بدون نیاز به مجوز حافظه)"
                } else {
                    "$convLabel conversations and $schLabel scheduled messages ready for local export (no internet or storage permission needed)"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (isBusy) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp
                        )
                        Text(
                            text = if (isPersian) "در حال پردازش فایل پشتیبان…" else "Processing backup file…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            BackupActionCard(
                title = if (isPersian) "خروجی کامل JSON" else "Export full JSON",
                subtitle = if (isPersian) {
                    "شامل همه پیامک‌ها، زمان‌های ارسال/تحویل، پیام‌های زمان‌بندی‌شده و دسته‌بندی‌ها"
                } else {
                    "Includes all SMS, sent/delivery times, scheduled messages, and custom categories"
                },
                icon = Icons.Filled.Download,
                tint = MaterialTheme.colorScheme.primary,
                enabled = !isBusy,
                testTag = "backup_export_json_button",
                onClick = onExportJson
            )

            BackupActionCard(
                title = if (isPersian) "خروجی CSV (سازگار با اکسل)" else "Export CSV (Excel compatible)",
                subtitle = if (isPersian) {
                    "فایل جدولی UTF-8 شامل پیامک‌ها و زمان‌بندی‌شده‌ها، قابل باز کردن در Excel"
                } else {
                    "UTF-8 spreadsheet of SMS and scheduled messages, ready for Excel or import"
                },
                icon = Icons.Filled.TableChart,
                tint = MaterialTheme.colorScheme.secondary,
                enabled = !isBusy,
                testTag = "backup_export_csv_button",
                onClick = onExportCsv
            )

            BackupActionCard(
                title = if (isPersian) "بازیابی / ورودی از فایل (JSON / CSV)" else "Import from file (JSON / CSV)",
                subtitle = if (isDefaultSmsApp) {
                    if (isPersian) {
                        "بازیابی پیامک‌ها و زمان‌بندی‌شده‌ها با تشخیص خودکار موارد تکراری"
                    } else {
                        "Restore SMS and scheduled messages with automatic duplicate skipping"
                    }
                } else {
                    if (isPersian) {
                        "برای بازیابی پیامک‌ها، برنامه باید پیامک‌پیش‌فرض باشد (زمان‌بندی‌ها همیشه بازیابی می‌شوند)"
                    } else {
                        "Default SMS role required to restore SMS (scheduled messages always import)"
                    }
                },
                icon = Icons.Filled.UploadFile,
                tint = MaterialTheme.colorScheme.tertiary,
                enabled = !isBusy,
                testTag = "backup_import_file_button",
                onClick = onImportFile
            )
        }
    }
}

@Composable
private fun BackupActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = if (enabled) 0.14f else 0.08f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint.copy(alpha = if (enabled) 1f else 0.45f),
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.5f)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.5f)
                )
            }
        }
    }
}

@Composable
fun BackupImportReportDialog(
    report: BackupImportReport,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isPersian = strings.isPersian
    val formatLabel = if (report.detectedFormat == BackupFormat.JSON) "JSON" else "CSV"

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .widthIn(max = 420.dp)
                .testTag("backup_import_report_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (report.requiresDefaultSmsForMessages) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = if (report.requiresDefaultSmsForMessages) {
                                Icons.Filled.Warning
                            } else {
                                Icons.Filled.CheckCircle
                            },
                            contentDescription = null,
                            tint = if (report.requiresDefaultSmsForMessages) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier
                                .padding(9.dp)
                                .size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isPersian) "گزارش بازیابی ($formatLabel)" else "Import report ($formatLabel)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isPersian) "عملیات خواندن فایل پشتیبان تکمیل شد" else "Backup file processed",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        ReportRow(
                            label = if (isPersian) "پیامک‌های اضافه‌شده" else "SMS imported",
                            value = PhoneNumberUtilsExt.localizeDigits(report.messagesImported.toString(), isPersian)
                        )
                        ReportDivider()
                        ReportRow(
                            label = if (isPersian) "پیامک‌های تکراری ردشده" else "Duplicate SMS skipped",
                            value = PhoneNumberUtilsExt.localizeDigits(report.messagesSkipped.toString(), isPersian)
                        )
                        ReportDivider()
                        ReportRow(
                            label = if (isPersian) "زمان‌بندی‌شده‌های اضافه‌شده" else "Scheduled imported",
                            value = PhoneNumberUtilsExt.localizeDigits(report.scheduledImported.toString(), isPersian)
                        )
                        ReportDivider()
                        ReportRow(
                            label = if (isPersian) "زمان‌بندی‌شده‌های تکراری ردشده" else "Duplicate scheduled skipped",
                            value = PhoneNumberUtilsExt.localizeDigits(report.scheduledSkipped.toString(), isPersian)
                        )
                        if (report.categoriesImported > 0) {
                            ReportDivider()
                            ReportRow(
                                label = if (isPersian) "دسته‌بندی‌های اضافه‌شده" else "Categories imported",
                                value = PhoneNumberUtilsExt.localizeDigits(report.categoriesImported.toString(), isPersian)
                            )
                        }
                        if (report.threadMetaImported > 0) {
                            ReportDivider()
                            ReportRow(
                                label = if (isPersian) "وضعیت گفتگوها" else "Thread states restored",
                                value = PhoneNumberUtilsExt.localizeDigits(report.threadMetaImported.toString(), isPersian)
                            )
                        }
                    }
                }

                if (report.requiresDefaultSmsForMessages) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isPersian) {
                                "برای بازیابی پیامک‌های داخل فایل، ابتدا آوا پیامک را به عنوان برنامه پیش‌فرض پیامک تنظیم کنید."
                            } else {
                                "Set AVA SMS as the default SMS app to restore SMS messages from this backup."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    FilledTonalButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("backup_import_report_close_button")
                    ) {
                        Text(if (isPersian) "تأیید" else "Done")
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportDivider() {
    HorizontalDivider(
        thickness = 0.6.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        modifier = Modifier.padding(horizontal = 14.dp)
    )
}

@Composable
private fun ReportRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
