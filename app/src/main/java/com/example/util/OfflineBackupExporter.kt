package com.example.util

import com.example.model.ConversationThread
import com.example.model.CustomCategoryRule
import com.example.model.SmsMessage
import com.example.model.SmsMessageType
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates clean, privacy-safe UTF-8 text transcripts and JSON offline backups
 * designed to be written via Android Storage Access Framework (CreateDocument)
 * with zero storage permissions required.
 */
object OfflineBackupExporter {

    fun buildSuggestedChatFileName(displayName: String, address: String): String {
        val base = (displayName.ifBlank { address })
            .replace(Regex("""[^\p{L}\p{N}_\- ]"""), "")
            .trim()
            .replace(Regex("""\s+"""), "_")
            .take(28)
            .ifBlank { "conversation" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "AVA_SMS_${base}_$stamp.txt"
    }

    fun buildSuggestedBackupFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "AVA_SMS_Backup_$stamp.json"
    }

    fun buildConversationTranscript(
        displayName: String,
        address: String,
        messages: List<SmsMessage>,
        isPersian: Boolean
    ): String {
        val sb = StringBuilder()
        val exportedAt = JalaliCalendar.formatFullDateTime(System.currentTimeMillis(), isPersian)
        if (isPersian) {
            sb.appendLine("=========================================")
            sb.appendLine("خروجی گفتگوی AVA SMS")
            sb.appendLine("مخاطب: $displayName")
            if (displayName != address) {
                sb.appendLine("شماره: $address")
            }
            sb.appendLine("تاریخ خروجی: $exportedAt")
            sb.appendLine("تعداد پیام‌ها: ${PhoneNumberUtilsExt.localizeDigits(messages.size.toString(), true)}")
            sb.appendLine("=========================================")
        } else {
            sb.appendLine("=========================================")
            sb.appendLine("AVA SMS Conversation Export")
            sb.appendLine("Contact: $displayName")
            if (displayName != address) {
                sb.appendLine("Address: $address")
            }
            sb.appendLine("Exported at: $exportedAt")
            sb.appendLine("Messages: ${messages.size}")
            sb.appendLine("=========================================")
        }
        sb.appendLine()

        val sorted = messages.sortedBy { it.dateMillis }
        for (msg in sorted) {
            val timestamp = JalaliCalendar.formatFullDateTime(msg.dateMillis, isPersian)
            val senderLabel = when (msg.type) {
                SmsMessageType.INBOX -> displayName
                SmsMessageType.SENT, SmsMessageType.OUTBOX, SmsMessageType.QUEUED ->
                    if (isPersian) "شما" else "You"
                SmsMessageType.FAILED ->
                    if (isPersian) "شما (ناموفق)" else "You (Failed)"
                SmsMessageType.DRAFT ->
                    if (isPersian) "پیش‌نویس" else "Draft"
            }
            sb.appendLine("[$timestamp] $senderLabel:")
            sb.appendLine(msg.body)
            sb.appendLine()
        }

        return sb.toString()
    }

    fun buildAllConversationsBackupJson(
        threads: List<ConversationThread>,
        customCategories: List<CustomCategoryRule>
    ): String {
        val root = JSONObject()
        root.put("app", "AVA SMS")
        root.put("formatVersion", 1)
        root.put("exportedAtMillis", System.currentTimeMillis())
        root.put("conversationCount", threads.size)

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
}
