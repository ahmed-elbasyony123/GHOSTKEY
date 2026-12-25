package com.ghostkey.app.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.ghostkey.app.audio.AudioRecordResult
import com.ghostkey.app.crypto.AntiReplayTracker
import com.ghostkey.app.crypto.PersistedReplayState
import com.ghostkey.app.crypto.PgpKeyPairArmored
import com.ghostkey.app.crypto.ReplayPersistence
import com.ghostkey.app.crypto.ReplayStateCodec
import com.ghostkey.app.crypto.SignatureStatus
import com.ghostkey.app.crypto.StandalonePgpEngine
import com.ghostkey.app.crypto.WireFormat
import com.ghostkey.app.crypto.WireMessage
import com.ghostkey.app.media.MediaSanitizer
import com.ghostkey.app.net.EncryptedMessageRecord
import com.ghostkey.app.net.GhostTransport
import com.ghostkey.app.net.RelayHttpException
import com.ghostkey.app.util.GhostKeyUtils
import com.ghostkey.app.util.isCameraCacheFile
import com.ghostkey.app.util.shredAndDeleteFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.bouncycastle.openpgp.PGPException
import java.io.EOFException
import java.io.File
import java.security.GeneralSecurityException
import java.util.Base64
import java.util.Collections

internal sealed class ChatTarget {
    data class Direct(val contact: Contact) : ChatTarget()
    data class Group(val group: GroupChat) : ChatTarget()

    fun recipientDropId(): String = when (this) {
        is Direct -> contact.dropId
        is Group -> group.groupDropId
    }
}

