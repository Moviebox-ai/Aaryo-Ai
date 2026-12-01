package com.example.core.error

import android.content.Context
import com.example.R
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonEncodingException
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

object ErrorHandler {

    fun mapThrowable(throwable: Throwable, modelId: String = ""): AppError {
        return when (throwable) {
            is CancellationException -> AppError.UserCancelled
            is SocketTimeoutException -> AppError.RequestTimeout
            is UnknownHostException, is ConnectException -> AppError.NoInternet
            is JsonDataException, is JsonEncodingException ->
                AppError.MalformedResponse(throwable.message)
            is HttpException -> mapHttpCode(
                code = throwable.code(),
                errorBodyMessage = extractErrorMessageSafe(throwable),
                modelId = modelId
            )
            is IOException -> {
                val msg = throwable.message.orEmpty()
                if (msg.contains("timeout", ignoreCase = true)) {
                    AppError.RequestTimeout
                } else {
                    AppError.NoInternet
                }
            }
            else -> AppError.Unknown(throwable.message)
        }
    }

    fun mapHttpCode(
        code: Int,
        errorBodyMessage: String? = null,
        modelId: String = ""
    ): AppError {
        val body = errorBodyMessage.orEmpty()
        return when (code) {
            400 -> {
                if (body.contains("API_KEY_INVALID", ignoreCase = true) ||
                    body.contains("API key not valid", ignoreCase = true)
                ) {
                    AppError.InvalidApiKey(sanitizeDetail(body))
                } else {
                    AppError.MalformedResponse(sanitizeDetail(body))
                }
            }
            401 -> AppError.Unauthorized(sanitizeDetail(body))
            403 -> {
                if (body.contains("API_KEY", ignoreCase = true) ||
                    body.contains("key", ignoreCase = true)
                ) {
                    AppError.InvalidApiKey(sanitizeDetail(body))
                } else {
                    AppError.Unauthorized(sanitizeDetail(body))
                }
            }
            404 -> AppError.ModelNotFound(modelId)
            429 -> AppError.RateLimitExceeded(sanitizeDetail(body))
            408, 504 -> AppError.RequestTimeout
            in 500..599 -> AppError.ServerError(code, sanitizeDetail(body))
            else -> AppError.Unknown("HTTP $code")
        }
    }

    fun toUserMessage(context: Context, error: AppError): String {
        return when (error) {
            AppError.MissingApiKey -> context.getString(R.string.error_missing_api_key)
            is AppError.InvalidApiKey -> context.getString(R.string.error_invalid_api_key)
            is AppError.Unauthorized -> context.getString(R.string.error_unauthorized)
            is AppError.RateLimitExceeded -> context.getString(R.string.error_rate_limit)
            AppError.NoInternet -> context.getString(R.string.error_no_internet)
            is AppError.ServerError -> context.getString(R.string.error_server)
            AppError.RequestTimeout -> context.getString(R.string.error_timeout)
            AppError.EmptyResponse -> context.getString(R.string.error_empty_response)
            is AppError.BlockedResponse ->
                context.getString(R.string.error_blocked_response, error.reason)
            is AppError.MalformedResponse -> context.getString(R.string.error_malformed_response)
            is AppError.ModelNotFound -> context.getString(R.string.error_model_not_found)
            AppError.UserCancelled -> context.getString(R.string.error_cancelled)
            is AppError.Unknown -> context.getString(R.string.error_unknown)
        }
    }

    private fun extractErrorMessageSafe(exception: HttpException): String? {
        return try {
            exception.response()?.errorBody()?.string()?.take(500)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Never reflect potential API key strings into error messages.
     */
    private fun sanitizeDetail(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return raw.replace(Regex("AIza[0-9A-Za-z_-]{10,}"), "[REDACTED_KEY]")
    }
}
