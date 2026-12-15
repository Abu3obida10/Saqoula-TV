package com.saqoula.tv.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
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
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.DataCache
import com.saqoula.tv.data.DeviceApp
import com.saqoula.tv.data.PrayerTimes
import com.saqoula.tv.data.RefreshBus
import com.saqoula.tv.data.SaqoulaSettings
import com.saqoula.tv.data.SeedRepository
import com.saqoula.tv.data.Verse
import com.saqoula.tv.data.Verses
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
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

private val arabicLocale = Locale("ar", "EG")

// أرقام لاتينية متسقة ومعزولة عن العربي بـ‌LRI/PDI.
private val clockFormat = DateTimeFormatter.ofPattern("HH:mm", arabicLocale)
    .withDecimalStyle(DecimalStyle.STANDARD)
private val prayerTimeFormat = DateTimeFormatter.ofPattern("h:mm", arabicLocale)
    .withDecimalStyle(DecimalStyle.STANDARD)
private val dateFormat = DateTimeFormatter.ofPattern("EEEE d MMMM", arabicLocale)
    .withDecimalStyle(DecimalStyle.STANDARD)
private val hijriFormat = DateTimeFormatter.ofPattern("d MMMM", arabicLocale)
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

/** سطر واحد دايًما: بدون ellipsis وبدون لف — والمقاس بينزل لوحده للنص الطويل. */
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

internal object HomeMetrics {
    /** هامش الأمان من كل ناحية (نفس TvSafe.SAFE_INSET_DP). */
    const val SAFE_INSET_DP = 12

    /** الفاصل بين البلوكات. */
    const val GAP_DP = 12

    /** ارتفاع كارت المباراة المرجعي (0.48.0) — المرجع للـplaceholder بس. */
    const val CARDS_DP = 208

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

/**
 * 0.59.0 — شبكة الرئيسية بالمقاسات المقيسة من مشروع صاحب المشروع (1920×1080 على
 * كثافة 1.17، يعني dp = px ÷ 1.17). المجموع بالظبط = ارتفاع الشاشة:
 *
 *   3 + 96 + 394 + 11 + 158 + 1 + 124 + 28 + 47 + 13 + 33 + 15 = 923dp
 *
 * ومفيش أي فراغ رأسي تاني في العمود: كل باند بارتفاعه بالظبط، والهيدر هو اللي
 * شايل شريط حالة الصلاة (كان باند لوحده قبل كده).
 */
internal object HomeLayout {
    const val TOTAL_DP = 923

    // الباندات الرأسية
    const val TOP_DP = 3
    const val HEADER_DP = 96
    const val CARDS_DP = 394
    const val CARDS_TO_WEATHER_DP = 11
    const val WEATHER_PRAYER_DP = 158
    const val BAND_TO_APPS_DP = 1
    const val APPS_DP = 124
    const val APPS_TO_VERSE_DP = 28
    const val VERSE_DP = 47
    const val VERSE_TO_NEWS_DP = 13
    const val NEWS_DP = 33
    const val BOTTOM_DP = 15

    // الأفقي: هامش 46dp من كل جنب ← 1549dp للباند
    const val SIDE_DP = 46

    /** 3 كروت × 507dp + فاصلين 14.5dp = 1550dp (الباند 1549). */
    const val CARD_GAP_DP = 14.5f

    /** الطقس والصلاة: النسبة 650 : 904 مع فاصل 15dp. */
    const val WEATHER_WEIGHT = 650f
    const val PRAYER_WEIGHT = 904f
    const val WEATHER_PRAYER_GAP_DP = 15

    /** صف التطبيقات: 13 خانة × 104dp + 12 فاصل × 16dp = 1544dp. */
    const val TILE_WIDTH_DP = 104
    const val TILE_GAP_DP = 16
    const val TILE_COUNT = 13
    const val DEVICE_TILES = 9

