package com.example.presentation.chat

import com.example.core.config.ApiConnectionStatus
import com.example.core.config.AppConfig
import com.example.core.config.GeminiModelOption
import com.example.core.constants.AppConstants
import com.example.core.error.AppError
import com.example.core.future.MessageAttachment
import com.example.data.local.ChatSessionRecord
import com.example.domain.model.ChatMessage

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val sessions: List<ChatSessionRecord> = emptyList(),
    val activeSessionId: String = "",
    val inputText: String = "",
    val pendingAttachments: List<MessageAttachment> = emptyList(),
    val isResolvingAttachment: Boolean = false,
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
    val lastFailedMessageText: String? = null,
    val isSearchOpen: Boolean = false,
    val inChatSearchQuery: String = "",
    val speakingMessageId: String? = null
) {
    val canSend: Boolean
        get() = (inputText.isNotBlank() || pendingAttachments.isNotEmpty()) &&
            !isLoading &&
            !isResolvingAttachment

    val isConfiguredForRequests: Boolean
        get() = hasApiKey || hasCustomProxy

    val displayedMessages: List<ChatMessage>
        get() {
            val q = inChatSearchQuery.trim().lowercase()
            if (!isSearchOpen || q.isEmpty()) return messages
            return messages.filter { it.content.lowercase().contains(q) }
        }

    val activeSessions: List<ChatSessionRecord>
        get() = sessions.filterNot { it.isArchived }

    val archivedSessions: List<ChatSessionRecord>
        get() = sessions.filter { it.isArchived }
}
