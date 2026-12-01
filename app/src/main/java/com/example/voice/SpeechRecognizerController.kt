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

data class SpeechRecognitionState(
    val isListening: Boolean = false,
    val partialTranscript: String = "",
    val rmsNormalized: Float = 0f
)

class SpeechRecognizerController(
    context: Context
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null

    private val _state = MutableStateFlow(SpeechRecognitionState())
    val state: StateFlow<SpeechRecognitionState> = _state.asStateFlow()

    fun isRecognitionAvailable(): Boolean =
        SpeechRecognizer.isRecognitionAvailable(appContext)

    fun startListening(
        language: AssistantLanguage,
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
                runCatching {
                    recognizer?.cancel()
                    recognizer?.destroy()
                }
                val instance = SpeechRecognizer.createSpeechRecognizer(appContext)
                recognizer = instance

                var delivered = false
                instance.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _state.value = SpeechRecognitionState(isListening = true)
                    }

                    override fun onBeginningOfSpeech() {
                        _state.value = _state.value.copy(isListening = true)
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        _state.value = _state.value.copy(rmsNormalized = normalized)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        _state.value = _state.value.copy(isListening = false, rmsNormalized = 0f)
                    }

                    override fun onError(error: Int) {
                        if (delivered) return
                        delivered = true
                        _state.value = SpeechRecognitionState(isListening = false)
                        val message = when (error) {
                            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error. Check microphone availability."
                            SpeechRecognizer.ERROR_CLIENT -> "Voice recognition paused."
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during speech recognition."
                            SpeechRecognizer.ERROR_NO_MATCH -> "Listening for 'Hey Aaryo'..."
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is resetting..."
                            SpeechRecognizer.ERROR_SERVER -> "Speech recognition server unavailable."
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Standing by for 'Hey Aaryo'..."
                            else -> "Speech recognition error (code $error)."
                        }
                        onError(error, message)
                    }

                    override fun onResults(results: Bundle?) {
                        if (delivered) return
                        delivered = true
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val transcript = matches?.firstOrNull()?.trim().orEmpty()
                        _state.value = SpeechRecognitionState(isListening = false)
                        if (transcript.isNotEmpty()) {
                            onFinalResult(transcript)
                        } else {
                            onError(SpeechRecognizer.ERROR_NO_MATCH, "No speech detected.")
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                        if (partial.isNotBlank()) {
                            _state.value = _state.value.copy(partialTranscript = partial)
                            onPartialResult(partial)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                    )
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.localeTag)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1000L)
                }

                _state.value = SpeechRecognitionState(isListening = true)
                instance.startListening(intent)
            } catch (e: Exception) {
                _state.value = SpeechRecognitionState(isListening = false)
                onError(
                    SpeechRecognizer.ERROR_CLIENT,
                    "Unable to start microphone: ${e.message ?: "unknown error"}"
                )
            }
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
            runCatching {
                recognizer?.cancel()
                recognizer?.destroy()
            }
            recognizer = null
            _state.value = SpeechRecognitionState(isListening = false, rmsNormalized = 0f)
        }
    }

    fun destroy() {
        mainHandler.post {
            runCatching {
                recognizer?.cancel()
                recognizer?.destroy()
            }
            recognizer = null
            _state.value = SpeechRecognitionState(isListening = false)
        }
    }
}
