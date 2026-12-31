package com.example.util

import java.util.Locale

enum class SmartEntityType {
    BANK_CARD,
    SHEBA,
    PHONE_NUMBER,
    URL,
    EMAIL,
    GEO_URI,
    USSD,
    OTP
}

data class SmartSmsEntity(
    val type: SmartEntityType,
    val cleanValue: String,
    val displayLabel: String
)

data class SmartTextSpan(
    val type: SmartEntityType,
    val start: Int,
    val end: Int,
    val cleanValue: String,
    val displayLabel: String
)

/**
 * 100% offline entity extractor for SMS message bubbles:
 * - 16-digit Iranian bank card numbers (Luhn validated, supports Persian/Arabic digits & separators)
 * - Iranian Sheba / IBAN (IR + 24 digits)
 * - Phone numbers (Iranian mobile / landline, 096xx call centers & international)
 * - Safe http/https URLs, www. links, and common bare domains (e.g. nshn.ir/..., site.com/path)
 * - Email addresses
 * - Geo / map coordinate URIs (geo:lat,lng?...)
 * - USSD codes (*141#, *780*1#)
 * - OTP codes (when provided by SmsClassifier)
 */
object SmartEntityExtractor {

    private val GEO_REGEX = Regex(
        pattern = """(?i)(?<![A-Za-z0-9])(geo:\s*-?[0-9]+(?:\.[0-9]+)?\s*,\s*-?[0-9]+(?:\.[0-9]+)?(?:\?[^\s<>"{}|\\^`\[\]]*)?)"""
    )

    private val EMAIL_REGEX = Regex(
        pattern = """(?i)(?<![A-Za-z0-9._%+\-])([A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,12})(?![A-Za-z0-9.\-])"""
    )

    private val SHEBA_REGEX = Regex(
        pattern = """(?i)(?<![A-Za-z0-9])IR[\s\-]?((?:[0-9][\s\-]?){24})(?![0-9])"""
    )

    // Matches 16 digits optionally grouped by spaces or hyphens
    private val CARD_REGEX = Regex(
        pattern = """(?<![0-9A-Za-z])([0-9]{4}[\s\-]?[0-9]{4}[\s\-]?[0-9]{4}[\s\-]?[0-9]{4})(?![0-9])"""
    )

    // Matches USSD codes such as *141#, *780#, *100*10#
    private val USSD_REGEX = Regex(
        pattern = """(?<![0-9A-Za-z])(\*[0-9*]{2,18}#)"""
    )

    // Matches Iranian mobile (+989/00989/09), landline (0xx-xxxxxxxx), 096xx call centers, or international (+xxx)
    private val PHONE_REGEX = Regex(
        pattern = """(?<![0-9A-Za-z+])((?:\+98|0098|0)9[0-9]{2}[\s\-]?[0-9]{3}[\s\-]?[0-9]{4}|0[1-8][0-9][\s\-]?[0-9]{4}[\s\-]?[0-9]{4}|0[1-8][0-9][\s\-]?[0-9]{3}[\s\-]?[0-9]{4}|096[0-9]{2}|\+[1-9][0-9]{6,14})(?![0-9])"""
    )

    // Full scheme URLs (http / https)
    private val FULL_URL_REGEX = Regex(
        pattern = """(?i)(?<![A-Za-z0-9])(https?://[^\s<>"{}|\\^`\[\]]+)"""
    )

    // www. or bare domain URLs (e.g. nshn.ir/?lat=..., google.com/maps, example.ir)
    private val BARE_DOMAIN_REGEX = Regex(
        pattern = """(?i)(?<![A-Za-z0-9@./])((?:www\.)?(?:[A-Za-z0-9](?:[A-Za-z0-9\-]{0,61}[A-Za-z0-9])?\.)+(?:ir|com|net|org|io|app|co|me|info|biz|gov|edu|uk|de|fr|ae|tr|ru|xyz|shop|online|site|store|link|ly|cc|gg|ai|dev|tech|club|news|tv|fm)(?::[0-9]{2,5})?(?:/[^\s<>"{}|\\^`\[\]]*)?)(?![A-Za-z0-9])"""
    )

