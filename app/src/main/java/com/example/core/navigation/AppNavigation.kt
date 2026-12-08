package com.example.core.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MicNone
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.constants.AppConstants
import com.example.core.di.AppContainer
import com.example.designsystem.JarvisBottomNavigation
import com.example.designsystem.JarvisNavDestination
import com.example.feature.auth.AuthViewModel
import com.example.feature.auth.LoginScreen
import com.example.feature.auth.OnboardingScreen
import com.example.feature.auth.ProfileSetupScreen
import com.example.feature.auth.SignupScreen
import com.example.feature.auth.SplashScreen
import com.example.feature.auth.WelcomeScreen
import com.example.feature.home.HomeDashboardScreen
import com.example.feature.home.HomeViewModel
import com.example.feature.memory.MemoryCenterScreen
import com.example.feature.memory.MemoryCenterViewModel
import com.example.feature.voice.VoiceAssistantScreen
import com.example.feature.voice.VoiceAssistantViewModel
import com.example.presentation.apikey.ApiKeySettingsScreen
import com.example.presentation.apikey.ApiKeySettingsViewModel
import com.example.presentation.chat.ChatScreen
import com.example.presentation.chat.ChatViewModel
import com.example.presentation.settings.AppSettingsScreen
import com.example.presentation.settings.SettingsViewModel

