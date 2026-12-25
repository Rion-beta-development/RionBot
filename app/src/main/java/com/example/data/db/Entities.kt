package com.example.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class ProviderPreset(
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val requiresApiKey: Boolean,
    val hint: String
) {
    BUILTIN_GEMINI(
        displayName = "Built-in Gemini",
        defaultBaseUrl = "",
        defaultModel = "gemini-4-hydrogen",
        requiresApiKey = false,
        hint = "Requires Firebase AI Logic setup (currently sample mode)"
    ),
    OLLAMA(
        displayName = "Ollama (Local)",
        defaultBaseUrl = "http://192.168.1.100:11434/v1",
        defaultModel = "qwen2.5:7b",
        requiresApiKey = false,
        hint = "Local LAN or Termux Ollama server (no API key needed)"
    ),
    LM_STUDIO(
        displayName = "LM Studio",
        defaultBaseUrl = "http://192.168.1.100:1234/v1",
        defaultModel = "local-model",
        requiresApiKey = false,
        hint = "OpenAI-compatible local server from LM Studio"
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "anthropic/claude-sonnet-4",
        requiresApiKey = true,
        hint = "Unified gateway for Hermes, Claude, GPT, Llama, Qwen"
    ),
    GROQ(
        displayName = "Groq",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        defaultModel = "llama-3.3-70b-versatile",
        requiresApiKey = true,
        hint = "Ultra-low latency inference endpoint"
    ),
    DEEPSEEK(
        displayName = "DeepSeek",
        defaultBaseUrl = "https://api.deepseek.com/v1",
        defaultModel = "deepseek-chat",
        requiresApiKey = true,
        hint = "OpenAI-compatible DeepSeek API"
    ),
    CUSTOM_OPENAI(
        displayName = "Custom OpenAI",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        requiresApiKey = true,
        hint = "Any OpenAI-compatible /chat/completions endpoint (vLLM, llama.cpp, etc.)"
    );

    companion object {
        fun fromName(raw: String): ProviderPreset =
            entries.firstOrNull { it.name == raw } ?: CUSTOM_OPENAI
    }
}

@Entity(tableName = "providers")
data class ProviderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val presetType: String,
    val baseUrl: String,
    val modelId: String,
    val apiKey: String = "",
    val systemPrompt: String = "",
    val temperature: Float = 0.2f,
    val maxTokens: Int = 1024,
    val timeoutSec: Int = 30,
    val useNativeTools: Boolean = false,
    val customHeadersJson: String = "",
    val isActive: Boolean = false,
    val isBuiltIn: Boolean = false,
    val lastLatencyMs: Long? = null,
    val lastTestStatus: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("conversationId")]
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    val role: String, // "user", "assistant", "tool", "system"
    val content: String,
    val thought: String? = null,
    val toolName: String? = null,
    val toolArgsJson: String? = null,
    val toolResult: String? = null,
    val status: String = "DONE", // "DONE", "PENDING_APPROVAL", "EXECUTED", "FAILED", "DENIED", "ERROR"
    val providerLabel: String? = null,
    val latencyMs: Long? = null,
    val isPlaceholder: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "action_logs")
data class ActionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long? = null,
    val actionName: String,
    val paramsJson: String,
    val status: String, // "EXECUTED", "FAILED", "DENIED", "AWAITING"
    val detail: String,
    val source: String, // "AGENT", "QUICK"
    val durationMs: Long = 0L,
    val timestamp: Long = System.currentTimeMillis()
)
