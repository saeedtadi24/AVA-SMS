package com.example.tts

import com.example.model.TtsVoicePersona
import com.example.util.VoiceLocale

/**
 * Natural Persian & English SMS speech preprocessor.
 * Converts dates (Jalali & Gregorian), clocks/times, currency amounts, percentages,
 * decimals, cardinal numbers, Iranian phone numbers, bank cards, OTP codes, and formal
 * written Persian expressions into fluid, natural, human-like spoken wording so both
 * Piper/VITS neural models and Android TTS pronounce every SMS accurately and clearly.
 */
object PersianSpeechNormalizer {

    private val PERSIAN_MONTHS = arrayOf(
        "",
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
    )

    private val GREGORIAN_MONTHS_FA = arrayOf(
        "",
        "ژانویه", "فوریه", "مارس", "آوریل", "مه", "ژوئن",
        "ژوئیه", "اوت", "سپتامبر", "اکتبر", "نوامبر", "دسامبر"
    )

    private val GREGORIAN_MONTHS_EN = arrayOf(
        "",
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )

    private val FA_ONES = arrayOf(
        "", "یک", "دو", "سه", "چهار", "پنج", "شش", "هفت", "هشت", "نه"
    )

    private val FA_TEENS = arrayOf(
        "ده", "یازده", "دوازده", "سیزده", "چهارده", "پانزده",
        "شانزده", "هفده", "هجده", "نوزده"
    )

    private val FA_TENS = arrayOf(
        "", "ده", "بیست", "سی", "چهل", "پنجاه", "شصت", "هفتاد", "هشتاد", "نود"
    )

    private val FA_HUNDREDS = arrayOf(
        "", "صد", "دویست", "سیصد", "چهارصد", "پانصد",
        "ششصد", "هفتصد", "هشتصد", "نهصد"
    )

    private val FA_SCALES = arrayOf(
        "", "هزار", "میلیون", "میلیارد", "تریلیون"
    )

    private val FA_DIGIT_WORDS = arrayOf(
        "صفر", "یک", "دو", "سه", "چهار", "پنج", "شش", "هفت", "هشت", "نه"
    )

    private val FA_DAY_ORDINALS = arrayOf(
        "",
        "اول", "دوم", "سوم", "چهارم", "پنجم", "ششم", "هفتم", "هشتم", "نهم", "دهم",
        "یازدهم", "دوازدهم", "سیزدهم", "چهاردهم", "پانزدهم", "شانزدهم", "هفدهم", "هجدهم", "نوزدهم", "بیستم",
        "بیست و یکم", "بیست و دوم", "بیست و سوم", "بیست و چهارم", "بیست و پنجم",
        "بیست و ششم", "بیست و هفتم", "بیست و هشتم", "بیست و نهم", "سی‌ام", "سی و یکم"
    )

    private val EN_DAY_ORDINALS = arrayOf(
        "",
        "first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth", "tenth",
        "eleventh", "twelfth", "thirteenth", "fourteenth", "fifteenth", "sixteenth", "seventeenth", "eighteenth", "nineteenth", "twentieth",
        "twenty-first", "twenty-second", "twenty-third", "twenty-fourth", "twenty-fifth",
        "twenty-sixth", "twenty-seventh", "twenty-eighth", "twenty-ninth", "thirtieth", "thirty-first"
    )

    private val EN_ONES = arrayOf(
        "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine",
        "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"
    )

    private val EN_TENS = arrayOf(
        "", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"
    )

    private val PERSIAN_ARABIC_DIGITS = Regex("[۰-۹٠-٩]")
    private val URL_REGEX = Regex("https?://\\S+|www\\.\\S+", RegexOption.IGNORE_CASE)
    private val EMAIL_REGEX = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")

    // 4-digit year dates: 1404/09/12, 1404-09-12, 2026/12/03, 2026-12-03
    private val FULL_YEAR_DATE_REGEX = Regex("(?<!\\d)(1[34]\\d{2}|20\\d{2}|19\\d{2})[/\\-.](\\d{1,2})[/\\-.](\\d{1,2})(?!\\d)")
    // Day/Month/4-digit-Year dates: 12/09/1404 or 03/12/2026
    private val DMY_FULL_DATE_REGEX = Regex("(?<!\\d)(\\d{1,2})[/\\-.](\\d{1,2})[/\\-.](1[34]\\d{2}|20\\d{2}|19\\d{2})(?!\\d)")
    // Short 2-digit Jalali dates common in Iranian banking SMS: 04/09/12 or 03/11/25
    private val SHORT_JALALI_DATE_REGEX = Regex("(?<!\\d)(0\\d|1[0-5]|9\\d)/(\\d{1,2})/(\\d{1,2})(?!\\d)")
    // Short Month/Day date preceded by تاریخ / مورخ
    private val CONTEXT_MONTH_DAY_REGEX = Regex("(تاریخ|مورخ|روز)\\s+(\\d{1,2})/(\\d{1,2})(?!\\d)")

