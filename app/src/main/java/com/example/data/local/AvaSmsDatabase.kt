package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ThreadMetadataEntity::class, ScheduledSmsEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AvaSmsDatabase : RoomDatabase() {
    abstract fun threadMetadataDao(): ThreadMetadataDao
    abstract fun scheduledSmsDao(): ScheduledSmsDao

    companion object {
        @Volatile
        private var INSTANCE: AvaSmsDatabase? = null

        fun getInstance(context: Context): AvaSmsDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AvaSmsDatabase::class.java,
                    "ava_sms_local.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
