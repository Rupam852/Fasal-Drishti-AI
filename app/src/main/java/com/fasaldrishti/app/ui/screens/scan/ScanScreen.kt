package com.fasaldrishti.app.ui.screens.scan

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fasaldrishti.app.domain.model.ScanRecord
import com.fasaldrishti.app.ui.theme.EmeraldPrimary
import com.fasaldrishti.app.ui.theme.SolarGold
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun ScanScreen(
    viewModel: ScanViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToAnalyzing: (String) -> Unit,
    onScanComplete: (ScanRecord) -> Unit,
    languageManager: com.fasaldrishti.app.data.local.LanguageManager? = null,
    networkMonitor: com.fasaldrishti.app.util.NetworkMonitor? = null,
    scanSettingsManager: com.fasaldrishti.app.data.local.ScanSettingsManager? = null
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val currentAppLanguage by languageManager?.currentLanguage?.collectAsState()
        ?: remember { mutableStateOf(com.fasaldrishti.app.data.local.AppLanguage.ENGLISH) }
    val strings = com.fasaldrishti.app.ui.localization.getAppStrings(currentAppLanguage)

    val isNetworkConnected by networkMonitor?.isConnected?.collectAsState()
        ?: remember { mutableStateOf(false) }
    val isOnlineVerificationEnabled by scanSettingsManager?.isOnlineVerificationEnabled?.collectAsState()
        ?: remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        com.fasaldrishti.app.worker.CropReminderWorker.dismissInactivityNotification(context)
    }

    val isOfflineModeActive = !isNetworkConnected || !isOnlineVerificationEnabled
    var showOfflineAlert by rememberSaveable { mutableStateOf(true) }

    // Flash cycles cleanly: OFF -> AUTO -> ON
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    val imageCapture = remember { ImageCapture.Builder().build() }

    var showShutterFlash by remember { mutableStateOf(false) }
    var showHelperText by remember { mutableStateOf(true) }
    var showTipsDialog by remember { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }

    // Tap-to-focus ring state
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }
    var focusTapTrigger by remember { mutableIntStateOf(0) }

    val flashAlpha by animateFloatAsState(
        targetValue = if (showShutterFlash) 0.55f else 0f,
        animationSpec = tween(durationMillis = if (showShutterFlash) 60 else 160),
        label = "shutter_flash"
    )
    val shutterScale by animateFloatAsState(
        targetValue = if (isCapturing) 0.90f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "shutter_scale"
    )

    LaunchedEffect(showShutterFlash) {
        if (showShutterFlash) {
            delay(110)
            showShutterFlash = false
        }
    }

    LaunchedEffect(Unit) {
        delay(4500)
        showHelperText = false
    }

    LaunchedEffect(focusTapTrigger) {
        if (focusTapOffset != null) {
            delay(1100)
            focusTapOffset = null
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            try {
                val inputStream = context.contentResolver.openInputStream(it)
                val tempFile = File.createTempFile("gallery_crop_", ".jpg", context.cacheDir)
                val outputStream = java.io.FileOutputStream(tempFile)
                inputStream?.copyTo(outputStream)
                inputStream?.close()
                outputStream.close()
                onNavigateToAnalyzing(tempFile.absolutePath)
            } catch (_: Exception) {
                android.widget.Toast.makeText(
                    context,
                    "Unable to load selected image",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // 1. Fullscreen Camera Preview with Zoom + Tap-to-Focus
        CameraPreviewView(
            modifier = Modifier.fillMaxSize(),
            imageCapture = imageCapture,
            lensFacing = lensFacing,
            flashMode = flashMode,
            zoomRatio = zoomRatio,
            onFocusTap = { offset ->
                focusTapOffset = offset
                focusTapTrigger++
            }
        )

        // 2. Spotlight Scrim + Rounded L-Bracket Viewfinder
        ScanFrameOverlay()

        // 3. Tap-to-Focus Ring Indicator
        focusTapOffset?.let { pt ->
            FocusRingIndicator(offset = pt, key = focusTapTrigger)
        }

        // 4. Sunlight-Friendly Top Gradient Scrim
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.62f), Color.Transparent)
                    )
                )
        )

        // 5. Sunlight-Friendly Bottom Gradient Scrim
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                    )
                )
        )

        // 6. Soft Fade Shutter Flash (never blocks screen solid white)
        if (flashAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = flashAlpha))
            )
        }

        // 7. Top Clean Floating Controls Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Back Button
            Surface(
                onClick = onNavigateBack,
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.48f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Clean Status Pill
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color.Black.copy(alpha = 0.50f),
                    border = BorderStroke(
                        1.dp,
                        if (isOfflineModeActive) SolarGold.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.22f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isOfflineModeActive) SolarGold else EmeraldPrimary)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isOfflineModeActive) "Offline • 62 Classes" else "Leaf Scanner",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                letterSpacing = 0.3.sp
                            ),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Right Pair: Tips (?) + Flash (Off/Auto/On)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    onClick = { showTipsDialog = true },
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.48f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.HelpOutline,
                            contentDescription = "Photo tips",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                Surface(
                    onClick = {
                        flashMode = when (flashMode) {
                            ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_AUTO
                            ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                            else -> ImageCapture.FLASH_MODE_OFF
                        }
                    },
                    shape = CircleShape,
                    color = if (flashMode == ImageCapture.FLASH_MODE_OFF) Color.Black.copy(alpha = 0.48f) else SolarGold.copy(alpha = 0.25f),
                    border = BorderStroke(
                        1.dp,
                        if (flashMode == ImageCapture.FLASH_MODE_OFF) Color.White.copy(alpha = 0.22f) else SolarGold.copy(alpha = 0.8f)
                    ),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = when (flashMode) {
                                ImageCapture.FLASH_MODE_ON -> Icons.Default.FlashOn
                                ImageCapture.FLASH_MODE_AUTO -> Icons.Default.FlashAuto
                                else -> Icons.Default.FlashOff
                            },
                            contentDescription = "Flash mode",
                            tint = if (flashMode == ImageCapture.FLASH_MODE_OFF) Color.White else SolarGold,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }

        // 8. Offline Mode Smart Alert Banner (Multilingual & Dismissible)
        AnimatedVisibility(
            visible = isOfflineModeActive && showOfflineAlert,
            enter = fadeIn() + slideInVertically(initialOffsetY = { -it / 2 }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { -it / 2 }),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 66.dp, start = 16.dp, end = 16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.Black.copy(alpha = 0.80f),
                border = BorderStroke(1.dp, SolarGold.copy(alpha = 0.65f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(SolarGold.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.OfflineBolt,
                            contentDescription = null,
                            tint = SolarGold,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.cameraOfflineAlertTitle,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = SolarGold,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.5.sp
                            )
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = strings.cameraOfflineAlertDesc,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = Color.White.copy(alpha = 0.90f),
                                fontSize = 11.sp,
                                lineHeight = 14.sp
                            )
                        )
                    }
                    IconButton(
                        onClick = { showOfflineAlert = false },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss",
                            tint = Color.White.copy(alpha = 0.75f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // 9. Clean Farmer-Friendly Guide Pill
        AnimatedVisibility(
            visible = showHelperText && (!isOfflineModeActive || !showOfflineAlert),
            enter = fadeIn() + slideInVertically(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 68.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.Black.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CenterFocusStrong,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Place one leaf inside the frame",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    )
                }
            }
        }

        // 10. Bottom Controls (Zoom Pill + Gallery / Calm Shutter / Flip Lens)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1x / 2x Zoom Pill (great for inspecting small leaf spots)
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.Black.copy(alpha = 0.50f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(1f to "1x", 2f to "2x").forEach { (ratio, label) ->
                        val active = zoomRatio == ratio
                        Surface(
                            onClick = { zoomRatio = ratio },
                            shape = CircleShape,
                            color = if (active) Color.White else Color.Transparent,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = if (active) Color.Black else Color.White,
                                        fontSize = 11.5.sp
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Shutter Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 36.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Gallery Picker
                Surface(
                    onClick = { galleryLauncher.launch("image/*") },
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.52f),
                    border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.30f)),
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = "Gallery",
                            tint = Color.White,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }

                // Calm Modern Shutter Button (Crisp White Ring + Emerald Accent Dot)
                Box(
                    modifier = Modifier
                        .size(78.dp)
                        .scale(shutterScale)
                        .border(3.5.dp, Color.White, CircleShape)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.96f))
                        .clickable(enabled = !isCapturing) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            isCapturing = true
                            showShutterFlash = true
                            takePhoto(
                                context = context,
                                imageCapture = imageCapture,
                                onImageCaptured = { file ->
                                    isCapturing = false
                                    onNavigateToAnalyzing(file.absolutePath)
                                },
                                onError = {
                                    isCapturing = false
                                    android.widget.Toast.makeText(
                                        context,
                                        "Camera capture failed. Please try again.",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isCapturing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            color = EmeraldPrimary,
                            strokeWidth = 3.dp
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(EmeraldPrimary)
                        )
                    }
                }

                // Flip Camera Lens
                Surface(
                    onClick = {
                        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                            CameraSelector.LENS_FACING_FRONT
                        } else {
                            CameraSelector.LENS_FACING_BACK
                        }
                    },
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.52f),
                    border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.30f)),
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.FlipCameraAndroid,
                            contentDescription = "Flip Lens",
                            tint = Color.White,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
            }
        }
    }

    if (showTipsDialog) {
        AlertDialog(
            onDismissRequest = { showTipsDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Spa, contentDescription = null, tint = EmeraldPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Best Scan Photo Tips", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ScanTipRow(Icons.Default.WbSunny, "Good Natural Light", "Avoid harsh shadows or very dark areas on the leaf.")
                    ScanTipRow(Icons.Default.FilterCenterFocus, "Single Affected Leaf", "Keep one leaf centered inside the rounded frame.")
                    ScanTipRow(Icons.Default.TouchApp, "Tap to Focus & Use 2x", "Tap the leaf to lock sharp focus on small spots.")
                }
            },
            confirmButton = {
                Button(
                    onClick = { showTipsDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text("Got It", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun ScanTipRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = EmeraldPrimary.copy(alpha = 0.14f),
            modifier = Modifier.size(34.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
            }
        }
        Column {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    fontSize = 12.sp
                )
            )
        }
    }
}

