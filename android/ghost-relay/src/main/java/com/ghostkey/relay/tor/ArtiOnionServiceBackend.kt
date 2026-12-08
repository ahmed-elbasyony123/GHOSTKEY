package com.ghostkey.relay.tor

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Embedded Rust Arti Tor v3 Hidden Service backend (`libarti_relay.so`).
 *
 * Gracefully reports unavailability if `libarti_relay.so` is not compiled into the APK yet,
 * preventing crashes while allowing instant switching to Orbot Bridge or Local Loopback.
 */
class ArtiOnionServiceBackend : OnionServiceBackend {

    override val backendType: TransportBackendType = TransportBackendType.EMBEDDED_ARTI

    private val _state = MutableStateFlow<OnionServiceState>(OnionServiceState.Stopped)
    override val state: StateFlow<OnionServiceState> = _state.asStateFlow()

    override suspend fun start(
        context: Context,
        localTargetPort: Int,
        persistentIdentity: Boolean,
        configuredOnionHost: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!ArtiRelayNative.isNativeLibraryAvailable) {
            val reason = "Embedded Arti onion-service native library (libarti_relay.so) is not bundled in this APK. Switch to Tor / Orbot Bridge or Local Loopback."
            _state.value = OnionServiceState.Error(reason, backendType)
            return@withContext Result.failure(IllegalStateException(reason))
        }

        val stateDir = File(context.filesDir, STATE_DIR_NAME).apply { mkdirs() }
        val cacheDir = File(context.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
        if (!persistentIdentity) {
            File(stateDir, KEYSTORE_DIR_NAME).deleteRecursively()
        }
        cleanStaleLocks(stateDir)
        cleanStaleLocks(cacheDir)

        _state.value = OnionServiceState.Bootstrapping(5, backendType, "Initializing Arti Tor v3")

        val rc = try {
            ArtiRelayNative.startRelayNative(
                stateDir = stateDir.absolutePath,
                cacheDir = cacheDir.absolutePath,
                targetPort = localTargetPort,
                persistentIdentity = persistentIdentity
            )
        } catch (t: Throwable) {
            val msg = "Embedded Arti startup error: ${t.message ?: t.javaClass.simpleName}"
            _state.value = OnionServiceState.Error(msg, backendType)
            return@withContext Result.failure(IllegalStateException(msg, t))
        }

        if (rc != 0) {
            val detail = runCatching { ArtiRelayNative.getLastErrorNative() }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: "Arti start failed (code $rc)"
            _state.value = OnionServiceState.Error(detail, backendType)
            return@withContext Result.failure(IllegalStateException(detail))
        }

        val deadlineMs = System.currentTimeMillis() + BOOTSTRAP_TIMEOUT_MS
        while (System.currentTimeMillis() < deadlineMs) {
            val progress = runCatching { ArtiRelayNative.getBootstrapProgressNative() }
                .getOrDefault(-1)
            if (progress < 0) {
                val err = runCatching { ArtiRelayNative.getLastErrorNative() }.getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: "Arti Tor bootstrap failed"
                _state.value = OnionServiceState.Error(err, backendType)
                return@withContext Result.failure(IllegalStateException(err))
            }

            val rawHost = runCatching { ArtiRelayNative.getOnionHostnameNative() }.getOrNull()
            val normalizedHost = OrbotLoopbackBridgeBackend.normalizeV3OnionHost(rawHost)
            if (progress >= 100 && normalizedHost != null) {
                val url = "http://$normalizedHost"
                _state.value = OnionServiceState.Running(
                    publicUrl = url,
                    localTargetPort = localTargetPort,
                    isPersistentIdentity = persistentIdentity,
                    isTorEncrypted = true,
                    backendType = backendType
                )
                return@withContext Result.success(url)
            }

            val clamped = progress.coerceIn(5, 99)
            val detail = if (normalizedHost != null) {
                "Publishing Tor v3 descriptor"
            } else {
                "Bootstrapping Tor circuits"
            }
            _state.value = OnionServiceState.Bootstrapping(clamped, backendType, detail)
            delay(POLL_INTERVAL_MS)
        }

        stop()
        val timeoutMsg = "Timed out bootstrapping Embedded Arti Tor v3 service"
        _state.value = OnionServiceState.Error(timeoutMsg, backendType)
        Result.failure(IllegalStateException(timeoutMsg))
    }

    override suspend fun stop() = withContext(Dispatchers.IO) {
        if (ArtiRelayNative.isNativeLibraryAvailable) {
            runCatching { ArtiRelayNative.stopRelayNative() }
        }
        _state.value = OnionServiceState.Stopped
    }

    override suspend fun rotateIdentity(
        context: Context,
        localTargetPort: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        stop()
        File(File(context.filesDir, STATE_DIR_NAME), KEYSTORE_DIR_NAME).deleteRecursively()
        start(
            context = context,
            localTargetPort = localTargetPort,
            persistentIdentity = true
        )
    }

    override fun wipe(context: Context) {
        if (ArtiRelayNative.isNativeLibraryAvailable) {
            runCatching { ArtiRelayNative.stopRelayNative() }
        }
        File(context.filesDir, STATE_DIR_NAME).deleteRecursively()
        File(context.cacheDir, CACHE_DIR_NAME).deleteRecursively()
        _state.value = OnionServiceState.Stopped
    }

    private fun cleanStaleLocks(dir: File) {
        dir.walkTopDown()
            .filter { it.isFile && (it.name.endsWith(".lock") || it.name == "lock") }
            .forEach { runCatching { it.delete() } }
    }

    companion object {
        private const val STATE_DIR_NAME = "arti_relay_state"
        private const val CACHE_DIR_NAME = "arti_relay_cache"
        private const val KEYSTORE_DIR_NAME = "keystore"
        private const val BOOTSTRAP_TIMEOUT_MS = 120_000L
        private const val POLL_INTERVAL_MS = 400L
    }
}
