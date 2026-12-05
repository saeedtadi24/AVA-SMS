package com.example

import com.example.model.SmsMessage
import com.example.model.SmsMessageType
import com.example.util.ReactionKind
import com.example.util.SmsReactionParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsReactionParserTest {

    @Test
    fun parsesAppleEnglishTapbackAndRemoval() {
        val add = SmsReactionParser.parseReactionBody("Loved “See you at 8”")
        assertNotNull(add)
        assertEquals(ReactionKind.LOVE.emoji, add!!.emoji)
        assertEquals("See you at 8", add.quotedExcerpt)
        assertFalse(add.isRemoval)

        val remove = SmsReactionParser.parseReactionBody("Removed a heart from “See you at 8”")
        assertNotNull(remove)
        assertEquals(ReactionKind.LOVE.emoji, remove!!.emoji)
        assertTrue(remove.isRemoval)
    }

    @Test
    fun parsesPersianAndGoogleSmsReactions() {
        val persian = SmsReactionParser.parseReactionBody("❤️ به «سلام خوبی؟»")
        assertNotNull(persian)
        assertEquals(ReactionKind.LOVE.emoji, persian!!.emoji)
        assertEquals("سلام خوبی؟", persian.quotedExcerpt)
        assertFalse(persian.isRemoval)

        val persianRemove = SmsReactionParser.parseReactionBody("حذف ❤️ از «سلام خوبی؟»")
        assertNotNull(persianRemove)
        assertEquals(ReactionKind.LOVE.emoji, persianRemove!!.emoji)
        assertTrue(persianRemove.isRemoval)

        val google = SmsReactionParser.parseReactionBody("👍 to “Sounds good”")
        assertNotNull(google)
        assertEquals(ReactionKind.LIKE.emoji, google!!.emoji)
        assertEquals("Sounds good", google.quotedExcerpt)
        assertFalse(google.isRemoval)
    }

    @Test
    fun normalMessagesAreNotMisparsedAsReactions() {
        assertNull(SmsReactionParser.parseReactionBody("سلام به «تهران» رسیدم"))
        assertNull(SmsReactionParser.parseReactionBody("Hi to \"everyone\""))
    }

    @Test
    fun foldsReactionsOntoTargetBubblesAndAggregatesCounts() {
        val incoming = SmsMessage(
            id = 1L,
            threadId = 10L,
            address = "+989121112233",
            body = "ساعت ۸ قرار داریم یادت نره",
            dateMillis = 1000L,
            isRead = true,
            type = SmsMessageType.INBOX
        )
        val myReactionBody = SmsReactionParser.buildOutgoingReactionSms(
            targetBody = incoming.body,
            reaction = ReactionKind.LOVE,
            isRemoval = false,
            isPersian = true
        )
        val myReactionSms = SmsMessage(
            id = 2L,
            threadId = 10L,
            address = "+989121112233",
            body = myReactionBody,
            dateMillis = 2000L,
            isRead = true,
            type = SmsMessageType.SENT
        )
        val friendAppleReactionSms = SmsMessage(
            id = 3L,
            threadId = 10L,
            address = "+989121112233",
            body = "Loved “ساعت ۸ قرار داریم یادت نره”",
            dateMillis = 3000L,
            isRead = true,
            type = SmsMessageType.INBOX
        )

        val folded = SmsReactionParser.foldThreadReactions(
            listOf(incoming, myReactionSms, friendAppleReactionSms)
        )

        assertEquals(1, folded.visibleMessages.size)
        assertEquals(1L, folded.visibleMessages.first().id)

        val reactions = folded.reactionsByMessageId[1L]
        assertNotNull(reactions)
        assertEquals(1, reactions!!.size)
        assertEquals(ReactionKind.LOVE.emoji, reactions.first().emoji)
        assertEquals(2, reactions.first().count)
        assertTrue(reactions.first().isFromMe)
    }

    @Test
    fun removesReactionWhenRemovalSmsArrives() {
        val msg = SmsMessage(
            id = 10L,
            threadId = 1L,
            address = "+989120000000",
            body = "فایل رو برات فرستادم بررسی کن",
            dateMillis = 1000L,
            isRead = true,
            type = SmsMessageType.INBOX
        )
        val add = SmsMessage(
            id = 11L,
            threadId = 1L,
            address = "+989120000000",
            body = SmsReactionParser.buildOutgoingReactionSms(msg.body, ReactionKind.LIKE, false, true),
            dateMillis = 2000L,
            isRead = true,
            type = SmsMessageType.SENT
        )
        val remove = SmsMessage(
            id = 12L,
            threadId = 1L,
            address = "+989120000000",
            body = SmsReactionParser.buildOutgoingReactionSms(msg.body, ReactionKind.LIKE, true, true),
            dateMillis = 3000L,
            isRead = true,
            type = SmsMessageType.SENT
        )

        val folded = SmsReactionParser.foldThreadReactions(listOf(msg, add, remove))
        assertEquals(1, folded.visibleMessages.size)
        assertTrue(folded.reactionsByMessageId[10L].isNullOrEmpty())
    }
}
