package com.ghostkey.app.ui.dialogs

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.QuickPairUiState
import com.ghostkey.app.crypto.InPersonPairing
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.GhostModalSheet
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.components.SegmentedPillToggle
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.ui.theme.TabularMonoStyle
import com.ghostkey.app.util.GhostKeyUtils
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
internal fun QuickPairDialog(
    state: QuickPairUiState,
    myFingerprint: String,
    onSelectTab: (Int) -> Unit,
    onGenerateInvite: () -> Unit,
    onRedeemInput: (String) -> Unit,
    onConfirmPreview: (accepted: Boolean, customAlias: String) -> Unit,
    onCopyText: (label: String, value: String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val context = LocalContext.current
    val haptics = rememberGhostHaptics()

    var redeemInput by remember { mutableStateOf("") }
    var customAlias by remember(state.previewContact?.dropId) {
        mutableStateOf(state.previewContact?.alias.orEmpty())
    }
    var remainingSec by remember(state.expiresAtMs) {
        mutableLongStateOf(
            state.expiresAtMs?.let { ((it - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L) } ?: 0L
        )
    }
    var copiedFeedbackTarget by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(copiedFeedbackTarget) {
        if (copiedFeedbackTarget != null) {
            delay(1_800L)
            copiedFeedbackTarget = null
        }
    }

    LaunchedEffect(state.expiresAtMs) {
        val exp = state.expiresAtMs ?: return@LaunchedEffect
        while (true) {
            val left = ((exp - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
            remainingSec = left
            if (left <= 0L) break
            delay(1_000L)
        }
    }

    val preview = state.previewContact
    val sasCode = remember(preview?.fingerprint, myFingerprint) {
        if (preview != null && preview.fingerprint.isNotBlank() && myFingerprint.isNotBlank()) {
            InPersonPairing.calculateSas(myFingerprint, preview.fingerprint)
        } else null
    }

    val isRtl = GhostTheme.isRtl
    val controlBorder = if (palette.isDark) Color.White.copy(alpha = 0.22f) else palette.divider

    GhostModalSheet(
        onDismiss = onDismiss,
        title = if (preview != null) strings.quickPairPreviewTitle else strings.quickPairTitle,
        subtitle = if (preview == null) strings.quickPairTabSwitchHint else null,
        headerIcon = if (preview != null) AppIcons.VerifiedUser else AppIcons.Handshake,
        headerIconTint = if (preview != null) palette.connected else palette.accent,
        showCloseButton = true
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (preview != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.surface)
                        .border(1.dp, controlBorder, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = customAlias,
                        onValueChange = { customAlias = it },
                        label = { Text(strings.displayNameLabel) },
                        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedBorderColor = controlBorder,
                            focusedBorderColor = palette.accent,
                            unfocusedContainerColor = palette.surfaceElevated.copy(alpha = 0.5f),
                            focusedContainerColor = palette.surfaceElevated.copy(alpha = 0.65f)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = strings.fingerprintLabel,
                            color = palette.textSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        val fpChunks = preview.fingerprint.replace(Regex("\\s+"), "").uppercase().chunked(4)
                        val fullFp = when {
                            fpChunks.size == 10 -> "${fpChunks.take(5).joinToString(" ")}\n${fpChunks.drop(5).joinToString(" ")}"
                            fpChunks.size == 8 -> "${fpChunks.take(4).joinToString(" ")}\n${fpChunks.drop(4).joinToString(" ")}"
                            else -> fpChunks.joinToString(" ")
                        }
                        Text(
                            text = fullFp,
                            color = palette.textPrimary,
                            style = LocalTextStyle.current.copy(
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                fontFamily = FontFamily.Monospace,
                                textDirection = TextDirection.Ltr
                            )
                        )
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = strings.dropIdLabel,
                            color = palette.textSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "\u2066${preview.dropId}\u2069",
                            color = palette.textPrimary,
                            maxLines = 2,
                            style = LocalTextStyle.current.copy(
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                fontFamily = FontFamily.Monospace,
                                textDirection = TextDirection.Ltr
                            )
                        )
                    }
                }

                if (sasCode != null) {
                    val sasGroups = sasCode.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
                    val sasLines = if (sasGroups.size == 6) {
                        listOf(
                            sasGroups.take(3).joinToString("   "),
                            sasGroups.drop(3).joinToString("   ")
                        )
                    } else {
                        listOf(sasCode)
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.accentSoft)
                            .border(1.dp, palette.accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(strings.safetyCodeAction, color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (isRtl) {
                                "قارن هذا الرمز مع صديقك قبل القبول (يُقرأ من اليسار لليمين)"
                            } else {
                                "Compare this Safety Code with your contact before accepting"
                            },
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center
                        )
                        CompositionLocalProvider(
                            androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                sasLines.forEach { line ->
                                    Text(
                                        text = line,
                                        color = palette.textPrimary,
                                        style = TabularMonoStyle.copy(
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            lineHeight = 22.sp,
                                            textDirection = TextDirection.Ltr
                                        ),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            haptics.reject()
                            onConfirmPreview(false, "")
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, palette.error.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text(strings.quickPairDeclineBtn, color = palette.error, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            haptics.confirm()
                            onConfirmPreview(true, customAlias)
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentText),
                        modifier = Modifier
                            .weight(1.4f)
                            .height(50.dp)
                    ) {
                        Text(strings.quickPairAcceptBtn, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                SegmentedPillToggle(
                    options = listOf(
                        0 to strings.quickPairTabCreate,
                        1 to strings.quickPairTabRedeem
                    ),
                    selected = state.activeTab,
                    onSelect = onSelectTab
                )

                if (state.activeTab == 0) {
                    if (state.generatedCode.isNullOrBlank()) {
                        PrimaryActionButton(
                            text = strings.quickPairGenerateBtn,
                            isLoading = state.isBusy,
                            onClick = {
                                haptics.confirm()
                                onGenerateInvite()
                            }
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(palette.surface)
                                .border(1.dp, palette.accent.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                                .padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = state.generatedCode,
                                color = palette.textPrimary,
                                style = TabularMonoStyle.copy(
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.2.sp,
                                    textDirection = TextDirection.Ltr
                                )
                            )
                            val mins = remainingSec / 60L
                            val secs = remainingSec % 60L
                            val progress = (remainingSec / 300f).coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { progress },
                                color = if (remainingSec > 0) palette.connected else palette.error,
                                trackColor = palette.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth(0.75f)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                            )
                            Text(
                                text = if (remainingSec > 0) String.format(Locale.US, "%d:%02d · %s", mins, secs, strings.quickPairOneUseSuffix) else strings.expiredLabel,
                                color = if (remainingSec > 0) palette.connected else palette.error,
                                style = TabularMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            )
                            val appUrl = state.generatedAppLink.orEmpty()
                            val webUrl = state.generatedWebLink.orEmpty()
                            val shareLink = webUrl.ifBlank { appUrl }
                            Text(
                                text = "\u2066$shareLink\u2069",
                                color = palette.textSecondary,
                                style = LocalTextStyle.current.copy(
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace
                                ),
                                textAlign = TextAlign.Center
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        haptics.confirm()
                                        onCopyText("Invite Link", shareLink)
                                        copiedFeedbackTarget = "link"
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, controlBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (copiedFeedbackTarget == "link") Icons.Default.Check else AppIcons.ContentCopy,
                                        contentDescription = null,
                                        tint = if (copiedFeedbackTarget == "link") palette.connected else palette.accent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (copiedFeedbackTarget == "link") strings.copiedNotice else strings.quickPairCopyLink,
                                        color = if (copiedFeedbackTarget == "link") palette.connected else palette.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        haptics.confirm()
                                        onCopyText("Invite Code", state.generatedCode)
                                        copiedFeedbackTarget = "code"
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, controlBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (copiedFeedbackTarget == "code") Icons.Default.Check else AppIcons.ContentCopy,
                                        contentDescription = null,
                                        tint = if (copiedFeedbackTarget == "code") palette.connected else palette.accent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (copiedFeedbackTarget == "code") strings.copiedNotice else strings.quickPairCopyCode,
                                        color = if (copiedFeedbackTarget == "code") palette.connected else palette.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    haptics.tap()
                                    val msg = buildString {
                                        append("${strings.quickPairShareHeader}\n")
                                        if (webUrl.isNotBlank()) append("$webUrl\n")
                                        if (appUrl.isNotBlank() && appUrl != webUrl) {
                                            append("${strings.quickPairShareAppLink} $appUrl\n")
                                        }
                                        append("${strings.quickPairShareCode} ${state.generatedCode}")
                                    }
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, msg)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, strings.quickPairShareBtn))
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.accent,
                                    contentColor = palette.accentText
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.quickPairShareBtn, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                haptics.tap()
                                onGenerateInvite()
                            },
                            enabled = !state.isBusy,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, controlBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isRtl) "تجديد الرمز" else "Regenerate Code",
                                color = palette.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = redeemInput,
                            onValueChange = { redeemInput = it },
                            label = { Text(strings.quickPairInputPlaceholder) },
                            textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                            shape = RoundedCornerShape(14.dp),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                val pasted = GhostKeyUtils.readClipboardText(context)?.trim().orEmpty()
                                if (pasted.isNotBlank()) {
                                    haptics.confirm()
                                    redeemInput = pasted
                                } else {
                                    haptics.reject()
                                }
                            },
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.surfaceVariant)
                        ) {
                            Icon(AppIcons.ContentPaste, contentDescription = strings.pasteFromClipboardBtn, tint = palette.accent)
                        }
                    }
                    PrimaryActionButton(
                        text = strings.quickPairRedeemBtn,
                        enabled = redeemInput.isNotBlank(),
                        isLoading = state.isBusy,
                        onClick = { onRedeemInput(redeemInput) }
                    )
                }
            }

            if (!state.error.isNullOrBlank()) {
                Text(
                    text = state.error,
                    color = palette.error,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
