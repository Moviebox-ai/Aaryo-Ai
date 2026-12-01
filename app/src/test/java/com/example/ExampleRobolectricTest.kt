package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.core.config.ApiConnectionStatus
import com.example.core.config.AppConfig
import com.example.core.config.AppThemeMode
import com.example.core.config.GeminiModelOption
import com.example.core.config.UserSettings
import com.example.core.network.NetworkConnectivityMonitor
import com.example.data.local.CryptoEngine
import com.example.data.local.InMemoryChatDataSource
import com.example.data.local.SecureApiKeyStorage
import com.example.domain.model.ChatMessage
import com.example.domain.model.GeminiGenerationReply
import com.example.domain.model.GeminiResult
import com.example.domain.model.MessageStatus
import com.example.domain.repository.ApiKeyRepository
import com.example.domain.repository.GeminiRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.usecase.SendMessageUseCase
import com.example.domain.usecase.ValidateApiKeyUseCase
import com.example.presentation.apikey.ApiKeySettingsScreen
import com.example.presentation.apikey.ApiKeySettingsViewModel
import com.example.presentation.chat.ChatScreen
import com.example.presentation.chat.ChatViewModel
import com.example.ui.theme.GemChatTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `app name resource is Aaryo AI`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Aaryo AI", appName)
    }

    @Test
    fun `secure api key storage saves reads and wipes key isolated from other prefs`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val reversibleCrypto = object : CryptoEngine {
            override fun encrypt(plainText: String): String = "ENC::$plainText"
            override fun decrypt(cipherPayload: String): String? =
                cipherPayload.removePrefix("ENC::").takeIf { cipherPayload.startsWith("ENC::") }
        }
        val storage = SecureApiKeyStorage(context, reversibleCrypto)
        storage.clearKey()
        assertFalse(storage.hasKeySync())
        assertNull(storage.readKey())

        storage.saveKey("AIzaSyTestKey1234567890ABCD")
        assertTrue(storage.hasKeySync())
        assertEquals("AIzaSyTestKey1234567890ABCD", storage.readKey())

        storage.clearKey()
        assertFalse(storage.hasKeySync())
        assertNull(storage.readKey())
    }

    @Test
    fun `chat screen renders welcome state and sends message with reply`() {
        val fakeRepo = FakeGeminiRepository()
        val fakeApiKeyRepo = FakeApiKeyRepository(initialHasKey = true)
        val fakeSettingsRepo = FakeSettingsRepository()
        val fakeConnectivity = object : NetworkConnectivityMonitor {
            override fun isCurrentlyConnected(): Boolean = true
            override fun observeConnectivity(): Flow<Boolean> = flowOf(true)
        }
        val viewModel = ChatViewModel(
            sendMessageUseCase = SendMessageUseCase(fakeRepo),
            geminiRepository = fakeRepo,
            apiKeyRepository = fakeApiKeyRepo,
            settingsRepository = fakeSettingsRepo,
            connectivityMonitor = fakeConnectivity
        )

        composeTestRule.setContent {
            GemChatTheme {
                ChatScreen(
                    viewModel = viewModel,
                    onNavigateToApiKeySettings = {},
                    onNavigateToSettings = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_welcome_state").assertIsDisplayed()

        composeTestRule.onNodeWithTag("chat_message_input").performTextInput("Hello Gemini!")
        composeTestRule.onNodeWithTag("chat_send_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("user_message_item").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_message_item").assertIsDisplayed()
    }

    @Test
    fun `api key settings screen saves and validates key`() {
        val fakeApiKeyRepo = FakeApiKeyRepository(initialHasKey = false)
        val fakeSettingsRepo = FakeSettingsRepository()
        val viewModel = ApiKeySettingsViewModel(
            apiKeyRepository = fakeApiKeyRepo,
            settingsRepository = fakeSettingsRepo,
            validateApiKeyUseCase = ValidateApiKeyUseCase(fakeApiKeyRepo)
        )

        composeTestRule.setContent {
            GemChatTheme {
                ApiKeySettingsScreen(
                    viewModel = viewModel,
                    onNavigateBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("api_key_input_field")
            .performTextInput("AIzaSyValidMockKeyForTesting12345")
        composeTestRule.onNodeWithTag("save_api_key_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("masked_stored_key_text").assertIsDisplayed()
        composeTestRule.onNodeWithTag("delete_api_key_button")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule.onNodeWithTag("validate_api_key_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals(ApiConnectionStatus.CONNECTED, fakeApiKeyRepo.connectionStatus.value)
    }
}

private class FakeGeminiRepository : GeminiRepository {
    private val dataSource = InMemoryChatDataSource()
    override val messages: StateFlow<List<ChatMessage>> = dataSource.messages
    override val availableModels: StateFlow<List<GeminiModelOption>> =
        MutableStateFlow(AppConfig.supportedModels).asStateFlow()

    override suspend fun generateReply(
        conversationHistory: List<ChatMessage>,
        modelId: String
    ): GeminiResult<GeminiGenerationReply> {
        val lastPrompt = conversationHistory.lastOrNull()?.content.orEmpty()
        return GeminiResult.Success(
            GeminiGenerationReply(
                text = "Gemini reply to: $lastPrompt",
                modelId = modelId
            )
        )
    }

    override suspend fun refreshAvailableModels(): GeminiResult<List<GeminiModelOption>> =
        GeminiResult.Success(AppConfig.supportedModels)

    override fun appendMessage(message: ChatMessage) = dataSource.appendMessage(message)
    override fun updateMessageStatus(messageId: String, status: MessageStatus) =
        dataSource.updateMessageStatus(messageId, status)
    override fun clearSession() = dataSource.clearMessages()
}

private class FakeApiKeyRepository(initialHasKey: Boolean) : ApiKeyRepository {
    private var stored: String? = if (initialHasKey) "AIzaSyInitialStoredKey987654321" else null
    private val _hasApiKey = MutableStateFlow(initialHasKey)
    override val hasApiKey: StateFlow<Boolean> = _hasApiKey.asStateFlow()

    private val _status = MutableStateFlow(
        if (initialHasKey) ApiConnectionStatus.CONNECTED else ApiConnectionStatus.NOT_CONFIGURED
    )
    override val connectionStatus: StateFlow<ApiConnectionStatus> = _status.asStateFlow()

    override suspend fun saveApiKey(rawApiKey: String) {
        stored = rawApiKey
        _hasApiKey.value = true
        _status.value = ApiConnectionStatus.SAVED_UNVERIFIED
    }

    override suspend fun getApiKey(): String? = stored

    override suspend fun getMaskedApiKey(): String? = stored?.let { SecureApiKeyStorage.maskKey(it) }

    override suspend fun deleteApiKey() {
        stored = null
        _hasApiKey.value = false
        _status.value = ApiConnectionStatus.NOT_CONFIGURED
    }

    override suspend fun validateApiKey(candidateKey: String?, modelId: String): GeminiResult<String> {
        _status.value = ApiConnectionStatus.CONNECTED
        return GeminiResult.Success("Gemini 2.5 Flash")
    }

    override fun markConnectionStatus(status: ApiConnectionStatus) {
        _status.value = status
    }
}

private class FakeSettingsRepository : SettingsRepository {
    private val _settings = MutableStateFlow(UserSettings())
    override val userSettings: Flow<UserSettings> = _settings.asStateFlow()

    override suspend fun setThemeMode(mode: AppThemeMode) {
        _settings.value = _settings.value.copy(themeMode = mode)
    }

    override suspend fun setSelectedModel(modelId: String) {
        _settings.value = _settings.value.copy(selectedModelId = modelId)
    }

    override suspend fun setCustomProxyBaseUrl(url: String) {
        _settings.value = _settings.value.copy(customProxyBaseUrl = url)
    }
}
