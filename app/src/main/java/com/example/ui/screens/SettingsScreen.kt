package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.prefs.AgentSettings
import com.example.data.prefs.ThemeMode
import com.example.ui.theme.LocalRionColors

@Composable
fun SettingsScreen(
    settings: AgentSettings,
    onSetConfirmBeforeTouch: (Boolean) -> Unit,
    onSetAutoAttachScreen: (Boolean) -> Unit,
    onSetMaxSteps: (Int) -> Unit,
    onSetHaptics: (Boolean) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onClearChats: () -> Unit,
    onClearLogs: () -> Unit
) {
    val rionColors = LocalRionColors.current
    var showClearChatsDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Engine & Safety",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Control how Rion Bot executes touch gestures and stores local history.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Execution Safety Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, rionColors.border),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    SettingsSwitchRow(
                        title = "Confirm before touch & calls",
                        subtitle = "Ask before executing taps, swipes, typing, dialing, or SMS drafts.",
                        checked = settings.confirmBeforeTouchActions,
                        onCheckedChange = onSetConfirmBeforeTouch
                    )
                    SettingsSwitchRow(
                        title = "Auto-attach screen context",
                        subtitle = "Send compact visible UI tree to your selected provider on each turn.",
                        checked = settings.autoAttachScreenContext,
                        onCheckedChange = onSetAutoAttachScreen
                    )
                    SettingsSwitchRow(
                        title = "Haptic execution pulse",
                        subtitle = "Subtle vibration whenever Rion Bot performs a phone action.",
                        checked = settings.hapticFeedbackEnabled,
                        onCheckedChange = onSetHaptics
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Max agent steps", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Upper limit per autonomous turn (1–15)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onSetMaxSteps(settings.maxAgentSteps - 1) },
                                enabled = settings.maxAgentSteps > 1
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease max steps")
                            }
                            Text(
                                text = settings.maxAgentSteps.toString(),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            IconButton(
                                onClick = { onSetMaxSteps(settings.maxAgentSteps + 1) },
                                enabled = settings.maxAgentSteps < 15
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Increase max steps")
                            }
                        }
                    }
                }
            }
        }

        // Theme Mode
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, rionColors.border),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Appearance", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(10.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = idx,
                                    count = ThemeMode.entries.size
                                ),
                                selected = settings.themeMode == mode,
                                onClick = { onSetThemeMode(mode) }
                            ) {
                                Text(mode.name.lowercase().replaceFirstChar(Char::uppercase))
                            }
                        }
                    }
                }
            }
        }

        // Local Data Controls
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, rionColors.border),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Local Data", style = MaterialTheme.typography.titleSmall)
                    OutlinedButton(
                        onClick = { showClearChatsDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("clear_chats_button")
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Clear Conversation History")
                    }
                    OutlinedButton(
                        onClick = onClearLogs,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Clear Execution Log")
                    }
                }
            }
        }

        // Privacy Disclosure
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, rionColors.border),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp)
                    )
                    Column {
                        Text(
                            text = "Local-First Privacy",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "All chats, logs, and custom provider API keys stay locally on your phone (keys encrypted with Android Keystore). Accessibility touch actions execute strictly on-device when you trigger them. Built-in Gemini requires Firebase AI Logic; custom OpenAI-compatible endpoints work directly with your own server or key.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showClearChatsDialog) {
        AlertDialog(
            onDismissRequest = { showClearChatsDialog = false },
            title = { Text("Clear all chats?") },
            text = { Text("This permanently deletes local conversation messages on this device.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearChatsDialog = false
                        onClearChats()
                    }
                ) {
                    Text("Clear", color = rionColors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearChatsDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
