package com.ghostkey.app.net

import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

sealed class ArtiTorState {
    object Idle : ArtiTorState()
    data class Starting(val progress: Int, val socksPort: Int = 0) : ArtiTorState()
    data class Connected(val socksPort: Int) : ArtiTorState()
    data class Error(val message: String) : ArtiTorState()
}

/**
 * Manages the embedded Arti Tor client (The Tor Project official Rust engine).
 * Runs completely in-process; eliminates dependency on external apps like Orbot.
 */
object ArtiTorManager {

    private val _state = MutableStateFlow<ArtiTorState>(ArtiTorState.Idle)
    val state: StateFlow<ArtiTorState> = _state.asStateFlow()

    @Volatile private var activePort: Int = 0
    @Volatile private var socksSecret: String? = null
    @Volatile var lastBootstrapStage: String = "idle"
        private set
    @Volatile var lastBootstrapDurationMs: Long = 0L
        private set
    @Volatile var lastNativeError: String? = null
        private set
    @Volatile var cacheDirLocation: String = "noBackupFilesDir/arti_cache"
        private set
    @Volatile var cachedFilesCount: Int = 0
        private set
    private var progressJob: Job? = null
    private var stopJob: Job? = null
    private var isLibraryLoaded = false
    private val artiScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val lifecycleMutex = Mutex()

    init {
        try {
            System.loadLibrary("arti_mobile")
            isLibraryLoaded = true
        } catch (t: Throwable) {
            android.util.Log.e("GhostKey-Arti", "Could not load libarti_mobile.so: ${t.message}", t)
            isLibraryLoaded = false
        }
    }

    val isAvailable: Boolean get() = isLibraryLoaded
    val currentSocksPort: Int get() = activePort
    fun currentSocksSecret(): String? = socksSecret

    private fun safeGetBootstrapStage(): String = try {
        getBootstrapStageNative()?.trim().orEmpty()
    } catch (_: Throwable) {
        ""
    }

    private fun countFilesRecursively(dir: File): Int {
        if (!dir.exists()) return 0
        var count = 0
        dir.walkTopDown().forEach { if (it.isFile) count++ }
        return count
    }

    @Synchronized
    fun start(context: Context): Boolean {
        if (!isLibraryLoaded) {
            lastNativeError = "Arti native library (libarti_mobile.so) not present"
            lastBootstrapStage = "unavailable"
            NetworkDiagnostics.record("Arti", "Native library missing")
            _state.value = ArtiTorState.Error("Arti native library (libarti_mobile.so) not present")
            return false
        }

        if (activePort > 0) {
            val currentState = _state.value
            if (currentState is ArtiTorState.Connected || currentState is ArtiTorState.Starting) {
                return true
            }
        }

        val stateDirFile = File(context.filesDir, "arti_state").apply { mkdirs() }
        val cacheDirFile = File(context.noBackupFilesDir, "arti_cache")
        val legacyCacheDir = File(context.cacheDir, "arti_cache")
        if (!cacheDirFile.exists() && legacyCacheDir.exists()) {
            try {
                legacyCacheDir.renameTo(cacheDirFile)
            } catch (_: Throwable) {}
        }
        cacheDirFile.mkdirs()

        // Clean any stale locks left behind from previous crashes or force stops
        try {
            File(stateDirFile, "state.lock").delete()
            File(cacheDirFile, "cache.lock").delete()
        } catch (_: Throwable) {}

        cacheDirLocation = "noBackupFilesDir/arti_cache"
        cachedFilesCount = countFilesRecursively(cacheDirFile)
        lastNativeError = null
        lastBootstrapStage = "starting"

        val stateDir = stateDirFile.absolutePath
        val cacheDir = cacheDirFile.absolutePath
        val priorStop = stopJob

        NetworkDiagnostics.record("Arti", "Starting embedded Tor (cachedFiles=$cachedFilesCount)")
        _state.value = ArtiTorState.Starting(0, socksPort = 0)

        // Run startNative asynchronously on background IO dispatcher, serialized after any in-flight stopNative()
        progressJob?.cancel()
        progressJob = artiScope.launch {
            val startElapsed = System.currentTimeMillis()
            priorStop?.join()
            val port = lifecycleMutex.withLock {
                try {
                    startNative(stateDir, cacheDir)
                } catch (t: Throwable) {
                    android.util.Log.e("GhostKey-Arti", "startNative threw exception: ${t.message}", t)
                    -1
                }
            }

            if (port <= 0) {
                val nativeErr = try { getLastErrorNative() } catch (_: Throwable) { null }
                val detail = if (!nativeErr.isNullOrBlank()) ": $nativeErr" else ""
                lastNativeError = nativeErr ?: "Failed to bind SOCKS5 listener"
                lastBootstrapStage = "bind_failed"
                NetworkDiagnostics.record("Arti", "Failed to bind SOCKS5$detail")
                _state.value = ArtiTorState.Error("Failed to bind Arti local SOCKS5 proxy$detail")
                activePort = 0
                socksSecret = null
                return@launch
            }

            socksSecret = try { getSocksSecretNative() } catch (_: Throwable) { null }
            activePort = port
            _state.value = ArtiTorState.Starting(0, socksPort = port)

            // Poll bootstrap progress until 100% or timeout. Do NOT declare connected at 40%.
            var elapsedMs = 0L
            var lastRecordedProgress = -1
            while (isActive) {
                val progress = try {
                    getBootstrapProgressNative()
                } catch (_: Throwable) {
                    -1
                }
                val stage = safeGetBootstrapStage()
                if (stage.isNotBlank() && stage != lastBootstrapStage) {
                    lastBootstrapStage = stage
                    if (progress != lastRecordedProgress) {
                        lastRecordedProgress = progress
                        NetworkDiagnostics.record("Arti", "Bootstrap $progress%: $stage")
                    }
                }

                if (progress >= 100) {
                    lastBootstrapDurationMs = (System.currentTimeMillis() - startElapsed).coerceAtLeast(1L)
                    lastNativeError = null
                    lastBootstrapStage = "ready (100%)"
                    cachedFilesCount = countFilesRecursively(cacheDirFile)
                    NetworkDiagnostics.record("Arti", "Bootstrapped 100% in ${lastBootstrapDurationMs}ms")
                    _state.value = ArtiTorState.Connected(port)
                    break
                } else if (progress < 0) {
                    val nativeErr = try { getLastErrorNative() } catch (_: Throwable) { null }?.takeIf { it.isNotBlank() }
                    lastNativeError = nativeErr
                    lastBootstrapStage = "failed ($stage)".trim()
                    NetworkDiagnostics.record("Arti", "Bootstrap failed: ${nativeErr ?: "native engine error"}")
                    lifecycleMutex.withLock {
                        try { stopNative() } catch (_: Throwable) {}
                    }
                    activePort = 0
                    socksSecret = null
                    _state.value = ArtiTorState.Error(nativeErr ?: "Arti Tor circuit bootstrap failed in native engine")
                    break
                } else {
                    val current = _state.value
                    if (current !is ArtiTorState.Connected) {
                        _state.value = ArtiTorState.Starting(progress, socksPort = port)
                    }
                }
                delay(150)
                elapsedMs += 150
                // Wait up to 75s for cold cellular consensus; require 100% bootstrap
                if (elapsedMs >= 75_000L) {
                    val nativeErr = try { getLastErrorNative() } catch (_: Throwable) { null }?.takeIf { it.isNotBlank() }
                    val stageNote = lastBootstrapStage.takeIf { it.isNotBlank() } ?: "progress=$progress%"
                    val timeoutSummary = buildString {
                        append("Tor circuit bootstrap timed out at $progress% ($stageNote)")
                        if (nativeErr != null) append(" [$nativeErr]")
                    }
                    lastNativeError = nativeErr ?: timeoutSummary
                    lastBootstrapStage = "timed_out ($progress%)"
                    android.util.Log.e("GhostKey-Arti", timeoutSummary)
                    NetworkDiagnostics.record("Arti", timeoutSummary)
                    lifecycleMutex.withLock {
                        try { stopNative() } catch (_: Throwable) {}
                    }
                    activePort = 0
                    socksSecret = null
                    _state.value = ArtiTorState.Error(timeoutSummary)
                    break
                }
            }
        }

        return true
    }

