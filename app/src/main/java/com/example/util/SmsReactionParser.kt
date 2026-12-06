package com.example.util

import com.example.model.MessageReaction
import com.example.model.SmsMessage
import kotlin.math.abs

enum class ReactionKind(
    val emoji: String,
    val appleEnglishVerb: String,
    val appleRemoveNoun: String
) {
    LOVE("❤️", "Loved", "a heart"),
    LIKE("👍", "Liked", "a like"),
    DISLIKE("👎", "Disliked", "a dislike"),
    LAUGH("😂", "Laughed at", "a laugh"),
    EMPHASIZE("‼️", "Emphasized", "an emphasis"),
    QUESTION("❓", "Questioned", "a question mark"),
    SURPRISED("😮", "Reacted 😮 to", "😮"),
    SAD("😢", "Reacted 😢 to", "😢"),
    THANKS("🙏", "Reacted 🙏 to", "🙏"),
    FIRE("🔥", "Reacted 🔥 to", "🔥"),
    PARTY("🎉", "Reacted 🎉 to", "🎉"),
    CLAP("👏", "Reacted 👏 to", "👏");

    companion object {
        val quickTapbacks: List<ReactionKind> = listOf(
            LOVE,
            LIKE,
            DISLIKE,
            LAUGH,
            EMPHASIZE,
            QUESTION
        )

        val extraTapbacks: List<ReactionKind> = listOf(
            SURPRISED,
            SAD,
            THANKS,
            FIRE,
            PARTY,
            CLAP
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
 *
 * Outgoing reactions always use the universal Apple iOS Tapback SMS format
 * ("Loved “<exact text>”", "Liked “<exact text>”", "Reacted 😮 to “<exact text>”", etc.)
 * so that Google Messages (Android), AVA SMS, and other Tapback-aware SMS clients
 * automatically fold and attach the reaction directly onto the target message bubble.
 *
 * Incoming parsing supports:
 * 1. Apple iOS Tapbacks over SMS (English verbs + iOS 18 custom emoji reactions + removals)
 * 2. Google Messages SMS reactions ("❤️ to “...”", "Reacted with ❤️ to “...”", "Removed ❤️ from “...”")
 * 3. Persian reaction formats ("❤️ به «...»", "حذف ❤️ از «...»", "به «...» واکنش ❤️ نشان داد")
 * 4. BiDi directional marks, varied quote characters, Persian/Arabic character normalization,
 *    and SMSC carrier clock skew tolerance.
 */
object SmsReactionParser {

    // Preserve exact full text for normal SMS messages so Google Messages / iOS match verbatim.
    // Only truncate extremely long multi-segment messages.
    private const val MAX_EXCERPT_CHARS = 200
    private const val CLOCK_SKEW_FALLBACK_WINDOW_MS = 10 * 60 * 1000L

    private val bidiControlRegex = Regex("[\u200E\u200F\u202A-\u202E\u2066-\u2069\uFEFF]")
    private const val OPEN_Q = """[“”"«'‘„]"""
    private const val CLOSE_Q = """[”"“»'’‟]"""

    // Apple English standard Tapback verbs
    private val appleAddRegex = Regex(
        """^(Loved|Liked|Disliked|Laughed\s+at|Emphasized|Questioned)\s+$OPEN_Q(.+)$CLOSE_Q\s*$""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    private val appleRemoveRegex = Regex(
        """^Removed\s+(?:a\s+heart|an\s+emphasis|an\s+exclamation|a\s+like|a\s+dislike|a\s+laugh|a\s+question\s+mark|a\s+reaction\s+(.+?)|(.+?))\s+from\s+$OPEN_Q(.+)$CLOSE_Q\s*$""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    // iOS 18+ & Google Messages emoji reaction format
    private val emojiAddEnglishRegex = Regex(
        """^(?:Reacted\s+(?:with\s+)?)?(\S{1,8})\s+to\s+$OPEN_Q(.+)$CLOSE_Q\s*$""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    // Persian AVA SMS reaction formats ("❤️ به «...»" / "واکنش ❤️ به «...»")
    private val persianAddRegex = Regex(
        """^(?:واکنش\s+)?(\S{1,8})\s+به\s+$OPEN_Q(.+)$CLOSE_Q\s*$""",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )

    // Persian sentence format ("به «...» واکنش ❤️ نشان داد")
    private val persianSentenceAddRegex = Regex(
        """^به\s+$OPEN_Q(.+)$CLOSE_Q\s+واکنش\s+(\S{1,8})\s+نشان\s+داد\.?\s*$""",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )

    private val persianRemoveRegex = Regex(
        """^حذف\s+(?:واکنش\s+)?(\S{1,8})\s+از\s+$OPEN_Q(.+)$CLOSE_Q\s*$""",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )

    /**
     * Builds the universal Apple iOS Tapback SMS payload so Google Messages & AVA SMS
     * automatically attach the reaction directly to the target message bubble.
     */
    fun buildOutgoingReactionSms(
        targetBody: String,
        reaction: ReactionKind,
        isRemoval: Boolean,
        @Suppress("UNUSED_PARAMETER") isPersian: Boolean = false
    ): String {
        val excerpt = buildVerbatimExcerpt(targetBody)
        return if (isRemoval) {
            "Removed ${reaction.appleRemoveNoun} from “$excerpt”"
        } else {
            "${reaction.appleEnglishVerb} “$excerpt”"
        }
    }

    /**
     * Formats a reaction SMS snippet nicely for the conversation inbox preview list.
     */
    fun formatSnippetPreview(snippet: String, isPersian: Boolean): String {
        val parsed = parseReactionBody(snippet) ?: return snippet.replace('\n', ' ')
        val cleanExcerpt = parsed.quotedExcerpt.replace('\n', ' ').trim()
        return if (isPersian) {
            if (parsed.isRemoval) {
                "حذف ${parsed.emoji} از «$cleanExcerpt»"
            } else {
                "${parsed.emoji} به «$cleanExcerpt»"
            }
        } else {
            if (parsed.isRemoval) {
                "Removed ${parsed.emoji} from “$cleanExcerpt”"
            } else {
                "${parsed.emoji} to “$cleanExcerpt”"
            }
        }
    }

    fun parseReactionBody(body: String): ParsedSmsReaction? {
        val cleaned = stripBidiControls(body).trim()
        if (cleaned.length < 5) return null

        persianRemoveRegex.matchEntire(cleaned)?.let { match ->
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

        persianAddRegex.matchEntire(cleaned)?.let { match ->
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

        persianSentenceAddRegex.matchEntire(cleaned)?.let { match ->
            val excerpt = match.groupValues[1].trim()
            val rawEmoji = match.groupValues[2].trim()
            if (isValidReactionToken(rawEmoji) && excerpt.isNotEmpty()) {
                return ParsedSmsReaction(
                    emoji = canonicalizeEmoji(rawEmoji),
                    quotedExcerpt = excerpt,
                    isRemoval = false
                )
            }
        }

        appleAddRegex.matchEntire(cleaned)?.let { match ->
            val verb = match.groupValues[1].lowercase().replace(Regex("\\s+"), " ")
            val excerpt = match.groupValues[2].trim()
            val emoji = when (verb) {
                "loved" -> ReactionKind.LOVE.emoji
                "liked" -> ReactionKind.LIKE.emoji
                "disliked" -> ReactionKind.DISLIKE.emoji
                "laughed at" -> ReactionKind.LAUGH.emoji
                "emphasized" -> ReactionKind.EMPHASIZE.emoji
                "questioned" -> ReactionKind.QUESTION.emoji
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

        appleRemoveRegex.matchEntire(cleaned)?.let { match ->
            val lower = cleaned.lowercase()
            val reactionToken = match.groupValues[1].ifBlank { match.groupValues[2] }.trim()
            val excerpt = match.groupValues[3].trim()
            val emoji = when {
                lower.startsWith("removed a heart from") -> ReactionKind.LOVE.emoji
                lower.startsWith("removed a like from") -> ReactionKind.LIKE.emoji
                lower.startsWith("removed a dislike from") -> ReactionKind.DISLIKE.emoji
                lower.startsWith("removed a laugh from") -> ReactionKind.LAUGH.emoji
                lower.startsWith("removed an emphasis from") ||
                    lower.startsWith("removed an exclamation from") -> ReactionKind.EMPHASIZE.emoji
                lower.startsWith("removed a question mark from") -> ReactionKind.QUESTION.emoji
                isValidReactionToken(reactionToken) -> canonicalizeEmoji(reactionToken)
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

        emojiAddEnglishRegex.matchEntire(cleaned)?.let { match ->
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
     *
     * Handles carrier SMSC clock skew (where an incoming reaction SMS has a timestamp slightly
     * earlier than the local phone timestamp of the message it reacted to) via a two-pass match.
     */
    fun foldThreadReactions(messages: List<SmsMessage>): FoldedConversationMessages {
        if (messages.isEmpty()) {
            return FoldedConversationMessages(emptyList(), emptyMap())
        }

        val parsedPerIndex = Array<ParsedSmsReaction?>(messages.size) { idx ->
            parseReactionBody(messages[idx].body)
        }
        val nonReactionEntries = ArrayList<Pair<Int, SmsMessage>>(messages.size)
        messages.forEachIndexed { idx, msg ->
            if (parsedPerIndex[idx] == null) {
                nonReactionEntries.add(idx to msg)
            }
        }

        val visible = ArrayList<SmsMessage>(messages.size)
        // Per target messageId: map of (isFromMe -> emoji) so each side has at most one active tapback per message
        val activeReactionBySender = LinkedHashMap<Long, MutableMap<Boolean, String>>()

        messages.forEachIndexed { idx, msg ->
            val parsed = parsedPerIndex[idx]
            val target = if (parsed != null) {
                // 1. Prefer the most recent matching message that came BEFORE this reaction
                findTargetMessage(visible, parsed.quotedExcerpt)
                    // 2. Clock-skew fallback: check non-reaction messages with nearby timestamp
                    ?: findClockSkewTargetMessage(
                        reactionMsg = msg,
                        reactionIndex = idx,
                        nonReactionEntries = nonReactionEntries,
                        quotedExcerpt = parsed.quotedExcerpt
                    )
            } else {
                null
            }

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

    private fun buildVerbatimExcerpt(body: String): String {
        val trimmed = body.trim()
        return if (trimmed.length <= MAX_EXCERPT_CHARS) {
            trimmed
        } else {
            trimmed.take(MAX_EXCERPT_CHARS - 1).trimEnd() + "…"
        }
    }

    private fun findTargetMessage(
        candidates: List<SmsMessage>,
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
        for (i in candidates.lastIndex downTo 0) {
            val candidate = candidates[i]
            val cleanBody = normalizeForMatch(candidate.body)
            if (cleanBody == cleanQuoted) return candidate
            if (isTruncated && prefix.length >= 4 && cleanBody.startsWith(prefix)) {
                return candidate
            }
        }

        // Fallback: prefix match even if sender truncated without ellipsis
        if (prefix.length >= 8) {
            for (i in candidates.lastIndex downTo 0) {
                val candidate = candidates[i]
                val cleanBody = normalizeForMatch(candidate.body)
                if (cleanBody.startsWith(prefix)) return candidate
            }
        }
        return null
    }

    private fun findClockSkewTargetMessage(
        reactionMsg: SmsMessage,
        reactionIndex: Int,
        nonReactionEntries: List<Pair<Int, SmsMessage>>,
        quotedExcerpt: String
    ): SmsMessage? {
        val cleanQuoted = normalizeForMatch(quotedExcerpt)
        if (cleanQuoted.isEmpty()) return null
        val isTruncated = cleanQuoted.endsWith("…") || cleanQuoted.endsWith("...")
        val prefix = cleanQuoted
            .removeSuffix("…")
            .removeSuffix("...")
            .trimEnd()

        // Look for messages appearing slightly after this reaction due to SMSC clock skew
        val laterCandidates = nonReactionEntries
            .asSequence()
            .filter { (idx, msg) ->
                idx > reactionIndex &&
                    abs(msg.dateMillis - reactionMsg.dateMillis) <= CLOCK_SKEW_FALLBACK_WINDOW_MS
            }
            .sortedBy { (_, msg) -> abs(msg.dateMillis - reactionMsg.dateMillis) }
            .map { it.second }
            .toList()

        for (candidate in laterCandidates) {
            val cleanBody = normalizeForMatch(candidate.body)
            if (cleanBody == cleanQuoted) return candidate
            if (isTruncated && prefix.length >= 4 && cleanBody.startsWith(prefix)) {
                return candidate
            }
            if (prefix.length >= 8 && cleanBody.startsWith(prefix)) {
                return candidate
            }
        }
        return null
    }

    private fun stripBidiControls(text: String): String {
        return bidiControlRegex.replace(text, "")
    }

    private fun normalizeForMatch(text: String): String {
        return stripBidiControls(text)
            .replace('ي', 'ی')
            .replace('ك', 'ک')
            .replace('ة', 'ه')
            .replace('\u200C', ' ')
            .trim()
            .replace(Regex("\\s+"), " ")
    }

    private fun canonicalizeEmoji(token: String): String {
        return ReactionKind.fromEmoji(token)?.emoji ?: token.trim()
    }

    private fun isValidReactionToken(token: String): Boolean {
        if (token.isBlank()) return false
        if (ReactionKind.fromEmoji(token) != null) return true
        val hasNonAsciiSymbol = token.any { ch ->
            ch.code > 0x00FF || ch == '!' || ch == '?'
        }
        val hasLetterOrDigit = token.any { it.isLetterOrDigit() }
        return hasNonAsciiSymbol && !hasLetterOrDigit
    }
}
