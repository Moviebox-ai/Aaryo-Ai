package com.example.data.remote

import com.example.core.error.AppError
import com.example.data.remote.dto.GeminiGenerateContentResponse
import com.example.domain.model.GeminiGenerationReply
import com.example.domain.model.GeminiResult

class GeminiResponseParser {

    fun parse(
        response: GeminiGenerateContentResponse?,
        requestedModelId: String
    ): GeminiResult<GeminiGenerationReply> {
        if (response == null) {
            return GeminiResult.Failure(AppError.MalformedResponse("Null response body"))
        }

        val promptBlockReason = response.promptFeedback?.blockReason
        if (!promptBlockReason.isNullOrBlank() && promptBlockReason != "BLOCK_REASON_UNSPECIFIED") {
            return GeminiResult.Failure(AppError.BlockedResponse(formatBlockReason(promptBlockReason)))
        }

        val candidates = response.candidates
        if (candidates.isNullOrEmpty()) {
            return GeminiResult.Failure(AppError.EmptyResponse)
        }

        val primaryCandidate = candidates.first()
        val finishReason = primaryCandidate.finishReason
        val extractedText = primaryCandidate.content
            ?.parts
            .orEmpty()
            .mapNotNull { it.text }
            .joinToString(separator = "")
            .trim()

        if (extractedText.isEmpty()) {
            return when (finishReason) {
                "SAFETY", "RECITATION", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII" ->
                    GeminiResult.Failure(AppError.BlockedResponse(formatBlockReason(finishReason)))
                else -> GeminiResult.Failure(AppError.EmptyResponse)
            }
        }

        val finalModel = response.modelVersion?.takeIf { it.isNotBlank() } ?: requestedModelId
        return GeminiResult.Success(
            GeminiGenerationReply(
                text = extractedText,
                modelId = finalModel,
                finishReason = finishReason
            )
        )
    }

    private fun formatBlockReason(rawReason: String): String {
        return rawReason
            .lowercase()
            .replace('_', ' ')
            .replaceFirstChar { it.uppercase() }
    }
}
