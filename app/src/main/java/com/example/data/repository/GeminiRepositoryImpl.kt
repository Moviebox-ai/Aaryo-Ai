package com.example.data.repository

import com.example.ai.AaryoPersonality
import com.example.core.config.ApiConnectionStatus
import com.example.core.config.AppConfig
import com.example.core.config.GeminiModelOption
import com.example.core.constants.AppConstants
import com.example.core.error.AppError
import com.example.data.local.AuthSessionStore
import com.example.data.local.ChatDataSource
import com.example.data.remote.GeminiRemoteDataSource
import com.example.database.UsageStatsRepository
import com.example.domain.model.ChatMessage
import com.example.domain.model.GeminiGenerationReply
import com.example.domain.model.GeminiResult
import com.example.domain.model.MessageStatus
import com.example.domain.repository.ApiKeyRepository
import com.example.domain.repository.GeminiRepository
import com.example.domain.repository.SettingsRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

class GeminiRepositoryImpl(
    private val remoteDataSource: GeminiRemoteDataSource,
    private val chatDataSource: ChatDataSource,
    private val apiKeyRepository: ApiKeyRepository,
    private val settingsRepository: SettingsRepository,
    private val usageStatsRepository: UsageStatsRepository? = null,
    private val memoryRepository: MemoryRepository? = null,
    private val authSessionStore: AuthSessionStore? = null,
    private val retryDelayMillis: Long = DEFAULT_RETRY_DELAY_MS
) : GeminiRepository {

    override val messages: StateFlow<List<ChatMessage>> = chatDataSource.messages

    private val _availableModels = MutableStateFlow(AppConfig.supportedModels)
    override val availableModels: StateFlow<List<GeminiModelOption>> = _availableModels.asStateFlow()

    override suspend fun generateReply(
        conversationHistory: List<ChatMessage>,
        modelId: String
    ): GeminiResult<GeminiGenerationReply> = generateReplyWithInstruction(
        conversationHistory = conversationHistory,
        modelId = modelId,
        additionalInstruction = null
    )

    override suspend fun generateReplyWithInstruction(
        conversationHistory: List<ChatMessage>,
        modelId: String,
        additionalInstruction: String?
    ): GeminiResult<GeminiGenerationReply> {
        val apiKey = apiKeyRepository.getApiKey()
        val settings = settingsRepository.userSettings.first()

        // Allow empty client key ONLY when using a custom server-side backend proxy
        if (apiKey.isNullOrBlank() && settings.customProxyBaseUrl.isBlank()) {
            apiKeyRepository.markConnectionStatus(ApiConnectionStatus.NOT_CONFIGURED)
            return GeminiResult.Failure(AppError.MissingApiKey)
        }

        val cleanModelId = AppConfig.normalizeModelId(modelId)
        val baseUrl = settings.effectiveBaseUrl
        val key = apiKey.orEmpty()
        val memoryContext = memoryRepository?.buildPromptMemoryBlock()
        val combinedAddon = listOfNotNull(
            settings.customSystemInstruction.takeIf { it.isNotBlank() },
            memoryContext?.takeIf { it.isNotBlank() },
            additionalInstruction?.takeIf { it.isNotBlank() }
        ).joinToString("\n\n").takeIf { it.isNotBlank() }
        val callSign = authSessionStore?.sessionState?.first()?.currentUser?.callSign
            ?.takeIf { it.isNotBlank() } ?: "Sir"
        val systemPrompt = AaryoPersonality.buildSystemInstruction(
            personality = settings.personalityMode,
            language = settings.language,
            toolOverridePrompt = combinedAddon,
            userCallSign = callSign
        )

        var result = remoteDataSource.generateContent(
            baseUrl = baseUrl,
            apiKey = key,
            modelId = cleanModelId,
            history = conversationHistory,
            systemInstruction = systemPrompt,
            temperature = settings.temperature,
            maxOutputTokens = settings.maxOutputTokens
        )

        // 1. Transient server error (HTTP 500/502/503): retry same model once with short backoff,
        // then seamlessly fall back to healthy alternate live models if the primary model is overloaded.
        if (result is GeminiResult.Failure && result.error is AppError.ServerError) {
            if (retryDelayMillis > 0L) {
                delay(retryDelayMillis)
            }
            val sameModelRetry = remoteDataSource.generateContent(
                baseUrl = baseUrl,
                apiKey = key,
                modelId = cleanModelId,
                history = conversationHistory,
                systemInstruction = systemPrompt,
                temperature = settings.temperature,
                maxOutputTokens = settings.maxOutputTokens
            )
            result = sameModelRetry

            if (result is GeminiResult.Failure && result.error is AppError.ServerError) {
                val alternateCandidates = buildFallbackModelCandidates(
                    failedModelId = cleanModelId,
                    baseUrl = baseUrl,
                    apiKey = key,
                    maxCandidates = 2
                )
                for (candidateId in alternateCandidates) {
                    val altResult = remoteDataSource.generateContent(
                        baseUrl = baseUrl,
                        apiKey = key,
                        modelId = candidateId,
                        history = conversationHistory,
                        systemInstruction = systemPrompt,
                        temperature = settings.temperature,
                        maxOutputTokens = settings.maxOutputTokens
                    )
                    if (altResult is GeminiResult.Success) {
                        result = altResult
                        break
                    } else if (altResult is GeminiResult.Failure &&
                        altResult.error !is AppError.ServerError &&
                        altResult.error !is AppError.ModelNotFound
                    ) {
                        result = altResult
                        break
                    }
                }
            }
        }

        // 2. Model not found (HTTP 404, e.g. retired model snapshot): self-heal to a working live model.
        if (result is GeminiResult.Failure && result.error is AppError.ModelNotFound) {
            val fallbackCandidates = buildFallbackModelCandidates(
                failedModelId = cleanModelId,
                baseUrl = baseUrl,
                apiKey = key,
                maxCandidates = 3
            )
            for (candidateId in fallbackCandidates) {
                val retryResult = remoteDataSource.generateContent(
                    baseUrl = baseUrl,
                    apiKey = key,
                    modelId = candidateId,
                    history = conversationHistory,
                    systemInstruction = systemPrompt,
                    temperature = settings.temperature,
                    maxOutputTokens = settings.maxOutputTokens
                )
                if (retryResult is GeminiResult.Success) {
                    settingsRepository.setSelectedModel(candidateId)
                    result = retryResult
                    break
                } else if (retryResult is GeminiResult.Failure &&
                    retryResult.error !is AppError.ModelNotFound &&
                    retryResult.error !is AppError.ServerError
                ) {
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
                runCatching { usageStatsRepository?.recordMessageSent() }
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
        apiKey: String,
        maxCandidates: Int
    ): List<String> {
        val existingLive = _availableModels.value.map { it.id }
        val liveModels = if (existingLive != AppConfig.supportedModels.map { it.id } && existingLive.isNotEmpty()) {
            existingLive
        } else {
            when (val fetched = remoteDataSource.fetchAvailableModels(baseUrl, apiKey)) {
                is GeminiResult.Success -> {
                    if (fetched.data.isNotEmpty()) {
                        _availableModels.value = fetched.data
                    }
                    fetched.data.map { it.id }
                }
                is GeminiResult.Failure -> emptyList()
            }
        }

        return (liveModels + listOf(AppConstants.DEFAULT_MODEL_ID) + AppConfig.supportedModels.map { it.id })
            .map { AppConfig.normalizeModelId(it) }
            .distinct()
            .filterNot { it.equals(failedModelId, ignoreCase = true) }
            .take(maxCandidates)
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

    companion object {
        private const val DEFAULT_RETRY_DELAY_MS = 800L
    }
}
