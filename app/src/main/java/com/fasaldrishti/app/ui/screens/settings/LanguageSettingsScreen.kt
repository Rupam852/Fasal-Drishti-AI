package com.fasaldrishti.app.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fasaldrishti.app.data.local.AppLanguage
import com.fasaldrishti.app.data.local.LanguageArea
import com.fasaldrishti.app.data.local.LanguageManager
import com.fasaldrishti.app.ui.theme.EmeraldPrimary
import com.fasaldrishti.app.ui.theme.glassCardColors

@Composable
fun LanguageSettingsScreen(
    languageManager: LanguageManager,
    onBack: () -> Unit
) {
    val globalLang by languageManager.globalLanguage.collectAsState()
    val appUiLang by languageManager.currentLanguage.collectAsState()
    val diagnosisLang by languageManager.diagnosisLanguage.collectAsState()
    val chatLang by languageManager.chatLanguage.collectAsState()
    val voiceLang by languageManager.voiceLanguage.collectAsState()
    val pdfLang by languageManager.pdfLanguage.collectAsState()

    var pickingGlobal by remember { mutableStateOf(false) }
    var pickingArea by remember { mutableStateOf<LanguageArea?>(null) }

    val isGlobalActive = globalLang != null

    if (pickingGlobal || pickingArea != null) {
        val currentSelection = if (pickingGlobal) globalLang else when (pickingArea) {
            LanguageArea.APP_UI -> appUiLang
            LanguageArea.DIAGNOSIS -> diagnosisLang
            LanguageArea.AI_CHAT -> chatLang
            LanguageArea.VOICE -> voiceLang
            LanguageArea.PDF_REPORT -> pdfLang
            null -> null
        }
        val title = if (pickingGlobal) "Set Global Language" else when (pickingArea) {
            LanguageArea.APP_UI -> "App Interface Language"
            LanguageArea.DIAGNOSIS -> "Diagnosis & AI Tools Language"
            LanguageArea.AI_CHAT -> "AI Chat Response Language"
            LanguageArea.VOICE -> "Voice Assistant Language"
            LanguageArea.PDF_REPORT -> "PDF Prescription Language"
            null -> "Select Language"
        }

        Dialog(
            onDismissRequest = {
                pickingGlobal = false
                pickingArea = null
            },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .fillMaxHeight(0.75f),
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        IconButton(onClick = {
                            pickingGlobal = false
                            pickingArea = null
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(AppLanguage.entries, key = { it.code }) { lang ->
                            val selected = currentSelection == lang
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) EmeraldPrimary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) EmeraldPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        if (pickingGlobal) {
                                            languageManager.setGlobalLanguage(lang)
                                        } else {
                                            pickingArea?.let { area ->
                                                languageManager.setAreaLanguage(area, lang)
                                            }
                                        }
                                        pickingGlobal = false
                                        pickingArea = null
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(lang.flag, fontSize = 20.sp)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(
                                                text = lang.nativeName,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.5.sp
                                            )
                                            Text(
                                                text = lang.englishName,
                                                fontSize = 11.5.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                            )
                                        }
                                    }
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = EmeraldPrimary,
                                            modifier = Modifier.size(20.dp)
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

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val isScrolled = com.fasaldrishti.app.ui.components.rememberIsScrolled(listState)

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            com.fasaldrishti.app.ui.components.ScrollAwareTopBar(
                isScrolled = isScrolled
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Language Settings",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold)
                    )
                    Text(
                        text = "Global sync or per-feature control",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    )
                }
            }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .padding(horizontal = 18.dp),
            contentPadding = PaddingValues(
                top = (innerPadding.calculateTopPadding() - 4.dp).coerceAtLeast(0.dp),
                bottom = 36.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // MASTER GLOBAL LANGUAGE CARD
            item {
                val activeColor = if (isGlobalActive) EmeraldPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .clickable { pickingGlobal = true },
                    shape = RoundedCornerShape(22.dp),
                    colors = glassCardColors(),
                    border = BorderStroke(
                        width = 1.5.dp,
                        color = if (isGlobalActive) EmeraldPrimary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(activeColor.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Language,
                                        contentDescription = null,
                                        tint = activeColor,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Global Language",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = if (isGlobalActive) {
                                            "Synced everywhere: ${globalLang?.nativeName}"
                                        } else {
                                            "Custom Mix (Global paused)"
                                        },
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = if (isGlobalActive) EmeraldPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                            fontWeight = FontWeight.Medium
                                        )
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isGlobalActive) EmeraldPrimary else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = if (isGlobalActive) "ON" else "OFF",
                                    color = if (isGlobalActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Text(
                            text = if (isGlobalActive) {
                                "Tap to change every feature together. Adjusting any individual area below will deactivate Global sync."
                            } else {
                                "Tap here to re-enable Global sync and set all 5 areas to one language."
                            },
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                lineHeight = 17.sp
                            )
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { languageManager.matchSystemLanguage() },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    "Match Phone",
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = { languageManager.setGlobalLanguage(AppLanguage.ENGLISH) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    "Reset English",
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "PER-FEATURE OVERRIDES",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                )
            }

            item {
                LanguageAreaRow(
                    icon = Icons.Default.PhoneAndroid,
                    title = "App Interface",
                    subtitle = "Menus, tabs & buttons",
                    selected = appUiLang,
                    onClick = { pickingArea = LanguageArea.APP_UI }
                )
            }
            item {
                LanguageAreaRow(
                    icon = Icons.Default.Biotech,
                    title = "Diagnosis & AI Tools",
                    subtitle = "Result, Spread Risk, Mandi & Schemes",
                    selected = diagnosisLang,
                    onClick = { pickingArea = LanguageArea.DIAGNOSIS }
                )
            }
            item {
                LanguageAreaRow(
                    icon = Icons.Default.Forum,
                    title = "AI Chat Responses",
                    subtitle = "Reply language in crop assistant chat",
                    selected = chatLang,
                    onClick = { pickingArea = LanguageArea.AI_CHAT }
                )
            }
            item {
                LanguageAreaRow(
                    icon = Icons.Default.RecordVoiceOver,
                    title = "Voice Assistant",
                    subtitle = "Text-to-speech & speech input",
                    selected = voiceLang,
                    onClick = { pickingArea = LanguageArea.VOICE }
                )
            }
            item {
                LanguageAreaRow(
                    icon = Icons.Default.PictureAsPdf,
                    title = "PDF Prescription Report",
                    subtitle = "Printed/shared Rx report language",
                    selected = pdfLang,
                    onClick = { pickingArea = LanguageArea.PDF_REPORT }
                )
            }
        }
    }
}

@Composable
private fun LanguageAreaRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: AppLanguage,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(18.dp),
        colors = glassCardColors(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(EmeraldPrimary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(
                        subtitle,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f)
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
            ) {
                Text(
                    text = "${selected.flag} ${selected.nativeName}",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}
