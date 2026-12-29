package com.ghostkey.app.crypto

import com.ghostkey.app.util.GhostKeyUtils
import org.bouncycastle.bcpg.ArmoredOutputStream
import org.bouncycastle.bcpg.CompressionAlgorithmTags
import org.bouncycastle.bcpg.ECDHPublicBCPGKey
import org.bouncycastle.bcpg.ECSecretBCPGKey
import org.bouncycastle.bcpg.HashAlgorithmTags
import org.bouncycastle.bcpg.SymmetricKeyAlgorithmTags
import org.bouncycastle.bcpg.sig.KeyFlags
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.jce.spec.ECNamedCurveGenParameterSpec
import org.bouncycastle.math.ec.rfc7748.X25519
import org.bouncycastle.openpgp.*
import org.bouncycastle.openpgp.operator.jcajce.*
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Provider
import java.security.SecureRandom
import java.security.Security
import java.util.Base64
import java.util.Collections
import java.util.Date
import java.util.LinkedHashMap
import java.util.Locale

/**
 * Everything the app needs after creating a new identity.
 * [publicKeyArmored] already carries the "Comment: Drop-ID: ..." header so that a peer who
 * pastes it learns both the PGP key and where to send messages.
 * [readToken] is secret and must never be shared with the peer or put in the public key block.
 */
data class PgpKeyPairArmored(
    val publicKeyArmored: String,
    val privateKeyArmored: String,
    val fingerprint: String,
    val dropId: String,
    val readToken: String
)

enum class SignatureStatus { VERIFIED, UNSIGNED, INVALID_SIGNATURE }

class DecryptedMessage(
    val bytes: ByteArray,
    val signatureStatus: SignatureStatus,
    /** Master-key fingerprint of the signer. Only set when [signatureStatus] is VERIFIED. */
    val signerFingerprint: String?
)

/** What we learn from a pasted peer public key block. */
data class PeerKeyInfo(
    val publicKeyArmored: String,
    val fingerprint: String,
    val dropId: String?,
    val alias: String? = null
)

/**
 * Standalone, self-contained OpenPGP engine for GhostKey (Bouncy Castle 1.78).
 *
 * Keys: Ed25519 (sign/certify primary key) + X25519 (encryption subkey), OpenPGP v4
 * "legacy" packet formats for broad interoperability. All signatures use SHA-256.
 * (SHA-1 only remains where the v4 format itself requires it: key fingerprints and the
 * secret-key checksum; it is never used to sign anything.)
 *
 * Messages are signed first and then encrypted (the signature is inside the ciphertext), so
 * the relay cannot see who signed a message.
 */
object StandalonePgpEngine {

    val bcProvider: Provider = BouncyCastleProvider()

    private val DROP_ID_COMMENT = Regex("""(?im)^Comment:\s*Drop-ID:\s*([0-9a-f]{64})\s*$""")
    private val DROP_ID_USER_ID = Regex("""drop:([0-9a-f]{64})""")
    private val HEX_64 = Regex("^[0-9a-f]{64}$")

    private val secureRandom = SecureRandom()

    // Bounded thread-safe LRU key caches to prevent memory exhaustion
    private class BoundedLruMap<K, V>(private val maxEntries: Int) : LinkedHashMap<K, V>(maxEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean {
            return size > maxEntries
        }
    }

    private val publicKeyCache: MutableMap<String, PGPPublicKey> = Collections.synchronizedMap(BoundedLruMap(100))
    private val publicRingCache: MutableMap<String, PGPPublicKeyRing> = Collections.synchronizedMap(BoundedLruMap(100))
    private val signingKeyCache: MutableMap<String, Pair<PGPSecretKey, PGPPrivateKey>> = Collections.synchronizedMap(BoundedLruMap(50))
    private val secretRingCollectionCache: MutableMap<String, PGPSecretKeyRingCollection> = Collections.synchronizedMap(BoundedLruMap(50))
    private val peerKeyInfoCache: MutableMap<String, PeerKeyInfo> = Collections.synchronizedMap(BoundedLruMap(100))

    fun clearCache() {
        publicKeyCache.clear()
        publicRingCache.clear()
        signingKeyCache.clear()
        secretRingCollectionCache.clear()
        peerKeyInfoCache.clear()
    }

    init {
        try {
            Security.removeProvider(BouncyCastleProvider.PROVIDER_NAME)
        } catch (_: Exception) {}
        Security.insertProviderAt(bcProvider, 1)
    }

    private fun fingerprintCalc() = JcaKeyFingerprintCalculator().setProvider(bcProvider)

    private fun hex(bytes: ByteArray, upper: Boolean = false): String =
        GhostKeyUtils.bytesToHex(bytes, uppercase = upper)

