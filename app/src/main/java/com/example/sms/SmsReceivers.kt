package com.example.sms

import android.app.Activity
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.example.data.local.AvaSmsDatabase
import com.example.data.telephony.TelephonySmsDataSource
import com.example.model.ScheduledSmsStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Required Default SMS App receiver for Telephony.SMS_DELIVER.
 * Combines multipart incoming SMS PDUs, stores them into Telephony.Sms.Inbox,
 * and shows a rich notification with Reply / Mark Read / Copy OTP actions.
 */
class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val pendingResult = goAsync()
        val extraSubIndex = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            intent.getIntExtra(
                SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX,
                SubscriptionManager.INVALID_SUBSCRIPTION_ID
            )
        } else {
            SubscriptionManager.INVALID_SUBSCRIPTION_ID
        }
        val subId = intent.getIntExtra("subscription", extraSubIndex)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val grouped = LinkedHashMap<String, StringBuilder>()
                var timestamp = System.currentTimeMillis()
                messages.forEach { sms ->
                    val sender = sms.displayOriginatingAddress ?: sms.originatingAddress ?: "Unknown"
                    timestamp = sms.timestampMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
                    grouped.getOrPut(sender) { StringBuilder() }.append(sms.messageBody.orEmpty())
                }

                val dataSource = TelephonySmsDataSource(context)
                val db = AvaSmsDatabase.getInstance(context)
                val blockedRules = db.blockedRuleDao().getAllSync().map {
                    com.example.util.OfflineSmsAnalyzer.run { it.toDomain() }
                }
                val categoryRules = db.categoryRuleDao().getAllSync().map {
                    com.example.util.OfflineSmsAnalyzer.run { it.toDomain() }
                }.ifEmpty {
                    com.example.util.OfflineSmsAnalyzer.defaultBuiltInRuleEntities().map {
                        com.example.util.OfflineSmsAnalyzer.run { it.toDomain() }
                    }
                }

                grouped.forEach { (sender, bodyBuilder) ->
                    val fullBody = bodyBuilder.toString()
                    val (_, threadId) = dataSource.insertIncomingSmsSync(
                        address = sender,
                        body = fullBody,
                        timestampMillis = timestamp,
                        subscriptionId = subId
                    )
                    val displayName = dataSource.lookupContactNameSync(sender)
                    val hasContactMatch = displayName != sender

                    // 1. Offline Spam & Blocked Sender enforcement
                    if (com.example.util.OfflineSmsAnalyzer.isBlocked(sender, fullBody, blockedRules)) {
                        if (threadId > 0L) {
                            dataSource.markThreadAsRead(threadId)
                        }
                        return@forEach
                    }

                    // 2. Per-category custom rules (Alarm / Vibrate / Silent / Mute / Auto-Read / Auto-Archive)
                    val threadKey = com.example.util.PhoneNumberUtilsExt.matchKey(sender)
                        .ifBlank { threadId.toString() }
                    val existingMeta = db.threadMetadataDao().getByKey(threadKey)
                    val manualBuiltIn = existingMeta?.manualCategory?.let { name ->
                        runCatching { com.example.model.SmsCategory.valueOf(name) }.getOrNull()
                    }
                    val matchedRule = com.example.util.OfflineSmsAnalyzer.matchCategoryRule(
                        address = sender,
                        body = fullBody,
                        hasContactMatch = hasContactMatch,
                        manualCustomCategoryId = existingMeta?.manualCustomCategoryId,
                        manualBuiltInCategory = manualBuiltIn,
                        rules = categoryRules
                    )

                    if (matchedRule?.autoMarkRead == true && threadId > 0L) {
                        dataSource.markThreadAsRead(threadId)
                    }
                    if (matchedRule?.autoArchive == true) {
                        db.threadMetadataDao().upsert(
                            com.example.data.local.ThreadMetadataEntity(
                                threadKey = threadKey,
                                threadId = threadId,
                                isPinned = false,
                                pinnedAtMillis = 0L,
                                isArchived = true,
                                manualCategory = existingMeta?.manualCategory,
                                draftText = existingMeta?.draftText.orEmpty(),
                                draftUpdatedAtMillis = existingMeta?.draftUpdatedAtMillis ?: 0L,
                                manualCustomCategoryId = existingMeta?.manualCustomCategoryId
                            )
                        )
                    }

                    val alertMode = matchedRule?.alertMode ?: com.example.model.CategoryAlertMode.NORMAL
                    val customCategoryLabel = matchedRule?.name?.takeIf { it.isNotBlank() }

                    SmsNotificationHelper.showIncomingSmsNotification(
                        context = context,
                        senderName = displayName,
                        address = sender,
                        body = fullBody,
                        threadId = threadId,
                        subscriptionId = subId,
                        alertMode = alertMode,
                        categoryLabel = customCategoryLabel
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

/**
 * Required Default SMS App receiver for WAP_PUSH_DELIVER (MMS).
 */
class MmsWapPushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION) return
        // Required receiver declaration for Android Default SMS App eligibility.
    }
}

