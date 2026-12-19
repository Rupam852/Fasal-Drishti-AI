package com.fasaldrishti.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fasaldrishti.app.ui.theme.EmeraldPrimary
import com.fasaldrishti.app.util.ToolReportExporter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Reusable compact action bar (Copy | Share | PDF) for AI Tool Reports
 * across Mandi, Govt Schemes, Soil Health, Medicine Scanner & History Detail Sheet.
 */
@Composable
fun ToolReportActionBar(
    title: String,
    subtitle: String,
    badgeLabel: String,
    content: String,
    language: String = "English",
    timestamp: Long = System.currentTimeMillis(),
    modifier: Modifier = Modifier,
    accentColor: Color = EmeraldPrimary
) {
    val context = LocalContext.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ActionPillButton(
            icon = Icons.Default.ContentCopy,
            label = "Copy",
            accentColor = accentColor,
            modifier = Modifier.weight(1f),
            onClick = { ToolReportExporter.copyReport(context, title, subtitle, content) }
        )
        ActionPillButton(
            icon = Icons.Default.Share,
            label = "Share",
            accentColor = accentColor,
            modifier = Modifier.weight(1f),
            onClick = { ToolReportExporter.shareText(context, title, subtitle, content) }
        )
        ActionPillButton(
            icon = Icons.Default.PictureAsPdf,
            label = "PDF",
            accentColor = accentColor,
            modifier = Modifier.weight(1f),
            onClick = {
                ToolReportExporter.generateAndSharePdf(
                    context = context,
                    title = title,
                    subtitle = subtitle,
                    badgeLabel = badgeLabel,
                    content = content,
                    language = language,
                    timestamp = timestamp
                )
            }
        )
    }
}

@Composable
private fun ActionPillButton(
    icon: ImageVector,
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(36.dp),
        shape = RoundedCornerShape(12.dp),
        color = accentColor.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accentColor,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    fontSize = 11.5.sp
                ),
                maxLines = 1
            )
        }
    }
}

fun formatSavedTimestamp(timestamp: Long): String {
    val diffMs = (System.currentTimeMillis() - timestamp).coerceAtLeast(0L)
    val mins = diffMs / 60_000L
    val hours = diffMs / 3_600_000L
    return when {
        mins < 1 -> "Saved just now"
        mins < 60 -> "Saved ${mins}m ago"
        hours < 24 -> "Saved ${hours}h ago"
        else -> "Saved ${SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(timestamp))}"
    }
}
