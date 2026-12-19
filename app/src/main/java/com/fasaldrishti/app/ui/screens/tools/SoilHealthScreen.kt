package com.fasaldrishti.app.ui.screens.tools

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fasaldrishti.app.data.remote.GeminiClient
import com.fasaldrishti.app.ui.theme.*
import kotlinx.coroutines.launch

import androidx.compose.ui.platform.LocalContext
import com.fasaldrishti.app.FasalDrishtiApp
import java.util.Locale

data class SoilTypeOption(
    val id: String,
    val name: String,
    val regionDesc: String,
    val defaultPh: Float,
    val bestCrops: List<String>
)

data class SoilAnalysisResult(
    val fertilityScore: String,
    val phStatus: String,
    val recommendedCrops: List<String>,
    val soilHealthTips: List<String>,
    val rawAiInsight: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoilHealthScreen(
    onNavigateBack: () -> Unit,
    onNavigateToChat: (String) -> Unit = {},
    geminiClient: GeminiClient? = null
) {
    val context = LocalContext.current
    val effectiveGeminiClient = remember(geminiClient) {
        geminiClient ?: (context.applicationContext as? FasalDrishtiApp)?.geminiClient ?: GeminiClient()
    }
    val coroutineScope = rememberCoroutineScope()

    val soilTypes = remember {
        listOf(
            SoilTypeOption("alluvial", "Alluvial Soil", "Indo-Gangetic Plains & River Basins", 6.8f, listOf("Wheat", "Paddy", "Sugarcane", "Mustard")),
            SoilTypeOption("black", "Black / Regur Soil", "Deccan Plateau (Cotton & Soybean)", 7.5f, listOf("Cotton", "Soybean", "Wheat", "Gram")),
            SoilTypeOption("red", "Red & Loamy Soil", "Southern & Eastern Tracts (Pulses & Oilseeds)", 6.2f, listOf("Groundnut", "Pulses", "Millets", "Tobacco")),
            SoilTypeOption("sandy", "Sandy Loam Soil", "Semi-Arid & Riverine Beds (Vegetables & Melons)", 6.5f, listOf("Potato", "Tomato", "Melons", "Maize")),
            SoilTypeOption("clay", "Clay Loam Soil", "Deltaic & Lowland Regions (Paddy & Jute)", 7.0f, listOf("Paddy", "Wheat", "Jute", "Mustard"))
        )
    }

    val appInstance = context.applicationContext as? FasalDrishtiApp
    val toolHistoryManager = remember(context) { com.fasaldrishti.app.data.local.LocalToolHistoryManager(context) }

    var reportLang by remember {
        mutableStateOf(
            appInstance?.languageManager?.diagnosisLanguage?.value
                ?: com.fasaldrishti.app.data.local.AppLanguage.ENGLISH
        )
    }
    var isTranslatingReport by remember { mutableStateOf(false) }
    var translatedInsight by remember { mutableStateOf<String?>(null) }
    var translatedFertility by remember { mutableStateOf<String?>(null) }
    var translatedPh by remember { mutableStateOf<String?>(null) }
    var translatedCrops by remember { mutableStateOf<List<String>?>(null) }
    var translatedTips by remember { mutableStateOf<List<String>?>(null) }

    var selectedSoil by remember { mutableStateOf(soilTypes[0]) }
    var nitrogenLevel by remember { mutableFloatStateOf(280f) } // kg/ha
    var phosphorusLevel by remember { mutableFloatStateOf(22f) } // kg/ha
    var potassiumLevel by remember { mutableFloatStateOf(180f) } // kg/ha
    var phLevel by remember { mutableFloatStateOf(selectedSoil.defaultPh) }

    var isAnalyzing by remember { mutableStateOf(false) }
    var soilSavedId by remember { mutableStateOf<String?>(null) }
    var soilSavedTimestamp by remember { mutableLongStateOf(0L) }
    var analysisResult by remember { mutableStateOf<SoilAnalysisResult?>(null) }

    fun runAnalysis() {
        isAnalyzing = true
        coroutineScope.launch {
            try {
                val prompt = """
                    Analyze soil test health parameters for an Indian farm:
                    Soil Type: ${selectedSoil.name}
                    Available Nitrogen (N): ${nitrogenLevel.toInt()} kg/ha
                    Available Phosphorus (P): ${phosphorusLevel.toInt()} kg/ha
                    Available Potassium (K): ${potassiumLevel.toInt()} kg/ha
                    Soil pH: ${String.format(Locale.US, "%.1f", phLevel)}
                    
                    Provide short, direct agricultural advisory for the farmer:
                    1. Soil fertility condition (Good/Medium/Deficient)
                    2. Top 3 most profitable and suitable crops
                    3. Specific organic and chemical soil correction advice (Gypsum/Lime/FYM)
                """.trimIndent()

                val app = context.applicationContext as? FasalDrishtiApp
                val aiResponse =
                    effectiveGeminiClient.getAgronomyAdvice(
                        primaryClass = "Soil Test: ${selectedSoil.name}",
                        confidence = 0.95f,
                        query = prompt,
                        language = "English"
                    ).getOrNull()?.takeIf { it.isNotBlank() }
                        ?: app?.groqClient?.getAgronomyAdvice(
                            primaryClass = "Soil Test: ${selectedSoil.name}",
                            confidence = 0.95f,
                            query = prompt,
                            language = "English"
                        )?.getOrNull()?.takeIf { it.isNotBlank() }
                        ?: app?.cloudflareAiClient?.getAgronomyAdvice(
                            primaryClass = "Soil Test: ${selectedSoil.name}",
                            confidence = 0.95f,
                            query = prompt,
                            language = "English"
                        )?.getOrNull()?.takeIf { it.isNotBlank() }
                        ?: app?.nvidiaClient?.getAgronomyAdvice(
                            primaryClass = "Soil Test: ${selectedSoil.name}",
                            confidence = 0.95f,
                            query = prompt,
                            language = "English"
                        )?.getOrNull()
                        ?: ""

                val phDesc = when {
                    phLevel < 6.0f -> "Acidic (Apply Agricultural Lime)"
                    phLevel > 7.8f -> "Alkaline / Saline (Apply Gypsum)"
                    else -> "Optimal Neutral (Highly Fertile)"
                }

                val fertility = when {
                    nitrogenLevel < 200 || phosphorusLevel < 12 || potassiumLevel < 120 -> "Moderate to Low (Nutrient Deficiency)"
                    else -> "High Fertility (Optimal Nutrient Level)"
                }

                val tips = mutableListOf<String>()
                if (phLevel < 6.2f) tips.add("Add Agricultural Lime @ 200 kg/acre to neutralize soil acidity.")
                if (phLevel > 7.8f) tips.add("Apply Gypsum @ 300 kg/acre and green manure (Dhaincha) to reduce alkalinity.")
                if (nitrogenLevel < 280f) tips.add("Incorporate Vermicompost / Well-rotted FYM @ 2 tons/acre.")
                tips.add("Apply biofertilizers (Azotobacter & PSB culture) during seed treatment.")

                val newResult = SoilAnalysisResult(
                    fertilityScore = fertility,
                    phStatus = phDesc,
                    recommendedCrops = selectedSoil.bestCrops,
                    soilHealthTips = tips,
                    rawAiInsight = aiResponse.ifBlank { "According to the soil analysis, this land has excellent structural fertility for cereal and pulse cultivation. Maintain balanced phosphorus and organic matter levels." }
                )
                analysisResult = newResult
                translatedInsight = null
                translatedFertility = null
                translatedPh = null
                translatedCrops = null
                translatedTips = null
                val extra = org.json.JSONObject().apply {
                    put("soilId", selectedSoil.id)
                    put("soilName", selectedSoil.name)
                    put("n", nitrogenLevel.toDouble())
                    put("p", phosphorusLevel.toDouble())
                    put("k", potassiumLevel.toDouble())
                    put("ph", phLevel.toDouble())
                    put("fertility", fertility)
                    put("phStatus", phDesc)
                    put("crops", org.json.JSONArray(selectedSoil.bestCrops))
                    put("tips", org.json.JSONArray(tips))
                }.toString()
                val saved = toolHistoryManager.saveReport(
                    toolType = com.fasaldrishti.app.data.local.ToolReportType.SOIL_HEALTH,
                    title = "${selectedSoil.name} Analysis",
                    subtitle = "N:${nitrogenLevel.toInt()} • P:${phosphorusLevel.toInt()} • K:${potassiumLevel.toInt()} • pH ${String.format(Locale.US, "%.1f", phLevel)}",
                    fullContent = newResult.rawAiInsight,
                    language = "English",
                    extraJson = extra
                )
                soilSavedId = saved.id
                soilSavedTimestamp = saved.timestamp
            } catch (_: Exception) {
                analysisResult = SoilAnalysisResult(
                    fertilityScore = "Optimal to Medium",
                    phStatus = "Normal Neutral (6.8 pH)",
                    recommendedCrops = selectedSoil.bestCrops,
                    soilHealthTips = listOf(
                        "Apply 2 Tons FYM / Organic Compost per acre before primary tillage.",
                        "Use PSB (Phosphate Solubilizing Bacteria) for better root phosphorus uptake."
                    ),
                    rawAiInsight = "Nutrient levels in your soil profile are well-balanced. Supplementing with organic green manure (Dhaincha) can boost harvest yield by up to 20%."
                )
            } finally {
                isAnalyzing = false
            }
        }
    }

    val languageManager = remember { com.fasaldrishti.app.data.local.LanguageManager(context) }
    val currentAppLanguage by languageManager.currentLanguage.collectAsState()
    var showHelpDialog by remember { mutableStateOf(false) }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val isScrolled = com.fasaldrishti.app.ui.components.rememberIsScrolled(listState)

    Scaffold(
        topBar = {
            com.fasaldrishti.app.ui.components.ScrollAwareTopBar(
                isScrolled = isScrolled
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            modifier = Modifier.size(22.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Soil Health AI",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 17.sp
                            ),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Diagnostic & Crop Guide",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                fontSize = 11.sp
                            ),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    com.fasaldrishti.app.ui.components.ToolHistoryTopBarButton(
                        toolType = com.fasaldrishti.app.data.local.ToolReportType.SOIL_HEALTH
                    )
                    // Help Guide Button (?)
                    IconButton(
                        onClick = { showHelpDialog = true },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.HelpOutline,
                            contentDescription = "Soil Guide",
                            modifier = Modifier.size(22.dp),
                            tint = EmeraldPrimary
                        )
                    }
                }
            }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding()),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = (innerPadding.calculateTopPadding() - 4.dp).coerceAtLeast(0.dp),
                bottom = 8.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. SELECT SOIL TYPE
            item {
                Text(
                    text = "1. Select Soil Type",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(soilTypes) { soil ->
                        val isSelected = soil.id == selectedSoil.id
                        Surface(
                            onClick = {
                                selectedSoil = soil
                                phLevel = soil.defaultPh
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                            )
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                Text(
                                    text = soil.name,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) Color.Black else MaterialTheme.colorScheme.onSurface
                                    )
                                )
                                Text(
                                    text = soil.regionDesc,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        color = if (isSelected) Color.Black.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // 2. NUTRIENT PARAMETERS CARD
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = com.fasaldrishti.app.ui.theme.glassCardColors(),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "2. Soil Test Parameters (NPK & pH)",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        // pH Slider
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "Soil pH Level", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                            Text(text = "${String.format(Locale.US, "%.1f", phLevel)} pH", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = EmeraldPrimary))
                        }
                        Slider(
                            value = phLevel,
                            onValueChange = { phLevel = it },
                            valueRange = 4.5f..9.0f,
                            steps = 45,
                            colors = SliderDefaults.colors(thumbColor = EmeraldPrimary, activeTrackColor = EmeraldPrimary)
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // Nitrogen Slider
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "Available Nitrogen (N)", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                            Text(text = "${nitrogenLevel.toInt()} kg/ha", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = Color(0xFF00E5FF)))
                        }
                        Slider(
                            value = nitrogenLevel,
                            onValueChange = { nitrogenLevel = it },
                            valueRange = 100f..700f,
                            steps = 60,
                            colors = SliderDefaults.colors(thumbColor = Color(0xFF00E5FF), activeTrackColor = Color(0xFF00E5FF))
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // Phosphorus Slider
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "Available Phosphorus (P)", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                            Text(text = "${phosphorusLevel.toInt()} kg/ha", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = SolarGold))
                        }
                        Slider(
                            value = phosphorusLevel,
                            onValueChange = { phosphorusLevel = it },
                            valueRange = 5f..60f,
                            steps = 55,
                            colors = SliderDefaults.colors(thumbColor = SolarGold, activeTrackColor = SolarGold)
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // Potassium Slider
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "Available Potassium (K)", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                            Text(text = "${potassiumLevel.toInt()} kg/ha", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = NeonLime))
                        }
                        Slider(
                            value = potassiumLevel,
                            onValueChange = { potassiumLevel = it },
                            valueRange = 50f..500f,
                            steps = 45,
                            colors = SliderDefaults.colors(thumbColor = NeonLime, activeTrackColor = NeonLime)
                        )
                    }
                }
            }

            // 3. ANALYZE BUTTON
            item {
                Button(
                    onClick = { runAnalysis() },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    enabled = !isAnalyzing
                ) {
                    if (isAnalyzing) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.Black, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(text = "Analyzing Soil with AI...", color = Color.Black, fontWeight = FontWeight.Bold)
                    } else {
                        Icon(imageVector = Icons.Default.Psychology, contentDescription = null, tint = Color.Black)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = "Analyze Soil Health", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
            }

            if (isAnalyzing) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = com.fasaldrishti.app.ui.theme.glassCardColors(),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.3f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                com.fasaldrishti.app.ui.components.FasalLottie(
                                    rawRes = com.fasaldrishti.app.R.raw.ai_thinking,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Evaluating NPK, pH & best regional crops...", fontWeight = FontWeight.Medium, fontSize = 13.sp)
                            }
                            com.fasaldrishti.app.ui.components.ShimmerBox(modifier = Modifier.fillMaxWidth(0.9f).height(13.dp))
                            com.fasaldrishti.app.ui.components.ShimmerBox(modifier = Modifier.fillMaxWidth(0.7f).height(13.dp))
                        }
                    }
                }
            }

            // 4. ANALYSIS RESULTS CARD
            analysisResult?.let { result ->
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = com.fasaldrishti.app.ui.theme.glassCardColors(),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f))
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(imageVector = Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldPrimary)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Soil Diagnostic Report",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                                    )
                                }
                                com.fasaldrishti.app.ui.components.AiLanguagePickerButton(
                                    selectedLanguage = reportLang,
                                    onLanguageSelected = { newLang ->
                                        val prev = reportLang
                                        reportLang = newLang
                                        if (newLang == com.fasaldrishti.app.data.local.AppLanguage.ENGLISH) {
                                            translatedFertility = null
                                            translatedPh = null
                                            translatedCrops = null
                                            translatedTips = null
                                            translatedInsight = null
                                        } else if (appInstance != null && newLang != prev && !isTranslatingReport) {
                                            isTranslatingReport = true
                                            coroutineScope.launch {
                                                val cropsJoined = result.recommendedCrops.joinToString(" | ")
                                                val tipsJoined = result.soilHealthTips.joinToString(" | ")
                                                val trPrompt = """
Translate this entire soil diagnostic report into ${newLang.englishName}. Use the EXACT local/native crop names commonly used by farmers speaking ${newLang.englishName}.
Return the translated text using EXACTLY these 5 marker lines (NO JSON, NO braces { }, NO markdown fences):
[FERTILITY] ${result.fertilityScore}
[PH] ${result.phStatus}
[CROPS] $cropsJoined
[TIPS] $tipsJoined
[INSIGHT] ${result.rawAiInsight.replace("\n", " ")}
                                                """.trimIndent()
                                                val res = com.fasaldrishti.app.data.remote.SmartAiHelper.ask(
                                                    app = appInstance,
                                                    contextTitle = "Translate Soil Report",
                                                    prompt = trPrompt,
                                                    language = newLang.englishName
                                                )
                                                val raw = res.getOrNull().orEmpty()
                                                    .replace("```json", "")
                                                    .replace("```", "")
                                                    .trim()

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

                                                val parsedFertility = extractTag("FERTILITY", listOf("PH", "CROPS", "TIPS", "INSIGHT"))
                                                val parsedPh = extractTag("PH", listOf("CROPS", "TIPS", "INSIGHT"))
                                                val parsedCrops = extractTag("CROPS", listOf("TIPS", "INSIGHT"))
                                                    ?.split("|", ",", "،")?.map { it.trim() }?.filter { it.isNotBlank() }
                                                    ?.takeIf { it.isNotEmpty() }
                                                val parsedTips = extractTag("TIPS", listOf("INSIGHT"))
                                                    ?.split("|", "\n")?.map { it.trim().trimStart('•', '-', ' ') }?.filter { it.isNotBlank() }
                                                    ?.takeIf { it.isNotEmpty() }
                                                val parsedInsight = extractTag("INSIGHT", emptyList())

                                                if (parsedFertility != null || parsedPh != null || parsedCrops != null || parsedInsight != null) {
                                                    if (parsedFertility != null) translatedFertility = parsedFertility
                                                    if (parsedPh != null) translatedPh = parsedPh
                                                    if (parsedCrops != null) translatedCrops = parsedCrops
                                                    if (parsedTips != null) translatedTips = parsedTips
                                                    if (parsedInsight != null) translatedInsight = parsedInsight
                                                    soilSavedId?.let { id ->
                                                        val fullTranslated = buildString {
                                                            appendLine("Fertility Index: ${parsedFertility ?: translatedFertility ?: result.fertilityScore}")
                                                            appendLine("pH Status: ${parsedPh ?: translatedPh ?: result.phStatus}")
                                                            appendLine("Recommended Crops: ${(parsedCrops ?: translatedCrops ?: result.recommendedCrops).joinToString(", ")}")
                                                            appendLine()
                                                            (parsedTips ?: translatedTips ?: result.soilHealthTips).forEach { appendLine("• $it") }
                                                            appendLine()
                                                            append(parsedInsight ?: translatedInsight ?: result.rawAiInsight)
                                                        }
                                                        toolHistoryManager.updateLatestContent(id, fullTranslated, newLang.englishName)
                                                    }
                                                } else if (raw.isNotBlank()) {
                                                    // Try graceful JSON rescue in case a provider still responds with JSON,
                                                    // but NEVER dump raw '{' JSON text into the UI.
                                                    var rescued = false
                                                    try {
                                                        val s = raw.indexOf('{')
                                                        val e = raw.lastIndexOf('}')
                                                        if (s != -1 && e > s) {
                                                            val obj = org.json.JSONObject(raw.substring(s, e + 1))
                                                            obj.optString("fertility").takeIf { it.isNotBlank() }?.let { translatedFertility = it; rescued = true }
                                                            obj.optString("ph").takeIf { it.isNotBlank() }?.let { translatedPh = it; rescued = true }
                                                            obj.optString("crops").split("|").map { it.trim() }.filter { it.isNotBlank() }.takeIf { it.isNotEmpty() }?.let { translatedCrops = it; rescued = true }
                                                            obj.optString("tips").split("|").map { it.trim() }.filter { it.isNotBlank() }.takeIf { it.isNotEmpty() }?.let { translatedTips = it; rescued = true }
                                                            obj.optString("insight").takeIf { it.isNotBlank() }?.let { translatedInsight = it; rescued = true }
                                                        }
                                                    } catch (_: Exception) { }

                                                    if (!rescued) {
                                                        if (raw.contains('{') || raw.contains("\"fertility\"")) {
                                                            android.widget.Toast.makeText(
                                                                context,
                                                                "Translation incomplete. Please try again.",
                                                                android.widget.Toast.LENGTH_SHORT
                                                            ).show()
                                                        } else {
                                                            translatedInsight = raw
                                                        }
                                                    }
                                                } else {
                                                    android.widget.Toast.makeText(
                                                        context,
                                                        res.exceptionOrNull()?.message ?: "Translation unavailable right now.",
                                                        android.widget.Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                                isTranslatingReport = false
                                            }
                                        }
                                    }
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Status Badges
                            val isDarkSoil = com.fasaldrishti.app.ui.theme.LocalIsDarkTheme.current
                            val phTextColor = if (isDarkSoil) Color(0xFF00E5FF) else Color(0xFF0284C7)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Max),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = EmeraldPrimary.copy(alpha = 0.15f),
                                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.3f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(text = "Fertility Index", style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)))
                                        if (isTranslatingReport) {
                                            com.fasaldrishti.app.ui.components.ShimmerBox(
                                                modifier = Modifier.fillMaxWidth(0.85f).height(14.dp)
                                            )
                                        } else {
                                            Text(text = translatedFertility ?: result.fertilityScore, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = if (isDarkSoil) EmeraldPrimary else EmeraldDark))
                                        }
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = phTextColor.copy(alpha = 0.15f),
                                    border = BorderStroke(1.dp, phTextColor.copy(alpha = 0.3f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(text = "pH Category", style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)))
                                        if (isTranslatingReport) {
                                            com.fasaldrishti.app.ui.components.ShimmerBox(
                                                modifier = Modifier.fillMaxWidth(0.85f).height(14.dp)
                                            )
                                        } else {
                                            Text(text = translatedPh ?: result.phStatus, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = phTextColor))
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Text(text = "🌾 Best Recommended Crops:", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                            Spacer(modifier = Modifier.height(6.dp))
                            if (isTranslatingReport) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    repeat(3) {
                                        com.fasaldrishti.app.ui.components.ShimmerBox(
                                            modifier = Modifier.width(82.dp).height(28.dp),
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                    }
                                }
                            } else {
                                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                                androidx.compose.foundation.layout.FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    val displayCrops = translatedCrops ?: result.recommendedCrops
                                    displayCrops.forEachIndexed { idx, crop ->
                                        val engCrop = result.recommendedCrops.getOrElse(idx) { crop }
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = EmeraldPrimary.copy(alpha = 0.15f),
                                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.3f)),
                                            modifier = Modifier.clickable { onNavigateToChat(engCrop) }
                                        ) {
                                            Text(
                                                text = "🌱 $crop ↗",
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                maxLines = 1,
                                                softWrap = false,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    color = EmeraldPrimary
                                                )
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Text(text = "💡 Soil Enrichment Advisory:", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                            Spacer(modifier = Modifier.height(6.dp))
                            if (isTranslatingReport) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    com.fasaldrishti.app.ui.components.ShimmerBox(
                                        modifier = Modifier.fillMaxWidth(0.92f).height(12.dp)
                                    )
                                    com.fasaldrishti.app.ui.components.ShimmerBox(
                                        modifier = Modifier.fillMaxWidth(0.72f).height(12.dp)
                                    )
                                }
                            } else {
                                (translatedTips ?: result.soilHealthTips).forEach { tip ->
                                    Text(text = "• $tip", style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)))
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Clean formatted AI Insight (zero raw markdown asterisks)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.2f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (isTranslatingReport) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        com.fasaldrishti.app.ui.components.ShimmerBox(
                                            modifier = Modifier.fillMaxWidth(0.9f).height(13.dp)
                                        )
                                        com.fasaldrishti.app.ui.components.ShimmerBox(
                                            modifier = Modifier.fillMaxWidth(0.75f).height(13.dp)
                                        )
                                        com.fasaldrishti.app.ui.components.ShimmerBox(
                                            modifier = Modifier.fillMaxWidth(0.55f).height(13.dp)
                                        )
                                    }
                                } else {
                                    com.fasaldrishti.app.ui.components.FormattedAiText(
                                        text = translatedInsight ?: result.rawAiInsight,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            if (soilSavedTimestamp > 0L) {
                                Text(
                                    text = com.fasaldrishti.app.ui.components.formatSavedTimestamp(soilSavedTimestamp),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                        fontSize = 10.5.sp
                                    ),
                                    modifier = Modifier.padding(bottom = 6.dp)
                                )
                            }
                            com.fasaldrishti.app.ui.components.ToolReportActionBar(
                                title = "${selectedSoil.name} Soil Report",
                                subtitle = "Fertility: ${translatedFertility ?: result.fertilityScore} • pH: ${translatedPh ?: result.phStatus}",
                                badgeLabel = "Soil & Crop Advisor",
                                content = buildString {
                                    appendLine("Fertility Index: ${translatedFertility ?: result.fertilityScore}")
                                    appendLine("pH Status: ${translatedPh ?: result.phStatus}")
                                    appendLine("Recommended Crops: ${(translatedCrops ?: result.recommendedCrops).joinToString(", ")}")
                                    appendLine()
                                    (translatedTips ?: result.soilHealthTips).forEach { appendLine("• $it") }
                                    appendLine()
                                    append(translatedInsight ?: result.rawAiInsight)
                                },
                                language = reportLang.englishName,
                                timestamp = soilSavedTimestamp.takeIf { it > 0L } ?: System.currentTimeMillis()
                            )
                        }
                    }
                }
            }
        }
    }

    if (showHelpDialog) {
        SoilHelpGuideDialog(
            language = currentAppLanguage,
            onDismiss = { showHelpDialog = false }
        )
    }
}

