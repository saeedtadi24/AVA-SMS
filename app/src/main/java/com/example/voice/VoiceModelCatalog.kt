package com.example.voice

import androidx.compose.runtime.Immutable
import com.example.util.VoiceLocale

enum class ModelTier {
    LIGHTWEIGHT,
    BALANCED,
    PRO_HIGH_ACCURACY
}

enum class ModelDownloadError {
    NO_INTERNET,
    HTTP_ERROR,
    STORAGE_ERROR,
    EXTRACTION_ERROR,
    UNKNOWN
}

sealed interface ModelInstallState {
    data object NotInstalled : ModelInstallState
    data class Downloading(
        val bytesRead: Long,
        val totalBytes: Long,
        val percent: Int
    ) : ModelInstallState

    data class Paused(
        val bytesRead: Long,
        val totalBytes: Long,
        val percent: Int
    ) : ModelInstallState

    data class Extracting(val percent: Int) : ModelInstallState
    data class Installed(val sizeOnDiskBytes: Long) : ModelInstallState
    data class Error(val reason: ModelDownloadError) : ModelInstallState
}

enum class ModelEngineFormat {
    VOSK_ZIP,
    TINY_ASR_ONNX
}

@Immutable
data class VoiceModelSpec(
    val id: String,
    val locale: VoiceLocale,
    val tier: ModelTier,
    val nameFa: String,
    val nameEn: String,
    val descriptionFa: String,
    val descriptionEn: String,
    val sizeMb: Int,
    val speedLabelFa: String,
    val speedLabelEn: String,
    val accuracyLabelFa: String,
    val accuracyLabelEn: String,
    val downloadUrl: String,
    val isRecommended: Boolean = false,
    val format: ModelEngineFormat = ModelEngineFormat.VOSK_ZIP,
    val extraFiles: Map<String, String> = emptyMap(),
    val extraFileSizes: Map<String, Long> = emptyMap(),
    val isLocalImportOnly: Boolean = false,
    val hfApiTreeUrl: String = "",
    val hfResolveBaseUrl: String = "",
    val modelType: String = "",
    val bundledAssetPath: String = "",
    val bundledVersion: String = ""
) {
    val isBundledOffline: Boolean
        get() = bundledAssetPath.isNotBlank()
}

/**
 * Curated catalog of free, open-source offline speech recognition models:
 * - Vosk (Apache 2.0) zip archives for Persian & English
 * - Telegram open-source TinyASR (sherpa-onnx int8 transducer) for offline dictation
 */
object VoiceModelCatalog {

    const val DEFAULT_PERSIAN_MODEL_ID = "vosk-model-small-fa-0.42"
    const val DEFAULT_ENGLISH_MODEL_ID = "vosk-model-small-en-us-0.15"
    const val TINY_ASR_EN_MODEL_ID = "tinyasr-en-sherpa-onnx"
    const val TINY_ASR_FA_LOCAL_MODEL_ID = "tinyasr-fa-local"

