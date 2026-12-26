package com.ghostkey.app.crypto

import com.ghostkey.app.data.GroupMember
import com.ghostkey.app.util.GhostKeyUtils
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Base64

/** A decoded v2 plaintext message (travels inside the OpenPGP or Group AES-GCM envelope). */
class WireMessage(
    val type: String,
    val text: String? = null,
    val mimeType: String? = null,
    val filename: String? = null,
    val data: String? = null,
    val timestamp: Long? = null,
    val nonce: String? = null,
    val msgId: String? = null,
    val replyTo: String? = null,
    val senderAlias: String? = null,
    val recipientDropId: String? = null,
    val groupId: String? = null,
    val groupName: String? = null,
    val groupDropId: String? = null,
    val groupReadToken: String? = null,
    val sharedKey: String? = null,
    val groupMembers: List<GroupMember>? = null,
    val ttlSeconds: Long? = null,
    val introAlias: String? = null,
    val introDropId: String? = null,
    val introArmoredKey: String? = null,
    val introSafetyCode: String? = null,
    val profileAlias: String? = null,
    val avatarHash: String? = null,
    val avatarBase64: String? = null,
    val contactPolicy: String? = null,
    val policyForDropId: String? = null,
    val groupControlAction: String? = null,
    val groupControlTargetDropId: String? = null,
    val groupControlNewKey: String? = null,
    val requestAlias: String? = null,
    val requestDropId: String? = null,
    val requestFingerprint: String? = null,
    val requestPublicKeyArmored: String? = null,
    val pollQuestion: String? = null,
    val pollOptions: List<Pair<String, String>>? = null,
    val pollId: String? = null,
    val pollOptionId: String? = null,
    val reactionTargetMsgId: String? = null,
    val reactionEmoji: String? = null,
    val seq: Long? = null,
    val receiptMsgId: String? = null,
    val receiptStatus: String? = null,
    val allowSave: Boolean = false,
    val avatarCleared: Boolean = false
) {
    val isMedia: Boolean get() = type == TYPE_MEDIA
    val isGroupInvite: Boolean get() = type == TYPE_GROUP_INVITE
    val isIntroduction: Boolean get() = type == TYPE_INTRODUCTION
    val isProfileUpdate: Boolean get() = type == TYPE_PROFILE_UPDATE
    val isGroupControl: Boolean get() = type == TYPE_GROUP_CONTROL
    val isClearChat: Boolean get() = type == TYPE_CLEAR_CHAT
    val isContactRequest: Boolean get() = type == TYPE_CONTACT_REQUEST
    val isPoll: Boolean get() = type == TYPE_POLL
    val isPollVote: Boolean get() = type == TYPE_POLL_VOTE
    val isReaction: Boolean get() = type == TYPE_REACTION
    val isReceipt: Boolean get() = type == TYPE_RECEIPT

    companion object {
        const val TYPE_TEXT = "text"
        const val TYPE_MEDIA = "media"
        const val TYPE_GROUP_INVITE = "group_invite"
        const val TYPE_INTRODUCTION = "introduction"
        const val TYPE_PROFILE_UPDATE = "profile_update"
        const val TYPE_GROUP_CONTROL = "group_control"
        const val TYPE_CLEAR_CHAT = "clear_chat"
        const val TYPE_CONTACT_REQUEST = "contact_request"
        const val TYPE_POLL = "poll"
        const val TYPE_POLL_VOTE = "poll_vote"
        const val TYPE_REACTION = "reaction"
        const val TYPE_RECEIPT = "receipt"

        const val RECEIPT_STATUS_DELIVERED = "delivered"

        const val GROUP_ACTION_LEAVE = "leave"
        const val GROUP_ACTION_KEY_ROTATE = "key_rotate"
    }
}

/**
 * Unified v2 plaintext JSON envelope, compatible across Android, Web, Tor, LAN/Wi-Fi, and BLE Mesh.
 */
object WireFormat {

    const val VERSION = 2
    const val MAX_SAFE_SEQ = 9_007_199_254_740_991L
    private const val SMALL_BUCKET = 512
    private const val LARGE_BUCKET = 16 * 1024
    private const val LARGE_THRESHOLD = 64 * 1024
    private const val MIN_PAD_CHARS = 12
    private const val MAX_AVATAR_DECODED_BYTES = 64 * 1024

