package com.ghostkey.app.net

import android.os.Build
import com.ghostkey.app.BuildConfig
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import javax.net.ssl.SSLException

/**
 * In-memory, bounded network diagnostics ring buffer & failure classifier.
 * Never logs secrets, dropIds, read tokens, private keys, or message payloads.
 */
internal object NetworkDiagnostics {
    private const val MAX_EVENTS = 20
    private const val MAX_DETAIL_LEN = 160

    private val TIME_FMT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US).withZone(ZoneId.systemDefault())

    private val lock = Any()
    private val events = ArrayDeque<String>(MAX_EVENTS)

    fun record(component: String, detail: String, clockMs: Long = System.currentTimeMillis()) {
        val cleanComp = component.trim().ifEmpty { "Net" }.take(24)
        val cleanDetail = detail
            .replace('\r', ' ')
            .replace('\n', ' ')
            .trim()
            .take(MAX_DETAIL_LEN)
        if (cleanDetail.isEmpty()) return
        val ts = TIME_FMT.format(Instant.ofEpochMilli(clockMs))
        val line = "[$ts] $cleanComp: $cleanDetail"
        synchronized(lock) {
            if (events.size >= MAX_EVENTS) {
                events.removeFirst()
            }
            events.addLast(line)
        }
    }

    fun recentEvents(): List<String> = synchronized(lock) { events.toList() }

    fun clear() {
        synchronized(lock) { events.clear() }
    }

    fun classifyFailure(t: Throwable?, httpCode: Int? = null, customMessage: String? = null): String {
        if (httpCode != null) return "HTTP_$httpCode"
        if (t is RelayHttpException) return "HTTP_${t.code}"
        val msg = (t?.message ?: customMessage).orEmpty()
        return when {
            t is SocketTimeoutException ||
                msg.contains("timeout", ignoreCase = true) ||
                msg.contains("timed out", ignoreCase = true) ||
                msg.contains("stalled", ignoreCase = true) -> "TIMEOUT"

            t is UnknownHostException &&
                (msg.contains("blocked", ignoreCase = true) || msg.contains("DoH", ignoreCase = true)) -> "DNS_BLOCKED"

            (t is SocketException && msg.contains("SOCKS", ignoreCase = true)) ||
                msg.contains("SOCKS", ignoreCase = true) -> "SOCKS5_CIRCUIT"

            t is ConnectException -> "SOCKS5_UNREACHABLE"
            t is SSLException -> "TLS_ERROR"
            t != null -> "IO_ERROR"
            else -> "UNKNOWN"
        }
    }

    fun dnsPolicySummary(useTorSocks: Boolean, primaryUrl: String, backupUrl: String): String {
        val hasOnion = GhostDns.isOnionHost(extractHost(primaryUrl)) || GhostDns.isOnionHost(extractHost(backupUrl))
        return if (useTorSocks || hasOnion) {
            "Fail-Closed Tor Remote DNS (socks5h)"
        } else {
            "DNS-over-HTTPS (Cloudflare/Quad9 bootstrap IPs; OS DNS disabled)"
        }
    }

    private fun extractHost(url: String): String {
        val clean = url.trim()
        if (clean.isEmpty()) return ""
        val afterScheme = clean.substringAfter("://", clean)
        val authority = afterScheme.substringBefore('/')
        return if (authority.startsWith("[")) {
            authority.substringAfter('[').substringBefore(']')
        } else {
            authority.substringBefore(':')
        }
    }

    fun formatReport(
        relayUrl: String,
        backupRelayUrl: String = "",
        activeRelayUrl: String = "",
        relayStatus: RelayStatus,
        failureCategory: String? = null,
        relayErrorDetail: String? = null,
        useTorSocks: Boolean,
        splitRoutingEnabled: Boolean = false,
        ephemeralMode: Boolean,
        artiAvailable: Boolean = ArtiTorManager.isAvailable,
        artiState: ArtiTorState = ArtiTorManager.state.value,
        artiBootstrapStage: String = ArtiTorManager.lastBootstrapStage,
        artiBootstrapDurationMs: Long = ArtiTorManager.lastBootstrapDurationMs,
        artiSocksPort: Int = ArtiTorManager.currentSocksPort,
        artiCacheLocation: String = ArtiTorManager.cacheDirLocation,
        artiCachedFilesCount: Int = ArtiTorManager.cachedFilesCount,
        artiLastError: String? = ArtiTorManager.lastNativeError,
        eventsSnapshot: List<String> = recentEvents(),
        appVersion: String = BuildConfig.VERSION_NAME,
        deviceInfo: String = "${Build.MANUFACTURER} ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT})",
        abis: String = Build.SUPPORTED_ABIS.joinToString(", "),
        timestampStr: String = Date().toString()
    ): String {
        val eventsBlock = if (eventsSnapshot.isEmpty()) {
            "  (no recent events recorded)"
        } else {
            eventsSnapshot.joinToString("\n") { "  $it" }
        }
        val durationStr = if (artiBootstrapDurationMs > 0L) "${artiBootstrapDurationMs}ms" else "n/a"
        val dnsPolicy = dnsPolicySummary(useTorSocks, relayUrl, backupRelayUrl)
        return """
            --- GHOSTKEY DIAGNOSTICS ---
            App Version: $appVersion
            Device: $deviceInfo
            ABIs: $abis
            Ephemeral RAM-Only Mode: $ephemeralMode
            Time: $timestampStr

            [RELAY & ROUTING]
            Primary Relay URL: '${relayUrl.ifBlank { "(none)" }}'
            Backup Relay URL: '${backupRelayUrl.ifBlank { "(none)" }}'
            Active Relay URL: '${activeRelayUrl.ifBlank { "(none)" }}'
            Relay Status: $relayStatus
            Failure Category: ${failureCategory ?: "none"}
            Relay Error: ${relayErrorDetail ?: "none"}
            Split-Routing Dual-Send: $splitRoutingEnabled
            Use Tor SOCKS: $useTorSocks
            DNS Policy: $dnsPolicy

            [ARTI TOR ENGINE]
            Arti Native Loaded: $artiAvailable
            Arti State: $artiState
            Arti Bootstrap Stage: ${artiBootstrapStage.ifBlank { "unknown" }}
            Last Bootstrap Duration: $durationStr
            Arti Local SOCKS Bound: ${if (artiSocksPort > 0) "yes (loopback port $artiSocksPort)" else "no"}
            Arti Cache: $artiCacheLocation (files=$artiCachedFilesCount)
            Last Arti Native Error: ${artiLastError ?: "none"}

            [RECENT NETWORK EVENTS]
            $eventsBlock
            ----------------------------
        """.trimIndent()
    }
}
