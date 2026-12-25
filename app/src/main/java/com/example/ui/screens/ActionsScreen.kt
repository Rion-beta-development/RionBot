package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.agent.DeviceTelemetry
import com.example.data.db.ActionLogEntity
import com.example.ui.theme.LocalRionColors
import com.example.ui.theme.MonoCodeStyle
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class QuickActionTile(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val actionName: String,
    val params: JSONObject = JSONObject(),
    val active: Boolean = false
)

@Composable
fun ActionsScreen(
    telemetry: DeviceTelemetry,
    isAccessibilityConnected: Boolean,
    lastPackage: String?,
    lastNodeCount: Int,
    flashlightOn: Boolean,
    lastScreenSnapshot: String?,
    actionLogs: List<ActionLogEntity>,
    onOpenAccessibilitySettings: () -> Unit,
    onRefreshTelemetry: () -> Unit,
    onExecuteAction: (String, JSONObject) -> Unit,
    onClearLogs: () -> Unit
) {
    val rionColors = LocalRionColors.current
    var logFilter by remember { mutableStateOf("ALL") }
    var tapX by remember { mutableStateOf("540") }
    var tapY by remember { mutableStateOf("1200") }

    val quickActions = remember(flashlightOn) {
        listOf(
            QuickActionTile(
                "torch", if (flashlightOn) "Torch ON" else "Torch OFF",
                if (flashlightOn) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
                "toggle_flashlight", JSONObject().put("enabled", !flashlightOn), active = flashlightOn
            ),
            QuickActionTile("inspect", "Read Screen", Icons.Default.Visibility, "read_screen"),
            QuickActionTile("home", "Home", Icons.Default.Home, "global_action", JSONObject().put("action", "home")),
            QuickActionTile("back", "Back", Icons.AutoMirrored.Filled.ArrowBack, "global_action", JSONObject().put("action", "back")),
            QuickActionTile("recents", "Recents", Icons.Default.Layers, "global_action", JSONObject().put("action", "recents")),
            QuickActionTile("notif", "Shade", Icons.Default.Notifications, "global_action", JSONObject().put("action", "notifications")),
            QuickActionTile("shot", "Screenshot", Icons.Default.Screenshot, "global_action", JSONObject().put("action", "screenshot")),
            QuickActionTile("wifi", "Wi-Fi", Icons.Default.Wifi, "open_settings", JSONObject().put("section", "wifi")),
            QuickActionTile("bt", "Bluetooth", Icons.Default.Bluetooth, "open_settings", JSONObject().put("section", "bluetooth")),
            QuickActionTile("display", "Display", Icons.Default.Brightness6, "open_settings", JSONObject().put("section", "display")),
            QuickActionTile("vol", "Media 50%", Icons.Default.VolumeUp, "set_volume", JSONObject().put("stream", "media").put("percent", 50)),
            QuickActionTile("status", "Telemetry", Icons.Default.BatteryStd, "get_device_status")
        )
    }

    val filteredLogs = remember(actionLogs, logFilter) {
        when (logFilter) {
            "AGENT" -> actionLogs.filter { it.source == "AGENT" }
            "QUICK" -> actionLogs.filter { it.source == "QUICK" }
            "FAILED" -> actionLogs.filter { it.status == "FAILED" || it.status == "DENIED" }
            else -> actionLogs
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Device Actions",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${telemetry.deviceModel} · ${telemetry.networkLabel} · ${telemetry.batteryPercent}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onRefreshTelemetry) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh device telemetry")
                }
            }
        }

        // Hero Accessibility Access Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    if (isAccessibilityConnected) rionColors.success.copy(alpha = 0.55f) else rionColors.warning.copy(alpha = 0.55f)
                ),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isAccessibilityConnected) rionColors.successContainer else rionColors.warningContainer)
                        ) {
                            Icon(
                                imageVector = Icons.Default.TouchApp,
                                contentDescription = null,
                                tint = if (isAccessibilityConnected) rionColors.success else rionColors.warning
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isAccessibilityConnected) "Touch Control Active" else "Enable Touch Control",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isAccessibilityConnected) {
                                    "Window: ${lastPackage ?: "active"} · ~$lastNodeCount UI nodes"
                                } else {
                                    "Grant Accessibility access so Rion Bot can tap, swipe, read screens, and type."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onOpenAccessibilitySettings,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isAccessibilityConnected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.primary,
                            contentColor = if (isAccessibilityConnected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_accessibility_settings_button")
                    ) {
                        Text(if (isAccessibilityConnected) "Manage Accessibility Service" else "Open Accessibility Settings")
                    }
                }
            }
        }

        // Quick Actions Grid
        item {
            Text(
                text = "QUICK EXECUTION",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                quickActions.chunked(3).forEach { row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        row.forEach { tile ->
                            Surface(
                                color = if (tile.active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (tile.active) MaterialTheme.colorScheme.primary else rionColors.border
                                ),
                                shape = RoundedCornerShape(14.dp),
                                onClick = { onExecuteAction(tile.actionName, tile.params) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_action_${tile.id}")
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(vertical = 14.dp, horizontal = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = tile.icon,
                                        contentDescription = tile.label,
                                        tint = if (tile.active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = tile.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Direct Touch Coordinate Tester
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, rionColors.border),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Touch Gesture Tester",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = tapX,
                            onValueChange = { tapX = it.filter(Char::isDigit).take(4) },
                            label = { Text("X px") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = tapY,
                            onValueChange = { tapY = it.filter(Char::isDigit).take(4) },
                            label = { Text("Y px") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val x = tapX.toIntOrNull() ?: 540
                                val y = tapY.toIntOrNull() ?: 1200
                                onExecuteAction("tap_screen", JSONObject().put("x", x).put("y", y))
                            },
                            modifier = Modifier.height(52.dp)
                        ) {
                            Text("Tap")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onExecuteAction("swipe_screen", JSONObject().put("direction", "up")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Swipe Up")
                        }
                        OutlinedButton(
                            onClick = { onExecuteAction("swipe_screen", JSONObject().put("direction", "down")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Swipe Down")
                        }
                    }
                }
            }
        }

        // Last Screen Snapshot Preview
        lastScreenSnapshot?.let { snapshot ->
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "LATEST SCREEN TREE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = snapshot.take(1200),
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Action Log Header + Filters
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "EXECUTION LOG (${filteredLogs.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (actionLogs.isNotEmpty()) {
                        IconButton(
                            onClick = onClearLogs,
                            modifier = Modifier.testTag("clear_logs_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Clear action log",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    listOf("ALL", "AGENT", "QUICK", "FAILED").forEach { filter ->
                        FilterChip(
                            selected = logFilter == filter,
                            onClick = { logFilter = filter },
                            label = { Text(filter, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        }

        if (filteredLogs.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No actions logged yet. Run a quick action above or ask Rion Bot to automate your phone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(filteredLogs, key = { it.id }) { log ->
                ActionLogRow(log)
            }
        }
    }
}

@Composable
private fun ActionLogRow(log: ActionLogEntity) {
    val rionColors = LocalRionColors.current
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    val statusColor = when (log.status) {
        "EXECUTED" -> rionColors.success
        "FAILED", "DENIED" -> rionColors.danger
        else -> rionColors.warning
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, rionColors.border),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 6.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = log.actionName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${fmt.format(Date(log.timestamp))} · ${log.durationMs}ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = log.detail.lineSequence().firstOrNull().orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
