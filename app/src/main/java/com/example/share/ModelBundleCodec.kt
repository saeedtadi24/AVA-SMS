package com.example.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.example.tts.TtsModelCatalog
import com.example.tts.TtsModelManager
import com.example.voice.VoiceModelCatalog
import com.example.voice.VoiceModelManager
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class ShareableModelKind {
    VOICE_STT,
    NEURAL_TTS
}

data class ShareableModelInfo(
    val kind: ShareableModelKind,
    val modelId: String,
    val nameFa: String,
    val nameEn: String,
    val sizeMb: Int
)

data class ModelBundleManifest(
    val formatVersion: Int = FORMAT_VERSION,
    val kind: ShareableModelKind,
    val modelId: String,
    val nameFa: String,
    val nameEn: String,
    val deviceName: String,
    val bundleSizeBytes: Long = 0L
) {
    fun toJsonString(): String {
        return JSONObject().apply {
            put("formatVersion", formatVersion)
            put("kind", kind.name)
            put("modelId", modelId)
            put("nameFa", nameFa)
            put("nameEn", nameEn)
            put("deviceName", deviceName)
            put("bundleSizeBytes", bundleSizeBytes)
        }.toString()
    }

    companion object {
        const val FORMAT_VERSION = 1

        fun fromJsonString(json: String): ModelBundleManifest? {
            return runCatching {
                val obj = JSONObject(json)
                val kindName = obj.optString("kind", "")
                val kind = ShareableModelKind.entries.firstOrNull { it.name == kindName }
                    ?: return null
                val modelId = obj.optString("modelId", "").trim()
                if (modelId.isEmpty() || !isAllowedCatalogModel(kind, modelId)) return null
                ModelBundleManifest(
                    formatVersion = obj.optInt("formatVersion", FORMAT_VERSION),
                    kind = kind,
                    modelId = modelId,
                    nameFa = obj.optString("nameFa", modelId),
                    nameEn = obj.optString("nameEn", modelId),
                    deviceName = obj.optString("deviceName", "AVA SMS"),
                    bundleSizeBytes = obj.optLong("bundleSizeBytes", 0L).coerceAtLeast(0L)
                )
            }.getOrNull()
        }

        fun isAllowedCatalogModel(kind: ShareableModelKind, modelId: String): Boolean {
            return when (kind) {
                ShareableModelKind.VOICE_STT -> VoiceModelCatalog.findById(modelId) != null
                ShareableModelKind.NEURAL_TTS -> TtsModelCatalog.findById(modelId) != null
            }
        }
    }
}

data class InstalledBundleResult(
    val kind: ShareableModelKind,
    val modelId: String,
    val nameFa: String,
    val nameEn: String
)

/**
 * Packages and unpacks portable `.avamodel` ZIP bundles for peer-to-peer Wi-Fi, Bluetooth RFCOMM,
 * and standard Android Bluetooth OPP / Quick Share transfers between AVA SMS installations.
 */
object ModelBundleCodec {

    const val MANIFEST_ENTRY = "ava_manifest.json"
    const val FILES_PREFIX = "files/"
    private const val MAX_BUNDLE_UNCOMPRESSED_BYTES = 2_500L * 1024L * 1024L // 2.5 GB safety guard
    private val BLOCKED_EXTENSIONS = setOf(".dex", ".jar", ".so", ".apk", ".oat", ".vdex")

    fun sharedModelsCacheDir(context: Context): File {
        return File(context.cacheDir, "shared_models").apply { mkdirs() }
    }

    fun deviceDisplayName(): String {
        val manufacturer = Build.MANUFACTURER?.trim().orEmpty()
        val model = Build.MODEL?.trim().orEmpty()
        return when {
            model.isBlank() -> "Android"
            manufacturer.isBlank() -> model
            model.startsWith(manufacturer, ignoreCase = true) -> model
            else -> "$manufacturer $model"
        }
    }

