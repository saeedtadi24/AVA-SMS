package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class JalaliDate(val year: Int, val month: Int, val day: Int)

object JalaliCalendar {

    val persianMonthNames: List<String> = listOf(
        "فروردین", "اردیبهشت", "خرداد",
        "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر",
        "دی", "بهمن", "اسفند"
    )

    val weekdayShortLabelsFa: List<String> = listOf(
        "ش", "ی", "د", "س", "چ", "پ", "ج"
    )

    private val persianMonths = persianMonthNames.toTypedArray()

    private val persianWeekdays = arrayOf(
        "یکشنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنجشنبه", "جمعه", "شنبه"
    )

    fun isJalaliLeapYear(jy: Int): Boolean {
        // Exact astronomical-aligned 33-year Birashk cycle accurate across 1300–1500+ SH
        val breaks = intArrayOf(
            -61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181,
            1210, 1635, 2060, 2097, 2192, 2262, 2324, 2394, 2456, 3178
        )
        var jp = breaks[0]
        var jump = 0
        for (i in 1 until breaks.size) {
            val jm = breaks[i]
            jump = jm - jp
            if (jy < jm) break
            jp = jm
        }
        var n = jy - jp
        if (jump - n < 6) {
            n = n - jump + ((jump + 4) / 33) * 33
        }
        var leapJ = (((n + 1) % 33) - 1) % 4
        if (leapJ == -1) leapJ = 4
        return leapJ == 0
    }

    fun daysInJalaliMonth(jy: Int, jm: Int): Int {
        return when (jm) {
            in 1..6 -> 31
            in 7..11 -> 30
            12 -> if (isJalaliLeapYear(jy)) 30 else 29
            else -> 30
        }
    }

