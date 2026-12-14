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

    // ---- Offline Banking SMS Financial Parser (Strict 3-Gate Engine) ----

    private data class BankPatternSpec(
        val displayName: String,
        val senderTokens: List<String>,
        val bodyTokens: List<String>
    )

    private val bankPatterns: List<BankPatternSpec> = listOf(
        BankPatternSpec(
            displayName = "بانک ملی",
            senderTokens = listOf("melli", "bmi", "baam", "ملی", "بام"),
            bodyTokens = listOf("بانک ملی", "بانکملی", "melli", "bmi", "سامانه بام")
        ),
        BankPatternSpec(
            displayName = "بانک ملت",
            senderTokens = listOf("mellat", "behpardakht", "ملت", "بهپرداخت"),
            bodyTokens = listOf("بانک ملت", "بانکملت", "mellat", "بهپرداخت")
        ),
        BankPatternSpec(
            displayName = "بانک صادرات",
            senderTokens = listOf("saderat", "bsi", "sepino", "صادرات", "سپینو"),
            bodyTokens = listOf("بانک صادرات", "صادرات ایران", "saderat", "bsi", "سپینو")
        ),
        BankPatternSpec(
            displayName = "بانک تجارت",
            senderTokens = listOf("tejarat", "تجارت"),
            bodyTokens = listOf("بانک تجارت", "tejarat")
        ),
        BankPatternSpec(
            displayName = "بانک سپه",
            senderTokens = listOf("sepah", "سپه"),
            bodyTokens = listOf("بانک سپه", "sepah")
        ),
        BankPatternSpec(
            displayName = "بانک پاسارگاد",
            senderTokens = listOf("pasargad", "bpi", "wepod", "پاسارگاد", "ویپاد"),
            bodyTokens = listOf("بانک پاسارگاد", "پاسارگاد", "pasargad", "ویپاد", "wepod")
        ),
        BankPatternSpec(
            displayName = "بلوبانک",
            senderTokens = listOf("blubank", "blu", "بلو", "بلوبانک"),
            bodyTokens = listOf("بلوبانک", "بلو بانک", "blubank")
        ),
        BankPatternSpec(
            displayName = "بانک سامان",
            senderTokens = listOf("saman", "سامان"),
            bodyTokens = listOf("بانک سامان", "saman")
        ),
        BankPatternSpec(
            displayName = "بانک پارسیان",
            senderTokens = listOf("parsian", "پارسیان"),
            bodyTokens = listOf("بانک پارسیان", "پارسیان", "parsian")
        ),
        BankPatternSpec(
            displayName = "بانک آینده",
            senderTokens = listOf("ayandeh", "اینده", "آینده"),
            bodyTokens = listOf("بانک اینده", "بانک آینده", "ayandeh")
        ),
        BankPatternSpec(
            displayName = "بانک کشاورزی",
            senderTokens = listOf("keshavarzi", "bki", "کشاورزی"),
            bodyTokens = listOf("بانک کشاورزی", "keshavarzi", "bki")
        ),
        BankPatternSpec(
            displayName = "بانک مسکن",
            senderTokens = listOf("maskan", "مسکن"),
            bodyTokens = listOf("بانک مسکن", "maskan")
        ),
        BankPatternSpec(
            displayName = "بانک رفاه",
            senderTokens = listOf("refah", "رفاه"),
            bodyTokens = listOf("بانک رفاه", "refah")
        ),
        BankPatternSpec(
            displayName = "بانک شهر",
            senderTokens = listOf("shahr", "شهر"),
            bodyTokens = listOf("بانک شهر", "shahrbank")
        ),
        BankPatternSpec(
            displayName = "بانک اقتصاد نوین",
            senderTokens = listOf("enbank", "eghtesad", "اقتصاد نوین"),
            bodyTokens = listOf("بانک اقتصاد نوین", "اقتصاد نوین", "enbank")
        ),
        BankPatternSpec(
            displayName = "بانک دی",
            senderTokens = listOf("daybank", "بانک دی"),
            bodyTokens = listOf("بانک دی", "daybank")
        ),
        BankPatternSpec(
            displayName = "بانک رسالت",
            senderTokens = listOf("resalat", "رسالت"),
            bodyTokens = listOf("بانک رسالت", "قرض الحسنه رسالت", "resalat")
        ),
        BankPatternSpec(
            displayName = "بانک مهر ایران",
            senderTokens = listOf("mehreiran", "qmb", "مهر ایران"),
            bodyTokens = listOf("بانک مهر ایران", "قرض الحسنه مهر", "mehreiran", "qmb")
        ),
        BankPatternSpec(
            displayName = "بانک سینا",
            senderTokens = listOf("sinabank", "sina", "سینا"),
            bodyTokens = listOf("بانک سینا", "sinabank")
        ),
        BankPatternSpec(
            displayName = "بانک گردشگری",
            senderTokens = listOf("tourism", "gardeshgari", "گردشگری"),
            bodyTokens = listOf("بانک گردشگری", "گردشگری", "tourismbank")
        ),
        BankPatternSpec(
            displayName = "پست بانک",
            senderTokens = listOf("postbank", "پست بانک"),
            bodyTokens = listOf("پست بانک", "postbank")
        ),
        BankPatternSpec(
            displayName = "بانک سرمایه",
            senderTokens = listOf("sarmayeh", "سرمایه"),
            bodyTokens = listOf("بانک سرمایه", "sarmayeh")
        ),
        BankPatternSpec(
            displayName = "بانک کارآفرین",
            senderTokens = listOf("karafarin", "کارافرین", "کارآفرین"),
            bodyTokens = listOf("بانک کارافرین", "بانک کارآفرین", "کارافرین", "karafarin")
        ),
        BankPatternSpec(
            displayName = "بانک خاورمیانه",
            senderTokens = listOf("middleeast", "khavarmianeh", "خاورمیانه"),
            bodyTokens = listOf("بانک خاورمیانه", "خاورمیانه", "middleeastbank")
        ),
        BankPatternSpec(
            displayName = "بانک ایران زمین",
            senderTokens = listOf("iranzamin", "izbank", "ایران زمین"),
            bodyTokens = listOf("بانک ایران زمین", "ایران زمین", "iranzamin")
        ),
        BankPatternSpec(
            displayName = "بانک توسعه تعاون",
            senderTokens = listOf("ttbank", "توسعه تعاون"),
            bodyTokens = listOf("بانک توسعه تعاون", "توسعه تعاون", "ttbank")
        ),
        BankPatternSpec(
            displayName = "بانک صنعت و معدن",
            senderTokens = listOf("bim", "صنعت و معدن"),
            bodyTokens = listOf("بانک صنعت و معدن", "صنعت و معدن")
        ),
        BankPatternSpec(
            displayName = "موسسه ملل",
            senderTokens = listOf("melal", "ملل"),
            bodyTokens = listOf("موسسه ملل", "موسسه اعتباری ملل", "melal")
        ),
        BankPatternSpec(
            displayName = "بانک قوامین",
            senderTokens = listOf("ghavamin", "قوامین"),
            bodyTokens = listOf("بانک قوامین", "قوامین", "ghavamin")
        ),
        BankPatternSpec(
            displayName = "بانک حکمت",
            senderTokens = listOf("hekmat", "حکمت"),
            bodyTokens = listOf("بانک حکمت", "حکمت ایرانیان", "hekmat")
        ),
        BankPatternSpec(
            displayName = "بانک انصار",
            senderTokens = listOf("ansar", "انصار"),
            bodyTokens = listOf("بانک انصار", "ansarbank")
        )
    )

    // Gate 1: Hard-rejection lists (OTP, failed, bills/installment reminders, ads/telecom, balance inquiry)
    private val hardExcludeOtpTokens = listOf(
        "رمز پویا", "رمز دوم", "رمز یکبار", "رمزیکبار", "یکبار مصرف", "یکبارمصرف",
        "کد تایید", "کد تائید", "کد ورود", "کد امنیتی", "کد فعالسازی", "کد فعال سازی",
        "کد احراز", "رمز عبور", "رمز اینترنتی", "رمز کارت", "رمز اول",
        "محرمانه", "در اختیار دیگران", "در اختیار کسی", "مدت اعتبار",
        "ثانیه اعتبار", "اعتبار 120", "اعتبار 60", "cvv2",
        "otp", "verification code", "passcode", "one-time", "dynamic pin", "auth code"
    )

    private val hardExcludeFailedTokens = listOf(
        "ناموفق", "تراکنش لغو", "لغو شد", "عدم کفایت", "موجودی کافی نیست",
        "موجودی ناکافی", "خطا در تراکنش", "انجام نشد", "رد شد", "باطل شد",
        "کارت مسدود", "حساب مسدود", "failed", "declined", "insufficient",
        "unsuccessful", "cancelled", "canceled"
    )

    private val hardExcludeBillAndReminderTokens = listOf(
        "شناسه قبض", "شناسه پرداخت", "مهلت پرداخت", "موعد پرداخت", "سررسید",
        "یاداوری قسط", "یاداوری پرداخت", "یاداوری سررسید", "قسط معوق", "اقساط معوق", "بدهی معوق",
        "صورتحساب", "صدور قبض", "قبض برق", "قبض گاز", "قبض اب", "قبض تلفن",
        "قبض موبایل", "قبض جریمه", "خلافی خودرو", "مبلغ قبض", "مبلغ قابل پرداخت",
        "نسبت به پرداخت", "اقدام نمایید", "اقدام فرمایید", "مشترک گرامی",
        "بدهی شما", "دوره مصرف", "شرکت برق", "شرکت گاز", "اب و فاضلاب",
        "invoice", "due date", "bill amount", "payment reminder"
    )

    private val hardExcludePromoAndTelecomTokens = listOf(
        "لغو11", "لغو 11", "تخفیف", "جایزه", "قرعه کشی", "جشنواره",
        "کد تخفیف", "پیشنهاد ویژه", "فروش ویژه", "سفارش شما", "ثبت سفارش",
        "تحویل سفارش", "ارسال رایگان", "بسته اینترنت", "بسته مکالمه",
        "شارژ شگفت انگیز", "خرید بسته", "همراه اول", "ایرانسل", "رایتل",
        "شاتل موبایل", "دیجی کالا", "دیجیکالا", "اسنپ فود", "تپسی", "باسلام",
        "کلیک کنید", "نصب اپلیکیشن", "دانلود اپلیکیشن", "http://", "https://", "www.",
        "discount", "promo code", "special offer"
    )

    private val pureBalanceInquiryTokens = listOf(
        "اعلام موجودی", "استعلام موجودی", "مانده گیری", "گزارش موجودی", "balance inquiry"
    )

    // Gate 2: Transaction movement tokens
    private val strongDepositTokens = listOf(
        "واریز", "واریزی", "بستانکار", "انتقال به حساب", "انتقال به کارت",
        "به حساب شما", "به کارت شما", "برگشت وجه", "دریافت وجه", "اصلاحیه واریز",
        "deposited", "credited"
    )
    private val strongWithdrawalTokens = listOf(
        "برداشت", "بدهکار", "کسر از حساب", "کسر شد", "انتقال از حساب", "انتقال از کارت",
        "از حساب شما", "از کارت شما", "کارمزد", "خرید اینترنتی", "خرید فروشگاهی",
        "خرید پایانه", "خرید با کارت", "کارت به کارت از",
        "debited", "withdrawn"
    )
    private val contextualWithdrawalTokens = listOf(
        "خرید", "پرداخت", "کسر", "انتقال", "spent", "purchase", "paid", "debit"
    )
    private val bankingContextTokens = listOf(
        "مانده", "موجودی", "حساب", "کارت", "بانک", "شبا", "سپرده",
        "balance", "bal:", "account", "acct", "card"
    )
    private val accountOrCardTokens = listOf(
        "حساب", "کارت", "شبا", "سپرده", "account", "acct", "card"
    )
    private val balanceContextTokens = listOf(
        "مانده", "موجودی", "balance", "bal"
    )

    private val personalMobileSenderRegex = Regex("""^(?:\+?98|0098|0)?9\d{9}$""")

    private val balanceRegex = Regex(
        """(?:مانده|موجودی|balance|bal)\s*(?:فعلی|قابل\s*برداشت|حساب|کارت)?\s*[:：\-]?\s*([+-]?[0-9][0-9,،._]*)(?:\s*(ریال|تومان|irr|rial|toman))?""",
        RegexOption.IGNORE_CASE
    )
    private val amountWithLabelRegex = Regex(
        """(?:مبلغ|واریز|واریزی|برداشت|بستانکار|بدهکار|خرید|پرداخت|انتقال|کسر|کارمزد|amount|credited|debited|spent|paid)\s*(?:به\s*حساب|از\s*حساب|وجه|مبلغ)?\s*[:：\-]?\s*([+-]?[0-9][0-9,،._]+)(?:\s*(ریال|تومان|irr|rial|toman))?""",
        RegexOption.IGNORE_CASE
    )
    private val leadingSignedAmountLineRegex = Regex(
        """(?m)^\s*([+-])\s*([0-9][0-9,،._]{3,})(?:\s*(ریال|تومان|irr|rial|toman))?\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val trailingSignedAmountLineRegex = Regex(
        """(?m)^\s*([0-9][0-9,،._]{3,})\s*([+-])(?:\s*(ریال|تومان|irr|rial|toman))?\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val genericCurrencyAmountRegex = Regex(
        """([+-]?[0-9][0-9,،._]{2,})\s*(ریال|تومان|irr|rial|toman)""",
        RegexOption.IGNORE_CASE
    )

    // Gate 3: Non-amount noise scrubbers (card numbers, account/tracking IDs, dates, times)
    private val maskedOrFullCardRegex = Regex(
        """\b\d{4}[-\s*•xX]{0,2}\d{2,4}[-\s*•xX]{1,6}\d{4}\b|\b\d{16}\b"""
    )
    private val labeledMetadataNumberRegex = Regex(
        """(?<!از[ \t])(?<!به[ \t])(?:شماره[ \t]*)?(?:حساب|کارت|شبا|سپرده|پیگیری|مرجع|ارجاع|ترمینال|پایانه|شعبه|کد[ \t]*شعبه|سند|ردیف|کد[ \t]*تراکنش|account|acct|ref|trace)[ \t]*[:：\-]?[ \t]*[A-Za-z0-9\-.*/*]+(?![ \t]*[,،]\d)(?![ \t]*(?:ریال|تومان|irr|rial|toman))""",
        RegexOption.IGNORE_CASE
    )
    private val dateNoiseRegex = Regex(
        """\b(?:13|14|20)?\d{2}[/\-.]\d{1,2}[/\-.]\d{1,2}\b"""
    )
    private val timeNoiseRegex = Regex(
        """\b\d{1,2}:\d{2}(?::\d{2})?\b"""
    )

    fun computeBankSenderKey(address: String): String {
        val key = PhoneNumberUtilsExt.matchKey(address)
        return key.ifBlank { normalizePersian(address).trim().lowercase() }
    }

    fun parseBankTransaction(message: SmsMessage): BankTransactionItem? {
        if (!message.isIncoming) return null

        val normalized = normalizeDigits(normalizePersian(message.body))
        val lower = normalized.lowercase()
        val senderDigitsClean = normalizeDigits(message.address).replace(Regex("""[\s\-()]"""), "")

        // Gate 2a: Never classify personal mobile numbers (09xxxxxxxxx / +989xxxxxxxxx) as bank SMS
        if (personalMobileSenderRegex.matches(senderDigitsClean)) return null

        // Gate 1: Strict hard exclusions (OTPs, failed txns, bills/installment reminders, ads/telecom, pure inquiries)
        if (hardExcludeOtpTokens.any { lower.contains(it) }) return null
        if (hardExcludeFailedTokens.any { lower.contains(it) }) return null
        if (hardExcludeBillAndReminderTokens.any { lower.contains(it) }) return null
        if (hardExcludePromoAndTelecomTokens.any { lower.contains(it) }) return null
        if (pureBalanceInquiryTokens.any { lower.contains(it) }) return null

        // Gate 2b: Check recognized bank identity vs. strict structured bank format
        val recognizedBank = detectRecognizedBank(message.address, normalized)
        val hasBankingContext = bankingContextTokens.any { lower.contains(it) }
        val hasAccountOrCard = accountOrCardTokens.any { lower.contains(it) }
        val hasBalanceWord = balanceContextTokens.any { lower.contains(it) }

        val hasStrongDeposit = strongDepositTokens.any { lower.contains(it) }
        val hasStrongWithdraw = strongWithdrawalTokens.any { lower.contains(it) }
        val hasContextualWithdraw = hasBankingContext && contextualWithdrawalTokens.any { lower.contains(it) }

        val leadingSigned = leadingSignedAmountLineRegex.find(normalized)
        val trailingSigned = if (leadingSigned == null) trailingSignedAmountLineRegex.find(normalized) else null
        val signedSign: String? = when {
            leadingSigned != null -> leadingSigned.groupValues[1]
            trailingSigned != null -> trailingSigned.groupValues[2]
            else -> null
        }
        val hasSignedMovement = signedSign != null && (hasAccountOrCard || hasBalanceWord)

        val hasValidMovement = hasStrongDeposit || hasStrongWithdraw || hasContextualWithdraw || hasSignedMovement
        if (!hasValidMovement) return null

        if (recognizedBank == null) {
            // Without a recognized bank name/sender, require strict structured banking format
            val isStrictBankStructure = hasAccountOrCard && hasBalanceWord &&
                (hasStrongDeposit || hasStrongWithdraw || hasSignedMovement)
            if (!isStrictBankStructure) return null
        } else {
            // Even for a recognized bank, require banking context or strong explicit movement
            if (!hasStrongDeposit && !hasStrongWithdraw && !hasSignedMovement && !hasBalanceWord && !hasAccountOrCard) {
                return null
            }
        }

        val isExplicitToman = lower.contains("تومان") || lower.contains("toman")
        val isExplicitRial = lower.contains("ریال") || lower.contains("rial") || lower.contains("irr")

        // Gate 3a: Extract balance first and remove it so balance is never mistaken for transaction amount
        var balanceRial: Long? = null
        var bodyWithoutBalance = normalized
        balanceRegex.find(normalized)?.let { bm ->
            val rawVal = parseNumber(bm.groupValues[1])
            val unit = bm.groupValues.getOrNull(2).orEmpty().lowercase()
            if (rawVal != null && rawVal >= 0L) {
                balanceRial = normalizeToRial(rawVal, unit, isExplicitToman, isExplicitRial)
            }
            bodyWithoutBalance = normalized.removeRange(bm.range)
        }

        // Gate 3b: Strip card numbers, account/tracking numbers, dates, and times before amount extraction
        val scrubbedBody = bodyWithoutBalance
            .let { maskedOrFullCardRegex.replace(it, " ") }
            .let { labeledMetadataNumberRegex.replace(it, " ") }
            .let { dateNoiseRegex.replace(it, " ") }
            .let { timeNoiseRegex.replace(it, " ") }

        // Gate 3c: Extract transaction amount
        val labeledMatch = amountWithLabelRegex.find(scrubbedBody)
        val signedLeadingBody = if (labeledMatch == null) leadingSignedAmountLineRegex.find(scrubbedBody) else null
        val signedTrailingBody = if (labeledMatch == null && signedLeadingBody == null) {
            trailingSignedAmountLineRegex.find(scrubbedBody)
        } else {
            null
        }
        val genericMatch = if (labeledMatch == null && signedLeadingBody == null && signedTrailingBody == null) {
            genericCurrencyAmountRegex.find(scrubbedBody)
        } else {
            null
        }

        val (rawAmountStr, unitStr, extractedSign) = when {
            labeledMatch != null -> Triple(
                labeledMatch.groupValues[1],
                labeledMatch.groupValues.getOrNull(2).orEmpty().lowercase(),
                labeledMatch.groupValues[1].trim().firstOrNull()?.takeIf { it == '+' || it == '-' }?.toString()
            )
            signedLeadingBody != null -> Triple(
                signedLeadingBody.groupValues[2],
                signedLeadingBody.groupValues.getOrNull(3).orEmpty().lowercase(),
                signedLeadingBody.groupValues[1]
            )
            signedTrailingBody != null -> Triple(
                signedTrailingBody.groupValues[1],
                signedTrailingBody.groupValues.getOrNull(3).orEmpty().lowercase(),
                signedTrailingBody.groupValues[2]
            )
            genericMatch != null -> Triple(
                genericMatch.groupValues[1],
                genericMatch.groupValues.getOrNull(2).orEmpty().lowercase(),
                genericMatch.groupValues[1].trim().firstOrNull()?.takeIf { it == '+' || it == '-' }?.toString()
            )
            else -> return null
        }

        val rawAmount = parseNumber(rawAmountStr) ?: return null
        if (rawAmount <= 0L) return null

        val amountRial = normalizeToRial(rawAmount, unitStr, isExplicitToman, isExplicitRial)
        if (amountRial < 100L) return null
        val amountToman = amountRial / 10L
        if (amountToman <= 0L) return null

        // Determine direction (deposit vs withdrawal)
        val effectiveWithdrawTokens = if (hasStrongWithdraw) strongWithdrawalTokens else contextualWithdrawalTokens
        val hasWithdrawSide = hasStrongWithdraw || hasContextualWithdraw
        val effectiveSign = extractedSign ?: signedSign
        val isDeposit = when {
            hasStrongDeposit && !hasWithdrawSide -> true
            hasWithdrawSide && !hasStrongDeposit -> false
            effectiveSign != null -> effectiveSign == "+"
            else -> {
                val depIdx = strongDepositTokens.mapNotNull { lower.indexOf(it).takeIf { i -> i >= 0 } }.minOrNull()
                    ?: Int.MAX_VALUE
                val witIdx = effectiveWithdrawTokens.mapNotNull { lower.indexOf(it).takeIf { i -> i >= 0 } }.minOrNull()
                    ?: Int.MAX_VALUE
                depIdx < witIdx
            }
        }

        val cleanAddr = message.address.trim()
        val bankName = recognizedBank
            ?: if (cleanAddr.any { it.isLetter() }) cleanAddr else "بانک"

        return BankTransactionItem(
            messageId = message.id,
            threadId = message.threadId,
            address = message.address,
            bankName = bankName,
            amountToman = amountToman,
            isDeposit = isDeposit,
            balanceToman = balanceRial?.div(10L),
            dateMillis = message.dateMillis,
            body = message.body,
            amountRial = amountRial,
            balanceRial = balanceRial,
            senderKey = computeBankSenderKey(message.address)
        )
    }

    fun buildBankFinanceSummary(
        messages: List<SmsMessage>,
        daysBack: Int,
        nowMillis: Long = System.currentTimeMillis(),
        ignoredMessageIds: Set<Long> = emptySet(),
        ignoredSenderKeys: Set<String> = emptySet()
    ): BankFinanceSummary {
        val cutoffMillis = nowMillis - (daysBack.coerceAtLeast(1) * 86_400_000L)
        val transactions = messages.asSequence()
            .filter { msg ->
                msg.isIncoming &&
                    msg.dateMillis >= cutoffMillis &&
                    msg.id !in ignoredMessageIds &&
                    computeBankSenderKey(msg.address) !in ignoredSenderKeys
            }
            .mapNotNull { parseBankTransaction(it) }
            .sortedByDescending { it.dateMillis }
            .toList()

        var depositsRial = 0L
        var withdrawalsRial = 0L
        val latestBalancesRial = LinkedHashMap<String, Long>()

        for (tx in transactions) {
            if (tx.isDeposit) depositsRial += tx.amountRial else withdrawalsRial += tx.amountRial
            if (tx.balanceRial != null && tx.bankName !in latestBalancesRial) {
                latestBalancesRial[tx.bankName] = tx.balanceRial
            }
        }

        return BankFinanceSummary(
            totalDepositsToman = depositsRial / 10L,
            totalWithdrawalsToman = withdrawalsRial / 10L,
            latestBalancesByBank = latestBalancesRial.mapValues { it.value / 10L },
            transactions = transactions,
            totalDepositsRial = depositsRial,
            totalWithdrawalsRial = withdrawalsRial,
            latestBalancesRialByBank = latestBalancesRial
        )
    }

    fun formatTomanAmount(amount: Long, isPersian: Boolean): String {
        val absVal = kotlin.math.abs(amount)
        val formatted = String.format(java.util.Locale.US, "%,d", absVal)
        val signed = if (amount < 0) "-$formatted" else formatted
        return PhoneNumberUtilsExt.localizeDigits(signed, isPersian)
    }

    fun formatCurrencyAmount(
        amountRial: Long,
        unit: com.example.model.BankCurrencyUnit,
        isPersian: Boolean
    ): String {
        val displayValue = when (unit) {
            com.example.model.BankCurrencyUnit.TOMAN -> amountRial / 10L
            com.example.model.BankCurrencyUnit.RIAL -> amountRial
        }
        return formatTomanAmount(displayValue, isPersian)
    }

    private fun detectRecognizedBank(address: String, normalizedBody: String): String? {
        val senderLower = normalizePersian(address).lowercase()
        val bodyLower = normalizedBody.lowercase()
        for (spec in bankPatterns) {
            if (spec.senderTokens.any { senderLower.contains(it) }) {
                return spec.displayName
            }
        }
        for (spec in bankPatterns) {
            if (spec.bodyTokens.any { bodyLower.contains(it) }) {
                return spec.displayName
            }
        }
        return null
    }

    private fun normalizeToRial(
        rawValue: Long,
        localUnit: String,
        bodyHasToman: Boolean,
        bodyHasRial: Boolean
    ): Long {
        val isToman = localUnit.contains("تومان") || localUnit.contains("toman") ||
            (localUnit.isBlank() && bodyHasToman && !bodyHasRial)
        val isRial = localUnit.contains("ریال") || localUnit.contains("rial") || localUnit.contains("irr") ||
            (!isToman && (bodyHasRial || rawValue >= 10_000L))
        return if (isRial) rawValue else rawValue * 10L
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
