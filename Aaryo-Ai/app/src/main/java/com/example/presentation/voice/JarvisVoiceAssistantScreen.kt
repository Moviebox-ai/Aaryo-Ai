package com.example.presentation.voice

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.util.Locale

private val Cyan = Color(0xFF55E6FF)
private val Deep = Color(0xFF030A12)
private val Panel = Color(0xFF0B1D29)
private val Muted = Color(0xFF8FBAC8)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JarvisVoiceAssistantScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var listening by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("READY FOR YOUR COMMAND") }
    var transcript by remember { mutableStateOf("Tap the core and speak a command") }
    var reply by remember { mutableStateOf("Hello. I am Aaryo, your personal assistant.") }
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    val battery = remember { batteryLevel(context) }
    val transition = rememberInfiniteTransition(label = "voice-core")
    val pulse by transition.animateFloat(0.88f, 1.12f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulse")

    DisposableEffect(context) {
        val engine = TextToSpeech(context) { result -> ttsReady = result == TextToSpeech.SUCCESS }
        tts = engine
        onDispose {
            recognizer?.destroy()
            engine.stop()
            engine.shutdown()
        }
    }

    fun speak(text: String) {
        reply = text
        if (ttsReady) {
            val locale = if (text.any { it.code in 0x0900..0x097F }) Locale.forLanguageTag("hi-IN") else Locale.forLanguageTag("en-IN")
            tts?.setLanguage(locale)
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "aaryo-command-reply")
        }
    }

    fun launchApp(label: String, packageName: String) {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (intent == null) speak("$label is not installed on this device.")
        else {
            speak("Opening $label.")
            runCatching { context.startActivity(intent) }.onFailure { speak("I could not open $label.") }
        }
    }

    fun handleCommand(raw: String) {
        val q = raw.lowercase(Locale.ROOT).trim()
        transcript = raw
        listening = false
        when {
            listOf("youtube", "यूट्यूब").any(q::contains) -> launchApp("YouTube", "com.google.android.youtube")
            listOf("chrome", "browser", "ब्राउज़र").any(q::contains) -> launchApp("Chrome", "com.android.chrome")
            listOf("gmail", "जीमेल", "email").any(q::contains) -> launchApp("Gmail", "com.google.android.gm")
            listOf("whatsapp", "व्हाट्सएप").any(q::contains) -> launchApp("WhatsApp", "com.whatsapp")
            listOf("maps", "map", "मैप").any(q::contains) -> launchApp("Google Maps", "com.google.android.apps.maps")
            listOf("settings", "सेटिंग").any(q::contains) -> {
                speak("Opening Android settings.")
                runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
            }
            listOf("battery", "बैटरी").any(q::contains) -> speak(batteryLevel(context)?.let { "Battery level is $it percent." } ?: "Battery information is unavailable.")
            listOf("time", "समय").any(q::contains) -> speak("The current time is " + java.text.SimpleDateFormat("hh:mm a", Locale.getDefault()).format(java.util.Date()))
            listOf("stop", "cancel", "रुको", "बंद").any(q::contains) -> { tts?.stop(); speak("Voice output stopped.") }
            else -> speak("I heard: $raw. For general questions, open AI Chat and ask Gemini.")
        }
        status = "COMMAND PROCESSED"
    }

    fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            speak("Speech recognition is not available. Please install or enable a speech service.")
            return
        }
        try {
            recognizer?.destroy()
            val r = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer = r
            r.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { listening = true; status = "LISTENING…" }
                override fun onBeginningOfSpeech() { listening = true }
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { listening = false; status = "PROCESSING…" }
                override fun onError(error: Int) { listening = false; status = "READY FOR YOUR COMMAND"; speak("I did not catch that. Please try again.") }
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (text.isNotBlank()) handleCommand(text) else speak("I did not hear a command.")
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak a command to Aaryo")
            }
            r.startListening(intent)
        } catch (_: Exception) {
            listening = false
            status = "READY FOR YOUR COMMAND"
            speak("Could not start voice recognition.")
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListening() else speak("Microphone permission was denied.")
    }

    Scaffold(
        containerColor = Deep,
        topBar = {
            TopAppBar(
                title = { Text("AARYO VOICE ASSISTANT", color = Cyan, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
                navigationIcon = { TextButton(onClick = onBack) { Text("BACK", color = Cyan) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Deep)
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Deep, Color(0xFF071A27), Deep)))
                .padding(padding).padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("VOICE COMMAND MODE", color = Muted, fontSize = 11.sp, letterSpacing = 2.sp)
            Spacer(Modifier.height(22.dp))
            Box(Modifier.size(230.dp).clickable {
                if (listening) { recognizer?.cancel(); listening = false; status = "READY FOR YOUR COMMAND" }
                else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startListening()
                else permission.launch(Manifest.permission.RECORD_AUDIO)
            }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(Cyan.copy(alpha = .07f), radius = size.minDimension * .48f * pulse)
                    drawCircle(Cyan.copy(alpha = .28f), radius = size.minDimension * .40f, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                    drawCircle(Cyan.copy(alpha = .13f), radius = size.minDimension * .31f * pulse)
                    drawCircle(Brush.radialGradient(listOf(Cyan.copy(alpha = .45f), Color(0xFF087EA4).copy(alpha = .3f), Color.Transparent)), radius = size.minDimension * .29f)
                }
                Text(if (listening) "LISTENING" else "TAP TO\nSPEAK", color = Color.White, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center, letterSpacing = 2.sp)
            }
            Text(status, color = Cyan, fontSize = 11.sp, letterSpacing = 1.8.sp)
            Spacer(Modifier.height(22.dp))
            InfoCard("YOU SAID", transcript)
            InfoCard("AARYO", reply)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("BATTERY", battery?.let { "$it%" } ?: "N/A", Modifier.weight(1f))
                MetricCard("LANGUAGE", Locale.getDefault().displayLanguage.uppercase(), Modifier.weight(1f))
            }
            Spacer(Modifier.height(18.dp))
            Text("TRY: “OPEN YOUTUBE”, “BATTERY STATUS”, “TIME”, “OPEN SETTINGS”", color = Muted, fontSize = 10.sp, lineHeight = 17.sp)
            Text("Tap-to-talk only. No always-on microphone or wake-word listening.", color = Muted.copy(alpha = .75f), fontSize = 10.sp)
        }
    }
}

@Composable
private fun InfoCard(title: String, value: String) {
    Card(Modifier.fillMaxWidth().padding(bottom = 10.dp), colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(15.dp)) {
            Text(title, color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            Spacer(Modifier.height(5.dp))
            Text(value, color = Color.White, fontSize = 14.sp)
        }
    }
}

@Composable
private fun MetricCard(title: String, value: String, modifier: Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(13.dp)) {
            Text(title, color = Muted, fontSize = 9.sp)
            Text(value, color = Cyan, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private fun batteryLevel(context: Context): Int? = try {
    val manager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 }
} catch (_: Exception) { null }
