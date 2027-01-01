package com.example.voice

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.download.DownloadModelKind
import com.example.download.ModelDownloadForegroundService
import com.example.util.VoiceLocale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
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
    private val pausedIds = ConcurrentHashMap.newKeySet<String>()
    private val expectedTotalBytesById = ConcurrentHashMap<String, Long>()
    private val bundledAssetsAvailabilityCache = ConcurrentHashMap<String, Boolean>()

    private val _modelStates = MutableStateFlow<Map<String, ModelInstallState>>(emptyMap())
    val modelStates: StateFlow<Map<String, ModelInstallState>> = _modelStates.asStateFlow()

    private val _totalStorageBytes = MutableStateFlow(0L)
    val totalStorageBytes: StateFlow<Long> = _totalStorageBytes.asStateFlow()

    init {
        refreshInstalledModels()
        ensureBundledPersianModelsExtracted()
    }

    /**
     * Checks at runtime whether [modelId]'s bundled archive actually exists inside the APK's
     * `assets/` directory. Result is cached for the lifetime of the process.
     */
    fun isBundledAssetAvailable(modelId: String): Boolean {
        val spec = VoiceModelCatalog.findById(modelId) ?: return false
        if (!spec.isBundledOffline) return false
        return bundledAssetsAvailabilityCache.getOrPut(modelId) {
            val assetPath = spec.bundledAssetPath
            val canOpenFd = runCatching {
                appContext.assets.openFd(assetPath).close()
                true
            }.getOrDefault(false)
            if (canOpenFd) return@getOrPut true
            val parent = assetPath.substringBeforeLast('/', missingDelimiterValue = "")
            val fileName = assetPath.substringAfterLast('/')
            val listed = runCatching {
                appContext.assets.list(parent)?.contains(fileName) == true
            }.getOrDefault(false)
            listed
        }
    }

    fun ensureBundledPersianModelsExtracted() {
        VoiceModelCatalog.models
            .filter { isBundledAssetAvailable(it.id) }
            .forEach { spec ->
                if (!isModelInstalled(spec.id)) {
                    extractBundledModel(spec)
                }
            }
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
                        val partFile = File(tempDir, "${spec.id}.zip.part")
                        val modelDir = File(modelsRootDir, spec.id)
                        val tinyAsrSavedBytes = if (spec.format == ModelEngineFormat.TINY_ASR_ONNX && modelDir.isDirectory) {
                            calculateDirectorySize(modelDir)
                        } else {
                            0L
                        }
                        if (partFile.isFile && partFile.length() > 0L) {
                            val total = expectedTotalBytesById[spec.id]
                                ?: (spec.sizeMb * 1024L * 1024L).coerceAtLeast(partFile.length())
                            val pct = ((partFile.length() * 100L) / total.coerceAtLeast(1L))
                                .toInt()
                                .coerceIn(0, 99)
                            updated[spec.id] = ModelInstallState.Paused(
                                bytesRead = partFile.length(),
                                totalBytes = total,
                                percent = pct
                            )
                        } else if (tinyAsrSavedBytes > 0L) {
                            val total = expectedTotalBytesById[spec.id]
                                ?: (spec.sizeMb * 1024L * 1024L).coerceAtLeast(tinyAsrSavedBytes)
                            val pct = ((tinyAsrSavedBytes * 100L) / total.coerceAtLeast(1L))
                                .toInt()
                                .coerceIn(0, 99)
                            updated[spec.id] = ModelInstallState.Paused(
                                bytesRead = tinyAsrSavedBytes,
                                totalBytes = total,
                                percent = pct
                            )
                        } else {
                            updated[spec.id] = ModelInstallState.NotInstalled
                        }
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
        val spec = VoiceModelCatalog.findById(modelId)
        val baseDir = File(modelsRootDir, modelId)
        val readyMarker = File(baseDir, READY_MARKER_FILE)
        if (!baseDir.isDirectory || !readyMarker.isFile) return null
        val relative = runCatching { readyMarker.readText().trim() }.getOrDefault("")
        val target = if (relative.isEmpty() || relative == ".") {
            baseDir
        } else {
            File(baseDir, relative)
        }
        if (!target.isDirectory) return null
        val valid = when (spec?.format) {
            ModelEngineFormat.TINY_ASR_ONNX -> {
                TinyAsrOfflineRecognizer.looksLikeTinyAsrModelDir(target) &&
                    TinyAsrOfflineRecognizer.checkSherpaCompatibility(modelId, target).compatible
            }
            else -> looksLikeVoskModelDir(target)
        }
        return if (valid) target else null
    }

    fun findBestInstalledModelForLocale(
        locale: VoiceLocale,
        preferredModelId: String,
        requiredFormat: ModelEngineFormat = ModelEngineFormat.VOSK_ZIP
    ): VoiceModelSpec? {
        val preferred = VoiceModelCatalog.findById(preferredModelId)
        if (preferred != null &&
            preferred.locale == locale &&
            preferred.format == requiredFormat &&
            isModelInstalled(preferred.id)
        ) {
            return preferred
        }
        return VoiceModelCatalog.modelsForFormat(locale, requiredFormat)
            .firstOrNull { isModelInstalled(it.id) }
    }

    fun getInstalledModelStorageDir(modelId: String): File? {
        return resolveInstalledModelDir(modelId)
    }

    /**
     * Installs a verified Voice model from an extracted peer-shared directory (Wi-Fi / Bluetooth / .avamodel).
     */
    fun installFromSharedDirectory(modelId: String, extractedSourceDir: File): Boolean {
        val spec = VoiceModelCatalog.findById(modelId) ?: return false
        val voskRoot = findNestedVoskModelDir(extractedSourceDir) ?: return false

        cancelDownload(spec.id)
        val targetDir = File(modelsRootDir, spec.id)
        if (targetDir.exists()) targetDir.deleteRecursively()
        targetDir.mkdirs()

        val copiedOk = runCatching {
            voskRoot.copyRecursively(targetDir, overwrite = true)
        }.getOrDefault(false)

        if (!copiedOk || !looksLikeVoskModelDir(targetDir)) {
            targetDir.deleteRecursively()
            return false
        }

        File(targetDir, READY_MARKER_FILE).writeText(".")
        val diskBytes = calculateDirectorySize(targetDir)
        updateState(spec.id, ModelInstallState.Installed(sizeOnDiskBytes = diskBytes))
        recomputeTotalStorage()
        return true
    }

    /**
     * Ensures [spec] is downloaded and ready without manual user setup.
     * Returns `true` if already installed; otherwise kicks off download in the background and returns `false`.
     */
    fun ensureModelReady(
        spec: VoiceModelSpec,
        onInstalled: (() -> Unit)? = null
    ): Boolean {
        if (isModelInstalled(spec.id)) {
            return true
        }
        if (isBundledAssetAvailable(spec.id)) {
            extractBundledModel(spec, onInstalled)
            return false
        }
        val current = _modelStates.value[spec.id]
        if (current is ModelInstallState.Downloading || current is ModelInstallState.Extracting) {
            return false
        }
        if (activeJobs[spec.id]?.isActive == true) {
            return false
        }
        downloadModel(spec, onInstalled)
        return false
    }

    /**
     * Safely unpacks a bundled offline model archive from APK `assets/` into app-private storage.
     * Never accesses the network; falls back silently if the asset is not present in this APK.
     */
    fun extractBundledModel(
        spec: VoiceModelSpec,
        onInstalled: (() -> Unit)? = null
    ) {
        if (!isBundledAssetAvailable(spec.id)) {
            return
        }
        if (isModelInstalled(spec.id)) {
            onInstalled?.invoke()
            return
        }
        if (activeJobs[spec.id]?.isActive == true) return
        pausedIds.remove(spec.id)

        val job = scope.launch {
            val targetDir = File(modelsRootDir, spec.id)
            val stagingDir = File(tempDir, "bundle_${spec.id}_${System.currentTimeMillis()}")
            try {
                updateState(spec.id, ModelInstallState.Extracting(percent = 1))
                val assetSizeBytes = runCatching {
                    appContext.assets.openFd(spec.bundledAssetPath).use { it.length }
                }.getOrDefault((spec.sizeMb * 1024L * 1024L).coerceAtLeast(1L))
                    .coerceAtLeast(1L)

                if (stagingDir.exists()) stagingDir.deleteRecursively()
                stagingDir.mkdirs()

                appContext.assets.open(spec.bundledAssetPath).use { assetStream ->
                    extractZipStreamSafely(
                        inputStream = assetStream,
                        totalZipBytes = assetSizeBytes,
                        destDir = stagingDir,
                        onProgress = { pct ->
                            updateState(spec.id, ModelInstallState.Extracting(percent = pct))
                        },
                        checkActive = { isActive }
                    )
                }

                val modelRoot = when (spec.format) {
                    ModelEngineFormat.TINY_ASR_ONNX -> findNestedTinyAsrModelDir(stagingDir)
                    ModelEngineFormat.VOSK_ZIP -> findNestedVoskModelDir(stagingDir)
                }
                if (modelRoot == null) {
                    updateState(spec.id, ModelInstallState.Error(ModelDownloadError.EXTRACTION_ERROR))
                    return@launch
                }
                if (spec.format == ModelEngineFormat.TINY_ASR_ONNX) {
                    val compat = TinyAsrOfflineRecognizer.checkSherpaCompatibility(spec.id, modelRoot)
                    if (!compat.compatible) {
                        updateState(spec.id, ModelInstallState.Error(ModelDownloadError.EXTRACTION_ERROR))
                        return@launch
                    }
                }

                // Evict any stale loaded instance before swapping directory contents
                VoskOfflineRecognizer.evictModel(spec.id)
                TinyAsrOfflineRecognizer.evictModel(spec.id)
                if (targetDir.exists()) targetDir.deleteRecursively()
                if (!stagingDir.renameTo(targetDir)) {
                    targetDir.mkdirs()
                    stagingDir.copyRecursively(targetDir, overwrite = true)
                    stagingDir.deleteRecursively()
                }

                val finalRoot = when (spec.format) {
                    ModelEngineFormat.TINY_ASR_ONNX -> findNestedTinyAsrModelDir(targetDir)
                    ModelEngineFormat.VOSK_ZIP -> findNestedVoskModelDir(targetDir)
                } ?: run {
                    targetDir.deleteRecursively()
                    updateState(spec.id, ModelInstallState.Error(ModelDownloadError.EXTRACTION_ERROR))
                    return@launch
                }

                val relativePath = finalRoot.relativeTo(targetDir).path.ifBlank { "." }
                File(targetDir, READY_MARKER_FILE).writeText(relativePath)
                File(targetDir, BUNDLE_VERSION_FILE).writeText(spec.bundledVersion)

                TinyAsrOfflineRecognizer.clearCrashQuarantine(appContext, spec.id)
                val diskBytes = calculateDirectorySize(targetDir)
                updateState(spec.id, ModelInstallState.Installed(sizeOnDiskBytes = diskBytes))
                recomputeTotalStorage()
                onInstalled?.invoke()
            } catch (_: CancellationException) {
                if (!isModelInstalled(spec.id)) {
                    updateState(spec.id, ModelInstallState.NotInstalled)
                }
            } catch (io: IOException) {
                val err = if (io.message?.contains("ENOSPC", ignoreCase = true) == true) {
                    ModelDownloadError.STORAGE_ERROR
                } else {
                    ModelDownloadError.EXTRACTION_ERROR
                }
                if (!isModelInstalled(spec.id)) {
                    updateState(spec.id, ModelInstallState.Error(err))
                }
            } catch (_: Throwable) {
                if (!isModelInstalled(spec.id)) {
                    updateState(spec.id, ModelInstallState.Error(ModelDownloadError.EXTRACTION_ERROR))
                }
            } finally {
                stagingDir.deleteRecursively()
                activeJobs.remove(spec.id)
            }
        }
        activeJobs[spec.id] = job
    }

    fun downloadModel(
        spec: VoiceModelSpec,
        onInstalled: (() -> Unit)? = null
    ) {
        if (isBundledAssetAvailable(spec.id)) {
            extractBundledModel(spec, onInstalled)
            return
        }
        if (spec.isLocalImportOnly && spec.hfApiTreeUrl.isBlank()) return
        if (spec.downloadUrl.isBlank() && spec.hfApiTreeUrl.isBlank() && spec.extraFiles.isEmpty()) return
        if (activeJobs[spec.id]?.isActive == true) return

        if (spec.format == ModelEngineFormat.TINY_ASR_ONNX &&
            (spec.extraFiles.isNotEmpty() || spec.hfApiTreeUrl.isNotBlank())
        ) {
            downloadTinyAsrMultiFileModel(spec, onInstalled)
            return
        }

        if (!isNetworkAvailable()) {
            updateState(spec.id, ModelInstallState.Error(ModelDownloadError.NO_INTERNET))
            return
        }

        pausedIds.remove(spec.id)

        val job = scope.launch {
            val partFile = File(tempDir, "${spec.id}.zip.part")
            val targetDir = File(modelsRootDir, spec.id)

            try {
                partFile.parentFile?.mkdirs()
                val existingBytes = if (partFile.isFile) partFile.length() else 0L
                val initialExpected = expectedTotalBytesById[spec.id]
                    ?: (spec.sizeMb * 1024L * 1024L).coerceAtLeast(existingBytes)
                val initialPct = ((existingBytes * 100L) / initialExpected.coerceAtLeast(1L))
                    .toInt()
                    .coerceIn(0, 99)

                updateState(
                    spec.id,
                    ModelInstallState.Downloading(
                        bytesRead = existingBytes,
                        totalBytes = initialExpected,
                        percent = initialPct
                    )
                )
                ModelDownloadForegroundService.reportProgress(
                    context = appContext,
                    kind = DownloadModelKind.VOICE_STT,
                    modelId = spec.id,
                    displayName = spec.nameFa,
                    bytesRead = existingBytes,
                    totalBytes = initialExpected,
                    percent = initialPct,
                    isExtracting = false,
                    forceStart = true
                )

                var downloadedComplete = false
                var resumeOffset = existingBytes
                var transientRetries = 0
                var lastIoError: IOException? = null

                for (attempt in 0..3) {
                    if (!isActive || pausedIds.contains(spec.id)) {
                        throw CancellationException("Download paused or cancelled")
                    }

                    val reqBuilder = Request.Builder()
                        .url(spec.downloadUrl)
                        .header("User-Agent", "AVASMS-Android/1.0")
                    if (resumeOffset > 0L) {
                        reqBuilder.header("Range", "bytes=$resumeOffset-")
                    }

                    val call = httpClient.newCall(reqBuilder.build())
                    activeCalls[spec.id] = call

                    var retryFromZero = false
                    var retryAfterIo = false
                    try {
                        val response = call.execute()
                        response.use { resp ->
                            if (resp.code == 416 && resumeOffset > 0L) {
                                // Server reports offset past end — either already complete or stale part file
                                val totalFromRange = parseTotalBytesFromContentRange(resp.header("Content-Range"))
                                if (totalFromRange != null && resumeOffset == totalFromRange) {
                                    downloadedComplete = true
                                    return@use
                                }
                                partFile.delete()
                                resumeOffset = 0L
                                retryFromZero = true
                                return@use
                            }

                            if (!resp.isSuccessful) {
                                updateState(spec.id, ModelInstallState.Error(ModelDownloadError.HTTP_ERROR))
                                return@launch
                            }

                            val body = resp.body ?: run {
                                updateState(spec.id, ModelInstallState.Error(ModelDownloadError.HTTP_ERROR))
                                return@launch
                            }

                            val isPartial = resp.code == 206 && resumeOffset > 0L
                            if (!isPartial && resumeOffset > 0L) {
                                // Server ignored Range header; restart cleanly from 0
                                resumeOffset = 0L
                                if (partFile.exists()) partFile.delete()
                            }

                            val contentLength = body.contentLength()
                            val totalFromRange = parseTotalBytesFromContentRange(resp.header("Content-Range"))
                            val expectedBytes = when {
                                totalFromRange != null && totalFromRange > 0L -> totalFromRange
                                isPartial && contentLength > 0L -> resumeOffset + contentLength
                                contentLength > 0L -> contentLength
                                else -> (spec.sizeMb * 1024L * 1024L).coerceAtLeast(resumeOffset + 1L)
                            }
                            expectedTotalBytesById[spec.id] = expectedBytes

                            var downloaded = resumeOffset
                            var lastEmitMs = 0L
                            val buffer = ByteArray(16 * 1024)

                            body.byteStream().use { input ->
                                FileOutputStream(partFile, isPartial).use { output ->
                                    while (true) {
                                        if (!isActive || pausedIds.contains(spec.id)) {
                                            output.flush()
                                            throw CancellationException("Download paused or cancelled")
                                        }
                                        val read = input.read(buffer)
                                        if (read == -1) break
                                        output.write(buffer, 0, read)
                                        downloaded += read

                                        val now = System.currentTimeMillis()
                                        if (now - lastEmitMs >= 150L) {
                                            lastEmitMs = now
                                            val safeTotal = maxOf(expectedBytes, downloaded, 1L)
                                            val pct = ((downloaded * 100L) / safeTotal)
                                                .toInt()
                                                .coerceIn(0, 99)
                                            updateState(
                                                spec.id,
                                                ModelInstallState.Downloading(
                                                    bytesRead = downloaded,
                                                    totalBytes = safeTotal,
                                                    percent = pct
                                                )
                                            )
                                            ModelDownloadForegroundService.reportProgress(
                                                context = appContext,
                                                kind = DownloadModelKind.VOICE_STT,
                                                modelId = spec.id,
                                                displayName = spec.nameFa,
                                                bytesRead = downloaded,
                                                totalBytes = safeTotal,
                                                percent = pct,
                                                isExtracting = false
                                            )
                                        }
                                    }
                                    output.flush()
                                }
                            }
                            downloadedComplete = true
                        }
                    } catch (io: IOException) {
                        if (!isActive || pausedIds.contains(spec.id)) {
                            throw CancellationException("Download paused or cancelled")
                        }
                        if (io.message?.contains("ENOSPC", ignoreCase = true) == true) {
                            throw io
                        }
                        lastIoError = io
                        if (transientRetries < 2 && isNetworkAvailable()) {
                            transientRetries++
                            resumeOffset = if (partFile.isFile) partFile.length() else 0L
                            retryAfterIo = true
                            delay(1_200L * transientRetries)
                        } else {
                            throw io
                        }
                    }

                    if (downloadedComplete) break
                    if (!retryFromZero && !retryAfterIo) break
                }

                if (!downloadedComplete) {
                    if (lastIoError != null) throw lastIoError
                    updateState(spec.id, ModelInstallState.Error(ModelDownloadError.HTTP_ERROR))
                    return@launch
                }

                if (!isActive || pausedIds.contains(spec.id)) {
                    throw CancellationException("Paused or cancelled before extraction")
                }

                // Extract downloaded zip safely
                updateState(spec.id, ModelInstallState.Extracting(percent = 0))
                ModelDownloadForegroundService.reportProgress(
                    context = appContext,
                    kind = DownloadModelKind.VOICE_STT,
                    modelId = spec.id,
                    displayName = spec.nameFa,
                    bytesRead = partFile.length(),
                    totalBytes = partFile.length().coerceAtLeast(1L),
                    percent = 0,
                    isExtracting = true,
                    forceStart = true
                )
                if (targetDir.exists()) targetDir.deleteRecursively()
                targetDir.mkdirs()

                extractZipSafely(
                    zipFile = partFile,
                    destDir = targetDir,
                    onProgress = { pct ->
                        updateState(spec.id, ModelInstallState.Extracting(percent = pct))
                        ModelDownloadForegroundService.reportProgress(
                            context = appContext,
                            kind = DownloadModelKind.VOICE_STT,
                            modelId = spec.id,
                            displayName = spec.nameFa,
                            bytesRead = 0L,
                            totalBytes = 0L,
                            percent = pct,
                            isExtracting = true
                        )
                    },
                    checkActive = { isActive && !pausedIds.contains(spec.id) }
                )

                val voskRoot = findNestedVoskModelDir(targetDir)
                if (voskRoot == null) {
                    targetDir.deleteRecursively()
                    partFile.delete()
                    updateState(spec.id, ModelInstallState.Error(ModelDownloadError.EXTRACTION_ERROR))
                    return@launch
                }

                val relativePath = voskRoot.relativeTo(targetDir).path.ifBlank { "." }
                File(targetDir, READY_MARKER_FILE).writeText(relativePath)
                partFile.delete()
                expectedTotalBytesById.remove(spec.id)

                val diskBytes = calculateDirectorySize(targetDir)
                updateState(spec.id, ModelInstallState.Installed(sizeOnDiskBytes = diskBytes))
                recomputeTotalStorage()
                onInstalled?.invoke()
            } catch (_: CancellationException) {
                if (pausedIds.contains(spec.id)) {
                    val savedBytes = if (partFile.isFile) partFile.length() else 0L
                    val total = expectedTotalBytesById[spec.id]
                        ?: (spec.sizeMb * 1024L * 1024L).coerceAtLeast(savedBytes)
                    val pct = ((savedBytes * 100L) / total.coerceAtLeast(1L))
                        .toInt()
                        .coerceIn(0, 99)
                    updateState(
                        spec.id,
                        ModelInstallState.Paused(
                            bytesRead = savedBytes,
                            totalBytes = total,
                            percent = pct
                        )
                    )
                } else {
                    partFile.delete()
                    expectedTotalBytesById.remove(spec.id)
                    if (!isModelInstalled(spec.id)) {
                        targetDir.deleteRecursively()
                        updateState(spec.id, ModelInstallState.NotInstalled)
                    }
                }
            } catch (io: IOException) {
                if (pausedIds.contains(spec.id)) {
                    val savedBytes = if (partFile.isFile) partFile.length() else 0L
                    val total = expectedTotalBytesById[spec.id]
                        ?: (spec.sizeMb * 1024L * 1024L).coerceAtLeast(savedBytes)
                    val pct = ((savedBytes * 100L) / total.coerceAtLeast(1L))
                        .toInt()
                        .coerceIn(0, 99)
                    updateState(
                        spec.id,
                        ModelInstallState.Paused(
                            bytesRead = savedBytes,
                            totalBytes = total,
                            percent = pct
                        )
                    )
                } else {
                    // Keep partial file on network drop so Retry resumes where it stopped
                    val err = if (io.message?.contains("ENOSPC", ignoreCase = true) == true) {
                        partFile.delete()
                        ModelDownloadError.STORAGE_ERROR
                    } else if (!isNetworkAvailable()) {
                        ModelDownloadError.NO_INTERNET
                    } else {
                        ModelDownloadError.HTTP_ERROR
                    }
                    updateState(spec.id, ModelInstallState.Error(err))
                }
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
                ModelDownloadForegroundService.reportFinished(
                    context = appContext,
                    kind = DownloadModelKind.VOICE_STT,
                    modelId = spec.id
                )
            }
        }

        activeJobs[spec.id] = job
    }

    fun pauseDownload(modelId: String) {
        val currentState = _modelStates.value[modelId]
        if (currentState !is ModelInstallState.Downloading) return
        pausedIds.add(modelId)
        activeCalls.remove(modelId)?.cancel()
        activeJobs.remove(modelId)?.cancel()

        val partFile = File(tempDir, "$modelId.zip.part")
        val savedBytes = if (partFile.isFile) partFile.length() else currentState.bytesRead
        val total = expectedTotalBytesById[modelId] ?: currentState.totalBytes.coerceAtLeast(savedBytes)
        val pct = ((savedBytes * 100L) / total.coerceAtLeast(1L)).toInt().coerceIn(0, 99)
        updateState(
            modelId,
            ModelInstallState.Paused(
                bytesRead = savedBytes,
                totalBytes = total,
                percent = pct
            )
        )
        ModelDownloadForegroundService.reportFinished(appContext, DownloadModelKind.VOICE_STT, modelId)
    }

    fun cancelDownload(modelId: String) {
        pausedIds.remove(modelId)
        expectedTotalBytesById.remove(modelId)
        activeCalls.remove(modelId)?.cancel()
        activeJobs.remove(modelId)?.cancel()
        File(tempDir, "$modelId.zip.part").delete()
        if (!isModelInstalled(modelId)) {
            File(modelsRootDir, modelId).deleteRecursively()
            updateState(modelId, ModelInstallState.NotInstalled)
        }
        ModelDownloadForegroundService.reportFinished(appContext, DownloadModelKind.VOICE_STT, modelId)
    }

    fun deleteModel(modelId: String) {
        cancelDownload(modelId)
        VoskOfflineRecognizer.evictModel(modelId)
        TinyAsrOfflineRecognizer.evictModel(modelId)
        TinyAsrOfflineRecognizer.clearCrashQuarantine(appContext, modelId)
        scope.launch {
            File(modelsRootDir, modelId).deleteRecursively()
            updateState(modelId, ModelInstallState.NotInstalled)
            recomputeTotalStorage()
        }
    }

    /**
     * Imports a user-selected TinyASR sherpa-onnx `.zip` package containing
     * `encoder*.onnx`, `decoder*.onnx`, `joiner*.onnx`, and `tokens.txt` into [targetModelId].
     */
    fun importTinyAsrZipFromUri(
        context: Context,
        uri: android.net.Uri,
        targetModelId: String = VoiceModelCatalog.TINY_ASR_FA_LOCAL_MODEL_ID,
        onResult: (Boolean) -> Unit
    ) {
        scope.launch {
            val tmpZip = File(tempDir, "import_${targetModelId}_${System.currentTimeMillis()}.zip")
            val extractDir = File(tempDir, "extract_${targetModelId}_${System.currentTimeMillis()}")
            val targetDir = File(modelsRootDir, targetModelId)
            try {
                updateState(targetModelId, ModelInstallState.Extracting(percent = 5))
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tmpZip).use { output ->
                        input.copyTo(output, bufferSize = 16 * 1024)
                    }
                } ?: run {
                    updateState(targetModelId, ModelInstallState.Error(ModelDownloadError.EXTRACTION_ERROR))
                    onResult(false)
                    return@launch
                }

                extractDir.mkdirs()
                extractZipSafely(
                    zipFile = tmpZip,
                    destDir = extractDir,
                    onProgress = { pct -> updateState(targetModelId, ModelInstallState.Extracting(percent = pct)) },
                    checkActive = { true }
                )

                val modelRoot = findNestedTinyAsrModelDir(extractDir)
                if (modelRoot == null) {
                    updateState(targetModelId, ModelInstallState.Error(ModelDownloadError.EXTRACTION_ERROR))
                    onResult(false)
                    return@launch
                }

                TinyAsrOfflineRecognizer.evictModel(targetModelId)
                if (targetDir.exists()) targetDir.deleteRecursively()
                targetDir.mkdirs()

                val files = TinyAsrOfflineRecognizer.resolveTransducerFiles(modelRoot)
                if (files == null) {
                    targetDir.deleteRecursively()
                    updateState(targetModelId, ModelInstallState.Error(ModelDownloadError.EXTRACTION_ERROR))
                    onResult(false)
                    return@launch
                }

                files.encoder.copyTo(File(targetDir, files.encoder.name), overwrite = true)
                files.decoder.copyTo(File(targetDir, files.decoder.name), overwrite = true)
                files.joiner.copyTo(File(targetDir, files.joiner.name), overwrite = true)
                files.tokens.copyTo(File(targetDir, files.tokens.name), overwrite = true)

                File(targetDir, READY_MARKER_FILE).writeText(".")
                TinyAsrOfflineRecognizer.clearCrashQuarantine(appContext, targetModelId)
                val diskBytes = calculateDirectorySize(targetDir)
                updateState(targetModelId, ModelInstallState.Installed(sizeOnDiskBytes = diskBytes))
                recomputeTotalStorage()
                onResult(true)
            } catch (_: Throwable) {
                if (!isModelInstalled(targetModelId)) {
                    targetDir.deleteRecursively()
                    updateState(targetModelId, ModelInstallState.Error(ModelDownloadError.EXTRACTION_ERROR))
                }
                onResult(false)
            } finally {
                tmpZip.delete()
                extractDir.deleteRecursively()
            }
        }
    }

    private data class ResolvedRemoteFile(
        val localFileName: String,
        val downloadUrl: String,
        val sizeBytes: Long
    )

    private fun resolveTinyAsrRemoteFiles(spec: VoiceModelSpec): Pair<List<ResolvedRemoteFile>, Long> {
        if (spec.extraFiles.isNotEmpty()) {
            val files = spec.extraFiles.map { (name, url) ->
                ResolvedRemoteFile(
                    localFileName = name,
                    downloadUrl = url,
                    sizeBytes = spec.extraFileSizes[name] ?: 0L
                )
            }
            val exactTotal = files.sumOf { it.sizeBytes }
            val total = if (exactTotal > 0L) exactTotal else (spec.sizeMb * 1024L * 1024L).coerceAtLeast(1L)
            return files to total
        }
        if (spec.hfApiTreeUrl.isBlank() || spec.hfResolveBaseUrl.isBlank()) {
            return emptyList<ResolvedRemoteFile>() to 0L
        }

        val req = Request.Builder()
            .url(spec.hfApiTreeUrl)
            .header("User-Agent", "AVASMS-Android/1.0")
            .build()
        val call = httpClient.newCall(req)
        activeCalls[spec.id] = call

        val jsonText = call.execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("HF API HTTP ${resp.code}")
            }
            resp.body?.string() ?: throw IOException("Empty HF API body")
        }

        val entries = JSONArray(jsonText)
        val candidates = mutableListOf<Triple<String, String, Long>>()
        for (i in 0 until entries.length()) {
            val item = entries.optJSONObject(i) ?: continue
            if (item.optString("type") != "file") continue
            val remotePath = item.optString("path").trim()
            if (remotePath.isEmpty()) continue
            val fileName = remotePath.substringAfterLast('/')
            val size = item.optLong("size", 0L).coerceAtLeast(0L)
            val base = spec.hfResolveBaseUrl.trimEnd('/') + "/"
            candidates.add(Triple(fileName, base + remotePath, size))
        }

        fun pickOnnx(prefix: String): Triple<String, String, Long>? {
            val matches = candidates.filter { (name, _, _) ->
                val lower = name.lowercase()
                lower.startsWith(prefix) && lower.endsWith(".onnx")
            }
            return matches.firstOrNull { (name, _, _) ->
                val lower = name.lowercase()
                lower.contains("int8") || lower.contains(".i8.")
            } ?: matches.firstOrNull()
        }

        val encoder = pickOnnx("encoder")
        val decoder = pickOnnx("decoder")
        val joiner = pickOnnx("joiner")
        val tokens = candidates.firstOrNull { (name, _, _) ->
            name.equals("tokens.txt", ignoreCase = true)
        } ?: candidates.firstOrNull { (name, _, _) ->
            val lower = name.lowercase()
            lower.startsWith("tokens") && lower.endsWith(".txt")
        }

        if (encoder == null || decoder == null || joiner == null || tokens == null) {
            return emptyList<ResolvedRemoteFile>() to 0L
        }

        val resolved = listOf(
            ResolvedRemoteFile(encoder.first, encoder.second, encoder.third),
            ResolvedRemoteFile(decoder.first, decoder.second, decoder.third),
            ResolvedRemoteFile(joiner.first, joiner.second, joiner.third),
            ResolvedRemoteFile("tokens.txt", tokens.second, tokens.third)
        )
        val exactTotal = resolved.sumOf { it.sizeBytes }
        val totalBytes = if (exactTotal > 0L) exactTotal else (spec.sizeMb * 1024L * 1024L).coerceAtLeast(1L)
        return resolved to totalBytes
    }

    private fun downloadTinyAsrMultiFileModel(
        spec: VoiceModelSpec,
        onInstalled: (() -> Unit)?
    ) {
        if (!isNetworkAvailable()) {
            updateState(spec.id, ModelInstallState.Error(ModelDownloadError.NO_INTERNET))
            return
        }
        pausedIds.remove(spec.id)
        val job = scope.launch {
            val targetDir = File(modelsRootDir, spec.id)
            var totalEstimate = (spec.sizeMb * 1024L * 1024L).coerceAtLeast(1L)
            var cumulativeBytes = 0L
            try {
                targetDir.mkdirs()
                updateState(spec.id, ModelInstallState.Downloading(0L, totalEstimate, 0))
                ModelDownloadForegroundService.reportProgress(
                    context = appContext,
                    kind = DownloadModelKind.VOICE_STT,
                    modelId = spec.id,
                    displayName = spec.nameFa,
                    bytesRead = 0L,
                    totalBytes = totalEstimate,
                    percent = 0,
                    isExtracting = false,
                    forceStart = true
                )

                val (remoteFiles, discoveredTotal) = resolveTinyAsrRemoteFiles(spec)
                if (remoteFiles.isEmpty()) {
                    updateState(spec.id, ModelInstallState.Error(ModelDownloadError.EXTRACTION_ERROR))
                    return@launch
                }
                totalEstimate = discoveredTotal.coerceAtLeast(1L)
                expectedTotalBytesById[spec.id] = totalEstimate

                // Purge stale incompatible model files from an older export before downloading
                if (targetDir.isDirectory &&
                    !File(targetDir, READY_MARKER_FILE).isFile &&
                    TinyAsrOfflineRecognizer.looksLikeTinyAsrModelDir(targetDir) &&
                    !TinyAsrOfflineRecognizer.checkSherpaCompatibility(spec.id, targetDir).compatible
                ) {
                    TinyAsrOfflineRecognizer.evictModel(spec.id)
                    targetDir.deleteRecursively()
                    targetDir.mkdirs()
                }

                for (remote in remoteFiles) {
                    if (!isActive || pausedIds.contains(spec.id)) {
                        throw CancellationException("Download paused or cancelled")
                    }
                    val destFile = File(targetDir, remote.localFileName)
                    val partFile = File(targetDir, "${remote.localFileName}.part")
                    if (destFile.isFile && destFile.length() > 0L &&
                        (remote.sizeBytes <= 0L || destFile.length() == remote.sizeBytes)
                    ) {
                        cumulativeBytes += destFile.length()
                        continue
                    } else if (destFile.isFile && remote.sizeBytes > 0L && destFile.length() != remote.sizeBytes) {
                        destFile.delete()
                    }

                    var resumeOffset = if (partFile.isFile) partFile.length() else 0L
                    var fileCompleted = false

                    for (attempt in 0..2) {
                        if (!isActive || pausedIds.contains(spec.id)) {
                            throw CancellationException("Download paused or cancelled")
                        }
                        val reqBuilder = Request.Builder()
                            .url(remote.downloadUrl)
                            .header("User-Agent", "AVASMS-Android/1.0")
                        if (resumeOffset > 0L) {
                            reqBuilder.header("Range", "bytes=$resumeOffset-")
                        }

                        val call = httpClient.newCall(reqBuilder.build())
                        activeCalls[spec.id] = call
                        var shouldRetry = false
                        try {
                            call.execute().use { resp ->
                                if (resp.code == 416 && resumeOffset > 0L) {
                                    partFile.delete()
                                    resumeOffset = 0L
                                    shouldRetry = true
                                    return@use
                                }
                                if (!resp.isSuccessful) {
                                    updateState(spec.id, ModelInstallState.Error(ModelDownloadError.HTTP_ERROR))
                                    return@launch
                                }
                                val body = resp.body ?: run {
                                    updateState(spec.id, ModelInstallState.Error(ModelDownloadError.HTTP_ERROR))
                                    return@launch
                                }
                                val isPartial = resp.code == 206 && resumeOffset > 0L
                                val startOffset = if (isPartial) resumeOffset else 0L
                                var fileDownloaded = startOffset
                                var lastEmitMs = 0L
                                val buffer = ByteArray(16 * 1024)

                                body.byteStream().use { input ->
                                    FileOutputStream(partFile, isPartial).use { output ->
                                        while (true) {
                                            if (!isActive || pausedIds.contains(spec.id)) {
                                                output.flush()
                                                throw CancellationException("Download paused or cancelled")
                                            }
                                            val read = input.read(buffer)
                                            if (read == -1) break
                                            output.write(buffer, 0, read)
                                            fileDownloaded += read
                                            val now = System.currentTimeMillis()
                                            if (now - lastEmitMs >= 160L) {
                                                lastEmitMs = now
                                                val totalReadNow = cumulativeBytes + fileDownloaded
                                                val safeTotal = maxOf(totalEstimate, totalReadNow, 1L)
                                                val pct = ((totalReadNow * 100L) / safeTotal).toInt().coerceIn(0, 99)
                                                updateState(
                                                    spec.id,
                                                    ModelInstallState.Downloading(totalReadNow, safeTotal, pct)
                                                )
                                                ModelDownloadForegroundService.reportProgress(
                                                    context = appContext,
                                                    kind = DownloadModelKind.VOICE_STT,
                                                    modelId = spec.id,
                                                    displayName = spec.nameFa,
                                                    bytesRead = totalReadNow,
                                                    totalBytes = safeTotal,
                                                    percent = pct,
                                                    isExtracting = false
                                                )
                                            }
                                        }
                                        output.flush()
                                    }
                                }
                                if (destFile.exists()) destFile.delete()
                                partFile.renameTo(destFile)
                                cumulativeBytes += destFile.length()
                                fileCompleted = true
                            }
                        } catch (io: IOException) {
                            if (!isActive || pausedIds.contains(spec.id)) {
                                throw CancellationException("Download paused or cancelled")
                            }
                            if (attempt < 2 && isNetworkAvailable()) {
                                resumeOffset = if (partFile.isFile) partFile.length() else 0L
                                shouldRetry = true
                                delay(1_000L * (attempt + 1))
                            } else {
                                throw io
                            }
                        }
                        if (fileCompleted) break
                        if (!shouldRetry) break
                    }

                    if (!fileCompleted) {
                        updateState(spec.id, ModelInstallState.Error(ModelDownloadError.HTTP_ERROR))
                        return@launch
                    }
                }

                if (!TinyAsrOfflineRecognizer.looksLikeTinyAsrModelDir(targetDir) ||
                    !TinyAsrOfflineRecognizer.checkSherpaCompatibility(spec.id, targetDir).compatible
                ) {
                    targetDir.deleteRecursively()
                    updateState(spec.id, ModelInstallState.Error(ModelDownloadError.EXTRACTION_ERROR))
                    return@launch
                }

                File(targetDir, READY_MARKER_FILE).writeText(".")
                TinyAsrOfflineRecognizer.clearCrashQuarantine(appContext, spec.id)
                if (spec.bundledVersion.isNotBlank()) {
                    File(targetDir, BUNDLE_VERSION_FILE).writeText(spec.bundledVersion)
                }
                expectedTotalBytesById.remove(spec.id)
                val diskBytes = calculateDirectorySize(targetDir)
                updateState(spec.id, ModelInstallState.Installed(sizeOnDiskBytes = diskBytes))
                recomputeTotalStorage()
                onInstalled?.invoke()
            } catch (_: CancellationException) {
                if (pausedIds.contains(spec.id)) {
                    val saved = calculateDirectorySize(targetDir)
                    val pct = ((saved * 100L) / totalEstimate).toInt().coerceIn(0, 99)
                    updateState(spec.id, ModelInstallState.Paused(saved, totalEstimate, pct))
                } else {
                    if (!isModelInstalled(spec.id)) {
                        targetDir.deleteRecursively()
                        updateState(spec.id, ModelInstallState.NotInstalled)
                    }
                }
            } catch (io: IOException) {
                val err = if (io.message?.contains("ENOSPC", ignoreCase = true) == true) {
                    ModelDownloadError.STORAGE_ERROR
                } else if (!isNetworkAvailable()) {
                    ModelDownloadError.NO_INTERNET
                } else {
                    ModelDownloadError.HTTP_ERROR
                }
                updateState(spec.id, ModelInstallState.Error(err))
            } catch (_: Throwable) {
                if (!isModelInstalled(spec.id)) {
                    targetDir.deleteRecursively()
                }
                updateState(spec.id, ModelInstallState.Error(ModelDownloadError.UNKNOWN))
            } finally {
                activeCalls.remove(spec.id)
                activeJobs.remove(spec.id)
                ModelDownloadForegroundService.reportFinished(appContext, DownloadModelKind.VOICE_STT, spec.id)
            }
        }
        activeJobs[spec.id] = job
    }

    private fun findNestedTinyAsrModelDir(root: File, depth: Int = 0): File? {
        if (TinyAsrOfflineRecognizer.looksLikeTinyAsrModelDir(root)) return root
        if (depth >= 4) return null
        val children = root.listFiles()?.filter { it.isDirectory } ?: return null
        for (child in children) {
            findNestedTinyAsrModelDir(child, depth + 1)?.let { return it }
        }
        return null
    }

    private fun parseTotalBytesFromContentRange(header: String?): Long? {
        if (header.isNullOrBlank()) return null
        val slashIdx = header.lastIndexOf('/')
        if (slashIdx == -1 || slashIdx >= header.lastIndex) return null
        return header.substring(slashIdx + 1).trim().toLongOrNull()
    }

    private fun extractZipSafely(
        zipFile: File,
        destDir: File,
        onProgress: (Int) -> Unit,
        checkActive: () -> Boolean
    ) {
        FileInputStream(zipFile).use { fis ->
            extractZipStreamSafely(
                inputStream = fis,
                totalZipBytes = zipFile.length().coerceAtLeast(1L),
                destDir = destDir,
                onProgress = onProgress,
                checkActive = checkActive
            )
        }
    }

    private fun extractZipStreamSafely(
        inputStream: InputStream,
        totalZipBytes: Long,
        destDir: File,
        onProgress: (Int) -> Unit,
        checkActive: () -> Boolean
    ) {
        val canonicalDestRoot = destDir.canonicalPath + File.separator
        val safeTotal = totalZipBytes.coerceAtLeast(1L)
        var lastEmitMs = 0L
        val buffer = ByteArray(16 * 1024)

        val countingInput = CountingInputStream(BufferedInputStream(inputStream))
        countingInput.use { rawIn ->
            ZipInputStream(rawIn).use { zis ->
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
                                val now = System.currentTimeMillis()
                                if (now - lastEmitMs >= 180L) {
                                    lastEmitMs = now
                                    val pct = ((rawIn.bytesRead * 100L) / safeTotal)
                                        .toInt()
                                        .coerceIn(0, 99)
                                    onProgress(pct)
                                }
                            }
                        }
                    }

                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }
        onProgress(100)
    }

    private fun findNestedVoskModelDir(root: File, depth: Int = 0): File? {
        if (looksLikeVoskModelDir(root)) return root
        if (depth >= 3) return null
        val children = root.listFiles()?.filter { it.isDirectory } ?: return null
        for (child in children) {
            findNestedVoskModelDir(child, depth + 1)?.let { return it }
        }
        return null
    }

    private fun looksLikeVoskModelDir(dir: File): Boolean {
        val confDir = File(dir, "conf")
        val amDir = File(dir, "am")
        val graphDir = File(dir, "graph")
        val hasConf = confDir.isDirectory && (
            File(confDir, "model.conf").isFile ||
                File(confDir, "mfcc.conf").isFile ||
                (confDir.listFiles()?.isNotEmpty() == true)
            )
        val hasAm = amDir.isDirectory && File(amDir, "final.mdl").isFile
        val hasGraph = graphDir.isDirectory && (
            File(graphDir, "HCLr.fst").isFile ||
                File(graphDir, "HCLG.fst").isFile ||
                File(graphDir, "Gr.fst").isFile ||
                (graphDir.listFiles()?.isNotEmpty() == true)
            )
        val hasFinalMdl = File(dir, "final.mdl").isFile
        return (hasConf && hasAm) || (hasConf && hasGraph) || hasFinalMdl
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
        private const val BUNDLE_VERSION_FILE = ".ava_bundle_ver"

        @Volatile
        private var instance: VoiceModelManager? = null

        fun getInstance(context: Context): VoiceModelManager {
            return instance ?: synchronized(this) {
                instance ?: VoiceModelManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
