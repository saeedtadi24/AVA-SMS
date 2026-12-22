package com.example.sos

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import com.example.R
import com.example.data.local.AvaSmsDatabase
import com.example.data.local.PreferencesRepository
import com.example.ui.sos.SosTriggerActivity
import com.example.ui.sos.SosWidgetConfigureActivity
import com.example.util.PhoneNumberUtilsExt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SosAppWidgetProvider : AppWidgetProvider() {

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
                appWidgetIds.forEach { dao.deleteById(it) }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val EXTRA_WIDGET_ID = "extra_app_widget_id"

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

            val actionLabel = if (isPersian) "نگه‌داشتن ۲ث و ارسال" else "Hold 2s to Send"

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
                    append(if (isPersian) "گیرنده: ${targetContacts.first().name}" else "To: ${targetContacts.first().name}")
                } else {
                    val count = PhoneNumberUtilsExt.localizeDigits(targetContacts.size.toString(), isPersian)
                    append(if (isPersian) "$count گیرنده تنظیم شده" else "$count contacts ready")
                }
            }

            val views = RemoteViews(context.packageName, R.layout.widget_sos_layout)
            views.setTextViewText(R.id.sos_widget_title, title)
            views.setTextViewText(R.id.sos_widget_action_label, actionLabel)
            views.setTextViewText(R.id.sos_widget_subtitle, subtitle)

            val triggerIntent = Intent(context, SosTriggerActivity::class.java).apply {
                putExtra(EXTRA_WIDGET_ID, appWidgetId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val triggerPi = PendingIntent.getActivity(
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
