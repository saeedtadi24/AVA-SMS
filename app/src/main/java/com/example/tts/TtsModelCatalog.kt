package com.example.tts

import androidx.compose.runtime.Immutable
import com.example.util.VoiceLocale

enum class TtsVoiceGender {
    MALE,
    FEMALE
}

@Immutable
data class TtsModelSpec(
    val id: String,
    val locale: VoiceLocale,
    val gender: TtsVoiceGender,
    val nameFa: String,
    val nameEn: String,
    val shortVoiceNameFa: String,
    val shortVoiceNameEn: String,
    val descriptionFa: String,
    val descriptionEn: String,
    val styleLabelFa: String,
    val styleLabelEn: String,
    val qualityLabelFa: String,
    val qualityLabelEn: String,
    val sizeMb: Int,
    val downloadUrl: String,
    val isRecommended: Boolean = false
)

/**
 * Curated catalog of free, open-source Piper VITS neural Text-to-Speech models packaged
 * by the Next-gen Kaldi (k2-fsa/sherpa-onnx) project.
 * Runs 100% offline on-device via Sherpa-ONNX with zero dependency on Android's system TTS.
 */
object TtsModelCatalog {

    const val DEFAULT_PERSIAN_MODEL_ID = "vits-piper-fa_IR-amir-medium"
    const val DEFAULT_ENGLISH_MODEL_ID = "vits-piper-en_US-lessac-medium"

    private const val SHERPA_TTS_BASE_URL =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models"

