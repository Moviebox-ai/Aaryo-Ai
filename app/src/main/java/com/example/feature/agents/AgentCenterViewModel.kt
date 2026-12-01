package com.example.feature.agents

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.error.ErrorHandler
import com.example.data.local.LocalNote
import com.example.data.local.LocalNotesStore
import com.example.data.local.LocalReminder
import com.example.data.local.LocalRemindersStore
import com.example.database.UsageStatsRepository
import com.example.device.DeviceController
import com.example.device.DeviceTelemetry
import com.example.device.ExpressionEvaluator
import com.example.device.LaunchableAppInfo
import com.example.domain.model.ChatMessage
import com.example.domain.model.GeminiResult
import com.example.domain.model.MessageRole
import com.example.domain.repository.GeminiRepository
import com.example.domain.repository.SettingsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class AgentExecutionStatus {
    COMPLETED,
    FAILED,
    CANCELLED
}

data class AgentTaskLog(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val detail: String,
    val status: AgentExecutionStatus,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class PendingExternalAction(
    val label: String,
    val description: String,
    val execute: () -> Boolean
)

data class AgentCenterUiState(
    val telemetry: DeviceTelemetry? = null,
    val launchableApps: List<LaunchableAppInfo> = emptyList(),
    val notes: List<LocalNote> = emptyList(),
    val reminders: List<LocalReminder> = emptyList(),
    val mathInput: String = "",
    val mathResult: String? = null,
    val taskPrompt: String = "",
    val isPlanning: Boolean = false,
    val activePlanOutput: String? = null,
    val taskLogs: List<AgentTaskLog> = emptyList(),
    val pendingConfirmation: PendingExternalAction? = null,
    val statusMessage: String? = null
)

class AgentCenterViewModel(
    private val deviceController: DeviceController,
    private val notesStore: LocalNotesStore,
    private val remindersStore: LocalRemindersStore,
    private val geminiRepository: GeminiRepository,
    private val settingsRepository: SettingsRepository,
    private val usageStatsRepository: UsageStatsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AgentCenterUiState())
    val uiState: StateFlow<AgentCenterUiState> = _uiState.asStateFlow()

    private var activePlanJob: Job? = null

    init {
        refreshDeviceTelemetry()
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
    }

    fun refreshDeviceTelemetry() {
        val telemetry = deviceController.readTelemetry()
        val apps = deviceController.queryLaunchableApps(limit = 16)
        _uiState.update {
            it.copy(
                telemetry = telemetry,
                launchableApps = apps
            )
        }
    }

    fun onMathInputChanged(value: String) {
        _uiState.update { it.copy(mathInput = value) }
    }

    fun evaluateMath() {
        val expr = _uiState.value.mathInput.trim()
        if (expr.isEmpty()) return
        val formatted = ExpressionEvaluator.evaluate(expr).fold(
            onSuccess = { value ->
                appendLog("Math Evaluation", "$expr = $value", AgentExecutionStatus.COMPLETED)
                value
            },
            onFailure = { error ->
                val msg = error.message ?: "Invalid expression"
                appendLog("Math Evaluation", "$expr -> $msg", AgentExecutionStatus.FAILED)
                msg
            }
        )
        _uiState.update { it.copy(mathResult = formatted) }
    }

    fun onTaskPromptChanged(value: String) {
        _uiState.update { it.copy(taskPrompt = value) }
    }

    fun runAiTaskPlan() {
        val goal = _uiState.value.taskPrompt.trim()
        if (goal.isEmpty() || _uiState.value.isPlanning) return

        activePlanJob?.cancel()
        _uiState.update { it.copy(isPlanning = true, activePlanOutput = null, statusMessage = null) }

        activePlanJob = viewModelScope.launch {
            val settings = settingsRepository.userSettings.first()
            val prompt = """Create a concise, actionable step-by-step execution plan for the following user goal.
Do NOT claim any device action was already executed. List concrete steps clearly:
Goal: $goal"""
            val result = geminiRepository.generateReply(
                conversationHistory = listOf(ChatMessage(role = MessageRole.USER, content = prompt)),
                modelId = settings.selectedModelId
            )
            when (result) {
                is GeminiResult.Success -> {
                    usageStatsRepository.recordAgentAction()
                    appendLog("AI Task Plan", goal, AgentExecutionStatus.COMPLETED)
                    _uiState.update {
                        it.copy(
                            isPlanning = false,
                            activePlanOutput = result.data.text
                        )
                    }
                }
                is GeminiResult.Failure -> {
                    val detail = ErrorHandler.safeDetail(result.error.technicalDetail)
                        ?: "Configure your Gemini API key or check connectivity to plan tasks."
                    appendLog("AI Task Plan", detail, AgentExecutionStatus.FAILED)
                    _uiState.update {
                        it.copy(
                            isPlanning = false,
                            statusMessage = detail
                        )
                    }
                }
            }
        }
    }

    fun cancelPlanning() {
        activePlanJob?.cancel()
        activePlanJob = null
        appendLog("AI Task Plan", "Cancelled by operator", AgentExecutionStatus.CANCELLED)
        _uiState.update { it.copy(isPlanning = false) }
    }

    fun saveNote(title: String, content: String) {
        notesStore.saveNote(title, content)
        viewModelScope.launch { usageStatsRepository.recordAgentAction() }
        appendLog("Saved Local Note", title.ifBlank { "Untitled Note" }, AgentExecutionStatus.COMPLETED)
    }

    fun deleteNote(id: String) {
        notesStore.deleteNote(id)
    }

    fun addReminder(title: String, hint: String) {
        remindersStore.addReminder(title, hint)
        viewModelScope.launch { usageStatsRepository.recordAgentAction() }
        appendLog("Created Local Reminder", title, AgentExecutionStatus.COMPLETED)
    }

    fun toggleReminder(id: String) {
        remindersStore.toggleCompleted(id)
    }

    fun deleteReminder(id: String) {
        remindersStore.deleteReminder(id)
    }

    fun requestExternalAction(label: String, description: String, action: () -> Boolean) {
        _uiState.update {
            it.copy(
                pendingConfirmation = PendingExternalAction(
                    label = label,
                    description = description,
                    execute = action
                )
            )
        }
    }

    fun confirmExternalAction() {
        val pending = _uiState.value.pendingConfirmation ?: return
        _uiState.update { it.copy(pendingConfirmation = null) }
        val succeeded = pending.execute()
        viewModelScope.launch {
            if (succeeded) usageStatsRepository.recordAgentAction()
        }
        appendLog(
            title = pending.label,
            detail = if (succeeded) "Launched via Android system intent" else "No compatible handler found on device",
            status = if (succeeded) AgentExecutionStatus.COMPLETED else AgentExecutionStatus.FAILED
        )
        _uiState.update {
            it.copy(
                statusMessage = if (succeeded) "${pending.label} launched." else "Could not launch ${pending.label}."
            )
        }
    }

    fun dismissExternalAction() {
        _uiState.update { it.copy(pendingConfirmation = null) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun appendLog(title: String, detail: String, status: AgentExecutionStatus) {
        _uiState.update { state ->
            state.copy(
                taskLogs = (listOf(AgentTaskLog(title = title, detail = detail, status = status)) + state.taskLogs)
                    .take(20)
            )
        }
    }

    companion object {
        fun provideFactory(
            deviceController: DeviceController,
            notesStore: LocalNotesStore,
            remindersStore: LocalRemindersStore,
            geminiRepository: GeminiRepository,
            settingsRepository: SettingsRepository,
            usageStatsRepository: UsageStatsRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return AgentCenterViewModel(
                    deviceController = deviceController,
                    notesStore = notesStore,
                    remindersStore = remindersStore,
                    geminiRepository = geminiRepository,
                    settingsRepository = settingsRepository,
                    usageStatsRepository = usageStatsRepository
                ) as T
            }
        }
    }
}
