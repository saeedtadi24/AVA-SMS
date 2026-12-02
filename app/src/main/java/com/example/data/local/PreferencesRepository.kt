package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.UserPreferences
import com.example.model.VoiceDefaultLocale
import com.example.model.VoiceEngineType
import com.example.voice.VoiceModelCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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
    }

    val preferencesFlow: Flow<UserPreferences> = context.avaSmsDataStore.data.map { prefs ->
        val language = prefs[Keys.LANGUAGE]?.let { name ->
            runCatching { AppLanguage.valueOf(name) }.getOrDefault(AppLanguage.PERSIAN)
        } ?: AppLanguage.PERSIAN

        val themeMode = prefs[Keys.THEME_MODE]?.let { name ->
            runCatching { AppThemeMode.valueOf(name) }.getOrDefault(AppThemeMode.SYSTEM)
        } ?: AppThemeMode.SYSTEM

        val voiceEngine = prefs[Keys.VOICE_ENGINE_TYPE]?.let { name ->
            runCatching { VoiceEngineType.valueOf(name) }.getOrDefault(VoiceEngineType.VOSK_OFFLINE)
        } ?: VoiceEngineType.VOSK_OFFLINE

        val defaultVoiceLocale = prefs[Keys.DEFAULT_VOICE_LOCALE]?.let { name ->
            runCatching { VoiceDefaultLocale.valueOf(name) }.getOrDefault(VoiceDefaultLocale.FOLLOW_APP)
        } ?: VoiceDefaultLocale.FOLLOW_APP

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
            defaultVoiceLocale = defaultVoiceLocale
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
}
