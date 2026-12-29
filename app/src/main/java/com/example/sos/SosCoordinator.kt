package com.example.sos

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.R
import com.example.data.local.AvaSmsDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.toEntity
import com.example.model.SosDeliveryStatus
import com.example.model.SosHistoryEvent
import com.example.model.SosSendProgress
import com.example.model.SosTriggerSource
import com.example.sms.SmsSender
import com.example.ui.sos.SosTriggerActivity
import com.example.util.PhoneNumberUtilsExt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

object SosCoordinator {

    const val CHANNEL_ID_SOS = "ava_sos_location_channel"
    const val NOTIFICATION_ID_FGS = 4101
    const val NOTIFICATION_ID_STATUS = 4102

    private val _progress = MutableStateFlow<SosSendProgress>(SosSendProgress.Idle)
    val progress: StateFlow<SosSendProgress> = _progress.asStateFlow()

    private val lastKeywordReplyByKey = ConcurrentHashMap<String, Long>()

    fun resetProgress() {
        _progress.value = SosSendProgress.Idle
    }

    fun canReplyToKeyword(senderKey: String, cooldownSeconds: Int): Boolean {
        val now = System.currentTimeMillis()
        val last = lastKeywordReplyByKey[senderKey] ?: return true
        return (now - last) >= (cooldownSeconds.coerceAtLeast(30) * 1000L)
    }

    fun markKeywordReplied(senderKey: String) {
        lastKeywordReplyByKey[senderKey] = System.currentTimeMillis()
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_ID_SOS) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID_SOS,
            context.getString(R.string.notification_channel_sos_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_sos_desc)
            enableVibration(true)
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    fun buildOngoingNotification(context: Context, isPersian: Boolean) =
        NotificationCompat.Builder(context, CHANNEL_ID_SOS)
            .setSmallIcon(R.drawable.ic_sos_location)
            .setContentTitle(if (isPersian) "در حال دریافت موقعیت مکانی اضطراری" else "Acquiring SOS location")
            .setContentText(if (isPersian) "لطفاً چند لحظه صبر کنید..." else "Finding the most accurate GPS fix...")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()

    const val EXTRA_PROMPT_ENABLE_GPS = "extra_prompt_enable_gps"

