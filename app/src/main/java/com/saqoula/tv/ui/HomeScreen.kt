package com.saqoula.tv.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.Text
import com.saqoula.tv.R
import com.saqoula.tv.data.AppsRepository
import com.saqoula.tv.data.ClubDirectory
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.DataCache
import com.saqoula.tv.data.DeviceApp
import com.saqoula.tv.data.MatchGoal
import com.saqoula.tv.data.PrayerTimes
import com.saqoula.tv.data.RefreshBus
import com.saqoula.tv.data.SaqoulaSettings
import com.saqoula.tv.data.SeedRepository
import com.saqoula.tv.data.Weather
import com.saqoula.tv.data.WeatherRepository
import com.saqoula.tv.image.RemoteImage
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.DeepNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.GoldSoft
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.NavyDeepLine
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SoftWhite
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

private val arabicLocale = Locale("ar", "EG")

// أرقام لاتينية متسقة ومعزولة عن العربي بـLRI/PDI.
private val clockFormat = DateTimeFormatter.ofPattern("HH:mm", arabicLocale)
    .withDecimalStyle(DecimalStyle.STANDARD)
private val prayerTimeFormat = DateTimeFormatter.ofPattern("h:mm", arabicLocale)
    .withDecimalStyle(DecimalStyle.STANDARD)
private val dateFormat = DateTimeFormatter.ofPattern("EEEE d MMMM", arabicLocale)
    .withDecimalStyle(DecimalStyle.STANDARD)
private val hijriFormat = DateTimeFormatter.ofPattern("d MMMM", arabicLocale)
    .withDecimalStyle(DecimalStyle.STANDARD)
private val time12Format = DateTimeFormatter.ofPattern("h:mm a", arabicLocale)
    .withDecimalStyle(DecimalStyle.STANDARD)
private const val REFRESH_INTERVAL_MS = 5 * 60 * 1000L

private val digitRun = Regex("[0-9]+")

/** أرقام لاتينية معزولة (U+2066 … U+2069) عشان ترتيبها مايتلخبطش وهيه جنب العربي. */
internal fun String.isolated(): String = digitRun.replace(this) { "\u2066${it.value}\u2069" }

/** 0.38.0: سلم مصغّر — أي نص من غير مقاس صريح بينزل من هنا: 14 / 13 / 12 / 11sp. */
internal fun compactFont(text: String): TextUnit {
    val length = text.trim().length
    return when {
        length <= 16 -> 14.sp
        length <= 26 -> 13.sp
        length <= 40 -> 12.sp
        else -> 11.sp
    }
}

/**
 * 0.38.0: لو النص طويل بننزّل المقاس درجة، عشان «مفيش نص مقصوص».
 * المقاس الصريح هو السقف، والتنزيل بيحصل بس لما عدد الحروف يطلب كده.
 */
private fun shrinkForLength(base: TextUnit, text: String): TextUnit {
    val length = text.trim().length
    val steps = when {
        length <= 12 -> 0
        length <= 20 -> 1
        length <= 30 -> 2
        else -> 3
    }
    if (steps == 0) return base
    val smaller = (base.value - steps).sp
    return if (smaller.value < 10f) 10.sp else smaller
}

/** سطر واحد دايمًا: بدون ellipsis وبدون لف — والمقاس بينزل لوحده للنص الطويل. */
@Composable
private fun OneLineText(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.Normal,
    size: TextUnit? = null,
    textAlign: TextAlign? = null,
) {
    val base = size ?: compactFont(text)
    val fontSize = if (size == null) base else shrinkForLength(base, text)
    Text(
        text = text,
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        maxLines = 1,
        softWrap = false,
        textAlign = textAlign,
        modifier = modifier,
    )
}

/**
 * 0.38.0 — أرقام الرئيسية على شاشة 1920×1080 / density 1.17 = 1641×923dp:
 *
 *   حافة آمنة (overscan)           12 فوق + 12 تحت = 24
 *   هيدر (اسم 20sp + تاريخ 12sp)   48
 *   فاصل                          12
 *   شريط حالة الصلاة              44
 *   فاصل                          12
 *   صف كروت المباريات (ثابت)      240
 *   فاصل                          12
 *   مواقيت الصلاة + الطقس         90
 *   فاصل                          12
 *   صف التطبيقات (56dp)           56
 *   فاصل                          12
 *   شريط الأخبار                  40
 *   ────────────────────────────────────
 *   مجموع المحتوى ≈ 602dp من 923dp
 *
 * يعني كله بيسع الشاشة من غير قص ولا تراكب، والباقي (≈320dp) بيفضل فاضي تحت.
 * ولو المحتوى زاد (خط أكبر من الإعدادات أو بلوك إضافي) العمود بيسكرول بدل ما يتراكب.
 */
