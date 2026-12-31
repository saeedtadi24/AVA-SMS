package com.example.voice

import android.annotation.SuppressLint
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
import java.io.BufferedInputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.sqrt

/**
 * Offline speech-to-text engine running Telegram's open-source TinyASR transducer ONNX models
 * directly on device using the bundled sherpa-onnx runtime (16kHz mono PCM-16 capture).
 *
 * Includes a pure-Kotlin ONNX protobuf metadata pre-flight validator so incompatible exports
 * missing mandatory sherpa-onnx metadata NEVER invoke native OfflineRecognizer (which would
 * terminate the process with SIGABRT / exit(-1)).
 */
class TinyAsrOfflineRecognizer(
    private val onLoading: () -> Unit,
    private val onReady: () -> Unit,
    private val onRmsChanged: (Float) -> Unit,
    private val onPartialResult: (String) -> Unit,
    private val onFinalResult: (String) -> Unit,
    private val onError: (String) -> Unit
) {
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

    fun preload(modelId: String, modelDir: File) {
        if (isReleased.get() || isModelLoaded(modelId)) return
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
                    val code = if (msg.startsWith(ERROR_MODEL_INCOMPATIBLE)) {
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

            val floatArray = if (pcmLength == pcmBuffer.size) {
                pcmBuffer
            } else {
                pcmBuffer.copyOf(pcmLength)
            }
            // Keep PCM-16 snapshot for zero-repeat failover to Vosk if Sherpa-ONNX fails at decode time
            lastCapturedPcm = ShortArray(floatArray.size) { idx ->
                (floatArray[idx] * 32767f).toInt().coerceIn(-32768, 32767).toShort()
            }

            try {
                val stream = recognizer.createStream()
                try {
                    stream.acceptWaveform(floatArray, sampleRate)
                    recognizer.decode(stream)
                    val text = recognizer.getResult(stream).text.trim()
                    lastCapturedPcm = null
                    if (isSessionActive(sessionId)) {
                        postMain(sessionId) {
                            if (text.isNotEmpty()) {
                                onPartialResult(text)
                            }
                            onFinalResult(text)
                        }
                    }
                } finally {
                    runCatching { stream.release() }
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

    private fun getOrCreateRecognizer(modelId: String, modelDir: File): OfflineRecognizer {
        synchronized(cacheLock) {
            if (cachedModelId == modelId && cachedRecognizer != null) {
                return cachedRecognizer!!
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
            val resolvedType = compat.resolvedModelType
            val modelConfig = OfflineModelConfig(
                transducer = transducerConfig,
                tokens = files.tokens.absolutePath,
                numThreads = Runtime.getRuntime().availableProcessors().coerceIn(1, 2),
                debug = false,
                provider = "cpu",
                modelType = resolvedType
            )
            val featConfig = FeatureConfig(
                sampleRate = SAMPLE_RATE,
                featureDim = 80
            )
            val config = OfflineRecognizerConfig(
                featConfig = featConfig,
                modelConfig = modelConfig
            )
            val finalRecognizer = OfflineRecognizer(config = config)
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
        private const val CHUNK_SAMPLES = 512 // ~32ms chunks for responsive stop/cancel without cross-thread stop()
        private const val MAX_RECORD_SECONDS = 60
        const val ERROR_MODEL_INCOMPATIBLE = "MODEL_INCOMPATIBLE"

        private val cacheLock = Any()

        @Volatile
        private var cachedModelId: String? = null

        @Volatile
        private var cachedRecognizer: OfflineRecognizer? = null

        fun resolveTransducerFiles(dir: File): TransducerFiles? {
            if (!dir.isDirectory) return null
            val allFiles = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".part") }.orEmpty()
            fun pickOnnx(prefix: String): File? {
                val matches = allFiles.filter {
                    val n = it.name.lowercase()
                    n.startsWith(prefix) && n.endsWith(".onnx")
                }
                return matches.firstOrNull {
                    val n = it.name.lowercase()
                    n.contains("int8") || n.contains(".i8.")
                } ?: matches.firstOrNull()
            }
            val encoder = pickOnnx("encoder") ?: return null
            val decoder = pickOnnx("decoder") ?: return null
            val joiner = pickOnnx("joiner") ?: return null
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

            val encoderMeta = OnnxMetadataInspector.readMetadataProps(files.encoder)
            val decoderMeta = OnnxMetadataInspector.readMetadataProps(files.decoder)

            if (encoderMeta == null || decoderMeta == null) {
                return CompatibilityResult(false, reason = "Failed to parse ONNX header metadata")
            }

            val preferredType = VoiceModelCatalog.findById(modelId)?.modelType.orEmpty().trim()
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
            // context_size and vocab_size in decoder metadata (or valid model_type + metadata)
            val hasContextSize = decoderMeta["context_size"]?.toIntOrNull()?.let { it > 0 } == true
            val hasVocabSize = (decoderMeta["vocab_size"]?.toIntOrNull()?.let { it > 0 } == true) ||
                (encoderMeta["vocab_size"]?.toIntOrNull()?.let { it > 0 } == true)

            if (!hasContextSize || !hasVocabSize) {
                return CompatibilityResult(
                    false,
                    reason = "ONNX lacks sherpa-onnx metadata (encoderKeys=${encoderMeta.keys}, decoderKeys=${decoderMeta.keys})"
                )
            }

            val resolvedType = declaredModelType.takeIf {
                it in setOf("transducer", "zipformer", "zipformer2", "conformer", "lstm")
            } ?: preferredType

            return CompatibilityResult(compatible = true, resolvedModelType = resolvedType)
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
 * from an `.onnx` file without loading the model weights (`graph`, field 7) into memory.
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
            BufferedInputStream(FileInputStream(file), 8192).use { input ->
                while (props.size < MAX_METADATA_ENTRIES) {
                    val tag = readVarintOrNull(input) ?: break
                    val fieldNumber = (tag ushr 3).toInt()
                    val wireType = (tag and 0x07L).toInt()
                    if (fieldNumber <= 0) break

                    when (wireType) {
                        WIRE_VARINT -> readVarintOrNull(input) ?: break
                        WIRE_64BIT -> skipFully(input, 8L)
                        WIRE_32BIT -> skipFully(input, 4L)
                        WIRE_LENGTH_DELIMITED -> {
                            val length = readVarintOrNull(input) ?: break
                            if (length < 0L) return null
                            if (fieldNumber == FIELD_METADATA_PROPS && length <= MAX_ENTRY_BYTES) {
                                val bytes = readExactBytes(input, length.toInt()) ?: break
                                parseStringStringEntry(bytes)?.let { (k, v) ->
                                    props[k] = v
                                }
                            } else {
                                // Skip huge fields like `graph` (field 7) without allocating memory
                                skipFully(input, length)
                            }
                        }
                        else -> break
                    }
                }
            }
            props
        }.getOrNull()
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

    private fun readVarintOrNull(input: InputStream): Long? {
        var result = 0L
        var shift = 0
        while (shift < 64) {
            val b = input.read()
            if (b == -1) return if (shift == 0) null else throw EOFException()
            result = result or ((b.toLong() and 0x7FL) shl shift)
            if ((b and 0x80) == 0) return result
            shift += 7
        }
        return null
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

    private fun readExactBytes(input: InputStream, count: Int): ByteArray? {
        val out = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val read = input.read(out, offset, count - offset)
            if (read <= 0) return null
            offset += read
        }
        return out
    }

    private fun skipFully(input: InputStream, totalBytes: Long) {
        var remaining = totalBytes
        val scratch = ByteArray(1024)
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val toRead = minOf(remaining, scratch.size.toLong()).toInt()
                val read = input.read(scratch, 0, toRead)
                if (read <= 0) return
                remaining -= read.toLong()
            }
        }
    }
}
