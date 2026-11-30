package com.example.util

import com.example.model.SmsCategory
import java.util.Locale

data class SmsLengthInfo(
    val segmentCount: Int,
    val remainingInCurrentSegment: Int,
    val isUnicode: Boolean
)

object SmsClassifier {

    private val otpKeywords = listOf(
        "کد تایید", "کد تأیید", "کد ورود", "رمز پویا", "رمز دوم", "رمز یکبار",
        "رمز یک‌بار", "کد فعالسازی", "کد فعال‌سازی", "کد امنیتی", "کد اعتبارسنجی",
        "otp", "verification code", "verify code", "passcode", "one-time password",
        "one time password", "login code", "auth code", "security code", "2fa", "pin code"
    )

    private val bankingKeywords = listOf(
        "واریز", "برداشت", "مانده", "موجودی", "حساب", "کارت", "شبا", "تراکنش",
        "انتقال وجه", "ساتنا", "پایا", "بانک", "شاپرک", "ریال", "تومان", "قسط",
        "ملی", "ملت", "صادرات", "تجارت", "سامان", "پاسارگاد", "سپه", "کشاورزی",
        "رفاه", "مسکن", "پارسیان", "اقتصادنوین", "بلوبانک", "رسالت", "مهر ایران",
        "bank", "debited", "credited", "balance", "transaction", "account", "acct",
        "payment", "transfer", "deposit", "withdrawal", "iban", "card ending", "usd", "eur"
    )

    private val promoKeywords = listOf(
        "لغو11", "لغو 11", "لغو۱۱", "لغو ۱۱", "تخفیف", "جشنواره", "فروش ویژه",
        "پیشنهاد ویژه", "کمپین", "کد تخفیف", "رایگان", "قرعه کشی", "قرعه‌کشی",
        "ارسال عدد", "عضویت", "خرید اینترنتی", "تخفیف ویژه", "حراج",
        "unsubscribe", "reply stop", "promo", "discount", "special offer",
        "limited time", "sale", "voucher", "coupon", "deal", "cashback", "win now"
    )

    private val commercialShortCodePrefixes = listOf(
        "1000", "2000", "3000", "5000", "9000", "981000", "982000", "983000",
        "985000", "989000", "+981000", "+982000", "+983000", "+985000", "+989000"
    )

    private val otpExplicitRegex = Regex(
        """(?i)(?:code|otp|pin|passcode|رمز(?:\s*(?:پویا|دوم|ورود|یکبار\s*مصرف))?|کد(?:\s*(?:تایید|تأیید|ورود|فعالسازی|فعال‌سازی|امنیتی))?)\s*[:：\-]?\s*([0-9۰-۹]{4,8})"""
    )

    private val otpReverseRegex = Regex(
        """([0-9۰-۹]{4,8})\s*(?:is your|کد\s*(?:تایید|تأیید|ورود)|رمز)"""
    )

    private val standaloneOtpRegex = Regex("""(?<!\d)([0-9۰-۹]{4,8})(?!\d)""")

    fun classify(address: String, body: String, hasContactMatch: Boolean): SmsCategory {
        val normBody = PhoneNumberUtilsExt.toEnglishDigits(body).lowercase(Locale.US)
        val normAddr = PhoneNumberUtilsExt.toEnglishDigits(address.trim()).lowercase(Locale.US)

        // 1. Check OTP first (highest priority for quick access)
        val hasOtpKeyword = otpKeywords.any { normBody.contains(it) }
        val extractedOtp = extractOtp(body)
        if (hasOtpKeyword && extractedOtp != null) {
            return SmsCategory.OTP
        }

        // 2. Check Banking / Financial transactions
        val bankHits = bankingKeywords.count { normBody.contains(it) }
        val senderIsBank = normAddr.contains("bank") ||
            normAddr.contains("بانک") ||
            normAddr.contains("blu") ||
            normAddr.contains("mellat") ||
            normAddr.contains("melli") ||
            normAddr.contains("saman") ||
            normAddr.contains("tejarat") ||
            normAddr.contains("saderat") ||
            normAddr.contains("pasargad") ||
            normAddr.contains("sepah") ||
            normAddr.contains("resalat")
        if (senderIsBank || bankHits >= 2 || (bankHits == 1 && normBody.contains("000"))) {
            return SmsCategory.BANKING
        }

        // 3. Check Promotions / Commercial Bulk SMS
        val hasPromoKeyword = promoKeywords.any { normBody.contains(it) }
        val isShortCode = commercialShortCodePrefixes.any { normAddr.startsWith(it) } ||
            (!hasContactMatch && normAddr.any { it.isLetter() })
        if (hasPromoKeyword || (isShortCode && !hasContactMatch)) {
            return SmsCategory.PROMOTIONS
        }

        // 4. Default to Personal
        return SmsCategory.PERSONAL
    }

    fun extractOtp(body: String): String? {
        if (body.isBlank()) return null
        val normalizedBody = PhoneNumberUtilsExt.toEnglishDigits(body)
        val lower = normalizedBody.lowercase(Locale.US)
        val hasOtpCue = otpKeywords.any { lower.contains(it) } ||
            lower.contains("کد") || lower.contains("رمز") ||
            lower.contains("code") || lower.contains("verify")

        if (!hasOtpCue) return null

        otpExplicitRegex.find(normalizedBody)?.groupValues?.getOrNull(1)?.let { return it }
        otpReverseRegex.find(normalizedBody)?.groupValues?.getOrNull(1)?.let { return it }

        // Avoid matching currency amounts (like 500,000) or dates (1405/09/10)
        val candidates = standaloneOtpRegex.findAll(normalizedBody)
            .map { it.groupValues[1] }
            .filter { code ->
                val idx = normalizedBody.indexOf(code)
                val prev = normalizedBody.getOrNull(idx - 1)
                val next = normalizedBody.getOrNull(idx + code.length)
                prev != ',' && next != ',' && prev != '/' && next != '/' && prev != '.' && next != '.'
            }
            .toList()

        return candidates.firstOrNull { it.length in 4..8 }
    }

    fun calculateLengthInfo(text: String): SmsLengthInfo {
        if (text.isEmpty()) {
            return SmsLengthInfo(segmentCount = 1, remainingInCurrentSegment = 160, isUnicode = false)
        }
        val isUnicode = text.any { ch -> ch.code > 127 }
        val singleLimit = if (isUnicode) 70 else 160
        val multiLimit = if (isUnicode) 67 else 153
        val len = text.length
        return if (len <= singleLimit) {
            SmsLengthInfo(1, singleLimit - len, isUnicode)
        } else {
            val segments = (len + multiLimit - 1) / multiLimit
            val remaining = segments * multiLimit - len
            SmsLengthInfo(segments, remaining, isUnicode)
        }
    }
}
