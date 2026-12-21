package com.ghostkey.app.ui.screens.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.data.ScheduledMessage
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.GhostModalSheet
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme
import com.ghostkey.app.ui.theme.TabularMonoStyle
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
internal fun ScheduleMessageDialog(
    persistEncrypted: Boolean,
    ephemeralMode: Boolean,
    initialTargetMs: Long? = null,
    onSchedule: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val isRtl = GhostTheme.isRtl
    val haptics = rememberGhostHaptics()

    val initialCal = remember(initialTargetMs) {
        Calendar.getInstance().apply {
            if (initialTargetMs != null && initialTargetMs > System.currentTimeMillis() + 55_000L) {
                timeInMillis = initialTargetMs
            } else {
                add(Calendar.MINUTE, 15)
            }
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
    val initialDayOffset = remember(initialCal) {
        val todayStart = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val targetStart = (initialCal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        ((targetStart - todayStart) / 86_400_000L).toInt().coerceIn(0, 3)
    }
    var dayOffset by remember(initialTargetMs) { mutableIntStateOf(initialDayOffset) }
    var selectedHour by remember(initialTargetMs) { mutableIntStateOf(initialCal.get(Calendar.HOUR_OF_DAY)) }
    var selectedMinute by remember(initialTargetMs) { mutableIntStateOf(initialCal.get(Calendar.MINUTE)) }

    val targetMs = remember(dayOffset, selectedHour, selectedMinute) {
        Calendar.getInstance().apply {
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, dayOffset)
            set(Calendar.HOUR_OF_DAY, selectedHour)
            set(Calendar.MINUTE, selectedMinute)
        }.timeInMillis
    }
    val nowMs = System.currentTimeMillis()
    val isFutureValid = targetMs > nowMs + 55_000L
    val formattedPreview = remember(targetMs, isRtl) {
        val dateFmt = SimpleDateFormat(if (isRtl) "yyyy/MM/dd" else "MMM d, yyyy", Locale.US)
        val timeFmt = SimpleDateFormat("HH:mm", Locale.US)
        "${dateFmt.format(Date(targetMs))} · ${timeFmt.format(Date(targetMs))}"
    }

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.scheduleMessageTitle,
        headerIcon = AppIcons.Hourglass,
        headerIconTint = palette.accent,
        showCloseButton = true
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Quick presets
            Text(
                text = if (isRtl) "اختيار سريع" else "Quick presets",
                color = palette.textSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val presets = listOf(
                    strings.schedulePreset15m to { System.currentTimeMillis() + 15 * 60_000L },
                    strings.schedulePreset1h to { System.currentTimeMillis() + 60 * 60_000L },
                    strings.schedulePreset3h to { System.currentTimeMillis() + 3 * 60 * 60_000L },
                    strings.schedulePresetTomorrow9 to {
                        Calendar.getInstance().apply {
                            add(Calendar.DAY_OF_YEAR, 1)
                            set(Calendar.HOUR_OF_DAY, 9)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }.timeInMillis
                    }
                )
                presets.forEach { (label, computeMs) ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.accentSoft,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptics.tap()
                                onSchedule(computeMs())
                            }
                    ) {
                        Text(
                            text = label,
                            color = palette.accent,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // Day selector
            Text(
                text = if (isRtl) "التاريخ والوقت" else "Date & time",
                color = palette.textSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val days = listOf(
                    0 to strings.scheduleTodayLabel,
                    1 to strings.scheduleTomorrowLabel,
                    2 to if (isRtl) "بعد يومين" else "+2d",
                    3 to if (isRtl) "بعد 3 أيام" else "+3d"
                )
                days.forEach { (offset, label) ->
                    val selected = dayOffset == offset
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) palette.accent else palette.surface,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                0.75.dp,
                                if (selected) palette.accent else palette.divider.copy(alpha = 0.7f),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                haptics.tick()
                                dayOffset = offset
                            }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = label,
                                color = if (selected) palette.accentText else palette.textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Hour & Minute steppers (always LTR so HH : MM order never reverses in RTL)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.surface)
                        .border(0.75.dp, palette.divider.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Top
                ) {
                    TimeStepper(
                        value = selectedHour,
                        caption = if (isRtl) "ساعة" else "Hours",
                        onDec = {
                            haptics.tick()
                            selectedHour = (selectedHour + 23) % 24
                        },
                        onInc = {
                            haptics.tick()
                            selectedHour = (selectedHour + 1) % 24
                        }
                    )
                    Box(
                        modifier = Modifier.height(34.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = ":",
                            color = palette.textPrimary,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TimeStepper(
                        value = selectedMinute,
                        caption = if (isRtl) "دقيقة" else "Minutes",
                        onDec = {
                            haptics.tick()
                            selectedMinute = (selectedMinute + 59) % 60
                        },
                        onInc = {
                            haptics.tick()
                            selectedMinute = (selectedMinute + 1) % 60
                        }
                    )
                }
            }

            // Preview + storage note
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.surface)
                    .border(0.75.dp, palette.divider.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = formattedPreview,
                    color = if (isFutureValid) palette.textPrimary else palette.error,
                    style = TabularMonoStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                )
                if (!isFutureValid) {
                    Text(
                        text = strings.scheduleMustBeFutureError,
                        color = palette.error,
                        fontSize = 11.5.sp
                    )
                }
                Text(
                    text = if (persistEncrypted && !ephemeralMode) {
                        if (isRtl) "تُحفظ الرسالة مشفّرة محلياً وتُرسل تلقائياً عند الموعد." else strings.scheduleEncryptedNote
                    } else {
                        strings.scheduleRamOnlyNote
                    },
                    color = palette.textSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp
                )
            }

            PrimaryActionButton(
                text = strings.scheduleConfirmBtn,
                enabled = isFutureValid,
                onClick = {
                    haptics.confirm()
                    onSchedule(targetMs)
                }
            )
        }
    }
}

