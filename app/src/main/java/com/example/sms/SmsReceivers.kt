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
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.example.data.local.AvaSmsDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.SmsMessageMetaEntity
import com.example.data.local.ThreadMetadataEntity
import com.example.data.telephony.DefaultSmsHelper
import com.example.data.telephony.TelephonySmsDataSource
import com.example.model.CategoryAlertMode
import com.example.model.ScheduledSmsStatus
import com.example.model.SmsCategory
import com.example.util.OfflineSmsAnalyzer
import com.example.util.PhoneNumberUtilsExt
import com.example.util.SmsClassifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Required Default SMS App receiver for Telephony.SMS_DELIVER.
 * Combines multipart incoming SMS PDUs, stores them into Telephony.Sms.Inbox,
 * emits a live in-process event so open screens update immediately,
 * and shows a rich notification with Reply / Mark Read / Copy OTP / Snooze & Privacy controls.
 */
class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val messages = runCatching { Telephony.Sms.Intents.getMessagesFromIntent(intent) }.getOrNull()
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
                val prefsRepo = PreferencesRepository(context)
                val (isPersian, lockScreenPrivacy) = runCatching {
                    prefsRepo.readNotificationConfig()
                }.getOrDefault(true to false)

                val blockedRules = db.blockedRuleDao().getAllSync().map {
                    OfflineSmsAnalyzer.run { it.toDomain() }
                }
                val categoryRules = db.categoryRuleDao().getAllSync().map {
                    OfflineSmsAnalyzer.run { it.toDomain() }
                }.ifEmpty {
                    OfflineSmsAnalyzer.defaultBuiltInRuleEntities().map {
                        OfflineSmsAnalyzer.run { it.toDomain() }
                    }
                }

                grouped.forEach { (sender, bodyBuilder) ->
                    val fullBody = bodyBuilder.toString()
                    val isCurrentlyViewing = IncomingSmsEventBus.isViewingConversation(-1L, sender)
                    val (_, threadId) = dataSource.insertIncomingSmsSync(
                        address = sender,
                        body = fullBody,
                        timestampMillis = timestamp,
                        subscriptionId = subId,
                        markRead = isCurrentlyViewing
                    )
                    val isViewingThread = isCurrentlyViewing ||
                        IncomingSmsEventBus.isViewingConversation(threadId, sender)
                    val displayName = dataSource.lookupContactNameSync(sender)
                    val hasContactMatch = displayName != sender
                    val otpCode = SmsClassifier.extractOtp(fullBody)

                    // 1. Offline Spam & Blocked Sender enforcement
                    if (OfflineSmsAnalyzer.isBlocked(sender, fullBody, blockedRules)) {
                        if (threadId > 0L) {
                            dataSource.markThreadAsRead(threadId)
                        }
                        IncomingSmsEventBus.emitIncoming(
                            IncomingSmsLiveEvent(
                                threadId = threadId,
                                address = sender,
                                senderName = displayName,
                                body = fullBody,
                                timestampMillis = timestamp,
                                subscriptionId = subId,
                                otpCode = otpCode,
                                isBlocked = true
                            )
                        )
                        return@forEach
                    }

                    // 2. Per-category custom rules (Alarm / Vibrate / Silent / Mute / Auto-Read / Auto-Archive)
                    val threadKey = PhoneNumberUtilsExt.matchKey(sender)
                        .ifBlank { threadId.toString() }
                    val existingMeta = db.threadMetadataDao().getByKey(threadKey)
                    val manualBuiltIn = existingMeta?.manualCategory?.let { name ->
                        runCatching { SmsCategory.valueOf(name) }.getOrNull()
                    }
                    val matchedRule = OfflineSmsAnalyzer.matchCategoryRule(
                        address = sender,
                        body = fullBody,
                        hasContactMatch = hasContactMatch,
                        manualCustomCategoryId = existingMeta?.manualCustomCategoryId,
                        manualBuiltInCategory = manualBuiltIn,
                        rules = categoryRules
                    )

                    // 2b. Trusted emergency contact remote location request via secret SMS keyword
                    runCatching {
                        com.example.sos.SosKeywordReceiverHandler.handleIfKeywordMatch(
                            context = context.applicationContext,
                            sender = sender,
                            body = fullBody
                        )
                    }

                    if (matchedRule?.autoMarkRead == true || isViewingThread) {
                        dataSource.markConversationAsRead(threadId, sender)
                    }
                    val autoArchived = matchedRule?.autoArchive == true
                    if (autoArchived) {
                        db.threadMetadataDao().upsert(
                            ThreadMetadataEntity(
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

                    // Emit live event immediately so the open Inbox / Conversation refreshes without delay
                    IncomingSmsEventBus.emitIncoming(
                        IncomingSmsLiveEvent(
                            threadId = threadId,
                            address = sender,
                            senderName = displayName,
                            body = fullBody,
                            timestampMillis = timestamp,
                            subscriptionId = subId,
                            otpCode = otpCode,
                            isBlocked = false,
                            isAutoArchived = autoArchived
                        )
                    )

                    // Suppress redundant system notification if user is already viewing this exact chat in foreground
                    if (isViewingThread) {
                        SmsNotificationHelper.cancelThreadNotification(context, threadId, sender)
                        return@forEach
                    }

                    val alertMode = matchedRule?.alertMode ?: CategoryAlertMode.NORMAL
                    val customCategoryLabel = matchedRule?.name?.takeIf { it.isNotBlank() }
                    val threadUnreadCount = dataSource.countUnreadInThreadSync(threadId, sender).coerceAtLeast(1)
                    val privacyConfig = runCatching {
                        PreferencesRepository(context).readNotificationPrivacyConfig()
                    }.getOrNull()
                    val hideAll = privacyConfig?.shouldHideContentFor(sender) ?: false
                    val badgeEnabled = privacyConfig?.appIconBadgeEnabled ?: true

                    SmsNotificationHelper.showIncomingSmsNotification(
                        context = context,
                        senderName = displayName,
                        address = sender,
                        body = fullBody,
                        threadId = threadId,
                        subscriptionId = subId,
                        alertMode = alertMode,
                        categoryLabel = customCategoryLabel,
                        isPersian = isPersian,
                        lockScreenPrivacy = lockScreenPrivacy,
                        hideContentCompletely = hideAll,
                        timestampMillis = timestamp,
                        threadUnreadCount = threadUnreadCount,
                        showBadge = badgeEnabled
                    )
                }
                UnreadBadgeManager.syncFromSystem(context)
            } catch (t: Throwable) {
                android.util.Log.e("SmsDeliverReceiver", "Failed to process incoming SMS", t)
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }
}

/**
 * Passive SMS_RECEIVED observer for when AVA SMS is open while NOT currently set as the
 * system Default SMS App. Never writes duplicate rows to Telephony DB; instead emits live
 * refresh events and in-app heads-up banners as soon as a new SMS arrives.
 */
class SmsReceivedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        // When AVA SMS is already the Default SMS app, SmsDeliverReceiver handles everything.
        if (DefaultSmsHelper.isDefaultSmsApp(context)) return

        val messages = runCatching { Telephony.Sms.Intents.getMessagesFromIntent(intent) }.getOrNull()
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
                grouped.forEach { (sender, bodyBuilder) ->
                    val fullBody = bodyBuilder.toString()
                    val displayName = dataSource.lookupContactNameSync(sender)
                    val threadId = runCatching {
                        Telephony.Threads.getOrCreateThreadId(context, sender)
                    }.getOrDefault(-1L)

                    runCatching {
                        com.example.sos.SosKeywordReceiverHandler.handleIfKeywordMatch(
                            context = context.applicationContext,
                            sender = sender,
                            body = fullBody
                        )
                    }

                    IncomingSmsEventBus.emitIncoming(
                        IncomingSmsLiveEvent(
                            threadId = threadId,
                            address = sender,
                            senderName = displayName,
                            body = fullBody,
                            timestampMillis = timestamp,
                            subscriptionId = subId,
                            otpCode = SmsClassifier.extractOtp(fullBody)
                        )
                    )
                }

                // Follow-up sync shortly after the system default SMS app commits the row to Telephony DB
                delay(550L)
                UnreadBadgeManager.syncFromSystem(context)
                IncomingSmsEventBus.notifyStoreChanged()
            } catch (t: Throwable) {
                android.util.Log.e("SmsReceivedReceiver", "Failed to observe incoming SMS", t)
            } finally {
                runCatching { pendingResult.finish() }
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
                                    // Never overwrite STATUS_COMPLETE back to STATUS_PENDING when a
                                    // fast carrier delivery report arrives before the SENT callback.
                                    val values = ContentValues().apply {
                                        put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT)
                                        put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_PENDING)
                                    }
                                    val updated = runCatching {
                                        context.contentResolver.update(
                                            uri,
                                            values,
                                            "${Telephony.Sms.STATUS} != ${Telephony.Sms.STATUS_COMPLETE}",
                                            null
                                        )
                                    }.getOrDefault(0)
                                    if (updated > 0) {
                                        SmsSender.emitDeliveryPatch(
                                            SmsDeliveryStatusPatch(
                                                messageUri = uri.toString(),
                                                status = com.example.model.DeliveryStatus.SENT
                                            )
                                        )
                                    } else {
                                        // Ensure TYPE moves out of OUTBOX without touching STATUS_COMPLETE
                                        runCatching {
                                            context.contentResolver.update(
                                                uri,
                                                ContentValues().apply {
                                                    put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT)
                                                },
                                                null,
                                                null
                                            )
                                        }
                                    }
                                    recordMessageMeta(
                                        context = context,
                                        uri = uri,
                                        sentAtMillis = System.currentTimeMillis()
                                    )
                                }
                                IncomingSmsEventBus.notifyStoreChanged()
                                SmsSender.emitStatusEvent(
                                    SmsSendStatusEvent(success = true, resultCode = code)
                                )
                            }
                        } else {
                            if (uri != null) {
                                val values = ContentValues().apply {
                                    put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_FAILED)
                                    put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_FAILED)
                                    if (errorCode != 0) {
                                        put(Telephony.Sms.ERROR_CODE, errorCode)
                                    }
                                }
                                runCatching { context.contentResolver.update(uri, values, null, null) }
                                recordMessageMeta(
                                    context = context,
                                    uri = uri,
                                    failedAtMillis = System.currentTimeMillis(),
                                    errorCode = errorCode
                                )
                                SmsSender.emitDeliveryPatch(
                                    SmsDeliveryStatusPatch(
                                        messageUri = uri.toString(),
                                        status = com.example.model.DeliveryStatus.FAILED
                                    )
                                )
                            }
                            val reason = mapResultCodeToFailureReason(code)
                            IncomingSmsEventBus.notifyStoreChanged()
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
                        val pdu = intent.getByteArrayExtra("pdu")
                        val format = intent.getStringExtra("format")
                        val reportStatus = if (pdu != null) {
                            runCatching {
                                @Suppress("DEPRECATION")
                                val smsMsg = if (format != null) {
                                    android.telephony.SmsMessage.createFromPdu(pdu, format)
                                } else {
                                    android.telephony.SmsMessage.createFromPdu(pdu)
                                }
                                smsMsg?.status
                            }.getOrNull()
                        } else {
                            null
                        }

                        val mappedTelephonyStatus = when {
                            reportStatus == Telephony.Sms.STATUS_COMPLETE -> Telephony.Sms.STATUS_COMPLETE
                            reportStatus != null && reportStatus >= Telephony.Sms.STATUS_FAILED -> Telephony.Sms.STATUS_FAILED
                            reportStatus == Telephony.Sms.STATUS_PENDING -> Telephony.Sms.STATUS_PENDING
                            code == Activity.RESULT_OK -> Telephony.Sms.STATUS_COMPLETE
                            else -> Telephony.Sms.STATUS_FAILED
                        }

                        val mappedUiStatus = when (mappedTelephonyStatus) {
                            Telephony.Sms.STATUS_COMPLETE -> com.example.model.DeliveryStatus.DELIVERED
                            Telephony.Sms.STATUS_FAILED -> com.example.model.DeliveryStatus.FAILED
                            else -> com.example.model.DeliveryStatus.SENT
                        }

                        if (uri != null) {
                            // Emit live UI patch immediately before DB write completes so the second
                            // checkmark appears instantaneously in an open conversation.
                            if (mappedTelephonyStatus == Telephony.Sms.STATUS_COMPLETE) {
                                SmsSender.emitDeliveryPatch(
                                    SmsDeliveryStatusPatch(
                                        messageUri = uri.toString(),
                                        status = com.example.model.DeliveryStatus.DELIVERED
                                    )
                                )
                            }
                            val values = ContentValues().apply {
                                put(Telephony.Sms.STATUS, mappedTelephonyStatus)
                            }
                            val selection = if (mappedTelephonyStatus == Telephony.Sms.STATUS_COMPLETE) {
                                null
                            } else {
                                "${Telephony.Sms.STATUS} != ${Telephony.Sms.STATUS_COMPLETE}"
                            }
                            val updated = runCatching {
                                context.contentResolver.update(uri, values, selection, null)
                            }.getOrDefault(0)
                            if (mappedTelephonyStatus == Telephony.Sms.STATUS_COMPLETE) {
                                recordMessageMeta(
                                    context = context,
                                    uri = uri,
                                    deliveredAtMillis = System.currentTimeMillis()
                                )
                            } else if (mappedTelephonyStatus == Telephony.Sms.STATUS_FAILED) {
                                recordMessageMeta(
                                    context = context,
                                    uri = uri,
                                    failedAtMillis = System.currentTimeMillis(),
                                    errorCode = errorCode
                                )
                            }
                            if (updated > 0 && mappedTelephonyStatus != Telephony.Sms.STATUS_COMPLETE) {
                                SmsSender.emitDeliveryPatch(
                                    SmsDeliveryStatusPatch(
                                        messageUri = uri.toString(),
                                        status = mappedUiStatus
                                    )
                                )
                            }
                            IncomingSmsEventBus.notifyStoreChanged()
                        }
                    }

                    MmsSender.ACTION_MMS_SENT -> {
                        intent.getStringExtra(MmsSender.EXTRA_PDU_FILE_PATH)?.let { path ->
                            runCatching { java.io.File(path).delete() }
                        }
                        IncomingSmsEventBus.notifyStoreChanged()
                        if (code == Activity.RESULT_OK) {
                            SmsSender.emitStatusEvent(
                                SmsSendStatusEvent(success = true, resultCode = code)
                            )
                        } else {
                            SmsSender.emitStatusEvent(
                                SmsSendStatusEvent(
                                    success = false,
                                    failureReason = mapResultCodeToFailureReason(code),
                                    resultCode = code,
                                    errorCode = errorCode
                                )
                            )
                        }
                    }
                }
            } catch (t: Throwable) {
                android.util.Log.e("SmsStatusReceiver", "Failed to handle SMS status broadcast", t)
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }

    private suspend fun recordMessageMeta(
        context: Context,
        uri: Uri,
        sentAtMillis: Long = 0L,
        deliveredAtMillis: Long = 0L,
        failedAtMillis: Long = 0L,
        errorCode: Int = 0
    ) {
        val msgId = uri.lastPathSegment?.toLongOrNull() ?: return
        if (msgId <= 0L) return
        runCatching {
            val dao = AvaSmsDatabase.getInstance(context).smsMessageMetaDao()
            val existing = dao.getById(msgId)
            dao.upsert(
                SmsMessageMetaEntity(
                    messageId = msgId,
                    sentAtMillis = if (sentAtMillis > 0L) sentAtMillis else (existing?.sentAtMillis ?: 0L),
                    deliveredAtMillis = if (deliveredAtMillis > 0L) deliveredAtMillis else (existing?.deliveredAtMillis ?: 0L),
                    failedAtMillis = if (failedAtMillis > 0L) failedAtMillis else (existing?.failedAtMillis ?: 0L),
                    errorCode = if (errorCode != 0) errorCode else (existing?.errorCode ?: 0),
                    serviceCenter = existing?.serviceCenter.orEmpty()
                )
            )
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
 * Handles inline notification actions: Direct Reply, Mark as Read, Copy OTP, and Smart 15m Snooze.
 */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val notificationId = intent.getIntExtra(SmsNotificationHelper.EXTRA_NOTIFICATION_ID, -1)
        val threadId = intent.getLongExtra(SmsNotificationHelper.EXTRA_THREAD_ID, -1L)
        val address = intent.getStringExtra(SmsNotificationHelper.EXTRA_ADDRESS).orEmpty()

        when (intent.action) {
            SmsNotificationHelper.ACTION_COPY_OTP -> {
                val otp = intent.getStringExtra(SmsNotificationHelper.EXTRA_OTP_CODE).orEmpty()
                if (otp.isNotBlank()) {
                    val clipboard =
                        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    runCatching { clipboard?.setPrimaryClip(ClipData.newPlainText("OTP", otp)) }
                }
                if (notificationId != -1) {
                    runCatching { NotificationManagerCompat.from(context).cancel(notificationId) }
                }
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val (isPersian, _) = runCatching {
                            PreferencesRepository(context).readNotificationConfig()
                        }.getOrDefault(true to false)
                        if (threadId > 0L || address.isNotBlank()) {
                            TelephonySmsDataSource(context).markConversationAsRead(threadId, address)
                            UnreadBadgeManager.syncFromSystem(context)
                            IncomingSmsEventBus.notifyStoreChanged()
                        }
                        if (otp.isNotBlank()) {
                            val localizedOtp = PhoneNumberUtilsExt.localizeDigits(otp, isPersian)
                            val msg = if (isPersian) "کد $localizedOtp کپی شد" else "Copied: $otp"
                            showMainToast(context, msg)
                        }
                    } catch (t: Throwable) {
                        android.util.Log.e("NotifActionReceiver", "Copy OTP failed", t)
                    } finally {
                        runCatching { pendingResult.finish() }
                    }
                }
            }

            SmsNotificationHelper.ACTION_MARK_READ -> {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        if (threadId > 0L || address.isNotBlank()) {
                            TelephonySmsDataSource(context).markConversationAsRead(threadId, address)
                        }
                        if (notificationId != -1) {
                            NotificationManagerCompat.from(context).cancel(notificationId)
                        }
                        UnreadBadgeManager.syncFromSystem(context)
                        IncomingSmsEventBus.notifyStoreChanged()
                    } catch (t: Throwable) {
                        android.util.Log.e("NotifActionReceiver", "Mark read failed", t)
                    } finally {
                        runCatching { pendingResult.finish() }
                    }
                }
            }

            SmsNotificationHelper.ACTION_DIRECT_REPLY -> {
                val replyText = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(SmsNotificationHelper.KEY_DIRECT_REPLY)
                    ?.toString()
                    ?.trim()
                    .orEmpty()
                val subId = intent.getIntExtra(
                    SmsNotificationHelper.EXTRA_SUB_ID,
                    SubscriptionManager.INVALID_SUBSCRIPTION_ID
                )
                if (replyText.isNotEmpty() && address.isNotEmpty()) {
                    val pendingResult = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            SmsSender.sendSms(context, address, replyText, subId)
                            if (threadId > 0L || address.isNotBlank()) {
                                TelephonySmsDataSource(context).markConversationAsRead(threadId, address)
                            }
                            if (notificationId != -1) {
                                NotificationManagerCompat.from(context).cancel(notificationId)
                            }
                            UnreadBadgeManager.syncFromSystem(context)
                            IncomingSmsEventBus.notifyStoreChanged()
                            val (isPersian, _) = runCatching {
                                PreferencesRepository(context).readNotificationConfig()
                            }.getOrDefault(true to false)
                            showMainToast(
                                context,
                                if (isPersian) "پاسخ ارسال شد" else "Reply sent"
                            )
                        } catch (t: Throwable) {
                            android.util.Log.e("NotifActionReceiver", "Direct reply failed", t)
                        } finally {
                            runCatching { pendingResult.finish() }
                        }
                    }
                }
            }

            SmsNotificationHelper.ACTION_SNOOZE_REMINDER -> {
                val senderName = intent.getStringExtra(SmsNotificationHelper.EXTRA_SENDER_NAME).orEmpty()
                val body = intent.getStringExtra(SmsNotificationHelper.EXTRA_BODY).orEmpty()
                val subId = intent.getIntExtra(
                    SmsNotificationHelper.EXTRA_SUB_ID,
                    SubscriptionManager.INVALID_SUBSCRIPTION_ID
                )
                val alertMode = intent.getStringExtra(SmsNotificationHelper.EXTRA_ALERT_MODE)
                    ?.let { runCatching { CategoryAlertMode.valueOf(it) }.getOrNull() }
                    ?: CategoryAlertMode.NORMAL
                val categoryLabel = intent.getStringExtra(SmsNotificationHelper.EXTRA_CATEGORY_LABEL)

                if (notificationId != -1) {
                    NotificationManagerCompat.from(context).cancel(notificationId)
                }
                SmsNotificationHelper.scheduleSnoozeReminder(
                    context = context,
                    threadId = threadId,
                    address = address,
                    senderName = senderName,
                    body = body,
                    subscriptionId = subId,
                    alertMode = alertMode,
                    categoryLabel = categoryLabel
                )
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val (isPersian, _) = runCatching {
                            PreferencesRepository(context).readNotificationConfig()
                        }.getOrDefault(true to false)
                        showMainToast(
                            context,
                            if (isPersian) "۱۵ دقیقه دیگر دوباره یادآوری می‌شود"
                            else "Reminder snoozed for 15 minutes"
                        )
                    } catch (t: Throwable) {
                        android.util.Log.e("NotifActionReceiver", "Snooze failed", t)
                    } finally {
                        runCatching { pendingResult.finish() }
                    }
                }
            }

            SmsNotificationHelper.ACTION_FIRE_SNOOZE_REMINDER -> {
                val senderName = intent.getStringExtra(SmsNotificationHelper.EXTRA_SENDER_NAME).orEmpty()
                val body = intent.getStringExtra(SmsNotificationHelper.EXTRA_BODY).orEmpty()
                val subId = intent.getIntExtra(
                    SmsNotificationHelper.EXTRA_SUB_ID,
                    SubscriptionManager.INVALID_SUBSCRIPTION_ID
                )
                val alertMode = intent.getStringExtra(SmsNotificationHelper.EXTRA_ALERT_MODE)
                    ?.let { runCatching { CategoryAlertMode.valueOf(it) }.getOrNull() }
                    ?: CategoryAlertMode.NORMAL
                val categoryLabel = intent.getStringExtra(SmsNotificationHelper.EXTRA_CATEGORY_LABEL)

                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        // Only re-notify if the conversation is still unread and not currently open in foreground
                        val stillUnread = TelephonySmsDataSource(context)
                            .hasUnreadMessagesInThreadSync(threadId, address)
                        val viewingNow = IncomingSmsEventBus.isViewingConversation(threadId, address)
                        if (stillUnread && !viewingNow) {
                            val privacyConfig = runCatching {
                                PreferencesRepository(context).readNotificationPrivacyConfig()
                            }.getOrNull()
                            val isPersian = privacyConfig?.isPersian ?: true
                            val lockScreenPrivacy = privacyConfig?.lockScreenPrivacy ?: false
                            val hideAll = privacyConfig?.shouldHideContentFor(address) ?: false
                            val threadUnreadCount = TelephonySmsDataSource(context)
                                .countUnreadInThreadSync(threadId, address)
                                .coerceAtLeast(1)
                            val badgeEnabled = privacyConfig?.appIconBadgeEnabled ?: true
                            SmsNotificationHelper.showIncomingSmsNotification(
                                context = context,
                                senderName = senderName,
                                address = address,
                                body = body,
                                threadId = threadId,
                                subscriptionId = subId,
                                alertMode = alertMode,
                                categoryLabel = categoryLabel,
                                isPersian = isPersian,
                                lockScreenPrivacy = lockScreenPrivacy,
                                hideContentCompletely = hideAll,
                                isReminder = true,
                                threadUnreadCount = threadUnreadCount,
                                showBadge = badgeEnabled
                            )
                            UnreadBadgeManager.syncFromSystem(context)
                        }
                    } catch (t: Throwable) {
                        android.util.Log.e("NotifActionReceiver", "Reminder fire failed", t)
                    } finally {
                        runCatching { pendingResult.finish() }
                    }
                }
            }
        }
    }

    private fun showMainToast(context: Context, message: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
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
                val privacyConfig = runCatching {
                    PreferencesRepository(context).readNotificationPrivacyConfig()
                }.getOrNull()
                val hideContent = privacyConfig?.shouldHideContentFor(item.recipientAddress) ?: false
                val isPersian = privacyConfig?.isPersian ?: true

                if (sendResult.isSuccess) {
                    dao.deleteById(scheduledId)
                    IncomingSmsEventBus.notifyStoreChanged()
                    SmsNotificationHelper.showScheduledSmsStatusNotification(
                        context = context,
                        recipientName = item.recipientName.ifBlank { item.recipientAddress },
                        body = item.body,
                        success = true,
                        hideContent = hideContent,
                        isPersian = isPersian
                    )
                } else {
                    dao.updateStatus(scheduledId, ScheduledSmsStatus.FAILED.name)
                    SmsNotificationHelper.showScheduledSmsStatusNotification(
                        context = context,
                        recipientName = item.recipientName.ifBlank { item.recipientAddress },
                        body = item.body,
                        success = false,
                        hideContent = hideContent,
                        isPersian = isPersian
                    )
                }
            } catch (t: Throwable) {
                android.util.Log.e("ScheduledSmsReceiver", "Scheduled SMS failed", t)
            } finally {
                runCatching { pendingResult.finish() }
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
                UnreadBadgeManager.syncFromSystem(context)
            } catch (t: Throwable) {
                android.util.Log.e("BootRescheduleReceiver", "Boot reschedule failed", t)
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }
}