/**
 * Required Default SMS App headless service for RESPOND_VIA_MESSAGE (e.g. reject call with SMS).
 */
class HeadlessSmsSendService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "android.intent.action.RESPOND_VIA_MESSAGE") {
            val recipient = intent.data?.schemeSpecificPart
                ?.substringBefore('?')
                ?.trim()
                .orEmpty()
            val body = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().trim()
            if (recipient.isNotEmpty() && body.isNotEmpty()) {
                SmsSender.sendSms(applicationContext, recipient, body)
            }
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }
}

/**
 * Handles SENT and DELIVERED PendingIntent broadcasts from SmsManager.
 */
class SmsStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val uri = intent.getStringExtra(SmsSender.EXTRA_MESSAGE_URI)
            ?.let { runCatching { Uri.parse(it) }.getOrNull() }
        val partIndex = intent.getIntExtra(SmsSender.EXTRA_PART_INDEX, 0)
        val totalParts = intent.getIntExtra(SmsSender.EXTRA_TOTAL_PARTS, 1).coerceAtLeast(1)
        val errorCode = intent.getIntExtra("errorCode", -1)
        val code = resultCode
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    SmsSender.ACTION_SMS_SENT -> {
                        if (code == Activity.RESULT_OK) {
                            if (partIndex >= totalParts - 1) {
                                if (uri != null) {
                                    val values = ContentValues().apply {
                                        put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT)
                                        put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_PENDING)
                                    }
                                    runCatching { context.contentResolver.update(uri, values, null, null) }
                                }
                                SmsSender.emitStatusEvent(
                                    SmsSendStatusEvent(success = true, resultCode = code)
                                )
                            }
                        } else {
                            if (uri != null) {
                                val values = ContentValues().apply {
                                    put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_FAILED)
                                    put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_FAILED)
                                }
                                runCatching { context.contentResolver.update(uri, values, null, null) }
                            }
                            val reason = mapResultCodeToFailureReason(code)
                            SmsSender.emitStatusEvent(
                                SmsSendStatusEvent(
                                    success = false,
                                    failureReason = reason,
                                    resultCode = code,
                                    errorCode = errorCode
                                )
                            )
                        }
                    }

                    SmsSender.ACTION_SMS_DELIVERED -> {
                        if (uri != null) {
                            val values = ContentValues().apply {
                                put(
                                    Telephony.Sms.STATUS,
                                    if (code == Activity.RESULT_OK) {
                                        Telephony.Sms.STATUS_COMPLETE
                                    } else {
                                        Telephony.Sms.STATUS_FAILED
                                    }
                                )
                            }
                            runCatching { context.contentResolver.update(uri, values, null, null) }
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun mapResultCodeToFailureReason(resultCode: Int): SmsSendFailureReason {
        return when (resultCode) {
            SmsManager.RESULT_ERROR_NO_SERVICE -> SmsSendFailureReason.NO_SERVICE
            SmsManager.RESULT_ERROR_RADIO_OFF -> SmsSendFailureReason.RADIO_OFF
            SmsManager.RESULT_ERROR_LIMIT_EXCEEDED -> SmsSendFailureReason.LIMIT_EXCEEDED
            SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED,
            SmsManager.RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED -> SmsSendFailureReason.SHORT_CODE_BLOCKED
            else -> SmsSendFailureReason.GENERIC_FAILURE
        }
    }
}

/**
 * Handles inline notification actions: Direct Reply, Mark as Read, and Copy OTP.
 */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val notificationId = intent.getIntExtra(SmsNotificationHelper.EXTRA_NOTIFICATION_ID, -1)
        val threadId = intent.getLongExtra(SmsNotificationHelper.EXTRA_THREAD_ID, -1L)

        when (intent.action) {
            SmsNotificationHelper.ACTION_COPY_OTP -> {
                val otp = intent.getStringExtra(SmsNotificationHelper.EXTRA_OTP_CODE).orEmpty()
                if (otp.isNotBlank()) {
                    val clipboard =
                        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("OTP", otp))
                    Toast.makeText(context, "Copied: $otp", Toast.LENGTH_SHORT).show()
                }
                if (notificationId != -1) {
                    NotificationManagerCompat.from(context).cancel(notificationId)
                }
            }

            SmsNotificationHelper.ACTION_MARK_READ -> {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        TelephonySmsDataSource(context).markThreadAsRead(threadId)
                        if (notificationId != -1) {
                            NotificationManagerCompat.from(context).cancel(notificationId)
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            SmsNotificationHelper.ACTION_DIRECT_REPLY -> {
                val replyText = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(SmsNotificationHelper.KEY_DIRECT_REPLY)
                    ?.toString()
                    ?.trim()
                    .orEmpty()
                val address = intent.getStringExtra(SmsNotificationHelper.EXTRA_ADDRESS).orEmpty()
                val subId = intent.getIntExtra(
                    SmsNotificationHelper.EXTRA_SUB_ID,
                    SubscriptionManager.INVALID_SUBSCRIPTION_ID
                )
                if (replyText.isNotEmpty() && address.isNotEmpty()) {
                    val pendingResult = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            SmsSender.sendSms(context, address, replyText, subId)
                            TelephonySmsDataSource(context).markThreadAsRead(threadId)
                            if (notificationId != -1) {
                                NotificationManagerCompat.from(context).cancel(notificationId)
                            }
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }
            }
        }
    }
}

