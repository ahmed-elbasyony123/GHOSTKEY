package com.ghostkey.app.ui.dialogs

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.net.ArtiTorState
import com.ghostkey.app.net.RelayInfo
import com.ghostkey.app.net.RelayStatus
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.GhostModalSheet
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.icons.ExtraIcons
import com.ghostkey.app.ui.motion.rememberGhostHaptics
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
    activeRelayUrl: String = "",
    backupRelayUrl: String = "",
    relayInfo: RelayInfo? = null,
    relayInfoLoading: Boolean = false,
    onRefreshRelayInfo: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberGhostHaptics()
    val controlBorder = if (palette.isDark) Color.White.copy(alpha = 0.24f) else palette.divider
    val copyToClipboard: (String, String) -> Unit = { label, value ->
        haptics.confirm()
        com.ghostkey.app.security.SecurityLockManager.copySensitiveToClipboard(context, label, value, scope)
    }

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.securityHealthTitle,
        headerIcon = AppIcons.VerifiedUser,
        headerIconTint = relayStatus.statusColor(palette),
        showCloseButton = true
    ) {
        val isRtl = GhostTheme.isRtl
        val isAllHealthy = relayStatus == RelayStatus.CONNECTED
        val verdictTint = if (isAllHealthy) palette.connected else palette.connecting
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isAllHealthy) palette.connectedSoft else palette.connectingSoft)
                    .border(0.75.dp, verdictTint.copy(alpha = 0.42f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = AppIcons.VerifiedUser,
                    contentDescription = null,
                    tint = verdictTint,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (isAllHealthy) {
                        if (isRtl) "جميع الحمايات الأساسية نشطة" else "All core protections active"
                    } else {
                        if (isRtl) "جارٍ الاتصال بـ Tor · الحمايات المحلية نشطة" else "Connecting to Tor · Local protections active"
                    },
                    color = verdictTint,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            DiagnosticsGroup(strings.networkMeshGroup) {
                val label = relayStatus.statusLabel(strings)
                DiagnosticsRow(
                    icon = AppIcons.Public,
                    title = strings.torRelayLabel,
                    value = if (!relayErrorDetail.isNullOrBlank()) "$label ($relayErrorDetail)" else label,
                    valueColor = relayStatus.statusColor(palette),
                    iconTint = relayStatus.statusColor(palette)
                )
                val artiDetails = when (artiState) {
                    is ArtiTorState.Connected -> {
                        if (isRtl) "${strings.torEngineArtiLabel} · متصل (منفذ محلي ${artiState.socksPort})"
                        else "${strings.torEngineArtiLabel} · Connected (local port ${artiState.socksPort})"
                    }
                    is ArtiTorState.Starting -> "${strings.statusConnecting} (${artiState.progress}%)"
                    is ArtiTorState.Error -> strings.torEngineFallbackLabel
                    is ArtiTorState.Idle -> strings.torEngineSocksReadyLabel
                }
                DiagnosticsRow(
                    icon = ExtraIcons.Tune,
                    title = strings.torEngineLabel,
                    value = artiDetails,
                    valueColor = if (artiState is ArtiTorState.Connected) palette.connected else palette.textSecondary,
                    iconTint = if (artiState is ArtiTorState.Connected) palette.connected else palette.textSecondary
                )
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
                    MeshPeerTile(strings.meshLanShort, lanPeersCount, Modifier.weight(1f))
                    MeshPeerTile(strings.meshBleShort, blePeersCount, Modifier.weight(1f))
                    MeshPeerTile(strings.meshWifiP2pShort, wifiDirectPeersCount, Modifier.weight(1f))
                }
            }

            DiagnosticsGroup(strings.antiForensicsGroup) {
                DiagnosticsRow(Icons.Default.Lock, strings.screenCaptureBlockLabel, strings.flagSecureActiveValue, palette.connected, iconTint = palette.connected)
                DiagnosticsRow(
                    AppIcons.Memory,
                    strings.storageModeLabel,
                    if (isEphemeral) strings.storageEphemeralValue else strings.storageKeystoreValue,
                    palette.connected,
                    iconTint = palette.connected
                )
                DiagnosticsRow(
                    AppIcons.Shield,
                    strings.duressWipeLabel,
                    if (hasDuressPin) strings.armedValue else strings.notSetValue,
                    if (hasDuressPin) palette.connected else palette.textSecondary,
                    iconTint = if (hasDuressPin) palette.connected else palette.textSecondary
                )
            }

            DiagnosticsGroup(strings.cryptoIdentityGroup) {
                val fpChunks = myFingerprint.replace(Regex("\\s+"), "").uppercase().chunked(4)
                val fullFp = when {
                    fpChunks.size == 10 -> "${fpChunks.take(5).joinToString(" ")}\n${fpChunks.drop(5).joinToString(" ")}"
                    fpChunks.size == 8 -> "${fpChunks.take(4).joinToString(" ")}\n${fpChunks.drop(4).joinToString(" ")}"
                    else -> fpChunks.joinToString(" ")
                }
                DiagnosticsRow(
                    icon = AppIcons.Key,
                    title = strings.fingerprintLabel,
                    value = if (myFingerprint.isNotBlank()) fullFp else "—",
                    valueColor = palette.accent,
                    isMonospaceLtr = myFingerprint.isNotBlank(),
                    maxLines = 2,
                    iconTint = palette.accent,
                    onCopy = if (myFingerprint.isNotBlank()) {
                        { copyToClipboard("PGP Fingerprint", myFingerprint) }
                    } else null
                )
                DiagnosticsRow(
                    icon = Icons.Default.Email,
                    title = strings.dropIdLabel,
                    value = if (myDropId.isNotBlank()) "\u2066${myDropId}\u2069" else "—",
                    valueColor = palette.textSecondary,
                    isMonospaceLtr = myDropId.isNotBlank(),
                    maxLines = 2,
                    iconTint = palette.accent,
                    onCopy = if (myDropId.isNotBlank()) {
                        { copyToClipboard("Drop ID", myDropId) }
                    } else null
                )
            }

            DiagnosticsGroup(strings.relayTrustSectionTitle) {
                val displayActiveUrl = if (activeRelayUrl.length > 32 && activeRelayUrl.contains(".onion")) {
                    "${activeRelayUrl.take(17)}…${activeRelayUrl.takeLast(12)}"
                } else {
                    activeRelayUrl.replace("://", "://\u2060")
                }
                DiagnosticsRow(
                    icon = AppIcons.Public,
                    title = strings.activeRelayLabel,
                    value = if (activeRelayUrl.isNotBlank()) "\u2066$displayActiveUrl\u2069" else strings.noneConfiguredValue,
                    valueColor = if (activeRelayUrl.isNotBlank()) palette.accent else palette.textSecondary,
                    isMonospaceLtr = activeRelayUrl.isNotBlank(),
                    maxLines = 1,
                    onCopy = if (activeRelayUrl.isNotBlank()) {
                        { copyToClipboard("Active Relay", activeRelayUrl) }
                    } else null
                )
                val displayBackupUrl = if (backupRelayUrl.length > 32 && backupRelayUrl.contains(".onion")) {
                    "${backupRelayUrl.take(17)}…${backupRelayUrl.takeLast(12)}"
                } else {
                    backupRelayUrl.replace("://", "://\u2060")
                }
                DiagnosticsRow(
                    icon = AppIcons.Public,
                    title = strings.backupRelayDisplayLabel,
                    value = if (backupRelayUrl.isNotBlank()) "\u2066$displayBackupUrl\u2069" else strings.noneConfiguredValue,
                    valueColor = if (backupRelayUrl.isNotBlank()) palette.textPrimary else palette.textSecondary,
                    isMonospaceLtr = backupRelayUrl.isNotBlank(),
                    maxLines = 1,
                    onCopy = if (backupRelayUrl.isNotBlank()) {
                        { copyToClipboard("Backup Relay", backupRelayUrl) }
                    } else null
                )
                val hasBuildHash = !relayInfoLoading && !relayInfo?.buildSha256.isNullOrBlank()
                DiagnosticsRow(
                    icon = AppIcons.VerifiedUser,
                    title = strings.relayBuildHashLabel,
                    value = when {
                        relayInfoLoading -> strings.testingConnection
                        !relayInfo?.buildSha256.isNullOrBlank() -> "\u2066${relayInfo!!.buildSha256}\u2069"
                        else -> strings.unavailableValue
                    },
                    valueColor = if (hasBuildHash) palette.connected else palette.textSecondary,
                    isMonospaceLtr = hasBuildHash,
                    maxLines = 2,
                    onCopy = if (hasBuildHash) {
                        { copyToClipboard("Build SHA-256", relayInfo!!.buildSha256) }
                    } else null
                )
                if (relayInfo != null) {
                    DiagnosticsRow(
                        AppIcons.Memory,
                        strings.relayRamOnlyLabel,
                        if (relayInfo.ramOnly) strings.relayRamOnlyYes else strings.notSetValue,
                        palette.connected
                    )
                    DiagnosticsRow(
                        AppIcons.Shield,
                        strings.relayWebUiServingLabel,
                        if (relayInfo.webUiEnabled) strings.relayWebUiEnabledValue else strings.relayWebUiDisabledValue,
                        if (relayInfo.webUiEnabled) palette.connecting else palette.connected
                    )
                }
                Spacer(Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.connectingSoft)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(strings.relayCanObserveTitle, color = palette.connecting, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(strings.relayCanObserveItems, color = palette.textSecondary, fontSize = 11.sp, lineHeight = 15.sp)
                }
                Spacer(Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.connectedSoft)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(strings.relayCannotObserveTitle, color = palette.connected, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(strings.relayCannotObserveItems, color = palette.textSecondary, fontSize = 11.sp, lineHeight = 15.sp)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onRefreshRelayInfo,
                    enabled = !relayInfoLoading && (activeRelayUrl.isNotBlank() || backupRelayUrl.isNotBlank()),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, controlBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.refreshBtn, fontSize = 12.sp, fontFamily = FontFamily.SansSerif)
                }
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
    val borderColor = if (palette.isDark) Color.White.copy(alpha = 0.14f) else palette.divider
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.surface)
            .border(0.85.dp, borderColor, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Text(title, color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun DiagnosticsRow(
    icon: ImageVector,
    title: String,
    value: String,
    valueColor: Color,
    isMonospaceLtr: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
    iconTint: Color? = null,
    onCopy: (() -> Unit)? = null
) {
    val palette = GhostTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = iconTint ?: palette.textSecondary, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = palette.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
            Text(
                text = value,
                color = valueColor,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                style = if (isMonospaceLtr) {
                    LocalTextStyle.current.copy(
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace
                    )
                } else {
                    LocalTextStyle.current.copy(fontSize = 11.5.sp)
                }
            )
        }
        if (onCopy != null) {
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(
                onClick = onCopy,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = AppIcons.ContentCopy,
                    contentDescription = GhostTheme.strings.copyBtn,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}