    private val BIDI_CONTROL_CHARS = Regex("[\\u0000-\\u001F\\u007F\\u202A-\\u202E\\u200E\\u200F]")
    private val random = SecureRandom()

    fun randomHex16(): String {
        val b = ByteArray(16)
        random.nextBytes(b)
        return GhostKeyUtils.bytesToHex(b)
    }

    private fun buildEnvelope(
        type: String,
        senderAlias: String? = null,
        groupId: String? = null,
        ttlSeconds: Long? = null,
        replyTo: String? = null,
        msgId: String? = null,
        recipientDropId: String? = null,
        seq: Long? = null,
        populate: JSONObject.() -> Unit
    ): ByteArray {
        if (seq != null) require(seq in 1L..MAX_SAFE_SEQ) { "Sequence number out of valid range" }
        val obj = JSONObject()
        obj.put("v", VERSION)
        obj.put("type", type)
        obj.put("msgId", msgId?.takeIf { it.isNotBlank() } ?: randomHex16())
        obj.put("ts", System.currentTimeMillis())
        obj.put("nonce", randomHex16())
        val cleanSenderAlias = senderAlias?.let { GhostKeyUtils.sanitizeAlias(it) }?.ifBlank { null }
        if (cleanSenderAlias != null) obj.put("senderAlias", cleanSenderAlias)
        val cleanRecipient = recipientDropId?.trim()?.lowercase()?.takeIf { StandalonePgpEngine.isValidHex32(it) }
        if (cleanRecipient != null) obj.put("to", cleanRecipient)
        if (!groupId.isNullOrBlank()) obj.put("groupId", groupId.trim())
        if (ttlSeconds != null && ttlSeconds > 0) obj.put("ttl", ttlSeconds)
        if (!replyTo.isNullOrBlank()) obj.put("replyTo", replyTo.trim())
        if (seq != null) obj.put("seq", seq)
        obj.populate()
        return withPad(obj)
    }

    fun buildText(
        text: String,
        senderAlias: String? = null,
        groupId: String? = null,
        ttlSeconds: Long? = null,
        replyTo: String? = null,
        msgId: String? = null,
        recipientDropId: String? = null,
        seq: Long? = null
    ): ByteArray = buildEnvelope(WireMessage.TYPE_TEXT, senderAlias, groupId, ttlSeconds, replyTo, msgId, recipientDropId, seq) {
        put("text", text)
    }

    fun buildMedia(
        mimeType: String,
        filename: String,
        bytes: ByteArray,
        senderAlias: String? = null,
        groupId: String? = null,
        ttlSeconds: Long? = null,
        replyTo: String? = null,
        msgId: String? = null,
        recipientDropId: String? = null,
        seq: Long? = null,
        allowSave: Boolean = false
    ): ByteArray = buildEnvelope(WireMessage.TYPE_MEDIA, senderAlias, groupId, ttlSeconds, replyTo, msgId, recipientDropId, seq) {
        put("mimeType", mimeType)
        put("filename", sanitizeFilename(filename))
        put("data", Base64.getEncoder().encodeToString(bytes))
        put("allowSave", allowSave)
    }

    fun buildPoll(
        question: String,
        options: List<Pair<String, String>>,
        senderAlias: String? = null,
        groupId: String? = null,
        ttlSeconds: Long? = null,
        pollId: String = randomHex16(),
        recipientDropId: String? = null,
        seq: Long? = null
    ): ByteArray {
        val cleanQuestion = question.trim()
        val cleanOptions = options.map { (id, text) -> id.trim() to text.trim() }
        require(cleanQuestion.isNotEmpty() && cleanQuestion.length <= 300)
        require(cleanOptions.size in 2..10)
        require(cleanOptions.all { isMessageId(it.first) && it.second.isNotEmpty() && it.second.length <= 100 })
        require(cleanOptions.map { it.first }.distinct().size == cleanOptions.size)
        require(isMessageId(pollId))

        return buildEnvelope(WireMessage.TYPE_POLL, senderAlias, groupId, ttlSeconds, msgId = pollId, recipientDropId = recipientDropId, seq = seq) {
            put("question", cleanQuestion)
            put("options", JSONArray().apply {
                cleanOptions.forEach { (id, text) ->
                    put(JSONObject().put("id", id).put("text", text))
                }
            })
        }
    }

