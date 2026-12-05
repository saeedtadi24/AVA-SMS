package com.example.util

import com.example.model.MessageReaction
import com.example.model.SmsMessage

enum class ReactionKind(
    val emoji: String,
    val appleEnglishVerb: String,
    val appleRemoveNoun: String
) {
    LOVE("❤️", "Loved", "a heart"),
    LIKE("👍", "Liked", "a like"),
    DISLIKE("👎", "Disliked", "a dislike"),
    LAUGH("😂", "Laughed at", "a laugh"),
    EMPHASIZE("‼️", "Emphasized", "an exclamation"),
    QUESTION("❓", "Questioned", "a question mark"),
    SURPRISED("😮", "Reacted 😮 to", "😮"),
    SAD("😢", "Reacted 😢 to", "😢"),
    THANKS("🙏", "Reacted 🙏 to", "🙏");

    companion object {
        val quickTapbacks: List<ReactionKind> = listOf(
            LOVE,
            LIKE,
            DISLIKE,
            LAUGH,
            EMPHASIZE,
            QUESTION
        )

        fun fromEmoji(raw: String): ReactionKind? {
            val cleaned = normalizeEmoji(raw)
            return entries.firstOrNull { normalizeEmoji(it.emoji) == cleaned }
        }

        fun normalizeEmoji(raw: String): String {
            return raw.trim()
                .replace("\uFE0F", "")
                .replace("\u200D", "")
        }
    }
}

data class ParsedSmsReaction(
    val emoji: String,
    val quotedExcerpt: String,
    val isRemoval: Boolean
)

data class FoldedConversationMessages(
    val visibleMessages: List<SmsMessage>,
    val reactionsByMessageId: Map<Long, List<MessageReaction>>
)

/**
 * Offline standard SMS reaction encoder & parser.
 * Supports:
 * 1. Apple iOS Tapbacks over SMS ("Loved “...”", "Liked “...”", "Reacted 😮 to “...”", "Removed a heart from “...”")
 * 2. Google Messages SMS reactions ("❤️ to “...”", "Removed ❤️ from “...”")
 * 3. Persian standard AVA SMS reactions ("❤️ به «...»", "حذف ❤️ از «...»")
 */
object SmsReactionParser {

    private const val MAX_EXCERPT_CHARS = 44

    // Apple English standard Tapback verbs
    private val appleAddRegex = Regex(
        """^(Loved|Liked|Disliked|Laughed at|Emphasized|Questioned)\s+[“"«](.+)[”"»]\s*$""",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )

    private val appleRemoveRegex = Regex(
        """^Removed\s+(?:a\s+heart|an\s+exclamation|a\s+like|a\s+dislike|a\s+laugh|a\s+question\s+mark|(.+?))\s+from\s+[“"«](.+)[”"»]\s*$""",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )

    // iOS 18+ & Google Messages emoji reaction format
    private val emojiAddEnglishRegex = Regex(
        """^(?:Reacted\s+)?(\S{1,8})\s+to\s+[“"«](.+)[”"»]\s*$""",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )

    // Persian AVA SMS reaction formats
    private val persianAddRegex = Regex(
        """^(?:واکنش\s+)?(\S{1,8})\s+به\s+[«“"](.+)[»”"]\s*$""",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )

    private val persianRemoveRegex = Regex(
        """^حذف\s+(?:واکنش\s+)?(\S{1,8})\s+از\s+[«“"](.+)[»”"]\s*$""",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )

    fun buildOutgoingReactionSms(
        targetBody: String,
        reaction: ReactionKind,
        isRemoval: Boolean,
        isPersian: Boolean
    ): String {
        val excerpt = buildExcerpt(targetBody)
        return if (isPersian) {
            if (isRemoval) {
                "حذف ${reaction.emoji} از «$excerpt»"
            } else {
                "${reaction.emoji} به «$excerpt»"
            }
        } else {
            if (isRemoval) {
                "Removed ${reaction.appleRemoveNoun} from “$excerpt”"
            } else {
                "${reaction.appleEnglishVerb} “$excerpt”"
            }
        }
    }

