package com.ghostkey.app.crypto

import org.bouncycastle.bcpg.ArmoredOutputStream
import org.bouncycastle.jce.spec.ECNamedCurveGenParameterSpec
import org.bouncycastle.openpgp.PGPPublicKey
import org.bouncycastle.openpgp.PGPPublicKeyRing
import org.bouncycastle.openpgp.operator.jcajce.JcaKeyFingerprintCalculator
import org.bouncycastle.openpgp.operator.jcajce.JcaPGPKeyPair
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.KeyPairGenerator
import java.util.Date
import java.util.Locale

class CryptoAndVaultLogicTest {

    @Test
    fun pgpEngine_signEncryptDecryptRoundTrip() {
        val alice = StandalonePgpEngine.generateKeyPair("Alice")
        val bob = StandalonePgpEngine.generateKeyPair("Bob")

        assertTrue(StandalonePgpEngine.isValidHex32(alice.dropId))
        assertTrue(StandalonePgpEngine.isValidHex32(alice.readToken))
        assertEquals(alice.dropId, StandalonePgpEngine.deriveDropId(alice.readToken))

        val sasAB = StandalonePgpEngine.generateSafetyCode(alice.fingerprint, bob.fingerprint)
        val sasBA = StandalonePgpEngine.generateSafetyCode(bob.fingerprint, alice.fingerprint)
        assertEquals(sasAB, sasBA)

        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            val sasAr = StandalonePgpEngine.generateSafetyCode(alice.fingerprint, bob.fingerprint)
            assertEquals(sasAB, sasAr)
            assertTrue(sasAr.all { it in '0'..'9' || it == ' ' })
        } finally {
            Locale.setDefault(prevLocale)
        }

        val message = "Secret GhostKey payload".toByteArray()
        val armor = StandalonePgpEngine.encrypt(message, bob.publicKeyArmored, alice.privateKeyArmored)
        val decrypted = StandalonePgpEngine.decryptMulti(armor, bob.privateKeyArmored, listOf(alice.publicKeyArmored))

        assertArrayEquals(message, decrypted.bytes)
        assertEquals(SignatureStatus.VERIFIED, decrypted.signatureStatus)
        assertEquals(alice.fingerprint, decrypted.signerFingerprint)
    }

    @Test
    fun pgpEngine_rejectsKeyWithoutSignedDropUserIdAndUnboundEncryptionSubkey() {
        val bob = StandalonePgpEngine.generateKeyPair("Bob")
        val ring = PGPPublicKeyRing(
            org.bouncycastle.openpgp.PGPUtil.getDecoderStream(ByteArrayInputStream(bob.publicKeyArmored.toByteArray())),
            JcaKeyFingerprintCalculator().setProvider(StandalonePgpEngine.bcProvider)
        )
        val master = ring.publicKey
        val xGen = KeyPairGenerator.getInstance("XDH", StandalonePgpEngine.bcProvider)
        xGen.initialize(ECNamedCurveGenParameterSpec("X25519"))
        val rogueSub = JcaPGPKeyPair(PGPPublicKey.ECDH, xGen.generateKeyPair(), Date()).publicKey

        // Build key ring with ONLY master + unbound rogue encryption subkey
        val tamperedRing = PGPPublicKeyRing.insertPublicKey(
            PGPPublicKeyRing.removePublicKey(ring, ring.getPublicKeys().asSequence().first { it.isEncryptionKey }),
            rogueSub
        )
        val out = ByteArrayOutputStream()
        ArmoredOutputStream(out).use {
            it.setHeader("Comment", "Drop-ID: ${bob.dropId}")
            it.write(tamperedRing.encoded)
        }
        assertThrows(IllegalArgumentException::class.java) {
            StandalonePgpEngine.parsePeerKey(out.toString(Charsets.UTF_8.name()))
        }

        // Key with unsigned Comment Drop-ID and no drop: User ID must be rejected
        val edGen = KeyPairGenerator.getInstance("EdDSA", StandalonePgpEngine.bcProvider)
        edGen.initialize(ECNamedCurveGenParameterSpec("Ed25519"))
        val noDropMaster = JcaPGPKeyPair(PGPPublicKey.EDDSA_LEGACY, edGen.generateKeyPair(), Date()).publicKey
        val noDropOut = ByteArrayOutputStream()
        ArmoredOutputStream(noDropOut).use {
            it.setHeader("Comment", "Drop-ID: ${"a".repeat(64)}")
            it.write(noDropMaster.encoded)
        }
        assertThrows(IllegalArgumentException::class.java) {
            StandalonePgpEngine.parsePeerKey(noDropOut.toString(Charsets.UTF_8.name()))
        }
    }

    @Test
    fun groupCrypto_encryptDecryptAndRejectsWrongKey() {
        val key1 = GroupCrypto.generateGroupKey()
        val key2 = GroupCrypto.generateGroupKey()
        val plain = "Group message".toByteArray()

        val ct = GroupCrypto.encrypt(plain, key1)
        assertArrayEquals(plain, GroupCrypto.decrypt(ct, key1))

        try {
            GroupCrypto.decrypt(ct, key2)
            fail("Expected decryption with wrong key to fail")
        } catch (_: Exception) {
            // expected AEAD tag verification failure
        }
    }

    @Test
    fun pgpEngine_derivePairwiseSecretIsSymmetricAndNonTrivial() {
        val alice = StandalonePgpEngine.generateKeyPair("Alice")
        val bob = StandalonePgpEngine.generateKeyPair("Bob")
        val carol = StandalonePgpEngine.generateKeyPair("Carol")

        val ab = StandalonePgpEngine.derivePairwiseSecret(alice.privateKeyArmored, bob.publicKeyArmored)
        val ba = StandalonePgpEngine.derivePairwiseSecret(bob.privateKeyArmored, alice.publicKeyArmored)
        val ac = StandalonePgpEngine.derivePairwiseSecret(alice.privateKeyArmored, carol.publicKeyArmored)

        assertNotNull(ab)
        assertNotNull(ba)
        assertNotNull(ac)
        assertEquals(32, ab!!.size)
        assertFalse(ab.all { it == 0.toByte() })
        assertArrayEquals("Pairwise ECDH secret must match on both sides", ab, ba)
        assertFalse("Distinct peers must yield distinct secrets", ab.contentEquals(ac))
    }

    @Test
    fun pgpEngine_challengeSignAndVerifyMatchesExpectedPeer() {
        val alice = StandalonePgpEngine.generateKeyPair("Alice")
        val bob = StandalonePgpEngine.generateKeyPair("Bob")

        val proof = StandalonePgpEngine.signChallenge("lan-challenge-42", alice.privateKeyArmored)
        assertTrue(StandalonePgpEngine.verifyChallenge("lan-challenge-42", proof, alice.publicKeyArmored))
        assertFalse(StandalonePgpEngine.verifyChallenge("wrong-challenge", proof, alice.publicKeyArmored))
        assertFalse(StandalonePgpEngine.verifyChallenge("lan-challenge-42", proof, bob.publicKeyArmored))
    }
}
