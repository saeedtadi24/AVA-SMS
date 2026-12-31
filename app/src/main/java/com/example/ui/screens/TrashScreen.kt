package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.TrashMessageItem
import com.example.util.JalaliCalendar
import com.example.util.LocalAppStrings
import com.example.util.PhoneNumberUtilsExt
import kotlin.math.ceil

val TRASH_RETENTION_DAY_OPTIONS = listOf(7, 14, 30, 60, 90)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TrashScreen(
    items: List<TrashMessageItem>,
    autoDeleteEnabled: Boolean,
    retentionDays: Int,
    isDefaultSmsApp: Boolean,
    onAutoDeleteChange: (Boolean) -> Unit,
    onRetentionDaysChange: (Int) -> Unit,
    onRestoreItem: (TrashMessageItem) -> Unit,
    onRestoreGroup: (String) -> Unit,
    onDeleteForever: (Long) -> Unit,
    onEmptyTrash: () -> Unit,
    onBack: () -> Unit,
    lockedConversationKeys: Set<String> = emptySet(),
    showBackButton: Boolean = true,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = showBackButton, onBack = onBack)
    val isPersian = LocalAppStrings.current.isPersian
    var showEmptyConfirm by remember { mutableStateOf(false) }
    var itemToDeleteForever by remember { mutableStateOf<TrashMessageItem?>(null) }
    var showRetentionSheet by remember { mutableStateOf(false) }

    // Group counts so deleted multi-message threads offer "Restore All"
    val groupCounts = remember(items) {
        items.groupingBy { it.trashGroupId }.eachCount()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                navigationIcon = {
                    if (showBackButton) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("trash_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = if (isPersian) "بازگشت" else "Back"
                            )
                        }
                    }
                },
                title = {
                    Column {
                        Text(
                            text = if (isPersian) "سطل زباله" else "Trash",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        if (items.isNotEmpty()) {
                            val countStr = PhoneNumberUtilsExt.localizeDigits(items.size.toString(), isPersian)
                            Text(
                                text = if (isPersian) "$countStr پیامک در سطل زباله" else "$countStr message(s) in trash",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showRetentionSheet = true },
                        modifier = Modifier.testTag("trash_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoDelete,
                            contentDescription = if (isPersian) "تنظیم زمان حذف خودکار" else "Auto-delete settings"
                        )
                    }
                    if (items.isNotEmpty()) {
                        IconButton(
                            onClick = { showEmptyConfirm = true },
                            modifier = Modifier.testTag("trash_empty_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = if (isPersian) "خالی کردن سطل زباله" else "Empty trash",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("trash_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "trash_retention_banner") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            val daysText = PhoneNumberUtilsExt.localizeDigits(retentionDays.toString(), isPersian)
                            Text(
                                text = if (autoDeleteEnabled) {
                                    if (isPersian) "حذف خودکار پس از $daysText روز فعال است"
                                    else "Auto-delete after $daysText days is ON"
                                } else {
                                    if (isPersian) "حذف خودکار خاموش است (فقط حذف دستی)"
                                    else "Auto-delete is OFF (manual delete only)"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = if (isPersian) "پیام‌های حذف‌شده تا قبل از پاک‌سازی کامل قابل بازیابی هستند."
                                else "Deleted messages can be restored before permanent removal.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        TextButton(
                            onClick = { showRetentionSheet = true },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(if (isPersian) "تغییر" else "Edit")
                        }
                    }
                }
            }

            if (items.isEmpty()) {
                item(key = "trash_empty") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 72.dp, horizontal = 24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = if (isPersian) "سطل زباله خالی است" else "Trash is empty",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isPersian) "پیامک‌ها و گفتگوهایی که حذف می‌کنید ابتدا به اینجا منتقل می‌شوند."
                            else "Deleted SMS messages and conversations appear here first.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(items, key = { it.id }) { item ->
                    val groupSize = groupCounts[item.trashGroupId] ?: 1
                    val daysRemaining = if (autoDeleteEnabled && retentionDays > 0) {
                        val expiresAt = item.deletedAtMillis + retentionDays * 86_400_000L
                        val diffMs = (expiresAt - System.currentTimeMillis()).coerceAtLeast(0L)
                        ceil(diffMs / 86_400_000.0).toInt().coerceAtLeast(0)
                    } else null

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = item.displayName.ifBlank { item.address },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (item.isIncoming) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.tertiaryContainer
                                    }
                                ) {
                                    Text(
                                        text = if (item.isIncoming) {
                                            if (isPersian) "دریافتی" else "In"
                                        } else {
                                            if (isPersian) "ارسالی" else "Out"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (item.isIncoming) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            val isLockedItem = PhoneNumberUtilsExt.matchKey(item.address)
                                .let { it.isNotEmpty() && it in lockedConversationKeys }
                            Text(
                                text = if (isLockedItem) {
                                    if (isPersian) "متن پیام به دلیل قفل گفتگو مخفی است"
                                    else "Message content hidden (locked chat)"
                                } else {
                                    item.body
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isLockedItem) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            val deletedStr = JalaliCalendar.formatFullDateTime(item.deletedAtMillis, isPersian)
                            val expiryNote = if (daysRemaining != null) {
                                val remStr = PhoneNumberUtilsExt.localizeDigits(daysRemaining.toString(), isPersian)
                                if (isPersian) " • حذف کامل تا $remStr روز دیگر" else " • $remStr d left"
                            } else ""
                            Text(
                                text = (if (isPersian) "حذف در: $deletedStr" else "Deleted: $deletedStr") + expiryNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { onRestoreItem(item) },
                                    enabled = isDefaultSmsApp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("trash_restore_${item.id}")
                                ) {
                                    Icon(Icons.Filled.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isPersian) "بازیابی" else "Restore")
                                }
                                if (item.wasFromThreadDelete && groupSize > 1) {
                                    TextButton(
                                        onClick = { onRestoreGroup(item.trashGroupId) },
                                        enabled = isDefaultSmsApp,
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        val gs = PhoneNumberUtilsExt.localizeDigits(groupSize.toString(), isPersian)
                                        Text(if (isPersian) "بازیابی کل ($gs)" else "All ($gs)")
                                    }
                                }
                                IconButton(
                                    onClick = { itemToDeleteForever = item },
                                    modifier = Modifier.testTag("trash_delete_forever_${item.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteForever,
                                        contentDescription = if (isPersian) "حذف همیشگی" else "Delete forever",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRetentionSheet) {
        AlertDialog(
            onDismissRequest = { showRetentionSheet = false },
            title = { Text(if (isPersian) "زمان نگهداری در سطل زباله" else "Trash Retention") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isPersian) "حذف خودکار پیام‌های قدیمی" else "Auto-delete old trash",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = autoDeleteEnabled,
                            onCheckedChange = onAutoDeleteChange,
                            modifier = Modifier.testTag("trash_auto_delete_switch")
                        )
                    }
                    if (autoDeleteEnabled) {
                        Text(
                            text = if (isPersian) "پس از چند روز پیامک‌ها برای همیشه پاک شوند؟"
                            else "Permanently delete messages after:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TRASH_RETENTION_DAY_OPTIONS.forEach { days ->
                                val label = if (isPersian) {
                                    val d = PhoneNumberUtilsExt.localizeDigits(days.toString(), true)
                                    if (days == 30) "$d روز (پیش‌فرض)" else "$d روز"
                                } else {
                                    if (days == 30) "$days days (Default)" else "$days days"
                                }
                                FilterChip(
                                    selected = retentionDays == days,
                                    onClick = { onRetentionDaysChange(days) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRetentionSheet = false }) {
                    Text(if (isPersian) "تایید" else "Done")
                }
            }
        )
    }

    if (showEmptyConfirm) {
        AlertDialog(
            onDismissRequest = { showEmptyConfirm = false },
            title = { Text(if (isPersian) "خالی کردن سطل زباله؟" else "Empty Trash?") },
            text = {
                Text(
                    if (isPersian) "تمام پیامک‌های داخل سطل زباله برای همیشه حذف می‌شوند و دیگر قابل بازیابی نیستند."
                    else "All messages in Trash will be permanently deleted and cannot be recovered."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEmptyConfirm = false
                        onEmptyTrash()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(if (isPersian) "حذف همیشگی همه" else "Empty Trash")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyConfirm = false }) {
                    Text(if (isPersian) "انصراف" else "Cancel")
                }
            }
        )
    }

    itemToDeleteForever?.let { item ->
        AlertDialog(
            onDismissRequest = { itemToDeleteForever = null },
            title = { Text(if (isPersian) "حذف همیشگی پیامک؟" else "Delete forever?") },
            text = {
                Text(
                    if (isPersian) "این پیامک برای همیشه از سطل زباله پاک می‌شود و قابل بازیابی نخواهد بود."
                    else "This message will be permanently deleted and cannot be restored."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteForever(item.id)
                        itemToDeleteForever = null
                    }
                ) {
                    Text(
                        if (isPersian) "حذف همیشگی" else "Delete Forever",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToDeleteForever = null }) {
                    Text(if (isPersian) "انصراف" else "Cancel")
                }
            }
        )
    }
}

/**
 * Confirmation dialog shown after activating AVA SMS as the default SMS app when the user
 * previously used Google Messages. Clearly describes what Android allows transferring safely.
 */
@Composable
fun GoogleMessagesMigrationDialog(
    onConfirmImport: (applySwipeDefaults: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val isPersian = LocalAppStrings.current.isPersian
    var applySwipeDefaults by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isPersian) "انتقال تنظیمات از Google Messages؟" else "Import from Google Messages?",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isPersian) {
                        "AVA SMS به‌عنوان برنامه پیش‌فرض پیامک فعال شد. آیا می‌خواهید اطلاعات و تنظیمات قابل دسترسی از Google Messages به‌صورت خودکار منتقل شود؟"
                    } else {
                        "AVA SMS is now your default SMS app. Would you like to import available data and matching settings from Google Messages?"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Text(
                    text = if (isPersian) {
                        "• انتقال گفتگوهای بایگانی‌شده مشترک در سیستم (در صورت پشتیبانی رام/سیستم)\n• انتقال شماره‌های مسدودشده سیستم\n• انتقال پیش‌نویس‌های پیامک ذخیره‌شده\n• همگام‌سازی سیم‌کارت پیش‌فرض پیامک\n• بازخوانی کامل گفتگوها و مخاطبین"
                    } else {
                        "• System-shared archived conversations (when exposed by OS)\n• System blocked numbers list\n• Unsaved SMS drafts\n• Default SMS SIM selection\n• Full conversation & contact sync"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = applySwipeDefaults,
                        onCheckedChange = { applySwipeDefaults = it }
                    )
                    Text(
                        text = if (isPersian) "اعمال ژست‌های سوایپ مشابه پیام‌رسان گوگل (بایگانی/حذف)"
                        else "Apply Google Messages swipe defaults (Archive/Delete)",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Text(
                    text = if (isPersian) {
                        "توجه: به دلیل ایزولاسیون امنیتی اندروید، سطل زباله و برچسب بایگانی داخلیِ خصوصی داخل پایگاه داده Google Messages در دسترس هیچ برنامه دیگری قرار نمی‌گیرد و فقط موارد اشتراکی سیستم منتقل می‌شوند."
                    } else {
                        "Note: Due to Android app sandboxing, Google Messages' private Trash and internal Archive flags cannot be read by other apps—only system-shared data is imported."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmImport(applySwipeDefaults) },
                modifier = Modifier.testTag("google_migration_confirm_btn")
            ) {
                Text(if (isPersian) "انتقال تنظیمات" else "Import Now")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("google_migration_skip_btn")
            ) {
                Text(if (isPersian) "فعلاً نه" else "Not Now")
            }
        }
    )
}
