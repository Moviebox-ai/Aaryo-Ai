package com.example.data.local

import android.content.Context
import com.example.core.constants.AppConstants
import com.example.domain.model.ChatMessage
import com.example.domain.model.MessageRole
import com.example.domain.model.MessageStatus
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.UUID

// --- Persistent Conversation History ---

@JsonClass(generateAdapter = true)
data class PersistedMessageDto(
    val id: String,
    val role: String,
    val content: String,
    val timestampMillis: Long,
    val modelId: String? = null,
    val status: String = MessageStatus.SENT.name
)

@JsonClass(generateAdapter = true)
data class ChatSessionRecord(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New Session",
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val messages: List<PersistedMessageDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ChatArchiveEnvelope(
    val activeSessionId: String? = null,
    val sessions: List<ChatSessionRecord> = emptyList()
)

interface ChatHistoryDataSource : ChatDataSource {
    val sessions: StateFlow<List<ChatSessionRecord>>
    val activeSessionId: StateFlow<String>
    fun startNewSession(): String
    fun selectSession(sessionId: String)
    fun deleteSession(sessionId: String)
    fun removeMessage(messageId: String)
    fun clearAllHistory()
}

/**
 * Local JSON-persisted multi-session chat store saved strictly inside app-private filesDir.
 * Completely separate from Android Keystore API credentials.
 */
class LocalChatHistoryStore(
    context: Context,
    moshi: Moshi
) : ChatHistoryDataSource {

    private val storageFile = File(context.applicationContext.filesDir, AppConstants.CHAT_HISTORY_FILE)
    private val adapter = moshi.adapter(ChatArchiveEnvelope::class.java)

    private val _sessions = MutableStateFlow<List<ChatSessionRecord>>(emptyList())
    override val sessions: StateFlow<List<ChatSessionRecord>> = _sessions.asStateFlow()

    private val _activeSessionId = MutableStateFlow(UUID.randomUUID().toString())
    override val activeSessionId: StateFlow<String> = _activeSessionId.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    override val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    init {
        loadFromDisk()
    }

    private fun loadFromDisk() {
        val loaded = runCatching {
            if (storageFile.exists()) adapter.fromJson(storageFile.readText()) else null
        }.getOrNull()

        if (loaded != null && loaded.sessions.isNotEmpty()) {
            _sessions.value = loaded.sessions.sortedByDescending { it.updatedAtMillis }
            val active = loaded.sessions.firstOrNull { it.id == loaded.activeSessionId }
                ?: loaded.sessions.first()
            _activeSessionId.value = active.id
            _messages.value = active.messages.map { it.toDomain() }
        } else {
            val freshId = UUID.randomUUID().toString()
            _activeSessionId.value = freshId
            _sessions.value = emptyList()
            _messages.value = emptyList()
        }
    }

    private fun persistToDisk() {
        runCatching {
            val envelope = ChatArchiveEnvelope(
                activeSessionId = _activeSessionId.value,
                sessions = _sessions.value
            )
            storageFile.writeText(adapter.toJson(envelope))
        }
    }

    private fun syncActiveSession(updatedMessages: List<ChatMessage>) {
        _messages.value = updatedMessages
        val sessionId = _activeSessionId.value
        if (updatedMessages.isEmpty()) {
            _sessions.update { list -> list.filterNot { it.id == sessionId } }
        } else {
            val firstUserText = updatedMessages.firstOrNull { it.role == MessageRole.USER }?.content
                ?.trim()
                ?.replace("\n", " ")
                ?.take(46)
                ?: "Aaryo Session"
            val record = ChatSessionRecord(
                id = sessionId,
                title = firstUserText,
                updatedAtMillis = System.currentTimeMillis(),
                messages = updatedMessages.map { it.toDto() }
            )
            _sessions.update { list ->
                (listOf(record) + list.filterNot { it.id == sessionId })
                    .sortedByDescending { it.updatedAtMillis }
                    .take(30)
            }
        }
        persistToDisk()
    }

    override fun appendMessage(message: ChatMessage) {
        syncActiveSession(_messages.value + message)
    }

    override fun updateMessageStatus(messageId: String, status: MessageStatus) {
        val updated = _messages.value.map { msg ->
            if (msg.id == messageId) msg.copy(status = status) else msg
        }
        syncActiveSession(updated)
    }

    override fun removeMessage(messageId: String) {
        syncActiveSession(_messages.value.filterNot { it.id == messageId })
    }

    override fun clearMessages() {
        syncActiveSession(emptyList())
    }

    override fun startNewSession(): String {
        val newId = UUID.randomUUID().toString()
        _activeSessionId.value = newId
        _messages.value = emptyList()
        persistToDisk()
        return newId
    }

    override fun selectSession(sessionId: String) {
        val target = _sessions.value.firstOrNull { it.id == sessionId } ?: return
        _activeSessionId.value = target.id
        _messages.value = target.messages.map { it.toDomain() }
        persistToDisk()
    }

    override fun deleteSession(sessionId: String) {
        _sessions.update { list -> list.filterNot { it.id == sessionId } }
        if (_activeSessionId.value == sessionId) {
            val next = _sessions.value.firstOrNull()
            if (next != null) {
                _activeSessionId.value = next.id
                _messages.value = next.messages.map { it.toDomain() }
            } else {
                _activeSessionId.value = UUID.randomUUID().toString()
                _messages.value = emptyList()
            }
        }
        persistToDisk()
    }

    override fun clearAllHistory() {
        _sessions.value = emptyList()
        _messages.value = emptyList()
        _activeSessionId.value = UUID.randomUUID().toString()
        runCatching { if (storageFile.exists()) storageFile.delete() }
    }

    private fun ChatMessage.toDto() = PersistedMessageDto(
        id = id,
        role = role.name,
        content = content,
        timestampMillis = timestampMillis,
        modelId = modelId,
        status = status.name
    )

    private fun PersistedMessageDto.toDomain() = ChatMessage(
        id = id,
        role = runCatching { MessageRole.valueOf(role) }.getOrDefault(MessageRole.USER),
        content = content,
        timestampMillis = timestampMillis,
        modelId = modelId,
        status = runCatching { MessageStatus.valueOf(status) }.getOrDefault(MessageStatus.SENT)
    )
}

// --- Persistent Local Notes ---

@JsonClass(generateAdapter = true)
data class LocalNote(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val content: String,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
data class NotesEnvelope(
    val notes: List<LocalNote> = emptyList()
)

class LocalNotesStore(
    context: Context,
    moshi: Moshi
) {
    private val file = File(context.applicationContext.filesDir, AppConstants.NOTES_FILE)
    private val adapter = moshi.adapter(NotesEnvelope::class.java)

    private val _notes = MutableStateFlow<List<LocalNote>>(emptyList())
    val notes: StateFlow<List<LocalNote>> = _notes.asStateFlow()

    init {
        val loaded = runCatching {
            if (file.exists()) adapter.fromJson(file.readText())?.notes else null
        }.getOrNull()
        _notes.value = loaded.orEmpty().sortedByDescending { it.updatedAtMillis }
    }

    fun saveNote(title: String, content: String, existingId: String? = null) {
        val cleanTitle = title.trim().ifBlank { "Untitled Note" }
        val cleanContent = content.trim()
        if (cleanContent.isEmpty() && title.isBlank()) return

        val note = LocalNote(
            id = existingId ?: UUID.randomUUID().toString(),
            title = cleanTitle,
            content = cleanContent,
            updatedAtMillis = System.currentTimeMillis()
        )
        _notes.update { current ->
            (listOf(note) + current.filterNot { it.id == note.id })
                .sortedByDescending { it.updatedAtMillis }
        }
        persist()
    }

    fun deleteNote(noteId: String) {
        _notes.update { current -> current.filterNot { it.id == noteId } }
        persist()
    }

    fun clearAll() {
        _notes.value = emptyList()
        runCatching { if (file.exists()) file.delete() }
    }

    private fun persist() {
        runCatching { file.writeText(adapter.toJson(NotesEnvelope(_notes.value))) }
    }
}

// --- Persistent Local Reminders ---

@JsonClass(generateAdapter = true)
data class LocalReminder(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val scheduleHint: String = "",
    val isCompleted: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
data class RemindersEnvelope(
    val reminders: List<LocalReminder> = emptyList()
)

class LocalRemindersStore(
    context: Context,
    moshi: Moshi
) {
    private val file = File(context.applicationContext.filesDir, AppConstants.REMINDERS_FILE)
    private val adapter = moshi.adapter(RemindersEnvelope::class.java)

    private val _reminders = MutableStateFlow<List<LocalReminder>>(emptyList())
    val reminders: StateFlow<List<LocalReminder>> = _reminders.asStateFlow()

    init {
        val loaded = runCatching {
            if (file.exists()) adapter.fromJson(file.readText())?.reminders else null
        }.getOrNull()
        _reminders.value = loaded.orEmpty().sortedByDescending { it.createdAtMillis }
    }

    fun addReminder(title: String, scheduleHint: String = "") {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        val reminder = LocalReminder(
            title = cleanTitle,
            scheduleHint = scheduleHint.trim()
        )
        _reminders.update { current -> listOf(reminder) + current }
        persist()
    }

    fun toggleCompleted(reminderId: String) {
        _reminders.update { current ->
            current.map { item ->
                if (item.id == reminderId) item.copy(isCompleted = !item.isCompleted) else item
            }
        }
        persist()
    }

    fun deleteReminder(reminderId: String) {
        _reminders.update { current -> current.filterNot { it.id == reminderId } }
        persist()
    }

    fun clearAll() {
        _reminders.value = emptyList()
        runCatching { if (file.exists()) file.delete() }
    }

    private fun persist() {
        runCatching { file.writeText(adapter.toJson(RemindersEnvelope(_reminders.value))) }
    }
}
