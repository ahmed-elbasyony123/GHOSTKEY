package com.ghostkey.app.net

import com.ghostkey.app.util.GhostKeyUtils
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

/**
 * Validated relay configuration imported via QR code, `ghostkey://relay?...` deep link,
 * `https://[www.]owly.software/#relay=...` universal link, or direct `.onion` / `https://` URL.
 */
data class ImportedRelayConfig(
    val primaryUrl: String,
    val backupUrl: String? = null,
    val label: String? = null,
    val isOnion: Boolean
)

/**
 * Strict parser and builder for GhostKey relay onboarding links and QR payloads.
 *
 * Security invariants:
 * - Accepts only Tor v3 `.onion` (`^[a-z2-7]{56}\.onion$`), `https://` clearnet hosts, or
 *   loopback hosts (`127.0.0.1`, `localhost`, `[::1]`).
 * - Rejects clearnet `http://`, RFC1918/unspecified/wildcard aliases (`10.0.2.2`, `0.0.0.0`),
 *   userinfo (`user:pass@`), control/CRLF/bidi characters, dangerous schemes (`javascript:`,
 *   `file:`, `data:`, etc.), path traversal/injection, and overlong URLs (> 512 chars).
 */
object RelayImportParser {

    const val MAX_ENDPOINT_URL_LENGTH = 512
    private const val MAX_RAW_INPUT_LENGTH = 1536
    private const val MAX_LABEL_LENGTH = 48

    private val V3_ONION_HOST_REGEX = Regex("^[a-z2-7]{56}\\.onion$")
    private val BARE_V3_ONION_REGEX = Regex("^[a-z2-7]{56}\\.onion(?::\\d{1,5})?/?$", RegexOption.IGNORE_CASE)
    private val DNS_LABEL_REGEX = Regex("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$")
    private val SAFE_PATH_REGEX = Regex("^(?:/[a-zA-Z0-9._~-]+)*/?$")
    private val PORT_DIGITS_REGEX = Regex("^\\d{1,5}$")
    private val FORBIDDEN_URL_CHARS = Regex("[\\u0000-\\u001F\\u007F\\s<>\"'`\\\\\\u202A-\\u202E\\u200E\\u200F]")
    private val CONTROL_OR_BIDI_CHARS = Regex("[\\u0000-\\u001F\\u007F\\u202A-\\u202E\\u200E\\u200F]")

    private data class ValidatedEndpoint(
        val normalizedUrl: String,
        val isOnion: Boolean,
        val isLoopback: Boolean
    )

    /**
     * Parses any supported relay deep link, universal App Link, or raw relay URL.
     * Returns `null` if the input is malformed, unsupported, or violates security policy.
     */
    fun parse(rawInput: String?): ImportedRelayConfig? {
        if (rawInput == null) return null
        if (CONTROL_OR_BIDI_CHARS.containsMatchIn(rawInput)) return null
        val trimmed = rawInput.trim(' ')
        if (trimmed.isEmpty() || trimmed.length > MAX_RAW_INPUT_LENGTH) return null

        val lower = trimmed.lowercase(Locale.US)
        return when {
            lower.startsWith("ghostkey://") -> parseGhostKeyDeepLink(trimmed)
            isOwlyUniversalLink(lower) -> parseOwlyUniversalLink(trimmed)
            else -> parseRawEndpoint(trimmed)
        }
    }

    /**
     * Returns true when an incoming Android `ACTION_VIEW` URI should be routed to the
     * Relay Import flow rather than Contact Quick-Pair.
     */
    fun isRelayImportIntentUri(rawUri: String?): Boolean {
        if (rawUri.isNullOrBlank()) return false
        val trimmed = rawUri.trim(' ')
        val lower = trimmed.lowercase(Locale.US)
        if (lower.startsWith("ghostkey://relay")) return true
        if (isOwlyUniversalLink(lower)) {
            return hasRelayUniversalParam(trimmed)
        }
        // Direct .onion intent without #pair= fragment
        if ((lower.startsWith("http://") || lower.startsWith("https://")) &&
            lower.contains(".onion") &&
            !lower.contains("pair=")
        ) {
            return parse(trimmed) != null
        }
        return false
    }

    /** Returns true if [url] points to a validated loopback address (e.g. local Ghost Relay testing). */
    fun isLoopbackUrl(url: String): Boolean {
        val validated = validateEndpointUrl(url.trim().trimEnd('/')) ?: return false
        return validated.isLoopback
    }

