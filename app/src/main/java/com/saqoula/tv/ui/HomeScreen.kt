package com.saqoula.tv.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.Text
import com.saqoula.tv.R
import com.saqoula.tv.data.AppsRepository
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.HomeFixtureDetail
import com.saqoula.tv.data.HomeFixtureDetails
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
import com.saqoula.tv.image.ImageCache
import com.saqoula.tv.image.ImageDiskCache
import com.saqoula.tv.image.RemoteImage
import com.saqoula.tv.net.NetGate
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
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

/** 0.62.0: ساعة الهيدر بالثواني «12:22:35». */
private val clockSecondsFormat = DateTimeFormatter.ofPattern("HH:mm:ss", arabicLocale)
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
    const val APPS_ICON_DP = 28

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
    const val CARD_PAD_TOP_DP = 14
    const val CARD_COMP_DP = 13
    const val CARD_COMP_TO_STATUS_DP = 6
    const val CARD_STATUS_ROW_DP = 20
    const val CARD_STATUS_TO_LOGOS_DP = 6
    const val CARD_LOGO_DP = 64
    const val CARD_LOGO_OFFSET_DP = 127
    const val CARD_LOGOS_TO_NAMES_DP = 4
    const val CARD_NAMES_ROW_DP = 26
    const val CARD_NAME_BOX_DP = 205
    const val CARD_NAMES_TO_SCORE_DP = 6
    const val CARD_SCORE_ROW_DP = 74
    const val CARD_SCORE_SP = 74.6f
    const val CARD_SCORE_TO_GOALS_DP = 6
    const val CARD_GOAL_ROW_DP = 36
    const val CARD_GOALS_GAP_DP = 2.5f
    const val CARD_GOAL_FACE_DP = 20
}


/**
 * 0.60.1 — الرئيسية بلا سكرول: كل باند وزنه من ارتفاع الشاشة، ومجموع الأوزان = 1.
 *
 *   هيدر 0.10 | كروت 0.42 | طقس وصلاة 0.16 | تطبيقات 0.13 | آية 0.05 | أخبار 0.04
 *   + فواصل 0.10 (11، 1، 28، 13 من 53)  =  1.00
 *
 * مفيش رقم ثابت بالـdp على العمود: 720p و4K بياخدوا نفس التوزيع بالظبط، وكل باند
 * بيحسب معامل تصغير لمحتواه من نسبته، فلو الشاشة صغّرت المحتوى صغّر معاها.
 */
internal object HomeBands {
    const val HEADER = 0.10f
    const val CARDS = 0.45f
    const val WEATHER_PRAYER = 0.16f
    const val APPS = 0.15f
    const val NEWS = 0.04f

    /**
     * 0.62.0: شريط الآية اتشال من الباندات، والفواصل لسه 0.10 من الشاشة موزّعة بنسبة
     * أطوالها الأصلية (11 : 1 : 41). المجموع: 0.10 + 0.45 + 0.16 + 0.15 + 0.04 + 0.10 = 1.00
     */
    private const val GAP_TOTAL = 0.10f
    const val GAP_CARDS_TO_WEATHER = GAP_TOTAL * 11f / 53f
    const val GAP_WEATHER_TO_APPS = GAP_TOTAL * 1f / 53f
    const val GAP_APPS_TO_NEWS = GAP_TOTAL * 41f / 53f

    /** مرجع ارتفاع محتوى كل باند بالـdp (مقاسات 0.59.0) — عليه بيتحسب معامل التصغير. */
    const val HEADER_REF_DP = 96f
    const val CARDS_REF_DP = 394f
    const val WEATHER_PRAYER_REF_DP = 158f
    const val APPS_REF_DP = 124f
    const val NEWS_REF_DP = 33f
}

/**
 * باند في الرئيسية: ارتفاعه وزنه من الشاشة، ومحتواه بيترسم بكثافة معدّلة =
 * (وزن الباند × ارتفاع الشاشة) ÷ ارتفاع مرجعه، فكل dp وsp جواه بيتمدد أو يتصغّر
 * بنفس النسبة. clipToBounds بيمنع أي عنصر يعدّي على الباند اللي تحته.
 */
