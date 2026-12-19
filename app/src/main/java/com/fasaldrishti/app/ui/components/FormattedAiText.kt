package com.fasaldrishti.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fasaldrishti.app.ui.theme.EmeraldPrimary
import com.fasaldrishti.app.ui.theme.glassCardColors

/**
 * Clean Compose renderer for AI markdown responses.
 * Converts **bold**, *italic*, headings, and bullets cleanly so zero raw `*` ever leak into the UI.
 */
@Composable
fun FormattedAiText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodySmall.copy(
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    textColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
    accentColor: Color = EmeraldPrimary
) {
    val lines = remember(text) {
        text.replace("\r\n", "\n")
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotBlank() }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        lines.forEach { rawLine ->
            when {
                rawLine.startsWith("###") || rawLine.startsWith("##") || rawLine.startsWith("# ") -> {
                    val heading = rawLine
                        .trimStart('#', ' ')
                        .replace("**", "")
                        .replace("__", "")
                        .replace("*", "")
                        .replace("`", "")
                        .trim()
                    if (heading.isNotBlank()) {
                        Text(
                            text = heading,
                            style = style.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = accentColor
                            ),
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
                rawLine.startsWith("- ") || rawLine.startsWith("* ") || rawLine.startsWith("• ") || rawLine.startsWith("+ ") -> {
                    val body = rawLine.substring(2).trim()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "•",
                            style = style.copy(fontWeight = FontWeight.Bold, color = accentColor)
                        )
                        Text(
                            text = parseAiInlineMarkdown(body),
                            style = style.copy(color = textColor),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                else -> {
                    Text(
                        text = parseAiInlineMarkdown(rawLine),
                        style = style.copy(color = textColor)
                    )
                }
            }
        }
    }
}

/**
 * Shared bulletproof inline markdown parser for all AI responses (Chat, Result, Tools).
 * Safely handles:
 * - ***bold italic***
 * - **bold** and sloppy spacing like **bold ** or ** bold**
 * - __bold__
 * - *italic*
 * - `inline code` (stripped cleanly)
 * - Unmatched stray **, *, or __ so raw asterisks never leak into the UI.
 */
fun parseAiInlineMarkdown(input: String): AnnotatedString {
    // Normalize sloppy spaces right inside bold markers (e.g. "**bold **" -> "**bold**")
    // and collapse triple+ asterisks properly.
    val normalized = input
        .replace(Regex("\\*\\*\\s+([^*\n]+?)\\s*\\*\\*")) { "**${it.groupValues[1].trim()}**" }
        .replace(Regex("\\*\\*([^*\n]+?)\\s+\\*\\*")) { "**${it.groupValues[1].trim()}**" }
        .replace("`", "")

    return buildAnnotatedString {
        var i = 0
        while (i < normalized.length) {
            when {
                // ***bold italic***
                i + 2 < normalized.length && normalized[i] == '*' && normalized[i + 1] == '*' && normalized[i + 2] == '*' -> {
                    val end = normalized.indexOf("***", startIndex = i + 3)
                    if (end != -1 && end > i + 3) {
                        val content = normalized.substring(i + 3, end).trim().replace("*", "")
                        if (content.isNotEmpty()) {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)) {
                                append(content)
                            }
                        }
                        i = end + 3
                    } else {
                        i += 3 // skip stray ***
                    }
                }
                // **bold**
                i + 1 < normalized.length && normalized[i] == '*' && normalized[i + 1] == '*' -> {
                    val end = normalized.indexOf("**", startIndex = i + 2)
                    if (end != -1) {
                        val rawContent = normalized.substring(i + 2, end).replace("*", "")
                        val trimmedContent = rawContent.trim()
                        if (trimmedContent.isNotEmpty()) {
                            // Preserve a single outer space if AI accidentally put it inside **
                            if (rawContent.startsWith(" ") && length > 0 && !toAnnotatedString().text.endsWith(" ")) {
                                append(" ")
                            }
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                append(trimmedContent)
                            }
                            if (rawContent.endsWith(" ") && end + 2 < normalized.length && normalized[end + 2] != ' ') {
                                append(" ")
                            }
                        }
                        i = end + 2
                    } else {
                        i += 2 // skip stray unmatched **
                    }
                }
                // __bold__
                i + 1 < normalized.length && normalized[i] == '_' && normalized[i + 1] == '_' -> {
                    val end = normalized.indexOf("__", startIndex = i + 2)
                    if (end != -1) {
                        val trimmedContent = normalized.substring(i + 2, end).replace("_", "").trim()
                        if (trimmedContent.isNotEmpty()) {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                append(trimmedContent)
                            }
                        }
                        i = end + 2
                    } else {
                        i += 2 // skip stray unmatched __
                    }
                }
                // *italic*
                normalized[i] == '*' -> {
                    val end = normalized.indexOf('*', startIndex = i + 1)
                    if (end != -1 && end > i + 1) {
                        val content = normalized.substring(i + 1, end).trim()
                        if (content.isNotEmpty()) {
                            withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                                append(content)
                            }
                        }
                        i = end + 1
                    } else {
                        i += 1 // skip stray *
                    }
                }
                else -> {
                    append(normalized[i])
                    i += 1
                }
            }
        }
    }
}

/**
 * Collapsible dropdown card for AI-generated reports so screens stay compact and clean.
 */
@Composable
fun CollapsibleAiResponseCard(
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false,
    accentColor: Color = EmeraldPrimary
) {
    var expanded by remember(text) { mutableStateOf(initiallyExpanded) }
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "aiCardChevron"
    )
    val previewLine = remember(text) {
        text.replace("**", "")
            .replace("*", "")
            .replace("#", "")
            .lineSequence()
            .map { it.trim().trimStart('•', '-', ' ') }
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = glassCardColors(),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = accentColor
                        )
                    )
                    if (!expanded && previewLine.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = previewLine,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                fontSize = 11.5.sp
                            ),
                            maxLines = 1
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = accentColor,
                    modifier = Modifier.rotate(rotation)
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 13.dp)
                ) {
                    HorizontalDivider(
                        color = accentColor.copy(alpha = 0.16f),
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                    FormattedAiText(
                        text = text,
                        accentColor = accentColor
                    )
                }
            }
        }
    }
}
