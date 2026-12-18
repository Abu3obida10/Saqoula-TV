package com.saqoula.tv.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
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


/**
 * 0.90.18: باند علوي بيختفي بزحف لفوق أول ما السكرول ينزل ويرجع لما ترجع لفوق.
 * بيقلل ارتفاعه الفعلي لحد صفر (فالمحتوى تحت بياخد المساحة كلها) وبيرجع بنفس الارتفاع.
 */
@Composable
fun CollapsibleBand(
    listState: LazyListState,
    modifier: Modifier = Modifier,
    forceExpanded: Boolean = false,
    content: @Composable () -> Unit,
) {
    val hidden = rememberHeaderHidden(listState) && !forceExpanded
    var fullPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    if (fullPx == 0) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .onSizeChanged { if (it.height > fullPx) fullPx = it.height },
        ) { content() }
    } else {
        val targetPx = if (hidden) 0 else fullPx
        val animatedPx by animateIntAsState(
            targetValue = targetPx,
            animationSpec = tween(durationMillis = 160),
            label = "collapsibleBand",
        )
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(with(density) { animatedPx.toDp() })
                .clipToBounds(),
        ) {
            Box(
                modifier = Modifier
                    .requiredHeight(with(density) { fullPx.toDp() })
                    .graphicsLayer { translationY = (animatedPx - fullPx).toFloat() },
            ) { content() }
        }
    }
}


/** يحوّل حالة سكرول الجريد لنفس واجهة الإخفاء (نفس قاعدة أول عنصر/إزاحة). */
@Composable
fun gridHidden(gridState: LazyGridState): Boolean {
    val hidden by remember(gridState) {
        derivedStateOf {
            gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 24
        }
    }
    return hidden
}


@Composable
fun CollapsibleBand(
    gridState: LazyGridState,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val hidden = gridHidden(gridState)
    var fullPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    if (fullPx == 0) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .onSizeChanged { if (it.height > fullPx) fullPx = it.height },
        ) { content() }
    } else {
        val targetPx = if (hidden) 0 else fullPx
        val animatedPx by animateIntAsState(
            targetValue = targetPx,
            animationSpec = tween(durationMillis = 160),
            label = "collapsibleBandGrid",
        )
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(with(density) { animatedPx.toDp() })
                .clipToBounds(),
        ) {
            Box(
                modifier = Modifier
                    .requiredHeight(with(density) { fullPx.toDp() })
                    .graphicsLayer { translationY = (animatedPx - fullPx).toFloat() },
            ) { content() }
        }
    }
}
