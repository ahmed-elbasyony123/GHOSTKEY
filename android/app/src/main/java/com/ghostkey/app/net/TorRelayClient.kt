package com.ghostkey.app.net

import com.ghostkey.app.crypto.StandalonePgpEngine
import com.ghostkey.app.util.GhostKeyUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.Authenticator
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import java.net.SocketException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** What the UI shows about the relay connection. */
enum class RelayStatus {
    DISCONNECTED,
    ORBOT_NOT_RUNNING,
    BUILDING_CIRCUIT,
    CONNECTED,
    TIMED_OUT,
    AUTH_FAILED
}

/** Metadata reported by GET /api/v2/relay-info for Zero-Trust relay verification. */
data class RelayInfo(
    val protocol: Int,
    val ramOnly: Boolean,
    val webUiEnabled: Boolean,
    val buildSha256: String
)

/** Result of a non-mutating live handshake check (/api/v2/ping + /api/v2/relay-info). */
data class RelayProbeResult(
    val latencyMs: Long,
    val relayInfo: RelayInfo?
)

/** A message as stored on the relay: still encrypted, until the app decrypts it. */
data class EncryptedMessageRecord(
    val id: String,
    val dropId: String,
    val ciphertext: String,
    val createdAt: Long,
    val sourceRelayUrl: String? = null
)

class RelayHttpException(val code: Int) : IOException("Relay returned HTTP $code")

/**
 * Relay client for wire protocol v2.
 *
 * - Mailboxes are addressed by random drop IDs. Reading needs the secret read token, sent as
 *   the X-Mailbox-Token header (HTTP) or the readToken field of SUBSCRIBE (WebSocket).
 * - The relay keeps messages until they are ACKed, so delivery is at-least-once: callers must
 *   de-duplicate by message id and call [ack] only after the message has been processed.
 * - When the Tor proxy is on, every connection goes through Orbot's SOCKS5 port and host names
 *   are resolved by Tor; local DNS lookups are refused.
 */
