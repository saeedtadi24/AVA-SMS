package com.example.sms

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.AvaSmsDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.telephony.TelephonySmsDataSource
import com.example.model.AppLanguage
import com.example.model.BlockedRuleItem
import com.example.util.OfflineSmsAnalyzer
import com.example.util.PhoneNumberUtilsExt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Manages the standard Android app icon unread count badge (Android 8–16)
 * using notification channels with `setShowBadge(true)`, grouped SMS summary
 * notifications with exact `setNumber(count)`, and a zero-permission fallback
 * broadcast for legacy OEM launchers.
 */
object UnreadBadgeManager {

    const val CHANNEL_UNREAD_BADGE = "ava_sms_unread_badge"
    const val GROUP_KEY_MESSAGES = "com.example.ava_sms.GROUP_MESSAGES"
    const val NOTIFICATION_ID_BADGE_SUMMARY = 900_001

    private const val BRAND_ACCENT_COLOR = 0xFF006A6A.toInt()
    private val badgeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun ensureBadgeChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_UNREAD_BADGE,
            context.getString(R.string.notification_channel_badge_name),
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = context.getString(R.string.notification_channel_badge_desc)
            setShowBadge(true)
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
        }
        nm.createNotificationChannel(channel)
    }

    /**
     * Recomputes the exact unread SMS count from Telephony DB excluding archived
     * threads and blocked rules (matching the in-app Inbox badge count), then
     * updates the launcher badge.
     */
    suspend fun syncFromSystem(context: Context) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val prefs = runCatching {
            PreferencesRepository(appContext).preferencesFlow.first()
        }.getOrNull()
        val isPersian = when (prefs?.language ?: AppLanguage.PERSIAN) {
            AppLanguage.PERSIAN -> true
            AppLanguage.ENGLISH -> false
            AppLanguage.SYSTEM -> {
                val lang = Locale.getDefault().language.lowercase(Locale.US)
                lang == "fa" || lang == "per" || lang == "fas"
            }
        }
        val badgeEnabled = prefs?.appIconBadgeEnabled ?: true
        if (!badgeEnabled) {
            applyBadgeCount(appContext, count = 0, isPersian = isPersian, enabled = false)
            return@withContext
        }

        val db = AvaSmsDatabase.getInstance(appContext)
        val archivedMeta = runCatching { db.threadMetadataDao().getAllArchivedSync() }.getOrDefault(emptyList())
        val archivedThreadIds = archivedMeta.map { it.threadId }.filter { it > 0L }.toSet()
        val archivedKeys = archivedMeta.map { it.threadKey }.filter { it.isNotBlank() }.toSet()
        val blockedRules = runCatching {
            db.blockedRuleDao().getAllSync().map {
                BlockedRuleItem(
                    id = it.id,
                    value = it.value,
                    isKeyword = it.isKeyword,
                    createdAtMillis = it.createdAtMillis
                )
            }
        }.getOrDefault(emptyList())

        val unreadRows = TelephonySmsDataSource(appContext).loadUnreadInboxRowsSync()
        val activeUnreadCount = unreadRows.count { row ->
            val matchKey = PhoneNumberUtilsExt.matchKey(row.address)
            val isArchived = (row.threadId > 0L && row.threadId in archivedThreadIds) ||
                (matchKey.isNotEmpty() && matchKey in archivedKeys)
            val isBlocked = OfflineSmsAnalyzer.isBlocked(row.address, row.body, blockedRules)
            !isArchived && !isBlocked
        }

        applyBadgeCount(
            context = appContext,
            count = activeUnreadCount,
            isPersian = isPersian,
            enabled = true
        )
    }

    fun syncFromSystemAsync(context: Context) {
        val appContext = context.applicationContext
        badgeScope.launch {
            runCatching { syncFromSystem(appContext) }
        }
    }

    fun applyBadgeCount(
        context: Context,
        count: Int,
        isPersian: Boolean,
        enabled: Boolean
    ) {
        val appContext = context.applicationContext
        val safeCount = if (enabled) count.coerceAtLeast(0) else 0

        // Standard Android 8–16 notification badge summary
        updateBadgeSummaryNotification(
            context = appContext,
            unreadCount = safeCount,
            isPersian = isPersian
        )

        // Zero-permission legacy OEM launcher fallback broadcast (Samsung/LG/Apex/etc.)
        sendLegacyLauncherBadgeBroadcast(appContext, safeCount)
    }

    private fun updateBadgeSummaryNotification(
        context: Context,
        unreadCount: Int,
        isPersian: Boolean
    ) {
        val nmCompat = NotificationManagerCompat.from(context)
        if (unreadCount <= 0) {
            runCatching { nmCompat.cancel(NOTIFICATION_ID_BADGE_SUMMARY) }
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureBadgeChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_BADGE_SUMMARY,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val localizedCount = PhoneNumberUtilsExt.localizeDigits(unreadCount.toString(), isPersian)
        val title = if (isPersian) "AVA SMS" else "AVA SMS"
        val text = if (isPersian) {
            "$localizedCount پیامک خوانده‌نشده"
        } else {
            if (unreadCount == 1) "1 unread message" else "$unreadCount unread messages"
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_UNREAD_BADGE)
            .setSmallIcon(R.drawable.ic_stat_ava_sms)
            .setColor(BRAND_ACCENT_COLOR)
            .setContentTitle(title)
            .setContentText(text)
            .setNumber(unreadCount)
            .setBadgeIconType(NotificationCompat.BADGE_ICON_SMALL)
            .setGroup(GROUP_KEY_MESSAGES)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(false)
            .setAutoCancel(false)
            .setContentIntent(contentPendingIntent)
            .build()

        runCatching {
            nmCompat.notify(NOTIFICATION_ID_BADGE_SUMMARY, notification)
        }
    }

    private fun sendLegacyLauncherBadgeBroadcast(context: Context, count: Int) {
        val launcherClassName = runCatching {
            context.packageManager
                .getLaunchIntentForPackage(context.packageName)
                ?.component
                ?.className
        }.getOrNull() ?: return

        runCatching {
            val intent = Intent("android.intent.action.BADGE_COUNT_UPDATE").apply {
                putExtra("badge_count", count)
                putExtra("badge_count_package_name", context.packageName)
                putExtra("badge_count_class_name", launcherClassName)
            }
            context.sendBroadcast(intent)
        }
    }
}
