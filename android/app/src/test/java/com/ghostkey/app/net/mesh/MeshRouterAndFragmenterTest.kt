package com.ghostkey.app.net.mesh

import org.junit.Assert.*
import org.junit.Test

class MeshRouterAndFragmenterTest {

    @Test
    fun signedPacket_roundTripsAndRejectsTampering() {
        val kp = MeshPacket.generateEphemeralSigningKeyPair()
        val packet = MeshPacket(
            ttlHops = 5,
            packetId = ByteArray(8) { 1 },
            originTag = ByteArray(8) { 2 },
            recipientTag = MeshPacket.deriveTag("abc"),
            timestampMs = 1_700_000_000_000L,
            payload = "ciphertext".toByteArray()
        ).signedWith(kp.private, kp.public)

        val decoded = MeshPacket.decode(packet.encode())
        assertNotNull(decoded)
        assertTrue(decoded!!.verifySignature())

        // Signature must survive TTL decrement on hop
        val hopped = MeshPacket.decode(decoded.decrementedHop().encode())!!
        assertEquals(4, hopped.ttlHops)
        assertTrue(hopped.verifySignature())

        // Payload tampering invalidates signature
        val tampered = hopped.copy(payload = "tampered!".toByteArray())
        assertFalse(tampered.verifySignature())
    }

    @Test
    fun router_resistsDedupeCachePoisoningAndEnforcesReplayWindow() {
        val senderRouter = MeshRouter()
        val receiverRouter = MeshRouter()
        val now = 1_700_000_000_000L
        val senderDrop = "fedcba9876543210fedcba9876543210fedcba9876543210fedcba9876543210"
        val targetDrop = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        val sharedSecret = ByteArray(32) { (it + 7).toByte() }
        senderRouter.updatePeerSecrets(mapOf(targetDrop to sharedSecret))
        receiverRouter.updatePeerSecrets(mapOf(senderDrop to sharedSecret))

        val valid = senderRouter.createOutgoingPacket(
            recipientDropId = targetDrop,
            payloadBytes = "encrypted-envelope".toByteArray(),
            ttlHops = 4,
            nowMs = now
        )
        val valid2 = senderRouter.createOutgoingPacket(
            recipientDropId = targetDrop,
            payloadBytes = "encrypted-envelope-2".toByteArray(),
            ttlHops = 4,
            nowMs = now
        )
        // Rotating pairwise tags must NOT match static SHA-256(dropId) and must differ per packet
        assertFalse(valid.recipientTag.contentEquals(MeshPacket.deriveTag(targetDrop)))
        assertFalse(valid.recipientTag.contentEquals(valid2.recipientTag))

        // Attacker injects forged packet carrying same packetId but bad signature
        val poisoned = valid.copy(signature = ByteArray(64) { 0x55 }).encode()
        val poisonDecision = receiverRouter.onIncomingBytes(poisoned, myDropId = targetDrop, nowMs = now)
        assertFalse(poisonDecision.deliverLocally)
        assertNull(poisonDecision.relayPacket)

        // Authentic packet with the same packetId MUST still be accepted
        val authenticDecision = receiverRouter.onIncomingBytes(valid.encode(), myDropId = targetDrop, nowMs = now)
        assertTrue(authenticDecision.deliverLocally)

        // Replay of the same authentic packet is dropped
        val replayDecision = receiverRouter.onIncomingBytes(valid.encode(), myDropId = targetDrop, nowMs = now)
        assertFalse(replayDecision.deliverLocally)

        // Packet outside 5-minute replay window is rejected
        val stale = senderRouter.createOutgoingPacket(targetDrop, "stale".toByteArray(), nowMs = now - 600_000L)
        val staleDecision = receiverRouter.onIncomingBytes(stale.encode(), myDropId = targetDrop, nowMs = now)
        assertFalse(staleDecision.deliverLocally)

        // clear() rotates sessionOriginTag
        val beforeClearTag = senderRouter.currentOriginTag
        senderRouter.clear()
        val afterClearTag = senderRouter.currentOriginTag
        assertFalse(beforeClearTag.contentEquals(afterClearTag))
    }

