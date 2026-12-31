package com.example.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

/**
 * Offline speech-to-text engine running Telegram's open-source TinyASR transducer ONNX models
 * directly on device using the bundled sherpa-onnx runtime (16kHz mono PCM-16 capture).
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
    private val executor = Executors.newSingleThreadExecutor()

    private val isRecording = AtomicBoolean(false)
    private val isCancelled = AtomicBoolean(false)

    @Volatile
    private var activeRecord: AudioRecord? = null

    fun isModelLoaded(modelId: String): Boolean {
        return synchronized(cacheLock) { cachedModelId == modelId && cachedRecognizer != null }
    }

    fun preload(modelId: String, modelDir: File) {
        if (isModelLoaded(modelId)) return
        executor.execute {
            runCatching { getOrCreateRecognizer(modelId, modelDir) }
        }
    }

    @SuppressLint("MissingPermission")
    fun start(modelId: String, modelDir: File) {
        isCancelled.set(false)
        isRecording.set(true)

        val alreadyWarm = isModelLoaded(modelId)
        if (!alreadyWarm) {
            mainHandler.post(onLoading)
        }

        executor.execute {
            val recognizer = try {
                getOrCreateRecognizer(modelId, modelDir)
            } catch (oom: OutOfMemoryError) {
                isRecording.set(false)
                if (!isCancelled.get()) {
                    mainHandler.post { onError("OOM: ${oom.message}") }
                }
                return@execute
            } catch (t: Throwable) {
                isRecording.set(false)
                if (!isCancelled.get()) {
                    mainHandler.post { onError("MODEL_LOAD_FAILED: ${t.message}") }
                }
                return@execute
            }

            if (isCancelled.get() || !isRecording.get()) {
                isRecording.set(false)
                return@execute
            }

            val sampleRate = SAMPLE_RATE
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val bufferSize = maxOf(minBuf * 2, sampleRate / 2 * 2)
            val recorder = try {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
            } catch (t: Throwable) {
                isRecording.set(false)
                if (!isCancelled.get()) {
                    mainHandler.post { onError(t.message ?: "AudioRecord init failed") }
                }
                return@execute
            }

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { recorder.release() }
                isRecording.set(false)
                if (!isCancelled.get()) {
                    mainHandler.post { onError("AudioRecord not initialized") }
                }
                return@execute
            }

            activeRecord = recorder
            val samplesOut = ArrayList<Float>(sampleRate * 10)
            val chunk = ShortArray(CHUNK_SAMPLES)
            var lastRmsPostMs = 0L

            try {
                recorder.startRecording()
                mainHandler.post(onReady)

                while (isRecording.get() && !isCancelled.get()) {
                    val read = recorder.read(chunk, 0, chunk.size)
                    if (read > 0) {
                        var sumSq = 0.0
                        for (i in 0 until read) {
                            val norm = chunk[i] / 32768f
                            samplesOut.add(norm)
                            sumSq += norm * norm
                        }
                        val now = System.currentTimeMillis()
                        if (now - lastRmsPostMs >= 65L) {
                            lastRmsPostMs = now
                            val rms = sqrt(sumSq / read).toFloat()
                            val normalized = (rms * 5.2f).coerceIn(0f, 1f)
                            mainHandler.post { onRmsChanged(normalized) }
                        }
                    } else if (read < 0) {
                        break
                    }

                    // Safety cap: 60 seconds max per dictation clip
                    if (samplesOut.size >= sampleRate * 60) {
                        isRecording.set(false)
                    }
                }
            } catch (t: Throwable) {
                if (!isCancelled.get()) {
                    mainHandler.post { onError(t.message ?: "Recording failed") }
                }
                return@execute
            } finally {
                runCatching {
                    recorder.stop()
                    recorder.release()
                }
                if (activeRecord === recorder) {
                    activeRecord = null
                }
            }

            if (isCancelled.get()) return@execute

            if (samplesOut.size < sampleRate / 4) {
                mainHandler.post { onFinalResult("") }
                return@execute
            }

            try {
                val floatArray = FloatArray(samplesOut.size)
                for (i in samplesOut.indices) {
                    floatArray[i] = samplesOut[i]
                }
                val stream = recognizer.createStream()
                try {
                    stream.acceptWaveform(floatArray, sampleRate)
                    recognizer.decode(stream)
                    val text = recognizer.getResult(stream).text.trim()
                    if (!isCancelled.get()) {
                        mainHandler.post {
                            if (text.isNotEmpty()) {
                                onPartialResult(text)
                            }
                            onFinalResult(text)
                        }
                    }
                } finally {
                    stream.release()
                }
            } catch (t: Throwable) {
                if (!isCancelled.get()) {
                    mainHandler.post { onError(t.message ?: "TinyASR decode failed") }
                }
            }
        }
    }

    fun stopAndFinalize() {
        isRecording.set(false)
        runCatching { activeRecord?.stop() }
    }

    fun cancel() {
        isCancelled.set(true)
        isRecording.set(false)
        runCatching { activeRecord?.stop() }
    }

    fun release() {
        cancel()
        executor.shutdownNow()
    }

    private fun getOrCreateRecognizer(modelId: String, modelDir: File): OfflineRecognizer {
        synchronized(cacheLock) {
            if (cachedModelId == modelId && cachedRecognizer != null) {
                return cachedRecognizer!!
            }
            cachedRecognizer?.release()
            cachedRecognizer = null
            cachedModelId = null

            val files = resolveTransducerFiles(modelDir)
                ?: throw IllegalStateException("Missing encoder/decoder/joiner/tokens files in $modelDir")

            val transducerConfig = OfflineTransducerModelConfig(
                encoder = files.encoder.absolutePath,
                decoder = files.decoder.absolutePath,
                joiner = files.joiner.absolutePath
            )
            val preferredModelType = VoiceModelCatalog.findById(modelId)?.modelType.orEmpty()
            val candidateTypes = buildList {
                add(preferredModelType)
                if (preferredModelType.isNotEmpty()) {
                    add("")
                } else {
                    add("nemo_transducer")
                }
            }.distinct()

            var lastError: Throwable? = null
            var created: OfflineRecognizer? = null
            for (modelType in candidateTypes) {
                try {
                    val modelConfig = OfflineModelConfig(
                        transducer = transducerConfig,
                        tokens = files.tokens.absolutePath,
                        numThreads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4),
                        debug = false,
                        provider = "cpu",
                        modelType = modelType
                    )
                    val featConfig = FeatureConfig(
                        sampleRate = SAMPLE_RATE,
                        featureDim = 80
                    )
                    val config = OfflineRecognizerConfig(
                        featConfig = featConfig,
                        modelConfig = modelConfig
                    )
                    created = OfflineRecognizer(config = config)
                    break
                } catch (t: Throwable) {
                    lastError = t
                }
            }
            val finalRecognizer = created ?: throw (lastError
                ?: IllegalStateException("Failed to initialize OfflineRecognizer for $modelId"))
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

    companion object {
        private const val SAMPLE_RATE = 16000
        private const val CHUNK_SAMPLES = 1024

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
