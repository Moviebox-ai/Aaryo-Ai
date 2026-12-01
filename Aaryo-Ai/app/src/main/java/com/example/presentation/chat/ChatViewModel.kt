package com.example.presentation.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.error.AppError
import com.example.core.network.NetworkConnectivityMonitor
import com.example.domain.model.GeminiResult
import com.example.domain.repository.ApiKeyRepository
import com.example.domain.repository.GeminiRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.usecase.SendMessageUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ChatViewModel(
    private val sendMessageUseCase: SendMessageUseCase,
    private val geminiRepository: GeminiRepository,
    private val apiKeyRepository: ApiKeyRepository,
    private val settingsRepository: SettingsRepository,
    private val connectivityMonitor: NetworkConnectivityMonitor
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
    }

    fun onInputChanged(newText: String) {
        _uiState.update { it.copy(inputText = newText) }
    }

    fun sendSuggestion(prompt: String) {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(inputText = prompt) }
        sendMessage()
    }

    fun sendMessage() {
        val snapshot = _uiState.value
        val trimmed = snapshot.inputText.trim()
        if (trimmed.isEmpty() || snapshot.isLoading) return

        _uiState.update {
            it.copy(
                inputText = "",
                isLoading = true,
                activeError = null,
                lastFailedMessageId = null,
                lastFailedMessageText = null
            )
        }

        launchGeneration(
            prompt = trimmed,
            modelId = snapshot.selectedModelId,
            retryMessageId = null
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

    private fun launchGeneration(
        prompt: String,
        modelId: String,
        retryMessageId: String?
    ) {
        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            try {
                val result = sendMessageUseCase(
                    rawInput = prompt,
                    modelId = modelId,
                    retryMessageId = retryMessageId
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
            connectivityMonitor: NetworkConnectivityMonitor
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ChatViewModel(
                    sendMessageUseCase = sendMessageUseCase,
                    geminiRepository = geminiRepository,
                    apiKeyRepository = apiKeyRepository,
                    settingsRepository = settingsRepository,
                    connectivityMonitor = connectivityMonitor
                ) as T
            }
        }
    }
}
