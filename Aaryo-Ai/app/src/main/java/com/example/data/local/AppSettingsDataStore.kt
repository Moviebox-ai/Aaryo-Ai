package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.config.AppThemeMode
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
                selectedModelId = prefs[KEY_SELECTED_MODEL] ?: AppConstants.DEFAULT_MODEL_ID,
                customProxyBaseUrl = prefs[KEY_CUSTOM_PROXY_URL].orEmpty()
            )
        }

    suspend fun updateThemeMode(mode: AppThemeMode) {
        dataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = mode.storageKey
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

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_SELECTED_MODEL = stringPreferencesKey("selected_model_id")
        val KEY_CUSTOM_PROXY_URL = stringPreferencesKey("custom_proxy_base_url")
    }
}
