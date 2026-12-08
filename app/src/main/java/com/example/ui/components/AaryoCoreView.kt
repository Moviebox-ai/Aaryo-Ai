package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.HudAmberAccent
import com.example.ui.theme.HudCyanPrimary
import com.example.ui.theme.HudElectricBlue
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGemChatExtendedColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class AiCoreState {
    IDLE,
    LISTENING,
    PROCESSING,
    SPEAKING,
    ERROR,
    OFFLINE
}

/**
 * Original futuristic holographic circular AI Core reactor built with Jetpack Compose Canvas.
 * Supports smooth state color transitions, dual counter-rotating HUD arcs, pulsing plasma glow,
 * expanding energy waves, and live audio-reactive radial waveform bars.
 */
@Composable
fun AaryoCoreView(
    state: AiCoreState,
    audioLevel: Float = 0f,
    size: Dp = 232.dp,
    centerLabel: String = "AARYO",
    contentDesc: String = "Aaryo AI Core",
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val extended = LocalGemChatExtendedColors.current
    val clampedAudio by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 90),
        label = "audio_level"
    )

    val primaryColor by animateColorAsState(
        targetValue = when (state) {
            AiCoreState.IDLE -> extended.hudGlowCyan
            AiCoreState.LISTENING -> HudElectricBlue
            AiCoreState.PROCESSING -> HudCyanPrimary
            AiCoreState.SPEAKING -> extended.statusConnected
            AiCoreState.ERROR -> MaterialTheme.colorScheme.error
            AiCoreState.OFFLINE -> HudAmberAccent.copy(alpha = 0.6f)
        },
        animationSpec = tween(320),
        label = "core_primary_color"
    )

    val secondaryColor by animateColorAsState(
        targetValue = when (state) {
            AiCoreState.PROCESSING -> HudAmberAccent
            AiCoreState.ERROR -> HudAmberAccent
            AiCoreState.OFFLINE -> MaterialTheme.colorScheme.outline
            else -> extended.hudElectricBlue
        },
        animationSpec = tween(320),
        label = "core_secondary_color"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "aaryo_core_motion")

    val outerRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    AiCoreState.PROCESSING -> 3600
                    AiCoreState.LISTENING -> 6200
                    AiCoreState.SPEAKING -> 5400
                    AiCoreState.OFFLINE -> 28000
                    else -> 14000
                },
                easing = LinearEasing
            )
        ),
        label = "outer_rotation"
    )

    val innerRotation by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    AiCoreState.PROCESSING -> 2400
                    AiCoreState.LISTENING -> 4800
                    AiCoreState.SPEAKING -> 4200
                    AiCoreState.OFFLINE -> 24000
                    else -> 10000
                },
                easing = LinearEasing
            )
        ),
        label = "inner_rotation"
    )

    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    AiCoreState.LISTENING -> 900
                    AiCoreState.PROCESSING -> 750
                    AiCoreState.SPEAKING -> 650
                    AiCoreState.ERROR -> 600
                    else -> 2100
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "core_pulse"
    )

    val waveProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (state == AiCoreState.LISTENING || state == AiCoreState.SPEAKING) 1400 else 2800,
                easing = LinearEasing
            )
        ),
        label = "wave_progress"
    )

    val interactionSource = remember { MutableInteractionSource() }
    val clickableModifier = if (onClick != null) {
        Modifier
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = primaryColor),
                role = Role.Button,
                onClick = onClick
            )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(size)
            .then(clickableModifier)
            .semantics { contentDescription = contentDesc }
            .testTag("aaryo_ai_core"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val maxR = this.size.minDimension / 2f

            // 1. Ambient plasma radial aura
            val auraScale = 0.86f + pulse * 0.10f + clampedAudio * 0.08f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.28f + pulse * 0.14f),
                        secondaryColor.copy(alpha = 0.09f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxR * auraScale
                ),
                radius = maxR * auraScale,
                center = center
            )

            // 2. Expanding dual sonar energy waves (active in LISTENING / PROCESSING / SPEAKING)
            if (state == AiCoreState.LISTENING || state == AiCoreState.PROCESSING || state == AiCoreState.SPEAKING) {
                val waveR = maxR * (0.44f + waveProgress * 0.54f)
                val waveAlpha = (1f - waveProgress).coerceIn(0f, 1f) * 0.55f
                drawCircle(
                    color = primaryColor.copy(alpha = waveAlpha),
                    radius = waveR,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
                val secondProgress = (waveProgress + 0.5f) % 1f
                val waveR2 = maxR * (0.44f + secondProgress * 0.54f)
                val waveAlpha2 = (1f - secondProgress).coerceIn(0f, 1f) * 0.35f
                drawCircle(
                    color = secondaryColor.copy(alpha = waveAlpha2),
                    radius = waveR2,
                    center = center,
                    style = Stroke(width = 1.4.dp.toPx())
                )
            }

            // 2b. J.A.R.V.I.S. outer corner targeting reticles
            val bracketR = maxR * 0.96f
            val bracketTopLeft = Offset(center.x - bracketR, center.y - bracketR)
            val bracketSize = Size(bracketR * 2f, bracketR * 2f)
            val bracketStroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
            for (cornerAngle in listOf(-55f, 35f, 125f, 215f)) {
                drawArc(
                    color = secondaryColor.copy(alpha = 0.45f),
                    startAngle = cornerAngle,
                    sweepAngle = 20f,
                    useCenter = false,
                    topLeft = bracketTopLeft,
                    size = bracketSize,
                    style = bracketStroke
                )
            }

            // 3. Outer HUD calibration ticks (36 precision ticks)
            val tickOuterR = maxR * 0.90f
            val tickInnerR = maxR * 0.84f
            for (i in 0 until 36) {
                val angleRad = (i * 10.0) * PI / 180.0
                val isMajor = i % 3 == 0
                val rStart = if (isMajor) tickInnerR - 3.dp.toPx() else tickInnerR
                val start = Offset(
                    center.x + (rStart * cos(angleRad)).toFloat(),
                    center.y + (rStart * sin(angleRad)).toFloat()
                )
                val end = Offset(
                    center.x + (tickOuterR * cos(angleRad)).toFloat(),
                    center.y + (tickOuterR * sin(angleRad)).toFloat()
                )
                drawLine(
                    color = if (isMajor) primaryColor.copy(alpha = 0.65f) else primaryColor.copy(alpha = 0.25f),
                    start = start,
                    end = end,
                    strokeWidth = if (isMajor) 1.8.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // 4. Outer rotating segmented holographic arc ring
            val ring1R = maxR * 0.78f
            rotate(degrees = outerRotation, pivot = center) {
                val arcSize = Size(ring1R * 2f, ring1R * 2f)
                val topLeft = Offset(center.x - ring1R, center.y - ring1R)
                val stroke = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                drawArc(primaryColor, startAngle = 0f, sweepAngle = 72f, useCenter = false, topLeft = topLeft, size = arcSize, style = stroke)
                drawArc(secondaryColor.copy(alpha = 0.7f), startAngle = 100f, sweepAngle = 55f, useCenter = false, topLeft = topLeft, size = arcSize, style = stroke)
                drawArc(primaryColor, startAngle = 185f, sweepAngle = 80f, useCenter = false, topLeft = topLeft, size = arcSize, style = stroke)
                drawArc(secondaryColor.copy(alpha = 0.6f), startAngle = 290f, sweepAngle = 45f, useCenter = false, topLeft = topLeft, size = arcSize, style = stroke)
            }

            // 5. Counter-rotating inner precision arc ring
            val ring2R = maxR * 0.63f
            rotate(degrees = innerRotation, pivot = center) {
                val arcSize = Size(ring2R * 2f, ring2R * 2f)
                val topLeft = Offset(center.x - ring2R, center.y - ring2R)
                val stroke = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                drawArc(secondaryColor, startAngle = 20f, sweepAngle = 110f, useCenter = false, topLeft = topLeft, size = arcSize, style = stroke)
                drawArc(primaryColor.copy(alpha = 0.85f), startAngle = 165f, sweepAngle = 95f, useCenter = false, topLeft = topLeft, size = arcSize, style = stroke)
                drawArc(HudAmberAccent.copy(alpha = 0.8f), startAngle = 295f, sweepAngle = 36f, useCenter = false, topLeft = topLeft, size = arcSize, style = stroke)
            }

            // 6. Audio-reactive / speaking harmonic radial waveform bars
            val waveBarCount = 32
            val waveBaseR = maxR * 0.48f
            val dynamicAmp = when (state) {
                AiCoreState.LISTENING -> 0.10f + clampedAudio * 0.24f
                AiCoreState.SPEAKING -> 0.08f + pulse * 0.16f
                AiCoreState.PROCESSING -> 0.06f + pulse * 0.08f
                else -> 0.03f
            }
            for (i in 0 until waveBarCount) {
                val angleRad = (i * (360.0 / waveBarCount)) * PI / 180.0
                val harmonic = (sin(angleRad * 4.0 + waveProgress * 2.0 * PI) * 0.5 + 0.5).toFloat()
                val barLen = maxR * dynamicAmp * (0.4f + harmonic * 0.9f)
                val start = Offset(
                    center.x + (waveBaseR * cos(angleRad)).toFloat(),
                    center.y + (waveBaseR * sin(angleRad)).toFloat()
                )
                val end = Offset(
                    center.x + ((waveBaseR + barLen) * cos(angleRad)).toFloat(),
                    center.y + ((waveBaseR + barLen) * sin(angleRad)).toFloat()
                )
                drawLine(
                    color = primaryColor.copy(alpha = 0.45f + harmonic * 0.5f),
                    start = start,
                    end = end,
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // 7. Inner luminous core orb
            val coreR = maxR * (0.37f + pulse * 0.03f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.45f),
                        primaryColor.copy(alpha = 0.16f),
                        Color(0xE6030A12)
                    ),
                    center = center,
                    radius = coreR
                ),
                radius = coreR,
                center = center
            )
            drawCircle(
                color = primaryColor.copy(alpha = 0.85f),
                radius = coreR,
                center = center,
                style = Stroke(width = 1.6.dp.toPx())
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    letterSpacing = 2.4.sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = state.name,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    letterSpacing = 1.4.sp
                ),
                color = primaryColor
            )
        }
    }
}
