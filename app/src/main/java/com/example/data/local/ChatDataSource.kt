package com.example.data.local

import com.example.domain.model.ChatMessage
import com.example.domain.model.MessageStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

interface ChatDataSource {
    val messages: StateFlow<List<ChatMessage>>
    fun appendMessage(message: ChatMessage)
    fun updateMessageStatus(messageId: String, status: MessageStatus)
    fun clearMessages()
}

/**
 * In-memory session chat store. Designed behind [ChatDataSource] so persistent
 * multi-conversation stores (Room or cloud sync) can be swapped in without
 * changing domain or presentation layers.
 */
class InMemoryChatDataSource : ChatDataSource {
    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    override val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    override fun appendMessage(message: ChatMessage) {
        _messages.update { current -> current + message }
    }

    override fun updateMessageStatus(messageId: String, status: MessageStatus) {
        _messages.update { current ->
            current.map { msg ->
                if (msg.id == messageId) msg.copy(status = status) else msg
            }
        }
    }

    override fun clearMessages() {
        _messages.value = emptyList()
    }
}
