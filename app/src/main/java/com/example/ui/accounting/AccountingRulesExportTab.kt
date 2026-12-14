package com.example.ui.accounting

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AccountingUiState
import com.example.model.BankCurrencyUnit
import com.example.model.CustomBankSmsRule
import com.example.model.SmsInboxSample
import com.example.util.AccountingEngine
import com.example.util.AccountingStrings
import com.example.util.OfflineSmsAnalyzer
import com.example.util.PhoneNumberUtilsExt
import com.example.util.SmartFeatureStrings
import java.util.UUID

@Composable
fun AccountingRulesExportTab(
    state: AccountingUiState,
    currencyUnit: BankCurrencyUnit,
    ignoredMessageIds: Set<Long>,
    ignoredSenderKeys: Set<String>,
    aStrings: AccountingStrings,
    fStrings: SmartFeatureStrings,
    onSaveBankRule: (CustomBankSmsRule) -> Unit,
    onToggleBankRule: (id: String, enabled: Boolean) -> Unit,
    onDeleteBankRule: (String) -> Unit,
    onRestoreIgnoredSender: (String) -> Unit,
    onClearAllIgnored: () -> Unit,
    onExportCsv: () -> Unit,
    onExportJsonBackup: () -> Unit,
    onImportJsonBackup: () -> Unit,
    modifier: Modifier = Modifier
) {
    var editingRule by remember { mutableStateOf<CustomBankSmsRule?>(null) }
    var isNewRuleDialog by remember { mutableStateOf(false) }
    var showIgnoredManager by remember { mutableStateOf(false) }
    val ignoredTotal = ignoredMessageIds.size + ignoredSenderKeys.size

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Bank SMS Rules Studio Header
        item(key = "rules_header") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = aStrings.bankRulesSectionTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = aStrings.bankRulesSectionSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Built-in engine info banner
        item(key = "built_in_banner") {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = aStrings.builtInBanksNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Add Custom Bank Rule Button
        item(key = "add_rule_btn") {
            FilledTonalButton(
                onClick = {
                    editingRule = null
                    isNewRuleDialog = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("acc_add_bank_rule_btn")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(aStrings.addBankRuleButton)
            }
        }

        if (state.customBankRules.isEmpty()) {
            item(key = "rules_empty") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = aStrings.bankRulesEmptyHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(state.customBankRules, key = { it.id }) { rule ->
                CustomBankRuleCard(
                    rule = rule,
                    aStrings = aStrings,
                    onToggle = { enabled -> onToggleBankRule(rule.id, enabled) },
                    onEdit = {
                        editingRule = rule
                        isNewRuleDialog = false
                    },
                    onDelete = { onDeleteBankRule(rule.id) }
                )
            }
        }

        // 2. Ignored Bank SMS / Senders Manager
        if (ignoredTotal > 0) {
            item(key = "ignored_manager_card") {
                val countLoc = PhoneNumberUtilsExt.localizeDigits(ignoredTotal.toString(), aStrings.isPersian)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { showIgnoredManager = true }
                        .testTag("acc_manage_ignored_btn")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Block,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = String.format(fStrings.bankManageIgnoredButtonFormat, countLoc),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.Restore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // 3. Export & Offline Backup Section
        item(key = "export_header") {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = aStrings.exportSectionTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        item(key = "export_csv_card") {
            ExportActionCard(
                icon = Icons.Filled.TableView,
                title = aStrings.exportCsvButton,
                subtitle = aStrings.exportCsvSubtitle,
                onClick = onExportCsv,
                modifier = Modifier.testTag("acc_export_csv_btn")
            )
        }

        item(key = "export_json_card") {
            ExportActionCard(
                icon = Icons.Filled.FileDownload,
                title = aStrings.exportJsonButton,
                subtitle = aStrings.exportJsonSubtitle,
                onClick = onExportJsonBackup,
                modifier = Modifier.testTag("acc_export_json_btn")
            )
        }

        item(key = "import_json_card") {
            ExportActionCard(
                icon = Icons.Filled.FileUpload,
                title = aStrings.importJsonButton,
                subtitle = aStrings.importJsonSubtitle,
                onClick = onImportJsonBackup,
                modifier = Modifier.testTag("acc_import_json_btn")
            )
        }
    }

    if (isNewRuleDialog || editingRule != null) {
        BankRuleEditorDialog(
            initial = editingRule,
            inboxSamples = state.recentInboxSamples,
            currencyUnit = currencyUnit,
            aStrings = aStrings,
            fStrings = fStrings,
            onSave = { saved ->
                onSaveBankRule(saved)
                editingRule = null
                isNewRuleDialog = false
            },
            onDismiss = {
                editingRule = null
                isNewRuleDialog = false
            }
        )
    }

    if (showIgnoredManager) {
        ManageIgnoredBankItemsDialog(
            ignoredMessageCount = ignoredMessageIds.size,
            ignoredSenderKeys = ignoredSenderKeys,
            isPersian = aStrings.isPersian,
            fStrings = fStrings,
            aStrings = aStrings,
            onRestoreSender = onRestoreIgnoredSender,
            onClearAll = {
                onClearAllIgnored()
                showIgnoredManager = false
            },
            onDismiss = { showIgnoredManager = false }
        )
    }
}

@Composable
private fun CustomBankRuleCard(
    rule: CustomBankSmsRule,
    aStrings: AccountingStrings,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val hasRegex = rule.amountRegex.isNotBlank() || rule.depositRegex.isNotBlank() ||
        rule.withdrawalRegex.isNotBlank() || rule.balanceRegex.isNotBlank()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bank_rule_card_${rule.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AccountBalance,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = rule.bankName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = rule.sendersCsv,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = rule.isEnabled,
                    onCheckedChange = onToggle
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (hasRegex) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = "Regex",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = aStrings.editBankRuleTitle,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = aStrings.deleteAction,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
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

@Composable
private fun BankRuleEditorDialog(
    initial: CustomBankSmsRule?,
    inboxSamples: List<SmsInboxSample>,
    currencyUnit: BankCurrencyUnit,
    aStrings: AccountingStrings,
    fStrings: SmartFeatureStrings,
    onSave: (CustomBankSmsRule) -> Unit,
    onDismiss: () -> Unit
) {
    var bankName by remember { mutableStateOf(initial?.bankName.orEmpty()) }
    var sendersCsv by remember { mutableStateOf(initial?.sendersCsv.orEmpty()) }
    var depositKeywordsCsv by remember { mutableStateOf(initial?.depositKeywordsCsv ?: "واریز,بستانکار") }
    var withdrawalKeywordsCsv by remember { mutableStateOf(initial?.withdrawalKeywordsCsv ?: "برداشت,خرید,پرداخت,بدهکار") }
    var amountPrefixCsv by remember { mutableStateOf(initial?.amountPrefixCsv ?: "مبلغ") }
    var balancePrefixCsv by remember { mutableStateOf(initial?.balancePrefixCsv ?: "مانده,موجودی") }
    var defaultCurrency by remember { mutableStateOf(initial?.defaultCurrency ?: BankCurrencyUnit.RIAL) }

    var showAdvancedRegex by remember {
        mutableStateOf(
            initial != null && (
                initial.amountRegex.isNotBlank() ||
                    initial.balanceRegex.isNotBlank() ||
                    initial.depositRegex.isNotBlank() ||
                    initial.withdrawalRegex.isNotBlank() ||
                    initial.excludeRegex.isNotBlank()
                )
        )
    }
    var amountRegex by remember { mutableStateOf(initial?.amountRegex.orEmpty()) }
    var balanceRegex by remember { mutableStateOf(initial?.balanceRegex.orEmpty()) }
    var depositRegex by remember { mutableStateOf(initial?.depositRegex.orEmpty()) }
    var withdrawalRegex by remember { mutableStateOf(initial?.withdrawalRegex.orEmpty()) }
    var excludeRegex by remember { mutableStateOf(initial?.excludeRegex.orEmpty()) }

    var sampleSender by remember { mutableStateOf(initial?.sampleSmsSender.orEmpty()) }
    var sampleBody by remember { mutableStateOf(initial?.sampleSmsBody.orEmpty()) }
    var showSamplePicker by remember { mutableStateOf(false) }

    val draftRule = remember(
        bankName,
        sendersCsv,
        depositKeywordsCsv,
        withdrawalKeywordsCsv,
        amountPrefixCsv,
        balancePrefixCsv,
        defaultCurrency,
        amountRegex,
        balanceRegex,
        depositRegex,
        withdrawalRegex,
        excludeRegex,
        sampleSender,
        sampleBody
    ) {
        CustomBankSmsRule(
            id = initial?.id ?: "rule_${UUID.randomUUID().toString().take(8)}",
            bankName = bankName.trim(),
            sendersCsv = sendersCsv.trim(),
            depositKeywordsCsv = depositKeywordsCsv.trim(),
            withdrawalKeywordsCsv = withdrawalKeywordsCsv.trim(),
            amountPrefixCsv = amountPrefixCsv.trim(),
            balancePrefixCsv = balancePrefixCsv.trim(),
            defaultCurrency = defaultCurrency,
            amountRegex = amountRegex.trim(),
            balanceRegex = balanceRegex.trim(),
            depositRegex = depositRegex.trim(),
            withdrawalRegex = withdrawalRegex.trim(),
            excludeRegex = excludeRegex.trim(),
            sampleSmsBody = sampleBody,
            sampleSmsSender = sampleSender,
            isEnabled = initial?.isEnabled ?: true,
            createdAtMillis = initial?.createdAtMillis ?: System.currentTimeMillis()
        )
    }

    val liveTest = remember(draftRule, sampleSender, sampleBody) {
        if (sampleBody.isBlank()) null
        else AccountingEngine.testCustomBankRule(draftRule, sampleSender, sampleBody)
    }

    val unitLabel = currencyUnitLabel(currencyUnit, fStrings)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = aStrings.editBankRuleTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Pick Real SMS Sample Button
                OutlinedButton(
                    onClick = { showSamplePicker = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bank_rule_pick_sample_btn")
                ) {
                    Icon(Icons.Filled.MarkEmailRead, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(aStrings.pickInboxSampleButton)
                }

                // Sample Sender & Body for live testing
                OutlinedTextField(
                    value = sampleSender,
                    onValueChange = { sampleSender = it },
                    label = { Text(aStrings.sampleSenderLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sampleBody,
                    onValueChange = { sampleBody = it },
                    label = { Text(aStrings.sampleBodyLabel) },
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bank_rule_sample_body")
                )

                // Live Extraction Preview Card
                if (liveTest != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (liveTest.matched) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bank_rule_live_preview")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (liveTest.matched) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (liveTest.matched) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (liveTest.matched) aStrings.liveTestMatched else aStrings.liveTestTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (liveTest.matched && liveTest.amountRial != null) {
                                val typeLabel = if (liveTest.isDeposit == true) fStrings.bankDepositLabel else fStrings.bankWithdrawalLabel
                                val amtText = OfflineSmsAnalyzer.formatCurrencyAmount(
                                    liveTest.amountRial,
                                    currencyUnit,
                                    aStrings.isPersian
                                )
                                Text(
                                    text = "${liveTest.bankName} • $typeLabel: $amtText $unitLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                liveTest.balanceRial?.let { bal ->
                                    val balText = OfflineSmsAnalyzer.formatCurrencyAmount(bal, currencyUnit, aStrings.isPersian)
                                    Text(
                                        text = "${aStrings.liveTestBalanceLabel}: $balText $unitLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                Text(
                                    text = liveTest.errorMessage ?: aStrings.liveTestNotMatched,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()

                // Guided Simple Fields
                OutlinedTextField(
                    value = bankName,
                    onValueChange = { bankName = it },
                    label = { Text(aStrings.bankNameLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bank_rule_name_input")
                )
                OutlinedTextField(
                    value = sendersCsv,
                    onValueChange = { sendersCsv = it },
                    label = { Text(aStrings.bankSendersLabel) },
                    placeholder = { Text(aStrings.bankSendersHint) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bank_rule_senders_input")
                )
                OutlinedTextField(
                    value = depositKeywordsCsv,
                    onValueChange = { depositKeywordsCsv = it },
                    label = { Text(aStrings.depositKeywordsLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = withdrawalKeywordsCsv,
                    onValueChange = { withdrawalKeywordsCsv = it },
                    label = { Text(aStrings.withdrawalKeywordsLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountPrefixCsv,
                    onValueChange = { amountPrefixCsv = it },
                    label = { Text(aStrings.amountPrefixLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = balancePrefixCsv,
                    onValueChange = { balancePrefixCsv = it },
                    label = { Text(aStrings.balancePrefixLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Default Currency Unit for this bank
                Text(
                    text = aStrings.defaultCurrencyLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = defaultCurrency == BankCurrencyUnit.RIAL,
                        onClick = { defaultCurrency = BankCurrencyUnit.RIAL },
                        label = { Text(fStrings.bankRialUnit) }
                    )
                    FilterChip(
                        selected = defaultCurrency == BankCurrencyUnit.TOMAN,
                        onClick = { defaultCurrency = BankCurrencyUnit.TOMAN },
                        label = { Text(fStrings.bankTomanUnit) }
                    )
                }

                // Expandable Advanced Regex Mode
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showAdvancedRegex = !showAdvancedRegex }
                        .testTag("bank_rule_advanced_toggle")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(
                                text = aStrings.advancedRegexToggle,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Icon(
                            imageVector = if (showAdvancedRegex) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null
                        )
                    }
                }

                if (showAdvancedRegex) {
                    OutlinedTextField(
                        value = amountRegex,
                        onValueChange = { amountRegex = it },
                        label = { Text(aStrings.amountRegexLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = balanceRegex,
                        onValueChange = { balanceRegex = it },
                        label = { Text(aStrings.balanceRegexLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = depositRegex,
                        onValueChange = { depositRegex = it },
                        label = { Text(aStrings.depositRegexLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = withdrawalRegex,
                        onValueChange = { withdrawalRegex = it },
                        label = { Text(aStrings.withdrawalRegexLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = excludeRegex,
                        onValueChange = { excludeRegex = it },
                        label = { Text(aStrings.excludeRegexLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = bankName.trim().isNotEmpty() && sendersCsv.trim().isNotEmpty(),
                onClick = { onSave(draftRule) },
                modifier = Modifier.testTag("bank_rule_save_btn")
            ) {
                Text(aStrings.saveAction)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(aStrings.cancelAction)
            }
        }
    )

    if (showSamplePicker) {
        InboxSamplePickerDialog(
            samples = inboxSamples,
            aStrings = aStrings,
            fStrings = fStrings,
            onSelect = { sample ->
                sampleSender = sample.address
                sampleBody = sample.body
                if (sendersCsv.isBlank()) {
                    sendersCsv = sample.address
                }
                showSamplePicker = false
            },
            onDismiss = { showSamplePicker = false }
        )
    }
}

@Composable
private fun InboxSamplePickerDialog(
    samples: List<SmsInboxSample>,
    aStrings: AccountingStrings,
    fStrings: SmartFeatureStrings,
    onSelect: (SmsInboxSample) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(samples, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) samples.take(60)
        else samples.filter {
            it.address.lowercase().contains(q) || it.body.lowercase().contains(q)
        }.take(60)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = aStrings.pickInboxSampleButton,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(fStrings.bankSearchPlaceholder) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    items(filtered, key = { it.messageId }) { sample ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelect(sample) }
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = sample.address,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = sample.body,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(aStrings.cancelAction)
            }
        }
    )
}

@Composable
private fun ManageIgnoredBankItemsDialog(
    ignoredMessageCount: Int,
    ignoredSenderKeys: Set<String>,
    isPersian: Boolean,
    fStrings: SmartFeatureStrings,
    aStrings: AccountingStrings,
    onRestoreSender: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val msgCountLoc = PhoneNumberUtilsExt.localizeDigits(ignoredMessageCount.toString(), isPersian)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = fStrings.bankManageIgnoredTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (ignoredMessageCount > 0) {
                    Text(
                        text = String.format(fStrings.bankManageIgnoredMessagesCountFormat, msgCountLoc),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (ignoredSenderKeys.isNotEmpty()) {
                    Text(
                        text = fStrings.bankManageIgnoredSendersHeader,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    ignoredSenderKeys.forEach { senderKey ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = senderKey,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { onRestoreSender(senderKey) }) {
                                Text(fStrings.restoreActionLabel)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onClearAll) {
                Text(fStrings.bankClearAllIgnoredButton)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(aStrings.cancelAction)
            }
        }
    )
}
