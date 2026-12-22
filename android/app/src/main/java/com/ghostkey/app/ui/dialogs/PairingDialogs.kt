package com.ghostkey.app.ui.dialogs

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ghostkey.app.MainActivity
import com.ghostkey.app.crypto.ContactCard
import com.ghostkey.app.crypto.InPersonPairing
import com.ghostkey.app.data.Contact
import com.ghostkey.app.net.ImportedRelayConfig
import com.ghostkey.app.net.RelayImportParser
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.GhostModalSheet
import com.ghostkey.app.ui.components.OwlyMascot
import com.ghostkey.app.ui.components.OwlyMood
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.components.SegmentedPillToggle
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.ui.theme.TabularMonoStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Telegram-inspired branded "GhostKey Identity Pass" QR card with Owly crest.
 */
@Composable
fun MyQrCodeDialog(
    myAlias: String,
    myDropId: String,
    myFingerprint: String,
    myPublicKeyArmored: String,
    onCopyText: (String, String) -> Unit = { _, _ -> },
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val context = LocalContext.current
    val haptics = rememberGhostHaptics()
    val isRtl = GhostTheme.isRtl
    val controlBorder = if (palette.isDark) Color.White.copy(alpha = 0.24f) else palette.divider

    val contactCardJson = remember(myAlias, myDropId, myFingerprint, myPublicKeyArmored) {
        InPersonPairing.encodeContactCard(
            alias = myAlias.ifBlank { strings.appName },
            dropId = myDropId,
            fingerprint = myFingerprint,
            publicKeyArmored = myPublicKeyArmored
        )
    }

    val qrBitmap = remember(contactCardJson) {
        runCatching { InPersonPairing.generateQrBitmap(contactCardJson, 420).asImageBitmap() }.getOrNull()
    }

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.myQrButton,
        subtitle = strings.myQrGuide,
        headerIcon = AppIcons.QrCode,
        headerIconTint = palette.accent,
        showCloseButton = true
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Branded Owly Identity Pass Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(palette.accentSoft, palette.surface)
                        )
                    )
                    .border(1.dp, palette.accent.copy(alpha = 0.28f), RoundedCornerShape(22.dp))
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    OwlyMascot(mood = OwlyMood.VERIFIED, size = 48.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = myAlias.ifBlank { strings.appName },
                            color = palette.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "GhostKey · OpenPGP",
                            color = palette.accent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                if (qrBitmap != null) {
                    Box(
                        modifier = Modifier
                            .background(Color.White, RoundedCornerShape(18.dp))
                            .border(1.5.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                            .padding(14.dp)
                    ) {
                        Image(bitmap = qrBitmap, contentDescription = strings.myQrButton, modifier = Modifier.size(216.dp))
                    }
                }

                Spacer(Modifier.height(14.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.surfaceVariant.copy(alpha = 0.7f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = strings.dropIdLabel,
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "\u2066${myDropId.take(20)}…\u2069",
                            color = palette.textPrimary,
                            style = LocalTextStyle.current.copy(
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        )
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = strings.fingerprintLabel,
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "\u2066${myFingerprint.chunked(4).take(5).joinToString(" ")}…\u2069",
                            color = palette.textPrimary,
                            style = LocalTextStyle.current.copy(
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PrimaryActionButton(
                    text = strings.copyContactCardBtn,
                    onClick = {
                        haptics.confirm()
                        onCopyText("GhostKey Contact Card", contactCardJson)
                    },
                    modifier = Modifier.weight(1.45f)
                )
                OutlinedButton(
                    onClick = {
                        haptics.tap()
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, contactCardJson)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, strings.myQrButton))
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, controlBorder),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier
                        .weight(0.95f)
                        .heightIn(min = 52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (isRtl) "مشاركة" else "Share",
                        color = palette.textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

private enum class PairSheetTab { SCAN, MY_CODE }

@Composable
fun PairContactDialog(
    myAlias: String,
    myDropId: String,
    myFingerprint: String,
    myPublicKeyArmored: String,
    onDismiss: () -> Unit,
    onContactVerified: (Contact) -> Unit,
    onRelayConfigScanned: ((ImportedRelayConfig) -> Unit)? = null
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val context = LocalContext.current
    val haptics = rememberGhostHaptics()
    var activeTab by remember { mutableStateOf(PairSheetTab.SCAN) }
    var parsedCard by remember { mutableStateOf<ContactCard?>(null) }
    var customAlias by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val myContactCardJson = remember(myAlias, myDropId, myFingerprint, myPublicKeyArmored) {
        InPersonPairing.encodeContactCard(
            alias = myAlias.ifBlank { strings.appName },
            dropId = myDropId,
            fingerprint = myFingerprint,
            publicKeyArmored = myPublicKeyArmored
        )
    }
    val myQrBitmap = remember(myContactCardJson) {
        runCatching { InPersonPairing.generateQrBitmap(myContactCardJson, 360).asImageBitmap() }.getOrNull()
    }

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
        val decodeOutcome = withContext(Dispatchers.Default) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val bitmap = BitmapFactory.decodeStream(stream)
                    bitmap?.let { InPersonPairing.decodeQrFromBitmap(it) }
                }
            }
        }
        pendingQrImageUri = null
        decodeOutcome.onSuccess { text ->
            if (text != null) {
                val card = InPersonPairing.parseContactCard(text)
                if (card != null) {
                    haptics.confirm()
                    parsedCard = card
                    customAlias = card.alias
                    errorText = null
                } else {
                    val relayConfig = onRelayConfigScanned?.let { RelayImportParser.parse(text) }
                    if (relayConfig != null) {
                        haptics.confirm()
                        errorText = null
                        onRelayConfigScanned(relayConfig)
                    } else {
                        haptics.reject()
                        errorText = strings.qrDecodeError
                    }
                }
            } else {
                haptics.reject()
                errorText = strings.attachmentNoMedia
            }
        }.onFailure {
            haptics.reject()
            errorText = it.message
        }
    }

    BackHandler(enabled = parsedCard != null) {
        parsedCard = null
    }

    val sasCode = remember(parsedCard, myFingerprint) {
        val card = parsedCard
        if (card != null && card.fingerprint.isNotBlank() && myFingerprint.isNotBlank()) {
            InPersonPairing.calculateSas(myFingerprint, card.fingerprint)
        } else null
    }

    GhostModalSheet(
        onDismiss = onDismiss,
        title = if (parsedCard == null) strings.scanQrPair else strings.safetyCodeAction,
        headerIcon = AppIcons.Shield,
        headerIconTint = if (parsedCard != null) palette.connected else palette.accent,
        showCloseButton = true
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (parsedCard == null) {
                SegmentedPillToggle(
                    options = listOf(
                        PairSheetTab.SCAN to strings.scanQrButton,
                        PairSheetTab.MY_CODE to strings.myQrButton
                    ),
                    selected = activeTab,
                    onSelect = { activeTab = it }
                )

                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "PairTabSwitch"
                ) { tab ->
                    if (tab == PairSheetTab.SCAN) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (hasCameraPermission) {
                                val lifecycleOwner = LocalLifecycleOwner.current
                                val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
                                val scannedOnce = remember { AtomicBoolean(false) }
                                val disposedFlag = remember { AtomicBoolean(false) }
                                var boundProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
                                val infinite = rememberInfiniteTransition(label = "QrBeam")
                                val beamY by infinite.animateFloat(
                                    initialValue = 0.08f,
                                    targetValue = 0.92f,
                                    animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Reverse),
                                    label = "QrBeamY"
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
                                        .height(280.dp)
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
                                                        val card = InPersonPairing.parseContactCard(scanned)
                                                        if (card != null && scannedOnce.compareAndSet(false, true)) {
                                                            ContextCompat.getMainExecutor(ctx).execute {
                                                                if (!disposedFlag.get()) {
                                                                    haptics.confirm()
                                                                    parsedCard = card
                                                                    customAlias = card.alias
                                                                    errorText = null
                                                                }
                                                            }
                                                        } else if (card == null && onRelayConfigScanned != null) {
                                                            val relayConfig = RelayImportParser.parse(scanned)
                                                            if (relayConfig != null && scannedOnce.compareAndSet(false, true)) {
                                                                ContextCompat.getMainExecutor(ctx).execute {
                                                                    if (!disposedFlag.get()) {
                                                                        haptics.confirm()
                                                                        onRelayConfigScanned(relayConfig)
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
                                            .size(190.dp)
                                            .border(2.dp, palette.connected, RoundedCornerShape(18.dp))
                                    ) {
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            val y = size.height * beamY
                                            drawLine(
                                                color = palette.connected.copy(alpha = 0.85f),
                                                start = Offset(12.dp.toPx(), y),
                                                end = Offset(size.width - 12.dp.toPx(), y),
                                                strokeWidth = 2.dp.toPx()
                                            )
                                        }
                                    }
                                }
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
                                    Icon(AppIcons.CameraAlt, contentDescription = null, tint = palette.accent, modifier = Modifier.size(36.dp))
                                    Text(strings.cameraPermissionNeeded, color = palette.textPrimary, fontWeight = FontWeight.Bold)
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
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(AppIcons.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.scanQrFromImageBtn, fontSize = 13.sp)
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = strings.yourQrHint,
                                color = palette.textSecondary,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                            if (myQrBitmap != null) {
                                Box(
                                    modifier = Modifier
                                        .background(Color.White, RoundedCornerShape(18.dp))
                                        .border(1.5.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                                        .padding(14.dp)
                                ) {
                                    Image(
                                        bitmap = myQrBitmap,
                                        contentDescription = strings.myQrButton,
                                        modifier = Modifier.size(220.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (errorText != null) {
                    Text(errorText!!, color = palette.error, fontSize = 12.sp)
                }
            } else {
                val card = parsedCard!!
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.surface)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = palette.connected, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.peerDetectedTitle, color = palette.connected, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    OutlinedTextField(
                        value = customAlias,
                        onValueChange = { customAlias = it },
                        label = { Text(strings.displayNameLabel) },
                        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Text(
                        text = "${strings.dropIdLabel}: ${card.dropId}",
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        style = LocalTextStyle.current.copy(
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            textDirection = TextDirection.Ltr
                        )
                    )
                }

                if (sasCode != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.connectedSoft)
                            .border(1.dp, palette.connected.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(strings.safetyCodeCompareHint, color = palette.connected, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = sasCode.replace(" ", "  "),
                            color = palette.textPrimary,
                            style = TabularMonoStyle.copy(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                textDirection = TextDirection.Ltr
                            ),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            haptics.tick()
                            parsedCard = null
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text(strings.backBtn, color = palette.textSecondary)
                    }
                    Button(
                        onClick = {
                            haptics.confirm()
                            val cleanAlias = com.ghostkey.app.util.GhostKeyUtils.sanitizeAlias(customAlias)
                            onContactVerified(
                                Contact(
                                    id = card.dropId,
                                    alias = cleanAlias.ifBlank { card.alias },
                                    dropId = card.dropId,
                                    publicKeyArmored = card.publicKeyArmored,
                                    fingerprint = card.fingerprint,
                                    isVerified = true
                                )
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.connected, contentColor = palette.onConnected),
                        modifier = Modifier
                            .weight(1.4f)
                            .height(50.dp)
                    ) {
                        Text(strings.trustAndAddBtn, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
