package com.example.core.config

import com.example.core.constants.AppConstants

enum class AppThemeMode(val storageKey: String) {
    DARK("dark"),
    LIGHT("light"),
    SYSTEM("system");

    companion object {
        fun fromStorageKey(value: String?): AppThemeMode =
            entries.firstOrNull { it.storageKey == value } ?: DARK
    }
}

enum class HudAccentPreset(
    val storageKey: String,
    val displayName: String,
    val primaryHex: Long,
    val secondaryHex: Long
) {
    CYAN("cyan", "Arc Cyan", 0xFF16D9E8, 0xFF398BFF),
    ELECTRIC_BLUE("electric_blue", "Electric Cobalt", 0xFF398BFF, 0xFF16D9E8),
    VIOLET("violet", "Neon Purple", 0xFFA855F7, 0xFF38BDF8),
    EMERALD("emerald", "Matrix Emerald", 0xFF22C55E, 0xFF16D9E8),
    AMBER("amber", "Solar Amber", 0xFFFFB84D, 0xFF398BFF);

    companion object {
        fun fromStorageKey(value: String?): HudAccentPreset =
            entries.firstOrNull { it.storageKey == value } ?: VIOLET
    }
}

enum class AssistantLanguage(
    val storageKey: String,
    val displayName: String,
    val localeTag: String
) {
    BILINGUAL("bilingual", "English + Hindi", "en-IN"),
    ENGLISH("en", "English", "en-US"),
    HINDI("hi", "हिन्दी (Hindi)", "hi-IN");

    companion object {
        fun fromStorageKey(value: String?): AssistantLanguage =
            entries.firstOrNull { it.storageKey == value } ?: BILINGUAL
    }
}

enum class AiPersonalityMode(
    val storageKey: String,
    val displayName: String,
    val subtitle: String
) {
    JARVIS(
        storageKey = "jarvis",
        displayName = "Aaru Protocol (J.A.R.V.I.S.-inspired)",
        subtitle = "Calm, intelligent, respectful futuristic personal AI"
    ),
    EXECUTIVE(
        storageKey = "executive",
        displayName = "Executive Briefing",
        subtitle = "Ultra-concise, structured, action-first answers"
    ),
    ARCHITECT(
        storageKey = "architect",
        displayName = "Systems Architect",
        subtitle = "Deep engineering precision, code clarity, and trade-offs"
    ),
    MENTOR(
        storageKey = "mentor",
        displayName = "Patient Mentor",
        subtitle = "Step-by-step explanations with clear examples"
    );

    companion object {
        fun fromStorageKey(value: String?): AiPersonalityMode =
            entries.firstOrNull { it.storageKey == value } ?: JARVIS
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
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val accentPreset: HudAccentPreset = HudAccentPreset.VIOLET,
    val selectedModelId: String = AppConstants.DEFAULT_MODEL_ID,
    val customProxyBaseUrl: String = "",
    val language: AssistantLanguage = AssistantLanguage.BILINGUAL,
    val speechSpeed: Float = 1.0f,
    val autoSpeakReplies: Boolean = true,
    val handsFreeWakeWordEnabled: Boolean = true,
    val backgroundWakeWordEnabled: Boolean = false,
    val soundEffectsEnabled: Boolean = true,
    val personalityMode: AiPersonalityMode = AiPersonalityMode.JARVIS,
    val temperature: Float = 0.7f,
    val maxOutputTokens: Int = 2048,
    val customSystemInstruction: String = "",
    val hasCompletedOnboarding: Boolean = false
) {
    val effectiveBaseUrl: String
        get() = customProxyBaseUrl.takeIf { it.isNotBlank() }?.let { url ->
            if (url.endsWith("/")) url else "$url/"
        } ?: AppConstants.GEMINI_BASE_URL
}