/**
 * Spotlight dimmed outer scrim + smooth rounded L-bracket viewfinder corners.
 */
@Composable
private fun ScanFrameOverlay() {
    val infiniteTransition = rememberInfiniteTransition(label = "ReticlePulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.78f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "PulseAlpha"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val frameWidth = size.width * 0.80f
        val frameHeight = size.height * 0.44f
        val left = (size.width - frameWidth) / 2f
        val top = (size.height - frameHeight) / 2.25f
        val right = left + frameWidth
        val bottom = top + frameHeight

        val cornerRadius = 24.dp.toPx()
        val arcDiameter = cornerRadius * 2f
        val armLength = 34.dp.toPx()
        val strokeWidth = 3.dp.toPx()

        // Subtle spotlight scrim outside the viewfinder frame
        val scrimPath = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(0f, 0f, size.width, size.height))
            addRoundRect(
                RoundRect(
                    left = left,
                    top = top,
                    right = right,
                    bottom = bottom,
                    cornerRadius = CornerRadius(cornerRadius, cornerRadius)
                )
            )
        }
        drawPath(path = scrimPath, color = Color.Black.copy(alpha = 0.34f))

        // Crisp continuous rounded L-brackets
        val bracketColor = Color.White.copy(alpha = pulseAlpha)
        val strokeStyle = Stroke(width = strokeWidth, cap = StrokeCap.Round)

        // Top-left
        drawArc(bracketColor, 180f, 90f, false, Offset(left, top), Size(arcDiameter, arcDiameter), style = strokeStyle)
        drawLine(bracketColor, Offset(left, top + cornerRadius), Offset(left, top + armLength), strokeWidth, StrokeCap.Round)
        drawLine(bracketColor, Offset(left + cornerRadius, top), Offset(left + armLength, top), strokeWidth, StrokeCap.Round)

        // Top-right
        drawArc(bracketColor, 270f, 90f, false, Offset(right - arcDiameter, top), Size(arcDiameter, arcDiameter), style = strokeStyle)
        drawLine(bracketColor, Offset(right, top + cornerRadius), Offset(right, top + armLength), strokeWidth, StrokeCap.Round)
        drawLine(bracketColor, Offset(right - cornerRadius, top), Offset(right - armLength, top), strokeWidth, StrokeCap.Round)

        // Bottom-left
        drawArc(bracketColor, 90f, 90f, false, Offset(left, bottom - arcDiameter), Size(arcDiameter, arcDiameter), style = strokeStyle)
        drawLine(bracketColor, Offset(left, bottom - cornerRadius), Offset(left, bottom - armLength), strokeWidth, StrokeCap.Round)
        drawLine(bracketColor, Offset(left + cornerRadius, bottom), Offset(left + armLength, bottom), strokeWidth, StrokeCap.Round)

        // Bottom-right
        drawArc(bracketColor, 0f, 90f, false, Offset(right - arcDiameter, bottom - arcDiameter), Size(arcDiameter, arcDiameter), style = strokeStyle)
        drawLine(bracketColor, Offset(right, bottom - cornerRadius), Offset(right, bottom - armLength), strokeWidth, StrokeCap.Round)
        drawLine(bracketColor, Offset(right - cornerRadius, bottom), Offset(right - armLength, bottom), strokeWidth, StrokeCap.Round)
    }
}

@Composable
private fun FocusRingIndicator(offset: Offset, key: Int) {
    val scale = remember(key) { Animatable(1.35f) }
    val alpha = remember(key) { Animatable(1f) }
    LaunchedEffect(key) {
        scale.animateTo(1f, animationSpec = tween(200))
        delay(450)
        alpha.animateTo(0f, animationSpec = tween(350))
    }
    Canvas(modifier = Modifier.fillMaxSize()) {
        val radius = 26.dp.toPx() * scale.value
        drawCircle(
            color = EmeraldPrimary.copy(alpha = alpha.value),
            radius = radius,
            center = offset,
            style = Stroke(width = 2.dp.toPx())
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.85f * alpha.value),
            radius = 3.dp.toPx(),
            center = offset
        )
    }
}
