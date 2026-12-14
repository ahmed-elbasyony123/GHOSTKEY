package com.ghostkey.relay.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.relay.R
import com.ghostkey.relay.service.RelayScheduleConfig
import com.ghostkey.relay.service.RelayServiceSnapshot
import com.ghostkey.relay.service.RelayUiMode
import com.ghostkey.relay.tor.ArtiRelayNative
import com.ghostkey.relay.tor.OnionServiceMode
import com.ghostkey.relay.tor.OnionServiceState
import com.ghostkey.relay.tor.OrbotLoopbackBridgeBackend
import com.ghostkey.relay.tor.TransportBackendType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun RelayScreen(
    snapshot: RelayServiceSnapshot,
    uiMode: RelayUiMode,
    scheduleConfig: RelayScheduleConfig,
    selectedMode: OnionServiceMode,
    selectedBackend: TransportBackendType,
    orbotOnionInput: String,
    autoStartOnBoot: Boolean,
    webUiEnabled: Boolean,
    isBatteryExempt: Boolean,
    isDarkTheme: Boolean,
    languageCode: String,
    onSelectUiMode: (RelayUiMode) -> Unit,
    onSaveSchedule: (RelayScheduleConfig) -> Unit,
    onSelectMode: (OnionServiceMode) -> Unit,
    onSelectBackend: (TransportBackendType) -> Unit,
    onOrbotOnionInputChange: (String) -> Unit,
    onToggleAutoStartOnBoot: (Boolean) -> Unit,
    onToggleWebUi: (Boolean) -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onToggleTheme: () -> Unit,
    onToggleLanguage: () -> Unit,
    onStartRelay: () -> Unit,
    onStopRelay: () -> Unit,
    onRotateOnion: () -> Unit,
    onCopyAddress: (String) -> Unit,
    onSendToGhostKey: (String) -> Unit,
    onShareAddress: (String) -> Unit,
    onCopyBuildHash: (String) -> Unit
) {
    val strings = remember(languageCode) { relayStringsFor(languageCode) }
    val palette = if (isDarkTheme) DarkRelayPalette else LightRelayPalette
    val layoutDirection = if (strings.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    val colorScheme = if (isDarkTheme) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.accentText,
            background = palette.background,
            surface = palette.surface,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            error = palette.error
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.accentText,
            background = palette.background,
            surface = palette.surface,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            error = palette.error
        )
    }

    MaterialTheme(colorScheme = colorScheme) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = palette.background
            ) {
                val activeUrl = snapshot.activeUrl
                val transportState = snapshot.transportState
                val isBootstrapping = transportState is OnionServiceState.Bootstrapping
                val isRunning = snapshot.isRunning || isBootstrapping
                val orbotValid = OrbotLoopbackBridgeBackend.normalizeV3OnionHost(orbotOnionInput) != null
                val canStart = selectedBackend != TransportBackendType.ORBOT_TOR_BRIDGE || orbotValid

                var showScheduleDialog by remember { mutableStateOf(false) }
                var batteryGateSkipped by remember { mutableStateOf(false) }
                LaunchedEffect(isBatteryExempt) {
                    if (isBatteryExempt) batteryGateSkipped = false
                }

                var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
                LaunchedEffect(activeUrl) {
                    qrBitmap = if (!activeUrl.isNullOrBlank()) {
                        withContext(Dispatchers.Default) {
                            RelayQrGenerator.generateRelayQrBitmap(activeUrl, sizePx = 512)
                        }
                    } else {
                        null
                    }
                }

                if (uiMode == RelayUiMode.SIMPLE) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .systemBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        HeaderBar(
                            strings = strings,
                            palette = palette,
                            isDarkTheme = isDarkTheme,
                            onToggleLanguage = onToggleLanguage,
                            onToggleTheme = onToggleTheme
                        )

                        UiModeSwitcher(
                            strings = strings,
                            palette = palette,
                            uiMode = uiMode,
                            onSelectUiMode = onSelectUiMode
                        )

                        if (!isBatteryExempt && !batteryGateSkipped) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                SimpleBatteryGateCard(
                                    strings = strings,
                                    palette = palette,
                                    onGrantPermission = onRequestBatteryExemption,
                                    onSkip = { batteryGateSkipped = true }
                                )
                            }
                        } else if (activeUrl.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                SimpleControlsView(
                                    strings = strings,
                                    palette = palette,
                                    snapshot = snapshot,
                                    scheduleConfig = scheduleConfig,
                                    isRunning = isRunning,
                                    canStart = canStart,
                                    onStartRelay = onStartRelay,
                                    onStopRelay = onStopRelay,
                                    onOpenSchedule = { showScheduleDialog = true }
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                SimpleControlsView(
                                    strings = strings,
                                    palette = palette,
                                    snapshot = snapshot,
                                    scheduleConfig = scheduleConfig,
                                    isRunning = isRunning,
                                    canStart = canStart,
                                    onStartRelay = onStartRelay,
                                    onStopRelay = onStopRelay,
                                    onOpenSchedule = { showScheduleDialog = true }
                                )
                                ActiveRelayAddressCard(
                                    strings = strings,
                                    palette = palette,
                                    activeUrl = activeUrl,
                                    qrBitmap = qrBitmap,
                                    isTorEncrypted = (transportState as? OnionServiceState.Running)?.isTorEncrypted == true,
                                    canRotateOnion = snapshot.backendType == TransportBackendType.EMBEDDED_ARTI,
                                    onCopyAddress = { onCopyAddress(activeUrl) },
                                    onSendToGhostKey = { onSendToGhostKey(activeUrl) },
                                    onShareAddress = { onShareAddress(activeUrl) },
                                    onRotateOnion = onRotateOnion
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                            }
                        }
                    }
                } else {
                    val scrollState = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .systemBarsPadding()
                            .verticalScroll(scrollState)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Header: Owly Emblem + Title + Language & Theme Pills
                        HeaderBar(
                            strings = strings,
                            palette = palette,
                            isDarkTheme = isDarkTheme,
                            onToggleLanguage = onToggleLanguage,
                            onToggleTheme = onToggleTheme
                        )

                        // Simple / Pro Mode Switcher
                        UiModeSwitcher(
                            strings = strings,
                            palette = palette,
                            uiMode = uiMode,
                            onSelectUiMode = onSelectUiMode
                        )

                        // Primary Start / Stop Card + Live Status Indicator
                        ControlCard(
                            strings = strings,
                            palette = palette,
                            snapshot = snapshot,
                            isRunning = isRunning,
                            canStart = canStart,
                            onStartRelay = onStartRelay,
                            onStopRelay = onStopRelay
                        )

                        // Pro Schedule Summary Card
                        ProScheduleCard(
                            strings = strings,
                            palette = palette,
                            scheduleConfig = scheduleConfig,
                            onOpenSchedule = { showScheduleDialog = true }
                        )

                        // Mode Selector Pills (Spare Device vs Same-Device / Ad-Hoc)
                        ModeSelectorCard(
                            strings = strings,
                            palette = palette,
                            selectedMode = selectedMode,
                            isRunning = isRunning,
                            isBatteryExempt = isBatteryExempt,
                            autoStartOnBoot = autoStartOnBoot,
                            onSelectMode = onSelectMode,
                            onRequestBatteryExemption = onRequestBatteryExemption,
                            onToggleAutoStartOnBoot = onToggleAutoStartOnBoot
                        )

                        // Transport Backend Selector
                        TransportSelectorCard(
                            strings = strings,
                            palette = palette,
                            selectedBackend = selectedBackend,
                            isRunning = isRunning,
                            orbotOnionInput = orbotOnionInput,
                            orbotValid = orbotValid,
                            onSelectBackend = onSelectBackend,
                            onOrbotOnionInputChange = onOrbotOnionInputChange
                        )

                        // Optional Web Client Serving Card (OFF by default)
                        WebUiCard(
                            strings = strings,
                            palette = palette,
                            webUiEnabled = webUiEnabled,
                            isRunning = isRunning,
                            isLive = isRunning && snapshot.webUiEnabled,
                            onToggleWebUi = onToggleWebUi
                        )

                        // Active Relay Address + QR Code + Copy / Send / Share
                        if (!activeUrl.isNullOrBlank()) {
                            ActiveRelayAddressCard(
                                strings = strings,
                                palette = palette,
                                activeUrl = activeUrl,
                                qrBitmap = qrBitmap,
                                isTorEncrypted = (transportState as? OnionServiceState.Running)?.isTorEncrypted == true,
                                canRotateOnion = snapshot.backendType == TransportBackendType.EMBEDDED_ARTI,
                                onCopyAddress = { onCopyAddress(activeUrl) },
                                onSendToGhostKey = { onSendToGhostKey(activeUrl) },
                                onShareAddress = { onShareAddress(activeUrl) },
                                onRotateOnion = onRotateOnion
                            )
                        }

                        // Live Operational Telemetry Grid (Aggregate Only)
                        TelemetryCard(
                            strings = strings,
                            palette = palette,
                            snapshot = snapshot,
                            onCopyBuildHash = { onCopyBuildHash(snapshot.telemetry.buildSha256) }
                        )

                        // Zero-Inspection Blind Relay Lock Badge
                        ZeroInspectionBadge(strings = strings, palette = palette)

                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }

                if (showScheduleDialog) {
                    RelayScheduleDialog(
                        initialConfig = scheduleConfig,
                        strings = strings,
                        palette = palette,
                        onSave = { updated ->
                            showScheduleDialog = false
                            onSaveSchedule(updated)
                        },
                        onDismiss = { showScheduleDialog = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun UiModeSwitcher(
    strings: RelayStrings,
    palette: RelayPalette,
    uiMode: RelayUiMode,
    onSelectUiMode: (RelayUiMode) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surface)
            .border(1.dp, palette.divider, RoundedCornerShape(14.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        UiModePill(
            label = strings.uiModeSimple,
            selected = uiMode == RelayUiMode.SIMPLE,
            palette = palette,
            modifier = Modifier.weight(1f),
            onClick = { onSelectUiMode(RelayUiMode.SIMPLE) }
        )
        UiModePill(
            label = strings.uiModePro,
            selected = uiMode == RelayUiMode.PRO,
            palette = palette,
            modifier = Modifier.weight(1f),
            onClick = { onSelectUiMode(RelayUiMode.PRO) }
        )
    }
}

@Composable
private fun UiModePill(
    label: String,
    selected: Boolean,
    palette: RelayPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) palette.accentSoft else Color.Transparent)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) palette.accent.copy(alpha = 0.55f) else Color.Transparent,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) palette.accent else palette.textSecondary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun SimpleBatteryGateCard(
    strings: RelayStrings,
    palette: RelayPalette,
    onGrantPermission: () -> Unit,
    onSkip: () -> Unit
) {
    CardContainer(palette = palette) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.warningSoft)
                    .border(1.dp, palette.warning.copy(alpha = 0.4f), RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = palette.warning,
                    modifier = Modifier.size(30.dp)
                )
            }

            Text(
                text = strings.batteryGateTitle,
                color = palette.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Text(
                text = strings.batteryGateBody,
                color = palette.textSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = onGrantPermission,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(15.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.accentText
                )
            ) {
                Text(
                    text = strings.batteryGateAllowButton,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            TextButton(onClick = onSkip) {
                Text(
                    text = strings.batteryGateSkipButton,
                    color = palette.textTertiary,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun SimpleControlsView(
    strings: RelayStrings,
    palette: RelayPalette,
    snapshot: RelayServiceSnapshot,
    scheduleConfig: RelayScheduleConfig,
    isRunning: Boolean,
    canStart: Boolean,
    onStartRelay: () -> Unit,
    onStopRelay: () -> Unit,
    onOpenSchedule: () -> Unit
) {
    val state = snapshot.transportState
    val (statusLabel, statusColor, statusBg) = when (state) {
        OnionServiceState.Stopped -> Triple(strings.statusStopped, palette.textTertiary, palette.surfaceVariant)
        is OnionServiceState.Bootstrapping -> Triple(
            "${strings.statusBootstrapping} (${state.progressPercent}%)",
            palette.warning,
            palette.warningSoft
        )
        is OnionServiceState.Running -> if (state.isTorEncrypted) {
            Triple(strings.statusOnionLive, palette.connected, palette.connectedSoft)
        } else {
            Triple(strings.statusLoopbackLive, palette.warning, palette.warningSoft)
        }
        is OnionServiceState.Error -> Triple(strings.statusError, palette.error, palette.errorSoft)
    }

    CardContainer(palette = palette) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Compact live status badge
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(statusBg)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Text(
                    text = statusLabel,
                    color = statusColor,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (state is OnionServiceState.Bootstrapping) {
                LinearProgressIndicator(
                    progress = { (state.progressPercent.coerceIn(0, 100)) / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = palette.accent,
                    trackColor = palette.surfaceVariant
                )
            }

            if (state is OnionServiceState.Error) {
                Text(
                    text = state.message,
                    color = palette.error,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    textAlign = TextAlign.Center
                )
            }

            // Primary Action 1: Start / Stop Relay
            Button(
                onClick = { if (isRunning) onStopRelay() else onStartRelay() },
                enabled = isRunning || canStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isRunning) palette.error else palette.accent,
                    contentColor = if (isRunning) Color.White else palette.accentText
                )
            ) {
                Icon(
                    imageVector = if (isRunning) Icons.Filled.Close else Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isRunning) strings.stopRelayButton else strings.startRelayButton,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Primary Action 2: Schedule
            OutlinedButton(
                onClick = onOpenSchedule,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (scheduleConfig.enabled) palette.accent else palette.divider
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (scheduleConfig.enabled) palette.accentSoft else palette.surfaceVariant,
                    contentColor = if (scheduleConfig.enabled) palette.accent else palette.textPrimary
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.DateRange,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (scheduleConfig.enabled) {
                        "${strings.scheduleButton} · ${scheduleConfig.formatWindow()}"
                    } else {
                        strings.scheduleButton
                    },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ProScheduleCard(
    strings: RelayStrings,
    palette: RelayPalette,
    scheduleConfig: RelayScheduleConfig,
    onOpenSchedule: () -> Unit
) {
    CardContainer(palette = palette) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                SectionLabel(text = strings.scheduleSectionTitle, palette = palette)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = formatScheduleSummary(scheduleConfig, strings),
                    color = if (scheduleConfig.enabled) palette.connected else palette.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = onOpenSchedule,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (scheduleConfig.enabled) palette.accent else palette.divider),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.DateRange,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = strings.scheduleButton,
                    color = palette.accent,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun HeaderBar(
    strings: RelayStrings,
    palette: RelayPalette,
    isDarkTheme: Boolean,
    onToggleLanguage: () -> Unit,
    onToggleTheme: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.divider, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_relay_owl),
                    contentDescription = strings.appTitle,
                    modifier = Modifier.size(38.dp)
                )
            }
            Column {
                Text(
                    text = strings.appTitle,
                    color = palette.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = strings.appSubtitle,
                    color = palette.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallChipButton(
                label = strings.toggleLanguageLabel,
                palette = palette,
                onClick = onToggleLanguage
            )
            SmallChipButton(
                label = if (isDarkTheme) strings.lightThemeLabel else strings.darkThemeLabel,
                palette = palette,
                onClick = onToggleTheme
            )
        }
    }
}

@Composable
private fun SmallChipButton(
    label: String,
    palette: RelayPalette,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surface)
            .border(1.dp, palette.divider, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = palette.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun ControlCard(
    strings: RelayStrings,
    palette: RelayPalette,
    snapshot: RelayServiceSnapshot,
    isRunning: Boolean,
    canStart: Boolean,
    onStartRelay: () -> Unit,
    onStopRelay: () -> Unit
) {
    val state = snapshot.transportState
    val (statusLabel, statusColor, statusBg) = when (state) {
        OnionServiceState.Stopped -> Triple(strings.statusStopped, palette.textTertiary, palette.surfaceVariant)
        is OnionServiceState.Bootstrapping -> Triple(
            "${strings.statusBootstrapping} (${state.progressPercent}%)",
            palette.warning,
            palette.warningSoft
        )
        is OnionServiceState.Running -> if (state.isTorEncrypted) {
            Triple(strings.statusOnionLive, palette.connected, palette.connectedSoft)
        } else {
            Triple(strings.statusLoopbackLive, palette.warning, palette.warningSoft)
        }
        is OnionServiceState.Error -> Triple(strings.statusError, palette.error, palette.errorSoft)
    }

    CardContainer(palette = palette) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(statusBg)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = statusLabel,
                        color = statusColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (snapshot.localPort > 0) {
                Text(
                    text = "127.0.0.1:${snapshot.localPort}",
                    color = palette.textTertiary,
                    style = LocalTextStyle.current.copy(
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        textDirection = TextDirection.Ltr
                    )
                )
            }
        }

        if (state is OnionServiceState.Bootstrapping) {
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { (state.progressPercent.coerceIn(0, 100)) / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = palette.accent,
                trackColor = palette.surfaceVariant
            )
            if (state.detail.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = state.detail,
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
            }
        }

        if (state is OnionServiceState.Error) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.errorSoft)
                    .padding(10.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = palette.error,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = state.message,
                    color = palette.error,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Button(
            onClick = { if (isRunning) onStopRelay() else onStartRelay() },
            enabled = isRunning || canStart,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isRunning) palette.error else palette.accent,
                contentColor = if (isRunning) Color.White else palette.accentText
            )
        ) {
            Icon(
                imageVector = if (isRunning) Icons.Filled.Close else Icons.Filled.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isRunning) strings.stopRelayButton else strings.startRelayButton,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ModeSelectorCard(
    strings: RelayStrings,
    palette: RelayPalette,
    selectedMode: OnionServiceMode,
    isRunning: Boolean,
    isBatteryExempt: Boolean,
    autoStartOnBoot: Boolean,
    onSelectMode: (OnionServiceMode) -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onToggleAutoStartOnBoot: (Boolean) -> Unit
) {
    CardContainer(palette = palette) {
        SectionLabel(text = strings.modeSectionTitle, palette = palette)
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SelectablePill(
                title = strings.modeSpareDevice,
                selected = selectedMode == OnionServiceMode.SPARE_DEVICE,
                enabled = !isRunning,
                palette = palette,
                modifier = Modifier.weight(1f),
                onClick = { onSelectMode(OnionServiceMode.SPARE_DEVICE) }
            )
            SelectablePill(
                title = strings.modeSameDevice,
                selected = selectedMode == OnionServiceMode.SAME_DEVICE_ADHOC,
                enabled = !isRunning,
                palette = palette,
                modifier = Modifier.weight(1f),
                onClick = { onSelectMode(OnionServiceMode.SAME_DEVICE_ADHOC) }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (selectedMode == OnionServiceMode.SPARE_DEVICE) {
                strings.modeSpareDeviceDesc
            } else {
                strings.modeSameDeviceDesc
            },
            color = palette.textSecondary,
            fontSize = 12.sp
        )

        // Explicit Doze / Battery Optimization Banner
        if (!isBatteryExempt) {
            Spacer(modifier = Modifier.height(10.dp))
            if (selectedMode == OnionServiceMode.SAME_DEVICE_ADHOC) {
                WarningActionBanner(
                    title = strings.dozeWarningTitle,
                    body = strings.dozeWarningBody,
                    actionLabel = strings.batteryOptimizeButton,
                    palette = palette,
                    isError = false,
                    onAction = onRequestBatteryExemption
                )
            } else {
                WarningActionBanner(
                    title = strings.batteryOptimizeWarningTitle,
                    body = strings.batteryOptimizeWarningBody,
                    actionLabel = strings.batteryOptimizeButton,
                    palette = palette,
                    isError = false,
                    onAction = onRequestBatteryExemption
                )
            }
        } else {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = palette.connected,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = strings.batteryExemptBadge,
                    color = palette.connected,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        if (selectedMode == OnionServiceMode.SPARE_DEVICE) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = strings.autoStartOnBootLabel,
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = strings.autoStartOnBootDesc,
                        color = palette.textSecondary,
                        fontSize = 11.sp
                    )
                }
                Switch(
                    checked = autoStartOnBoot,
                    onCheckedChange = onToggleAutoStartOnBoot,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.accentText,
                        checkedTrackColor = palette.accent
                    )
                )
            }
        }
    }
}

@Composable
private fun TransportSelectorCard(
    strings: RelayStrings,
    palette: RelayPalette,
    selectedBackend: TransportBackendType,
    isRunning: Boolean,
    orbotOnionInput: String,
    orbotValid: Boolean,
    onSelectBackend: (TransportBackendType) -> Unit,
    onOrbotOnionInputChange: (String) -> Unit
) {
    CardContainer(palette = palette) {
        SectionLabel(text = strings.transportSectionTitle, palette = palette)
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SelectablePill(
                title = strings.backendArti,
                selected = selectedBackend == TransportBackendType.EMBEDDED_ARTI,
                enabled = !isRunning,
                palette = palette,
                modifier = Modifier.weight(1f),
                onClick = { onSelectBackend(TransportBackendType.EMBEDDED_ARTI) }
            )
            SelectablePill(
                title = strings.backendOrbot,
                selected = selectedBackend == TransportBackendType.ORBOT_TOR_BRIDGE,
                enabled = !isRunning,
                palette = palette,
                modifier = Modifier.weight(1f),
                onClick = { onSelectBackend(TransportBackendType.ORBOT_TOR_BRIDGE) }
            )
            SelectablePill(
                title = strings.backendLoopback,
                selected = selectedBackend == TransportBackendType.LOOPBACK_LOCAL,
                enabled = !isRunning,
                palette = palette,
                modifier = Modifier.weight(1f),
                onClick = { onSelectBackend(TransportBackendType.LOOPBACK_LOCAL) }
            )
        }

        when (selectedBackend) {
            TransportBackendType.EMBEDDED_ARTI -> {
                if (!ArtiRelayNative.isNativeLibraryAvailable) {
                    Spacer(modifier = Modifier.height(10.dp))
                    WarningActionBanner(
                        title = strings.backendArti,
                        body = strings.artiUnavailableNote,
                        actionLabel = null,
                        palette = palette,
                        isError = false,
                        onAction = {}
                    )
                }
            }

            TransportBackendType.ORBOT_TOR_BRIDGE -> {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = orbotOnionInput,
                    onValueChange = onOrbotOnionInputChange,
                    enabled = !isRunning,
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        textDirection = TextDirection.Ltr
                    ),
                    label = { Text(strings.orbotInputLabel, fontSize = 12.sp) },
                    placeholder = {
                        Text(
                            strings.orbotInputPlaceholder,
                            fontSize = 12.sp,
                            color = palette.textTertiary
                        )
                    },
                    isError = orbotOnionInput.isNotBlank() && !orbotValid,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.divider,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary
                    )
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (orbotOnionInput.isNotBlank() && !orbotValid) {
                        strings.orbotInvalidOnionError
                    } else {
                        strings.orbotGuideText
                    },
                    color = if (orbotOnionInput.isNotBlank() && !orbotValid) {
                        palette.error
                    } else {
                        palette.textSecondary
                    },
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }

            TransportBackendType.LOOPBACK_LOCAL -> {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.errorSoft)
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = palette.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = strings.loopbackWarningBanner,
                        color = palette.error,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 15.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun WebUiCard(
    strings: RelayStrings,
    palette: RelayPalette,
    webUiEnabled: Boolean,
    isRunning: Boolean,
    isLive: Boolean,
    onToggleWebUi: (Boolean) -> Unit
) {
    CardContainer(palette = palette) {
        SectionLabel(text = strings.webUiSectionTitle, palette = palette)
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = strings.webUiToggleLabel,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = strings.webUiToggleDesc,
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
            Switch(
                checked = webUiEnabled,
                onCheckedChange = onToggleWebUi,
                enabled = !isRunning,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = palette.accentText,
                    checkedTrackColor = palette.accent
                )
            )
        }
        if (isLive) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = palette.connected,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = strings.webUiLiveHint,
                    color = palette.connected,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        if (isRunning) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = strings.webUiStopToChangeHint,
                color = palette.textTertiary,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun ActiveRelayAddressCard(
    strings: RelayStrings,
    palette: RelayPalette,
    activeUrl: String,
    qrBitmap: Bitmap?,
    isTorEncrypted: Boolean,
    canRotateOnion: Boolean,
    onCopyAddress: () -> Unit,
    onSendToGhostKey: () -> Unit,
    onShareAddress: () -> Unit,
    onRotateOnion: () -> Unit
) {
    CardContainer(palette = palette) {
        SectionLabel(text = strings.activeAddressSectionTitle, palette = palette)
        Spacer(modifier = Modifier.height(12.dp))

        if (qrBitmap != null) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(212.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .border(1.dp, palette.divider, RoundedCornerShape(16.dp))
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = strings.qrContentDescription,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surfaceVariant)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = activeUrl,
                color = if (isTorEncrypted) palette.connected else palette.warning,
                style = LocalTextStyle.current.copy(
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium,
                    textDirection = TextDirection.Ltr
                )
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Three primary actions: Copy · Send · Share
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onCopyAddress,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                border = BorderStroke(1.dp, palette.divider)
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = palette.textPrimary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = strings.actionCopy,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Button(
                onClick = onSendToGhostKey,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.accentText
                )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = strings.actionSendToGhostKey,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedButton(
                onClick = onShareAddress,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                border = BorderStroke(1.dp, palette.divider)
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = null,
                    tint = palette.textPrimary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = strings.actionShare,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (canRotateOnion) {
            Spacer(modifier = Modifier.height(6.dp))
            TextButton(
                onClick = onRotateOnion,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = strings.actionRotateOnion,
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun TelemetryCard(
    strings: RelayStrings,
    palette: RelayPalette,
    snapshot: RelayServiceSnapshot,
    onCopyBuildHash: () -> Unit
) {
    val telemetry = snapshot.telemetry
    val transportSummary = when (val s = snapshot.transportState) {
        OnionServiceState.Stopped -> strings.statusStopped
        is OnionServiceState.Bootstrapping -> "${s.progressPercent}%"
        is OnionServiceState.Running -> if (s.isTorEncrypted) strings.statusOnionLive else strings.statusLoopbackLive
        is OnionServiceState.Error -> strings.statusError
    }

    CardContainer(palette = palette) {
        SectionLabel(text = strings.telemetrySectionTitle, palette = palette)
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val localizedBackend = when (snapshot.backendType) {
                TransportBackendType.EMBEDDED_ARTI -> strings.backendArti
                TransportBackendType.ORBOT_TOR_BRIDGE -> strings.backendOrbot
                TransportBackendType.LOOPBACK_LOCAL -> strings.backendLoopback
            }
            TelemetryCell(
                label = strings.telemetryTransportLabel,
                value = transportSummary,
                subtext = localizedBackend,
                palette = palette,
                modifier = Modifier.weight(1f)
            )
            TelemetryCell(
                label = strings.telemetryUptimeLabel,
                value = formatUptime(telemetry.uptimeMs),
                subtext = if (snapshot.localPort > 0) ":${snapshot.localPort}" else "--",
                palette = palette,
                subtextLtr = true,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TelemetryCell(
                label = strings.telemetrySocketsLabel,
                value = "${telemetry.activeWsSockets} ${strings.telemetrySocketsUnit}",
                subtext = String.format(
                    Locale.US,
                    strings.telemetryDropsFormat,
                    telemetry.activeDrops,
                    telemetry.rendezvousSlots
                ),
                palette = palette,
                modifier = Modifier.weight(1f)
            )
            TelemetryCell(
                label = strings.telemetryRamLabel,
                value = "${telemetry.queuedMessages} ${strings.telemetryMsgsUnit}",
                subtext = "${formatMegabytes(telemetry.totalRamBytes)} / ${formatMegabytes(telemetry.maxRamBytes)} MB",
                palette = palette,
                subtextLtr = true,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surfaceVariant)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = strings.telemetryBuildShaLabel,
                    color = palette.textTertiary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = telemetry.buildSha256.take(16) + "...",
                    color = palette.textPrimary,
                    style = LocalTextStyle.current.copy(
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        textDirection = TextDirection.Ltr
                    )
                )
            }
            TextButton(onClick = onCopyBuildHash) {
                Text(
                    text = strings.copyHashLabel,
                    color = palette.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun TelemetryCell(
    label: String,
    value: String,
    subtext: String,
    palette: RelayPalette,
    subtextLtr: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceVariant)
            .padding(12.dp)
    ) {
        Text(
            text = label,
            color = palette.textTertiary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            color = palette.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtext,
            color = palette.textSecondary,
            style = LocalTextStyle.current.copy(
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                textDirection = if (subtextLtr) TextDirection.Ltr else TextDirection.Content
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ZeroInspectionBadge(
    strings: RelayStrings,
    palette: RelayPalette
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.connectedSoft)
            .border(1.dp, palette.connected.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Lock,
            contentDescription = null,
            tint = palette.connected,
            modifier = Modifier.size(20.dp)
        )
        Column {
            Text(
                text = strings.zeroInspectionBadgeTitle,
                color = palette.connected,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = strings.zeroInspectionBadgeBody,
                color = palette.textSecondary,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun WarningActionBanner(
    title: String,
    body: String,
    actionLabel: String?,
    palette: RelayPalette,
    isError: Boolean,
    onAction: () -> Unit
) {
    val accentColor = if (isError) palette.error else palette.warning
    val bgColor = if (isError) palette.errorSoft else palette.warningSoft
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = title,
                color = accentColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = body,
            color = palette.textPrimary,
            fontSize = 11.sp,
            lineHeight = 16.sp
        )
        if (!actionLabel.isNullOrBlank()) {
            OutlinedButton(
                onClick = onAction,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, accentColor)
            ) {
                Text(
                    text = actionLabel,
                    color = accentColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun SelectablePill(
    title: String,
    selected: Boolean,
    enabled: Boolean,
    palette: RelayPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = if (selected) palette.accentSoft else palette.surfaceVariant
    val borderColor = if (selected) palette.accent else palette.divider
    val textColor = when {
        !enabled && !selected -> palette.textTertiary
        selected -> palette.accent
        else -> palette.textSecondary
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            color = textColor,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CardContainer(
    palette: RelayPalette,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.surface)
            .border(1.dp, palette.divider, RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        content()
    }
}

@Composable
private fun SectionLabel(text: String, palette: RelayPalette) {
    Text(
        text = text,
        color = palette.textTertiary,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp
    )
}

private fun formatUptime(uptimeMs: Long): String {
    val totalSeconds = (uptimeMs / 1_000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
}

private fun formatMegabytes(bytes: Long): String {
    val mb = bytes.coerceAtLeast(0L).toDouble() / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f", mb)
}
