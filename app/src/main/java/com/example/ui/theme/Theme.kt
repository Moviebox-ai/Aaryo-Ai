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
    val aiBubbleBorder: Color,
    val hudGlowCyan: Color,
    val hudElectricBlue: Color,
    val hudAmber: Color,
    val hudGlassSurface: Color,
    val hudGlassBorder: Color,
    val hudGridLine: Color,
    val isDark: Boolean
)

val LocalGemChatExtendedColors = staticCompositionLocalOf {
    DarkExtendedColors
}

private val LightColorScheme = lightColorScheme(
    primary = HudCyanLight,
    onPrimary = HudOnCyanLight,
    primaryContainer = HudCyanContainerLight,
    onPrimaryContainer = HudOnCyanContainerLight,
    secondary = HudBlueLight,
    onSecondary = HudOnBlueLight,
    secondaryContainer = HudBlueContainerLight,
    onSecondaryContainer = HudOnBlueContainerLight,
    tertiary = HudAmberLight,
    onTertiary = HudOnAmberLight,
    tertiaryContainer = HudAmberContainerLight,
    onTertiaryContainer = HudOnAmberContainerLight,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    background = HudLightBg,
    onBackground = HudTextLight,
    surface = HudLightBg,
    onSurface = HudTextLight,
    surfaceVariant = HudLightPanelLow,
    onSurfaceVariant = HudTextSecondaryLight,
    surfaceContainerLowest = HudLightPanel,
    surfaceContainerLow = HudLightPanel,
    surfaceContainer = HudLightPanelLow,
    surfaceContainerHigh = HudLightPanelHigh,
    surfaceContainerHighest = HudLightPanelHighest,
    outline = HudOutlineLight,
    outlineVariant = HudOutlineSubtleLight
)

private val DarkColorScheme = darkColorScheme(
    primary = HudCyanPrimary,
    onPrimary = HudOnCyanPrimary,
    primaryContainer = HudCyanContainer,
    onPrimaryContainer = HudOnCyanContainer,
    secondary = HudElectricBlue,
    onSecondary = HudOnElectricBlue,
    secondaryContainer = HudElectricBlueContainer,
    onSecondaryContainer = HudOnElectricBlueContainer,
    tertiary = HudAmberAccent,
    onTertiary = HudOnAmberAccent,
    tertiaryContainer = HudAmberContainer,
    onTertiaryContainer = HudOnAmberContainer,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    background = HudVoidDark,
    onBackground = HudTextPrimary,
    surface = HudVoidDark,
    onSurface = HudTextPrimary,
    surfaceVariant = HudPanelElevatedDark,
    onSurfaceVariant = HudTextSecondary,
    surfaceContainerLowest = HudVoidDark,
    surfaceContainerLow = HudPanelDark,
    surfaceContainer = HudPanelElevatedDark,
    surfaceContainerHigh = HudPanelHighDark,
    surfaceContainerHighest = HudPanelHighestDark,
    outline = HudOutlineDark,
    outlineVariant = HudOutlineSubtleDark
)

private val LightExtendedColors = GemChatExtendedColors(
    statusConnected = StatusConnectedLight,
    statusConnectedContainer = StatusConnectedContainerLight,
    statusWarning = StatusWarningLight,
    statusWarningContainer = StatusWarningContainerLight,
    userBubbleBackground = HudCyanLight,
    userBubbleContent = HudOnCyanLight,
    aiBubbleBackground = HudLightPanel,
    aiBubbleBorder = HudOutlineLight,
    hudGlowCyan = HudCyanLight,
    hudElectricBlue = HudBlueLight,
    hudAmber = HudAmberLight,
    hudGlassSurface = Color(0xE8FFFFFF),
    hudGlassBorder = Color(0x66007799),
    hudGridLine = Color(0x14007799),
    isDark = false
)

private val DarkExtendedColors = GemChatExtendedColors(
    statusConnected = StatusConnectedDark,
    statusConnectedContainer = StatusConnectedContainerDark,
    statusWarning = StatusWarningDark,
    statusWarningContainer = StatusWarningContainerDark,
    userBubbleBackground = Color(0xFF0A3A52),
    userBubbleContent = HudTextPrimary,
    aiBubbleBackground = Color(0xD907131D),
    aiBubbleBorder = Color(0x5555E6FF),
    hudGlowCyan = HudCyanPrimary,
    hudElectricBlue = HudElectricBlue,
    hudAmber = HudAmberAccent,
    hudGlassSurface = Color(0xCC07131D),
    hudGlassBorder = Color(0x4D55E6FF),
    hudGridLine = Color(0x1455E6FF),
    isDark = true
)

@Composable
fun GemChatTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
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
