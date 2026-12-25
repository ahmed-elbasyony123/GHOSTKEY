package com.ghostkey.app.crypto

import com.ghostkey.app.util.GhostKeyUtils
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class PinMetadata(
    val appPinHash: String?,
    val duressPinHash: String?,
    val pinSaltHex: String?,
    val lockEnabled: Boolean,
    val hasPinSlot: Boolean,
    val hasAuthSlot: Boolean
)

/**
 * Pure-Kotlin v2 identity vault envelope codec.
 *
 * Separates non-secret-key PIN metadata (device-key encrypted) from the actual identity payload
 * (encrypted under a random 256-bit DEK). When `lockEnabled == true`, the DEK is wrapped ONLY
 * by `pinSlot` (PBKDF2-HMAC-SHA256(AppPIN)) and/or `authSlot` (Keystore user-auth-bound key);
 * `deviceSlot` is NEVER present when locked.
 */
object IdentityVaultCodec {
    const val FORMAT_VERSION_V1: Byte = 1
    const val FORMAT_VERSION_V2: Byte = 2
    const val DEK_BYTES = 32
    const val PIN_KDF_ITERATIONS = 200_000
    const val MAX_PIN_KDF_ITERATIONS = 2_000_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    val AAD_META: ByteArray = "ghostkey-identity-v2-meta".toByteArray(Charsets.UTF_8)
    val AAD_PAYLOAD: ByteArray = "ghostkey-identity-v2-payload".toByteArray(Charsets.UTF_8)
    val AAD_PIN_SLOT: ByteArray = "ghostkey-dek-pin-v2".toByteArray(Charsets.UTF_8)
    val AAD_AUTH_SLOT: ByteArray = "ghostkey-dek-auth-v2".toByteArray(Charsets.UTF_8)
    val AAD_DEVICE_SLOT: ByteArray = "ghostkey-dek-device-v2".toByteArray(Charsets.UTF_8)

    private val secureRandom = SecureRandom()

    fun generateDek(): ByteArray = ByteArray(DEK_BYTES).also { secureRandom.nextBytes(it) }

    fun encryptAesGcm(key: SecretKey, aad: ByteArray, plain: ByteArray, iv: ByteArray? = null): Pair<ByteArray, ByteArray> {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        if (iv != null) cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        else cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(aad)
        val ct = cipher.doFinal(plain)
        return cipher.iv to ct
    }

    fun decryptAesGcm(key: SecretKey, iv: ByteArray, aad: ByteArray, ciphertext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(aad)
        return cipher.doFinal(ciphertext)
    }

    private fun derivePinKey(pin: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val chars = pin.trim().toCharArray()
        val raw = try {
            GhostKeyUtils.pbkdf2HmacSha256(chars, salt, iterations, DEK_BYTES)
        } finally {
            chars.fill('\u0000')
        }
        return SecretKeySpec(raw, "AES").also { raw.fill(0) }
    }

    fun wrapDekWithPin(dek: ByteArray, pin: String, iterations: Int = PIN_KDF_ITERATIONS): JSONObject {
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val key = derivePinKey(pin, salt, iterations)
        val (_, ct) = encryptAesGcm(key, AAD_PIN_SLOT, dek, iv)
        return JSONObject()
            .put("salt", Base64.getEncoder().encodeToString(salt))
            .put("iter", iterations)
            .put("iv", Base64.getEncoder().encodeToString(iv))
            .put("ct", Base64.getEncoder().encodeToString(ct))
    }

    fun unwrapDekWithPin(pinSlot: JSONObject, pin: String): ByteArray? {
        val iter = pinSlot.optInt("iter", -1)
        if (iter !in 1..MAX_PIN_KDF_ITERATIONS) return null
        val salt = runCatching { Base64.getDecoder().decode(pinSlot.getString("salt")) }.getOrNull() ?: return null
        val iv = runCatching { Base64.getDecoder().decode(pinSlot.getString("iv")) }.getOrNull() ?: return null
        val ct = runCatching { Base64.getDecoder().decode(pinSlot.getString("ct")) }.getOrNull() ?: return null
        val key = derivePinKey(pin, salt, iter)
        return runCatching { decryptAesGcm(key, iv, AAD_PIN_SLOT, ct) }.getOrNull()
    }

    fun wrapDekWithKey(dek: ByteArray, key: SecretKey, aad: ByteArray): JSONObject {
        val (iv, ct) = encryptAesGcm(key, aad, dek, iv = null)
        return JSONObject()
            .put("iv", Base64.getEncoder().encodeToString(iv))
            .put("ct", Base64.getEncoder().encodeToString(ct))
    }

    fun unwrapDekWithKey(slot: JSONObject, key: SecretKey, aad: ByteArray): ByteArray {
        val iv = Base64.getDecoder().decode(slot.getString("iv"))
        val ct = Base64.getDecoder().decode(slot.getString("ct"))
        return decryptAesGcm(key, iv, aad, ct)
    }

