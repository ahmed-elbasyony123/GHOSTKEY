package com.ghostkey.app.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.util.Log
import com.ghostkey.app.crypto.PgpKeyPairArmored
import com.ghostkey.app.data.GroupChat
import com.ghostkey.app.data.IdentityRepository
import com.ghostkey.app.util.GhostKeyUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.URI

internal data class TorNetworkParams(
    val relayServerUrl: String,
    val backupRelayUrl: String = "",
    val splitRoutingEnabled: Boolean = false,
    val useTorSocks: Boolean,
    val keys: PgpKeyPairArmored?,
    val groups: List<GroupChat>,
    val offlineBleMeshEnabled: Boolean,
    val offlineWifiDirectEnabled: Boolean
)

/**
 * Coordinates embedded Arti Tor, Orbot SOCKS5 fallback, offline mesh startup,
 * and live relay mailbox subscriptions cleanly outside [com.ghostkey.app.MainViewModel].
 */
internal class TorConnectionCoordinator(
    private val appContext: Context,
    private val scope: CoroutineScope,
    private val transport: GhostTransport,
    private val identityRepo: IdentityRepository,
    initialSocksPort: Int,
    private val getParams: () -> TorNetworkParams,
    private val onArtiState: (ArtiTorState) -> Unit,
    private val onRelayState: (RelayStatus, String?) -> Unit,
    private val onRelayMessage: (EncryptedMessageRecord) -> Unit,
    private val onRelayConnected: () -> Unit
) {
    private var socksPort: Int = initialSocksPort
    private var orbotWatcher: OrbotPortWatcher? = null
    private var artiRetryCount: Int = 0
    private var latestArtiState: ArtiTorState = ArtiTorState.Idle
    private var connectivityCallback: ConnectivityManager.NetworkCallback? = null
    private val networkCallbackLock = Any()
    private var lastNetworkHandle: Long? = null
    private var networkLost: Boolean = false
    private var networkRecoveryJob: Job? = null

    private fun isOnionHost(rawUrl: String): Boolean {
        val clean = GhostKeyUtils.sanitizeRelayUrl(rawUrl)
        if (clean.isBlank()) return false
        val host = runCatching { URI(clean).host?.trim()?.trimEnd('.')?.lowercase() }.getOrNull() ?: return false
        return host == "onion" || host.endsWith(".onion")
    }

    fun requiresTor(useTor: Boolean, relayUrl: String, backupRelayUrl: String = ""): Boolean {
        val cleanPrimary = relayUrl.trim()
        val cleanBackup = backupRelayUrl.trim()
        if (isOnionHost(cleanPrimary) || isOnionHost(cleanBackup)) {
            return true
        }
        val configured = listOf(cleanPrimary, cleanBackup).filter { it.isNotEmpty() }
        if (configured.isNotEmpty() && configured.all { RelayImportParser.isLoopbackUrl(it) }) {
            return false
        }
        return useTor
    }

    fun start() {
        applyNetworkConfig()
        registerNetworkCallback()
        if (ArtiTorManager.isAvailable) {
            scope.launch {
                ArtiTorManager.state.collect { state ->
                    latestArtiState = state
                    onArtiState(state)
                    handleArtiStateChange(state)
                }
            }
            ensureTorEngineRunning()
        } else {
            startOrbotWatcher()
        }
    }

    private suspend fun handleArtiStateChange(state: ArtiTorState) {
        when (state) {
            is ArtiTorState.Starting -> {
                stopOrbotWatcher()
                if (state.progress == 0 && state.socksPort == 0) {
                    NetworkDiagnostics.record("TorCoord", "Arti starting; holding relay state at BUILDING_CIRCUIT")
                }
                onRelayState(RelayStatus.BUILDING_CIRCUIT, null)
                if (state.socksPort > 0 && socksPort != state.socksPort) {
                    socksPort = state.socksPort
                    applyNetworkConfig()
                }
            }
            is ArtiTorState.Connected -> {
                stopOrbotWatcher()
                artiRetryCount = 0
                socksPort = state.socksPort
                applyNetworkConfig()
                val params = getParams()
                val keys = params.keys
                if (keys != null) {
                    val hasBackup = params.backupRelayUrl.isNotBlank() && params.backupRelayUrl != params.relayServerUrl
                    if (hasBackup) {
                        NetworkDiagnostics.record("TorCoord", "Arti connected; dual-relay redundancy ready, pre-warming backup")
                        scope.launch { transport.torClient.pingRelay(params.backupRelayUrl) }
                    } else {
                        NetworkDiagnostics.record("TorCoord", "Arti connected; opening relay mailbox")
                    }
                    connectToRelayMailbox(keys, params.groups, params.offlineBleMeshEnabled, params.offlineWifiDirectEnabled)
                } else if (params.relayServerUrl.isNotBlank()) {
                    // Pre-warm the .onion Rendezvous circuit & HTTP pool while waiting for PIN unlock or keygen
                    scope.launch {
                        transport.torClient.pingRelay(params.relayServerUrl)
                    }
                } else if (params.backupRelayUrl.isNotBlank()) {
                    scope.launch {
                        transport.torClient.pingRelay(params.backupRelayUrl)
                    }
                }
            }
            is ArtiTorState.Error -> {
                Log.w("GhostKey", "Arti Tor error: ${state.message}, retrying or falling back to Orbot")
                NetworkDiagnostics.record("TorCoord", "Arti error (retry=$artiRetryCount): ${state.message}")
                onRelayState(RelayStatus.BUILDING_CIRCUIT, state.message)
                delay(1_500)
                val params = getParams()
                if (artiRetryCount < 2 && requiresTor(params.useTorSocks, params.relayServerUrl, params.backupRelayUrl)) {
                    artiRetryCount++
                    ArtiTorManager.start(appContext)
                } else {
                    NetworkDiagnostics.record("TorCoord", "Switching to OrbotPortWatcher fallback")
                    startOrbotWatcher()
                }
            }
            is ArtiTorState.Idle -> Unit
        }
    }

    fun applyNetworkConfig() {
        val params = getParams()
        transport.torClient.updateConfig(
            url = params.relayServerUrl,
            useTor = params.useTorSocks,
            socksPort = socksPort,
            backupUrl = params.backupRelayUrl,
            splitRouting = params.splitRoutingEnabled
        )
    }

    fun ensureTorEngineRunning(forceTor: Boolean = false) {
        val params = getParams()
        val needed = forceTor || requiresTor(params.useTorSocks, params.relayServerUrl, params.backupRelayUrl)
        if (ArtiTorManager.isAvailable) {
            if (needed && (latestArtiState is ArtiTorState.Idle || latestArtiState is ArtiTorState.Error)) {
                artiRetryCount = 0
                ArtiTorManager.start(appContext)
            } else if (!needed && latestArtiState !is ArtiTorState.Idle) {
                ArtiTorManager.stop()
            }
        } else if (needed) {
            startOrbotWatcher()
        }
    }

    fun isNetworkConfigChanged(
        cleanUrl: String,
        effectiveTor: Boolean,
        cleanBackupUrl: String = transport.torClient.backupServerBaseUrl,
        splitRouting: Boolean = transport.torClient.splitRoutingEnabled
    ): Boolean =
        cleanUrl != transport.torClient.serverBaseUrl ||
            cleanBackupUrl != transport.torClient.backupServerBaseUrl ||
            splitRouting != transport.torClient.splitRoutingEnabled ||
            effectiveTor != transport.torClient.useTorProxy ||
            socksPort != transport.torClient.torSocksPort

    /**
     * Connects to the relay mailbox immediately, or defers until the embedded Arti circuit finishes
     * bootstrapping while bringing up configured offline transports.
     */
    fun connectOrAwaitTor(
        keys: PgpKeyPairArmored,
        groups: List<GroupChat>,
        enableBle: Boolean,
        enableWifiDirect: Boolean
    ) {
        val params = getParams()
        val needTor = requiresTor(params.useTorSocks, params.relayServerUrl, params.backupRelayUrl)
        val liveArti = ArtiTorManager.state.value
        if (needTor && ArtiTorManager.isAvailable && liveArti !is ArtiTorState.Connected) {
            onRelayState(RelayStatus.BUILDING_CIRCUIT, null)
            transport.startOfflineMesh(keys.dropId, enableBle = enableBle, enableWifiDirect = enableWifiDirect)
        } else {
            if (liveArti is ArtiTorState.Connected && socksPort != liveArti.socksPort) {
                socksPort = liveArti.socksPort
                applyNetworkConfig()
            }
            connectToRelayMailbox(keys, groups, enableBle, enableWifiDirect)
        }
    }

    /** Called when returning to foreground or unlocking PIN so stalled backoff / idle Tor recovers immediately. */
    fun ensureConnectedOnResume() {
        applyNetworkConfig()
        ensureTorEngineRunning()
        val params = getParams()
        val keys = params.keys ?: return
        if (params.relayServerUrl.isBlank() && params.backupRelayUrl.isBlank()) return
        val needTor = requiresTor(params.useTorSocks, params.relayServerUrl, params.backupRelayUrl)
        val liveArti = ArtiTorManager.state.value
        if (!needTor || !ArtiTorManager.isAvailable || liveArti is ArtiTorState.Connected) {
            if (liveArti is ArtiTorState.Connected && socksPort != liveArti.socksPort) {
                socksPort = liveArti.socksPort
                applyNetworkConfig()
            }
            if (transport.torClient.isLiveSubscribed) {
                transport.torClient.reconnectNow()
            } else {
                connectToRelayMailbox(keys, params.groups, params.offlineBleMeshEnabled, params.offlineWifiDirectEnabled)
            }
        }
    }

    private fun connectToRelayMailbox(
        keys: PgpKeyPairArmored,
        groups: List<GroupChat>,
        enableBle: Boolean,
        enableWifiDirect: Boolean
    ) {
        transport.startOfflineMesh(keys.dropId, enableBle = enableBle, enableWifiDirect = enableWifiDirect)
        transport.torClient.subscribeLive(
            dropId = keys.dropId,
            readToken = keys.readToken,
            onMessageReceived = onRelayMessage,
            onStatusChanged = { status ->
                transport.onRelayStatusChanged(status)
                val detail = if (status == RelayStatus.CONNECTED) null else transport.torClient.lastConnectionError
                onRelayState(status, detail)
                if (status == RelayStatus.CONNECTED) onRelayConnected()
            }
        )
        // Group messages are delivered via signed per-member PGP fanout to each member's private
        // mailbox; do not subscribe to legacy shared unsigned group mailboxes.
    }

    fun addSubscription(groupDropId: String, groupReadToken: String) {
        transport.torClient.addSubscription(groupDropId, groupReadToken)
    }

    private fun startOrbotWatcher() {
        if (orbotWatcher != null) return
        orbotWatcher = OrbotPortWatcher(appContext) { port ->
            scope.launch {
                val arti = ArtiTorManager.state.value
                if (arti is ArtiTorState.Starting || arti is ArtiTorState.Connected) return@launch
                val changed = socksPort != port
                if (changed) {
                    NetworkDiagnostics.record("TorCoord", "Orbot SOCKS5 detected on port $port")
                }
                socksPort = port
                applyNetworkConfig()
                if (changed) {
                    val params = getParams()
                    params.keys?.let {
                        connectToRelayMailbox(it, params.groups, params.offlineBleMeshEnabled, params.offlineWifiDirectEnabled)
                    }
                }
            }
        }.also { it.start() }
    }

    private fun stopOrbotWatcher() {
        orbotWatcher?.stop()
        orbotWatcher = null
    }

    private fun registerNetworkCallback() {
        if (connectivityCallback != null) return
        val cm = runCatching {
            appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        }.getOrNull() ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val handle = runCatching { network.networkHandle }.getOrNull()
                synchronized(networkCallbackLock) {
                    if (!networkLost && lastNetworkHandle == null) {
                        lastNetworkHandle = handle
                        return
                    }
                    if (!networkLost && handle != null && handle == lastNetworkHandle) {
                        return
                    }
                    lastNetworkHandle = handle
                    networkLost = false
                    networkRecoveryJob?.cancel()
                    networkRecoveryJob = scope.launch {
                        delay(300L)
                        NetworkDiagnostics.record("TorCoord", "Network changed/restored; accelerating reconnect")
                        ensureConnectedOnResume()
                    }
                }
            }

            override fun onLost(network: Network) {
                val handle = runCatching { network.networkHandle }.getOrNull()
                synchronized(networkCallbackLock) {
                    if (lastNetworkHandle == null || handle == null || handle == lastNetworkHandle) {
                        networkLost = true
                        NetworkDiagnostics.record("TorCoord", "Active network lost")
                    }
                }
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(callback)
            connectivityCallback = callback
        }
    }

    fun stop() {
        synchronized(networkCallbackLock) {
            networkRecoveryJob?.cancel()
            networkRecoveryJob = null
        }
        connectivityCallback?.let { cb ->
            runCatching {
                val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                cm?.unregisterNetworkCallback(cb)
            }
        }
        connectivityCallback = null
        ArtiTorManager.stop()
        stopOrbotWatcher()
    }
}
