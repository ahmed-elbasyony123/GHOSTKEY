package com.ghostkey.app.net.mesh

import com.ghostkey.app.crypto.StandalonePgpEngine
import com.ghostkey.app.util.GhostKeyUtils
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

/**
 * Bitchat-hardened binary multi-hop mesh packet with:
 * - Ephemeral Ed25519 packet signature (excluding mutable TTL) verified BEFORE dedupe
 * - 5-minute replay window
 * - Bitchat-style FragmentManager bounds (global buffered bytes cap + overwrite protection)
 * - Adaptive relay probability for congestion control
 */
data class MeshPacket(
    val version: Byte = PROTOCOL_VERSION,
    val flags: Byte = 0,
    val ttlHops: Int = DEFAULT_TTL_HOPS,
    val packetId: ByteArray,
    val originTag: ByteArray,
    val recipientTag: ByteArray,
    val timestampMs: Long = System.currentTimeMillis(),
    val signerPubKeyX509: ByteArray = ByteArray(0),
    val signature: ByteArray = ByteArray(0),
    val payload: ByteArray
) {
    companion object {
        const val PROTOCOL_VERSION: Byte = 2
        const val DEFAULT_TTL_HOPS = 5
        const val MAX_TTL_HOPS = 7
        const val TAG_LEN = 8
        const val PACKET_ID_LEN = 8
        const val REPLAY_WINDOW_MS = 5 * 60_000L
        const val MAX_PAYLOAD_BYTES = 512 * 1024
        private const val MAX_PUBKEY_BYTES = 128
        private const val MAX_SIG_BYTES = 128
        private const val FIXED_HEADER_LEN = 1 + 1 + 1 + PACKET_ID_LEN + TAG_LEN + TAG_LEN + 8 + 2 + 2 + 4

        private val random = SecureRandom()

        fun randomBytes(len: Int): ByteArray = ByteArray(len).also { random.nextBytes(it) }

        fun generateEphemeralSigningKeyPair(): KeyPair {
            val kpg = KeyPairGenerator.getInstance("Ed25519", StandalonePgpEngine.bcProvider)
            return kpg.generateKeyPair()
        }

        fun deriveTag(dropId: String?): ByteArray {
            if (dropId.isNullOrBlank()) return ByteArray(TAG_LEN)
            val digest = MessageDigest.getInstance("SHA-256").digest(dropId.trim().lowercase().toByteArray(Charsets.UTF_8))
            return digest.copyOf(TAG_LEN)
        }

        /**
         * Derives a per-packet rotating recipient tag from a pairwise X25519 secret and the
         * random [packetId], preventing passive BLE observers from linking packets to a Drop-ID.
         */
        fun derivePairwiseTag(sharedSecret: ByteArray, packetId: ByteArray): ByteArray {
            if (sharedSecret.isEmpty() || packetId.isEmpty()) return ByteArray(TAG_LEN)
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(sharedSecret, "HmacSHA256"))
            mac.update("gk-ble-tag-v1:".toByteArray(Charsets.UTF_8))
            mac.update(packetId.copyOf(PACKET_ID_LEN))
            return mac.doFinal().copyOf(TAG_LEN)
        }

        fun decode(raw: ByteArray): MeshPacket? {
            if (raw.size < FIXED_HEADER_LEN) return null
            val buf = ByteBuffer.wrap(raw)
            val version = buf.get()
            if (version != PROTOCOL_VERSION) return null
            val flags = buf.get()
            val ttl = buf.get().toInt() and 0xFF
            val packetId = ByteArray(PACKET_ID_LEN).also { buf.get(it) }
            val originTag = ByteArray(TAG_LEN).also { buf.get(it) }
            val recipientTag = ByteArray(TAG_LEN).also { buf.get(it) }
            val ts = buf.getLong()
            val pubLen = buf.getShort().toInt() and 0xFFFF
            val sigLen = buf.getShort().toInt() and 0xFFFF
            val payloadLen = buf.getInt()
            if (pubLen > MAX_PUBKEY_BYTES || sigLen > MAX_SIG_BYTES ||
                payloadLen < 0 || payloadLen > MAX_PAYLOAD_BYTES ||
                buf.remaining() != pubLen + sigLen + payloadLen
            ) {
                return null
            }
            val pub = ByteArray(pubLen).also { buf.get(it) }
            val sig = ByteArray(sigLen).also { buf.get(it) }
            val payload = ByteArray(payloadLen).also { buf.get(it) }
            return MeshPacket(
                version = version,
                flags = flags,
                ttlHops = ttl,
                packetId = packetId,
                originTag = originTag,
                recipientTag = recipientTag,
                timestampMs = ts,
                signerPubKeyX509 = pub,
                signature = sig,
                payload = payload
            )
        }
    }

    /** Bytes covered by Ed25519 signature (TTL excluded so hops can decrement safely). */
    fun signingPreimage(): ByteArray {
        val out = ByteBuffer.allocate(1 + 1 + PACKET_ID_LEN + TAG_LEN + TAG_LEN + 8 + 4 + payload.size)
        out.put(version)
        out.put(flags)
        out.put(packetId.copyOf(PACKET_ID_LEN))
        out.put(originTag.copyOf(TAG_LEN))
        out.put(recipientTag.copyOf(TAG_LEN))
        out.putLong(timestampMs)
        out.putInt(payload.size)
        out.put(payload)
        return out.array()
    }

    fun signedWith(privateKey: PrivateKey, publicKey: PublicKey): MeshPacket {
        val sig = Signature.getInstance("Ed25519", StandalonePgpEngine.bcProvider)
        sig.initSign(privateKey)
        sig.update(signingPreimage())
        return copy(
            signerPubKeyX509 = publicKey.encoded,
            signature = sig.sign()
        )
    }

    fun verifySignature(): Boolean {
        if (signerPubKeyX509.isEmpty() || signature.isEmpty()) return false
        return runCatching {
            val kf = java.security.KeyFactory.getInstance("Ed25519", StandalonePgpEngine.bcProvider)
            val pub = kf.generatePublic(X509EncodedKeySpec(signerPubKeyX509))
            val sig = Signature.getInstance("Ed25519", StandalonePgpEngine.bcProvider)
            sig.initVerify(pub)
            sig.update(signingPreimage())
            sig.verify(signature)
        }.getOrDefault(false)
    }

    fun encode(): ByteArray {
        val out = ByteBuffer.allocate(FIXED_HEADER_LEN + signerPubKeyX509.size + signature.size + payload.size)
        out.put(version)
        out.put(flags)
        out.put(ttlHops.coerceIn(0, MAX_TTL_HOPS).toByte())
        out.put(packetId.copyOf(PACKET_ID_LEN))
        out.put(originTag.copyOf(TAG_LEN))
        out.put(recipientTag.copyOf(TAG_LEN))
        out.putLong(timestampMs)
        out.putShort(signerPubKeyX509.size.toShort())
        out.putShort(signature.size.toShort())
        out.putInt(payload.size)
        out.put(signerPubKeyX509)
        out.put(signature)
        out.put(payload)
        return out.array()
    }

    fun decrementedHop(): MeshPacket = copy(ttlHops = (ttlHops - 1).coerceAtLeast(0))

    fun packetIdHex(): String = GhostKeyUtils.bytesToHex(packetId)

    fun isBroadcast(): Boolean = recipientTag.all { it == 0.toByte() }
}