internal object HomeMetrics {
    /** هامش الأمان من كل ناحية (نفس TvSafe.SAFE_INSET_DP). */
    const val SAFE_INSET_DP = 12

    /** الفاصل بين البلوكات. */
    const val GAP_DP = 12

    /** صف الكروت ثابت 240dp — مش weight، فمستحيل يتقلص لصفر. */
    const val CARDS_DP = 240

    /** صف مواقيت الصلاة جوه الكارت: 48dp، بياخد اسم + وقت لكل صلاة. */
    const val PRAYER_TIMES_DP = 48

    /** مربع التطبيق وأيقونته. */
    const val APPS_TILE_DP = 56
    const val APPS_ICON_DP = 24

    /** شريط الأخبار: 40dp ثابت وبيتعرض دايًا. */
    const val NEWS_DP = 40

    /** الدرج الجانبي. */
    const val MENU_WIDTH_DP = 240
    const val MENU_ROW_DP = 32
}

private data class MenuItem(val title: String, val ready: Boolean, val route: String? = null)

// 0.21.0: كل الأقسام جاهزة (ready = true)، ومفيش «قريباً» في القائمة الجانبية.
// 0.23.0: «عن التطبيق» اتضافت آخر القايمة. 0.26.0: «الهدافين». 0.33.0: «المنصات».
private val menuItems = listOf(
    MenuItem("كل التطبيقات", ready = true, route = "apps"),
    MenuItem("المفضلة", ready = true, route = "favorites"),
    MenuItem("كل المباريات", ready = true, route = "matches"),
    MenuItem("الترتيب", ready = true, route = "standings"),
    MenuItem("الهدافين", ready = true, route = "scorers"),
    MenuItem("الأخبار", ready = true, route = "news"),
    MenuItem("IPTV", ready = true, route = "iptv"),
    MenuItem("المنصات", ready = true, route = "platforms"),
    MenuItem("الوسائط", ready = true, route = "media"),
    MenuItem("القرآن والإذاعات", ready = true, route = "quran"),
    MenuItem("الأذكار", ready = true, route = "athkar"),
    MenuItem("الإعدادات", ready = true, route = "settings"),
    MenuItem("عن التطبيق", ready = true, route = "about"),
)

/** ساعة الدقيقة الواحدة — بتعيد رسم اللي بيقراها بس. */
@Composable
private fun rememberMinuteClock(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            val wait = 60_000L - (System.currentTimeMillis() % 60_000L)
            delay(if (wait < 250L) 250L else wait)
        }
    }
    return now
}

/**
 * الرئيسية — 1641×923dp، المساحة الآمنة 1617×899dp بعدoverscan 12dp.
 *
 * من فوق لتحت: هيدر، شريط حالة الصلاة، صف كروت المباريات (240dp ثابت)،
 * مواقيت الصلاة والطقس، صف التطبيقات، وشريط الأخبار العاجلة.
 *
 * 0.38.0 — الإصلاح الجذري: الجذر Box(fillMaxSize) → Column(fillMaxSize + verticalScroll).
 * مفيش أي Modifier.weight على العمود ده، وكل بلوك بارتفاع محتواه (wrapContentHeight)،
 * فمستحيل حاجة تتراكب أو تتقص: لو المحتوى كبر عن الشاشة بيسكرول.
 */
