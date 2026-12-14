package com.ghostkey.app.net

import okhttp3.Dns
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicInteger

class GhostDnsTest {
    private fun dnsOf(block: (String) -> List<InetAddress>): Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> = block(hostname)
    }

    @Test
    fun failClosedTorDnsAllowsOnlyLoopbackAndBlocksExternalAndOnion() {
        val dns = FailClosedTorDns()

        val localhost = dns.lookup("localhost")
        assertEquals(1, localhost.size)
        assertArrayEquals(byteArrayOf(127, 0, 0, 1), localhost[0].address)

        val v4 = dns.lookup("127.0.0.1")
        assertArrayEquals(byteArrayOf(127, 0, 0, 1), v4[0].address)

        val v6 = dns.lookup("::1")
        assertEquals(16, v6[0].address.size)
        assertEquals(1.toByte(), v6[0].address[15])

        val v6Bracket = dns.lookup("[::1]")
        assertEquals(16, v6Bracket[0].address.size)

        listOf(
            "example.com",
            "2345672345672345672345672345672345672345672345672345672a.onion",
            "1.1.1.1"
        ).forEach { blocked ->
            var threw = false
            try {
                dns.lookup(blocked)
            } catch (_: UnknownHostException) {
                threw = true
            }
            assertTrue("Expected FailClosedTorDns to block '$blocked'", threw)
        }
    }

    @Test
    fun clearnetDoHBlocksOnionAndHandlesLoopbackOrIpv4WithoutNetwork() {
        val calls = AtomicInteger(0)
        val mockResolver = dnsOf {
            calls.incrementAndGet()
            throw AssertionError("Network DoH resolver should not be called for local/blocked hosts")
        }
        val dns = ClearnetDoHDns(listOf(mockResolver))

        var onionBlocked = false
        try {
            dns.lookup("abcdefg2345672345672345672345672345672345672345672345672.onion")
        } catch (_: UnknownHostException) {
            onionBlocked = true
        }
        assertTrue(onionBlocked)

        var trailingDotOnionBlocked = false
        try {
            dns.lookup("abcdefg2345672345672345672345672345672345672345672345672.onion.")
        } catch (_: UnknownHostException) {
            trailingDotOnionBlocked = true
        }
        assertTrue(trailingDotOnionBlocked)

        assertArrayEquals(byteArrayOf(127, 0, 0, 1), dns.lookup("localhost")[0].address)
        assertArrayEquals(byteArrayOf(127, 0, 0, 1), dns.lookup("127.0.0.1")[0].address)
        assertEquals(16, dns.lookup("::1")[0].address.size)
        assertArrayEquals(
            byteArrayOf(93.toByte(), 184.toByte(), 216.toByte(), 34.toByte()),
            dns.lookup("93.184.216.34")[0].address
        )
        assertEquals(0, calls.get())
    }

    @Test
    fun clearnetDoHFallsBackBetweenResolversAndFailsClosed() {
        val failing = dnsOf { throw UnknownHostException("primary doh offline") }
        val expectedAddr = InetAddress.getByAddress("relay.example", byteArrayOf(203.toByte(), 0, 113, 10))
        val succeeding = dnsOf { listOf(expectedAddr) }

        val dns = ClearnetDoHDns(listOf(failing, succeeding))
        val resolved = dns.lookup("relay.example")
        assertEquals(listOf(expectedAddr), resolved)

        val allFailing = ClearnetDoHDns(listOf(failing))
        var threw = false
        try {
            allFailing.lookup("relay.example")
        } catch (_: UnknownHostException) {
            threw = true
        }
        assertTrue("Expected ClearnetDoHDns to fail closed without falling back to OS DNS", threw)
    }
}
