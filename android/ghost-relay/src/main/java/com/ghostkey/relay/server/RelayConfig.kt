package com.ghostkey.relay.server

/**
 * Mobile-tuned configuration for the loopback Wire Protocol v2 blind dead-drop relay.
 *
 * Security invariants enforced at construction:
 * - [bindHost] MUST remain strictly `127.0.0.1` (never `0.0.0.0` or LAN/cellular interfaces).
 * - [webUiEnabled] defaults to `false` (strictly opt-in for operators who want browser access).
 */
data class RelayConfig(
    val bindHost: String = LOOPBACK_HOST,
    val port: Int = DEFAULT_PORT,
    val maxTotalBytes: Long = 64L * 1024L * 1024L,
    val maxBodyBytes: Int = 16 * 1024 * 1024,
    val maxInflightBodyBytes: Long = 32L * 1024L * 1024L,
    val maxConcurrentBodies: Int = 8,
    val inboxResponseBytes: Long = 16L * 1024L * 1024L,
    val maxUnclaimedBytesRatio: Double = 0.65,
    val maxActiveDrops: Int = 2_000,
    val maxUnclaimedDrops: Int = 1_000,
    val maxQueuePerDrop: Int = 50,
    val maxQueueUnclaimedDrop: Int = 15,
    val maxBytesPerDrop: Long = 16L * 1024L * 1024L,
    val maxMessagesPerMinute: Int = 30,
    val maxBytesPerMinute: Long = 24L * 1024L * 1024L,
    val maxMessagesPerHour: Int = 300,
    val maxSendsPerMinute: Int = 240,
    val maxUnclaimedSendsPerMinute: Int = 60,
    val maxRegisterPerMinute: Int = 60,
    val maxRendezvousPerMinute: Int = 60,
    val maxRendezvousSlots: Int = 500,
    val maxRendezvousBytes: Int = 131_072,
    val minTtlSeconds: Int = 60,
    val maxTtlSeconds: Int = 86_400,
    val defaultTtlSeconds: Int = 3_600,
    val rendezvousMinTtlSeconds: Int = 60,
    val rendezvousMaxTtlSeconds: Int = 900,
    val rendezvousDefaultTtlSeconds: Int = 300,
    val maxAckIds: Int = 1_000,
    val maxWsClients: Int = 128,
    val maxSubsPerSocket: Int = 8,
    val maxSubscribersPerDrop: Int = 16,
    val wsAuthTimeoutMs: Long = 30_000L,
    val wsHeartbeatIntervalMs: Long = 30_000L,
    val wsMaxMsgsPerMin: Int = 1_200,
    val wsMaxPayloadBytes: Int = 16 * 1024 * 1024,
    val wsBackpressureBytes: Long = 16L * 1024L * 1024L,
    val gcIntervalMs: Long = 30_000L,
    val claimIdleMs: Long = 3L * 24L * 60L * 60L * 1000L,
    val headersTimeoutMs: Int = 15_000,
    val requestTimeoutMs: Int = 30_000,
    val keepAliveTimeoutMs: Int = 15_000,
    val maxKeepAliveRequests: Int = 32,
    val maxHeaderBytes: Int = 16 * 1024,
    val maxHeaderLines: Int = 64,
    val maxConcurrentHttpConnections: Int = 64,
    val webUiEnabled: Boolean = false,
    val buildSha256: String = DEFAULT_BUILD_SHA256,
    val webUiSha256: String = ""
) {
    val maxUnclaimedBytes: Long
        get() = (maxTotalBytes * maxUnclaimedBytesRatio).toLong()

    init {
        require(bindHost == LOOPBACK_HOST) {
            "Ghost Relay must bind strictly to $LOOPBACK_HOST"
        }
        require(port in 0..65_535) { "Invalid port: $port" }
        require(maxTotalBytes > 0L) { "maxTotalBytes must be positive" }
        require(maxBodyBytes > 0) { "maxBodyBytes must be positive" }
        require(maxUnclaimedBytesRatio in 0.0..1.0) {
            "maxUnclaimedBytesRatio must be within [0.0, 1.0]"
        }
        require(maxActiveDrops > 0) { "maxActiveDrops must be positive" }
        require(maxUnclaimedDrops in 0..maxActiveDrops) {
            "maxUnclaimedDrops must be within [0, maxActiveDrops]"
        }
        require(maxQueuePerDrop > 0) { "maxQueuePerDrop must be positive" }
        require(maxWsClients > 0) { "maxWsClients must be positive" }
        require(keepAliveTimeoutMs > 0) { "keepAliveTimeoutMs must be positive" }
        require(maxKeepAliveRequests > 0) { "maxKeepAliveRequests must be positive" }
    }

    companion object {
        const val LOOPBACK_HOST = "127.0.0.1"
        const val DEFAULT_PORT = 8765
        const val DEFAULT_BUILD_SHA256 =
            "0000000000000000000000000000000000000000000000000000000000000000"
    }
}
