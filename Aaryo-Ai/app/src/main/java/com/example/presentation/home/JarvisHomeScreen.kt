package com.example.presentation.home

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ReactorCyan = Color(0xFF55E6FF)
private val ReactorBlue = Color(0xFF00AEEF)
private val Panel = Color(0xFF0B1D29)
private val Muted = Color(0xFF8FBAC8)

@Composable
fun JarvisHomeScreen(
    onOpenChat: () -> Unit,
    onOpenApiKey: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCommandCenter: () -> Unit,
    onOpenVoiceAssistant: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "reactor")
    val rotation by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(12000, easing = LinearEasing)),
        label = "rotation"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.88f, targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(1800), repeatMode = RepeatMode.Reverse),
        label = "pulse"
    )

    Box(
        modifier = Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF020811), Color(0xFF061521), Color(0xFF030A12)))
        )
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("AARYO AI", color = ReactorCyan, fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                    Text("PERSONAL INTELLIGENCE SYSTEM", color = Muted, fontSize = 9.sp, letterSpacing = 1.5.sp)
                }
                Surface(color = Color(0xFF082D2D), shape = RoundedCornerShape(50)) {
                    Row(Modifier.padding(horizontal = 11.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFF55F0C2)))
                        Spacer(Modifier.width(7.dp))
                        Text("SYSTEM ONLINE", color = Color(0xFF9CF5D7), fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(Modifier.height(34.dp))
            Text("GOOD DAY.", color = Color(0xFFE7FAFF), fontSize = 25.sp, fontWeight = FontWeight.Light, letterSpacing = 4.sp)
            Text("ALL SYSTEMS READY", color = ReactorCyan, fontSize = 10.sp, letterSpacing = 3.sp)

            Spacer(Modifier.height(22.dp))
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(270.dp)) {
                Canvas(Modifier.fillMaxSize()) {
                    val c = center
                    val radius = size.minDimension * 0.39f
                    drawCircle(ReactorCyan.copy(alpha = 0.07f), radius = radius * 1.34f)
                    drawCircle(ReactorCyan.copy(alpha = 0.16f), radius = radius * pulse, style = Stroke(width = 1.2.dp.toPx()))
                    drawCircle(ReactorBlue.copy(alpha = 0.75f), radius = radius, style = Stroke(width = 2.dp.toPx()))
                    drawCircle(ReactorCyan.copy(alpha = 0.45f), radius = radius * 0.82f, style = Stroke(width = 1.dp.toPx()))
                    for (i in 0 until 48) {
                        val angle = Math.toRadians((i * 7.5 + rotation).toDouble())
                        val inner = radius * if (i % 4 == 0) 0.88f else 0.93f
                        val outer = radius * if (i % 4 == 0) 1.02f else 0.98f
                        val start = Offset(c.x + kotlin.math.cos(angle).toFloat() * inner, c.y + kotlin.math.sin(angle).toFloat() * inner)
                        val end = Offset(c.x + kotlin.math.cos(angle).toFloat() * outer, c.y + kotlin.math.sin(angle).toFloat() * outer)
                        drawLine(ReactorCyan.copy(alpha = if (i % 4 == 0) 0.95f else 0.38f), start, end, strokeWidth = if (i % 4 == 0) 2.dp.toPx() else 1.dp.toPx(), cap = StrokeCap.Round)
                    }
                    drawCircle(Brush.radialGradient(listOf(Color(0xFF5BEAFF).copy(alpha = 0.30f), Color(0xFF087EA4).copy(alpha = 0.14f), Color.Transparent), center = c, radius = radius * 0.78f), radius = radius * 0.78f)
                    drawCircle(ReactorCyan.copy(alpha = 0.75f), radius = radius * 0.53f, style = Stroke(width = 1.5.dp.toPx()))
                    drawCircle(ReactorCyan.copy(alpha = 0.20f), radius = radius * 0.38f)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = ReactorCyan, modifier = Modifier.size(32.dp))
                    Spacer(Modifier.height(7.dp))
                    Text("AARYO", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Light, letterSpacing = 5.sp)
                    Text("AI CORE", color = ReactorCyan, fontSize = 10.sp, letterSpacing = 3.sp)
                }
            }

            Text("AWAITING YOUR COMMAND", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
            Spacer(Modifier.height(25.dp))

            Card(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenChat),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Panel),
                border = androidx.compose.foundation.BorderStroke(1.dp, ReactorCyan.copy(alpha = 0.35f))
            ) {
                Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(13.dp), color = ReactorCyan.copy(alpha = 0.12f)) {
                        Icon(Icons.Rounded.Chat, contentDescription = null, tint = ReactorCyan, modifier = Modifier.padding(12.dp).size(24.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("OPEN AI CONVERSATION", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("Talk with your Gemini-powered assistant", color = Muted, fontSize = 11.sp)
                    }
                    Icon(Icons.Rounded.Waves, contentDescription = null, tint = ReactorCyan)
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HomeAction("API KEY", "Connect Gemini", Icons.Rounded.Key, Modifier.weight(1f), onOpenApiKey)
                HomeAction("SETTINGS", "Customize system", Icons.Rounded.Settings, Modifier.weight(1f), onOpenSettings)
            }
            HomeAction(
                "COMMAND CENTER",
                "Device tools and quick actions",
                Icons.Rounded.Waves,
                Modifier.fillMaxWidth(),
                onOpenCommandCenter
            )
            Spacer(Modifier.height(10.dp))
            HomeAction(
                "VOICE ASSISTANT",
                "Tap-to-talk commands with spoken replies",
                Icons.Rounded.AutoAwesome,
                Modifier.fillMaxWidth(),
                onOpenVoiceAssistant
            )
            Spacer(Modifier.weight(1f))
            Text("AARYO AI  •  GEMINI INTELLIGENCE CORE", color = Color(0xFF537887), fontSize = 9.sp, letterSpacing = 1.2.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun HomeAction(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Panel),
        border = androidx.compose.foundation.BorderStroke(1.dp, ReactorCyan.copy(alpha = 0.18f))
    ) {
        Column(Modifier.fillMaxWidth().padding(15.dp)) {
            Icon(icon, contentDescription = null, tint = ReactorCyan, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(12.dp))
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.sp)
            Text(subtitle, color = Muted, fontSize = 10.sp)
        }
    }
}
