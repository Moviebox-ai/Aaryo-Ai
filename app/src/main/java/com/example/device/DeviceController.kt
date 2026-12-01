package com.example.device

import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import com.example.core.constants.AppConstants
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import kotlin.math.roundToInt

data class BatteryTelemetry(
    val levelPercent: Int,
    val isCharging: Boolean,
    val temperatureCelsius: Float,
    val healthLabel: String
)

data class DeviceTelemetry(
    val deviceName: String,
    val androidVersion: String,
    val sdkInt: Int,
    val battery: BatteryTelemetry,
    val networkLabel: String,
    val availableRamMb: Long,
    val totalRamMb: Long,
    val freeStorageGb: Double,
    val totalStorageGb: Double
)

data class LaunchableAppInfo(
    val label: String,
    val packageName: String
)

data class DeviceControlOutcome(
    val succeeded: Boolean,
    val message: String,
    val detail: String = ""
)

/**
 * Google Play Policy-compliant Android device telemetry reader and hardware/intent controller.
 * Avoids restricted permissions (no CALL_PHONE, SEND_SMS, QUERY_ALL_PACKAGES, or AccessibilityService).
 */
class DeviceController(
    context: Context
) {
    private val appContext = context.applicationContext

    fun readTelemetry(): DeviceTelemetry {
        val battery = readBatteryTelemetry()
        val networkLabel = readNetworkLabel()

        val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)
        val availRamMb = memInfo.availMem / (1024L * 1024L)
        val totalRamMb = memInfo.totalMem / (1024L * 1024L)

        val statFs = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        val freeBytes = statFs?.availableBytes ?: 0L
        val totalBytes = statFs?.totalBytes ?: 0L
        val bytesPerGb = 1024.0 * 1024.0 * 1024.0

        val manufacturer = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
        val model = Build.MODEL.orEmpty()
        val deviceName = if (model.startsWith(manufacturer, ignoreCase = true)) model else "$manufacturer $model".trim()

        return DeviceTelemetry(
            deviceName = deviceName.ifBlank { "Android Device" },
            androidVersion = Build.VERSION.RELEASE ?: "Unknown",
            sdkInt = Build.VERSION.SDK_INT,
            battery = battery,
            networkLabel = networkLabel,
            availableRamMb = availRamMb,
            totalRamMb = totalRamMb,
            freeStorageGb = freeBytes / bytesPerGb,
            totalStorageGb = totalBytes / bytesPerGb
        )
    }

    fun readBatteryTelemetry(): BatteryTelemetry {
        val intent = runCatching {
            appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val percent = if (level >= 0 && scale > 0) (level * 100) / scale else -1

        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = tempTenths / 10f

        val health = when (intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Optimal"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Degraded"
            else -> "Normal"
        }

        return BatteryTelemetry(
            levelPercent = percent,
            isCharging = isCharging,
            temperatureCelsius = tempC,
            healthLabel = health
        )
    }

    fun readNetworkLabel(): String {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return "Unknown"
        val network = cm.activeNetwork ?: return "Offline"
        val caps = cm.getNetworkCapabilities(network) ?: return "Offline"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi Connected"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular Data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }
    }

    fun queryLaunchableApps(limit: Int = 24): List<LaunchableAppInfo> {
        val pm = appContext.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching { pm.queryIntentActivities(mainIntent, 0) }.getOrDefault(emptyList())
        return resolved
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == appContext.packageName) return@mapNotNull null
                val label = info.loadLabel(pm).toString().trim()
                if (label.isEmpty()) return@mapNotNull null
                LaunchableAppInfo(label = label, packageName = pkg)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
            .take(limit)
    }

    fun launchInstalledApp(packageName: String): Boolean {
        val intent = appContext.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return startIntentSafely(intent)
    }

    /**
     * Toggles the rear camera LED torch without requiring runtime CAMERA permission (API 23+).
     */
    fun setFlashlight(enabled: Boolean): DeviceControlOutcome {
        val cameraManager = appContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return DeviceControlOutcome(false, "Camera hardware service is unavailable on this device.")

        val flashCameraId = runCatching {
            val ids = cameraManager.cameraIdList
            val backWithFlash = ids.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
            }
            backWithFlash ?: ids.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()

        if (flashCameraId == null) {
            return DeviceControlOutcome(
                succeeded = false,
                message = "No flashlight hardware was detected on this device.",
                detail = "Torch unavailable"
            )
        }

        return runCatching {
            cameraManager.setTorchMode(flashCameraId, enabled)
            val stateWord = if (enabled) "ON" else "OFF"
            DeviceControlOutcome(
                succeeded = true,
                message = "Flashlight turned $stateWord.",
                detail = "Torch $stateWord"
            )
        }.getOrElse { err ->
            DeviceControlOutcome(
                succeeded = false,
                message = "Unable to change flashlight: ${err.message ?: "hardware busy"}.",
                detail = "Torch blocked"
            )
        }
    }

    fun adjustVolume(direction: Int): DeviceControlOutcome {
        val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return DeviceControlOutcome(false, "Audio service is unavailable.")

        return runCatching {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val current = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            val percent = ((current * 100.0) / max).roundToInt()
            val label = if (direction == AudioManager.ADJUST_RAISE) "increased" else "decreased"
            DeviceControlOutcome(
                succeeded = true,
                message = "Media volume $label to $percent%.",
                detail = "Media $percent%"
            )
        }.getOrElse { err ->
            DeviceControlOutcome(false, "Could not adjust volume: ${err.message ?: "restricted"}.")
        }
    }

    fun setVolumePercent(percent: Int, streamType: Int = AudioManager.STREAM_MUSIC): DeviceControlOutcome {
        val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return DeviceControlOutcome(false, "Audio service is unavailable.")
        val clamped = percent.coerceIn(0, 100)
        return runCatching {
            val max = audio.getStreamMaxVolume(streamType).coerceAtLeast(1)
            val targetIndex = ((max * clamped) / 100.0).roundToInt().coerceIn(0, max)
            audio.setStreamVolume(streamType, targetIndex, AudioManager.FLAG_SHOW_UI)
            DeviceControlOutcome(
                succeeded = true,
                message = "Media volume set to $clamped%.",
                detail = "Volume $clamped%"
            )
        }.getOrElse { err ->
            if (err is SecurityException) {
                openSettingsPanel("volume")
                DeviceControlOutcome(
                    succeeded = false,
                    message = "Android Do Not Disturb blocked changing that volume directly. Opened Volume Panel.",
                    detail = "Volume Panel opened"
                )
            } else {
                DeviceControlOutcome(false, "Could not set volume: ${err.message ?: "error"}.")
            }
        }
    }

    fun setMute(mute: Boolean): DeviceControlOutcome {
        val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return DeviceControlOutcome(false, "Audio service is unavailable.")

        return runCatching {
            val adj = if (mute) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, adj, AudioManager.FLAG_SHOW_UI)
            val ringerChanged = runCatching {
                audio.ringerMode = if (mute) AudioManager.RINGER_MODE_SILENT else AudioManager.RINGER_MODE_NORMAL
                true
            }.getOrDefault(false)

            val note = if (mute) {
                if (ringerChanged) "Phone and media muted." else "Media muted. Ringer silent mode requires Do Not Disturb access in Sound settings."
            } else {
                if (ringerChanged) "Phone and media unmuted." else "Media unmuted."
            }
            DeviceControlOutcome(
                succeeded = true,
                message = note,
                detail = if (mute) "Muted" else "Unmuted"
            )
        }.getOrElse { err ->
            DeviceControlOutcome(false, "Unable to change mute state: ${err.message ?: "restricted"}.")
        }
    }

    fun sendMediaKey(keyCode: Int, actionLabel: String): DeviceControlOutcome {
        val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return DeviceControlOutcome(false, "Audio media controller is unavailable.")
        return runCatching {
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            DeviceControlOutcome(
                succeeded = true,
                message = "Media command sent: $actionLabel.",
                detail = actionLabel
            )
        }.getOrElse { err ->
            DeviceControlOutcome(false, "Could not send media control: ${err.message ?: "error"}.")
        }
    }

    fun setAlarm(hour24: Int, minute: Int, message: String = "Aaryo AI Alarm"): Boolean {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour24.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, message.ifBlank { "Aaryo AI Alarm" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startIntentSafely(intent)
    }

    fun setTimer(seconds: Int, message: String = "Aaryo AI Timer"): Boolean {
        val safeSeconds = seconds.coerceAtLeast(1)
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, safeSeconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, message.ifBlank { "Aaryo AI Timer" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startIntentSafely(intent)
    }

    fun openCamera(videoMode: Boolean = false): Boolean {
        val action = if (videoMode) {
            MediaStore.INTENT_ACTION_VIDEO_CAMERA
        } else {
            MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA
        }
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return startIntentSafely(intent)
    }

    fun openAndroidSettings(action: String = Settings.ACTION_SETTINGS): Boolean {
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return startIntentSafely(intent)
    }

    /**
     * Opens Android 10+ inline Quick Settings Panels (Wi-Fi, Internet/Data, Volume, NFC)
     * with clean fallback to standard Settings screens on older Android versions.
     */
    fun openSettingsPanel(panelType: String): DeviceControlOutcome {
        val key = panelType.trim().lowercase()
        val (panelAction, fallbackAction, label) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            when (key) {
                "internet", "data", "mobile_data", "hotspot" -> Triple(
                    Settings.Panel.ACTION_INTERNET_CONNECTIVITY,
                    Settings.ACTION_WIRELESS_SETTINGS,
                    "Internet & Data Quick Panel"
                )
                "wifi", "wi-fi" -> Triple(
                    Settings.Panel.ACTION_WIFI,
                    Settings.ACTION_WIFI_SETTINGS,
                    "Wi-Fi Quick Panel"
                )
                "volume", "sound" -> Triple(
                    Settings.Panel.ACTION_VOLUME,
                    Settings.ACTION_SOUND_SETTINGS,
                    "Volume Quick Panel"
                )
                "nfc" -> Triple(
                    Settings.Panel.ACTION_NFC,
                    Settings.ACTION_NFC_SETTINGS,
                    "NFC Quick Panel"
                )
                else -> Triple(null, settingActionForKey(key), settingLabelForKey(key))
            }
        } else {
            Triple(null, settingActionForKey(key), settingLabelForKey(key))
        }

        if (panelAction != null && startIntentSafely(Intent(panelAction).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))) {
            return DeviceControlOutcome(
                succeeded = true,
                message = "Opened $label. Tap the switch inside the system panel (Android blocks silent background toggles).",
                detail = label
            )
        }

        val fallbackOpened = openAndroidSettings(fallbackAction)
        val fallbackLabel = settingLabelForKey(key)
        return DeviceControlOutcome(
            succeeded = fallbackOpened,
            message = if (fallbackOpened) {
                "Opened $fallbackLabel."
            } else {
                "Unable to open $fallbackLabel on this device."
            },
            detail = if (fallbackOpened) fallbackLabel else "Unavailable"
        )
    }

    fun openWebSearch(query: String): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return false
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("${AppConstants.GOOGLE_WEB_SEARCH_BASE}$encoded"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return startIntentSafely(intent)
    }

    fun openYouTubeSearch(query: String): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return false
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return startIntentSafely(intent)
    }

    fun openMapsSearchOrDirections(query: String, navigate: Boolean = false): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return false
        val encodedUri = Uri.encode(trimmed)
        val primaryUri = if (navigate) {
            Uri.parse("google.navigation:q=$encodedUri")
        } else {
            Uri.parse("geo:0,0?q=$encodedUri")
        }
        val primaryIntent = Intent(Intent.ACTION_VIEW, primaryUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (startIntentSafely(primaryIntent)) return true

        val encodedWeb = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        val webUrl = if (navigate) {
            "https://www.google.com/maps/dir/?api=1&destination=$encodedWeb"
        } else {
            "https://www.google.com/maps/search/?api=1&query=$encodedWeb"
        }
        return startIntentSafely(Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openCalendarReminder(title: String, note: String = ""): Boolean {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            if (note.isNotBlank()) {
                putExtra(CalendarContract.Events.DESCRIPTION, note)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startIntentSafely(intent)
    }

    fun openClockAlarms(): Boolean {
        val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return startIntentSafely(intent)
    }

    fun openDialer(): Boolean {
        val intent = Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return startIntentSafely(intent)
    }

    fun dialNumber(phoneNumber: String): Boolean {
        val sanitized = phoneNumber.filter { it.isDigit() || it == '+' }
        if (sanitized.isEmpty()) return openDialer()
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$sanitized"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return startIntentSafely(intent)
    }

    fun composeSms(recipient: String = "", body: String = ""): Boolean {
        val sanitizedRecipient = recipient.filter { it.isDigit() || it == '+' }
        val uri = Uri.parse("smsto:${Uri.encode(sanitizedRecipient)}")
        val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
            if (body.isNotBlank()) {
                putExtra("sms_body", body)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startIntentSafely(intent)
    }

    fun composeEmail(recipient: String = "", subject: String = "", body: String = ""): Boolean {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${recipient.trim()}")).apply {
            if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
            if (body.isNotBlank()) putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startIntentSafely(intent)
    }

    fun openWhatsAppComposer(phoneDigits: String = "", message: String = ""): Boolean {
        val digits = phoneDigits.filter { it.isDigit() }
        val encodedText = URLEncoder.encode(message.trim(), StandardCharsets.UTF_8.name())
        val url = when {
            digits.isNotEmpty() && message.isNotBlank() -> "https://wa.me/$digits?text=$encodedText"
            digits.isNotEmpty() -> "https://wa.me/$digits"
            message.isNotBlank() -> "https://api.whatsapp.com/send?text=$encodedText"
            else -> return launchInstalledApp("com.whatsapp")
        }
        return startIntentSafely(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun copyToClipboard(label: String, text: String): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return false
        return runCatching {
            clipboard.setPrimaryClip(ClipData.newPlainText(label, clean))
            true
        }.getOrDefault(false)
    }

    fun shareText(text: String): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, clean)
        }
        val chooser = Intent.createChooser(sendIntent, "Share via Aaryo AI")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return startIntentSafely(chooser)
    }

    private fun settingActionForKey(key: String): String = when (key) {
        "wifi", "wi-fi" -> Settings.ACTION_WIFI_SETTINGS
        "internet", "data", "mobile_data", "hotspot" -> Settings.ACTION_WIRELESS_SETTINGS
        "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
        "display", "brightness" -> Settings.ACTION_DISPLAY_SETTINGS
        "sound", "volume" -> Settings.ACTION_SOUND_SETTINGS
        "battery", "battery_saver" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
        "location", "gps" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
        "apps", "applications" -> Settings.ACTION_APPLICATION_SETTINGS
        "nfc" -> Settings.ACTION_NFC_SETTINGS
        else -> Settings.ACTION_SETTINGS
    }

    private fun settingLabelForKey(key: String): String = when (key) {
        "wifi", "wi-fi" -> "Wi-Fi Settings"
        "internet", "data", "mobile_data", "hotspot" -> "Network & Internet Settings"
        "bluetooth" -> "Bluetooth Settings"
        "display", "brightness" -> "Display & Brightness Settings"
        "sound", "volume" -> "Sound & Volume Settings"
        "battery", "battery_saver" -> "Battery Saver Settings"
        "location", "gps" -> "Location Settings"
        "apps", "applications" -> "App Settings"
        "nfc" -> "NFC Settings"
        else -> "Android Settings"
    }

    private fun startIntentSafely(intent: Intent): Boolean {
        return runCatching {
            appContext.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}

