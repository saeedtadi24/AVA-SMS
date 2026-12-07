package com.example

import com.example.model.BlockedRuleItem
import com.example.model.CategoryAlertMode
import com.example.model.CustomCategoryRule
import com.example.model.SmsCategory
import com.example.model.SmsMessage
import com.example.model.SmsMessageType
import com.example.util.OfflineSmsAnalyzer
import com.example.util.OfflineSmsAnalyzer.toDomain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineSmsAnalyzerTest {

    @Test
    fun customCategory_matchesBySenderAndKeywordWithPriority() {
        val builtIns = OfflineSmsAnalyzer.defaultBuiltInRuleEntities().map { it.toDomain() }
        val urgentFamily = CustomCategoryRule(
            id = "custom_urgent",
            name = "اورژانسی",
            isBuiltIn = false,
            keywordsCsv = "فوری، اورژانسی",
            sendersCsv = "09121234567",
            alertMode = CategoryAlertMode.ALARM,
            sortOrder = 10
        )
        val rules = builtIns + urgentFamily

        val bySender = OfflineSmsAnalyzer.matchCategoryRule(
            address = "+989121234567",
            body = "سلام خوبی؟",
            hasContactMatch = true,
            manualCustomCategoryId = null,
            manualBuiltInCategory = null,
            rules = rules
        )
        assertEquals("custom_urgent", bySender?.id)
        assertEquals(CategoryAlertMode.ALARM, bySender?.alertMode)

        val byKeyword = OfflineSmsAnalyzer.matchCategoryRule(
            address = "+989351112233",
            body = "لطفا فوری تماس بگیر",
            hasContactMatch = false,
            manualCustomCategoryId = null,
            manualBuiltInCategory = null,
            rules = rules
        )
        assertEquals("custom_urgent", byKeyword?.id)

        val manualOverride = OfflineSmsAnalyzer.matchCategoryRule(
            address = "+989359998877",
            body = "پیام معمولی",
            hasContactMatch = true,
            manualCustomCategoryId = "custom_urgent",
            manualBuiltInCategory = null,
            rules = rules
        )
        assertEquals("custom_urgent", manualOverride?.id)
    }

    @Test
    fun spamBlocker_matchesNormalizedPhoneAndPersianKeyword() {
        val rules = listOf(
            BlockedRuleItem(id = 1, value = "09120009988", isKeyword = false),
            BlockedRuleItem(id = 2, value = "لغو11", isKeyword = true)
        )

        assertTrue(OfflineSmsAnalyzer.isBlocked("+989120009988", "سلام", rules))
        assertTrue(OfflineSmsAnalyzer.isBlocked("983000500", "تخفیف ویژه! برای توقف لغو11 بفرستید", rules))
        assertFalse(OfflineSmsAnalyzer.isBlocked("+989121112233", "قرار فردا ساعت ۵", rules))
    }

    @Test
    fun expiredOtpCleaner_filtersByCutoffAndExcludesRecentOrNonOtp() {
        val now = 1_750_000_000_000L
        val hour = 3_600_000L
        val messages = listOf(
            SmsMessage(
                id = 1, threadId = 10, address = "983000",
                body = "کد تایید شما: 482910",
                dateMillis = now - 30 * hour, type = SmsMessageType.INBOX, isRead = true, subscriptionId = -1
            ),
            SmsMessage(
                id = 2, threadId = 10, address = "983000",
                body = "کد تایید شما: 991122",
                dateMillis = now - 2 * hour, type = SmsMessageType.INBOX, isRead = true, subscriptionId = -1
            ),
            SmsMessage(
                id = 3, threadId = 11, address = "+989121234567",
                body = "سلام چطوری؟",
                dateMillis = now - 50 * hour, type = SmsMessageType.INBOX, isRead = true, subscriptionId = -1
            )
        )

        val expired24h = OfflineSmsAnalyzer.findExpiredOtps(
            messages = messages,
            contactsByKey = emptyMap(),
            olderThanHours = 24,
            nowMillis = now
        )
        assertEquals(1, expired24h.size)
        assertEquals(1L, expired24h.first().messageId)
        assertEquals("482910", expired24h.first().otpCode)
    }

    @Test
    fun bankParser_extractsPersianRialTomanDepositsWithdrawalsAndBalances() {
        val now = 1_750_000_000_000L
        val day = 86_400_000L

        val depositMsg = SmsMessage(
            id = 101, threadId = 20, address = "BANK MELLAT",
            body = "بانک ملت\nواریز مبلغ: ۱۵,۰۰۰,۰۰۰ ریال\nمانده: ۴۵,۰۰۰,۰۰۰ ریال",
            dateMillis = now - 1 * day, type = SmsMessageType.INBOX, isRead = true, subscriptionId = -1
        )
        val withdrawSignedMsg = SmsMessage(
            id = 102, threadId = 21, address = "SamanBank",
            body = "بانک سامان\nحساب 1234\n-2,500,000\nمانده: 12,000,000",
            dateMillis = now - 2 * day, type = SmsMessageType.INBOX, isRead = true, subscriptionId = -1
        )
        val tomanWithdrawMsg = SmsMessage(
            id = 103, threadId = 22, address = "BluBank",
            body = "بلو بانک\nبرداشت 150,000 تومان\nموجودی: 3,200,000 تومان",
            dateMillis = now - 3 * day, type = SmsMessageType.INBOX, isRead = true, subscriptionId = -1
        )
        val otpOnlyMsg = SmsMessage(
            id = 104, threadId = 20, address = "BANK MELLAT",
            body = "بانک ملت\nرمز پویا: 654321\nمبلغ: 500,000 ریال",
            dateMillis = now - 1 * day, type = SmsMessageType.INBOX, isRead = true, subscriptionId = -1
        )

        val tx1 = OfflineSmsAnalyzer.parseBankTransaction(depositMsg)
        assertNotNull(tx1)
        assertEquals("بانک ملت", tx1!!.bankName)
        assertTrue(tx1.isDeposit)
        assertEquals(1_500_000L, tx1.amountToman)
        assertEquals(4_500_000L, tx1.balanceToman)

        val tx2 = OfflineSmsAnalyzer.parseBankTransaction(withdrawSignedMsg)
        assertNotNull(tx2)
        assertEquals("بانک سامان", tx2!!.bankName)
        assertFalse(tx2.isDeposit)
        assertEquals(250_000L, tx2.amountToman)
        assertEquals(1_200_000L, tx2.balanceToman)

        val tx3 = OfflineSmsAnalyzer.parseBankTransaction(tomanWithdrawMsg)
        assertNotNull(tx3)
        assertFalse(tx3!!.isDeposit)
        assertEquals(150_000L, tx3.amountToman)
        assertEquals(3_200_000L, tx3.balanceToman)

        // Pure dynamic password / OTP SMS without balance should be excluded
        assertNull(OfflineSmsAnalyzer.parseBankTransaction(otpOnlyMsg))

        val summary = OfflineSmsAnalyzer.buildBankFinanceSummary(
            messages = listOf(depositMsg, withdrawSignedMsg, tomanWithdrawMsg, otpOnlyMsg),
            daysBack = 7,
            nowMillis = now
        )
        assertEquals(1_500_000L, summary.totalDepositsToman)
        assertEquals(400_000L, summary.totalWithdrawalsToman)
        assertEquals(1_100_000L, summary.netFlowToman)
        assertEquals(3, summary.transactions.size)
        assertEquals(4_500_000L, summary.latestBalancesByBank["بانک ملت"])
    }
}
