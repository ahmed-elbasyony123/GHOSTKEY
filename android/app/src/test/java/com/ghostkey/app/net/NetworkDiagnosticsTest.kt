package com.ghostkey.app.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class NetworkDiagnosticsTest {

    @Before
    fun resetBuffer() {
        NetworkDiagnostics.clear()
    }

    @Test
    fun ringBufferKeepsLatestTwentyEvents() {
        for (i in 1..30) {
            NetworkDiagnostics.record("Test", "event-$i", clockMs = 1_700_000_000_000L + i * 1_000L)
        }
        val recent = NetworkDiagnostics.recentEvents()
        assertEquals(20, recent.size)
        assertTrue(recent.first().contains("event-11"))
        assertTrue(recent.last().contains("event-30"))
    }

    @Test
    fun classifyFailureMapsExpectedCategories() {
        assertEquals("TIMEOUT", NetworkDiagnostics.classifyFailure(SocketTimeoutException("read timed out")))
        assertEquals("SOCKS5_UNREACHABLE", NetworkDiagnostics.classifyFailure(ConnectException("Connection refused")))
        assertEquals(
            "DNS_BLOCKED",
            NetworkDiagnostics.classifyFailure(UnknownHostException("Direct OS DNS lookup is blocked"))
        )
        assertEquals(
            "SOCKS5_CIRCUIT",
            NetworkDiagnostics.classifyFailure(SocketException("SOCKS5 general failure"))
        )
        assertEquals("HTTP_503", NetworkDiagnostics.classifyFailure(RelayHttpException(503)))
        assertEquals("HTTP_401", NetworkDiagnostics.classifyFailure(null, httpCode = 401))
    }

    @Test
    fun formatReportIncludesStructuredSectionsAndTelemetry() {
        NetworkDiagnostics.record("Arti", "Bootstrapped 100% in 420ms", clockMs = 1_700_000_000_000L)
        val report = NetworkDiagnostics.formatReport(
            relayUrl = "http://primaryexample2345672345672345672345672345672345672a.onion:8765",
            backupRelayUrl = "http://backupexample2345672345672345672345672345672345672b.onion:8765",
            activeRelayUrl = "http://primaryexample2345672345672345672345672345672345672a.onion:8765",
            relayStatus = RelayStatus.CONNECTED,
            failureCategory = null,
            relayErrorDetail = null,
            useTorSocks = true,
            splitRoutingEnabled = false,
            ephemeralMode = false,
            artiAvailable = true,
            artiState = ArtiTorState.Connected(45678),
            artiBootstrapStage = "ready (100%)",
            artiBootstrapDurationMs = 420L,
            artiSocksPort = 45678,
            artiCacheLocation = "noBackupFilesDir/arti_cache",
            artiCachedFilesCount = 12,
            artiLastError = null,
            appVersion = "3.0.5",
            deviceInfo = "Test Manufacturer Model (SDK 34)",
            abis = "arm64-v8a",
            timestampStr = "2026-12-14T00:00:00Z"
        )
        assertTrue(report.contains("[RELAY & ROUTING]"))
        assertTrue(report.contains("[ARTI TOR ENGINE]"))
        assertTrue(report.contains("[RECENT NETWORK EVENTS]"))
        assertTrue(report.contains("Fail-Closed Tor Remote DNS (socks5h)"))
        assertTrue(report.contains("Last Bootstrap Duration: 420ms"))
        assertTrue(report.contains("Bootstrapped 100% in 420ms"))
    }
}
