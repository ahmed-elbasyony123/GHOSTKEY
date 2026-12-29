package com.ghostkey.relay.server

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.BindException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URI
import java.security.MessageDigest
import java.util.Arrays
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.Semaphore
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Pure-Kotlin Wire Protocol v2 loopback HTTP/1.1 + RFC 6455 WebSocket server.
 *
 * Security invariants:
 * - Binds strictly to `127.0.0.1` (never `0.0.0.0`).
 * - Enforces socket read timeouts (Slowloris protection), strict header bounds,
 *   `Content-Type: application/json` (415), body caps (413), `Sec-Fetch-Site: cross-site` (403),
 *   WebSocket `Origin` vs `Host` validation, and zero payload/identifier logging.
 */
class LoopbackRelayServer(
    val config: RelayConfig = RelayConfig(),
    val store: RamMailboxStore = RamMailboxStore(config),
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val allowEphemeralFallback: Boolean = true,
    private val webUiAssetProvider: ((String) -> ByteArray?)? = null
) {
    private val running = AtomicBoolean(false)
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile var boundPort: Int = 0
        private set

    val baseUrl: String
        get() = "http://${RelayConfig.LOOPBACK_HOST}:$boundPort"

    val isRunning: Boolean
        get() = running.get()

    private val httpConnectionPermits = Semaphore(config.maxConcurrentHttpConnections)
    private val activeJsonBodies = AtomicInteger(0)
    private val activeInflightBytes = AtomicLong(0L)
    private val activeWsCount = AtomicInteger(0)

    private val wsClients = ConcurrentHashMap.newKeySet<WsClientSession>()
    private val activeSubscriptions = ConcurrentHashMap<String, MutableSet<WsClientSession>>()

    private var acceptThread: Thread? = null
    private var workerPool: ExecutorService? = null
    private var scheduler: ScheduledExecutorService? = null

    fun start(): Int {
        check(running.compareAndSet(false, true)) { "LoopbackRelayServer is already running" }
        val loopback = InetAddress.getByName(RelayConfig.LOOPBACK_HOST)
        val socket = ServerSocket().apply {
            reuseAddress = true
        }
        try {
            try {
                socket.bind(InetSocketAddress(loopback, config.port), SOCKET_BACKLOG)
            } catch (e: BindException) {
                if (config.port != 0 && allowEphemeralFallback) {
                    socket.bind(InetSocketAddress(loopback, 0), SOCKET_BACKLOG)
                } else {
                    throw e
                }
            }
            serverSocket = socket
            boundPort = socket.localPort

            val threadCounter = AtomicInteger(1)
            val maxWorkers = (config.maxConcurrentHttpConnections + config.maxWsClients + 16).coerceAtLeast(32)
            val workers = ThreadPoolExecutor(
                8.coerceAtMost(maxWorkers),
                maxWorkers,
                60L,
                TimeUnit.SECONDS,
                SynchronousQueue<Runnable>(),
                { r ->
                    Thread(r, "ghost-relay-worker-${threadCounter.getAndIncrement()}").apply {
                        isDaemon = true
                    }
                }
            )
            workerPool = workers

            val sched = Executors.newSingleThreadScheduledExecutor { r ->
                Thread(r, "ghost-relay-scheduler").apply { isDaemon = true }
            }
            scheduler = sched

            sched.scheduleAtFixedRate(
                { runCatching { store.runGc(activeSubscribedDropIds(), clock()) } },
                config.gcIntervalMs,
                config.gcIntervalMs,
                TimeUnit.MILLISECONDS
            )
            sched.scheduleAtFixedRate(
                { runCatching { runWsHeartbeat() } },
                config.wsHeartbeatIntervalMs,
                config.wsHeartbeatIntervalMs,
                TimeUnit.MILLISECONDS
            )

            val acceptor = Thread({ acceptLoop(socket, workers) }, "ghost-relay-accept").apply {
                isDaemon = true
            }
            acceptThread = acceptor
            acceptor.start()
            return boundPort
        } catch (t: Throwable) {
            running.set(false)
            runCatching { socket.close() }
            serverSocket = null
            boundPort = 0
            throw t
        }
    }

    fun stop(wipeStore: Boolean = false) {
        if (!running.compareAndSet(true, false)) {
            if (wipeStore) store.wipeAll()
            return
        }
        runCatching { serverSocket?.close() }
        serverSocket = null
        boundPort = 0

        runCatching { scheduler?.shutdownNow() }
        scheduler = null

        for (client in wsClients.toList()) {
            runCatching { client.closeGracefully(1001, "Relay stopping") }
        }
        wsClients.clear()
        activeSubscriptions.clear()
        activeWsCount.set(0)

        runCatching { workerPool?.shutdownNow() }
        workerPool = null
        acceptThread = null

        if (wipeStore) {
            store.wipeAll()
        }
    }

    fun activeSubscribedDropIds(): Set<String> = HashSet(activeSubscriptions.keys)

    fun activeWebSocketCount(): Int = wsClients.size

    fun telemetrySnapshot(): RelayTelemetrySnapshot =
        store.telemetrySnapshot(activeWsSockets = wsClients.size, nowMs = clock())

    private fun acceptLoop(server: ServerSocket, workers: ExecutorService) {
        while (running.get() && !server.isClosed) {
            val client = try {
                server.accept()
            } catch (_: SocketException) {
                break
            } catch (_: IOException) {
                if (!running.get()) break else continue
            }

            if (!httpConnectionPermits.tryAcquire()) {
                runCatching {
                    client.soTimeout = 2_000
                    writeJsonResponse(
                        client.getOutputStream(),
                        503,
                        JSONObject().put("error", "Relay busy; try again shortly"),
                        mapOf("Retry-After" to "5")
                    )
                }
                runCatching { client.close() }
                continue
            }

            try {
                workers.execute { handleConnection(client) }
            } catch (_: Throwable) {
                httpConnectionPermits.release()
                runCatching { client.close() }
            }
        }
    }

    private fun handleConnection(socket: Socket) {
        var permitHeld = true
        var upgradedToWs = false
        try {
            socket.tcpNoDelay = true
            val input = BufferedInputStream(socket.getInputStream(), 8192)
            val output = socket.getOutputStream()

            var requestsHandled = 0
            while (running.get() && !socket.isClosed && requestsHandled < config.maxKeepAliveRequests) {
                if (requestsHandled > 0) {
                    socket.soTimeout = config.keepAliveTimeoutMs
                    input.mark(1)
                    val nextByte = try {
                        input.read()
                    } catch (_: SocketTimeoutException) {
                        break
                    }
                    if (nextByte == -1) break
                    input.reset()
                }

                val headDeadlineNanos = System.nanoTime() + config.headersTimeoutMs.toLong() * 1_000_000L
                updateSocketTimeoutForDeadline(socket, headDeadlineNanos)
                val request = parseHttpHead(socket, input, headDeadlineNanos) ?: break
                if (request.parseErrorStatus != null) {
                    writeJsonResponse(
                        output,
                        request.parseErrorStatus,
                        JSONObject().put("error", request.parseErrorMessage ?: "Bad request"),
                        keepAlive = false
                    )
                    break
                }

                // Enforce Sec-Fetch-Site: cross-site BEFORE any endpoint logic or rendezvous claim
                if (headerHasToken(request.headers["sec-fetch-site"], "cross-site")) {
                    writeJsonResponse(
                        output,
                        403,
                        JSONObject().put("error", "Cross-site requests forbidden"),
                        keepAlive = false
                    )
                    break
                }

                val isWsUpgrade = request.method == "GET" &&
                    request.pathname == "/api/v2/live" &&
                    request.headers["upgrade"]?.equals("websocket", ignoreCase = true) == true &&
                    headerHasToken(request.headers["connection"], "upgrade")

                if (isWsUpgrade) {
                    // Release HTTP slot before entering long-lived WebSocket loop
                    httpConnectionPermits.release()
                    permitHeld = false
                    upgradedToWs = true
                    handleWebSocketUpgrade(socket, input, output, request.headers)
                    return
                }

                val hasBodyHeaders = request.headers.containsKey("content-length") ||
                    request.headers.containsKey("transfer-encoding")
                if ((request.method == "GET" || request.method == "HEAD") && hasBodyHeaders) {
                    writeJsonResponse(
                        output,
                        400,
                        JSONObject().put("error", "${request.method} requests must not include a request body"),
                        keepAlive = false
                    )
                    break
                }
                val allowKeepAlive = request.httpVersion.equals("HTTP/1.1", ignoreCase = true) &&
                    !headerHasToken(request.headers["connection"], "close") &&
                    (requestsHandled + 1) < config.maxKeepAliveRequests

                val canKeepAlive = handleHttpRequest(socket, input, output, request, allowKeepAlive)
                requestsHandled++
                if (!canKeepAlive) break
            }
        } catch (_: SocketTimeoutException) {
            runCatching {
                writeJsonResponse(
                    socket.getOutputStream(),
                    408,
                    JSONObject().put("error", "Request timeout"),
                    keepAlive = false
                )
            }
        } catch (_: IOException) {
            // Connection closed abruptly by peer
        } catch (_: Throwable) {
            runCatching {
                writeJsonResponse(
                    socket.getOutputStream(),
                    500,
                    JSONObject().put("error", "Internal error"),
                    keepAlive = false
                )
            }
        } finally {
            if (permitHeld) httpConnectionPermits.release()
            if (!upgradedToWs) runCatching { socket.close() }
        }
    }

    private data class ParsedHttpHead(
        val method: String = "",
        val pathname: String = "",
        val httpVersion: String = "HTTP/1.1",
        val headers: Map<String, String> = emptyMap(),
        val parseErrorStatus: Int? = null,
        val parseErrorMessage: String? = null
    )

    private fun parseHttpHead(
        socket: Socket,
        input: BufferedInputStream,
        deadlineNanos: Long
    ): ParsedHttpHead? {
        var totalBytes = 0
        val requestLine = readAsciiLine(input, config.maxHeaderBytes, socket, deadlineNanos) ?: return null
        if (requestLine.tooLarge) {
            return ParsedHttpHead(parseErrorStatus = 431, parseErrorMessage = "Request headers too large")
        }
        totalBytes += requestLine.byteCount
        if (requestLine.text.isEmpty()) return null

        val parts = requestLine.text.split(' ')
        if (parts.size != 3 || (parts[2] != "HTTP/1.1" && parts[2] != "HTTP/1.0")) {
            return ParsedHttpHead(parseErrorStatus = 400, parseErrorMessage = "Bad request")
        }
        val method = parts[0].uppercase(Locale.US)
        val rawTarget = parts[1]
        val pathname = extractPathname(rawTarget)
            ?: return ParsedHttpHead(parseErrorStatus = 400, parseErrorMessage = "Bad request")

        val headers = HashMap<String, String>()
        var lineCount = 0
        while (true) {
            val remaining = config.maxHeaderBytes - totalBytes
            if (remaining <= 0) {
                return ParsedHttpHead(parseErrorStatus = 431, parseErrorMessage = "Request headers too large")
            }
            val line = readAsciiLine(input, remaining, socket, deadlineNanos)
                ?: return ParsedHttpHead(parseErrorStatus = 400, parseErrorMessage = "Bad request")
            if (line.tooLarge) {
                return ParsedHttpHead(parseErrorStatus = 431, parseErrorMessage = "Request headers too large")
            }
            totalBytes += line.byteCount
            if (line.text.isEmpty()) break

            lineCount++
            if (lineCount > config.maxHeaderLines) {
                return ParsedHttpHead(parseErrorStatus = 431, parseErrorMessage = "Too many headers")
            }
            val colon = line.text.indexOf(':')
            if (colon <= 0) {
                return ParsedHttpHead(parseErrorStatus = 400, parseErrorMessage = "Malformed header")
            }
            val rawName = line.text.substring(0, colon)
            if (rawName.any { it.isWhitespace() } || !HEADER_NAME_REGEX.matches(rawName)) {
                return ParsedHttpHead(parseErrorStatus = 400, parseErrorMessage = "Malformed header")
            }
            val key = rawName.lowercase(Locale.US)
            val value = line.text.substring(colon + 1).trim()
            if ((key == "content-length" || key == "host" || key == "transfer-encoding") && headers.containsKey(key)) {
                return ParsedHttpHead(parseErrorStatus = 400, parseErrorMessage = "Duplicate $key header")
            }
            val prev = headers[key]
            headers[key] = if (prev == null) value else "$prev, $value"
        }

        if (headers.containsKey("transfer-encoding") && headers.containsKey("content-length")) {
            return ParsedHttpHead(parseErrorStatus = 400, parseErrorMessage = "Ambiguous Transfer-Encoding and Content-Length")
        }
        val te = headers["transfer-encoding"]?.trim()?.lowercase(Locale.US)
        if (te != null && te != "chunked") {
            return ParsedHttpHead(parseErrorStatus = 400, parseErrorMessage = "Unsupported Transfer-Encoding")
        }

        return ParsedHttpHead(method = method, pathname = pathname, httpVersion = parts[2], headers = headers)
    }

    private fun extractPathname(rawTarget: String): String? {
        if (rawTarget.isEmpty() || rawTarget.indexOf('\u0000') >= 0) return null
        return if (rawTarget.startsWith("/")) {
            val q = rawTarget.indexOf('?')
            val path = if (q >= 0) rawTarget.substring(0, q) else rawTarget
            if (path.isEmpty()) "/" else path
        } else {
            runCatching { URI(rawTarget).rawPath?.ifEmpty { "/" } }.getOrNull()
        }
    }

    private data class LineReadResult(
        val text: String,
        val byteCount: Int,
        val tooLarge: Boolean = false
    )

    private fun readAsciiLine(
        input: InputStream,
        maxBytes: Int,
        socket: Socket? = null,
        deadlineNanos: Long = 0L
    ): LineReadResult? {
        val buf = ByteArrayOutputStream(128)
        var count = 0
        if (socket != null && deadlineNanos > 0L) {
            updateSocketTimeoutForDeadline(socket, deadlineNanos)
        }
        while (true) {
            if (deadlineNanos > 0L && (count and 63) == 63 && socket != null) {
                updateSocketTimeoutForDeadline(socket, deadlineNanos)
            }
            val b = input.read()
            if (deadlineNanos > 0L && System.nanoTime() > deadlineNanos) {
                throw SocketTimeoutException("Request deadline exceeded")
            }
            if (b == -1) {
                if (count == 0) return null
                break
            }
            count++
            if (count > maxBytes) {
                return LineReadResult("", count, tooLarge = true)
            }
            if (b == '\n'.code) {
                break
            }
            buf.write(b)
        }
        val bytes = buf.toByteArray()
        val len = if (bytes.isNotEmpty() && bytes[bytes.size - 1] == '\r'.code.toByte()) {
            bytes.size - 1
        } else {
            bytes.size
        }
        return LineReadResult(String(bytes, 0, len, Charsets.ISO_8859_1), count)
    }

    private fun handleHttpRequest(
        socket: Socket,
        input: BufferedInputStream,
        output: OutputStream,
        request: ParsedHttpHead,
        allowKeepAlive: Boolean
    ): Boolean {
        val pathname = request.pathname
        val hasBodyHeaders = request.headers.containsKey("content-length") ||
            request.headers.containsKey("transfer-encoding")
        val safeNoBodyKeepAlive = allowKeepAlive && !hasBodyHeaders
        if (!pathname.startsWith("/api/")) {
            val provider = webUiAssetProvider
            if (!config.webUiEnabled || provider == null) {
                writeJsonResponse(output, 404, JSONObject().put("error", "Web UI disabled on this relay"), keepAlive = safeNoBodyKeepAlive)
                return safeNoBodyKeepAlive
            }
            if (request.method != "GET" && request.method != "HEAD") {
                writeJsonResponse(
                    output,
                    405,
                    JSONObject().put("error", "Method not allowed"),
                    extraHeaders = mapOf("Allow" to "GET, HEAD"),
                    keepAlive = safeNoBodyKeepAlive
                )
                return safeNoBodyKeepAlive
            }
            val route = WEB_UI_ROUTES[pathname]
            if (route == null) {
                writeJsonResponse(output, 404, JSONObject().put("error", "Not found"), keepAlive = safeNoBodyKeepAlive)
                return safeNoBodyKeepAlive
            }
            val (assetName, contentType) = route
            val assetBytes = runCatching { provider(assetName) }.getOrNull()
            if (assetBytes == null) {
                writeJsonResponse(output, 404, JSONObject().put("error", "Not found"), keepAlive = safeNoBodyKeepAlive)
                return safeNoBodyKeepAlive
            }
            writeStaticResponse(
                output = output,
                statusCode = 200,
                contentType = contentType,
                bodyBytes = assetBytes,
                headOnly = request.method == "HEAD",
                keepAlive = safeNoBodyKeepAlive
            )
            return safeNoBodyKeepAlive
        }

        val method = request.method
        val nowMs = clock()

        if (method == "GET" && pathname == "/api/v2/ping") {
            writeJsonResponse(
                output,
                200,
                JSONObject()
                    .put("status", "ok")
                    .put("timestamp", nowMs),
                keepAlive = safeNoBodyKeepAlive
            )
            return safeNoBodyKeepAlive
        }

        if (method == "GET" && pathname == "/api/v2/relay-info") {
            val webUiLive = config.webUiEnabled && webUiAssetProvider != null
            val info = JSONObject()
                .put("protocol", 2)
                .put("ramOnly", true)
                .put("webUiEnabled", webUiLive)
                .put("buildSha256", config.buildSha256)
            if (webUiLive && config.webUiSha256.isNotBlank()) {
                info.put("webUiSha256", config.webUiSha256)
            }
            writeJsonResponse(
                output,
                200,
                info,
                keepAlive = safeNoBodyKeepAlive
            )
            return safeNoBodyKeepAlive
        }

        if (method == "POST" && pathname == "/api/v2/register") {
            val retry = store.checkRegisterRateLimit(nowMs)
            if (retry > 0) {
                writeJsonResponse(
                    output,
                    429,
                    JSONObject().put("error", "Rate limit exceeded"),
                    mapOf("Retry-After" to retry.toString()),
                    keepAlive = false
                )
                return false
            }
            val body = readJsonBody(socket, input, output, request.headers) ?: return false
            val dropId = store.normId(body.optStringOrNull("dropId"))
            if (dropId == null) {
                writeJsonResponse(output, 400, JSONObject().put("error", "Invalid dropId"), keepAlive = allowKeepAlive)
                return allowKeepAlive
            }
            val auth = store.authenticate(dropId, mailboxToken(request.headers), nowMs)
            if (auth !is AuthResult.Success) {
                replyAuthFailure(output, auth, keepAlive = allowKeepAlive)
                return allowKeepAlive
            }
            if (body.has("sendTokenHash")) {
                val rawHash = if (body.isNull("sendTokenHash")) "" else body.optStringOrNull("sendTokenHash")
                if (rawHash == null || !store.setSendTokenHash(dropId, rawHash)) {
                    writeJsonResponse(output, 400, JSONObject().put("error", "Invalid sendTokenHash"), keepAlive = allowKeepAlive)
                    return allowKeepAlive
                }
            }
            writeJsonResponse(output, 200, JSONObject().put("success", true), keepAlive = allowKeepAlive)
            return allowKeepAlive
        }

        if (method == "POST" && pathname == "/api/v2/send") {
            val body = readJsonBody(socket, input, output, request.headers) ?: return false
            val dropId = store.normId(body.optStringOrNull("dropId"))
            if (dropId == null) {
                writeJsonResponse(output, 400, JSONObject().put("error", "Invalid dropId"), keepAlive = allowKeepAlive)
                return allowKeepAlive
            }
            val ciphertext = body.optStringOrNull("ciphertext")
            if (ciphertext.isNullOrEmpty()) {
                writeJsonResponse(output, 400, JSONObject().put("error", "Ciphertext is required"), keepAlive = allowKeepAlive)
                return allowKeepAlive
            }
            val ttlSeconds = body.optFiniteDoubleOrNull("ttlSeconds")
            val sendToken = request.headers["x-send-token"]?.trim()?.takeIf { it.isNotEmpty() }
                ?: body.optStringOrNull("sendToken")?.trim()
            when (val enq = store.enqueueMessage(dropId, ciphertext, ttlSeconds, nowMs, sendToken)) {
                is EnqueueResult.Error -> {
                    writeJsonResponse(output, enq.statusCode, JSONObject().put("error", enq.error), enq.headers, keepAlive = allowKeepAlive)
                }
                is EnqueueResult.Success -> {
                    pushLive(dropId, enq.message)
                    writeJsonResponse(
                        output,
                        200,
                        JSONObject()
                            .put("success", true)
                            .put("messageId", enq.message.id),
                        keepAlive = allowKeepAlive
                    )
                }
            }
            return allowKeepAlive
        }

        if (method == "GET" && pathname.startsWith("/api/v2/inbox/")) {
            val rawDropId = pathname.removePrefix("/api/v2/inbox/")
            val dropId = store.normId(rawDropId)
            if (dropId == null) {
                writeJsonResponse(output, 400, JSONObject().put("error", "Invalid dropId"), keepAlive = safeNoBodyKeepAlive)
                return safeNoBodyKeepAlive
            }
            when (val inbox = store.readInbox(dropId, mailboxToken(request.headers), nowMs)) {
                is InboxResult.Failure -> replyAuthFailure(output, inbox.authFailure, keepAlive = safeNoBodyKeepAlive)
                is InboxResult.Success -> {
                    val arr = JSONArray()
                    for (m in inbox.messages) {
                        arr.put(wireMessageToJson(m))
                    }
                    writeJsonResponse(
                        output,
                        200,
                        JSONObject()
                            .put("dropId", inbox.dropId)
                            .put("count", inbox.messages.size)
                            .put("more", inbox.more)
                            .put("messages", arr),
                        keepAlive = safeNoBodyKeepAlive
                    )
                }
            }
            return safeNoBodyKeepAlive
        }

        if (method == "POST" && pathname == "/api/v2/ack") {
            val body = readJsonBody(socket, input, output, request.headers) ?: return false
            val dropId = store.normId(body.optStringOrNull("dropId"))
            if (dropId == null) {
                writeJsonResponse(output, 400, JSONObject().put("error", "Invalid dropId"), keepAlive = allowKeepAlive)
                return allowKeepAlive
            }
            val auth = store.authenticate(dropId, mailboxToken(request.headers), nowMs)
            if (auth !is AuthResult.Success) {
                replyAuthFailure(output, auth, keepAlive = allowKeepAlive)
                return allowKeepAlive
            }
            val rawIds = body.optJSONArray("messageIds")?.let { jsonArrayToList(it) }
            val ids = store.parseMessageIds(rawIds)
            if (ids == null) {
                writeJsonResponse(
                    output,
                    400,
                    JSONObject().put("error", "messageIds must be an array of strings"),
                    keepAlive = allowKeepAlive
                )
                return allowKeepAlive
            }
            val removed = store.ackMessagesAuthorized(dropId, ids, nowMs)
            writeJsonResponse(
                output,
                200,
                JSONObject()
                    .put("success", true)
                    .put("removed", removed),
                keepAlive = allowKeepAlive
            )
            return allowKeepAlive
        }

        if (method == "POST" && pathname == "/api/v2/rendezvous") {
            val body = readJsonBody(socket, input, output, request.headers) ?: return false
            val slotId = store.normId(body.optStringOrNull("slotId"))
            if (slotId == null) {
                writeJsonResponse(output, 400, JSONObject().put("error", "Invalid slotId"), keepAlive = allowKeepAlive)
                return allowKeepAlive
            }
            val sealedBlob = body.optStringOrNull("sealedBlob")
            if (sealedBlob.isNullOrEmpty()) {
                writeJsonResponse(
                    output,
                    400,
                    JSONObject().put("error", "sealedBlob must be a non-empty string"),
                    keepAlive = allowKeepAlive
                )
                return allowKeepAlive
            }
            val ttlSeconds = body.optFiniteDoubleOrNull("ttlSeconds")
            when (val res = store.createRendezvous(slotId, sealedBlob, ttlSeconds, nowMs)) {
                is RendezvousCreateResult.Error -> {
                    writeJsonResponse(output, res.statusCode, JSONObject().put("error", res.error), res.headers, keepAlive = allowKeepAlive)
                }
                is RendezvousCreateResult.Success -> {
                    writeJsonResponse(
                        output,
                        200,
                        JSONObject()
                            .put("success", true)
                            .put("slotId", res.slotId)
                            .put("expiresAt", res.expiresAt)
                            .put("ttlSeconds", res.ttlSeconds),
                        keepAlive = allowKeepAlive
                    )
                }
            }
            return allowKeepAlive
        }

        if (method == "GET" && pathname.startsWith("/api/v2/rendezvous/")) {
            val rawSlotId = pathname.removePrefix("/api/v2/rendezvous/")
            val slotId = store.normId(rawSlotId)
            if (slotId == null) {
                writeJsonResponse(output, 404, JSONObject().put("error", "Endpoint not found"), keepAlive = safeNoBodyKeepAlive)
                return safeNoBodyKeepAlive
            }
            val claimed = store.claimRendezvous(slotId, nowMs)
            if (claimed == null) {
                writeJsonResponse(
                    output,
                    404,
                    JSONObject().put("error", "Rendezvous slot not found or expired"),
                    keepAlive = safeNoBodyKeepAlive
                )
                return safeNoBodyKeepAlive
            }
            writeJsonResponse(
                output,
                200,
                JSONObject()
                    .put("sealedBlob", claimed.sealedBlob)
                    .put("createdAt", claimed.createdAt),
                keepAlive = safeNoBodyKeepAlive
            )
            return safeNoBodyKeepAlive
        }

        writeJsonResponse(output, 404, JSONObject().put("error", "Endpoint not found"), keepAlive = safeNoBodyKeepAlive)
        return safeNoBodyKeepAlive
    }

    private fun readJsonBody(
        socket: Socket,
        input: BufferedInputStream,
        output: OutputStream,
        headers: Map<String, String>
    ): JSONObject? {
        val contentType = headers["content-type"]
        if (contentType == null || !contentType.lowercase(Locale.US).contains("application/json")) {
            writeJsonResponse(
                output,
                415,
                JSONObject().put("error", "Unsupported media type; application/json expected")
            )
            return null
        }

        val transferEncoding = headers["transfer-encoding"]?.lowercase(Locale.US).orEmpty()
        val isChunked = transferEncoding == "chunked"
        val rawContentLength = headers["content-length"]?.trim()
        val declaredLen = if (rawContentLength != null) {
            if (!CONTENT_LENGTH_REGEX.matches(rawContentLength)) {
                writeJsonResponse(output, 400, JSONObject().put("error", "Invalid Content-Length"))
                return null
            }
            rawContentLength.toLongOrNull()
        } else {
            null
        }

        if (!isChunked) {
            if (rawContentLength != null && (declaredLen == null || declaredLen < 0L)) {
                writeJsonResponse(output, 400, JSONObject().put("error", "Invalid Content-Length"))
                return null
            }
            if (declaredLen != null && declaredLen > config.maxBodyBytes) {
                writeJsonResponse(output, 413, JSONObject().put("error", "Payload too large"))
                return null
            }
        }

        val currentBodies = activeJsonBodies.incrementAndGet()
        var reservedBytes = 0L
        try {
            if (currentBodies > config.maxConcurrentBodies) {
                writeJsonResponse(
                    output,
                    503,
                    JSONObject().put("error", "Relay busy; try again shortly"),
                    mapOf("Retry-After" to "5")
                )
                return null
            }
            if (declaredLen != null && declaredLen > 0L) {
                val nextInflight = activeInflightBytes.addAndGet(declaredLen)
                reservedBytes = declaredLen
                if (nextInflight > config.maxInflightBodyBytes) {
                    writeJsonResponse(
                        output,
                        503,
                        JSONObject().put("error", "Relay busy; try again shortly"),
                        mapOf("Retry-After" to "5")
                    )
                    return null
                }
            }

            val bodyDeadlineNanos = System.nanoTime() + config.requestTimeoutMs.toLong() * 1_000_000L
            updateSocketTimeoutForDeadline(socket, bodyDeadlineNanos)
            val bodyBytes = if (isChunked) {
                readChunkedBody(socket, input, output, bodyDeadlineNanos) ?: return null
            } else {
                val len = (declaredLen ?: 0L).toInt()
                val buf = ByteArray(len)
                readFully(input, buf, 0, len, socket, bodyDeadlineNanos)
                buf
            }

            val bodyText = try {
                String(bodyBytes, Charsets.UTF_8).trim()
            } finally {
                Arrays.fill(bodyBytes, 0.toByte())
            }
            if (!bodyText.startsWith("{")) {
                writeJsonResponse(output, 400, JSONObject().put("error", "JSON object expected"))
                return null
            }
            return try {
                JSONObject(bodyText)
            } catch (_: Throwable) {
                writeJsonResponse(output, 400, JSONObject().put("error", "Malformed JSON payload"))
                null
            }
        } finally {
            if (reservedBytes > 0L) {
                activeInflightBytes.addAndGet(-reservedBytes)
            }
            activeJsonBodies.decrementAndGet()
        }
    }

    private fun readChunkedBody(
        socket: Socket,
        input: BufferedInputStream,
        output: OutputStream,
        deadlineNanos: Long
    ): ByteArray? {
        val out = ByteArrayOutputStream()
        var total = 0L
        var trackedInflight = 0L
        try {
            while (true) {
                val sizeLine = readAsciiLine(input, 64, socket, deadlineNanos)
                    ?: throw EOFException("Unexpected EOF in chunk header")
                if (sizeLine.tooLarge) {
                    writeJsonResponse(output, 400, JSONObject().put("error", "Malformed chunked body"))
                    return null
                }
                val sizeHex = sizeLine.text.substringBefore(';').trim()
                if (!CHUNK_HEX_REGEX.matches(sizeHex)) {
                    writeJsonResponse(output, 400, JSONObject().put("error", "Malformed chunked body"))
                    return null
                }
                val chunkSizeLong = sizeHex.toLongOrNull(16)
                if (chunkSizeLong == null || chunkSizeLong < 0L || chunkSizeLong > config.maxBodyBytes) {
                    val status = if (chunkSizeLong != null && chunkSizeLong > config.maxBodyBytes) 413 else 400
                    writeJsonResponse(
                        output,
                        status,
                        JSONObject().put("error", if (status == 413) "Payload too large" else "Malformed chunked body")
                    )
                    return null
                }
                val chunkSize = chunkSizeLong.toInt()
                if (chunkSize == 0) {
                    val endLine = readAsciiLine(input, 8, socket, deadlineNanos)
                    if (endLine == null || endLine.tooLarge || endLine.text.isNotEmpty()) {
                        writeJsonResponse(output, 400, JSONObject().put("error", "Malformed chunked terminator"))
                        return null
                    }
                    break
                }
                if (total + chunkSize > config.maxBodyBytes) {
                    writeJsonResponse(output, 413, JSONObject().put("error", "Payload too large"))
                    return null
                }
                val newInflight = activeInflightBytes.addAndGet(chunkSize.toLong())
                trackedInflight += chunkSize
                if (newInflight > config.maxInflightBodyBytes) {
                    writeJsonResponse(
                        output,
                        503,
                        JSONObject().put("error", "Relay busy; try again shortly"),
                        mapOf("Retry-After" to "5")
                    )
                    return null
                }
                val buf = ByteArray(chunkSize)
                readFully(input, buf, 0, chunkSize, socket, deadlineNanos)
                out.write(buf)
                Arrays.fill(buf, 0.toByte())
                total += chunkSize
                val crlf = readAsciiLine(input, 8, socket, deadlineNanos)
                if (crlf == null || crlf.tooLarge || crlf.text.isNotEmpty()) {
                    writeJsonResponse(output, 400, JSONObject().put("error", "Malformed chunked delimiter"))
                    return null
                }
            }
            return out.toByteArray()
        } finally {
            if (trackedInflight > 0L) {
                activeInflightBytes.addAndGet(-trackedInflight)
            }
        }
    }

    private fun mailboxToken(headers: Map<String, String>): String =
        headers["x-mailbox-token"]?.trim().orEmpty()

    private fun replyAuthFailure(output: OutputStream, failure: AuthResult, keepAlive: Boolean = false) {
        when (failure) {
            is AuthResult.Capacity -> {
                writeJsonResponse(output, 503, JSONObject().put("error", "Relay at capacity"), keepAlive = keepAlive)
            }
            is AuthResult.RateLimited -> {
                writeJsonResponse(
                    output,
                    429,
                    JSONObject().put("error", "Too many authentication failures, try again shortly"),
                    mapOf("Retry-After" to "60"),
                    keepAlive = keepAlive
                )
            }
            else -> {
                writeJsonResponse(output, 401, JSONObject().put("error", "Unauthorized"), keepAlive = keepAlive)
            }
        }
    }

    private fun writeJsonResponse(
        output: OutputStream,
        statusCode: Int,
        payload: JSONObject,
        extraHeaders: Map<String, String> = emptyMap(),
        keepAlive: Boolean = false
    ) {
        val bodyBytes = payload.toString().toByteArray(Charsets.UTF_8)
        val headerText = buildString {
            append("HTTP/1.1 ").append(statusCode).append(' ').append(reasonPhrase(statusCode)).append("\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Content-Length: ").append(bodyBytes.size).append("\r\n")
            if (keepAlive) {
                append("Connection: keep-alive\r\n")
                append("Keep-Alive: timeout=").append((config.keepAliveTimeoutMs / 1000).coerceAtLeast(1))
                append(", max=").append(config.maxKeepAliveRequests).append("\r\n")
            } else {
                append("Connection: close\r\n")
            }
            append("Cache-Control: no-store, no-cache, must-revalidate, private\r\n")
            append("Pragma: no-cache\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("X-Frame-Options: DENY\r\n")
            append("Referrer-Policy: no-referrer\r\n")
            for ((k, v) in extraHeaders) {
                append(k).append(": ").append(v).append("\r\n")
            }
            append("\r\n")
        }
        output.write(headerText.toByteArray(Charsets.ISO_8859_1))
        output.write(bodyBytes)
        output.flush()
    }

    private fun writeStaticResponse(
        output: OutputStream,
        statusCode: Int,
        contentType: String,
        bodyBytes: ByteArray,
        headOnly: Boolean = false,
        keepAlive: Boolean = false
    ) {
        val headerText = buildString {
            append("HTTP/1.1 ").append(statusCode).append(' ').append(reasonPhrase(statusCode)).append("\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(bodyBytes.size).append("\r\n")
            if (keepAlive) {
                append("Connection: keep-alive\r\n")
                append("Keep-Alive: timeout=").append((config.keepAliveTimeoutMs / 1000).coerceAtLeast(1))
                append(", max=").append(config.maxKeepAliveRequests).append("\r\n")
            } else {
                append("Connection: close\r\n")
            }
            append("Cache-Control: no-store, no-cache, must-revalidate, private\r\n")
            append("Pragma: no-cache\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("X-Frame-Options: DENY\r\n")
            append("Referrer-Policy: no-referrer\r\n")
            append("Content-Security-Policy: ").append(WEB_UI_CSP).append("\r\n")
            append("\r\n")
        }
        output.write(headerText.toByteArray(Charsets.ISO_8859_1))
        if (!headOnly) {
            output.write(bodyBytes)
        }
        output.flush()
    }

    // ---------------------------------------------------------------------------------------
    // RFC 6455 WebSocket Hub (/api/v2/live)
    // ---------------------------------------------------------------------------------------

    private fun handleWebSocketUpgrade(
        socket: Socket,
        input: BufferedInputStream,
        output: OutputStream,
        headers: Map<String, String>
    ) {
        val origin = headers["origin"]?.trim()
        if (!origin.isNullOrEmpty()) {
            val originParsed = parseOriginSchemeAndHost(origin)
            if (originParsed == null) {
                writeJsonResponse(output, 400, JSONObject().put("error", "Invalid Origin"))
                runCatching { socket.close() }
                return
            }
            val (originScheme, originHost) = originParsed
            val reqHost = normalizeHostHeader(headers["host"], originScheme)
            if (reqHost == null || originHost != reqHost) {
                writeJsonResponse(output, 403, JSONObject().put("error", "Forbidden Origin"))
                runCatching { socket.close() }
                return
            }
        }

        val wsVersion = headers["sec-websocket-version"]?.trim()
        if (wsVersion != "13") {
            writeJsonResponse(
                output,
                426,
                JSONObject().put("error", "Unsupported WebSocket version"),
                mapOf("Sec-WebSocket-Version" to "13")
            )
            runCatching { socket.close() }
            return
        }

        val wsKey = headers["sec-websocket-key"]?.trim()
        if (!isValidWebSocketKey(wsKey)) {
            writeJsonResponse(output, 400, JSONObject().put("error", "Invalid Sec-WebSocket-Key"))
            runCatching { socket.close() }
            return
        }
        val validWsKey = wsKey!!

        val nextCount = activeWsCount.incrementAndGet()
        if (nextCount > config.maxWsClients) {
            activeWsCount.decrementAndGet()
            writeJsonResponse(output, 503, JSONObject().put("error", "Relay at capacity"))
            runCatching { socket.close() }
            return
        }

        var session: WsClientSession? = null
        try {
            val acceptKey = computeWebSocketAccept(validWsKey)
            val upgradeResponse = buildString {
                append("HTTP/1.1 101 Switching Protocols\r\n")
                append("Upgrade: websocket\r\n")
                append("Connection: Upgrade\r\n")
                append("Sec-WebSocket-Accept: ").append(acceptKey).append("\r\n")
                append("\r\n")
            }
            output.write(upgradeResponse.toByteArray(Charsets.ISO_8859_1))
            output.flush()

            socket.soTimeout = 0
            val wsSession = WsClientSession(
                socket = socket,
                output = output,
                nowMs = clock(),
                maxBackpressureBytes = config.wsBackpressureBytes,
                writerThreadName = "ghost-relay-ws-writer-${wsWriterCounter.getAndIncrement()}"
            )
            session = wsSession
            wsClients.add(wsSession)
            wsSession.startWriter()

            wsSession.authTimeoutFuture = scheduler?.schedule(
                {
                    if (wsSession.subs.isEmpty() && !wsSession.isClosed()) {
                        wsSession.closeGracefully(4008, "Subscription timeout")
                    }
                },
                config.wsAuthTimeoutMs,
                TimeUnit.MILLISECONDS
            )

            runWebSocketFrameLoop(wsSession, input)
        } catch (_: Throwable) {
            // Peer closed or protocol error
        } finally {
            if (session != null) {
                cleanupWsSession(session)
            } else {
                activeWsCount.decrementAndGet()
                runCatching { socket.close() }
            }
        }
    }

    private fun runWebSocketFrameLoop(session: WsClientSession, input: BufferedInputStream) {
        var fragmentedOpcode = -1
        var fragmentCount = 0
        var fragmentBuffer: ByteArrayOutputStream? = null

        while (running.get() && !session.isClosed()) {
            val b0 = input.read()
            if (b0 == -1) break
            val b1 = input.read()
            if (b1 == -1) break

            val frameNowMs = clock()
            if ((frameNowMs - session.msgWinStartMs) >= 60_000L) {
                session.msgWinStartMs = frameNowMs
                session.msgWinCount = 0
            }
            session.msgWinCount++
            if (session.msgWinCount > config.wsMaxMsgsPerMin * 2) {
                session.closeGracefully(1008, "Rate limit exceeded")
                return
            }

            val fin = (b0 and 0x80) != 0
            val rsv = b0 and 0x70
            val opcode = b0 and 0x0F
            val masked = (b1 and 0x80) != 0
            val len7 = b1 and 0x7F

            // RFC 6455: RSV bits must be 0 and all client->server frames MUST be masked
            if (rsv != 0 || !masked) {
                session.closeGracefully(1002, "Protocol error")
                return
            }

            val payloadLen: Long = when (len7) {
                126 -> {
                    val b2 = input.read()
                    val b3 = input.read()
                    if (b2 == -1 || b3 == -1) return
                    (((b2 and 0xFF) shl 8) or (b3 and 0xFF)).toLong()
                }
                127 -> {
                    val lenBytes = ByteArray(8)
                    readFully(input, lenBytes, 0, 8)
                    var v = 0L
                    for (i in 0 until 8) {
                        v = (v shl 8) or (lenBytes[i].toLong() and 0xFFL)
                    }
                    if (v < 0L) {
                        session.closeGracefully(1002, "Invalid payload length")
                        return
                    }
                    v
                }
                else -> len7.toLong()
            }

            val isControl = opcode >= 0x8
            if (isControl && (!fin || payloadLen > 125L)) {
                session.closeGracefully(1002, "Invalid control frame")
                return
            }
            val effectiveMaxPayload = maxAllowedClientWsFrameBytes(session)
            if (payloadLen > effectiveMaxPayload) {
                session.closeGracefully(1009, "Message too big")
                return
            }

            val maskKey = ByteArray(4)
            readFully(input, maskKey, 0, 4)

            val payload = ByteArray(payloadLen.toInt())
            try {
                readFully(input, payload, 0, payload.size)
                for (i in payload.indices) {
                    payload[i] = (payload[i].toInt() xor maskKey[i and 3].toInt()).toByte()
                }

                when (opcode) {
                    OP_CLOSE -> {
                        session.closeGracefully(1000, "Normal closure")
                        return
                    }
                    OP_PING -> {
                        session.isAlive = true
                        session.sendFrame(OP_PONG, payload)
                    }
                    OP_PONG -> {
                        session.isAlive = true
                    }
                    OP_BINARY -> {
                        session.closeGracefully(1003, "Binary frames unsupported")
                        return
                    }
                    OP_TEXT -> {
                        if (fragmentedOpcode != -1) {
                            session.closeGracefully(1002, "Unexpected frame during fragmentation")
                            return
                        }
                        if (fin) {
                            handleWsTextMessage(session, String(payload, Charsets.UTF_8))
                        } else {
                            fragmentedOpcode = opcode
                            fragmentCount = 1
                            fragmentBuffer = ByteArrayOutputStream(payload.size.coerceAtLeast(256)).apply {
                                write(payload)
                            }
                        }
                    }
                    OP_CONTINUATION -> {
                        val activeBuf = fragmentBuffer
                        if (fragmentedOpcode == -1 || activeBuf == null) {
                            session.closeGracefully(1002, "Unexpected continuation frame")
                            return
                        }
                        if (++fragmentCount > 32) {
                            session.closeGracefully(1009, "Too many fragments")
                            return
                        }
                        if (activeBuf.size().toLong() + payload.size > effectiveMaxPayload) {
                            fragmentBuffer = null
                            session.closeGracefully(1009, "Message too big")
                            return
                        }
                        activeBuf.write(payload)
                        if (fin) {
                            val completedOpcode = fragmentedOpcode
                            val completedBytes = activeBuf.toByteArray()
                            fragmentedOpcode = -1
                            fragmentBuffer = null
                            try {
                                if (completedOpcode == OP_TEXT) {
                                    handleWsTextMessage(session, String(completedBytes, Charsets.UTF_8))
                                }
                            } finally {
                                Arrays.fill(completedBytes, 0.toByte())
                            }
                        }
                    }
                    else -> {
                        session.closeGracefully(1002, "Unsupported opcode")
                        return
                    }
                }
            } finally {
                Arrays.fill(payload, 0.toByte())
                Arrays.fill(maskKey, 0.toByte())
            }
        }
    }

    private fun maxAllowedClientWsFrameBytes(session: WsClientSession): Long {
        val preAuthCap = minOf(config.wsMaxPayloadBytes.toLong(), MAX_PRE_AUTH_WS_FRAME_BYTES)
        val authedCap = minOf(config.wsMaxPayloadBytes.toLong(), MAX_CLIENT_WS_FRAME_BYTES)
        return if (session.subs.isEmpty()) preAuthCap else authedCap
    }

    private fun handleWsTextMessage(session: WsClientSession, text: String) {
        val nowMs = clock()
        if ((nowMs - session.msgWinStartMs) >= 60_000L) {
            session.msgWinStartMs = nowMs
            session.msgWinCount = 0
        }
        session.msgWinCount++
        if (session.msgWinCount > config.wsMaxMsgsPerMin) {
            if (session.msgWinCount > config.wsMaxMsgsPerMin * 2) {
                session.closeGracefully(1008, "Rate limit exceeded")
                return
            }
            session.sendJson(
                JSONObject()
                    .put("type", "RATE_LIMITED")
                    .put("error", "WebSocket rate limit exceeded")
            )
            return
        }

        val json = try {
            JSONObject(text)
        } catch (_: Throwable) {
            return
        }
        val type = json.optStringOrNull("type") ?: return

        when (type) {
            "SUBSCRIBE", "AUTH" -> {
                val dropId = store.normId(json.optStringOrNull("dropId"))
                if (dropId == null) {
                    session.sendJson(JSONObject().put("type", "ERROR").put("error", "Invalid dropId"))
                    return
                }
                if (!session.subs.contains(dropId) && session.subs.size >= config.maxSubsPerSocket) {
                    session.sendJson(
                        JSONObject()
                            .put("type", "ERROR")
                            .put("dropId", dropId)
                            .put("error", "Too many subscriptions")
                    )
                    return
                }
                val existingSubs = activeSubscriptions[dropId]
                if (existingSubs != null &&
                    !existingSubs.contains(session) &&
                    existingSubs.size >= config.maxSubscribersPerDrop
                ) {
                    session.sendJson(
                        JSONObject()
                            .put("type", "ERROR")
                            .put("dropId", dropId)
                            .put("error", "Too many subscribers for mailbox")
                    )
                    return
                }

                val token = json.optStringOrNull("readToken") ?: json.optStringOrNull("token")
                when (val auth = store.authenticate(dropId, token, nowMs)) {
                    is AuthResult.Success -> {
                        val newlySubscribed = session.subs.add(dropId)
                        if (newlySubscribed) {
                            activeSubscriptions
                                .computeIfAbsent(dropId) { ConcurrentHashMap.newKeySet() }
                                .add(session)
                        }
                        session.cancelAuthTimeout()
                        session.sendJson(
                            JSONObject()
                                .put("type", "SUBSCRIBED")
                                .put("dropId", dropId)
                        )
                        if (newlySubscribed) {
                            val backlog = store.snapshotBacklog(dropId, nowMs)
                            for (msg in backlog) {
                                if (session.isClosed() || !session.subs.contains(dropId)) break
                                session.sendJson(
                                    JSONObject()
                                        .put("type", "MESSAGE")
                                        .put("dropId", dropId)
                                        .put("message", wireMessageToJson(msg))
                                )
                            }
                        }
                    }
                    is AuthResult.Capacity -> {
                        session.sendJson(
                            JSONObject()
                                .put("type", "ERROR")
                                .put("dropId", dropId)
                                .put("error", "Relay at capacity")
                        )
                    }
                    is AuthResult.RateLimited -> {
                        session.sendJson(
                            JSONObject()
                                .put("type", "RATE_LIMITED")
                                .put("dropId", dropId)
                                .put("error", "Too many auth failures")
                        )
                    }
                    is AuthResult.Unauthorized -> {
                        session.sendJson(
                            JSONObject()
                                .put("type", "AUTH_FAILED")
                                .put("dropId", dropId)
                                .put("error", "Unauthorized")
                        )
                    }
                }
            }

            "ACK" -> {
                val dropId = store.normId(json.optStringOrNull("dropId"))
                if (dropId == null || !session.subs.contains(dropId)) {
                    session.sendJson(
                        JSONObject()
                            .put("type", "AUTH_FAILED")
                            .put("dropId", dropId ?: JSONObject.NULL)
                            .put("error", "Unauthorized")
                    )
                    return
                }
                val rawIds = json.optJSONArray("messageIds")?.let { jsonArrayToList(it) }
                val ids = store.parseMessageIds(rawIds)
                if (ids == null) {
                    session.sendJson(
                        JSONObject()
                            .put("type", "ERROR")
                            .put("dropId", dropId)
                            .put("error", "messageIds must be an array of strings")
                    )
                    return
                }
                val removed = store.ackMessagesAuthorized(dropId, ids, nowMs)
                session.sendJson(
                    JSONObject()
                        .put("type", "ACKED")
                        .put("dropId", dropId)
                        .put("removed", removed)
                )
            }

            "UNSUBSCRIBE" -> {
                val dropId = store.normId(json.optStringOrNull("dropId"))
                if (dropId != null && session.subs.remove(dropId)) {
                    removeSubscription(dropId, session)
                }
            }

            "PING" -> {
                session.sendJson(
                    JSONObject()
                        .put("type", "PONG")
                        .put("timestamp", nowMs)
                )
            }
        }
    }

    private fun pushLive(dropId: String, message: WireMessage) {
        val subscribers = activeSubscriptions[dropId] ?: return
        if (subscribers.isEmpty()) return
        val payloadBytes = JSONObject()
            .put("type", "MESSAGE")
            .put("dropId", dropId)
            .put("message", wireMessageToJson(message))
            .toString()
            .toByteArray(Charsets.UTF_8)
        for (client in subscribers) {
            if (!client.isClosed()) {
                client.sendFrame(OP_TEXT, payloadBytes)
            }
        }
    }

    private fun runWsHeartbeat() {
        for (client in wsClients) {
            if (!client.isAlive) {
                client.forceClose()
                continue
            }
            client.isAlive = false
            if (!client.sendFrame(OP_PING, ByteArray(0))) {
                client.forceClose()
            }
        }
    }

    private fun cleanupWsSession(session: WsClientSession) {
        session.cancelAuthTimeout()
        for (dropId in session.subs.toList()) {
            removeSubscription(dropId, session)
        }
        session.subs.clear()
        if (wsClients.remove(session)) {
            activeWsCount.decrementAndGet()
        }
        session.drainAndForceClose(150L)
    }

    private fun removeSubscription(dropId: String, session: WsClientSession) {
        val set = activeSubscriptions[dropId] ?: return
        set.remove(session)
        if (set.isEmpty()) {
            activeSubscriptions.remove(dropId, set)
        }
    }

    private class WsClientSession(
        private val socket: Socket,
        private val output: OutputStream,
        nowMs: Long,
        private val maxBackpressureBytes: Long,
        private val writerThreadName: String
    ) {
        private val queueLock = Object()
        private val outboundQueue = ArrayDeque<ByteArray>()
        private var queuedBytes: Long = 0L
        private var closeAfterDrain: Boolean = false
        private var writerFinished: Boolean = false
        private val closed = AtomicBoolean(false)
        val subs: MutableSet<String> = ConcurrentHashMap.newKeySet()

        @Volatile var isAlive: Boolean = true
        var msgWinStartMs: Long = nowMs
        var msgWinCount: Int = 0
        @Volatile var authTimeoutFuture: ScheduledFuture<*>? = null

        fun startWriter() {
            val writer = Thread({ runWriterLoop() }, writerThreadName).apply {
                isDaemon = true
            }
            writer.start()
        }

        private fun runWriterLoop() {
            try {
                while (true) {
                    var frame: ByteArray? = null
                    var shouldCloseAfter = false
                    synchronized(queueLock) {
                        while (outboundQueue.isEmpty() && !closed.get() && !closeAfterDrain) {
                            queueLock.wait(1000L)
                        }
                        if (outboundQueue.isNotEmpty()) {
                            frame = outboundQueue.removeFirst()
                            queuedBytes = (queuedBytes - frame!!.size).coerceAtLeast(0L)
                            if (outboundQueue.isEmpty()) queueLock.notifyAll()
                        } else if (closed.get() || closeAfterDrain) {
                            shouldCloseAfter = true
                        }
                    }
                    if (shouldCloseAfter) break
                    val bytes = frame ?: continue
                    try {
                        output.write(bytes)
                        output.flush()
                    } catch (_: IOException) {
                        break
                    }
                }
            } catch (_: InterruptedException) {
                // Exiting writer loop
            } finally {
                synchronized(queueLock) {
                    writerFinished = true
                    queueLock.notifyAll()
                }
                forceClose()
            }
        }

        fun isClosed(): Boolean = closed.get() || socket.isClosed

        fun cancelAuthTimeout() {
            authTimeoutFuture?.cancel(false)
            authTimeoutFuture = null
        }

        fun sendJson(obj: JSONObject): Boolean =
            sendFrame(OP_TEXT, obj.toString().toByteArray(Charsets.UTF_8))

        fun sendFrame(opcode: Int, payload: ByteArray): Boolean {
            if (closed.get()) return false
            val frameBytes = encodeFrame(opcode, payload)
            var overflow = false
            synchronized(queueLock) {
                if (closed.get() || closeAfterDrain) return false
                if (queuedBytes + frameBytes.size > maxBackpressureBytes.toLong()) {
                    overflow = true
                } else {
                    outboundQueue.addLast(frameBytes)
                    queuedBytes += frameBytes.size
                    queueLock.notify()
                }
            }
            if (overflow) {
                forceClose()
                return false
            }
            return true
        }

        private fun encodeFrame(opcode: Int, payload: ByteArray): ByteArray {
            val len = payload.size
            val header = when {
                len <= 125 -> byteArrayOf(
                    (0x80 or (opcode and 0x0F)).toByte(),
                    len.toByte()
                )
                len <= 65_535 -> byteArrayOf(
                    (0x80 or (opcode and 0x0F)).toByte(),
                    126.toByte(),
                    ((len ushr 8) and 0xFF).toByte(),
                    (len and 0xFF).toByte()
                )
                else -> {
                    val longLen = len.toLong()
                    byteArrayOf(
                        (0x80 or (opcode and 0x0F)).toByte(),
                        127.toByte(),
                        ((longLen ushr 56) and 0xFF).toByte(),
                        ((longLen ushr 48) and 0xFF).toByte(),
                        ((longLen ushr 40) and 0xFF).toByte(),
                        ((longLen ushr 32) and 0xFF).toByte(),
                        ((longLen ushr 24) and 0xFF).toByte(),
                        ((longLen ushr 16) and 0xFF).toByte(),
                        ((longLen ushr 8) and 0xFF).toByte(),
                        (longLen and 0xFF).toByte()
                    )
                }
            }
            if (payload.isEmpty()) return header
            val combined = ByteArray(header.size + payload.size)
            System.arraycopy(header, 0, combined, 0, header.size)
            System.arraycopy(payload, 0, combined, header.size, payload.size)
            return combined
        }

        fun closeGracefully(code: Int, reason: String) {
            if (closed.get()) return
            val reasonBytes = reason.toByteArray(Charsets.UTF_8)
            val clippedLen = reasonBytes.size.coerceAtMost(123)
            val payload = ByteArray(2 + clippedLen)
            payload[0] = ((code ushr 8) and 0xFF).toByte()
            payload[1] = (code and 0xFF).toByte()
            if (clippedLen > 0) {
                System.arraycopy(reasonBytes, 0, payload, 2, clippedLen)
            }
            val closeFrame = encodeFrame(OP_CLOSE, payload)
            synchronized(queueLock) {
                if (closed.get() || closeAfterDrain) return
                closeAfterDrain = true
                if (queuedBytes + closeFrame.size <= maxBackpressureBytes.toLong()) {
                    outboundQueue.addLast(closeFrame)
                    queuedBytes += closeFrame.size
                }
                queueLock.notify()
            }
        }

        fun drainAndForceClose(maxWaitMs: Long) {
            val deadline = System.nanoTime() + maxWaitMs * 1_000_000L
            synchronized(queueLock) {
                while (!closed.get() && closeAfterDrain && !writerFinished) {
                    val remMs = (deadline - System.nanoTime()) / 1_000_000L
                    if (remMs <= 0L) break
                    runCatching { queueLock.wait(remMs) }
                }
            }
            forceClose()
        }

        fun forceClose() {
            if (closed.compareAndSet(false, true)) {
                cancelAuthTimeout()
                synchronized(queueLock) {
                    outboundQueue.clear()
                    queuedBytes = 0L
                    closeAfterDrain = true
                    queueLock.notifyAll()
                }
                runCatching { socket.close() }
            }
        }
    }

    companion object {
        private val wsWriterCounter = java.util.concurrent.atomic.AtomicInteger(1)
        private const val SOCKET_BACKLOG = 64
        private const val WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
        private const val MAX_PRE_AUTH_WS_FRAME_BYTES = 8L * 1024L
        private const val MAX_CLIENT_WS_FRAME_BYTES = 256L * 1024L
        private val HEADER_NAME_REGEX = Regex("^[!#$%&'*+\\-.^_`|~0-9a-zA-Z]+$")
        private val CONTENT_LENGTH_REGEX = Regex("^[0-9]{1,15}$")
        private val CHUNK_HEX_REGEX = Regex("^[0-9a-fA-F]{1,8}$")

        private const val OP_CONTINUATION = 0x0
        private const val OP_TEXT = 0x1
        private const val OP_BINARY = 0x2
        private const val OP_CLOSE = 0x8
        private const val OP_PING = 0x9
        private const val OP_PONG = 0xA

        private const val WEB_UI_CSP =
            "default-src 'none'; script-src 'self'; style-src 'self'; style-src-attr 'unsafe-inline'; " +
                "img-src 'self' data: blob:; media-src 'self' blob:; connect-src 'self' http: https: ws: wss:; " +
                "frame-ancestors 'none'; object-src 'none'; base-uri 'none'; form-action 'none';"

        private val WEB_UI_ROUTES: Map<String, Pair<String, String>> = mapOf(
            "/" to ("index.html" to "text/html; charset=utf-8"),
            "/index.html" to ("index.html" to "text/html; charset=utf-8"),
            "/app.css" to ("app.css" to "text/css; charset=utf-8"),
            "/app.js" to ("app.js" to "application/javascript; charset=utf-8"),
            "/ghostkey-core.mjs" to ("ghostkey-core.mjs" to "application/javascript; charset=utf-8"),
            "/ghostkey-ui.mjs" to ("ghostkey-ui.mjs" to "application/javascript; charset=utf-8"),
            "/ghostkey-i18n.mjs" to ("ghostkey-i18n.mjs" to "application/javascript; charset=utf-8"),
            "/openpgp.min.js" to ("openpgp.min.js" to "application/javascript; charset=utf-8")
        )

        private fun headerHasToken(headerValue: String?, token: String): Boolean {
            if (headerValue.isNullOrBlank()) return false
            return headerValue.split(',').any { it.trim().equals(token, ignoreCase = true) }
        }

        private fun isValidWebSocketKey(wsKey: String?): Boolean {
            if (wsKey.isNullOrBlank() || wsKey.length > 64) return false
            val decoded = runCatching { Base64.getDecoder().decode(wsKey) }.getOrNull() ?: return false
            return decoded.size == 16
        }

        private fun computeWebSocketAccept(key: String): String {
            val sha1 = MessageDigest.getInstance("SHA-1")
                .digest((key + WS_GUID).toByteArray(Charsets.ISO_8859_1))
            return Base64.getEncoder().encodeToString(sha1)
        }

        private fun parseOriginSchemeAndHost(origin: String): Pair<String, String>? = runCatching {
            val uri = URI(origin)
            val scheme = uri.scheme?.lowercase(Locale.US)
            if (scheme != "http" && scheme != "https") return null
            if (!uri.rawUserInfo.isNullOrEmpty() || !uri.rawQuery.isNullOrEmpty() || !uri.rawFragment.isNullOrEmpty()) {
                return null
            }
            val path = uri.rawPath.orEmpty()
            if (path.isNotEmpty() && path != "/") return null
            val host = uri.host?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() } ?: return null
            val isDefaultPort = (scheme == "http" && uri.port == 80) || (scheme == "https" && uri.port == 443)
            val formatted = if (uri.port != -1 && !isDefaultPort) "$host:${uri.port}" else host
            scheme to formatted
        }.getOrNull()

        private fun normalizeHostHeader(rawHost: String?, scheme: String): String? {
            val clean = rawHost?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() } ?: return null
            val parsed = runCatching { URI("$scheme://$clean") }.getOrNull() ?: return null
            if (!parsed.rawUserInfo.isNullOrEmpty()) return null
            val host = parsed.host?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() } ?: return null
            val isDefaultPort = (scheme == "http" && parsed.port == 80) || (scheme == "https" && parsed.port == 443)
            return if (parsed.port != -1 && !isDefaultPort) "$host:${parsed.port}" else host
        }

        private fun updateSocketTimeoutForDeadline(socket: Socket, deadlineNanos: Long) {
            val remainingNs = deadlineNanos - System.nanoTime()
            if (remainingNs <= 0L) {
                throw SocketTimeoutException("Request deadline exceeded")
            }
            val remainingMs = ((remainingNs + 999_999L) / 1_000_000L).coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
            socket.soTimeout = remainingMs
        }

        private fun readFully(
            input: InputStream,
            dest: ByteArray,
            offset: Int,
            length: Int,
            socket: Socket? = null,
            deadlineNanos: Long = 0L
        ) {
            var read = 0
            while (read < length) {
                if (socket != null && deadlineNanos > 0L) {
                    updateSocketTimeoutForDeadline(socket, deadlineNanos)
                }
                val n = input.read(dest, offset + read, length - read)
                if (n < 0) throw EOFException("Unexpected EOF while reading payload")
                read += n
            }
        }

        private fun wireMessageToJson(m: WireMessage): JSONObject = JSONObject()
            .put("id", m.id)
            .put("ciphertext", m.ciphertext)
            .put("createdAt", m.createdAt)
            .put("ttl", m.ttl)

        private fun JSONObject.optStringOrNull(key: String): String? {
            if (!has(key) || isNull(key)) return null
            val value = opt(key)
            return value as? String
        }

        private fun JSONObject.optFiniteDoubleOrNull(key: String): Double? {
            if (!has(key) || isNull(key)) return null
            val value = opt(key)
            return when (value) {
                is Number -> value.toDouble().takeIf { it.isFinite() }
                else -> null
            }
        }

        private fun jsonArrayToList(arr: JSONArray): List<Any?> {
            val list = ArrayList<Any?>(arr.length())
            for (i in 0 until arr.length()) {
                list.add(if (arr.isNull(i)) null else arr.opt(i))
            }
            return list
        }

        private fun reasonPhrase(code: Int): String = when (code) {
            200 -> "OK"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            403 -> "Forbidden"
            404 -> "Not Found"
            405 -> "Method Not Allowed"
            408 -> "Request Timeout"
            409 -> "Conflict"
            413 -> "Payload Too Large"
            415 -> "Unsupported Media Type"
            429 -> "Too Many Requests"
            431 -> "Request Header Fields Too Large"
            500 -> "Internal Server Error"
            503 -> "Service Unavailable"
            else -> "Status"
        }
    }
}
