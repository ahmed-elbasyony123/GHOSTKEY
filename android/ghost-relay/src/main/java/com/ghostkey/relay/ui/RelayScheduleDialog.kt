package com.ghostkey.relay.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ghostkey.relay.service.RelayScheduleConfig

/**
 * Self-contained Material 3 schedule editor dialog for Ghost Relay.
 * Supports same-day & overnight windows, 15-minute step time controls, quick presets,
 * and 7-day weekday bitmask selection — zero external libraries.
 */
@Composable
internal fun RelayScheduleDialog(
    initialConfig: RelayScheduleConfig,
    strings: RelayStrings,
    palette: RelayPalette,
    onSave: (RelayScheduleConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(initialConfig) { mutableStateOf(initialConfig.sanitized()) }
    val sameTimeInvalid = draft.enabled && draft.startTotalMinutes == draft.endTotalMinutes

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val windowView = LocalView.current
        SideEffect {
            val w = (windowView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
            w?.decorView?.filterTouchesWhenObscured = true
            w?.decorView?.importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            shape = RoundedCornerShape(22.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.divider)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DateRange,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = strings.scheduleDialogTitle,
                        color = palette.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Enable switch row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.surfaceVariant)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = strings.scheduleEnableLabel,
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = strings.scheduleEnableDesc,
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                    Switch(
                        checked = draft.enabled,
                        onCheckedChange = { draft = draft.copy(enabled = it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = palette.accentText,
                            checkedTrackColor = palette.accent
                        )
                    )
                }

                // Configuration controls (dimmed slightly when disabled)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (draft.enabled) 1f else 0.5f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Quick presets
                    Text(
                        text = strings.schedulePresetsLabel,
                        color = palette.textTertiary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PresetChip(
                            label = strings.schedulePresetOvernight,
                            time = "22:00–07:00",
                            selected = draft.startHour == 22 && draft.startMinute == 0 && draft.endHour == 7 && draft.endMinute == 0,
                            enabled = draft.enabled,
                            palette = palette,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                draft = draft.copy(startHour = 22, startMinute = 0, endHour = 7, endMinute = 0)
                            }
                        )
                        PresetChip(
                            label = strings.schedulePresetDaytime,
                            time = "08:00–20:00",
                            selected = draft.startHour == 8 && draft.startMinute == 0 && draft.endHour == 20 && draft.endMinute == 0,
                            enabled = draft.enabled,
                            palette = palette,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                draft = draft.copy(startHour = 8, startMinute = 0, endHour = 20, endMinute = 0)
                            }
                        )
                        PresetChip(
                            label = strings.schedulePresetWork,
                            time = "09:00–18:00",
                            selected = draft.startHour == 9 && draft.startMinute == 0 && draft.endHour == 18 && draft.endMinute == 0,
                            enabled = draft.enabled,
                            palette = palette,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                draft = draft.copy(startHour = 9, startMinute = 0, endHour = 18, endMinute = 0)
                            }
                        )
                    }

                    // Start & Stop time steppers
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TimeStepperCard(
                            label = strings.scheduleStartLabel,
                            hour = draft.startHour,
                            minute = draft.startMinute,
                            enabled = draft.enabled,
                            palette = palette,
                            modifier = Modifier.weight(1f),
                            onHourDelta = { delta ->
                                val next = (draft.startHour + delta + 24) % 24
                                draft = draft.copy(startHour = next)
                            },
                            onMinuteDelta = { delta ->
                                val next = (draft.startMinute + delta + 60) % 60
                                draft = draft.copy(startMinute = next)
                            }
                        )
                        TimeStepperCard(
                            label = strings.scheduleStopLabel,
                            hour = draft.endHour,
                            minute = draft.endMinute,
                            enabled = draft.enabled,
                            palette = palette,
                            modifier = Modifier.weight(1f),
                            onHourDelta = { delta ->
                                val next = (draft.endHour + delta + 24) % 24
                                draft = draft.copy(endHour = next)
                            },
                            onMinuteDelta = { delta ->
                                val next = (draft.endMinute + delta + 60) % 60
                                draft = draft.copy(endMinute = next)
                            }
                        )
                    }

                    if (sameTimeInvalid) {
                        Text(
                            text = strings.scheduleSameTimeError,
                            color = palette.error,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    } else if (draft.crossesMidnight && draft.startTotalMinutes != draft.endTotalMinutes) {
                        Text(
                            text = strings.scheduleOvernightHint,
                            color = palette.accent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    // 7-day weekday toggles
                    Text(
                        text = strings.scheduleDaysLabel,
                        color = palette.textTertiary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        strings.scheduleDayShortLabels.forEachIndexed { dayIndex, dayLabel ->
                            val selected = draft.isDayEnabled(dayIndex)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) palette.accentSoft else palette.surfaceVariant)
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) palette.accent else palette.divider,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable(enabled = draft.enabled) {
                                        draft = draft.toggleDay(dayIndex)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = dayLabel,
                                    color = if (selected) palette.accent else palette.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(13.dp),
                        border = BorderStroke(1.dp, palette.divider)
                    ) {
                        Text(
                            text = strings.scheduleCancelButton,
                            color = palette.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Button(
                        onClick = { onSave(draft.sanitized()) },
                        enabled = !sameTimeInvalid,
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(13.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.accentText
                        )
                    ) {
                        Text(
                            text = strings.scheduleSaveButton,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetChip(
    label: String,
    time: String,
    selected: Boolean,
    enabled: Boolean,
    palette: RelayPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) palette.accentSoft else palette.surfaceVariant)
            .border(
                width = 1.dp,
                color = if (selected) palette.accent else palette.divider,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            color = if (selected) palette.accent else palette.textPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = time,
            color = palette.textSecondary,
            style = LocalTextStyle.current.copy(
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace,
                textDirection = TextDirection.Ltr
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun TimeStepperCard(
    label: String,
    hour: Int,
    minute: Int,
    enabled: Boolean,
    palette: RelayPalette,
    modifier: Modifier = Modifier,
    onHourDelta: (Int) -> Unit,
    onMinuteDelta: (Int) -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surfaceVariant)
            .border(1.dp, palette.divider, RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            color = palette.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            TimeDigitColumn(
                value = String.format(java.util.Locale.US, "%02d", hour),
                enabled = enabled,
                palette = palette,
                onIncrement = { onHourDelta(1) },
                onDecrement = { onHourDelta(-1) }
            )
            Text(
                text = ":",
                color = palette.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            TimeDigitColumn(
                value = String.format(java.util.Locale.US, "%02d", minute),
                enabled = enabled,
                palette = palette,
                onIncrement = { onMinuteDelta(15) },
                onDecrement = { onMinuteDelta(-15) }
            )
        }
    }
}

@Composable
private fun TimeDigitColumn(
    value: String,
    enabled: Boolean,
    palette: RelayPalette,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(palette.surface)
                .clickable(enabled = enabled, onClick = onIncrement),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowUp,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = value,
            color = palette.textPrimary,
            textAlign = TextAlign.Center,
            style = LocalTextStyle.current.copy(
                fontSize = 20.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                textDirection = TextDirection.Ltr
            )
        )
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(palette.surface)
                .clickable(enabled = enabled, onClick = onDecrement),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

internal fun formatScheduleSummary(
    config: RelayScheduleConfig,
    strings: RelayStrings
): String {
    val clean = config.sanitized()
    if (!clean.enabled) return strings.scheduleOffSummary
    val daysText = if (clean.daysMask == RelayScheduleConfig.ALL_DAYS_MASK) {
        strings.scheduleEverydayLabel
    } else {
        strings.scheduleDayShortLabels
            .filterIndexed { index, _ -> clean.isDayEnabled(index) }
            .joinToString(", ")
    }
    return "${clean.formatWindow()} · $daysText"
}