    fun randomHex32(): String = hex(ByteArray(32).also { secureRandom.nextBytes(it) })

    fun isValidHex32(value: String?): Boolean = value != null && HEX_64.matches(value)

    /**
     * Cryptographically derives a dropId from a secret readToken: dropId = SHA-256("drop:" + readToken).
     * Eliminates dropId squatting and front-running entirely (loophole P1).
     */
    fun deriveDropId(readToken: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(("drop:" + readToken.lowercase()).toByteArray(Charsets.UTF_8))
        return hex(digest)
    }

    // ---------------------------------------------------------------------------------------
    // Key generation
    // ---------------------------------------------------------------------------------------

    /**
     * Generate a fresh identity: Ed25519 primary key + X25519 encryption subkey, plus a random
     * 32-byte hex [PgpKeyPairArmored.readToken] and cryptographically derived [PgpKeyPairArmored.dropId].
     *
     * The dropId is also bound into the key's self-certified User ID, so a peer can detect a
     * swapped "Drop-ID" comment header (the armor header itself is not signed).
     */
    fun generateKeyPair(alias: String? = null): PgpKeyPairArmored {
        val readToken = randomHex32()
        val dropId = deriveDropId(readToken)
        val cleanAlias = GhostKeyUtils.sanitizeAlias(alias)
        val userId = if (cleanAlias.isNotBlank()) "$cleanAlias <ghostkey drop:$dropId>" else "ghostkey drop:$dropId"

        val edGen = KeyPairGenerator.getInstance("EdDSA", bcProvider)
        edGen.initialize(ECNamedCurveGenParameterSpec("Ed25519"), secureRandom)
        val masterPgpPair = JcaPGPKeyPair(PGPPublicKey.EDDSA_LEGACY, edGen.generateKeyPair(), Date())

        val xGen = KeyPairGenerator.getInstance("XDH", bcProvider)
        xGen.initialize(ECNamedCurveGenParameterSpec("X25519"), secureRandom)
        val subPgpPair = JcaPGPKeyPair(PGPPublicKey.ECDH, xGen.generateKeyPair(), Date())

        val sha1Calc = JcaPGPDigestCalculatorProviderBuilder().setProvider(bcProvider).build()
            .get(HashAlgorithmTags.SHA1)

        // Empty passphrase: at-rest protection of the private key is handled by the app
        // (Android Keystore encryption), not by an OpenPGP passphrase.
        val encryptor = JcePBESecretKeyEncryptorBuilder(PGPEncryptedData.AES_256, sha1Calc)
            .setProvider(bcProvider)
            .build("".toCharArray())

        val keyRingGen = PGPKeyRingGenerator(
            PGPSignature.POSITIVE_CERTIFICATION,
            masterPgpPair,
            userId,
            sha1Calc,
            buildMasterSubpackets(),
            null,
            JcaPGPContentSignerBuilder(masterPgpPair.publicKey.algorithm, HashAlgorithmTags.SHA256)
                .setProvider(bcProvider),
            encryptor
        )

        val subpacketGen = PGPSignatureSubpacketGenerator()
        subpacketGen.setKeyFlags(false, KeyFlags.ENCRYPT_COMMS or KeyFlags.ENCRYPT_STORAGE)
        keyRingGen.addSubKey(subPgpPair, subpacketGen.generate(), null)

        val secRing = keyRingGen.generateSecretKeyRing()
        val pubRing = keyRingGen.generatePublicKeyRing()

        val pubOut = ByteArrayOutputStream()
        ArmoredOutputStream(pubOut).use {
            it.setHeader("Version", null)
            it.setHeader("Comment", "Drop-ID: $dropId")
            it.write(pubRing.encoded)
        }
        val pubArmored = pubOut.toString(Charsets.UTF_8.name())

        val secOut = ByteArrayOutputStream()
        ArmoredOutputStream(secOut).use {
            it.setHeader("Version", null)
            it.write(secRing.encoded)
        }
        val secArmored = secOut.toString(Charsets.UTF_8.name())

        val fp = hex(pubRing.publicKey.fingerprint, upper = true)

        return PgpKeyPairArmored(pubArmored, secArmored, fp, dropId, readToken)
    }

