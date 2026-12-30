package com.ghostkey.relay.server

import java.security.MessageDigest
import java.util.Arrays
import java.util.Locale
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Aggregate operational telemetry only.
 *
 * Strictly contains ZERO message contents, ZERO dropIds, ZERO readTokens, and ZERO slotIds.
 */
data class RelayTelemetrySnapshot(
    val queuedMessages: Int,
    val totalRamBytes: Long,
    val maxRamBytes: Long,
    val activeDrops: Int,
    val unclaimedDrops: Int,
    val rendezvousSlots: Int,
    val activeWsSockets: Int,
    val uptimeMs: Long,
    val buildSha256: String
)

data class WireMessage(
    val id: String,
    val ciphertext: String,
    val createdAt: Long,
    val ttl: Long
)

sealed class AuthResult {
    data class Success(val dropId: String) : AuthResult()
    data object Unauthorized : AuthResult()
    data object RateLimited : AuthResult()
    data object Capacity : AuthResult()
}

sealed class EnqueueResult {
    data class Success(val message: WireMessage) : EnqueueResult()
    data class Error(
        val statusCode: Int,
        val error: String,
        val headers: Map<String, String> = emptyMap()
    ) : EnqueueResult()
}

sealed class InboxResult {
    data class Success(
        val dropId: String,
        val messages: List<WireMessage>,
        val more: Boolean
    ) : InboxResult()

    data class Failure(val authFailure: AuthResult) : InboxResult()
}

sealed class AckResult {
    data class Success(val removed: Int) : AckResult()
    data class Failure(val authFailure: AuthResult) : AckResult()
}

sealed class RendezvousCreateResult {
    data class Success(
        val slotId: String,
        val expiresAt: Long,
        val ttlSeconds: Int
    ) : RendezvousCreateResult()

    data class Error(
        val statusCode: Int,
        val error: String,
        val headers: Map<String, String> = emptyMap()
    ) : RendezvousCreateResult()
}

data class RendezvousClaimResult(
    val sealedBlob: String,
    val createdAt: Long
)

/**
 * Thread-safe, 100% RAM-only Wire Protocol v2 blind dead-drop store.
 *
 * - Payloads are stored as UTF-8 `ByteArray`s (avoiding JVM UTF-16 2x memory expansion) and
 *   overwritten with zeros on ACK, TTL expiry, memory pressure trim, rendezvous claim, and wipe.
 * - Mailbox authentication uses constant-time `SHA-256("drop:" + readToken)` comparison matching
 *   `server/lib/mailboxStore.js` and `:app`'s `CryptoManager` identically.
 */
