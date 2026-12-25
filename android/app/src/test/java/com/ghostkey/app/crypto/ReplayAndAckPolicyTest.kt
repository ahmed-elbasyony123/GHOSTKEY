package com.ghostkey.app.crypto

import com.ghostkey.app.data.MessagingService
import org.bouncycastle.openpgp.PGPException
import org.junit.Assert.*
import org.junit.Test
import java.io.EOFException
import java.security.GeneralSecurityException

class ReplayAndAckPolicyTest {

    @Test
    fun replayStateCodec_persistsHashedEntriesPrunesExpiredAndCapsSize() {
        val now = 1_000_000L
        val nonceHash = ReplayStateCodec.hashNonce("n-1")
        val msgHash = ReplayStateCodec.hashMsgId("direct:alice", "msg-1")
        val seqKey = ReplayStateCodec.hashSeqKey("direct:alice", "alice")
        val expiredHash = ReplayStateCodec.hashNonce("expired")

        // Ensure raw values are never present in encoded JSON
        val state = PersistedReplayState(
            seenHashes = mapOf(
                nonceHash to now + 60_000L,
                msgHash to now + 120_000L,
                expiredHash to now - 1L
            ),
            highestSeqByHash = mapOf(seqKey to 42L)
        )
        val encoded = ReplayStateCodec.encode(state, nowMs = now, maxEntries = 2)
        assertFalse(encoded.contains("n-1"))
        assertFalse(encoded.contains("msg-1"))
        assertFalse(encoded.contains("alice"))

        val decoded = ReplayStateCodec.decode(encoded, nowMs = now)
        assertEquals(2, decoded.seenHashes.size)
        assertTrue(decoded.seenHashes.containsKey(nonceHash))
        assertTrue(decoded.seenHashes.containsKey(msgHash))
        assertFalse(decoded.seenHashes.containsKey(expiredHash))
        assertEquals(42L, decoded.highestSeqByHash[seqKey])

        // After expiry, entries drop automatically
        val afterExpiry = ReplayStateCodec.decode(encoded, nowMs = now + 200_000L)
        assertTrue(afterExpiry.seenHashes.isEmpty())
    }

    @Test
    fun isPermanentDecryptFailure_distinguishesPermanentFromTransientErrors() {
        assertTrue(MessagingService.isPermanentDecryptFailure(PGPException("bad packet")))
        assertTrue(MessagingService.isPermanentDecryptFailure(GeneralSecurityException("bad key")))
        assertTrue(MessagingService.isPermanentDecryptFailure(IllegalArgumentException("missing SEIPD")))
        assertTrue(MessagingService.isPermanentDecryptFailure(EOFException("truncated")))

        assertFalse(MessagingService.isPermanentDecryptFailure(IllegalStateException("transient state")))
        assertFalse(MessagingService.isPermanentDecryptFailure(RuntimeException("temporary bug")))
    }
}
