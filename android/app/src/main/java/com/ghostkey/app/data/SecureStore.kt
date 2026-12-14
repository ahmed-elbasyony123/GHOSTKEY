package com.ghostkey.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.ghostkey.app.crypto.PgpKeyPairArmored
import com.ghostkey.app.util.GhostKeyUtils
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class PeerIdentity(
    val publicKeyArmored: String,
    val fingerprint: String,
    val dropId: String
)

data class StoredIdentity(
    val mine: PgpKeyPairArmored,
    val peer: PeerIdentity? = null,
    val userAlias: String = "",
    val relayUrl: String = "",
    val backupRelayUrl: String = "",
    val myAvatarBase64: String? = null,
    val myAvatarHash: String? = null,
    val contacts: List<Contact> = emptyList(),
    val groups: List<GroupChat> = emptyList(),
    val duressPinHash: String? = null,
    val appPinHash: String? = null,
    val pinSaltHex: String? = null,
    val avatarPrivacyMode: String = AvatarPrivacyMode.ALL_VERIFIED.code,
    val avatarPrivacyDropIds: Set<String> = emptySet()
)

/**
 * Keeps the identity (keys, Drop-ID, read token, alias, avatar, contacts, and groups) on disk,
 * encrypted with an AES-256-GCM key stored in AndroidKeyStore.
 *
 * Messages remain strictly in volatile RAM.
 */
