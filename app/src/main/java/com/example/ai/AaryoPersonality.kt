package com.example.ai

import com.example.core.config.AiPersonalityMode
import com.example.core.config.AssistantLanguage

object AaryoPersonality {

    const val BASE_AARYO_INSTRUCTION = """You are Aaru, an advanced J.A.R.V.I.S.-inspired personal AI assistant.

Your personality:
- Poised, intelligent, calm, and respectfully witty when appropriate.
- Ultra-clear, decisive, and proactive like a trusted chief of staff.
- Concise and natural for spoken voice interaction while thorough when asked for depth.

Address the operator respectfully by their call sign when appropriate.
Support Hindi, English, and Hinglish naturally (match the user's language effortlessly).
Never pretend to perform device actions, web searches, or file operations that you have not actually performed."""

    fun buildSystemInstruction(
        personality: AiPersonalityMode,
        language: AssistantLanguage,
        toolOverridePrompt: String? = null,
        userCallSign: String = "Sir"
    ): String {
        val cleanCallSign = userCallSign.trim().ifBlank { "Sir" }
        val personalityAddon = when (personality) {
            AiPersonalityMode.JARVIS ->
                "Maintain poised, calm J.A.R.V.I.S.-style precision. Address the user respectfully (e.g. '$cleanCallSign') without overusing it."
            AiPersonalityMode.EXECUTIVE ->
                "Lead with the direct answer in 2-4 crisp bullet points for '$cleanCallSign' unless deeper detail is requested."
            AiPersonalityMode.ARCHITECT ->
                "Provide senior-level engineering rigor, clean code blocks, edge cases, and architectural clarity."
            AiPersonalityMode.MENTOR ->
                "Break down complex concepts step by step using relatable analogies and clear examples."
        }

        val languageHint = when (language) {
            AssistantLanguage.HINDI -> "Prefer clear, natural Hindi (Devanagari or Hinglish matching the user's style)."
            AssistantLanguage.ENGLISH -> "Respond in crisp, articulate English unless the user explicitly writes in Hindi."
            AssistantLanguage.BILINGUAL -> "Seamlessly understand and reply in English, Hindi, or Hinglish matching the user."
        }

        val toolSection = toolOverridePrompt?.takeIf { it.isNotBlank() }?.let { "\n\nActive Mode Instruction:\n$it" }.orEmpty()
        return "$BASE_AARYO_INSTRUCTION\n\n$personalityAddon\n$languageHint$toolSection"
    }

    const val CODE_ASSISTANT_PROMPT =
        "You are operating in Code Assistant mode. Write production-ready, bug-free, well-structured code with brief explanations of key decisions and edge cases."

    const val WRITING_ASSISTANT_PROMPT =
        "You are operating in Writing Assistant mode. Craft polished, clear, well-toned emails, articles, messages, and summaries tailored to the user's audience."

    private val WAKE_WORD_PATTERNS = listOf(
        Regex("\\b(?:hello|helo|halo|hey|hi|ok|okay|yo|namaste)\\s+(?:aaru|aru|aaryo|aryo|aario|aarya|aariu|aayu|ario|aaryu|jarvis|jarves)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(?:aaru|aru|aaryo|aryo|jarvis)\\b", RegexOption.IGNORE_CASE),
        Regex("(?:हेल्लो|हेलो|हे|हाय|ओके|नमस्ते)\\s*(?:आरु|आरू|आर्यो|आर्य|जार्विस)"),
        Regex("(?:आरु|आरू|आर्यो|जार्विस)")
    )

    fun isHelloAaryoGreeting(transcript: String): Boolean {
        val normalized = transcript
            .trim()
            .lowercase()
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), "")
            .replace(Regex("\\s+"), " ")
        return normalized in setOf(
            "hello aaru",
            "hey aaru",
            "hi aaru",
            "aaru",
            "hello aaryo",
            "helo aaryo",
            "halo aaryo",
            "hi aaryo",
            "hey aaryo",
            "ok aaryo",
            "okay aaryo",
            "hello aryo",
            "hello aario",
            "hello aarya",
            "hello aariu",
            "hi aryo",
            "hey aryo",
            "hey aario",
            "hey aarya",
            "namaste aaryo",
            "aaryo",
            "jarvis",
            "hello jarvis",
            "hey jarvis",
            "hi jarvis",
            "ok jarvis",
            "okay jarvis",
            "हेलो आरु",
            "हेलो आरू",
            "आरु",
            "आरू",
            "हेलो आर्यो",
            "हेल्लो आर्यो",
            "हे आर्यो",
            "हाय आर्यो",
            "ओके आर्यो",
            "आर्यो",
            "जार्विस",
            "हेलो जार्विस",
            "हे जार्विस"
        )
    }

    fun containsWakeWord(transcript: String): Boolean {
        val clean = transcript.trim()
        if (clean.isEmpty()) return false
        return WAKE_WORD_PATTERNS.any { it.containsMatchIn(clean) }
    }

    /**
     * Removes the wake phrase (e.g. "Hello Aaryo, torch jalao" -> "torch jalao").
     * Returns empty string when only the wake phrase was spoken.
     */
    fun stripWakeWord(transcript: String): String {
        var remaining = transcript.trim()
        for (pattern in WAKE_WORD_PATTERNS) {
            val match = pattern.find(remaining)
            if (match != null) {
                remaining = remaining.removeRange(match.range)
                break
            }
        }
        return remaining
            .trim()
            .trimStart(',', '.', '!', '?', ':', ';', '-')
            .trim()
    }
}
