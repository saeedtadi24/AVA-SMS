package com.example.sms

import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import com.example.data.telephony.DefaultSmsHelper

object SmsSender {

    const val ACTION_SMS_SENT = "com.example.ava_sms.ACTION_SMS_SENT"
    const val ACTION_SMS_DELIVERED = "com.example.ava_sms.ACTION_SMS_DELIVERED"
    const val EXTRA_MESSAGE_URI = "extra_message_uri"

    fun sendSms(
        context: Context,
        address: String,
        body: String,
        subscriptionId: Int = SubscriptionManager.INVALID_SUBSCRIPTION_ID
    ): Result<Uri?> {
        val cleanAddress = address.trim()
        val cleanBody = body.trim()
        if (cleanAddress.isEmpty() || cleanBody.isEmpty()) {
            return Result.failure(IllegalArgumentException("Empty recipient or body"))
        }
        if (!DefaultSmsHelper.hasSendSmsPermission(context)) {
            return Result.failure(SecurityException("SEND_SMS permission not granted"))
        }

        return runCatching {
            val smsManager = resolveSmsManager(context, subscriptionId)

            // When AVA SMS is the default SMS app, we must write the outgoing message
            // into Telephony.Sms ourselves. When another app is default, the system
            // automatically records outgoing SMS sent via SmsManager.
            var insertedUri: Uri? = null
            if (DefaultSmsHelper.isDefaultSmsApp(context)) {
                val values = ContentValues().apply {
                    put(Telephony.Sms.ADDRESS, cleanAddress)
                    put(Telephony.Sms.BODY, cleanBody)
                    put(Telephony.Sms.DATE, System.currentTimeMillis())
                    put(Telephony.Sms.READ, 1)
                    put(Telephony.Sms.SEEN, 1)
                    put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_OUTBOX)
                    put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_PENDING)
                    if (subscriptionId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && subscriptionId > 0) {
                        put(Telephony.Sms.SUBSCRIPTION_ID, subscriptionId)
                    }
                }
                insertedUri = runCatching {
                    context.contentResolver.insert(Telephony.Sms.CONTENT_URI, values)
                }.getOrNull()
            }

            val parts = smsManager.divideMessage(cleanBody)
            val requestCodeBase = (System.currentTimeMillis() and 0xFFFF).toInt()
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

            val sentIntents = ArrayList<PendingIntent>(parts.size)
            val deliveredIntents = ArrayList<PendingIntent>(parts.size)

            parts.indices.forEach { idx ->
                val sentIntent = Intent(context, SmsStatusReceiver::class.java).apply {
                    action = ACTION_SMS_SENT
                    insertedUri?.let { putExtra(EXTRA_MESSAGE_URI, it.toString()) }
                }
                val deliveredIntent = Intent(context, SmsStatusReceiver::class.java).apply {
                    action = ACTION_SMS_DELIVERED
                    insertedUri?.let { putExtra(EXTRA_MESSAGE_URI, it.toString()) }
                }
                sentIntents.add(
                    PendingIntent.getBroadcast(context, requestCodeBase + idx * 2, sentIntent, flags)
                )
                deliveredIntents.add(
                    PendingIntent.getBroadcast(context, requestCodeBase + idx * 2 + 1, deliveredIntent, flags)
                )
            }

            if (parts.size > 1) {
                smsManager.sendMultipartTextMessage(
                    cleanAddress,
                    null,
                    parts,
                    sentIntents,
                    deliveredIntents
                )
            } else {
                smsManager.sendTextMessage(
                    cleanAddress,
                    null,
                    cleanBody,
                    sentIntents.first(),
                    deliveredIntents.first()
                )
            }

            insertedUri
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveSmsManager(context: Context, subscriptionId: Int): SmsManager {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val base = context.getSystemService(SmsManager::class.java)
            if (subscriptionId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && subscriptionId > 0) {
                base.createForSubscriptionId(subscriptionId)
            } else {
                base
            }
        } else {
            if (subscriptionId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && subscriptionId > 0) {
                SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
            } else {
                SmsManager.getDefault()
            }
        }
    }
}
