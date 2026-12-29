package com.ghostkey.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.pressBounce
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostRadii
import com.ghostkey.app.ui.theme.GhostTheme
import kotlinx.coroutines.delay

/**
 * Telegram-style full-width rounded Continue button with spring press bounce,
 * haptic feedback, and smooth AnimatedContent swap to spinner when loading.
 */
@Composable
fun PrimaryActionButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    containerColor: Color? = null,
    contentColor: Color? = null,
    modifier: Modifier = Modifier
) {
    val palette = GhostTheme.colors
    val haptics = rememberGhostHaptics()
    val interactionSource = remember { MutableInteractionSource() }

    Button(
        onClick = {
            if (!isLoading) {
                haptics.tap()
                onClick()
            }
        },
        enabled = enabled && !isLoading,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor ?: palette.accent,
            contentColor = contentColor ?: palette.accentText,
            disabledContainerColor = if (palette.isDark) palette.surfaceVariant.copy(alpha = 0.95f) else palette.divider.copy(alpha = 0.85f),
            disabledContentColor = if (palette.isDark) palette.textPrimary.copy(alpha = 0.62f) else palette.textSecondary
        ),
        border = if (!enabled && !isLoading) {
            BorderStroke(1.dp, if (palette.isDark) Color.White.copy(alpha = 0.18f) else palette.divider)
        } else null,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .pressBounce(interactionSource, pressedScale = 0.96f)
    ) {
        AnimatedContent(
            targetState = isLoading,
            transitionSpec = {
                (fadeIn(tween(150)) + scaleIn(initialScale = 0.85f)) togetherWith
                    (fadeOut(tween(120)) + scaleOut(targetScale = 0.85f))
            },
            label = "PrimaryBtnContent"
        ) { loading ->
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = contentColor ?: palette.accentText,
                    strokeWidth = 2.5.dp
                )
            } else {
                Text(
                    text = text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Animated sliding segmented pill selector with haptic ticks, optional unread badges,
 * and elevated active thumb.
 */
@Composable
fun <T> SegmentedPillToggle(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    badgeCounts: Map<T, Int> = emptyMap(),
    modifier: Modifier = Modifier
) {
    val palette = GhostTheme.colors
    val haptics = rememberGhostHaptics()
    val selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(palette.surfaceVariant)
            .border(
                0.85.dp,
                if (palette.isDark) Color.White.copy(alpha = 0.16f) else palette.divider.copy(alpha = 0.85f),
                RoundedCornerShape(22.dp)
            )
            .padding(4.dp)
    ) {
        val count = options.size.coerceAtLeast(1)
        val segmentWidth = maxWidth / count
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = GhostSprings.snappy(),
            label = "SegmentOffset"
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Surface(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(segmentWidth)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(18.dp),
                color = if (palette.isDark) palette.accentSoft else palette.surfaceElevated,
                border = if (palette.isDark) BorderStroke(1.dp, palette.accent) else null,
                shadowElevation = if (palette.isDark) 0.dp else 2.dp
            ) {}

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                options.forEach { (value, label) ->
                    val isSelected = value == selected
                    val badge = badgeCounts[value] ?: 0
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .selectable(
                                selected = isSelected,
                                role = Role.Tab,
                                onClick = {
                                    if (!isSelected) {
                                        haptics.tick()
                                        onSelect(value)
                                    }
                                }
                            )
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            color = if (isSelected) palette.textPrimary else palette.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (badge > 0) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) palette.accent else palette.textTertiary.copy(alpha = 0.55f))
                                    .padding(horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (badge > 99) "99+" else badge.toString(),
                                    color = palette.accentText,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsSectionCard(
    title: String,
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    containerColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = GhostTheme.colors
    val isRtl = GhostTheme.isRtl
    val resolvedBorder = borderColor ?: if (palette.isDark) {
        palette.divider.copy(alpha = 0.7f)
    } else {
        palette.textSecondary.copy(alpha = 0.24f)
    }
    Column(modifier = modifier.fillMaxWidth()) {
        if (title.isNotBlank()) {
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textSecondary,
                letterSpacing = if (isRtl) 0.sp else 0.6.sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
        Surface(
            shape = RoundedCornerShape(GhostRadii.md),
            color = containerColor ?: palette.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.75.dp, resolvedBorder, RoundedCornerShape(GhostRadii.md))
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                content()
            }
        }
    }
}

@Composable
fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    iconTint: Color? = null
) {
    val palette = GhostTheme.colors
    val haptics = rememberGhostHaptics()
    val iconScale by animateFloatAsState(
        targetValue = if (checked) 1.08f else 1f,
        animationSpec = GhostSprings.Bouncy,
        label = "ToggleIconScale"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = {
                    haptics.tick()
                    onCheckedChange(it)
                }
            )
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint ?: palette.textPrimary,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    }
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                color = palette.textSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = palette.accent,
                uncheckedThumbColor = palette.textSecondary,
                uncheckedTrackColor = if (palette.isDark) palette.surfaceElevated else palette.surfaceVariant,
                uncheckedBorderColor = if (palette.isDark) Color.White.copy(alpha = 0.36f) else palette.textSecondary.copy(alpha = 0.50f)
            )
        )
    }
}

@Composable
fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit,
    iconTint: Color? = null,
    titleColor: Color? = null
) {
    val palette = GhostTheme.colors
    val haptics = rememberGhostHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = {
                haptics.tap()
                onClick()
            })
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint ?: palette.textPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = titleColor ?: palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.textTertiary
        )
    }
}