@Composable
fun HomeScreen(
    matches: List<ClubMatch>,
    onOpenRoute: (String) -> Unit,
    onOpenMatch: (ClubMatch) -> Unit,
    onOpenNews: () -> Unit,
    onOpenWeather: () -> Unit = {},
) {
    val context = LocalContext.current
    val latestMatches by rememberUpdatedState(matches)

    var prayer by remember { mutableStateOf(SeedRepository.prayerTimes(context)) }
    var news by remember { mutableStateOf(SeedRepository.news(context)) }
    var weather by remember { mutableStateOf(WeatherRepository.load(context)) }
    var scorerPhotos by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val apps = remember { AppsRepository.launchableApps(context) }

    var cacheAge by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }

    val city = SaqoulaSettings.state.city

    val refresh: () -> Unit = {
        RemoteData.forgetRecent()
        RefreshBus.request()
    }

    LaunchedEffect(RefreshBus.working) {
        if (RefreshBus.working) {
            delay(15_000L)
            RefreshBus.done()
        }
    }

    LaunchedEffect(city.name, RefreshBus.tick) {
        while (true) {
            val fresh = RemoteData.prayerAt(city)
            if (fresh != null) prayer = fresh
            delay(REFRESH_INTERVAL_MS)
        }
    }

    LaunchedEffect(RefreshBus.tick) {
        var firstPass = true
        while (true) {
            val freshWeather = RemoteData.weather(city)
            val freshNews = RemoteData.news()

            if (freshWeather != null) weather = freshWeather
            if (freshNews != null && freshNews.isNotEmpty()) news = freshNews

            val networkUp = isOnline(context)
            val anyFresh = freshWeather != null || freshNews != null
            cacheAge = when {
                !networkUp -> "مفيش نت — بيعرض آخر بيانات محفوظة"
                !anyFresh -> cacheAgeText()
                else -> null
            }
            if (firstPass) {
                firstPass = false
                RefreshBus.done()
            }
            delay(REFRESH_INTERVAL_MS)
        }
    }

    // صور الهدافين: بتتجاب مرة واحدة من جدول هدافي كل نادي، والربط بالاسم.
    LaunchedEffect(latestMatches) {
        if (scorerPhotos.isNotEmpty()) return@LaunchedEffect
        val photos = mutableMapOf<String, String>()
        val clubIds = latestMatches.map { it.clubId }.filter { it.isNotBlank() }.distinct()
        for (clubId in clubIds) {
            val table = RemoteData.scorers(clubId) ?: continue
            table.rows.forEach { row ->
                val url = row.image
                if (url != null) photos[scorerKey(row.name)] = url
            }
        }
        if (photos.isNotEmpty()) scorerPhotos = photos
    }

    GradientBackdrop {
        Box(modifier = Modifier.fillMaxSize()) {
            BackdropWatermark()

            // 0.38.0: عمود واحد بسكرول — مفيش weight، مفيش ارتفاع ثابت على البلوكات.
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .verticalScroll(rememberScrollState())
                    .padding(
                        horizontal = HomeMetrics.SAFE_INSET_DP.dp,
                        vertical = HomeMetrics.SAFE_INSET_DP.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(HomeMetrics.GAP_DP.dp),
            ) {
                // 5) الهيدر أول عنصر وبارتفاعه الكامل — مفيش offset ولا padding سالب.
                HeaderBar(
                    name = SaqoulaSettings.state.userName,
                    refreshing = RefreshBus.working,
                    onRefresh = refresh,
                    onMenu = { menuOpen = true },
                )

                PrayerStrip(prayer = prayer, index = 0)

                // 3) كروت المباريات: ارتفاع 240dp ثابت (مش weight) فبتفضل متساوية.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(HomeMetrics.CARDS_DP.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (matches.isEmpty()) {
                        repeat(3) { slot ->
                            key("loading-$slot") {
                                MatchCardPlaceholder(
                                    index = slot + 1,
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                )
                            }
                        }
                    } else {
                        matches.forEachIndexed { index, match ->
                            key(match.clubId.ifBlank { match.home + match.away }) {
                                MatchCard(
                                    match = match,
                                    photos = scorerPhotos,
                                    index = index + 1,
                                    onClick = { onOpenMatch(match) },
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PrayerCard(prayer = prayer, modifier = Modifier.weight(1.4f))
                    WeatherCard(weather = weather, onClick = onOpenWeather, modifier = Modifier.weight(1f))
                }

                AppsRow(apps = apps, context = context)

                // 6) شريط الأخبار 40dp — بيتعرض دايمًا، حتى لو الأخبار فاضية.
                NewsTicker(news = news, onClick = onOpenNews)

                val notice = cacheAge
                if (notice != null) {
                    CacheStatusBar(notice)
                }
            }

            if (menuOpen) {
                SideMenu(
                    onClose = { menuOpen = false },
                    onOpenRoute = onOpenRoute,
                )
            }
        }
    }
}

/** شعار التطبيق watermark في الركن: 6% شفافية. */
@Composable
private fun BackdropWatermark() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
        Image(
            painter = painterResource(id = R.drawable.logo_mark),
            contentDescription = null,
            modifier = Modifier
                .size(460.dp)
                .offset(x = 70.dp, y = 50.dp)
                .alpha(0.06f),
        )
    }
}

/** الهيدر: الاسم 20sp، التاريخ 12sp، الساعة 24sp، والأيقونات 28dp (0.38.0). */
@Composable
private fun HeaderBar(
    name: String,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onMenu: () -> Unit,
) {
    val now = rememberMinuteClock()
    val today = now.toLocalDate()
    val dateLine = remember(today) {
        val gregorian = dateFormat.format(today)
        val hijri = hijriFormat.format(HijrahDate.from(today))
        "$gregorian • $hijri".isolated()
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            OneLineText(
                text = name,
                color = Gold,
                fontWeight = FontWeight.Bold,
                size = 20.sp,
                modifier = Modifier.fillMaxWidth(),
            )
            OneLineText(
                text = dateLine,
                color = Muted,
                size = 12.sp,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MenuButton(onMenu)
            RefreshButton(refreshing = refreshing, onRefresh = onRefresh)
            OneLineText(
                text = clockFormat.format(now).isolated(),
                color = SoftWhite,
                fontWeight = FontWeight.Bold,
                size = 24.sp,
            )
        }
    }
}

