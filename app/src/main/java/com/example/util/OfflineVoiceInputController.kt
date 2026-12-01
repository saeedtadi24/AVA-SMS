package com.example.util

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class VoiceLocale(val tag: String) {
    PERSIAN("fa-IR"),
    ENGLISH("en-US")
}

enum class VoiceErrorType {
    UNAVAILABLE,
    NO_MATCH,
    OFFLINE_PACK_MISSING,
    GENERIC
}

data class VoiceInputState(
    val isListening: Boolean = false,
    val isFinalizing: Boolean = false,
    val isOnDeviceMode: Boolean = false,
    val rmsDb: Float = 0f,
    val partialText: String = "",
    val voiceLocale: VoiceLocale = VoiceLocale.PERSIAN
)

/**
 * Manages offline-first on-device speech-to-text dictation using Android's
 * SpeechRecognizer (createOnDeviceSpeechRecognizer on Android 12+ with
 * EXTRA_PREFER_OFFLINE fallback on older Android versions), with race-safe
 * hold-to-talk finalization and API 33+ offline pack download support.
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

    private val mainHandler = Handler(Looper.getMainLooper())
    private var finalizeTimeoutRunnable: Runnable? = null

    private val _state = MutableStateFlow(
        VoiceInputState(
            isListening = false,
            isFinalizing = false,
            isOnDeviceMode = isOnDeviceAvailable(),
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
        _state.update { it.copy(voiceLocale = locale) }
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

        val intent = buildRecognizerIntent(targetLocale)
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

    fun requestOfflineModelDownload(locale: VoiceLocale = _state.value.voiceLocale): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        ensureRecognizer()
        val recognizer = speechRecognizer ?: return false
        return runCatching {
            recognizer.triggerModelDownload(buildRecognizerIntent(locale))
            true
        }.getOrDefault(false)
    }

    fun destroy() {
        clearFinalizeTimeout()
        isCancelledByUser = true
        lastCapturedPartial = ""
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
        _state.update {
            it.copy(isListening = false, isFinalizing = false, partialText = "", rmsDb = 0f)
        }
    }

    private fun clearFinalizeTimeout() {
        finalizeTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        finalizeTimeoutRunnable = null
    }

    private fun ensureRecognizer() {
        if (speechRecognizer != null) return

        val created = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        ) {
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

    private fun buildRecognizerIntent(locale: VoiceLocale): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.tag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, locale.tag)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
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
            val currentLocale = _state.value.voiceLocale
            val wasCancelled = isCancelledByUser

            lastCapturedPartial = ""
            _state.update {
                it.copy(isListening = false, isFinalizing = false, partialText = "", rmsDb = 0f)
            }

            if (wasCancelled) return

            // Preserve captured speech if recognizer ended with timeout/no-match on button release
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
                    requestOfflineModelDownload(currentLocale)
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
    }
}
