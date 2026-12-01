package com.example.core.constants

object AppConstants {
    const val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/"
    const val GOOGLE_AI_STUDIO_URL = "https://aistudio.google.com/apikey"
    const val GOOGLE_WEB_SEARCH_BASE = "https://www.google.com/search?q="

    const val API_KEY_HEADER = "x-goog-api-key"
    const val DEFAULT_MODEL_ID = "gemini-flash-latest"

    const val CONNECT_TIMEOUT_SECONDS = 20L
    const val READ_TIMEOUT_SECONDS = 60L
    const val WRITE_TIMEOUT_SECONDS = 30L
    const val CALL_TIMEOUT_SECONDS = 90L

    const val SECURE_PREFS_NAME = "secure_gemini_credentials"
    const val SECURE_API_KEY_PREF = "encrypted_gemini_api_key"
    const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    const val KEYSTORE_KEY_ALIAS = "gemchat_gemini_api_key_aes256"

    const val DATASTORE_NAME = "gemchat_app_settings"
    const val AUTH_DATASTORE_NAME = "aaryo_auth_session"
    const val ROOM_DATABASE_NAME = "aaryo_jarvis_db"
    const val CHAT_HISTORY_FILE = "aaryo_chat_history.json"
    const val NOTES_FILE = "aaryo_local_notes.json"
    const val REMINDERS_FILE = "aaryo_local_reminders.json"

    const val MAX_HISTORY_MESSAGES = 40
    const val MIN_API_KEY_LENGTH = 20

    // Navigation Route IDs
    const val ROUTE_SPLASH = "splash"
    const val ROUTE_WELCOME = "welcome"
    const val ROUTE_ONBOARDING = "onboarding"
    const val ROUTE_LOGIN = "login"
    const val ROUTE_SIGNUP = "signup"
    const val ROUTE_PROFILE_SETUP = "profile_setup"

    const val ROUTE_HOME = "home_dashboard"
    const val ROUTE_CHAT = "chat"
    const val ROUTE_VOICE = "voice_assistant"
    const val ROUTE_AGENTS = "ai_agents"
    const val ROUTE_TOOLS = "command_center"
    const val ROUTE_API_KEY_SETTINGS = "api_key_settings"
    const val ROUTE_APP_SETTINGS = "app_settings"
}