    private fun buildMasterSubpackets(): PGPSignatureSubpacketVector {
        val gen = PGPSignatureSubpacketGenerator()
        gen.setKeyFlags(false, KeyFlags.SIGN_DATA or KeyFlags.CERTIFY_OTHER)
        gen.setFeature(false, org.bouncycastle.bcpg.sig.Features.FEATURE_MODIFICATION_DETECTION)
        gen.setPreferredSymmetricAlgorithms(
            false,
            intArrayOf(SymmetricKeyAlgorithmTags.AES_256, SymmetricKeyAlgorithmTags.AES_192, SymmetricKeyAlgorithmTags.AES_128)
        )
        gen.setPreferredHashAlgorithms(
            false,
            intArrayOf(HashAlgorithmTags.SHA256, HashAlgorithmTags.SHA384, HashAlgorithmTags.SHA512)
        )
        gen.setPreferredCompressionAlgorithms(
            false,
            intArrayOf(CompressionAlgorithmTags.UNCOMPRESSED, CompressionAlgorithmTags.ZLIB)
        )
        return gen.generate()
    }

    // ---------------------------------------------------------------------------------------
    // Public key parsing
    // ---------------------------------------------------------------------------------------

    private fun readSinglePublicRing(armored: String): PGPPublicKeyRing {
        val trimmed = armored.trim()
        publicRingCache[trimmed]?.let { return it }
        val stream = PGPUtil.getDecoderStream(ByteArrayInputStream(trimmed.toByteArray(Charsets.UTF_8)))
        val collection = PGPPublicKeyRingCollection(stream, fingerprintCalc())
        if (collection.size() > 1) {
            throw IllegalArgumentException("Multiple key rings in public key block are not permitted")
        }
        val ring = collection.firstOrNull()
            ?: throw IllegalArgumentException("No public key ring found in key block")
        publicRingCache[trimmed] = ring
        return ring
    }

    private fun isExpired(key: PGPPublicKey, now: Date): Boolean {
        val validSeconds = key.validSeconds
        if (validSeconds <= 0L) return false
        return key.creationTime.time + validSeconds * 1000L < now.time
    }

    private fun isUsable(key: PGPPublicKey, now: Date): Boolean = !key.isRevoked && !isExpired(key, now)

    private fun findUsableEncryptionKey(ring: PGPPublicKeyRing, now: Date): PGPPublicKey {
        val master = ring.publicKey ?: throw IllegalArgumentException("Missing primary key in key block")
        if (isUsable(master, now)) {
            for (key in ring) {
                if (key.isEncryptionKey && isUsable(key, now) &&
                    (key.keyID == master.keyID || hasValidSubkeyBinding(master, key))
                ) {
                    return key
                }
            }
        }
        throw IllegalArgumentException("No valid (non-revoked, non-expired, bound) encryption key found in text")
    }

    /**
     * Find the encryption subkey of an armored public key block. Revoked or expired subkeys
     * are skipped; if the primary key itself is revoked or expired the whole block is rejected.
     */
    fun readPublicKey(armored: String, now: Date = Date()): PGPPublicKey {
        val trimmed = armored.trim()
        val cached = publicKeyCache[trimmed]
        if (cached != null && isUsable(cached, now)) {
            return cached
        }
        val key = findUsableEncryptionKey(readSinglePublicRing(trimmed), now)
        publicKeyCache[trimmed] = key
        return key
    }

    private fun extractDropIdAndAlias(armored: String, ring: PGPPublicKeyRing): Pair<String?, String?> {
        val fromComment = DROP_ID_COMMENT.find(armored)?.groupValues?.get(1)?.lowercase()
        val aliasRegex = Regex("""^(.*?)\s*<ghostkey\s+drop:""")

        var fromUserId: String? = null
        var extractedAlias: String? = null
        val master = ring.publicKey
        if (master != null) {
            val uids = master.userIDs
            while (uids.hasNext()) {
                val uid = uids.next() as String
                val dropMatch = DROP_ID_USER_ID.find(uid)
                val aliasMatch = aliasRegex.find(uid)
                if (dropMatch != null || aliasMatch != null) {
                    val certValid = selfCertificationValid(master, uid)
                    if (dropMatch != null) {
                        if (!certValid) {
                            throw IllegalArgumentException("Public key User ID has an invalid self-signature")
                        }
                        fromUserId = dropMatch.groupValues[1].lowercase()
                    }
                    if (aliasMatch != null && certValid && extractedAlias == null) {
                        val clean = GhostKeyUtils.sanitizeAlias(aliasMatch.groupValues[1])
                        if (clean.isNotBlank()) extractedAlias = clean
                    }
                }
            }
        }

        if (fromUserId == null) {
            throw IllegalArgumentException("Public key is missing a self-certified Drop-ID User ID")
        }
        if (fromComment != null && fromUserId != fromComment) {
            throw IllegalArgumentException("Drop-ID in the key header does not match the key itself")
        }
        return fromUserId to extractedAlias
    }

