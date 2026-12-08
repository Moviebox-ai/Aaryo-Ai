package com.example.voice

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

class SoundEffectsPlayer {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun playActivateChime(enabled: Boolean) {
        if (!enabled) return
        playHarmonicSweep(
            notes = listOf(523.25 to 75, 783.99 to 95),
            amplitude = 0.16f
        )
    }

    fun playCompleteChime(enabled: Boolean) {
        if (!enabled) return
        playHarmonicSweep(
            notes = listOf(659.25 to 60, 987.77 to 95),
            amplitude = 0.14f
        )
    }

    fun playErrorChime(enabled: Boolean) {
        if (!enabled) return
        playHarmonicSweep(
            notes = listOf(392.0 to 70, 293.66 to 110),
            amplitude = 0.13f
        )
    }

    private fun playHarmonicSweep(
        notes: List<Pair<Double, Int>>,
        amplitude: Float
    ) {
        scope.launch {
            runCatching {
                val sampleRate = 22050
                val totalSamples = notes.sumOf { (_, ms) -> (sampleRate * ms) / 1000 }
                if (totalSamples <= 0) return@runCatching
                val pcm = ShortArray(totalSamples)
                var offset = 0
                for ((freqHz, durationMs) in notes) {
                    val count = (sampleRate * durationMs) / 1000
                    for (i in 0 until count) {
                        val progress = i.toDouble() / count.coerceAtLeast(1)
                        val envelope = sin(PI * progress)
                        val fundamental = sin(2.0 * PI * freqHz * i / sampleRate)
                        val harmonic = 0.25 * sin(4.0 * PI * freqHz * i / sampleRate)
                        val sample = ((fundamental + harmonic) * envelope * amplitude * Short.MAX_VALUE)
                            .toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        pcm[offset + i] = sample.toShort()
                    }
                    offset += count
                }

                val attributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val format = AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()

                val track = AudioTrack.Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(pcm, 0, pcm.size)
                track.play()
                val totalDurationMs = notes.sumOf { it.second }.toLong() + 40L
                kotlinx.coroutines.delay(totalDurationMs)
                track.stop()
                track.release()
            }
        }
    }
}