@Composable
private fun RefreshButton(refreshing: Boolean, onRefresh: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    val angle = if (refreshing) {
        val transition = rememberInfiniteTransition(label = "refreshSpin")
        val spin by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "refreshAngle",
        )
        spin
    } else {
        0f
    }

    Box(
        modifier = Modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .size(28.dp)
            .background(if (focused) Gold.copy(alpha = 0.25f) else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onRefresh() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "⟳",
            color = if (refreshing) Gold else SoftWhite,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.rotate(angle),
        )
    }
}

@Composable
private fun MenuButton(onMenu: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Box(
        modifier = Modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .size(28.dp)
            .background(if (focused) Gold.copy(alpha = 0.25f) else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onMenu() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "≡",
            color = SoftWhite,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** الدرج: عرض 240dp، صف 32dp، خط 13sp (0.38.0). */
@Composable
private fun SideMenu(onClose: () -> Unit, onOpenRoute: (String) -> Unit) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Row(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(Color(0xB3000000))
                .clickable { onClose() },
        )

        Column(
            modifier = Modifier
                .width(HomeMetrics.MENU_WIDTH_DP.dp)
                .fillMaxHeight()
                .background(DeepNavy)
                .border(1.dp, Line)
                .padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "الأقسام",
                color = Gold,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(items = menuItems) { item ->
                    MenuRow(
                        item = item,
                        modifier = if (item === menuItems.first()) {
                            Modifier.focusRequester(focusRequester)
                        } else {
                            Modifier
                        },
                        onOpen = {
                            onClose()
                            item.route?.let(onOpenRoute)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun MenuRow(item: MenuItem, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(HomeMetrics.MENU_ROW_DP.dp)
            .background(if (focused) Gold.copy(alpha = 0.16f) else Color.Transparent, shape)
            .border(1.dp, if (focused) Gold else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen() }
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OneLineText(
            text = item.title,
            color = if (focused) Gold else SoftWhite,
            fontWeight = FontWeight.SemiBold,
            size = 13.sp,
            modifier = Modifier.weight(1f),
        )
        if (!item.ready) {
            OneLineText(text = "قريباً", color = Muted.copy(alpha = 0.7f), size = 11.sp)
        }
    }
}

/**
 * شريط حالة الصلاة: «العشاء بعد 23 دقيقة» + شريط تقدم 4dp.
 * ارتفاعه ≈44dp: حشو 6 + سطر 20 + 4 + شريط 4 + 6.
 */
@Composable
private fun PrayerStrip(prayer: PrayerTimes, index: Int) {
    val now = rememberMinuteClock()
    val progress = prayerProgress(prayer.times, now.toLocalTime())
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .entranceStagger(index)
            .background(CardNavy, shape)
            .border(1.dp, Line, shape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OneLineText(
                text = if (progress == null) {
                    "مواقيت الصلاة لسه مش متاحة"
                } else {
                    "${progress.nextName} بعد ${minutesLeftText(progress.minutesLeft)}".isolated()
                },
                color = SoftWhite,
                fontWeight = FontWeight.SemiBold,
                size = 13.sp,
                modifier = Modifier.weight(1f),
            )
            OneLineText(text = prayer.city, color = Muted, size = 12.sp)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(NavyDeepLine, RoundedCornerShape(SaqoulaRadius.Pill)),
        ) {
            if (progress != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.fraction.coerceIn(0.02f, 1f))
                        .fillMaxHeight()
                        .background(Gold, RoundedCornerShape(SaqoulaRadius.Pill)),
                )
            }
        }
    }
}

/**
 * كارت المباراة — 0.38.0: الكارت 240dp ثابت، والمحتوى جواه ≤ 240dp:
 *   بطولة 12sp (16) + صف الفرق (24 شعار) + العدّاد 13sp (17) + سطرين أهداف (18+18)
 *   + أربع سطور قناة/معلق/ملعب/حكم 12sp (16×4 = 64) = 157dp
 *   + التوزيع SpaceEvenly بيوزّع الـ83dp الباقية كمسافات متساوية (مفيش تراكب).
 */
@Composable
private fun MatchCard(
    match: ClubMatch,
    photos: Map<String, String>,
    index: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Card)
    val homeName = matchTeamName(match.home, match.homeNameAr)
    val awayName = matchTeamName(match.away, match.awayNameAr)
    val homeLogo = ClubDirectory.logoFor(match.homeNameAr, match.home)
    val awayLogo = ClubDirectory.logoFor(match.awayNameAr, match.away)
    val channel = match.channels.firstOrNull()

    val homeGoals = match.goals.filter { it.home == true }
    val awayGoals = match.goals.filter { it.home == false }
    val noGoals = match.goals.isEmpty() && match.scorersHome.isEmpty() && match.scorersAway.isEmpty()
    val score = scoreText(match).isolated()

    Column(
        modifier = modifier
            .entranceStagger(index)
            .focusLift(focused, cornerRadius = SaqoulaRadius.Card)
            .pressBounce()
            .background(
                brush = Brush.verticalGradient(listOf(CardNavy, DeepNavy)),
                shape = shape,
            )
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        OneLineText(
            text = (match.competition ?: match.clubName).isolated(),
            color = GoldSoft.copy(alpha = 0.9f),
            size = 12.sp,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            RemoteImage(url = homeLogo, size = 24.dp, letter = homeName)
            OneLineText(
                text = homeName,
                color = SoftWhite,
                fontWeight = FontWeight.SemiBold,
                size = 14.sp,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = score,
                color = Gold,
                fontSize = if (score == "×") 16.sp else 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
            OneLineText(
                text = awayName,
                color = SoftWhite,
                fontWeight = FontWeight.SemiBold,
                size = 14.sp,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End,
            )
            RemoteImage(url = awayLogo, size = 24.dp, letter = awayName)
        }

        OneLineText(
            text = cardStatusText(match).isolated(),
            color = matchStatusColor(match),
            fontWeight = FontWeight.SemiBold,
            size = 13.sp,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )

        if (noGoals) {
            OneLineText(
                text = "مفيش أهداف",
                color = Muted,
                size = 12.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        } else {
            TeamGoalsLine(goals = homeGoals, names = match.scorersHome, photos = photos)
            TeamGoalsLine(goals = awayGoals, names = match.scorersAway, photos = photos)
        }

        OneLineText(
            text = (channel?.name ?: "لم يُعلن").isolated(),
            color = Muted,
            size = 12.sp,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        OneLineText(
            text = (channel?.commentator ?: "لم يُعلن").isolated(),
            color = Muted.copy(alpha = 0.85f),
            size = 12.sp,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        OneLineText(
            text = "🏟 ${match.venue ?: "لم يُعلن"}",
            color = Muted,
            size = 12.sp,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        OneLineText(
            text = "⚖ ${match.referee ?: "لم يُعلن"}",
            color = Muted.copy(alpha = 0.85f),
            size = 12.sp,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
    }
}

/** كارت تحميل بنفس ارتفاع الصف (240dp) — بيظهر 3 مرات لو المباريات لسه مجاتش. */
@Composable
private fun MatchCardPlaceholder(index: Int, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(SaqoulaRadius.Card)
    Column(
        modifier = modifier
            .entranceStagger(index)
            .background(CardNavy.copy(alpha = 0.55f), shape)
            .border(1.dp, Line, shape)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        PulseDot(dotSize = 8.dp)
        Spacer(Modifier.height(6.dp))
        OneLineText(text = "بيتم التحميل…", color = Muted, size = 12.sp)
    }
}

/**
 * سطر أهداف فريق واحد: صورة اللاعب 16dp (أو كورة) + الاسم + الدقيقة بين قوسين.
 * لو الهدف مالوش صورة، بنجيبها من جدول الهدافين بالاسم. ولو مفيش أهداف مسجلة في
 * goals بنرجع لأسماء الهدافين النصية من matches.json.
 */
@Composable
private fun TeamGoalsLine(
    goals: List<MatchGoal>,
    names: List<String>,
    photos: Map<String, String>,
) {
    if (goals.isEmpty() && names.isEmpty()) return
    val text = if (goals.isNotEmpty()) {
        goals.joinToString(" • ") { goal ->
            if (goal.minute == null) goal.player else "${goal.player} ${goal.minute}’"
        }
    } else {
        names.joinToString(" • ")
    }
    val first = goals.firstOrNull()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (first != null) {
            RemoteImage(
                url = first.image ?: photos[scorerKey(first.player)],
                size = 16.dp,
                letter = first.player,
            )
        } else {
            Text(text = "⚽", color = Gold, fontSize = 12.sp, maxLines = 1, softWrap = false)
        }
        OneLineText(text = text.isolated(), color = SoftWhite, modifier = Modifier.weight(1f))
    }
}

/**
 * كارت مواقيت الصلاة — 0.38.0:
 * 4) صف المواقيت Row، وجوه كل صلاة Column (اسم 12sp فوق وقت 14sp)،
 *    وارتفاع الصف 48dp — عشان الوقت مايتقصش لصفر زي 0.37.
 */
@Composable
private fun PrayerCard(prayer: PrayerTimes, modifier: Modifier = Modifier) {
    val now = rememberMinuteClock()
    val nextName = prayerProgress(prayer.times, now.toLocalTime())?.nextName
    Column(
        modifier = modifier
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        OneLineText(
            text = "مواقيت الصلاة • ${prayer.city}",
            color = Gold,
            fontWeight = FontWeight.Bold,
            size = 13.sp,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(HomeMetrics.PRAYER_TIMES_DP.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            prayer.times.forEach { (name, time) ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    OneLineText(
                        text = name,
                        color = if (name == nextName) Gold else Muted,
                        fontWeight = if (name == nextName) FontWeight.Bold else FontWeight.Normal,
                        size = 12.sp,
                    )
                    OneLineText(
                        text = prayerTimeFormat.format(time).isolated(),
                        color = if (name == nextName) Gold else SoftWhite,
                        fontWeight = FontWeight.SemiBold,
                        size = 14.sp,
                    )
                }
            }
        }
    }
}

/** كارت الطقس — الحرارة 20sp والباقي 12sp (0.38.0). */
@Composable
private fun WeatherCard(
    weather: Weather,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Column(
        modifier = modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.M)
            .pressBounce()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${weather.now.tempC}°",
                color = Gold,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.width(6.dp))
            Column {
                OneLineText(text = weather.now.condition, color = SoftWhite, size = 12.sp)
                OneLineText(
                    text = (weather.now.feelsLikeC?.let { "بيحس زي $it°" } ?: weather.city).isolated(),
                    color = Muted,
                    size = 12.sp,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            weather.forecast.take(5).forEach { day ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    OneLineText(text = day.day, color = Muted, size = 12.sp)
                    OneLineText(text = "${day.high}°".isolated(), color = SoftWhite, size = 12.sp)
                }
            }
        }
    }
}

/** 0.38.0: مربع التطبيق 56dp، الأيقونة 24dp، الاسم 12sp سطر واحد. */
@Composable
private fun AppsRow(apps: List<DeviceApp>, context: Context) {
    if (apps.isEmpty()) return
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(items = apps, key = { app -> app.packageName }) { app ->
            var focused by remember { mutableStateOf(false) }
            val shape = RoundedCornerShape(SaqoulaRadius.S)
            Column(
                modifier = Modifier
                    .focusLift(focused, cornerRadius = SaqoulaRadius.S)
                    .pressBounce()
                    .size(HomeMetrics.APPS_TILE_DP.dp)
                    .background(CardNavy, shape)
                    .border(1.dp, if (focused) Gold else Line, shape)
                    .onFocusChanged { focused = it.isFocused }
                    .clickable { AppsRepository.launch(context, app.packageName) }
                    .padding(3.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val icon = app.icon
                if (icon != null) {
                    Image(
                        bitmap = icon,
                        contentDescription = app.label,
                        modifier = Modifier.size(HomeMetrics.APPS_ICON_DP.dp),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(HomeMetrics.APPS_ICON_DP.dp)
                            .background(Gold.copy(alpha = 0.2f), CircleShape),
                    )
                }
                Spacer(Modifier.height(2.dp))
                OneLineText(
                    text = app.label,
                    color = SoftWhite,
                    size = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * شريط الأخبار العاجلة — 0.38.0 (إصلاح اختفاء الشريط):
 *
 * 1) الشريط بيترسم دايمًا (40dp)، ولو الأخبار فاضية بيكتب «مفيش أخبار دلوقتي».
 * 2) النص بيتكرر جوه Row واحد مكوّن من نسخ متتالية بعرض النص + فاصل، والـRow
 *    بيتقاس بعرض غير محدود (wrapContentWidth(unbounded = true)) فمفيش نسخة بتتقص.
 * 3) الأبعاد (عرض النص، طول الدورة، عدد النسخ، المدة) بتتحسب مرة واحدة بـremember
 *    على (النص، عرض الحاوية) — مش كل recomposition.
 * 4) الأنيميشن بين 0 و(طول الدورة × عدد الدورات) — رقم مضاعف بالظبط لطول الدورة،
 *    والإزاحة بتتحسب `shift % period`، فآخر الفريم = أول فريم بالظبط: مفيش قفزة
 *    ومفيش فاضي، والشاشة دايمًا فيها نص.
 * 5) لو «تقليل الحركة» مفعّل: سطر ثابت بيتغير كل 5 ثواني، من غير أي أنيميشن.
 */
@Composable
private fun NewsTicker(news: List<String>, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val reducedMotion = LocalReducedMotion.current
    val items = remember(news) {
        if (news.isEmpty()) listOf("مفيش أخبار دلوقتي") else news
    }
    val empty = news.isEmpty()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(HomeMetrics.NEWS_DP.dp)
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.S))
            .border(
                width = 1.dp,
                color = if (focused) Gold else Color.Transparent,
                shape = RoundedCornerShape(SaqoulaRadius.S),
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .clipToBounds()
            .padding(horizontal = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!empty) {
                Text(
                    text = "عاجل",
                    color = Live,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
                Spacer(Modifier.width(8.dp))
            }

            if (reducedMotion) {
                StaticNewsLine(items = items, empty = empty, modifier = Modifier.weight(1f))
            } else {
                MarqueeNewsLine(items = items, modifier = Modifier.weight(1f))
            }
        }
    }
}

/** سطر ثابت بيتغير كل 5 ثواني — بيتستخدم لما «تقليل الحركة» مفعّل. */
@Composable
private fun StaticNewsLine(
    items: List<String>,
    empty: Boolean,
    modifier: Modifier = Modifier,
) {
    var index by remember(items) { mutableStateOf(0) }
    LaunchedEffect(items) {
        if (items.size <= 1) return@LaunchedEffect
        while (true) {
            delay(5_000L)
            index = (index + 1) % items.size
        }
    }
    val text = items[index % items.size]
    Box(
        modifier = modifier.fillMaxHeight().clipToBounds(),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = if (empty) text else "• $text",
            color = if (empty) Muted else SoftWhite,
            fontSize = 12.sp,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** سطر متمرر أفقي — نسخ متكررة وإزاحة modulo طول الدورة. */
@Composable
private fun MarqueeNewsLine(items: List<String>, modifier: Modifier = Modifier) {
    val line = items.joinToString("     •     ")
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val baseStyle = LocalTextStyle.current
    val marqueeStyle = remember(baseStyle) {
        baseStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Normal)
    }

    BoxWithConstraints(modifier = modifier.fillMaxHeight()) {
        val containerWidth = constraints.maxWidth.toFloat()

        // 2) الأبعاد بتتحسب مرة واحدة للـ(نص، عرض الحاوية).
        val textWidth = remember(line, containerWidth, marqueeStyle) {
            measurer.measure(
                text = line,
                style = marqueeStyle,
                softWrap = false,
                maxLines = 1,
            ).size.width.toFloat()
        }
        val gapPx = remember(density) { with(density) { 48.dp.toPx() } }
        val period = remember(textWidth, gapPx) { (textWidth + gapPx).coerceAtLeast(1f) }
        val copies = remember(period, containerWidth) {
            (ceil((containerWidth + period) / period).toInt() + 1).coerceIn(2, 8)
        }
        val cycles = remember(period, containerWidth, textWidth) {
            ceil((containerWidth + textWidth) / period).coerceAtLeast(1f)
        }
        val totalShift = remember(period, cycles) { period * cycles }
        val durationMs = remember(totalShift, density) {
            ((totalShift / (40f * density.density)) * 1000f).toInt().coerceIn(12_000, 90_000)
        }

        val transition = rememberInfiniteTransition(label = "newsMarquee")
        val shift by transition.animateFloat(
            initialValue = 0f,
            targetValue = totalShift,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = durationMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "newsShift",
        )
        val offsetX = -(shift % period)

        Box(
            modifier = Modifier.fillMaxSize().clipToBounds(),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                modifier = Modifier
                    .wrapContentWidth(unbounded = true)
                    .offset { IntOffset(offsetX.roundToInt(), 0) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(copies) { copy ->
                    if (copy > 0) Spacer(Modifier.width(48.dp))
                    Text(
                        text = line,
                        color = SoftWhite,
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/** شريط حالة صغير تحت الأخبار: «مفيش نت — بيعرض آخر بيانات محفوظة» أو «آخر تحديث قبل X». */
@Composable
private fun CacheStatusBar(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardNavy.copy(alpha = 0.55f), RoundedCornerShape(SaqoulaRadius.Xs))
            .padding(horizontal = 10.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        OneLineText(text = text.isolated(), color = Muted, size = 14.sp)
    }
}

/** عمر آخر تحديث ناجح في كاش البيانات، بصيغة «آخر تحديث قبل X». */
private fun cacheAgeText(): String {
    val stamp = DataCache.latestUpdateAt()
    if (stamp <= 0L) return "البيانات من آخر نسخة محفوظة على الجهاز"
    val minutes = ((System.currentTimeMillis() - stamp) / 60_000L).coerceAtLeast(0L)
    return when {
        minutes < 1L -> "آخر تحديث دلوقتي"
        minutes < 60L -> "آخر تحديث قبل $minutes دقيقة"
        minutes < 24L * 60L -> "آخر تحديث قبل ${minutes / 60L} ساعة"
        else -> "آخر تحديث قبل ${minutes / (24L * 60L)} يوم"
    }
}

/** مفتاح ربط اسم الهداف بين matches.json وجدول الهدافين (بينشال الدقيقة). */
private fun scorerKey(raw: String): String {
    var name = raw.trim().substringBefore("'")
    name = name.substringBefore("’").trimEnd()
    name = name.dropLastWhile { character -> character.isDigit() || character.code == 39 || character == '’' }
    return name.trim().lowercase(Locale.ROOT)
}

private fun scoreText(match: ClubMatch): String {
    val home = match.homeScore
    val away = match.awayScore
    return if (home != null && away != null) "$home - $away" else "×"
}

/** حالة المباراة تحت النتيجة في الكارت (0.34.0: «النهائية»). */
private fun cardStatusText(match: ClubMatch): String = when (match.status) {
    "live" -> if (match.minute != null) "${match.minute}’" else "مباشر"
    "halftime" -> "بين الشوطين"
    "finished" -> "النهائية"
    "delayed" -> "متأجل"
    "unknown" -> "لسه"
    else -> countdownText(match) ?: kickoffText(match)
}

private fun countdownText(match: ClubMatch): String? {
    val kickoff = match.kickoff ?: return null
    return try {
        val minutes = ChronoUnit.MINUTES.between(OffsetDateTime.now(), OffsetDateTime.parse(kickoff))
        when {
            minutes <= 0 -> null
            minutes < 60 -> "بعد $minutes دقيقة"
            minutes < 24 * 60 -> "بعد ${minutes / 60} ساعة و${minutes % 60} دقيقة"
            else -> "بعد ${minutes / (24 * 60)} يوم و${(minutes % (24 * 60)) / 60} ساعة"
        }
    } catch (error: Exception) {
        null
    }
}

private fun kickoffText(match: ClubMatch): String {
    val kickoff = match.kickoff ?: return "لسه"
    return try {
        val time = OffsetDateTime.parse(kickoff).toLocalTime()
        "البداية ${time12Format.format(time)}"
    } catch (error: Exception) {
        "لسه"
    }
}

/** الصلاة اللي فاتت واللي جاية والوقت اللي عدّى بينهم، لحساب شريط التقدم. */
private data class PrayerProgress(
    val previousName: String,
    val nextName: String,
    val minutesLeft: Long,
    val fraction: Float,
)

private fun prayerProgress(times: Map<String, LocalTime>, now: LocalTime): PrayerProgress? {
    if (times.isEmpty()) return null
    val sorted = times.entries.sortedBy { it.value }
    if (sorted.isEmpty()) return null

    val found = sorted.indexOfFirst { it.value.isAfter(now) }
    val nextIndex = if (found < 0) 0 else found
    val next = sorted[nextIndex]
    val previous = sorted[(nextIndex - 1 + sorted.size) % sorted.size]

    val periodSeconds = forwardSeconds(previous.value, next.value)
    val passedSeconds = forwardSeconds(previous.value, now)
    val fraction = if (periodSeconds <= 0L) {
        0f
    } else {
        (passedSeconds.toFloat() / periodSeconds.toFloat()).coerceIn(0f, 1f)
    }
    val remaining = ((periodSeconds - passedSeconds) / 60).coerceAtLeast(0L)

    return PrayerProgress(
        previousName = previous.key,
        nextName = next.key,
        minutesLeft = remaining,
        fraction = fraction,
    )
}

/** ثواني من وقت لوقت في نفس اليوم، ولو الهدف قبل البداية بنعدّي على نص الليل. */
private fun forwardSeconds(from: LocalTime, to: LocalTime): Long {
    var seconds = Duration.between(from, to).seconds
    if (seconds < 0L) seconds += 24L * 60L * 60L
    return seconds
}

private fun minutesLeftText(minutes: Long): String = when {
    minutes <= 0L -> "دلوقتي"
    minutes < 60L -> "$minutes دقيقة"
    else -> {
        val hours = minutes / 60L
        val rest = minutes % 60L
        if (rest == 0L) "$hours ساعة" else "$hours ساعة و$rest دقيقة"
    }
}

private fun isOnline(context: Context): Boolean {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
    val network = manager.activeNetwork ?: return false
    val capabilities = manager.getNetworkCapabilities(network) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}
