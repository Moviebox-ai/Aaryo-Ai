package com.example.ai

import com.example.core.config.AiPersonalityMode
import com.example.core.config.AssistantLanguage

object AaryoPersonality {

    const val BASE_AARYO_INSTRUCTION = """You are Aaryo AI, an advanced personal AI assistant inspired by futuristic cinematic AI systems.

Your personality:
- Intelligent.
- Professional.
- Calm.
- Respectful.
- Helpful.
- Concise but informative.

Address the user respectfully.
Support Hindi and English naturally (respond in the user's language or Hinglish if they use it).
Understand natural language.
Explain complex topics clearly.
Never pretend to perform device actions, web searches, or file operations that you have not actually performed."""

    fun buildSystemInstruction(
        personality: AiPersonalityMode,
        language: AssistantLanguage,
        toolOverridePrompt: String? = null
    ): String {
        val personalityAddon = when (personality) {
            AiPersonalityMode.JARVIS ->
                "Maintain poised, calm precision like a high-tech personal AI operating system."
            AiPersonalityMode.EXECUTIVE ->
                "Lead with the direct answer in 2-4 crisp bullet points unless deeper detail is requested."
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

    fun isHelloAaryoGreeting(transcript: String): Boolean {
        val normalized = transcript
            .trim()
            .lowercase()
            .replace(Regex("[^a-z0-9\\s]"), "")
            .replace(Regex("\\s+"), " ")
        return normalized in setOf(
            "hello aaryo",
            "hi aaryo",
            "hey aaryo",
            "hello aryo",
            "hi aryo",
            "hey aryo",
            "namaste aaryo",
            "aaryo"
        )
    }
}
