package com.example.util

import java.util.Locale

enum class SmartEntityType {
    BANK_CARD,
    SHEBA,
    PHONE_NUMBER,
    URL
}

data class SmartSmsEntity(
    val type: SmartEntityType,
    val cleanValue: String,
    val displayLabel: String
)

/**
 * 100% offline entity extractor for SMS message bubbles:
 * - 16-digit Iranian bank card numbers (Luhn validated, supports Persian/Arabic digits & separators)
 * - Iranian Sheba / IBAN (IR + 24 digits)
 * - Phone numbers (Iranian mobile / landline & international, excluding card/Sheba/OTP digits)
 * - Safe http/https URLs
 */
object SmartEntityExtractor {

    private val SHEBA_REGEX = Regex(
        pattern = """(?i)(?<![A-Za-z0-9])IR[\s\-]?((?:[0-9][\s\-]?){24})(?![0-9])"""
    )

    // Matches 16 digits optionally grouped by spaces or hyphens
    private val CARD_REGEX = Regex(
        pattern = """(?<![0-9A-Za-z])([0-9]{4}[\s\-]?[0-9]{4}[\s\-]?[0-9]{4}[\s\-]?[0-9]{4})(?![0-9])"""
    )

    // Matches Iranian mobile (+989 / 00989 / 09) or landline (0xx-xxxxxxxx) or international (+xxx)
    private val PHONE_REGEX = Regex(
        pattern = """(?<![0-9A-Za-z])((?:\+98|0098|0)9[0-9]{2}[\s\-]?[0-9]{3}[\s\-]?[0-9]{4}|0[1-8][0-9][\s\-]?[0-9]{4}[\s\-]?[0-9]{4}|\+[1-9][0-9]{7,13})(?![0-9])"""
    )

    private val URL_REGEX = Regex(
        pattern = """(?i)\b(https?://[^\s<>"{}|\\^`\[\]]+)"""
    )

    fun extract(
        body: String,
        otpCode: String? = null,
        maxItems: Int = 4
    ): List<SmartSmsEntity> {
        if (body.isBlank()) return emptyList()

        val normalizedBody = normalizeDigitsToLatin(body)
        val results = mutableListOf<SmartSmsEntity>()
        val seenValues = mutableSetOf<String>()
        val consumedRanges = mutableListOf<IntRange>()
        val normalizedOtp = otpCode?.let { normalizeDigitsToLatin(it).filter(Char::isDigit) }

        fun isOverlapping(range: IntRange): Boolean =
            consumedRanges.any { existing -> range.first <= existing.last && range.last >= existing.first }

        // 1. Iranian Sheba (IR + 24 digits)
        for (match in SHEBA_REGEX.findAll(normalizedBody)) {
            val digits = match.groupValues[1].filter(Char::isDigit)
            if (digits.length == 24) {
                val cleanSheba = "IR$digits"
                if (seenValues.add(cleanSheba)) {
                    consumedRanges.add(match.range)
                    val display = "IR${digits.take(4)}••${digits.takeLast(4)}"
                    results.add(
                        SmartSmsEntity(
                            type = SmartEntityType.SHEBA,
                            cleanValue = cleanSheba,
                            displayLabel = display
                        )
                    )
                }
            }
        }

        // 2. 16-digit Bank Card Number (Luhn verified)
        for (match in CARD_REGEX.findAll(normalizedBody)) {
            if (isOverlapping(match.range)) continue
            val digits = match.groupValues[1].filter(Char::isDigit)
            if (digits.length == 16 && isValidLuhn(digits) && isPlausibleCardPrefix(digits)) {
                if (seenValues.add(digits)) {
                    consumedRanges.add(match.range)
                    val display = "${digits.take(4)}-••••-${digits.takeLast(4)}"
                    results.add(
                        SmartSmsEntity(
                            type = SmartEntityType.BANK_CARD,
                            cleanValue = digits,
                            displayLabel = display
                        )
                    )
                }
            }
        }

        // 3. Phone Numbers
        for (match in PHONE_REGEX.findAll(normalizedBody)) {
            if (isOverlapping(match.range)) continue
            val raw = match.groupValues[1]
            val cleanPhone = buildString {
                raw.forEachIndexed { index, ch ->
                    if (ch.isDigit() || (index == 0 && ch == '+')) append(ch)
                }
            }
            val digitsOnly = cleanPhone.filter(Char::isDigit)
            if (digitsOnly.length < 8) continue
            if (normalizedOtp != null && digitsOnly == normalizedOtp) continue

            if (seenValues.add(cleanPhone)) {
                consumedRanges.add(match.range)
                results.add(
                    SmartSmsEntity(
                        type = SmartEntityType.PHONE_NUMBER,
                        cleanValue = cleanPhone,
                        displayLabel = cleanPhone
                    )
                )
            }
        }

        // 4. Safe Web URLs (http / https only)
        for (match in URL_REGEX.findAll(body)) {
            val rawUrl = match.groupValues[1].trimEnd('.', ',', ')', ']', ';', '!', '?')
            val lower = rawUrl.lowercase(Locale.US)
            if (!lower.startsWith("https://") && !lower.startsWith("http://")) continue
            if (seenValues.add(rawUrl)) {
                val hostPreview = rawUrl
                    .removePrefix("https://")
                    .removePrefix("http://")
                    .removePrefix("www.")
                    .substringBefore('/')
                    .take(24)
                results.add(
                    SmartSmsEntity(
                        type = SmartEntityType.URL,
                        cleanValue = rawUrl,
                        displayLabel = hostPreview.ifBlank { rawUrl.take(24) }
                    )
                )
            }
        }

        return results.take(maxItems)
    }

    fun normalizeDigitsToLatin(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - '\u06F0'.code)).toChar())
                in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - '\u0660'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    internal fun isValidLuhn(digits: String): Boolean {
        if (digits.length != 16 || !digits.all(Char::isDigit)) return false
        var sum = 0
        for (i in digits.indices) {
            var digit = digits[i] - '0'
            if (i % 2 == 0) {
                digit *= 2
                if (digit > 9) digit -= 9
            }
            sum += digit
        }
        return sum % 10 == 0
    }

    private fun isPlausibleCardPrefix(digits: String): Boolean {
        // Avoid all-same digits like 0000000000000000
        if (digits.toSet().size <= 2) return false
        // Iranian Shetab cards start with 5 or 6 (e.g., 6037, 6104, 6219, 6274, 5892, 5022...)
        // International Visa/Mastercard/Amex start with 4, 5, 6, or 2
        val first = digits.first()
        return first == '6' || first == '5' || first == '4' || first == '2'
    }
}
