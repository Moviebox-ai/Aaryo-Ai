package com.example.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.config.ApiConnectionStatus
import com.example.core.config.AppConfig
import com.example.core.config.UserSettings
import com.example.core.network.NetworkConnectivityMonitor
import com.example.data.local.AuthSessionState
import com.example.data.local.AuthSessionStore
import com.example.data.local.ChatHistoryDataSource
import com.example.data.local.ChatSessionRecord
import com.example.data.repository.MemoryRepository
import com.example.database.DailyUsageEntity
import com.example.database.NotificationEntryEntity
import com.example.database.UsageStatsRepository
import com.example.domain.repository.ApiKeyRepository
import com.example.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeDashboardUiState(
    val session: AuthSessionState = AuthSessionState(),
    val settings: UserSettings = UserSettings(),
    val connectionStatus: ApiConnectionStatus = ApiConnectionStatus.NOT_CONFIGURED,
    val hasApiKey: Boolean = false,
    val isOnline: Boolean = true,
    val recentSessions: List<ChatSessionRecord> = emptyList(),
    val todayUsage: DailyUsageEntity = DailyUsageEntity(dateKey = ""),
    val notifications: List<NotificationEntryEntity> = emptyList(),
    val unreadNotifications: Int = 0,
    val activeMemoryCount: Int = 0
) {
    val activeModelName: String
        get() = AppConfig.modelById(settings.selectedModelId).displayName
}

class HomeViewModel(
    private val authSessionStore: AuthSessionStore,
    private val settingsRepository: SettingsRepository,
    private val apiKeyRepository: ApiKeyRepository,
    private val chatHistoryDataSource: ChatHistoryDataSource,
    private val usageStatsRepository: UsageStatsRepository,
    private val connectivityMonitor: NetworkConnectivityMonitor,
    private val memoryRepository: MemoryRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeDashboardUiState())
    val uiState: StateFlow<HomeDashboardUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            authSessionStore.sessionState.collect { session ->
                _uiState.update { it.copy(session = session) }
            }
        }
        viewModelScope.launch {
            settingsRepository.userSettings.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch {
            apiKeyRepository.connectionStatus.collect { status ->
                _uiState.update { it.copy(connectionStatus = status) }
            }
        }
        viewModelScope.launch {
            apiKeyRepository.hasApiKey.collect { hasKey ->
                _uiState.update { it.copy(hasApiKey = hasKey) }
            }
        }
        viewModelScope.launch {
            connectivityMonitor.observeConnectivity().collect { online ->
                _uiState.update { it.copy(isOnline = online) }
            }
        }
        viewModelScope.launch {
            chatHistoryDataSource.sessions.collect { sessions ->
                _uiState.update { state ->
                    state.copy(recentSessions = sessions.filterNot { it.isArchived }.take(4))
                }
            }
        }
        viewModelScope.launch {
            usageStatsRepository.observeTodayUsage().collect { usage ->
                if (usage != null) {
                    _uiState.update { it.copy(todayUsage = usage) }
                }
            }
        }
        viewModelScope.launch {
            usageStatsRepository.observeNotifications().collect { list ->
                _uiState.update { it.copy(notifications = list) }
            }
        }
        viewModelScope.launch {
            usageStatsRepository.observeUnreadCount().collect { count ->
                _uiState.update { it.copy(unreadNotifications = count) }
            }
        }
        memoryRepository?.let { repo ->
            viewModelScope.launch {
                repo.observeMemories().collect { entries ->
                    _uiState.update { it.copy(activeMemoryCount = entries.count { mem -> mem.isEnabled }) }
                }
            }
        }
    }

    fun openConversation(sessionId: String) {
        chatHistoryDataSource.selectSession(sessionId)
    }

    fun startNewConversation() {
        chatHistoryDataSource.startNewSession()
    }

    fun markNotificationsRead() {
        viewModelScope.launch {
            usageStatsRepository.markAllNotificationsRead()
        }
    }

    fun logout(onLoggedOut: () -> Unit) {
        viewModelScope.launch {
            authSessionStore.logout()
            onLoggedOut()
        }
    }

    companion object {
        fun provideFactory(
            authSessionStore: AuthSessionStore,
            settingsRepository: SettingsRepository,
            apiKeyRepository: ApiKeyRepository,
            chatHistoryDataSource: ChatHistoryDataSource,
            usageStatsRepository: UsageStatsRepository,
            connectivityMonitor: NetworkConnectivityMonitor,
            memoryRepository: MemoryRepository? = null
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return HomeViewModel(
                    authSessionStore = authSessionStore,
                    settingsRepository = settingsRepository,
                    apiKeyRepository = apiKeyRepository,
                    chatHistoryDataSource = chatHistoryDataSource,
                    usageStatsRepository = usageStatsRepository,
                    connectivityMonitor = connectivityMonitor,
                    memoryRepository = memoryRepository
                ) as T
            }
        }
    }
}
