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
                rawLine.startsWith("### ") || rawLine.startsWith("## ") || rawLine.startsWith("# ") -> {
                    val heading = rawLine.trimStart('#', ' ').replace("**", "").replace("*", "")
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
                rawLine.startsWith("- ") || rawLine.startsWith("* ") || rawLine.startsWith("• ") -> {
                    val body = rawLine.removePrefix("- ").removePrefix("* ").removePrefix("• ").trim()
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
                            text = parseInlineMarkdown(body),
                            style = style.copy(color = textColor),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                else -> {
                    Text(
                        text = parseInlineMarkdown(rawLine),
                        style = style.copy(color = textColor)
                    )
                }
            }
        }
    }
}

private fun parseInlineMarkdown(input: String): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        while (i < input.length) {
            when {
                i + 1 < input.length && input[i] == '*' && input[i + 1] == '*' -> {
                    val end = input.indexOf("**", startIndex = i + 2)
                    if (end != -1) {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                            append(input.substring(i + 2, end).replace("*", ""))
                        }
                        i = end + 2
                    } else {
                        i += 2 // skip stray **
                    }
                }
                input[i] == '*' -> {
                    val end = input.indexOf('*', startIndex = i + 1)
                    if (end != -1 && end > i + 1) {
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                            append(input.substring(i + 1, end))
                        }
                        i = end + 1
                    } else {
                        i += 1 // skip stray *
                    }
                }
                else -> {
                    append(input[i])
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