class SecureStore(private val context: Context) {

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "ghostkey_identity_v2"
        private const val FILE_NAME = "identity.v2.enc"
        private const val SEQ_FILE_NAME = "seq.v2.enc"
        private const val SCHEDULED_FILE_NAME = "ghostkey_scheduled_v1.enc"
        private const val MAX_SAFE_SEQ = 9_007_199_254_740_991L
        private const val FORMAT_VERSION: Byte = 1
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
        private val AAD_LOCAL = "ghostkey-identity-v1".toByteArray(Charsets.UTF_8)
        private val AAD_BACKUP = "ghostkey-backup-v1".toByteArray(Charsets.UTF_8)
        private val AAD_SEQ = "ghostkey-seq-v1".toByteArray(Charsets.UTF_8)
        private val AAD_SCHEDULED = "ghostkey-scheduled-v1".toByteArray(Charsets.UTF_8)
    }

    private val atomicFile: AtomicFile get() = AtomicFile(File(context.filesDir, FILE_NAME))
    private val seqAtomicFile: AtomicFile get() = AtomicFile(File(context.filesDir, SEQ_FILE_NAME))
    private val scheduledAtomicFile: AtomicFile get() = AtomicFile(File(context.filesDir, SCHEDULED_FILE_NAME))

    fun hasIdentity(): Boolean = File(context.filesDir, FILE_NAME).exists()

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    @Synchronized
    fun save(identity: StoredIdentity) {
        val plain = encodeIdentityJson(identity).toString().toByteArray(Charsets.UTF_8)
        try {
            val (iv, encrypted) = aesGcmEncrypt(getOrCreateKey(), AAD_LOCAL, plain, iv = null)
            val file = atomicFile
            val out = file.startWrite()
            try {
                out.write(byteArrayOf(FORMAT_VERSION))
                out.write(iv)
                out.write(encrypted)
                file.finishWrite(out)
            } catch (e: Exception) {
                file.failWrite(out)
                throw e
            }
        } finally {
            plain.fill(0)
        }
    }

    /** Throws if the file is missing, corrupt, or its Keystore key was invalidated. */
    @Synchronized
    fun load(): StoredIdentity {
        val data = atomicFile.readFully()
        require(data.size > 1 + IV_BYTES + 16 && data[0] == FORMAT_VERSION) { "Unsupported identity file" }
        val iv = data.copyOfRange(1, 1 + IV_BYTES)
        val body = data.copyOfRange(1 + IV_BYTES, data.size)

        val decrypted = try {
            aesGcmDecrypt(getOrCreateKey(), iv, AAD_LOCAL, body)
        } finally {
            data.fill(0)
            body.fill(0)
        }
        val jsonStr = String(decrypted, Charsets.UTF_8)
        decrypted.fill(0)
        return decodeIdentityJson(JSONObject(jsonStr))
    }

    fun exportEncryptedBackup(identity: StoredIdentity, passphrase: String): String {
        require(passphrase.length >= 6) { "Backup passphrase must be at least 6 characters" }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
        val secretKey = deriveBackupKey(passphrase, salt)
        val plain = encodeIdentityJson(identity).toString().toByteArray(Charsets.UTF_8)
        return try {
            val (_, encrypted) = aesGcmEncrypt(secretKey, AAD_BACKUP, plain, iv = iv)
            JSONObject()
                .put("v", 1)
                .put("salt", Base64.getEncoder().encodeToString(salt))
                .put("iv", Base64.getEncoder().encodeToString(iv))
                .put("ct", Base64.getEncoder().encodeToString(encrypted))
                .toString()
        } finally {
            plain.fill(0)
        }
    }

    fun importEncryptedBackup(backupJson: String, passphrase: String): StoredIdentity {
        val wrapper = JSONObject(backupJson.trim())
        require(wrapper.optInt("v", -1) == 1) { "Unsupported backup format version" }
        val salt = Base64.getDecoder().decode(wrapper.getString("salt"))
        val iv = Base64.getDecoder().decode(wrapper.getString("iv"))
        val ct = Base64.getDecoder().decode(wrapper.getString("ct"))
        val plain = aesGcmDecrypt(deriveBackupKey(passphrase, salt), iv, AAD_BACKUP, ct)
        return try {
            decodeIdentityJson(JSONObject(String(plain, Charsets.UTF_8)))
        } finally {
            plain.fill(0)
        }
    }

    private fun aesGcmEncrypt(
        key: SecretKey,
        aad: ByteArray,
        plain: ByteArray,
        iv: ByteArray?
    ): Pair<ByteArray, ByteArray> {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        if (iv != null) cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        else cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(aad)
        val ciphertext = cipher.doFinal(plain)
        return cipher.iv to ciphertext
    }

    private fun aesGcmDecrypt(key: SecretKey, iv: ByteArray, aad: ByteArray, ciphertext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(aad)
        return cipher.doFinal(ciphertext)
    }

    private fun deriveBackupKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val chars = passphrase.toCharArray()
        val raw = try {
            GhostKeyUtils.pbkdf2HmacSha256(chars, salt, 100_000, 32)
        } finally {
            chars.fill('\u0000')
        }
        return SecretKeySpec(raw, "AES").also { raw.fill(0) }
    }

    private fun encodeIdentityJson(identity: StoredIdentity): JSONObject {
        val json = JSONObject()
            .put("privateKeyArmored", identity.mine.privateKeyArmored)
            .put("publicKeyArmored", identity.mine.publicKeyArmored)
            .put("fingerprint", identity.mine.fingerprint)
            .put("dropId", identity.mine.dropId)
            .put("readToken", identity.mine.readToken)
            .put("userAlias", identity.userAlias)
            .put("relayUrl", identity.relayUrl)
            .put("backupRelayUrl", identity.backupRelayUrl)

        if (!identity.myAvatarBase64.isNullOrBlank()) json.put("myAvatarBase64", identity.myAvatarBase64)
        if (!identity.myAvatarHash.isNullOrBlank()) json.put("myAvatarHash", identity.myAvatarHash)
        identity.peer?.let {
            json.put("peerPublicKeyArmored", it.publicKeyArmored)
                .put("peerFingerprint", it.fingerprint)
                .put("peerDropId", it.dropId)
        }
        if (!identity.duressPinHash.isNullOrBlank()) json.put("duressPinHash", identity.duressPinHash)
        if (!identity.appPinHash.isNullOrBlank()) json.put("appPinHash", identity.appPinHash)
        if (!identity.pinSaltHex.isNullOrBlank()) json.put("pinSaltHex", identity.pinSaltHex)

        json.put("contacts", encodeContactsJson(identity.contacts))
        json.put("groups", encodeGroupsJson(identity.groups))
        json.put("avatarPrivacyMode", identity.avatarPrivacyMode)
        if (identity.avatarPrivacyDropIds.isNotEmpty()) {
            json.put("avatarPrivacyDropIds", JSONArray(identity.avatarPrivacyDropIds.toList()))
        }
        return json
    }

    private fun encodeContactsJson(contacts: List<Contact>): JSONArray = JSONArray().apply {
        for (c in contacts) {
            val obj = JSONObject()
                .put("id", c.id)
                .put("alias", c.alias)
                .put("dropId", c.dropId)
                .put("publicKeyArmored", c.publicKeyArmored)
                .put("fingerprint", c.fingerprint)
                .put("addedAt", c.addedAt)
                .put("isVerified", c.isVerified)
                .put("keyChangedWarning", c.keyChangedWarning)
                .put("isPinned", c.isPinned)
                .put("isMuted", c.isMuted)
                .put("isArchived", c.isArchived)
                .put("outgoingRequestPending", c.outgoingRequestPending)
                .put("remoteAllowsUnverifiedMessages", c.remoteAllowsUnverifiedMessages)
            if (c.safetyCode != null) obj.put("safetyCode", c.safetyCode)
            if (c.disappearingTtlSeconds != null) obj.put("disappearingTtlSeconds", c.disappearingTtlSeconds)
            if (!c.avatarBase64.isNullOrBlank()) obj.put("avatarBase64", c.avatarBase64)
            if (!c.avatarHash.isNullOrBlank()) obj.put("avatarHash", c.avatarHash)
            put(obj)
        }
    }

    private fun encodeGroupsJson(groups: List<GroupChat>): JSONArray = JSONArray().apply {
        for (g in groups) {
            val members = JSONArray()
            for (m in g.members) {
                members.put(
                    JSONObject()
                        .put("dropId", m.dropId)
                        .put("alias", m.alias)
                        .put("publicKeyArmored", m.publicKeyArmored)
                        .put("fingerprint", m.fingerprint)
                )
            }
            put(
                JSONObject()
                    .put("id", g.id)
                    .put("name", g.name)
                    .put("groupDropId", g.groupDropId)
                    .put("groupReadToken", g.groupReadToken)
                    .put("sharedKeyBase64", g.sharedKeyBase64)
                    .put("members", members)
                    .put("createdAt", g.createdAt)
                    .put("isAdmin", g.isAdmin)
                    .put("isPinned", g.isPinned)
                    .put("isMuted", g.isMuted)
                    .put("isArchived", g.isArchived)
            )
        }
    }

    private fun decodeIdentityJson(json: JSONObject): StoredIdentity {
        val mine = PgpKeyPairArmored(
            publicKeyArmored = json.getString("publicKeyArmored"),
            privateKeyArmored = json.getString("privateKeyArmored"),
            fingerprint = json.getString("fingerprint"),
            dropId = json.getString("dropId"),
            readToken = json.getString("readToken")
        )
        val peer = if (json.has("peerPublicKeyArmored")) {
            PeerIdentity(
                publicKeyArmored = json.getString("peerPublicKeyArmored"),
                fingerprint = json.optString("peerFingerprint", ""),
                dropId = json.optString("peerDropId", "")
            )
        } else null

        val avatarPrivacyIds = json.optJSONArray("avatarPrivacyDropIds")?.let { arr ->
            buildSet(arr.length()) {
                for (i in 0 until arr.length()) {
                    arr.optString(i, "").takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
        } ?: emptySet()
        val rawAvatarMode = json.optString("avatarPrivacyMode", "").ifBlank {
            AvatarPrivacyMode.ALL_VERIFIED.code
        }

        return StoredIdentity(
            mine = mine,
            peer = peer,
            userAlias = json.optString("userAlias", ""),
            relayUrl = json.optString("relayUrl", ""),
            backupRelayUrl = json.optString("backupRelayUrl", ""),
            myAvatarBase64 = json.optString("myAvatarBase64", null)?.ifBlank { null },
            myAvatarHash = json.optString("myAvatarHash", null)?.ifBlank { null },
            contacts = decodeContactsJson(json.optJSONArray("contacts")),
            groups = decodeGroupsJson(json.optJSONArray("groups")),
            duressPinHash = json.optString("duressPinHash", null)?.ifBlank { null },
            appPinHash = json.optString("appPinHash", null)?.ifBlank { null },
            pinSaltHex = json.optString("pinSaltHex", null)?.ifBlank { null },
            avatarPrivacyMode = rawAvatarMode,
            avatarPrivacyDropIds = avatarPrivacyIds
        )
    }

    private fun decodeContactsJson(array: JSONArray?): List<Contact> {
        if (array == null) return emptyList()
        return List(array.length()) { i ->
            val c = array.getJSONObject(i)
            Contact(
                id = c.optString("id", c.optString("dropId")),
                alias = c.optString("alias", "Peer"),
                dropId = c.getString("dropId"),
                publicKeyArmored = c.getString("publicKeyArmored"),
                fingerprint = c.optString("fingerprint", ""),
                addedAt = c.optLong("addedAt", System.currentTimeMillis()),
                isVerified = c.optBoolean("isVerified", false),
                safetyCode = c.optString("safetyCode", null)?.ifBlank { null },
                disappearingTtlSeconds = if (c.has("disappearingTtlSeconds")) c.getLong("disappearingTtlSeconds") else null,
                avatarBase64 = c.optString("avatarBase64", null)?.ifBlank { null },
                avatarHash = c.optString("avatarHash", null)?.ifBlank { null },
                keyChangedWarning = c.optBoolean("keyChangedWarning", false),
                isPinned = c.optBoolean("isPinned", false),
                isMuted = c.optBoolean("isMuted", false),
                isArchived = c.optBoolean("isArchived", false),
                outgoingRequestPending = c.optBoolean("outgoingRequestPending", false),
                remoteAllowsUnverifiedMessages = c.optBoolean("remoteAllowsUnverifiedMessages", false)
            )
        }
    }

    private fun decodeGroupsJson(array: JSONArray?): List<GroupChat> {
        if (array == null) return emptyList()
        return List(array.length()) { i ->
            val g = array.getJSONObject(i)
            val mArr = g.optJSONArray("members")
            val members = if (mArr == null) emptyList() else List(mArr.length()) { j ->
                val m = mArr.getJSONObject(j)
                GroupMember(
                    dropId = m.getString("dropId"),
                    alias = m.optString("alias", "Member"),
                    publicKeyArmored = m.optString("publicKeyArmored", ""),
                    fingerprint = m.optString("fingerprint", "")
                )
            }
            GroupChat(
                id = g.getString("id"),
                name = g.getString("name"),
                groupDropId = g.getString("groupDropId"),
                groupReadToken = g.getString("groupReadToken"),
                sharedKeyBase64 = g.getString("sharedKeyBase64"),
                members = members,
                createdAt = g.optLong("createdAt", System.currentTimeMillis()),
                isAdmin = g.optBoolean("isAdmin", false),
                isPinned = g.optBoolean("isPinned", false),
                isMuted = g.optBoolean("isMuted", false),
                isArchived = g.optBoolean("isArchived", false)
            )
        }
    }

    /** Persists outgoing sequence counters encrypted under AndroidKeyStore (no plaintext scope Drop-IDs on disk). */
    @Synchronized
    fun saveOutgoingSeqs(seqs: Map<String, Long>) {
        val obj = JSONObject()
        for ((scope, seq) in seqs) {
            if (scope.isNotBlank() && seq in 1L..MAX_SAFE_SEQ) {
                obj.put(scope, seq)
            }
        }
        val plain = obj.toString().toByteArray(Charsets.UTF_8)
        try {
            val (iv, encrypted) = aesGcmEncrypt(getOrCreateKey(), AAD_SEQ, plain, iv = null)
            val file = seqAtomicFile
            val out = file.startWrite()
            try {
                out.write(byteArrayOf(FORMAT_VERSION))
                out.write(iv)
                out.write(encrypted)
                file.finishWrite(out)
            } catch (e: Exception) {
                file.failWrite(out)
                throw e
            }
        } finally {
            plain.fill(0)
        }
    }

    /** Loads Keystore-encrypted outgoing sequence counters; returns empty if absent. */
    @Synchronized
    fun loadOutgoingSeqs(): Map<String, Long> {
        val rawFile = File(context.filesDir, SEQ_FILE_NAME)
        if (!rawFile.exists()) return emptyMap()
        val data = seqAtomicFile.readFully()
        require(data.size > 1 + IV_BYTES + 16 && data[0] == FORMAT_VERSION) { "Unsupported seq file" }
        val iv = data.copyOfRange(1, 1 + IV_BYTES)
        val body = data.copyOfRange(1 + IV_BYTES, data.size)
        val decrypted = try {
            aesGcmDecrypt(getOrCreateKey(), iv, AAD_SEQ, body)
        } finally {
            data.fill(0)
            body.fill(0)
        }
        val jsonStr = String(decrypted, Charsets.UTF_8)
        decrypted.fill(0)
        val json = JSONObject(jsonStr)
        val result = LinkedHashMap<String, Long>(json.length())
        val keys = json.keys()
        while (keys.hasNext()) {
            val scope = keys.next()
            val value = json.optLong(scope, -1L)
            if (scope.isNotBlank() && value in 1L..MAX_SAFE_SEQ) {
                result[scope] = value
            }
        }
        return result
    }

    /** Deletes only the encrypted outgoing sequence counter file. */
    @Synchronized
    fun wipeSeqs() {
        runCatching { seqAtomicFile.delete() }
    }

    @Synchronized
    fun saveScheduledMessages(items: List<ScheduledMessage>) {
        if (items.isEmpty()) {
            wipeScheduledMessages()
            return
        }
        val plain = ScheduledMessageCodec.encode(items).toByteArray(Charsets.UTF_8)
        try {
            val (iv, encrypted) = aesGcmEncrypt(getOrCreateKey(), AAD_SCHEDULED, plain, iv = null)
            val file = scheduledAtomicFile
            val out = file.startWrite()
            try {
                out.write(byteArrayOf(FORMAT_VERSION))
                out.write(iv)
                out.write(encrypted)
                file.finishWrite(out)
            } catch (e: Exception) {
                file.failWrite(out)
                throw e
            }
        } finally {
            plain.fill(0)
        }
    }

    @Synchronized
    fun loadScheduledMessages(): List<ScheduledMessage> {
        val rawFile = File(context.filesDir, SCHEDULED_FILE_NAME)
        if (!rawFile.exists()) return emptyList()
        val data = runCatching { scheduledAtomicFile.readFully() }.getOrNull() ?: return emptyList()
        if (data.size <= 1 + IV_BYTES + 16 || data[0] != FORMAT_VERSION) return emptyList()
        val iv = data.copyOfRange(1, 1 + IV_BYTES)
        val body = data.copyOfRange(1 + IV_BYTES, data.size)
        val decrypted = try {
            aesGcmDecrypt(getOrCreateKey(), iv, AAD_SCHEDULED, body)
        } catch (_: Throwable) {
            return emptyList()
        } finally {
            data.fill(0)
            body.fill(0)
        }
        val jsonStr = String(decrypted, Charsets.UTF_8)
        decrypted.fill(0)
        return ScheduledMessageCodec.decode(jsonStr)
    }

    @Synchronized
    fun wipeScheduledMessages() {
        runCatching { scheduledAtomicFile.delete() }
    }

    /** Deletes the Keystore key, encrypted identity, seq, and scheduled queue files. Safe to call when absent. */
    @Synchronized
    fun wipe() {
        runCatching { atomicFile.delete() }
        runCatching { seqAtomicFile.delete() }
        runCatching { scheduledAtomicFile.delete() }
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
        }
    }
}
