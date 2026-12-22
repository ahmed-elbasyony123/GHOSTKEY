package com.ghostkey.app.ui.screens.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.RelayTestState
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.icons.ExtraIcons
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.motion.shakeOnError
import com.ghostkey.app.ui.motion.staggeredEntrance
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.util.GhostKeyUtils

@Composable
internal fun IdentityRelayStep(
    alias: String,
    onAliasChange: (String) -> Unit,
    relayUrl: String,
    onRelayUrlChange: (String) -> Unit,
    ephemeralMode: Boolean,
    onEphemeralChange: (Boolean) -> Unit,
    relayTestState: RelayTestState,
    onTestRelay: () -> Unit,
    onOpenImportRelay: () -> Unit = {},
    onOpenRelayWizard: () -> Unit = {},
    onContinue: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val context = LocalContext.current
    val haptics = rememberGhostHaptics()
    val ephemeralBorderColor by animateColorAsState(
        targetValue = if (ephemeralMode) palette.accent else palette.divider,
        animationSpec = tween(220),
        label = "EphemeralBorder"
    )

    LaunchedEffect(relayTestState) {
        when (relayTestState) {
            is RelayTestState.Success -> haptics.confirm()
            is RelayTestState.Failed -> haptics.reject()
            else -> Unit
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.staggeredEntrance(0),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = strings.identityTitle,
                    color = palette.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = strings.identitySubtitle,
                    color = palette.textSecondary,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(modifier = Modifier.staggeredEntrance(1)) {
                val fieldUnfocusedBorder = if (palette.isDark) {
                    palette.divider
                } else {
                    palette.textSecondary.copy(alpha = 0.42f)
                }
                OutlinedTextField(
                    value = alias,
                    onValueChange = onAliasChange,
                    label = { Text(strings.displayNameLabel) },
                    placeholder = { Text(strings.displayNamePlaceholder, color = palette.textTertiary) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = fieldUnfocusedBorder,
                        focusedContainerColor = palette.surface,
                        unfocusedContainerColor = palette.surface,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = relayUrl,
                    onValueChange = { onRelayUrlChange(it.trim()) },
                    label = { Text(strings.relayUrlLabel) },
                    placeholder = { Text(strings.relayUrlPlaceholder, color = palette.textTertiary) },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        textDirection = TextDirection.Ltr
                    ),
                    trailingIcon = {
                        if (relayUrl.isNotBlank()) {
                            IconButton(onClick = {
                                haptics.tick()
                                onRelayUrlChange("")
                            }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = strings.clearKeyLabel,
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else {
                            IconButton(onClick = {
                                GhostKeyUtils.readClipboardText(context)?.trim()?.takeIf { it.isNotBlank() }?.let {
                                    haptics.tap()
                                    onRelayUrlChange(it)
                                }
                            }) {
                                Icon(AppIcons.ContentPaste, contentDescription = strings.pasteFromClipboardBtn, tint = palette.accent)
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = fieldUnfocusedBorder,
                        focusedContainerColor = palette.surface,
                        unfocusedContainerColor = palette.surface,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                TextButton(
                    onClick = {
                        haptics.tap()
                        onOpenRelayWizard()
                    },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = ExtraIcons.InfoOutline,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.noRelayYetBtn,
                        color = palette.accent,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val canTestRelay = relayUrl.isNotBlank() && relayTestState !is RelayTestState.Testing
            val isRtl = GhostTheme.isRtl
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(2),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = {
                            haptics.tap()
                            onOpenImportRelay()
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = palette.accentSoft,
                            contentColor = palette.accent
                        ),
                        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.35f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.QrCodeScanner,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isRtl) "استيراد QR" else "Import QR",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            haptics.tap()
                            onTestRelay()
                        },
                        enabled = canTestRelay,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = palette.accent,
                            disabledContainerColor = if (palette.isDark) {
                                Color.Transparent
                            } else {
                                palette.surfaceVariant.copy(alpha = 0.65f)
                            },
                            disabledContentColor = if (palette.isDark) {
                                palette.textTertiary
                            } else {
                                palette.textSecondary.copy(alpha = 0.85f)
                            }
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (canTestRelay) {
                                palette.accent.copy(alpha = 0.45f)
                            } else if (palette.isDark) {
                                palette.divider
                            } else {
                                palette.textSecondary.copy(alpha = 0.42f)
                            }
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                    ) {
                        if (relayTestState is RelayTestState.Testing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = palette.accent
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.testingConnection,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = if (isRtl) "اختبار الاتصال" else "Test Relay",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                AnimatedContent(
                    targetState = relayTestState,
                    transitionSpec = {
                        (fadeIn(tween(180)) + scaleIn(initialScale = 0.94f, animationSpec = GhostSprings.Bouncy)) togetherWith
                            fadeOut(tween(120))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .shakeOnError(relayTestState is RelayTestState.Failed, key = relayTestState),
                    label = "RelayTestResult"
                ) { testState ->
                    when (testState) {
                        is RelayTestState.Success -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = palette.connected, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${strings.connectionOkPrefix} (${testState.latencyMs} ${strings.latencyMsUnit})",
                                    color = palette.connected,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        is RelayTestState.Failed -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = palette.error, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${strings.connectionFailedPrefix}: ${testState.reason}",
                                    color = palette.error,
                                    fontSize = 12.5.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        else -> Box(Modifier.height(1.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, ephemeralBorderColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(3)
            ) {
                Row(
                    modifier = Modifier
                        .toggleable(
                            value = ephemeralMode,
                            role = Role.Switch,
                            onValueChange = {
                                haptics.tick()
                                onEphemeralChange(it)
                            }
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.ephemeralToggleTitle,
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = strings.ephemeralToggleSubtitle,
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = ephemeralMode,
                        onCheckedChange = null,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = palette.accentText,
                            checkedTrackColor = palette.accent,
                            uncheckedThumbColor = palette.textSecondary,
                            uncheckedTrackColor = palette.surfaceVariant
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }

        HorizontalDivider(
            color = palette.divider.copy(alpha = if (palette.isDark) 0.7f else 0.55f),
            thickness = 0.75.dp
        )

        Spacer(modifier = Modifier.height(10.dp))

        if (alias.isBlank()) {
            Text(
                text = if (GhostTheme.isRtl) "أدخل اسماً مستعاراً للمتابعة" else "Enter a display name to continue",
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            )
        }

        PrimaryActionButton(
            text = strings.continueBtn,
            enabled = alias.isNotBlank(),
            onClick = {
                haptics.confirm()
                onContinue()
            }
        )

        Spacer(modifier = Modifier.height(8.dp))
    }
}
