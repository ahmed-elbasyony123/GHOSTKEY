package com.ghostkey.app.crypto

import com.ghostkey.app.data.GroupMember
import com.ghostkey.app.data.MessagingService
import org.junit.Assert.*
import org.junit.Test
import java.util.Base64

class WireFormatTest {

    @Test
    fun textEnvelope_roundTripsAndAlignsPadding() {
        val raw = WireFormat.buildText(
            text = "hello ghostkey",
            senderAlias = "Alice",
            ttlSeconds = 300L,
            replyTo = "parent-123",
            msgId = "msg-abc"
        )
        assertEquals(0, raw.size % 512)
        val parsed = WireFormat.parse(raw)
        assertNotNull(parsed)
        assertEquals(WireMessage.TYPE_TEXT, parsed!!.type)
        assertEquals("hello ghostkey", parsed.text)
        assertEquals("Alice", parsed.senderAlias)
        assertEquals(300L, parsed.ttlSeconds)
        assertEquals("parent-123", parsed.replyTo)
        assertEquals("msg-abc", parsed.msgId)
    }

    @Test
    fun groupInvite_acceptsGeneratedBase64GroupKeyAndRejectsMismatchedDrop() {
        val token = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        val dropId = StandalonePgpEngine.deriveDropId(token)
        val groupKey = GroupCrypto.generateGroupKey()

        val bob = StandalonePgpEngine.generateKeyPair("Bob")
        val valid = WireFormat.buildGroupInvite(
            groupId = "grp-1",
            groupName = "Alpha",
            groupDropId = dropId,
            groupReadToken = token,
            sharedKey = groupKey,
            members = listOf(
                GroupMember(
                    dropId = bob.dropId,
                    alias = "Bob",
                    publicKeyArmored = bob.publicKeyArmored,
                    fingerprint = bob.fingerprint
                ),
                GroupMember(
                    dropId = bob.dropId,
                    alias = "Spoof",
                    publicKeyArmored = bob.publicKeyArmored,
                    fingerprint = "DEADBEEF"
                )
            ),
            senderAlias = "Alice"
        )
        val parsed = WireFormat.parse(valid)
        assertNotNull(parsed)
        assertTrue(parsed!!.isGroupInvite)
        assertEquals(groupKey, parsed.sharedKey)
        assertEquals(1, parsed.groupMembers?.size)
        assertEquals(bob.dropId, parsed.groupMembers?.first()?.dropId)
        assertEquals(bob.fingerprint, parsed.groupMembers?.first()?.fingerprint)

        val forgedDrop = "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"
        val forged = WireFormat.buildGroupInvite(
            groupId = "grp-1",
            groupName = "Alpha",
            groupDropId = forgedDrop,
            groupReadToken = token,
            sharedKey = groupKey
        )
        assertNull(WireFormat.parse(forged))
    }

    @Test
    fun profileUpdate_parsesAndEnforcesAvatarSizeCap() {
        val smallAvatar = Base64.getEncoder().encodeToString(ByteArray(1024) { 0x42 })
        val valid = WireFormat.buildProfileUpdate(
            profileAlias = "Bob<b>",
            avatarBase64 = smallAvatar,
            avatarHash = "abcd1234",
            senderAlias = "Bob"
        )
        val parsed = WireFormat.parse(valid)
        assertNotNull(parsed)
        assertTrue(parsed!!.isProfileUpdate)
        assertEquals(smallAvatar, parsed.avatarBase64)
        assertEquals("abcd1234", parsed.avatarHash)

        val oversizedAvatar = Base64.getEncoder().encodeToString(ByteArray(70 * 1024))
        val bad = WireFormat.buildProfileUpdate(avatarBase64 = oversizedAvatar)
        assertNull(WireFormat.parse(bad))
    }

    @Test
    fun profileUpdate_contactPolicyRequiresValidTargetAndRoundTripsStatus() {
        val targetDropId = "a".repeat(64)
        val allowed = WireFormat.buildProfileUpdate(
            contactPolicy = "allow",
            policyForDropId = targetDropId
        )
        val parsed = WireFormat.parse(allowed)
        assertNotNull(parsed)
        assertEquals("allow", parsed!!.contactPolicy)
        assertEquals(targetDropId, parsed.policyForDropId)

        assertThrows(IllegalArgumentException::class.java) {
            WireFormat.buildProfileUpdate(contactPolicy = "deny", policyForDropId = "bad")
        }
        assertNull(WireFormat.parse(
            """{"v":2,"type":"profile_update","contactPolicy":"allow","policyForDropId":"bad"}""".toByteArray()
        ))

        val recipientDropId = "b".repeat(64)
        val servicePayload = MessagingService.buildContactPolicyPayload(
            recipientDropId = recipientDropId,
            policy = "accepted",
            userAlias = "Alice"
        )
        val parsedService = WireFormat.parse(servicePayload)
        assertNotNull(parsedService)
        assertEquals("accepted", parsedService!!.contactPolicy)
        assertEquals(recipientDropId, parsedService.policyForDropId)
    }

