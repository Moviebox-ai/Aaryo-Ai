# Aaryo AI JARVIS — Stage 4: Voice Assistant

## Included
- New Voice Assistant screen reachable from the home screen.
- Animated voice-reactive core while the screen is open.
- Tap-to-talk Android SpeechRecognizer using the device locale.
- Text-to-Speech replies (Hindi when the response contains Devanagari, otherwise English India).
- Rule-based command routing for YouTube, Chrome, Gmail, WhatsApp, Google Maps, Android Settings, battery status and current time.
- Battery and device-language status cards.
- Permission is requested only when the user taps the voice core.

## Privacy and platform limits
- This is tap-to-talk, not an always-on microphone.
- No "Hello Aaryo" wake-word engine or background microphone service is included.
- Speech recognition availability and language quality depend on the Android speech service and installed language packs.
- App launching depends on the target app being installed and launchable.
- Unrecognized/general questions are directed to the existing Gemini AI Chat screen; this screen does not silently submit them to Gemini.

## Build status
Source integration and ZIP packaging completed. An Android Gradle build was not run in this environment. Please open the project in Android Studio / your Android IDE and run `:app:assembleDebug` to verify against your installed Gradle and SDK toolchain.
