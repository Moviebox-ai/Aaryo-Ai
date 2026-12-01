package com.example.domain.model

import com.example.core.future.MessageAttachment
import java.util.UUID

enum class MessageRole(val apiRole: String) {
    USER("user"),
    MODEL("model")
}

enum class MessageStatus {
    SENT,
    ERROR
}

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val content: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val modelId: String? = null,
    val status: MessageStatus = MessageStatus.SENT,
    val attachments: List<MessageAttachment> = emptyList()
)