    fun encodeMetaJson(meta: PinMetadata): ByteArray = JSONObject()
        .put("appPinHash", meta.appPinHash ?: "")
        .put("duressPinHash", meta.duressPinHash ?: "")
        .put("pinSaltHex", meta.pinSaltHex ?: "")
        .put("lockEnabled", meta.lockEnabled)
        .put("hasPinSlot", meta.hasPinSlot)
        .put("hasAuthSlot", meta.hasAuthSlot)
        .toString()
        .toByteArray(Charsets.UTF_8)

    fun decodeMetaJson(bytes: ByteArray): PinMetadata {
        val obj = JSONObject(String(bytes, Charsets.UTF_8))
        return PinMetadata(
            appPinHash = obj.optString("appPinHash", "").ifBlank { null },
            duressPinHash = obj.optString("duressPinHash", "").ifBlank { null },
            pinSaltHex = obj.optString("pinSaltHex", "").ifBlank { null },
            lockEnabled = obj.optBoolean("lockEnabled", false),
            hasPinSlot = obj.optBoolean("hasPinSlot", false),
            hasAuthSlot = obj.optBoolean("hasAuthSlot", false)
        )
    }

    fun encodeV2Envelope(
        metaBytes: ByteArray,
        payloadBytes: ByteArray,
        deviceKey: SecretKey,
        dek: ByteArray,
        lockEnabled: Boolean,
        pinSlot: JSONObject?,
        authSlot: JSONObject?,
        deviceSlot: JSONObject?
    ): ByteArray {
        require(dek.size == DEK_BYTES) { "Invalid DEK length" }
        val effectivePinSlot = if (lockEnabled) pinSlot else null
        val effectiveAuthSlot = if (lockEnabled) authSlot else null
        val effectiveDeviceSlot = if (lockEnabled) null else deviceSlot
        if (lockEnabled) {
            require(effectiveDeviceSlot == null) { "deviceSlot MUST NOT be present when lockEnabled is true" }
            require(effectivePinSlot != null || effectiveAuthSlot != null) {
                "Locked vault requires at least one pinSlot or authSlot"
            }
        } else {
            require(effectiveDeviceSlot != null) { "Unlocked vault requires deviceSlot" }
        }

        val (metaIv, metaCt) = encryptAesGcm(deviceKey, AAD_META, metaBytes, iv = null)
        val dekKey = SecretKeySpec(dek, "AES")
        val payloadIv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val (_, payloadCt) = encryptAesGcm(dekKey, AAD_PAYLOAD, payloadBytes, iv = payloadIv)

        val wrapper = JSONObject()
            .put("v", FORMAT_VERSION_V2.toInt())
            .put(
                "meta",
                JSONObject()
                    .put("iv", Base64.getEncoder().encodeToString(metaIv))
                    .put("ct", Base64.getEncoder().encodeToString(metaCt))
            )
            .put(
                "payload",
                JSONObject()
                    .put("iv", Base64.getEncoder().encodeToString(payloadIv))
                    .put("ct", Base64.getEncoder().encodeToString(payloadCt))
            )
        if (effectivePinSlot != null) wrapper.put("pinSlot", effectivePinSlot)
        if (effectiveAuthSlot != null) wrapper.put("authSlot", effectiveAuthSlot)
        if (effectiveDeviceSlot != null) wrapper.put("deviceSlot", effectiveDeviceSlot)

        val jsonBytes = wrapper.toString().toByteArray(Charsets.UTF_8)
        val out = ByteArray(1 + jsonBytes.size)
        out[0] = FORMAT_VERSION_V2
        System.arraycopy(jsonBytes, 0, out, 1, jsonBytes.size)
        return out
    }

    fun parseV2Wrapper(raw: ByteArray): JSONObject {
        require(raw.size > 2 && raw[0] == FORMAT_VERSION_V2) { "Unsupported v2 vault envelope" }
        return JSONObject(String(raw, 1, raw.size - 1, Charsets.UTF_8))
    }

    fun decryptV2Meta(wrapper: JSONObject, deviceKey: SecretKey): PinMetadata {
        val metaObj = wrapper.getJSONObject("meta")
        val iv = Base64.getDecoder().decode(metaObj.getString("iv"))
        val ct = Base64.getDecoder().decode(metaObj.getString("ct"))
        val plain = decryptAesGcm(deviceKey, iv, AAD_META, ct)
        return try {
            decodeMetaJson(plain)
        } finally {
            plain.fill(0)
        }
    }

    fun decryptV2Payload(wrapper: JSONObject, dek: ByteArray): ByteArray {
        val payloadObj = wrapper.getJSONObject("payload")
        val iv = Base64.getDecoder().decode(payloadObj.getString("iv"))
        val ct = Base64.getDecoder().decode(payloadObj.getString("ct"))
        return decryptAesGcm(SecretKeySpec(dek, "AES"), iv, AAD_PAYLOAD, ct)
    }
}
