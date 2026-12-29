package com.ghostkey.relay.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.ghostkey.relay.BuildConfig
import com.ghostkey.relay.service.RelayForegroundService
import com.ghostkey.relay.service.RelayPreferences
import com.ghostkey.relay.service.RelayScheduleConfig
import com.ghostkey.relay.service.RelayScheduler
import com.ghostkey.relay.service.RelayUiMode
import com.ghostkey.relay.tor.OnionServiceMode
import com.ghostkey.relay.tor.TransportBackendType

/**
 * Single-screen host activity for Ghost Relay (`com.ghostkey.relay`).
 *
 * Applies release screen hardening (`FLAG_SECURE`, `filterTouchesWhenObscured`, autofill opt-out),
 * battery optimization exemption flow, and 1-tap `ghostkey://relay?...` handoff to `:app`.
 */
class RelayActivity : ComponentActivity() {

    private var uiMode by mutableStateOf(RelayUiMode.SIMPLE)
    private var scheduleConfig by mutableStateOf(RelayScheduleConfig())
    private var selectedMode by mutableStateOf(OnionServiceMode.SPARE_DEVICE)
    private var selectedBackend by mutableStateOf(TransportBackendType.LOOPBACK_LOCAL)
    private var orbotOnionInput by mutableStateOf("")
    private var autoStartOnBoot by mutableStateOf(false)
    private var webUiEnabled by mutableStateOf(false)
    private var isBatteryExempt by mutableStateOf(false)
    private var isDarkTheme by mutableStateOf(true)
    private var languageCode by mutableStateOf("en")

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            // Proceed starting the foreground service regardless of notification grant
            launchRelayService()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (!BuildConfig.DEBUG) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
        }
        window.decorView.filterTouchesWhenObscured = true
        window.decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS

        uiMode = RelayPreferences.getUiMode(this)
        scheduleConfig = RelayPreferences.getSchedule(this)
        selectedMode = RelayPreferences.getMode(this)
        selectedBackend = RelayPreferences.getBackendType(this)
        orbotOnionInput = RelayPreferences.getOrbotOnionHost(this)
        autoStartOnBoot = RelayPreferences.isAutoStartOnBootEnabled(this)
        webUiEnabled = RelayPreferences.isWebUiEnabled(this)
        isDarkTheme = RelayPreferences.isDarkTheme(this)
        languageCode = RelayPreferences.getLanguageCode(this)
        isBatteryExempt = queryBatteryOptimizationExempt()

        if (scheduleConfig.enabled) {
            RelayScheduler.sync(this)
        }

        setContent {
            val snapshot by RelayForegroundService.state.collectAsState()

            RelayScreen(
                snapshot = snapshot,
                uiMode = uiMode,
                scheduleConfig = scheduleConfig,
                selectedMode = selectedMode,
                selectedBackend = selectedBackend,
                orbotOnionInput = orbotOnionInput,
                autoStartOnBoot = autoStartOnBoot,
                webUiEnabled = webUiEnabled,
                isBatteryExempt = isBatteryExempt,
                isDarkTheme = isDarkTheme,
                languageCode = languageCode,
                onSelectUiMode = { mode ->
                    uiMode = mode
                    RelayPreferences.setUiMode(this, mode)
                },
                onSaveSchedule = { updated ->
                    val sanitized = updated.sanitized()
                    scheduleConfig = sanitized
                    RelayPreferences.setSchedule(this, sanitized)
                    val strings = relayStringsFor(languageCode)
                    Toast.makeText(
                        this,
                        if (sanitized.enabled) strings.scheduleSavedToast else strings.scheduleDisabledToast,
                        Toast.LENGTH_SHORT
                    ).show()
                    if (sanitized.enabled &&
                        sanitized.isWithinActiveWindow(System.currentTimeMillis()) &&
                        !RelayForegroundService.state.value.isRunning
                    ) {
                        requestStartRelay()
                    }
                },
                onSelectMode = { mode ->
                    selectedMode = mode
                    RelayPreferences.setMode(this, mode)
                    RelayForegroundService.clearError()
                },
                onSelectBackend = { backend ->
                    selectedBackend = backend
                    RelayPreferences.setBackendType(this, backend)
                    RelayForegroundService.clearError()
                },
                onOrbotOnionInputChange = { input ->
                    orbotOnionInput = input
                    RelayPreferences.setOrbotOnionHost(this, input)
                },
                onToggleAutoStartOnBoot = { enabled ->
                    autoStartOnBoot = enabled
                    RelayPreferences.setAutoStartOnBootEnabled(this, enabled)
                },
                onToggleWebUi = { enabled ->
                    webUiEnabled = enabled
                    RelayPreferences.setWebUiEnabled(this, enabled)
                },
                onRequestBatteryExemption = { requestBatteryOptimizationExemption() },
                onToggleTheme = {
                    isDarkTheme = !isDarkTheme
                    RelayPreferences.setDarkTheme(this, isDarkTheme)
                },
                onToggleLanguage = {
                    languageCode = if (languageCode == "ar") "en" else "ar"
                    RelayPreferences.setLanguageCode(this, languageCode)
                },
                onStartRelay = { requestStartRelay() },
                onStopRelay = { RelayForegroundService.stopRelay(this) },
                onRotateOnion = { RelayForegroundService.rotateIdentity(this) },
                onCopyAddress = { url -> copyToClipboard(url, relayStringsFor(languageCode).copiedToast) },
                onSendToGhostKey = { url -> sendToGhostKeyApp(url) },
                onShareAddress = { url -> shareRelayLinks(url) },
                onCopyBuildHash = { hash -> copyToClipboard(hash, relayStringsFor(languageCode).hashCopiedToast) }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        isBatteryExempt = queryBatteryOptimizationExempt()
    }

    private fun requestStartRelay() {
        RelayForegroundService.clearError()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        launchRelayService()
    }

    private fun launchRelayService() {
        RelayForegroundService.startRelay(
            context = this,
            mode = selectedMode,
            backendType = selectedBackend,
            persistentIdentity = RelayPreferences.isPersistentIdentity(this),
            orbotOnionHost = orbotOnionInput,
            webUiEnabled = webUiEnabled
        )
    }

    private fun queryBatteryOptimizationExempt(): Boolean {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(packageName)
    }

    @SuppressLint("BatteryLife")
    private fun requestBatteryOptimizationExemption() {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:$packageName")
        }
        try {
            startActivity(direct)
        } catch (_: ActivityNotFoundException) {
            runCatching {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
    }

    private val clipboardClearHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var pendingClipboardClear: Runnable? = null

    private fun copyToClipboard(value: String, toastMessage: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = ClipData.newPlainText("Ghost Relay", value).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                description.extras = PersistableBundle().apply {
                    putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                }
            }
        }
        cm.setPrimaryClip(clip)
        pendingClipboardClear?.let(clipboardClearHandler::removeCallbacks)
        val clearTask = Runnable {
            runCatching {
                if (cm.hasPrimaryClip() && cm.primaryClip?.getItemAt(0)?.text?.toString() == value) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        cm.clearPrimaryClip()
                    } else {
                        cm.setPrimaryClip(ClipData.newPlainText("", ""))
                    }
                }
            }
        }
        pendingClipboardClear = clearTask
        clipboardClearHandler.postDelayed(clearTask, 45_000L)
        Toast.makeText(this, toastMessage, Toast.LENGTH_SHORT).show()
    }

    private fun resolveGhostKeyPackage(deepLink: String): String? {
        val probeUri = Uri.parse(deepLink)
        for (pkg in listOf("com.ghostkey.app", "com.ghostkey.app.debug")) {
            val probe = Intent(Intent.ACTION_VIEW, probeUri).setPackage(pkg)
            val resolved = probe.resolveActivity(packageManager)
            if (resolved != null) return pkg
        }
        return null
    }

    private fun sendToGhostKeyApp(relayUrl: String) {
        val deepLink = RelayDeepLink.buildGhostKeyDeepLink(relayUrl)
        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(deepLink)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            resolveGhostKeyPackage(deepLink)?.let { setPackage(it) }
        }
        try {
            startActivity(viewIntent)
        } catch (_: ActivityNotFoundException) {
            val strings = relayStringsFor(languageCode)
            copyToClipboard(deepLink, strings.ghostKeyNotInstalledToast)
        }
    }

    private fun shareRelayLinks(relayUrl: String) {
        val strings = relayStringsFor(languageCode)
        val deepLink = RelayDeepLink.buildGhostKeyDeepLink(relayUrl)
        val universalLink = RelayDeepLink.buildOwlyUniversalLink(relayUrl)
        val shareText = buildString {
            appendLine(strings.shareMessagePrefix)
            appendLine(deepLink)
            appendLine()
            append(universalLink)
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        runCatching {
            startActivity(Intent.createChooser(sendIntent, strings.shareChooserTitle))
        }
    }
}
