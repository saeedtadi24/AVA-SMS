package com.example.util

import java.util.Locale

object PhoneNumberUtilsExt {

    fun normalize(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val trimmed = toEnglishDigits(raw.trim())
        val hasLetters = trimmed.any { it.isLetter() }
        if (hasLetters) {
            return trimmed.lowercase(Locale.US)
        }
        val cleaned = buildString {
            trimmed.forEachIndexed { index, ch ->
                if (ch.isDigit() || (index == 0 && ch == '+')) {
                    append(ch)
                }
            }
        }
        return when {
            cleaned.startsWith("+98") && cleaned.length >= 12 -> "0" + cleaned.removePrefix("+98")
            cleaned.startsWith("0098") && cleaned.length >= 13 -> "0" + cleaned.removePrefix("0098")
            cleaned.startsWith("98") && cleaned.length == 12 -> "0" + cleaned.removePrefix("98")
            else -> cleaned
        }
    }

    fun matchKey(raw: String?): String {
        val norm = normalize(raw)
        if (norm.any { it.isLetter() }) return norm
        return if (norm.length > 10) norm.takeLast(10) else norm
    }

    /**
     * Sanitizes a recipient phone number for SmsManager:
     * converts Persian/Arabic digits to ASCII, removes invisible RTL/LTR bidi marks,
     * and strips formatting spaces/dashes/parentheses while preserving leading '+'.
     */
    fun sanitizeForSmsSend(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val withoutBidi = raw.filterNot { ch ->
            ch == '\u200E' || ch == '\u200F' ||
                ch in '\u202A'..'\u202E' ||
                ch in '\u2066'..'\u2069' ||
                ch == '\uFEFF'
        }
        val ascii = toEnglishDigits(withoutBidi.trim())
        if (ascii.any { it.isLetter() }) {
            return ascii
        }
        return buildString {
            ascii.forEachIndexed { idx, ch ->
                when {
                    ch in '0'..'9' -> append(ch)
                    ch == '+' && isEmpty() -> append(ch)
                    ch == '*' || ch == '#' -> append(ch)
                    idx == 0 && ch == '+' -> append(ch)
                }
            }
        }
    }

    fun isSendableSmsAddress(sanitized: String): Boolean {
        if (sanitized.isBlank()) return false
        if (sanitized.any { it.isLetter() }) return false
        return sanitized.any { it in '0'..'9' }
    }

    fun toEnglishDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (c in input) {
            when (c) {
                in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (c.code - '\u06F0'.code)).toChar())
                in '\u0660'..'\u0669' -> sb.append(('0'.code + (c.code - '\u0660'.code)).toChar())
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    fun toPersianDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (c in input) {
            if (c in '0'..'9') {
                sb.append(('\u06F0'.code + (c.code - '0'.code)).toChar())
            } else {
                sb.append(c)
            }
        }
        return sb.toString()
    }

    fun localizeDigits(input: String, isPersian: Boolean): String {
        return if (isPersian) toPersianDigits(input) else toEnglishDigits(input)
    }

    fun avatarInitials(displayName: String, address: String): String {
        val cleaned = displayName.trim()
        if (cleaned.isNotEmpty() && cleaned.any { it.isLetter() }) {
            val parts = cleaned.split(Regex("\\s+")).filter { it.isNotBlank() }
            return if (parts.size >= 2) {
                val c1 = parts[0].firstOrNull()?.toString().orEmpty()
                val c2 = parts[1].firstOrNull()?.toString().orEmpty()
                (c1 + c2).uppercase().ifBlank { cleaned.take(2).uppercase() }
            } else {
                cleaned.take(2).uppercase()
            }
        }
        val digits = toEnglishDigits(address).filter { it.isDigit() }
        return if (digits.length >= 2) digits.takeLast(2) else "#"
    }
}
