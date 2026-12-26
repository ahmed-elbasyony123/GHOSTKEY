package com.ghostkey.app.data

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.UserNotAuthenticatedException
import android.util.AtomicFile
import com.ghostkey.app.crypto.BackupCrypto
import com.ghostkey.app.crypto.IdentityVaultCodec
import com.ghostkey.app.crypto.PgpKeyPairArmored
import com.ghostkey.app.crypto.PinMetadata
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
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
 * encrypted with an AES-256-GCM data encryption key (DEK).
 *
 * - When unlocked mode is used (no App Lock), the DEK is wrapped by the AndroidKeyStore device key.
 * - When App Lock is enabled, the vault uses format v2: metadata (PIN hashes/salt only) is
 *   encrypted under the device key while the identity DEK is wrapped ONLY by `pinSlot`
 *   (PBKDF2-HMAC-SHA256(AppPIN)) and/or `authSlot` (Keystore user-authentication-bound key).
 *   `deviceSlot` is NEVER written when locked.
 *
 * Messages remain strictly in volatile RAM.
 */
class SecureStore(private val context: Context) {

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "ghostkey_identity_v2"
        private const val AUTH_KEY_ALIAS = "ghostkey_identity_auth_v1"
        private const val FILE_NAME = "identity.v2.enc"
        private const val SEQ_FILE_NAME = "seq.v2.enc"
        private const val SCHEDULED_FILE_NAME = "ghostkey_scheduled_v1.enc"
        private const val REPLAY_FILE_NAME = "replay.v1.enc"
        private const val LOCKOUT_FILE_NAME = "pin_lockout.v1.enc"
        private const val MAX_SAFE_SEQ = 9_007_199_254_740_991L
        private const val FORMAT_VERSION: Byte = IdentityVaultCodec.FORMAT_VERSION_V1
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
        private val AAD_LOCAL = "ghostkey-identity-v1".toByteArray(Charsets.UTF_8)
        private val AAD_SEQ = "ghostkey-seq-v1".toByteArray(Charsets.UTF_8)
        private val AAD_SCHEDULED = "ghostkey-scheduled-v1".toByteArray(Charsets.UTF_8)
        private val AAD_REPLAY = "ghostkey-replay-v1".toByteArray(Charsets.UTF_8)
        private val AAD_LOCKOUT = "ghostkey-lockout-v1".toByteArray(Charsets.UTF_8)
    }

    private val atomicFile: AtomicFile get() = AtomicFile(File(context.filesDir, FILE_NAME))
    private val seqAtomicFile: AtomicFile get() = AtomicFile(File(context.filesDir, SEQ_FILE_NAME))
    private val scheduledAtomicFile: AtomicFile get() = AtomicFile(File(context.filesDir, SCHEDULED_FILE_NAME))
    private val replayAtomicFile: AtomicFile get() = AtomicFile(File(context.filesDir, REPLAY_FILE_NAME))
    private val lockoutAtomicFile: AtomicFile get() = AtomicFile(File(context.filesDir, LOCKOUT_FILE_NAME))

    private var activeDek: ByteArray? = null
    private var activeLockEnabled: Boolean = false
    private var cachedPinSlot: JSONObject? = null
    private var cachedAuthSlot: JSONObject? = null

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

    private fun getOrCreateAuthKey(): SecretKey? {
        return runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            (keyStore.getKey(AUTH_KEY_ALIAS, null) as? SecretKey)?.let { return it }

            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val builder = KeyGenParameterSpec.Builder(
                AUTH_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(true)
                .setInvalidatedByBiometricEnrollment(false)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setUserAuthenticationParameters(
                    30,
                    KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL
                )
            } else {
                @Suppress("DEPRECATION")
                builder.setUserAuthenticationValidityDurationSeconds(30)
            }
            generator.init(builder.build())
            generator.generateKey()
        }.getOrNull()
    }

    private fun readRawIdentityBytes(): ByteArray? {
        val rawFile = File(context.filesDir, FILE_NAME)
        if (!rawFile.exists()) return null
        return runCatching { atomicFile.readFully() }.getOrNull()
    }

    private fun writeAtomic(file: AtomicFile, bytes: ByteArray) {
        val out = file.startWrite()
        try {
            out.write(bytes)
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
    }

    @Synchronized
    fun lockSession() {
        activeDek?.fill(0)
        activeDek = null
    }

    /**
     * Loads ONLY non-key PIN metadata without decrypting the identity payload.
     * Supports v2 envelopes directly and falls back to reading legacy v1 hashes for migration.
     */
    @Synchronized
    fun loadPinMetadata(): PinMetadata? {
        val data = readRawIdentityBytes() ?: return null
        return try {
            when (data.firstOrNull()) {
                IdentityVaultCodec.FORMAT_VERSION_V2 -> {
                    val wrapper = IdentityVaultCodec.parseV2Wrapper(data)
                    val meta = IdentityVaultCodec.decryptV2Meta(wrapper, getOrCreateKey())
                    cachedPinSlot = wrapper.optJSONObject("pinSlot")
                    cachedAuthSlot = wrapper.optJSONObject("authSlot")
                    activeLockEnabled = meta.lockEnabled
                    meta.copy(
                        hasPinSlot = cachedPinSlot != null,
                        hasAuthSlot = cachedAuthSlot != null
                    )
                }
                FORMAT_VERSION -> {
                    // Legacy v1 file — decrypt transiently solely to extract PIN hashes for migration
                    val legacy = loadLegacyV1(data)
                    PinMetadata(
                        appPinHash = legacy.appPinHash,
                        duressPinHash = legacy.duressPinHash,
                        pinSaltHex = legacy.pinSaltHex,
                        lockEnabled = !legacy.appPinHash.isNullOrBlank(),
                        hasPinSlot = false,
                        hasAuthSlot = false
                    )
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        } finally {
            data.fill(0)
        }
    }

    /**
     * Unwraps the identity DEK using the user's App PIN.
     * For legacy v1 vaults, initializes a fresh DEK ready to upgrade to v2 on next [save].
     */
    @Synchronized
    fun unlockWithPin(pin: String, enableDeviceAuth: Boolean = false): Boolean {
        val data = readRawIdentityBytes() ?: return false
        return try {
            when (data.firstOrNull()) {
                IdentityVaultCodec.FORMAT_VERSION_V2 -> {
                    val wrapper = IdentityVaultCodec.parseV2Wrapper(data)
                    val pinSlot = wrapper.optJSONObject("pinSlot")
                    if (pinSlot == null) {
                        // Vault is currently stored with deviceSlot (e.g., right after backup restore).
                        // Unwrap it, upgrade to a PIN-locked v2 envelope, and remove deviceSlot.
                        val deviceSlot = wrapper.optJSONObject("deviceSlot") ?: return false
                        val deviceKey = getOrCreateKey()
                        val dek = IdentityVaultCodec.unwrapDekWithKey(
                            deviceSlot,
                            deviceKey,
                            IdentityVaultCodec.AAD_DEVICE_SLOT
                        )
                        val payloadBytes = IdentityVaultCodec.decryptV2Payload(wrapper, dek)
                        val identity = try {
                            decodeIdentityJson(JSONObject(String(payloadBytes, Charsets.UTF_8)))
                        } finally {
                            payloadBytes.fill(0)
                        }
                        activeDek?.fill(0)
                        activeDek = dek
                        activeLockEnabled = true
                        cachedPinSlot = IdentityVaultCodec.wrapDekWithPin(dek, pin)
                        cachedAuthSlot = if (enableDeviceAuth) {
                            getOrCreateAuthKey()?.let { authKey ->
                                runCatching {
                                    IdentityVaultCodec.wrapDekWithKey(dek, authKey, IdentityVaultCodec.AAD_AUTH_SLOT)
                                }.getOrNull()
                            }
                        } else {
                            null
                        }
                        save(identity)
                        return true
                    }
                    val dek = IdentityVaultCodec.unwrapDekWithPin(pinSlot, pin) ?: return false
                    activeDek?.fill(0)
                    activeDek = dek
                    cachedPinSlot = pinSlot
                    cachedAuthSlot = wrapper.optJSONObject("authSlot")
                    activeLockEnabled = true
                    if (enableDeviceAuth && cachedAuthSlot == null) {
                        val authKey = getOrCreateAuthKey()
                        if (authKey != null) {
                            cachedAuthSlot = runCatching {
                                IdentityVaultCodec.wrapDekWithKey(dek, authKey, IdentityVaultCodec.AAD_AUTH_SLOT)
                            }.getOrNull()
                        }
                    }
                    true
                }
                FORMAT_VERSION -> {
                    val legacy = loadLegacyV1(data)
                    val dek = IdentityVaultCodec.generateDek()
                    activeDek?.fill(0)
                    activeDek = dek
                    activeLockEnabled = true
                    cachedPinSlot = IdentityVaultCodec.wrapDekWithPin(dek, pin)
                    if (enableDeviceAuth) {
                        val authKey = getOrCreateAuthKey()
                        if (authKey != null) {
                            cachedAuthSlot = runCatching {
                                IdentityVaultCodec.wrapDekWithKey(dek, authKey, IdentityVaultCodec.AAD_AUTH_SLOT)
                            }.getOrNull()
                        }
                    }
                    save(legacy)
                    true
                }
                else -> false
            }
        } catch (_: Exception) {
            false
        } finally {
            data.fill(0)
        }
    }

    /**
     * Unwraps the identity DEK using the user-authentication-bound Keystore key (`authSlot`).
     * Returns `false` if the user has not recently authenticated, no `authSlot` exists, or the
     * Keystore key was invalidated.
     */
    @Synchronized
    fun unlockWithDeviceAuth(): Boolean {
        val data = readRawIdentityBytes() ?: return false
        return try {
            when (data.firstOrNull()) {
                IdentityVaultCodec.FORMAT_VERSION_V2 -> {
                    val wrapper = IdentityVaultCodec.parseV2Wrapper(data)
                    val authSlot = wrapper.optJSONObject("authSlot") ?: return false
                    val authKey = getOrCreateAuthKey() ?: return false
                    val dek = IdentityVaultCodec.unwrapDekWithKey(
                        authSlot,
                        authKey,
                        IdentityVaultCodec.AAD_AUTH_SLOT
                    )
                    activeDek?.fill(0)
                    activeDek = dek
                    cachedPinSlot = wrapper.optJSONObject("pinSlot")
                    cachedAuthSlot = authSlot
                    activeLockEnabled = true
                    true
                }
                FORMAT_VERSION -> {
                    // Legacy v1 vault has no authSlot yet; keep compatible until lock slots are configured.
                    true
                }
                else -> false
            }
        } catch (_: UserNotAuthenticatedException) {
            false
        } catch (_: KeyPermanentlyInvalidatedException) {
            false
        } catch (_: Exception) {
            false
        } finally {
            data.fill(0)
        }
    }

    /**
     * Configures v2 vault lock slots. When [lockEnabled] is true, `deviceSlot` is never written
     * and the DEK is wrapped only by `pinSlot` (if [appPin] provided or already cached) and/or
     * `authSlot` (if [enableDeviceAuth] is true and a user-auth Keystore key can be used).
     */
    @Synchronized
    fun configureLockSlots(
        lockEnabled: Boolean,
        appPin: String? = null,
        clearPinSlot: Boolean = false,
        enableDeviceAuth: Boolean = false
    ): Boolean {
        if (!lockEnabled) {
            if (activeDek == null) activeDek = IdentityVaultCodec.generateDek()
            activeLockEnabled = false
            cachedPinSlot = null
            cachedAuthSlot = null
            return true
        }
        val dek = activeDek ?: run {
            if (clearPinSlot || !appPin.isNullOrBlank()) {
                IdentityVaultCodec.generateDek().also { activeDek = it }
            } else {
                // Locked without active DEK: do not replace DEK and desynchronize existing slots.
                return cachedPinSlot != null || cachedAuthSlot != null
            }
        }
        if (clearPinSlot) {
            cachedPinSlot = null
        } else if (!appPin.isNullOrBlank()) {
            cachedPinSlot = IdentityVaultCodec.wrapDekWithPin(dek, appPin)
        }
        if (enableDeviceAuth) {
            val authKey = getOrCreateAuthKey()
            if (authKey != null) {
                val wrapped = runCatching {
                    IdentityVaultCodec.wrapDekWithKey(dek, authKey, IdentityVaultCodec.AAD_AUTH_SLOT)
                }.getOrNull()
                if (wrapped != null) cachedAuthSlot = wrapped
            }
        } else {
            cachedAuthSlot = null
        }
        activeLockEnabled = cachedPinSlot != null || cachedAuthSlot != null
        return activeLockEnabled
    }

    @Synchronized
    fun save(identity: StoredIdentity) {
        val plain = encodeIdentityJson(identity).toString().toByteArray(Charsets.UTF_8)
        try {
            val deviceKey = getOrCreateKey()
            val lockedWithSlot = activeLockEnabled && (cachedPinSlot != null || cachedAuthSlot != null)
            val dek = if (lockedWithSlot) {
                activeDek ?: throw SecurityException("Identity vault is locked; unlock before saving")
            } else {
                activeDek ?: IdentityVaultCodec.generateDek().also { activeDek = it }
            }
            val meta = PinMetadata(
                appPinHash = identity.appPinHash,
                duressPinHash = identity.duressPinHash,
                pinSaltHex = identity.pinSaltHex,
                lockEnabled = lockedWithSlot,
                hasPinSlot = lockedWithSlot && cachedPinSlot != null,
                hasAuthSlot = lockedWithSlot && cachedAuthSlot != null
            )
            val metaBytes = IdentityVaultCodec.encodeMetaJson(meta)
            val deviceSlot = if (lockedWithSlot) {
                null
            } else {
                IdentityVaultCodec.wrapDekWithKey(dek, deviceKey, IdentityVaultCodec.AAD_DEVICE_SLOT)
            }
            val envelope = try {
                IdentityVaultCodec.encodeV2Envelope(
                    metaBytes = metaBytes,
                    payloadBytes = plain,
                    deviceKey = deviceKey,
                    dek = dek,
                    lockEnabled = lockedWithSlot,
                    pinSlot = cachedPinSlot,
                    authSlot = cachedAuthSlot,
                    deviceSlot = deviceSlot
                )
            } finally {
                metaBytes.fill(0)
            }
            writeAtomic(atomicFile, envelope)
        } finally {
            plain.fill(0)
        }
    }

    /** Throws if the file is missing, corrupt, locked without an unwrapped DEK, or invalidated. */
    @Synchronized
    fun load(): StoredIdentity {
        val data = atomicFile.readFully()
        return try {
            when (data.firstOrNull()) {
                IdentityVaultCodec.FORMAT_VERSION_V2 -> loadV2(data)
                FORMAT_VERSION -> loadLegacyV1(data)
                else -> throw IllegalArgumentException("Unsupported identity file")
            }
        } finally {
            data.fill(0)
        }
    }

    private fun loadLegacyV1(data: ByteArray): StoredIdentity {
        require(data.size > 1 + IV_BYTES + 16 && data[0] == FORMAT_VERSION) { "Unsupported identity file" }
        val iv = data.copyOfRange(1, 1 + IV_BYTES)
        val body = data.copyOfRange(1 + IV_BYTES, data.size)
        val decrypted = try {
            aesGcmDecrypt(getOrCreateKey(), iv, AAD_LOCAL, body)
        } finally {
            body.fill(0)
        }
        val jsonStr = String(decrypted, Charsets.UTF_8)
        decrypted.fill(0)
        return decodeIdentityJson(JSONObject(jsonStr))
    }

    private fun loadV2(data: ByteArray): StoredIdentity {
        val wrapper = IdentityVaultCodec.parseV2Wrapper(data)
        val deviceKey = getOrCreateKey()
        val meta = IdentityVaultCodec.decryptV2Meta(wrapper, deviceKey)
        cachedPinSlot = wrapper.optJSONObject("pinSlot")
        cachedAuthSlot = wrapper.optJSONObject("authSlot")
        activeLockEnabled = meta.lockEnabled

        val dek = if (meta.lockEnabled) {
            activeDek ?: throw SecurityException("Identity vault is locked")
        } else {
            val deviceSlot = wrapper.optJSONObject("deviceSlot")
                ?: throw SecurityException("Identity vault missing device slot")
            IdentityVaultCodec.unwrapDekWithKey(
                deviceSlot,
                deviceKey,
                IdentityVaultCodec.AAD_DEVICE_SLOT
            ).also {
                activeDek?.fill(0)
                activeDek = it
            }
        }

        val decrypted = IdentityVaultCodec.decryptV2Payload(wrapper, dek)
        val jsonStr = String(decrypted, Charsets.UTF_8)
        decrypted.fill(0)
        return decodeIdentityJson(JSONObject(jsonStr))
    }

    fun exportEncryptedBackup(identity: StoredIdentity, passphrase: String): String {
        val plain = encodeIdentityJson(identity).toString().toByteArray(Charsets.UTF_8)
        return try {
            BackupCrypto.encrypt(plain, passphrase)
        } finally {
            plain.fill(0)
        }
    }

    fun importEncryptedBackup(backupJson: String, passphrase: String): StoredIdentity {
        val plain = BackupCrypto.decrypt(backupJson, passphrase)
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

    @Synchronized
    fun saveReplayState(json: String) {
        saveEncryptedTextBlob(replayAtomicFile, AAD_REPLAY, json)
    }

    @Synchronized
    fun loadReplayState(): String? = loadEncryptedTextBlob(replayAtomicFile, REPLAY_FILE_NAME, AAD_REPLAY)

    @Synchronized
    fun wipeReplayState() {
        runCatching { replayAtomicFile.delete() }
    }

    @Synchronized
    fun savePinLockout(json: String) {
        saveEncryptedTextBlob(lockoutAtomicFile, AAD_LOCKOUT, json)
    }

    @Synchronized
    fun loadPinLockout(): String? = loadEncryptedTextBlob(lockoutAtomicFile, LOCKOUT_FILE_NAME, AAD_LOCKOUT)

    @Synchronized
    fun wipePinLockout() {
        runCatching { lockoutAtomicFile.delete() }
    }

    private fun saveEncryptedTextBlob(file: AtomicFile, aad: ByteArray, json: String) {
        val plain = json.toByteArray(Charsets.UTF_8)
        try {
            val (iv, encrypted) = aesGcmEncrypt(getOrCreateKey(), aad, plain, iv = null)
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

    private fun loadEncryptedTextBlob(file: AtomicFile, fileName: String, aad: ByteArray): String? {
        val rawFile = File(context.filesDir, fileName)
        if (!rawFile.exists()) return null
        val data = runCatching { file.readFully() }.getOrNull() ?: return null
        if (data.size <= 1 + IV_BYTES + 16 || data[0] != FORMAT_VERSION) return null
        val iv = data.copyOfRange(1, 1 + IV_BYTES)
        val body = data.copyOfRange(1 + IV_BYTES, data.size)
        val decrypted = try {
            aesGcmDecrypt(getOrCreateKey(), iv, aad, body)
        } catch (_: Throwable) {
            return null
        } finally {
            data.fill(0)
            body.fill(0)
        }
        val jsonStr = String(decrypted, Charsets.UTF_8)
        decrypted.fill(0)
        return jsonStr
    }

    /** Deletes the Keystore keys, encrypted identity, seq, scheduled, replay, and lockout files. */
    @Synchronized
    fun wipe() {
        lockSession()
        cachedPinSlot = null
        cachedAuthSlot = null
        activeLockEnabled = false
        runCatching { atomicFile.delete() }
        runCatching { seqAtomicFile.delete() }
        runCatching { scheduledAtomicFile.delete() }
        runCatching { replayAtomicFile.delete() }
        runCatching { lockoutAtomicFile.delete() }
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
            if (keyStore.containsAlias(AUTH_KEY_ALIAS)) keyStore.deleteEntry(AUTH_KEY_ALIAS)
        }
    }
}