@Composable
fun SettingsDivider() {
    val palette = GhostTheme.colors
    HorizontalDivider(
        thickness = 0.6.dp,
        color = if (palette.isDark) palette.divider.copy(alpha = 0.55f) else palette.divider.copy(alpha = 0.75f),
        modifier = Modifier.padding(start = 48.dp, top = 2.dp, bottom = 2.dp)
    )
}

/**
 * Shared Telegram-style Modal Bottom Sheet container replacing unstyled stock AlertDialogs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GhostModalSheet(
    onDismiss: () -> Unit,
    title: String? = null,
    subtitle: String? = null,
    headerIcon: ImageVector? = null,
    headerIconTint: Color? = null,
    showCloseButton: Boolean = false,
    skipPartiallyExpanded: Boolean = true,
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = GhostTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = skipPartiallyExpanded)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = GhostRadii.sheet, topEnd = GhostRadii.sheet),
        containerColor = palette.surfaceElevated,
        scrimColor = palette.scrim,
        windowInsets = WindowInsets.systemBars,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = palette.textTertiary.copy(alpha = 0.55f)
            )
        }
    ) {
        val windowView = LocalView.current
        SideEffect {
            val w = (windowView.parent as? DialogWindowProvider)?.window
            w?.decorView?.filterTouchesWhenObscured = true
            w?.decorView?.importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            if (!title.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (headerIcon != null) {
                        val iconColor = headerIconTint ?: palette.accent
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(iconColor.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = headerIcon,
                                contentDescription = null,
                                tint = iconColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            color = palette.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = subtitle,
                                color = palette.textSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                    if (showCloseButton) {
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = GhostTheme.strings.closeBtn,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
            content()
        }
    }
}

/**
 * Centered spring-animated confirmation card for high-impact destructive actions
 * (Panic Wipe, Clear for Both, Replace Identity) where accidental swipe-dismiss should be avoided.
 */
@Composable
fun GhostDialogCard(
    onDismiss: () -> Unit,
    title: String,
    body: String,
    confirmText: String,
    cancelText: String,
    onConfirm: () -> Unit,
    icon: ImageVector = Icons.Default.Warning,
    isDestructive: Boolean = true
) {
    val palette = GhostTheme.colors
    val haptics = rememberGhostHaptics()
    val tint = if (isDestructive) palette.error else palette.accent
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val windowView = LocalView.current
        SideEffect {
            val w = (windowView.parent as? DialogWindowProvider)?.window
            w?.decorView?.filterTouchesWhenObscured = true
            w?.decorView?.importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .padding(horizontal = 28.dp),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = visible,
                enter = scaleIn(initialScale = 0.88f, animationSpec = GhostSprings.Bouncy) + fadeIn(tween(160)),
                exit = scaleOut(targetScale = 0.90f) + fadeOut(tween(120))
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = palette.surfaceElevated,
                    shadowElevation = 18.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 380.dp)
                        .border(0.75.dp, palette.divider, RoundedCornerShape(24.dp))
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(tint.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = title,
                            color = if (isDestructive) palette.error else palette.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = body,
                            color = palette.textSecondary,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    haptics.tick()
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, palette.textSecondary.copy(alpha = 0.36f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = palette.surfaceVariant.copy(alpha = 0.5f),
                                    contentColor = palette.textPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = cancelText,
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Button(
                                onClick = {
                                    if (isDestructive) haptics.heavy() else haptics.confirm()
                                    onConfirm()
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isDestructive) Color(0xFFDC2626) else tint,
                                    contentColor = if (isDestructive) Color.White else palette.accentText
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = confirmText,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Immutable
data class GhostToastData(
    val id: Long,
    val message: String,
    val isError: Boolean = false
)

@Stable
class GhostToastState {
    var current by mutableStateOf<GhostToastData?>(null)
        private set

    fun show(message: String, isError: Boolean = false) {
        current = GhostToastData(System.nanoTime(), message, isError)
    }

    fun dismiss() {
        current = null
    }
}

@Composable
fun rememberGhostToastState(): GhostToastState = remember { GhostToastState() }

/**
 * Floating Telegram-style translucent pill toast replacing jarring stock OS Toasts.
 */
@Composable
fun GhostToastHost(
    state: GhostToastState,
    modifier: Modifier = Modifier
) {
    val palette = GhostTheme.colors
    val toast = state.current
    var renderedToast by remember { mutableStateOf<GhostToastData?>(null) }
    var popupMounted by remember { mutableStateOf(false) }

    LaunchedEffect(toast?.id) {
        if (toast != null) {
            renderedToast = toast
            popupMounted = true
            delay(2300L)
            state.dismiss()
        } else if (popupMounted) {
            delay(220L)
            popupMounted = false
            renderedToast = null
        }
    }

    if (popupMounted) {
        Popup(
            alignment = Alignment.TopCenter,
            properties = PopupProperties(
                focusable = false,
                dismissOnBackPress = false,
                dismissOnClickOutside = false
            )
        ) {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                AnimatedVisibility(
                    visible = toast != null,
                    enter = slideInVertically(GhostSprings.snappy()) { -it } + fadeIn(tween(180)),
                    exit = slideOutVertically(tween(180)) { -it } + fadeOut(tween(150))
                ) {
                    renderedToast?.let { data ->
                        val accentTint = if (data.isError) palette.error else palette.connected
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = palette.frostedBar,
                            shadowElevation = 12.dp,
                            modifier = Modifier
                                .border(1.dp, palette.navIslandBorder, RoundedCornerShape(24.dp))
                                .semantics { liveRegion = LiveRegionMode.Polite }
                                .clickable { state.dismiss() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (data.isError) Icons.Default.Warning else Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = accentTint,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = data.message,
                                    color = palette.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
