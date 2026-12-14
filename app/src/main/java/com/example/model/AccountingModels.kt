package com.example.model

enum class FinanceAccountType {
    BANK,
    CARD,
    CASH,
    SAVINGS
}

enum class FinanceCategoryKind {
    EXPENSE,
    INCOME
}

enum class LedgerEntryType {
    EXPENSE,
    INCOME,
    TRANSFER
}

enum class LedgerEntrySource {
    BANK_SMS,
    MANUAL
}

enum class DebtRecordType {
    DEBT,
    RECEIVABLE,
    INSTALLMENT,
    CHECK
}

enum class AccountingPeriodFilter {
    DAYS_7,
    DAYS_30,
    DAYS_90,
    CURRENT_MONTH,
    ALL
}

data class FinanceAccount(
    val id: String,
    val name: String,
    val type: FinanceAccountType = FinanceAccountType.BANK,
    val bankName: String = "",
    val cardLast4: String = "",
    val openingBalanceRial: Long = 0L,
    val colorIndex: Int = 0,
    val iconKey: String = "bank",
    val isDefault: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class FinanceCategory(
    val id: String,
    val nameFa: String,
    val nameEn: String,
    val kind: FinanceCategoryKind,
    val iconKey: String = "category",
    val colorIndex: Int = 0,
    val keywordsCsv: String = "",
    val isBuiltIn: Boolean = false,
    val sortOrder: Int = 0
) {
    fun localizedName(isPersian: Boolean): String =
        if (isPersian) nameFa.ifBlank { nameEn } else nameEn.ifBlank { nameFa }
}

data class ManualVoucher(
    val id: Long = 0L,
    val type: LedgerEntryType,
    val amountRial: Long,
    val accountId: String,
    val toAccountId: String? = null,
    val categoryId: String,
    val title: String,
    val note: String = "",
    val dateMillis: Long = System.currentTimeMillis()
)

data class SmsTxMetadata(
    val messageId: Long,
    val categoryId: String? = null,
    val accountId: String? = null,
    val note: String = ""
)

data class MonthlyBudget(
    val categoryId: String,
    val limitRial: Long,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class DebtRecord(
    val id: Long = 0L,
    val type: DebtRecordType,
    val title: String,
    val counterparty: String = "",
    val amountRial: Long,
    val dueDateMillis: Long,
    val note: String = "",
    val checkNumber: String = "",
    val isSettled: Boolean = false,
    val settledAtMillis: Long? = null,
    val reminderEnabled: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class CustomBankSmsRule(
    val id: String,
    val bankName: String,
    val sendersCsv: String,
    val depositKeywordsCsv: String = "واریز,بستانکار",
    val withdrawalKeywordsCsv: String = "برداشت,خرید,پرداخت,بدهکار",
    val amountPrefixCsv: String = "مبلغ",
    val balancePrefixCsv: String = "مانده,موجودی",
    val defaultCurrency: BankCurrencyUnit = BankCurrencyUnit.RIAL,
    val amountRegex: String = "",
    val balanceRegex: String = "",
    val depositRegex: String = "",
    val withdrawalRegex: String = "",
    val excludeRegex: String = "",
    val sampleSmsBody: String = "",
    val sampleSmsSender: String = "",
    val isEnabled: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class BankRuleTestResult(
    val matched: Boolean,
    val bankName: String = "",
    val isDeposit: Boolean? = null,
    val amountRial: Long? = null,
    val balanceRial: Long? = null,
    val errorMessage: String? = null,
    val matchedByCustomRule: Boolean = false
)

data class UnifiedLedgerEntry(
    val uniqueId: String,
    val source: LedgerEntrySource,
    val type: LedgerEntryType,
    val amountRial: Long,
    val dateMillis: Long,
    val title: String,
    val subtitle: String,
    val note: String,
    val bankOrAccountName: String,
    val accountId: String?,
    val toAccountId: String?,
    val toAccountName: String?,
    val categoryId: String,
    val balanceRial: Long?,
    val smsMessageId: Long? = null,
    val smsThreadId: Long? = null,
    val smsAddress: String? = null,
    val smsSenderKey: String? = null,
    val smsBody: String? = null,
    val manualVoucherId: Long? = null
)

data class AccountBalanceSnapshot(
    val account: FinanceAccount,
    val computedBalanceRial: Long,
    val latestSmsBalanceRial: Long? = null,
    val incomeRial: Long = 0L,
    val expenseRial: Long = 0L,
    val txCount: Int = 0,
    val isAutoDiscovered: Boolean = false
)

data class BudgetProgressItem(
    val category: FinanceCategory,
    val limitRial: Long,
    val spentRial: Long,
    val remainingRial: Long,
    val fraction: Float
)

data class MonthlyTrendPoint(
    val year: Int,
    val month: Int,
    val label: String,
    val incomeRial: Long,
    val expenseRial: Long
)

data class CategorySpendSlice(
    val category: FinanceCategory,
    val amountRial: Long,
    val fraction: Float,
    val txCount: Int
)

data class BankVolumeItem(
    val bankName: String,
    val depositsRial: Long,
    val withdrawalsRial: Long,
    val txCount: Int
) {
    val totalVolumeRial: Long get() = depositsRial + withdrawalsRial
}

data class SmsInboxSample(
    val messageId: Long,
    val address: String,
    val body: String,
    val dateMillis: Long
)

data class AccountingUiState(
    val isLoading: Boolean = false,
    val entries: List<UnifiedLedgerEntry> = emptyList(),
    val accounts: List<FinanceAccount> = emptyList(),
    val accountSnapshots: List<AccountBalanceSnapshot> = emptyList(),
    val categories: List<FinanceCategory> = emptyList(),
    val budgets: List<MonthlyBudget> = emptyList(),
    val budgetProgress: List<BudgetProgressItem> = emptyList(),
    val debts: List<DebtRecord> = emptyList(),
    val customBankRules: List<CustomBankSmsRule> = emptyList(),
    val monthlyTrend: List<MonthlyTrendPoint> = emptyList(),
    val categorySlices: List<CategorySpendSlice> = emptyList(),
    val bankVolumes: List<BankVolumeItem> = emptyList(),
    val totalNetWorthRial: Long = 0L,
    val currentMonthIncomeRial: Long = 0L,
    val currentMonthExpenseRial: Long = 0L,
    val currentMonthNetRial: Long = 0L,
    val recentInboxSamples: List<SmsInboxSample> = emptyList()
)
