package com.example.util

import com.example.data.accounting.AccountingRepository
import com.example.model.AccountBalanceSnapshot
import com.example.model.AccountingUiState
import com.example.model.BankCurrencyUnit
import com.example.model.BankRuleTestResult
import com.example.model.BankTransactionItem
import com.example.model.BankVolumeItem
import com.example.model.BudgetProgressItem
import com.example.model.CategorySpendSlice
import com.example.model.CustomBankSmsRule
import com.example.model.DebtRecord
import com.example.model.FinanceAccount
import com.example.model.FinanceAccountType
import com.example.model.FinanceCategory
import com.example.model.FinanceCategoryKind
import com.example.model.LedgerEntrySource
import com.example.model.LedgerEntryType
import com.example.model.ManualVoucher
import com.example.model.MonthlyBudget
import com.example.model.MonthlyTrendPoint
import com.example.model.SmsInboxSample
import com.example.model.SmsMessage
import com.example.model.SmsMessageType
import com.example.model.SmsTxMetadata
import com.example.model.UnifiedLedgerEntry
import java.util.Calendar

/**
 * 100% offline personal accounting engine:
 * - Evaluates user-defined Custom Bank SMS Rules (simple guided tokens + optional Regex) with priority
 *   over the hardened built-in 3-gate Iranian bank parser.
 * - Provides safe live testing for custom bank rules before saving.
 * - Merges parsed bank SMS + manual vouchers + SMS overrides into a unified ledger.
 * - Calculates account/wallet balances, Jalali monthly budgets, donut category slices,
 *   6-month cashflow trends, and bank-by-bank volume comparisons.
 */
object AccountingEngine {