    fun showStatusNotification(
        context: Context,
        title: String,
        body: String,
        openTriggerOnTap: Boolean = false,
        promptEnableGps: Boolean = false
    ) {
        ensureChannel(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val tapIntent = if (openTriggerOnTap) {
            Intent(context, SosTriggerActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                if (promptEnableGps) putExtra(EXTRA_PROMPT_ENABLE_GPS, true)
            }
        } else {
            null
        }
        val pi = tapIntent?.let {
            PendingIntent.getActivity(
                context,
                NOTIFICATION_ID_STATUS,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val notif = NotificationCompat.Builder(context, CHANNEL_ID_SOS)
            .setSmallIcon(R.drawable.ic_sos_location)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .apply { if (pi != null) setContentIntent(pi) }
            .build()
        runCatching { nm.notify(NOTIFICATION_ID_STATUS, notif) }
    }

    suspend fun executeDispatch(
        context: Context,
        source: SosTriggerSource,
        widgetId: Int = -1,
        requesterAddress: String = "",
        useCachedOnly: Boolean = false
    ) {
        val db = AvaSmsDatabase.getInstance(context)
        val sosPrefs = SosPreferencesRepository(context).getSettingsSync()
        val (isPersian, _) = runCatching {
            PreferencesRepository(context).readNotificationConfig()
        }.getOrDefault(true to false)

        val recipients = resolveRecipients(context, db, source, widgetId, requesterAddress)
        if (recipients.isEmpty()) {
            val errFa = "هیچ مخاطب اضطراری فعالی ثبت نشده است."
            val errEn = "No active emergency contacts configured."
            if (source != SosTriggerSource.SMS_KEYWORD_AUTO_REPLY) {
                _progress.value = SosSendProgress.Error(errFa, errEn)
            }
            recordHistory(
                db = db,
                source = source,
                requester = requesterAddress,
                fix = null,
                battery = SosLocationProvider.readBatteryPercent(context),
                recipientCount = 0,
                status = SosDeliveryStatus.FAILED,
                note = errFa
            )
            return
        }

        if (source != SosTriggerSource.SMS_KEYWORD_AUTO_REPLY) {
            _progress.value = SosSendProgress.Locating
        }

        val gpsInitiallyOff = !SosPermissionHelper.isLocationServiceEnabled(context)
        val didAcquireTempGps = if (!useCachedOnly && gpsInitiallyOff) {
            SosGpsController.beginTemporaryGpsSessionIfNeeded(
                context = context,
                autoToggleEnabled = sosPrefs.autoToggleGps,
                waitTimeoutMs = 3_500L
            )
        } else {
            false
        }
        val gpsStillOff = !SosPermissionHelper.isLocationServiceEnabled(context)

        try {
            val fix = if (useCachedOnly || gpsStillOff) {
                SosLocationProvider.getCachedLocation(context)
            } else {
                val timeoutMs = if (didAcquireTempGps) 20_000L else 15_000L
                SosLocationProvider.acquireBestLocation(context, timeoutMs = timeoutMs)
            }
            val battery = SosLocationProvider.readBatteryPercent(context)

            if (fix == null) {
                val errFa = if (gpsStillOff) {
                    "GPS خاموش است و دسترسی روشن‌کردن خودکار آن وجود ندارد. برای ارسال دقیق، GPS را روشن کنید."
                } else {
                    "دریافت موقعیت مکانی ممکن نشد. GPS و مجوز موقعیت را بررسی کنید."
                }
                val errEn = if (gpsStillOff) {
                    "GPS is off and auto-toggle permission is not granted. Turn on GPS for accurate location."
                } else {
                    "Could not get location. Check GPS and location permission."
                }
                if (source != SosTriggerSource.SMS_KEYWORD_AUTO_REPLY) {
                    _progress.value = SosSendProgress.Error(errFa, errEn)
                }
                showStatusNotification(
                    context = context,
                    title = if (isPersian) "خطا در ارسال موقعیت" else "Location send failed",
                    body = if (isPersian) errFa else errEn,
                    openTriggerOnTap = true,
                    promptEnableGps = gpsStillOff
                )
                recordHistory(
                    db = db,
                    source = source,
                    requester = requesterAddress,
                    fix = null,
                    battery = battery,
                    recipientCount = recipients.size,
                    status = SosDeliveryStatus.FAILED,
                    note = if (isPersian) errFa else errEn
                )
                return
            }

            if (source != SosTriggerSource.SMS_KEYWORD_AUTO_REPLY) {
                _progress.value = SosSendProgress.Sending(
                    recipientCount = recipients.size,
                    accuracyMeters = fix.accuracyMeters,
                    isFreshFix = fix.isFresh
                )
            }

            val smsBody = SosLocationProvider.formatSosSmsBody(
                fix = fix,
                batteryPercent = battery,
                personName = sosPrefs.medicalCard.fullName,
                customHeader = sosPrefs.customHeaderMessage,
                isRemoteQuery = source == SosTriggerSource.SMS_KEYWORD_AUTO_REPLY,
                isPersian = isPersian
            )

            var successCount = 0
            recipients.forEach { phone ->
                val result = SmsSender.sendSms(context, phone, smsBody)
                if (result.isSuccess) successCount++
            }

            val now = System.currentTimeMillis()
            val finalStatus = when {
                successCount == 0 -> SosDeliveryStatus.FAILED
                fix.isFresh -> SosDeliveryStatus.SENT_FRESH
                else -> SosDeliveryStatus.SENT_LAST_KNOWN
            }

            recordHistory(
                db = db,
                source = source,
                requester = requesterAddress,
                fix = fix,
                battery = battery,
                recipientCount = successCount,
                status = finalStatus,
                note = buildString {
                    if (successCount != recipients.size) append("Sent $successCount/${recipients.size}")
                    if (didAcquireTempGps) {
                        if (isNotEmpty()) append(" • ")
                        append(if (isPersian) "GPS خودکار روشن و خاموش شد" else "GPS auto-toggled")
                    } else if (gpsStillOff) {
                        if (isNotEmpty()) append(" • ")
                        append(if (isPersian) "GPS خاموش بود" else "GPS was off")
                    }
                }
            )

            if (source == SosTriggerSource.SMS_KEYWORD_AUTO_REPLY && requesterAddress.isNotBlank()) {
                val key = PhoneNumberUtilsExt.matchKey(requesterAddress)
                if (key.isNotBlank()) markKeywordReplied(key)
            }

            val statusLabel = when {
                successCount == 0 -> if (isPersian) "خطا در ارسال" else "Send failed"
                fix.isFresh -> if (isPersian) "موقعیت ارسال شد" else "Location sent"
                else -> if (isPersian) "آخرین موقعیت ارسال شد" else "Last known sent"
            }

            if (widgetId > 0) {
                db.sosWidgetDao().updateLastSent(widgetId, now, statusLabel)
            } else {
                db.sosWidgetDao().updateAllLastSent(now, statusLabel)
            }
            SosAppWidgetProvider.updateAllWidgets(context)

            if (successCount > 0) {
                if (source != SosTriggerSource.SMS_KEYWORD_AUTO_REPLY) {
                    _progress.value = SosSendProgress.Success(
                        recipientCount = successCount,
                        isLastKnownFallback = !fix.isFresh,
                        accuracyMeters = fix.accuracyMeters,
                        batteryPercent = battery,
                        latitude = fix.latitude,
                        longitude = fix.longitude
                    )
                }
                val title = if (source == SosTriggerSource.SMS_KEYWORD_AUTO_REPLY) {
                    if (isPersian) "پاسخ خودکار موقعیت ارسال شد" else "Auto location reply sent"
                } else {
                    statusLabel
                }
                val msg = buildString {
                    if (isPersian) {
                        append("برای ${PhoneNumberUtilsExt.toPersianDigits(successCount.toString())} مخاطب ارسال شد.")
                        if (didAcquireTempGps) append(" (GPS خودکار روشن و دوباره خاموش شد)")
                        else if (gpsStillOff) append(" (GPS خاموش بود؛ آخرین موقعیت ارسال شد)")
                    } else {
                        append("Sent to $successCount contact(s).")
                        if (didAcquireTempGps) append(" (GPS auto-enabled and turned back off)")
                        else if (gpsStillOff) append(" (GPS was off; sent last known fix)")
                    }
                }
                showStatusNotification(
                    context = context,
                    title = title,
                    body = msg,
                    openTriggerOnTap = gpsStillOff,
                    promptEnableGps = gpsStillOff
                )
            } else {
                val errFa = "ارسال پیامک ممکن نشد. مجوز پیامک یا آنتن‌دهی را بررسی کنید."
                val errEn = "Failed to send SMS. Check SMS permission or signal."
                if (source != SosTriggerSource.SMS_KEYWORD_AUTO_REPLY) {
                    _progress.value = SosSendProgress.Error(errFa, errEn)
                }
                showStatusNotification(
                    context = context,
                    title = if (isPersian) "خطا در ارسال پیامک" else "SMS send failed",
                    body = if (isPersian) errFa else errEn,
                    openTriggerOnTap = true
                )
            }
        } finally {
            if (didAcquireTempGps) {
                SosGpsController.endTemporaryGpsSession(context, restoreDelayMs = 600L)
            }
        }
    }

    private suspend fun resolveRecipients(
        context: Context,
        db: AvaSmsDatabase,
        source: SosTriggerSource,
        widgetId: Int,
        requesterAddress: String
    ): List<String> {
        if (source == SosTriggerSource.SMS_KEYWORD_AUTO_REPLY) {
            val clean = PhoneNumberUtilsExt.sanitizeForSmsSend(requesterAddress)
            return if (PhoneNumberUtilsExt.isSendableSmsAddress(clean)) listOf(clean) else emptyList()
        }

        val allContacts = db.emergencyContactDao().getAllSync()
        if (widgetId > 0) {
            val widgetCfg = db.sosWidgetDao().getById(widgetId)?.toDomain()
            if (widgetCfg != null && widgetCfg.selectedContactIds.isNotEmpty()) {
                val chosen = allContacts
                    .filter { it.id in widgetCfg.selectedContactIds }
                    .map { it.phoneNumber }
                    .distinct()
                if (chosen.isNotEmpty()) return chosen
            }
        }
        return allContacts
            .filter { it.includeInManualSos }
            .map { it.phoneNumber }
            .distinct()
    }

    private suspend fun recordHistory(
        db: AvaSmsDatabase,
        source: SosTriggerSource,
        requester: String,
        fix: LocationFixResult?,
        battery: Int,
        recipientCount: Int,
        status: SosDeliveryStatus,
        note: String
    ) {
        runCatching {
            db.sosHistoryDao().insert(
                SosHistoryEvent(
                    triggerSource = source,
                    requesterAddress = requester,
                    latitude = fix?.latitude,
                    longitude = fix?.longitude,
                    accuracyMeters = fix?.accuracyMeters,
                    batteryPercent = battery,
                    recipientCount = recipientCount,
                    status = status,
                    note = note,
                    timestampMillis = System.currentTimeMillis()
                ).toEntity()
            )
        }
    }
}
