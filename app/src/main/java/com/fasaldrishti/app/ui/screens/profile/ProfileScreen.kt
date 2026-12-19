package com.fasaldrishti.app.ui.screens.profile

import com.fasaldrishti.app.ui.theme.glassAwareShadow

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.fasaldrishti.app.data.remote.UpdateManager
import com.fasaldrishti.app.ui.screens.auth.AuthViewModel
import com.fasaldrishti.app.ui.theme.*

import com.fasaldrishti.app.domain.model.ScanRecord
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(
    authViewModel: AuthViewModel,
    updateManager: UpdateManager,
    scans: List<ScanRecord> = emptyList(),
    onNavigateToHistory: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToAbout: () -> Unit,
    onNavigateToReminders: () -> Unit = {},
    hasUntranslatedReminders: Boolean = false,
    onClearAllScans: () -> Unit = {},
    onClearChatHistory: () -> Unit = {},
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val strings = com.fasaldrishti.app.ui.localization.LocalAppStrings.current
    val authState by authViewModel.uiState.collectAsState()
    val user = authState.user
    val updateInfo by updateManager.updateInfo.collectAsState()
    val chatManager = remember { com.fasaldrishti.app.data.local.LocalChatManager(context) }
    var chatStorageInfo by remember { mutableStateOf(chatManager.getChatStorageSizeFormatted()) }
    var chatMsgCount by remember { mutableIntStateOf(chatManager.getChatMessageCount()) }
    val toolHistoryManager = remember(context) { com.fasaldrishti.app.data.local.LocalToolHistoryManager(context) }
    val savedToolReports by toolHistoryManager.reports.collectAsState()
    var toolStorageInfo by remember(savedToolReports) { mutableStateOf(toolHistoryManager.getStorageSizeFormatted()) }
    var showClearDialog by remember { mutableStateOf(false) }
    var showClearChatDialog by remember { mutableStateOf(false) }
    var showClearToolReportsDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showTermsDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }

    val totalScans = scans.size
    val healthyCount = scans.count { it.severity.equals("none", ignoreCase = true) || it.diseaseName.contains("healthy", ignoreCase = true) }
    val treatedCount = scans.count { !it.severity.equals("none", ignoreCase = true) && !it.diseaseName.contains("healthy", ignoreCase = true) }

    if (showTermsDialog) {
        AlertDialog(
            onDismissRequest = { showTermsDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Description,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Terms & Conditions", fontWeight = FontWeight.ExtraBold)
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "1. Agricultural Advisory Disclaimer",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                    )
                    Text(
                        text = "Fasal Drishti AI is designed as a digital agronomic decision-support system. While our dual-layer AI models strive for highest precision, farmers and users are advised to verify critical chemical applications with local agricultural extension officers or certified KVK agronomists.",
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f), lineHeight = 18.sp)
                    )

                    Text(
                        text = "2. Safe Chemical Handling",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                    )
                    Text(
                        text = "Always wear protective gloves and masks when preparing and spraying chemical fungicides or pesticides. Dispose of empty containers safely following statutory environmental guidelines.",
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f), lineHeight = 18.sp)
                    )

                    Text(
                        text = "3. Free & Open Access",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                    )
                    Text(
                        text = "Fasal Drishti AI is distributed completely free of charge for Indian farmers, agricultural students, and researchers. Commercial resale of this app without open-source attribution is prohibited.",
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f), lineHeight = 18.sp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { showTermsDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text("I Understand", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Privacy Policy", fontWeight = FontWeight.ExtraBold)
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "1. User Privacy & Local Data",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                    )
                    Text(
                        text = "Fasal Drishti AI prioritizes user privacy. All crop diagnostic histories, AI tool reports, and AI Advisor chats are stored locally on your device. Optional private cloud backups (100 MB for crop scans and 20 MB for AI tool reports & chats) remain OFF until you enable them.",
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f), lineHeight = 18.sp)
                    )

                    Text(
                        text = "2. Permissions Usage",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                    )
                    Text(
                        text = "Camera permission is used strictly in real-time for optical leaf inspection. Audio microphone permission is activated only when you choose to ask queries via voice to AI Advisor.",
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f), lineHeight = 18.sp)
                    )

                    Text(
                        text = "3. Zero Ads & Telemetry Leaks",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                    )
                    Text(
                        text = "The application contains zero third-party ads, zero tracking scripts, and never monetizes or sells farmer agricultural records to commercial entities.",
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f), lineHeight = 18.sp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { showPrivacyDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text("Got It", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(strings.profileClearScansTitle, fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to permanently clear all crop scans from your phone and cloud backup? This action cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAllScans()
                        showClearDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(strings.applyButton, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(strings.chatCancelButton)
                }
            }
        )
    }

    val scope = rememberCoroutineScope()
    val app = context.applicationContext as? com.fasaldrishti.app.FasalDrishtiApp
    val aiDataBackupClient = remember(context) { com.fasaldrishti.app.data.remote.AiDataBackupClient(context) }

    fun syncAiBackupIfConfigured() {
        val supa = app?.supabaseManager ?: return
        val current = supa.currentUser.value ?: return
        if (current.isGuest) return
        if (aiDataBackupClient.isConfigured()) {
            scope.launch {
                val token = supa.getValidAccessToken()
                val hasAnyLocal = toolHistoryManager.getReportCount() > 0 || chatManager.getChatMessageCount() > 0
                if (hasAnyLocal) {
                    aiDataBackupClient.syncBackup(token, current.id)
                } else {
                    aiDataBackupClient.clearCloudBackup(token, current.id)
                }
            }
        }
    }

    if (showClearToolReportsDialog) {
        AlertDialog(
            onDismissRequest = { showClearToolReportsDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Clear AI Tool Reports?", fontWeight = FontWeight.Bold) },
            text = { Text("This permanently deletes Mandi Profit Advisor, Govt Schemes, Soil Health & Medicine Scanner reports from both your device and cloud AI backup. Your Crop Scan History stays completely safe.") },
            confirmButton = {
                Button(
                    onClick = {
                        toolHistoryManager.clearAllReports()
                        toolStorageInfo = "0 KB"
                        syncAiBackupIfConfigured()
                        showClearToolReportsDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Clear Reports", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearToolReportsDialog = false }) {
                    Text(strings.chatCancelButton)
                }
            }
        )
    }

    if (showClearChatDialog) {
        AlertDialog(
            onDismissRequest = { showClearChatDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(strings.chatClearHistoryTitle, fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to permanently clear all AI chat messages from both your device and cloud AI backup? Your Crop Scans stay safe.") },
            confirmButton = {
                Button(
                    onClick = {
                        onClearChatHistory()
                        chatStorageInfo = "0 KB"
                        chatMsgCount = 0
                        syncAiBackupIfConfigured()
                        showClearChatDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(strings.chatClearHistoryButton, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearChatDialog = false }) {
                    Text(strings.chatCancelButton)
                }
            }
        )
    }
    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        tint = CrimsonCoral,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Sign Out", fontWeight = FontWeight.ExtraBold)
                }
            },
            text = { Text("Are you sure you want to sign out from your account?") },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutDialog = false
                        onLogout()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Yes", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text("No")
                }
            }
        )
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
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.profileTitle,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 22.sp
                    )
                )

                Box {
                    IconButton(
                        onClick = onNavigateToSettings,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (updateInfo.hasUpdate) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .align(Alignment.TopEnd)
                                .offset(x = (-2).dp, y = (2).dp)
                                .clip(CircleShape)
                                .background(CrimsonCoral)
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
                top = (innerPadding.calculateTopPadding() - 6.dp).coerceAtLeast(0.dp),
                bottom = 116.dp
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // 1. HERO PROFILE CARD
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassAwareShadow(8.dp, RoundedCornerShape(26.dp)),
                    shape = RoundedCornerShape(26.dp),
                    colors = com.fasaldrishti.app.ui.theme.glassCardColors(),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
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
                                .border(2.dp, Color.White.copy(alpha = 0.8f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!user?.avatarUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = user?.avatarUrl,
                                    contentDescription = "User Avatar",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                androidx.compose.foundation.Image(
                                    painter = androidx.compose.ui.res.painterResource(id = com.fasaldrishti.app.R.drawable.app_logo),
                                    contentDescription = "Fasal Drishti Logo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = user?.name ?: "Kisan / Agronomist",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 20.sp
                            )
                        )

                        Text(
                            text = user?.email ?: "kisan.farmer@gmail.com",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                fontSize = 13.sp
                            )
                        )
                    }
                }
            }

            // 2. STATS ROW
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatCard(
                        title = "Scans",
                        value = "$totalScans",
                        icon = Icons.Default.CameraAlt,
                        color = EmeraldPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    StatCard(
                        title = "Healthy",
                        value = "$healthyCount",
                        icon = Icons.Default.Spa,
                        color = NeonLime,
                        modifier = Modifier.weight(1f)
                    )
                    StatCard(
                        title = "Treated",
                        value = "$treatedCount",
                        icon = Icons.Default.MedicalServices,
                        color = SolarGold,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 4. QUICK ACCESS CARD
            item {
                Text(
                    text = "QUICK ACCESS",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.52f)
                    ),
                    modifier = Modifier.padding(start = 6.dp, top = 2.dp)
                )
            }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = com.fasaldrishti.app.ui.theme.glassCardColors(),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                ) {
                    Column(modifier = Modifier.padding(6.dp)) {
                        ProfileTile(
                            icon = Icons.Default.NotificationsActive,
                            title = "Farm Reminders",
                            subtitle = "Crop spray schedules & field monitoring",
                            hasBadge = hasUntranslatedReminders,
                            onClick = onNavigateToReminders,
                            tint = EmeraldPrimary
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f), modifier = Modifier.padding(horizontal = 14.dp))
                        ProfileTile(
                            icon = Icons.Default.History,
                            title = "My Scan History",
                            subtitle = "View past diagnoses & prescriptions",
                            onClick = onNavigateToHistory
                        )
                    }
                }
            }

            // 5. LEGAL & SUPPORT CARD
            item {
                Text(
                    text = "SUPPORT & LEGAL",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.52f)
                    ),
                    modifier = Modifier.padding(start = 6.dp, top = 6.dp)
                )
            }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = com.fasaldrishti.app.ui.theme.glassCardColors(),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                ) {
                    Column(modifier = Modifier.padding(6.dp)) {
                        ProfileTile(
                            icon = Icons.Default.Description,
                            title = "Terms & Conditions",
                            subtitle = "Advisory disclaimer & usage guidelines",
                            onClick = { showTermsDialog = true },
                            tint = EmeraldPrimary
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f), modifier = Modifier.padding(horizontal = 14.dp))
                        ProfileTile(
                            icon = Icons.Default.Security,
                            title = "Privacy Policy",
                            subtitle = "User data safety & zero telemetry",
                            onClick = { showPrivacyDialog = true },
                            tint = EmeraldPrimary
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f), modifier = Modifier.padding(horizontal = 14.dp))
                        ProfileTile(
                            icon = Icons.Default.Info,
                            title = "About",
                            subtitle = "Architecture, team & project credits",
                            onClick = onNavigateToAbout,
                            tint = EmeraldPrimary
                        )
                    }
                }
            }

            // 6. DATA & PRIVACY (SEPARATED DESTRUCTIVE ACTIONS)
            item {
                Text(
                    text = "DATA & PRIVACY",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        color = CrimsonCoral.copy(alpha = 0.8f)
                    ),
                    modifier = Modifier.padding(start = 6.dp, top = 6.dp)
                )
            }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = com.fasaldrishti.app.ui.theme.glassCardColors(),
                    border = androidx.compose.foundation.BorderStroke(1.dp, CrimsonCoral.copy(alpha = 0.28f))
                ) {
                    Column(modifier = Modifier.padding(6.dp)) {
                        ProfileTile(
                            icon = Icons.Default.ChatBubbleOutline,
                            title = "Clear AI Chat History",
                            subtitle = "Permanently remove device & cloud chat messages",
                            extraSubtitle = "💾 $chatStorageInfo  •  $chatMsgCount messages",
                            onClick = { showClearChatDialog = true },
                            tint = CrimsonCoral
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f), modifier = Modifier.padding(horizontal = 14.dp))
                        ProfileTile(
                            icon = Icons.Default.AutoAwesome,
                            title = "Clear AI Tool Reports",
                            subtitle = "Remove Mandi, Govt Schemes, Soil & Medicine from device & cloud",
                            extraSubtitle = "💾 $toolStorageInfo  •  ${savedToolReports.size} reports",
                            onClick = { showClearToolReportsDialog = true },
                            tint = CrimsonCoral
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f), modifier = Modifier.padding(horizontal = 14.dp))
                        ProfileTile(
                            icon = Icons.Default.DeleteSweep,
                            title = "Clear All Scan History",
                            subtitle = "Permanently remove device & cloud records",
                            onClick = { showClearDialog = true },
                            tint = CrimsonCoral
                        )
                    }
                }
            }

            // 7. STANDALONE SIGN OUT BUTTON
            item {
                OutlinedButton(
                    onClick = { showLogoutDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(1.2.dp, CrimsonCoral.copy(alpha = 0.55f))
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        tint = CrimsonCoral,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Sign Out",
                        color = CrimsonCoral,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun StatCard(
    title: String,
    value: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp
                )
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    fontSize = 11.sp
                )
            )
        }
    }
}

@Composable
private fun ProfileTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    extraSubtitle: String? = null,
    hasBadge: Boolean = false,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                )
                if (hasBadge) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFE53935))
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp
                )
            )
            if (!extraSubtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = extraSubtitle,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
            modifier = Modifier.size(18.dp)
        )
    }
}
