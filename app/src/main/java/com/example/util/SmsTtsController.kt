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
}

data class TtsPlaybackState(
    val isReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val activeSource: TtsPlaybackSource = TtsPlaybackSource.None,
    val previewText: String = "",
    val detectedLocale: VoiceLocale = VoiceLocale.PERSIAN,
    val speechRate: Float = 1.0f,
    val speechPitch: Float = 1.0f,
    val progressFraction: Float = 0f,
    val isPersianVoiceAvailable: Boolean = true,
    val isEnglishVoiceAvailable: Boolean = true
)

/**
 * Offline Android TextToSpeech controller with automatic Persian/English language detection,
 * smart long-message chunking, AudioFocus management, live progress reporting,
 * instant speed/pitch adjustment, and missing voice pack detection.
 */
class SmsTtsController(
    context: Context,
    initialSpeechRate: Float = 1.0f,
    initialSpeechPitch: Float = 1.0f,
    private val defaultLocale: VoiceLocale = VoiceLocale.PERSIAN,
    private val onMissingVoicePack: (VoiceLocale) -> Unit = {},
    private val onTtsUnavailable: () -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val sessionCounter = AtomicInteger(0)

    private var tts: TextToSpeech? = null
    private var initFailed: Boolean = false
    private var audioFocusRequest: AudioFocusRequest? = null

    private var currentSessionId: Int = 0
    private var currentChunks: List<String> = emptyList()
    private var currentRawText: String = ""
    private var currentSource: TtsPlaybackSource = TtsPlaybackSource.None
    private var currentLocale: VoiceLocale = defaultLocale
    private var pendingSpeakRequest: (() -> Unit)? = null

    private val _state = MutableStateFlow(
        TtsPlaybackState(
            speechRate = initialSpeechRate.coerceIn(0.5f, 2.0f),
            speechPitch = initialSpeechPitch.coerceIn(0.7f, 1.4f),
            detectedLocale = defaultLocale
        )
    )
    val state: StateFlow<TtsPlaybackState> = _state.asStateFlow()

    init {
        initEngine()
    }

    private fun initEngine() {
        tts = runCatching {
            TextToSpeech(appContext) { status ->
                mainHandler.post {
                    if (status == TextToSpeech.SUCCESS) {
                        configureEngineAttributes()
                        refreshVoiceAvailability()
                        _state.update { it.copy(isReady = true) }
                        pendingSpeakRequest?.let { pending ->
                            pendingSpeakRequest = null
                            pending()
                        }
                    } else {
                        initFailed = true
                        _state.update { it.copy(isReady = false) }
                        pendingSpeakRequest = null
                    }
                }
            }
        }.getOrElse {
            initFailed = true
            null
        }
    }

    private fun configureEngineAttributes() {
        val engine = tts ?: return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        runCatching { engine.setAudioAttributes(attrs) }
        runCatching { engine.setSpeechRate(_state.value.speechRate) }
        runCatching { engine.setPitch(_state.value.speechPitch) }

        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                val (sessionId, chunkIdx) = parseUtteranceId(utteranceId) ?: return
                mainHandler.post {
                    if (sessionId != currentSessionId) return@post
                    val total = currentChunks.size.coerceAtLeast(1)
                    val fraction = ((chunkIdx + 0.15f) / total.toFloat()).coerceIn(0.05f, 0.95f)
                    _state.update {
                        it.copy(
                            isSpeaking = true,
                            progressFraction = fraction
                        )
                    }
                }
            }

            override fun onDone(utteranceId: String?) {
                val (sessionId, chunkIdx) = parseUtteranceId(utteranceId) ?: return
                mainHandler.post {
                    if (sessionId != currentSessionId) return@post
                    val total = currentChunks.size.coerceAtLeast(1)
                    if (chunkIdx >= total - 1) {
                        finishPlaybackState()
                    } else {
                        val fraction = ((chunkIdx + 1).toFloat() / total.toFloat()).coerceIn(0f, 0.98f)
                        _state.update { it.copy(progressFraction = fraction) }
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                handleUtteranceError(utteranceId)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                handleUtteranceError(utteranceId)
            }
        })
    }

    private fun handleUtteranceError(utteranceId: String?) {
        val (sessionId, _) = parseUtteranceId(utteranceId) ?: return
        mainHandler.post {
            if (sessionId != currentSessionId) return@post
            finishPlaybackState()
        }
    }

    fun refreshVoiceAvailability() {
        val engine = tts ?: return
        val faAvailable = isLocaleAvailable(engine, Locale("fa", "IR")) ||
            isLocaleAvailable(engine, Locale("fa"))
        val enAvailable = isLocaleAvailable(engine, Locale.US) ||
            isLocaleAvailable(engine, Locale.ENGLISH)
        _state.update {
            it.copy(
                isPersianVoiceAvailable = faAvailable,
                isEnglishVoiceAvailable = enAvailable
            )
        }
    }

    fun updateSpeechSettings(rate: Float, pitch: Float) {
        val cleanRate = rate.coerceIn(0.5f, 2.0f)
        val cleanPitch = pitch.coerceIn(0.7f, 1.4f)
        val wasSpeaking = _state.value.isSpeaking
        val rateChanged = kotlin.math.abs(_state.value.speechRate - cleanRate) > 0.01f
        val pitchChanged = kotlin.math.abs(_state.value.speechPitch - cleanPitch) > 0.01f

        _state.update { it.copy(speechRate = cleanRate, speechPitch = cleanPitch) }
        tts?.let { engine ->
            runCatching { engine.setSpeechRate(cleanRate) }
            runCatching { engine.setPitch(cleanPitch) }
        }

        if (wasSpeaking && (rateChanged || pitchChanged) && currentRawText.isNotBlank()) {
            speakInternal(
                rawText = currentRawText,
                source = currentSource,
                localeOverride = currentLocale
            )
        }
    }

    fun toggleMessage(messageId: Long, text: String, isIncoming: Boolean) {
        val active = _state.value.activeSource
        if (_state.value.isSpeaking && active is TtsPlaybackSource.Message && active.messageId == messageId) {
            stop()
            return
        }
        speak(text = text, source = TtsPlaybackSource.Message(messageId, isIncoming))
    }

    fun toggleDraft(text: String) {
        if (_state.value.isSpeaking && _state.value.activeSource is TtsPlaybackSource.Draft) {
            stop()
            return
        }
        speak(text = text, source = TtsPlaybackSource.Draft)
    }

    fun speakSample(text: String, locale: VoiceLocale) {
        speak(text = text, source = TtsPlaybackSource.Sample, localeOverride = locale)
    }

    fun speak(
        text: String,
        source: TtsPlaybackSource,
        localeOverride: VoiceLocale? = null
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return

        if (initFailed) {
            onTtsUnavailable()
            return
        }

        if (!_state.value.isReady || tts == null) {
            pendingSpeakRequest = { speakInternal(clean, source, localeOverride) }
            return
        }

        speakInternal(clean, source, localeOverride)
    }

    private fun speakInternal(
        rawText: String,
        source: TtsPlaybackSource,
        localeOverride: VoiceLocale?
    ) {
        val engine = tts ?: run {
            onTtsUnavailable()
            return
        }

        val targetLocale = localeOverride ?: detectLocale(rawText, defaultLocale)
        val langResult = applyLanguage(engine, targetLocale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            refreshVoiceAvailability()
            stop()
            onMissingVoicePack(targetLocale)
            return
        }

        val sanitized = sanitizeForSpeech(rawText, targetLocale)
        if (sanitized.isBlank()) {
            stop()
            return
        }

        val maxLen = runCatching { TextToSpeech.getMaxSpeechInputLength() }
            .getOrDefault(3000)
            .coerceAtMost(600)
        val chunks = splitIntoSpeechChunks(sanitized, maxLen)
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

        runCatching { engine.setSpeechRate(_state.value.speechRate) }
        runCatching { engine.setPitch(_state.value.speechPitch) }

        _state.update {
            it.copy(
                isSpeaking = true,
                activeSource = source,
                previewText = rawText.replace('\n', ' ').trim(),
                detectedLocale = targetLocale,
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
                finishPlaybackState()
                onTtsUnavailable()
                return
            }
        }
    }

    fun stop() {
        pendingSpeakRequest = null
        currentSessionId = sessionCounter.incrementAndGet()
        runCatching { tts?.stop() }
        finishPlaybackState()
    }

    fun destroy() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
    }

    private fun finishPlaybackState() {
        abandonAudioFocus()
        currentChunks = emptyList()
        currentRawText = ""
        currentSource = TtsPlaybackSource.None
        _state.update {
            it.copy(
                isSpeaking = false,
                activeSource = TtsPlaybackSource.None,
                previewText = "",
                progressFraction = 0f
            )
        }
    }

    private fun applyLanguage(engine: TextToSpeech, locale: VoiceLocale): Int {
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

    private fun isLocaleAvailable(engine: TextToSpeech, locale: Locale): Boolean {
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
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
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