    // Times: HH:MM:SS or HH:MM with optional AM/PM or leading ساعت
    private val TIME_REGEX = Regex("(ساعت\\s+)?(?<!\\d)(\\d{1,2}):(\\d{2})(?::(\\d{2}))?(?!\\d)(\\s*(?:AM|PM|am|pm|ق\\.ظ|ب\\.ظ))?")

    // Masked or full bank card numbers: 6037-9918-****-1234 or 6037****1234
    private val MASKED_CARD_REGEX = Regex("(?<!\\d)(\\d{4})[-\\s]?[*xX#]{4,8}[-\\s]?(\\d{4})(?!\\d)")
    private val FULL_CARD_REGEX = Regex("(?<!\\d)(\\d{4})[-\\s](\\d{4})[-\\s](\\d{4})[-\\s](\\d{4})(?!\\d)")

    // Iranian mobile numbers: +989123456789, 00989123456789, 09123456789, 0912-345-6789
    private val IRAN_MOBILE_REGEX = Regex("(?:\\+98|0098|0)(9\\d{2})[-\\s]?(\\d{3})[-\\s]?(\\d{2})[-\\s]?(\\d{2})(?!\\d)")
    // Iranian landlines: 021-88776655 or 02188776655
    private val IRAN_LANDLINE_REGEX = Regex("(?<!\\d)(0[1-8]\\d)[-\\s]?(\\d{4})[-\\s]?(\\d{4})(?!\\d)")

    // Explicit OTP keyword + 4 to 8 digit code
    private val OTP_CONTEXT_REGEX = Regex(
        "(کد\\s*(?:تایید|ورود|فعال\\s*سازی|امنیتی|یکبار\\s*مصرف)?|رمز\\s*(?:پویا|دوم|یکبار\\s*مصرف|ورود)?|code|otp|pin)\\s*[:：\\-]?\\s*(\\d{4,8})(?!\\d)",
        RegexOption.IGNORE_CASE
    )

    // Percentage: 12.5% or %12.5 or ٪25
    private val PERCENT_TRAILING_REGEX = Regex("(?<!\\d)(\\d+(?:[.,/]\\d+)?)\\s*[%٪]")
    private val PERCENT_LEADING_REGEX = Regex("[%٪]\\s*(\\d+(?:[.,/]\\d+)?)(?!\\d)")

    // Comma-formatted large numbers: 1,250,000 or -250,000 or +50,000 (also Persian comma ٬)
    private val COMMA_NUMBER_REGEX = Regex("(?<!\\d)([+\\-])?(\\d{1,3}(?:[,٬]\\d{3})+)(?!\\d)")

    // Decimal numbers: 12.5 or 3.14
    private val DECIMAL_NUMBER_REGEX = Regex("(?<!\\d)([+\\-])?(\\d+)\\.(\\d{1,4})(?!\\d)")

    // Standalone 5-8 digit codes (likely OTP / tracking codes, not preceded by currency)
    private val STANDALONE_CODE_REGEX = Regex("(?<!\\d)(\\d{5,8})(?!\\d)")

    // Regular integers (1 to 15 digits) with optional +/- sign
    private val INTEGER_REGEX = Regex("(?<!\\d)([+\\-])?(\\d{1,15})(?!\\d)")

