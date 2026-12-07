package com.example.feature.voice

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.config.AssistantLanguage
import com.example.designsystem.JarvisAIVisualizer
import com.example.designsystem.JarvisActionButton
import com.example.designsystem.JarvisGlassCard
import com.example.designsystem.JarvisStatusIndicator
import com.example.designsystem.JarvisTopBar
import com.example.designsystem.JarvisVoiceWaveform
import com.example.ui.components.AiCoreState
import com.example.ui.components.HudBackdrop
import com.example.ui.components.HudSectionHeader
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGemChatExtendedColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceAssistantScreen(
    viewModel: VoiceAssistantViewModel,
    onOpenChat: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val extended = LocalGemChatExtendedColors.current
    var permissionDenied by remember { mutableStateOf(false) }

    val checkMicPermission: () -> Boolean = remember(context) {
        {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionDenied = !granted
        viewModel.onMicPermissionResult(granted)
    }

    val voicePopupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val transcript = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                .orEmpty()
            if (transcript.isNotBlank()) {
                viewModel.handleSystemVoicePopupResult(transcript)
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.onScreenVisibilityChanged(visible = true, hasMicPermission = checkMicPermission())
                }
                Lifecycle.Event.ON_PAUSE -> {
                    viewModel.onScreenVisibilityChanged(visible = false, hasMicPermission = checkMicPermission())
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        // Compose can enter composition after the Activity has already resumed.
        // Lifecycle observers do not replay the current ON_RESUME event, so sync
        // the voice session immediately when the screen is already visible.
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.onScreenVisibilityChanged(
                visible = true,
                hasMicPermission = checkMicPermission()
            )
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.onScreenVisibilityChanged(visible = false, hasMicPermission = checkMicPermission())
        }
    }

    val coreState = when (uiState.phase) {
        VoiceSessionPhase.IDLE -> if (uiState.isOnline) AiCoreState.IDLE else AiCoreState.OFFLINE
        VoiceSessionPhase.STANDBY -> AiCoreState.LISTENING
        VoiceSessionPhase.LISTENING -> AiCoreState.LISTENING
        VoiceSessionPhase.PROCESSING -> AiCoreState.PROCESSING
        VoiceSessionPhase.SPEAKING -> AiCoreState.SPEAKING
        VoiceSessionPhase.ERROR -> AiCoreState.ERROR
    }

    val statusLabel = when (uiState.phase) {
        VoiceSessionPhase.IDLE -> when {
            !uiState.hasMicPermission -> "ALLOW MICROPHONE"
            uiState.isMicMuted -> "LIVE MIC MUTED"
            else -> "VOICE LISTENING PAUSED"
        }
        VoiceSessionPhase.STANDBY -> "MIC LIVE • SPEAK ANYTIME"
        VoiceSessionPhase.LISTENING -> "LISTENING • SPEAK NOW"
        VoiceSessionPhase.PROCESSING -> "EXECUTING VIA AARYO…"
        VoiceSessionPhase.SPEAKING -> "VOCALIZING REPLY…"
        VoiceSessionPhase.ERROR -> "ATTENTION REQUIRED"
    }

    val statusColor = when (uiState.phase) {
        VoiceSessionPhase.IDLE -> if (uiState.isMicMuted) extended.statusWarning else extended.statusConnected
        VoiceSessionPhase.STANDBY -> extended.hudGlowCyan
        VoiceSessionPhase.LISTENING -> MaterialTheme.colorScheme.primary
        VoiceSessionPhase.PROCESSING -> extended.hudElectricBlue
        VoiceSessionPhase.SPEAKING -> extended.statusConnected
        VoiceSessionPhase.ERROR -> MaterialTheme.colorScheme.error
    }

    val centerCoreLabel = when (uiState.phase) {
        VoiceSessionPhase.STANDBY -> "HELLO AARYO"
        VoiceSessionPhase.LISTENING -> "LISTENING"
        VoiceSessionPhase.PROCESSING -> "THINKING"
        VoiceSessionPhase.SPEAKING -> "SPEAKING"
        VoiceSessionPhase.IDLE -> if (uiState.isMicMuted) "MIC OFF" else "AARYO"
        VoiceSessionPhase.ERROR -> "RETRY"
    }

    val handleLiveMicAction = {
        if (checkMicPermission()) {
            permissionDenied = false
            // Permission state is synchronized by the lifecycle callback (or the
            // permission-result callback). Calling onMicPermissionResult(true) here
            // also starts listening, after which toggleLiveMic() immediately stops it.
            viewModel.toggleLiveMic()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    HudBackdrop(
        modifier = Modifier
            .fillMaxSize()
            .testTag("voice_assistant_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            JarvisTopBar(
                title = "Aaryo Voice Studio",
                subtitle = "LIVE VOICE ASSISTANT • SPEAK NATURALLY"
            )

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxSize()
                        .testTag("voice_screen_list"),
                    contentPadding = PaddingValues(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        JarvisGlassCard(accentBorder = true) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                JarvisStatusIndicator(label = statusLabel, dotColor = statusColor)

                                JarvisAIVisualizer(
                                    state = coreState,
                                    audioLevel = if (uiState.phase == VoiceSessionPhase.STANDBY) {
                                        (uiState.audioLevel * 0.65f).coerceAtLeast(0.12f)
                                    } else {
                                        uiState.audioLevel
                                    },
                                    size = 224.dp,
                                    centerLabel = centerCoreLabel,
                                    contentDesc = "Toggle live Hello Aaryo microphone",
                                    onClick = handleLiveMicAction,
                                    modifier = Modifier.testTag("voice_core_button")
                                )

                                JarvisVoiceWaveform(
                                    isActive = uiState.phase == VoiceSessionPhase.STANDBY ||
                                        uiState.phase == VoiceSessionPhase.LISTENING ||
                                        uiState.phase == VoiceSessionPhase.SPEAKING,
                                    audioLevel = if (uiState.phase == VoiceSessionPhase.STANDBY) {
                                        (uiState.audioLevel * 0.65f).coerceAtLeast(0.14f)
                                    } else {
                                        uiState.audioLevel
                                    }
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    when (uiState.phase) {
                                        VoiceSessionPhase.STANDBY,
                                        VoiceSessionPhase.LISTENING -> {
                                            JarvisActionButton(
                                                text = "Mute Live Mic",
                                                icon = Icons.Rounded.MicOff,
                                                outlined = true,
                                                onClick = { viewModel.pauseLiveMic() },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("voice_mic_toggle_button")
                                            )
                                        }
                                        VoiceSessionPhase.SPEAKING -> {
                                            JarvisActionButton(
                                                text = "Stop Speaking",
                                                icon = Icons.Rounded.Stop,
                                                outlined = true,
                                                onClick = { viewModel.stopSpeaking() },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("voice_stop_tts_button")
                                            )
                                        }
                                        else -> {
                                            val buttonText = if (!uiState.hasMicPermission) {
                                                "Enable Voice Listening"
                                            } else {
                                                "Resume Voice Listening"
                                            }
                                            JarvisActionButton(
                                                text = buttonText,
                                                icon = Icons.Rounded.Mic,
                                                enabled = uiState.phase != VoiceSessionPhase.PROCESSING,
                                                onClick = handleLiveMicAction,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("voice_mic_toggle_button")
                                            )
                                        }
                                    }
                                    JarvisActionButton(
                                        text = "Open Chat",
                                        outlined = true,
                                        onClick = onOpenChat,
                                        modifier = Modifier.weight(0.65f)
                                    )
                                }

                                if (permissionDenied) {
                                    Text(
                                        text = "Microphone permission is required for hands-free voice listening. Tap above to allow.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                uiState.errorText?.let { err ->
                                    Text(
                                        text = err,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                if (uiState.showVoicePopupFallback || uiState.phase == VoiceSessionPhase.ERROR) {
                                    JarvisActionButton(
                                        text = "Use Voice Popup",
                                        icon = Icons.Rounded.Mic,
                                        outlined = true,
                                        onClick = {
                                            runCatching {
                                                voicePopupLauncher.launch(viewModel.createVoicePopupIntent())
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("voice_popup_fallback_button")
                                    )
                                }
                            }
                        }
                    }

                    // Transcript, Executed Action Badge & Reply Card
                    item {
                        JarvisGlassCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                uiState.lastActionBadge?.let { badge ->
                                    val badgeColor = if (uiState.lastActionSucceeded) {
                                        extended.statusConnected
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = badgeColor.copy(alpha = 0.14f)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                                .testTag("voice_action_badge"),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (uiState.lastActionSucceeded) {
                                                    Icons.Rounded.CheckCircle
                                                } else {
                                                    Icons.Rounded.ErrorOutline
                                                },
                                                contentDescription = null,
                                                tint = badgeColor,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "TASK: $badge",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily
                                                ),
                                                color = badgeColor
                                            )
                                        }
                                    }
                                }

                                val shownTranscript = uiState.partialTranscript.ifBlank { uiState.lastTranscript }
                                if (shownTranscript.isNotBlank()) {
                                    Text(
                                        text = "COMMAND",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            letterSpacing = 1.sp
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = shownTranscript,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                Text(
                                    text = "AARYO RESPONSE",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        letterSpacing = 1.sp
                                    ),
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = uiState.lastReply,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.testTag("voice_last_reply")
                                )
                            }
                        }
                    }

                    // Direct Command Input & Quick Voice Protocols
                    item {
                        HudSectionHeader(index = "01", title = "VOICE & DIRECT COMMANDS")
                        Spacer(modifier = Modifier.height(8.dp))
                        JarvisGlassCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = uiState.commandInput,
                                        onValueChange = viewModel::onCommandInputChanged,
                                        label = { Text("Speak or type a phone command") },
                                        placeholder = { Text("e.g. Torch on, Volume up, Set alarm 7 AM, Dial...") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("voice_command_input")
                                    )
                                    FilledIconButton(
                                        onClick = { viewModel.submitTypedCommand() },
                                        enabled = uiState.commandInput.isNotBlank(),
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("voice_command_submit")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Send,
                                            contentDescription = "Run command"
                                        )
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AssistChip(
                                        onClick = { viewModel.executeVoiceCommand("Flashlight on") },
                                        label = { Text("Flashlight On") },
                                        leadingIcon = { Icon(Icons.Rounded.FlashlightOn, contentDescription = null) }
                                    )
                                    AssistChip(
                                        onClick = { viewModel.executeVoiceCommand("Flashlight off") },
                                        label = { Text("Flashlight Off") },
                                        leadingIcon = { Icon(Icons.Rounded.FlashlightOff, contentDescription = null) }
                                    )
                                    AssistChip(
                                        onClick = { viewModel.executeVoiceCommand("Volume up") },
                                        label = { Text("Volume Up") },
                                        leadingIcon = { Icon(Icons.Rounded.VolumeUp, contentDescription = null) }
                                    )
                                    AssistChip(
                                        onClick = { viewModel.executeVoiceCommand("Wi-Fi panel") },
                                        label = { Text("Wi-Fi Panel") },
                                        leadingIcon = { Icon(Icons.Rounded.Wifi, contentDescription = null) }
                                    )
                                    AssistChip(
                                        onClick = { viewModel.executeVoiceCommand("Set timer for 5 minutes") },
                                        label = { Text("5m Timer") },
                                        leadingIcon = { Icon(Icons.Rounded.Timer, contentDescription = null) }
                                    )
                                    AssistChip(
                                        onClick = { viewModel.executeVoiceCommand("Open camera") },
                                        label = { Text("Camera") },
                                        leadingIcon = { Icon(Icons.Rounded.PhotoCamera, contentDescription = null) }
                                    )
                                    AssistChip(
                                        onClick = { viewModel.executeVoiceCommand("Check battery and storage") },
                                        label = { Text("Battery & Storage") },
                                        leadingIcon = { Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null) }
                                    )
                                    AssistChip(
                                        onClick = { viewModel.executeVoiceCommand("Open alarms") },
                                        label = { Text("Alarms") },
                                        leadingIcon = { Icon(Icons.Rounded.Alarm, contentDescription = null) }
                                    )
                                    AssistChip(
                                        onClick = { viewModel.executeVoiceCommand("Open settings") },
                                        label = { Text("Settings") },
                                        leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) }
                                    )
                                }

                                Text(
                                    text = "Direct controls: Torch, Volume/Mute, Media Play/Next, Timers & Alarms, Camera, Apps, Maps, YouTube, Dial/SMS drafts & System Quick Panels.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Voice-created Notes & Reminders (shown when created)
                    if (uiState.notes.isNotEmpty() || uiState.reminders.isNotEmpty()) {
                        item {
                            HudSectionHeader(index = "02", title = "SAVED BY VOICE")
                            Spacer(modifier = Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (uiState.notes.isNotEmpty()) {
                                    JarvisGlassCard {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text("Voice Notes", style = MaterialTheme.typography.titleSmall)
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
                                if (uiState.reminders.isNotEmpty()) {
                                    JarvisGlassCard {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text("Voice Reminders", style = MaterialTheme.typography.titleSmall)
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
                    }

                    // Voice Settings Card
                    item {
                        HudSectionHeader(index = "03", title = "VOICE CALIBRATION")
                        Spacer(modifier = Modifier.height(8.dp))
                        JarvisGlassCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Language Mode", style = MaterialTheme.typography.titleSmall)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AssistantLanguage.entries.forEach { lang ->
                                        FilterChip(
                                            selected = uiState.settings.language == lang,
                                            onClick = { viewModel.setLanguage(lang) },
                                            label = { Text(lang.displayName) }
                                        )
                                    }
                                }
                                Text(
                                    text = "Voice Speed: ${String.format(java.util.Locale.US, "%.1fx", uiState.settings.speechSpeed)}",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Slider(
                                    value = uiState.settings.speechSpeed,
                                    onValueChange = { viewModel.setSpeechSpeed(it) },
                                    valueRange = 0.7f..1.6f
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Hands-Free Voice Listening", style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            text = "Responds to normal speech while this Voice screen is open—no wake phrase required.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = uiState.settings.handsFreeWakeWordEnabled,
                                        onCheckedChange = { viewModel.setHandsFreeWakeWord(it) }
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Auto-Speak Replies", style = MaterialTheme.typography.bodyMedium)
                                    Switch(
                                        checked = uiState.settings.autoSpeakReplies,
                                        onCheckedChange = { viewModel.setAutoSpeak(it) }
                                    )
                                }
                                Text(
                                    text = "Privacy Note: Live voice listening runs only while this Voice screen is open with a visible microphone indicator.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (uiState.history.isNotEmpty()) {
                        item {
                            HudSectionHeader(index = "04", title = "COMMAND HISTORY")
                        }
                        items(uiState.history, key = { it.id }) { entry ->
                            JarvisGlassCard(cornerRadius = 14.dp) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "You: ${entry.userTranscript}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        entry.executedActionTitle?.let { tag ->
                                            Text(
                                                text = tag,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily
                                                ),
                                                color = if (entry.executedActionSucceeded) {
                                                    extended.statusConnected
                                                } else {
                                                    MaterialTheme.colorScheme.error
                                                }
                                            )
                                        }
                                    }
                                    Text(
                                        text = entry.assistantReply,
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
