package com.example.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.example.model.EmergencyContact
import com.example.model.SosDeliveryStatus
import com.example.model.SosHistoryEvent
import com.example.model.SosTriggerSource
import com.example.model.SosWidgetConfig
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "emergency_contacts")
data class EmergencyContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val phoneNumber: String,
    val matchKey: String,
    val isPrimary: Boolean = false,
    val includeInManualSos: Boolean = true,
    val allowKeywordRequest: Boolean = true,
    val sortOrder: Int = 0,
    val createdAtMillis: Long = 0L
) {
    fun toDomain(): EmergencyContact = EmergencyContact(
        id = id,
        name = name,
        phoneNumber = phoneNumber,
        matchKey = matchKey,
        isPrimary = isPrimary,
        includeInManualSos = includeInManualSos,
        allowKeywordRequest = allowKeywordRequest,
        sortOrder = sortOrder,
        createdAtMillis = createdAtMillis
    )
}

fun EmergencyContact.toEntity(): EmergencyContactEntity = EmergencyContactEntity(
    id = id,
    name = name,
    phoneNumber = phoneNumber,
    matchKey = matchKey,
    isPrimary = isPrimary,
    includeInManualSos = includeInManualSos,
    allowKeywordRequest = allowKeywordRequest,
    sortOrder = sortOrder,
    createdAtMillis = createdAtMillis
)

@Entity(tableName = "sos_widgets")
data class SosWidgetEntity(
    @PrimaryKey val appWidgetId: Int,
    val label: String,
    val contactIdsCsv: String = "",
    val lastSentAtMillis: Long = 0L,
    val lastSentStatus: String = ""
) {
    fun toDomain(): SosWidgetConfig = SosWidgetConfig(
        appWidgetId = appWidgetId,
        label = label,
        selectedContactIds = contactIdsCsv.split(',')
            .mapNotNull { it.trim().toLongOrNull() },
        lastSentAtMillis = lastSentAtMillis,
        lastSentStatus = lastSentStatus
    )
}

fun SosWidgetConfig.toEntity(): SosWidgetEntity = SosWidgetEntity(
    appWidgetId = appWidgetId,
    label = label,
    contactIdsCsv = selectedContactIds.distinct().joinToString(","),
    lastSentAtMillis = lastSentAtMillis,
    lastSentStatus = lastSentStatus
)

@Entity(tableName = "sos_history")
data class SosHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val triggerSource: String,
    val requesterAddress: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyMeters: Float? = null,
    val batteryPercent: Int = -1,
    val recipientCount: Int = 0,
    val status: String,
    val note: String = "",
    val timestampMillis: Long = 0L
) {
    fun toDomain(): SosHistoryEvent = SosHistoryEvent(
        id = id,
        triggerSource = runCatching { SosTriggerSource.valueOf(triggerSource) }
            .getOrDefault(SosTriggerSource.IN_APP_HOLD),
        requesterAddress = requesterAddress,
        latitude = latitude,
        longitude = longitude,
        accuracyMeters = accuracyMeters,
        batteryPercent = batteryPercent,
        recipientCount = recipientCount,
        status = runCatching { SosDeliveryStatus.valueOf(status) }
            .getOrDefault(SosDeliveryStatus.FAILED),
        note = note,
        timestampMillis = timestampMillis
    )
}

fun SosHistoryEvent.toEntity(): SosHistoryEntity = SosHistoryEntity(
    id = id,
    triggerSource = triggerSource.name,
    requesterAddress = requesterAddress,
    latitude = latitude,
    longitude = longitude,
    accuracyMeters = accuracyMeters,
    batteryPercent = batteryPercent,
    recipientCount = recipientCount,
    status = status.name,
    note = note,
    timestampMillis = timestampMillis
)

@Dao
interface EmergencyContactDao {
    @Query("SELECT * FROM emergency_contacts ORDER BY isPrimary DESC, sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<EmergencyContactEntity>>

    @Query("SELECT * FROM emergency_contacts ORDER BY isPrimary DESC, sortOrder ASC, id ASC")
    suspend fun getAllSync(): List<EmergencyContactEntity>

    @Query("SELECT * FROM emergency_contacts WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): EmergencyContactEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: EmergencyContactEntity): Long

    @Query("UPDATE emergency_contacts SET isPrimary = 0")
    suspend fun clearAllPrimary()

    @Query("DELETE FROM emergency_contacts WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface SosWidgetDao {
    @Query("SELECT * FROM sos_widgets ORDER BY appWidgetId ASC")
    fun observeAll(): Flow<List<SosWidgetEntity>>

    @Query("SELECT * FROM sos_widgets WHERE appWidgetId = :widgetId LIMIT 1")
    suspend fun getById(widgetId: Int): SosWidgetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SosWidgetEntity)

    @Query("UPDATE sos_widgets SET lastSentAtMillis = :timestamp, lastSentStatus = :status WHERE appWidgetId = :widgetId")
    suspend fun updateLastSent(widgetId: Int, timestamp: Long, status: String)

    @Query("UPDATE sos_widgets SET lastSentAtMillis = :timestamp, lastSentStatus = :status")
    suspend fun updateAllLastSent(timestamp: Long, status: String)

    @Query("DELETE FROM sos_widgets WHERE appWidgetId = :widgetId")
    suspend fun deleteById(widgetId: Int)
}

@Dao
interface SosHistoryDao {
    @Query("SELECT * FROM sos_history ORDER BY timestampMillis DESC, id DESC LIMIT 100")
    fun observeRecent(): Flow<List<SosHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SosHistoryEntity): Long

    @Query("DELETE FROM sos_history")
    suspend fun clearAll()
}
