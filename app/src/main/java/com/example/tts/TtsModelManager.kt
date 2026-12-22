package com.example.tts

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.download.DownloadModelKind
import com.example.download.ModelDownloadForegroundService
import com.example.model.TtsVoiceGenderPreference
import com.example.util.VoiceLocale
import com.example.voice.ModelDownloadError
import com.example.voice.ModelInstallState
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
    private val pausedIds = ConcurrentHashMap.newKeySet<String>()
    private val expectedTotalBytesById = ConcurrentHashMap<String, Long>()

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
                        val partFile = File(tempDir, "${spec.id}.tar.bz2.part")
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

    fun getInstalledModelStorageDir(modelId: String): File? {
        return resolveInstalledModel(modelId)?.rootDir
    }

    /**
     * Installs a verified Piper/VITS neural TTS model from a peer-shared directory (Wi-Fi / Bluetooth / .avamodel).
     */
    fun installFromSharedDirectory(modelId: String, extractedSourceDir: File): Boolean {
        val spec = TtsModelCatalog.findById(modelId) ?: return false
        val modelRoot = findNestedPiperModelDir(spec, extractedSourceDir) ?: return false

        cancelDownload(spec.id)
        SherpaNeuralTtsEngine.getInstance().evictModel(spec.id)

        val targetDir = File(modelsRootDir, spec.id)
        if (targetDir.exists()) targetDir.deleteRecursively()
        targetDir.mkdirs()

        val copiedOk = runCatching {
            modelRoot.copyRecursively(targetDir, overwrite = true)
        }.getOrDefault(false)

        if (!copiedOk || locatePiperFiles(spec, targetDir) == null) {
            targetDir.deleteRecursively()
            return false
        }

        File(targetDir, READY_MARKER_FILE).writeText(".")
        val diskBytes = calculateDirectorySize(targetDir)
        updateState(spec.id, ModelInstallState.Installed(sizeOnDiskBytes = diskBytes))
        recomputeTotalStorage()
        return true
    }

    fun downloadModel(
        spec: TtsModelSpec,
        onInstalled: (() -> Unit)? = null
    ) {
        downloadModelInternal(spec = spec, allowLocalClone = true, onInstalled = onInstalled)
    }

    private fun downloadModelInternal(
        spec: TtsModelSpec,
        allowLocalClone: Boolean,
        onInstalled: (() -> Unit)?
    ) {
        if (activeJobs[spec.id]?.isActive == true) return

        // Fast offline reuse: if another installed voice shares the exact same archive URL, clone it locally.
        val reusableSource = if (allowLocalClone) {
            TtsModelCatalog.models.firstOrNull { candidate ->
                candidate.id != spec.id &&
                    candidate.downloadUrl == spec.downloadUrl &&
                    resolveInstalledModel(candidate.id) != null
            }?.let { resolveInstalledModel(it.id) }
        } else {
            null
        }

        if (reusableSource != null) {
            pausedIds.remove(spec.id)
            val cloneJob = scope.launch {
                val targetDir = File(modelsRootDir, spec.id)
                try {
                    updateState(spec.id, ModelInstallState.Extracting(percent = 25))
                    if (targetDir.exists()) targetDir.deleteRecursively()
                    targetDir.mkdirs()
                    reusableSource.rootDir.copyRecursively(targetDir, overwrite = true)
                    if (locatePiperFiles(spec, targetDir) != null) {
                        File(targetDir, READY_MARKER_FILE).writeText(".")
                        val diskBytes = calculateDirectorySize(targetDir)
                        updateState(spec.id, ModelInstallState.Installed(sizeOnDiskBytes = diskBytes))
                        recomputeTotalStorage()
                        onInstalled?.invoke()
                        return@launch
                    } else {
                        targetDir.deleteRecursively()
                    }
                } catch (_: Throwable) {
                    targetDir.deleteRecursively()
                } finally {
                    activeJobs.remove(spec.id)
                }
                // Fall back directly to network download if local copy failed
                downloadModelInternal(spec = spec, allowLocalClone = false, onInstalled = onInstalled)
            }
            activeJobs[spec.id] = cloneJob
            return
        }

        if (!isNetworkAvailable()) {
            updateState(spec.id, ModelInstallState.Error(ModelDownloadError.NO_INTERNET))
            return
        }

        pausedIds.remove(spec.id)

        val job = scope.launch {
            val partFile = File(tempDir, "${spec.id}.tar.bz2.part")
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
                    kind = DownloadModelKind.NEURAL_TTS,
                    modelId = spec.id,
                    displayName = spec.nameFa,
                    bytesRead = existingBytes,
                    totalBytes = initialExpected,
                    percent = initialPct,
                    isExtracting = false,
                    forceStart = true
                )

                val urlsToTry = listOfNotNull(spec.downloadUrl, spec.fallbackDownloadUrl)
                var downloadedOk = false
                var lastIoError: IOException? = null

                for (url in urlsToTry) {
                    if (!isActive || pausedIds.contains(spec.id)) {
                        throw CancellationException("Download paused or cancelled")
                    }

                    var resumeOffset = if (partFile.isFile) partFile.length() else 0L
                    var transientRetries = 0
                    for (attempt in 0..3) {
                        if (!isActive || pausedIds.contains(spec.id)) {
                            throw CancellationException("Download paused or cancelled")
                        }

                        val reqBuilder = Request.Builder()
                            .url(url)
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
                                    val totalFromRange = parseTotalBytesFromContentRange(resp.header("Content-Range"))
                                    if (totalFromRange != null && resumeOffset == totalFromRange) {
                                        downloadedOk = true
                                        return@use
                                    }
                                    partFile.delete()
                                    resumeOffset = 0L
                                    retryFromZero = true
                                    return@use
                                }

                                if (!resp.isSuccessful) {
                                    return@use
                                }

                                val body = resp.body ?: return@use
                                val isPartial = resp.code == 206 && resumeOffset > 0L
                                if (!isPartial && resumeOffset > 0L) {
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
                                                    kind = DownloadModelKind.NEURAL_TTS,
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
                                downloadedOk = true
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
                                break
                            }
                        }
                        if (downloadedOk) break
                        if (!retryFromZero && !retryAfterIo) break
                    }
                    if (downloadedOk) break
                }

                if (!downloadedOk) {
                    if (lastIoError != null) throw lastIoError
                    updateState(spec.id, ModelInstallState.Error(ModelDownloadError.HTTP_ERROR))
                    return@launch
                }

                if (!isActive || pausedIds.contains(spec.id)) {
                    throw CancellationException("Paused or cancelled before extraction")
                }

                updateState(spec.id, ModelInstallState.Extracting(percent = 0))
                ModelDownloadForegroundService.reportProgress(
                    context = appContext,
                    kind = DownloadModelKind.NEURAL_TTS,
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

                extractTarBz2Safely(
                    archiveFile = partFile,
                    destDir = targetDir,
                    onProgress = { pct ->
                        updateState(spec.id, ModelInstallState.Extracting(percent = pct))
                        ModelDownloadForegroundService.reportProgress(
                            context = appContext,
                            kind = DownloadModelKind.NEURAL_TTS,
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

                val modelRoot = findNestedPiperModelDir(spec, targetDir)
                if (modelRoot == null) {
                    targetDir.deleteRecursively()
                    partFile.delete()
                    updateState(spec.id, ModelInstallState.Error(ModelDownloadError.EXTRACTION_ERROR))
                    return@launch
                }

                val relativePath = modelRoot.relativeTo(targetDir).path.ifBlank { "." }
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
                    kind = DownloadModelKind.NEURAL_TTS,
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

        val partFile = File(tempDir, "$modelId.tar.bz2.part")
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
        ModelDownloadForegroundService.reportFinished(appContext, DownloadModelKind.NEURAL_TTS, modelId)
    }

    fun cancelDownload(modelId: String) {
        pausedIds.remove(modelId)
        expectedTotalBytesById.remove(modelId)
        activeCalls.remove(modelId)?.cancel()
        activeJobs.remove(modelId)?.cancel()
        File(tempDir, "$modelId.tar.bz2.part").delete()
        if (!isModelInstalled(modelId)) {
            File(modelsRootDir, modelId).deleteRecursively()
            updateState(modelId, ModelInstallState.NotInstalled)
        }
        ModelDownloadForegroundService.reportFinished(appContext, DownloadModelKind.NEURAL_TTS, modelId)
    }

    fun deleteModel(modelId: String) {
        cancelDownload(modelId)
        scope.launch {
            File(modelsRootDir, modelId).deleteRecursively()
            updateState(modelId, ModelInstallState.NotInstalled)
            recomputeTotalStorage()
        }
    }

    private fun parseTotalBytesFromContentRange(header: String?): Long? {
        if (header.isNullOrBlank()) return null
        val slashIdx = header.lastIndexOf('/')
        if (slashIdx == -1 || slashIdx >= header.lastIndex) return null
        return header.substring(slashIdx + 1).trim().toLongOrNull()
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
