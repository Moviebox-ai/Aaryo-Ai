# Aaru AI for Android

Aaru is an Android AI assistant built with Kotlin and Jetpack Compose. It combines Gemini-powered chat with Android voice input, spoken responses, and a small set of on-device actions.

**Project status:** Active development. The voice module now includes Sherpa-ONNX offline wake-word detection in a microphone foreground service. See the limitations below; lock-screen wake-word detection is not the same as a complete hands-free command session. Do not treat planned capabilities as available features.

## Current capabilities

- Kotlin + Jetpack Compose Android application.
- Gemini API-backed chat and response generation.
- Hindi and English voice input through Android SpeechRecognizer (device/service availability and language support vary).
- Offline English wake-word spotting for “Hey Aaru” using Sherpa-ONNX, with a persistent microphone foreground-service notification.
- Text-to-speech responses.
- Voice command routing for supported Android actions.
- Local conversation, notes, reminders, settings, notification and AI-memory storage (see implementation and UI for current scope).
- Room-backed daily usage counters; counter updates use transactional DAO operations.
- Robolectric/unit tests, Android lint and debug APK CI workflow.

## Technology

- Android Gradle Plugin / Gradle versions are pinned through the Gradle wrapper and version catalog.
- JDK 21 in CI.
- Kotlin, Jetpack Compose, Coroutines and Flow.
- Room + KSP.
- Retrofit/OkHttp + Moshi.
- Google Gemini API.

Application ID: `com.aaryo.aaryoai`  
Minimum Android: API 24  
Compile/target SDK: API 36 (minor API level 1 for compile SDK).

## Build locally

1. Install Android Studio with Android SDK Platform 36 and JDK 21.
2. Clone the repository and open its root directory (the directory containing `settings.gradle.kts`).
3. Copy `.env.example` to `.env` and set your own Gemini API key if you want to use Gemini features:

   ```properties
   GEMINI_API_KEY=your_own_key
   ```

4. Ensure the local Google Services configuration is present if you need Firebase-backed configuration. Do not commit private credentials or service-account keys.
5. Build and test:

   ```bash
   ./gradlew :app:testDebugUnitTest
   ./gradlew :app:lint
   ./gradlew :app:assembleDebug
   ```

The debug APK is normally written to `app/build/outputs/apk/debug/app-debug.apk`.

## Configuration and secrets

- Never commit a real Gemini API key, signing keystore, passwords, service-account file, or personal access token.
- Use a restricted development key and rotate it immediately if it is exposed.
- A client-side mobile API key can be extracted from an APK. For production deployments, use a trusted backend to broker AI requests, enforce quotas, and keep provider credentials server-side.
- Review Google Gemini terms, data handling, rate limits and applicable regional requirements before distributing the app.

## Voice and privacy

Microphone access requires Android's runtime permission. The separate “Background Wake Word” preference keeps the on-device “Hey Aaru” detector active when the voice screen is backgrounded or the screen is locked. Android requires microphone permission and a persistent foreground-service notification; the user starts the feature from the visible app. Audio for wake-word detection is processed locally by Sherpa-ONNX. The bundled GigaSpeech KWS model is English-only: Hindi wake-word detection is not provided. After detecting “Hey Aaru”, Aaru posts a notification; tapping it opens the app and automatically pauses background listening so the normal voice command flow can use the microphone. Re-enable Background Wake Word after the command if you want it listening again. Fully hands-free command capture and execution while the device remains locked are not implemented. Android may stop foreground services under battery, manufacturer, or system restrictions. Speech recognition for the follow-up command may use an Android recognition service and its own privacy policy. Review permissions, notification visibility, battery behavior and applicable Play policies before release.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). Please include tests for behavior changes and do not claim a feature is complete until it is implemented and verified.

## Security

Please do not report vulnerabilities in public issues. Follow [SECURITY.md](SECURITY.md).

## License

No license has been selected or added to this repository yet. Until the repository owner adds a license, the source is publicly viewable but reuse, modification and redistribution are not automatically granted. A maintainer must choose and approve the project license.
