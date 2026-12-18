package com.saqoula.tv.ui

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.Text
import com.saqoula.tv.data.FavoritesRepository
import com.saqoula.tv.data.IslandAlert
import com.saqoula.tv.data.IslandEngine
import com.saqoula.tv.data.IslandFixture
import com.saqoula.tv.data.IslandFixtures
import com.saqoula.tv.data.IslandKind
import com.saqoula.tv.data.IslandPresenter
import com.saqoula.tv.data.LiveTicks
import com.saqoula.tv.data.MatchEventsFeed
import com.saqoula.tv.data.SaqoulaSettings
import com.saqoula.tv.data.SeedRepository
import com.saqoula.tv.data.WeatherRepository
import com.saqoula.tv.image.RemoteImage
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.Gold
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.delay

/** خلفية الجزيرة الداكنة — نفس درجة المواصفة #0E1626. */
private val IslandNavy = Color(0xFF0E1626)
private val IslandInk = Color(0xFFF5F1E6)

/**
 * 0.65.0: الجزيرة بقت بيل صغير في وسط أعلى الشاشة (زي Dynamic Island في iOS):
 * أقصى عرض 560dp أو 34% من عرض الشاشة أيهما أصغر، وارتفاع 48dp (58dp لحدث لايف)،
 * والحواف الدائرية = نصف الارتفاع، ونص واحد 14sp بسطر واحد وellipsis.
 *
 * بتظهر 6 ثواني لما ييجي حدث جديد وبعدها تختفي (انزلاق لأعلى + fade 300ms)،
 * وبترجع تاني لما ييجي حدث جديد. لو المستخدم وقّف عليها بالريموت بتفضل مفتوحة
 * لحد ما يسيبها. ولما مفيش حالة مفيش أي أثر ليها ولا مساحة محجوزة.
 */
private val IslandMaxWidth = 560.dp
private val IslandWidthFraction = 0.34f
private val IslandHeightSmall = 48.dp
private val IslandHeightLive = 58.dp
private val IslandTopGap = 6.dp
private val IslandLogoSize = 20.dp
private val IslandMarkSize = 18.dp

/** طبقة الجزيرة فوق كل حاجة في أي شاشة (overlay مش بياخد مساحة). */
const val ISLAND_Z_INDEX = 60f

/** مدة ظهور الحدث: 6 ثواني افتراضيًا، وبتتقرا من إعدادات «الجزيرة الديناميكية». */
private const val SHOW_DEFAULT_SECONDS = 6
private const val ISLAND_PREFS = "saqoula_island"
private const val ISLAND_SECONDS_KEY = "seconds"

private fun showMillis(context: Context): Long {
    val seconds = runCatching {
        context.getSharedPreferences(ISLAND_PREFS, Context.MODE_PRIVATE)
            .getInt(ISLAND_SECONDS_KEY, SHOW_DEFAULT_SECONDS)
    }.getOrDefault(SHOW_DEFAULT_SECONDS)
    return seconds.coerceIn(3, 30).toLong() * 1_000L
}
private const val TICK_MS = 60_000L
private const val PRESENTER_TICK_MS = 1_000L
private const val FIXTURES_REFRESH_MS = 5 * 60_000L
/** 0.90.29: أحداث المباراة المفضلة الجارية كل 2 ثانية (المطلوب 1–3 ثواني). */
private const val FAVORITE_EVENTS_REFRESH_MS = 2_000L
private const val PRAYER_REFRESH_MS = 30 * 60_000L

/**
 * الجزيرة الديناميكية: بيل عائم صغير في وسط أعلى الشاشة فوق أي شاشة.
 *
 * بتتحسب كل دقيقة من IslandEngine (مع تيك داخلي كل ثانية للتقليب)، وبتظهر 6 ثواني
 * على كل تنبيه جديد وبس. الفوكس عليها بيفتح صفحة المباراة/التشكيل/الأذان/تفاصيل الطقس.
 */
