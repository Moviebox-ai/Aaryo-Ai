package com.example.domain.repository

import com.example.core.config.AiPersonalityMode
import com.example.core.config.AppThemeMode
import com.example.core.config.AssistantLanguage
import com.example.core.config.HudAccentPreset
import com.example.core.config.UserSettings
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val userSettings: Flow<UserSettings>

    suspend fun setThemeMode(mode: AppThemeMode)
    suspend fun setSelectedModel(modelId: String)
    suspend fun setCustomProxyBaseUrl(url: String)

    suspend fun setAccentPreset(preset: HudAccentPreset) {}
    suspend fun setLanguage(language: AssistantLanguage) {}
    suspend fun setSpeechSpeed(speed: Float) {}
    suspend fun setAutoSpeakReplies(enabled: Boolean) {}
    suspend fun setHandsFreeWakeWordEnabled(enabled: Boolean) {}
    suspend fun setBackgroundWakeWordEnabled(enabled: Boolean) {}
    suspend fun setSoundEffectsEnabled(enabled: Boolean) {}
    suspend fun setPersonalityMode(mode: AiPersonalityMode) {}
    suspend fun setGenerationConfig(temperature: Float, maxOutputTokens: Int) {}
    suspend fun setCustomSystemInstruction(instruction: String) {}
    suspend fun setOnboardingCompleted(completed: Boolean) {}
}
