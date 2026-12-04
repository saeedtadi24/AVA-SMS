package com.example.tts

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.model.TtsVoiceGenderPreference
import com.example.util.VoiceLocale
import com.example.voice.ModelDownloadError
import com.example.voice.ModelInstallState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class ResolvedTtsModelFiles(
    val spec: TtsModelSpec,
    val rootDir: File,
    val onnxFile: File,
    val tokensFile: File,
    val espeakDataDir: File
)

/**
 * Downloads, safely extracts (.tar.bz2 with path-traversal protection), verifies,
 * and manages free offline Piper VITS neural TTS models inside app-private storage.
 */
class TtsModelManager private constructor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val modelsRootDir: File
        get() = File(appContext.filesDir, "tts_models").apply { mkdirs() }

    private val tempDir: File
        get() = File(modelsRootDir, "_tmp").apply { mkdirs() }

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val activeCalls = ConcurrentHashMap<String, Call>()

    private val _modelStates = MutableStateFlow<Map<String, ModelInstallState>>(emptyMap())
    val modelStates: StateFlow<Map<String, ModelInstallState>> = _modelStates.asStateFlow()

    private val _totalStorageBytes = MutableStateFlow(0L)
    val totalStorageBytes: StateFlow<Long> = _totalStorageBytes.asStateFlow()

    init {
        refreshInstalledModels()
    }

    fun refreshInstalledModels() {
        scope.launch {
            val updated = mutableMapOf<String, ModelInstallState>()
            var totalDisk = 0L

            TtsModelCatalog.models.forEach { spec ->
                val current = _modelStates.value[spec.id]
                if (current is ModelInstallState.Downloading || current is ModelInstallState.Extracting) {
                    updated[spec.id] = current
                } else {
                    val resolved = resolveInstalledModel(spec.id)
                    if (resolved != null) {
                        val size = calculateDirectorySize(File(modelsRootDir, spec.id))
                        totalDisk += size
                        updated[spec.id] = ModelInstallState.Installed(sizeOnDiskBytes = size)
                    } else {
                        updated[spec.id] = ModelInstallState.NotInstalled
                    }
                }
            }

            _modelStates.value = updated
            _totalStorageBytes.value = totalDisk
        }
    }

    fun isModelInstalled(modelId: String): Boolean = resolveInstalledModel(modelId) != null

    fun resolveInstalledModel(modelId: String): ResolvedTtsModelFiles? {
        val spec = TtsModelCatalog.findById(modelId) ?: return null
        val baseDir = File(modelsRootDir, modelId)
        val readyMarker = File(baseDir, READY_MARKER_FILE)
        if (!baseDir.isDirectory || !readyMarker.isFile) return null

        val relative = runCatching { readyMarker.readText().trim() }.getOrDefault("")
        val targetDir = if (relative.isEmpty() || relative == ".") {
            baseDir
        } else {
            File(baseDir, relative)
        }
        return locatePiperFiles(spec, targetDir)
    }

    fun findBestInstalledModelForLocale(
        locale: VoiceLocale,
        preferredModelId: String,
        preferredGender: TtsVoiceGenderPreference = TtsVoiceGenderPreference.AUTO
    ): ResolvedTtsModelFiles? {
        val desiredGender = when (preferredGender) {
            TtsVoiceGenderPreference.FEMALE -> TtsVoiceGender.FEMALE
            TtsVoiceGenderPreference.MALE -> TtsVoiceGender.MALE
            TtsVoiceGenderPreference.AUTO -> null
        }

        val preferred = TtsModelCatalog.findById(preferredModelId)
        val preferredInstalled = if (preferred != null && preferred.locale == locale) {
            resolveInstalledModel(preferred.id)
        } else {
            null
        }

        // If user explicitly chose a gender, prefer an installed model matching that gender first
        if (desiredGender != null) {
            if (preferredInstalled != null && preferredInstalled.spec.gender == desiredGender) {
                return preferredInstalled
            }
            for (candidate in TtsModelCatalog.modelsForLocale(locale)) {
                if (candidate.gender == desiredGender) {
                    resolveInstalledModel(candidate.id)?.let { return it }
                }
            }
        }

        if (preferredInstalled != null) return preferredInstalled
        for (candidate in TtsModelCatalog.modelsForLocale(locale)) {
            resolveInstalledModel(candidate.id)?.let { return it }
        }
        return null
    }

    fun downloadModel(
        spec: TtsModelSpec,
        onInstalled: (() -> Unit)? = null
    ) {
        if (activeJobs[spec.id]?.isActive == true) return

        if (!isNetworkAvailable()) {
            updateState(spec.id, ModelInstallState.Error(ModelDownloadError.NO_INTERNET))
            return
        }

        val job = scope.launch {
            val partFile = File(tempDir, "${spec.id}.tar.bz2.part")
            val targetDir = File(modelsRootDir, spec.id)

            try {
                updateState(
                    spec.id,
                    ModelInstallState.Downloading(
                        bytesRead = 0L,
                        totalBytes = spec.sizeMb * 1024L * 1024L,
                        percent = 0
                    )
                )

                val urlsToTry = listOfNotNull(spec.downloadUrl, spec.fallbackDownloadUrl)
                var downloadedOk = false

                for (url in urlsToTry) {
                    if (!isActive) throw CancellationException("Download cancelled")
                    val request = Request.Builder()
                        .url(url)
                        .header("User-Agent", "AVASMS-Android/1.0")
                        .build()

                    val call = httpClient.newCall(request)
                    activeCalls[spec.id] = call

                    val response = call.execute()
                    response.use { resp ->
                        if (!resp.isSuccessful) {
                            return@use
                        }

                        val body = resp.body ?: return@use

                        val contentLength = body.contentLength()
                        val expectedBytes = if (contentLength > 0L) {
                            contentLength
                        } else {
                            spec.sizeMb * 1024L * 1024L
                        }

                        if (partFile.exists()) partFile.delete()
                        partFile.parentFile?.mkdirs()

                        var downloaded = 0L
                        var lastEmitMs = 0L
                        val buffer = ByteArray(16 * 1024)

                        body.byteStream().use { input ->
                            FileOutputStream(partFile).use { output ->
                                while (true) {
                                    if (!isActive) throw CancellationException("Download cancelled")
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    output.write(buffer, 0, read)
                                    downloaded += read

                                    val now = System.currentTimeMillis()
                                    if (now - lastEmitMs >= 120L) {
                                        lastEmitMs = now
                                        val pct = ((downloaded * 100L) / expectedBytes.coerceAtLeast(1L))
                                            .toInt()
                                            .coerceIn(0, 99)
                                        updateState(
                                            spec.id,
                                            ModelInstallState.Downloading(
                                                bytesRead = downloaded,
                                                totalBytes = expectedBytes,
                                                percent = pct
                                            )
                                        )
                                    }
                                }
                                output.flush()
                            }
                        }
                        downloadedOk = true
                    }
                    if (downloadedOk) break
                }

                if (!downloadedOk) {
                    updateState(spec.id, ModelInstallState.Error(ModelDownloadError.HTTP_ERROR))
                    return@launch
                }

                if (!isActive) throw CancellationException("Cancelled before extraction")

                updateState(spec.id, ModelInstallState.Extracting(percent = 0))
                if (targetDir.exists()) targetDir.deleteRecursively()
                targetDir.mkdirs()

                extractTarBz2Safely(
                    archiveFile = partFile,
                    destDir = targetDir,
                    onProgress = { pct ->
                        updateState(spec.id, ModelInstallState.Extracting(percent = pct))
                    },
                    checkActive = { isActive }
                )

                val modelRoot = findNestedPiperModelDir(spec, targetDir)
                if (modelRoot == null) {
                    targetDir.deleteRecursively()
                    updateState(spec.id, ModelInstallState.Error(ModelDownloadError.EXTRACTION_ERROR))
                    return@launch
                }

                val relativePath = modelRoot.relativeTo(targetDir).path.ifBlank { "." }
                File(targetDir, READY_MARKER_FILE).writeText(relativePath)
                partFile.delete()

                val diskBytes = calculateDirectorySize(targetDir)
                updateState(spec.id, ModelInstallState.Installed(sizeOnDiskBytes = diskBytes))
                recomputeTotalStorage()
                onInstalled?.invoke()
            } catch (_: CancellationException) {
                partFile.delete()
                if (!isModelInstalled(spec.id)) {
                    targetDir.deleteRecursively()
                    updateState(spec.id, ModelInstallState.NotInstalled)
                }
            } catch (io: IOException) {
                partFile.delete()
                val err = if (io.message?.contains("ENOSPC", ignoreCase = true) == true) {
                    ModelDownloadError.STORAGE_ERROR
                } else if (!isNetworkAvailable()) {
                    ModelDownloadError.NO_INTERNET
                } else {
                    ModelDownloadError.HTTP_ERROR
                }
                updateState(spec.id, ModelInstallState.Error(err))
            } catch (_: SecurityException) {
                partFile.delete()
                targetDir.deleteRecursively()
                updateState(spec.id, ModelInstallState.Error(ModelDownloadError.EXTRACTION_ERROR))
            } catch (_: Throwable) {
                partFile.delete()
                if (!isModelInstalled(spec.id)) {
                    targetDir.deleteRecursively()
                }
                updateState(spec.id, ModelInstallState.Error(ModelDownloadError.UNKNOWN))
            } finally {
                activeCalls.remove(spec.id)
                activeJobs.remove(spec.id)
            }
        }

        activeJobs[spec.id] = job
    }

    fun cancelDownload(modelId: String) {
        activeCalls.remove(modelId)?.cancel()
        activeJobs.remove(modelId)?.cancel()
        File(tempDir, "$modelId.tar.bz2.part").delete()
        if (!isModelInstalled(modelId)) {
            File(modelsRootDir, modelId).deleteRecursively()
            updateState(modelId, ModelInstallState.NotInstalled)
        }
    }

    fun deleteModel(modelId: String) {
        cancelDownload(modelId)
        scope.launch {
            File(modelsRootDir, modelId).deleteRecursively()
            updateState(modelId, ModelInstallState.NotInstalled)
            recomputeTotalStorage()
        }
    }

    private fun extractTarBz2Safely(
        archiveFile: File,
        destDir: File,
        onProgress: (Int) -> Unit,
        checkActive: () -> Boolean
    ) {
        val canonicalDestRoot = destDir.canonicalPath + File.separator
        val totalArchiveBytes = archiveFile.length().coerceAtLeast(1L)
        var lastEmitMs = 0L
        val buffer = ByteArray(16 * 1024)
        val pendingLinks = mutableListOf<Pair<File, File>>()

        val countingInput = CountingInputStream(BufferedInputStream(FileInputStream(archiveFile)))
        countingInput.use { rawIn ->
            BZip2CompressorInputStream(rawIn).use { bz2In ->
                TarArchiveInputStream(bz2In).use { tarIn ->
                    var entry = tarIn.nextEntry
                    while (entry != null) {
                        if (!checkActive()) throw CancellationException("Extraction cancelled")

                        val outFile = File(destDir, entry.name)
                        val canonicalOut = outFile.canonicalPath
                        if (!canonicalOut.startsWith(canonicalDestRoot) && canonicalOut != destDir.canonicalPath) {
                            throw SecurityException("Blocked unsafe tar path traversal entry: ${entry.name}")
                        }

                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else if (entry.isSymbolicLink || entry.isLink) {
                            val linkTargetName = entry.linkName
                            if (!linkTargetName.isNullOrBlank()) {
                                val resolvedTarget = if (entry.isSymbolicLink) {
                                    File(outFile.parentFile ?: destDir, linkTargetName)
                                } else {
                                    File(destDir, linkTargetName)
                                }
                                val canonicalTarget = resolvedTarget.canonicalPath
                                if (canonicalTarget.startsWith(canonicalDestRoot)) {
                                    pendingLinks.add(outFile to resolvedTarget)
                                }
                            }
                        } else {
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos ->
                                while (true) {
                                    if (!checkActive()) throw CancellationException("Extraction cancelled")
                                    val len = tarIn.read(buffer)
                                    if (len == -1) break
                                    fos.write(buffer, 0, len)
                                }
                            }
                        }

                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs >= 150L) {
                            lastEmitMs = now
                            val pct = ((rawIn.bytesRead * 100L) / totalArchiveBytes)
                                .toInt()
                                .coerceIn(0, 99)
                            onProgress(pct)
                        }

                        entry = tarIn.nextEntry
                    }
                }
            }
        }

        // Materialize any safe internal hardlinks/symlinks as regular copies so Android filesystems work reliably
        for ((destFile, targetFile) in pendingLinks) {
            if (!checkActive()) throw CancellationException("Extraction cancelled")
            if (targetFile.isFile && !destFile.exists()) {
                destFile.parentFile?.mkdirs()
                runCatching { targetFile.copyTo(destFile, overwrite = false) }
            }
        }

        onProgress(100)
    }

    private fun findNestedPiperModelDir(spec: TtsModelSpec, root: File): File? {
        if (locatePiperFiles(spec, root) != null) return root
        val children = root.listFiles()?.filter { it.isDirectory } ?: return null
        for (child in children) {
            if (locatePiperFiles(spec, child) != null) return child
        }
        return null
    }

    private fun locatePiperFiles(spec: TtsModelSpec, dir: File): ResolvedTtsModelFiles? {
        if (!dir.isDirectory) return null
        val files = dir.listFiles() ?: return null
        val onnxFile = files.firstOrNull {
            it.isFile && it.name.endsWith(".onnx", ignoreCase = true) && !it.name.endsWith(".onnx.json", ignoreCase = true)
        } ?: return null
        val tokensFile = File(dir, "tokens.txt")
        val espeakDir = File(dir, "espeak-ng-data")
        val phontabFile = File(espeakDir, "phontab")
        if (!tokensFile.isFile || !espeakDir.isDirectory || !phontabFile.isFile) return null

        return ResolvedTtsModelFiles(
            spec = spec,
            rootDir = dir,
            onnxFile = onnxFile,
            tokensFile = tokensFile,
            espeakDataDir = espeakDir
        )
    }

    private fun calculateDirectorySize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { calculateDirectorySize(it) } ?: 0L
    }

    private fun recomputeTotalStorage() {
        val total = TtsModelCatalog.models.sumOf { spec ->
            val dir = File(modelsRootDir, spec.id)
            if (isModelInstalled(spec.id)) calculateDirectorySize(dir) else 0L
        }
        _totalStorageBytes.value = total
    }

    private fun updateState(modelId: String, state: ModelInstallState) {
        _modelStates.update { current ->
            current.toMutableMap().apply { put(modelId, state) }
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private class CountingInputStream(private val delegate: InputStream) : InputStream() {
        @Volatile
        var bytesRead: Long = 0L
            private set

        override fun read(): Int {
            val b = delegate.read()
            if (b != -1) bytesRead++
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = delegate.read(b, off, len)
            if (n > 0) bytesRead += n
            return n
        }

        override fun close() {
            delegate.close()
        }
    }

    companion object {
        private const val READY_MARKER_FILE = ".ava_tts_model_ready"

        @Volatile
        private var instance: TtsModelManager? = null

        fun getInstance(context: Context): TtsModelManager {
            return instance ?: synchronized(this) {
                instance ?: TtsModelManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
