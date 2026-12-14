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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import com.example.model.AccountingPeriodFilter
import com.example.model.AccountingUiState
import com.example.model.BankCurrencyUnit
import com.example.model.FinanceAccount
import com.example.model.FinanceCategory
import com.example.model.FinanceCategoryKind
import com.example.model.LedgerEntrySource
import com.example.model.LedgerEntryType
import com.example.model.ManualVoucher
import com.example.model.UnifiedLedgerEntry
import com.example.ui.components.EmptyStateView
import com.example.util.AccountingEngine
import com.example.util.AccountingStrings
import com.example.util.JalaliCalendar
import com.example.util.OfflineSmsAnalyzer
import com.example.util.PhoneNumberUtilsExt
import com.example.util.SmartFeatureStrings

@Composable
fun AccountingLedgerTab(
    state: AccountingUiState,
    currencyUnit: BankCurrencyUnit,
    aStrings: AccountingStrings,
    fStrings: SmartFeatureStrings,
    selectedCategoryFilter: String?,
    selectedBankFilter: String?,
    onCategoryFilterChange: (String?) -> Unit,
    onBankFilterChange: (String?) -> Unit,
    onEditManualVoucher: (UnifiedLedgerEntry) -> Unit,
    onDeleteManualVoucher: (Long) -> Unit,
    onAssignSmsCategoryNote: (UnifiedLedgerEntry) -> Unit,
    onOpenOriginalSms: (UnifiedLedgerEntry) -> Unit,
    onIgnoreSmsMessage: (UnifiedLedgerEntry) -> Unit,
    onIgnoreSmsSender: (UnifiedLedgerEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    val unitLabel = currencyUnitLabel(currencyUnit, fStrings)
    var period by remember { mutableStateOf(AccountingPeriodFilter.DAYS_30) }
    var typeFilter by remember { mutableStateOf<LedgerEntryType?>(null) }
    var sourceFilter by remember { mutableStateOf<LedgerEntrySource?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    val categoryById = remember(state.categories) { state.categories.associateBy { it.id } }
    val distinctBanksOrAccounts = remember(state.entries) {
        state.entries.map { it.bankOrAccountName }.filter { it.isNotBlank() }.distinct()
    }

    val filteredEntries = remember(
        state.entries,
        period,
        typeFilter,
        sourceFilter,
        selectedCategoryFilter,
        selectedBankFilter,
        searchQuery
    ) {
        val now = System.currentTimeMillis()
        val nowJalali = JalaliCalendar.toJalali(now)
        val cutoffMillis = when (period) {
            AccountingPeriodFilter.DAYS_7 -> AccountingEngine.startOfDaysAgoMillis(7, now)
            AccountingPeriodFilter.DAYS_30 -> AccountingEngine.startOfDaysAgoMillis(30, now)
            AccountingPeriodFilter.DAYS_90 -> AccountingEngine.startOfDaysAgoMillis(90, now)
            AccountingPeriodFilter.CURRENT_MONTH, AccountingPeriodFilter.ALL -> 0L
        }
        val normQuery = OfflineSmsAnalyzer.normalizeDigits(
            OfflineSmsAnalyzer.normalizePersian(searchQuery.trim())
        ).lowercase()

        state.entries.filter { e ->
            val periodOk = when (period) {
                AccountingPeriodFilter.ALL -> true
                AccountingPeriodFilter.CURRENT_MONTH -> {
                    val j = JalaliCalendar.toJalali(e.dateMillis)
                    j.year == nowJalali.year && j.month == nowJalali.month
                }
                else -> e.dateMillis >= cutoffMillis
            }
            val typeOk = typeFilter == null || e.type == typeFilter
            val srcOk = sourceFilter == null || e.source == sourceFilter
            val catOk = selectedCategoryFilter == null || e.categoryId == selectedCategoryFilter
            val bankOk = selectedBankFilter == null ||
                e.bankOrAccountName.equals(selectedBankFilter, ignoreCase = true) ||
                e.title.equals(selectedBankFilter, ignoreCase = true)
            val queryOk = if (normQuery.isEmpty()) {
                true
            } else {
                val catName = categoryById[e.categoryId]?.localizedName(aStrings.isPersian).orEmpty()
                val hay = OfflineSmsAnalyzer.normalizeDigits(
                    OfflineSmsAnalyzer.normalizePersian(
                        "${e.title} ${e.subtitle} ${e.note} ${e.bankOrAccountName} $catName ${e.amountRial} ${e.amountRial / 10L}"
                    )
                ).lowercase()
                hay.contains(normQuery)
            }
            periodOk && typeOk && srcOk && catOk && bankOk && queryOk
        }
    }

    val filteredIncome = remember(filteredEntries) {
        filteredEntries.filter { it.type == LedgerEntryType.INCOME }.sumOf { it.amountRial }
    }
    val filteredExpense = remember(filteredEntries) {
        filteredEntries.filter { it.type == LedgerEntryType.EXPENSE }.sumOf { it.amountRial }
    }
    val filteredNet = filteredIncome - filteredExpense
    val hasActiveFilters = typeFilter != null || sourceFilter != null ||
        selectedCategoryFilter != null || selectedBankFilter != null || searchQuery.isNotBlank()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Search Input
        item(key = "ledger_search") {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = fStrings.bankSearchPlaceholder,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = fStrings.clearFilters, modifier = Modifier.size(18.dp))
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("acc_ledger_search")
            )
        }

        // Period + Type + Source + Category/Bank Filter Rows
        item(key = "ledger_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val periods = listOf(
                        AccountingPeriodFilter.DAYS_7 to aStrings.period7d,
                        AccountingPeriodFilter.DAYS_30 to aStrings.period30d,
                        AccountingPeriodFilter.DAYS_90 to aStrings.period90d,
                        AccountingPeriodFilter.CURRENT_MONTH to aStrings.periodCurrentMonth,
                        AccountingPeriodFilter.ALL to aStrings.periodAll
                    )
                    items(periods) { (p, label) ->
                        FilterChip(
                            selected = period == p,
                            onClick = { period = p },
                            label = { Text(label) }
                        )
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = typeFilter == null,
                            onClick = { typeFilter = null },
                            label = { Text(fStrings.bankFilterAllTypes) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = typeFilter == LedgerEntryType.INCOME,
                            onClick = { typeFilter = LedgerEntryType.INCOME },
                            label = { Text(aStrings.incomeLabel) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = typeFilter == LedgerEntryType.EXPENSE,
                            onClick = { typeFilter = LedgerEntryType.EXPENSE },
                            label = { Text(aStrings.expenseLabel) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = typeFilter == LedgerEntryType.TRANSFER,
                            onClick = { typeFilter = LedgerEntryType.TRANSFER },
                            label = { Text(aStrings.transferLabel) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = sourceFilter == LedgerEntrySource.BANK_SMS,
                            onClick = {
                                sourceFilter = if (sourceFilter == LedgerEntrySource.BANK_SMS) null else LedgerEntrySource.BANK_SMS
                            },
                            label = { Text(aStrings.sourceSms) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = sourceFilter == LedgerEntrySource.MANUAL,
                            onClick = {
                                sourceFilter = if (sourceFilter == LedgerEntrySource.MANUAL) null else LedgerEntrySource.MANUAL
                            },
                            label = { Text(aStrings.sourceManual) }
                        )
                    }
                }

                if (distinctBanksOrAccounts.isNotEmpty() || state.categories.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (selectedBankFilter != null) {
                            item(key = "active_bank_chip") {
                                FilterChip(
                                    selected = true,
                                    onClick = { onBankFilterChange(null) },
                                    label = { Text(selectedBankFilter) },
                                    trailingIcon = { Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                )
                            }
                        } else {
                            items(distinctBanksOrAccounts.take(8), key = { "b_$it" }) { b ->
                                FilterChip(
                                    selected = false,
                                    onClick = { onBankFilterChange(b) },
                                    label = { Text(b) }
                                )
                            }
                        }
                        if (selectedCategoryFilter != null) {
                            val activeCat = categoryById[selectedCategoryFilter]
                            item(key = "active_cat_chip") {
                                FilterChip(
                                    selected = true,
                                    onClick = { onCategoryFilterChange(null) },
                                    label = { Text(activeCat?.localizedName(aStrings.isPersian) ?: selectedCategoryFilter) },
                                    trailingIcon = { Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Compact Filtered Summary Bar
        item(key = "ledger_summary_bar") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    CompactLedgerMetric(
                        label = aStrings.incomeLabel,
                        value = "+${OfflineSmsAnalyzer.formatCurrencyAmount(filteredIncome, currencyUnit, aStrings.isPersian)}",
                        color = MaterialTheme.colorScheme.primary
                    )
                    CompactLedgerMetric(
                        label = aStrings.expenseLabel,
                        value = "-${OfflineSmsAnalyzer.formatCurrencyAmount(filteredExpense, currencyUnit, aStrings.isPersian)}",
                        color = MaterialTheme.colorScheme.error
                    )
                    val netSign = if (filteredNet > 0L) "+" else ""
                    CompactLedgerMetric(
                        label = aStrings.netFlowLabel,
                        value = "$netSign${OfflineSmsAnalyzer.formatCurrencyAmount(filteredNet, currencyUnit, aStrings.isPersian)}",
                        color = if (filteredNet >= 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        if (filteredEntries.isEmpty()) {
            item(key = "ledger_empty") {
                if (hasActiveFilters && state.entries.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(fStrings.bankNoFilteredResultsTitle, fontWeight = FontWeight.SemiBold)
                            Text(
                                fStrings.bankNoFilteredResultsSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(onClick = {
                                typeFilter = null
                                sourceFilter = null
                                searchQuery = ""
                                onCategoryFilterChange(null)
                                onBankFilterChange(null)
                            }) {
                                Text(fStrings.clearFilters)
                            }
                        }
                    }
                } else {
                    EmptyStateView(
                        title = fStrings.bankNoDataTitle,
                        subtitle = fStrings.bankNoDataSubtitle,
                        icon = Icons.Filled.ReceiptLong
                    )
                }
            }
        } else {
            items(filteredEntries, key = { it.uniqueId }) { entry ->
                val cat = categoryById[entry.categoryId]
                LedgerEntryRowCard(
                    entry = entry,
                    category = cat,
                    currencyUnit = currencyUnit,
                    unitLabel = unitLabel,
                    aStrings = aStrings,
                    fStrings = fStrings,
                    onTapCategoryPill = {
                        if (entry.source == LedgerEntrySource.BANK_SMS) {
                            onAssignSmsCategoryNote(entry)
                        } else {
                            onEditManualVoucher(entry)
                        }
                    },
                    onEditManual = { onEditManualVoucher(entry) },
                    onDeleteManual = { entry.manualVoucherId?.let(onDeleteManualVoucher) },
                    onOpenOriginalSms = { onOpenOriginalSms(entry) },
                    onIgnoreSmsMessage = { onIgnoreSmsMessage(entry) },
                    onIgnoreSmsSender = { onIgnoreSmsSender(entry) }
                )
            }
        }
    }
}

@Composable
private fun CompactLedgerMetric(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LedgerEntryRowCard(
    entry: UnifiedLedgerEntry,
    category: FinanceCategory?,
    currencyUnit: BankCurrencyUnit,
    unitLabel: String,
    aStrings: AccountingStrings,
    fStrings: SmartFeatureStrings,
    onTapCategoryPill: () -> Unit,
    onEditManual: () -> Unit,
    onDeleteManual: () -> Unit,
    onOpenOriginalSms: () -> Unit,
    onIgnoreSmsMessage: () -> Unit,
    onIgnoreSmsSender: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val amountColor = when (entry.type) {
        LedgerEntryType.INCOME -> MaterialTheme.colorScheme.primary
        LedgerEntryType.EXPENSE -> MaterialTheme.colorScheme.error
        LedgerEntryType.TRANSFER -> MaterialTheme.colorScheme.tertiary
    }
    val prefix = when (entry.type) {
        LedgerEntryType.INCOME -> "+"
        LedgerEntryType.EXPENSE -> "-"
        LedgerEntryType.TRANSFER -> ""
    }
    val iconColor = if (entry.type == LedgerEntryType.TRANSFER) {
        MaterialTheme.colorScheme.tertiary
    } else {
        category?.let { accountingCategoryColor(it.colorIndex) } ?: amountColor
    }
    val iconVector = if (entry.type == LedgerEntryType.TRANSFER) {
        Icons.Filled.SwapHoriz
    } else {
        accountingCategoryIcon(category?.iconKey ?: "category")
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onTapCategoryPill)
            .testTag("acc_ledger_row_${entry.uniqueId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(iconColor.copy(alpha = 0.14f))
            ) {
                Icon(
                    imageVector = iconVector,
                    contentDescription = null,
                    tint = iconColor,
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
                        text = entry.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (entry.source == LedgerEntrySource.BANK_SMS) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.tertiaryContainer
                        }
                    ) {
                        Text(
                            text = if (entry.source == LedgerEntrySource.BANK_SMS) aStrings.sourceSms else aStrings.sourceManual,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }

                // Category chip + account/date
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val catText = if (entry.type == LedgerEntryType.TRANSFER) {
                        aStrings.transferLabel
                    } else {
                        category?.localizedName(aStrings.isPersian).orEmpty()
                    }
                    if (catText.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = iconColor.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = catText,
                                style = MaterialTheme.typography.labelSmall,
                                color = iconColor,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = JalaliCalendar.formatFullDateTime(entry.dateMillis, aStrings.isPersian),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val sub = entry.note.ifBlank { entry.subtitle }
                if (sub.isNotBlank()) {
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "$prefix${
                        OfflineSmsAnalyzer.formatCurrencyAmount(
                            entry.amountRial,
                            currencyUnit,
                            aStrings.isPersian
                        )
                    }",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = amountColor
                )
                Text(
                    text = unitLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("acc_ledger_menu_${entry.uniqueId}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = aStrings.changeCategoryAction,
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    if (entry.source == LedgerEntrySource.BANK_SMS) {
                        DropdownMenuItem(
                            text = { Text(aStrings.changeCategoryAction) },
                            leadingIcon = { Icon(Icons.Filled.Category, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onTapCategoryPill()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(aStrings.openOriginalSmsAction) },
                            leadingIcon = { Icon(Icons.Filled.OpenInNew, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onOpenOriginalSms()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(fStrings.bankExcludeMessageAction) },
                            leadingIcon = { Icon(Icons.Filled.RemoveCircleOutline, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onIgnoreSmsMessage()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(fStrings.bankExcludeSenderAction) },
                            leadingIcon = { Icon(Icons.Filled.Block, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onIgnoreSmsSender()
                            }
                        )
                    } else {
                        DropdownMenuItem(
                            text = { Text(aStrings.editVoucherAction) },
                            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEditManual()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(aStrings.deleteVoucherAction) },
                            leadingIcon = { Icon(Icons.Filled.DeleteOutline, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onDeleteManual()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ManualVoucherEditorDialog(
    initialVoucher: ManualVoucher?,
    initialType: LedgerEntryType,
    accounts: List<FinanceAccount>,
    categories: List<FinanceCategory>,
    currencyUnit: BankCurrencyUnit,
    unitLabel: String,
    aStrings: AccountingStrings,
    onSave: (ManualVoucher) -> Unit,
    onDismiss: () -> Unit
) {
    var type by remember { mutableStateOf(initialVoucher?.type ?: initialType) }
    var amountText by remember {
        mutableStateOf(
            initialVoucher?.let { rialToEditableInput(it.amountRial, currencyUnit) }.orEmpty()
        )
    }
    var titleText by remember { mutableStateOf(initialVoucher?.title.orEmpty()) }
    var noteText by remember { mutableStateOf(initialVoucher?.note.orEmpty()) }
    var selectedAccountId by remember {
        mutableStateOf(
            initialVoucher?.accountId
                ?: accounts.firstOrNull()?.id
                ?: AccountingRepository.DEFAULT_CASH_ACCOUNT_ID
        )
    }
    var selectedToAccountId by remember {
        mutableStateOf(
            initialVoucher?.toAccountId
                ?: accounts.firstOrNull { it.id != selectedAccountId }?.id
                ?: selectedAccountId
        )
    }
    val filteredCats = remember(categories, type) {
        val kind = if (type == LedgerEntryType.INCOME) FinanceCategoryKind.INCOME else FinanceCategoryKind.EXPENSE
        categories.filter { it.kind == kind }
    }
    var selectedCategoryId by remember {
        mutableStateOf(
            initialVoucher?.categoryId
                ?: filteredCats.firstOrNull()?.id
                ?: AccountingRepository.CAT_EXPENSE_OTHER
        )
    }
    var dateMillis by remember { mutableLongStateOf(initialVoucher?.dateMillis ?: System.currentTimeMillis()) }

    val parsedRial = parseUserAmountToRial(amountText, currencyUnit)
    val canSave = parsedRial != null && parsedRial > 0L &&
        (type != LedgerEntryType.TRANSFER || (selectedAccountId != selectedToAccountId && accounts.size >= 2))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initialVoucher == null) aStrings.addVoucherTitle else aStrings.editVoucherTitle,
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
                // Type Selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = type == LedgerEntryType.EXPENSE,
                        onClick = {
                            type = LedgerEntryType.EXPENSE
                            selectedCategoryId = categories.firstOrNull { it.kind == FinanceCategoryKind.EXPENSE }?.id
                                ?: AccountingRepository.CAT_EXPENSE_OTHER
                        },
                        label = { Text(aStrings.expenseLabel) },
                        modifier = Modifier.testTag("voucher_type_expense")
                    )
                    FilterChip(
                        selected = type == LedgerEntryType.INCOME,
                        onClick = {
                            type = LedgerEntryType.INCOME
                            selectedCategoryId = categories.firstOrNull { it.kind == FinanceCategoryKind.INCOME }?.id
                                ?: AccountingRepository.CAT_INCOME_OTHER
                        },
                        label = { Text(aStrings.incomeLabel) },
                        modifier = Modifier.testTag("voucher_type_income")
                    )
                    FilterChip(
                        selected = type == LedgerEntryType.TRANSFER,
                        onClick = { type = LedgerEntryType.TRANSFER },
                        label = { Text(aStrings.transferLabel) },
                        modifier = Modifier.testTag("voucher_type_transfer")
                    )
                }

                // Amount
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("${aStrings.amountLabel} ($unitLabel)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voucher_amount_input")
                )

                // Title
                OutlinedTextField(
                    value = titleText,
                    onValueChange = { titleText = it },
                    label = { Text(aStrings.titleLabel) },
                    placeholder = { Text(aStrings.titleHint) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voucher_title_input")
                )

                // From Account Picker
                Text(
                    text = aStrings.fromAccountLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(accounts, key = { it.id }) { acc ->
                        FilterChip(
                            selected = selectedAccountId == acc.id,
                            onClick = { selectedAccountId = acc.id },
                            label = { Text(acc.name) }
                        )
                    }
                }

                // Destination Account for Transfer
                if (type == LedgerEntryType.TRANSFER) {
                    Text(
                        text = aStrings.toAccountLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(accounts.filter { it.id != selectedAccountId }, key = { "to_${it.id}" }) { acc ->
                            FilterChip(
                                selected = selectedToAccountId == acc.id,
                                onClick = { selectedToAccountId = acc.id },
                                label = { Text(acc.name) }
                            )
                        }
                    }
                } else {
                    // Category Picker
                    Text(
                        text = aStrings.categoryLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filteredCats, key = { it.id }) { cat ->
                            FilterChip(
                                selected = selectedCategoryId == cat.id,
                                onClick = { selectedCategoryId = cat.id },
                                leadingIcon = {
                                    Icon(
                                        imageVector = accountingCategoryIcon(cat.iconKey),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(cat.localizedName(aStrings.isPersian)) }
                            )
                        }
                    }
                }

                // Quick Date Selector
                Text(
                    text = "${aStrings.dateLabel}: ${JalaliCalendar.formatShortDate(dateMillis, aStrings.isPersian)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val now = System.currentTimeMillis()
                    val quickDates = listOf(
                        aStrings.dateToday to now,
                        aStrings.dateYesterday to (now - 86_400_000L),
                        aStrings.dateMinus3d to (now - 3L * 86_400_000L),
                        aStrings.dateMinus7d to (now - 7L * 86_400_000L)
                    )
                    items(quickDates) { (label, ts) ->
                        FilterChip(
                            selected = JalaliCalendar.isSameDay(dateMillis, ts),
                            onClick = { dateMillis = ts },
                            label = { Text(label) }
                        )
                    }
                }

                // Note
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text(aStrings.noteLabel) },
                    placeholder = { Text(aStrings.noteHint) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = canSave,
                onClick = {
                    val amt = parsedRial ?: return@Button
                    val effectiveCat = if (type == LedgerEntryType.TRANSFER) {
                        AccountingRepository.CAT_TRANSFER
                    } else {
                        selectedCategoryId
                    }
                    onSave(
                        ManualVoucher(
                            id = initialVoucher?.id ?: 0L,
                            type = type,
                            amountRial = amt,
                            accountId = selectedAccountId,
                            toAccountId = if (type == LedgerEntryType.TRANSFER) selectedToAccountId else null,
                            categoryId = effectiveCat,
                            title = titleText.trim(),
                            note = noteText.trim(),
                            dateMillis = dateMillis
                        )
                    )
                },
                modifier = Modifier.testTag("voucher_save_button")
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
fun SmsCategoryNoteDialog(
    entry: UnifiedLedgerEntry,
    accounts: List<FinanceAccount>,
    categories: List<FinanceCategory>,
    aStrings: AccountingStrings,
    onSave: (categoryId: String, accountId: String?, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    val kind = if (entry.type == LedgerEntryType.INCOME) FinanceCategoryKind.INCOME else FinanceCategoryKind.EXPENSE
    val matchingCats = remember(categories, kind) { categories.filter { it.kind == kind } }
    var selectedCatId by remember { mutableStateOf(entry.categoryId) }
    var selectedAccountId by remember { mutableStateOf(entry.accountId) }
    var note by remember { mutableStateOf(entry.note) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = aStrings.assignCategoryTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = entry.smsBody ?: entry.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = aStrings.categoryLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(matchingCats, key = { it.id }) { cat ->
                        FilterChip(
                            selected = selectedCatId == cat.id,
                            onClick = { selectedCatId = cat.id },
                            leadingIcon = {
                                Icon(
                                    imageVector = accountingCategoryIcon(cat.iconKey),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(cat.localizedName(aStrings.isPersian)) }
                        )
                    }
                }

                if (accounts.isNotEmpty()) {
                    Text(
                        text = aStrings.fromAccountLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(accounts, key = { it.id }) { acc ->
                            FilterChip(
                                selected = selectedAccountId == acc.id,
                                onClick = { selectedAccountId = if (selectedAccountId == acc.id) null else acc.id },
                                label = { Text(acc.name) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(aStrings.noteLabel) },
                    placeholder = { Text(aStrings.noteHint) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(selectedCatId, selectedAccountId, note) },
                modifier = Modifier.testTag("sms_cat_save_button")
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
