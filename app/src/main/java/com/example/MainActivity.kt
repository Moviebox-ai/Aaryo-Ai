package com.example

import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.core.config.UserSettings
import com.example.core.navigation.AppNavigation
import com.example.ui.theme.GemChatTheme
import com.example.voice.BackgroundWakeWordController
import com.example.voice.BackgroundWakeWordService
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWakeWordIntent(intent, (application as GemChatApplication).container)
    }

    private fun handleWakeWordIntent(intent: Intent?, appContainer: com.example.core.di.AppContainer) {
        if (intent?.action != BackgroundWakeWordService.ACTION_WAKE_WORD_DETECTED) return
        BackgroundWakeWordController.stop(this)
        lifecycleScope.launch {
            // Hand the microphone back to the normal voice session after the user taps
            // the wake-word notification. Background listening remains an explicit opt-in.
            appContainer.settingsRepository.setBackgroundWakeWordEnabled(false)
            BackgroundWakeWordController.stop(this@MainActivity)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContainer = (application as GemChatApplication).container
        handleWakeWordIntent(intent, appContainer)

        setContent {
            val userSettings by appContainer.settingsRepository.userSettings
                .collectAsStateWithLifecycle(initialValue = UserSettings())

            GemChatTheme(
                themeMode = userSettings.themeMode,
                accentPreset = userSettings.accentPreset
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation(appContainer = appContainer)
                }
            }
        }
    }
}
