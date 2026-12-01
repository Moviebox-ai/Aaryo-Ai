package com.example.feature.voice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.config.AssistantLanguage
import com.example.core.config.UserSettings
import com.example.core.error.AppError
import com.example.core.error.ErrorHandler
import com.example.core.network.NetworkConnectivityMonitor
import com.example.data.local.LocalNote
import com.example.data.local.LocalNotesStore
import com.example.data.local.LocalReminder
import com.example.data.local.LocalRemindersStore
import com.example.database.UsageStatsRepository
import com.example.domain.model.ChatMessage
import com.example.domain.model.GeminiResult
import com.example.domain.model.MessageRole
import com.example.domain.repository.GeminiRepository
import com.example.domain.repository.SettingsRepository
import com.example.voice.SoundEffectsPlayer
import com.example.voice.SpeechRecognizerController
import com.example.voice.TextToSpeechController
import com.example.voice.VoiceTaskExecutor
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class VoiceSessionPhase {
    IDLE,
    LISTENING,
    PROCESSING,
    SPEAKING,
    ERROR
}

data class VoiceInteractionEntry(
    val id: String = UUID.randomUUID().toString(),
    val userTranscript: String,
    val assistantReply: String,
    val executedActionTitle: String? = null,
    val executedActionSucceeded: Boolean = true,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class VoiceAssistantUiState(
    val phase: VoiceSessionPhase = VoiceSessionPhase.IDLE,
    val isSpeechAvailable: Boolean = true,
    val isOnline: Boolean = true,
    val settings: UserSettings = UserSettings(),
    val audioLevel: Float = 0f,
    val partialTranscript: String = "",
    val commandInput: String = "",
    val lastTranscript: String = "",
    val lastReply: String = "Tap the Neural Core and say a command—e.g. 'Open YouTube', 'Save note...', 'Remind me...', 'Battery status', or any AI question.",
    val lastActionBadge: String? = null,
    val lastActionSucceeded: Boolean = true,
    val errorText: String? = null,
    val history: List<VoiceInteractionEntry> = emptyList(),
    val notes: List<LocalNote> = emptyList(),
    val reminders: List<LocalReminder> = emptyList()
)

class VoiceAssistantViewModel(
    private val speechController: SpeechRecognizerController,
    private val ttsController: TextToSpeechController,
    private val soundEffectsPlayer: SoundEffectsPlayer,
    private val voiceTaskExecutor: VoiceTaskExecutor,
    private val notesStore: LocalNotesStore,
    private val remindersStore: LocalRemindersStore,
    private val geminiRepository: GeminiRepository,
    private val settingsRepository: SettingsRepository,
    private val usageStatsRepository: UsageStatsRepository,
    private val connectivityMonitor: NetworkConnectivityMonitor
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        VoiceAssistantUiState(isSpeechAvailable = speechController.isRecognitionAvailable())
    )
    val uiState: StateFlow<VoiceAssistantUiState> = _uiState.asStateFlow()

    private var activeQueryJob: Job? = null

    init {
        viewModelScope.launch {
            settingsRepository.userSettings.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch {
            connectivityMonitor.observeConnectivity().collect { online ->
                _uiState.update { it.copy(isOnline = online) }
            }
        }
        viewModelScope.launch {
            notesStore.notes.collect { list ->
                _uiState.update { it.copy(notes = list) }
            }
        }
        viewModelScope.launch {
            remindersStore.reminders.collect { list ->
                _uiState.update { it.copy(reminders = list) }
            }
        }
        viewModelScope.launch {
            speechController.state.collect { speechState ->
                _uiState.update { current ->
                    current.copy(
                        audioLevel = speechState.rmsNormalized,
                        partialTranscript = speechState.partialTranscript
                    )
                }
            }
        }
        viewModelScope.launch {
            ttsController.isSpeaking.collect { speaking ->
                _uiState.update { current ->
                    val nextPhase = when {
                        speaking -> VoiceSessionPhase.SPEAKING
                        current.phase == VoiceSessionPhase.SPEAKING -> VoiceSessionPhase.IDLE
                        else -> current.phase
                    }
                    current.copy(phase = nextPhase)
                }
            }
        }
    }

    fun startListening() {
        ttsController.stop()
        val settings = _uiState.value.settings
        soundEffectsPlayer.playActivateChime(settings.soundEffectsEnabled)
        _uiState.update {
            it.copy(
                phase = VoiceSessionPhase.LISTENING,
                errorText = null,
                partialTranscript = ""
            )
        }
        speechController.startListening(
            language = settings.language,
            onFinalResult = { transcript ->
                executeVoiceCommand(transcript)
            },
            onError = { message ->
                _uiState.update {
                    it.copy(
                        phase = VoiceSessionPhase.ERROR,
                        errorText = message
                    )
                }
            }
        )
    }

    fun cancelListening() {
        speechController.cancel()
        activeQueryJob?.cancel()
        _uiState.update {
            it.copy(
                phase = VoiceSessionPhase.IDLE,
                partialTranscript = ""
            )
        }
    }

    fun stopSpeaking() {
        ttsController.stop()
        _uiState.update { it.copy(phase = VoiceSessionPhase.IDLE) }
    }

    fun onCommandInputChanged(text: String) {
        _uiState.update { it.copy(commandInput = text) }
    }

    fun submitTypedCommand() {
        val command = _uiState.value.commandInput.trim()
        if (command.isEmpty()) return
        _uiState.update { it.copy(commandInput = "") }
        executeVoiceCommand(command)
    }

    fun executeVoiceCommand(rawCommand: String) {
        val clean = rawCommand.trim()
        if (clean.isEmpty()) {
            _uiState.update { it.copy(phase = VoiceSessionPhase.IDLE) }
            return
        }

        _uiState.update {
            it.copy(
                phase = VoiceSessionPhase.PROCESSING,
                lastTranscript = clean,
                partialTranscript = "",
                errorText = null
            )
        }

        activeQueryJob?.cancel()
        activeQueryJob = viewModelScope.launch {
            val settings = _uiState.value.settings

            // Stage A: Fast deterministic local command execution (works offline too)
            val localExecution = voiceTaskExecutor.tryExecuteDirectCommand(clean)
            if (localExecution != null) {
                soundEffectsPlayer.playCompleteChime(settings.soundEffectsEnabled)
                recordInteraction(
                    transcript = clean,
                    reply = localExecution.spokenReply,
                    actionTitle = localExecution.actionTitle,
                    actionSucceeded = localExecution.succeeded
                )
                speakIfEnabled(localExecution.spokenReply)
                runCatching { usageStatsRepository.recordVoiceCommand() }
                return@launch
            }

            runCatching { usageStatsRepository.recordVoiceCommand() }

            // Stage B: Natural-language understanding & tool routing via Gemini
            val userMsg = ChatMessage(role = MessageRole.USER, content = clean)
            geminiRepository.appendMessage(userMsg)
            val result = geminiRepository.generateReplyWithInstruction(
                conversationHistory = geminiRepository.messages.value,
                modelId = settings.selectedModelId,
                additionalInstruction = VoiceTaskExecutor.VOICE_AGENT_SYSTEM_ADDON
            )

            when (result) {
                is GeminiResult.Success -> {
                    val outcome = voiceTaskExecutor.processGeminiResponse(result.data.text)
                    geminiRepository.appendMessage(
                        ChatMessage(
                            role = MessageRole.MODEL,
                            content = outcome.spokenReply,
                            modelId = result.data.modelId
                        )
                    )
                    soundEffectsPlayer.playCompleteChime(settings.soundEffectsEnabled)
                    recordInteraction(
                        transcript = clean,
                        reply = outcome.spokenReply,
                        actionTitle = outcome.actionTitle,
                        actionSucceeded = outcome.succeeded
                    )
                    speakIfEnabled(outcome.spokenReply)
                }
                is GeminiResult.Failure -> {
                    val friendly = when (result.error) {
                        is AppError.MissingApiKey ->
                            "Local device tasks (notes, reminders, math, telemetry, opening apps) work offline anytime. Add your Gemini API key in Settings for conversational AI replies."
                        is AppError.NoInternet ->
                            "No internet connection detected. Offline voice tasks still work—reconnect for Gemini AI replies."
                        else -> ErrorHandler.safeDetail(result.error.technicalDetail)
                            ?: "Unable to reach Gemini right now. Please try again."
                    }
                    _uiState.update {
                        it.copy(
                            phase = VoiceSessionPhase.ERROR,
                            lastReply = friendly,
                            lastActionBadge = null,
                            errorText = friendly
                        )
                    }
                }
            }
        }
    }

    fun deleteNote(id: String) {
        notesStore.deleteNote(id)
    }

    fun toggleReminder(id: String) {
        remindersStore.toggleCompleted(id)
    }

    fun deleteReminder(id: String) {
        remindersStore.deleteReminder(id)
    }

    fun setLanguage(language: AssistantLanguage) {
        viewModelScope.launch {
            settingsRepository.setLanguage(language)
        }
    }

    fun setSpeechSpeed(speed: Float) {
        viewModelScope.launch {
            settingsRepository.setSpeechSpeed(speed)
        }
    }

    fun setAutoSpeak(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAutoSpeakReplies(enabled)
        }
    }

    private fun recordInteraction(
        transcript: String,
        reply: String,
        actionTitle: String?,
        actionSucceeded: Boolean
    ) {
        _uiState.update { state ->
            state.copy(
                lastTranscript = transcript,
                lastReply = reply,
                lastActionBadge = actionTitle,
                lastActionSucceeded = actionSucceeded,
                history = (listOf(
                    VoiceInteractionEntry(
                        userTranscript = transcript,
                        assistantReply = reply,
                        executedActionTitle = actionTitle,
                        executedActionSucceeded = actionSucceeded
                    )
                ) + state.history).take(20)
            )
        }
    }

    private fun speakIfEnabled(text: String) {
        val settings = _uiState.value.settings
        if (settings.autoSpeakReplies) {
            ttsController.speak(
                rawText = text,
                language = settings.language,
                speechSpeed = settings.speechSpeed
            )
        } else {
            _uiState.update { it.copy(phase = VoiceSessionPhase.IDLE) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        speechController.destroy()
        ttsController.stop()
    }

    companion object {
        fun provideFactory(
            speechController: SpeechRecognizerController,
            ttsController: TextToSpeechController,
            soundEffectsPlayer: SoundEffectsPlayer,
            voiceTaskExecutor: VoiceTaskExecutor,
            notesStore: LocalNotesStore,
            remindersStore: LocalRemindersStore,
            geminiRepository: GeminiRepository,
            settingsRepository: SettingsRepository,
            usageStatsRepository: UsageStatsRepository,
            connectivityMonitor: NetworkConnectivityMonitor
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return VoiceAssistantViewModel(
                    speechController = speechController,
                    ttsController = ttsController,
                    soundEffectsPlayer = soundEffectsPlayer,
                    voiceTaskExecutor = voiceTaskExecutor,
                    notesStore = notesStore,
                    remindersStore = remindersStore,
                    geminiRepository = geminiRepository,
                    settingsRepository = settingsRepository,
                    usageStatsRepository = usageStatsRepository,
                    connectivityMonitor = connectivityMonitor
                ) as T
            }
        }
    }
}
