package com.example.sms

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.CategoryAlertMode
import com.example.util.PhoneNumberUtilsExt
import com.example.util.SmsClassifier

object SmsNotificationHelper {

    const val CHANNEL_MESSAGES = "ava_sms_messages"
    const val CHANNEL_URGENT_ALARM = "ava_sms_urgent_alarm"
    const val CHANNEL_VIBRATE_ONLY = "ava_sms_vibrate_only"
    const val CHANNEL_SILENT = "ava_sms_silent"
    const val CHANNEL_SCHEDULED = "ava_sms_scheduled"

    const val KEY_DIRECT_REPLY = "key_direct_reply_text"
    const val ACTION_MARK_READ = "com.example.ava_sms.ACTION_MARK_READ"
    const val ACTION_DIRECT_REPLY = "com.example.ava_sms.ACTION_DIRECT_REPLY"
    const val ACTION_COPY_OTP = "com.example.ava_sms.ACTION_COPY_OTP"
    const val ACTION_SNOOZE_REMINDER = "com.example.ava_sms.ACTION_SNOOZE_REMINDER"
    const val ACTION_FIRE_SNOOZE_REMINDER = "com.example.ava_sms.ACTION_FIRE_SNOOZE_REMINDER"

    const val EXTRA_THREAD_ID = "extra_thread_id"
    const val EXTRA_ADDRESS = "extra_address"
    const val EXTRA_SENDER_NAME = "extra_sender_name"
    const val EXTRA_BODY = "extra_body"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    const val EXTRA_OTP_CODE = "extra_otp_code"
    const val EXTRA_SUB_ID = "extra_sub_id"
    const val EXTRA_ALERT_MODE = "extra_alert_mode"
    const val EXTRA_CATEGORY_LABEL = "extra_category_label"

    const val SNOOZE_DELAY_MS = 15 * 60 * 1000L

    private const val BRAND_ACCENT_COLOR = 0xFF006A6A.toInt()
    private val ALARM_VIBRATION_PATTERN = longArrayOf(0L, 450L, 180L, 450L, 180L, 650L)

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val msgChannel = NotificationChannel(
                CHANNEL_MESSAGES,
                context.getString(R.string.notification_channel_messages_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notification_channel_messages_desc)
                enableVibration(true)
                setShowBadge(true)
            }

            val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val alarmAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val urgentAlarmChannel = NotificationChannel(
                CHANNEL_URGENT_ALARM,
                "Urgent Category Alarms / آلارم دسته‌های مهم",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "High-priority alarm sound and vibration for custom SMS categories"
                setSound(alarmUri, alarmAttrs)
                enableVibration(true)
                vibrationPattern = ALARM_VIBRATION_PATTERN
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                setShowBadge(true)
            }

