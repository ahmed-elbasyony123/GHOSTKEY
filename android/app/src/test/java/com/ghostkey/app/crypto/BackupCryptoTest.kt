package com.ghostkey.app.crypto

import com.ghostkey.app.util.GhostKeyUtils
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class BackupCryptoTest {

    @Test
    fun encrypt_producesV2With600kIterationsAndRejectsShortPassphrase() {
        val plain = """{"dropId":"abc","secret":true}""".toByteArray(Charsets.UTF_8)

        assertThrows(IllegalArgumentException::class.java) {
            BackupCrypto.encrypt(plain, "11charslong")
        }

        val jsonStr = BackupCrypto.encrypt(plain, "strong-12-char-pass")
        val wrapper = JSONObject(jsonStr)
        assertEquals(2, wrapper.getInt("v"))
        assertEquals(BackupCrypto.KDF_PBKDF2_SHA256, wrapper.getString("kdf"))
        assertEquals(600_000, wrapper.getInt("iter"))

        val decrypted = BackupCrypto.decrypt(jsonStr, "strong-12-char-pass")
        assertArrayEquals(plain, decrypted)

        // Wrong passphrase fails AEAD verification
        assertThrows(Exception::class.java) {
            BackupCrypto.decrypt(jsonStr, "wrong-passphrase-123")
        }
    }

    @Test
    fun decrypt_rejectsDowngradedAndRunawayIterationCounts() {
        val plain = """{"ok":1}""".toByteArray(Charsets.UTF_8)
        val wrapper = JSONObject(BackupCrypto.encrypt(plain, "strong-12-char-pass"))

        val downgraded = JSONObject(wrapper.toString()).put("iter", 100_000).toString()
        assertThrows(IllegalArgumentException::class.java) {
            BackupCrypto.decrypt(downgraded, "strong-12-char-pass")
        }

        val runaway = JSONObject(wrapper.toString()).put("iter", 10_000_000).toString()
        assertThrows(IllegalArgumentException::class.java) {
            BackupCrypto.decrypt(runaway, "strong-12-char-pass")
        }

        val unknownKdf = JSONObject(wrapper.toString()).put("kdf", "none").toString()
        assertThrows(IllegalArgumentException::class.java) {
            BackupCrypto.decrypt(unknownKdf, "strong-12-char-pass")
        }

        val unknownVersion = JSONObject(wrapper.toString()).put("v", 99).toString()
        assertThrows(IllegalArgumentException::class.java) {
            BackupCrypto.decrypt(unknownVersion, "strong-12-char-pass")
        }
    }

    @Test
    fun decrypt_remainsCompatibleWithLegacyV1Backups() {
        val plain = """{"legacy":true}""".toByteArray(Charsets.UTF_8)
        val v1Json = BackupCrypto.encryptLegacyV1(plain, "oldpw1")
        assertEquals(1, JSONObject(v1Json).getInt("v"))
        assertArrayEquals(plain, BackupCrypto.decrypt(v1Json, "oldpw1"))
    }

    @Test
    fun pbkdf2OptimizedLoop_matchesStandardVector() {
        // RFC 7914 / PBKDF2-HMAC-SHA256 test vector: password="password", salt="salt", c=4096, dkLen=32
        val derived = GhostKeyUtils.pbkdf2HmacSha256(
            "password".toCharArray(),
            "salt".toByteArray(Charsets.UTF_8),
            4096,
            32
        )
        assertEquals(
            "c5e478d59288c841aa530db6845c4c8d962893a001ce4e11a4963873aa98134a",
            GhostKeyUtils.bytesToHex(derived)
        )
    }
}