    /**
     * Builds a canonical `ghostkey://relay?url=...` deep link suitable for QR export or sharing.
     * Throws [IllegalArgumentException] if [primaryUrl] or a non-blank [backupUrl] is invalid.
     */
    fun buildRelayDeepLink(
        primaryUrl: String,
        backupUrl: String? = null,
        label: String? = null
    ): String {
        val validPrimary = validateEndpointUrl(primaryUrl)
            ?: throw IllegalArgumentException("Invalid primary relay URL")
        val validBackup = backupUrl?.trim()?.takeIf { it.isNotEmpty() }?.let { rawBackup ->
            validateEndpointUrl(rawBackup)
                ?: throw IllegalArgumentException("Invalid backup relay URL")
        }
        val cleanLabel = GhostKeyUtils.sanitizeAlias(label, maxLen = MAX_LABEL_LENGTH)

        return buildString {
            append("ghostkey://relay?url=")
            append(encodeParam(validPrimary.normalizedUrl))
            if (validBackup != null && validBackup.normalizedUrl != validPrimary.normalizedUrl) {
                append("&backup=")
                append(encodeParam(validBackup.normalizedUrl))
            }
            if (cleanLabel.isNotEmpty()) {
                append("&name=")
                append(encodeParam(cleanLabel))
            }
        }
    }

    private fun parseGhostKeyDeepLink(trimmed: String): ImportedRelayConfig? {
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        if (!uri.scheme.equals("ghostkey", ignoreCase = true)) return null
        if (!uri.host.equals("relay", ignoreCase = true)) return null
        if (uri.rawUserInfo != null) return null
        if (!uri.rawPath.isNullOrEmpty() && uri.rawPath != "/") return null
        if (!uri.rawFragment.isNullOrEmpty()) return null

        val params = parseParamMap(uri.rawQuery.orEmpty())
        val rawPrimary = params["url"] ?: return null
        val rawBackup = params["backup"]
        val rawName = params["name"] ?: params["label"]
        return buildConfig(rawPrimary, rawBackup, rawName)
    }

    private fun isOwlyUniversalLink(lower: String): Boolean =
        lower.startsWith("https://www.owly.software") || lower.startsWith("https://owly.software")

    private fun hasRelayUniversalParam(trimmed: String): Boolean {
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
        val host = uri.host?.lowercase(Locale.US) ?: return false
        if (host != "owly.software" && host != "www.owly.software") return false
        val queryParams = parseParamMap(uri.rawQuery.orEmpty())
        val fragParams = parseParamMap(uri.rawFragment.orEmpty())
        return queryParams.containsKey("relay") || fragParams.containsKey("relay")
    }

    private fun parseOwlyUniversalLink(trimmed: String): ImportedRelayConfig? {
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        val host = uri.host?.lowercase(Locale.US) ?: return null
        if (host != "owly.software" && host != "www.owly.software") return null
        if (uri.rawUserInfo != null) return null

        val fragParams = parseParamMap(uri.rawFragment.orEmpty())
        val queryParams = parseParamMap(uri.rawQuery.orEmpty())

        // Prefer fragment (#relay=...) so relay addresses are never sent to web servers,
        // while also accepting query (?relay=...) fallback.
        val source = when {
            fragParams.containsKey("relay") -> fragParams
            queryParams.containsKey("relay") -> queryParams
            else -> return null
        }

        val rawRelayValue = source["relay"] ?: return null
        var primaryCandidate = rawRelayValue
        var backupCandidate = source["backup"]
        var labelCandidate = source["name"] ?: source["label"]

        // Support nested format: #relay=url=<encoded>&backup=<optional>&name=<optional>
        // (both URL-encoded as one param value or unencoded with sibling &backup= params).
        if (rawRelayValue.startsWith("url=", ignoreCase = true)) {
            val nested = parseParamMap(rawRelayValue)
            primaryCandidate = nested["url"] ?: return null
            if (backupCandidate == null) backupCandidate = nested["backup"]
            if (labelCandidate == null) labelCandidate = nested["name"] ?: nested["label"]
        }

        return buildConfig(primaryCandidate, backupCandidate, labelCandidate)
    }

    private fun parseRawEndpoint(trimmed: String): ImportedRelayConfig? {
        if (trimmed.length > MAX_ENDPOINT_URL_LENGTH) return null
        val validated = validateEndpointUrl(trimmed) ?: return null
        return ImportedRelayConfig(
            primaryUrl = validated.normalizedUrl,
            backupUrl = null,
            label = null,
            isOnion = validated.isOnion
        )
    }

    private fun buildConfig(
        rawPrimary: String,
        rawBackup: String?,
        rawLabel: String?
    ): ImportedRelayConfig? {
        val primary = validateEndpointUrl(rawPrimary) ?: return null
        val backup = if (!rawBackup.isNullOrEmpty()) {
            validateEndpointUrl(rawBackup) ?: return null
        } else {
            null
        }
        val cleanBackupUrl = backup?.normalizedUrl?.takeIf { it != primary.normalizedUrl }
        val cleanLabel = rawLabel?.let {
            if (CONTROL_OR_BIDI_CHARS.containsMatchIn(it)) return null
            GhostKeyUtils.sanitizeAlias(it, maxLen = MAX_LABEL_LENGTH).ifBlank { null }
        }
        return ImportedRelayConfig(
            primaryUrl = primary.normalizedUrl,
            backupUrl = cleanBackupUrl,
            label = cleanLabel,
            isOnion = primary.isOnion || (backup?.isOnion == true && cleanBackupUrl != null)
        )
    }

