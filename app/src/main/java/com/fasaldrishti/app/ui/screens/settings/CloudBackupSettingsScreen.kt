package com.fasaldrishti.app.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.fasaldrishti.app.data.local.CloudBackupPreferences
import com.fasaldrishti.app.data.remote.CloudScanItem
import com.fasaldrishti.app.data.remote.SupabaseManager
import com.fasaldrishti.app.domain.repository.ScanRepository
import com.fasaldrishti.app.ui.theme.EmeraldPrimary
import com.fasaldrishti.app.ui.theme.glassBorder
import com.fasaldrishti.app.ui.theme.glassCardColors
import com.fasaldrishti.app.ui.theme.glassTopBarContainerColor
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudBackupSettingsScreen(
    cloudBackupPreferences: CloudBackupPreferences,
    scanRepository: ScanRepository,
    supabaseManager: SupabaseManager,
    onNavigateBack: () -> Unit,
    onNavigateToLogin: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val isBackupEnabled by cloudBackupPreferences.isBackupEnabled.collectAsState()
    val currentUser by supabaseManager.currentUser.collectAsState()
    val isSignedIn = currentUser != null && currentUser?.isGuest == false

    var usedBytes by remember { mutableLongStateOf(0L) }
    var isLoadingQuota by remember { mutableStateOf(true) }
    var isSyncingNow by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    var showCloudData by remember { mutableStateOf(false) }
    var isLoadingCloudList by remember { mutableStateOf(false) }
    var cloudScans by remember { mutableStateOf<List<CloudScanItem>>(emptyList()) }
    var itemPendingDelete by remember { mutableStateOf<CloudScanItem?>(null) }
    var showGuestAlert by remember { mutableStateOf(false) }

    val maxBytes = CloudBackupPreferences.MAX_QUOTA_BYTES

    fun refreshQuotaAndList(loadList: Boolean = showCloudData) {
        if (!isSignedIn) {
            usedBytes = 0L
            isLoadingQuota = false
            cloudScans = emptyList()
            return
        }
        scope.launch {
            isLoadingQuota = true
            usedBytes = scanRepository.getCloudUsedBytes()
            isLoadingQuota = false
            if (loadList) {
                isLoadingCloudList = true
                cloudScans = scanRepository.fetchCloudScansList()
                isLoadingCloudList = false
            }
        }
    }

    LaunchedEffect(isSignedIn) {
        refreshQuotaAndList(false)
    }

    val rawProgress = (usedBytes.toFloat() / maxBytes.toFloat()).coerceIn(0f, 1f)
    // Ensure non-zero usage (even a few KB) shows a visible minimum bar segment
    val progress = if (usedBytes > 0L) rawProgress.coerceAtLeast(0.03f) else 0f
    val progressColor = when {
        progress >= 0.95f -> Color(0xFFEF4444)
        progress >= 0.80f -> Color(0xFFF59E0B)
        else -> EmeraldPrimary
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Cloud Backup",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = glassTopBarContainerColor()
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            // 1. Storage Quota Card (100 MB)
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = glassCardColors(),
                    border = glassBorder(BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Cloud Storage Quota",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isLoadingQuota) "Checking..." else "${formatStorageSize(usedBytes)} / 100 MB",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = progressColor
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp)),
                            color = progressColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (isSignedIn) {
                                "Each account includes 100 MB of private cloud backup for crop scan photos and reports."
                            } else {
                                "Sign in with Google or GitHub to use your 100 MB cloud backup."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                }
            }

            // 2. Backup Toggle Card
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = glassCardColors(),
                    border = glassBorder(BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (isBackupEnabled && isSignedIn) EmeraldPrimary.copy(alpha = 0.16f)
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isBackupEnabled && isSignedIn) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                        contentDescription = null,
                                        tint = if (isBackupEnabled && isSignedIn) EmeraldPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Auto Cloud Backup",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (isBackupEnabled && isSignedIn) {
                                            "On • Syncs offline & new scans"
                                        } else {
                                            "Off • New scans stay on this phone"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                                    )
                                }
                            }

                            Switch(
                                checked = isBackupEnabled && isSignedIn,
                                onCheckedChange = { wantEnable ->
                                    if (!isSignedIn) {
                                        showGuestAlert = true
                                        return@Switch
                                    }
                                    cloudBackupPreferences.setBackupEnabled(wantEnable)
                                    if (wantEnable) {
                                        // Enqueue WorkManager job so uploads finish even if app is closed
                                        com.fasaldrishti.app.worker.CloudBackupWorker.enqueueNow(context)
                                        scope.launch {
                                            isSyncingNow = true
                                            statusMessage = "Backing up local scans to cloud..."
                                            val res = scanRepository.syncPendingScansToCloud()
                                            isSyncingNow = false
                                            if (res.quotaExceeded) {
                                                com.fasaldrishti.app.worker.CloudBackupWorker.notifyQuotaFull(context, force = true)
                                            }
                                            statusMessage = when {
                                                res.quotaExceeded -> "100 MB limit reached. Uploaded ${res.uploaded} scan(s). Delete old cloud scans to free space."
                                                res.failed > 0 && res.uploaded > 0 -> "Backed up ${res.uploaded} scan(s); ${res.failed} failed to upload."
                                                res.failed > 0 -> "Upload failed for ${res.failed} scan(s). Will retry in background."
                                                res.uploaded > 0 -> "Backed up ${res.uploaded} local scan(s) to cloud."
                                                else -> "All local scans are already backed up."
                                            }
                                            refreshQuotaAndList(showCloudData)
                                        }
                                    } else {
                                        statusMessage = "Backup paused. Previously uploaded scans remain safe in the cloud."
                                    }
                                }
                            )
                        }

                        if (isSyncingNow) {
                            Spacer(modifier = Modifier.height(12.dp))
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = EmeraldPrimary
                            )
                        }

                        statusMessage?.let { msg ->
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = EmeraldPrimary.copy(alpha = 0.1f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        if (!isSignedIn) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = onNavigateToLogin,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Sign In to Enable Cloud Backup")
                            }
                        }
                    }
                }
            }

            // 3. Collapsible "View & Manage Cloud Data" Section
            if (isSignedIn) {
                item {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = glassCardColors(),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showCloudData = !showCloudData
                                        if (showCloudData) {
                                            refreshQuotaAndList(true)
                                        }
                                    }
                                    .padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.CloudUpload,
                                        contentDescription = null,
                                        tint = EmeraldPrimary
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "View & Manage Cloud Data",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Inspect or delete specific backed-up scans",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = if (showCloudData) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null
                                )
                            }

                            AnimatedVisibility(visible = showCloudData) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                                ) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                                    Spacer(modifier = Modifier.height(10.dp))

                                    if (isLoadingCloudList) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            repeat(3) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    com.fasaldrishti.app.ui.components.ShimmerBox(
                                                        modifier = Modifier.size(52.dp),
                                                        shape = RoundedCornerShape(12.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(12.dp))
                                                    Column(
                                                        modifier = Modifier.weight(1f),
                                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        com.fasaldrishti.app.ui.components.ShimmerBox(
                                                            modifier = Modifier
                                                                .fillMaxWidth(0.7f)
                                                                .height(14.dp)
                                                        )
                                                        com.fasaldrishti.app.ui.components.ShimmerBox(
                                                            modifier = Modifier
                                                                .fillMaxWidth(0.45f)
                                                                .height(11.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    } else if (cloudScans.isEmpty()) {
                                        Text(
                                            text = "No scans backed up to the cloud yet.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                            modifier = Modifier.padding(vertical = 12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (showCloudData && !isLoadingCloudList && cloudScans.isNotEmpty()) {
                    items(cloudScans, key = { it.id }) { item ->
                        CloudScanRow(
                            item = item,
                            onDeleteClick = { itemPendingDelete = item }
                        )
                    }
                }
            }
        }
    }

    if (showGuestAlert) {
        AlertDialog(
            onDismissRequest = { showGuestAlert = false },
            title = { Text("Sign In Required") },
            text = {
                Text("Cloud backup ties your 100 MB storage to your Google or GitHub account so your scans can be restored after reinstalling the app.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showGuestAlert = false
                        onNavigateToLogin()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text("Sign In")
                }
            },
            dismissButton = {
                TextButton(onClick = { showGuestAlert = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    itemPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { itemPendingDelete = null },
            title = { Text("Delete Backed-Up Scan?") },
            text = {
                Text("Choose whether to remove \"${target.cropName} — ${target.diseaseName}\" only from the cloud (frees quota and won't re-upload) or from both Cloud and Phone.")
            },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = {
                            val chosen = target
                            itemPendingDelete = null
                            scope.launch {
                                val ok = scanRepository.deleteFromCloudOnly(
                                    chosen.id,
                                    chosen.b2FileId,
                                    chosen.b2FileName
                                )
                                statusMessage = if (ok) {
                                    "Deleted from cloud. Local copy kept and excluded from auto-backup."
                                } else {
                                    "Could not delete from cloud. Check your internet connection."
                                }
                                refreshQuotaAndList(true)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Text("Delete from Cloud Only")
                    }
                    OutlinedButton(
                        onClick = {
                            val chosen = target
                            itemPendingDelete = null
                            scope.launch {
                                val ok = scanRepository.deleteFromCloudAndLocal(
                                    chosen.id,
                                    chosen.b2FileId,
                                    chosen.b2FileName
                                )
                                statusMessage = if (ok) {
                                    "Deleted from both Cloud and Phone."
                                } else {
                                    "Could not delete from cloud. Check your internet connection."
                                }
                                refreshQuotaAndList(true)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444))
                    ) {
                        Text("Delete from Cloud & Phone")
                    }
                    TextButton(
                        onClick = { itemPendingDelete = null },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Cancel")
                    }
                }
            }
        )
    }
}

@Composable
private fun CloudScanRow(
    item: CloudScanItem,
    onDeleteClick: () -> Unit
) {
    val dateStr = remember(item.timestamp) {
        SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(item.timestamp))
    }
    val sizeLabel = remember(item.imageSizeBytes) {
        if (item.imageSizeBytes > 0L) formatStorageSize(item.imageSizeBytes) else "Cloud record"
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = glassCardColors(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = item.imageUrl,
                contentDescription = item.cropName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${item.cropName} • ${item.diseaseName}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$sizeLabel • $dateStr",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onDeleteClick) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete from cloud",
                    tint = Color(0xFFEF4444)
                )
            }
        }
    }
}

private fun formatStorageSize(bytes: Long): String {
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    }
}