internal data class OutboxItem(
    val msgId: String,
    val isGroup: Boolean,
    val recipientDropId: String,
    val ciphertext: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

/**
 * Unified messaging pipeline coordinating:
 * - Bounded RAM Outbox queuing & retry across Tor, Wi-Fi Direct/LAN, and BLE Mesh
 * - Anti-replay nonce & msgId deduplication
 * - EXIF/Metadata sanitization via [MediaSanitizer] with 15 MB raw cap (<= 32 MB server limit after PGP armor)
 * - Disappearing message expiry, E2EE profile updates, and group control events
 */
internal class MessagingService(
    private val contentResolver: ContentResolver,
    private val transport: GhostTransport,
    private val appContext: Context? = null,
    private val nextSeqProvider: ((String) -> Long)? = null,
    private val e2eeReceiptsEnabledProvider: (() -> Boolean)? = null,
    private val replayPersistence: ReplayPersistence? = null,
    private val nowMsProvider: () -> Long = System::currentTimeMillis
) {
    companion object {
        // 15 MB raw media expands to ~28.1 MB after Base64 + OpenPGP armor (under 32 MB relay cap)
        const val MAX_ATTACHMENT_BYTES = 15 * 1024 * 1024
        const val MAX_OUTBOX_BYTES = 32 * 1024 * 1024L
        private const val MAX_SEEN_IDS = 2000
        private const val MAX_PERSISTED_SEEN_HASHES = ReplayStateCodec.DEFAULT_MAX_SEEN_ENTRIES
        private const val MAX_SENT_CIPHERTEXT_HASHES = 1000
        private const val MAX_OUTBOX_SIZE = 128
        private const val MAX_REPLAY_PAST_MS = (86_400L + 900L) * 1000L
        private const val MAX_REPLAY_FUTURE_MS = 900_000L
        internal const val REPLAY_PERSIST_WINDOW_MS = MAX_REPLAY_PAST_MS + MAX_REPLAY_FUTURE_MS
        private const val MAX_MESSAGES_IN_RAM = 2_000
        private const val MAX_MEDIA_RAM_BYTES = 96L * 1024L * 1024L
        private const val MAX_SAFE_SEQ = WireFormat.MAX_SAFE_SEQ

        internal fun isPermanentDecryptFailure(err: Throwable): Boolean =
            err is PGPException ||
                err is GeneralSecurityException ||
                err is IllegalArgumentException ||
                err is EOFException

        internal fun buildContactPolicyPayload(
            recipientDropId: String,
            policy: String,
            userAlias: String,
            seq: Long? = null
        ): ByteArray = WireFormat.buildProfileUpdate(
            contactPolicy = policy,
            policyForDropId = recipientDropId,
            senderAlias = userAlias.ifBlank { null },
            recipientDropId = recipientDropId,
            seq = seq
        )

        internal fun decodeWireContent(wire: WireMessage?, rawPlainBytes: ByteArray): MessageContent {
            if (wire == null) {
                if (WireFormat.isStructuredEnvelope(rawPlainBytes)) {
                    return MessageContent.Text("⚠️ This message is not supported on your version of GhostKey.")
                }
                return MessageContent.Text(String(rawPlainBytes, Charsets.UTF_8))
            }
            return when {
                wire.isGroupInvite -> MessageContent.GroupInvite(
                    groupId = wire.groupId ?: "",
                    groupName = wire.groupName ?: "Encrypted Group",
                    groupDropId = wire.groupDropId ?: "",
                    groupReadToken = wire.groupReadToken ?: "",
                    sharedKey = wire.sharedKey ?: "",
                    members = wire.groupMembers.orEmpty()
                )
                wire.isIntroduction -> MessageContent.ContactIntro(
                    alias = wire.introAlias ?: "Peer",
                    dropId = wire.introDropId ?: "",
                    armoredKey = wire.introArmoredKey ?: "",
                    safetyCode = wire.introSafetyCode
                )
                wire.isProfileUpdate -> MessageContent.ProfileUpdate(
                    alias = wire.profileAlias,
                    avatarHash = wire.avatarHash,
                    avatarBytes = wire.avatarBase64?.let { runCatching { Base64.getDecoder().decode(it) }.getOrNull() }
                )
                wire.isGroupControl -> MessageContent.GroupControl(
                    groupId = wire.groupId ?: "",
                    action = wire.groupControlAction ?: "",
                    targetDropId = wire.groupControlTargetDropId,
                    newSharedKey = wire.groupControlNewKey
                )
                wire.isClearChat -> MessageContent.ClearChat
                wire.isReceipt -> MessageContent.DeliveryReceipt(
                    receiptMsgId = wire.receiptMsgId ?: "",
                    status = wire.receiptStatus ?: WireMessage.RECEIPT_STATUS_DELIVERED
                )
                wire.isContactRequest -> MessageContent.ContactRequest(
                    alias = wire.requestAlias ?: "Peer",
                    dropId = wire.requestDropId ?: "",
                    fingerprint = wire.requestFingerprint ?: "",
                    publicKeyArmored = wire.requestPublicKeyArmored ?: "",
                    avatarHash = wire.avatarHash,
                    avatarBase64 = wire.avatarBase64
                )
                wire.isPoll -> MessageContent.Poll(
                    question = wire.pollQuestion ?: "",
                    options = wire.pollOptions.orEmpty().map { (id, text) ->
                        MessageContent.PollOption(id, text)
                    },
                    pollId = wire.pollId ?: wire.msgId ?: ""
                )
                wire.isPollVote -> MessageContent.PollVote(
                    pollId = wire.pollId ?: "",
                    optionId = wire.pollOptionId ?: ""
                )
                wire.isReaction -> MessageContent.Reaction(
                    targetMsgId = wire.reactionTargetMsgId ?: "",
                    emoji = wire.reactionEmoji ?: ""
                )
                wire.isMedia -> {
                    val mimeType = wire.mimeType ?: "application/octet-stream"
                    val filename = wire.filename ?: "attachment"
                    val raw = runCatching { WireFormat.decodeMediaData(wire) }.getOrDefault(ByteArray(0))
                    when {
                        mimeType.startsWith("image/") -> MessageContent.ImageMedia(
                            mimeType, filename, raw, allowSave = wire.allowSave
                        )
                        mimeType.startsWith("audio/") -> MessageContent.AudioNote(
                            mimeType, filename, raw, MediaSanitizer.extractAudioDurationMs(raw), allowSave = wire.allowSave
                        )
                        else -> MessageContent.FileMedia(
                            mimeType, filename, raw.size, raw, allowSave = wire.allowSave
                        )
                    }
                }
                else -> MessageContent.Text(wire.text ?: String(rawPlainBytes, Charsets.UTF_8))
            }
        }
    }

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val outbox = Collections.synchronizedList(mutableListOf<OutboxItem>())
    private var outboxTotalBytes = 0L
    private val outboxFlushMutex = Mutex()
    @Volatile private var outboxGeneration = 0L
    private val seenNonces = Collections.synchronizedSet(LinkedHashSet<String>())
    private val persistedSeenHashes = LinkedHashMap<String, Long>()
    private val persistedSeqHashes = LinkedHashMap<String, Long>()
    private val antiReplayTracker = AntiReplayTracker(maxSeenIdsPerScope = 4096)
    private val contactRequestReplayTracker = AntiReplayTracker(
        maxSeenIdsPerScope = 256,
        maxScopes = 256,
        maxSenders = 256
    )
    private val sentCiphertextHashes = Collections.synchronizedSet(LinkedHashSet<String>())
    private val recordSourceUrls = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val fallbackSeqMap = HashMap<String, Long>()

    fun hydrateReplayCache() {
        val loaded = replayPersistence?.load() ?: return
        val now = nowMsProvider()
        synchronized(persistedSeenHashes) {
            persistedSeenHashes.clear()
            for ((hash, expiresAt) in loaded.seenHashes) {
                if (expiresAt > now) persistedSeenHashes[hash] = expiresAt
            }
            persistedSeqHashes.clear()
            persistedSeqHashes.putAll(loaded.highestSeqByHash)
        }
    }

    private fun isPersistedSeen(hash: String, nowMs: Long): Boolean {
        synchronized(persistedSeenHashes) {
            val expiresAt = persistedSeenHashes[hash] ?: return false
            if (expiresAt <= nowMs) {
                persistedSeenHashes.remove(hash)
                return false
            }
            return true
        }
    }

    private fun recordPersistedReplay(
        nonceHash: String?,
        msgIdHash: String?,
        seqKeyHash: String? = null,
        seq: Long? = null,
        nowMs: Long
    ) {
        val expiresAt = nowMs + REPLAY_PERSIST_WINDOW_MS
        val snapshot = synchronized(persistedSeenHashes) {
            val it = persistedSeenHashes.entries.iterator()
            while (it.hasNext()) {
                if (it.next().value <= nowMs) it.remove()
            }
            if (!nonceHash.isNullOrBlank()) persistedSeenHashes[nonceHash] = expiresAt
            if (!msgIdHash.isNullOrBlank()) persistedSeenHashes[msgIdHash] = expiresAt
            while (persistedSeenHashes.size > MAX_PERSISTED_SEEN_HASHES) {
                persistedSeenHashes.remove(persistedSeenHashes.entries.first().key)
            }
            if (!seqKeyHash.isNullOrBlank() && seq != null && seq > 0L) {
                val cur = persistedSeqHashes[seqKeyHash] ?: 0L
                if (seq > cur) persistedSeqHashes[seqKeyHash] = seq
            }
            PersistedReplayState(
                seenHashes = LinkedHashMap(persistedSeenHashes),
                highestSeqByHash = LinkedHashMap(persistedSeqHashes)
            )
        }
        replayPersistence?.save(snapshot)
    }

    @Synchronized
    private fun nextSeq(scope: String): Long {
        nextSeqProvider?.let { return it(scope) }
        val key = scope.ifBlank { "global" }
        val cur = fallbackSeqMap[key] ?: 0L
        val next = if (cur >= MAX_SAFE_SEQ) MAX_SAFE_SEQ else (cur + 1L).coerceAtLeast(1L)
        fallbackSeqMap[key] = next
        return next
    }

    private fun ackRecord(msgId: String, dropId: String, fromRelay: Boolean) {
        if (!fromRelay) return
        val sourceRelay = recordSourceUrls.remove(msgId)
        transport.torClient.ack(listOf(msgId), dropId = dropId, sourceRelayUrl = sourceRelay)
    }

    fun clearAllMessages(wipePersistedReplay: Boolean = false) {
        outboxGeneration++
        _messages.value.forEach { it.zeroOut() }
        _messages.value = emptyList()
        synchronized(outbox) {
            outbox.clear()
            outboxTotalBytes = 0L
        }
        synchronized(seenNonces) { seenNonces.clear() }
        antiReplayTracker.clear()
        contactRequestReplayTracker.clear()
        if (wipePersistedReplay) {
            synchronized(persistedSeenHashes) {
                persistedSeenHashes.clear()
                persistedSeqHashes.clear()
            }
            replayPersistence?.wipe()
        }
        synchronized(sentCiphertextHashes) { sentCiphertextHashes.clear() }
        recordSourceUrls.clear()
        synchronized(fallbackSeqMap) { fallbackSeqMap.clear() }
    }

    private fun ChatMessage.mediaByteSize(): Long = when (val c = content) {
        is MessageContent.ImageMedia -> c.imageBytes.size.toLong()
        is MessageContent.AudioNote -> c.audioBytes.size.toLong()
        is MessageContent.FileMedia -> c.dataBytes?.size?.toLong() ?: 0L
        is MessageContent.ProfileUpdate -> c.avatarBytes?.size?.toLong() ?: 0L
        else -> 0L
    }

    private fun appendBoundedMessage(msg: ChatMessage) {
        _messages.update { current ->
            val next = ArrayList<ChatMessage>(current.size + 1).apply {
                addAll(current)
                add(msg)
            }
            var mediaBytes = next.sumOf { it.mediaByteSize() }
            var startIdx = 0
            while ((next.size - startIdx > MAX_MESSAGES_IN_RAM || mediaBytes > MAX_MEDIA_RAM_BYTES) &&
                startIdx < next.size - 1
            ) {
                val evicted = next[startIdx]
                mediaBytes -= evicted.mediaByteSize()
                evicted.zeroOut()
                startIdx++
            }
            if (startIdx == 0) next else next.subList(startIdx, next.size).toList()
        }
    }

    fun clearChatMessages(chatId: String) {
        _messages.value.filter { it.chatId == chatId }.forEach { it.zeroOut() }
        _messages.update { list -> list.filterNot { it.chatId == chatId } }
    }

    fun deleteMessageById(messageId: String) {
        _messages.value.firstOrNull { it.id == messageId }?.zeroOut()
        _messages.update { list -> list.filterNot { it.id == messageId } }
    }

    fun reapExpiredMessages(now: Long = System.currentTimeMillis()): Boolean {
        val expired = _messages.value.filter { it.isExpired(now) }
        if (expired.isEmpty()) return false
        expired.forEach { it.zeroOut() }
        val expiredIds = expired.mapTo(HashSet(expired.size)) { it.id }
        _messages.update { list -> list.filterNot { it.id in expiredIds } }
        return true
    }

    private fun addBoundedUnique(set: MutableSet<String>, maxEntries: Int, id: String?): Boolean {
        if (id.isNullOrBlank()) return true
        synchronized(set) {
            if (!set.add(id)) return false
            if (set.size > maxEntries) set.remove(set.iterator().next())
            return true
        }
    }

    private fun rememberSentCiphertext(ciphertext: String) {
        addBoundedUnique(sentCiphertextHashes, MAX_SENT_CIPHERTEXT_HASHES, GhostKeyUtils.sha256Hex(ciphertext))
    }

    fun isOwnEcho(ciphertext: String): Boolean {
        val digest = GhostKeyUtils.sha256Hex(ciphertext)
        synchronized(sentCiphertextHashes) { return sentCiphertextHashes.contains(digest) }
    }

    fun insertPendingIncoming(record: EncryptedMessageRecord): ChatMessage? {
        if (isOwnEcho(record.ciphertext)) {
            transport.torClient.ack(listOf(record.id), dropId = record.dropId, sourceRelayUrl = record.sourceRelayUrl)
            return null
        }
        val existing = _messages.value.firstOrNull { it.id == record.id }
        if (existing != null) {
            if (existing.isDecrypted) {
                transport.torClient.ack(listOf(existing.id), dropId = record.dropId, sourceRelayUrl = record.sourceRelayUrl)
            }
            return null
        }
        if (!record.sourceRelayUrl.isNullOrBlank()) {
            recordSourceUrls[record.id] = record.sourceRelayUrl
        }
        val msg = ChatMessage(
            id = record.id,
            isOutgoing = false,
            content = MessageContent.Encrypted,
            ciphertext = record.ciphertext,
            timestamp = record.createdAt,
            chatId = record.dropId
        )
        appendBoundedMessage(msg)
        return msg
    }

    fun insertMeshIncoming(senderDropId: String, ciphertext: String): ChatMessage? {
        if (isOwnEcho(ciphertext)) return null
        val meshRecordId = "mesh-${GhostKeyUtils.sha256Hex("$senderDropId:$ciphertext").take(32)}"
        val existing = _messages.value.firstOrNull { it.id == meshRecordId }
        if (existing != null && existing.isDecrypted) return null
        if (existing != null) return null
        val incoming = ChatMessage(
            id = meshRecordId,
            isOutgoing = false,
            content = MessageContent.Encrypted,
            ciphertext = ciphertext,
            timestamp = System.currentTimeMillis(),
            chatId = senderDropId
        )
        appendBoundedMessage(incoming)
        return incoming
    }

    private data class DecryptedEnvelope(
        val plainBytes: ByteArray,
        val sigStatus: SignatureStatus,
        val signerFp: String?
    )

    private fun decryptEnvelope(
        msg: ChatMessage,
        myKeys: PgpKeyPairArmored,
        contacts: List<Contact>,
        contactRequests: List<ContactRequest>,
        allowUnverifiedMessages: Boolean,
        groups: List<GroupChat>
    ): DecryptedEnvelope {
        val candidateKeys = (contacts.map { it.publicKeyArmored } +
            groups.flatMap { it.members }.map { it.publicKeyArmored } +
            if (allowUnverifiedMessages) contactRequests.map { it.publicKeyArmored } else emptyList())
            .filter(String::isNotBlank)
            .distinct()
        val result = StandalonePgpEngine.decryptMulti(msg.ciphertext, myKeys.privateKeyArmored, candidateKeys)
        return DecryptedEnvelope(result.bytes, result.signatureStatus, result.signerFingerprint)
    }

    suspend fun decryptAndProcess(
        msg: ChatMessage,
        dropId: String,
        myKeys: PgpKeyPairArmored,
        contacts: List<Contact>,
        contactRequests: List<ContactRequest>,
        groups: List<GroupChat>,
        allowUnverifiedMessages: Boolean,
        fromRelay: Boolean,
        onGroupInviteReceived: (GroupChat) -> Unit = {},
        onProfileUpdated: (senderDropId: String, alias: String?, avatarBase64: String?, avatarHash: String?) -> Unit = { _, _, _, _ -> },
        onGroupControlReceived: (MessageContent.GroupControl, senderDropId: String?) -> Unit = { _, _ -> },
        onChatClearedByPeer: (senderDropId: String, alias: String) -> Unit = { _, _ -> },
        onContactRequestReceived: (ContactRequest) -> Unit = {},
        onContactPolicyReceived: (Contact, String) -> Unit = { _, _ -> },
        onKeyChangedDetected: (contactDropId: String) -> Unit = {},
        onSequenceAnomaly: (scope: String, gapCount: Long, seq: Long?) -> Unit = { _, _, _ -> }
    ): ChatMessage? = withContext(Dispatchers.Default) {
        val env = try {
            decryptEnvelope(msg, myKeys, contacts, contactRequests, allowUnverifiedMessages, groups)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _messages.update { list -> list.filterNot { it.id == msg.id } }
            if (isPermanentDecryptFailure(e)) {
                ackRecord(msg.id, dropId, fromRelay)
            }
            return@withContext null
        }

        try {
            val wire = WireFormat.parse(env.plainBytes)
            val matchedContact = env.signerFp?.let { fp -> contacts.find { it.fingerprint.equals(fp, ignoreCase = true) } }
            val matchedRequest = env.signerFp?.let { fp -> contactRequests.find { it.fingerprint.equals(fp, ignoreCase = true) } }
            // Group messages are delivered exclusively as individually encrypted, signed PGP
            // envelopes to each member's private mailbox. Never accept unsigned shared-key envelopes.
            val resolvedGroup = wire?.groupId?.let { id ->
                groups.find { g ->
                    g.id == id &&
                        env.sigStatus == SignatureStatus.VERIFIED &&
                        env.signerFp != null &&
                        g.members.any { m -> m.fingerprint.equals(env.signerFp, ignoreCase = true) }
                }
            }
            val matchedMember = resolvedGroup?.members?.firstOrNull { m ->
                env.signerFp != null && m.fingerprint.equals(env.signerFp, ignoreCase = true)
            }
            if (wire?.groupId != null && !wire.isGroupInvite && resolvedGroup == null) {
                _messages.update { list -> list.filterNot { it.id == msg.id } }
                ackRecord(msg.id, dropId, fromRelay)
                return@withContext null
            }

            // Enforce recipient binding when "to" is present (prevents surreptitious forwarding)
            val wireRecipient = wire?.recipientDropId
            if (wireRecipient != null) {
                val validRecipient = wireRecipient.equals(myKeys.dropId, ignoreCase = true) ||
                    (resolvedGroup != null && wireRecipient.equals(resolvedGroup.groupDropId, ignoreCase = true))
                if (!validRecipient) {
                    ackRecord(msg.id, dropId, fromRelay)
                    _messages.update { list -> list.filterNot { it.id == msg.id } }
                    return@withContext null
                }
            }

            // Reject stale/future-dated or undated v2 envelopes outside the relay TTL + clock-skew window
            val nowMs = nowMsProvider()
            val msgTs = wire?.timestamp
            if (wire != null && (msgTs == null || msgTs < nowMs - MAX_REPLAY_PAST_MS || msgTs > nowMs + MAX_REPLAY_FUTURE_MS)) {
                ackRecord(msg.id, dropId, fromRelay)
                _messages.update { list -> list.filterNot { it.id == msg.id } }
                return@withContext null
            }

            if (env.sigStatus == SignatureStatus.INVALID_SIGNATURE) {
                if (wire?.isIntroduction == true && !wire.introDropId.isNullOrBlank()) {
                    val existingIntro = contacts.find { it.dropId == wire.introDropId }
                    val introParsed = wire.introArmoredKey?.let {
                        runCatching { StandalonePgpEngine.parsePeerKey(it) }.getOrNull()
                    }
                    if (existingIntro != null && introParsed != null &&
                        !existingIntro.fingerprint.equals(introParsed.fingerprint, ignoreCase = true)
                    ) {
                        onKeyChangedDetected(existingIntro.dropId)
                    }
                } else if (!wire?.replyTo.isNullOrBlank()) {
                    val refTarget = _messages.value.firstOrNull {
                        it.wireMsgId != null && it.wireMsgId == wire?.replyTo
                    }
                    val pinned = refTarget?.let { target ->
                        contacts.find { !it.isSelfChat && !target.isGroup && it.dropId == target.chatId }
                    }
                    if (pinned != null) onKeyChangedDetected(pinned.dropId)
                }
            }

            val wireNonce = wire?.nonce
            val nonceHash = wireNonce?.let { ReplayStateCodec.hashNonce(it) }
            val nonceAlreadySeen = (wireNonce != null && synchronized(seenNonces) { seenNonces.contains(wireNonce) }) ||
                (nonceHash != null && isPersistedSeen(nonceHash, nowMs))
            if (nonceAlreadySeen) {
                ackRecord(msg.id, dropId, fromRelay)
                _messages.update { list -> list.filterNot { it.id == msg.id } }
                return@withContext null
            }

            if (wire != null && wire.isContactRequest) {
                val rawKey = wire.requestPublicKeyArmored
                val embedded = rawKey?.let { runCatching { StandalonePgpEngine.parsePeerKey(it) }.getOrNull() }
                val sigVerified = if (embedded != null &&
                    embedded.dropId == wire.requestDropId &&
                    embedded.fingerprint == wire.requestFingerprint &&
                    embedded.dropId != myKeys.dropId
                ) {
                    val check = runCatching {
                        StandalonePgpEngine.decryptMulti(
                            msg.ciphertext,
                            myKeys.privateKeyArmored,
                            listOf(embedded.publicKeyArmored)
                        )
                    }.getOrNull()
                    check?.signatureStatus == SignatureStatus.VERIFIED &&
                        check.signerFingerprint == embedded.fingerprint
                } else {
                    false
                }
                if (sigVerified && embedded != null) {
                    val embeddedDropId = embedded.dropId
                    if (embeddedDropId != null) {
                        val reqScope = "req:$embeddedDropId"
                        val reqMsgId = wire.msgId ?: wire.nonce
                            ?: "ct:${GhostKeyUtils.sha256Hex(msg.ciphertext).take(32)}"
                        val reqMsgHash = ReplayStateCodec.hashMsgId(reqScope, reqMsgId)
                        if (!isPersistedSeen(reqMsgHash, nowMs) &&
                            !contactRequestReplayTracker.hasSeen(reqScope, reqMsgId)
                        ) {
                            val reqReplay = contactRequestReplayTracker.record(
                                scope = reqScope,
                                senderId = embeddedDropId,
                                msgId = reqMsgId,
                                seq = wire.seq
                            )
                            if (reqReplay.accepted) {
                                addBoundedUnique(seenNonces, MAX_SEEN_IDS, wireNonce)
                                recordPersistedReplay(
                                    nonceHash = nonceHash,
                                    msgIdHash = reqMsgHash,
                                    seqKeyHash = ReplayStateCodec.hashSeqKey(reqScope, embeddedDropId),
                                    seq = wire.seq,
                                    nowMs = nowMs
                                )
                                onContactRequestReceived(
                                    ContactRequest(
                                        dropId = embeddedDropId,
                                        alias = wire.requestAlias ?: "Peer ${embedded.fingerprint.take(6)}",
                                        fingerprint = embedded.fingerprint,
                                        publicKeyArmored = embedded.publicKeyArmored,
                                        avatarBase64 = wire.avatarBase64,
                                        avatarHash = wire.avatarHash
                                    )
                                )
                            }
                        }
                    }
                }
                _messages.update { list -> list.filterNot { it.id == msg.id } }
                ackRecord(msg.id, dropId, fromRelay)
                return@withContext null
            }

            val isRequestMessage = wire == null && !WireFormat.isStructuredEnvelope(env.plainBytes) ||
                wire?.type == WireMessage.TYPE_TEXT || wire?.isMedia == true
            val isUnverifiedRequest = matchedContact == null && matchedRequest != null
            if (resolvedGroup == null && matchedContact == null &&
                (!allowUnverifiedMessages || !isUnverifiedRequest || !isRequestMessage)
            ) {
                _messages.update { list -> list.filterNot { it.id == msg.id } }
                ackRecord(msg.id, dropId, fromRelay)
                return@withContext null
            }

            val senderDrop = matchedContact?.dropId ?: matchedMember?.dropId ?: matchedRequest?.dropId ?: dropId
            val targetChatId = resolvedGroup?.id ?: senderDrop
            val replayScope = resolvedGroup?.let { "group:${it.id}" } ?: "direct:$targetChatId"
            val replaySender = matchedContact?.dropId ?: matchedMember?.dropId ?: matchedRequest?.dropId ?: replayScope
            val replayMsgId = wire?.msgId ?: wire?.nonce ?: "ct:${GhostKeyUtils.sha256Hex(msg.ciphertext).take(32)}"
            val replayMsgHash = ReplayStateCodec.hashMsgId(replayScope, replayMsgId)
            val replaySeqHash = ReplayStateCodec.hashSeqKey(replayScope, replaySender)
            if (isPersistedSeen(replayMsgHash, nowMs) || antiReplayTracker.hasSeen(replayScope, replayMsgId)) {
                ackRecord(msg.id, dropId, fromRelay)
                _messages.update { list -> list.filterNot { it.id == msg.id } }
                return@withContext null
            }

            val rawContent = decodeWireContent(wire, env.plainBytes)

            // Finalize replay state immediately before applying side effects so transient failures
            // earlier in decrypt/parse never poison the replay cache or drop the message.
            if (!addBoundedUnique(seenNonces, MAX_SEEN_IDS, wireNonce)) {
                ackRecord(msg.id, dropId, fromRelay)
                _messages.update { list -> list.filterNot { it.id == msg.id } }
                return@withContext null
            }
            val replayCheck = antiReplayTracker.record(
                scope = replayScope,
                senderId = replaySender,
                msgId = replayMsgId,
                seq = wire?.seq
            )
            if (!replayCheck.accepted) {
                ackRecord(msg.id, dropId, fromRelay)
                _messages.update { list -> list.filterNot { it.id == msg.id } }
                return@withContext null
            }
            recordPersistedReplay(nonceHash, replayMsgHash, replaySeqHash, wire?.seq, nowMs)
            if (replayCheck.gapCount > 0 || replayCheck.isOutOfOrder) {
                onSequenceAnomaly(replayScope, replayCheck.gapCount, wire?.seq)
            }

            if (wire?.isReceipt == true) {
                val targetReceiptMsgId = wire.receiptMsgId
                if (env.sigStatus == SignatureStatus.VERIFIED &&
                    matchedContact != null &&
                    !matchedContact.keyChangedWarning &&
                    wire.receiptStatus == WireMessage.RECEIPT_STATUS_DELIVERED &&
                    !targetReceiptMsgId.isNullOrBlank()
                ) {
                    _messages.update { list ->
                        list.map { item ->
                            if (item.isOutgoing &&
                                item.chatId == matchedContact.dropId &&
                                (item.wireMsgId == targetReceiptMsgId || item.id == targetReceiptMsgId)
                            ) {
                                item.copy(deliveryState = DeliveryState.DELIVERED_E2EE)
                            } else {
                                item
                            }
                        }
                    }
                }
                _messages.update { list -> list.filterNot { it.id == msg.id } }
                ackRecord(msg.id, dropId, fromRelay)
                return@withContext null
            }

            if (env.sigStatus == SignatureStatus.VERIFIED &&
                matchedContact != null && wire?.contactPolicy != null &&
                wire.policyForDropId == myKeys.dropId
            ) {
                onContactPolicyReceived(matchedContact, wire.contactPolicy)
            }
            val isPolicyOnlyUpdate = wire?.isProfileUpdate == true &&
                wire.contactPolicy != null && wire.profileAlias == null &&
                wire.avatarHash == null && wire.avatarBase64 == null && !wire.avatarCleared
            if (isPolicyOnlyUpdate) {
                _messages.update { list -> list.filterNot { it.id == msg.id } }
                ackRecord(msg.id, dropId, fromRelay)
                return@withContext null
            }

            if (rawContent is MessageContent.ClearChat) {
                if (matchedContact != null && env.sigStatus == SignatureStatus.VERIFIED) {
                    clearChatMessages(matchedContact.dropId)
                    onChatClearedByPeer(matchedContact.dropId, matchedContact.alias)
                }
                _messages.update { list -> list.filterNot { it.id == msg.id } }
                ackRecord(msg.id, dropId, fromRelay)
                return@withContext null
            }

            if (!isUnverifiedRequest && env.sigStatus == SignatureStatus.VERIFIED) {
                dispatchSpecialContent(
                    content = rawContent,
                    wire = wire,
                    senderDrop = senderDrop,
                    myDropId = myKeys.dropId,
                    verifiedContactDrop = matchedContact?.dropId,
                    verifiedGroupMemberDrop = matchedMember?.dropId,
                    onGroupInviteReceived = onGroupInviteReceived,
                    onProfileUpdated = onProfileUpdated,
                    onGroupControlReceived = onGroupControlReceived
                )
            }

            val content = if (rawContent is MessageContent.ProfileUpdate) {
                rawContent.avatarBytes?.fill(0)
                rawContent.copy(avatarBytes = null)
            } else {
                rawContent
            }

            val wireTtl = wire?.ttlSeconds
            val expiresAt = if (wireTtl != null && wireTtl > 0) nowMs + (wireTtl * 1000L) else null
            val resolvedSenderAlias = if (resolvedGroup != null) {
                matchedMember?.alias ?: matchedContact?.alias
            } else {
                matchedContact?.alias
                    ?: wire?.senderAlias?.let { GhostKeyUtils.sanitizeAlias(it) }?.ifBlank { null }
            }
            val decrypted = msg.copy(
                content = content,
                ciphertext = "",
                signatureStatus = env.sigStatus,
                signerFingerprint = env.signerFp,
                chatId = targetChatId,
                groupId = resolvedGroup?.id,
                isGroup = resolvedGroup != null,
                isUnverifiedRequest = isUnverifiedRequest,
                senderAlias = resolvedSenderAlias,
                replyToId = wire?.replyTo,
                wireMsgId = wire?.msgId,
                expiresAt = expiresAt,
                ttlSeconds = wireTtl
            )

            var updated = false
            _messages.update { list ->
                val idx = list.indexOfFirst { it.id == msg.id }
                if (idx == -1) list else {
                    updated = true
                    list.toMutableList().apply { set(idx, decrypted) }
                }
            }
            if (updated) {
                ackRecord(msg.id, dropId, fromRelay)
                val receiptsEnabled = e2eeReceiptsEnabledProvider?.invoke() ?: true
                val targetWireId = wire?.msgId
                val receiptWorthy = wire != null &&
                    wire.type in setOf(
                        WireMessage.TYPE_TEXT,
                        WireMessage.TYPE_MEDIA,
                        WireMessage.TYPE_POLL,
                        WireMessage.TYPE_GROUP_INVITE,
                        WireMessage.TYPE_INTRODUCTION
                    ) &&
                    !targetWireId.isNullOrBlank()
                if (receiptsEnabled &&
                    resolvedGroup == null &&
                    matchedContact != null &&
                    !matchedContact.isSelfChat &&
                    matchedContact.dropId != myKeys.dropId &&
                    !matchedContact.outgoingRequestPending &&
                    !matchedContact.keyChangedWarning &&
                    !isUnverifiedRequest &&
                    env.sigStatus == SignatureStatus.VERIFIED &&
                    receiptWorthy &&
                    targetWireId != null
                ) {
                    val receiptBytes = WireFormat.buildDeliveryReceipt(
                        receiptMsgId = targetWireId,
                        receiptStatus = WireMessage.RECEIPT_STATUS_DELIVERED,
                        recipientDropId = matchedContact.dropId,
                        seq = nextSeq(matchedContact.dropId)
                    )
                    runCatching {
                        val receiptCt = StandalonePgpEngine.encrypt(
                            receiptBytes,
                            matchedContact.publicKeyArmored,
                            myKeys.privateKeyArmored
                        )
                        rememberSentCiphertext(receiptCt)
                        transport.sendEncryptedDirect(matchedContact.dropId, receiptCt)
                    }
                }
            }
            if (updated) decrypted else null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Do NOT ACK non-decrypt/transient errors so the relay can redeliver.
            _messages.update { list -> list.filterNot { it.id == msg.id } }
            null
        }
    }

    private fun dispatchSpecialContent(
        content: MessageContent,
        wire: WireMessage?,
        senderDrop: String,
        myDropId: String,
        verifiedContactDrop: String?,
        verifiedGroupMemberDrop: String?,
        onGroupInviteReceived: (GroupChat) -> Unit,
        onProfileUpdated: (senderDropId: String, alias: String?, avatarBase64: String?, avatarHash: String?) -> Unit,
        onGroupControlReceived: (MessageContent.GroupControl, senderDropId: String?) -> Unit
    ) {
        when (content) {
            is MessageContent.GroupInvite -> {
                if (verifiedContactDrop != null) {
                    onGroupInviteReceived(
                        GroupChat(
                            id = content.groupId,
                            name = content.groupName,
                            groupDropId = content.groupDropId,
                            groupReadToken = content.groupReadToken,
                            sharedKeyBase64 = content.sharedKey,
                            members = content.members
                                .filter { it.dropId != myDropId }
                                .distinctBy { it.dropId },
                            createdAt = System.currentTimeMillis()
                        )
                    )
                }
            }
            is MessageContent.ProfileUpdate -> {
                if (verifiedContactDrop != null) {
                    val nextAvatarB64 = if (wire?.avatarCleared == true) "" else wire?.avatarBase64
                    val nextAvatarHash = if (wire?.avatarCleared == true) "" else content.avatarHash
                    onProfileUpdated(verifiedContactDrop, content.alias, nextAvatarB64, nextAvatarHash)
                }
            }
            is MessageContent.GroupControl -> {
                val authorizedSender = verifiedGroupMemberDrop ?: verifiedContactDrop
                if (authorizedSender != null) {
                    onGroupControlReceived(content, authorizedSender)
                }
            }
            else -> Unit
        }
    }

    suspend fun sendText(
        target: ChatTarget,
        text: String,
        myKeys: PgpKeyPairArmored,
        userAlias: String,
        replyToId: String? = null
    ): Result<DeliveryState> = withContext(Dispatchers.Default) {
        if (text.isBlank()) return@withContext Result.success(DeliveryState.NONE)
        val ttl = (target as? ChatTarget.Direct)?.contact?.disappearingTtlSeconds
        val groupId = (target as? ChatTarget.Group)?.group?.id
        val seqScope = groupId?.let { "group:$it" } ?: target.recipientDropId()
        val msgId = WireFormat.randomHex16()
        val payload = WireFormat.buildText(
            text = text,
            senderAlias = userAlias,
            groupId = groupId,
            ttlSeconds = ttl,
            replyTo = replyToId,
            msgId = msgId,
            recipientDropId = target.recipientDropId(),
            seq = nextSeq(seqScope)
        )
        sendBuiltPayload(target, payload, MessageContent.Text(text), myKeys, userAlias, msgId, replyToId, ttl)
    }

    suspend fun sendPoll(
        target: ChatTarget,
        question: String,
        optionTexts: List<String>,
        myKeys: PgpKeyPairArmored,
        userAlias: String
    ): Result<DeliveryState> = withContext(Dispatchers.Default) {
        val ttl = (target as? ChatTarget.Direct)?.contact?.disappearingTtlSeconds
        val groupId = (target as? ChatTarget.Group)?.group?.id
        val seqScope = groupId?.let { "group:$it" } ?: target.recipientDropId()
        val pollId = WireFormat.randomHex16()
        val options = optionTexts.map { MessageContent.PollOption(WireFormat.randomHex16(), it.trim()) }
        val payload = runCatching {
            WireFormat.buildPoll(
                question,
                options.map { it.id to it.text },
                userAlias,
                groupId,
                ttl,
                pollId,
                recipientDropId = target.recipientDropId(),
                seq = nextSeq(seqScope)
            )
        }.getOrElse { return@withContext Result.failure(it) }
        sendBuiltPayload(
            target = target,
            payload = payload,
            content = MessageContent.Poll(question.trim(), options, pollId),
            myKeys = myKeys,
            userAlias = userAlias,
            msgId = pollId,
            ttlSeconds = ttl
        )
    }

    suspend fun sendPollVote(
        target: ChatTarget,
        pollId: String,
        optionId: String,
        myKeys: PgpKeyPairArmored,
        userAlias: String
    ): Result<DeliveryState> = withContext(Dispatchers.Default) {
        val ttl = (target as? ChatTarget.Direct)?.contact?.disappearingTtlSeconds
        val groupId = (target as? ChatTarget.Group)?.group?.id
        val seqScope = groupId?.let { "group:$it" } ?: target.recipientDropId()
        val msgId = WireFormat.randomHex16()
        val payload = runCatching {
            WireFormat.buildPollVote(
                pollId,
                optionId,
                userAlias,
                groupId,
                ttl,
                msgId,
                recipientDropId = target.recipientDropId(),
                seq = nextSeq(seqScope)
            )
        }.getOrElse { return@withContext Result.failure(it) }
        sendBuiltPayload(
            target = target,
            payload = payload,
            content = MessageContent.PollVote(pollId, optionId),
            myKeys = myKeys,
            userAlias = userAlias,
            msgId = msgId,
            ttlSeconds = ttl
        )
    }

    suspend fun sendReaction(
        target: ChatTarget,
        targetMsgId: String,
        emoji: String,
        myKeys: PgpKeyPairArmored,
        userAlias: String
    ): Result<DeliveryState> = withContext(Dispatchers.Default) {
        val ttl = (target as? ChatTarget.Direct)?.contact?.disappearingTtlSeconds
        val groupId = (target as? ChatTarget.Group)?.group?.id
        val seqScope = groupId?.let { "group:$it" } ?: target.recipientDropId()
        val msgId = WireFormat.randomHex16()
        val payload = runCatching {
            WireFormat.buildReaction(
                targetMsgId,
                emoji,
                userAlias,
                groupId,
                ttl,
                msgId,
                recipientDropId = target.recipientDropId(),
                seq = nextSeq(seqScope)
            )
        }.getOrElse { return@withContext Result.failure(it) }
        sendBuiltPayload(
            target = target,
            payload = payload,
            content = MessageContent.Reaction(targetMsgId.trim(), emoji.trim()),
            myKeys = myKeys,
            userAlias = userAlias,
            msgId = msgId,
            ttlSeconds = ttl
        )
    }

    private data class PreparedMedia(
        val mimeType: String,
        val filename: String,
        val bytes: ByteArray,
        val content: MessageContent
    )

    suspend fun sendMediaUri(
        target: ChatTarget,
        uri: Uri,
        myKeys: PgpKeyPairArmored,
        userAlias: String,
        allowSave: Boolean = false
    ): Result<DeliveryState> {
        val temporaryFile = uri.takeIf { it.scheme == "file" }?.path?.let(::File)
        val loaded = withContext(Dispatchers.IO) {
            try {
                val input = contentResolver.openInputStream(uri)
                    ?: return@withContext Result.failure<Triple<String, String, ByteArray>>(
                        IllegalArgumentException("Unable to open attachment")
                    )
                val bytes = input.use {
                    GhostKeyUtils.readStreamLimited(it, MAX_ATTACHMENT_BYTES)
                } ?: return@withContext Result.failure<Triple<String, String, ByteArray>>(
                    IllegalArgumentException("File exceeds 15 MB limit")
                )
                val name = queryFilename(uri) ?: temporaryFile?.name ?: "attachment"
                val extension = name.substringAfterLast('.', "").lowercase()
                val mime = contentResolver.getType(uri)
                    ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
                    ?: "application/octet-stream"
                Result.success(Triple(mime, name, bytes))
            } finally {
                if (temporaryFile != null && appContext != null && isCameraCacheFile(appContext, temporaryFile)) {
                    shredAndDeleteFile(temporaryFile)
                }
            }
        }
        val (origMime, origName, origBytes) = loaded.getOrElse { return Result.failure(it) }

        return withContext(Dispatchers.Default) {
            val ttl = (target as? ChatTarget.Direct)?.contact?.disappearingTtlSeconds
            val groupId = (target as? ChatTarget.Group)?.group?.id
            val seqScope = groupId?.let { "group:$it" } ?: target.recipientDropId()
            val msgId = WireFormat.randomHex16()
            val prepared = prepareOutgoingMedia(origMime, origName, origBytes, allowSave)
                .getOrElse { return@withContext Result.failure(it) }
            val payload = WireFormat.buildMedia(
                mimeType = prepared.mimeType,
                filename = prepared.filename,
                bytes = prepared.bytes,
                senderAlias = userAlias,
                groupId = groupId,
                ttlSeconds = ttl,
                msgId = msgId,
                recipientDropId = target.recipientDropId(),
                seq = nextSeq(seqScope),
                allowSave = allowSave
            )
            sendBuiltPayload(target, payload, prepared.content, myKeys, userAlias, msgId, ttlSeconds = ttl)
        }
    }

    private fun prepareOutgoingMedia(
        origMime: String,
        origName: String,
        origBytes: ByteArray,
        allowSave: Boolean = false
    ): Result<PreparedMedia> {
        val detectedImgMime = if (origMime.isBlank() || origMime == "application/octet-stream") {
            MediaSanitizer.detectImageMimeType(origBytes)
        } else {
            null
        }
        val effectiveMime = detectedImgMime ?: origMime
        return when {
            effectiveMime.startsWith("image/") -> {
                val sanitized = MediaSanitizer.sanitizeImage(origBytes)
                origBytes.fill(0)
                if (sanitized == null) {
                    Result.failure(IllegalArgumentException("Image could not be decoded or sanitized"))
                } else {
                    val safeName = "photo.webp"
                    Result.success(
                        PreparedMedia(
                            sanitized.mimeType,
                            safeName,
                            sanitized.bytes,
                            MessageContent.ImageMedia(
                                sanitized.mimeType,
                                safeName,
                                sanitized.bytes,
                                sanitized.width,
                                sanitized.height,
                                allowSave = allowSave
                            )
                        )
                    )
                }
            }
            effectiveMime.startsWith("audio/") -> {
                val ext = origName.substringAfterLast('.', "").lowercase()
                    .takeIf { it in setOf("ogg", "m4a", "mp3", "wav", "aac", "opus", "flac") }
                    ?: if (effectiveMime.contains("mp4") || effectiveMime.contains("m4a")) "m4a" else "ogg"
                val safeName = "voice.$ext"
                val duration = MediaSanitizer.extractAudioDurationMs(origBytes)
                Result.success(
                    PreparedMedia(
                        effectiveMime,
                        safeName,
                        origBytes,
                        MessageContent.AudioNote(effectiveMime, safeName, origBytes, duration, allowSave = allowSave)
                    )
                )
            }
            effectiveMime.startsWith("video/") -> {
                val ext = origName.substringAfterLast('.', "").lowercase()
                    .takeIf { it in setOf("mp4", "mov", "webm", "mkv", "3gp") } ?: "mp4"
                val safeName = "video.$ext"
                Result.success(
                    PreparedMedia(
                        effectiveMime,
                        safeName,
                        origBytes,
                        MessageContent.FileMedia(effectiveMime, safeName, origBytes.size, origBytes, allowSave = allowSave)
                    )
                )
            }
            else -> Result.success(
                PreparedMedia(
                    effectiveMime,
                    origName,
                    origBytes,
                    MessageContent.FileMedia(effectiveMime, origName, origBytes.size, origBytes, allowSave = allowSave)
                )
            )
        }
    }

    suspend fun sendAudioNote(
        target: ChatTarget,
        result: AudioRecordResult,
        myKeys: PgpKeyPairArmored,
        userAlias: String,
        allowSave: Boolean = false
    ): Result<DeliveryState> = withContext(Dispatchers.Default) {
        val ttl = (target as? ChatTarget.Direct)?.contact?.disappearingTtlSeconds
        val groupId = (target as? ChatTarget.Group)?.group?.id
        val seqScope = groupId?.let { "group:$it" } ?: target.recipientDropId()
        val msgId = WireFormat.randomHex16()
        val safeName = if (result.mimeType.contains("mp4")) "voice.m4a" else "voice.ogg"
        val payload = WireFormat.buildMedia(
            mimeType = result.mimeType,
            filename = safeName,
            bytes = result.bytes,
            senderAlias = userAlias,
            groupId = groupId,
            ttlSeconds = ttl,
            msgId = msgId,
            recipientDropId = target.recipientDropId(),
            seq = nextSeq(seqScope),
            allowSave = allowSave
        )
        sendBuiltPayload(
            target,
            payload,
            MessageContent.AudioNote(result.mimeType, safeName, result.bytes, result.durationMs, allowSave = allowSave),
            myKeys,
            userAlias,
            msgId,
            ttlSeconds = ttl
        )
    }

    suspend fun sendContactIntroduction(
        targetContact: Contact,
        contactToIntroduce: Contact,
        myKeys: PgpKeyPairArmored,
        userAlias: String
    ): Result<DeliveryState> = withContext(Dispatchers.Default) {
        val msgId = WireFormat.randomHex16()
        val wireBytes = WireFormat.buildIntroduction(
            introAlias = contactToIntroduce.alias,
            introDropId = contactToIntroduce.dropId,
            introArmoredKey = contactToIntroduce.publicKeyArmored,
            introSafetyCode = contactToIntroduce.safetyCode,
            senderAlias = userAlias,
            msgId = msgId,
            recipientDropId = targetContact.dropId,
            seq = nextSeq(targetContact.dropId)
        )
        sendBuiltPayload(
            target = ChatTarget.Direct(targetContact),
            payload = wireBytes,
            content = MessageContent.ContactIntro(
                contactToIntroduce.alias, contactToIntroduce.dropId, contactToIntroduce.publicKeyArmored, contactToIntroduce.safetyCode
            ),
            myKeys = myKeys,
            userAlias = userAlias,
            msgId = msgId,
            ttlSeconds = targetContact.disappearingTtlSeconds
        )
    }

    suspend fun broadcastProfileUpdate(
        contacts: List<Contact>,
        myKeys: PgpKeyPairArmored,
        userAlias: String,
        avatarBase64: String?,
        avatarHash: String?
    ) = withContext(Dispatchers.Default) {
        for (contact in contacts) {
            val payload = WireFormat.buildProfileUpdate(
                profileAlias = userAlias,
                avatarBase64 = avatarBase64,
                avatarHash = avatarHash,
                senderAlias = userAlias,
                recipientDropId = contact.dropId,
                seq = nextSeq(contact.dropId)
            )
            runCatching { encryptAndSendDirect(contact.dropId, contact.publicKeyArmored, payload, myKeys) }
        }
    }

    suspend fun sendClearChat(
        contact: Contact,
        myKeys: PgpKeyPairArmored,
        userAlias: String
    ): Result<DeliveryState> = withContext(Dispatchers.Default) {
        clearChatMessages(contact.dropId)
        val payload = WireFormat.buildClearChat(
            senderAlias = userAlias,
            recipientDropId = contact.dropId,
            seq = nextSeq(contact.dropId)
        )
        runCatching {
            val (_, sendRes) = encryptAndSendDirect(contact.dropId, contact.publicKeyArmored, payload, myKeys)
            sendRes.getOrThrow()
        }
    }

    suspend fun sendGroupControl(
        group: GroupChat,
        action: String,
        targetDropId: String? = null,
        newSharedKey: String? = null,
        myKeys: PgpKeyPairArmored? = null,
        userAlias: String
    ) = withContext(Dispatchers.Default) {
        val payload = WireFormat.buildGroupControl(
            groupId = group.id,
            action = action,
            targetDropId = targetDropId,
            newSharedKey = newSharedKey,
            senderAlias = userAlias,
            recipientDropId = group.groupDropId,
            seq = nextSeq("group:${group.id}")
        )
        if (group.members.isNotEmpty() && myKeys != null) {
            for (member in group.members) {
                runCatching { encryptAndSendDirect(member.dropId, member.publicKeyArmored, payload, myKeys) }
            }
        }
    }

    suspend fun inviteMembersToGroup(group: GroupChat, myKeys: PgpKeyPairArmored, userAlias: String) =
        withContext(Dispatchers.Default) {
            val selfMember = GroupMember(
                dropId = myKeys.dropId,
                alias = userAlias.ifBlank { "Peer ${myKeys.fingerprint.take(6)}" },
                publicKeyArmored = myKeys.publicKeyArmored,
                fingerprint = myKeys.fingerprint
            )
            val fullRoster = (listOf(selfMember) + group.members).distinctBy { it.dropId }
            for (member in group.members) {
                val invitePayload = WireFormat.buildGroupInvite(
                    groupId = group.id,
                    groupName = group.name,
                    groupDropId = group.groupDropId,
                    groupReadToken = group.groupReadToken,
                    sharedKey = group.sharedKeyBase64,
                    members = fullRoster.filter { it.dropId != member.dropId },
                    senderAlias = userAlias,
                    recipientDropId = member.dropId,
                    seq = nextSeq(member.dropId)
                )
                runCatching { encryptAndSendDirect(member.dropId, member.publicKeyArmored, invitePayload, myKeys) }
            }
        }

    suspend fun sendContactRequest(
        peer: Contact,
        myKeys: PgpKeyPairArmored,
        userAlias: String,
        avatarBase64: String?,
        avatarHash: String?
    ): Result<DeliveryState> = withContext(Dispatchers.Default) {
        val payload = WireFormat.buildContactRequest(
            alias = userAlias.ifBlank { "Peer ${myKeys.fingerprint.take(6)}" },
            dropId = myKeys.dropId,
            fingerprint = myKeys.fingerprint,
            publicKeyArmored = myKeys.publicKeyArmored,
            avatarBase64 = avatarBase64,
            avatarHash = avatarHash,
            senderAlias = userAlias.ifBlank { null },
            recipientDropId = peer.dropId,
            seq = nextSeq(peer.dropId)
        )
        runCatching {
            val (_, delivery) = encryptAndSendDirect(peer.dropId, peer.publicKeyArmored, payload, myKeys)
            delivery.getOrThrow()
        }
    }

    suspend fun sendContactPolicy(
        recipientDropId: String,
        recipientPublicKey: String,
        myKeys: PgpKeyPairArmored,
        policy: String,
        userAlias: String
    ): Result<DeliveryState> = withContext(Dispatchers.Default) {
        val payload = buildContactPolicyPayload(
            recipientDropId = recipientDropId,
            policy = policy,
            userAlias = userAlias,
            seq = nextSeq(recipientDropId)
        )
        runCatching {
            val (_, delivery) = encryptAndSendDirect(
                recipientDropId,
                recipientPublicKey,
                payload,
                myKeys
            )
            delivery.getOrThrow()
        }
    }

    private suspend fun encryptAndSendDirect(
        recipientDropId: String,
        recipientPubKey: String,
        payload: ByteArray,
        myKeys: PgpKeyPairArmored
    ): Pair<String, Result<DeliveryState>> {
        val ciphertext = StandalonePgpEngine.encrypt(payload, recipientPubKey, myKeys.privateKeyArmored)
        rememberSentCiphertext(ciphertext)
        return ciphertext to transport.sendEncryptedDirect(recipientDropId, ciphertext)
    }

    suspend fun flushOutbox() = withContext(Dispatchers.IO) {
        outboxFlushMutex.withLock {
            val gen = outboxGeneration
            val snapshot = synchronized(outbox) { outbox.toList() }
            for (item in snapshot) {
                if (gen != outboxGeneration) return@withLock
                val res = if (item.isGroup) {
                    transport.sendEncryptedGroup(item.recipientDropId, item.ciphertext)
                } else {
                    transport.sendEncryptedDirect(item.recipientDropId, item.ciphertext)
                }
                if (gen != outboxGeneration) return@withLock
                val newState = res.getOrNull() ?: continue
                synchronized(outbox) {
                    val iterator = outbox.iterator()
                    while (iterator.hasNext()) {
                        val cur = iterator.next()
                        if (cur.msgId == item.msgId && cur.recipientDropId == item.recipientDropId) {
                            outboxTotalBytes = (outboxTotalBytes - cur.ciphertext.length).coerceAtLeast(0L)
                            iterator.remove()
                        }
                    }
                }
                _messages.update { list -> list.map { if (it.id == item.msgId) it.copy(deliveryState = newState) else it } }
            }
        }
    }

    private suspend fun sendBuiltPayload(
        target: ChatTarget,
        payload: ByteArray,
        content: MessageContent,
        myKeys: PgpKeyPairArmored,
        userAlias: String,
        msgId: String,
        replyToId: String? = null,
        ttlSeconds: Long? = null
    ): Result<DeliveryState> {
        val isGroup = target is ChatTarget.Group
        val recipientDrop = when (target) {
            is ChatTarget.Group -> target.group.groupDropId
            is ChatTarget.Direct -> target.contact.dropId
        }
        val groupId = (target as? ChatTarget.Group)?.group?.id
        val chatId = groupId ?: (target as ChatTarget.Direct).contact.dropId
        val expires = if (ttlSeconds != null && ttlSeconds > 0) System.currentTimeMillis() + (ttlSeconds * 1000L) else null

        // Optimistic UI insert: render immediately in chat with QUEUED (⏳) before Tor round-trip
        val pendingMsg = ChatMessage(
            id = msgId,
            isOutgoing = true,
            content = content,
            ciphertext = "",
            timestamp = System.currentTimeMillis(),
            deliveryState = DeliveryState.QUEUED,
            chatId = chatId,
            groupId = groupId,
            isGroup = isGroup,
            senderAlias = userAlias,
            signatureStatus = SignatureStatus.VERIFIED,
            signerFingerprint = myKeys.fingerprint,
            replyToId = replyToId,
            wireMsgId = msgId,
            expiresAt = expires,
            ttlSeconds = ttlSeconds
        )
        appendBoundedMessage(pendingMsg)

        if (target is ChatTarget.Group) {
            return sendGroupFanout(target.group, payload, myKeys, msgId)
        }

        val directTarget = target as ChatTarget.Direct
        val ciphertext = try {
            StandalonePgpEngine.encrypt(payload, directTarget.contact.publicKeyArmored, myKeys.privateKeyArmored)
                .also { rememberSentCiphertext(it) }
        } catch (e: Exception) {
            _messages.update { list -> list.map { if (it.id == msgId) it.copy(deliveryState = DeliveryState.FAILED) else it } }
            return Result.failure(e)
        }

        val deliveryResult = transport.sendEncryptedDirect(recipientDrop, ciphertext)
        val finalState = deliveryResult.getOrElse {
            if (enqueueOutbox(OutboxItem(msgId, false, recipientDrop, ciphertext))) DeliveryState.QUEUED else DeliveryState.FAILED
        }
        _messages.update { list -> list.map { if (it.id == msgId) it.copy(deliveryState = finalState) else it } }
        return if (deliveryResult.isSuccess) Result.success(finalState) else deliveryResult
    }

    /**
     * Fan out a separately encrypted and signed copy to every member's private mailbox.
     * A shared mailbox cannot provide per-member delivery: the first ACK would otherwise remove
     * the message for everyone else.
     */
    private suspend fun sendGroupFanout(
        group: GroupChat,
        payload: ByteArray,
        myKeys: PgpKeyPairArmored,
        msgId: String
    ): Result<DeliveryState> {
        if (group.members.isEmpty()) {
            _messages.update { list -> list.map { if (it.id == msgId) it.copy(deliveryState = DeliveryState.FAILED) else it } }
            return Result.failure(IllegalStateException("Cannot send group message without verified member keys"))
        }

        var queued = false
        var firstFailure: Throwable? = null
        for (member in group.members) {
            val ciphertext = try {
                StandalonePgpEngine.encrypt(payload, member.publicKeyArmored, myKeys.privateKeyArmored)
                    .also { rememberSentCiphertext(it) }
            } catch (e: Exception) {
                firstFailure = firstFailure ?: e
                continue
            }
            val sent = transport.sendEncryptedDirect(member.dropId, ciphertext)
            if (sent.isFailure) {
                queued = enqueueOutbox(OutboxItem(msgId, false, member.dropId, ciphertext)) || queued
                firstFailure = firstFailure ?: sent.exceptionOrNull()
            }
        }

        val state = if (queued) DeliveryState.QUEUED else DeliveryState.SENT_RELAY
        _messages.update { list -> list.map { if (it.id == msgId) it.copy(deliveryState = state) else it } }
        return if (firstFailure == null || queued) Result.success(state) else Result.failure(firstFailure!!)
    }

    private fun enqueueOutbox(item: OutboxItem): Boolean {
        val itemBytes = item.ciphertext.length.toLong()
        if (itemBytes > MAX_OUTBOX_BYTES) return false
        synchronized(outbox) {
            while ((outbox.size >= MAX_OUTBOX_SIZE || outboxTotalBytes + itemBytes > MAX_OUTBOX_BYTES) && outbox.isNotEmpty()) {
                val removed = outbox.removeAt(0)
                outboxTotalBytes = (outboxTotalBytes - removed.ciphertext.length).coerceAtLeast(0L)
            }
            outbox.add(item)
            outboxTotalBytes += itemBytes
        }
        return true
    }

    fun formatFriendlySendError(err: Throwable): String {
        val reason = when ((err as? RelayHttpException)?.code) {
            429 -> "rate limit reached, try again shortly"
            503 -> "the relay is at capacity"
            413 -> "message is too large for the relay"
            else -> err.message
        }
        return "Queued/Send note: $reason"
    }

    fun buildChatSummaries(
        contacts: List<Contact>,
        groups: List<GroupChat>,
        allMessages: List<ChatMessage>,
        lastReadByChat: Map<String, Long> = emptyMap()
    ): List<ChatSummary> {
        val list = ArrayList<ChatSummary>(groups.size + contacts.size)
        val knownChatIds = HashSet<String>(groups.size * 2 + contacts.size)
        val messagesByChat = allMessages.groupBy { it.chatId }

        fun countUnread(chatId: String): Int {
            val lastRead = lastReadByChat[chatId] ?: 0L
            return messagesByChat[chatId].orEmpty().count {
                !it.isOutgoing && !it.isAuxiliaryEvent && it.timestamp > lastRead
            }
        }

        for (g in groups) {
            knownChatIds.add(g.id)
            knownChatIds.add(g.groupDropId)
            val lastMsg = messagesByChat[g.id].orEmpty().lastOrNull { !it.isAuxiliaryEvent }
            list.add(
                ChatSummary(
                    chatId = g.id,
                    title = g.name,
                    subtitle = "${g.members.size} members",
                    isGroup = true,
                    lastMessageText = lastMsg?.previewText("Group session ready") ?: "Group session ready",
                    lastMessageTime = lastMsg?.timestamp ?: g.createdAt,
                    unreadCount = countUnread(g.id),
                    avatarLetter = g.name.take(1),
                    isPinned = g.isPinned,
                    isMuted = g.isMuted,
                    isArchived = g.isArchived
                )
            )
        }

        for (c in contacts) {
            knownChatIds.add(c.dropId)
            val lastMsg = messagesByChat[c.dropId].orEmpty().lastOrNull { !it.isAuxiliaryEvent }
            list.add(
                ChatSummary(
                    chatId = c.dropId,
                    title = if (c.isSelfChat) "Saved Messages" else c.alias,
                    subtitle = "Peer ${c.fingerprint.take(8)}",
                    isGroup = false,
                    lastMessageText = lastMsg?.previewText("Direct E2EE session")
                        ?: if (c.isSelfChat) "Private notes" else "Direct E2EE session",
                    lastMessageTime = lastMsg?.timestamp ?: c.addedAt,
                    unreadCount = countUnread(c.dropId),
                    avatarLetter = c.alias.take(1),
                    avatarBase64 = c.avatarBase64,
                    isVerified = c.isVerified,
                    keyChangedWarning = c.keyChangedWarning,
                    isPinned = c.isPinned,
                    isMuted = c.isMuted,
                    isArchived = c.isArchived,
                    isSelfChat = c.isSelfChat,
                    isOutgoingRequestPending = c.outgoingRequestPending
                )
            )
        }

        for ((cid, chatMsgs) in messagesByChat) {
            if (cid in knownChatIds) continue
            val visible = chatMsgs.filter { !it.isOutgoing && !it.isUnverifiedRequest && !it.isAuxiliaryEvent }
            val lastMsg = visible.lastOrNull() ?: continue
            val sender = lastMsg.senderAlias ?: lastMsg.signerFingerprint?.take(8) ?: "Unknown"
            list.add(
                ChatSummary(
                    chatId = cid,
                    title = "Unknown ($sender)",
                    subtitle = "Unsaved Contact",
                    isGroup = false,
                    lastMessageText = lastMsg.previewText("Incoming message"),
                    lastMessageTime = lastMsg.timestamp,
                    unreadCount = countUnread(cid),
                    avatarLetter = sender.take(1).uppercase()
                )
            )
        }
        return list.sortedWith(
            compareByDescending<ChatSummary> { it.isPinned }.thenByDescending { it.lastMessageTime }
        )
    }

    private fun queryFilename(uri: Uri): String? {
        val cursor = contentResolver.query(uri, null, null, null, null) ?: return null
        cursor.use {
            val idx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && it.moveToFirst()) return it.getString(idx)
        }
        return null
    }
}
