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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.saqoula.tv.data.IslandCore
import com.saqoula.tv.data.IslandEngine
import com.saqoula.tv.data.IslandFixture
import com.saqoula.tv.data.IslandFixtures
import com.saqoula.tv.data.IslandKind
import com.saqoula.tv.data.IslandPresenter
import com.saqoula.tv.data.IslandSettings
import com.saqoula.tv.data.LiveTicks
import com.saqoula.tv.data.MatchEventsFeed
import com.saqoula.tv.data.SaqoulaSettings
import com.saqoula.tv.data.SeedRepository
import com.saqoula.tv.data.WeatherRepository
import com.saqoula.tv.image.RemoteImage
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Live
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** 0.90.53: هوية الجزيرة — خلفية داكنة شفافة (#0E1626) وحد ذهبي رفيع ونص فاتح. */
private val IslandNavy = Color(0xFF0E1626)
private val IslandInk = Color(0xFFF5F1E6)
private val IslandAvatarBg = Color(0xFF1B2638)

/**
 * 0.65.0: الجزيرة بقت بيل صغير في وسط أعلى الشاشة (زي Dynamic Island في iOS):
 * أقصى عرض 560dp أو 34% من عرض الشاشة أيهما أصغر، وارتفاع 48dp (58dp لحدث لايف)،
 * والحواف الدائرية = نصف الارتفاع.
 *
 * 0.90.53: المدة بقت من إعدادات «الجزيرة الديناميكية» (3–5 ثواني، افتراضي 5) —
 * نفس المفتاح للتنبيه العادي وللهدف اللايف. الشكل: حواف دايرة كاملة، خلفية داكنة
 * شفافة، حد ذهبي رفيع، صور لاعبين دائرية، اسم الهداف + الدقيقة بالأحمر + النتيجة
 * في كبسولة ذهبية + الاسيست في سطر تاني، وAutoSize من غير أي قص.
 */
private val IslandMaxWidth = 560.dp
private val IslandWidthFraction = 0.34f
private val IslandTopGap = 6.dp
private val IslandLogoSize = 20.dp
private val IslandMarkSize = 18.dp
private val IslandAvatarSize = 22.dp

/** طبقة الجزيرة فوق كل حاجة في أي شاشة (overlay مش بياخد مساحة). */
const val ISLAND_Z_INDEX = 60f

private const val TICK_MS = 60_000L
private const val PRESENTER_TICK_MS = 1_000L
private const val FIXTURES_REFRESH_MS = 5 * 60_000L
/** 0.90.29: أحداث المباراة المفضلة الجارية كل 2 ثانية (المطلوب 1–3 ثواني). */
private const val FAVORITE_EVENTS_REFRESH_MS = 2_000L
private const val PRAYER_REFRESH_MS = 30 * 60_000L

/**
 * الجزيرة الديناميكية: بيل عائم صغير في وسط أعلى الشاشة فوق أي شاشة.
 *
 * بتتحسب كل دقيقة من IslandEngine (مع تيك داخلي كل ثانية للتقليب)، وبتظهر مدة
 * إعدادات الجزيرة (3–5 ثواني) على كل تنبيه جديد وبس. الفوكس عليها بيفتح صفحة
 * المباراة/التشكيل/الأذان/تفاصيل الطقس.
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
    // 0.90.53: مدة الظهور من الإعدادات (3–5 ثواني) — بتتحدث فورًا من غير إعادة تشغيل.
    val dwellMs = IslandSettings.state.dwellMs
    val latestDwell by rememberUpdatedState(dwellMs)
    var weatherMarkedFor by remember { mutableStateOf<String?>(null) }

    // المخرج بيتحدّث كل ثانية عشان التقليب والاختفاء بعد dwell. بيقف وهو في الخلفية.
    val appActive by LiveTicks.foreground.collectAsState()
    LaunchedEffect(appActive) {
        if (!appActive) return@LaunchedEffect
        while (true) {
            val nowMs = System.currentTimeMillis()
            presenter.update(latestAlerts, nowMs, latestDwell)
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
    LaunchedEffect(alerts, dwellMs) {
        presenter.update(alerts, System.currentTimeMillis(), dwellMs)
        shown = presenter.current
        visible = presenter.visible
    }

    // الفوكس على الجزيرة بيخليها مفتوحة لحد ما يسيبها.
    LaunchedEffect(focused, dwellMs) {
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
        // 0.92.3: computing alerts walks every fixture and parses kickoff times - keep it off the main thread.
        alerts = withContext(Dispatchers.Default) {
            IslandEngine.alerts(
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
    }

    return alerts
}

/** 0.90.53: البيل — حواف دايرة كاملة، خلفية داكنة شفافة، حد ذهبي رفيع، من غير قص. */
@Composable
private fun IslandPill(
    alert: IslandAlert,
    width: Dp,
    onFocusChange: (Boolean) -> Unit,
    onOpen: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val prefs = IslandSettings.state
    val scale = prefs.scale
    val live = alert.kind == IslandKind.GOAL || alert.kind == IslandKind.SUBSTITUTION
    val height = (if (live) IslandSettings.HEIGHT_LIVE_DP else IslandSettings.HEIGHT_SMALL_DP).dp * scale
    val shape = RoundedCornerShape(height / 2)
    val glow = if (focused) Gold.copy(alpha = 0.55f) else Gold.copy(alpha = 0.16f)
    val borderColor = if (focused) Gold else Gold.copy(alpha = 0.55f)
    val background = IslandNavy.copy(alpha = prefs.backgroundAlpha)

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
                .background(background)
                .border(width = if (focused) 2.dp else 1.dp, color = borderColor, shape = shape)
                .onFocusChanged {
                    focused = it.isFocused
                    onFocusChange(it.isFocused)
                }
                .clickable(onClick = onOpen)
                .padding(horizontal = 10.dp * scale),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp * scale),
        ) {
            IslandMark(alert = alert, scale = scale)

            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (live && alert.detail.orEmpty().isNotBlank()) {
                    IslandLiveLines(alert = alert, scale = scale)
                } else {
                    IslandSingleLine(alert = alert, scale = scale)
                }
            }

            val score = alert.score?.trim().orEmpty()
            if (score.isNotEmpty()) {
                IslandScoreBadge(score = score, scale = scale)
            }
        }
    }
}

