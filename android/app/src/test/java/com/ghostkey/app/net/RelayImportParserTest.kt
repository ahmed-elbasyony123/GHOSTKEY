package com.ghostkey.app.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLEncoder

class RelayImportParserTest {

    private val validV3Host = "a2b3c4d5e6f7g2h3i4j5k6l7m2n3o4p5q6r7s2t3u4v5w6x7y2z3a2b3.onion"
    private val validBackupV3Host = "z7y6x5w4v3u2t7s6r5q4p3o2n7m6l5k4j3i2h7g6f5e4d3c2b7a6z7y6.onion"
    private val validOnionUrl = "http://$validV3Host:8765"
    private val validBackupOnionUrl = "http://$validBackupV3Host"

    @Test
    fun parsesGhostKeyDeepLink_withPrimaryBackupAndLabel() {
        val encodedPrimary = URLEncoder.encode("$validOnionUrl/", "UTF-8")
        val encodedBackup = URLEncoder.encode("$validBackupOnionUrl/", "UTF-8")
        val uri = "ghostkey://relay?url=$encodedPrimary&backup=$encodedBackup&name=Home%20Umbrel"

        val parsed = RelayImportParser.parse(uri)
        assertNotNull(parsed)
        assertEquals(validOnionUrl, parsed!!.primaryUrl)
        assertEquals(validBackupOnionUrl, parsed.backupUrl)
        assertEquals("Home Umbrel", parsed.label)
        assertTrue(parsed.isOnion)
    }

    @Test
    fun parsesOwlyUniversalLinks_fragmentQueryAndNestedFormats() {
        val encodedOnion = URLEncoder.encode(validOnionUrl, "UTF-8")

        // Standard fragment: https://www.owly.software/#relay=<encoded>
        val fragParsed = RelayImportParser.parse("https://www.owly.software/#relay=$encodedOnion")
        assertNotNull(fragParsed)
        assertEquals(validOnionUrl, fragParsed!!.primaryUrl)
        assertTrue(fragParsed.isOnion)

        // Apex domain with query: https://owly.software/?relay=<encoded>&backup=...&name=...
        val encodedHttps = URLEncoder.encode("https://relay.example.com/", "UTF-8")
        val queryParsed = RelayImportParser.parse(
            "https://owly.software/?relay=$encodedHttps&backup=$encodedOnion&name=Cloud%20Node"
        )
        assertNotNull(queryParsed)
        assertEquals("https://relay.example.com", queryParsed!!.primaryUrl)
        assertEquals(validOnionUrl, queryParsed.backupUrl)
        assertEquals("Cloud Node", queryParsed.label)
        assertTrue(queryParsed.isOnion)

        // Nested #relay=url=...&backup=...&name=...
        val nestedDirect = RelayImportParser.parse(
            "https://www.owly.software/#relay=url=$encodedOnion&backup=https://backup.example.com&name=PiRelay"
        )
        assertNotNull(nestedDirect)
        assertEquals(validOnionUrl, nestedDirect!!.primaryUrl)
        assertEquals("https://backup.example.com", nestedDirect.backupUrl)
        assertEquals("PiRelay", nestedDirect.label)
        assertTrue(nestedDirect.isOnion)

        // Fully URL-encoded nested payload
        val encodedNested = URLEncoder.encode("url=$encodedOnion&backup=$encodedHttps&name=Encoded", "UTF-8")
        val nestedEncodedParsed = RelayImportParser.parse("https://owly.software/#relay=$encodedNested")
        assertNotNull(nestedEncodedParsed)
        assertEquals(validOnionUrl, nestedEncodedParsed!!.primaryUrl)
        assertEquals("https://relay.example.com", nestedEncodedParsed.backupUrl)
        assertEquals("Encoded", nestedEncodedParsed.label)
    }

