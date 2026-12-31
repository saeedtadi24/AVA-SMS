package com.example.tts

import android.content.Context
import android.util.Log
import android.util.LruCache
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Locale

data class CachedTtsChunk(
    val sampleRate: Int,
    val pcm16: ShortArray
) {
    val byteSize: Int
        get() = pcm16.size * 2 + 16
}

/**
 * Two-tier (RAM LRU + bounded disk cache) audio cache for synthesized Neural TTS chunks.
 * Stores polished PCM-16 waveforms keyed by model, persona, conversational mode, locale,
 * effective speed, and normalized text so replaying any previously read SMS skips ONNX
 * inference entirely and starts playback instantaneously (even across app restarts).
 * Pitch adjustments remain live because AudioTrack applies PlaybackParams at playback time.
 */
class TtsAudioCache(context: Context) {

    private val rootDir: File = File(context.applicationContext.cacheDir, CACHE_DIR_NAME)
    private val diskLock = Any()

    private val memoryCache = object : LruCache<String, CachedTtsChunk>(MAX_MEMORY_BYTES) {
        override fun sizeOf(key: String, value: CachedTtsChunk): Int = value.byteSize
    }

    init {
        runCatching { rootDir.mkdirs() }
    }

    fun buildKey(
        modelId: String,
        personaName: String,
        conversationalMode: Boolean,
        localeName: String,
        effectiveRate: Float,
        normalizedText: String
    ): String {
        val rateKey = String.format(Locale.US, "%.2f", effectiveRate)
        val raw = "$modelId|$personaName|$conversationalMode|$localeName|$rateKey|$normalizedText"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
        val hex = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            hex.append(HEX_CHARS[v ushr 4])
            hex.append(HEX_CHARS[v and 0x0F])
        }
        return hex.toString()
    }

    fun get(modelId: String, chunkHash: String): CachedTtsChunk? {
        val safeModel = sanitizeModelDir(modelId)
        val memKey = "$safeModel:$chunkHash"
        memoryCache.get(memKey)?.let { return it }

        val file = File(File(rootDir, safeModel), "$chunkHash.pcm")
        if (!file.isFile || file.length() <= HEADER_BYTES) return null

        return synchronized(diskLock) {
            readChunkFromDisk(file)?.also { chunk ->
                runCatching { file.setLastModified(System.currentTimeMillis()) }
                memoryCache.put(memKey, chunk)
            }
        }
    }

    fun put(modelId: String, chunkHash: String, chunk: CachedTtsChunk) {
        if (chunk.pcm16.isEmpty() || chunk.sampleRate <= 0) return
        val safeModel = sanitizeModelDir(modelId)
        val memKey = "$safeModel:$chunkHash"
        memoryCache.put(memKey, chunk)

        synchronized(diskLock) {
            runCatching {
                val modelDir = File(rootDir, safeModel)
                if (!modelDir.exists()) modelDir.mkdirs()
                val target = File(modelDir, "$chunkHash.pcm")
                val tmp = File(modelDir, "$chunkHash.pcm.tmp")
                writeChunkToDisk(tmp, chunk)
                if (target.exists()) target.delete()
                if (!tmp.renameTo(target)) {
                    tmp.delete()
                } else {
                    trimDiskCacheIfNeeded()
                }
            }.onFailure { e ->
                Log.w(TAG, "Failed to persist TTS cache chunk: ${e.message}")
            }
        }
    }

    fun evictModel(modelId: String) {
        val safeModel = sanitizeModelDir(modelId)
        val prefix = "$safeModel:"
        val snapshot = memoryCache.snapshot()
        for (key in snapshot.keys) {
            if (key.startsWith(prefix)) {
                memoryCache.remove(key)
            }
        }
        synchronized(diskLock) {
            runCatching {
                File(rootDir, safeModel).deleteRecursively()
            }
        }
    }

    fun clearAll() {
        memoryCache.evictAll()
        synchronized(diskLock) {
            runCatching {
                rootDir.listFiles()?.forEach { it.deleteRecursively() }
            }
        }
    }

    private fun readChunkFromDisk(file: File): CachedTtsChunk? {
        return try {
            val fileLen = file.length()
            if (fileLen <= HEADER_BYTES) return null
            DataInputStream(BufferedInputStream(FileInputStream(file), 8192)).use { input ->
                val magic = input.readInt()
                if (magic != FILE_MAGIC) return null
                val sampleRate = input.readInt()
                val sampleCount = input.readInt()
                val expectedBytesLong = sampleCount.toLong() * 2L
                if (sampleRate !in 8000..48000 ||
                    sampleCount <= 0 ||
                    sampleCount > MAX_SAMPLES_PER_CHUNK ||
                    expectedBytesLong != fileLen - HEADER_BYTES
                ) {
                    return null
                }
                val rawBytes = ByteArray(expectedBytesLong.toInt())
                input.readFully(rawBytes)
                val shortBuf = ByteBuffer.wrap(rawBytes)
                    .order(ByteOrder.LITTLE_ENDIAN)
                    .asShortBuffer()
                val pcm = ShortArray(sampleCount)
                shortBuf.get(pcm)
                CachedTtsChunk(sampleRate = sampleRate, pcm16 = pcm)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Corrupt or unreadable TTS cache entry ${file.name}: ${t.message}")
            runCatching { file.delete() }
            null
        }
    }

    private fun writeChunkToDisk(file: File, chunk: CachedTtsChunk) {
        val sampleCount = chunk.pcm16.size
        val byteBuf = ByteBuffer.allocate(sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
        byteBuf.asShortBuffer().put(chunk.pcm16)
        DataOutputStream(BufferedOutputStream(FileOutputStream(file), 8192)).use { out ->
            out.writeInt(FILE_MAGIC)
            out.writeInt(chunk.sampleRate)
            out.writeInt(sampleCount)
            out.write(byteBuf.array())
            out.flush()
        }
    }

    private fun trimDiskCacheIfNeeded() {
        val files = rootDir.walkTopDown()
            .filter { it.isFile && it.name.endsWith(".pcm") }
            .toList()
        var totalBytes = files.sumOf { it.length() }
        if (totalBytes <= MAX_DISK_BYTES) return

        val oldestFirst = files.sortedBy { it.lastModified() }
        for (f in oldestFirst) {
            if (totalBytes <= TARGET_DISK_BYTES) break
            val len = f.length()
            if (f.delete()) {
                totalBytes -= len
            }
        }
    }

    private fun sanitizeModelDir(modelId: String): String =
        modelId.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "default" }

    companion object {
        private const val TAG = "TtsAudioCache"
        private const val CACHE_DIR_NAME = "tts_audio_cache"
        private const val FILE_MAGIC = 0x41564154 // "AVAT"
        private const val HEADER_BYTES = 12L
        private const val MAX_MEMORY_BYTES = 12 * 1024 * 1024 // 12 MB
        private const val MAX_DISK_BYTES = 25L * 1024L * 1024L // 25 MB
        private const val TARGET_DISK_BYTES = 18L * 1024L * 1024L // 18 MB
        private const val MAX_SAMPLES_PER_CHUNK = 2_400_000 // ~50s @ 48kHz
        private const val HEX_CHARS = "0123456789abcdef"
    }
}
