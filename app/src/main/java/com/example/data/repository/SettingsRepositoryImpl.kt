package com.example.data.repository

import com.example.core.config.AiPersonalityMode
import com.example.core.config.AppThemeMode
import com.example.core.config.AssistantLanguage
import com.example.core.config.HudAccentPreset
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

    override suspend fun setAccentPreset(preset: HudAccentPreset) {
        dataStore.updateAccentPreset(preset)
    }

    override suspend fun setSelectedModel(modelId: String) {
        dataStore.updateSelectedModel(modelId)
    }

    override suspend fun setCustomProxyBaseUrl(url: String) {
        dataStore.updateCustomProxyBaseUrl(url)
    }

    override suspend fun setLanguage(language: AssistantLanguage) {
        dataStore.updateLanguage(language)
    }

    override suspend fun setSpeechSpeed(speed: Float) {
        dataStore.updateSpeechSpeed(speed)
    }

    override suspend fun setAutoSpeakReplies(enabled: Boolean) {
        dataStore.updateAutoSpeakReplies(enabled)
    }

    override suspend fun setBackgroundWakeWordEnabled(enabled: Boolean) {
        dataStore.updateBackgroundWakeWordEnabled(enabled)
    }

    override suspend fun setHandsFreeWakeWordEnabled(enabled: Boolean) {
        dataStore.updateHandsFreeWakeWordEnabled(enabled)
    }

    override suspend fun setSoundEffectsEnabled(enabled: Boolean) {
        dataStore.updateSoundEffectsEnabled(enabled)
    }

    override suspend fun setPersonalityMode(mode: AiPersonalityMode) {
        dataStore.updatePersonalityMode(mode)
    }

    override suspend fun setGenerationConfig(temperature: Float, maxOutputTokens: Int) {
        dataStore.updateGenerationConfig(temperature, maxOutputTokens)
    }

    override suspend fun setCustomSystemInstruction(instruction: String) {
        dataStore.updateCustomSystemInstruction(instruction)
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.setOnboardingCompleted(completed)
    }
}