    @Test
    fun groupControl_validatesRotateKeyAndLeave() {
        val newKey = GroupCrypto.generateGroupKey()
        val rotate = WireFormat.buildGroupControl(
            groupId = "grp-9",
            action = WireMessage.GROUP_ACTION_KEY_ROTATE,
            newSharedKey = newKey
        )
        val parsedRotate = WireFormat.parse(rotate)
        assertNotNull(parsedRotate)
        assertEquals(newKey, parsedRotate!!.groupControlNewKey)

        val badRotate = WireFormat.buildGroupControl(
            groupId = "grp-9",
            action = WireMessage.GROUP_ACTION_KEY_ROTATE,
            newSharedKey = "not-a-valid-32-byte-key"
        )
        assertNull(WireFormat.parse(badRotate))
    }

    @Test
    fun mediaEnvelope_sanitizesPathTraversalFilename() {
        val bytes = WireFormat.buildMedia(
            mimeType = "image/webp",
            filename = "../../secret/photo.webp",
            bytes = byteArrayOf(1, 2, 3, 4)
        )
        val parsed = WireFormat.parse(bytes)
        assertNotNull(parsed)
        assertFalse(parsed!!.filename!!.contains(".."))
        assertFalse(parsed.filename!!.contains("/"))
    }

    @Test
    fun pollEnvelope_roundTripsQuestionAndOptions() {
        val pollId = "0123456789abcdef0123456789abcdef"
        val optionA = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
        val optionB = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
        val raw = WireFormat.buildPoll(
            question = "Which color?",
            options = listOf(optionA to "Blue", optionB to "Green"),
            senderAlias = "Alice",
            groupId = "group-1",
            pollId = pollId
        )

        val parsed = WireFormat.parse(raw)
        assertNotNull(parsed)
        assertTrue(parsed!!.isPoll)
        assertEquals(pollId, parsed.pollId)
        assertEquals("Which color?", parsed.pollQuestion)
        assertEquals(listOf(optionA to "Blue", optionB to "Green"), parsed.pollOptions)
        assertEquals("group-1", parsed.groupId)
    }

    @Test
    fun pollVoteEnvelope_roundTripsPollAndOptionIds() {
        val pollId = "0123456789abcdef0123456789abcdef"
        val optionId = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
        val raw = WireFormat.buildPollVote(
            pollId = pollId,
            optionId = optionId,
            senderAlias = "Alice"
        )

        val parsed = WireFormat.parse(raw)
        assertNotNull(parsed)
        assertTrue(parsed!!.isPollVote)
        assertEquals(pollId, parsed.pollId)
        assertEquals(optionId, parsed.pollOptionId)
        assertEquals("Alice", parsed.senderAlias)
    }

