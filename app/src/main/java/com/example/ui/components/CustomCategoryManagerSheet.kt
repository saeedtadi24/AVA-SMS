package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.NotificationsPaused
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.CategoryAlertMode
import com.example.model.CustomCategoryRule
import com.example.model.SmsCategory
import com.example.util.AppStrings
import com.example.util.LocalAppStrings
import com.example.util.SmartFeatureStrings
import com.example.util.smartFeatureStrings
import java.util.UUID

private val availableIconKeys = listOf(
    "star", "work", "family", "alarm", "bank", "bolt", "shield", "offer", "folder"
)

fun categoryRuleIcon(iconKey: String): ImageVector = when (iconKey) {
    "person" -> Icons.Filled.Person
    "key" -> Icons.Filled.Key
    "bank" -> Icons.Filled.AccountBalance
    "offer" -> Icons.Filled.LocalOffer
    "star" -> Icons.Filled.Star
    "work" -> Icons.Filled.Work
    "family" -> Icons.Filled.Home
    "alarm" -> Icons.Filled.Alarm
    "bolt" -> Icons.Filled.Bolt
    "shield" -> Icons.Filled.Security
    else -> Icons.Filled.Folder
}

fun alertModeIcon(mode: CategoryAlertMode): ImageVector = when (mode) {
    CategoryAlertMode.ALARM -> Icons.Filled.Alarm
    CategoryAlertMode.VIBRATE_ONLY -> Icons.Filled.Vibration
    CategoryAlertMode.SILENT -> Icons.Filled.NotificationsPaused
    CategoryAlertMode.MUTE -> Icons.Filled.NotificationsOff
    CategoryAlertMode.NORMAL -> Icons.Filled.NotificationsActive
}

fun alertModeLabel(mode: CategoryAlertMode, fStrings: SmartFeatureStrings): String = when (mode) {
    CategoryAlertMode.NORMAL -> fStrings.alertNormal
    CategoryAlertMode.ALARM -> fStrings.alertAlarm
    CategoryAlertMode.VIBRATE_ONLY -> fStrings.alertVibrateOnly
    CategoryAlertMode.SILENT -> fStrings.alertSilent
    CategoryAlertMode.MUTE -> fStrings.alertMute
}

fun resolveCategoryRuleLabel(rule: CustomCategoryRule, appStrings: AppStrings): String {
    if (rule.name.isNotBlank()) return rule.name
    val builtIn = runCatching { SmsCategory.valueOf(rule.id) }.getOrNull()
    return if (builtIn != null) appStrings.categoryLabel(builtIn) else rule.id
}

