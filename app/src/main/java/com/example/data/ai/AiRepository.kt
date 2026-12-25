package com.example.data.ai

import com.example.data.db.MessageEntity
import com.example.data.db.ProviderEntity
import org.json.JSONObject

data class ParsedToolCall(
    val name: String,
    val arguments: JSONObject,
    val thought: String? = null
)

data class AgentTurnResult(
    val replyText: String,
    val thought: String? = null,
    val toolCall: ParsedToolCall? = null,
    val latencyMs: Long,
    val providerLabel: String,
    val isPlaceholder: Boolean = false
)

data class ProviderTestResult(
    val success: Boolean,
    val latencyMs: Long,
    val message: String,
    val discoveredModels: List<String> = emptyList()
)

interface AiRepository {
    suspend fun sendAgentTurn(
        provider: ProviderEntity,
        history: List<MessageEntity>,
        systemPrompt: String
    ): AgentTurnResult

    suspend fun testConnection(provider: ProviderEntity): ProviderTestResult

    suspend fun fetchModels(provider: ProviderEntity): Result<List<String>>
}
