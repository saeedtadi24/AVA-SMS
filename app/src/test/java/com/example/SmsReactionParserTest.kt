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
    fun outgoingReactionAlwaysUsesUniversalAppleTapbackFormatWithFullText() {
        val longPersian = "سلام عزیز، جلسه فردا ساعت ۱۰ صبح در دفتر مرکزی برگزار میشه لطفا مدارک رو هم بیار"
        val out = SmsReactionParser.buildOutgoingReactionSms(
            targetBody = longPersian,
            reaction = ReactionKind.LOVE,
            isRemoval = false,
            isPersian = true
        )
        assertEquals("Loved “$longPersian”", out)

        val removeEmph = SmsReactionParser.buildOutgoingReactionSms(
            targetBody = "حله رسیدم",
            reaction = ReactionKind.EMPHASIZE,
            isRemoval = true,
            isPersian = true
        )
        assertEquals("Removed an emphasis from “حله رسیدم”", removeEmph)
    }

    @Test
    fun parsesAppleEnglishTapbackAndRemovalIncludingBidiAndSingleQuotes() {
        val addWithBidi = SmsReactionParser.parseReactionBody("\u200ELoved “\u2068سلام خوبی؟\u2069”")
        assertNotNull(addWithBidi)
        assertEquals(ReactionKind.LOVE.emoji, addWithBidi!!.emoji)
        assertEquals("سلام خوبی؟", addWithBidi.quotedExcerpt)
        assertFalse(addWithBidi.isRemoval)

        val singleQuotes = SmsReactionParser.parseReactionBody("Liked 'See you at 8'")
        assertNotNull(singleQuotes)
        assertEquals(ReactionKind.LIKE.emoji, singleQuotes!!.emoji)
        assertEquals("See you at 8", singleQuotes.quotedExcerpt)

        val removeHeart = SmsReactionParser.parseReactionBody("Removed a heart from “See you at 8”")
        assertNotNull(removeHeart)
        assertEquals(ReactionKind.LOVE.emoji, removeHeart!!.emoji)
        assertTrue(removeHeart.isRemoval)

        val removeEmphasis = SmsReactionParser.parseReactionBody("Removed an emphasis from \"Call me\"")
        assertNotNull(removeEmphasis)
        assertEquals(ReactionKind.EMPHASIZE.emoji, removeEmphasis!!.emoji)
        assertTrue(removeEmphasis.isRemoval)
    }

    @Test
    fun parsesPersianAndGoogleSmsReactions() {
        val persian = SmsReactionParser.parseReactionBody("❤️ به «سلام خوبی؟»")
        assertNotNull(persian)
        assertEquals(ReactionKind.LOVE.emoji, persian!!.emoji)
        assertEquals("سلام خوبی؟", persian.quotedExcerpt)
        assertFalse(persian.isRemoval)

        val persianSentence = SmsReactionParser.parseReactionBody("به «سلام خوبی؟» واکنش 👍 نشان داد")
        assertNotNull(persianSentence)
        assertEquals(ReactionKind.LIKE.emoji, persianSentence!!.emoji)
        assertEquals("سلام خوبی؟", persianSentence.quotedExcerpt)

        val persianRemove = SmsReactionParser.parseReactionBody("حذف ❤️ از «سلام خوبی؟»")
        assertNotNull(persianRemove)
        assertEquals(ReactionKind.LOVE.emoji, persianRemove!!.emoji)
        assertTrue(persianRemove.isRemoval)

        val google = SmsReactionParser.parseReactionBody("👍 to “Sounds good”")
        assertNotNull(google)
        assertEquals(ReactionKind.LIKE.emoji, google!!.emoji)
        assertEquals("Sounds good", google.quotedExcerpt)
        assertFalse(google.isRemoval)

        val ios18Emoji = SmsReactionParser.parseReactionBody("Reacted 😮 to “عالی بود!”")
        assertNotNull(ios18Emoji)
        assertEquals(ReactionKind.SURPRISED.emoji, ios18Emoji!!.emoji)
        assertEquals("عالی بود!", ios18Emoji.quotedExcerpt)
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
            body = "Loved “\u200Fساعت ۸ قرار داریم یادت نره\u200F”",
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
    fun foldsIncomingReactionEvenWithCarrierClockSkew() {
        // Carrier SMSC timestamp is 15 seconds behind local phone clock so reaction appears earlier in DATE ASC
        val friendReactionWithSkewedClock = SmsMessage(
            id = 21L,
            threadId = 5L,
            address = "+989121112233",
            body = "Loved “سلام کجایی؟”",
            dateMillis = 100_000L,
            isRead = true,
            type = SmsMessageType.INBOX
        )
        val myOriginalMessage = SmsMessage(
            id = 20L,
            threadId = 5L,
            address = "+989121112233",
            body = "سلام كجايي؟", // Arabic kaf/yeh variant should also match
            dateMillis = 115_000L,
            isRead = true,
            type = SmsMessageType.SENT
        )

        val folded = SmsReactionParser.foldThreadReactions(
            listOf(friendReactionWithSkewedClock, myOriginalMessage)
        )

        assertEquals(1, folded.visibleMessages.size)
        assertEquals(20L, folded.visibleMessages.first().id)
        val reactions = folded.reactionsByMessageId[20L]
        assertNotNull(reactions)
        assertEquals(ReactionKind.LOVE.emoji, reactions!!.first().emoji)
        assertFalse(reactions.first().isFromMe)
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

    @Test
    fun formatsInboxReactionSnippetPreviewInPersianAndEnglish() {
        assertEquals(
            "❤️ به «سلام»",
            SmsReactionParser.formatSnippetPreview("Loved “سلام”", isPersian = true)
        )
        assertEquals(
            "❤️ to “Hello”",
            SmsReactionParser.formatSnippetPreview("Loved “Hello”", isPersian = false)
        )
        assertEquals(
            "پیام معمولی",
            SmsReactionParser.formatSnippetPreview("پیام معمولی", isPersian = true)
        )
    }
}