    private val CONVERSATIONAL_FA_REPLACEMENTS: List<Pair<Regex, String>> = listOf(
        Regex("(?<![\\p{L}])می‌باشد(?![\\p{L}])") to "هست",
        Regex("(?<![\\p{L}])می باشد(?![\\p{L}])") to "هست",
        Regex("(?<![\\p{L}])نمی‌باشد(?![\\p{L}])") to "نیست",
        Regex("(?<![\\p{L}])نمی باشد(?![\\p{L}])") to "نیست",
        Regex("(?<![\\p{L}])گردیده است(?![\\p{L}])") to "شده",
        Regex("(?<![\\p{L}])گردید(?![\\p{L}])") to "شد",
        Regex("(?<![\\p{L}])نموده است(?![\\p{L}])") to "کرده",
        Regex("(?<![\\p{L}])نمودید(?![\\p{L}])") to "کردید",
        Regex("(?<![\\p{L}])نمود(?![\\p{L}])") to "کرد",
        Regex("(?<![\\p{L}])می‌توانید(?![\\p{L}])") to "می‌تونید",
        Regex("(?<![\\p{L}])می توانید(?![\\p{L}])") to "می‌تونید",
        Regex("(?<![\\p{L}])می‌توانم(?![\\p{L}])") to "می‌تونم",
        Regex("(?<![\\p{L}])نمی‌توانید(?![\\p{L}])") to "نمی‌تونید",
        Regex("(?<![\\p{L}])می‌خواهم(?![\\p{L}])") to "می‌خوام",
        Regex("(?<![\\p{L}])می خواهم(?![\\p{L}])") to "می‌خوام",
        Regex("(?<![\\p{L}])می‌خواهید(?![\\p{L}])") to "می‌خواید",
        Regex("(?<![\\p{L}])می‌شود(?![\\p{L}])") to "می‌شه",
        Regex("(?<![\\p{L}])می شود(?![\\p{L}])") to "می‌شه",
        Regex("(?<![\\p{L}])نمی‌شود(?![\\p{L}])") to "نمی‌شه",
        Regex("(?<![\\p{L}])نمی شود(?![\\p{L}])") to "نمی‌شه",
        Regex("(?<![\\p{L}])می‌دانم(?![\\p{L}])") to "می‌دونم",
        Regex("(?<![\\p{L}])می‌دانید(?![\\p{L}])") to "می‌دونید",
        Regex("(?<![\\p{L}])می‌گویم(?![\\p{L}])") to "می‌گم",
        Regex("(?<![\\p{L}])می‌باشد(?![\\p{L}])") to "هست",
        Regex("(?<![\\p{L}])تومان(?![\\p{L}])") to "تومن",
        Regex("(?<![\\p{L}])لطفاً(?![\\p{L}])") to "لطفن",
        Regex("(?<![\\p{L}])لطفا(?![\\p{L}])") to "لطفن",
        Regex("(?<![\\p{L}])حتماً(?![\\p{L}])") to "حتمن",
        Regex("(?<![\\p{L}])حتما(?![\\p{L}])") to "حتمن",
        Regex("(?<![\\p{L}])واقعاً(?![\\p{L}])") to "واقعن",
        Regex("(?<![\\p{L}])واقعا(?![\\p{L}])") to "واقعن",
        Regex("(?<![\\p{L}])مثلاً(?![\\p{L}])") to "مثلن",
        Regex("(?<![\\p{L}])مورخ(?![\\p{L}])") to "در تاریخ",
        Regex("(?<![\\p{L}])با تشکر(?![\\p{L}])") to "ممنون",
        Regex("(?<![\\p{L}])تشکر می‌نمایم(?![\\p{L}])") to "ممنونم",
        Regex("(?<![\\p{L}])اینجانب(?![\\p{L}])") to "من",
        Regex("(?<![\\p{L}])آنها(?![\\p{L}])") to "اونا",
        Regex("(?<![\\p{L}])شما را(?![\\p{L}])") to "شما رو",
        Regex("(?<![\\p{L}])این را(?![\\p{L}])") to "اینو"
    )

    private val SMS_SHORTHAND_FA: List<Pair<Regex, String>> = listOf(
        Regex("ش\\.?\\s*حساب") to "شماره حساب",
        Regex("ش\\.?\\s*کارت") to "شماره کارت",
        Regex("ش\\.?\\s*پیگیری") to "شماره پیگیری",
        Regex("(?<![\\p{L}])مانده\\s*:") to "موجودی، ",
        Regex("(?<![\\p{L}])واریز\\s*:") to "واریز، ",
        Regex("(?<![\\p{L}])برداشت\\s*:") to "برداشت، ",
        Regex("(?<![\\p{L}])مبلغ\\s*:") to "مبلغ، ",
        Regex("(?<![\\p{L}])تاریخ\\s*:") to "تاریخ، ",
        Regex("(?<![\\p{L}])ساعت\\s*:") to "ساعت ",
        Regex("(?<![\\p{L}])حساب\\s*:") to "حساب، "
    )

