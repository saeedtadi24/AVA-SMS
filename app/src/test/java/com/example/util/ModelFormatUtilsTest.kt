package com.example.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelFormatUtilsTest {

    private val mb = 1024L * 1024L

    @Test
    fun formatDownloadProgress_persian_usesAzAndPersianUnitsAndDigits() {
        val result = ModelFormatUtils.formatDownloadProgress(
            bytesRead = 25 * mb,
            totalBytes = 100 * mb,
            percent = 25,
            isPersian = true
        )
        assertEquals("۲۵ مگابایت از ۱۰۰ مگابایت (۲۵%)", result)
        assertFalse(result.contains("MB"))
        assertFalse(result.contains("/"))
    }

    @Test
    fun formatDownloadProgress_persian_clampsTotalWhenReadExceedsTotal() {
        val result = ModelFormatUtils.formatDownloadProgress(
            bytesRead = 120 * mb,
            totalBytes = 100 * mb,
            percent = 100,
            isPersian = true
        )
        assertEquals("۱۲۰ مگابایت از ۱۲۰ مگابایت (۱۰۰%)", result)
    }

    @Test
    fun formatDownloadProgress_persian_formatsGigabytes() {
        val result = ModelFormatUtils.formatDownloadProgress(
            bytesRead = 1024 * mb,
            totalBytes = 2048 * mb,
            percent = 50,
            isPersian = true
        )
        assertEquals("۱.۰ گیگابایت از ۲.۰ گیگابایت (۵۰%)", result)
        assertTrue(result.contains("گیگابایت"))
    }

    @Test
    fun formatDownloadProgress_english_usesSlashAndLatinUnits() {
        val result = ModelFormatUtils.formatDownloadProgress(
            bytesRead = 25 * mb,
            totalBytes = 100 * mb,
            percent = 25,
            isPersian = false
        )
        assertEquals("25 MB / 100 MB (25%)", result)
    }

    @Test
    fun formatDownloadProgress_english_clampsTotalWhenReadExceedsTotal() {
        val result = ModelFormatUtils.formatDownloadProgress(
            bytesRead = 150 * mb,
            totalBytes = 100 * mb,
            percent = 120,
            isPersian = false
        )
        assertEquals("150 MB / 150 MB (100%)", result)
    }

    @Test
    fun formatModelSizeMb_localizesPersianAndEnglish() {
        assertEquals("۴۷ مگابایت", ModelFormatUtils.formatModelSizeMb(47, isPersian = true))
        assertEquals("۱.۳ گیگابایت", ModelFormatUtils.formatModelSizeMb(1300, isPersian = true))
        assertEquals("47 MB", ModelFormatUtils.formatModelSizeMb(47, isPersian = false))
        assertEquals("1.3 GB", ModelFormatUtils.formatModelSizeMb(1300, isPersian = false))
    }

    @Test
    fun phoneNumberMatchKey_matchesIranianFormatsIdentically() {
        val expectedKey = "9123456789"
        val variants = listOf(
            "09123456789",
            "+989123456789",
            "+98 912 345 6789",
            "0098-912-345-6789",
            "989123456789",
            "۰۹۱۲ ۳۴۵ ۶۷۸۹"
        )
        variants.forEach { variant ->
            assertEquals("Failed normalize for $variant", "09123456789", PhoneNumberUtilsExt.normalize(variant))
            assertEquals("Failed matchKey for $variant", expectedKey, PhoneNumberUtilsExt.matchKey(variant))
        }
    }
}