@Composable
fun categoryAccentColor(colorIndex: Int): Color = when (colorIndex % 5) {
    1 -> MaterialTheme.colorScheme.secondary
    2 -> MaterialTheme.colorScheme.tertiary
    3 -> MaterialTheme.colorScheme.error
    4 -> MaterialTheme.colorScheme.inversePrimary
    else -> MaterialTheme.colorScheme.primary
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomCategoryManagerSheet(
    rules: List<CustomCategoryRule>,
    onSaveRule: (CustomCategoryRule) -> Unit,
    onDeleteCustomRule: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val appStrings = LocalAppStrings.current
    val fStrings = remember(appStrings.isPersian) { smartFeatureStrings(appStrings.isPersian) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editingRule by remember { mutableStateOf<CustomCategoryRule?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }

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
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = fStrings.manageCategoriesTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = fStrings.manageCategoriesSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = {
                        isCreatingNew = true
                        editingRule = CustomCategoryRule(
                            id = "custom_${UUID.randomUUID().toString().take(8)}",
                            name = "",
                            isBuiltIn = false,
                            colorIndex = (rules.size) % 5,
                            iconKey = "star",
                            alertMode = CategoryAlertMode.ALARM,
                            showInQuickBar = true,
                            sortOrder = (rules.maxOfOrNull { it.sortOrder } ?: 3) + 1
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("add_custom_category_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(fStrings.addCustomCategory, style = MaterialTheme.typography.labelMedium)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(rules, key = { it.id }) { rule ->
                    val label = resolveCategoryRuleLabel(rule, appStrings)
                    val accent = categoryAccentColor(rule.colorIndex)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (rule.alertMode == CategoryAlertMode.ALARM) {
                                MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                isCreatingNew = false
                                editingRule = rule
                            }
                            .testTag("category_rule_card_${rule.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.16f))
                            ) {
                                Icon(
                                    imageVector = categoryRuleIcon(rule.iconKey),
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                                    ) {
                                        Text(
                                            text = if (rule.isBuiltIn) fStrings.builtInBadge else fStrings.customBadge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = alertModeIcon(rule.alertMode),
                                        contentDescription = null,
                                        tint = if (rule.alertMode == CategoryAlertMode.ALARM) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = alertModeLabel(rule.alertMode, fStrings),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (rule.alertMode == CategoryAlertMode.ALARM) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    if (rule.autoMarkRead) {
                                        Text(
                                            text = "• ${fStrings.categoryAutoMarkRead.take(16)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Switch(
                                checked = rule.showInQuickBar,
                                onCheckedChange = { checked ->
                                    onSaveRule(rule.copy(showInQuickBar = checked))
                                },
                                modifier = Modifier.testTag("category_quickbar_switch_${rule.id}")
                            )

                            IconButton(
                                onClick = {
                                    isCreatingNew = false
                                    editingRule = rule
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Edit,
                                    contentDescription = fStrings.editCategory,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editingRule?.let { target ->
        CategoryRuleEditorDialog(
            initialRule = target,
            isNew = isCreatingNew,
            onSave = { updated ->
                onSaveRule(updated)
                editingRule = null
            },
            onDelete = if (!target.isBuiltIn && !isCreatingNew) {
                {
                    onDeleteCustomRule(target.id)
                    editingRule = null
                }
            } else null,
            onDismiss = { editingRule = null }
        )
    }
}

@Composable
private fun CategoryRuleEditorDialog(
    initialRule: CustomCategoryRule,
    isNew: Boolean,
    onSave: (CustomCategoryRule) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val appStrings = LocalAppStrings.current
    val fStrings = remember(appStrings.isPersian) { smartFeatureStrings(appStrings.isPersian) }
    var name by remember(initialRule.id) {
        mutableStateOf(
            if (initialRule.isBuiltIn) resolveCategoryRuleLabel(initialRule, appStrings)
            else initialRule.name
        )
    }
    var colorIndex by remember(initialRule.id) { mutableIntStateOf(initialRule.colorIndex) }
    var iconKey by remember(initialRule.id) { mutableStateOf(initialRule.iconKey) }
    var keywordsCsv by remember(initialRule.id) { mutableStateOf(initialRule.keywordsCsv) }
    var sendersCsv by remember(initialRule.id) { mutableStateOf(initialRule.sendersCsv) }
    var alertMode by remember(initialRule.id) { mutableStateOf(initialRule.alertMode) }
    var showInQuickBar by remember(initialRule.id) { mutableStateOf(initialRule.showInQuickBar) }
    var autoMarkRead by remember(initialRule.id) { mutableStateOf(initialRule.autoMarkRead) }
    var autoArchive by remember(initialRule.id) { mutableStateOf(initialRule.autoArchive) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(if (isNew) fStrings.addCustomCategory else fStrings.editCategory)
                if (onDelete != null) {
                    IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = appStrings.delete,
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!initialRule.isBuiltIn) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(fStrings.categoryNameLabel) },
                        placeholder = { Text(fStrings.categoryNameHint) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("category_editor_name_input")
                    )
                }

                // Alert Mode selector
                Text(
                    text = fStrings.categoryAlertModeLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CategoryAlertMode.entries.forEach { mode ->
                        FilterChip(
                            selected = alertMode == mode,
                            onClick = { alertMode = mode },
                            leadingIcon = {
                                Icon(
                                    imageVector = alertModeIcon(mode),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(alertModeLabel(mode, fStrings)) },
                            modifier = Modifier.testTag("alert_mode_chip_${mode.name.lowercase()}")
                        )
                    }
                }
                if (alertMode == CategoryAlertMode.ALARM) {
                    Text(
                        text = fStrings.alertAlarmDesc,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                // Auto-match rules
                OutlinedTextField(
                    value = keywordsCsv,
                    onValueChange = { keywordsCsv = it },
                    label = { Text(fStrings.categoryKeywordsLabel) },
                    placeholder = { Text(fStrings.categoryKeywordsHint) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sendersCsv,
                    onValueChange = { sendersCsv = it },
                    label = { Text(fStrings.categorySendersLabel) },
                    placeholder = { Text(fStrings.categorySendersHint) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                // Color & Icon pickers for custom categories
                if (!initialRule.isBuiltIn) {
                    Text(
                        text = fStrings.categoryIconLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        availableIconKeys.forEachIndexed { idx, key ->
                            val selected = iconKey == key
                            val tint = categoryAccentColor(colorIndex)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) tint.copy(alpha = 0.22f)
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    )
                                    .clickable {
                                        iconKey = key
                                        colorIndex = idx % 5
                                    }
                            ) {
                                Icon(
                                    imageVector = categoryRuleIcon(key),
                                    contentDescription = key,
                                    tint = if (selected) tint else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                RuleSwitchRow(
                    label = fStrings.categoryShowInQuickBar,
                    checked = showInQuickBar,
                    onCheckedChange = { showInQuickBar = it }
                )
                RuleSwitchRow(
                    label = fStrings.categoryAutoMarkRead,
                    checked = autoMarkRead,
                    onCheckedChange = { autoMarkRead = it }
                )
                RuleSwitchRow(
                    label = fStrings.categoryAutoArchive,
                    checked = autoArchive,
                    onCheckedChange = { autoArchive = it }
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = initialRule.isBuiltIn || name.trim().isNotEmpty(),
                onClick = {
                    onSave(
                        initialRule.copy(
                            name = if (initialRule.isBuiltIn) initialRule.name else name.trim(),
                            colorIndex = colorIndex,
                            iconKey = iconKey,
                            keywordsCsv = keywordsCsv.trim(),
                            sendersCsv = sendersCsv.trim(),
                            alertMode = alertMode,
                            showInQuickBar = showInQuickBar,
                            autoMarkRead = autoMarkRead,
                            autoArchive = autoArchive
                        )
                    )
                },
                modifier = Modifier.testTag("save_category_rule_button")
            ) {
                Text(appStrings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(appStrings.cancel)
            }
        }
    )
}

@Composable
private fun RuleSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
