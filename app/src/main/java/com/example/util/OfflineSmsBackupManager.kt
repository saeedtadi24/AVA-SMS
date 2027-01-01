package com.example.util

import com.example.model.CategoryAlertMode
import com.example.model.ConversationThread
import com.example.model.CustomCategoryRule
import com.example.model.DeliveryStatus
import com.example.model.ScheduledSmsItem
import com.example.model.ScheduledSmsStatus
import com.example.model.SmsCategory
import com.example.model.SmsMessage
import com.example.model.SmsMessageType
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class BackupFormat(val extension: String, val mimeType: String) {
    JSON(extension = "json", mimeType = "application/json"),
    CSV(extension = "csv", mimeType = "text/csv")
}

data class BackupSmsRecord(
    val address: String,
    val displayName: String = "",
    val body: String,
    val dateMillis: Long,
    val dateSentMillis: Long = 0L,
    val sentAtMillis: Long = 0L,
    val deliveredAtMillis: Long = 0L,
    val type: SmsMessageType = SmsMessageType.INBOX,
    val isRead: Boolean = true,
    val deliveryStatus: DeliveryStatus = DeliveryStatus.NONE,
    val subscriptionId: Int = -1,
    val serviceCenter: String = ""
)

data class BackupScheduledRecord(
    val recipientAddress: String,
    val recipientName: String = "",
    val body: String,
    val subscriptionId: Int = -1,
    val scheduledAtMillis: Long,
    val status: ScheduledSmsStatus = ScheduledSmsStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class BackupThreadMetaRecord(
    val address: String,
    val threadId: Long = -1L,
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val manualCategory: SmsCategory? = null
)

data class SmsBackupBundle(
    val formatVersion: Int = CURRENT_FORMAT_VERSION,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val messages: List<BackupSmsRecord> = emptyList(),
    val scheduledMessages: List<BackupScheduledRecord> = emptyList(),
    val threadMetadata: List<BackupThreadMetaRecord> = emptyList(),
    val customCategories: List<CustomCategoryRule> = emptyList()
) {
    val totalRecords: Int
        get() = messages.size + scheduledMessages.size

    companion object {
        const val CURRENT_FORMAT_VERSION = 2
    }
}

data class BackupExportSummary(
    val format: BackupFormat,
    val conversationCount: Int,
    val messageCount: Int,
    val scheduledCount: Int
)

data class BackupImportReport(
    val detectedFormat: BackupFormat,
    val messagesImported: Int = 0,
    val messagesSkipped: Int = 0,
    val scheduledImported: Int = 0,
    val scheduledSkipped: Int = 0,
    val categoriesImported: Int = 0,
    val threadMetaImported: Int = 0,
    val requiresDefaultSmsForMessages: Boolean = false
)

/**
 * Pure-Kotlin offline JSON & RFC-4180 CSV serializer/parser for SMS conversations
 * and scheduled messages. Designed to work strictly via Android Storage Access Framework
 * (CreateDocument / OpenDocument) with zero storage permissions required.
 */
object OfflineSmsBackupManager {

    private const val UTF8_BOM = "\uFEFF"

    private val CSV_HEADERS = listOf(
        "record_type",
        "address",
        "display_name",
        "body",
        "date_millis",
        "date_sent_millis",
        "sent_at_millis",
        "delivered_at_millis",
        "scheduled_at_millis",
        "sms_type",
        "is_read",
        "delivery_status",
        "subscription_id",
        "service_center",
        "scheduled_status",
        "created_at_millis"
    )

    fun buildSuggestedBackupFileName(format: BackupFormat): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "AVA_SMS_Backup_$stamp.${format.extension}"
    }

    fun buildFullBackupJson(
        threads: List<ConversationThread>,
        messages: List<SmsMessage>,
        scheduledMessages: List<ScheduledSmsItem>,
        customCategories: List<CustomCategoryRule>
    ): String {
        val nameByKey = threads.associate { PhoneNumberUtilsExt.matchKey(it.address) to it.displayName }

        val root = JSONObject()
        root.put("app", "AVA SMS")
        root.put("formatVersion", SmsBackupBundle.CURRENT_FORMAT_VERSION)
        root.put("exportedAtMillis", System.currentTimeMillis())
        root.put("conversationCount", threads.size)
        root.put("messageCount", messages.size)
        root.put("scheduledCount", scheduledMessages.size)

        val threadsArray = JSONArray()
        for (thread in threads) {
            val item = JSONObject()
            item.put("threadId", thread.threadId)
            item.put("address", thread.address)
            item.put("displayName", thread.displayName)
            item.put("snippet", thread.snippet)
            item.put("dateMillis", thread.dateMillis)
            item.put("messageCount", thread.messageCount)
            item.put("unreadCount", thread.unreadCount)
            item.put("isPinned", thread.isPinned)
            item.put("isArchived", thread.isArchived)
            item.put("category", thread.effectiveCategory.name)
            threadsArray.put(item)
        }
        root.put("conversations", threadsArray)

        val messagesArray = JSONArray()
        for (msg in messages) {
            val key = PhoneNumberUtilsExt.matchKey(msg.address)
            val displayName = nameByKey[key].orEmpty()
            val item = JSONObject()
            item.put("address", msg.address)
            if (displayName.isNotBlank() && displayName != msg.address) {
                item.put("displayName", displayName)
            }
            item.put("body", msg.body)
            item.put("dateMillis", msg.dateMillis)
            if (msg.dateSentMillis > 0L) item.put("dateSentMillis", msg.dateSentMillis)
            if (msg.sentAtMillis > 0L) item.put("sentAtMillis", msg.sentAtMillis)
            if (msg.deliveredAtMillis > 0L) item.put("deliveredAtMillis", msg.deliveredAtMillis)
            item.put("type", msg.type.name)
            item.put("isRead", msg.isRead)
            item.put("deliveryStatus", msg.deliveryStatus.name)
            item.put("subscriptionId", msg.subscriptionId)
            if (msg.serviceCenter.isNotBlank()) item.put("serviceCenter", msg.serviceCenter)
            messagesArray.put(item)
        }
        root.put("messages", messagesArray)

        val scheduledArray = JSONArray()
        for (sch in scheduledMessages) {
            val item = JSONObject()
            item.put("recipientAddress", sch.recipientAddress)
            item.put("recipientName", sch.recipientName)
            item.put("body", sch.body)
            item.put("subscriptionId", sch.subscriptionId)
            item.put("scheduledAtMillis", sch.scheduledAtMillis)
            item.put("status", sch.status.name)
            item.put("createdAtMillis", sch.createdAtMillis)
            scheduledArray.put(item)
        }
        root.put("scheduledMessages", scheduledArray)

        val categoriesArray = JSONArray()
        for (rule in customCategories) {
            val item = JSONObject()
            item.put("id", rule.id)
            item.put("name", rule.name)
            item.put("alertMode", rule.alertMode.name)
            item.put("showInQuickBar", rule.showInQuickBar)
            item.put("autoMarkRead", rule.autoMarkRead)
            item.put("autoArchive", rule.autoArchive)
            item.put("keywordsCsv", rule.keywordsCsv)
            item.put("sendersCsv", rule.sendersCsv)
            categoriesArray.put(item)
        }
        root.put("categories", categoriesArray)

        return root.toString(2)
    }

    fun buildFullBackupCsv(
        threads: List<ConversationThread>,
        messages: List<SmsMessage>,
        scheduledMessages: List<ScheduledSmsItem>
    ): String {
        val nameByKey = threads.associate { PhoneNumberUtilsExt.matchKey(it.address) to it.displayName }
        val sb = StringBuilder(maxOf(256, (messages.size + scheduledMessages.size) * 96))
        sb.append(UTF8_BOM)
        sb.appendLine(CSV_HEADERS.joinToString(","))

        for (msg in messages) {
            val key = PhoneNumberUtilsExt.matchKey(msg.address)
            val displayName = nameByKey[key].orEmpty()
            val row = listOf(
                "SMS",
                msg.address,
                displayName,
                msg.body,
                msg.dateMillis.toString(),
                msg.dateSentMillis.toString(),
                msg.sentAtMillis.toString(),
                msg.deliveredAtMillis.toString(),
                "",
                msg.type.name,
                if (msg.isRead) "1" else "0",
                msg.deliveryStatus.name,
                msg.subscriptionId.toString(),
                msg.serviceCenter,
                "",
                ""
            )
            sb.appendLine(row.joinToString(",") { escapeCsvCell(it) })
        }

        for (sch in scheduledMessages) {
            val row = listOf(
                "SCHEDULED",
                sch.recipientAddress,
                sch.recipientName,
                sch.body,
                "",
                "",
                "",
                "",
                sch.scheduledAtMillis.toString(),
                "",
                "",
                "",
                sch.subscriptionId.toString(),
                "",
                sch.status.name,
                sch.createdAtMillis.toString()
            )
            sb.appendLine(row.joinToString(",") { escapeCsvCell(it) })
        }

        return sb.toString()
    }

    fun parseBackup(rawContent: String, fileNameHint: String? = null): Result<Pair<BackupFormat, SmsBackupBundle>> =
        runCatching {
            val stripped = rawContent.removePrefix(UTF8_BOM).trim()
            require(stripped.isNotEmpty()) { "Backup file is empty" }

            val hintLower = fileNameHint.orEmpty().lowercase(Locale.US)
            val isJson = stripped.startsWith("{") || stripped.startsWith("[") ||
                (hintLower.endsWith(".json") && !stripped.startsWith("record_type"))

            if (isJson) {
                BackupFormat.JSON to parseJsonBundle(stripped)
            } else {
                BackupFormat.CSV to parseCsvBundle(stripped)
            }
        }

    private fun parseJsonBundle(rawJson: String): SmsBackupBundle {
        val root = JSONObject(rawJson)
        val version = root.optInt("formatVersion", 1)
        val exportedAt = root.optLong("exportedAtMillis", System.currentTimeMillis())

        val threadMetas = mutableListOf<BackupThreadMetaRecord>()
        val convArr = root.optJSONArray("conversations")
        if (convArr != null) {
            for (i in 0 until convArr.length()) {
                val obj = convArr.optJSONObject(i) ?: continue
                val address = obj.optString("address").trim()
                if (address.isEmpty()) continue
                val catName = obj.optString("category").trim()
                val manualCat = catName.takeIf { it.isNotEmpty() && it != SmsCategory.ALL.name }?.let {
                    runCatching { SmsCategory.valueOf(it) }.getOrNull()
                }
                threadMetas.add(
                    BackupThreadMetaRecord(
                        address = address,
                        threadId = obj.optLong("threadId", -1L),
                        isPinned = obj.optBoolean("isPinned", false),
                        isArchived = obj.optBoolean("isArchived", false),
                        manualCategory = manualCat
                    )
                )
            }
        }

        val messages = mutableListOf<BackupSmsRecord>()
        val msgArr = root.optJSONArray("messages")
        if (msgArr != null) {
            for (i in 0 until msgArr.length()) {
                val obj = msgArr.optJSONObject(i) ?: continue
                val address = obj.optString("address").trim()
                val body = obj.optString("body")
                if (address.isEmpty()) continue
                val type = runCatching {
                    SmsMessageType.valueOf(obj.optString("type", SmsMessageType.INBOX.name))
                }.getOrDefault(SmsMessageType.INBOX)
                val deliveryStatus = runCatching {
                    DeliveryStatus.valueOf(obj.optString("deliveryStatus", DeliveryStatus.NONE.name))
                }.getOrDefault(DeliveryStatus.NONE)
                messages.add(
                    BackupSmsRecord(
                        address = address,
                        displayName = obj.optString("displayName"),
                        body = body,
                        dateMillis = obj.optLong("dateMillis", System.currentTimeMillis()),
                        dateSentMillis = obj.optLong("dateSentMillis", 0L),
                        sentAtMillis = obj.optLong("sentAtMillis", 0L),
                        deliveredAtMillis = obj.optLong("deliveredAtMillis", 0L),
                        type = type,
                        isRead = obj.optBoolean("isRead", true),
                        deliveryStatus = deliveryStatus,
                        subscriptionId = obj.optInt("subscriptionId", -1),
                        serviceCenter = obj.optString("serviceCenter")
                    )
                )
            }
        }

        val scheduled = mutableListOf<BackupScheduledRecord>()
        val schArr = root.optJSONArray("scheduledMessages")
        if (schArr != null) {
            for (i in 0 until schArr.length()) {
                val obj = schArr.optJSONObject(i) ?: continue
                val address = obj.optString("recipientAddress")
                    .ifBlank { obj.optString("address") }
                    .trim()
                val body = obj.optString("body").trim()
                val atMillis = obj.optLong("scheduledAtMillis", 0L)
                if (address.isEmpty() || body.isEmpty() || atMillis <= 0L) continue
                val status = runCatching {
                    ScheduledSmsStatus.valueOf(obj.optString("status", ScheduledSmsStatus.PENDING.name))
                }.getOrDefault(ScheduledSmsStatus.PENDING)
                scheduled.add(
                    BackupScheduledRecord(
                        recipientAddress = address,
                        recipientName = obj.optString("recipientName").ifBlank { address },
                        body = body,
                        subscriptionId = obj.optInt("subscriptionId", -1),
                        scheduledAtMillis = atMillis,
                        status = status,
                        createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
                    )
                )
            }
        }

        val categories = mutableListOf<CustomCategoryRule>()
        val catArr = root.optJSONArray("categories")
        if (catArr != null) {
            for (i in 0 until catArr.length()) {
                val obj = catArr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val name = obj.optString("name").trim()
                if (id.isEmpty() || name.isEmpty()) continue
                val isBuiltIn = runCatching { SmsCategory.valueOf(id) }.isSuccess
                if (isBuiltIn) continue
                val alertMode = runCatching {
                    CategoryAlertMode.valueOf(obj.optString("alertMode", CategoryAlertMode.NORMAL.name))
                }.getOrDefault(CategoryAlertMode.NORMAL)
                categories.add(
                    CustomCategoryRule(
                        id = id,
                        name = name,
                        isBuiltIn = false,
                        alertMode = alertMode,
                        showInQuickBar = obj.optBoolean("showInQuickBar", true),
                        autoMarkRead = obj.optBoolean("autoMarkRead", false),
                        autoArchive = obj.optBoolean("autoArchive", false),
                        keywordsCsv = obj.optString("keywordsCsv"),
                        sendersCsv = obj.optString("sendersCsv")
                    )
                )
            }
        }

        return SmsBackupBundle(
            formatVersion = version,
            exportedAtMillis = exportedAt,
            messages = messages,
            scheduledMessages = scheduled,
            threadMetadata = threadMetas,
            customCategories = categories
        )
    }

    private fun parseCsvBundle(rawCsv: String): SmsBackupBundle {
        val rows = parseCsvRows(rawCsv)
        require(rows.isNotEmpty()) { "CSV backup has no rows" }

        val headerIndex = rows.first().mapIndexed { idx, col ->
            col.trim().lowercase(Locale.US) to idx
        }.toMap()

        fun List<String>.col(name: String): String {
            val idx = headerIndex[name] ?: return ""
            return getOrNull(idx).orEmpty()
        }

        val hasHeader = headerIndex.containsKey("record_type") || headerIndex.containsKey("address")
        val dataRows = if (hasHeader) rows.drop(1) else rows
        require(hasHeader) { "CSV header missing required columns (record_type, address, body)" }

        val messages = mutableListOf<BackupSmsRecord>()
        val scheduled = mutableListOf<BackupScheduledRecord>()

        for (row in dataRows) {
            if (row.all { it.isBlank() }) continue
            val recordType = row.col("record_type").trim().uppercase(Locale.US).ifBlank { "SMS" }
            val address = row.col("address").trim()
            val body = row.col("body")
            if (address.isEmpty()) continue

            if (recordType == "SCHEDULED") {
                val scheduledAt = row.col("scheduled_at_millis").toLongOrNull() ?: 0L
                val cleanBody = body.trim()
                if (cleanBody.isEmpty() || scheduledAt <= 0L) continue
                val status = runCatching {
                    ScheduledSmsStatus.valueOf(
                        row.col("scheduled_status").trim().uppercase(Locale.US)
                            .ifBlank { ScheduledSmsStatus.PENDING.name }
                    )
                }.getOrDefault(ScheduledSmsStatus.PENDING)
                scheduled.add(
                    BackupScheduledRecord(
                        recipientAddress = address,
                        recipientName = row.col("display_name").ifBlank { address },
                        body = cleanBody,
                        subscriptionId = row.col("subscription_id").toIntOrNull() ?: -1,
                        scheduledAtMillis = scheduledAt,
                        status = status,
                        createdAtMillis = row.col("created_at_millis").toLongOrNull()
                            ?: System.currentTimeMillis()
                    )
                )
            } else {
                val type = runCatching {
                    SmsMessageType.valueOf(
                        row.col("sms_type").trim().uppercase(Locale.US)
                            .ifBlank { SmsMessageType.INBOX.name }
                    )
                }.getOrDefault(SmsMessageType.INBOX)
                val deliveryStatus = runCatching {
                    DeliveryStatus.valueOf(
                        row.col("delivery_status").trim().uppercase(Locale.US)
                            .ifBlank { DeliveryStatus.NONE.name }
                    )
                }.getOrDefault(DeliveryStatus.NONE)
                val isReadRaw = row.col("is_read").trim().lowercase(Locale.US)
                val isRead = isReadRaw != "0" && isReadRaw != "false"
                messages.add(
                    BackupSmsRecord(
                        address = address,
                        displayName = row.col("display_name"),
                        body = body,
                        dateMillis = row.col("date_millis").toLongOrNull() ?: System.currentTimeMillis(),
                        dateSentMillis = row.col("date_sent_millis").toLongOrNull() ?: 0L,
                        sentAtMillis = row.col("sent_at_millis").toLongOrNull() ?: 0L,
                        deliveredAtMillis = row.col("delivered_at_millis").toLongOrNull() ?: 0L,
                        type = type,
                        isRead = isRead,
                        deliveryStatus = deliveryStatus,
                        subscriptionId = row.col("subscription_id").toIntOrNull() ?: -1,
                        serviceCenter = row.col("service_center")
                    )
                )
            }
        }

        return SmsBackupBundle(
            formatVersion = SmsBackupBundle.CURRENT_FORMAT_VERSION,
            exportedAtMillis = System.currentTimeMillis(),
            messages = messages,
            scheduledMessages = scheduled
        )
    }

    private fun escapeCsvCell(value: String): String {
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    private fun parseCsvRows(input: String): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var currentRow = ArrayList<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        val n = input.length

        while (i < n) {
            val ch = input[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < n && input[i + 1] == '"') {
                        field.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                        i++
                        continue
                    }
                } else {
                    field.append(ch)
                    i++
                }
            } else {
                when (ch) {
                    '"' -> {
                        inQuotes = true
                        i++
                    }
                    ',' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        i++
                    }
                    '\r' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        rows.add(currentRow)
                        currentRow = ArrayList()
                        i += if (i + 1 < n && input[i + 1] == '\n') 2 else 1
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        rows.add(currentRow)
                        currentRow = ArrayList()
                        i++
                    }
                    else -> {
                        field.append(ch)
                        i++
                    }
                }
            }
        }

        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            rows.add(currentRow)
        }
        return rows
    }
}
