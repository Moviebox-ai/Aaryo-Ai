# Aaryo AI — Stage 3 Smart Command Center

Implemented in this stage:
- Command Center screen linked from the JARVIS home dashboard.
- Battery percentage readout through Android BatteryManager (no special permission).
- Open Android Settings through the system Settings intent.
- Launch YouTube, Chrome, Gmail, Google Maps and WhatsApp if installed and launchable.
- Create a calendar event/reminder by opening the Calendar event editor with a suggested title and time; user reviews and saves it.

Safety and limitations:
- No QUERY_ALL_PACKAGES permission, Accessibility Service, Device Admin, or background device control.
- No always-on Hello Aaryo wake-word engine. Stage 2 remains tap-to-talk.
- App actions are explicit UI actions and are not executed from untrusted Gemini-generated text.
- Calendar event is not silently saved; Android's Calendar editor asks the user to review/save.

Build status:
- Source changes included; APK/Gradle build has not been verified in this environment.
