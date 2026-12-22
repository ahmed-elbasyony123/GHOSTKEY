package com.ghostkey.app.ui.screens.chats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.data.QuickReactionsCodec
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.GhostModalSheet
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickReactionsEditorSheet(
    currentReactions: List<String>,
    onSave: (List<String>) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()

    var selected by remember(currentReactions) {
        mutableStateOf(QuickReactionsCodec.normalize(currentReactions))
    }
    var customInput by remember { mutableStateOf("") }
    var limitWarning by remember { mutableStateOf(false) }

    fun addEmoji(raw: String) {
        val clean = raw.trim()
        if (clean.isEmpty() || clean.length > QuickReactionsCodec.MAX_EMOJI_LENGTH) return
        if (clean in selected) {
            customInput = ""
            return
        }
        if (selected.size >= QuickReactionsCodec.MAX_QUICK_REACTIONS) {
            limitWarning = true
            haptics.tick()
            return
        }
        limitWarning = false
        selected = selected + clean
        customInput = ""
        haptics.tap()
    }

    val isRtl = GhostTheme.isRtl
    val cardBorder = if (palette.isDark) Color.White.copy(alpha = 0.16f) else palette.divider
    val inputBorder = if (palette.isDark) Color.White.copy(alpha = 0.24f) else palette.divider

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.quickReactionsTitle,
        subtitle = strings.quickReactionsSubtitle,
        headerIcon = AppIcons.Chat,
        headerIconTint = palette.accent,
        showCloseButton = true
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = strings.quickReactionsHint,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.accentSoft)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "\u2066${selected.size} / ${QuickReactionsCodec.MAX_QUICK_REACTIONS}\u2069",
                        color = palette.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Active quick reactions wrapping grid (all active emojis visible with zero clipping)
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.surface)
                    .border(0.85.dp, cardBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                selected.forEach { emoji ->
                    val canRemove = selected.size > QuickReactionsCodec.MIN_QUICK_REACTIONS
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.accentSoft)
                            .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .clickable(enabled = canRemove) {
                                haptics.tick()
                                limitWarning = false
                                selected = selected.filterNot { it == emoji }
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(text = emoji, fontSize = 19.sp)
                            if (canRemove) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (limitWarning) {
                Text(
                    text = strings.quickReactionsMaxNotice,
                    color = palette.error,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Custom emoji entry
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customInput,
                    onValueChange = { if (it.length <= QuickReactionsCodec.MAX_EMOJI_LENGTH) customInput = it },
                    placeholder = { Text(strings.quickReactionsCustomPlaceholder, fontSize = 13.sp, color = palette.textTertiary) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = inputBorder,
                        focusedContainerColor = palette.surface,
                        unfocusedContainerColor = palette.surface,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary
                    ),
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = { addEmoji(customInput) },
                    enabled = customInput.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    border = if (customInput.isBlank()) {
                        BorderStroke(
                            1.dp,
                            if (palette.isDark) Color.White.copy(alpha = 0.14f) else palette.divider.copy(alpha = 0.65f)
                        )
                    } else {
                        null
                    },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = palette.accentSoft,
                        contentColor = palette.accent,
                        disabledContainerColor = palette.surface,
                        disabledContentColor = palette.textSecondary.copy(alpha = 0.68f)
                    ),
                    modifier = Modifier.heightIn(min = 50.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.quickReactionsAddBtn, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // Curated emoji pool
            Text(
                text = if (isRtl) "مقترحة" else "Suggested",
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.surface)
                    .border(0.85.dp, cardBorder, RoundedCornerShape(16.dp))
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickReactionsCodec.CURATED_REACTION_POOL.forEach { emoji ->
                    val isActive = emoji in selected
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(if (isActive) palette.accentSoft else palette.surfaceVariant.copy(alpha = 0.55f))
                            .then(
                                if (isActive) Modifier.border(1.25.dp, palette.accent, CircleShape)
                                else Modifier
                            )
                            .clickable {
                                if (isActive) {
                                    if (selected.size > QuickReactionsCodec.MIN_QUICK_REACTIONS) {
                                        haptics.tick()
                                        limitWarning = false
                                        selected = selected.filterNot { it == emoji }
                                    }
                                } else {
                                    addEmoji(emoji)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = emoji, fontSize = 20.sp)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        haptics.tap()
                        onReset()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, inputBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = palette.surfaceVariant.copy(alpha = if (palette.isDark) 0.4f else 0.55f),
                        contentColor = palette.textPrimary
                    ),
                    modifier = Modifier.heightIn(min = 52.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.quickReactionsResetBtn, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                PrimaryActionButton(
                    text = strings.saveBtn,
                    onClick = {
                        haptics.confirm()
                        onSave(selected)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
