package com.fasaldrishti.app.ui.screens.tools

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.fasaldrishti.app.FasalDrishtiApp
import com.fasaldrishti.app.data.remote.SmartAiHelper
import com.fasaldrishti.app.ui.theme.EmeraldPrimary
import com.fasaldrishti.app.ui.theme.SolarGold
import com.fasaldrishti.app.ui.theme.glassBorder
import com.fasaldrishti.app.ui.theme.glassCardColors
import com.fasaldrishti.app.ui.theme.glassTopBarContainerColor
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicineScannerScreen(
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as? FasalDrishtiApp
    val scope = rememberCoroutineScope()

    val toolHistoryManager = remember(context) { com.fasaldrishti.app.data.local.LocalToolHistoryManager(context) }

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var isScanning by remember { mutableStateOf(false) }
    var activeRequestId by remember { mutableIntStateOf(0) }
    var resultText by remember { mutableStateOf<String?>(null) }
    var savedMedId by remember { mutableStateOf<String?>(null) }
    var savedMedTitle by remember { mutableStateOf("Medicine Label Analysis") }
    var savedMedSubtitle by remember { mutableStateOf("") }
    var savedMedTimestamp by remember { mutableLongStateOf(0L) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var scanLang by remember {
        mutableStateOf(
            app?.languageManager?.diagnosisLanguage?.value
                ?: com.fasaldrishti.app.data.local.AppLanguage.ENGLISH
        )
    }

    fun analyzeUri(uri: Uri, cleanupFile: File? = null) {
        val reqId = ++activeRequestId
        selectedUri = uri
        errorText = null
        resultText = null
        if (app == null) {
            cleanupFile?.delete()
            errorText = "App context unavailable."
            return
        }
        isScanning = true
        scope.launch {
            var tempFile: File? = null
            try {
                tempFile = File.createTempFile("med_label_", ".jpg", context.cacheDir)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    tempFile.outputStream().use { output -> input.copyTo(output) }
                } ?: throw Exception("Could not open selected image.")
                val prompt = """
                    Examine this agricultural pesticide/fungicide/fertilizer bottle or packet photo.
                    Identify the product label carefully and give a clear, farmer-friendly summary in bullet points:
                    • Product & Active Salt Name
                    • Category (Fungicide / Insecticide / Herbicide / Micronutrient)
                    • Target Crops & Diseases
                    • 15-Liter Knapsack Tank Dose & Per-Acre Dose
                    • Safety Warning & Pre-Harvest Interval (PHI)
                    If the photo is NOT a medicine/pesticide/fertilizer label, say so clearly and ask the user to retake the label photo.
                """.trimIndent()
                val lang = scanLang.englishName
                val res = SmartAiHelper.ask(
                    app = app,
                    contextTitle = "Agricultural Medicine Label Scanner",
                    prompt = prompt,
                    language = lang,
                    imageFile = tempFile,
                    useRawVisionPrompt = true
                )
                if (reqId == activeRequestId) {
                    if (res.isSuccess) {
                        val content = res.getOrNull()
                        if (!content.isNullOrBlank()) {
                            val firstLine = content.lineSequence()
                                .map { it.replace("**", "").replace("*", "").replace("#", "").trimStart('•', '-', ' ').trim() }
                                .firstOrNull { it.length in 4..48 }
                                ?: "Medicine Label Analysis"
                            val saved = toolHistoryManager.saveReport(
                                toolType = com.fasaldrishti.app.data.local.ToolReportType.MEDICINE_SCANNER,
                                title = firstLine,
                                subtitle = "Language: $lang • Bottle Label Scan",
                                fullContent = content,
                                language = lang
                            )
                            resultText = saved.fullContent
                            savedMedId = saved.id
                            savedMedTitle = saved.title
                            savedMedSubtitle = saved.subtitle
                            savedMedTimestamp = saved.timestamp
                        }
                    } else {
                        errorText = "Could not analyze label right now. Please check your internet and try again."
                    }
                }
            } catch (e: Exception) {
                if (reqId == activeRequestId) {
                    errorText = e.localizedMessage ?: "Failed to read image"
                }
            } finally {
                tempFile?.delete()
                cleanupFile?.delete()
                if (reqId == activeRequestId) {
                    isScanning = false
                }
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) analyzeUri(uri)
    }

    // Full-resolution camera capture using FileProvider URI so small label text stays sharp
    val fullResCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFile
        pendingCameraFile = null
        if (success && file != null && file.exists()) {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            analyzeUri(contentUri, cleanupFile = file)
        } else {
            file?.delete()
        }
    }

    fun launchFullResCamera() {
        try {
            val file = File.createTempFile("med_cam_", ".jpg", context.cacheDir)
            pendingCameraFile = file
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            fullResCameraLauncher.launch(contentUri)
        } catch (e: Exception) {
            pendingCameraFile?.delete()
            pendingCameraFile = null
            errorText = e.localizedMessage ?: "Unable to launch camera"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Medicine Scanner",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Row(
                        modifier = Modifier.padding(end = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        com.fasaldrishti.app.ui.components.ToolHistoryTopBarButton(
                            toolType = com.fasaldrishti.app.data.local.ToolReportType.MEDICINE_SCANNER
                        )
                        com.fasaldrishti.app.ui.components.AiLanguagePickerButton(
                            selectedLanguage = scanLang,
                            onLanguageSelected = { newLang ->
                                val prev = scanLang
                                scanLang = newLang
                                val existing = resultText
                                if (app != null && newLang != prev && !existing.isNullOrBlank() && !isScanning) {
                                    val reqId = ++activeRequestId
                                    isScanning = true
                                    scope.launch {
                                        val trPrompt = "Translate this agricultural medicine bottle analysis strictly into ${newLang.englishName} only (keep bullets concise, preserve doses):\n\n$existing"
                                        val res = SmartAiHelper.ask(
                                            app = app,
                                            contextTitle = "Translate Medicine Analysis",
                                            prompt = trPrompt,
                                            language = newLang.englishName
                                        )
                                        if (reqId == activeRequestId) {
                                            val translated = res.getOrNull()
                                            if (!translated.isNullOrBlank()) {
                                                resultText = translated
                                                savedMedId?.let { id ->
                                                    toolHistoryManager.updateLatestContent(id, translated, newLang.englishName)
                                                }
                                            } else {
                                                android.widget.Toast.makeText(
                                                    context,
                                                    res.exceptionOrNull()?.message ?: "Translation unavailable right now.",
                                                    android.widget.Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                            isScanning = false
                                        }
                                    }
                                }
                            }
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = glassTopBarContainerColor())
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = glassCardColors(),
                border = glassBorder(BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Medication, contentDescription = null, tint = EmeraldPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Scan Any Pesticide / Fertilizer Label", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                    Text(
                        text = "Capture a crisp full-resolution photo of the bottle or packet front label. AI identifies the salt name, 15L tank dosage, safe crops, and safety precautions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { launchFullResCamera() },
                            enabled = !isScanning,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldPrimary,
                                contentColor = Color.Black
                            )
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Camera", maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { galleryLauncher.launch("image/*") },
                            enabled = !isScanning,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Gallery", maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            selectedUri?.let { uri ->
                AsyncImage(
                    model = uri,
                    contentDescription = "Medicine label",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
            }

            if (isScanning) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = glassCardColors()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            com.fasaldrishti.app.ui.components.FasalLottie(
                                rawRes = com.fasaldrishti.app.R.raw.medicine_scanning,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Reading label & checking safe dosage...", fontWeight = FontWeight.Medium, fontSize = 13.sp)
                        }
                        com.fasaldrishti.app.ui.components.ShimmerBox(modifier = Modifier.fillMaxWidth(0.9f).height(14.dp))
                        com.fasaldrishti.app.ui.components.ShimmerBox(modifier = Modifier.fillMaxWidth(0.75f).height(14.dp))
                        com.fasaldrishti.app.ui.components.ShimmerBox(modifier = Modifier.fillMaxWidth(0.6f).height(14.dp))
                    }
                }
            }

            errorText?.let { err ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = err,
                        modifier = Modifier.padding(14.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontSize = 13.sp
                    )
                }
            }

            resultText?.let { text ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (savedMedTimestamp > 0L) {
                        Text(
                            text = com.fasaldrishti.app.ui.components.formatSavedTimestamp(savedMedTimestamp),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                fontSize = 10.5.sp
                            )
                        )
                    }
                    com.fasaldrishti.app.ui.components.CollapsibleAiResponseCard(
                        title = "Label Analysis & Dosage",
                        text = text,
                        initiallyExpanded = true,
                        accentColor = EmeraldPrimary
                    )
                    com.fasaldrishti.app.ui.components.ToolReportActionBar(
                        title = savedMedTitle,
                        subtitle = savedMedSubtitle,
                        badgeLabel = "Medicine Scanner",
                        content = text,
                        language = scanLang.englishName,
                        timestamp = savedMedTimestamp.takeIf { it > 0L } ?: System.currentTimeMillis()
                    )
                }
            }
        }
    }
}
