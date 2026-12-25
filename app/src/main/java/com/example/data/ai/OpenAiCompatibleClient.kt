package com.example.data.ai

import com.example.agent.AgentToolSpec
import com.example.data.db.MessageEntity
import com.example.data.db.ProviderEntity
import com.example.data.db.ProviderPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class DefaultAiRepository(
    private val placeholderGeminiClient: PlaceholderGeminiClient = PlaceholderGeminiClient(),
    private val openAiCompatibleClient: OpenAiCompatibleClient = OpenAiCompatibleClient()
) : AiRepository {

    override suspend fun sendAgentTurn(
        provider: ProviderEntity,
        history: List<MessageEntity>,
        systemPrompt: String
    ): AgentTurnResult {
        return if (provider.presetType == ProviderPreset.BUILTIN_GEMINI.name) {
            placeholderGeminiClient.generateSampleTurn(provider, history)
        } else {
            openAiCompatibleClient.chatCompletion(provider, history, systemPrompt)
        }
    }

    override suspend fun testConnection(provider: ProviderEntity): ProviderTestResult {
        return if (provider.presetType == ProviderPreset.BUILTIN_GEMINI.name) {
            ProviderTestResult(
                success = false,
                latencyMs = 0L,
                message = "Built-in Gemini requires Firebase AI Logic. Enable Firebase or configure a custom provider."
            )
        } else {
            openAiCompatibleClient.testConnection(provider)
        }
    }

    override suspend fun fetchModels(provider: ProviderEntity): Result<List<String>> {
        return if (provider.presetType == ProviderPreset.BUILTIN_GEMINI.name) {
            Result.failure(IllegalStateException("Built-in Gemini requires Firebase AI Logic."))
        } else {
            openAiCompatibleClient.fetchModels(provider)
        }
    }
}

class OpenAiCompatibleClient {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val baseClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private fun clientForTimeout(timeoutSec: Int): OkHttpClient {
        val clamped = timeoutSec.coerceIn(5, 180).toLong()
        return baseClient.newBuilder()
            .connectTimeout(clamped.coerceAtMost(20L), TimeUnit.SECONDS)
            .readTimeout(clamped, TimeUnit.SECONDS)
            .build()
    }

    private fun normalizeEndpoint(baseUrl: String, suffix: String): String {
        val clean = baseUrl.trim().trimEnd('/')
        if (clean.isEmpty()) throw IllegalArgumentException("Base URL cannot be empty.")
        if (suffix == "/chat/completions" && clean.endsWith("/chat/completions")) {
            return clean
        }
        return "$clean$suffix"
    }

    private fun applyHeaders(builder: Request.Builder, provider: ProviderEntity) {
        if (provider.apiKey.isNotBlank()) {
            builder.header("Authorization", "Bearer ${provider.apiKey.trim()}")
        }
        builder.header("Accept", "application/json")
        if (provider.presetType == ProviderPreset.OPENROUTER.name) {
            builder.header("X-Title", "Rion Bot Android")
        }
        if (provider.customHeadersJson.isNotBlank()) {
            runCatching {
                val obj = JSONObject(provider.customHeadersJson)
                obj.keys().forEach { key ->
                    val value = obj.optString(key)
                    if (key.isNotBlank() && value.isNotBlank()) {
                        builder.header(key, value)
                    }
                }
            }
        }
    }

