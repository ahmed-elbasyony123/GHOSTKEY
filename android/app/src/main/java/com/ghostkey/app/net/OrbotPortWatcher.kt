package com.ghostkey.app.net

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Probes the standard local Orbot SOCKS5 port (127.0.0.1:9050) without trusting
 * unauthenticated exported broadcasts from arbitrary third-party apps.
 */
class OrbotPortWatcher(
    private val context: Context,
    private val onPort: (Int) -> Unit
) {
    companion object {
        const val ORBOT_PACKAGE = "org.torproject.android"
        const val DEFAULT_SOCKS_PORT = 9050
        private const val PROBE_INTERVAL_MS = 5_000L
    }

    private var started = false
    private var scope: CoroutineScope? = null
    private var probeJob: Job? = null

    private fun isPortReachable(port: Int): Boolean =
        runCatching {
            Socket().use { s ->
                s.connect(InetSocketAddress("127.0.0.1", port), 400)
                true
            }
        }.getOrDefault(false)

    fun start() {
        if (started) return
        started = true
        val watcherScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = watcherScope
        probeJob = watcherScope.launch {
            var reported = false
            while (isActive && started) {
                if (isPortReachable(DEFAULT_SOCKS_PORT)) {
                    if (!reported) {
                        reported = true
                        onPort(DEFAULT_SOCKS_PORT)
                    }
                    break
                }
                delay(PROBE_INTERVAL_MS)
            }
        }
    }

    fun stop() {
        if (!started) return
        started = false
        probeJob?.cancel()
        probeJob = null
        scope?.cancel()
        scope = null
    }
}
