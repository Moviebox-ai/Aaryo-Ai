package com.example.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.config.ApiConnectionStatus
import com.example.designsystem.JarvisAIVisualizer
import com.example.designsystem.JarvisActionButton
import com.example.designsystem.JarvisEmptyState
import com.example.designsystem.JarvisGlassCard
import com.example.designsystem.JarvisStatusIndicator
import com.example.ui.components.AiCoreState
import com.example.ui.components.HudBackdrop
import com.example.ui.components.HudSectionHeader
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGemChatExtendedColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeDashboardScreen(
    viewModel: HomeViewModel,
    onOpenChat: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenApiKey: () -> Unit,
    onOpenSettings: () -> Unit,
    onEditProfile: () -> Unit,
    onLoggedOut: () -> Unit,
    onOpenMemory: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val extended = LocalGemChatExtendedColors.current

    var showNotificationsSheet by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }

    val user = uiState.session.currentUser
    val greeting = remember(user?.callSign) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val prefix = when (hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
        val target = user?.callSign?.takeIf { it.isNotBlank() } ?: "Operator"
        "$prefix, $target"
    }

    val coreState = when {
        !uiState.isOnline -> AiCoreState.OFFLINE
        !uiState.hasApiKey && uiState.settings.customProxyBaseUrl.isBlank() -> AiCoreState.IDLE
        uiState.connectionStatus == ApiConnectionStatus.INVALID -> AiCoreState.ERROR
        else -> AiCoreState.IDLE
    }

    val statusText = when {
        !uiState.isOnline -> "OFFLINE"
        uiState.connectionStatus == ApiConnectionStatus.CONNECTED -> "SYSTEMS ONLINE"
        uiState.hasApiKey -> "KEY SAVED"
        else -> "KEY REQUIRED"
    }

    val statusColor = when {
        !uiState.isOnline -> MaterialTheme.colorScheme.error
        uiState.connectionStatus == ApiConnectionStatus.CONNECTED -> extended.statusConnected
        uiState.hasApiKey -> extended.statusWarning
        else -> MaterialTheme.colorScheme.error
    }

    HudBackdrop(
        modifier = Modifier
            .fillMaxSize()
            .testTag("home_dashboard_screen")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "AARYO AI • PERSONAL COMPANION",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    letterSpacing = 1.6.sp
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = greeting,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    showNotificationsSheet = true
                                    viewModel.markNotificationsRead()
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("home_notifications_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (uiState.unreadNotifications > 0) {
                                            Badge {
                                                Text(uiState.unreadNotifications.coerceAtMost(9).toString())
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Notifications,
                                        contentDescription = "Notifications"
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showProfileDialog = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("home_profile_button")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = user?.displayName?.firstOrNull()?.uppercase() ?: "A",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Core Visualizer & Status Hero Card
                item {
                    JarvisGlassCard(accentBorder = true) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                JarvisStatusIndicator(
                                    label = statusText,
                                    dotColor = statusColor,
                                    onClick = onOpenApiKey
                                )
                                Text(
                                    text = uiState.activeModelName,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            JarvisAIVisualizer(
                                state = coreState,
                                size = 232.dp,
                                centerLabel = "AARYO",
                                contentDesc = "Tap AI Core to activate voice assistant",
                                onClick = onOpenVoice,
                                modifier = Modifier.testTag("home_jarvis_visualizer")
                            )

                            Text(
                                text = "Tap AI Core to launch J.A.R.V.I.S. Voice OS — say \"Hello Aaryo\" or \"Hey Jarvis\"",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                JarvisActionButton(
                                    text = "Start AI Chat",
                                    icon = Icons.AutoMirrored.Rounded.Chat,
                                    onClick = {
                                        viewModel.startNewConversation()
                                        onOpenChat()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("home_start_chat_button")
                                )
                                JarvisActionButton(
                                    text = "Voice",
                                    icon = Icons.Rounded.Mic,
                                    outlined = true,
                                    onClick = onOpenVoice,
                                    modifier = Modifier
                                        .weight(0.75f)
                                        .testTag("home_quick_voice_button")
                                )
                            }
                        }
                    }
                }

                // AI Model Status Banner
                item {
                    JarvisGlassCard(
                        onClick = onOpenApiKey,
                        modifier = Modifier.testTag("home_model_status_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = statusColor.copy(alpha = 0.16f),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Key,
                                        contentDescription = null,
                                        tint = statusColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (uiState.hasApiKey) "Gemini Core Connected" else "Connect Your Gemini API Key",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (uiState.hasApiKey) {
                                        "Active Model: ${uiState.activeModelName} • ${uiState.settings.personalityMode.displayName}"
                                    } else {
                                        "Tap to add your Google AI Studio key in the Keystore vault"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // Quick Actions Grid (2x2)
                item {
                    HudSectionHeader(index = "01", title = "QUICK MODULES")
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            QuickModuleCard(
                                title = "Voice Control",
                                subtitle = "\"Hello Aaryo\" Live",
                                icon = Icons.Rounded.GraphicEq,
                                onClick = onOpenVoice,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_module_voice")
                            )
                            QuickModuleCard(
                                title = "AI Chat",
                                subtitle = "Vision & Sessions",
                                icon = Icons.AutoMirrored.Rounded.Chat,
                                onClick = onOpenChat,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_module_chat")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            QuickModuleCard(
                                title = "AI Memory",
                                subtitle = "${uiState.activeMemoryCount} active",
                                icon = Icons.Rounded.Psychology,
                                onClick = onOpenMemory,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_module_memory")
                            )
                            QuickModuleCard(
                                title = "Settings",
                                subtitle = "Theme & Keys",
                                icon = Icons.Rounded.Settings,
                                onClick = onOpenSettings,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_module_settings")
                            )
                        }
                    }
                }

                // Today's Usage Statistics (Room-backed)
                item {
                    HudSectionHeader(index = "02", title = "TODAY'S TELEMETRY")
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatMetricCard(
                            value = uiState.todayUsage.messagesSent.toString(),
                            label = "AI Replies",
                            modifier = Modifier.weight(1f)
                        )
                        StatMetricCard(
                            value = uiState.todayUsage.voiceCommands.toString(),
                            label = "Voice Cmds",
                            modifier = Modifier.weight(1f)
                        )
                        StatMetricCard(
                            value = uiState.todayUsage.agentActions.toString(),
                            label = "Tasks Run",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Recent Conversations
                item {
                    HudSectionHeader(index = "03", title = "RECENT CONVERSATIONS")
                    Spacer(modifier = Modifier.height(10.dp))
                    if (uiState.recentSessions.isEmpty()) {
                        JarvisEmptyState(
                            icon = Icons.Rounded.Psychology,
                            title = "No saved sessions yet",
                            subtitle = "Start a conversation or speak to Aaryo to save your session history locally.",
                            actionLabel = "Start First Chat",
                            onActionClick = {
                                viewModel.startNewConversation()
                                onOpenChat()
                            }
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            uiState.recentSessions.forEach { session ->
                                JarvisGlassCard(
                                    cornerRadius = 16.dp,
                                    onClick = {
                                        viewModel.openConversation(session.id)
                                        onOpenChat()
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Chat,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = session.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${session.messages.size} messages • ${formatTimestamp(session.updatedAtMillis)}",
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

    if (showNotificationsSheet) {
        ModalBottomSheet(onDismissRequest = { showNotificationsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "System Notifications",
                    style = MaterialTheme.typography.headlineSmall
                )
                if (uiState.notifications.isEmpty()) {
                    Text(
                        text = "All systems nominal. No alerts logged.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    uiState.notifications.take(8).forEach { note ->
                        JarvisGlassCard(cornerRadius = 14.dp) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(text = note.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = note.body,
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

    if (showProfileDialog) {
        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            icon = { Icon(Icons.Outlined.Person, contentDescription = null) },
            title = { Text(user?.displayName ?: "Operator") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Call Sign: ${user?.callSign ?: "Sir"}")
                    Text("Role: ${user?.roleTitle ?: "Personal AI Operator"}")
                    if (!user?.email.isNullOrBlank()) {
                        Text("Account: ${user.email}")
                    }
                    Text(
                        text = if (user?.isGuest == true) "Session Mode: Guest" else "Session Mode: Local Authenticated",
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showProfileDialog = false
                        onEditProfile()
                    }
                ) {
                    Text("Edit Profile")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showProfileDialog = false
                        viewModel.logout(onLoggedOut)
                    }
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Sign Out")
                }
            }
        )
    }
}

@Composable
private fun QuickModuleCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    JarvisGlassCard(
        cornerRadius = 16.dp,
        onClick = onClick,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StatMetricCard(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    JarvisGlassCard(cornerRadius = 16.dp, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatTimestamp(millis: Long): String =
    SimpleDateFormat("MMM d, hh:mm a", Locale.getDefault()).format(Date(millis))