    suspend fun testConnection(provider: ProviderEntity): ProviderTestResult =
        withContext(Dispatchers.IO) {
            val start = System.currentTimeMillis()
            try {
                val modelsUrl = normalizeEndpoint(provider.baseUrl, "/models")
                val reqBuilder = Request.Builder().url(modelsUrl).get()
                applyHeaders(reqBuilder, provider)
                val client = clientForTimeout(provider.timeoutSec.coerceAtMost(20))
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        val models = parseModelsResponse(body)
                        val info = if (models.isNotEmpty()) {
                            "Connected (${models.size} models available)"
                        } else {
                            "Connected (HTTP ${resp.code})"
                        }
                        return@withContext ProviderTestResult(true, elapsed, info, models)
                    }
                    // Fallback probe for servers that only expose /chat/completions
                    if (resp.code == 404 || resp.code == 405) {
                        return@withContext ProviderTestResult(
                            success = false,
                            latencyMs = elapsed,
                            message = "Endpoint reachable but /models returned HTTP ${resp.code}. Verify base URL ends with /v1."
                        )
                    }
                    val errSnippet = extractErrorMessage(body).ifBlank { "HTTP ${resp.code}" }
                    ProviderTestResult(false, elapsed, "Failed: $errSnippet")
                }
            } catch (e: Exception) {
                val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                ProviderTestResult(false, elapsed, e.localizedMessage ?: "Connection failed")
            }
        }

    suspend fun fetchModels(provider: ProviderEntity): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = normalizeEndpoint(provider.baseUrl, "/models")
                val reqBuilder = Request.Builder().url(url).get()
                applyHeaders(reqBuilder, provider)
                clientForTimeout(provider.timeoutSec.coerceAtMost(25)).newCall(reqBuilder.build())
                    .execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) {
                            throw IOException(extractErrorMessage(body).ifBlank { "HTTP ${resp.code}" })
                        }
                        val models = parseModelsResponse(body)
                        if (models.isEmpty()) {
                            throw IOException("Server returned no models.")
                        }
                        models
                    }
            }
        }

    suspend fun chatCompletion(
        provider: ProviderEntity,
        history: List<MessageEntity>,
        systemPrompt: String
    ): AgentTurnResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val url = normalizeEndpoint(provider.baseUrl, "/chat/completions")

        val messages = JSONArray()
        val combinedSystem = buildString {
            if (provider.systemPrompt.isNotBlank()) {
                append(provider.systemPrompt.trim()).append("\n\n")
            }
            append(systemPrompt.trim())
        }
        messages.put(JSONObject().put("role", "system").put("content", combinedSystem))

        history.takeLast(18).forEach { msg ->
            when (msg.role) {
                "user" -> messages.put(
                    JSONObject().put("role", "user").put("content", msg.content)
                )
                "assistant" -> {
                    if (!msg.toolName.isNullOrBlank()) {
                        val toolDesc = JSONObject()
                            .put("thought", msg.thought ?: "")
                            .put(
                                "tool_call",
                                JSONObject()
                                    .put("name", msg.toolName)
                                    .put(
                                        "arguments",
                                        runCatching { JSONObject(msg.toolArgsJson ?: "{}") }
                                            .getOrDefault(JSONObject())
                                    )
                            )
                        messages.put(JSONObject().put("role", "assistant").put("content", toolDesc.toString()))
                    } else if (msg.content.isNotBlank()) {
                        messages.put(JSONObject().put("role", "assistant").put("content", msg.content))
                    }
                }
                "tool" -> {
                    val observation = "[TOOL_RESULT ${msg.toolName ?: "action"} status=${msg.status}]: ${msg.toolResult ?: msg.content}"
                    messages.put(JSONObject().put("role", "user").put("content", observation))
                }
            }
        }

        val payload = JSONObject()
            .put("model", provider.modelId.trim())
            .put("messages", messages)
            .put("temperature", provider.temperature.toDouble())
            .put("max_tokens", provider.maxTokens.coerceIn(128, 8192))

        if (provider.useNativeTools) {
            payload.put("tools", AgentToolSpec.toOpenAiToolsJson())
            payload.put("tool_choice", "auto")
        }

        val reqBuilder = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
        applyHeaders(reqBuilder, provider)

        clientForTimeout(provider.timeoutSec).newCall(reqBuilder.build()).execute().use { resp ->
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val err = extractErrorMessage(body).ifBlank { "HTTP ${resp.code}" }
                throw IOException("Provider error (${resp.code}): $err")
            }

            val root = JSONObject(body)
            val choice = root.optJSONArray("choices")?.optJSONObject(0)
                ?: throw IOException("Provider returned empty choices.")
            val message = choice.optJSONObject("message")
                ?: throw IOException("Provider response missing message object.")

            // 1. Check OpenAI native tool_calls first
            val toolCalls = message.optJSONArray("tool_calls")
            if (toolCalls != null && toolCalls.length() > 0) {
                val fn = toolCalls.optJSONObject(0)?.optJSONObject("function")
                val name = fn?.optString("name").orEmpty()
                if (name.isNotBlank()) {
                    val rawArgs = fn?.optString("arguments").orEmpty()
                    val parsedArgs = runCatching {
                        if (rawArgs.isBlank()) JSONObject() else JSONObject(rawArgs)
                    }.getOrDefault(JSONObject())
                    val content = message.optString("content").takeIf { it != "null" && it.isNotBlank() }
                    return@withContext AgentTurnResult(
                        replyText = content ?: "Executing $name...",
                        thought = content,
                        toolCall = ParsedToolCall(name = name, arguments = parsedArgs, thought = content),
                        latencyMs = elapsed,
                        providerLabel = "${provider.name} · ${provider.modelId}",
                        isPlaceholder = false
                    )
                }
            }

            // 2. Parse content with Hermes-style JSON tool-call fallback
            val rawContent = message.optString("content").let { if (it == "null") "" else it }.trim()
            val extracted = extractHermesToolCall(rawContent)
            if (extracted != null) {
                return@withContext AgentTurnResult(
                    replyText = extracted.thought ?: "Calling ${extracted.name}...",
                    thought = extracted.thought,
                    toolCall = extracted,
                    latencyMs = elapsed,
                    providerLabel = "${provider.name} · ${provider.modelId}",
                    isPlaceholder = false
                )
            }

            AgentTurnResult(
                replyText = rawContent.ifBlank { "(Model returned an empty response.)" },
                thought = null,
                toolCall = null,
                latencyMs = elapsed,
                providerLabel = "${provider.name} · ${provider.modelId}",
                isPlaceholder = false
            )
        }
    }

    private fun extractHermesToolCall(content: String): ParsedToolCall? {
        if (content.isBlank()) return null

        // Check <tool_call>{...}</tool_call> tag (Hermes standard)
        val tagRegex = Regex("<tool_call>\\s*(\\{.*?\\})\\s*</tool_call>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val tagMatch = tagRegex.find(content)?.groupValues?.getOrNull(1)

        // Check ```json {...} ``` block
        val fenceRegex = Regex("```(?:json)?\\s*(\\{.*?\\})\\s*```", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val fenceMatch = fenceRegex.find(content)?.groupValues?.getOrNull(1)

        // Check raw JSON object
        val candidate = tagMatch ?: fenceMatch ?: content.trim().takeIf { it.startsWith("{") && it.endsWith("}") }
            ?: return null

        val json = runCatching { JSONObject(candidate) }.getOrNull() ?: return null
        val thought = json.optString("thought").takeIf { it.isNotBlank() }

        val nested = json.optJSONObject("tool_call")
        val name = nested?.optString("name")?.takeIf { it.isNotBlank() }
            ?: json.optString("name").takeIf { it.isNotBlank() }
            ?: return null

        // Only treat as a valid action if it matches a known tool
        if (AgentToolSpec.tools.none { it.name == name }) return null

        val args = nested?.optJSONObject("arguments")
            ?: json.optJSONObject("arguments")
            ?: json.optJSONObject("args")
            ?: JSONObject()

        return ParsedToolCall(name = name, arguments = args, thought = thought)
    }

    private fun parseModelsResponse(body: String): List<String> = runCatching {
        val obj = JSONObject(body)
        val data = obj.optJSONArray("data") ?: return@runCatching emptyList()
        buildList {
            for (i in 0 until data.length()) {
                val id = data.optJSONObject(i)?.optString("id").orEmpty()
                if (id.isNotBlank()) add(id)
            }
        }.sorted()
    }.getOrDefault(emptyList())

    private fun extractErrorMessage(body: String): String {
        if (body.isBlank()) return ""
        return runCatching {
            val obj = JSONObject(body)
            val errObj = obj.optJSONObject("error")
            errObj?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj.optString("error").takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
                ?: body.take(180)
        }.getOrDefault(body.take(180))
    }
}
