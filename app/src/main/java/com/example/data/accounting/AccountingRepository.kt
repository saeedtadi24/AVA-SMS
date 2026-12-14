package com.example.data.accounting

import android.content.Context
import com.example.data.local.AvaSmsDatabase
import com.example.data.local.CustomBankRuleEntity
import com.example.data.local.DebtRecordEntity
import com.example.data.local.FinanceAccountEntity
import com.example.data.local.FinanceCategoryEntity
import com.example.data.local.ManualVoucherEntity
import com.example.data.local.MonthlyBudgetEntity
import com.example.data.local.SmsTxMetadataEntity
import com.example.data.telephony.TelephonySmsDataSource
import com.example.model.BankCurrencyUnit
import com.example.model.CustomBankSmsRule
import com.example.model.DebtRecord
import com.example.model.DebtRecordType
import com.example.model.FinanceAccount
import com.example.model.FinanceAccountType
import com.example.model.FinanceCategory
import com.example.model.FinanceCategoryKind
import com.example.model.LedgerEntryType
import com.example.model.ManualVoucher
import com.example.model.MonthlyBudget
import com.example.model.SmsInboxSample
import com.example.model.SmsMessage
import com.example.model.SmsTxMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class AccountingRepository(private val context: Context) {

    private val db = AvaSmsDatabase.getInstance(context)
    private val accountDao = db.financeAccountDao()
    private val categoryDao = db.financeCategoryDao()
    private val voucherDao = db.manualVoucherDao()
    private val smsMetaDao = db.smsTxMetadataDao()
    private val budgetDao = db.monthlyBudgetDao()
    private val debtDao = db.debtRecordDao()
    private val bankRuleDao = db.customBankRuleDao()
    private val telephony = TelephonySmsDataSource(context)

    val accountsFlow: Flow<List<FinanceAccount>> = accountDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val categoriesFlow: Flow<List<FinanceCategory>> = categoryDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val manualVouchersFlow: Flow<List<ManualVoucher>> = voucherDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val smsMetadataFlow: Flow<List<SmsTxMetadata>> = smsMetaDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val budgetsFlow: Flow<List<MonthlyBudget>> = budgetDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val debtsFlow: Flow<List<DebtRecord>> = debtDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val customBankRulesFlow: Flow<List<CustomBankSmsRule>> = bankRuleDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun ensureDefaultsSeeded() = withContext(Dispatchers.IO) {
        if (categoryDao.count() == 0) {
            categoryDao.insertAllIgnore(defaultCategories().map { it.toEntity() })
        }
        if (accountDao.count() == 0) {
            accountDao.insertAllIgnore(defaultAccounts().map { it.toEntity() })
        }
    }

    suspend fun loadRecentInboxMessages(maxCount: Int = 1200): List<SmsMessage> = withContext(Dispatchers.IO) {
        telephony.loadRecentInboxMessagesForAnalysis(maxCount = maxCount)
    }

    suspend fun loadRecentInboxSamples(maxCount: Int = 120): List<SmsInboxSample> = withContext(Dispatchers.IO) {
        telephony.loadRecentInboxMessagesForAnalysis(maxCount = maxCount)
            .filter { it.isIncoming && it.body.isNotBlank() }
            .map { SmsInboxSample(it.id, it.address, it.body, it.dateMillis) }
    }

    // ---- Accounts ----
    suspend fun saveAccount(account: FinanceAccount) = withContext(Dispatchers.IO) {
        accountDao.upsert(account.toEntity())
    }

    suspend fun deleteAccount(id: String) = withContext(Dispatchers.IO) {
        accountDao.deleteById(id)
    }

    // ---- Categories ----
    suspend fun saveCategory(category: FinanceCategory) = withContext(Dispatchers.IO) {
        categoryDao.upsert(category.toEntity())
    }

    suspend fun deleteCustomCategory(id: String) = withContext(Dispatchers.IO) {
        categoryDao.deleteCustomById(id)
    }

    // ---- Manual Vouchers ----
    suspend fun saveManualVoucher(voucher: ManualVoucher): Long = withContext(Dispatchers.IO) {
        voucherDao.upsert(voucher.toEntity())
    }

    suspend fun deleteManualVoucher(id: Long) = withContext(Dispatchers.IO) {
        voucherDao.deleteById(id)
    }

    // ---- SMS Tx Metadata (category, account, note override) ----
    suspend fun saveSmsTxMetadata(meta: SmsTxMetadata) = withContext(Dispatchers.IO) {
        smsMetaDao.upsert(meta.toEntity())
    }

    // ---- Budgets ----
    suspend fun saveMonthlyBudget(categoryId: String, limitRial: Long) = withContext(Dispatchers.IO) {
        if (limitRial <= 0L) {
            budgetDao.deleteByCategoryId(categoryId)
        } else {
            budgetDao.upsert(
                MonthlyBudgetEntity(
                    categoryId = categoryId,
                    limitRial = limitRial,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun deleteMonthlyBudget(categoryId: String) = withContext(Dispatchers.IO) {
        budgetDao.deleteByCategoryId(categoryId)
    }

    // ---- Debts, Receivables, Installments & Checks ----
    suspend fun saveDebtRecord(record: DebtRecord): Long = withContext(Dispatchers.IO) {
        debtDao.upsert(record.toEntity())
    }

    suspend fun setDebtSettled(
        record: DebtRecord,
        settled: Boolean,
        postVoucherAccountId: String? = null
    ) = withContext(Dispatchers.IO) {
        val now = if (settled) System.currentTimeMillis() else null
        debtDao.updateSettled(record.id, settled, now)
        if (settled && !postVoucherAccountId.isNullOrBlank() && record.amountRial > 0L) {
            val isIncome = record.type == DebtRecordType.RECEIVABLE
            val categoryId = if (isIncome) CAT_INCOME_OTHER else CAT_EXPENSE_DEBT
            voucherDao.upsert(
                ManualVoucherEntity(
                    type = if (isIncome) LedgerEntryType.INCOME.name else LedgerEntryType.EXPENSE.name,
                    amountRial = record.amountRial,
                    accountId = postVoucherAccountId,
                    toAccountId = null,
                    categoryId = categoryId,
                    title = record.title,
                    note = record.counterparty.ifBlank { record.note },
                    dateMillis = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun deleteDebtRecord(id: Long) = withContext(Dispatchers.IO) {
        debtDao.deleteById(id)
    }

    // ---- Custom Bank SMS Rules ----
    suspend fun saveCustomBankRule(rule: CustomBankSmsRule) = withContext(Dispatchers.IO) {
        bankRuleDao.upsert(rule.toEntity())
    }

    suspend fun setCustomBankRuleEnabled(id: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        bankRuleDao.setEnabled(id, enabled)
    }

    suspend fun deleteCustomBankRule(id: String) = withContext(Dispatchers.IO) {
        bankRuleDao.deleteById(id)
    }

    // ---- Full Offline Backup Import ----
    suspend fun importBackupBundle(
        accounts: List<FinanceAccount>,
        categories: List<FinanceCategory>,
        vouchers: List<ManualVoucher>,
        smsMetadata: List<SmsTxMetadata>,
        budgets: List<MonthlyBudget>,
        debts: List<DebtRecord>,
        bankRules: List<CustomBankSmsRule>
    ) = withContext(Dispatchers.IO) {
        categories.forEach { categoryDao.upsert(it.toEntity()) }
        accounts.forEach { accountDao.upsert(it.toEntity()) }
        vouchers.forEach { voucherDao.upsert(it.toEntity()) }
        smsMetadata.forEach { smsMetaDao.upsert(it.toEntity()) }
        budgets.forEach { budgetDao.upsert(it.toEntity()) }
        debts.forEach { debtDao.upsert(it.toEntity()) }
        bankRules.forEach { bankRuleDao.upsert(it.toEntity()) }
    }

    companion object {
        const val DEFAULT_CASH_ACCOUNT_ID = "acc_cash_wallet"
        const val CAT_EXPENSE_FOOD = "cat_exp_food"
        const val CAT_EXPENSE_TRANSPORT = "cat_exp_transport"
        const val CAT_EXPENSE_HOUSING = "cat_exp_housing"
        const val CAT_EXPENSE_BILLS = "cat_exp_bills"
        const val CAT_EXPENSE_HEALTH = "cat_exp_health"
        const val CAT_EXPENSE_SHOPPING = "cat_exp_shopping"
        const val CAT_EXPENSE_ENTERTAINMENT = "cat_exp_entertainment"
        const val CAT_EXPENSE_EDUCATION = "cat_exp_education"
        const val CAT_EXPENSE_DEBT = "cat_exp_debt"
        const val CAT_EXPENSE_OTHER = "cat_exp_other"
        const val CAT_INCOME_SALARY = "cat_inc_salary"
        const val CAT_INCOME_SIDE = "cat_inc_side"
        const val CAT_INCOME_GIFT = "cat_inc_gift"
        const val CAT_INCOME_OTHER = "cat_inc_other"
        const val CAT_TRANSFER = "cat_transfer"

        fun defaultAccounts(): List<FinanceAccount> = listOf(
            FinanceAccount(
                id = DEFAULT_CASH_ACCOUNT_ID,
                name = "کیف‌پول نقدی",
                type = FinanceAccountType.CASH,
                bankName = "",
                openingBalanceRial = 0L,
                colorIndex = 0,
                iconKey = "wallet",
                isDefault = true
            )
        )

        fun defaultCategories(): List<FinanceCategory> = listOf(
            FinanceCategory(
                id = CAT_EXPENSE_FOOD,
                nameFa = "خوراک و رستوران",
                nameEn = "Food & Dining",
                kind = FinanceCategoryKind.EXPENSE,
                iconKey = "restaurant",
                colorIndex = 0,
                keywordsCsv = "سوپرمارکت,هایپر,رستوران,کافه,نانوایی,فروشگاه,افق کوروش,رفاه,اسنپ فود,تپسی فود",
                isBuiltIn = true,
                sortOrder = 0
            ),
            FinanceCategory(
                id = CAT_EXPENSE_TRANSPORT,
                nameFa = "حمل‌ونقل و سوخت",
                nameEn = "Transport & Fuel",
                kind = FinanceCategoryKind.EXPENSE,
                iconKey = "directions_car",
                colorIndex = 1,
                keywordsCsv = "بنزین,پمپ,اسنپ,تپسی,تاکسی,مترو,بلیت,اتوبوس,پارکینگ,عوارض",
                isBuiltIn = true,
                sortOrder = 1
            ),
            FinanceCategory(
                id = CAT_EXPENSE_HOUSING,
                nameFa = "مسکن و اجاره",
                nameEn = "Housing & Rent",
                kind = FinanceCategoryKind.EXPENSE,
                iconKey = "home",
                colorIndex = 2,
                keywordsCsv = "اجاره,شارژ ساختمان,ملک,خانه,تعمیر",
                isBuiltIn = true,
                sortOrder = 2
            ),
            FinanceCategory(
                id = CAT_EXPENSE_BILLS,
                nameFa = "قبوض و اینترنت",
                nameEn = "Bills & Telecom",
                kind = FinanceCategoryKind.EXPENSE,
                iconKey = "receipt",
                colorIndex = 3,
                keywordsCsv = "قبض,برق,گاز,اب,تلفن,اینترنت,شارژ,مخابرات,همراه,ایرانسل",
                isBuiltIn = true,
                sortOrder = 3
            ),
            FinanceCategory(
                id = CAT_EXPENSE_HEALTH,
                nameFa = "درمان و سلامت",
                nameEn = "Health & Medical",
                kind = FinanceCategoryKind.EXPENSE,
                iconKey = "medical",
                colorIndex = 4,
                keywordsCsv = "داروخانه,پزشک,بیمارستان,درمانگاه,دندانپزشک,آزمایشگاه,بیمه",
                isBuiltIn = true,
                sortOrder = 4
            ),
            FinanceCategory(
                id = CAT_EXPENSE_SHOPPING,
                nameFa = "خرید و پوشاک",
                nameEn = "Shopping",
                kind = FinanceCategoryKind.EXPENSE,
                iconKey = "shopping",
                colorIndex = 5,
                keywordsCsv = "خرید,فروشگاه,پوشاک,کفش,دیجی,باسلام,بازار,لوازم",
                isBuiltIn = true,
                sortOrder = 5
            ),
            FinanceCategory(
                id = CAT_EXPENSE_ENTERTAINMENT,
                nameFa = "تفریح و سفر",
                nameEn = "Leisure & Travel",
                kind = FinanceCategoryKind.EXPENSE,
                iconKey = "celebration",
                colorIndex = 6,
                keywordsCsv = "سینما,هتل,سفر,تور,کافی شاپ,باشگاه,ورزش",
                isBuiltIn = true,
                sortOrder = 6
            ),
            FinanceCategory(
                id = CAT_EXPENSE_EDUCATION,
                nameFa = "آموزش و کتاب",
                nameEn = "Education",
                kind = FinanceCategoryKind.EXPENSE,
                iconKey = "school",
                colorIndex = 7,
                keywordsCsv = "کتاب,دوره,آموزش,دانشگاه,شهریه,کلاس",
                isBuiltIn = true,
                sortOrder = 7
            ),
            FinanceCategory(
                id = CAT_EXPENSE_DEBT,
                nameFa = "قسط، وام و کارمزد",
                nameEn = "Installment & Fees",
                kind = FinanceCategoryKind.EXPENSE,
                iconKey = "account_balance",
                colorIndex = 8,
                keywordsCsv = "قسط,اقساط,وام,تسهیلات,کارمزد,چک,بدهی",
                isBuiltIn = true,
                sortOrder = 8
            ),
            FinanceCategory(
                id = CAT_EXPENSE_OTHER,
                nameFa = "سایر هزینه‌ها",
                nameEn = "Other Expenses",
                kind = FinanceCategoryKind.EXPENSE,
                iconKey = "more",
                colorIndex = 9,
                keywordsCsv = "",
                isBuiltIn = true,
                sortOrder = 99
            ),
            FinanceCategory(
                id = CAT_INCOME_SALARY,
                nameFa = "حقوق و دستمزد",
                nameEn = "Salary & Wages",
                kind = FinanceCategoryKind.INCOME,
                iconKey = "work",
                colorIndex = 0,
                keywordsCsv = "حقوق,دستمزد,مزایا,پاداش",
                isBuiltIn = true,
                sortOrder = 0
            ),
            FinanceCategory(
                id = CAT_INCOME_SIDE,
                nameFa = "درآمد پروژه و کسب‌وکار",
                nameEn = "Business & Freelance",
                kind = FinanceCategoryKind.INCOME,
                iconKey = "trending_up",
                colorIndex = 1,
                keywordsCsv = "فروش,پروژه,مشتری,پورسانت,سود",
                isBuiltIn = true,
                sortOrder = 1
            ),
            FinanceCategory(
                id = CAT_INCOME_GIFT,
                nameFa = "هدیه و بازگشت وجه",
                nameEn = "Gift & Refund",
                kind = FinanceCategoryKind.INCOME,
                iconKey = "gift",
                colorIndex = 2,
                keywordsCsv = "برگشت وجه,هدیه,یارانه,سود سپرده",
                isBuiltIn = true,
                sortOrder = 2
            ),
            FinanceCategory(
                id = CAT_INCOME_OTHER,
                nameFa = "سایر درآمدها",
                nameEn = "Other Income",
                kind = FinanceCategoryKind.INCOME,
                iconKey = "savings",
                colorIndex = 3,
                keywordsCsv = "",
                isBuiltIn = true,
                sortOrder = 99
            )
        )
    }

    private fun FinanceAccountEntity.toDomain() = FinanceAccount(
        id = id,
        name = name,
        type = runCatching { FinanceAccountType.valueOf(type) }.getOrDefault(FinanceAccountType.BANK),
        bankName = bankName,
        cardLast4 = cardLast4,
        openingBalanceRial = openingBalanceRial,
        colorIndex = colorIndex,
        iconKey = iconKey,
        isDefault = isDefault,
        createdAtMillis = createdAtMillis
    )

    private fun FinanceAccount.toEntity() = FinanceAccountEntity(
        id = id,
        name = name,
        type = type.name,
        bankName = bankName,
        cardLast4 = cardLast4,
        openingBalanceRial = openingBalanceRial,
        colorIndex = colorIndex,
        iconKey = iconKey,
        isDefault = isDefault,
        createdAtMillis = createdAtMillis
    )

    private fun FinanceCategoryEntity.toDomain() = FinanceCategory(
        id = id,
        nameFa = nameFa,
        nameEn = nameEn,
        kind = runCatching { FinanceCategoryKind.valueOf(kind) }.getOrDefault(FinanceCategoryKind.EXPENSE),
        iconKey = iconKey,
        colorIndex = colorIndex,
        keywordsCsv = keywordsCsv,
        isBuiltIn = isBuiltIn,
        sortOrder = sortOrder
    )

    private fun FinanceCategory.toEntity() = FinanceCategoryEntity(
        id = id,
        nameFa = nameFa,
        nameEn = nameEn,
        kind = kind.name,
        iconKey = iconKey,
        colorIndex = colorIndex,
        keywordsCsv = keywordsCsv,
        isBuiltIn = isBuiltIn,
        sortOrder = sortOrder
    )

    private fun ManualVoucherEntity.toDomain() = ManualVoucher(
        id = id,
        type = runCatching { LedgerEntryType.valueOf(type) }.getOrDefault(LedgerEntryType.EXPENSE),
        amountRial = amountRial,
        accountId = accountId,
        toAccountId = toAccountId,
        categoryId = categoryId,
        title = title,
        note = note,
        dateMillis = dateMillis
    )

    private fun ManualVoucher.toEntity() = ManualVoucherEntity(
        id = id,
        type = type.name,
        amountRial = amountRial,
        accountId = accountId,
        toAccountId = toAccountId,
        categoryId = categoryId,
        title = title,
        note = note,
        dateMillis = dateMillis
    )

    private fun SmsTxMetadataEntity.toDomain() = SmsTxMetadata(
        messageId = messageId,
        categoryId = categoryId,
        accountId = accountId,
        note = note
    )

    private fun SmsTxMetadata.toEntity() = SmsTxMetadataEntity(
        messageId = messageId,
        categoryId = categoryId,
        accountId = accountId,
        note = note
    )

    private fun MonthlyBudgetEntity.toDomain() = MonthlyBudget(
        categoryId = categoryId,
        limitRial = limitRial,
        updatedAtMillis = updatedAtMillis
    )

    private fun MonthlyBudget.toEntity() = MonthlyBudgetEntity(
        categoryId = categoryId,
        limitRial = limitRial,
        updatedAtMillis = updatedAtMillis
    )

    private fun DebtRecordEntity.toDomain() = DebtRecord(
        id = id,
        type = runCatching { DebtRecordType.valueOf(type) }.getOrDefault(DebtRecordType.DEBT),
        title = title,
        counterparty = counterparty,
        amountRial = amountRial,
        dueDateMillis = dueDateMillis,
        note = note,
        checkNumber = checkNumber,
        isSettled = isSettled,
        settledAtMillis = settledAtMillis,
        reminderEnabled = reminderEnabled,
        createdAtMillis = createdAtMillis
    )

    private fun DebtRecord.toEntity() = DebtRecordEntity(
        id = id,
        type = type.name,
        title = title,
        counterparty = counterparty,
        amountRial = amountRial,
        dueDateMillis = dueDateMillis,
        note = note,
        checkNumber = checkNumber,
        isSettled = isSettled,
        settledAtMillis = settledAtMillis,
        reminderEnabled = reminderEnabled,
        createdAtMillis = createdAtMillis
    )

    private fun CustomBankRuleEntity.toDomain() = CustomBankSmsRule(
        id = id,
        bankName = bankName,
        sendersCsv = sendersCsv,
        depositKeywordsCsv = depositKeywordsCsv,
        withdrawalKeywordsCsv = withdrawalKeywordsCsv,
        amountPrefixCsv = amountPrefixCsv,
        balancePrefixCsv = balancePrefixCsv,
        defaultCurrency = runCatching { BankCurrencyUnit.valueOf(defaultCurrency) }
            .getOrDefault(BankCurrencyUnit.RIAL),
        amountRegex = amountRegex,
        balanceRegex = balanceRegex,
        depositRegex = depositRegex,
        withdrawalRegex = withdrawalRegex,
        excludeRegex = excludeRegex,
        sampleSmsBody = sampleSmsBody,
        sampleSmsSender = sampleSmsSender,
        isEnabled = isEnabled,
        createdAtMillis = createdAtMillis
    )

    private fun CustomBankSmsRule.toEntity() = CustomBankRuleEntity(
        id = id,
        bankName = bankName,
        sendersCsv = sendersCsv,
        depositKeywordsCsv = depositKeywordsCsv,
        withdrawalKeywordsCsv = withdrawalKeywordsCsv,
        amountPrefixCsv = amountPrefixCsv,
        balancePrefixCsv = balancePrefixCsv,
        defaultCurrency = defaultCurrency.name,
        amountRegex = amountRegex,
        balanceRegex = balanceRegex,
        depositRegex = depositRegex,
        withdrawalRegex = withdrawalRegex,
        excludeRegex = excludeRegex,
        sampleSmsBody = sampleSmsBody,
        sampleSmsSender = sampleSmsSender,
        isEnabled = isEnabled,
        createdAtMillis = createdAtMillis
    )
}
