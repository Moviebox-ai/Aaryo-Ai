package com.example.core.future

import com.example.domain.model.ChatMessage
import kotlinx.coroutines.flow.Flow

/**
 * Future-ready extension contracts enabling incremental addition of:
 * - Streaming Gemini SSE responses
 * - Multimodal attachments (images, audio, files)
 * - Multi-conversation persistence & export
 * - Tool / function calling & custom system instructions
 * - Cloud sync & voice I/O
 *
 * These contracts are intentionally lightweight and unimplemented in v1 so core
 * text chat remains clean, fast, and maintainable.
 */

sealed interface MessageAttachment {
    val mimeType: String
    data class Image(
        val uriString: String,
        override val mimeType: String,
        val base64Data: String? = null
    ) : MessageAttachment

    data class FileDocument(
        val uriString: String,
        val displayName: String,
        override val mimeType: String,
        val textPreview: String? = null
    ) : MessageAttachment

    data class AudioClip(val uriString: String, val durationMs: Long, override val mimeType: String) : MessageAttachment
}

data class GeminiStreamChunk(
    val deltaText: String,
    val isComplete: Boolean = false
)

interface StreamingGeminiDataSource {
    fun streamGenerateContent(
        apiKey: String,
        modelId: String,
        history: List<ChatMessage>,
        systemInstruction: String? = null
    ): Flow<GeminiStreamChunk>
}

data class ConversationMetadata(
    val id: String,
    val title: String,
    val updatedAtMillis: Long,
    val modelId: String
)

interface PersistentConversationStore {
    fun observeConversations(): Flow<List<ConversationMetadata>>
    suspend fun createConversation(modelId: String): String
    suspend fun deleteConversation(conversationId: String)
    suspend fun exportConversationMarkdown(conversationId: String): String
}

data class AiToolDeclaration(
    val name: String,
    val description: String,
    val parametersJsonSchema: String
)

interface AiToolExecutor {
    val declaration: AiToolDeclaration
    suspend fun execute(argumentsJson: String): String
}
