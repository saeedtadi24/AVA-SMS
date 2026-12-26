package com.example.util

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.model.SmsCategory
import com.example.model.TtsVoicePersona

@Immutable
interface AppStrings {
    val isPersian: Boolean
    val appName: String
    val searchPlaceholder: String
    val categoryAll: String
    val categoryPersonal: String
    val categoryOtp: String
    val categoryBanking: String
    val categoryPromotions: String
    val defaultSmsBannerTitle: String
    val defaultSmsBannerSubtitle: String
    val setAsDefault: String
    val defaultSmsActive: String
    val permissionTitle: String
    val permissionSubtitle: String
    val grantPermissions: String
    val emptyInboxTitle: String
    val emptyInboxSubtitle: String
    val emptyCategoryTitle: String
    val emptyCategorySubtitle: String
    val emptyArchiveTitle: String
    val emptyArchiveSubtitle: String
    val emptyScheduledTitle: String
    val emptyScheduledSubtitle: String
    val pinnedSection: String
    val conversationsSection: String
    val newMessage: String
    val archived: String
    val scheduled: String
    val settings: String
    val inbox: String
    val pin: String
    val unpin: String
    val archive: String
    val unarchive: String
    val delete: String
    val markAsRead: String
    val cancel: String
    val confirm: String
    val save: String
    val send: String
    val sendNow: String
    val copyCode: String
    val codeCopied: String
    val messageCopied: String
    val copyText: String
    val typeMessage: String
    val recipientHint: String
    val contactsHeader: String
    val startChat: String
    val simSlotFormat: String
    val chooseSim: String
    val scheduleMessage: String
    val scheduleTitle: String
    val scheduleQuick15Min: String
    val scheduleQuick1Hour: String
    val scheduleQuickTonight: String
    val scheduleQuickTomorrow: String
    val customDateTime: String
    val pickDate: String
    val pickTime: String
    val scheduleConfirm: String
    val scheduledSuccess: String
    val scheduledPastError: String
    val scheduledBannerTitle: String
    val statusPending: String
    val statusSent: String
    val statusDelivered: String
    val statusFailed: String
    val statusCancelled: String
    val changeCategory: String
    val autoCategoryOption: String
    val deleteThreadTitle: String
    val deleteThreadMessage: String
    val deleteMessageTitle: String
    val selectedCountSuffix: String
    val settingsLanguage: String
    val settingsLanguageSystem: String
    val settingsLanguagePersian: String
    val settingsLanguageEnglish: String
    val settingsAppearance: String
    val settingsTheme: String
    val settingsThemeSystem: String
    val settingsThemeLight: String
    val settingsThemeDark: String
    val settingsDynamicColor: String
    val settingsDynamicColorDesc: String
    val settingsMessaging: String
    val settingsDefaultSim: String
    val settingsDefaultSimAsk: String
    val settingsDefaultSmsStatus: String
    val settingsAbout: String
    val settingsAboutDesc: String
    val defaultSmsRequiredAction: String
    val callContact: String
    val back: String
    val moreOptions: String
    val selectConversationPrompt: String
    val noSearchResults: String
    val clearSearch: String
    val notificationDirectReply: String
    val notificationMarkRead: String
    val notificationCopyOtp: String
    val scheduledSentNotification: String
    val voiceInput: String
    val voiceListening: String
    val voiceOfflineBadge: String
    val voiceStop: String
    val voiceMicPermissionDenied: String
    val voiceUnavailable: String
    val voiceNoMatch: String
    val voiceOfflinePackMissing: String
    val voiceGenericError: String
    val voiceLangFa: String
    val voiceLangEn: String
    val voiceHoldToSpeakHint: String
    val voiceSlideToCancel: String
    val voiceReleaseToCancel: String
    val voiceFinalizing: String
    val voiceCancelled: String
    val voiceOfflineDialogTitle: String
    val voiceOfflineDialogBody: String
    val voiceDownloadPackButton: String
    val voiceDownloadStarted: String
    val voiceOpenSpeechSettings: String
    val voiceCheckingSupport: String
    val voiceDownloadingPack: String
    val voiceDownloadScheduled: String
    val voiceDownloadSuccess: String
    val voiceDownloadNetworkError: String
    val voiceDownloadFailedGeneric: String
    val voiceOfflineNotSupportedByDevice: String
    val voiceUseStandardRecognizer: String
    val voiceStandardModeEnabled: String
    val voiceUpdateSpeechServices: String
    val voiceStandardBadge: String
    val voiceRetryDownload: String
    val settingsVoiceSectionTitle: String
    val settingsVoiceSectionSubtitle: String
    val settingsVoiceEngineTitle: String
    val settingsVoiceEngineVosk: String
    val settingsVoiceEngineVoskDesc: String
    val settingsVoiceEngineAndroidOffline: String
    val settingsVoiceEngineAndroidOfflineDesc: String
    val settingsVoiceEngineAndroidStandard: String
    val settingsVoiceEngineAndroidStandardDesc: String
    val settingsVoiceDefaultLangTitle: String
    val settingsVoiceDefaultLangFollowApp: String
    val settingsVoiceMicGranted: String
    val settingsVoiceMicMissing: String
    val settingsVoiceMicGrantAction: String
    val settingsVoiceStorageUsed: String
    val settingsVoiceModelsCatalogTitle: String
    val settingsVoiceFilterAll: String
    val settingsVoiceFreeOpenSource: String
    val settingsVoiceRecommended: String
    val settingsVoiceActiveModel: String
    val settingsVoiceSelectModel: String
    val settingsVoiceDownloadFree: String
    val settingsVoiceExtracting: String
    val settingsVoiceDeleteModelTitle: String
    val settingsVoiceDeleteModelMessage: String
    val settingsVoiceModelInstalledToast: String
    val settingsVoiceModelDeletedToast: String
    val settingsVoiceModelActivatedToast: String
    val settingsVoiceErrNoInternet: String
    val settingsVoiceErrServer: String
    val settingsVoiceErrStorage: String
    val settingsVoiceErrExtract: String
    val settingsVoiceErrUnknown: String
    val settingsVoiceSystemToolsTitle: String
    val voiceDialogOpenModelSettings: String
    val voiceDialogQuickDownload: String
    val voiceDialogVoskMissingBody: String
    val unreadDividerSingle: String
    val unreadDividerMultipleFormat: String
    val unreadBadgeNew: String
    val smsErrorPermission: String
    val smsErrorInvalidRecipient: String
    val smsErrorNoService: String
    val smsErrorRadioOff: String
    val smsErrorLimitExceeded: String
    val smsErrorShortCodeBlocked: String
    val smsErrorGeneric: String
    val retrySend: String
    val ttsSpeakMessage: String
    val ttsStopSpeaking: String
    val ttsPreviewDraft: String
    val ttsSourceIncoming: String
    val ttsSourceSent: String
    val ttsSourceDraft: String
    val ttsUnavailable: String
    val ttsMissingVoiceTitle: String
    val ttsMissingVoiceBodyFa: String
    val ttsMissingVoiceBodyEn: String
    val ttsInstallVoiceData: String
    val ttsOpenSystemSettings: String
    val settingsTtsTitle: String
    val settingsTtsSubtitle: String
    val settingsTtsSpeed: String
    val settingsTtsPitch: String
    val settingsTtsReset: String
    val settingsTtsTestPersian: String
    val settingsTtsTestEnglish: String
    val settingsTtsSampleFa: String
    val settingsTtsSampleEn: String
    val settingsTtsVoiceReady: String
    val settingsTtsVoiceMissing: String
    val ttsSynthesizing: String
    val ttsBadgeNeural: String
    val ttsBadgeSystem: String
    val settingsTtsEngineTitle: String
    val settingsTtsEngineNeural: String
    val settingsTtsEngineNeuralDesc: String
    val settingsTtsEngineHybrid: String
    val settingsTtsEngineHybridDesc: String
    val settingsTtsEngineSystem: String
    val settingsTtsEngineSystemDesc: String
    val settingsTtsModelsCatalogTitle: String
    val settingsTtsModelsCatalogSubtitle: String
    val settingsTtsVoicePreview: String
    val settingsTtsDeleteModelTitle: String
    val settingsTtsDeleteModelMessage: String
    val settingsTtsModelInstalledToast: String
    val settingsTtsModelActivatedToast: String
    val settingsTtsModelDeletedToast: String
    val settingsTtsSystemToolsTitle: String
    val ttsNeuralMissingTitle: String
    val ttsNeuralMissingBodyFa: String
    val ttsNeuralMissingBodyEn: String
    val ttsNeuralQuickDownload: String
    val ttsNeuralOpenSettings: String
    val ttsSwitchToSystem: String
    val ttsSystemModeEnabled: String
    val settingsTtsGenderTitle: String
    val settingsTtsGenderAuto: String
    val settingsTtsGenderFemale: String
    val settingsTtsGenderMale: String
    val ttsGenderBadgeFemale: String
    val ttsGenderBadgeMale: String
    val settingsTtsFemaleModelHint: String
    val settingsTtsDownloadFemaleAction: String
    val settingsTtsPersonaTitle: String
    val ttsPersonaConversational: String
    val ttsPersonaFriendly: String
    val ttsPersonaFormal: String
    val ttsPersonaCalm: String
    val ttsPersonaEnergetic: String
    val ttsPersonaConversationalDesc: String
    val ttsPersonaFriendlyDesc: String
    val ttsPersonaFormalDesc: String
    val ttsPersonaCalmDesc: String
    val ttsPersonaEnergeticDesc: String
    val settingsTtsConversationalModeTitle: String
    val settingsTtsConversationalModeDesc: String
    val downloadPause: String
    val downloadResume: String
    val downloadPausedLabel: String
    val modelShareAction: String
    val modelReceiveButton: String
    val modelShareSendTitle: String
    val modelShareReceiveTitle: String
    val modelSharePackaging: String
    val modelShareReadySubtitle: String
    val modelShareWifiTab: String
    val modelShareBluetoothTab: String
    val modelShareFileTab: String
    val modelShareWifiReadyTitle: String
    val modelShareWifiAddressLabel: String
    val modelShareWifiHint: String
    val modelShareBluetoothReady: String
    val modelShareBluetoothNeedPermission: String
    val modelShareBluetoothGrantPermission: String
    val modelShareBluetoothDisabled: String
    val modelShareBluetoothOpenSettings: String
    val modelShareBluetoothNoHardware: String
    val modelShareSystemShareButton: String
    val modelShareSystemShareDesc: String
    val modelShareScanningWifi: String
    val modelShareNoWifiPeersYet: String
    val modelShareManualIpTitle: String
    val modelShareManualIpHint: String
    val modelShareConnectReceive: String
    val modelSharePairedDevicesTitle: String
    val modelShareNoPairedDevices: String
    val modelShareBtReceiveHint: String
    val modelShareImportFileButton: String
    val modelShareImportFileDesc: String
    val modelShareTransferring: String
    val modelShareInstalling: String
    val modelShareSentCountFormat: String
    val modelShareReceivedSuccessTitle: String
    val modelShareReceivedToast: String
    val modelShareErrNetwork: String
    val modelShareErrBluetooth: String
    val modelShareErrInvalidBundle: String
    val modelShareErrGeneric: String
    val modelShareRefresh: String
    val modelShareDone: String
    val messageTextSizeLabel: String
    val resetTextSize: String
    val draftLabel: String
    val quickTemplatesTitle: String
    val quickTemplatesEmpty: String
    val quickTemplatesAdd: String
    val quickTemplatesEdit: String
    val quickTemplatesTitleHint: String
    val quickTemplatesBodyHint: String
    val quickTemplatesVarHint: String
    val quickTemplatesSavedToast: String
    val searchInChat: String
    val searchInChatHint: String
    val searchInChatNoMatch: String
    val searchPrevMatch: String
    val searchNextMatch: String
    val starMessage: String
    val unstarMessage: String
    val messageStarredToast: String
    val messageUnstarredToast: String
    val starredMessagesTitle: String
    val starredMessagesEmptyTitle: String
    val starredMessagesEmptySubtitle: String
    val starredInThisChat: String
    val openConversationAction: String
    val reactToMessage: String
    val reactionSentFormat: String
    val reactionRemovedFormat: String
    val reactionSmsHint: String

