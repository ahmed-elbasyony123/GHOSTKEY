package com.ghostkey.app.data

import androidx.compose.runtime.Immutable
import com.ghostkey.app.crypto.SignatureStatus

val DEFAULT_QUICK_REACTIONS = listOf("❤️", "👍", "😂", "😮", "😢", "🙏", "🔥")

@Immutable
data class ReactionGroup(
    val emoji: String,
    val count: Int,
    val reactedByMe: Boolean
)

private data class IndexedReaction(
    val targetMessageId: String,
    val reactorId: String,
    val emoji: String,
    val timestamp: Long,
    val index: Int
)

/**
 * Aggregates live reaction events per visible message ID.
 * Only local outgoing reactions and signature-verified incoming reactions are counted,
 * and the latest reaction from each sender replaces prior emojis (empty clears).
 */
fun calculateMessageReactions(messages: List<ChatMessage>): Map<String, List<ReactionGroup>> {
    val canonicalIdByRef = HashMap<String, String>(messages.size * 2)
    for (message in messages) {
        if (message.isAuxiliaryEvent) continue
        canonicalIdByRef[message.id] = message.id
        val wireId = message.wireMsgId?.trim()
        if (!wireId.isNullOrEmpty()) {
            canonicalIdByRef[wireId] = message.id
        }
    }
    if (canonicalIdByRef.isEmpty()) return emptyMap()

    val events = ArrayList<IndexedReaction>()
    messages.forEachIndexed { index, message ->
        val reaction = message.content as? MessageContent.Reaction ?: return@forEachIndexed
        if (message.deliveryState == DeliveryState.FAILED) return@forEachIndexed
        val canonicalTarget = canonicalIdByRef[reaction.targetMsgId.trim()] ?: return@forEachIndexed
        val reactorId = when {
            message.isOutgoing -> "self"
            message.signatureStatus == SignatureStatus.VERIFIED ->
                message.signerFingerprint?.takeIf { it.isNotBlank() } ?: return@forEachIndexed
            else -> return@forEachIndexed
        }
        events += IndexedReaction(
            targetMessageId = canonicalTarget,
            reactorId = reactorId,
            emoji = reaction.emoji.trim(),
            timestamp = message.timestamp,
            index = index
        )
    }
    if (events.isEmpty()) return emptyMap()

    val latestPerReactor = events
        .groupBy { it.targetMessageId to it.reactorId }
        .values
        .mapNotNull { list ->
            list.maxWithOrNull(compareBy<IndexedReaction> { it.timestamp }.thenBy { it.index })
        }
        .filter { it.emoji.isNotEmpty() }

    return latestPerReactor
        .groupBy(IndexedReaction::targetMessageId)
        .mapValues { (_, targetEvents) ->
            targetEvents
                .groupBy(IndexedReaction::emoji)
                .map { (emoji, group) ->
                    ReactionGroup(
                        emoji = emoji,
                        count = group.size,
                        reactedByMe = group.any { it.reactorId == "self" }
                    )
                }
                .sortedWith(compareByDescending<ReactionGroup> { it.count }.thenByDescending { it.reactedByMe })
        }
}

fun localReactionEmoji(messages: List<ChatMessage>, targetMessage: ChatMessage): String? {
    val refs = buildSet {
        add(targetMessage.id)
        targetMessage.wireMsgId?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
    }
    var latestTs = Long.MIN_VALUE
    var latestIdx = -1
    var latestEmoji: String? = null
    messages.forEachIndexed { index, msg ->
        val reaction = msg.content as? MessageContent.Reaction ?: return@forEachIndexed
        if (!msg.isOutgoing || msg.deliveryState == DeliveryState.FAILED) return@forEachIndexed
        if (reaction.targetMsgId.trim() !in refs) return@forEachIndexed
        if (msg.timestamp > latestTs || (msg.timestamp == latestTs && index > latestIdx)) {
            latestTs = msg.timestamp
            latestIdx = index
            latestEmoji = reaction.emoji.trim().ifEmpty { null }
        }
    }
    return latestEmoji
}
