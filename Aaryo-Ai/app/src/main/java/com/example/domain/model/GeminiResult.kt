package com.example.domain.model

import com.example.core.error.AppError

sealed class GeminiResult<out T> {
    data class Success<T>(val data: T) : GeminiResult<T>()
    data class Failure(val error: AppError) : GeminiResult<Nothing>()
}

data class GeminiGenerationReply(
    val text: String,
    val modelId: String,
    val finishReason: String? = null
)
