package com.ghostkey.relay.tor

import android.content.Context
import kotlinx.coroutines.flow.StateFlow

/**
 * Operational deployment profile for Ghost Relay.
 *
 * - [SPARE_DEVICE]: Always-on 3rd phone on charger + Wi-Fi (holds WakeLock & WifiLock).
 * - [SAME_DEVICE_ADHOC]: Temporary relay on the user's primary handset (no WakeLock by default;
 *   displays Doze/OEM sleep warning banner).
 */
enum class OnionServiceMode {
    SPARE_DEVICE,
    SAME_DEVICE_ADHOC
}

/**
 * Transport backend that exposes the local `127.0.0.1:<port>` Wire Protocol v2 server.
 */
enum class TransportBackendType {
    EMBEDDED_ARTI,
    ORBOT_TOR_BRIDGE,
    LOOPBACK_LOCAL
}

/** Live lifecycle state emitted by an [OnionServiceBackend]. */
sealed class OnionServiceState {
    data object Stopped : OnionServiceState()

    data class Bootstrapping(
        val progressPercent: Int,
        val backendType: TransportBackendType,
        val detail: String = ""
    ) : OnionServiceState()

    data class Running(
        val publicUrl: String,
        val localTargetPort: Int,
        val isPersistentIdentity: Boolean,
        val isTorEncrypted: Boolean,
        val backendType: TransportBackendType
    ) : OnionServiceState()

    data class Error(
        val message: String,
        val backendType: TransportBackendType
    ) : OnionServiceState()
}

/**
 * Abstraction for exposing the loopback HTTP/WebSocket relay server over Tor v3 or loopback.
 */
interface OnionServiceBackend {
    val backendType: TransportBackendType
    val state: StateFlow<OnionServiceState>

    suspend fun start(
        context: Context,
        localTargetPort: Int,
        persistentIdentity: Boolean,
        configuredOnionHost: String? = null
    ): Result<String>

    suspend fun stop()

    suspend fun rotateIdentity(
        context: Context,
        localTargetPort: Int
    ): Result<String>

    fun wipe(context: Context)
}