@Composable
private fun TimeStepper(
    value: Int,
    caption: String,
    onDec: () -> Unit,
    onInc: () -> Unit
) {
    val palette = GhostTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            IconButton(
                onClick = onDec,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(palette.surfaceVariant)
            ) {
                Text(
                    text = "−",
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = value.toString().padStart(2, '0'),
                color = palette.textPrimary,
                style = TabularMonoStyle.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold)
            )
            IconButton(
                onClick = onInc,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(palette.surfaceVariant)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    tint = palette.textPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Text(
            text = caption,
            color = palette.textSecondary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
internal fun ScheduledMessagesSheet(
    messages: List<ScheduledMessage>,
    onSendNow: (String) -> Unit,
    onCancel: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val isRtl = GhostTheme.isRtl
    val haptics = rememberGhostHaptics()
    val fmt = remember(isRtl) {
        SimpleDateFormat(if (isRtl) "yyyy/MM/dd · HH:mm" else "MMM d, yyyy · HH:mm", Locale.US)
    }
    var expandedIds by remember { mutableStateOf(emptySet<String>()) }
    val queuedSubtitle = remember(messages.size, isRtl) {
        val n = messages.size
        if (isRtl) {
            when {
                n == 0 -> "لا توجد رسائل مجدولة"
                n == 1 -> "رسالة واحدة مجدولة"
                n == 2 -> "رسالتان مجدولتان"
                n in 3..10 -> "$n رسائل مجدولة"
                else -> "$n رسالة مجدولة"
            }
        } else {
            if (n == 1) "1 queued" else "$n queued"
        }
    }
    val cardBorder = if (palette.isDark) Color.White.copy(alpha = 0.14f) else palette.divider

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.scheduleQueueTitle,
        subtitle = queuedSubtitle,
        headerIcon = AppIcons.Hourglass,
        headerIconTint = palette.accent,
        showCloseButton = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 380.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            messages.forEach { item ->
                val isExpanded = item.id in expandedIds
                val isLongText = item.text.length > 52
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.surface)
                        .border(0.75.dp, cardBorder, RoundedCornerShape(14.dp))
                        .clickable(enabled = isLongText) {
                            haptics.tick()
                            expandedIds = if (isExpanded) expandedIds - item.id else expandedIds + item.id
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.text,
                            color = palette.textPrimary,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            maxLines = if (isExpanded) Int.MAX_VALUE else 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "\u2066${fmt.format(Date(item.scheduledAtMs))}\u2069",
                                color = palette.accent,
                                style = TabularMonoStyle.copy(fontSize = 11.5.sp)
                            )
                            if (isLongText) {
                                Icon(
                                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = palette.textTertiary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    TextButton(
                        onClick = {
                            haptics.confirm()
                            onSendNow(item.id)
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = strings.scheduleSendNowBtn,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(22.dp)
                            .background(palette.divider.copy(alpha = 0.75f))
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(palette.error.copy(alpha = 0.10f))
                            .clickable {
                                haptics.tick()
                                onCancel(item.id)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = strings.cancelBtn,
                            tint = palette.error,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
            if (messages.isEmpty()) {
                IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Icon(Icons.Default.Close, contentDescription = strings.closeBtn, tint = palette.textSecondary)
                }
            }
        }
    }
}