    private fun selfCertificationValid(master: PGPPublicKey, userId: String): Boolean {
        val sigs = master.getSignaturesForID(userId) ?: return false
        while (sigs.hasNext()) {
            val sig = sigs.next() as PGPSignature
            if (sig.keyID != master.keyID) continue
            try {
                sig.init(JcaPGPContentVerifierBuilderProvider().setProvider(bcProvider), master)
                if (sig.verifyCertification(userId, master)) return true
            } catch (_: Exception) {
                // try next signature
            }
        }
        return false
    }

    /**
     * Validate a pasted peer key block and return what the app needs to store.
     * Throws IllegalArgumentException if there is no usable encryption key.
     */
    fun parsePeerKey(armored: String): PeerKeyInfo {
        val trimmed = armored.trim()
        return peerKeyInfoCache.getOrPut(trimmed) {
            val ring = readSinglePublicRing(trimmed)
            val encKey = findUsableEncryptionKey(ring, Date())
            publicKeyCache[trimmed] = encKey
            val fp = hex(ring.publicKey.fingerprint, upper = true)
            val (dropId, alias) = extractDropIdAndAlias(trimmed, ring)
            PeerKeyInfo(trimmed, fp, dropId, alias)
        }
    }

    // ---------------------------------------------------------------------------------------
    // Encrypt (sign-then-encrypt)
    // ---------------------------------------------------------------------------------------

    private fun findSigningKey(privateKeyArmored: String): Pair<PGPSecretKey, PGPPrivateKey> {
        val cached = signingKeyCache[privateKeyArmored]
        if (cached != null) return cached

        val privStream = PGPUtil.getDecoderStream(ByteArrayInputStream(privateKeyArmored.toByteArray(Charsets.UTF_8)))
        val ringCollection = PGPSecretKeyRingCollection(privStream, fingerprintCalc())
        val decryptor = JcePBESecretKeyDecryptorBuilder().setProvider(bcProvider).build("".toCharArray())
        for (ring in ringCollection) {
            for (secKey in ring) {
                if (secKey.isSigningKey) {
                    val pair = Pair(secKey, secKey.extractPrivateKey(decryptor))
                    signingKeyCache[privateKeyArmored] = pair
                    return pair
                }
            }
        }
        throw IllegalArgumentException("No signing key found in private key block")
    }

    /**
     * Encrypt [data] for the recipient and sign it with our own key. Signing is mandatory: the
     * signature (SHA-256) lives inside the encrypted message.
     */
    fun encrypt(data: ByteArray, recipientArmoredPubKey: String, senderPrivateKeyArmored: String): String {
        val recipientKey = readPublicKey(recipientArmoredPubKey)
        val (signingSecret, signingPrivate) = findSigningKey(senderPrivateKeyArmored)

        val sigGen = PGPSignatureGenerator(
            JcaPGPContentSignerBuilder(signingSecret.publicKey.algorithm, HashAlgorithmTags.SHA256)
                .setProvider(bcProvider)
        )
        sigGen.init(PGPSignature.BINARY_DOCUMENT, signingPrivate)
        val sigSubpackets = PGPSignatureSubpacketGenerator()
        sigSubpackets.setIssuerFingerprint(false, signingSecret)
        sigGen.setHashedSubpackets(sigSubpackets.generate())

        val encDataGen = PGPEncryptedDataGenerator(
            JcePGPDataEncryptorBuilder(PGPEncryptedData.AES_256)
                .setWithIntegrityPacket(true)
                .setSecureRandom(secureRandom)
                .setProvider(bcProvider)
        )
        encDataGen.addMethod(
            JcePublicKeyKeyEncryptionMethodGenerator(recipientKey).setProvider(bcProvider)
        )

        val out = ByteArrayOutputStream()
        val armoredOut = ArmoredOutputStream(out)
        armoredOut.setHeader("Version", null)
        val encOut = encDataGen.open(armoredOut, ByteArray(4096))

        sigGen.generateOnePassVersion(false).encode(encOut)

        val litDataGen = PGPLiteralDataGenerator()
        val litOut = litDataGen.open(
            encOut,
            PGPLiteralData.BINARY,
            PGPLiteralData.CONSOLE,
            data.size.toLong(),
            Date()
        )
        litOut.write(data)
        sigGen.update(data)
        litOut.close()

        sigGen.generate().encode(encOut)

        encOut.close()
        armoredOut.close()

        return out.toString(Charsets.UTF_8.name())
    }

    // ---------------------------------------------------------------------------------------
    // Decrypt + verify
    // ---------------------------------------------------------------------------------------

    private val acceptedSignatureHashes = setOf(
        HashAlgorithmTags.SHA256, HashAlgorithmTags.SHA384, HashAlgorithmTags.SHA512
    )

    private data class DecryptedStreamContents(
        val literal: ByteArray,
        val onePassList: List<PGPOnePassSignature>,
        val sigList: List<PGPSignature>
    )