private data class SoilHelpItem(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String,
    val description: String,
    val accentColor: Color
)

private data class SoilHelpGuideContent(
    val title: String,
    val subtitle: String,
    val items: List<SoilHelpItem>,
    val footerNote: String,
    val closeButtonText: String
)

@Composable
private fun SoilHelpGuideDialog(
    language: com.fasaldrishti.app.data.local.AppLanguage,
    onDismiss: () -> Unit
) {
    val content = remember(language) { getLocalizedSoilHelpGuide(language) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = EmeraldPrimary.copy(alpha = 0.15f),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.HelpOutline,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = content.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.5.sp
                        )
                    )
                    Text(
                        text = content.subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            fontSize = 11.sp
                        )
                    )
                }
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(content.items) { item ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, item.accentColor.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = item.accentColor.copy(alpha = 0.15f),
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = item.icon,
                                            contentDescription = null,
                                            tint = item.accentColor,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = item.accentColor,
                                        fontSize = 13.sp
                                    )
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = item.description,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                                )
                            )
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = EmeraldPrimary.copy(alpha = 0.08f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = content.footerNote,
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.sp,
                                color = EmeraldPrimary,
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = content.closeButtonText,
                    color = Color.Black,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp
                )
            }
        }
    )
}

private fun getLocalizedSoilHelpGuide(language: com.fasaldrishti.app.data.local.AppLanguage): SoilHelpGuideContent {
    return when (language) {
        com.fasaldrishti.app.data.local.AppLanguage.HINDI -> SoilHelpGuideContent(
            title = "मृदा स्वास्थ्य व फसल सलाहकार गाइड",
            subtitle = "मिट्टी परीक्षण रिपोर्ट एवं पोषक तत्वों की समझ",
            items = listOf(
                SoilHelpItem(
                    icon = Icons.Default.Public,
                    title = "1. मिट्टी का प्रकार चुनें (Soil Type)",
                    description = "अपने खेत की मिट्टी चुनें (जलोढ़/Alluvial, काली/Black, लाल/Red, दोमट/Loamy, रेतीली आदि)। हर मिट्टी की जलधारण व पोषक क्षमता भिन्न होती है।",
                    accentColor = EmeraldPrimary
                ),
                SoilHelpItem(
                    icon = Icons.Default.Science,
                    title = "2. N-P-K पोषक स्तर (Nutrient Levels)",
                    description = "मृदा स्वास्थ्य कार्ड (Soil Health Card) से नाइट्रोजन (N), फॉस्फोरस (P) व पोटाश (K) की मात्रा (kg/ha) स्लाइडर द्वारा सेट करें।",
                    accentColor = Color(0xFF00E5FF)
                ),
                SoilHelpItem(
                    icon = Icons.Default.Speed,
                    title = "3. मिट्टी का pH मान (Soil pH Range)",
                    description = "• 6.5 - 7.5: सर्वोत्तम उपजाऊ (उदासीन)\n• < 6.0 (अम्लीय): चूना (Lime) डालें।\n• > 7.8 (क्षारीय/खारी): जिप्सम (Gypsum) व ढैंचा खाद का उपयोग करें।",
                    accentColor = SolarGold
                ),
                SoilHelpItem(
                    icon = Icons.Default.Psychology,
                    title = "4. AI फसल व सुधार अनुशंसा (AI Advisory)",
                    description = "'Analyze Soil Health' दबाने पर AI आपकी मिट्टी के लिए 3 सबसे लाभदायक फसलें, गोबर खाद व उर्वरक सुधार सलाह देगा।",
                    accentColor = Color(0xFF818CF8)
                )
            ),
            footerNote = "💡 हर 2 साल में एक बार सरकारी कृषि प्रयोगशाला या KVK से खेत की मिट्टी की जांच अवश्य करवाएं।",
            closeButtonText = "समझ गया (Close)"
        )

        com.fasaldrishti.app.data.local.AppLanguage.BENGALI -> SoilHelpGuideContent(
            title = "মাটির স্বাস্থ্য ও ফসল নির্দেশিকা",
            subtitle = "মাটি পরীক্ষা রিপোর্ট ও পুষ্টি উপাদানের সঠিক ব্যবহার",
            items = listOf(
                SoilHelpItem(
                    icon = Icons.Default.Public,
                    title = "১. মাটির ধরন নির্বাচন (Soil Type)",
                    description = "আপনার জমির মাটির ধরন (পলি মাটি, এঁটেল, লাল বা বেলে মাটি) নির্বাচন করুন।",
                    accentColor = EmeraldPrimary
                ),
                SoilHelpItem(
                    icon = Icons.Default.Science,
                    title = "২. N-P-K পুষ্টির মান (Nutrient Levels)",
                    description = "মাটি পরীক্ষার রিপোর্ট অনুযায়ী নাইট্রোজেন, ফসফরাস ও পটাশের পরিমাণ নির্ধারণ করুন।",
                    accentColor = Color(0xFF00E5FF)
                ),
                SoilHelpItem(
                    icon = Icons.Default.Speed,
                    title = "৩. মাটির pH মাত্রা (Soil pH Scale)",
                    description = "• ৬.৫ - ৭.৫: সবচেয়ে উর্বর নিরপেক্ষ মাটি।\n• < ৬.০ (আম্লিক): কৃষি চুন প্রয়োগ করুন।\n• > ৭.৮ (ক্ষারীয়): জিপসাম ব্যবহার করুন।",
                    accentColor = SolarGold
                ),
                SoilHelpItem(
                    icon = Icons.Default.Psychology,
                    title = "৪. এআই ফসল ও মাটি শোধন পরামর্শ (AI Advice)",
                    description = "বিশ্লেষণ বাটনে ট্যাপ করলে এআই সেরা লাভজনক ফসল ও মাটির উর্বরতা বৃদ্ধির সঠিক পরামর্শ দেবে।",
                    accentColor = Color(0xFF818CF8)
                )
            ),
            footerNote = "💡 প্রতি ২ বছরে একবার নিকটস্থ কৃষি বিজ্ঞান কেন্দ্র থেকে মাটির স্বাস্থ্য পরীক্ষা করান।",
            closeButtonText = "বুঝেছি (Close)"
        )

        com.fasaldrishti.app.data.local.AppLanguage.MARATHI -> SoilHelpGuideContent(
            title = "माती आरोग्य व पीक सल्लागार मार्गदर्शिका",
            subtitle = "मृदा परीक्षण अहवाल व अन्नद्रव्यांचे अचूक नियोजन",
            items = listOf(
                SoilHelpItem(
                    icon = Icons.Default.Public,
                    title = "१. मातीचा प्रकार निवडा (Soil Type)",
                    description = "काळी जमीन, तांबडी, गाळाची किंवा वाळूमिश्रित माती निवडा.",
                    accentColor = EmeraldPrimary
                ),
                SoilHelpItem(
                    icon = Icons.Default.Science,
                    title = "२. N-P-K अन्नद्रव्ये पातळी (Nutrient Levels)",
                    description = "माती आरोग्य पत्रिकेनुसार नत्र (N), स्फुरद (P) व पालाश (K) चे प्रमाण सेट करा.",
                    accentColor = Color(0xFF00E5FF)
                ),
                SoilHelpItem(
                    icon = Icons.Default.Speed,
                    title = "३. मातीचा सामू / pH (Soil pH Scale)",
                    description = "• ६.५ - ७.५: अत्यंत सुपीक उदासीन जमीन.\n• < ६.० (आम्लधर्मी): शेती चुना वापरा.\n• > ७.८ (क्षारयुक्त): जिप्सम व ताग-धैंचा हिरवळीचे खत वापरा.",
                    accentColor = SolarGold
                ),
                SoilHelpItem(
                    icon = Icons.Default.Psychology,
                    title = "४. AI पीक व जमीन सुधारणा सल्ला (AI Advisory)",
                    description = "AI तुमच्या जमिनीसाठी सर्वाधिक फायदेशीर पिके आणि खतांचे अचूक नियोजन देईल.",
                    accentColor = Color(0xFF818CF8)
                )
            ),
            footerNote = "💡 दर दोन वर्षांनी एकदा शेतातील मातीची तपासणी शासकीय प्रयोगशाळेतून नक्की करून घ्या.",
            closeButtonText = "समजले (Close)"
        )

        com.fasaldrishti.app.data.local.AppLanguage.PUNJABI -> SoilHelpGuideContent(
            title = "ਮਿੱਟੀ ਦੀ ਸਿਹਤ ਅਤੇ ਫ਼ਸਲ ਸਲਾਹਕਾਰ ਗਾਈਡ",
            subtitle = "ਮਿੱਟੀ ਪਰਖ ਰਿਪੋਰਟ ਅਤੇ ਪੌਸ਼ਟਿਕ ਤੱਤਾਂ ਦੀ ਸਹੀ ਸਮਝ",
            items = listOf(
                SoilHelpItem(
                    icon = Icons.Default.Public,
                    title = "1. ਮਿੱਟੀ ਦੀ ਕਿਸਮ ਚੁਣੋ (Soil Type)",
                    description = "ਆਪਣੇ ਖੇਤ ਦੀ ਮਿੱਟੀ (ਰੇਤਲੀ, ਚੀਕਣੀ, ਡਾਕਰ ਆਦਿ) ਚੁਣੋ।",
                    accentColor = EmeraldPrimary
                ),
                SoilHelpItem(
                    icon = Icons.Default.Science,
                    title = "2. N-P-K ਤੱਤਾਂ ਦੀ ਮਾਤਰਾ (Nutrient Levels)",
                    description = "ਸੋਇਲ ਹੈਲਥ ਕਾਰਡ ਅਨੁਸਾਰ ਨਾਈਟ੍ਰੋਜਨ, ਫਾਸਫੋਰਸ ਅਤੇ ਪੋਟਾਸ਼ ਸਲਾਈਡਰ ਨਾਲ ਸੈੱਟ ਕਰੋ।",
                    accentColor = Color(0xFF00E5FF)
                ),
                SoilHelpItem(
                    icon = Icons.Default.Speed,
                    title = "3. ਮਿੱਟੀ ਦਾ pH ਮੁੱਲ (Soil pH Scale)",
                    description = "• 6.5 - 7.5: ਸਭ ਤੋਂ ਵਧੀਆ ਉਪਜਾਊ ਜ਼ਮੀਨ।\n• < 6.0 (ਤੇਜ਼ਾਬੀ): ਚੂਨਾ ਵਰਤੋ।\n• > 7.8 (ਸ਼ੋਰੇ ਵਾਲੀ/ਖਾਰੀ): ਜਿਪਸਮ ਅਤੇ ਜੰਤਰ ਹਰੀ ਖਾਦ ਦੀ ਵਰਤੋਂ ਕਰੋ।",
                    accentColor = SolarGold
                ),
                SoilHelpItem(
                    icon = Icons.Default.Psychology,
                    title = "4. AI ਫ਼ਸਲ ਅਤੇ ਸੁਧਾਰ ਸਲਾਹ (AI Advice)",
                    description = "AI ਤੁਹਾਡੀ ਜ਼ਮੀਨ ਲਈ ਸਭ ਤੋਂ ਲਾਹੇਵੰਦ ਫ਼ਸਲਾਂ ਅਤੇ ਦੇਸੀ ਖਾਦ ਦੇ ਸੁਝਾਅ ਦੇਵੇਗਾ।",
                    accentColor = Color(0xFF818CF8)
                )
            ),
            footerNote = "💡 ਹਰ 2 ਸਾਲਾਂ ਬਾਅਦ ਕ੍ਰਿਸ਼ੀ ਵਿਗਿਆਨ ਕੇਂਦਰ ਤੋਂ ਆਪਣੇ ਖੇਤ ਦੀ ਮਿੱਟੀ ਪਰਖ ਜ਼ਰੂਰ ਕਰਵਾਓ।",
            closeButtonText = "ਸਮਝ ਗਿਆ (Close)"
        )

        com.fasaldrishti.app.data.local.AppLanguage.GUJARATI -> SoilHelpGuideContent(
            title = "જમીન આરોગ્ય અને પાક સલાહકાર માર્ગદર્શિકા",
            subtitle = "સોઇલ હેલ્થ કાર્ડ અને પોષક તત્વોનું સચોટ વિશ્લેષણ",
            items = listOf(
                SoilHelpItem(
                    icon = Icons.Default.Public,
                    title = "૧. જમીનનો પ્રકાર પસંદ કરો (Soil Type)",
                    description = "કાળી, લાલ, ગોરાડુ કે કાંપવાળી જમીન પસંદ કરો.",
                    accentColor = EmeraldPrimary
                ),
                SoilHelpItem(
                    icon = Icons.Default.Science,
                    title = "૨. N-P-K પોષક તત્વો (Nutrient Levels)",
                    description = "સોઈલ ટેસ્ટ કાર્ડ મુજબ નાઇટ્રોજન, ફોસ્ફરસ અને પોટાશની માત્રા સેટ કરો.",
                    accentColor = Color(0xFF00E5FF)
                ),
                SoilHelpItem(
                    icon = Icons.Default.Speed,
                    title = "૩. જમીનનો pH સ્કેલ (Soil pH Value)",
                    description = "• ૬.૫ - ૭.૫: શ્રેષ્ઠ ફળદ્રુપ જમીન.\n• < ૬.૦ (એસિડિક): ચૂનો ઉમેરો.\n• > ૭.૮ (ક્ષારયુક્ત): જીપ્સમ અને ઇકકડ ખાતર વાપરો.",
                    accentColor = SolarGold
                ),
                SoilHelpItem(
                    icon = Icons.Default.Psychology,
                    title = "૪. AI પાક અને જમીન સુધારણા સલાહ (AI Advice)",
                    description = "AI તમારી જમીન માટે સૌથી વધુ નફાકારક પાક અને ખાતરની યોગ્ય માત્રા સૂચવશે.",
                    accentColor = Color(0xFF818CF8)
                )
            ),
            footerNote = "💡 દર ૨ વર્ષે એક વાર સરકારી પ્રયોગશાળા કે કેવીકે દ્વારા જમીનનું પરીક્ષણ કરાવો.",
            closeButtonText = "સમજાયું (Close)"
        )

        com.fasaldrishti.app.data.local.AppLanguage.TELUGU -> SoilHelpGuideContent(
            title = "నేల ఆరోగ్యం & పంట సలహాదారు గైడ్",
            subtitle = "సాయిల్ హెల్త్ కార్డ్ నివేదిక మరియు పోషకాల నిర్వహణ",
            items = listOf(
                SoilHelpItem(
                    icon = Icons.Default.Public,
                    title = "1. నేల రకాన్ని ఎంచుకోండి (Soil Type)",
                    description = "నల్లరేగడి, ఎర్రనేలలు, ఒండ్రు లేదా ఇసుక నేలల్లో మీ భూమి రకాన్ని ఎంచుకోండి.",
                    accentColor = EmeraldPrimary
                ),
                SoilHelpItem(
                    icon = Icons.Default.Science,
                    title = "2. N-P-K పోషకాల స్థాయిలు (Nutrient Levels)",
                    description = "నైట్రోజన్, భాస్వరం మరియు పొటాషియం స్థాయిలను స్లైడర్ ద్వారా సెట్ చేయండి.",
                    accentColor = Color(0xFF00E5FF)
                ),
                SoilHelpItem(
                    icon = Icons.Default.Speed,
                    title = "3. నేల pH విలువ (Soil pH Scale)",
                    description = "• 6.5 - 7.5: అత్యంత సారవంతమైన తటస్థ నేల.\n• < 6.0 (ఆమ్ల నేల): సున్నం వాడండి.\n• > 7.8 (క్షార నేల): జిప్సం మరియు జీలుగ పచ్చిరొట్ట ఎరువు వాడండి.",
                    accentColor = SolarGold
                ),
                SoilHelpItem(
                    icon = Icons.Default.Psychology,
                    title = "4. AI పంట & దిద్దుబాటు సలహా (AI Advice)",
                    description = "AI మీ నేలకు తగిన అత్యంత లాభదాయకమైన 3 పంటలను మరియు నేల మెరుగుదల సూచనలను అందిస్తుంది.",
                    accentColor = Color(0xFF818CF8)
                )
            ),
            footerNote = "💡 ప్రతి 2 సంవత్సరాలకు ఒకసారి మీ పొలం మట్టిని ప్రభుత్వ ప్రయోగశాలలో పరీక్షించండి.",
            closeButtonText = "అర్థమైంది (Close)"
        )

        com.fasaldrishti.app.data.local.AppLanguage.TAMIL -> SoilHelpGuideContent(
            title = "மண் வளம் மற்றும் பயிர் ஆலோசகர் வழிகாட்டி",
            subtitle = "மண் பரிசோதனை அறிக்கை மற்றும் ஊட்டச்சத்து புரிதல்",
            items = listOf(
                SoilHelpItem(
                    icon = Icons.Default.Public,
                    title = "1. மண் வகையைத் தேர்ந்தெடுக்கவும் (Soil Type)",
                    description = "கரிசல், செம்மண், வண்டல் அல்லது மணல் கலந்த மண்ணைத் தேர்வு செய்யவும்.",
                    accentColor = EmeraldPrimary
                ),
                SoilHelpItem(
                    icon = Icons.Default.Science,
                    title = "2. N-P-K ஊட்டச்சத்து அளவுகள் (Nutrient Levels)",
                    description = "மண் பரிசோதனை அட்டைப்படி தழை, மணி மற்றும் சாம்பல் சத்து அளவுகளை அமைக்கவும்.",
                    accentColor = Color(0xFF00E5FF)
                ),
                SoilHelpItem(
                    icon = Icons.Default.Speed,
                    title = "3. மண்ணின் pH கார அமிலத்தன்மை (Soil pH)",
                    description = "• 6.5 - 7.5: சிறந்த வளமான நடுநிலை மண்.\n• < 6.0 (அமில மண்): விவசாய சுண்ணாம்பு இடவும்.\n• > 7.8 (கார மண்): ஜிப்சம் மற்றும் தக்கைப்பூண்டு இடவும்.",
                    accentColor = SolarGold
                ),
                SoilHelpItem(
                    icon = Icons.Default.Psychology,
                    title = "4. AI பயிர் மற்றும் மண் மேம்பாட்டு ஆலோசனை (AI Advisory)",
                    description = "AI உங்கள் மண்ணிற்கு ஏற்ற 3 சிறந்த லாபகரமான பயிர்களையும் உரப் பரிந்துரைகளையும் வழங்கும்.",
                    accentColor = Color(0xFF818CF8)
                )
            ),
            footerNote = "💡 2 ஆண்டுகளுக்கு ஒரு முறை உங்கள் நிலத்து மண்ணை அரசு ஆய்வகத்தில் பரிசோதிக்கவும்.",
            closeButtonText = "புரிந்தது (Close)"
        )

        com.fasaldrishti.app.data.local.AppLanguage.KANNADA -> SoilHelpGuideContent(
            title = "ಮಣ್ಣಿನ ಆರೋಗ್ಯ ಮತ್ತು ಬೆಳೆ ಸಲಹೆಗಾರ ಮಾರ್ಗದರ್ಶಿ",
            subtitle = "ಮಣ್ಣು ಪರೀಕ್ಷಾ ವರದಿ ಮತ್ತು ಪೋಷಕಾಂಶಗಳ ನಿರ್ವಹಣೆ",
            items = listOf(
                SoilHelpItem(
                    icon = Icons.Default.Public,
                    title = "1. ಮಣ್ಣಿನ ವಿಧವನ್ನು ಆಯ್ಕೆಮಾಡಿ (Soil Type)",
                    description = "ಕಪ್ಪು ಮಣ್ಣು, ಕೆಂಪು ಮಣ್ಣು, ಮೆಕ್ಕಲು ಅಥವಾ ಮರಳು ಮಿಶ್ರಿತ ಮಣ್ಣನ್ನು ಆಯ್ಕೆಮಾಡಿ.",
                    accentColor = EmeraldPrimary
                ),
                SoilHelpItem(
                    icon = Icons.Default.Science,
                    title = "2. N-P-K ಪೋಷಕಾಂಶ ಮಟ್ಟಗಳು (Nutrient Levels)",
                    description = "ಸಾಯಿಲ್ ಹೆಲ್ತ್ ಕಾರ್ಡ್ ಪ್ರಕಾರ ಸಾರಜನಕ, ರಂಜಕ ಮತ್ತು ಪೊಟ್ಯಾಶ್ ಮಟ್ಟಗಳನ್ನು ಹೊಂದಿಸಿ.",
                    accentColor = Color(0xFF00E5FF)
                ),
                SoilHelpItem(
                    icon = Icons.Default.Speed,
                    title = "3. ಮಣ್ಣಿನ pH ಮೌಲ್ಯ (Soil pH Scale)",
                    description = "• 6.5 - 7.5: ಅತ್ಯಂತ ಫಲವತ್ತಾದ ತಟಸ್ಥ ಮಣ್ಣು.\n• < 6.0 (ಆಮ್ಲೀಯ): ಕೃಷಿ ಸುಣ್ಣ ಬಳಸಿ.\n• > 7.8 (ಕ್ಷಾರೀಯ): ಜಿಪ್ಸಮ್ ಮತ್ತು ಹಸಿರೆಲೆ ಗೊಬ್ಬರ ಬಳಸಿ.",
                    accentColor = SolarGold
                ),
                SoilHelpItem(
                    icon = Icons.Default.Psychology,
                    title = "4. AI ಬೆಳೆ ಮತ್ತು ಮಣ್ಣು ಸುಧಾರಣೆ ಸಲಹೆ (AI Advice)",
                    description = "AI ನಿಮ್ಮ ಮಣ್ಣಿಗೆ ಸೂಕ್ತವಾದ ಅತ್ಯುತ್ತಮ 3 ಲಾಭದಾಯಕ ಬೆಳೆಗಳು ಮತ್ತು ಸಾವಯವ ಗೊಬ್ಬರ ಸಲಹೆ ನೀಡುತ್ತದೆ.",
                    accentColor = Color(0xFF818CF8)
                )
            ),
            footerNote = "💡 ಪ್ರತಿ 2 ವರ್ಷಗಳಿಗೊಮ್ಮೆ ಕೃಷಿ ವಿಜ್ಞಾನ ಕೇಂದ್ರದಲ್ಲಿ ಮಣ್ಣು ಪರೀಕ್ಷೆ ಮಾಡಿಸಿ.",
            closeButtonText = "ಅರ್ಥವಾಯಿತು (Close)"
        )

        com.fasaldrishti.app.data.local.AppLanguage.ODIA -> SoilHelpGuideContent(
            title = "ମୃତ୍ତିକା ସ୍ୱାସ୍ଥ୍ୟ ଓ ଫସଲ ପରାମର୍ଶଦାତା ଗାଇଡ୍",
            subtitle = "ମାଟି ପରୀକ୍ଷା ରିପୋର୍ଟ ଏବଂ ପୋଷକ ତତ୍ତ୍ୱ ବୁଝିବା",
            items = listOf(
                SoilHelpItem(
                    icon = Icons.Default.Public,
                    title = "୧. ମାଟିର ପ୍ରକାର ବାଛନ୍ତୁ (Soil Type)",
                    description = "ଆପଣଙ୍କ ଜମିର ମାଟି (ପଟୁ, କଳା, ଲାଲ୍ ବା ବାଲିଆ ମାଟି) ଚୟନ କରନ୍ତୁ।",
                    accentColor = EmeraldPrimary
                ),
                SoilHelpItem(
                    icon = Icons.Default.Science,
                    title = "୨. N-P-K ପୋଷକ ମାତ୍ରା (Nutrient Levels)",
                    description = "ସଏଲ୍ ହେଲ୍ଥ କାର୍ଡ ଅନୁସାରେ ନାଇଟ୍ରୋଜେନ୍, ଫସଫରସ୍ ଓ ପଟାସ୍ ସ୍ଲାଇଡର୍ ଦ୍ୱାରା ସେଟ୍ କରନ୍ତୁ।",
                    accentColor = Color(0xFF00E5FF)
                ),
                SoilHelpItem(
                    icon = Icons.Default.Speed,
                    title = "୩. ମାଟିର pH ମୂଲ୍ୟ (Soil pH Scale)",
                    description = "• ୬.୫ - ୭.୫: ସର୍ବୋତ୍ତମ ଉର୍ବର ମାଟି।\n• < ୬.୦ (ଅମ୍ଳୀୟ): ଚୂନ ପ୍ରୟୋଗ କରନ୍ତୁ।\n• > ୭.୮ (କ୍ଷାରୀୟ): ଜିପସମ ବ୍ୟବହାର କରନ୍ତୁ।",
                    accentColor = SolarGold
                ),
                SoilHelpItem(
                    icon = Icons.Default.Psychology,
                    title = "୪. ଏଆଇ ଫସଲ ଓ ଜମି ସଂଶୋଧନ ପରାମର୍ଶ (AI Advice)",
                    description = "ଏଆଇ ଆପଣଙ୍କ ଜମି ପାଇଁ ଶ୍ରେଷ୍ଠ ଲାଭଜନକ ୩ଟି ଫସଲ ଓ ଜୈବିକ ଖତ ସୁପାରିଶ କରିବ।",
                    accentColor = Color(0xFF818CF8)
                )
            ),
            footerNote = "💡 ପ୍ରତି ୨ ବର୍ଷରେ ଥରେ ନିକଟସ୍ଥ କୃଷି ବିଜ୍ଞାନ କେନ୍ଦ୍ରରୁ ମାଟି ପରୀକ୍ଷା କରାନ୍ତୁ।",
            closeButtonText = "ବୁଝିଲି (Close)"
        )

        else -> SoilHelpGuideContent(
            title = "Soil Health & Crop Advisor Guide",
            subtitle = "Understanding Soil Diagnostic Parameters & Nutrients",
            items = listOf(
                SoilHelpItem(
                    icon = Icons.Default.Public,
                    title = "1. Select Soil Type",
                    description = "Choose your farmland soil structure (Alluvial, Black Cotton, Red, Sandy Loam, Clay, or Laterite). Each soil has unique moisture holding and CEC capacities.",
                    accentColor = EmeraldPrimary
                ),
                SoilHelpItem(
                    icon = Icons.Default.Science,
                    title = "2. Available N-P-K Levels",
                    description = "Set Available Nitrogen (N), Phosphorus (P), and Potassium (K) in kg/ha based on your government Soil Health Card (SHC) test report.",
                    accentColor = Color(0xFF00E5FF)
                ),
                SoilHelpItem(
                    icon = Icons.Default.Speed,
                    title = "3. Soil pH Level & Acidity/Alkalinity",
                    description = "• 6.5 - 7.5: Optimal neutral fertility.\n• < 6.0 (Acidic): Apply Agricultural Lime @ 200 kg/acre.\n• > 7.8 (Alkaline/Saline): Apply Gypsum @ 300 kg/acre and green manure (Dhaincha).",
                    accentColor = SolarGold
                ),
                SoilHelpItem(
                    icon = Icons.Default.Psychology,
                    title = "4. AI Crop Advisory & Soil Amendments",
                    description = "Tap 'Analyze Soil Health' to get top 3 high-yield suitable crops, FYM organic dosages, and specific chemical reclamation advice.",
                    accentColor = Color(0xFF818CF8)
                )
            ),
            footerNote = "💡 Test your farm soil at your nearest KVK or Soil Testing Lab once every 2 years for peak farm productivity.",
            closeButtonText = "Got It (Close)"
        )
    }
}

