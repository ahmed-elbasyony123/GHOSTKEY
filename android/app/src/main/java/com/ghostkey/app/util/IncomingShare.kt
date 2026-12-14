package com.ghostkey.app.util

import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import java.util.Locale

data class IncomingSharePayload(
    val text: String = "",
    val mediaUris: List<Uri> = emptyList(),
    val mimeType: String = ""
) {
    val hasContent: Boolean
        get() = text.isNotBlank() || mediaUris.isNotEmpty()
}

/**
 * Validates external Android Share intents (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`).
 *
 * Security invariants:
 * - Only accepts external `content://` URIs (blocks `file://` path leaks and clearnet URLs).
 * - Blocks GhostKey's own FileProvider/package authority to prevent private file exfiltration.
 * - Caps shared item count ([MAX_SHARED_MEDIA_ITEMS]) and text length ([MAX_SHARED_TEXT_CHARS]).
 */
object ShareIntentSanitizer {
    const val MAX_SHARED_MEDIA_ITEMS = 10
    const val MAX_SHARED_TEXT_CHARS = 16_000
    private val STRIP_CONTROL_CHARS = Regex("[\\u0000\\u202A-\\u202E\\u200E\\u200F]")

    fun isAllowedExternalShareUri(scheme: String?, authority: String?, ownPackageName: String): Boolean {
        val cleanScheme = scheme?.trim()?.lowercase(Locale.US) ?: return false
        if (cleanScheme != "content") return false
        val cleanAuthority = authority?.trim()?.lowercase(Locale.US).orEmpty()
        if (cleanAuthority.isEmpty()) return false
        val cleanPkg = ownPackageName.trim().lowercase(Locale.US)
        if (cleanPkg.isNotEmpty() && (cleanAuthority == cleanPkg || cleanAuthority.startsWith("$cleanPkg."))) {
            return false
        }
        return true
    }

    fun sanitizeSharedText(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw.replace(STRIP_CONTROL_CHARS, "").trim().take(MAX_SHARED_TEXT_CHARS)
    }

    fun extractFromIntent(intent: Intent?, ownPackageName: String): IncomingSharePayload? {
        if (intent == null) return null
        val action = intent.action ?: return null
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return null

        val extraText = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        val extraSubject = intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT)?.toString()
        val text = sanitizeSharedText(extraText).ifBlank { sanitizeSharedText(extraSubject) }

        val candidateUris = ArrayList<Uri>()
        when (action) {
            Intent.ACTION_SEND -> {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let {
                    candidateUris.add(it)
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let {
                    candidateUris.addAll(it)
                }
            }
        }

        if (candidateUris.isEmpty()) {
            val clip = intent.clipData
            if (clip != null) {
                for (i in 0 until clip.itemCount) {
                    clip.getItemAt(i)?.uri?.let { candidateUris.add(it) }
                }
            }
        }

        val safeUris = candidateUris
            .asSequence()
            .filter { isAllowedExternalShareUri(it.scheme, it.authority, ownPackageName) }
            .distinct()
            .take(MAX_SHARED_MEDIA_ITEMS)
            .toList()

        val payload = IncomingSharePayload(
            text = text,
            mediaUris = safeUris,
            mimeType = intent.type?.trim().orEmpty()
        )
        return payload.takeIf { it.hasContent }
    }
}
