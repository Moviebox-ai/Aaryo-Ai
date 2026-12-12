package com.example.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AaryoPersonalityTest {

    @Test
    fun recognizesAaruWakeWordInEnglish() {
        assertTrue(AaryoPersonality.containsWakeWord("Hey Aaru"))
        assertTrue(AaryoPersonality.containsWakeWord("Hello Aaru, turn on the torch"))
        assertTrue(AaryoPersonality.isHelloAaryoGreeting("Hey Aaru"))
        assertTrue(AaryoPersonality.isHelloAaryoGreeting("Aaru"))
    }

    @Test
    fun recognizesAaruWakeWordInHindi() {
        assertTrue(AaryoPersonality.containsWakeWord("हे आरू"))
        assertTrue(AaryoPersonality.containsWakeWord("हेलो आरु, टॉर्च जलाओ"))
        assertTrue(AaryoPersonality.isHelloAaryoGreeting("हेलो आरू"))
    }

    @Test
    fun stripsWakePhraseWithoutRemovingCommand() {
        assertEquals("torch jalao", AaryoPersonality.stripWakeWord("Hey Aaru, torch jalao"))
        assertEquals("टॉर्च जलाओ", AaryoPersonality.stripWakeWord("हे आरू, टॉर्च जलाओ"))
    }

    @Test
    fun keepsLegacyWakeWordCompatibility() {
        assertTrue(AaryoPersonality.containsWakeWord("Hey Jarvis"))
        assertTrue(AaryoPersonality.containsWakeWord("Hello Aaryo"))
        assertFalse(AaryoPersonality.containsWakeWord("hello assistant"))
    }
}
