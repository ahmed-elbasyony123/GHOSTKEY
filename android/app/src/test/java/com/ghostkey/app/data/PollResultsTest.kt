package com.ghostkey.app.data

import com.ghostkey.app.crypto.SignatureStatus
import com.ghostkey.app.crypto.WireFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PollResultsTest {

    @Test
    fun countsOnlyVerifiedVotersAndUsesTheirLatestVote() {
        val pollId = "poll-id"
        val firstOption = "option-a"
        val secondOption = "option-b"
        val messages = listOf(
            ChatMessage(
                id = pollId,
                isOutgoing = false,
                content = MessageContent.Poll(
                    "Question",
                    listOf(
                        MessageContent.PollOption(firstOption, "First"),
                        MessageContent.PollOption(secondOption, "Second")
                    )
                ),
                timestamp = 0L
            ),
            vote("a1", pollId, firstOption, "fingerprint-a", 1L),
            vote("a2", pollId, secondOption, "fingerprint-a", 2L),
            vote("invalid-option", pollId, "not-an-option", "fingerprint-c", 3L),
            vote("unverified", pollId, firstOption, "fingerprint-b", 3L, SignatureStatus.UNSIGNED),
            ChatMessage(
                id = "self",
                isOutgoing = true,
                content = MessageContent.PollVote(pollId, firstOption),
                timestamp = 4L
            )
        )

        val result = calculatePollResults(messages)[pollId]

        assertEquals(2, result?.totalVotes)
        assertEquals(mapOf(secondOption to 1, firstOption to 1), result?.countsByOption)
        assertTrue(hasLocalPollVote(messages, pollId))
        assertEquals(firstOption, localPollVoteOptionId(messages, pollId))
        assertFalse(hasLocalPollVote(messages, "another-poll"))
        assertEquals(null, localPollVoteOptionId(messages, "another-poll"))
    }

    @Test
    fun incomingPollWithRelayUuidUsesWirePollIdForResultsAndVoting() {
        val wirePollId = "0123456789abcdef0123456789abcdef"
        val optionA = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
        val optionB = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
        val wire = WireFormat.parse(
            WireFormat.buildPoll(
                question = "Relay poll?",
                options = listOf(optionA to "Yes", optionB to "No"),
                pollId = wirePollId
            )
        )!!
        val decodedContent = MessagingService.decodeWireContent(wire, ByteArray(0)) as MessageContent.Poll
        val incomingPollMsg = ChatMessage(
            id = "550e8400-e29b-41d4-a716-446655440000",
            isOutgoing = false,
            content = decodedContent,
            timestamp = 10L
        )
        val resolvedId = incomingPollMsg.resolvedPollId()!!
        assertEquals(wirePollId, resolvedId)
        assertEquals(wirePollId, WireFormat.parse(WireFormat.buildPollVote(resolvedId, optionA))?.pollId)

        val messages = listOf(
            incomingPollMsg,
            vote("peer-vote", resolvedId, optionB, "fingerprint-peer", 11L),
            ChatMessage(
                id = "self-vote",
                isOutgoing = true,
                content = MessageContent.PollVote(resolvedId, optionA),
                timestamp = 12L
            )
        )
        val result = calculatePollResults(messages)[resolvedId]
        assertEquals(2, result?.totalVotes)
        assertEquals(mapOf(optionA to 1, optionB to 1), result?.countsByOption)
        assertEquals(optionA, localPollVoteOptionId(messages, resolvedId))
    }

    private fun vote(
        id: String,
        pollId: String,
        optionId: String,
        fingerprint: String,
        timestamp: Long,
        signatureStatus: SignatureStatus = SignatureStatus.VERIFIED
    ) = ChatMessage(
        id = id,
        isOutgoing = false,
        content = MessageContent.PollVote(pollId, optionId),
        timestamp = timestamp,
        signatureStatus = signatureStatus,
        signerFingerprint = fingerprint
    )
}
