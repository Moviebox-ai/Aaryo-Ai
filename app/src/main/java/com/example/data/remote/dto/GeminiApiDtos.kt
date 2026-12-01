package com.example.data.remote.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class GeminiGenerateContentRequest(
    @Json(name = "contents") val contents: List<GeminiContentDto>,
    @Json(name = "system_instruction") val systemInstruction: GeminiContentDto? = null,
    @Json(name = "generationConfig") val generationConfig: GeminiGenerationConfigDto? = null
)

@JsonClass(generateAdapter = true)
data class GeminiContentDto(
    @Json(name = "role") val role: String? = null,
    @Json(name = "parts") val parts: List<GeminiPartDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GeminiPartDto(
    @Json(name = "text") val text: String? = null,
    @Json(name = "inline_data") val inlineData: GeminiInlineDataDto? = null
)

@JsonClass(generateAdapter = true)
data class GeminiInlineDataDto(
    @Json(name = "mime_type") val mimeType: String,
    @Json(name = "data") val data: String
)

@JsonClass(generateAdapter = true)
data class GeminiGenerationConfigDto(
    @Json(name = "temperature") val temperature: Float? = null,
    @Json(name = "maxOutputTokens") val maxOutputTokens: Int? = null
)

@JsonClass(generateAdapter = true)
data class GeminiGenerateContentResponse(
    @Json(name = "candidates") val candidates: List<GeminiCandidateDto>? = null,
    @Json(name = "promptFeedback") val promptFeedback: GeminiPromptFeedbackDto? = null,
    @Json(name = "modelVersion") val modelVersion: String? = null
)

@JsonClass(generateAdapter = true)
data class GeminiCandidateDto(
    @Json(name = "content") val content: GeminiContentDto? = null,
    @Json(name = "finishReason") val finishReason: String? = null
)

@JsonClass(generateAdapter = true)
data class GeminiPromptFeedbackDto(
    @Json(name = "blockReason") val blockReason: String? = null
)

@JsonClass(generateAdapter = true)
data class GeminiModelInfoResponse(
    @Json(name = "name") val name: String? = null,
    @Json(name = "displayName") val displayName: String? = null,
    @Json(name = "description") val description: String? = null,
    @Json(name = "supportedGenerationMethods") val supportedGenerationMethods: List<String>? = null
)

@JsonClass(generateAdapter = true)
data class GeminiModelsListResponse(
    @Json(name = "models") val models: List<GeminiModelInfoResponse>? = null
)
