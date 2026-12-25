package com.example.data.db

import com.example.data.prefs.KeyCipher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RionRepository(
    private val dao: RionDao,
    private val keyCipher: KeyCipher
) {
    val providers: Flow<List<ProviderEntity>> = dao.observeProviders().map { list ->
        list.map { it.copy(apiKey = keyCipher.decrypt(it.apiKey)) }
    }

    val activeProvider: Flow<ProviderEntity?> = dao.observeActiveProvider().map { provider ->
        provider?.copy(apiKey = keyCipher.decrypt(provider.apiKey))
    }

    val conversations: Flow<List<ConversationEntity>> = dao.observeConversations()

    val actionLogs: Flow<List<ActionLogEntity>> = dao.observeActionLogs()

    suspend fun ensureSeeded() {
        if (dao.getProviderCount() == 0) {
            dao.insertProvider(
                ProviderEntity(
                    name = "Built-in Gemini",
                    presetType = ProviderPreset.BUILTIN_GEMINI.name,
                    baseUrl = "",
                    modelId = "gemini-4-hydrogen",
                    apiKey = "",
                    systemPrompt = "",
                    isActive = true,
                    isBuiltIn = true,
                    lastTestStatus = "Requires Firebase"
                )
            )
            dao.insertProvider(
                ProviderEntity(
                    name = "Ollama Local",
                    presetType = ProviderPreset.OLLAMA.name,
                    baseUrl = ProviderPreset.OLLAMA.defaultBaseUrl,
                    modelId = ProviderPreset.OLLAMA.defaultModel,
                    apiKey = "",
                    useNativeTools = false,
                    isActive = false,
                    isBuiltIn = false,
                    lastTestStatus = "Not tested"
                )
            )
            dao.insertProvider(
                ProviderEntity(
                    name = "OpenRouter",
                    presetType = ProviderPreset.OPENROUTER.name,
                    baseUrl = ProviderPreset.OPENROUTER.defaultBaseUrl,
                    modelId = "nousresearch/hermes-3-llama-3.1-70b",
                    apiKey = "",
                    useNativeTools = true,
                    isActive = false,
                    isBuiltIn = false,
                    lastTestStatus = "Add API key"
                )
            )
        }
    }

    suspend fun ensureConversation(): ConversationEntity {
        return dao.getLatestConversation() ?: run {
            val now = System.currentTimeMillis()
            val id = dao.insertConversation(
                ConversationEntity(title = "New Session", createdAt = now, updatedAt = now)
            )
            ConversationEntity(id = id, title = "New Session", createdAt = now, updatedAt = now)
        }
    }

    suspend fun createConversation(title: String = "New Session"): ConversationEntity {
        val now = System.currentTimeMillis()
        val id = dao.insertConversation(
            ConversationEntity(title = title, createdAt = now, updatedAt = now)
        )
        return ConversationEntity(id = id, title = title, createdAt = now, updatedAt = now)
    }

    suspend fun renameConversation(id: Long, title: String) {
        dao.updateConversationHeader(id, title.take(42), System.currentTimeMillis())
    }

    suspend fun touchConversation(id: Long) {
        dao.touchConversation(id, System.currentTimeMillis())
    }

    suspend fun clearAllConversations(): ConversationEntity {
        dao.clearAllConversations()
        return createConversation("New Session")
    }

    fun observeMessages(conversationId: Long): Flow<List<MessageEntity>> =
        dao.observeMessages(conversationId)

    suspend fun getMessagesSnapshot(conversationId: Long): List<MessageEntity> =
        dao.getMessagesSnapshot(conversationId)

    suspend fun addMessage(message: MessageEntity): Long = dao.insertMessage(message)

    suspend fun updateMessageExecution(id: Long, status: String, toolResult: String?, content: String) {
        dao.updateMessageExecution(id, status, toolResult, content)
    }

    suspend fun clearMessages(conversationId: Long) =
        dao.clearMessagesForConversation(conversationId)

    suspend fun getActiveProvider(): ProviderEntity? =
        dao.getActiveProvider()?.let { it.copy(apiKey = keyCipher.decrypt(it.apiKey)) }

    suspend fun getProviderById(id: Long): ProviderEntity? =
        dao.getProviderById(id)?.let { it.copy(apiKey = keyCipher.decrypt(it.apiKey)) }

    suspend fun saveProvider(provider: ProviderEntity): Long {
        val secured = provider.copy(
            apiKey = keyCipher.encrypt(provider.apiKey.trim())
        )
        return if (provider.id == 0L) {
            dao.insertProvider(secured)
        } else {
            dao.updateProvider(secured)
            provider.id
        }
    }

    suspend fun deleteProvider(provider: ProviderEntity) {
        if (provider.isBuiltIn) return
        val wasActive = provider.isActive
        dao.deleteProvider(provider)
        if (wasActive) {
            val remaining = dao.getActiveProvider()
            if (remaining == null) {
                dao.setActiveProvider(1L)
            }
        }
    }

    suspend fun activateProvider(providerId: Long) {
        dao.setActiveProvider(providerId)
    }

    suspend fun updateProviderTestResult(providerId: Long, latencyMs: Long?, status: String) {
        dao.updateProviderTestResult(providerId, latencyMs, status)
    }

    suspend fun logAction(log: ActionLogEntity): Long = dao.insertActionLog(log)

    suspend fun clearActionLogs() = dao.clearActionLogs()
}
