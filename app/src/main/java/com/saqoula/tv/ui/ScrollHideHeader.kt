package com.saqoula.tv.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged

/**
 * 0.90.9: الهيدر يختفي بزحف لفوق أول ما السكرول ينزل، ويرجع في مكانه لما ترجع لأول القايمة.
 * derivedStateOf على firstVisibleItemScrollOffset/Index — من غير أي re-layout،
 * والإخفاء graphicsLayer.translationY بس (خفيف على جهاز 1GB).
 */
@Composable
fun rememberHeaderHidden(listState: LazyListState): Boolean {
    val hidden by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 ||
                listState.firstVisibleItemScrollOffset > 24
        }
    }
    return hidden
}

@Composable
fun Modifier.collapseOnScroll(hidden: Boolean): Modifier {
    var heightPx by remember { mutableIntStateOf(0) }
    val progress by animateFloatAsState(
        targetValue = if (hidden) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "collapseOnScroll",
    )
    return this
        .onSizeChanged { if (it.height != heightPx) heightPx = it.height }
        .graphicsLayer {
            translationY = -(heightPx + 64) * progress
        }
}