    fun categoryLabel(category: SmsCategory): String = when (category) {
        SmsCategory.ALL -> categoryAll
        SmsCategory.PERSONAL -> categoryPersonal
        SmsCategory.OTP -> categoryOtp
        SmsCategory.BANKING -> categoryBanking
        SmsCategory.PROMOTIONS -> categoryPromotions
    }

    fun ttsPersonaLabel(persona: TtsVoicePersona): String = when (persona) {
        TtsVoicePersona.CONVERSATIONAL -> ttsPersonaConversational
        TtsVoicePersona.FRIENDLY -> ttsPersonaFriendly
        TtsVoicePersona.FORMAL -> ttsPersonaFormal
        TtsVoicePersona.CALM -> ttsPersonaCalm
        TtsVoicePersona.ENERGETIC -> ttsPersonaEnergetic
    }

    fun ttsPersonaDescription(persona: TtsVoicePersona): String = when (persona) {
        TtsVoicePersona.CONVERSATIONAL -> ttsPersonaConversationalDesc
        TtsVoicePersona.FRIENDLY -> ttsPersonaFriendlyDesc
        TtsVoicePersona.FORMAL -> ttsPersonaFormalDesc
        TtsVoicePersona.CALM -> ttsPersonaCalmDesc
        TtsVoicePersona.ENERGETIC -> ttsPersonaEnergeticDesc
    }
}