@Composable
fun SaqoulaIsland(
    onOpenRoute: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val alerts = rememberIslandAlerts(context)
    val latestAlerts by rememberUpdatedState(alerts)
    val presenter = remember { IslandPresenter() }
    var shown by remember { mutableStateOf<IslandAlert?>(null) }
    var visible by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val dwellMs = remember { showMillis(context.applicationContext) }
    var weatherMarkedFor by remember { mutableStateOf<String?>(null) }

    // المخرج بيتحدّث كل ثانية عشان التقليب والاختفاء بعد dwell والحدث اللايف اللي بيفضل 45 ثانية.
    // 0.90.29: بيقف وهو في الخلفية.
    val appActive by LiveTicks.foreground.collectAsState()
    LaunchedEffect(appActive) {
        if (!appActive) return@LaunchedEffect
        while (true) {
            val nowMs = System.currentTimeMillis()
            presenter.update(latestAlerts, nowMs, dwellMs)
            shown = presenter.current
            visible = presenter.visible
            val current = shown
            val today = LocalDate.now()
            val marker = current?.id + "|" + today
            if (visible && current != null && current.kind == IslandKind.WEATHER &&
                weatherMarkedFor != marker
            ) {
                // 0.90.15: أول ما الطقس يظهر فعلاً نسجّل تاريخ اليوم عشان ما يتكررش تاني في نفس اليوم.
                IslandEngine.markWeatherShown(context.applicationContext, today)
                weatherMarkedFor = marker
            }
            delay(PRESENTER_TICK_MS)
        }
    }

    // التنبيهات الجديدة تظهر فورًا من غير انتظار التيك.
    LaunchedEffect(alerts) {
        presenter.update(alerts, System.currentTimeMillis(), dwellMs)
        shown = presenter.current
        visible = presenter.visible
    }

    // الفوكس على الجزيرة بيخليها مفتوحة لحد ما يسيبها.
    LaunchedEffect(focused) {
        presenter.onFocus(focused)
        presenter.update(latestAlerts, System.currentTimeMillis(), dwellMs)
        shown = presenter.current
        visible = presenter.visible
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .zIndex(ISLAND_Z_INDEX),
        contentAlignment = Alignment.TopCenter,
    ) {
        val width: Dp = run {
            val fraction = maxWidth * IslandWidthFraction
            if (fraction < IslandMaxWidth) fraction else IslandMaxWidth
        }
        val current = shown
        AnimatedVisibility(
            visible = visible && current != null,
            enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { height -> -height },
            exit = fadeOut(tween(300)) + slideOutVertically(tween(300)) { height -> -height },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = IslandTopGap),
        ) {
            if (current != null) {
                IslandPill(
                    alert = current,
                    width = width,
                    onFocusChange = { focused = it },
                    onOpen = { current.route?.let(onOpenRoute) },
                )
            }
        }
    }
}