    private val leadingSignedRegex = Regex(
        """(?m)^\s*([+-])\s*([0-9][0-9,،._]{2,})(?:\s*(ریال|تومان|irr|rial|toman))?\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val trailingSignedRegex = Regex(
        """(?m)^\s*([0-9][0-9,،._]{2,})\s*([+-])(?:\s*(ریال|تومان|irr|rial|toman))?\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val genericCurrencyRegex = Regex(
        """([+-]?[0-9][0-9,،._]{2,})\s*(ریال|تومان|irr|rial|toman)""",
        RegexOption.IGNORE_CASE
    )
    private val cardScrubRegex = Regex(
        """\b\d{4}[-\s*•xX]{0,2}\d{2,4}[-\s*•xX]{1,6}\d{4}\b|\b\d{16}\b"""
    )
    private val dateScrubRegex = Regex("""\b(?:13|14|20)?\d{2}[/\-.]\d{1,2}[/\-.]\d{1,2}\b""")
    private val timeScrubRegex = Regex("""\b\d{1,2}:\d{2}(?::\d{2})?\b""")

    private val safetyOtpTokens = listOf(
        "رمز پویا", "رمز دوم", "رمز یکبار", "یکبار مصرف", "کد تایید", "کد تائید",
        "کد ورود", "کد امنیتی", "otp", "passcode", "verification code"
    )

    fun parseBankTransactionWithRules(
        message: SmsMessage,
        customRules: List<CustomBankSmsRule>
    ): BankTransactionItem? {
        if (!message.isIncoming) return null
        for (rule in customRules) {
            if (!rule.isEnabled) continue
            parseWithSingleCustomRule(message, rule)?.let { return it }
        }
        return OfflineSmsAnalyzer.parseBankTransaction(message)
    }

    fun testCustomBankRule(
        rule: CustomBankSmsRule,
        sampleSender: String,
        sampleBody: String
    ): BankRuleTestResult {
        if (sampleBody.isBlank()) {
            return BankRuleTestResult(matched = false, errorMessage = "Sample SMS text is empty")
        }
        val regexFields = listOf(
            "Amount Regex" to rule.amountRegex,
            "Balance Regex" to rule.balanceRegex,
            "Deposit Regex" to rule.depositRegex,
            "Withdrawal Regex" to rule.withdrawalRegex,
            "Exclude Regex" to rule.excludeRegex
        )
        for ((fieldName, pattern) in regexFields) {
            if (pattern.isNotBlank()) {
                val valid = runCatching { Regex(pattern, RegexOption.IGNORE_CASE) }.isSuccess
                if (!valid) {
                    return BankRuleTestResult(
                        matched = false,
                        errorMessage = "Invalid regex in $fieldName"
                    )
                }
            }
        }

        val fakeMsg = SmsMessage(
            id = -1L,
            threadId = -1L,
            address = sampleSender.trim().ifBlank { rule.bankName },
            body = sampleBody,
            dateMillis = System.currentTimeMillis(),
            type = SmsMessageType.INBOX,
            isRead = true
        )
        val parsed = parseWithSingleCustomRule(fakeMsg, rule.copy(isEnabled = true))
        return if (parsed != null) {
            BankRuleTestResult(
                matched = true,
                bankName = parsed.bankName,
                isDeposit = parsed.isDeposit,
                amountRial = parsed.amountRial,
                balanceRial = parsed.balanceRial,
                matchedByCustomRule = true
            )
        } else {
            BankRuleTestResult(matched = false)
        }
    }

    fun parseWithSingleCustomRule(
        message: SmsMessage,
        rule: CustomBankSmsRule
    ): BankTransactionItem? {
        if (!message.isIncoming) return null

        val normalizedBody = OfflineSmsAnalyzer.normalizeDigits(
            OfflineSmsAnalyzer.normalizePersian(message.body)
        )
        val lowerBody = normalizedBody.lowercase()
        val normSender = OfflineSmsAnalyzer.normalizeDigits(
            OfflineSmsAnalyzer.normalizePersian(message.address)
        ).lowercase().trim()
        val senderKey = OfflineSmsAnalyzer.computeBankSenderKey(message.address)

        // 1. Sender matching (or bankName in body if sendersCsv is empty)
        val senderTokens = OfflineSmsAnalyzer.parseCsvTokens(rule.sendersCsv)
        if (senderTokens.isNotEmpty()) {
            val senderMatched = senderTokens.any { token ->
                val normTok = OfflineSmsAnalyzer.normalizeDigits(
                    OfflineSmsAnalyzer.normalizePersian(token)
                ).lowercase().trim()
                val tokKey = OfflineSmsAnalyzer.computeBankSenderKey(token)
                (normTok.isNotEmpty() && normSender.contains(normTok)) ||
                    (tokKey.length >= 4 && senderKey == tokKey)
            }
            if (!senderMatched) return null
        } else {
            val normBank = OfflineSmsAnalyzer.normalizePersian(rule.bankName).lowercase().trim()
            if (normBank.isEmpty() || !lowerBody.contains(normBank)) return null
        }

        // 2. Exclusions: user excludeRegex + safety OTP filter
        if (rule.excludeRegex.isNotBlank()) {
            val exRegex = runCatching { Regex(rule.excludeRegex, RegexOption.IGNORE_CASE) }.getOrNull()
            if (exRegex != null && exRegex.containsMatchIn(normalizedBody)) return null
        }
        if (safetyOtpTokens.any { lowerBody.contains(it) }) return null

        val bodyHasToman = lowerBody.contains("تومان") || lowerBody.contains("toman")
        val bodyHasRial = lowerBody.contains("ریال") || lowerBody.contains("rial") || lowerBody.contains("irr")

        // 3. Extract balance first and remove its range so it won't confuse amount extraction
        var balanceRial: Long? = null
        var bodyWithoutBalance = normalizedBody
        val balanceMatch = findCustomBalanceMatch(normalizedBody, rule)
        if (balanceMatch != null) {
            val (rawBal, unitBal, range) = balanceMatch
            parseDigitsLong(rawBal)?.let { valNum ->
                if (valNum >= 0L) {
                    balanceRial = toRialWithRuleDefault(valNum, unitBal, bodyHasToman, bodyHasRial, rule.defaultCurrency)
                }
            }
            if (range != null) {
                bodyWithoutBalance = normalizedBody.removeRange(range)
            }
        }

        val scrubbed = bodyWithoutBalance
            .let { cardScrubRegex.replace(it, " ") }
            .let { dateScrubRegex.replace(it, " ") }
            .let { timeScrubRegex.replace(it, " ") }

        // 4. Extract transaction amount
        val amountMatch = findCustomAmountMatch(scrubbed, rule) ?: return null
        val (rawAmountStr, unitAmountStr, amountSign) = amountMatch
        val rawAmount = parseDigitsLong(rawAmountStr) ?: return null
        if (rawAmount <= 0L) return null
        val amountRial = toRialWithRuleDefault(
            rawAmount,
            unitAmountStr,
            bodyHasToman,
            bodyHasRial,
            rule.defaultCurrency
        )
        if (amountRial < 100L) return null

        // 5. Determine direction (deposit vs withdrawal)
        val depositMatch = matchesDirection(normalizedBody, lowerBody, rule.depositRegex, rule.depositKeywordsCsv)
        val withdrawMatch = matchesDirection(normalizedBody, lowerBody, rule.withdrawalRegex, rule.withdrawalKeywordsCsv)

        val isDeposit = when {
            depositMatch && !withdrawMatch -> true
            withdrawMatch && !depositMatch -> false
            amountSign != null -> amountSign == "+"
            else -> {
                val depTokens = OfflineSmsAnalyzer.parseCsvTokens(rule.depositKeywordsCsv)
                    .map { OfflineSmsAnalyzer.normalizePersian(it).lowercase() }
                val witTokens = OfflineSmsAnalyzer.parseCsvTokens(rule.withdrawalKeywordsCsv)
                    .map { OfflineSmsAnalyzer.normalizePersian(it).lowercase() }
                val depIdx = depTokens.mapNotNull { lowerBody.indexOf(it).takeIf { i -> i >= 0 } }.minOrNull()
                val witIdx = witTokens.mapNotNull { lowerBody.indexOf(it).takeIf { i -> i >= 0 } }.minOrNull()
                when {
                    depIdx != null && witIdx != null -> depIdx < witIdx
                    depIdx != null -> true
                    witIdx != null -> false
                    else -> return null
                }
            }
        }

        val resolvedBankName = rule.bankName.trim().ifBlank { message.address.trim().ifBlank { "بانک" } }
        return BankTransactionItem(
            messageId = message.id,
            threadId = message.threadId,
            address = message.address,
            bankName = resolvedBankName,
            amountToman = amountRial / 10L,
            isDeposit = isDeposit,
            balanceToman = balanceRial?.div(10L),
            dateMillis = message.dateMillis,
            body = message.body,
            amountRial = amountRial,
            balanceRial = balanceRial,
            senderKey = senderKey
        )
    }

    private fun matchesDirection(
        normalizedBody: String,
        lowerBody: String,
        customRegex: String,
        keywordsCsv: String
    ): Boolean {
        if (customRegex.isNotBlank()) {
            val rx = runCatching { Regex(customRegex, RegexOption.IGNORE_CASE) }.getOrNull()
            if (rx != null && rx.containsMatchIn(normalizedBody)) return true
        }
        val tokens = OfflineSmsAnalyzer.parseCsvTokens(keywordsCsv)
            .map { OfflineSmsAnalyzer.normalizePersian(it).lowercase() }
            .filter { it.isNotEmpty() }
        return tokens.any { lowerBody.contains(it) }
    }

    private fun findCustomBalanceMatch(
        normalizedBody: String,
        rule: CustomBankSmsRule
    ): Triple<String, String, IntRange?>? {
        if (rule.balanceRegex.isNotBlank()) {
            val rx = runCatching { Regex(rule.balanceRegex, RegexOption.IGNORE_CASE) }.getOrNull()
            val m = rx?.find(normalizedBody)
            if (m != null) {
                val captured = if (m.groupValues.size > 1 && m.groupValues[1].isNotBlank()) {
                    m.groupValues[1]
                } else {
                    m.value
                }
                val unit = m.groupValues.getOrNull(2).orEmpty().lowercase()
                return Triple(captured, unit, m.range)
            }
        }
        val prefixes = OfflineSmsAnalyzer.parseCsvTokens(rule.balancePrefixCsv)
            .map { OfflineSmsAnalyzer.normalizePersian(it) }
            .filter { it.isNotEmpty() }
        if (prefixes.isNotEmpty()) {
            val escaped = prefixes.joinToString("|") { Regex.escape(it) }
            val rx = Regex(
                """(?:$escaped)[ \t]*[:：\-]?[ \t]*([+-]?[0-9][0-9,،._]*)(?:[ \t]*(ریال|تومان|irr|rial|toman))?""",
                RegexOption.IGNORE_CASE
            )
            rx.find(normalizedBody)?.let { m ->
                return Triple(m.groupValues[1], m.groupValues.getOrNull(2).orEmpty().lowercase(), m.range)
            }
        }
        return null
    }

    private fun findCustomAmountMatch(
        scrubbedBody: String,
        rule: CustomBankSmsRule
    ): Triple<String, String, String?>? {
        if (rule.amountRegex.isNotBlank()) {
            val rx = runCatching { Regex(rule.amountRegex, RegexOption.IGNORE_CASE) }.getOrNull()
            val m = rx?.find(scrubbedBody)
            if (m != null) {
                val captured = if (m.groupValues.size > 1 && m.groupValues[1].isNotBlank()) {
                    m.groupValues[1]
                } else {
                    m.value
                }
                val unit = m.groupValues.getOrNull(2).orEmpty().lowercase()
                val sign = captured.trim().firstOrNull()?.takeIf { it == '+' || it == '-' }?.toString()
                return Triple(captured, unit, sign)
            }
        }

        val prefixes = (
            OfflineSmsAnalyzer.parseCsvTokens(rule.amountPrefixCsv) +
                OfflineSmsAnalyzer.parseCsvTokens(rule.depositKeywordsCsv) +
                OfflineSmsAnalyzer.parseCsvTokens(rule.withdrawalKeywordsCsv)
            )
            .map { OfflineSmsAnalyzer.normalizePersian(it) }
            .filter { it.isNotEmpty() }
            .distinct()

        if (prefixes.isNotEmpty()) {
            val escaped = prefixes.joinToString("|") { Regex.escape(it) }
            val rx = Regex(
                """(?:$escaped)[ \t]*[:：\-]?[ \t]*([+-]?[0-9][0-9,،._]+)(?:[ \t]*(ریال|تومان|irr|rial|toman))?""",
                RegexOption.IGNORE_CASE
            )
            rx.find(scrubbedBody)?.let { m ->
                val raw = m.groupValues[1]
                val sign = raw.trim().firstOrNull()?.takeIf { it == '+' || it == '-' }?.toString()
                return Triple(raw, m.groupValues.getOrNull(2).orEmpty().lowercase(), sign)
            }
        }

        leadingSignedRegex.find(scrubbedBody)?.let { m ->
            return Triple(m.groupValues[2], m.groupValues.getOrNull(3).orEmpty().lowercase(), m.groupValues[1])
        }
        trailingSignedRegex.find(scrubbedBody)?.let { m ->
            return Triple(m.groupValues[1], m.groupValues.getOrNull(3).orEmpty().lowercase(), m.groupValues[2])
        }
        genericCurrencyRegex.find(scrubbedBody)?.let { m ->
            val raw = m.groupValues[1]
            val sign = raw.trim().firstOrNull()?.takeIf { it == '+' || it == '-' }?.toString()
            return Triple(raw, m.groupValues.getOrNull(2).orEmpty().lowercase(), sign)
        }
        return null
    }

    private fun toRialWithRuleDefault(
        rawValue: Long,
        localUnit: String,
        bodyHasToman: Boolean,
        bodyHasRial: Boolean,
        defaultCurrency: BankCurrencyUnit
    ): Long {
        val explicitToman = localUnit.contains("تومان") || localUnit.contains("toman") ||
            (localUnit.isBlank() && bodyHasToman && !bodyHasRial)
        val explicitRial = localUnit.contains("ریال") || localUnit.contains("rial") || localUnit.contains("irr") ||
            (localUnit.isBlank() && bodyHasRial && !bodyHasToman)
        return when {
            explicitToman -> rawValue * 10L
            explicitRial -> rawValue
            defaultCurrency == BankCurrencyUnit.TOMAN -> rawValue * 10L
            else -> rawValue
        }
    }

    private fun parseDigitsLong(raw: String): Long? {
        val digits = raw.filter { it in '0'..'9' }
        if (digits.isEmpty() || digits.length > 15) return null
        return digits.toLongOrNull()
    }

    fun autoCategorize(
        body: String,
        title: String,
        isIncome: Boolean,
        categories: List<FinanceCategory>
    ): String {
        val kind = if (isIncome) FinanceCategoryKind.INCOME else FinanceCategoryKind.EXPENSE
        val haystack = OfflineSmsAnalyzer.normalizePersian("$title $body").lowercase()
        val matching = categories
            .filter { it.kind == kind && it.keywordsCsv.isNotBlank() }
            .sortedBy { it.sortOrder }
        for (cat in matching) {
            val tokens = OfflineSmsAnalyzer.parseCsvTokens(cat.keywordsCsv)
                .map { OfflineSmsAnalyzer.normalizePersian(it).lowercase() }
                .filter { it.isNotEmpty() }
            if (tokens.any { haystack.contains(it) }) {
                return cat.id
            }
        }
        return if (isIncome) AccountingRepository.CAT_INCOME_OTHER else AccountingRepository.CAT_EXPENSE_OTHER
    }

    fun buildAccountingState(
        rawInboxMessages: List<SmsMessage>,
        accounts: List<FinanceAccount>,
        categories: List<FinanceCategory>,
        manualVouchers: List<ManualVoucher>,
        smsMetadata: List<SmsTxMetadata>,
        budgets: List<MonthlyBudget>,
        debts: List<DebtRecord>,
        customBankRules: List<CustomBankSmsRule>,
        ignoredMessageIds: Set<Long>,
        ignoredSenderKeys: Set<String>,
        isPersian: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): AccountingUiState {
        val metaByMsgId = smsMetadata.associateBy { it.messageId }
        val accountById = accounts.associateBy { it.id }
        val accountByBankLower = accounts
            .filter { it.bankName.isNotBlank() }
            .associateBy { OfflineSmsAnalyzer.normalizePersian(it.bankName).lowercase().trim() }
        val categoryById = categories.associateBy { it.id }

        // 1. Parse all valid bank SMS (custom rules first, then built-in 3-gate parser)
        val parsedBankSms = rawInboxMessages.asSequence()
            .filter { msg ->
                msg.isIncoming &&
                    msg.id !in ignoredMessageIds &&
                    OfflineSmsAnalyzer.computeBankSenderKey(msg.address) !in ignoredSenderKeys
            }
            .mapNotNull { parseBankTransactionWithRules(it, customBankRules) }
            .sortedByDescending { it.dateMillis }
            .toList()

        // 2. Convert SMS transactions to UnifiedLedgerEntry
        val smsEntries = parsedBankSms.map { tx ->
            val meta = metaByMsgId[tx.messageId]
            val linkedAccount = meta?.accountId?.let { accountById[it] }
                ?: accountByBankLower[OfflineSmsAnalyzer.normalizePersian(tx.bankName).lowercase().trim()]
            val resolvedCatId = meta?.categoryId?.takeIf { it in categoryById }
                ?: autoCategorize(tx.body, tx.bankName, tx.isDeposit, categories)
            UnifiedLedgerEntry(
                uniqueId = "sms_${tx.messageId}",
                source = LedgerEntrySource.BANK_SMS,
                type = if (tx.isDeposit) LedgerEntryType.INCOME else LedgerEntryType.EXPENSE,
                amountRial = tx.amountRial,
                dateMillis = tx.dateMillis,
                title = tx.bankName,
                subtitle = tx.body.replace('\n', ' ').trim(),
                note = meta?.note.orEmpty(),
                bankOrAccountName = linkedAccount?.name ?: tx.bankName,
                accountId = linkedAccount?.id,
                toAccountId = null,
                toAccountName = null,
                categoryId = resolvedCatId,
                balanceRial = tx.balanceRial,
                smsMessageId = tx.messageId,
                smsThreadId = tx.threadId,
                smsAddress = tx.address,
                smsSenderKey = tx.senderKey,
                smsBody = tx.body
            )
        }

        // 3. Convert manual vouchers to UnifiedLedgerEntry
        val manualEntries = manualVouchers.map { v ->
            val fromAcc = accountById[v.accountId]
            val toAcc = v.toAccountId?.let { accountById[it] }
            val resolvedCatId = when {
                v.type == LedgerEntryType.TRANSFER -> AccountingRepository.CAT_TRANSFER
                v.categoryId in categoryById -> v.categoryId
                v.type == LedgerEntryType.INCOME -> AccountingRepository.CAT_INCOME_OTHER
                else -> AccountingRepository.CAT_EXPENSE_OTHER
            }
            UnifiedLedgerEntry(
                uniqueId = "manual_${v.id}",
                source = LedgerEntrySource.MANUAL,
                type = v.type,
                amountRial = v.amountRial,
                dateMillis = v.dateMillis,
                title = v.title.ifBlank {
                    categoryById[resolvedCatId]?.localizedName(isPersian) ?: fromAcc?.name.orEmpty()
                },
                subtitle = v.note.ifBlank {
                    if (v.type == LedgerEntryType.TRANSFER && toAcc != null) {
                        "${fromAcc?.name.orEmpty()} → ${toAcc.name}"
                    } else {
                        fromAcc?.name.orEmpty()
                    }
                },
                note = v.note,
                bankOrAccountName = fromAcc?.name ?: (if (isPersian) "کیف‌پول نقدی" else "Cash Wallet"),
                accountId = v.accountId,
                toAccountId = v.toAccountId,
                toAccountName = toAcc?.name,
                categoryId = resolvedCatId,
                balanceRial = null,
                manualVoucherId = v.id
            )
        }

        val allEntries = (smsEntries + manualEntries).sortedByDescending { it.dateMillis }

        // 4. Compute AccountBalanceSnapshots (saved accounts + auto-discovered bank cards from SMS)
        val snapshots = mutableListOf<AccountBalanceSnapshot>()
        val coveredBankNamesLower = mutableSetOf<String>()

        for (account in accounts) {
            val bankKey = OfflineSmsAnalyzer.normalizePersian(account.bankName).lowercase().trim()
            if (bankKey.isNotEmpty()) coveredBankNamesLower.add(bankKey)

            val accountSms = smsEntries.filter { entry ->
                entry.accountId == account.id ||
                    (bankKey.isNotEmpty() && OfflineSmsAnalyzer.normalizePersian(entry.title).lowercase().trim() == bankKey)
            }
            val latestSmsWithBalance = accountSms.firstOrNull { it.balanceRial != null }

            val accountManual = manualVouchers.filter {
                it.accountId == account.id || it.toAccountId == account.id
            }

            var totalIn = accountSms.filter { it.type == LedgerEntryType.INCOME }.sumOf { it.amountRial }
            var totalOut = accountSms.filter { it.type == LedgerEntryType.EXPENSE }.sumOf { it.amountRial }
            var manualDelta = 0L
            var postSmsManualDelta = 0L
            val smsBalTime = latestSmsWithBalance?.dateMillis ?: 0L

            for (v in accountManual) {
                val delta = when {
                    v.type == LedgerEntryType.INCOME && v.accountId == account.id -> {
                        totalIn += v.amountRial
                        v.amountRial
                    }
                    v.type == LedgerEntryType.EXPENSE && v.accountId == account.id -> {
                        totalOut += v.amountRial
                        -v.amountRial
                    }
                    v.type == LedgerEntryType.TRANSFER && v.accountId == account.id -> -v.amountRial
                    v.type == LedgerEntryType.TRANSFER && v.toAccountId == account.id -> v.amountRial
                    else -> 0L
                }
                manualDelta += delta
                if (v.dateMillis > smsBalTime) {
                    postSmsManualDelta += delta
                }
            }

            val computedBalance = if (latestSmsWithBalance?.balanceRial != null) {
                latestSmsWithBalance.balanceRial + postSmsManualDelta
            } else {
                val smsDelta = accountSms.sumOf {
                    if (it.type == LedgerEntryType.INCOME) it.amountRial else -it.amountRial
                }
                account.openingBalanceRial + smsDelta + manualDelta
            }

            snapshots.add(
                AccountBalanceSnapshot(
                    account = account,
                    computedBalanceRial = computedBalance,
                    latestSmsBalanceRial = latestSmsWithBalance?.balanceRial,
                    incomeRial = totalIn,
                    expenseRial = totalOut,
                    txCount = accountSms.size + accountManual.size,
                    isAutoDiscovered = false
                )
            )
        }

        // Auto-discovered banks from SMS that don't have a saved FinanceAccount yet
        val autoBanks = parsedBankSms.groupBy { it.bankName }
        for ((bankName, txList) in autoBanks) {
            val bankKey = OfflineSmsAnalyzer.normalizePersian(bankName).lowercase().trim()
            if (bankKey in coveredBankNamesLower) continue
            val latestBal = txList.firstOrNull { it.balanceRial != null }?.balanceRial
            val deposits = txList.filter { it.isDeposit }.sumOf { it.amountRial }
            val withdrawals = txList.filter { !it.isDeposit }.sumOf { it.amountRial }
            snapshots.add(
                AccountBalanceSnapshot(
                    account = FinanceAccount(
                        id = "auto_bank_$bankKey",
                        name = bankName,
                        type = FinanceAccountType.BANK,
                        bankName = bankName,
                        iconKey = "bank"
                    ),
                    computedBalanceRial = latestBal ?: (deposits - withdrawals),
                    latestSmsBalanceRial = latestBal,
                    incomeRial = deposits,
                    expenseRial = withdrawals,
                    txCount = txList.size,
                    isAutoDiscovered = true
                )
            )
        }

        val totalNetWorthRial = snapshots.sumOf { it.computedBalanceRial }

        // 5. Current Jalali Month Metrics & Budgets (transfers excluded from income/expense)
        val nowJalali = JalaliCalendar.toJalali(nowMillis)
        val currentMonthEntries = allEntries.filter { entry ->
            val j = JalaliCalendar.toJalali(entry.dateMillis)
            j.year == nowJalali.year && j.month == nowJalali.month
        }
        val currentMonthIncome = currentMonthEntries
            .filter { it.type == LedgerEntryType.INCOME }
            .sumOf { it.amountRial }
        val currentMonthExpense = currentMonthEntries
            .filter { it.type == LedgerEntryType.EXPENSE }
            .sumOf { it.amountRial }

        val expenseByCatCurrentMonth = currentMonthEntries
            .filter { it.type == LedgerEntryType.EXPENSE }
            .groupBy { it.categoryId }
            .mapValues { (_, list) -> list.sumOf { it.amountRial } }

        val budgetProgress = budgets.mapNotNull { b ->
            val cat = categoryById[b.categoryId] ?: return@mapNotNull null
            val spent = expenseByCatCurrentMonth[b.categoryId] ?: 0L
            val fraction = if (b.limitRial > 0L) spent.toFloat() / b.limitRial.toFloat() else 0f
            BudgetProgressItem(
                category = cat,
                limitRial = b.limitRial,
                spentRial = spent,
                remainingRial = b.limitRial - spent,
                fraction = fraction
            )
        }.sortedByDescending { it.fraction }

        // 6. Donut Chart Slices (current month expenses; falls back to all-time if current month is empty)
        val sliceSourceEntries = currentMonthEntries.filter { it.type == LedgerEntryType.EXPENSE }
            .ifEmpty { allEntries.filter { it.type == LedgerEntryType.EXPENSE } }
        val totalSliceExpense = sliceSourceEntries.sumOf { it.amountRial }.coerceAtLeast(1L)
        val categorySlices = sliceSourceEntries
            .groupBy { it.categoryId }
            .mapNotNull { (catId, list) ->
                val cat = categoryById[catId] ?: return@mapNotNull null
                val amt = list.sumOf { it.amountRial }
                CategorySpendSlice(
                    category = cat,
                    amountRial = amt,
                    fraction = amt.toFloat() / totalSliceExpense.toFloat(),
                    txCount = list.size
                )
            }
            .sortedByDescending { it.amountRial }

        // 7. 6-Month Jalali Trend Chart
        val recentSixMonths = buildRecentJalaliMonths(nowJalali.year, nowJalali.month, count = 6)
        val entriesByJalaliYm = allEntries.groupBy { entry ->
            val j = JalaliCalendar.toJalali(entry.dateMillis)
            j.year to j.month
        }
        val monthlyTrend = recentSixMonths.map { (y, m) ->
            val bucket = entriesByJalaliYm[y to m].orEmpty()
            MonthlyTrendPoint(
                year = y,
                month = m,
                label = JalaliCalendar.formatMonthLabel(y, m, isPersian),
                incomeRial = bucket.filter { it.type == LedgerEntryType.INCOME }.sumOf { it.amountRial },
                expenseRial = bucket.filter { it.type == LedgerEntryType.EXPENSE }.sumOf { it.amountRial }
            )
        }

        // 8. Bank-by-Bank Comparison Volumes
        val bankVolumes = parsedBankSms
            .groupBy { it.bankName }
            .map { (bank, list) ->
                BankVolumeItem(
                    bankName = bank,
                    depositsRial = list.filter { it.isDeposit }.sumOf { it.amountRial },
                    withdrawalsRial = list.filter { !it.isDeposit }.sumOf { it.amountRial },
                    txCount = list.size
                )
            }
            .sortedByDescending { it.totalVolumeRial }

        // 9. Recent Inbox samples for Bank SMS Parser Studio picker
        val samples = rawInboxMessages.asSequence()
            .filter { it.isIncoming && it.body.isNotBlank() }
            .take(80)
            .map { SmsInboxSample(it.id, it.address, it.body, it.dateMillis) }
            .toList()

        return AccountingUiState(
            isLoading = false,
            entries = allEntries,
            accounts = accounts,
            accountSnapshots = snapshots,
            categories = categories,
            budgets = budgets,
            budgetProgress = budgetProgress,
            debts = debts,
            customBankRules = customBankRules,
            monthlyTrend = monthlyTrend,
            categorySlices = categorySlices,
            bankVolumes = bankVolumes,
            totalNetWorthRial = totalNetWorthRial,
            currentMonthIncomeRial = currentMonthIncome,
            currentMonthExpenseRial = currentMonthExpense,
            currentMonthNetRial = currentMonthIncome - currentMonthExpense,
            recentInboxSamples = samples
        )
    }

    private fun buildRecentJalaliMonths(
        currentYear: Int,
        currentMonth: Int,
        count: Int
    ): List<Pair<Int, Int>> {
        val result = ArrayList<Pair<Int, Int>>(count)
        var y = currentYear
        var m = currentMonth
        repeat(count) {
            result.add(y to m)
            m -= 1
            if (m < 1) {
                m = 12
                y -= 1
            }
        }
        return result.reversed()
    }

    fun startOfDaysAgoMillis(daysBack: Int, nowMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, -daysBack)
        }
        return cal.timeInMillis
    }
}
