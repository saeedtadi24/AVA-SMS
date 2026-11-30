package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "thread_metadata")
data class ThreadMetadataEntity(
    @PrimaryKey val threadKey: String,
    val threadId: Long,
    val isPinned: Boolean = false,
    val pinnedAtMillis: Long = 0L,
    val isArchived: Boolean = false,
    val manualCategory: String? = null
)

@Entity(tableName = "scheduled_sms")
data class ScheduledSmsEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val recipientAddress: String,
    val recipientName: String,
    val body: String,
    val subscriptionId: Int = -1,
    val scheduledAtMillis: Long,
    val status: String = "PENDING",
    val createdAtMillis: Long = System.currentTimeMillis()
)
