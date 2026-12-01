package com.example.domain.repository

import com.example.core.config.AppThemeMode
import com.example.core.config.UserSettings
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val userSettings: Flow<UserSettings>

    suspend fun setThemeMode(mode: AppThemeMode)
    suspend fun setSelectedModel(modelId: String)
    suspend fun setCustomProxyBaseUrl(url: String)
}
