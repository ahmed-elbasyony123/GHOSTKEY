package com.ghostkey.app.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URI
import java.net.NetworkInterface
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

internal object GhostKeyUtils {
    private val ALIAS_CONTROL_CHARS = Regex("[\\r\\n\\t\\u202A-\\u202E\\u200E\\u200F<>]")
    private val CLOCK_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.US).withZone(ZoneId.systemDefault())
    private val AR_MONTHS = listOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )
    private val EN_MONTHS_SHORT = listOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )
    private val HEX_LOWER = "0123456789abcdef".toCharArray()
    private val HEX_UPPER = "0123456789ABCDEF".toCharArray()

    fun sanitizeAlias(raw: String?, maxLen: Int = 64): String =
        raw?.trim()?.replace(ALIAS_CONTROL_CHARS, "")?.take(maxLen)?.trim().orEmpty()

    private val FORBIDDEN_RELAY_URL_CHARS = Regex("[\\u0000-\\u001F\\u007F\\s<>\"'`\\\\\\u202A-\\u202E\\u200E\\u200F]")
    private val PORT_DIGITS_REGEX = Regex("^\\d{1,5}$")

    private fun isOnionOrLoopbackHost(host: String): Boolean {
        val h = host.trim().trimEnd('.').lowercase(Locale.US)
        return h == "127.0.0.1" ||
            h == "localhost" ||
            h == "::1" ||
            h == "[::1]" ||
            (h.endsWith(".onion") && h.length > 6)
    }

    private fun isStrictIpv4Address(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4) return false
        return parts.all { part ->
            part.isNotEmpty() &&
                part.all(Char::isDigit) &&
                (part.length == 1 || !part.startsWith('0')) &&
                (part.toIntOrNull() in 0..255)
        }
    }

    private fun isDisallowedClearnetIp(host: String): Boolean {
        if (isStrictIpv4Address(host)) {
            val octets = host.split('.').mapNotNull { it.toIntOrNull() }
            if (octets.size != 4) return true
            val (a, b, _, _) = octets
            return a == 0 ||
                a == 10 ||
                a == 127 ||
                (a == 100 && b in 64..127) ||
                (a == 169 && b == 254) ||
                (a == 172 && b in 16..31) ||
                (a == 192 && b == 168) ||
                a >= 224
        }
        // Reject bracketed/raw IPv6 literals for clearnet relays (loopback [::1] is handled separately)
        if (host.contains(':')) return true
        // Reject obfuscated/non-canonical IPv4 literals (e.g., octal 0177.0.0.1 or decimal 2130706433)
        val lastLabel = host.substringAfterLast('.')
        return lastLabel.isNotEmpty() && lastLabel.all(Char::isDigit)
    }

    fun sanitizeRelayUrl(url: String): String {
        val trimmed = url.trim().trimEnd('/')
        if (trimmed.isEmpty() || trimmed.length > 512) return ""
        if (FORBIDDEN_RELAY_URL_CHARS.containsMatchIn(trimmed)) return ""
        if (trimmed.contains('@') || trimmed.contains('?') || trimmed.contains('#')) return ""

        var clean = trimmed
        if (!clean.startsWith("http://", ignoreCase = true) && !clean.startsWith("https://", ignoreCase = true)) {
            val authority = clean.substringBefore('/')
            val hostPart = if (authority.startsWith("[")) {
                val endBracket = authority.indexOf(']')
                if (endBracket < 0) return ""
                authority.substring(0, endBracket + 1)
            } else {
                authority.substringBefore(':')
            }
            clean = if (isOnionOrLoopbackHost(hostPart)) "http://$clean" else "https://$clean"
        }

        val afterScheme = clean.substringAfter("://", "")
        if (afterScheme.isEmpty()) return ""
        val rawAuthority = afterScheme.substringBefore('/')
        if (rawAuthority.isEmpty() || rawAuthority.contains('@')) return ""
        if (rawAuthority.startsWith("[")) {
            val closeIdx = rawAuthority.indexOf(']')
            if (closeIdx < 0) return ""
            val rest = rawAuthority.substring(closeIdx + 1)
            if (rest.isNotEmpty()) {
                if (!rest.startsWith(":")) return ""
                val portStr = rest.substring(1)
                if (!PORT_DIGITS_REGEX.matches(portStr) || (portStr.toIntOrNull() !in 1..65535)) return ""
            }
        } else {
            val colonIdx = rawAuthority.indexOf(':')
            if (colonIdx >= 0) {
                if (rawAuthority.indexOf(':', colonIdx + 1) >= 0) return ""
                val portStr = rawAuthority.substring(colonIdx + 1)
                if (!PORT_DIGITS_REGEX.matches(portStr) || (portStr.toIntOrNull() !in 1..65535)) return ""
            }
        }

        val parsed = runCatching { URI(clean) }.getOrNull() ?: return ""
        if (parsed.rawUserInfo != null || parsed.rawQuery != null || parsed.rawFragment != null) return ""
        val scheme = parsed.scheme?.lowercase(Locale.US) ?: return ""
        val host = parsed.host?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() } ?: return ""
        if (host.endsWith(".") || host.contains("..")) return ""
        val rawPath = parsed.rawPath.orEmpty()
        if (rawPath.split('/').any { it == ".." || it == "." }) return ""

        if (!isOnionOrLoopbackHost(host) && (isDisallowedClearnetIp(host) || host == "[::]" || host == "[0:0:0:0:0:0:0:0]")) return ""
        if (scheme != "http" && scheme != "https") return ""
        if (scheme == "http" && !isOnionOrLoopbackHost(host)) return ""
        val normalizedPath = rawPath.trimEnd('/')
        val portSuffix = if (parsed.port in 1..65535) ":${parsed.port}" else ""
        return "$scheme://$host$portSuffix$normalizedPath"
    }

    fun formatDurationMmSs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        return String.format(Locale.US, "%02d:%02d", totalSec / 60L, totalSec % 60L)
    }

    fun formatClockTime(epochMs: Long): String =
        CLOCK_FORMATTER.format(Instant.ofEpochMilli(epochMs))

    /** Localized date separator using Western digits (e.g. "6 ديسمبر 2025" or "Dec 6, 2025"). */
    fun formatLocalizedDateSeparator(epochMs: Long, isRtl: Boolean): String {
        val date = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate()
        val monthIdx = (date.monthValue - 1).coerceIn(0, 11)
        return if (isRtl) {
            "${date.dayOfMonth} ${AR_MONTHS[monthIdx]} ${date.year}"
        } else {
            "${EN_MONTHS_SHORT[monthIdx]} ${date.dayOfMonth}, ${date.year}"
        }
    }

    /** Relative chat-list timestamp: HH:mm today, Yesterday/أمس, localized month+day this year, or YYYY/MM/DD. */
    fun formatChatListTimestamp(epochMs: Long, isRtl: Boolean): String {
        val zone = ZoneId.systemDefault()
        val today = Instant.now().atZone(zone).toLocalDate()
        val msgDate = Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()
        return when {
            msgDate == today -> formatClockTime(epochMs)
            msgDate == today.minusDays(1) -> if (isRtl) "أمس" else "Yesterday"
            msgDate.year == today.year -> {
                val monthIdx = (msgDate.monthValue - 1).coerceIn(0, 11)
                if (isRtl) "${msgDate.dayOfMonth} ${AR_MONTHS[monthIdx]}" else "${EN_MONTHS_SHORT[monthIdx]} ${msgDate.dayOfMonth}"
            }
            else -> String.format(Locale.US, "%04d/%02d/%02d", msgDate.year, msgDate.monthValue, msgDate.dayOfMonth)
        }
    }

    /** Allocation-light hex encoding avoiding per-byte String.format calls on hot paths. */
    fun bytesToHex(bytes: ByteArray, uppercase: Boolean = false): String {
        val alphabet = if (uppercase) HEX_UPPER else HEX_LOWER
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = alphabet[v ushr 4]
            out[i * 2 + 1] = alphabet[v and 0x0F]
        }
        return String(out)
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytesToHex(digest)
    }

    /**
     * RFC 2898 PBKDF2-HMAC-SHA256 using JCA [Mac] directly so BouncyCastle provider ordering
     * or R8 class shrinking cannot cause SecretKeyFactory lookup failures on Android.
     */
    fun pbkdf2HmacSha256(
        password: CharArray,
        salt: ByteArray,
        iterations: Int,
        keyBytes: Int = 32
    ): ByteArray {
        val passBytes = String(password).toByteArray(Charsets.UTF_8)
        val mac = Mac.getInstance("HmacSHA256")
        return try {
            mac.init(SecretKeySpec(passBytes, "HmacSHA256"))
            val hLen = mac.macLength
            val blocks = (keyBytes + hLen - 1) / hLen
            val derived = ByteArray(blocks * hLen)
            val blockInput = ByteArray(salt.size + 4)
            System.arraycopy(salt, 0, blockInput, 0, salt.size)

            var u = ByteArray(hLen)
            val t = ByteArray(hLen)
            var outOffset = 0
            for (blockIndex in 1..blocks) {
                blockInput[salt.size] = (blockIndex ushr 24).toByte()
                blockInput[salt.size + 1] = (blockIndex ushr 16).toByte()
                blockInput[salt.size + 2] = (blockIndex ushr 8).toByte()
                blockInput[salt.size + 3] = blockIndex.toByte()

                u = mac.doFinal(blockInput)
                System.arraycopy(u, 0, t, 0, hLen)
                for (iter in 1 until iterations) {
                    mac.update(u)
                    mac.doFinal(u, 0)
                    for (j in 0 until hLen) {
                        t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
                    }
                }
                System.arraycopy(t, 0, derived, outOffset, hLen)
                outOffset += hLen
            }
            derived.copyOf(keyBytes).also {
                derived.fill(0)
                t.fill(0)
                u.fill(0)
            }
        } finally {
            passBytes.fill(0)
        }
    }

    /** Reads at most [maxBytes] from [input]; returns null if the stream exceeds the cap. */
    fun readStreamLimited(input: InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buffer)
            if (n == -1) break
            total += n
            if (total > maxBytes) return null
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    /**
     * Lists active non-loopback local network interfaces, excluding VPNs, cellular, and virtual links
     * to prevent privacy leaks during local mesh discovery or offline APK sharing.
     */
    fun localNetworkInterfaces(includeP2p: Boolean = false): List<NetworkInterface> {
        val result = mutableListOf<NetworkInterface>()
        val interfaces = runCatching { NetworkInterface.getNetworkInterfaces() }.getOrNull() ?: return result
        while (interfaces.hasMoreElements()) {
            val netIf = interfaces.nextElement()
            if (netIf.isLoopback || !netIf.isUp || netIf.isVirtual) continue
            val name = netIf.name.lowercase()
            if (name.startsWith("tun") || name.startsWith("tap") || name.startsWith("ppp") ||
                name.startsWith("dummy") || name.contains("vpn") ||
                name.startsWith("rmnet") || name.startsWith("ccmni") || name.startsWith("usbnet") ||
                (!includeP2p && name.startsWith("p2p"))
            ) {
                continue
            }
            result.add(netIf)
        }
        return result
    }

    fun calculateInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        if (width <= 0 || height <= 0) return 1
        var sample = 1
        while ((width / sample) > maxEdge || (height / sample) > maxEdge) sample *= 2
        return sample
    }

    fun readClipboardText(context: Context): String? {
        return try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
        } catch (_: Exception) {
            null
        }
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
            clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        }
    }
}
