package com.ghostkey.app.ui.dialogs

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import java.util.Locale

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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberGhostHaptics()
    val isRtl = GhostTheme.isRtl
    val digitCount = safetyNumber.count(Char::isDigit).coerceAtLeast(1)
    val dynamicSubtitle = if (strings.safetyCodeGuide.contains("%d")) {
        String.format(Locale.US, strings.safetyCodeGuide, digitCount)
    } else {
        strings.safetyCodeGuide
    }
    val controlBorder = if (palette.isDark) Color.White.copy(alpha = 0.22f) else palette.divider

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.safetyCodeAction,
        subtitle = dynamicSubtitle,
        headerIcon = AppIcons.VerifiedUser,
        headerIconTint = palette.connected,
        showCloseButton = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.surface)
                .border(1.dp, palette.connected.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val statusBg = if (isPeerVerified) palette.connectedSoft else palette.connectingSoft
            val statusFg = if (isPeerVerified) palette.connected else palette.connecting
            val statusLabel = if (isPeerVerified) {
                if (isRtl) "موثّق" else "Verified"
            } else {
                if (isRtl) "غير موثّق بعد" else "Unverified"
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(statusBg)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = statusLabel,
                    color = statusFg,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = "\u2066$safetyNumber\u2069",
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
                    .border(
                        1.dp,
                        if (isPeerVerified) palette.connected.copy(alpha = 0.45f) else controlBorder,
                        RoundedCornerShape(14.dp)
                    )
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    haptics.confirm()
                    com.ghostkey.app.security.SecurityLockManager.copySensitiveToClipboard(
                        context,
                        "Safety Code",
                        safetyNumber,
                        scope
                    )
                },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, controlBorder),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
            ) {
                Icon(
                    imageVector = AppIcons.ContentCopy,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isRtl) "نسخ الكود" else "Copy Code",
                    color = palette.textPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            PrimaryActionButton(
                text = strings.doneBtn,
                onClick = onDismiss,
                modifier = Modifier.weight(1.25f)
            )
        }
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
