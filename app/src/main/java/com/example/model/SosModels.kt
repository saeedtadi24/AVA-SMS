package com.example.model

enum class SosTriggerSource {
    WIDGET_HOLD,
    IN_APP_HOLD,
    SMS_KEYWORD_AUTO_REPLY
}

enum class SosDeliveryStatus {
    SENT_FRESH,
    SENT_LAST_KNOWN,
    FAILED,
    RATE_LIMITED
}

data class EmergencyContact(
    val id: Long = 0L,
    val name: String,
    val phoneNumber: String,
    val matchKey: String,
    val isPrimary: Boolean = false,
    val includeInManualSos: Boolean = true,
    val allowKeywordRequest: Boolean = true,
    val sortOrder: Int = 0,
    val createdAtMillis: Long = 0L
)

data class SosWidgetConfig(
    val appWidgetId: Int,
    val label: String,
    val selectedContactIds: List<Long>,
    val lastSentAtMillis: Long = 0L,
    val lastSentStatus: String = ""
)

data class SosHistoryEvent(
    val id: Long = 0L,
    val triggerSource: SosTriggerSource,
    val requesterAddress: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyMeters: Float? = null,
    val batteryPercent: Int = -1,
    val recipientCount: Int = 0,
    val status: SosDeliveryStatus,
    val note: String = "",
    val timestampMillis: Long = 0L
)

data class MedicalCardInfo(
    val fullName: String = "",
    val bloodType: String = "",
    val conditions: String = "",
    val allergiesAndMeds: String = "",
    val caregiverName: String = "",
    val caregiverPhone: String = "",
    val addressNote: String = ""
) {
    val hasAnyInfo: Boolean
        get() = fullName.isNotBlank() ||
            bloodType.isNotBlank() ||
            conditions.isNotBlank() ||
            allergiesAndMeds.isNotBlank() ||
            caregiverName.isNotBlank() ||
            caregiverPhone.isNotBlank() ||
            addressNote.isNotBlank()
}

data class SosSettings(
    val autoReplyEnabled: Boolean = true,
    val secretKeyword: String = "موقعیت",
    val cooldownSeconds: Int = 60,
    val customHeaderMessage: String = "",
    val pinLockEnabled: Boolean = false,
    val autoToggleGps: Boolean = true,
    val medicalCard: MedicalCardInfo = MedicalCardInfo()
)

sealed interface SosSendProgress {
    data object Idle : SosSendProgress
    data object Locating : SosSendProgress
    data class Sending(
        val recipientCount: Int,
        val accuracyMeters: Float? = null,
        val isFreshFix: Boolean = true
    ) : SosSendProgress
    data class Success(
        val recipientCount: Int,
        val isLastKnownFallback: Boolean,
        val accuracyMeters: Float?,
        val batteryPercent: Int,
        val latitude: Double,
        val longitude: Double
    ) : SosSendProgress
    data class Error(val messageFa: String, val messageEn: String) : SosSendProgress
}
