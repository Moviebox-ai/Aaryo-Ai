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
import com.example.core.config.HudAccentPreset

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
    val hudViolet: Color,
    val hudAmber: Color,
    val hudGlassSurface: Color,
    val hudGlassBorder: Color,
    val hudGridLine: Color,
    val isDark: Boolean
)

val LocalGemChatExtendedColors = staticCompositionLocalOf {
    DarkExtendedColors(HudAccentPreset.VIOLET)
}

private fun buildLightColorScheme(accent: HudAccentPreset) = lightColorScheme(
    primary = when (accent) {
        HudAccentPreset.CYAN -> HudCyanLight
        HudAccentPreset.ELECTRIC_BLUE -> HudBlueLight
        HudAccentPreset.VIOLET -> Color(0xFF6D28D9)
        HudAccentPreset.EMERALD -> Color(0xFF15803D)
        HudAccentPreset.AMBER -> HudAmberLight
    },
    onPrimary = HudOnCyanLight,
    primaryContainer = HudCyanContainerLight,
    onPrimaryContainer = HudOnCyanContainerLight,
    secondary = HudBlueLight,
    onSecondary = HudOnBlueLight,
    secondaryContainer = HudBlueContainerLight,
    onSecondaryContainer = HudOnBlueContainerLight,
    tertiary = HudVioletAccent,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFEDE9FE),
    onTertiaryContainer = Color(0xFF2E1065),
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

private fun buildDarkColorScheme(accent: HudAccentPreset) = darkColorScheme(
    primary = Color(accent.primaryHex),
    onPrimary = HudOnCyanPrimary,
    primaryContainer = HudCyanContainer,
    onPrimaryContainer = HudOnCyanContainer,
    secondary = Color(accent.secondaryHex),
    onSecondary = HudOnElectricBlue,
    secondaryContainer = HudElectricBlueContainer,
    onSecondaryContainer = HudOnElectricBlueContainer,
    tertiary = HudVioletAccent,
    onTertiary = HudOnVioletAccent,
    tertiaryContainer = HudVioletContainer,
    onTertiaryContainer = HudOnVioletContainer,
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

private fun LightExtendedColors(accent: HudAccentPreset) = GemChatExtendedColors(
    statusConnected = StatusConnectedLight,
    statusConnectedContainer = StatusConnectedContainerLight,
    statusWarning = StatusWarningLight,
    statusWarningContainer = StatusWarningContainerLight,
    userBubbleBackground = when (accent) {
        HudAccentPreset.CYAN -> HudCyanLight
        HudAccentPreset.ELECTRIC_BLUE -> HudBlueLight
        HudAccentPreset.VIOLET -> Color(0xFF6D28D9)
        HudAccentPreset.EMERALD -> Color(0xFF15803D)
        HudAccentPreset.AMBER -> HudAmberLight
    },
    userBubbleContent = HudOnCyanLight,
    aiBubbleBackground = HudLightPanel,
    aiBubbleBorder = HudOutlineLight,
    hudGlowCyan = Color(accent.primaryHex),
    hudElectricBlue = Color(accent.secondaryHex),
    hudViolet = HudVioletAccent,
    hudAmber = HudAmberLight,
    hudGlassSurface = Color(0xEBFFFFFF),
    hudGlassBorder = Color(0x55007B8A),
    hudGridLine = Color(0x14007B8A),
    isDark = false
)

private fun DarkExtendedColors(accent: HudAccentPreset): GemChatExtendedColors {
    val primaryColor = Color(accent.primaryHex)
    val secondaryColor = Color(accent.secondaryHex)
    return GemChatExtendedColors(
        statusConnected = StatusConnectedDark,
        statusConnectedContainer = StatusConnectedContainerDark,
        statusWarning = StatusWarningDark,
        statusWarningContainer = StatusWarningContainerDark,
        userBubbleBackground = primaryColor.copy(alpha = 0.22f),
        userBubbleContent = HudTextPrimary,
        aiBubbleBackground = Color(0xE6130D20),
        aiBubbleBorder = primaryColor.copy(alpha = 0.35f),
        hudGlowCyan = primaryColor,
        hudElectricBlue = secondaryColor,
        hudViolet = HudVioletAccent,
        hudAmber = HudAmberAccent,
        hudGlassSurface = Color(0xD9130D20),
        hudGlassBorder = primaryColor.copy(alpha = 0.30f),
        hudGridLine = primaryColor.copy(alpha = 0.08f),
        isDark = true
    )
}

@Composable
fun GemChatTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    accentPreset: HudAccentPreset = HudAccentPreset.VIOLET,
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val colorScheme = if (useDarkTheme) buildDarkColorScheme(accentPreset) else buildLightColorScheme(accentPreset)
    val extendedColors = if (useDarkTheme) DarkExtendedColors(accentPreset) else LightExtendedColors(accentPreset)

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