/**
 * Executes scheduled outgoing SMS alarms stored in Room.
 */
class ScheduledSmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ScheduledSmsScheduler.ACTION_SEND_SCHEDULED_SMS) return
        val scheduledId = intent.getLongExtra(ScheduledSmsScheduler.EXTRA_SCHEDULED_ID, -1L)
        if (scheduledId <= 0L) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = AvaSmsDatabase.getInstance(context).scheduledSmsDao()
                val item = dao.getById(scheduledId) ?: return@launch
                if (item.status != ScheduledSmsStatus.PENDING.name) return@launch

                val sendResult = SmsSender.sendSms(
                    context = context,
                    address = item.recipientAddress,
                    body = item.body,
                    subscriptionId = item.subscriptionId
                )
                if (sendResult.isSuccess) {
                    dao.updateStatus(scheduledId, ScheduledSmsStatus.SENT.name)
                    SmsNotificationHelper.showScheduledSmsStatusNotification(
                        context = context,
                        recipientName = item.recipientName.ifBlank { item.recipientAddress },
                        body = item.body,
                        success = true
                    )
                } else {
                    dao.updateStatus(scheduledId, ScheduledSmsStatus.FAILED.name)
                    SmsNotificationHelper.showScheduledSmsStatusNotification(
                        context = context,
                        recipientName = item.recipientName.ifBlank { item.recipientAddress },
                        body = item.body,
                        success = false
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

/**
 * Reschedules all pending scheduled SMS alarms after device reboot.
 */
class BootRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = AvaSmsDatabase.getInstance(context).scheduledSmsDao()
                val pendingList = dao.getPendingScheduled()
                pendingList.forEach { item ->
                    ScheduledSmsScheduler.schedule(context, item.id, item.scheduledAtMillis)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
