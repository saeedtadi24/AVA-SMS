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

    @Query("DELETE FROM thread_metadata WHERE threadKey = :threadKey")
    suspend fun deleteByKey(threadKey: String)
}

@Dao
interface ScheduledSmsDao {
    @Query("SELECT * FROM scheduled_sms ORDER BY scheduledAtMillis ASC")
    fun observeAllScheduled(): Flow<List<ScheduledSmsEntity>>

    @Query("SELECT * FROM scheduled_sms WHERE status = 'PENDING' ORDER BY scheduledAtMillis ASC")
    suspend fun getPendingScheduled(): List<ScheduledSmsEntity>

    @Query("SELECT * FROM scheduled_sms WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ScheduledSmsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ScheduledSmsEntity): Long

    @Query("UPDATE scheduled_sms SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String)

    @Query("DELETE FROM scheduled_sms WHERE id = :id")
    suspend fun deleteById(id: Long)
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
