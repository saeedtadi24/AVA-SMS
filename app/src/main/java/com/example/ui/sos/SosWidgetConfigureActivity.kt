package com.example.ui.sos

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AvaSmsDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.toEntity
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.EmergencyContact
import com.example.model.SosSettings
import com.example.model.SosWidgetConfig
import com.example.sos.SosAppWidgetProvider
import com.example.sos.SosPreferencesRepository
import com.example.ui.theme.AvaSmsTheme
import com.example.util.EnStrings
import com.example.util.FaStrings
import com.example.util.LocalAppStrings
import com.example.util.PhoneNumberUtilsExt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Configuration / Reconfiguration screen for the SOS Home Screen Widget.
 * Allows selecting or adding emergency contacts directly when placing the widget and enforces
 * the optional 4-digit caregiver PIN lock when enabled.
 */
class SosWidgetConfigureActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        enableEdgeToEdge()
        val prefsRepo = PreferencesRepository(this)
        val sosPrefsRepo = SosPreferencesRepository(this)
        val db = AvaSmsDatabase.getInstance(this)

        setContent {
            val prefs by prefsRepo.preferencesFlow.collectAsStateWithLifecycle(initialValue = null)
            val sosSettings by sosPrefsRepo.settingsFlow.collectAsStateWithLifecycle(initialValue = SosSettings())
            val contactEntities by db.emergencyContactDao().observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
            val contacts = remember(contactEntities) { contactEntities.map { it.toDomain() } }

            var pinUnlocked by remember { mutableStateOf(false) }
            val needsPin = sosSettings.pinLockEnabled && !pinUnlocked

            val isPersian = when (prefs?.language ?: AppLanguage.PERSIAN) {
                AppLanguage.PERSIAN -> true
                AppLanguage.ENGLISH -> false
                AppLanguage.SYSTEM -> {
                    val lang = Locale.getDefault().language.lowercase(Locale.US)
                    lang == "fa" || lang == "per" || lang == "fas"
                }
            }
            val darkTheme = when (prefs?.themeMode ?: AppThemeMode.SYSTEM) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            AvaSmsTheme(
                darkTheme = darkTheme,
                dynamicColor = prefs?.dynamicColor ?: true,
                isPersian = isPersian
            ) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (isPersian) LayoutDirection.Rtl else LayoutDirection.Ltr,
                    LocalAppStrings provides if (isPersian) FaStrings else EnStrings
                ) {
                    if (needsPin) {
                        SosPinDialog(
                            mode = SosPinMode.VERIFY,
                            isPersian = isPersian,
                            onVerifyPin = { sosPrefsRepo.verifyPin(it) },
                            onSuccess = { pinUnlocked = true },
                            onDismiss = { finish() }
                        )
                    } else {
                        WidgetConfigureScreen(
                            appWidgetId = appWidgetId,
                            isPersian = isPersian,
                            contacts = contacts,
                            onCancel = { finish() },
                            onSaved = {
                                val resultValue = Intent().putExtra(
                                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                                    appWidgetId
                                )
                                setResult(Activity.RESULT_OK, resultValue)
                                finish()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetConfigureScreen(
    appWidgetId: Int,
    isPersian: Boolean,
    contacts: List<EmergencyContact>,
    onCancel: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { AvaSmsDatabase.getInstance(context) }

    var label by remember {
        mutableStateOf(if (isPersian) "موقعیت اضطراری" else "SOS Location")
    }
    val selectedIds = remember { mutableStateListOf<Long>() }
    var initializedSelection by remember { mutableStateOf(false) }

    var newName by remember { mutableStateOf("") }
    var newPhone by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {}

    val autoPickContactLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val picked = parsePickedPhoneContact(context, result.data)
            if (picked == null) {
                errorMsg = if (isPersian) "شماره معتبری از مخاطب انتخاب‌شده دریافت نشد" else "No valid phone number found"
            } else {
                val (pickedName, pickedPhone) = picked
                val matchKey = PhoneNumberUtilsExt.matchKey(pickedPhone)
                scope.launch {
                    val id = withContext(Dispatchers.IO) {
                        val existing = db.emergencyContactDao().getAllSync().firstOrNull { it.matchKey == matchKey }
                        if (existing != null) {
                            existing.id
                        } else {
                            db.emergencyContactDao().upsert(
                                EmergencyContact(
                                    name = pickedName,
                                    phoneNumber = pickedPhone,
                                    matchKey = matchKey,
                                    isPrimary = contacts.isEmpty(),
                                    includeInManualSos = true,
                                    allowKeywordRequest = true,
                                    createdAtMillis = System.currentTimeMillis()
                                ).toEntity()
                            )
                        }
                    }
                    if (id !in selectedIds) selectedIds.add(id)
                    newName = ""
                    newPhone = ""
                    errorMsg = null
                    android.widget.Toast.makeText(
                        context,
                        if (isPersian) "$pickedName به لیست اضافه شد" else "$pickedName added",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    val launchPhoneContactPicker: () -> Unit = {
        runCatching {
            autoPickContactLauncher.launch(createSystemPhoneContactPickIntent())
        }.onFailure {
            errorMsg = if (isPersian) "باز کردن مخاطبین گوشی ممکن نشد" else "Could not open Contacts"
        }
    }

    LaunchedEffect(appWidgetId, contacts) {
        if (!initializedSelection) {
            val existing = withContext(Dispatchers.IO) {
                db.sosWidgetDao().getById(appWidgetId)?.toDomain()
            }
            if (existing != null) {
                if (existing.label.isNotBlank()) label = existing.label
                selectedIds.clear()
                selectedIds.addAll(existing.selectedContactIds)
                initializedSelection = true
            } else if (contacts.isNotEmpty()) {
                selectedIds.clear()
                selectedIds.addAll(contacts.filter { it.includeInManualSos }.map { it.id })
                initializedSelection = true
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isPersian) "تنظیم ویجت موقعیت اضطراری" else "Configure SOS Widget",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onCancel) {
                    Icon(Icons.Filled.Close, contentDescription = if (isPersian) "انصراف" else "Cancel")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text(if (isPersian) "عنوان ویجت" else "Widget label") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("widget_label_input")
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = if (isPersian) "گیرندگان پیامک موقعیت" else "Recipients",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (contacts.isNotEmpty()) {
                contacts.forEach { contact ->
                    val checked = contact.id in selectedIds
                    Surface(
                        onClick = {
                            if (checked) selectedIds.remove(contact.id) else selectedIds.add(contact.id)
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    if (isChecked) {
                                        if (contact.id !in selectedIds) selectedIds.add(contact.id)
                                    } else {
                                        selectedIds.remove(contact.id)
                                    }
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = contact.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = PhoneNumberUtilsExt.localizeDigits(contact.phoneNumber, isPersian),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = if (isPersian) {
                        "هنوز شماره اضطراری ذخیره نشده است؛ از فرم زیر یک یا چند شماره اضافه کنید."
                    } else {
                        "No emergency contacts saved yet. Add one below."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = if (isPersian) "افزودن شماره جدید" else "Add new contact",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = launchPhoneContactPicker,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("widget_pick_contact_btn")
                    ) {
                        Icon(Icons.Filled.PersonAdd, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isPersian) "افزودن خودکار از مخاطبین گوشی" else "Pick from Phone Contacts")
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it; errorMsg = null },
                        label = { Text(if (isPersian) "نام دستی (اختیاری)" else "Name (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newPhone,
                        onValueChange = { newPhone = it; errorMsg = null },
                        label = { Text(if (isPersian) "شماره تماس دستی" else "Phone number (manual)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            if (newPhone.isBlank()) {
                                launchPhoneContactPicker()
                                return@OutlinedButton
                            }
                            val sanitized = PhoneNumberUtilsExt.sanitizeForSmsSend(newPhone)
                            if (!PhoneNumberUtilsExt.isSendableSmsAddress(sanitized)) {
                                errorMsg = if (isPersian) "شماره معتبر وارد کنید" else "Enter a valid phone number"
                                return@OutlinedButton
                            }
                            val displayName = newName.trim().ifBlank { sanitized }
                            val matchKey = PhoneNumberUtilsExt.matchKey(sanitized)
                            scope.launch {
                                val id = withContext(Dispatchers.IO) {
                                    val existing = db.emergencyContactDao().getAllSync().firstOrNull { it.matchKey == matchKey }
                                    if (existing != null) {
                                        existing.id
                                    } else {
                                        db.emergencyContactDao().upsert(
                                            EmergencyContact(
                                                name = displayName,
                                                phoneNumber = sanitized,
                                                matchKey = matchKey,
                                                isPrimary = contacts.isEmpty(),
                                                includeInManualSos = true,
                                                allowKeywordRequest = true,
                                                createdAtMillis = System.currentTimeMillis()
                                            ).toEntity()
                                        )
                                    }
                                }
                                if (id !in selectedIds) selectedIds.add(id)
                                newName = ""
                                newPhone = ""
                                errorMsg = null
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isPersian) "افزودن به لیست" else "Add to list")
                    }
                }
            }

            if (errorMsg != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = errorMsg.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedButton(
                onClick = {
                    val perms = buildList {
                        add(Manifest.permission.ACCESS_FINE_LOCATION)
                        add(Manifest.permission.ACCESS_COARSE_LOCATION)
                        add(Manifest.permission.SEND_SMS)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }.toTypedArray()
                    permLauncher.launch(perms)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(if (isPersian) "بررسی مجوز موقعیت و پیامک" else "Grant location & SMS permissions")
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    if (selectedIds.isEmpty()) {
                        errorMsg = if (isPersian) {
                            "لطفاً حداقل یک گیرنده انتخاب کنید یا اضافه نمایید."
                        } else {
                            "Please select or add at least one contact."
                        }
                        return@Button
                    }
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            db.sosWidgetDao().upsert(
                                SosWidgetConfig(
                                    appWidgetId = appWidgetId,
                                    label = label.trim().ifBlank {
                                        if (isPersian) "موقعیت اضطراری" else "SOS Location"
                                    },
                                    selectedContactIds = selectedIds.toList()
                                ).toEntity()
                            )
                            val awm = AppWidgetManager.getInstance(context)
                            SosAppWidgetProvider.updateWidget(context, awm, appWidgetId)
                        }
                        onSaved()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("save_widget_config_btn")
            ) {
                Icon(Icons.Filled.Check, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isPersian) "ذخیره و فعال‌سازی ویجت" else "Save Widget",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
