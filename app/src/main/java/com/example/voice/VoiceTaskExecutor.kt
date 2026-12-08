package com.example.voice

import android.media.AudioManager
import android.view.KeyEvent
import com.example.ai.AaryoPersonality
import com.example.data.local.LocalNotesStore
import com.example.data.local.LocalRemindersStore
import com.example.database.UsageStatsRepository
import com.example.device.DeviceControlOutcome
import com.example.device.DeviceController
import com.example.device.ExpressionEvaluator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class VoiceTaskExecutionResult(
    val handledLocally: Boolean,
    val actionTitle: String? = null,
    val actionDetail: String? = null,
    val succeeded: Boolean = true,
    val spokenReply: String
)

/**
 * Executes real Play-Policy-compliant device, hardware, communication-intent, workspace, and
 * calculation tasks directly from user voice commands (English, Hindi, Hinglish) as well as
 * structured `[[ACTION:...]]` directives returned by Gemini.
 */
class VoiceTaskExecutor(
    private val deviceController: DeviceController,
    private val notesStore: LocalNotesStore,
    private val remindersStore: LocalRemindersStore,
    private val usageStatsRepository: UsageStatsRepository
) {

    suspend fun tryExecuteDirectCommand(
        rawTranscript: String,
        callSign: String = "Sir"
    ): VoiceTaskExecutionResult? {
        val clean = rawTranscript.trim()
        if (clean.isEmpty()) return null
        val cleanCallSign = callSign.trim().ifBlank { "Sir" }
        val lower = clean.lowercase(Locale.ROOT).replace("wi-fi", "wifi")

        if (AaryoPersonality.isHelloAaryoGreeting(clean)) {
            return VoiceTaskExecutionResult(
                handledLocally = true,
                actionTitle = "J.A.R.V.I.S. Core Online",
                actionDetail = "Greeting acknowledged",
                spokenReply = "At your service, $cleanCallSign. All systems are online. How may I assist you?"
            )
        }

        // 0. J.A.R.V.I.S. Morning / System Briefing
        if (containsAny(
                lower,
                "morning briefing", "daily briefing", "jarvis briefing", "aaryo briefing",
                "system report", "jarvis report", "system check", "all systems",
                "aaryo status", "good morning", "suprabhat", "briefing do", "status report"
            )
        ) {
            return dailyBriefingResult(cleanCallSign)
        }

        // 0b. Instant Time & Date Readout
        if (containsAny(
                lower,
                "what time is it", "what's the time", "whats the time", "what is the time",
                "current time", "tell me the time", "time kya hua", "kitne baje",
                "time batao", "samay kya", "abhi kitna baja"
            ) || matchesAny(lower, "time")
        ) {
            return timeAndDateResult(cleanCallSign, dateFocused = false)
        }
        if (containsAny(
                lower,
                "what is today's date", "what is the date", "today's date", "todays date",
                "aaj ki date", "aaj ki tareekh", "aaj kya date", "date batao",
                "what day is today", "aaj kaun sa din", "aaj kya din"
            ) || matchesAny(lower, "date", "today")
        ) {
            return timeAndDateResult(cleanCallSign, dateFocused = true)
        }

        // 0c. Identity / Intro
        if (containsAny(
                lower,
                "who are you", "what is your name", "what's your name", "introduce yourself",
                "tum kaun ho", "aap kaun ho", "tera naam kya", "are you jarvis"
            )
        ) {
            return VoiceTaskExecutionResult(
                handledLocally = true,
                actionTitle = "Identity Protocol",
                actionDetail = "Aaryo AI Core",
                spokenReply = "I am Aaryo, your personal J.A.R.V.I.S.-style AI operating system, $cleanCallSign. I can manage device controls, notes, reminders, and answer your questions in English or Hindi."
            )
        }

        // 1. Flashlight / Torch ON & OFF
        if (containsAny(
                lower,
                "turn on flashlight", "flashlight on", "torch on", "turn on torch",
                "flash on", "torch jalao", "flashlight jalao", "flash jalao", "light jalao",
                "torch on karo", "torch chalu karo", "flashlight chalu karo", "light on karo"
            )
        ) {
            return flashlightResult(enabled = true)
        }
        if (containsAny(
                lower,
                "turn off flashlight", "flashlight off", "torch off", "turn off torch",
                "flash off", "torch band", "flashlight band", "flash band", "light band",
                "torch off karo", "flashlight band karo", "light off karo"
            )
        ) {
            return flashlightResult(enabled = false)
        }

        // 2. Volume, Mute & Unmute
        extractVolumePercentCommand(lower)?.let { pct ->
            return volumePercentResult(pct)
        }
        if (containsAny(
                lower,
                "volume up", "increase volume", "turn up volume", "louder",
                "awaaz badhao", "awaz badhao", "volume badhao", "volume tez karo"
            )
        ) {
            return adjustVolumeResult(AudioManager.ADJUST_RAISE)
        }
        if (containsAny(
                lower,
                "volume down", "decrease volume", "turn down volume", "lower volume",
                "awaaz kam karo", "awaz kam karo", "volume kam karo", "awaaz dheere karo"
            )
        ) {
            return adjustVolumeResult(AudioManager.ADJUST_LOWER)
        }
        if (containsAny(lower, "full volume", "max volume", "maximum volume")) {
            return volumePercentResult(100)
        }
        if (containsAny(lower, "unmute", "awaaz chalu karo", "sound on karo")) {
            return muteResult(mute = false)
        }
        if (containsAny(
                lower,
                "mute phone", "mute volume", "mute audio", "silent mode",
                "phone silent karo", "phone mute karo", "awaaz band karo"
            ) || matchesAny(lower, "mute", "silent")
        ) {
            return muteResult(mute = true)
        }

        // 3. Media Playback Controls
        if (containsAny(lower, "next song", "next track", "skip song", "skip track", "agla gaana", "next music")) {
            return mediaKeyResult(KeyEvent.KEYCODE_MEDIA_NEXT, "Next Track")
        }
        if (containsAny(lower, "previous song", "previous track", "last song", "pichla gaana", "previous music")) {
            return mediaKeyResult(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Previous Track")
        }
        if (containsAny(lower, "stop music", "stop song", "music band karo", "gaana band karo")) {
            return mediaKeyResult(KeyEvent.KEYCODE_MEDIA_STOP, "Stop Media")
        }
        if (containsAny(
                lower,
                "pause music", "pause song", "play music", "resume music", "play pause",
                "pause media", "play media", "gaana roko", "music roko", "gaana chalao"
            )
        ) {
            return mediaKeyResult(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "Play / Pause")
        }

        // 4. Countdown Timer (parse duration e.g. "set timer for 5 minutes", "30 second timer")
        if (containsAny(lower, "timer")) {
            parseTimerSeconds(lower)?.let { seconds ->
                return setTimerResult(seconds)
            }
        }

        // 5. Alarm with specific time OR open Alarms screen
        if (containsAny(lower, "alarm", "clock")) {
            parseAlarmTime(lower)?.let { (hour24, minute) ->
                return setAlarmResult(hour24, minute)
            }
            if (containsAny(
                    lower,
                    "open alarm", "open alarms", "show alarms", "open clock",
                    "alarm kholo", "clock kholo", "set alarm"
                )
            ) {
                return openAlarmsResult()
            }
        }

        // 6. Camera Launch (Photo / Video)
        if (containsAny(lower, "record video", "video camera", "open video", "video camera kholo", "video record karo")) {
            return openCameraResult(videoMode = true)
        }
        if (containsAny(lower, "open camera", "take photo", "take a photo", "take picture", "camera kholo", "photo khincho")) {
            return openCameraResult(videoMode = false)
        }

        // 7. Read / Save Notes
        if (matchesAny(
                lower,
                "read notes", "read my notes", "show notes", "show my notes",
                "list notes", "mere notes", "notes dikhao", "notes sunao", "notes batao"
            )
        ) {
            return readNotesResult()
        }
        extractAfterPrefixes(
            clean,
            listOf(
                "save a note to ", "save a note ", "save note ", "take a note to ",
                "take a note ", "make a note to ", "make a note ", "write a note ",
                "note that ", "note banao ", "note save karo ", "note likho "
            )
        )?.let { noteBody ->
            return saveNoteResult(noteBody)
        }

        // 8. Read / Add Reminders
        if (matchesAny(
                lower,
                "read reminders", "read my reminders", "show reminders", "show my reminders",
                "list reminders", "mere reminders", "reminders dikhao", "reminders batao"
            )
        ) {
            return readRemindersResult()
        }
        extractAfterPrefixes(
            clean,
            listOf(
                "remind me to ", "remind me ", "set a reminder to ", "set a reminder for ",
                "set reminder to ", "set reminder ", "add a reminder to ", "add reminder ",
                "create reminder ", "yaad dilana ", "reminder lagao ", "reminder set karo "
            )
        )?.let { reminderBody ->
            return addReminderResult(reminderBody)
        }

        // 9. Device Telemetry (Battery, Storage, RAM, Network status)
        if (!containsAny(lower, "battery saver") && containsAny(
                lower,
                "battery", "charge", "charging", "storage", "space", "ram", "memory status",
                "device status", "phone status", "telemetry", "system status", "network status",
                "wifi status", "battery kitni", "battery batao", "storage batao", "ram batao",
                "network batao", "storage kitna", "phone kitna charge"
            )
        ) {
            return telemetryResult()
        }

        // 10. Math Evaluation
        extractMathExpression(clean)?.let { expr ->
            return evaluateMathResult(expr)
        }

        // 11. Maps Navigation & Search
        extractAfterPrefixes(
            clean,
            listOf(
                "navigate to ", "directions to ", "route to ", "take me to ",
                "rasta dikhao ", "navigation to "
            )
        )?.let { destination ->
            return openMapsResult(destination, navigate = true)
        }
        extractAfterPrefixes(
            clean,
            listOf("find on map ", "search maps for ", "open maps for ", "map pe dikhao ")
        )?.let { place ->
            return openMapsResult(place, navigate = false)
        }

        // 12. YouTube Search
        extractAfterPrefixes(
            clean,
            listOf(
                "search youtube for ", "youtube search for ", "youtube search ",
                "play on youtube ", "youtube pe search karo ", "youtube par search karo "
            )
        )?.let { query ->
            return youtubeSearchResult(query)
        }
        if (lower.startsWith("youtube ") && lower.length > 10 && !matchesAny(lower, "youtube", "youtube app")) {
            return youtubeSearchResult(clean.substring("youtube ".length))
        }

        // 13. Web Search (Google)
        extractAfterPrefixes(
            clean,
            listOf(
                "search google for ", "google search for ", "google search ",
                "search on google for ", "search on google ", "search for ",
                "google pe search karo ", "google par search karo ", "search web for "
            )
        )?.let { query ->
            return webSearchResult(query)
        }

        // 14. Phone Dialer & Safe Number Pre-fill
        if (containsAny(lower, "open dialer", "open phone", "dialer kholo", "phone dialer")) {
            return openDialerResult()
        }
        extractCallTarget(clean)?.let { target ->
            val digits = target.filter { it.isDigit() || it == '+' }
            return if (digits.count { it.isDigit() } >= 3) {
                dialNumberResult(digits)
            } else {
                openDialerForContactHint(target)
            }
        }

        // 15. SMS / WhatsApp / Email Composer
        extractAfterPrefixes(
            clean,
            listOf("send sms ", "send text ", "send message ", "sms bhejo ", "message bhejo ")
        )?.let { body ->
            return composeSmsResult(recipient = "", body = body)
        }
        extractAfterPrefixes(
            clean,
            listOf("send whatsapp ", "whatsapp message ", "whatsapp par message ")
        )?.let { body ->
            return openWhatsAppResult(phoneDigits = "", message = body)
        }
        extractAfterPrefixes(
            clean,
            listOf("send email ", "compose email ", "write email ", "email bhejo ")
        )?.let { body ->
            return composeEmailResult(recipient = "", body = body)
        }

        // 16. Clipboard & Share
        extractAfterPrefixes(clean, listOf("copy ", "clipboard pe copy karo "))?.let { textToCopy ->
            if (textToCopy.isNotBlank()) return copyTextResult(textToCopy)
        }
        extractAfterPrefixes(clean, listOf("share ", "text share karo "))?.let { textToShare ->
            if (textToShare.isNotBlank()) return shareTextResult(textToShare)
        }

        // 17. Quick Settings Panels & Specific Android Settings
        if (containsAny(
                lower,
                "toggle wifi", "wifi on", "wifi off", "wi-fi on", "wi-fi off",
                "wifi panel", "wifi settings", "wi-fi settings", "open wifi",
                "wifi kholo", "wifi on karo", "wifi off karo", "wifi band karo", "wifi chalu karo"
            )
        ) {
            return settingsPanelResult("wifi")
        }
        if (containsAny(
                lower,
                "mobile data", "internet panel", "toggle data", "data on", "data off",
                "data on karo", "data off karo", "hotspot", "internet settings", "net on karo", "net off karo"
            )
        ) {
            return settingsPanelResult("internet")
        }
        if (containsAny(lower, "volume panel", "sound panel")) {
            return settingsPanelResult("volume")
        }
        if (containsAny(lower, "nfc panel", "nfc settings", "open nfc")) {
            return settingsPanelResult("nfc")
        }
        if (containsAny(lower, "bluetooth settings", "open bluetooth", "bluetooth kholo", "bluetooth on", "bluetooth off")) {
            return settingsPanelResult("bluetooth")
        }
        if (containsAny(lower, "display settings", "brightness settings", "brightness", "screen brightness")) {
            return settingsPanelResult("display")
        }
        if (containsAny(lower, "sound settings", "ringtone settings")) {
            return settingsPanelResult("sound")
        }
        if (containsAny(lower, "battery saver")) {
            return settingsPanelResult("battery")
        }
        if (containsAny(lower, "location settings", "gps settings", "open location", "location kholo")) {
            return settingsPanelResult("location")
        }
        if (matchesAny(
                lower,
                "open settings", "settings", "open system settings", "android settings",
                "settings kholo", "setting kholo"
            )
        ) {
            return settingsPanelResult("general")
        }

        // 18. Calendar Events
        if (containsAny(lower, "add calendar event", "calendar event", "open calendar", "calendar kholo")) {
            val eventTitle = extractAfterPrefixes(
                clean,
                listOf("add calendar event ", "create calendar event ", "calendar event ", "open calendar ")
            ).orEmpty().ifBlank { "Aaryo AI Event" }
            return openCalendarResult(eventTitle)
        }

        // 19. Launch installed app ("open YouTube", "WhatsApp kholo", "launch Chrome")
        extractAppLaunchTarget(clean)?.let { targetApp ->
            return launchAppResult(targetApp)
        }

        return null
    }

    /**
     * Parses and executes a structured `[[ACTION:TYPE|PARAM1|PARAM2]]` tag if Gemini emitted one.
     * Strips the tag from the visible/spoken reply and returns the verified result.
     */
    suspend fun processGeminiResponse(
        rawReply: String,
        callSign: String = "Sir"
    ): VoiceTaskExecutionResult {
        val match = ACTION_TAG_REGEX.find(rawReply)
            ?: return VoiceTaskExecutionResult(
                handledLocally = false,
                spokenReply = rawReply.trim()
            )

        val type = match.groupValues[1].trim().uppercase(Locale.ROOT)
        val param1 = match.groupValues.getOrNull(2)?.trim().orEmpty()
        val param2 = match.groupValues.getOrNull(3)?.trim().orEmpty()
        val cleanText = rawReply.replace(ACTION_TAG_REGEX, "").trim()

        val execution = when (type) {
            "FLASHLIGHT" -> flashlightResult(param1.equals("on", ignoreCase = true) || param1.equals("true", ignoreCase = true))
            "VOLUME" -> when (param1.lowercase(Locale.ROOT)) {
                "up", "raise", "increase" -> adjustVolumeResult(AudioManager.ADJUST_RAISE)
                "down", "lower", "decrease" -> adjustVolumeResult(AudioManager.ADJUST_LOWER)
                "mute", "silent" -> muteResult(mute = true)
                "unmute" -> muteResult(mute = false)
                else -> param1.toIntOrNull()?.let { volumePercentResult(it) }
                    ?: adjustVolumeResult(AudioManager.ADJUST_RAISE)
            }
            "MEDIA" -> when (param1.lowercase(Locale.ROOT)) {
                "next" -> mediaKeyResult(KeyEvent.KEYCODE_MEDIA_NEXT, "Next Track")
                "previous", "prev" -> mediaKeyResult(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Previous Track")
                "stop" -> mediaKeyResult(KeyEvent.KEYCODE_MEDIA_STOP, "Stop Media")
                else -> mediaKeyResult(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "Play / Pause")
            }
            "SET_ALARM" -> {
                val parsed = parseColonTime(param1) ?: parseAlarmTime(param1.lowercase(Locale.ROOT))
                if (parsed != null) {
                    setAlarmResult(parsed.first, parsed.second, param2.ifBlank { "Aaryo AI Alarm" })
                } else {
                    openAlarmsResult()
                }
            }
            "SET_TIMER" -> {
                val secs = param1.toIntOrNull() ?: parseTimerSeconds(param1.lowercase(Locale.ROOT)) ?: 60
                setTimerResult(secs, param2.ifBlank { "Aaryo AI Timer" })
            }
            "OPEN_CAMERA" -> openCameraResult(videoMode = param1.equals("video", ignoreCase = true))
            "DIAL_NUMBER" -> {
                val digits = param1.filter { it.isDigit() || it == '+' }
                if (digits.count { it.isDigit() } >= 3) dialNumberResult(digits) else openDialerResult()
            }
            "COMPOSE_SMS" -> composeSmsResult(recipient = param1, body = param2)
            "COMPOSE_EMAIL" -> composeEmailResult(recipient = param1, body = param2)
            "WHATSAPP_MESSAGE" -> openWhatsAppResult(phoneDigits = param1, message = param2)
            "OPEN_MAPS" -> openMapsResult(
                query = param1,
                navigate = param2.equals("navigate", ignoreCase = true) || param2.equals("directions", ignoreCase = true)
            )
            "YOUTUBE_SEARCH" -> youtubeSearchResult(param1)
            "SETTINGS_PANEL", "OPEN_SETTINGS" -> settingsPanelResult(param1.ifBlank { "general" })
            "COPY_TEXT" -> copyTextResult(param1)
            "SHARE_TEXT" -> shareTextResult(param1)
            "SAVE_NOTE" -> saveNoteResult(if (param2.isNotBlank()) "$param1: $param2" else param1)
            "ADD_REMINDER" -> addReminderResult(if (param2.isNotBlank()) "$param1 $param2" else param1)
            "OPEN_APP" -> launchAppResult(param1)
            "OPEN_ALARMS" -> openAlarmsResult()
            "OPEN_CALENDAR" -> openCalendarResult(param1.ifBlank { "Aaryo AI Event" })
            "OPEN_DIALER" -> openDialerResult()
            "WEB_SEARCH" -> webSearchResult(param1)
            "CHECK_TELEMETRY" -> telemetryResult()
            "DAILY_BRIEFING" -> dailyBriefingResult(callSign.trim().ifBlank { "Sir" })
            "CHECK_TIME" -> timeAndDateResult(callSign.trim().ifBlank { "Sir" }, dateFocused = false)
            "EVALUATE_MATH" -> evaluateMathResult(param1)
            else -> null
        } ?: return VoiceTaskExecutionResult(
            handledLocally = false,
            spokenReply = cleanText.ifBlank { rawReply }
        )

        val finalReply = when {
            !execution.succeeded -> execution.spokenReply
            type == "CHECK_TELEMETRY" || type == "DAILY_BRIEFING" || type == "CHECK_TIME" ||
                type == "EVALUATE_MATH" || type == "FLASHLIGHT" || type == "VOLUME" ||
                type == "SETTINGS_PANEL" -> execution.spokenReply
            cleanText.isNotBlank() -> "$cleanText (${execution.actionDetail ?: execution.actionTitle})"
            else -> execution.spokenReply
        }

        return execution.copy(spokenReply = finalReply)
    }

    private suspend fun flashlightResult(enabled: Boolean): VoiceTaskExecutionResult {
        val outcome = deviceController.setFlashlight(enabled)
        if (outcome.succeeded) usageStatsRepository.recordAgentAction()
        return outcome.toVoiceResult(
            title = if (enabled) "Flashlight ON" else "Flashlight OFF"
        )
    }

    private suspend fun adjustVolumeResult(direction: Int): VoiceTaskExecutionResult {
        val outcome = deviceController.adjustVolume(direction)
        if (outcome.succeeded) usageStatsRepository.recordAgentAction()
        return outcome.toVoiceResult(
            title = if (direction == AudioManager.ADJUST_RAISE) "Volume Up" else "Volume Down"
        )
    }

    private suspend fun volumePercentResult(percent: Int): VoiceTaskExecutionResult {
        val outcome = deviceController.setVolumePercent(percent)
        if (outcome.succeeded) usageStatsRepository.recordAgentAction()
        return outcome.toVoiceResult(title = "Volume $percent%")
    }

    private suspend fun muteResult(mute: Boolean): VoiceTaskExecutionResult {
        val outcome = deviceController.setMute(mute)
        if (outcome.succeeded) usageStatsRepository.recordAgentAction()
        return outcome.toVoiceResult(title = if (mute) "Audio Muted" else "Audio Unmuted")
    }

    private suspend fun mediaKeyResult(keyCode: Int, label: String): VoiceTaskExecutionResult {
        val outcome = deviceController.sendMediaKey(keyCode, label)
        if (outcome.succeeded) usageStatsRepository.recordAgentAction()
        return outcome.toVoiceResult(title = "Media: $label")
    }

    private suspend fun setAlarmResult(
        hour24: Int,
        minute: Int,
        label: String = "Aaryo AI Alarm"
    ): VoiceTaskExecutionResult {
        val launched = deviceController.setAlarm(hour24, minute, label)
        if (launched) usageStatsRepository.recordAgentAction()
        val formattedTime = format12HourTime(hour24, minute)
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = "Set Alarm $formattedTime",
            actionDetail = if (launched) formattedTime else "Clock unavailable",
            succeeded = launched,
            spokenReply = if (launched) {
                "Setting alarm for $formattedTime."
            } else {
                "No Clock alarm handler was found on this device."
            }
        )
    }

    private suspend fun setTimerResult(
        seconds: Int,
        label: String = "Aaryo AI Timer"
    ): VoiceTaskExecutionResult {
        val launched = deviceController.setTimer(seconds, label)
        if (launched) usageStatsRepository.recordAgentAction()
        val durationText = formatDuration(seconds)
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = "Set Timer ($durationText)",
            actionDetail = if (launched) durationText else "Clock unavailable",
            succeeded = launched,
            spokenReply = if (launched) {
                "Starting a $durationText timer."
            } else {
                "No Clock timer handler was found on this device."
            }
        )
    }

    private suspend fun openCameraResult(videoMode: Boolean): VoiceTaskExecutionResult {
        val launched = deviceController.openCamera(videoMode)
        if (launched) usageStatsRepository.recordAgentAction()
        val modeName = if (videoMode) "Video Camera" else "Camera"
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = modeName,
            actionDetail = if (launched) "Opened" else "Unavailable",
            succeeded = launched,
            spokenReply = if (launched) "Opening $modeName." else "No $modeName app was found on this device."
        )
    }

    private suspend fun settingsPanelResult(panelKey: String): VoiceTaskExecutionResult {
        val outcome = deviceController.openSettingsPanel(panelKey)
        if (outcome.succeeded) usageStatsRepository.recordAgentAction()
        return outcome.toVoiceResult(title = outcome.detail.ifBlank { "System Settings" })
    }

    private suspend fun openMapsResult(query: String, navigate: Boolean): VoiceTaskExecutionResult {
        val cleanQuery = query.trim()
        val launched = deviceController.openMapsSearchOrDirections(cleanQuery, navigate)
        if (launched) usageStatsRepository.recordAgentAction()
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = if (navigate) "Navigate" else "Maps Search",
            actionDetail = cleanQuery,
            succeeded = launched,
            spokenReply = if (launched) {
                if (navigate) "Opening navigation to $cleanQuery." else "Showing $cleanQuery on Maps."
            } else {
                "No Maps or browser app is available on this device."
            }
        )
    }

    private suspend fun youtubeSearchResult(query: String): VoiceTaskExecutionResult {
        val cleanQuery = query.trim()
        val launched = deviceController.openYouTubeSearch(cleanQuery)
        if (launched) usageStatsRepository.recordAgentAction()
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = "YouTube Search",
            actionDetail = cleanQuery,
            succeeded = launched,
            spokenReply = if (launched) {
                "Searching YouTube for $cleanQuery."
            } else {
                "Unable to open YouTube search for $cleanQuery."
            }
        )
    }

    private suspend fun dialNumberResult(digits: String): VoiceTaskExecutionResult {
        val launched = deviceController.dialNumber(digits)
        if (launched) usageStatsRepository.recordAgentAction()
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = "Dial $digits",
            actionDetail = if (launched) "Number pre-filled" else "Dialer unavailable",
            succeeded = launched,
            spokenReply = if (launched) {
                "Opened the phone dialer with $digits ready. Tap Call to place the call."
            } else {
                "No phone dialer app was found on this device."
            }
        )
    }

    private suspend fun openDialerForContactHint(targetName: String): VoiceTaskExecutionResult {
        val launched = deviceController.openDialer()
        if (launched) usageStatsRepository.recordAgentAction()
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = "Phone Dialer",
            actionDetail = targetName,
            succeeded = launched,
            spokenReply = if (launched) {
                "Opened phone dialer. Pick '$targetName' or enter their digits to tap Call (Aaryo does not read private contacts silently)."
            } else {
                "No phone dialer app was found on this device."
            }
        )
    }

    private suspend fun composeSmsResult(recipient: String, body: String): VoiceTaskExecutionResult {
        val launched = deviceController.composeSms(recipient, body)
        if (launched) usageStatsRepository.recordAgentAction()
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = "SMS Composer",
            actionDetail = body.take(32).ifBlank { "Draft opened" },
            succeeded = launched,
            spokenReply = if (launched) {
                "Opened SMS composer with your message ready. Confirm recipient and tap Send."
            } else {
                "No SMS messaging app was found on this device."
            }
        )
    }

    private suspend fun composeEmailResult(recipient: String, body: String): VoiceTaskExecutionResult {
        val launched = deviceController.composeEmail(recipient = recipient, body = body)
        if (launched) usageStatsRepository.recordAgentAction()
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = "Email Composer",
            actionDetail = recipient.ifBlank { "Draft opened" },
            succeeded = launched,
            spokenReply = if (launched) {
                "Opened email composer with your draft ready."
            } else {
                "No email app was found on this device."
            }
        )
    }

    private suspend fun openWhatsAppResult(phoneDigits: String, message: String): VoiceTaskExecutionResult {
        val launched = deviceController.openWhatsAppComposer(phoneDigits, message)
        if (launched) usageStatsRepository.recordAgentAction()
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = "WhatsApp Composer",
            actionDetail = message.take(32).ifBlank { "Opened" },
            succeeded = launched,
            spokenReply = if (launched) {
                "Opened WhatsApp with your draft ready to send."
            } else {
                "Unable to open WhatsApp on this device."
            }
        )
    }

    private suspend fun copyTextResult(text: String): VoiceTaskExecutionResult {
        val copied = deviceController.copyToClipboard("Aaryo Voice", text)
        if (copied) usageStatsRepository.recordAgentAction()
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = "Copied to Clipboard",
            actionDetail = text.take(32),
            succeeded = copied,
            spokenReply = if (copied) "Copied '$text' to your clipboard." else "Clipboard is unavailable."
        )
    }

    private suspend fun shareTextResult(text: String): VoiceTaskExecutionResult {
        val shared = deviceController.shareText(text)
        if (shared) usageStatsRepository.recordAgentAction()
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = "Share Sheet",
            actionDetail = text.take(32),
            succeeded = shared,
            spokenReply = if (shared) "Opened share sheet for '$text'." else "Unable to open share sheet."
        )
    }

    private suspend fun saveNoteResult(rawBody: String): VoiceTaskExecutionResult {
        val cleanBody = rawBody.trim()
        if (cleanBody.isEmpty()) {
            return VoiceTaskExecutionResult(
                handledLocally = true,
                actionTitle = "Note Empty",
                succeeded = false,
                spokenReply = "Please tell me what you would like to save in the note."
            )
        }
        val title = cleanBody.split(" ").take(5).joinToString(" ").take(40)
        notesStore.saveNote(title = title, content = cleanBody)
        usageStatsRepository.recordAgentAction()
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = "Saved Note",
            actionDetail = title,
            succeeded = true,
            spokenReply = "Note saved: $cleanBody"
        )
    }

    private fun readNotesResult(): VoiceTaskExecutionResult {
        val notes = notesStore.notes.value
        if (notes.isEmpty()) {
            return VoiceTaskExecutionResult(
                handledLocally = true,
                actionTitle = "Local Notes",
                actionDetail = "0 notes",
                spokenReply = "You have no saved notes yet. Say 'Save note' followed by your text to create one."
            )
        }
        val summary = notes.take(4).joinToString(". ") { "${it.title}: ${it.content}".trim().trimEnd(':') }
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = "Read Notes (${notes.size})",
            actionDetail = "${notes.size} saved",
            spokenReply = "You have ${notes.size} saved notes. $summary"
        )
    }

    private suspend fun addReminderResult(rawReminder: String): VoiceTaskExecutionResult {
        val clean = rawReminder.trim()
        if (clean.isEmpty()) {
            return VoiceTaskExecutionResult(
                handledLocally = true,
                actionTitle = "Reminder Empty",
                succeeded = false,
                spokenReply = "Tell me what you want me to remind you about."
            )
        }
        val timeHintMatch = Regex(
            "\\b(?:at|around|by)\\s+([0-9]{1,2}(?::[0-9]{2})?\\s*(?:am|pm|a\\.m\\.|p\\.m\\.)?)",
            RegexOption.IGNORE_CASE
        ).find(clean)
        val hint = timeHintMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
        remindersStore.addReminder(title = clean, scheduleHint = hint)
        usageStatsRepository.recordAgentAction()
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = "Reminder Added",
            actionDetail = clean,
            succeeded = true,
            spokenReply = "Reminder added: $clean"
        )
    }

    private fun readRemindersResult(): VoiceTaskExecutionResult {
        val pending = remindersStore.reminders.value.filterNot { it.isCompleted }
        if (pending.isEmpty()) {
            return VoiceTaskExecutionResult(
                handledLocally = true,
                actionTitle = "Reminders",
                actionDetail = "No pending reminders",
                spokenReply = "You have no pending reminders."
            )
        }
        val summary = pending.take(4).joinToString(", ") { it.title }
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = "Reminders (${pending.size})",
            actionDetail = "${pending.size} pending",
            spokenReply = "You have ${pending.size} pending reminders: $summary."
        )
    }

    suspend fun dailyBriefingResult(callSign: String = "Sir"): VoiceTaskExecutionResult {
        val cleanCallSign = callSign.trim().ifBlank { "Sir" }
        val t = deviceController.readTelemetry()
        usageStatsRepository.recordAgentAction()
        val now = Date()
        val timeText = SimpleDateFormat("h:mm a", Locale.getDefault()).format(now)
        val dateText = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(now)
        val batteryText = if (t.battery.levelPercent >= 0) {
            "${t.battery.levelPercent}%${if (t.battery.isCharging) " and charging" else ""}"
        } else {
            "unavailable"
        }
        val pendingReminders = remindersStore.reminders.value.count { !it.isCompleted }
        val notesCount = notesStore.notes.value.size
        val reminderSentence = when (pendingReminders) {
            0 -> "You have no pending reminders."
            1 -> "You have 1 pending reminder."
            else -> "You have $pendingReminders pending reminders."
        }
        val notesSentence = if (notesCount > 0) " $notesCount voice notes are stored locally." else ""
        val reply = String.format(
            Locale.US,
            "All systems nominal, %s. It is %s on %s. Battery is at %s, network is %s, and free storage is %.1f gigabytes. %s%s How may I assist you?",
            cleanCallSign,
            timeText,
            dateText,
            batteryText,
            t.networkLabel,
            t.freeStorageGb,
            reminderSentence,
            notesSentence
        )
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = "J.A.R.V.I.S. Briefing",
            actionDetail = "$timeText • Battery $batteryText",
            succeeded = true,
            spokenReply = reply
        )
    }

    private fun timeAndDateResult(callSign: String, dateFocused: Boolean): VoiceTaskExecutionResult {
        val now = Date()
        val timeText = SimpleDateFormat("h:mm a", Locale.getDefault()).format(now)
        val dateText = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault()).format(now)
        val reply = if (dateFocused) {
            "Today is $dateText, $callSign. The current time is $timeText."
        } else {
            "The current time is $timeText on $dateText, $callSign."
        }
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = if (dateFocused) "Date Readout" else "Time Readout",
            actionDetail = if (dateFocused) dateText else timeText,
            succeeded = true,
            spokenReply = reply
        )
    }

    private suspend fun telemetryResult(): VoiceTaskExecutionResult {
        val t = deviceController.readTelemetry()
        usageStatsRepository.recordAgentAction()
        val batteryText = if (t.battery.levelPercent >= 0) {
            "${t.battery.levelPercent}%${if (t.battery.isCharging) " (charging)" else ""}"
        } else {
            "unavailable"
        }
        val reply = String.format(
            Locale.US,
            "%s status: Battery is %s. Network is %s. Available RAM is %d MB out of %d MB, and free storage is %.1f GB out of %.1f GB.",
            t.deviceName,
            batteryText,
            t.networkLabel,
            t.availableRamMb,
            t.totalRamMb,
            t.freeStorageGb,
            t.totalStorageGb
        )
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = "Device Telemetry",
            actionDetail = "Battery $batteryText • ${t.networkLabel}",
            succeeded = true,
            spokenReply = reply
        )
    }

    private suspend fun evaluateMathResult(rawExpr: String): VoiceTaskExecutionResult {
        val normalized = rawExpr
            .lowercase(Locale.ROOT)
            .replace("multiplied by", "*")
            .replace("divided by", "/")
            .replace("divide by", "/")
            .replace("to the power of", "^")
            .replace("power", "^")
            .replace("times", "*")
            .replace("into", "*")
            .replace("plus", "+")
            .replace("minus", "-")
            .replace("?", "")
            .trim()
        return ExpressionEvaluator.evaluate(normalized).fold(
            onSuccess = { value ->
                usageStatsRepository.recordAgentAction()
                VoiceTaskExecutionResult(
                    handledLocally = true,
                    actionTitle = "Calculation",
                    actionDetail = "$normalized = $value",
                    succeeded = true,
                    spokenReply = "The result of $normalized is $value."
                )
            },
            onFailure = { err ->
                VoiceTaskExecutionResult(
                    handledLocally = true,
                    actionTitle = "Calculation Failed",
                    actionDetail = err.message,
                    succeeded = false,
                    spokenReply = "I could not calculate '$rawExpr': ${err.message ?: "invalid expression"}."
                )
            }
        )
    }

    private suspend fun webSearchResult(query: String): VoiceTaskExecutionResult {
        val cleanQuery = query.trim()
        val launched = deviceController.openWebSearch(cleanQuery)
        if (launched) usageStatsRepository.recordAgentAction()
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = "Web Search",
            actionDetail = cleanQuery,
            succeeded = launched,
            spokenReply = if (launched) {
                "Searching Google for $cleanQuery."
            } else {
                "No browser app is available to search for $cleanQuery."
            }
        )
    }

    private suspend fun openAlarmsResult(): VoiceTaskExecutionResult {
        val launched = deviceController.openClockAlarms()
        if (launched) usageStatsRepository.recordAgentAction()
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = "Clock Alarms",
            actionDetail = if (launched) "Opened" else "Unavailable",
            succeeded = launched,
            spokenReply = if (launched) "Opening your clock and alarms." else "No Clock alarm handler was found on this device."
        )
    }

    private suspend fun openCalendarResult(title: String): VoiceTaskExecutionResult {
        val launched = deviceController.openCalendarReminder(title)
        if (launched) usageStatsRepository.recordAgentAction()
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = "Calendar Event",
            actionDetail = title,
            succeeded = launched,
            spokenReply = if (launched) "Opening Calendar for '$title'." else "No Calendar app was found on this device."
        )
    }

    private suspend fun openDialerResult(): VoiceTaskExecutionResult {
        val launched = deviceController.openDialer()
        if (launched) usageStatsRepository.recordAgentAction()
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = "Phone Dialer",
            actionDetail = if (launched) "Opened" else "Unavailable",
            succeeded = launched,
            spokenReply = if (launched) "Opening the phone dialer." else "No phone dialer app was found on this device."
        )
    }

    private suspend fun launchAppResult(targetApp: String): VoiceTaskExecutionResult {
        val cleanTarget = targetApp.trim()
            .removePrefix("the ")
            .removeSuffix(" app")
            .trim()
        val apps = deviceController.queryLaunchableApps(limit = 100)
        val matched = apps.firstOrNull { it.label.equals(cleanTarget, ignoreCase = true) }
            ?: apps.firstOrNull { it.label.startsWith(cleanTarget, ignoreCase = true) }
            ?: apps.firstOrNull { it.label.contains(cleanTarget, ignoreCase = true) }

        if (matched == null) {
            return VoiceTaskExecutionResult(
                handledLocally = true,
                actionTitle = "App Not Found",
                actionDetail = cleanTarget,
                succeeded = false,
                spokenReply = "I could not find an installed app named '$cleanTarget' on this device."
            )
        }
        val launched = deviceController.launchInstalledApp(matched.packageName)
        if (launched) usageStatsRepository.recordAgentAction()
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = "Launch ${matched.label}",
            actionDetail = matched.packageName,
            succeeded = launched,
            spokenReply = if (launched) {
                "Opening ${matched.label}."
            } else {
                "Unable to launch ${matched.label}."
            }
        )
    }

    private fun DeviceControlOutcome.toVoiceResult(title: String): VoiceTaskExecutionResult =
        VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = title,
            actionDetail = detail.ifBlank { null },
            succeeded = succeeded,
            spokenReply = message
        )

    private fun extractVolumePercentCommand(lower: String): Int? {
        if (!lower.contains("volume")) return null
        val match = Regex("(?:volume|sound).*?(\\d{1,3})\\s*(?:%|percent)?").find(lower)
            ?: return null
        val number = match.groupValues[1].toIntOrNull() ?: return null
        return number.coerceIn(0, 100)
    }

    private fun parseTimerSeconds(lower: String): Int? {
        val hourMatch = Regex("(\\d+)\\s*(?:hour|hours|hr|hrs|ghanta|ghante)").find(lower)
        val minMatch = Regex("(\\d+)\\s*(?:minute|minutes|min|mins|mint|m)").find(lower)
        val secMatch = Regex("(\\d+)\\s*(?:second|seconds|sec|secs|s)").find(lower)
        val hours = hourMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val mins = minMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val secs = secMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val total = (hours * 3600) + (mins * 60) + secs
        return total.takeIf { it > 0 }
    }

    private fun parseColonTime(raw: String): Pair<Int, Int>? {
        val match = Regex("^(\\d{1,2}):(\\d{2})$").find(raw.trim()) ?: return null
        val h = match.groupValues[1].toIntOrNull()?.coerceIn(0, 23) ?: return null
        val m = match.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: return null
        return h to m
    }

    private fun parseAlarmTime(lower: String): Pair<Int, Int>? {
        val match = Regex(
            "(?:for|at|subah|shaam|sham|raat|dopahar)?\\s*(\\d{1,2})(?:[:\\s](\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.|baje)?"
        ).find(lower) ?: return null

        val rawHour = match.groupValues[1].toIntOrNull() ?: return null
        if (rawHour !in 0..23) return null
        val minute = match.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
        val suffix = match.groupValues[3].lowercase(Locale.ROOT)
        val isPmContext = suffix.startsWith("p") || lower.contains("shaam") || lower.contains("sham") || lower.contains("raat")
        val isAmContext = suffix.startsWith("a") || lower.contains("subah") || lower.contains("morning")

        val hour24 = when {
            isPmContext && rawHour in 1..11 -> rawHour + 12
            isAmContext && rawHour == 12 -> 0
            else -> rawHour
        }
        return hour24 to minute
    }

    private fun format12HourTime(hour24: Int, minute: Int): String {
        val period = if (hour24 >= 12) "PM" else "AM"
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format(Locale.US, "%d:%02d %s", hour12, minute, period)
    }

    private fun formatDuration(seconds: Int): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return buildList {
            if (h > 0) add("$h hr")
            if (m > 0) add("$m min")
            if (s > 0 || isEmpty()) add("$s sec")
        }.joinToString(" ")
    }

    private fun extractCallTarget(text: String): String? {
        val clean = text.trim()
        val lower = clean.lowercase(Locale.ROOT)
        extractAfterPrefixes(clean, listOf("call ", "dial ", "phone "))?.let { target ->
            if (target.isNotBlank()) return target
        }
        val hindiSuffixes = listOf(" par call karo", " pe call karo", " ko call karo", " dial karo")
        for (suffix in hindiSuffixes) {
            if (lower.endsWith(suffix) && clean.length > suffix.length) {
                return clean.substring(0, clean.length - suffix.length).trim()
            }
        }
        return null
    }

    private fun extractAfterPrefixes(text: String, prefixes: List<String>): String? {
        val lower = text.lowercase(Locale.ROOT)
        for (prefix in prefixes) {
            if (lower.startsWith(prefix)) {
                return text.substring(prefix.length).trim()
            }
        }
        return null
    }

    private fun extractMathExpression(text: String): String? {
        val trimmed = text.trim()
        val prefixBody = extractAfterPrefixes(
            trimmed,
            listOf(
                "calculate ", "compute ", "evaluate ", "solve ", "what is ", "how much is ",
                "kitna hota hai ", "hisab karo "
            )
        )
        if (prefixBody != null && prefixBody.any { it.isDigit() }) {
            return prefixBody
        }
        if (trimmed.any { it.isDigit() } &&
            (trimmed.contains('+') || trimmed.contains('-') || trimmed.contains('*') ||
                trimmed.contains('/') || trimmed.contains('^') || trimmed.contains('×') || trimmed.contains('÷'))
        ) {
            val looksPureMath = trimmed.all { it.isDigit() || it in "+-*/^%().×÷− " }
            if (looksPureMath) return trimmed
        }
        return null
    }

    private fun extractAppLaunchTarget(text: String): String? {
        val clean = text.trim()
        val lower = clean.lowercase(Locale.ROOT)
        extractAfterPrefixes(clean, listOf("open ", "launch ", "start ", "run "))?.let { target ->
            if (target.isNotBlank()) return target
        }
        val hindiSuffixes = listOf(" open karo", " kholo", " chalao", " start karo")
        for (suffix in hindiSuffixes) {
            if (lower.endsWith(suffix) && clean.length > suffix.length) {
                return clean.substring(0, clean.length - suffix.length).trim()
            }
        }
        return null
    }

    private fun matchesAny(lower: String, vararg phrases: String): Boolean {
        val normalized = lower.trim().trimEnd('.', '?', '!')
        return phrases.any { normalized == it || normalized.startsWith("$it ") }
    }

    private fun containsAny(lower: String, vararg keywords: String): Boolean {
        return keywords.any { lower.contains(it) }
    }

    companion object {
        private val ACTION_TAG_REGEX = Regex("\\[\\[ACTION:([A-Z_]+)(?:\\|([^|\\]]*))?(?:\\|([^\\]]*))?]]")

        const val VOICE_AGENT_SYSTEM_ADDON = """You are Aaryo's Voice Command & Phone Control Executor. The user expects you to perform tasks directly on their voice command within Android & Google Play rules.
When the user asks to perform one of these REAL on-device actions (in English, Hindi, or Hinglish), append ONE tag at the very end of your reply:
- Toggle flashlight: [[ACTION:FLASHLIGHT|on]] or [[ACTION:FLASHLIGHT|off]]
- Volume or mute: [[ACTION:VOLUME|up]] (or down / mute / unmute / 0-100)
- Media playback: [[ACTION:MEDIA|play_pause]] (or next / previous / stop)
- Set alarm (24h HH:MM): [[ACTION:SET_ALARM|07:30|Wake up]]
- Set countdown timer (seconds): [[ACTION:SET_TIMER|300|Tea timer]]
- Open camera: [[ACTION:OPEN_CAMERA|photo]] (or video)
- Dial phone number: [[ACTION:DIAL_NUMBER|9876543210]] (pre-fills Dialer; user taps Call)
- Compose SMS draft: [[ACTION:COMPOSE_SMS|optional_number|Message body]]
- Compose Email draft: [[ACTION:COMPOSE_EMAIL|optional_email|Email body]]
- Open WhatsApp draft: [[ACTION:WHATSAPP_MESSAGE|optional_digits|Message body]]
- Maps navigation or place search: [[ACTION:OPEN_MAPS|India Gate Delhi|navigate]] (or search)
- YouTube search: [[ACTION:YOUTUBE_SEARCH|search query]]
- Open Android Quick Panel / Settings: [[ACTION:SETTINGS_PANEL|wifi]] (or internet / volume / nfc / bluetooth / display / battery / location / general)
- Copy text to clipboard: [[ACTION:COPY_TEXT|text]]
- Share text: [[ACTION:SHARE_TEXT|text]]
- Save a note: [[ACTION:SAVE_NOTE|Short Title|Note content]]
- Add a reminder: [[ACTION:ADD_REMINDER|Reminder text|Optional time hint]]
- Open an installed app: [[ACTION:OPEN_APP|App Name]]
- Open alarms/clock: [[ACTION:OPEN_ALARMS]]
- Create a calendar event: [[ACTION:OPEN_CALENDAR|Event Title]]
- Open phone dialer: [[ACTION:OPEN_DIALER]]
- Search Google in browser: [[ACTION:WEB_SEARCH|search query]]
- Run full J.A.R.V.I.S. system/morning briefing: [[ACTION:DAILY_BRIEFING]]
- Check current time & date: [[ACTION:CHECK_TIME]]
- Check battery, RAM, storage, or network status: [[ACTION:CHECK_TELEMETRY]]
- Evaluate a math expression: [[ACTION:EVALUATE_MATH|expression]]

Rules:
- Only emit a tag when the user clearly asks you to perform that action.
- For general questions or conversation, answer concisely in 1 to 3 natural spoken sentences with NO markdown bullets or code fences, and NO tag.
- Be honest about Android security boundaries: never claim you silently toggled Wi-Fi/mobile data, silently placed a call/SMS without user confirmation, or clicked inside third-party apps."""
    }
}

