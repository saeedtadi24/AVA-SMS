package com.example.ui.sos

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AvaSmsDatabase
import com.example.data.local.PreferencesRepository
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.EmergencyContact
import com.example.model.SosSendProgress
import com.example.model.SosSettings
import com.example.model.SosTriggerSource
import com.example.sos.SosAppWidgetProvider
import com.example.sos.SosCoordinator
import com.example.sos.SosGpsController
import com.example.sos.SosLocationService
import com.example.sos.SosPermissionHelper
import com.example.sos.SosPreferencesRepository
import com.example.ui.theme.AvaSmsTheme
import com.example.util.EnStrings
import com.example.util.FaStrings
import com.example.util.LocalAppStrings
import com.example.util.PhoneNumberUtilsExt
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Full-screen Hold-to-Send (2s) SOS activity launched from the Home Screen Widget.
 * Works cleanly over the lock screen across Android 8 through Android 16 and always displays
 * the Emergency Medical Card + primary caregiver dial action without requiring a PIN.
 */
class SosTriggerActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableLockScreenVisibility()
        enableEdgeToEdge()
        SosCoordinator.resetProgress()

        val widgetId = intent?.getIntExtra(SosAppWidgetProvider.EXTRA_WIDGET_ID, -1) ?: -1
        val promptEnableGps = intent?.getBooleanExtra(SosCoordinator.EXTRA_PROMPT_ENABLE_GPS, false) ?: false
        val prefsRepo = PreferencesRepository(this)
        val sosPrefsRepo = SosPreferencesRepository(this)
        val db = AvaSmsDatabase.getInstance(this)

        setContent {
            val prefs by prefsRepo.preferencesFlow.collectAsStateWithLifecycle(initialValue = null)
            val sosSettings by sosPrefsRepo.settingsFlow.collectAsStateWithLifecycle(initialValue = SosSettings())
            val allContacts by db.emergencyContactDao().observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
            val progress by SosCoordinator.progress.collectAsStateWithLifecycle()

            var widgetTitle by remember { mutableStateOf("") }
            var widgetContactIds by remember { mutableStateOf<List<Long>>(emptyList()) }

            LaunchedEffect(widgetId) {
                if (widgetId > 0) {
                    val cfg = db.sosWidgetDao().getById(widgetId)?.toDomain()
                    if (cfg != null) {
                        widgetTitle = cfg.label
                        widgetContactIds = cfg.selectedContactIds
                    }
                }
            }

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

            val recipients = remember(allContacts, widgetContactIds) {
                val mapped = allContacts.map { it.toDomain() }
                if (widgetContactIds.isNotEmpty()) {
                    mapped.filter { it.id in widgetContactIds }.ifEmpty {
                        mapped.filter { it.includeInManualSos }
                    }
                } else {
                    mapped.filter { it.includeInManualSos }
                }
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
                    SosTriggerContent(
                        isPersian = isPersian,
                        widgetId = widgetId,
                        widgetTitle = widgetTitle,
                        promptEnableGpsOnOpen = promptEnableGps,
                        recipients = recipients,
                        allContacts = allContacts.map { it.toDomain() },
                        sosSettings = sosSettings,
                        progress = progress,
                        onClose = { finish() }
                    )
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun enableLockScreenVisibility() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SosTriggerContent(
    isPersian: Boolean,
    widgetId: Int,
    widgetTitle: String,
    promptEnableGpsOnOpen: Boolean,
    recipients: List<EmergencyContact>,
    allContacts: List<EmergencyContact>,
    sosSettings: SosSettings,
    progress: SosSendProgress,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    var permStatus by remember { mutableStateOf(SosPermissionHelper.checkStatus(context)) }
    var sendAfterGpsEnabled by remember { mutableStateOf(false) }

    val dispatchNow: () -> Unit = {
        SosLocationService.startManual(
            context = context,
            source = if (widgetId > 0) SosTriggerSource.WIDGET_HOLD else SosTriggerSource.IN_APP_HOLD,
            widgetId = widgetId
        )
    }

    val gpsResolutionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        permStatus = SosPermissionHelper.checkStatus(context)
        val shouldSend = sendAfterGpsEnabled
        sendAfterGpsEnabled = false
        if (result.resultCode == Activity.RESULT_OK && shouldSend) {
            dispatchNow()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permStatus = SosPermissionHelper.checkStatus(context)
    }

    LaunchedEffect(promptEnableGpsOnOpen) {
        if (promptEnableGpsOnOpen && activity != null && !SosPermissionHelper.isLocationServiceEnabled(context)) {
            sendAfterGpsEnabled = recipients.isNotEmpty()
            SosGpsController.promptEnableLocationDialog(
                activity = activity,
                onAlreadyEnabled = {
                    if (sendAfterGpsEnabled) {
                        sendAfterGpsEnabled = false
                        dispatchNow()
                    }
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
        }
    }

    val primaryCaregiver = remember(allContacts) {
        allContacts.firstOrNull { it.isPrimary } ?: allContacts.firstOrNull()
    }

    val startSend: () -> Unit = {
        permStatus = SosPermissionHelper.checkStatus(context)
        if (!permStatus.hasForegroundLocation || !permStatus.hasSendSmsPermission) {
            val req = buildList {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
                add(Manifest.permission.SEND_SMS)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            permissionLauncher.launch(req)
        } else if (!permStatus.isLocationEnabled && !(sosSettings.autoToggleGps && permStatus.hasAutoToggleGpsPermission)) {
            if (activity != null) {
                sendAfterGpsEnabled = true
                SosGpsController.promptEnableLocationDialog(
                    activity = activity,
                    onAlreadyEnabled = {
                        sendAfterGpsEnabled = false
                        dispatchNow()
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
            dispatchNow()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
    ) { innerPadding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .widthIn(max = 520.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = widgetTitle.ifBlank {
                            if (isPersian) "ارسال اضطراری موقعیت" else "Emergency Location (SOS)"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isPersian) {
                            "برای ارسال موقعیت دقیق، دکمه را ۲ ثانیه نگه دارید"
                        } else {
                            "Hold the button for 2 seconds to send your location"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("sos_trigger_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = if (isPersian) "بستن" else "Close"
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (recipients.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    recipients.forEach { contact ->
                        AssistChip(
                            onClick = {},
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.LocationOn,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(contact.name) }
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isPersian) {
                                "هنوز مخاطب اضطراری اضافه نشده است. از تب ایمنی داخل برنامه شماره اضافه کنید."
                            } else {
                                "No emergency contacts configured yet. Add contacts in the SOS tab."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            HoldToSendButton(
                isPersian = isPersian,
                progressState = progress,
                enabled = recipients.isNotEmpty(),
                onConfirmed = startSend
            )

            Spacer(modifier = Modifier.height(16.dp))

            when (progress) {
                is SosSendProgress.Success -> {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(14.dp)
                        ) {
                            val accText = progress.accuracyMeters?.let {
                                "±${PhoneNumberUtilsExt.localizeDigits(it.roundToInt().toString(), isPersian)}" +
                                    if (isPersian) " متر" else "m"
                            }.orEmpty()
                            val batText = if (progress.batteryPercent in 0..100) {
                                "${PhoneNumberUtilsExt.localizeDigits(progress.batteryPercent.toString(), isPersian)}%"
                            } else ""
                            Text(
                                text = if (isPersian) {
                                    "پیامک موقعیت برای ${PhoneNumberUtilsExt.toPersianDigits(progress.recipientCount.toString())} مخاطب ارسال شد"
                                } else {
                                    "Location SMS sent to ${progress.recipientCount} contact(s)"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                textAlign = TextAlign.Center
                            )
                            if (progress.isLastKnownFallback) {
                                Text(
                                    text = if (isPersian) {
                                        "(به دلیل ضعف سیگنال GPS از آخرین موقعیت ذخیره‌شده استفاده شد)"
                                    } else {
                                        "(Used last known location due to weak GPS signal)"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                    textAlign = TextAlign.Center
                                )
                            }
                            if (accText.isNotBlank() || batText.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = listOfNotNull(
                                        accText.takeIf { it.isNotBlank() }?.let { if (isPersian) "دقت: $it" else "Accuracy: $it" },
                                        batText.takeIf { it.isNotBlank() }?.let { if (isPersian) "باتری: $it" else "Battery: $it" }
                                    ).joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        com.example.sos.SosLocationProvider.openInAnyMapApp(
                                            context = context,
                                            latitude = progress.latitude,
                                            longitude = progress.longitude,
                                            isPersian = isPersian
                                        )
                                    }
                                ) {
                                    Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isPersian) "نمایش روی نقشه" else "Open Map")
                                }
                                Button(onClick = { SosCoordinator.resetProgress() }) {
                                    Text(if (isPersian) "ارسال دوباره" else "Send Again")
                                }
                            }
                        }
                    }
                }
                is SosSendProgress.Error -> {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Text(
                                text = if (isPersian) progress.messageFa else progress.messageEn,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(onClick = startSend) {
                                Text(if (isPersian) "تلاش مجدد" else "Retry")
                            }
                        }
                    }
                }
                else -> Unit
            }

            Spacer(modifier = Modifier.height(22.dp))

            MedicalCardView(
                card = sosSettings.medicalCard,
                isPersian = isPersian,
                fallbackCaregiverName = primaryCaregiver?.name.orEmpty(),
                fallbackCaregiverPhone = primaryCaregiver?.phoneNumber.orEmpty()
            )
        }
    }
}
