package com.fasaldrishti.app.ui.screens.history

import com.fasaldrishti.app.ui.theme.glassAwareShadow

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.fasaldrishti.app.domain.model.ScanRecord
import com.fasaldrishti.app.ui.components.GradientButton
import com.fasaldrishti.app.ui.components.SeverityBadge
import com.fasaldrishti.app.ui.theme.EmeraldDark
import com.fasaldrishti.app.ui.theme.EmeraldPrimary
import kotlinx.coroutines.launch

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onNavigateToResult: (String) -> Unit,
    onNavigateToScan: () -> Unit
) {
    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedFilter by viewModel.selectedFilter.collectAsState()
    val isGridView by viewModel.isGridView.collectAsState()
    val scans by viewModel.filteredScans.collectAsState()

    val context = androidx.compose.ui.platform.LocalContext.current
    val app = context.applicationContext as? com.fasaldrishti.app.FasalDrishtiApp
    val toolHistoryManager = remember(context) { com.fasaldrishti.app.data.local.LocalToolHistoryManager(context) }
    val allToolReports by toolHistoryManager.reports.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Crop Scans, 1 = AI Tool Reports
    var selectedToolFilter by remember { mutableStateOf<com.fasaldrishti.app.data.local.ToolReportType?>(null) }
    var selectedToolReportDetail by remember { mutableStateOf<com.fasaldrishti.app.data.local.ToolReportRecord?>(null) }
    var verificationPopupScan by remember { mutableStateOf<ScanRecord?>(null) }

    verificationPopupScan?.let { targetScan ->
        val isOnlineVerified = targetScan.isVerified
        val badgeColor = if (isOnlineVerified) EmeraldPrimary else Color(0xFFF59E0B)
        AlertDialog(
            onDismissRequest = { verificationPopupScan = null },
            containerColor = MaterialTheme.colorScheme.surface,
            icon = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(badgeColor.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = null,
                        tint = badgeColor,
                        modifier = Modifier.size(26.dp)
                    )
                }
            },
            title = {
                Text(
                    text = if (isOnlineVerified) "Online Verified" else "Offline Verification",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (isOnlineVerified) {
                        "This ${targetScan.cropName} scan has completed 2nd-step Online Cloud AI verification."
                    } else {
                        "This ${targetScan.cropName} scan was diagnosed using Offline On-Device AI. Open this scan while online to complete 2nd-step Cloud verification."
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = { verificationPopupScan = null },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldPrimary,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    val filteredToolReports = remember(allToolReports, selectedToolFilter, searchQuery) {
        allToolReports.filter { rec ->
            val matchesType = selectedToolFilter == null || rec.toolType == selectedToolFilter
            val matchesQuery = searchQuery.isBlank() ||
                rec.title.contains(searchQuery, ignoreCase = true) ||
                rec.subtitle.contains(searchQuery, ignoreCase = true) ||
                rec.fullContent.contains(searchQuery, ignoreCase = true) ||
                rec.toolType.displayLabel.contains(searchQuery, ignoreCase = true)
            matchesType && matchesQuery
        }
    }

    val filterOptions = listOf("All", "Healthy", "Diseased", "Tomato", "Potato", "Apple", "Corn", "Grape")
    var scanToDelete by remember { mutableStateOf<ScanRecord?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var activePendingDeleteId by remember { mutableStateOf<String?>(null) }

    val shareScanPdf: (ScanRecord) -> Unit = { scan ->
        scope.launch {
            val pdfFile = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.fasaldrishti.app.util.PdfPrescriptionGenerator.generatePrescriptionPdf(
                    context = context,
                    scan = scan,
                    languageCode = app?.languageManager?.pdfLanguage?.value?.code ?: "en"
                )
            }
            if (pdfFile != null) {
                com.fasaldrishti.app.util.PdfPrescriptionGenerator.sharePrescription(context, pdfFile)
            } else {
                android.widget.Toast.makeText(context, "Failed to generate PDF", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    val shareScanText: (ScanRecord) -> Unit = { scan ->
        val content = buildString {
            appendLine("Crop: ${scan.cropName}")
            appendLine("Condition: ${scan.diseaseName}")
            appendLine("Severity: ${scan.severity} (${(scan.confidence * 100).toInt()}% match)")
            if (scan.symptoms.isNotBlank()) {
                appendLine("\nSymptoms:\n${scan.symptoms}")
            }
            if (scan.treatment.isNotBlank()) {
                appendLine("\nTreatment:\n${scan.treatment}")
            }
        }
        com.fasaldrishti.app.util.ToolReportExporter.shareText(
            context = context,
            title = "${scan.cropName} — ${scan.diseaseName}",
            subtitle = "Scan Confidence: ${(scan.confidence * 100).toInt()}%",
            content = content
        )
    }

    selectedToolReportDetail?.let { detail ->
        com.fasaldrishti.app.ui.components.ToolReportDetailDialog(
            detail = detail,
            onDismiss = { selectedToolReportDetail = null }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            activePendingDeleteId?.let { viewModel.commitDelete(it) }
        }
    }

    if (scanToDelete != null) {
        AlertDialog(
            onDismissRequest = { scanToDelete = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Delete Scan Record?", fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to permanently delete this scan record (${scanToDelete?.cropName} - ${scanToDelete?.diseaseName}) from your device and cloud backup?") },
            confirmButton = {
                Button(
                    onClick = {
                        val target = scanToDelete
                        scanToDelete = null
                        if (target != null) {
                            activePendingDeleteId?.let { previousId ->
                                if (previousId != target.id) {
                                    viewModel.commitDelete(previousId)
                                }
                            }
                            activePendingDeleteId = target.id
                            viewModel.stageDelete(target.id)
                            scope.launch {
                                val result = snackbarHostState.showSnackbar(
                                    message = "Scan deleted (${target.cropName})",
                                    actionLabel = "UNDO",
                                    duration = SnackbarDuration.Short
                                )
                                if (result == SnackbarResult.ActionPerformed) {
                                    viewModel.undoDelete(target.id)
                                    if (activePendingDeleteId == target.id) {
                                        activePendingDeleteId = null
                                    }
                                } else {
                                    viewModel.commitDelete(target.id)
                                    if (activePendingDeleteId == target.id) {
                                        activePendingDeleteId = null
                                    }
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { scanToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    val historyGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val historyListState = androidx.compose.foundation.lazy.rememberLazyListState()
    val toolHistoryGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val toolHistoryListState = androidx.compose.foundation.lazy.rememberLazyListState()
    val isHistoryScrolled = when {
        selectedTab == 1 && isGridView -> com.fasaldrishti.app.ui.components.rememberIsScrolled(toolHistoryGridState)
        selectedTab == 1 -> com.fasaldrishti.app.ui.components.rememberIsScrolled(toolHistoryListState)
        isGridView -> com.fasaldrishti.app.ui.components.rememberIsScrolled(historyGridState)
        else -> com.fasaldrishti.app.ui.components.rememberIsScrolled(historyListState)
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    actionColor = EmeraldPrimary,
                    shape = RoundedCornerShape(14.dp)
                )
            }
        },
        topBar = {
            com.fasaldrishti.app.ui.components.ScrollAwareTopBar(
                isScrolled = isHistoryScrolled
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val appStrings = com.fasaldrishti.app.ui.localization.LocalAppStrings.current
                    Text(
                        text = appStrings.historyTitle,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 22.sp
                        )
                    )

                    IconButton(
                        onClick = { viewModel.toggleViewMode() },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = if (isGridView) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                            contentDescription = "Toggle Layout",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 2-Segment Pill Tabs: Crop Scans | AI Tool Reports
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            0 to "Crop Scans (${scans.size})",
                            1 to "AI Tools (${allToolReports.size})"
                        ).forEach { (tabIdx, label) ->
                            val isActive = selectedTab == tabIdx
                            Surface(
                                onClick = { selectedTab = tabIdx },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                color = if (isActive) EmeraldPrimary else Color.Transparent
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                                            color = if (isActive) Color.Black else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                                            fontSize = 12.sp
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Modern Search Field
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                    shadowElevation = if (com.fasaldrishti.app.ui.theme.LocalGlassDesign.current) 0.dp else 2.dp
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { viewModel.onSearchQueryChanged(it) },
                        placeholder = { Text(com.fasaldrishti.app.ui.localization.LocalAppStrings.current.historySearchHint) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                                    Icon(imageVector = Icons.Default.Close, contentDescription = "Clear")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent
                        ),
                        singleLine = true
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Filter Chips Row
                if (selectedTab == 0) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filterOptions) { filter ->
                            val isSelected = selectedFilter == filter
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.surfaceVariant,
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                                ),
                                modifier = Modifier.clickable { viewModel.onFilterSelected(filter) }
                            ) {
                                Text(
                                    text = filter,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.Black else MaterialTheme.colorScheme.onSurface
                                    )
                                )
                            }
                        }
                    }
                } else {
                    val toolChips: List<Pair<com.fasaldrishti.app.data.local.ToolReportType?, String>> = listOf(
                        null to "All",
                        com.fasaldrishti.app.data.local.ToolReportType.MANDI to "Mandi",
                        com.fasaldrishti.app.data.local.ToolReportType.GOVT_SCHEMES to "Schemes",
                        com.fasaldrishti.app.data.local.ToolReportType.SOIL_HEALTH to "Soil",
                        com.fasaldrishti.app.data.local.ToolReportType.MEDICINE_SCANNER to "Medicine"
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(toolChips) { (type, label) ->
                            val isSelected = selectedToolFilter == type
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.surfaceVariant,
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                                ),
                                modifier = Modifier.clickable { selectedToolFilter = type }
                            ) {
                                Text(
                                    text = label,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.Black else MaterialTheme.colorScheme.onSurface
                                    )
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    ) { innerPadding ->
        if (selectedTab == 1) {
            if (filteredToolReports.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(84.dp)
                                .clip(CircleShape)
                                .background(EmeraldPrimary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "No Saved AI Tool Reports",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Reports generated from Live Mandi, Govt Schemes, Soil Health & Medicine Scanner will be saved locally here.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                            ),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            } else {
                val now = remember { System.currentTimeMillis() }
                val dayMs = 24L * 3600L * 1000L
                val groupedTools = remember(filteredToolReports) {
                    filteredToolReports.groupBy { rec ->
                        val diff = now - rec.timestamp
                        when {
                            diff < dayMs -> "Today"
                            diff < 7 * dayMs -> "This Week"
                            else -> "Earlier"
                        }
                    }
                }
                val handleCopyTool: (com.fasaldrishti.app.data.local.ToolReportRecord) -> Unit = { report ->
                    com.fasaldrishti.app.util.ToolReportExporter.copyReport(
                        context, report.title, report.subtitle, report.fullContent
                    )
                }
                val handleShareTool: (com.fasaldrishti.app.data.local.ToolReportRecord) -> Unit = { report ->
                    com.fasaldrishti.app.util.ToolReportExporter.shareText(
                        context, report.title, report.subtitle, report.fullContent
                    )
                }
                val handlePdfTool: (com.fasaldrishti.app.data.local.ToolReportRecord) -> Unit = { report ->
                    com.fasaldrishti.app.util.ToolReportExporter.generateAndSharePdf(
                        context, report
                    )
                }
                val handleDeleteTool: (com.fasaldrishti.app.data.local.ToolReportRecord) -> Unit = { report ->
                    toolHistoryManager.deleteReport(report.id)
                    scope.launch {
                        val res = snackbarHostState.showSnackbar(
                            message = "Deleted ${report.toolType.chipLabel} report",
                            actionLabel = "UNDO",
                            duration = SnackbarDuration.Short
                        )
                        if (res == SnackbarResult.ActionPerformed) {
                            toolHistoryManager.restoreReport(report)
                        }
                    }
                }
                if (isGridView) {
                    LazyVerticalGrid(
                        state = toolHistoryGridState,
                        columns = GridCells.Fixed(2),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = innerPadding.calculateBottomPadding())
                            .padding(horizontal = 20.dp),
                        contentPadding = PaddingValues(
                            top = (innerPadding.calculateTopPadding() - 4.dp).coerceAtLeast(0.dp),
                            bottom = 116.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        listOf("Today", "This Week", "Earlier").forEach { label ->
                            val groupItems = groupedTools[label].orEmpty()
                            if (groupItems.isNotEmpty()) {
                                item(
                                    key = "tool_grid_hdr_$label",
                                    span = { GridItemSpan(maxLineSpan) }
                                ) {
                                    Text(
                                        text = label.uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.8.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                        ),
                                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 4.dp)
                                    )
                                }
                                items(groupItems, key = { it.id }) { report ->
                                    ToolHistoryGridCard(
                                        report = report,
                                        onClick = { selectedToolReportDetail = report },
                                        onCopy = { handleCopyTool(report) },
                                        onShare = { handleShareTool(report) },
                                        onDownloadPdf = { handlePdfTool(report) },
                                        onDelete = { handleDeleteTool(report) }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = toolHistoryListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = innerPadding.calculateBottomPadding())
                            .padding(horizontal = 20.dp),
                        contentPadding = PaddingValues(
                            top = (innerPadding.calculateTopPadding() - 4.dp).coerceAtLeast(0.dp),
                            bottom = 116.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        listOf("Today", "This Week", "Earlier").forEach { label ->
                            val groupItems = groupedTools[label].orEmpty()
                            if (groupItems.isNotEmpty()) {
                                item(key = "tool_hdr_$label") {
                                    Text(
                                        text = label.uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.8.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                        ),
                                        modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                                    )
                                }
                                items(groupItems, key = { it.id }) { report ->
                                    ToolHistoryCard(
                                        report = report,
                                        onClick = { selectedToolReportDetail = report },
                                        onCopy = { handleCopyTool(report) },
                                        onShare = { handleShareTool(report) },
                                        onDownloadPdf = { handlePdfTool(report) },
                                        onDelete = { handleDeleteTool(report) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else if (scans.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(90.dp)
                            .clip(CircleShape)
                            .background(EmeraldPrimary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Spa,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(46.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Text(
                        text = com.fasaldrishti.app.ui.localization.LocalAppStrings.current.historyEmptyTitle,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold
                        )
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = com.fasaldrishti.app.ui.localization.LocalAppStrings.current.historyEmptySubtitle,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        ),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    GradientButton(
                        text = com.fasaldrishti.app.ui.localization.LocalAppStrings.current.historyStartScanning,
                        icon = Icons.Default.CameraAlt,
                        onClick = onNavigateToScan
                    )
                }
            }
        } else if (isGridView) {
            val now = remember { System.currentTimeMillis() }
            val dayMs = 24L * 3600L * 1000L
            val grouped = remember(scans) {
                scans.groupBy { scan ->
                    val diff = now - scan.timestamp
                    when {
                        diff < dayMs -> "Today"
                        diff < 7 * dayMs -> "This Week"
                        else -> "Earlier"
                    }
                }
            }
            LazyVerticalGrid(
                state = historyGridState,
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding())
                    .padding(horizontal = 20.dp),
                contentPadding = PaddingValues(
                    top = (innerPadding.calculateTopPadding() - 4.dp).coerceAtLeast(0.dp),
                    bottom = 116.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                listOf("Today", "This Week", "Earlier").forEach { label ->
                    val groupItems = grouped[label].orEmpty()
                    if (groupItems.isNotEmpty()) {
                        item(
                            key = "grid_hdr_$label",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            Text(
                                text = label.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 4.dp)
                            )
                        }
                        items(groupItems, key = { it.id }) { scan ->
                            HistoryGridCard(
                                scan = scan,
                                onClick = { onNavigateToResult(scan.id) },
                                onVerificationClick = { verificationPopupScan = scan },
                                onShare = { shareScanText(scan) },
                                onDownloadPdf = { shareScanPdf(scan) },
                                onDelete = { scanToDelete = scan }
                            )
                        }
                    }
                }
            }
        } else {
            val now = remember { System.currentTimeMillis() }
            val dayMs = 24L * 3600L * 1000L
            val grouped = remember(scans) {
                scans.groupBy { scan ->
                    val diff = now - scan.timestamp
                    when {
                        diff < dayMs -> "Today"
                        diff < 7 * dayMs -> "This Week"
                        else -> "Earlier"
                    }
                }
            }
            LazyColumn(
                state = historyListState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding())
                    .padding(horizontal = 20.dp),
                contentPadding = PaddingValues(
                    top = (innerPadding.calculateTopPadding() - 4.dp).coerceAtLeast(0.dp),
                    bottom = 116.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                listOf("Today", "This Week", "Earlier").forEach { label ->
                    val groupItems = grouped[label].orEmpty()
                    if (groupItems.isNotEmpty()) {
                        item(key = "hdr_$label") {
                            Text(
                                text = label.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                            )
                        }
                        items(groupItems, key = { it.id }) { scan ->
                            HistoryListCard(
                                scan = scan,
                                onClick = { onNavigateToResult(scan.id) },
                                onVerificationClick = { verificationPopupScan = scan },
                                onShare = { shareScanText(scan) },
                                onDownloadPdf = { shareScanPdf(scan) },
                                onDelete = { scanToDelete = scan }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanVerificationBadge(
    isVerified: Boolean,
    onClick: () -> Unit
) {
    val badgeColor = if (isVerified) EmeraldPrimary else Color(0xFFF59E0B)
    Icon(
        imageVector = Icons.Default.Verified,
        contentDescription = if (isVerified) "Online Verified" else "Offline Verification",
        tint = badgeColor,
        modifier = Modifier
            .size(16.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    )
}

@Composable
private fun HistoryGridCard(
    scan: ScanRecord,
    onClick: () -> Unit,
    onVerificationClick: () -> Unit,
    onShare: () -> Unit,
    onDownloadPdf: () -> Unit,
    onDelete: () -> Unit
) {
    val confidencePct = (scan.confidence * 100).toInt().coerceIn(0, 100)
    val relDate = remember(scan.timestamp) {
        val diffHours = ((System.currentTimeMillis() - scan.timestamp) / (3600L * 1000L)).coerceAtLeast(0L)
        when {
            diffHours < 1L -> "Just now"
            diffHours < 24L -> "${diffHours}h ago"
            diffHours < 48L -> "Yesterday"
            else -> "${diffHours / 24L}d ago"
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .glassAwareShadow(4.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(22.dp),
        colors = com.fasaldrishti.app.ui.theme.glassCardColors(),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
        )
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.12f)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                if (!scan.imageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = scan.imageUrl,
                        contentDescription = scan.diseaseName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        EmeraldPrimary.copy(alpha = 0.18f),
                                        EmeraldDark.copy(alpha = 0.10f)
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Eco,
                            contentDescription = null,
                            tint = EmeraldDark.copy(alpha = 0.75f),
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }

                // Bottom scrim for crisp date overlay
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.58f)
                                )
                            )
                        )
                )

                // Top-left crop pill + verification badge
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.Black.copy(alpha = 0.56f),
                    modifier = Modifier
                        .padding(8.dp)
                        .align(Alignment.TopStart)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = scan.cropName.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.5.sp,
                                letterSpacing = 0.5.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        ScanVerificationBadge(
                            isVerified = scan.isVerified,
                            onClick = onVerificationClick
                        )
                    }
                }

                // Top-right severity badge
                Box(
                    modifier = Modifier
                        .padding(8.dp)
                        .align(Alignment.TopEnd)
                ) {
                    SeverityBadge(severity = scan.severity)
                }

                // Bottom-left relative time
                Text(
                    text = relDate,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color.White.copy(alpha = 0.92f),
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = scan.diseaseName,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        lineHeight = 16.5.sp
                    ),
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Sleek confidence bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(confidencePct / 100f)
                            .clip(CircleShape)
                            .background(EmeraldPrimary)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$confidencePct% Match",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.5.sp
                        )
                    )
                    var menuExpanded by remember { mutableStateOf(false) }
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More actions",
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                        ) {
                            DropdownMenuItem(
                                text = { Text("Share Report") },
                                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = { menuExpanded = false; onShare() }
                            )
                            DropdownMenuItem(
                                text = { Text("Download PDF") },
                                leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = { menuExpanded = false; onDownloadPdf() }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) },
                                onClick = { menuExpanded = false; onDelete() }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryListCard(
    scan: ScanRecord,
    onClick: () -> Unit,
    onVerificationClick: () -> Unit,
    onShare: () -> Unit,
    onDownloadPdf: () -> Unit,
    onDelete: () -> Unit
) {
    val confidencePct = (scan.confidence * 100).toInt().coerceIn(0, 100)
    val relDate = remember(scan.timestamp) {
        val diffHours = ((System.currentTimeMillis() - scan.timestamp) / (3600L * 1000L)).coerceAtLeast(0L)
        when {
            diffHours < 1L -> "Just now"
            diffHours < 24L -> "${diffHours}h ago"
            diffHours < 48L -> "Yesterday"
            else -> "${diffHours / 24L}d ago"
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .glassAwareShadow(4.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(22.dp),
        colors = com.fasaldrishti.app.ui.theme.glassCardColors(),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
            ) {
                if (!scan.imageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = scan.imageUrl,
                        contentDescription = scan.diseaseName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        EmeraldPrimary.copy(alpha = 0.18f),
                                        EmeraldDark.copy(alpha = 0.10f)
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Eco,
                            contentDescription = null,
                            tint = EmeraldDark.copy(alpha = 0.8f),
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = EmeraldPrimary.copy(alpha = 0.14f),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Text(
                                text = scan.cropName.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = EmeraldPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.5.sp,
                                    letterSpacing = 0.5.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        ScanVerificationBadge(
                            isVerified = scan.isVerified,
                            onClick = onVerificationClick
                        )
                    }
                    Text(
                        text = relDate,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.52f),
                            fontSize = 10.sp
                        ),
                        maxLines = 1
                    )
                }

                Text(
                    text = scan.diseaseName,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SeverityBadge(severity = scan.severity)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(confidencePct / 100f)
                                .clip(CircleShape)
                                .background(EmeraldPrimary)
                        )
                    }
                    Text(
                        text = "$confidencePct%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.5.sp
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            var menuExpanded by remember { mutableStateOf(false) }
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "More actions",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                        modifier = Modifier.size(18.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                ) {
                    DropdownMenuItem(
                        text = { Text("Share Report") },
                        leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = { menuExpanded = false; onShare() }
                    )
                    DropdownMenuItem(
                        text = { Text("Download PDF") },
                        leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = { menuExpanded = false; onDownloadPdf() }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) },
                        onClick = { menuExpanded = false; onDelete() }
                    )
                }
            }
        }
    }
}

@Composable
private fun toolVisualStyle(toolType: com.fasaldrishti.app.data.local.ToolReportType): Pair<androidx.compose.ui.graphics.vector.ImageVector, Color> =
    when (toolType) {
        com.fasaldrishti.app.data.local.ToolReportType.MANDI -> Icons.Default.TrendingUp to Color(0xFF0EA5E9)
        com.fasaldrishti.app.data.local.ToolReportType.GOVT_SCHEMES -> Icons.Default.AccountBalance to Color(0xFFF59E0B)
        com.fasaldrishti.app.data.local.ToolReportType.SOIL_HEALTH -> Icons.Default.Grass to EmeraldPrimary
        com.fasaldrishti.app.data.local.ToolReportType.MEDICINE_SCANNER -> Icons.Default.Medication to Color(0xFF8B5CF6)
    }

private fun extractToolPreview(fullContent: String): String =
    fullContent
        .replace("**", "")
        .replace("*", "")
        .replace("#", "")
        .lineSequence()
        .map { it.trim().trimStart('•', '-', ' ') }
        .firstOrNull { it.isNotBlank() }
        .orEmpty()

@Composable
private fun ToolReportActionsMenu(
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onDownloadPdf: () -> Unit,
    onDelete: () -> Unit,
    buttonSize: androidx.compose.ui.unit.Dp = 34.dp
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { menuExpanded = true },
            modifier = Modifier.size(buttonSize)
        ) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = "More actions",
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                modifier = Modifier.size(18.dp)
            )
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            modifier = Modifier.background(MaterialTheme.colorScheme.surface)
        ) {
            DropdownMenuItem(
                text = { Text("Copy") },
                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp)) },
                onClick = { menuExpanded = false; onCopy() }
            )
            DropdownMenuItem(
                text = { Text("Share") },
                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp)) },
                onClick = { menuExpanded = false; onShare() }
            )
            DropdownMenuItem(
                text = { Text("Download PDF") },
                leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp)) },
                onClick = { menuExpanded = false; onDownloadPdf() }
            )
            DropdownMenuItem(
                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) },
                onClick = { menuExpanded = false; onDelete() }
            )
        }
    }
}

@Composable
private fun ToolHistoryGridCard(
    report: com.fasaldrishti.app.data.local.ToolReportRecord,
    onClick: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onDownloadPdf: () -> Unit,
    onDelete: () -> Unit
) {
    val (icon, tint) = toolVisualStyle(report.toolType)
    val preview = remember(report.fullContent) { extractToolPreview(report.fullContent) }
    val timeLabel = remember(report.timestamp) {
        com.fasaldrishti.app.ui.components.formatSavedTimestamp(report.timestamp)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = com.fasaldrishti.app.ui.theme.glassCardColors(),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(tint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(19.dp)
                    )
                }
                ToolReportActionsMenu(
                    onCopy = onCopy,
                    onShare = onShare,
                    onDownloadPdf = onDownloadPdf,
                    onDelete = onDelete,
                    buttonSize = 28.dp
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = tint.copy(alpha = 0.14f)
            ) {
                Text(
                    text = report.toolType.chipLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = tint,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    ),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = report.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    lineHeight = 17.sp
                ),
                maxLines = 2,
                minLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = preview.ifBlank { report.subtitle },
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                ),
                maxLines = 2,
                minLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = timeLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    fontSize = 10.sp
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ToolHistoryCard(
    report: com.fasaldrishti.app.data.local.ToolReportRecord,
    onClick: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onDownloadPdf: () -> Unit,
    onDelete: () -> Unit
) {
    val (icon, tint) = toolVisualStyle(report.toolType)
    val preview = remember(report.fullContent) { extractToolPreview(report.fullContent) }
    val timeLabel = remember(report.timestamp) {
        com.fasaldrishti.app.ui.components.formatSavedTimestamp(report.timestamp)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = com.fasaldrishti.app.ui.theme.glassCardColors(),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = tint.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = report.toolType.chipLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tint,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            ),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                            fontSize = 10.sp
                        )
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = report.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                if (preview.isNotBlank()) {
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                            fontSize = 11.5.sp
                        ),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
            ToolReportActionsMenu(
                onCopy = onCopy,
                onShare = onShare,
                onDownloadPdf = onDownloadPdf,
                onDelete = onDelete
            )
        }
    }
}
