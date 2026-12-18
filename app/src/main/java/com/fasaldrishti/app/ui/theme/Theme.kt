package com.fasaldrishti.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = ObsidianVoid,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = EmeraldPrimary,
    secondary = SolarGold,
    onSecondary = ObsidianVoid,
    secondaryContainer = SolarContainerDark,
    onSecondaryContainer = SolarGoldVariant,
    tertiary = NeonLime,
    background = ObsidianVoid,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = TextSecondaryDark,
    outline = ObsidianCardBorder,
    error = CrimsonCoral,
    errorContainer = CrimsonContainerDark,
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldDark,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = EmeraldDark,
    secondary = SolarGold,
    onSecondary = Color.White,
    secondaryContainer = SolarContainerLight,
    onSecondaryContainer = Color(0xFF78350F),
    tertiary = NeonLime,
    background = FrostBackground,
    onBackground = TextPrimaryLight,
    surface = FrostSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = FrostElevated,
    onSurfaceVariant = TextSecondaryLight,
    outline = FrostCardBorder,
    error = CrimsonCoral,
    errorContainer = CrimsonContainerLight,
    onError = Color.White
)

val LocalGlassDesign = compositionLocalOf { false }
val LocalIsDarkTheme = compositionLocalOf { true }

private val GlassDarkColorScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = ObsidianVoid,
    primaryContainer = EmeraldContainerDark.copy(alpha = 0.72f),
    onPrimaryContainer = EmeraldPrimary,
    secondary = SolarGold,
    onSecondary = ObsidianVoid,
    secondaryContainer = SolarContainerDark.copy(alpha = 0.72f),
    onSecondaryContainer = SolarGoldVariant,
    tertiary = NeonLime,
    background = Color.Transparent,
    onBackground = TextPrimaryDark,
    surface = Color(0xF5111E17),
    onSurface = TextPrimaryDark,
    surfaceVariant = Color(0xF0182C21),
    onSurfaceVariant = TextSecondaryDark,
    outline = Color(0x4DFFFFFF),
    error = CrimsonCoral,
    errorContainer = CrimsonContainerDark.copy(alpha = 0.75f),
    onError = Color.White
)

private val GlassLightColorScheme = lightColorScheme(
    primary = EmeraldDark,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainerLight.copy(alpha = 0.78f),
    onPrimaryContainer = EmeraldDark,
    secondary = SolarGold,
    onSecondary = Color.White,
    secondaryContainer = SolarContainerLight.copy(alpha = 0.80f),
    onSecondaryContainer = Color(0xFF78350F),
    tertiary = NeonLime,
    background = Color.Transparent,
    onBackground = TextPrimaryLight,
    surface = Color(0xFAFFFFFF),
    onSurface = TextPrimaryLight,
    surfaceVariant = Color(0xF2E6F4EC),
    onSurfaceVariant = TextSecondaryLight,
    outline = Color(0x99FFFFFF),
    error = CrimsonCoral,
    errorContainer = CrimsonContainerLight.copy(alpha = 0.80f),
    onError = Color.White
)

@Composable
fun FasalDrishtiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    glassDesign: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        glassDesign && darkTheme -> GlassDarkColorScheme
        glassDesign && !darkTheme -> GlassLightColorScheme
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = Color.Transparent.toArgb()
            window.navigationBarColor = Color.Transparent.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(
        LocalGlassDesign provides glassDesign,
        LocalIsDarkTheme provides darkTheme
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = Shapes,
            content = content
        )
    }
}
