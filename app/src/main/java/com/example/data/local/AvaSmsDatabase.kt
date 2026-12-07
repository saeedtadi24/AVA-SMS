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
        BlockedRuleEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AvaSmsDatabase : RoomDatabase() {
    abstract fun threadMetadataDao(): ThreadMetadataDao
    abstract fun scheduledSmsDao(): ScheduledSmsDao
    abstract fun quickTemplateDao(): QuickTemplateDao
    abstract fun starredMessageDao(): StarredMessageDao
    abstract fun categoryRuleDao(): CategoryRuleDao
    abstract fun blockedRuleDao(): BlockedRuleDao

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

        fun getInstance(context: Context): AvaSmsDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AvaSmsDatabase::class.java,
                    "ava_sms_local.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
