package com.example.domain.usecase

import com.example.core.constants.AppConstants
import com.example.domain.model.GeminiResult
import com.example.domain.repository.ApiKeyRepository

enum class ApiKeyFormatCheck {
    VALID,
    EMPTY,
    INVALID_FORMAT
}

class ValidateApiKeyUseCase(
    private val apiKeyRepository: ApiKeyRepository
) {
    fun checkFormat(rawKey: String): ApiKeyFormatCheck {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) return ApiKeyFormatCheck.EMPTY
        if (trimmed.length < AppConstants.MIN_API_KEY_LENGTH || trimmed.any { it.isWhitespace() }) {
            return ApiKeyFormatCheck.INVALID_FORMAT
        }
        return ApiKeyFormatCheck.VALID
    }

    suspend fun verifyWithGemini(candidateKey: String? = null, modelId: String): GeminiResult<String> {
        return apiKeyRepository.validateApiKey(candidateKey?.trim()?.takeIf { it.isNotEmpty() }, modelId)
    }
}