    fun buildPollVote(
        pollId: String,
        optionId: String,
        senderAlias: String? = null,
        groupId: String? = null,
        ttlSeconds: Long? = null,
        msgId: String? = null,
        recipientDropId: String? = null,
        seq: Long? = null
    ): ByteArray {
        require(isMessageId(pollId))
        require(isMessageId(optionId))
        return buildEnvelope(WireMessage.TYPE_POLL_VOTE, senderAlias, groupId, ttlSeconds, msgId = msgId, recipientDropId = recipientDropId, seq = seq) {
            put("pollId", pollId)
            put("optionId", optionId)
        }
    }

    /** Builds a reaction event for [targetMsgId]; an empty [emoji] clears the sender's prior reaction. */
    fun buildReaction(
        targetMsgId: String,
        emoji: String,
        senderAlias: String? = null,
        groupId: String? = null,
        ttlSeconds: Long? = null,
        msgId: String? = null,
        recipientDropId: String? = null,
        seq: Long? = null
    ): ByteArray {
        val cleanTarget = targetMsgId.trim()
        require(isReactionTargetId(cleanTarget)) { "Invalid reaction target message id" }
        val cleanEmoji = sanitizeReactionEmoji(emoji)
            ?: throw IllegalArgumentException("Invalid reaction emoji")
        return buildEnvelope(WireMessage.TYPE_REACTION, senderAlias, groupId, ttlSeconds, msgId = msgId, recipientDropId = recipientDropId, seq = seq) {
            put("targetMsgId", cleanTarget)
            put("emoji", cleanEmoji)
        }
    }

    fun buildGroupInvite(
        groupId: String,
        groupName: String,
        groupDropId: String,
        groupReadToken: String,
        sharedKey: String,
        members: List<GroupMember> = emptyList(),
        senderAlias: String? = null,
        ttlSeconds: Long? = null,
        msgId: String? = null,
        recipientDropId: String? = null,
        seq: Long? = null
    ): ByteArray = buildEnvelope(WireMessage.TYPE_GROUP_INVITE, senderAlias, groupId, ttlSeconds, msgId = msgId, recipientDropId = recipientDropId, seq = seq) {
        put("groupName", groupName.trim())
        put("groupDropId", groupDropId.trim())
        put("groupReadToken", groupReadToken.trim())
        put("sharedKey", sharedKey.trim())
        if (members.isNotEmpty()) {
            put("members", JSONArray().apply {
                members.forEach { member ->
                    put(
                        JSONObject()
                            .put("dropId", member.dropId.trim().lowercase())
                            .put("alias", GhostKeyUtils.sanitizeAlias(member.alias).ifBlank { "Member" })
                            .put("fp", member.fingerprint.trim().uppercase())
                            .put("key", member.publicKeyArmored.trim())
                    )
                }
            })
        }
    }

    fun buildIntroduction(
        introAlias: String,
        introDropId: String,
        introArmoredKey: String,
        introSafetyCode: String? = null,
        senderAlias: String? = null,
        ttlSeconds: Long? = null,
        msgId: String? = null,
        recipientDropId: String? = null,
        seq: Long? = null
    ): ByteArray = buildEnvelope(WireMessage.TYPE_INTRODUCTION, senderAlias, null, ttlSeconds, msgId = msgId, recipientDropId = recipientDropId, seq = seq) {
        put("introAlias", introAlias.trim())
        put("introDropId", introDropId.trim())
        put("introArmoredKey", introArmoredKey.trim())
        if (!introSafetyCode.isNullOrBlank()) put("introSafetyCode", introSafetyCode.trim())
    }

    fun buildProfileUpdate(
        profileAlias: String? = null,
        avatarBase64: String? = null,
        avatarHash: String? = null,
        contactPolicy: String? = null,
        policyForDropId: String? = null,
        senderAlias: String? = null,
        msgId: String? = null,
        recipientDropId: String? = null,
        seq: Long? = null
    ): ByteArray = buildEnvelope(WireMessage.TYPE_PROFILE_UPDATE, senderAlias, msgId = msgId, recipientDropId = recipientDropId, seq = seq) {
        if (!profileAlias.isNullOrBlank()) put("profileAlias", profileAlias.trim())
        val clearAvatar = (avatarBase64 != null && avatarBase64.isEmpty()) || (avatarHash != null && avatarHash.isEmpty())
        if (clearAvatar) {
            put("avatarClear", true)
        } else {
            if (!avatarHash.isNullOrBlank()) put("avatarHash", avatarHash.trim())
            if (!avatarBase64.isNullOrBlank()) put("avatarData", avatarBase64.trim())
        }
        if (!contactPolicy.isNullOrBlank()) {
            require(contactPolicy in setOf("allow", "deny", "accepted"))
            require(!policyForDropId.isNullOrBlank() && StandalonePgpEngine.isValidHex32(policyForDropId))
            put("contactPolicy", contactPolicy)
            put("policyForDropId", policyForDropId.trim().lowercase())
        } else {
            require(policyForDropId.isNullOrBlank())
        }
    }

