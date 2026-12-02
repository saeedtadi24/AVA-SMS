package com.example.tts

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.PlaybackParams
import com.example.util.VoiceLocale
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean

/**
 * High-performance offline Neural Text-to-Speech engine powered by Sherpa-ONNX + Piper VITS.
 * Completely independent of Android's system TTS engine — runs 100% locally via ONNX Runtime
 * with cached model loading, real-time AudioTrack PCM streaming, speed & pitch control,
 * and immediate cancellation.
 */
class SherpaNeuralTtsEngine private constructor() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val engineMutex = Mutex()

    @Volatile
    private var cachedModelId: String? = null

    @Volatile
    private var cachedTts: OfflineTts? = null

    @Volatile
    private var activePlaybackJob: Job? = null

    @Volatile
    private var activeTrack: AudioTrack? = null

    private val isCancelled = AtomicBoolean(false)

    fun speak(
        modelFiles: ResolvedTtsModelFiles,
        chunks: List<String>,
        locale: VoiceLocale,
        speechRate: Float,
        speechPitch: Float,
        onSynthesizing: () -> Unit,
        onPlaybackStarted: () -> Unit,
        onProgress: (Float) -> Unit,
        onCompleted: () -> Unit,
        onError: (Throwable) -> Unit
    ) {
        stop()
        isCancelled.set(false)

        val job = scope.launch {
            var track: AudioTrack? = null
            try {
                onSynthesizing()

                val tts = getOrLoadTts(modelFiles)
                if (isCancelled.get() || !isActive) return@launch

                val sampleRate = tts.sampleRate().takeIf { it > 0 } ?: 22050
                track = createAudioTrack(sampleRate, speechPitch)
                activeTrack = track
                track.play()

                val normalizedChunks = chunks
                    .map { normalizeTextForNeuralTts(it, locale) }
                    .filter { it.isNotBlank() }

                if (normalizedChunks.isEmpty()) {
                    onCompleted()
                    return@launch
                }

                var playbackNotified = false
                val totalChunks = normalizedChunks.size

                for ((index, chunk) in normalizedChunks.withIndex()) {
                    if (isCancelled.get() || !isActive) break

                    tts.generateWithCallback(
                        text = chunk,
                        sid = 0,
                        speed = speechRate.coerceIn(0.5f, 2.0f)
                    ) { samples ->
                        if (isCancelled.get() || !isActive) {
                            return@generateWithCallback 0
                        }
                        if (samples.isNotEmpty()) {
                            if (!playbackNotified) {
                                playbackNotified = true
                                onPlaybackStarted()
                            }
                            writeFloatSamples(track, samples)
                        }
                        if (isCancelled.get() || !isActive) 0 else 1
                    }

                    if (isCancelled.get() || !isActive) break
                    val fraction = ((index + 1).toFloat() / totalChunks.toFloat()).coerceIn(0.05f, 1f)
                    onProgress(fraction)
                }

                if (!isCancelled.get() && isActive) {
                    // Brief drain so the tail of the final sentence finishes cleanly
                    runCatching {
                        track.stop()
                    }
                    onProgress(1f)
                    onCompleted()
                }
            } catch (_: CancellationException) {
                // Normal stop
            } catch (t: Throwable) {
                if (!isCancelled.get()) {
                    onError(t)
                }
            } finally {
                releaseTrackQuietly(track)
                if (activeTrack === track) {
                    activeTrack = null
                }
            }
        }
        activePlaybackJob = job
    }

    fun stop() {
        isCancelled.set(true)
        activeTrack?.let { track ->
            runCatching { track.pause() }
            runCatching { track.flush() }
            runCatching { track.stop() }
        }
        activePlaybackJob?.cancel()
        activePlaybackJob = null
    }

    fun evictModel(modelId: String) {
        scope.launch {
            engineMutex.withLock {
                if (cachedModelId == modelId) {
                    stop()
                    runCatching { cachedTts?.release() }
                    cachedTts = null
                    cachedModelId = null
                }
            }
        }
    }

    private suspend fun getOrLoadTts(modelFiles: ResolvedTtsModelFiles): OfflineTts {
        return engineMutex.withLock {
            val existing = cachedTts
            if (existing != null && cachedModelId == modelFiles.spec.id) {
                return@withLock existing
            }
            runCatching { existing?.release() }
            cachedTts = null
            cachedModelId = null

            val cores = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
            val vitsConfig = OfflineTtsVitsModelConfig(
                model = modelFiles.onnxFile.absolutePath,
                lexicon = "",
                tokens = modelFiles.tokensFile.absolutePath,
                dataDir = modelFiles.espeakDataDir.absolutePath,
                noiseScale = 0.667f,
                noiseScaleW = 0.8f,
                lengthScale = 1.0f
            )
            val modelConfig = OfflineTtsModelConfig(
                vits = vitsConfig,
                numThreads = cores,
                debug = false,
                provider = "cpu"
            )
            val ttsConfig = OfflineTtsConfig(
                model = modelConfig,
                maxNumSentences = 1
            )
            val loaded = OfflineTts(assetManager = null, config = ttsConfig)
            cachedTts = loaded
            cachedModelId = modelFiles.spec.id
            loaded
        }
    }

    private fun createAudioTrack(sampleRate: Int, speechPitch: Float): AudioTrack {
        val minBufBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_FLOAT
        ).coerceAtLeast(sampleRate / 4 * 4)

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val format = AudioFormat.Builder()
            .setSampleRate(sampleRate)
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        val track = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(format)
            .setBufferSizeInBytes(minBufBytes * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        val clampedPitch = speechPitch.coerceIn(0.7f, 1.4f)
        if (kotlin.math.abs(clampedPitch - 1.0f) > 0.02f) {
            runCatching {
                val params = PlaybackParams().setPitch(clampedPitch)
                track.playbackParams = params
            }
        }
        return track
    }

    private fun writeFloatSamples(track: AudioTrack, samples: FloatArray) {
        var offset = 0
        val chunkSize = 2048
        while (offset < samples.size && !isCancelled.get()) {
            val count = minOf(chunkSize, samples.size - offset)
            val written = track.write(samples, offset, count, AudioTrack.WRITE_BLOCKING)
            if (written <= 0) break
            offset += written
        }
    }

    private fun releaseTrackQuietly(track: AudioTrack?) {
        if (track == null) return
        runCatching {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.stop()
            }
        }
        runCatching { track.release() }
    }

    companion object {
        private val PERSIAN_ARABIC_DIGITS = Regex("[۰-۹٠-٩]")
        private val LONG_DIGIT_CODE = Regex("(?<!\\d)(\\d{5,8})(?!\\d)")
        private val IRAN_PHONE_NUMBER = Regex("\\b(09\\d{9})\\b")

        @Volatile
        private var instance: SherpaNeuralTtsEngine? = null

        fun getInstance(): SherpaNeuralTtsEngine {
            return instance ?: synchronized(this) {
                instance ?: SherpaNeuralTtsEngine().also { instance = it }
            }
        }

        /**
         * Normalizes Persian/English SMS text for cleaner eSpeak-NG + Piper VITS phonemization:
         * - Maps Arabic ي/ك to Persian ی/ک
         * - Converts Persian/Arabic numerals to ASCII digits
         * - Spaces out OTP codes & mobile numbers so digits are spoken clearly
         */
        fun normalizeTextForNeuralTts(raw: String, locale: VoiceLocale): String {
            var s = raw
                .replace('\u064A', '\u06CC') // Arabic Yeh -> Persian Yeh
                .replace('\u0643', '\u06A9') // Arabic Kaf -> Persian Kaf
                .replace('\u0629', '\u0647') // Teh Marbuta -> Heh
                .replace('\u200E', ' ')      // LRM
                .replace('\u200F', ' ')      // RLM
                .replace('\u202A', ' ')
                .replace('\u202B', ' ')
                .replace('\u202C', ' ')
                .replace("•", "، ")
                .replace("|", "، ")

            // Convert Persian/Arabic digits to standard ASCII digits for consistent phonemization
            s = PERSIAN_ARABIC_DIGITS.replace(s) { match ->
                val ch = match.value[0]
                when (ch) {
                    in '۰'..'۹' -> ('0' + (ch - '۰')).toString()
                    in '٠'..'٩' -> ('0' + (ch - '٠')).toString()
                    else -> match.value
                }
            }

            // Format 11-digit Iranian mobile numbers into readable groups: 0912 345 67 89
            s = IRAN_PHONE_NUMBER.replace(s) { match ->
                val num = match.groupValues[1]
                "${num.substring(0, 4)} ${num.substring(4, 7)} ${num.substring(7, 9)} ${num.substring(9, 11)}"
            }

            // Space out 5-8 digit OTP codes so they are read digit-by-digit instead of millions
            s = LONG_DIGIT_CODE.replace(s) { match ->
                val digits = match.groupValues[1]
                val separator = if (locale == VoiceLocale.PERSIAN) "، " else " "
                digits.toCharArray().joinToString(separator)
            }

            return s.replace(Regex("\\s+"), " ").trim()
        }
    }
}
