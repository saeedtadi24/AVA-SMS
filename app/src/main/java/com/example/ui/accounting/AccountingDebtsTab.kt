package com.example.ui.accounting

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.accounting.AccountingRepository
import com.example.model.AccountingUiState
import com.example.model.BankCurrencyUnit
import com.example.model.DebtRecord
import com.example.model.DebtRecordType
import com.example.model.FinanceAccount
import com.example.ui.components.EmptyStateView
import com.example.util.AccountingStrings
import com.example.util.JalaliCalendar
import com.example.util.OfflineSmsAnalyzer
import com.example.util.PhoneNumberUtilsExt
import com.example.util.SmartFeatureStrings

private enum class DebtSubTab {
    PAYABLE,
    RECEIVABLE,
    CHECKS
}

@Composable
fun AccountingDebtsTab(
    state: AccountingUiState,
    currencyUnit: BankCurrencyUnit,
    aStrings: AccountingStrings,
    fStrings: SmartFeatureStrings,
    onSaveDebt: (DebtRecord) -> Unit,
    onSetDebtSettled: (record: DebtRecord, settled: Boolean, postVoucherAccountId: String?) -> Unit,
    onDeleteDebt: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val unitLabel = currencyUnitLabel(currencyUnit, fStrings)
    val nowMillis = remember { System.currentTimeMillis() }

    var activeSubTab by remember { mutableStateOf(DebtSubTab.PAYABLE) }
    var editingDebt by remember { mutableStateOf<DebtRecord?>(null) }
    var isNewDebtDialog by remember { mutableStateOf(false) }
    var settlingDebt by remember { mutableStateOf<DebtRecord?>(null) }

    val pendingPayablesRial = remember(state.debts) {
        state.debts
            .filter { !it.isSettled && it.type != DebtRecordType.RECEIVABLE }
            .sumOf { it.amountRial }
    }
    val pendingReceivablesRial = remember(state.debts) {
        state.debts
            .filter { !it.isSettled && it.type == DebtRecordType.RECEIVABLE }
            .sumOf { it.amountRial }
    }

    val filteredDebts = remember(state.debts, activeSubTab) {
        val list = when (activeSubTab) {
            DebtSubTab.PAYABLE -> state.debts.filter {
                it.type == DebtRecordType.DEBT || it.type == DebtRecordType.INSTALLMENT
            }
            DebtSubTab.RECEIVABLE -> state.debts.filter { it.type == DebtRecordType.RECEIVABLE }
            DebtSubTab.CHECKS -> state.debts.filter { it.type == DebtRecordType.CHECK }
        }
        list.sortedWith(compareBy<DebtRecord> { it.isSettled }.thenBy { it.dueDateMillis })
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Summary Strip
        item(key = "debts_summary") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DebtSummaryMiniCard(
                    title = aStrings.debtsTabPayable,
                    amountRial = pendingPayablesRial,
                    currencyUnit = currencyUnit,
                    unitLabel = unitLabel,
                    isPersian = aStrings.isPersian,
                    accent = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
                DebtSummaryMiniCard(
                    title = aStrings.debtsTabReceivable,
                    amountRial = pendingReceivablesRial,
                    currencyUnit = currencyUnit,
                    unitLabel = unitLabel,
                    isPersian = aStrings.isPersian,
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Sub-tab Filter + Add Button
        item(key = "debts_controls") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = activeSubTab == DebtSubTab.PAYABLE,
                        onClick = { activeSubTab = DebtSubTab.PAYABLE },
                        label = { Text(aStrings.debtsTabPayable) },
                        modifier = Modifier.testTag("debts_tab_payable")
                    )
                    FilterChip(
                        selected = activeSubTab == DebtSubTab.RECEIVABLE,
                        onClick = { activeSubTab = DebtSubTab.RECEIVABLE },
                        label = { Text(aStrings.debtsTabReceivable) },
                        modifier = Modifier.testTag("debts_tab_receivable")
                    )
                    FilterChip(
                        selected = activeSubTab == DebtSubTab.CHECKS,
                        onClick = { activeSubTab = DebtSubTab.CHECKS },
                        label = { Text(aStrings.debtsTabChecks) },
                        modifier = Modifier.testTag("debts_tab_checks")
                    )
                }
            }
            Spacer(modifier = Modifier.size(6.dp))
            FilledTonalButton(
                onClick = {
                    editingDebt = null
                    isNewDebtDialog = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
                    .testTag("acc_add_debt_btn")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(aStrings.addDebtButton)
            }
        }

        if (filteredDebts.isEmpty()) {
            item(key = "debts_empty") {
                EmptyStateView(
                    icon = Icons.Filled.EventNote,
                    title = aStrings.debtsEmptyTitle,
                    subtitle = aStrings.debtsEmptySubtitle,
                    modifier = Modifier.padding(top = 18.dp)
                )
            }
        } else {
            items(filteredDebts, key = { it.id }) { debt ->
                DebtRecordCard(
                    record = debt,
                    nowMillis = nowMillis,
                    currencyUnit = currencyUnit,
                    unitLabel = unitLabel,
                    aStrings = aStrings,
                    onEdit = {
                        editingDebt = debt
                        isNewDebtDialog = false
                    },
                    onSettleClick = {
                        if (debt.isSettled) {
                            onSetDebtSettled(debt, false, null)
                        } else {
                            settlingDebt = debt
                        }
                    },
                    onDelete = { onDeleteDebt(debt.id) }
                )
            }
        }
    }

    if (isNewDebtDialog || editingDebt != null) {
        val defaultType = when (activeSubTab) {
            DebtSubTab.PAYABLE -> DebtRecordType.INSTALLMENT
            DebtSubTab.RECEIVABLE -> DebtRecordType.RECEIVABLE
            DebtSubTab.CHECKS -> DebtRecordType.CHECK
        }
        DebtEditorDialog(
            initial = editingDebt,
            defaultType = defaultType,
            currencyUnit = currencyUnit,
            unitLabel = unitLabel,
            aStrings = aStrings,
            onSave = { saved ->
                onSaveDebt(saved)
                editingDebt = null
                isNewDebtDialog = false
            },
            onDismiss = {
                editingDebt = null
                isNewDebtDialog = false
            }
        )
    }

    settlingDebt?.let { record ->
        SettleDebtDialog(
            record = record,
            accounts = state.accounts,
            currencyUnit = currencyUnit,
            unitLabel = unitLabel,
            aStrings = aStrings,
            onConfirm = { accountIdOrNull ->
                onSetDebtSettled(record, true, accountIdOrNull)
                settlingDebt = null
            },
            onDismiss = { settlingDebt = null }
        )
    }
}

