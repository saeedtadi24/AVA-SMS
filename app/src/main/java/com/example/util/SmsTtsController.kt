package com.example.util

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.model.TtsEngineType
import com.example.model.TtsVoiceGenderPreference
import com.example.model.TtsVoicePersona
import com.example.model.UserPreferences
import com.example.tts.PersianSpeechNormalizer
import com.example.tts.ResolvedTtsModelFiles
import com.example.tts.SherpaNeuralTtsEngine
import com.example.tts.TtsModelManager
import com.example.tts.TtsModelSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

sealed interface TtsPlaybackSource {
    data object None : TtsPlaybackSource
    data class Message(val messageId: Long, val isIncoming: Boolean) : TtsPlaybackSource
    data object Draft : TtsPlaybackSource
    data object Sample : TtsPlaybackSource
    data class ModelPreview(val modelId: String) : TtsPlaybackSource
}

data class TtsPlaybackState(
    val isReady: Boolean = false,
    val isSynthesizing: Boolean = false,
    val isSpeaking: Boolean = false,
    val activeSource: TtsPlaybackSource = TtsPlaybackSource.None,
    val previewText: String = "",
    val detectedLocale: VoiceLocale = VoiceLocale.PERSIAN,
    val usingNeuralEngine: Boolean = true,
    val activeVoiceNameFa: String = "",
    val activeVoiceNameEn: String = "",
    val activePersona: TtsVoicePersona = TtsVoicePersona.CONVERSATIONAL,
    val speechRate: Float = 1.0f,
    val speechPitch: Float = 1.0f,
    val progressFraction: Float = 0f,
    val isSystemPersianAvailable: Boolean = false,
    val isSystemEnglishAvailable: Boolean = false,
    val lastErrorMessage: String? = null
)

/**
 * Unified offline Text-to-Speech controller supporting:
 * 1) Phone-independent Sherpa-ONNX + Piper VITS Neural Offline models (multiple Persian & English voices)
 * 2) Smart Hybrid mode (Neural first, automatic Android System TTS fallback)
 * 3) Android System TTS mode
 *
 * Handles automatic Persian/English text detection, URL/OTP normalization, AudioFocus ducking,
 * live progress tracking, instant speed changes, and missing-model guidance.
 */
