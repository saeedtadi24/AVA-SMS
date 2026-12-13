package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.BankCurrencyUnit
import com.example.model.BankFinanceSummary
import com.example.model.BankTransactionItem
import com.example.util.JalaliCalendar
import com.example.util.LocalAppStrings
import com.example.util.OfflineSmsAnalyzer
import com.example.util.PhoneNumberUtilsExt
import com.example.util.SmartFeatureStrings
import com.example.util.smartFeatureStrings
import kotlinx.coroutines.delay

private enum class BankTxTypeFilter {
    ALL,
    DEPOSIT,
    WITHDRAWAL
}

private data class BankChartEntry(
    val bankName: String,
    val depositsRial: Long,
    val withdrawalsRial: Long,
    val txCount: Int
) {
    val totalVolumeRial: Long get() = depositsRial + withdrawalsRial
}

private sealed class BankUndoAction {
    data class SingleMessage(val messageId: Long, val label: String) : BankUndoAction()
    data class Sender(val senderKey: String, val displayLabel: String) : BankUndoAction()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BankInsightsSheet(
    summary: BankFinanceSummary,
    isLoading: Boolean,
    currencyUnit: BankCurrencyUnit,
    ignoredMessageIds: Set<Long>,
    ignoredSenders: Set<String>,
    onLoadPeriod: (daysBack: Int) -> Unit,
    onCurrencyUnitChange: (BankCurrencyUnit) -> Unit,
    onIgnoreMessage: (BankTransactionItem) -> Unit,
    onRestoreMessage: (Long) -> Unit,
    onIgnoreSender: (BankTransactionItem) -> Unit,
    onRestoreSender: (String) -> Unit,
    onClearAllIgnored: () -> Unit,
    onOpenTransaction: (BankTransactionItem) -> Unit,
    onDismiss: () -> Unit
) {
    val appStrings = LocalAppStrings.current
    val fStrings = remember(appStrings.isPersian) { smartFeatureStrings(appStrings.isPersian) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedDays by remember { mutableIntStateOf(30) }
    var selectedBank by remember { mutableStateOf<String?>(null) }
    var selectedType by remember { mutableStateOf(BankTxTypeFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var pendingUndo by remember { mutableStateOf<BankUndoAction?>(null) }
    var showManageIgnoredDialog by remember { mutableStateOf(false) }

    val unitLabel = if (currencyUnit == BankCurrencyUnit.TOMAN) {
        fStrings.bankTomanUnit
    } else {
        fStrings.bankRialUnit
    }
    val totalIgnoredCount = ignoredMessageIds.size + ignoredSenders.size

    LaunchedEffect(selectedDays) {
        onLoadPeriod(selectedDays)
    }

    LaunchedEffect(pendingUndo) {
        if (pendingUndo != null) {
            delay(6_000L)
            pendingUndo = null
        }
    }

    // Distinct banks in current period sorted by count descending
    val bankCounts = remember(summary.transactions) {
        summary.transactions
            .groupingBy { it.bankName }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
    }

    // Reset selected bank if it disappeared after period change or ignore action
    LaunchedEffect(bankCounts, selectedBank) {
        if (selectedBank != null && bankCounts.none { it.key == selectedBank }) {
            selectedBank = null
        }
    }

    // Apply search + type + bank filters
    val filteredTransactions = remember(summary.transactions, selectedBank, selectedType, searchQuery) {
        val normQuery = OfflineSmsAnalyzer.normalizeDigits(
            OfflineSmsAnalyzer.normalizePersian(searchQuery.trim())
        ).lowercase()
        summary.transactions.filter { tx ->
            val bankOk = selectedBank == null || tx.bankName == selectedBank
            val typeOk = when (selectedType) {
                BankTxTypeFilter.ALL -> true
                BankTxTypeFilter.DEPOSIT -> tx.isDeposit
                BankTxTypeFilter.WITHDRAWAL -> !tx.isDeposit
            }
            val queryOk = if (normQuery.isEmpty()) {
                true
            } else {
                val hayBank = OfflineSmsAnalyzer.normalizePersian(tx.bankName).lowercase()
                val hayBody = OfflineSmsAnalyzer.normalizeDigits(
                    OfflineSmsAnalyzer.normalizePersian(tx.body)
                ).lowercase()
                val hayAddr = OfflineSmsAnalyzer.normalizeDigits(tx.address).lowercase()
                val hayToman = tx.amountToman.toString()
                val hayRial = tx.amountRial.toString()
                hayBank.contains(normQuery) ||
                    hayBody.contains(normQuery) ||
                    hayAddr.contains(normQuery) ||
                    hayToman.contains(normQuery) ||
                    hayRial.contains(normQuery)
            }
            bankOk && typeOk && queryOk
        }
    }

    // Filtered summary totals in exact Rial
    val filteredDepositsRial = remember(filteredTransactions) {
        filteredTransactions.filter { it.isDeposit }.sumOf { it.amountRial }
    }
    val filteredWithdrawalsRial = remember(filteredTransactions) {
        filteredTransactions.filter { !it.isDeposit }.sumOf { it.amountRial }
    }
    val filteredNetFlowRial = filteredDepositsRial - filteredWithdrawalsRial

    // Chart data grouped by bank (respecting search query so users can compare all banks & tap-to-filter)
    val chartEntries = remember(summary.transactions, searchQuery) {
        val normQuery = OfflineSmsAnalyzer.normalizeDigits(
            OfflineSmsAnalyzer.normalizePersian(searchQuery.trim())
        ).lowercase()
        val base = if (normQuery.isEmpty()) {
            summary.transactions
        } else {
            summary.transactions.filter { tx ->
                OfflineSmsAnalyzer.normalizePersian(tx.bankName).lowercase().contains(normQuery) ||
                    OfflineSmsAnalyzer.normalizeDigits(OfflineSmsAnalyzer.normalizePersian(tx.body))
                        .lowercase().contains(normQuery) ||
                    tx.amountToman.toString().contains(normQuery) ||
                    tx.amountRial.toString().contains(normQuery)
            }
        }
        base.groupBy { it.bankName }
            .map { (bank, list) ->
                BankChartEntry(
                    bankName = bank,
                    depositsRial = list.filter { it.isDeposit }.sumOf { it.amountRial },
                    withdrawalsRial = list.filter { !it.isDeposit }.sumOf { it.amountRial },
                    txCount = list.size
                )
            }
            .sortedByDescending { it.totalVolumeRial }
    }

    val visibleBalancesRial = remember(summary.latestBalancesRialByBank, selectedBank) {
        if (selectedBank == null) {
            summary.latestBalancesRialByBank.entries.toList()
        } else {
            summary.latestBalancesRialByBank.entries.filter { it.key == selectedBank }
        }
    }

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
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Fixed Header: Title + Toman/Rial Quick Toggle Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = fStrings.bankInsightsTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = fStrings.bankInsightsSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                CurrencyUnitTogglePill(
                    selectedUnit = currencyUnit,
                    tomanLabel = fStrings.bankTomanUnit,
                    rialLabel = fStrings.bankRialUnit,
                    onSelect = onCurrencyUnitChange
                )
            }

            // Period selector + Manage Ignored button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    item {
                        FilterChip(
                            selected = selectedDays == 7,
                            onClick = { selectedDays = 7 },
                            label = { Text(fStrings.bankPeriod7d) },
                            modifier = Modifier.testTag("bank_period_7d")
                        )
                    }
                    item {
                        FilterChip(
                            selected = selectedDays == 30,
                            onClick = { selectedDays = 30 },
                            label = { Text(fStrings.bankPeriod30d) },
                            modifier = Modifier.testTag("bank_period_30d")
                        )
                    }
                    item {
                        FilterChip(
                            selected = selectedDays == 90,
                            onClick = { selectedDays = 90 },
                            label = { Text(fStrings.bankPeriod90d) },
                            modifier = Modifier.testTag("bank_period_90d")
                        )
                    }
                }
                if (totalIgnoredCount > 0) {
                    Spacer(modifier = Modifier.width(6.dp))
                    val countLoc = PhoneNumberUtilsExt.localizeDigits(
                        totalIgnoredCount.toString(),
                        appStrings.isPersian
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showManageIgnoredDialog = true }
                            .testTag("bank_manage_ignored_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VisibilityOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = String.format(fStrings.bankManageIgnoredButtonFormat, countLoc),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            // Inline Undo banner after manual exclusion
            AnimatedVisibility(
                visible = pendingUndo != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                val undoItem = pendingUndo
                if (undoItem != null) {
                    val bannerText = when (undoItem) {
                        is BankUndoAction.SingleMessage -> fStrings.bankIgnoredMessageBanner
                        is BankUndoAction.Sender -> String.format(
                            fStrings.bankIgnoredSenderBannerFormat,
                            undoItem.displayLabel
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.inverseSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = bannerText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.inverseOnSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    when (undoItem) {
                                        is BankUndoAction.SingleMessage -> onRestoreMessage(undoItem.messageId)
                                        is BankUndoAction.Sender -> onRestoreSender(undoItem.senderKey)
                                    }
                                    pendingUndo = null
                                },
                                modifier = Modifier.testTag("bank_undo_ignore_button")
                            ) {
                                Text(
                                    text = fStrings.undoAction,
                                    color = MaterialTheme.colorScheme.inversePrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (summary.transactions.isEmpty()) {
                EmptyStateView(
                    title = fStrings.bankNoDataTitle,
                    subtitle = fStrings.bankNoDataSubtitle,
                    icon = Icons.Filled.AccountBalanceWallet
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 560.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 1. Live search bar
                    item(key = "search_box") {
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
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = if (searchQuery.isNotEmpty()) {
                                {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.testTag("bank_search_clear_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = fStrings.clearFilters,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("bank_search_input")
                        )
                    }

                    // 2. Type filter + Bank filter chips
                    item(key = "filters_bar") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = selectedType == BankTxTypeFilter.ALL,
                                    onClick = { selectedType = BankTxTypeFilter.ALL },
                                    label = { Text(fStrings.bankFilterAllTypes) },
                                    modifier = Modifier.testTag("bank_type_filter_all")
                                )
                                FilterChip(
                                    selected = selectedType == BankTxTypeFilter.DEPOSIT,
                                    onClick = { selectedType = BankTxTypeFilter.DEPOSIT },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.ArrowDownward,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    },
                                    label = { Text(fStrings.bankDepositLabel) },
                                    modifier = Modifier.testTag("bank_type_filter_deposit")
                                )
                                FilterChip(
                                    selected = selectedType == BankTxTypeFilter.WITHDRAWAL,
                                    onClick = { selectedType = BankTxTypeFilter.WITHDRAWAL },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.ArrowUpward,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    },
                                    label = { Text(fStrings.bankWithdrawalLabel) },
                                    modifier = Modifier.testTag("bank_type_filter_withdrawal")
                                )
                            }

                            if (bankCounts.size > 1) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    item(key = "all_banks_chip") {
                                        val allCount = PhoneNumberUtilsExt.localizeDigits(
                                            summary.transactions.size.toString(),
                                            appStrings.isPersian
                                        )
                                        FilterChip(
                                            selected = selectedBank == null,
                                            onClick = { selectedBank = null },
                                            label = { Text("${fStrings.bankFilterAllBanks} ($allCount)") },
                                            modifier = Modifier.testTag("bank_filter_chip_all")
                                        )
                                    }
                                    items(bankCounts, key = { it.key }) { (bankName, count) ->
                                        val countLoc = PhoneNumberUtilsExt.localizeDigits(
                                            count.toString(),
                                            appStrings.isPersian
                                        )
                                        FilterChip(
                                            selected = selectedBank == bankName,
                                            onClick = {
                                                selectedBank = if (selectedBank == bankName) null else bankName
                                            },
                                            label = { Text("$bankName ($countLoc)") },
                                            modifier = Modifier.testTag("bank_filter_chip_$bankName")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 3. Dynamic summary metrics (Deposits, Withdrawals, Net Flow)
                    item(key = "metrics_row") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BankFinanceMetricTile(
                                    label = fStrings.bankTotalDeposits,
                                    value = OfflineSmsAnalyzer.formatCurrencyAmount(
                                        filteredDepositsRial,
                                        currencyUnit,
                                        appStrings.isPersian
                                    ),
                                    unit = unitLabel,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                BankFinanceMetricTile(
                                    label = fStrings.bankTotalWithdrawals,
                                    value = OfflineSmsAnalyzer.formatCurrencyAmount(
                                        filteredWithdrawalsRial,
                                        currencyUnit,
                                        appStrings.isPersian
                                    ),
                                    unit = unitLabel,
                                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.78f),
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            val netPrefix = if (filteredNetFlowRial > 0L) "+" else ""
                            val netColor = if (filteredNetFlowRial >= 0L) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = fStrings.bankNetFlow,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "$netPrefix${
                                            OfflineSmsAnalyzer.formatCurrencyAmount(
                                                filteredNetFlowRial,
                                                currencyUnit,
                                                appStrings.isPersian
                                            )
                                        } $unitLabel",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = netColor
                                    )
                                }
                            }
                        }
                    }

                    // 4. Bank-by-Bank Deposit vs. Withdrawal Comparison Chart
                    if (chartEntries.isNotEmpty()) {
                        item(key = "bank_comparison_chart") {
                            BankComparisonChartCard(
                                entries = chartEntries,
                                selectedBank = selectedBank,
                                currencyUnit = currencyUnit,
                                unitLabel = unitLabel,
                                isPersian = appStrings.isPersian,
                                fStrings = fStrings,
                                onSelectBank = { tappedBank ->
                                    selectedBank = if (selectedBank == tappedBank) null else tappedBank
                                }
                            )
                        }
                    }

                    // 5. Latest Recorded Balances
                    if (visibleBalancesRial.isNotEmpty()) {
                        item(key = "latest_balances") {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = fStrings.bankLatestBalances,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(visibleBalancesRial, key = { it.key }) { (bank, balRial) ->
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            border = BorderStroke(
                                                1.dp,
                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                            )
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                            ) {
                                                Text(
                                                    text = bank,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = "${
                                                        OfflineSmsAnalyzer.formatCurrencyAmount(
                                                            balRial,
                                                            currencyUnit,
                                                            appStrings.isPersian
                                                        )
                                                    } $unitLabel",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 6. Transactions section header
                    item(key = "tx_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = fStrings.bankRecentTransactions,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            val countText = PhoneNumberUtilsExt.localizeDigits(
                                filteredTransactions.size.toString(),
                                appStrings.isPersian
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            ) {
                                Text(
                                    text = countText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    // 7. Filtered empty state or transactions list
                    if (filteredTransactions.isEmpty()) {
                        item(key = "filtered_empty") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = fStrings.bankNoFilteredResultsTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = fStrings.bankNoFilteredResultsSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            selectedBank = null
                                            selectedType = BankTxTypeFilter.ALL
                                            searchQuery = ""
                                        },
                                        modifier = Modifier.testTag("bank_clear_filters_button")
                                    ) {
                                        Text(fStrings.clearFilters)
                                    }
                                }
                            }
                        }
                    } else {
                        items(filteredTransactions, key = { it.messageId }) { tx ->
                            BankTransactionRow(
                                tx = tx,
                                currencyUnit = currencyUnit,
                                unitLabel = unitLabel,
                                isPersian = appStrings.isPersian,
                                fStrings = fStrings,
                                onOpenTransaction = { onOpenTransaction(tx) },
                                onExcludeMessage = {
                                    onIgnoreMessage(tx)
                                    pendingUndo = BankUndoAction.SingleMessage(
                                        messageId = tx.messageId,
                                        label = tx.bankName
                                    )
                                },
                                onExcludeSender = {
                                    onIgnoreSender(tx)
                                    pendingUndo = BankUndoAction.Sender(
                                        senderKey = tx.senderKey,
                                        displayLabel = tx.address.ifBlank { tx.bankName }
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showManageIgnoredDialog) {
        ManageIgnoredBankItemsDialog(
            ignoredMessageCount = ignoredMessageIds.size,
            ignoredSenders = ignoredSenders.sorted(),
            isPersian = appStrings.isPersian,
            fStrings = fStrings,
            onRestoreSender = onRestoreSender,
            onClearAll = {
                onClearAllIgnored()
                showManageIgnoredDialog = false
            },
            onDismiss = { showManageIgnoredDialog = false }
        )
    }
}

@Composable
private fun CurrencyUnitTogglePill(
    selectedUnit: BankCurrencyUnit,
    tomanLabel: String,
    rialLabel: String,
    onSelect: (BankCurrencyUnit) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            CurrencyPillOption(
                label = tomanLabel,
                selected = selectedUnit == BankCurrencyUnit.TOMAN,
                onClick = { onSelect(BankCurrencyUnit.TOMAN) },
                modifier = Modifier.testTag("bank_currency_toggle_toman")
            )
            CurrencyPillOption(
                label = rialLabel,
                selected = selectedUnit == BankCurrencyUnit.RIAL,
                onClick = { onSelect(BankCurrencyUnit.RIAL) },
                modifier = Modifier.testTag("bank_currency_toggle_rial")
            )
        }
    }
}

@Composable
private fun CurrencyPillOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = bg,
        modifier = modifier
            .heightIn(min = 34.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = fg
            )
        }
    }
}

@Composable
private fun BankComparisonChartCard(
    entries: List<BankChartEntry>,
    selectedBank: String?,
    currencyUnit: BankCurrencyUnit,
    unitLabel: String,
    isPersian: Boolean,
    fStrings: SmartFeatureStrings,
    onSelectBank: (String) -> Unit
) {
    val maxAmountRial = remember(entries) {
        entries.maxOfOrNull { maxOf(it.depositsRial, it.withdrawalsRial) }?.coerceAtLeast(1L) ?: 1L
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bank_comparison_chart_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.BarChart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = fStrings.bankChartTitle,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = fStrings.bankChartTapHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Legend row
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChartLegendItem(
                    label = fStrings.bankDepositLabel,
                    color = MaterialTheme.colorScheme.primary
                )
                ChartLegendItem(
                    label = fStrings.bankWithdrawalLabel,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                entries.take(8).forEach { entry ->
                    val isSelected = selectedBank == entry.bankName
                    val depositRatio by animateFloatAsState(
                        targetValue = (entry.depositsRial.toFloat() / maxAmountRial.toFloat()).coerceIn(0f, 1f),
                        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                        label = "deposit_bar_${entry.bankName}"
                    )
                    val withdrawRatio by animateFloatAsState(
                        targetValue = (entry.withdrawalsRial.toFloat() / maxAmountRial.toFloat()).coerceIn(0f, 1f),
                        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                        label = "withdraw_bar_${entry.bankName}"
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = if (isSelected) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectBank(entry.bankName) }
                            .testTag("bank_chart_row_${entry.bankName}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = entry.bankName,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                val txLoc = PhoneNumberUtilsExt.localizeDigits(
                                    entry.txCount.toString(),
                                    isPersian
                                )
                                Text(
                                    text = txLoc,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            ComparisonBarLine(
                                fraction = depositRatio,
                                barColor = MaterialTheme.colorScheme.primary,
                                formattedValue = "${
                                    OfflineSmsAnalyzer.formatCurrencyAmount(
                                        entry.depositsRial,
                                        currencyUnit,
                                        isPersian
                                    )
                                } $unitLabel"
                            )

                            ComparisonBarLine(
                                fraction = withdrawRatio,
                                barColor = MaterialTheme.colorScheme.error,
                                formattedValue = "${
                                    OfflineSmsAnalyzer.formatCurrencyAmount(
                                        entry.withdrawalsRial,
                                        currencyUnit,
                                        isPersian
                                    )
                                } $unitLabel"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartLegendItem(
    label: String,
    color: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ComparisonBarLine(
    fraction: Float,
    barColor: Color,
    formattedValue: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction.coerceAtLeast(0.03f))
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(barColor)
                )
            }
        }
        Text(
            text = formattedValue,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = if (fraction > 0f) barColor else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BankTransactionRow(
    tx: BankTransactionItem,
    currencyUnit: BankCurrencyUnit,
    unitLabel: String,
    isPersian: Boolean,
    fStrings: SmartFeatureStrings,
    onOpenTransaction: () -> Unit,
    onExcludeMessage: () -> Unit,
    onExcludeSender: () -> Unit
) {
    val tint = if (tx.isDeposit) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    var showMenu by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpenTransaction)
            .testTag("bank_tx_row_${tx.messageId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.14f))
            ) {
                Icon(
                    imageVector = if (tx.isDeposit) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                    contentDescription = if (tx.isDeposit) fStrings.bankDepositLabel else fStrings.bankWithdrawalLabel,
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tx.bankName,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = JalaliCalendar.formatFullDateTime(tx.dateMillis, isPersian),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = tx.body.replace('\n', ' ').trim(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                val prefix = if (tx.isDeposit) "+" else "-"
                Text(
                    text = "$prefix${
                        OfflineSmsAnalyzer.formatCurrencyAmount(
                            tx.amountRial,
                            currencyUnit,
                            isPersian
                        )
                    }",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = tint
                )
                Text(
                    text = unitLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("bank_tx_exclude_${tx.messageId}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = fStrings.bankExcludeButtonDesc,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(fStrings.bankExcludeMessageAction) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.RemoveCircleOutline,
                                contentDescription = null
                            )
                        },
                        onClick = {
                            showMenu = false
                            onExcludeMessage()
                        },
                        modifier = Modifier.testTag("bank_exclude_msg_action_${tx.messageId}")
                    )
                    DropdownMenuItem(
                        text = { Text(fStrings.bankExcludeSenderAction) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Block,
                                contentDescription = null
                            )
                        },
                        onClick = {
                            showMenu = false
                            onExcludeSender()
                        },
                        modifier = Modifier.testTag("bank_exclude_sender_action_${tx.messageId}")
                    )
                }
            }
        }
    }
}

