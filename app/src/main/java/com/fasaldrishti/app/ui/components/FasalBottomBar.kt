package com.fasaldrishti.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fasaldrishti.app.ui.navigation.Screen
import com.fasaldrishti.app.ui.theme.EmeraldPrimary
import com.fasaldrishti.app.ui.theme.EmeraldGradientEnd
import com.fasaldrishti.app.ui.theme.EmeraldGradientStart

@Composable
fun FasalBottomBar(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    onScanClick: () -> Unit,
    hasProfileBadge: Boolean = false
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        val isGlass = com.fasaldrishti.app.ui.theme.LocalGlassDesign.current
        val isDark = com.fasaldrishti.app.ui.theme.LocalIsDarkTheme.current
        // Floating Frosted Glass Capsule
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .border(
                    width = if (isGlass) 1.3.dp else 1.dp,
                    brush = if (isGlass) {
                        if (isDark) {
                            Brush.linearGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.34f),
                                    EmeraldPrimary.copy(alpha = 0.42f),
                                    Color.White.copy(alpha = 0.10f)
                                )
                            )
                        } else {
                            Brush.linearGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.95f),
                                    EmeraldPrimary.copy(alpha = 0.32f),
                                    Color.White.copy(alpha = 0.55f)
                                )
                            )
                        }
                    } else {
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                        )
                    },
                    shape = RoundedCornerShape(34.dp)
                ),
            shape = RoundedCornerShape(34.dp),
            color = if (isGlass) {
                if (isDark) Color(0xD90D1D15) else Color(0xE0FFFFFF)
            } else {
                MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
            },
            shadowElevation = if (isGlass) 0.dp else 18.dp,
            tonalElevation = 0.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val strings = com.fasaldrishti.app.ui.localization.LocalAppStrings.current
                BottomNavItem(
                    icon = Icons.Default.Home,
                    label = strings.navHome,
                    selected = currentRoute == Screen.Home.route,
                    onClick = { onNavigate(Screen.Home.route) },
                    modifier = Modifier.weight(1f)
                )

                BottomNavItem(
                    icon = Icons.Default.History,
                    label = strings.navHistory,
                    selected = currentRoute == Screen.History.route,
                    onClick = { onNavigate(Screen.History.route) },
                    modifier = Modifier.weight(1f)
                )

                // Center Scan tab — soft, eye-comfortable tonal pill aligned with the 4 sibling tabs
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onScanClick() }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 44.dp, height = 32.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                EmeraldPrimary.copy(alpha = if (isDark) 0.14f else 0.11f)
                            )
                            .border(
                                width = 0.9.dp,
                                color = EmeraldPrimary.copy(alpha = if (isDark) 0.28f else 0.26f),
                                shape = RoundedCornerShape(12.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CenterFocusStrong,
                            contentDescription = strings.navScan,
                            tint = if (isDark) Color(0xFFA7F3D0) else Color(0xFF047857),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = strings.navScan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isDark) Color(0xFFA7F3D0).copy(alpha = 0.9f) else Color(0xFF047857),
                        maxLines = 1
                    )
                }

                BottomNavItem(
                    icon = Icons.Default.ChatBubbleOutline,
                    label = strings.navDoctor,
                    selected = currentRoute == Screen.Chat.route || currentRoute.startsWith("chat"),
                    onClick = { onNavigate(Screen.Chat.createRoute()) },
                    modifier = Modifier.weight(1f)
                )

                BottomNavItem(
                    icon = Icons.Default.Person,
                    label = strings.navProfile,
                    selected = currentRoute == Screen.Profile.route,
                    hasBadge = hasProfileBadge,
                    onClick = { onNavigate(Screen.Profile.route) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun BottomNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    hasBadge: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val animatedTint by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
        label = "NavColor"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(vertical = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    else Color.Transparent
                )
                .padding(horizontal = 14.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = animatedTint,
                modifier = Modifier.size(22.dp)
            )

            if (hasBadge) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .align(Alignment.TopEnd)
                        .offset(x = 2.dp, y = (-2).dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE53935))
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = animatedTint
            )
        )
    }
}