    fun buildGroupControl(
        groupId: String,
        action: String,
        targetDropId: String? = null,
        newSharedKey: String? = null,
        senderAlias: String? = null,
        msgId: String? = null,
        recipientDropId: String? = null,
        seq: Long? = null
    ): ByteArray = buildEnvelope(WireMessage.TYPE_GROUP_CONTROL, senderAlias, groupId, msgId = msgId, recipientDropId = recipientDropId, seq = seq) {
        put("action", action.trim())
        if (!targetDropId.isNullOrBlank()) put("targetDropId", targetDropId.trim())
        if (!newSharedKey.isNullOrBlank()) put("newSharedKey", newSharedKey.trim())
    }

    fun buildClearChat(
        senderAlias: String? = null,
        msgId: String? = null,
        recipientDropId: String? = null,
        seq: Long? = null
    ): ByteArray = buildEnvelope(WireMessage.TYPE_CLEAR_CHAT, senderAlias, msgId = msgId, recipientDropId = recipientDropId, seq = seq) {}

    fun buildDeliveryReceipt(
        receiptMsgId: String,
        receiptStatus: String = WireMessage.RECEIPT_STATUS_DELIVERED,
        senderAlias: String? = null,
        groupId: String? = null,
        msgId: String? = null,
        recipientDropId: String? = null,
        seq: Long? = null
    ): ByteArray {
        val cleanReceiptId = receiptMsgId.trim()
        val cleanStatus = receiptStatus.trim().lowercase()
        require(isReactionTargetId(cleanReceiptId)) { "Invalid receipt message id" }
        require(cleanStatus == WireMessage.RECEIPT_STATUS_DELIVERED) { "Invalid receipt status" }
        return buildEnvelope(WireMessage.TYPE_RECEIPT, senderAlias, groupId, msgId = msgId, recipientDropId = recipientDropId, seq = seq) {
            put("receiptMsgId", cleanReceiptId)
            put("receiptStatus", cleanStatus)
        }
    }

    fun buildContactRequest(
        alias: String,
        dropId: String,
        fingerprint: String,
        publicKeyArmored: String,
        avatarBase64: String? = null,
        avatarHash: String? = null,
        senderAlias: String? = null,
        msgId: String? = null,
        recipientDropId: String? = null,
        seq: Long? = null
    ): ByteArray {
        val cleanAlias = GhostKeyUtils.sanitizeAlias(alias.ifBlank { senderAlias ?: "" })
            .ifBlank { "Peer ${fingerprint.take(6)}" }
        val resolvedSenderAlias = senderAlias?.let { GhostKeyUtils.sanitizeAlias(it) }?.ifBlank { null } ?: cleanAlias
        return buildEnvelope(WireMessage.TYPE_CONTACT_REQUEST, resolvedSenderAlias, msgId = msgId, recipientDropId = recipientDropId, seq = seq) {
            put("alias", cleanAlias)
            put("dropId", dropId.trim().lowercase())
            put("fp", fingerprint.trim().uppercase())
            put("key", publicKeyArmored.trim())
            if (!avatarHash.isNullOrBlank()) put("avatarHash", avatarHash.trim().lowercase())
            if (!avatarBase64.isNullOrBlank()) put("avatarData", avatarBase64.trim())
        }
    }

    private fun withPad(obj: JSONObject): ByteArray {
        obj.put("pad", "")
        val baseLen = obj.toString().toByteArray(Charsets.UTF_8).size
        val bucket = if (baseLen < LARGE_THRESHOLD) SMALL_BUCKET else LARGE_BUCKET
        var target = ((baseLen + bucket - 1) / bucket) * bucket
        if (target - baseLen < MIN_PAD_CHARS) target += bucket
        val padChars = target - baseLen
        obj.put("pad", randomBase64Url(padChars))
        return obj.toString().toByteArray(Charsets.UTF_8)
    }

