package com.example.feature.voice

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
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

@Composable
fun VoiceAssistantScreen(
    viewModel: VoiceAssistantViewModel,
    onOpenChat: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val extended = LocalGemChatExtendedColors.current
    var permissionDenied by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDenied = false
            viewModel.startListening()
        } else {
            permissionDenied = true
        }
    }

    val coreState = when (uiState.phase) {
        VoiceSessionPhase.IDLE -> if (uiState.isOnline) AiCoreState.IDLE else AiCoreState.OFFLINE
        VoiceSessionPhase.LISTENING -> AiCoreState.LISTENING
        VoiceSessionPhase.PROCESSING -> AiCoreState.PROCESSING
        VoiceSessionPhase.SPEAKING -> AiCoreState.SPEAKING
        VoiceSessionPhase.ERROR -> AiCoreState.ERROR
    }

    val statusLabel = when (uiState.phase) {
        VoiceSessionPhase.IDLE -> "TAP-TO-TALK STANDBY"
        VoiceSessionPhase.LISTENING -> "LISTENING — ACTIVE MIC"
        VoiceSessionPhase.PROCESSING -> "PROCESSING VIA GEMINI…"
        VoiceSessionPhase.SPEAKING -> "VOCALIZING REPLY…"
        VoiceSessionPhase.ERROR -> "ATTENTION REQUIRED"
    }

    val statusColor = when (uiState.phase) {
        VoiceSessionPhase.IDLE -> extended.statusConnected
        VoiceSessionPhase.LISTENING -> MaterialTheme.colorScheme.primary
        VoiceSessionPhase.PROCESSING -> extended.hudElectricBlue
        VoiceSessionPhase.SPEAKING -> extended.statusConnected
        VoiceSessionPhase.ERROR -> MaterialTheme.colorScheme.error
    }

    val handleCoreTap = {
        when (uiState.phase) {
            VoiceSessionPhase.LISTENING -> viewModel.cancelListening()
            VoiceSessionPhase.SPEAKING -> viewModel.stopSpeaking()
            VoiceSessionPhase.PROCESSING -> Unit
            VoiceSessionPhase.IDLE, VoiceSessionPhase.ERROR -> {
                val hasMic = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (hasMic) {
                    viewModel.startListening()
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
    }

    HudBackdrop(
        modifier = Modifier
            .fillMaxSize()
            .testTag("voice_assistant_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            JarvisTopBar(
                title = "Voice Interface",
                subtitle = "HINDI & ENGLISH • ON-DEMAND MIC"
            )

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxSize(),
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
                                    audioLevel = uiState.audioLevel,
                                    size = 200.dp,
                                    centerLabel = if (uiState.phase == VoiceSessionPhase.LISTENING) "MIC ON" else "AARYO",
                                    contentDesc = "Tap to start or stop voice listening",
                                    onClick = handleCoreTap,
                                    modifier = Modifier.testTag("voice_core_button")
                                )

                                JarvisVoiceWaveform(
                                    isActive = uiState.phase == VoiceSessionPhase.LISTENING ||
                                        uiState.phase == VoiceSessionPhase.SPEAKING,
                                    audioLevel = uiState.audioLevel
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    when (uiState.phase) {
                                        VoiceSessionPhase.LISTENING -> {
                                            JarvisActionButton(
                                                text = "Cancel Recognition",
                                                icon = Icons.Rounded.Close,
                                                outlined = true,
                                                onClick = { viewModel.cancelListening() },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("voice_cancel_button")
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
                                            JarvisActionButton(
                                                text = "Tap to Speak",
                                                icon = Icons.Rounded.Mic,
                                                enabled = uiState.phase != VoiceSessionPhase.PROCESSING,
                                                onClick = handleCoreTap,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("voice_tap_to_talk_button")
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
                                        text = "Microphone permission is required for speech recognition. Tap 'Tap to Speak' to allow access.",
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
                            }
                        }
                    }

                    // Transcript & Reply Card
                    item {
                        JarvisGlassCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val shownTranscript = uiState.partialTranscript.ifBlank { uiState.lastTranscript }
                                if (shownTranscript.isNotBlank()) {
                                    Text(
                                        text = "TRANSCRIPT",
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
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }

                    // Voice Settings Card
                    item {
                        HudSectionHeader(index = "01", title = "VOICE CALIBRATION")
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
                                    Text("Auto-Speak Gemini Replies", style = MaterialTheme.typography.bodyMedium)
                                    Switch(
                                        checked = uiState.settings.autoSpeakReplies,
                                        onCheckedChange = { viewModel.setAutoSpeak(it) }
                                    )
                                }
                                Text(
                                    text = "Privacy Note: Audio is captured strictly on-demand when you tap to speak. Always-on background wake-word listening is disabled.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (uiState.history.isNotEmpty()) {
                        item {
                            HudSectionHeader(index = "02", title = "VOICE HISTORY")
                        }
                        items(uiState.history, key = { it.id }) { entry ->
                            JarvisGlassCard(cornerRadius = 14.dp) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "You: ${entry.userTranscript}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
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
