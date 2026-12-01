package com.example.presentation.chat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.config.ApiConnectionStatus
import com.example.core.config.AppConfig
import com.example.core.config.GeminiModelOption
import com.example.core.error.AppError
import com.example.core.error.ErrorHandler
import com.example.domain.model.ChatMessage
import com.example.presentation.chat.components.ChatInputBar
import com.example.presentation.chat.components.ChatMessageItem
import com.example.presentation.chat.components.ChatSessionsSheetContent
import com.example.presentation.chat.components.GeminiThinkingBubble
import com.example.ui.theme.LocalGemChatExtendedColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onNavigateToApiKeySettings: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToMemoryCenter: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var showModelSheet by remember { mutableStateOf(false) }
    var showSessionsSheet by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var editingUserMessage by remember { mutableStateOf<ChatMessage?>(null) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.addImageAttachment(uri)
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.addDocumentAttachment(uri)
        }
    }

    val activeModel = remember(uiState.selectedModelId, uiState.availableModels) {
        AppConfig.modelById(uiState.selectedModelId, uiState.availableModels)
    }

    LaunchedEffect(uiState.displayedMessages.size, uiState.isLoading) {
        val targetIndex = if (uiState.isLoading) {
            uiState.displayedMessages.size
        } else {
            (uiState.displayedMessages.size - 1).coerceAtLeast(0)
        }
        if (uiState.displayedMessages.isNotEmpty() || uiState.isLoading) {
            listState.animateScrollToItem(targetIndex)
        }
    }

    val copyToClipboard: (String) -> Unit = { text ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Aaryo AI message", text))
        coroutineScope.launch {
            snackbarHostState.showSnackbar(context.getString(R.string.action_copied))
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            ChatTopBar(
                activeModel = activeModel,
                connectionStatus = uiState.connectionStatus,
                hasMessages = uiState.messages.isNotEmpty(),
                hasSavedSessions = uiState.sessions.isNotEmpty(),
                isSearchOpen = uiState.isSearchOpen,
                onModelClick = {
                    showModelSheet = true
                    if (uiState.isConfiguredForRequests) {
                        viewModel.refreshAvailableModels()
                    }
                },
                onNewChatClick = {
                    viewModel.startNewSession()
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("Started a fresh conversation")
                    }
                },
                onSessionsClick = { showSessionsSheet = true },
                onToggleSearch = viewModel::toggleSearch,
                onMemoryClick = onNavigateToMemoryCenter,
                onClearClick = { showClearDialog = true },
                onApiKeyClick = onNavigateToApiKeySettings,
                onSettingsClick = onNavigateToSettings
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedVisibility(
                    visible = uiState.activeError != null,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                ) {
                    uiState.activeError?.let { error ->
                        ChatErrorBanner(
                            error = error,
                            message = ErrorHandler.toUserMessage(context, error),
                            canRetry = uiState.lastFailedMessageId != null && !uiState.isLoading,
                            onRetry = { viewModel.retryLastFailed() },
                            onOpenApiKey = onNavigateToApiKeySettings,
                            onDismiss = { viewModel.dismissError() }
                        )
                    }
                }
                Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                    ChatInputBar(
                        inputText = uiState.inputText,
                        isLoading = uiState.isLoading,
                        canSend = uiState.canSend,
                        pendingAttachments = uiState.pendingAttachments,
                        isResolvingAttachment = uiState.isResolvingAttachment,
                        onInputChanged = viewModel::onInputChanged,
                        onSendClick = viewModel::sendMessage,
                        onCancelClick = viewModel::cancelGeneration,
                        onPickImageClick = {
                            imagePickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onPickDocumentClick = {
                            documentPickerLauncher.launch(
                                arrayOf(
                                    "text/*",
                                    "application/json",
                                    "application/xml"
                                )
                            )
                        },
                        onRemoveAttachment = viewModel::removePendingAttachment
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedVisibility(visible = !uiState.isOnline) {
                OfflineNoticeStrip()
            }

            AnimatedVisibility(
                visible = uiState.isSearchOpen,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    OutlinedTextField(
                        value = uiState.inChatSearchQuery,
                        onValueChange = viewModel::onSearchQueryChanged,
                        placeholder = { Text("Filter messages in this chat…") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            IconButton(
                                onClick = viewModel::toggleSearch,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close search")
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("in_chat_search_input")
                    )
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                val isWide = maxWidth >= 600.dp

                if (uiState.messages.isEmpty() && !uiState.isLoading) {
                    WelcomeEmptyState(
                        isConfigured = uiState.isConfiguredForRequests,
                        isWide = isWide,
                        onConfigureApiKey = onNavigateToApiKeySettings,
                        onSuggestionClick = viewModel::sendSuggestion,
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxSize()
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(
                            horizontal = 16.dp,
                            vertical = 16.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxSize()
                            .testTag("chat_message_list")
                    ) {
                        items(
                            items = uiState.displayedMessages,
                            key = { it.id }
                        ) { message ->
                            ChatMessageItem(
                                message = message,
                                onCopyText = copyToClipboard,
                                onRetryMessage = { failed ->
                                    viewModel.retryMessage(failed.id, failed.content)
                                },
                                onRegenerateMessage = { aiMsg ->
                                    viewModel.regenerateResponse(aiMsg.id)
                                },
                                onEditMessage = { userMsg ->
                                    editingUserMessage = userMsg
                                },
                                onSpeakToggle = { aiMsg ->
                                    viewModel.toggleSpeakMessage(aiMsg)
                                },
                                onSaveToMemory = { aiMsg ->
                                    viewModel.saveMessageToMemory(aiMsg)
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Saved to AI Memory Core")
                                    }
                                },
                                isSpeaking = uiState.speakingMessageId == message.id,
                                isActionEnabled = !uiState.isLoading
                            )
                        }

                        if (uiState.isLoading) {
                            item(key = "gemini_thinking_indicator") {
                                GeminiThinkingBubble()
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSessionsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSessionsSheet = false },
            sheetState = sheetState
        ) {
            ChatSessionsSheetContent(
                activeSessionId = uiState.activeSessionId,
                activeSessions = uiState.activeSessions,
                archivedSessions = uiState.archivedSessions,
                onNewSession = {
                    viewModel.startNewSession()
                    showSessionsSheet = false
                },
                onSelectSession = { sessionId ->
                    viewModel.selectSession(sessionId)
                    showSessionsSheet = false
                },
                onTogglePin = viewModel::togglePinSession,
                onToggleArchive = viewModel::toggleArchiveSession,
                onRenameSession = viewModel::renameSession,
                onDeleteSession = viewModel::deleteSession
            )
        }
    }

    if (showModelSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showModelSheet = false },
            sheetState = sheetState
        ) {
            ModelPickerSheetContent(
                selectedModelId = uiState.selectedModelId,
                models = uiState.availableModels,
                isRefreshing = uiState.isRefreshingModels,
                onRefresh = if (uiState.isConfiguredForRequests) viewModel::refreshAvailableModels else null,
                onSelectModel = { modelId ->
                    viewModel.selectModel(modelId)
                    showModelSheet = false
                }
            )
        }
    }

    editingUserMessage?.let { targetMsg ->
        var editDraft by remember(targetMsg.id) { mutableStateOf(targetMsg.content) }
        AlertDialog(
            onDismissRequest = { editingUserMessage = null },
            title = { Text("Edit & Resend Prompt") },
            text = {
                OutlinedTextField(
                    value = editDraft,
                    onValueChange = { editDraft = it },
                    minLines = 2,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_message_dialog_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.editAndResendMessage(targetMsg.id, editDraft)
                        editingUserMessage = null
                    },
                    enabled = editDraft.isNotBlank() && !uiState.isLoading,
                    modifier = Modifier.testTag("confirm_edit_resend_button")
                ) {
                    Text("Resend")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingUserMessage = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.chat_clear_dialog_title)) },
            text = { Text(stringResource(R.string.chat_clear_dialog_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearChat()
                        showClearDialog = false
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.chat_cleared_snackbar)
                            )
                        }
                    },
                    modifier = Modifier.testTag("confirm_clear_chat_button")
                ) {
                    Text(stringResource(R.string.chat_clear_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatTopBar(
    activeModel: GeminiModelOption,
    connectionStatus: ApiConnectionStatus,
    hasMessages: Boolean,
    hasSavedSessions: Boolean,
    isSearchOpen: Boolean,
    onModelClick: () -> Unit,
    onNewChatClick: () -> Unit,
    onSessionsClick: () -> Unit,
    onToggleSearch: () -> Unit,
    onMemoryClick: () -> Unit,
    onClearClick: () -> Unit,
    onApiKeyClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    val extendedColors = LocalGemChatExtendedColors.current
    val statusDotColor = when (connectionStatus) {
        ApiConnectionStatus.CONNECTED -> extendedColors.statusConnected
        ApiConnectionStatus.SAVED_UNVERIFIED, ApiConnectionStatus.VALIDATING -> extendedColors.statusWarning
        ApiConnectionStatus.INVALID, ApiConnectionStatus.NOT_CONFIGURED -> MaterialTheme.colorScheme.error
    }
    var showOverflowMenu by remember { mutableStateOf(false) }

    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface
        ),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.chat_title),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onModelClick)
                        .testTag("model_selector_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = activeModel.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = stringResource(R.string.chat_model_selector_desc),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        },
        actions = {
            if (hasMessages) {
                IconButton(
                    onClick = onNewChatClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("new_chat_action")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddComment,
                        contentDescription = stringResource(R.string.action_new_chat)
                    )
                }
            }

            IconButton(
                onClick = onSessionsClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("chat_sessions_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.History,
                    contentDescription = stringResource(R.string.chat_history_desc)
                )
            }

            IconButton(
                onClick = onApiKeyClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("open_api_key_settings_button")
            ) {
                Box(contentAlignment = Alignment.TopEnd) {
                    Icon(
                        imageVector = Icons.Outlined.Key,
                        contentDescription = stringResource(R.string.nav_api_key_settings)
                    )
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(statusDotColor)
                    )
                }
            }

            Box {
                IconButton(
                    onClick = { showOverflowMenu = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("chat_more_menu_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More chat options"
                    )
                }
                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { showOverflowMenu = false }
                ) {
                    if (hasMessages) {
                        DropdownMenuItem(
                            text = { Text(if (isSearchOpen) "Hide Message Search" else "Search Messages") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            onClick = {
                                showOverflowMenu = false
                                onToggleSearch()
                            },
                            modifier = Modifier.testTag("menu_search_messages")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.chat_clear_desc)) },
                            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                            onClick = {
                                showOverflowMenu = false
                                onClearClick()
                            },
                            modifier = Modifier.testTag("clear_chat_action")
                        )
                    }
                    if (hasSavedSessions) {
                        DropdownMenuItem(
                            text = { Text("Manage Sessions") },
                            leadingIcon = { Icon(Icons.Outlined.History, contentDescription = null) },
                            onClick = {
                                showOverflowMenu = false
                                onSessionsClick()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("AI Memory Core") },
                        leadingIcon = { Icon(Icons.Outlined.Psychology, contentDescription = null) },
                        onClick = {
                            showOverflowMenu = false
                            onMemoryClick()
                        },
                        modifier = Modifier.testTag("menu_memory_center")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.nav_settings)) },
                        leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
                        onClick = {
                            showOverflowMenu = false
                            onSettingsClick()
                        },
                        modifier = Modifier.testTag("open_settings_button")
                    )
                }
            }
        }
    )
}

