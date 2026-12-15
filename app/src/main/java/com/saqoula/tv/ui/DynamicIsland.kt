package com.saqoula.tv.ui

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.FavoritesRepository
import com.saqoula.tv.data.IslandAlert
import com.saqoula.tv.data.IslandEngine
import com.saqoula.tv.data.IslandFixture
import com.saqoula.tv.data.IslandFixtures
import com.saqoula.tv.data.IslandKind
import com.saqoula.tv.data.LiveTicks
import com.saqoula.tv.data.MatchEventsFeed
import com.saqoula.tv.data.SaqoulaSettings
import com.saqoula.tv.data.SeedRepository
import com.saqoula.tv.data.WeatherRepository
import com.saqoula.tv.image.RemoteImage
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Muted
import java.time.LocalDateTime
import kotlinx.coroutines.delay

/** خلفية الجزيرة الداكنة — نفس درجة المواصفة #0E1626. */
private val IslandNavy = Color(0xFF0E1626)
private val IslandInk = Color(0xFFF5F1E6)

/** عرض الجزيرة 620dp وارتفاعها 56dp، وبتتمدّد لـ72dp لما يبقى فيه حدث. */
private val IslandWidth = 620.dp
private val IslandHeight = 56.dp
private val IslandHeightTall = 72.dp

/** باند الهيدر في الرئيسية 10% من الـ96% اللي فوق شريط الأخبار. */
private const val HEADER_FRACTION = 0.096f

private const val ROTATE_MS = 6_000L
private const val TICK_MS = 10_000L
private const val FIXTURES_REFRESH_MS = 5 * 60_000L
private const val EVENTS_REFRESH_MS = 45_000L
private const val PRAYER_REFRESH_MS = 30 * 60_000L

/**
 * الجزيرة الديناميكية: بيل عائم في وسط أعلى الرئيسية تحت الهيدر مباشرة.
 *
 * بتتحسب كل 10 ثواني من IslandEngine، وبتختفي خالص لو مفيش أي تنبيه.
 * الفوكس عليها + OK بيفتح صفحة المباراة/التشكيل/الأذان/تفاصيل الطقس حسب الحالة.
 */
@Composable
fun SaqoulaIsland(
    onOpenRoute: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val alerts = rememberIslandAlerts(context)

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val topPadding: Dp = maxHeight * HEADER_FRACTION
        AnimatedVisibility(
            visible = alerts.isNotEmpty(),
            enter = fadeIn() + slideInVertically { height -> -height },
            exit = fadeOut() + slideOutVertically { height -> -height },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = topPadding),
        ) {
            IslandBody(alerts = alerts, onOpenRoute = onOpenRoute)
        }
    }
}

/** حالة الجزيرة كلها: المصادر بتتقرا هنا والتنبيهات بتتحسب كل 10 ثواني. */
@Composable
private fun rememberIslandAlerts(context: Context): List<IslandAlert> {
    val app = context.applicationContext
    PlayerNames.ensureLoaded(app)
    val openedAt = remember { System.currentTimeMillis() }
    val weatherUntil = remember { openedAt + IslandEngine.WEATHER_WINDOW_MS }

    DisposableEffect(Unit) {
        FavoritesRepository.load(app)
        LiveTicks.start(app)
        LiveTicks.acquire()
        onDispose { LiveTicks.release() }
    }

    var now by remember { mutableStateOf(LocalDateTime.now()) }
    var fixtures by remember { mutableStateOf(emptyList<IslandFixture>()) }
    var prayer by remember { mutableStateOf(SeedRepository.prayerTimes(app)) }
    var events by remember { mutableStateOf<MatchEventsFeed?>(null) }
    var alerts by remember { mutableStateOf(emptyList<IslandAlert>()) }
    val weather = remember { WeatherRepository.load(app) }
    val ticks by LiveTicks.ticks.collectAsState()

    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(TICK_MS)
        }
    }

    LaunchedEffect(Unit) {
        fixtures = IslandFixtures.load(app)
        while (true) {
            delay(FIXTURES_REFRESH_MS)
            fixtures = IslandFixtures.load(app)
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            val fresh = RemoteData.prayerAt(SaqoulaSettings.state.city)
            if (fresh != null) prayer = fresh
            delay(PRAYER_REFRESH_MS)
        }
    }

    // أحداث المباراة اللايف (هدف/تبديل) من نفس مصدر 365scores.
    val liveGameId = remember(ticks, fixtures) {
        IslandEngine.liveGameId(fixtures, ticks.values.toList())
    }
    LaunchedEffect(liveGameId) {
        if (liveGameId == null) {
            events = null
            return@LaunchedEffect
        }
        while (true) {
            events = RemoteData.matchEvents(liveGameId)
            delay(EVENTS_REFRESH_MS)
        }
    }

    LaunchedEffect(now, fixtures, ticks, events, prayer) {
        alerts = IslandEngine.alerts(
            context = app,
            now = now,
            fixtures = fixtures,
            ticks = ticks.values.toList(),
            prayer = prayer,
            weather = weather,
            events = events,
            weatherUntil = weatherUntil,
        )
    }

    return alerts
}

