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
    val manualCategory: String? = null,
    val draftText: String = "",
    val draftUpdatedAtMillis: Long = 0L,
    val manualCustomCategoryId: String? = null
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

@Entity(tableName = "quick_templates")
data class QuickTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val body: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "starred_messages")
data class StarredMessageEntity(
    @PrimaryKey val messageId: Long,
    val threadId: Long,
    val address: String,
    val displayName: String,
    val body: String,
    val dateMillis: Long,
    val isIncoming: Boolean,
    val starredAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "category_rules")
data class CategoryRuleEntity(
    @PrimaryKey val id: String,
    val name: String,
    val isBuiltIn: Boolean = false,
    val colorIndex: Int = 0,
    val iconKey: String = "folder",
    val keywordsCsv: String = "",
    val sendersCsv: String = "",
    val alertMode: String = "NORMAL",
    val autoMarkRead: Boolean = false,
    val autoArchive: Boolean = false,
    val showInQuickBar: Boolean = true,
    val sortOrder: Int = 0
)

@Entity(tableName = "blocked_rules")
data class BlockedRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val value: String,
    val isKeyword: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "trash_messages")
data class TrashMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val originalMessageId: Long,
    val threadId: Long,
    val address: String,
    val displayName: String,
    val body: String,
    val dateMillis: Long,
    val isIncoming: Boolean,
    val subscriptionId: Int = -1,
    val deletedAtMillis: Long = System.currentTimeMillis(),
    val smsType: Int = 1,
    val wasStarred: Boolean = false,
    val trashGroupId: String = "",
    val wasFromThreadDelete: Boolean = false
)

@Entity(tableName = "sms_message_meta")
data class SmsMessageMetaEntity(
    @PrimaryKey val messageId: Long,
    val sentAtMillis: Long = 0L,
    val deliveredAtMillis: Long = 0L,
    val failedAtMillis: Long = 0L,
    val errorCode: Int = 0,
    val serviceCenter: String = ""
)