    @Synchronized
    fun stop() {
        progressJob?.cancel()
        progressJob = null
        if (isLibraryLoaded) {
            // Run stopNative asynchronously on background IO dispatcher to avoid blocking UI thread / ANR
            stopJob = artiScope.launch {
                lifecycleMutex.withLock {
                    try {
                        stopNative()
                    } catch (t: Throwable) {
                        android.util.Log.e("GhostKey-Arti", "Error stopping native Arti engine: ${t.message}", t)
                    }
                }
            }
        }
        activePort = 0
        socksSecret = null
        lastBootstrapStage = "idle"
        _state.value = ArtiTorState.Idle
    }

    /**
     * Panic Wipe / Zero-Disk compliance:
     * Completely stops Arti Tor, joins in-flight lifecycle jobs, and deletes arti_state and arti_cache.
     */
    @Synchronized
    fun wipe(context: Context) {
        val pj = progressJob
        progressJob = null
        val sj = stopJob
        stopJob = null
        pj?.cancel()

        if (isLibraryLoaded) {
            // Signal shutdown immediately to wake any in-flight startNative(), then serialize under lifecycleMutex
            try {
                stopNative()
            } catch (t: Throwable) {
                android.util.Log.e("GhostKey-Arti", "Error stopping native Arti during wipe: ${t.message}", t)
            }
            runBlocking(Dispatchers.IO) {
                try { pj?.join() } catch (_: Throwable) {}
                try { sj?.join() } catch (_: Throwable) {}
                lifecycleMutex.withLock {
                    try {
                        stopNative()
                    } catch (_: Throwable) {}
                }
            }
        }
        activePort = 0
        socksSecret = null
        lastBootstrapStage = "idle"
        lastBootstrapDurationMs = 0L
        lastNativeError = null
        cachedFilesCount = 0
        NetworkDiagnostics.clear()
        _state.value = ArtiTorState.Idle

        // Recursively delete state and cache directories
        try {
            val stateDirFile = File(context.filesDir, "arti_state")
            if (stateDirFile.exists()) {
                stateDirFile.deleteRecursively()
            }
        } catch (t: Throwable) {
            android.util.Log.e("GhostKey-Arti", "Failed to wipe arti_state: ${t.message}", t)
        }

        try {
            val noBackupCache = File(context.noBackupFilesDir, "arti_cache")
            if (noBackupCache.exists()) {
                noBackupCache.deleteRecursively()
            }
            val legacyCache = File(context.cacheDir, "arti_cache")
            if (legacyCache.exists()) {
                legacyCache.deleteRecursively()
            }
        } catch (t: Throwable) {
            android.util.Log.e("GhostKey-Arti", "Failed to wipe arti_cache: ${t.message}", t)
        }
    }

    // Native JNI functions implemented in Rust (rust/arti-mobile/src/lib.rs)
    private external fun startNative(stateDir: String, cacheDir: String): Int
    private external fun getBootstrapProgressNative(): Int
    private external fun getLastErrorNative(): String?
    private external fun getBootstrapStageNative(): String?
    private external fun getSocksSecretNative(): String?
    private external fun stopNative()
}
