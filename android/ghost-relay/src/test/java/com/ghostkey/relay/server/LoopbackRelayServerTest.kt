package com.ghostkey.relay.server

import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URL
import java.security.MessageDigest
import java.util.Base64
import java.util.Random

class LoopbackRelayServerTest {

    private lateinit var server: LoopbackRelayServer
    private var port: Int = 0

    @Before
    fun setUp() {
        val config = RelayConfig(
            port = 0,
            maxBodyBytes = 4096,
            wsAuthTimeoutMs = 600L,
            buildSha256 = "a".repeat(64)
        )
        server = LoopbackRelayServer(config = config, allowEphemeralFallback = false)
        port = server.start()
    }

    @After
    fun tearDown() {
        server.stop(wipeStore = true)
    }

    private fun tokenHex(ch: Char): String = ch.toString().repeat(64)

    private data class HttpResp(
        val status: Int,
        val body: String,
        val headers: Map<String, String>
    )

    private fun request(
        method: String,
        path: String,
        body: String? = null,
        headers: Map<String, String> = emptyMap()
    ): HttpResp {
        val conn = URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 3_000
        conn.readTimeout = 3_000
        conn.instanceFollowRedirects = false
        for ((k, v) in headers) {
            conn.setRequestProperty(k, v)
        }
        if (body != null) {
            conn.doOutput = true
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        val respHeaders = HashMap<String, String>()
        for ((k, v) in conn.headerFields) {
            if (k != null && !v.isNullOrEmpty()) {
                respHeaders[k.lowercase()] = v.joinToString(", ")
            }
        }
        conn.disconnect()
        return HttpResp(code, text, respHeaders)
    }

    @Test
    fun pingRelayInfoAndDisabledWebUi_matchWireV2AndSecurityHeaders() {
        val ping = request("GET", "/api/v2/ping")
        assertEquals(200, ping.status)
        val pingJson = JSONObject(ping.body)
        assertEquals("ok", pingJson.getString("status"))
        assertTrue(pingJson.getLong("timestamp") > 0L)
        assertTrue(ping.headers["cache-control"]?.contains("no-store") == true)
        assertEquals("nosniff", ping.headers["x-content-type-options"])
        assertEquals("DENY", ping.headers["x-frame-options"])
        assertEquals("no-referrer", ping.headers["referrer-policy"])

        val info = request("GET", "/api/v2/relay-info")
        assertEquals(200, info.status)
        val infoJson = JSONObject(info.body)
        assertEquals(2, infoJson.getInt("protocol"))
        assertTrue(infoJson.getBoolean("ramOnly"))
        assertFalse(infoJson.getBoolean("webUiEnabled"))
        assertEquals("a".repeat(64), infoJson.getString("buildSha256"))

        val root = request("GET", "/")
        assertEquals(404, root.status)
        assertTrue(JSONObject(root.body).getString("error").contains("Web UI disabled"))
    }

    private fun rawHttpRequest(
        method: String,
        path: String,
        headers: Map<String, String> = emptyMap()
    ): HttpResp {
        Socket("127.0.0.1", port).use { sock ->
            sock.soTimeout = 3_000
            val out = sock.getOutputStream()
            val sb = StringBuilder()
            sb.append("$method $path HTTP/1.1\r\n")
            sb.append("Host: 127.0.0.1:$port\r\n")
            sb.append("Connection: close\r\n")
            for ((k, v) in headers) {
                sb.append("$k: $v\r\n")
            }
            sb.append("\r\n")
            out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
            out.flush()
            val input = BufferedInputStream(sock.getInputStream())
            val headLines = readHeaderBlock(input)
            val statusCode = headLines.first().split(' ').getOrNull(1)?.toIntOrNull() ?: -1
            val respHeaders = HashMap<String, String>()
            for (line in headLines.drop(1)) {
                val idx = line.indexOf(':')
                if (idx > 0) {
                    respHeaders[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                }
            }
            val bodyBytes = input.readBytes()
            return HttpResp(statusCode, String(bodyBytes, Charsets.UTF_8), respHeaders)
        }
    }

    @Test
    fun crossSiteContentTypeAndOversizeGuards_enforced() {
        // Use raw Socket because JDK HttpURLConnection silently strips restricted Sec-* headers
        val crossSite = rawHttpRequest("GET", "/api/v2/ping", headers = mapOf("Sec-Fetch-Site" to "cross-site"))
        assertEquals(403, crossSite.status)

        val badMedia = request(
            "POST",
            "/api/v2/send",
            body = "{}",
            headers = mapOf("Content-Type" to "text/plain")
        )
        assertEquals(415, badMedia.status)

        val oversized = request(
            "POST",
            "/api/v2/send",
            body = JSONObject()
                .put("dropId", tokenHex('1'))
                .put("ciphertext", "x".repeat(5000))
                .toString(),
            headers = mapOf("Content-Type" to "application/json")
        )
        assertEquals(413, oversized.status)
    }

    @Test
    fun fullHttpMailboxAndRendezvousLifecycle() {
        val token = tokenHex('7')
        val dropId = server.store.deriveDropId(token)!!

        // Register with bad token -> 401
        val badReg = request(
            "POST",
            "/api/v2/register",
            body = JSONObject().put("dropId", dropId).toString(),
            headers = mapOf(
                "Content-Type" to "application/json",
                "X-Mailbox-Token" to tokenHex('8')
            )
        )
        assertEquals(401, badReg.status)

        // Register with valid token -> 200
        val okReg = request(
            "POST",
            "/api/v2/register",
            body = JSONObject().put("dropId", dropId).toString(),
            headers = mapOf(
                "Content-Type" to "application/json",
                "X-Mailbox-Token" to token
            )
        )
        assertEquals(200, okReg.status)

        // Blind send without token -> 200
        val sendResp = request(
            "POST",
            "/api/v2/send",
            body = JSONObject()
                .put("dropId", dropId)
                .put("ciphertext", "-----BEGIN PGP MESSAGE-----\nabc\n-----END PGP MESSAGE-----")
                .put("ttlSeconds", 120)
                .toString(),
            headers = mapOf("Content-Type" to "application/json")
        )
        assertEquals(200, sendResp.status)
        val msgId = JSONObject(sendResp.body).getString("messageId")
        assertTrue(msgId.isNotBlank())

        // Read inbox with token -> 1 message
        val inbox = request(
            "GET",
            "/api/v2/inbox/$dropId",
            headers = mapOf("X-Mailbox-Token" to token)
        )
        assertEquals(200, inbox.status)
        val inboxJson = JSONObject(inbox.body)
        assertEquals(1, inboxJson.getInt("count"))
        assertEquals(msgId, inboxJson.getJSONArray("messages").getJSONObject(0).getString("id"))

        // ACK message -> removed == 1
        val ack = request(
            "POST",
            "/api/v2/ack",
            body = JSONObject()
                .put("dropId", dropId)
                .put("messageIds", JSONArray().put(msgId))
                .toString(),
            headers = mapOf(
                "Content-Type" to "application/json",
                "X-Mailbox-Token" to token
            )
        )
        assertEquals(200, ack.status)
        assertEquals(1, JSONObject(ack.body).getInt("removed"))

        // Rendezvous: cross-site GET must return 403 WITHOUT burning slot
        val slotId = tokenHex('9')
        val rvCreate = request(
            "POST",
            "/api/v2/rendezvous",
            body = JSONObject()
                .put("slotId", slotId)
                .put("sealedBlob", "sealed-qr-blob")
                .put("ttlSeconds", 120)
                .toString(),
            headers = mapOf("Content-Type" to "application/json")
        )
        assertEquals(200, rvCreate.status)

        val rvCrossSite = rawHttpRequest(
            "GET",
            "/api/v2/rendezvous/$slotId",
            headers = mapOf("Sec-Fetch-Site" to "cross-site")
        )
        assertEquals(403, rvCrossSite.status)

        // Slot still intact and claimable once
        val rvClaim1 = request("GET", "/api/v2/rendezvous/$slotId")
        assertEquals(200, rvClaim1.status)
        assertEquals("sealed-qr-blob", JSONObject(rvClaim1.body).getString("sealedBlob"))

        // Burned after reading
        val rvClaim2 = request("GET", "/api/v2/rendezvous/$slotId")
        assertEquals(404, rvClaim2.status)
    }

    @Test
    fun webSocket_rejectsCrossOriginAndSupportsSubscribeLivePushAckAndPing() {
        // 1. Cross-origin WebSocket upgrade must be rejected with 403
        Socket("127.0.0.1", port).use { sock ->
            sock.soTimeout = 3_000
            val out = sock.getOutputStream()
            val req = "GET /api/v2/live HTTP/1.1\r\n" +
                "Host: 127.0.0.1:$port\r\n" +
                "Upgrade: websocket\r\n" +
                "Connection: Upgrade\r\n" +
                "Origin: https://evil.example\r\n" +
                "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\n" +
                "Sec-WebSocket-Version: 13\r\n\r\n"
            out.write(req.toByteArray(Charsets.ISO_8859_1))
            out.flush()
            val statusLine = readHeaderBlock(BufferedInputStream(sock.getInputStream())).first()
            assertTrue("Expected 403 but got: $statusLine", statusLine.contains("403"))
        }

        // 2. Valid native WebSocket upgrade (no Origin), SUBSCRIBE, live push, ACK, and RFC 6455 PING
        val token = tokenHex('a')
        val dropId = server.store.deriveDropId(token)!!

        Socket("127.0.0.1", port).use { sock ->
            sock.soTimeout = 3_000
            val input = BufferedInputStream(sock.getInputStream())
            val output = sock.getOutputStream()
            val wsKey = "dGhlIHNhbXBsZSBub25jZQ=="
            val req = "GET /api/v2/live HTTP/1.1\r\n" +
                "Host: 127.0.0.1:$port\r\n" +
                "Upgrade: websocket\r\n" +
                "Connection: Upgrade\r\n" +
                "Sec-WebSocket-Key: $wsKey\r\n" +
                "Sec-WebSocket-Version: 13\r\n\r\n"
            output.write(req.toByteArray(Charsets.ISO_8859_1))
            output.flush()

            val headerLines = readHeaderBlock(input)
            assertTrue(headerLines.first().contains("101"))
            val expectedAccept = Base64.getEncoder().encodeToString(
                MessageDigest.getInstance("SHA-1")
                    .digest((wsKey + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray(Charsets.ISO_8859_1))
            )
            assertTrue(headerLines.any { it.equals("Sec-WebSocket-Accept: $expectedAccept", ignoreCase = true) })

            // Send SUBSCRIBE
            sendMaskedFrame(
                output,
                opcode = 0x1,
                payload = JSONObject()
                    .put("type", "SUBSCRIBE")
                    .put("dropId", dropId)
                    .put("readToken", token)
                    .toString()
                    .toByteArray(Charsets.UTF_8)
            )
            val subResp = JSONObject(String(readServerFrame(input).second, Charsets.UTF_8))
            assertEquals("SUBSCRIBED", subResp.getString("type"))
            assertEquals(dropId, subResp.getString("dropId"))

            // HTTP POST /api/v2/send pushes live over WebSocket
            val sendResp = request(
                "POST",
                "/api/v2/send",
                body = JSONObject()
                    .put("dropId", dropId)
                    .put("ciphertext", "live-pushed-ciphertext")
                    .toString(),
                headers = mapOf("Content-Type" to "application/json")
            )
            assertEquals(200, sendResp.status)
            val sentMsgId = JSONObject(sendResp.body).getString("messageId")

            val pushed = JSONObject(String(readServerFrame(input).second, Charsets.UTF_8))
            assertEquals("MESSAGE", pushed.getString("type"))
            assertEquals(sentMsgId, pushed.getJSONObject("message").getString("id"))
            assertEquals("live-pushed-ciphertext", pushed.getJSONObject("message").getString("ciphertext"))

            // Send ACK over WebSocket
            sendMaskedFrame(
                output,
                opcode = 0x1,
                payload = JSONObject()
                    .put("type", "ACK")
                    .put("dropId", dropId)
                    .put("messageIds", JSONArray().put(sentMsgId))
                    .toString()
                    .toByteArray(Charsets.UTF_8)
            )
            val acked = JSONObject(String(readServerFrame(input).second, Charsets.UTF_8))
            assertEquals("ACKED", acked.getString("type"))
            assertEquals(1, acked.getInt("removed"))

            // RFC 6455 PING control frame -> PONG with matching payload
            val pingPayload = "hi".toByteArray(Charsets.UTF_8)
            sendMaskedFrame(output, opcode = 0x9, payload = pingPayload)
            val pongFrame = readServerFrame(input)
            assertEquals(0xA, pongFrame.first)
            assertEquals("hi", String(pongFrame.second, Charsets.UTF_8))
        }
    }

    @Test
    fun webSocket_closesUnauthenticatedSocketWith4008OnTimeout() {
        Socket("127.0.0.1", port).use { sock ->
            sock.soTimeout = 3_000
            val input = BufferedInputStream(sock.getInputStream())
            val output = sock.getOutputStream()
            val req = "GET /api/v2/live HTTP/1.1\r\n" +
                "Host: 127.0.0.1:$port\r\n" +
                "Upgrade: websocket\r\n" +
                "Connection: Upgrade\r\n" +
                "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\n" +
                "Sec-WebSocket-Version: 13\r\n\r\n"
            output.write(req.toByteArray(Charsets.ISO_8859_1))
            output.flush()

            val headers = readHeaderBlock(input)
            assertTrue(headers.first().contains("101"))

            // Do not authenticate -> server should close with 4008 after wsAuthTimeoutMs (600ms)
            val closeFrame = readServerFrame(input)
            assertEquals(0x8, closeFrame.first)
            assertTrue(closeFrame.second.size >= 2)
            val code = ((closeFrame.second[0].toInt() and 0xFF) shl 8) or
                (closeFrame.second[1].toInt() and 0xFF)
            assertEquals(4008, code)
        }
    }

    @Test
    fun httpSmugglingAndInvalidWebSocketHandshake_rejectedCleanly() {
        // 1. Duplicate Content-Length -> 400
        Socket("127.0.0.1", port).use { sock ->
            sock.soTimeout = 3_000
            val out = sock.getOutputStream()
            val req = "POST /api/v2/send HTTP/1.1\r\n" +
                "Host: 127.0.0.1:$port\r\n" +
                "Content-Type: application/json\r\n" +
                "Content-Length: 2\r\n" +
                "Content-Length: 5\r\n\r\n{}"
            out.write(req.toByteArray(Charsets.ISO_8859_1))
            out.flush()
            val statusLine = readHeaderBlock(BufferedInputStream(sock.getInputStream())).first()
            assertTrue("Expected 400 but got: $statusLine", statusLine.contains("400"))
        }

        // 2. Ambiguous Transfer-Encoding + Content-Length -> 400
        Socket("127.0.0.1", port).use { sock ->
            sock.soTimeout = 3_000
            val out = sock.getOutputStream()
            val req = "POST /api/v2/send HTTP/1.1\r\n" +
                "Host: 127.0.0.1:$port\r\n" +
                "Content-Type: application/json\r\n" +
                "Transfer-Encoding: chunked\r\n" +
                "Content-Length: 2\r\n\r\n0\r\n\r\n"
            out.write(req.toByteArray(Charsets.ISO_8859_1))
            out.flush()
            val statusLine = readHeaderBlock(BufferedInputStream(sock.getInputStream())).first()
            assertTrue("Expected 400 but got: $statusLine", statusLine.contains("400"))
        }

        // 3. Invalid Sec-WebSocket-Key (not 16 decoded bytes) -> 400
        Socket("127.0.0.1", port).use { sock ->
            sock.soTimeout = 3_000
            val out = sock.getOutputStream()
            val req = "GET /api/v2/live HTTP/1.1\r\n" +
                "Host: 127.0.0.1:$port\r\n" +
                "Upgrade: websocket\r\n" +
                "Connection: Upgrade\r\n" +
                "Sec-WebSocket-Key: YWJjZA==\r\n" +
                "Sec-WebSocket-Version: 13\r\n\r\n"
            out.write(req.toByteArray(Charsets.ISO_8859_1))
            out.flush()
            val statusLine = readHeaderBlock(BufferedInputStream(sock.getInputStream())).first()
            assertTrue("Expected 400 but got: $statusLine", statusLine.contains("400"))
        }

        // 4. Unsupported Sec-WebSocket-Version -> 426
        Socket("127.0.0.1", port).use { sock ->
            sock.soTimeout = 3_000
            val out = sock.getOutputStream()
            val req = "GET /api/v2/live HTTP/1.1\r\n" +
                "Host: 127.0.0.1:$port\r\n" +
                "Upgrade: websocket\r\n" +
                "Connection: Upgrade\r\n" +
                "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\n" +
                "Sec-WebSocket-Version: 8\r\n\r\n"
            out.write(req.toByteArray(Charsets.ISO_8859_1))
            out.flush()
            val statusLine = readHeaderBlock(BufferedInputStream(sock.getInputStream())).first()
            assertTrue("Expected 426 but got: $statusLine", statusLine.contains("426"))
        }

        // 5. Binary frame rejected with close 1003
        Socket("127.0.0.1", port).use { sock ->
            sock.soTimeout = 3_000
            val input = BufferedInputStream(sock.getInputStream())
            val output = sock.getOutputStream()
            val req = "GET /api/v2/live HTTP/1.1\r\n" +
                "Host: 127.0.0.1:$port\r\n" +
                "Upgrade: websocket\r\n" +
                "Connection: Upgrade\r\n" +
                "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\n" +
                "Sec-WebSocket-Version: 13\r\n\r\n"
            output.write(req.toByteArray(Charsets.ISO_8859_1))
            output.flush()
            assertTrue(readHeaderBlock(input).first().contains("101"))

            sendMaskedFrame(output, opcode = 0x2, payload = byteArrayOf(1, 2, 3))
            val closeFrame = readServerFrame(input)
            assertEquals(0x8, closeFrame.first)
            val code = ((closeFrame.second[0].toInt() and 0xFF) shl 8) or
                (closeFrame.second[1].toInt() and 0xFF)
            assertEquals(1003, code)
        }
    }

    @Test
    fun httpKeepAlive_reusesSingleTcpSocketAcrossRequests() {
        Socket("127.0.0.1", port).use { sock ->
            sock.soTimeout = 3_000
            val input = BufferedInputStream(sock.getInputStream())
            val output = sock.getOutputStream()

            // First HTTP/1.1 request without Connection: close -> should receive keep-alive
            val req1 = "GET /api/v2/ping HTTP/1.1\r\nHost: 127.0.0.1:$port\r\n\r\n"
            output.write(req1.toByteArray(Charsets.ISO_8859_1))
            output.flush()

            val headers1 = readHeaderBlock(input)
            assertTrue(headers1.first().contains("200"))
            val conn1 = headers1.firstOrNull { it.startsWith("Connection:", ignoreCase = true) }
            assertEquals("Connection: keep-alive", conn1)
            val len1 = headers1.first { it.startsWith("Content-Length:", ignoreCase = true) }
                .substringAfter(':').trim().toInt()
            val body1 = ByteArray(len1)
            var read1 = 0
            while (read1 < len1) {
                val n = input.read(body1, read1, len1 - read1)
                assertTrue(n > 0)
                read1 += n
            }
            assertEquals("ok", JSONObject(String(body1, Charsets.UTF_8)).getString("status"))

            // Second request on the exact same TCP socket with Connection: close
            val req2 = "GET /api/v2/relay-info HTTP/1.1\r\nHost: 127.0.0.1:$port\r\nConnection: close\r\n\r\n"
            output.write(req2.toByteArray(Charsets.ISO_8859_1))
            output.flush()

            val headers2 = readHeaderBlock(input)
            assertTrue(headers2.first().contains("200"))
            val conn2 = headers2.firstOrNull { it.startsWith("Connection:", ignoreCase = true) }
            assertEquals("Connection: close", conn2)
            val len2 = headers2.first { it.startsWith("Content-Length:", ignoreCase = true) }
                .substringAfter(':').trim().toInt()
            val body2 = ByteArray(len2)
            var read2 = 0
            while (read2 < len2) {
                val n = input.read(body2, read2, len2 - read2)
                assertTrue(n > 0)
                read2 += n
            }
            val infoJson = JSONObject(String(body2, Charsets.UTF_8))
            assertEquals(2, infoJson.getInt("protocol"))
            assertTrue(infoJson.getBoolean("ramOnly"))
        }
    }

    @Test
    fun webUiEnabled_servesAllowlistedAssetsWithCspAndBlocksTraversal() {
        val fakeWebSha = "b".repeat(64)
        val fakeAssets = mapOf(
            "index.html" to "<!doctype html><title>GhostKey</title>".toByteArray(Charsets.UTF_8),
            "ghostkey-core.mjs" to "export const ok = true;\n".toByteArray(Charsets.UTF_8)
        )
        val webServer = LoopbackRelayServer(
            config = RelayConfig(port = 0, webUiEnabled = true, webUiSha256 = fakeWebSha),
            allowEphemeralFallback = false,
            webUiAssetProvider = { name -> fakeAssets[name] }
        )
        val webPort = webServer.start()
        try {
            fun webRequest(method: String, path: String): HttpResp {
                val conn = URL("http://127.0.0.1:$webPort$path").openConnection() as HttpURLConnection
                conn.requestMethod = method
                conn.connectTimeout = 3_000
                conn.readTimeout = 3_000
                conn.instanceFollowRedirects = false
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val headers = HashMap<String, String>()
                for ((k, v) in conn.headerFields) {
                    if (k != null && !v.isNullOrEmpty()) {
                        headers[k.lowercase()] = v.joinToString(", ")
                    }
                }
                conn.disconnect()
                return HttpResp(code, text, headers)
            }

            val info = webRequest("GET", "/api/v2/relay-info")
            assertEquals(200, info.status)
            val infoJson = JSONObject(info.body)
            assertTrue(infoJson.getBoolean("webUiEnabled"))
            assertEquals(fakeWebSha, infoJson.getString("webUiSha256"))

            val root = webRequest("GET", "/")
            assertEquals(200, root.status)
            assertEquals("text/html; charset=utf-8", root.headers["content-type"])
            assertEquals("<!doctype html><title>GhostKey</title>", root.body)
            assertTrue(root.headers["content-security-policy"]?.contains("script-src 'self'") == true)
            assertEquals("DENY", root.headers["x-frame-options"])
            assertEquals("nosniff", root.headers["x-content-type-options"])

            val head = webRequest("HEAD", "/")
            assertEquals(200, head.status)
            assertTrue(head.body.isEmpty())
            assertTrue((head.headers["content-length"]?.toIntOrNull() ?: 0) > 0)

            val mod = webRequest("GET", "/ghostkey-core.mjs")
            assertEquals(200, mod.status)
            assertEquals("application/javascript; charset=utf-8", mod.headers["content-type"])

            assertEquals(404, webRequest("GET", "/../etc/passwd").status)
            assertEquals(404, webRequest("GET", "/package.json").status)
            assertEquals(405, webRequest("POST", "/").status)

            // HEAD with Content-Length must be rejected cleanly with 400 (no keep-alive desync)
            Socket("127.0.0.1", webPort).use { sock ->
                sock.soTimeout = 3_000
                val out = sock.getOutputStream()
                val req = "HEAD / HTTP/1.1\r\n" +
                    "Host: 127.0.0.1:$webPort\r\n" +
                    "Content-Length: 5\r\n\r\nhello"
                out.write(req.toByteArray(Charsets.ISO_8859_1))
                out.flush()
                val headers = readHeaderBlock(BufferedInputStream(sock.getInputStream()))
                assertTrue("Expected 400 but got: ${headers.first()}", headers.first().contains("400"))
            }

            // Duplicate Sec-Fetch-Site headers containing cross-site must still be blocked with 403
            Socket("127.0.0.1", webPort).use { sock ->
                sock.soTimeout = 3_000
                val out = sock.getOutputStream()
                val req = "GET /api/v2/ping HTTP/1.1\r\n" +
                    "Host: 127.0.0.1:$webPort\r\n" +
                    "Sec-Fetch-Site: same-origin\r\n" +
                    "Sec-Fetch-Site: cross-site\r\n\r\n"
                out.write(req.toByteArray(Charsets.ISO_8859_1))
                out.flush()
                val headers = readHeaderBlock(BufferedInputStream(sock.getInputStream()))
                assertTrue("Expected 403 but got: ${headers.first()}", headers.first().contains("403"))
            }
        } finally {
            webServer.stop(wipeStore = true)
        }
    }

    private fun readHeaderBlock(input: BufferedInputStream): List<String> {
        val lines = ArrayList<String>()
        while (true) {
            val buf = ByteArrayOutputStream()
            while (true) {
                val b = input.read()
                if (b == -1 || b == '\n'.code) break
                if (b != '\r'.code) buf.write(b)
            }
            val line = buf.toString("ISO-8859-1")
            if (line.isEmpty()) break
            lines.add(line)
        }
        assertNotNull(lines.firstOrNull())
        return lines
    }

    private fun sendMaskedFrame(output: OutputStream, opcode: Int, payload: ByteArray) {
        val mask = ByteArray(4)
        Random(42).nextBytes(mask)
        output.write(0x80 or (opcode and 0x0F))
        val len = payload.size
        when {
            len <= 125 -> output.write(0x80 or len)
            len <= 65_535 -> {
                output.write(0x80 or 126)
                output.write((len ushr 8) and 0xFF)
                output.write(len and 0xFF)
            }
            else -> throw IllegalArgumentException("Test payload too large")
        }
        output.write(mask)
        val masked = ByteArray(len)
        for (i in 0 until len) {
            masked[i] = (payload[i].toInt() xor mask[i and 3].toInt()).toByte()
        }
        output.write(masked)
        output.flush()
    }

    private fun readServerFrame(input: InputStream): Pair<Int, ByteArray> {
        val b0 = input.read()
        val b1 = input.read()
        assertTrue("Unexpected EOF reading WS frame", b0 >= 0 && b1 >= 0)
        val opcode = b0 and 0x0F
        val len7 = b1 and 0x7F
        val len = when (len7) {
            126 -> ((input.read() and 0xFF) shl 8) or (input.read() and 0xFF)
            127 -> {
                var v = 0L
                repeat(8) { v = (v shl 8) or (input.read().toLong() and 0xFFL) }
                v.toInt()
            }
            else -> len7
        }
        val data = ByteArray(len)
        var read = 0
        while (read < len) {
            val n = input.read(data, read, len - read)
            assertTrue("Unexpected EOF reading WS payload", n > 0)
            read += n
        }
        return opcode to data
    }
}