class TorRelayClient(
    var serverBaseUrl: String = "http://127.0.0.1:8765",
    var useTorProxy: Boolean = false,
    var torSocksHost: String = "127.0.0.1",
    var torSocksPort: Int = OrbotPortWatcher.DEFAULT_SOCKS_PORT
) {
    companion object {
        const val MAX_CONTROL_RESPONSE_BYTES = 64 * 1024
        const val MAX_RENDEZVOUS_RESPONSE_BYTES = 256 * 1024
        const val MAX_INBOX_RESPONSE_BYTES = 40 * 1024 * 1024
        const val MAX_WS_TEXT_CHARS = 38 * 1024 * 1024

        private val socksAuthInstalled = AtomicBoolean(false)

        internal fun readBoundedResponseBody(body: okhttp3.ResponseBody?, maxBytes: Int): String {
            if (body == null) return ""
            val declaredLength = body.contentLength()
            if (declaredLength > maxBytes.toLong()) {
                throw IOException("Relay response exceeded maximum allowed size ($maxBytes bytes)")
            }
            val bytes = body.byteStream().use { stream ->
                GhostKeyUtils.readStreamLimited(stream, maxBytes)
            } ?: throw IOException("Relay response exceeded maximum allowed size ($maxBytes bytes)")
            return String(bytes, Charsets.UTF_8)
        }

        private fun ensureSocksAuthenticatorInstalled() {
            if (socksAuthInstalled.compareAndSet(false, true)) {
                Authenticator.setDefault(object : Authenticator() {
                    override fun getPasswordAuthentication(): PasswordAuthentication? {
                        if (requestingProtocol.equals("SOCKS5", ignoreCase = true) &&
                            (requestingHost == "127.0.0.1" || requestingSite?.isLoopbackAddress == true) &&
                            requestingPort > 0 &&
                            requestingPort == ArtiTorManager.currentSocksPort
                        ) {
                            val secret = ArtiTorManager.currentSocksSecret()
                            if (!secret.isNullOrEmpty()) {
                                return PasswordAuthentication("gk", secret.toCharArray())
                            }
                        }
                        return null
                    }
                })
            }
        }

        private fun isOnionUrl(url: String): Boolean {
            val host = url.toHttpUrlOrNull()?.host ?: return false
            return GhostDns.isOnionHost(host)
        }

        private fun isLoopbackUrl(url: String): Boolean = RelayImportParser.isLoopbackUrl(url)
    }

    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val clearnetDoHDns by lazy { ClearnetDoHDns() }

    @Volatile var backupServerBaseUrl: String = ""
    @Volatile var splitRoutingEnabled: Boolean = false
    @Volatile var activeRelayUrl: String = GhostKeyUtils.sanitizeRelayUrl(serverBaseUrl)
        private set
    @Volatile private var currentWsRelayUrl: String = activeRelayUrl

    private fun needsTorFor(url: String): Boolean {
        val clean = GhostKeyUtils.sanitizeRelayUrl(url)
        if (clean.isBlank()) return true
        if (isLoopbackUrl(clean)) return false
        return useTorProxy || isOnionUrl(clean)
    }

    private data class ClientState(
        val torActive: Boolean,
        val client: OkHttpClient
    )

    private val clientLock = Any()

    @Volatile
    private var clientState: ClientState = GhostKeyUtils.sanitizeRelayUrl(serverBaseUrl).let { clean ->
        val initialTor = clean.isBlank() || (!isLoopbackUrl(clean) && (useTorProxy || isOnionUrl(clean)))
        ClientState(initialTor, buildOkHttpClient(initialTor))
    }

    private fun swapClientIfNeeded(effectiveTor: Boolean, forceRebuild: Boolean = false) {
        val oldClient = synchronized(clientLock) {
            if (!forceRebuild && clientState.torActive == effectiveTor) {
                null
            } else {
                val prev = clientState.client
                clientState = ClientState(effectiveTor, buildOkHttpClient(effectiveTor))
                prev
            }
        }
        if (oldClient != null) {
            closeHttpClient(oldClient, shutdownExecutor = false)
        }
    }

    private var currentWebSocket: WebSocket? = null
    private val socketGeneration = AtomicInteger(0)
    private val subscriptionLock = Any()

    @Volatile private var isSubscribed = false
    val isLiveSubscribed: Boolean get() = isSubscribed
    @Volatile private var authFailed = false
    @Volatile private var socketOpen = false
    @Volatile private var subscriptionConfirmed = false
    @Volatile private var reconnectAttempt = 0
    @Volatile private var consecutiveRelayFailures = 0
    private var reconnectJob: Job? = null
    private var handshakeWatchdogJob: Job? = null
    private var probeWatchdogJob: Job? = null
    private var backupPollJob: Job? = null
    private var primaryRecoveryJob: Job? = null

    private var activeDropId: String? = null
    private var activeReadToken: String? = null
    private val activeSubscriptions = java.util.concurrent.ConcurrentHashMap<String, String>()
    private var messageListener: ((EncryptedMessageRecord) -> Unit)? = null
    private var statusListener: ((RelayStatus) -> Unit)? = null
    @Volatile var lastConnectionError: String? = null
        private set
    @Volatile var lastFailureCategory: String? = null
        private set

    // ---------------------------------------------------------------------------------------
    // Configuration
    // ---------------------------------------------------------------------------------------

    private fun buildOkHttpClient(
        torActive: Boolean,
        readTimeoutSec: Long = 60L,
        longLived: Boolean = true
    ): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(if (torActive) 35L else 15L, TimeUnit.SECONDS)
            .readTimeout(readTimeoutSec, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)

        if (longLived) {
            builder.pingInterval(20, TimeUnit.SECONDS)
                .connectionPool(ConnectionPool(6, 5, TimeUnit.MINUTES))
                .retryOnConnectionFailure(true)
        }

        if (torActive) {
            ensureSocksAuthenticatorInstalled()
            builder.proxy(Proxy(Proxy.Type.SOCKS, InetSocketAddress.createUnresolved(torSocksHost, torSocksPort)))
        }

        // Fail-closed remote DNS via Tor SOCKS5h when Tor is active; DoH (never OS DNS) otherwise.
        builder.dns(if (torActive) FailClosedTorDns() else clearnetDoHDns)
        return builder.build()
    }

    private fun closeHttpClient(client: OkHttpClient, shutdownExecutor: Boolean = false) {
        try {
            if (shutdownExecutor) {
                client.dispatcher.executorService.shutdown()
            }
            client.connectionPool.evictAll()
            client.cache?.close()
        } catch (_: Exception) {}
    }

    /**
     * Apply new network settings. If a live subscription exists it is restarted with the new
     * settings. Passing [useTor] = false is only honoured for non-.onion hosts.
     */
    fun updateConfig(
        url: String,
        useTor: Boolean,
        socksHost: String = torSocksHost,
        socksPort: Int = torSocksPort,
        backupUrl: String = backupServerBaseUrl,
        splitRouting: Boolean = splitRoutingEnabled
    ) {
        val cleanUrl = GhostKeyUtils.sanitizeRelayUrl(url)
        val cleanBackup = GhostKeyUtils.sanitizeRelayUrl(backupUrl)
        val configured = listOf(cleanUrl, cleanBackup).filter { it.isNotBlank() }
        val allLoopback = configured.isNotEmpty() && configured.all { isLoopbackUrl(it) }
        val effectiveTor = isOnionUrl(cleanUrl) || isOnionUrl(cleanBackup) || (useTor && !allLoopback)
        val snapshot = clientState
        if (
            cleanUrl == serverBaseUrl &&
            cleanBackup == backupServerBaseUrl &&
            splitRouting == splitRoutingEnabled &&
            effectiveTor == useTorProxy &&
            effectiveTor == snapshot.torActive &&
            socksHost == torSocksHost &&
            socksPort == torSocksPort
        ) {
            return
        }
        val primaryOrTorChanged = cleanUrl != serverBaseUrl ||
            cleanBackup != backupServerBaseUrl ||
            effectiveTor != useTorProxy ||
            effectiveTor != snapshot.torActive ||
            socksHost != torSocksHost ||
            socksPort != torSocksPort

        serverBaseUrl = cleanUrl
        backupServerBaseUrl = cleanBackup
        splitRoutingEnabled = splitRouting
        activeRelayUrl = cleanUrl.ifBlank { cleanBackup }
        useTorProxy = effectiveTor
        val socksChanged = socksHost != torSocksHost || socksPort != torSocksPort
        torSocksHost = socksHost
        torSocksPort = socksPort
        if (primaryOrTorChanged) {
            swapClientIfNeeded(effectiveTor, forceRebuild = socksChanged || effectiveTor != snapshot.torActive)

            if (isSubscribed) {
                authFailed = false
                reconnectAttempt = 0
                consecutiveRelayFailures = 0
                startWebSocketConnection()
            }
        }
    }

    private fun candidateRelayUrls(preferActive: Boolean = false): List<String> {
        val p = GhostKeyUtils.sanitizeRelayUrl(serverBaseUrl)
        val b = GhostKeyUtils.sanitizeRelayUrl(backupServerBaseUrl)
        val cur = GhostKeyUtils.sanitizeRelayUrl(activeRelayUrl)
        val list = ArrayList<String>(2)
        if (preferActive && cur.isNotBlank()) list.add(cur)
        if (p.isNotBlank() && p !in list) list.add(p)
        if (b.isNotBlank() && b !in list) list.add(b)
        return list
    }

    private fun clientFor(baseUrl: String): Pair<OkHttpClient, Boolean> {
        val needsTor = needsTorFor(baseUrl)
        val snapshot = clientState
        return if (needsTor == snapshot.torActive) {
            snapshot.client to false
        } else {
            buildOkHttpClient(torActive = needsTor, readTimeoutSec = 25L, longLived = false) to true
        }
    }

    private fun hasDistinctBackup(): Boolean {
        val p = GhostKeyUtils.sanitizeRelayUrl(serverBaseUrl)
        val b = GhostKeyUtils.sanitizeRelayUrl(backupServerBaseUrl)
        return p.isNotBlank() && b.isNotBlank() && p != b
    }

    private fun rotateActiveRelayOnFailure(failedUrl: String, forceImmediate: Boolean = false) {
        val p = GhostKeyUtils.sanitizeRelayUrl(serverBaseUrl)
        val b = GhostKeyUtils.sanitizeRelayUrl(backupServerBaseUrl)
        if (p.isNotBlank() && b.isNotBlank() && p != b) {
            if (!forceImmediate && failedUrl == p && ++consecutiveRelayFailures < 2) {
                return
            }
            consecutiveRelayFailures = 0
            val next = if (failedUrl == p) b else p
            activeRelayUrl = next
            NetworkDiagnostics.record(
                "Relay",
                if (next == b) "Failover: switching active relay to backup" else "Switching active relay to primary"
            )
        }
    }

    private fun emit(status: RelayStatus) {
        statusListener?.invoke(status)
    }

    // ---------------------------------------------------------------------------------------
    // HTTP API
    // ---------------------------------------------------------------------------------------

    /**
     * Live handshake check against a candidate [relayUrl] without mutating [serverBaseUrl] or
     * [activeRelayUrl]. Runs GET /api/v2/ping (measuring RTT) followed by GET /api/v2/relay-info
     * on the same client/circuit, automatically routing `.onion` endpoints through Tor SOCKS5.
     */
    suspend fun probeRelayEndpoint(relayUrl: String): Result<RelayProbeResult> =
        withContext(Dispatchers.IO) {
            val cleanUrl = GhostKeyUtils.sanitizeRelayUrl(relayUrl)
            if (cleanUrl.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Invalid or insecure relay URL"))
            }
            val needsTor = needsTorFor(cleanUrl)
            val snapshot = clientState
            val (client, shouldClose) = if (needsTor == snapshot.torActive) {
                snapshot.client.newBuilder().readTimeout(25L, TimeUnit.SECONDS).build() to false
            } else {
                buildOkHttpClient(torActive = needsTor, readTimeoutSec = 25L, longLived = false) to true
            }
            try {
                val started = System.currentTimeMillis()
                val pingReq = Request.Builder().url("$cleanUrl/api/v2/ping").get().build()
                val latencyMs = client.newCall(pingReq).execute().use { response ->
                    if (!response.isSuccessful) throw RelayHttpException(response.code)
                    (System.currentTimeMillis() - started).coerceAtLeast(1L)
                }
                val info = runCatching {
                    val infoReq = Request.Builder().url("$cleanUrl/api/v2/relay-info").get().build()
                    client.newCall(infoReq).execute().use { resp ->
                        if (!resp.isSuccessful) throw RelayHttpException(resp.code)
                        val json = JSONObject(readBoundedResponseBody(resp.body, MAX_CONTROL_RESPONSE_BYTES).ifBlank { "{}" })
                        RelayInfo(
                            protocol = json.optInt("protocol", 2),
                            ramOnly = json.optBoolean("ramOnly", false),
                            webUiEnabled = json.optBoolean("webUiEnabled", true),
                            buildSha256 = json.optString("buildSha256", "")
                        )
                    }
                }.getOrNull()
                Result.success(RelayProbeResult(latencyMs = latencyMs, relayInfo = info))
            } catch (e: Exception) {
                NetworkDiagnostics.record(
                    "Relay",
                    "Probe failed (${NetworkDiagnostics.classifyFailure(e)}): ${e.message ?: "error"}"
                )
                Result.failure(e)
            } finally {
                if (shouldClose) closeHttpClient(client, shutdownExecutor = true)
            }
        }

    /** GET /api/v2/ping: verifies relay reachability (routing via Tor SOCKS5 when enabled or .onion). */
    suspend fun pingRelay(rawUrl: String = serverBaseUrl): Result<Long> =
        withContext(Dispatchers.IO) {
            val cleanUrl = GhostKeyUtils.sanitizeRelayUrl(rawUrl)
            if (cleanUrl.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Relay URL is empty"))
            }
            val needsTor = needsTorFor(cleanUrl)
            val snapshot = clientState
            val (client, shouldClose) = if (needsTor == snapshot.torActive) {
                snapshot.client.newBuilder().readTimeout(25L, TimeUnit.SECONDS).build() to false
            } else {
                buildOkHttpClient(torActive = needsTor, readTimeoutSec = 25L, longLived = false) to true
            }
            try {
                val started = System.currentTimeMillis()
                val request = Request.Builder().url("$cleanUrl/api/v2/ping").get().build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw RelayHttpException(response.code)
                    Result.success((System.currentTimeMillis() - started).coerceAtLeast(1L))
                }
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                if (shouldClose) closeHttpClient(client, shutdownExecutor = true)
            }
        }

    /** POST /api/v2/rendezvous: creates an ephemeral E2EE pairing slot (default 5 min TTL). */
    suspend fun createRendezvous(slotId: String, sealedBlob: String, ttlSeconds: Int = 300): Result<Long> =
        withContext(Dispatchers.IO) {
            val cleanBase = GhostKeyUtils.sanitizeRelayUrl(serverBaseUrl)
            if (cleanBase.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Relay URL is not set in Settings"))
            }
            if (!StandalonePgpEngine.isValidHex32(slotId)) {
                return@withContext Result.failure(IllegalArgumentException("Invalid rendezvous slotId"))
            }
            val (client, ephemeral) = clientFor(cleanBase)
            try {
                val body = JSONObject()
                    .put("slotId", slotId.lowercase())
                    .put("sealedBlob", sealedBlob)
                    .put("ttlSeconds", ttlSeconds)
                    .toString()
                val req = Request.Builder()
                    .url("$cleanBase/api/v2/rendezvous")
                    .post(body.toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val raw = readBoundedResponseBody(resp.body, MAX_RENDEZVOUS_RESPONSE_BYTES)
                    if (!resp.isSuccessful) throw RelayHttpException(resp.code)
                    val expiresAt = runCatching { JSONObject(raw).optLong("expiresAt", System.currentTimeMillis() + ttlSeconds * 1000L) }
                        .getOrDefault(System.currentTimeMillis() + ttlSeconds * 1000L)
                    Result.success(expiresAt)
                }
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                if (ephemeral) closeHttpClient(client, shutdownExecutor = true)
            }
        }

    /** GET /api/v2/rendezvous/:slotId: atomic burn-after-reading fetch of an encrypted pairing slot. */
    suspend fun claimRendezvous(slotId: String): Result<String> =
        withContext(Dispatchers.IO) {
            val cleanBase = GhostKeyUtils.sanitizeRelayUrl(serverBaseUrl)
            if (cleanBase.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Relay URL is not set in Settings"))
            }
            if (!StandalonePgpEngine.isValidHex32(slotId)) {
                return@withContext Result.failure(IllegalArgumentException("Invalid rendezvous slotId"))
            }
            val (client, ephemeral) = clientFor(cleanBase)
            try {
                val req = Request.Builder()
                    .url("$cleanBase/api/v2/rendezvous/${slotId.lowercase()}")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw RelayHttpException(resp.code)
                    val raw = readBoundedResponseBody(resp.body, MAX_RENDEZVOUS_RESPONSE_BYTES)
                    val sealedBlob = JSONObject(raw).optString("sealedBlob", "")
                    if (sealedBlob.isBlank()) throw IOException("Empty rendezvous payload")
                    Result.success(sealedBlob)
                }
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                if (ephemeral) closeHttpClient(client, shutdownExecutor = true)
            }
        }

    /** GET /api/v2/relay-info: fetchesZero-Trust relay metadata (protocol, ramOnly, webUiEnabled, buildSha256). */
    suspend fun fetchRelayInfo(rawUrl: String? = null): Result<RelayInfo> =
        withContext(Dispatchers.IO) {
            val explicit = rawUrl?.let { GhostKeyUtils.sanitizeRelayUrl(it) }?.ifBlank { null }
            val candidates = if (explicit != null) listOf(explicit) else candidateRelayUrls(preferActive = true)
            if (candidates.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Relay URL is empty"))
            }
            var lastError: Throwable = IllegalStateException("Relay unreachable")
            for (target in candidates) {
                val (client, shouldClose) = clientFor(target)
                try {
                    val req = Request.Builder().url("$target/api/v2/relay-info").get().build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) throw RelayHttpException(resp.code)
                        val json = JSONObject(readBoundedResponseBody(resp.body, MAX_CONTROL_RESPONSE_BYTES).ifBlank { "{}" })
                        val info = RelayInfo(
                            protocol = json.optInt("protocol", 2),
                            ramOnly = json.optBoolean("ramOnly", false),
                            webUiEnabled = json.optBoolean("webUiEnabled", true),
                            buildSha256 = json.optString("buildSha256", "")
                        )
                        return@withContext Result.success(info)
                    }
                } catch (e: Exception) {
                    lastError = e
                } finally {
                    if (shouldClose) closeHttpClient(client, shutdownExecutor = true)
                }
            }
            Result.failure(lastError)
        }

    /** GET /api/v2/inbox/:dropId for polling primary/backup mailboxes. */
    suspend fun pollInboxOnce(
        dropId: String,
        readToken: String,
        explicitRelayUrl: String? = null
    ): Result<List<EncryptedMessageRecord>> = withContext(Dispatchers.IO) {
        val candidates = explicitRelayUrl?.let { listOf(GhostKeyUtils.sanitizeRelayUrl(it)).filter { u -> u.isNotBlank() } }
            ?: candidateRelayUrls(preferActive = true)
        if (candidates.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("Relay URL is not set"))
        }
        var lastError: Throwable = IllegalStateException("Inbox poll failed")
        for (target in candidates) {
            val (client, shouldClose) = clientFor(target)
            try {
                val req = Request.Builder()
                    .url("$target/api/v2/inbox/$dropId")
                    .header("X-Mailbox-Token", readToken)
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw RelayHttpException(resp.code)
                    val json = JSONObject(readBoundedResponseBody(resp.body, MAX_INBOX_RESPONSE_BYTES).ifBlank { "{}" })
                    val arr = json.optJSONArray("messages") ?: JSONArray()
                    val records = List(arr.length()) { idx ->
                        parseMessage(dropId, arr.getJSONObject(idx), sourceRelayUrl = target)
                    }
                    if (explicitRelayUrl == null) activeRelayUrl = target
                    return@withContext Result.success(records)
                }
            } catch (e: Exception) {
                lastError = e
            } finally {
                if (shouldClose) closeHttpClient(client, shutdownExecutor = true)
            }
        }
        Result.failure(lastError)
    }

    private fun sendOnce(baseUrl: String, dropId: String, ciphertext: String, ttlSeconds: Int): Result<String> {
        val (client, shouldClose) = clientFor(baseUrl)
        return try {
            val body = JSONObject()
                .put("dropId", dropId)
                .put("ciphertext", ciphertext)
                .put("ttlSeconds", ttlSeconds)
                .toString()
                .toRequestBody(jsonType)
            val request = Request.Builder().url("$baseUrl/api/v2/send").post(body).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw RelayHttpException(response.code)
                val json = JSONObject(readBoundedResponseBody(response.body, MAX_CONTROL_RESPONSE_BYTES).ifBlank { "{}" })
                Result.success(json.optString("messageId", ""))
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            if (shouldClose) closeHttpClient(client, shutdownExecutor = true)
        }
    }

    /** POST /api/v2/send with primary/backup failover or optional split-routing dual-send. */
    suspend fun sendMessage(dropId: String, ciphertext: String, ttlSeconds: Int = 3600): Result<String> =
        withContext(Dispatchers.IO) {
            val p = GhostKeyUtils.sanitizeRelayUrl(serverBaseUrl)
            val b = GhostKeyUtils.sanitizeRelayUrl(backupServerBaseUrl)
            if (p.isBlank() && b.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Relay URL is not set in Settings"))
            }
            if (splitRoutingEnabled && p.isNotBlank() && b.isNotBlank() && p != b) {
                return@withContext coroutineScope {
                    val primaryDef = async(Dispatchers.IO) { sendOnce(p, dropId, ciphertext, ttlSeconds) }
                    val backupDef = async(Dispatchers.IO) { sendOnce(b, dropId, ciphertext, ttlSeconds) }
                    val r1 = primaryDef.await()
                    val r2 = backupDef.await()
                    if (r1.isSuccess) {
                        r1
                    } else if (r2.isSuccess) {
                        activeRelayUrl = b
                        r2
                    } else {
                        r1
                    }
                }
            }

            val candidates = candidateRelayUrls(preferActive = true)
            var firstFailure: Result<String>? = null
            for (target in candidates) {
                val res = sendOnce(target, dropId, ciphertext, ttlSeconds)
                if (res.isSuccess) {
                    activeRelayUrl = target
                    return@withContext res
                }
                if (firstFailure == null) firstFailure = res
                val code = (res.exceptionOrNull() as? RelayHttpException)?.code
                if (code == 413) return@withContext res
            }
            firstFailure ?: Result.failure(IllegalStateException("Relay URL is not set in Settings"))
        }

    /** POST /api/v2/ack: tells the relay these messages were received and may be deleted. */
    suspend fun ackMessages(
        dropId: String,
        readToken: String,
        messageIds: List<String>,
        baseUrl: String = activeRelayUrl.ifBlank { serverBaseUrl }
    ): Result<Int> =
        withContext(Dispatchers.IO) {
            if (messageIds.isEmpty()) return@withContext Result.success(0)
            val cleanBase = GhostKeyUtils.sanitizeRelayUrl(baseUrl).ifBlank { serverBaseUrl }
            val (client, shouldClose) = clientFor(cleanBase)
            try {
                var totalRemoved = 0
                for (chunk in messageIds.chunked(1000)) {
                    val ids = JSONArray()
                    chunk.forEach { ids.put(it) }
                    val body = JSONObject()
                        .put("dropId", dropId)
                        .put("messageIds", ids)
                        .toString()
                        .toRequestBody(jsonType)
                    val request = Request.Builder()
                        .url("$cleanBase/api/v2/ack")
                        .header("X-Mailbox-Token", readToken)
                        .post(body)
                        .build()
                    client.newCall(request).execute().use { response: Response ->
                        if (!response.isSuccessful) throw RelayHttpException(response.code)
                        val json = JSONObject(readBoundedResponseBody(response.body, MAX_CONTROL_RESPONSE_BYTES).ifBlank { "{}" })
                        totalRemoved += json.optInt("removed", 0)
                    }
                }
                Result.success(totalRemoved)
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                if (shouldClose) closeHttpClient(client, shutdownExecutor = true)
            }
        }

    private fun parseMessage(dropId: String, obj: JSONObject, sourceRelayUrl: String? = null): EncryptedMessageRecord =
        EncryptedMessageRecord(
            id = obj.getString("id"),
            dropId = dropId,
            ciphertext = obj.getString("ciphertext"),
            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
            sourceRelayUrl = sourceRelayUrl
        )

    // ---------------------------------------------------------------------------------------
    // Live subscription (WebSocket)
    // ---------------------------------------------------------------------------------------

    /**
     * Subscribe to a mailbox and keep the connection alive (with backoff) until
     * [disconnectWebSocket] is called. Messages arrive via [onMessageReceived]; call [ack]
     * once a message has been decrypted and stored.
     */
    fun subscribeLive(
        dropId: String,
        readToken: String,
        onMessageReceived: (EncryptedMessageRecord) -> Unit,
        onStatusChanged: (RelayStatus) -> Unit
    ) {
        this.activeSubscriptions.clear()
        this.activeDropId = dropId
        this.activeReadToken = readToken
        this.activeSubscriptions[dropId] = readToken
        this.messageListener = onMessageReceived
        this.statusListener = onStatusChanged
        this.isSubscribed = true
        this.authFailed = false
        this.reconnectAttempt = 0
        this.consecutiveRelayFailures = 0
        startWebSocketConnection()
    }

    /** Immediately reset reconnect backoff and open or probe the live socket on resume/network recovery. */
    fun reconnectNow() {
        if (!isSubscribed || authFailed || candidateRelayUrls(preferActive = true).isEmpty()) return
        if (!subscriptionConfirmed) {
            reconnectAttempt = 0
            reconnectJob?.cancel()
            reconnectJob = null
            startWebSocketConnection()
            return
        }
        val ws = currentWebSocket
        val gen = socketGeneration.get()
        if (ws == null || !ws.send("{\"type\":\"PING\"}")) {
            reconnectAttempt = 0
            startWebSocketConnection()
            return
        }
        if (hasDistinctBackup()) {
            val snapshotSubs = synchronized(subscriptionLock) {
                activeSubscriptions.entries.map { it.key to it.value }
            }
            val secondaryRelays = candidateRelayUrls(preferActive = false).filter { it != currentWsRelayUrl }
            if (snapshotSubs.isNotEmpty() && secondaryRelays.isNotEmpty()) {
                scope.launch {
                    pollSecondaryInboxesParallel(secondaryRelays, snapshotSubs)
                }
            }
        }
        probeWatchdogJob?.cancel()
        probeWatchdogJob = scope.launch {
            delay(3_000L)
            if (isCurrent(gen) && isSubscribed && !authFailed) {
                reconnectAttempt = 0
                startWebSocketConnection()
            }
        }
    }

    /** Add an extra mailbox (e.g. for group chats) to listen to on the same live connection. */
    fun addSubscription(dropId: String, readToken: String) {
        synchronized(subscriptionLock) {
            activeSubscriptions[dropId] = readToken
            val ws = currentWebSocket
            if (ws != null && socketOpen) {
                ws.send(
                    JSONObject()
                        .put("type", "SUBSCRIBE")
                        .put("dropId", dropId)
                        .put("readToken", readToken)
                        .toString()
                )
            }
        }
    }

    /** Zero out secrets from memory on Panic Wipe. */
    fun wipe() {
        disconnectWebSocket()
        activeDropId = null
        activeReadToken = null
        activeSubscriptions.clear()
        messageListener = null
        statusListener = null
    }

    /**
     * Confirm receipt. Uses the open WebSocket when possible, otherwise HTTP. If the ACK is
     * lost the relay simply delivers the message again, which the caller de-duplicates.
     * Chunks ACKs into batches of at most 1000 IDs to respect server limits.
     */
    fun ack(messageIds: List<String>, dropId: String? = null, sourceRelayUrl: String? = null) {
        val targetDropId = dropId ?: activeDropId ?: return
        val token = activeSubscriptions[targetDropId] ?: activeReadToken ?: return
        if (messageIds.isEmpty()) return
        val cleanSource = sourceRelayUrl?.let { GhostKeyUtils.sanitizeRelayUrl(it) }?.ifBlank { null }
        val useLiveWs = cleanSource == null || cleanSource == currentWsRelayUrl
        val chunks = messageIds.chunked(1000)
        val ws = currentWebSocket
        for (chunk in chunks) {
            if (useLiveWs && ws != null && subscriptionConfirmed) {
                val ids = JSONArray()
                chunk.forEach { ids.put(it) }
                val sent = ws.send(
                    JSONObject().put("type", "ACK").put("dropId", targetDropId).put("messageIds", ids).toString()
                )
                if (sent) continue
            }
            scope.launch { ackMessages(targetDropId, token, chunk, cleanSource ?: activeRelayUrl.ifBlank { serverBaseUrl }) }
        }
    }

    /** Stop everything: no further reconnects. Clean up connection pool. */
    fun disconnectWebSocket() {
        isSubscribed = false
        reconnectJob?.cancel()
        reconnectJob = null
        handshakeWatchdogJob?.cancel()
        handshakeWatchdogJob = null
        probeWatchdogJob?.cancel()
        probeWatchdogJob = null
        backupPollJob?.cancel()
        backupPollJob = null
        primaryRecoveryJob?.cancel()
        primaryRecoveryJob = null
        closeSocketOnly()
        try {
            clientState.client.connectionPool.evictAll()
        } catch (_: Exception) {}
    }

    /** Permanently release the HTTP thread pool and coroutine scope on ViewModel teardown. */
    fun close() {
        wipe()
        closeHttpClient(clientState.client, shutdownExecutor = true)
        scope.cancel()
    }

    /**
     * Close the current socket without touching the subscription state, so the auto-reconnect
     * logic keeps working. (Bumping the generation makes late callbacks of the old socket
     * harmless.)
     */
    private fun closeSocketOnly() {
        socketGeneration.incrementAndGet()
        socketOpen = false
        subscriptionConfirmed = false
        handshakeWatchdogJob?.cancel()
        handshakeWatchdogJob = null
        probeWatchdogJob?.cancel()
        probeWatchdogJob = null
        backupPollJob?.cancel()
        backupPollJob = null
        primaryRecoveryJob?.cancel()
        primaryRecoveryJob = null
        val ws = currentWebSocket
        currentWebSocket = null
        try {
            ws?.close(1000, "closing")
        } catch (_: Exception) {
        }
    }

    private fun isCurrent(generation: Int) = generation == socketGeneration.get()

    private fun buildWsUrl(baseUrl: String): String {
        val base = when {
            baseUrl.startsWith("https://") -> "wss://" + baseUrl.removePrefix("https://")
            else -> "ws://" + baseUrl.removePrefix("http://")
        }
        return "$base/api/v2/live"
    }

    private fun startWebSocketConnection() {
        closeSocketOnly()                              // NOT disconnectWebSocket(): keep isSubscribed
        val dropId = activeDropId ?: return
        val targetBaseUrl = candidateRelayUrls(preferActive = true).firstOrNull()
        if (activeReadToken == null || targetBaseUrl.isNullOrBlank()) {
            emit(RelayStatus.DISCONNECTED)
            return
        }
        currentWsRelayUrl = targetBaseUrl
        activeRelayUrl = targetBaseUrl

        val request = try {
            Request.Builder().url(buildWsUrl(targetBaseUrl)).build()
        } catch (e: Exception) {
            rotateActiveRelayOnFailure(targetBaseUrl)
            emit(RelayStatus.DISCONNECTED)
            return
        }

        val effectiveTorForSocket = needsTorFor(targetBaseUrl)
        swapClientIfNeeded(effectiveTorForSocket)
        val activeClient = clientState.client
        emit(if (effectiveTorForSocket) RelayStatus.BUILDING_CIRCUIT else RelayStatus.DISCONNECTED)

        val generation = socketGeneration.incrementAndGet()
        val handshakeTimeoutMs = if (effectiveTorForSocket) 35_000L else 15_000L
        NetworkDiagnostics.record(
            "Relay",
            "Connecting WS (tor=$effectiveTorForSocket, backup=${hasDistinctBackup()})"
        )
        handshakeWatchdogJob?.cancel()
        handshakeWatchdogJob = scope.launch {
            delay(handshakeTimeoutMs)
            if (!subscriptionConfirmed && isSubscribed && !authFailed &&
                socketGeneration.compareAndSet(generation, generation + 1)
            ) {
                socketOpen = false
                lastFailureCategory = "TIMEOUT"
                lastConnectionError = "WebSocket handshake stalled after ${handshakeTimeoutMs / 1000}s; resetting Tor stream"
                android.util.Log.w("GhostKey-Relay", lastConnectionError!!)
                NetworkDiagnostics.record("Relay", lastConnectionError!!)
                val hung = currentWebSocket
                currentWebSocket = null
                try { hung?.cancel() } catch (_: Exception) {}
                rotateActiveRelayOnFailure(targetBaseUrl, forceImmediate = true)
                emit(RelayStatus.TIMED_OUT)
                scheduleReconnect()
            }
        }
        currentWebSocket = activeClient.newWebSocket(request, object : WebSocketListener() {

            override fun onOpen(webSocket: WebSocket, response: Response) {
                val snapshotSubs: List<Pair<String, String>>
                synchronized(subscriptionLock) {
                    if (!isCurrent(generation)) return
                    socketOpen = true
                    handshakeWatchdogJob?.cancel()
                    handshakeWatchdogJob = null
                    reconnectAttempt = 0                   // success resets the backoff
                    snapshotSubs = activeSubscriptions.entries.map { it.key to it.value }
                    for ((dId, rToken) in snapshotSubs) {
                        webSocket.send(
                            JSONObject()
                                .put("type", "SUBSCRIBE")
                                .put("dropId", dId)
                                .put("readToken", rToken)
                                .toString()
                        )
                    }
                }
                val otherRelays = candidateRelayUrls(preferActive = false).filter { it != targetBaseUrl }
                if (otherRelays.isNotEmpty()) {
                    scope.launch {
                        pollSecondaryInboxesParallel(otherRelays, snapshotSubs)
                    }
                }
                startRedundancyWatchers(targetBaseUrl)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (!isCurrent(generation)) return
                if (text.length > MAX_WS_TEXT_CHARS) return
                probeWatchdogJob?.cancel()
                probeWatchdogJob = null
                try {
                    val json = JSONObject(text)
                    when (json.optString("type")) {
                        "SUBSCRIBED" -> {
                            lastConnectionError = null
                            lastFailureCategory = null
                            consecutiveRelayFailures = 0
                            subscriptionConfirmed = true
                            val isPrimary = targetBaseUrl == GhostKeyUtils.sanitizeRelayUrl(serverBaseUrl)
                            NetworkDiagnostics.record("Relay", "WS subscribed (primary=$isPrimary)")
                            emit(RelayStatus.CONNECTED)
                        }
                        "AUTH_FAILED" -> {
                            val failedDrop = json.optString("dropId", dropId)
                            if (failedDrop.isBlank() || failedDrop == activeDropId) {
                                handleAuthFailed()
                            } else {
                                activeSubscriptions.remove(failedDrop)
                            }
                        }
                        "MESSAGE" -> {
                            val msgDropId = json.optString("dropId", dropId)
                            val obj = json.optJSONObject("message") ?: return
                            messageListener?.invoke(parseMessage(msgDropId, obj, sourceRelayUrl = targetBaseUrl))
                        }
                        else -> { /* ACKED, PONG, ERROR: nothing to do */ }
                    }
                } catch (_: Exception) {
                    // ignore malformed frames
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!socketGeneration.compareAndSet(generation, generation + 1)) return
                socketOpen = false
                subscriptionConfirmed = false
                lastFailureCategory = "IO_ERROR"
                lastConnectionError = "WebSocket closed ($code ${reason.ifBlank { "no reason" }})"
                NetworkDiagnostics.record("Relay", lastConnectionError!!)
                rotateActiveRelayOnFailure(targetBaseUrl)
                emit(RelayStatus.DISCONNECTED)
                scheduleReconnect()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!socketGeneration.compareAndSet(generation, generation + 1)) return
                socketOpen = false
                subscriptionConfirmed = false
                val httpDetail = response?.let { " HTTP ${it.code}" }.orEmpty()
                lastConnectionError = "${t.javaClass.simpleName}$httpDetail: ${t.message ?: "unknown error"}"
                lastFailureCategory = NetworkDiagnostics.classifyFailure(t, response?.code, lastConnectionError)
                android.util.Log.w("GhostKey-Relay", "WebSocket failure [$lastFailureCategory]$httpDetail")
                NetworkDiagnostics.record("Relay", "WS failed [$lastFailureCategory]: $lastConnectionError")
                rotateActiveRelayOnFailure(targetBaseUrl)
                emit(classifyFailure(t))
                scheduleReconnect()
            }
        })
    }

    private fun startRedundancyWatchers(wsRelayUrl: String) {
        backupPollJob?.cancel()
        backupPollJob = null
        primaryRecoveryJob?.cancel()
        primaryRecoveryJob = null
        if (!hasDistinctBackup() || !isSubscribed || authFailed) return

        val primary = GhostKeyUtils.sanitizeRelayUrl(serverBaseUrl)
        val backup = GhostKeyUtils.sanitizeRelayUrl(backupServerBaseUrl)
        val secondaryUrl = if (wsRelayUrl == primary) backup else primary

        backupPollJob = scope.launch {
            while (isSubscribed && !authFailed && currentWsRelayUrl == wsRelayUrl) {
                delay(15_000L)
                if (!isSubscribed || authFailed || currentWsRelayUrl != wsRelayUrl) break
                val subs = synchronized(subscriptionLock) {
                    activeSubscriptions.entries.map { it.key to it.value }
                }
                pollSecondaryInboxesParallel(listOf(secondaryUrl), subs)
            }
        }

        if (primary.isNotBlank() && wsRelayUrl != primary) {
            primaryRecoveryJob = scope.launch {
                while (isSubscribed && !authFailed && currentWsRelayUrl != primary) {
                    delay(30_000L)
                    if (!isSubscribed || authFailed || currentWsRelayUrl == primary) break
                    if (pingRelay(primary).isSuccess) {
                        NetworkDiagnostics.record(
                            "Relay",
                            "Primary relay recovered; promoting active WebSocket back to primary"
                        )
                        activeRelayUrl = primary
                        reconnectAttempt = 0
                        startWebSocketConnection()
                        break
                    }
                }
            }
        }
    }

    private suspend fun pollSecondaryInboxesParallel(
        altUrls: List<String>,
        subs: List<Pair<String, String>>
    ) {
        if (altUrls.isEmpty() || subs.isEmpty()) return
        val pairs = buildList {
            for (altUrl in altUrls) {
                for ((dId, rToken) in subs) {
                    add(Triple(altUrl, dId, rToken))
                }
            }
        }
        for (chunk in pairs.chunked(4)) {
            coroutineScope {
                chunk.map { (altUrl, dId, rToken) ->
                    async(Dispatchers.IO) {
                        pollInboxOnce(dId, rToken, explicitRelayUrl = altUrl).onSuccess { records ->
                            records.forEach { rec -> messageListener?.invoke(rec) }
                        }
                    }
                }.awaitAll()
            }
        }
    }

    private fun handleAuthFailed() {
        // The relay has this mailbox claimed with a different token: retrying cannot help.
        authFailed = true
        lastFailureCategory = "AUTH_FAILED"
        lastConnectionError = "Relay rejected mailbox read token"
        NetworkDiagnostics.record("Relay", "Auth failed (AUTH_FAILED)")
        reconnectJob?.cancel()
        closeSocketOnly()
        emit(RelayStatus.AUTH_FAILED)
    }

    private fun classifyFailure(t: Throwable): RelayStatus {
        val message = t.message.orEmpty()
        return when {
            t is SocketTimeoutException || message.contains("timeout", ignoreCase = true) ->
                RelayStatus.TIMED_OUT
            // If embedded Arti Tor is available, connection retries while circuit builds should report BUILDING_CIRCUIT
            useTorProxy && ArtiTorManager.isAvailable -> {
                if (t is SocketException && message.contains("SOCKS", ignoreCase = true)) {
                    RelayStatus.BUILDING_CIRCUIT
                } else if (t is ConnectException) {
                    if (torSocksPort != OrbotPortWatcher.DEFAULT_SOCKS_PORT || ArtiTorManager.state.value is ArtiTorState.Starting) {
                        RelayStatus.BUILDING_CIRCUIT
                    } else {
                        RelayStatus.ORBOT_NOT_RUNNING
                    }
                } else {
                    RelayStatus.DISCONNECTED
                }
            }
            // Cannot even reach Orbot's local SOCKS port: Orbot is not running.
            useTorProxy && t is ConnectException -> RelayStatus.ORBOT_NOT_RUNNING
            // Orbot answered but Tor could not reach the relay yet (no circuit / descriptor).
            useTorProxy && t is SocketException && message.contains("SOCKS", ignoreCase = true) ->
                RelayStatus.BUILDING_CIRCUIT
            else -> RelayStatus.DISCONNECTED
        }
    }

    private fun scheduleReconnect() {
        if (!isSubscribed || authFailed) return
        reconnectJob?.cancel()
        val wait = Backoff.delayMs(reconnectAttempt)
        reconnectAttempt++
        reconnectJob = scope.launch {
            delay(wait)
            if (isSubscribed && !authFailed) startWebSocketConnection()
        }
    }
}
