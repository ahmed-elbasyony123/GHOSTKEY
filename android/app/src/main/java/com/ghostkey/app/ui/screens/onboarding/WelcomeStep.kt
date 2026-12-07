package com.ghostkey.app.ui.screens.onboarding

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.motion.staggeredEntrance
import com.ghostkey.app.ui.theme.GhostTheme

@Composable
internal fun WelcomeStep(
    onStart: () -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = strings.appName,
                color = palette.textPrimary,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.staggeredEntrance(0)
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = strings.welcomeSubtitle,
                color = palette.textSecondary,
                fontSize = 15.sp,
                lineHeight = 22.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.staggeredEntrance(1)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        PrimaryActionButton(
            text = strings.welcomeStart,
            onClick = {
                haptics.confirm()
                onStart()
            },
            modifier = Modifier.staggeredEntrance(2)
        )

        Spacer(modifier = Modifier.height(12.dp))
    }
}