    fun normalize(
        raw: String,
        locale: VoiceLocale,
        persona: TtsVoicePersona = TtsVoicePersona.CONVERSATIONAL,
        conversationalMode: Boolean = true
    ): String {
        val useConversational = conversationalMode && persona != TtsVoicePersona.FORMAL
        var s = cleanUnicode(raw)
        if (s.isBlank()) return ""

        // 1. Replace URLs and email addresses with natural spoken phrases
        val linkPhrase = if (locale == VoiceLocale.PERSIAN) " لینک اینترنتی " else " web link "
        val emailPhrase = if (locale == VoiceLocale.PERSIAN) " نشانی ایمیل " else " email address "
        s = URL_REGEX.replace(s, linkPhrase)
        s = EMAIL_REGEX.replace(s, emailPhrase)

        // 2. Expand common Persian SMS abbreviations before number/date parsing
        if (locale == VoiceLocale.PERSIAN) {
            for ((regex, replacement) in SMS_SHORTHAND_FA) {
                s = regex.replace(s, replacement)
            }
        }

        // 3. Dates (Full 4-digit year, DMY 4-digit year, short banking Jalali YY/MM/DD, context MM/DD)
        s = FULL_YEAR_DATE_REGEX.replace(s) { m ->
            val year = m.groupValues[1].toIntOrNull() ?: return@replace m.value
            val month = m.groupValues[2].toIntOrNull() ?: return@replace m.value
            val day = m.groupValues[3].toIntOrNull() ?: return@replace m.value
            formatDate(year, month, day, locale, useConversational) ?: m.value
        }
        s = DMY_FULL_DATE_REGEX.replace(s) { m ->
            val day = m.groupValues[1].toIntOrNull() ?: return@replace m.value
            val month = m.groupValues[2].toIntOrNull() ?: return@replace m.value
            val year = m.groupValues[3].toIntOrNull() ?: return@replace m.value
            formatDate(year, month, day, locale, useConversational) ?: m.value
        }
        if (locale == VoiceLocale.PERSIAN) {
            s = SHORT_JALALI_DATE_REGEX.replace(s) { m ->
                val yy = m.groupValues[1].toIntOrNull() ?: return@replace m.value
                val month = m.groupValues[2].toIntOrNull() ?: return@replace m.value
                val day = m.groupValues[3].toIntOrNull() ?: return@replace m.value
                val fullYear = if (yy <= 20) 1400 + yy else 1300 + yy
                formatDate(fullYear, month, day, VoiceLocale.PERSIAN, useConversational) ?: m.value
            }
            s = CONTEXT_MONTH_DAY_REGEX.replace(s) { m ->
                val prefix = m.groupValues[1]
                val month = m.groupValues[2].toIntOrNull() ?: return@replace m.value
                val day = m.groupValues[3].toIntOrNull() ?: return@replace m.value
                if (month in 1..12 && day in 1..31) {
                    "$prefix ${FA_DAY_ORDINALS[day]} ${PERSIAN_MONTHS[month]}"
                } else {
                    m.value
                }
            }
        }

        // 4. Clocks & Times (HH:MM and HH:MM:SS)
        s = TIME_REGEX.replace(s) { m ->
            val hasSaatPrefix = m.groupValues[1].isNotBlank()
            val hour = m.groupValues[2].toIntOrNull() ?: return@replace m.value
            val minute = m.groupValues[3].toIntOrNull() ?: return@replace m.value
            val second = m.groupValues[4].toIntOrNull()
            val meridiemHint = m.groupValues[5].trim()
            if (hour !in 0..23 || minute !in 0..59 || (second != null && second !in 0..59)) {
                return@replace m.value
            }
            formatTime(
                hour = hour,
                minute = minute,
                second = second,
                hasSaatPrefix = hasSaatPrefix,
                meridiemHint = meridiemHint,
                locale = locale,
                conversational = useConversational
            )
        }

        // 5. Masked and full bank card numbers
        s = MASKED_CARD_REGEX.replace(s) { m ->
            val first4 = spellDigits(m.groupValues[1], locale)
            val last4 = spellDigits(m.groupValues[2], locale)
            if (locale == VoiceLocale.PERSIAN) {
                "$first4، ستاره، $last4"
            } else {
                "$first4, masked, $last4"
            }
        }
        s = FULL_CARD_REGEX.replace(s) { m ->
            val groups = (1..4).map { spellDigits(m.groupValues[it], locale) }
            groups.joinToString(if (locale == VoiceLocale.PERSIAN) "، " else ", ")
        }

        // 6. Iranian mobile & landline phone numbers
        s = IRAN_MOBILE_REGEX.replace(s) { m ->
            val g1 = m.groupValues[1] // 912
            val g2 = m.groupValues[2] // 345
            val g3 = m.groupValues[3] // 67
            val g4 = m.groupValues[4] // 89
            if (locale == VoiceLocale.PERSIAN) {
                "صفر ${numberToPersianWords(g1.toLong())}، ${speakPhoneGroupFa(g2)}، ${speakPhoneGroupFa(g3)}، ${speakPhoneGroupFa(g4)}"
            } else {
                "0$g1, $g2, $g3, $g4"
            }
        }
        s = IRAN_LANDLINE_REGEX.replace(s) { m ->
            val area = m.groupValues[1]
            val p1 = m.groupValues[2]
            val p2 = m.groupValues[3]
            if (locale == VoiceLocale.PERSIAN) {
                "صفر ${numberToPersianWords(area.drop(1).toLong())}، ${speakPhoneGroupFa(p1.substring(0, 2))}، ${speakPhoneGroupFa(p1.substring(2, 4))}، ${speakPhoneGroupFa(p2.substring(0, 2))}، ${speakPhoneGroupFa(p2.substring(2, 4))}"
            } else {
                "$area, $p1, $p2"
            }
        }

        // 7. Explicit OTP / verification codes with keyword context
        s = OTP_CONTEXT_REGEX.replace(s) { m ->
            val label = m.groupValues[1]
            val code = m.groupValues[2]
            val spoken = spellDigits(code, locale)
            if (locale == VoiceLocale.PERSIAN) "$label، $spoken" else "$label, $spoken"
        }

        // 8. Percentages (e.g., 12.5% or ٪25)
        s = PERCENT_TRAILING_REGEX.replace(s) { m ->
            formatPercentage(m.groupValues[1], locale)
        }
        s = PERCENT_LEADING_REGEX.replace(s) { m ->
            formatPercentage(m.groupValues[1], locale)
        }

        // 9. Comma-formatted banking amounts & large numbers (1,250,000)
        s = COMMA_NUMBER_REGEX.replace(s) { m ->
            val sign = m.groupValues[1]
            val digits = m.groupValues[2].replace(",", "").replace("٬", "")
            val value = digits.toLongOrNull() ?: return@replace m.value
            if (locale == VoiceLocale.PERSIAN) {
                "${signPrefixFa(sign)}${numberToPersianWords(value)}"
            } else {
                "${signPrefixEn(sign)}$digits"
            }
        }

        // 10. Decimal numbers (e.g., 3.14 -> سه ممیز چهارده)
        s = DECIMAL_NUMBER_REGEX.replace(s) { m ->
            val sign = m.groupValues[1]
            val intPart = m.groupValues[2].toLongOrNull() ?: return@replace m.value
            val fracRaw = m.groupValues[3]
            if (locale == VoiceLocale.PERSIAN) {
                val fracWord = if (fracRaw.startsWith("0")) {
                    spellDigits(fracRaw, VoiceLocale.PERSIAN)
                } else {
                    numberToPersianWords(fracRaw.toLong())
                }
                "${signPrefixFa(sign)}${numberToPersianWords(intPart)} ممیز $fracWord"
            } else {
                "${signPrefixEn(sign)}$intPart point ${fracRaw.toCharArray().joinToString(" ")}"
            }
        }

        // 11. Standalone 5-8 digit codes (OTP or tracking IDs) when not followed by currency
        s = STANDALONE_CODE_REGEX.replace(s) { m ->
            val endIndex = m.range.last + 1
            val trailing = s.substring(endIndex, (endIndex + 12).coerceAtMost(s.length))
            val isCurrencyAmount = trailing.contains("تومان") || trailing.contains("تومن") ||
                trailing.contains("ریال") || trailing.contains("دلار") || trailing.contains("یورو")
            if (isCurrencyAmount) {
                val v = m.groupValues[1].toLongOrNull() ?: return@replace m.value
                if (locale == VoiceLocale.PERSIAN) numberToPersianWords(v) else m.value
            } else {
                spellDigits(m.groupValues[1], locale)
            }
        }

        // 12. Remaining integers -> fluent Persian cardinal words
        if (locale == VoiceLocale.PERSIAN) {
            s = INTEGER_REGEX.replace(s) { m ->
                val sign = m.groupValues[1]
                val digits = m.groupValues[2]
                val value = digits.toLongOrNull() ?: return@replace m.value
                if (digits.length > 1 && digits.startsWith("0")) {
                    spellDigits(digits, VoiceLocale.PERSIAN)
                } else {
                    "${signPrefixFa(sign)}${numberToPersianWords(value)}"
                }
            }
        }

        // 13. Conversational Persian wording & natural speech rhythm
        if (locale == VoiceLocale.PERSIAN && useConversational) {
            for ((regex, replacement) in CONVERSATIONAL_FA_REPLACEMENTS) {
                s = regex.replace(s, replacement)
            }
        }

        // 14. Natural breathing punctuation so VITS pauses softly at clause boundaries
        s = applyProsodyPunctuation(s, locale, persona)

        return s.replace(Regex("\\s+"), " ").trim()
    }