    // جوه كارت المباراة
    const val CARD_PAD_H_DP = 22
    const val CARD_PAD_TOP_DP = 23
    const val CARD_COMP_DP = 15
    const val CARD_COMP_TO_STATUS_DP = 20
    const val CARD_STATUS_ROW_DP = 20
    const val CARD_STATUS_TO_LOGOS_DP = 9
    const val CARD_LOGO_DP = 76
    const val CARD_LOGO_OFFSET_DP = 127
    const val CARD_LOGOS_TO_NAMES_DP = 6
    const val CARD_NAMES_ROW_DP = 38
    const val CARD_NAME_BOX_DP = 205
    const val CARD_NAMES_TO_SCORE_DP = 19
    const val CARD_SCORE_ROW_DP = 74
    const val CARD_SCORE_SP = 74.6f
    const val CARD_SCORE_TO_GOALS_DP = 13
    const val CARD_GOAL_ROW_DP = 36
    const val CARD_GOALS_GAP_DP = 2.5f
    const val CARD_GOAL_FACE_DP = 20
}

/** سرعة تمرير شريط الأخبار العاجلة: 40dp في الثانية. */
private const val NEWS_SPEED_DP_PER_SECOND = 40f

private data class MenuItem(val title: String, val ready: Boolean, val route: String? = null)

// 0.21.0: كل الأقسام جاهزة (ready = true)، ومفيش «قريباً» في القائمة الجانبية.
// 0.23.0: «عن التطبيق» اتضافت آخر القايمة. 0.26.0: «الهدافين». 0.33.0: «المنصات».
// 0.60.0: «فحص النظام» بعد الإعدادات.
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
    MenuItem("الوعظ", ready = true, route = "waaz"),
    MenuItem("الأذكار", ready = true, route = "athkar"),
    MenuItem("الإعدادات", ready = true, route = "settings"),
    MenuItem("فحص النظام", ready = true, route = "diagnostics"),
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
 * الرئيسية — 1641×923dp، والمقاسات من قياسات صاحب المشروع بالبكسل (0.59.0):
 *
 *  3 | هيدر 96 | كروت 394 | 11 | طقس+صلاة 158 | 1 | تطبيقات 124 | 28 |
 *  شريط آية 47 | 13 | أخبار 33 | 15  =  923dp
 *
 * مفيش فراغ تاني في العمود، وكل باند بارتفاعه بالظبط.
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
    // 0.58.0: الرجوع الأول بيقفل الدرج الجانبي لو مفتوح، وبعد كده بيتعامل
    // معاه المسار العام في MainActivity (رسالة الخروج على الرئيسية).
    BackHandler(enabled = menuOpen) { menuOpen = false }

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

    // 0.59.0: ساعة اليوم — الآية بتتغيّر كل ساعة بالظبط.
    val now = rememberMinuteClock()
    val hourStamp = now.toLocalDate().toEpochDay() * 24L + now.hour.toLong()
    val verse = remember(hourStamp) { Verses.forHour(context, hourStamp) }

