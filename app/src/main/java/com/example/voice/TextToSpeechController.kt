package com.example.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.core.config.AssistantLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

class TextToSpeechController(
    context: Context
) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var pendingSpeakRequest: Triple<String, AssistantLanguage, Float>? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private fun ensureInitialized() {
        if (tts != null) return
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    isInitialized = true
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                        }

                        override fun onDone(utteranceId: String?) {
                            _isSpeaking.value = false
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _isSpeaking.value = false
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            _isSpeaking.value = false
                        }
                    })
                    pendingSpeakRequest?.let { (text, lang, speed) ->
                        pendingSpeakRequest = null
                        speakNow(text, lang, speed)
                    }
                }
            }
        } catch (_: Exception) {
            isInitialized = false
        }
    }

    fun speak(
        rawText: String,
        language: AssistantLanguage,
        speechSpeed: Float = 1.0f
    ) {
        val cleaned = sanitizeForSpeech(rawText)
        if (cleaned.isBlank()) return

        ensureInitialized()
        if (!isInitialized) {
            pendingSpeakRequest = Triple(cleaned, language, speechSpeed)
            return
        }
        speakNow(cleaned, language, speechSpeed)
    }

    private fun speakNow(
        text: String,
        language: AssistantLanguage,
        speechSpeed: Float
    ) {
        val engine = tts ?: return
        val hasDevanagari = text.any { it in '\u0900'..'\u097F' }
        val targetLocale = when {
            hasDevanagari || language == AssistantLanguage.HINDI -> Locale.forLanguageTag("hi-IN")
            language == AssistantLanguage.BILINGUAL -> Locale.forLanguageTag("en-IN")
            else -> Locale.US
        }

        val langStatus = engine.setLanguage(targetLocale)
        if (langStatus == TextToSpeech.LANG_MISSING_DATA || langStatus == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale.US)
        }
        engine.setSpeechRate(speechSpeed.coerceIn(0.6f, 1.8f))
        engine.setPitch(0.93f)

        val utteranceId = UUID.randomUUID().toString()
        _isSpeaking.value = true
        engine.speak(text.take(3200), TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun stop() {
        pendingSpeakRequest = null
        runCatching { tts?.stop() }
        _isSpeaking.value = false
    }

    fun shutdown() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
        isInitialized = false
    }

    companion object {
        /**
         * Strips markdown syntax, action tags, and code fences so TTS sounds natural and clear.
         */
        fun sanitizeForSpeech(raw: String): String {
            return raw
                .replace(Regex("\\[\\[ACTION:[^\\]]*]]"), " ")
                .replace(Regex("```[\\s\\S]*?```"), " Code block omitted. ")
                .replace(Regex("`([^`]+)`"), "$1")
                .replace(Regex("\\*\\*([^*]+)\\*\\*"), "$1")
                .replace(Regex("\\*([^*]+)\\*"), "$1")
                .replace(Regex("^#+\\s*", RegexOption.MULTILINE), "")
                .replace(Regex("^[-*•]\\s+", RegexOption.MULTILINE), "")
                .replace(Regex("\\s+"), " ")
                .trim()
        }
    }
}
