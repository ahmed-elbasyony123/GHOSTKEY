package com.ghostkey.relay.service

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.ghostkey.relay.BuildConfig
import com.ghostkey.relay.R
import com.ghostkey.relay.server.LoopbackRelayServer
import com.ghostkey.relay.server.RamMailboxStore
import com.ghostkey.relay.server.RelayConfig
import com.ghostkey.relay.server.RelayTelemetrySnapshot
import com.ghostkey.relay.tor.ArtiOnionServiceBackend
import com.ghostkey.relay.tor.LoopbackOnlyBackend
import com.ghostkey.relay.tor.OnionServiceBackend
import com.ghostkey.relay.tor.OnionServiceMode
import com.ghostkey.relay.tor.OnionServiceState
import com.ghostkey.relay.tor.OrbotLoopbackBridgeBackend
import com.ghostkey.relay.tor.TransportBackendType
import com.ghostkey.relay.ui.RelayActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Immutable UI-observable snapshot of the Ghost Relay service.
 * Strictly zero message contents or mailbox identifiers.
 */
data class RelayServiceSnapshot(
    val isRunning: Boolean = false,
    val mode: OnionServiceMode = OnionServiceMode.SPARE_DEVICE,
    val backendType: TransportBackendType = TransportBackendType.LOOPBACK_LOCAL,
    val transportState: OnionServiceState = OnionServiceState.Stopped,
    val localPort: Int = 0,
    val activeUrl: String? = null,
    val webUiEnabled: Boolean = false,
    val telemetry: RelayTelemetrySnapshot = RelayTelemetrySnapshot(
        queuedMessages = 0,
        totalRamBytes = 0L,
        maxRamBytes = RelayConfig().maxTotalBytes,
        activeDrops = 0,
        unclaimedDrops = 0,
        rendezvousSlots = 0,
        activeWsSockets = 0,
        uptimeMs = 0L,
        buildSha256 = BuildConfig.RELAY_BUILD_SHA256
    )
)

/**
 * Persistent Foreground Service (`specialUse` + `START_STICKY`) hosting the RAM-only Wire v2
 * loopback server and selected Tor v3 / Loopback transport backend.
 */
class RelayForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var server: LoopbackRelayServer? = null
    @Volatile private var activeBackend: OnionServiceBackend? = null
    private var startJob: Job? = null
    private var telemetryJob: Job? = null
    private var backendStateJob: Job? = null

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannel()

        when (intent?.action) {
            ACTION_STOP -> {
                shutdownRelay(wipeStore = true, preserveError = false)
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_ROTATE -> {
                serviceScope.launch {
                    val srv = server ?: return@launch
                    val backend = activeBackend ?: return@launch
                    val res = backend.rotateIdentity(applicationContext, srv.boundPort)
                    res.onSuccess { newUrl ->
                        updateNotification(newUrl, isTor = backend.backendType != TransportBackendType.LOOPBACK_LOCAL)
                    }
                }
                return START_STICKY
            }
        }

        val mode = intent?.getStringExtra(EXTRA_MODE)
            ?.let { runCatching { OnionServiceMode.valueOf(it) }.getOrNull() }
            ?: RelayPreferences.getMode(this)
        val backendType = intent?.getStringExtra(EXTRA_BACKEND)
            ?.let { runCatching { TransportBackendType.valueOf(it) }.getOrNull() }
            ?: RelayPreferences.getBackendType(this)
        val persistentId = intent?.getBooleanExtra(
            EXTRA_PERSISTENT_IDENTITY,
            RelayPreferences.isPersistentIdentity(this)
        ) ?: RelayPreferences.isPersistentIdentity(this)
        val orbotHost = intent?.getStringExtra(EXTRA_ORBOT_HOST)
            ?: RelayPreferences.getOrbotOnionHost(this)
        val webUiEnabled = intent?.getBooleanExtra(
            EXTRA_WEB_UI_ENABLED,
            RelayPreferences.isWebUiEnabled(this)
        ) ?: RelayPreferences.isWebUiEnabled(this)

        startForegroundWithNotification(
            statusLine = if (backendType == TransportBackendType.EMBEDDED_ARTI) {
                "Starting Tor v3 blind relay..."
            } else {
                "Starting RAM-only blind relay..."
            }
        )

        startOrRestartRelay(mode, backendType, persistentId, orbotHost, webUiEnabled)
        return START_STICKY
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            val srv = server ?: return
            serviceScope.launch {
                srv.store.trimUnclaimedMemory(srv.activeSubscribedDropIds())
                emitTelemetrySnapshot()
            }
        }
    }

    override fun onDestroy() {
        val preserveErr = _state.value.transportState is OnionServiceState.Error
        shutdownRelay(wipeStore = true, preserveError = preserveErr)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startOrRestartRelay(
        mode: OnionServiceMode,
        backendType: TransportBackendType,
        persistentIdentity: Boolean,
        orbotHost: String,
        webUiEnabled: Boolean
    ) {
        startJob?.cancel()
        startJob = serviceScope.launch {
            shutdownRelay(wipeStore = true)

            if (mode == OnionServiceMode.SPARE_DEVICE || isBatteryOptimizationExempt()) {
                acquirePowerAndWifiLocks()
            } else {
                releasePowerAndWifiLocks()
            }

            val config = buildMobileTunedConfig(webUiEnabled)
            val store = RamMailboxStore(config)
            val assetProvider: ((String) -> ByteArray?)? = if (webUiEnabled) {
                { assetName ->
                    runCatching {
                        applicationContext.assets.open("webui/$assetName").use { it.readBytes() }
                    }.getOrNull()
                }
            } else {
                null
            }
            val relayServer = LoopbackRelayServer(
                config = config,
                store = store,
                allowEphemeralFallback = true,
                webUiAssetProvider = assetProvider
            )

            val boundPort = try {
                relayServer.start()
            } catch (t: Throwable) {
                releasePowerAndWifiLocks()
                val errState = OnionServiceState.Error(
                    message = "Failed to bind 127.0.0.1 loopback server: ${t.message ?: t.javaClass.simpleName}",
                    backendType = backendType
                )
                _state.value = RelayServiceSnapshot(
                    isRunning = false,
                    mode = mode,
                    backendType = backendType,
                    transportState = errState,
                    localPort = 0,
                    activeUrl = null,
                    webUiEnabled = webUiEnabled,
                    telemetry = store.telemetrySnapshot(0)
                )
                stopForegroundCompat()
                stopSelf()
                return@launch
            }

            server = relayServer
            val backend = createBackend(backendType)
            activeBackend = backend

            _state.value = RelayServiceSnapshot(
                isRunning = true,
                mode = mode,
                backendType = backendType,
                transportState = OnionServiceState.Bootstrapping(10, backendType, "Loopback ready"),
                localPort = boundPort,
                activeUrl = null,
                webUiEnabled = webUiEnabled,
                telemetry = relayServer.telemetrySnapshot()
            )

            backendStateJob?.cancel()
            backendStateJob = serviceScope.launch {
                backend.state.collect { transportState ->
                    val current = _state.value
                    val url = (transportState as? OnionServiceState.Running)?.publicUrl
                    _state.value = current.copy(
                        isRunning = transportState !is OnionServiceState.Stopped &&
                            transportState !is OnionServiceState.Error,
                        transportState = transportState,
                        activeUrl = url
                    )
                    when (transportState) {
                        is OnionServiceState.Running -> {
                            updateNotification(
                                url = transportState.publicUrl,
                                isTor = transportState.isTorEncrypted
                            )
                        }
                        is OnionServiceState.Bootstrapping -> {
                            startForegroundWithNotification(
                                "Bootstrapping Tor v3 (${transportState.progressPercent}%)"
                            )
                        }
                        is OnionServiceState.Error -> {
                            startForegroundWithNotification("Relay paused — check configuration")
                        }
                        OnionServiceState.Stopped -> Unit
                    }
                }
            }

            val result = backend.start(
                context = applicationContext,
                localTargetPort = boundPort,
                persistentIdentity = persistentIdentity,
                configuredOnionHost = orbotHost
            )

            if (result.isFailure) {
                // Keep error state visible in UI while cleanly stopping server & releasing locks
                shutdownRelay(wipeStore = true, preserveError = true)
                stopForegroundCompat()
                stopSelf()
                return@launch
            }

            telemetryJob?.cancel()
            telemetryJob = serviceScope.launch {
                while (isActive && server != null) {
                    emitTelemetrySnapshot()
                    delay(1_000L)
                }
            }
        }
    }

    private fun emitTelemetrySnapshot() {
        val srv = server ?: return
        val current = _state.value
        _state.value = current.copy(telemetry = srv.telemetrySnapshot())
    }

    private fun shutdownRelay(wipeStore: Boolean, preserveError: Boolean = false) {
        telemetryJob?.cancel()
        telemetryJob = null
        backendStateJob?.cancel()
        backendStateJob = null

        val backend = activeBackend
        activeBackend = null
        if (backend != null) {
            runCatching {
                kotlinx.coroutines.runBlocking { backend.stop() }
            }
        }

        val srv = server
        server = null
        if (srv != null) {
            runCatching { srv.stop(wipeStore = wipeStore) }
        }

        releasePowerAndWifiLocks()

        val prev = _state.value
        val preservedError = if (preserveError) prev.transportState as? OnionServiceState.Error else null
        _state.value = RelayServiceSnapshot(
            isRunning = false,
            mode = prev.mode,
            backendType = prev.backendType,
            transportState = preservedError ?: OnionServiceState.Stopped,
            localPort = 0,
            activeUrl = null,
            webUiEnabled = false,
            telemetry = RelayTelemetrySnapshot(
                queuedMessages = 0,
                totalRamBytes = 0L,
                maxRamBytes = prev.telemetry.maxRamBytes,
                activeDrops = 0,
                unclaimedDrops = 0,
                rendezvousSlots = 0,
                activeWsSockets = 0,
                uptimeMs = 0L,
                buildSha256 = BuildConfig.RELAY_BUILD_SHA256
            )
        )
    }

    private fun createBackend(type: TransportBackendType): OnionServiceBackend = when (type) {
        TransportBackendType.EMBEDDED_ARTI -> ArtiOnionServiceBackend()
        TransportBackendType.ORBOT_TOR_BRIDGE -> OrbotLoopbackBridgeBackend()
        TransportBackendType.LOOPBACK_LOCAL -> LoopbackOnlyBackend()
    }

    private fun buildMobileTunedConfig(webUiEnabled: Boolean): RelayConfig {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memoryClassBytes = (am?.memoryClass ?: 256).toLong() * 1024L * 1024L
        val safeQuarterHeap = (memoryClassBytes / 4L).coerceIn(16L * 1024L * 1024L, 64L * 1024L * 1024L)
        return RelayConfig(
            maxTotalBytes = safeQuarterHeap,
            webUiEnabled = webUiEnabled,
            buildSha256 = BuildConfig.RELAY_BUILD_SHA256,
            webUiSha256 = BuildConfig.RELAY_WEB_UI_SHA256
        )
    }

    private fun isBatteryOptimizationExempt(): Boolean {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(packageName)
    }

    @Suppress("DEPRECATION")
    private fun acquirePowerAndWifiLocks() {
        try {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)?.apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire()
            }
        } catch (_: Throwable) {
            // WakeLock acquisition is best-effort
        }

        try {
            if (wifiLock == null) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                val lockMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm?.createWifiLock(lockMode, WIFI_LOCK_TAG)?.apply {
                    setReferenceCounted(false)
                }
            }
            if (wifiLock?.isHeld == false) {
                wifiLock?.acquire()
            }
        } catch (_: Throwable) {
            // WifiLock acquisition is best-effort
        }
    }

    private fun releasePowerAndWifiLocks() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Throwable) {}
        wakeLock = null

        try {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        } catch (_: Throwable) {}
        wifiLock = null
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val existing = nm.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_SECRET
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun startForegroundWithNotification(statusLine: String) {
        val notif = buildNotification(statusLine)
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notif, fgsType)
    }

    private fun updateNotification(url: String, isTor: Boolean) {
        val label = if (isTor) "Tor v3 blind relay live (RAM-only)" else "Local loopback relay live"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(label))
    }

    private fun buildNotification(statusLine: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, RelayActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, RelayForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_relay_notif)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(statusLine)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.notif_stop_action), stopIntent)
            .build()
    }

    private fun stopForegroundCompat() {
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
    }

    companion object {
        private const val CHANNEL_ID = "ghost_relay_service"
        private const val NOTIFICATION_ID = 4720
        private const val WAKE_LOCK_TAG = "GhostRelay:RelayCpuLock"
        private const val WIFI_LOCK_TAG = "GhostRelay:RelayWifiLock"

        const val ACTION_START = "com.ghostkey.relay.action.START"
        const val ACTION_STOP = "com.ghostkey.relay.action.STOP"
        const val ACTION_ROTATE = "com.ghostkey.relay.action.ROTATE"

        const val EXTRA_MODE = "extra_mode"
        const val EXTRA_BACKEND = "extra_backend"
        const val EXTRA_PERSISTENT_IDENTITY = "extra_persistent_identity"
        const val EXTRA_ORBOT_HOST = "extra_orbot_host"
        const val EXTRA_WEB_UI_ENABLED = "extra_web_ui_enabled"

        private val _state = MutableStateFlow(RelayServiceSnapshot())
        val state: StateFlow<RelayServiceSnapshot> = _state.asStateFlow()

        fun startRelay(
            context: Context,
            mode: OnionServiceMode,
            backendType: TransportBackendType,
            persistentIdentity: Boolean,
            orbotOnionHost: String = "",
            webUiEnabled: Boolean = RelayPreferences.isWebUiEnabled(context)
        ) {
            val intent = Intent(context, RelayForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_MODE, mode.name)
                putExtra(EXTRA_BACKEND, backendType.name)
                putExtra(EXTRA_PERSISTENT_IDENTITY, persistentIdentity)
                putExtra(EXTRA_ORBOT_HOST, orbotOnionHost)
                putExtra(EXTRA_WEB_UI_ENABLED, webUiEnabled)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopRelay(context: Context) {
            val intent = Intent(context, RelayForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.startService(intent)
            }.onFailure {
                context.stopService(Intent(context, RelayForegroundService::class.java))
            }
        }

        fun clearError() {
            val current = _state.value
            if (current.transportState is OnionServiceState.Error) {
                _state.value = current.copy(transportState = OnionServiceState.Stopped)
            }
        }

        fun rotateIdentity(context: Context) {
            val intent = Intent(context, RelayForegroundService::class.java).apply {
                action = ACTION_ROTATE
            }
            runCatching { context.startService(intent) }
        }
    }
}
