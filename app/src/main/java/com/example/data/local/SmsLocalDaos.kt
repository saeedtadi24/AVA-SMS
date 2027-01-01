package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ThreadMetadataDao {
    @Query("SELECT * FROM thread_metadata")
    fun observeAllMetadata(): Flow<List<ThreadMetadataEntity>>

    @Query("SELECT * FROM thread_metadata WHERE threadKey = :threadKey LIMIT 1")
    suspend fun getByKey(threadKey: String): ThreadMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(metadata: ThreadMetadataEntity)

    @Query("SELECT * FROM thread_metadata WHERE isArchived = 1")
    suspend fun getAllArchivedSync(): List<ThreadMetadataEntity>

    @Query("DELETE FROM thread_metadata WHERE threadKey = :threadKey")
    suspend fun deleteByKey(threadKey: String)
}

@Dao
interface ScheduledSmsDao {
    @Query("SELECT * FROM scheduled_sms ORDER BY scheduledAtMillis ASC")
    fun observeAllScheduled(): Flow<List<ScheduledSmsEntity>>

    @Query("SELECT * FROM scheduled_sms WHERE status = 'PENDING' ORDER BY scheduledAtMillis ASC")
    suspend fun getPendingScheduled(): List<ScheduledSmsEntity>

    @Query("SELECT * FROM scheduled_sms ORDER BY scheduledAtMillis ASC")
    suspend fun getAllSync(): List<ScheduledSmsEntity>

    @Query("SELECT * FROM scheduled_sms WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ScheduledSmsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ScheduledSmsEntity): Long

    @Query("UPDATE scheduled_sms SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String)

    @Query("UPDATE scheduled_sms SET body = :body, scheduledAtMillis = :scheduledAtMillis, status = 'PENDING' WHERE id = :id")
    suspend fun updateScheduled(id: Long, body: String, scheduledAtMillis: Long)

    @Query("DELETE FROM scheduled_sms WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM scheduled_sms WHERE status = 'SENT'")
    suspend fun deleteAllSent()
}

@Dao
interface QuickTemplateDao {
    @Query("SELECT * FROM quick_templates ORDER BY createdAtMillis DESC, id DESC")
    fun observeAll(): Flow<List<QuickTemplateEntity>>

    @Query("SELECT COUNT(*) FROM quick_templates")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: QuickTemplateEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<QuickTemplateEntity>)

    @Query("UPDATE quick_templates SET title = :title, body = :body WHERE id = :id")
    suspend fun update(id: Long, title: String, body: String)

    @Query("DELETE FROM quick_templates WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface StarredMessageDao {
    @Query("SELECT * FROM starred_messages ORDER BY starredAtMillis DESC")
    fun observeAll(): Flow<List<StarredMessageEntity>>

    @Query("SELECT messageId FROM starred_messages")
    fun observeStarredIds(): Flow<List<Long>>

    @Query("SELECT * FROM starred_messages WHERE messageId = :messageId LIMIT 1")
    suspend fun getByMessageId(messageId: Long): StarredMessageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: StarredMessageEntity)

    @Query("DELETE FROM starred_messages WHERE messageId = :messageId")
    suspend fun deleteByMessageId(messageId: Long)
}

@Dao
interface CategoryRuleDao {
    @Query("SELECT * FROM category_rules ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<CategoryRuleEntity>>

    @Query("SELECT * FROM category_rules ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllSync(): List<CategoryRuleEntity>

    @Query("SELECT * FROM category_rules WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CategoryRuleEntity?

    @Query("SELECT COUNT(*) FROM category_rules")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CategoryRuleEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(entities: List<CategoryRuleEntity>)

    @Query("DELETE FROM category_rules WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomById(id: String)
}

@Dao
interface BlockedRuleDao {
    @Query("SELECT * FROM blocked_rules ORDER BY createdAtMillis DESC, id DESC")
    fun observeAll(): Flow<List<BlockedRuleEntity>>

    @Query("SELECT * FROM blocked_rules")
    suspend fun getAllSync(): List<BlockedRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: BlockedRuleEntity): Long

    @Query("DELETE FROM blocked_rules WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM blocked_rules WHERE isKeyword = 0 AND value = :value")
    suspend fun deleteBySenderValue(value: String)
}

@Dao
interface TrashMessageDao {
    @Query("SELECT * FROM trash_messages ORDER BY deletedAtMillis DESC, dateMillis DESC, id DESC")
    fun observeAll(): Flow<List<TrashMessageEntity>>

    @Query("SELECT COUNT(*) FROM trash_messages")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM trash_messages WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TrashMessageEntity?

    @Query("SELECT * FROM trash_messages WHERE trashGroupId = :groupId ORDER BY dateMillis ASC")
    suspend fun getByGroupId(groupId: String): List<TrashMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<TrashMessageEntity>)

    @Query("DELETE FROM trash_messages WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM trash_messages WHERE trashGroupId = :groupId")
    suspend fun deleteByGroupId(groupId: String)

    @Query("DELETE FROM trash_messages WHERE deletedAtMillis <= :cutoffMillis")
    suspend fun deleteOlderThan(cutoffMillis: Long): Int

    @Query("DELETE FROM trash_messages")
    suspend fun clearAll()
}

@Dao
interface SmsMessageMetaDao {
    @Query("SELECT * FROM sms_message_meta WHERE messageId = :messageId LIMIT 1")
    suspend fun getById(messageId: Long): SmsMessageMetaEntity?

    @Query("SELECT * FROM sms_message_meta WHERE messageId IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<SmsMessageMetaEntity>

    @Query("SELECT * FROM sms_message_meta")
    suspend fun getAllSync(): List<SmsMessageMetaEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SmsMessageMetaEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<SmsMessageMetaEntity>)

    @Query("DELETE FROM sms_message_meta WHERE messageId = :messageId")
    suspend fun deleteById(messageId: Long)
}
