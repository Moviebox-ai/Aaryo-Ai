package com.example.presentation.chat

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.error.AppError
import com.example.core.network.NetworkConnectivityMonitor
import com.example.data.local.AttachmentContentResolver
import com.example.data.local.ChatHistoryDataSource
import com.example.data.repository.MemoryRepository
import com.example.domain.model.ChatMessage
import com.example.domain.model.GeminiResult
import com.example.domain.repository.ApiKeyRepository
import com.example.domain.repository.GeminiRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.usecase.SendMessageUseCase
import com.example.voice.TextToSpeechController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ChatViewModel(
    private val sendMessageUseCase: SendMessageUseCase,
    private val geminiRepository: GeminiRepository,
    private val apiKeyRepository: ApiKeyRepository,
    private val settingsRepository: SettingsRepository,
    private val connectivityMonitor: NetworkConnectivityMonitor,
    private val chatHistoryDataSource: ChatHistoryDataSource? = null,
    private val memoryRepository: MemoryRepository? = null,
    private val ttsController: TextToSpeechController? = null,
    private val attachmentResolver: AttachmentContentResolver? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var activeGenerationJob: Job? = null

    init {
        observeStateSources()
    }

    private fun observeStateSources() {
        viewModelScope.launch {
            geminiRepository.messages.collect { messages ->
                _uiState.update { it.copy(messages = messages) }
            }
        }
        chatHistoryDataSource?.let { store ->
            viewModelScope.launch {
                store.sessions.collect { sessions ->
                    _uiState.update { it.copy(sessions = sessions) }
                }
            }
            viewModelScope.launch {
                store.activeSessionId.collect { id ->
                    _uiState.update { it.copy(activeSessionId = id) }
                }
            }
        }
        viewModelScope.launch {
            geminiRepository.availableModels.collect { models ->
                _uiState.update { it.copy(availableModels = models) }
            }
        }
        viewModelScope.launch {
            settingsRepository.userSettings.collect { settings ->
                _uiState.update {
                    it.copy(
                        selectedModelId = settings.selectedModelId,
                        hasCustomProxy = settings.customProxyBaseUrl.isNotBlank()
                    )
                }
            }
        }
        viewModelScope.launch {
            apiKeyRepository.hasApiKey.collect { hasKey ->
                _uiState.update { it.copy(hasApiKey = hasKey) }
                if (hasKey) {
                    refreshAvailableModels()
                }
            }
        }
        viewModelScope.launch {
            apiKeyRepository.connectionStatus.collect { status ->
                _uiState.update { it.copy(connectionStatus = status) }
            }
        }
        viewModelScope.launch {
            connectivityMonitor.observeConnectivity().collect { online ->
                _uiState.update { it.copy(isOnline = online) }
            }
        }
        ttsController?.let { tts ->
            viewModelScope.launch {
                tts.isSpeaking.collect { speaking ->
                    if (!speaking) {
                        _uiState.update { it.copy(speakingMessageId = null) }
                    }
                }
            }
        }
    }

    fun onInputChanged(newText: String) {
        _uiState.update { it.copy(inputText = newText) }
    }

    fun sendSuggestion(prompt: String) {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(inputText = prompt) }
        sendMessage()
    }

    fun addImageAttachment(uri: Uri) {
        val resolver = attachmentResolver ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isResolvingAttachment = true) }
            val image = resolver.resolveImage(uri)
            _uiState.update { state ->
                if (image != null) {
                    state.copy(
                        pendingAttachments = (state.pendingAttachments + image).take(4),
                        isResolvingAttachment = false
                    )
                } else {
                    state.copy(isResolvingAttachment = false)
                }
            }
        }
    }

    fun addDocumentAttachment(uri: Uri) {
        val resolver = attachmentResolver ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isResolvingAttachment = true) }
            val doc = resolver.resolveDocument(uri)
            _uiState.update { state ->
                if (doc != null) {
                    state.copy(
                        pendingAttachments = (state.pendingAttachments + doc).take(4),
                        isResolvingAttachment = false
                    )
                } else {
                    state.copy(isResolvingAttachment = false)
                }
            }
        }
    }

    fun removePendingAttachment(index: Int) {
        _uiState.update { state ->
            if (index !in state.pendingAttachments.indices) {
                state
            } else {
                state.copy(
                    pendingAttachments = state.pendingAttachments.filterIndexed { i, _ -> i != index }
                )
            }
        }
    }

    fun sendMessage() {
        val snapshot = _uiState.value
        if (!snapshot.canSend) return
        val attachmentsToSend = snapshot.pendingAttachments
        val trimmed = snapshot.inputText.trim()

        _uiState.update {
            it.copy(
                inputText = "",
                pendingAttachments = emptyList(),
                isLoading = true,
                activeError = null,
                lastFailedMessageId = null,
                lastFailedMessageText = null
            )
        }

        launchGeneration(
            prompt = trimmed,
            modelId = snapshot.selectedModelId,
            retryMessageId = null,
            attachments = attachmentsToSend
        )
    }

    fun retryMessage(messageId: String, content: String) {
        if (_uiState.value.isLoading) return
        val modelId = _uiState.value.selectedModelId

        _uiState.update {
            it.copy(
                isLoading = true,
                activeError = null,
                lastFailedMessageId = null,
                lastFailedMessageText = null
            )
        }

        launchGeneration(
            prompt = content,
            modelId = modelId,
            retryMessageId = messageId
        )
    }

    fun regenerateResponse(aiMessageId: String) {
        if (_uiState.value.isLoading) return
        val store = chatHistoryDataSource ?: return
        val targetUserMessage = store.prepareRegenerateForAiMessage(aiMessageId) ?: return
        retryMessage(targetUserMessage.id, targetUserMessage.content)
    }

    fun editAndResendMessage(userMessageId: String, updatedContent: String) {
        if (_uiState.value.isLoading) return
        val store = chatHistoryDataSource ?: return
        val updatedUserMsg = store.editUserMessageAndTruncate(userMessageId, updatedContent) ?: return
        retryMessage(updatedUserMsg.id, updatedUserMsg.content)
    }

    fun retryLastFailed() {
        val state = _uiState.value
        val failedId = state.lastFailedMessageId ?: return
        val failedText = state.lastFailedMessageText ?: return
        retryMessage(failedId, failedText)
    }

    fun cancelGeneration() {
        val job = activeGenerationJob ?: return
        job.cancel()
        activeGenerationJob = null
        _uiState.update {
            it.copy(
                isLoading = false,
                activeError = AppError.UserCancelled
            )
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(activeError = null) }
    }

    fun toggleSearch() {
        _uiState.update {
            val next = !it.isSearchOpen
            it.copy(
                isSearchOpen = next,
                inChatSearchQuery = if (next) it.inChatSearchQuery else ""
            )
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(inChatSearchQuery = query) }
    }

    fun startNewSession() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        stopSpeaking()
        chatHistoryDataSource?.startNewSession() ?: geminiRepository.clearSession()
        _uiState.update {
            it.copy(
                isLoading = false,
                activeError = null,
                pendingAttachments = emptyList(),
                isSearchOpen = false,
                inChatSearchQuery = "",
                lastFailedMessageId = null,
                lastFailedMessageText = null
            )
        }
    }

    fun selectSession(sessionId: String) {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        stopSpeaking()
        chatHistoryDataSource?.selectSession(sessionId)
        _uiState.update {
            it.copy(
                isLoading = false,
                activeError = null,
                pendingAttachments = emptyList(),
                isSearchOpen = false,
                inChatSearchQuery = ""
            )
        }
    }

    fun togglePinSession(sessionId: String) {
        chatHistoryDataSource?.togglePinSession(sessionId)
    }

    fun toggleArchiveSession(sessionId: String) {
        chatHistoryDataSource?.toggleArchiveSession(sessionId)
    }

    fun renameSession(sessionId: String, newTitle: String) {
        chatHistoryDataSource?.renameSession(sessionId, newTitle)
    }

    fun deleteSession(sessionId: String) {
        chatHistoryDataSource?.deleteSession(sessionId)
    }

    fun saveMessageToMemory(message: ChatMessage) {
        val repo = memoryRepository ?: return
        viewModelScope.launch {
            val snippet = message.content.trim()
            if (snippet.isEmpty()) return@launch
            val title = snippet.lineSequence().firstOrNull()?.take(40)?.ifBlank { "Saved Insight" }
                ?: "Saved Insight"
            repo.saveMemory(
                category = "Preference",
                title = title,
                content = snippet.take(450)
            )
        }
    }

    fun toggleSpeakMessage(message: ChatMessage) {
        val tts = ttsController ?: return
        if (_uiState.value.speakingMessageId == message.id) {
            stopSpeaking()
            return
        }
        viewModelScope.launch {
            val settings = settingsRepository.userSettings.first()
            _uiState.update { it.copy(speakingMessageId = message.id) }
            tts.speak(
                rawText = message.content,
                language = settings.language,
                speechSpeed = settings.speechSpeed
            )
        }
    }

    fun stopSpeaking() {
        ttsController?.stop()
        _uiState.update { it.copy(speakingMessageId = null) }
    }

    fun selectModel(modelId: String) {
        viewModelScope.launch {
            settingsRepository.setSelectedModel(modelId)
        }
    }

    fun refreshAvailableModels() {
        if (_uiState.value.isRefreshingModels) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingModels = true) }
            geminiRepository.refreshAvailableModels()
            _uiState.update { it.copy(isRefreshingModels = false) }
        }
    }

    fun clearChat() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        stopSpeaking()
        geminiRepository.clearSession()
        _uiState.update {
            it.copy(
                isLoading = false,
                activeError = null,
                lastFailedMessageId = null,
                lastFailedMessageText = null
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        ttsController?.stop()
    }

    private fun launchGeneration(
        prompt: String,
        modelId: String,
        retryMessageId: String?,
        attachments: List<com.example.core.future.MessageAttachment> = emptyList()
    ) {
        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            try {
                val result = sendMessageUseCase(
                    rawInput = prompt,
                    modelId = modelId,
                    retryMessageId = retryMessageId,
                    attachments = attachments
                )
                when (result) {
                    is GeminiResult.Success -> {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                activeError = null,
                                lastFailedMessageId = null,
                                lastFailedMessageText = null
                            )
                        }
                    }
                    is GeminiResult.Failure -> {
                        val failedMsgId = retryMessageId ?: geminiRepository.messages.value
                            .lastOrNull { it.content == prompt }?.id
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                activeError = result.error,
                                lastFailedMessageId = failedMsgId,
                                lastFailedMessageText = prompt
                            )
                        }
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        activeError = AppError.UserCancelled
                    )
                }
            } finally {
                activeGenerationJob = null
            }
        }
    }

    companion object {
        fun provideFactory(
            sendMessageUseCase: SendMessageUseCase,
            geminiRepository: GeminiRepository,
            apiKeyRepository: ApiKeyRepository,
            settingsRepository: SettingsRepository,
            connectivityMonitor: NetworkConnectivityMonitor,
            chatHistoryDataSource: ChatHistoryDataSource? = null,
            memoryRepository: MemoryRepository? = null,
            ttsController: TextToSpeechController? = null,
            attachmentResolver: AttachmentContentResolver? = null
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ChatViewModel(
                    sendMessageUseCase = sendMessageUseCase,
                    geminiRepository = geminiRepository,
                    apiKeyRepository = apiKeyRepository,
                    settingsRepository = settingsRepository,
                    connectivityMonitor = connectivityMonitor,
                    chatHistoryDataSource = chatHistoryDataSource,
                    memoryRepository = memoryRepository,
                    ttsController = ttsController,
                    attachmentResolver = attachmentResolver
                ) as T
            }
        }
    }
}
