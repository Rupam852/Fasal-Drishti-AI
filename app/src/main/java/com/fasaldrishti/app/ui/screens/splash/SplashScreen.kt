package com.fasaldrishti.app.ui.screens.splash

import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fasaldrishti.app.R
import com.fasaldrishti.app.ui.theme.EmeraldPrimary
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onTimeout: () -> Unit
) {
    var startAnimation by remember { mutableStateOf(false) }

    // 1. Progressive bottom-to-top reveal (0% -> 100%) without any scaling
    val revealProgress by animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0f,
        animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
        label = "LogoReveal"
    )

    // 2. Gentle leaf breeze sway pivoted at the stem base (starts softly as the plant forms)
    val infiniteTransition = rememberInfiniteTransition(label = "LeafBreeze")
    val swayAngle by infiniteTransition.animateFloat(
        initialValue = -3.2f,
        targetValue = 3.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "LeafSway"
    )

    val textAlpha by animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0f,
        animationSpec = tween(durationMillis = 900, delayMillis = 350, easing = LinearOutSlowInEasing),
        label = "TextAlpha"
    )

    LaunchedEffect(Unit) {
        startAnimation = true
        delay(2300)
        onTimeout()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        // Subtle Ambient Radial Glow
        Box(
            modifier = Modifier
                .size(340.dp)
                .clip(CircleShape)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            EmeraldPrimary.copy(alpha = 0.20f),
                            Color.Transparent
                        )
                    )
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Transparent PNG Logo: reveals bottom-to-top, then leaves gently sway in a breeze
            Box(
                modifier = Modifier
                    .size(136.dp)
                    .graphicsLayer {
                        val activeSway = if (revealProgress > 0.65f) {
                            swayAngle * ((revealProgress - 0.65f) / 0.35f)
                        } else 0f
                        rotationZ = activeSway
                        transformOrigin = TransformOrigin(0.5f, 0.88f)
                    }
                    .drawWithContent {
                        val revealTop = size.height * (1f - revealProgress)
                        clipRect(top = revealTop, bottom = size.height) {
                            this@drawWithContent.drawContent()
                        }
                        if (revealProgress in 0.02f..0.98f) {
                            drawLine(
                                brush = Brush.horizontalGradient(
                                    listOf(Color.Transparent, EmeraldPrimary, Color.White, EmeraldPrimary, Color.Transparent)
                                ),
                                start = Offset(0f, revealTop),
                                end = Offset(size.width, revealTop),
                                strokeWidth = 2.5.dp.toPx()
                            )
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.logo_transparent),
                    contentDescription = "Fasal Drishti Logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.alpha(textAlpha)
            ) {
                Text(
                    text = "Fasal Drishti",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 32.sp,
                        letterSpacing = 1.sp
                    )
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "On-Device Crop Vision & Farm Advisory",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = EmeraldPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        letterSpacing = 0.5.sp
                    )
                )
            }
        }

        // Bottom 3 Dots
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val dotsTransition = rememberInfiniteTransition(label = "Dots")
            (0..2).forEach { index ->
                val dotAlpha by dotsTransition.animateFloat(
                    initialValue = 0.25f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 600, delayMillis = index * 180),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "DotAlpha$index"
                )
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .alpha(dotAlpha)
                        .shadow(4.dp, CircleShape, spotColor = EmeraldPrimary)
                        .clip(CircleShape)
                        .background(EmeraldPrimary)
                )
            }
        }
    }
}
