package com.example

import com.example.core.config.ApiConnectionStatus
import com.example.core.config.AppConfig
import com.example.core.config.GeminiModelOption
import com.example.core.error.AppError
import com.example.core.error.ErrorHandler
import com.example.data.local.InMemoryChatDataSource
import com.example.data.local.SecureApiKeyStorage
import com.example.data.remote.GeminiRemoteDataSource
import com.example.data.remote.GeminiResponseParser
import com.example.data.remote.dto.GeminiCandidateDto
import com.example.data.remote.dto.GeminiContentDto
import com.example.data.remote.dto.GeminiGenerateContentResponse
import com.example.data.remote.dto.GeminiModelInfoResponse
import com.example.data.remote.dto.GeminiPartDto
import com.example.data.remote.dto.GeminiPromptFeedbackDto
import com.example.domain.model.ChatMessage
import com.example.domain.model.GeminiGenerationReply
import com.example.domain.model.GeminiResult
import com.example.domain.model.MessageRole
import com.example.domain.model.MessageStatus
import com.example.domain.repository.ApiKeyRepository
import com.example.domain.repository.GeminiRepository
import com.example.domain.usecase.ApiKeyFormatCheck
import com.example.domain.usecase.SendMessageUseCase
import com.example.domain.usecase.ValidateApiKeyUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class GeminiCoreUnitTest {

    private val parser = GeminiResponseParser()

    @Test
    fun `response parser extracts joined multi-part text`() {
        val response = GeminiGenerateContentResponse(
            candidates = listOf(
                GeminiCandidateDto(
                    content = GeminiContentDto(
                        role = "model",
                        parts = listOf(GeminiPartDto("Hello "), GeminiPartDto("world!"))
                    ),
                    finishReason = "STOP"
                )
            ),
            modelVersion = "gemini-2.5-flash"
        )

        val parsed = parser.parse(response, "gemini-2.5-flash")
        assertTrue(parsed is GeminiResult.Success)
        assertEquals("Hello world!", (parsed as GeminiResult.Success).data.text)
    }

    @Test
    fun `response parser detects safety blocked prompt`() {
        val response = GeminiGenerateContentResponse(
            candidates = emptyList(),
            promptFeedback = GeminiPromptFeedbackDto(blockReason = "SAFETY")
        )

        val parsed = parser.parse(response, "gemini-2.5-flash")
        assertTrue(parsed is GeminiResult.Failure)
        val error = (parsed as GeminiResult.Failure).error
        assertTrue(error is AppError.BlockedResponse)
        assertEquals("Safety", (error as AppError.BlockedResponse).reason)
    }

    @Test
    fun `response parser handles empty candidates`() {
        val response = GeminiGenerateContentResponse(candidates = emptyList())
        val parsed = parser.parse(response, "gemini-2.5-flash")
        assertTrue(parsed is GeminiResult.Failure)
        assertEquals(AppError.EmptyResponse, (parsed as GeminiResult.Failure).error)
    }

    @Test
    fun `error handler maps HTTP and network errors accurately and redacts API keys`() {
        val invalidKey = ErrorHandler.mapHttpCode(
            code = 400,
            errorBodyMessage = "API_KEY_INVALID: key AIzaSySecretKey123456789012345 is bad"
        )
        assertTrue(invalidKey is AppError.InvalidApiKey)
        assertFalse(invalidKey.technicalDetail.orEmpty().contains("AIzaSySecretKey"))

        assertTrue(ErrorHandler.mapHttpCode(401) is AppError.Unauthorized)
        assertTrue(ErrorHandler.mapHttpCode(429) is AppError.RateLimitExceeded)
        assertTrue(ErrorHandler.mapHttpCode(404, modelId = "gemini-x") is AppError.ModelNotFound)
        assertTrue(ErrorHandler.mapHttpCode(503) is AppError.ServerError)
        assertEquals(AppError.RequestTimeout, ErrorHandler.mapThrowable(SocketTimeoutException()))
        assertEquals(AppError.NoInternet, ErrorHandler.mapThrowable(UnknownHostException()))
    }

    @Test
    fun `send message use case preserves conversation history and supports retry after error`() = runTest {
        val dataSource = InMemoryChatDataSource()
        var shouldFailNext = true
        var lastReceivedHistorySize = 0

        val repo = object : GeminiRepository {
            override val messages: StateFlow<List<ChatMessage>> = dataSource.messages
            override val availableModels: StateFlow<List<GeminiModelOption>> =
                MutableStateFlow(AppConfig.supportedModels)

            override suspend fun generateReply(
                conversationHistory: List<ChatMessage>,
                modelId: String
            ): GeminiResult<GeminiGenerationReply> {
                lastReceivedHistorySize = conversationHistory.size
                return if (shouldFailNext) {
                    GeminiResult.Failure(AppError.NoInternet)
                } else {
                    GeminiResult.Success(GeminiGenerationReply("Contextual reply", modelId))
                }
            }

            override suspend fun refreshAvailableModels(): GeminiResult<List<GeminiModelOption>> =
                GeminiResult.Success(AppConfig.supportedModels)

            override fun appendMessage(message: ChatMessage) = dataSource.appendMessage(message)
            override fun updateMessageStatus(messageId: String, status: MessageStatus) =
                dataSource.updateMessageStatus(messageId, status)
            override fun clearSession() = dataSource.clearMessages()
        }

        val useCase = SendMessageUseCase(repo)

        // First call fails and marks user message ERROR
        val firstResult = useCase("First prompt", "gemini-2.5-flash")
        assertTrue(firstResult is GeminiResult.Failure)
        assertEquals(1, repo.messages.value.size)
        assertEquals(MessageStatus.ERROR, repo.messages.value.first().status)

        // Retry succeeds without duplicating user message
        shouldFailNext = false
        val failedId = repo.messages.value.first().id
        val retryResult = useCase("First prompt", "gemini-2.5-flash", retryMessageId = failedId)
        assertTrue(retryResult is GeminiResult.Success)
        assertEquals(2, repo.messages.value.size)
        assertEquals(MessageRole.USER, repo.messages.value[0].role)
        assertEquals(MessageStatus.SENT, repo.messages.value[0].status)
        assertEquals(MessageRole.MODEL, repo.messages.value[1].role)

        // Second turn sends full 3-message context window
        useCase("Follow-up question", "gemini-2.5-flash")
        assertEquals(3, lastReceivedHistorySize)
        assertEquals(4, repo.messages.value.size)
    }

    @Test
    fun `api key format validation and masking work properly`() {
        val dummyRepo = object : ApiKeyRepository {
            override val connectionStatus = MutableStateFlow(ApiConnectionStatus.NOT_CONFIGURED)
            override val hasApiKey = MutableStateFlow(false)
            override suspend fun saveApiKey(rawApiKey: String) = Unit
            override suspend fun getApiKey(): String? = null
            override suspend fun getMaskedApiKey(): String? = null
            override suspend fun deleteApiKey() = Unit
            override suspend fun validateApiKey(candidateKey: String?, modelId: String) =
                GeminiResult.Success("ok")
            override fun markConnectionStatus(status: ApiConnectionStatus) = Unit
        }

        val validator = ValidateApiKeyUseCase(dummyRepo)
        assertEquals(ApiKeyFormatCheck.EMPTY, validator.checkFormat("   "))
        assertEquals(ApiKeyFormatCheck.INVALID_FORMAT, validator.checkFormat("short"))
        assertEquals(ApiKeyFormatCheck.INVALID_FORMAT, validator.checkFormat("AIzaSy has spaces 1234567890"))
        assertEquals(ApiKeyFormatCheck.VALID, validator.checkFormat("AIzaSyD1234567890abcdefghijk"))
        assertEquals("AIzaSy••••••••hijk", SecureApiKeyStorage.maskKey("AIzaSyD1234567890abcdefghijk"))
    }

    @Test
    fun `live model filter keeps only generateContent chat models and prioritizes flash latest`() {
        val raw = listOf(
            GeminiModelInfoResponse(
                name = "models/embedding-001",
                displayName = "Embedding",
                supportedGenerationMethods = listOf("embedContent")
            ),
            GeminiModelInfoResponse(
                name = "models/gemini-2.5-flash-image-generation",
                displayName = "Image Gen",
                supportedGenerationMethods = listOf("generateContent")
            ),
            GeminiModelInfoResponse(
                name = "models/gemini-pro-latest",
                displayName = "Gemini Pro Latest",
                supportedGenerationMethods = listOf("generateContent", "countTokens")
            ),
            GeminiModelInfoResponse(
                name = "models/gemini-flash-latest",
                displayName = "Gemini Flash Latest",
                supportedGenerationMethods = listOf("generateContent", "countTokens")
            )
        )

        val filtered = GeminiRemoteDataSource.filterAndSortChatModels(raw)
        assertEquals(2, filtered.size)
        assertEquals("gemini-flash-latest", filtered[0].id)
        assertEquals("gemini-pro-latest", filtered[1].id)
        assertEquals("gemini-flash-latest", AppConfig.normalizeModelId("models/gemini-flash-latest"))
    }

    @Test
    fun `error handler extracts clean message from Google Gemini 503 JSON error payload`() {
        val raw503 = """{"error":{"code":503,"message":"The model is overloaded. Please try again later.","status":"UNAVAILABLE"}}"""
        val mapped = ErrorHandler.mapHttpCode(503, raw503, "gemini-3.8-flash")
        assertTrue(mapped is AppError.ServerError)
        val serverErr = mapped as AppError.ServerError
        assertEquals(503, serverErr.statusCode)
        assertEquals("The model is overloaded. Please try again later.", serverErr.technicalDetail)
    }
}
