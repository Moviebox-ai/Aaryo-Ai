package com.example.presentation.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.core.config.ApiConnectionStatus
import com.example.core.config.AppConfig
import com.example.core.config.AppThemeMode
import com.example.presentation.chat.ModelPickerSheetContent
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGemChatExtendedColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToApiKeySettings: () -> Unit,
    onNavigateToMemoryCenter: (() -> Unit)? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var showModelSheet by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var showProxyDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

    val activeModel = remember(uiState.userSettings.selectedModelId, uiState.availableModels) {
        AppConfig.modelById(uiState.userSettings.selectedModelId, uiState.availableModels)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_screen_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.nav_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Gemini API Section
                SettingsSection(title = stringResource(R.string.settings_section_connection)) {
                    SettingsRowItem(
                        icon = Icons.Outlined.Key,
                        title = stringResource(R.string.settings_api_key_title),
                        subtitle = connectionStatusLabel(uiState.connectionStatus),
                        trailingBadge = {
                            ConnectionStatusPill(status = uiState.connectionStatus)
                        },
                        onClick = onNavigateToApiKeySettings,
                        testTag = "settings_api_key_row"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsRowItem(
                        icon = Icons.Outlined.AutoAwesome,
                        title = stringResource(R.string.settings_model_title),
                        subtitle = activeModel.displayName,
                        onClick = {
                            showModelSheet = true
                            viewModel.refreshAvailableModels()
                        },
                        testTag = "settings_model_row"
                    )
                }

                // Appearance Section
                SettingsSection(title = stringResource(R.string.settings_section_appearance)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_theme_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                        val options = listOf(
                            AppThemeMode.SYSTEM to stringResource(R.string.settings_theme_system),
                            AppThemeMode.LIGHT to stringResource(R.string.settings_theme_light),
                            AppThemeMode.DARK to stringResource(R.string.settings_theme_dark)
                        )
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            options.forEachIndexed { index, (mode, label) ->
                                SegmentedButton(
                                    selected = uiState.userSettings.themeMode == mode,
                                    onClick = { viewModel.setThemeMode(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = options.size
                                    ),
                                    modifier = Modifier.testTag("theme_option_${mode.storageKey}")
                                ) {
                                    Text(label)
                                }
                            }
                        }

                        Text(
                            text = "HUD Accent Color",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            com.example.core.config.HudAccentPreset.entries.forEach { preset ->
                                val selected = uiState.userSettings.accentPreset == preset
                                Surface(
                                    onClick = { viewModel.setAccentPreset(preset) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = androidx.compose.ui.graphics.Color(preset.primaryHex).copy(
                                        alpha = if (selected) 0.25f else 0.10f
                                    ),
                                    border = BorderStroke(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = androidx.compose.ui.graphics.Color(preset.primaryHex)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .testTag("accent_preset_${preset.storageKey}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = preset.displayName.split(" ").first(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Intelligence & Voice Section
                SettingsSection(title = stringResource(R.string.settings_section_intelligence)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_personality_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                        com.example.core.config.AiPersonalityMode.entries.forEach { mode ->
                            androidx.compose.material3.FilterChip(
                                selected = uiState.userSettings.personalityMode == mode,
                                onClick = { viewModel.setPersonalityMode(mode) },
                                label = { Text(mode.displayName) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Text(
                            text = stringResource(R.string.settings_language_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            com.example.core.config.AssistantLanguage.entries.forEach { lang ->
                                androidx.compose.material3.FilterChip(
                                    selected = uiState.userSettings.language == lang,
                                    onClick = { viewModel.setLanguage(lang) },
                                    label = { Text(lang.displayName) }
                                )
                            }
                        }
                        Text(
                            text = "Creativity (Temperature): ${String.format(java.util.Locale.US, "%.1f", uiState.userSettings.temperature)}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        androidx.compose.material3.Slider(
                            value = uiState.userSettings.temperature,
                            onValueChange = { temp ->
                                viewModel.setGenerationConfig(temp, uiState.userSettings.maxOutputTokens)
                            },
                            valueRange = 0.0f..1.5f
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Hands-Free \"Hello Aaryo\" Mic",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Automatically listen for \"Hello Aaryo\" on the Voice screen",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            androidx.compose.material3.Switch(
                                checked = uiState.userSettings.handsFreeWakeWordEnabled,
                                onCheckedChange = { viewModel.setHandsFreeWakeWordEnabled(it) }
                            )
                        }
                    }
                }

                // Conversation & Memory Section
                SettingsSection(title = stringResource(R.string.settings_section_conversation)) {
                    if (onNavigateToMemoryCenter != null) {
                        SettingsRowItem(
                            icon = Icons.Outlined.Psychology,
                            title = "AI Memory Core",
                            subtitle = "Manage persistent user preferences and facts for Gemini",
                            onClick = onNavigateToMemoryCenter,
                            testTag = "settings_memory_row"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    SettingsRowItem(
                        icon = Icons.Outlined.DeleteSweep,
                        title = stringResource(R.string.settings_clear_chat_title),
                        subtitle = if (uiState.messageCount > 0) {
                            "${stringResource(R.string.settings_clear_chat_subtitle)} (${uiState.messageCount})"
                        } else {
                            stringResource(R.string.settings_clear_chat_subtitle)
                        },
                        onClick = { showClearDialog = true },
                        testTag = "settings_clear_chat_row"
                    )
                }

                // Architecture & Proxy Section
                SettingsSection(title = stringResource(R.string.settings_section_advanced)) {
                    SettingsRowItem(
                        icon = Icons.Outlined.CloudSync,
                        title = stringResource(R.string.settings_proxy_title),
                        subtitle = uiState.userSettings.customProxyBaseUrl.ifBlank {
                            stringResource(R.string.settings_proxy_default)
                        },
                        onClick = { showProxyDialog = true },
                        testTag = "settings_proxy_row"
                    )
                }

                // About & Privacy Section
                SettingsSection(title = stringResource(R.string.settings_section_about)) {
                    SettingsRowItem(
                        icon = Icons.Outlined.PrivacyTip,
                        title = stringResource(R.string.settings_privacy_title),
                        subtitle = stringResource(R.string.settings_privacy_subtitle),
                        onClick = { showPrivacyDialog = true },
                        testTag = "settings_privacy_row"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsRowItem(
                        icon = Icons.Outlined.Info,
                        title = stringResource(R.string.settings_about_title),
                        subtitle = stringResource(
                            R.string.settings_about_subtitle,
                            BuildConfig.VERSION_NAME
                        ),
                        onClick = { showAboutDialog = true },
                        testTag = "settings_about_row"
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showModelSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showModelSheet = false },
            sheetState = sheetState
        ) {
            ModelPickerSheetContent(
                selectedModelId = uiState.userSettings.selectedModelId,
                models = uiState.availableModels,
                isRefreshing = uiState.isRefreshingModels,
                onRefresh = viewModel::refreshAvailableModels,
                onSelectModel = { modelId ->
                    viewModel.setSelectedModel(modelId)
                    showModelSheet = false
                }
            )
        }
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
                    modifier = Modifier.testTag("settings_confirm_clear_chat_button")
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

    if (showProxyDialog) {
        ProxyConfigDialog(
            currentUrl = uiState.userSettings.customProxyBaseUrl,
            onDismiss = { showProxyDialog = false },
            onSave = { newUrl ->
                val valid = viewModel.updateCustomProxyUrl(newUrl)
                if (valid) showProxyDialog = false
                valid
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text(stringResource(R.string.settings_privacy_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = stringResource(R.string.privacy_policy_content),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showPrivacyDialog = false }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("${stringResource(R.string.app_name)} ${BuildConfig.VERSION_NAME}") },
            text = {
                Text(
                    text = stringResource(R.string.about_app_content),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(onClick = { showAboutDialog = false }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp)
        )
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsRowItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
    trailingBadge: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (trailingBadge != null) {
            trailingBadge()
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ConnectionStatusPill(status: ApiConnectionStatus) {
    val extendedColors = LocalGemChatExtendedColors.current
    val (bg, fg, label) = when (status) {
        ApiConnectionStatus.CONNECTED -> Triple(
            extendedColors.statusConnectedContainer,
            extendedColors.statusConnected,
            "Active"
        )
        ApiConnectionStatus.SAVED_UNVERIFIED -> Triple(
            extendedColors.statusWarningContainer,
            extendedColors.statusWarning,
            "Saved"
        )
        ApiConnectionStatus.VALIDATING -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.primary,
            "Checking"
        )
        ApiConnectionStatus.INVALID -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.error,
            "Invalid"
        )
        ApiConnectionStatus.NOT_CONFIGURED -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
            "None"
        )
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun connectionStatusLabel(status: ApiConnectionStatus): String {
    return when (status) {
        ApiConnectionStatus.CONNECTED -> stringResource(R.string.api_key_status_connected)
        ApiConnectionStatus.SAVED_UNVERIFIED -> stringResource(R.string.api_key_status_saved_unverified)
        ApiConnectionStatus.VALIDATING -> stringResource(R.string.api_key_status_validating)
        ApiConnectionStatus.INVALID -> stringResource(R.string.api_key_status_invalid)
        ApiConnectionStatus.NOT_CONFIGURED -> stringResource(R.string.api_key_status_missing)
    }
}

@Composable
private fun ProxyConfigDialog(
    currentUrl: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Boolean
) {
    var text by remember(currentUrl) { mutableStateOf(currentUrl) }
    var isInvalid by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_proxy_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.settings_proxy_dialog_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        isInvalid = false
                    },
                    label = { Text(stringResource(R.string.settings_proxy_input_label)) },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.settings_proxy_input_placeholder),
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    },
                    singleLine = true,
                    isError = isInvalid,
                    supportingText = if (isInvalid) {
                        { Text(stringResource(R.string.settings_proxy_invalid_url)) }
                    } else {
                        null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("proxy_url_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!onSave(text)) {
                        isInvalid = true
                    }
                },
                modifier = Modifier.testTag("save_proxy_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            Row {
                if (currentUrl.isNotBlank()) {
                    TextButton(
                        onClick = { onSave("") }
                    ) {
                        Text(stringResource(R.string.settings_proxy_reset))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }
    )
}
