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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AccountingUiState
import com.example.model.BankCurrencyUnit
import com.example.util.AccountingStrings
import com.example.util.JalaliCalendar
import com.example.util.OfflineSmsAnalyzer
import com.example.util.SmartFeatureStrings

@Composable
fun AccountingDashboardTab(
    state: AccountingUiState,
    currencyUnit: BankCurrencyUnit,
    aStrings: AccountingStrings,
    fStrings: SmartFeatureStrings,
    onOpenNewVoucher: () -> Unit,
    onOpenTransfer: () -> Unit,
    onJumpToCategoryLedger: (String) -> Unit,
    onJumpToBankLedger: (String) -> Unit,
    onJumpToBudgetsTab: () -> Unit,
    onJumpToDebtsTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val unitLabel = currencyUnitLabel(currencyUnit, fStrings)
    val nowMillis = remember { System.currentTimeMillis() }
    val upcomingDebts = remember(state.debts, nowMillis) {
        val horizon = nowMillis + 14L * 86_400_000L
        state.debts
            .filter { !it.isSettled && it.dueDateMillis <= horizon }
            .sortedBy { it.dueDateMillis }
    }
    val highlightedBudgets = remember(state.budgetProgress) {
        state.budgetProgress.filter { it.fraction >= 0.70f }.take(3)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Net Worth & Current Month Hero Card
        item(key = "hero_net_worth") {
            val primaryColor = MaterialTheme.colorScheme.primary
            val secondaryContainer = MaterialTheme.colorScheme.primaryContainer
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                primaryColor.copy(alpha = 0.92f),
                                primaryColor.copy(alpha = 0.72f),
                                secondaryContainer
                            )
                        )
                    )
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = aStrings.totalNetWorthLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f)
                        )
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = OfflineSmsAnalyzer.formatCurrencyAmount(
                                    state.totalNetWorthRial,
                                    currencyUnit,
                                    aStrings.isPersian
                                ),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = unitLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                    }

                    // Current month income & expense pill row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HeroCashflowChip(
                            label = aStrings.incomeLabel,
                            value = "+${
                                OfflineSmsAnalyzer.formatCurrencyAmount(
                                    state.currentMonthIncomeRial,
                                    currencyUnit,
                                    aStrings.isPersian
                                )
                            }",
                            unit = unitLabel,
                            icon = Icons.Filled.ArrowDownward,
                            modifier = Modifier.weight(1f)
                        )
                        HeroCashflowChip(
                            label = aStrings.expenseLabel,
                            value = "-${
                                OfflineSmsAnalyzer.formatCurrencyAmount(
                                    state.currentMonthExpenseRial,
                                    currencyUnit,
                                    aStrings.isPersian
                                )
                            }",
                            unit = unitLabel,
                            icon = Icons.Filled.ArrowUpward,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Quick Action Row: New Voucher & Transfer
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onOpenNewVoucher,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("acc_hero_new_voucher_btn")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(aStrings.newVoucherFab, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        FilledTonalButton(
                            onClick = onOpenTransfer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("acc_hero_transfer_btn")
                        ) {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(aStrings.transferButton, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        // 2. Quick Accounts Carousel
        if (state.accountSnapshots.isNotEmpty()) {
            item(key = "accounts_strip") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.accountSnapshots, key = { it.account.id }) { snap ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier
                                .width(172.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    if (snap.account.bankName.isNotBlank()) {
                                        onJumpToBankLedger(snap.account.bankName)
                                    } else {
                                        onJumpToBudgetsTab()
                                    }
                                }
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(
                                                accountingCategoryColor(snap.account.colorIndex).copy(alpha = 0.16f)
                                            )
                                    ) {
                                        Icon(
                                            imageVector = accountingAccountIcon(snap.account.type),
                                            contentDescription = null,
                                            tint = accountingCategoryColor(snap.account.colorIndex),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Text(
                                        text = snap.account.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${
                                        OfflineSmsAnalyzer.formatCurrencyAmount(
                                            snap.computedBalanceRial,
                                            currencyUnit,
                                            aStrings.isPersian
                                        )
                                    } $unitLabel",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Budget Warning Strip (if any category >= 70%)
        if (highlightedBudgets.isNotEmpty()) {
            item(key = "budget_alerts") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = onJumpToBudgetsTab)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = aStrings.budgetAlertsTitle,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        highlightedBudgets.forEach { bp ->
                            val barColor = if (bp.fraction >= 1f) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.tertiary
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = bp.category.localizedName(aStrings.isPersian),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val spentStr = OfflineSmsAnalyzer.formatCurrencyAmount(
                                        bp.spentRial,
                                        currencyUnit,
                                        aStrings.isPersian
                                    )
                                    val limitStr = OfflineSmsAnalyzer.formatCurrencyAmount(
                                        bp.limitRial,
                                        currencyUnit,
                                        aStrings.isPersian
                                    )
                                    Text(
                                        text = "$spentStr / $limitStr $unitLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = barColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { bp.fraction.coerceIn(0f, 1f) },
                                    color = barColor,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(7.dp)
                                        .clip(CircleShape)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Upcoming Debts / Installments / Checks Strip
        if (upcomingDebts.isNotEmpty()) {
            item(key = "upcoming_debts") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = onJumpToDebtsTab)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EventNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = aStrings.upcomingDebtsTitle,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        upcomingDebts.take(3).forEach { d ->
                            val isOverdue = d.dueDateMillis < nowMillis
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = d.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = JalaliCalendar.formatShortDate(d.dueDateMillis, aStrings.isPersian),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isOverdue) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "${
                                        OfflineSmsAnalyzer.formatCurrencyAmount(
                                            d.amountRial,
                                            currencyUnit,
                                            aStrings.isPersian
                                        )
                                    } $unitLabel",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isOverdue) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Category Expense Donut Chart
        item(key = "donut_chart") {
            ExpenseDonutChartCard(
                slices = state.categorySlices,
                currencyUnit = currencyUnit,
                unitLabel = unitLabel,
                aStrings = aStrings,
                onSelectCategory = onJumpToCategoryLedger
            )
        }

        // 6. 6-Month Cashflow Trend Bar Chart
        item(key = "monthly_trend") {
            MonthlyTrendChartCard(
                points = state.monthlyTrend,
                currencyUnit = currencyUnit,
                unitLabel = unitLabel,
                aStrings = aStrings
            )
        }

        // 7. Bank-by-Bank Comparison Chart
        if (state.bankVolumes.isNotEmpty()) {
            item(key = "bank_comparison") {
                BankVolumeComparisonCard(
                    volumes = state.bankVolumes,
                    currencyUnit = currencyUnit,
                    unitLabel = unitLabel,
                    isPersian = aStrings.isPersian,
                    fStrings = fStrings,
                    onSelectBank = onJumpToBankLedger
                )
            }
        }
    }
}

@Composable
private fun HeroCashflowChip(
    label: String,
    value: String,
    unit: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.Black.copy(alpha = 0.16f),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.8f)
                )
                Text(
                    text = "$value $unit",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
