package com.example.voice

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.EOFException
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.sqrt

/**
 * Offline speech-to-text engine running Telegram's open-source TinyASR transducer ONNX models
 * directly on device using the bundled sherpa-onnx runtime (16kHz mono PCM-16 capture).
 *
 * Includes:
 * - Instant O(1) FileChannel-based ONNX metadata pre-flight validation (cached by file stats).
 * - Proper `"transducer"` / `"nemo_transducer"` model_type dispatch to avoid double-loading the
 *   67 MB encoder and spawning a second Ort::Env in sherpa-onnx v1.12.28.
 * - Full native lifecycle locking between decode() and release()/evictModel() to prevent UAF.
 * - Persistent synchronous crash-guard circuit breaker so an uncatchable native SIGABRT/SIGSEGV
 *   on an incompatible device automatically quarantines the model and fails over to Vosk.
 */
class TinyAsrOfflineRecognizer(
    context: Context? = null,
    private val onLoading: () -> Unit,
    private val onReady: () -> Unit,
    private val onRmsChanged: (Float) -> Unit,
    private val onPartialResult: (String) -> Unit,
    private val onFinalResult: (String) -> Unit,
    private val onError: (String) -> Unit
) {
    private val appContext: Context? = context?.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val isRecording = AtomicBoolean(false)
    private val isCancelled = AtomicBoolean(false)
    private val isReleased = AtomicBoolean(false)
    private val sessionCounter = AtomicInteger(0)

    @Volatile
    private var activeJob: Job? = null

    @Volatile
    private var lastCapturedPcm: ShortArray? = null

    fun consumeLastCapturedPcm(): ShortArray? {
        val pcm = lastCapturedPcm
        lastCapturedPcm = null
        return pcm
    }

    fun isModelLoaded(modelId: String): Boolean {
        return synchronized(cacheLock) { cachedModelId == modelId && cachedRecognizer != null }
    }

    fun isModelQuarantined(modelId: String, modelDir: File): Boolean {
        val ctx = appContext ?: return false
        reconcilePendingCrashGuard(ctx)
        val fp = computeModelFingerprint(modelId, modelDir) ?: return false
        return getQuarantinedFingerprints(ctx).contains(fp)
    }

    fun preload(modelId: String, modelDir: File) {
        if (isReleased.get() || isModelLoaded(modelId)) return
        val ctx = appContext
        if (ctx != null) {
            reconcilePendingCrashGuard(ctx)
            val fp = computeModelFingerprint(modelId, modelDir)
            if (fp != null && getQuarantinedFingerprints(ctx).contains(fp)) {
                Log.w(TAG, "Skipping preload for quarantined TinyASR model=$modelId")
                return
            }
        }
        scope.launch {
            runCatching {
                val compat = checkSherpaCompatibility(modelId, modelDir)
                if (!compat.compatible) {
                    Log.w(TAG, "Skipping preload for incompatible TinyASR model=$modelId: ${compat.reason}")
                    return@launch
                }
                getOrCreateRecognizer(modelId, modelDir)
            }.onFailure { err ->
                Log.w(TAG, "TinyASR preload failed for $modelId: ${err.message}")
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun start(modelId: String, modelDir: File) {
        if (isReleased.get()) return
        cancel()
        val sessionId = sessionCounter.incrementAndGet()
        isCancelled.set(false)
        isRecording.set(true)
        lastCapturedPcm = null

        val ctx = appContext
        if (ctx != null) {
            reconcilePendingCrashGuard(ctx)
            val fp = computeModelFingerprint(modelId, modelDir)
            if (fp != null && getQuarantinedFingerprints(ctx).contains(fp)) {
                isRecording.set(false)
                if (isSessionActive(sessionId)) {
                    postMain(sessionId) {
                        onError("$ERROR_MODEL_QUARANTINED: Previous native crash detected for $modelId")
                    }
                }
                return
            }
        }

        val alreadyWarm = isModelLoaded(modelId)
        if (!alreadyWarm) {
            postMain(sessionId) { onLoading() }
        }

        activeJob = scope.launch {
            // 1. Safe pure-Kotlin ONNX metadata pre-flight check before touching native sherpa-onnx
            if (!alreadyWarm) {
                val compat = checkSherpaCompatibility(modelId, modelDir)
                if (!compat.compatible) {
                    Log.w(TAG, "Blocked unsafe TinyASR load for $modelId: ${compat.reason}")
                    isRecording.set(false)
                    if (isSessionActive(sessionId)) {
                        postMain(sessionId) {
                            onError("$ERROR_MODEL_INCOMPATIBLE: ${compat.reason}")
                        }
                    }
                    return@launch
                }
            }

            val recognizer = try {
                getOrCreateRecognizer(modelId, modelDir)
            } catch (oom: OutOfMemoryError) {
                evictModel(modelId)
                isRecording.set(false)
                if (isSessionActive(sessionId)) {
                    postMain(sessionId) { onError("OOM: ${oom.message}") }
                }
                return@launch
            } catch (t: Throwable) {
                isRecording.set(false)
                if (isSessionActive(sessionId)) {
                    val msg = t.message.orEmpty()
                    val code = if (msg.startsWith(ERROR_MODEL_INCOMPATIBLE) ||
                        msg.startsWith(ERROR_MODEL_QUARANTINED)
                    ) {
                        msg
                    } else {
                        "MODEL_LOAD_FAILED: ${t.localizedMessage ?: t.javaClass.simpleName}"
                    }
                    postMain(sessionId) { onError(code) }
                }
                return@launch
            }

            if (!isSessionActive(sessionId) || !isRecording.get() || !isActive) {
                isRecording.set(false)
                return@launch
            }

            val sampleRate = SAMPLE_RATE
            val minBuf = runCatching {
                AudioRecord.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
            }.getOrDefault(-1)
            if (minBuf <= 0) {
                isRecording.set(false)
                if (isSessionActive(sessionId)) {
                    postMain(sessionId) { onError("AudioRecord invalid min buffer size: $minBuf") }
                }
                return@launch
            }

            val bufferSize = maxOf(minBuf * 2, sampleRate / 2 * 2)
            val recorder = try {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
            } catch (se: SecurityException) {
                isRecording.set(false)
                if (isSessionActive(sessionId)) {
                    postMain(sessionId) { onError("Microphone permission missing: ${se.message}") }
                }
                return@launch
            } catch (t: Throwable) {
                isRecording.set(false)
                if (isSessionActive(sessionId)) {
                    postMain(sessionId) { onError(t.message ?: "AudioRecord init failed") }
                }
                return@launch
            }

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { recorder.release() }
                isRecording.set(false)
                if (isSessionActive(sessionId)) {
                    postMain(sessionId) { onError("AudioRecord not initialized") }
                }
                return@launch
            }

            // Use primitive growing FloatArray to avoid boxing millions of Float objects
            var pcmBuffer = FloatArray(sampleRate * 8)
            var pcmLength = 0
            val maxSamples = sampleRate * MAX_RECORD_SECONDS
            val chunk = ShortArray(CHUNK_SAMPLES)
            var lastRmsPostMs = 0L

            try {
                recorder.startRecording()
                if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    isRecording.set(false)
                    if (isSessionActive(sessionId)) {
                        postMain(sessionId) { onError("Microphone could not start recording") }
                    }
                    return@launch
                }

                postMain(sessionId) { onReady() }

                while (isRecording.get() && isSessionActive(sessionId) && isActive) {
                    val read = recorder.read(chunk, 0, chunk.size)
                    if (read > 0) {
                        val needed = pcmLength + read
                        if (needed > pcmBuffer.size) {
                            val newCap = minOf(maxSamples, maxOf(pcmBuffer.size * 2, needed))
                            if (newCap > pcmBuffer.size) {
                                pcmBuffer = pcmBuffer.copyOf(newCap)
                            }
                        }
                        val copyCount = minOf(read, pcmBuffer.size - pcmLength)
                        var sumSq = 0.0
                        for (i in 0 until copyCount) {
                            val norm = chunk[i] / 32768f
                            pcmBuffer[pcmLength++] = norm
                            sumSq += norm * norm
                        }
                        val now = System.currentTimeMillis()
                        if (now - lastRmsPostMs >= 65L && copyCount > 0) {
                            lastRmsPostMs = now
                            val rms = sqrt(sumSq / copyCount).toFloat()
                            val normalized = (rms * 5.2f).coerceIn(0f, 1f)
                            postMain(sessionId) { onRmsChanged(normalized) }
                        }
                    } else if (read < 0) {
                        // Break cleanly on ERROR_INVALID_OPERATION / ERROR_DEAD_OBJECT
                        Log.w(TAG, "AudioRecord.read returned error=$read")
                        break
                    }

                    if (pcmLength >= maxSamples) {
                        isRecording.set(false)
                    }
                }
            } catch (t: Throwable) {
                if (isSessionActive(sessionId)) {
                    postMain(sessionId) { onError(t.message ?: "Recording failed") }
                }
                return@launch
            } finally {
                // Only this worker coroutine stops and releases AudioRecord — zero cross-thread race
                runCatching {
                    if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder.stop()
                    }
                }
                runCatching { recorder.release() }
            }

            if (!isSessionActive(sessionId) || !isActive) return@launch

            if (pcmLength < sampleRate / 4) {
                postMain(sessionId) { onFinalResult("") }
                return@launch
            }

            // Keep PCM-16 snapshot for zero-repeat failover to Vosk if Sherpa-ONNX fails at decode time
            lastCapturedPcm = ShortArray(pcmLength) { idx ->
                (pcmBuffer[idx] * 32767f).toInt().coerceIn(-32768, 32767).toShort()
            }

            // Condition audio: remove DC offset, trim leading/trailing dead silence, and collapse
            // long silent gaps so Zipformer2 never hallucinates or loops repeated words on silence.
            val conditioned = conditionAudioForZipformer(pcmBuffer, pcmLength, sampleRate)
            if (conditioned == null) {
                lastCapturedPcm = null
                if (isSessionActive(sessionId)) {
                    postMain(sessionId) { onFinalResult("") }
                }
                return@launch
            }

            val fp = computeModelFingerprint(modelId, modelDir)
            try {
                // Guard native createStream/decode/getResult with cacheLock so evictModel() can NEVER
                // call OfflineRecognizer.release() concurrently (prevents C++ use-after-free SIGSEGV).
                val rawText = synchronized(cacheLock) {
                    if (cachedModelId != modelId || cachedRecognizer !== recognizer) {
                        throw IllegalStateException("Recognizer was evicted before decode")
                    }
                    if (!hasValidNativePtr(recognizer)) {
                        throw IllegalStateException("Recognizer native pointer is invalid")
                    }
                    if (ctx != null && fp != null) {
                        markAttemptInProgress(ctx, fp, phase = "decode")
                    }
                    try {
                        val stream = recognizer.createStream()
                        try {
                            stream.acceptWaveform(conditioned, sampleRate)
                            recognizer.decode(stream)
                            val result = recognizer.getResult(stream)
                            result?.text?.trim().orEmpty()
                        } finally {
                            runCatching { stream.release() }
                        }
                    } finally {
                        if (ctx != null) {
                            clearAttemptInProgress(ctx)
                        }
                    }
                }
                val text = deduplicateTranscript(rawText)
                lastCapturedPcm = null
                if (isSessionActive(sessionId)) {
                    postMain(sessionId) {
                        onFinalResult(text)
                    }
                }
            } catch (oom: OutOfMemoryError) {
                evictModel(modelId)
                if (isSessionActive(sessionId)) {
                    postMain(sessionId) { onError("OOM: ${oom.message}") }
                }
            } catch (t: Throwable) {
                if (isSessionActive(sessionId)) {
                    postMain(sessionId) { onError("DECODE_FAILED: ${t.message ?: "TinyASR decode failed"}") }
                }
            }
        }
    }

    fun stopAndFinalize() {
        // Worker exits cleanly on its next 32ms read cycle — never call AudioRecord.stop() cross-thread
        isRecording.set(false)
    }

    fun cancel() {
        isCancelled.set(true)
        isRecording.set(false)
        sessionCounter.incrementAndGet()
        activeJob?.cancel()
        activeJob = null
    }

    fun release() {
        isReleased.set(true)
        lastCapturedPcm = null
        cancel()
        mainHandler.removeCallbacksAndMessages(null)
        scope.cancel()
    }

    private fun isSessionActive(sessionId: Int): Boolean {
        return !isReleased.get() && !isCancelled.get() && sessionCounter.get() == sessionId
    }

    private fun postMain(sessionId: Int, block: () -> Unit) {
        mainHandler.post {
            if (isSessionActive(sessionId)) {
                block()
            }
        }
    }

    private fun resolveNumThreads(): Int {
        val ctx = appContext
        if (ctx != null) {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            if (am != null) {
                val info = ActivityManager.MemoryInfo()
                am.getMemoryInfo(info)
                val totalRamGb = info.totalMem / (1024.0 * 1024.0 * 1024.0)
                if (totalRamGb < 4.5) return 1
            }
        }
        return Runtime.getRuntime().availableProcessors().coerceIn(1, 2)
    }

    private fun getOrCreateRecognizer(modelId: String, modelDir: File): OfflineRecognizer {
        synchronized(cacheLock) {
            if (cachedModelId == modelId && cachedRecognizer != null) {
                return cachedRecognizer!!
            }
            val ctx = appContext
            val fp = computeModelFingerprint(modelId, modelDir)
            if (ctx != null) {
                reconcilePendingCrashGuard(ctx)
                if (fp != null && getQuarantinedFingerprints(ctx).contains(fp)) {
                    throw IllegalStateException("$ERROR_MODEL_QUARANTINED: Previous native crash detected for $modelId")
                }
            }

            val compat = checkSherpaCompatibility(modelId, modelDir)
            if (!compat.compatible) {
                throw IllegalStateException("$ERROR_MODEL_INCOMPATIBLE: ${compat.reason}")
            }

            runCatching { cachedRecognizer?.release() }
            cachedRecognizer = null
            cachedModelId = null

            val files = resolveTransducerFiles(modelDir)
                ?: throw IllegalStateException("Missing encoder/decoder/joiner/tokens files in $modelDir")

            val transducerConfig = OfflineTransducerModelConfig(
                encoder = files.encoder.absolutePath,
                decoder = files.decoder.absolutePath,
                joiner = files.joiner.absolutePath
            )
            // Always pass "transducer" or "nemo_transducer" — passing "zipformer2" triggers a bug
            // path in sherpa-onnx v1.12.28 that creates a duplicate Ort::Env and loads the 67 MB
            // encoder ONNX session TWICE simultaneously.
            val modelConfig = OfflineModelConfig(
                transducer = transducerConfig,
                tokens = files.tokens.absolutePath,
                numThreads = resolveNumThreads(),
                debug = false,
                provider = "cpu",
                modelType = compat.resolvedModelType
            )
            val featConfig = FeatureConfig(
                sampleRate = SAMPLE_RATE,
                featureDim = 80,
                dither = 0f
            )
            // Official Shenava-Rizeh v1.6 / Zipformer2 decoding uses modified_beam_search (beam=4),
            // which avoids greedy_search token/word repetition loops during pauses or light noise.
            val config = OfflineRecognizerConfig(
                featConfig = featConfig,
                modelConfig = modelConfig,
                decodingMethod = "modified_beam_search",
                maxActivePaths = 4
            )

            if (ctx != null && fp != null) {
                markAttemptInProgress(ctx, fp, phase = "load")
            }
            val finalRecognizer = try {
                OfflineRecognizer(config = config)
            } finally {
                if (ctx != null) {
                    clearAttemptInProgress(ctx)
                }
            }

            if (!hasValidNativePtr(finalRecognizer)) {
                runCatching { finalRecognizer.release() }
                throw IllegalStateException("MODEL_LOAD_FAILED: sherpa-onnx returned null native handle")
            }

            cachedRecognizer = finalRecognizer
            cachedModelId = modelId
            return finalRecognizer
        }
    }

    data class TransducerFiles(
        val encoder: File,
        val decoder: File,
        val joiner: File,
        val tokens: File
    )

    data class CompatibilityResult(
        val compatible: Boolean,
        val resolvedModelType: String = "",
        val reason: String = ""
    )

    companion object {
        private const val TAG = "TinyAsrRecognizer"
        private const val SAMPLE_RATE = 16000
        private const val MIN_DECODE_SAMPLES = SAMPLE_RATE / 2 // 0.5s minimum safe Zipformer2 input
        private const val CHUNK_SAMPLES = 512 // ~32ms chunks for responsive stop/cancel without cross-thread stop()
        private const val MAX_RECORD_SECONDS = 60

        const val ERROR_MODEL_INCOMPATIBLE = "MODEL_INCOMPATIBLE"
        const val ERROR_MODEL_QUARANTINED = "MODEL_QUARANTINED"

        private const val PREFS_GUARD = "tinyasr_native_guard"
        private const val KEY_ATTEMPT_IN_PROGRESS = "attempt_in_progress"
        private const val KEY_ATTEMPT_FINGERPRINT = "attempt_fingerprint"
        private const val KEY_ATTEMPT_PHASE = "attempt_phase"
        private const val KEY_QUARANTINED = "quarantined_fingerprints"
        // Bump whenever native init/model dispatch logic changes so devices retry cleanly once
        private const val GUARD_SCHEMA_VERSION = "v3_beam4_vad"

        /**
         * Removes DC offset, trims dead leading/trailing silence, collapses long silent pauses,
         * and ensures a safe minimum length for Zipformer2 subsampling.
         * Returns `null` if the capture contains only silence/noise floor.
         */
        internal fun conditionAudioForZipformer(
            raw: FloatArray,
            length: Int,
            sampleRate: Int
        ): FloatArray? {
            if (length <= 0) return null

            // 1. Remove DC offset so mic bias never looks like constant speech energy
            var sum = 0.0
            for (i in 0 until length) sum += raw[i]
            val mean = (sum / length).toFloat()

            val centered = FloatArray(length) { idx -> raw[idx] - mean }
            val frameSize = (sampleRate / 50).coerceAtLeast(160) // 20ms frames (320 samples @ 16kHz)
            val frameCount = (length + frameSize - 1) / frameSize
            if (frameCount == 0) return null

            val frameRms = FloatArray(frameCount)
            var peakRms = 0f
            for (f in 0 until frameCount) {
                val start = f * frameSize
                val end = minOf(length, start + frameSize)
                val count = end - start
                if (count <= 0) continue
                var sq = 0.0
                for (i in start until end) {
                    val v = centered[i]
                    sq += v * v
                }
                val rms = sqrt(sq / count).toFloat()
                frameRms[f] = rms
                if (rms > peakRms) peakRms = rms
            }

            // Pure silence / faint hiss -> avoid Zipformer2 hallucinating repeated words
            if (peakRms < 0.008f) return null

            val sortedRms = frameRms.copyOf().apply { sort() }
            val noiseFloor = sortedRms[(sortedRms.size * 2) / 10].coerceIn(0.002f, 0.02f)
            val activeThreshold = maxOf(0.008f, minOf(noiseFloor * 2.4f, peakRms * 0.22f))

            var firstActive = -1
            var lastActive = -1
            for (f in 0 until frameCount) {
                if (frameRms[f] >= activeThreshold) {
                    if (firstActive == -1) firstActive = f
                    lastActive = f
                }
            }
            if (firstActive == -1 || lastActive < firstActive) return null

            val padFrames = 10 // 200ms margin around speech edges
            val trimStartFrame = (firstActive - padFrames).coerceAtLeast(0)
            val trimEndFrame = (lastActive + padFrames).coerceAtMost(frameCount - 1)

            // 2. Collapse only long internal dead-silence gaps (> 1.0s) down to 0.6s (0.3s each side)
            val maxSilentFrames = 50 // 1.0s
            val keptSilentFrames = 15 // 0.3s
            val totalSpan = trimEndFrame - trimStartFrame + 1
            val keepFlags = BooleanArray(totalSpan) { true }
            var hasLongGap = false
            var idx = 0
            while (idx < totalSpan) {
                if (frameRms[trimStartFrame + idx] < activeThreshold) {
                    val gapStart = idx
                    while (idx < totalSpan && frameRms[trimStartFrame + idx] < activeThreshold) {
                        idx++
                    }
                    val gapLen = idx - gapStart
                    if (gapLen > maxSilentFrames) {
                        hasLongGap = true
                        for (g in (gapStart + keptSilentFrames) until (idx - keptSilentFrames)) {
                            keepFlags[g] = false
                        }
                    }
                } else {
                    idx++
                }
            }
            val resultSamples = if (!hasLongGap) {
                val s = trimStartFrame * frameSize
                val e = minOf(length, (trimEndFrame + 1) * frameSize)
                centered.copyOfRange(s, e)
            } else {
                var total = 0
                for (f in trimStartFrame..trimEndFrame) {
                    if (keepFlags[f - trimStartFrame]) {
                        val s = f * frameSize
                        val e = minOf(length, s + frameSize)
                        total += (e - s)
                    }
                }
                val out = FloatArray(total)
                var pos = 0
                for (f in trimStartFrame..trimEndFrame) {
                    if (keepFlags[f - trimStartFrame]) {
                        val s = f * frameSize
                        val e = minOf(length, s + frameSize)
                        val n = e - s
                        System.arraycopy(centered, s, out, pos, n)
                        pos += n
                    }
                }
                out
            }

            if (resultSamples.isEmpty()) return null
            return if (resultSamples.size < MIN_DECODE_SAMPLES) {
                resultSamples.copyOf(MIN_DECODE_SAMPLES)
            } else {
                resultSamples
            }
        }

        /**
         * Strips leaked special tokens and collapses stuttered consecutive duplicate words/phrases
         * produced by RNN-T transducer models during pauses or background noise.
         */
        internal fun deduplicateTranscript(raw: String): String {
            if (raw.isBlank()) return ""
            val cleaned = raw
                .replace(SPECIAL_TOKEN_REGEX, " ")
                .replace(WHITESPACE_REGEX, " ")
                .trim()
            if (cleaned.isEmpty()) return ""

            val words = cleaned.split(' ').filter { it.isNotBlank() }
            if (words.size <= 1) return words.firstOrNull().orEmpty()

            fun normKey(token: String): String {
                val stripped = token
                    .trim { ch -> ch in PUNCTUATION_CHARS }
                    .replace('ي', 'ی')
                    .replace('ك', 'ک')
                    .replace("\u200c", "")
                    .lowercase()
                return stripped
            }

            // Pass 1: Collapse consecutive repeated phrases (length 6 down to 2 words)
            val phraseDeduped = words.toMutableList()
            for (n in minOf(6, phraseDeduped.size / 2) downTo 2) {
                var idx = 0
                while (idx + 2 * n <= phraseDeduped.size) {
                    var match = true
                    for (k in 0 until n) {
                        val a = normKey(phraseDeduped[idx + k])
                        val b = normKey(phraseDeduped[idx + n + k])
                        if (a.isEmpty() || a != b) {
                            match = false
                            break
                        }
                    }
                    if (match) {
                        repeat(n) { phraseDeduped.removeAt(idx + n) }
                    } else {
                        idx++
                    }
                }
            }

            // Pass 2: Collapse consecutive identical single words
            val out = ArrayList<String>(phraseDeduped.size)
            var runKey = ""
            var runCount = 0
            for (word in phraseDeduped) {
                val key = normKey(word)
                if (key.isEmpty()) {
                    continue
                }
                if (key == runKey) {
                    runCount++
                    // Drop 2+ repeats for words of length >= 3, and 3+ repeats for short particles
                    if (runCount >= 2 && (key.length >= 3 || runCount >= 3)) {
                        continue
                    }
                } else {
                    runKey = key
                    runCount = 1
                }
                out.add(word)
            }

            return out.joinToString(" ").trim()
        }

        private val SPECIAL_TOKEN_REGEX = Regex("<(?:blk|unk|sos/eos|s|/s|pad|empty\\d+)>")
        private val WHITESPACE_REGEX = Regex("\\s+")
        private const val PUNCTUATION_CHARS = ".,،؟?!:؛;…\"'«»()[]{}-—"

        private val cacheLock = Any()
        private val compatCache = ConcurrentHashMap<String, CompatibilityResult>()

        @Volatile
        private var cachedModelId: String? = null

        @Volatile
        private var cachedRecognizer: OfflineRecognizer? = null

        @Volatile
        private var guardReconciled = false

        private fun hasValidNativePtr(recognizer: OfflineRecognizer): Boolean {
            return runCatching {
                val field = recognizer.javaClass.getDeclaredField("ptr")
                field.isAccessible = true
                field.getLong(recognizer) != 0L
            }.getOrDefault(true)
        }

        private fun computeModelFingerprint(modelId: String, dir: File): String? {
            val files = resolveTransducerFiles(dir) ?: return null
            return "$GUARD_SCHEMA_VERSION|$modelId|${files.encoder.name}:${files.encoder.length()}|" +
                "${files.decoder.name}:${files.decoder.length()}|" +
                "${files.joiner.name}:${files.joiner.length()}|" +
                "${files.tokens.length()}"
        }

        private fun reconcilePendingCrashGuard(context: Context) {
            if (guardReconciled) return
            synchronized(cacheLock) {
                if (guardReconciled) return
                val prefs = context.getSharedPreferences(PREFS_GUARD, Context.MODE_PRIVATE)
                val wasInProgress = prefs.getBoolean(KEY_ATTEMPT_IN_PROGRESS, false)
                val lastFp = prefs.getString(KEY_ATTEMPT_FINGERPRINT, null)
                val lastPhase = prefs.getString(KEY_ATTEMPT_PHASE, null)
                if (wasInProgress && !lastFp.isNullOrBlank()) {
                    Log.w(TAG, "Detected prior native crash during TinyASR $lastPhase; quarantining $lastFp")
                    val existing = prefs.getStringSet(KEY_QUARANTINED, emptySet())?.toMutableSet()
                        ?: mutableSetOf()
                    existing.add(lastFp)
                    prefs.edit()
                        .putBoolean(KEY_ATTEMPT_IN_PROGRESS, false)
                        .remove(KEY_ATTEMPT_FINGERPRINT)
                        .remove(KEY_ATTEMPT_PHASE)
                        .putStringSet(KEY_QUARANTINED, existing)
                        .commit()
                }
                guardReconciled = true
            }
        }

        @SuppressLint("ApplySharedPref")
        private fun markAttemptInProgress(context: Context, fingerprint: String, phase: String) {
            context.getSharedPreferences(PREFS_GUARD, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ATTEMPT_IN_PROGRESS, true)
                .putString(KEY_ATTEMPT_FINGERPRINT, fingerprint)
                .putString(KEY_ATTEMPT_PHASE, phase)
                .commit()
        }

        @SuppressLint("ApplySharedPref")
        private fun clearAttemptInProgress(context: Context) {
            context.getSharedPreferences(PREFS_GUARD, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ATTEMPT_IN_PROGRESS, false)
                .remove(KEY_ATTEMPT_FINGERPRINT)
                .remove(KEY_ATTEMPT_PHASE)
                .commit()
        }

        private fun getQuarantinedFingerprints(context: Context): Set<String> {
            return context.getSharedPreferences(PREFS_GUARD, Context.MODE_PRIVATE)
                .getStringSet(KEY_QUARANTINED, emptySet())
                .orEmpty()
        }

        fun clearCrashQuarantine(context: Context, modelId: String) {
            synchronized(cacheLock) {
                val prefs = context.applicationContext.getSharedPreferences(PREFS_GUARD, Context.MODE_PRIVATE)
                val existing = prefs.getStringSet(KEY_QUARANTINED, emptySet())?.toMutableSet()
                    ?: mutableSetOf()
                val removed = existing.removeAll { it.contains("|$modelId|") }
                if (removed) {
                    prefs.edit().putStringSet(KEY_QUARANTINED, existing).apply()
                }
                compatCache.keys.removeAll { it.startsWith("$modelId|") }
            }
        }

        fun resolveTransducerFiles(dir: File): TransducerFiles? {
            if (!dir.isDirectory) return null
            val allFiles = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".part") }.orEmpty()
            fun pickEncoder(): File? {
                val matches = allFiles.filter {
                    val n = it.name.lowercase()
                    n.startsWith("encoder") && n.endsWith(".onnx")
                }
                return matches.firstOrNull {
                    val n = it.name.lowercase()
                    n.contains("int8") || n.contains(".i8.")
                } ?: matches.firstOrNull()
            }
            fun pickSmallOnnx(prefix: String): File? {
                val matches = allFiles.filter {
                    val n = it.name.lowercase()
                    n.startsWith(prefix) && n.endsWith(".onnx")
                }
                // Prefer FP32 decoder/joiner when available: avoids quantized Gather on -1 padding
                // and ORT 1.17.1 DynamicQuantizeLinear quirks while keeping minimal memory footprint.
                return matches.firstOrNull {
                    val n = it.name.lowercase()
                    !n.contains("int8") && !n.contains(".i8.") && !n.contains("int4")
                } ?: matches.firstOrNull()
            }
            val encoder = pickEncoder() ?: return null
            val decoder = pickSmallOnnx("decoder") ?: return null
            val joiner = pickSmallOnnx("joiner") ?: return null
            val tokens = allFiles.firstOrNull { it.name.equals("tokens.txt", ignoreCase = true) }
                ?: allFiles.firstOrNull {
                    val n = it.name.lowercase()
                    n.startsWith("tokens") && n.endsWith(".txt")
                }
                ?: return null
            return TransducerFiles(encoder, decoder, joiner, tokens)
        }

        fun looksLikeTinyAsrModelDir(dir: File): Boolean = resolveTransducerFiles(dir) != null

        /**
         * Validates that an ONNX transducer bundle carries the metadata properties required by
         * sherpa-onnx C++ BEFORE creating a native OfflineRecognizer, preventing uncatchable
         * SIGABRT / exit(-1) crashes on unofficial raw ONNX exports.
         * Results are cached by file path, size, and mtime so UI-thread checks are instant.
         */
        fun checkSherpaCompatibility(modelId: String, dir: File): CompatibilityResult {
            val files = resolveTransducerFiles(dir)
                ?: return CompatibilityResult(false, reason = "Missing encoder/decoder/joiner/tokens files")

            if (files.encoder.length() < 1024L ||
                files.decoder.length() < 1024L ||
                files.joiner.length() < 1024L ||
                files.tokens.length() < 16L
            ) {
                return CompatibilityResult(false, reason = "One or more model files are empty or truncated")
            }

            val cacheKey = "$modelId|${dir.absolutePath}|${files.encoder.name}:${files.encoder.length()}:${files.encoder.lastModified()}|" +
                "${files.decoder.name}:${files.decoder.length()}:${files.decoder.lastModified()}|" +
                "${files.joiner.name}:${files.joiner.length()}:${files.joiner.lastModified()}|" +
                "${files.tokens.length()}:${files.tokens.lastModified()}"
            compatCache[cacheKey]?.let { return it }

            val result = computeCompatibility(modelId, files)
            compatCache[cacheKey] = result
            return result
        }

        private fun computeCompatibility(modelId: String, files: TransducerFiles): CompatibilityResult {
            val encoderMeta = OnnxMetadataInspector.readMetadataProps(files.encoder)
            val decoderMeta = OnnxMetadataInspector.readMetadataProps(files.decoder)

            if (encoderMeta == null || decoderMeta == null) {
                return CompatibilityResult(false, reason = "Failed to parse ONNX header metadata")
            }

            val preferredType = VoiceModelCatalog.findById(modelId)?.modelType.orEmpty().trim().lowercase()
            val declaredModelType = encoderMeta["model_type"].orEmpty().trim().lowercase()

            // Reject non-transducer model types immediately
            if (declaredModelType.isNotEmpty() &&
                (declaredModelType.contains("whisper") ||
                    declaredModelType.contains("sense_voice") ||
                    declaredModelType.contains("paraformer") ||
                    declaredModelType.contains("ctc"))
            ) {
                return CompatibilityResult(
                    false,
                    reason = "Unsupported non-transducer model_type=$declaredModelType"
                )
            }

            val isNemo = preferredType == "nemo_transducer" || declaredModelType.contains("nemo")
            if (isNemo) {
                val hasNemoMeta = encoderMeta.containsKey("vocab_size") &&
                    (encoderMeta.containsKey("subsampling_factor") ||
                        encoderMeta.containsKey("pred_rnn_layers") ||
                        encoderMeta.containsKey("model_type"))
                if (!hasNemoMeta) {
                    return CompatibilityResult(
                        false,
                        reason = "Missing NeMo transducer metadata in encoder (${encoderMeta.keys.joinToString()})"
                    )
                }
                return CompatibilityResult(compatible = true, resolvedModelType = "nemo_transducer")
            }

            // Standard sherpa-onnx transducer (zipformer/conformer/lstm/transducer) requires
            // context_size and vocab_size in decoder metadata.
            val hasContextSize = decoderMeta["context_size"]?.toIntOrNull()?.let { it > 0 } == true
            val hasVocabSize = (decoderMeta["vocab_size"]?.toIntOrNull()?.let { it > 0 } == true) ||
                (encoderMeta["vocab_size"]?.toIntOrNull()?.let { it > 0 } == true)

            if (!hasContextSize || !hasVocabSize) {
                return CompatibilityResult(
                    false,
                    reason = "ONNX lacks sherpa-onnx metadata (encoderKeys=${encoderMeta.keys}, decoderKeys=${decoderMeta.keys})"
                )
            }

            // IMPORTANT: Always return "transducer" (NEVER "zipformer2"/"zipformer"/"conformer")!
            // sherpa-onnx v1.12.28 offline-recognizer-impl.cc only accepts "transducer" or
            // "nemo_transducer" and falls back to loading the 67 MB encoder TWICE if given "zipformer2".
            return CompatibilityResult(compatible = true, resolvedModelType = "transducer")
        }

        fun evictModel(modelId: String) {
            synchronized(cacheLock) {
                if (cachedModelId == modelId) {
                    runCatching { cachedRecognizer?.release() }
                    cachedRecognizer = null
                    cachedModelId = null
                }
            }
        }
    }
}

