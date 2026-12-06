package com.ghostkey.app.data

import com.ghostkey.app.crypto.SignatureStatus
import com.ghostkey.app.crypto.WireFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReactionResultsTest {

    @Test
    fun aggregatesVerifiedLatestReactionsAndClearsRemovedOnes() {
        val targetId = "550e8400-e29b-41d4-a716-446655440000"
        val wireId = "0123456789abcdef0123456789abcdef"
        val target = ChatMessage(
            id = targetId,
            wireMsgId = wireId,
            isOutgoing = false,
            content = MessageContent.Text("Hello"),
            timestamp = 1L
        )
        val messages = listOf(
            target,
            // Peer A reacts 👍 then changes to ❤️ via wireMsgId
            reaction("r1", wireId, "👍", "fp-a", 2L),
            reaction("r2", wireId, "❤️", "fp-a", 3L),
            // Peer B reacts ❤️ then removes it ("")
            reaction("r3", wireId, "❤️", "fp-b", 4L),
            reaction("r4", wireId, "", "fp-b", 5L),
            // Unverified peer reaction must be ignored
            reaction("r5", wireId, "🔥", "fp-c", 6L, SignatureStatus.UNSIGNED),
            // Failed local reaction must be ignored
            ChatMessage("r6", true, MessageContent.Reaction(wireId, "😂"), timestamp = 7L, deliveryState = DeliveryState.FAILED),
            // Self reacts ❤️
            ChatMessage("r7", true, MessageContent.Reaction(wireId, "❤️"), timestamp = 8L)
        )

        val grouped = calculateMessageReactions(messages)[targetId]
        assertEquals(
            listOf(ReactionGroup("❤️", count = 2, reactedByMe = true)),
            grouped
        )
        assertEquals("❤️", localReactionEmoji(messages, target))

        // Removing self reaction leaves only Peer A's ❤️
        val afterRemoval = messages + ChatMessage("r8", true, MessageContent.Reaction(wireId, ""), timestamp = 9L)
        assertEquals(
            listOf(ReactionGroup("❤️", count = 1, reactedByMe = false)),
            calculateMessageReactions(afterRemoval)[targetId]
        )
        assertNull(localReactionEmoji(afterRemoval, target))
    }

    @Test
    fun wireReactionDecodePreservesTargetAndClearState() {
        val targetWireId = "fedcba9876543210fedcba9876543210"
        val addWire = WireFormat.parse(WireFormat.buildReaction(targetWireId, "🔥"))!!
        val addContent = MessagingService.decodeWireContent(addWire, ByteArray(0)) as MessageContent.Reaction
        assertEquals(targetWireId, addContent.targetMsgId)
        assertEquals("🔥", addContent.emoji)

        val clearWire = WireFormat.parse(WireFormat.buildReaction(targetWireId, ""))!!
        val clearContent = MessagingService.decodeWireContent(clearWire, ByteArray(0)) as MessageContent.Reaction
        assertEquals(targetWireId, clearContent.targetMsgId)
        assertEquals("", clearContent.emoji)
    }

    private fun reaction(
        id: String,
        targetMsgId: String,
        emoji: String,
        fingerprint: String,
        timestamp: Long,
        signatureStatus: SignatureStatus = SignatureStatus.VERIFIED
    ) = ChatMessage(
        id = id,
        isOutgoing = false,
        content = MessageContent.Reaction(targetMsgId, emoji),
        timestamp = timestamp,
        signatureStatus = signatureStatus,
        signerFingerprint = fingerprint
    )
}
