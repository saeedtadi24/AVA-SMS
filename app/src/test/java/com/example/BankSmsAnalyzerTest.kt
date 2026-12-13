package com.example

import com.example.model.BankCurrencyUnit
import com.example.model.SmsMessage
import com.example.model.SmsMessageType
import com.example.util.OfflineSmsAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BankSmsAnalyzerTest {

    private fun incomingSms(
        id: Long,
        address: String,
        body: String,
        dateMillis: Long = 1_750_000_000_000L
    ): SmsMessage = SmsMessage(
        id = id,
        threadId = id,
        address = address,
        body = body,
        dateMillis = dateMillis,
        type = SmsMessageType.INBOX,
        isRead = true
    )

    @Test
    fun parsesGenuineBankMelliWithdrawalInRialWithCardAndTrackingScrubbing() {
        val sms = incomingSms(
            id = 1L,
            address = "BMI",
            body = """
                بانک ملی ایران
                حساب: 0105123456001
                کارت: 6037-9918-****-4321
                برداشت: 1,500,000 ریال
                پیگیری: 987654321
                مانده: 12,450,000 ریال
                1403/05/12-14:22
            """.trimIndent()
        )

        val tx = OfflineSmsAnalyzer.parseBankTransaction(sms)
        assertNotNull(tx)
        assertEquals("بانک ملی", tx!!.bankName)
        assertFalse(tx.isDeposit)
        assertEquals(1_500_000L, tx.amountRial)
        assertEquals(150_000L, tx.amountToman)
        assertEquals(12_450_000L, tx.balanceRial)
        assertEquals(1_245_000L, tx.balanceToman)
    }

    @Test
    fun parsesGenuineBluBankDepositInTomanAndPreservesExactRial() {
        val sms = incomingSms(
            id = 2L,
            address = "BluBank",
            body = "بلوبانک\nمبلغ 250,000 تومان به حساب شما واریز شد.\nموجودی: 1,750,000 تومان"
        )

        val tx = OfflineSmsAnalyzer.parseBankTransaction(sms)
        assertNotNull(tx)
        assertEquals("بلوبانک", tx!!.bankName)
        assertTrue(tx.isDeposit)
        assertEquals(250_000L, tx.amountToman)
        assertEquals(2_500_000L, tx.amountRial)
        assertEquals(1_750_000L, tx.balanceToman)
        assertEquals(17_500_000L, tx.balanceRial)
    }

    @Test
    fun parsesSignedLineFormatFromNumericShortCodeBank() {
        val sms = incomingSms(
            id = 3L,
            address = "98200040",
            body = "حساب: 0102345678\n+4,200,005\nمانده: 19,800,005"
        )

        val tx = OfflineSmsAnalyzer.parseBankTransaction(sms)
        assertNotNull(tx)
        assertTrue(tx!!.isDeposit)
        assertEquals(4_200_005L, tx.amountRial)
        assertEquals(420_000L, tx.amountToman)
        assertEquals(19_800_005L, tx.balanceRial)
    }

    @Test
    fun rejectsDynamicPasswordOtpEvenWhenAmountIsPresent() {
        val sms = incomingSms(
            id = 10L,
            address = "BankMellat",
            body = "بانک ملت\nرمز دوم پویا: 654321\nمبلغ خرید: 500,000 ریال\nمدت اعتبار 120 ثانیه\nمحرمانه"
        )
        assertNull(OfflineSmsAnalyzer.parseBankTransaction(sms))
    }

    @Test
    fun rejectsUtilityBillsAndInstallmentReminders() {
        val electricityBill = incomingSms(
            id = 11L,
            address = "983000121",
            body = "شرکت برق\nقبض برق دوره تابستان\nمبلغ قابل پرداخت: 850,000 ریال\nشناسه قبض: 123456789\nشناسه پرداخت: 987654\nمهلت پرداخت: 1403/06/01"
        )
        val loanReminder = incomingSms(
            id = 12L,
            address = "BankMaskan",
            body = "بانک مسکن\nیادآوری قسط تسهیلات\nمبلغ قسط: 12,000,000 ریال\nسررسید: 1403/06/05\nلطفاً نسبت به پرداخت اقدام نمایید."
        )
        assertNull(OfflineSmsAnalyzer.parseBankTransaction(electricityBill))
        assertNull(OfflineSmsAnalyzer.parseBankTransaction(loanReminder))
    }

    @Test
    fun rejectsPromosTelecomPackagesFailedTxnsBalanceInquiriesAndPersonalChats() {
        val promo = incomingSms(
            id = 13L,
            address = "983000999",
            body = "فروشگاه بزرگ رفاه\nخرید بالای 500,000 تومان با 20% تخفیف ویژه! لغو11"
        )
        val telecom = incomingSms(
            id = 14L,
            address = "MCI",
            body = "همراه اول\nخرید بسته اینترنت 10 گیگابایت با مبلغ 150,000 ریال فعال شد."
        )
        val failedTx = incomingSms(
            id = 15L,
            address = "BankSaderat",
            body = "بانک صادرات\nتراکنش ناموفق به دلیل عدم کفایت موجودی\nمبلغ: 2,000,000 ریال\nمانده: 100,000 ریال"
        )
        val balanceInquiry = incomingSms(
            id = 16L,
            address = "BankTejarat",
            body = "بانک تجارت\nاعلام موجودی حساب 123456\nمانده: 5,400,000 ریال"
        )
        val personalChat = incomingSms(
            id = 17L,
            address = "+989123456789",
            body = "سلام، 500,000 تومان برات واریز کردم به بانک ملی"
        )
        val falseMelliSubstring = incomingSms(
            id = 18L,
            address = "985000444",
            body = "عملیات ثبت نام با موفقیت انجام شد. مبلغ 200,000 ریال جهت صدور کارت."
        )

        assertNull(OfflineSmsAnalyzer.parseBankTransaction(promo))
        assertNull(OfflineSmsAnalyzer.parseBankTransaction(telecom))
        assertNull(OfflineSmsAnalyzer.parseBankTransaction(failedTx))
        assertNull(OfflineSmsAnalyzer.parseBankTransaction(balanceInquiry))
        assertNull(OfflineSmsAnalyzer.parseBankTransaction(personalChat))
        assertNull(OfflineSmsAnalyzer.parseBankTransaction(falseMelliSubstring))
    }

    @Test
    fun summaryRespectsManualIgnoreByMessageIdAndSenderKeyAndFormatsUnits() {
        val now = 1_750_000_000_000L
        val messages = listOf(
            incomingSms(
                id = 101L,
                address = "BankMellat",
                body = "بانک ملت\nواریز: 2,000,000 ریال\nمانده: 10,000,000 ریال",
                dateMillis = now - 10_000L
            ),
            incomingSms(
                id = 102L,
                address = "BankMellat",
                body = "بانک ملت\nبرداشت: 500,000 ریال\nمانده: 9,500,000 ریال",
                dateMillis = now - 20_000L
            ),
            incomingSms(
                id = 103L,
                address = "983000555",
                body = "حساب: 554433\nبرداشت: 1,000,000 ریال\nمانده: 4,000,000 ریال",
                dateMillis = now - 30_000L
            )
        )

        val fullSummary = OfflineSmsAnalyzer.buildBankFinanceSummary(
            messages = messages,
            daysBack = 30,
            nowMillis = now
        )
        assertEquals(3, fullSummary.transactions.size)
        assertEquals(2_000_000L, fullSummary.totalDepositsRial)
        assertEquals(1_500_000L, fullSummary.totalWithdrawalsRial)
        assertEquals(500_000L, fullSummary.netFlowRial)
        assertEquals(50_000L, fullSummary.netFlowToman)

        val ignoredSenderKey = OfflineSmsAnalyzer.computeBankSenderKey("983000555")
        val filteredSummary = OfflineSmsAnalyzer.buildBankFinanceSummary(
            messages = messages,
            daysBack = 30,
            nowMillis = now,
            ignoredMessageIds = setOf(102L),
            ignoredSenderKeys = setOf(ignoredSenderKey)
        )
        assertEquals(1, filteredSummary.transactions.size)
        assertEquals(101L, filteredSummary.transactions.first().messageId)
        assertEquals(2_000_000L, filteredSummary.totalDepositsRial)
        assertEquals(0L, filteredSummary.totalWithdrawalsRial)

        assertEquals(
            "200,000",
            OfflineSmsAnalyzer.formatCurrencyAmount(2_000_000L, BankCurrencyUnit.TOMAN, isPersian = false)
        )
        assertEquals(
            "2,000,000",
            OfflineSmsAnalyzer.formatCurrencyAmount(2_000_000L, BankCurrencyUnit.RIAL, isPersian = false)
        )
    }
}