    GradientBackdrop {
        Box(modifier = Modifier.fillMaxSize()) {
            BackdropWatermark()

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = HomeLayout.SIDE_DP.dp)
                    .padding(
                        top = HomeLayout.TOP_DP.dp,
                        bottom = HomeLayout.BOTTOM_DP.dp,
                    )
                    .verticalScroll(rememberScrollState()),
            ) {
                HeaderBar(
                    name = SaqoulaSettings.state.userName,
                    prayer = prayer,
                    notice = cacheAge,
                    refreshing = RefreshBus.working,
                    onRefresh = refresh,
                    onMenu = { menuOpen = true },
                )

                // 1) كروت المباريات: 3 كروت في 394dp.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(HomeLayout.CARDS_DP.dp),
                    horizontalArrangement = Arrangement.spacedBy(HomeLayout.CARD_GAP_DP.dp),
                ) {
                    val shown = matches.take(3)
                    if (shown.isEmpty()) {
                        repeat(3) { slot ->
                            key("loading-$slot") {
                                MatchCardPlaceholder(index = slot + 1, modifier = Modifier.weight(1f))
                            }
                        }
                    } else {
                        shown.forEachIndexed { index, match ->
                            key(match.clubId.ifBlank { match.home + match.away }) {
                                HomeMatchCard(
                                    data = refCardForFollowed(match, scorerPhotos),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .entranceStagger(index),
                                    onClick = { onOpenMatch(match) },
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(HomeLayout.CARDS_TO_WEATHER_DP.dp))

                // 2) الطقس (650dp) + الصلاة (904dp) في باند 158dp.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(HomeLayout.WEATHER_PRAYER_DP.dp),
                ) {
                    WeatherCard(
                        weather = weather,
                        onClick = onOpenWeather,
                        modifier = Modifier.weight(HomeLayout.WEATHER_WEIGHT),
                    )
                    Spacer(Modifier.width(HomeLayout.WEATHER_PRAYER_GAP_DP.dp))
                    PrayerCard(
                        prayer = prayer,
                        modifier = Modifier.weight(HomeLayout.PRAYER_WEIGHT),
                    )
                }

                Spacer(Modifier.height(HomeLayout.BAND_TO_APPS_DP.dp))

                // 3) صف التطبيقات: 4 أبواب دين + 9 تطبيقات، 13 خانة في صف واحد.
                FaithAppsRow(
                    apps = apps,
                    context = context,
                    onOpenRoute = onOpenRoute,
                )

                Spacer(Modifier.height(HomeLayout.APPS_TO_VERSE_DP.dp))

                // 4) شريط الآية (جديد 0.59.0): 47dp، آية كل ساعة.
                VerseBar(verse = verse, modifier = Modifier.height(HomeLayout.VERSE_DP.dp))

                Spacer(Modifier.height(HomeLayout.VERSE_TO_NEWS_DP.dp))

                // 5) شريط الأخبار: 33dp.
                NewsTicker(
                    news = news,
                    onClick = onOpenNews,
                    modifier = Modifier.height(HomeLayout.NEWS_DP.dp),
                )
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

/**
 * الهيدر 96dp (0.59.0): الاسم والتاريخ الهجري وشريط حالة الصلاة على اليمين،
 * والساعة وأزرار القائمة والتحديث على الشمال. شريط حالة الصلاة كان باند لوحده
 * (44dp) قبل 0.59.0 — دلوقتي جوه باند الهيدر عشان العمود يطلع 923dp بالظبط.
 */
@Composable
private fun HeaderBar(
    name: String,
    prayer: PrayerTimes,
    notice: String?,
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
    val progress = prayerProgress(prayer.times, now.toLocalTime())

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(HomeLayout.HEADER_DP.dp)
            .background(DeepNavy)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            OneLineText(
                text = name,
                color = Gold,
                fontWeight = FontWeight.Bold,
                size = 24.sp,
                modifier = Modifier.fillMaxWidth(),
            )
            OneLineText(
                text = dateLine,
                color = Muted,
                size = 12.sp,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OneLineText(
                    text = if (progress == null) {
                        "مواقيت الصلاة لسه مش متاحة"
                    } else {
                        "${progress.nextName} بعد ${minutesLeftText(progress.minutesLeft)} • ${prayer.city}"
                            .isolated()
                    },
                    color = SoftWhite,
                    fontWeight = FontWeight.SemiBold,
                    size = 13.sp,
                    modifier = Modifier.weight(1f),
                )
                if (notice != null) {
                    OneLineText(text = notice.isolated(), color = Live, size = 11.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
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

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(start = 12.dp),
        ) {
            MenuButton(onMenu)
            RefreshButton(refreshing = refreshing, onRefresh = onRefresh)
            OneLineText(
                text = clockFormat.format(now).isolated(),
                color = SoftWhite,
                fontWeight = FontWeight.Bold,
                size = 44.sp,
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
            .size(36.dp)
            .background(if (focused) Gold.copy(alpha = 0.25f) else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onRefresh() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "⟳",
            color = if (refreshing) Gold else SoftWhite,
            fontSize = 16.sp,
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
            .size(36.dp)
            .background(if (focused) Gold.copy(alpha = 0.25f) else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onMenu() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "≡",
            color = SoftWhite,
            fontSize = 16.sp,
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

/** كارت تحميل بنفس مقاس كارت المباراة — بيظهر 3 مرات لو المباريات لسه مجاتش. */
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
        PulseDot(dotSize = 10.dp)
        Spacer(Modifier.height(8.dp))
        OneLineText(text = "بيتم التحميل…", color = Muted, size = 14.sp)
    }
}

/**
 * كارت مواقيت الصلاة (158dp): عنوان صغير + صف الأوقات الخمسة بأسمائها وأوقاتها،
 * والصلاة الجاية بلون ذهبي.
 */
@Composable
private fun PrayerCard(prayer: PrayerTimes, modifier: Modifier = Modifier) {
    val now = rememberMinuteClock()
    val progress = prayerProgress(prayer.times, now.toLocalTime())
    val nextName = progress?.nextName
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            OneLineText(
                text = "مواقيت الصلاة • ${prayer.city}",
                color = Gold,
                fontWeight = FontWeight.Bold,
                size = 14.sp,
                modifier = Modifier.weight(1f),
            )
            if (progress != null) {
                OneLineText(
                    text = "${progress.nextName} بعد ${minutesLeftText(progress.minutesLeft)}".isolated(),
                    color = Muted,
                    size = 13.sp,
                )
            }
        }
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
                        size = 14.sp,
                    )
                    OneLineText(
                        text = prayerTimeFormat.format(time).isolated(),
                        color = if (name == nextName) Gold else SoftWhite,
                        fontWeight = FontWeight.SemiBold,
                        size = 20.sp,
                    )
                }
            }
        }
    }
}

/** كارت الطقس (650dp × 158dp): الحرارة الحالية وتفاصيلها وتوقعات 5 أيام. */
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
            .fillMaxHeight()
            .focusLift(focused, cornerRadius = SaqoulaRadius.M)
            .pressBounce()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${weather.now.tempC}°",
                color = Gold,
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.width(10.dp))
            Column {
                OneLineText(text = weather.now.condition, color = SoftWhite, size = 15.sp)
                OneLineText(
                    text = (weather.now.feelsLikeC?.let { "بيحس زي $it°" } ?: weather.city).isolated(),
                    color = Muted,
                    size = 13.sp,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            weather.forecast.take(5).forEach { day ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    OneLineText(text = day.day, color = Muted, size = 13.sp)
                    OneLineText(text = "${day.high}°".isolated(), color = SoftWhite, size = 16.sp)
                }
            }
        }
    }
}

