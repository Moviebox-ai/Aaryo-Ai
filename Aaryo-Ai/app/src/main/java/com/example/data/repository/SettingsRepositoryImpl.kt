package com.example.data.repository

import com.example.core.config.AppThemeMode
import com.example.core.config.UserSettings
import com.example.data.local.AppSettingsDataStore
import com.example.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow

class SettingsRepositoryImpl(
    private val dataStore: AppSettingsDataStore
) : SettingsRepository {

    override val userSettings: Flow<UserSettings> = dataStore.userSettings

    override suspend fun setThemeMode(mode: AppThemeMode) {
        dataStore.updateThemeMode(mode)
    }

    override suspend fun setSelectedModel(modelId: String) {
        dataStore.updateSelectedModel(modelId)
    }

    override suspend fun setCustomProxyBaseUrl(url: String) {
        dataStore.updateCustomProxyBaseUrl(url)
    }
}