    fun packInstalledModel(
        context: Context,
        info: ShareableModelInfo,
        sourceDir: File,
        checkActive: () -> Boolean,
        onProgress: (Int) -> Unit
    ): Pair<File, ModelBundleManifest> {
        val cacheDir = sharedModelsCacheDir(context)
        val safeFileName = "${info.modelId.replace(Regex("[^A-Za-z0-9._-]"), "_")}.avamodel"
        val outFile = File(cacheDir, safeFileName)
        val tmpFile = File(cacheDir, "$safeFileName.tmp")

        val allFiles = collectFiles(sourceDir)
        val totalBytes = allFiles.sumOf { it.length() }.coerceAtLeast(1L)

        val baseManifest = ModelBundleManifest(
            kind = info.kind,
            modelId = info.modelId,
            nameFa = info.nameFa,
            nameEn = info.nameEn,
            deviceName = deviceDisplayName()
        )

        var processedBytes = 0L
        var lastEmitMs = 0L
        val buffer = ByteArray(32 * 1024)

        try {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(tmpFile), 64 * 1024)).use { zos ->
                zos.setLevel(Deflater.BEST_SPEED)

                // Entry 1: Manifest JSON
                val manifestBytes = baseManifest.toJsonString().toByteArray(Charsets.UTF_8)
                zos.putNextEntry(ZipEntry(MANIFEST_ENTRY))
                zos.write(manifestBytes)
                zos.closeEntry()

                // Entry 2..N: Model files
                for (file in allFiles) {
                    if (!checkActive()) throw InterruptedException("Packaging cancelled")
                    val relPath = file.relativeTo(sourceDir).path.replace('\\', '/')
                    if (relPath.startsWith(".") && relPath.contains("_model_ready")) continue
                    zos.putNextEntry(ZipEntry("$FILES_PREFIX$relPath"))
                    FileInputStream(file).use { fis ->
                        while (true) {
                            if (!checkActive()) throw InterruptedException("Packaging cancelled")
                            val len = fis.read(buffer)
                            if (len == -1) break
                            zos.write(buffer, 0, len)
                            processedBytes += len

                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= 100L) {
                                lastEmitMs = now
                                val pct = ((processedBytes * 100L) / totalBytes).toInt().coerceIn(0, 99)
                                onProgress(pct)
                            }
                        }
                    }
                    zos.closeEntry()
                }
                zos.finish()
            }

            if (outFile.exists()) outFile.delete()
            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }
            onProgress(100)
            return outFile to baseManifest.copy(bundleSizeBytes = outFile.length())
        } catch (t: Throwable) {
            tmpFile.delete()
            throw t
        }
    }

    fun inspectAndInstallBundle(
        context: Context,
        bundleFile: File,
        voiceModelManager: VoiceModelManager,
        ttsModelManager: TtsModelManager,
        checkActive: () -> Boolean,
        onProgress: (Int) -> Unit
    ): InstalledBundleResult? {
        val stagingRoot = File(sharedModelsCacheDir(context), "import_${System.currentTimeMillis()}")
        val filesOutDir = File(stagingRoot, "files").apply { mkdirs() }
        val canonicalFilesRoot = filesOutDir.canonicalPath + File.separator

        try {
            var manifest: ModelBundleManifest? = null
            var totalExtractedBytes = 0L
            val archiveSize = bundleFile.length().coerceAtLeast(1L)
            var compressedConsumed = 0L
            var lastEmitMs = 0L
            val buffer = ByteArray(32 * 1024)

            ZipInputStream(BufferedInputStream(FileInputStream(bundleFile), 64 * 1024)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!checkActive()) throw InterruptedException("Import cancelled")
                    val name = entry.name

                    if (name == MANIFEST_ENTRY && !entry.isDirectory) {
                        val rawJson = zis.readBytes().toString(Charsets.UTF_8)
                        manifest = ModelBundleManifest.fromJsonString(rawJson)
                            ?: throw SecurityException("Invalid or unsupported AVA model manifest")
                    } else if (name.startsWith(FILES_PREFIX) && !entry.isDirectory) {
                        val relName = name.removePrefix(FILES_PREFIX)
                        val lower = relName.lowercase()
                        if (BLOCKED_EXTENSIONS.any { lower.endsWith(it) }) {
                            throw SecurityException("Blocked disallowed executable file in bundle: $relName")
                        }
                        val outFile = File(filesOutDir, relName)
                        val canonicalOut = outFile.canonicalPath
                        if (!canonicalOut.startsWith(canonicalFilesRoot)) {
                            throw SecurityException("Blocked unsafe path traversal entry: $relName")
                        }
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            while (true) {
                                if (!checkActive()) throw InterruptedException("Import cancelled")
                                val len = zis.read(buffer)
                                if (len == -1) break
                                totalExtractedBytes += len
                                if (totalExtractedBytes > MAX_BUNDLE_UNCOMPRESSED_BYTES) {
                                    throw SecurityException("Bundle exceeds maximum allowed size")
                                }
                                fos.write(buffer, 0, len)
                            }
                        }
                    }

                    if (entry.compressedSize > 0L) {
                        compressedConsumed += entry.compressedSize
                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs >= 120L) {
                            lastEmitMs = now
                            val pct = ((compressedConsumed * 100L) / archiveSize).toInt().coerceIn(0, 95)
                            onProgress(pct)
                        }
                    }

                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val verifiedManifest = manifest ?: return null
            if (!ModelBundleManifest.isAllowedCatalogModel(verifiedManifest.kind, verifiedManifest.modelId)) {
                return null
            }

            val installed = when (verifiedManifest.kind) {
                ShareableModelKind.VOICE_STT -> {
                    voiceModelManager.installFromSharedDirectory(verifiedManifest.modelId, filesOutDir)
                }
                ShareableModelKind.NEURAL_TTS -> {
                    ttsModelManager.installFromSharedDirectory(verifiedManifest.modelId, filesOutDir)
                }
            }
            if (!installed) return null
            onProgress(100)

            return InstalledBundleResult(
                kind = verifiedManifest.kind,
                modelId = verifiedManifest.modelId,
                nameFa = verifiedManifest.nameFa,
                nameEn = verifiedManifest.nameEn
            )
        } finally {
            stagingRoot.deleteRecursively()
        }
    }

    fun copyUriToTempBundle(context: Context, uri: Uri): File? {
        val outFile = File(sharedModelsCacheDir(context), "imported_${System.currentTimeMillis()}.avamodel")
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n == -1) break
                        output.write(buf, 0, n)
                    }
                    output.flush()
                }
            } ?: return null
            outFile
        }.getOrElse {
            outFile.delete()
            null
        }
    }

    fun buildSystemShareIntent(context: Context, bundleFile: File, title: String): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            bundleFile
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TITLE, title)
            clipData = ClipData.newRawUri(title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun collectFiles(dir: File): List<File> {
        val result = mutableListOf<File>()
        fun walk(f: File) {
            if (!f.exists()) return
            if (f.isFile) {
                result.add(f)
            } else if (f.isDirectory) {
                f.listFiles()?.forEach { walk(it) }
            }
        }
        walk(dir)
        return result
    }
}