    fun parseReactionBody(body: String): ParsedSmsReaction? {
        val trimmed = body.trim()
        if (trimmed.length < 6) return null

        persianRemoveRegex.matchEntire(trimmed)?.let { match ->
            val rawEmoji = match.groupValues[1].trim()
            val excerpt = match.groupValues[2].trim()
            if (isValidReactionToken(rawEmoji) && excerpt.isNotEmpty()) {
                return ParsedSmsReaction(
                    emoji = canonicalizeEmoji(rawEmoji),
                    quotedExcerpt = excerpt,
                    isRemoval = true
                )
            }
        }

        persianAddRegex.matchEntire(trimmed)?.let { match ->
            val rawEmoji = match.groupValues[1].trim()
            val excerpt = match.groupValues[2].trim()
            if (isValidReactionToken(rawEmoji) && excerpt.isNotEmpty()) {
                return ParsedSmsReaction(
                    emoji = canonicalizeEmoji(rawEmoji),
                    quotedExcerpt = excerpt,
                    isRemoval = false
                )
            }
        }

        appleAddRegex.matchEntire(trimmed)?.let { match ->
            val verb = match.groupValues[1]
            val excerpt = match.groupValues[2].trim()
            val emoji = when (verb) {
                "Loved" -> ReactionKind.LOVE.emoji
                "Liked" -> ReactionKind.LIKE.emoji
                "Disliked" -> ReactionKind.DISLIKE.emoji
                "Laughed at" -> ReactionKind.LAUGH.emoji
                "Emphasized" -> ReactionKind.EMPHASIZE.emoji
                "Questioned" -> ReactionKind.QUESTION.emoji
                else -> return null
            }
            if (excerpt.isNotEmpty()) {
                return ParsedSmsReaction(
                    emoji = emoji,
                    quotedExcerpt = excerpt,
                    isRemoval = false
                )
            }
        }

        appleRemoveRegex.matchEntire(trimmed)?.let { match ->
            val lower = trimmed.lowercase()
            val excerpt = match.groupValues[2].trim()
            val explicitToken = match.groupValues[1].trim()
            val emoji = when {
                lower.startsWith("removed a heart from") -> ReactionKind.LOVE.emoji
                lower.startsWith("removed a like from") -> ReactionKind.LIKE.emoji
                lower.startsWith("removed a dislike from") -> ReactionKind.DISLIKE.emoji
                lower.startsWith("removed a laugh from") -> ReactionKind.LAUGH.emoji
                lower.startsWith("removed an exclamation from") -> ReactionKind.EMPHASIZE.emoji
                lower.startsWith("removed a question mark from") -> ReactionKind.QUESTION.emoji
                isValidReactionToken(explicitToken) -> canonicalizeEmoji(explicitToken)
                else -> return null
            }
            if (excerpt.isNotEmpty()) {
                return ParsedSmsReaction(
                    emoji = emoji,
                    quotedExcerpt = excerpt,
                    isRemoval = true
                )
            }
        }

        emojiAddEnglishRegex.matchEntire(trimmed)?.let { match ->
            val rawEmoji = match.groupValues[1].trim()
            val excerpt = match.groupValues[2].trim()
            if (isValidReactionToken(rawEmoji) && excerpt.isNotEmpty()) {
                return ParsedSmsReaction(
                    emoji = canonicalizeEmoji(rawEmoji),
                    quotedExcerpt = excerpt,
                    isRemoval = false
                )
            }
        }

        return null
    }

