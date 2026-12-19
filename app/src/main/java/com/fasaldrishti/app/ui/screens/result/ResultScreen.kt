package com.fasaldrishti.app.ui.screens.result

import kotlinx.coroutines.launch

import com.fasaldrishti.app.ui.theme.glassAwareShadow

import android.content.Intent
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import coil.compose.AsyncImage
import com.fasaldrishti.app.data.local.AppLanguage
import com.fasaldrishti.app.ui.components.AccordionCard
import com.fasaldrishti.app.ui.components.ConfidenceRing
import com.fasaldrishti.app.ui.components.GradientButton
import com.fasaldrishti.app.ui.components.SeverityBadge
import com.fasaldrishti.app.ui.localization.LocalAppStrings
import com.fasaldrishti.app.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultScreen(
    scanId: String,
    viewModel: ResultViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToChat: (String) -> Unit,
    onScanAgain: () -> Unit,
    onNavigateToSettings: () -> Unit = {},
    onNavigateToReminders: () -> Unit = {},
    onSetSprayReminder: (cropName: String, diseaseName: String) -> Unit = { _, _ -> },
    scanSettingsManager: com.fasaldrishti.app.data.local.ScanSettingsManager? = null,
    networkMonitor: com.fasaldrishti.app.util.NetworkMonitor? = null
) {
    val context = LocalContext.current
    val app = context.applicationContext as? com.fasaldrishti.app.FasalDrishtiApp
    val settingsMgr = scanSettingsManager ?: app?.scanSettingsManager
    val netMon = networkMonitor ?: app?.networkMonitor

    val isOnlineVerificationEnabled by (settingsMgr?.isOnlineVerificationEnabled ?: kotlinx.coroutines.flow.MutableStateFlow(true)).collectAsState()
    val isConnected by (netMon?.isConnected ?: kotlinx.coroutines.flow.MutableStateFlow(true)).collectAsState()

    val uiState by viewModel.uiState.collectAsState()
    val strings = com.fasaldrishti.app.ui.localization.getAppStrings(uiState.currentLanguage)
    var showTranslateDialog by remember { mutableStateOf(false) }
    var showTooltip by remember { mutableStateOf(false) }
    var showSettingsDisabledDialog by remember { mutableStateOf(false) }
    var showOfflineNoticeDialog by remember { mutableStateOf(false) }
    var dotCount by remember { mutableIntStateOf(1) }
    val screenScope = rememberCoroutineScope()
    val spreadPrefs = remember(context) {
        context.getSharedPreferences("fasal_spread_risk_cache", android.content.Context.MODE_PRIVATE)
    }
    var spreadAdviceByScan by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var predictingRiskScanIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var scheduledSprayScanIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var spraySuccessInfo by remember { mutableStateOf<Pair<String, String>?>(null) }

    // Intercept system back gestures and back button to ensure clean return to Home
    androidx.activity.compose.BackHandler(onBack = onNavigateBack)

    LaunchedEffect(uiState.isTranslating) {
        if (uiState.isTranslating) {
            while (true) {
                kotlinx.coroutines.delay(350)
                dotCount = (dotCount % 3) + 1
            }
        }
    }

    LaunchedEffect(scanId) {
        viewModel.loadScanResult(scanId)
    }

    val scan = uiState.scanRecord
    val diseaseInfo = uiState.diseaseInfo
    var pdfShareStage by remember { mutableStateOf<String?>(null) } // null, "PREPARING", "READY"

    pdfShareStage?.let { stage ->
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { if (stage == "READY") pdfShareStage = null }
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                tonalElevation = 8.dp
            ) {
                androidx.compose.animation.AnimatedContent(
                    targetState = stage,
                    label = "pdf_share_stage"
                ) { currentStage ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (currentStage == "READY") {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldPrimary.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Complete!",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldPrimary
                                    )
                                )
                                Text(
                                    text = "Opening share window...",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                    )
                                )
                            }
                        } else {
                            CircularProgressIndicator(
                                color = EmeraldPrimary,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(34.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Preparing PDF...",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                )
                                Text(
                                    text = "Formatting prescription & dosage guide",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(scan?.isVerified) {
        if (scan != null && !scan.isVerified) {
            showTooltip = true
            kotlinx.coroutines.delay(2500)
            showTooltip = false
        }
    }

    val isUnrecognized = scan?.predictedClass == "Unrecognized_Disease"

    val isHindi = uiState.currentLanguage == AppLanguage.HINDI

    val effectiveDiseaseName = if (isUnrecognized) {
        strings.unrecognizedDiseaseTitle
    } else {
        uiState.translatedDossier?.diseaseName ?: (
            diseaseInfo?.diseaseHindi?.takeIf { isHindi && it.isNotBlank() } ?: scan?.diseaseName ?: ""
        )
    }
    val effectiveSymptoms = if (isUnrecognized) {
        strings.unrecognizedSymptoms
    } else {
        uiState.translatedDossier?.symptoms ?: (
            diseaseInfo?.symptomsHindi?.takeIf { isHindi && it.isNotBlank() }
                ?: scan?.symptoms?.ifBlank {
                    diseaseInfo?.symptoms ?: "Discolored lesions, leaf necrosis, or mold patches observed on leaf surfaces."
                } ?: "Discolored lesions, leaf necrosis, or mold patches observed on leaf surfaces."
        )
    }
    val rawTreatment = if (isUnrecognized) {
        strings.unrecognizedTreatment
    } else {
        uiState.translatedDossier?.treatment ?: (
            diseaseInfo?.treatmentHindi?.takeIf { isHindi && it.isNotBlank() }
                ?: if (scan?.isVerified == true) {
                    scan.treatment.ifBlank { diseaseInfo?.treatment ?: "Spray recommended copper-based or systemic fungicide (e.g. Mancozeb 75% WP @ 2.5g/L water)." }
                } else {
                    diseaseInfo?.treatment ?: scan?.treatment?.ifBlank {
                        "Spray recommended copper-based or systemic fungicide (e.g. Mancozeb 75% WP @ 2.5g/L water)."
                    } ?: "Spray recommended copper-based or systemic fungicide (e.g. Mancozeb 75% WP @ 2.5g/L water)."
                }
        )
    }

    val effectiveTreatment = if (rawTreatment.contains("[ORGANIC]")) {
        rawTreatment.substringBefore("[ORGANIC]").trim()
    } else {
        rawTreatment
    }

    val effectivePrevention = uiState.translatedDossier?.prevention ?: (
        if (rawTreatment.contains("[ORGANIC]")) {
            rawTreatment.substringAfter("[ORGANIC]").trim()
        } else {
            diseaseInfo?.prevention ?: "Spray 5% Neem oil extract, prune and destroy severely infected leaves, and maintain proper crop spacing."
        }
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Diagnosis Result",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    // 2nd Step Online Verification Icon (Only visible when not yet verified)
                    if (scan != null && !scan.isVerified) {
                        Box {
                            IconButton(
                                onClick = {
                                    if (!isOnlineVerificationEnabled) {
                                        showSettingsDisabledDialog = true
                                    } else if (!isConnected) {
                                        showOfflineNoticeDialog = true
                                    } else {
                                        viewModel.runOnlineVerification()
                                    }
                                }
                            ) {
                                if (uiState.isVerifying) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = EmeraldPrimary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.CloudSync,
                                        contentDescription = "2nd Step Online Verification",
                                        tint = EmeraldPrimary
                                    )
                                }
                            }

                            // Tooltip bubble floating overlay (independent popup window, does NOT squeeze TopAppBar title)
                            if (showTooltip) {
                                val density = LocalDensity.current
                                Popup(
                                    alignment = Alignment.TopCenter,
                                    offset = IntOffset(0, with(density) { 46.dp.roundToPx() }),
                                    onDismissRequest = { showTooltip = false },
                                    properties = PopupProperties(
                                        focusable = false,
                                        dismissOnBackPress = false,
                                        dismissOnClickOutside = true
                                    )
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.inverseSurface,
                                        shadowElevation = 8.dp,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                                    ) {
                                        Text(
                                            text = strings.secondVerificationTooltip,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = MaterialTheme.colorScheme.inverseOnSurface,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(4.dp))
                    }

                    // Compact Translate button (keeps TopAppBar title readable on narrow phones)
                    Surface(
                        onClick = { showTranslateDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        color = if (uiState.currentLanguage != AppLanguage.ENGLISH) EmeraldPrimary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (uiState.currentLanguage != AppLanguage.ENGLISH) EmeraldPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Translate,
                                contentDescription = "Translate",
                                tint = if (uiState.currentLanguage != AppLanguage.ENGLISH) EmeraldPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = uiState.currentLanguage.flag,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    IconButton(onClick = {
                        scan?.let {
                            val sendIntent = Intent().apply {
                                action = Intent.ACTION_SEND
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "Fasal Drishti Diagnosis Result:\nCondition: $effectiveDiseaseName\nSeverity: ${it.severity}\nConfidence: ${(it.confidence * 100).toInt()}%"
                                )
                                type = "text/plain"
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share Diagnosis"))
                        }
                    }) {
                        Icon(Icons.Default.Share, contentDescription = "Share", tint = EmeraldPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = com.fasaldrishti.app.ui.theme.glassTopBarContainerColor()
                )
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                shadowElevation = 16.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onScanAgain,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Rescan",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }

                    GradientButton(
                        text = strings.resultConsultAiDoctor,
                        onClick = { scan?.let { onNavigateToChat(effectiveDiseaseName) } },
                        modifier = Modifier
                            .weight(1.3f)
                            .height(52.dp),
                        icon = Icons.AutoMirrored.Filled.Chat
                    )
                }
            }
        }
    ) { innerPadding ->
        if (scan == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = EmeraldPrimary)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // 1. HERO LEAF IMAGE
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(290.dp)
                            .clip(RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp))
                    ) {
                        if (!scan.imageUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = scan.imageUrl,
                                contentDescription = scan.diseaseName,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(ObsidianVoid),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Eco,
                                    contentDescription = null,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(64.dp)
                                )
                            }
                        }

                        // Gradient Scrim Overlay
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.65f),
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.75f)
                                        )
                                    )
                                )
                        )
                    }
                }

                // AI TRANSLATION LOADING BANNER
                if (uiState.isTranslating) {
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = EmeraldPrimary.copy(alpha = 0.12f)),
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.5.dp,
                                    color = EmeraldPrimary
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = uiState.translationMessage ?: "Translating diagnosis...",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = EmeraldPrimary
                                    )
                                )
                            }
                        }
                    }
                }

                val isInvalidCrop = (scan.predictedClass == "Invalid_Crop" || scan.severity.equals("Invalid", ignoreCase = true)) && !isUnrecognized

                if (isInvalidCrop) {
                    // INVALID SUBJECT / NON-CROP GUIDANCE VIEW
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .glassAwareShadow(6.dp, RoundedCornerShape(26.dp)),
                            shape = RoundedCornerShape(26.dp),
                            colors = com.fasaldrishti.app.ui.theme.glassCardColors(),
                            border = BorderStroke(1.5.dp, CrimsonCoral.copy(alpha = 0.6f))
                        ) {
                            Column(modifier = Modifier.padding(22.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(CrimsonCoral.copy(alpha = 0.15f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.WarningAmber,
                                            contentDescription = null,
                                            tint = CrimsonCoral,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column {
                                        Text(
                                            text = "No Plant Leaf Detected",
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 17.sp,
                                                color = CrimsonCoral
                                            )
                                        )
                                        Text(
                                            text = "Low Confidence Match",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                                fontSize = 12.sp
                                            )
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                Text(
                                    text = "AI vision did not detect a recognized crop leaf with sufficient confidence (${(scan.confidence * 100).toInt()}%). The image may contain a non-crop object, person, animal, vehicle, or is blurry.",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                                        fontSize = 13.5.sp,
                                        lineHeight = 20.sp
                                    )
                                )
                            }
                        }
                    }

                    // PHOTOGRAPHY & SCANNING TIPS FOR FARMERS
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "💡 Photography Guidelines for Clear Scan",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldPrimary
                                    )
                                )

                                Row(verticalAlignment = Alignment.Top) {
                                    Text("🌿", fontSize = 16.sp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "Center the leaf inside the camera reticle box.",
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
                                    )
                                }

                                Row(verticalAlignment = Alignment.Top) {
                                    Text("☀️", fontSize = 16.sp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "Ensure bright daylight or turn on camera flash in dim light.",
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
                                    )
                                }

                                Row(verticalAlignment = Alignment.Top) {
                                    Text("🔍", fontSize = 16.sp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "Take close-up photos of visible spots or discoloration, avoid distant shots.",
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // 2. DIAGNOSTIC DOSSIER HEADER
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .glassAwareShadow(6.dp, RoundedCornerShape(26.dp)),
                            shape = RoundedCornerShape(26.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(22.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp)
                                ) {
                                    SeverityBadge(severity = scan.severity)
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = effectiveDiseaseName,
                                        style = MaterialTheme.typography.headlineMedium.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 20.sp,
                                            lineHeight = 25.sp
                                        ),
                                        maxLines = 3
                                    )
                                    Spacer(modifier = Modifier.height(5.dp))
                                    val formattedDate = remember(scan.timestamp) {
                                        java.text.SimpleDateFormat("dd MMM yyyy • hh:mm a", java.util.Locale.getDefault())
                                            .format(java.util.Date(scan.timestamp))
                                    }
                                    Text(
                                        text = formattedDate,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                            fontSize = 12.sp
                                        )
                                    )
                                }

                                ConfidenceRing(
                                    confidence = scan.confidence,
                                    size = 84.dp,
                                    strokeWidth = 8.dp
                                )
                            }
                        }
                    }

                    // 2.1 OFFLINE LEAF MODEL NOTICE (Only shown if scan was offline / unverified)
                    if (!scan.isVerified) {
                        item {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.50f),
                                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.WarningAmber,
                                            contentDescription = "Notice",
                                            tint = MaterialTheme.colorScheme.tertiary,
                                            modifier = Modifier.size(22.dp).padding(top = 1.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = strings.offlineLeafModelNotice,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                fontSize = 12.sp,
                                                lineHeight = 17.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    // Button for 2nd Online Multimodal Verification directly inside this alert
                                    Button(
                                        onClick = {
                                            if (!isOnlineVerificationEnabled) {
                                                showSettingsDisabledDialog = true
                                            } else if (!isConnected) {
                                                showOfflineNoticeDialog = true
                                            } else {
                                                viewModel.runOnlineVerification()
                                            }
                                        },
                                        enabled = !uiState.isVerifying,
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = EmeraldPrimary,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        if (uiState.isVerifying) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = Color.White
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Verifying with Online Multimodal AI...",
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.CloudSync,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "2nd Online Multimodal Verification",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // 2.2 VERIFIED SAFETY ADVISORY (Shown after 2nd Online Verification is successfully completed)
                        item {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                shape = RoundedCornerShape(18.dp),
                                color = EmeraldPrimary.copy(alpha = 0.12f),
                                border = BorderStroke(1.2.dp, EmeraldPrimary.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = "Verified Advisory",
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(22.dp).padding(top = 1.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = strings.professionalAdvisoryNotice,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // 4. ACTIONABLE ACCORDION DOSSIERS
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (scan.isVerified) EmeraldPrimary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                border = BorderStroke(
                                    1.dp,
                                    if (scan.isVerified) EmeraldPrimary.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (scan.isVerified) Icons.Default.Verified else Icons.Default.OfflineBolt,
                                        contentDescription = null,
                                        tint = if (scan.isVerified) EmeraldPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (scan.isVerified) {
                                            strings.verifiedRxBadge
                                        } else {
                                            strings.offlineRxBadge
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.5.sp,
                                            color = if (scan.isVerified) EmeraldPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                                        )
                                    )
                                }
                            }

                            AccordionCard(
                                title = strings.resultSymptoms,
                                icon = Icons.Default.Coronavirus,
                                content = effectiveSymptoms,
                                initiallyExpanded = true,
                                accentColor = CrimsonCoral
                            )

                            AccordionCard(
                                title = strings.resultChemicalTreatment,
                                icon = Icons.Default.Science,
                                content = effectiveTreatment,
                                initiallyExpanded = true,
                                accentColor = SolarGold
                            )

                            AccordionCard(
                                title = strings.resultOrganicSolution,
                                icon = Icons.Default.Shield,
                                content = effectivePrevention,
                                initiallyExpanded = false,
                                accentColor = EmeraldPrimary
                            )
                        }
                    }

                    // 2.9 AI SPREAD RISK PREDICTOR & AUTO SPRAY PLANNER
                    if (!scan.severity.equals("None", ignoreCase = true) && !scan.severity.equals("Invalid", ignoreCase = true)) {
                        item {
                            val weather by (app?.weatherManager?.weatherData ?: remember { kotlinx.coroutines.flow.MutableStateFlow(com.fasaldrishti.app.domain.model.WeatherData()) }).collectAsState()
                            val riskLevel = remember(weather.humidity, weather.rainProbability, scan.severity) {
                                var score = when {
                                    scan.severity.equals("Severe", ignoreCase = true) -> 3
                                    scan.severity.equals("High", ignoreCase = true) -> 2
                                    scan.severity.equals("Moderate", ignoreCase = true) -> 1
                                    else -> 0
                                }
                                if (weather.humidity >= 85) score += 2 else if (weather.humidity >= 70) score += 1
                                if (weather.rainProbability >= 60) score += 2 else if (weather.rainProbability >= 30) score += 1
                                when {
                                    score >= 4 -> "HIGH"
                                    score >= 2 -> "MEDIUM"
                                    else -> "LOW"
                                }
                            }
                            val riskColor = when (riskLevel) {
                                "HIGH" -> Color(0xFFEF4444)
                                "MEDIUM" -> SolarGold
                                else -> EmeraldPrimary
                            }
                            val activeLang = uiState.currentLanguage
                            val cacheKey = "${scan.id}_${activeLang.code}"
                            val spreadAdvice = spreadAdviceByScan[cacheKey]
                                ?: remember(cacheKey) { spreadPrefs.getString(cacheKey, null) }
                            val isPredictingRisk = cacheKey in predictingRiskScanIds

                            // If user switches language at top of ResultScreen and a report exists in another language,
                            // auto-translate/regenerate it so the report stays in sync with the selected language.
                            LaunchedEffect(cacheKey) {
                                if (spreadAdvice == null && app != null && cacheKey !in predictingRiskScanIds) {
                                    val cachedEnglish = spreadPrefs.getString("${scan.id}_en", null)
                                    val hasAnyCached = cachedEnglish != null || spreadPrefs.all.keys.any { it.startsWith("${scan.id}_") }
                                    if (hasAnyCached) {
                                        val sourceText = cachedEnglish ?: spreadPrefs.all.entries
                                            .firstOrNull { it.key.startsWith("${scan.id}_") }?.value as? String
                                        if (!sourceText.isNullOrBlank()) {
                                            predictingRiskScanIds = predictingRiskScanIds + cacheKey
                                            try {
                                                val trPrompt = "Translate this 5-day crop spread risk forecast strictly into ${activeLang.englishName} only (keep bullets concise, no extra commentary):\n\n$sourceText"
                                                val res = com.fasaldrishti.app.data.remote.SmartAiHelper.ask(
                                                    app = app,
                                                    contextTitle = "Translate Spread Risk",
                                                    prompt = trPrompt,
                                                    language = activeLang.englishName
                                                )
                                                val translated = res.getOrNull()
                                                if (!translated.isNullOrBlank()) {
                                                    spreadPrefs.edit().putString(cacheKey, translated).apply()
                                                    spreadAdviceByScan = spreadAdviceByScan + (cacheKey to translated)
                                                } else {
                                                    // Fallback so card is never blank after switching language
                                                    spreadAdviceByScan = spreadAdviceByScan + (cacheKey to sourceText)
                                                }
                                            } catch (_: Exception) {
                                                spreadAdviceByScan = spreadAdviceByScan + (cacheKey to sourceText)
                                            } finally {
                                                predictingRiskScanIds = predictingRiskScanIds - cacheKey
                                            }
                                        }
                                    }
                                }
                            }
                            val sprayScheduled = scan.id in scheduledSprayScanIds

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                shape = RoundedCornerShape(22.dp),
                                colors = com.fasaldrishti.app.ui.theme.glassCardColors(),
                                border = BorderStroke(1.dp, riskColor.copy(alpha = 0.4f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = strings.spreadRiskTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = riskColor.copy(alpha = 0.16f)
                                        ) {
                                            val riskBadgeText = when (riskLevel) {
                                                "HIGH" -> strings.riskHigh
                                                "MEDIUM" -> strings.riskMedium
                                                else -> strings.riskLow
                                            }
                                            Text(
                                                text = riskBadgeText,
                                                color = riskColor,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 11.sp,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${strings.weatherHumidityLabel} ${weather.humidity}% • ${strings.weatherRainLabel} ${weather.rainProbability}% • ${strings.weatherWindLabel} ${weather.windSpeed} km/h — ${weather.sprayAdvisory}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                                    )
                                    if (isPredictingRisk) {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            com.fasaldrishti.app.ui.components.ShimmerBox(
                                                modifier = Modifier.fillMaxWidth(0.92f).height(13.dp)
                                            )
                                            com.fasaldrishti.app.ui.components.ShimmerBox(
                                                modifier = Modifier.fillMaxWidth(0.76f).height(13.dp)
                                            )
                                            com.fasaldrishti.app.ui.components.ShimmerBox(
                                                modifier = Modifier.fillMaxWidth(0.58f).height(13.dp)
                                            )
                                        }
                                    } else if (!spreadAdvice.isNullOrBlank()) {
                                        com.fasaldrishti.app.ui.components.CollapsibleAiResponseCard(
                                            title = strings.spreadRiskReportTitle,
                                            text = spreadAdvice,
                                            initiallyExpanded = false,
                                            accentColor = riskColor
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                if (app != null && !isPredictingRisk) {
                                                    predictingRiskScanIds = predictingRiskScanIds + cacheKey
                                                    screenScope.launch {
                                                        runCatching { app.weatherManager.refreshWeather() }
                                                        val freshWeather = app.weatherManager.weatherData.value
                                                        val targetLang = activeLang.englishName
                                                        val prompt = "Respond strictly in $targetLang only (no Hindi/Hinglish words if English is selected). For ${scan.cropName} with $effectiveDiseaseName (severity ${scan.severity}), humidity ${freshWeather.humidity}%, rain chance ${freshWeather.rainProbability}%, wind ${freshWeather.windSpeed} km/h: give a concise 3-bullet spread risk forecast and immediate preventive steps for the next 5 days."
                                                        val res = com.fasaldrishti.app.data.remote.SmartAiHelper.ask(
                                                            app = app,
                                                            contextTitle = "Spread Risk: $effectiveDiseaseName",
                                                            prompt = prompt,
                                                            language = targetLang
                                                        )
                                                        val output = res.getOrNull()
                                                        if (!output.isNullOrBlank()) {
                                                            spreadPrefs.edit().putString(cacheKey, output).apply()
                                                            spreadAdviceByScan = spreadAdviceByScan + (cacheKey to output)
                                                        } else {
                                                            spreadAdviceByScan = spreadAdviceByScan + (cacheKey to "Unable to fetch live AI forecast right now.")
                                                        }
                                                        predictingRiskScanIds = predictingRiskScanIds - cacheKey
                                                    }
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(12.dp),
                                            enabled = !isPredictingRisk,
                                            contentPadding = PaddingValues(horizontal = 8.dp)
                                        ) {
                                            if (isPredictingRisk) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp,
                                                    color = EmeraldPrimary
                                                )
                                            } else {
                                                Text(
                                                    text = if (!spreadAdvice.isNullOrBlank()) "Regenerate" else strings.fiveDayRiskBtn,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                        Button(
                                            onClick = {
                                                if (app != null && !sprayScheduled) {
                                                    scheduledSprayScanIds = scheduledSprayScanIds + scan.id
                                                    screenScope.launch {
                                                        runCatching { app.weatherManager.refreshWeather() }
                                                        val freshWeather = app.weatherManager.weatherData.value
                                                        val offsetHours = if (freshWeather.sprayStatus == com.fasaldrishti.app.domain.model.SprayStatus.SAFE) 2L else 24L
                                                        val due = System.currentTimeMillis() + offsetHours * 3600_000L
                                                        val reminder = com.fasaldrishti.app.domain.model.FarmReminder(
                                                            id = java.util.UUID.randomUUID().toString(),
                                                            userId = app.supabaseManager.currentUser.value?.id ?: "",
                                                            cropName = scan.cropName,
                                                            diseaseName = effectiveDiseaseName,
                                                            reminderType = com.fasaldrishti.app.domain.model.ReminderType.SPRAY,
                                                            titleEn = "Smart Spray: ${scan.cropName}",
                                                            messageEn = "Treat $effectiveDiseaseName. Weather: Humidity ${freshWeather.humidity}%, Wind ${freshWeather.windSpeed} km/h, Rain ${freshWeather.rainProbability}%.",
                                                            dueDate = due
                                                        )
                                                        app.reminderRepository.saveReminder(reminder)
                                                        val whenStr = java.text.SimpleDateFormat("dd MMM, hh:mm a", java.util.Locale.getDefault())
                                                            .format(java.util.Date(due))
                                                        spraySuccessInfo = scan.cropName to whenStr
                                                    }
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                                        ) {
                                            Text(
                                                text = if (sprayScheduled) "${strings.scheduledLabel} ✓" else strings.autoSprayPlanBtn,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.Black,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 3.5 ONE-TAP PDF PRESCRIPTION & WHATSAPP SHARE CARD
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .clickable(enabled = pdfShareStage == null) {
                                    pdfShareStage = "PREPARING"
                                    screenScope.launch {
                                        val pdfFile = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                            com.fasaldrishti.app.util.PdfPrescriptionGenerator.generatePrescriptionPdf(
                                                context = context,
                                                scan = scan,
                                                customDiseaseName = effectiveDiseaseName,
                                                customSymptoms = effectiveSymptoms,
                                                customTreatment = effectiveTreatment,
                                                customPrevention = effectivePrevention,
                                                languageCode = if (uiState.currentLanguage != AppLanguage.ENGLISH) {
                                                    uiState.currentLanguage.code
                                                } else {
                                                    app?.languageManager?.pdfLanguage?.value?.code ?: "en"
                                                }
                                            )
                                        }
                                        if (pdfFile != null) {
                                            pdfShareStage = "READY"
                                            kotlinx.coroutines.delay(380)
                                            pdfShareStage = null
                                            com.fasaldrishti.app.util.PdfPrescriptionGenerator.sharePrescription(context, pdfFile)
                                        } else {
                                            pdfShareStage = null
                                            android.widget.Toast.makeText(context, "Failed to generate PDF", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                            shape = RoundedCornerShape(22.dp),
                            colors = com.fasaldrishti.app.ui.theme.glassCardColors(),
                            border = BorderStroke(1.2.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                            elevation = com.fasaldrishti.app.ui.theme.glassCardElevation(defaultElevation = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(EmeraldPrimary.copy(alpha = 0.15f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PictureAsPdf,
                                            contentDescription = null,
                                            tint = EmeraldPrimary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column {
                                        Text(
                                            text = strings.downloadPdfTitle,
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        )
                                        Text(
                                            text = strings.downloadPdfSubtitle,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                                fontSize = 12.sp
                                            )
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = EmeraldPrimary
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Share,
                                            contentDescription = null,
                                            tint = Color.Black,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = strings.shareBtn,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = Color.Black,
                                                fontSize = 12.sp
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 3B. SET SPRAY / INSPECTION REMINDER CARD
                    item {
                        var reminderScheduled by remember { mutableStateOf(false) }
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .clickable {
                                    if (!reminderScheduled) {
                                        val isHealthy = scan.severity.equals("none", ignoreCase = true) || scan.diseaseName.contains("healthy", ignoreCase = true)
                                        onSetSprayReminder(
                                            scan.cropName.ifBlank { "Crop" },
                                            if (isHealthy) "Healthy Crop" else effectiveDiseaseName
                                        )
                                        reminderScheduled = true
                                        android.widget.Toast.makeText(context, "⏰ Reminder added to Farm Reminders!", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                },
                            shape = RoundedCornerShape(22.dp),
                            colors = com.fasaldrishti.app.ui.theme.glassCardColors(),
                            border = BorderStroke(1.2.dp, if (reminderScheduled) EmeraldPrimary else Color(0xFF0284C7).copy(alpha = 0.5f)),
                            elevation = com.fasaldrishti.app.ui.theme.glassCardElevation(defaultElevation = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (reminderScheduled) EmeraldPrimary.copy(alpha = 0.15f) else Color(0xFF0284C7).copy(alpha = 0.15f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (reminderScheduled) Icons.Default.CheckCircle else Icons.Default.NotificationsActive,
                                            contentDescription = null,
                                            tint = if (reminderScheduled) EmeraldPrimary else Color(0xFF0284C7),
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column {
                                        Text(
                                            text = if (reminderScheduled) "${strings.sprayReminderScheduledTitle} ✅" else strings.sprayReminderTitle,
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (reminderScheduled) strings.sprayReminderScheduledSubtitle else strings.sprayReminderSubtitle,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                                fontSize = 12.sp
                                            ),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (reminderScheduled) EmeraldPrimary.copy(alpha = 0.16f) else Color(0xFF0284C7)
                                ) {
                                    Text(
                                        text = if (reminderScheduled) strings.scheduledLabel else strings.setAlertBtn,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = if (reminderScheduled) EmeraldPrimary else Color.White,
                                            fontSize = 12.sp
                                        ),
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }

                }
            }
        }
    }

    // AUTO SPRAY PLAN SUCCESS POPUP
    spraySuccessInfo?.let { (cropName, scheduledTime) ->
        AlertDialog(
            onDismissRequest = { spraySuccessInfo = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = EmeraldPrimary
                    )
                    Text("Spray Plan Scheduled", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Text(
                    text = "A smart spray reminder for $cropName has been saved for $scheduledTime.\n\nYou can pause, snooze (+1d), mark done, or delete it anytime inside Farm Reminders.",
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        spraySuccessInfo = null
                        onNavigateToReminders()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text("Open Reminders", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { spraySuccessInfo = null }) {
                    Text("Close")
                }
            }
        )
    }

    // 5. TRANSLATION LANGUAGE SELECTION MODAL DIALOG
    if (showTranslateDialog) {
        Dialog(
            onDismissRequest = { showTranslateDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .fillMaxHeight(0.78f),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
                border = BorderStroke(1.5.dp, EmeraldPrimary.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(22.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Translate,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Translate Diagnosis",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 18.sp
                                    )
                                )
                                Text(
                                    text = "AI Translation for Indian Languages",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                        fontSize = 11.5.sp
                                    )
                                )
                            }
                        }

                        IconButton(
                            onClick = { showTranslateDialog = false },
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(AppLanguage.entries.toTypedArray()) { lang ->
                            val isSelected = uiState.currentLanguage == lang
                            Surface(
                                onClick = {
                                    viewModel.translateTo(lang)
                                    showTranslateDialog = false
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) EmeraldPrimary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = lang.flag,
                                            fontSize = 22.sp
                                        )
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Column {
                                            Text(
                                                text = lang.nativeName,
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                    fontSize = 16.sp,
                                                    color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.onSurface
                                                )
                                            )
                                            Text(
                                                text = if (lang == AppLanguage.ENGLISH) "Original (Default)" else lang.englishName,
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                                    fontSize = 12.sp
                                                )
                                            )
                                        }
                                    }

                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(EmeraldPrimary),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "Selected",
                                                tint = Color.Black,
                                                modifier = Modifier.size(16.dp)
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

    // FULL-SCREEN GLASSMORPHIC TRANSLATION OVERLAY WITH BLUR / FROSTED EFFECT
    AnimatedVisibility(
        visible = uiState.isTranslating,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.68f))
                .clickable(enabled = false) { /* Block touches */ },
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .clip(RoundedCornerShape(28.dp))
                    .glassAwareShadow(20.dp, RoundedCornerShape(28.dp), spotColor = EmeraldPrimary),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                ),
                border = BorderStroke(1.5.dp, EmeraldPrimary.copy(alpha = 0.75f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .glassAwareShadow(12.dp, CircleShape, spotColor = EmeraldPrimary)
                            .clip(CircleShape)
                            .background(
                                brush = Brush.radialGradient(listOf(EmeraldPrimary, EmeraldDark))
                            )
                            .border(2.5.dp, Color.White.copy(alpha = 0.8f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(76.dp),
                            color = Color.White,
                            strokeWidth = 3.dp
                        )
                        Icon(
                            imageVector = Icons.Default.Translate,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "Translating",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 20.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        )
                        Text(
                            text = ".".repeat(dotCount),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 20.sp,
                                color = EmeraldPrimary
                            ),
                            modifier = Modifier.width(30.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Converting pathology diagnosis, spray dosages & remedies into ${uiState.currentLanguage.nativeName} (${uiState.currentLanguage.englishName})...",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp
                        ),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }
    }

    // Dialog 1: Keep Verified Diagnosis
        if (uiState.showKeepDialog && uiState.pendingVerifiedRecord != null) {
            AlertDialog(
                onDismissRequest = { viewModel.dismissKeepDialog() },
                containerColor = MaterialTheme.colorScheme.surface,
                title = {
                    Text(
                        text = strings.verifiedKeepTitle,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column {
                        Text(
                            text = "${strings.verifiedKeepDesc}\n\n• Crop: ${uiState.pendingVerifiedRecord?.cropName}\n• Disease: ${uiState.pendingVerifiedRecord?.diseaseName}\n• Confidence: ${((uiState.pendingVerifiedRecord?.confidence ?: 0f) * 100).toInt()}%",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.keepVerifiedRecord() },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Text(strings.btnKeep)
                    }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = { viewModel.dismissKeepDialog() }
                    ) {
                        Text(strings.btnCancel)
                    }
                }
            )
        }

        // Dialog 2: Settings Disabled Dialog
        if (showSettingsDisabledDialog) {
            AlertDialog(
                onDismissRequest = { showSettingsDisabledDialog = false },
                containerColor = MaterialTheme.colorScheme.surface,
                title = {
                    Text(
                        text = strings.verificationDisabledTitle,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = strings.verificationDisabledDesc,
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showSettingsDisabledDialog = false
                            onNavigateToSettings()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Text(strings.btnGoToSettings)
                    }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = { showSettingsDisabledDialog = false }
                    ) {
                        Text(strings.btnClose)
                    }
                }
            )
        }

        // Dialog 3: Offline Notice Dialog
        if (showOfflineNoticeDialog) {
            AlertDialog(
                onDismissRequest = { showOfflineNoticeDialog = false },
                containerColor = MaterialTheme.colorScheme.surface,
                title = {
                    Text(
                        text = strings.offlineNoticeTitle,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = strings.offlineNoticeDesc,
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { showOfflineNoticeDialog = false },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Text(strings.btnClose)
                    }
                }
            )
        }

        // Dialog 4: Verification Failure Notice
        if (uiState.verificationError != null) {
            AlertDialog(
                onDismissRequest = { viewModel.clearVerificationError() },
                containerColor = MaterialTheme.colorScheme.surface,
                title = {
                    Text(
                        text = "Verification Notice",
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = uiState.verificationError ?: "Could not complete online verification. Please try again.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.clearVerificationError() },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Text(strings.btnClose)
                    }
                }
            )
        }
    }
}

