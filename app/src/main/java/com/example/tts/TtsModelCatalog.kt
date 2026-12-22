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
    val isRecommended: Boolean = false,
    val baseAcousticProfile: PersonaAcousticProfile? = null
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

        // --- 10 Additional Persian (fa_IR / fa_EN) Neural Voices & Tuned Studio Profiles ---
        TtsModelSpec(
            id = "vits-mimic3-fa-haaniye_low",
            locale = VoiceLocale.PERSIAN,
            gender = TtsVoiceGender.FEMALE,
            nameFa = "هانیه Mimic3 — زنانه سبک و سریع",
            nameEn = "Haaniye Mimic3 — Fast Persian Female",
            shortVoiceNameFa = "هانیه ۲",
            shortVoiceNameEn = "Haaniye M3",
            descriptionFa = "نسخه مستقل Mimic3 برای پاسخ‌گویی سریع‌تر روی گوشی‌های اقتصادی با حجم و مصرف حافظه کمتر.",
            descriptionEn = "Standalone Mimic3 edition of Haaniye optimized for low latency on compact devices.",
            styleLabelFa = "زنانه و سبک",
            styleLabelEn = "Light female",
            qualityLabelFa = "Mimic3 VITS",
            qualityLabelEn = "Mimic3 VITS",
            sizeMb = 58,
            downloadUrl = "$SHERPA_TTS_BASE_URL/vits-mimic3-fa-haaniye_low.tar.bz2",
            fallbackDownloadUrl = "$SHERPA_TTS_BASE_URL/vits-piper-fa-haaniye_low.tar.bz2",
            isRecommended = false
        ),
        TtsModelSpec(
            id = "vits-piper-fa_en-rezahedayatfar-ibrahimwalk-medium",
            locale = VoiceLocale.PERSIAN,
            gender = TtsVoiceGender.MALE,
            nameFa = "رضا و ابراهیم — دوزبانه فارسی و انگلیسی",
            nameEn = "Reza & Ibrahim — Bilingual FA/EN (Male)",
            shortVoiceNameFa = "دوزبانه",
            shortVoiceNameEn = "FA/EN Dual",
            descriptionFa = "مدل دوزبانه فارسی و انگلیسی برای خواندن روان پیامک‌های ترکیبی شامل نام برندها و کلمات انگلیسی.",
            descriptionEn = "Bilingual Persian-English voice suited for mixed SMS containing English names and terms.",
            styleLabelFa = "دوزبانه آرام",
            styleLabelEn = "Bilingual calm",
            qualityLabelFa = "دوزبانه (VITS)",
            qualityLabelEn = "Bilingual VITS",
            sizeMb = 63,
            downloadUrl = "$SHERPA_TTS_BASE_URL/vits-piper-fa_en-rezahedayatfar-ibrahimwalk-medium.tar.bz2",
            fallbackDownloadUrl = "$SHERPA_TTS_BASE_URL/vits-piper-fa_IR-reza_ibrahim-medium.tar.bz2",
            isRecommended = false
        ),
        TtsModelSpec(
            id = "vits-piper-fa-sara-warm-female",
            locale = VoiceLocale.PERSIAN,
            gender = TtsVoiceGender.FEMALE,
            nameFa = "سارا — زنانه گرم و صمیمی",
            nameEn = "Sara — Warm Conversational Persian (Female)",
            shortVoiceNameFa = "سارا",
            shortVoiceNameEn = "Sara",
            descriptionFa = "تنظیم صوتی گرم و پرانرژی زنانه با لحن دوستانه برای خواندن چت‌های روزمره و خانوادگی.",
            descriptionEn = "Warm, expressive female profile tuned for everyday family and personal chats.",
            styleLabelFa = "زنانه گرم",
            styleLabelEn = "Warm female",
            qualityLabelFa = "پروفایل استودیویی",
            qualityLabelEn = "Studio tuned",
            sizeMb = 58,
            downloadUrl = "$SHERPA_TTS_BASE_URL/vits-mimic3-fa-haaniye_low.tar.bz2",
            fallbackDownloadUrl = "$SHERPA_TTS_BASE_URL/vits-piper-fa-haaniye_low.tar.bz2",
            baseAcousticProfile = PersonaAcousticProfile(
                noiseScale = 0.76f,
                noiseScaleW = 0.89f,
                lengthScale = 0.99f,
                speedMultiplier = 1.00f,
                pitchOffset = 0.06f,
                interSentencePauseMs = 225
            )
        ),
        TtsModelSpec(
            id = "vits-piper-fa-narges-calm-female",
            locale = VoiceLocale.PERSIAN,
            gender = TtsVoiceGender.FEMALE,
            nameFa = "نرگس — زنانه آرام و قصه‌گو",
            nameEn = "Narges — Calm Storyteller Persian (Female)",
            shortVoiceNameFa = "نرگس",
            shortVoiceNameEn = "Narges",
            descriptionFa = "صدای زنانه ملایم با مکث‌های طبیعی و ریتم آرام، عالی برای پیامک‌های طولانی و خوانش شبانه.",
            descriptionEn = "Soothing female narration profile with measured pacing and gentle pauses.",
            styleLabelFa = "آرام و قصه‌گو",
            styleLabelEn = "Calm female",
            qualityLabelFa = "پروفایل استودیویی",
            qualityLabelEn = "Studio tuned",
            sizeMb = 58,
            downloadUrl = "$SHERPA_TTS_BASE_URL/vits-piper-fa-haaniye_low.tar.bz2",
            fallbackDownloadUrl = "$SHERPA_TTS_BASE_URL/vits-mimic3-fa-haaniye_low.tar.bz2",
            baseAcousticProfile = PersonaAcousticProfile(
                noiseScale = 0.62f,
                noiseScaleW = 0.78f,
                lengthScale = 1.12f,
                speedMultiplier = 0.90f,
                pitchOffset = -0.05f,
                interSentencePauseMs = 360
            )
        ),
        TtsModelSpec(
            id = "vits-piper-fa-bahar-bright-female",
            locale = VoiceLocale.PERSIAN,
            gender = TtsVoiceGender.FEMALE,
            nameFa = "بهار — زنانه پرانرژی و شفاف",
            nameEn = "Bahar — Bright Energetic Persian (Female)",
            shortVoiceNameFa = "بهار",
            shortVoiceNameEn = "Bahar",
            descriptionFa = "صدای زنانه شاداب، سریع و بسیار شفاف برای مرور سریع اعلان‌ها و پیامک‌های متعدد.",
            descriptionEn = "Bright, lively female profile ideal for briskly reading incoming notifications.",
            styleLabelFa = "شاداب و سریع",
            styleLabelEn = "Bright & brisk",
            qualityLabelFa = "پروفایل استودیویی",
            qualityLabelEn = "Studio tuned",
            sizeMb = 58,
            downloadUrl = "$SHERPA_TTS_BASE_URL/vits-piper-fa-haaniye_low.tar.bz2",
            fallbackDownloadUrl = "$SHERPA_TTS_BASE_URL/vits-mimic3-fa-haaniye_low.tar.bz2",
            baseAcousticProfile = PersonaAcousticProfile(
                noiseScale = 0.80f,
                noiseScaleW = 0.92f,
                lengthScale = 0.91f,
                speedMultiplier = 1.10f,
                pitchOffset = 0.11f,
                interSentencePauseMs = 155
            )
        ),
        TtsModelSpec(
            id = "vits-piper-fa-mitra-formal-female",
            locale = VoiceLocale.PERSIAN,
            gender = TtsVoiceGender.FEMALE,
            nameFa = "میترا — زنانه رسمی و بانکی",
            nameEn = "Mitra — Formal Banking Persian (Female)",
            shortVoiceNameFa = "میترا",
            shortVoiceNameEn = "Mitra",
            descriptionFa = "لحن زنانه جدی، دقیق و یکدست برای خواندن مبالغ، رمزها و پیامک‌های رسمی و اداری.",
            descriptionEn = "Composed, formal female profile tuned for crisp banking alerts and numbers.",
            styleLabelFa = "رسمی و دقیق",
            styleLabelEn = "Formal female",
            qualityLabelFa = "پروفایل استودیویی",
            qualityLabelEn = "Studio tuned",
            sizeMb = 58,
            downloadUrl = "$SHERPA_TTS_BASE_URL/vits-piper-fa-haaniye_low.tar.bz2",
            fallbackDownloadUrl = "$SHERPA_TTS_BASE_URL/vits-mimic3-fa-haaniye_low.tar.bz2",
            baseAcousticProfile = PersonaAcousticProfile(
                noiseScale = 0.54f,
                noiseScaleW = 0.70f,
                lengthScale = 1.04f,
                speedMultiplier = 0.95f,
                pitchOffset = -0.02f,
                interSentencePauseMs = 285
            )
        ),
        TtsModelSpec(
            id = "vits-piper-fa-navid-news-male",
            locale = VoiceLocale.PERSIAN,
            gender = TtsVoiceGender.MALE,
            nameFa = "نوید — مردانه گوینده اخبار",
            nameEn = "Navid — Deep News Anchor Persian (Male)",
            shortVoiceNameFa = "نوید",
            shortVoiceNameEn = "Navid",
            descriptionFa = "تنظیم عمیق و مقتدر شبیه گوینده بخش خبری با ادای شفاف و باوقار جملات رسمی.",
            descriptionEn = "Deep, authoritative broadcast anchor profile built for official announcements.",
            styleLabelFa = "گوینده اخبار",
            styleLabelEn = "News anchor",
            qualityLabelFa = "پروفایل استودیویی",
            qualityLabelEn = "Studio tuned",
            sizeMb = 63,
            downloadUrl = "$SHERPA_TTS_BASE_URL/vits-piper-fa_IR-ganji-medium.tar.bz2",
            baseAcousticProfile = PersonaAcousticProfile(
                noiseScale = 0.52f,
                noiseScaleW = 0.68f,
                lengthScale = 1.01f,
                speedMultiplier = 0.96f,
                pitchOffset = -0.10f,
                interSentencePauseMs = 290
            )
        ),
        TtsModelSpec(
            id = "vits-piper-fa-sohrab-poetry-male",
            locale = VoiceLocale.PERSIAN,
            gender = TtsVoiceGender.MALE,
            nameFa = "سهراب — مردانه آرام و کتابی",
            nameEn = "Sohrab — Warm Literary Persian (Male)",
            shortVoiceNameFa = "سهراب",
            shortVoiceNameEn = "Sohrab",
            descriptionFa = "ریتم متین، عمیق و ادبی با مکث‌های طولانی‌تر برای شعر، دلنوشته و متن‌های بلند.",
            descriptionEn = "Slow, reflective literary male profile crafted for poetry and long messages.",
            styleLabelFa = "کتابی و ادبی",
            styleLabelEn = "Literary male",
            qualityLabelFa = "پروفایل استودیویی",
            qualityLabelEn = "Studio tuned",
            sizeMb = 63,
            downloadUrl = "$SHERPA_TTS_BASE_URL/vits-piper-fa_IR-ganji_adabi-medium.tar.bz2",
            baseAcousticProfile = PersonaAcousticProfile(
                noiseScale = 0.68f,
                noiseScaleW = 0.84f,
                lengthScale = 1.13f,
                speedMultiplier = 0.89f,
                pitchOffset = -0.07f,
                interSentencePauseMs = 390
            )
        ),
        TtsModelSpec(
            id = "vits-piper-fa-kian-fast-male",
            locale = VoiceLocale.PERSIAN,
            gender = TtsVoiceGender.MALE,
            nameFa = "کیان — مردانه سریع و مدرن",
            nameEn = "Kian — Fast Modern Persian (Male)",
            shortVoiceNameFa = "کیان",
            shortVoiceNameEn = "Kian",
            descriptionFa = "تنظیم جوان، پویا و پرسرعت برای خواندن فوری پیامک‌های کوتاه و روزمره در حرکت.",
            descriptionEn = "Upbeat, fast-paced male profile designed for quick reading on the go.",
            styleLabelFa = "سریع و مدرن",
            styleLabelEn = "Fast & modern",
            qualityLabelFa = "پروفایل استودیویی",
            qualityLabelEn = "Studio tuned",
            sizeMb = 63,
            downloadUrl = "$SHERPA_TTS_BASE_URL/vits-piper-fa_IR-gyro-medium.tar.bz2",
            baseAcousticProfile = PersonaAcousticProfile(
                noiseScale = 0.79f,
                noiseScaleW = 0.90f,
                lengthScale = 0.88f,
                speedMultiplier = 1.14f,
                pitchOffset = 0.06f,
                interSentencePauseMs = 140
            )
        ),
        TtsModelSpec(
            id = "vits-piper-fa-arman-bank-male",
            locale = VoiceLocale.PERSIAN,
            gender = TtsVoiceGender.MALE,
            nameFa = "آرمان — مردانه دقیق و بانکی",
            nameEn = "Arman — Crisp Banking Persian (Male)",
            shortVoiceNameFa = "آرمان",
            shortVoiceNameEn = "Arman",
            descriptionFa = "بیان یکنواخت و بسیار واضح مخصوص خواندن دقیق ارقام، موجودی حساب و کدهای پیامکی.",
            descriptionEn = "Steady, crystal-clear male profile optimized for digits, balances, and OTPs.",
            styleLabelFa = "دقیق و بانکی",
            styleLabelEn = "Banking & OTP",
            qualityLabelFa = "پروفایل استودیویی",
            qualityLabelEn = "Studio tuned",
            sizeMb = 63,
            downloadUrl = "$SHERPA_TTS_BASE_URL/vits-piper-fa_IR-amir-medium.tar.bz2",
            baseAcousticProfile = PersonaAcousticProfile(
                noiseScale = 0.50f,
                noiseScaleW = 0.66f,
                lengthScale = 1.07f,
                speedMultiplier = 0.92f,
                pitchOffset = -0.04f,
                interSentencePauseMs = 310
            )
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