object FaStrings : AppStrings {
    override val isPersian = true
    override val appName = "AVA SMS"
    override val searchPlaceholder = "جستجو در پیام‌ها و مخاطبین..."
    override val categoryAll = "همه"
    override val categoryPersonal = "شخصی"
    override val categoryOtp = "کد تایید"
    override val categoryBanking = "بانکی"
    override val categoryPromotions = "تبلیغات"
    override val defaultSmsBannerTitle = "تنظیم به‌عنوان پیامک پیش‌فرض"
    override val defaultSmsBannerSubtitle = "برای دریافت، ارسال و مدیریت کامل پیامک‌ها، AVA SMS را پیش‌فرض گوشی کنید."
    override val setAsDefault = "تنظیم پیش‌فرض"
    override val defaultSmsActive = "برنامه پیش‌فرض پیامک فعال است"
    override val permissionTitle = "دسترسی به پیامک‌ها و مخاطبین"
    override val permissionSubtitle = "برای نمایش صندوق پیامک، شناسایی نام مخاطبین و انتخاب سیم‌کارت، لطفاً دسترسی‌های لازم را تایید کنید."
    override val grantPermissions = "تایید دسترسی‌ها"
    override val emptyInboxTitle = "صندوق پیامک خالی است"
    override val emptyInboxSubtitle = "گفتگوی جدیدی را شروع کنید یا منتظر پیامک‌های جدید بمانید."
    override val emptyCategoryTitle = "پیامی در این دسته وجود ندارد"
    override val emptyCategorySubtitle = "پیامک‌های مرتبط با این دسته به‌صورت خودکار اینجا نمایش داده می‌شوند."
    override val emptyArchiveTitle = "بایگانی خالی است"
    override val emptyArchiveSubtitle = "گفتگوهایی که بایگانی کنید در این بخش نگهداری می‌شوند."
    override val emptyScheduledTitle = "پیامک زمان‌بندی‌شده‌ای نیست"
    override val emptyScheduledSubtitle = "از دکمه ساعت در صفحه گفتگو برای زمان‌بندی ارسال پیامک استفاده کنید."
    override val pinnedSection = "سنجاق‌شده"
    override val conversationsSection = "گفتگوها"
    override val newMessage = "پیام جدید"
    override val archived = "بایگانی"
    override val scheduled = "زمان‌بندی‌شده"
    override val settings = "تنظیمات"
    override val inbox = "صندوق ورودی"
    override val pin = "سنجاق کردن"
    override val unpin = "برداشتن سنجاق"
    override val archive = "بایگانی کردن"
    override val unarchive = "خروج از بایگانی"
    override val delete = "حذف"
    override val markAsRead = "علامت خوانده‌شده"
    override val cancel = "انصراف"
    override val confirm = "تایید"
    override val save = "ذخیره"
    override val send = "ارسال"
    override val sendNow = "ارسال فوری"
    override val copyCode = "کپی کد"
    override val codeCopied = "کد تایید کپی شد"
    override val messageCopied = "متن پیام کپی شد"
    override val copyText = "کپی متن"
    override val typeMessage = "متن پیامک را بنویسید..."
    override val recipientHint = "نام مخاطب یا شماره تلفن..."
    override val contactsHeader = "مخاطبین گوشی"
    override val startChat = "شروع گفتگو با"
    override val simSlotFormat = "سیم %d"
    override val chooseSim = "انتخاب سیم‌کارت"
    override val scheduleMessage = "زمان‌بندی ارسال"
    override val scheduleTitle = "زمان‌بندی پیامک"
    override val scheduleQuick15Min = "۱۵ دقیقه دیگر"
    override val scheduleQuick1Hour = "۱ ساعت دیگر"
    override val scheduleQuickTonight = "امشب ساعت ۲۱:۰۰"
    override val scheduleQuickTomorrow = "فردا ساعت ۰۹:۰۰"
    override val customDateTime = "تاریخ و ساعت دلخواه"
    override val pickDate = "انتخاب تاریخ"
    override val pickTime = "انتخاب ساعت"
    override val scheduleConfirm = "ثبت زمان‌بندی"
    override val scheduledSuccess = "پیامک با موفقیت زمان‌بندی شد"
    override val scheduledPastError = "لطفاً زمانی در آینده انتخاب کنید"
    override val scheduledBannerTitle = "پیامک در صف ارسال"
    override val statusPending = "در انتظار ارسال"
    override val statusSent = "ارسال شد"
    override val statusDelivered = "تحویل داده شد"
    override val statusFailed = "خطا در ارسال"
    override val statusCancelled = "لغو شد"
    override val changeCategory = "تغییر دسته‌بندی"
    override val autoCategoryOption = "تشخیص هوشمند خودکار"
    override val deleteThreadTitle = "حذف گفتگو"
    override val deleteThreadMessage = "پیام‌های انتخاب‌شده به سطل زباله منتقل می‌شوند و تا قبل از پاک‌سازی خودکار قابل بازیابی هستند."
    override val deleteMessageTitle = "حذف پیامک"
    override val selectedCountSuffix = "مورد انتخاب شد"
    override val settingsLanguage = "زبان و تقویم"
    override val settingsLanguageSystem = "هماهنگ با سیستم"
    override val settingsLanguagePersian = "فارسی (تقویم شمسی)"
    override val settingsLanguageEnglish = "English (میلادی)"
    override val settingsAppearance = "ظاهر و تم"
    override val settingsTheme = "حالت نمایش"
    override val settingsThemeSystem = "سیستم"
    override val settingsThemeLight = "روشن"
    override val settingsThemeDark = "تیره"
    override val settingsDynamicColor = "رنگ پویا (Material You)"
    override val settingsDynamicColorDesc = "هماهنگی رنگ برنامه با تصویر زمینه گوشی در اندروید ۱۲+"
    override val settingsMessaging = "پیامک و سیم‌کارت"
    override val settingsDefaultSim = "سیم‌کارت پیش‌فرض ارسال"
    override val settingsDefaultSimAsk = "انتخاب در هر گفتگو"
    override val settingsDefaultSmsStatus = "وضعیت برنامه پیش‌فرض"
    override val settingsAbout = "درباره AVA SMS"
    override val settingsAboutDesc = "پیام‌رسان پیامکی امن و آفلاین با دسته‌بندی هوشمند و پشتیبانی کامل تقویم شمسی."
    override val defaultSmsRequiredAction = "برای حذف یا ویرایش پیامک‌های سیستم، ابتدا AVA SMS را برنامه پیش‌فرض پیامک تنظیم کنید."
    override val callContact = "تماس تلفنی"
    override val back = "بازگشت"
    override val moreOptions = "گزینه‌های بیشتر"
    override val selectConversationPrompt = "یک گفتگو را برای مشاهده پیام‌ها انتخاب کنید"
    override val noSearchResults = "نتیجه‌ای یافت نشد"
    override val clearSearch = "پاک کردن جستجو"
    override val notificationDirectReply = "پاسخ سریع"
    override val notificationMarkRead = "خوانده شد"
    override val notificationCopyOtp = "کپی کد"
    override val scheduledSentNotification = "پیامک زمان‌بندی‌شده ارسال شد"
    override val voiceInput = "تایپ صوتی آفلاین"
    override val voiceListening = "در حال گوش دادن... صحبت کنید"
    override val voiceOfflineBadge = "آفلاین"
    override val voiceStop = "توقف ضبط"
    override val voiceMicPermissionDenied = "برای تایپ صوتی، لطفاً دسترسی میکروفون را تایید کنید."
    override val voiceUnavailable = "سرویس تشخیص گفتار روی این دستگاه در دسترس نیست."
    override val voiceNoMatch = "صدایی تشخیص داده نشد؛ دوباره تلاش کنید."
    override val voiceOfflinePackMissing = "بسته زبان آفلاین این زبان روی گوشی نصب نیست. از تنظیمات Google Speech بسته زبان آفلاین را دانلود کنید."
    override val voiceGenericError = "خطا در تشخیص گفتار؛ دوباره امتحان کنید."
    override val voiceLangFa = "فارسی"
    override val voiceLangEn = "EN"
    override val voiceHoldToSpeakHint = "دکمه میکروفون را نگه دارید و صحبت کنید"
    override val voiceSlideToCancel = "برای لغو بکشید"
    override val voiceReleaseToCancel = "رها کنید تا لغو شود"
    override val voiceFinalizing = "در حال تبدیل گفتار به متن..."
    override val voiceCancelled = "ضبط لغو شد"
    override val voiceOfflineDialogTitle = "بسته زبان آفلاین یافت نشد"
    override val voiceOfflineDialogBody = "برای تایپ صوتی بدون اینترنت، بسته زبان آفلاین فارسی یا انگلیسی باید روی گوشی نصب باشد. می‌توانید دانلود خودکار را شروع کنید یا از تنظیمات Google Speech بسته زبان را اضافه نمایید."
    override val voiceDownloadPackButton = "دانلود خودکار بسته زبان"
    override val voiceDownloadStarted = "درخواست دانلود بسته زبان آفلاین ارسال شد"
    override val voiceOpenSpeechSettings = "باز کردن تنظیمات گفتار گوشی"
    override val voiceCheckingSupport = "در حال بررسی پشتیبانی آفلاین گوشی..."
    override val voiceDownloadingPack = "در حال دانلود بسته زبان آفلاین..."
    override val voiceDownloadScheduled = "دانلود در صف سیستم قرار گرفت (در پس‌زمینه و معمولاً روی Wi-Fi انجام می‌شود). برای بررسی پیشرفت، تنظیمات گفتار گوشی را باز کنید."
    override val voiceDownloadSuccess = "بسته زبان آفلاین با موفقیت نصب شد! حالا می‌توانید دکمه میکروفون را نگه دارید و صحبت کنید."
    override val voiceDownloadNetworkError = "خطای شبکه هنگام دانلود بسته زبان. اتصال اینترنت (یا فیلترشکن برای سرورهای گوگل) را بررسی کرده و دوباره تلاش کنید."
    override val voiceDownloadFailedGeneric = "سرویس گفتار گوشی دانلود خودکار را انجام نداد (کد خطا: %d). می‌توانید از تنظیمات گفتار گوشی بسته را نصب کنید یا موتور گفتار استاندارد را فعال کنید."
    override val voiceOfflineNotSupportedByDevice = "موتور آفلاین این گوشی بسته قابل دانلود خودکار برای این زبان ارائه نمی‌دهد. می‌توانید موتور گفتار استاندارد گوشی را فعال کنید یا بسته را از تنظیمات Google Speech نصب نمایید."
    override val voiceUseStandardRecognizer = "فعال‌سازی موتور گفتار استاندارد گوشی"
    override val voiceStandardModeEnabled = "موتور گفتار استاندارد فعال شد؛ دکمه میکروفون را نگه دارید"
    override val voiceUpdateSpeechServices = "نصب/به‌روزرسانی Google Speech"
    override val voiceStandardBadge = "استاندارد"
    override val voiceRetryDownload = "تلاش مجدد دانلود"
    override val settingsVoiceSectionTitle = "تایپ صوتی آفلاین و مدل‌های زبانی"
    override val settingsVoiceSectionSubtitle = "مدل‌های رایگان و متن‌باز Vosk را یک‌بار دانلود کنید و برای همیشه بدون اینترنت در گفتگوها تایپ صوتی انجام دهید."
    override val settingsVoiceEngineTitle = "موتور تشخیص گفتار فعال"
    override val settingsVoiceEngineVosk = "موتور آفلاین Vosk (پیشنهادی)"
    override val settingsVoiceEngineVoskDesc = "کاملاً آفلاین با مدل‌های رایگان قابل انتخاب، بدون نیاز به سرویس گوگل"
    override val settingsVoiceEngineAndroidOffline = "آفلاین سیستم اندروید"
    override val settingsVoiceEngineAndroidOfflineDesc = "استفاده از بسته گفتار آفلاین نصب‌شده روی سیستم‌عامل گوشی"
    override val settingsVoiceEngineAndroidStandard = "موتور گفتار استاندارد"
    override val settingsVoiceEngineAndroidStandardDesc = "سرویس گفتار پیش‌فرض گوشی (ممکن است نیازمند اینترنت باشد)"
    override val settingsVoiceDefaultLangTitle = "زبان پیش‌فرض تایپ صوتی"
    override val settingsVoiceDefaultLangFollowApp = "هماهنگ با زبان برنامه"
    override val settingsVoiceMicGranted = "دسترسی میکروفون فعال"
    override val settingsVoiceMicMissing = "دسترسی میکروفون غیرفعال"
    override val settingsVoiceMicGrantAction = "فعال‌سازی"
    override val settingsVoiceStorageUsed = "فضای مصرفی مدل‌ها"
    override val settingsVoiceModelsCatalogTitle = "مدل‌های زبانی رایگان (آفلاین)"
    override val settingsVoiceFilterAll = "همه"
    override val settingsVoiceFreeOpenSource = "رایگان"
    override val settingsVoiceRecommended = "پیشنهادی"
    override val settingsVoiceActiveModel = "مدل فعال"
    override val settingsVoiceSelectModel = "انتخاب به‌عنوان فعال"
    override val settingsVoiceDownloadFree = "دانلود رایگان"
    override val settingsVoiceExtracting = "در حال استخراج و آماده‌سازی..."
    override val settingsVoiceDeleteModelTitle = "حذف مدل زبانی"
    override val settingsVoiceDeleteModelMessage = "فایل‌های این مدل آفلاین از حافظه گوشی پاک شوند؟ هر زمان بخواهید می‌توانید دوباره رایگان دانلود کنید."
    override val settingsVoiceModelInstalledToast = "مدل آفلاین با موفقیت نصب و فعال شد"
    override val settingsVoiceModelDeletedToast = "مدل زبانی حذف شد و فضا آزاد گردید"
    override val settingsVoiceModelActivatedToast = "مدل صوتی فعال تغییر کرد"
    override val settingsVoiceErrNoInternet = "اتصال اینترنت برقرار نیست. برای دانلود مدل به اینترنت متصل شوید."
    override val settingsVoiceErrServer = "خطا در دریافت فایل از سرور. اتصال اینترنت را بررسی کرده و دوباره تلاش کنید."
    override val settingsVoiceErrStorage = "فضای ذخیره‌سازی گوشی برای نصب این مدل کافی نیست."
    override val settingsVoiceErrExtract = "فایل مدل ناقص دریافت شد؛ لطفاً دوباره دانلود کنید."
    override val settingsVoiceErrUnknown = "خطای غیرمنتظره در دانلود مدل؛ دوباره تلاش کنید."
    override val settingsVoiceSystemToolsTitle = "ابزارهای گفتار سیستم"
    override val voiceDialogOpenModelSettings = "انتخاب و دانلود مدل رایگان در تنظیمات"
    override val voiceDialogQuickDownload = "دانلود سریع مدل پیشنهادی"
    override val voiceDialogVoskMissingBody = "هنوز هیچ مدل آفلاین رایگانی برای این زبان دانلود نشده است. می‌توانید همین الان مدل پیشنهادی را رایگان دانلود کنید یا از بخش تنظیمات بین چند مدل مختلف انتخاب نمایید."
    override val unreadDividerSingle = "۱ پیام خوانده‌نشده"
    override val unreadDividerMultipleFormat = "%s پیام خوانده‌نشده"
    override val unreadBadgeNew = "جدید"
    override val smsErrorPermission = "برای ارسال پیامک، دسترسی ارسال SMS باید تایید شود."
    override val smsErrorInvalidRecipient = "امکان ارسال پیامک به این سرشماره یا فرستنده متنی وجود ندارد."
    override val smsErrorNoService = "آنتن‌دهی سیم‌کارت برقرار نیست؛ ارسال پیامک ناموفق بود."
    override val smsErrorRadioOff = "حالت هواپیما فعال یا سیم‌کارت خاموش است؛ ارسال انجام نشد."
    override val smsErrorLimitExceeded = "محدودیت ارسال پیامک سیستم پر شده است؛ کمی بعد دوباره تلاش کنید."
    override val smsErrorShortCodeBlocked = "ارسال پیامک به این سرشماره خدماتی توسط تنظیمات گوشی مسدود شده است."
    override val smsErrorGeneric = "ارسال پیامک ناموفق بود؛ سیم‌کارت انتخابی و اعتبار آن را بررسی کنید."
    override val retrySend = "تلاش مجدد ارسال"
    override val ttsSpeakMessage = "پخش صوتی پیام"
    override val ttsStopSpeaking = "توقف پخش صوتی"
    override val ttsPreviewDraft = "شنیدن پیش‌نویس"
    override val ttsSourceIncoming = "پیام دریافتی"
    override val ttsSourceSent = "پیام ارسالی"
    override val ttsSourceDraft = "پیش‌نویس قبل از ارسال"
    override val ttsUnavailable = "موتور تبدیل متن به گفتار روی این دستگاه در دسترس نیست."
    override val ttsMissingVoiceTitle = "بسته صدای زبان نصب نیست"
    override val ttsMissingVoiceBodyFa = "صدای فارسی در موتور «تبدیل متن به گفتار» (TTS) گوشی شما نصب نیست. می‌توانید با دکمه زیر بسته صدای فارسی را از تنظیمات گوشی یا سرویس Google Speech نصب کنید."
    override val ttsMissingVoiceBodyEn = "صدای انگلیسی در موتور تبدیل متن به گفتار (TTS) گوشی شما نصب نیست. از دکمه‌های زیر برای نصب آن استفاده کنید."
    override val ttsInstallVoiceData = "نصب داده صوتی (TTS)"
    override val ttsOpenSystemSettings = "تنظیمات متن به گفتار گوشی"
    override val settingsTtsTitle = "پخش صوتی پیامک (متن به گفتار)"
    override val settingsTtsSubtitle = "سرعت و لحن خواندن پیامک‌های دریافتی، ارسالی و پیش‌نویس قبل از ارسال را تنظیم و آزمایش کنید."
    override val settingsTtsSpeed = "سرعت خواندن"
    override val settingsTtsPitch = "لحن و زیر و بمی صدا"
    override val settingsTtsReset = "بازنشانی پیش‌فرض"
    override val settingsTtsTestPersian = "تست فارسی"
    override val settingsTtsTestEnglish = "تست انگلیسی"
    override val settingsTtsSampleFa = "سلام! مبلغ ۱,۲۵۰,۰۰۰ تومان در تاریخ ۱۴۰۴/۰۹/۱۲ ساعت ۱۴:۳۰ به حساب شما واریز گردید. کد تایید: ۴۸۲۹۱۶"
    override val settingsTtsSampleEn = "Hello! Your transfer of $1,250 on 2026/12/03 at 14:30 succeeded. Verification code: 482916."
    override val settingsTtsVoiceReady = "نصب و آماده"
    override val settingsTtsVoiceMissing = "نیاز به نصب"
    override val ttsSynthesizing = "در حال تولید صدا..."
    override val ttsBadgeNeural = "عصبی"
    override val ttsBadgeSystem = "سیستم"
    override val settingsTtsEngineTitle = "روش تبدیل متن به گفتار (موتور TTS)"
    override val settingsTtsEngineNeural = "موتور عصبی آفلاین درون‌برنامه‌ای (پیشنهادی)"
    override val settingsTtsEngineNeuralDesc = "کاملاً مستقل از گوشی با صداهای طبیعی فارسی و انگلیسی (Sherpa-ONNX / Piper)"
    override val settingsTtsEngineHybrid = "حالت هوشمند ترکیبی (عصبی + سیستم)"
    override val settingsTtsEngineHybridDesc = "در صورت نصب مدل عصبی از آن استفاده می‌کند و در غیر این صورت از موتور سیستم گوشی"
    override val settingsTtsEngineSystem = "موتور گفتار سیستم اندروید"
    override val settingsTtsEngineSystemDesc = "استفاده از موتور TTS پیش‌فرض گوشی (وابسته به نصب صدای فارسی در اندروید)"
    override val settingsTtsModelsCatalogTitle = "مدل‌های صوتی عصبی رایگان (آفلاین)"
    override val settingsTtsModelsCatalogSubtitle = "یک‌بار دانلود کنید و برای همیشه بدون نیاز به اینترنت یا صدای گوشی از صداهای مختلف زنانه و مردانه فارسی و انگلیسی استفاده کنید."
    override val settingsTtsVoicePreview = "شنیدن نمونه"
    override val settingsTtsDeleteModelTitle = "حذف مدل صوتی"
    override val settingsTtsDeleteModelMessage = "آیا این مدل صدای آفلاین از حافظه حذف شود؟ هر زمان بخواهید می‌توانید دوباره رایگان دانلود کنید."
    override val settingsTtsModelInstalledToast = "مدل صوتی عصبی دانلود و فعال شد"
    override val settingsTtsModelActivatedToast = "صدای فعال پخش پیامک تغییر کرد"
    override val settingsTtsModelDeletedToast = "مدل صوتی از حافظه حذف شد"
    override val settingsTtsSystemToolsTitle = "ابزارهای موتور TTS سیستم گوشی"
    override val ttsNeuralMissingTitle = "مدل صدای عصبی نصب نیست"
    override val ttsNeuralMissingBodyFa = "برای پخش صدای فارسی کاملاً مستقل از گوشی، کافی است یکی از مدل‌های صوتی عصبی رایگان فارسی را دانلود کنید. پس از دانلود، کاملاً آفلاین و با کیفیت طبیعی کار می‌کند."
    override val ttsNeuralMissingBodyEn = "برای پخش صدای انگلیسی مستقل از گوشی، یک مدل صوتی عصبی رایگان انگلیسی دانلود کنید تا همیشه آفلاین و طبیعی پیامک‌ها را بخواند."
    override val ttsNeuralQuickDownload = "دانلود سریع مدل پیشنهادی"
    override val ttsNeuralOpenSettings = "مشاهده و انتخاب از بین همه صداها در تنظیمات"
    override val ttsSwitchToSystem = "استفاده از موتور TTS سیستم گوشی"
    override val ttsSystemModeEnabled = "موتور TTS سیستم اندروید فعال شد"
    override val settingsTtsGenderTitle = "جنسیت گوینده"
    override val settingsTtsGenderAuto = "خودکار"
    override val settingsTtsGenderFemale = "زنانه (خانم)"
    override val settingsTtsGenderMale = "مردانه (آقا)"
    override val ttsGenderBadgeFemale = "زنانه"
    override val ttsGenderBadgeMale = "مردانه"
    override val settingsTtsFemaleModelHint = "برای طبیعی‌ترین صدای خانم فارسی، مدل اختصاصی «هانیه» را دانلود کنید."
    override val settingsTtsDownloadFemaleAction = "دانلود صدای هانیه"
    override val settingsTtsPersonaTitle = "شخصیت و لحن صدا"
    override val ttsPersonaConversational = "محاوره‌ای روزمره"
    override val ttsPersonaFriendly = "صمیمی و گرم"
    override val ttsPersonaFormal = "رسمی و خبری"
    override val ttsPersonaCalm = "آرام و روایی"
    override val ttsPersonaEnergetic = "پرانرژی"
    override val ttsPersonaConversationalDesc = "لحن گفتاری طبیعی و روزمره (مثلاً «ساعت دو و نیم بعدازظهر» و «هست/شد») با مکث‌های انسانی."
    override val ttsPersonaFriendlyDesc = "بیان گرم، دوستانه و صمیمی با ریتم نرم و دلنشین برای گفتگوهای شخصی."
    override val ttsPersonaFormalDesc = "لحن کتابی، دقیق و خبری با بیان استاندارد ساعت و تاریخ (مناسب پیامک‌های اداری و بانکی)."
    override val ttsPersonaCalmDesc = "ریتم ملایم، شمرده و آرامش‌بخش با مکث‌های کوتاه و نفس‌گیری طبیعی بین جمله‌ها."
    override val ttsPersonaEnergeticDesc = "بیان پویا، سریع‌تر و سرزنده برای مرور سریع پیامک‌های روزانه."
    override val settingsTtsConversationalModeTitle = "خوانش محاوره‌ای و هوشمند اعداد، ساعت و تاریخ"
    override val settingsTtsConversationalModeDesc = "تبدیل خودکار تاریخ شمسی و میلادی، ساعت، مبالغ بانکی، شماره تلفن، کد تایید و عبارات کتابی به گفتار روان"
    override val downloadPause = "مکث"
    override val downloadResume = "ادامه دانلود"
    override val downloadPausedLabel = "متوقف شده"
    override val modelShareAction = "اشتراک‌گذاری"
    override val modelReceiveButton = "دریافت مدل از گوشی دیگر (Wi-Fi / بلوتوث)"
    override val modelShareSendTitle = "ارسال مدل به گوشی دیگر"
    override val modelShareReceiveTitle = "دریافت مدل از گوشی دیگر"
    override val modelSharePackaging = "در حال آماده‌سازی بسته استاندارد مدل..."
    override val modelShareReadySubtitle = "در گوشی مقصد که AVA SMS نصب دارد، گزینه «دریافت مدل از گوشی دیگر» را بزنید و از طریق Wi-Fi یا بلوتوث دریافت کنید."
    override val modelShareWifiTab = "Wi-Fi محلی"
    override val modelShareBluetoothTab = "بلوتوث"
    override val modelShareFileTab = "فایل (.avamodel)"
    override val modelShareWifiReadyTitle = "سرور استاندارد Wi-Fi (mDNS + HTTP) آماده است"
    override val modelShareWifiAddressLabel = "آدرس محلی (در صورت نیاز به اتصال دستی)"
    override val modelShareWifiHint = "هر دو گوشی به یک Wi-Fi یا هات‌اسپات متصل باشند تا بدون اینترنت و با سرعت بالا منتقل شود."
    override val modelShareBluetoothReady = "سرور بلوتوث استاندارد (RFCOMM) فعال و آماده دریافت اتصال است"
    override val modelShareBluetoothNeedPermission = "برای اشتراک‌گذاری مستقیم از طریق بلوتوث، دسترسی بلوتوث را تایید کنید."
    override val modelShareBluetoothGrantPermission = "تایید دسترسی بلوتوث"
    override val modelShareBluetoothDisabled = "بلوتوث گوشی خاموش است. برای ارسال یا دریافت مستقیم، بلوتوث را روشن کنید."
    override val modelShareBluetoothOpenSettings = "تنظیمات بلوتوث گوشی"
    override val modelShareBluetoothNoHardware = "سخت‌افزار بلوتوث روی این دستگاه در دسترس نیست."
    override val modelShareSystemShareButton = "ارسال با اشتراک سیستمی (بلوتوث OPP / Quick Share)"
    override val modelShareSystemShareDesc = "ارسال فایل استاندارد .avamodel از طریق بلوتوث سیستم، Quick Share یا Wi-Fi Direct"
    override val modelShareScanningWifi = "در حال جستجوی گوشی‌های دارای AVA SMS روی شبکه Wi-Fi..."
    override val modelShareNoWifiPeersYet = "هنوز گوشی فرستنده‌ای روی این Wi-Fi پیدا نشد. مطمئن شوید صفحه اشتراک‌گذاری در گوشی فرستنده باز است."
    override val modelShareManualIpTitle = "اتصال دستی با آدرس IP (برای هات‌اسپات)"
    override val modelShareManualIpHint = "مثال: 192.168.43.1:48321"
    override val modelShareConnectReceive = "دریافت و نصب"
    override val modelSharePairedDevicesTitle = "گوشی‌های جفت‌شده (Paired) در بلوتوث"
    override val modelShareNoPairedDevices = "هیچ گوشی جفت‌شده‌ای یافت نشد. ابتدا دو گوشی را در تنظیمات بلوتوث جفت (Pair) کنید."
    override val modelShareBtReceiveHint = "صفحه «ارسال مدل» را روی گوشی فرستنده باز بگذارید و سپس روی نام آن گوشی بزنید."
    override val modelShareImportFileButton = "انتخاب فایل مدل (.avamodel)"
    override val modelShareImportFileDesc = "اگر فایل مدل را با بلوتوث معمولی (OPP) یا Quick Share دریافت کرده‌اید، اینجا انتخاب کنید تا خودکار نصب شود."
    override val modelShareTransferring = "در حال انتقال مدل..."
    override val modelShareInstalling = "در حال بررسی امنیتی و نصب مدل..."
    override val modelShareSentCountFormat = "%s انتقال موفق انجام شد"
    override val modelShareReceivedSuccessTitle = "مدل با موفقیت دریافت و نصب شد!"
    override val modelShareReceivedToast = "مدل دریافتی با موفقیت نصب و فعال شد"
    override val modelShareErrNetwork = "اتصال به گوشی فرستنده روی Wi-Fi برقرار نشد. یکسان بودن شبکه و آدرس IP را بررسی کنید."
    override val modelShareErrBluetooth = "اتصال بلوتوث برقرار نشد. مطمئن شوید صفحه ارسال روی گوشی فرستنده باز و بلوتوث روشن است."
    override val modelShareErrInvalidBundle = "فایل مدل نامعتبر یا ناقص است."
    override val modelShareErrGeneric = "انتقال مدل ناموفق بود؛ لطفاً دوباره تلاش کنید."
    override val modelShareRefresh = "جستجوی مجدد"
    override val modelShareDone = "بستن"
    override val messageTextSizeLabel = "اندازه متن"
    override val resetTextSize = "بازنشانی"
    override val draftLabel = "پیش‌نویس"
    override val quickTemplatesTitle = "پاسخ‌های سریع آفلاین"
    override val quickTemplatesEmpty = "هنوز قالبی نساخته‌اید. دکمه افزودن را بزنید."
    override val quickTemplatesAdd = "قالب جدید"
    override val quickTemplatesEdit = "ویرایش قالب"
    override val quickTemplatesTitleHint = "عنوان کوتاه (مثلاً: شماره کارت، آدرس)"
    override val quickTemplatesBodyHint = "متن پیامک... (می‌توانید از {date} و {time} استفاده کنید)"
    override val quickTemplatesVarHint = "کدهای {date} و {time} هنگام درج به‌صورت خودکار با تاریخ شمسی و ساعت فعلی جایگزین می‌شوند."
    override val quickTemplatesSavedToast = "قالب پاسخ سریع ذخیره شد"
    override val searchInChat = "جستجو در این گفتگو"
    override val searchInChatHint = "جستجو در پیام‌های این گفتگو..."
    override val searchInChatNoMatch = "موردی یافت نشد"
    override val searchPrevMatch = "نتیجه قبلی"
    override val searchNextMatch = "نتیجه بعدی"
    override val starMessage = "ستاره‌دار کردن پیام"
    override val unstarMessage = "حذف از ستاره‌دارها"
    override val messageStarredToast = "پیام به ستاره‌دارها اضافه شد"
    override val messageUnstarredToast = "ستاره پیام برداشته شد"
    override val starredMessagesTitle = "پیام‌های ستاره‌دار"
    override val starredMessagesEmptyTitle = "هنوز پیامی ستاره‌دار نشده است"
    override val starredMessagesEmptySubtitle = "در هر گفتگو، انگشتتان را روی پیام‌های مهم نگه دارید و «ستاره‌دار کردن» را بزنید تا همیشه آفلاین در دسترس باشند."
    override val starredInThisChat = "پیام‌های ستاره‌دار این گفتگو"
    override val openConversationAction = "رفتن به گفتگو"
    override val reactToMessage = "ارسال واکنش"
    override val reactionSentFormat = "واکنش %s برای طرف مقابل ارسال شد"
    override val reactionRemovedFormat = "حذف واکنش %s ارسال شد"
    override val reactionSmsHint = "واکنش به‌صورت پیامک استاندارد برای طرف مقابل ارسال می‌شود"
}