/**
 * Splits oversized [MeshPacket] frames into BLE ATT MTU chunks and reassembles them with
 * Bitchat-style global memory bounds, duplicate-overwrite protection, and metadata lock.
 */
class BleFragmenter(
    private val chunkDataSize: Int = DEFAULT_CHUNK_DATA_SIZE,
    private val reassemblyTimeoutMs: Long = 30_000L,
    private val maxActiveSets: Int = 24,
    private val maxActiveSetsPerPeer: Int = 4,
    private val maxFragmentsPerId: Int = 256,
    private val maxSetBytes: Int = 512 * 1024,
    private val maxPeerBufferedBytes: Long = 512L * 1024L,
    private val maxGlobalBufferedBytes: Long = 2L * 1024L * 1024L
) {
    companion object {
        const val MAGIC_0: Byte = 0x47 // 'G'
        const val MAGIC_1: Byte = 0x4D // 'M'
        private const val CHUNK_HEADER_LEN = 10 // magic(2) + transferId(4) + index(2) + total(2)
        const val DEFAULT_CHUNK_DATA_SIZE = 180
        private const val DEFAULT_SOURCE_KEY = "default"
    }

    private data class TransferKey(
        val sourceKey: String,
        val transferId: Int
    )

    private data class AssemblyBuffer(
        val totalChunks: Int,
        val chunks: Array<ByteArray?>,
        val createdAtMs: Long,
        var setBytes: Int = 0,
        var receivedCount: Int = 0
    )

    private val random = SecureRandom()
    private val stateLock = Any()
    private val inFlight = LinkedHashMap<TransferKey, AssemblyBuffer>()
    private val peerActiveSets = HashMap<String, Int>()
    private val peerBufferedBytes = HashMap<String, Long>()
    private var globalBufferedBytes: Long = 0L

    val maxPacketBytes: Int get() = chunkDataSize * maxFragmentsPerId

    fun canFragment(packetBytesLength: Int): Boolean =
        packetBytesLength > 0 && packetBytesLength <= maxPacketBytes && maxFragmentsPerId <= 65535

    fun fragment(packetBytes: ByteArray): List<ByteArray> {
        require(packetBytes.isNotEmpty()) { "Cannot fragment empty packet" }
        val totalChunks = (packetBytes.size + chunkDataSize - 1) / chunkDataSize
        require(totalChunks <= maxFragmentsPerId && totalChunks <= 65535) { "Packet too large for BLE fragmentation" }
        val transferId = random.nextInt()
        val result = ArrayList<ByteArray>(totalChunks)
        var offset = 0
        for (idx in 0 until totalChunks) {
            val end = minOf(packetBytes.size, offset + chunkDataSize)
            val sliceLen = end - offset
            val frame = ByteBuffer.allocate(CHUNK_HEADER_LEN + sliceLen)
            frame.put(MAGIC_0)
            frame.put(MAGIC_1)
            frame.putInt(transferId)
            frame.putShort(idx.toShort())
            frame.putShort(totalChunks.toShort())
            frame.put(packetBytes, offset, sliceLen)
            result.add(frame.array())
            offset = end
        }
        return result
    }

    fun onChunkReceived(
        chunkBytes: ByteArray,
        nowMs: Long = System.currentTimeMillis(),
        sourceKey: String = DEFAULT_SOURCE_KEY
    ): ByteArray? {
        if (chunkBytes.size < CHUNK_HEADER_LEN) return null
        val buf = ByteBuffer.wrap(chunkBytes)
        if (buf.get() != MAGIC_0 || buf.get() != MAGIC_1) return null
        val transferId = buf.getInt()
        val idx = buf.getShort().toInt() and 0xFFFF
        val total = buf.getShort().toInt() and 0xFFFF
        if (total <= 0 || total > maxFragmentsPerId || idx >= total) return null

        val payload = ByteArray(buf.remaining()).also { buf.get(it) }
        val normSource = sourceKey.ifBlank { DEFAULT_SOURCE_KEY }
        val key = TransferKey(normSource, transferId)

        synchronized(stateLock) {
            pruneStaleLocked(nowMs)

            val existing = inFlight[key]
            if (existing != null && existing.totalChunks != total) {
                // Reject spoofed conflicting metadata without destroying the valid assembly
                return null
            }
            val isNew = existing == null
            val currentPeerSets = peerActiveSets[normSource] ?: 0
            if (isNew && (inFlight.size >= maxActiveSets || currentPeerSets >= maxActiveSetsPerPeer)) {
                return null
            }

            val assembly = existing ?: AssemblyBuffer(total, arrayOfNulls(total), nowMs).also {
                inFlight[key] = it
                peerActiveSets[normSource] = currentPeerSets + 1
            }

            val held = assembly.chunks[idx]
            if (held != null) {
                // Reject conflicting duplicate bytes (anti-overwrite attack)
                return null
            }

            val currentPeerBytes = peerBufferedBytes[normSource] ?: 0L
            val newSetBytes = assembly.setBytes + payload.size
            if (newSetBytes > maxSetBytes ||
                currentPeerBytes + payload.size > maxPeerBufferedBytes ||
                globalBufferedBytes + payload.size > maxGlobalBufferedBytes
            ) {
                if (isNew) removeAssemblyLocked(key)
                return null
            }

            assembly.chunks[idx] = payload
            assembly.setBytes = newSetBytes
            assembly.receivedCount++
            peerBufferedBytes[normSource] = currentPeerBytes + payload.size
            globalBufferedBytes += payload.size

            if (assembly.receivedCount < total) return null

            removeAssemblyLocked(key)
            val out = ByteArrayOutputStream(newSetBytes)
            for (part in assembly.chunks) {
                out.write(part ?: return null)
            }
            return out.toByteArray()
        }
    }

    fun removePeer(sourceKey: String) {
        val normSource = sourceKey.ifBlank { DEFAULT_SOURCE_KEY }
        synchronized(stateLock) {
            val it = inFlight.entries.iterator()
            while (it.hasNext()) {
                val entry = it.next()
                if (entry.key.sourceKey == normSource) {
                    globalBufferedBytes = (globalBufferedBytes - entry.value.setBytes).coerceAtLeast(0L)
                    it.remove()
                }
            }
            peerActiveSets.remove(normSource)
            peerBufferedBytes.remove(normSource)
        }
    }

    fun clear() {
        synchronized(stateLock) {
            inFlight.clear()
            peerActiveSets.clear()
            peerBufferedBytes.clear()
            globalBufferedBytes = 0L
        }
    }

    private fun removeAssemblyLocked(key: TransferKey) {
        val removed = inFlight.remove(key) ?: return
        globalBufferedBytes = (globalBufferedBytes - removed.setBytes).coerceAtLeast(0L)
        val remainingSets = (peerActiveSets[key.sourceKey] ?: 1) - 1
        if (remainingSets <= 0) peerActiveSets.remove(key.sourceKey) else peerActiveSets[key.sourceKey] = remainingSets
        val remainingBytes = ((peerBufferedBytes[key.sourceKey] ?: 0L) - removed.setBytes).coerceAtLeast(0L)
        if (remainingBytes <= 0L) peerBufferedBytes.remove(key.sourceKey) else peerBufferedBytes[key.sourceKey] = remainingBytes
    }

    private fun pruneStaleLocked(nowMs: Long) {
        val it = inFlight.entries.iterator()
        while (it.hasNext()) {
            val entry = it.next()
            if (nowMs - entry.value.createdAtMs > reassemblyTimeoutMs) {
                val key = entry.key
                val removed = entry.value
                globalBufferedBytes = (globalBufferedBytes - removed.setBytes).coerceAtLeast(0L)
                val remainingSets = (peerActiveSets[key.sourceKey] ?: 1) - 1
                if (remainingSets <= 0) peerActiveSets.remove(key.sourceKey) else peerActiveSets[key.sourceKey] = remainingSets
                val remainingBytes = ((peerBufferedBytes[key.sourceKey] ?: 0L) - removed.setBytes).coerceAtLeast(0L)
                if (remainingBytes <= 0L) peerBufferedBytes.remove(key.sourceKey) else peerBufferedBytes[key.sourceKey] = remainingBytes
                it.remove()
            }
        }
    }
}