/** التنبيه الحالي: بيتنقل بين التنبيهات كل 6 ثواني، والحدث اللايف بيثبت 45 ثانية. */
@Composable
private fun IslandBody(alerts: List<IslandAlert>, onOpenRoute: (String) -> Unit) {
    var index by remember { mutableStateOf(0) }
    val stamp = alerts.joinToString("|") { it.id }

    LaunchedEffect(stamp) {
        index = 0
        if (alerts.size <= 1) return@LaunchedEffect
        while (true) {
            delay(ROTATE_MS)
            val pinned = alerts.indexOfFirst { it.holdUntil > System.currentTimeMillis() }
            if (pinned >= 0) {
                index = pinned
                continue
            }
            index = (index + 1) % alerts.size
        }
    }

    if (alerts.isEmpty()) return
    val safe = index.coerceIn(0, alerts.size - 1)
    val current = alerts[safe]

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IslandPill(
            alert = current,
            onOpen = { current.route?.let(onOpenRoute) },
        )
        if (alerts.size > 1) {
            Spacer(modifier = Modifier.height(4.dp))
            IslandDots(count = alerts.size, active = safe)
        }
    }
}

/** البيل نفسه: خلفية داكنة، إطار ذهبي، ووهج خفيف حواليه. */
@Composable
private fun IslandPill(alert: IslandAlert, onOpen: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val height by animateDpAsState(
        targetValue = if (alert.tall) IslandHeightTall else IslandHeight,
        label = "islandHeight",
    )
    val shape = RoundedCornerShape(28.dp)
    val glow = if (focused) Gold.copy(alpha = 0.65f) else Gold.copy(alpha = 0.18f)
    val borderColor = if (focused) Gold else Gold.copy(alpha = 0.55f)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Row(
            modifier = Modifier
                .width(IslandWidth)
                .height(height)
                .shadow(
                    elevation = if (focused) 24.dp else 14.dp,
                    shape = shape,
                    clip = false,
                    ambientColor = glow,
                    spotColor = glow,
                )
                .clip(shape)
                .background(IslandNavy)
                .border(width = if (focused) 2.dp else 1.dp, color = borderColor, shape = shape)
                .onFocusChanged { state -> focused = state.isFocused }
                .clickable(onClick = onOpen)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IslandMark(alert)

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = alert.title,
                    color = IslandInk,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val detail = alert.detail
                if (detail != null) {
                    Text(
                        text = detail,
                        color = Muted,
                        fontSize = if (alert.tall) 12.sp else 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            val score = alert.score
            if (score != null) {
                Text(
                    text = score,
                    color = Gold,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            if (alert.homeLogo != null || alert.awayLogo != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    RemoteImage(
                        url = alert.homeLogo,
                        size = 24.dp,
                        letter = alert.title.take(1),
                    )
                    RemoteImage(
                        url = alert.awayLogo,
                        size = 24.dp,
                        letter = alert.title.take(1),
                    )
                }
            }

            val button = alert.button
            if (button != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(Gold.copy(alpha = 0.16f))
                        .border(1.dp, Gold.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = button,
                        color = Gold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** الأيقونة على اليمين: صور اللاعبين للهدف والتبديل، وإلا أيقونة الحالة. */
@Composable
private fun IslandMark(alert: IslandAlert) {
    val people = alert.kind == IslandKind.GOAL || alert.kind == IslandKind.SUBSTITUTION
    if (people && (alert.player != null || alert.partner != null)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Avatar(photo = alert.playerPhoto, letter = alert.player.orEmpty())
            val partner = alert.partner
            if (partner != null) {
                Avatar(photo = alert.partnerPhoto, letter = partner)
            }
        }
        return
    }
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(Gold.copy(alpha = 0.16f))
            .border(1.dp, Gold.copy(alpha = 0.45f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = alert.player?.take(1) ?: markOf(alert),
            color = Gold,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun Avatar(photo: String?, letter: String) {
    RemoteImage(
        url = photo,
        size = 28.dp,
        letter = letter,
        modifier = Modifier.border(1.dp, Gold.copy(alpha = 0.35f), CircleShape),
    )
}

private fun markOf(alert: IslandAlert): String = alert.icon ?: when (alert.kind) {
    IslandKind.GOAL -> "⚽"
    IslandKind.SUBSTITUTION -> "🔁"
    IslandKind.HALF_TIME -> "⏸"
    IslandKind.FULL_TIME -> "🏁"
    IslandKind.KICKOFF -> "▶"
    IslandKind.PRE_MATCH -> "⏰"
    IslandKind.LINEUP -> "📋"
    IslandKind.FAVORITE_MATCH -> "⭐"
    IslandKind.PRAYER -> "🕌"
    IslandKind.WEATHER -> "🌤"
}

/** نقط صغيرة تحت الجزيرة بتوري فيها كام تنبيه وفين إحنا. */
@Composable
private fun IslandDots(count: Int, active: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(count.coerceAtMost(6)) { dot ->
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(if (dot == active % 6) Gold else Gold.copy(alpha = 0.28f)),
            )
        }
    }
}
