package com.ghostkey.app.crypto

import com.ghostkey.app.util.GhostKeyUtils
import org.json.JSONObject

/**
 * Snapshot of hashed replay-protection state persisted across app restarts.
 *
 * Keys are domain-separated SHA-256 hex digests — never raw nonces, message IDs, or Drop-IDs.
 * Values in [seenHashes] are expiry timestamps (`expiresAtMs`).
 */
data class PersistedReplayState(
    val seenHashes: Map<String, Long> = emptyMap(),
    val highestSeqByHash: Map<String, Long> = emptyMap()
)

interface ReplayPersistence {
    fun load(): PersistedReplayState
    fun save(state: PersistedReplayState)
    fun wipe()
}

object ReplayStateCodec {
    private const val FORMAT_VERSION = 1
    const val DEFAULT_MAX_SEEN_ENTRIES = 8_192
    const val DEFAULT_MAX_SEQ_ENTRIES = 2_048
    private const val MAX_SAFE_SEQ = WireFormat.MAX_SAFE_SEQ

    fun hashNonce(nonce: String): String =
        GhostKeyUtils.sha256Hex("gk-replay-nonce-v1:$nonce")

    fun hashMsgId(scope: String, msgId: String): String =
        GhostKeyUtils.sha256Hex("gk-replay-msg-v1:$scope::$msgId")

    fun hashSeqKey(scope: String, senderId: String): String =
        GhostKeyUtils.sha256Hex("gk-replay-seq-v1:$scope::$senderId")

    fun encode(
        state: PersistedReplayState,
        nowMs: Long,
        maxEntries: Int = DEFAULT_MAX_SEEN_ENTRIES,
        maxSeqEntries: Int = DEFAULT_MAX_SEQ_ENTRIES
    ): String {
        val activeSeen = state.seenHashes.entries
            .filter { (k, expiresAt) -> k.isNotBlank() && expiresAt > nowMs }
            .sortedByDescending { it.value }
            .take(maxEntries.coerceAtLeast(1))

        val seenObj = JSONObject()
        for ((hash, expiresAt) in activeSeen) {
            seenObj.put(hash, expiresAt)
        }

        val seqObj = JSONObject()
        var seqCount = 0
        for ((hash, seq) in state.highestSeqByHash) {
            if (seqCount >= maxSeqEntries) break
            if (hash.isNotBlank() && seq in 1L..MAX_SAFE_SEQ) {
                seqObj.put(hash, seq)
                seqCount++
            }
        }

        return JSONObject()
            .put("v", FORMAT_VERSION)
            .put("seen", seenObj)
            .put("seq", seqObj)
            .toString()
    }

    fun decode(jsonStr: String, nowMs: Long): PersistedReplayState {
        return runCatching {
            val root = JSONObject(jsonStr.trim())
            if (root.optInt("v", -1) != FORMAT_VERSION) return PersistedReplayState()

            val seenMap = LinkedHashMap<String, Long>()
            val seenObj = root.optJSONObject("seen")
            if (seenObj != null) {
                val keys = seenObj.keys()
                while (keys.hasNext()) {
                    val hash = keys.next()
                    val expiresAt = seenObj.optLong(hash, -1L)
                    if (hash.isNotBlank() && expiresAt > nowMs) {
                        seenMap[hash] = expiresAt
                    }
                }
            }

            val seqMap = LinkedHashMap<String, Long>()
            val seqObj = root.optJSONObject("seq")
            if (seqObj != null) {
                val keys = seqObj.keys()
                while (keys.hasNext()) {
                    val hash = keys.next()
                    val seq = seqObj.optLong(hash, -1L)
                    if (hash.isNotBlank() && seq in 1L..MAX_SAFE_SEQ) {
                        seqMap[hash] = seq
                    }
                }
            }

            PersistedReplayState(seenHashes = seenMap, highestSeqByHash = seqMap)
        }.getOrDefault(PersistedReplayState())
    }
}
