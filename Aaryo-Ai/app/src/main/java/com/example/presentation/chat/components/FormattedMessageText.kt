package com.example.presentation.chat.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.JetBrainsMonoFontFamily

private sealed interface MessageSegment {
    data class TextParagraph(val text: String) : MessageSegment
    data class CodeBlock(val language: String?, val code: String) : MessageSegment
}

/**
 * Lightweight, extensible formatter for Gemini responses supporting bold, italic,
 * inline code, bullet lists, and fenced code blocks with copy actions.
 */
@Composable
fun FormattedMessageText(
    text: String,
    textColor: Color,
    onCopyCode: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val segments = remember(text) { parseMessageSegments(text) }
    val codeBackground = MaterialTheme.colorScheme.surfaceContainerHigh
    val inlineCodeColor = MaterialTheme.colorScheme.primary

    SelectionContainer(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            segments.forEach { segment ->
                when (segment) {
                    is MessageSegment.TextParagraph -> {
                        val styled = remember(segment.text, inlineCodeColor, codeBackground) {
                            buildFormattedInlineString(
                                raw = segment.text,
                                inlineCodeColor = inlineCodeColor,
                                inlineCodeBg = codeBackground
                            )
                        }
                        Text(
                            text = styled,
                            style = MaterialTheme.typography.bodyLarge,
                            color = textColor
                        )
                    }
                    is MessageSegment.CodeBlock -> {
                        CodeBlockCard(
                            language = segment.language,
                            code = segment.code,
                            onCopy = { onCopyCode(segment.code) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeBlockCard(
    language: String?,
    code: String,
    onCopy: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(12.dp)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = language?.takeIf { it.isNotBlank() }?.uppercase() ?: "CODE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = JetBrainsMonoFontFamily
            )
            IconButton(
                onClick = onCopy,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = stringResource(R.string.action_copy),
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            text = code,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 13.sp,
                lineHeight = 19.sp
            ),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(12.dp)
        )
    }
}

private fun parseMessageSegments(raw: String): List<MessageSegment> {
    val result = mutableListOf<MessageSegment>()
    val regex = Regex("```([a-zA-Z0-9_+-]*)\\n?([\\s\\S]*?)```")
    var lastIndex = 0

    for (match in regex.findAll(raw)) {
        val before = raw.substring(lastIndex, match.range.first).trim()
        if (before.isNotEmpty()) {
            result.add(MessageSegment.TextParagraph(before))
        }
        val lang = match.groupValues[1].trim().ifEmpty { null }
        val code = match.groupValues[2].trimEnd()
        result.add(MessageSegment.CodeBlock(lang, code))
        lastIndex = match.range.last + 1
    }

    val remaining = raw.substring(lastIndex).trim()
    if (remaining.isNotEmpty()) {
        result.add(MessageSegment.TextParagraph(remaining))
    }

    return if (result.isEmpty()) listOf(MessageSegment.TextParagraph(raw)) else result
}

private fun buildFormattedInlineString(
    raw: String,
    inlineCodeColor: Color,
    inlineCodeBg: Color
): AnnotatedString {
    val normalized = raw
        .lines()
        .joinToString("\n") { line ->
            val trimmedStart = line.trimStart()
            when {
                trimmedStart.startsWith("### ") -> trimmedStart.removePrefix("### ")
                trimmedStart.startsWith("## ") -> trimmedStart.removePrefix("## ")
                trimmedStart.startsWith("# ") -> trimmedStart.removePrefix("# ")
                trimmedStart.startsWith("- ") -> "• ${trimmedStart.removePrefix("- ")}"
                trimmedStart.startsWith("* ") -> "• ${trimmedStart.removePrefix("* ")}"
                else -> line
            }
        }

    return buildAnnotatedString {
        var i = 0
        val n = normalized.length
        while (i < n) {
            when {
                normalized.startsWith("**", i) -> {
                    val end = normalized.indexOf("**", i + 2)
                    if (end != -1) {
                        val inner = normalized.substring(i + 2, end)
                        pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                        append(inner)
                        pop()
                        i = end + 2
                    } else {
                        append("**")
                        i += 2
                    }
                }
                normalized[i] == '`' -> {
                    val end = normalized.indexOf('`', i + 1)
                    if (end != -1 && end > i + 1) {
                        val inner = normalized.substring(i + 1, end)
                        pushStyle(
                            SpanStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                color = inlineCodeColor,
                                background = inlineCodeBg,
                                fontSize = 13.5.sp
                            )
                        )
                        append(" $inner ")
                        pop()
                        i = end + 1
                    } else {
                        append('`')
                        i++
                    }
                }
                normalized[i] == '*' && (i + 1 < n && normalized[i + 1] != ' ' && normalized[i + 1] != '*') -> {
                    val end = normalized.indexOf('*', i + 1)
                    if (end != -1 && end > i + 1 && !normalized.substring(i + 1, end).contains('\n')) {
                        val inner = normalized.substring(i + 1, end)
                        pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                        append(inner)
                        pop()
                        i = end + 1
                    } else {
                        append('*')
                        i++
                    }
                }
                else -> {
                    append(normalized[i])
                    i++
                }
            }
        }
    }
}