@Composable
private fun ColumnScope.HomeBand(
    weight: Float,
    refDp: Float,
    screenHeightDp: Float,
    content: @Composable () -> Unit,
) {
    val scale = (weight * screenHeightDp / refDp).coerceIn(0.2f, 4f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .weight(weight)
            .clipToBounds(),
    ) {
        ScaledDensity(scale = scale, content = content)
    }
}

/** فاصل بين باندين — وزنه من الشاشة زي الباندات، مش رقم ثابت. */
@Composable
private fun ColumnScope.BandGap(weight: Float) {
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .weight(weight),
    )
}

/** بيعيد تعريف الكثافة، فكل dp وsp جوه الباند بيتحجّم بنفس النسبة. */
@Composable
private fun ScaledDensity(scale: Float, content: @Composable () -> Unit) {
    val base = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(base.density * scale, base.fontScale),
        content = content,
    )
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

/** 0.62.0: ساعة الثانية — بتعيد رسم اللي بيقراها بس (ساعة الهيدر). */
@Composable
private fun rememberSecondClock(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            val wait = 1_000L - (System.currentTimeMillis() % 1_000L)
            delay(if (wait < 60L) 60L else wait)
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
    // 0.62.0: تفاصيل الكارت (القناة والمعلق والحكم والاستاد والأهداف) من fixtures.json،
    // بتتملى مرة واحدة وبتتدمج مع بيانات matches.json.
    var fixtureDetails by remember { mutableStateOf<Map<String, HomeFixtureDetail>>(emptyMap()) }
    LaunchedEffect(Unit) {
        fixtureDetails = HomeFixtureDetails.load()
    }
    val apps = remember { AppsRepository.launchableApps(context) }

    var cacheAge by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    // 0.60.1: لوحة البحث من زرار البحث في الهيدر.
    var searchOpen by remember { mutableStateOf(false) }
    // 0.58.0: الرجوع الأول بيقفل الدرج الجانبي لو مفتوح، وبعد كده بيتعامل
    // معاه المسار العام في MainActivity (رسالة الخروج على الرئيسية).
    BackHandler(enabled = menuOpen) { menuOpen = false }
    BackHandler(enabled = searchOpen) { searchOpen = false }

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

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                // 0.60.1: كل حاجة بتتحسب من مقاس الشاشة — مفيش رقم ثابت على العمود.
                val screenHeightDp = maxHeight.value
                val screenWidthDp = maxWidth.value
                // الهامش الأفقي: 8dp أو 0.5% من العرض، الأصغر (كان 46dp).
                val sidePadDp = minOf(8f, screenWidthDp * 0.005f)

                Column(modifier = Modifier.fillMaxSize()) {
                    // 0.62.0: الباندات جوه عمود داخلي (0.96 من الارتفاع)، وشريط الأخبار
                    // برّه الهامش عشان ياخد العرض الكامل من حافة لحافة.
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(0.96f)
                            .padding(horizontal = sidePadDp.dp),
                    ) {
                    // 1) الهيدر — 10% من الشاشة، من أول بكسل فوق.
                    HomeBand(
                        weight = HomeBands.HEADER,
                        refDp = HomeBands.HEADER_REF_DP,
                        screenHeightDp = screenHeightDp,
                    ) {
                        HeaderBar(
                            name = SaqoulaSettings.state.userName,
                            prayer = prayer,
                            notice = cacheAge,
                            refreshing = RefreshBus.working,
                            onRefresh = refresh,
                            onMenu = { menuOpen = true },
                            onSearch = { searchOpen = true },
                        )
                    }

                    // 2) كروت المباريات — 42%: 3 كروت متساوية في العرض والارتفاع.
                    HomeBand(
                        weight = HomeBands.CARDS,
                        refDp = HomeBands.CARDS_REF_DP,
                        screenHeightDp = screenHeightDp,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(HomeLayout.CARD_GAP_DP.dp),
                        ) {
                            val shown = matches.take(3)
                            if (shown.isEmpty()) {
                                repeat(3) { slot ->
                                    key("loading-$slot") {
                                        MatchCardPlaceholder(
                                            index = slot + 1,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            } else {
                                shown.forEachIndexed { index, match ->
                                    key(match.clubId.ifBlank { match.home + match.away }) {
                                        HomeMatchCard(
                                            data = withFixtureDetails(
                                                refCardForFollowed(match, scorerPhotos),
                                                match,
                                                fixtureDetails,
                                            ),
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
                    }
                    BandGap(HomeBands.GAP_CARDS_TO_WEATHER)

                    // 3) الطقس (650) والصلاة (904) — 16%.
                    HomeBand(
                        weight = HomeBands.WEATHER_PRAYER,
                        refDp = HomeBands.WEATHER_PRAYER_REF_DP,
                        screenHeightDp = screenHeightDp,
                    ) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            WeatherCard(
                                weather = weather,
                                onClick = onOpenWeather,
                                modifier = Modifier.weight(HomeLayout.WEATHER_WEIGHT),
                            )
                            Spacer(Modifier.width(HomeLayout.WEATHER_PRAYER_GAP_DP.dp))
                            PrayerCard(
                                prayer = prayer,
                                verse = verse,
                                modifier = Modifier.weight(HomeLayout.PRAYER_WEIGHT),
                            )
                        }
                    }
                    BandGap(HomeBands.GAP_WEATHER_TO_APPS)

                    // 4) صف التطبيقات — 15%: 4 أبواب دين + 9 تطبيقات، 13 خانة في صف واحد.
                    HomeBand(
                        weight = HomeBands.APPS,
                        refDp = HomeBands.APPS_REF_DP,
                        screenHeightDp = screenHeightDp,
                    ) {
                        FaithAppsRow(
                            apps = apps,
                            context = context,
                            onOpenRoute = onOpenRoute,
                        )
                    }
                    BandGap(HomeBands.GAP_APPS_TO_NEWS)
                    }

                    // 5) شريط الأخبار — 4%، العرض الكامل، وآخر باند لآخر بكسل في الشاشة.
                    HomeBand(
                        weight = HomeBands.NEWS,
                        refDp = HomeBands.NEWS_REF_DP,
                        screenHeightDp = screenHeightDp,
                    ) {
                        NewsTicker(
                            news = news,
                            onClick = onOpenNews,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            if (menuOpen) {
                SideMenu(
                    onClose = { menuOpen = false },
                    onOpenRoute = onOpenRoute,
                )
            }

            if (searchOpen) {
                SearchOverlay(
                    onClose = { searchOpen = false },
                    onOpenRoute = onOpenRoute,
                )
            }

            SaqoulaIsland(onOpenRoute = onOpenRoute)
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
 * الهيدر 0.60.1 — باند واحد بارتفاعه النسبي: الاسم والتاريخ على اليمين، وعلى
 * الشمال من القائمة: قائمة، HDMI 1، HDMI 2، بحث، عدّاد الصلاة، تحديث، الساعة.
 * شريط حالة الصلاة القديم (سطر + شريط بعرض الشاشة) اتشال، ومكانه العدّاد الصغير.
 */
@Composable
private fun HeaderBar(
    name: String,
    prayer: PrayerTimes,
    notice: String?,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onMenu: () -> Unit,
    onSearch: () -> Unit,
) {
    val now = rememberMinuteClock()
    val tick = rememberSecondClock()
    val today = now.toLocalDate()
    val dateLine = remember(today) {
        val gregorian = dateFormat.format(today)
        val hijri = hijriFormat.format(HijrahDate.from(today))
        "$gregorian • $hijri".isolated()
    }
    val progress = prayerProgress(prayer.times, now.toLocalTime())

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepNavy)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // 0.62.0: الساعة على اليمين بالثواني — أول عنصر في الصف (RTL).
        OneLineText(
            text = clockSecondsFormat.format(tick).isolated(),
            color = SoftWhite,
            fontWeight = FontWeight.Bold,
            size = 26.sp,
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            OneLineText(
                text = name,
                color = Gold,
                fontWeight = FontWeight.Bold,
                size = 24.sp,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OneLineText(text = dateLine, color = Muted, size = 12.sp)
                if (notice != null) {
                    OneLineText(text = notice.isolated(), color = Live, size = 11.sp)
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 10.dp),
        ) {
            MenuButton(onMenu)
            HdmiButton(input = "1")
            HdmiButton(input = "2")
            SearchButton(onSearch = onSearch)
            PrayerCountdownBar(progress = progress)
            RefreshButton(refreshing = refreshing, onRefresh = onRefresh)
        }
    }
}

/**
 * زر مدخل HDMI — ACTION_VIEW على tvinput://hdmi/1 و 2. لو الجهاز مش عنده مدخل
 * أو مش بيدعم النيّة، رسالة «المدخل مش متاح» بدل الكراش.
 */
@Composable
private fun HdmiButton(input: String) {
    val context = LocalContext.current
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Box(
        modifier = Modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .size(width = 46.dp, height = 32.dp)
            .background(if (focused) Gold.copy(alpha = 0.25f) else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { openHdmiInput(context, input) },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "HDMI $input",
            color = if (focused) Gold else SoftWhite,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

private fun openHdmiInput(context: Context, input: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("tvinput://hdmi/$input"))
    try {
        context.startActivity(intent)
    } catch (error: Exception) {
        Toast.makeText(context, "المدخل مش متاح", Toast.LENGTH_SHORT).show()
    }
}

/** زر البحث — بيفتح لوحة البحث على أقسام الرئيسية. */
@Composable
private fun SearchButton(onSearch: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Box(
        modifier = Modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .size(32.dp)
            .background(if (focused) Gold.copy(alpha = 0.25f) else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onSearch() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "🔍",
            color = SoftWhite,
            fontSize = 14.sp,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * عدّاد الصلاة 0.60.1 — 180dp عرض و8dp ارتفاع: الشريط الذهبي بيتقلّص مع الوقت
 * المتبقي، وفوقه سطر 10sp «العشاء بعد 1:19». بيتحدّث مع ساعة الدقيقة.
 */
@Composable
private fun PrayerCountdownBar(progress: PrayerProgress?) {
    Column(
        modifier = Modifier.width(180.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        OneLineText(
            text = if (progress == null) {
                "المواقيت لسه مش متاحة"
            } else {
                "${progress.nextName} بعد ${countdownText(progress.minutesLeft)}".isolated()
            },
            color = SoftWhite,
            fontWeight = FontWeight.SemiBold,
            size = 10.sp,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .background(NavyDeepLine, RoundedCornerShape(SaqoulaRadius.Pill)),
        ) {
            if (progress != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((1f - progress.fraction).coerceIn(0.02f, 1f))
                        .fillMaxHeight()
                        .background(Gold, RoundedCornerShape(SaqoulaRadius.Pill)),
                )
            }
        }
    }
}

/** «1:19» أو «19 د» — الوقت المتبقي على الصلاة بصيغة قصيرة. */
private fun countdownText(minutes: Long): String {
    if (minutes <= 0L) return "دلوقتي"
    val hours = minutes / 60L
    val rest = minutes % 60L
    return if (hours > 0L) "$hours:${rest.toString().padStart(2, '0')}" else "$rest د"
}

/** لوحة البحث: خانة كتابة وقايمة أقسام بتتفلتر وهي بتتكتب. */
@Composable
private fun SearchOverlay(onClose: () -> Unit, onOpenRoute: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val results = remember(query) {
        val words = query.trim()
        if (words.isBlank()) menuItems else menuItems.filter { it.title.contains(words) }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE6000000))
            .clickable { onClose() },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.45f)
                .background(DeepNavy, RoundedCornerShape(SaqoulaRadius.M))
                .border(1.dp, Gold.copy(alpha = 0.4f), RoundedCornerShape(SaqoulaRadius.M))
                .padding(14.dp)
                .clickable { },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "🔍", fontSize = 16.sp, maxLines = 1, softWrap = false)
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(color = SoftWhite, fontSize = 14.sp),
                    cursorBrush = SolidColor(Gold),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester),
                )
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(items = results) { item ->
                    MenuRow(
                        item = item,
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
private fun PrayerCard(prayer: PrayerTimes, verse: Verse?, modifier: Modifier = Modifier) {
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

        // 0.62.0: الآية بقت سطر صغير جوه كارت الصلاة (كانت باند 5% لوحده)، وبتتغير كل ساعة.
        if (verse != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                OneLineText(
                    text = "\uFD3F " + verse.text + " \uFD3E",
                    color = GoldSoft,
                    fontWeight = FontWeight.SemiBold,
                    size = 11.sp,
                )
                if (verse.surah.isNotBlank()) {
                    Spacer(Modifier.width(6.dp))
                    OneLineText(text = "سورة " + verse.surah, color = Muted, size = 10.sp)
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

/** تطبيق معروف بيظهر في صف الرئيسية حتى لو لسه مش متثبت على الجهاز. */
private data class KnownApp(val label: String, val glyph: String, val packageName: String)

// 0.63.0: تسع تطبيقات بأسماء عربية كاملة وبنفس الترتيب دايًا — الخانة بتفضل موجودة
// حتى لو التطبيق مش متثبت، بس بتبقى باهتة ومعاها «تثبيت».
private val knownApps = listOf(
    KnownApp("يوتيوب", "▶", "com.google.android.youtube.tv"),
    KnownApp("نتفليكس", "🎬", "com.netflix.ninja"),
    KnownApp("شاهد", "🎥", "com.shahid.mbc.androidtv"),
    KnownApp("ستارزبلاي", "★", "com.starzplay.tv"),
    KnownApp("تود", "⚽", "com.tod.tv"),
    KnownApp("بي إن", "🏆", "com.beinsports.androidtv"),
    KnownApp("ثمانية", "🎙", "com.thmanyah.tv"),
    KnownApp("إس إس سي", "⚑", "com.ssc.tv"),
    KnownApp("برايم", "🎞", "com.amazon.amazonvideo.factory.tv"),
)

/** خانة تطبيق: التطبيق المعروف، ولو متثبت على الجهاز بناخد منه الأيقونة. */
private data class AppSlot(
    val label: String,
    val glyph: String,
    val packageName: String,
    val installed: DeviceApp?,
) {
    val key: String get() = "known:$packageName"
}

/**
 * 0.63.0: الخانات التسعة هي المعروفة بالاسم والترتيب — التطبيقات اللي على الجهاز
 * بتدخل بس لو هي واحدة من التسعة دي. قبل كده أي تطبيق متثبت كان بياخد خانة
 * ويطرد واحد من التسعة، فاللي كان بيظهر مش التسعة المطلوبين.
 */
private fun appSlots(installed: List<DeviceApp>): List<AppSlot> = knownApps.map { known ->
    AppSlot(
        label = known.label,
        glyph = known.glyph,
        packageName = known.packageName,
        installed = installed.firstOrNull { it.packageName == known.packageName },
    )
}

/**
 * صف التطبيقات 0.63.0: 13 خانة في صف واحد دايًا — 4 أبواب دين وبعدهم 9 تطبيقات.
 *
 * كل خانة `weight(1f)` وارتفاعها ارتفاع الباند، ومفيش فواصل بين الخانات: الصف
 * كله بيتقسم على 13 بالتساوي على أي مقاس شاشة، فمفيش خانة أعرض من التانية ولا فراغ.
 */
@Composable
private fun FaithAppsRow(
    apps: List<DeviceApp>,
    context: Context,
    onOpenRoute: (String) -> Unit,
) {
    val slots = remember(apps) { appSlots(apps) }
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        faithDoors.forEach { door ->
            key(door.route) {
                FaithTile(
                    door = door,
                    onOpen = { onOpenRoute(door.route) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
        slots.forEach { slot ->
            key(slot.key) {
                val app = slot.installed
                AppTile(
                    label = slot.label,
                    glyph = slot.glyph,
                    icon = app?.icon,
                    installed = app != null,
                    onOpen = {
                        if (app != null) {
                            AppsRepository.launch(context, app.packageName)
                        } else {
                            openStore(context, slot.packageName, slot.label)
                        }
                    },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

/**
 * بيفتح متجر بلاي على صفحة التطبيق نفسه (وبالاحتياطي على نتايج البحث باسمه)،
 * ولو المتجر مش متاح خالص رسالة عربية بدل الكراش.
 */
private fun openStore(context: Context, packageName: String, label: String) {
    val search = Uri.encode(label)
    val attempts = listOf(
        "market://details?id=$packageName",
        "https://play.google.com/store/apps/details?id=$packageName",
        "market://search?q=$search",
        "https://play.google.com/store/search?q=$search",
    )
    for (url in attempts) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            return
        } catch (error: Exception) {
            // بنجرب اللي بعده
        }
    }
    Toast.makeText(context, "المتجر مش متاح", Toast.LENGTH_SHORT).show()
}

/**
 * خانة في صف التطبيقات 0.63.0: خلفية زي باقي كروت الرئيسية بالظبط (CardNavy ونفس
 * الحواف)، إطار 2dp بيتلوّن ذهبي بالفوكس، والأيقونة 28dp والاسم 12sp في سطر واحد.
 *
 * مفيش focusLift هنا: الفوكس ما بيكبّرش الخانة ولا بيزقّ الصف، والإطار هو اللي
 * بيوضّح الفوكس. الخلفية زيها زي أي كارت، والفرق في التطبيق اللي مش متثبت هو
 * باهتان الأيقونة وسطر «تثبيت» تحته.
 */
@Composable
private fun FaithTile(door: FaithDoor, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Column(
        modifier = modifier
            .pressBounce()
            .background(CardNavy, shape)
            .border(2.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen() }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(HomeMetrics.APPS_ICON_DP.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = door.glyph,
                fontSize = 22.sp,
                maxLines = 1,
                softWrap = false,
            )
        }
        Spacer(Modifier.height(3.dp))
        OneLineText(
            text = door.label,
            color = if (focused) Gold else SoftWhite,
            fontWeight = FontWeight.SemiBold,
            size = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * خانة تطبيق 0.63.0: أيقونة 28dp والاسم 12sp في سطر واحد (ellipsis لو طويل).
 * التطبيق اللي مش متثبت: الخانة زي ما هي، الأيقونة باهتة، الاسم عادي، وتحته
 * «تثبيت» 9sp — والضغط بيفتح المتجر.
 */
@Composable
private fun AppTile(
    label: String,
    glyph: String,
    icon: ImageBitmap?,
    installed: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Column(
        modifier = modifier
            .pressBounce()
            .background(CardNavy, shape)
            .border(2.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen() }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(HomeMetrics.APPS_ICON_DP.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (icon != null) {
                Image(
                    bitmap = icon,
                    contentDescription = label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(HomeMetrics.APPS_ICON_DP.dp)
                        .alpha(if (installed) 1f else 0.45f),
                )
            } else {
                Text(
                    text = glyph,
                    color = if (installed) Gold else Muted.copy(alpha = 0.6f),
                    fontSize = 22.sp,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            color = if (focused) Gold else SoftWhite,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!installed) {
            Text(
                text = "تثبيت",
                color = Gold.copy(alpha = 0.75f),
                fontSize = 9.sp,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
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
                bottom = 8.dp,
            ),
        // 0.62.0: الفراغ الفاضي تحت النتيجة اتوزّع بالتساوي بدل ما يتكدّس في الآخر.
        verticalArrangement = Arrangement.SpaceEvenly,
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
            TeamCrest(
                url = data.homeLogo,
                size = HomeLayout.CARD_LOGO_DP.dp,
                letter = data.homeName.take(1),
            )
            Spacer(Modifier.weight(1f))
            TeamCrest(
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
                size = 16.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(HomeLayout.CARD_NAME_BOX_DP.dp),
            )
            OneLineText(
                text = data.awayName,
                color = SoftWhite,
                fontWeight = FontWeight.Bold,
                size = 16.sp,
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

        // 7) تفاصيل المباراة 11sp: القناة والمعلق في سطر، والحكم والاستاد في سطر.
        //    أي حقل مش موجود بيتشال سطره خالص.
        val topLine = listOfNotNull(
            data.channel?.takeIf { it.isNotBlank() }?.let { "📺 " + it },
            data.commentator?.takeIf { it.isNotBlank() }?.let { "🎙 " + it },
        )
        val bottomLine = listOfNotNull(
            data.referee?.takeIf { it.isNotBlank() }?.let { "⚖ " + it },
            data.stadium?.takeIf { it.isNotBlank() }?.let { "🏟 " + it },
        )
        if (topLine.isNotEmpty()) MatchDetailLine(parts = topLine)
        if (bottomLine.isNotEmpty()) MatchDetailLine(parts = bottomLine)
    }
}

/** سطر تفاصيل صغير جوه كارت المباراة (11sp) — النص كله في سطر واحد. */
@Composable
private fun MatchDetailLine(parts: List<String>) {
    OneLineText(
        text = parts.joinToString("  ·  ").isolated(),
        color = Muted,
        size = 11.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * 0.62.0: بيكمّل بيانات الكارت من fixtures.json — القناة والمعلق والحكم والاستاد
 * والأهداف. اللي جاي من matches.json بيفضل زي ما هو، والناقص بس هو اللي بيتملى.
 */
private fun withFixtureDetails(
    data: RefCardData,
    match: ClubMatch,
    details: Map<String, HomeFixtureDetail>,
): RefCardData {
    val extra = details[HomeFixtureDetails.key(match.home, match.away)] ?: return data
    val homeGoals = if (data.homeGoals.isEmpty()) {
        extra.homeGoals.map { RefGoalChip(it.player, it.minute, it.image) }
    } else {
        data.homeGoals
    }
    val awayGoals = if (data.awayGoals.isEmpty()) {
        extra.awayGoals.map { RefGoalChip(it.player, it.minute, it.image) }
    } else {
        data.awayGoals
    }
    return data.copy(
        channel = data.channel ?: extra.channel,
        commentator = data.commentator ?: extra.commentator,
        referee = data.referee ?: extra.referee,
        stadium = data.stadium ?: extra.venue,
        homeGoals = homeGoals,
        awayGoals = awayGoals,
    )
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
    // 0.60.1: أول هدفين وبعدهم «+N» — عشان السطر ما يطولش ويفضل في ارتفاعه.
    val shown = goals.take(2)
    val extra = goals.size - shown.size
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(HomeLayout.CARD_GOAL_ROW_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (onStart) Arrangement.Start else Arrangement.End,
    ) {
        shown.forEachIndexed { index, chip ->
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
        if (extra > 0) {
            Text(
                text = " +$extra ",
                color = Gold.copy(alpha = 0.9f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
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

/**
 * 0.62.0: شعار الفريق جوه مربع 64dp — بـContentScale.Fit فمايتقصش أبدًا، ومن غير
 * دايرة ولا خلفية ولا إطار ولا ظل حواليه. الشعار لوحده على خلفية الكارت.
 */
@Composable
private fun TeamCrest(url: String?, size: Dp, letter: String = "") {
    val link = url.orEmpty()
    var image by remember(link) { mutableStateOf(ImageCache.get(link)) }
    LaunchedEffect(link) {
        if (link.isBlank() || image != null) return@LaunchedEffect
        if (ImageCache.hasFailed(link)) return@LaunchedEffect
        val loaded = loadCrest(link)
        if (loaded != null) {
            ImageCache.put(link, loaded)
            image = loaded
        } else {
            ImageCache.markFailed(link)
        }
    }
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        val bitmap = image
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (letter.isNotBlank()) {
            Text(
                text = letter,
                color = Muted.copy(alpha = 0.65f),
                fontSize = 20.sp,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private suspend fun loadCrest(link: String): ImageBitmap? {
    val saved = withContext(Dispatchers.IO) { ImageDiskCache.read(link) }
    if (saved != null) return saved.asImageBitmap()
    val bytes = downloadBytes(link) ?: return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val options = BitmapFactory.Options().apply {
        inSampleSize = crestSample(bounds.outWidth, bounds.outHeight)
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
    withContext(Dispatchers.IO) { ImageDiskCache.write(link, bitmap) }
    return bitmap.asImageBitmap()
}

/** شعار بالكامل وحجمه اللي جاي من الشبكة، من غير تكبير فوق 256 بكسل. */
private fun crestSample(width: Int, height: Int): Int {
    if (width <= 0 || height <= 0) return 1
    var sample = 1
    val longest = maxOf(width, height)
    while (longest / sample > 256) sample *= 2
    return sample
}

private suspend fun downloadBytes(link: String): ByteArray? = withContext(Dispatchers.IO) {
    NetGate.limit {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(link).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 6_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "SaqoulaTV")
            }
            if (connection.responseCode !in 200..299) {
                null
            } else {
                connection.inputStream.use { it.readBytes() }
            }
        } catch (error: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }
}