    @Test
    fun parsesRawOnionHttpsAndLoopbackEndpoints() {
        // Uppercase v3 onion normalized to lowercase and trailing slash stripped
        val upperOnion = RelayImportParser.parse("HTTP://${validV3Host.uppercase()}:8765/")
        assertNotNull(upperOnion)
        assertEquals(validOnionUrl, upperOnion!!.primaryUrl)
        assertTrue(upperOnion.isOnion)

        // Bare v3 onion hostname
        val bareOnion = RelayImportParser.parse(validV3Host)
        assertNotNull(bareOnion)
        assertEquals("http://$validV3Host", bareOnion!!.primaryUrl)
        assertTrue(bareOnion.isOnion)

        // Clearnet HTTPS relay
        val httpsRelay = RelayImportParser.parse("https://Relay.Example.com:8443/")
        assertNotNull(httpsRelay)
        assertEquals("https://relay.example.com:8443", httpsRelay!!.primaryUrl)
        assertFalse(httpsRelay.isOnion)

        // Loopback testing / Ghost Relay
        val loopbackIp = RelayImportParser.parse("http://127.0.0.1:8765/")
        assertNotNull(loopbackIp)
        assertEquals("http://127.0.0.1:8765", loopbackIp!!.primaryUrl)
        assertFalse(loopbackIp.isOnion)
        assertTrue(RelayImportParser.isLoopbackUrl(loopbackIp.primaryUrl))

        val localhost = RelayImportParser.parse("http://localhost:8765")
        assertNotNull(localhost)
        assertEquals("http://localhost:8765", localhost!!.primaryUrl)
        assertFalse(localhost.isOnion)
    }

    @Test
    fun parsesGhostRelayCompanionDeepLinksAndUniversalLinksExactParity() {
        val onionUri = "ghostkey://relay?url=http%3A%2F%2F${validV3Host}&name=Ghost%20Relay"
        val onionParsed = RelayImportParser.parse(onionUri)
        assertNotNull(onionParsed)
        assertEquals("http://$validV3Host", onionParsed!!.primaryUrl)
        assertEquals("Ghost Relay", onionParsed.label)
        assertTrue(onionParsed.isOnion)
        assertTrue(RelayImportParser.isRelayImportIntentUri(onionUri))

        val onionUniversal = "https://www.owly.software/#relay=http%3A%2F%2F${validV3Host}&name=Ghost%20Relay"
        val onionUniversalParsed = RelayImportParser.parse(onionUniversal)
        assertNotNull(onionUniversalParsed)
        assertEquals("http://$validV3Host", onionUniversalParsed!!.primaryUrl)
        assertEquals("Ghost Relay", onionUniversalParsed.label)
        assertTrue(onionUniversalParsed.isOnion)
        assertTrue(RelayImportParser.isRelayImportIntentUri(onionUniversal))

        val loopbackUri = "ghostkey://relay?url=http%3A%2F%2F127.0.0.1%3A8765&name=Ghost%20Relay"
        val loopbackParsed = RelayImportParser.parse(loopbackUri)
        assertNotNull(loopbackParsed)
        assertEquals("http://127.0.0.1:8765", loopbackParsed!!.primaryUrl)
        assertEquals("Ghost Relay", loopbackParsed.label)
        assertFalse(loopbackParsed.isOnion)
        assertTrue(RelayImportParser.isLoopbackUrl(loopbackParsed.primaryUrl))
        assertTrue(RelayImportParser.isRelayImportIntentUri(loopbackUri))

        val loopbackUniversal = "https://www.owly.software/#relay=http%3A%2F%2F127.0.0.1%3A8765&name=Ghost%20Relay"
        val loopbackUniversalParsed = RelayImportParser.parse(loopbackUniversal)
        assertNotNull(loopbackUniversalParsed)
        assertEquals("http://127.0.0.1:8765", loopbackUniversalParsed!!.primaryUrl)
        assertEquals("Ghost Relay", loopbackUniversalParsed.label)
        assertFalse(loopbackUniversalParsed.isOnion)
        assertTrue(RelayImportParser.isLoopbackUrl(loopbackUniversalParsed.primaryUrl))
        assertTrue(RelayImportParser.isRelayImportIntentUri(loopbackUniversal))
    }

    @Test
    fun buildRelayDeepLink_roundTripsCleanly() {
        val built = RelayImportParser.buildRelayDeepLink(
            primaryUrl = "$validOnionUrl/",
            backupUrl = "https://backup.example.com/",
            label = "My <Private> Relay"
        )
        assertTrue(built.startsWith("ghostkey://relay?url="))

        val reparsed = RelayImportParser.parse(built)
        assertNotNull(reparsed)
        assertEquals(validOnionUrl, reparsed!!.primaryUrl)
        assertEquals("https://backup.example.com", reparsed.backupUrl)
        assertEquals("My Private Relay", reparsed.label)
        assertTrue(reparsed.isOnion)
    }

    @Test(expected = IllegalArgumentException::class)
    fun buildRelayDeepLink_rejectsClearnetHttp() {
        RelayImportParser.buildRelayDeepLink("http://insecure.example.com")
    }

