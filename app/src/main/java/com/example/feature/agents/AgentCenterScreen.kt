package com.example.feature.agents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.designsystem.JarvisActionButton
import com.example.designsystem.JarvisGlassCard
import com.example.designsystem.JarvisLoadingAnimation
import com.example.designsystem.JarvisTopBar
import com.example.device.DeviceController
import com.example.ui.components.HudBackdrop
import com.example.ui.components.HudSectionHeader
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGemChatExtendedColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgentCenterScreen(
    viewModel: AgentCenterViewModel,
    deviceController: DeviceController
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val extended = LocalGemChatExtendedColors.current

    var showNoteDialog by remember { mutableStateOf(false) }
    var showReminderDialog by remember { mutableStateOf(false) }
    var showWebSearchDialog by remember { mutableStateOf(false) }

    HudBackdrop(
        modifier = Modifier
            .fillMaxSize()
            .testTag("agent_center_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            JarvisTopBar(
                title = "AI Agent Center",
                subtitle = "PERMITTED TOOLS & TASK EXECUTION",
                actions = {
                    IconButton(
                        onClick = { viewModel.refreshDeviceTelemetry() },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh telemetry")
                    }
                }
            )

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxSize()
                        .testTag("agent_center_list"),
                    contentPadding = PaddingValues(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // AI Task Planner
                    item {
                        HudSectionHeader(index = "01", title = "AI TASK PLANNER")
                        Spacer(modifier = Modifier.height(8.dp))
                        JarvisGlassCard(accentBorder = true) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = uiState.taskPrompt,
                                    onValueChange = viewModel::onTaskPromptChanged,
                                    label = { Text("Describe a goal for Aaryo to plan") },
                                    placeholder = { Text("e.g. Prepare my Android interview study plan") },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("agent_task_input")
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    JarvisActionButton(
                                        text = if (uiState.isPlanning) "Planning…" else "Generate Plan",
                                        icon = Icons.Rounded.PlayArrow,
                                        enabled = !uiState.isPlanning && uiState.taskPrompt.isNotBlank(),
                                        onClick = { viewModel.runAiTaskPlan() },
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (uiState.isPlanning) {
                                        JarvisActionButton(
                                            text = "Cancel",
                                            icon = Icons.Rounded.Close,
                                            outlined = true,
                                            onClick = { viewModel.cancelPlanning() }
                                        )
                                    }
                                }
                                if (uiState.isPlanning) {
                                    JarvisLoadingAnimation(label = "SYNTHESIZING STEP PLAN…")
                                }
                                uiState.activePlanOutput?.let { plan ->
                                    Text(
                                        text = plan,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                uiState.statusMessage?.let { msg ->
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    // Device Telemetry
                    item {
                        HudSectionHeader(index = "02", title = "DEVICE TELEMETRY")
                        Spacer(modifier = Modifier.height(8.dp))
                        JarvisGlassCard {
                            val t = uiState.telemetry
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (t != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.BatteryChargingFull,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "${t.deviceName} • Android ${t.androidVersion}",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                    }
                                    Text(
                                        text = "Battery: ${if (t.battery.levelPercent >= 0) "${t.battery.levelPercent}%" else "N/A"} (${t.battery.healthLabel}) • Network: ${t.networkLabel}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = String.format(
                                            Locale.US,
                                            "RAM: %d / %d MB free • Storage: %.1f / %.1f GB free",
                                            t.availableRamMb,
                                            t.totalRamMb,
                                            t.freeStorageGb,
                                            t.totalStorageGb
                                        ),
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    // System Actions (Explicit Confirmation)
                    item {
                        HudSectionHeader(index = "03", title = "PERMITTED SYSTEM TOOLS")
                        Spacer(modifier = Modifier.height(8.dp))
                        JarvisGlassCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "External system actions require your confirmation before launching.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AssistChip(
                                        onClick = {
                                            viewModel.requestExternalAction(
                                                label = "Android Settings",
                                                description = "Open the Android system settings screen."
                                            ) { deviceController.openAndroidSettings() }
                                        },
                                        label = { Text("Settings") },
                                        leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) }
                                    )
                                    AssistChip(
                                        onClick = {
                                            viewModel.requestExternalAction(
                                                label = "Clock Alarms",
                                                description = "Open the system Clock alarms screen."
                                            ) { deviceController.openClockAlarms() }
                                        },
                                        label = { Text("Alarms") },
                                        leadingIcon = { Icon(Icons.Rounded.Alarm, contentDescription = null) }
                                    )
                                    AssistChip(
                                        onClick = { showWebSearchDialog = true },
                                        label = { Text("Web Search") },
                                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) }
                                    )
                                    AssistChip(
                                        onClick = {
                                            viewModel.requestExternalAction(
                                                label = "Calendar Event",
                                                description = "Open Calendar to insert an Aaryo AI event."
                                            ) { deviceController.openCalendarReminder("Aaryo AI Task") }
                                        },
                                        label = { Text("Calendar") },
                                        leadingIcon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null) }
                                    )
                                    AssistChip(
                                        onClick = { showNoteDialog = true },
                                        label = { Text("New Note") },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.NoteAdd, contentDescription = null) }
                                    )
                                    AssistChip(
                                        onClick = { showReminderDialog = true },
                                        label = { Text("New Reminder") },
                                        leadingIcon = { Icon(Icons.Rounded.Alarm, contentDescription = null) }
                                    )
                                }
                            }
                        }
                    }

                    // Expression Evaluator
                    item {
                        JarvisGlassCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.Calculate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text("Quick Expression Evaluator", style = MaterialTheme.typography.titleSmall)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = uiState.mathInput,
                                        onValueChange = viewModel::onMathInputChanged,
                                        label = { Text("e.g. (24 * 7) + 12") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("agent_math_input")
                                    )
                                    JarvisActionButton(
                                        text = "Eval",
                                        onClick = { viewModel.evaluateMath() },
                                        modifier = Modifier.testTag("agent_math_eval_button")
                                    )
                                }
                                uiState.mathResult?.let { res ->
                                    Text(
                                        text = "Result: $res",
                                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = extended.statusConnected,
                                        modifier = Modifier.testTag("agent_math_result")
                                    )
                                }
                            }
                        }
                    }

                    // Local Notes & Reminders
                    if (uiState.notes.isNotEmpty() || uiState.reminders.isNotEmpty()) {
                        item {
                            HudSectionHeader(index = "04", title = "LOCAL WORKSPACE")
                        }
                        if (uiState.notes.isNotEmpty()) {
                            item {
                                JarvisGlassCard {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text("Saved Notes", style = MaterialTheme.typography.titleSmall)
                                        uiState.notes.take(5).forEach { note ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(note.title, style = MaterialTheme.typography.labelLarge)
                                                    if (note.content.isNotBlank()) {
                                                        Text(
                                                            note.content,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                                IconButton(onClick = { viewModel.deleteNote(note.id) }) {
                                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete note")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (uiState.reminders.isNotEmpty()) {
                            item {
                                JarvisGlassCard {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text("Local Reminders", style = MaterialTheme.typography.titleSmall)
                                        uiState.reminders.take(5).forEach { rem ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Checkbox(
                                                    checked = rem.isCompleted,
                                                    onCheckedChange = { viewModel.toggleReminder(rem.id) }
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = rem.title,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        textDecoration = if (rem.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                                                    )
                                                    if (rem.scheduleHint.isNotBlank()) {
                                                        Text(
                                                            text = rem.scheduleHint,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                                IconButton(onClick = { viewModel.deleteReminder(rem.id) }) {
                                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete reminder")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Installed Apps Quick Launch
                    if (uiState.launchableApps.isNotEmpty()) {
                        item {
                            HudSectionHeader(index = "05", title = "APP LAUNCHER")
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                uiState.launchableApps.take(10).forEach { app ->
                                    AssistChip(
                                        onClick = {
                                            viewModel.requestExternalAction(
                                                label = "Launch ${app.label}",
                                                description = "Open ${app.label} (${app.packageName})?"
                                            ) { deviceController.launchInstalledApp(app.packageName) }
                                        },
                                        label = { Text(app.label) },
                                        leadingIcon = { Icon(Icons.Rounded.Apps, contentDescription = null) }
                                    )
                                }
                            }
                        }
                    }

                    // Execution History
                    if (uiState.taskLogs.isNotEmpty()) {
                        item {
                            HudSectionHeader(index = "06", title = "EXECUTION HISTORY")
                            Spacer(modifier = Modifier.height(8.dp))
                            JarvisGlassCard {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    uiState.taskLogs.take(6).forEach { log ->
                                        Column {
                                            Text(
                                                text = "[${log.status.name}] ${log.title}",
                                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                                color = when (log.status) {
                                                    AgentExecutionStatus.COMPLETED -> extended.statusConnected
                                                    AgentExecutionStatus.FAILED -> MaterialTheme.colorScheme.error
                                                    AgentExecutionStatus.CANCELLED -> extended.statusWarning
                                                }
                                            )
                                            Text(
                                                text = log.detail,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    uiState.pendingConfirmation?.let { pending ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissExternalAction() },
            title = { Text("Confirm System Action") },
            text = { Text(pending.description) },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmExternalAction() }) {
                    Text("Proceed")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissExternalAction() }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showNoteDialog) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            title = { Text("Save Local Note") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") })
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Content") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.saveNote(title, body)
                    showNoteDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showNoteDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showReminderDialog) {
        var title by remember { mutableStateOf("") }
        var hint by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReminderDialog = false },
            title = { Text("Create Local Reminder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Reminder") })
                    OutlinedTextField(value = hint, onValueChange = { hint = it }, label = { Text("Time / Note (optional)") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.addReminder(title, hint)
                    showReminderDialog = false
                }) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showReminderDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showWebSearchDialog) {
        var query by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showWebSearchDialog = false },
            title = { Text("Browser Web Search") },
            text = {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search query") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showWebSearchDialog = false
                    if (query.isNotBlank()) {
                        viewModel.requestExternalAction(
                            label = "Google Search: $query",
                            description = "Open your device browser to search Google for \"$query\"?"
                        ) { deviceController.openWebSearch(query) }
                    }
                }) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = { showWebSearchDialog = false }) { Text("Cancel") }
            }
        )
    }
}
