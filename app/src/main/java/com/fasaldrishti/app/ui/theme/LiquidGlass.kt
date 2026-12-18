package com.fasaldrishti.app.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CardElevation
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Material 3 Liquid Glass helpers for consistent frosted translucency and specular borders
 * across both Light Mode and Dark Mode.
 */
@Composable
fun glassCardColors(
    fallbackContainer: Color = MaterialTheme.colorScheme.surface
): CardColors {
    val isGlass = LocalGlassDesign.current
    val isDark = LocalIsDarkTheme.current
    val container = if (isGlass) {
        if (isDark) Color(0x8A102218) else Color(0x8FFFFFFF)
    } else {
        fallbackContainer
    }
    return CardDefaults.cardColors(containerColor = container)
}

@Composable
fun glassCardElevation(defaultElevation: Dp = 0.dp): CardElevation {
    return if (LocalGlassDesign.current) {
        CardDefaults.cardElevation(defaultElevation = 0.dp)
    } else {
        CardDefaults.cardElevation(defaultElevation = defaultElevation)
    }
}

@Composable
fun Modifier.glassAwareShadow(
    elevation: Dp,
    shape: Shape,
    spotColor: Color = Color.Black
): Modifier {
    return if (LocalGlassDesign.current) {
        this
    } else {
        this.shadow(elevation, shape, spotColor = spotColor)
    }
}

@Composable
fun glassBorder(
    fallback: BorderStroke? = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
    accent: Color = EmeraldPrimary,
    width: Dp = 1.2.dp
): BorderStroke? {
    val isGlass = LocalGlassDesign.current
    val isDark = LocalIsDarkTheme.current
    if (!isGlass) return fallback

    val brush = if (isDark) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.28f),
                accent.copy(alpha = 0.36f),
                Color.White.copy(alpha = 0.08f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.92f),
                accent.copy(alpha = 0.28f),
                Color.White.copy(alpha = 0.48f)
            )
        )
    }
    return BorderStroke(width, brush)
}

@Composable
fun glassTopBarContainerColor(): Color {
    val isGlass = LocalGlassDesign.current
    val isDark = LocalIsDarkTheme.current
    return if (isGlass) {
        if (isDark) Color(0xB30B1610) else Color(0xCCFFFFFF)
    } else {
        MaterialTheme.colorScheme.background
    }
}

@Composable
fun Modifier.liquidGlassSurface(
    shape: Shape,
    accent: Color = EmeraldPrimary
): Modifier {
    val isGlass = LocalGlassDesign.current
    val isDark = LocalIsDarkTheme.current
    if (!isGlass) return this

    val fill = if (isDark) Color(0x96102018) else Color(0xB3FFFFFF)
    val rim = if (isDark) {
        Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.28f), accent.copy(alpha = 0.34f), Color.White.copy(alpha = 0.07f))
        )
    } else {
        Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.92f), accent.copy(alpha = 0.26f), Color.White.copy(alpha = 0.45f))
        )
    }
    return this
        .clip(shape)
        .background(fill)
        .border(1.2.dp, rim, shape)
}
