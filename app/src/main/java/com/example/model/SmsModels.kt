package com.example.model

enum class SmsCategory {
    ALL,
    PERSONAL,
    OTP,
    BANKING,
    PROMOTIONS
}

enum class SmsMessageType {
    INBOX,
    SENT,
    OUTBOX,
    FAILED,
    DRAFT,
    QUEUED
}

enum class DeliveryStatus {
    NONE,
    PENDING,
    SENT,
    DELIVERED,
    FAILED
}

data class SmsMessage(
    val id: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val dateMillis: Long,
    val isRead: Boolean,
    val type: SmsMessageType,
    val deliveryStatus: DeliveryStatus = DeliveryStatus.NONE,
    val subscriptionId: Int = -1,
    val otpCode: String? = null,
    val dateSentMillis: Long = 0L,
    val sentAtMillis: Long = 0L,
    val deliveredAtMillis: Long = 0L,
    val failedAtMillis: Long = 0L,
    val rawStatus: Int = -1,
    val serviceCenter: String = "",
    val errorCode: Int = 0,
    val isSeen: Boolean = true,
    val isLocked: Boolean = false,
    val protocol: Int = -1
) {
    val isIncoming: Boolean
        get() = type == SmsMessageType.INBOX
}

data class ConversationThread(
    val threadId: Long,
    val address: String,
    val normalizedAddress: String,
    val displayName: String,
    val photoUri: String? = null,
    val snippet: String,
    val dateMillis: Long,
    val unreadCount: Int,
    val messageCount: Int,
    val autoCategory: SmsCategory,
    val manualCategory: SmsCategory? = null,
    val isPinned: Boolean = false,
    val pinnedAtMillis: Long = 0L,
    val isArchived: Boolean = false,
    val lastSubscriptionId: Int = -1,
    val hasPendingScheduled: Boolean = false,
    val draftText: String = "",
    val customCategoryId: String? = null,
    val isBlocked: Boolean = false
) {
    val effectiveCategory: SmsCategory
        get() = manualCategory ?: autoCategory

    val effectiveCategoryKey: String
        get() = customCategoryId ?: effectiveCategory.name
}

data class SimInfo(
    val subscriptionId: Int,
    val slotIndex: Int,
    val displayName: String,
    val carrierName: String,
    val number: String = "",
    val iconTint: Int = 0
)

data class DeviceContact(
    val id: Long,
    val name: String,
    val phoneNumber: String,
    val normalizedNumber: String,
    val photoUri: String? = null
)

enum class AppLanguage {
    SYSTEM,
    PERSIAN,
    ENGLISH
}

enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class VoiceEngineType {
    VOSK_OFFLINE,
    TELEGRAM_TINY_ASR,
    ANDROID_ON_DEVICE,
    ANDROID_STANDARD
}

enum class VoiceDefaultLocale {
    FOLLOW_APP,
    PERSIAN,
    ENGLISH
}

enum class TtsEngineType {
    NEURAL_OFFLINE,
    AUTO_HYBRID,
    ANDROID_SYSTEM
}

enum class TtsVoiceGenderPreference {
    AUTO,
    FEMALE,
    MALE
}

enum class TtsVoicePersona {
    CONVERSATIONAL,
    FRIENDLY,
    FORMAL,
    CALM,
    ENERGETIC
}

enum class SwipeRowAction {
    ARCHIVE,
    DELETE,
    PIN,
    MARK_READ,
    NONE
}

enum class BankCurrencyUnit {
    TOMAN,
    RIAL
}

data class UserPreferences(
    val language: AppLanguage = AppLanguage.PERSIAN,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val defaultSimSubscriptionId: Int = -1,
    val voiceEngineType: VoiceEngineType = VoiceEngineType.VOSK_OFFLINE,
    val activePersianModelId: String = "vosk-model-small-fa-0.42",
    val activeEnglishModelId: String = "vosk-model-small-en-us-0.15",
    val defaultVoiceLocale: VoiceDefaultLocale = VoiceDefaultLocale.FOLLOW_APP,
    val ttsEngineType: TtsEngineType = TtsEngineType.NEURAL_OFFLINE,
    val activeTtsPersianModelId: String = "vits-piper-fa_IR-gyro-medium",
    val activeTtsEnglishModelId: String = "vits-piper-en_US-lessac-medium",
    val ttsSpeechRate: Float = 1.0f,
    val ttsSpeechPitch: Float = 1.0f,
    val ttsVoiceGender: TtsVoiceGenderPreference = TtsVoiceGenderPreference.AUTO,
    val ttsVoicePersona: TtsVoicePersona = TtsVoicePersona.CONVERSATIONAL,
    val ttsConversationalMode: Boolean = true,
    val messageTextScale: Float = 1.0f,
    val notificationLockScreenPrivacy: Boolean = false,
    val swipeStartToEndAction: SwipeRowAction = SwipeRowAction.ARCHIVE,
    val swipeEndToStartAction: SwipeRowAction = SwipeRowAction.DELETE,
    val bankCurrencyUnit: BankCurrencyUnit = BankCurrencyUnit.TOMAN,
    val ignoredBankMessageIds: Set<Long> = emptySet(),
    val ignoredBankSenders: Set<String> = emptySet(),
    val trashAutoDeleteEnabled: Boolean = true,
    val trashRetentionDays: Int = 30,
    val previousDefaultSmsPackage: String = "",
    val googleMessagesMigrationHandled: Boolean = false,
    val appIconBadgeEnabled: Boolean = true,
    val appBiometricLockEnabled: Boolean = false,
    val appLockHideAllNotifications: Boolean = true,
    val appLockAutoLockTimeoutSeconds: Int = 0,
    val lockedConversationKeys: Set<String> = emptySet()
) {
    fun isAddressLocked(address: String): Boolean {
        val key = com.example.util.PhoneNumberUtilsExt.matchKey(address)
        return key.isNotEmpty() && key in lockedConversationKeys
    }
}

