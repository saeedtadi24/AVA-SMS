package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.BankCurrencyUnit
import com.example.model.SwipeRowAction
import com.example.model.TtsEngineType
import com.example.model.TtsVoiceGenderPreference
import com.example.model.TtsVoicePersona
import com.example.model.UserPreferences
import com.example.model.VoiceDefaultLocale
import com.example.model.VoiceEngineType
import com.example.tts.TtsModelCatalog
import com.example.voice.VoiceModelCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.Locale

private val Context.avaSmsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ava_sms_preferences"
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("app_language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val DEFAULT_SIM_SUB_ID = intPreferencesKey("default_sim_sub_id")
        val VOICE_ENGINE_TYPE = stringPreferencesKey("voice_engine_type")
        val ACTIVE_PERSIAN_MODEL_ID = stringPreferencesKey("active_persian_model_id")
        val ACTIVE_ENGLISH_MODEL_ID = stringPreferencesKey("active_english_model_id")
        val DEFAULT_VOICE_LOCALE = stringPreferencesKey("default_voice_locale")
        val TTS_ENGINE_TYPE = stringPreferencesKey("tts_engine_type")
        val ACTIVE_TTS_PERSIAN_MODEL_ID = stringPreferencesKey("active_tts_persian_model_id")
        val ACTIVE_TTS_ENGLISH_MODEL_ID = stringPreferencesKey("active_tts_english_model_id")
        val TTS_SPEECH_RATE = floatPreferencesKey("tts_speech_rate")
        val TTS_SPEECH_PITCH = floatPreferencesKey("tts_speech_pitch")
        val TTS_VOICE_GENDER = stringPreferencesKey("tts_voice_gender")
        val TTS_VOICE_PERSONA = stringPreferencesKey("tts_voice_persona")
        val TTS_CONVERSATIONAL_MODE = booleanPreferencesKey("tts_conversational_mode")
        val MESSAGE_TEXT_SCALE = floatPreferencesKey("message_text_scale")
        val NOTIFICATION_LOCK_SCREEN_PRIVACY = booleanPreferencesKey("notification_lock_screen_privacy")
        val SWIPE_START_TO_END_ACTION = stringPreferencesKey("swipe_start_to_end_action")
        val SWIPE_END_TO_START_ACTION = stringPreferencesKey("swipe_end_to_start_action")
        val BANK_CURRENCY_UNIT = stringPreferencesKey("bank_currency_unit")
        val IGNORED_BANK_MESSAGE_IDS = stringSetPreferencesKey("ignored_bank_message_ids")
        val IGNORED_BANK_SENDERS = stringSetPreferencesKey("ignored_bank_senders")
        val TRASH_AUTO_DELETE_ENABLED = booleanPreferencesKey("trash_auto_delete_enabled")
        val TRASH_RETENTION_DAYS = intPreferencesKey("trash_retention_days")
        val PREVIOUS_DEFAULT_SMS_PACKAGE = stringPreferencesKey("previous_default_sms_package")
        val GOOGLE_MESSAGES_MIGRATION_HANDLED = booleanPreferencesKey("google_messages_migration_handled")
        val APP_ICON_BADGE_ENABLED = booleanPreferencesKey("app_icon_badge_enabled")
        val APP_BIOMETRIC_LOCK_ENABLED = booleanPreferencesKey("app_biometric_lock_enabled")
        val APP_LOCK_HIDE_ALL_NOTIFICATIONS = booleanPreferencesKey("app_lock_hide_all_notifications")
        val APP_LOCK_AUTO_LOCK_TIMEOUT_SEC = intPreferencesKey("app_lock_auto_lock_timeout_sec")
        val LOCKED_CONVERSATION_KEYS = stringSetPreferencesKey("locked_conversation_keys")
    }

    val preferencesFlow: Flow<UserPreferences> = context.avaSmsDataStore.data.map { prefs ->
        val language = prefs[Keys.LANGUAGE]?.let { name ->
            runCatching { AppLanguage.valueOf(name) }.getOrDefault(AppLanguage.PERSIAN)
        } ?: AppLanguage.PERSIAN

        val themeMode = prefs[Keys.THEME_MODE]?.let { name ->
            runCatching { AppThemeMode.valueOf(name) }.getOrDefault(AppThemeMode.SYSTEM)
        } ?: AppThemeMode.SYSTEM

        val voiceEngine = prefs[Keys.VOICE_ENGINE_TYPE]?.let { name ->
            runCatching { VoiceEngineType.valueOf(name) }.getOrDefault(VoiceEngineType.TELEGRAM_TINY_ASR)
        } ?: VoiceEngineType.TELEGRAM_TINY_ASR

        val defaultVoiceLocale = prefs[Keys.DEFAULT_VOICE_LOCALE]?.let { name ->
            runCatching { VoiceDefaultLocale.valueOf(name) }.getOrDefault(VoiceDefaultLocale.FOLLOW_APP)
        } ?: VoiceDefaultLocale.FOLLOW_APP

        val ttsEngine = prefs[Keys.TTS_ENGINE_TYPE]?.let { name ->
            runCatching { TtsEngineType.valueOf(name) }.getOrDefault(TtsEngineType.NEURAL_OFFLINE)
        } ?: TtsEngineType.NEURAL_OFFLINE

        val ttsVoiceGender = prefs[Keys.TTS_VOICE_GENDER]?.let { name ->
            runCatching { TtsVoiceGenderPreference.valueOf(name) }.getOrDefault(TtsVoiceGenderPreference.AUTO)
        } ?: TtsVoiceGenderPreference.AUTO

        val ttsVoicePersona = prefs[Keys.TTS_VOICE_PERSONA]?.let { name ->
            runCatching { TtsVoicePersona.valueOf(name) }.getOrDefault(TtsVoicePersona.CONVERSATIONAL)
        } ?: TtsVoicePersona.CONVERSATIONAL

        val swipeStartToEnd = prefs[Keys.SWIPE_START_TO_END_ACTION]?.let { name ->
            runCatching { SwipeRowAction.valueOf(name) }.getOrDefault(SwipeRowAction.ARCHIVE)
        } ?: SwipeRowAction.ARCHIVE

        val swipeEndToStart = prefs[Keys.SWIPE_END_TO_START_ACTION]?.let { name ->
            runCatching { SwipeRowAction.valueOf(name) }.getOrDefault(SwipeRowAction.DELETE)
        } ?: SwipeRowAction.DELETE

        val bankCurrencyUnit = prefs[Keys.BANK_CURRENCY_UNIT]?.let { name ->
            runCatching { BankCurrencyUnit.valueOf(name) }.getOrDefault(BankCurrencyUnit.TOMAN)
        } ?: BankCurrencyUnit.TOMAN

        val ignoredBankMessageIds = prefs[Keys.IGNORED_BANK_MESSAGE_IDS]
            ?.mapNotNull { it.toLongOrNull() }
            ?.toSet()
            ?: emptySet()

        val ignoredBankSenders = prefs[Keys.IGNORED_BANK_SENDERS]
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            ?: emptySet()

        UserPreferences(
            language = language,
            themeMode = themeMode,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            defaultSimSubscriptionId = prefs[Keys.DEFAULT_SIM_SUB_ID] ?: -1,
            voiceEngineType = voiceEngine,
            activePersianModelId = prefs[Keys.ACTIVE_PERSIAN_MODEL_ID]
                ?: VoiceModelCatalog.DEFAULT_PERSIAN_MODEL_ID,
            activeEnglishModelId = prefs[Keys.ACTIVE_ENGLISH_MODEL_ID]
                ?: VoiceModelCatalog.DEFAULT_ENGLISH_MODEL_ID,
            defaultVoiceLocale = defaultVoiceLocale,
            ttsEngineType = ttsEngine,
            activeTtsPersianModelId = prefs[Keys.ACTIVE_TTS_PERSIAN_MODEL_ID]
                ?: TtsModelCatalog.DEFAULT_PERSIAN_MODEL_ID,
            activeTtsEnglishModelId = prefs[Keys.ACTIVE_TTS_ENGLISH_MODEL_ID]
                ?: TtsModelCatalog.DEFAULT_ENGLISH_MODEL_ID,
            ttsSpeechRate = (prefs[Keys.TTS_SPEECH_RATE] ?: 1.0f).coerceIn(0.5f, 2.0f),
            ttsSpeechPitch = (prefs[Keys.TTS_SPEECH_PITCH] ?: 1.0f).coerceIn(0.7f, 1.4f),
            ttsVoiceGender = ttsVoiceGender,
            ttsVoicePersona = ttsVoicePersona,
            ttsConversationalMode = prefs[Keys.TTS_CONVERSATIONAL_MODE] ?: true,
            messageTextScale = (prefs[Keys.MESSAGE_TEXT_SCALE] ?: 1.0f).coerceIn(0.75f, 2.0f),
            notificationLockScreenPrivacy = prefs[Keys.NOTIFICATION_LOCK_SCREEN_PRIVACY] ?: false,
            swipeStartToEndAction = swipeStartToEnd,
            swipeEndToStartAction = swipeEndToStart,
            bankCurrencyUnit = bankCurrencyUnit,
            ignoredBankMessageIds = ignoredBankMessageIds,
            ignoredBankSenders = ignoredBankSenders,
            trashAutoDeleteEnabled = prefs[Keys.TRASH_AUTO_DELETE_ENABLED] ?: true,
            trashRetentionDays = (prefs[Keys.TRASH_RETENTION_DAYS] ?: 30).coerceIn(1, 365),
            previousDefaultSmsPackage = prefs[Keys.PREVIOUS_DEFAULT_SMS_PACKAGE].orEmpty(),
            googleMessagesMigrationHandled = prefs[Keys.GOOGLE_MESSAGES_MIGRATION_HANDLED] ?: false,
            appIconBadgeEnabled = prefs[Keys.APP_ICON_BADGE_ENABLED] ?: true,
            appBiometricLockEnabled = prefs[Keys.APP_BIOMETRIC_LOCK_ENABLED] ?: false,
            appLockHideAllNotifications = prefs[Keys.APP_LOCK_HIDE_ALL_NOTIFICATIONS] ?: true,
            appLockAutoLockTimeoutSeconds = (prefs[Keys.APP_LOCK_AUTO_LOCK_TIMEOUT_SEC] ?: 0).coerceIn(0, 300),
            lockedConversationKeys = prefs[Keys.LOCKED_CONVERSATION_KEYS] ?: emptySet()
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.avaSmsDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.avaSmsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.avaSmsDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setDefaultSimSubscriptionId(subId: Int) {
        context.avaSmsDataStore.edit { it[Keys.DEFAULT_SIM_SUB_ID] = subId }
    }

    suspend fun setVoiceEngineType(engine: VoiceEngineType) {
        context.avaSmsDataStore.edit { it[Keys.VOICE_ENGINE_TYPE] = engine.name }
    }

    suspend fun setActivePersianModelId(modelId: String) {
        context.avaSmsDataStore.edit { it[Keys.ACTIVE_PERSIAN_MODEL_ID] = modelId }
    }

    suspend fun setActiveEnglishModelId(modelId: String) {
        context.avaSmsDataStore.edit { it[Keys.ACTIVE_ENGLISH_MODEL_ID] = modelId }
    }

    suspend fun setDefaultVoiceLocale(locale: VoiceDefaultLocale) {
        context.avaSmsDataStore.edit { it[Keys.DEFAULT_VOICE_LOCALE] = locale.name }
    }

    suspend fun setTtsEngineType(engine: TtsEngineType) {
        context.avaSmsDataStore.edit { it[Keys.TTS_ENGINE_TYPE] = engine.name }
    }

    suspend fun setActiveTtsPersianModelId(modelId: String) {
        context.avaSmsDataStore.edit { it[Keys.ACTIVE_TTS_PERSIAN_MODEL_ID] = modelId }
    }

    suspend fun setActiveTtsEnglishModelId(modelId: String) {
        context.avaSmsDataStore.edit { it[Keys.ACTIVE_TTS_ENGLISH_MODEL_ID] = modelId }
    }

    suspend fun setTtsSpeechRate(rate: Float) {
        context.avaSmsDataStore.edit { it[Keys.TTS_SPEECH_RATE] = rate.coerceIn(0.5f, 2.0f) }
    }

    suspend fun setTtsSpeechPitch(pitch: Float) {
        context.avaSmsDataStore.edit { it[Keys.TTS_SPEECH_PITCH] = pitch.coerceIn(0.7f, 1.4f) }
    }

    suspend fun setTtsVoiceGender(gender: TtsVoiceGenderPreference) {
        context.avaSmsDataStore.edit { it[Keys.TTS_VOICE_GENDER] = gender.name }
    }

    suspend fun setTtsVoicePersona(persona: TtsVoicePersona) {
        context.avaSmsDataStore.edit { it[Keys.TTS_VOICE_PERSONA] = persona.name }
    }

    suspend fun setTtsConversationalMode(enabled: Boolean) {
        context.avaSmsDataStore.edit { it[Keys.TTS_CONVERSATIONAL_MODE] = enabled }
    }

    suspend fun setMessageTextScale(scale: Float) {
        context.avaSmsDataStore.edit { it[Keys.MESSAGE_TEXT_SCALE] = scale.coerceIn(0.75f, 2.0f) }
    }

    suspend fun setNotificationLockScreenPrivacy(enabled: Boolean) {
        context.avaSmsDataStore.edit { it[Keys.NOTIFICATION_LOCK_SCREEN_PRIVACY] = enabled }
    }

    suspend fun setSwipeStartToEndAction(action: SwipeRowAction) {
        context.avaSmsDataStore.edit { it[Keys.SWIPE_START_TO_END_ACTION] = action.name }
    }

    suspend fun setSwipeEndToStartAction(action: SwipeRowAction) {
        context.avaSmsDataStore.edit { it[Keys.SWIPE_END_TO_START_ACTION] = action.name }
    }

    suspend fun setBankCurrencyUnit(unit: BankCurrencyUnit) {
        context.avaSmsDataStore.edit { it[Keys.BANK_CURRENCY_UNIT] = unit.name }
    }

    suspend fun addIgnoredBankMessage(messageId: Long) {
        if (messageId <= 0L) return
        context.avaSmsDataStore.edit { prefs ->
            val updated = (prefs[Keys.IGNORED_BANK_MESSAGE_IDS] ?: emptySet()) + messageId.toString()
            prefs[Keys.IGNORED_BANK_MESSAGE_IDS] = updated
        }
    }

    suspend fun removeIgnoredBankMessage(messageId: Long) {
        context.avaSmsDataStore.edit { prefs ->
            val updated = (prefs[Keys.IGNORED_BANK_MESSAGE_IDS] ?: emptySet()) - messageId.toString()
            prefs[Keys.IGNORED_BANK_MESSAGE_IDS] = updated
        }
    }

    suspend fun addIgnoredBankSender(senderKey: String) {
        val clean = senderKey.trim()
        if (clean.isEmpty()) return
        context.avaSmsDataStore.edit { prefs ->
            val updated = (prefs[Keys.IGNORED_BANK_SENDERS] ?: emptySet()) + clean
            prefs[Keys.IGNORED_BANK_SENDERS] = updated
        }
    }

    suspend fun removeIgnoredBankSender(senderKey: String) {
        val clean = senderKey.trim()
        context.avaSmsDataStore.edit { prefs ->
            val updated = (prefs[Keys.IGNORED_BANK_SENDERS] ?: emptySet()) - clean
            prefs[Keys.IGNORED_BANK_SENDERS] = updated
        }
    }

    suspend fun clearAllIgnoredBankItems() {
        context.avaSmsDataStore.edit { prefs ->
            prefs.remove(Keys.IGNORED_BANK_MESSAGE_IDS)
            prefs.remove(Keys.IGNORED_BANK_SENDERS)
        }
    }

    suspend fun setTrashAutoDeleteEnabled(enabled: Boolean) {
        context.avaSmsDataStore.edit { it[Keys.TRASH_AUTO_DELETE_ENABLED] = enabled }
    }

    suspend fun setTrashRetentionDays(days: Int) {
        context.avaSmsDataStore.edit { it[Keys.TRASH_RETENTION_DAYS] = days.coerceIn(1, 365) }
    }

    suspend fun setPreviousDefaultSmsPackage(packageName: String) {
        val clean = packageName.trim()
        if (clean.isEmpty()) return
        context.avaSmsDataStore.edit { it[Keys.PREVIOUS_DEFAULT_SMS_PACKAGE] = clean }
    }

    suspend fun setGoogleMessagesMigrationHandled(handled: Boolean) {
        context.avaSmsDataStore.edit { it[Keys.GOOGLE_MESSAGES_MIGRATION_HANDLED] = handled }
    }

    suspend fun setAppIconBadgeEnabled(enabled: Boolean) {
        context.avaSmsDataStore.edit { it[Keys.APP_ICON_BADGE_ENABLED] = enabled }
    }

    suspend fun setAppBiometricLockEnabled(enabled: Boolean) {
        context.avaSmsDataStore.edit {
            it[Keys.APP_BIOMETRIC_LOCK_ENABLED] = enabled
            if (enabled) {
                it[Keys.APP_LOCK_HIDE_ALL_NOTIFICATIONS] = true
                it[Keys.NOTIFICATION_LOCK_SCREEN_PRIVACY] = true
            }
        }
    }

    suspend fun setAppLockHideAllNotifications(enabled: Boolean) {
        context.avaSmsDataStore.edit { it[Keys.APP_LOCK_HIDE_ALL_NOTIFICATIONS] = enabled }
    }

    suspend fun setAppLockAutoLockTimeoutSeconds(seconds: Int) {
        context.avaSmsDataStore.edit { it[Keys.APP_LOCK_AUTO_LOCK_TIMEOUT_SEC] = seconds.coerceIn(0, 300) }
    }

    suspend fun setConversationLocked(address: String, locked: Boolean) {
        val key = com.example.util.PhoneNumberUtilsExt.matchKey(address)
        if (key.isEmpty()) return
        context.avaSmsDataStore.edit { prefs ->
            val current = prefs[Keys.LOCKED_CONVERSATION_KEYS] ?: emptySet()
            prefs[Keys.LOCKED_CONVERSATION_KEYS] = if (locked) current + key else current - key
        }
    }

    suspend fun setConversationsLocked(addresses: Collection<String>, locked: Boolean) {
        val keys = addresses.map { com.example.util.PhoneNumberUtilsExt.matchKey(it) }
            .filter { it.isNotEmpty() }
            .toSet()
        if (keys.isEmpty()) return
        context.avaSmsDataStore.edit { prefs ->
            val current = prefs[Keys.LOCKED_CONVERSATION_KEYS] ?: emptySet()
            prefs[Keys.LOCKED_CONVERSATION_KEYS] = if (locked) current + keys else current - keys
        }
    }

    suspend fun clearAllLockedConversations() {
        context.avaSmsDataStore.edit { prefs ->
            prefs.remove(Keys.LOCKED_CONVERSATION_KEYS)
        }
    }

    data class NotificationPrivacyConfig(
        val isPersian: Boolean,
        val lockScreenPrivacy: Boolean,
        val appBiometricLockEnabled: Boolean,
        val appLockHideAllNotifications: Boolean,
        val lockedConversationKeys: Set<String>,
        val appIconBadgeEnabled: Boolean
    ) {
        fun shouldHideContentFor(address: String): Boolean {
            if (appBiometricLockEnabled && appLockHideAllNotifications) return true
            val key = com.example.util.PhoneNumberUtilsExt.matchKey(address)
            return key.isNotEmpty() && key in lockedConversationKeys
        }
    }

    suspend fun readNotificationPrivacyConfig(): NotificationPrivacyConfig {
        val prefs = preferencesFlow.first()
        val isPersian = when (prefs.language) {
            AppLanguage.PERSIAN -> true
            AppLanguage.ENGLISH -> false
            AppLanguage.SYSTEM -> {
                val lang = Locale.getDefault().language.lowercase(Locale.US)
                lang == "fa" || lang == "per" || lang == "fas"
            }
        }
        return NotificationPrivacyConfig(
            isPersian = isPersian,
            lockScreenPrivacy = prefs.notificationLockScreenPrivacy,
            appBiometricLockEnabled = prefs.appBiometricLockEnabled,
            appLockHideAllNotifications = prefs.appLockHideAllNotifications,
            lockedConversationKeys = prefs.lockedConversationKeys,
            appIconBadgeEnabled = prefs.appIconBadgeEnabled
        )
    }

    suspend fun readNotificationConfig(): Pair<Boolean, Boolean> {
        val cfg = readNotificationPrivacyConfig()
        return cfg.isPersian to (cfg.lockScreenPrivacy || (cfg.appBiometricLockEnabled && cfg.appLockHideAllNotifications))
    }
}
