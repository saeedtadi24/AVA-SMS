package com.example.util

import java.util.Locale

/**
 * Shared RTL/BiDi-safe size and download progress formatting helpers.
 * Avoids mixed Latin units + slash reordering inside Persian RTL text.
 */
object ModelFormatUtils {

    fun formatBytes(bytes: Long, isPersian: Boolean): String {
        val safeBytes = bytes.coerceAtLeast(0L)
        val mb = safeBytes / (1024.0 * 1024.0)
        val raw = if (isPersian) {
            when {
                mb >= 1024.0 -> "${String.format(Locale.US, "%.1f", mb / 1024.0)} گیگابایت"
                mb >= 10.0 -> "${String.format(Locale.US, "%.0f", mb)} مگابایت"
                mb >= 0.1 -> "${String.format(Locale.US, "%.1f", mb)} مگابایت"
                else -> "0 مگابایت"
            }
        } else {
            when {
                mb >= 1024.0 -> String.format(Locale.US, "%.1f GB", mb / 1024.0)
                mb >= 10.0 -> String.format(Locale.US, "%.0f MB", mb)
                mb >= 0.1 -> String.format(Locale.US, "%.1f MB", mb)
                else -> "0 MB"
            }
        }
        return PhoneNumberUtilsExt.localizeDigits(raw, isPersian)
    }

    fun formatModelSizeMb(sizeMb: Int, isPersian: Boolean): String {
        val safeMb = sizeMb.coerceAtLeast(0)
        val raw = if (isPersian) {
            if (safeMb >= 1000) {
                "${String.format(Locale.US, "%.1f", safeMb / 1000.0)} گیگابایت"
            } else {
                "$safeMb مگابایت"
            }
        } else {
            if (safeMb >= 1000) {
                String.format(Locale.US, "%.1f GB", safeMb / 1000.0)
            } else {
                "$safeMb MB"
            }
        }
        return PhoneNumberUtilsExt.localizeDigits(raw, isPersian)
    }

    fun formatPercent(percent: Int, isPersian: Boolean): String {
        val clamped = percent.coerceIn(0, 100)
        return PhoneNumberUtilsExt.localizeDigits("$clamped%", isPersian)
    }

    /**
     * Formats downloaded vs total bytes cleanly for both Persian RTL and English LTR.
     * Always clamps total >= read so inconsistent Content-Length never displays inverted ratios.
     */
    fun formatDownloadProgress(
        bytesRead: Long,
        totalBytes: Long,
        percent: Int,
        isPersian: Boolean
    ): String {
        val safeRead = bytesRead.coerceAtLeast(0L)
        val safeTotal = maxOf(totalBytes, safeRead, 1L)
        val readText = formatBytes(safeRead, isPersian)
        val totalText = formatBytes(safeTotal, isPersian)
        val pctText = formatPercent(percent, isPersian)
        return if (isPersian) {
            "$readText از $totalText ($pctText)"
        } else {
            "$readText / $totalText ($pctText)"
        }
    }
}
