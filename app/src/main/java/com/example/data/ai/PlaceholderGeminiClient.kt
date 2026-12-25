package com.example.data.ai

import com.example.data.db.MessageEntity
import com.example.data.db.ProviderEntity
import kotlinx.coroutines.delay

/**
 * Placeholder engine used strictly for the Built-in Gemini entry because
 * Firebase setup was declined. Returns clearly labeled sample responses
 * without making any Gemini API calls or using any embedded API key.
 */
class PlaceholderGeminiClient {

    suspend fun generateSampleTurn(
        provider: ProviderEntity,
        history: List<MessageEntity>
    ): AgentTurnResult {
        delay(220L)
        val lastUserPrompt = history.lastOrNull { it.role == "user" }?.content.orEmpty().trim()
        val preview = if (lastUserPrompt.isNotEmpty()) {
            "\"${lastUserPrompt.take(72)}\""
        } else {
            "your request"
        }

        val sampleReply = buildString {
            append("[Sample Response — Firebase Required]\n\n")
            append("Built-in Gemini (${provider.modelId}) needs Firebase AI Logic enabled in this app before it can run live AI reasoning for $preview.\n\n")
            append("Right now you can:\n")
            append("• Switch to a custom provider (Ollama, LM Studio, OpenRouter, Groq, DeepSeek, or any OpenAI-compatible URL) in the Providers tab for real live agent execution.\n")
            append("• Run real on-device touch, screen inspection, flashlight, app launch, and settings actions directly from the Actions tab.")
        }

        return AgentTurnResult(
            replyText = sampleReply,
            thought = "Built-in Gemini is paused because Firebase setup was declined. Returning clearly labeled sample guidance.",
            toolCall = null,
            latencyMs = 220L,
            providerLabel = "${provider.name} (Sample)",
            isPlaceholder = true
        )
    }
}