@Composable
fun AppNavigation(appContainer: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val mainTabs = listOf(
        JarvisNavDestination(
            route = AppConstants.ROUTE_HOME,
            label = "Home",
            selectedIcon = Icons.Rounded.Home,
            unselectedIcon = Icons.Outlined.Home,
            testTag = "nav_tab_home"
        ),
        JarvisNavDestination(
            route = AppConstants.ROUTE_CHAT,
            label = "AI Chat",
            selectedIcon = Icons.AutoMirrored.Rounded.Chat,
            unselectedIcon = Icons.AutoMirrored.Outlined.Chat,
            testTag = "nav_tab_chat"
        ),
        JarvisNavDestination(
            route = AppConstants.ROUTE_VOICE,
            label = "Voice",
            selectedIcon = Icons.Rounded.Mic,
            unselectedIcon = Icons.Outlined.MicNone,
            testTag = "nav_tab_voice"
        ),
        JarvisNavDestination(
            route = AppConstants.ROUTE_APP_SETTINGS,
            label = "Settings",
            selectedIcon = Icons.Rounded.Settings,
            unselectedIcon = Icons.Outlined.Settings,
            testTag = "nav_tab_settings"
        )
    )

    val showBottomBar = currentRoute in mainTabs.map { it.route }

    val authViewModel: AuthViewModel = viewModel(
        factory = AuthViewModel.provideFactory(
            authSessionStore = appContainer.authSessionStore,
            settingsRepository = appContainer.settingsRepository,
            usageStatsRepository = appContainer.usageStatsRepository
        )
    )

    val navigateToMainTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(AppConstants.ROUTE_HOME) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                JarvisBottomNavigation(
                    destinations = mainTabs,
                    currentRoute = currentRoute,
                    onNavigate = navigateToMainTab
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = AppConstants.ROUTE_SPLASH,
            modifier = Modifier.padding(innerPadding),
            enterTransition = {
                slideIntoContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Start,
                    animationSpec = tween(220)
                ) + fadeIn(animationSpec = tween(200))
            },
            exitTransition = {
                fadeOut(animationSpec = tween(160))
            },
            popEnterTransition = {
                fadeIn(animationSpec = tween(180))
            },
            popExitTransition = {
                slideOutOfContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.End,
                    animationSpec = tween(220)
                ) + fadeOut(animationSpec = tween(180))
            }
        ) {
            composable(route = AppConstants.ROUTE_SPLASH) {
                SplashScreen(
                    viewModel = authViewModel,
                    onNavigateToWelcome = {
                        navController.navigate(AppConstants.ROUTE_WELCOME) {
                            popUpTo(AppConstants.ROUTE_SPLASH) { inclusive = true }
                        }
                    },
                    onNavigateToLogin = {
                        navController.navigate(AppConstants.ROUTE_LOGIN) {
                            popUpTo(AppConstants.ROUTE_SPLASH) { inclusive = true }
                        }
                    },
                    onNavigateToProfileSetup = {
                        navController.navigate(AppConstants.ROUTE_PROFILE_SETUP) {
                            popUpTo(AppConstants.ROUTE_SPLASH) { inclusive = true }
                        }
                    },
                    onNavigateToHome = {
                        navController.navigate(AppConstants.ROUTE_HOME) {
                            popUpTo(AppConstants.ROUTE_SPLASH) { inclusive = true }
                        }
                    }
                )
            }

            composable(route = AppConstants.ROUTE_WELCOME) {
                WelcomeScreen(
                    onGetStarted = {
                        navController.navigate(AppConstants.ROUTE_ONBOARDING)
                    },
                    onLoginClick = {
                        authViewModel.completeOnboarding {
                            navController.navigate(AppConstants.ROUTE_LOGIN)
                        }
                    },
                    onGuestModeClick = {
                        authViewModel.continueAsGuest {
                            navController.navigate(AppConstants.ROUTE_HOME) {
                                popUpTo(navController.graph.findStartDestination().id) { inclusive = true }
                            }
                        }
                    }
                )
            }

            composable(route = AppConstants.ROUTE_ONBOARDING) {
                OnboardingScreen(
                    onFinishOnboarding = {
                        authViewModel.completeOnboarding {
                            navController.navigate(AppConstants.ROUTE_LOGIN) {
                                popUpTo(AppConstants.ROUTE_WELCOME) { inclusive = false }
                            }
                        }
                    },
                    onSkip = {
                        authViewModel.completeOnboarding {
                            navController.navigate(AppConstants.ROUTE_LOGIN)
                        }
                    }
                )
            }

            composable(route = AppConstants.ROUTE_LOGIN) {
                LoginScreen(
                    viewModel = authViewModel,
                    onLoginSuccess = {
                        navController.navigate(AppConstants.ROUTE_HOME) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onNavigateToSignup = {
                        navController.navigate(AppConstants.ROUTE_SIGNUP)
                    },
                    onGuestMode = {
                        navController.navigate(AppConstants.ROUTE_HOME) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                )
            }

            composable(route = AppConstants.ROUTE_SIGNUP) {
                SignupScreen(
                    viewModel = authViewModel,
                    onSignupSuccess = {
                        navController.navigate(AppConstants.ROUTE_PROFILE_SETUP) {
                            popUpTo(AppConstants.ROUTE_LOGIN) { inclusive = true }
                        }
                    },
                    onNavigateBackToLogin = { navController.popBackStack() }
                )
            }

            composable(route = AppConstants.ROUTE_PROFILE_SETUP) {
                ProfileSetupScreen(
                    viewModel = authViewModel,
                    onSetupComplete = {
                        navController.navigate(AppConstants.ROUTE_HOME) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                )
            }

            composable(route = AppConstants.ROUTE_HOME) {
                val homeViewModel: HomeViewModel = viewModel(
                    factory = HomeViewModel.provideFactory(
                        authSessionStore = appContainer.authSessionStore,
                        settingsRepository = appContainer.settingsRepository,
                        apiKeyRepository = appContainer.apiKeyRepository,
                        chatHistoryDataSource = appContainer.chatHistoryDataSource,
                        usageStatsRepository = appContainer.usageStatsRepository,
                        connectivityMonitor = appContainer.connectivityMonitor,
                        memoryRepository = appContainer.memoryRepository
                    )
                )
                HomeDashboardScreen(
                    viewModel = homeViewModel,
                    onOpenChat = { navigateToMainTab(AppConstants.ROUTE_CHAT) },
                    onOpenVoice = { navigateToMainTab(AppConstants.ROUTE_VOICE) },
                    onOpenApiKey = { navController.navigate(AppConstants.ROUTE_API_KEY_SETTINGS) },
                    onOpenSettings = { navigateToMainTab(AppConstants.ROUTE_APP_SETTINGS) },
                    onEditProfile = { navController.navigate(AppConstants.ROUTE_PROFILE_SETUP) },
                    onLoggedOut = {
                        navController.navigate(AppConstants.ROUTE_LOGIN) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onOpenMemory = { navController.navigate(AppConstants.ROUTE_MEMORY_CENTER) }
                )
            }

            composable(route = AppConstants.ROUTE_CHAT) {
                val chatViewModel: ChatViewModel = viewModel(
                    factory = ChatViewModel.provideFactory(
                        sendMessageUseCase = appContainer.sendMessageUseCase,
                        geminiRepository = appContainer.geminiRepository,
                        apiKeyRepository = appContainer.apiKeyRepository,
                        settingsRepository = appContainer.settingsRepository,
                        connectivityMonitor = appContainer.connectivityMonitor,
                        chatHistoryDataSource = appContainer.chatHistoryDataSource,
                        memoryRepository = appContainer.memoryRepository,
                        ttsController = appContainer.textToSpeechController,
                        attachmentResolver = appContainer.attachmentContentResolver
                    )
                )
                ChatScreen(
                    viewModel = chatViewModel,
                    onNavigateToApiKeySettings = {
                        navController.navigate(AppConstants.ROUTE_API_KEY_SETTINGS)
                    },
                    onNavigateToSettings = {
                        navigateToMainTab(AppConstants.ROUTE_APP_SETTINGS)
                    },
                    onNavigateToMemoryCenter = {
                        navController.navigate(AppConstants.ROUTE_MEMORY_CENTER)
                    }
                )
            }

            composable(route = AppConstants.ROUTE_VOICE) {
                val voiceViewModel: VoiceAssistantViewModel = viewModel(
                    factory = VoiceAssistantViewModel.provideFactory(
                        speechController = appContainer.speechRecognizerController,
                        ttsController = appContainer.textToSpeechController,
                        soundEffectsPlayer = appContainer.soundEffectsPlayer,
                        voiceTaskExecutor = appContainer.voiceTaskExecutor,
                        notesStore = appContainer.localNotesStore,
                        remindersStore = appContainer.localRemindersStore,
                        geminiRepository = appContainer.geminiRepository,
                        settingsRepository = appContainer.settingsRepository,
                        usageStatsRepository = appContainer.usageStatsRepository,
                        connectivityMonitor = appContainer.connectivityMonitor,
                        authSessionStore = appContainer.authSessionStore,
                        deviceController = appContainer.deviceController
                    )
                )
                VoiceAssistantScreen(
                    viewModel = voiceViewModel,
                    onOpenChat = { navigateToMainTab(AppConstants.ROUTE_CHAT) }
                )
            }

            composable(route = AppConstants.ROUTE_MEMORY_CENTER) {
                val memoryViewModel: MemoryCenterViewModel = viewModel(
                    factory = MemoryCenterViewModel.provideFactory(
                        memoryRepository = appContainer.memoryRepository
                    )
                )
                MemoryCenterScreen(
                    viewModel = memoryViewModel,
                    onNavigateBack = { navController.popBackStack() }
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
                    onNavigateBack = { navigateToMainTab(AppConstants.ROUTE_HOME) },
                    onNavigateToApiKeySettings = {
                        navController.navigate(AppConstants.ROUTE_API_KEY_SETTINGS)
                    },
                    onNavigateToMemoryCenter = {
                        navController.navigate(AppConstants.ROUTE_MEMORY_CENTER)
                    }
                )
            }
        }
    }
}
