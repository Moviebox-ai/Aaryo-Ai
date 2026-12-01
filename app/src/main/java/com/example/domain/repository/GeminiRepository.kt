package com.example.domain.repository

import com.example.domain.model.ChatMessage
import com.example.domain.model.GeminiGenerationReply
import com.example.domain.model.GeminiResult
import kotlinx.coroutines.flow.StateFlow

interface GeminiRepository {
    val messages: StateFlow<List<ChatMessage>>

    suspend fun generateReply(
        conversationHistory: List<ChatMessage>,
        modelId: String
    ): GeminiResult<GeminiGenerationReply>

    fun appendMessage(message: ChatMessage)

    fun updateMessageStatus(messageId: String, status: com.example.domain.model.MessageStatus)

    fun clearSession()
}
