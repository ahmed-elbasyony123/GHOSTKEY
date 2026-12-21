package com.ghostkey.app.ui.screens.onboarding

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.GhostModalSheet
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.util.GhostKeyUtils

private enum class RelaySetupScenario {
    PHONE_RELAY,
    SELF_HOST,
    OFFLINE_MESH
}

@Composable
internal fun RelaySetupWizardSheet(
    onOpenImportRelay: () -> Unit,
    onChooseOfflineOnly: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val context = LocalContext.current
    val haptics = rememberGhostHaptics()

    var selectedScenario by remember { mutableStateOf(RelaySetupScenario.PHONE_RELAY) }
    var copiedGuide by remember { mutableStateOf(false) }

    val ghostRelayIntent = remember(context) {
        context.packageManager.getLaunchIntentForPackage("com.ghostkey.relay")
            ?: context.packageManager.getLaunchIntentForPackage("com.ghostkey.relay.debug")
    }

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.relayWizardTitle,
        subtitle = strings.relayWizardSubtitle,
        headerIcon = AppIcons.Public,
        headerIconTint = palette.accent,
        showCloseButton = true
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = strings.relayWizardQuestion,
                color = palette.textSecondary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            )

            WizardOptionCard(
                icon = AppIcons.Memory,
                title = strings.relayWizardOptPhoneTitle,
                subtitle = strings.relayWizardOptPhoneSub,
                selected = selectedScenario == RelaySetupScenario.PHONE_RELAY,
                onClick = {
                    haptics.tick()
                    copiedGuide = false
                    selectedScenario = RelaySetupScenario.PHONE_RELAY
                }
            )

            WizardOptionCard(
                icon = AppIcons.Public,
                title = strings.relayWizardOptServerTitle,
                subtitle = strings.relayWizardOptServerSub,
                selected = selectedScenario == RelaySetupScenario.SELF_HOST,
                onClick = {
                    haptics.tick()
                    copiedGuide = false
                    selectedScenario = RelaySetupScenario.SELF_HOST
                }
            )

            WizardOptionCard(
                icon = AppIcons.Wifi,
                title = strings.relayWizardOptOfflineTitle,
                subtitle = strings.relayWizardOptOfflineSub,
                selected = selectedScenario == RelaySetupScenario.OFFLINE_MESH,
                onClick = {
                    haptics.tick()
                    copiedGuide = false
                    selectedScenario = RelaySetupScenario.OFFLINE_MESH
                }
            )

            Spacer(modifier = Modifier.height(2.dp))

            AnimatedVisibility(
                visible = true,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                val (recTitle, recBody) = when (selectedScenario) {
                    RelaySetupScenario.PHONE_RELAY ->
                        strings.relayWizardRecGhostRelayTitle to strings.relayWizardRecGhostRelayBody
                    RelaySetupScenario.SELF_HOST ->
                        strings.relayWizardRecSelfHostTitle to strings.relayWizardRecSelfHostBody
                    RelaySetupScenario.OFFLINE_MESH ->
                        strings.relayWizardRecOfflineTitle to strings.relayWizardRecOfflineBody
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.accentSoft)
                        .border(1.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = strings.relayWizardRecLabel.uppercase(),
                        color = palette.accent,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = recTitle,
                        color = palette.textPrimary,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = recBody,
                        color = palette.textSecondary,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    when (selectedScenario) {
                        RelaySetupScenario.PHONE_RELAY -> {
                            if (ghostRelayIntent != null) {
                                PrimaryActionButton(
                                    text = strings.relayWizardOpenGhostRelayBtn,
                                    onClick = {
                                        runCatching {
                                            ghostRelayIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            context.startActivity(ghostRelayIntent)
                                        }
                                    }
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    haptics.tap()
                                    onOpenImportRelay()
                                },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(AppIcons.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.relayWizardImportBtn, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        RelaySetupScenario.SELF_HOST -> {
                            OutlinedButton(
                                onClick = {
                                    haptics.confirm()
                                    GhostKeyUtils.copyToClipboard(
                                        context,
                                        "GhostKey Relay Guide",
                                        "https://github.com/ahmed-elbasyony123/ghostkey"
                                    )
                                    copiedGuide = true
                                },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(AppIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (copiedGuide) strings.copiedNotice else strings.relayWizardCopyRepoBtn,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            PrimaryActionButton(
                                text = strings.relayWizardImportBtn,
                                onClick = onOpenImportRelay
                            )
                        }
                        RelaySetupScenario.OFFLINE_MESH -> {
                            PrimaryActionButton(
                                text = strings.relayWizardUseOfflineBtn,
                                onClick = onChooseOfflineOnly
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WizardOptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = GhostTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) palette.surfaceElevated else palette.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 0.75.dp,
            color = if (selected) palette.accent else palette.divider
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) palette.accent else palette.textSecondary,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = palette.textPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    color = palette.textSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .border(1.5.dp, palette.textTertiary.copy(alpha = 0.55f), CircleShape)
                )
            }
        }
    }
}
