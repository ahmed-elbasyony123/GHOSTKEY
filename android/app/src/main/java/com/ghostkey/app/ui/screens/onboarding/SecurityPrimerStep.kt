package com.ghostkey.app.ui.screens.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.motion.staggeredEntrance
import com.ghostkey.app.ui.theme.GhostTheme

@Composable
internal fun SecurityPrimerStep(
    onContinue: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.staggeredEntrance(0),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = strings.onboardingPrimerTitle,
                    color = palette.textPrimary,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = strings.onboardingPrimerSubtitle,
                    color = palette.textSecondary,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            PrimerCard(
                icon = AppIcons.Shield,
                iconTint = palette.connected,
                title = strings.onboardingZeroTrustTitle,
                body = strings.onboardingZeroTrustBody,
                modifier = Modifier.staggeredEntrance(1)
            )

            PrimerCard(
                icon = AppIcons.Public,
                iconTint = palette.accent,
                title = strings.onboardingBackupRelayTitle,
                body = strings.onboardingBackupRelayBody,
                modifier = Modifier.staggeredEntrance(2)
            )

            PrimerCard(
                icon = AppIcons.Wifi,
                iconTint = palette.accent,
                title = strings.onboardingMeshTitle,
                body = strings.onboardingMeshBody,
                modifier = Modifier.staggeredEntrance(3)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        PrimaryActionButton(
            text = strings.continueBtn,
            onClick = {
                haptics.confirm()
                onContinue()
            }
        )

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun PrimerCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    body: String,
    modifier: Modifier = Modifier
) {
    val palette = GhostTheme.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = palette.surface,
        modifier = modifier
            .fillMaxWidth()
            .border(0.75.dp, palette.divider.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    color = palette.textPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = body,
                    color = palette.textSecondary,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp
                )
            }
        }
    }
}
