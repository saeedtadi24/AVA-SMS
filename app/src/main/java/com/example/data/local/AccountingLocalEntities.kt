package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "finance_accounts")
data class FinanceAccountEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String = "BANK",
    val bankName: String = "",
    val cardLast4: String = "",
    val openingBalanceRial: Long = 0L,
    val colorIndex: Int = 0,
    val iconKey: String = "bank",
    val isDefault: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "finance_categories")
data class FinanceCategoryEntity(
    @PrimaryKey val id: String,
    val nameFa: String,
    val nameEn: String,
    val kind: String = "EXPENSE",
    val iconKey: String = "category",
    val colorIndex: Int = 0,
    val keywordsCsv: String = "",
    val isBuiltIn: Boolean = false,
    val sortOrder: Int = 0
)

@Entity(tableName = "manual_vouchers")
data class ManualVoucherEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val type: String = "EXPENSE",
    val amountRial: Long,
    val accountId: String,
    val toAccountId: String? = null,
    val categoryId: String,
    val title: String,
    val note: String = "",
    val dateMillis: Long
)

@Entity(tableName = "sms_tx_metadata")
data class SmsTxMetadataEntity(
    @PrimaryKey val messageId: Long,
    val categoryId: String? = null,
    val accountId: String? = null,
    val note: String = ""
)

@Entity(tableName = "monthly_budgets")
data class MonthlyBudgetEntity(
    @PrimaryKey val categoryId: String,
    val limitRial: Long,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "debt_records")
data class DebtRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val type: String = "DEBT",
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

@Entity(tableName = "custom_bank_rules")
data class CustomBankRuleEntity(
    @PrimaryKey val id: String,
    val bankName: String,
    val sendersCsv: String,
    val depositKeywordsCsv: String = "واریز,بستانکار",
    val withdrawalKeywordsCsv: String = "برداشت,خرید,پرداخت,بدهکار",
    val amountPrefixCsv: String = "مبلغ",
    val balancePrefixCsv: String = "مانده,موجودی",
    val defaultCurrency: String = "RIAL",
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
