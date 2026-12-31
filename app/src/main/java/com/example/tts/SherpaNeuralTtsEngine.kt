package com.example.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.PlaybackParams
import android.util.Log
import com.example.model.TtsVoiceGenderPreference
import com.example.model.TtsVoicePersona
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
import kotlin.math.tanh

/**
 * Acoustic prosody profile for each selectable voice persona.
 * Controls VITS stochastic expressiveness (noiseScale, noiseScaleW), pacing (speedMultiplier),
 * warmth pitch offset, and natural inter-sentence breathing pause duration.
 */
data class PersonaAcousticProfile(
    val noiseScale: Float,
    val noiseScaleW: Float,
    val lengthScale: Float,
    val speedMultiplier: Float,
    val pitchOffset: Float,
    val interSentencePauseMs: Int
)

/**
 * High-performance offline Neural Text-to-Speech engine powered by Sherpa-ONNX + Piper VITS.
 * Completely independent of Android's system TTS engine — runs 100% locally via ONNX Runtime
 * with persona-tuned VITS prosody, studio soft-limiting audio polish, natural breathing pauses,
 * gender timbre adaptation, direct PCM-16 AudioTrack playback on USAGE_MEDIA, and full drain sync.
 */
class SherpaNeuralTtsEngine private constructor() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val engineMutex = Mutex()
    private val playbackLock = Any()
    private val trackLifecycleLock = Any()
    private val releasedTracks = java.util.Collections.newSetFromMap(java.util.WeakHashMap<AudioTrack, Boolean>())

    @Volatile
    private var cachedEngineKey: String? = null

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

    @Volatile
    private var audioCache: TtsAudioCache? = null

    fun initCache(context: Context) {
        if (audioCache == null) {
            synchronized(playbackLock) {
                if (audioCache == null) {
                    audioCache = TtsAudioCache(context.applicationContext)
                }
            }
        }
    }

    fun speak(
        modelFiles: ResolvedTtsModelFiles,
        chunks: List<String>,
        locale: VoiceLocale,
        speechRate: Float,
        speechPitch: Float,
        persona: TtsVoicePersona = TtsVoicePersona.CONVERSATIONAL,
        preferredGender: TtsVoiceGenderPreference = TtsVoiceGenderPreference.AUTO,
        conversationalMode: Boolean = true,
        onSynthesizing: () -> Unit,
        onPlaybackStarted: () -> Unit,
        onProgress: (Float) -> Unit,
        onCompleted: () -> Unit,
        onError: (Throwable) -> Unit
    ) {
        stop()

        val sessionCancelled = AtomicBoolean(false)
        val profile = resolveAcousticProfile(modelFiles.spec.baseAcousticProfile, persona)
        val effectiveRate = (speechRate * profile.speedMultiplier).coerceIn(0.55f, 2.0f)
        val genderPitchDelta = computeGenderPitchDelta(modelFiles.spec.gender, preferredGender)
        val effectivePitch = (speechPitch + profile.pitchOffset + genderPitchDelta).coerceIn(0.72f, 1.38f)

        val job = scope.launch {
            var track: AudioTrack? = null
            try {
                val chunkPairs = chunks
                    .map { raw ->
                        raw.trim() to PersianSpeechNormalizer.normalize(
                            raw = raw,
                            locale = locale,
                            persona = persona,
                            conversationalMode = conversationalMode
                        )
                    }
                    .filter { (raw, norm) -> raw.isNotBlank() || norm.isNotBlank() }

                if (chunkPairs.isEmpty()) {
                    onCompleted()
                    return@launch
                }

                val cache = audioCache
                val modelId = modelFiles.spec.id
                val chunkKeys = chunkPairs.map { (rawChunk, normalizedChunk) ->
                    val primaryInput = normalizedChunk.ifBlank { rawChunk }
                    cache?.buildKey(
                        modelId = modelId,
                        personaName = persona.name,
                        conversationalMode = conversationalMode,
                        localeName = locale.name,
                        effectiveRate = effectiveRate,
                        normalizedText = primaryInput
                    )
                }

                // Check if the first chunk is already cached so we don't even show synthesizing spinner
                val firstCached = chunkKeys.firstOrNull()?.let { key -> cache?.get(modelId, key) }
                if (firstCached == null) {
                    onSynthesizing()
                }

                var loadedTts: OfflineTts? = null
                var sampleRate = firstCached?.sampleRate ?: 22050
                var playbackNotified = false
                var totalFramesWritten = 0L
                val totalChunks = chunkPairs.size

                for ((index, pair) in chunkPairs.withIndex()) {
                    if (sessionCancelled.get() || !isActive) break
                    val (rawChunk, normalizedChunk) = pair
                    val primaryInput = normalizedChunk.ifBlank { rawChunk }
                    val chunkHash = chunkKeys[index]

                    val cachedChunk = if (index == 0 && firstCached != null) {
                        firstCached
                    } else if (chunkHash != null) {
                        cache?.get(modelId, chunkHash)
                    } else {
                        null
                    }

                    val chunkSampleRate: Int
                    val pcm16: ShortArray

                    if (cachedChunk != null) {
                        chunkSampleRate = cachedChunk.sampleRate
                        pcm16 = cachedChunk.pcm16
                    } else {
                        if (!playbackNotified) {
                            onSynthesizing()
                        }
                        val tts = loadedTts ?: getOrLoadTts(modelFiles, persona, profile).also {
                            loadedTts = it
                            if (sampleRate <= 0) {
                                sampleRate = it.sampleRate().takeIf { sr -> sr > 0 } ?: 22050
                            }
                        }
                        if (sessionCancelled.get() || !isActive) break

                        var audio = engineMutex.withLock {
                            if (sessionCancelled.get() || !isActive) null
                            else tts.generate(text = primaryInput, sid = 0, speed = effectiveRate)
                        } ?: break

                        if (audio.samples.isEmpty() && rawChunk.isNotBlank() && rawChunk != primaryInput) {
                            audio = engineMutex.withLock {
                                if (sessionCancelled.get() || !isActive) null
                                else tts.generate(text = rawChunk, sid = 0, speed = effectiveRate)
                            } ?: break
                        }

                        if (sessionCancelled.get() || !isActive) break
                        if (audio.samples.isEmpty()) continue

                        chunkSampleRate = audio.sampleRate.takeIf { it > 0 }
                            ?: tts.sampleRate().takeIf { it > 0 }
                            ?: sampleRate
                        val polished = polishAudioSamples(audio.samples, chunkSampleRate)
                        pcm16 = floatToPcm16(polished)

                        if (chunkHash != null && pcm16.isNotEmpty()) {
                            cache?.put(modelId, chunkHash, CachedTtsChunk(chunkSampleRate, pcm16))
                        }
                    }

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
                        track = createAudioTrack(sampleRate, effectivePitch)
                        synchronized(playbackLock) {
                            if (sessionCancelled.get()) {
                                releaseTrackQuietly(track)
                                track = null
                                return@launch
                            }
                            activeTrack = track
                        }
                        val started = runCatching {
                            track?.play()
                            true
                        }.getOrDefault(false)
                        if (!started) {
                            releaseTrackQuietly(track)
                            synchronized(playbackLock) {
                                if (activeTrack === track) activeTrack = null
                            }
                            track = null
                            break
                        }
                    }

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

                    // Natural human breathing pause between sentences
                    if (index < totalChunks - 1 && !sessionCancelled.get() && isActive) {
                        val pauseFrames = ((sampleRate * profile.interSentencePauseMs) / 1000)
                            .coerceIn(1024, sampleRate)
                        val pauseWritten = writePcm16Samples(
                            track = currentTrack,
                            samples = ShortArray(pauseFrames),
                            sessionCancelled = sessionCancelled,
                            chunkIndex = index,
                            totalChunks = totalChunks,
                            onProgress = null
                        )
                        totalFramesWritten += pauseWritten
                    }
                }

                if (sessionCancelled.get() || !isActive) return@launch

                val finalTrack = track
                if (finalTrack == null || totalFramesWritten <= 0L) {
                    onError(IllegalStateException("Neural TTS generated 0 audio samples for text."))
                    return@launch
                }

                // Append a short 140ms tail silence pad so the audio HAL flushes the final phoneme smoothly
                val tailPadFrames = (sampleRate * 0.14f).toInt().coerceIn(512, 5600)
                val padWritten = writePcm16Samples(
                    track = finalTrack,
                    samples = ShortArray(tailPadFrames),
                    sessionCancelled = sessionCancelled,
                    chunkIndex = totalChunks - 1,
                    totalChunks = totalChunks,
                    onProgress = null
                )
                totalFramesWritten += padWritten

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
            } catch (oom: OutOfMemoryError) {
                Log.e(TAG, "Neural TTS OOM for model=${modelFiles.spec.id}", oom)
                audioCache?.evictModel(modelFiles.spec.id)
                if (!sessionCancelled.get()) {
                    onError(oom)
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Neural TTS playback failed for model=${modelFiles.spec.id}", t)
                if (!sessionCancelled.get()) {
                    onError(t)
                }
            } finally {
                synchronized(playbackLock) {
                    if (activeTrack === track) {
                        activeTrack = null
                    }
                }
                releaseTrackQuietly(track)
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
        // Pause/flush/stop under guard only if not already released by owner coroutine's finally block
        if (trackToStop != null) {
            synchronized(trackLifecycleLock) {
                if (releasedTracks.contains(trackToStop).not()) {
                    runCatching {
                        if (trackToStop.state == AudioTrack.STATE_INITIALIZED) {
                            trackToStop.pause()
                            trackToStop.flush()
                            trackToStop.stop()
                        }
                    }
                }
            }
        }
        jobToCancel?.cancel()
    }

    fun evictModel(modelId: String) {
        scope.launch {
            audioCache?.evictModel(modelId)
            engineMutex.withLock {
                if (cachedModelId == modelId) {
                    stop()
                    runCatching { cachedTts?.release() }
                    cachedTts = null
                    cachedModelId = null
                    cachedEngineKey = null
                }
            }
        }
    }

    private suspend fun getOrLoadTts(
        modelFiles: ResolvedTtsModelFiles,
        persona: TtsVoicePersona,
        profile: PersonaAcousticProfile
    ): OfflineTts {
        val engineKey = "${modelFiles.spec.id}_${persona.name}"
        return engineMutex.withLock {
            val existing = cachedTts
            if (existing != null && cachedEngineKey == engineKey) {
                return@withLock existing
            }
            runCatching { existing?.release() }
            cachedTts = null
            cachedModelId = null
            cachedEngineKey = null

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
                noiseScale = profile.noiseScale,
                noiseScaleW = profile.noiseScaleW,
                lengthScale = profile.lengthScale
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
            cachedEngineKey = engineKey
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

        val clampedPitch = speechPitch.coerceIn(0.72f, 1.38f)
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

    /**
     * Applies gentle studio polish to raw VITS PCM output:
     * 1) Removes any DC offset so transitions stay click-free
     * 2) Balances loudness smoothly with a soft tanh limiter (no harsh clipping)
     * 3) Adds subtle 8ms fade-in and 18ms fade-out ramps for natural breath transitions
     */
    private fun polishAudioSamples(raw: FloatArray, sampleRate: Int): FloatArray {
        if (raw.isEmpty()) return raw
        val n = raw.size
        var sum = 0.0
        var peak = 0f
        for (i in 0 until n) {
            val v = raw[i]
            sum += v
            val a = abs(v)
            if (a > peak) peak = a
        }
        if (peak < 1e-5f) return raw

        val dc = (sum / n).toFloat()
        val targetPeak = 0.88f
        val gain = (targetPeak / peak).coerceIn(0.6f, 2.2f)

        val fadeInLen = ((sampleRate * 8) / 1000).coerceAtMost(n / 4)
        val fadeOutLen = ((sampleRate * 18) / 1000).coerceAtMost(n / 4)

        val out = FloatArray(n)
        for (i in 0 until n) {
            var s = (raw[i] - dc) * gain
            // Soft analog-style saturation only near ceiling
            if (abs(s) > 0.82f) {
                s = (0.94 * tanh(s.toDouble() / 0.94)).toFloat()
            }
            if (fadeInLen > 0 && i < fadeInLen) {
                s *= (i.toFloat() / fadeInLen.toFloat())
            } else if (fadeOutLen > 0 && i >= n - fadeOutLen) {
                val remain = (n - 1 - i).coerceAtLeast(0)
                s *= (remain.toFloat() / fadeOutLen.toFloat())
            }
            out[i] = s.coerceIn(-1.0f, 1.0f)
        }
        return out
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
            val written = runCatching {
                if (track.state != AudioTrack.STATE_INITIALIZED) return writtenTotal
                track.write(samples, offset, count, AudioTrack.WRITE_BLOCKING)
            }.getOrElse { err ->
                Log.w(TAG, "AudioTrack.write interrupted: ${err.message}")
                return writtenTotal
            }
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
        var lastHead = runCatching { track.playbackHeadPosition.toLong() and 0xFFFFFFFFL }.getOrDefault(targetFrames)
        var lastAdvanceMs = startMs
        val initialRemainingFrames = (targetFrames - lastHead).coerceAtLeast(0L)
        val expectedRemainingMs = ((initialRemainingFrames * 1000L) / sampleRate.toLong()).coerceAtLeast(150L)
        val maxWaitMs = expectedRemainingMs + 1200L

        while (!sessionCancelled.get()) {
            val head = runCatching {
                if (track.state != AudioTrack.STATE_INITIALIZED) return
                track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
            }.getOrElse { return }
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
                break
            }

            if (now - startMs >= maxWaitMs) break
            delay(30L)
        }
    }

    private fun releaseTrackQuietly(track: AudioTrack?) {
        if (track == null) return
        synchronized(trackLifecycleLock) {
            if (!releasedTracks.add(track)) return
            runCatching {
                if (track.state == AudioTrack.STATE_INITIALIZED &&
                    track.playState == AudioTrack.PLAYSTATE_PLAYING
                ) {
                    track.stop()
                }
            }
            runCatching { track.release() }
        }
    }

    companion object {
        private const val TAG = "SherpaNeuralTts"

        @Volatile
        private var instance: SherpaNeuralTtsEngine? = null

        fun getInstance(): SherpaNeuralTtsEngine {
            return instance ?: synchronized(this) {
                instance ?: SherpaNeuralTtsEngine().also { instance = it }
            }
        }

        fun acousticProfileFor(persona: TtsVoicePersona): PersonaAcousticProfile = when (persona) {
            TtsVoicePersona.CONVERSATIONAL -> PersonaAcousticProfile(
                noiseScale = 0.74f,
                noiseScaleW = 0.88f,
                lengthScale = 0.98f,
                speedMultiplier = 1.02f,
                pitchOffset = 0.01f,
                interSentencePauseMs = 210
            )
            TtsVoicePersona.FRIENDLY -> PersonaAcousticProfile(
                noiseScale = 0.78f,
                noiseScaleW = 0.90f,
                lengthScale = 1.00f,
                speedMultiplier = 1.00f,
                pitchOffset = 0.04f,
                interSentencePauseMs = 240
            )
            TtsVoicePersona.FORMAL -> PersonaAcousticProfile(
                noiseScale = 0.56f,
                noiseScaleW = 0.72f,
                lengthScale = 1.02f,
                speedMultiplier = 0.97f,
                pitchOffset = -0.02f,
                interSentencePauseMs = 270
            )
            TtsVoicePersona.CALM -> PersonaAcousticProfile(
                noiseScale = 0.65f,
                noiseScaleW = 0.82f,
                lengthScale = 1.08f,
                speedMultiplier = 0.92f,
                pitchOffset = -0.04f,
                interSentencePauseMs = 340
            )
            TtsVoicePersona.ENERGETIC -> PersonaAcousticProfile(
                noiseScale = 0.80f,
                noiseScaleW = 0.92f,
                lengthScale = 0.92f,
                speedMultiplier = 1.08f,
                pitchOffset = 0.05f,
                interSentencePauseMs = 150
            )
        }

        fun resolveAcousticProfile(
            baseOverride: PersonaAcousticProfile?,
            persona: TtsVoicePersona
        ): PersonaAcousticProfile {
            val personaProfile = acousticProfileFor(persona)
            if (baseOverride == null) return personaProfile
            if (persona == TtsVoicePersona.CONVERSATIONAL) return baseOverride

            val neutral = acousticProfileFor(TtsVoicePersona.CONVERSATIONAL)
            return PersonaAcousticProfile(
                noiseScale = (baseOverride.noiseScale + (personaProfile.noiseScale - neutral.noiseScale))
                    .coerceIn(0.35f, 1.0f),
                noiseScaleW = (baseOverride.noiseScaleW + (personaProfile.noiseScaleW - neutral.noiseScaleW))
                    .coerceIn(0.45f, 1.0f),
                lengthScale = (baseOverride.lengthScale + (personaProfile.lengthScale - neutral.lengthScale))
                    .coerceIn(0.75f, 1.35f),
                speedMultiplier = (baseOverride.speedMultiplier * (personaProfile.speedMultiplier / neutral.speedMultiplier))
                    .coerceIn(0.75f, 1.35f),
                pitchOffset = (baseOverride.pitchOffset + (personaProfile.pitchOffset - neutral.pitchOffset))
                    .coerceIn(-0.18f, 0.20f),
                interSentencePauseMs = (baseOverride.interSentencePauseMs + (personaProfile.interSentencePauseMs - neutral.interSentencePauseMs))
                    .coerceIn(100, 600)
            )
        }

        /**
         * Applies a gentle vocal pitch adaptation ONLY when the user explicitly chose Female or Male
         * but hasn't yet downloaded a native voice model of that gender. Native matching models
         * always play at 0.0f offset for maximum realism.
         */
        fun computeGenderPitchDelta(
            modelGender: TtsVoiceGender,
            preferredGender: TtsVoiceGenderPreference
        ): Float = when {
            preferredGender == TtsVoiceGenderPreference.FEMALE && modelGender == TtsVoiceGender.MALE -> 0.16f
            preferredGender == TtsVoiceGenderPreference.MALE && modelGender == TtsVoiceGender.FEMALE -> -0.14f
            else -> 0.0f
        }
    }
}