class RamMailboxStore(
    val config: RelayConfig = RelayConfig(),
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private class StoredMessage(
        val id: String,
        val ciphertextUtf8: ByteArray,
        val createdAt: Long,
        val ttlMs: Long
    ) {
        val byteSize: Int get() = ciphertextUtf8.size

        fun isExpired(nowMs: Long): Boolean = (nowMs - createdAt) >= ttlMs

        fun wipe() {
            Arrays.fill(ciphertextUtf8, 0.toByte())
        }

        fun toWire(): WireMessage = WireMessage(
            id = id,
            ciphertext = String(ciphertextUtf8, Charsets.UTF_8),
            createdAt = createdAt,
            ttl = ttlMs
        )
    }

    private class DropBucket(
        var claimed: Boolean,
        var lastActive: Long,
        var winStart: Long,
        var winCount: Int = 0,
        var winBytes: Long = 0L,
        var hourWinStart: Long = winStart,
        var hourWinCount: Int = 0,
        var queuedBytes: Long = 0L,
        var sendTokenHash: String? = null,
        val queue: MutableList<StoredMessage> = ArrayList()
    )

    private class AuthFailureRecord(
        var count: Int = 0,
        var winStart: Long,
        var lockedUntil: Long = 0L
    )

    private class RendezvousSlot(
        val sealedBlobUtf8: ByteArray,
        val createdAt: Long,
        val expiresAt: Long
    ) {
        fun wipe() {
            Arrays.fill(sealedBlobUtf8, 0.toByte())
        }
    }

    private class RateWindow(
        var startMs: Long,
        var count: Int = 0
    )

    private val lock = Any()
    private val startedAtMs: Long = clock()
    private val drops = HashMap<String, DropBucket>()
    private val rendezvous = HashMap<String, RendezvousSlot>()
    private val authFailures = LinkedHashMap<String, AuthFailureRecord>()
    private val registerWindow = RateWindow(startMs = startedAtMs)
    private val rendezvousWindow = RateWindow(startMs = startedAtMs)
    private val claimedSendWindow = RateWindow(startMs = startedAtMs)
    private val unclaimedSendWindow = RateWindow(startMs = startedAtMs)

    private var totalBytes: Long = 0L
    private var rendezvousBytes: Long = 0L
    private var unclaimedBytes: Long = 0L
    private var unclaimedCount: Int = 0
    private var queuedMessageCount: Int = 0

    fun normId(value: String?): String? {
        if (value == null || !ID_REGEX.matches(value)) return null
        return value.lowercase(Locale.US)
    }

    fun deriveDropId(readToken: String?): String? {
        val token = normId(readToken) ?: return null
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(("drop:$token").toByteArray(Charsets.UTF_8))
        return toLowerHex(digest)
    }

    fun parseTtlSeconds(value: Double?): Int {
        if (value != null && value.isFinite() && value > 0.0) {
            val floored = floor(value).toLong()
            return floored.coerceIn(
                config.minTtlSeconds.toLong(),
                config.maxTtlSeconds.toLong()
            ).toInt()
        }
        return config.defaultTtlSeconds
    }

    fun parseRendezvousTtlSeconds(value: Double?): Int {
        if (value != null && value.isFinite() && value > 0.0) {
            val floored = floor(value).toLong()
            return floored.coerceIn(
                config.rendezvousMinTtlSeconds.toLong(),
                config.rendezvousMaxTtlSeconds.toLong()
            ).toInt()
        }
        return config.rendezvousDefaultTtlSeconds
    }

    fun parseMessageIds(rawIds: List<Any?>?): Set<String>? {
        if (rawIds == null || rawIds.size > config.maxAckIds) return null
        val ids = HashSet<String>(rawIds.size)
        for (item in rawIds) {
            if (item !is String || item.isEmpty() || item.length > MAX_MESSAGE_ID_LENGTH) {
                return null
            }
            ids.add(item)
        }
        return ids
    }

    /** Returns `0` when allowed, or `Retry-After` seconds when rate-limited. */
    fun checkRegisterRateLimit(nowMs: Long = clock()): Int = synchronized(lock) {
        consumeGlobalLimitLocked(registerWindow, config.maxRegisterPerMinute, nowMs)
    }

    /** Configures or clears an optional per-mailbox SHA-256 send token hash on an authenticated drop. */
    fun setSendTokenHash(dropId: String, sendTokenHash: String?): Boolean = synchronized(lock) {
        val normDrop = normId(dropId) ?: return@synchronized false
        val drop = drops[normDrop] ?: return@synchronized false
        if (sendTokenHash.isNullOrEmpty()) {
            drop.sendTokenHash = null
            return@synchronized true
        }
        val normHash = normId(sendTokenHash) ?: return@synchronized false
        drop.sendTokenHash = normHash
        true
    }

    private fun verifySendTokenLocked(drop: DropBucket, rawToken: String?): Boolean {
        val expectedHash = drop.sendTokenHash ?: return true
        if (rawToken.isNullOrEmpty()) return false
        val computed = toLowerHex(
            MessageDigest.getInstance("SHA-256").digest(rawToken.toByteArray(Charsets.UTF_8))
        )
        return MessageDigest.isEqual(
            expectedHash.toByteArray(Charsets.UTF_8),
            computed.toByteArray(Charsets.UTF_8)
        )
    }

    fun authenticate(
        dropId: String,
        tokenHex: String?,
        nowMs: Long = clock()
    ): AuthResult = synchronized(lock) {
        authenticateLocked(dropId, tokenHex, nowMs)
    }

    fun enqueueMessage(
        dropId: String,
        ciphertext: String,
        ttlSeconds: Double? = null,
        nowMs: Long = clock(),
        sendToken: String? = null
    ): EnqueueResult {
        val normDrop = normId(dropId)
            ?: return EnqueueResult.Error(400, "Invalid dropId")
        if (ciphertext.isEmpty()) {
            return EnqueueResult.Error(400, "Ciphertext is required")
        }
        val payloadBytes = ciphertext.toByteArray(Charsets.UTF_8)
        if (payloadBytes.size > config.maxBodyBytes) {
            Arrays.fill(payloadBytes, 0.toByte())
            return EnqueueResult.Error(413, "Payload too large")
        }

        synchronized(lock) {
            var drop = drops[normDrop]
            val isClaimed = drop != null && drop.claimed
            val unclaimedCap = minOf(config.maxSendsPerMinute, config.maxUnclaimedSendsPerMinute)
            if (drop != null && drop.sendTokenHash != null && !verifySendTokenLocked(drop, sendToken)) {
                Arrays.fill(payloadBytes, 0.toByte())
                val failRetry = consumeGlobalLimitLocked(unclaimedSendWindow, unclaimedCap, nowMs)
                if (failRetry > 0) {
                    return EnqueueResult.Error(
                        statusCode = 429,
                        error = "Rate limit exceeded",
                        headers = mapOf("Retry-After" to failRetry.toString())
                    )
                }
                return EnqueueResult.Error(403, "Send token required")
            }
            val globalRetry = if (isClaimed) {
                consumeGlobalLimitLocked(claimedSendWindow, config.maxSendsPerMinute, nowMs)
            } else {
                consumeGlobalLimitLocked(unclaimedSendWindow, unclaimedCap, nowMs)
            }
            if (globalRetry > 0) {
                Arrays.fill(payloadBytes, 0.toByte())
                return EnqueueResult.Error(
                    statusCode = 429,
                    error = "Rate limit exceeded",
                    headers = mapOf("Retry-After" to globalRetry.toString())
                )
            }
            if (drop == null) {
                if (drops.size >= config.maxActiveDrops ||
                    unclaimedCount >= config.maxUnclaimedDrops
                ) {
                    Arrays.fill(payloadBytes, 0.toByte())
                    return EnqueueResult.Error(503, "Relay at capacity")
                }
            } else {
                purgeExpiredLocked(drop, nowMs)
                if ((nowMs - drop.winStart) >= RATE_WINDOW_MS) {
                    drop.winStart = nowMs
                    drop.winCount = 0
                    drop.winBytes = 0L
                }
                if ((nowMs - drop.hourWinStart) >= HOUR_WINDOW_MS) {
                    drop.hourWinStart = nowMs
                    drop.hourWinCount = 0
                }
                if (drop.winCount >= config.maxMessagesPerMinute ||
                    drop.winBytes + payloadBytes.size > config.maxBytesPerMinute
                ) {
                    Arrays.fill(payloadBytes, 0.toByte())
                    val retryAfter = retryAfterSeconds(drop.winStart, nowMs)
                    return EnqueueResult.Error(
                        statusCode = 429,
                        error = "Rate limit exceeded",
                        headers = mapOf("Retry-After" to retryAfter.toString())
                    )
                }
                if (drop.hourWinCount >= config.maxMessagesPerHour) {
                    Arrays.fill(payloadBytes, 0.toByte())
                    val remMs = (HOUR_WINDOW_MS - (nowMs - drop.hourWinStart)).coerceAtLeast(1L)
                    val retryAfter = ceil(remMs / 1_000.0).toInt().coerceAtLeast(1)
                    return EnqueueResult.Error(
                        statusCode = 429,
                        error = "Hourly rate limit exceeded",
                        headers = mapOf("Retry-After" to retryAfter.toString())
                    )
                }
                val queueCap = if (drop.claimed) {
                    config.maxQueuePerDrop
                } else {
                    minOf(config.maxQueuePerDrop, config.maxQueueUnclaimedDrop)
                }
                if (drop.queue.size >= queueCap ||
                    drop.queuedBytes + payloadBytes.size > config.maxBytesPerDrop
                ) {
                    Arrays.fill(payloadBytes, 0.toByte())
                    return EnqueueResult.Error(429, "Mailbox full")
                }
            }

            if (totalBytes + rendezvousBytes + payloadBytes.size > config.maxTotalBytes) {
                Arrays.fill(payloadBytes, 0.toByte())
                return EnqueueResult.Error(503, "Relay at capacity")
            }
            if ((drop == null || !drop.claimed) &&
                (unclaimedBytes + payloadBytes.size > config.maxUnclaimedBytes)
            ) {
                Arrays.fill(payloadBytes, 0.toByte())
                return EnqueueResult.Error(503, "Relay at capacity")
            }

            if (drop == null) {
                drop = DropBucket(claimed = false, lastActive = nowMs, winStart = nowMs)
                drops[normDrop] = drop
                unclaimedCount++
            }

            val ttlMs = parseTtlSeconds(ttlSeconds) * 1_000L
            val record = StoredMessage(
                id = UUID.randomUUID().toString(),
                ciphertextUtf8 = payloadBytes,
                createdAt = nowMs,
                ttlMs = ttlMs
            )
            drop.queue.add(record)
            drop.queuedBytes += record.byteSize
            drop.winCount++
            drop.winBytes += record.byteSize
            drop.hourWinCount++
            totalBytes += record.byteSize
            queuedMessageCount++
            if (!drop.claimed) {
                unclaimedBytes += record.byteSize
            }

            return EnqueueResult.Success(
                WireMessage(
                    id = record.id,
                    ciphertext = ciphertext,
                    createdAt = record.createdAt,
                    ttl = record.ttlMs
                )
            )
        }
    }

    fun readInbox(
        dropId: String,
        tokenHex: String?,
        nowMs: Long = clock()
    ): InboxResult = synchronized(lock) {
        val auth = authenticateLocked(dropId, tokenHex, nowMs)
        if (auth !is AuthResult.Success) {
            return InboxResult.Failure(auth)
        }
        val drop = drops[auth.dropId]
            ?: return InboxResult.Success(auth.dropId, emptyList(), more = false)
        purgeExpiredLocked(drop, nowMs)

        val messages = ArrayList<WireMessage>(drop.queue.size)
        var budget = 0L
        var more = false
        for (m in drop.queue) {
            if (messages.isNotEmpty() && budget + m.byteSize > config.inboxResponseBytes) {
                more = true
                break
            }
            budget += m.byteSize
            messages.add(m.toWire())
        }
        InboxResult.Success(auth.dropId, messages, more)
    }

    fun snapshotBacklog(
        dropId: String,
        nowMs: Long = clock()
    ): List<WireMessage> = synchronized(lock) {
        val normDrop = normId(dropId) ?: return emptyList()
        val drop = drops[normDrop] ?: return emptyList()
        purgeExpiredLocked(drop, nowMs)
        drop.queue.map { it.toWire() }
    }

    fun ackMessages(
        dropId: String,
        tokenHex: String?,
        messageIds: Set<String>,
        nowMs: Long = clock()
    ): AckResult = synchronized(lock) {
        val auth = authenticateLocked(dropId, tokenHex, nowMs)
        if (auth !is AuthResult.Success) {
            return AckResult.Failure(auth)
        }
        val drop = drops[auth.dropId] ?: return AckResult.Success(0)
        val removed = removeMessagesLocked(drop, messageIds)
        drop.lastActive = nowMs
        AckResult.Success(removed)
    }

    fun ackMessagesAuthorized(
        dropId: String,
        messageIds: Set<String>,
        nowMs: Long = clock()
    ): Int = synchronized(lock) {
        val normDrop = normId(dropId) ?: return 0
        val drop = drops[normDrop] ?: return 0
        val removed = removeMessagesLocked(drop, messageIds)
        drop.lastActive = nowMs
        removed
    }

    fun createRendezvous(
        slotId: String,
        sealedBlob: String,
        ttlSeconds: Double? = null,
        nowMs: Long = clock()
    ): RendezvousCreateResult {
        val normSlot = normId(slotId)
            ?: return RendezvousCreateResult.Error(400, "Invalid slotId")
        if (sealedBlob.isEmpty()) {
            return RendezvousCreateResult.Error(400, "sealedBlob must be a non-empty string")
        }
        val blobBytes = sealedBlob.toByteArray(Charsets.UTF_8)
        if (blobBytes.size > config.maxRendezvousBytes) {
            Arrays.fill(blobBytes, 0.toByte())
            return RendezvousCreateResult.Error(413, "sealedBlob exceeds size limit")
        }
        val clampedTtlSec = parseRendezvousTtlSeconds(ttlSeconds)

        synchronized(lock) {
            val retryAfter = consumeGlobalLimitLocked(
                rendezvousWindow,
                config.maxRendezvousPerMinute,
                nowMs
            )
            if (retryAfter > 0) {
                Arrays.fill(blobBytes, 0.toByte())
                return RendezvousCreateResult.Error(
                    statusCode = 429,
                    error = "Rate limit exceeded",
                    headers = mapOf("Retry-After" to retryAfter.toString())
                )
            }

            purgeExpiredRendezvousLocked(nowMs)
            val existing = rendezvous[normSlot]
            if (existing != null && nowMs < existing.expiresAt) {
                Arrays.fill(blobBytes, 0.toByte())
                return RendezvousCreateResult.Error(409, "Rendezvous slot already exists")
            }
            if (existing != null) {
                rendezvousBytes = (rendezvousBytes - existing.sealedBlobUtf8.size).coerceAtLeast(0L)
                existing.wipe()
                rendezvous.remove(normSlot)
            }
            if (rendezvous.size >= config.maxRendezvousSlots ||
                totalBytes + rendezvousBytes + blobBytes.size > config.maxTotalBytes
            ) {
                Arrays.fill(blobBytes, 0.toByte())
                return RendezvousCreateResult.Error(
                    503,
                    "Server busy: rendezvous capacity reached"
                )
            }

            val expiresAt = nowMs + (clampedTtlSec * 1_000L)
            rendezvous[normSlot] = RendezvousSlot(
                sealedBlobUtf8 = blobBytes,
                createdAt = nowMs,
                expiresAt = expiresAt
            )
            rendezvousBytes += blobBytes.size
            return RendezvousCreateResult.Success(
                slotId = normSlot,
                expiresAt = expiresAt,
                ttlSeconds = clampedTtlSec
            )
        }
    }

    /** Atomic burn-after-reading claim. Immediately erases and zeros the slot buffer. */
    fun claimRendezvous(
        slotId: String,
        nowMs: Long = clock()
    ): RendezvousClaimResult? = synchronized(lock) {
        val normSlot = normId(slotId) ?: return null
        val entry = rendezvous.remove(normSlot) ?: return null
        rendezvousBytes = (rendezvousBytes - entry.sealedBlobUtf8.size).coerceAtLeast(0L)
        return try {
            if (nowMs >= entry.expiresAt) {
                null
            } else {
                RendezvousClaimResult(
                    sealedBlob = String(entry.sealedBlobUtf8, Charsets.UTF_8),
                    createdAt = entry.createdAt
                )
            }
        } finally {
            entry.wipe()
        }
    }

    fun runGc(
        activeSubscribedDropIds: Set<String> = emptySet(),
        nowMs: Long = clock()
    ) = synchronized(lock) {
        purgeExpiredRendezvousLocked(nowMs)

        val dropIterator = drops.entries.iterator()
        while (dropIterator.hasNext()) {
            val (dropId, drop) = dropIterator.next()
            purgeExpiredLocked(drop, nowMs)
            if (drop.queue.isNotEmpty() || activeSubscribedDropIds.contains(dropId)) {
                continue
            }
            if (!drop.claimed || (nowMs - drop.lastActive) > config.claimIdleMs) {
                if (!drop.claimed) {
                    unclaimedCount = (unclaimedCount - 1).coerceAtLeast(0)
                }
                dropIterator.remove()
            }
        }

        val authIterator = authFailures.entries.iterator()
        while (authIterator.hasNext()) {
            val rec = authIterator.next().value
            if (nowMs > rec.lockedUntil && (nowMs - rec.winStart) > AUTH_FAILURE_STALE_MS) {
                authIterator.remove()
            }
        }
    }

    /**
     * Triggered by Android `onTrimMemory`.
     * Runs expired GC and evicts unclaimed mailboxes (oldest first), zeroing their buffers,
     * while preserving authenticated claimed peer mailboxes.
     */
    fun trimUnclaimedMemory(
        activeSubscribedDropIds: Set<String> = emptySet(),
        nowMs: Long = clock()
    ): Int = synchronized(lock) {
        runGc(activeSubscribedDropIds, nowMs)
        val unclaimedKeys = drops.entries
            .filter { !it.value.claimed }
            .sortedBy { it.value.lastActive }
            .map { it.key }

        var evictedMessages = 0
        for (key in unclaimedKeys) {
            val drop = drops.remove(key) ?: continue
            for (msg in drop.queue) {
                totalBytes = (totalBytes - msg.byteSize).coerceAtLeast(0L)
                unclaimedBytes = (unclaimedBytes - msg.byteSize).coerceAtLeast(0L)
                queuedMessageCount = (queuedMessageCount - 1).coerceAtLeast(0)
                msg.wipe()
                evictedMessages++
            }
            drop.queue.clear()
            unclaimedCount = (unclaimedCount - 1).coerceAtLeast(0)
        }
        evictedMessages
    }

    /** Immediately zeroes all ciphertext & rendezvous buffers in RAM and clears every map. */
    fun wipeAll() = synchronized(lock) {
        for (drop in drops.values) {
            for (msg in drop.queue) {
                msg.wipe()
            }
            drop.queue.clear()
        }
        drops.clear()

        for (slot in rendezvous.values) {
            slot.wipe()
        }
        rendezvous.clear()
        authFailures.clear()

        totalBytes = 0L
        rendezvousBytes = 0L
        unclaimedBytes = 0L
        unclaimedCount = 0
        queuedMessageCount = 0
    }

    /** Returns ONLY aggregate operational counters (zero message contents or dropId enumeration). */
    fun telemetrySnapshot(
        activeWsSockets: Int = 0,
        nowMs: Long = clock()
    ): RelayTelemetrySnapshot = synchronized(lock) {
        RelayTelemetrySnapshot(
            queuedMessages = queuedMessageCount,
            totalRamBytes = totalBytes + rendezvousBytes,
            maxRamBytes = config.maxTotalBytes,
            activeDrops = drops.size,
            unclaimedDrops = unclaimedCount,
            rendezvousSlots = rendezvous.size,
            activeWsSockets = activeWsSockets.coerceAtLeast(0),
            uptimeMs = (nowMs - startedAtMs).coerceAtLeast(0L),
            buildSha256 = config.buildSha256
        )
    }

    private fun authenticateLocked(
        dropId: String,
        tokenHex: String?,
        nowMs: Long
    ): AuthResult {
        val normDrop = normId(dropId) ?: return AuthResult.Unauthorized
        val expectedDropId = deriveDropId(tokenHex)
        val isValidToken = expectedDropId != null && MessageDigest.isEqual(
            expectedDropId.toByteArray(Charsets.UTF_8),
            normDrop.toByteArray(Charsets.UTF_8)
        )

        val failRecord = authFailures[normDrop]
        if (!isValidToken) {
            if (failRecord != null && failRecord.lockedUntil > nowMs) {
                return AuthResult.RateLimited
            }
            if (authFailures.size >= MAX_AUTH_FAILURE_ENTRIES) {
                val it = authFailures.entries.iterator()
                while (it.hasNext()) {
                    val entry = it.next().value
                    if (nowMs > entry.lockedUntil && (nowMs - entry.winStart) > AUTH_FAILURE_STALE_MS) {
                        it.remove()
                    }
                }
                if (authFailures.size >= MAX_AUTH_FAILURE_ENTRIES) {
                    val unlockedKey = authFailures.entries.firstOrNull { it.value.lockedUntil <= nowMs }?.key
                    val evictKey = unlockedKey ?: authFailures.keys.firstOrNull()
                    if (evictKey != null) authFailures.remove(evictKey)
                }
            }
            val rec = failRecord ?: AuthFailureRecord(winStart = nowMs)
            if ((nowMs - rec.winStart) > RATE_WINDOW_MS) {
                rec.winStart = nowMs
                rec.count = 0
            }
            rec.count++
            if (rec.count >= MAX_AUTH_FAILURES_BEFORE_LOCKOUT) {
                rec.lockedUntil = nowMs + RATE_WINDOW_MS
            }
            authFailures[normDrop] = rec
            return AuthResult.Unauthorized
        }

        authFailures.remove(normDrop)
        var drop = drops[normDrop]
        if (drop == null) {
            if (drops.size >= config.maxActiveDrops) {
                return AuthResult.Capacity
            }
            drop = DropBucket(claimed = true, lastActive = nowMs, winStart = nowMs)
            drops[normDrop] = drop
        } else if (!drop.claimed) {
            var claimedBytes = 0L
            for (m in drop.queue) claimedBytes += m.byteSize
            unclaimedBytes = (unclaimedBytes - claimedBytes).coerceAtLeast(0L)
            drop.claimed = true
            unclaimedCount = (unclaimedCount - 1).coerceAtLeast(0)
        }
        drop.lastActive = nowMs
        return AuthResult.Success(normDrop)
    }

    private fun removeMessagesLocked(drop: DropBucket, ids: Set<String>): Int =
        filterQueueLocked(drop) { ids.contains(it.id) }

    private fun purgeExpiredLocked(drop: DropBucket, nowMs: Long): Int =
        filterQueueLocked(drop) { it.isExpired(nowMs) }

    private fun filterQueueLocked(
        drop: DropBucket,
        shouldRemove: (StoredMessage) -> Boolean
    ): Int {
        if (drop.queue.isEmpty()) return 0
        val kept = ArrayList<StoredMessage>(drop.queue.size)
        var removed = 0
        for (m in drop.queue) {
            if (shouldRemove(m)) {
                totalBytes = (totalBytes - m.byteSize).coerceAtLeast(0L)
                drop.queuedBytes = (drop.queuedBytes - m.byteSize).coerceAtLeast(0L)
                queuedMessageCount = (queuedMessageCount - 1).coerceAtLeast(0)
                if (!drop.claimed) {
                    unclaimedBytes = (unclaimedBytes - m.byteSize).coerceAtLeast(0L)
                }
                m.wipe()
                removed++
            } else {
                kept.add(m)
            }
        }
        if (removed > 0) {
            drop.queue.clear()
            drop.queue.addAll(kept)
        }
        return removed
    }

    private fun purgeExpiredRendezvousLocked(nowMs: Long) {
        val it = rendezvous.entries.iterator()
        while (it.hasNext()) {
            val slot = it.next().value
            if (nowMs >= slot.expiresAt) {
                rendezvousBytes = (rendezvousBytes - slot.sealedBlobUtf8.size).coerceAtLeast(0L)
                slot.wipe()
                it.remove()
            }
        }
    }

    private fun consumeGlobalLimitLocked(
        win: RateWindow,
        maxPerMin: Int,
        nowMs: Long
    ): Int {
        if ((nowMs - win.startMs) >= RATE_WINDOW_MS) {
            win.startMs = nowMs
            win.count = 0
        }
        if (win.count >= maxPerMin) {
            return retryAfterSeconds(win.startMs, nowMs)
        }
        win.count++
        return 0
    }

    private fun retryAfterSeconds(winStartMs: Long, nowMs: Long): Int {
        val remainingMs = (RATE_WINDOW_MS - (nowMs - winStartMs)).coerceAtLeast(1L)
        return ceil(remainingMs / 1_000.0).toInt().coerceAtLeast(1)
    }

    companion object {
        private val ID_REGEX = Regex("^[0-9a-fA-F]{64}$")
        private const val RATE_WINDOW_MS = 60_000L
        private const val HOUR_WINDOW_MS = 3_600_000L
        private const val AUTH_FAILURE_STALE_MS = 300_000L
        private const val MAX_AUTH_FAILURES_BEFORE_LOCKOUT = 15
        private const val MAX_AUTH_FAILURE_ENTRIES = 10_000
        private const val MAX_MESSAGE_ID_LENGTH = 100
        private val HEX_CHARS = "0123456789abcdef".toCharArray()

        private fun toLowerHex(bytes: ByteArray): String {
            val out = CharArray(bytes.size * 2)
            for (i in bytes.indices) {
                val v = bytes[i].toInt() and 0xFF
                out[i * 2] = HEX_CHARS[v ushr 4]
                out[i * 2 + 1] = HEX_CHARS[v and 0x0F]
            }
            return String(out)
        }
    }
}
