package com.example.presentation.chat

import com.example.core.config.ApiConnectionStatus
import com.example.core.config.AppConfig
import com.example.core.config.GeminiModelOption
import com.example.core.constants.AppConstants
import com.example.core.error.AppError
import com.example.domain.model.ChatMessage

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val inputText: String = "",
    val isLoading: Boolean = false,
    val selectedModelId: String = AppConstants.DEFAULT_MODEL_ID,
    val availableModels: List<GeminiModelOption> = AppConfig.supportedModels,
    val isRefreshingModels: Boolean = false,
    val hasApiKey: Boolean = false,
    val hasCustomProxy: Boolean = false,
    val connectionStatus: ApiConnectionStatus = ApiConnectionStatus.NOT_CONFIGURED,
    val isOnline: Boolean = true,
    val activeError: AppError? = null,
    val lastFailedMessageId: String? = null,
    val lastFailedMessageText: String? = null
) {
    val canSend: Boolean
        get() = inputText.isNotBlank() && !isLoading

    val isConfiguredForRequests: Boolean
        get() = hasApiKey || hasCustomProxy
}
