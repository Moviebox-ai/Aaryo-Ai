package com.example.voice

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

object BackgroundWakeWordController {
    fun start(context: Context) {
        val intent = Intent(context, BackgroundWakeWordService::class.java)
            .setAction(BackgroundWakeWordService.ACTION_START)
        ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
        context.startService(
            Intent(context, BackgroundWakeWordService::class.java)
                .setAction(BackgroundWakeWordService.ACTION_STOP)
        )
    }
}
