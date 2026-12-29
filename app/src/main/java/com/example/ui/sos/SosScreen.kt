package com.example.ui.sos

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AvaSmsDatabase
import com.example.data.local.toEntity
import com.example.model.EmergencyContact
import com.example.model.SosDeliveryStatus
import com.example.model.SosSettings
import com.example.model.SosTriggerSource
import com.example.sos.SosAppWidgetProvider
import com.example.sos.SosCoordinator
import com.example.sos.SosGpsController
import com.example.sos.SosLocationService
import com.example.sos.SosPermissionHelper
import com.example.sos.SosPreferencesRepository
import com.example.util.LocalAppStrings
import com.example.util.PhoneNumberUtilsExt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SosScreen(
    deviceContacts: List<Pair<String, String>>,
    onFeedback: (String) -> Unit,
    embeddedInSettings: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val isPersian = strings.isPersian
    val scope = rememberCoroutineScope()

    val db = remember { AvaSmsDatabase.getInstance(context) }
    val sosPrefsRepo = remember { SosPreferencesRepository(context) }

    val contactEntities by db.emergencyContactDao().observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val contacts = remember(contactEntities) { contactEntities.map { it.toDomain() } }
    val historyEntities by db.sosHistoryDao().observeRecent().collectAsStateWithLifecycle(initialValue = emptyList())
    val history = remember(historyEntities) { historyEntities.map { it.toDomain() } }
    val settings by sosPrefsRepo.settingsFlow.collectAsStateWithLifecycle(initialValue = SosSettings())
    val progress by SosCoordinator.progress.collectAsStateWithLifecycle()

    var permStatus by remember { mutableStateOf(SosPermissionHelper.checkStatus(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permStatus = SosPermissionHelper.checkStatus(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val fgPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permStatus = SosPermissionHelper.checkStatus(context) }

    val bgPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { permStatus = SosPermissionHelper.checkStatus(context) }

    val activity = context as? Activity
    var sendAfterGpsEnabled by remember { mutableStateOf(false) }
    val gpsResolutionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        permStatus = SosPermissionHelper.checkStatus(context)
        val shouldSend = sendAfterGpsEnabled
        sendAfterGpsEnabled = false
        if (result.resultCode == Activity.RESULT_OK && shouldSend) {
            SosLocationService.startManual(context, SosTriggerSource.IN_APP_HOLD)
        }
    }

    // PIN gate helper for sensitive edits (sending & viewing medical card NEVER require PIN)
    var pendingPinAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pinDialogMode by remember { mutableStateOf<SosPinMode?>(null) }

    val runProtected: (() -> Unit) -> Unit = { action ->
        if (settings.pinLockEnabled) {
            pendingPinAction = action
            pinDialogMode = SosPinMode.VERIFY
        } else {
            action()
        }
    }

    var showContactDialog by remember { mutableStateOf(false) }
    var editingContact by remember { mutableStateOf<EmergencyContact?>(null) }
    var showMedicalDialog by remember { mutableStateOf(false) }
    var showKeywordDialog by remember { mutableStateOf(false) }
    var showBgDisclosure by remember { mutableStateOf(false) }

    val autoPickContactLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val picked = parsePickedPhoneContact(context, result.data)
            if (picked == null) {
                onFeedback(
                    if (isPersian) "شماره معتبری از مخاطب انتخاب‌شده دریافت نشد"
                    else "Could not read a valid phone number"
                )
            } else {
                val (pickedName, pickedPhone) = picked
                val matchKey = PhoneNumberUtilsExt.matchKey(pickedPhone)
                scope.launch {
                    val alreadyExists = withContext(Dispatchers.IO) {
                        db.emergencyContactDao().getAllSync().any { it.matchKey == matchKey }
                    }
                    if (alreadyExists) {
                        onFeedback(
                            if (isPersian) "$pickedName قبلاً در لیست وجود دارد"
                            else "$pickedName is already in the list"
                        )
                    } else {
                        withContext(Dispatchers.IO) {
                            db.emergencyContactDao().upsert(
                                EmergencyContact(
                                    name = pickedName,
                                    phoneNumber = pickedPhone,
                                    matchKey = matchKey,
                                    isPrimary = contacts.isEmpty(),
                                    includeInManualSos = true,
                                    allowKeywordRequest = true,
                                    sortOrder = contacts.size,
                                    createdAtMillis = System.currentTimeMillis()
                                ).toEntity()
                            )
                        }
                        SosAppWidgetProvider.updateAllWidgets(context)
                        onFeedback(
                            if (isPersian) "$pickedName از مخاطبین گوشی به لیست اضافه شد"
                            else "$pickedName added from contacts"
                        )
                    }
                }
            }
        }
    }

    val launchAutoPickContact: () -> Unit = {
        runProtected {
            runCatching {
                autoPickContactLauncher.launch(createSystemPhoneContactPickIntent())
            }.onFailure {
                editingContact = null
                showContactDialog = true
            }
        }
    }

    val primaryCaregiver = remember(contacts) {
        contacts.firstOrNull { it.isPrimary } ?: contacts.firstOrNull()
    }

    val bodyContent: @Composable (Modifier) -> Unit = { contentModifier ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = contentModifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .widthIn(max = 620.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Permission & Readiness Status Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (permStatus.readyForManualSos) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                } else {
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (permStatus.readyForManualSos) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = if (permStatus.readyForManualSos) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (permStatus.readyForManualSos) {
                                if (isPersian) "آماده ارسال موقعیت اضطراری" else "Ready to send SOS location"
                            } else {
                                if (isPersian) "چند مجوز برای ارسال دقیق لازم است" else "Permissions needed for accurate SOS"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (!permStatus.hasForegroundLocation || !permStatus.hasSendSmsPermission || !permStatus.hasNotificationPermission) {
                        OutlinedButton(
                            onClick = {
                                val req = buildList {
                                    add(Manifest.permission.ACCESS_FINE_LOCATION)
                                    add(Manifest.permission.ACCESS_COARSE_LOCATION)
                                    add(Manifest.permission.SEND_SMS)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        add(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }.toTypedArray()
                                fgPermLauncher.launch(req)
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(if (isPersian) "اعطای مجوز موقعیت، پیامک و اعلان" else "Grant Location, SMS & Notification")
                        }
                    }

                    if (!permStatus.isLocationEnabled && !(settings.autoToggleGps && permStatus.hasAutoToggleGpsPermission)) {
                        OutlinedButton(
                            onClick = { SosPermissionHelper.openLocationSettings(context) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(if (isPersian) "روشن کردن GPS گوشی" else "Turn On GPS")
                        }
                    }

                    if (settings.autoReplyEnabled && permStatus.hasForegroundLocation && !permStatus.hasBackgroundLocation) {
                        OutlinedButton(
                            onClick = { showBgDisclosure = true },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(if (isPersian) "فعال‌سازی موقعیت «همیشه مجاز» برای پاسخ خودکار" else "Enable Background Location for Auto-Reply")
                        }
                    }

                    if (!permStatus.isIgnoringBatteryOptimizations) {
                        TextButton(
                            onClick = { SosPermissionHelper.requestIgnoreBatteryOptimization(context) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.BatteryAlert, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (isPersian) "حذف محدودیت باتری (توصیه برای اندروید ۸ تا ۱۶)"
                                else "Disable Battery Optimization (Recommended)"
                            )
                        }
                    }
                }
            }

            // 2. Quick Hold-to-Send (2s) Card + Pin Widget Button
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(16.dp)
                ) {
                    HoldToSendButton(
                        isPersian = isPersian,
                        progressState = progress,
                        enabled = contacts.any { it.includeInManualSos },
                        onConfirmed = {
                            permStatus = SosPermissionHelper.checkStatus(context)
                            if (!permStatus.hasForegroundLocation || !permStatus.hasSendSmsPermission) {
                                fgPermLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                        Manifest.permission.SEND_SMS
                                    )
                                )
                            } else if (!permStatus.isLocationEnabled && !(settings.autoToggleGps && permStatus.hasAutoToggleGpsPermission)) {
                                if (activity != null) {
                                    sendAfterGpsEnabled = true
                                    SosGpsController.promptEnableLocationDialog(
                                        activity = activity,
                                        onAlreadyEnabled = {
                                            sendAfterGpsEnabled = false
                                            SosLocationService.startManual(context, SosTriggerSource.IN_APP_HOLD)
                                        },
                                        onResolutionRequired = { resolvable ->
                                            runCatching {
                                                gpsResolutionLauncher.launch(
                                                    IntentSenderRequest.Builder(resolvable.resolution).build()
                                                )
                                            }.onFailure {
                                                sendAfterGpsEnabled = false
                                                SosPermissionHelper.openLocationSettings(context)
                                            }
                                        },
                                        onUnavailable = {
                                            sendAfterGpsEnabled = false
                                            SosPermissionHelper.openLocationSettings(context)
                                        }
                                    )
                                } else {
                                    SosPermissionHelper.openLocationSettings(context)
                                }
                            } else {
                                SosLocationService.startManual(context, SosTriggerSource.IN_APP_HOLD)
                            }
                        }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (contacts.none { it.includeInManualSos }) {
                            if (isPersian) "ابتدا حداقل یک مخاطب اضطراری اضافه کنید" else "Add at least one emergency contact first"
                        } else {
                            if (isPersian) {
                                "با نگه‌داشتن ۲ ثانیه‌ای، لینک نقشه + دقت GPS + شارژ باتری ارسال می‌شود"
                            } else {
                                "Hold 2s to send map link + GPS accuracy + battery level"
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            val ok = SosAppWidgetProvider.requestPinWidget(context)
                            if (ok) {
                                onFeedback(
                                    if (isPersian) "درخواست افزودن ویجت به صفحه اصلی ارسال شد"
                                    else "Pin widget prompt requested"
                                )
                            } else {
                                onFeedback(
                                    if (isPersian) "صفحه اصلی را نگه دارید و ویجت AVA SOS Location را اضافه کنید"
                                    else "Long-press your home screen and add AVA SOS Location"
                                )
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("pin_sos_widget_btn")
                    ) {
                        Icon(Icons.Filled.Widgets, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isPersian) "افزودن ویجت به صفحه اصلی" else "Add Widget to Home Screen")
                    }
                }
            }

            // 3. Always-visible Medical Card (editing is PIN-protected when enabled)
            MedicalCardView(
                card = settings.medicalCard,
                isPersian = isPersian,
                fallbackCaregiverName = primaryCaregiver?.name.orEmpty(),
                fallbackCaregiverPhone = primaryCaregiver?.phoneNumber.orEmpty(),
                onEditClick = { runProtected { showMedicalDialog = true } }
            )

            // 4. Emergency Contacts Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isPersian) "مخاطبین معتمد و اضطراری" else "Emergency Contacts",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = launchAutoPickContact,
                            modifier = Modifier.testTag("add_emergency_contact_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PersonAdd,
                                contentDescription = if (isPersian) "افزودن از مخاطبین گوشی" else "Add from contacts"
                            )
                        }
                    }

                    if (contacts.isEmpty()) {
                        Text(
                            text = if (isPersian) {
                                "هنوز شماره‌ای اضافه نشده است. با زدن دکمه افزودن، نام و شماره به‌صورت خودکار از مخاطبین گوشی گرفته می‌شود."
                            } else {
                                "No contacts added yet. Tap Add to pick name and number straight from your phone contacts."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                        Button(
                            onClick = launchAutoPickContact,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("add_first_contact_btn")
                        ) {
                            Icon(Icons.Filled.PersonAdd, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isPersian) "افزودن از مخاطبین گوشی" else "Add from Phone Contacts")
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(
                            onClick = {
                                runProtected {
                                    editingContact = null
                                    showContactDialog = true
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isPersian) "وارد کردن دستی شماره" else "Enter number manually")
                        }
                    } else {
                        contacts.forEachIndexed { idx, contact ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = contact.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (contact.isPrimary) {
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Icon(
                                                imageVector = Icons.Filled.Star,
                                                contentDescription = if (isPersian) "سرپرست اصلی" else "Primary",
                                                tint = MaterialTheme.colorScheme.tertiary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = PhoneNumberUtilsExt.localizeDigits(contact.phoneNumber, isPersian),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    val tags = buildList {
                                        if (contact.includeInManualSos) add(if (isPersian) "ویجت/SOS" else "SOS")
                                        if (contact.allowKeywordRequest) add(if (isPersian) "استعلام پیامکی" else "Keyword")
                                    }
                                    if (tags.isNotEmpty()) {
                                        Text(
                                            text = tags.joinToString(" • "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        runProtected {
                                            editingContact = contact
                                            showContactDialog = true
                                        }
                                    }
                                ) {
                                    Icon(
                                        Icons.Filled.Edit,
                                        contentDescription = if (isPersian) "ویرایش" else "Edit",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        runProtected {
                                            scope.launch {
                                                withContext(Dispatchers.IO) {
                                                    db.emergencyContactDao().deleteById(contact.id)
                                                }
                                                SosAppWidgetProvider.updateAllWidgets(context)
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = if (isPersian) "حذف" else "Delete",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = launchAutoPickContact,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isPersian) "افزودن از مخاطبین" else "From Contacts")
                            }
                            TextButton(
                                onClick = {
                                    runProtected {
                                        editingContact = null
                                        showContactDialog = true
                                    }
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(if (isPersian) "ورود دستی" else "Manual")
                            }
                        }
                    }
                }
            }

            // 5. Remote SMS Keyword Auto-Reply Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Sms, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isPersian) "پاسخ خودکار با کد پیامکی" else "Remote SMS Keyword Reply",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = settings.autoReplyEnabled,
                            onCheckedChange = { enabled ->
                                runProtected {
                                    scope.launch { sosPrefsRepo.updateAutoReply(enabled) }
                                }
                            }
                        )
                    }
                    Text(
                        text = if (isPersian) {
                            "کد امنیتی: «${settings.secretKeyword}» • فاصله ضدتکرار: ${PhoneNumberUtilsExt.toPersianDigits(settings.cooldownSeconds.toString())} ثانیه"
                        } else {
                            "Keyword: \"${settings.secretKeyword}\" • Cooldown: ${settings.cooldownSeconds}s"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { runProtected { showKeywordDialog = true } },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isPersian) "تغییر کد امنیتی و متن پیامک" else "Edit Keyword & Message")
                    }
                }
            }

            // 5b. Automatic GPS On/Off Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.GpsFixed,
                            contentDescription = null,
                            tint = if (permStatus.hasAutoToggleGpsPermission && settings.autoToggleGps) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isPersian) "روشن و خاموش شدن خودکار GPS" else "Auto GPS On/Off",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = settings.autoToggleGps,
                            onCheckedChange = { enabled ->
                                runProtected {
                                    scope.launch { sosPrefsRepo.updateAutoToggleGps(enabled) }
                                }
                            },
                            modifier = Modifier.testTag("auto_toggle_gps_switch")
                        )
                    }
                    if (permStatus.hasAutoToggleGpsPermission) {
                        Text(
                            text = if (isPersian) {
                                "دسترسی سیستمی فعال است. هنگام ارسال مکان اگر GPS خاموش باشد، به‌صورت خودکار روشن می‌شود و پس از ارسال دوباره خاموش خواهد شد."
                            } else {
                                "System permission granted. If GPS is off, it turns ON automatically to get a fix and turns back OFF after sending."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        val adbCmd = remember(context) { SosGpsController.getAdbGrantCommand(context) }
                        Text(
                            text = if (isPersian) {
                                "در اندروید ۸ تا ۱۶، برنامه‌های عادی اجازه روشن و خاموش کردن بی‌صدای GPS را ندارند. برای فعال‌سازی کامل این قابلیت، فقط یک بار دستور ADB زیر را اجرا کنید (بدون نیاز به روت):"
                            } else {
                                "On Android 8–16, normal apps cannot silently toggle system GPS. To enable full auto on/off without root, run this one-time ADB command:"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = adbCmd,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("ADB command", adbCmd))
                                onFeedback(
                                    if (isPersian) "دستور ADB کپی شد" else "ADB command copied"
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("copy_adb_gps_cmd_btn")
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isPersian) "کپی دستور فعال‌سازی ADB" else "Copy ADB Grant Command")
                        }
                    }
                }
            }

            // 6. Optional 4-Digit Caregiver PIN Lock Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (settings.pinLockEnabled) Icons.Filled.Lock else Icons.Filled.LockOpen,
                            contentDescription = null,
                            tint = if (settings.pinLockEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isPersian) "قفل رمزدار ویرایش تنظیمات" else "Caregiver PIN Lock",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (settings.pinLockEnabled) {
                                    if (isPersian) "فعال — ارسال موقعیت و کارت پزشکی بدون رمز باقی می‌مانند" else "Active — SOS send & medical card stay unlocked"
                                } else {
                                    if (isPersian) "غیرفعال — جلوگیری از تغییر تصادفی شماره‌ها" else "Off — protect contacts from accidental edits"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        if (settings.pinLockEnabled) {
                            OutlinedButton(
                                onClick = {
                                    runProtected { pinDialogMode = SosPinMode.SETUP }
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text(if (isPersian) "تغییر رمز" else "Change PIN")
                            }
                            OutlinedButton(
                                onClick = { pinDialogMode = SosPinMode.REMOVE },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text(if (isPersian) "حذف قفل" else "Remove Lock")
                            }
                        } else {
                            Button(
                                onClick = { pinDialogMode = SosPinMode.SETUP },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text(if (isPersian) "فعال‌سازی رمز ۴ رقمی" else "Enable 4-Digit PIN")
                            }
                        }
                    }
                }
            }

            // 7. Recent SOS History Card
            if (history.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isPersian) "تاریخچه ارسال و استعلام" else "SOS History",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    runProtected {
                                        scope.launch {
                                            withContext(Dispatchers.IO) { db.sosHistoryDao().clearAll() }
                                        }
                                    }
                                }
                            ) {
                                Text(if (isPersian) "پاک کردن" else "Clear")
                            }
                        }
                        history.take(15).forEachIndexed { idx, event ->
                            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            val srcLabel = when (event.triggerSource) {
                                SosTriggerSource.WIDGET_HOLD -> if (isPersian) "ویجت" else "Widget"
                                SosTriggerSource.IN_APP_HOLD -> if (isPersian) "داخل برنامه" else "In-app"
                                SosTriggerSource.SMS_KEYWORD_AUTO_REPLY -> if (isPersian) "کد پیامکی" else "Keyword"
                            }
                            val statusLabel = when (event.status) {
                                SosDeliveryStatus.SENT_FRESH -> if (isPersian) "دقیق ارسال شد" else "Sent"
                                SosDeliveryStatus.SENT_LAST_KNOWN -> if (isPersian) "آخرین موقعیت" else "Last known"
                                SosDeliveryStatus.FAILED -> if (isPersian) "ناموفق" else "Failed"
                                SosDeliveryStatus.RATE_LIMITED -> if (isPersian) "فاصله زمانی" else "Cooldown"
                            }
                            val timeStr = SimpleDateFormat("HH:mm MM/dd", Locale.US).format(Date(event.timestampMillis))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "$srcLabel • $statusLabel",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (event.status == SosDeliveryStatus.FAILED) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                    val meta = buildList {
                                        add(PhoneNumberUtilsExt.localizeDigits(timeStr, isPersian))
                                        event.accuracyMeters?.let {
                                            add("±${PhoneNumberUtilsExt.localizeDigits(it.roundToInt().toString(), isPersian)}m")
                                        }
                                        if (event.batteryPercent in 0..100) {
                                            add("${PhoneNumberUtilsExt.localizeDigits(event.batteryPercent.toString(), isPersian)}%")
                                        }
                                    }.joinToString(" • ")
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (event.note.isNotBlank()) {
                                        Text(
                                            text = event.note,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                if (event.latitude != null && event.longitude != null) {
                                    IconButton(
                                        onClick = {
                                            com.example.sos.SosLocationProvider.openInAnyMapApp(
                                                context = context,
                                                latitude = event.latitude,
                                                longitude = event.longitude,
                                                isPersian = isPersian
                                            )
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Map,
                                            contentDescription = if (isPersian) "باز کردن نقشه" else "Open map",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (embeddedInSettings) {
        bodyContent(modifier)
    } else {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = if (isPersian) "ایمنی و ارسال موقعیت (SOS)" else "Safety & SOS Location",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isPersian) {
                                    "ویژه کودکان، سالمندان و مراقبت خانواده"
                                } else {
                                    "Family protection for kids & seniors"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
        ) { innerPadding ->
            bodyContent(Modifier.padding(innerPadding))
        }
    }

    if (showContactDialog) {
        AddEditEmergencyContactDialog(
            initial = editingContact,
            deviceContacts = deviceContacts,
            isPersian = isPersian,
            onSave = { name, phone, isPrimary, includeManual, allowKeyword ->
                scope.launch {
                    withContext(Dispatchers.IO) {
                        val dao = db.emergencyContactDao()
                        if (isPrimary) dao.clearAllPrimary()
                        dao.upsert(
                            EmergencyContact(
                                id = editingContact?.id ?: 0L,
                                name = name,
                                phoneNumber = phone,
                                matchKey = PhoneNumberUtilsExt.matchKey(phone),
                                isPrimary = isPrimary,
                                includeInManualSos = includeManual,
                                allowKeywordRequest = allowKeyword,
                                sortOrder = editingContact?.sortOrder ?: contacts.size,
                                createdAtMillis = editingContact?.createdAtMillis ?: System.currentTimeMillis()
                            ).toEntity()
                        )
                    }
                    SosAppWidgetProvider.updateAllWidgets(context)
                    showContactDialog = false
                    editingContact = null
                }
            },
            onDismiss = {
                showContactDialog = false
                editingContact = null
            }
        )
    }

    if (showMedicalDialog) {
        EditMedicalCardDialog(
            initial = settings.medicalCard,
            isPersian = isPersian,
            onSave = { card ->
                scope.launch {
                    sosPrefsRepo.saveMedicalCard(card)
                    showMedicalDialog = false
                    onFeedback(if (isPersian) "کارت پزشکی ذخیره شد" else "Medical card saved")
                }
            },
            onDismiss = { showMedicalDialog = false }
        )
    }

    if (showKeywordDialog) {
        KeywordSettingsDialog(
            initialKeyword = settings.secretKeyword,
            initialCooldownSeconds = settings.cooldownSeconds,
            initialCustomHeader = settings.customHeaderMessage,
            isPersian = isPersian,
            onSave = { kw, cd, hdr ->
                scope.launch {
                    sosPrefsRepo.updateSecretKeyword(kw)
                    sosPrefsRepo.updateCooldownSeconds(cd)
                    sosPrefsRepo.updateCustomHeaderMessage(hdr)
                    showKeywordDialog = false
                    onFeedback(if (isPersian) "تنظیمات کد امنیتی ذخیره شد" else "Keyword settings saved")
                }
            },
            onDismiss = { showKeywordDialog = false }
        )
    }

    if (showBgDisclosure) {
        BackgroundLocationDisclosureDialog(
            isPersian = isPersian,
            onAccept = {
                showBgDisclosure = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    bgPermLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                }
            },
            onDismiss = { showBgDisclosure = false }
        )
    }

    pinDialogMode?.let { mode ->
        SosPinDialog(
            mode = mode,
            isPersian = isPersian,
            onVerifyPin = { sosPrefsRepo.verifyPin(it) },
            onSuccess = { pin ->
                pinDialogMode = null
                when (mode) {
                    SosPinMode.VERIFY -> {
                        pendingPinAction?.invoke()
                        pendingPinAction = null
                    }
                    SosPinMode.SETUP -> {
                        scope.launch {
                            sosPrefsRepo.setPin(pin)
                            onFeedback(if (isPersian) "قفل رمزدار فعال شد" else "PIN lock enabled")
                        }
                    }
                    SosPinMode.REMOVE -> {
                        scope.launch {
                            sosPrefsRepo.clearPin()
                            onFeedback(if (isPersian) "قفل رمزدار حذف شد" else "PIN lock removed")
                        }
                    }
                }
            },
            onDismiss = {
                pinDialogMode = null
                pendingPinAction = null
            }
        )
    }
}
