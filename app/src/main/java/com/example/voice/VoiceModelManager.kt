package com.example.voice

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.util.VoiceLocale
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
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * Manages downloading, safe Zip-Slip-checked extraction, disk inspection, cancellation,
 * and deletion of free offline Vosk speech models inside app-private storage.
 */
class VoiceModelManager private constructor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val modelsRootDir: File
        get() = File(appContext.filesDir, "voice_models").apply { mkdirs() }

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

            VoiceModelCatalog.models.forEach { spec ->
                val current = _modelStates.value[spec.id]
                if (current is ModelInstallState.Downloading || current is ModelInstallState.Extracting) {
                    updated[spec.id] = current
                } else {
                    val readyDir = resolveInstalledModelDir(spec.id)
                    if (readyDir != null) {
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

    fun isModelInstalled(modelId: String): Boolean {
        return resolveInstalledModelDir(modelId) != null
    }

    fun resolveInstalledModelDir(modelId: String): File? {
        val baseDir = File(modelsRootDir, modelId)
        val readyMarker = File(baseDir, READY_MARKER_FILE)
        if (!baseDir.isDirectory || !readyMarker.isFile) return null
        val relative = runCatching { readyMarker.readText().trim() }.getOrDefault("")
        val target = if (relative.isEmpty() || relative == ".") {
            baseDir
        } else {
            File(baseDir, relative)
        }
        return if (target.isDirectory && looksLikeVoskModelDir(target)) target else null
    }

    fun findBestInstalledModelForLocale(
        locale: VoiceLocale,
        preferredModelId: String
    ): VoiceModelSpec? {
        val preferred = VoiceModelCatalog.findById(preferredModelId)
        if (preferred != null && preferred.locale == locale && isModelInstalled(preferred.id)) {
            return preferred
        }
        return VoiceModelCatalog.modelsForLocale(locale).firstOrNull { isModelInstalled(it.id) }
    }

    fun downloadModel(
        spec: VoiceModelSpec,
        onInstalled: (() -> Unit)? = null
    ) {
        if (activeJobs[spec.id]?.isActive == true) return

        if (!isNetworkAvailable()) {
            updateState(spec.id, ModelInstallState.Error(ModelDownloadError.NO_INTERNET))
            return
        }

        val job = scope.launch {
            val partFile = File(tempDir, "${spec.id}.zip.part")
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

                val request = Request.Builder()
                    .url(spec.downloadUrl)
                    .header("User-Agent", "AVASMS-Android/1.0")
                    .build()

                val call = httpClient.newCall(request)
                activeCalls[spec.id] = call

                val response = call.execute()
                response.use { resp ->
                    if (!resp.isSuccessful) {
                        updateState(spec.id, ModelInstallState.Error(ModelDownloadError.HTTP_ERROR))
                        return@launch
                    }

                    val body = resp.body ?: run {
                        updateState(spec.id, ModelInstallState.Error(ModelDownloadError.HTTP_ERROR))
                        return@launch
                    }

                    val contentLength = body.contentLength()
                    val expectedBytes = if (contentLength > 0L) {
                        contentLength
                    } else {
                        spec.sizeMb * 1024L * 1024L
                    }

                    // Ensure temp file is clean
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
                }

                if (!isActive) throw CancellationException("Cancelled before extraction")

                // Extract downloaded zip safely
                updateState(spec.id, ModelInstallState.Extracting(percent = 0))
                if (targetDir.exists()) targetDir.deleteRecursively()
                targetDir.mkdirs()

                extractZipSafely(
                    zipFile = partFile,
                    destDir = targetDir,
                    onProgress = { pct ->
                        updateState(spec.id, ModelInstallState.Extracting(percent = pct))
                    },
                    checkActive = { isActive }
                )

                val voskRoot = findNestedVoskModelDir(targetDir)
                if (voskRoot == null) {
                    targetDir.deleteRecursively()
                    updateState(spec.id, ModelInstallState.Error(ModelDownloadError.EXTRACTION_ERROR))
                    return@launch
                }

                val relativePath = voskRoot.relativeTo(targetDir).path.ifBlank { "." }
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
        File(tempDir, "$modelId.zip.part").delete()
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

    private fun extractZipSafely(
        zipFile: File,
        destDir: File,
        onProgress: (Int) -> Unit,
        checkActive: () -> Boolean
    ) {
        val canonicalDestRoot = destDir.canonicalPath + File.separator
        val totalZipBytes = zipFile.length().coerceAtLeast(1L)
        var consumedCompressedBytes = 0L
        var lastEmitMs = 0L
        val buffer = ByteArray(16 * 1024)

        ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!checkActive()) throw CancellationException("Extraction cancelled")

                val outFile = File(destDir, entry.name)
                val canonicalOut = outFile.canonicalPath
                if (!canonicalOut.startsWith(canonicalDestRoot) && canonicalOut != destDir.canonicalPath) {
                    throw SecurityException("Blocked unsafe zip path traversal entry: ${entry.name}")
                }

                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos ->
                        while (true) {
                            if (!checkActive()) throw CancellationException("Extraction cancelled")
                            val len = zis.read(buffer)
                            if (len == -1) break
                            fos.write(buffer, 0, len)
                        }
                    }
                }

                if (entry.compressedSize > 0L) {
                    consumedCompressedBytes += entry.compressedSize
                    val now = System.currentTimeMillis()
                    if (now - lastEmitMs >= 150L) {
                        lastEmitMs = now
                        val pct = ((consumedCompressedBytes * 100L) / totalZipBytes)
                            .toInt()
                            .coerceIn(0, 99)
                        onProgress(pct)
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        onProgress(100)
    }

    private fun findNestedVoskModelDir(root: File): File? {
        if (looksLikeVoskModelDir(root)) return root
        val children = root.listFiles()?.filter { it.isDirectory } ?: return null
        for (child in children) {
            if (looksLikeVoskModelDir(child)) return child
        }
        return null
    }

    private fun looksLikeVoskModelDir(dir: File): Boolean {
        val hasConf = File(dir, "conf").isDirectory
        val hasAm = File(dir, "am").isDirectory
        val hasGraph = File(dir, "graph").isDirectory
        val hasFinalMdl = File(dir, "final.mdl").isFile
        return (hasConf && hasAm) || (hasConf && hasGraph) || hasFinalMdl
    }

    private fun calculateDirectorySize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { calculateDirectorySize(it) } ?: 0L
    }

    private fun recomputeTotalStorage() {
        val total = VoiceModelCatalog.models.sumOf { spec ->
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

    companion object {
        private const val READY_MARKER_FILE = ".ava_model_ready"

        @Volatile
        private var instance: VoiceModelManager? = null

        fun getInstance(context: Context): VoiceModelManager {
            return instance ?: synchronized(this) {
                instance ?: VoiceModelManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