/** حالة الجزيرة كلها: المصادر بتتقرا هنا والتنبيهات بتتحسب كل دقيقة. */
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
    val active by LiveTicks.foreground.collectAsState()

    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        while (true) {
            now = LocalDateTime.now()
            delay(TICK_MS)
        }
    }

    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        fixtures = IslandFixtures.load(app)
        while (true) {
            delay(FIXTURES_REFRESH_MS)
            fixtures = IslandFixtures.load(app)
        }
    }

    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        while (true) {
            val fresh = RemoteData.prayerAt(SaqoulaSettings.state.city)
            if (fresh != null) prayer = fresh
            delay(PRAYER_REFRESH_MS)
        }
    }

    // أحداث المباراة اللايف (هدف/تبديل) من نفس مصدر 365scores — للمفضلة بس كل 2 ثانية.
    val liveGameId = remember(ticks, fixtures) {
        IslandEngine.favoriteLiveGameId(fixtures, ticks.values.toList())
    }
    LaunchedEffect(liveGameId, active) {
        if (!active || liveGameId == null) {
            if (liveGameId == null) events = null
            return@LaunchedEffect
        }
        while (true) {
            events = RemoteData.matchEvents(liveGameId)
            delay(FAVORITE_EVENTS_REFRESH_MS)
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

/** البيل الصغير: خلفية داكنة، إطار ذهبي، وسطر واحد بس. */
@Composable
private fun IslandPill(
    alert: IslandAlert,
    width: Dp,
    onFocusChange: (Boolean) -> Unit,
    onOpen: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val live = alert.kind == IslandKind.GOAL || alert.kind == IslandKind.SUBSTITUTION
    val height = if (live) IslandHeightLive else IslandHeightSmall
    val shape = RoundedCornerShape(height / 2)
    val glow = if (focused) Gold.copy(alpha = 0.55f) else Gold.copy(alpha = 0.16f)
    val borderColor = if (focused) Gold else Gold.copy(alpha = 0.5f)
    val line = ltrNumbersIn(listOfNotNull(alert.title, alert.detail).joinToString(" · "))

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Row(
            modifier = Modifier
                .width(width)
                .height(height)
                .shadow(
                    elevation = if (focused) 18.dp else 10.dp,
                    shape = shape,
                    clip = false,
                    ambientColor = glow,
                    spotColor = glow,
                )
                .clip(shape)
                .background(IslandNavy)
                .border(width = if (focused) 2.dp else 1.dp, color = borderColor, shape = shape)
                .onFocusChanged {
                    focused = it.isFocused
                    onFocusChange(it.isFocused)
                }
                .clickable(onClick = onOpen)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IslandMark(alert)

            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                AutoFitIslandLine(text = line)
            }

            val score = alert.score
            if (score != null) {
                Text(
                    text = ltr(score),
                    color = Gold,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/** الأيقونة على اليمين: شعارين 20dp، أو صور اللاعبين، وإلا أيقونة الحالة 18dp. */
@Composable
private fun IslandMark(alert: IslandAlert) {
    val people = alert.kind == IslandKind.GOAL || alert.kind == IslandKind.SUBSTITUTION
    if (people && (alert.player != null || alert.partner != null)) {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Avatar(photo = alert.playerPhoto, letter = alert.player.orEmpty())
            val partner = alert.partner
            if (partner != null) {
                Avatar(photo = alert.partnerPhoto, letter = partner)
            }
        }
        return
    }
    if (alert.homeLogo != null || alert.awayLogo != null) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            RemoteImage(url = alert.homeLogo, size = IslandLogoSize, letter = alert.title.take(1))
            RemoteImage(url = alert.awayLogo, size = IslandLogoSize, letter = alert.title.take(1))
        }
        return
    }
    Box(
        modifier = Modifier.size(IslandMarkSize),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = alert.player?.take(1) ?: markOf(alert),
            color = Gold,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun Avatar(photo: String?, letter: String) {
    RemoteImage(url = photo, size = IslandLogoSize, letter = letter)
}

/**
 * 0.90.24: سطر واحد بيصغّر خطه لوحده (AutoSize) لحد ما النص يدخل كامل — مفيش
 * ellipsis ولا قطع. بيبدأ من 15sp وينزل لحد 9sp بس لما النص يطول.
 */
@Composable
private fun AutoFitIslandLine(text: String) {
    val shown = text.trim()
    if (shown.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val baseStyle = LocalTextStyle.current
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val maxWidthPx = constraints.maxWidth
        val fitted = remember(shown, maxWidthPx, baseStyle) {
            if (maxWidthPx <= 0 || maxWidthPx == Int.MAX_VALUE) {
                15f
            } else {
                var size = 15f
                while (size > 9f) {
                    val width = measurer.measure(
                        text = shown,
                        style = baseStyle.copy(fontSize = size.sp, fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        softWrap = false,
                    ).size.width
                    if (width <= maxWidthPx) break
                    size -= 0.5f
                }
                size.coerceAtLeast(9f)
            }
        }
        Text(
            text = shown,
            color = IslandInk,
            fontSize = fitted.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun markOf(alert: IslandAlert): String = alert.icon ?: when (alert.kind) {
    IslandKind.GOAL -> "⚽"
    IslandKind.SUBSTITUTION -> "🔁"
    IslandKind.LIVE -> "🔴"
    IslandKind.HALF_TIME -> "⏸"
    IslandKind.FULL_TIME -> "🏁"
    IslandKind.KICKOFF -> "▶"
    IslandKind.PRE_MATCH -> "⏰"
    IslandKind.LINEUP -> "📋"
    IslandKind.FAVORITE_MATCH -> "⭐"
    IslandKind.PRAYER -> "🕌"
    IslandKind.WEATHER -> "🌤"
}
