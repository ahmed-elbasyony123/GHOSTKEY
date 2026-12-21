package com.ghostkey.app

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import com.ghostkey.app.data.LastUnlockMethod
import com.ghostkey.app.net.RelayImportParser
import com.ghostkey.app.ui.motion.GhostHaptics
import com.ghostkey.app.util.ShareIntentSanitizer
import com.ghostkey.app.ui.screens.MainApp
import com.ghostkey.app.ui.screens.lock.LockScreen
import com.ghostkey.app.ui.screens.onboarding.OnboardingFlow
import com.ghostkey.app.ui.theme.GhostKeyTheme
import kotlin.system.exitProcess

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    companion object {
        var isExternalPickerActive = false
    }

    private val unlockLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                GhostHaptics(window.decorView).unlockSuccess()
                viewModel.onAppUnlocked(LastUnlockMethod.BIOMETRIC)
            }
        }

    private val recordAudioLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (isGranted) {
                viewModel.startRecordingAudio()
            } else {
                Toast.makeText(this, "Microphone permission required for voice notes", Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        // Block screenshots, screen recording, app thumbnail preview in recents, tapjacking, and autofill
        if (!BuildConfig.DEBUG) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
        }
        window.decorView.filterTouchesWhenObscured = true
        window.decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS

        // Defer notification permission prompt if the user is still in onboarding (which has a dedicated step)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !viewModel.uiState.value.isOnboarding) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 102)
            }
        }

        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        setContent {
            val state by viewModel.uiState.collectAsState()
            val isLightTheme = state.themeMode == AppThemeMode.LIGHT
            LaunchedEffect(isLightTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (isLightTheme) {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (isLightTheme) {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    }
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }
            }
            GhostKeyTheme(
                themeMode = state.themeMode,
                language = state.language,
                fontScale = state.fontScale,
                useSystemFont = state.useSystemFont
            ) {
                when {
                    state.isOnboarding -> {
                        OnboardingFlow(
                            language = state.language,
                            onToggleLanguage = viewModel::setLanguage,
                            initialRelayUrl = state.relayServerUrl,
                            relayTestState = state.relayTestState,
                            onTestRelay = viewModel::testRelayConnection,
                            onResetRelayTest = viewModel::resetRelayTest,
                            showImportRelayDialog = state.showImportRelayDialog,
                            pendingRelayImport = state.pendingRelayImport,
                            relayProbeState = state.relayProbeState,
                            artiState = state.artiState,
                            onOpenImportRelay = { viewModel.openImportRelayDialog() },
                            onDismissImportRelay = viewModel::closeImportRelayDialog,
                            onStageRelayImport = viewModel::stageRelayImport,
                            onClearStagedRelay = viewModel::clearStagedRelayImport,
                            onProbeRelay = viewModel::probeRelay,
                            onConfirmRelayImport = viewModel::confirmRelayImport,
                            isGeneratingKey = state.isGeneratingKey,
                            onCompleteOnboarding = { alias, relayUrl, appPin, isEphemeral ->
                                viewModel.completeOnboarding(alias, appPin, null, isEphemeral, relayUrl)
                            }
                        )
                    }
                    state.isLocked -> {
                        LockScreen(
                            onUnlock = { viewModel.onAppUnlocked(LastUnlockMethod.PIN) },
                            onDeviceUnlock = { requestDeviceUnlock() },
                            onVerifyPin = { pin ->
                                if (viewModel.isDuressPin(pin)) {
                                    runOnUiThread { triggerEmergencyPanicWipe() }
                                    false
                                } else {
                                    viewModel.verifyPin(pin, recordFailure = true)
                                }
                            },
                            onSilentVerifyPin = { pin ->
                                if (viewModel.isDuressPin(pin)) {
                                    runOnUiThread { triggerEmergencyPanicWipe() }
                                    false
                                } else {
                                    viewModel.verifyPin(pin, recordFailure = false)
                                }
                            },
                            scrambleKeypad = state.scrambleKeypad,
                            appPinConfigured = state.appPinConfigured,
                            biometricUnlockEnabled = state.biometricUnlockEnabled,
                            autoTriggerBiometric = state.biometricUnlockEnabled &&
                                state.lastUnlockMethod == LastUnlockMethod.BIOMETRIC
                        )
                    }
                    else -> {
                        MainApp(
                            viewModel = viewModel,
                            onMicClick = { requestMicAndRecord() },
                            onEmergencyPanic = { triggerEmergencyPanicWipe() }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val uri = intent.data?.toString()?.trim() ?: return
                when {
                    RelayImportParser.isRelayImportIntentUri(uri) -> viewModel.handleRelayImportLink(uri)
                    uri.startsWith("ghostkey://pair", ignoreCase = true) ||
                        uri.contains("pair=", ignoreCase = true) -> viewModel.handleIncomingPairLink(uri)
                }
            }
            Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE -> {
                val payload = ShareIntentSanitizer.extractFromIntent(intent, packageName)
                intent.action = null
                if (payload != null) {
                    viewModel.handleIncomingShare(payload)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onForeground()
    }

    override fun onPause() {
        super.onPause()
        viewModel.onPauseActivity()
    }

    override fun onStop() {
        super.onStop()
        viewModel.onStopActivity()
    }

    private fun requestMicAndRecord() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            viewModel.startRecordingAudio()
        } else {
            recordAudioLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun requestDeviceUnlock() {
        val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        @Suppress("DEPRECATION")
        val intent = keyguard.createConfirmDeviceCredentialIntent("GhostKey", "Unlock to open your saved identity")
        if (intent == null) {
            viewModel.onDeviceLockUnavailable()
        } else {
            unlockLauncher.launch(intent)
        }
    }

    private fun triggerEmergencyPanicWipe() {
        viewModel.executePanicWipe()
        finishAffinity()
        exitProcess(0)
    }
}
