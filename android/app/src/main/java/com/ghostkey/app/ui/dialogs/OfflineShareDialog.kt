package com.ghostkey.app.ui.dialogs

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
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
    onCopyText: (String, String) -> Unit = { _, _ -> },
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

    val isRtl = GhostTheme.isRtl
    val controlBorder = if (palette.isDark) Color.White.copy(alpha = 0.24f) else palette.divider

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.offlineShareTitle,
        subtitle = strings.offlineShareSubtitle,
        headerIcon = AppIcons.Wifi,
        headerIconTint = palette.accent,
        showCloseButton = true
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.isSharing && qrBitmap != null) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(palette.connectedSoft)
                        .border(0.75.dp, palette.connected.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(palette.connected)
                    )
                    Text(
                        text = if (isRtl) "يعمل عبر Wi-Fi المحلي" else "Serving on local Wi-Fi",
                        color = palette.connected,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = if (isRtl) {
                        "اطلب من الهاتف الآخر الاتصال بنفس شبكة Wi-Fi أو نقطة الاتصال ثم امسح الرمز"
                    } else {
                        "Ask the other phone to join the same Wi-Fi or hotspot, then scan"
                    },
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 16.sp
                )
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
                    Image(bitmap = qrBitmap, contentDescription = strings.offlineShareTitle, modifier = Modifier.size(196.dp))
                }
                state.shareUrl?.let { url ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.surface,
                        border = BorderStroke(0.75.dp, palette.accent.copy(alpha = 0.35f)),
                        modifier = Modifier.clickable {
                            haptics.confirm()
                            onCopyText("GhostKey Share URL", url)
                        }
                    ) {
                        Text(
                            text = "\u2066$url\u2069",
                            color = palette.accent,
                            style = LocalTextStyle.current.copy(
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            ),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            haptics.confirm()
                            onCopyText("GhostKey Share URL", url)
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, controlBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = palette.surface.copy(alpha = 0.6f),
                            contentColor = palette.accent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 46.dp)
                    ) {
                        Icon(AppIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.copyLinkBtn, fontWeight = FontWeight.SemiBold)
                    }
                }
                val sizeMb = String.format(Locale.US, "%.1f %s", state.apkSizeBytes / (1024.0 * 1024.0), strings.unitMegabytes)
                Text(
                    text = "$sizeMb · ${state.downloadsServed} ${strings.downloadsServedLabel}",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = if (isRtl) {
                        "إغلاق النافذة يخفيها فقط — تبقى المشاركة نشطة حتى تضغط إيقاف."
                    } else {
                        "Closing hides this sheet; sharing stays active until stopped."
                    },
                    color = palette.textTertiary,
                    fontSize = 11.5.sp,
                    textAlign = TextAlign.Center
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
                    containerColor = Color(0xFFDC2626),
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
