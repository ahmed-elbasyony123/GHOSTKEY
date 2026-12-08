package com.ghostkey.relay.tor

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * External Tor / Orbot v3 Hidden Service bridge backend.
 *
 * Ghost Relay binds strictly to `127.0.0.1:<localTargetPort>`, while an external Orbot or Tor
 * daemon forwards Tor v3 hidden service virtual port `80` -> `127.0.0.1:<localTargetPort>`.
 */
class OrbotLoopbackBridgeBackend : OnionServiceBackend {

    override val backendType: TransportBackendType = TransportBackendType.ORBOT_TOR_BRIDGE

    private val _state = MutableStateFlow<OnionServiceState>(OnionServiceState.Stopped)
    override val state: StateFlow<OnionServiceState> = _state.asStateFlow()

    override suspend fun start(
        context: Context,
        localTargetPort: Int,
        persistentIdentity: Boolean,
        configuredOnionHost: String?
    ): Result<String> {
        val normalizedHost = normalizeV3OnionHost(configuredOnionHost)
        if (normalizedHost == null) {
            val msg = "Enter a valid 56-character Tor v3 .onion address configured in Orbot/Tor pointing to 127.0.0.1:$localTargetPort"
            _state.value = OnionServiceState.Error(msg, backendType)
            return Result.failure(IllegalArgumentException(msg))
        }

        val url = "http://$normalizedHost"
        _state.value = OnionServiceState.Running(
            publicUrl = url,
            localTargetPort = localTargetPort,
            isPersistentIdentity = true,
            isTorEncrypted = true,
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
    ): Result<String> {
        val msg = "Rotate the .onion hidden service inside Orbot / Tor, then paste the new address here."
        return Result.failure(UnsupportedOperationException(msg))
    }

    override fun wipe(context: Context) {
        _state.value = OnionServiceState.Stopped
    }

    companion object {
        private val V3_ONION_HOST_REGEX = Regex("^[a-z2-7]{56}\\.onion$")

        /**
         * Validates and normalizes a Tor v3 `.onion` hostname (accepting optional `http://` or
         * `https://` scheme prefix and trailing slash). Returns `null` if invalid.
         */
        fun normalizeV3OnionHost(raw: String?): String? {
            if (raw.isNullOrBlank()) return null
            var candidate = raw.trim().lowercase(Locale.US)
            if (candidate.startsWith("http://")) {
                candidate = candidate.removePrefix("http://")
            } else if (candidate.startsWith("https://")) {
                candidate = candidate.removePrefix("https://")
            }
            candidate = candidate.trimEnd('/')
            if (candidate.endsWith(":80")) {
                candidate = candidate.removeSuffix(":80")
            }
            return if (V3_ONION_HOST_REGEX.matches(candidate)) candidate else null
        }
    }
}