    @Test
    fun intentRoutingHelper_distinguishesRelayFromPairLinks() {
        assertTrue(RelayImportParser.isRelayImportIntentUri("ghostkey://relay?url=$validOnionUrl"))
        assertTrue(RelayImportParser.isRelayImportIntentUri("https://www.owly.software/#relay=$validOnionUrl"))
        assertTrue(RelayImportParser.isRelayImportIntentUri(validOnionUrl))

        assertFalse(RelayImportParser.isRelayImportIntentUri("ghostkey://pair?c=ABCDE-FGHIJ"))
        assertFalse(RelayImportParser.isRelayImportIntentUri("https://www.owly.software/#pair=ABCDE-FGHIJ"))
        assertFalse(RelayImportParser.isRelayImportIntentUri("http://$validV3Host/#pair=ABCDE-FGHIJ"))
    }

    @Test
    fun rejectsClearnetHttpAndDangerousSchemes() {
        assertNull(RelayImportParser.parse("http://relay.example.com"))
        assertNull(RelayImportParser.parse("http://192.168.1.10:8765"))
        assertNull(RelayImportParser.parse("http://www.owly.software/#relay=$validOnionUrl"))
        assertNull(RelayImportParser.parse("javascript:alert(1)"))
        assertNull(RelayImportParser.parse("file:///etc/passwd"))
        assertNull(RelayImportParser.parse("data:text/html,<script>alert(1)</script>"))
        assertNull(RelayImportParser.parse("ftp://relay.example.com"))
        assertNull(RelayImportParser.parse("ghostkey://pair?c=ABCDE-FGHIJ"))
        assertNull(RelayImportParser.parse("https://www.owly.software/#pair=ABCDE-FGHIJ"))
    }

    @Test
    fun rejectsUserinfoInvalidOnionCrlfAndInjection() {
        // Userinfo in raw URL and deep link
        assertNull(RelayImportParser.parse("http://user:pass@$validV3Host"))
        assertNull(RelayImportParser.parse("https://admin@relay.example.com"))
        assertNull(RelayImportParser.parse("ghostkey://user@relay?url=$validOnionUrl"))

        // Invalid .onion lengths and base32 alphabet violations
        assertNull(RelayImportParser.parse("http://abcdefghijklmnop.onion")) // v2 16 chars
        assertNull(RelayImportParser.parse("http://${"a".repeat(55)}.onion")) // 55 chars
        assertNull(RelayImportParser.parse("http://${"a".repeat(57)}.onion")) // 57 chars
        assertNull(RelayImportParser.parse("http://${"a".repeat(55)}8.onion")) // invalid base32 digit '8'
        assertNull(RelayImportParser.parse("http://${"a".repeat(55)}1.onion")) // invalid base32 digit '1'
        assertNull(RelayImportParser.parse("http://sub.$validV3Host")) // subdomain not allowed

        // Control chars / CRLF raw and percent-encoded
        assertNull(RelayImportParser.parse("$validOnionUrl\r\nX-Evil: 1"))
        assertNull(RelayImportParser.parse("ghostkey://relay?url=http%3A%2F%2F$validV3Host%0d%0a"))

        // Path traversal / fragment / query injection on endpoint
        assertNull(RelayImportParser.parse("https://relay.example.com/../secret"))
        assertNull(RelayImportParser.parse("https://relay.example.com/api?inject=1"))
        assertNull(RelayImportParser.parse("https://relay.example.com/#frag"))

        // Excessive length (> 512 chars)
        val longPath = "https://relay.example.com/" + "a".repeat(500)
        assertTrue(longPath.length > RelayImportParser.MAX_ENDPOINT_URL_LENGTH)
        assertNull(RelayImportParser.parse(longPath))

        // Loopback-lookalike domains, RFC1918 10.0.2.2 cleartext, 0.0.0.0 wildcard, and IPv6-mapped bypass attempts
        assertNull(RelayImportParser.parse("http://127.0.0.1.attacker.com"))
        assertNull(RelayImportParser.parse("http://localhost.evil.com"))
        assertNull(RelayImportParser.parse("http://10.0.2.2:8765"))
        assertNull(RelayImportParser.parse("https://0.0.0.0:8443"))
        assertNull(RelayImportParser.parse("https://0177.0.0.1:8443"))
        assertNull(RelayImportParser.parse("https://[::ffff:1.2.3.4]:8443"))

        // Invalid backup inside deep link must reject the entire import
        assertNull(
            RelayImportParser.parse(
                "ghostkey://relay?url=${URLEncoder.encode(validOnionUrl, "UTF-8")}&backup=http%3A%2F%2Fevil.example.com"
            )
        )
    }
}
