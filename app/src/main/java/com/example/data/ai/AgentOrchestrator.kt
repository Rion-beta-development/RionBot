package com.example.data.ai

import com.example.agent.AgentToolSpec
import com.example.agent.DeviceActionExecutor
import com.example.agent.RionAccessibilityService
import com.example.data.db.ActionLogEntity
import com.example.data.db.MessageEntity
import com.example.data.db.RionRepository
import com.example.data.prefs.AgentSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import kotlin.coroutines.resume

data class PendingApproval(
    val messageId: Long,
    val actionName: String,
    val params: JSONObject,
    val thought: String?
)

class AgentOrchestrator(
    private val repository: RionRepository,
    private val aiRepository: AiRepository,
    private val actionExecutor: DeviceActionExecutor
) {
    private val _pendingApproval = MutableStateFlow<PendingApproval?>(null)
    val pendingApproval: StateFlow<PendingApproval?> = _pendingApproval.asStateFlow()

    @Volatile
    private var approvalCallback: ((Boolean) -> Unit)? = null

    fun resolveApproval(approved: Boolean) {
        val cb = approvalCallback
        approvalCallback = null
        _pendingApproval.value = null
        cb?.invoke(approved)
    }

    fun cancelPendingApproval() {
        resolveApproval(false)
    }

    private fun buildSystemPrompt(includeScreenContext: Boolean): String {
        val telemetry = actionExecutor.getTelemetry()
        val screenSection = if (includeScreenContext && telemetry.accessibilityEnabled) {
            RionAccessibilityService.instance?.captureScreenSnapshot(maxElements = 42)?.compactSummary
                ?: "Screen unavailable."
        } else if (!telemetry.accessibilityEnabled) {
            "Accessibility Touch Control is currently OFF (only intent/system tools work until enabled)."
        } else {
            "Screen context attachment turned off by user."
        }

        return buildString {
            appendLine("You are Rion Bot, a fast, lightweight local AI agent running natively on Android.")
            appendLine("Device: ${telemetry.deviceModel}, ${telemetry.androidVersion}, Battery ${telemetry.batteryPercent}%, Network: ${telemetry.networkLabel}.")
            appendLine()
            appendLine("AVAILABLE DEVICE TOOLS:")
            appendLine(AgentToolSpec.toCompactPromptCatalog())
            appendLine()
            appendLine("TOOL CALLING FORMAT (when calling a tool without native function calls):")
            appendLine("Respond ONLY with a single JSON block:")
            appendLine("""<tool_call>{"thought":"brief reason","name":"tool_name","arguments":{}}</tool_call>""")
            appendLine("Otherwise reply concisely and clearly in plain text to the user.")
            appendLine()
            appendLine("CURRENT SCREEN STATE:")
            appendLine(screenSection)
        }
    }

    suspend fun runUserTurn(
        conversationId: Long,
        userPrompt: String,
        settings: AgentSettings,
        attachScreenContext: Boolean,
        onStatusUpdate: (String?) -> Unit
    ) {
        val provider = repository.getActiveProvider()
            ?: throw IllegalStateException("No active model provider configured.")

        repository.addMessage(
            MessageEntity(
                conversationId = conversationId,
                role = "user",
                content = userPrompt.trim(),
                status = "DONE"
            )
        )
        val snapshotBefore = repository.getMessagesSnapshot(conversationId)
        if (snapshotBefore.count { it.role == "user" } == 1) {
            repository.renameConversation(conversationId, userPrompt.trim().take(36))
        } else {
            repository.touchConversation(conversationId)
        }

        val maxSteps = settings.maxAgentSteps.coerceIn(1, 15)
        for (step in 1..maxSteps) {
            onStatusUpdate(if (step == 1) "Thinking via ${provider.name}..." else "Step $step/$maxSteps · Planning next action...")
            val history = repository.getMessagesSnapshot(conversationId)
            val systemPrompt = buildSystemPrompt(attachScreenContext)

            val turnResult = try {
                aiRepository.sendAgentTurn(provider, history, systemPrompt)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                repository.addMessage(
                    MessageEntity(
                        conversationId = conversationId,
                        role = "assistant",
                        content = "Error from ${provider.name}: ${e.localizedMessage ?: "Request failed."}",
                        status = "ERROR",
                        providerLabel = "${provider.name} · ${provider.modelId}"
                    )
                )
                return
            }

            val toolCall = turnResult.toolCall
            if (toolCall == null) {
                repository.addMessage(
                    MessageEntity(
                        conversationId = conversationId,
                        role = "assistant",
                        content = turnResult.replyText,
                        thought = turnResult.thought,
                        status = "DONE",
                        providerLabel = turnResult.providerLabel,
                        latencyMs = turnResult.latencyMs,
                        isPlaceholder = turnResult.isPlaceholder
                    )
                )
                return
            }

            // Record requested tool action
            val requiresApproval = settings.confirmBeforeTouchActions && AgentToolSpec.isSensitive(toolCall.name)
            val toolMsgId = repository.addMessage(
                MessageEntity(
                    conversationId = conversationId,
                    role = "tool",
                    content = "Action: ${toolCall.name}",
                    thought = toolCall.thought,
                    toolName = toolCall.name,
                    toolArgsJson = toolCall.arguments.toString(),
                    status = if (requiresApproval) "PENDING_APPROVAL" else "EXECUTING",
                    providerLabel = turnResult.providerLabel,
                    latencyMs = turnResult.latencyMs
                )
            )

            if (requiresApproval) {
                onStatusUpdate("Awaiting your approval for ${toolCall.name}...")
                val approved = awaitApproval(
                    PendingApproval(
                        messageId = toolMsgId,
                        actionName = toolCall.name,
                        params = toolCall.arguments,
                        thought = toolCall.thought
                    )
                )
                if (!approved) {
                    repository.updateMessageExecution(
                        id = toolMsgId,
                        status = "DENIED",
                        toolResult = "User denied this action.",
                        content = "Denied: ${toolCall.name}"
                    )
                    repository.logAction(
                        ActionLogEntity(
                            conversationId = conversationId,
                            actionName = toolCall.name,
                            paramsJson = toolCall.arguments.toString(),
                            status = "DENIED",
                            detail = "Denied by user before execution.",
                            source = "AGENT"
                        )
                    )
                    return
                }
            }

            onStatusUpdate("Executing ${toolCall.name}...")
            val execResult = actionExecutor.execute(
                actionName = toolCall.name,
                params = toolCall.arguments,
                conversationId = conversationId,
                source = "AGENT",
                hapticsEnabled = settings.hapticFeedbackEnabled
            )
            repository.updateMessageExecution(
                id = toolMsgId,
                status = if (execResult.success) "EXECUTED" else "FAILED",
                toolResult = execResult.detail,
                content = "${if (execResult.success) "Done" else "Failed"}: ${toolCall.name}"
            )

            // Let UI settle briefly after touch/launch before next screen inspection
            delay(280L)
        }

        repository.addMessage(
            MessageEntity(
                conversationId = conversationId,
                role = "assistant",
                content = "Reached the max step limit ($maxSteps steps). Ask me to continue if you want more actions.",
                status = "DONE",
                providerLabel = provider.name
            )
        )
    }

    private suspend fun awaitApproval(request: PendingApproval): Boolean =
        suspendCancellableCoroutine { cont ->
            _pendingApproval.value = request
            approvalCallback = { approved ->
                if (cont.isActive) cont.resume(approved)
            }
            cont.invokeOnCancellation {
                approvalCallback = null
                _pendingApproval.value = null
            }
        }
}
