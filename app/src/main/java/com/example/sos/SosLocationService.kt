package com.example.sos

import android.app.Service
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.data.local.PreferencesRepository
import com.example.model.SosTriggerSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Short-lived Foreground Service with foregroundServiceType="location" for running the in-widget
 * 2-second animated countdown, acquiring accurate GPS fixes, and dispatching SOS SMS messages
 * reliably across Android 8 through Android 16.
 */
class SosLocationService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_SEND_MANUAL
        val widgetId = intent?.getIntExtra(EXTRA_WIDGET_ID, -1) ?: -1
        val requesterAddress = intent?.getStringExtra(EXTRA_REQUESTER_ADDRESS).orEmpty()
        val source = intent?.getStringExtra(EXTRA_TRIGGER_SOURCE)
            ?.let { runCatching { SosTriggerSource.valueOf(it) }.getOrNull() }
            ?: when (action) {
                ACTION_REMOTE_QUERY -> SosTriggerSource.SMS_KEYWORD_AUTO_REPLY
                ACTION_WIDGET_COUNTDOWN -> SosTriggerSource.WIDGET_HOLD
                else -> SosTriggerSource.IN_APP_HOLD
            }

        // Android 14-16 requires location permission granted before calling startForeground(location)
        if (!SosPermissionHelper.hasForegroundLocation(this)) {
            serviceScope.launch {
                try {
                    if (action == ACTION_WIDGET_COUNTDOWN && widgetId > 0) {
                        val completed = SosAppWidgetProvider.runWidgetCountdownAnimation(applicationContext, widgetId)
                        if (!completed) return@launch
                    }
                    SosCoordinator.executeDispatch(
                        context = applicationContext,
                        source = source,
                        widgetId = widgetId,
                        requesterAddress = requesterAddress,
                        useCachedOnly = true
                    )
                } finally {
                    if (widgetId > 0) {
                        SosAppWidgetProvider.clearCountdownState(widgetId)
                        SosAppWidgetProvider.updateWidget(
                            applicationContext,
                            AppWidgetManager.getInstance(applicationContext),
                            widgetId
                        )
                    }
                    stopSelf(startId)
                }
            }
            return START_NOT_STICKY
        }

        SosCoordinator.ensureChannel(this)
        val startedForeground = runCatching {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            } else {
                0
            }
            ServiceCompat.startForeground(
                this,
                SosCoordinator.NOTIFICATION_ID_FGS,
                SosCoordinator.buildOngoingNotification(this, isPersian = true),
                fgsType
            )
            true
        }.getOrDefault(false)

        acquireWakeLock()

        serviceScope.launch {
            try {
                runCatching {
                    val (isPersian, _) = PreferencesRepository(applicationContext).readNotificationConfig()
                    if (!isPersian && startedForeground) {
                        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
                        nm?.notify(
                            SosCoordinator.NOTIFICATION_ID_FGS,
                            SosCoordinator.buildOngoingNotification(applicationContext, isPersian = false)
                        )
                    }
                }

                if (action == ACTION_WIDGET_COUNTDOWN && widgetId > 0) {
                    val completed = SosAppWidgetProvider.runWidgetCountdownAnimation(applicationContext, widgetId)
                    if (!completed) return@launch
                }

                SosCoordinator.executeDispatch(
                    context = applicationContext,
                    source = source,
                    widgetId = widgetId,
                    requesterAddress = requesterAddress,
                    useCachedOnly = !startedForeground
                )
            } finally {
                if (widgetId > 0) {
                    SosAppWidgetProvider.clearCountdownState(widgetId)
                    SosAppWidgetProvider.updateWidget(
                        applicationContext,
                        AppWidgetManager.getInstance(applicationContext),
                        widgetId
                    )
                }
                releaseWakeLock()
                stopSelf(startId)
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "avasms:sos_location").apply {
            setReferenceCounted(false)
            runCatching { acquire(40_000L) }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    companion object {
        const val ACTION_SEND_MANUAL = "com.example.sos.ACTION_SEND_MANUAL"
        const val ACTION_WIDGET_COUNTDOWN = "com.example.sos.ACTION_WIDGET_COUNTDOWN"
        const val ACTION_REMOTE_QUERY = "com.example.sos.ACTION_REMOTE_QUERY"
        const val EXTRA_WIDGET_ID = "extra_widget_id"
        const val EXTRA_REQUESTER_ADDRESS = "extra_requester_address"
        const val EXTRA_TRIGGER_SOURCE = "extra_trigger_source"

        fun startWidgetCountdown(context: Context, widgetId: Int): Boolean {
            val intent = Intent(context, SosLocationService::class.java).apply {
                action = ACTION_WIDGET_COUNTDOWN
                putExtra(EXTRA_TRIGGER_SOURCE, SosTriggerSource.WIDGET_HOLD.name)
                putExtra(EXTRA_WIDGET_ID, widgetId)
            }
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
                true
            }.getOrDefault(false)
        }

        fun startManual(
            context: Context,
            source: SosTriggerSource,
            widgetId: Int = -1
        ): Boolean {
            val intent = Intent(context, SosLocationService::class.java).apply {
                action = ACTION_SEND_MANUAL
                putExtra(EXTRA_TRIGGER_SOURCE, source.name)
                putExtra(EXTRA_WIDGET_ID, widgetId)
            }
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
                true
            }.getOrDefault(false)
        }

        fun startRemoteQuery(context: Context, requesterAddress: String): Boolean {
            val intent = Intent(context, SosLocationService::class.java).apply {
                action = ACTION_REMOTE_QUERY
                putExtra(EXTRA_TRIGGER_SOURCE, SosTriggerSource.SMS_KEYWORD_AUTO_REPLY.name)
                putExtra(EXTRA_REQUESTER_ADDRESS, requesterAddress)
            }
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
                true
            }.getOrDefault(false)
        }
    }
}
