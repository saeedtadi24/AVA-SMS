package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.util.JalaliCalendar
import com.example.util.JalaliDate
import com.example.util.PhoneNumberUtilsExt

/**
 * Material 3 RTL Solar Hijri (Jalali / شمسی) calendar date picker dialog.
 * Supports month navigation, quick Today jump, year selector grid, and disabling past dates.
 */
@Composable
fun JalaliDatePickerDialog(
    initialMillis: Long,
    onDateSelected: (JalaliDate) -> Unit,
    onDismiss: () -> Unit,
    disablePastDates: Boolean = true
) {
    val todayJalali = remember { JalaliCalendar.toJalali(System.currentTimeMillis()) }
    val initialJalali = remember(initialMillis) { JalaliCalendar.toJalali(initialMillis) }

    var selectedDate by remember(initialMillis) { mutableStateOf(initialJalali) }
    var displayYear by remember(initialMillis) { mutableIntStateOf(initialJalali.year) }
    var displayMonth by remember(initialMillis) { mutableIntStateOf(initialJalali.month) }
    var showYearPicker by remember { mutableStateOf(false) }

    val todayKey = remember(todayJalali) {
        todayJalali.year * 10_000 + todayJalali.month * 100 + todayJalali.day
    }
    val selectedMonthDays = remember(displayYear, displayMonth) {
        JalaliCalendar.daysInJalaliMonth(displayYear, displayMonth)
    }
    val firstDayOffset = remember(displayYear, displayMonth) {
        JalaliCalendar.getWeekdayIndexSaturdayFirst(displayYear, displayMonth, 1)
    }
    val totalCells = remember(firstDayOffset, selectedMonthDays) {
        val raw = firstDayOffset + selectedMonthDays
        val rows = (raw + 6) / 7
        rows * 7
    }
    val yearRange = remember(todayJalali.year) {
        ((todayJalali.year - 2)..(todayJalali.year + 10)).toList()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .testTag("jalali_date_picker_dialog")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CalendarMonth,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "انتخاب تاریخ شمسی",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        selectedDate = todayJalali
                                        displayYear = todayJalali.year
                                        displayMonth = todayJalali.month
                                        showYearPicker = false
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("jalali_picker_today_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Today,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("امروز", style = MaterialTheme.typography.labelLarge)
                                }
                            }

                            val selectedLabel = remember(selectedDate) {
                                val mName = JalaliCalendar.persianMonthNames[(selectedDate.month - 1).coerceIn(0, 11)]
                                PhoneNumberUtilsExt.toPersianDigits("${selectedDate.day} $mName ${selectedDate.year}")
                            }
                            Text(
                                text = selectedLabel,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.testTag("jalali_picker_selected_label")
                            )
                        }
                    }

                    // Month & Year Controls
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Transparent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showYearPicker = !showYearPicker }
                                .testTag("jalali_picker_year_toggle")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val monthTitle = JalaliCalendar.persianMonthNames[(displayMonth - 1).coerceIn(0, 11)]
                                Text(
                                    text = "$monthTitle ${PhoneNumberUtilsExt.toPersianDigits(displayYear.toString())}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Icon(
                                    imageVector = if (showYearPicker) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                    contentDescription = if (showYearPicker) "بستن انتخاب سال" else "انتخاب سال",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (!showYearPicker) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // In RTL, KeyboardArrowRight moves to previous month visually (start direction)
                                IconButton(
                                    onClick = {
                                        if (displayMonth == 1) {
                                            displayMonth = 12
                                            displayYear -= 1
                                        } else {
                                            displayMonth -= 1
                                        }
                                    },
                                    modifier = Modifier.testTag("jalali_picker_prev_month")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = "ماه قبل"
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (displayMonth == 12) {
                                            displayMonth = 1
                                            displayYear += 1
                                        } else {
                                            displayMonth += 1
                                        }
                                    },
                                    modifier = Modifier.testTag("jalali_picker_next_month")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = "ماه بعد"
                                    )
                                }
                            }
                        }
                    }

                    if (showYearPicker) {
                        val gridState = rememberLazyGridState()
                        LaunchedEffect(showYearPicker, displayYear) {
                            val idx = yearRange.indexOf(displayYear).coerceAtLeast(0)
                            gridState.scrollToItem(idx)
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            state = gridState,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 240.dp, max = 280.dp)
                                .testTag("jalali_picker_year_grid")
                        ) {
                            items(yearRange) { year ->
                                val isSelected = year == displayYear
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            displayYear = year
                                            showYearPicker = false
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = PhoneNumberUtilsExt.toPersianDigits(year.toString()),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // Weekday Headers (Saturday -> Friday)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            JalaliCalendar.weekdayShortLabelsFa.forEachIndexed { idx, label ->
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (idx == 6) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // Calendar Days Grid
                        val rows = totalCells / 7
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .heightIn(min = 240.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            for (row in 0 until rows) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    for (col in 0 until 7) {
                                        val cellIndex = row * 7 + col
                                        val day = cellIndex - firstDayOffset + 1
                                        if (day in 1..selectedMonthDays) {
                                            val cellKey = displayYear * 10_000 + displayMonth * 100 + day
                                            val isPast = disablePastDates && cellKey < todayKey
                                            val isToday = cellKey == todayKey
                                            val isSelected = selectedDate.year == displayYear &&
                                                selectedDate.month == displayMonth &&
                                                selectedDate.day == day
                                            val isFriday = col == 6

                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(1f)
                                                    .padding(2.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isSelected) MaterialTheme.colorScheme.primary
                                                        else Color.Transparent
                                                    )
                                                    .then(
                                                        if (!isPast) {
                                                            Modifier.clickable {
                                                                selectedDate = JalaliDate(displayYear, displayMonth, day)
                                                            }
                                                        } else Modifier
                                                    )
                                                    .testTag("jalali_day_$day"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (isToday && !isSelected) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = Color.Transparent,
                                                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                                                        modifier = Modifier.matchParentSize()
                                                    ) {}
                                                }
                                                Text(
                                                    text = PhoneNumberUtilsExt.toPersianDigits(day.toString()),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                                    color = when {
                                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                                        isPast -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
                                                        isFriday -> MaterialTheme.colorScheme.error
                                                        isToday -> MaterialTheme.colorScheme.primary
                                                        else -> MaterialTheme.colorScheme.onSurface
                                                    }
                                                )
                                            }
                                        } else {
                                            Spacer(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        modifier = Modifier.padding(top = 8.dp)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("jalali_picker_cancel")
                        ) {
                            Text("انصراف")
                        }
                        Button(
                            onClick = { onDateSelected(selectedDate) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("jalali_picker_confirm")
                        ) {
                            Text("تایید")
                        }
                    }
                }
            }
        }
    }
}