    fun jalaliToGregorian(jy: Int, jm: Int, jd: Int): Triple<Int, Int, Int> {
        var jYear = jy + 1595
        var days = -355668 + (365 * jYear) + ((jYear / 33) * 8) +
            (((jYear % 33) + 3) / 4) + jd +
            (if (jm < 7) (jm - 1) * 31 else ((jm - 7) * 30) + 186)
        var gy = 400 * (days / 146097)
        days %= 146097
        if (days > 36524) {
            gy += 100 * (--days / 36524)
            days %= 36524
            if (days >= 365) days++
        }
        gy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            gy += (days - 1) / 365
            days = (days - 1) % 365
        }
        var gd = days + 1
        val salA = intArrayOf(
            0, 31,
            if ((gy % 4 == 0 && gy % 100 != 0) || (gy % 400 == 0)) 29 else 28,
            31, 30, 31, 30, 31, 31, 30, 31, 30, 31
        )
        var gm = 0
        while (gm < 13 && gd > salA[gm]) {
            gd -= salA[gm]
            gm++
        }
        return Triple(gy, gm, gd)
    }

    fun jalaliToMillis(jy: Int, jm: Int, jd: Int, hour: Int = 9, minute: Int = 0): Long {
        val (gy, gm, gd) = jalaliToGregorian(jy, jm, jd)
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, gy)
            set(Calendar.MONTH, gm - 1)
            set(Calendar.DAY_OF_MONTH, gd)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /** Returns 0 for Saturday, 1 for Sunday, ..., 6 for Friday. */
    fun getWeekdayIndexSaturdayFirst(jy: Int, jm: Int, jd: Int): Int {
        val (gy, gm, gd) = jalaliToGregorian(jy, jm, jd)
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, gy)
            set(Calendar.MONTH, gm - 1)
            set(Calendar.DAY_OF_MONTH, gd)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        // Calendar: SUN=1, MON=2, TUE=3, WED=4, THU=5, FRI=6, SAT=7
        return cal.get(Calendar.DAY_OF_WEEK) % 7
    }

    fun gregorianToJalali(gy: Int, gm: Int, gd: Int): JalaliDate {
        val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) +
            ((gy2 + 399) / 400) + gd + gdm[gm - 1]
        var jy = -1595 + (33 * (days / 12053))
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm: Int
        val jd: Int
        if (days < 186) {
            jm = 1 + (days / 31)
            jd = 1 + (days % 31)
        } else {
            jm = 7 + ((days - 186) / 30)
            jd = 1 + ((days - 186) % 30)
        }
        return JalaliDate(jy, jm, jd)
    }

    fun toJalali(millis: Long): JalaliDate {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return gregorianToJalali(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun formatTime(millis: Long, isPersian: Boolean): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val formatted = String.format(Locale.US, "%02d:%02d", hour, minute)
        return PhoneNumberUtilsExt.localizeDigits(formatted, isPersian)
    }

    fun formatConversationTime(millis: Long, isPersian: Boolean): String {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = millis }
        val sameYear = now.get(Calendar.YEAR) == target.get(Calendar.YEAR)
        val dayDiff = daysBetween(target, now)

        return when {
            dayDiff == 0 -> formatTime(millis, isPersian)
            dayDiff == 1 -> if (isPersian) "دیروز" else "Yesterday"
            dayDiff in 2..6 -> {
                if (isPersian) {
                    persianWeekdays[(target.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
                } else {
                    SimpleDateFormat("EEE", Locale.ENGLISH).format(Date(millis))
                }
            }
            sameYear -> {
                if (isPersian) {
                    val j = toJalali(millis)
                    PhoneNumberUtilsExt.toPersianDigits("${j.day} ${persianMonths[j.month - 1]}")
                } else {
                    SimpleDateFormat("MMM d", Locale.ENGLISH).format(Date(millis))
                }
            }
            else -> {
                if (isPersian) {
                    val j = toJalali(millis)
                    PhoneNumberUtilsExt.toPersianDigits(
                        String.format(Locale.US, "%04d/%02d/%02d", j.year, j.month, j.day)
                    )
                } else {
                    SimpleDateFormat("yyyy/MM/dd", Locale.ENGLISH).format(Date(millis))
                }
            }
        }
    }

    fun formatDateHeader(millis: Long, isPersian: Boolean): String {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = millis }
        val dayDiff = daysBetween(target, now)

        return when (dayDiff) {
            0 -> if (isPersian) "امروز" else "Today"
            1 -> if (isPersian) "دیروز" else "Yesterday"
            else -> {
                if (isPersian) {
                    val j = toJalali(millis)
                    val weekday = persianWeekdays[(target.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
                    PhoneNumberUtilsExt.toPersianDigits(
                        "$weekday، ${j.day} ${persianMonths[j.month - 1]} ${j.year}"
                    )
                } else {
                    SimpleDateFormat("EEEE, MMM d, yyyy", Locale.ENGLISH).format(Date(millis))
                }
            }
        }
    }

    fun formatFullDateTime(millis: Long, isPersian: Boolean): String {
        val time = formatTime(millis, isPersian)
        return if (isPersian) {
            val j = toJalali(millis)
            PhoneNumberUtilsExt.toPersianDigits("${j.day} ${persianMonths[j.month - 1]} ${j.year} • $time")
        } else {
            val date = SimpleDateFormat("MMM d, yyyy", Locale.ENGLISH).format(Date(millis))
            "$date • $time"
        }
    }

    fun formatShortDate(millis: Long, isPersian: Boolean): String {
        return if (isPersian) {
            val j = toJalali(millis)
            PhoneNumberUtilsExt.toPersianDigits(
                String.format(Locale.US, "%04d/%02d/%02d", j.year, j.month, j.day)
            )
        } else {
            SimpleDateFormat("yyyy/MM/dd", Locale.ENGLISH).format(Date(millis))
        }
    }

    fun formatMonthLabel(year: Int, month: Int, isPersian: Boolean): String {
        val idx = (month - 1).coerceIn(0, 11)
        return if (isPersian) {
            persianMonths[idx]
        } else {
            val enMonths = arrayOf(
                "Far", "Ord", "Kho", "Tir", "Mor", "Sha",
                "Meh", "Aba", "Aza", "Dey", "Bah", "Esf"
            )
            enMonths[idx]
        }
    }

    fun isSameDay(firstMillis: Long, secondMillis: Long): Boolean {
        val c1 = Calendar.getInstance().apply { timeInMillis = firstMillis }
        val c2 = Calendar.getInstance().apply { timeInMillis = secondMillis }
        return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
            c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
    }

    private fun daysBetween(start: Calendar, end: Calendar): Int {
        val s = (start.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val e = (end.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diffMillis = e.timeInMillis - s.timeInMillis
        return (diffMillis / (24L * 60L * 60L * 1000L)).toInt()
    }
}
