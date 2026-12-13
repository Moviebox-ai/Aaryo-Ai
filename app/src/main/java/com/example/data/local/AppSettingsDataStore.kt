package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.config.AiPersonalityMode
import com.example.core.config.AppThemeMode
import com.example.core.config.AssistantLanguage
import com.example.core.config.HudAccentPreset
import com.example.core.config.UserSettings
import com.example.core.constants.AppConstants
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.appSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = AppConstants.DATASTORE_NAME
)

class AppSettingsDataStore(
    context: Context
) {
    private val dataStore = context.applicationContext.appSettingsDataStore

    val userSettings: Flow<UserSettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            UserSettings(
                themeMode = AppThemeMode.fromStorageKey(prefs[KEY_THEME_MODE]),
                accentPreset = HudAccentPreset.fromStorageKey(prefs[KEY_ACCENT_PRESET]),
                selectedModelId = prefs[KEY_SELECTED_MODEL] ?: AppConstants.DEFAULT_MODEL_ID,
                customProxyBaseUrl = prefs[KEY_CUSTOM_PROXY_URL].orEmpty(),
                language = AssistantLanguage.fromStorageKey(prefs[KEY_LANGUAGE]),
                speechSpeed = prefs[KEY_SPEECH_SPEED] ?: 1.0f,
                autoSpeakReplies = prefs[KEY_AUTO_SPEAK] ?: true,
                handsFreeWakeWordEnabled = prefs[KEY_HANDS_FREE_WAKE_WORD] ?: true,
                backgroundWakeWordEnabled = prefs[KEY_BACKGROUND_WAKE_WORD] ?: false,
                soundEffectsEnabled = prefs[KEY_SOUND_EFFECTS] ?: true,
                personalityMode = AiPersonalityMode.fromStorageKey(prefs[KEY_PERSONALITY]),
                temperature = prefs[KEY_TEMPERATURE] ?: 0.7f,
                maxOutputTokens = prefs[KEY_MAX_OUTPUT_TOKENS] ?: 2048,
                customSystemInstruction = prefs[KEY_CUSTOM_SYSTEM_INSTRUCTION].orEmpty(),
                hasCompletedOnboarding = prefs[KEY_ONBOARDING_COMPLETED] ?: false
            )
        }

    suspend fun updateThemeMode(mode: AppThemeMode) {
        dataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = mode.storageKey
        }
    }

    suspend fun updateAccentPreset(preset: HudAccentPreset) {
        dataStore.edit { prefs ->
            prefs[KEY_ACCENT_PRESET] = preset.storageKey
        }
    }

    suspend fun updateSelectedModel(modelId: String) {
        dataStore.edit { prefs ->
            prefs[KEY_SELECTED_MODEL] = modelId
        }
    }

    suspend fun updateCustomProxyBaseUrl(url: String) {
        dataStore.edit { prefs ->
            val trimmed = url.trim()
            if (trimmed.isEmpty()) {
                prefs.remove(KEY_CUSTOM_PROXY_URL)
            } else {
                prefs[KEY_CUSTOM_PROXY_URL] = trimmed
            }
        }
    }

    suspend fun updateLanguage(language: AssistantLanguage) {
        dataStore.edit { prefs ->
            prefs[KEY_LANGUAGE] = language.storageKey
        }
    }

    suspend fun updateSpeechSpeed(speed: Float) {
        dataStore.edit { prefs ->
            prefs[KEY_SPEECH_SPEED] = speed.coerceIn(0.6f, 1.8f)
        }
    }

    suspend fun updateAutoSpeakReplies(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_AUTO_SPEAK] = enabled
        }
    }

    suspend fun updateBackgroundWakeWordEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_BACKGROUND_WAKE_WORD] = enabled }
    }

    suspend fun updateHandsFreeWakeWordEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_HANDS_FREE_WAKE_WORD] = enabled
        }
    }

    suspend fun updateSoundEffectsEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_SOUND_EFFECTS] = enabled
        }
    }

    suspend fun updatePersonalityMode(mode: AiPersonalityMode) {
        dataStore.edit { prefs ->
            prefs[KEY_PERSONALITY] = mode.storageKey
        }
    }

    suspend fun updateGenerationConfig(temperature: Float, maxOutputTokens: Int) {
        dataStore.edit { prefs ->
            prefs[KEY_TEMPERATURE] = temperature.coerceIn(0f, 2f)
            prefs[KEY_MAX_OUTPUT_TOKENS] = maxOutputTokens.coerceIn(256, 8192)
        }
    }

    suspend fun updateCustomSystemInstruction(instruction: String) {
        dataStore.edit { prefs ->
            val trimmed = instruction.trim()
            if (trimmed.isEmpty()) {
                prefs.remove(KEY_CUSTOM_SYSTEM_INSTRUCTION)
            } else {
                prefs[KEY_CUSTOM_SYSTEM_INSTRUCTION] = trimmed
            }
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_ONBOARDING_COMPLETED] = completed
        }
    }

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val KEY_SELECTED_MODEL = stringPreferencesKey("selected_model_id")
        val KEY_CUSTOM_PROXY_URL = stringPreferencesKey("custom_proxy_base_url")
        val KEY_LANGUAGE = stringPreferencesKey("assistant_language")
        val KEY_SPEECH_SPEED = floatPreferencesKey("speech_speed")
        val KEY_AUTO_SPEAK = booleanPreferencesKey("auto_speak_replies")
        val KEY_HANDS_FREE_WAKE_WORD = booleanPreferencesKey("hands_free_wake_word")
        val KEY_BACKGROUND_WAKE_WORD = booleanPreferencesKey("background_wake_word_enabled")
        val KEY_SOUND_EFFECTS = booleanPreferencesKey("sound_effects_enabled")
        val KEY_PERSONALITY = stringPreferencesKey("ai_personality_mode")
        val KEY_TEMPERATURE = floatPreferencesKey("generation_temperature")
        val KEY_MAX_OUTPUT_TOKENS = intPreferencesKey("max_output_tokens")
        val KEY_CUSTOM_SYSTEM_INSTRUCTION = stringPreferencesKey("custom_system_instruction")
        val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("has_completed_onboarding")
    }
}