    private fun cleanUnicode(raw: String): String {
        var s = raw
            .replace('\u064A', '\u06CC') // Arabic Yeh -> Persian Yeh
            .replace('\u0643', '\u06A9') // Arabic Kaf -> Persian Kaf
            .replace('\u0629', '\u0647') // Teh Marbuta -> Heh
            .replace('\u06C0', '\u0647') // Heh with Yeh above -> Heh
            .replace('\u200E', ' ')      // LRM
            .replace('\u200F', ' ')      // RLM
            .replace('\u202A', ' ')
            .replace('\u202B', ' ')
            .replace('\u202C', ' ')
            .replace('\r', '\n')
            .replace(Regex("\\n+"), "، ")
            .replace("•", "، ")
            .replace("|", "، ")
            .replace(Regex("[_=~]{2,}"), " ")
            .replace(Regex("\\*{2,}"), " ")
            .replace(Regex("!{2,}"), "!")
            .replace(Regex("\\?{2,}"), "?")
            .replace(Regex("؟{2,}"), "؟")
            .replace(Regex("\\.{3,}"), "، ")

        s = PERSIAN_ARABIC_DIGITS.replace(s) { match ->
            val ch = match.value[0]
            when (ch) {
                in '۰'..'۹' -> ('0' + (ch - '۰')).toString()
                in '٠'..'٩' -> ('0' + (ch - '٠')).toString()
                else -> match.value
            }
        }
        return s
    }

