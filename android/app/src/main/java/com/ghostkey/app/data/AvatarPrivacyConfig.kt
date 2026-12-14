package com.ghostkey.app.data

enum class AvatarPrivacyMode(val code: String) {
    ALL_VERIFIED("all_verified"),
    ALLOW_LIST("allow_list"),
    BLOCK_LIST("block_list"),
    NOBODY("nobody");

    companion object {
        fun fromCode(code: String?): AvatarPrivacyMode =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: ALL_VERIFIED
    }
}

/**
 * Controls which contacts receive the user's profile avatar.
 * Security invariant: Unverified contacts NEVER receive the profile avatar.
 */
data class AvatarPrivacyConfig(
    val mode: AvatarPrivacyMode = AvatarPrivacyMode.ALL_VERIFIED,
    val selectedDropIds: Set<String> = emptySet()
) {
    fun canContactSeeAvatar(contact: Contact): Boolean {
        if (contact.isSelfChat) return true
        if (!contact.isVerified) return false
        return when (mode) {
            AvatarPrivacyMode.ALL_VERIFIED -> true
            AvatarPrivacyMode.NOBODY -> false
            AvatarPrivacyMode.ALLOW_LIST -> contact.dropId in selectedDropIds
            AvatarPrivacyMode.BLOCK_LIST -> contact.dropId !in selectedDropIds
        }
    }
}
