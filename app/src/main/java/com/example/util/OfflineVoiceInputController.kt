package com.example.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.ModelDownloadListener
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import java.util.concurrent.Executor

enum class VoiceLocale(val tag: String, val baseCode: String) {
    PERSIAN("fa-IR", "fa"),
    ENGLISH("en-US", "en")
}

enum class VoiceErrorType {
    UNAVAILABLE,
    NO_MATCH,
    OFFLINE_PACK_MISSING,
    GENERIC
}

sealed interface VoiceModelDownloadState {
    data object Idle : VoiceModelDownloadState
    data object CheckingSupport : VoiceModelDownloadState
    data class Downloading(val progressPercent: Int? = null) : VoiceModelDownloadState
    data object Scheduled : VoiceModelDownloadState
    data object Success : VoiceModelDownloadState
    data object UnsupportedOffline : VoiceModelDownloadState
    data class Error(val errorCode: Int, val isNetworkError: Boolean) : VoiceModelDownloadState
}

data class VoiceInputState(
    val isListening: Boolean = false,
    val isFinalizing: Boolean = false,
    val isOnDeviceMode: Boolean = false,
    val useStandardFallback: Boolean = false,
    val rmsDb: Float = 0f,
    val partialText: String = "",
    val voiceLocale: VoiceLocale = VoiceLocale.PERSIAN,
    val downloadState: VoiceModelDownloadState = VoiceModelDownloadState.Idle
)

/**
 * Manages offline-first on-device speech-to-text dictation using Android's
 * SpeechRecognizer (createOnDeviceSpeechRecognizer on Android 12+ with
 * checkRecognitionSupport + ModelDownloadListener on API 33/34+, plus seamless
 * fallback to standard SpeechRecognizer when an OEM engine lacks an offline pack
 * for a given locale such as fa-IR).
 */
