package com.example.presentation.apikey

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.config.ApiConnectionStatus
import com.example.core.constants.AppConstants
import com.example.core.error.AppError
import com.example.domain.model.GeminiResult
import com.example.domain.repository.ApiKeyRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.usecase.ApiKeyFormatCheck
import com.example.domain.usecase.ValidateApiKeyUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ApiKeyFeedbackType {
    SAVED,
    DELETED,
    VALIDATED,
    FORMAT_EMPTY,
    FORMAT_INVALID,
    VALIDATION_ERROR
}

data class ApiKeySettingsUiState(
    val apiKeyInput: String = "",
    val isKeyVisible: Boolean = false,
    val hasStoredKey: Boolean = false,
    val maskedStoredKey: String? = null,
    val connectionStatus: ApiConnectionStatus = ApiConnectionStatus.NOT_CONFIGURED,
    val selectedModelId: String = AppConstants.DEFAULT_MODEL_ID,
    val isBusy: Boolean = false,
    val feedbackType: ApiKeyFeedbackType? = null,
    val validationError: AppError? = null,
    val verifiedModelName: String? = null
)

class ApiKeySettingsViewModel(
    private val apiKeyRepository: ApiKeyRepository,
    private val settingsRepository: SettingsRepository,
    private val validateApiKeyUseCase: ValidateApiKeyUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(ApiKeySettingsUiState())
    val uiState: StateFlow<ApiKeySettingsUiState> = _uiState.asStateFlow()

    init {
        observeState()
        refreshStoredKeyMask()
    }

    private fun observeState() {
        viewModelScope.launch {
            apiKeyRepository.connectionStatus.collect { status ->
                _uiState.update { it.copy(connectionStatus = status) }
            }
        }
        viewModelScope.launch {
            apiKeyRepository.hasApiKey.collect { hasKey ->
                _uiState.update { it.copy(hasStoredKey = hasKey) }
            }
        }
        viewModelScope.launch {
            settingsRepository.userSettings.collect { settings ->
                _uiState.update { it.copy(selectedModelId = settings.selectedModelId) }
            }
        }
    }

    private fun refreshStoredKeyMask() {
        viewModelScope.launch {
            val masked = apiKeyRepository.getMaskedApiKey()
            _uiState.update {
                it.copy(
                    maskedStoredKey = masked,
                    hasStoredKey = masked != null
                )
            }
        }
    }

    fun onApiKeyInputChanged(value: String) {
        _uiState.update {
            it.copy(
                apiKeyInput = value,
                feedbackType = if (it.feedbackType == ApiKeyFeedbackType.FORMAT_EMPTY ||
                    it.feedbackType == ApiKeyFeedbackType.FORMAT_INVALID
                ) null else it.feedbackType
            )
        }
    }

    fun toggleKeyVisibility() {
        _uiState.update { it.copy(isKeyVisible = !it.isKeyVisible) }
    }

    fun saveApiKey() {
        val rawInput = _uiState.value.apiKeyInput
        when (validateApiKeyUseCase.checkFormat(rawInput)) {
            ApiKeyFormatCheck.EMPTY -> {
                _uiState.update {
                    it.copy(feedbackType = ApiKeyFeedbackType.FORMAT_EMPTY, validationError = null)
                }
                return
            }
            ApiKeyFormatCheck.INVALID_FORMAT -> {
                _uiState.update {
                    it.copy(feedbackType = ApiKeyFeedbackType.FORMAT_INVALID, validationError = null)
                }
                return
            }
            ApiKeyFormatCheck.VALID -> Unit
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, validationError = null, feedbackType = null) }
            apiKeyRepository.saveApiKey(rawInput.trim())
            val masked = apiKeyRepository.getMaskedApiKey()
            _uiState.update {
                it.copy(
                    apiKeyInput = "",
                    isKeyVisible = false,
                    maskedStoredKey = masked,
                    hasStoredKey = masked != null,
                    isBusy = false,
                    feedbackType = ApiKeyFeedbackType.SAVED,
                    verifiedModelName = null
                )
            }
        }
    }

    fun testConnection() {
        if (_uiState.value.isBusy) return
        val pendingInput = _uiState.value.apiKeyInput.trim()

        if (pendingInput.isNotEmpty()) {
            if (validateApiKeyUseCase.checkFormat(pendingInput) == ApiKeyFormatCheck.INVALID_FORMAT) {
                _uiState.update {
                    it.copy(feedbackType = ApiKeyFeedbackType.FORMAT_INVALID, validationError = null)
                }
                return
            }
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    feedbackType = null,
                    validationError = null,
                    verifiedModelName = null
                )
            }
            val modelId = _uiState.value.selectedModelId
            val result = validateApiKeyUseCase.verifyWithGemini(
                candidateKey = pendingInput.takeIf { it.isNotEmpty() },
                modelId = modelId
            )

            when (result) {
                is GeminiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            feedbackType = ApiKeyFeedbackType.VALIDATED,
                            verifiedModelName = result.data,
                            validationError = null
                        )
                    }
                }
                is GeminiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            feedbackType = ApiKeyFeedbackType.VALIDATION_ERROR,
                            validationError = result.error
                        )
                    }
                }
            }
        }
    }

    fun deleteApiKey() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            apiKeyRepository.deleteApiKey()
            _uiState.update {
                it.copy(
                    apiKeyInput = "",
                    isKeyVisible = false,
                    maskedStoredKey = null,
                    hasStoredKey = false,
                    isBusy = false,
                    feedbackType = ApiKeyFeedbackType.DELETED,
                    validationError = null,
                    verifiedModelName = null
                )
            }
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(feedbackType = null, validationError = null) }
    }

    companion object {
        fun provideFactory(
            apiKeyRepository: ApiKeyRepository,
            settingsRepository: SettingsRepository,
            validateApiKeyUseCase: ValidateApiKeyUseCase
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ApiKeySettingsViewModel(
                    apiKeyRepository = apiKeyRepository,
                    settingsRepository = settingsRepository,
                    validateApiKeyUseCase = validateApiKeyUseCase
                ) as T
            }
        }
    }
}
