package com.example.domain.repository

import com.example.core.config.GeminiModelOption
import com.example.domain.model.ChatMessage
import com.example.domain.model.GeminiGenerationReply
import com.example.domain.model.GeminiResult
import com.example.domain.model.MessageStatus
import kotlinx.coroutines.flow.StateFlow

interface GeminiRepository {
    val messages: StateFlow<List<ChatMessage>>
    val availableModels: StateFlow<List<GeminiModelOption>>

    suspend fun generateReply(
        conversationHistory: List<ChatMessage>,
        modelId: String
    ): GeminiResult<GeminiGenerationReply>

    suspend fun generateReplyWithInstruction(
        conversationHistory: List<ChatMessage>,
        modelId: String,
        additionalInstruction: String?
    ): GeminiResult<GeminiGenerationReply> = generateReply(conversationHistory, modelId)

    suspend fun refreshAvailableModels(): GeminiResult<List<GeminiModelOption>>

    fun appendMessage(message: ChatMessage)

    fun updateMessageStatus(messageId: String, status: MessageStatus)

    fun clearSession()
}
