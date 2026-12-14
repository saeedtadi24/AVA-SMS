package com.example.ui.accounting

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.BankCurrencyUnit
import com.example.model.BankVolumeItem
import com.example.model.CategorySpendSlice
import com.example.model.FinanceAccountType
import com.example.model.MonthlyTrendPoint
import com.example.util.AccountingStrings
import com.example.util.OfflineSmsAnalyzer
import com.example.util.PhoneNumberUtilsExt
import com.example.util.SmartFeatureStrings
import kotlin.math.roundToInt

private val ChartAccentPalette = listOf(
    Color(0xFF00796B), // Teal
    Color(0xFFE65100), // Deep Orange
    Color(0xFF1565C0), // Cobalt Blue
    Color(0xFF6A1B9A), // Plum
    Color(0xFFC62828), // Crimson
    Color(0xFF2E7D32), // Forest Green
    Color(0xFFAD1457), // Berry
    Color(0xFF00838F), // Cyan Deep
    Color(0xFFEF6C00), // Amber Orange
    Color(0xFF455A64)  // Slate
)

fun accountingCategoryColor(index: Int): Color =
    ChartAccentPalette[((index % ChartAccentPalette.size) + ChartAccentPalette.size) % ChartAccentPalette.size]

fun accountingCategoryIcon(iconKey: String): ImageVector = when (iconKey) {
    "restaurant" -> Icons.Filled.Restaurant
    "directions_car" -> Icons.Filled.DirectionsCar
    "home" -> Icons.Filled.Home
    "receipt" -> Icons.Filled.ReceiptLong
    "medical" -> Icons.Filled.LocalHospital
    "shopping" -> Icons.Filled.ShoppingBag
    "celebration" -> Icons.Filled.Celebration
    "school" -> Icons.Filled.School
    "account_balance" -> Icons.Filled.AccountBalance
    "work" -> Icons.Filled.Work
    "trending_up" -> Icons.Filled.TrendingUp
    "gift" -> Icons.Filled.CardGiftcard
    "savings" -> Icons.Filled.Savings
    "transfer" -> Icons.Filled.SwapHoriz
    "more" -> Icons.Filled.MoreHoriz
    else -> Icons.Filled.Category
}

fun accountingAccountIcon(type: FinanceAccountType): ImageVector = when (type) {
    FinanceAccountType.BANK -> Icons.Filled.AccountBalance
    FinanceAccountType.CARD -> Icons.Filled.CreditCard
    FinanceAccountType.CASH -> Icons.Filled.AccountBalanceWallet
    FinanceAccountType.SAVINGS -> Icons.Filled.Savings
}

fun currencyUnitLabel(unit: BankCurrencyUnit, fStrings: SmartFeatureStrings): String =
    if (unit == BankCurrencyUnit.TOMAN) fStrings.bankTomanUnit else fStrings.bankRialUnit

fun parseUserAmountToRial(rawInput: String, unit: BankCurrencyUnit): Long? {
    val clean = OfflineSmsAnalyzer.normalizeDigits(rawInput).filter { it in '0'..'9' }
    val num = clean.toLongOrNull() ?: return null
    if (num <= 0L) return null
    return if (unit == BankCurrencyUnit.TOMAN) num * 10L else num
}

fun rialToEditableInput(amountRial: Long, unit: BankCurrencyUnit): String {
    if (amountRial <= 0L) return ""
    val display = if (unit == BankCurrencyUnit.TOMAN) amountRial / 10L else amountRial
    return display.toString()
}

@Composable
fun AccountingCurrencyTogglePill(
    selectedUnit: BankCurrencyUnit,
    tomanLabel: String,
    rialLabel: String,
    onSelect: (BankCurrencyUnit) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            CurrencyOptionButton(
                label = tomanLabel,
                selected = selectedUnit == BankCurrencyUnit.TOMAN,
                onClick = { onSelect(BankCurrencyUnit.TOMAN) },
                modifier = Modifier.testTag("acc_currency_toman")
            )
            CurrencyOptionButton(
                label = rialLabel,
                selected = selectedUnit == BankCurrencyUnit.RIAL,
                onClick = { onSelect(BankCurrencyUnit.RIAL) },
                modifier = Modifier.testTag("acc_currency_rial")
            )
        }
    }
}

