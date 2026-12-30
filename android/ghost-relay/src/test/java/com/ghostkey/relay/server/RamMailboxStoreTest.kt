package com.ghostkey.relay.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class RamMailboxStoreTest {

    private fun tokenHex(fillChar: Char): String = fillChar.toString().repeat(64)

    private fun sha256Hex(input: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    @Test
    fun deriveDropId_matchesNodeAndAppSha256Contract() {
        val store = RamMailboxStore()
        val token = "a".repeat(64)
        val expected = sha256Hex("drop:$token")

        assertEquals(expected, store.deriveDropId(token))
        assertEquals(expected, store.deriveDropId(token.uppercase()))
        assertNull(store.deriveDropId("not-a-64-char-hex-token"))
        assertNull(store.deriveDropId(null))
    }

    @Test
    fun authenticate_constantTimeAndLockoutAfter15Failures() {
        var now = 1_000_000L
        val store = RamMailboxStore(clock = { now })
        val token = tokenHex('b')
        val wrongToken = tokenHex('c')
        val dropId = store.deriveDropId(token)!!

        // 15 failed attempts return Unauthorized and engage 60s lockout on the 15th
        repeat(15) {
            assertEquals(AuthResult.Unauthorized, store.authenticate(dropId, wrongToken, now))
        }
        // 16th failed attempt within 60s is rate-limited
        assertEquals(AuthResult.RateLimited, store.authenticate(dropId, wrongToken, now + 10_000L))

        // Valid token succeeds immediately and clears failure history
        val ok = store.authenticate(dropId, token, now + 10_000L)
        assertTrue(ok is AuthResult.Success)
        assertEquals(AuthResult.Unauthorized, store.authenticate(dropId, wrongToken, now + 11_000L))
    }

    @Test
    fun enqueueReadInboxAndAck_updatesRamAccountingAndPagination() {
        var now = 2_000_000L
        val config = RelayConfig(
            maxTotalBytes = 10_000L,
            inboxResponseBytes = 25L,
            minTtlSeconds = 60,
            maxTtlSeconds = 86_400
        )
        val store = RamMailboxStore(config = config, clock = { now })
        val token = tokenHex('d')
        val dropId = store.deriveDropId(token)!!

        val enq1 = store.enqueueMessage(dropId, "01234567890123456789", ttlSeconds = 10.0, nowMs = now)
        assertTrue(enq1 is EnqueueResult.Success)
        val msg1 = (enq1 as EnqueueResult.Success).message
        // TTL clamped to minimum 60s (60_000 ms)
        assertEquals(60_000L, msg1.ttl)

        val enq2 = store.enqueueMessage(dropId, "abcdefghij0123456789", ttlSeconds = 999_999.0, nowMs = now)
        assertTrue(enq2 is EnqueueResult.Success)
        val msg2 = (enq2 as EnqueueResult.Success).message
        // TTL clamped to maximum 86_400s
        assertEquals(86_400_000L, msg2.ttl)

        assertEquals(40L, store.telemetrySnapshot(0, now).totalRamBytes)
        assertEquals(2, store.telemetrySnapshot(0, now).queuedMessages)

        // Inbox response budget is 25 bytes -> returns first message and sets more = true
        val page1 = store.readInbox(dropId, token, now) as InboxResult.Success
        assertEquals(1, page1.messages.size)
        assertEquals(msg1.id, page1.messages[0].id)
        assertTrue(page1.more)

        // ACK first message -> frees 20 bytes
        val ack = store.ackMessages(dropId, token, setOf(msg1.id), now) as AckResult.Success
        assertEquals(1, ack.removed)
        assertEquals(20L, store.telemetrySnapshot(0, now).totalRamBytes)

        // Second inbox read now returns second message with more = false
        val page2 = store.readInbox(dropId, token, now) as InboxResult.Success
        assertEquals(1, page2.messages.size)
        assertEquals(msg2.id, page2.messages[0].id)
        assertFalse(page2.more)

        // Advance time past max TTL -> GC purges expired message
        now += 86_400_001L
        store.runGc(emptySet(), now)
        assertEquals(0, store.telemetrySnapshot(0, now).queuedMessages)
        assertEquals(0L, store.telemetrySnapshot(0, now).totalRamBytes)
    }

    @Test
    fun unclaimedSpamIsolation_reserves35PercentForClaimedMailboxes() {
        val now = 3_000_000L
        val config = RelayConfig(
            maxTotalBytes = 100L,
            maxUnclaimedBytesRatio = 0.65,
            maxBodyBytes = 100
        )
        val store = RamMailboxStore(config = config, clock = { now })

        val claimedToken = tokenHex('1')
        val claimedDrop = store.deriveDropId(claimedToken)!!
        assertTrue(store.authenticate(claimedDrop, claimedToken, now) is AuthResult.Success)

        val unclaimedDrop = tokenHex('2')
        // 60 bytes fits within 65-byte unclaimed ceiling
        assertTrue(store.enqueueMessage(unclaimedDrop, "x".repeat(60), nowMs = now) is EnqueueResult.Success)
        // Next 10 bytes exceeds 65-byte unclaimed ceiling -> 503
        val rejected = store.enqueueMessage(unclaimedDrop, "y".repeat(10), nowMs = now)
        assertTrue(rejected is EnqueueResult.Error)
        assertEquals(503, (rejected as EnqueueResult.Error).statusCode)

        // Claimed mailbox can still use the reserved 35% headroom (30 bytes -> total 90/100)
        assertTrue(store.enqueueMessage(claimedDrop, "z".repeat(30), nowMs = now) is EnqueueResult.Success)
        // Global ceiling still enforced (20 bytes -> 110 > 100 -> 503)
        val overGlobal = store.enqueueMessage(claimedDrop, "w".repeat(20), nowMs = now)
        assertTrue(overGlobal is EnqueueResult.Error)
        assertEquals(503, (overGlobal as EnqueueResult.Error).statusCode)
    }

    @Test
    fun perDropRateLimitAndQueueCap_enforced() {
        val now = 4_000_000L
        val config = RelayConfig(
            maxMessagesPerMinute = 3,
            maxQueuePerDrop = 2
        )
        val store = RamMailboxStore(config = config, clock = { now })
        val drop = tokenHex('e')

        assertTrue(store.enqueueMessage(drop, "m1", nowMs = now) is EnqueueResult.Success)
        assertTrue(store.enqueueMessage(drop, "m2", nowMs = now) is EnqueueResult.Success)

        // 3rd message hits queue cap of 2
        val full = store.enqueueMessage(drop, "m3", nowMs = now) as EnqueueResult.Error
        assertEquals(429, full.statusCode)
        assertEquals("Mailbox full", full.error)

        // Rate limit check on a fresh store with higher queue cap
        val rateStore = RamMailboxStore(
            config = RelayConfig(maxMessagesPerMinute = 2, maxQueuePerDrop = 10),
            clock = { now }
        )
        assertTrue(rateStore.enqueueMessage(drop, "r1", nowMs = now) is EnqueueResult.Success)
        assertTrue(rateStore.enqueueMessage(drop, "r2", nowMs = now) is EnqueueResult.Success)
        val limited = rateStore.enqueueMessage(drop, "r3", nowMs = now) as EnqueueResult.Error
        assertEquals(429, limited.statusCode)
        assertNotNull(limited.headers["Retry-After"])
    }

    @Test
    fun rendezvous_atomicBurnAfterReadingAndConflictCheck() {
        var now = 5_000_000L
        val store = RamMailboxStore(
            config = RelayConfig(maxRendezvousBytes = 64),
            clock = { now }
        )
        val slotId = tokenHex('f')

        // Oversized blob rejected with 413
        val tooBig = store.createRendezvous(slotId, "a".repeat(65), 120.0, now) as RendezvousCreateResult.Error
        assertEquals(413, tooBig.statusCode)

        val created = store.createRendezvous(slotId, "sealed-handshake-payload", 120.0, now)
        assertTrue(created is RendezvousCreateResult.Success)
        assertEquals(1, store.telemetrySnapshot(0, now).rendezvousSlots)

        // Duplicate unexpired slot rejected with 409
        val dup = store.createRendezvous(slotId, "other", 120.0, now) as RendezvousCreateResult.Error
        assertEquals(409, dup.statusCode)

        // First claim succeeds and atomically deletes slot
        val claimed = store.claimRendezvous(slotId, now)
        assertNotNull(claimed)
        assertEquals("sealed-handshake-payload", claimed!!.sealedBlob)
        assertEquals(0, store.telemetrySnapshot(0, now).rendezvousSlots)

        // Second claim returns null (burn-after-reading)
        assertNull(store.claimRendezvous(slotId, now))

        // Rendezvous bytes count toward maxTotalBytes and free cleanly after claim/expiry
        val capStore = RamMailboxStore(
            config = RelayConfig(maxTotalBytes = 50L, maxRendezvousBytes = 40),
            clock = { now }
        )
        assertTrue(capStore.createRendezvous(tokenHex('1'), "a".repeat(30), 60.0, now) is RendezvousCreateResult.Success)
        assertEquals(30L, capStore.telemetrySnapshot(0, now).totalRamBytes)
        val overRam = capStore.createRendezvous(tokenHex('2'), "b".repeat(25), 60.0, now) as RendezvousCreateResult.Error
        assertEquals(503, overRam.statusCode)
        assertNotNull(capStore.claimRendezvous(tokenHex('1'), now))
        assertEquals(0L, capStore.telemetrySnapshot(0, now).totalRamBytes)
    }

    @Test
    fun trimUnclaimedMemoryAndWipeAll_preservesClaimedOnTrimAndZerosAllOnWipe() {
        val now = 6_000_000L
        val store = RamMailboxStore(clock = { now })

        val claimedToken = tokenHex('4')
        val claimedDrop = store.deriveDropId(claimedToken)!!
        assertTrue(store.authenticate(claimedDrop, claimedToken, now) is AuthResult.Success)
        assertTrue(store.enqueueMessage(claimedDrop, "claimed-msg", nowMs = now) is EnqueueResult.Success)

        val unclaimedDrop = tokenHex('5')
        assertTrue(store.enqueueMessage(unclaimedDrop, "unclaimed-msg", nowMs = now) is EnqueueResult.Success)

        val evicted = store.trimUnclaimedMemory(emptySet(), now)
        assertEquals(1, evicted)

        val snapAfterTrim = store.telemetrySnapshot(activeWsSockets = 2, nowMs = now + 5_000L)
        assertEquals(1, snapAfterTrim.queuedMessages)
        assertEquals(1, snapAfterTrim.activeDrops)
        assertEquals(0, snapAfterTrim.unclaimedDrops)
        assertEquals(2, snapAfterTrim.activeWsSockets)
        assertEquals(5_000L, snapAfterTrim.uptimeMs)

        store.wipeAll()
        val snapAfterWipe = store.telemetrySnapshot(activeWsSockets = 0, nowMs = now + 6_000L)
        assertEquals(0, snapAfterWipe.queuedMessages)
        assertEquals(0L, snapAfterWipe.totalRamBytes)
        assertEquals(0, snapAfterWipe.activeDrops)
        assertEquals(0, snapAfterWipe.rendezvousSlots)
    }

    @Test
    fun floodProtection_enforcesByteCapUnclaimedCapHourlyCapGlobalCapAndSendToken() {
        val now = 7_000_000L
        val config = RelayConfig(
            maxQueuePerDrop = 10,
            maxQueueUnclaimedDrop = 2,
            maxBytesPerDrop = 100L,
            maxBytesPerMinute = 100L,
            maxMessagesPerMinute = 20,
            maxMessagesPerHour = 4,
            maxSendsPerMinute = 20
        )
        val store = RamMailboxStore(config = config, clock = { now })

        val unclaimed = tokenHex('7')
        assertTrue(store.enqueueMessage(unclaimed, "u1", nowMs = now) is EnqueueResult.Success)
        assertTrue(store.enqueueMessage(unclaimed, "u2", nowMs = now) is EnqueueResult.Success)
        val unclaimedFull = store.enqueueMessage(unclaimed, "u3", nowMs = now) as EnqueueResult.Error
        assertEquals(429, unclaimedFull.statusCode)

        val tok = tokenHex('8')
        val drop = store.deriveDropId(tok)!!
        assertTrue(store.authenticate(drop, tok, now) is AuthResult.Success)
        val sendToken = "contact-secret-token"
        val sendTokenHash = sha256Hex(sendToken)
        assertFalse(store.setSendTokenHash(drop, "invalid"))
        assertTrue(store.setSendTokenHash(drop, sendTokenHash))

        val missing = store.enqueueMessage(drop, "m1", nowMs = now) as EnqueueResult.Error
        assertEquals(403, missing.statusCode)
        val wrong = store.enqueueMessage(drop, "m1", nowMs = now, sendToken = "wrong") as EnqueueResult.Error
        assertEquals(403, wrong.statusCode)
        assertTrue(store.enqueueMessage(drop, "a".repeat(60), nowMs = now, sendToken = sendToken) is EnqueueResult.Success)
        val byteFull = store.enqueueMessage(drop, "b".repeat(50), nowMs = now, sendToken = sendToken) as EnqueueResult.Error
        assertEquals(429, byteFull.statusCode)

        // Clear sendTokenHash and verify hourly cap
        assertTrue(store.setSendTokenHash(drop, null))
        assertTrue(store.enqueueMessage(drop, "c", nowMs = now) is EnqueueResult.Success)
        assertTrue(store.enqueueMessage(drop, "d", nowMs = now) is EnqueueResult.Success)
        assertTrue(store.enqueueMessage(drop, "e", nowMs = now) is EnqueueResult.Success)
        val hourly = store.enqueueMessage(drop, "f", nowMs = now) as EnqueueResult.Error
        assertEquals(429, hourly.statusCode)

        // Global send cap split: unclaimed exhaustion must not starve claimed mailboxes
        val globalStore = RamMailboxStore(
            config = RelayConfig(maxSendsPerMinute = 50, maxUnclaimedSendsPerMinute = 2),
            clock = { now }
        )
        val claimedTok = tokenHex('f')
        val claimedDrop = globalStore.deriveDropId(claimedTok)!!
        assertTrue(globalStore.authenticate(claimedDrop, claimedTok, now) is AuthResult.Success)
        assertTrue(globalStore.enqueueMessage(tokenHex('a'), "1", nowMs = now) is EnqueueResult.Success)
        assertTrue(globalStore.enqueueMessage(tokenHex('b'), "2", nowMs = now) is EnqueueResult.Success)
        val unclaimedLimited = globalStore.enqueueMessage(tokenHex('c'), "3", nowMs = now) as EnqueueResult.Error
        assertEquals(429, unclaimedLimited.statusCode)
        assertTrue(globalStore.enqueueMessage(claimedDrop, "claimed-ok", nowMs = now) is EnqueueResult.Success)

        // Invalid sendToken charges unclaimed quota instead of claimed quota
        assertTrue(globalStore.setSendTokenHash(claimedDrop, sha256Hex("good-tok")))
        val badTokLimited = globalStore.enqueueMessage(claimedDrop, "bad", nowMs = now, sendToken = "wrong") as EnqueueResult.Error
        assertEquals(429, badTokLimited.statusCode)
        assertTrue(globalStore.enqueueMessage(claimedDrop, "good", nowMs = now, sendToken = "good-tok") is EnqueueResult.Success)

        // N1 regression: 10 attacker-claimed drops sending 300 messages (> default maxSendsPerMinute=240)
        // must NOT starve an honest victim's claimed drop
        val isolatedStore = RamMailboxStore(
            config = RelayConfig(maxSendsPerMinute = 240, maxUnclaimedSendsPerMinute = 60, maxMessagesPerMinute = 30),
            clock = { now }
        )
        val victimTok = tokenHex('9')
        val victimDrop = isolatedStore.deriveDropId(victimTok)!!
        assertTrue(isolatedStore.authenticate(victimDrop, victimTok, now) is AuthResult.Success)
        for (i in 0 until 10) {
            val atkTok = (i + 1).toString(16).padStart(64, '0')
            val atkDrop = isolatedStore.deriveDropId(atkTok)!!
            assertTrue(isolatedStore.authenticate(atkDrop, atkTok, now) is AuthResult.Success)
            repeat(30) { j ->
                assertTrue(isolatedStore.enqueueMessage(atkDrop, "atk-$i-$j", nowMs = now) is EnqueueResult.Success)
            }
        }
        assertTrue(isolatedStore.enqueueMessage(victimDrop, "honest-msg", nowMs = now) is EnqueueResult.Success)
    }
}
