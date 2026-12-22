package com.example.sos

import android.content.Context
import com.example.data.local.AvaSmsDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.toEntity
import com.example.model.SosDeliveryStatus
import com.example.model.SosHistoryEvent
import com.example.model.SosTriggerSource
import com.example.util.PhoneNumberUtilsExt
import java.util.Locale

/**
 * Checks incoming SMS messages for a configured secret keyword from a trusted emergency contact.
 * Triggers a rate-limited location reply via SosLocationService (or safe cached fallback on
 * restricted Android 12-16 background starts).
 */
object SosKeywordReceiverHandler {

    suspend fun handleIfKeywordMatch(
        context: Context,
        sender: String,
        body: String
    ): Boolean {
        val cleanBody = normalizeKeyword(body)
        if (cleanBody.isBlank()) return false

        val sosPrefs = SosPreferencesRepository(context).getSettingsSync()
        if (!sosPrefs.autoReplyEnabled) return false

        val secretNormalized = normalizeKeyword(sosPrefs.secretKeyword)
        if (secretNormalized.length < 3) return false

        // Exact keyword match (or standalone word surrounded by spaces)
        val isMatch = cleanBody == secretNormalized ||
            cleanBody.split(Regex("\\s+")).any { it == secretNormalized }
        if (!isMatch) return false

        val senderKey = PhoneNumberUtilsExt.matchKey(sender)
        if (senderKey.isBlank()) return false

        val db = AvaSmsDatabase.getInstance(context)
        val trustedContacts = db.emergencyContactDao().getAllSync()
        val matchedContact = trustedContacts.firstOrNull {
            it.allowKeywordRequest && it.matchKey == senderKey
        } ?: return false

        if (!SosCoordinator.canReplyToKeyword(senderKey, sosPrefs.cooldownSeconds)) {
            runCatching {
                db.sosHistoryDao().insert(
                    SosHistoryEvent(
                        triggerSource = SosTriggerSource.SMS_KEYWORD_AUTO_REPLY,
                        requesterAddress = matchedContact.phoneNumber,
                        recipientCount = 0,
                        status = SosDeliveryStatus.RATE_LIMITED,
                        note = "Cooldown active",
                        timestampMillis = System.currentTimeMillis()
                    ).toEntity()
                )
            }
            return true
        }

        val (isPersian, _) = runCatching {
            PreferencesRepository(context).readNotificationConfig()
        }.getOrDefault(true to false)

        val hasBgLocation = SosPermissionHelper.hasBackgroundLocation(context)
        val started = if (hasBgLocation) {
            SosLocationService.startRemoteQuery(context, matchedContact.phoneNumber)
        } else {
            false
        }

        if (!started) {
            // Safe Android 12-16 fallback when background FGS start isn't allowed or bg location not granted
            SosCoordinator.executeDispatch(
                context = context,
                source = SosTriggerSource.SMS_KEYWORD_AUTO_REPLY,
                requesterAddress = matchedContact.phoneNumber,
                useCachedOnly = true
            )
            if (!hasBgLocation) {
                SosCoordinator.showStatusNotification(
                    context = context,
                    title = if (isPersian) "درخواست موقعیت از ${matchedContact.name}" else "Location request from ${matchedContact.name}",
                    body = if (isPersian) {
                        "برای ارسال دقیق موقعیت در پس‌زمینه، مجوز موقعیت «همیشه مجاز» را در تب ایمنی فعال کنید."
                    } else {
                        "Enable 'Allow all the time' location permission in SOS tab for live background replies."
                    },
                    openTriggerOnTap = true
                )
            }
        }
        return true
    }

    private fun normalizeKeyword(raw: String): String {
        val enDigits = PhoneNumberUtilsExt.toEnglishDigits(raw.trim())
        return enDigits
            .replace('\u064A', '\u06CC') // Arabic Yeh -> Persian Yeh
            .replace('\u0643', '\u06A9') // Arabic Kaf -> Persian Kaf
            .replace('\u200C', ' ')
            .lowercase(Locale.US)
            .trim()
    }
}
