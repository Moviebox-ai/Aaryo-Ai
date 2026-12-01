# Aaryo AI — Stage 2 Voice Assistant

Implemented:
- Microphone button in the chat composer.
- Runtime RECORD_AUDIO permission request.
- Android SpeechRecognizer integration for speech-to-text.
- Locale preference follows the Android device language (set your device language to Hindi or English).
- Recognized speech is submitted to the existing Gemini chat flow.
- TextToSpeech reads the resulting AI response aloud.
- TTS selects Hindi for Devanagari responses and English (India) otherwise.
- Stop/cancel voice recognition by tapping the microphone button again.
- Speech recognizer and TTS are released when the chat screen is disposed.

Limitations:
- This is tap-to-talk, not always-listening wake-word detection.
- Speech recognition availability and supported languages depend on the device's installed speech service and language packs.
- TTS voice quality/language availability depends on installed Android TTS engines and voice data.
- Voice playback is triggered for a successful voice-originated reply; normal typed chat remains silent.

Validation:
- Source changes are included. This environment does not include the project's Gradle wrapper, Android SDK, or a configured Android build environment, so a successful APK build has not been claimed.