/** باب دين في صف التطبيقات: أيقونة كبيرة والاسم تحتها. */
private data class FaithDoor(val label: String, val glyph: String, val route: String)

// 0.59.0: الأربعة اللي طلبهم صاحب المشروع بالاسم في صف التطبيقات.
// «الابتهالات» مالها شاشة خاصة لسه، فبتفتح شاشة القرآن والإذاعات زي «المصحف».
private val faithDoors = listOf(
    FaithDoor("إذاعة القرآن", "📻", "radio"),
    FaithDoor("الابتهالات", "🤲", "ibtihalat"),
    FaithDoor("حصن المسلم", "📿", "athkar"),
    FaithDoor("المصحف", "📖", "quran"),
)

/**
 * صف التطبيقات 0.59.0: 13 خانة في صف واحد — 4 أبواب دين وبعدها أول 9 تطبيقات
 * على الجهاز. عرض الخانة 104dp والفراغ بينها 16dp.
 */
@Composable
private fun FaithAppsRow(
    apps: List<DeviceApp>,
    context: Context,
    onOpenRoute: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(HomeLayout.APPS_DP.dp),
        horizontalArrangement = Arrangement.spacedBy(HomeLayout.TILE_GAP_DP.dp, Alignment.Start),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        faithDoors.forEach { door ->
            FaithTile(door = door, onOpen = { onOpenRoute(door.route) })
        }
        apps.take(HomeLayout.DEVICE_TILES).forEach { app ->
            key(app.packageName) {
                AppTile(app = app, onOpen = { AppsRepository.launch(context, app.packageName) })
            }
        }
    }
}