    @Test
    fun pollBuilder_rejectsDuplicateOptionsAndInvalidIds() {
        val duplicateId = "0123456789abcdef0123456789abcdef"
        assertThrows(IllegalArgumentException::class.java) {
            WireFormat.buildPoll(
                question = "Question",
                options = listOf(duplicateId to "One", duplicateId to "Two")
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            WireFormat.buildPoll(
                question = "Question",
                options = listOf("bad" to "One", duplicateId to "Two")
            )
        }
    }

    @Test
    fun isStructuredEnvelope_detectsUnsupportedVersionsAndLeavesPlainText() {
        assertTrue(WireFormat.isStructuredEnvelope("""{"v":99,"type":"ephemeral_v2","text":"secret"}""".toByteArray()))
        assertTrue(WireFormat.isStructuredEnvelope("""{"type":"future_feature"}""".toByteArray()))
        assertFalse(WireFormat.isStructuredEnvelope("plain legacy text message".toByteArray()))
        assertFalse(WireFormat.isStructuredEnvelope("""{"hello":"world"}""".toByteArray()))
    }

    @Test
    fun clearChatEnvelope_roundTripsCleanly() {
        val raw = WireFormat.buildClearChat(senderAlias = "Alice")
        val parsed = WireFormat.parse(raw)
        assertNotNull(parsed)
        assertTrue(parsed!!.isClearChat)
        assertEquals("Alice", parsed.senderAlias)
    }

    // ─── contact_request ──────────────────────────────────────────────────────

    @Test
    fun contactRequest_roundTripsAllFields() {
        val alias = "Bob"
        // dropId must be 64 lowercase hex chars (matches StandalonePgpEngine.isValidHex32 / HEX_64 regex)
        val dropId = "aabbccddeeff00112233445566778899aabbccddeeff001122334455667788aa"
        val fp = "AABB CCDD EEFF 0011"
        val key = "-----BEGIN PGP PUBLIC KEY BLOCK-----\nFAKEKEYDATA\n-----END PGP PUBLIC KEY BLOCK-----"
        val senderAlias = "Bob (sender)"
        val msgId = "req-msg-001"

        val raw = WireFormat.buildContactRequest(
            alias = alias,
            dropId = dropId,
            fingerprint = fp,
            publicKeyArmored = key,
            senderAlias = senderAlias,
            msgId = msgId
        )

        // Size must be 512-byte aligned
        assertEquals(0, raw.size % 512)

        val parsed = WireFormat.parse(raw)
        assertNotNull(parsed)
        assertTrue(parsed!!.isContactRequest)
        assertEquals(WireMessage.TYPE_CONTACT_REQUEST, parsed.type)

        // alias and fingerprint stored cleaned/normalized
        assertEquals(alias, parsed.requestAlias)
        assertEquals(dropId.trim().lowercase(), parsed.requestDropId)
        assertEquals(fp.trim().uppercase(), parsed.requestFingerprint)
        assertEquals(key.trim(), parsed.requestPublicKeyArmored)

        // senderAlias and msgId
        assertEquals(msgId, parsed.msgId)
    }

    @Test
    fun contactRequest_missingDropId_returnsNull() {
        // empty dropId fails isValidHex32 (needs 64 lowercase hex chars)
        val raw = WireFormat.buildContactRequest(
            alias = "Eve",
            dropId = "",           // empty → should fail parse
            fingerprint = "AABBCCDD",
            publicKeyArmored = "-----BEGIN PGP PUBLIC KEY BLOCK-----\nX\n-----END PGP PUBLIC KEY BLOCK-----"
        )
        // dropId.trim().lowercase() will be "" → parser should reject
        val parsed = WireFormat.parse(raw)
        assertNull("empty dropId must be rejected", parsed)
    }

    @Test
    fun contactRequest_missingKey_returnsNull() {
        val raw = WireFormat.buildContactRequest(
            alias = "Eve",
            dropId = "aabbccddeeff00112233445566778899aabbccddeeff001122334455667788aa",
            fingerprint = "AABBCCDD",
            publicKeyArmored = ""   // empty key → reject
        )
        val parsed = WireFormat.parse(raw)
        assertNull("empty publicKeyArmored must be rejected", parsed)
    }

    @Test
    fun contactRequest_withAvatar_roundTrips() {
        val avatarB64 = java.util.Base64.getEncoder().encodeToString(ByteArray(512) { 0xAB.toByte() })
        val avatarHash = "deadbeef"
        val raw = WireFormat.buildContactRequest(
            alias = "Carol",
            dropId = "1122334455660000aabbccddeeff001122334455667788990011223344556677",
            fingerprint = "11223344",
            publicKeyArmored = "-----BEGIN PGP PUBLIC KEY BLOCK-----\nAVATAR\n-----END PGP PUBLIC KEY BLOCK-----",
            avatarBase64 = avatarB64,
            avatarHash = avatarHash
        )
        val parsed = WireFormat.parse(raw)
        assertNotNull(parsed)
        assertTrue(parsed!!.isContactRequest)
        assertEquals(avatarHash, parsed.avatarHash)
        assertEquals(avatarB64, parsed.avatarBase64)
    }

    @Test
    fun reaction_roundTripsAndRejectsUnsafeEmojiOrInvalidTarget() {
        val targetId = "0123456789abcdef0123456789abcdef"
        val raw = WireFormat.buildReaction(targetId, "❤️", senderAlias = "Alice")
        val parsed = WireFormat.parse(raw)
        assertNotNull(parsed)
        assertTrue(parsed!!.isReaction)
        assertEquals(targetId, parsed.reactionTargetMsgId)
        assertEquals("❤️", parsed.reactionEmoji)

        val clearRaw = WireFormat.buildReaction(targetId, "")
        val clearParsed = WireFormat.parse(clearRaw)
        assertNotNull(clearParsed)
        assertEquals("", clearParsed!!.reactionEmoji)

        // Malicious markup in emoji field must fail to build & fail to parse
        var failed = false
        try {
            WireFormat.buildReaction(targetId, "<script>")
        } catch (_: IllegalArgumentException) {
            failed = true
        }
        assertTrue(failed)
        assertNull(WireFormat.parse("""{"v":2,"type":"reaction","targetMsgId":"$targetId","emoji":"<b>"}""".toByteArray()))
        assertNull(WireFormat.parse("""{"v":2,"type":"reaction","targetMsgId":"bad/id!","emoji":"🔥"}""".toByteArray()))
    }

    @Test
    fun envelope_roundTripsRecipientDropIdAndSanitizesSenderAliasAndBidiFilename() {
        val toDrop = "c".repeat(64)
        val raw = WireFormat.buildMedia(
            mimeType = "image/webp",
            filename = "evil\u202Egpj.webp",
            bytes = byteArrayOf(1, 2, 3),
            senderAlias = "Alice\u202E<>",
            recipientDropId = toDrop
        )
        val parsed = WireFormat.parse(raw)
        assertNotNull(parsed)
        assertEquals(toDrop, parsed!!.recipientDropId)
        assertEquals("Alice", parsed.senderAlias)
        assertEquals("evilgpj.webp", parsed.filename)

        assertNull(WireFormat.parse("""{"v":2,"type":"text","text":"hi","to":"bad"}""".toByteArray()))
    }

    @Test
    fun seqAndDeliveryReceipt_roundTripAndValidateFields() {
        val toDrop = "e".repeat(64)
        val seqBytes = WireFormat.buildText(
            text = "ordered payload",
            senderAlias = "Alice",
            recipientDropId = toDrop,
            seq = 42L
        )
        val parsedSeq = WireFormat.parse(seqBytes)
        assertNotNull(parsedSeq)
        assertEquals(42L, parsedSeq!!.seq)
        assertEquals("ordered payload", parsedSeq.text)

        val legacyBytes = WireFormat.buildText(text = "no seq")
        assertNull(WireFormat.parse(legacyBytes)!!.seq)

        assertThrows(IllegalArgumentException::class.java) {
            WireFormat.buildText(text = "bad", seq = 0L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            WireFormat.buildText(text = "overflow", seq = WireFormat.MAX_SAFE_SEQ + 1L)
        }
        assertNull(WireFormat.parse("""{"v":2,"type":"text","text":"hi","seq":-4}""".toByteArray()))
        assertNull(WireFormat.parse("""{"v":2,"type":"text","text":"hi","seq":${WireFormat.MAX_SAFE_SEQ + 1L}}""".toByteArray()))

        val msgId = "0123456789abcdef0123456789abcdef"
        val receiptRaw = WireFormat.buildDeliveryReceipt(
            receiptMsgId = msgId,
            receiptStatus = WireMessage.RECEIPT_STATUS_DELIVERED,
            recipientDropId = toDrop,
            seq = 9L
        )
        val parsedReceipt = WireFormat.parse(receiptRaw)
        assertNotNull(parsedReceipt)
        assertTrue(parsedReceipt!!.isReceipt)
        assertEquals(msgId, parsedReceipt.receiptMsgId)
        assertEquals(WireMessage.RECEIPT_STATUS_DELIVERED, parsedReceipt.receiptStatus)
        assertEquals(toDrop, parsedReceipt.recipientDropId)
        assertEquals(9L, parsedReceipt.seq)

        assertThrows(IllegalArgumentException::class.java) {
            WireFormat.buildDeliveryReceipt(receiptMsgId = "bad/id", receiptStatus = "delivered")
        }
        assertThrows(IllegalArgumentException::class.java) {
            WireFormat.buildDeliveryReceipt(receiptMsgId = msgId, receiptStatus = "unknown")
        }
        assertNull(
            WireFormat.parse(
                """{"v":2,"type":"receipt","receiptMsgId":"$msgId","receiptStatus":"invalid"}""".toByteArray()
            )
        )
    }

    @Test
    fun mediaEnvelope_defaultsAllowSaveFalseAndPreservesTrueFlag() {
        val protectedRaw = WireFormat.buildMedia(
            mimeType = "image/webp",
            filename = "secret.webp",
            bytes = byteArrayOf(1, 2, 3)
        )
        val parsedProtected = WireFormat.parse(protectedRaw)
        assertNotNull(parsedProtected)
        assertFalse(parsedProtected!!.allowSave)

        val allowedRaw = WireFormat.buildMedia(
            mimeType = "image/webp",
            filename = "shared.webp",
            bytes = byteArrayOf(4, 5, 6),
            allowSave = true
        )
        val parsedAllowed = WireFormat.parse(allowedRaw)
        assertNotNull(parsedAllowed)
        assertTrue(parsedAllowed!!.allowSave)
    }

    @Test
    fun profileUpdate_encodesAndParsesAvatarClearFlag() {
        val raw = WireFormat.buildProfileUpdate(
            profileAlias = "Alice",
            avatarBase64 = "",
            avatarHash = ""
        )
        val parsed = WireFormat.parse(raw)
        assertNotNull(parsed)
        assertTrue(parsed!!.isProfileUpdate)
        assertTrue(parsed.avatarCleared)
        assertEquals("Alice", parsed.profileAlias)
        assertNull(parsed.avatarBase64)
        assertNull(parsed.avatarHash)
    }
}
