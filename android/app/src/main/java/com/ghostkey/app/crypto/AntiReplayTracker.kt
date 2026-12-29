package com.ghostkey.app.crypto

import java.util.LinkedHashMap

data class ReplayCheckResult(
    val accepted: Boolean,
    val isReplay: Boolean,
    val gapCount: Long,
    val isOutOfOrder: Boolean,
    val highestSeq: Long?
)

/**
 * Client-side anti-replay and monotonic sequence-gap tracker for Wire Protocol v2.
 *
 * - Maintains a bounded LRU set of seen `msgId` values per scope (default 4096 entries) so
 *   replayed envelopes are rejected.
 * - Tracks the highest seen monotonic `seq` per sender within each scope to detect relay drop
 *   or reorder anomalies (`gapCount > 0` / `isOutOfOrder`) without dropping delayed Tor
 *   deliveries whose `msgId` has not yet been seen.
 */
class AntiReplayTracker(
    private val maxSeenIdsPerScope: Int = 4096,
    private val maxScopes: Int = 512,
    private val maxSenders: Int = 2048
) {
    private data class SeqState(
        var highestSeq: Long,
        var totalGaps: Long = 0L
    )

    private val lock = Any()

    private val seenByScope = object : LinkedHashMap<String, LinkedHashMap<String, Boolean>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LinkedHashMap<String, Boolean>>?): Boolean =
            size > maxScopes
    }

    private val seqBySender = object : LinkedHashMap<String, SeqState>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SeqState>?): Boolean =
            size > maxSenders
    }

    private fun newScopeLru(): LinkedHashMap<String, Boolean> =
        object : LinkedHashMap<String, Boolean>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean =
                size > maxSeenIdsPerScope
        }

    fun record(scope: String, senderId: String?, msgId: String?, seq: Long? = null): ReplayCheckResult =
        synchronized(lock) {
            val normScope = scope.ifBlank { "global" }
            val normSender = senderId?.ifBlank { null } ?: normScope
            val cleanId = msgId?.trim()?.ifBlank { null }

            if (cleanId != null) {
                val scopeLru = seenByScope.getOrPut(normScope) { newScopeLru() }
                if (scopeLru.containsKey(cleanId)) {
                    scopeLru[cleanId] = true
                    return@synchronized ReplayCheckResult(
                        accepted = false,
                        isReplay = true,
                        gapCount = 0L,
                        isOutOfOrder = false,
                        highestSeq = seqBySender["$normScope::$normSender"]?.highestSeq
                    )
                }
                scopeLru[cleanId] = true
            }

            if (seq != null && seq > 0L) {
                val senderKey = "$normScope::$normSender"
                val existing = seqBySender[senderKey]
                if (existing == null) {
                    seqBySender[senderKey] = SeqState(highestSeq = seq, totalGaps = 0L)
                    return@synchronized ReplayCheckResult(
                        accepted = true,
                        isReplay = false,
                        gapCount = 0L,
                        isOutOfOrder = false,
                        highestSeq = seq
                    )
                }
                if (seq > existing.highestSeq) {
                    val gap = (seq - existing.highestSeq - 1L).coerceAtLeast(0L)
                    existing.highestSeq = seq
                    val sum = existing.totalGaps + gap
                    existing.totalGaps = if (sum < existing.totalGaps) Long.MAX_VALUE else sum
                    return@synchronized ReplayCheckResult(
                        accepted = true,
                        isReplay = false,
                        gapCount = gap,
                        isOutOfOrder = false,
                        highestSeq = existing.highestSeq
                    )
                }
                return@synchronized ReplayCheckResult(
                    accepted = true,
                    isReplay = false,
                    gapCount = 0L,
                    isOutOfOrder = true,
                    highestSeq = existing.highestSeq
                )
            }

            ReplayCheckResult(
                accepted = true,
                isReplay = false,
                gapCount = 0L,
                isOutOfOrder = false,
                highestSeq = seqBySender["$normScope::$normSender"]?.highestSeq
            )
        }

    fun hasSeen(scope: String, msgId: String?): Boolean = synchronized(lock) {
        val cleanId = msgId?.trim()?.ifBlank { null } ?: return@synchronized false
        val normScope = scope.ifBlank { "global" }
        seenByScope[normScope]?.containsKey(cleanId) == true
    }

    fun seenCount(scope: String): Int = synchronized(lock) {
        seenByScope[scope.ifBlank { "global" }]?.size ?: 0
    }

    fun highestSeq(scope: String, senderId: String? = null): Long? = synchronized(lock) {
        val normScope = scope.ifBlank { "global" }
        val normSender = senderId?.ifBlank { null } ?: normScope
        seqBySender["$normScope::$normSender"]?.highestSeq
    }

    fun totalGaps(scope: String, senderId: String? = null): Long = synchronized(lock) {
        val normScope = scope.ifBlank { "global" }
        val normSender = senderId?.ifBlank { null } ?: normScope
        seqBySender["$normScope::$normSender"]?.totalGaps ?: 0L
    }

    fun clear() = synchronized(lock) {
        seenByScope.clear()
        seqBySender.clear()
    }
}
