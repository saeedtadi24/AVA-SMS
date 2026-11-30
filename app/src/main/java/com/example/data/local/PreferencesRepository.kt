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
    }

    val preferencesFlow: Flow<UserPreferences> = context.avaSmsDataStore.data.map { prefs ->
        val language = prefs[Keys.LANGUAGE]?.let { name ->
            runCatching { AppLanguage.valueOf(name) }.getOrDefault(AppLanguage.PERSIAN)
        } ?: AppLanguage.PERSIAN

        val themeMode = prefs[Keys.THEME_MODE]?.let { name ->
            runCatching { AppThemeMode.valueOf(name) }.getOrDefault(AppThemeMode.SYSTEM)
        } ?: AppThemeMode.SYSTEM

        UserPreferences(
            language = language,
            themeMode = themeMode,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            defaultSimSubscriptionId = prefs[Keys.DEFAULT_SIM_SUB_ID] ?: -1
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
}
