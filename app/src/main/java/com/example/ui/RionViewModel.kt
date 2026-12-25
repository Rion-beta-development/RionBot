package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.agent.DeviceTelemetry
import com.example.agent.RionAccessibilityService
import com.example.data.ai.PendingApproval
import com.example.data.db.ActionLogEntity
import com.example.data.db.ConversationEntity
import com.example.data.db.MessageEntity
import com.example.data.db.ProviderEntity
import com.example.data.db.ProviderPreset
import com.example.data.prefs.AgentSettings
import com.example.data.prefs.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject

enum class RionDestination(val label: String) {
    AGENT("Agent"),
    ACTIONS("Actions"),
    PROVIDERS("Providers"),
    SETTINGS("Settings")
}

data class ProviderEditorState(
    val isOpen: Boolean = false,
    val editing: ProviderEntity? = null,
    val isFetchingModels: Boolean = false,
    val fetchedModels: List<String> = emptyList(),
    val statusMessage: String? = null,
    val isError: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class RionViewModel(private val container: AppContainer) : ViewModel() {

    private val repository = container.repository
    private val aiRepository = container.aiRepository
    private val actionExecutor = container.actionExecutor
    private val orchestrator = container.orchestrator
    private val preferences = container.preferences

    val settings: StateFlow<AgentSettings> = preferences.settings

    val providers: StateFlow<List<ProviderEntity>> = repository.providers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeProvider: StateFlow<ProviderEntity?> = repository.activeProvider
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val conversations: StateFlow<List<ConversationEntity>> = repository.conversations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val actionLogs: StateFlow<List<ActionLogEntity>> = repository.actionLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isAccessibilityConnected: StateFlow<Boolean> = RionAccessibilityService.isConnected
    val lastActivePackage: StateFlow<String?> = RionAccessibilityService.lastPackageName
    val lastNodeCount: StateFlow<Int> = RionAccessibilityService.lastNodeCount
    val flashlightOn: StateFlow<Boolean> = actionExecutor.flashlightOn
    val pendingApproval: StateFlow<PendingApproval?> = orchestrator.pendingApproval

    private val _currentConversationId = MutableStateFlow<Long?>(null)
    val currentConversationId: StateFlow<Long?> = _currentConversationId.asStateFlow()

    val messages: StateFlow<List<MessageEntity>> = _currentConversationId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeMessages(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _agentStatusText = MutableStateFlow<String?>(null)
    val agentStatusText: StateFlow<String?> = _agentStatusText.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _telemetry = MutableStateFlow(actionExecutor.getTelemetry())
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _testingProviderId = MutableStateFlow<Long?>(null)
    val testingProviderId: StateFlow<Long?> = _testingProviderId.asStateFlow()

    private val _providerEditor = MutableStateFlow(ProviderEditorState())
    val providerEditor: StateFlow<ProviderEditorState> = _providerEditor.asStateFlow()

    private val _lastScreenSnapshot = MutableStateFlow<String?>(null)
    val lastScreenSnapshot: StateFlow<String?> = _lastScreenSnapshot.asStateFlow()

    private val _attachScreenContext = MutableStateFlow(preferences.settings.value.autoAttachScreenContext)
    val attachScreenContext: StateFlow<Boolean> = _attachScreenContext.asStateFlow()

    private var activeAgentJob: Job? = null

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
            val convo = repository.ensureConversation()
            _currentConversationId.value = convo.id
            refreshTelemetry()
        }
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun refreshTelemetry() {
        _telemetry.value = actionExecutor.getTelemetry()
    }

    fun toggleAttachScreenContext() {
        _attachScreenContext.value = !_attachScreenContext.value
    }

    fun startNewConversation() {
        stopAgent()
        viewModelScope.launch {
            val convo = repository.createConversation("New Session")
            _currentConversationId.value = convo.id
        }
    }

    fun sendPrompt(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty() || _isRunning.value) return
        val convoId = _currentConversationId.value ?: return

        activeAgentJob = viewModelScope.launch {
            _isRunning.value = true
            _agentStatusText.value = "Preparing request..."
            try {
                orchestrator.runUserTurn(
                    conversationId = convoId,
                    userPrompt = text,
                    settings = settings.value,
                    attachScreenContext = _attachScreenContext.value,
                    onStatusUpdate = { status -> _agentStatusText.value = status }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _toastMessage.value = e.localizedMessage ?: "Agent execution error."
            } finally {
                _isRunning.value = false
                _agentStatusText.value = null
                refreshTelemetry()
            }
        }
    }

    fun stopAgent() {
        orchestrator.cancelPendingApproval()
        activeAgentJob?.cancel()
        activeAgentJob = null
        _isRunning.value = false
        _agentStatusText.value = null
    }

    fun resolveApproval(approved: Boolean) {
        orchestrator.resolveApproval(approved)
    }

    fun openAccessibilitySettings() {
        actionExecutor.openAccessibilitySettings()
    }

    fun executeQuickAction(actionName: String, params: JSONObject = JSONObject()) {
        viewModelScope.launch {
            val result = actionExecutor.execute(
                actionName = actionName,
                params = params,
                conversationId = _currentConversationId.value,
                source = "QUICK",
                hapticsEnabled = settings.value.hapticFeedbackEnabled
            )
            if (actionName == "read_screen" && result.success) {
                _lastScreenSnapshot.value = result.detail
            }
            _toastMessage.value = if (result.success) {
                result.detail.lineSequence().firstOrNull() ?: "Executed $actionName"
            } else {
                result.detail
            }
            refreshTelemetry()
        }
    }

    // Provider actions
    fun activateProvider(provider: ProviderEntity) {
        viewModelScope.launch {
            repository.activateProvider(provider.id)
            _toastMessage.value = "Switched to ${provider.name}"
        }
    }

    fun openAddProvider(preset: ProviderPreset = ProviderPreset.OLLAMA) {
        val default = ProviderEntity(
            name = preset.displayName,
            presetType = preset.name,
            baseUrl = preset.defaultBaseUrl,
            modelId = preset.defaultModel,
            useNativeTools = preset == ProviderPreset.OPENROUTER ||
                preset == ProviderPreset.GROQ ||
                preset == ProviderPreset.DEEPSEEK
        )
        _providerEditor.value = ProviderEditorState(isOpen = true, editing = default)
    }

    fun openEditProvider(provider: ProviderEntity) {
        _providerEditor.value = ProviderEditorState(isOpen = true, editing = provider)
    }

    fun closeProviderEditor() {
        _providerEditor.value = ProviderEditorState()
    }

    fun saveProvider(provider: ProviderEntity, activateImmediately: Boolean = false) {
        viewModelScope.launch {
            val savedId = repository.saveProvider(provider)
            if (activateImmediately) {
                repository.activateProvider(savedId)
            }
            _providerEditor.value = ProviderEditorState()
            _toastMessage.value = "Saved ${provider.name}"
        }
    }

    fun deleteProvider(provider: ProviderEntity) {
        viewModelScope.launch {
            repository.deleteProvider(provider)
            _toastMessage.value = "Deleted ${provider.name}"
        }
    }

    fun testProvider(provider: ProviderEntity) {
        viewModelScope.launch {
            _testingProviderId.value = provider.id
            try {
                val res = aiRepository.testConnection(provider)
                val statusLabel = if (res.success) {
                    "OK (${res.latencyMs} ms)"
                } else {
                    res.message.take(48)
                }
                repository.updateProviderTestResult(
                    providerId = provider.id,
                    latencyMs = if (res.success) res.latencyMs else null,
                    status = statusLabel
                )
                _toastMessage.value = res.message
            } finally {
                _testingProviderId.value = null
            }
        }
    }

    fun fetchModelsForEditor(draft: ProviderEntity) {
        viewModelScope.launch {
            _providerEditor.value = _providerEditor.value.copy(
                isFetchingModels = true,
                statusMessage = null,
                isError = false
            )
            val result = aiRepository.fetchModels(draft)
            result.fold(
                onSuccess = { models ->
                    _providerEditor.value = _providerEditor.value.copy(
                        isFetchingModels = false,
                        fetchedModels = models,
                        statusMessage = "Loaded ${models.size} models",
                        isError = false
                    )
                },
                onFailure = { err ->
                    _providerEditor.value = _providerEditor.value.copy(
                        isFetchingModels = false,
                        statusMessage = err.localizedMessage ?: "Failed to load models",
                        isError = true
                    )
                }
            )
        }
    }

    // Settings
    fun setConfirmBeforeTouch(enabled: Boolean) {
        preferences.update { it.copy(confirmBeforeTouchActions = enabled) }
    }

    fun setAutoAttachScreenContext(enabled: Boolean) {
        preferences.update { it.copy(autoAttachScreenContext = enabled) }
        _attachScreenContext.value = enabled
    }

    fun setMaxAgentSteps(steps: Int) {
        preferences.update { it.copy(maxAgentSteps = steps.coerceIn(1, 15)) }
    }

    fun setHapticFeedback(enabled: Boolean) {
        preferences.update { it.copy(hapticFeedbackEnabled = enabled) }
    }

    fun setThemeMode(mode: ThemeMode) {
        preferences.update { it.copy(themeMode = mode) }
    }

    fun clearAllChats() {
        viewModelScope.launch {
            val fresh = repository.clearAllConversations()
            _currentConversationId.value = fresh.id
            _toastMessage.value = "Chat history cleared"
        }
    }

    fun clearActionLogs() {
        viewModelScope.launch {
            repository.clearActionLogs()
            _toastMessage.value = "Action log cleared"
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RionViewModel(container) as T
        }
    }
}
