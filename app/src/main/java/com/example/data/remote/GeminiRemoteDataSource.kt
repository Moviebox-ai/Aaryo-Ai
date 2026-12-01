package com.example.data.remote

import com.example.core.config.AppConfig
import com.example.core.config.GeminiModelOption
import com.example.core.error.AppError
import com.example.core.error.ErrorHandler
import com.example.core.network.NetworkConnectivityMonitor
import com.example.core.future.MessageAttachment
import com.example.data.remote.dto.GeminiContentDto
import com.example.data.remote.dto.GeminiGenerateContentRequest
import com.example.data.remote.dto.GeminiGenerationConfigDto
import com.example.data.remote.dto.GeminiInlineDataDto
import com.example.data.remote.dto.GeminiModelInfoResponse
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
        systemInstruction: String? = null,
        temperature: Float? = null,
        maxOutputTokens: Int? = null
    ): GeminiResult<GeminiGenerationReply> = withContext(Dispatchers.IO) {
        if (!connectivityMonitor.isCurrentlyConnected()) {
            return@withContext GeminiResult.Failure(AppError.NoInternet)
        }

        val cleanModelId = AppConfig.normalizeModelId(modelId)
        val normalizedBase = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        val endpointUrl = "${normalizedBase}v1beta/models/$cleanModelId:generateContent"

        val contents = history.map { message ->
            val parts = buildList {
                if (message.content.isNotBlank()) {
                    add(GeminiPartDto(text = message.content))
                }
                message.attachments.forEach { attachment ->
                    when (attachment) {
                        is MessageAttachment.Image -> {
                            val b64 = attachment.base64Data
                            if (!b64.isNullOrBlank()) {
                                add(
                                    GeminiPartDto(
                                        inlineData = GeminiInlineDataDto(
                                            mimeType = attachment.mimeType,
                                            data = b64
                                        )
                                    )
                                )
                            }
                        }
                        is MessageAttachment.FileDocument -> {
                            val docText = attachment.textPreview?.takeIf { it.isNotBlank() }
                                ?: "[Attached file: ${attachment.displayName}]"
                            add(
                                GeminiPartDto(
                                    text = "Attached Document (${attachment.displayName}):\n$docText"
                                )
                            )
                        }
                        is MessageAttachment.AudioClip -> Unit
                    }
                }
                if (isEmpty()) {
                    add(GeminiPartDto(text = "Analyze the attached content."))
                }
            }
            GeminiContentDto(
                role = message.role.apiRole,
                parts = parts
            )
        }

        val sysInstructionDto = systemInstruction?.takeIf { it.isNotBlank() }?.let {
            GeminiContentDto(parts = listOf(GeminiPartDto(text = it)))
        }

        val genConfig = if (temperature != null || maxOutputTokens != null) {
            GeminiGenerationConfigDto(
                temperature = temperature,
                maxOutputTokens = maxOutputTokens
            )
        } else {
            null
        }

        val request = GeminiGenerateContentRequest(
            contents = contents,
            systemInstruction = sysInstructionDto,
            generationConfig = genConfig
        )

        try {
            val response = apiService.generateContent(
                endpointUrl = endpointUrl,
                apiKey = apiKey,
                request = request
            )
            if (response.isSuccessful) {
                responseParser.parse(response.body(), requestedModelId = cleanModelId)
            } else {
                val errorBody = runCatching { response.errorBody()?.string()?.take(500) }.getOrNull()
                GeminiResult.Failure(
                    ErrorHandler.mapHttpCode(
                        code = response.code(),
                        errorBodyMessage = errorBody,
                        modelId = cleanModelId
                    )
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (throwable: Throwable) {
            GeminiResult.Failure(ErrorHandler.mapThrowable(throwable, modelId = cleanModelId))
        }
    }

    suspend fun fetchAvailableModels(
        baseUrl: String,
        apiKey: String
    ): GeminiResult<List<GeminiModelOption>> = withContext(Dispatchers.IO) {
        if (!connectivityMonitor.isCurrentlyConnected()) {
            return@withContext GeminiResult.Failure(AppError.NoInternet)
        }

        val normalizedBase = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        val endpointUrl = "${normalizedBase}v1beta/models?pageSize=100"

        try {
            val response = apiService.listModels(
                endpointUrl = endpointUrl,
                apiKey = apiKey
            )
            if (response.isSuccessful) {
                val liveModels = filterAndSortChatModels(response.body()?.models.orEmpty())
                GeminiResult.Success(liveModels)
            } else {
                val errorBody = runCatching { response.errorBody()?.string()?.take(500) }.getOrNull()
                GeminiResult.Failure(
                    ErrorHandler.mapHttpCode(
                        code = response.code(),
                        errorBodyMessage = errorBody
                    )
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (throwable: Throwable) {
            GeminiResult.Failure(ErrorHandler.mapThrowable(throwable))
        }
    }

    suspend fun verifyConnection(
        baseUrl: String,
        apiKey: String,
        modelId: String
    ): GeminiResult<List<GeminiModelOption>> = fetchAvailableModels(baseUrl, apiKey)

    companion object {
        private val EXCLUDED_KEYWORDS = listOf(
            "embedding",
            "imagen",
            "veo",
            "tts",
            "native-audio",
            "audio",
            "robotics",
            "computer-use",
            "aqa",
            "bisection",
            "image-generation",
            "-image"
        )

        fun filterAndSortChatModels(rawModels: List<GeminiModelInfoResponse>): List<GeminiModelOption> {
            return rawModels
                .filter { dto ->
                    val methods = dto.supportedGenerationMethods.orEmpty()
                    val id = dto.name.orEmpty().removePrefix("models/").lowercase()
                    methods.contains("generateContent") &&
                        id.startsWith("gemini-") &&
                        EXCLUDED_KEYWORDS.none { keyword -> id.contains(keyword) }
                }
                .map { dto ->
                    val id = dto.name.orEmpty().removePrefix("models/").trim()
                    val displayName = dto.displayName?.takeIf { it.isNotBlank() } ?: id
                    val tagline = dto.description?.takeIf { it.isNotBlank() }?.take(100)
                        ?: "Live Gemini text chat model"
                    val badge = when {
                        id == "gemini-flash-latest" -> "Recommended"
                        id.contains("flash-lite") -> "Fastest"
                        id.contains("pro") -> "Pro"
                        id.contains("flash") -> "Flash"
                        id.contains("preview") || id.contains("exp") -> "Preview"
                        else -> "Gemini"
                    }
                    GeminiModelOption(
                        id = id,
                        displayName = displayName,
                        tagline = tagline,
                        badge = badge
                    )
                }
                .distinctBy { it.id }
                .sortedWith(
                    compareBy<GeminiModelOption>(
                        { modelPriority(it.id) },
                        { it.displayName }
                    )
                )
        }

        private fun modelPriority(id: String): Int {
            val lower = id.lowercase()
            return when {
                lower == "gemini-flash-latest" -> 0
                lower.contains("flash") && !lower.contains("lite") && !lower.contains("exp") && !lower.contains("2.0") && !lower.contains("1.5") -> 1
                lower == "gemini-pro-latest" -> 2
                lower.contains("pro") && !lower.contains("exp") && !lower.contains("1.5") -> 3
                lower == "gemini-flash-lite-latest" -> 4
                lower.contains("flash-lite") -> 5
                lower.contains("flash") -> 6
                else -> 7
            }
        }
    }
}
