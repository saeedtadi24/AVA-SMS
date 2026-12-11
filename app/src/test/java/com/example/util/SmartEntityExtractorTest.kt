package com.example.util

import com.example.model.SmsMessage
import com.example.model.SmsMessageType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartEntityExtractorTest {

    @Test
    fun extractsPersianAndLatinBankCardsWithLuhnValidation() {
        // 6037-9911-9951-6539 passes Luhn (sum=80); 6037-9911-9951-6532 fails Luhn
        val body = "لطفاً مبلغ را به کارت ۶۰۳۷-۹۹۱۱-۹۹۵۱-۶۵۳۹ واریز کنید. شماره نامعتبر: 6037-9911-9951-6532"
        val entities = SmartEntityExtractor.extract(body)
        val cards = entities.filter { it.type == SmartEntityType.BANK_CARD }
        assertEquals(1, cards.size)
        assertEquals("6037991199516539", cards.first().cleanValue)
        assertEquals("6037-••••-6539", cards.first().displayLabel)
    }

    @Test
    fun extractsIranianShebaIbanWithPersianDigitsAndSpaces() {
        val body = "شماره شبا جهت پایا: IR۰۶ ۲۹۶۰ ۰۰۰۰ ۰۰۱۰ ۰۳۲۴ ۲۰۰۰ ۰۱ با تشکر"
        val entities = SmartEntityExtractor.extract(body)
        val shebas = entities.filter { it.type == SmartEntityType.SHEBA }
        assertEquals(1, shebas.size)
        assertEquals("IR062960000000100324200001", shebas.first().cleanValue)
        // Ensure Sheba digits are not misdetected as a bank card or phone number
        assertTrue(entities.none { it.type == SmartEntityType.BANK_CARD })
        assertTrue(entities.none { it.type == SmartEntityType.PHONE_NUMBER })
    }

    @Test
    fun extractsPhoneNumbersAndUrlsWithoutDuplicatingOtp() {
        val body = "کد تایید 849201 - پشتیبانی: ۰۹۱۲-۳۴۵-۶۷۸۹ - سایت https://example.ir/track?id=12."
        val entities = SmartEntityExtractor.extract(body, otpCode = "849201")
        val phones = entities.filter { it.type == SmartEntityType.PHONE_NUMBER }
        val urls = entities.filter { it.type == SmartEntityType.URL }

        assertEquals(1, phones.size)
        assertEquals("09123456789", phones.first().cleanValue)
        assertEquals(1, urls.size)
        assertEquals("https://example.ir/track?id=12", urls.first().cleanValue)
    }

    @Test
    fun rejectsUnsafeNonHttpSchemes() {
        val body = "Visit javascript:alert(1) or ftp://files.example.com"
        val entities = SmartEntityExtractor.extract(body)
        assertFalse(entities.any { it.type == SmartEntityType.URL })
    }

    @Test
    fun offlineBackupExporterProducesValidTranscript() {
        val msgs = listOf(
            SmsMessage(
                id = 1L,
                threadId = 10L,
                address = "+989121234567",
                body = "سلام، شماره کارت ارسال شد",
                dateMillis = 1_735_000_000_000L,
                type = SmsMessageType.INBOX,
                isRead = true
            ),
            SmsMessage(
                id = 2L,
                threadId = 10L,
                address = "+989121234567",
                body = "ممنون دریافت شد",
                dateMillis = 1_735_000_060_000L,
                type = SmsMessageType.SENT,
                isRead = true
            )
        )
        val transcript = OfflineBackupExporter.buildConversationTranscript(
            displayName = "علی رضایی",
            address = "+989121234567",
            messages = msgs,
            isPersian = true
        )
        assertTrue(transcript.contains("خروجی گفتگوی AVA SMS"))
        assertTrue(transcript.contains("علی رضایی"))
        assertTrue(transcript.contains("سلام، شماره کارت ارسال شد"))
        assertTrue(transcript.contains("شما:"))
        assertTrue(transcript.contains("ممنون دریافت شد"))
    }
}
