package com.example.voice

import android.provider.Settings
import com.example.ai.AaryoPersonality
import com.example.data.local.LocalNotesStore
import com.example.data.local.LocalRemindersStore
import com.example.database.UsageStatsRepository
import com.example.device.DeviceController
import com.example.device.ExpressionEvaluator
import java.util.Locale

data class VoiceTaskExecutionResult(
    val handledLocally: Boolean,
    val actionTitle: String? = null,
    val actionDetail: String? = null,
    val succeeded: Boolean = true,
    val spokenReply: String
)

/**
 * Executes real device, workspace, and calculation tasks directly from user voice commands.
 * Supports fast offline command matching (English + Hindi/Hinglish) as well as structured
 * `[[ACTION:...]]` directives returned by Gemini for natural-language requests.
 */
class VoiceTaskExecutor(
    private val deviceController: DeviceController,
    private val notesStore: LocalNotesStore,
    private val remindersStore: LocalRemindersStore,
    private val usageStatsRepository: UsageStatsRepository
) {

    suspend fun tryExecuteDirectCommand(rawTranscript: String): VoiceTaskExecutionResult? {
        val clean = rawTranscript.trim()
        if (clean.isEmpty()) return null
        val lower = clean.lowercase(Locale.ROOT)

        if (AaryoPersonality.isHelloAaryoGreeting(clean)) {
            return VoiceTaskExecutionResult(
                handledLocally = true,
                actionTitle = "Voice Core Online",
                actionDetail = "Greeting acknowledged",
                spokenReply = "Hello. Aaryo AI is online and ready for your command."
            )
        }

        // 1. Read saved notes
        if (matchesAny(
                lower,
                "read notes", "read my notes", "show notes", "show my notes",
                "list notes", "mere notes", "notes dikhao", "notes sunao", "notes batao"
            )
        ) {
            return readNotesResult()
        }

        // 2. Save note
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

        // 3. Read reminders
        if (matchesAny(
                lower,
                "read reminders", "read my reminders", "show reminders", "show my reminders",
                "list reminders", "mere reminders", "reminders dikhao", "reminders batao"
            )
        ) {
            return readRemindersResult()
        }

        // 4. Add reminder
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

        // 5. Device telemetry (battery, storage, RAM, network, device status)
        if (containsAny(
                lower,
                "battery", "charge", "charging", "storage", "space", "ram", "memory status",
                "device status", "phone status", "telemetry", "system status", "network status",
                "wifi status", "battery kitni", "storage kitna", "phone kitna charge"
            )
        ) {
            return telemetryResult()
        }

        // 6. Math evaluation
        extractMathExpression(clean)?.let { expr ->
            return evaluateMathResult(expr)
        }

        // 7. Web search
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

        // 8. System screens (Wi-Fi / Bluetooth / Settings / Alarms / Calendar / Dialer)
        if (containsAny(lower, "wifi settings", "wi-fi settings", "open wifi", "wifi kholo")) {
            return openSettingsResult("Wi-Fi Settings", Settings.ACTION_WIFI_SETTINGS)
        }
        if (containsAny(lower, "bluetooth settings", "open bluetooth", "bluetooth kholo")) {
            return openSettingsResult("Bluetooth Settings", Settings.ACTION_BLUETOOTH_SETTINGS)
        }
        if (matchesAny(
                lower,
                "open settings", "settings", "open system settings", "android settings",
                "settings kholo", "setting kholo"
            )
        ) {
            return openSettingsResult("Android Settings", Settings.ACTION_SETTINGS)
        }
        if (containsAny(
                lower,
                "open alarm", "open alarms", "show alarms", "open clock",
                "alarm kholo", "clock kholo", "set alarm"
            )
        ) {
            return openAlarmsResult()
        }
        if (containsAny(lower, "add calendar event", "calendar event", "open calendar", "calendar kholo")) {
            val eventTitle = extractAfterPrefixes(
                clean,
                listOf("add calendar event ", "create calendar event ", "calendar event ", "open calendar ")
            ).orEmpty().ifBlank { "Aaryo AI Event" }
            return openCalendarResult(eventTitle)
        }
        if (containsAny(lower, "open dialer", "open phone", "dialer kholo", "phone dialer")) {
            return openDialerResult()
        }

        // 9. Launch installed app ("open YouTube", "WhatsApp kholo", "launch Chrome")
        extractAppLaunchTarget(clean)?.let { targetApp ->
            return launchAppResult(targetApp)
        }

        return null
    }

    /**
     * Parses and executes a structured `[[ACTION:TYPE|PARAM1|PARAM2]]` tag if Gemini emitted one.
     * Strips the tag from the visible/spoken reply and returns the verified result.
     */
    suspend fun processGeminiResponse(rawReply: String): VoiceTaskExecutionResult {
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
            "SAVE_NOTE" -> saveNoteResult(if (param2.isNotBlank()) "$param1: $param2" else param1)
            "ADD_REMINDER" -> addReminderResult(if (param2.isNotBlank()) "$param1 $param2" else param1)
            "OPEN_APP" -> launchAppResult(param1)
            "OPEN_SETTINGS" -> when (param1.lowercase(Locale.ROOT)) {
                "wifi" -> openSettingsResult("Wi-Fi Settings", Settings.ACTION_WIFI_SETTINGS)
                "bluetooth" -> openSettingsResult("Bluetooth Settings", Settings.ACTION_BLUETOOTH_SETTINGS)
                else -> openSettingsResult("Android Settings", Settings.ACTION_SETTINGS)
            }
            "OPEN_ALARMS" -> openAlarmsResult()
            "OPEN_CALENDAR" -> openCalendarResult(param1.ifBlank { "Aaryo AI Event" })
            "OPEN_DIALER" -> openDialerResult()
            "WEB_SEARCH" -> webSearchResult(param1)
            "CHECK_TELEMETRY" -> telemetryResult()
            "EVALUATE_MATH" -> evaluateMathResult(param1)
            else -> null
        } ?: return VoiceTaskExecutionResult(
            handledLocally = false,
            spokenReply = cleanText.ifBlank { rawReply }
        )

        val finalReply = when {
            !execution.succeeded -> execution.spokenReply
            type == "CHECK_TELEMETRY" || type == "EVALUATE_MATH" -> execution.spokenReply
            cleanText.isNotBlank() -> "$cleanText (${execution.actionDetail ?: execution.actionTitle})"
            else -> execution.spokenReply
        }

        return execution.copy(spokenReply = finalReply)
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
        val timeHintMatch = Regex("\\b(?:at|around|by)\\s+([0-9]{1,2}(?::[0-9]{2})?\\s*(?:am|pm|a\\.m\\.|p\\.m\\.)?)", RegexOption.IGNORE_CASE)
            .find(clean)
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

    private suspend fun openSettingsResult(label: String, action: String): VoiceTaskExecutionResult {
        val launched = deviceController.openAndroidSettings(action)
        if (launched) usageStatsRepository.recordAgentAction()
        return VoiceTaskExecutionResult(
            handledLocally = true,
            actionTitle = label,
            actionDetail = if (launched) "Opened" else "Unavailable",
            succeeded = launched,
            spokenReply = if (launched) "Opening $label." else "Unable to open $label on this device."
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

        const val VOICE_AGENT_SYSTEM_ADDON = """You are Aaryo's Voice Command Executor. The user expects you to perform tasks directly on their voice command.
When the user asks to perform one of these REAL on-device actions (in English, Hindi, or Hinglish), append ONE tag at the very end of your reply:
- Save a note: [[ACTION:SAVE_NOTE|Short Title|Note content]]
- Add a reminder: [[ACTION:ADD_REMINDER|Reminder text|Optional time hint]]
- Open an installed app: [[ACTION:OPEN_APP|App Name]]
- Open system/wifi/bluetooth settings: [[ACTION:OPEN_SETTINGS|general]] (or wifi / bluetooth)
- Open alarms/clock: [[ACTION:OPEN_ALARMS]]
- Create a calendar event: [[ACTION:OPEN_CALENDAR|Event Title]]
- Open phone dialer: [[ACTION:OPEN_DIALER]]
- Search Google in browser: [[ACTION:WEB_SEARCH|search query]]
- Check battery, RAM, storage, or network status: [[ACTION:CHECK_TELEMETRY]]
- Evaluate a math expression: [[ACTION:EVALUATE_MATH|expression]]

Rules:
- Only emit a tag when the user clearly asks you to perform that action.
- For general questions or conversation, answer concisely in natural spoken language with NO tag.
- Never claim an unsupported hardware action (like toggling flashlight or sending SMS directly) was completed."""
    }
}
