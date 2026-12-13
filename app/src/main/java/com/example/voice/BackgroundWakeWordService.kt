package com.example.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.data.local.AppSettingsDataStore
import com.example.R
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.concurrent.thread

/**
 * User-started foreground microphone service. Android requires the user to start this
 * while the app is visible and RECORD_AUDIO is already granted.
 */
class BackgroundWakeWordService : Service() {
    @Volatile private var running = false
    private var audioRecord: AudioRecord? = null
    private var worker: Thread? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var spotter: KeywordSpotter? = null
    private var stream: OnlineStream? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopRecognition()
                disableBackgroundPreference()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                if (!running) {
                    val notification = buildNotification()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ServiceCompat.startForeground(
                            this,
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                    acquireWakeLock()
                    startRecognition()
                }
            }
        }
        return START_STICKY
    }

    private fun acquireWakeLock() {
        val powerManager = getSystemService(PowerManager::class.java)
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:AaruWakeWord").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun startRecognition() {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            stopSelf()
            return
        }

        try {
            val modelDir = MODEL_DIRECTORY
            val modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = "$modelDir/encoder-epoch-12-avg-2-chunk-16-left-64.onnx",
                    decoder = "$modelDir/decoder-epoch-12-avg-2-chunk-16-left-64.onnx",
                    joiner = "$modelDir/joiner-epoch-12-avg-2-chunk-16-left-64.onnx"
                ),
                tokens = "$modelDir/tokens.txt",
                modelType = "zipformer2"
            )
            val config = KeywordSpotterConfig(
                featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
                modelConfig = modelConfig,
                keywordsFile = "$modelDir/keywords.txt"
            )
            spotter = KeywordSpotter(assetManager = assets, config = config)
            stream = spotter?.createStream("hey aaru")

            val minimumBuffer = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            check(minimumBuffer > 0) { "AudioRecord buffer unavailable: $minimumBuffer" }
            val recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minimumBuffer * 2, SAMPLE_RATE / 5 * 2)
            )
            check(recorder.state == AudioRecord.STATE_INITIALIZED) { "Microphone initialization failed" }
            audioRecord = recorder
            recorder.startRecording()
            running = true

            worker = thread(name = "AaruWakeWord", isDaemon = true) {
                val pcm = ShortArray(SAMPLE_RATE / 10)
                try {
                    while (running && !Thread.currentThread().isInterrupted) {
                        val count = recorder.read(pcm, 0, pcm.size)
                        if (count < 0) error("AudioRecord read failed: $count")
                        if (count == 0) continue
                        val samples = FloatArray(count) { pcm[it] / 32768.0f }
                        val activeSpotter = spotter ?: break
                        val activeStream = stream ?: break
                        activeStream.acceptWaveform(samples, sampleRate = SAMPLE_RATE)
                        while (activeSpotter.isReady(activeStream)) {
                            activeSpotter.decode(activeStream)
                            if (activeSpotter.getResult(activeStream).keyword.isNotBlank()) {
                                activeSpotter.reset(activeStream)
                                running = false
                                onWakeWordDetected()
                                break
                            }
                        }
                    }
                } catch (error: Exception) {
                    Log.e(TAG, "Wake-word audio loop stopped", error)
                    stopSelf()
                } finally {
                    releaseAudio()
                }
            }
        } catch (error: Exception) {
            Log.e(TAG, "Unable to initialize Aaru wake-word engine", error)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun onWakeWordDetected() {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            action = ACTION_WAKE_WORD_DETECTED
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pendingIntent = launchIntent?.let {
            PendingIntent.getActivity(
                this,
                WAKE_REQUEST_CODE,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val notification = NotificationCompat.Builder(this, WAKE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_aaru)
            .setContentTitle("Aaru heard you")
            .setContentText("Tap to open Aaru and continue with voice.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "Notification permission was revoked; wake alert cannot be displayed")
        } else {
            getSystemService(NotificationManager::class.java).notify(WAKE_NOTIFICATION_ID, notification)
        }
        // Release the microphone before the user opens the foreground voice interface.
        running = false
        stopSelf()
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, BackgroundWakeWordService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(
            this,
            STOP_REQUEST_CODE,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_aaru)
            .setContentTitle("Aaru is listening")
            .setContentText("Background wake-word detection is active.")
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, "Stop", stopPendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val serviceChannel = NotificationChannel(
                CHANNEL_ID,
                "Aaru background voice",
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Persistent notification while Aaru listens for its wake word." }
            val wakeChannel = NotificationChannel(
                WAKE_CHANNEL_ID,
                "Aaru wake-word alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Alert shown after the Hey Aaru wake phrase is detected." }
            manager.createNotificationChannels(listOf(serviceChannel, wakeChannel))
        }
    }

    private fun disableBackgroundPreference() {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching {
                AppSettingsDataStore(applicationContext).updateBackgroundWakeWordEnabled(false)
            }.onFailure { Log.e(TAG, "Unable to persist background wake-word stop", it) }
        }
    }

    private fun stopRecognition() {
        running = false
        val activeWorker = worker
        activeWorker?.interrupt()
        releaseAudio()
        if (activeWorker != null && activeWorker !== Thread.currentThread()) {
            runCatching { activeWorker.join(1_500L) }
                .onFailure { Log.w(TAG, "Interrupted while waiting for audio worker shutdown", it) }
        }
        worker = null
        stream?.let { runCatching { it.release() } }
        stream = null
        spotter?.let { runCatching { it.release() } }
        spotter = null
    }

    private fun releaseAudio() {
        val recorder = audioRecord ?: return
        audioRecord = null
        runCatching { if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop() }
        runCatching { recorder.release() }
    }

    override fun onDestroy() {
        stopRecognition()
        wakeLock?.let { lock -> if (lock.isHeld) lock.release() }
        wakeLock = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.aaryo.aaryoai.action.START_BACKGROUND_WAKE_WORD"
        const val ACTION_STOP = "com.aaryo.aaryoai.action.STOP_BACKGROUND_WAKE_WORD"
        const val ACTION_WAKE_WORD_DETECTED = "com.aaryo.aaryoai.action.WAKE_WORD_DETECTED"
        private const val TAG = "AaruWakeWord"
        private const val CHANNEL_ID = "aaru_background_voice"
        private const val WAKE_CHANNEL_ID = "aaru_wake_word_alerts"
        private const val NOTIFICATION_ID = 7401
        private const val WAKE_NOTIFICATION_ID = 7402
        private const val STOP_REQUEST_CODE = 7403
        private const val WAKE_REQUEST_CODE = 7404
        private const val SAMPLE_RATE = 16_000
        private const val MODEL_DIRECTORY = "sherpa-onnx-kws-zipformer-gigaspeech-3.3M-2024-01-01"
    }
}