data class RouteDecision(
    val packet: MeshPacket?,
    val deliverLocally: Boolean,
    val relayPacket: MeshPacket?
)

/**
 * Bitchat-hardened mesh router:
 * - Enforces replay window (5 min)
 * - Verifies ephemeral Ed25519 signature BEFORE recording packetId in dedupe cache (prevents cache poisoning)
 * - Decrements TTL and enforces adaptive relay probability
 * - Maintains Store-and-Forward buffer for disconnected/newly-arrived neighbors
 */
class MeshRouter(
    private val maxSeenPackets: Int = 1024,
    private val maxStoredForwardPackets: Int = 96,
    private val storeTtlMs: Long = 15 * 60_000L
) {
    private val seenIds = LinkedHashSet<String>()
    private val storeQueue = ArrayList<Pair<Long, MeshPacket>>()
    private val peerSecrets = LinkedHashMap<String, ByteArray>()
    private var sessionOriginTag = MeshPacket.randomBytes(MeshPacket.TAG_LEN)
    private var signingKeyPair: KeyPair = MeshPacket.generateEphemeralSigningKeyPair()
    private val random = SecureRandom()

    val currentOriginTag: ByteArray get() = sessionOriginTag.copyOf()

    @Synchronized
    fun updatePeerSecrets(secrets: Map<String, ByteArray>) {
        peerSecrets.values.forEach { it.fill(0) }
        peerSecrets.clear()
        for ((dropId, secret) in secrets) {
            val norm = dropId.trim().lowercase()
            if (norm.isNotBlank() && secret.isNotEmpty()) {
                peerSecrets[norm] = secret.copyOf()
            }
        }
    }

    @Synchronized
    fun createOutgoingPacket(
        recipientDropId: String?,
        payloadBytes: ByteArray,
        ttlHops: Int = MeshPacket.DEFAULT_TTL_HOPS,
        nowMs: Long = System.currentTimeMillis()
    ): MeshPacket {
        val packetId = MeshPacket.randomBytes(MeshPacket.PACKET_ID_LEN)
        val normRecipient = recipientDropId?.trim()?.lowercase()
        val secret = normRecipient?.let { peerSecrets[it] }
        // Never leak a static hash of recipientDropId over BLE: use a rotating HMAC tag when a
        // pairwise secret is available, otherwise broadcast tag (zeros).
        val tag = if (secret != null) {
            MeshPacket.derivePairwiseTag(secret, packetId)
        } else {
            ByteArray(MeshPacket.TAG_LEN)
        }
        val unsigned = MeshPacket(
            ttlHops = ttlHops.coerceIn(1, MeshPacket.MAX_TTL_HOPS),
            packetId = packetId,
            originTag = sessionOriginTag,
            recipientTag = tag,
            timestampMs = nowMs,
            payload = payloadBytes
        )
        val signed = unsigned.signedWith(signingKeyPair.private, signingKeyPair.public)
        markSeen(signed.packetIdHex())
        enqueueForForward(signed, nowMs)
        return signed
    }

    @Synchronized
    fun onIncomingBytes(
        rawBytes: ByteArray,
        myDropId: String,
        peerCount: Int = 1,
        nowMs: Long = System.currentTimeMillis()
    ): RouteDecision {
        val packet = MeshPacket.decode(rawBytes) ?: return RouteDecision(null, false, null)

        // Skip our own origin frames looped back over peers
        if (packet.originTag.contentEquals(sessionOriginTag)) {
            return RouteDecision(packet, deliverLocally = false, relayPacket = null)
        }

        // Replay window check
        if (abs(nowMs - packet.timestampMs) > MeshPacket.REPLAY_WINDOW_MS) {
            return RouteDecision(packet, deliverLocally = false, relayPacket = null)
        }

        val hexId = packet.packetIdHex()
        if (seenIds.contains(hexId)) {
            return RouteDecision(packet, deliverLocally = false, relayPacket = null)
        }

        // Verify signature BEFORE recording in seenIds (prevents unauthenticated dedupe cache poisoning)
        if (!packet.verifySignature()) {
            return RouteDecision(null, deliverLocally = false, relayPacket = null)
        }

        markSeen(hexId)

        val isMine = packet.isBroadcast() || peerSecrets.values.any { secret ->
            MessageDigest.isEqual(packet.recipientTag, MeshPacket.derivePairwiseTag(secret, packet.packetId))
        }

        val relay = if ((!isMine || packet.isBroadcast()) && packet.ttlHops > 1 && shouldRelay(packet.ttlHops, peerCount)) {
            packet.decrementedHop().also { enqueueForForward(it, nowMs) }
        } else {
            null
        }
        return RouteDecision(packet, deliverLocally = isMine, relayPacket = relay)
    }

    @Synchronized
    fun pendingForwardPackets(nowMs: Long = System.currentTimeMillis()): List<MeshPacket> {
        pruneStore(nowMs)
        return storeQueue.map { it.second }
    }

    @Synchronized
    fun clear() {
        seenIds.clear()
        storeQueue.clear()
        peerSecrets.values.forEach { it.fill(0) }
        peerSecrets.clear()
        sessionOriginTag = MeshPacket.randomBytes(MeshPacket.TAG_LEN)
        signingKeyPair = MeshPacket.generateEphemeralSigningKeyPair()
    }

    private fun shouldRelay(ttlHops: Int, peerCount: Int): Boolean {
        if (ttlHops >= 4 || peerCount <= 10) return true
        val prob = when {
            peerCount <= 30 -> 0.85
            peerCount <= 50 -> 0.70
            else -> 0.55
        }
        return random.nextDouble() <= prob
    }

    private fun markSeen(hexId: String) {
        seenIds.add(hexId)
        while (seenIds.size > maxSeenPackets) {
            val first = seenIds.iterator().next()
            seenIds.remove(first)
        }
    }

    private fun enqueueForForward(packet: MeshPacket, nowMs: Long) {
        pruneStore(nowMs)
        val idHex = packet.packetIdHex()
        if (storeQueue.any { it.second.packetIdHex() == idHex }) return
        storeQueue.add(nowMs to packet)
        while (storeQueue.size > maxStoredForwardPackets) {
            storeQueue.removeAt(0)
        }
    }

    private fun pruneStore(nowMs: Long) {
        storeQueue.removeAll { nowMs - it.first > storeTtlMs }
    }
}
