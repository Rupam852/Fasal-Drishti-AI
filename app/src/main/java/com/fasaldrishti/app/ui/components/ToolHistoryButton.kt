package com.fasaldrishti.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fasaldrishti.app.FasalDrishtiApp
import com.fasaldrishti.app.data.local.AppLanguage
import com.fasaldrishti.app.data.local.LocalToolHistoryManager
import com.fasaldrishti.app.data.local.ToolReportRecord
import com.fasaldrishti.app.data.local.ToolReportType
import com.fasaldrishti.app.data.remote.SmartAiHelper
import com.fasaldrishti.app.ui.theme.EmeraldPrimary
import kotlinx.coroutines.launch

/**
 * Reusable Top-Bar History Icon Button with a compact count badge for each AI tool screen.
 * Tapping opens an opaque dialog listing ONLY saved reports for that specific tool,
 * and tapping any report opens its full formatted view with Copy | Share | PDF | Delete.
 */
@Composable
fun ToolHistoryTopBarButton(
    toolType: ToolReportType,
    modifier: Modifier = Modifier,
    accentColor: Color = EmeraldPrimary
) {
    val context = LocalContext.current
    val manager = remember(context) { LocalToolHistoryManager(context) }
    val allReports by manager.reports.collectAsState()
    val toolReports = remember(allReports, toolType) {
        allReports.filter { it.toolType == toolType }
    }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var selectedDetail by remember { mutableStateOf<ToolReportRecord?>(null) }
    var pendingDelete by remember { mutableStateOf<ToolReportRecord?>(null) }

    Box(modifier = modifier) {
        Surface(
            onClick = { showHistoryDialog = true },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = "${toolType.chipLabel} History",
                    modifier = Modifier.size(20.dp),
                    tint = if (toolReports.isNotEmpty()) accentColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
        }
        if (toolReports.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 3.dp, y = (-3).dp)
                    .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                    .clip(CircleShape)
                    .background(accentColor)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (toolReports.size > 99) "99+" else toolReports.size.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color.Black,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 9.sp,
                        lineHeight = 10.sp
                    ),
                    maxLines = 1
                )
            }
        }
    }

    if (showHistoryDialog) {
        Dialog(
            onDismissRequest = { showHistoryDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .heightIn(max = 580.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${toolType.chipLabel} History",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                            )
                            Text(
                                text = "${toolReports.size} saved report(s)",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                    fontSize = 11.5.sp
                                )
                            )
                        }
                        IconButton(onClick = { showHistoryDialog = false }) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f),
                        modifier = Modifier.padding(vertical = 8.dp)
                    )

                    if (toolReports.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp, horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "No saved ${toolType.chipLabel.lowercase()} reports yet",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Generate a new report and it will be saved here automatically.",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                    ),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(toolReports, key = { it.id }) { report ->
                                val preview = remember(report.fullContent) {
                                    report.fullContent
                                        .replace("**", "")
                                        .replace("*", "")
                                        .replace("#", "")
                                        .lineSequence()
                                        .map { it.trim().trimStart('•', '-', ' ') }
                                        .firstOrNull { it.isNotBlank() }
                                        .orEmpty()
                                }
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { selectedDetail = report }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = formatSavedTimestamp(report.timestamp),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = accentColor,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 10.sp
                                                )
                                            )
                                            Text(
                                                text = report.title,
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.5.sp
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (preview.isNotBlank()) {
                                                Text(
                                                    text = preview,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                                        fontSize = 11.5.sp
                                                    ),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { pendingDelete = report },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = "Delete report",
                                                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedDetail?.let { detail ->
        ToolReportDetailDialog(
            detail = detail,
            accentColor = accentColor,
            onDismiss = { selectedDetail = null }
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Delete Saved Report?", fontWeight = FontWeight.Bold) },
            text = {
                Text("Remove \"${target.title}\" from your history? If AI Auto-Backup is ON, it will also be removed from your cloud backup.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        manager.deleteReport(target.id)
                        if (selectedDetail?.id == target.id) selectedDetail = null
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

/**
 * Shared opaque Detail Dialog for any saved AI Tool Report (used by both HistoryScreen
 * and per-tool History top-bar button). Supports live 10-language translation with
 * smooth shimmer loading and exports Copy | Share | PDF in the currently selected language.
 */
@Composable
fun ToolReportDetailDialog(
    detail: ToolReportRecord,
    onDismiss: () -> Unit,
    accentColor: Color = EmeraldPrimary
) {
    val context = LocalContext.current
    val app = context.applicationContext as? FasalDrishtiApp
    val scope = rememberCoroutineScope()

    val initialLang = remember(detail.id, detail.language) {
        AppLanguage.entries.firstOrNull {
            it.englishName.equals(detail.language, ignoreCase = true) ||
                it.nativeName.equals(detail.language, ignoreCase = true) ||
                it.code.equals(detail.language, ignoreCase = true)
        } ?: AppLanguage.ENGLISH
    }

    var selectedLang by remember(detail.id) { mutableStateOf(initialLang) }
    var displayTitle by remember(detail.id) { mutableStateOf(detail.title) }
    var displaySubtitle by remember(detail.id) { mutableStateOf(detail.subtitle) }
    var displayContent by remember(detail.id) { mutableStateOf(detail.fullContent) }
    var isTranslating by remember(detail.id) { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 640.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = detail.toolType.displayLabel.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = accentColor,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.7.sp
                            )
                        )
                        if (isTranslating) {
                            Spacer(modifier = Modifier.height(4.dp))
                            ShimmerBox(modifier = Modifier.fillMaxWidth(0.75f).height(18.dp))
                        } else {
                            Text(
                                text = displayTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                maxLines = 2
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isTranslating && detail.subtitle.isNotBlank()) {
                        ShimmerBox(modifier = Modifier.weight(1f).height(12.dp))
                    } else if (displaySubtitle.isNotBlank()) {
                        Text(
                            text = displaySubtitle,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                fontSize = 11.5.sp
                            ),
                            maxLines = 2,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    AiLanguagePickerButton(
                        selectedLanguage = selectedLang,
                        onLanguageSelected = { newLang ->
                            val prevLang = selectedLang
                            selectedLang = newLang
                            if (newLang == initialLang && displayContent != detail.fullContent && !isTranslating) {
                                displayTitle = detail.title
                                displaySubtitle = detail.subtitle
                                displayContent = detail.fullContent
                            } else if (app != null && newLang != prevLang && !isTranslating) {
                                isTranslating = true
                                scope.launch {
                                    val trPrompt = buildString {
                                        appendLine("Translate this entire agricultural report strictly into ${newLang.englishName} only.")
                                        appendLine("Preserve numbers, ₹ amounts, crop doses, and bullet clarity. Do NOT use JSON or markdown code fences.")
                                        appendLine("Return EXACTLY these tagged sections:")
                                        appendLine("[TITLE] ${detail.title}")
                                        if (detail.subtitle.isNotBlank()) {
                                            appendLine("[SUBTITLE] ${detail.subtitle}")
                                        }
                                        appendLine("[CONTENT]")
                                        append(detail.fullContent)
                                    }
                                    val res = SmartAiHelper.ask(
                                        app = app,
                                        contextTitle = "Translate Saved Report",
                                        prompt = trPrompt,
                                        language = newLang.englishName
                                    )
                                    val raw = res.getOrNull().orEmpty()
                                        .replace("```json", "")
                                        .replace("```", "")
                                        .trim()
                                    if (raw.isNotBlank()) {
                                        fun extractTag(tag: String, nextTags: List<String>): String? {
                                            val marker = "[$tag]"
                                            val start = raw.indexOf(marker, ignoreCase = true)
                                            if (start == -1) return null
                                            val contentStart = start + marker.length
                                            val end = nextTags
                                                .map { raw.indexOf("[$it]", contentStart, ignoreCase = true) }
                                                .filter { it != -1 }
                                                .minOrNull() ?: raw.length
                                            return raw.substring(contentStart, end).trim().takeIf { it.isNotBlank() }
                                        }

                                        val newTitle = extractTag("TITLE", listOf("SUBTITLE", "CONTENT"))
                                        val newSub = extractTag("SUBTITLE", listOf("CONTENT"))
                                        val newBody = extractTag("CONTENT", emptyList()) ?: raw

                                        if (newTitle != null) displayTitle = newTitle
                                        if (newSub != null) displaySubtitle = newSub
                                        displayContent = newBody
                                    } else {
                                        selectedLang = prevLang
                                        android.widget.Toast.makeText(
                                            context,
                                            res.exceptionOrNull()?.message ?: "Translation unavailable offline.",
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    isTranslating = false
                                }
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                ) {
                    item {
                        if (isTranslating) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ShimmerBox(modifier = Modifier.fillMaxWidth(0.95f).height(14.dp))
                                ShimmerBox(modifier = Modifier.fillMaxWidth(0.84f).height(14.dp))
                                ShimmerBox(modifier = Modifier.fillMaxWidth(0.90f).height(14.dp))
                                ShimmerBox(modifier = Modifier.fillMaxWidth(0.68f).height(14.dp))
                                Spacer(modifier = Modifier.height(4.dp))
                                ShimmerBox(modifier = Modifier.fillMaxWidth(0.88f).height(14.dp))
                                ShimmerBox(modifier = Modifier.fillMaxWidth(0.55f).height(14.dp))
                            }
                        } else {
                            FormattedAiText(text = displayContent, accentColor = accentColor)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                ToolReportActionBar(
                    title = displayTitle,
                    subtitle = displaySubtitle,
                    badgeLabel = detail.toolType.displayLabel,
                    content = displayContent,
                    language = selectedLang.englishName,
                    timestamp = detail.timestamp,
                    accentColor = accentColor
                )
            }
        }
    }
}
