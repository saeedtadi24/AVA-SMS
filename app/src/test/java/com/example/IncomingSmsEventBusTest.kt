package com.example

import com.example.sms.IncomingSmsEventBus
import com.example.sms.IncomingSmsLiveEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class IncomingSmsEventBusTest {

    @Before
    fun setUp() {
        IncomingSmsEventBus.clearDedupForTest()
        IncomingSmsEventBus.setAppForeground(false)
        IncomingSmsEventBus.setActiveConversation(null, null)
    }

    @Test
    fun emitIncoming_deduplicatesIdenticalSenderAndBodyWithinWindow() {
        val baseTime = 1_750_000_000_000L
        val eventA = IncomingSmsLiveEvent(
            threadId = 42L,
            address = "+989121234567",
            senderName = "علی",
            body = "سلام رسیدی؟",
            timestampMillis = baseTime,
            subscriptionId = 1,
            otpCode = null
        )
        val duplicateVariant = eventA.copy(
            address = "09121234567",
            timestampMillis = baseTime + 500L
        )
        val laterRepeat = eventA.copy(timestampMillis = baseTime + 7_000L)

        assertTrue(IncomingSmsEventBus.emitIncoming(eventA, nowMillis = baseTime))
        assertFalse(IncomingSmsEventBus.emitIncoming(duplicateVariant, nowMillis = baseTime + 1_000L))
        assertTrue(IncomingSmsEventBus.emitIncoming(laterRepeat, nowMillis = baseTime + 7_000L))
    }

    @Test
    fun isViewingConversation_matchesForegroundThreadOrNormalizedAddress() {
        IncomingSmsEventBus.setActiveConversation(threadId = 10L, address = "09121234567")

        // Background -> false
        IncomingSmsEventBus.setAppForeground(false)
        assertFalse(IncomingSmsEventBus.isViewingConversation(10L, "+989121234567"))

        // Foreground + matching threadId -> true
        IncomingSmsEventBus.setAppForeground(true)
        assertTrue(IncomingSmsEventBus.isViewingConversation(10L, "unknown"))

        // Foreground + matching normalized phone -> true
        assertTrue(IncomingSmsEventBus.isViewingConversation(-1L, "+989121234567"))

        // Foreground + different sender/thread -> false
        assertFalse(IncomingSmsEventBus.isViewingConversation(99L, "+989351112233"))
    }
}