/**
 * Zero-dependency streaming protobuf parser that extracts `ModelProto.metadata_props` (field 14)
 * from an `.onnx` file using O(1) FileChannel seeking to jump past the huge `graph` field (7)
 * without reading model weights from disk or allocating memory.
 */
private object OnnxMetadataInspector {
    private const val WIRE_VARINT = 0
    private const val WIRE_64BIT = 1
    private const val WIRE_LENGTH_DELIMITED = 2
    private const val WIRE_32BIT = 5
    private const val FIELD_METADATA_PROPS = 14
    private const val MAX_ENTRY_BYTES = 16 * 1024
    private const val MAX_METADATA_ENTRIES = 256

    fun readMetadataProps(file: File): Map<String, String>? {
        return runCatching {
            val props = LinkedHashMap<String, String>()
            RandomAccessFile(file, "r").use { raf ->
                val channel = raf.channel
                val fileSize = channel.size()
                while (props.size < MAX_METADATA_ENTRIES && channel.position() < fileSize) {
                    val tag = readVarintFromRaf(raf) ?: break
                    val fieldNumber = (tag ushr 3).toInt()
                    val wireType = (tag and 0x07L).toInt()
                    if (fieldNumber <= 0) break

                    when (wireType) {
                        WIRE_VARINT -> readVarintFromRaf(raf) ?: break
                        WIRE_64BIT -> seekRelative(raf, 8L, fileSize)
                        WIRE_32BIT -> seekRelative(raf, 4L, fileSize)
                        WIRE_LENGTH_DELIMITED -> {
                            val length = readVarintFromRaf(raf) ?: break
                            if (length < 0L) return null
                            if (fieldNumber == FIELD_METADATA_PROPS && length <= MAX_ENTRY_BYTES) {
                                val bytes = ByteArray(length.toInt())
                                raf.readFully(bytes)
                                parseStringStringEntry(bytes)?.let { (k, v) ->
                                    props[k] = v
                                }
                            } else {
                                // O(1) instant seek past huge fields like `graph` (field 7)
                                seekRelative(raf, length, fileSize)
                            }
                        }
                        else -> break
                    }
                }
            }
            props
        }.getOrNull()
    }

