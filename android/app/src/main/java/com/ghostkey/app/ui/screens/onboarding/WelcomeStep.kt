package com.ghostkey.app.ui.screens.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.AppLanguage
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.icons.ExtraIcons
import com.ghostkey.app.ui.motion.pressBounce
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.motion.rememberPulseProgress
import com.ghostkey.app.ui.motion.staggeredEntrance
import com.ghostkey.app.ui.theme.GhostTheme

@Composable
internal fun WelcomeStep(
    language: AppLanguage,
    onToggleLanguage: (AppLanguage) -> Unit,
    onStart: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    val langInteraction = remember { MutableInteractionSource() }
    val outerHalo = rememberPulseProgress(min = 0.90f, max = 1.15f, durationMs = 1900, label = "ShieldHaloOuter")
    val innerHalo = rememberPulseProgress(min = 0.96f, max = 1.07f, durationMs = 1400, label = "ShieldHaloInner")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Language toggle in top-right corner
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Row(
                modifier = Modifier
                    .pressBounce(langInteraction, pressedScale = 0.92f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.divider, RoundedCornerShape(20.dp))
                    .clickable(interactionSource = langInteraction, indication = null) {
                        haptics.tick()
                        val next = if (language == AppLanguage.EN) AppLanguage.AR else AppLanguage.EN
                        onToggleLanguage(next)
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = ExtraIcons.Language,
                    contentDescription = "Language",
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                AnimatedContent(
                    targetState = language,
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
                    label = "WelcomeLangText"
                ) { lang ->
                    Text(
                        text = if (lang == AppLanguage.EN) "عربي" else "EN",
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Box(
            modifier = Modifier
                .size(144.dp)
                .staggeredEntrance(0),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(136.dp)
                    .graphicsLayer {
                        scaleX = outerHalo
                        scaleY = outerHalo
                    }
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.05f))
                    .border(1.dp, palette.accent.copy(alpha = 0.14f), CircleShape)
            )
            Box(
                modifier = Modifier
                    .size(98.dp)
                    .graphicsLayer {
                        scaleX = innerHalo
                        scaleY = innerHalo
                    }
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.Shield,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(48.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = strings.appName,
            color = palette.textPrimary,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.staggeredEntrance(1)
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = strings.welcomeSubtitle,
            color = palette.textSecondary,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.staggeredEntrance(2)
        )

        Spacer(modifier = Modifier.weight(1.2f))

        PrimaryActionButton(
            text = strings.welcomeStart,
            onClick = {
                haptics.confirm()
                onStart()
            },
            modifier = Modifier.staggeredEntrance(3)
        )

        Spacer(modifier = Modifier.height(12.dp))
    }
}
