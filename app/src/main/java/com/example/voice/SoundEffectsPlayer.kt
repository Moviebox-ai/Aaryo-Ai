package com.example.voice

import android.media.AudioManager
import android.media.ToneGenerator

class SoundEffectsPlayer {

    fun playActivateChime(enabled: Boolean) {
        if (!enabled) return
        playTone(ToneGenerator.TONE_PROP_BEEP, 90)
    }

    fun playCompleteChime(enabled: Boolean) {
        if (!enabled) return
        playTone(ToneGenerator.TONE_PROP_ACK, 100)
    }

    private fun playTone(toneType: Int, durationMs: Int) {
        runCatching {
            val generator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 45)
            generator.startTone(toneType, durationMs)
            generator.release()
        }
    }
}