/** الصور الدائرية: صور اللاعبين أو شعارات الفريقين، وإلا أيقونة الحالة. */
@Composable
private fun IslandMark(alert: IslandAlert, scale: Float) {
    val people = alert.kind == IslandKind.GOAL || alert.kind == IslandKind.SUBSTITUTION
    if (people && (alert.player != null || alert.partner != null)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            IslandAvatar(
                url = alert.playerPhoto,
                letter = alert.player.orEmpty(),
                size = IslandAvatarSize * scale,
            )
            val partner = alert.partner
            if (partner != null) {
                IslandAvatar(
                    url = alert.partnerPhoto,
                    letter = partner,
                    size = IslandAvatarSize * scale,
                )
            }
        }
        return
    }
    if (alert.homeLogo != null || alert.awayLogo != null) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            IslandAvatar(
                url = alert.homeLogo,
                letter = alert.title.take(1),
                size = IslandLogoSize * scale,
            )
            if (alert.awayLogo != null) {
                IslandAvatar(
                    url = alert.awayLogo,
                    letter = alert.title.take(1),
                    size = IslandLogoSize * scale,
                )
            }
        }
        return
    }
    Box(
        modifier = Modifier.size(IslandMarkSize * scale),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = markOf(alert),
            color = Gold,
            fontSize = (13f * scale).sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** صورة لاعب/شعار في دايرة كاملة بإطار ذهبي رفيع. */
@Composable
private fun IslandAvatar(url: String?, letter: String, size: Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(IslandAvatarBg)
            .border(1.dp, Gold.copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        RemoteImage(url = url, size = size, letter = letter)
    }
}

/** النتيجة في كبسولة ذهبية صغيرة. */
@Composable
private fun IslandScoreBadge(score: String, scale: Float) {
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(Gold.copy(alpha = 0.16f))
            .border(1.dp, Gold.copy(alpha = 0.55f), shape)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = ltr(score),
            color = Gold,
            fontSize = (13f * scale).sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** حدث لايف: سطر الهداف + الدقيقة الحمرا، وسطر الفريق + الاسيست — الاتنين AutoSize. */
@Composable
private fun IslandLiveLines(alert: IslandAlert, scale: Float) {
    val (head, minute) = IslandCore.splitTitleMinute(alert.title)
    val detail = ltrNumbersIn(alert.detail.orEmpty().trim())
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AutoFitIslandText(
                text = ltrNumbersIn(head),
                color = IslandInk,
                maxSp = 15f * scale,
                minSp = 9.5f * scale,
                weight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (minute != null) {
                Text(
                    text = ltrNumbersIn(minute),
                    color = Live,
                    fontSize = (12.5f * scale).sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        if (detail.isNotEmpty()) {
            AutoFitIslandText(
                text = detail,
                color = IslandInk.copy(alpha = 0.78f),
                maxSp = 11.5f * scale,
                minSp = 8.5f * scale,
                weight = FontWeight.Medium,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** باقي التنبيهات: سطر واحد AutoSize. */
@Composable
private fun IslandSingleLine(alert: IslandAlert, scale: Float) {
    val line = ltrNumbersIn(listOfNotNull(alert.title, alert.detail).joinToString(" · ").trim())
    AutoFitIslandText(
        text = line,
        color = IslandInk,
        maxSp = 15f * scale,
        minSp = 9f * scale,
        weight = FontWeight.SemiBold,
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * 0.90.24: سطر واحد بيصغّر خطه لوحده (AutoSize) لحد ما النص يدخل كامل — مفيش
 * ellipsis ولا قطع. بيبدأ من maxSp وينزل لحد minSp بس لما النص يطول.
 */
@Composable
private fun AutoFitIslandText(
    text: String,
    color: Color,
    maxSp: Float,
    minSp: Float,
    weight: FontWeight,
    modifier: Modifier = Modifier,
) {
    val shown = text.trim()
    if (shown.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val baseStyle = LocalTextStyle.current
    BoxWithConstraints(modifier = modifier) {
        val maxWidthPx = constraints.maxWidth
        val fitted = remember(shown, maxWidthPx, baseStyle, maxSp, minSp, weight) {
            if (maxWidthPx <= 0 || maxWidthPx == Int.MAX_VALUE) {
                maxSp
            } else {
                var size = maxSp
                while (size > minSp) {
                    val width = measurer.measure(
                        text = shown,
                        style = baseStyle.copy(fontSize = size.sp, fontWeight = weight),
                        maxLines = 1,
                        softWrap = false,
                    ).size.width
                    if (width <= maxWidthPx) break
                    size -= 0.5f
                }
                size.coerceAtLeast(minSp)
            }
        }
        Text(
            text = shown,
            color = color,
            fontSize = fitted.sp,
            fontWeight = weight,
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
