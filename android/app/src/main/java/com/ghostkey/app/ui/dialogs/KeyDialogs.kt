package com.ghostkey.app.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.GhostDialogCard
import com.ghostkey.app.ui.components.GhostModalSheet
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.ui.theme.TabularMonoStyle

@Composable
fun SafetyCodeDialog(
    safetyNumber: String,
    recipientFingerprint: String,
    isPeerVerified: Boolean,
    onVerificationChanged: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.safetyCodeAction,
        subtitle = strings.safetyCodeGuide,
        headerIcon = AppIcons.VerifiedUser,
        headerIconTint = palette.connected
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.surface)
                .border(1.dp, palette.connected.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .padding(18.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = safetyNumber,
                style = TabularMonoStyle.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                    lineHeight = 25.sp,
                    textDirection = TextDirection.Ltr
                ),
                color = palette.textPrimary,
                textAlign = TextAlign.Center
            )
        }

        if (recipientFingerprint.isNotBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isPeerVerified) palette.connectedSoft else palette.surface)
                    .toggleable(
                        value = isPeerVerified,
                        role = Role.Checkbox,
                        onValueChange = { checked ->
                            haptics.confirm()
                            onVerificationChanged(checked)
                        }
                    )
                    .padding(horizontal = 10.dp, vertical = 10.dp)
            ) {
                Checkbox(
                    checked = isPeerVerified,
                    onCheckedChange = null,
                    colors = CheckboxDefaults.colors(checkedColor = palette.connected)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = strings.markPeerVerifiedLabel,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isPeerVerified) palette.connected else palette.textPrimary,
                    fontSize = 14.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        PrimaryActionButton(
            text = strings.doneBtn,
            onClick = onDismiss
        )
    }
}

@Composable
fun NewIdentityConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val strings = GhostTheme.strings
    GhostDialogCard(
        onDismiss = onDismiss,
        title = strings.generateNewIdentityTitle,
        body = strings.replaceIdentityWarning,
        confirmText = strings.replaceIdentityBtn,
        cancelText = strings.cancelBtn,
        onConfirm = onConfirm,
        isDestructive = true
    )
}
