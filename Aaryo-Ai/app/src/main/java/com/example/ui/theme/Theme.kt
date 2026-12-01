package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.core.config.AppThemeMode

data class GemChatExtendedColors(
    val statusConnected: Color,
    val statusConnectedContainer: Color,
    val statusWarning: Color,
    val statusWarningContainer: Color,
    val userBubbleBackground: Color,
    val userBubbleContent: Color,
    val aiBubbleBackground: Color,
    val aiBubbleBorder: Color
)

val LocalGemChatExtendedColors = staticCompositionLocalOf {
    GemChatExtendedColors(
        statusConnected = StatusConnectedLight,
        statusConnectedContainer = StatusConnectedContainerLight,
        statusWarning = StatusWarningLight,
        statusWarningContainer = StatusWarningContainerLight,
        userBubbleBackground = CobaltPrimaryLight,
        userBubbleContent = OnCobaltPrimaryLight,
        aiBubbleBackground = SurfaceContainerLowestLight,
        aiBubbleBorder = OutlineVariantLight
    )
}

private val LightColorScheme = lightColorScheme(
    primary = CobaltPrimaryLight,
    onPrimary = OnCobaltPrimaryLight,
    primaryContainer = CobaltContainerLight,
    onPrimaryContainer = OnCobaltContainerLight,
    secondary = AuroraSecondaryLight,
    onSecondary = OnAuroraSecondaryLight,
    secondaryContainer = AuroraContainerLight,
    onSecondaryContainer = OnAuroraContainerLight,
    tertiary = IndigoTertiaryLight,
    onTertiary = OnIndigoTertiaryLight,
    tertiaryContainer = IndigoContainerLight,
    onTertiaryContainer = OnIndigoTertiaryContainerLight,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    background = BackgroundLight,
    onBackground = OnBackgroundLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    surfaceContainerLowest = SurfaceContainerLowestLight,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    surfaceContainerHighest = SurfaceContainerHighestLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight
)

private val DarkColorScheme = darkColorScheme(
    primary = CobaltPrimaryDark,
    onPrimary = OnCobaltPrimaryDark,
    primaryContainer = CobaltContainerDark,
    onPrimaryContainer = OnCobaltContainerDark,
    secondary = AuroraSecondaryDark,
    onSecondary = OnAuroraSecondaryDark,
    secondaryContainer = AuroraContainerDark,
    onSecondaryContainer = OnAuroraContainerDark,
    tertiary = IndigoTertiaryDark,
    onTertiary = OnIndigoTertiaryDark,
    tertiaryContainer = IndigoContainerDark,
    onTertiaryContainer = OnIndigoTertiaryContainerDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    background = BackgroundDark,
    onBackground = OnBackgroundDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    surfaceContainerLowest = SurfaceContainerLowestDark,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    surfaceContainerHighest = SurfaceContainerHighestDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark
)

private val LightExtendedColors = GemChatExtendedColors(
    statusConnected = StatusConnectedLight,
    statusConnectedContainer = StatusConnectedContainerLight,
    statusWarning = StatusWarningLight,
    statusWarningContainer = StatusWarningContainerLight,
    userBubbleBackground = CobaltPrimaryLight,
    userBubbleContent = OnCobaltPrimaryLight,
    aiBubbleBackground = SurfaceContainerLowestLight,
    aiBubbleBorder = OutlineVariantLight
)

private val DarkExtendedColors = GemChatExtendedColors(
    statusConnected = StatusConnectedDark,
    statusConnectedContainer = StatusConnectedContainerDark,
    statusWarning = StatusWarningDark,
    statusWarningContainer = StatusWarningContainerDark,
    userBubbleBackground = CobaltContainerDark,
    userBubbleContent = OnCobaltContainerDark,
    aiBubbleBackground = SurfaceContainerLowDark,
    aiBubbleBorder = OutlineVariantDark
)

@Composable
fun GemChatTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val colorScheme = if (useDarkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (useDarkTheme) DarkExtendedColors else LightExtendedColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !useDarkTheme
                    isAppearanceLightNavigationBars = !useDarkTheme
                }
            }
        }
    }

    CompositionLocalProvider(LocalGemChatExtendedColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = GemChatTypography,
            shapes = GemChatShapes,
            content = content
        )
    }
}