@Composable
private fun CurrencyOptionButton(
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
fun ExpenseDonutChartCard(
    slices: List<CategorySpendSlice>,
    currencyUnit: BankCurrencyUnit,
    unitLabel: String,
    aStrings: AccountingStrings,
    onSelectCategory: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val totalRial = remember(slices) { slices.sumOf { it.amountRial } }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("acc_donut_chart_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.PieChart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = aStrings.donutChartTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            if (slices.isEmpty() || totalRial <= 0L) {
                Text(
                    text = aStrings.donutChartEmpty,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                val trackColor = MaterialTheme.colorScheme.surfaceVariant
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(136.dp)
                    ) {
                        Canvas(modifier = Modifier.size(136.dp)) {
                            val strokePx = 22.dp.toPx()
                            val inset = strokePx / 2f
                            val arcSize = Size(size.width - strokePx, size.height - strokePx)
                            val topLeft = Offset(inset, inset)
                            drawArc(
                                color = trackColor,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx)
                            )
                            var startAngle = -90f
                            slices.take(7).forEach { slice ->
                                val sweep = (slice.fraction * 360f).coerceAtLeast(3f)
                                drawArc(
                                    color = accountingCategoryColor(slice.category.colorIndex),
                                    startAngle = startAngle,
                                    sweepAngle = (sweep - 1.5f).coerceAtLeast(1.5f),
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                                )
                                startAngle += sweep
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = OfflineSmsAnalyzer.formatCurrencyAmount(
                                    totalRial,
                                    currencyUnit,
                                    aStrings.isPersian
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = unitLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        slices.take(5).forEach { slice ->
                            val pct = (slice.fraction * 100f).roundToInt()
                            val pctLoc = PhoneNumberUtilsExt.localizeDigits("$pct%", aStrings.isPersian)
                            val color = accountingCategoryColor(slice.category.colorIndex)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSelectCategory(slice.category.id) }
                                    .padding(horizontal = 4.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                )
                                Text(
                                    text = slice.category.localizedName(aStrings.isPersian),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = pctLoc,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MonthlyTrendChartCard(
    points: List<MonthlyTrendPoint>,
    currencyUnit: BankCurrencyUnit,
    unitLabel: String,
    aStrings: AccountingStrings,
    modifier: Modifier = Modifier
) {
    val maxVal = remember(points) {
        points.maxOfOrNull { maxOf(it.incomeRial, it.expenseRial) }?.coerceAtLeast(1L) ?: 1L
    }
    val hasAnyData = remember(points) { points.any { it.incomeRial > 0L || it.expenseRial > 0L } }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("acc_monthly_trend_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.BarChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = aStrings.monthlyTrendTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SmallLegendDot(aStrings.incomeLabel, MaterialTheme.colorScheme.primary)
                    SmallLegendDot(aStrings.expenseLabel, MaterialTheme.colorScheme.error)
                }
            }

            if (!hasAnyData) {
                Text(
                    text = aStrings.donutChartEmpty,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 10.dp)
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Bottom
                ) {
                    points.forEach { pt ->
                        val incFrac by animateFloatAsState(
                            targetValue = (pt.incomeRial.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f),
                            animationSpec = tween(420, easing = FastOutSlowInEasing),
                            label = "inc_${pt.year}_${pt.month}"
                        )
                        val expFrac by animateFloatAsState(
                            targetValue = (pt.expenseRial.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f),
                            animationSpec = tween(420, easing = FastOutSlowInEasing),
                            label = "exp_${pt.year}_${pt.month}"
                        )
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.height(98.dp),
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(11.dp)
                                        .height((92.dp * incFrac).coerceAtLeast(if (pt.incomeRial > 0L) 6.dp else 2.dp))
                                        .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                                        .background(
                                            if (pt.incomeRial > 0L) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        )
                                )
                                Box(
                                    modifier = Modifier
                                        .width(11.dp)
                                        .height((92.dp * expFrac).coerceAtLeast(if (pt.expenseRial > 0L) 6.dp else 2.dp))
                                        .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                                        .background(
                                            if (pt.expenseRial > 0L) MaterialTheme.colorScheme.error
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        )
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = pt.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
                val latest = points.lastOrNull()
                if (latest != null) {
                    val incStr = OfflineSmsAnalyzer.formatCurrencyAmount(latest.incomeRial, currencyUnit, aStrings.isPersian)
                    val expStr = OfflineSmsAnalyzer.formatCurrencyAmount(latest.expenseRial, currencyUnit, aStrings.isPersian)
                    Text(
                        text = "${latest.label}: +$incStr / -$expStr $unitLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun BankVolumeComparisonCard(
    volumes: List<BankVolumeItem>,
    currencyUnit: BankCurrencyUnit,
    unitLabel: String,
    isPersian: Boolean,
    fStrings: SmartFeatureStrings,
    onSelectBank: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (volumes.isEmpty()) return
    val maxRial = remember(volumes) {
        volumes.maxOfOrNull { maxOf(it.depositsRial, it.withdrawalsRial) }?.coerceAtLeast(1L) ?: 1L
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("acc_bank_comparison_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = fStrings.bankChartTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = fStrings.bankChartTapHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallLegendDot(fStrings.bankDepositLabel, MaterialTheme.colorScheme.primary)
                    SmallLegendDot(fStrings.bankWithdrawalLabel, MaterialTheme.colorScheme.error)
                }
            }

            volumes.take(6).forEach { item ->
                val depRatio by animateFloatAsState(
                    targetValue = (item.depositsRial.toFloat() / maxRial.toFloat()).coerceIn(0f, 1f),
                    animationSpec = tween(400, easing = FastOutSlowInEasing),
                    label = "bank_dep_${item.bankName}"
                )
                val witRatio by animateFloatAsState(
                    targetValue = (item.withdrawalsRial.toFloat() / maxRial.toFloat()).coerceIn(0f, 1f),
                    animationSpec = tween(400, easing = FastOutSlowInEasing),
                    label = "bank_wit_${item.bankName}"
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectBank(item.bankName) }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = item.bankName,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = PhoneNumberUtilsExt.localizeDigits(item.txCount.toString(), isPersian),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        HorizontalBarLine(
                            fraction = depRatio,
                            barColor = MaterialTheme.colorScheme.primary,
                            label = "${OfflineSmsAnalyzer.formatCurrencyAmount(item.depositsRial, currencyUnit, isPersian)} $unitLabel"
                        )
                        HorizontalBarLine(
                            fraction = witRatio,
                            barColor = MaterialTheme.colorScheme.error,
                            label = "${OfflineSmsAnalyzer.formatCurrencyAmount(item.withdrawalsRial, currencyUnit, isPersian)} $unitLabel"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HorizontalBarLine(
    fraction: Float,
    barColor: Color,
    label: String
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
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = if (fraction > 0f) barColor else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SmallLegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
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
