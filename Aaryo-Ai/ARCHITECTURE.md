# GemChat — Android Gemini AI Chat Architecture

## Overview
GemChat is a Clean Architecture + MVVM Android application built with Kotlin, Jetpack Compose, Material Design 3, Retrofit/OkHttp, Moshi, Jetpack DataStore, and Android Keystore AES-256-GCM encryption.

## Architecture Layers

### 1. Core Layer (`com.example.core`)
- **`config/AppConfig.kt`**: Supported Gemini model catalog (`gemini-2.5-flash`, `gemini-2.5-pro`, `gemini-2.5-flash-lite`, `gemini-2.0-flash`), `AppThemeMode`, `ApiConnectionStatus`, and `UserSettings`.
- **`constants/AppConstants.kt`**: Official Gemini API base URL (`https://generativelanguage.googleapis.com/`), timeouts, header names, storage identifiers, and Navigation Compose route IDs.
- **`error/AppError.kt` & `ErrorHandler.kt`**: Sealed error hierarchy and safe HTTP/exception mapper with automatic API key redaction.
- **`network/NetworkConnectivityObserver.kt`**: Reactive `ConnectivityManager` monitor.
- **`di/NetworkModule.kt` & `AppContainer.kt`**: Modular constructor-based dependency injection container with redacted OkHttp logging.
- **`navigation/AppNavigation.kt`**: Jetpack Navigation Compose graph connecting Chat, API Key Settings, and App Settings.
- **`future/FutureExtensions.kt`**: Lightweight extension contracts for future SSE streaming, multimodal attachments, persistent multi-session stores, export, and tool calling.

### 2. Domain Layer (`com.example.domain`)
- **`model/ChatMessage.kt` & `GeminiResult.kt`**: Immutable domain entities and typed result wrappers.
- **`repository/`**: `GeminiRepository`, `ApiKeyRepository`, and `SettingsRepository` interfaces.
- **`usecase/SendMessageUseCase.kt`**: Handles contextual session history, retry semantics, and status updates.
- **`usecase/ValidateApiKeyUseCase.kt`**: Client-side format checks and live Gemini API model endpoint verification.

### 3. Data Layer (`com.example.data`)
- **`remote/GeminiApiService.kt` & `dto/GeminiApiDtos.kt`**: Official Gemini v1beta REST endpoints (`generateContent` and `getModelInfo`) sending credentials exclusively via the `x-goog-api-key` HTTP header over HTTPS.
- **`remote/GeminiResponseParser.kt`**: Safe multi-part text extraction, prompt/candidate safety block detection, and malformed/empty response handling.
- **`remote/GeminiRemoteDataSource.kt`**: Asynchronous IO dispatcher execution with connectivity checks and full error mapping.
- **`local/SecureApiKeyStorage.kt`**: Android Keystore AES-256-GCM encryption isolated in `secure_gemini_credentials` and excluded from Android Auto Backup (`backup_rules.xml`, `data_extraction_rules.xml`).
- **`local/ChatDataSource.kt`**: In-memory active session conversation store behind an interface for drop-in Room/cloud replacement.
- **`local/AppSettingsDataStore.kt`**: Jetpack DataStore Preferences for theme mode, selected model, and optional HTTPS backend proxy URL.

### 4. Presentation Layer (`com.example.presentation`)
- **`chat/`**: `ChatScreen`, `ChatViewModel`, `ChatUiState`, `ChatMessageItem`, `ChatInputBar`, and `FormattedMessageText`.
- **`apikey/`**: `ApiKeySettingsScreen` and `ApiKeySettingsViewModel` for secure key entry, visibility toggle, save/update/delete, live connection testing, and Google AI Studio onboarding.
- **`settings/`**: `AppSettingsScreen` and `SettingsViewModel` for Dark/Light/System theme, model selection, clearing chat, optional backend proxy setup, Privacy Policy, and About dialogs.

## Security & Production Guidance
- API keys are never hardcoded, never logged, never passed in URL query strings, and excluded from device/cloud backups.
- For multi-user production deployments, configure an HTTPS backend proxy in **Settings → Custom Backend Proxy** so credentials stay server-side.

## Build & Test Instructions
1. Open the project in Android Studio (AGP 9.1.1, Kotlin 2.4.21, JDK 17+) or run `gradle :app:assembleDebug`.
2. Run unit and Robolectric UI tests via `gradle :app:testDebugUnitTest`.
3. Launch **GemChat**, open **API Key Settings**, paste a Google AI Studio Gemini API key, tap **Save API Key** and **Test Connection**, then start chatting.
