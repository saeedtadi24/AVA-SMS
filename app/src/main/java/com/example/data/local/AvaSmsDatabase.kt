package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ThreadMetadataEntity::class,
        ScheduledSmsEntity::class,
        QuickTemplateEntity::class,
        StarredMessageEntity::class,
        CategoryRuleEntity::class,
        BlockedRuleEntity::class,
        FinanceAccountEntity::class,
        FinanceCategoryEntity::class,
        ManualVoucherEntity::class,
        SmsTxMetadataEntity::class,
        MonthlyBudgetEntity::class,
        DebtRecordEntity::class,
        CustomBankRuleEntity::class,
        EmergencyContactEntity::class,
        SosWidgetEntity::class,
        SosHistoryEntity::class,
        TrashMessageEntity::class,
        SmsMessageMetaEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class AvaSmsDatabase : RoomDatabase() {
    abstract fun threadMetadataDao(): ThreadMetadataDao
    abstract fun scheduledSmsDao(): ScheduledSmsDao
    abstract fun quickTemplateDao(): QuickTemplateDao
    abstract fun starredMessageDao(): StarredMessageDao
    abstract fun categoryRuleDao(): CategoryRuleDao
    abstract fun blockedRuleDao(): BlockedRuleDao
    abstract fun financeAccountDao(): FinanceAccountDao
    abstract fun financeCategoryDao(): FinanceCategoryDao
    abstract fun manualVoucherDao(): ManualVoucherDao
    abstract fun smsTxMetadataDao(): SmsTxMetadataDao
    abstract fun monthlyBudgetDao(): MonthlyBudgetDao
    abstract fun debtRecordDao(): DebtRecordDao
    abstract fun customBankRuleDao(): CustomBankRuleDao
    abstract fun emergencyContactDao(): EmergencyContactDao
    abstract fun sosWidgetDao(): SosWidgetDao
    abstract fun sosHistoryDao(): SosHistoryDao
    abstract fun trashMessageDao(): TrashMessageDao
    abstract fun smsMessageMetaDao(): SmsMessageMetaDao

    companion object {
        @Volatile
        private var INSTANCE: AvaSmsDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE thread_metadata ADD COLUMN draftText TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE thread_metadata ADD COLUMN draftUpdatedAtMillis INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `quick_templates` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `body` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `starred_messages` (
                        `messageId` INTEGER PRIMARY KEY NOT NULL,
                        `threadId` INTEGER NOT NULL,
                        `address` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `body` TEXT NOT NULL,
                        `dateMillis` INTEGER NOT NULL,
                        `isIncoming` INTEGER NOT NULL,
                        `starredAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE thread_metadata ADD COLUMN manualCustomCategoryId TEXT DEFAULT NULL"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `category_rules` (
                        `id` TEXT PRIMARY KEY NOT NULL,
                        `name` TEXT NOT NULL,
                        `isBuiltIn` INTEGER NOT NULL DEFAULT 0,
                        `colorIndex` INTEGER NOT NULL DEFAULT 0,
                        `iconKey` TEXT NOT NULL DEFAULT 'folder',
                        `keywordsCsv` TEXT NOT NULL DEFAULT '',
                        `sendersCsv` TEXT NOT NULL DEFAULT '',
                        `alertMode` TEXT NOT NULL DEFAULT 'NORMAL',
                        `autoMarkRead` INTEGER NOT NULL DEFAULT 0,
                        `autoArchive` INTEGER NOT NULL DEFAULT 0,
                        `showInQuickBar` INTEGER NOT NULL DEFAULT 1,
                        `sortOrder` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `blocked_rules` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `value` TEXT NOT NULL,
                        `isKeyword` INTEGER NOT NULL DEFAULT 0,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `finance_accounts` (
                        `id` TEXT PRIMARY KEY NOT NULL,
                        `name` TEXT NOT NULL,
                        `type` TEXT NOT NULL DEFAULT 'BANK',
                        `bankName` TEXT NOT NULL DEFAULT '',
                        `cardLast4` TEXT NOT NULL DEFAULT '',
                        `openingBalanceRial` INTEGER NOT NULL DEFAULT 0,
                        `colorIndex` INTEGER NOT NULL DEFAULT 0,
                        `iconKey` TEXT NOT NULL DEFAULT 'bank',
                        `isDefault` INTEGER NOT NULL DEFAULT 0,
                        `createdAtMillis` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `finance_categories` (
                        `id` TEXT PRIMARY KEY NOT NULL,
                        `nameFa` TEXT NOT NULL,
                        `nameEn` TEXT NOT NULL,
                        `kind` TEXT NOT NULL DEFAULT 'EXPENSE',
                        `iconKey` TEXT NOT NULL DEFAULT 'category',
                        `colorIndex` INTEGER NOT NULL DEFAULT 0,
                        `keywordsCsv` TEXT NOT NULL DEFAULT '',
                        `isBuiltIn` INTEGER NOT NULL DEFAULT 0,
                        `sortOrder` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `manual_vouchers` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `type` TEXT NOT NULL DEFAULT 'EXPENSE',
                        `amountRial` INTEGER NOT NULL,
                        `accountId` TEXT NOT NULL,
                        `toAccountId` TEXT DEFAULT NULL,
                        `categoryId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `note` TEXT NOT NULL DEFAULT '',
                        `dateMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sms_tx_metadata` (
                        `messageId` INTEGER PRIMARY KEY NOT NULL,
                        `categoryId` TEXT DEFAULT NULL,
                        `accountId` TEXT DEFAULT NULL,
                        `note` TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `monthly_budgets` (
                        `categoryId` TEXT PRIMARY KEY NOT NULL,
                        `limitRial` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `debt_records` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `type` TEXT NOT NULL DEFAULT 'DEBT',
                        `title` TEXT NOT NULL,
                        `counterparty` TEXT NOT NULL DEFAULT '',
                        `amountRial` INTEGER NOT NULL,
                        `dueDateMillis` INTEGER NOT NULL,
                        `note` TEXT NOT NULL DEFAULT '',
                        `checkNumber` TEXT NOT NULL DEFAULT '',
                        `isSettled` INTEGER NOT NULL DEFAULT 0,
                        `settledAtMillis` INTEGER DEFAULT NULL,
                        `reminderEnabled` INTEGER NOT NULL DEFAULT 1,
                        `createdAtMillis` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_bank_rules` (
                        `id` TEXT PRIMARY KEY NOT NULL,
                        `bankName` TEXT NOT NULL,
                        `sendersCsv` TEXT NOT NULL,
                        `depositKeywordsCsv` TEXT NOT NULL DEFAULT 'واریز,بستانکار',
                        `withdrawalKeywordsCsv` TEXT NOT NULL DEFAULT 'برداشت,خرید,پرداخت,بدهکار',
                        `amountPrefixCsv` TEXT NOT NULL DEFAULT 'مبلغ',
                        `balancePrefixCsv` TEXT NOT NULL DEFAULT 'مانده,موجودی',
                        `defaultCurrency` TEXT NOT NULL DEFAULT 'RIAL',
                        `amountRegex` TEXT NOT NULL DEFAULT '',
                        `balanceRegex` TEXT NOT NULL DEFAULT '',
                        `depositRegex` TEXT NOT NULL DEFAULT '',
                        `withdrawalRegex` TEXT NOT NULL DEFAULT '',
                        `excludeRegex` TEXT NOT NULL DEFAULT '',
                        `sampleSmsBody` TEXT NOT NULL DEFAULT '',
                        `sampleSmsSender` TEXT NOT NULL DEFAULT '',
                        `isEnabled` INTEGER NOT NULL DEFAULT 1,
                        `createdAtMillis` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `emergency_contacts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `phoneNumber` TEXT NOT NULL,
                        `matchKey` TEXT NOT NULL,
                        `isPrimary` INTEGER NOT NULL DEFAULT 0,
                        `includeInManualSos` INTEGER NOT NULL DEFAULT 1,
                        `allowKeywordRequest` INTEGER NOT NULL DEFAULT 1,
                        `sortOrder` INTEGER NOT NULL DEFAULT 0,
                        `createdAtMillis` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sos_widgets` (
                        `appWidgetId` INTEGER PRIMARY KEY NOT NULL,
                        `label` TEXT NOT NULL,
                        `contactIdsCsv` TEXT NOT NULL DEFAULT '',
                        `lastSentAtMillis` INTEGER NOT NULL DEFAULT 0,
                        `lastSentStatus` TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sos_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `triggerSource` TEXT NOT NULL,
                        `requesterAddress` TEXT NOT NULL DEFAULT '',
                        `latitude` REAL DEFAULT NULL,
                        `longitude` REAL DEFAULT NULL,
                        `accuracyMeters` REAL DEFAULT NULL,
                        `batteryPercent` INTEGER NOT NULL DEFAULT -1,
                        `recipientCount` INTEGER NOT NULL DEFAULT 0,
                        `status` TEXT NOT NULL,
                        `note` TEXT NOT NULL DEFAULT '',
                        `timestampMillis` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trash_messages` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `originalMessageId` INTEGER NOT NULL,
                        `threadId` INTEGER NOT NULL,
                        `address` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `body` TEXT NOT NULL,
                        `dateMillis` INTEGER NOT NULL,
                        `isIncoming` INTEGER NOT NULL,
                        `subscriptionId` INTEGER NOT NULL DEFAULT -1,
                        `deletedAtMillis` INTEGER NOT NULL,
                        `smsType` INTEGER NOT NULL DEFAULT 1,
                        `wasStarred` INTEGER NOT NULL DEFAULT 0,
                        `trashGroupId` TEXT NOT NULL DEFAULT '',
                        `wasFromThreadDelete` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sms_message_meta` (
                        `messageId` INTEGER PRIMARY KEY NOT NULL,
                        `sentAtMillis` INTEGER NOT NULL DEFAULT 0,
                        `deliveredAtMillis` INTEGER NOT NULL DEFAULT 0,
                        `failedAtMillis` INTEGER NOT NULL DEFAULT 0,
                        `errorCode` INTEGER NOT NULL DEFAULT 0,
                        `serviceCenter` TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AvaSmsDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AvaSmsDatabase::class.java,
                    "ava_sms_local.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7
                    )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
