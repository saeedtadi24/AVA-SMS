package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.sms.SmsNotificationHelper
import com.example.ui.AvaSmsApp
import com.example.ui.theme.AvaSmsTheme
import com.example.ui.viewmodel.AvaSmsViewModel
import com.example.util.EnStrings
import com.example.util.FaStrings
import com.example.util.LocalAppStrings
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: AvaSmsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        SmsNotificationHelper.ensureChannels(this)
        handleIncomingIntent(intent)

        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()

            val isPersian = when (prefs.language) {
                AppLanguage.PERSIAN -> true
                AppLanguage.ENGLISH -> false
                AppLanguage.SYSTEM -> {
                    val lang = Locale.getDefault().language.lowercase(Locale.US)
                    lang == "fa" || lang == "per" || lang == "fas"
                }
            }

            val darkTheme = when (prefs.themeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            val strings = if (isPersian) FaStrings else EnStrings
            val layoutDirection = if (isPersian) LayoutDirection.Rtl else LayoutDirection.Ltr

            AvaSmsTheme(
                darkTheme = darkTheme,
                dynamicColor = prefs.dynamicColor,
                isPersian = isPersian
            ) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides layoutDirection,
                    LocalAppStrings provides strings
                ) {
                    AvaSmsApp(viewModel = viewModel)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        com.example.sms.IncomingSmsEventBus.setAppForeground(true)
    }

    override fun onStop() {
        com.example.sms.IncomingSmsEventBus.setAppForeground(false)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshSystemState(forceReload = true)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return

        // Case 1: Tapped from AVA SMS notification
        val notifThreadId = intent.getLongExtra(SmsNotificationHelper.EXTRA_THREAD_ID, -1L)
        val notifAddress = intent.getStringExtra(SmsNotificationHelper.EXTRA_ADDRESS).orEmpty()
        if (notifThreadId > 0L || notifAddress.isNotBlank()) {
            intent.removeExtra(SmsNotificationHelper.EXTRA_THREAD_ID)
            intent.removeExtra(SmsNotificationHelper.EXTRA_ADDRESS)
            viewModel.openConversationFromNotification(notifThreadId, notifAddress)
            return
        }

        val action = intent.action
        val dataUri = intent.data
        val scheme = dataUri?.scheme?.lowercase(Locale.US)

        // Case 2: Opened a shared .avamodel bundle (e.g. received via Bluetooth OPP or Quick Share)
        if (action == Intent.ACTION_VIEW && dataUri != null &&
            (scheme == "content" || scheme == "file")
        ) {
            viewModel.importModelFromUri(dataUri)
            return
        }

        // Case 3: System Share Sheet (ACTION_SEND / ACTION_SEND_MULTIPLE for text and/or images)
        val isMessagingUriScheme = scheme in setOf("sms", "smsto", "mms", "mmsto")
        val isMmsSmsDirType = intent.type.equals("vnd.android-dir/mms-sms", ignoreCase = true)
        if ((action == Intent.ACTION_SEND || action == Intent.ACTION_SEND_MULTIPLE) &&
            !isMessagingUriScheme && !isMmsSmsDirType
        ) {
            val sharedText = extractSharedText(intent)
            val sharedImages = extractSharedImageUris(intent)
            if (sharedText.isNotBlank() || sharedImages.isNotEmpty()) {
                clearHandledIntent(intent)
                viewModel.receiveExternalShare(
                    text = sharedText,
                    rawImageUris = sharedImages
                )
                return
            }
        }

        // Case 4: Direct Default SMS App intents (sms:/smsto:/mms:/mmsto: or vnd.android-dir/mms-sms)
        val isDirectSmsAction = action == Intent.ACTION_SENDTO ||
            action == Intent.ACTION_SEND ||
            action == Intent.ACTION_VIEW ||
            (action == Intent.ACTION_MAIN && isMmsSmsDirType)
        if (isDirectSmsAction && (isMessagingUriScheme || isMmsSmsDirType)) {
            val recipient = extractSmsRecipient(intent, dataUri)
            val body = extractSmsBody(intent, dataUri)
            val attachedImages = extractSharedImageUris(intent)
            clearHandledIntent(intent)
            if (recipient.isNotBlank()) {
                viewModel.openConversationByAddress(
                    address = recipient,
                    displayName = null,
                    draftBody = body,
                    rawImageUris = attachedImages
                )
            } else if (body.isNotBlank() || attachedImages.isNotEmpty()) {
                viewModel.receiveExternalShare(
                    text = body,
                    rawImageUris = attachedImages
                )
            }
        }
    }

    private fun clearHandledIntent(intent: Intent) {
        intent.action = Intent.ACTION_MAIN
        intent.data = null
        intent.removeExtra(Intent.EXTRA_TEXT)
        intent.removeExtra(Intent.EXTRA_SUBJECT)
        intent.removeExtra(Intent.EXTRA_STREAM)
        intent.removeExtra("sms_body")
        intent.removeExtra("address")
        intent.clipData = null
    }

    private fun extractSmsRecipient(intent: Intent, dataUri: android.net.Uri?): String {
        val fromUri = dataUri?.schemeSpecificPart
            ?.substringBefore('?')
            ?.removePrefix("//")
            ?.let { runCatching { android.net.Uri.decode(it) }.getOrDefault(it) }
            ?.split(',', ';')
            ?.firstOrNull { it.isNotBlank() }
            ?.trim()
            .orEmpty()
        if (fromUri.isNotBlank()) return fromUri

        return intent.getStringExtra("address")
            ?.split(',', ';')
            ?.firstOrNull { it.isNotBlank() }
            ?.trim()
            .orEmpty()
    }

    private fun extractSmsBody(intent: Intent, dataUri: android.net.Uri?): String {
        val fromExtra = (intent.getStringExtra("sms_body")
            ?: intent.getStringExtra(Intent.EXTRA_TEXT)
            ?: intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString())
            ?.trim()
            .orEmpty()
        if (fromExtra.isNotBlank()) return fromExtra

        val ssp = dataUri?.schemeSpecificPart ?: return ""
        val queryIdx = ssp.indexOf('?')
        if (queryIdx < 0 || queryIdx >= ssp.lastIndex) return ""
        val rawQuery = ssp.substring(queryIdx + 1)
        for (pair in rawQuery.split('&')) {
            val eqIdx = pair.indexOf('=')
            if (eqIdx > 0) {
                val key = pair.substring(0, eqIdx).lowercase(Locale.US)
                if (key == "body" || key == "sms_body") {
                    val rawVal = pair.substring(eqIdx + 1)
                    return runCatching { android.net.Uri.decode(rawVal) }.getOrDefault(rawVal).trim()
                }
            }
        }
        return ""
    }

    private fun extractSharedText(intent: Intent): String {
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim().orEmpty()
        val extraText = (intent.getStringExtra(Intent.EXTRA_TEXT)
            ?: intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            ?: intent.getStringExtra("sms_body"))
            ?.trim()
            .orEmpty()

        val combined = when {
            subject.isNotBlank() && extraText.isNotBlank() && !extraText.contains(subject) ->
                "$subject\n$extraText"
            extraText.isNotBlank() -> extraText
            subject.isNotBlank() -> subject
            else -> ""
        }
        if (combined.isNotBlank()) return combined

        val clip = intent.clipData ?: return ""
        val clipTexts = buildList {
            for (i in 0 until clip.itemCount) {
                val item = clip.getItemAt(i)
                val text = item.text?.toString()?.trim()
                if (!text.isNullOrEmpty()) add(text)
            }
        }
        return clipTexts.joinToString("\n")
    }

    private fun extractSharedImageUris(intent: Intent): List<android.net.Uri> {
        val result = LinkedHashSet<android.net.Uri>()
        if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
            androidx.core.content.IntentCompat
                .getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, android.net.Uri::class.java)
                ?.forEach { uri -> result.add(uri) }
        } else {
            androidx.core.content.IntentCompat
                .getParcelableExtra(intent, Intent.EXTRA_STREAM, android.net.Uri::class.java)
                ?.let { uri -> result.add(uri) }
        }
        if (result.isEmpty()) {
            val clip = intent.clipData
            if (clip != null) {
                for (i in 0 until clip.itemCount) {
                    clip.getItemAt(i).uri?.let { uri -> result.add(uri) }
                }
            }
        }
        return result.toList()
    }
}
