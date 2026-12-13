package com.example.voice

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat

object BackgroundWakeWordController {
    fun start(context: Context) {
        val intent = Intent(context, BackgroundWakeWordService::class.java)
            .setAction(BackgroundWakeWordService.ACTION_START)
        runCatching { ContextCompat.startForegroundService(context, intent) }
            .onFailure { Log.e("AaruWakeWord", "Unable to start microphone foreground service", it) }
    }

    fun stop(context: Context) {
        context.stopService(Intent(context, BackgroundWakeWordService::class.java))
    }
}
