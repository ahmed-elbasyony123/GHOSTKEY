package com.ghostkey.app.ui.dialogs

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ghostkey.app.MainActivity
import com.ghostkey.app.RelayProbeState
import com.ghostkey.app.crypto.InPersonPairing
import com.ghostkey.app.net.ArtiTorState
import com.ghostkey.app.net.ImportedRelayConfig
import com.ghostkey.app.net.RelayImportParser
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.GhostModalSheet
import com.ghostkey.app.ui.components.OwlyMascot
import com.ghostkey.app.ui.components.OwlyMood
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.components.SegmentedPillToggle
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.motion.shakeOnError
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.util.GhostKeyUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

private enum class ImportRelayTab { SCAN, PASTE }

/**
 * One-tap Relay Onboarding sheet supporting:
 * 1. Reviewing a deep-linked or QR-scanned [ImportedRelayConfig] with live /api/v2/ping +
 *    /api/v2/relay-info handshake verification.
 * 2. Live CameraX QR scanning, gallery QR image decoding, or direct pasting of
 *    `ghostkey://relay?...`, `https://[www.]owly.software/#relay=...`, or `.onion` / `https://` URLs.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ImportRelayDialog(
    pendingConfig: ImportedRelayConfig?,
    probeState: RelayProbeState,
    artiState: ArtiTorState = ArtiTorState.Idle,
    showSaveAsBackup: Boolean = true,
    onRelayParsed: (ImportedRelayConfig) -> Unit,
    onClearStaged: () -> Unit,
    onProbeRelay: (String) -> Unit,
    onConfirmImport: (config: ImportedRelayConfig, setAsBackup: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val context = LocalContext.current
    val clipboardScope = androidx.compose.runtime.rememberCoroutineScope()
    val haptics = rememberGhostHaptics()

    var activeTab by remember { mutableStateOf(ImportRelayTab.SCAN) }
    var pasteInput by remember { mutableStateOf("") }
    var parseError by remember { mutableStateOf<String?>(null) }
    var parseErrorTick by remember { mutableIntStateOf(0) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            haptics.reject()
            Toast.makeText(context, strings.cameraPermissionNeeded, Toast.LENGTH_SHORT).show()
        }
    }

    var pendingQrImageUri by remember { mutableStateOf<Uri?>(null) }
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            pendingQrImageUri = uri
        }
    }

    LaunchedEffect(pendingQrImageUri) {
        val uri = pendingQrImageUri ?: return@LaunchedEffect
        val decoded = withContext(Dispatchers.Default) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)?.let { InPersonPairing.decodeQrFromBitmap(it) }
                }
            }
        }
        pendingQrImageUri = null
        decoded.onSuccess { text ->
            val parsed = text?.let { RelayImportParser.parse(it) }
            if (parsed != null) {
                haptics.confirm()
                parseError = null
                onRelayParsed(parsed)
            } else {
                haptics.reject()
                parseError = strings.importRelayInvalidError
                parseErrorTick++
            }
        }.onFailure {
            haptics.reject()
            parseError = strings.importRelayInvalidError
            parseErrorTick++
        }
    }

    LaunchedEffect(probeState) {
        when (probeState) {
            is RelayProbeState.Success -> haptics.confirm()
            is RelayProbeState.Failed -> haptics.reject()
            else -> Unit
        }
    }

    val owlyMood = when {
        pendingConfig != null && probeState is RelayProbeState.Success -> OwlyMood.VERIFIED
        else -> OwlyMood.CURIOUS
    }

    val isRtl = GhostTheme.isRtl
    val controlBorder = if (palette.isDark) Color.White.copy(alpha = 0.24f) else palette.divider

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.importRelayTitle,
        subtitle = if (pendingConfig == null) strings.importRelaySubtitle else null,
        headerIcon = if (pendingConfig != null && probeState is RelayProbeState.Success) AppIcons.VerifiedUser else AppIcons.QrCodeScanner,
        headerIconTint = if (pendingConfig != null && probeState is RelayProbeState.Success) palette.connected else palette.accent,
        showCloseButton = true
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (pendingConfig == null) {
                SegmentedPillToggle(
                    options = listOf(
                        ImportRelayTab.SCAN to strings.importRelayTabScan,
                        ImportRelayTab.PASTE to strings.importRelayTabPaste
                    ),
                    selected = activeTab,
                    onSelect = {
                        activeTab = it
                        parseError = null
                    }
                )

                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "ImportRelayTabSwitch"
                ) { tab ->
                    if (tab == ImportRelayTab.SCAN) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (hasCameraPermission) {
                                RelayQrCameraPreview(
                                    onScannedRaw = { scanned ->
                                        val parsed = RelayImportParser.parse(scanned)
                                        if (parsed != null) {
                                            haptics.confirm()
                                            parseError = null
                                            onRelayParsed(parsed)
                                            true
                                        } else {
                                            haptics.reject()
                                            parseError = strings.importRelayInvalidError
                                            parseErrorTick++
                                            false
                                        }
                                    }
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(palette.surface)
                                        .padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OwlyMascot(mood = OwlyMood.CURIOUS, size = 64.dp)
                                    Text(
                                        text = strings.cameraPermissionNeeded,
                                        color = palette.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                    PrimaryActionButton(
                                        text = strings.grantCameraBtn,
                                        onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) }
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    haptics.tap()
                                    MainActivity.isExternalPickerActive = true
                                    imagePickerLauncher.launch("image/*")
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 46.dp)
                            ) {
                                Icon(AppIcons.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.scanQrFromImageBtn, fontSize = 13.sp)
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            OwlyMascot(
                                mood = OwlyMood.CURIOUS,
                                errorTrigger = parseErrorTick.takeIf { it > 0 },
                                size = 68.dp
                            )
                            OutlinedTextField(
                                value = pasteInput,
                                onValueChange = {
                                    pasteInput = it
                                    if (parseError != null) parseError = null
                                },
                                label = { Text(strings.relayUrlLabel) },
                                placeholder = {
                                    Text(
                                        text = strings.importRelayInputPlaceholder,
                                        color = palette.textTertiary,
                                        fontSize = 12.sp
                                    )
                                },
                                singleLine = true,
                                textStyle = LocalTextStyle.current.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.5.sp,
                                    textDirection = TextDirection.Ltr
                                ),
                                trailingIcon = {
                                    IconButton(onClick = {
                                        val pasted = GhostKeyUtils.readClipboardText(context)?.trim().orEmpty()
                                        if (pasted.isNotBlank()) {
                                            haptics.confirm()
                                            pasteInput = pasted
                                            parseError = null
                                        } else {
                                            haptics.reject()
                                        }
                                    }) {
                                        Icon(
                                            imageVector = AppIcons.ContentPaste,
                                            contentDescription = strings.pasteFromClipboardBtn,
                                            tint = palette.accent
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .shakeOnError(parseError != null, key = parseErrorTick)
                            )
                            PrimaryActionButton(
                                text = strings.importRelayInspectBtn,
                                enabled = pasteInput.isNotBlank(),
                                onClick = {
                                    val parsed = RelayImportParser.parse(pasteInput)
                                    if (parsed != null) {
                                        haptics.confirm()
                                        parseError = null
                                        onRelayParsed(parsed)
                                    } else {
                                        haptics.reject()
                                        parseError = strings.importRelayInvalidError
                                        parseErrorTick++
                                    }
                                }
                            )
                        }
                    }
                }

                if (!parseError.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.errorSoft)
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = palette.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = parseError!!,
                            color = palette.error,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            } else {
                // Mode B: Review imported config + live handshake verification
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OwlyMascot(
                        mood = owlyMood,
                        hopTrigger = probeState is RelayProbeState.Success,
                        errorTrigger = (probeState as? RelayProbeState.Failed),
                        size = 56.dp
                    )

                    // Relay Endpoint Summary Card
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.surface)
                            .border(1.dp, controlBorder.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val isLocal = !pendingConfig.isOnion && RelayImportParser.isLoopbackUrl(pendingConfig.primaryUrl)
                            RelayBadgePill(
                                icon = if (pendingConfig.isOnion) AppIcons.Shield else AppIcons.Public,
                                text = when {
                                    pendingConfig.isOnion -> strings.importRelayOnionBadge
                                    isLocal -> strings.importRelayLocalBadge
                                    else -> strings.importRelayHttpsBadge
                                },
                                containerColor = if (pendingConfig.isOnion) palette.connectedSoft else palette.accentSoft,
                                contentColor = if (pendingConfig.isOnion) palette.connected else palette.accent
                            )
                            if (pendingConfig.backupUrl != null) {
                                RelayBadgePill(
                                    icon = AppIcons.VerifiedUser,
                                    text = strings.importRelayBackupBadge,
                                    containerColor = palette.accentSoft,
                                    contentColor = palette.accent
                                )
                            }
                        }

                        if (!pendingConfig.label.isNullOrBlank()) {
                            Text(
                                text = pendingConfig.label,
                                color = palette.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        RelayUrlCopyBox(
                            label = strings.activeRelayLabel,
                            url = pendingConfig.primaryUrl,
                            textColor = palette.textPrimary,
                            onCopy = {
                                haptics.confirm()
                                com.ghostkey.app.security.SecurityLockManager.copySensitiveToClipboard(
                                    context,
                                    "Active Relay",
                                    pendingConfig.primaryUrl,
                                    clipboardScope
                                )
                            }
                        )

                        if (!pendingConfig.backupUrl.isNullOrBlank()) {
                            RelayUrlCopyBox(
                                label = strings.backupRelayDisplayLabel,
                                url = pendingConfig.backupUrl,
                                textColor = palette.textSecondary,
                                onCopy = {
                                    haptics.confirm()
                                    com.ghostkey.app.security.SecurityLockManager.copySensitiveToClipboard(
                                        context,
                                        "Backup Relay",
                                        pendingConfig.backupUrl,
                                        clipboardScope
                                    )
                                }
                            )
                        }
                    }

                    // Live Handshake Verification Card
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                when (probeState) {
                                    is RelayProbeState.Success -> palette.connectedSoft
                                    is RelayProbeState.Failed -> palette.errorSoft
                                    else -> palette.surface
                                }
                            )
                            .border(
                                1.dp,
                                when (probeState) {
                                    is RelayProbeState.Success -> palette.connected.copy(alpha = 0.4f)
                                    is RelayProbeState.Failed -> palette.error.copy(alpha = 0.4f)
                                    else -> palette.divider
                                },
                                RoundedCornerShape(16.dp)
                            )
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = strings.importRelayHandshakeTitle,
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(
                                onClick = {
                                    haptics.tap()
                                    onProbeRelay(pendingConfig.primaryUrl)
                                },
                                enabled = probeState !is RelayProbeState.Probing,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (probeState is RelayProbeState.Idle) strings.testConnection else strings.importRelayRetestBtn,
                                    color = palette.accent,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        when (probeState) {
                            is RelayProbeState.Idle -> {
                                Text(
                                    text = strings.testConnection,
                                    color = palette.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            is RelayProbeState.Probing -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = palette.accent
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = strings.importRelayProbing,
                                            color = palette.textPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        if (pendingConfig.isOnion && artiState !is ArtiTorState.Connected) {
                                            val suffix = if (artiState is ArtiTorState.Starting) " (${artiState.progress}%)" else ""
                                            Text(
                                                text = "${strings.importRelayTorBootstrapHint}$suffix",
                                                color = palette.textSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                }
                            }
                            is RelayProbeState.Success -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = palette.connected,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "${strings.connectionOkPrefix} · ${probeState.latencyMs} ${strings.latencyMsUnit}",
                                        color = palette.connected,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (probeState.infoAvailable) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (probeState.ramOnly) {
                                            RelayBadgePill(
                                                icon = AppIcons.Memory,
                                                text = if (isRtl) "RAM فقط: بدون قرص" else "RAM-Only: Zero Disk",
                                                containerColor = palette.surface.copy(alpha = 0.85f),
                                                contentColor = palette.connected
                                            )
                                        }
                                        RelayBadgePill(
                                            icon = AppIcons.Shield,
                                            text = if (probeState.webUiEnabled) {
                                                if (isRtl) "واجهة الويب: مفعّلة" else "Web UI: On"
                                            } else {
                                                if (isRtl) "واجهة الويب: معطّلة" else "Web UI: Off"
                                            },
                                            containerColor = palette.surface.copy(alpha = 0.85f),
                                            contentColor = if (probeState.webUiEnabled) palette.connecting else palette.connected
                                        )
                                    }
                                    if (probeState.buildSha256.isNotBlank()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "${strings.relayBuildHashLabel}: \u2066${probeState.buildSha256.take(16)}…\u2069",
                                                color = palette.textSecondary,
                                                style = LocalTextStyle.current.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 11.sp
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            IconButton(
                                                onClick = {
                                                    haptics.confirm()
                                                    com.ghostkey.app.security.SecurityLockManager.copySensitiveToClipboard(
                                                        context,
                                                        "Build SHA-256",
                                                        probeState.buildSha256,
                                                        clipboardScope
                                                    )
                                                },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(
                                                    imageVector = AppIcons.ContentCopy,
                                                    contentDescription = strings.copyBtn,
                                                    tint = palette.accent,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            is RelayProbeState.Failed -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = palette.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "${strings.connectionFailedPrefix}: ${probeState.error}",
                                        color = palette.error,
                                        fontSize = 12.sp,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Primary confirmation action
                    PrimaryActionButton(
                        text = strings.importRelayConnectBtn,
                        containerColor = if (probeState is RelayProbeState.Success) palette.connected else palette.accent,
                        contentColor = if (probeState is RelayProbeState.Success) palette.onConnected else palette.accentText,
                        onClick = {
                            haptics.confirm()
                            onConfirmImport(pendingConfig, false)
                        }
                    )

                    if (showSaveAsBackup) {
                        OutlinedButton(
                            onClick = {
                                haptics.confirm()
                                onConfirmImport(pendingConfig, true)
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, controlBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = strings.importRelaySaveBackupBtn,
                                color = palette.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    TextButton(
                        onClick = {
                            haptics.tick()
                            pasteInput = ""
                            parseError = null
                            onClearStaged()
                        }
                    ) {
                        Text(
                            text = strings.importRelayChangeBtn,
                            color = palette.textSecondary,
                            fontSize = 12.5.sp
                        )
                    }
                }
            }
        }
    }
}

/**
 * Exports the user's configured relay as a scannable QR code and `ghostkey://relay?...` deep link.
 */