    val models: List<VoiceModelSpec> = listOf(
        VoiceModelSpec(
            id = "vosk-model-small-fa-0.42",
            locale = VoiceLocale.PERSIAN,
            tier = ModelTier.BALANCED,
            nameFa = "فارسی هوشمند موبایل (Vosk v0.42)",
            nameEn = "Persian Mobile Smart (Vosk v0.42)",
            descriptionFa = "موتور پایدار و سبک فارسی؛ پس از آماده‌سازی یک‌باره به‌صورت ۱۰۰٪ آفلاین روی دستگاه اجرا می‌شود.",
            descriptionEn = "Lightweight, reliable Persian engine; runs 100% offline on device after one-time setup.",
            sizeMb = 51,
            speedLabelFa = "سرعت بالا",
            speedLabelEn = "Fast",
            accuracyLabelFa = "دقت عالی",
            accuracyLabelEn = "Great accuracy",
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-small-fa-0.42.zip",
            isRecommended = true,
            bundledAssetPath = "voice_models/vosk-model-small-fa-0.42.zip",
            bundledVersion = "vosk-fa-0.42-v1"
        ),
        VoiceModelSpec(
            id = TINY_ASR_FA_LOCAL_MODEL_ID,
            locale = VoiceLocale.PERSIAN,
            tier = ModelTier.PRO_HIGH_ACCURACY,
            nameFa = "تلگرام TinyASR فارسی (Zipformer2)",
            nameEn = "Telegram TinyASR Persian (Zipformer2)",
            descriptionFa = "موتور عصبی فارسی مبتنی بر معماری متن‌باز تلگرام (Shenava-Rizeh v1.6 INT8 / sherpa-onnx)؛ پس از آماده‌سازی به‌صورت ۱۰۰٪ آفلاین با جابجایی خودکار به Vosk اجرا می‌شود.",
            descriptionEn = "Persian neural Zipformer2 INT8 engine built on Telegram's TinyASR architecture for sherpa-onnx; runs 100% offline with automatic Vosk failover.",
            sizeMb = 67,
            speedLabelFa = "خیلی سریع",
            speedLabelEn = "Very fast",
            accuracyLabelFa = "دقت بسیار بالا",
            accuracyLabelEn = "Very high accuracy",
            downloadUrl = "https://huggingface.co/Reza2kn/Shenava-Rizeh-v1.6-sherpa-onnx/resolve/main/encoder.int8.onnx",
            isRecommended = true,
            format = ModelEngineFormat.TINY_ASR_ONNX,
            extraFiles = mapOf(
                "encoder.int8.onnx" to "https://huggingface.co/Reza2kn/Shenava-Rizeh-v1.6-sherpa-onnx/resolve/main/encoder.int8.onnx",
                "decoder.int8.onnx" to "https://huggingface.co/Reza2kn/Shenava-Rizeh-v1.6-sherpa-onnx/resolve/main/decoder.int8.onnx",
                "joiner.int8.onnx" to "https://huggingface.co/Reza2kn/Shenava-Rizeh-v1.6-sherpa-onnx/resolve/main/joiner.int8.onnx",
                "tokens.txt" to "https://huggingface.co/Reza2kn/Shenava-Rizeh-v1.6-sherpa-onnx/resolve/main/tokens.txt"
            ),
            extraFileSizes = mapOf(
                "encoder.int8.onnx" to 67_748_726L,
                "decoder.int8.onnx" to 1_349_262L,
                "joiner.int8.onnx" to 1_074_556L,
                "tokens.txt" to 24_255L
            ),
            isLocalImportOnly = false,
            hfApiTreeUrl = "https://huggingface.co/api/models/Reza2kn/Shenava-Rizeh-v1.6-sherpa-onnx/tree/main",
            hfResolveBaseUrl = "https://huggingface.co/Reza2kn/Shenava-Rizeh-v1.6-sherpa-onnx/resolve/main/",
            modelType = "zipformer2",
            bundledAssetPath = "voice_models/shenava-rizeh-v1.6-fa-int8.zip",
            bundledVersion = "shenava-rizeh-v1.6-int8"
        ),
        VoiceModelSpec(
            id = "vosk-model-small-fa-0.5",
            locale = VoiceLocale.PERSIAN,
            tier = ModelTier.LIGHTWEIGHT,
            nameFa = "فارسی سبک کلاسیک (v0.5)",
            nameEn = "Persian Classic Lite (v0.5)",
            descriptionFa = "مدل جایگزین سبک با مصرف رم پایین، مناسب دستگاه‌های اقتصادی.",
            descriptionEn = "Lightweight alternative model with low memory footprint for budget devices.",
            sizeMb = 60,
            speedLabelFa = "سرعت بالا",
            speedLabelEn = "Fast",
            accuracyLabelFa = "دقت خوب",
            accuracyLabelEn = "Good accuracy",
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-small-fa-0.5.zip",
            isRecommended = false
        ),
        VoiceModelSpec(
            id = "vosk-model-fa-0.42",
            locale = VoiceLocale.PERSIAN,
            tier = ModelTier.PRO_HIGH_ACCURACY,
            nameFa = "فارسی حرفه‌ای واژگان گسترده (v0.42)",
            nameEn = "Persian Pro Large Vocab (v0.42)",
            descriptionFa = "بالاترین دقت تشخیص فارسی با دایره لغات بسیار وسیع (نیازمند فضای ذخیره و رم بالا).",
            descriptionEn = "Highest Persian accuracy with huge vocabulary (requires high storage & RAM).",
            sizeMb = 1600,
            speedLabelFa = "سرعت متوسط",
            speedLabelEn = "Medium speed",
            accuracyLabelFa = "حداکثر دقت",
            accuracyLabelEn = "Max accuracy",
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-fa-0.42.zip",
            isRecommended = false
        ),
        VoiceModelSpec(
            id = TINY_ASR_EN_MODEL_ID,
            locale = VoiceLocale.ENGLISH,
            tier = ModelTier.BALANCED,
            nameFa = "تلگرام TinyASR انگلیسی (متن‌باز)",
            nameEn = "Telegram TinyASR English (Open-Source)",
            descriptionFa = "نسخه sherpa-onnx مدل متن‌باز تلگرام با دقت بالا و اجرای ۱۰۰٪ آفلاین روی دستگاه.",
            descriptionEn = "Open-source Telegram TinyASR exported for sherpa-onnx int8, running 100% offline on device.",
            sizeMb = 75,
            speedLabelFa = "خیلی سریع",
            speedLabelEn = "Very fast",
            accuracyLabelFa = "دقت بسیار بالا",
            accuracyLabelEn = "High accuracy",
            downloadUrl = "https://huggingface.co/JustACluelessKidAtSchool/TinyASR-en-sherpa-onnx/resolve/main/encoder.int8.onnx",
            isRecommended = true,
            format = ModelEngineFormat.TINY_ASR_ONNX,
            extraFiles = mapOf(
                "encoder.int8.onnx" to "https://huggingface.co/JustACluelessKidAtSchool/TinyASR-en-sherpa-onnx/resolve/main/encoder.int8.onnx",
                "decoder.int8.onnx" to "https://huggingface.co/JustACluelessKidAtSchool/TinyASR-en-sherpa-onnx/resolve/main/decoder.int8.onnx",
                "joiner.int8.onnx" to "https://huggingface.co/JustACluelessKidAtSchool/TinyASR-en-sherpa-onnx/resolve/main/joiner.int8.onnx",
                "tokens.txt" to "https://huggingface.co/JustACluelessKidAtSchool/TinyASR-en-sherpa-onnx/resolve/main/tokens.txt"
            ),
            modelType = "nemo_transducer"
        ),
        VoiceModelSpec(
            id = "vosk-model-small-en-us-0.15",
            locale = VoiceLocale.ENGLISH,
            tier = ModelTier.LIGHTWEIGHT,
            nameFa = "انگلیسی سریع موبایل (v0.15)",
            nameEn = "English US Mobile Fast (v0.15)",
            descriptionFa = "مدل فوق‌سبک و سریع برای تایپ صوتی آفلاین انگلیسی روی موبایل.",
            descriptionEn = "Ultra-light, snappy offline US English model tuned for mobile dictation.",
            sizeMb = 40,
            speedLabelFa = "خیلی سریع",
            speedLabelEn = "Very fast",
            accuracyLabelFa = "دقت خوب",
            accuracyLabelEn = "Good accuracy",
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip",
            isRecommended = true
        ),
        VoiceModelSpec(
            id = "vosk-model-en-us-0.22-lgraph",
            locale = VoiceLocale.ENGLISH,
            tier = ModelTier.BALANCED,
            nameFa = "انگلیسی پیشرفته دقیق (v0.22)",
            nameEn = "English US Enhanced (v0.22)",
            descriptionFa = "مدل میان‌رده انگلیسی با دقت بالاتر و گراف سبک بهینه‌شده.",
            descriptionEn = "Mid-size US English model with stronger acoustic accuracy and light graph.",
            sizeMb = 128,
            speedLabelFa = "سرعت مناسب",
            speedLabelEn = "Balanced speed",
            accuracyLabelFa = "دقت بسیار بالا",
            accuracyLabelEn = "High accuracy",
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-en-us-0.22-lgraph.zip",
            isRecommended = false
        )
    )

    fun findById(id: String): VoiceModelSpec? = models.firstOrNull { it.id == id }

    fun modelsForLocale(locale: VoiceLocale): List<VoiceModelSpec> =
        models.filter { it.locale == locale }

    fun modelsForFormat(locale: VoiceLocale, format: ModelEngineFormat): List<VoiceModelSpec> =
        models.filter { it.locale == locale && it.format == format }
}