    val models: List<TtsModelSpec> = listOf(
        // --- Persian (fa_IR) Neural Voices ---
        TtsModelSpec(
            id = "vits-piper-fa_IR-amir-medium",
            locale = VoiceLocale.PERSIAN,
            gender = TtsVoiceGender.MALE,
            nameFa = "امیر — فارسی طبیعی و شفاف",
            nameEn = "Amir — Natural Persian",
            shortVoiceNameFa = "امیر",
            shortVoiceNameEn = "Amir",
            descriptionFa = "بهترین مدل عصبی فارسی برای خواندن پیامک؛ تلفظ روان، واضح و بسیار نزدیک به صدای انسان.",
            descriptionEn = "Best all-round Persian neural voice with crisp pronunciation and natural cadence.",
            styleLabelFa = "استاندارد و روان",
            styleLabelEn = "Natural & clear",
            qualityLabelFa = "کیفیت عالی (VITS)",
            qualityLabelEn = "Studio VITS",
            sizeMb = 63,
            downloadUrl = "$SHERPA_TTS_BASE_URL/vits-piper-fa_IR-amir-medium.tar.bz2",
            isRecommended = true
        ),
        TtsModelSpec(
            id = "vits-piper-fa_IR-gyro-medium",
            locale = VoiceLocale.PERSIAN,
            gender = TtsVoiceGender.MALE,
            nameFa = "جایرو — فارسی محاوره‌ای و نرم",
            nameEn = "Gyro — Smooth Conversational Persian",
            shortVoiceNameFa = "جایرو",
            shortVoiceNameEn = "Gyro",
            descriptionFa = "لحن گرم، دوستانه و مدرن؛ بسیار مناسب برای پیامک‌های شخصی و روزمره.",
            descriptionEn = "Warm, modern conversational Persian voice ideal for personal everyday SMS.",
            styleLabelFa = "محاوره‌ای و گرم",
            styleLabelEn = "Warm & casual",
            qualityLabelFa = "کیفیت عالی (VITS)",
            qualityLabelEn = "Studio VITS",
            sizeMb = 63,
            downloadUrl = "$SHERPA_TTS_BASE_URL/vits-piper-fa_IR-gyro-medium.tar.bz2",
            isRecommended = false
        ),
        TtsModelSpec(
            id = "vits-piper-fa_IR-ganji-medium",
            locale = VoiceLocale.PERSIAN,
            gender = TtsVoiceGender.MALE,
            nameFa = "گنجی — فارسی رسمی و خبری",
            nameEn = "Ganji — Formal Broadcast Persian",
            shortVoiceNameFa = "گنجی",
            shortVoiceNameEn = "Ganji",
            descriptionFa = "صدای محکم، جدی و خبری؛ عالی برای خواندن پیامک‌های بانکی، اداری و اطلاع‌رسانی.",
            descriptionEn = "Crisp broadcast-style Persian voice great for banking, official, and alert messages.",
            styleLabelFa = "رسمی و خبری",
            styleLabelEn = "Formal & crisp",
            qualityLabelFa = "کیفیت عالی (VITS)",
            qualityLabelEn = "Studio VITS",
            sizeMb = 63,
            downloadUrl = "$SHERPA_TTS_BASE_URL/vits-piper-fa_IR-ganji-medium.tar.bz2",
            isRecommended = false
        ),
        TtsModelSpec(
            id = "vits-piper-fa_IR-ganji_adabi-medium",
            locale = VoiceLocale.PERSIAN,
            gender = TtsVoiceGender.MALE,
            nameFa = "گنجی ادبی — فارسی کتابی و پراحساس",
            nameEn = "Ganji Adabi — Literary Persian",
            shortVoiceNameFa = "گنجی ادبی",
            shortVoiceNameEn = "Ganji Adabi",
            descriptionFa = "نسخه ادبی و آرام‌تر مدل گنجی با لحن کتابی، مناسب متن‌های طولانی و رسمی.",
            descriptionEn = "Expressive literary variant with measured pacing for long-form Persian text.",
            styleLabelFa = "ادبی و آرام",
            styleLabelEn = "Literary & calm",
            qualityLabelFa = "کیفیت عالی (VITS)",
            qualityLabelEn = "Studio VITS",
            sizeMb = 63,
            downloadUrl = "$SHERPA_TTS_BASE_URL/vits-piper-fa_IR-ganji_adabi-medium.tar.bz2",
            isRecommended = false
        ),
        TtsModelSpec(
            id = "vits-piper-fa_IR-reza_ibrahim-medium",
            locale = VoiceLocale.PERSIAN,
            gender = TtsVoiceGender.MALE,
            nameFa = "رضا ابراهیم — فارسی شمرده و دقیق",
            nameEn = "Reza Ibrahim — Articulate Persian",
            shortVoiceNameFa = "رضا ابراهیم",
            shortVoiceNameEn = "Reza Ibrahim",
            descriptionFa = "بیان بسیار شمرده و رسا برای درک دقیق کلمات و اعداد در محیط‌های شلوغ.",
            descriptionEn = "Highly articulate Persian voice with distinct enunciation for noisy environments.",
            styleLabelFa = "شمرده و رسا",
            styleLabelEn = "Articulate",
            qualityLabelFa = "کیفیت عالی (VITS)",
            qualityLabelEn = "Studio VITS",
            sizeMb = 63,
            downloadUrl = "$SHERPA_TTS_BASE_URL/vits-piper-fa_IR-reza_ibrahim-medium.tar.bz2",
            isRecommended = false
        ),

        // --- English (en_US) Neural Voices ---
        TtsModelSpec(
            id = "vits-piper-en_US-lessac-medium",
            locale = VoiceLocale.ENGLISH,
            gender = TtsVoiceGender.FEMALE,
            nameFa = "لساک (Lessac) — انگلیسی طبیعی",
            nameEn = "Lessac — US Natural Studio",
            shortVoiceNameFa = "Lessac",
            shortVoiceNameEn = "Lessac",
            descriptionFa = "مدل محبوب و بسیار طبیعی انگلیسی آمریکایی با صدای شفاف و متعادل.",
            descriptionEn = "Clean, natural-sounding US English voice widely praised for clarity and balance.",
            styleLabelFa = "طبیعی و شفاف",
            styleLabelEn = "Natural & clear",
            qualityLabelFa = "کیفیت عالی (VITS)",
            qualityLabelEn = "Studio VITS",
            sizeMb = 63,
            downloadUrl = "$SHERPA_TTS_BASE_URL/vits-piper-en_US-lessac-medium.tar.bz2",
            isRecommended = true
        ),
        TtsModelSpec(
            id = "vits-piper-en_US-amy-medium",
            locale = VoiceLocale.ENGLISH,
            gender = TtsVoiceGender.FEMALE,
            nameFa = "اِیمی (Amy) — انگلیسی گرم و صمیمی",
            nameEn = "Amy — US Warm Female",
            shortVoiceNameFa = "Amy",
            shortVoiceNameEn = "Amy",
            descriptionFa = "صدای زنانه گرم و روان برای پیامک‌های انگلیسی.",
            descriptionEn = "Friendly, expressive US English female voice tuned for everyday messages.",
            styleLabelFa = "گرم و صمیمی",
            styleLabelEn = "Warm female",
            qualityLabelFa = "کیفیت عالی (VITS)",
            qualityLabelEn = "Studio VITS",
            sizeMb = 63,
            downloadUrl = "$SHERPA_TTS_BASE_URL/vits-piper-en_US-amy-medium.tar.bz2",
            isRecommended = false
        ),
        TtsModelSpec(
            id = "vits-piper-en_US-ryan-medium",
            locale = VoiceLocale.ENGLISH,
            gender = TtsVoiceGender.MALE,
            nameFa = "رایان (Ryan) — انگلیسی مردانه استودیویی",
            nameEn = "Ryan — US Male Studio",
            shortVoiceNameFa = "Ryan",
            shortVoiceNameEn = "Ryan",
            descriptionFa = "صدای مردانه عمیق و حرفه‌ای برای خواندن پیامک‌ها و کدهای انگلیسی.",
            descriptionEn = "Deep, clear US English male voice with studio-grade articulation.",
            styleLabelFa = "مردانه و حرفه‌ای",
            styleLabelEn = "Deep male",
            qualityLabelFa = "کیفیت عالی (VITS)",
            qualityLabelEn = "Studio VITS",
            sizeMb = 63,
            downloadUrl = "$SHERPA_TTS_BASE_URL/vits-piper-en_US-ryan-medium.tar.bz2",
            isRecommended = false
        )
    )

    fun findById(id: String): TtsModelSpec? = models.firstOrNull { it.id == id }

    fun modelsForLocale(locale: VoiceLocale): List<TtsModelSpec> =
        models.filter { it.locale == locale }

    fun recommendedForLocale(locale: VoiceLocale): TtsModelSpec =
        modelsForLocale(locale).firstOrNull { it.isRecommended } ?: modelsForLocale(locale).first()
}
