package com.fasaldrishti.app.ui.screens.settings

import com.fasaldrishti.app.ui.theme.glassAwareShadow

import androidx.activity.compose.BackHandler
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fasaldrishti.app.data.local.*
import com.fasaldrishti.app.data.remote.SupabaseManager
import com.fasaldrishti.app.ui.theme.EmeraldPrimary
import com.fasaldrishti.app.ui.theme.NeonLime
import com.fasaldrishti.app.ui.theme.SolarGold
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiConfigScreen(
    aiConfigManager: AiConfigManager,
    supabaseManager: SupabaseManager? = null,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val configState by aiConfigManager.configState.collectAsState()

    val languageManager = remember { LanguageManager(context) }

    // Local edit state for custom mode
    var isCustomMode by remember(configState.isCustomMode) { mutableStateOf(configState.isCustomMode) }
    var primaryProvider by remember(configState.primaryProvider) { mutableStateOf(configState.primaryProvider) }
    var selectedGroqModel by remember(configState.groqModel) { mutableStateOf(configState.groqModel) }
    var groqApiKey by remember(configState.groqApiKey) { mutableStateOf(configState.groqApiKey) }
    var isGroqKeyVisible by remember { mutableStateOf(false) }

    var cloudflareAccountId by remember(configState.cloudflareAccountId) { mutableStateOf(configState.cloudflareAccountId) }
    var cloudflareApiToken by remember(configState.cloudflareApiToken) { mutableStateOf(configState.cloudflareApiToken) }
    var selectedCloudflareModel by remember(configState.cloudflareModel) { mutableStateOf(configState.cloudflareModel) }
    var isCfTokenVisible by remember { mutableStateOf(false) }

    var selectedGeminiModel by remember(configState.geminiModel) { mutableStateOf(configState.geminiModel) }
    var geminiApiKey by remember(configState.geminiApiKey) { mutableStateOf(configState.geminiApiKey) }
    var isGeminiKeyVisible by remember { mutableStateOf(false) }

    var selectedNvidiaModel by remember(configState.nvidiaModel) { mutableStateOf(configState.nvidiaModel) }
    var nvidiaApiKey by remember(configState.nvidiaApiKey) { mutableStateOf(configState.nvidiaApiKey) }
    var isNvidiaKeyVisible by remember { mutableStateOf(false) }

    // Dropdown expanded states
    var groqDropdownExpanded by remember { mutableStateOf(false) }
    var geminiDropdownExpanded by remember { mutableStateOf(false) }
    var nvidiaDropdownExpanded by remember { mutableStateOf(false) }

    // Collapsible Accordion state: keep only active primary provider expanded initially
    var expandedProvider by remember { mutableStateOf<AiProvider?>(configState.primaryProvider) }

    val hasUnsavedChanges = isCustomMode && (
        primaryProvider != configState.primaryProvider ||
            geminiApiKey.trim() != configState.geminiApiKey.trim() ||
            selectedGeminiModel != configState.geminiModel ||
            groqApiKey.trim() != configState.groqApiKey.trim() ||
            selectedGroqModel.trim() != configState.groqModel.trim() ||
            cloudflareAccountId.trim() != configState.cloudflareAccountId.trim() ||
            cloudflareApiToken.trim() != configState.cloudflareApiToken.trim() ||
            selectedCloudflareModel.trim() != configState.cloudflareModel.trim() ||
            nvidiaApiKey.trim() != configState.nvidiaApiKey.trim() ||
            selectedNvidiaModel != configState.nvidiaModel
        )

    val saveCustomConfig: () -> Unit = {
        val primaryKey = when (primaryProvider) {
            AiProvider.GEMINI -> geminiApiKey.trim()
            AiProvider.GROQ -> groqApiKey.trim()
            AiProvider.CLOUDFLARE -> cloudflareApiToken.trim()
            AiProvider.NVIDIA -> nvidiaApiKey.trim()
        }
        if (primaryKey.isBlank()) {
            Toast.makeText(
                context,
                "Please enter your API key for the primary provider or switch to Default AI mode.",
                Toast.LENGTH_LONG
            ).show()
        } else {
            val newConfig = AiConfigState(
                isCustomMode = true,
                primaryProvider = primaryProvider,
                secondaryProvider = if (primaryProvider == AiProvider.GEMINI) AiProvider.GROQ else AiProvider.GEMINI,
                geminiModel = selectedGeminiModel,
                geminiApiKey = geminiApiKey.trim(),
                groqModel = selectedGroqModel.trim(),
                groqApiKey = groqApiKey.trim(),
                cloudflareAccountId = cloudflareAccountId.trim(),
                cloudflareApiToken = cloudflareApiToken.trim(),
                cloudflareModel = selectedCloudflareModel.trim(),
                nvidiaModel = selectedNvidiaModel,
                nvidiaApiKey = nvidiaApiKey.trim()
            )
            aiConfigManager.saveConfig(newConfig)
            Toast.makeText(context, "Custom AI Configuration Saved!", Toast.LENGTH_SHORT).show()
        }
    }

    // Diagnostic Testing Dialog State
    var showDiagnosticDialog by remember { mutableStateOf(false) }
    var isRunningDiagnostic by remember { mutableStateOf(false) }
    var diagnosticResults by remember { mutableStateOf<List<DiagnosticResult>>(emptyList()) }
    var apiHelpProvider by remember { mutableStateOf<AiProvider?>(null) }
    var diagnosticTitle by remember { mutableStateOf("") }

    // Cooldown countdown for default test
    var remainingCooldown by remember { mutableStateOf(aiConfigManager.getRemainingDefaultCooldownSeconds()) }

    // Function to ensure active configuration is always saved safely
    val handleNavigationBack = {
        if (isCustomMode) {
            val primaryKey = when (primaryProvider) {
                AiProvider.GEMINI -> geminiApiKey.trim()
                AiProvider.GROQ -> groqApiKey.trim()
                AiProvider.CLOUDFLARE -> cloudflareApiToken.trim()
                AiProvider.NVIDIA -> nvidiaApiKey.trim()
            }
            
            if (primaryKey.isBlank()) {
                // Key was left empty in custom mode. Revert safely to default mode to guarantee 0 scan errors!
                aiConfigManager.setMode(false)
                Toast.makeText(context, "⚠️ Incomplete custom key. Switched to Default AI so scans never fail.", Toast.LENGTH_LONG).show()
            } else {
                val newConfig = AiConfigState(
                    isCustomMode = true,
                    primaryProvider = primaryProvider,
                    secondaryProvider = if (primaryProvider == AiProvider.GEMINI) AiProvider.GROQ else AiProvider.GEMINI,
                    geminiModel = selectedGeminiModel,
                    geminiApiKey = geminiApiKey.trim(),
                    groqModel = selectedGroqModel,
                    groqApiKey = groqApiKey.trim(),
                    cloudflareAccountId = cloudflareAccountId.trim(),
                    cloudflareApiToken = cloudflareApiToken.trim(),
                    cloudflareModel = selectedCloudflareModel,
                    nvidiaModel = selectedNvidiaModel,
                    nvidiaApiKey = nvidiaApiKey.trim()
                )
                aiConfigManager.saveConfig(newConfig)
                Toast.makeText(context, "Custom AI Configuration Active", Toast.LENGTH_SHORT).show()
            }
        } else {
            aiConfigManager.setMode(false)
        }
        onNavigateBack()
    }

    // Android hardware/gesture back button handler
    BackHandler {
        handleNavigationBack()
    }

    LaunchedEffect(Unit) {
        while (true) {
            val cooldown = aiConfigManager.getRemainingDefaultCooldownSeconds()
            remainingCooldown = cooldown
            delay(1000)
        }
    }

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
                    verticalAlignment = Alignment.CenterVertically
                ) {
                IconButton(
                    onClick = { handleNavigationBack() },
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
                Column {
                    Text(
                        text = "AI Configuration",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp
                        )
                    )
                    Text(
                        text = "Manage AI Engines, Models & API Keys",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            fontSize = 11.5.sp
                        ),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
            }
        },
        bottomBar = {
            AnimatedVisibility(
                visible = hasUnsavedChanges,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.28f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Unsaved changes",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Tap Save to apply immediately",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                    fontSize = 11.sp
                                )
                            )
                        }
                        Button(
                            onClick = saveCustomConfig,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save", color = Color.Black, fontWeight = FontWeight.Bold)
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
                bottom = 12.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. MODE SELECTOR (DEFAULT vs CUSTOM)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = com.fasaldrishti.app.ui.theme.glassCardColors(),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "AI Engine Operating Mode",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Choose between built-in managed cloud models or your own custom API keys.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                fontSize = 11.5.sp
                            )
                        )
                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Default Mode Chip/Button
                            Surface(
                                onClick = {
                                    isCustomMode = false
                                    aiConfigManager.setMode(false)
                                    Toast.makeText(context, "Switched to Default AI Models", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = if (!isCustomMode) EmeraldPrimary else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(
                                    1.dp,
                                    if (!isCustomMode) EmeraldPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = if (!isCustomMode) Color.Black else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Default AI",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (!isCustomMode) Color.Black else MaterialTheme.colorScheme.onSurface
                                        )
                                    )
                                    Text(
                                        text = "Pre-Configured",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.5.sp,
                                            color = if (!isCustomMode) Color.Black.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                        )
                                    )
                                }
                            }

                            // Custom Mode Chip/Button
                            Surface(
                                onClick = {
                                    isCustomMode = true
                                    aiConfigManager.setMode(true)
                                    Toast.makeText(context, "Switched to Custom AI Configuration", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = if (isCustomMode) EmeraldPrimary else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(
                                    1.dp,
                                    if (isCustomMode) EmeraldPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = null,
                                        tint = if (isCustomMode) Color.Black else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Custom AI",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isCustomMode) Color.Black else MaterialTheme.colorScheme.onSurface
                                        )
                                    )
                                    Text(
                                        text = "Own Keys & Models",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.5.sp,
                                            color = if (isCustomMode) Color.Black.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. VIEW BASED ON MODE: DEFAULT vs CUSTOM
            if (!isCustomMode) {
                // ==========================================
                // DEFAULT MODE VIEW
                // ==========================================
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = com.fasaldrishti.app.ui.theme.glassCardColors(),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f))
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(EmeraldPrimary.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Verified,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Managed High-Availability Engines",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = "Zero configuration required by farmer",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                        )
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Default Engine 1: Google Gemini
                            DefaultEngineItem(
                                title = "1st: Google Gemini Vision AI",
                                subtitle = "gemini-3.5-flash-lite • Primary multimodal leaf diagnosis",
                                icon = Icons.Default.Psychology,
                                badge = "Primary",
                                badgeColor = EmeraldPrimary
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            // Default Engine 2: Groq LPU
                            DefaultEngineItem(
                                title = "2nd: Groq LPU Vision",
                                subtitle = "qwen/qwen3.8-27b • Ultra-fast LPU diagnosis (~0.78s)",
                                icon = Icons.Default.Bolt,
                                badge = "Fast Backup",
                                badgeColor = EmeraldPrimary
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            // Default Engine 3: Cloudflare Workers AI
                            DefaultEngineItem(
                                title = "3rd: Cloudflare Workers AI",
                                subtitle = "llama-4-scout-17b-16e • Fast edge inference backup",
                                icon = Icons.Default.CloudDone,
                                badge = "Edge Backup",
                                badgeColor = SolarGold
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            // Default Engine 4: NVIDIA NIM
                            DefaultEngineItem(
                                title = "4th: NVIDIA NIM Agronomy",
                                subtitle = "nvidia/nemotron-3.5-super-vl-120b-a12b • Final vision safety net",
                                icon = Icons.Default.Memory,
                                badge = "Standby",
                                badgeColor = SolarGold
                            )

                            Spacer(modifier = Modifier.height(18.dp))

                            // Check Default AI Models Button (with random 10-15 min Cooldown)
                            Button(
                                onClick = {
                                    if (remainingCooldown > 0) {
                                        val mins = remainingCooldown / 60
                                        val secs = remainingCooldown % 60
                                        Toast.makeText(
                                            context,
                                            "Please wait ${mins}m ${secs}s before checking again.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        return@Button
                                    }

                                    remainingCooldown = aiConfigManager.recordDefaultTestAttempt()
                                    diagnosticTitle = "Default AI Diagnostics"
                                    showDiagnosticDialog = true
                                    isRunningDiagnostic = true
                                    diagnosticResults = emptyList()

                                    coroutineScope.launch {
                                        val results = mutableListOf<DiagnosticResult>()

                                        // 1. Test Gemini Default with Cascade
                                        val defaultGeminiKey = supabaseManager?.getRemoteConfig("gemini_api_key", "") ?: ""
                                        val testKey = if (defaultGeminiKey.isNotBlank()) defaultGeminiKey else "AIzaSy_DEFAULT"
                                        val defaultGeminiModel = supabaseManager?.getRemoteConfig("gemini_model_name", "gemini-3.5-flash-lite") ?: "gemini-3.5-flash-lite"
                                        val geminiRes = aiConfigManager.testGeminiCascade(defaultGeminiModel, testKey)
                                        results.add(geminiRes)
                                        diagnosticResults = results.toList()
                                        delay(250)

                                        // 2. Test Groq LPU Default
                                        val defaultGroqKey = supabaseManager?.getRemoteConfig("groq_api_key", "") ?: ""
                                        val defaultGroqModel = supabaseManager?.getRemoteConfig("groq_model_name", "qwen/qwen3.8-27b") ?: "qwen/qwen3.8-27b"
                                        val groqRes = aiConfigManager.testGroq(defaultGroqModel, defaultGroqKey)
                                        results.add(groqRes)
                                        diagnosticResults = results.toList()
                                        delay(250)

                                        // 3. Test Cloudflare Workers AI Default
                                        val defaultCfAccount = supabaseManager?.getRemoteConfig("cloudflare_account_id", "") ?: ""
                                        val defaultCfToken = supabaseManager?.getRemoteConfig("cloudflare_api_token", "") ?: ""
                                        val defaultCfModel = supabaseManager?.getRemoteConfig("cloudflare_model_name", "@cf/meta/llama-4-scout-17b-16e-instruct") ?: "@cf/meta/llama-4-scout-17b-16e-instruct"
                                        val cfRes = aiConfigManager.testCloudflare(defaultCfAccount, defaultCfToken, defaultCfModel)
                                        results.add(cfRes)
                                        diagnosticResults = results.toList()
                                        delay(250)

                                        // 4. Test NVIDIA Default with Cascade
                                        val defaultNvidiaKey = supabaseManager?.getRemoteConfig("nvidia_nim_api_key", "") ?: ""
                                        val defaultNvidiaModel = supabaseManager?.getRemoteConfig("nvidia_model_name", "nvidia/nemotron-3.5-super-vl-120b-a12b") ?: "nvidia/nemotron-3.5-super-vl-120b-a12b"
                                        val nvidiaRes = aiConfigManager.testNvidiaCascade(defaultNvidiaModel, defaultNvidiaKey)
                                        results.add(nvidiaRes)
                                        diagnosticResults = results.toList()

                                        isRunningDiagnostic = false
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                            ) {
                                if (remainingCooldown > 0) {
                                    Icon(
                                        imageVector = Icons.Default.Timer,
                                        contentDescription = null,
                                        tint = Color.Black,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    val formattedTimer = String.format(
                                        java.util.Locale.US,
                                        "%d:%02d",
                                        remainingCooldown / 60,
                                        remainingCooldown % 60
                                    )
                                    Text(
                                        text = "Check Default Models ($formattedTimer)",
                                        color = Color.Black,
                                        fontWeight = FontWeight.Bold
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.NetworkCheck,
                                        contentDescription = null,
                                        tint = Color.Black,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Check Default AI Models (Test)",
                                        color = Color.Black,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // ==========================================
                // CUSTOM MODE VIEW
                // ==========================================
                // 2A. PRIORITY TOGGLE: PRIMARY vs SECONDARY
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = com.fasaldrishti.app.ui.theme.glassCardColors(),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Live Auto-Failover Order",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            val orderedProviders = remember(primaryProvider) {
                                listOf(primaryProvider) + listOf(
                                    AiProvider.GEMINI,
                                    AiProvider.GROQ,
                                    AiProvider.CLOUDFLARE,
                                    AiProvider.NVIDIA
                                ).filter { it != primaryProvider }
                            }
                            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                            androidx.compose.foundation.layout.FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                orderedProviders.forEachIndexed { idx, p ->
                                    val label = when (p) {
                                        AiProvider.GEMINI -> "Gemini"
                                        AiProvider.GROQ -> "Groq"
                                        AiProvider.CLOUDFLARE -> "Cloudflare"
                                        AiProvider.NVIDIA -> "NVIDIA"
                                    }
                                    val hasKey = when (p) {
                                        AiProvider.GEMINI -> geminiApiKey.isNotBlank()
                                        AiProvider.GROQ -> groqApiKey.isNotBlank()
                                        AiProvider.CLOUDFLARE -> cloudflareApiToken.isNotBlank() && cloudflareAccountId.isNotBlank()
                                        AiProvider.NVIDIA -> nvidiaApiKey.isNotBlank()
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (idx == 0) EmeraldPrimary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (idx == 0) EmeraldPrimary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)
                                        ),
                                        modifier = Modifier.clickable { expandedProvider = p }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(if (hasKey) EmeraldPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f))
                                            )
                                            Text(
                                                text = if (idx == 0) "1. $label" else "${idx + 1}. $label",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (idx == 0) EmeraldPrimary else MaterialTheme.colorScheme.onSurface,
                                                    fontSize = 11.sp
                                                ),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Tap any provider chip to edit its key & model below.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                )
                            )
                        }
                    }
                }

                // 2B. GOOGLE GEMINI CUSTOM CONFIG
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = com.fasaldrishti.app.ui.theme.glassCardColors(),
                        border = BorderStroke(
                            1.dp,
                            if (primaryProvider == AiProvider.GEMINI) EmeraldPrimary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Psychology,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "Google Gemini Engine",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    IconButton(
                                        onClick = { apiHelpProvider = AiProvider.GEMINI },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.HelpOutline,
                                            contentDescription = "How to get Gemini API key",
                                            tint = EmeraldPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FilterChip(
                                        selected = primaryProvider == AiProvider.GEMINI,
                                        onClick = { primaryProvider = AiProvider.GEMINI },
                                        label = { Text(if (primaryProvider == AiProvider.GEMINI) "Primary" else "Set Primary", fontSize = 11.sp, maxLines = 1) }
                                    )
                                    IconButton(
                                        onClick = {
                                            expandedProvider = if (expandedProvider == AiProvider.GEMINI) null else AiProvider.GEMINI
                                        },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (expandedProvider == AiProvider.GEMINI) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                            contentDescription = "Expand Gemini",
                                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(visible = expandedProvider == AiProvider.GEMINI) {
                                Column {
                            Spacer(modifier = Modifier.height(12.dp))

                            // Gemini Model Dropdown
                            Text(
                                text = "Select Gemini Model",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            ExposedDropdownMenuBox(
                                expanded = geminiDropdownExpanded,
                                onExpandedChange = { geminiDropdownExpanded = it }
                            ) {
                                OutlinedTextField(
                                    value = selectedGeminiModel,
                                    onValueChange = {},
                                    readOnly = true,
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = geminiDropdownExpanded) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = EmeraldPrimary,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                                    )
                                )
                                ExposedDropdownMenu(
                                    expanded = geminiDropdownExpanded,
                                    onDismissRequest = { geminiDropdownExpanded = false },
                                    modifier = Modifier
                                        .glassAwareShadow(8.dp, RoundedCornerShape(20.dp))
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(MaterialTheme.colorScheme.surface)
                                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), RoundedCornerShape(20.dp))
                                ) {
                                    AiConfigManager.AVAILABLE_GEMINI_MODELS.forEach { model ->
                                        val isSelected = selectedGeminiModel == model.id
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(
                                                            text = model.name,
                                                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                                                            color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.onSurface
                                                        )
                                                        if (model.isRecommended) {
                                                            Spacer(modifier = Modifier.width(6.dp))
                                                            Surface(
                                                                shape = RoundedCornerShape(6.dp),
                                                                color = EmeraldPrimary.copy(alpha = 0.15f)
                                                            ) {
                                                                Text(
                                                                    text = "★ Best",
                                                                    color = EmeraldPrimary,
                                                                    fontSize = 10.sp,
                                                                    fontWeight = FontWeight.ExtraBold,
                                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Text(
                                                        text = model.description,
                                                        style = MaterialTheme.typography.bodySmall.copy(
                                                            fontSize = 11.sp,
                                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                                        )
                                                    )
                                                }
                                            },
                                            leadingIcon = {
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(CircleShape)
                                                        .background(if (isSelected) EmeraldPrimary.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (isSelected) {
                                                        Icon(Icons.Default.Check, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                                                    } else {
                                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                                                    }
                                                }
                                            },
                                            onClick = {
                                                selectedGeminiModel = model.id
                                                geminiDropdownExpanded = false
                                            },
                                            modifier = Modifier
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (isSelected) EmeraldPrimary.copy(alpha = 0.10f) else Color.Transparent)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Gemini API Key Input
                            Text(
                                text = "Gemini API Key",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            OutlinedTextField(
                                value = geminiApiKey,
                                onValueChange = { geminiApiKey = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("Paste your Gemini API key (AIzaSy...)") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                visualTransformation = if (isGeminiKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                trailingIcon = {
                                    IconButton(onClick = { isGeminiKeyVisible = !isGeminiKeyVisible }) {
                                        Icon(
                                            imageVector = if (isGeminiKeyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = "Toggle Key Visibility"
                                        )
                                    }
                                },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = EmeraldPrimary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                                )
                            )
                                }
                            }
                        }
                    }
                }

                // 2C. NVIDIA NIM CUSTOM CONFIG
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = com.fasaldrishti.app.ui.theme.glassCardColors(),
                        border = BorderStroke(
                            1.dp,
                            if (primaryProvider == AiProvider.NVIDIA) SolarGold.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Memory,
                                        contentDescription = null,
                                        tint = SolarGold,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "NVIDIA NIM Engine",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                    IconButton(
                                        onClick = { apiHelpProvider = AiProvider.NVIDIA },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.HelpOutline,
                                            contentDescription = "How to get NVIDIA API key",
                                            tint = SolarGold,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FilterChip(
                                        selected = primaryProvider == AiProvider.NVIDIA,
                                        onClick = { primaryProvider = AiProvider.NVIDIA },
                                        label = { Text(if (primaryProvider == AiProvider.NVIDIA) "Primary" else "Set Primary", fontSize = 11.sp) }
                                    )
                                    IconButton(
                                        onClick = {
                                            expandedProvider = if (expandedProvider == AiProvider.NVIDIA) null else AiProvider.NVIDIA
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (expandedProvider == AiProvider.NVIDIA) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                            contentDescription = "Expand NVIDIA",
                                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(visible = expandedProvider == AiProvider.NVIDIA) {
                                Column {
                            Spacer(modifier = Modifier.height(12.dp))

                            // NVIDIA Model Dropdown
                            Text(
                                text = "Select NVIDIA Model",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            ExposedDropdownMenuBox(
                                expanded = nvidiaDropdownExpanded,
                                onExpandedChange = { nvidiaDropdownExpanded = it }
                            ) {
                                OutlinedTextField(
                                    value = selectedNvidiaModel,
                                    onValueChange = {},
                                    readOnly = true,
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = nvidiaDropdownExpanded) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = SolarGold,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                                    )
                                )
                                ExposedDropdownMenu(
                                    expanded = nvidiaDropdownExpanded,
                                    onDismissRequest = { nvidiaDropdownExpanded = false },
                                    modifier = Modifier
                                        .glassAwareShadow(8.dp, RoundedCornerShape(20.dp))
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(MaterialTheme.colorScheme.surface)
                                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), RoundedCornerShape(20.dp))
                                ) {
                                    AiConfigManager.AVAILABLE_NVIDIA_MODELS.forEach { model ->
                                        val isSelected = selectedNvidiaModel == model.id
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(
                                                            text = model.name,
                                                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                                                            color = if (isSelected) SolarGold else MaterialTheme.colorScheme.onSurface
                                                        )
                                                        if (model.isRecommended) {
                                                            Spacer(modifier = Modifier.width(6.dp))
                                                            Surface(
                                                                shape = RoundedCornerShape(6.dp),
                                                                color = SolarGold.copy(alpha = 0.15f)
                                                            ) {
                                                                Text(
                                                                    text = "★ Best",
                                                                    color = SolarGold,
                                                                    fontSize = 10.sp,
                                                                    fontWeight = FontWeight.ExtraBold,
                                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Text(
                                                        text = model.description,
                                                        style = MaterialTheme.typography.bodySmall.copy(
                                                            fontSize = 11.sp,
                                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                                        )
                                                    )
                                                }
                                            },
                                            leadingIcon = {
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(CircleShape)
                                                        .background(if (isSelected) SolarGold.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (isSelected) {
                                                        Icon(Icons.Default.Check, contentDescription = null, tint = SolarGold, modifier = Modifier.size(16.dp))
                                                    } else {
                                                        Icon(Icons.Default.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                                                    }
                                                }
                                            },
                                            onClick = {
                                                selectedNvidiaModel = model.id
                                                nvidiaDropdownExpanded = false
                                            },
                                            modifier = Modifier
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (isSelected) SolarGold.copy(alpha = 0.10f) else Color.Transparent)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // NVIDIA API Key Input
                            Text(
                                text = "NVIDIA API Key",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            OutlinedTextField(
                                value = nvidiaApiKey,
                                onValueChange = { nvidiaApiKey = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("Paste your NVIDIA API key (nvapi-...)") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                visualTransformation = if (isNvidiaKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                trailingIcon = {
                                    IconButton(onClick = { isNvidiaKeyVisible = !isNvidiaKeyVisible }) {
                                        Icon(
                                            imageVector = if (isNvidiaKeyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = "Toggle Key Visibility"
                                        )
                                    }
                                },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = SolarGold,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                                )
                            )
                                }
                            }
                        }
                    }
                }

                // 2C-2. GROQ & CLOUDFLARE CUSTOM CONFIGURATION CARDS
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = com.fasaldrishti.app.ui.theme.glassCardColors(),
                        border = BorderStroke(
                            1.dp,
                            if (primaryProvider == AiProvider.GROQ) EmeraldPrimary.copy(alpha = 0.6f)
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "Groq LPU",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    IconButton(
                                        onClick = { apiHelpProvider = AiProvider.GROQ },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.HelpOutline,
                                            contentDescription = "How to get Groq API key",
                                            tint = EmeraldPrimary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FilterChip(
                                        selected = primaryProvider == AiProvider.GROQ,
                                        onClick = { primaryProvider = AiProvider.GROQ },
                                        label = { Text(if (primaryProvider == AiProvider.GROQ) "Primary" else "Set Primary", fontSize = 11.sp) }
                                    )
                                    IconButton(
                                        onClick = {
                                            expandedProvider = if (expandedProvider == AiProvider.GROQ) null else AiProvider.GROQ
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (expandedProvider == AiProvider.GROQ) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                            contentDescription = "Expand Groq",
                                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                        )
                                    }
                                }
                            }
                            AnimatedVisibility(visible = expandedProvider == AiProvider.GROQ) {
                                Column {
                            Spacer(modifier = Modifier.height(8.dp))
                            ExposedDropdownMenuBox(
                                expanded = groqDropdownExpanded,
                                onExpandedChange = { groqDropdownExpanded = it }
                            ) {
                                OutlinedTextField(
                                    value = selectedGroqModel,
                                    onValueChange = { selectedGroqModel = it },
                                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = groqDropdownExpanded) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                ExposedDropdownMenu(
                                    expanded = groqDropdownExpanded,
                                    onDismissRequest = { groqDropdownExpanded = false },
                                    modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                                ) {
                                    AiConfigManager.AVAILABLE_GROQ_MODELS.forEach { model ->
                                        DropdownMenuItem(
                                            text = { Text("${model.name} (${model.id})", fontSize = 12.sp) },
                                            onClick = {
                                                selectedGroqModel = model.id
                                                groqDropdownExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = groqApiKey,
                                onValueChange = { groqApiKey = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("Paste your Groq API key (gsk_...)") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                visualTransformation = if (isGroqKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { isGroqKeyVisible = !isGroqKeyVisible }) {
                                        Icon(
                                            imageVector = if (isGroqKeyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = "Toggle Key Visibility"
                                        )
                                    }
                                }
                            )
                                }
                            }
                        }
                    }
                }

                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = com.fasaldrishti.app.ui.theme.glassCardColors(),
                        border = BorderStroke(
                            1.dp,
                            if (primaryProvider == AiProvider.CLOUDFLARE) SolarGold.copy(alpha = 0.6f)
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "Cloudflare Workers AI",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    IconButton(
                                        onClick = { apiHelpProvider = AiProvider.CLOUDFLARE },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.HelpOutline,
                                            contentDescription = "How to get Cloudflare API token",
                                            tint = SolarGold,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FilterChip(
                                        selected = primaryProvider == AiProvider.CLOUDFLARE,
                                        onClick = { primaryProvider = AiProvider.CLOUDFLARE },
                                        label = { Text(if (primaryProvider == AiProvider.CLOUDFLARE) "Primary" else "Set Primary", fontSize = 11.sp) }
                                    )
                                    IconButton(
                                        onClick = {
                                            expandedProvider = if (expandedProvider == AiProvider.CLOUDFLARE) null else AiProvider.CLOUDFLARE
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (expandedProvider == AiProvider.CLOUDFLARE) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                            contentDescription = "Expand Cloudflare",
                                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                        )
                                    }
                                }
                            }
                            AnimatedVisibility(visible = expandedProvider == AiProvider.CLOUDFLARE) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = cloudflareAccountId,
                                onValueChange = { cloudflareAccountId = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("Cloudflare Account ID") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = cloudflareApiToken,
                                onValueChange = { cloudflareApiToken = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("Cloudflare API Token") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                visualTransformation = if (isCfTokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { isCfTokenVisible = !isCfTokenVisible }) {
                                        Icon(
                                            imageVector = if (isCfTokenVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = "Toggle Token Visibility"
                                        )
                                    }
                                }
                            )
                            OutlinedTextField(
                                value = selectedCloudflareModel,
                                onValueChange = { selectedCloudflareModel = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("@cf/meta/llama-4-scout-17b-16e-instruct") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp)
                            )
                                }
                            }
                        }
                    }
                }

                // 2D. SAVE CONFIGURATION BUTTON
                item {
                    Button(
                        onClick = {
                            val primaryKey = when (primaryProvider) {
                                AiProvider.GEMINI -> geminiApiKey.trim()
                                AiProvider.GROQ -> groqApiKey.trim()
                                AiProvider.CLOUDFLARE -> cloudflareApiToken.trim()
                                AiProvider.NVIDIA -> nvidiaApiKey.trim()
                            }

                            if (primaryKey.isBlank()) {
                                Toast.makeText(
                                    context,
                                    "⚠️ Please enter your API key or switch to Default AI mode.",
                                    Toast.LENGTH_LONG
                                ).show()
                            } else {
                                val newConfig = AiConfigState(
                                    isCustomMode = true,
                                    primaryProvider = primaryProvider,
                                    secondaryProvider = if (primaryProvider == AiProvider.GEMINI) AiProvider.GROQ else AiProvider.GEMINI,
                                    geminiModel = selectedGeminiModel,
                                    geminiApiKey = geminiApiKey.trim(),
                                    groqModel = selectedGroqModel.trim(),
                                    groqApiKey = groqApiKey.trim(),
                                    cloudflareAccountId = cloudflareAccountId.trim(),
                                    cloudflareApiToken = cloudflareApiToken.trim(),
                                    cloudflareModel = selectedCloudflareModel.trim(),
                                    nvidiaModel = selectedNvidiaModel,
                                    nvidiaApiKey = nvidiaApiKey.trim()
                                )
                                aiConfigManager.saveConfig(newConfig)
                                Toast.makeText(context, "Custom AI Configuration Saved Successfully!", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Save,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Save Configuration",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                }

                // 2E. CHECK CUSTOM CONFIGURATION BUTTON
                item {
                    OutlinedButton(
                        onClick = {
                            diagnosticTitle = "Custom AI Diagnostics"
                            showDiagnosticDialog = true
                            isRunningDiagnostic = true
                            diagnosticResults = emptyList()

                            coroutineScope.launch {
                                val results = mutableListOf<DiagnosticResult>()

                                // Test Custom Gemini
                                val geminiRes = aiConfigManager.testGemini(selectedGeminiModel, geminiApiKey.trim())
                                results.add(geminiRes)
                                diagnosticResults = results.toList()
                                delay(400)

                                // Test Custom NVIDIA
                                val nvidiaRes = aiConfigManager.testNvidia(selectedNvidiaModel, nvidiaApiKey.trim())
                                results.add(nvidiaRes)
                                diagnosticResults = results.toList()

                                isRunningDiagnostic = false
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, EmeraldPrimary)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Troubleshoot,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Check Your Custom AI Configuration (Test)",
                            color = EmeraldPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }

    // ==========================================
    // API KEY STEP-BY-STEP HELP DIALOG
    // ==========================================
    apiHelpProvider?.let { provider ->
        val (title, portalUrl, steps) = when (provider) {
            AiProvider.GEMINI -> Triple(
                "Google Gemini API Key Guide",
                "https://aistudio.google.com/app/apikey",
                listOf(
                    "Open Google AI Studio using the button below.",
                    "Sign in with your Google account.",
                    "Tap 'Create API key' and choose a project.",
                    "Copy the key (starts with AIza...) and paste it here."
                )
            )
            AiProvider.GROQ -> Triple(
                "Groq LPU API Key Guide",
                "https://console.groq.com/keys",
                listOf(
                    "Open Groq Console using the button below.",
                    "Sign up or log in for a free account.",
                    "Go to 'API Keys' and click 'Create API Key'.",
                    "Copy the key (starts with gsk_...) and paste it here."
                )
            )
            AiProvider.CLOUDFLARE -> Triple(
                "Cloudflare Workers AI Guide",
                "https://dash.cloudflare.com/profile/api-tokens",
                listOf(
                    "Log in to Cloudflare Dashboard using the button below.",
                    "Copy your Account ID from the Workers & Pages sidebar.",
                    "Create an API Token with 'Workers AI: Read & Run' permission.",
                    "Paste both Account ID and API Token here."
                )
            )
            AiProvider.NVIDIA -> Triple(
                "NVIDIA NIM API Key Guide",
                "https://build.nvidia.com/explore/discover",
                listOf(
                    "Open NVIDIA Build portal using the button below.",
                    "Sign in or create a free NVIDIA developer account.",
                    "Select any vision model and click 'Get API Key'.",
                    "Copy the key (starts with nvapi-...) and paste it here."
                )
            )
        }
        val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
        Dialog(
            onDismissRequest = { apiHelpProvider = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(0.92f),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        IconButton(onClick = { apiHelpProvider = null }) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EmeraldPrimary.copy(alpha = 0.1f)
                    ) {
                        Text(
                            text = portalUrl,
                            fontSize = 11.5.sp,
                            color = EmeraldPrimary,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                    steps.forEachIndexed { idx, step ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "${idx + 1}.",
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary,
                                fontSize = 13.sp
                            )
                            Text(
                                text = step,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.8.sp, lineHeight = 18.sp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(androidx.compose.ui.text.AnnotatedString(portalUrl))
                                android.widget.Toast.makeText(context, "Website link copied", android.widget.Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Copy Link", fontSize = 12.5.sp)
                        }
                        Button(
                            onClick = {
                                try {
                                    val intent = android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        android.net.Uri.parse(portalUrl)
                                    )
                                    context.startActivity(intent)
                                } catch (_: Exception) {
                                    android.widget.Toast.makeText(context, "Unable to open browser", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                        ) {
                            Text("Open Site", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                        }
                    }
                }
            }
        }
    }

    // ==========================================
    // DIAGNOSTIC RESULTS MODAL DIALOG
    // ==========================================
    if (showDiagnosticDialog) {
        Dialog(
            onDismissRequest = {
                if (!isRunningDiagnostic) showDiagnosticDialog = false
            },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .padding(vertical = 24.dp),
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldPrimary.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.HealthAndSafety,
                                    contentDescription = null,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = diagnosticTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                                )
                                Text(
                                    text = if (isRunningDiagnostic) "Pinging AI server endpoints..." else "Test completed",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                    )
                                )
                            }
                        }

                        if (!isRunningDiagnostic) {
                            IconButton(onClick = { showDiagnosticDialog = false }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close"
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    if (diagnosticResults.isEmpty() && isRunningDiagnostic) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 30.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = EmeraldPrimary,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            diagnosticResults.forEach { result ->
                                DiagnosticItemCard(result = result)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = { showDiagnosticDialog = false },
                        enabled = !isRunningDiagnostic,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Text(
                            text = if (isRunningDiagnostic) "Testing..." else "Done",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DefaultEngineItem(
    title: String,
    subtitle: String,
    icon: ImageVector,
    badge: String,
    badgeColor: Color
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(badgeColor.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = badgeColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = badgeColor.copy(alpha = 0.15f)
            ) {
                Text(
                    text = badge,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 10.sp,
                        color = badgeColor
                    )
                )
            }
        }
    }
}

@Composable
private fun PriorityOptionCard(
    title: String,
    subtitle: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) EmeraldPrimary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(
            1.dp,
            if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(
                selected = isSelected,
                onClick = onClick,
                colors = RadioButtonDefaults.colors(selectedColor = EmeraldPrimary)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.onSurface
                    )
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                )
            }
        }
    }
}

@Composable
private fun DiagnosticItemCard(result: DiagnosticResult) {
    val statusColor = if (result.isSuccess) EmeraldPrimary else Color(0xFFEF4444)
    val statusIcon = if (result.isSuccess) Icons.Default.CheckCircle else Icons.Default.Cancel

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = statusColor.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = statusIcon,
                contentDescription = null,
                tint = statusColor,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = result.provider.displayName,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold)
                    )
                    Text(
                        text = result.model,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = result.message,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.5.sp,
                        color = if (result.isSuccess) EmeraldPrimary else statusColor
                    )
                )
            }
        }
    }
}
