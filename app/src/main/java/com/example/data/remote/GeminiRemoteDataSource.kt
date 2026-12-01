package com.example.data.remote

import com.example.core.error.AppError
import com.example.core.error.ErrorHandler
import com.example.core.network.NetworkConnectivityMonitor
import com.example.data.remote.dto.GeminiContentDto
import com.example.data.remote.dto.GeminiGenerateContentRequest
import com.example.data.remote.dto.GeminiGenerationConfigDto
import com.example.data.remote.dto.GeminiPartDto
import com.example.domain.model.ChatMessage
import com.example.domain.model.GeminiGenerationReply
import com.example.domain.model.GeminiResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class GeminiRemoteDataSource(
    private val apiService: GeminiApiService,
    private val responseParser: GeminiResponseParser,
    private val connectivityMonitor: NetworkConnectivityMonitor
) {
    suspend fun generateContent(
        baseUrl: String,
        apiKey: String,
        modelId: String,
        history: List<ChatMessage>,
        systemInstruction: String? = null
    ): GeminiResult<GeminiGenerationReply> = withContext(Dispatchers.IO) {
        if (!connectivityMonitor.isCurrentlyConnected()) {
            return@withContext GeminiResult.Failure(AppError.NoInternet)
        }

        val normalizedBase = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        val endpointUrl = "${normalizedBase}v1beta/models/$modelId:generateContent"

        val contents = history.map { message ->
            GeminiContentDto(
                role = message.role.apiRole,
                parts = listOf(GeminiPartDto(text = message.content))
            )
        }

        val sysInstructionDto = systemInstruction?.takeIf { it.isNotBlank() }?.let {
            GeminiContentDto(parts = listOf(GeminiPartDto(text = it)))
        }

        val request = GeminiGenerateContentRequest(
            contents = contents,
            systemInstruction = sysInstructionDto,
            generationConfig = GeminiGenerationConfigDto(
                temperature = 0.7f
            )
        )

        try {
            val response = apiService.generateContent(
                endpointUrl = endpointUrl,
                apiKey = apiKey,
                request = request
            )
            if (response.isSuccessful) {
                responseParser.parse(response.body(), requestedModelId = modelId)
            } else {
                val errorBody = runCatching { response.errorBody()?.string()?.take(500) }.getOrNull()
                GeminiResult.Failure(
                    ErrorHandler.mapHttpCode(
                        code = response.code(),
                        errorBodyMessage = errorBody,
                        modelId = modelId
                    )
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (throwable: Throwable) {
            GeminiResult.Failure(ErrorHandler.mapThrowable(throwable, modelId = modelId))
        }
    }

    suspend fun verifyConnection(
        baseUrl: String,
        apiKey: String,
        modelId: String
    ): GeminiResult<String> = withContext(Dispatchers.IO) {
        if (!connectivityMonitor.isCurrentlyConnected()) {
            return@withContext GeminiResult.Failure(AppError.NoInternet)
        }

        val normalizedBase = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        val endpointUrl = "${normalizedBase}v1beta/models/$modelId"

        try {
            val response = apiService.getModelInfo(
                endpointUrl = endpointUrl,
                apiKey = apiKey
            )
            if (response.isSuccessful) {
                val displayName = response.body()?.displayName?.takeIf { it.isNotBlank() } ?: modelId
                GeminiResult.Success(displayName)
            } else {
                val errorBody = runCatching { response.errorBody()?.string()?.take(500) }.getOrNull()
                GeminiResult.Failure(
                    ErrorHandler.mapHttpCode(
                        code = response.code(),
                        errorBodyMessage = errorBody,
                        modelId = modelId
                    )
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (throwable: Throwable) {
            GeminiResult.Failure(ErrorHandler.mapThrowable(throwable, modelId = modelId))
        }
    }
}
