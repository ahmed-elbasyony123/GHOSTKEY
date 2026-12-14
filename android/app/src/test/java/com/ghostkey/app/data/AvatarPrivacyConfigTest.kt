package com.ghostkey.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AvatarPrivacyConfigTest {

    private fun contact(dropId: String, verified: Boolean, isSelf: Boolean = false) = Contact(
        id = dropId,
        alias = "Peer",
        dropId = dropId,
        publicKeyArmored = "KEY",
        fingerprint = "FP",
        isVerified = verified,
        isSelfChat = isSelf
    )

    @Test
    fun unverifiedContactsAreAlwaysBlockedEvenIfExplicitlyListed() {
        val d1 = "a".repeat(64)
        val unverified = contact(d1, verified = false)

        assertFalse(AvatarPrivacyConfig(AvatarPrivacyMode.ALL_VERIFIED, setOf(d1)).canContactSeeAvatar(unverified))
        assertFalse(AvatarPrivacyConfig(AvatarPrivacyMode.ALLOW_LIST, setOf(d1)).canContactSeeAvatar(unverified))
        assertFalse(AvatarPrivacyConfig(AvatarPrivacyMode.BLOCK_LIST, emptySet()).canContactSeeAvatar(unverified))
        assertFalse(AvatarPrivacyConfig(AvatarPrivacyMode.NOBODY, emptySet()).canContactSeeAvatar(unverified))
    }

    @Test
    fun verifiedContactsFollowAllowBlockAllAndNobodyModes() {
        val d1 = "a".repeat(64)
        val d2 = "b".repeat(64)
        val c1 = contact(d1, verified = true)
        val c2 = contact(d2, verified = true)

        val allMode = AvatarPrivacyConfig(AvatarPrivacyMode.ALL_VERIFIED)
        assertTrue(allMode.canContactSeeAvatar(c1))
        assertTrue(allMode.canContactSeeAvatar(c2))

        val allowMode = AvatarPrivacyConfig(AvatarPrivacyMode.ALLOW_LIST, setOf(d1))
        assertTrue(allowMode.canContactSeeAvatar(c1))
        assertFalse(allowMode.canContactSeeAvatar(c2))

        val blockMode = AvatarPrivacyConfig(AvatarPrivacyMode.BLOCK_LIST, setOf(d1))
        assertFalse(blockMode.canContactSeeAvatar(c1))
        assertTrue(blockMode.canContactSeeAvatar(c2))

        val nobodyMode = AvatarPrivacyConfig(AvatarPrivacyMode.NOBODY, setOf(d1))
        assertFalse(nobodyMode.canContactSeeAvatar(c1))
        assertFalse(nobodyMode.canContactSeeAvatar(c2))
    }
}
