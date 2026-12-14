package com.ghostkey.app.net

import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/**
 * Shared DNS hardening utilities.
 *
 * Security invariants:
 * - Never delegates hostname lookups to Android's OS DNS resolver (`Dns.SYSTEM` or
 *   `InetAddress.getByName`), eliminating clearnet DNS leaks.
 * - Numeric IPv4 literals and loopback aliases are constructed from raw byte arrays.
 */
internal object GhostDns {
    fun isOnionHost(hostname: String): Boolean {
        val h = hostname.trim().trimEnd('.')
        return h.equals("onion", ignoreCase = true) || h.endsWith(".onion", ignoreCase = true)
    }

    fun parseStrictIpv4Bytes(host: String): ByteArray? {
        val parts = host.split('.')
        if (parts.size != 4) return null
        val bytes = ByteArray(4)
        for (i in 0 until 4) {
            val part = parts[i]
            if (part.isEmpty() || !part.all(Char::isDigit)) return null
            if (part.length > 1 && part.startsWith('0')) return null
            val value = part.toIntOrNull() ?: return null
            if (value !in 0..255) return null
            bytes[i] = value.toByte()
        }
        if (bytes[0].toInt() == 0 && bytes[1].toInt() == 0 && bytes[2].toInt() == 0 && bytes[3].toInt() == 0) {
            return null
        }
        return bytes
    }

    fun resolveLoopbackOrLiteral(hostname: String, allowNonLoopbackIpv4: Boolean): List<InetAddress>? {
        val trimmed = hostname.trim()
        val lower = trimmed.lowercase()
        if (lower == "localhost") {
            return listOf(InetAddress.getByAddress(trimmed, byteArrayOf(127, 0, 0, 1)))
        }
        if (lower == "::1" || lower == "[::1]") {
            return listOf(InetAddress.getByAddress("::1", ByteArray(16).apply { this[15] = 1 }))
        }
        if (lower == "127.0.0.1") {
            return listOf(InetAddress.getByAddress(trimmed, byteArrayOf(127, 0, 0, 1)))
        }
        if (allowNonLoopbackIpv4) {
            parseStrictIpv4Bytes(trimmed)?.let { ipv4Bytes ->
                return listOf(InetAddress.getByAddress(trimmed, ipv4Bytes))
            }
        }
        return null
    }
}

/**
 * Fail-closed DNS implementation for Tor-routed OkHttp clients.
 * Permits only loopback aliases (`localhost`, `127.0.0.1`, `::1`, `[::1]`) so the SOCKS5 proxy
 * dialer can bind locally; refuses every external/onion domain lookup so OkHttp passes unresolved
 * hostnames straight into Tor `socks5h` remote resolution.
 */
internal class FailClosedTorDns : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        GhostDns.resolveLoopbackOrLiteral(hostname, allowNonLoopbackIpv4 = false)?.let { return it }
        throw UnknownHostException(
            "Direct OS DNS lookup for '$hostname' is blocked while Tor is active (fail-closed socks5h)"
        )
    }
}

/**
 * DNS-over-HTTPS (DoH) resolver used only for non-Tor clearnet relays.
 * Never falls back to `Dns.SYSTEM` and blocks `.onion` resolution over clearnet DoH.
 */
internal class ClearnetDoHDns(
    private val resolvers: List<Dns> = defaultDohResolvers()
) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        if (GhostDns.isOnionHost(hostname)) {
            throw UnknownHostException("Refusing to resolve .onion host '$hostname' over clearnet DoH")
        }
        GhostDns.resolveLoopbackOrLiteral(hostname, allowNonLoopbackIpv4 = true)?.let { return it }

        var lastError: UnknownHostException? = null
        for (resolver in resolvers) {
            try {
                val resolved = resolver.lookup(hostname)
                if (resolved.isNotEmpty()) return resolved
            } catch (e: UnknownHostException) {
                lastError = e
            } catch (e: Exception) {
                lastError = UnknownHostException(e.message ?: "DoH lookup error").apply { initCause(e) }
            }
        }
        throw UnknownHostException(
            "DNS-over-HTTPS resolution failed for '$hostname' (OS DNS disabled)"
        ).apply {
            if (lastError != null) initCause(lastError)
        }
    }

    companion object {
        private val bootstrapOsDnsBlocker = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                throw UnknownHostException("OS DNS disabled for DoH bootstrap host '$hostname'")
            }
        }

        private fun ipv4(a: Int, b: Int, c: Int, d: Int): InetAddress =
            InetAddress.getByAddress(byteArrayOf(a.toByte(), b.toByte(), c.toByte(), d.toByte()))

        fun defaultDohResolvers(): List<Dns> {
            val bootstrapClient = OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .dns(bootstrapOsDnsBlocker)
                .build()

            val cloudflare = DnsOverHttps.Builder()
                .client(bootstrapClient)
                .url("https://cloudflare-dns.com/dns-query".toHttpUrl())
                .bootstrapDnsHosts(ipv4(1, 1, 1, 1), ipv4(1, 0, 0, 1))
                .includeIPv6(false)
                .build()

            val quad9 = DnsOverHttps.Builder()
                .client(bootstrapClient)
                .url("https://dns.quad9.net/dns-query".toHttpUrl())
                .bootstrapDnsHosts(ipv4(9, 9, 9, 9), ipv4(149, 112, 112, 112))
                .includeIPv6(false)
                .build()

            return listOf(cloudflare, quad9)
        }
    }
}