    /**
     * Decrypt and verify against a list of candidate public keys (e.g. from all saved contacts).
     */
    fun decryptMulti(
        armoredMessage: String,
        privateKeyArmored: String,
        candidatePeerKeysArmored: List<String>
    ): DecryptedMessage {
        val (pbe, privKey) = extractMatchingEncryptedData(armoredMessage, privateKeyArmored)
        val decryptorFactory = JcePublicKeyDataDecryptorFactoryBuilder().setProvider(bcProvider).build(privKey)
        val algo = pbe.getSymmetricAlgorithm(decryptorFactory)
        if (algo !in setOf(SymmetricKeyAlgorithmTags.AES_256, SymmetricKeyAlgorithmTags.AES_192, SymmetricKeyAlgorithmTags.AES_128)) {
            throw IllegalArgumentException("Insecure or unsupported symmetric algorithm ($algo); AES required")
        }

        val contents = readDecryptedPackets(pbe.getDataStream(decryptorFactory))
        if (!pbe.isIntegrityProtected) {
            throw IllegalArgumentException("Message is not integrity-protected (SEIPD packet required)")
        }
        if (!pbe.verify()) {
            throw IllegalArgumentException("Message integrity check failed (modified or corrupted)")
        }

        val (status, signer) = verifyMessageSignature(
            onePassList = contents.onePassList,
            sigList = contents.sigList,
            literal = contents.literal,
            candidates = candidatePeerKeysArmored
        )
        return DecryptedMessage(contents.literal, status, signer)
    }

    private fun extractMatchingEncryptedData(
        armoredMessage: String,
        privateKeyArmored: String
    ): Pair<PGPPublicKeyEncryptedData, PGPPrivateKey> {
        val privRingCollection = secretRingCollectionCache.getOrPut(privateKeyArmored) {
            val privStream = PGPUtil.getDecoderStream(ByteArrayInputStream(privateKeyArmored.toByteArray(Charsets.UTF_8)))
            PGPSecretKeyRingCollection(privStream, fingerprintCalc())
        }
        val msgStream = PGPUtil.getDecoderStream(ByteArrayInputStream(armoredMessage.toByteArray(Charsets.UTF_8)))
        val pgpFact = PGPObjectFactory(msgStream, fingerprintCalc())

        var obj = pgpFact.nextObject()
        var encList: PGPEncryptedDataList? = null
        while (obj != null) {
            if (obj is PGPEncryptedDataList) {
                encList = obj
                break
            }
            obj = pgpFact.nextObject()
        }
        if (encList == null) throw IllegalArgumentException("No encrypted data found in message")

        val decryptor = JcePBESecretKeyDecryptorBuilder().setProvider(bcProvider).build("".toCharArray())
        for (item in encList) {
            if (item !is PGPPublicKeyEncryptedData) continue
            val secKey = privRingCollection.getSecretKey(item.keyID) ?: continue
            val privKey = runCatching { secKey.extractPrivateKey(decryptor) }.getOrNull() ?: continue
            return item to privKey
        }
        throw IllegalArgumentException("Could not find matching private key to decrypt payload")
    }

    private class BoundedInputStream(
        private val delegate: InputStream,
        private val maxBytes: Int
    ) : InputStream() {
        private var readBytes = 0

        override fun read(): Int {
            if (readBytes >= maxBytes) {
                throw IllegalArgumentException("Decrypted stream exceeded maximum allowed size ($maxBytes bytes)")
            }
            val b = delegate.read()
            if (b != -1) readBytes++
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            val remaining = maxBytes - readBytes
            if (remaining <= 0) {
                throw IllegalArgumentException("Decrypted stream exceeded maximum allowed size ($maxBytes bytes)")
            }
            val n = delegate.read(b, off, minOf(len, remaining))
            if (n > 0) readBytes += n
            return n
        }
    }

