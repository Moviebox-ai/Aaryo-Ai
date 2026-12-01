package com.example.domain.usecase

import com.example.core.constants.AppConstants
import com.example.core.error.AppError
import com.example.domain.model.ChatMessage
import com.example.domain.model.GeminiGenerationReply
import com.example.domain.model.GeminiResult
import com.example.domain.model.MessageRole
import com.example.domain.model.MessageStatus
import com.example.domain.repository.GeminiRepository

class SendMessageUseCase(
    private val geminiRepository: GeminiRepository
) {
    /**
     * Appends the user message (unless retrying an existing failed message), builds the
     * contextual conversation window, requests a Gemini response, and appends the AI reply.
     */
    suspend operator fun invoke(
        rawInput: String,
        modelId: String,
        retryMessageId: String? = null,
        attachments: List<com.example.core.future.MessageAttachment> = emptyList()
    ): GeminiResult<ChatMessage> {
        val trimmed = rawInput.trim().ifEmpty {
            if (attachments.isNotEmpty()) "Analyze the attached content." else ""
        }
        if (trimmed.isEmpty()) {
            return GeminiResult.Failure(AppError.EmptyResponse)
        }

        val activeUserMessage = if (retryMessageId != null) {
            geminiRepository.updateMessageStatus(retryMessageId, MessageStatus.SENT)
            geminiRepository.messages.value.firstOrNull { it.id == retryMessageId }
                ?: ChatMessage(
                    role = MessageRole.USER,
                    content = trimmed,
                    attachments = attachments
                ).also {
                    geminiRepository.appendMessage(it)
                }
        } else {
            ChatMessage(
                role = MessageRole.USER,
                content = trimmed,
                attachments = attachments
            ).also {
                geminiRepository.appendMessage(it)
            }
        }

        val contextWindow = geminiRepository.messages.value
            .filter { it.status == MessageStatus.SENT }
            .takeLast(AppConstants.MAX_HISTORY_MESSAGES)

        return when (val result = geminiRepository.generateReply(contextWindow, modelId)) {
            is GeminiResult.Success<GeminiGenerationReply> -> {
                val aiMessage = ChatMessage(
                    role = MessageRole.MODEL,
                    content = result.data.text,
                    modelId = result.data.modelId,
                    status = MessageStatus.SENT
                )
                geminiRepository.appendMessage(aiMessage)
                GeminiResult.Success(aiMessage)
            }
            is GeminiResult.Failure -> {
                if (result.error != AppError.UserCancelled) {
                    geminiRepository.updateMessageStatus(activeUserMessage.id, MessageStatus.ERROR)
                }
                result
            }
        }
    }
}