    fun isSafeWebUrl(raw: String): Boolean {
        val lower = raw.trim().lowercase(Locale.US)
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) return false
        val withoutScheme = lower.removePrefix("https://").removePrefix("http://")
        return withoutScheme.isNotBlank() && !withoutScheme.startsWith("/") && withoutScheme.contains('.')
    }

    fun isSafeGeoUri(raw: String): Boolean =
        raw.trim().lowercase(Locale.US).startsWith("geo:")

    fun extract(
        body: String,
        otpCode: String? = null,
        maxItems: Int = 4
    ): List<SmartSmsEntity> {
        val spans = extractInlineSpans(body = body, otpCode = otpCode)
        val seen = mutableSetOf<String>()
        val results = mutableListOf<SmartSmsEntity>()
        for (span in spans) {
            if (span.type != SmartEntityType.BANK_CARD &&
                span.type != SmartEntityType.SHEBA &&
                span.type != SmartEntityType.PHONE_NUMBER &&
                span.type != SmartEntityType.URL
            ) continue
            if (seen.add(span.cleanValue)) {
                results.add(
                    SmartSmsEntity(
                        type = span.type,
                        cleanValue = span.cleanValue,
                        displayLabel = span.displayLabel
                    )
                )
            }
            if (results.size >= maxItems) break
        }
        return results
    }

    /**
     * Extracts sorted, non-overlapping clickable spans with exact character offsets inside [body].
     * Persian/Arabic digits map 1-to-1 to ASCII digits, so ranges stay exact against the original text.
     */
    fun extractInlineSpans(
        body: String,
        otpCode: String? = null
    ): List<SmartTextSpan> {
        if (body.isBlank()) return emptyList()

        val normalizedBody = normalizeDigitsToLatin(body)
        val normalizedOtp = otpCode?.let { normalizeDigitsToLatin(it).filter(Char::isDigit) }
        val spans = mutableListOf<SmartTextSpan>()
        val consumedRanges = mutableListOf<IntRange>()

        fun isOverlapping(range: IntRange): Boolean =
            consumedRanges.any { existing -> range.first <= existing.last && range.last >= existing.first }

        fun trimUrlRange(raw: String, start: Int): Pair<String, Int> {
            val trimmed = raw.trimEnd('.', ',', ')', ']', ';', '!', '?', '،', '؛', '؟', ':', '\'', '"')
            return trimmed to (start + trimmed.length)
        }

        // 1. Geo URIs (e.g. geo:35.6892,51.3890?q=...)
        for (match in GEO_REGEX.findAll(normalizedBody)) {
            val safeStart = match.range.first.coerceIn(0, body.length)
            val safeEnd = (match.range.last + 1).coerceIn(safeStart, body.length)
            if (safeEnd <= safeStart) continue
            val (cleanGeo, endExclusive) = trimUrlRange(body.substring(safeStart, safeEnd), safeStart)
            if (isSafeGeoUri(cleanGeo)) {
                val range = safeStart until endExclusive.coerceAtMost(body.length)
                if (!range.isEmpty() && !isOverlapping(range)) {
                    consumedRanges.add(range)
                    spans.add(
                        SmartTextSpan(
                            type = SmartEntityType.GEO_URI,
                            start = range.first,
                            end = range.last + 1,
                            cleanValue = cleanGeo.replace(" ", ""),
                            displayLabel = cleanGeo
                        )
                    )
                }
            }
        }

        // 2. Full http/https URLs
        for (match in FULL_URL_REGEX.findAll(body)) {
            val g = match.groups[1] ?: continue
            val (rawUrl, endExclusive) = trimUrlRange(g.value, g.range.first)
            if (!isSafeWebUrl(rawUrl)) continue
            val range = g.range.first until endExclusive
            if (range.isEmpty() || isOverlapping(range)) continue
            consumedRanges.add(range)
            val hostPreview = rawUrl
                .removePrefix("https://")
                .removePrefix("http://")
                .removePrefix("www.")
                .substringBefore('/')
                .take(24)
            spans.add(
                SmartTextSpan(
                    type = SmartEntityType.URL,
                    start = range.first,
                    end = endExclusive,
                    cleanValue = rawUrl,
                    displayLabel = hostPreview.ifBlank { rawUrl.take(24) }
                )
            )
        }

        // 3. Email addresses
        for (match in EMAIL_REGEX.findAll(body)) {
            val g = match.groups[1] ?: continue
            val range = g.range
            if (isOverlapping(range)) continue
            consumedRanges.add(range)
            val email = g.value.trim()
            spans.add(
                SmartTextSpan(
                    type = SmartEntityType.EMAIL,
                    start = range.first,
                    end = range.last + 1,
                    cleanValue = email,
                    displayLabel = email
                )
            )
        }

        // 4. Bare domains & www. links (never overlaps with emails or full URLs)
        for (match in BARE_DOMAIN_REGEX.findAll(body)) {
            val g = match.groups[1] ?: continue
            val (rawDomain, endExclusive) = trimUrlRange(g.value, g.range.first)
            val range = g.range.first until endExclusive
            if (range.isEmpty() || isOverlapping(range)) continue
            val fullUrl = "https://$rawDomain"
            if (!isSafeWebUrl(fullUrl)) continue
            // Skip plain numbers or suspicious single-letter TLDs already filtered by regex
            val firstLabel = rawDomain.substringBefore('.')
            if (firstLabel.isEmpty() || firstLabel.all(Char::isDigit)) continue
            consumedRanges.add(range)
            val hostPreview = rawDomain.removePrefix("www.").substringBefore('/').take(24)
            spans.add(
                SmartTextSpan(
                    type = SmartEntityType.URL,
                    start = range.first,
                    end = endExclusive,
                    cleanValue = fullUrl,
                    displayLabel = hostPreview.ifBlank { rawDomain.take(24) }
                )
            )
        }

        // 5. Iranian Sheba (IR + 24 digits)
        for (match in SHEBA_REGEX.findAll(normalizedBody)) {
            if (isOverlapping(match.range)) continue
            val digits = match.groupValues[1].filter(Char::isDigit)
            if (digits.length == 24) {
                val cleanSheba = "IR$digits"
                consumedRanges.add(match.range)
                spans.add(
                    SmartTextSpan(
                        type = SmartEntityType.SHEBA,
                        start = match.range.first,
                        end = match.range.last + 1,
                        cleanValue = cleanSheba,
                        displayLabel = "IR${digits.take(4)}••${digits.takeLast(4)}"
                    )
                )
            }
        }

        // 6. 16-digit Bank Card Number (Luhn verified)
        for (match in CARD_REGEX.findAll(normalizedBody)) {
            if (isOverlapping(match.range)) continue
            val digits = match.groupValues[1].filter(Char::isDigit)
            if (digits.length == 16 && isValidLuhn(digits) && isPlausibleCardPrefix(digits)) {
                consumedRanges.add(match.range)
                spans.add(
                    SmartTextSpan(
                        type = SmartEntityType.BANK_CARD,
                        start = match.range.first,
                        end = match.range.last + 1,
                        cleanValue = digits,
                        displayLabel = "${digits.take(4)}-••••-${digits.takeLast(4)}"
                    )
                )
            }
        }

        // 7. USSD codes (*141#, *780*1#)
        for (match in USSD_REGEX.findAll(normalizedBody)) {
            val g = match.groups[1] ?: continue
            if (isOverlapping(g.range)) continue
            consumedRanges.add(g.range)
            spans.add(
                SmartTextSpan(
                    type = SmartEntityType.USSD,
                    start = g.range.first,
                    end = g.range.last + 1,
                    cleanValue = g.value,
                    displayLabel = g.value
                )
            )
        }

        // 8. Phone Numbers
        for (match in PHONE_REGEX.findAll(normalizedBody)) {
            val g = match.groups[1] ?: continue
            if (isOverlapping(g.range)) continue
            val raw = g.value
            val cleanPhone = buildString {
                raw.forEachIndexed { index, ch ->
                    if (ch.isDigit() || (index == 0 && ch == '+')) append(ch)
                }
            }
            val digitsOnly = cleanPhone.filter(Char::isDigit)
            if (digitsOnly.length < 5) continue
            if (normalizedOtp != null && digitsOnly == normalizedOtp) continue

            consumedRanges.add(g.range)
            spans.add(
                SmartTextSpan(
                    type = SmartEntityType.PHONE_NUMBER,
                    start = g.range.first,
                    end = g.range.last + 1,
                    cleanValue = cleanPhone,
                    displayLabel = cleanPhone
                )
            )
        }

        // 9. OTP Code exact highlight inside text
        if (!normalizedOtp.isNullOrBlank() && normalizedOtp.length in 4..8) {
            val idx = normalizedBody.indexOf(normalizedOtp)
            if (idx >= 0) {
                val range = idx until (idx + normalizedOtp.length)
                if (!isOverlapping(range)) {
                    consumedRanges.add(range)
                    spans.add(
                        SmartTextSpan(
                            type = SmartEntityType.OTP,
                            start = range.first,
                            end = range.last + 1,
                            cleanValue = normalizedOtp,
                            displayLabel = normalizedOtp
                        )
                    )
                }
            }
        }

        return spans.sortedBy { it.start }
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
        if (digits.isEmpty() || digits.toSet().size <= 2) return false
        val first = digits.firstOrNull() ?: return false
        return first == '6' || first == '5' || first == '4' || first == '2'
    }
}