    private fun readDecryptedPackets(clearStream: InputStream): DecryptedStreamContents {
        val maxStreamBytes = 26 * 1024 * 1024
        val maxSigPackets = 4
        var plainFact = PGPObjectFactory(BoundedInputStream(clearStream, maxStreamBytes), fingerprintCalc())
        val onePassList = mutableListOf<PGPOnePassSignature>()
        val sigList = mutableListOf<PGPSignature>()
        var literal: ByteArray? = null
        var compressionDepth = 0

        var plainObj = plainFact.nextObject()
        while (plainObj != null) {
            when (plainObj) {
                is PGPCompressedData -> {
                    compressionDepth++
                    if (compressionDepth > 2) {
                        throw IllegalArgumentException("Nested compression depth exceeded limit (possible decompression bomb)")
                    }
                    plainFact = PGPObjectFactory(BoundedInputStream(plainObj.dataStream, maxStreamBytes), fingerprintCalc())
                }
                is PGPOnePassSignatureList -> {
                    if (onePassList.size + plainObj.size() > maxSigPackets) {
                        throw IllegalArgumentException("Too many one-pass signature packets")
                    }
                    repeat(plainObj.size()) { i -> onePassList.add(plainObj.get(i)) }
                }
                is PGPLiteralData -> {
                    literal = GhostKeyUtils.readStreamLimited(plainObj.inputStream, 25 * 1024 * 1024)
                        ?: throw IllegalArgumentException("Decrypted plaintext exceeds maximum allowed size (25 MB)")
                }
                is PGPSignatureList -> {
                    if (sigList.size + plainObj.size() > maxSigPackets) {
                        throw IllegalArgumentException("Too many signature packets")
                    }
                    repeat(plainObj.size()) { i -> sigList.add(plainObj.get(i)) }
                }
            }
            plainObj = plainFact.nextObject()
        }
        val body = literal ?: throw IllegalArgumentException("Expected literal data in decrypted stream")
        return DecryptedStreamContents(body, onePassList, sigList)
    }

    private fun verifyMessageSignature(
        onePassList: List<PGPOnePassSignature>,
        sigList: List<PGPSignature>,
        literal: ByteArray,
        candidates: List<String>
    ): Pair<SignatureStatus, String?> {
        if (onePassList.isEmpty() && sigList.isEmpty()) return SignatureStatus.UNSIGNED to null
        val now = Date()
        for (ops in onePassList) {
            val sig = sigList.firstOrNull { it.keyID == ops.keyID } ?: continue
            if (sig.signatureType != PGPSignature.BINARY_DOCUMENT || sig.hashAlgorithm !in acceptedSignatureHashes) {
                continue
            }
            for (candArmored in candidates) {
                if (candArmored.isBlank()) continue
                val verifiedFp = verifyAgainstCandidate(ops, sig, literal, candArmored, now)
                if (verifiedFp != null) return SignatureStatus.VERIFIED to verifiedFp
            }
        }
        return SignatureStatus.INVALID_SIGNATURE to null
    }

    private fun verifyAgainstCandidate(
        ops: PGPOnePassSignature,
        sig: PGPSignature,
        literal: ByteArray,
        candidateArmored: String,
        now: Date
    ): String? = runCatching {
        val ring = readSinglePublicRing(candidateArmored)
        val signingKey = ring.getPublicKey(ops.keyID) ?: return@runCatching null
        val masterKey = ring.publicKey ?: return@runCatching null
        if (!isUsable(masterKey, now) || !isUsable(signingKey, now) || !hasSignDataFlag(masterKey, signingKey)) {
            return@runCatching null
        }
        if (signingKey.keyID != masterKey.keyID && !hasValidSubkeyBinding(masterKey, signingKey, requireBackSig = true)) {
            return@runCatching null
        }
        ops.init(JcaPGPContentVerifierBuilderProvider().setProvider(bcProvider), signingKey)
        ops.update(literal)
        if (ops.verify(sig)) hex(masterKey.fingerprint, upper = true) else null
    }.getOrNull()

    private fun hasValidSubkeyBinding(
        masterKey: PGPPublicKey,
        signingKey: PGPPublicKey,
        requireBackSig: Boolean = false
    ): Boolean {
        val sigs = signingKey.signatures ?: return false
        val verifier = JcaPGPContentVerifierBuilderProvider().setProvider(bcProvider)
        while (sigs.hasNext()) {
            val sigItem = sigs.next() as? PGPSignature ?: continue
            if (sigItem.signatureType != PGPSignature.SUBKEY_BINDING || sigItem.keyID != masterKey.keyID) continue
            val validBinding = runCatching {
                sigItem.init(verifier, masterKey)
                sigItem.verifyCertification(masterKey, signingKey)
            }.getOrDefault(false)
            if (!validBinding) continue
            if (!requireBackSig) return true

            val embedded = runCatching { sigItem.hashedSubPackets?.embeddedSignatures }.getOrNull() ?: continue
            for (i in 0 until embedded.size()) {
                val backSig = embedded.get(i)
                if (backSig.signatureType != PGPSignature.PRIMARYKEY_BINDING) continue
                val validBack = runCatching {
                    backSig.init(verifier, signingKey)
                    backSig.verifyCertification(masterKey, signingKey)
                }.getOrDefault(false)
                if (validBack) return true
            }
        }
        return false
    }

