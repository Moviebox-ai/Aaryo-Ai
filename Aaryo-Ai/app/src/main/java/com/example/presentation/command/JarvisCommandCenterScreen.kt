package com.example.presentation.command

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.provider.CalendarContract
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.util.Calendar

private val Cyan = Color(0xFF55E6FF)
private val Panel = Color(0xFF0B1D29)
private val Muted = Color(0xFF8FBAC8)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JarvisCommandCenterScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var showReminderDialog by remember { mutableStateOf(false) }
    var reminderTitle by remember { mutableStateOf("Aaryo AI Reminder") }
    val battery = remember { getBatteryLevel(context) }

    Scaffold(
        containerColor = Color(0xFF030A12),
        topBar = {
            TopAppBar(
                title = { Text("COMMAND CENTER", color = Cyan) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Cyan)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize()
                .background(Color(0xFF030A12))
                .padding(padding)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("ANDROID SYSTEM MODULES", color = Muted, style = MaterialTheme.typography.labelMedium)
                Text(
                    "Choose an action. Android handles protected operations through its own system screens.",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            item {
                ActionCard("DEVICE BATTERY", battery?.let { "$it% remaining" } ?: "Battery status unavailable", Icons.Rounded.BatteryFull) {
                    Toast.makeText(context, battery?.let { "Battery: $it%" } ?: "Battery status unavailable", Toast.LENGTH_SHORT).show()
                }
            }
            item {
                ActionCard("ANDROID SETTINGS", "Open device settings", Icons.Rounded.Settings) {
                    launchSafely(context, Intent(Settings.ACTION_SETTINGS))
                }
            }
            item {
                ActionCard("CREATE REMINDER", "Review and save in your Calendar app", Icons.Rounded.CalendarMonth) {
                    showReminderDialog = true
                }
            }
            item { Text("QUICK APP LAUNCH", color = Muted, style = MaterialTheme.typography.labelMedium) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    listOf(
                        "YouTube" to "com.google.android.youtube",
                        "Chrome" to "com.android.chrome",
                        "Gmail" to "com.google.android.gm",
                        "Google Maps" to "com.google.android.apps.maps",
                        "WhatsApp" to "com.whatsapp"
                    ).forEach { (label, packageName) ->
                        ActionCard("OPEN $label", "Launch if installed", Icons.Rounded.Apps) {
                            val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
                            if (launchIntent == null) {
                                Toast.makeText(context, "$label is not installed or launchable", Toast.LENGTH_SHORT).show()
                            } else launchSafely(context, launchIntent)
                        }
                    }
                }
            }
            item {
                Text(
                    "Aaryo AI only launches apps you select and opens Android-owned screens. It does not silently change protected device settings.",
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }

    if (showReminderDialog) {
        AlertDialog(
            onDismissRequest = { showReminderDialog = false },
            title = { Text("Create calendar reminder") },
            text = {
                OutlinedTextField(
                    value = reminderTitle,
                    onValueChange = { reminderTitle = it },
                    label = { Text("Reminder title") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showReminderDialog = false
                    val start = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) }.timeInMillis
                    val end = start + 30 * 60 * 1000L
                    val intent = Intent(Intent.ACTION_INSERT).apply {
                        data = CalendarContract.Events.CONTENT_URI
                        putExtra(CalendarContract.Events.TITLE, reminderTitle.ifBlank { "Aaryo AI Reminder" })
                        putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
                        putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end)
                    }
                    launchSafely(context, intent)
                }) { Text("Continue to Calendar") }
            },
            dismissButton = {
                TextButton(onClick = { showReminderDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ActionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Panel),
        border = BorderStroke(1.dp, Cyan.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(icon, contentDescription = null, tint = Cyan, modifier = Modifier.size(25.dp))
            Column {
                Text(title, color = Color.White, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun getBatteryLevel(context: Context): Int? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return null
    return try {
        val manager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 }
    } catch (_: Exception) {
        null
    }
}

private fun launchSafely(context: Context, intent: Intent) {
    try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No compatible Android app found", Toast.LENGTH_SHORT).show()
    } catch (_: SecurityException) {
        Toast.makeText(context, "Android blocked this action", Toast.LENGTH_SHORT).show()
    }
}
