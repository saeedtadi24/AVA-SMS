package com.example.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

/**
 * Pure offline speech-to-text recognizer backed by official Vosk Kaldi native engine
 * and Android AudioRecord (16 kHz mono 16-bit PCM). Caches the loaded Model instance
 * so repeated hold-to-talk utterances begin instantaneously with zero internet usage.
 */
class VoskOfflineRecognizer(
    private val onLoading: () -> Unit = {},
    private val onReady: () -> Unit,
    private val onRmsChanged: (Float) -> Unit,
    private val onPartialResult: (String) -> Unit,
    private val onFinalResult: (String) -> Unit,
    private val onError: (String) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var recordingJob: Job? = null
    private val keepRecording = AtomicBoolean(false)
    private val isCancelled = AtomicBoolean(false)

    fun isModelLoaded(modelId: String): Boolean = Companion.isModelLoaded(modelId)

    /**
     * Warms up a downloaded Vosk model on a background IO thread so holding the microphone
     * begins recording almost immediately without blocking on model initialization.
     */
    fun preload(modelId: String, modelDir: File) {
        if (Companion.isModelLoaded(modelId)) return
        scope.launch {
            runCatching {
                loadOrReuseModel(modelId, modelDir)
            }.onFailure { err ->
                if (err is OutOfMemoryError) {
                    clearSharedCache()
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun start(modelId: String, modelDir: File) {
        cancel()
        isCancelled.set(false)
        keepRecording.set(true)

        recordingJob = scope.launch {
            var audioRecord: AudioRecord? = null
            var recognizer: Recognizer? = null

            try {
                val needsLoad = !Companion.isModelLoaded(modelId)
                if (needsLoad) {
                    mainHandler.post { if (!isCancelled.get()) onLoading() }
                }
                val model = loadOrReuseModel(modelId, modelDir)
                if (!keepRecording.get() || isCancelled.get() || !isActive) return@launch

                recognizer = Recognizer(model, SAMPLE_RATE_HZ.toFloat())

                val minBufferBytes = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBufferBytes <= 0) {
                    postError("AudioRecord initialization failed")
                    return@launch
                }

                val bufferSize = maxOf(minBufferBytes * 2, READ_CHUNK_BYTES * 2)
                audioRecord = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )

                if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
                    postError("Microphone recorder not initialized")
                    return@launch
                }

                audioRecord.startRecording()
                mainHandler.post { if (!isCancelled.get()) onReady() }

                val shortBuffer = ShortArray(READ_CHUNK_SAMPLES)
                val accumulatedSegments = StringBuilder()
                var lastPartial = ""

                while (keepRecording.get() && !isCancelled.get() && isActive) {
                    val samplesRead = audioRecord.read(shortBuffer, 0, shortBuffer.size)
                    if (samplesRead < 0) break
                    if (samplesRead == 0) continue

                    // Calculate normalized RMS amplitude (0f..1f) for waveform bars
                    var sumSquares = 0.0
                    for (i in 0 until samplesRead) {
                        val v = shortBuffer[i].toDouble()
                        sumSquares += v * v
                    }
                    val rms = sqrt(sumSquares / samplesRead)
                    val normalized = ((rms - 220.0) / 3600.0).toFloat().coerceIn(0f, 1f)
                    mainHandler.post {
                        if (keepRecording.get() && !isCancelled.get()) {
                            onRmsChanged(normalized)
                        }
                    }

                    val isSegmentFinal = recognizer.acceptWaveForm(shortBuffer, samplesRead)
                    if (isSegmentFinal) {
                        val segmentText = extractJsonField(recognizer.result, "text")
                        if (segmentText.isNotEmpty()) {
                            if (accumulatedSegments.isNotEmpty()) accumulatedSegments.append(' ')
                            accumulatedSegments.append(segmentText)
                        }
                        lastPartial = ""
                        val combined = accumulatedSegments.toString().trim()
                        if (combined.isNotEmpty()) {
                            mainHandler.post { if (!isCancelled.get()) onPartialResult(combined) }
                        }
                    } else {
                        val partial = extractJsonField(recognizer.partialResult, "partial")
                        if (partial != lastPartial) {
                            lastPartial = partial
                            val combined = buildString {
                                if (accumulatedSegments.isNotEmpty()) {
                                    append(accumulatedSegments)
                                    if (partial.isNotEmpty()) append(' ')
                                }
                                append(partial)
                            }.trim()
                            if (combined.isNotEmpty()) {
                                mainHandler.post { if (!isCancelled.get()) onPartialResult(combined) }
                            }
                        }
                    }
                }

                runCatching { audioRecord.stop() }

                if (!isCancelled.get()) {
                    val tail = extractJsonField(recognizer.finalResult, "text")
                    val finalTranscript = buildString {
                        if (accumulatedSegments.isNotEmpty()) {
                            append(accumulatedSegments)
                            if (tail.isNotEmpty()) append(' ')
                        }
                        append(tail)
                    }.trim().ifEmpty { lastPartial.trim() }

                    mainHandler.post {
                        if (!isCancelled.get()) {
                            onFinalResult(finalTranscript)
                        }
                    }
                }
            } catch (oom: OutOfMemoryError) {
                clearSharedCache()
                if (!isCancelled.get()) {
                    postError("OOM: ${oom.message ?: "Insufficient memory to load model"}")
                }
            } catch (t: Throwable) {
                if (!isCancelled.get()) {
                    val detail = t.localizedMessage ?: t.javaClass.simpleName
                    postError("MODEL_LOAD_FAILED: $detail")
                }
            } finally {
                runCatching {
                    audioRecord?.stop()
                    audioRecord?.release()
                }
                runCatching { recognizer?.close() }
            }
        }
    }

    /**
     * Transcribes an already-captured 16kHz mono PCM-16 buffer offline (used for zero-repeat
     * automatic failover when the primary neural engine encounters a runtime error).
     */
    fun transcribePcm16(modelId: String, modelDir: File, pcmSamples: ShortArray) {
        if (pcmSamples.isEmpty()) {
            mainHandler.post { if (!isCancelled.get()) onFinalResult("") }
            return
        }
        cancel()
        isCancelled.set(false)
        keepRecording.set(false)

        recordingJob = scope.launch {
            var recognizer: Recognizer? = null
            try {
                if (!Companion.isModelLoaded(modelId)) {
                    mainHandler.post { if (!isCancelled.get()) onLoading() }
                }
                val model = loadOrReuseModel(modelId, modelDir)
                if (isCancelled.get() || !isActive) return@launch

                recognizer = Recognizer(model, SAMPLE_RATE_HZ.toFloat())
                val chunkSize = 4_096
                var offset = 0
                val segments = StringBuilder()
                while (offset < pcmSamples.size && !isCancelled.get() && isActive) {
                    val count = minOf(chunkSize, pcmSamples.size - offset)
                    val slice = pcmSamples.copyOfRange(offset, offset + count)
                    offset += count
                    if (recognizer.acceptWaveForm(slice, slice.size)) {
                        val seg = extractJsonField(recognizer.result, "text")
                        if (seg.isNotEmpty()) {
                            if (segments.isNotEmpty()) segments.append(' ')
                            segments.append(seg)
                        }
                    }
                }
                if (!isCancelled.get()) {
                    val tail = extractJsonField(recognizer.finalResult, "text")
                    val text = buildString {
                        if (segments.isNotEmpty()) {
                            append(segments)
                            if (tail.isNotEmpty()) append(' ')
                        }
                        append(tail)
                    }.trim()
                    mainHandler.post {
                        if (!isCancelled.get()) {
                            if (text.isNotEmpty()) onPartialResult(text)
                            onFinalResult(text)
                        }
                    }
                }
            } catch (oom: OutOfMemoryError) {
                clearSharedCache()
                if (!isCancelled.get()) {
                    postError("OOM: ${oom.message ?: "Insufficient memory to load model"}")
                }
            } catch (t: Throwable) {
                if (!isCancelled.get()) {
                    val detail = t.localizedMessage ?: t.javaClass.simpleName
                    postError("MODEL_LOAD_FAILED: $detail")
                }
            } finally {
                runCatching { recognizer?.close() }
            }
        }
    }

    fun stopAndFinalize() {
        keepRecording.set(false)
    }

    fun cancel() {
        isCancelled.set(true)
        keepRecording.set(false)
        recordingJob?.cancel()
        recordingJob = null
    }

    fun release() {
        cancel()
        mainHandler.removeCallbacksAndMessages(null)
        scope.cancel()
        // Intentionally keep the process-wide cached Model warm so opening the next
        // conversation starts voice dictation instantaneously without reloading from disk.
    }

    private fun extractJsonField(json: String?, key: String): String {
        if (json.isNullOrBlank()) return ""
        return runCatching {
            JSONObject(json).optString(key, "").trim()
        }.getOrDefault("")
    }

    private fun postError(message: String) {
        mainHandler.post { onError(message) }
    }

    companion object {
        private const val SAMPLE_RATE_HZ = 16_000
        private const val READ_CHUNK_SAMPLES = 2_048 // ~128 ms per read for snappy waveform & partial updates
        private const val READ_CHUNK_BYTES = READ_CHUNK_SAMPLES * 2

        private val modelLock = Any()
        @Volatile
        private var cachedModelId: String? = null
        @Volatile
        private var cachedModel: Model? = null

        fun isModelLoaded(modelId: String): Boolean {
            return cachedModel != null && cachedModelId == modelId
        }

        private fun loadOrReuseModel(modelId: String, modelDir: File): Model {
            synchronized(modelLock) {
                val existing = cachedModel
                if (existing != null && cachedModelId == modelId) {
                    return existing
                }
                runCatching { existing?.close() }
                cachedModel = null
                cachedModelId = null

                val created = try {
                    Model(modelDir.absolutePath)
                } catch (oom: OutOfMemoryError) {
                    throw oom
                } catch (t: Throwable) {
                    throw IllegalStateException("MODEL_LOAD_FAILED: ${t.localizedMessage ?: "Invalid model files"}", t)
                }
                cachedModel = created
                cachedModelId = modelId
                return created
            }
        }

        fun evictModel(modelId: String) {
            synchronized(modelLock) {
                if (cachedModelId == modelId) {
                    runCatching { cachedModel?.close() }
                    cachedModel = null
                    cachedModelId = null
                }
            }
        }

        fun clearSharedCache() {
            synchronized(modelLock) {
                runCatching { cachedModel?.close() }
                cachedModel = null
                cachedModelId = null
            }
        }
    }
}
