package com.example

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.config.ApiConnectionStatus
import com.example.core.config.AppConfig
import com.example.core.config.AppThemeMode
import com.example.core.config.GeminiModelOption
import com.example.core.config.UserSettings
import com.example.core.network.NetworkConnectivityMonitor
import com.example.data.local.LocalChatHistoryStore
import com.example.data.repository.MemoryRepository
import com.example.database.AaryoDatabase
import com.example.domain.model.ChatMessage
import com.example.domain.model.GeminiGenerationReply
import com.example.domain.model.GeminiResult
import com.example.domain.model.MessageRole
import com.example.domain.model.MessageStatus
import com.example.domain.repository.ApiKeyRepository
import com.example.domain.repository.GeminiRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.usecase.SendMessageUseCase
import com.example.feature.memory.MemoryCenterScreen
import com.example.feature.memory.MemoryCenterViewModel
import com.example.presentation.chat.ChatScreen
import com.example.presentation.chat.ChatViewModel
import com.example.ui.theme.GemChatTheme
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Stage2UpgradeRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var moshi: Moshi
    private lateinit var database: AaryoDatabase
    private lateinit var memoryRepository: MemoryRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        database = Room.inMemoryDatabaseBuilder(context, AaryoDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        memoryRepository = MemoryRepository(database.memoryDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `memory repository saves toggles and builds prompt injection summary`() = runTest {
        assertNull(memoryRepository.buildPromptMemoryBlock())

        memoryRepository.saveMemory("Work", "Primary Stack", "Kotlin + Jetpack Compose")
        memoryRepository.saveMemory("Preference", "Reply Style", "Concise Hinglish bullets")

        val all = memoryRepository.observeMemories().first()
        assertEquals(2, all.size)

        val block = memoryRepository.buildPromptMemoryBlock()
        assertNotNull(block)
        assertTrue(block!!.contains("[Work] Primary Stack: Kotlin + Jetpack Compose"))
        assertTrue(block.contains("[Preference] Reply Style: Concise Hinglish bullets"))

        // Disable one entry and verify it leaves the active prompt block
        val workEntry = all.first { it.title == "Primary Stack" }
        memoryRepository.toggleMemory(workEntry)

        val updatedBlock = memoryRepository.buildPromptMemoryBlock()!!
        assertFalse(updatedBlock.contains("Primary Stack"))
        assertTrue(updatedBlock.contains("Reply Style"))

        memoryRepository.clearAllMemories()
        assertNull(memoryRepository.buildPromptMemoryBlock())
    }

    @Test
    fun `chat history store supports pin archive rename regenerate and edit truncate`() {
        val store = LocalChatHistoryStore(context, moshi)
        store.clearAllHistory()

        val firstSessionId = store.activeSessionId.value
        val u1 = ChatMessage(role = MessageRole.USER, content = "Explain Compose state")
        val a1 = ChatMessage(role = MessageRole.MODEL, content = "First AI explanation", modelId = "gemini-flash")
        val u2 = ChatMessage(role = MessageRole.USER, content = "Second question")
        val a2 = ChatMessage(role = MessageRole.MODEL, content = "Second AI reply", modelId = "gemini-flash")
        store.appendMessage(u1)
        store.appendMessage(a1)
        store.appendMessage(u2)
        store.appendMessage(a2)

        store.renameSession(firstSessionId, "Compose Architecture")
        assertEquals("Compose Architecture", store.sessions.value.first { it.id == firstSessionId }.title)

        val secondSessionId = store.startNewSession()
        store.appendMessage(ChatMessage(role = MessageRole.USER, content = "Kotlin Flow basics"))
        assertEquals(2, store.sessions.value.size)

        // Pin first session -> moves to top
        store.togglePinSession(firstSessionId)
        assertEquals(firstSessionId, store.sessions.value.first().id)

        // Select first session and test regenerate on second AI reply
        store.selectSession(firstSessionId)
        val regenTarget = store.prepareRegenerateForAiMessage(a2.id)
        assertNotNull(regenTarget)
        assertEquals(u2.id, regenTarget!!.id)
        assertEquals(3, store.messages.value.size)

        // Edit first user message -> truncates everything after it
        val edited = store.editUserMessageAndTruncate(u1.id, "Explain Compose LaunchedEffect")
        assertNotNull(edited)
        assertEquals("Explain Compose LaunchedEffect", edited!!.content)
        assertEquals(1, store.messages.value.size)
        // Custom title survives edits
        assertEquals("Compose Architecture", store.sessions.value.first { it.id == firstSessionId }.title)

        // Archive first session
        store.toggleArchiveSession(firstSessionId)
        assertTrue(store.sessions.value.first { it.id == firstSessionId }.isArchived)
        store.deleteSession(secondSessionId)
        store.clearAllHistory()
    }

    @Test
    fun `memory center screen creates displays and filters memories`() {
        val vm = MemoryCenterViewModel(memoryRepository)

        composeTestRule.setContent {
            GemChatTheme(themeMode = AppThemeMode.DARK) {
                MemoryCenterScreen(viewModel = vm, onNavigateBack = {})
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("memory_center_screen").assertIsDisplayed()

        composeTestRule.onNodeWithTag("memory_add_fab").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("memory_title_input").performTextInput("Voice Persona")
        composeTestRule.onNodeWithTag("memory_content_input").performTextInput("Call me Commander")
        composeTestRule.onNodeWithTag("memory_save_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodesWithTag("memory_item_card").assertCountEquals(1)
        composeTestRule.onNodeWithTag("memory_search_input").performTextInput("Commander")
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithTag("memory_item_card").assertCountEquals(1)
    }

    @Test
    fun `upgraded chat screen supports regenerate edit resend and save to memory`() = runTest {
        val store = LocalChatHistoryStore(context, moshi).also { it.clearAllHistory() }
        var callCounter = 0

        val repo = object : GeminiRepository {
            override val messages: StateFlow<List<ChatMessage>> = store.messages
            override val availableModels: StateFlow<List<GeminiModelOption>> =
                MutableStateFlow(AppConfig.supportedModels).asStateFlow()

            override suspend fun generateReply(
                conversationHistory: List<ChatMessage>,
                modelId: String
            ): GeminiResult<GeminiGenerationReply> {
                callCounter++
                val lastUser = conversationHistory.lastOrNull()?.content.orEmpty()
                return GeminiResult.Success(
                    GeminiGenerationReply(
                        text = "Reply #$callCounter for: $lastUser",
                        modelId = modelId
                    )
                )
            }

            override suspend fun refreshAvailableModels(): GeminiResult<List<GeminiModelOption>> =
                GeminiResult.Success(AppConfig.supportedModels)

            override fun appendMessage(message: ChatMessage) = store.appendMessage(message)
            override fun updateMessageStatus(messageId: String, status: MessageStatus) =
                store.updateMessageStatus(messageId, status)
            override fun clearSession() = store.clearMessages()
        }

        val vm = ChatViewModel(
            sendMessageUseCase = SendMessageUseCase(repo),
            geminiRepository = repo,
            apiKeyRepository = UpgradeFakeApiKeyRepo(),
            settingsRepository = UpgradeFakeSettingsRepo(),
            connectivityMonitor = object : NetworkConnectivityMonitor {
                override fun isCurrentlyConnected(): Boolean = true
                override fun observeConnectivity(): Flow<Boolean> = flowOf(true)
            },
            chatHistoryDataSource = store,
            memoryRepository = memoryRepository
        )

        composeTestRule.setContent {
            GemChatTheme(themeMode = AppThemeMode.DARK) {
                ChatScreen(
                    viewModel = vm,
                    onNavigateToApiKeySettings = {},
                    onNavigateToSettings = {},
                    onNavigateToMemoryCenter = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_attach_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("chat_sessions_button").assertIsDisplayed()

        composeTestRule.onNodeWithTag("chat_message_input").performTextInput("Hello Aaryo")
        composeTestRule.onNodeWithTag("chat_send_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Reply #1 for: Hello Aaryo", substring = true).assertIsDisplayed()

        // Regenerate AI response
        composeTestRule.onNodeWithTag("regenerate_ai_message_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Reply #2 for: Hello Aaryo", substring = true).assertIsDisplayed()

        // Save response to AI Memory Core
        composeTestRule.onNodeWithTag("save_memory_button").performClick()
        val savedMemories = memoryRepository.observeMemories().first { it.isNotEmpty() }
        assertEquals(1, savedMemories.size)
        assertTrue(savedMemories.first().content.contains("Reply #2"))

        // Edit & resend user prompt
        composeTestRule.onNodeWithTag("edit_user_message_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("edit_message_dialog_input").performTextReplacement("Updated Prompt")
        composeTestRule.onNodeWithTag("confirm_edit_resend_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Reply #3 for: Updated Prompt", substring = true).assertIsDisplayed()

        // Verify sessions sheet opens cleanly
        composeTestRule.onNodeWithTag("chat_sessions_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_sessions_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sessions_new_chat_button").assertIsDisplayed()
    }
}

private class UpgradeFakeApiKeyRepo : ApiKeyRepository {
    override val hasApiKey: StateFlow<Boolean> = MutableStateFlow(true).asStateFlow()
    override val connectionStatus: StateFlow<ApiConnectionStatus> =
        MutableStateFlow(ApiConnectionStatus.CONNECTED).asStateFlow()
    override suspend fun saveApiKey(rawApiKey: String) = Unit
    override suspend fun getApiKey(): String = "AIzaSyUpgradeTestKey123456"
    override suspend fun getMaskedApiKey(): String = "AIza••••3456"
    override suspend fun deleteApiKey() = Unit
    override suspend fun validateApiKey(candidateKey: String?, modelId: String): GeminiResult<String> =
        GeminiResult.Success("Gemini Flash")
    override fun markConnectionStatus(status: ApiConnectionStatus) = Unit
}

private class UpgradeFakeSettingsRepo : SettingsRepository {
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
