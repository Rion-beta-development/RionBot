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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.db.ProviderEntity
import com.example.data.db.ProviderPreset
import com.example.ui.ProviderEditorState
import com.example.ui.theme.LocalRionColors
import com.example.ui.theme.MonoCodeStyle

@Composable
fun ProvidersScreen(
    providers: List<ProviderEntity>,
    testingProviderId: Long?,
    editorState: ProviderEditorState,
    onActivateProvider: (ProviderEntity) -> Unit,
    onOpenAddProvider: (ProviderPreset) -> Unit,
    onOpenEditProvider: (ProviderEntity) -> Unit,
    onCloseEditor: () -> Unit,
    onSaveProvider: (ProviderEntity, Boolean) -> Unit,
    onDeleteProvider: (ProviderEntity) -> Unit,
    onTestProvider: (ProviderEntity) -> Unit,
    onFetchModels: (ProviderEntity) -> Unit
) {
    val rionColors = LocalRionColors.current
    var pendingDelete by remember { mutableStateOf<ProviderEntity?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Model Providers",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Connect local Ollama, LM Studio, OpenRouter, Groq, DeepSeek, or any OpenAI-compatible Hermes endpoint.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Quick-add Presets Row
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "QUICK ADD PRESET",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        ProviderPreset.entries
                            .filter { it != ProviderPreset.BUILTIN_GEMINI }
                            .forEach { preset ->
                                AssistChip(
                                    onClick = { onOpenAddProvider(preset) },
                                    label = { Text(preset.displayName, style = MaterialTheme.typography.labelSmall) },
                                    leadingIcon = {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    },
                                    modifier = Modifier.testTag("preset_chip_${preset.name.lowercase()}")
                                )
                            }
                    }
                }
            }

            items(providers, key = { it.id }) { provider ->
                ProviderCard(
                    provider = provider,
                    isTesting = testingProviderId == provider.id,
                    onActivate = { onActivateProvider(provider) },
                    onTest = { onTestProvider(provider) },
                    onEdit = { onOpenEditProvider(provider) },
                    onDelete = { pendingDelete = provider }
                )
            }

            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, rionColors.border),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Local Server Tip",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Running Ollama or LM Studio on your PC/Mac over Wi-Fi? Point Base URL to http://<YOUR-LAN-IP>:11434/v1 (Ollama) or :1234/v1 (LM Studio). API keys are stored encrypted locally via Android Keystore.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { onOpenAddProvider(ProviderPreset.CUSTOM_OPENAI) },
            icon = { Icon(Icons.Default.Add, contentDescription = stringResource(R.string.cd_add_provider)) },
            text = { Text("Add Provider") },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_provider_fab")
        )
    }

    if (editorState.isOpen && editorState.editing != null) {
        ProviderEditorDialog(
            initial = editorState.editing,
            editorState = editorState,
            onDismiss = onCloseEditor,
            onSave = onSaveProvider,
            onFetchModels = onFetchModels
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete ${target.name}?") },
            text = { Text("This removes the saved endpoint and API key from your device.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteProvider(target)
                        pendingDelete = null
                    }
                ) {
                    Text("Delete", color = rionColors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ProviderCard(
    provider: ProviderEntity,
    isTesting: Boolean,
    onActivate: () -> Unit,
    onTest: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val rionColors = LocalRionColors.current
    val preset = ProviderPreset.fromName(provider.presetType)
    val isBuiltIn = provider.isBuiltIn

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (provider.isActive) 1.5.dp else 1.dp,
            color = if (provider.isActive) MaterialTheme.colorScheme.primary else rionColors.border
        ),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("provider_card_${provider.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            if (provider.isActive) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.Memory,
                        contentDescription = null,
                        tint = if (provider.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = provider.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (provider.isActive) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "ACTIVE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = provider.modelId,
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!isBuiltIn) {
                    IconButton(onClick = onEdit) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = stringResource(R.string.cd_edit_provider),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_provider),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = preset.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                if (provider.apiKey.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = null,
                            tint = rionColors.success,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "Key set",
                            style = MaterialTheme.typography.labelSmall,
                            color = rionColors.success
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                provider.lastTestStatus?.let { status ->
                    Text(
                        text = status,
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            isBuiltIn -> rionColors.warning
                            provider.lastLatencyMs != null -> rionColors.success
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (provider.baseUrl.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = provider.baseUrl,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onTest,
                    enabled = !isTesting,
                    modifier = Modifier.weight(1f)
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(15.dp))
                    } else {
                        Icon(Icons.Default.Speed, contentDescription = stringResource(R.string.cd_test_provider), modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isTesting) "Testing…" else "Test")
                }
                Button(
                    onClick = onActivate,
                    enabled = !provider.isActive,
                    modifier = Modifier.weight(1f)
                ) {
                    if (provider.isActive) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(if (provider.isActive) "Selected" else "Use Model")
                }
            }
        }
    }
}

@Composable
private fun ProviderEditorDialog(
    initial: ProviderEntity,
    editorState: ProviderEditorState,
    onDismiss: () -> Unit,
    onSave: (ProviderEntity, Boolean) -> Unit,
    onFetchModels: (ProviderEntity) -> Unit
) {
    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var baseUrl by remember(initial.id) { mutableStateOf(initial.baseUrl) }
    var modelId by remember(initial.id) { mutableStateOf(initial.modelId) }
    var apiKey by remember(initial.id) { mutableStateOf(initial.apiKey) }
    var showKey by remember { mutableStateOf(false) }
    var systemPrompt by remember(initial.id) { mutableStateOf(initial.systemPrompt) }
    var customHeaders by remember(initial.id) { mutableStateOf(initial.customHeadersJson) }
    var useNativeTools by remember(initial.id) { mutableStateOf(initial.useNativeTools) }
    var temperature by remember(initial.id) { mutableFloatStateOf(initial.temperature) }
    var maxTokens by remember(initial.id) { mutableStateOf(initial.maxTokens.toString()) }
    var timeoutSec by remember(initial.id) { mutableStateOf(initial.timeoutSec.toString()) }
    var showModelsMenu by remember { mutableStateOf(false) }
    val rionColors = LocalRionColors.current

    fun currentDraft(): ProviderEntity = initial.copy(
        name = name.trim().ifBlank { "Custom Provider" },
        baseUrl = baseUrl.trim(),
        modelId = modelId.trim().ifBlank { "local-model" },
        apiKey = apiKey.trim(),
        systemPrompt = systemPrompt.trim(),
        customHeadersJson = customHeaders.trim(),
        useNativeTools = useNativeTools,
        temperature = temperature,
        maxTokens = maxTokens.toIntOrNull()?.coerceIn(128, 8192) ?: 1024,
        timeoutSec = timeoutSec.toIntOrNull()?.coerceIn(5, 180) ?: 30
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, rionColors.border),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 720.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = if (initial.id == 0L) "Add Custom Provider" else "Edit Provider",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text("Base URL (OpenAI-compatible /v1)") },
                        placeholder = { Text("http://192.168.1.100:11434/v1") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedTextField(
                                value = modelId,
                                onValueChange = { modelId = it },
                                label = { Text("Model ID") },
                                placeholder = { Text("qwen2.5:7b") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            DropdownMenu(
                                expanded = showModelsMenu && editorState.fetchedModels.isNotEmpty(),
                                onDismissRequest = { showModelsMenu = false }
                            ) {
                                editorState.fetchedModels.take(40).forEach { m ->
                                    DropdownMenuItem(
                                        text = { Text(m, style = MonoCodeStyle) },
                                        onClick = {
                                            modelId = m
                                            showModelsMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                onFetchModels(currentDraft())
                                showModelsMenu = true
                            },
                            enabled = !editorState.isFetchingModels && baseUrl.isNotBlank(),
                            modifier = Modifier.height(54.dp)
                        ) {
                            if (editorState.isFetchingModels) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            } else {
                                Icon(Icons.Default.CloudDownload, contentDescription = "Fetch models", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    editorState.statusMessage?.let { status ->
                        Text(
                            text = status,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (editorState.isError) rionColors.danger else rionColors.success
                        )
                    }

                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("API Key (optional for local Ollama/LM Studio)") },
                        singleLine = true,
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showKey = !showKey }) {
                                Icon(
                                    imageVector = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showKey) "Hide API key" else "Show API key"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Native OpenAI tools", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Turn OFF for smaller local models to use Hermes JSON <tool_call> prompt mode.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = useNativeTools, onCheckedChange = { useNativeTools = it })
                    }

                    Column {
                        Text(
                            text = "Temperature: %.2f".format(temperature),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = temperature,
                            onValueChange = { temperature = it },
                            valueRange = 0f..1.2f
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = maxTokens,
                            onValueChange = { maxTokens = it.filter(Char::isDigit).take(4) },
                            label = { Text("Max Tokens") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = timeoutSec,
                            onValueChange = { timeoutSec = it.filter(Char::isDigit).take(3) },
                            label = { Text("Timeout (s)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = systemPrompt,
                        onValueChange = { systemPrompt = it },
                        label = { Text("Custom System Prompt (optional)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = customHeaders,
                        onValueChange = { customHeaders = it },
                        label = { Text("Extra Headers JSON (optional)") },
                        placeholder = { Text("{\"HTTP-Referer\":\"https://rion.local\"}") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(modifier = Modifier.weight(1f))
                    OutlinedButton(
                        onClick = { onSave(currentDraft(), false) },
                        enabled = baseUrl.isNotBlank()
                    ) {
                        Text("Save")
                    }
                    Button(
                        onClick = { onSave(currentDraft(), true) },
                        enabled = baseUrl.isNotBlank()
                    ) {
                        Text("Save & Use")
                    }
                }
            }
        }
    }
}