            val vibrateChannel = NotificationChannel(
                CHANNEL_VIBRATE_ONLY,
                "Vibrate-Only Messages / فقط لرزش",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Vibration-only incoming SMS alerts"
                setSound(null, null)
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 280L, 120L, 280L)
                setShowBadge(true)
            }

            val silentChannel = NotificationChannel(
                CHANNEL_SILENT,
                "Silent Categories / دسته‌های بی‌صدا",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Silent incoming SMS notifications without sound or pop-up"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(true)
            }

            val scheduledChannel = NotificationChannel(
                CHANNEL_SCHEDULED,
                context.getString(R.string.notification_channel_scheduled_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notification_channel_scheduled_desc)
                setShowBadge(false)
            }

            manager.createNotificationChannel(msgChannel)
            manager.createNotificationChannel(urgentAlarmChannel)
            manager.createNotificationChannel(vibrateChannel)
            manager.createNotificationChannel(silentChannel)
            manager.createNotificationChannel(scheduledChannel)
            UnreadBadgeManager.ensureBadgeChannel(context)
        }
    }

    fun showIncomingSmsNotification(
        context: Context,
        senderName: String,
        address: String,
        body: String,
        threadId: Long,
        subscriptionId: Int,
        alertMode: CategoryAlertMode = CategoryAlertMode.NORMAL,
        categoryLabel: String? = null,
        isPersian: Boolean = true,
        lockScreenPrivacy: Boolean = false,
        hideContentCompletely: Boolean = false,
        isReminder: Boolean = false,
        timestampMillis: Long = System.currentTimeMillis(),
        threadUnreadCount: Int = 1,
        showBadge: Boolean = true
    ) {
        if (alertMode == CategoryAlertMode.MUTE && !isReminder) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannels(context)
        val notificationId = computeNotificationId(threadId, address)

        val channelId = when (alertMode) {
            CategoryAlertMode.ALARM -> CHANNEL_URGENT_ALARM
            CategoryAlertMode.VIBRATE_ONLY -> CHANNEL_VIBRATE_ONLY
            CategoryAlertMode.SILENT -> CHANNEL_SILENT
            CategoryAlertMode.NORMAL, CategoryAlertMode.MUTE -> CHANNEL_MESSAGES
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_THREAD_ID, threadId)
            putExtra(EXTRA_ADDRESS, address)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Action: Mark as Read
        val markReadIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_MARK_READ
            putExtra(EXTRA_THREAD_ID, threadId)
            putExtra(EXTRA_ADDRESS, address)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        val markReadPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 10_000,
            markReadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val markReadLabel = if (isPersian) "خوانده شد" else "Mark read"
        val markReadAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_view,
            markReadLabel,
            markReadPendingIntent
        )
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
            .setShowsUserInterface(false)
            .build()

        // Action: Direct Inline Reply (RemoteInput)
        val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val replyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_DIRECT_REPLY
            putExtra(EXTRA_THREAD_ID, threadId)
            putExtra(EXTRA_ADDRESS, address)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_SUB_ID, subscriptionId)
        }
        val replyPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 20_000,
            replyIntent,
            replyFlags
        )
        val remoteInput = RemoteInput.Builder(KEY_DIRECT_REPLY)
            .setLabel(if (isPersian) "پاسخ سریع..." else "Quick reply...")
            .build()
        val replyAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_send,
            if (isPersian) "پاسخ" else "Reply",
            replyPendingIntent
        )
            .addRemoteInput(remoteInput)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setShowsUserInterface(false)
            .build()

        // Action: Smart 15-Minute Snooze Reminder (scrub sensitive text when locked)
        val snoozeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_SNOOZE_REMINDER
            putExtra(EXTRA_THREAD_ID, threadId)
            putExtra(EXTRA_ADDRESS, address)
            putExtra(EXTRA_SENDER_NAME, if (hideContentCompletely) "" else senderName)
            putExtra(EXTRA_BODY, if (hideContentCompletely) "" else body)
            putExtra(EXTRA_SUB_ID, subscriptionId)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_ALERT_MODE, alertMode.name)
            putExtra(EXTRA_CATEGORY_LABEL, if (hideContentCompletely) null else categoryLabel)
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 40_000,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val snoozeAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_lock_idle_alarm,
            if (isPersian) "یادآوری ۱۵د" else "Snooze 15m",
            snoozePendingIntent
        )
            .setShowsUserInterface(false)
            .build()

        val titleBase = senderName.ifBlank { address }
        val reminderPrefix = if (isReminder) {
            if (isPersian) "⏰ یادآور • " else "⏰ Reminder • "
        } else {
            ""
        }
        val formattedTitle = buildString {
            append(reminderPrefix)
            if (!categoryLabel.isNullOrBlank() && alertMode == CategoryAlertMode.ALARM) {
                append("🔔 ")
            }
            append(titleBase)
            if (!categoryLabel.isNullOrBlank()) {
                append(" • ")
                append(categoryLabel)
            }
        }

        val priority = when (alertMode) {
            CategoryAlertMode.ALARM -> NotificationCompat.PRIORITY_MAX
            CategoryAlertMode.NORMAL -> NotificationCompat.PRIORITY_HIGH
            CategoryAlertMode.VIBRATE_ONLY -> NotificationCompat.PRIORITY_DEFAULT
            CategoryAlertMode.SILENT, CategoryAlertMode.MUTE -> NotificationCompat.PRIORITY_LOW
        }

        // Rich MessagingStyle for authentic conversation-style SMS notifications
        val mePerson = Person.Builder()
            .setName(if (isPersian) "شما" else "You")
            .build()
        val senderPerson = Person.Builder()
            .setName(formattedTitle)
            .setKey(address)
            .build()
        val messagingStyle = NotificationCompat.MessagingStyle(mePerson)
            .addMessage(body, timestampMillis, senderPerson)

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_ava_sms)
            .setColor(BRAND_ACCENT_COLOR)
            .setWhen(timestampMillis)
            .setShowWhen(true)
            .setPriority(priority)
            .setCategory(
                if (alertMode == CategoryAlertMode.ALARM) NotificationCompat.CATEGORY_ALARM
                else NotificationCompat.CATEGORY_MESSAGE
            )
            .setGroup(UnreadBadgeManager.GROUP_KEY_MESSAGES)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setNumber(if (showBadge) threadUnreadCount.coerceAtLeast(1) else 0)
            .setBadgeIconType(
                if (showBadge) NotificationCompat.BADGE_ICON_SMALL
                else NotificationCompat.BADGE_ICON_NONE
            )
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)

        if (hideContentCompletely) {
            // Biometric App Lock / Locked Conversation: never expose sender, text, OTP, or inline reply
            val hiddenText = if (isReminder) {
                if (isPersian) "یادآوری پیامک قفل‌شده" else "Locked SMS reminder"
            } else {
                if (isPersian) "پیامک جدید دریافت شد (قفل‌شده)" else "New locked message"
            }
            val publicNotification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_stat_ava_sms)
                .setColor(BRAND_ACCENT_COLOR)
                .setContentTitle("AVA SMS")
                .setContentText(if (isPersian) "پیامک جدید دریافت شد" else "New message")
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .build()
            builder
                .setContentTitle("AVA SMS")
                .setContentText(hiddenText)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicNotification)
            builder.addAction(markReadAction)
        } else {
            builder
                .setContentTitle(formattedTitle)
                .setContentText(body)
                .setStyle(messagingStyle)

            // Lock-Screen Privacy Mode: hide sender & text on locked screen via setPublicVersion
            if (lockScreenPrivacy) {
                val publicNotification = NotificationCompat.Builder(context, channelId)
                    .setSmallIcon(R.drawable.ic_stat_ava_sms)
                    .setColor(BRAND_ACCENT_COLOR)
                    .setContentTitle("AVA SMS")
                    .setContentText(if (isPersian) "پیامک جدید دریافت شد" else "New SMS message")
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setAutoCancel(true)
                    .build()
                builder
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setPublicVersion(publicNotification)
            } else {
                builder.setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            }

            // Attach up to 3 most relevant actions:
            // - OTP SMS: [Copy OTP, Mark read, Snooze 15m]
            // - Regular SMS: [Direct Reply, Mark read, Snooze 15m]
            val otpCode = SmsClassifier.extractOtp(body)
            if (otpCode != null) {
                val copyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                    action = ACTION_COPY_OTP
                    putExtra(EXTRA_OTP_CODE, otpCode)
                    putExtra(EXTRA_THREAD_ID, threadId)
                    putExtra(EXTRA_NOTIFICATION_ID, notificationId)
                }
                val copyPendingIntent = PendingIntent.getBroadcast(
                    context,
                    notificationId + 30_000,
                    copyIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val localizedOtp = PhoneNumberUtilsExt.localizeDigits(otpCode, isPersian)
                val copyLabel = if (isPersian) "کپی $localizedOtp" else "Copy $otpCode"
                builder.addAction(
                    NotificationCompat.Action.Builder(
                        android.R.drawable.ic_menu_save,
                        copyLabel,
                        copyPendingIntent
                    ).setShowsUserInterface(false).build()
                )
                builder.addAction(markReadAction)
                builder.addAction(snoozeAction)
            } else {
                builder.addAction(replyAction)
                builder.addAction(markReadAction)
                builder.addAction(snoozeAction)
            }
        }

        when (alertMode) {
            CategoryAlertMode.ALARM -> {
                val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                if (alarmUri != null) builder.setSound(alarmUri)
                builder.setVibrate(ALARM_VIBRATION_PATTERN)
            }
            CategoryAlertMode.VIBRATE_ONLY -> {
                builder.setSound(null)
                builder.setVibrate(longArrayOf(0L, 280L, 120L, 280L))
            }
            CategoryAlertMode.SILENT -> {
                builder.setSilent(true)
            }
            CategoryAlertMode.NORMAL, CategoryAlertMode.MUTE -> Unit
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        }
    }

    fun scheduleSnoozeReminder(
        context: Context,
        threadId: Long,
        address: String,
        senderName: String,
        body: String,
        subscriptionId: Int,
        alertMode: CategoryAlertMode,
        categoryLabel: String?,
        delayMillis: Long = SNOOZE_DELAY_MS
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAt = System.currentTimeMillis() + delayMillis
        val requestCode = computeNotificationId(threadId, address) + 60_000
        val fireIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_FIRE_SNOOZE_REMINDER
            putExtra(EXTRA_THREAD_ID, threadId)
            putExtra(EXTRA_ADDRESS, address)
            putExtra(EXTRA_SENDER_NAME, senderName)
            putExtra(EXTRA_BODY, body)
            putExtra(EXTRA_SUB_ID, subscriptionId)
            putExtra(EXTRA_ALERT_MODE, alertMode.name)
            putExtra(EXTRA_CATEGORY_LABEL, categoryLabel)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            fireIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        runCatching {
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        }
    }

    fun showScheduledSmsStatusNotification(
        context: Context,
        recipientName: String,
        body: String,
        success: Boolean,
        hideContent: Boolean = false,
        isPersian: Boolean = true
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        ensureChannels(context)
        val title = when {
            hideContent && success -> if (isPersian) "AVA SMS • پیامک زمان‌بندی‌شده ارسال شد" else "AVA SMS • Scheduled SMS sent"
            hideContent -> if (isPersian) "AVA SMS • خطا در ارسال زمان‌بندی‌شده" else "AVA SMS • Scheduled SMS failed"
            success -> "AVA SMS • Scheduled sent to $recipientName"
            else -> "AVA SMS • Scheduled failed ($recipientName)"
        }
        val contentText = if (hideContent) {
            if (isPersian) "محتوای پیام مخفی است" else "Message content hidden"
        } else {
            body
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_SCHEDULED)
            .setSmallIcon(R.drawable.ic_stat_ava_sms)
            .setColor(BRAND_ACCENT_COLOR)
            .setContentTitle(title)
            .setContentText(contentText)
            .setVisibility(
                if (hideContent) NotificationCompat.VISIBILITY_PRIVATE
                else NotificationCompat.VISIBILITY_PUBLIC
            )
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(
                (System.currentTimeMillis() and 0x7FFF).toInt() + 50_000,
                notification
            )
        }
    }

    fun cancelThreadNotification(context: Context, threadId: Long, address: String = "") {
        val manager = NotificationManagerCompat.from(context)
        if (threadId > 0L) {
            runCatching { manager.cancel(threadId.toInt()) }
        }
        if (address.isNotBlank()) {
            runCatching { manager.cancel(address.hashCode()) }
        }
    }

    fun computeNotificationId(threadId: Long, address: String): Int =
        if (threadId > 0L) threadId.toInt() else address.hashCode()
}
