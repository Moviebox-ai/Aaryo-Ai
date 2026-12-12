package com.example

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AaryoPersonality
import com.example.core.config.ApiConnectionStatus
import com.example.core.config.AppConfig
import com.example.core.config.AppThemeMode
import com.example.core.config.GeminiModelOption
import com.example.core.config.UserSettings
import com.example.core.network.NetworkConnectivityMonitor
import com.example.data.local.AuthResult
import com.example.data.local.AuthSessionStore
import com.example.data.local.InMemoryChatDataSource
import com.example.data.local.LocalChatHistoryStore
import com.example.data.local.LocalNotesStore
import com.example.data.local.LocalRemindersStore
import com.example.database.AaryoDatabase
import com.example.database.UsageStatsRepository
import com.example.device.DeviceController
import com.example.domain.model.ChatMessage
import com.example.domain.model.GeminiGenerationReply
import com.example.domain.model.GeminiResult
import com.example.domain.model.MessageStatus
import com.example.domain.repository.ApiKeyRepository
import com.example.domain.repository.GeminiRepository
import com.example.domain.repository.SettingsRepository
import com.example.feature.auth.AuthViewModel
import com.example.feature.auth.LoginScreen
import com.example.feature.auth.WelcomeScreen
import com.example.feature.home.HomeDashboardScreen
import com.example.feature.home.HomeViewModel
import com.example.feature.voice.VoiceAssistantScreen
import com.example.feature.voice.VoiceAssistantViewModel
import com.example.feature.voice.VoiceSessionPhase
import com.example.ui.theme.GemChatTheme
import com.example.voice.SoundEffectsPlayer
import com.example.voice.SpeechRecognizerController
import com.example.voice.TextToSpeechController
import com.example.voice.VoiceTaskExecutor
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Stage1FoundationRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var moshi: Moshi
    private lateinit var database: AaryoDatabase
    private lateinit var usageStatsRepository: UsageStatsRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        database = Room.inMemoryDatabaseBuilder(context, AaryoDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        usageStatsRepository = UsageStatsRepository(
            usageDao = database.dailyUsageDao(),
            notificationDao = database.notificationDao()
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `auth session store supports signup login profile update and guest mode`() = runTest {
        val store = AuthSessionStore(context, moshi)
        store.logout()

        val signup = store.signUp("Aarav Sharma", "aarav@aaryo.dev", "secret123")
        assertTrue(signup is AuthResult.Success)
        val duplicate = store.signUp("Aarav", "aarav@aaryo.dev", "secret123")
        assertTrue(duplicate is AuthResult.Error)

        store.logout()
        assertFalse(store.sessionState.first().hasActiveAccess)

        val wrongPass = store.login("aarav@aaryo.dev", "wrongpass")
        assertTrue(wrongPass is AuthResult.Error)

        val login = store.login("aarav@aaryo.dev", "secret123")
        assertTrue(login is AuthResult.Success)
        store.updateProfile("Aarav S.", "Commander", "Android Architect")
        val updatedState = store.sessionState.first()
        assertTrue(updatedState.isAuthenticated)
        assertTrue(updatedState.profileCompleted)
        assertEquals("Commander", updatedState.currentUser?.callSign)

        store.enterGuestMode()
        val guestState = store.sessionState.first()
        assertTrue(guestState.isGuest)
        assertTrue(guestState.hasActiveAccess)
    }

    @Test
    fun `room usage stats repository tracks telemetry and notifications`() = runTest {
        usageStatsRepository.recordMessageSent()
        usageStatsRepository.recordMessageSent()
        usageStatsRepository.recordVoiceCommand()
        usageStatsRepository.recordAgentAction()

        val today = usageStatsRepository.observeTodayUsage().first()
        assertEquals(2, today?.messagesSent)
        assertEquals(1, today?.voiceCommands)
        assertEquals(1, today?.agentActions)

        usageStatsRepository.addNotification("Core Ready", "Aaryo initialized cleanly.")
        assertEquals(1, usageStatsRepository.observeUnreadCount().first())
        usageStatsRepository.markAllNotificationsRead()
        assertEquals(0, usageStatsRepository.observeUnreadCount().first())
    }

    @Test
    fun `voice task executor runs notes reminders math telemetry and ai action tags`() = runTest {
        val notesStore = LocalNotesStore(context, moshi).also { it.clearAll() }
        val remindersStore = LocalRemindersStore(context, moshi).also { it.clearAll() }
        val executor = VoiceTaskExecutor(
            deviceController = DeviceController(context),
            notesStore = notesStore,
            remindersStore = remindersStore,
            usageStatsRepository = usageStatsRepository
        )

        val noteRes = executor.tryExecuteDirectCommand("Save note Buy milk and coffee")
        assertNotNull(noteRes)
        assertTrue(noteRes!!.succeeded)
        assertEquals(1, notesStore.notes.value.size)

        val remRes = executor.tryExecuteDirectCommand("Remind me to call Alex at 6 PM")
        assertNotNull(remRes)
        assertTrue(remRes!!.succeeded)
        assertEquals(1, remindersStore.reminders.value.size)
        assertEquals("6 PM", remindersStore.reminders.value.first().scheduleHint)

        val mathRes = executor.tryExecuteDirectCommand("Calculate (12 * 3) + 6")
        assertNotNull(mathRes)
        assertTrue(mathRes!!.spokenReply.contains("42"))

        val telemetryRes = executor.tryExecuteDirectCommand("Check battery and storage")
        assertNotNull(telemetryRes)
        assertTrue(telemetryRes!!.succeeded)
        assertTrue(telemetryRes.spokenReply.contains("RAM"))

        val aiTagged = executor.processGeminiResponse(
            "Sure, I saved that note for you.\n[[ACTION:SAVE_NOTE|Meeting|Prepare architecture slides]]"
        )
        assertTrue(aiTagged.succeeded)
        assertFalse(aiTagged.spokenReply.contains("[[ACTION:"))
        assertEquals(2, notesStore.notes.value.size)

        val today = usageStatsRepository.observeTodayUsage().first()
        assertEquals(5, today?.agentActions)
    }

    @Test
    fun `voice task executor runs real phone controls and dispatches compliant intents`() = runTest {
        val notesStore = LocalNotesStore(context, moshi).also { it.clearAll() }
        val remindersStore = LocalRemindersStore(context, moshi).also { it.clearAll() }
        val executor = VoiceTaskExecutor(
            deviceController = DeviceController(context),
            notesStore = notesStore,
            remindersStore = remindersStore,
            usageStatsRepository = usageStatsRepository
        )
        val shadowApp = Shadows.shadowOf(context as Application)

        // Flashlight returns a truthful result (on Robolectric without flash hardware, handled cleanly)
        val torchRes = executor.tryExecuteDirectCommand("Torch jalao")
        assertNotNull(torchRes)
        assertTrue(torchRes!!.handledLocally)

        // Volume & Media dispatch cleanly
        val volUp = executor.tryExecuteDirectCommand("Volume up")
        assertNotNull(volUp)
        assertTrue(volUp!!.succeeded)

        val volPct = executor.tryExecuteDirectCommand("Set volume 50 percent")
        assertNotNull(volPct)
        assertTrue(volPct!!.succeeded)

        val mediaNext = executor.tryExecuteDirectCommand("Agla gaana")
        assertNotNull(mediaNext)
        assertTrue(mediaNext!!.succeeded)

        // Countdown timer intent
        val timerRes = executor.tryExecuteDirectCommand("5 minute ka timer lagao")
        assertNotNull(timerRes)
        assertTrue(timerRes!!.succeeded)
        val timerIntent = shadowApp.nextStartedActivity
        assertEquals(AlarmClock.ACTION_SET_TIMER, timerIntent.action)
        assertEquals(300, timerIntent.getIntExtra(AlarmClock.EXTRA_LENGTH, -1))

        // Alarm intent
        val alarmRes = executor.tryExecuteDirectCommand("Subah 6:30 baje ka alarm lagao")
        assertNotNull(alarmRes)
        assertTrue(alarmRes!!.succeeded)
        val alarmIntent = shadowApp.nextStartedActivity
        assertEquals(AlarmClock.ACTION_SET_ALARM, alarmIntent.action)
        assertEquals(6, alarmIntent.getIntExtra(AlarmClock.EXTRA_HOUR, -1))
        assertEquals(30, alarmIntent.getIntExtra(AlarmClock.EXTRA_MINUTES, -1))

        // Camera intent
        val camRes = executor.tryExecuteDirectCommand("Open camera")
        assertNotNull(camRes)
        assertTrue(camRes!!.succeeded)
        assertEquals(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA, shadowApp.nextStartedActivity.action)

        // Dial number intent (ACTION_DIAL, Play-Policy safe)
        val dialRes = executor.tryExecuteDirectCommand("Call 9876543210")
        assertNotNull(dialRes)
        assertTrue(dialRes!!.succeeded)
        val dialIntent = shadowApp.nextStartedActivity
        assertEquals(Intent.ACTION_DIAL, dialIntent.action)
        assertEquals("tel:9876543210", dialIntent.dataString)

        // Wi-Fi Quick Settings Panel on Android 10+
        val wifiPanelRes = executor.tryExecuteDirectCommand("Wi-Fi panel")
        assertNotNull(wifiPanelRes)
        assertTrue(wifiPanelRes!!.succeeded)
        assertEquals(Settings.Panel.ACTION_WIFI, shadowApp.nextStartedActivity.action)

        // YouTube search & Gemini action tags
        val ytTagRes = executor.processGeminiResponse("Opening YouTube search.\n[[ACTION:YOUTUBE_SEARCH|lofi study music]]")
        assertTrue(ytTagRes.succeeded)
        val ytIntent = shadowApp.nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, ytIntent.action)
        assertTrue(ytIntent.dataString.orEmpty().contains("youtube.com/results"))

        // Clipboard copy via Gemini action tag
        val copyTagRes = executor.processGeminiResponse("Copied.\n[[ACTION:COPY_TEXT|AARYO-9942]]")
        assertTrue(copyTagRes.succeeded)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals("AARYO-9942", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
    }

    @Test
    fun `welcome and login screens display primary actions`() {
        var guestClicked = false
        composeTestRule.setContent {
            GemChatTheme(themeMode = AppThemeMode.DARK) {
                WelcomeScreen(
                    onGetStarted = {},
                    onLoginClick = {},
                    onGuestModeClick = { guestClicked = true }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("welcome_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("welcome_get_started_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("welcome_guest_button").performScrollTo().performClick()
        assertTrue(guestClicked)
    }

    @Test
    fun `login screen renders form fields and submit trigger`() {
        val authStore = AuthSessionStore(context, moshi)
        val settingsRepo = FakeStage1SettingsRepository()
        val authViewModel = AuthViewModel(authStore, settingsRepo, usageStatsRepository)

        composeTestRule.setContent {
            GemChatTheme(themeMode = AppThemeMode.DARK) {
                LoginScreen(
                    viewModel = authViewModel,
                    onLoginSuccess = {},
                    onNavigateToSignup = {},
                    onGuestMode = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("login_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("login_email_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("login_password_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("login_submit_button").assertIsDisplayed()
    }

    @Test
    fun `home dashboard screen renders visualizer and telemetry`() = runTest {
        usageStatsRepository.recordMessageSent()
        val authStore = AuthSessionStore(context, moshi)
        authStore.enterGuestMode()

        val vm = HomeViewModel(
            authSessionStore = authStore,
            settingsRepository = FakeStage1SettingsRepository(),
            apiKeyRepository = FakeStage1ApiKeyRepository(),
            chatHistoryDataSource = LocalChatHistoryStore(context, moshi),
            usageStatsRepository = usageStatsRepository,
            connectivityMonitor = alwaysOnlineMonitor()
        )

        var chatOpened = false
        composeTestRule.setContent {
            GemChatTheme(themeMode = AppThemeMode.DARK) {
                HomeDashboardScreen(
                    viewModel = vm,
                    onOpenChat = { chatOpened = true },
                    onOpenVoice = {},
                    onOpenApiKey = {},
                    onOpenSettings = {},
                    onEditProfile = {},
                    onLoggedOut = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_dashboard_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_jarvis_visualizer").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_start_chat_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(chatOpened)
    }

    @Test
    fun `voice assistant screen executes voice task command and displays result`() {
        val notesStore = LocalNotesStore(context, moshi).also { it.clearAll() }
        val remindersStore = LocalRemindersStore(context, moshi).also { it.clearAll() }
        val executor = VoiceTaskExecutor(
            deviceController = DeviceController(context),
            notesStore = notesStore,
            remindersStore = remindersStore,
            usageStatsRepository = usageStatsRepository
        )
        val vm = VoiceAssistantViewModel(
            speechController = SpeechRecognizerController(context),
            ttsController = TextToSpeechController(context),
            soundEffectsPlayer = SoundEffectsPlayer(),
            voiceTaskExecutor = executor,
            notesStore = notesStore,
            remindersStore = remindersStore,
            geminiRepository = FakeStage1GeminiRepository(),
            settingsRepository = FakeStage1SettingsRepository(),
            usageStatsRepository = usageStatsRepository,
            connectivityMonitor = alwaysOnlineMonitor()
        )

        composeTestRule.setContent {
            GemChatTheme(themeMode = AppThemeMode.DARK) {
                VoiceAssistantScreen(viewModel = vm, onOpenChat = {})
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("voice_assistant_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_core_button").assertIsDisplayed()

        // The microphone control is below the initial viewport in the lazy list.
        composeTestRule.onNodeWithTag("voice_screen_list").performScrollToIndex(1)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("voice_mic_toggle_button").assertIsDisplayed()

        composeTestRule.onNodeWithTag("voice_screen_list").performScrollToIndex(2)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("voice_command_input").performTextInput("Calculate (12 * 3) + 6")
        composeTestRule.onNodeWithTag("voice_command_submit").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000L) {
            vm.uiState.value.lastActionBadge != null
        }

        composeTestRule.onNodeWithTag("voice_screen_list").performScrollToIndex(1)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("voice_action_badge").assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_last_reply").assertTextContains("42", substring = true)
    }

    @Test
    fun `hello aaryo wake word detects commands and handles hands free standby flow`() {
        assertTrue(AaryoPersonality.containsWakeWord("Hello Aaryo"))
        assertTrue(AaryoPersonality.containsWakeWord("hello aaryo flashlight on karo"))
        assertTrue(AaryoPersonality.containsWakeWord("Hey Aaryo, what is the battery"))
        assertTrue(AaryoPersonality.containsWakeWord("हेलो आर्यो बैटरी बताओ"))
        assertFalse(AaryoPersonality.containsWakeWord("Someone talking in background"))

        assertEquals("", AaryoPersonality.stripWakeWord("Hello Aaryo!"))
        assertEquals("flashlight on karo", AaryoPersonality.stripWakeWord("Hello Aaryo, flashlight on karo"))

        val notesStore = LocalNotesStore(context, moshi).also { it.clearAll() }
        val remindersStore = LocalRemindersStore(context, moshi).also { it.clearAll() }
        val executor = VoiceTaskExecutor(
            deviceController = DeviceController(context),
            notesStore = notesStore,
            remindersStore = remindersStore,
            usageStatsRepository = usageStatsRepository
        )
        val settingsRepo = FakeStage1SettingsRepository()
        val vm = VoiceAssistantViewModel(
            speechController = SpeechRecognizerController(context),
            ttsController = TextToSpeechController(context),
            soundEffectsPlayer = SoundEffectsPlayer(),
            voiceTaskExecutor = executor,
            notesStore = notesStore,
            remindersStore = remindersStore,
            geminiRepository = FakeStage1GeminiRepository(),
            settingsRepository = settingsRepo,
            usageStatsRepository = usageStatsRepository,
            connectivityMonitor = alwaysOnlineMonitor()
        )

        // Disable auto-speak for deterministic synchronous follow-up testing
        vm.setAutoSpeak(false)
        composeTestRule.waitUntil(timeoutMillis = 2_000L) {
            !vm.uiState.value.settings.autoSpeakReplies
        }

        // 1. Random background speech without "Hello Aaryo" should be ignored in standby
        vm.handleRecognizedTranscript("Just random room chatter")
        assertEquals(null, vm.uiState.value.lastActionBadge)

        // 2. Standalone "Hello Aaryo" wakes up the assistant for a follow-up command
        vm.handleRecognizedTranscript("Hello Aaryo")
        assertTrue(vm.uiState.value.awaitingFollowUpCommand)
        assertEquals("J.A.R.V.I.S. Active", vm.uiState.value.lastActionBadge)

        // 3. Follow-up utterance executes directly without needing to repeat "Hello Aaryo"
        vm.handleRecognizedTranscript("Calculate 9 * 9")
        composeTestRule.waitUntil(timeoutMillis = 3_000L) {
            vm.uiState.value.lastReply.contains("81")
        }
        assertFalse(vm.uiState.value.awaitingFollowUpCommand)

        // 4. Single-breath "Hello Aaryo <command>" executes immediately
        vm.handleRecognizedTranscript("Hello Aaryo save note Buy almonds")
        composeTestRule.waitUntil(timeoutMillis = 3_000L) {
            notesStore.notes.value.any { it.content.contains("Buy almonds") }
        }
        assertTrue(vm.uiState.value.lastReply.contains("Buy almonds"))
    }

    @Test
    fun `speech error 11 auto reconnects then surfaces voice popup fallback on repeated disconnects`() {
        val code11Message = SpeechRecognizerController.mapErrorMessage(
            SpeechRecognizerController.ERROR_SERVER_DISCONNECTED
        )
        assertFalse(code11Message.contains("code 11", ignoreCase = true))
        assertTrue(code11Message.contains("Voice Popup", ignoreCase = true))

        val notesStore = LocalNotesStore(context, moshi).also { it.clearAll() }
        val remindersStore = LocalRemindersStore(context, moshi).also { it.clearAll() }
        val executor = VoiceTaskExecutor(
            deviceController = DeviceController(context),
            notesStore = notesStore,
            remindersStore = remindersStore,
            usageStatsRepository = usageStatsRepository
        )
        val vm = VoiceAssistantViewModel(
            speechController = SpeechRecognizerController(context, availabilityChecker = { true }),
            ttsController = TextToSpeechController(context),
            soundEffectsPlayer = SoundEffectsPlayer(),
            voiceTaskExecutor = executor,
            notesStore = notesStore,
            remindersStore = remindersStore,
            geminiRepository = FakeStage1GeminiRepository(),
            settingsRepository = FakeStage1SettingsRepository(),
            usageStatsRepository = usageStatsRepository,
            connectivityMonitor = alwaysOnlineMonitor()
        )
        vm.setAutoSpeak(false)
        vm.onScreenVisibilityChanged(visible = true, hasMicPermission = true)

        // First 3 transient Error 11 disconnects should auto-recover without flashing ERROR
        repeat(3) {
            vm.handleRecognizerError(
                SpeechRecognizerController.ERROR_SERVER_DISCONNECTED,
                code11Message
            )
            assertFalse(vm.uiState.value.showVoicePopupFallback)
            assertTrue(vm.uiState.value.phase != VoiceSessionPhase.ERROR)
        }

        // 4th consecutive Error 11 exposes ERROR + Voice Popup fallback button
        vm.handleRecognizerError(
            SpeechRecognizerController.ERROR_SERVER_DISCONNECTED,
            code11Message
        )
        assertEquals(VoiceSessionPhase.ERROR, vm.uiState.value.phase)
        assertTrue(vm.uiState.value.showVoicePopupFallback)
        assertEquals(code11Message, vm.uiState.value.errorText)

        composeTestRule.setContent {
            GemChatTheme(themeMode = AppThemeMode.DARK) {
                VoiceAssistantScreen(viewModel = vm, onOpenChat = {})
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("voice_popup_fallback_button")
            .performScrollTo()
            .assertIsDisplayed()

        // Using System Voice Popup result clears fallback error and executes command
        vm.handleSystemVoicePopupResult("Hello Aaryo Calculate 7 * 8")
        composeTestRule.waitUntil(timeoutMillis = 3_000L) {
            vm.uiState.value.lastReply.contains("56")
        }
        assertFalse(vm.uiState.value.showVoicePopupFallback)
        assertEquals(null, vm.uiState.value.errorText)
    }

    @Test
    fun `speech error 12 falls back to device default locale before failing`() {
        val notesStore = LocalNotesStore(context, moshi).also { it.clearAll() }
        val remindersStore = LocalRemindersStore(context, moshi).also { it.clearAll() }
        val executor = VoiceTaskExecutor(
            deviceController = DeviceController(context),
            notesStore = notesStore,
            remindersStore = remindersStore,
            usageStatsRepository = usageStatsRepository
        )
        val vm = VoiceAssistantViewModel(
            speechController = SpeechRecognizerController(context, availabilityChecker = { true }),
            ttsController = TextToSpeechController(context),
            soundEffectsPlayer = SoundEffectsPlayer(),
            voiceTaskExecutor = executor,
            notesStore = notesStore,
            remindersStore = remindersStore,
            geminiRepository = FakeStage1GeminiRepository(),
            settingsRepository = FakeStage1SettingsRepository(),
            usageStatsRepository = usageStatsRepository,
            connectivityMonitor = alwaysOnlineMonitor()
        )
        vm.onScreenVisibilityChanged(visible = true, hasMicPermission = true)

        val err12Msg = SpeechRecognizerController.mapErrorMessage(
            SpeechRecognizerController.ERROR_LANGUAGE_NOT_SUPPORTED
        )
        // First language error switches to default locale fallback quietly
        vm.handleRecognizerError(SpeechRecognizerController.ERROR_LANGUAGE_NOT_SUPPORTED, err12Msg)
        assertFalse(vm.uiState.value.showVoicePopupFallback)
        assertTrue(vm.uiState.value.phase != VoiceSessionPhase.ERROR)

        // Second language error when even default locale isn't available surfaces fallback
        vm.handleRecognizerError(SpeechRecognizerController.ERROR_LANGUAGE_NOT_SUPPORTED, err12Msg)
        assertEquals(VoiceSessionPhase.ERROR, vm.uiState.value.phase)
        assertTrue(vm.uiState.value.showVoicePopupFallback)
    }

    private fun alwaysOnlineMonitor(): NetworkConnectivityMonitor = object : NetworkConnectivityMonitor {
        override fun isCurrentlyConnected(): Boolean = true
        override fun observeConnectivity(): Flow<Boolean> = flowOf(true)
    }
}

private class FakeStage1GeminiRepository : GeminiRepository {
    private val dataSource = InMemoryChatDataSource()
    override val messages: StateFlow<List<ChatMessage>> = dataSource.messages
    override val availableModels: StateFlow<List<GeminiModelOption>> =
        MutableStateFlow(AppConfig.supportedModels).asStateFlow()

    override suspend fun generateReply(
        conversationHistory: List<ChatMessage>,
        modelId: String
    ): GeminiResult<GeminiGenerationReply> = GeminiResult.Success(
        GeminiGenerationReply(text = "Stage 1 OK", modelId = modelId)
    )

    override suspend fun refreshAvailableModels(): GeminiResult<List<GeminiModelOption>> =
        GeminiResult.Success(AppConfig.supportedModels)

    override fun appendMessage(message: ChatMessage) = dataSource.appendMessage(message)
    override fun updateMessageStatus(messageId: String, status: MessageStatus) =
        dataSource.updateMessageStatus(messageId, status)
    override fun clearSession() = dataSource.clearMessages()
}

private class FakeStage1ApiKeyRepository : ApiKeyRepository {
    override val hasApiKey: StateFlow<Boolean> = MutableStateFlow(true).asStateFlow()
    override val connectionStatus: StateFlow<ApiConnectionStatus> =
        MutableStateFlow(ApiConnectionStatus.CONNECTED).asStateFlow()

    override suspend fun saveApiKey(rawApiKey: String) = Unit
    override suspend fun getApiKey(): String = "AIzaSyTestStage1MockKey"
    override suspend fun getMaskedApiKey(): String = "AIza••••Mock"
    override suspend fun deleteApiKey() = Unit
    override suspend fun validateApiKey(candidateKey: String?, modelId: String): GeminiResult<String> =
        GeminiResult.Success("Gemini 2.5 Flash")
    override fun markConnectionStatus(status: ApiConnectionStatus) = Unit
}

private class FakeStage1SettingsRepository : SettingsRepository {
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

    override suspend fun setAutoSpeakReplies(enabled: Boolean) {
        _settings.value = _settings.value.copy(autoSpeakReplies = enabled)
    }

    override suspend fun setHandsFreeWakeWordEnabled(enabled: Boolean) {
        _settings.value = _settings.value.copy(handsFreeWakeWordEnabled = enabled)
    }
}