    private fun validateEndpointUrl(raw: String): ValidatedEndpoint? {
        if (raw.isEmpty() || raw.length > MAX_ENDPOINT_URL_LENGTH) return null
        if (FORBIDDEN_URL_CHARS.containsMatchIn(raw)) return null

        val candidate = if (BARE_V3_ONION_REGEX.matches(raw)) "http://$raw" else raw
        val lower = candidate.lowercase(Locale.US)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return null

        val schemeSepIdx = candidate.indexOf("://")
        val afterScheme = candidate.substring(schemeSepIdx + 3)
        if (afterScheme.isEmpty()) return null
        if (afterScheme.contains('?') || afterScheme.contains('#')) return null

        val pathStartIdx = afterScheme.indexOf('/')
        val rawAuthority = if (pathStartIdx >= 0) afterScheme.substring(0, pathStartIdx) else afterScheme
        if (rawAuthority.isEmpty() || rawAuthority.contains('@')) return null

        // Validate explicit port syntax strictly before URI parsing
        val portPart = extractRawPort(rawAuthority)
        if (portPart != null) {
            if (!PORT_DIGITS_REGEX.matches(portPart)) return null
            val portNum = portPart.toIntOrNull() ?: return null
            if (portNum !in 1..65535) return null
        }

        val uri = runCatching { URI(candidate) }.getOrNull() ?: return null
        if (uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null) return null

        val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
        if (scheme != "http" && scheme != "https") return null

        val host = uri.host?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() } ?: return null
        if (portPart != null && uri.port !in 1..65535) return null

        val rawPath = uri.rawPath.orEmpty()
        if (rawPath.isNotEmpty()) {
            if (!SAFE_PATH_REGEX.matches(rawPath)) return null
            if (rawPath.split('/').any { it == ".." || it == "." }) return null
        }
        val normalizedPath = rawPath.trimEnd('/')

        val isOnion = host == "onion" || host.endsWith(".onion")
        val isLoopback = isLoopbackHost(host)

        if (isOnion) {
            if (!V3_ONION_HOST_REGEX.matches(host)) return null
        } else if (!isLoopback) {
            if (scheme != "https") return null
            if (!isValidClearnetHost(host)) return null
        }

        val portSuffix = if (uri.port != -1) ":${uri.port}" else ""
        val normalizedUrl = "$scheme://$host$portSuffix$normalizedPath"
        if (normalizedUrl.length > MAX_ENDPOINT_URL_LENGTH) return null

        return ValidatedEndpoint(
            normalizedUrl = normalizedUrl,
            isOnion = isOnion,
            isLoopback = isLoopback
        )
    }

    private fun extractRawPort(rawAuthority: String): String? {
        if (rawAuthority.startsWith("[")) {
            val closeIdx = rawAuthority.indexOf(']')
            if (closeIdx < 0) return ""
            val rest = rawAuthority.substring(closeIdx + 1)
            if (rest.isEmpty()) return null
            if (!rest.startsWith(":")) return ""
            return rest.substring(1)
        }
        val colonIdx = rawAuthority.indexOf(':')
        if (colonIdx < 0) return null
        if (rawAuthority.indexOf(':', colonIdx + 1) >= 0) return ""
        return rawAuthority.substring(colonIdx + 1)
    }

    private fun isLoopbackHost(host: String): Boolean =
        host == "127.0.0.1" || host == "localhost" || host == "[::1]" || host == "::1"

    private fun isValidClearnetHost(host: String): Boolean {
        if (host.length > 253) return false
        if (host.contains(':')) return false
        if (isValidIpv4(host)) {
            val octets = host.split('.').mapNotNull { it.toIntOrNull() }
            if (octets.size != 4) return false
            val (a, b, _, _) = octets
            if (a == 0 || a == 10 || a == 127 ||
                (a == 100 && b in 64..127) ||
                (a == 169 && b == 254) ||
                (a == 172 && b in 16..31) ||
                (a == 192 && b == 168) ||
                a >= 224
            ) return false
            return true
        }
        val labels = host.split('.')
        if (labels.size < 2) return false
        if (labels.last().all(Char::isDigit)) return false
        return labels.all { DNS_LABEL_REGEX.matches(it) }
    }

    private fun isValidIpv4(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4) return false
        return parts.all { part ->
            part.isNotEmpty() &&
                part.all(Char::isDigit) &&
                (part.length == 1 || !part.startsWith('0')) &&
                (part.toIntOrNull() in 0..255)
        }
    }

    private fun parseParamMap(rawQuery: String): Map<String, String> {
        if (rawQuery.isEmpty()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val key = decodeParam(pair.substring(0, eq))?.lowercase(Locale.US) ?: return emptyMap()
            val value = decodeParam(pair.substring(eq + 1)) ?: return emptyMap()
            if (CONTROL_OR_BIDI_CHARS.containsMatchIn(key) || CONTROL_OR_BIDI_CHARS.containsMatchIn(value)) {
                return emptyMap()
            }
            if (!result.containsKey(key)) {
                result[key] = value
            }
        }
        return result
    }

    private fun decodeParam(raw: String): String? =
        runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrNull()

    private fun encodeParam(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
