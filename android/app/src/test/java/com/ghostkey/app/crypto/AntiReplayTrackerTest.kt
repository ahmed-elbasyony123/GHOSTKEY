package com.ghostkey.app.crypto

import org.junit.Assert.*
import org.junit.Test

class AntiReplayTrackerTest {

    @Test
    fun record_rejectsDuplicateMsgIdAndAcceptsDelayedOutOfOrderUnseenMsgId() {
        val tracker = AntiReplayTracker(maxSeenIdsPerScope = 4096)

        val first = tracker.record("direct:alice", "alice", "msg-1", seq = 1L)
        assertTrue(first.accepted)
        assertFalse(first.isReplay)
        assertTrue(tracker.hasSeen("direct:alice", "msg-1"))
        assertFalse(tracker.hasSeen("direct:alice", "msg-unseen"))
        assertFalse(tracker.hasSeen("direct:bob", "msg-1"))
        assertEquals(0L, first.gapCount)
        assertFalse(first.isOutOfOrder)
        assertEquals(1L, first.highestSeq)

        val replay = tracker.record("direct:alice", "alice", "msg-1", seq = 1L)
        assertFalse(replay.accepted)
        assertTrue(replay.isReplay)

        val skipped = tracker.record("direct:alice", "alice", "msg-5", seq = 5L)
        assertTrue(skipped.accepted)
        assertEquals(3L, skipped.gapCount)
        assertFalse(skipped.isOutOfOrder)
        assertEquals(5L, skipped.highestSeq)
        assertEquals(3L, tracker.totalGaps("direct:alice", "alice"))

        // Delayed Tor message (seq=2) arriving out-of-order must still be accepted if msgId is unseen
        val delayed = tracker.record("direct:alice", "alice", "msg-2", seq = 2L)
        assertTrue(delayed.accepted)
        assertFalse(delayed.isReplay)
        assertTrue(delayed.isOutOfOrder)
        assertEquals(0L, delayed.gapCount)
        assertEquals(5L, delayed.highestSeq)
    }

    @Test
    fun record_enforcesBoundedLruAndIsolatesScopesAndClearResets() {
        val tracker = AntiReplayTracker(maxSeenIdsPerScope = 3)
        assertTrue(tracker.record("direct:alice", "alice", "m1", 1L).accepted)
        assertTrue(tracker.record("direct:alice", "alice", "m2", 2L).accepted)
        assertTrue(tracker.record("direct:alice", "alice", "m3", 3L).accepted)
        assertEquals(3, tracker.seenCount("direct:alice"))

        // Inserting m4 evicts m1 from bounded LRU
        assertTrue(tracker.record("direct:alice", "alice", "m4", 4L).accepted)
        assertEquals(3, tracker.seenCount("direct:alice"))
        assertFalse(tracker.record("direct:alice", "alice", "m4", 4L).accepted)
        assertTrue(tracker.record("direct:alice", "alice", "m1", 1L).accepted)

        // Independent scope/sender stays clean
        val bob = tracker.record("direct:bob", "bob", "m4", 1L)
        assertTrue(bob.accepted)
        assertEquals(0L, bob.gapCount)

        tracker.clear()
        assertEquals(0, tracker.seenCount("direct:alice"))
        assertNull(tracker.highestSeq("direct:alice", "alice"))
    }

    @Test
    fun record_saturatesTotalGapsWithoutLongOverflow() {
        val tracker = AntiReplayTracker(maxSeenIdsPerScope = 64)
        assertTrue(tracker.record("direct:alice", "alice", "m1", 1L).accepted)
        val jump = tracker.record("direct:alice", "alice", "m2", 9_007_199_254_740_991L)
        assertTrue(jump.accepted)
        assertEquals(9_007_199_254_740_989L, jump.gapCount)
        assertTrue(tracker.totalGaps("direct:alice", "alice") > 0L)
    }
}
