package com.ghostkey.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareIntentSanitizerTest {

    @Test
    fun externalContentUrisAreAcceptedWhileFileOwnProviderAndHttpAreRejected() {
        assertTrue(
            ShareIntentSanitizer.isAllowedExternalShareUri(
                scheme = "content",
                authority = "com.android.providers.media.documents",
                ownPackageName = "com.ghostkey.app"
            )
        )
        assertTrue(
            ShareIntentSanitizer.isAllowedExternalShareUri(
                scheme = "CONTENT",
                authority = "com.google.android.apps.photos.contentprovider",
                ownPackageName = "com.ghostkey.app"
            )
        )

        assertFalse(
            ShareIntentSanitizer.isAllowedExternalShareUri(
                scheme = "file",
                authority = "",
                ownPackageName = "com.ghostkey.app"
            )
        )
        assertFalse(
            ShareIntentSanitizer.isAllowedExternalShareUri(
                scheme = "https",
                authority = "example.com",
                ownPackageName = "com.ghostkey.app"
            )
        )
        assertFalse(
            ShareIntentSanitizer.isAllowedExternalShareUri(
                scheme = "content",
                authority = "com.ghostkey.app.fileprovider",
                ownPackageName = "com.ghostkey.app"
            )
        )
        assertFalse(
            ShareIntentSanitizer.isAllowedExternalShareUri(
                scheme = "content",
                authority = "com.ghostkey.app.debug.fileprovider",
                ownPackageName = "com.ghostkey.app.debug"
            )
        )
        assertFalse(
            ShareIntentSanitizer.isAllowedExternalShareUri(
                scheme = "content",
                authority = "",
                ownPackageName = "com.ghostkey.app"
            )
        )
    }

    @Test
    fun sanitizeSharedTextStripsBidiControlsAndCapsLength() {
        val raw = "  Hello\u202E\u0000 world  "
        assertEquals("Hello world", ShareIntentSanitizer.sanitizeSharedText(raw))

        val huge = "a".repeat(ShareIntentSanitizer.MAX_SHARED_TEXT_CHARS + 500)
        assertEquals(ShareIntentSanitizer.MAX_SHARED_TEXT_CHARS, ShareIntentSanitizer.sanitizeSharedText(huge).length)
    }
}
