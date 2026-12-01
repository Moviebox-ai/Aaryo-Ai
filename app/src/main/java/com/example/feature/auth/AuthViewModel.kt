package com.example.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.config.AiPersonalityMode
import com.example.core.config.AssistantLanguage
import com.example.core.config.UserSettings
import com.example.data.local.AuthResult
import com.example.data.local.AuthSessionState
import com.example.data.local.AuthSessionStore
import com.example.database.UsageStatsRepository
import com.example.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val isReady: Boolean = false,
    val session: AuthSessionState = AuthSessionState(),
    val settings: UserSettings = UserSettings(),
    val isBusy: Boolean = false,
    val errorMessage: String? = null
)

class AuthViewModel(
    private val authSessionStore: AuthSessionStore,
    private val settingsRepository: SettingsRepository,
    private val usageStatsRepository: UsageStatsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                authSessionStore.sessionState,
                settingsRepository.userSettings
            ) { session, settings ->
                session to settings
            }.collect { (session, settings) ->
                _uiState.update {
                    it.copy(
                        isReady = true,
                        session = session,
                        settings = settings
                    )
                }
            }
        }
    }

    fun completeOnboarding(onDone: () -> Unit) {
        viewModelScope.launch {
            settingsRepository.setOnboardingCompleted(true)
            onDone()
        }
    }

    fun login(email: String, password: String, onSuccess: () -> Unit) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            when (val result = authSessionStore.login(email, password)) {
                is AuthResult.Success -> {
                    settingsRepository.setOnboardingCompleted(true)
                    usageStatsRepository.addNotification(
                        title = "Welcome back, ${result.profile.callSign}",
                        body = "Aaryo AI session initialized securely.",
                        category = "AUTH"
                    )
                    _uiState.update { it.copy(isBusy = false) }
                    onSuccess()
                }
                is AuthResult.Error -> {
                    _uiState.update { it.copy(isBusy = false, errorMessage = result.message) }
                }
            }
        }
    }

    fun signUp(name: String, email: String, password: String, onSuccess: () -> Unit) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            when (val result = authSessionStore.signUp(name, email, password)) {
                is AuthResult.Success -> {
                    settingsRepository.setOnboardingCompleted(true)
                    usageStatsRepository.addNotification(
                        title = "Operator Profile Created",
                        body = "Local account encrypted for ${result.profile.displayName}. Configure your Gemini API key to activate intelligence.",
                        category = "AUTH"
                    )
                    _uiState.update { it.copy(isBusy = false) }
                    onSuccess()
                }
                is AuthResult.Error -> {
                    _uiState.update { it.copy(isBusy = false, errorMessage = result.message) }
                }
            }
        }
    }

    fun continueAsGuest(onSuccess: () -> Unit) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            authSessionStore.enterGuestMode()
            settingsRepository.setOnboardingCompleted(true)
            usageStatsRepository.addNotification(
                title = "Guest Session Active",
                body = "Operating in local Guest Mode. You can create a profile anytime in Settings.",
                category = "AUTH"
            )
            _uiState.update { it.copy(isBusy = false) }
            onSuccess()
        }
    }

    fun saveProfileSetup(
        displayName: String,
        callSign: String,
        roleTitle: String,
        language: AssistantLanguage,
        personality: AiPersonalityMode,
        onComplete: () -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            authSessionStore.updateProfile(displayName, callSign, roleTitle)
            settingsRepository.setLanguage(language)
            settingsRepository.setPersonalityMode(personality)
            _uiState.update { it.copy(isBusy = false) }
            onComplete()
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    companion object {
        fun provideFactory(
            authSessionStore: AuthSessionStore,
            settingsRepository: SettingsRepository,
            usageStatsRepository: UsageStatsRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return AuthViewModel(
                    authSessionStore = authSessionStore,
                    settingsRepository = settingsRepository,
                    usageStatsRepository = usageStatsRepository
                ) as T
            }
        }
    }
}
