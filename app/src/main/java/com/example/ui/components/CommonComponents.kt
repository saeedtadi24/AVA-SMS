package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.SimInfo
import com.example.model.SmsCategory
import com.example.ui.theme.AvatarPaletteDark
import com.example.ui.theme.AvatarPaletteLight
import com.example.ui.theme.BankBadgeColor
import com.example.ui.theme.OtpBadgeColor
import com.example.ui.theme.PromoBadgeColor
import com.example.ui.theme.Sim1Accent
import com.example.ui.theme.Sim2Accent
import com.example.util.JalaliCalendar
import com.example.util.LocalAppStrings
import com.example.util.PhoneNumberUtilsExt
import java.util.Calendar
import kotlin.math.abs

@Composable
fun ContactAvatar(
    displayName: String,
    address: String,
    photoUri: String?,
    category: SmsCategory,
    selected: Boolean = false,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val palette = if (isDark) AvatarPaletteDark else AvatarPaletteLight
    val baseColor = remember(address, displayName, isDark) {
        val hash = abs((address.ifBlank { displayName }).hashCode())
        palette[hash % palette.size]
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else baseColor.copy(alpha = if (isDark) 0.24f else 0.16f)
            )
            .border(
                width = if (selected) 2.dp else 0.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        when {
            selected -> {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(size * 0.5f)
                )
            }
            !photoUri.isNullOrBlank() -> {
                AsyncImage(
                    model = photoUri,
                    contentDescription = displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(size)
                        .clip(CircleShape)
                )
            }
            category == SmsCategory.OTP -> {
                Icon(
                    imageVector = Icons.Filled.Key,
                    contentDescription = displayName,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(size * 0.48f)
                )
            }
            category == SmsCategory.BANKING -> {
                Icon(
                    imageVector = Icons.Filled.AccountBalance,
                    contentDescription = displayName,
                    tint = BankBadgeColor,
                    modifier = Modifier.size(size * 0.48f)
                )
            }
            category == SmsCategory.PROMOTIONS -> {
                Icon(
                    imageVector = Icons.Filled.Campaign,
                    contentDescription = displayName,
                    tint = PromoBadgeColor,
                    modifier = Modifier.size(size * 0.48f)
                )
            }
            else -> {
                Text(
                    text = PhoneNumberUtilsExt.avatarInitials(displayName, address),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = baseColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun CategoryBadge(category: SmsCategory, modifier: Modifier = Modifier) {
    if (category == SmsCategory.ALL || category == SmsCategory.PERSONAL) return
    val strings = LocalAppStrings.current
    val (color, icon) = when (category) {
        SmsCategory.OTP -> OtpBadgeColor to Icons.Filled.Key
        SmsCategory.BANKING -> BankBadgeColor to Icons.Filled.AccountBalance
        SmsCategory.PROMOTIONS -> PromoBadgeColor to Icons.Filled.Campaign
        else -> MaterialTheme.colorScheme.primary to Icons.Filled.Shield
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.14f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = strings.categoryLabel(category),
                style = MaterialTheme.typography.labelSmall,
                color = color,
                maxLines = 1
            )
        }
    }
}

@Composable
fun SimPillBadge(
    simInfo: SimInfo,
    compact: Boolean = true,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val accent = if (simInfo.slotIndex == 0) Sim1Accent else Sim2Accent
    val slotNum = PhoneNumberUtilsExt.localizeDigits("${simInfo.slotIndex + 1}", strings.isPersian)
    val label = if (compact) {
        if (strings.isPersian) "سیم $slotNum" else "SIM $slotNum"
    } else {
        "${if (strings.isPersian) "سیم $slotNum" else "SIM $slotNum"} • ${simInfo.carrierName}"
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = accent.copy(alpha = 0.13f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.SimCard,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun DefaultSmsPromptBanner(
    onSetDefaultClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val primary = MaterialTheme.colorScheme.primary
    val container = MaterialTheme.colorScheme.primaryContainer

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(container, container.copy(alpha = 0.72f))
                    )
                )
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.defaultSmsBannerTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = strings.defaultSmsBannerSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onSetDefaultClick,
                        modifier = Modifier.testTag("set_default_sms_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(text = strings.setAsDefault)
                    }
                }
            }
        }
    }
}

