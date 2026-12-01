package com.ghostkey.app.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.net.ArtiTorState
import com.ghostkey.app.net.RelayStatus
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.GhostModalSheet
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.ui.theme.TabularMonoStyle
import com.ghostkey.app.ui.theme.statusColor
import com.ghostkey.app.ui.theme.statusLabel

@Composable
fun SecurityStatusDialog(
    relayStatus: RelayStatus,
    artiState: ArtiTorState,
    lanPeersCount: Int,
    blePeersCount: Int,
    wifiDirectPeersCount: Int,
    isEphemeral: Boolean,
    hasDuressPin: Boolean,
    myFingerprint: String,
    myDropId: String,
    relayErrorDetail: String? = null,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.securityHealthTitle,
        headerIcon = AppIcons.VerifiedUser,
        headerIconTint = relayStatus.statusColor(palette)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 480.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            DiagnosticsGroup(strings.networkMeshGroup) {
                val label = relayStatus.statusLabel(strings)
                DiagnosticsRow(
                    icon = AppIcons.Public,
                    title = strings.torRelayLabel,
                    value = if (!relayErrorDetail.isNullOrBlank()) "$label ($relayErrorDetail)" else label,
                    valueColor = relayStatus.statusColor(palette)
                )
                val artiDetails = when (artiState) {
                    is ArtiTorState.Connected -> "Embedded Arti (SOCKS5 :${artiState.socksPort})"
                    is ArtiTorState.Starting -> "${strings.statusConnecting} (${artiState.progress}%)"
                    is ArtiTorState.Error -> "Arti Fallback (Orbot)"
                    is ArtiTorState.Idle -> "Tor SOCKS Ready"
                }
                DiagnosticsRow(AppIcons.Public, strings.torEngineLabel, artiDetails, palette.textSecondary)
                if (artiState is ArtiTorState.Starting) {
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { (artiState.progress / 100f).coerceIn(0f, 1f) },
                        color = palette.connecting,
                        trackColor = palette.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(strings.localMeshPeersLabel, color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MeshPeerTile("LAN", lanPeersCount, Modifier.weight(1f))
                    MeshPeerTile("BLE", blePeersCount, Modifier.weight(1f))
                    MeshPeerTile("Wi-Fi P2P", wifiDirectPeersCount, Modifier.weight(1f))
                }
            }

            DiagnosticsGroup(strings.antiForensicsGroup) {
                DiagnosticsRow(Icons.Default.Lock, strings.screenCaptureBlockLabel, strings.flagSecureActiveValue, palette.connected)
                DiagnosticsRow(
                    AppIcons.Memory,
                    strings.storageModeLabel,
                    if (isEphemeral) strings.storageEphemeralValue else strings.storageKeystoreValue,
                    palette.connected
                )
                DiagnosticsRow(
                    AppIcons.Shield,
                    strings.duressWipeLabel,
                    if (hasDuressPin) strings.armedValue else strings.notSetValue,
                    if (hasDuressPin) palette.connected else palette.textSecondary
                )
            }

            DiagnosticsGroup(strings.cryptoIdentityGroup) {
                DiagnosticsRow(
                    AppIcons.Key,
                    strings.fingerprintLabel,
                    if (myFingerprint.isNotBlank()) myFingerprint.take(16) + "..." else "—",
                    palette.accent
                )
                DiagnosticsRow(
                    Icons.Default.Email,
                    strings.dropIdLabel,
                    if (myDropId.isNotBlank()) myDropId.take(16) + "..." else "—",
                    palette.textSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        PrimaryActionButton(
            text = strings.closeBtn,
            onClick = onDismiss
        )
    }
}

@Composable
private fun MeshPeerTile(label: String, count: Int, modifier: Modifier = Modifier) {
    val palette = GhostTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (count > 0) palette.connectedSoft else palette.surfaceVariant.copy(alpha = 0.7f))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = count.toString(),
            style = TabularMonoStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
            color = if (count > 0) palette.connected else palette.textPrimary
        )
        Text(
            text = label,
            fontSize = 10.5.sp,
            color = palette.textSecondary,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun DiagnosticsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    val palette = GhostTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Text(title, color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun DiagnosticsRow(icon: ImageVector, title: String, value: String, valueColor: Color) {
    val palette = GhostTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(title, color = palette.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
            Text(value, color = valueColor, fontSize = 11.5.sp)
        }
    }
}
