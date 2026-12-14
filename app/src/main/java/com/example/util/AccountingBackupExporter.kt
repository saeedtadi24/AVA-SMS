package com.example.util

import com.example.model.BankCurrencyUnit
import com.example.model.CustomBankSmsRule
import com.example.model.DebtRecord
import com.example.model.DebtRecordType
import com.example.model.FinanceAccount
import com.example.model.FinanceAccountType
import com.example.model.FinanceCategory
import com.example.model.FinanceCategoryKind
import com.example.model.LedgerEntrySource
import com.example.model.LedgerEntryType
import com.example.model.ManualVoucher
import com.example.model.MonthlyBudget
import com.example.model.SmsTxMetadata
import com.example.model.UnifiedLedgerEntry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AccountingBackupBundle(
    val accounts: List<FinanceAccount>,
    val categories: List<FinanceCategory>,
    val vouchers: List<ManualVoucher>,
    val smsMetadata: List<SmsTxMetadata>,
    val budgets: List<MonthlyBudget>,
    val debts: List<DebtRecord>,
    val bankRules: List<CustomBankSmsRule>
)

object AccountingBackupExporter {

    fun suggestedCsvFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "AVA_Accounting_$stamp.csv"
    }

    fun suggestedJsonFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "AVA_Accounting_Backup_$stamp.json"
    }

    /**
     * Generates an Excel-friendly UTF-8 CSV (with BOM so Persian characters render cleanly in Excel).
     */
    fun buildLedgerCsv(
        entries: List<UnifiedLedgerEntry>,
        categories: List<FinanceCategory>,
        currencyUnit: BankCurrencyUnit,
        isPersian: Boolean
    ): String {
        val catById = categories.associateBy { it.id }
        val unitLabel = when (currencyUnit) {
            BankCurrencyUnit.TOMAN -> if (isPersian) "تومان" else "Toman"
            BankCurrencyUnit.RIAL -> if (isPersian) "ریال" else "Rial"
        }
        val sb = StringBuilder()
        sb.append('\uFEFF') // UTF-8 BOM for Microsoft Excel Persian compatibility

        if (isPersian) {
            sb.appendLine("تاریخ,نوع,عنوان,دسته‌بندی,حساب / بانک,مبلغ ($unitLabel),مانده ($unitLabel),منبع,یادداشت")
        } else {
            sb.appendLine("Date,Type,Title,Category,Account/Bank,Amount ($unitLabel),Balance ($unitLabel),Source,Note")
        }

        for (e in entries) {
            val dateStr = JalaliCalendar.formatFullDateTime(e.dateMillis, isPersian)
            val typeStr = when (e.type) {
                LedgerEntryType.INCOME -> if (isPersian) "درآمد / واریز" else "Income"
                LedgerEntryType.EXPENSE -> if (isPersian) "هزینه / برداشت" else "Expense"
                LedgerEntryType.TRANSFER -> if (isPersian) "انتقال بین حساب‌ها" else "Transfer"
            }
            val catStr = if (e.type == LedgerEntryType.TRANSFER) {
                if (isPersian) "انتقال وجه" else "Transfer"
            } else {
                catById[e.categoryId]?.localizedName(isPersian).orEmpty()
            }
            val amtNum = if (currencyUnit == BankCurrencyUnit.TOMAN) e.amountRial / 10L else e.amountRial
            val balNum = e.balanceRial?.let {
                if (currencyUnit == BankCurrencyUnit.TOMAN) it / 10L else it
            }?.toString().orEmpty()
            val srcStr = when (e.source) {
                LedgerEntrySource.BANK_SMS -> if (isPersian) "پیامک بانکی" else "Bank SMS"
                LedgerEntrySource.MANUAL -> if (isPersian) "سند دستی" else "Manual Voucher"
            }
            val noteText = e.note.ifBlank { e.subtitle }

            sb.append(csvCell(dateStr)).append(',')
            sb.append(csvCell(typeStr)).append(',')
            sb.append(csvCell(e.title)).append(',')
            sb.append(csvCell(catStr)).append(',')
            sb.append(csvCell(e.bankOrAccountName)).append(',')
            sb.append(csvCell(amtNum.toString())).append(',')
            sb.append(csvCell(balNum)).append(',')
            sb.append(csvCell(srcStr)).append(',')
            sb.appendLine(csvCell(noteText))
        }
        return sb.toString()
    }

    private fun csvCell(raw: String): String {
        val clean = raw.replace('\r', ' ').replace('\n', ' ')
        val escaped = clean.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun buildBackupJson(bundle: AccountingBackupBundle): String {
        val root = linkedMapOf<String, Any?>(
            "app" to "AVA SMS Accounting",
            "formatVersion" to 1,
            "exportedAtMillis" to System.currentTimeMillis(),
            "accounts" to bundle.accounts.map { a ->
                linkedMapOf<String, Any?>(
                    "id" to a.id,
                    "name" to a.name,
                    "type" to a.type.name,
                    "bankName" to a.bankName,
                    "cardLast4" to a.cardLast4,
                    "openingBalanceRial" to a.openingBalanceRial,
                    "colorIndex" to a.colorIndex,
                    "iconKey" to a.iconKey,
                    "isDefault" to a.isDefault,
                    "createdAtMillis" to a.createdAtMillis
                )
            },
            "categories" to bundle.categories.map { c ->
                linkedMapOf<String, Any?>(
                    "id" to c.id,
                    "nameFa" to c.nameFa,
                    "nameEn" to c.nameEn,
                    "kind" to c.kind.name,
                    "iconKey" to c.iconKey,
                    "colorIndex" to c.colorIndex,
                    "keywordsCsv" to c.keywordsCsv,
                    "isBuiltIn" to c.isBuiltIn,
                    "sortOrder" to c.sortOrder
                )
            },
            "vouchers" to bundle.vouchers.map { v ->
                linkedMapOf<String, Any?>(
                    "id" to v.id,
                    "type" to v.type.name,
                    "amountRial" to v.amountRial,
                    "accountId" to v.accountId,
                    "toAccountId" to v.toAccountId,
                    "categoryId" to v.categoryId,
                    "title" to v.title,
                    "note" to v.note,
                    "dateMillis" to v.dateMillis
                )
            },
            "smsMetadata" to bundle.smsMetadata.map { m ->
                linkedMapOf<String, Any?>(
                    "messageId" to m.messageId,
                    "categoryId" to m.categoryId,
                    "accountId" to m.accountId,
                    "note" to m.note
                )
            },
            "budgets" to bundle.budgets.map { b ->
                linkedMapOf<String, Any?>(
                    "categoryId" to b.categoryId,
                    "limitRial" to b.limitRial,
                    "updatedAtMillis" to b.updatedAtMillis
                )
            },
            "debts" to bundle.debts.map { d ->
                linkedMapOf<String, Any?>(
                    "id" to d.id,
                    "type" to d.type.name,
                    "title" to d.title,
                    "counterparty" to d.counterparty,
                    "amountRial" to d.amountRial,
                    "dueDateMillis" to d.dueDateMillis,
                    "note" to d.note,
                    "checkNumber" to d.checkNumber,
                    "isSettled" to d.isSettled,
                    "settledAtMillis" to d.settledAtMillis,
                    "reminderEnabled" to d.reminderEnabled,
                    "createdAtMillis" to d.createdAtMillis
                )
            },
            "bankRules" to bundle.bankRules.map { r ->
                linkedMapOf<String, Any?>(
                    "id" to r.id,
                    "bankName" to r.bankName,
                    "sendersCsv" to r.sendersCsv,
                    "depositKeywordsCsv" to r.depositKeywordsCsv,
                    "withdrawalKeywordsCsv" to r.withdrawalKeywordsCsv,
                    "amountPrefixCsv" to r.amountPrefixCsv,
                    "balancePrefixCsv" to r.balancePrefixCsv,
                    "defaultCurrency" to r.defaultCurrency.name,
                    "amountRegex" to r.amountRegex,
                    "balanceRegex" to r.balanceRegex,
                    "depositRegex" to r.depositRegex,
                    "withdrawalRegex" to r.withdrawalRegex,
                    "excludeRegex" to r.excludeRegex,
                    "sampleSmsBody" to r.sampleSmsBody,
                    "sampleSmsSender" to r.sampleSmsSender,
                    "isEnabled" to r.isEnabled,
                    "createdAtMillis" to r.createdAtMillis
                )
            }
        )
        return MiniJson.encode(root)
    }

    fun parseBackupJson(rawJson: String): Result<AccountingBackupBundle> = runCatching {
        val root = MiniJson.parseObject(rawJson)

        val accounts = root.objList("accounts").map { o ->
            FinanceAccount(
                id = o.reqString("id"),
                name = o.reqString("name"),
                type = runCatching { FinanceAccountType.valueOf(o.optString("type")) }
                    .getOrDefault(FinanceAccountType.BANK),
                bankName = o.optString("bankName"),
                cardLast4 = o.optString("cardLast4"),
                openingBalanceRial = o.optLong("openingBalanceRial"),
                colorIndex = o.optInt("colorIndex"),
                iconKey = o.optString("iconKey", "bank"),
                isDefault = o.optBoolean("isDefault"),
                createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis())
            )
        }

        val categories = root.objList("categories").map { o ->
            FinanceCategory(
                id = o.reqString("id"),
                nameFa = o.reqString("nameFa"),
                nameEn = o.optString("nameEn"),
                kind = runCatching { FinanceCategoryKind.valueOf(o.optString("kind")) }
                    .getOrDefault(FinanceCategoryKind.EXPENSE),
                iconKey = o.optString("iconKey", "category"),
                colorIndex = o.optInt("colorIndex"),
                keywordsCsv = o.optString("keywordsCsv"),
                isBuiltIn = o.optBoolean("isBuiltIn"),
                sortOrder = o.optInt("sortOrder")
            )
        }

        val vouchers = root.objList("vouchers").map { o ->
            ManualVoucher(
                id = o.optLong("id", 0L),
                type = runCatching { LedgerEntryType.valueOf(o.optString("type")) }
                    .getOrDefault(LedgerEntryType.EXPENSE),
                amountRial = o.reqLong("amountRial"),
                accountId = o.reqString("accountId"),
                toAccountId = o.optNullableString("toAccountId"),
                categoryId = o.optString("categoryId"),
                title = o.optString("title"),
                note = o.optString("note"),
                dateMillis = o.optLong("dateMillis", System.currentTimeMillis())
            )
        }

        val smsMetadata = root.objList("smsMetadata").map { o ->
            SmsTxMetadata(
                messageId = o.reqLong("messageId"),
                categoryId = o.optNullableString("categoryId"),
                accountId = o.optNullableString("accountId"),
                note = o.optString("note")
            )
        }

        val budgets = root.objList("budgets").map { o ->
            MonthlyBudget(
                categoryId = o.reqString("categoryId"),
                limitRial = o.reqLong("limitRial"),
                updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
            )
        }

        val debts = root.objList("debts").map { o ->
            DebtRecord(
                id = o.optLong("id", 0L),
                type = runCatching { DebtRecordType.valueOf(o.optString("type")) }
                    .getOrDefault(DebtRecordType.DEBT),
                title = o.reqString("title"),
                counterparty = o.optString("counterparty"),
                amountRial = o.reqLong("amountRial"),
                dueDateMillis = o.reqLong("dueDateMillis"),
                note = o.optString("note"),
                checkNumber = o.optString("checkNumber"),
                isSettled = o.optBoolean("isSettled"),
                settledAtMillis = o.optNullableLong("settledAtMillis"),
                reminderEnabled = o.optBoolean("reminderEnabled", true),
                createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis())
            )
        }

        val bankRules = root.objList("bankRules").map { o ->
            CustomBankSmsRule(
                id = o.reqString("id"),
                bankName = o.reqString("bankName"),
                sendersCsv = o.optString("sendersCsv"),
                depositKeywordsCsv = o.optString("depositKeywordsCsv"),
                withdrawalKeywordsCsv = o.optString("withdrawalKeywordsCsv"),
                amountPrefixCsv = o.optString("amountPrefixCsv"),
                balancePrefixCsv = o.optString("balancePrefixCsv"),
                defaultCurrency = runCatching { BankCurrencyUnit.valueOf(o.optString("defaultCurrency")) }
                    .getOrDefault(BankCurrencyUnit.RIAL),
                amountRegex = o.optString("amountRegex"),
                balanceRegex = o.optString("balanceRegex"),
                depositRegex = o.optString("depositRegex"),
                withdrawalRegex = o.optString("withdrawalRegex"),
                excludeRegex = o.optString("excludeRegex"),
                sampleSmsBody = o.optString("sampleSmsBody"),
                sampleSmsSender = o.optString("sampleSmsSender"),
                isEnabled = o.optBoolean("isEnabled", true),
                createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis())
            )
        }

        AccountingBackupBundle(
            accounts = accounts,
            categories = categories,
            vouchers = vouchers,
            smsMetadata = smsMetadata,
            budgets = budgets,
            debts = debts,
            bankRules = bankRules
        )
    }

    // ---- Pure-Kotlin RFC-8259 JSON Codec (Zero Android-stub dependency) ----

    private fun Map<String, Any?>.objList(key: String): List<Map<String, Any?>> {
        val raw = this[key] as? List<*> ?: return emptyList()
        return raw.mapNotNull { entry ->
            @Suppress("UNCHECKED_CAST")
            entry as? Map<String, Any?>
        }
    }

    private fun Map<String, Any?>.reqString(key: String): String =
        (this[key] as? String) ?: error("Missing string field: $key")

    private fun Map<String, Any?>.optString(key: String, default: String = ""): String =
        (this[key] as? String) ?: default

    private fun Map<String, Any?>.optNullableString(key: String): String? =
        (this[key] as? String)?.takeIf { it.isNotBlank() }

    private fun Map<String, Any?>.reqLong(key: String): Long =
        (this[key] as? Number)?.toLong() ?: error("Missing numeric field: $key")

    private fun Map<String, Any?>.optLong(key: String, default: Long = 0L): Long =
        (this[key] as? Number)?.toLong() ?: default

    private fun Map<String, Any?>.optNullableLong(key: String): Long? =
        (this[key] as? Number)?.toLong()

    private fun Map<String, Any?>.optInt(key: String, default: Int = 0): Int =
        (this[key] as? Number)?.toInt() ?: default

    private fun Map<String, Any?>.optBoolean(key: String, default: Boolean = false): Boolean =
        (this[key] as? Boolean) ?: default

    private object MiniJson {
        fun encode(value: Any?): String {
            val sb = StringBuilder()
            writeValue(value, sb, 0)
            return sb.toString()
        }

        private fun writeValue(value: Any?, sb: StringBuilder, indent: Int) {
            when (value) {
                null -> sb.append("null")
                is Boolean -> sb.append(if (value) "true" else "false")
                is Number -> sb.append(value.toString())
                is String -> writeString(value, sb)
                is Map<*, *> -> {
                    if (value.isEmpty()) {
                        sb.append("{}")
                        return
                    }
                    sb.append("{\n")
                    var first = true
                    for ((k, v) in value) {
                        if (!first) sb.append(",\n")
                        first = false
                        appendIndent(sb, indent + 2)
                        writeString(k.toString(), sb)
                        sb.append(": ")
                        writeValue(v, sb, indent + 2)
                    }
                    sb.append('\n')
                    appendIndent(sb, indent)
                    sb.append('}')
                }
                is List<*> -> {
                    if (value.isEmpty()) {
                        sb.append("[]")
                        return
                    }
                    sb.append("[\n")
                    value.forEachIndexed { idx, item ->
                        if (idx > 0) sb.append(",\n")
                        appendIndent(sb, indent + 2)
                        writeValue(item, sb, indent + 2)
                    }
                    sb.append('\n')
                    appendIndent(sb, indent)
                    sb.append(']')
                }
                else -> writeString(value.toString(), sb)
            }
        }

        private fun appendIndent(sb: StringBuilder, spaces: Int) {
            repeat(spaces) { sb.append(' ') }
        }

        private fun writeString(text: String, sb: StringBuilder) {
            sb.append('"')
            for (ch in text) {
                when (ch) {
                    '"' -> sb.append("\\\"")
                    '\\' -> sb.append("\\\\")
                    '\b' -> sb.append("\\b")
                    '\u000C' -> sb.append("\\f")
                    '\n' -> sb.append("\\n")
                    '\r' -> sb.append("\\r")
                    '\t' -> sb.append("\\t")
                    else -> {
                        if (ch.code < 0x20) {
                            sb.append(String.format(Locale.US, "\\u%04x", ch.code))
                        } else {
                            sb.append(ch)
                        }
                    }
                }
            }
            sb.append('"')
        }

        fun parseObject(src: String): Map<String, Any?> {
            val parser = Parser(src)
            val value = parser.parseValue()
            parser.skipWs()
            if (!parser.isEnd()) error("Trailing characters in JSON")
            @Suppress("UNCHECKED_CAST")
            return value as? Map<String, Any?> ?: error("Root JSON must be an object")
        }

        private class Parser(private val s: String) {
            private var i = 0

            fun isEnd(): Boolean = i >= s.length

            fun skipWs() {
                while (i < s.length && (s[i] == ' ' || s[i] == '\n' || s[i] == '\r' || s[i] == '\t' || s[i] == '\uFEFF')) {
                    i++
                }
            }

            fun parseValue(): Any? {
                skipWs()
                if (isEnd()) error("Unexpected end of JSON")
                return when (s[i]) {
                    '{' -> parseObj()
                    '[' -> parseArr()
                    '"' -> parseStr()
                    't' -> { expectLiteral("true"); true }
                    'f' -> { expectLiteral("false"); false }
                    'n' -> { expectLiteral("null"); null }
                    '-', in '0'..'9' -> parseNum()
                    else -> error("Unexpected char '${s[i]}' at $i")
                }
            }

            private fun parseObj(): Map<String, Any?> {
                i++ // '{'
                val map = LinkedHashMap<String, Any?>()
                skipWs()
                if (!isEnd() && s[i] == '}') {
                    i++
                    return map
                }
                while (true) {
                    skipWs()
                    if (isEnd() || s[i] != '"') error("Expected string key at $i")
                    val key = parseStr()
                    skipWs()
                    if (isEnd() || s[i] != ':') error("Expected ':' at $i")
                    i++
                    map[key] = parseValue()
                    skipWs()
                    if (isEnd()) error("Unterminated JSON object")
                    when (s[i]) {
                        ',' -> i++
                        '}' -> { i++; return map }
                        else -> error("Expected ',' or '}' at $i")
                    }
                }
            }

            private fun parseArr(): List<Any?> {
                i++ // '['
                val list = ArrayList<Any?>()
                skipWs()
                if (!isEnd() && s[i] == ']') {
                    i++
                    return list
                }
                while (true) {
                    list.add(parseValue())
                    skipWs()
                    if (isEnd()) error("Unterminated JSON array")
                    when (s[i]) {
                        ',' -> i++
                        ']' -> { i++; return list }
                        else -> error("Expected ',' or ']' at $i")
                    }
                }
            }

            private fun parseStr(): String {
                i++ // '"'
                val sb = StringBuilder()
                while (i < s.length) {
                    val ch = s[i++]
                    when (ch) {
                        '"' -> return sb.toString()
                        '\\' -> {
                            if (isEnd()) error("Unterminated escape")
                            when (val esc = s[i++]) {
                                '"' -> sb.append('"')
                                '\\' -> sb.append('\\')
                                '/' -> sb.append('/')
                                'b' -> sb.append('\b')
                                'f' -> sb.append('\u000C')
                                'n' -> sb.append('\n')
                                'r' -> sb.append('\r')
                                't' -> sb.append('\t')
                                'u' -> {
                                    if (i + 4 > s.length) error("Invalid unicode escape")
                                    val code = s.substring(i, i + 4).toInt(16)
                                    i += 4
                                    sb.append(code.toChar())
                                }
                                else -> sb.append(esc)
                            }
                        }
                        else -> sb.append(ch)
                    }
                }
                error("Unterminated string")
            }

            private fun parseNum(): Number {
                val start = i
                if (s[i] == '-') i++
                while (i < s.length && s[i] in '0'..'9') i++
                var isFloat = false
                if (i < s.length && s[i] == '.') {
                    isFloat = true
                    i++
                    while (i < s.length && s[i] in '0'..'9') i++
                }
                if (i < s.length && (s[i] == 'e' || s[i] == 'E')) {
                    isFloat = true
                    i++
                    if (i < s.length && (s[i] == '+' || s[i] == '-')) i++
                    while (i < s.length && s[i] in '0'..'9') i++
                }
                val token = s.substring(start, i)
                return if (isFloat) token.toDouble() else token.toLong()
            }

            private fun expectLiteral(lit: String) {
                if (!s.startsWith(lit, i)) error("Expected $lit at $i")
                i += lit.length
            }
        }
    }
}
