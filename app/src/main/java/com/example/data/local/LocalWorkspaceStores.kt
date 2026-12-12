package com.example.data.local

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import java.io.IOException
import com.example.core.constants.AppConstants
import com.example.core.future.MessageAttachment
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
data class PersistedAttachmentDto(
    val kind: String,
    val uriString: String,
    val mimeType: String,
    val displayName: String? = null,
    val textPreview: String? = null
)

@JsonClass(generateAdapter = true)
data class PersistedMessageDto(
    val id: String,
    val role: String,
    val content: String,
    val timestampMillis: Long,
    val modelId: String? = null,
    val status: String = MessageStatus.SENT.name,
    val attachments: List<PersistedAttachmentDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ChatSessionRecord(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New Session",
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val messages: List<PersistedMessageDto> = emptyList(),
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val hasCustomTitle: Boolean = false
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
    fun togglePinSession(sessionId: String)
    fun toggleArchiveSession(sessionId: String)
    fun renameSession(sessionId: String, newTitle: String)
    fun prepareRegenerateForAiMessage(aiMessageId: String): ChatMessage?
    fun editUserMessageAndTruncate(userMessageId: String, newContent: String): ChatMessage?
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
    private val atomicStorageFile = AtomicFile(storageFile)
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

    private fun sortSessions(list: List<ChatSessionRecord>): List<ChatSessionRecord> =
        list.sortedWith(
            compareByDescending<ChatSessionRecord> { it.isPinned && !it.isArchived }
                .thenByDescending { it.updatedAtMillis }
        )

    private fun loadFromDisk() {
        val loaded = runCatching {
            runCatching { atomicStorageFile.openRead().bufferedReader(Charsets.UTF_8).use { adapter.fromJson(it.readText()) } }.getOrNull()
        }.getOrNull()

        if (loaded != null && loaded.sessions.isNotEmpty()) {
            val sorted = sortSessions(loaded.sessions)
            _sessions.value = sorted
            val active = sorted.firstOrNull { it.id == loaded.activeSessionId && !it.isArchived }
                ?: sorted.firstOrNull { !it.isArchived }
            if (active != null) {
                _activeSessionId.value = active.id
                _messages.value = active.messages.map { it.toDomain() }
            } else {
                _activeSessionId.value = UUID.randomUUID().toString()
                _messages.value = emptyList()
            }
        } else {
            _activeSessionId.value = UUID.randomUUID().toString()
            _sessions.value = emptyList()
            _messages.value = emptyList()
        }
    }

    private fun persistToDisk() {
        val envelope = ChatArchiveEnvelope(
            activeSessionId = _activeSessionId.value,
            sessions = _sessions.value
        )
        val output = try {
            atomicStorageFile.startWrite()
        } catch (error: IOException) {
            Log.e(TAG, "Unable to start atomic chat-history write; previous data was preserved.", error)
            return
        }
        try {
            output.write(adapter.toJson(envelope).toByteArray(Charsets.UTF_8))
            output.fd.sync()
            atomicStorageFile.finishWrite(output)
        } catch (error: Exception) {
            atomicStorageFile.failWrite(output)
            Log.e(TAG, "Atomic chat-history write failed; previous data was restored.", error)
        }
    }

    private fun syncActiveSession(updatedMessages: List<ChatMessage>) {
        _messages.value = updatedMessages
        val sessionId = _activeSessionId.value
        val existing = _sessions.value.firstOrNull { it.id == sessionId }
        if (updatedMessages.isEmpty()) {
            _sessions.update { list -> list.filterNot { it.id == sessionId } }
        } else {
            val derivedTitle = updatedMessages.firstOrNull { it.role == MessageRole.USER }?.content
                ?.trim()
                ?.replace("\n", " ")
                ?.take(46)
                ?: "Aaryo Session"
            val finalTitle = if (existing?.hasCustomTitle == true && existing.title.isNotBlank()) {
                existing.title
            } else {
                derivedTitle
            }
            val record = ChatSessionRecord(
                id = sessionId,
                title = finalTitle,
                updatedAtMillis = System.currentTimeMillis(),
                messages = updatedMessages.map { it.toDto() },
                isPinned = existing?.isPinned ?: false,
                isArchived = false,
                hasCustomTitle = existing?.hasCustomTitle ?: false
            )
            _sessions.update { list ->
                sortSessions((listOf(record) + list.filterNot { it.id == sessionId })).take(50)
            }
        }
        persistToDisk()
    }

    @Synchronized
    override fun appendMessage(message: ChatMessage) {
        syncActiveSession(_messages.value + message)
    }

    @Synchronized
    override fun updateMessageStatus(messageId: String, status: MessageStatus) {
        val updated = _messages.value.map { msg ->
            if (msg.id == messageId) msg.copy(status = status) else msg
        }
        syncActiveSession(updated)
    }

    @Synchronized
    override fun removeMessage(messageId: String) {
        syncActiveSession(_messages.value.filterNot { it.id == messageId })
    }

    @Synchronized
    override fun clearMessages() {
        syncActiveSession(emptyList())
    }

    @Synchronized
    override fun startNewSession(): String {
        val newId = UUID.randomUUID().toString()
        _activeSessionId.value = newId
        _messages.value = emptyList()
        persistToDisk()
        return newId
    }

    @Synchronized
    override fun selectSession(sessionId: String) {
        val target = _sessions.value.firstOrNull { it.id == sessionId } ?: return
        _activeSessionId.value = target.id
        _messages.value = target.messages.map { it.toDomain() }
        persistToDisk()
    }

    @Synchronized
    override fun deleteSession(sessionId: String) {
        _sessions.update { list -> list.filterNot { it.id == sessionId } }
        if (_activeSessionId.value == sessionId) {
            val next = _sessions.value.firstOrNull { !it.isArchived }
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

    @Synchronized
    override fun togglePinSession(sessionId: String) {
        _sessions.update { list ->
            sortSessions(
                list.map { record ->
                    if (record.id == sessionId) record.copy(isPinned = !record.isPinned) else record
                }
            )
        }
        persistToDisk()
    }

    @Synchronized
    override fun toggleArchiveSession(sessionId: String) {
        var nowArchived = false
        _sessions.update { list ->
            sortSessions(
                list.map { record ->
                    if (record.id == sessionId) {
                        nowArchived = !record.isArchived
                        record.copy(
                            isArchived = nowArchived,
                            isPinned = if (nowArchived) false else record.isPinned
                        )
                    } else {
                        record
                    }
                }
            )
        }
        if (_activeSessionId.value == sessionId && nowArchived) {
            _activeSessionId.value = UUID.randomUUID().toString()
            _messages.value = emptyList()
        }
        persistToDisk()
    }

    @Synchronized
    override fun renameSession(sessionId: String, newTitle: String) {
        val cleanTitle = newTitle.trim().take(60)
        if (cleanTitle.isEmpty()) return
        _sessions.update { list ->
            list.map { record ->
                if (record.id == sessionId) {
                    record.copy(title = cleanTitle, hasCustomTitle = true)
                } else {
                    record
                }
            }
        }
        persistToDisk()
    }

    @Synchronized
    override fun prepareRegenerateForAiMessage(aiMessageId: String): ChatMessage? {
        val current = _messages.value
        val aiIndex = current.indexOfFirst { it.id == aiMessageId }
        if (aiIndex <= 0) return null
        val precedingUserIndex = (aiIndex - 1 downTo 0).firstOrNull {
            current[it].role == MessageRole.USER
        } ?: return null

        val userMessage = current[precedingUserIndex].copy(status = MessageStatus.SENT)
        val trimmedList = current.subList(0, precedingUserIndex) + userMessage
        syncActiveSession(trimmedList)
        return userMessage
    }

    @Synchronized
    override fun editUserMessageAndTruncate(userMessageId: String, newContent: String): ChatMessage? {
        val clean = newContent.trim()
        if (clean.isEmpty()) return null
        val current = _messages.value
        val idx = current.indexOfFirst { it.id == userMessageId && it.role == MessageRole.USER }
        if (idx < 0) return null

        val updatedUserMessage = current[idx].copy(
            content = clean,
            status = MessageStatus.SENT,
            timestampMillis = System.currentTimeMillis()
        )
        val trimmedList = current.subList(0, idx) + updatedUserMessage
        syncActiveSession(trimmedList)
        return updatedUserMessage
    }

    @Synchronized
    override fun clearAllHistory() {
        _sessions.value = emptyList()
        _messages.value = emptyList()
        _activeSessionId.value = UUID.randomUUID().toString()
        runCatching { atomicStorageFile.delete() }.onFailure { Log.e(TAG, "Unable to delete chat history.", it) }
    }

    private fun ChatMessage.toDto() = PersistedMessageDto(
        id = id,
        role = role.name,
        content = content,
        timestampMillis = timestampMillis,
        modelId = modelId,
        status = status.name,
        attachments = attachments.mapNotNull { it.toPersistedDto() }
    )

    private fun MessageAttachment.toPersistedDto(): PersistedAttachmentDto? = when (this) {
        is MessageAttachment.Image -> PersistedAttachmentDto(
            kind = "IMAGE",
            uriString = uriString,
            mimeType = mimeType
        )
        is MessageAttachment.FileDocument -> PersistedAttachmentDto(
            kind = "FILE",
            uriString = uriString,
            mimeType = mimeType,
            displayName = displayName,
            textPreview = textPreview?.take(2000)
        )
        is MessageAttachment.AudioClip -> null
    }

    private companion object { const val TAG = "LocalChatHistoryStore" }

    private fun PersistedMessageDto.toDomain() = ChatMessage(
        id = id,
        role = runCatching { MessageRole.valueOf(role) }.getOrDefault(MessageRole.USER),
        content = content,
        timestampMillis = timestampMillis,
        modelId = modelId,
        status = runCatching { MessageStatus.valueOf(status) }.getOrDefault(MessageStatus.SENT),
        attachments = attachments.mapNotNull { it.toDomain() }
    )

    private fun PersistedAttachmentDto.toDomain(): MessageAttachment? = when (kind) {
        "IMAGE" -> MessageAttachment.Image(uriString = uriString, mimeType = mimeType)
        "FILE" -> MessageAttachment.FileDocument(
            uriString = uriString,
            displayName = displayName ?: "document.txt",
            mimeType = mimeType,
            textPreview = textPreview
        )
        else -> null
    }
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
    private val atomicFile = AtomicFile(file)
    private val adapter = moshi.adapter(NotesEnvelope::class.java)

    private val _notes = MutableStateFlow<List<LocalNote>>(emptyList())
    val notes: StateFlow<List<LocalNote>> = _notes.asStateFlow()

    init {
        val loaded = runCatching {
            runCatching { atomicFile.openRead().bufferedReader(Charsets.UTF_8).use { adapter.fromJson(it.readText())?.notes } }.getOrNull()
        }.getOrNull()
        _notes.value = loaded.orEmpty().sortedByDescending { it.updatedAtMillis }
    }

    @Synchronized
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

    @Synchronized
    fun deleteNote(noteId: String) {
        _notes.update { current -> current.filterNot { it.id == noteId } }
        persist()
    }

    @Synchronized
    fun clearAll() {
        _notes.value = emptyList()
        runCatching { atomicFile.delete() }.onFailure { Log.e(TAG, "Unable to delete local data.", it) }
    }

    private fun persist() {
        val output = try {
            atomicFile.startWrite()
        } catch (error: IOException) {
            Log.e(TAG, "Unable to start atomic local-data write; previous data was preserved.", error)
            return
        }
        try {
            output.write(adapter.toJson(NotesEnvelope(_notes.value)).toByteArray(Charsets.UTF_8))
            output.fd.sync()
            atomicFile.finishWrite(output)
        } catch (error: Exception) {
            atomicFile.failWrite(output)
            Log.e(TAG, "Atomic local-data write failed; previous data was restored.", error)
        }
    }

    private companion object { const val TAG = "LocalNotesStore" }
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
    private val atomicFile = AtomicFile(file)
    private val adapter = moshi.adapter(RemindersEnvelope::class.java)

    private val _reminders = MutableStateFlow<List<LocalReminder>>(emptyList())
    val reminders: StateFlow<List<LocalReminder>> = _reminders.asStateFlow()

    init {
        val loaded = runCatching {
            runCatching { atomicFile.openRead().bufferedReader(Charsets.UTF_8).use { adapter.fromJson(it.readText())?.reminders } }.getOrNull()
        }.getOrNull()
        _reminders.value = loaded.orEmpty().sortedByDescending { it.createdAtMillis }
    }

    @Synchronized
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

    @Synchronized
    fun toggleCompleted(reminderId: String) {
        _reminders.update { current ->
            current.map { item ->
                if (item.id == reminderId) item.copy(isCompleted = !item.isCompleted) else item
            }
        }
        persist()
    }

    @Synchronized
    fun deleteReminder(reminderId: String) {
        _reminders.update { current -> current.filterNot { it.id == reminderId } }
        persist()
    }

    @Synchronized
    fun clearAll() {
        _reminders.value = emptyList()
        runCatching { atomicFile.delete() }.onFailure { Log.e(TAG, "Unable to delete local data.", it) }
    }

    private fun persist() {
        val output = try {
            atomicFile.startWrite()
        } catch (error: IOException) {
            Log.e(TAG, "Unable to start atomic local-data write; previous data was preserved.", error)
            return
        }
        try {
            output.write(adapter.toJson(RemindersEnvelope(_reminders.value)).toByteArray(Charsets.UTF_8))
            output.fd.sync()
            atomicFile.finishWrite(output)
        } catch (error: Exception) {
            atomicFile.failWrite(output)
            Log.e(TAG, "Atomic local-data write failed; previous data was restored.", error)
        }
    }

    private companion object { const val TAG = "LocalRemindersStore" }
}
