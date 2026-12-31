package com.example.sos

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import com.example.R
import com.example.data.local.AvaSmsDatabase
import com.example.data.local.PreferencesRepository
import com.example.model.SosTriggerSource
import com.example.ui.sos.SosWidgetConfigureActivity
import com.example.util.PhoneNumberUtilsExt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class SosAppWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == ACTION_WIDGET_TRIGGER_COUNTDOWN || action == ACTION_WIDGET_CANCEL_COUNTDOWN) {
            val widgetId = intent.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID
            )
            if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return

            if (action == ACTION_WIDGET_CANCEL_COUNTDOWN) {
                cancelledWidgetIds.add(widgetId)
                activeWidgetIds.remove(widgetId)
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        updateWidget(
                            context = context.applicationContext,
                            appWidgetManager = AppWidgetManager.getInstance(context),
                            appWidgetId = widgetId
                        )
                    } finally {
                        pendingResult.finish()
                    }
                }
                return
            }

            // Avoid double-starting if a countdown is already animating on this widget
            if (!activeWidgetIds.add(widgetId)) return
            cancelledWidgetIds.remove(widgetId)

            val startedService = SosLocationService.startWidgetCountdown(context, widgetId)
            if (!startedService) {
                // Fallback for restricted OEM builds where startForegroundService is denied
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val completed = runWidgetCountdownAnimation(context.applicationContext, widgetId)
                        if (completed) {
                            SosCoordinator.executeDispatch(
                                context = context.applicationContext,
                                source = SosTriggerSource.WIDGET_HOLD,
                                widgetId = widgetId,
                                useCachedOnly = !SosPermissionHelper.hasForegroundLocation(context)
                            )
                        }
                    } finally {
                        activeWidgetIds.remove(widgetId)
                        cancelledWidgetIds.remove(widgetId)
                        updateWidget(
                            context = context.applicationContext,
                            appWidgetManager = AppWidgetManager.getInstance(context),
                            appWidgetId = widgetId
                        )
                        pendingResult.finish()
                    }
                }
            }
            return
        }
        super.onReceive(context, intent)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                appWidgetIds.forEach { widgetId ->
                    updateWidget(context, appWidgetManager, widgetId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = AvaSmsDatabase.getInstance(context).sosWidgetDao()
                appWidgetIds.forEach {
                    cancelledWidgetIds.add(it)
                    activeWidgetIds.remove(it)
                    dao.deleteById(it)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val EXTRA_WIDGET_ID = "extra_app_widget_id"
        const val ACTION_WIDGET_TRIGGER_COUNTDOWN = "com.example.sos.ACTION_WIDGET_TRIGGER_COUNTDOWN"
        const val ACTION_WIDGET_CANCEL_COUNTDOWN = "com.example.sos.ACTION_WIDGET_CANCEL_COUNTDOWN"

        private val activeWidgetIds = ConcurrentHashMap.newKeySet<Int>()
        private val cancelledWidgetIds = ConcurrentHashMap.newKeySet<Int>()

        fun isCancelled(widgetId: Int): Boolean = cancelledWidgetIds.contains(widgetId)

        fun clearCountdownState(widgetId: Int) {
            activeWidgetIds.remove(widgetId)
            cancelledWidgetIds.remove(widgetId)
        }

        fun canRequestPinWidget(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            val awm = context.getSystemService(AppWidgetManager::class.java) ?: return false
            return runCatching { awm.isRequestPinAppWidgetSupported }.getOrDefault(false)
        }

        fun requestPinWidget(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            val awm = context.getSystemService(AppWidgetManager::class.java) ?: return false
            if (!awm.isRequestPinAppWidgetSupported) return false
            val provider = ComponentName(context, SosAppWidgetProvider::class.java)
            return runCatching {
                awm.requestPinAppWidget(provider, null, null)
            }.getOrDefault(false)
        }

        fun updateAllWidgets(context: Context) {
            val awm = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, SosAppWidgetProvider::class.java)
            val ids = runCatching { awm.getAppWidgetIds(component) }.getOrDefault(intArrayOf())
            if (ids.isEmpty()) return
            CoroutineScope(Dispatchers.IO).launch {
                ids.forEach { id -> updateWidget(context, awm, id) }
            }
        }

        /**
         * Animates the 2-second countdown ProgressBar directly on the widget.
         * Returns true if it completed without the user tapping Cancel.
         */
        suspend fun runWidgetCountdownAnimation(
            context: Context,
            appWidgetId: Int,
            durationMs: Long = 2_000L
        ): Boolean {
            val awm = AppWidgetManager.getInstance(context)
            val db = AvaSmsDatabase.getInstance(context)
            val (isPersian, _) = runCatching {
                PreferencesRepository(context).readNotificationConfig()
            }.getOrDefault(true to false)
            val title = db.sosWidgetDao().getById(appWidgetId)?.label?.takeIf { it.isNotBlank() }
                ?: if (isPersian) "موقعیت اضطراری" else "SOS Location"

            val steps = 16
            val stepDelayMs = durationMs / steps
            for (i in 0..steps) {
                if (isCancelled(appWidgetId)) return false
                val progress = ((i * 100) / steps).coerceIn(0, 100)
                val remainingMs = ((steps - i) * stepDelayMs).coerceAtLeast(0L)
                val remainingSec = remainingMs / 1000.0
                val secText = String.format(Locale.US, "%.1f", remainingSec)
                val label = if (i < steps) {
                    if (isPersian) {
                        "در حال ارسال... ${PhoneNumberUtilsExt.toPersianDigits(secText)} ثانیه"
                    } else {
                        "Sending in ${secText}s..."
                    }
                } else {
                    if (isPersian) "در حال دریافت GPS و ارسال..." else "Getting GPS & sending..."
                }
                updateWidgetCountdownFrame(
                    context = context,
                    appWidgetManager = awm,
                    appWidgetId = appWidgetId,
                    title = title,
                    statusLabel = label,
                    progress = progress,
                    showCancel = i < steps,
                    isPersian = isPersian
                )
                if (i < steps) {
                    delay(stepDelayMs)
                }
            }
            return !isCancelled(appWidgetId)
        }

        private fun updateWidgetCountdownFrame(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            title: String,
            statusLabel: String,
            progress: Int,
            showCancel: Boolean,
            isPersian: Boolean
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_sos_layout)
            views.setTextViewText(R.id.sos_widget_title, title)
            views.setViewVisibility(R.id.sos_widget_trigger_btn, View.GONE)
            views.setViewVisibility(R.id.sos_widget_countdown_box, View.VISIBLE)
            views.setTextViewText(R.id.sos_widget_countdown_text, statusLabel)
            views.setProgressBar(R.id.sos_widget_progress_bar, 100, progress, false)
            views.setViewVisibility(R.id.sos_widget_cancel_btn, if (showCancel) View.VISIBLE else View.GONE)
            views.setTextViewText(R.id.sos_widget_cancel_btn, if (isPersian) "لغو" else "Cancel")
            views.setTextViewText(
                R.id.sos_widget_subtitle,
                if (showCancel) {
                    if (isPersian) "برای جلوگیری از ارسال اشتباه «لغو» را بزنید" else "Tap Cancel to abort"
                } else {
                    if (isPersian) "لطفاً چند لحظه صبر کنید..." else "Please wait..."
                }
            )

            val cancelIntent = Intent(context, SosAppWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_CANCEL_COUNTDOWN
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            val cancelPi = PendingIntent.getBroadcast(
                context,
                appWidgetId * 10 + 3,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.sos_widget_cancel_btn, cancelPi)

            val configIntent = Intent(context, SosWidgetConfigureActivity::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val configPi = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 2,
                configIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.sos_widget_config_btn, configPi)

            runCatching { appWidgetManager.updateAppWidget(appWidgetId, views) }
        }

        suspend fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val db = AvaSmsDatabase.getInstance(context)
            val (isPersian, _) = runCatching {
                PreferencesRepository(context).readNotificationConfig()
            }.getOrDefault(true to false)

            val config = db.sosWidgetDao().getById(appWidgetId)?.toDomain()
            val allContacts = db.emergencyContactDao().getAllSync()
            val targetContacts = if (config != null && config.selectedContactIds.isNotEmpty()) {
                allContacts.filter { it.id in config.selectedContactIds }
            } else {
                allContacts.filter { it.includeInManualSos }
            }

            val title = config?.label?.takeIf { it.isNotBlank() }
                ?: if (isPersian) "موقعیت اضطراری" else "SOS Location"

            val actionLabel = if (isPersian) "ارسال موقعیت مکانی" else "Send SOS Location"

            val subtitle = buildString {
                if (config != null && config.lastSentAtMillis > 0L) {
                    val time = SimpleDateFormat("HH:mm", Locale.US).format(Date(config.lastSentAtMillis))
                    val localizedTime = PhoneNumberUtilsExt.localizeDigits(time, isPersian)
                    append(config.lastSentStatus.ifBlank { if (isPersian) "ارسال شد" else "Sent" })
                    append(" • ")
                    append(localizedTime)
                } else if (targetContacts.isEmpty()) {
                    append(if (isPersian) "برای تنظیم شماره، آیکون تنظیم را بزنید" else "Tap gear icon to add contacts")
                } else if (targetContacts.size == 1) {
                    val contactName = targetContacts.firstOrNull()?.name.orEmpty()
                    append(if (isPersian) "گیرنده: $contactName" else "To: $contactName")
                } else {
                    val count = PhoneNumberUtilsExt.localizeDigits(targetContacts.size.toString(), isPersian)
                    append(if (isPersian) "$count گیرنده تنظیم شده" else "$count contacts ready")
                }
            }

            val views = RemoteViews(context.packageName, R.layout.widget_sos_layout)
            views.setViewVisibility(R.id.sos_widget_trigger_btn, View.VISIBLE)
            views.setViewVisibility(R.id.sos_widget_countdown_box, View.GONE)
            views.setTextViewText(R.id.sos_widget_title, title)
            views.setTextViewText(R.id.sos_widget_action_label, actionLabel)
            views.setTextViewText(R.id.sos_widget_subtitle, subtitle)

            // Direct broadcast triggers 2-second animation right inside the widget (NO Activity opened!)
            val triggerIntent = Intent(context, SosAppWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_TRIGGER_COUNTDOWN
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            val triggerPi = PendingIntent.getBroadcast(
                context,
                appWidgetId * 10 + 1,
                triggerIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.sos_widget_trigger_btn, triggerPi)

            val configIntent = Intent(context, SosWidgetConfigureActivity::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val configPi = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 2,
                configIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.sos_widget_config_btn, configPi)

            runCatching { appWidgetManager.updateAppWidget(appWidgetId, views) }
        }
    }
}
