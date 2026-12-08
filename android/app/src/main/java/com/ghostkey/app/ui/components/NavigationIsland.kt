package com.ghostkey.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.AppNavScreen
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.pressBounce
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme

/**
 * Floating 3-tab frosted Navigation Island (`Chats | Profile | Settings`) with a single
 * sliding active pill indicator, unread chat count badge, and Tor health indicator dot.
 */
@Composable
fun NavigationIsland(
    currentScreen: AppNavScreen,
    onSelect: (AppNavScreen) -> Unit,
    unreadChatsCount: Int = 0,
    torAlertDot: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()

    val items = listOf(
        Triple(AppNavScreen.CHATS_LIST, AppIcons.Chat, strings.navChats),
        Triple(AppNavScreen.PROFILE, Icons.Default.Person, strings.navProfile),
        Triple(AppNavScreen.SETTINGS, Icons.Default.Settings, strings.navSettings)
    )
    val selectedIndex = items.indexOfFirst { it.first == currentScreen }.coerceAtLeast(0)

    Surface(
        modifier = modifier
            .padding(horizontal = 24.dp, vertical = 12.dp)
            .navigationBarsPadding(),
        shape = RoundedCornerShape(32.dp),
        color = palette.navIsland,
        shadowElevation = 10.dp,
        tonalElevation = 0.dp
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .border(1.dp, palette.navIslandBorder, RoundedCornerShape(32.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            val slotWidth = maxWidth / items.size
            val indicatorOffset by animateDpAsState(
                targetValue = slotWidth * selectedIndex,
                animationSpec = GhostSprings.snappy(),
                label = "IslandSlidingPill"
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
            ) {
                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .width(slotWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(25.dp))
                        .background(palette.accentSoft)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectableGroup(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEach { (screen, icon, label) ->
                        val selected = currentScreen == screen
                        IslandNavItem(
                            icon = icon,
                            label = label,
                            selected = selected,
                            badgeCount = if (screen == AppNavScreen.CHATS_LIST) unreadChatsCount else 0,
                            showAlertDot = screen == AppNavScreen.SETTINGS && torAlertDot,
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
    }
}

@Composable
private fun RowScope.IslandNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    badgeCount: Int = 0,
    showAlertDot: Boolean = false,
    onClick: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val interactionSource = remember { MutableInteractionSource() }
    val tint by animateColorAsState(
        targetValue = if (selected) palette.navActive else palette.navInactive,
        animationSpec = tween(180),
        label = "NavTint"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1f,
        animationSpec = GhostSprings.Bouncy,
        label = "NavIconScale"
    )

    Box(
        modifier = Modifier
            .weight(1f)
            .heightIn(min = 50.dp)
            .pressBounce(interactionSource, pressedScale = 0.92f)
            .clip(RoundedCornerShape(25.dp))
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .size(21.dp)
                        .graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        }
                )
                androidx.compose.animation.AnimatedVisibility(
                    visible = badgeCount > 0,
                    enter = scaleIn(initialScale = 0.4f, animationSpec = GhostSprings.Bouncy) + fadeIn(tween(140)),
                    exit = scaleOut(targetScale = 0.4f) + fadeOut(tween(120)),
                    modifier = Modifier.offset(x = 2.dp, y = (-3).dp)
                ) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                            .clip(CircleShape)
                            .background(palette.accent)
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = if (badgeCount > 99) "99+" else badgeCount.toString(),
                            transitionSpec = { fadeIn(tween(120)) togetherWith fadeOut(tween(100)) },
                            label = "NavBadgeText"
                        ) { countText ->
                            Text(
                                text = countText,
                                color = palette.accentText,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = showAlertDot && badgeCount == 0,
                    enter = scaleIn(initialScale = 0.4f, animationSpec = GhostSprings.Bouncy) + fadeIn(tween(140)),
                    exit = scaleOut(targetScale = 0.4f) + fadeOut(tween(120)),
                    modifier = Modifier.offset(x = (-1).dp, y = (-1).dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(palette.connecting)
                            .border(1.dp, palette.navIsland, CircleShape)
                            .semantics { contentDescription = strings.securityHealthTitle }
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                color = tint,
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
