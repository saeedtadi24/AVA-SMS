package com.example.util

import com.example.data.local.BlockedRuleEntity
import com.example.data.local.CategoryRuleEntity
import com.example.model.BankFinanceSummary
import com.example.model.BankTransactionItem
import com.example.model.BlockedRuleItem
import com.example.model.CategoryAlertMode
import com.example.model.CustomCategoryRule
import com.example.model.DeviceContact
import com.example.model.ExpiredOtpMessage
import com.example.model.SmsCategory
import com.example.model.SmsMessage

/**
 * 100% offline on-device SMS intelligence engine:
 * - Custom category & sender/keyword rule matching
 * - Smart spam / sender & keyword blocker
 * - Iranian & English banking SMS financial parser (Deposits, Withdrawals, Balances in Toman)
 * - Expired OTP message scanner
 */
object OfflineSmsAnalyzer {

    fun defaultBuiltInRuleEntities(): List<CategoryRuleEntity> = listOf(
        CategoryRuleEntity(
            id = SmsCategory.PERSONAL.name,
            name = "",
            isBuiltIn = true,
            colorIndex = 0,
            iconKey = "person",
            alertMode = CategoryAlertMode.NORMAL.name,
            showInQuickBar = true,
            sortOrder = 0
        ),
        CategoryRuleEntity(
            id = SmsCategory.OTP.name,
            name = "",
            isBuiltIn = true,
            colorIndex = 1,
            iconKey = "key",
            alertMode = CategoryAlertMode.NORMAL.name,
            showInQuickBar = true,
            sortOrder = 1
        ),
        CategoryRuleEntity(
            id = SmsCategory.BANKING.name,
            name = "",
            isBuiltIn = true,
            colorIndex = 2,
            iconKey = "bank",
            alertMode = CategoryAlertMode.NORMAL.name,
            showInQuickBar = true,
            sortOrder = 2
        ),
        CategoryRuleEntity(
            id = SmsCategory.PROMOTIONS.name,
            name = "",
            isBuiltIn = true,
            colorIndex = 3,
            iconKey = "offer",
            alertMode = CategoryAlertMode.SILENT.name,
            showInQuickBar = true,
            sortOrder = 3
        )
    )

    fun CategoryRuleEntity.toDomain(): CustomCategoryRule = CustomCategoryRule(
        id = id,
        name = name,
        isBuiltIn = isBuiltIn,
        colorIndex = colorIndex,
        iconKey = iconKey,
        keywordsCsv = keywordsCsv,
        sendersCsv = sendersCsv,
        alertMode = runCatching { CategoryAlertMode.valueOf(alertMode) }
            .getOrDefault(CategoryAlertMode.NORMAL),
        autoMarkRead = autoMarkRead,
        autoArchive = autoArchive,
        showInQuickBar = showInQuickBar,
        sortOrder = sortOrder
    )

    fun CustomCategoryRule.toEntity(): CategoryRuleEntity = CategoryRuleEntity(
        id = id,
        name = name,
        isBuiltIn = isBuiltIn,
        colorIndex = colorIndex,
        iconKey = iconKey,
        keywordsCsv = keywordsCsv,
        sendersCsv = sendersCsv,
        alertMode = alertMode.name,
        autoMarkRead = autoMarkRead,
        autoArchive = autoArchive,
        showInQuickBar = showInQuickBar,
        sortOrder = sortOrder
    )

    fun BlockedRuleEntity.toDomain(): BlockedRuleItem = BlockedRuleItem(
        id = id,
        value = value,
        isKeyword = isKeyword,
        createdAtMillis = createdAtMillis
    )

