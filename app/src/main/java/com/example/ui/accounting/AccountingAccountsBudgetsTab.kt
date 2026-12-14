package com.example.ui.accounting

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AccountBalanceSnapshot
import com.example.model.AccountingUiState
import com.example.model.BankCurrencyUnit
import com.example.model.BudgetProgressItem
import com.example.model.FinanceAccount
import com.example.model.FinanceAccountType
import com.example.model.FinanceCategory
import com.example.model.FinanceCategoryKind
import com.example.util.AccountingStrings
import com.example.util.OfflineSmsAnalyzer
import com.example.util.PhoneNumberUtilsExt
import com.example.util.SmartFeatureStrings
import java.util.UUID
import kotlin.math.roundToInt

private val CategoryIconKeys = listOf(
    "restaurant",
    "directions_car",
    "home",
    "receipt",
    "medical",
    "shopping",
    "celebration",
    "school",
    "account_balance",
    "work",
    "trending_up",
    "gift",
    "savings",
    "more"
)

@Composable
fun AccountingAccountsBudgetsTab(
    state: AccountingUiState,
    currencyUnit: BankCurrencyUnit,
    aStrings: AccountingStrings,
    fStrings: SmartFeatureStrings,
    onOpenTransfer: () -> Unit,
    onSaveAccount: (FinanceAccount) -> Unit,
    onDeleteAccount: (String) -> Unit,
    onSaveBudget: (categoryId: String, limitRial: Long) -> Unit,
    onDeleteBudget: (categoryId: String) -> Unit,
    onSaveCategory: (FinanceCategory) -> Unit,
    onDeleteCustomCategory: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val unitLabel = currencyUnitLabel(currencyUnit, fStrings)
    var editingAccount by remember { mutableStateOf<FinanceAccount?>(null) }
    var isNewAccountDialog by remember { mutableStateOf(false) }

    var showBudgetDialog by remember { mutableStateOf(false) }
    var editingBudgetItem by remember { mutableStateOf<BudgetProgressItem?>(null) }

    var editingCategory by remember { mutableStateOf<FinanceCategory?>(null) }
    var isNewCategoryDialog by remember { mutableStateOf(false) }

    val expenseCategories = remember(state.categories) {
        state.categories.filter { it.kind == FinanceCategoryKind.EXPENSE }
    }
    val incomeCategories = remember(state.categories) {
        state.categories.filter { it.kind == FinanceCategoryKind.INCOME }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Accounts Header + Quick Actions
        item(key = "accounts_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = aStrings.accountsSectionTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onOpenTransfer,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("acc_accounts_transfer_btn")
                    ) {
                        Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(aStrings.transferButton, style = MaterialTheme.typography.labelMedium)
                    }
                    FilledTonalButton(
                        onClick = {
                            editingAccount = null
                            isNewAccountDialog = true
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("acc_add_account_btn")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(aStrings.addAccountButton, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // Accounts List
        items(state.accountSnapshots, key = { it.account.id }) { snapshot ->
            AccountSnapshotCard(
                snapshot = snapshot,
                currencyUnit = currencyUnit,
                unitLabel = unitLabel,
                aStrings = aStrings,
                onClick = {
                    if (snapshot.isAutoDiscovered) {
                        editingAccount = snapshot.account.copy(
                            id = "acc_${UUID.randomUUID().toString().take(8)}",
                            openingBalanceRial = snapshot.latestSmsBalanceRial ?: snapshot.computedBalanceRial
                        )
                        isNewAccountDialog = true
                    } else {
                        editingAccount = snapshot.account
                        isNewAccountDialog = false
                    }
                }
            )
        }

        // 2. Monthly Budgets Section
        item(key = "budgets_header") {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = aStrings.budgetsSectionTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = {
                        editingBudgetItem = null
                        showBudgetDialog = true
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .testTag("acc_add_budget_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(aStrings.addBudgetButton, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        if (state.budgetProgress.isEmpty()) {
            item(key = "budgets_empty") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = aStrings.budgetEmptyHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(state.budgetProgress, key = { "budget_${it.category.id}" }) { bp ->
                BudgetProgressCard(
                    item = bp,
                    currencyUnit = currencyUnit,
                    unitLabel = unitLabel,
                    aStrings = aStrings,
                    onClick = {
                        editingBudgetItem = bp
                        showBudgetDialog = true
                    }
                )
            }
        }

        // 3. Categories Management Section
        item(key = "categories_header") {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = aStrings.categoriesSectionTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = {
                        editingCategory = null
                        isNewCategoryDialog = true
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .testTag("acc_add_category_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(aStrings.addCategoryButton, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        item(key = "cat_group_expense") {
            Text(
                text = aStrings.expenseLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.error
            )
        }
        items(expenseCategories, key = { "cat_${it.id}" }) { cat ->
            CategoryManageRow(
                category = cat,
                aStrings = aStrings,
                onEdit = {
                    editingCategory = cat
                    isNewCategoryDialog = false
                },
                onDelete = if (!cat.isBuiltIn) ({ onDeleteCustomCategory(cat.id) }) else null
            )
        }

        item(key = "cat_group_income") {
            Text(
                text = aStrings.incomeLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        items(incomeCategories, key = { "cat_${it.id}" }) { cat ->
            CategoryManageRow(
                category = cat,
                aStrings = aStrings,
                onEdit = {
                    editingCategory = cat
                    isNewCategoryDialog = false
                },
                onDelete = if (!cat.isBuiltIn) ({ onDeleteCustomCategory(cat.id) }) else null
            )
        }
    }

    // Account Editor Dialog
    if (isNewAccountDialog || editingAccount != null) {
        val currentAcc = editingAccount
        AccountEditorDialog(
            initial = currentAcc,
            isCreating = isNewAccountDialog,
            currencyUnit = currencyUnit,
            unitLabel = unitLabel,
            aStrings = aStrings,
            onSave = { saved ->
                onSaveAccount(saved)
                editingAccount = null
                isNewAccountDialog = false
            },
            onDelete = if (!isNewAccountDialog && currentAcc != null && !currentAcc.isDefault) {
                {
                    onDeleteAccount(currentAcc.id)
                    editingAccount = null
                }
            } else null,
            onDismiss = {
                editingAccount = null
                isNewAccountDialog = false
            }
        )
    }

    // Budget Editor Dialog
    if (showBudgetDialog) {
        BudgetEditorDialog(
            initial = editingBudgetItem,
            expenseCategories = expenseCategories,
            currencyUnit = currencyUnit,
            unitLabel = unitLabel,
            aStrings = aStrings,
            onSave = { catId, limitRial ->
                onSaveBudget(catId, limitRial)
                showBudgetDialog = false
                editingBudgetItem = null
            },
            onDelete = editingBudgetItem?.let { existing ->
                {
                    onDeleteBudget(existing.category.id)
                    showBudgetDialog = false
                    editingBudgetItem = null
                }
            },
            onDismiss = {
                showBudgetDialog = false
                editingBudgetItem = null
            }
        )
    }

    // Category Editor Dialog
    if (isNewCategoryDialog || editingCategory != null) {
        CategoryEditorDialog(
            initial = editingCategory,
            aStrings = aStrings,
            onSave = { saved ->
                onSaveCategory(saved)
                editingCategory = null
                isNewCategoryDialog = false
            },
            onDismiss = {
                editingCategory = null
                isNewCategoryDialog = false
            }
        )
    }
}

@Composable
private fun AccountSnapshotCard(
    snapshot: AccountBalanceSnapshot,
    currencyUnit: BankCurrencyUnit,
    unitLabel: String,
    aStrings: AccountingStrings,
    onClick: () -> Unit
) {
    val accent = accountingCategoryColor(snapshot.account.colorIndex)
    val balText = OfflineSmsAnalyzer.formatCurrencyAmount(
        snapshot.computedBalanceRial,
        currencyUnit,
        aStrings.isPersian
    )
    val balPrefix = if (snapshot.computedBalanceRial < 0L) "-" else ""

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("acc_account_card_${snapshot.account.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = 0.14f))
            ) {
                Icon(
                    imageVector = accountingAccountIcon(snapshot.account.type),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = snapshot.account.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (snapshot.isAutoDiscovered) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = aStrings.autoDetectedBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    } else if (snapshot.account.cardLast4.isNotBlank()) {
                        Text(
                            text = "•••• ${PhoneNumberUtilsExt.localizeDigits(snapshot.account.cardLast4, aStrings.isPersian)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (snapshot.account.bankName.isNotBlank()) {
                        Text(
                            text = snapshot.account.bankName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "$balPrefix$balText",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (snapshot.computedBalanceRial < 0L) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = unitLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun BudgetProgressCard(
    item: BudgetProgressItem,
    currencyUnit: BankCurrencyUnit,
    unitLabel: String,
    aStrings: AccountingStrings,
    onClick: () -> Unit
) {
    val isOver = item.fraction >= 1f
    val isWarning = item.fraction >= 0.8f && !isOver
    val barColor = when {
        isOver -> MaterialTheme.colorScheme.error
        isWarning -> Color(0xFFEF6C00)
        else -> MaterialTheme.colorScheme.primary
    }
    val pctText = PhoneNumberUtilsExt.localizeDigits("${(item.fraction * 100f).roundToInt()}%", aStrings.isPersian)
    val spentFormatted = "${OfflineSmsAnalyzer.formatCurrencyAmount(item.spentRial, currencyUnit, aStrings.isPersian)} $unitLabel"
    val statusFormatted = if (item.remainingRial >= 0L) {
        String.format(
            aStrings.budgetRemainingFormat,
            "${OfflineSmsAnalyzer.formatCurrencyAmount(item.remainingRial, currencyUnit, aStrings.isPersian)} $unitLabel"
        )
    } else {
        String.format(
            aStrings.budgetOverFormat,
            "${OfflineSmsAnalyzer.formatCurrencyAmount(-item.remainingRial, currencyUnit, aStrings.isPersian)} $unitLabel"
        )
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (isOver) 1.5.dp else 1.dp,
            color = if (isOver) MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("acc_budget_card_${item.category.id}")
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = accountingCategoryIcon(item.category.iconKey),
                        contentDescription = null,
                        tint = accountingCategoryColor(item.category.colorIndex),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = item.category.localizedName(aStrings.isPersian),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isOver || isWarning) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = barColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = pctText,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = barColor
                    )
                }
            }

            LinearProgressIndicator(
                progress = { item.fraction.coerceIn(0f, 1f) },
                color = barColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = String.format(aStrings.budgetSpentFormat, spentFormatted),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = statusFormatted,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CategoryManageRow(
    category: FinanceCategory,
    aStrings: AccountingStrings,
    onEdit: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val accent = accountingCategoryColor(category.colorIndex)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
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
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.15f))
            ) {
                Icon(
                    imageVector = accountingCategoryIcon(category.iconKey),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = category.localizedName(aStrings.isPersian),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (category.keywordsCsv.isNotBlank()) {
                    Text(
                        text = category.keywordsCsv,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onEdit,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = aStrings.saveAction,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (onDelete != null) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = aStrings.deleteAction,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountEditorDialog(
    initial: FinanceAccount?,
    isCreating: Boolean,
    currencyUnit: BankCurrencyUnit,
    unitLabel: String,
    aStrings: AccountingStrings,
    onSave: (FinanceAccount) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var type by remember { mutableStateOf(initial?.type ?: FinanceAccountType.BANK) }
    var bankName by remember { mutableStateOf(initial?.bankName.orEmpty()) }
    var cardLast4 by remember { mutableStateOf(initial?.cardLast4.orEmpty()) }
    var openingBalanceText by remember {
        mutableStateOf(
            initial?.openingBalanceRial?.takeIf { it > 0L }?.let { rialToEditableInput(it, currencyUnit) }.orEmpty()
        )
    }
    var colorIndex by remember { mutableIntStateOf(initial?.colorIndex ?: 0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isCreating) aStrings.addAccountButton else aStrings.accountNameLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(aStrings.accountNameLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("acc_dialog_name_input")
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val types = listOf(
                        FinanceAccountType.BANK to aStrings.accountTypeBank,
                        FinanceAccountType.CARD to aStrings.accountTypeCard,
                        FinanceAccountType.CASH to aStrings.accountTypeCash,
                        FinanceAccountType.SAVINGS to aStrings.accountTypeSavings
                    )
                    items(types) { (t, label) ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(label) }
                        )
                    }
                }

                if (type != FinanceAccountType.CASH) {
                    OutlinedTextField(
                        value = bankName,
                        onValueChange = { bankName = it },
                        label = { Text(aStrings.linkedBankNameLabel) },
                        placeholder = { Text(aStrings.linkedBankNameHint) },
                        supportingText = { Text(aStrings.convertToSavedAccountHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = cardLast4,
                        onValueChange = { cardLast4 = it.filter { ch -> ch.isDigit() }.take(4) },
                        label = { Text(aStrings.cardLast4Label) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = openingBalanceText,
                    onValueChange = { openingBalanceText = it },
                    label = { Text("${aStrings.openingBalanceLabel} ($unitLabel)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                ColorPickerStrip(
                    selectedIndex = colorIndex,
                    onSelect = { colorIndex = it }
                )

                if (onDelete != null) {
                    OutlinedButton(
                        onClick = onDelete,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(aStrings.deleteAction, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.trim().isNotEmpty(),
                onClick = {
                    val openingRial = parseUserAmountToRial(openingBalanceText, currencyUnit) ?: 0L
                    onSave(
                        FinanceAccount(
                            id = initial?.id?.takeIf { !it.startsWith("auto_bank_") }
                                ?: "acc_${UUID.randomUUID().toString().take(8)}",
                            name = name.trim(),
                            type = type,
                            bankName = bankName.trim(),
                            cardLast4 = cardLast4.trim(),
                            openingBalanceRial = openingRial,
                            colorIndex = colorIndex,
                            iconKey = type.name.lowercase(),
                            isDefault = initial?.isDefault ?: false,
                            createdAtMillis = initial?.createdAtMillis ?: System.currentTimeMillis()
                        )
                    )
                },
                modifier = Modifier.testTag("acc_dialog_save_btn")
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
private fun BudgetEditorDialog(
    initial: BudgetProgressItem?,
    expenseCategories: List<FinanceCategory>,
    currencyUnit: BankCurrencyUnit,
    unitLabel: String,
    aStrings: AccountingStrings,
    onSave: (categoryId: String, limitRial: Long) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    var selectedCatId by remember {
        mutableStateOf(initial?.category?.id ?: expenseCategories.firstOrNull()?.id.orEmpty())
    }
    var limitText by remember {
        mutableStateOf(initial?.let { rialToEditableInput(it.limitRial, currencyUnit) }.orEmpty())
    }
    val parsedLimit = parseUserAmountToRial(limitText, currencyUnit)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = aStrings.addBudgetButton,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = aStrings.categoryLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(expenseCategories, key = { it.id }) { cat ->
                        FilterChip(
                            selected = selectedCatId == cat.id,
                            onClick = { selectedCatId = cat.id },
                            label = { Text(cat.localizedName(aStrings.isPersian)) }
                        )
                    }
                }
                OutlinedTextField(
                    value = limitText,
                    onValueChange = { limitText = it },
                    label = { Text("${aStrings.budgetMonthlyLimitLabel} ($unitLabel)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("budget_limit_input")
                )
                if (onDelete != null) {
                    OutlinedButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(aStrings.deleteAction, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedCatId.isNotBlank() && parsedLimit != null && parsedLimit > 0L,
                onClick = {
                    parsedLimit?.let { onSave(selectedCatId, it) }
                },
                modifier = Modifier.testTag("budget_save_btn")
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
private fun CategoryEditorDialog(
    initial: FinanceCategory?,
    aStrings: AccountingStrings,
    onSave: (FinanceCategory) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial?.localizedName(aStrings.isPersian).orEmpty()) }
    var kind by remember { mutableStateOf(initial?.kind ?: FinanceCategoryKind.EXPENSE) }
    var keywords by remember { mutableStateOf(initial?.keywordsCsv.orEmpty()) }
    var colorIndex by remember { mutableIntStateOf(initial?.colorIndex ?: 0) }
    var iconKey by remember { mutableStateOf(initial?.iconKey ?: "shopping") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initial == null) aStrings.addCategoryButton else aStrings.categoryNameLabel,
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
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(aStrings.categoryNameLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cat_name_input")
                )

                if (initial == null || !initial.isBuiltIn) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = kind == FinanceCategoryKind.EXPENSE,
                            onClick = { kind = FinanceCategoryKind.EXPENSE },
                            label = { Text(aStrings.expenseLabel) }
                        )
                        FilterChip(
                            selected = kind == FinanceCategoryKind.INCOME,
                            onClick = { kind = FinanceCategoryKind.INCOME },
                            label = { Text(aStrings.incomeLabel) }
                        )
                    }
                }

                OutlinedTextField(
                    value = keywords,
                    onValueChange = { keywords = it },
                    label = { Text(aStrings.categoryKeywordsLabel) },
                    placeholder = { Text(aStrings.categoryKeywordsHint) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                ColorPickerStrip(selectedIndex = colorIndex, onSelect = { colorIndex = it })

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CategoryIconKeys) { key ->
                        val selected = iconKey == key
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { iconKey = key }
                        ) {
                            Icon(
                                imageVector = accountingCategoryIcon(key),
                                contentDescription = key,
                                tint = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.trim().isNotEmpty(),
                onClick = {
                    val trimmed = name.trim()
                    onSave(
                        FinanceCategory(
                            id = initial?.id ?: "cat_custom_${UUID.randomUUID().toString().take(8)}",
                            nameFa = if (aStrings.isPersian) trimmed else (initial?.nameFa?.ifBlank { trimmed } ?: trimmed),
                            nameEn = if (!aStrings.isPersian) trimmed else (initial?.nameEn?.ifBlank { trimmed } ?: trimmed),
                            kind = kind,
                            iconKey = iconKey,
                            colorIndex = colorIndex,
                            keywordsCsv = keywords.trim(),
                            isBuiltIn = initial?.isBuiltIn ?: false,
                            sortOrder = initial?.sortOrder ?: 50
                        )
                    )
                },
                modifier = Modifier.testTag("cat_save_btn")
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
private fun ColorPickerStrip(
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(10) { idx ->
            val color = accountingCategoryColor(idx)
            val isSelected = selectedIndex == idx
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(
                        width = if (isSelected) 2.5.dp else 0.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                        shape = CircleShape
                    )
                    .clickable { onSelect(idx) }
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