@Composable
fun PermissionOnboardingCard(
    onGrantPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_empty_inbox_1796069695442),
            contentDescription = strings.permissionTitle,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(width = 240.dp, height = 180.dp)
                .clip(RoundedCornerShape(24.dp))
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = strings.permissionTitle,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = strings.permissionSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onGrantPermissions,
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .height(52.dp)
                .testTag("grant_permissions_button"),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(text = strings.grantPermissions, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun EmptyStateView(
    title: String,
    subtitle: String,
    icon: ImageVector? = null,
    showIllustration: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (showIllustration) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_inbox_1796069695442),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 210.dp, height = 156.dp)
                    .clip(RoundedCornerShape(24.dp))
            )
        } else if (icon != null) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun CategoryPickerDialog(
    currentManualCategory: SmsCategory?,
    onSelect: (SmsCategory?) -> Unit,
    onDismiss: () -> Unit,
    customRules: List<com.example.model.CustomCategoryRule> = emptyList(),
    currentCustomCategoryId: String? = null,
    onSelectCustom: (String) -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val options: List<Pair<SmsCategory?, String>> = listOf(
        null to strings.autoCategoryOption,
        SmsCategory.PERSONAL to strings.categoryPersonal,
        SmsCategory.OTP to strings.categoryOtp,
        SmsCategory.BANKING to strings.categoryBanking,
        SmsCategory.PROMOTIONS to strings.categoryPromotions
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = strings.changeCategory) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                options.forEach { (category, label) ->
                    val isSelected = currentCustomCategoryId == null && currentManualCategory == category
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onSelect(category)
                                onDismiss()
                            }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = {
                                onSelect(category)
                                onDismiss()
                            }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                if (customRules.isNotEmpty()) {
                    customRules.forEach { rule ->
                        val isSelected = currentCustomCategoryId == rule.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onSelectCustom(rule.id)
                                    onDismiss()
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = {
                                    onSelectCustom(rule.id)
                                    onDismiss()
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = resolveCategoryRuleLabel(rule, strings),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = strings.cancel)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScheduleSmsBottomSheet(
    onScheduleConfirmed: (Long) -> Unit,
    onDismiss: () -> Unit,
    initialMillis: Long? = null,
    initialBody: String? = null,
    showBodyEditor: Boolean = false,
    titleOverride: String? = null,
    confirmLabelOverride: String? = null,
    onScheduleWithBodyConfirmed: ((String, Long) -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val defaultTime = remember(initialMillis) {
        val candidate = initialMillis ?: (System.currentTimeMillis() + 15 * 60 * 1000L)
        if (candidate > System.currentTimeMillis() + 60_000L) candidate else System.currentTimeMillis() + 15 * 60 * 1000L
    }
    var selectedMillis by remember(defaultTime) { mutableLongStateOf(defaultTime) }
    var editedBody by remember(initialBody) { mutableStateOf(initialBody.orEmpty()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showPastError by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = titleOverride ?: strings.scheduleTitle,
                    style = MaterialTheme.typography.titleLarge
                )
            }

            if (showBodyEditor) {
                androidx.compose.material3.OutlinedTextField(
                    value = editedBody,
                    onValueChange = { editedBody = it },
                    label = {
                        Text(if (strings.isPersian) "متن پیامک" else "Message text")
                    },
                    minLines = 2,
                    maxLines = 5,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("schedule_body_editor")
                )
            }

            // Quick presets
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = false,
                    onClick = {
                        selectedMillis = System.currentTimeMillis() + 15 * 60 * 1000L
                        showPastError = false
                    },
                    label = { Text(strings.scheduleQuick15Min) },
                    modifier = Modifier.testTag("schedule_preset_15m")
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        selectedMillis = System.currentTimeMillis() + 60 * 60 * 1000L
                        showPastError = false
                    },
                    label = { Text(strings.scheduleQuick1Hour) },
                    modifier = Modifier.testTag("schedule_preset_1h")
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        val cal = Calendar.getInstance().apply {
                            set(Calendar.HOUR_OF_DAY, 21)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                            if (timeInMillis <= System.currentTimeMillis()) {
                                add(Calendar.DAY_OF_YEAR, 1)
                            }
                        }
                        selectedMillis = cal.timeInMillis
                        showPastError = false
                    },
                    label = { Text(strings.scheduleQuickTonight) },
                    modifier = Modifier.testTag("schedule_preset_tonight")
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        val cal = Calendar.getInstance().apply {
                            add(Calendar.DAY_OF_YEAR, 1)
                            set(Calendar.HOUR_OF_DAY, 9)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                        }
                        selectedMillis = cal.timeInMillis
                        showPastError = false
                    },
                    label = { Text(strings.scheduleQuickTomorrow) },
                    modifier = Modifier.testTag("schedule_preset_tomorrow")
                )
            }

            // Selected time preview card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = JalaliCalendar.formatFullDateTime(selectedMillis, strings.isPersian),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { showDatePicker = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("schedule_pick_date_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarMonth,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.pickDate)
                        }
                        FilledTonalButton(
                            onClick = { showTimePicker = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("schedule_pick_time_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AccessTime,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.pickTime)
                        }
                    }
                }
            }

            if (showPastError) {
                Text(
                    text = strings.scheduledPastError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(strings.cancel)
                }
                Button(
                    onClick = {
                        if (selectedMillis <= System.currentTimeMillis() + 5_000L) {
                            showPastError = true
                        } else if (showBodyEditor && editedBody.isBlank()) {
                            // Keep open until non-empty body
                        } else {
                            if (showBodyEditor && onScheduleWithBodyConfirmed != null) {
                                onScheduleWithBodyConfirmed(editedBody.trim(), selectedMillis)
                            } else {
                                onScheduleConfirmed(selectedMillis)
                            }
                        }
                    },
                    enabled = !showBodyEditor || editedBody.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("schedule_confirm_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(confirmLabelOverride ?: strings.scheduleConfirm)
                }
            }
        }
    }

    if (showDatePicker) {
        if (strings.isPersian) {
            JalaliDatePickerDialog(
                initialMillis = selectedMillis,
                disablePastDates = true,
                onDateSelected = { jalali ->
                    val currentCal = Calendar.getInstance().apply { timeInMillis = selectedMillis }
                    selectedMillis = JalaliCalendar.jalaliToMillis(
                        jy = jalali.year,
                        jm = jalali.month,
                        jd = jalali.day,
                        hour = currentCal.get(Calendar.HOUR_OF_DAY),
                        minute = currentCal.get(Calendar.MINUTE)
                    )
                    showPastError = false
                    showDatePicker = false
                },
                onDismiss = { showDatePicker = false }
            )
        } else {
            val datePickerState = rememberDatePickerState(initialSelectedDateMillis = selectedMillis)
            DatePickerDialog(
                onDismissRequest = { showDatePicker = false },
                confirmButton = {
                    TextButton(
                        onClick = {
                            datePickerState.selectedDateMillis?.let { pickedUtc ->
                                val utcCal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                                    timeInMillis = pickedUtc
                                }
                                val currentCal = Calendar.getInstance().apply {
                                    timeInMillis = selectedMillis
                                    set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                                    set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                                    set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                                }
                                selectedMillis = currentCal.timeInMillis
                                showPastError = false
                            }
                            showDatePicker = false
                        }
                    ) { Text(strings.confirm) }
                },
                dismissButton = {
                    TextButton(onClick = { showDatePicker = false }) { Text(strings.cancel) }
                }
            ) {
                DatePicker(state = datePickerState)
            }
        }
    }

    if (showTimePicker) {
        val cal = remember(selectedMillis) {
            Calendar.getInstance().apply { timeInMillis = selectedMillis }
        }
        val timeState = rememberTimePickerState(
            initialHour = cal.get(Calendar.HOUR_OF_DAY),
            initialMinute = cal.get(Calendar.MINUTE),
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text(strings.pickTime) },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TimePicker(state = timeState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updated = Calendar.getInstance().apply {
                            timeInMillis = selectedMillis
                            set(Calendar.HOUR_OF_DAY, timeState.hour)
                            set(Calendar.MINUTE, timeState.minute)
                            set(Calendar.SECOND, 0)
                        }
                        selectedMillis = updated.timeInMillis
                        showPastError = false
                        showTimePicker = false
                    }
                ) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text(strings.cancel) }
            }
        )
    }
}
