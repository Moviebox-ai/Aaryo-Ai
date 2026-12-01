package com.example.core.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.core.constants.AppConstants
import com.example.core.di.AppContainer
import com.example.presentation.apikey.ApiKeySettingsScreen
import com.example.presentation.apikey.ApiKeySettingsViewModel
import com.example.presentation.chat.ChatScreen
import com.example.presentation.chat.ChatViewModel
import com.example.presentation.home.JarvisHomeScreen
import com.example.presentation.command.JarvisCommandCenterScreen\nimport com.example.presentation.voice.JarvisVoiceAssistantScreen
import com.example.presentation.settings.AppSettingsScreen
import com.example.presentation.settings.SettingsViewModel

@Composable
fun AppNavigation(appContainer: AppContainer) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = AppConstants.ROUTE_HOME,
        enterTransition = {
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = tween(240)
            ) + fadeIn(animationSpec = tween(220))
        },
        exitTransition = {
            fadeOut(animationSpec = tween(180))
        },
        popEnterTransition = {
            fadeIn(animationSpec = tween(200))
        },
        popExitTransition = {
            slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.End,
                animationSpec = tween(240)
            ) + fadeOut(animationSpec = tween(200))
        }
    ) {
        composable(route = AppConstants.ROUTE_HOME) {
            JarvisHomeScreen(
                onOpenChat = { navController.navigate(AppConstants.ROUTE_CHAT) },
                onOpenApiKey = { navController.navigate(AppConstants.ROUTE_API_KEY_SETTINGS) },
                onOpenSettings = { navController.navigate(AppConstants.ROUTE_APP_SETTINGS) },
                onOpenCommandCenter = { navController.navigate(AppConstants.ROUTE_COMMAND_CENTER) },\n                onOpenVoiceAssistant = { navController.navigate(AppConstants.ROUTE_VOICE_ASSISTANT) }
            )
        }

        composable(route = AppConstants.ROUTE_COMMAND_CENTER) {
            JarvisCommandCenterScreen(onBack = { navController.popBackStack() })
        }

        composable(route = AppConstants.ROUTE_VOICE_ASSISTANT) {
            JarvisVoiceAssistantScreen(onBack = { navController.popBackStack() })
        }

        composable(route = AppConstants.ROUTE_CHAT) {
            val chatViewModel: ChatViewModel = viewModel(
                factory = ChatViewModel.provideFactory(
                    sendMessageUseCase = appContainer.sendMessageUseCase,
                    geminiRepository = appContainer.geminiRepository,
                    apiKeyRepository = appContainer.apiKeyRepository,
                    settingsRepository = appContainer.settingsRepository,
                    connectivityMonitor = appContainer.connectivityMonitor
                )
            )
            ChatScreen(
                viewModel = chatViewModel,
                onNavigateToApiKeySettings = {
                    navController.navigate(AppConstants.ROUTE_API_KEY_SETTINGS)
                },
                onNavigateToSettings = {
                    navController.navigate(AppConstants.ROUTE_APP_SETTINGS)
                }
            )
        }

        composable(route = AppConstants.ROUTE_API_KEY_SETTINGS) {
            val apiKeyViewModel: ApiKeySettingsViewModel = viewModel(
                factory = ApiKeySettingsViewModel.provideFactory(
                    apiKeyRepository = appContainer.apiKeyRepository,
                    settingsRepository = appContainer.settingsRepository,
                    validateApiKeyUseCase = appContainer.validateApiKeyUseCase
                )
            )
            ApiKeySettingsScreen(
                viewModel = apiKeyViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(route = AppConstants.ROUTE_APP_SETTINGS) {
            val settingsViewModel: SettingsViewModel = viewModel(
                factory = SettingsViewModel.provideFactory(
                    settingsRepository = appContainer.settingsRepository,
                    apiKeyRepository = appContainer.apiKeyRepository,
                    geminiRepository = appContainer.geminiRepository
                )
            )
            AppSettingsScreen(
                viewModel = settingsViewModel,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToApiKeySettings = {
                    navController.navigate(AppConstants.ROUTE_API_KEY_SETTINGS)
                }
            )
        }
    }
}