    fun parseCsvTokens(csv: String): List<String> {
        if (csv.isBlank()) return emptyList()
        return csv.split(',', '،', '\n', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    /**
     * Resolves the effective [CustomCategoryRule] for a conversation/message.
     * Priority:
     * 1. Explicit manual custom category assignment
     * 2. Custom category rule sender/keyword match
     * 3. Built-in category rule custom sender/keyword override
     * 4. Manual built-in category or automatic [SmsClassifier] category
     */
    fun matchCategoryRule(
        address: String,
        body: String,
        hasContactMatch: Boolean,
        manualCustomCategoryId: String?,
        manualBuiltInCategory: SmsCategory?,
        rules: List<CustomCategoryRule>
    ): CustomCategoryRule? {
        if (rules.isEmpty()) return null

        if (!manualCustomCategoryId.isNullOrBlank()) {
            rules.firstOrNull { it.id == manualCustomCategoryId }?.let { return it }
        }

        val addrKey = PhoneNumberUtilsExt.matchKey(address)
        val normAddr = normalizePersian(address).lowercase()
        val normBody = normalizePersian(body).lowercase()

        // 1. Check user custom categories first
        val customRules = rules.filter { !it.isBuiltIn }.sortedBy { it.sortOrder }
        for (rule in customRules) {
            if (matchesRuleCriteria(rule, addrKey, normAddr, normBody)) {
                return rule
            }
        }

        // 2. Check built-in categories if user attached extra senders/keywords to them
        if (manualBuiltInCategory == null) {
            val builtInRules = rules.filter { it.isBuiltIn }.sortedBy { it.sortOrder }
            for (rule in builtInRules) {
                if ((rule.sendersCsv.isNotBlank() || rule.keywordsCsv.isNotBlank()) &&
                    matchesRuleCriteria(rule, addrKey, normAddr, normBody)
                ) {
                    return rule
                }
            }
        }

        val fallbackCat = manualBuiltInCategory ?: SmsClassifier.classify(
            address = address,
            body = body,
            hasContactMatch = hasContactMatch
        )
        return rules.firstOrNull { it.id == fallbackCat.name }
    }

    private fun matchesRuleCriteria(
        rule: CustomCategoryRule,
        addrKey: String,
        normAddr: String,
        normBody: String
    ): Boolean {
        val senders = parseCsvTokens(rule.sendersCsv)
        if (senders.isNotEmpty()) {
            for (senderToken in senders) {
                val tokenKey = PhoneNumberUtilsExt.matchKey(senderToken)
                val tokenLower = normalizePersian(senderToken).lowercase()
                if ((addrKey.length >= 6 && tokenKey.length >= 6 && addrKey == tokenKey) ||
                    normAddr.contains(tokenLower)
                ) {
                    return true
                }
            }
        }
        val keywords = parseCsvTokens(rule.keywordsCsv)
        if (keywords.isNotEmpty()) {
            for (kw in keywords) {
                val kwLower = normalizePersian(kw).lowercase()
                if (kwLower.isNotEmpty() && normBody.contains(kwLower)) {
                    return true
                }
            }
        }
        return false
    }

    fun isBlocked(
        address: String,
        body: String,
        blockedRules: List<BlockedRuleItem>
    ): Boolean {
        if (blockedRules.isEmpty()) return false
        val addrKey = PhoneNumberUtilsExt.matchKey(address)
        val normAddr = normalizePersian(address).lowercase()
        val normBody = normalizePersian(body).lowercase()

        for (rule in blockedRules) {
            val raw = rule.value.trim()
            if (raw.isEmpty()) continue
            if (rule.isKeyword) {
                val kw = normalizePersian(raw).lowercase()
                if (kw.isNotEmpty() && normBody.contains(kw)) return true
            } else {
                val ruleKey = PhoneNumberUtilsExt.matchKey(raw)
                val ruleLower = normalizePersian(raw).lowercase()
                if ((addrKey.length >= 6 && ruleKey.length >= 6 && addrKey == ruleKey) ||
                    normAddr == ruleLower
                ) {
                    return true
                }
            }
        }
        return false
    }

    fun findExpiredOtps(
        messages: List<SmsMessage>,
        contactsByKey: Map<String, DeviceContact>,
        olderThanHours: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): List<ExpiredOtpMessage> {
        val cutoffMillis = nowMillis - (olderThanHours.coerceAtLeast(1) * 3_600_000L)
        return messages.asSequence()
            .filter { it.isIncoming && it.dateMillis in 1L..cutoffMillis }
            .mapNotNull { msg ->
                val otp = msg.otpCode ?: SmsClassifier.extractOtp(msg.body) ?: return@mapNotNull null
                val contact = contactsByKey[PhoneNumberUtilsExt.matchKey(msg.address)]
                ExpiredOtpMessage(
                    messageId = msg.id,
                    threadId = msg.threadId,
                    address = msg.address,
                    displayName = contact?.name ?: msg.address,
                    body = msg.body,
                    otpCode = otp,
                    dateMillis = msg.dateMillis
                )
            }
            .sortedByDescending { it.dateMillis }
            .toList()
    }

    // ---- Offline Banking SMS Financial Parser ----

    private val bankPatterns: List<Pair<String, List<String>>> = listOf(
        "بانک ملی" to listOf("ملی", "melli", "bmi", "بام"),
        "بانک ملت" to listOf("ملت", "mellat", "بهپرداخت"),
        "بانک صادرات" to listOf("صادرات", "saderat", "bsi", "سپینو"),
        "بانک تجارت" to listOf("تجارت", "tejarat"),
        "بانک سپه" to listOf("سپه", "sepah"),
        "بانک پاسارگاد" to listOf("پاسارگاد", "pasargad", "bpi", "ویپاد", "wepod"),
        "بانک سامان" to listOf("سامان", "saman", "بلو", "blu"),
        "بانک پارسیان" to listOf("پارسیان", "parsian"),
        "بانک آینده" to listOf("آینده", "اینده", "ayandeh"),
        "بانک کشاورزی" to listOf("کشاورزی", "keshavarzi", "bki"),
        "بانک مسکن" to listOf("مسکن", "maskan"),
        "بانک رفاه" to listOf("رفاه", "refah"),
        "بانک شهر" to listOf("شهر", "shahr"),
        "بانک اقتصاد نوین" to listOf("اقتصاد نوین", "enbank"),
        "بانک دی" to listOf("بانک دی", "daybank"),
        "بانک رسالت" to listOf("رسالت", "resalat"),
        "بانک مهر ایران" to listOf("مهر ایران", "قرض الحسنه مهر", "qmb"),
        "بانک سینا" to listOf("سینا", "sinabank"),
        "بانک گردشگری" to listOf("گردشگری", "tourism"),
        "پست بانک" to listOf("پست بانک", "postbank"),
        "بانک سرمایه" to listOf("سرمایه", "sarmayeh"),
        "بانک کارآفرین" to listOf("کارآفرین", "کارافرین", "karafarin")
    )

    private val depositTokens = listOf(
        "واریز", "واريز", "واریزی", "بستانکار", "انتقال به", "دریافت وجه", "برگشت وجه",
        "deposited", "credited", "credit", "received"
    )
    private val withdrawalTokens = listOf(
        "برداشت", "خرید", "خريد", "پرداخت", "بدهکار", "کسر", "انتقال از", "کارمزد",
        "debited", "debit", "spent", "purchase", "withdrawn", "paid"
    )

    private val balanceRegex = Regex(
        """(?:مانده|موجودی|موجودي|balance|bal)\s*[:：\-]?\s*([+-]?[0-9][0-9,،._]*)(?:\s*(ریال|ريال|تومان|irr|rial|toman))?""",
        RegexOption.IGNORE_CASE
    )
    private val amountWithLabelRegex = Regex(
        """(?:مبلغ|واریز|واريز|برداشت|خرید|خريد|پرداخت|انتقال|amount|credited|debited|spent|paid)\s*[:：\-]?\s*([+-]?[0-9][0-9,،._]*)(?:\s*(ریال|ريال|تومان|irr|rial|toman))?""",
        RegexOption.IGNORE_CASE
    )
    private val signedAmountLineRegex = Regex(
        """(?m)^\s*([+-])\s*([0-9][0-9,،._]{3,})(?:\s*(ریال|ريال|تومان))?""",
        RegexOption.IGNORE_CASE
    )
    private val genericCurrencyAmountRegex = Regex(
        """([0-9][0-9,،._]{3,})\s*(ریال|ريال|تومان|irr|rial|toman)""",
        RegexOption.IGNORE_CASE
    )

    fun parseBankTransaction(message: SmsMessage): BankTransactionItem? {
        if (!message.isIncoming) return null
        // Skip OTP-only messages that contain no transaction movement
        val normalized = normalizeDigits(normalizePersian(message.body))
        val lower = normalized.lowercase()

        // Must look like a bank transaction (not an OTP or ad)
        val hasDepositWord = depositTokens.any { lower.contains(it) }
        val hasWithdrawWord = withdrawalTokens.any { lower.contains(it) }
        val signedMatch = signedAmountLineRegex.find(normalized)
        val hasSignedLine = signedMatch != null && (lower.contains("مانده") || lower.contains("موجودی") || lower.contains("حساب") || lower.contains("کارت"))

        if (!hasDepositWord && !hasWithdrawWord && !hasSignedLine) return null
        // Exclude pure verification code SMS
        if ((lower.contains("رمز پویا") || lower.contains("رمز یکبار") || lower.contains("کد تایید")) &&
            !lower.contains("مانده") && !lower.contains("موجودی")
        ) {
            return null
        }

        val isExplicitToman = lower.contains("تومان") || lower.contains("toman")
        val isExplicitRial = lower.contains("ریال") || lower.contains("rial") || lower.contains("irr")

        // Parse balance first so we don't confuse balance with transaction amount
        var balanceToman: Long? = null
        var bodyWithoutBalance = normalized
        balanceRegex.find(normalized)?.let { bm ->
            val rawVal = parseNumber(bm.groupValues[1])
            val unit = bm.groupValues.getOrNull(2).orEmpty().lowercase()
            if (rawVal != null && rawVal >= 0L) {
                balanceToman = normalizeToToman(rawVal, unit, isExplicitToman, isExplicitRial)
            }
            bodyWithoutBalance = normalized.removeRange(bm.range)
        }

        // Determine direction (deposit vs withdrawal)
        val isDeposit = when {
            signedMatch != null && !hasDepositWord && !hasWithdrawWord -> signedMatch.groupValues[1] == "+"
            hasDepositWord && !hasWithdrawWord -> true
            hasWithdrawWord && !hasDepositWord -> false
            signedMatch != null -> signedMatch.groupValues[1] == "+"
            else -> {
                val depIdx = depositTokens.mapNotNull { lower.indexOf(it).takeIf { i -> i >= 0 } }.minOrNull() ?: Int.MAX_VALUE
                val witIdx = withdrawalTokens.mapNotNull { lower.indexOf(it).takeIf { i -> i >= 0 } }.minOrNull() ?: Int.MAX_VALUE
                depIdx < witIdx
            }
        }

        // Extract transaction amount from bodyWithoutBalance
        val labeledMatch = amountWithLabelRegex.find(bodyWithoutBalance)
        val signedBodyMatch = if (labeledMatch == null) signedAmountLineRegex.find(bodyWithoutBalance) else null
        val genericMatch = if (labeledMatch == null && signedBodyMatch == null) {
            genericCurrencyAmountRegex.find(bodyWithoutBalance)
        } else {
            null
        }

        val (rawAmountStr, unitStr) = when {
            labeledMatch != null -> labeledMatch.groupValues[1] to labeledMatch.groupValues.getOrNull(2).orEmpty().lowercase()
            signedBodyMatch != null -> signedBodyMatch.groupValues[2] to signedBodyMatch.groupValues.getOrNull(3).orEmpty().lowercase()
            genericMatch != null -> genericMatch.groupValues[1] to genericMatch.groupValues.getOrNull(2).orEmpty().lowercase()
            else -> return null
        }

        val rawAmount = parseNumber(rawAmountStr) ?: return null
        if (rawAmount <= 0L) return null

        val amountToman = normalizeToToman(rawAmount, unitStr, isExplicitToman, isExplicitRial)
        if (amountToman <= 0L) return null

        val bankName = detectBankName(message.address, normalized)
        return BankTransactionItem(
            messageId = message.id,
            threadId = message.threadId,
            address = message.address,
            bankName = bankName,
            amountToman = amountToman,
            isDeposit = isDeposit,
            balanceToman = balanceToman,
            dateMillis = message.dateMillis,
            body = message.body
        )
    }

    fun buildBankFinanceSummary(
        messages: List<SmsMessage>,
        daysBack: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): BankFinanceSummary {
        val cutoffMillis = nowMillis - (daysBack.coerceAtLeast(1) * 86_400_000L)
        val transactions = messages.asSequence()
            .filter { it.isIncoming && it.dateMillis >= cutoffMillis }
            .mapNotNull { parseBankTransaction(it) }
            .sortedByDescending { it.dateMillis }
            .toList()

        var deposits = 0L
        var withdrawals = 0L
        val latestBalances = LinkedHashMap<String, Long>()

        for (tx in transactions) {
            if (tx.isDeposit) deposits += tx.amountToman else withdrawals += tx.amountToman
            if (tx.balanceToman != null && tx.bankName !in latestBalances) {
                latestBalances[tx.bankName] = tx.balanceToman
            }
        }

        return BankFinanceSummary(
            totalDepositsToman = deposits,
            totalWithdrawalsToman = withdrawals,
            latestBalancesByBank = latestBalances,
            transactions = transactions
        )
    }

    fun formatTomanAmount(amount: Long, isPersian: Boolean): String {
        val absVal = kotlin.math.abs(amount)
        val formatted = String.format(java.util.Locale.US, "%,d", absVal)
        val signed = if (amount < 0) "-$formatted" else formatted
        return PhoneNumberUtilsExt.localizeDigits(signed, isPersian)
    }

    private fun detectBankName(address: String, normalizedBody: String): String {
        val combined = "${normalizePersian(address)} $normalizedBody".lowercase()
        for ((displayName, tokens) in bankPatterns) {
            if (tokens.any { combined.contains(it) }) {
                return displayName
            }
        }
        val cleanAddr = address.trim()
        return if (cleanAddr.any { it.isLetter() }) cleanAddr else "بانک"
    }

    private fun normalizeToToman(
        rawValue: Long,
        localUnit: String,
        bodyHasToman: Boolean,
        bodyHasRial: Boolean
    ): Long {
        val isToman = localUnit.contains("تومان") || localUnit.contains("toman") ||
            (localUnit.isBlank() && bodyHasToman && !bodyHasRial)
        val isRial = localUnit.contains("ریال") || localUnit.contains("ريال") ||
            localUnit.contains("rial") || localUnit.contains("irr") ||
            (!isToman && (bodyHasRial || rawValue >= 10_000L))
        return if (isRial) rawValue / 10L else rawValue
    }

    private fun parseNumber(raw: String): Long? {
        val digitsOnly = raw.filter { it in '0'..'9' }
        if (digitsOnly.isEmpty() || digitsOnly.length > 15) return null
        return digitsOnly.toLongOrNull()
    }

    fun normalizePersian(text: String): String {
        return text
            .replace('ي', 'ی')
            .replace('ك', 'ک')
            .replace('ة', 'ه')
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('\u200C', ' ')
    }

    fun normalizeDigits(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            when (ch) {
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