object EnStrings : AppStrings {
    override val isPersian = false
    override val appName = "AVA SMS"
    override val searchPlaceholder = "Search messages & contacts..."
    override val categoryAll = "All"
    override val categoryPersonal = "Personal"
    override val categoryOtp = "OTP"
    override val categoryBanking = "Banking"
    override val categoryPromotions = "Promotions"
    override val defaultSmsBannerTitle = "Set as default SMS app"
    override val defaultSmsBannerSubtitle = "Make AVA SMS your default messaging app to send, receive, and organize all texts."
    override val setAsDefault = "Set default"
    override val defaultSmsActive = "Active as your default SMS app"
    override val permissionTitle = "SMS & Contacts Access"
    override val permissionSubtitle = "Grant SMS, Contacts, and Phone permissions to read your inbox, display contact names, and select SIM cards."
    override val grantPermissions = "Grant permissions"
    override val emptyInboxTitle = "Your inbox is clear"
    override val emptyInboxSubtitle = "Start a new conversation or wait for incoming messages."
    override val emptyCategoryTitle = "No messages here yet"
    override val emptyCategorySubtitle = "Messages matching this category are organized here automatically."
    override val emptyArchiveTitle = "No archived conversations"
    override val emptyArchiveSubtitle = "Conversations you archive will stay safely tucked away here."
    override val emptyScheduledTitle = "No scheduled messages"
    override val emptyScheduledSubtitle = "Tap the clock icon inside any chat to schedule a message for later."
    override val pinnedSection = "Pinned"
    override val conversationsSection = "Conversations"
    override val newMessage = "New message"
    override val archived = "Archived"
    override val scheduled = "Scheduled"
    override val settings = "Settings"
    override val inbox = "Inbox"
    override val pin = "Pin"
    override val unpin = "Unpin"
    override val archive = "Archive"
    override val unarchive = "Unarchive"
    override val delete = "Delete"
    override val markAsRead = "Mark read"
    override val cancel = "Cancel"
    override val confirm = "Confirm"
    override val save = "Save"
    override val send = "Send"
    override val sendNow = "Send now"
    override val copyCode = "Copy code"
    override val codeCopied = "OTP code copied"
    override val messageCopied = "Message copied"
    override val copyText = "Copy text"
    override val typeMessage = "Text message..."
    override val recipientHint = "Contact name or phone number..."
    override val contactsHeader = "Contacts"
    override val startChat = "Start chat with"
    override val simSlotFormat = "SIM %d"
    override val chooseSim = "Choose SIM"
    override val scheduleMessage = "Schedule SMS"
    override val scheduleTitle = "Schedule Message"
    override val scheduleQuick15Min = "In 15 minutes"
    override val scheduleQuick1Hour = "In 1 hour"
    override val scheduleQuickTonight = "Tonight at 21:00"
    override val scheduleQuickTomorrow = "Tomorrow at 09:00"
    override val customDateTime = "Custom date & time"
    override val pickDate = "Pick date"
    override val pickTime = "Pick time"
    override val scheduleConfirm = "Schedule"
    override val scheduledSuccess = "Message scheduled"
    override val scheduledPastError = "Please choose a time in the future"
    override val scheduledBannerTitle = "Scheduled message"
    override val statusPending = "Scheduled"
    override val statusSent = "Sent"
    override val statusDelivered = "Delivered"
    override val statusFailed = "Failed"
    override val statusCancelled = "Cancelled"
    override val changeCategory = "Change category"
    override val autoCategoryOption = "Automatic smart detection"
    override val deleteThreadTitle = "Delete conversation"
    override val deleteThreadMessage = "Selected messages will move to Trash and can be restored before auto-deletion."
    override val deleteMessageTitle = "Delete message"
    override val selectedCountSuffix = "selected"
    override val settingsLanguage = "Language & Calendar"
    override val settingsLanguageSystem = "Follow system"
    override val settingsLanguagePersian = "فارسی (Jalali calendar)"
    override val settingsLanguageEnglish = "English (Gregorian)"
    override val settingsAppearance = "Appearance"
    override val settingsTheme = "Theme mode"
    override val settingsThemeSystem = "System"
    override val settingsThemeLight = "Light"
    override val settingsThemeDark = "Dark"
    override val settingsDynamicColor = "Dynamic color (Material You)"
    override val settingsDynamicColorDesc = "Match app colors to your device wallpaper on Android 12+"
    override val settingsMessaging = "Messaging & Dual SIM"
    override val settingsDefaultSim = "Default sending SIM"
    override val settingsDefaultSimAsk = "Choose per conversation"
    override val settingsDefaultSmsStatus = "Default SMS status"
    override val settingsAbout = "About AVA SMS"
    override val settingsAboutDesc = "Private, offline-first default SMS replacement with smart categories and Jalali/Gregorian support."
    override val defaultSmsRequiredAction = "Set AVA SMS as your default SMS app first to delete or modify system SMS records."
    override val callContact = "Call"
    override val back = "Back"
    override val moreOptions = "More options"
    override val selectConversationPrompt = "Select a conversation to view messages"
    override val noSearchResults = "No matching results"
    override val clearSearch = "Clear search"
    override val notificationDirectReply = "Reply"
    override val notificationMarkRead = "Mark read"
    override val notificationCopyOtp = "Copy code"
    override val scheduledSentNotification = "Scheduled SMS sent"
    override val voiceInput = "Offline voice typing"
    override val voiceListening = "Listening... speak now"
    override val voiceOfflineBadge = "Offline"
    override val voiceStop = "Stop dictation"
    override val voiceMicPermissionDenied = "Microphone permission is required for voice typing."
    override val voiceUnavailable = "On-device speech recognition is not available on this device."
    override val voiceNoMatch = "Didn't catch that. Please try again."
    override val voiceOfflinePackMissing = "Offline speech pack not installed for this language. Please download it in Android Speech Recognition settings."
    override val voiceGenericError = "Voice recognition error. Please try again."
    override val voiceLangFa = "فارسی"
    override val voiceLangEn = "EN"
    override val voiceHoldToSpeakHint = "Hold the mic button while speaking"
    override val voiceSlideToCancel = "Slide to cancel"
    override val voiceReleaseToCancel = "Release to cancel"
    override val voiceFinalizing = "Converting speech to text..."
    override val voiceCancelled = "Dictation cancelled"
    override val voiceOfflineDialogTitle = "Offline Speech Pack Missing"
    override val voiceOfflineDialogBody = "To use voice typing completely offline, install the Persian or English offline speech pack on your device. You can start an automatic download or open Android Speech Settings."
    override val voiceDownloadPackButton = "Download Offline Pack"
    override val voiceDownloadStarted = "Offline language pack download requested"
    override val voiceOpenSpeechSettings = "Open Speech Settings"
    override val voiceCheckingSupport = "Checking device offline speech support..."
    override val voiceDownloadingPack = "Downloading offline speech pack..."
    override val voiceDownloadScheduled = "Download scheduled in the background (usually waits for Wi-Fi). You can also manage packs in Speech Settings."
    override val voiceDownloadSuccess = "Offline speech pack is ready! Hold the mic button to start dictating."
    override val voiceDownloadNetworkError = "Network error while downloading the speech pack. Check your internet connection and try again."
    override val voiceDownloadFailedGeneric = "Device speech service could not complete auto-download (error %d). Try Speech Settings or switch to standard speech recognition."
    override val voiceOfflineNotSupportedByDevice = "This device's on-device speech engine does not offer an auto-downloadable offline pack for this language. You can switch to standard speech recognition or install packs in Google Speech settings."
    override val voiceUseStandardRecognizer = "Use Standard Speech Recognition"
    override val voiceStandardModeEnabled = "Standard speech recognition enabled; hold mic to speak"
    override val voiceUpdateSpeechServices = "Update Speech Services by Google"
    override val voiceStandardBadge = "Standard"
    override val voiceRetryDownload = "Retry Download"
    override val settingsVoiceSectionTitle = "Offline Voice & Speech Models"
    override val settingsVoiceSectionSubtitle = "Download free, open-source Vosk models once and dictate messages 100% offline anytime."
    override val settingsVoiceEngineTitle = "Active Speech Engine"
    override val settingsVoiceEngineVosk = "Vosk Offline Engine (Recommended)"
    override val settingsVoiceEngineVoskDesc = "100% offline using selectable free models, no Google account needed"
    override val settingsVoiceEngineAndroidOffline = "Android On-Device Speech"
    override val settingsVoiceEngineAndroidOfflineDesc = "Uses offline speech packs installed via Android system settings"
    override val settingsVoiceEngineAndroidStandard = "Standard Device Speech"
    override val settingsVoiceEngineAndroidStandardDesc = "Default phone speech recognizer (may require internet)"
    override val settingsVoiceDefaultLangTitle = "Default Dictation Language"
    override val settingsVoiceDefaultLangFollowApp = "Follow app language"
    override val settingsVoiceMicGranted = "Mic permission granted"
    override val settingsVoiceMicMissing = "Mic permission needed"
    override val settingsVoiceMicGrantAction = "Allow"
    override val settingsVoiceStorageUsed = "Models storage"
    override val settingsVoiceModelsCatalogTitle = "Free Offline Speech Models"
    override val settingsVoiceFilterAll = "All"
    override val settingsVoiceFreeOpenSource = "Free"
    override val settingsVoiceRecommended = "Recommended"
    override val settingsVoiceActiveModel = "Active"
    override val settingsVoiceSelectModel = "Set as Active"
    override val settingsVoiceDownloadFree = "Download Free"
    override val settingsVoiceExtracting = "Extracting & preparing model..."
    override val settingsVoiceDeleteModelTitle = "Delete Speech Model"
    override val settingsVoiceDeleteModelMessage = "Remove this offline speech model from device storage? You can re-download it free anytime."
    override val settingsVoiceModelInstalledToast = "Offline speech model installed and activated"
    override val settingsVoiceModelDeletedToast = "Speech model removed from storage"
    override val settingsVoiceModelActivatedToast = "Active speech model updated"
    override val settingsVoiceErrNoInternet = "No internet connection. Connect to Wi-Fi or mobile data to download."
    override val settingsVoiceErrServer = "Download interrupted by server. Check your connection and retry."
    override val settingsVoiceErrStorage = "Not enough free storage space to install this model."
    override val settingsVoiceErrExtract = "Downloaded archive was incomplete. Please retry download."
    override val settingsVoiceErrUnknown = "Unexpected download error. Please try again."
    override val settingsVoiceSystemToolsTitle = "System Speech Tools"
    override val voiceDialogOpenModelSettings = "Browse & Download Models in Settings"
    override val voiceDialogQuickDownload = "Quick Download Recommended Model"
    override val voiceDialogVoskMissingBody = "No free offline speech model is downloaded for this language yet. You can download the recommended model right here or choose from multiple free models in Settings."
    override val unreadDividerSingle = "1 Unread Message"
    override val unreadDividerMultipleFormat = "%s Unread Messages"
    override val unreadBadgeNew = "New"
    override val smsErrorPermission = "SMS sending permission is required to send messages."
    override val smsErrorInvalidRecipient = "Cannot send SMS to this sender ID or invalid number."
    override val smsErrorNoService = "No cellular service on the selected SIM. SMS could not be sent."
    override val smsErrorRadioOff = "Airplane mode is on or SIM radio is off. SMS could not be sent."
    override val smsErrorLimitExceeded = "System SMS rate limit reached. Please wait a moment and retry."
    override val smsErrorShortCodeBlocked = "Sending to this short code is blocked by Android settings."
    override val smsErrorGeneric = "Failed to send SMS. Check your selected SIM card and balance."
    override val retrySend = "Retry send"
    override val ttsSpeakMessage = "Read message aloud"
    override val ttsStopSpeaking = "Stop voice playback"
    override val ttsPreviewDraft = "Listen draft"
    override val ttsSourceIncoming = "Received message"
    override val ttsSourceSent = "Sent message"
    override val ttsSourceDraft = "Draft preview"
    override val ttsUnavailable = "Text-to-speech engine is not available on this device."
    override val ttsMissingVoiceTitle = "Speech Voice Pack Missing"
    override val ttsMissingVoiceBodyFa = "The Persian voice pack is not installed in your phone's Text-to-Speech engine. Install it via Android TTS settings or Speech Services by Google below."
    override val ttsMissingVoiceBodyEn = "The English voice pack is not installed in your phone's Text-to-Speech engine. Use the shortcuts below to install it."
    override val ttsInstallVoiceData = "Install TTS Voice Data"
    override val ttsOpenSystemSettings = "Open Phone TTS Settings"
    override val settingsTtsTitle = "Voice Playback (Text-to-Speech)"
    override val settingsTtsSubtitle = "Adjust speed and voice pitch for reading received, sent, and draft messages aloud."
    override val settingsTtsSpeed = "Reading speed"
    override val settingsTtsPitch = "Voice pitch & tone"
    override val settingsTtsReset = "Reset default"
    override val settingsTtsTestPersian = "Test Persian"
    override val settingsTtsTestEnglish = "Test English"
    override val settingsTtsSampleFa = "سلام! مبلغ ۱,۲۵۰,۰۰۰ تومان در تاریخ ۱۴۰۴/۰۹/۱۲ ساعت ۱۴:۳۰ به حساب شما واریز گردید. کد تایید: ۴۸۲۹۱۶"
    override val settingsTtsSampleEn = "Hello! Your transfer of $1,250 on 2026/12/03 at 14:30 succeeded. Verification code: 482916."
    override val settingsTtsVoiceReady = "Ready"
    override val settingsTtsVoiceMissing = "Not installed"
    override val ttsSynthesizing = "Synthesizing voice..."
    override val ttsBadgeNeural = "Neural"
    override val ttsBadgeSystem = "System"
    override val settingsTtsEngineTitle = "Text-to-Speech Method (TTS Engine)"
    override val settingsTtsEngineNeural = "Built-in Neural Offline Engine (Recommended)"
    override val settingsTtsEngineNeuralDesc = "100% phone-independent natural Persian & English voices (Sherpa-ONNX / Piper)"
    override val settingsTtsEngineHybrid = "Smart Hybrid (Neural + System Fallback)"
    override val settingsTtsEngineHybridDesc = "Uses installed neural voice first, falls back to phone's Android TTS if available"
    override val settingsTtsEngineSystem = "Android System TTS Engine"
    override val settingsTtsEngineSystemDesc = "Uses your phone's built-in TTS engine (depends on installed system voice packs)"
    override val settingsTtsModelsCatalogTitle = "Free Offline Neural Voice Models"
    override val settingsTtsModelsCatalogSubtitle = "Download once and enjoy multiple natural female & male Persian and English voices 100% offline."
    override val settingsTtsVoicePreview = "Preview"
    override val settingsTtsDeleteModelTitle = "Delete Voice Model"
    override val settingsTtsDeleteModelMessage = "Remove this offline neural voice model from storage? You can re-download it free anytime."
    override val settingsTtsModelInstalledToast = "Neural voice model installed and activated"
    override val settingsTtsModelActivatedToast = "Active TTS voice model updated"
    override val settingsTtsModelDeletedToast = "Voice model removed from storage"
    override val settingsTtsSystemToolsTitle = "Phone System TTS Tools"
    override val ttsNeuralMissingTitle = "Neural Voice Model Not Installed"
    override val ttsNeuralMissingBodyFa = "To read Persian messages aloud without depending on your phone's TTS, download a free built-in Persian neural voice. Once downloaded, it works 100% offline."
    override val ttsNeuralMissingBodyEn = "To read English messages aloud independently of your phone's TTS, download a free built-in English neural voice."
    override val ttsNeuralQuickDownload = "Quick Download Recommended Voice"
    override val ttsNeuralOpenSettings = "Browse & Choose Voices in Settings"
    override val ttsSwitchToSystem = "Switch to Android System TTS"
    override val ttsSystemModeEnabled = "Switched to Android System TTS"
    override val settingsTtsGenderTitle = "Voice Gender"
    override val settingsTtsGenderAuto = "Auto"
    override val settingsTtsGenderFemale = "Female"
    override val settingsTtsGenderMale = "Male"
    override val ttsGenderBadgeFemale = "Female"
    override val ttsGenderBadgeMale = "Male"
    override val settingsTtsFemaleModelHint = "Download the dedicated Haaniye Persian female neural voice for the most realistic female playback."
    override val settingsTtsDownloadFemaleAction = "Download Haaniye"
    override val settingsTtsPersonaTitle = "Voice Personality & Style"
    override val ttsPersonaConversational = "Everyday"
    override val ttsPersonaFriendly = "Warm & Friendly"
    override val ttsPersonaFormal = "Formal & News"
    override val ttsPersonaCalm = "Calm & Soft"
    override val ttsPersonaEnergetic = "Energetic"
    override val ttsPersonaConversationalDesc = "Natural daily spoken rhythm with colloquial time/date wording and human breathing pauses."
    override val ttsPersonaFriendlyDesc = "Warm, expressive, and approachable tone ideal for everyday personal chats."
    override val ttsPersonaFormalDesc = "Crisp, steady news-anchor diction with formal numbers, dates, and 24-hour times."
    override val ttsPersonaCalmDesc = "Relaxed, gentle pace with softer pauses for comfortable long message listening."
    override val ttsPersonaEnergeticDesc = "Upbeat, lively pacing for quickly skimming incoming texts."
    override val settingsTtsConversationalModeTitle = "Conversational & Smart Date/Time/Number Reading"
    override val settingsTtsConversationalModeDesc = "Automatically speaks Jalali & Gregorian dates, clocks, bank amounts, phone numbers, and OTPs naturally"
    override val downloadPause = "Pause"
    override val downloadResume = "Resume"
    override val downloadPausedLabel = "Paused"
    override val modelShareAction = "Share"
    override val modelReceiveButton = "Receive Model from Another Phone (Wi-Fi / Bluetooth)"
    override val modelShareSendTitle = "Share Model to Another Phone"
    override val modelShareReceiveTitle = "Receive Model from Another Phone"
    override val modelSharePackaging = "Packaging standard model bundle..."
    override val modelShareReadySubtitle = "On the receiving phone with AVA SMS installed, tap \"Receive Model\" and connect via Wi-Fi or Bluetooth."
    override val modelShareWifiTab = "Local Wi-Fi"
    override val modelShareBluetoothTab = "Bluetooth"
    override val modelShareFileTab = "File (.avamodel)"
    override val modelShareWifiReadyTitle = "Standard Wi-Fi Server (mDNS + HTTP) Active"
    override val modelShareWifiAddressLabel = "Local Address (for manual hotspot connect)"
    override val modelShareWifiHint = "Keep both phones on the same Wi-Fi or mobile hotspot for fast offline transfer."
    override val modelShareBluetoothReady = "Standard Bluetooth RFCOMM server is active and waiting for connection"
    override val modelShareBluetoothNeedPermission = "Grant Bluetooth permission to share or receive models directly over Bluetooth."
    override val modelShareBluetoothGrantPermission = "Allow Bluetooth"
    override val modelShareBluetoothDisabled = "Bluetooth is turned off. Turn it on in system settings to transfer over Bluetooth."
    override val modelShareBluetoothOpenSettings = "Bluetooth Settings"
    override val modelShareBluetoothNoHardware = "Bluetooth hardware is unavailable on this device."
    override val modelShareSystemShareButton = "System Share (Bluetooth OPP / Quick Share)"
    override val modelShareSystemShareDesc = "Send the standard .avamodel file via Android Bluetooth, Quick Share, or Wi-Fi Direct"
    override val modelShareScanningWifi = "Scanning local Wi-Fi for nearby AVA SMS senders..."
    override val modelShareNoWifiPeersYet = "No AVA SMS sender found on this Wi-Fi yet. Keep the Share screen open on the sending phone."
    override val modelShareManualIpTitle = "Manual IP:Port Connect (Hotspot fallback)"
    override val modelShareManualIpHint = "e.g. 192.168.43.1:48321"
    override val modelShareConnectReceive = "Receive & Install"
    override val modelSharePairedDevicesTitle = "Paired Bluetooth Devices"
    override val modelShareNoPairedDevices = "No paired devices found. Pair both phones in Android Bluetooth settings first."
    override val modelShareBtReceiveHint = "Keep the Share screen open on the sending phone, then tap its name below."
    override val modelShareImportFileButton = "Pick .avamodel File"
    override val modelShareImportFileDesc = "If you received a .avamodel file via standard Bluetooth OPP or Quick Share, pick it here to install."
    override val modelShareTransferring = "Transferring model..."
    override val modelShareInstalling = "Verifying & installing model..."
    override val modelShareSentCountFormat = "%s transfer(s) completed"
    override val modelShareReceivedSuccessTitle = "Model Received & Installed!"
    override val modelShareReceivedToast = "Shared model installed and activated"
    override val modelShareErrNetwork = "Could not connect to the sender over Wi-Fi. Check that both phones share the same network."
    override val modelShareErrBluetooth = "Bluetooth connection failed. Ensure Bluetooth is on and Share is open on the sender phone."
    override val modelShareErrInvalidBundle = "The received model bundle is invalid or incomplete."
    override val modelShareErrGeneric = "Model transfer failed. Please try again."
    override val modelShareRefresh = "Rescan"
    override val modelShareDone = "Close"
    override val messageTextSizeLabel = "Text size"
    override val resetTextSize = "Reset"
    override val draftLabel = "Draft"
    override val quickTemplatesTitle = "Offline Quick Templates"
    override val quickTemplatesEmpty = "No templates yet. Tap Add to create one."
    override val quickTemplatesAdd = "New Template"
    override val quickTemplatesEdit = "Edit Template"
    override val quickTemplatesTitleHint = "Short title (e.g. Address, Bank Card)"
    override val quickTemplatesBodyHint = "Message body... (supports {date} and {time})"
    override val quickTemplatesVarHint = "{date} and {time} automatically expand to the current date and time offline."
    override val quickTemplatesSavedToast = "Quick template saved"
    override val searchInChat = "Search in conversation"
    override val searchInChatHint = "Search messages in this chat..."
    override val searchInChatNoMatch = "No matches"
    override val searchPrevMatch = "Previous match"
    override val searchNextMatch = "Next match"
    override val starMessage = "Star message"
    override val unstarMessage = "Remove star"
    override val messageStarredToast = "Message starred"
    override val messageUnstarredToast = "Star removed"
    override val starredMessagesTitle = "Starred Messages"
    override val starredMessagesEmptyTitle = "No starred messages yet"
    override val starredMessagesEmptySubtitle = "Long-press any important SMS in a chat and tap Star to keep it saved offline here."
    override val starredInThisChat = "Starred in this chat"
    override val openConversationAction = "Jump to chat"
    override val reactToMessage = "React"
    override val reactionSentFormat = "Sent %s reaction"
    override val reactionRemovedFormat = "Removed %s reaction"
    override val reactionSmsHint = "Sent as a standard SMS reaction to the recipient"
}

val LocalAppStrings = staticCompositionLocalOf<AppStrings> { EnStrings }
