package com.example.data.repository

import com.example.core.config.ApiConnectionStatus
import com.example.core.error.AppError
import com.example.data.local.ChatDataSource
import com.example.data.remote.GeminiRemoteDataSource
import com.example.domain.model.ChatMessage
import com.example.domain.model.GeminiGenerationReply
import com.example.domain.model.GeminiResult
import com.example.domain.model.MessageStatus
import com.example.domain.repository.ApiKeyRepository
import com.example.domain.repository.GeminiRepository
import com.example.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first

class GeminiRepositoryImpl(
    private val remoteDataSource: GeminiRemoteDataSource,
    private val chatDataSource: ChatDataSource,
    private val apiKeyRepository: ApiKeyRepository,
    private val settingsRepository: SettingsRepository
) : GeminiRepository {

    override val messages: StateFlow<List<ChatMessage>> = chatDataSource.messages

    override suspend fun generateReply(
        conversationHistory: List<ChatMessage>,
        modelId: String
    ): GeminiResult<GeminiGenerationReply> {
        val apiKey = apiKeyRepository.getApiKey()
        val settings = settingsRepository.userSettings.first()

        // Allow empty client key ONLY when using a custom server-side backend proxy
        if (apiKey.isNullOrBlank() && settings.customProxyBaseUrl.isBlank()) {
            apiKeyRepository.markConnectionStatus(ApiConnectionStatus.NOT_CONFIGURED)
            return GeminiResult.Failure(AppError.MissingApiKey)
        }

        val result = remoteDataSource.generateContent(
            baseUrl = settings.effectiveBaseUrl,
            apiKey = apiKey.orEmpty(),
            modelId = modelId,
            history = conversationHistory
        )

        when (result) {
            is GeminiResult.Success -> {
                if (!apiKey.isNullOrBlank()) {
                    apiKeyRepository.markConnectionStatus(ApiConnectionStatus.CONNECTED)
                }
            }
            is GeminiResult.Failure -> {
                if (result.error is AppError.InvalidApiKey || result.error is AppError.Unauthorized) {
                    apiKeyRepository.markConnectionStatus(ApiConnectionStatus.INVALID)
                }
            }
        }

        return result
    }

    override fun appendMessage(message: ChatMessage) {
        chatDataSource.appendMessage(message)
    }

    override fun updateMessageStatus(messageId: String, status: MessageStatus) {
        chatDataSource.updateMessageStatus(messageId, status)
    }

    override fun clearSession() {
        chatDataSource.clearMessages()
    }
}
