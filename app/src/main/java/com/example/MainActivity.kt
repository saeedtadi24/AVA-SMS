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
            viewModel.openConversationFromNotification(notifThreadId, notifAddress)
            return
        }

        // Case 2: Opened a shared .avamodel bundle (e.g. received via Bluetooth OPP or Quick Share)
        val action = intent.action
        val dataUri = intent.data
        if (action == Intent.ACTION_VIEW && dataUri != null &&
            (dataUri.scheme == "content" || dataUri.scheme == "file")
        ) {
            viewModel.importModelFromUri(dataUri)
            return
        }

        // Case 3: Opened via system sms:/smsto:/mms:/mmsto: or ACTION_SEND/ACTION_SENDTO
        if (action == Intent.ACTION_SENDTO || action == Intent.ACTION_SEND || action == Intent.ACTION_VIEW) {
            val recipient = intent.data?.schemeSpecificPart
                ?.substringBefore('?')
                ?.trim()
                .orEmpty()
            val body = intent.getStringExtra("sms_body")
                ?: intent.getStringExtra(Intent.EXTRA_TEXT)
                ?: ""
            if (recipient.isNotBlank()) {
                viewModel.openConversationByAddress(
                    address = recipient,
                    displayName = null,
                    draftBody = body
                )
            }
        }
    }
}