    private fun randomBase64Url(chars: Int): String {
        val raw = ByteArray((chars * 3) / 4 + 3)
        random.nextBytes(raw)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw).substring(0, chars)
    }

    private fun optSafeString(obj: JSONObject, key: String): String? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val s = obj.optString(key, "").trim()
        return if (s.isEmpty() || s.equals("null", ignoreCase = true)) null else s
    }

    private fun isMessageId(value: String): Boolean =
        value.length == 32 && value.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }

    private fun isReactionTargetId(value: String): Boolean =
        value.length in 1..64 && value.all {
            it in '0'..'9' || it in 'a'..'z' || it in 'A'..'Z' || it == '-' || it == '_'
        }

    private fun sanitizeReactionEmoji(raw: String?): String? {
        val trimmed = (raw ?: "").trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.length > 16) return null
        if (trimmed.any { it.code < 0x20 || it.code == 0x7F || it in "<>&\"'" }) return null
        return trimmed
    }

    fun sanitizeFilename(raw: String?): String =
        (raw ?: "file")
            .replace(BIDI_CONTROL_CHARS, "")
            .replace("/", "_")
            .replace("\\", "_")
            .replace("..", "_")
            .trim()
            .ifBlank { "file" }

    private fun isValidAes256Key(key: String?): Boolean {
        if (key.isNullOrBlank()) return false
        return runCatching { Base64.getDecoder().decode(key).size == 32 }.getOrDefault(false)
    }

    /** Returns null if the bytes are not a valid v2 message. */
    fun parse(bytes: ByteArray): WireMessage? {
        return try {
            val obj = JSONObject(String(bytes, Charsets.UTF_8))
            if (obj.optInt("v", -1) != VERSION) return null
            val ts: Long? = if (obj.has("ts") && !obj.isNull("ts")) {
                when (val rawTs = obj.opt("ts")) {
                    is Int -> rawTs.toLong().takeIf { it > 0L } ?: return null
                    is Long -> rawTs.takeIf { it > 0L } ?: return null
                    is Number -> rawTs.toLong().takeIf { it > 0L } ?: return null
                    else -> return null
                }
            } else null
            val nonce = optSafeString(obj, "nonce")
            val msgId = optSafeString(obj, "msgId") ?: nonce
            val replyTo = optSafeString(obj, "replyTo")
            val senderAlias = optSafeString(obj, "senderAlias")?.let { GhostKeyUtils.sanitizeAlias(it) }?.ifBlank { null }
            val rawTo = optSafeString(obj, "to")?.lowercase()
            if (rawTo != null && !StandalonePgpEngine.isValidHex32(rawTo)) return null
            val recipientDropId = rawTo
            val groupId = optSafeString(obj, "groupId")
            val rawTtl = if (obj.has("ttl") && !obj.isNull("ttl")) obj.optLong("ttl", 0L) else null
            val ttlSeconds = if (rawTtl != null && rawTtl > 0) minOf(rawTtl, 30L * 86400L) else null
            val seq: Long? = if (obj.has("seq") && !obj.isNull("seq")) {
                when (val rawSeq = obj.opt("seq")) {
                    is Int -> rawSeq.toLong().takeIf { it in 1L..MAX_SAFE_SEQ } ?: return null
                    is Long -> rawSeq.takeIf { it in 1L..MAX_SAFE_SEQ } ?: return null
                    else -> return null
                }
            } else null

            when (val type = obj.optString("type")) {
                WireMessage.TYPE_TEXT -> {
                    if (!obj.has("text") || obj.isNull("text")) return null
                    WireMessage(
                        type = type,
                        text = obj.getString("text"),
                        timestamp = ts,
                        nonce = nonce,
                        msgId = msgId,
                        replyTo = replyTo,
                        senderAlias = senderAlias,
                        recipientDropId = recipientDropId,
                        groupId = groupId,
                        ttlSeconds = ttlSeconds,
                        seq = seq,
                        allowSave = obj.optBoolean("allowSave", false)
                    )
                }
                WireMessage.TYPE_MEDIA -> {
                    if (!obj.has("data") || obj.isNull("data")) return null
                    val rawFilename = optSafeString(obj, "filename") ?: "file"
                    val safeFilename = sanitizeFilename(rawFilename)
                    WireMessage(
                        type = type,
                        mimeType = optSafeString(obj, "mimeType") ?: "application/octet-stream",
                        filename = safeFilename,
                        data = obj.getString("data"),
                        timestamp = ts,
                        nonce = nonce,
                        msgId = msgId,
                        replyTo = replyTo,
                        senderAlias = senderAlias,
                        recipientDropId = recipientDropId,
                        groupId = groupId,
                        ttlSeconds = ttlSeconds,
                        seq = seq,
                        allowSave = obj.optBoolean("allowSave", false)
                    )
                }
                WireMessage.TYPE_GROUP_INVITE -> {
                    val gDrop = optSafeString(obj, "groupDropId")?.lowercase()
                    val gToken = optSafeString(obj, "groupReadToken")?.lowercase()
                    val sKey = optSafeString(obj, "sharedKey")
                    if (groupId.isNullOrBlank() || groupId.length > 128 ||
                        StandalonePgpEngine.isValidHex32(groupId) ||
                        gDrop == null || gToken == null || sKey == null ||
                        !StandalonePgpEngine.isValidHex32(gDrop) ||
                        !StandalonePgpEngine.isValidHex32(gToken) ||
                        StandalonePgpEngine.deriveDropId(gToken) != gDrop ||
                        !isValidAes256Key(sKey)
                    ) {
                        return null
                    }
                    val parsedMembers = obj.optJSONArray("members")?.let { arr ->
                        val maxMembers = minOf(arr.length(), 64)
                        val list = ArrayList<GroupMember>(maxMembers)
                        for (i in 0 until maxMembers) {
                            val item = arr.optJSONObject(i) ?: continue
                            val mDrop = optSafeString(item, "dropId")?.lowercase() ?: continue
                            val mFp = optSafeString(item, "fp")?.uppercase() ?: continue
                            val mKey = optSafeString(item, "key") ?: continue
                            if (!StandalonePgpEngine.isValidHex32(mDrop) ||
                                !mKey.contains("-----BEGIN PGP PUBLIC KEY BLOCK-----")
                            ) continue
                            val parsedKey = runCatching { StandalonePgpEngine.parsePeerKey(mKey) }.getOrNull() ?: continue
                            if (parsedKey.dropId != mDrop ||
                                parsedKey.fingerprint.replace(" ", "").uppercase() != mFp.replace(" ", "")
                            ) {
                                continue
                            }
                            val mAlias = GhostKeyUtils.sanitizeAlias(optSafeString(item, "alias") ?: "Member")
                                .ifBlank { "Member" }
                            list += GroupMember(
                                dropId = mDrop,
                                alias = mAlias,
                                publicKeyArmored = parsedKey.publicKeyArmored,
                                fingerprint = parsedKey.fingerprint
                            )
                        }
                        list
                    }.orEmpty()
                    WireMessage(
                        type = type,
                        timestamp = ts,
                        nonce = nonce,
                        msgId = msgId,
                        senderAlias = senderAlias,
                        recipientDropId = recipientDropId,
                        groupId = groupId,
                        groupName = optSafeString(obj, "groupName"),
                        groupDropId = gDrop,
                        groupReadToken = gToken,
                        sharedKey = sKey,
                        groupMembers = parsedMembers,
                        ttlSeconds = ttlSeconds,
                        seq = seq
                    )
                }
                WireMessage.TYPE_INTRODUCTION -> {
                    val introDrop = optSafeString(obj, "introDropId")?.lowercase()
                    val introKey = optSafeString(obj, "introArmoredKey")
                    val rawAlias = optSafeString(obj, "introAlias") ?: "Peer"
                    val cleanIntroAlias = GhostKeyUtils.sanitizeAlias(rawAlias)
                    if (introDrop == null || !StandalonePgpEngine.isValidHex32(introDrop) ||
                        introKey == null || !introKey.contains("-----BEGIN PGP PUBLIC KEY BLOCK-----")
                    ) {
                        return null
                    }
                    WireMessage(
                        type = type,
                        timestamp = ts,
                        nonce = nonce,
                        msgId = msgId,
                        senderAlias = senderAlias,
                        recipientDropId = recipientDropId,
                        introAlias = cleanIntroAlias,
                        introDropId = introDrop,
                        introArmoredKey = introKey,
                        introSafetyCode = optSafeString(obj, "introSafetyCode"),
                        ttlSeconds = ttlSeconds,
                        seq = seq
                    )
                }
                WireMessage.TYPE_PROFILE_UPDATE -> {
                    val rawAlias = optSafeString(obj, "profileAlias")
                    val cleanAlias = rawAlias?.let { GhostKeyUtils.sanitizeAlias(it) }
                    val avatarHash = optSafeString(obj, "avatarHash")?.lowercase()
                    val avatarData = optSafeString(obj, "avatarData")
                    val contactPolicy = optSafeString(obj, "contactPolicy")
                    val policyForDropId = optSafeString(obj, "policyForDropId")?.lowercase()
                    if ((contactPolicy != null && contactPolicy !in setOf("allow", "deny", "accepted")) ||
                        (contactPolicy != null && (policyForDropId == null || !StandalonePgpEngine.isValidHex32(policyForDropId))) ||
                        (contactPolicy == null && policyForDropId != null)
                    ) {
                        return null
                    }
                    if (avatarData != null) {
                        val decoded = runCatching { Base64.getDecoder().decode(avatarData) }.getOrNull() ?: return null
                        if (decoded.size > MAX_AVATAR_DECODED_BYTES) return null
                    }
                    WireMessage(
                        type = type,
                        timestamp = ts,
                        nonce = nonce,
                        msgId = msgId,
                        senderAlias = senderAlias,
                        recipientDropId = recipientDropId,
                        profileAlias = cleanAlias,
                        avatarHash = avatarHash,
                        avatarBase64 = avatarData,
                        contactPolicy = contactPolicy,
                        policyForDropId = policyForDropId,
                        seq = seq,
                        avatarCleared = obj.optBoolean("avatarClear", false)
                    )
                }
                WireMessage.TYPE_GROUP_CONTROL -> {
                    val action = optSafeString(obj, "action") ?: return null
                    if (groupId.isNullOrBlank()) return null
                    val newKey = optSafeString(obj, "newSharedKey")
                    if (action == WireMessage.GROUP_ACTION_KEY_ROTATE && !isValidAes256Key(newKey)) {
                        return null
                    }
                    WireMessage(
                        type = type,
                        timestamp = ts,
                        nonce = nonce,
                        msgId = msgId,
                        senderAlias = senderAlias,
                        recipientDropId = recipientDropId,
                        groupId = groupId,
                        groupControlAction = action,
                        groupControlTargetDropId = optSafeString(obj, "targetDropId")?.lowercase(),
                        groupControlNewKey = newKey,
                        seq = seq
                    )
                }
                WireMessage.TYPE_CLEAR_CHAT -> WireMessage(
                    type = type,
                    timestamp = ts,
                    nonce = nonce,
                    msgId = msgId,
                    senderAlias = senderAlias,
                    recipientDropId = recipientDropId,
                    seq = seq
                )
                WireMessage.TYPE_RECEIPT -> {
                    val targetReceiptMsgId = optSafeString(obj, "receiptMsgId") ?: return null
                    if (!isReactionTargetId(targetReceiptMsgId)) return null
                    val status = optSafeString(obj, "receiptStatus")?.lowercase() ?: return null
                    if (status != WireMessage.RECEIPT_STATUS_DELIVERED) return null
                    WireMessage(
                        type = type,
                        timestamp = ts,
                        nonce = nonce,
                        msgId = msgId,
                        senderAlias = senderAlias,
                        recipientDropId = recipientDropId,
                        groupId = groupId,
                        seq = seq,
                        receiptMsgId = targetReceiptMsgId,
                        receiptStatus = status
                    )
                }
                WireMessage.TYPE_CONTACT_REQUEST -> {
                    val reqDropId = optSafeString(obj, "dropId")?.lowercase()
                    val fp = optSafeString(obj, "fp")?.uppercase()
                    val key = optSafeString(obj, "key")
                    if (reqDropId == null || !StandalonePgpEngine.isValidHex32(reqDropId) ||
                        fp == null || key == null || !key.contains("-----BEGIN PGP PUBLIC KEY BLOCK-----")
                    ) {
                        return null
                    }
                    val avatarHash = optSafeString(obj, "avatarHash")?.lowercase()
                    val avatarData = optSafeString(obj, "avatarData")
                    if (avatarData != null) {
                        val decoded = runCatching { Base64.getDecoder().decode(avatarData) }.getOrNull() ?: return null
                        if (decoded.size > MAX_AVATAR_DECODED_BYTES) return null
                    }
                    val cleanAlias = GhostKeyUtils.sanitizeAlias(optSafeString(obj, "alias") ?: senderAlias ?: "Peer")
                        .ifBlank { "Peer" }
                    WireMessage(
                        type = type,
                        timestamp = ts,
                        nonce = nonce,
                        msgId = msgId,
                        senderAlias = senderAlias,
                        recipientDropId = recipientDropId,
                        avatarHash = avatarHash,
                        avatarBase64 = avatarData,
                        requestAlias = cleanAlias,
                        requestDropId = reqDropId,
                        requestFingerprint = fp,
                        requestPublicKeyArmored = key,
                        seq = seq
                    )
                }
                WireMessage.TYPE_POLL -> {
                    val question = optSafeString(obj, "question") ?: return null
                    if (question.isBlank() || question.length > 300 || !isMessageId(msgId ?: "")) return null
                    val encodedOptions = obj.optJSONArray("options") ?: return null
                    if (encodedOptions.length() !in 2..10) return null
                    val options = ArrayList<Pair<String, String>>(encodedOptions.length())
                    val seenIds = HashSet<String>()
                    for (index in 0 until encodedOptions.length()) {
                        val option = encodedOptions.optJSONObject(index) ?: return null
                        val id = optSafeString(option, "id") ?: return null
                        val text = optSafeString(option, "text") ?: return null
                        if (!isMessageId(id) || text.isBlank() || text.length > 100 || !seenIds.add(id)) return null
                        options += id to text
                    }
                    WireMessage(
                        type = type,
                        timestamp = ts,
                        nonce = nonce,
                        msgId = msgId,
                        senderAlias = senderAlias,
                        recipientDropId = recipientDropId,
                        groupId = groupId,
                        ttlSeconds = ttlSeconds,
                        pollQuestion = question,
                        pollOptions = options,
                        pollId = msgId,
                        seq = seq
                    )
                }
                WireMessage.TYPE_POLL_VOTE -> {
                    val pollId = optSafeString(obj, "pollId") ?: return null
                    val optionId = optSafeString(obj, "optionId") ?: return null
                    if (!isMessageId(pollId) || !isMessageId(optionId)) return null
                    WireMessage(
                        type = type,
                        timestamp = ts,
                        nonce = nonce,
                        msgId = msgId,
                        senderAlias = senderAlias,
                        recipientDropId = recipientDropId,
                        groupId = groupId,
                        ttlSeconds = ttlSeconds,
                        pollId = pollId,
                        pollOptionId = optionId,
                        seq = seq
                    )
                }
                WireMessage.TYPE_REACTION -> {
                    val targetMsgId = optSafeString(obj, "targetMsgId") ?: return null
                    if (!isReactionTargetId(targetMsgId)) return null
                    if (!obj.has("emoji") || obj.isNull("emoji")) return null
                    val rawEmoji = obj.opt("emoji")?.toString() ?: return null
                    val emoji = sanitizeReactionEmoji(rawEmoji) ?: return null
                    WireMessage(
                        type = type,
                        timestamp = ts,
                        nonce = nonce,
                        msgId = msgId,
                        senderAlias = senderAlias,
                        recipientDropId = recipientDropId,
                        groupId = groupId,
                        ttlSeconds = ttlSeconds,
                        reactionTargetMsgId = targetMsgId,
                        reactionEmoji = emoji,
                        seq = seq
                    )
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun decodeMediaData(message: WireMessage): ByteArray =
        Base64.getDecoder().decode(message.data ?: "")

    /**
     * Returns true when [rawBytes] looks like a GhostKey structured JSON wire envelope
     * (e.g. a future protocol version or unsupported message type), so callers never leak
     * raw serialized payload JSON into chat bubbles.
     */
    fun isStructuredEnvelope(rawBytes: ByteArray): Boolean {
        val trimmed = String(rawBytes, Charsets.UTF_8).trim()
        if (!trimmed.startsWith("{")) return false
        return try {
            val obj = JSONObject(trimmed)
            obj.has("v") || obj.has("type")
        } catch (_: Exception) {
            false
        }
    }
}
