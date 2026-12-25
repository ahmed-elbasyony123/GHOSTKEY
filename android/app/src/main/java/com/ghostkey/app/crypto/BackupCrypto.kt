package com.ghostkey.app.crypto

import com.ghostkey.app.util.GhostKeyUtils
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure-Kotlin versioned backup encryption (AES-256-GCM + PBKDF2-HMAC-SHA256).
 *
 * - Exports format v2: minimum 12-char passphrase, 600,000 PBKDF2-HMAC-SHA256 iterations,
 *   explicit `kdf`/`iter` metadata, and v2 AAD.
 * - Imports both v1 (legacy 100,000 iterations, v1 AAD) and v2 (rejects downgrade < 600,000
 *   or runaway > 5,000,000 iterations).
 */
object BackupCrypto {
    const val MIN_EXPORT_PASSPHRASE_LENGTH = 12
    const val FORMAT_VERSION_V1 = 1
    const val FORMAT_VERSION_V2 = 2
    const val PBKDF2_ITERATIONS_V1 = 100_000
    const val PBKDF2_ITERATIONS_V2 = 600_000
    const val MAX_ALLOWED_ITERATIONS = 5_000_000
    const val KDF_PBKDF2_SHA256 = "pbkdf2-sha256"

    private const val IV_BYTES = 12
    private const val SALT_BYTES = 16
    private const val TAG_BITS = 128
    private val AAD_V1 = "ghostkey-backup-v1".toByteArray(Charsets.UTF_8)
    private val AAD_V2 = "ghostkey-backup-v2".toByteArray(Charsets.UTF_8)
    private val secureRandom = SecureRandom()

    fun encrypt(plainJsonUtf8: ByteArray, passphrase: String): String {
        require(passphrase.length >= MIN_EXPORT_PASSPHRASE_LENGTH) {
            "Backup passphrase must be at least $MIN_EXPORT_PASSPHRASE_LENGTH characters"
        }
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val key = deriveKey(passphrase, salt, PBKDF2_ITERATIONS_V2)
        val ct = aesGcmEncrypt(key, iv, AAD_V2, plainJsonUtf8)
        return JSONObject()
            .put("v", FORMAT_VERSION_V2)
            .put("kdf", KDF_PBKDF2_SHA256)
            .put("iter", PBKDF2_ITERATIONS_V2)
            .put("salt", Base64.getEncoder().encodeToString(salt))
            .put("iv", Base64.getEncoder().encodeToString(iv))
            .put("ct", Base64.getEncoder().encodeToString(ct))
            .toString()
    }

    /** Test/migration helper for producing legacy v1 envelopes. */
    internal fun encryptLegacyV1(plainJsonUtf8: ByteArray, passphrase: String): String {
        require(passphrase.length >= 6) { "Backup passphrase must be at least 6 characters" }
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val key = deriveKey(passphrase, salt, PBKDF2_ITERATIONS_V1)
        val ct = aesGcmEncrypt(key, iv, AAD_V1, plainJsonUtf8)
        return JSONObject()
            .put("v", FORMAT_VERSION_V1)
            .put("salt", Base64.getEncoder().encodeToString(salt))
            .put("iv", Base64.getEncoder().encodeToString(iv))
            .put("ct", Base64.getEncoder().encodeToString(ct))
            .toString()
    }

    fun decrypt(backupJson: String, passphrase: String): ByteArray {
        require(passphrase.isNotEmpty()) { "Passphrase is required" }
        val wrapper = JSONObject(backupJson.trim())
        val version = wrapper.optInt("v", -1)
        val iterations: Int
        val aad: ByteArray
        when (version) {
            FORMAT_VERSION_V1 -> {
                iterations = PBKDF2_ITERATIONS_V1
                aad = AAD_V1
            }
            FORMAT_VERSION_V2 -> {
                val kdf = wrapper.optString("kdf", "")
                require(kdf == KDF_PBKDF2_SHA256) { "Unsupported backup KDF" }
                val rawIter = wrapper.optInt("iter", -1)
                require(rawIter in PBKDF2_ITERATIONS_V2..MAX_ALLOWED_ITERATIONS) {
                    "Unsupported backup KDF iteration count"
                }
                iterations = rawIter
                aad = AAD_V2
            }
            else -> throw IllegalArgumentException("Unsupported backup format version")
        }
        val salt = Base64.getDecoder().decode(wrapper.getString("salt"))
        val iv = Base64.getDecoder().decode(wrapper.getString("iv"))
        val ct = Base64.getDecoder().decode(wrapper.getString("ct"))
        val key = deriveKey(passphrase, salt, iterations)
        return aesGcmDecrypt(key, iv, aad, ct)
    }

    private fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val chars = passphrase.toCharArray()
        val raw = try {
            GhostKeyUtils.pbkdf2HmacSha256(chars, salt, iterations, 32)
        } finally {
            chars.fill('\u0000')
        }
        return SecretKeySpec(raw, "AES").also { raw.fill(0) }
    }

    private fun aesGcmEncrypt(key: SecretKeySpec, iv: ByteArray, aad: ByteArray, plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(aad)
        return cipher.doFinal(plain)
    }

    private fun aesGcmDecrypt(key: SecretKeySpec, iv: ByteArray, aad: ByteArray, ciphertext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(aad)
        return cipher.doFinal(ciphertext)
    }
}