class SmsTtsController(
    context: Context,
    initialPreferences: UserPreferences = UserPreferences(),
    private val defaultLocale: VoiceLocale = VoiceLocale.PERSIAN,
    private val onMissingNeuralModel: (VoiceLocale) -> Unit = {},
    private val onMissingSystemVoicePack: (VoiceLocale) -> Unit = {},
    private val onTtsUnavailable: (String?) -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val sessionCounter = AtomicInteger(0)
    private val isDestroyed = java.util.concurrent.atomic.AtomicBoolean(false)
    private var isUpdatingPrefs: Boolean = false

    private val ttsModelManager = TtsModelManager.getInstance(appContext)
    private val neuralEngine = SherpaNeuralTtsEngine.getInstance()

    private var preferences: UserPreferences = initialPreferences
    private var systemTts: TextToSpeech? = null
    private var systemInitFailed: Boolean = false
    private var audioFocusRequest: AudioFocusRequest? = null

    private var currentSessionId: Int = 0
    private var currentChunks: List<String> = emptyList()
    private var currentRawText: String = ""
    private var currentSource: TtsPlaybackSource = TtsPlaybackSource.None
    private var currentLocale: VoiceLocale = defaultLocale
    private var currentModelOverride: ResolvedTtsModelFiles? = null
    private var pendingSystemSpeak: (() -> Unit)? = null

    private val _state = MutableStateFlow(
        TtsPlaybackState(
            speechRate = initialPreferences.ttsSpeechRate.coerceIn(0.5f, 2.0f),
            speechPitch = initialPreferences.ttsSpeechPitch.coerceIn(0.7f, 1.4f),
            detectedLocale = defaultLocale,
            usingNeuralEngine = initialPreferences.ttsEngineType != TtsEngineType.ANDROID_SYSTEM,
            activePersona = initialPreferences.ttsVoicePersona
        )
    )
    val state: StateFlow<TtsPlaybackState> = _state.asStateFlow()

    init {
        neuralEngine.initCache(appContext)
        initSystemTtsEngine()
    }

    private fun initSystemTtsEngine() {
        systemTts = runCatching {
            TextToSpeech(appContext) { status ->
                mainHandler.post {
                    if (isDestroyed.get()) return@post
                    if (status == TextToSpeech.SUCCESS) {
                        configureSystemTtsAttributes()
                        refreshSystemVoiceAvailability()
                        _state.update { it.copy(isReady = true) }
                        pendingSystemSpeak?.let { pending ->
                            pendingSystemSpeak = null
                            pending()
                        }
                    } else {
                        systemInitFailed = true
                        _state.update { it.copy(isReady = false) }
                        pendingSystemSpeak = null
                    }
                }
            }
        }.getOrElse {
            systemInitFailed = true
            null
        }
    }

    private fun configureSystemTtsAttributes() {
        val engine = systemTts ?: return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        runCatching { engine.setAudioAttributes(attrs) }
        runCatching { engine.setSpeechRate(_state.value.speechRate) }
        runCatching { engine.setPitch(_state.value.speechPitch) }

        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                val (sessionId, chunkIndex) = parseUtteranceId(utteranceId) ?: return
                mainHandler.post {
                    if (sessionId != currentSessionId) return@post
                    val total = currentChunks.size.coerceAtLeast(1)
                    val progress = ((chunkIndex.toFloat() + 0.15f) / total.toFloat()).coerceIn(0.05f, 0.95f)
                    _state.update {
                        it.copy(
                            isSynthesizing = false,
                            isSpeaking = true,
                            progressFraction = progress
                        )
                    }
                }
            }

            override fun onDone(utteranceId: String?) {
                val (sessionId, chunkIndex) = parseUtteranceId(utteranceId) ?: return
                mainHandler.post {
                    if (sessionId != currentSessionId) return@post
                    val total = currentChunks.size.coerceAtLeast(1)
                    if (chunkIndex >= total - 1) {
                        finishPlaybackState()
                    } else {
                        val progress = ((chunkIndex + 1).toFloat() / total.toFloat()).coerceIn(0.1f, 0.98f)
                        _state.update { it.copy(progressFraction = progress) }
                    }
                }
            }

            @Deprecated("Deprecated in Android API")
            override fun onError(utteranceId: String?) {
                handleSystemError(utteranceId)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                handleSystemError(utteranceId)
            }
        })
    }

    private fun handleSystemError(utteranceId: String?) {
        val parsed = parseUtteranceId(utteranceId)
        mainHandler.post {
            if (parsed != null && parsed.first != currentSessionId) return@post
            finishPlaybackState(errorMessage = "System TTS playback error")
            onTtsUnavailable(null)
        }
    }

    fun clearError() {
        _state.update { it.copy(lastErrorMessage = null) }
    }

    fun refreshSystemVoiceAvailability() {
        val engine = systemTts ?: return
        val faAvailable = isSystemLocaleAvailable(engine, Locale("fa", "IR")) ||
            isSystemLocaleAvailable(engine, Locale("fa"))
        val enAvailable = isSystemLocaleAvailable(engine, Locale.US) ||
            isSystemLocaleAvailable(engine, Locale.ENGLISH)
        _state.update {
            it.copy(
                isSystemPersianAvailable = faAvailable,
                isSystemEnglishAvailable = enAvailable
            )
        }
    }

    fun updatePreferences(newPrefs: UserPreferences) {
        if (isDestroyed.get() || isUpdatingPrefs) return
        isUpdatingPrefs = true
        try {
            val oldRate = _state.value.speechRate
            val oldPitch = _state.value.speechPitch
            val oldGender = preferences.ttsVoiceGender
            val oldPersona = preferences.ttsVoicePersona
            val oldConversational = preferences.ttsConversationalMode
            val clampedRate = newPrefs.ttsSpeechRate.coerceIn(0.5f, 2.0f)
            val clampedPitch = newPrefs.ttsSpeechPitch.coerceIn(0.7f, 1.4f)
            val acousticChanged = kotlin.math.abs(oldRate - clampedRate) > 0.01f ||
                kotlin.math.abs(oldPitch - clampedPitch) > 0.01f ||
                oldGender != newPrefs.ttsVoiceGender ||
                oldPersona != newPrefs.ttsVoicePersona ||
                oldConversational != newPrefs.ttsConversationalMode

            preferences = newPrefs
            _state.update {
                it.copy(
                    speechRate = clampedRate,
                    speechPitch = clampedPitch,
                    activePersona = newPrefs.ttsVoicePersona
                )
            }
            systemTts?.let { engine ->
                val profile = SherpaNeuralTtsEngine.acousticProfileFor(newPrefs.ttsVoicePersona)
                runCatching { engine.setSpeechRate((clampedRate * profile.speedMultiplier).coerceIn(0.55f, 2.0f)) }
                runCatching { engine.setPitch((clampedPitch + profile.pitchOffset).coerceIn(0.7f, 1.4f)) }
            }

            // If actively speaking and user changed speed, pitch, gender, or persona, smoothly restart
            if (acousticChanged && (_state.value.isSpeaking || _state.value.isSynthesizing) && currentRawText.isNotBlank()) {
                val replayText = currentRawText
                val replaySource = currentSource
                val replayLocale = currentLocale
                val replayOverride = if (replaySource is TtsPlaybackSource.ModelPreview) currentModelOverride else null
                speak(replayText, replaySource, replayLocale, replayOverride)
            }
        } finally {
            isUpdatingPrefs = false
        }
    }

    fun toggleMessage(messageId: Long, text: String, isIncoming: Boolean) {
        val targetSource = TtsPlaybackSource.Message(messageId, isIncoming)
        if ((_state.value.isSpeaking || _state.value.isSynthesizing) && _state.value.activeSource == targetSource) {
            stop()
            return
        }
        speak(text = text, source = targetSource, localeOverride = null, modelOverride = null)
    }

    fun toggleDraft(draftText: String) {
        if ((_state.value.isSpeaking || _state.value.isSynthesizing) && _state.value.activeSource is TtsPlaybackSource.Draft) {
            stop()
            return
        }
        if (draftText.isBlank()) return
        speak(text = draftText, source = TtsPlaybackSource.Draft, localeOverride = null, modelOverride = null)
    }

    fun speakSample(sampleText: String, locale: VoiceLocale) {
        if ((_state.value.isSpeaking || _state.value.isSynthesizing) &&
            _state.value.activeSource is TtsPlaybackSource.Sample &&
            _state.value.detectedLocale == locale
        ) {
            stop()
            return
        }
        speak(text = sampleText, source = TtsPlaybackSource.Sample, localeOverride = locale, modelOverride = null)
    }

    fun previewSpecificNeuralModel(spec: TtsModelSpec, sampleText: String) {
        val source = TtsPlaybackSource.ModelPreview(spec.id)
        if ((_state.value.isSpeaking || _state.value.isSynthesizing) && _state.value.activeSource == source) {
            stop()
            return
        }
        val resolved = ttsModelManager.resolveInstalledModel(spec.id) ?: run {
            onMissingNeuralModel(spec.locale)
            return
        }
        speak(text = sampleText, source = source, localeOverride = spec.locale, modelOverride = resolved)
    }

    private fun speak(
        text: String,
        source: TtsPlaybackSource,
        localeOverride: VoiceLocale?,
        modelOverride: ResolvedTtsModelFiles?
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return

        _state.update { it.copy(lastErrorMessage = null) }
        val targetLocale = localeOverride ?: detectLocale(clean, defaultLocale)

        // Direct preview of a specific neural voice card always uses Sherpa-ONNX
        if (modelOverride != null) {
            speakWithNeuralEngine(clean, source, targetLocale, modelOverride, allowHybridFallback = false)
            return
        }

        val preferredModelId = if (targetLocale == VoiceLocale.PERSIAN) {
            preferences.activeTtsPersianModelId
        } else {
            preferences.activeTtsEnglishModelId
        }

        when (preferences.ttsEngineType) {
            TtsEngineType.NEURAL_OFFLINE -> {
                val resolved = ttsModelManager.findBestInstalledModelForLocale(
                    locale = targetLocale,
                    preferredModelId = preferredModelId,
                    preferredGender = preferences.ttsVoiceGender
                )
                if (resolved != null) {
                    speakWithNeuralEngine(clean, source, targetLocale, resolved, allowHybridFallback = false)
                } else {
                    stop()
                    onMissingNeuralModel(targetLocale)
                }
            }

            TtsEngineType.AUTO_HYBRID -> {
                val resolved = ttsModelManager.findBestInstalledModelForLocale(
                    locale = targetLocale,
                    preferredModelId = preferredModelId,
                    preferredGender = preferences.ttsVoiceGender
                )
                if (resolved != null) {
                    speakWithNeuralEngine(clean, source, targetLocale, resolved, allowHybridFallback = true)
                } else {
                    // Fallback to Android system TTS if available for this locale, else prompt neural download
                    val engine = systemTts
                    val sysSupported = engine != null && _state.value.isReady && (
                        if (targetLocale == VoiceLocale.PERSIAN) {
                            isSystemLocaleAvailable(engine, Locale("fa", "IR")) ||
                                isSystemLocaleAvailable(engine, Locale("fa"))
                        } else {
                            isSystemLocaleAvailable(engine, Locale.US) ||
                                isSystemLocaleAvailable(engine, Locale.ENGLISH)
                        }
                    )
                    if (sysSupported) {
                        speakWithSystemEngine(clean, source, targetLocale)
                    } else {
                        stop()
                        onMissingNeuralModel(targetLocale)
                    }
                }
            }

            TtsEngineType.ANDROID_SYSTEM -> {
                speakWithSystemEngine(clean, source, targetLocale)
            }
        }
    }

    private fun speakWithNeuralEngine(
        rawText: String,
        source: TtsPlaybackSource,
        targetLocale: VoiceLocale,
        modelFiles: ResolvedTtsModelFiles,
        allowHybridFallback: Boolean
    ) {
        // Stop any system TTS first
        pendingSystemSpeak = null
        runCatching { systemTts?.stop() }

        val sanitized = sanitizeForSpeech(rawText, targetLocale)
        if (sanitized.isBlank()) {
            stop()
            return
        }

        val chunks = splitIntoSpeechChunks(sanitized, maxChunkLength = 220)
        if (chunks.isEmpty()) {
            stop()
            return
        }

        requestAudioFocus()
        val sessionId = sessionCounter.incrementAndGet()
        currentSessionId = sessionId
        currentChunks = chunks
        currentRawText = rawText
        currentSource = source
        currentLocale = targetLocale
        currentModelOverride = modelFiles

        _state.update {
            it.copy(
                isSynthesizing = true,
                isSpeaking = true,
                activeSource = source,
                previewText = rawText.replace('\n', ' ').trim(),
                detectedLocale = targetLocale,
                usingNeuralEngine = true,
                activeVoiceNameFa = modelFiles.spec.shortVoiceNameFa,
                activeVoiceNameEn = modelFiles.spec.shortVoiceNameEn,
                activePersona = preferences.ttsVoicePersona,
                progressFraction = 0.05f,
                lastErrorMessage = null
            )
        }

        val effectiveGenderPref = if (source is TtsPlaybackSource.ModelPreview) {
            // Previewing a specific voice card should always let its native voice shine unmodified
            TtsVoiceGenderPreference.AUTO
        } else {
            preferences.ttsVoiceGender
        }

        neuralEngine.speak(
            modelFiles = modelFiles,
            chunks = chunks,
            locale = targetLocale,
            speechRate = _state.value.speechRate,
            speechPitch = _state.value.speechPitch,
            persona = preferences.ttsVoicePersona,
            preferredGender = effectiveGenderPref,
            conversationalMode = preferences.ttsConversationalMode,
            onSynthesizing = {
                mainHandler.post {
                    if (isDestroyed.get() || sessionId != currentSessionId) return@post
                    _state.update { it.copy(isSynthesizing = true, isSpeaking = true) }
                }
            },
            onPlaybackStarted = {
                mainHandler.post {
                    if (isDestroyed.get() || sessionId != currentSessionId) return@post
                    _state.update {
                        it.copy(
                            isSynthesizing = false,
                            isSpeaking = true,
                            progressFraction = maxOf(it.progressFraction, 0.12f)
                        )
                    }
                }
            },
            onProgress = { fraction ->
                mainHandler.post {
                    if (isDestroyed.get() || sessionId != currentSessionId) return@post
                    _state.update { it.copy(progressFraction = fraction) }
                }
            },
            onCompleted = {
                mainHandler.post {
                    if (isDestroyed.get() || sessionId != currentSessionId) return@post
                    finishPlaybackState()
                }
            },
            onError = { error ->
                Log.e("SmsTtsController", "Neural TTS failed: ${error.message}", error)
                mainHandler.post {
                    if (isDestroyed.get() || sessionId != currentSessionId) return@post
                    if (allowHybridFallback && canUseSystemLocale(targetLocale)) {
                        speakWithSystemEngine(rawText, source, targetLocale)
                    } else {
                        val detail = error.message?.takeIf { it.isNotBlank() }
                            ?: error::class.java.simpleName
                        finishPlaybackState(errorMessage = detail)
                        onTtsUnavailable(detail)
                    }
                }
            }
        )
    }

    private fun canUseSystemLocale(locale: VoiceLocale): Boolean {
        val engine = systemTts ?: return false
        if (!_state.value.isReady) return false
        return if (locale == VoiceLocale.PERSIAN) {
            isSystemLocaleAvailable(engine, Locale("fa", "IR")) ||
                isSystemLocaleAvailable(engine, Locale("fa"))
        } else {
            isSystemLocaleAvailable(engine, Locale.US) ||
                isSystemLocaleAvailable(engine, Locale.ENGLISH)
        }
    }

    private fun speakWithSystemEngine(
        rawText: String,
        source: TtsPlaybackSource,
        targetLocale: VoiceLocale
    ) {
        neuralEngine.stop()

        if (systemInitFailed) {
            finishPlaybackState(errorMessage = "Android system TTS is unavailable")
            onTtsUnavailable(null)
            return
        }

        val engine = systemTts
        if (!_state.value.isReady || engine == null) {
            pendingSystemSpeak = { speakWithSystemEngine(rawText, source, targetLocale) }
            return
        }

        val langResult = applySystemLanguage(engine, targetLocale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            refreshSystemVoiceAvailability()
            stop()
            onMissingSystemVoicePack(targetLocale)
            return
        }

        val normalized = PersianSpeechNormalizer.normalize(
            raw = rawText,
            locale = targetLocale,
            persona = preferences.ttsVoicePersona,
            conversationalMode = preferences.ttsConversationalMode
        ).ifBlank { sanitizeForSpeech(rawText, targetLocale) }
        if (normalized.isBlank()) {
            stop()
            return
        }

        val maxLen = runCatching { TextToSpeech.getMaxSpeechInputLength() }
            .getOrDefault(3000)
            .coerceAtMost(600)
        val chunks = splitIntoSpeechChunks(normalized, maxLen)
        if (chunks.isEmpty()) {
            stop()
            return
        }

        requestAudioFocus()
        val sessionId = sessionCounter.incrementAndGet()
        currentSessionId = sessionId
        currentChunks = chunks
        currentRawText = rawText
        currentSource = source
        currentLocale = targetLocale
        currentModelOverride = null

        val profile = SherpaNeuralTtsEngine.acousticProfileFor(preferences.ttsVoicePersona)
        val systemGenderMatched = selectSystemVoiceByGender(engine, targetLocale, preferences.ttsVoiceGender)
        val systemGenderPitchDelta = if (systemGenderMatched) {
            0.0f
        } else {
            when (preferences.ttsVoiceGender) {
                TtsVoiceGenderPreference.FEMALE -> 0.12f
                TtsVoiceGenderPreference.MALE -> -0.12f
                TtsVoiceGenderPreference.AUTO -> 0.0f
            }
        }
        val effectiveRate = (_state.value.speechRate * profile.speedMultiplier).coerceIn(0.55f, 2.0f)
        val effectivePitch = (_state.value.speechPitch + profile.pitchOffset + systemGenderPitchDelta).coerceIn(0.72f, 1.38f)

        runCatching { engine.setSpeechRate(effectiveRate) }
        runCatching { engine.setPitch(effectivePitch) }

        _state.update {
            it.copy(
                isSynthesizing = false,
                isSpeaking = true,
                activeSource = source,
                previewText = rawText.replace('\n', ' ').trim(),
                detectedLocale = targetLocale,
                usingNeuralEngine = false,
                activeVoiceNameFa = "سیستم",
                activeVoiceNameEn = "System",
                activePersona = preferences.ttsVoicePersona,
                progressFraction = 0.05f
            )
        }

        chunks.forEachIndexed { idx, chunk ->
            val queueMode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val utteranceId = "${sessionId}_$idx"
            val params = Bundle()
            val status = runCatching {
                engine.speak(chunk, queueMode, params, utteranceId)
            }.getOrDefault(TextToSpeech.ERROR)
            if (idx == 0 && status == TextToSpeech.ERROR) {
                finishPlaybackState(errorMessage = "System TTS failed to speak")
                onTtsUnavailable(null)
                return
            }
        }
    }

    private fun selectSystemVoiceByGender(
        engine: TextToSpeech,
        targetLocale: VoiceLocale,
        preferredGender: TtsVoiceGenderPreference
    ): Boolean {
        if (preferredGender == TtsVoiceGenderPreference.AUTO) return false
        val voices = runCatching { engine.voices }.getOrNull() ?: return false
        val targetLang = if (targetLocale == VoiceLocale.PERSIAN) "fa" else "en"
        val matchingLocale = voices.filter { voice ->
            !voice.isNetworkConnectionRequired &&
                voice.locale.language.equals(targetLang, ignoreCase = true)
        }
        if (matchingLocale.isEmpty()) return false

        val femaleHints = listOf("female", "woman", "sfg", "sfb", "iob", "iof", "tpf", "tpc", "x-f", "-f-", "sara", "haaniye", "amy", "lessac")
        val maleHints = listOf("male", "man", "iom", "iol", "tpm", "tpd", "x-m", "-m-", "ryan", "amir", "gyro")
        val hints = if (preferredGender == TtsVoiceGenderPreference.FEMALE) femaleHints else maleHints

        val chosen = matchingLocale.firstOrNull { voice ->
            val lower = voice.name.lowercase(Locale.US)
            hints.any { hint -> lower.contains(hint) }
        } ?: return false

        return runCatching { engine.voice = chosen; true }.getOrDefault(false)
    }

    fun stop() {
        pendingSystemSpeak = null
        currentSessionId = sessionCounter.incrementAndGet()
        neuralEngine.stop()
        runCatching { systemTts?.stop() }
        finishPlaybackState()
    }

    fun destroy() {
        isDestroyed.set(true)
        mainHandler.removeCallbacksAndMessages(null)
        stop()
        runCatching { systemTts?.shutdown() }
        systemTts = null
    }

    private fun finishPlaybackState(errorMessage: String? = null) {
        abandonAudioFocus()
        currentChunks = emptyList()
        currentRawText = ""
        currentSource = TtsPlaybackSource.None
        currentModelOverride = null
        _state.update {
            it.copy(
                isSynthesizing = false,
                isSpeaking = false,
                activeSource = TtsPlaybackSource.None,
                previewText = "",
                progressFraction = 0f,
                lastErrorMessage = errorMessage ?: it.lastErrorMessage
            )
        }
    }

    private fun applySystemLanguage(engine: TextToSpeech, locale: VoiceLocale): Int {
        return if (locale == VoiceLocale.PERSIAN) {
            val faIr = runCatching { engine.setLanguage(Locale("fa", "IR")) }
                .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (faIr >= TextToSpeech.LANG_AVAILABLE) {
                faIr
            } else {
                runCatching { engine.setLanguage(Locale("fa")) }
                    .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            }
        } else {
            val enUs = runCatching { engine.setLanguage(Locale.US) }
                .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (enUs >= TextToSpeech.LANG_AVAILABLE) {
                enUs
            } else {
                runCatching { engine.setLanguage(Locale.ENGLISH) }
                    .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            }
        }
    }

    private fun isSystemLocaleAvailable(engine: TextToSpeech, locale: Locale): Boolean {
        val code = runCatching { engine.isLanguageAvailable(locale) }
            .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        return code == TextToSpeech.LANG_AVAILABLE ||
            code == TextToSpeech.LANG_COUNTRY_AVAILABLE ||
            code == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE
    }

    @Suppress("DEPRECATION")
    private fun requestAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener { change ->
                    if (change == AudioManager.AUDIOFOCUS_LOSS ||
                        change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                    ) {
                        mainHandler.post { stop() }
                    }
                }
                .build()
            audioFocusRequest = req
            runCatching { am.requestAudioFocus(req) }
        } else {
            runCatching {
                am.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { req ->
                runCatching { am.abandonAudioFocusRequest(req) }
            }
            audioFocusRequest = null
        } else {
            runCatching { am.abandonAudioFocus(null) }
        }
    }

    private fun parseUtteranceId(utteranceId: String?): Pair<Int, Int>? {
        if (utteranceId.isNullOrBlank()) return null
        val parts = utteranceId.split('_')
        if (parts.size != 2) return null
        val session = parts[0].toIntOrNull() ?: return null
        val chunk = parts[1].toIntOrNull() ?: return null
        return session to chunk
    }

    companion object {
        val SPEED_PRESETS = listOf(0.75f, 1.0f, 1.25f, 1.5f)

        fun nextSpeedPreset(current: Float): Float {
            val next = SPEED_PRESETS.firstOrNull { it > current + 0.05f }
            return next ?: SPEED_PRESETS.first()
        }

        fun detectLocale(text: String, fallback: VoiceLocale = VoiceLocale.PERSIAN): VoiceLocale {
            var persianChars = 0
            var latinChars = 0
            for (ch in text) {
                when {
                    ch in '\u0600'..'\u06FF' ||
                        ch in '\u0750'..'\u077F' ||
                        ch in '\uFB50'..'\uFDFF' ||
                        ch in '\uFE70'..'\uFEFF' -> persianChars++
                    ch in 'A'..'Z' || ch in 'a'..'z' -> latinChars++
                }
            }
            return when {
                persianChars == 0 && latinChars == 0 -> fallback
                persianChars > 0 && persianChars >= latinChars / 2 -> VoiceLocale.PERSIAN
                latinChars > persianChars -> VoiceLocale.ENGLISH
                else -> fallback
            }
        }

        private fun sanitizeForSpeech(text: String, locale: VoiceLocale): String {
            val linkWord = if (locale == VoiceLocale.PERSIAN) " لینک " else " link "
            return text
                .replace(Regex("https?://\\S+"), linkWord)
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        private fun splitIntoSpeechChunks(text: String, maxChunkLength: Int): List<String> {
            if (text.length <= maxChunkLength) return listOf(text)
            val result = mutableListOf<String>()
            val sentences = text.split(Regex("(?<=[.!?؟؛\\n])\\s+"))
            val buffer = StringBuilder()

            for (sentence in sentences) {
                val trimmed = sentence.trim()
                if (trimmed.isEmpty()) continue
                if (trimmed.length > maxChunkLength) {
                    if (buffer.isNotEmpty()) {
                        result.add(buffer.toString().trim())
                        buffer.clear()
                    }
                    var start = 0
                    while (start < trimmed.length) {
                        val end = (start + maxChunkLength).coerceAtMost(trimmed.length)
                        val splitAt = if (end < trimmed.length) {
                            trimmed.lastIndexOf(' ', end).takeIf { it > start } ?: end
                        } else {
                            end
                        }
                        result.add(trimmed.substring(start, splitAt).trim())
                        start = splitAt
                    }
                } else if (buffer.length + trimmed.length + 1 > maxChunkLength) {
                    if (buffer.isNotEmpty()) {
                        result.add(buffer.toString().trim())
                        buffer.clear()
                    }
                    buffer.append(trimmed)
                } else {
                    if (buffer.isNotEmpty()) buffer.append(' ')
                    buffer.append(trimmed)
                }
            }
            if (buffer.isNotEmpty()) {
                result.add(buffer.toString().trim())
            }
            return result
        }

        fun openInstallTtsData(context: Context): Boolean {
            val installIntent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching {
                context.startActivity(installIntent)
                true
            }.getOrDefault(false)
        }

        fun openTtsSettings(context: Context): Boolean {
            val candidates = listOf(
                Intent("com.android.settings.TTS_SETTINGS"),
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                Intent(Settings.ACTION_SETTINGS)
            )
            for (intent in candidates) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { context.startActivity(intent); true }.getOrDefault(false)) {
                    return true
                }
            }
            return false
        }
    }
}