    @Test
    fun fragmenter_reassemblesOutOfOrderAndRejectsOverwriteAttack() {
        val fragmenter = BleFragmenter(chunkDataSize = 10, maxGlobalBufferedBytes = 1024L)
        val payload = ByteArray(35) { it.toByte() }
        val chunks = fragmenter.fragment(payload)
        assertEquals(4, chunks.size)

        // Out-of-order first and last chunks
        assertNull(fragmenter.onChunkReceived(chunks[2]))
        assertNull(fragmenter.onChunkReceived(chunks[0]))

        // Attacker tries to overwrite already-held chunk 0 with corrupted byte
        val forgedChunk0 = chunks[0].copyOf().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }
        assertNull(fragmenter.onChunkReceived(forgedChunk0))

        assertNull(fragmenter.onChunkReceived(chunks[3]))
        val reassembled = fragmenter.onChunkReceived(chunks[1])
        assertNotNull(reassembled)
        assertArrayEquals(payload, reassembled)
    }

    @Test
    fun fragmenter_enforcesMaxPacketSizeAndGlobalMemoryBudget() {
        val fragmenter = BleFragmenter(
            chunkDataSize = 10,
            maxFragmentsPerId = 4,
            maxSetBytes = 64,
            maxGlobalBufferedBytes = 25L
        )
        assertEquals(40, fragmenter.maxPacketBytes)
        assertTrue(fragmenter.canFragment(40))
        assertFalse(fragmenter.canFragment(41))
        assertFalse(fragmenter.canFragment(0))

        // First partial transfer consumes 20 bytes of the 25-byte global budget
        val chunksA = fragmenter.fragment(ByteArray(30) { 1 })
        assertNull(fragmenter.onChunkReceived(chunksA[0]))
        assertNull(fragmenter.onChunkReceived(chunksA[1]))

        // Second transfer pushing total buffered bytes over 25 is rejected cleanly
        val chunksB = fragmenter.fragment(ByteArray(30) { 2 })
        assertNull(fragmenter.onChunkReceived(chunksB[0]))
    }

    @Test
    fun fragmenter_isolatesPerPeerActiveSetsSoOnePeerCannotExhaustGlobalSlots() {
        val fragmenter = BleFragmenter(
            chunkDataSize = 10,
            maxActiveSets = 4,
            maxActiveSetsPerPeer = 2,
            maxFragmentsPerId = 4,
            maxSetBytes = 64,
            maxPeerBufferedBytes = 64L,
            maxGlobalBufferedBytes = 1024L
        )
        // Attacker starts 3 incomplete transfers; 3rd is blocked by per-peer cap of 2
        val atk1 = fragmenter.fragment(ByteArray(30) { 1 })
        val atk2 = fragmenter.fragment(ByteArray(30) { 2 })
        val atk3 = fragmenter.fragment(ByteArray(30) { 3 })
        assertNull(fragmenter.onChunkReceived(atk1[0], sourceKey = "AA:BB:CC:00:00:01"))
        assertNull(fragmenter.onChunkReceived(atk2[0], sourceKey = "AA:BB:CC:00:00:01"))
        assertNull(fragmenter.onChunkReceived(atk3[0], sourceKey = "AA:BB:CC:00:00:01"))

        // Honest peer still gets its own slots and completes reassembly cleanly
        val honest = fragmenter.fragment(ByteArray(20) { 9 })
        assertNull(fragmenter.onChunkReceived(honest[0], sourceKey = "11:22:33:00:00:02"))
        val done = fragmenter.onChunkReceived(honest[1], sourceKey = "11:22:33:00:00:02")
        assertNotNull(done)
        assertArrayEquals(ByteArray(20) { 9 }, done)
    }
}