@Composable
private fun ManageIgnoredBankItemsDialog(
    ignoredMessageCount: Int,
    ignoredSenders: List<String>,
    isPersian: Boolean,
    fStrings: SmartFeatureStrings,
    onRestoreSender: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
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
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (ignoredMessageCount > 0) {
                    val countLoc = PhoneNumberUtilsExt.localizeDigits(
                        ignoredMessageCount.toString(),
                        isPersian
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = String.format(fStrings.bankManageIgnoredMessagesCountFormat, countLoc),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (ignoredSenders.isNotEmpty()) {
                    Text(
                        text = fStrings.bankManageIgnoredSendersHeader,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(ignoredSenders, key = { it }) { senderKey ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = senderKey,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = { onRestoreSender(senderKey) },
                                    modifier = Modifier.testTag("bank_restore_sender_$senderKey")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Restore,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(fStrings.restoreActionLabel)
                                }
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onClearAll,
                modifier = Modifier.testTag("bank_clear_all_ignored_button")
            ) {
                Text(
                    text = fStrings.bankClearAllIgnoredButton,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(fStrings.incomingBannerDismiss)
            }
        }
    )
}

@Composable
private fun BankFinanceMetricTile(
    label: String,
    value: String,
    unit: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.85f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = unit,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.78f)
            )
        }
    }
}
