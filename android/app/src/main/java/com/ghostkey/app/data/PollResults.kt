package com.ghostkey.app.data

import com.ghostkey.app.crypto.SignatureStatus

data class PollResult(
    val countsByOption: Map<String, Int>,
    val totalVotes: Int
)

private data class IdentifiedVote(
    val pollId: String,
    val optionId: String,
    val voterId: String,
    val timestamp: Long
)

fun ChatMessage.resolvedPollId(): String? =
    (content as? MessageContent.Poll)?.let { it.pollId.ifBlank { id } }

fun calculatePollResults(messages: List<ChatMessage>): Map<String, PollResult> {
    val pollsById = messages.mapNotNull { message ->
        val poll = message.content as? MessageContent.Poll ?: return@mapNotNull null
        val pollId = poll.pollId.ifBlank { message.id }
        pollId to poll
    }.toMap()
    val votes = messages.mapNotNull { message ->
        val vote = message.content as? MessageContent.PollVote ?: return@mapNotNull null
        if (message.deliveryState == DeliveryState.FAILED) return@mapNotNull null
        val poll = pollsById[vote.pollId] ?: return@mapNotNull null
        if (poll.options.none { it.id == vote.optionId }) return@mapNotNull null
        val voterId = when {
            message.isOutgoing -> "self"
            message.signatureStatus == SignatureStatus.VERIFIED -> message.signerFingerprint ?: return@mapNotNull null
            else -> return@mapNotNull null
        }
        IdentifiedVote(vote.pollId, vote.optionId, voterId, message.timestamp)
    }

    val latestVotes = votes
        .groupBy { it.pollId to it.voterId }
        .values
        .mapNotNull { voterVotes -> voterVotes.maxByOrNull(IdentifiedVote::timestamp) }

    return latestVotes
        .groupBy(IdentifiedVote::pollId)
        .mapValues { (_, pollVotes) ->
            val counts = pollVotes.groupingBy(IdentifiedVote::optionId).eachCount()
            PollResult(counts, pollVotes.size)
        }
}

fun localPollVoteOptionId(messages: List<ChatMessage>, pollId: String): String? =
    messages
        .asSequence()
        .filter { message ->
            message.isOutgoing &&
                message.deliveryState != DeliveryState.FAILED &&
                (message.content as? MessageContent.PollVote)?.pollId == pollId
        }
        .maxByOrNull(ChatMessage::timestamp)
        ?.let { (it.content as? MessageContent.PollVote)?.optionId }

fun hasLocalPollVote(messages: List<ChatMessage>, pollId: String): Boolean =
    localPollVoteOptionId(messages, pollId) != null
