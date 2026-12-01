package com.example.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.config.AiPersonalityMode
import com.example.core.config.ApiConnectionStatus
import com.example.core.config.AppConfig
import com.example.core.config.AppThemeMode
import com.example.core.config.AssistantLanguage
import com.example.core.config.GeminiModelOption
import com.example.core.config.HudAccentPreset
import com.example.core.config.UserSettings
import com.example.domain.repository.ApiKeyRepository
import com.example.domain.repository.GeminiRepository
import com.example.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AppSettingsUiState(
    val userSettings: UserSettings = UserSettings(),
    val availableModels: List<GeminiModelOption> = AppConfig.supportedModels,
    val isRefreshingModels: Boolean = false,
    val connectionStatus: ApiConnectionStatus = ApiConnectionStatus.NOT_CONFIGURED,
    val messageCount: Int = 0
)

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val apiKeyRepository: ApiKeyRepository,
    private val geminiRepository: GeminiRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AppSettingsUiState())
    val uiState: StateFlow<AppSettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.userSettings.collect { settings ->
                _uiState.update { it.copy(userSettings = settings) }
            }
        }
        viewModelScope.launch {
            geminiRepository.availableModels.collect { models ->
                _uiState.update { it.copy(availableModels = models) }
            }
        }
        viewModelScope.launch {
            apiKeyRepository.connectionStatus.collect { status ->
                _uiState.update { it.copy(connectionStatus = status) }
            }
        }
        viewModelScope.launch {
            geminiRepository.messages.collect { messages ->
                _uiState.update { it.copy(messageCount = messages.size) }
            }
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            settingsRepository.setThemeMode(mode)
        }
    }

    fun setAccentPreset(preset: HudAccentPreset) {
        viewModelScope.launch {
            settingsRepository.setAccentPreset(preset)
        }
    }

    fun setSelectedModel(modelId: String) {
        viewModelScope.launch {
            settingsRepository.setSelectedModel(modelId)
        }
    }

    fun setLanguage(language: AssistantLanguage) {
        viewModelScope.launch {
            settingsRepository.setLanguage(language)
        }
    }

    fun setPersonalityMode(mode: AiPersonalityMode) {
        viewModelScope.launch {
            settingsRepository.setPersonalityMode(mode)
        }
    }

    fun setGenerationConfig(temperature: Float, maxOutputTokens: Int) {
        viewModelScope.launch {
            settingsRepository.setGenerationConfig(temperature, maxOutputTokens)
        }
    }

    fun setSoundEffectsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setSoundEffectsEnabled(enabled)
        }
    }

    fun setHandsFreeWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setHandsFreeWakeWordEnabled(enabled)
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

    fun updateCustomProxyUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isNotEmpty() && !isValidHttpsUrl(trimmed)) {
            return false
        }
        viewModelScope.launch {
            settingsRepository.setCustomProxyBaseUrl(trimmed)
        }
        return true
    }

    fun clearChat() {
        geminiRepository.clearSession()
    }

    private fun isValidHttpsUrl(url: String): Boolean {
        return url.startsWith("https://", ignoreCase = true) &&
            url.length > "https://".length + 3 &&
            !url.any { it.isWhitespace() }
    }

    companion object {
        fun provideFactory(
            settingsRepository: SettingsRepository,
            apiKeyRepository: ApiKeyRepository,
            geminiRepository: GeminiRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SettingsViewModel(
                    settingsRepository = settingsRepository,
                    apiKeyRepository = apiKeyRepository,
                    geminiRepository = geminiRepository
                ) as T
            }
        }
    }
}
