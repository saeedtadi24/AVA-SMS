package com.example.tts

import androidx.compose.runtime.Immutable
import com.example.model.TtsVoiceGenderPreference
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
    val fallbackDownloadUrl: String? = null,
    val isRecommended: Boolean = false
)

/**
 * Curated catalog of free, open-source Piper / Mimic3 VITS neural Text-to-Speech models
 * packaged by the Next-gen Kaldi (k2-fsa/sherpa-onnx) project.
 * Includes both Female and Male natural Persian & English voices running 100% offline.
 */
object TtsModelCatalog {

    const val DEFAULT_PERSIAN_MODEL_ID = "vits-piper-fa_IR-gyro-medium"
    const val DEFAULT_PERSIAN_FEMALE_MODEL_ID = "vits-piper-fa-haaniye_low"
    const val DEFAULT_ENGLISH_MODEL_ID = "vits-piper-en_US-lessac-medium"

    private const val SHERPA_TTS_BASE_URL =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models"

    val models: List<TtsModelSpec> = listOf(
        // --- Persian (fa_IR) Neural Voices (Conversational, Female & Male) ---
        TtsModelSpec(
            id = "vits-piper-fa_IR-gyro-medium",
            locale = VoiceLocale.PERSIAN,
            gender = TtsVoiceGender.MALE,
            nameFa = "جایرو — فارسی محاوره‌ای و صمیمی",
            nameEn = "Gyro — Conversational Persian (Male)",
            shortVoiceNameFa = "جایرو",
            shortVoiceNameEn = "Gyro",
            descriptionFa = "طبیعی‌ترین و گرم‌ترین صدای فارسی نزدیک به لحن روزمره و محاوره‌ای برای خواندن پیامک‌های شخصی و روزانه.",
            descriptionEn = "Warmest, most natural everyday conversational Persian male voice for daily SMS.",
            styleLabelFa = "محاوره‌ای و صمیمی",
            styleLabelEn = "Conversational & warm",
            qualityLabelFa = "کیفیت عالی (VITS)",
            qualityLabelEn = "Studio VITS",
            sizeMb = 63,
            downloadUrl = "$SHERPA_TTS_BASE_URL/vits-piper-fa_IR-gyro-medium.tar.bz2",
            isRecommended = true
        ),
        TtsModelSpec(
            id = "vits-piper-fa-haaniye_low",
            locale = VoiceLocale.PERSIAN,
            gender = TtsVoiceGender.FEMALE,
            nameFa = "هانیه — فارسی زنانه و ملایم",
            nameEn = "Haaniye — Persian Female Voice",
            shortVoiceNameFa = "هانیه",
            shortVoiceNameEn = "Haaniye",
            descriptionFa = "صدای زنانه فارسی روان و خوش‌آهنگ؛ مناسب برای علاقه‌مندان به گوینده خانم در خواندن پیامک‌های فارسی.",
            descriptionEn = "Natural Persian female voice for users who prefer a gentle female reader.",
            styleLabelFa = "زنانه و ملایم",
            styleLabelEn = "Gentle female",
            qualityLabelFa = "عصبی سبک (VITS)",
            qualityLabelEn = "Compact VITS",
            sizeMb = 58,
            downloadUrl = "$SHERPA_TTS_BASE_URL/vits-piper-fa-haaniye_low.tar.bz2",
            fallbackDownloadUrl = "$SHERPA_TTS_BASE_URL/vits-mimic3-fa-haaniye_low.tar.bz2",
            isRecommended = true
        ),
        TtsModelSpec(
            id = "vits-piper-fa_IR-amir-medium",
            locale = VoiceLocale.PERSIAN,
            gender = TtsVoiceGender.MALE,
            nameFa = "امیر — فارسی استاندارد و شفاف",
            nameEn = "Amir — Clear Natural Persian (Male)",
            shortVoiceNameFa = "امیر",
            shortVoiceNameEn = "Amir",
            descriptionFa = "صدای مردانه متعادل، شفاف و بسیار نزدیک به انسان برای خواندن انواع پیامک‌های فارسی.",
            descriptionEn = "Balanced, crisp Persian male voice with natural cadence for all message types.",
            styleLabelFa = "استاندارد و روان",
            styleLabelEn = "Natural & clear",
            qualityLabelFa = "کیفیت عالی (VITS)",
            qualityLabelEn = "Studio VITS",
            sizeMb = 63,
            downloadUrl = "$SHERPA_TTS_BASE_URL/vits-piper-fa_IR-amir-medium.tar.bz2",
            isRecommended = false
        ),
        TtsModelSpec(
            id = "vits-piper-fa_IR-ganji-medium",
            locale = VoiceLocale.PERSIAN,
            gender = TtsVoiceGender.MALE,
            nameFa = "گنجی — فارسی رسمی و خبری",
            nameEn = "Ganji — Formal Broadcast Persian (Male)",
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
            nameFa = "گنجی ادبی — فارسی آرام و روایی",
            nameEn = "Ganji Adabi — Calm Literary Persian (Male)",
            shortVoiceNameFa = "گنجی ادبی",
            shortVoiceNameEn = "Ganji Adabi",
            descriptionFa = "نسخه آرام‌تر و روایی با لحن کتابی، مناسب متن‌های طولانی و خوانش آرام.",
            descriptionEn = "Expressive calm literary variant with measured pacing for long-form Persian text.",
            styleLabelFa = "آرام و روایی",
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
            nameEn = "Reza Ibrahim — Articulate Persian (Male)",
            shortVoiceNameFa = "رضا ابراهیم",
            shortVoiceNameEn = "Reza Ibrahim",
            descriptionFa = "بیان بسیار شمرده و رسا برای درک دقیق کلمات، تاریخ‌ها و اعداد در محیط‌های شلوغ.",
            descriptionEn = "Highly articulate Persian voice with distinct enunciation for noisy environments.",
            styleLabelFa = "شمرده و رسا",
            styleLabelEn = "Articulate",
            qualityLabelFa = "کیفیت عالی (VITS)",
            qualityLabelEn = "Studio VITS",
            sizeMb = 63,
            downloadUrl = "$SHERPA_TTS_BASE_URL/vits-piper-fa_IR-reza_ibrahim-medium.tar.bz2",
            isRecommended = false
        ),

        // --- English (en_US) Neural Voices (Female & Male) ---
        TtsModelSpec(
            id = "vits-piper-en_US-lessac-medium",
            locale = VoiceLocale.ENGLISH,
            gender = TtsVoiceGender.FEMALE,
            nameFa = "لساک (Lessac) — انگلیسی زنانه طبیعی",
            nameEn = "Lessac — US Natural Female",
            shortVoiceNameFa = "Lessac",
            shortVoiceNameEn = "Lessac",
            descriptionFa = "مدل محبوب و بسیار طبیعی زنانه انگلیسی آمریکایی با صدای شفاف و متعادل.",
            descriptionEn = "Clean, natural-sounding US English female voice widely praised for clarity and balance.",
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
            nameFa = "اِیمی (Amy) — انگلیسی زنانه صمیمی",
            nameEn = "Amy — US Warm Female",
            shortVoiceNameFa = "Amy",
            shortVoiceNameEn = "Amy",
            descriptionFa = "صدای زنانه گرم، محاوره‌ای و روان برای پیامک‌های انگلیسی.",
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
            isRecommended = true
        )
    )

    fun findById(id: String): TtsModelSpec? = models.firstOrNull { it.id == id }

    fun modelsForLocale(locale: VoiceLocale): List<TtsModelSpec> =
        models.filter { it.locale == locale }

    fun recommendedForLocale(
        locale: VoiceLocale,
        genderPreference: TtsVoiceGenderPreference = TtsVoiceGenderPreference.AUTO
    ): TtsModelSpec {
        val byLocale = modelsForLocale(locale)
        val targetGender = when (genderPreference) {
            TtsVoiceGenderPreference.FEMALE -> TtsVoiceGender.FEMALE
            TtsVoiceGenderPreference.MALE -> TtsVoiceGender.MALE
            TtsVoiceGenderPreference.AUTO -> null
        }
        if (targetGender != null) {
            byLocale.firstOrNull { it.gender == targetGender && it.isRecommended }?.let { return it }
            byLocale.firstOrNull { it.gender == targetGender }?.let { return it }
        }
        return byLocale.firstOrNull { it.isRecommended } ?: byLocale.first()
    }
}
