package com.example.tts

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.PlaybackParams
import android.util.Log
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/**
 * High-performance offline Neural Text-to-Speech engine powered by Sherpa-ONNX + Piper VITS.
 * Completely independent of Android's system TTS engine — runs 100% locally via ONNX Runtime
 * with cached model loading, direct PCM-16 AudioTrack playback on USAGE_MEDIA, proper drain-wait
 * synchronization, speed & pitch control, and instant per-session cancellation.
 */
class SherpaNeuralTtsEngine private constructor() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val engineMutex = Mutex()
    private val playbackLock = Any()

    @Volatile
    private var cachedModelId: String? = null

    @Volatile
    private var cachedTts: OfflineTts? = null

    @Volatile
    private var activePlaybackJob: Job? = null

    @Volatile
    private var activeTrack: AudioTrack? = null

    @Volatile
    private var activeCancelFlag: AtomicBoolean? = null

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

        val sessionCancelled = AtomicBoolean(false)
        val safeRate = speechRate.coerceIn(0.5f, 2.0f)
        val safePitch = speechPitch.coerceIn(0.7f, 1.4f)

        val job = scope.launch {
            var track: AudioTrack? = null
            try {
                onSynthesizing()

                val tts = getOrLoadTts(modelFiles)
                if (sessionCancelled.get() || !isActive) return@launch

                val chunkPairs = chunks
                    .map { raw -> raw.trim() to normalizeTextForNeuralTts(raw, locale) }
                    .filter { (raw, norm) -> raw.isNotBlank() || norm.isNotBlank() }

                if (chunkPairs.isEmpty()) {
                    onCompleted()
                    return@launch
                }

                var sampleRate = tts.sampleRate().takeIf { it > 0 } ?: 22050
                var playbackNotified = false
                var totalFramesWritten = 0L
                val totalChunks = chunkPairs.size

                for ((index, pair) in chunkPairs.withIndex()) {
                    if (sessionCancelled.get() || !isActive) break
                    val (rawChunk, normalizedChunk) = pair
                    val primaryInput = normalizedChunk.ifBlank { rawChunk }

                    // Use direct generate() instead of generateWithCallback() to avoid
                    // Android JNI Kotlin-lambda callback aborts/silent returns in sherpa-onnx.
                    var audio = engineMutex.withLock {
                        if (sessionCancelled.get() || !isActive) null
                        else tts.generate(text = primaryInput, sid = 0, speed = safeRate)
                    } ?: break

                    if (audio.samples.isEmpty() && rawChunk.isNotBlank() && rawChunk != primaryInput) {
                        audio = engineMutex.withLock {
                            if (sessionCancelled.get() || !isActive) null
                            else tts.generate(text = rawChunk, sid = 0, speed = safeRate)
                        } ?: break
                    }

                    if (sessionCancelled.get() || !isActive) break
                    if (audio.samples.isEmpty()) continue

                    val chunkSampleRate = audio.sampleRate.takeIf { it > 0 } ?: sampleRate
                    if (track == null || chunkSampleRate != sampleRate) {
                        if (track != null && totalFramesWritten > 0L) {
                            awaitTrackDrain(
                                track = track,
                                targetFrames = totalFramesWritten,
                                sampleRate = sampleRate,
                                sessionCancelled = sessionCancelled,
                                onHeadProgress = null
                            )
                            releaseTrackQuietly(track)
                            synchronized(playbackLock) {
                                if (activeTrack === track) activeTrack = null
                            }
                            totalFramesWritten = 0L
                        }
                        sampleRate = chunkSampleRate
                        track = createAudioTrack(sampleRate, safePitch)
                        synchronized(playbackLock) {
                            if (sessionCancelled.get()) {
                                releaseTrackQuietly(track)
                                track = null
                                return@launch
                            }
                            activeTrack = track
                        }
                        track.play()
                    }

                    val pcm16 = floatToPcm16(audio.samples)
                    if (!playbackNotified) {
                        playbackNotified = true
                        onPlaybackStarted()
                    }

                    val currentTrack = track ?: break
                    val writtenFrames = writePcm16Samples(
                        track = currentTrack,
                        samples = pcm16,
                        sessionCancelled = sessionCancelled,
                        chunkIndex = index,
                        totalChunks = totalChunks,
                        onProgress = onProgress
                    )
                    totalFramesWritten += writtenFrames
                }

                if (sessionCancelled.get() || !isActive) return@launch

                val finalTrack = track
                if (finalTrack == null || totalFramesWritten <= 0L) {
                    onError(IllegalStateException("Neural TTS generated 0 audio samples for text."))
                    return@launch
                }

                // Append a short 120ms silence pad so the audio HAL flushes the final phoneme cleanly
                val tailPadFrames = (sampleRate * 0.12f).toInt().coerceIn(512, 4800)
                val silencePad = ShortArray(tailPadFrames)
                val padWritten = writePcm16Samples(
                    track = finalTrack,
                    samples = silencePad,
                    sessionCancelled = sessionCancelled,
                    chunkIndex = totalChunks - 1,
                    totalChunks = totalChunks,
                    onProgress = null
                )
                totalFramesWritten += padWritten

                // CRITICAL: Wait for AudioTrack hardware playback head to finish draining ALL frames
                // before stopping/releasing the AudioTrack or hiding the live player bar!
                awaitTrackDrain(
                    track = finalTrack,
                    targetFrames = totalFramesWritten,
                    sampleRate = sampleRate,
                    sessionCancelled = sessionCancelled,
                    onHeadProgress = { headFraction ->
                        onProgress(headFraction.coerceIn(0.15f, 0.99f))
                    }
                )

                if (!sessionCancelled.get() && isActive) {
                    runCatching { finalTrack.stop() }
                    onProgress(1f)
                    onCompleted()
                }
            } catch (_: CancellationException) {
                // Normal stop
            } catch (t: Throwable) {
                Log.e(TAG, "Neural TTS playback failed for model=${modelFiles.spec.id}", t)
                if (!sessionCancelled.get()) {
                    onError(t)
                }
            } finally {
                releaseTrackQuietly(track)
                synchronized(playbackLock) {
                    if (activeTrack === track) {
                        activeTrack = null
                    }
                }
            }
        }

        synchronized(playbackLock) {
            activeCancelFlag = sessionCancelled
            activePlaybackJob = job
        }
    }

    fun stop() {
        val flagToCancel: AtomicBoolean?
        val trackToStop: AudioTrack?
        val jobToCancel: Job?
        synchronized(playbackLock) {
            flagToCancel = activeCancelFlag
            trackToStop = activeTrack
            jobToCancel = activePlaybackJob
            activeCancelFlag = null
            activeTrack = null
            activePlaybackJob = null
        }

        flagToCancel?.set(true)
        trackToStop?.let { track ->
            runCatching { track.pause() }
            runCatching { track.flush() }
            runCatching { track.stop() }
        }
        jobToCancel?.cancel()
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

            require(modelFiles.onnxFile.isFile) {
                "Missing ONNX model file: ${modelFiles.onnxFile.name}"
            }
            require(modelFiles.tokensFile.isFile) {
                "Missing tokens.txt file for model ${modelFiles.spec.id}"
            }
            require(modelFiles.espeakDataDir.isDirectory && File(modelFiles.espeakDataDir, "phontab").isFile) {
                "Incomplete espeak-ng-data directory for model ${modelFiles.spec.id}"
            }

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
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(sampleRate / 10 * 2)

        val bufferSizeBytes = (minBufBytes * 2).coerceAtLeast(sampleRate / 5 * 2)

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val format = AudioFormat.Builder()
            .setSampleRate(sampleRate)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        val track = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(format)
            .setBufferSizeInBytes(bufferSizeBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track.release() }
            throw IllegalStateException("AudioTrack failed to initialize (sampleRate=$sampleRate)")
        }

        val clampedPitch = speechPitch.coerceIn(0.7f, 1.4f)
        if (abs(clampedPitch - 1.0f) > 0.02f) {
            runCatching {
                val params = PlaybackParams().setPitch(clampedPitch)
                track.playbackParams = params
            }.onFailure { e ->
                Log.w(TAG, "PlaybackParams pitch adjustment unsupported on this device: ${e.message}")
            }
        }
        return track
    }

    private fun floatToPcm16(floatSamples: FloatArray): ShortArray {
        val out = ShortArray(floatSamples.size)
        for (i in floatSamples.indices) {
            val clamped = floatSamples[i].coerceIn(-1.0f, 1.0f)
            out[i] = (clamped * 32767.0f).toInt().toShort()
        }
        return out
    }

    private fun writePcm16Samples(
        track: AudioTrack,
        samples: ShortArray,
        sessionCancelled: AtomicBoolean,
        chunkIndex: Int,
        totalChunks: Int,
        onProgress: ((Float) -> Unit)?
    ): Long {
        var offset = 0
        val sliceSize = 1024
        var writtenTotal = 0L

        while (offset < samples.size && !sessionCancelled.get()) {
            val count = minOf(sliceSize, samples.size - offset)
            val written = track.write(samples, offset, count, AudioTrack.WRITE_BLOCKING)
            if (written < 0) {
                Log.e(TAG, "AudioTrack.write returned error code=$written")
                break
            }
            if (written == 0) break
            offset += written
            writtenTotal += written

            if (onProgress != null && samples.isNotEmpty()) {
                val chunkFrac = offset.toFloat() / samples.size.toFloat()
                val overall = ((chunkIndex + chunkFrac * 0.85f) / totalChunks.coerceAtLeast(1).toFloat())
                    .coerceIn(0.12f, 0.96f)
                onProgress(overall)
            }
        }
        return writtenTotal
    }

    private suspend fun awaitTrackDrain(
        track: AudioTrack,
        targetFrames: Long,
        sampleRate: Int,
        sessionCancelled: AtomicBoolean,
        onHeadProgress: ((Float) -> Unit)?
    ) {
        if (targetFrames <= 0L || sampleRate <= 0) return

        val startMs = System.currentTimeMillis()
        var lastHead = track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
        var lastAdvanceMs = startMs
        val initialRemainingFrames = (targetFrames - lastHead).coerceAtLeast(0L)
        val expectedRemainingMs = ((initialRemainingFrames * 1000L) / sampleRate.toLong()).coerceAtLeast(150L)
        val maxWaitMs = expectedRemainingMs + 1200L

        while (!sessionCancelled.get()) {
            val head = track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
            if (head >= targetFrames) break

            val now = System.currentTimeMillis()
            if (head > lastHead) {
                lastHead = head
                lastAdvanceMs = now
                if (onHeadProgress != null) {
                    val frac = (head.toFloat() / targetFrames.toFloat()).coerceIn(0.12f, 0.99f)
                    onHeadProgress(frac)
                }
            } else if (now - lastAdvanceMs >= 450L && now - startMs >= expectedRemainingMs) {
                // Hardware playback head stopped advancing after expected audio duration elapsed
                break
            }

            if (now - startMs >= maxWaitMs) break
            delay(30L)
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
        private const val TAG = "SherpaNeuralTts"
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

            s = PERSIAN_ARABIC_DIGITS.replace(s) { match ->
                val ch = match.value[0]
                when (ch) {
                    in '۰'..'۹' -> ('0' + (ch - '۰')).toString()
                    in '٠'..'٩' -> ('0' + (ch - '٠')).toString()
                    else -> match.value
                }
            }

            s = IRAN_PHONE_NUMBER.replace(s) { match ->
                val num = match.groupValues[1]
                "${num.substring(0, 4)} ${num.substring(4, 7)} ${num.substring(7, 9)} ${num.substring(9, 11)}"
            }

            s = LONG_DIGIT_CODE.replace(s) { match ->
                val digits = match.groupValues[1]
                val separator = if (locale == VoiceLocale.PERSIAN) "، " else " "
                digits.toCharArray().joinToString(separator)
            }

            return s.replace(Regex("\\s+"), " ").trim()
        }
    }
}
