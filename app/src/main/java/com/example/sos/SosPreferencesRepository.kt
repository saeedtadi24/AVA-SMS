package com.example.sos

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.MedicalCardInfo
import com.example.model.SosSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.security.SecureRandom

private val Context.avaSosDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ava_sos_preferences"
)

class SosPreferencesRepository(private val context: Context) {

    private object Keys {
        val AUTO_REPLY_ENABLED = booleanPreferencesKey("sos_auto_reply_enabled")
        val SECRET_KEYWORD = stringPreferencesKey("sos_secret_keyword")
        val COOLDOWN_SECONDS = intPreferencesKey("sos_cooldown_seconds")
        val CUSTOM_HEADER = stringPreferencesKey("sos_custom_header")
        val PIN_LOCK_ENABLED = booleanPreferencesKey("sos_pin_lock_enabled")
        val AUTO_TOGGLE_GPS = booleanPreferencesKey("sos_auto_toggle_gps")
        val PIN_HASH = stringPreferencesKey("sos_pin_hash")
        val PIN_SALT = stringPreferencesKey("sos_pin_salt")
        val MED_FULL_NAME = stringPreferencesKey("med_full_name")
        val MED_BLOOD_TYPE = stringPreferencesKey("med_blood_type")
        val MED_CONDITIONS = stringPreferencesKey("med_conditions")
        val MED_ALLERGIES_MEDS = stringPreferencesKey("med_allergies_meds")
        val MED_CAREGIVER_NAME = stringPreferencesKey("med_caregiver_name")
        val MED_CAREGIVER_PHONE = stringPreferencesKey("med_caregiver_phone")
        val MED_ADDRESS_NOTE = stringPreferencesKey("med_address_note")
    }

    val settingsFlow: Flow<SosSettings> = context.avaSosDataStore.data.map { prefs ->
        val pinHash = prefs[Keys.PIN_HASH].orEmpty()
        val pinSalt = prefs[Keys.PIN_SALT].orEmpty()
        val pinEnabled = (prefs[Keys.PIN_LOCK_ENABLED] ?: false) &&
            pinHash.isNotBlank() && pinSalt.isNotBlank()

        SosSettings(
            autoReplyEnabled = prefs[Keys.AUTO_REPLY_ENABLED] ?: true,
            secretKeyword = prefs[Keys.SECRET_KEYWORD]?.takeIf { it.isNotBlank() } ?: DEFAULT_KEYWORD,
            cooldownSeconds = (prefs[Keys.COOLDOWN_SECONDS] ?: 60).coerceIn(30, 600),
            customHeaderMessage = prefs[Keys.CUSTOM_HEADER].orEmpty(),
            pinLockEnabled = pinEnabled,
            autoToggleGps = prefs[Keys.AUTO_TOGGLE_GPS] ?: true,
            medicalCard = MedicalCardInfo(
                fullName = prefs[Keys.MED_FULL_NAME].orEmpty(),
                bloodType = prefs[Keys.MED_BLOOD_TYPE].orEmpty(),
                conditions = prefs[Keys.MED_CONDITIONS].orEmpty(),
                allergiesAndMeds = prefs[Keys.MED_ALLERGIES_MEDS].orEmpty(),
                caregiverName = prefs[Keys.MED_CAREGIVER_NAME].orEmpty(),
                caregiverPhone = prefs[Keys.MED_CAREGIVER_PHONE].orEmpty(),
                addressNote = prefs[Keys.MED_ADDRESS_NOTE].orEmpty()
            )
        )
    }

    suspend fun getSettingsSync(): SosSettings = settingsFlow.first()

    suspend fun updateAutoReply(enabled: Boolean) {
        context.avaSosDataStore.edit { it[Keys.AUTO_REPLY_ENABLED] = enabled }
    }

    suspend fun updateAutoToggleGps(enabled: Boolean) {
        context.avaSosDataStore.edit { it[Keys.AUTO_TOGGLE_GPS] = enabled }
    }

    suspend fun updateSecretKeyword(keyword: String) {
        val clean = keyword.trim()
        if (clean.length < 3) return
        context.avaSosDataStore.edit { it[Keys.SECRET_KEYWORD] = clean }
    }

    suspend fun updateCooldownSeconds(seconds: Int) {
        context.avaSosDataStore.edit { it[Keys.COOLDOWN_SECONDS] = seconds.coerceIn(30, 600) }
    }

    suspend fun updateCustomHeaderMessage(message: String) {
        context.avaSosDataStore.edit { it[Keys.CUSTOM_HEADER] = message.trim() }
    }

    suspend fun saveMedicalCard(card: MedicalCardInfo) {
        context.avaSosDataStore.edit { prefs ->
            prefs[Keys.MED_FULL_NAME] = card.fullName.trim()
            prefs[Keys.MED_BLOOD_TYPE] = card.bloodType.trim()
            prefs[Keys.MED_CONDITIONS] = card.conditions.trim()
            prefs[Keys.MED_ALLERGIES_MEDS] = card.allergiesAndMeds.trim()
            prefs[Keys.MED_CAREGIVER_NAME] = card.caregiverName.trim()
            prefs[Keys.MED_CAREGIVER_PHONE] = card.caregiverPhone.trim()
            prefs[Keys.MED_ADDRESS_NOTE] = card.addressNote.trim()
        }
    }

    suspend fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashB64 = hashPin(pin.trim(), saltB64)
        context.avaSosDataStore.edit { prefs ->
            prefs[Keys.PIN_SALT] = saltB64
            prefs[Keys.PIN_HASH] = hashB64
            prefs[Keys.PIN_LOCK_ENABLED] = true
        }
    }

    suspend fun clearPin() {
        context.avaSosDataStore.edit { prefs ->
            prefs.remove(Keys.PIN_SALT)
            prefs.remove(Keys.PIN_HASH)
            prefs[Keys.PIN_LOCK_ENABLED] = false
        }
    }

    suspend fun verifyPin(pin: String): Boolean {
        val prefs = context.avaSosDataStore.data.first()
        val saltB64 = prefs[Keys.PIN_SALT].orEmpty()
        val expectedHash = prefs[Keys.PIN_HASH].orEmpty()
        if (saltB64.isBlank() || expectedHash.isBlank()) return true
        val actualHash = hashPin(pin.trim(), saltB64)
        return MessageDigest.isEqual(
            actualHash.toByteArray(Charsets.UTF_8),
            expectedHash.toByteArray(Charsets.UTF_8)
        )
    }

    private fun hashPin(pin: String, saltB64: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(Base64.decode(saltB64, Base64.NO_WRAP))
        val hashed = digest.digest(pin.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(hashed, Base64.NO_WRAP)
    }

    companion object {
        const val DEFAULT_KEYWORD = "موقعیت"
    }
}