@Composable
private fun FaithTile(door: FaithDoor, onOpen: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Column(
        modifier = Modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .width(HomeLayout.TILE_WIDTH_DP.dp)
            .fillMaxHeight()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen() }
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = door.glyph,
            fontSize = 34.sp,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.height(6.dp))
        OneLineText(
            text = door.label,
            color = if (focused) Gold else SoftWhite,
            fontWeight = FontWeight.SemiBold,
            size = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun AppTile(app: DeviceApp, onOpen: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Column(
        modifier = Modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .width(HomeLayout.TILE_WIDTH_DP.dp)
            .fillMaxHeight()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen() }
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val icon = app.icon
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = app.label,
                modifier = Modifier.size(44.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(Gold.copy(alpha = 0.2f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                OneLineText(text = app.label.take(1), color = Gold, size = 20.sp)
            }
        }
        Spacer(Modifier.height(6.dp))
        OneLineText(
            text = app.label,
            color = if (focused) Gold else SoftWhite,
            size = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * شريط الآية 0.59.0 — 47dp بعرض الشاشة، خلفية خفيفة، نص قرآني ذهبي 14sp في النص
 * وزخرفة صغيرة على الجنابين، ويتغيّر آية كل ساعة من assets/verses.json.
 * لو الملف مش موجود أو فاضي بيختفي الشريط (بيبقى فراغه من غير نص وهمي).
 */
@Composable
private fun VerseBar(verse: Verse?, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(CardNavy.copy(alpha = 0.55f), shape)
            .border(1.dp, Gold.copy(alpha = 0.22f), shape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (verse != null) {
            Text(text = "﴿", color = Gold, fontSize = 18.sp, maxLines = 1, softWrap = false)
            Text(
                text = verse.text,
                color = GoldSoft,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            Text(text = "﴾", color = Gold, fontSize = 18.sp, maxLines = 1, softWrap = false)
            if (verse.surah.isNotBlank()) {
                Spacer(Modifier.width(10.dp))
                OneLineText(text = "سورة ${verse.surah}", color = Muted, size = 12.sp)
            }
        }
    }
}

/**
 * شريط الأخبار العاجلة — 0.38.0 (إصلاح اختفاء الشريط):
 *
 * 1) الشريط بيترسم دايًا، ولو الأخبار فاضية بيكتب «مفيش أخبار دلوقتي».
 * 2) النص بيتكرر جوه Row واحد مكوّن من نسخ متتالية بعرض النص + فاصل، والـRow
 *    بيتقاس بعرض غير محدود (wrapContentWidth(unbounded = true)) فمفيش نسخة بتتقص.
 * 3) الأبعاد (عرض النص، طول الدورة، عدد النسخ، المدة) بتتحسب مرة واحدة بـremember
 *    على (النص، عرض الحاوية) — مش كل recomposition.
 * 4) 0.53.0: المدة = طول دورة واحدة ÷ 40dp/ث، والإزاحة `shift % period`، فآخر الفريم =
 *    أول فريم بالظبط: مفيش قفزة ومفيش فاضي، والشاشة دايًا فيها نص.
 * 5) لو «تقليل الحركة» مفعّل: سطر ثابت بيتغير كل 5 ثواني، من غير أي أنيميشن.
 */
@Composable
private fun NewsTicker(news: List<String>, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val reducedMotion = LocalReducedMotion.current
    val items = remember(news) {
        if (news.isEmpty()) listOf("مفيش أخبار دلوقتي") else news
    }
    val empty = news.isEmpty()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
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
            (ceil((containerWidth + period) / period).toInt() + 1).coerceIn(2, 12)
        }
        // 0.53.0: سرعة ثابتة 40dp في الثانية بالظبط. قبل كده المدة كانت بتتحسب لعدد
        // دورات كامل وبعدين تتقصّ على 90 ثانية كحد أقصى — فأي شريط طويل (24 خبر في سطر
        // واحد) كان بيجري أسرع من 40dp/ث بخمس مرات. دلوقتي المدة = دورة واحدة ÷ 40dp/ث،
        // مفيش أي قص، والإزاحة modulo طول الدورة فالحلقة مقفولة بدون قفزات.
        val speedPx = remember(density) {
            with(density) { NEWS_SPEED_DP_PER_SECOND.dp.toPx() }
        }
        val durationMs = remember(period, speedPx) {
            ((period / speedPx) * 1000f).toInt().coerceAtLeast(1_000)
        }

        val transition = rememberInfiniteTransition(label = "newsMarquee")
        val shift by transition.animateFloat(
            initialValue = 0f,
            targetValue = period,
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

// ------------------------------------------------------------------
// 0.59.0 — كارت مباراة الرئيسية الكبير (مقاسات صاحب المشروع بالبكسل)
// ------------------------------------------------------------------

/**
 * كارت مباراة الرئيسية بالمقاسات اللي بعتها صاحب المشروع (px ÷ 1.17 = dp):
 *
 * حشو أفقي 22dp وحشو علوي 23dp | اسم البطولة 15sp | فراغ 20 | سطر الحالة 20dp |
 * فراغ 9 | الشعارات 76dp بإزاحة 127dp | فراغ 6 | سطر الأسماء 38dp (خانة 205dp) |
 * فراغ 19 | النتيجة 74.6sp | فراغ 13 | سطر الأهداف 36dp وفراغ 2.5dp ووجه الهدف 20dp.
 *
 * الكارت مالوش ارتفاع ثابت: هو بيملأ باند 394dp اللي في الرئيسية، وكل صفوفه
 * بارتفاعاتها بالظبط (حوالي 391dp) فباقي الباند أقل من 4dp.
 */
@Composable
private fun HomeMatchCard(
    data: RefCardData,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Card)
    Column(
        modifier = modifier
            .clipToBounds()
            .background(CardNavy, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .focusLift(focused, cornerRadius = SaqoulaRadius.Card)
            .pressBounce()
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(
                start = HomeLayout.CARD_PAD_H_DP.dp,
                end = HomeLayout.CARD_PAD_H_DP.dp,
                top = HomeLayout.CARD_PAD_TOP_DP.dp,
            ),
    ) {
        // 1) اسم البطولة 15sp، وبعده فراغ 20dp.
        OneLineText(
            text = data.competition.orEmpty(),
            color = Muted.copy(alpha = 0.9f),
            size = HomeLayout.CARD_COMP_DP.sp,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(HomeLayout.CARD_COMP_TO_STATUS_DP.dp))

        // 2) سطر الحالة 20dp: «مباشر» / «قادم» والعداد.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(HomeLayout.CARD_STATUS_ROW_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            OneLineText(
                text = data.stateLabel.orEmpty(),
                color = data.stateColor,
                fontWeight = FontWeight.Bold,
                size = 15.sp,
            )
            OneLineText(
                text = data.clockLine.orEmpty(),
                color = data.stateColor.copy(alpha = 0.85f),
                size = 14.sp,
            )
        }
        Spacer(Modifier.height(HomeLayout.CARD_STATUS_TO_LOGOS_DP.dp))

        // 3) الشعارين 76dp، كل واحد بإزاحة 127dp من جنبه.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(HomeLayout.CARD_LOGO_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(HomeLayout.CARD_LOGO_OFFSET_DP.dp))
            RemoteImage(
                url = data.homeLogo,
                size = HomeLayout.CARD_LOGO_DP.dp,
                letter = data.homeName.take(1),
            )
            Spacer(Modifier.weight(1f))
            RemoteImage(
                url = data.awayLogo,
                size = HomeLayout.CARD_LOGO_DP.dp,
                letter = data.awayName.take(1),
            )
            Spacer(Modifier.width(HomeLayout.CARD_LOGO_OFFSET_DP.dp))
        }
        Spacer(Modifier.height(HomeLayout.CARD_LOGOS_TO_NAMES_DP.dp))

        // 4) سطر الأسماء 38dp — خانة كل فريق 205dp.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(HomeLayout.CARD_NAMES_ROW_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            OneLineText(
                text = data.homeName,
                color = SoftWhite,
                fontWeight = FontWeight.Bold,
                size = 20.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(HomeLayout.CARD_NAME_BOX_DP.dp),
            )
            OneLineText(
                text = data.awayName,
                color = SoftWhite,
                fontWeight = FontWeight.Bold,
                size = 20.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(HomeLayout.CARD_NAME_BOX_DP.dp),
            )
        }
        Spacer(Modifier.height(HomeLayout.CARD_NAMES_TO_SCORE_DP.dp))

        // 5) النتيجة 74.6sp في النص.
        HomeScoreLine(score = data.score)
        Spacer(Modifier.height(HomeLayout.CARD_SCORE_TO_GOALS_DP.dp))

        // 6) أهداف كل فريق في سطر 36dp — الأرض يمين والضيف شمال.
        HomeGoalRow(goals = data.homeGoals, onStart = true)
        Spacer(Modifier.height(HomeLayout.CARD_GOALS_GAP_DP.dp))
        HomeGoalRow(goals = data.awayGoals, onStart = false)
    }
}

/** «2 - 1» بخط 74.6sp؛ ولو المباراة لسه ما بدأتش بشرطة خفيفة في النص. */
@Composable
private fun HomeScoreLine(score: String?) {
    val parts = score?.split("-")?.map { it.trim() } ?: emptyList()
    val home = parts.getOrNull(0)?.takeUnless { it.isBlank() }
    val away = parts.getOrNull(1)?.takeUnless { it.isBlank() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(HomeLayout.CARD_SCORE_ROW_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (home == null || away == null) {
            Text(
                text = "-",
                color = Muted,
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        } else {
            HomeScoreDigit(refLtr(home))
            Text(
                text = "-",
                color = Muted,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 14.dp),
            )
            HomeScoreDigit(refLtr(away))
        }
    }
}

@Composable
private fun HomeScoreDigit(value: String) {
    Text(
        text = value,
        color = SoftWhite,
        fontSize = HomeLayout.CARD_SCORE_SP.sp,
        lineHeight = HomeLayout.CARD_SCORE_ROW_DP.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
    )
}

/** سطر أهداف فريق: وجه الهدف 20dp + الاسم + الدقيقة، في ارتفاع 36dp. */
@Composable
private fun HomeGoalRow(goals: List<RefGoalChip>, onStart: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(HomeLayout.CARD_GOAL_ROW_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (onStart) Arrangement.Start else Arrangement.End,
    ) {
        goals.take(6).forEachIndexed { index, chip ->
            if (index > 0) {
                Text(
                    text = "،",
                    color = Muted,
                    fontSize = 13.sp,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            RemoteImage(
                url = chip.image,
                size = HomeLayout.CARD_GOAL_FACE_DP.dp,
                letter = chip.name.take(1),
            )
            val arabic = chip.name.any { character -> character in '\u0600'..'\u06FF' }
            Text(
                text = " " + homeGoalLabel(chip) + " ",
                color = SoftWhite,
                fontSize = if (arabic) 13.sp else 12.sp,
                lineHeight = 17.sp,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private fun homeGoalLabel(chip: RefGoalChip): String =
    if (chip.minute != null) {
        refLtr(chip.name) + " (" + chip.minute + ")"
    } else {
        refLtr(chip.name)
    }