    private fun formatDate(
        year: Int,
        month: Int,
        day: Int,
        locale: VoiceLocale,
        conversational: Boolean
    ): String? {
        if (month !in 1..12 || day !in 1..31) return null
        val isJalali = year in 1300..1499
        return if (locale == VoiceLocale.PERSIAN) {
            val dayWord = FA_DAY_ORDINALS[day]
            val monthWord = if (isJalali) PERSIAN_MONTHS[month] else GREGORIAN_MONTHS_FA[month]
            val yearWord = numberToPersianWords(year.toLong())
            if (isJalali && conversational) {
                "$dayWord $monthWord $yearWord"
            } else if (isJalali) {
                "$dayWord $monthWord ماهِ $yearWord"
            } else {
                "$dayWord $monthWord $yearWord"
            }
        } else {
            val monthWord = if (isJalali) {
                when (month) {
                    1 -> "Farvardin"
                    2 -> "Ordibehesht"
                    3 -> "Khordad"
                    4 -> "Tir"
                    5 -> "Mordad"
                    6 -> "Shahrivar"
                    7 -> "Mehr"
                    8 -> "Aban"
                    9 -> "Azar"
                    10 -> "Dey"
                    11 -> "Bahman"
                    else -> "Esfand"
                }
            } else {
                GREGORIAN_MONTHS_EN[month]
            }
            val dayWord = EN_DAY_ORDINALS[day]
            "$monthWord $dayWord, ${formatEnglishYear(year)}"
        }
    }