@Composable
private fun DebtSummaryMiniCard(
    title: String,
    amountRial: Long,
    currencyUnit: BankCurrencyUnit,
    unitLabel: String,
    isPersian: Boolean,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = accent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${OfflineSmsAnalyzer.formatCurrencyAmount(amountRial, currencyUnit, isPersian)} $unitLabel",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DebtRecordCard(
    record: DebtRecord,
    nowMillis: Long,
    currencyUnit: BankCurrencyUnit,
    unitLabel: String,
    aStrings: AccountingStrings,
    onEdit: () -> Unit,
    onSettleClick: () -> Unit,
    onDelete: () -> Unit
) {
    val isOverdue = !record.isSettled && record.dueDateMillis < nowMillis
    val isReceivable = record.type == DebtRecordType.RECEIVABLE
    val typeLabel = when (record.type) {
        DebtRecordType.DEBT -> aStrings.debtTypeDebt
        DebtRecordType.INSTALLMENT -> aStrings.debtTypeInstallment
        DebtRecordType.RECEIVABLE -> aStrings.debtTypeReceivable
        DebtRecordType.CHECK -> aStrings.debtTypeCheck
    }
    val amountColor = when {
        record.isSettled -> MaterialTheme.colorScheme.onSurfaceVariant
        isReceivable -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.error
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (isOverdue) 1.5.dp else 1.dp,
            color = if (isOverdue) MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("debt_card_${record.id}")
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
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = typeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (isOverdue) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = aStrings.overdueBadge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    } else if (record.isSettled) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = aStrings.settledBadge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "${OfflineSmsAnalyzer.formatCurrencyAmount(record.amountRial, currencyUnit, aStrings.isPersian)} $unitLabel",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = amountColor
                )
            }

            Text(
                text = record.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (record.counterparty.isNotBlank()) {
                    Text(
                        text = record.counterparty,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = if (isOverdue) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = JalaliCalendar.formatShortDate(record.dueDateMillis, aStrings.isPersian),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isOverdue) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (record.checkNumber.isNotBlank()) {
                Text(
                    text = "${aStrings.checkNumberLabel}: ${PhoneNumberUtilsExt.localizeDigits(record.checkNumber, aStrings.isPersian)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (record.note.isNotBlank()) {
                Text(
                    text = record.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = aStrings.saveAction,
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
                if (record.isSettled) {
                    OutlinedButton(
                        onClick = onSettleClick,
                        modifier = Modifier.heightIn(min = 40.dp)
                    ) {
                        Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(aStrings.unsettleAction, style = MaterialTheme.typography.labelMedium)
                    }
                } else {
                    FilledTonalButton(
                        onClick = onSettleClick,
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("debt_settle_btn_${record.id}")
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(aStrings.settleAction, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun DebtEditorDialog(
    initial: DebtRecord?,
    defaultType: DebtRecordType,
    currencyUnit: BankCurrencyUnit,
    unitLabel: String,
    aStrings: AccountingStrings,
    onSave: (DebtRecord) -> Unit,
    onDismiss: () -> Unit
) {
    var type by remember { mutableStateOf(initial?.type ?: defaultType) }
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var counterparty by remember { mutableStateOf(initial?.counterparty.orEmpty()) }
    var amountText by remember {
        mutableStateOf(initial?.let { rialToEditableInput(it.amountRial, currencyUnit) }.orEmpty())
    }
    var checkNumber by remember { mutableStateOf(initial?.checkNumber.orEmpty()) }
    var note by remember { mutableStateOf(initial?.note.orEmpty()) }
    var dueDateMillis by remember {
        mutableLongStateOf(initial?.dueDateMillis ?: (System.currentTimeMillis() + 7L * 86_400_000L))
    }

    val parsedAmount = parseUserAmountToRial(amountText, currencyUnit)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = aStrings.addDebtButton,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val types = listOf(
                        DebtRecordType.INSTALLMENT to aStrings.debtTypeInstallment,
                        DebtRecordType.DEBT to aStrings.debtTypeDebt,
                        DebtRecordType.RECEIVABLE to aStrings.debtTypeReceivable,
                        DebtRecordType.CHECK to aStrings.debtTypeCheck
                    )
                    items(types) { (t, label) ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(aStrings.titleLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("debt_title_input")
                )

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("${aStrings.amountLabel} ($unitLabel)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("debt_amount_input")
                )

                OutlinedTextField(
                    value = counterparty,
                    onValueChange = { counterparty = it },
                    label = { Text(aStrings.counterpartyLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (type == DebtRecordType.CHECK) {
                    OutlinedTextField(
                        value = checkNumber,
                        onValueChange = { checkNumber = it },
                        label = { Text(aStrings.checkNumberLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Due date picker chips + +/- day adjust
                Text(
                    text = "${aStrings.dueInDaysLabel}: ${JalaliCalendar.formatShortDate(dueDateMillis, aStrings.isPersian)}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val now = System.currentTimeMillis()
                    val presets = listOf(
                        aStrings.dueToday to now,
                        aStrings.dueIn7d to (now + 7L * 86_400_000L),
                        aStrings.dueIn15d to (now + 15L * 86_400_000L),
                        aStrings.dueIn30d to (now + 30L * 86_400_000L)
                    )
                    items(presets) { (label, ts) ->
                        FilterChip(
                            selected = JalaliCalendar.isSameDay(dueDateMillis, ts),
                            onClick = { dueDateMillis = ts },
                            label = { Text(label) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { dueDateMillis -= 86_400_000L },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(if (aStrings.isPersian) "۱ روز قبل" else "-1 day")
                    }
                    OutlinedButton(
                        onClick = { dueDateMillis += 86_400_000L },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(if (aStrings.isPersian) "۱ روز بعد" else "+1 day")
                    }
                    OutlinedButton(
                        onClick = { dueDateMillis += 30L * 86_400_000L },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(if (aStrings.isPersian) "+۱ ماه" else "+30d")
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(aStrings.noteLabel) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = title.trim().isNotEmpty() && parsedAmount != null && parsedAmount > 0L,
                onClick = {
                    val amt = parsedAmount ?: return@Button
                    onSave(
                        DebtRecord(
                            id = initial?.id ?: 0L,
                            type = type,
                            title = title.trim(),
                            counterparty = counterparty.trim(),
                            amountRial = amt,
                            dueDateMillis = dueDateMillis,
                            note = note.trim(),
                            checkNumber = if (type == DebtRecordType.CHECK) checkNumber.trim() else "",
                            isSettled = initial?.isSettled ?: false,
                            settledAtMillis = initial?.settledAtMillis,
                            createdAtMillis = initial?.createdAtMillis ?: System.currentTimeMillis()
                        )
                    )
                },
                modifier = Modifier.testTag("debt_save_btn")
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
}

@Composable
private fun SettleDebtDialog(
    record: DebtRecord,
    accounts: List<FinanceAccount>,
    currencyUnit: BankCurrencyUnit,
    unitLabel: String,
    aStrings: AccountingStrings,
    onConfirm: (postVoucherAccountId: String?) -> Unit,
    onDismiss: () -> Unit
) {
    var postVoucher by remember { mutableStateOf(true) }
    var selectedAccountId by remember {
        mutableStateOf(accounts.firstOrNull()?.id ?: AccountingRepository.DEFAULT_CASH_ACCOUNT_ID)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = aStrings.settleDialogTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${record.title} — ${OfflineSmsAnalyzer.formatCurrencyAmount(record.amountRial, currencyUnit, aStrings.isPersian)} $unitLabel",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (postVoucher) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { postVoucher = true }
                        .padding(12.dp)
                ) {
                    Text(
                        text = aStrings.settlePostVoucherOption,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (postVoucher) FontWeight.Bold else FontWeight.Normal
                    )
                }

                if (postVoucher && accounts.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(accounts, key = { it.id }) { acc ->
                            FilterChip(
                                selected = selectedAccountId == acc.id,
                                onClick = { selectedAccountId = acc.id },
                                label = { Text(acc.name) }
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (!postVoucher) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { postVoucher = false }
                        .padding(12.dp)
                ) {
                    Text(
                        text = aStrings.settleMarkOnlyOption,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (!postVoucher) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(if (postVoucher) selectedAccountId else null) },
                modifier = Modifier.testTag("settle_confirm_btn")
            ) {
                Text(aStrings.settleAction)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(aStrings.cancelAction)
            }
        }
    )
}