class OfflineVoiceInputController(
    private val context: Context,
    initialLocale: VoiceLocale,
    private val onFinalTranscript: (String) -> Unit,
    private val onError: (VoiceErrorType) -> Unit
) {

    private var speechRecognizer: SpeechRecognizer? = null
    private var usingOnDeviceRecognizer: Boolean = false
    private var lastCapturedPartial: String = ""
    private var isCancelledByUser: Boolean = false
    private var resolvedLocaleTags: MutableMap<VoiceLocale, String> = mutableMapOf()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val mainExecutor = Executor { command -> mainHandler.post(command) }
    private var finalizeTimeoutRunnable: Runnable? = null

    private val _state = MutableStateFlow(
        VoiceInputState(
            isListening = false,
            isFinalizing = false,
            isOnDeviceMode = isOnDeviceAvailable(),
            useStandardFallback = false,
            voiceLocale = initialLocale
        )
    )
    val state: StateFlow<VoiceInputState> = _state.asStateFlow()

    fun isOnDeviceAvailable(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    }

    fun isAnyRecognizerAvailable(): Boolean {
        return isOnDeviceAvailable() || SpeechRecognizer.isRecognitionAvailable(context)
    }

    fun canTriggerModelDownload(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && isAnyRecognizerAvailable()
    }

    fun setVoiceLocale(locale: VoiceLocale) {
        val wasListening = _state.value.isListening
        _state.update {
            it.copy(
                voiceLocale = locale,
                downloadState = VoiceModelDownloadState.Idle
            )
        }
        if (wasListening) {
            cancelListening()
            startListening(locale)
        }
    }

    fun toggleVoiceLocale(): VoiceLocale {
        val next = if (_state.value.voiceLocale == VoiceLocale.PERSIAN) {
            VoiceLocale.ENGLISH
        } else {
            VoiceLocale.PERSIAN
        }
        setVoiceLocale(next)
        return next
    }

    fun enableStandardRecognizerFallback() {
        destroyRecognizerOnly()
        _state.update {
            it.copy(
                useStandardFallback = true,
                isOnDeviceMode = false,
                downloadState = VoiceModelDownloadState.Idle
            )
        }
    }

    fun resetDownloadState() {
        _state.update { it.copy(downloadState = VoiceModelDownloadState.Idle) }
    }

    fun startListening(localeOverride: VoiceLocale? = null) {
        val targetLocale = localeOverride ?: _state.value.voiceLocale
        if (!isAnyRecognizerAvailable()) {
            onError(VoiceErrorType.UNAVAILABLE)
            return
        }

        clearFinalizeTimeout()
        isCancelledByUser = false
        lastCapturedPartial = ""

        ensureRecognizer()
        val recognizer = speechRecognizer
        if (recognizer == null) {
            onError(VoiceErrorType.UNAVAILABLE)
            return
        }

        val preferOffline = !_state.value.useStandardFallback
        val intent = buildRecognizerIntent(targetLocale, preferOffline = preferOffline)
        _state.update {
            it.copy(
                isListening = true,
                isFinalizing = false,
                isOnDeviceMode = usingOnDeviceRecognizer,
                partialText = "",
                rmsDb = 0f,
                voiceLocale = targetLocale
            )
        }

        runCatching {
            recognizer.startListening(intent)
        }.onFailure {
            _state.update { s ->
                s.copy(isListening = false, isFinalizing = false, partialText = "", rmsDb = 0f)
            }
            onError(VoiceErrorType.UNAVAILABLE)
        }
    }

    /**
     * Gracefully stops recording on hold-to-talk release while preserving any
     * captured partial speech until onResults() returns or safety timeout fires.
     */
    fun stopListening() {
        if (!_state.value.isListening) return
        val captured = _state.value.partialText.trim().ifEmpty { lastCapturedPartial }
        lastCapturedPartial = captured
        _state.update { it.copy(isListening = false, isFinalizing = true, rmsDb = 0f) }

        runCatching { speechRecognizer?.stopListening() }

        clearFinalizeTimeout()
        val timeout = Runnable {
            if (_state.value.isFinalizing) {
                val fallback = lastCapturedPartial.trim()
                lastCapturedPartial = ""
                _state.update { it.copy(isFinalizing = false, partialText = "", rmsDb = 0f) }
                runCatching { speechRecognizer?.cancel() }
                if (fallback.isNotEmpty() && !isCancelledByUser) {
                    onFinalTranscript(fallback)
                }
            }
        }
        finalizeTimeoutRunnable = timeout
        mainHandler.postDelayed(timeout, 1500L)
    }

    fun cancelListening() {
        clearFinalizeTimeout()
        isCancelledByUser = true
        lastCapturedPartial = ""
        runCatching { speechRecognizer?.cancel() }
        _state.update {
            it.copy(isListening = false, isFinalizing = false, partialText = "", rmsDb = 0f)
        }
    }

    /**
     * Inspects actual on-device language availability on Android 13+ before attempting download.
     */
    fun checkOfflineModelSupport(locale: VoiceLocale = _state.value.voiceLocale) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            _state.update { it.copy(downloadState = VoiceModelDownloadState.UnsupportedOffline) }
            return
        }

        ensureRecognizer(forceOnDevice = true)
        val recognizer = speechRecognizer
        if (recognizer == null) {
            _state.update { it.copy(downloadState = VoiceModelDownloadState.UnsupportedOffline) }
            return
        }

        _state.update { it.copy(downloadState = VoiceModelDownloadState.CheckingSupport) }
        val checkIntent = buildCleanModelIntent(locale.tag)

        runCatching {
            recognizer.checkRecognitionSupport(
                checkIntent,
                mainExecutor,
                object : RecognitionSupportCallback {
                    override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                        val installed = findMatchingTag(
                            recognitionSupport.installedOnDeviceLanguages,
                            locale
                        )
                        val pending = findMatchingTag(
                            recognitionSupport.pendingOnDeviceLanguages,
                            locale
                        )
                        val supported = findMatchingTag(
                            recognitionSupport.supportedOnDeviceLanguages,
                            locale
                        )

                        when {
                            installed != null -> {
                                resolvedLocaleTags[locale] = installed
                                _state.update {
                                    it.copy(
                                        useStandardFallback = false,
                                        downloadState = VoiceModelDownloadState.Success
                                    )
                                }
                            }
                            pending != null -> {
                                resolvedLocaleTags[locale] = pending
                                _state.update {
                                    it.copy(downloadState = VoiceModelDownloadState.Scheduled)
                                }
                            }
                            supported != null -> {
                                resolvedLocaleTags[locale] = supported
                                _state.update {
                                    it.copy(downloadState = VoiceModelDownloadState.Idle)
                                }
                            }
                            else -> {
                                _state.update {
                                    it.copy(downloadState = VoiceModelDownloadState.UnsupportedOffline)
                                }
                            }
                        }
                    }

                    override fun onError(error: Int) {
                        _state.update {
                            it.copy(downloadState = VoiceModelDownloadState.Idle)
                        }
                    }
                }
            )
        }.onFailure {
            _state.update { it.copy(downloadState = VoiceModelDownloadState.Idle) }
        }
    }

    /**
     * Triggers offline model download with full Android 14+ ModelDownloadListener
     * progress/error callbacks (and Android 13 support check before triggering).
     */
    fun requestOfflineModelDownload(locale: VoiceLocale = _state.value.voiceLocale) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            _state.update { it.copy(downloadState = VoiceModelDownloadState.UnsupportedOffline) }
            return
        }

        ensureRecognizer(forceOnDevice = true)
        val recognizer = speechRecognizer
        if (recognizer == null) {
            _state.update { it.copy(downloadState = VoiceModelDownloadState.UnsupportedOffline) }
            return
        }

        _state.update { it.copy(downloadState = VoiceModelDownloadState.CheckingSupport) }

        val checkIntent = buildCleanModelIntent(resolvedLocaleTags[locale] ?: locale.tag)
        runCatching {
            recognizer.checkRecognitionSupport(
                checkIntent,
                mainExecutor,
                object : RecognitionSupportCallback {
                    override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                        val installed = findMatchingTag(
                            recognitionSupport.installedOnDeviceLanguages,
                            locale
                        )
                        if (installed != null) {
                            resolvedLocaleTags[locale] = installed
                            _state.update {
                                it.copy(
                                    useStandardFallback = false,
                                    downloadState = VoiceModelDownloadState.Success
                                )
                            }
                            return
                        }

                        val pending = findMatchingTag(
                            recognitionSupport.pendingOnDeviceLanguages,
                            locale
                        )
                        if (pending != null) {
                            resolvedLocaleTags[locale] = pending
                            _state.update {
                                it.copy(downloadState = VoiceModelDownloadState.Scheduled)
                            }
                            return
                        }

                        val downloadableTag = findMatchingTag(
                            recognitionSupport.supportedOnDeviceLanguages,
                            locale
                        )
                        if (downloadableTag == null) {
                            _state.update {
                                it.copy(downloadState = VoiceModelDownloadState.UnsupportedOffline)
                            }
                            return
                        }

                        resolvedLocaleTags[locale] = downloadableTag
                        startModelDownloadWithTag(recognizer, downloadableTag)
                    }

                    override fun onError(error: Int) {
                        // Some OEM recognizers don't implement checkRecognitionSupport;
                        // fall through and attempt triggerModelDownload directly.
                        startModelDownloadWithTag(recognizer, resolvedLocaleTags[locale] ?: locale.tag)
                    }
                }
            )
        }.onFailure {
            startModelDownloadWithTag(recognizer, resolvedLocaleTags[locale] ?: locale.tag)
        }
    }

    private fun startModelDownloadWithTag(recognizer: SpeechRecognizer, languageTag: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return

        val downloadIntent = buildCleanModelIntent(languageTag)
        _state.update { it.copy(downloadState = VoiceModelDownloadState.Downloading(progressPercent = null)) }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                recognizer.triggerModelDownload(
                    downloadIntent,
                    mainExecutor,
                    object : ModelDownloadListener {
                        override fun onProgress(completedPercent: Int) {
                            _state.update {
                                it.copy(
                                    downloadState = VoiceModelDownloadState.Downloading(
                                        progressPercent = completedPercent.coerceIn(0, 100)
                                    )
                                )
                            }
                        }

                        override fun onSuccess() {
                            _state.update {
                                it.copy(
                                    useStandardFallback = false,
                                    downloadState = VoiceModelDownloadState.Success
                                )
                            }
                        }

                        override fun onScheduled() {
                            _state.update {
                                it.copy(downloadState = VoiceModelDownloadState.Scheduled)
                            }
                        }

                        override fun onError(error: Int) {
                            val isNetwork = error == SpeechRecognizer.ERROR_NETWORK ||
                                error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                                error == SpeechRecognizer.ERROR_SERVER ||
                                error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED
                            val isUnsupported = error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                                error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
                            _state.update {
                                it.copy(
                                    downloadState = if (isUnsupported) {
                                        VoiceModelDownloadState.UnsupportedOffline
                                    } else {
                                        VoiceModelDownloadState.Error(
                                            errorCode = error,
                                            isNetworkError = isNetwork
                                        )
                                    }
                                )
                            }
                        }
                    }
                )
            }.onFailure {
                _state.update {
                    it.copy(
                        downloadState = VoiceModelDownloadState.Error(
                            errorCode = SpeechRecognizer.ERROR_CLIENT,
                            isNetworkError = false
                        )
                    )
                }
            }
        } else {
            // Android 13 (API 33) only has 1-arg triggerModelDownload without progress callbacks
            val triggered = runCatching {
                recognizer.triggerModelDownload(downloadIntent)
                true
            }.getOrDefault(false)
            _state.update {
                it.copy(
                    downloadState = if (triggered) {
                        VoiceModelDownloadState.Scheduled
                    } else {
                        VoiceModelDownloadState.UnsupportedOffline
                    }
                )
            }
        }
    }

    fun destroy() {
        clearFinalizeTimeout()
        isCancelledByUser = true
        lastCapturedPartial = ""
        destroyRecognizerOnly()
        _state.update {
            it.copy(
                isListening = false,
                isFinalizing = false,
                partialText = "",
                rmsDb = 0f,
                downloadState = VoiceModelDownloadState.Idle
            )
        }
    }

    private fun destroyRecognizerOnly() {
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    private fun clearFinalizeTimeout() {
        finalizeTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        finalizeTimeoutRunnable = null
    }

    private fun ensureRecognizer(forceOnDevice: Boolean = false) {
        val wantOnDevice = (forceOnDevice || !_state.value.useStandardFallback) &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

        if (speechRecognizer != null && usingOnDeviceRecognizer == wantOnDevice) return
        destroyRecognizerOnly()

        val created = if (wantOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            usingOnDeviceRecognizer = true
            runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }.getOrNull()
        } else {
            null
        } ?: run {
            usingOnDeviceRecognizer = false
            runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        }

        created?.setRecognitionListener(listener)
        speechRecognizer = created
    }

    private fun buildCleanModelIntent(languageTag: String): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
        }
    }

    private fun buildRecognizerIntent(locale: VoiceLocale, preferOffline: Boolean): Intent {
        val languageTag = resolvedLocaleTags[locale] ?: locale.tag
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            if (preferOffline) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        }
    }

    private fun findMatchingTag(languages: List<String>, locale: VoiceLocale): String? {
        val exact = languages.firstOrNull { it.equals(locale.tag, ignoreCase = true) }
        if (exact != null) return exact
        return languages.firstOrNull { tag ->
            val lower = tag.lowercase(Locale.US)
            lower == locale.baseCode || lower.startsWith("${locale.baseCode}-") || lower.startsWith("${locale.baseCode}_")
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (!isCancelledByUser) {
                _state.update { it.copy(isListening = true, isFinalizing = false) }
            }
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            if (!_state.value.isListening) return
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            _state.update { it.copy(rmsDb = normalized) }
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            _state.update { it.copy(rmsDb = 0f) }
        }

        override fun onError(error: Int) {
            clearFinalizeTimeout()
            val fallbackPartial = lastCapturedPartial.trim()
                .ifEmpty { _state.value.partialText.trim() }
            val wasCancelled = isCancelledByUser

            lastCapturedPartial = ""
            _state.update {
                it.copy(isListening = false, isFinalizing = false, partialText = "", rmsDb = 0f)
            }

            if (wasCancelled) return

            if (fallbackPartial.isNotEmpty() &&
                (error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                    error == SpeechRecognizer.ERROR_NO_MATCH ||
                    error == SpeechRecognizer.ERROR_CLIENT)
            ) {
                onFinalTranscript(fallbackPartial)
                return
            }

            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> onError(VoiceErrorType.NO_MATCH)

                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                    onError(VoiceErrorType.OFFLINE_PACK_MISSING)
                }

                SpeechRecognizer.ERROR_CLIENT -> Unit
                else -> onError(VoiceErrorType.GENERIC)
            }
        }

        override fun onResults(results: Bundle?) {
            clearFinalizeTimeout()
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val best = matches?.firstOrNull()?.trim().orEmpty()
            val fallbackPartial = lastCapturedPartial.trim()
                .ifEmpty { _state.value.partialText.trim() }
            val wasCancelled = isCancelledByUser

            lastCapturedPartial = ""
            _state.update {
                it.copy(isListening = false, isFinalizing = false, partialText = "", rmsDb = 0f)
            }

            if (wasCancelled) return

            val finalText = best.ifEmpty { fallbackPartial }
            if (finalText.isNotEmpty()) {
                onFinalTranscript(finalText)
            } else {
                onError(VoiceErrorType.NO_MATCH)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (isCancelledByUser) return
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (partial.isNotEmpty()) {
                lastCapturedPartial = partial
                _state.update { it.copy(partialText = partial) }
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    companion object {
        fun appendTranscript(existing: String, addition: String): String {
            val cleanAdd = addition.trim()
            if (cleanAdd.isEmpty()) return existing
            if (existing.isBlank()) return cleanAdd
            return if (existing.endsWith(" ") || existing.endsWith("\n")) {
                existing + cleanAdd
            } else {
                "$existing $cleanAdd"
            }
        }

        fun openSpeechSettings(context: Context): Boolean {
            val candidates = listOf(
                // Direct Google Speech Recognition & Synthesis offline pack settings
                Intent().setComponent(
                    ComponentName(
                        "com.google.android.tts",
                        "com.google.android.apps.speech.tts.googletts.settings.OfflineSpeechRecognitionSettingsActivity"
                    )
                ),
                Intent().setComponent(
                    ComponentName(
                        "com.google.android.googlequicksearchbox",
                        "com.google.android.voicesearch.greco3.languagepack.InstallActivity"
                    )
                ),
                Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
                Intent("com.android.settings.VOICE_INPUT_SETTINGS"),
                Intent(Settings.ACTION_INPUT_METHOD_SETTINGS),
                Intent(Settings.ACTION_SETTINGS)
            )
            for (candidate in candidates) {
                candidate.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val launched = runCatching {
                    context.startActivity(candidate)
                    true
                }.getOrDefault(false)
                if (launched) return true
            }
            return false
        }

        fun openGoogleSpeechPlayStore(context: Context): Boolean {
            val marketIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("market://details?id=com.google.android.tts")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(marketIntent); true }.getOrDefault(false)) {
                return true
            }
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.tts")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching { context.startActivity(webIntent); true }.getOrDefault(false)
        }
    }
}