    /**
     * Folds chronological SMS messages by attaching parsed reaction SMS messages onto their target
     * messages and hiding matched reaction SMS bubbles from the visible stream.
     */
    fun foldThreadReactions(messages: List<SmsMessage>): FoldedConversationMessages {
        if (messages.isEmpty()) {
            return FoldedConversationMessages(emptyList(), emptyMap())
        }

        val visible = ArrayList<SmsMessage>(messages.size)
        // Per target messageId: map of (isFromMe -> emoji) so each side has at most one active tapback per message
        val activeReactionBySender = LinkedHashMap<Long, MutableMap<Boolean, String>>()

        for (msg in messages) {
            val parsed = parseReactionBody(msg.body)
            val target = if (parsed != null) findTargetMessage(visible, parsed.quotedExcerpt) else null

            if (parsed != null && target != null) {
                val isFromMe = !msg.isIncoming
                val perSender = activeReactionBySender.getOrPut(target.id) { LinkedHashMap() }
                if (parsed.isRemoval) {
                    val current = perSender[isFromMe]
                    if (current == null ||
                        ReactionKind.normalizeEmoji(current) == ReactionKind.normalizeEmoji(parsed.emoji)
                    ) {
                        perSender.remove(isFromMe)
                    }
                } else {
                    perSender[isFromMe] = parsed.emoji
                }
            } else {
                visible.add(msg)
            }
        }

        val resolved = HashMap<Long, List<MessageReaction>>(activeReactionBySender.size)
        activeReactionBySender.forEach { (messageId, senderMap) ->
            if (senderMap.isNotEmpty()) {
                // Aggregate counts per emoji while tracking if "me" reacted with it
                val grouped = LinkedHashMap<String, Pair<Int, Boolean>>()
                senderMap.forEach { (isFromMe, emoji) ->
                    val existing = grouped[emoji]
                    if (existing == null) {
                        grouped[emoji] = 1 to isFromMe
                    } else {
                        grouped[emoji] = (existing.first + 1) to (existing.second || isFromMe)
                    }
                }
                resolved[messageId] = grouped.map { (emoji, info) ->
                    MessageReaction(
                        emoji = emoji,
                        count = info.first,
                        isFromMe = info.second
                    )
                }
            }
        }

        return FoldedConversationMessages(
            visibleMessages = visible,
            reactionsByMessageId = resolved
        )
    }

    private fun buildExcerpt(body: String): String {
        val singleLine = body.trim().replace(Regex("\\s+"), " ")
        return if (singleLine.length <= MAX_EXCERPT_CHARS) {
            singleLine
        } else {
            singleLine.take(MAX_EXCERPT_CHARS - 1).trimEnd() + "…"
        }
    }

    private fun findTargetMessage(
        previousMessages: List<SmsMessage>,
        quotedExcerpt: String
    ): SmsMessage? {
        val cleanQuoted = normalizeForMatch(quotedExcerpt)
        if (cleanQuoted.isEmpty()) return null
        val isTruncated = cleanQuoted.endsWith("…") || cleanQuoted.endsWith("...")
        val prefix = cleanQuoted
            .removeSuffix("…")
            .removeSuffix("...")
            .trimEnd()

        // Search newest to oldest so reactions target the most recent matching SMS
        for (i in previousMessages.lastIndex downTo 0) {
            val candidate = previousMessages[i]
            val cleanBody = normalizeForMatch(candidate.body)
            if (cleanBody == cleanQuoted) return candidate
            if (isTruncated && prefix.length >= 4 && cleanBody.startsWith(prefix)) {
                return candidate
            }
        }

        // Fallback: prefix match even if sender truncated without ellipsis
        if (prefix.length >= 8) {
            for (i in previousMessages.lastIndex downTo 0) {
                val candidate = previousMessages[i]
                val cleanBody = normalizeForMatch(candidate.body)
                if (cleanBody.startsWith(prefix)) return candidate
            }
        }
        return null
    }

    private fun normalizeForMatch(text: String): String {
        return text.trim().replace(Regex("\\s+"), " ")
    }

    private fun canonicalizeEmoji(token: String): String {
        return ReactionKind.fromEmoji(token)?.emoji ?: token.trim()
    }

    private fun isValidReactionToken(token: String): Boolean {
        if (token.isBlank()) return false
        if (ReactionKind.fromEmoji(token) != null) return true
        // Reject plain ASCII letters/digits so regular words are never misparsed as emoji reactions
        val hasNonAsciiSymbol = token.any { ch ->
            ch.code > 0x00FF || ch == '!' || ch == '?'
        }
        val hasLetterOrDigit = token.any { it.isLetterOrDigit() }
        return hasNonAsciiSymbol && !hasLetterOrDigit
    }
}
