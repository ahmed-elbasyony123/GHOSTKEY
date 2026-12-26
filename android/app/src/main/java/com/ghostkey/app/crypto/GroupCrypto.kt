package com.ghostkey.app.crypto

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.KeyGenerator

/**
 * Generates 256-bit group metadata keys for group invite/wire schema compatibility.
 *
 * All group messages and control events are delivered exclusively as individually signed and
 * encrypted per-member OpenPGP envelopes (never unsigned shared-key ciphertexts).
 */
object GroupCrypto {
    private const val AES_KEY_SIZE = 256
    private val random = SecureRandom()

    fun generateGroupKey(): String {
        val keyGen = KeyGenerator.getInstance("AES")
        keyGen.init(AES_KEY_SIZE, random)
        val encoded = keyGen.generateKey().encoded
        return try {
            Base64.getEncoder().encodeToString(encoded)
        } finally {
            encoded.fill(0)
        }
    }
}
