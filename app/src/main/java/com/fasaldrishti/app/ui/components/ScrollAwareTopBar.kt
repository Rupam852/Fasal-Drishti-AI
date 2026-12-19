package com.fasaldrishti.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Scroll state helpers for determining when a list/column has scrolled past the top edge.
 */
@Composable
fun rememberIsScrolled(listState: LazyListState): Boolean {
    return remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 6
        }
    }.value
}

@Composable
fun rememberIsScrolled(gridState: LazyGridState): Boolean {
    return remember(gridState) {
        derivedStateOf {
            gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 6
        }
    }.value
}

@Composable
fun rememberIsScrolled(scrollState: ScrollState): Boolean {
    return remember(scrollState) {
        derivedStateOf { scrollState.value > 6 }
    }.value
}

/**
 * Combines Option 1 (Soft Top Fade Scrim) + Option 2 (Scroll-Aware Frosted Header).
 *
 * Usage with `Scaffold`:
 * - Put your normal header (`Row` / `Column`) inside `ScrollAwareTopBar(isScrolled = isScrolled) { ... }`.
 * - For the scrollable content inside `Scaffold { innerPadding -> ... }`, apply
 *   `innerPadding.calculateTopPadding()` via `contentPadding` (NOT `Modifier.padding(innerPadding)`)
 *   so cards scroll seamlessly behind the header and softly dissolve instead of clipping sharply.
 */
@Composable
fun ScrollAwareTopBar(
    isScrolled: Boolean,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") fadeHeight: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val scrolledBg = com.fasaldrishti.app.ui.theme.glassTopBarContainerColor()
    val animatedContainerColor by animateColorAsState(
        targetValue = if (isScrolled) scrolledBg else scrolledBg.copy(alpha = 0f),
        animationSpec = tween(durationMillis = 200),
        label = "top_bar_bg"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(animatedContainerColor),
        content = content
    )
}