    private fun hasSignDataFlag(masterKey: PGPPublicKey, key: PGPPublicKey): Boolean {
        val algo = key.algorithm
        if (algo != org.bouncycastle.bcpg.PublicKeyAlgorithmTags.EDDSA &&
            algo != org.bouncycastle.bcpg.PublicKeyAlgorithmTags.EDDSA_LEGACY &&
            algo != org.bouncycastle.bcpg.PublicKeyAlgorithmTags.ECDSA &&
            algo != org.bouncycastle.bcpg.PublicKeyAlgorithmTags.RSA_GENERAL &&
            algo != org.bouncycastle.bcpg.PublicKeyAlgorithmTags.RSA_SIGN) {
            return false
        }
        val verifier = JcaPGPContentVerifierBuilderProvider().setProvider(bcProvider)
        val sigs = key.signatures
        while (sigs.hasNext()) {
            val sig = sigs.next() as? PGPSignature ?: continue
            if (sig.keyID != masterKey.keyID) continue
            val valid = runCatching {
                sig.init(verifier, masterKey)
                if (key.keyID == masterKey.keyID) {
                    sig.signatureType in intArrayOf(
                        PGPSignature.POSITIVE_CERTIFICATION,
                        PGPSignature.CASUAL_CERTIFICATION,
                        PGPSignature.NO_CERTIFICATION,
                        PGPSignature.DEFAULT_CERTIFICATION,
                        PGPSignature.DIRECT_KEY
                    ) && verifyMasterSig(sig, masterKey)
                } else {
                    sig.signatureType == PGPSignature.SUBKEY_BINDING && sig.verifyCertification(masterKey, key)
                }
            }.getOrDefault(false)
            if (!valid) continue
            val hashedSubpackets = sig.hashedSubPackets ?: continue
            val keyFlags = hashedSubpackets.keyFlags
            if (keyFlags != 0) {
                return (keyFlags and (KeyFlags.SIGN_DATA or KeyFlags.CERTIFY_OTHER)) != 0
            }
        }
        return true
    }

    private fun verifyMasterSig(sig: PGPSignature, masterKey: PGPPublicKey): Boolean {
        if (sig.signatureType == PGPSignature.DIRECT_KEY) {
            return sig.verifyCertification(masterKey)
        }
        val uids = masterKey.userIDs
        while (uids.hasNext()) {
            val uid = uids.next() as String
            if (sig.verifyCertification(uid, masterKey)) return true
        }
        return false
    }

    /**
     * Derives a symmetric 32-byte pairwise secret from our X25519 encryption subkey and a peer's
     * X25519 encryption subkey, domain-separated for rotating BLE recipient tags.
     */
    fun derivePairwiseSecret(myPrivateKeyArmored: String, peerPublicKeyArmored: String): ByteArray? {
        return runCatching {
            val privRingCollection = secretRingCollectionCache.getOrPut(myPrivateKeyArmored) {
                val privStream = PGPUtil.getDecoderStream(ByteArrayInputStream(myPrivateKeyArmored.toByteArray(Charsets.UTF_8)))
                PGPSecretKeyRingCollection(privStream, fingerprintCalc())
            }
            val decryptor = JcePBESecretKeyDecryptorBuilder().setProvider(bcProvider).build("".toCharArray())
            var myPrivKey: PGPPrivateKey? = null
            for (ring in privRingCollection) {
                for (secKey in ring) {
                    if (secKey.publicKey.isEncryptionKey && secKey.publicKey.algorithm == PGPPublicKey.ECDH) {
                        myPrivKey = secKey.extractPrivateKey(decryptor)
                        break
                    }
                }
                if (myPrivKey != null) break
            }
            val peerEncKey = readPublicKey(peerPublicKeyArmored)
            if (myPrivKey == null || peerEncKey.algorithm != PGPPublicKey.ECDH) return@runCatching null

            val ecPriv = myPrivKey.privateKeyDataPacket as? ECSecretBCPGKey ?: return@runCatching null
            val ecPub = peerEncKey.publicKeyPacket.key as? ECDHPublicBCPGKey ?: return@runCatching null

            // OpenPGP v4 Curve25519 public points carry a 0x40 prefix byte + 32-byte little-endian u-coordinate.
            val rawPubEncoded = ecPub.encodedPoint.toByteArray()
            val pubBytes = when {
                rawPubEncoded.size == 33 && rawPubEncoded[0] == 0x40.toByte() -> rawPubEncoded.copyOfRange(1, 33)
                rawPubEncoded.size == 32 -> rawPubEncoded
                rawPubEncoded.size < 32 -> ByteArray(32).also {
                    System.arraycopy(rawPubEncoded, 0, it, 32 - rawPubEncoded.size, rawPubEncoded.size)
                }
                else -> return@runCatching null
            }

            // OpenPGP v4 Curve25519 secret scalar MPI is big-endian; RFC 7748 X25519 expects little-endian.
            val rawPrivMag = ecPriv.x.toByteArray()
            val privBe = ByteArray(32)
            val srcOffset = if (rawPrivMag.size > 32) rawPrivMag.size - 32 else 0
            val copyLen = minOf(rawPrivMag.size, 32)
            System.arraycopy(rawPrivMag, srcOffset, privBe, 32 - copyLen, copyLen)
            val privLe = ByteArray(32) { i -> privBe[31 - i] }
            rawPrivMag.fill(0)
            privBe.fill(0)

            val sharedRaw = ByteArray(32)
            try {
                X25519.scalarMult(privLe, 0, pubBytes, 0, sharedRaw, 0)
                if (sharedRaw.all { it == 0.toByte() }) return@runCatching null
                val md = MessageDigest.getInstance("SHA-256")
                md.update("gk-ble-pairwise-v1:".toByteArray(Charsets.UTF_8))
                md.update(sharedRaw)
                md.digest()
            } finally {
                privLe.fill(0)
                sharedRaw.fill(0)
            }
        }.getOrNull()
    }

