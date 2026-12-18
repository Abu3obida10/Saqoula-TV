@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
package com.saqoula.tv.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 0.90.24 — تنقل الريموت (DPAD) للتلفزيون:
 * - كل شاشة بتسجّل الـLazyListState بتاعها في [TvScrollBus] عشان لو الفوكس
 *   وصل لآخر عنصر ظاهر والأسهم كمّلت، القايمة نفسها تسكرول بدل ما توقف.
 * - [Modifier.tvRootNavigation] بيلقط أسهم فوق/تحت على مستوى التطبيق:
 *   ينقل الفوكس أول، ولو مفيش عنصر في الاتجاه بيسكرول القايمة المسجّلة.
 */
/**
 * 0.90.51: while a modal overlay (side menu, search, app picker) is open the root
 * D-pad handler stays out of the way; otherwise focus walks out of the overlay and
 * lands on the dimmed screen behind it.
 */
object TvModal {
    private val depth = androidx.compose.runtime.mutableStateOf(0)
    val isOpen: Boolean get() = depth.value > 0
    fun enter() { depth.value = depth.value + 1 }
    fun exit() { if (depth.value > 0) depth.value = depth.value - 1 }
}

object TvScrollBus {

    @Volatile private var state: LazyListState? = null
    @Volatile private var scope: CoroutineScope? = null
    @Volatile private var stepPx: Float = 260f

    fun register(listState: LazyListState, coroutineScope: CoroutineScope, step: Float) {
        state = listState
        scope = coroutineScope
        stepPx = if (step > 40f) step else 260f
    }

    fun unregister(listState: LazyListState) {
        if (state === listState) {
            state = null
            scope = null
        }
    }

    /** true لو فيه قايمة مسجّلة اتحركت (أو اتحاول يحركها). */
    fun scroll(direction: Int): Boolean {
        val listState = state ?: return false
        val coroutineScope = scope ?: return false
        val delta = stepPx * direction
        coroutineScope.launch {
            runCatching { listState.animateScrollBy(delta) }
        }
        return true
    }
}

/**
 * يسجّل قايمة الشاشة للسكرول بالريموت؛ و[liftOnStart] لو عايزين الفوكس يبدأ على أول عنصر.
 */
@Composable
fun rememberTvListFocus(
    state: LazyListState,
    liftOnStart: Boolean = false,
): FocusRequester {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val screenHeightDp = LocalConfiguration.current.screenHeightDp.dp
    val stepPx = with(density) { (screenHeightDp * 0.34f).toPx() }
    val requester = remember { FocusRequester() }
    DisposableEffect(state) {
        TvScrollBus.register(state, scope, stepPx)
        onDispose { TvScrollBus.unregister(state) }
    }
    if (liftOnStart) {
        LaunchedEffect(state) {
            runCatching { requester.requestFocus() }
        }
    }
    return requester
}

/**
 * معالج أسهم فوق/تحت على مستوى جذر التطبيق. بيتسلسل قبل أي عنصر جواه،
 * فمش بيتعارض مع Standard clickable (اللي بيشيل Enter/Center).
 */
@Composable
fun Modifier.tvRootNavigation(
    focusManager: FocusManager,
    rootRequester: FocusRequester,
): Modifier = this
    .focusRequester(rootRequester)
    .focusable()
    .onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        if (TvModal.isOpen) return@onPreviewKeyEvent false
        when (event.key) {
            Key.DirectionDown -> {
                val moved = runCatching {
                    focusManager.moveFocus(FocusDirection.Down)
                }.getOrDefault(false)
                if (!moved) {
                    if (!TvScrollBus.scroll(1)) {
                        val entered = runCatching {
                            focusManager.moveFocus(FocusDirection.Enter)
                        }.getOrDefault(false)
                        if (!entered) return@onPreviewKeyEvent false
                    }
                }
                true
            }
            Key.DirectionUp -> {
                val moved = runCatching {
                    focusManager.moveFocus(FocusDirection.Up)
                }.getOrDefault(false)
                if (!moved) {
                    if (!TvScrollBus.scroll(-1)) {
                        val entered = runCatching {
                            focusManager.moveFocus(FocusDirection.Enter)
                        }.getOrDefault(false)
                        if (!entered) return@onPreviewKeyEvent false
                    }
                }
                true
            }
            Key.PageDown -> {
                TvScrollBus.scroll(1)
                true
            }
            Key.PageUp -> {
                TvScrollBus.scroll(-1)
                true
            }
            else -> false
        }
    }
