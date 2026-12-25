package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.screens.ActionsScreen
import com.example.ui.screens.AgentScreen
import com.example.ui.screens.ProvidersScreen
import com.example.ui.screens.SettingsScreen

@Composable
fun RionBotRoot(viewModel: RionViewModel) {
    var currentDest by rememberSaveable { mutableStateOf(RionDestination.AGENT) }
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val activeProvider by viewModel.activeProvider.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val actionLogs by viewModel.actionLogs.collectAsStateWithLifecycle()
    val isAccessibilityConnected by viewModel.isAccessibilityConnected.collectAsStateWithLifecycle()
    val lastPackage by viewModel.lastActivePackage.collectAsStateWithLifecycle()
    val lastNodeCount by viewModel.lastNodeCount.collectAsStateWithLifecycle()
    val flashlightOn by viewModel.flashlightOn.collectAsStateWithLifecycle()
    val pendingApproval by viewModel.pendingApproval.collectAsStateWithLifecycle()
    val isRunning by viewModel.isRunning.collectAsStateWithLifecycle()
    val agentStatusText by viewModel.agentStatusText.collectAsStateWithLifecycle()
    val attachScreenContext by viewModel.attachScreenContext.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val testingProviderId by viewModel.testingProviderId.collectAsStateWithLifecycle()
    val providerEditor by viewModel.providerEditor.collectAsStateWithLifecycle()
    val lastScreenSnapshot by viewModel.lastScreenSnapshot.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeToast()
        }
    }

    // Back from secondary tabs returns to Agent home
    BackHandler(enabled = currentDest != RionDestination.AGENT) {
        currentDest = RionDestination.AGENT
    }

    val navItems = remember {
        listOf(
            Triple(RionDestination.AGENT, Icons.Filled.SmartToy, Icons.Outlined.SmartToy),
            Triple(RionDestination.ACTIONS, Icons.Filled.Bolt, Icons.Outlined.Bolt),
            Triple(RionDestination.PROVIDERS, Icons.Filled.Hub, Icons.Outlined.Hub),
            Triple(RionDestination.SETTINGS, Icons.Filled.Settings, Icons.Outlined.Settings)
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        navItems.forEach { (dest, selectedIcon, unselectedIcon) ->
                            val selected = currentDest == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDest = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) selectedIcon else unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        navItems.forEach { (dest, selectedIcon, unselectedIcon) ->
                            val selected = currentDest == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDest = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) selectedIcon else unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("rail_${dest.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentDest) {
                        RionDestination.AGENT -> AgentScreen(
                            messages = messages,
                            activeProvider = activeProvider,
                            providers = providers,
                            isAccessibilityConnected = isAccessibilityConnected,
                            isRunning = isRunning,
                            agentStatusText = agentStatusText,
                            attachScreenContext = attachScreenContext,
                            pendingApproval = pendingApproval,
                            onSendPrompt = viewModel::sendPrompt,
                            onStopAgent = viewModel::stopAgent,
                            onNewChat = viewModel::startNewConversation,
                            onToggleScreenContext = viewModel::toggleAttachScreenContext,
                            onSelectProvider = viewModel::activateProvider,
                            onOpenProviders = { currentDest = RionDestination.PROVIDERS },
                            onOpenActions = { currentDest = RionDestination.ACTIONS },
                            onOpenAccessibilitySettings = viewModel::openAccessibilitySettings,
                            onResolveApproval = viewModel::resolveApproval,
                            onQuickDeviceAction = viewModel::executeQuickAction
                        )

                        RionDestination.ACTIONS -> ActionsScreen(
                            telemetry = telemetry,
                            isAccessibilityConnected = isAccessibilityConnected,
                            lastPackage = lastPackage,
                            lastNodeCount = lastNodeCount,
                            flashlightOn = flashlightOn,
                            lastScreenSnapshot = lastScreenSnapshot,
                            actionLogs = actionLogs,
                            onOpenAccessibilitySettings = viewModel::openAccessibilitySettings,
                            onRefreshTelemetry = viewModel::refreshTelemetry,
                            onExecuteAction = viewModel::executeQuickAction,
                            onClearLogs = viewModel::clearActionLogs
                        )

                        RionDestination.PROVIDERS -> ProvidersScreen(
                            providers = providers,
                            testingProviderId = testingProviderId,
                            editorState = providerEditor,
                            onActivateProvider = viewModel::activateProvider,
                            onOpenAddProvider = viewModel::openAddProvider,
                            onOpenEditProvider = viewModel::openEditProvider,
                            onCloseEditor = viewModel::closeProviderEditor,
                            onSaveProvider = viewModel::saveProvider,
                            onDeleteProvider = viewModel::deleteProvider,
                            onTestProvider = viewModel::testProvider,
                            onFetchModels = viewModel::fetchModelsForEditor
                        )

                        RionDestination.SETTINGS -> SettingsScreen(
                            settings = settings,
                            onSetConfirmBeforeTouch = viewModel::setConfirmBeforeTouch,
                            onSetAutoAttachScreen = viewModel::setAutoAttachScreenContext,
                            onSetMaxSteps = viewModel::setMaxAgentSteps,
                            onSetHaptics = viewModel::setHapticFeedback,
                            onSetThemeMode = viewModel::setThemeMode,
                            onClearChats = viewModel::clearAllChats,
                            onClearLogs = viewModel::clearActionLogs
                        )
                    }
                }
            }
        }
    }
}
