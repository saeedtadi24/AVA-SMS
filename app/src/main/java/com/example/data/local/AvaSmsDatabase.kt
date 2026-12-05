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
        StarredMessageEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AvaSmsDatabase : RoomDatabase() {
    abstract fun threadMetadataDao(): ThreadMetadataDao
    abstract fun scheduledSmsDao(): ScheduledSmsDao
    abstract fun quickTemplateDao(): QuickTemplateDao
    abstract fun starredMessageDao(): StarredMessageDao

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

        fun getInstance(context: Context): AvaSmsDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AvaSmsDatabase::class.java,
                    "ava_sms_local.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
