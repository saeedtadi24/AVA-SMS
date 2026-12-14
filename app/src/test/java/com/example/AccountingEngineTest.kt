package com.example

import com.example.data.accounting.AccountingRepository
import com.example.model.BankCurrencyUnit
import com.example.model.CustomBankSmsRule
import com.example.model.DebtRecord
import com.example.model.DebtRecordType
import com.example.model.FinanceAccount
import com.example.model.FinanceAccountType
import com.example.model.FinanceCategory
import com.example.model.FinanceCategoryKind
import com.example.model.LedgerEntrySource
import com.example.model.LedgerEntryType
import com.example.model.ManualVoucher
import com.example.model.MonthlyBudget
import com.example.model.SmsMessage
import com.example.model.SmsMessageType
import com.example.model.SmsTxMetadata
import com.example.util.AccountingBackupBundle
import com.example.util.AccountingBackupExporter
import com.example.util.AccountingEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountingEngineTest {

    private val defaultCategories = listOf(
        FinanceCategory(
            id = "cat_food",
            nameFa = "خوراک و رستوران",
            nameEn = "Food",
            kind = FinanceCategoryKind.EXPENSE,
            keywordsCsv = "رستوران,سوپرمارکت,اسنپ فود",
            isBuiltIn = true
        ),
        FinanceCategory(
            id = "cat_transport",
            nameFa = "حمل‌ونقل",
            nameEn = "Transport",
            kind = FinanceCategoryKind.EXPENSE,
            keywordsCsv = "اسنپ,بنزین,تاکسی",
            isBuiltIn = true
        ),
        FinanceCategory(
            id = AccountingRepository.CAT_EXPENSE_OTHER,
            nameFa = "سایر هزینه‌ها",
            nameEn = "Other Expense",
            kind = FinanceCategoryKind.EXPENSE,
            isBuiltIn = true
        ),
        FinanceCategory(
            id = "cat_salary",
            nameFa = "حقوق",
            nameEn = "Salary",
            kind = FinanceCategoryKind.INCOME,
            keywordsCsv = "حقوق,دستمزد",
            isBuiltIn = true
        ),
        FinanceCategory(
            id = AccountingRepository.CAT_INCOME_OTHER,
            nameFa = "سایر درآمدها",
            nameEn = "Other Income",
            kind = FinanceCategoryKind.INCOME,
            isBuiltIn = true
        )
    )

    @Test
    fun customBankRule_simpleGuidedMode_parsesCustomBankAndTomanDefault() {
        val rule = CustomBankSmsRule(
            id = "rule_custom_1",
            bankName = "صندوق قرض‌الحسنه امید",
            sendersCsv = "9830009991, OmidFund",
            depositKeywordsCsv = "افزایش موجودی,واریز",
            withdrawalKeywordsCsv = "کسر از حساب,برداشت",
            amountPrefixCsv = "ارزش,مبلغ",
            balancePrefixCsv = "باقی",
            defaultCurrency = BankCurrencyUnit.TOMAN
        )
        val result = AccountingEngine.testCustomBankRule(
            rule = rule,
            sampleSender = "9830009991",
            sampleBody = "صندوق امید\nکسر از حساب\nارزش: ۲۵۰,۰۰۰\nباقی: ۴,۲۰۰,۰۰۰"
        )
        assertTrue(result.matched)
        assertEquals("صندوق قرض‌الحسنه امید", result.bankName)
        assertEquals(false, result.isDeposit)
        // 250,000 Toman -> 2,500,000 Rial
        assertEquals(2_500_000L, result.amountRial)
        assertEquals(42_000_000L, result.balanceRial)
    }

    @Test
    fun customBankRule_advancedRegexAndInvalidRegexHandling() {
        val regexRule = CustomBankSmsRule(
            id = "rule_rx",
            bankName = "تست‌بانک",
            sendersCsv = "TESTBANK",
            amountRegex = "AMT=([0-9,]+)",
            balanceRegex = "BAL=([0-9,]+)",
            depositRegex = "TYPE=CR",
            withdrawalRegex = "TYPE=DR",
            excludeRegex = "OTP_CODE",
            defaultCurrency = BankCurrencyUnit.RIAL
        )

        val matched = AccountingEngine.testCustomBankRule(
            rule = regexRule,
            sampleSender = "TESTBANK",
            sampleBody = "TYPE=CR AMT=12,500,000 BAL=99,000,000"
        )
        assertTrue(matched.matched)
        assertEquals(true, matched.isDeposit)
        assertEquals(12_500_000L, matched.amountRial)
        assertEquals(99_000_000L, matched.balanceRial)

        val excluded = AccountingEngine.testCustomBankRule(
            rule = regexRule,
            sampleSender = "TESTBANK",
            sampleBody = "OTP_CODE TYPE=DR AMT=500,000"
        )
        assertFalse(excluded.matched)

        val brokenRegex = regexRule.copy(amountRegex = "AMT=([0-9")
        val errorResult = AccountingEngine.testCustomBankRule(
            rule = brokenRegex,
            sampleSender = "TESTBANK",
            sampleBody = "TYPE=CR AMT=100,000"
        )
        assertFalse(errorResult.matched)
        assertNotNull(errorResult.errorMessage)
    }

    @Test
    fun buildAccountingState_mergesSmsAndManualAndIsolatesTransfersAndComputesBudgets() {
        val now = System.currentTimeMillis()
        val cashAccount = FinanceAccount(
            id = AccountingRepository.DEFAULT_CASH_ACCOUNT_ID,
            name = "کیف‌پول نقدی",
            type = FinanceAccountType.CASH,
            openingBalanceRial = 5_000_000L,
            isDefault = true
        )
        val mellatAccount = FinanceAccount(
            id = "acc_mellat",
            name = "کارت ملت",
            type = FinanceAccountType.CARD,
            bankName = "بانک ملت",
            openingBalanceRial = 10_000_000L
        )

        val smsList = listOf(
            SmsMessage(
                id = 101L,
                threadId = 10L,
                address = "BankMellat",
                body = "بانک ملت\nبرداشت از حساب: 1,500,000 ریال\nمانده: 8,500,000 ریال\nاسنپ",
                dateMillis = now - 3_600_000L,
                type = SmsMessageType.INBOX,
                isRead = true
            )
        )

        val vouchers = listOf(
            ManualVoucher(
                id = 1L,
                type = LedgerEntryType.EXPENSE,
                amountRial = 2_000_000L,
                accountId = cashAccount.id,
                categoryId = "cat_food",
                title = "خرید سوپرمارکت",
                dateMillis = now - 1_800_000L
            ),
            ManualVoucher(
                id = 2L,
                type = LedgerEntryType.INCOME,
                amountRial = 15_000_000L,
                accountId = cashAccount.id,
                categoryId = "cat_salary",
                title = "حقوق",
                dateMillis = now - 1_000_000L
            ),
            ManualVoucher(
                id = 3L,
                type = LedgerEntryType.TRANSFER,
                amountRial = 3_000_000L,
                accountId = cashAccount.id,
                toAccountId = mellatAccount.id,
                categoryId = AccountingRepository.CAT_TRANSFER,
                title = "کارت به کارت",
                dateMillis = now - 500_000L
            )
        )

        val budgets = listOf(
            MonthlyBudget(categoryId = "cat_food", limitRial = 2_500_000L)
        )

        val state = AccountingEngine.buildAccountingState(
            rawInboxMessages = smsList,
            accounts = listOf(cashAccount, mellatAccount),
            categories = defaultCategories,
            manualVouchers = vouchers,
            smsMetadata = emptyList(),
            budgets = budgets,
            debts = emptyList(),
            customBankRules = emptyList(),
            ignoredMessageIds = emptySet(),
            ignoredSenderKeys = emptySet(),
            isPersian = true,
            nowMillis = now
        )

        // 1 SMS + 3 Manual = 4 unified entries
        assertEquals(4, state.entries.size)

        // SMS entry should auto-categorize to cat_transport via "اسنپ"
        val smsEntry = state.entries.first { it.source == LedgerEntrySource.BANK_SMS }
        assertEquals("cat_transport", smsEntry.categoryId)

        // Current month Income = 15,000,000 (transfer excluded!)
        assertEquals(15_000_000L, state.currentMonthIncomeRial)
        // Current month Expense = 1,500,000 (SMS) + 2,000,000 (Manual) = 3,500,000 (transfer excluded!)
        assertEquals(3_500_000L, state.currentMonthExpenseRial)

        // Cash balance: 5M opening + 15M income - 2M expense - 3M transfer out = 15M
        val cashSnap = state.accountSnapshots.first { it.account.id == cashAccount.id }
        assertEquals(15_000_000L, cashSnap.computedBalanceRial)

        // Budget progress for cat_food: 2M spent of 2.5M = 80%
        val foodBudget = state.budgetProgress.first { it.category.id == "cat_food" }
        assertEquals(2_000_000L, foodBudget.spentRial)
        assertEquals(500_000L, foodBudget.remainingRial)
        assertEquals(0.8f, foodBudget.fraction, 0.01f)

        // Manual SMS category override check
        val overridden = AccountingEngine.buildAccountingState(
            rawInboxMessages = smsList,
            accounts = listOf(cashAccount, mellatAccount),
            categories = defaultCategories,
            manualVouchers = emptyList(),
            smsMetadata = listOf(SmsTxMetadata(messageId = 101L, categoryId = "cat_food", note = "ناهار")),
            budgets = budgets,
            debts = emptyList(),
            customBankRules = emptyList(),
            ignoredMessageIds = emptySet(),
            ignoredSenderKeys = emptySet(),
            isPersian = true,
            nowMillis = now
        )
        assertEquals("cat_food", overridden.entries.first().categoryId)
        assertEquals("ناهار", overridden.entries.first().note)
    }

    @Test
    fun backupExporter_csvBomAndJsonRoundTripPreserveAllEntities() {
        val account = FinanceAccount(
            id = "acc_1",
            name = "کارت بلو",
            type = FinanceAccountType.CARD,
            bankName = "بلوبانک",
            cardLast4 = "4821",
            openingBalanceRial = 8_000_000L
        )
        val voucher = ManualVoucher(
            id = 7L,
            type = LedgerEntryType.EXPENSE,
            amountRial = 450_000L,
            accountId = account.id,
            categoryId = "cat_food",
            title = "قهوه, کیک",
            note = "کافه \"آوا\"",
            dateMillis = 1_730_000_000_000L
        )
        val debt = DebtRecord(
            id = 3L,
            type = DebtRecordType.CHECK,
            title = "چک اجاره",
            counterparty = "مالک",
            amountRial = 50_000_000L,
            dueDateMillis = 1_735_000_000_000L,
            checkNumber = "1234567890"
        )
        val rule = CustomBankSmsRule(
            id = "rule_blu",
            bankName = "بلوبانک سفارشی",
            sendersCsv = "BluBank",
            defaultCurrency = BankCurrencyUnit.TOMAN,
            amountRegex = "([0-9,]+) تومان"
        )

        val bundle = AccountingBackupBundle(
            accounts = listOf(account),
            categories = defaultCategories,
            vouchers = listOf(voucher),
            smsMetadata = listOf(SmsTxMetadata(messageId = 55L, categoryId = "cat_food", note = "تست")),
            budgets = listOf(MonthlyBudget(categoryId = "cat_food", limitRial = 5_000_000L)),
            debts = listOf(debt),
            bankRules = listOf(rule)
        )

        val json = AccountingBackupExporter.buildBackupJson(bundle)
        val parsed = AccountingBackupExporter.parseBackupJson(json).getOrThrow()

        assertEquals(1, parsed.accounts.size)
        assertEquals("کارت بلو", parsed.accounts.first().name)
        assertEquals(1, parsed.vouchers.size)
        assertEquals("قهوه, کیک", parsed.vouchers.first().title)
        assertEquals(1, parsed.debts.size)
        assertEquals("1234567890", parsed.debts.first().checkNumber)
        assertEquals(1, parsed.bankRules.size)
        assertEquals(BankCurrencyUnit.TOMAN, parsed.bankRules.first().defaultCurrency)
        assertEquals("([0-9,]+) تومان", parsed.bankRules.first().amountRegex)

        // CSV Export verification
        val state = AccountingEngine.buildAccountingState(
            rawInboxMessages = emptyList(),
            accounts = listOf(account),
            categories = defaultCategories,
            manualVouchers = listOf(voucher),
            smsMetadata = emptyList(),
            budgets = emptyList(),
            debts = emptyList(),
            customBankRules = emptyList(),
            ignoredMessageIds = emptySet(),
            ignoredSenderKeys = emptySet(),
            isPersian = true
        )
        val csv = AccountingBackupExporter.buildLedgerCsv(
            entries = state.entries,
            categories = defaultCategories,
            currencyUnit = BankCurrencyUnit.TOMAN,
            isPersian = true
        )
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("\"قهوه, کیک\""))
        assertTrue(csv.contains("45000"))
    }
}
