package com.example.core.config

import com.example.core.constants.AppConstants

enum class AppThemeMode(val storageKey: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromStorageKey(value: String?): AppThemeMode =
            entries.firstOrNull { it.storageKey == value } ?: SYSTEM
    }
}

enum class ApiConnectionStatus {
    NOT_CONFIGURED,
    SAVED_UNVERIFIED,
    VALIDATING,
    CONNECTED,
    INVALID
}

data class GeminiModelOption(
    val id: String,
    val displayName: String,
    val tagline: String,
    val badge: String
)

object AppConfig {
    val supportedModels: List<GeminiModelOption> = listOf(
        GeminiModelOption(
            id = "gemini-flash-latest",
            displayName = "Gemini Flash (Latest)",
            tagline = "Always uses Google's latest fast everyday Gemini Flash model",
            badge = "Recommended"
        ),
        GeminiModelOption(
            id = "gemini-pro-latest",
            displayName = "Gemini Pro (Latest)",
            tagline = "Deep reasoning, architecture, and complex coding",
            badge = "Pro"
        ),
        GeminiModelOption(
            id = "gemini-flash-lite-latest",
            displayName = "Gemini Flash-Lite (Latest)",
            tagline = "Ultra-low latency for quick questions and drafts",
            badge = "Fastest"
        ),
        GeminiModelOption(
            id = "gemini-2.5-flash",
            displayName = "Gemini 2.5 Flash",
            tagline = "Specific Gemini 2.5 Flash version (if enabled for your key)",
            badge = "2.5"
        )
    )

    fun normalizeModelId(raw: String): String =
        raw.trim().removePrefix("models/").ifBlank { AppConstants.DEFAULT_MODEL_ID }

    fun modelById(
        id: String,
        availableModels: List<GeminiModelOption> = supportedModels
    ): GeminiModelOption {
        val cleanId = normalizeModelId(id)
        return availableModels.firstOrNull { it.id == cleanId }
            ?: supportedModels.firstOrNull { it.id == cleanId }
            ?: GeminiModelOption(
                id = cleanId,
                displayName = cleanId,
                tagline = "Active Gemini model",
                badge = "Live"
            )
    }
}

data class UserSettings(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val selectedModelId: String = AppConstants.DEFAULT_MODEL_ID,
    val customProxyBaseUrl: String = ""
) {
    val effectiveBaseUrl: String
        get() = customProxyBaseUrl.takeIf { it.isNotBlank() }?.let { url ->
            if (url.endsWith("/")) url else "$url/"
        } ?: AppConstants.GEMINI_BASE_URL
}
