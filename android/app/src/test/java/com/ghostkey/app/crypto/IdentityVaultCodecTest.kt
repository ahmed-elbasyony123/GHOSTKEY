package com.ghostkey.app.crypto

import org.junit.Assert.*
import org.junit.Test
import javax.crypto.spec.SecretKeySpec

class IdentityVaultCodecTest {

    private fun testDeviceKey(): SecretKeySpec = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")

    @Test
    fun lockedV2Envelope_omitsDeviceSlotAndRequiresPinOrAuthSlotToDecrypt() {
        val deviceKey = testDeviceKey()
        val dek = IdentityVaultCodec.generateDek()
        val meta = PinMetadata(
            appPinHash = "hash-app",
            duressPinHash = "hash-duress",
            pinSaltHex = "00112233",
            lockEnabled = true,
            hasPinSlot = true,
            hasAuthSlot = false
        )
        val payload = """{"privateKey":"SUPER_SECRET"}""".toByteArray(Charsets.UTF_8)
        val pinSlot = IdentityVaultCodec.wrapDekWithPin(dek, "246810", iterations = 2_000)

        val encoded = IdentityVaultCodec.encodeV2Envelope(
            metaBytes = IdentityVaultCodec.encodeMetaJson(meta),
            payloadBytes = payload,
            deviceKey = deviceKey,
            dek = dek,
            lockEnabled = true,
            pinSlot = pinSlot,
            authSlot = null,
            deviceSlot = null
        )

        val wrapper = IdentityVaultCodec.parseV2Wrapper(encoded)
        assertFalse("deviceSlot must never exist when locked", wrapper.has("deviceSlot"))
        assertTrue(wrapper.has("pinSlot"))

        // Metadata decrypts with device key without exposing private payload
        val decodedMeta = IdentityVaultCodec.decryptV2Meta(wrapper, deviceKey)
        assertTrue(decodedMeta.lockEnabled)
        assertEquals("hash-app", decodedMeta.appPinHash)

        // Wrong PIN fails to unwrap DEK
        assertNull(IdentityVaultCodec.unwrapDekWithPin(wrapper.getJSONObject("pinSlot"), "000000"))

        // Correct PIN unwraps DEK and decrypts payload
        val unwrappedDek = IdentityVaultCodec.unwrapDekWithPin(wrapper.getJSONObject("pinSlot"), "246810")
        assertNotNull(unwrappedDek)
        assertArrayEquals(payload, IdentityVaultCodec.decryptV2Payload(wrapper, unwrappedDek!!))
    }

    @Test
    fun lockedV2Envelope_rejectsWritingWithoutPinOrAuthSlot() {
        val deviceKey = testDeviceKey()
        val dek = IdentityVaultCodec.generateDek()
        assertThrows(IllegalArgumentException::class.java) {
            IdentityVaultCodec.encodeV2Envelope(
                metaBytes = IdentityVaultCodec.encodeMetaJson(
                    PinMetadata(null, null, null, lockEnabled = true, hasPinSlot = false, hasAuthSlot = false)
                ),
                payloadBytes = "secret".toByteArray(),
                deviceKey = deviceKey,
                dek = dek,
                lockEnabled = true,
                pinSlot = null,
                authSlot = null,
                deviceSlot = IdentityVaultCodec.wrapDekWithKey(dek, deviceKey, IdentityVaultCodec.AAD_DEVICE_SLOT)
            )
        }
    }

    @Test
    fun unlockedV2Envelope_roundTripsWithDeviceSlot() {
        val deviceKey = testDeviceKey()
        val dek = IdentityVaultCodec.generateDek()
        val payload = """{"unlocked":true}""".toByteArray(Charsets.UTF_8)
        val deviceSlot = IdentityVaultCodec.wrapDekWithKey(dek, deviceKey, IdentityVaultCodec.AAD_DEVICE_SLOT)

        val encoded = IdentityVaultCodec.encodeV2Envelope(
            metaBytes = IdentityVaultCodec.encodeMetaJson(
                PinMetadata(null, null, null, lockEnabled = false, hasPinSlot = false, hasAuthSlot = false)
            ),
            payloadBytes = payload,
            deviceKey = deviceKey,
            dek = dek,
            lockEnabled = false,
            pinSlot = null,
            authSlot = null,
            deviceSlot = deviceSlot
        )

        val wrapper = IdentityVaultCodec.parseV2Wrapper(encoded)
        assertTrue(wrapper.has("deviceSlot"))
        assertFalse(wrapper.has("pinSlot"))
        val unwrapped = IdentityVaultCodec.unwrapDekWithKey(
            wrapper.getJSONObject("deviceSlot"),
            deviceKey,
            IdentityVaultCodec.AAD_DEVICE_SLOT
        )
        assertArrayEquals(payload, IdentityVaultCodec.decryptV2Payload(wrapper, unwrapped))
    }
}
