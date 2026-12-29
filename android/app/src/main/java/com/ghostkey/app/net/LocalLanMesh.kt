package com.ghostkey.app.net

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import com.ghostkey.app.util.GhostKeyUtils
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.*
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Offline Local LAN Mesh Transport:
 *
 * Enables direct device-to-device end-to-end encrypted messaging over local Wi-Fi or portable
 * hotspot networks when the internet and Tor are completely censored or shut down.
 *
 * Zero cloud dependency, zero internet required.
 */
class LocalLanMesh(
    private val context: Context?,
    private val onDirectMessageReceived: (senderDropId: String, ciphertext: String) -> Unit,
    @Volatile private var proofVerifier: ((claimedDropId: String, challenge: String, proof: String) -> Boolean)? = null,
    @Volatile private var proofSigner: ((challenge: String) -> String?)? = null,
    private val listenPort: Int = DEFAULT_MESH_PORT
) {
    companion object {
        private const val TAG = "LocalLanMesh"
        const val DEFAULT_MESH_PORT = 8766
        private const val BEACON_INTERVAL_MS = 10_000L
        private const val PEER_EXPIRY_MS = 60_000L
        private const val MAX_DIRECT_MSGS_PER_MIN = 60
        // 4 MB line limit for verified peers; 16 KB for unverified handshakes
        private const val MAX_LINE_LENGTH = 4 * 1024 * 1024
        private const val MAX_UNVERIFIED_LINE_LENGTH = 16 * 1024
        private const val LINE_READ_DEADLINE_MS = 5_000L
        private const val MAX_CONNS_PER_IP = 2
        private const val AUTH_NONCE_TTL_MS = 120_000L
        private const val MAX_SEEN_AUTH_NONCES = 1024

        fun buildResponderTranscript(
            responderDropId: String,
            nonceA: String,
            nonceB: String,
            responderPort: Int
        ): String = "resp|$responderDropId|$nonceA|$nonceB|$responderPort"

        fun buildInitiatorTranscript(
            initiatorDropId: String,
            responderDropId: String,
            nonceA: String,
            nonceB: String,
            initiatorPort: Int
        ): String = "init|$initiatorDropId|$responderDropId|$nonceA|$nonceB|$initiatorPort"
    }

    fun setIdentityAuth(
        signer: ((challenge: String) -> String?)?,
        verifier: ((claimedDropId: String, challenge: String, proof: String) -> Boolean)?
    ) {
        proofSigner = signer
        proofVerifier = verifier
    }

    private data class RateCounter(var winStartMs: Long, var count: Int)

    data class LanPeer(
        val dropId: String,
        val ipAddress: InetAddress,
        val port: Int,
        val lastSeen: Long,
        val verified: Boolean = false
    )

    private var meshJob: CompletableJob? = null
    private var scope: CoroutineScope? = null
    private var isRunning = false
    private var myDropId: String = ""
    // Ephemeral node ID regenerated per session so persistent myDropId is never broadcast in cleartext over UDP
    private var ephemeralNodeId: String = UUID.randomUUID().toString().replace("-", "").take(16)

    private var multicastLock: WifiManager.MulticastLock? = null
    private var udpSocket: DatagramSocket? = null
    private var tcpServerSocket: ServerSocket? = null

    // In-memory peer directory: dropId -> LanPeer
    private val discoveredPeers = ConcurrentHashMap<String, LanPeer>()
    // Rate-limit mutual identity exchange to once every 30s per host
    private val lastExchangeAttempt = ConcurrentHashMap<String, Long>()
    private val directMsgRates = ConcurrentHashMap<String, RateCounter>()
    private val connectionPermits = Semaphore(8)
    private val perIpConnections = ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicInteger>()
    private val seenAuthNonces = ConcurrentHashMap<String, Long>()
    private val secureRandom = java.security.SecureRandom()

    internal fun boundTcpPort(): Int = tcpServerSocket?.localPort ?: 0

    internal fun isDirectMsgAllowed(ipHost: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (directMsgRates.size > 256) {
            directMsgRates.entries.removeIf { nowMs - it.value.winStartMs > 120_000L }
        }
        val counter = directMsgRates.compute(ipHost) { _, existing ->
            if (existing == null || nowMs - existing.winStartMs >= 60_000L) {
                RateCounter(nowMs, 1)
            } else {
                existing.count++
                existing
            }
        }
        return (counter?.count ?: Int.MAX_VALUE) <= MAX_DIRECT_MSGS_PER_MIN
    }

    internal fun registerVerifiedPeerForTest(peer: LanPeer) {
        discoveredPeers[peer.dropId] = peer
    }

    val activePeersCount: Int
        get() {
            pruneExpiredPeers()
            return discoveredPeers.size
        }

    /**
     * Directly initiates TCP identity exchange with a known host (e.g. Wi-Fi Direct Group Owner).
     */
    fun probeDirectHost(hostIp: String) {
        val activeScope = scope ?: return
        if (!isRunning || myDropId.isBlank()) return
        runCatching {
            val addr = InetAddress.getByName(hostIp)
            initiateIdentityExchange(activeScope, addr, DEFAULT_MESH_PORT)
        }
    }

    /**
     * Start the LAN mesh services: UDP discovery and TCP direct message listener.
     */
    fun start(myDropId: String) {
        if (isRunning && this.myDropId == myDropId) return
        this.myDropId = myDropId
        ephemeralNodeId = UUID.randomUUID().toString().replace("-", "").take(16)
        isRunning = true

        // Create a new Cancellable Job/Scope on every start so the mesh can be stopped and restarted cleanly
        meshJob?.cancel()
        val job = SupervisorJob()
        meshJob = job
        val currentScope = CoroutineScope(Dispatchers.IO + job)
        scope = currentScope

        acquireMulticastLock()
        startTcpServer(currentScope)
        startUdpListener(currentScope)
        startBeaconAnnouncer(currentScope)
    }

    /**
     * Stop all LAN mesh networking and release locks.
     */
    fun stop() {
        isRunning = false
        try {
            udpSocket?.close()
            udpSocket = null
        } catch (_: Exception) {}

        try {
            tcpServerSocket?.close()
            tcpServerSocket = null
        } catch (_: Exception) {}

        releaseMulticastLock()
        discoveredPeers.clear()
        lastExchangeAttempt.clear()
        seenAuthNonces.clear()
        perIpConnections.clear()
        directMsgRates.clear()

        // Cancel job and clear scope references so start() can initialize fresh
        meshJob?.cancel()
        meshJob = null
        scope = null
    }

    /**
     * Safe line reader that enforces both a maximum character limit and a total wall-clock deadline
     * to prevent TCP port 8766 Slowloris and heap-exhaustion DoS attacks.
     */
    private fun readLineWithLimit(
        reader: BufferedReader,
        maxChars: Int = MAX_LINE_LENGTH,
        deadlineNanos: Long = System.nanoTime() + LINE_READ_DEADLINE_MS * 1_000_000L
    ): String? {
        val sb = StringBuilder()
        var charCount = 0
        while (true) {
            if (System.nanoTime() > deadlineNanos) {
                throw IOException("TCP line read exceeded total deadline")
            }
            val c = reader.read()
            if (c == -1) {
                return if (sb.isEmpty()) null else sb.toString()
            }
            if (c == '\n'.code) {
                val str = sb.toString()
                return if (str.endsWith("\r")) str.dropLast(1) else str
            }
            sb.append(c.toChar())
            charCount++
            if (charCount > maxChars) {
                throw IOException("TCP line exceeded maximum limit of $maxChars characters")
            }
        }
    }

    private fun generateAuthNonce(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun recordFreshAuthNonce(nonce: String): Boolean {
        if (nonce.length !in 16..128) return false
        val now = System.currentTimeMillis()
        if (seenAuthNonces.size > MAX_SEEN_AUTH_NONCES) {
            seenAuthNonces.entries.removeIf { now - it.value > AUTH_NONCE_TTL_MS }
        }
        val prev = seenAuthNonces.putIfAbsent(nonce, now)
        if (prev != null && now - prev <= AUTH_NONCE_TTL_MS) return false
        seenAuthNonces[nonce] = now
        return true
    }

    /**
     * Direct delivery of encrypted OpenPGP ciphertext directly to peer's local IP:port.
     */
    suspend fun sendDirect(recipientDropId: String, ciphertext: String): Boolean = withContext(Dispatchers.IO) {
        pruneExpiredPeers()
        val peer = discoveredPeers[recipientDropId]?.takeIf { it.verified } ?: return@withContext false
        val envelope = JSONObject().apply {
            put("type", "direct_mesh")
            put("senderDropId", "")
            put("ciphertext", ciphertext)
        }
        return@withContext try {
            requestTcpLine(peer.ipAddress, peer.port, envelope.toString(), maxReplyChars = 1024) == "ACK"
        } catch (e: Exception) {
            runCatching { Log.w(TAG, "Failed direct delivery to ${peer.ipAddress}: ${e.message}") }
            false
        }
    }

    private fun requestTcpLine(address: InetAddress, port: Int, line: String, maxReplyChars: Int): String? {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(address, port), 3000)
            socket.soTimeout = 5000
            val writer = PrintWriter(socket.getOutputStream(), true)
            val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
            writer.println(line)
            return readLineWithLimit(reader, maxReplyChars)
        }
    }

    private fun startTcpServer(serviceScope: CoroutineScope) {
        serviceScope.launch {
            try {
                tcpServerSocket = ServerSocket(listenPort).apply {
                    reuseAddress = true
                }
                runCatching { Log.i(TAG, "LAN Direct TCP listener started on port ${tcpServerSocket?.localPort ?: listenPort}") }

                while (isRunning && tcpServerSocket != null && !tcpServerSocket!!.isClosed) {
                    try {
                        val clientSocket = tcpServerSocket!!.accept()
                        handleClientConnection(serviceScope, clientSocket)
                    } catch (e: Exception) {
                        if (!isRunning) break
                    }
                }
            } catch (e: Exception) {
                runCatching { Log.e(TAG, "Error starting TCP mesh server: ${e.message}") }
            }
        }
    }

    private fun handleClientConnection(serviceScope: CoroutineScope, socket: Socket) {
        val hostKey = socket.inetAddress?.hostAddress.orEmpty()
        val ipCounter = perIpConnections.computeIfAbsent(hostKey) { java.util.concurrent.atomic.AtomicInteger(0) }
        if (ipCounter.incrementAndGet() > MAX_CONNS_PER_IP) {
            ipCounter.decrementAndGet()
            try { socket.close() } catch (_: Exception) {}
            return
        }
        if (!connectionPermits.tryAcquire()) {
            if (ipCounter.decrementAndGet() <= 0) perIpConnections.remove(hostKey, ipCounter)
            try { socket.close() } catch (_: Exception) {}
            return
        }
        serviceScope.launch {
            try {
                socket.use { s ->
                    s.soTimeout = 5000
                    val deadlineNanos = System.nanoTime() + LINE_READ_DEADLINE_MS * 1_000_000L
                    val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                    val writer = PrintWriter(s.getOutputStream(), true)

                    pruneExpiredPeers()
                    val isVerifiedIp = discoveredPeers.values.any {
                        it.verified && it.ipAddress == s.inetAddress
                    }
                    val allowedChars = if (isVerifiedIp) MAX_LINE_LENGTH else MAX_UNVERIFIED_LINE_LENGTH
                    val line = readLineWithLimit(reader, allowedChars, deadlineNanos)
                    if (!line.isNullOrBlank()) {
                        val json = JSONObject(line)
                        when (json.optString("type")) {
                            "direct_mesh" -> {
                                val ciphertext = json.optString("ciphertext")
                                val verifiedPeer = discoveredPeers.values.firstOrNull {
                                    it.verified && it.ipAddress == s.inetAddress
                                }
                                if (verifiedPeer != null && ciphertext.isNotBlank() && isDirectMsgAllowed(hostKey)) {
                                    writer.println("ACK")
                                    runCatching {
                                        onDirectMessageReceived(verifiedPeer.dropId, ciphertext)
                                    }
                                    return@launch
                                }
                            }
                            "mesh_id_hello" -> {
                                val nonceA = json.optString("nonceA")
                                val verifier = proofVerifier
                                val signer = proofSigner
                                val myPort = boundTcpPort().takeIf { it > 0 } ?: DEFAULT_MESH_PORT
                                if (nonceA.length in 16..128 &&
                                    verifier != null && signer != null &&
                                    recordFreshAuthNonce("hello:$nonceA")
                                ) {
                                    val nonceB = generateAuthNonce()
                                    val respTranscript = buildResponderTranscript(myDropId, nonceA, nonceB, myPort)
                                    val respProof = signer(respTranscript)
                                    if (!respProof.isNullOrBlank()) {
                                        val challengeMsg = JSONObject().apply {
                                            put("type", "mesh_id_challenge")
                                            put("dropId", myDropId)
                                            put("port", myPort)
                                            put("nonceB", nonceB)
                                            put("proof", respProof)
                                        }
                                        writer.println(challengeMsg.toString())

                                        val finishLine = readLineWithLimit(reader, MAX_UNVERIFIED_LINE_LENGTH, deadlineNanos)
                                        if (!finishLine.isNullOrBlank()) {
                                            val finishJson = JSONObject(finishLine)
                                            if (finishJson.optString("type") == "mesh_id_finish") {
                                                val peerDrop = finishJson.optString("dropId")
                                                val peerPort = finishJson.optInt("port", DEFAULT_MESH_PORT)
                                                val peerProof = finishJson.optString("proof")
                                                val initTranscript = buildInitiatorTranscript(
                                                    peerDrop, myDropId, nonceA, nonceB, peerPort
                                                )
                                                if (peerDrop.isNotBlank() && peerDrop != myDropId &&
                                                    peerPort in 1024..65535 &&
                                                    peerProof.isNotBlank() &&
                                                    verifier(peerDrop, initTranscript, peerProof)
                                                ) {
                                                    discoveredPeers[peerDrop] = LanPeer(
                                                        dropId = peerDrop,
                                                        ipAddress = s.inetAddress,
                                                        port = peerPort,
                                                        lastSeen = System.currentTimeMillis(),
                                                        verified = true
                                                    )
                                                    writer.println("OK")
                                                    return@launch
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    writer.println("REJECT")
                }
            } catch (_: Exception) {
                runCatching { Log.w(TAG, "Error handling direct LAN connection") }
            } finally {
                if (ipCounter.decrementAndGet() <= 0) perIpConnections.remove(hostKey, ipCounter)
                connectionPermits.release()
            }
        }
    }

    private fun startUdpListener(serviceScope: CoroutineScope) {
        serviceScope.launch {
            try {
                udpSocket = DatagramSocket(null).apply {
                    reuseAddress = true
                    broadcast = true
                    bind(InetSocketAddress(DEFAULT_MESH_PORT))
                }
                val buffer = ByteArray(1024)

                while (isRunning && udpSocket != null && !udpSocket!!.isClosed) {
                    try {
                        val packet = DatagramPacket(buffer, buffer.size)
                        udpSocket!!.receive(packet)

                        val data = String(packet.data, 0, packet.length, Charsets.UTF_8).trim()
                        // Safe beacon discovery (ephemeral node ID over UDP, no cleartext persistent dropId)
                        if (data.startsWith("GHOSTKEY:BEACON:")) {
                            val parts = data.split(":")
                            if (parts.size >= 4) {
                                val peerNodeId = parts[2]
                                val peerPort = parts[3].toIntOrNull()
                                if (peerNodeId.isNotBlank() && peerNodeId != ephemeralNodeId &&
                                    peerPort != null && peerPort in 1024..65535 &&
                                    (packet.address.isSiteLocalAddress || packet.address.isLinkLocalAddress)
                                ) {
                                    initiateIdentityExchange(serviceScope, packet.address, peerPort)
                                }
                            }
                        }
                    } catch (e: Exception) {
                        if (!isRunning) break
                    }
                }
            } catch (e: Exception) {
                runCatching { Log.e(TAG, "Error in UDP LAN listener: ${e.message}") }
            }
        }
    }

    /**
     * Authenticated point-to-point TCP identity exchange triggered by safe UDP beacon.
     * Prevents broadcast eavesdropping of persistent myDropId while securely discovering LAN peers.
     */
    private fun initiateIdentityExchange(serviceScope: CoroutineScope, address: InetAddress, port: Int) {
        val signer = proofSigner ?: return
        val verifier = proofVerifier ?: return
        if (port !in 1024..65535) return
        val host = address.hostAddress ?: return
        val now = System.currentTimeMillis()
        if (lastExchangeAttempt.size > 256) {
            lastExchangeAttempt.entries.removeIf { now - it.value > 5 * 60_000L }
        }
        val last = lastExchangeAttempt[host] ?: 0L
        if (now - last < 30_000L) return
        lastExchangeAttempt[host] = now

        serviceScope.launch {
            try {
                val nonceA = generateAuthNonce()
                val myPort = boundTcpPort().takeIf { it > 0 } ?: DEFAULT_MESH_PORT
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(address, port), 3000)
                    socket.soTimeout = 5000
                    val deadlineNanos = System.nanoTime() + LINE_READ_DEADLINE_MS * 1_000_000L
                    val writer = PrintWriter(socket.getOutputStream(), true)
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream()))

                    // Step 1: Send ephemeral nonceA without revealing persistent myDropId
                    val hello = JSONObject().apply {
                        put("type", "mesh_id_hello")
                        put("nonceA", nonceA)
                    }
                    writer.println(hello.toString())

                    // Step 2: Verify responder's directional signature before revealing myDropId
                    val respLine = readLineWithLimit(reader, 4096, deadlineNanos) ?: return@use
                    val json = JSONObject(respLine)
                    if (json.optString("type") != "mesh_id_challenge") return@use
                    val peerDrop = json.optString("dropId")
                    val peerPort = json.optInt("port", DEFAULT_MESH_PORT)
                    val nonceB = json.optString("nonceB")
                    val peerProof = json.optString("proof")
                    if (peerDrop.isBlank() || peerDrop == myDropId ||
                        peerPort !in 1024..65535 ||
                        nonceB.length !in 16..128 ||
                        peerProof.isBlank()
                    ) return@use

                    val respTranscript = buildResponderTranscript(peerDrop, nonceA, nonceB, peerPort)
                    if (!verifier(peerDrop, respTranscript, peerProof)) return@use

                    // Step 3: Responder is a verified known contact; complete mutual auth
                    val initTranscript = buildInitiatorTranscript(myDropId, peerDrop, nonceA, nonceB, myPort)
                    val myProof = signer(initTranscript) ?: return@use
                    val finish = JSONObject().apply {
                        put("type", "mesh_id_finish")
                        put("dropId", myDropId)
                        put("port", myPort)
                        put("proof", myProof)
                    }
                    writer.println(finish.toString())
                    val ack = readLineWithLimit(reader, 256, deadlineNanos)
                    if (ack == "OK") {
                        discoveredPeers[peerDrop] = LanPeer(
                            dropId = peerDrop,
                            ipAddress = address,
                            port = peerPort,
                            lastSeen = System.currentTimeMillis(),
                            verified = true
                        )
                        runCatching { Log.d(TAG, "Discovered verified LAN peer") }
                    }
                }
            } catch (_: Exception) {
                runCatching { Log.d(TAG, "LAN identity exchange failed") }
            }
        }
    }

    private fun startBeaconAnnouncer(serviceScope: CoroutineScope) {
        serviceScope.launch {
            while (isRunning) {
                try {
                    if (myDropId.isNotBlank()) {
                        // Announce using ephemeral session node ID instead of persistent cleartext myDropId
                        val beaconMsg = "GHOSTKEY:BEACON:$ephemeralNodeId:$DEFAULT_MESH_PORT"
                        val bytes = beaconMsg.toByteArray(Charsets.UTF_8)

                        val broadcastAddresses = getBroadcastAddresses()
                        DatagramSocket().use { sendSocket ->
                            sendSocket.broadcast = true
                            for (addr in broadcastAddresses) {
                                try {
                                    val packet = DatagramPacket(bytes, bytes.size, addr, DEFAULT_MESH_PORT)
                                    sendSocket.send(packet)
                                } catch (_: Exception) {}
                            }
                        }
                    }
                } catch (e: Exception) {
                    runCatching { Log.w(TAG, "Error sending LAN beacon: ${e.message}") }
                }
                delay(BEACON_INTERVAL_MS)
            }
        }
    }

    /**
     * Resolves broadcast addresses on valid local Wi-Fi / LAN interfaces only.
     * Excludes VPNs (tun, tap, ppp), cellular (rmnet, ccmni), and virtual interfaces to prevent privacy leaks.
     */
    private fun getBroadcastAddresses(): List<InetAddress> {
        val list = mutableListOf<InetAddress>()
        for (netIf in GhostKeyUtils.localNetworkInterfaces(includeP2p = false)) {
            for (interfaceAddress in netIf.interfaceAddresses) {
                val broadcast = interfaceAddress.broadcast
                if (broadcast != null && !broadcast.isLoopbackAddress && !broadcast.isAnyLocalAddress) {
                    list.add(broadcast)
                }
            }
        }
        return list.distinct()
    }

    private fun pruneExpiredPeers() {
        val now = System.currentTimeMillis()
        val it = discoveredPeers.entries.iterator()
        while (it.hasNext()) {
            val entry = it.next()
            if (now - entry.value.lastSeen > PEER_EXPIRY_MS) {
                it.remove()
            }
        }
    }

    private fun acquireMulticastLock() {
        val ctx = context ?: return
        try {
            if (multicastLock == null) {
                val wifi = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                multicastLock = wifi?.createMulticastLock("ghostkey_lan_mesh")?.apply {
                    setReferenceCounted(false)
                }
            }
            multicastLock?.let {
                if (!it.isHeld) {
                    it.acquire()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not acquire MulticastLock: ${e.message}")
        }
    }

    private fun releaseMulticastLock() {
        try {
            multicastLock?.let {
                while (it.isHeld) {
                    it.release()
                }
            }
            multicastLock = null
        } catch (_: Exception) {}
    }
}