@Composable
private fun OfflineNoticeStrip() {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("offline_notice_strip")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.WifiOff,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.chat_offline_notice),
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
private fun WelcomeEmptyState(
    isConfigured: Boolean,
    isWide: Boolean,
    onConfigureApiKey: () -> Unit,
    onSuggestionClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val suggestions = listOf(
        stringResource(R.string.chat_suggestion_1),
        stringResource(R.string.chat_suggestion_2),
        stringResource(R.string.chat_suggestion_3),
        stringResource(R.string.chat_suggestion_4)
    )

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .testTag("chat_welcome_state"),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(196.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_welcome_hero),
                    contentDescription = stringResource(R.string.chat_welcome_hero_desc),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0x33080C15),
                                    Color(0xCC080C15)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0x3360A5FA),
                        border = BorderStroke(1.dp, Color(0x6693C5FD))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = Color(0xFF93C5FD),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.app_tagline),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFE0F2FE)
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.chat_welcome_headline),
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Text(
                        text = stringResource(R.string.chat_welcome_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFDCE7F9)
                    )
                }
            }
        }

        if (!isConfigured) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("setup_api_key_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Key,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.chat_setup_key_banner_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = stringResource(R.string.chat_setup_key_banner_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                    FilledTonalButton(
                        onClick = onConfigureApiKey,
                        modifier = Modifier.testTag("banner_configure_key_button")
                    ) {
                        Text(stringResource(R.string.chat_setup_key_action))
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.chat_empty_suggestions_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp)
            )

            if (isWide) {
                suggestions.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { prompt ->
                            SuggestionPromptCard(
                                prompt = prompt,
                                onClick = { onSuggestionClick(prompt) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            } else {
                suggestions.forEach { prompt ->
                    SuggestionPromptCard(
                        prompt = prompt,
                        onClick = { onSuggestionClick(prompt) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun SuggestionPromptCard(
    prompt: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.testTag("suggestion_prompt_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = prompt,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ChatErrorBanner(
    error: AppError,
    message: String,
    canRetry: Boolean,
    onRetry: () -> Unit,
    onOpenApiKey: () -> Unit,
    onDismiss: () -> Unit
) {
    val isAuthError = error is AppError.MissingApiKey ||
        error is AppError.InvalidApiKey ||
        error is AppError.Unauthorized

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("chat_error_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            if (isAuthError) {
                TextButton(
                    onClick = onOpenApiKey,
                    modifier = Modifier.testTag("error_configure_key_button")
                ) {
                    Text(stringResource(R.string.chat_setup_key_action))
                }
            } else if (canRetry) {
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.testTag("error_retry_button")
                ) {
                    Text(stringResource(R.string.action_retry))
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_dismiss),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun ModelPickerSheetContent(
    selectedModelId: String,
    models: List<GeminiModelOption> = AppConfig.supportedModels,
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    onSelectModel: (String) -> Unit
) {
    val cleanSelected = AppConfig.normalizeModelId(selectedModelId)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.chat_model_sheet_title),
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "${models.size} live models ready • ${stringResource(R.string.chat_model_sheet_subtitle)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (onRefresh != null) {
                IconButton(
                    onClick = onRefresh,
                    enabled = !isRefreshing,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("refresh_models_button")
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.action_retry)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        models.forEach { model ->
            val isSelected = model.id == cleanSelected
            Surface(
                onClick = { onSelectModel(model.id) },
                shape = RoundedCornerShape(16.dp),
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("model_option_${model.id}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = model.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f, fill = false),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = model.badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = model.id,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = model.tagline,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
