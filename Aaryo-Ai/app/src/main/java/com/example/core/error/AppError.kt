package com.example.core.error

sealed class AppError(open val technicalDetail: String? = null) {
    data object MissingApiKey : AppError()
    data class InvalidApiKey(override val technicalDetail: String? = null) : AppError(technicalDetail)
    data class Unauthorized(override val technicalDetail: String? = null) : AppError(technicalDetail)
    data class RateLimitExceeded(override val technicalDetail: String? = null) : AppError(technicalDetail)
    data object NoInternet : AppError()
    data class ServerError(val statusCode: Int, override val technicalDetail: String? = null) : AppError(technicalDetail)
    data object RequestTimeout : AppError()
    data object EmptyResponse : AppError()
    data class BlockedResponse(val reason: String) : AppError(reason)
    data class MalformedResponse(override val technicalDetail: String? = null) : AppError(technicalDetail)
    data class ModelNotFound(val modelId: String) : AppError(modelId)
    data object UserCancelled : AppError()
    data class Unknown(override val technicalDetail: String? = null) : AppError(technicalDetail)
}
