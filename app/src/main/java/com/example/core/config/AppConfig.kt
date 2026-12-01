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
            id = "gemini-2.5-flash",
            displayName = "Gemini 2.5 Flash",
            tagline = "Fast, balanced intelligence for everyday tasks",
            badge = "Recommended"
        ),
        GeminiModelOption(
            id = "gemini-2.5-pro",
            displayName = "Gemini 2.5 Pro",
            tagline = "Deep reasoning, architecture, and complex coding",
            badge = "Pro"
        ),
        GeminiModelOption(
            id = "gemini-2.5-flash-lite",
            displayName = "Gemini 2.5 Flash-Lite",
            tagline = "Ultra-low latency for quick questions and drafts",
            badge = "Fastest"
        ),
        GeminiModelOption(
            id = "gemini-2.0-flash",
            displayName = "Gemini 2.0 Flash",
            tagline = "Stable previous-generation general model",
            badge = "Legacy"
        )
    )

    fun modelById(id: String): GeminiModelOption =
        supportedModels.firstOrNull { it.id == id } ?: GeminiModelOption(
            id = id.ifBlank { AppConstants.DEFAULT_MODEL_ID },
            displayName = id.ifBlank { AppConstants.DEFAULT_MODEL_ID },
            tagline = "Custom Gemini model configuration",
            badge = "Custom"
        )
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
