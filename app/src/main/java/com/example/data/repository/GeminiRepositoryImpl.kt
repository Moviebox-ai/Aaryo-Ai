package com.example.data.repository

import com.example.core.config.ApiConnectionStatus
import com.example.core.config.AppConfig
import com.example.core.config.GeminiModelOption
import com.example.core.constants.AppConstants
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

class GeminiRepositoryImpl(
    private val remoteDataSource: GeminiRemoteDataSource,
    private val chatDataSource: ChatDataSource,
    private val apiKeyRepository: ApiKeyRepository,
    private val settingsRepository: SettingsRepository
) : GeminiRepository {

    override val messages: StateFlow<List<ChatMessage>> = chatDataSource.messages

    private val _availableModels = MutableStateFlow(AppConfig.supportedModels)
    override val availableModels: StateFlow<List<GeminiModelOption>> = _availableModels.asStateFlow()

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

        val cleanModelId = AppConfig.normalizeModelId(modelId)
        var result = remoteDataSource.generateContent(
            baseUrl = settings.effectiveBaseUrl,
            apiKey = apiKey.orEmpty(),
            modelId = cleanModelId,
            history = conversationHistory
        )

        // Automatic self-healing if the saved/selected model returns 404 (e.g. retired model snapshot)
        if (result is GeminiResult.Failure && result.error is AppError.ModelNotFound) {
            val fallbackCandidates = buildFallbackModelCandidates(
                failedModelId = cleanModelId,
                baseUrl = settings.effectiveBaseUrl,
                apiKey = apiKey.orEmpty()
            )
            for (candidateId in fallbackCandidates) {
                val retryResult = remoteDataSource.generateContent(
                    baseUrl = settings.effectiveBaseUrl,
                    apiKey = apiKey.orEmpty(),
                    modelId = candidateId,
                    history = conversationHistory
                )
                if (retryResult is GeminiResult.Success) {
                    settingsRepository.setSelectedModel(candidateId)
                    result = retryResult
                    break
                } else if (retryResult is GeminiResult.Failure && retryResult.error !is AppError.ModelNotFound) {
                    result = retryResult
                    break
                }
            }
        }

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

    override suspend fun refreshAvailableModels(): GeminiResult<List<GeminiModelOption>> {
        val apiKey = apiKeyRepository.getApiKey()
        val settings = settingsRepository.userSettings.first()
        if (apiKey.isNullOrBlank() && settings.customProxyBaseUrl.isBlank()) {
            return GeminiResult.Failure(AppError.MissingApiKey)
        }

        val result = remoteDataSource.fetchAvailableModels(
            baseUrl = settings.effectiveBaseUrl,
            apiKey = apiKey.orEmpty()
        )
        if (result is GeminiResult.Success && result.data.isNotEmpty()) {
            _availableModels.value = result.data
        }
        return result
    }

    private suspend fun buildFallbackModelCandidates(
        failedModelId: String,
        baseUrl: String,
        apiKey: String
    ): List<String> {
        val liveModels = when (val fetched = remoteDataSource.fetchAvailableModels(baseUrl, apiKey)) {
            is GeminiResult.Success -> {
                if (fetched.data.isNotEmpty()) {
                    _availableModels.value = fetched.data
                }
                fetched.data.map { it.id }
            }
            is GeminiResult.Failure -> emptyList()
        }

        return (listOf(AppConstants.DEFAULT_MODEL_ID) + liveModels + AppConfig.supportedModels.map { it.id })
            .map { AppConfig.normalizeModelId(it) }
            .distinct()
            .filterNot { it.equals(failedModelId, ignoreCase = true) }
            .take(3)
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