    private fun seekRelative(raf: RandomAccessFile, delta: Long, fileSize: Long) {
        val next = (raf.filePointer + delta).coerceAtMost(fileSize)
        raf.seek(next)
    }

    private fun readVarintFromRaf(raf: RandomAccessFile): Long? {
        var result = 0L
        var shift = 0
        while (shift < 64) {
            val b = raf.read()
            if (b == -1) return if (shift == 0) null else throw EOFException()
            result = result or ((b.toLong() and 0x7FL) shl shift)
            if ((b and 0x80) == 0) return result
            shift += 7
        }
        return null
    }

    private fun parseStringStringEntry(bytes: ByteArray): Pair<String, String>? {
        var idx = 0
        var key: String? = null
        var value = ""
        while (idx < bytes.size) {
            val (tag, nextIdx) = readVarintFromArray(bytes, idx) ?: return null
            idx = nextIdx
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when (wireType) {
                WIRE_LENGTH_DELIMITED -> {
                    val (lenLong, dataIdx) = readVarintFromArray(bytes, idx) ?: return null
                    val len = lenLong.toInt()
                    if (len < 0 || dataIdx + len > bytes.size) return null
                    val str = String(bytes, dataIdx, len, Charsets.UTF_8)
                    if (fieldNumber == 1) key = str
                    else if (fieldNumber == 2) value = str
                    idx = dataIdx + len
                }
                WIRE_VARINT -> {
                    val (_, after) = readVarintFromArray(bytes, idx) ?: return null
                    idx = after
                }
                WIRE_64BIT -> idx += 8
                WIRE_32BIT -> idx += 4
                else -> return null
            }
        }
        return key?.takeIf { it.isNotBlank() }?.let { it to value }
    }

    private fun readVarintFromArray(bytes: ByteArray, start: Int): Pair<Long, Int>? {
        var result = 0L
        var shift = 0
        var idx = start
        while (shift < 64 && idx < bytes.size) {
            val b = bytes[idx++].toInt() and 0xFF
            result = result or ((b.toLong() and 0x7FL) shl shift)
            if ((b and 0x80) == 0) return result to idx
            shift += 7
        }
        return null
    }
}
