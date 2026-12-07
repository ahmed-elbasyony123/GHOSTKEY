package com.ghostkey.app.ui.dialogs

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.crypto.InPersonPairing
import com.ghostkey.app.net.mesh.MeshPermissions
import com.ghostkey.app.net.share.OfflineShareState
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.GhostModalSheet
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.motion.rememberPulseProgress
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.ui.theme.TabularMonoStyle
import java.util.Locale

/**
 * Briar-style Offline APK Share sheet: spins up an HTTP download server over local Wi-Fi / Wi-Fi Direct
 * and displays a scannable QR code so nearby devices can install GhostKey without internet.
 */
@Composable
fun OfflineShareDialog(
    state: OfflineShareState,
    onStartSharing: (createWifiDirectGroup: Boolean) -> Unit,
    onStopSharing: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val context = LocalContext.current
    val haptics = rememberGhostHaptics()
    var useWifiDirectGroup by remember { mutableStateOf(true) }

    val wifiPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        onStartSharing(useWifiDirectGroup && grants.values.all { it })
    }

    val qrBitmap = remember(state.shareUrl) {
        state.shareUrl?.let { url ->
            runCatching { InPersonPairing.generateQrBitmap(url, 380).asImageBitmap() }.getOrNull()
        }
    }
    val qrHalo = rememberPulseProgress(enabled = state.isSharing, min = 0.97f, max = 1.03f, durationMs = 1500, label = "OfflineQrHalo")

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.offlineShareTitle,
        subtitle = strings.offlineShareSubtitle,
        headerIcon = AppIcons.Wifi,
        headerIconTint = palette.accent
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.isSharing && qrBitmap != null) {
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = qrHalo
                            scaleY = qrHalo
                        }
                        .background(Color.White, RoundedCornerShape(18.dp))
                        .border(1.5.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                        .padding(14.dp)
                ) {
                    Image(bitmap = qrBitmap, contentDescription = strings.offlineShareTitle, modifier = Modifier.size(204.dp))
                }
                state.shareUrl?.let { url ->
                    Text(
                        text = url,
                        color = palette.accent,
                        style = LocalTextStyle.current.copy(
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            textDirection = TextDirection.Ltr
                        ),
                        textAlign = TextAlign.Center
                    )
                    OutlinedButton(
                        onClick = {
                            haptics.confirm()
                            val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clip.setPrimaryClip(ClipData.newPlainText("GhostKey Share URL", url))
                            Toast.makeText(context, strings.copiedNotice, Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(AppIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.copyLinkBtn)
                    }
                }
                val sizeMb = String.format(Locale.US, "%.1f MB", state.apkSizeBytes / (1024.0 * 1024.0))
                Text(
                    text = "$sizeMb · ${state.downloadsServed}",
                    color = palette.textSecondary,
                    style = TabularMonoStyle.copy(fontSize = 12.sp)
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.surface)
                        .toggleable(
                            value = useWifiDirectGroup,
                            role = Role.Checkbox,
                            onValueChange = { checked ->
                                haptics.tick()
                                useWifiDirectGroup = checked
                            }
                        )
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = useWifiDirectGroup,
                        onCheckedChange = null,
                        colors = CheckboxDefaults.colors(checkedColor = palette.accent)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = strings.offlineCreateHotspot,
                        color = palette.textPrimary,
                        fontSize = 13.5.sp
                    )
                }
                if (!state.error.isNullOrBlank()) {
                    Text(text = state.error, color = palette.error, fontSize = 12.sp)
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            if (state.isSharing) {
                PrimaryActionButton(
                    text = strings.stopSharingBtn,
                    containerColor = palette.error,
                    contentColor = Color.White,
                    onClick = {
                        haptics.heavy()
                        onStopSharing()
                    }
                )
            } else {
                PrimaryActionButton(
                    text = strings.startServerBtn,
                    onClick = {
                        haptics.confirm()
                        if (useWifiDirectGroup && !MeshPermissions.hasWifiDirectPermissions(context)) {
                            wifiPermLauncher.launch(MeshPermissions.requiredWifiDirectPermissions().toTypedArray())
                        } else {
                            onStartSharing(useWifiDirectGroup)
                        }
                    }
                )
            }
        }
    }
}