enum class ScheduledSmsStatus {
    PENDING,
    SENT,
    FAILED,
    CANCELLED
}

data class ScheduledSmsItem(
    val id: Long,
    val recipientAddress: String,
    val recipientName: String,
    val body: String,
    val subscriptionId: Int,
    val scheduledAtMillis: Long,
    val status: ScheduledSmsStatus,
    val createdAtMillis: Long
)

data class QuickTemplateItem(
    val id: Long,
    val title: String,
    val body: String,
    val createdAtMillis: Long = 0L
)

data class StarredMessageItem(
    val messageId: Long,
    val threadId: Long,
    val address: String,
    val displayName: String,
    val body: String,
    val dateMillis: Long,
    val isIncoming: Boolean,
    val starredAtMillis: Long
)

data class TrashMessageItem(
    val id: Long,
    val originalMessageId: Long,
    val threadId: Long,
    val address: String,
    val displayName: String,
    val body: String,
    val dateMillis: Long,
    val isIncoming: Boolean,
    val subscriptionId: Int,
    val deletedAtMillis: Long,
    val smsType: Int,
    val wasStarred: Boolean,
    val trashGroupId: String,
    val wasFromThreadDelete: Boolean
)

data class MessageReaction(
    val emoji: String,
    val count: Int = 1,
    val isFromMe: Boolean = false
)

enum class CategoryAlertMode {
    NORMAL,
    ALARM,
    VIBRATE_ONLY,
    SILENT,
    MUTE
}

enum class InboxSearchFilter {
    UNREAD,
    OTP,
    PINNED,
    HAS_DRAFT
}

data class CustomCategoryRule(
    val id: String,
    val name: String,
    val isBuiltIn: Boolean = false,
    val colorIndex: Int = 0,
    val iconKey: String = "folder",
    val keywordsCsv: String = "",
    val sendersCsv: String = "",
    val alertMode: CategoryAlertMode = CategoryAlertMode.NORMAL,
    val autoMarkRead: Boolean = false,
    val autoArchive: Boolean = false,
    val showInQuickBar: Boolean = true,
    val sortOrder: Int = 0
)

data class BlockedRuleItem(
    val id: Long,
    val value: String,
    val isKeyword: Boolean,
    val createdAtMillis: Long = 0L
)

data class ExpiredOtpMessage(
    val messageId: Long,
    val threadId: Long,
    val address: String,
    val displayName: String,
    val body: String,
    val otpCode: String,
    val dateMillis: Long
)

data class BankTransactionItem(
    val messageId: Long,
    val threadId: Long,
    val address: String,
    val bankName: String,
    val amountToman: Long,
    val isDeposit: Boolean,
    val balanceToman: Long?,
    val dateMillis: Long,
    val body: String,
    val amountRial: Long = amountToman * 10L,
    val balanceRial: Long? = balanceToman?.times(10L),
    val senderKey: String = address
)

data class BankFinanceSummary(
    val totalDepositsToman: Long = 0L,
    val totalWithdrawalsToman: Long = 0L,
    val latestBalancesByBank: Map<String, Long> = emptyMap(),
    val transactions: List<BankTransactionItem> = emptyList(),
    val totalDepositsRial: Long = totalDepositsToman * 10L,
    val totalWithdrawalsRial: Long = totalWithdrawalsToman * 10L,
    val latestBalancesRialByBank: Map<String, Long> = latestBalancesByBank.mapValues { it.value * 10L }
) {
    val netFlowToman: Long
        get() = totalDepositsToman - totalWithdrawalsToman

    val netFlowRial: Long
        get() = totalDepositsRial - totalWithdrawalsRial
}