@Composable
internal fun ShareRelayQrDialog(
    primaryUrl: String,
    backupUrl: String = "",
    onCopyText: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val context = LocalContext.current
    val clipboardScope = androidx.compose.runtime.rememberCoroutineScope()
    val haptics = rememberGhostHaptics()

    val deepLink = remember(primaryUrl, backupUrl) {
        runCatching {
            RelayImportParser.buildRelayDeepLink(
                primaryUrl = primaryUrl,
                backupUrl = backupUrl.takeIf { it.isNotBlank() }
            )
        }.getOrNull()
    }
    val qrBitmap = remember(deepLink) {
        deepLink?.let { link ->
            runCatching { InPersonPairing.generateQrBitmap(link, 420).asImageBitmap() }.getOrNull()
        }
    }

    val controlBorder = if (palette.isDark) Color.White.copy(alpha = 0.24f) else palette.divider

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.shareRelayQrTitle,
        subtitle = strings.shareRelayQrSubtitle,
        headerIcon = AppIcons.QrCode,
        headerIconTint = palette.accent,
        showCloseButton = true
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (deepLink != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Brush.verticalGradient(listOf(palette.accentSoft, palette.surface)))
                        .border(1.dp, palette.accent.copy(alpha = 0.28f), RoundedCornerShape(20.dp))
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (qrBitmap != null) {
                        Box(
                            modifier = Modifier
                                .background(Color.White, RoundedCornerShape(16.dp))
                                .border(1.5.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                .padding(12.dp)
                        ) {
                            Image(
                                bitmap = qrBitmap,
                                contentDescription = strings.shareRelayQrTitle,
                                modifier = Modifier.size(204.dp)
                            )
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.surfaceVariant.copy(alpha = 0.65f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = strings.activeRelayLabel,
                                color = palette.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            val displayPrimary = remember(primaryUrl) {
                                if (primaryUrl.length > 38 && primaryUrl.contains(".onion")) {
                                    "${primaryUrl.take(20)}…${primaryUrl.takeLast(12)}"
                                } else {
                                    primaryUrl.replace("://", "://\u2060")
                                }
                            }
                            Text(
                                text = "\u2066$displayPrimary\u2069",
                                color = palette.textPrimary,
                                style = LocalTextStyle.current.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (backupUrl.isNotBlank()) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = strings.backupRelayDisplayLabel,
                                    color = palette.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                val displayBackup = remember(backupUrl) {
                                    if (backupUrl.length > 38 && backupUrl.contains(".onion")) {
                                        "${backupUrl.take(20)}…${backupUrl.takeLast(12)}"
                                    } else {
                                        backupUrl.replace("://", "://\u2060")
                                    }
                                }
                                Text(
                                    text = "\u2066$displayBackup\u2069",
                                    color = palette.textSecondary,
                                    style = LocalTextStyle.current.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                PrimaryActionButton(
                    text = strings.shareRelayLinkBtn,
                    onClick = {
                        haptics.confirm()
                        onCopyText("GhostKey Relay Link", deepLink)
                    }
                )

                OutlinedButton(
                    onClick = {
                        haptics.tap()
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, deepLink)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, strings.shareRelayQrTitle))
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, controlBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.shareRelayQrTitle, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Text(
                    text = strings.importRelayInvalidError,
                    color = palette.error,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun RelayUrlCopyBox(
    label: String,
    url: String,
    textColor: Color,
    onCopy: () -> Unit
) {
    val palette = GhostTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            color = palette.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surfaceVariant.copy(alpha = 0.55f))
                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "\u2066${url.replace("://", "://\u2060")}\u2069",
                color = textColor,
                style = LocalTextStyle.current.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onCopy,
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = AppIcons.ContentCopy,
                    contentDescription = GhostTheme.strings.copyBtn,
                    tint = palette.accent,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun RelayBadgePill(
    icon: ImageVector,
    text: String,
    containerColor: Color,
    contentColor: Color
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(containerColor)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(13.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = text,
            color = contentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RelayQrCameraPreview(
    onScannedRaw: (String) -> Boolean
) {
    val palette = GhostTheme.colors
    val lifecycleOwner = LocalLifecycleOwner.current
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val scannedOnce = remember { AtomicBoolean(false) }
    val disposedFlag = remember { AtomicBoolean(false) }
    val lastInvalidTimeMs = remember { java.util.concurrent.atomic.AtomicLong(0L) }
    var boundProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    val infinite = rememberInfiniteTransition(label = "RelayQrBeam")
    val beamY by infinite.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Reverse),
        label = "RelayQrBeamY"
    )

    DisposableEffect(Unit) {
        disposedFlag.set(false)
        scannedOnce.set(false)
        onDispose {
            disposedFlag.set(true)
            runCatching { boundProvider?.unbindAll() }
            analysisExecutor.shutdownNow()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(260.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
                val future = ProcessCameraProvider.getInstance(ctx)
                future.addListener({
                    if (disposedFlag.get()) return@addListener
                    val cameraProvider = runCatching { future.get() }.getOrNull() ?: return@addListener
                    if (disposedFlag.get()) return@addListener
                    boundProvider = cameraProvider
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    analysis.setAnalyzer(analysisExecutor) { proxy ->
                        val scanned = InPersonPairing.decodeQrFromImageProxy(proxy)
                        proxy.close()
                        if (scanned != null && !disposedFlag.get()) {
                            val now = System.currentTimeMillis()
                            val isValidRelay = RelayImportParser.parse(scanned) != null
                            if (!isValidRelay && (now - lastInvalidTimeMs.get()) < 1_500L) {
                                return@setAnalyzer
                            }
                            if (scannedOnce.compareAndSet(false, true)) {
                                ContextCompat.getMainExecutor(ctx).execute {
                                    if (!disposedFlag.get()) {
                                        val accepted = onScannedRaw(scanned)
                                        if (!accepted) {
                                            lastInvalidTimeMs.set(System.currentTimeMillis())
                                            scannedOnce.set(false)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    runCatching {
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis
                        )
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .size(180.dp)
                .border(2.dp, palette.accent, RoundedCornerShape(18.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val y = size.height * beamY
                drawLine(
                    color = palette.accent.copy(alpha = 0.85f),
                    start = Offset(12.dp.toPx(), y),
                    end = Offset(size.width - 12.dp.toPx(), y),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }
    }
}