    private fun formatTime(
        hour: Int,
        minute: Int,
        second: Int?,
        hasSaatPrefix: Boolean,
        meridiemHint: String,
        locale: VoiceLocale,
        conversational: Boolean
    ): String {
        if (locale == VoiceLocale.ENGLISH) {
            val isPm = when {
                meridiemHint.equals("PM", ignoreCase = true) -> true
                meridiemHint.equals("AM", ignoreCase = true) -> false
                else -> hour >= 12
            }
            val h12 = when {
                hour == 0 -> 12
                hour > 12 -> hour - 12
                else -> hour
            }
            if (conversational) {
                if (hour == 12 && minute == 0 && second == null) return "twelve noon"
                if (hour == 0 && minute == 0 && second == null) return "midnight"
                val suffix = if (isPm) "PM" else "AM"
                val minText = when {
                    minute == 0 -> "o'clock"
                    minute < 10 -> "oh ${numberToEnglishSmall(minute)}"
                    else -> numberToEnglishSmall(minute)
                }
                val secText = if (second != null && second > 0) " and ${numberToEnglishSmall(second)} seconds" else ""
                return "${numberToEnglishSmall(h12)} $minText$secText $suffix"
            } else {
                val minText = if (minute == 0) "hundred hours" else numberToEnglishSmall(minute)
                val secText = if (second != null && second > 0) " and ${numberToEnglishSmall(second)} seconds" else ""
                return "${numberToEnglishSmall(hour)} $minText$secText"
            }
        }

        // Persian clock reading
        val prefix = if (hasSaatPrefix) "ساعت " else "ساعت "
        val secPart = if (second != null && second > 0) {
            " و ${numberToPersianWords(second.toLong())} ثانیه"
        } else {
            ""
        }

        if (!conversational) {
            val hWord = numberToPersianWords(hour.toLong())
            val mPart = if (minute == 0) "" else " و ${numberToPersianWords(minute.toLong())} دقیقه"
            return "$prefix$hWord$mPart$secPart"
        }

        // Conversational natural Iranian clock reading
        val adjustedHour = when {
            meridiemHint.equals("PM", ignoreCase = true) || meridiemHint == "ب.ظ" ->
                if (hour in 1..11) hour + 12 else hour
            meridiemHint.equals("AM", ignoreCase = true) || meridiemHint == "ق.ظ" ->
                if (hour == 12) 0 else hour
            else -> hour
        }

        val period = when (adjustedHour) {
            0 -> if (minute == 0) "شب" else "بامداد"
            in 1..4 -> "بامداد"
            in 5..11 -> "صبح"
            12 -> "ظهر"
            in 13..16 -> "بعدازظهر"
            in 17..19 -> "عصر"
            else -> "شب"
        }

        val h12 = when {
            adjustedHour == 0 -> 12
            adjustedHour > 12 -> adjustedHour - 12
            else -> adjustedHour
        }
        val nextH12 = if (h12 == 12) 1 else h12 + 1
        val hWord = numberToPersianWords(h12.toLong())

        val body = when {
            minute == 0 -> "$hWord $period"
            minute == 15 && second == null -> "$hWord و ربع $period"
            minute == 30 && second == null -> "$hWord و نیم $period"
            minute == 45 && second == null -> "یک ربع به ${numberToPersianWords(nextH12.toLong())} $period"
            else -> "$hWord و ${numberToPersianWords(minute.toLong())} دقیقه$secPart $period"
        }
        return "$prefix$body"
    }

    private fun formatPercentage(rawNum: String, locale: VoiceLocale): String {
        val clean = rawNum.replace(',', '.').replace('/', '.')
        val parts = clean.split('.')
        val intVal = parts.firstOrNull()?.toLongOrNull() ?: return rawNum
        return if (locale == VoiceLocale.PERSIAN) {
            if (parts.size == 2 && parts[1].isNotEmpty()) {
                val fracWord = if (parts[1].startsWith("0")) {
                    spellDigits(parts[1], VoiceLocale.PERSIAN)
                } else {
                    numberToPersianWords(parts[1].toLongOrNull() ?: 0L)
                }
                "${numberToPersianWords(intVal)} ممیز $fracWord درصد"
            } else {
                "${numberToPersianWords(intVal)} درصد"
            }
        } else {
            "$clean percent"
        }
    }

    private fun speakPhoneGroupFa(group: String): String {
        if (group.length == 2 && group.startsWith("0")) {
            return "صفر ${FA_DIGIT_WORDS[group[1] - '0']}"
        }
        if (group.length == 3 && group.startsWith("0")) {
            return "صفر ${speakPhoneGroupFa(group.substring(1))}"
        }
        val num = group.toLongOrNull() ?: return spellDigits(group, VoiceLocale.PERSIAN)
        return numberToPersianWords(num)
    }

