package com.example.feature.voice

import android.content.Intent
import android.speech.SpeechRecognizer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ai.AaryoPersonality
import com.example.core.config.AiPersonalityMode
import com.example.core.config.AssistantLanguage
import com.example.core.config.UserSettings
import com.example.core.error.AppError
import com.example.core.error.ErrorHandler
import com.example.core.network.NetworkConnectivityMonitor
import com.example.data.local.AuthSessionStore
import com.example.data.local.LocalNote
import com.example.data.local.LocalNotesStore
import com.example.data.local.LocalReminder
import com.example.data.local.LocalRemindersStore
import com.example.database.UsageStatsRepository
import com.example.device.DeviceController
import com.example.domain.model.ChatMessage
import com.example.domain.model.GeminiResult
import com.example.domain.model.MessageRole
import com.example.domain.repository.GeminiRepository
import com.example.domain.repository.SettingsRepository
import com.example.voice.SoundEffectsPlayer
import com.example.voice.SpeechRecognizerController
import com.example.voice.TextToSpeechController
import com.example.voice.VoiceTaskExecutor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class VoiceSessionPhase {
    IDLE,
    STANDBY,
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
    val hasMicPermission: Boolean = false,
    val isMicMuted: Boolean = false,
    val wakeWordDetected: Boolean = false,
    val awaitingFollowUpCommand: Boolean = false,
    val isOnline: Boolean = true,
    val settings: UserSettings = UserSettings(),
    val userCallSign: String = "Sir",
    val batteryLabel: String = "--%",
    val networkLabel: String = "Online",
    val liveClockLabel: String = "",
    val audioLevel: Float = 0f,
    val partialTranscript: String = "",
    val commandInput: String = "",
    val lastTranscript: String = "",
    val lastReply: String = "Aaru Voice Core online. Say \"Hey Aaru\", or speak any command directly.",
    val lastActionBadge: String? = null,
    val lastActionSucceeded: Boolean = true,
    val errorText: String? = null,
    val showVoicePopupFallback: Boolean = false,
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
    private val connectivityMonitor: NetworkConnectivityMonitor,
    private val authSessionStore: AuthSessionStore? = null,
    private val deviceController: DeviceController? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        VoiceAssistantUiState(isSpeechAvailable = speechController.isRecognitionAvailable())
    )
    val uiState: StateFlow<VoiceAssistantUiState> = _uiState.asStateFlow()

    private var activeQueryJob: Job? = null
    private var restartLoopJob: Job? = null
    private var isScreenVisible: Boolean = false
    private var wasSpeaking: Boolean = false
    private var consecutiveBusyCount: Int = 0
    private var consecutiveDisconnectCount: Int = 0
    private var useDefaultLocaleFallback: Boolean = false

    init {
        viewModelScope.launch {
            settingsRepository.userSettings.collect { settings ->
                val wasBackgroundWakeWordEnabled = _uiState.value.settings.backgroundWakeWordEnabled
                _uiState.update { it.copy(settings = settings) }
                if (settings.backgroundWakeWordEnabled) {
                    restartLoopJob?.cancel()
                    speechController.cancel()
                    _uiState.update { state ->
                        state.copy(
                            phase = if (state.phase == VoiceSessionPhase.STANDBY || state.phase == VoiceSessionPhase.LISTENING) {
                                VoiceSessionPhase.IDLE
                            } else state.phase,
                            partialTranscript = "",
                            wakeWordDetected = false
                        )
                    }
                } else if (
                    wasBackgroundWakeWordEnabled &&
                    isScreenVisible &&
                    _uiState.value.hasMicPermission &&
                    !_uiState.value.isMicMuted &&
                    settings.handsFreeWakeWordEnabled &&
                    _uiState.value.isSpeechAvailable &&
                    _uiState.value.phase == VoiceSessionPhase.IDLE
                ) {
                    startStandbyListening(clearFollowUp = true)
                } else if (isScreenVisible && _uiState.value.hasMicPermission && !settings.handsFreeWakeWordEnabled) {
                    if (_uiState.value.phase == VoiceSessionPhase.STANDBY) pauseLiveMic()
                }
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
                val finishedSpeaking = wasSpeaking && !speaking
                wasSpeaking = speaking
                _uiState.update { current ->
                    val nextPhase = when {
                        speaking -> VoiceSessionPhase.SPEAKING
                        current.phase == VoiceSessionPhase.SPEAKING -> VoiceSessionPhase.IDLE
                        else -> current.phase
                    }
                    current.copy(phase = nextPhase)
                }
                if (finishedSpeaking) {
                    scheduleNextHandsFreeCycle(delayMs = 350L)
                }
            }
        }
        authSessionStore?.let { store ->
            viewModelScope.launch {
                store.sessionState.collect { session ->
                    val sign = session.currentUser?.callSign?.takeIf { it.isNotBlank() } ?: "Sir"
                    _uiState.update { it.copy(userCallSign = sign) }
                }
            }
        }
        refreshHudTelemetry()
    }

    fun refreshHudTelemetry() {
        val clock = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
        val telemetry = deviceController?.readTelemetry()
        val battery = if (telemetry != null && telemetry.battery.levelPercent >= 0) {
            "${telemetry.battery.levelPercent}%${if (telemetry.battery.isCharging) " ⚡" else ""}"
        } else {
            "--%"
        }
        val net = telemetry?.networkLabel ?: if (_uiState.value.isOnline) "Connected" else "Offline"
        _uiState.update {
            it.copy(
                liveClockLabel = clock,
                batteryLabel = battery,
                networkLabel = net
            )
        }
    }

    /**
     * Connects live foreground microphone loop to the Voice screen lifecycle so mic is
     * strictly active while the user is visibly in a session (Google Play & privacy compliant).
     */
    fun onScreenVisibilityChanged(visible: Boolean, hasMicPermission: Boolean) {
        isScreenVisible = visible
        _uiState.update { it.copy(hasMicPermission = hasMicPermission) }
        if (!visible) {
            restartLoopJob?.cancel()
            speechController.cancel()
            _uiState.update { current ->
                val nextPhase = if (current.phase == VoiceSessionPhase.STANDBY || current.phase == VoiceSessionPhase.LISTENING) {
                    VoiceSessionPhase.IDLE
                } else {
                    current.phase
                }
                current.copy(phase = nextPhase, wakeWordDetected = false, partialTranscript = "")
            }
            return
        }

        refreshHudTelemetry()
        if (hasMicPermission &&
            !_uiState.value.isMicMuted &&
            _uiState.value.settings.handsFreeWakeWordEnabled &&
            !_uiState.value.settings.backgroundWakeWordEnabled &&
            _uiState.value.isSpeechAvailable &&
            _uiState.value.phase == VoiceSessionPhase.IDLE
        ) {
            startStandbyListening(clearFollowUp = true)
        }
    }

    fun onMicPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasMicPermission = granted, errorText = null) }
        if (granted && !_uiState.value.settings.backgroundWakeWordEnabled && _uiState.value.isSpeechAvailable) {
            _uiState.update { it.copy(isMicMuted = false) }
            startStandbyListening(clearFollowUp = true)
        }
    }

    fun toggleLiveMic() {
        val current = _uiState.value
        when (current.phase) {
            VoiceSessionPhase.SPEAKING -> {
                // Barge-in like Gemini Live: interrupt reply and listen immediately
                ttsController.stop()
                startActiveCommandListening()
            }
            VoiceSessionPhase.STANDBY, VoiceSessionPhase.LISTENING -> {
                pauseLiveMic()
            }
            VoiceSessionPhase.PROCESSING -> Unit
            VoiceSessionPhase.IDLE, VoiceSessionPhase.ERROR -> {
                consecutiveBusyCount = 0
                consecutiveDisconnectCount = 0
                useDefaultLocaleFallback = false
                _uiState.update {
                    it.copy(
                        isMicMuted = false,
                        errorText = null,
                        showVoicePopupFallback = false
                    )
                }
                if (current.settings.handsFreeWakeWordEnabled) {
                    startStandbyListening(clearFollowUp = true)
                } else {
                    startActiveCommandListening()
                }
            }
        }
    }

    fun pauseLiveMic() {
        restartLoopJob?.cancel()
        speechController.cancel()
        ttsController.stop()
        _uiState.update {
            it.copy(
                phase = VoiceSessionPhase.IDLE,
                isMicMuted = true,
                wakeWordDetected = false,
                awaitingFollowUpCommand = false,
                partialTranscript = ""
            )
        }
    }

    fun resumeLiveMic() {
        consecutiveBusyCount = 0
        consecutiveDisconnectCount = 0
        useDefaultLocaleFallback = false
        _uiState.update {
            it.copy(
                isMicMuted = false,
                errorText = null,
                showVoicePopupFallback = false
            )
        }
        if (_uiState.value.settings.handsFreeWakeWordEnabled) {
            startStandbyListening(clearFollowUp = true)
        } else {
            startActiveCommandListening()
        }
    }

    fun startListening() {
        consecutiveBusyCount = 0
        consecutiveDisconnectCount = 0
        useDefaultLocaleFallback = false
        startActiveCommandListening()
    }

    fun cancelListening() {
        restartLoopJob?.cancel()
        speechController.cancel()
        activeQueryJob?.cancel()
        _uiState.update {
            it.copy(
                phase = VoiceSessionPhase.IDLE,
                wakeWordDetected = false,
                awaitingFollowUpCommand = false,
                partialTranscript = ""
            )
        }
    }

    fun stopSpeaking() {
        ttsController.stop()
        _uiState.update { it.copy(phase = VoiceSessionPhase.IDLE) }
        scheduleNextHandsFreeCycle(delayMs = 300L)
    }

    private fun startStandbyListening(clearFollowUp: Boolean) {
        if (!_uiState.value.isSpeechAvailable) {
            _uiState.update {
                it.copy(
                    phase = VoiceSessionPhase.ERROR,
                    showVoicePopupFallback = true,
                    errorText = "Live speech service unavailable on this device. Tap 'Use Voice Popup' to speak."
                )
            }
            return
        }
        restartLoopJob?.cancel()
        val settings = _uiState.value.settings
        _uiState.update {
            it.copy(
                phase = if (!clearFollowUp && it.awaitingFollowUpCommand) VoiceSessionPhase.LISTENING else VoiceSessionPhase.STANDBY,
                awaitingFollowUpCommand = if (clearFollowUp) false else it.awaitingFollowUpCommand,
                wakeWordDetected = false,
                errorText = null,
                partialTranscript = ""
            )
        }
        launchRecognizerSession(settings.language)
    }

    private fun startActiveCommandListening() {
        if (!_uiState.value.isSpeechAvailable) {
            _uiState.update {
                it.copy(
                    phase = VoiceSessionPhase.ERROR,
                    showVoicePopupFallback = true,
                    errorText = "Live speech service unavailable on this device. Tap 'Use Voice Popup' to speak."
                )
            }
            return
        }
        restartLoopJob?.cancel()
        ttsController.stop()
        val settings = _uiState.value.settings
        soundEffectsPlayer.playActivateChime(settings.soundEffectsEnabled)
        _uiState.update {
            it.copy(
                phase = VoiceSessionPhase.LISTENING,
                isMicMuted = false,
                awaitingFollowUpCommand = true,
                wakeWordDetected = true,
                errorText = null,
                showVoicePopupFallback = false,
                partialTranscript = ""
            )
        }
        launchRecognizerSession(settings.language)
    }

    private fun launchRecognizerSession(language: AssistantLanguage) {
        speechController.startListening(
            language = language,
            useDefaultLocaleFallback = useDefaultLocaleFallback,
            onPartialResult = { partial ->
                if (_uiState.value.phase == VoiceSessionPhase.STANDBY &&
                    AaryoPersonality.containsWakeWord(partial)
                ) {
                    _uiState.update {
                        it.copy(
                            phase = VoiceSessionPhase.LISTENING,
                            wakeWordDetected = true
                        )
                    }
                }
            },
            onFinalResult = { transcript ->
                consecutiveBusyCount = 0
                consecutiveDisconnectCount = 0
                useDefaultLocaleFallback = false
                _uiState.update { it.copy(showVoicePopupFallback = false, errorText = null) }
                handleRecognizedTranscript(transcript)
            },
            onError = { errorCode, message ->
                handleRecognizerError(errorCode, message)
            }
        )
    }

    fun createVoicePopupIntent(): Intent =
        speechController.buildSystemVoicePopupIntent(_uiState.value.settings.language)

    fun handleSystemVoicePopupResult(transcript: String) {
        val clean = transcript.trim()
        if (clean.isEmpty()) return
        consecutiveBusyCount = 0
        consecutiveDisconnectCount = 0
        useDefaultLocaleFallback = false
        _uiState.update {
            it.copy(
                errorText = null,
                showVoicePopupFallback = false,
                wakeWordDetected = true
            )
        }
        val stripped = AaryoPersonality.stripWakeWord(clean)
        if (AaryoPersonality.containsWakeWord(clean) &&
            (stripped.isBlank() || AaryoPersonality.isHelloAaryoGreeting(clean))
        ) {
            soundEffectsPlayer.playActivateChime(_uiState.value.settings.soundEffectsEnabled)
            val greetingReply = "At your service, ${_uiState.value.userCallSign}. I'm listening."
            _uiState.update {
                it.copy(
                    phase = VoiceSessionPhase.IDLE,
                    awaitingFollowUpCommand = true,
                    lastTranscript = clean,
                    lastReply = greetingReply,
                    lastActionBadge = "Aaru Active",
                    lastActionSucceeded = true
                )
            }
            speakIfEnabled(greetingReply, keepFollowUpOpen = true)
        } else {
            executeVoiceCommand(stripped.ifBlank { clean })
        }
    }

    /**
     * Handles final STT speech results in both "Hello Aaryo" Standby and Active Follow-Up modes.
     */
    fun handleRecognizedTranscript(transcript: String) {
        val clean = transcript.trim()
        if (clean.isEmpty()) {
            scheduleNextHandsFreeCycle(delayMs = 300L)
            return
        }

        val current = _uiState.value
        val directWakeEnabled = current.settings.handsFreeWakeWordEnabled
        val hasWakeWord = AaryoPersonality.containsWakeWord(clean)

        if (!current.awaitingFollowUpCommand && directWakeEnabled) {
            // The Voice screen is already an explicit, foreground microphone session.
            // Accept normal speech without requiring the optional wake phrase.
            if (!hasWakeWord) {
                _uiState.update {
                    it.copy(
                        wakeWordDetected = true,
                        partialTranscript = "",
                        errorText = null
                    )
                }
                executeVoiceCommand(clean)
                return
            }

            val trailingCommand = AaryoPersonality.stripWakeWord(clean)
            if (trailingCommand.isBlank() || AaryoPersonality.isHelloAaryoGreeting(clean)) {
                soundEffectsPlayer.playActivateChime(current.settings.soundEffectsEnabled)
                val greetingReply = "At your service, ${current.userCallSign}. I'm listening."
                _uiState.update {
                    it.copy(
                        awaitingFollowUpCommand = true,
                        wakeWordDetected = true,
                        lastTranscript = clean,
                        lastReply = greetingReply,
                        lastActionBadge = "Aaru Active",
                        lastActionSucceeded = true,
                        partialTranscript = "",
                        errorText = null
                    )
                }
                speakIfEnabled(greetingReply, keepFollowUpOpen = true)
                return
            }

            soundEffectsPlayer.playActivateChime(current.settings.soundEffectsEnabled)
            _uiState.update { it.copy(awaitingFollowUpCommand = false, wakeWordDetected = true) }
            executeVoiceCommand(trailingCommand)
            return
        }

        val effectiveCommand = if (hasWakeWord) {
            AaryoPersonality.stripWakeWord(clean).ifBlank { clean }
        } else {
            clean
        }
        _uiState.update { it.copy(awaitingFollowUpCommand = false, wakeWordDetected = true) }
        executeVoiceCommand(effectiveCommand)
    }

    internal fun handleRecognizerError(errorCode: Int, message: String) {
        val current = _uiState.value
        val canLoop = isScreenVisible &&
            current.hasMicPermission &&
            !current.isMicMuted &&
            current.isSpeechAvailable &&
            current.settings.handsFreeWakeWordEnabled

        when (errorCode) {
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                consecutiveBusyCount = 0
                consecutiveDisconnectCount = 0
                if (canLoop) {
                    _uiState.update { it.copy(awaitingFollowUpCommand = false, wakeWordDetected = false) }
                    scheduleNextHandsFreeCycle(delayMs = 650L)
                } else {
                    _uiState.update {
                        it.copy(
                            phase = if (current.awaitingFollowUpCommand) VoiceSessionPhase.ERROR else VoiceSessionPhase.IDLE,
                            awaitingFollowUpCommand = false,
                            errorText = if (current.awaitingFollowUpCommand) message else null
                        )
                    }
                }
            }
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                consecutiveBusyCount += 1
                if (canLoop && consecutiveBusyCount <= 4) {
                    scheduleNextHandsFreeCycle(delayMs = 900L * consecutiveBusyCount)
                } else {
                    _uiState.update {
                        it.copy(
                            phase = VoiceSessionPhase.ERROR,
                            errorText = message,
                            showVoicePopupFallback = true
                        )
                    }
                }
            }
            SpeechRecognizerController.ERROR_TOO_MANY_REQUESTS -> {
                speechController.resetRecognizer()
                consecutiveBusyCount += 1
                if (canLoop && consecutiveBusyCount <= 3) {
                    scheduleNextHandsFreeCycle(delayMs = 2500L * consecutiveBusyCount)
                } else {
                    _uiState.update {
                        it.copy(
                            phase = VoiceSessionPhase.ERROR,
                            awaitingFollowUpCommand = false,
                            errorText = message,
                            showVoicePopupFallback = true
                        )
                    }
                }
            }
            SpeechRecognizerController.ERROR_SERVER_DISCONNECTED -> {
                speechController.resetRecognizer()
                consecutiveDisconnectCount += 1
                if (canLoop && consecutiveDisconnectCount <= 3) {
                    scheduleNextHandsFreeCycle(delayMs = 1200L * consecutiveDisconnectCount)
                } else if (!canLoop &&
                    isScreenVisible &&
                    current.hasMicPermission &&
                    !current.isMicMuted &&
                    current.isSpeechAvailable &&
                    consecutiveDisconnectCount == 1
                ) {
                    scheduleSingleActiveRetry(delayMs = 1200L)
                } else {
                    _uiState.update {
                        it.copy(
                            phase = VoiceSessionPhase.ERROR,
                            awaitingFollowUpCommand = false,
                            errorText = message,
                            showVoicePopupFallback = true
                        )
                    }
                }
            }
            SpeechRecognizerController.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizerController.ERROR_LANGUAGE_UNAVAILABLE -> {
                if (!useDefaultLocaleFallback &&
                    isScreenVisible &&
                    current.hasMicPermission &&
                    !current.isMicMuted &&
                    current.isSpeechAvailable
                ) {
                    useDefaultLocaleFallback = true
                    if (canLoop) {
                        scheduleNextHandsFreeCycle(delayMs = 500L)
                    } else {
                        scheduleSingleActiveRetry(delayMs = 500L)
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            phase = VoiceSessionPhase.ERROR,
                            awaitingFollowUpCommand = false,
                            errorText = message,
                            showVoicePopupFallback = true
                        )
                    }
                }
            }
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                consecutiveBusyCount += 1
                if (canLoop && consecutiveBusyCount <= 2) {
                    scheduleNextHandsFreeCycle(delayMs = 1500L)
                } else {
                    _uiState.update {
                        it.copy(
                            phase = VoiceSessionPhase.ERROR,
                            errorText = message,
                            showVoicePopupFallback = true
                        )
                    }
                }
            }
            SpeechRecognizer.ERROR_CLIENT -> {
                if (current.phase == VoiceSessionPhase.STANDBY || current.phase == VoiceSessionPhase.LISTENING) {
                    _uiState.update { it.copy(phase = VoiceSessionPhase.IDLE) }
                }
            }
            else -> {
                _uiState.update {
                    it.copy(
                        phase = VoiceSessionPhase.ERROR,
                        awaitingFollowUpCommand = false,
                        errorText = message,
                        showVoicePopupFallback = true
                    )
                }
            }
        }
    }

    private fun scheduleSingleActiveRetry(delayMs: Long) {
        restartLoopJob?.cancel()
        restartLoopJob = viewModelScope.launch {
            delay(delayMs)
            val latest = _uiState.value
            if (isScreenVisible &&
                latest.hasMicPermission &&
                !latest.isMicMuted &&
                latest.isSpeechAvailable &&
                latest.phase != VoiceSessionPhase.PROCESSING &&
                latest.phase != VoiceSessionPhase.SPEAKING
            ) {
                startActiveCommandListening()
            }
        }
    }

    private fun scheduleNextHandsFreeCycle(delayMs: Long) {
        val current = _uiState.value
        if (!isScreenVisible ||
            !current.hasMicPermission ||
            current.isMicMuted ||
            !current.settings.handsFreeWakeWordEnabled ||
            !current.isSpeechAvailable ||
            current.phase == VoiceSessionPhase.PROCESSING ||
            current.phase == VoiceSessionPhase.SPEAKING
        ) {
            return
        }
        restartLoopJob?.cancel()
        restartLoopJob = viewModelScope.launch {
            delay(delayMs)
            val latest = _uiState.value
            if (isScreenVisible &&
                latest.hasMicPermission &&
                !latest.isMicMuted &&
                latest.settings.handsFreeWakeWordEnabled &&
                latest.phase != VoiceSessionPhase.PROCESSING &&
                latest.phase != VoiceSessionPhase.SPEAKING
            ) {
                startStandbyListening(clearFollowUp = !latest.awaitingFollowUpCommand)
            }
        }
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

    fun runDailyBriefing() {
        executeVoiceCommand("Daily briefing")
    }

    fun replayReply(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val settings = _uiState.value.settings
        ttsController.speak(
            rawText = clean,
            language = settings.language,
            speechSpeed = settings.speechSpeed
        )
    }

    fun clearHistory() {
        _uiState.update { it.copy(history = emptyList()) }
    }

    fun executeVoiceCommand(rawCommand: String) {
        val clean = rawCommand.trim()
        if (clean.isEmpty()) {
            _uiState.update { it.copy(phase = VoiceSessionPhase.IDLE) }
            return
        }

        refreshHudTelemetry()
        restartLoopJob?.cancel()
        speechController.stopListening()
        _uiState.update {
            it.copy(
                phase = VoiceSessionPhase.PROCESSING,
                lastTranscript = clean,
                partialTranscript = "",
                wakeWordDetected = false,
                awaitingFollowUpCommand = false,
                errorText = null
            )
        }

        activeQueryJob?.cancel()
        activeQueryJob = viewModelScope.launch {
            try {
                val settings = _uiState.value.settings
                val callSign = _uiState.value.userCallSign
                val localExecution = voiceTaskExecutor.tryExecuteDirectCommand(clean, callSign)
                if (localExecution != null) {
                    soundEffectsPlayer.playCompleteChime(settings.soundEffectsEnabled)
                    recordInteraction(clean, localExecution.spokenReply, localExecution.actionTitle, localExecution.succeeded)
                    speakIfEnabled(localExecution.spokenReply, keepFollowUpOpen = false)
                    runCatching { usageStatsRepository.recordVoiceCommand() }
                    return@launch
                }

                runCatching { usageStatsRepository.recordVoiceCommand() }
                val userMsg = ChatMessage(role = MessageRole.USER, content = clean)
                geminiRepository.appendMessage(userMsg)
                val result = geminiRepository.generateReplyWithInstruction(
                    conversationHistory = geminiRepository.messages.value,
                    modelId = settings.selectedModelId,
                    additionalInstruction = VoiceTaskExecutor.VOICE_AGENT_SYSTEM_ADDON
                )

                when (result) {
                    is GeminiResult.Success -> {
                        val outcome = voiceTaskExecutor.processGeminiResponse(result.data.text, callSign)
                        geminiRepository.appendMessage(
                            ChatMessage(role = MessageRole.MODEL, content = outcome.spokenReply, modelId = result.data.modelId)
                        )
                        soundEffectsPlayer.playCompleteChime(settings.soundEffectsEnabled)
                        recordInteraction(clean, outcome.spokenReply, outcome.actionTitle, outcome.succeeded)
                        speakIfEnabled(outcome.spokenReply, keepFollowUpOpen = false)
                    }
                    is GeminiResult.Failure -> {
                        soundEffectsPlayer.playErrorChime(settings.soundEffectsEnabled)
                        val friendly = when (result.error) {
                            is AppError.MissingApiKey ->
                                "Local phone controls work offline anytime, $callSign. Add your Gemini API key in Settings for AI replies."
                            is AppError.NoInternet ->
                                "No internet connection detected, $callSign. Offline phone controls still work—reconnect for Gemini AI replies."
                            else -> ErrorHandler.safeDetail(result.error.technicalDetail)
                                ?: "Unable to reach Gemini right now. Please try again."
                        }
                        _uiState.update {
                            it.copy(phase = VoiceSessionPhase.ERROR, lastReply = friendly, lastActionBadge = null, errorText = friendly)
                        }
                        scheduleNextHandsFreeCycle(delayMs = 1500L)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                soundEffectsPlayer.playErrorChime(_uiState.value.settings.soundEffectsEnabled)
                val detail = exception.message?.take(120) ?: "unexpected error"
                val friendly = "Aaru could not complete that request. Please try again. ($detail)"
                _uiState.update {
                    it.copy(phase = VoiceSessionPhase.ERROR, lastReply = friendly, lastActionBadge = null, errorText = friendly)
                }
                scheduleNextHandsFreeCycle(delayMs = 1500L)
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

    fun setBackgroundWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                restartLoopJob?.cancel()
                speechController.cancel()
                _uiState.update { state ->
                    state.copy(
                        phase = if (state.phase == VoiceSessionPhase.STANDBY || state.phase == VoiceSessionPhase.LISTENING) {
                            VoiceSessionPhase.IDLE
                        } else state.phase,
                        partialTranscript = "",
                        wakeWordDetected = false
                    )
                }
            }
            settingsRepository.setBackgroundWakeWordEnabled(enabled)
        }
    }

    fun setHandsFreeWakeWord(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setHandsFreeWakeWordEnabled(enabled)
            if (!enabled) {
                pauseLiveMic()
            } else if (isScreenVisible && _uiState.value.hasMicPermission && !_uiState.value.settings.backgroundWakeWordEnabled) {
                _uiState.update { it.copy(isMicMuted = false) }
                startStandbyListening(clearFollowUp = true)
            }
        }
    }

    fun setSoundEffects(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setSoundEffectsEnabled(enabled)
        }
    }

    fun setPersonalityMode(mode: AiPersonalityMode) {
        viewModelScope.launch {
            settingsRepository.setPersonalityMode(mode)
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

    private fun speakIfEnabled(text: String, keepFollowUpOpen: Boolean) {
        val settings = _uiState.value.settings
        if (settings.autoSpeakReplies) {
            ttsController.speak(
                rawText = text,
                language = settings.language,
                speechSpeed = settings.speechSpeed
            )
        } else {
            _uiState.update {
                it.copy(
                    phase = if (keepFollowUpOpen) VoiceSessionPhase.LISTENING else VoiceSessionPhase.IDLE,
                    awaitingFollowUpCommand = keepFollowUpOpen
                )
            }
            scheduleNextHandsFreeCycle(delayMs = 250L)
        }
    }

    override fun onCleared() {
        super.onCleared()
        restartLoopJob?.cancel()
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
            connectivityMonitor: NetworkConnectivityMonitor,
            authSessionStore: AuthSessionStore? = null,
            deviceController: DeviceController? = null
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
                    connectivityMonitor = connectivityMonitor,
                    authSessionStore = authSessionStore,
                    deviceController = deviceController
                ) as T
            }
        }
    }
}
