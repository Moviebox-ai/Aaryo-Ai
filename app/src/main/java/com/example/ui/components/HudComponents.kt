package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGemChatExtendedColors

/**
 * Battery-efficient atmospheric backdrop with layered violet/blue plasma glows
 * and hairline technical telemetry grid.
 */
@Composable
fun HudBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val extended = LocalGemChatExtendedColors.current
    val baseBg = MaterialTheme.colorScheme.background
    val glowViolet = extended.hudGlowCyan
    val glowBlue = extended.hudElectricBlue
    val gridColor = extended.hudGridLine

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseBg)
            .drawBehind {
                // Layered violet and electric-blue atmospheric halos
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glowViolet.copy(alpha = if (extended.isDark) 0.18f else 0.10f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.78f, size.height * 0.16f),
                        radius = size.width * 0.78f
                    ),
                    radius = size.width * 0.78f,
                    center = Offset(size.width * 0.78f, size.height * 0.16f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glowBlue.copy(alpha = if (extended.isDark) 0.11f else 0.06f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.08f, size.height * 0.68f),
                        radius = size.width * 0.62f
                    ),
                    radius = size.width * 0.62f,
                    center = Offset(size.width * 0.08f, size.height * 0.68f)
                )

                // Precision HUD micro-grid
                val stepPx = 36.dp.toPx()
                var x = stepPx
                while (x < size.width) {
                    drawLine(
                        color = gridColor,
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 0.8f
                    )
                    x += stepPx
                }
                var y = stepPx
                while (y < size.height) {
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 0.8f
                    )
                    y += stepPx
                }
            },
        content = content
    )
}

@Composable
fun HudGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    accentBorder: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val extended = LocalGemChatExtendedColors.current
    val shape = RoundedCornerShape(cornerRadius)
    val borderBrush = Brush.linearGradient(
        colors = if (accentBorder) {
            listOf(
                extended.hudGlowCyan.copy(alpha = 0.72f),
                extended.hudElectricBlue.copy(alpha = 0.25f),
                extended.hudAmber.copy(alpha = 0.40f)
            )
        } else {
            listOf(
                extended.hudGlassBorder,
                extended.hudElectricBlue.copy(alpha = 0.14f)
            )
        }
    )

    val clickModifier = if (onClick != null) {
        Modifier
            .clip(shape)
            .clickable(onClick = onClick)
    } else {
        Modifier
    }

    Surface(
        shape = shape,
        color = extended.hudGlassSurface,
        border = BorderStroke(1.dp, borderBrush),
        modifier = modifier.then(clickModifier)
    ) {
        Column(content = content)
    }
}

@Composable
fun HudStatusPill(
    label: String,
    dotColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val extended = LocalGemChatExtendedColors.current
    val shape = RoundedCornerShape(999.dp)
    Surface(
        shape = shape,
        color = extended.hudGlassSurface,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.45f)),
        modifier = modifier.then(
            if (onClick != null) Modifier.clip(shape).clickable(onClick = onClick) else Modifier
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    letterSpacing = 0.8.sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun HudSectionHeader(
    index: String,
    title: String,
    modifier: Modifier = Modifier
) {
    val extended = LocalGemChatExtendedColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$index //",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                letterSpacing = 1.sp
            ),
            color = extended.hudAmber
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                letterSpacing = 1.2.sp
            ),
            color = extended.hudGlowCyan
        )
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            extended.hudGlowCyan.copy(alpha = 0.45f),
                            Color.Transparent
                        )
                    )
                )
        )
    }
}