    /** Signs a LAN mesh authentication challenge with our primary Ed25519 OpenPGP signing key. */
    fun signChallenge(challenge: String, privateKeyArmored: String): String {
        val (signingSecret, signingPrivate) = findSigningKey(privateKeyArmored)
        val sigGen = PGPSignatureGenerator(
            JcaPGPContentSignerBuilder(signingSecret.publicKey.algorithm, HashAlgorithmTags.SHA256)
                .setProvider(bcProvider)
        )
        sigGen.init(PGPSignature.BINARY_DOCUMENT, signingPrivate)
        val msgBytes = "ghostkey-lan-auth-v1:$challenge".toByteArray(Charsets.UTF_8)
        sigGen.update(msgBytes)
        val out = ByteArrayOutputStream()
        sigGen.generate().encode(out)
        return Base64.getEncoder().encodeToString(out.toByteArray())
    }

    /** Verifies a LAN mesh authentication challenge proof against a known contact's OpenPGP public key. */
    fun verifyChallenge(challenge: String, proofBase64: String, peerPublicKeyArmored: String): Boolean {
        if (challenge.isBlank() || proofBase64.isBlank() || peerPublicKeyArmored.isBlank()) return false
        return runCatching {
            val sigBytes = Base64.getDecoder().decode(proofBase64)
            val fact = PGPObjectFactory(ByteArrayInputStream(sigBytes), fingerprintCalc())
            val sigList = fact.nextObject() as? PGPSignatureList ?: return@runCatching false
            if (sigList.isEmpty) return@runCatching false
            val sig = sigList.get(0)
            if (sig.signatureType != PGPSignature.BINARY_DOCUMENT || sig.hashAlgorithm !in acceptedSignatureHashes) {
                return@runCatching false
            }
            val now = Date()
            val ring = readSinglePublicRing(peerPublicKeyArmored)
            val signingKey = ring.getPublicKey(sig.keyID) ?: return@runCatching false
            val masterKey = ring.publicKey ?: return@runCatching false
            if (!isUsable(masterKey, now) || !isUsable(signingKey, now) || !hasSignDataFlag(masterKey, signingKey)) {
                return@runCatching false
            }
            if (signingKey.keyID != masterKey.keyID && !hasValidSubkeyBinding(masterKey, signingKey, requireBackSig = true)) {
                return@runCatching false
            }
            sig.init(JcaPGPContentVerifierBuilderProvider().setProvider(bcProvider), signingKey)
            sig.update("ghostkey-lan-auth-v1:$challenge".toByteArray(Charsets.UTF_8))
            sig.verify()
        }.getOrDefault(false)
    }

    // ---------------------------------------------------------------------------------------
    // Safety code
    // ---------------------------------------------------------------------------------------

    /**
     * Unified 30-digit Safety Code. Both sides compute it from the two key fingerprints (order
     * independent) and compare it out-of-band, which helps detect a swapped public key.
     */
    fun generateSafetyCode(fp1: String, fp2: String): String {
        val clean1 = fp1.replace(" ", "").trim().uppercase()
        val clean2 = fp2.replace(" ", "").trim().uppercase()
        val sorted = listOf(clean1, clean2).sorted().joinToString(":")
        val md = MessageDigest.getInstance("SHA-256")
        val hash = md.digest(sorted.toByteArray(Charsets.UTF_8))

        val fullDigits = StringBuilder()
        for (i in 0 until 6) {
            val b1 = hash[i * 2].toInt() and 0xFF
            val b2 = hash[i * 2 + 1].toInt() and 0xFF
            val num = ((b1 shl 8) or b2) % 100000
            fullDigits.append(String.format(Locale.US, "%05d", num))
        }
        return fullDigits.toString().chunked(5).joinToString(" ")
    }
}
