package com.ghostkey.relay.tor

import android.content.Context
import com.ghostkey.relay.server.RelayConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Immediate same-device loopback backend (`http://127.0.0.1:<port>`).
 *
 * Ready in <100ms for instant same-device testing and onboarding with GhostKey `:app`.
 * Provides ZERO Tor network anonymity (explicitly flagged in the UI).
 */
class LoopbackOnlyBackend : OnionServiceBackend {

    override val backendType: TransportBackendType = TransportBackendType.LOOPBACK_LOCAL

    private val _state = MutableStateFlow<OnionServiceState>(OnionServiceState.Stopped)
    override val state: StateFlow<OnionServiceState> = _state.asStateFlow()

    override suspend fun start(
        context: Context,
        localTargetPort: Int,
        persistentIdentity: Boolean,
        configuredOnionHost: String?
    ): Result<String> {
        if (localTargetPort !in 1..65_535) {
            val msg = "Invalid loopback port: $localTargetPort"
            _state.value = OnionServiceState.Error(msg, backendType)
            return Result.failure(IllegalArgumentException(msg))
        }
        val url = "http://${RelayConfig.LOOPBACK_HOST}:$localTargetPort"
        _state.value = OnionServiceState.Running(
            publicUrl = url,
            localTargetPort = localTargetPort,
            isPersistentIdentity = false,
            isTorEncrypted = false,
            backendType = backendType
        )
        return Result.success(url)
    }

    override suspend fun stop() {
        _state.value = OnionServiceState.Stopped
    }

    override suspend fun rotateIdentity(
        context: Context,
        localTargetPort: Int
    ): Result<String> = start(context, localTargetPort, persistentIdentity = false)

    override fun wipe(context: Context) {
        _state.value = OnionServiceState.Stopped
    }
}
