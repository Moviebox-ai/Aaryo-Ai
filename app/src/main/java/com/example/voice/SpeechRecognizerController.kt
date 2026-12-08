package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.core.config.AssistantLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class SpeechRecognitionState(
    val isListening: Boolean = false,
    val partialTranscript: String = "",
    val rmsNormalized: Float = 0f
)

class SpeechRecognizerController(
    context: Context,
    private val availabilityChecker: () -> Boolean = {
        SpeechRecognizer.isRecognitionAvailable(context.applicationContext)
    }
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null

    private var isTurnActive: Boolean = false
    private var activeOnFinalResult: (String) -> Unit = {}
    private var activeOnError: (Int, String) -> Unit = { _, _ -> }
    private var activeOnPartialResult: (String) -> Unit = {}

    private val _state = MutableStateFlow(SpeechRecognitionState())
    val state: StateFlow<SpeechRecognitionState> = _state.asStateFlow()

    fun isRecognitionAvailable(): Boolean = availabilityChecker()

    fun buildSystemVoicePopupIntent(language: AssistantLanguage): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.localeTag)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Say \"Hello Aaryo\", \"Hey Jarvis\", or your command…")
        }

    fun startListening(
        language: AssistantLanguage,
        useDefaultLocaleFallback: Boolean = false,
        onFinalResult: (String) -> Unit,
        onError: (errorCode: Int, message: String) -> Unit,
        onPartialResult: (String) -> Unit = {}
    ) {
        mainHandler.post {
            if (!isRecognitionAvailable()) {
                onError(
                    SpeechRecognizer.ERROR_CLIENT,
                    "Speech recognition service is not available on this device."
                )
                return@post
            }

            try {
                val instance = recognizer ?: createAndBindRecognizer().also {
                    recognizer = it
                }

                // Suppress any stale callback triggered synchronously by cancel()
                isTurnActive = false
                runCatching { instance.cancel() }

                activeOnFinalResult = onFinalResult
                activeOnError = onError
                activeOnPartialResult = onPartialResult

                val languageTag = if (useDefaultLocaleFallback) {
                    Locale.getDefault().toLanguageTag().ifBlank { "en-US" }
                } else {
                    language.localeTag
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                    )
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1000L)
                }

                _state.value = SpeechRecognitionState(isListening = true)
                isTurnActive = true
                instance.startListening(intent)
            } catch (e: Exception) {
                destroyInternal()
                _state.value = SpeechRecognitionState(isListening = false)
                onError(
                    SpeechRecognizer.ERROR_CLIENT,
                    "Unable to start microphone: ${e.message ?: "unknown error"}"
                )
            }
        }
    }

    private fun createAndBindRecognizer(): SpeechRecognizer {
        val instance = SpeechRecognizer.createSpeechRecognizer(appContext)

        instance.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (!isTurnActive) return
                _state.value = SpeechRecognitionState(isListening = true)
            }

            override fun onBeginningOfSpeech() {
                if (!isTurnActive) return
                _state.value = _state.value.copy(isListening = true)
            }

            override fun onRmsChanged(rmsdB: Float) {
                if (!isTurnActive) return
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                _state.value = _state.value.copy(rmsNormalized = normalized)
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                if (!isTurnActive) return
                _state.value = _state.value.copy(isListening = false, rmsNormalized = 0f)
            }

            override fun onError(error: Int) {
                if (!isTurnActive) return
                isTurnActive = false
                _state.value = SpeechRecognitionState(isListening = false)

                // Destroy stale binder on disconnect/busy/server/throttle errors so next retry binds cleanly
                if (error == ERROR_SERVER_DISCONNECTED ||
                    error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                    error == SpeechRecognizer.ERROR_SERVER ||
                    error == ERROR_TOO_MANY_REQUESTS
                ) {
                    destroyInternal()
                }

                val message = mapErrorMessage(error)
                activeOnError(error, message)
            }

            override fun onResults(results: Bundle?) {
                if (!isTurnActive) return
                isTurnActive = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val transcript = matches?.firstOrNull()?.trim().orEmpty()
                _state.value = SpeechRecognitionState(isListening = false)
                if (transcript.isNotEmpty()) {
                    activeOnFinalResult(transcript)
                } else {
                    activeOnError(SpeechRecognizer.ERROR_NO_MATCH, mapErrorMessage(SpeechRecognizer.ERROR_NO_MATCH))
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (!isTurnActive) return
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (partial.isNotBlank()) {
                    _state.value = _state.value.copy(partialTranscript = partial)
                    activeOnPartialResult(partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        return instance
    }

    fun resetRecognizer() {
        mainHandler.post {
            destroyInternal()
            _state.value = SpeechRecognitionState(isListening = false, rmsNormalized = 0f)
        }
    }

    fun stopListening() {
        mainHandler.post {
            runCatching { recognizer?.stopListening() }
            _state.value = _state.value.copy(isListening = false, rmsNormalized = 0f)
        }
    }

    fun cancel() {
        mainHandler.post {
            destroyInternal()
            _state.value = SpeechRecognitionState(isListening = false, rmsNormalized = 0f)
        }
    }

    fun destroy() {
        mainHandler.post {
            destroyInternal()
            _state.value = SpeechRecognitionState(isListening = false)
        }
    }

    private fun destroyInternal() {
        isTurnActive = false
        runCatching {
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
    }

    companion object {
        const val ERROR_TOO_MANY_REQUESTS = 10
        const val ERROR_SERVER_DISCONNECTED = 11
        const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
        const val ERROR_LANGUAGE_UNAVAILABLE = 13

        fun mapErrorMessage(error: Int): String = when (error) {
            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error. Check microphone availability."
            SpeechRecognizer.ERROR_CLIENT -> "Voice recognition paused."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during speech recognition."
            SpeechRecognizer.ERROR_NO_MATCH -> "Listening for 'Hello Aaryo'..."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is resetting..."
            SpeechRecognizer.ERROR_SERVER -> "Speech recognition server unavailable."
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Standing by for 'Hello Aaryo'..."
            ERROR_TOO_MANY_REQUESTS -> "Speech service cooling down briefly..."
            ERROR_SERVER_DISCONNECTED -> "Speech service disconnected. Tap Resume Mic or use Voice Popup."
            ERROR_LANGUAGE_NOT_SUPPORTED,
            ERROR_LANGUAGE_UNAVAILABLE -> "Selected voice language unavailable on device. Trying default language..."
            else -> "Speech recognition error (code $error)."
        }
    }
}
