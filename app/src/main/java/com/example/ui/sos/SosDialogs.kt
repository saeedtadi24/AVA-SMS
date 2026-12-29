package com.example.ui.sos

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.EmergencyContact
import com.example.model.MedicalCardInfo
import com.example.util.PhoneNumberUtilsExt

/**
 * Zero-permission system contact picker targeting phone numbers directly.
 * Works cleanly across Android 8–16 without requiring READ_CONTACTS.
 */
fun createSystemPhoneContactPickIntent(): Intent =
    Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)

fun parsePickedPhoneContact(context: Context, data: Intent?): Pair<String, String>? {
    val uri = data?.data ?: return null
    val projection = arrayOf(
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
        ContactsContract.CommonDataKinds.Phone.NUMBER
    )
    return runCatching {
        context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val rawName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
            val rawNumber = if (numIdx >= 0) cursor.getString(numIdx).orEmpty().trim() else ""
            val sanitized = PhoneNumberUtilsExt.sanitizeForSmsSend(rawNumber)
            if (!PhoneNumberUtilsExt.isSendableSmsAddress(sanitized)) return@use null
            val finalName = rawName.ifBlank { sanitized }
            finalName to sanitized
        }
    }.getOrNull()
}

@Composable
fun AddEditEmergencyContactDialog(
    initial: EmergencyContact?,
    deviceContacts: List<Pair<String, String>>,
    isPersian: Boolean,
    onSave: (name: String, phone: String, isPrimary: Boolean, includeManual: Boolean, allowKeyword: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var phone by remember { mutableStateOf(initial?.phoneNumber.orEmpty()) }
    var isPrimary by remember { mutableStateOf(initial?.isPrimary ?: false) }
    var includeManual by remember { mutableStateOf(initial?.includeInManualSos ?: true) }
    var allowKeyword by remember { mutableStateOf(initial?.allowKeywordRequest ?: true) }
    var showPicker by remember { mutableStateOf(false) }
    var pickerQuery by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val systemContactPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val picked = parsePickedPhoneContact(context, result.data)
            if (picked != null) {
                name = picked.first
                phone = picked.second
                errorMsg = null
            } else {
                errorMsg = if (isPersian) "شماره معتبری از مخاطب دریافت نشد" else "No valid phone number found"
            }
        }
    }

    if (showPicker) {
        val filtered = remember(deviceContacts, pickerQuery) {
            val q = pickerQuery.trim().lowercase()
            if (q.isEmpty()) deviceContacts.take(80)
            else deviceContacts.filter {
                it.first.lowercase().contains(q) || it.second.contains(q)
            }.take(80)
        }
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text(if (isPersian) "انتخاب از مخاطبین" else "Pick Contact") },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = pickerQuery,
                        onValueChange = { pickerQuery = it },
                        label = { Text(if (isPersian) "جستجو..." else "Search...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (filtered.isEmpty()) {
                        Text(
                            text = if (isPersian) "مخاطبی یافت نشد" else "No contacts found",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                            items(filtered) { (cName, cPhone) ->
                                Surface(
                                    onClick = {
                                        name = cName
                                        phone = cPhone
                                        errorMsg = null
                                        showPicker = false
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp)
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                        Text(cName, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = PhoneNumberUtilsExt.localizeDigits(cPhone, isPersian),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPicker = false }) {
                    Text(if (isPersian) "بستن" else "Close")
                }
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initial == null) {
                    if (isPersian) "افزودن مخاطب اضطراری" else "Add Emergency Contact"
                } else {
                    if (isPersian) "ویرایش مخاطب اضطراری" else "Edit Emergency Contact"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            systemContactPicker.launch(createSystemPhoneContactPickIntent())
                        }.onFailure {
                            if (deviceContacts.isNotEmpty()) {
                                showPicker = true
                            } else {
                                errorMsg = if (isPersian) "دسترسی به دفترچه تلفن ممکن نشد" else "Could not open Contacts"
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Contacts, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isPersian) "انتخاب از مخاطبین گوشی" else "Pick from Phone Contacts")
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorMsg = null },
                    label = { Text(if (isPersian) "نام (مثلاً دخترم، دکتر، پدر)" else "Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it; errorMsg = null },
                    label = { Text(if (isPersian) "شماره تماس" else "Phone number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                ToggleRow(
                    label = if (isPersian) "سرپرست اصلی (نمایش روی کارت پزشکی)" else "Primary caregiver",
                    checked = isPrimary,
                    onCheckedChange = { isPrimary = it }
                )
                ToggleRow(
                    label = if (isPersian) "دریافت پیامک در ارسال دستی / ویجت" else "Receive manual / widget SOS",
                    checked = includeManual,
                    onCheckedChange = { includeManual = it }
                )
                ToggleRow(
                    label = if (isPersian) "مجاز به استعلام با کد امنیتی پیامکی" else "Allow SMS keyword request",
                    checked = allowKeyword,
                    onCheckedChange = { allowKeyword = it }
                )
                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sanitized = PhoneNumberUtilsExt.sanitizeForSmsSend(phone)
                    if (!PhoneNumberUtilsExt.isSendableSmsAddress(sanitized)) {
                        errorMsg = if (isPersian) "شماره تلفن معتبر وارد کنید" else "Enter a valid phone number"
                        return@Button
                    }
                    onSave(
                        name.trim().ifBlank { sanitized },
                        sanitized,
                        isPrimary,
                        includeManual,
                        allowKeyword
                    )
                }
            ) {
                Text(if (isPersian) "ذخیره" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isPersian) "انصراف" else "Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditMedicalCardDialog(
    initial: MedicalCardInfo,
    isPersian: Boolean,
    onSave: (MedicalCardInfo) -> Unit,
    onDismiss: () -> Unit
) {
    var fullName by remember { mutableStateOf(initial.fullName) }
    var bloodType by remember { mutableStateOf(initial.bloodType) }
    var conditions by remember { mutableStateOf(initial.conditions) }
    var allergies by remember { mutableStateOf(initial.allergiesAndMeds) }
    var caregiverName by remember { mutableStateOf(initial.caregiverName) }
    var caregiverPhone by remember { mutableStateOf(initial.caregiverPhone) }
    var addressNote by remember { mutableStateOf(initial.addressNote) }

    val bloodTypes = listOf("A+", "A-", "B+", "B-", "O+", "O-", "AB+", "AB-")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isPersian) "ویرایش کارت پزشکی" else "Edit Medical Card") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text(if (isPersian) "نام و نام خانوادگی فرد" else "Full name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = if (isPersian) "گروه خونی" else "Blood type",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    bloodTypes.forEach { bt ->
                        FilterChip(
                            selected = bloodType == bt,
                            onClick = { bloodType = if (bloodType == bt) "" else bt },
                            label = { Text(bt) }
                        )
                    }
                }
                OutlinedTextField(
                    value = conditions,
                    onValueChange = { conditions = it },
                    label = { Text(if (isPersian) "شرایط پزشکی (مثلاً آلزایمر، دیابت)" else "Conditions (e.g. Alzheimer's)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = allergies,
                    onValueChange = { allergies = it },
                    label = { Text(if (isPersian) "داروهای مصرفی / حساسیت‌ها" else "Medications / Allergies") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = caregiverName,
                    onValueChange = { caregiverName = it },
                    label = { Text(if (isPersian) "نام سرپرست / همراه" else "Caregiver name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = caregiverPhone,
                    onValueChange = { caregiverPhone = it },
                    label = { Text(if (isPersian) "شماره تماس سرپرست" else "Caregiver phone") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = addressNote,
                    onValueChange = { addressNote = it },
                    label = { Text(if (isPersian) "نشانی منزل یا یادداشت کوتاه" else "Home address / note") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        MedicalCardInfo(
                            fullName = fullName,
                            bloodType = bloodType,
                            conditions = conditions,
                            allergiesAndMeds = allergies,
                            caregiverName = caregiverName,
                            caregiverPhone = caregiverPhone,
                            addressNote = addressNote
                        )
                    )
                }
            ) {
                Text(if (isPersian) "ذخیره" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isPersian) "انصراف" else "Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeywordSettingsDialog(
    initialKeyword: String,
    initialCooldownSeconds: Int,
    initialCustomHeader: String,
    isPersian: Boolean,
    onSave: (keyword: String, cooldownSec: Int, header: String) -> Unit,
    onDismiss: () -> Unit
) {
    var keyword by remember { mutableStateOf(initialKeyword) }
    var cooldown by remember { mutableIntStateOf(initialCooldownSeconds) }
    var header by remember { mutableStateOf(initialCustomHeader) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val cooldownOptions = listOf(30, 60, 120, 300)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isPersian) "تنظیمات استعلام و متن پیامک" else "Auto-Reply & Message Settings") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = keyword,
                    onValueChange = { keyword = it; errorMsg = null },
                    label = { Text(if (isPersian) "کد پیامکی امنیتی (حداقل ۳ حرف)" else "Secret SMS keyword (min 3 chars)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = if (isPersian) "حداقل فاصله بین پاسخ‌های خودکار:" else "Minimum cooldown between replies:",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    cooldownOptions.forEach { sec ->
                        val label = if (sec < 60) {
                            if (isPersian) "${PhoneNumberUtilsExt.toPersianDigits(sec.toString())} ثانیه" else "${sec}s"
                        } else {
                            val mins = sec / 60
                            if (isPersian) "${PhoneNumberUtilsExt.toPersianDigits(mins.toString())} دقیقه" else "${mins}m"
                        }
                        FilterChip(
                            selected = cooldown == sec,
                            onClick = { cooldown = sec },
                            label = { Text(label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = header,
                    onValueChange = { header = it },
                    label = { Text(if (isPersian) "متن دلخواه بالای پیامک (اختیاری)" else "Custom SMS header (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = keyword.trim()
                    if (clean.length < 3) {
                        errorMsg = if (isPersian) "کد امنیتی باید حداقل ۳ نویسه باشد" else "Keyword must be at least 3 chars"
                        return@Button
                    }
                    onSave(clean, cooldown, header.trim())
                }
            ) {
                Text(if (isPersian) "ذخیره" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isPersian) "انصراف" else "Cancel")
            }
        }
    )
}

@Composable
fun BackgroundLocationDisclosureDialog(
    isPersian: Boolean,
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.LocationOn,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(if (isPersian) "دسترسی به موقعیت مکانی در پس‌زمینه" else "Background Location Access")
        },
        text = {
            Text(
                text = if (isPersian) {
                    "آوا پیامک فقط زمانی که یک مخاطب معتمد پیامکی حاوی کد امنیتی تعریف‌شده ارسال کند، حتی وقتی برنامه بسته است به موقعیت مکانی دستگاه دسترسی می‌گیرد تا لینک نقشه را برای آن مخاطب ارسال کند. داده‌های موقعیت روی هیچ سروری ذخیره یا ارسال نمی‌شوند."
                } else {
                    "AVA SMS accesses location data even when the app is closed or not in use ONLY to reply with a map link when a trusted emergency contact sends your secret SMS keyword. Location data stays on your device and is never sent to external servers."
                },
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(onClick = onAccept) {
                Text(if (isPersian) "ادامه و اعطای مجوز" else "Continue")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isPersian) "فعلاً نه" else "Not now")
            }
        }
    )
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
