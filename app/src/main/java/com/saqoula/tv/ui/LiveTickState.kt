package com.saqoula.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.saqoula.tv.data.LiveTick
import com.saqoula.tv.data.LiveTicks
import kotlinx.coroutines.delay

/**
 * 0.57.0 — ربط الشاشة بالتيك اللحظي.
 *
 * بتقرا خريطة gameId ← التيك وبتتحدث لوحدها كل ما قراءة جديدة تنزل، وبتبلّغ
 * LiveTicks إن فيه شاشة بتعرض تيك (عشان الحلقة تفضل شغالة وهي ظاهرة بس، وتقف
 * لما الشاشة تتقفل أو التطبيق يروح للخلفية).
 */
@Composable
internal fun rememberLiveTicks(): Map<Long, LiveTick> {
    val context = LocalContext.current
    LaunchedEffect(Unit) { LiveTicks.start(context.applicationContext) }
    DisposableEffect(Unit) {
        LiveTicks.acquire()
        onDispose { LiveTicks.release() }
    }
    val ticks by LiveTicks.ticks.collectAsState()
    return ticks
}

/**
 * الساعة اللي بتحرك الثواني الحية: بتتحدث كل ثانية وقت وجود مباراة جارية بس
 * (ولو مفيش مباراة جارية بترجع نفس اللحظة اللي اتركّب عليها الشاشة).
 */
@Composable
internal fun rememberLiveSecond(active: Boolean): Long {
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    return nowMs
}
