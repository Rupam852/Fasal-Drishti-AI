package com.fasaldrishti.app.ui.screens.workflows

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fasaldrishti.app.ui.theme.EmeraldPrimary
import com.fasaldrishti.app.ui.theme.SolarGold
import com.fasaldrishti.app.ui.theme.glassBorder
import com.fasaldrishti.app.ui.theme.glassCardColors
import com.fasaldrishti.app.ui.theme.glassTopBarContainerColor
import kotlinx.coroutines.delay
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class FlowNode(
    val id: String,
    val step: String,
    val title: String,
    val subtitle: String,
    val tech: String,
    val latency: String,
    val icon: ImageVector,
    val xDp: Float,
    val yDp: Float,
    val isDecision: Boolean = false
)

data class FlowEdge(
    val fromId: String,
    val toId: String,
    val packetLabel: String
)

data class AppWorkflow(
    val id: String,
    val title: String,
    val category: String,
    val icon: ImageVector,
    val summary: String,
    val totalLatency: String,
    val nodes: List<FlowNode>,
    val edges: List<FlowEdge>
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkflowsScreen(
    onNavigateBack: () -> Unit
) {
    val workflows = remember { buildWorkflows() }
    var selectedWorkflow by remember { mutableStateOf<AppWorkflow?>(null) }

    BackHandler(enabled = selectedWorkflow != null) {
        selectedWorkflow = null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = selectedWorkflow?.title ?: "System Workflows",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 18.sp
                        )
                        if (selectedWorkflow != null) {
                            Text(
                                text = "Pinch to zoom • Drag to pan • Press Play to trace packet",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (selectedWorkflow != null) selectedWorkflow = null else onNavigateBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = glassTopBarContainerColor()
                )
            )
        }
    ) { padding ->
        val active = selectedWorkflow
        if (active == null) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                item {
                    Text(
                        text = "Select a pipeline to open its interactive flowchart & packet tracer.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }

                items(workflows, key = { it.id }) { wf ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { selectedWorkflow = wf },
                        shape = RoundedCornerShape(20.dp),
                        colors = glassCardColors(),
                        border = glassBorder(BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(EmeraldPrimary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(wf.icon, contentDescription = null, tint = EmeraldPrimary)
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = wf.category.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldPrimary,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp
                                )
                                Text(
                                    text = wf.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = wf.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "${wf.nodes.size} nodes • ${wf.totalLatency}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = EmeraldPrimary.copy(alpha = 0.8f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        } else {
            InteractiveFlowchartSimulator(
                workflow = active,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            )
        }
    }
}

@Composable
private fun InteractiveFlowchartSimulator(
    workflow: AppWorkflow,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var scale by remember(workflow.id) { mutableFloatStateOf(0.88f) }
    var panOffset by remember(workflow.id) { mutableStateOf(Offset(24f, 24f)) }

    // Cisco Packet Tracer Simulation State
    var isPlaying by remember(workflow.id) { mutableStateOf(false) }
    var activeEdgeIndex by remember(workflow.id) { mutableIntStateOf(0) }
    var packetProgress by remember(workflow.id) { mutableFloatStateOf(0f) }
    var inspectedNode by remember(workflow.id) { mutableStateOf(workflow.nodes.firstOrNull()) }

    val nodeWidthDp = 196.dp
    val nodeHeightDp = 78.dp
    val nodeWidthPx = with(density) { nodeWidthDp.toPx() }
    val nodeHeightPx = with(density) { nodeHeightDp.toPx() }

    LaunchedEffect(isPlaying, workflow.id) {
        if (isPlaying && workflow.edges.isNotEmpty()) {
            while (isPlaying) {
                val edge = workflow.edges[activeEdgeIndex]
                inspectedNode = workflow.nodes.find { it.id == edge.fromId }
                var t = 0f
                while (t < 1f && isPlaying) {
                    packetProgress = t
                    delay(20)
                    t += 0.025f
                }
                if (!isPlaying) break
                packetProgress = 1f
                inspectedNode = workflow.nodes.find { it.id == edge.toId }
                delay(420)
                activeEdgeIndex = (activeEdgeIndex + 1) % workflow.edges.size
                packetProgress = 0f
            }
        }
    }

    val currentEdge = workflow.edges.getOrNull(activeEdgeIndex)
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f)
    val edgeBaseColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)

    Column(modifier = modifier) {
        // Interactive Zoomable Grid Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .background(MaterialTheme.colorScheme.background)
                .pointerInput(workflow.id) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val newScale = (scale * zoom).coerceIn(0.45f, 2.2f)
                        scale = newScale
                        panOffset += pan
                    }
                }
        ) {
            // 1. Engineering Grid + Directed Edges + Animated Packet
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stepPx = 28.dp.toPx() * scale
                val offsetX = ((panOffset.x % stepPx) + stepPx) % stepPx
                val offsetY = ((panOffset.y % stepPx) + stepPx) % stepPx

                var gx = offsetX
                while (gx < size.width) {
                    drawLine(gridColor, Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
                    gx += stepPx
                }
                var gy = offsetY
                while (gy < size.height) {
                    drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
                    gy += stepPx
                }

                // Draw Edges
                workflow.edges.forEachIndexed { idx, edge ->
                    val fromNode = workflow.nodes.find { it.id == edge.fromId } ?: return@forEachIndexed
                    val toNode = workflow.nodes.find { it.id == edge.toId } ?: return@forEachIndexed

                    val startX = (with(density) { fromNode.xDp.dp.toPx() } + nodeWidthPx / 2f) * scale + panOffset.x
                    val startY = (with(density) { fromNode.yDp.dp.toPx() } + nodeHeightPx) * scale + panOffset.y
                    val endX = (with(density) { toNode.xDp.dp.toPx() } + nodeWidthPx / 2f) * scale + panOffset.x
                    val endY = with(density) { toNode.yDp.dp.toPx() } * scale + panOffset.y

                    val isActiveEdge = isPlaying && idx == activeEdgeIndex
                    val lineColor = if (isActiveEdge) EmeraldPrimary else edgeBaseColor
                    val strokeW = if (isActiveEdge) 4f * scale else 2.2f * scale

                    val midY = (startY + endY) / 2f
                    val path = Path().apply {
                        moveTo(startX, startY)
                        cubicTo(startX, midY, endX, midY, endX, endY)
                    }
                    drawPath(
                        path = path,
                        color = lineColor,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )

                    // Arrowhead at (endX, endY) — cubic ends vertically from (endX, midY)
                    val angle = atan2((endY - midY).toDouble(), 0.0)
                    val arrowLen = 10f * scale
                    val p1 = Offset(
                        (endX - arrowLen * cos(angle - 0.5)).toFloat(),
                        (endY - arrowLen * sin(angle - 0.5)).toFloat()
                    )
                    val p2 = Offset(
                        (endX - arrowLen * cos(angle + 0.5)).toFloat(),
                        (endY - arrowLen * sin(angle + 0.5)).toFloat()
                    )
                    drawLine(lineColor, Offset(endX, endY), p1, strokeWidth = strokeW, cap = StrokeCap.Round)
                    drawLine(lineColor, Offset(endX, endY), p2, strokeWidth = strokeW, cap = StrokeCap.Round)

                    // Animated Cisco Packet Tracer Dot along Cubic Bezier
                    if (isActiveEdge) {
                        val t = packetProgress.coerceIn(0f, 1f)
                        val u = 1f - t
                        val px = u * u * u * startX + 3 * u * u * t * startX + 3 * u * t * t * endX + t * t * t * endX
                        val py = u * u * u * startY + 3 * u * u * t * midY + 3 * u * t * t * midY + t * t * t * endY

                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(SolarGold, SolarGold.copy(alpha = 0.25f), Color.Transparent),
                                center = Offset(px, py),
                                radius = 22f * scale
                            ),
                            radius = 22f * scale,
                            center = Offset(px, py)
                        )
                        drawCircle(
                            color = SolarGold,
                            radius = 7f * scale,
                            center = Offset(px, py)
                        )
                    }
                }
            }

            // 2. Transformed Flowchart Nodes Layer
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = panOffset.x
                        translationY = panOffset.y
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                    }
            ) {
                workflow.nodes.forEach { node ->
                    val isActiveNode = inspectedNode?.id == node.id
                    val isTargetHighlight = isPlaying && currentEdge?.toId == node.id && packetProgress >= 0.9f
                    val borderColor = when {
                        isTargetHighlight -> SolarGold
                        isActiveNode -> EmeraldPrimary
                        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    }

                    Card(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    with(density) { node.xDp.dp.toPx() }.roundToInt(),
                                    with(density) { node.yDp.dp.toPx() }.roundToInt()
                                )
                            }
                            .width(nodeWidthDp)
                            .height(nodeHeightDp)
                            .clickable {
                                inspectedNode = node
                            },
                        shape = RoundedCornerShape(if (node.isDecision) 22.dp else 14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isActiveNode) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
                        ),
                        border = BorderStroke(if (isActiveNode || isTargetHighlight) 2.dp else 1.dp, borderColor),
                        elevation = com.fasaldrishti.app.ui.theme.glassCardElevation(defaultElevation = if (isActiveNode) 8.dp else 2.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (node.isDecision) SolarGold.copy(alpha = 0.16f)
                                        else EmeraldPrimary.copy(alpha = 0.14f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = node.icon,
                                    contentDescription = null,
                                    tint = if (node.isDecision) SolarGold else EmeraldPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${node.step} • ${node.latency}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (node.isDecision) SolarGold else EmeraldPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                )
                                Text(
                                    text = node.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = node.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
            }

            // 3. Top-Right Zoom Controls (+ / - / Reset)
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                shadowElevation = 4.dp
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { scale = (scale - 0.15f).coerceIn(0.45f, 2.2f) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.ZoomOut, contentDescription = "Zoom Out", modifier = Modifier.size(18.dp))
                    }
                    Text(
                        text = "${(scale * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    IconButton(
                        onClick = { scale = (scale + 0.15f).coerceIn(0.45f, 2.2f) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.ZoomIn, contentDescription = "Zoom In", modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = {
                            scale = 0.88f
                            panOffset = Offset(24f, 24f)
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.CenterFocusStrong, contentDescription = "Reset View", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Bottom Cisco Packet Tracer Control & Telemetry Panel
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
            tonalElevation = 4.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isPlaying && currentEdge != null) {
                                "TRACING HOP ${activeEdgeIndex + 1}/${workflow.edges.size}: ${currentEdge.packetLabel}"
                            } else {
                                inspectedNode?.let { "${it.step} ${it.title} • ${it.tech}" } ?: workflow.title
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                            color = if (isPlaying) SolarGold else EmeraldPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = inspectedNode?.subtitle ?: workflow.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(
                            onClick = {
                                isPlaying = false
                                activeEdgeIndex = 0
                                packetProgress = 0f
                                inspectedNode = workflow.nodes.firstOrNull()
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), CircleShape)
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = "Reset Trace", modifier = Modifier.size(18.dp))
                        }
                        FilledIconButton(
                            onClick = { isPlaying = !isPlaying },
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = EmeraldPrimary),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.Black
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun buildWorkflows(): List<AppWorkflow> = listOf(
    AppWorkflow(
        id = "diagnosis",
        title = "Crop Disease Diagnosis",
        category = "Core AI Vision",
        icon = Icons.Default.CameraAlt,
        summary = "CameraX capture to TFLite NNAPI inference, cloud verification, and Room persistence.",
        totalLatency = "~85ms Offline / 1.4s Cloud",
        nodes = listOf(
            FlowNode("n1", "01", "CameraX Capture", "RGB_8888 leaf specimen", "Android CameraX", "<20ms", Icons.Default.CameraAlt, 90f, 20f),
            FlowNode("n2", "02", "Tensor Normalizer", "224x224 Float32 buffer", "Matrix + ByteBuffer", "~8ms", Icons.Default.Tune, 90f, 130f),
            FlowNode("n3", "03", "TFLite Router", "Rice / Wheat / Base net", "TFLite NNAPI", "~45ms", Icons.Default.Memory, 90f, 240f, isDecision = true),
            FlowNode("n4", "04", "Offline Dossier", "ICAR salt & dosage", "Room SQLite", "~10ms", Icons.Default.Storage, 10f, 360f),
            FlowNode("n5", "05", "Cloud 2nd Opinion", "Gemini / Groq / CF / NVIDIA", "HTTPS Multimodal", "~1.1s", Icons.Default.AutoAwesome, 225f, 360f),
            FlowNode("n6", "06", "Result & Cloud Sync", "Rx saved + verified re-sync", "Room + Supabase", "Instant", Icons.Default.Verified, 115f, 480f)
        ),
        edges = listOf(
            FlowEdge("n1", "n2", "Bitmap -> 224x224 Tensor"),
            FlowEdge("n2", "n3", "Float32 -> NNAPI Delegate"),
            FlowEdge("n3", "n4", "Class ID -> ICAR Dossier"),
            FlowEdge("n3", "n5", "Low Conf / Online -> Vision API"),
            FlowEdge("n4", "n6", "Local Rx -> Result Screen"),
            FlowEdge("n5", "n6", "Verified JSON -> Room + Cloud")
        )
    ),
    AppWorkflow(
        id = "backup",
        title = "Dual Cloud Backup (100MB + 20MB)",
        category = "Storage & Sync",
        icon = Icons.Default.CloudUpload,
        summary = "WorkManager background sync: 100 MB Scan Media (Supabase/Vercel) + 20 MB AI Tools & Chats (Cloudflare + Layerbase).",
        totalLatency = "~650ms / sync",
        nodes = listOf(
            FlowNode("b1", "01", "WorkManager Gate", "Auth + Toggle + Network check", "CloudBackupWorker", "1ms", Icons.Default.ToggleOn, 105f, 20f, isDecision = true),
            FlowNode("b2", "02", "100 MB Scan Quota", "JPEG 1024px -> Private Proxy", "Vercel + Supabase", "~450ms", Icons.Default.CloudDone, 10f, 150f),
            FlowNode("b3", "03", "20 MB AI Data", "Tool Reports, Chats & Alarms", "Cloudflare Worker", "~220ms", Icons.Default.AutoAwesome, 215f, 150f),
            FlowNode("b4", "04", "Chunked Doc DB", "5.5K Base64 chunks + meta", "Layerbase Cloud", "~310ms", Icons.Default.Storage, 215f, 290f),
            FlowNode("b5", "05", "Parallel Restore", "Scans + AI Data restored", "Backup Settings", "~500ms", Icons.Default.Verified, 105f, 410f)
        ),
        edges = listOf(
            FlowEdge("b1", "b2", "Scan Backup ON -> Media Upload"),
            FlowEdge("b1", "b3", "AI Backup ON -> JSON Snapshot"),
            FlowEdge("b3", "b4", "/ai-backup/sync -> Layerbase"),
            FlowEdge("b2", "b5", "Supabase Rows -> Local Room"),
            FlowEdge("b4", "b5", "Reassembled Chunks -> Local UI")
        )
    ),
    AppWorkflow(
        id = "tools",
        title = "AI Agro Tools & Bottle OCR",
        category = "Multimodal Tools",
        icon = Icons.Default.Medication,
        summary = "Medicine Bottle Scanner, Soil Health AI & Govt Schemes saved locally with instant PDF export & cloud backup.",
        totalLatency = "~1.2s",
        nodes = listOf(
            FlowNode("t1", "01", "Tool Input / Label", "Bottle photo, NPK or State", "Camera / Form UI", "Instant", Icons.Default.CameraAlt, 95f, 20f),
            FlowNode("t2", "02", "Multimodal Router", "Gemini / Groq / CF / NVIDIA", "AiFallbackClient", "~1.0s", Icons.Default.Psychology, 95f, 130f, isDecision = true),
            FlowNode("t3", "03", "Local Tool History", "Saved for offline & PDF", "LocalToolHistory", "~5ms", Icons.Default.History, 95f, 240f),
            FlowNode("t4", "04", "PDF & Cloud Sync", "1-tap PDF + 20 MB backup", "ToolReportExporter", "Instant", Icons.Default.PictureAsPdf, 95f, 350f)
        ),
        edges = listOf(
            FlowEdge("t1", "t2", "Input / Image -> AI Cascade"),
            FlowEdge("t2", "t3", "Structured Guide -> Local DB"),
            FlowEdge("t3", "t4", "Saved Report -> PDF / Cloud")
        )
    ),
    AppWorkflow(
        id = "chat",
        title = "AI Krishi Mitra Chat",
        category = "Conversational AI",
        icon = Icons.Default.Chat,
        summary = "Voice/text farmer query enriched with last scan context and routed across Gemini, Groq, Cloudflare & NVIDIA.",
        totalLatency = "~1.1s",
        nodes = listOf(
            FlowNode("c1", "01", "Farmer Input", "Text, Voice, or Leaf Photo", "SpeechRecognizer", "Instant", Icons.Default.Mic, 95f, 20f),
            FlowNode("c2", "02", "Context Builder", "Injects scan & language", "ChatViewModel", "~5ms", Icons.Default.Layers, 95f, 130f),
            FlowNode("c3", "03", "AI Engine Router", "Gemini/Groq/CF/NVIDIA", "Round-Robin Cascade", "~0.9s", Icons.Default.Psychology, 95f, 240f, isDecision = true),
            FlowNode("c4", "04", "Localized Reply", "Streamed UI + TTS audio", "TextToSpeech", "Instant", Icons.Default.VolumeUp, 95f, 350f)
        ),
        edges = listOf(
            FlowEdge("c1", "c2", "Query + Media -> Context"),
            FlowEdge("c2", "c3", "Prompt Payload -> LLM API"),
            FlowEdge("c3", "c4", "Advisory Markdown -> Voice/UI")
        )
    ),
    AppWorkflow(
        id = "weather",
        title = "Weather & Spray Window",
        category = "Agro-Meteorology",
        icon = Icons.Default.WbSunny,
        summary = "GPS coordinates to Open-Meteo hourly forecast and automated spray safety verdict.",
        totalLatency = "~480ms",
        nodes = listOf(
            FlowNode("w1", "01", "Location / District", "GPS or saved farm pin", "FusedLocation", "~40ms", Icons.Default.LocationOn, 95f, 20f),
            FlowNode("w2", "02", "Open-Meteo API", "Rain, wind & humidity", "REST JSON", "~420ms", Icons.Default.Cloud, 95f, 130f),
            FlowNode("w3", "03", "Spray Rule Engine", "Wind < 15km/h & Rain < 30%", "WeatherManager", "~2ms", Icons.Default.Science, 95f, 240f, isDecision = true),
            FlowNode("w4", "04", "Safe / Avoid Card", "Best spray hours badge", "Home Dashboard", "Instant", Icons.Default.CheckCircle, 95f, 350f)
        ),
        edges = listOf(
            FlowEdge("w1", "w2", "Lat/Lon -> Open-Meteo"),
            FlowEdge("w2", "w3", "Hourly Telemetry -> Rule Check"),
            FlowEdge("w3", "w4", "Verdict -> Home Spray Banner")
        )
    ),
    AppWorkflow(
        id = "mandi",
        title = "Live Mandi Bhav & APMC",
        category = "Market Intelligence",
        icon = Icons.AutoMirrored.Filled.TrendingUp,
        summary = "State & commodity query to Agmarknet modal/min/max quintal rates.",
        totalLatency = "~620ms",
        nodes = listOf(
            FlowNode("m1", "01", "Crop & State Filter", "Commodity selection", "MandiBhavScreen", "Instant", Icons.Default.FilterList, 95f, 20f),
            FlowNode("m2", "02", "Agmarknet Client", "Live APMC market feed", "Data.gov.in API", "~600ms", Icons.Default.Public, 95f, 130f),
            FlowNode("m3", "03", "Price Sorter", "Min / Modal / Max / Qtl", "AgmarknetClient", "~10ms", Icons.Default.Sort, 95f, 240f),
            FlowNode("m4", "04", "Mandi Rate Cards", "Nearest high-price market", "Compose LazyList", "Instant", Icons.Default.Storefront, 95f, 350f)
        ),
        edges = listOf(
            FlowEdge("m1", "m2", "Commodity -> Agmarknet API"),
            FlowEdge("m2", "m3", "APMC JSON -> Price Comparator"),
            FlowEdge("m3", "m4", "Sorted Rates -> Mandi Cards")
        )
    )
)
