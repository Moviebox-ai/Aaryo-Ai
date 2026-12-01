package com.example.feature.auth

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.designsystem.JarvisAIVisualizer
import com.example.designsystem.JarvisLoadingAnimation
import com.example.ui.components.AiCoreState
import com.example.ui.components.HudBackdrop
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    viewModel: AuthViewModel,
    onNavigateToWelcome: () -> Unit,
    onNavigateToLogin: () -> Unit,
    onNavigateToProfileSetup: () -> Unit,
    onNavigateToHome: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scale = remember { Animatable(0.84f) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        scale.animateTo(1f, animationSpec = tween(650, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        alpha.animateTo(1f, animationSpec = tween(550))
    }

    LaunchedEffect(uiState.isReady) {
        if (!uiState.isReady) return@LaunchedEffect
        delay(1250L)
        val session = uiState.session
        val settings = uiState.settings
        when {
            session.hasActiveAccess && session.profileCompleted -> onNavigateToHome()
            session.hasActiveAccess && !session.profileCompleted -> onNavigateToProfileSetup()
            settings.hasCompletedOnboarding -> onNavigateToLogin()
            else -> onNavigateToWelcome()
        }
    }

    HudBackdrop(
        modifier = Modifier
            .fillMaxSize()
            .testTag("splash_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(24.dp)
                .alpha(alpha.value)
                .scale(scale.value),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            JarvisAIVisualizer(
                state = AiCoreState.PROCESSING,
                size = 210.dp,
                centerLabel = "AARYO",
                contentDesc = "Aaryo AI Jarvis Core Splash"
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "AARYO AI",
                style = MaterialTheme.typography.displayLarge.copy(letterSpacing = 5.sp),
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "J.A.R.V.I.S. PERSONAL INTELLIGENCE OS",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    letterSpacing = 2.sp
                ),
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(36.dp))
            JarvisLoadingAnimation(label = "INITIALIZING NEURAL CORE…")
        }
    }
}
