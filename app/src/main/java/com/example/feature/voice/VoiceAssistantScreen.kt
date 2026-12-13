package com.example.feature.voice

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.config.AiPersonalityMode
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
import com.example.voice.BackgroundWakeWordController
import kotlinx.coroutines.launch

private data class QuickVoiceProtocol(
    val label: String,
    val command: String,
    val icon: ImageVector
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun VoiceAssistantScreen(
    viewModel: VoiceAssistantViewModel,
    onOpenChat: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val backgroundWakeWordEnabled by rememberUpdatedState(uiState.settings.backgroundWakeWordEnabled)
    val extended = LocalGemChatExtendedColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var permissionDenied by remember { mutableStateOf(false) }
    var pendingBackgroundWakeWordStart by remember { mutableStateOf(false) }
    var showCalibrationSheet by remember { mutableStateOf(false) }

    val checkMicPermission: () -> Boolean = remember(context) {
        {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    val enableBackgroundWakeWord: () -> Unit = {
        viewModel.setBackgroundWakeWordEnabled(true)
        BackgroundWakeWordController.start(context)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionDenied = !granted
        viewModel.onMicPermissionResult(granted)
        if (pendingBackgroundWakeWordStart) {
            pendingBackgroundWakeWordStart = false
            if (granted) {
                enableBackgroundWakeWord()
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (pendingBackgroundWakeWordStart) {
            if (granted && checkMicPermission()) {
                pendingBackgroundWakeWordStart = false
                enableBackgroundWakeWord()
            } else if (granted) {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            } else {
                pendingBackgroundWakeWordStart = false
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Allow notifications to keep the background microphone service visible.")
                }
            }
        }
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

    LaunchedEffect(backgroundWakeWordEnabled) {
        if (backgroundWakeWordEnabled && checkMicPermission()) {
            BackgroundWakeWordController.start(context)
        } else {
            BackgroundWakeWordController.stop(context)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (backgroundWakeWordEnabled && checkMicPermission()) {
                        BackgroundWakeWordController.start(context)
                    } else {
                        BackgroundWakeWordController.stop(context)
                    }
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
            if (backgroundWakeWordEnabled && checkMicPermission()) {
                BackgroundWakeWordController.start(context)
            } else {
                BackgroundWakeWordController.stop(context)
            }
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
            uiState.settings.backgroundWakeWordEnabled -> "BACKGROUND WAKE WORD ACTIVE"
            uiState.isMicMuted -> "LIVE MIC MUTED"
            else -> "VOICE STANDBY"
        }
        VoiceSessionPhase.STANDBY -> "MIC LIVE • SPEAK ANYTIME"
        VoiceSessionPhase.LISTENING -> "LISTENING • SPEAK NOW"
        VoiceSessionPhase.PROCESSING -> "PROCESSING COMMAND…"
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
        VoiceSessionPhase.STANDBY -> "AARU"
        VoiceSessionPhase.LISTENING -> "LISTENING"
        VoiceSessionPhase.PROCESSING -> "THINKING"
        VoiceSessionPhase.SPEAKING -> "SPEAKING"
        VoiceSessionPhase.IDLE -> if (uiState.isMicMuted) "MIC OFF" else "AARU"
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

    val copyReplyToClipboard: (String) -> Unit = { text ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Aaru reply", text))
        coroutineScope.launch {
            snackbarHostState.showSnackbar("Copied response to clipboard")
        }
    }

    val quickProtocols = remember {
        listOf(
            QuickVoiceProtocol("Briefing", "Daily briefing", Icons.Rounded.AutoAwesome),
            QuickVoiceProtocol("Time", "What time is it", Icons.Rounded.Schedule),
            QuickVoiceProtocol("Telemetry", "Check battery and storage", Icons.Rounded.BatteryChargingFull),
            QuickVoiceProtocol("Torch On", "Flashlight on", Icons.Rounded.FlashlightOn),
            QuickVoiceProtocol("Torch Off", "Flashlight off", Icons.Rounded.FlashlightOff),
            QuickVoiceProtocol("Volume +", "Volume up", Icons.AutoMirrored.Rounded.VolumeUp),
            QuickVoiceProtocol("5m Timer", "Set timer for 5 minutes", Icons.Rounded.Timer),
            QuickVoiceProtocol("Wi-Fi Panel", "Wi-Fi panel", Icons.Rounded.Wifi),
            QuickVoiceProtocol("Camera", "Open camera", Icons.Rounded.PhotoCamera),
            QuickVoiceProtocol("Alarms", "Open alarms", Icons.Rounded.Alarm),
            QuickVoiceProtocol("Settings", "Open settings", Icons.Rounded.Settings)
        )
    }

    HudBackdrop(
        modifier = Modifier
            .fillMaxSize()
            .testTag("voice_assistant_screen")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                val topSubtitle = buildString {
                    append("AARU VOICE OS")
                    if (uiState.liveClockLabel.isNotBlank()) append(" • ${uiState.liveClockLabel}")
                    if (uiState.batteryLabel != "--%") append(" • ${uiState.batteryLabel}")
                }
                JarvisTopBar(
                    title = "Aaru Voice Core",
                    subtitle = topSubtitle,
                    actions = {
                        IconButton(
                            onClick = { viewModel.runDailyBriefing() },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("voice_briefing_action")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "Run Aaru briefing",
                                tint = extended.hudAmber
                            )
                        }
                        IconButton(
                            onClick = { showCalibrationSheet = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("voice_calibration_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = "Voice calibration settings",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = onOpenChat,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Chat,
                                contentDescription = "Open AI Chat",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .widthIn(max = 740.dp)
                            .fillMaxSize()
                            .testTag("voice_screen_list"),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Hero Aaru Arc-Reactor Stage
                        item {
                            JarvisGlassCard(accentBorder = true) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        JarvisStatusIndicator(label = statusLabel, dotColor = statusColor)
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            border = BorderStroke(1.dp, extended.hudGlassBorder)
                                        ) {
                                            Text(
                                                text = "${uiState.settings.language.displayName} • ${uiState.userCallSign}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    JarvisAIVisualizer(
                                        state = coreState,
                                        audioLevel = if (uiState.phase == VoiceSessionPhase.STANDBY) {
                                            (uiState.audioLevel * 0.65f).coerceAtLeast(0.12f)
                                        } else {
                                            uiState.audioLevel
                                        },
                                        size = 224.dp,
                                        centerLabel = centerCoreLabel,
                                        contentDesc = "Tap Aaru AI Core to toggle live voice listening or interrupt speaking",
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

                                    AnimatedVisibility(
                                        visible = uiState.partialTranscript.isNotBlank(),
                                        enter = fadeIn() + expandVertically(),
                                        exit = fadeOut() + shrinkVertically()
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "HEARING: ${uiState.partialTranscript}",
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily
                                                ),
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }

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
                                                    "Enable Voice"
                                                } else {
                                                    "Resume Mic"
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
                                            text = "Briefing",
                                            icon = Icons.Rounded.RecordVoiceOver,
                                            outlined = true,
                                            enabled = uiState.phase != VoiceSessionPhase.PROCESSING,
                                            onClick = { viewModel.runDailyBriefing() },
                                            modifier = Modifier
                                                .weight(0.75f)
                                                .testTag("voice_briefing_button")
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

                        // Active Spoken Response Card
                        item {
                            JarvisGlassCard {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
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
                                        } ?: Text(
                                            text = "AARU RESPONSE",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                letterSpacing = 1.sp
                                            ),
                                            color = MaterialTheme.colorScheme.secondary
                                        )

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { viewModel.replayReply(uiState.lastReply) },
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                                    contentDescription = "Speak reply again",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { copyReplyToClipboard(uiState.lastReply) },
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ContentCopy,
                                                    contentDescription = "Copy reply",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }

                                    val shownTranscript = uiState.partialTranscript.ifBlank { uiState.lastTranscript }
                                    if (shownTranscript.isNotBlank()) {
                                        Text(
                                            text = "YOU: $shownTranscript",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }

                                    Text(
                                        text = uiState.lastReply,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.testTag("voice_last_reply")
                                    )
                                }
                            }
                        }

                        // Quick Voice Protocols Strip
                        item {
                            HudSectionHeader(index = "01", title = "QUICK VOICE PROTOCOLS")
                            Spacer(modifier = Modifier.height(8.dp))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(quickProtocols, key = { it.label }) { item ->
                                    AssistChip(
                                        onClick = { viewModel.executeVoiceCommand(item.command) },
                                        label = { Text(item.label) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = item.icon,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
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

                        // Live Dialogue Feed
                        if (uiState.history.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    HudSectionHeader(
                                        index = "03",
                                        title = "VOICE DIALOGUE LOG",
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = { viewModel.clearHistory() }) {
                                        Text("Clear")
                                    }
                                }
                            }
                            items(uiState.history, key = { it.id }) { entry ->
                                JarvisGlassCard(cornerRadius = 16.dp) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "YOU: ${entry.userTranscript}",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.weight(1f)
                                            )
                                            entry.executedActionTitle?.let { tag ->
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = if (entry.executedActionSucceeded) {
                                                        extended.statusConnected.copy(alpha = 0.14f)
                                                    } else {
                                                        MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                                                    }
                                                ) {
                                                    Text(
                                                        text = tag,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = JetBrainsMonoFontFamily
                                                        ),
                                                        color = if (entry.executedActionSucceeded) {
                                                            extended.statusConnected
                                                        } else {
                                                            MaterialTheme.colorScheme.error
                                                        },
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = entry.assistantReply,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f)
                                            )
                                            IconButton(
                                                onClick = { viewModel.replayReply(entry.assistantReply) },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                                    contentDescription = "Speak reply",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Persistent Bottom Aaru Command Dock
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, extended.hudGlassBorder),
                    tonalElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding()
                ) {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 740.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledIconButton(
                            onClick = {
                                runCatching {
                                    voicePopupLauncher.launch(viewModel.createVoicePopupIntent())
                                }
                            },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                contentColor = MaterialTheme.colorScheme.primary
                            ),
                            shape = CircleShape,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = "Voice input popup"
                            )
                        }

                        OutlinedTextField(
                            value = uiState.commandInput,
                            onValueChange = viewModel::onCommandInputChanged,
                            placeholder = {
                                Text(
                                    text = "Command or ask Aaru (EN / HI)…",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(24.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = { viewModel.submitTypedCommand() }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("voice_command_input")
                        )

                        FilledIconButton(
                            onClick = { viewModel.submitTypedCommand() },
                            enabled = uiState.commandInput.isNotBlank(),
                            shape = CircleShape,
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
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 84.dp)
            )
        }
    }

    if (showCalibrationSheet) {
        ModalBottomSheet(onDismissRequest = { showCalibrationSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Aaru Voice Calibration",
                    style = MaterialTheme.typography.headlineSmall
                )

                Text("Language Mode", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistantLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = uiState.settings.language == lang,
                            onClick = { viewModel.setLanguage(lang) },
                            label = { Text(lang.displayName) }
                        )
                    }
                }

                Text("AI Personality Protocol", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiPersonalityMode.entries.forEach { mode ->
                        FilterChip(
                            selected = uiState.settings.personalityMode == mode,
                            onClick = { viewModel.setPersonalityMode(mode) },
                            label = { Text(mode.displayName.substringBefore(" (")) }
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
                            text = "Continuously listens while Voice Core is open.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = uiState.settings.handsFreeWakeWordEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && !checkMicPermission()) {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                viewModel.setHandsFreeWakeWord(enabled)
                            }
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Background Wake Word", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Offline “Hey Aaru” detection while the screen is locked. A persistent microphone notification is shown.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = uiState.settings.backgroundWakeWordEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                pendingBackgroundWakeWordStart = true
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else if (!checkMicPermission()) {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                } else {
                                    pendingBackgroundWakeWordStart = false
                                    enableBackgroundWakeWord()
                                }
                            } else {
                                pendingBackgroundWakeWordStart = false;
                                BackgroundWakeWordController.stop(context)
                                viewModel.setBackgroundWakeWordEnabled(false)
                            }
                        }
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("HUD Acoustic Chimes", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = uiState.settings.soundEffectsEnabled,
                        onCheckedChange = { viewModel.setSoundEffects(it) }
                    )
                }

                Text(
                    text = "Privacy: Microphone runs only while this Voice screen is open with an active HUD indicator.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
