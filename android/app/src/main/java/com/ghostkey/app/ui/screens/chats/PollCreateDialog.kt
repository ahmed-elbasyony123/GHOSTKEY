package com.ghostkey.app.ui.screens.chats

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostkey.app.ui.AppIcons
import com.ghostkey.app.ui.components.GhostModalSheet
import com.ghostkey.app.ui.components.PrimaryActionButton
import com.ghostkey.app.ui.motion.rememberGhostHaptics
import com.ghostkey.app.ui.theme.GhostTheme

@Composable
fun PollCreateDialog(
    onDismiss: () -> Unit,
    onCreate: (String, List<String>) -> Unit
) {
    val palette = GhostTheme.colors
    val strings = GhostTheme.strings
    val haptics = rememberGhostHaptics()
    var question by remember { mutableStateOf("") }
    var options by remember { mutableStateOf(listOf("", "")) }
    val normalizedOptions = options.map(String::trim)
    val isValid = question.isNotBlank() &&
        normalizedOptions.size in 2..10 &&
        normalizedOptions.all(String::isNotBlank) &&
        normalizedOptions.map(String::lowercase).distinct().size == normalizedOptions.size

    GhostModalSheet(
        onDismiss = onDismiss,
        title = strings.pollCreateTitle,
        headerIcon = AppIcons.PollChart,
        headerIconTint = palette.accent
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = question,
                onValueChange = { if (it.length <= 300) question = it },
                label = { Text(strings.pollQuestion) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                colors = pollFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            options.forEachIndexed { index, option ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = option,
                        onValueChange = { value ->
                            if (value.length <= 100) {
                                options = options.toMutableList().apply { set(index, value) }
                            }
                        },
                        label = { Text("${strings.pollOptionPlaceholder} ${index + 1}") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        colors = pollFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    if (options.size > 2) {
                        IconButton(
                            onClick = {
                                haptics.tick()
                                options = options.filterIndexed { optionIndex, _ -> optionIndex != index }
                            }
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = strings.attachmentRemove,
                                tint = palette.textSecondary
                            )
                        }
                    }
                }
            }
            if (options.size < 10) {
                TextButton(
                    onClick = {
                        haptics.tap()
                        options = options + ""
                    },
                    modifier = Modifier.align(Alignment.Start)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.pollAddOption)
                }
            }
            Text(
                strings.pollPrivacyNote,
                color = palette.textSecondary,
                fontSize = 12.sp
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        PrimaryActionButton(
            text = strings.pollCreateAction,
            enabled = isValid,
            onClick = {
                haptics.confirm()
                onCreate(question.trim(), normalizedOptions)
            }
        )
    }
}

@Composable
private fun pollFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = GhostTheme.colors.textPrimary,
    unfocusedTextColor = GhostTheme.colors.textPrimary,
    focusedLabelColor = GhostTheme.colors.accent,
    unfocusedLabelColor = GhostTheme.colors.textSecondary,
    focusedBorderColor = GhostTheme.colors.accent,
    unfocusedBorderColor = GhostTheme.colors.divider
)
