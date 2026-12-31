package com.example.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.tts.TtsModelManager
import com.example.util.ModelFormatUtils
import com.example.util.PhoneNumberUtilsExt
import com.example.voice.VoiceModelManager
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class DownloadModelKind {
    VOICE_STT,
    NEURAL_TTS
}

data class ActiveDownloadTask(
    val key: String,
    val kind: DownloadModelKind,
    val modelId: String,
    val displayName: String,
    val bytesRead: Long,
    val totalBytes: Long,
    val percent: Int,
    val isExtracting: Boolean
)

/**
 * Foreground Service (type: dataSync) that keeps Voice STT & Neural TTS model downloads
 * and archive extractions alive reliably when the screen turns off or the user leaves the app.
 */
class ModelDownloadForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var isInForeground = false

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel(this)

        when (intent?.action) {
            ACTION_PAUSE_TASK -> {
                val kindName = intent.getStringExtra(EXTRA_KIND)
                val modelId = intent.getStringExtra(EXTRA_MODEL_ID).orEmpty()
                if (modelId.isNotBlank()) {
                    when (kindName) {
                        DownloadModelKind.VOICE_STT.name ->
                            VoiceModelManager.getInstance(applicationContext).pauseDownload(modelId)
                        DownloadModelKind.NEURAL_TTS.name ->
                            TtsModelManager.getInstance(applicationContext).pauseDownload(modelId)
                    }
                }
            }

            ACTION_CANCEL_TASK -> {
                val kindName = intent.getStringExtra(EXTRA_KIND)
                val modelId = intent.getStringExtra(EXTRA_MODEL_ID).orEmpty()
                if (modelId.isNotBlank()) {
                    when (kindName) {
                        DownloadModelKind.VOICE_STT.name ->
                            VoiceModelManager.getInstance(applicationContext).cancelDownload(modelId)
                        DownloadModelKind.NEURAL_TTS.name ->
                            TtsModelManager.getInstance(applicationContext).cancelDownload(modelId)
                    }
                }
            }

            ACTION_STOP_IF_IDLE -> {
                if (activeTasks.isEmpty()) {
                    stopServiceCleanly()
                    return START_NOT_STICKY
                }
            }
        }

        val currentTasks = activeTasks.values.toList()
        if (currentTasks.isEmpty()) {
            // Android requires calling startForeground() after startForegroundService() before stopping
            if (!isInForeground) {
                startForegroundSafely(buildIdleNotification())
            }
            stopServiceCleanly()
            return START_NOT_STICKY
        }

        acquireLocks()
        val notification = buildProgressNotification(currentTasks)
        if (!isInForeground) {
            startForegroundSafely(notification)
        } else {
            val nm = getSystemService(NotificationManager::class.java)
            runCatching { nm?.notify(NOTIFICATION_ID, notification) }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        releaseLocks()
        isInForeground = false
        super.onDestroy()
    }

    private fun startForegroundSafely(notification: Notification) {
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            isInForeground = true
        }
    }

    private fun stopServiceCleanly() {
        releaseLocks()
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        isInForeground = false
        stopSelf()
    }

    private fun acquireLocks() {
        if (wakeLock == null) {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            wakeLock = pm?.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "AVASMS:ModelDownloadWakeLock"
            )?.apply {
                setReferenceCounted(false)
            }
        }
        wakeLock?.let { wl ->
            if (!wl.isHeld) {
                runCatching { wl.acquire(WAKELOCK_TIMEOUT_MS) }
            }
        }

        if (wifiLock == null) {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wm?.createWifiLock(mode, "AVASMS:ModelDownloadWifiLock")?.apply {
                setReferenceCounted(false)
            }
        }
        wifiLock?.let { lock ->
            if (!lock.isHeld) {
                runCatching { lock.acquire() }
            }
        }
    }

    private fun releaseLocks() {
        wakeLock?.let { wl ->
            if (wl.isHeld) runCatching { wl.release() }
        }
        wifiLock?.let { lock ->
            if (lock.isHeld) runCatching { lock.release() }
        }
    }

    private fun buildIdleNotification(): Notification {
        val isFa = isSystemPersian()
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_ava_sms)
            .setContentTitle(if (isFa) "دانلود مدل‌های صوتی" else "Downloading voice models")
            .setOngoing(false)
            .setSilent(true)
            .build()
    }

    private fun buildProgressNotification(tasks: List<ActiveDownloadTask>): Notification {
        val isFa = isSystemPersian()
        val primary = tasks.firstOrNull() ?: return buildIdleNotification()

        val title = if (tasks.size == 1) {
            if (primary.isExtracting) {
                if (isFa) "در حال آماده‌سازی ${primary.displayName}" else "Preparing ${primary.displayName}"
            } else {
                if (isFa) "در حال دانلود ${primary.displayName}" else "Downloading ${primary.displayName}"
            }
        } else {
            val countText = PhoneNumberUtilsExt.localizeDigits(tasks.size.toString(), isFa)
            if (isFa) "در حال دانلود $countText مدل صوتی" else "Downloading $countText voice models"
        }

        val contentText = if (primary.isExtracting) {
            val pct = ModelFormatUtils.formatPercent(primary.percent, isFa)
            if (isFa) "در حال استخراج فایل‌ها ($pct)" else "Extracting files ($pct)"
        } else {
            ModelFormatUtils.formatDownloadProgress(
                bytesRead = primary.bytesRead,
                totalBytes = primary.totalBytes,
                percent = primary.percent,
                isPersian = isFa
            )
        }

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            91_001,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_ava_sms)
            .setContentTitle(title)
            .setContentText(contentText)
            .setSubText("AVA SMS")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(contentPendingIntent)
            .setProgress(100, primary.percent.coerceIn(0, 100), primary.totalBytes <= 0L && !primary.isExtracting)

        if (tasks.size == 1 && !primary.isExtracting) {
            val pauseIntent = Intent(this, ModelDownloadForegroundService::class.java).apply {
                action = ACTION_PAUSE_TASK
                putExtra(EXTRA_KIND, primary.kind.name)
                putExtra(EXTRA_MODEL_ID, primary.modelId)
            }
            val pausePending = PendingIntent.getService(
                this,
                primary.key.hashCode() and 0x7FFF,
                pauseIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                android.R.drawable.ic_media_pause,
                if (isFa) "توقف موقت" else "Pause",
                pausePending
            )
        }

        if (tasks.size == 1) {
            val cancelIntent = Intent(this, ModelDownloadForegroundService::class.java).apply {
                action = ACTION_CANCEL_TASK
                putExtra(EXTRA_KIND, primary.kind.name)
                putExtra(EXTRA_MODEL_ID, primary.modelId)
            }
            val cancelPending = PendingIntent.getService(
                this,
                (primary.key.hashCode() and 0x7FFF) + 40_000,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                if (isFa) "انصراف" else "Cancel",
                cancelPending
            )
        }

        return builder.build()
    }

    private fun isSystemPersian(): Boolean {
        val lang = Locale.getDefault().language.lowercase(Locale.US)
        return lang == "fa" || lang == "per" || lang == "fas"
    }

    companion object {
        private const val CHANNEL_ID = "ava_sms_model_downloads"
        private const val NOTIFICATION_ID = 70_420
        private const val WAKELOCK_TIMEOUT_MS = 30L * 60L * 1000L // 30 minutes max per session

        private const val ACTION_UPDATE = "com.example.ava_sms.action.MODEL_DL_UPDATE"
        private const val ACTION_STOP_IF_IDLE = "com.example.ava_sms.action.MODEL_DL_STOP_IDLE"
        private const val ACTION_PAUSE_TASK = "com.example.ava_sms.action.MODEL_DL_PAUSE"
        private const val ACTION_CANCEL_TASK = "com.example.ava_sms.action.MODEL_DL_CANCEL"

        private const val EXTRA_KIND = "extra_kind"
        private const val EXTRA_MODEL_ID = "extra_model_id"

        private val activeTasks = ConcurrentHashMap<String, ActiveDownloadTask>()
        private val lastNotifyTimeMs = ConcurrentHashMap<String, Long>()

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(NotificationManager::class.java) ?: return
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Model Downloads / دانلود مدل‌های صوتی",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows progress for offline speech and TTS model downloads"
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }

        fun reportProgress(
            context: Context,
            kind: DownloadModelKind,
            modelId: String,
            displayName: String,
            bytesRead: Long,
            totalBytes: Long,
            percent: Int,
            isExtracting: Boolean,
            forceStart: Boolean = false
        ) {
            val key = "${kind.name}:$modelId"
            val wasEmpty = activeTasks.isEmpty()
            activeTasks[key] = ActiveDownloadTask(
                key = key,
                kind = kind,
                modelId = modelId,
                displayName = displayName,
                bytesRead = bytesRead,
                totalBytes = totalBytes,
                percent = percent,
                isExtracting = isExtracting
            )

            val now = System.currentTimeMillis()
            val last = lastNotifyTimeMs[key] ?: 0L
            if (!forceStart && !wasEmpty && (now - last) < 450L) {
                return
            }
            lastNotifyTimeMs[key] = now

            if (wasEmpty || forceStart) {
                runCatching {
                    val intent = Intent(context, ModelDownloadForegroundService::class.java).apply {
                        action = ACTION_UPDATE
                    }
                    ContextCompat.startForegroundService(context, intent)
                }
            } else {
                // Update notification directly without restarting service overhead
                runCatching {
                    val intent = Intent(context, ModelDownloadForegroundService::class.java).apply {
                        action = ACTION_UPDATE
                    }
                    context.startService(intent)
                }
            }
        }

        fun reportFinished(context: Context, kind: DownloadModelKind, modelId: String) {
            val key = "${kind.name}:$modelId"
            activeTasks.remove(key)
            lastNotifyTimeMs.remove(key)
            if (activeTasks.isEmpty()) {
                runCatching {
                    val intent = Intent(context, ModelDownloadForegroundService::class.java).apply {
                        action = ACTION_STOP_IF_IDLE
                    }
                    context.startService(intent)
                }
            } else {
                runCatching {
                    val intent = Intent(context, ModelDownloadForegroundService::class.java).apply {
                        action = ACTION_UPDATE
                    }
                    context.startService(intent)
                }
            }
        }
    }
}
