package com.fasaldrishti.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fasaldrishti.app.R

/**
 * Official Transparent Fasal Drishti BioGlass Sprout Logo.
 * Static, clean, no black box and no pulsing scale animation.
 */
@Composable
fun AppLogo(
    modifier: Modifier = Modifier,
    size: Dp = 80.dp,
    @Suppress("UNUSED_PARAMETER") animated: Boolean = false
) {
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.logo_transparent),
            contentDescription = "Fasal Drishti Logo",
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size)
        )
    }
}
