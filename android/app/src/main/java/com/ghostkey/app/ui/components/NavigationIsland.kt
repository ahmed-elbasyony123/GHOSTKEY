package com.ghostkey.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.AppNavScreen
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.pressBounce
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme

/**
 * Floating 3-tab Navigation Island inspired by Telegram's bottom pill bar,
 * with spring tab bounce, animated pill color/label, and haptic feedback.
 */
@Composable
fun NavigationIsland(
    currentScreen: AppNavScreen,
    onSelect: (AppNavScreen) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()

    val items = listOf(
        Triple(AppNavScreen.CHATS_LIST, AppIcons.Chat, strings.navChats),
        Triple(AppNavScreen.SETTINGS, Icons.Default.Settings, strings.navSettings),
        Triple(AppNavScreen.PROFILE, Icons.Default.Person, strings.navProfile)
    )

    Surface(
        modifier = modifier
            .padding(horizontal = 28.dp, vertical = 12.dp)
            .navigationBarsPadding(),
        shape = RoundedCornerShape(32.dp),
        color = palette.navIsland,
        shadowElevation = 10.dp,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .border(1.dp, palette.navIslandBorder, RoundedCornerShape(32.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { (screen, icon, label) ->
                val selected = currentScreen == screen
                IslandNavItem(
                    icon = icon,
                    label = label,
                    selected = selected,
                    onClick = {
                        if (!selected) {
                            haptics.tap()
                            onSelect(screen)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun RowScope.IslandNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = GhostTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val tint by animateColorAsState(
        targetValue = if (selected) palette.navActive else palette.navInactive,
        animationSpec = tween(200),
        label = "NavTint"
    )
    val pillBg by animateColorAsState(
        targetValue = if (selected) palette.surfaceVariant else Color.Transparent,
        animationSpec = tween(200),
        label = "NavBg"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1f,
        animationSpec = GhostSprings.Bouncy,
        label = "NavIconScale"
    )

    Box(
        modifier = Modifier
            .weight(1f)
            .pressBounce(interactionSource, pressedScale = 0.92f)
            .clip(RoundedCornerShape(24.dp))
            .background(pillBg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 8.dp, horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    }
            )
            AnimatedVisibility(
                visible = selected,
                enter = expandVertically(tween(180)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(140)) + fadeOut(tween(140))
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = label,
                        color = tint,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