    private fun spellDigits(digits: String, locale: VoiceLocale): String {
        return if (locale == VoiceLocale.PERSIAN) {
            digits.mapNotNull { ch ->
                if (ch in '0'..'9') FA_DIGIT_WORDS[ch - '0'] else null
            }.joinToString("، ")
        } else {
            digits.toCharArray().joinToString(", ")
        }
    }

    private fun signPrefixFa(sign: String): String = when (sign) {
        "-" -> "منفی "
        "+" -> "مثبت "
        else -> ""
    }

    private fun signPrefixEn(sign: String): String = when (sign) {
        "-" -> "minus "
        "+" -> "plus "
        else -> ""
    }

    private fun applyProsodyPunctuation(
        input: String,
        locale: VoiceLocale,
        persona: TtsVoicePersona
    ): String {
        var s = input
        if (locale == VoiceLocale.PERSIAN) {
            // Soften colons and dashes into gentle natural comma pauses
            s = s.replace(":", "، ")
                .replace("؛", "، ")
                .replace(" - ", "، ")
                .replace(" — ", "، ")
                .replace(Regex("^(سلام|درود|عزیزم|دوست عزیز)\\s+"), "$1، ")
                .replace(Regex("(،\\s*){2,}"), "، ")

            if (persona == TtsVoicePersona.CALM) {
                s = s.replace(" ولی ", "، ولی ")
                    .replace(" اما ", "، اما ")
                    .replace(" چون ", "، چون ")
            }
        } else {
            s = s.replace(":", ", ")
                .replace(" - ", ", ")
                .replace(Regex("(,\\s*){2,}"), ", ")
        }
        return s
    }

    /**
     * Exact cardinal integer to fluent Persian words (supports 0 up to 999 trillion).
     */
    fun numberToPersianWords(number: Long): String {
        if (number == 0L) return "صفر"
        if (number < 0L) return "منفی ${numberToPersianWords(-number)}"

        val parts = mutableListOf<String>()
        var remaining = number
        var scaleIndex = 0

        while (remaining > 0L && scaleIndex < FA_SCALES.size) {
            val chunk = (remaining % 1000L).toInt()
            if (chunk > 0) {
                val chunkWords = threeDigitsToPersian(chunk)
                val scale = FA_SCALES[scaleIndex]
                val combined = when {
                    scale.isEmpty() -> chunkWords
                    scaleIndex == 1 && chunk == 1 -> "هزار"
                    else -> "$chunkWords $scale"
                }
                parts.add(0, combined)
            }
            remaining /= 1000L
            scaleIndex++
        }
        return parts.joinToString(" و ")
    }

    private fun threeDigitsToPersian(n: Int): String {
        val h = n / 100
        val rem = n % 100
        val segments = mutableListOf<String>()
        if (h > 0) segments.add(FA_HUNDREDS[h])
        when {
            rem in 1..9 -> segments.add(FA_ONES[rem])
            rem in 10..19 -> segments.add(FA_TEENS[rem - 10])
            rem >= 20 -> {
                val t = rem / 10
                val o = rem % 10
                if (o == 0) {
                    segments.add(FA_TENS[t])
                } else {
                    segments.add("${FA_TENS[t]} و ${FA_ONES[o]}")
                }
            }
        }
        return segments.joinToString(" و ")
    }

    private fun numberToEnglishSmall(n: Int): String {
        if (n < 0) return n.toString()
        if (n < 20) return EN_ONES[n]
        if (n < 100) {
            val t = n / 10
            val o = n % 10
            return if (o == 0) EN_TENS[t] else "${EN_TENS[t]} ${EN_ONES[o]}"
        }
        return n.toString()
    }

    private fun formatEnglishYear(year: Int): String {
        if (year in 2000..2009) return "two thousand ${if (year == 2000) "" else numberToEnglishSmall(year - 2000)}".trim()
        if (year in 2010..2099) return "twenty ${numberToEnglishSmall(year - 2000)}"
        if (year in 1900..1999) {
            val lastTwo = year - 1900
            return if (lastTwo < 10) "nineteen oh ${numberToEnglishSmall(lastTwo)}"
            else "nineteen ${numberToEnglishSmall(lastTwo)}"
        }
        return year.toString()
    }
}
