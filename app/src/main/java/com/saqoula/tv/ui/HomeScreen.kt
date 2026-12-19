package com.saqoula.tv.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import com.saqoula.tv.data.HdmiAppsStore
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
import kotlinx.coroutines.launch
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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.saqoula.tv.ui.theme.SaqoulaMotion
import com.saqoula.tv.ui.theme.SaqoulaEase

private val arabicLocale = Locale("ar", "EG")

/** 0.62.0: ساعة الهيدر بالثواني «12:22:35». */
private val clockSecondsFormat = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)
private val prayerTimeFormat = DateTimeFormatter.ofPattern("h:mm", Locale.US)
private val dateFormat = DateTimeFormatter.ofPattern("EEEE d MMMM", arabicLocale)
    .withDecimalStyle(DecimalStyle.STANDARD)
private val hijriFormat = DateTimeFormatter.ofPattern("d MMMM", arabicLocale)
    .withDecimalStyle(DecimalStyle.STANDARD)
private const val REFRESH_INTERVAL_MS = 5 * 60 * 1000L

private val digitRun = Regex("[0-9]+")

// 0.79.0: ألوان شريط الأخبار — خلفية صفراء زي شرايط الأخبار العاجلة، ونص أسود.
private val NewsYellow = Color(0xFFF5C542)
private val NewsInk = Color(0xFF141414)
private val NewsInkSoft = Color(0xFF3A3A3A)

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
    AutoSizeText(
        text = text,
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        softWrap = false,
        textAlign = textAlign,
        modifier = modifier
    )
}

/**
 * 0.90.20: سطر واحد حقيقي بيصغّر خطه لوحده (AutoSize) لحد ما النص يدخل كامل في
 * العرض المتاح — قياس فعلي بالـTextMeasurer، مفيش ellipsis ومفيش حروف بتتقص.
 */
@Composable
private fun AutoFitOneLineText(
    text: String,
    color: Color,
    baseSize: TextUnit,
    minSize: TextUnit,
    fontWeight: FontWeight = FontWeight.Normal,
    textAlign: TextAlign? = null,
    modifier: Modifier = Modifier,
) {
    val shown = text.trim()
    if (shown.isBlank()) return
    val measurer = rememberTextMeasurer()
    val baseStyle = LocalTextStyle.current
    BoxWithConstraints(modifier = modifier) {
        val maxWidthPx = constraints.maxWidth
        val fitted = remember(shown, maxWidthPx, baseSize, minSize, fontWeight, baseStyle) {
            if (maxWidthPx <= 0 || maxWidthPx == Int.MAX_VALUE) {
                baseSize
            } else {
                var size = baseSize.value
                val floor = minSize.value
                while (size > floor) {
                    val width = measurer.measure(
                        text = shown,
                        style = baseStyle.copy(fontSize = size.sp, fontWeight = fontWeight),
                        maxLines = 1,
                        softWrap = false,
                    ).size.width
                    if (width <= maxWidthPx) break
                    size -= 0.5f
                }
                size.coerceAtLeast(floor).sp
            }
        }
        AutoSizeText(
            text = shown,
            color = color,
            fontSize = fitted,
            fontWeight = fontWeight,
            softWrap = false,
            textAlign = textAlign,
            modifier = Modifier.fillMaxWidth(),
            expand = true
        )
    }
}

internal object HomeMetrics {
    /** هامش الأمان من كل ناحية (نفس TvSafe.SAFE_INSET_DP). */
    const val SAFE_INSET_DP = 12

    /** الفاصل بين البلوكات. */
    const val GAP_DP = 12

    /** ارتفاع كارت المباراة المرجعي (0.48.0) — المرجع للـplaceholder بس. */
    const val CARDS_DP = 208

    /** صف مواقيت الصلاة جوه الكارت: 48dp، بياخد اسم + وقت لكل صلاة. */
    const val PRAYER_TIMES_DP = 70

    /** مربع التطبيق وأيقونته. */
    const val APPS_TILE_DP = 56
    const val APPS_ICON_DP = 34

    /** شريط الأخبار: 40dp ثابت وبيتعرض دايًا. */
    const val NEWS_DP = 52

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
    const val CARD_PAD_TOP_DP = 12
    const val CARD_COMP_DP = 16
    const val CARD_COMP_TO_STATUS_DP = 4
    const val CARD_STATUS_ROW_DP = 26
    const val CARD_STATUS_TO_LOGOS_DP = 3
    const val CARD_LOGO_DP = 96
    const val CARD_LOGOS_TO_NAMES_DP = 3
    const val CARD_NAMES_ROW_DP = 34
    const val CARD_NAME_SP = 26f
    const val CARD_NAME_BOX_DP = 205
    const val CARD_STATUS_SP = 18f
    const val CARD_SCORE_ROW_DP = 38
    const val CARD_SCORE_SP = 26f
    const val CARD_SCORE_TO_GOALS_DP = 4
    const val CARD_GOAL_ROW_DP = 26
    const val CARD_GOALS_GAP_DP = 2.5f
    const val CARD_GOAL_FACE_DP = 20
    const val CARD_DETAIL_SP = 15f
    const val CARD_DETAILS_BAR_DP = 24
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
    // 0.85.0: الفجوة اللي تحت صف التطبيقات اتشالت — صف التطبيقات لازق في شريط
    // الأخبار مباشرة، وفاضل فاصل رفيع واحد بس بين الكروت والطقس والصلاة.
    // المجموع: 0.10 + 0.49 + 0.015 + 0.175 + 0.165 + 0.055 = 1.00
    const val HEADER = 0.085f
    const val CARDS = 0.47f
    const val WEATHER_PRAYER = 0.175f
    const val APPS = 0.16f
    const val NEWS = 0.055f

    const val GAP_CARDS_TO_WEATHER = 0.015f

    /** باند زر «تفعيل إمكانية الدخول / الشاشة الرئيسية» (كان شريط الإذاعة قبل ما ينتقل للهيدر). */
    const val RADIO = 0.04f

    /** مرجع ارتفاع محتوى كل باند بالـdp (مقاسات 0.59.0) — عليه بيتحسب معامل التصغير. */
    const val HEADER_REF_DP = 82f
    const val CARDS_REF_DP = 394f
    const val WEATHER_PRAYER_REF_DP = 158f
    const val APPS_REF_DP = 124f
    const val RADIO_REF_DP = 38f
    const val NEWS_REF_DP = 52f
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
// 0.79.0: الدرج قصير وواضح — 13 مدخل بس. الترتيب والهدافين والأهداف والاسيست
// موجودين في تبويبات «كل المباريات»، وفحص النظام جوه الإعدادات، والمنصات وIPTV
// والأذكار ليها مداخل جوه شاشاتها. «الرئيسية» من غير مسار: بتقفل الدرج وبترجع للرئيسية.
// 0.90.3: الدرج 13 مدخل بس — «الإنشاء والابتهالات» و«المشغل الصوتي» اتشالوا منه؛
// «الإنشاء والابتهالات» تبويب جوه شاشات الدين، والمشغل الصوتي بيفتح من جوه
// شاشات القرآن/القرّاء/الإذاعات/الابتهالات بس.
private val menuItems = listOf(
    MenuItem("الرئيسية", ready = true),
    MenuItem("المفضلة", ready = true, route = "favorites"),
    MenuItem("كل المباريات", ready = true, route = "matches"),
    MenuItem("القنوات", ready = true, route = "channels"),
    MenuItem("الأخبار", ready = true, route = "news"),
    MenuItem("القرآن", ready = true, route = "quran"),
    MenuItem("القرّاء", ready = true, route = "reciters"),
    MenuItem("الابتهالات", ready = true, route = "ibtihalat"),
    MenuItem("الإذاعات", ready = true, route = "radio"),
    MenuItem("الوسائط", ready = true, route = "media"),
    MenuItem("أفلام ومسلسلات", ready = true, route = "media_content"),
    MenuItem("التطبيقات", ready = true, route = "apps"),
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
    onOpenPrayerSettings: (String?) -> Unit = {},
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
    // 0.90.x: التطبيق المختار لكل مدخل HDMI (SharedPreferences).
    LaunchedEffect(Unit) {
        HdmiAppsStore.load(context)
    }

    var cacheAge by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    // 0.60.1: لوحة البحث من زرار البحث في الهيدر.
    var searchOpen by remember { mutableStateOf(false) }
    // 0.90.x: شاشة «إضافة تطبيق» — المستخدم هو اللي بيختار تطبيقات الرئيسية.
    var appsPickerOpen by remember { mutableStateOf(false) }
    // 0.90.45: حوار «اختر الإذاعة» — Overlay على مستوى الشاشة كلها، يتفتح من زر ⋮ بس.
    val radioChooserOpen by RadioHub.chooserOpen
    // 0.58.0: الرجوع الأول بيقفل الدرج الجانبي لو مفتوح، وبعد كده بيتعامل
    // معاه المسار العام في MainActivity (رسالة الخروج على الرئيسية).
    BackHandler(enabled = menuOpen) { menuOpen = false }
    BackHandler(enabled = searchOpen) { searchOpen = false }
    BackHandler(enabled = appsPickerOpen) { appsPickerOpen = false }
    BackHandler(enabled = radioChooserOpen) { RadioHub.chooserOpen.value = false }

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
            val freshNews = RemoteData.tickerNews()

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
                            onOpenRadios = { onOpenRoute("radio") },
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
                                onOpenSettings = onOpenPrayerSettings,
                                modifier = Modifier.weight(HomeLayout.PRAYER_WEIGHT),
                            )
                        }
                    }
                    // 3.5) زر «تفعيل إمكانية الدخول / الشاشة الرئيسية» — 4% (مكان شريط الإذاعة القديم).
                    HomeBand(
                        weight = HomeBands.RADIO,
                        refDp = HomeBands.RADIO_REF_DP,
                        screenHeightDp = screenHeightDp,
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            AccessibilityShortcut(
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    // 4) صف التطبيقات — 16.5%: تطبيقات الجهاز بس، والخانات على عرض الباند كله.
                    HomeBand(
                        weight = HomeBands.APPS,
                        refDp = HomeBands.APPS_REF_DP,
                        screenHeightDp = screenHeightDp,
                    ) {
                        HomeAppsRow(
                            context = context,
                            pickerOpen = appsPickerOpen,
                            onOpenPicker = { appsPickerOpen = true },
                        )
                    }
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

            SideMenu(
                visible = menuOpen,
                onClose = { menuOpen = false },
                onOpenRoute = onOpenRoute,
            )

            if (searchOpen) {
                SearchOverlay(
                    onClose = { searchOpen = false },
                    onOpenRoute = onOpenRoute,
                )
            }

            // 0.90.x: شاشة إضافة تطبيقات الرئيسية — فوق الرئيسية وشغالة بالريموت.
            if (appsPickerOpen) {
                HomeAppsPickerOverlay(
                    onClose = { appsPickerOpen = false },
                )
            }

            // 0.90.45: حوار «اختر الإذاعة» — لوحة أنيقة في نص الشاشة فوق كل حاجة.
            if (radioChooserOpen) {
                RadioChooserOverlay(
                    onClose = { RadioHub.chooserOpen.value = false },
                    onOpenAll = {
                        RadioHub.chooserOpen.value = false
                        onOpenRoute("radio")
                    },
                )
            }

        }
    }
}

/** 0.91.0: طبقة الخلفية — شبكة خطوط خفيفة جدًا + وهج ذهبي + تعتيم سفلي + علامة Espi TV. */
@Composable
private fun BackdropWatermark() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val w = size.width
                val h = size.height
                val rows = 10
                for (i in 1 until rows) {
                    val y = h * i / rows
                    drawLine(
                        color = Color(0x08FFFFFF),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
                val glowRadius = w * 0.55f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Gold.copy(alpha = 0.10f), Color.Transparent),
                        center = Offset(w, 0f),
                        radius = glowRadius,
                    ),
                    radius = glowRadius,
                    center = Offset(w, 0f),
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color(0x55000000)),
                        startY = h * 0.62f,
                        endY = h,
                    ),
                )
            },
    ) {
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
}

/**
 * الهيدر 0.60.1 — باند واحد بارتفاعه النسبي: الاسم والتاريخ، عدّاد الصلاة والساعة
 * على اليمين، وعلى الشمال: القائمة، HDMI 1، HDMI 2، شريط الإذاعة (إذاعة القرآن + ⋮)،
 * البحث، التحديث.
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
    onOpenRadios: () -> Unit,
) {
    val now = rememberMinuteClock()
    val tick = rememberSecondClock()
    val today = now.toLocalDate()
    val dateLine = remember(today) {
        val gregorian = dateFormat.format(today)
        val hijri = hijriFormat.format(HijrahDate.from(today))
        ltrNumbersIn("$gregorian • $hijri")
    }
    val progress = prayerProgress(prayer.times, now.toLocalTime())
    val shape = RoundedCornerShape(SaqoulaRadius.M)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .glassPanel(shape = shape, strong = true, showAccent = false)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // 0.91.0: عدّاد الصلاة، وبعده الساعة الكبيرة.
            PrayerCountdownBar(progress = progress)
            Spacer(Modifier.width(12.dp))
            OneLineText(
                text = remember(tick) { ltr(clockSecondsFormat.format(tick)) },
                color = SoftWhite,
                fontWeight = FontWeight.Bold,
                size = 28.sp,
            )
            Spacer(Modifier.width(12.dp))
            // الاسم (Madrid) والتاريخ — في النص، والاسم ذهبي.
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
                    OneLineText(text = dateLine, color = Muted, size = 13.sp)
                    if (notice != null) {
                        OneLineText(text = ltrNumbersIn(notice), color = Live, size = 12.sp)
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
                // شريط «الإذاعة» (إذاعة القرآن + ⋮) في نفس سطر HDMI 1 / HDMI 2.
                HomeRadioBar(
                    modifier = Modifier.width(360.dp).height(44.dp),
                    onOpenRadios = onOpenRadios,
                )
                SearchButton(onSearch = onSearch)
                RefreshButton(refreshing = refreshing, onRefresh = onRefresh)
            }
        }
    }
}

/**
 * زر مدخل HDMI — بيفتح إعدادات مدخلات/مصادر التلفاز بالترتيب:
 * TV_INPUT_SETTINGS ← android.intent.action.TV_INPUT ← شاشة Inputs في
 * com.android.tv.settings ← HDMI_SETTINGS ← شاشة العرض ← إعدادات النظام.
 * لو مفيش ولا واحدة موجودة، رسالة عربية واضحة بدل الكراش.
 */
@Composable
private fun HdmiButton(input: String) {
    val context = LocalContext.current
    var focused by remember { mutableStateOf(false) }
    val chosen = HdmiAppsStore.packageFor(input)
    val chosenLabel = remember(chosen) {
        if (chosen.isBlank()) null else HdmiAppsStore.labelOf(context, chosen)
    }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Box(
        modifier = Modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .size(width = 58.dp, height = 40.dp)
            .background(
                brush = if (focused) {
                    Brush.verticalGradient(listOf(GoldSoft, Gold))
                } else {
                    Brush.verticalGradient(listOf(CardNavyHigh.copy(alpha = 0.92f), CardNavy.copy(alpha = 0.92f)))
                },
                shape = shape,
            )
            .border(if (focused) 2.dp else 1.dp, if (focused) SoftWhite else Line.copy(alpha = 0.9f), shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { openHdmiInput(context, input) },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        ) {
            Text(
                text = "HDMI $input",
                color = if (focused) HomeGlass.inkDark else SoftWhite,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
            if (chosenLabel != null) {
                AutoSizeText(
                    text = chosenLabel,
                    color = if (focused) HomeGlass.inkDark else GoldSoft,
                    fontSize = 8.sp,
                    minFontSize = 5.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                    expand = true,
                )
            }
        }
    }
}

internal fun openHdmiInput(context: Context, input: String) {
    // 0.90.x: لو المستخدم اختار تطبيق لـHDMI ده من الإعدادات، بنفتحه على طول.
    // لو الاختيار فاضي أو التطبيق مش متاح/مش متثبت، بنكمل على سلسلة إعدادات المداخل.
    val chosen = HdmiAppsStore.packageFor(input)
    if (chosen.isNotBlank() && HdmiAppsStore.launchChosen(context, chosen)) return
    if (TvInputLauncher.openInput(context, input)) return
    val candidates = listOf(
        Intent("android.settings.TV_INPUT_SETTINGS"),
        Intent("android.intent.action.TV_INPUT"),
        Intent().setClassName(
            "com.android.tv.settings",
            "com.android.tv.settings.inputs.InputsActivity",
        ),
        Intent("android.settings.HDMI_SETTINGS"),
        Intent(Settings.ACTION_DISPLAY_SETTINGS),
        Intent(Settings.ACTION_SETTINGS),
    )
    for (candidate in candidates) {
        val opened = runCatching {
            val resolved = candidate.resolveActivity(context.packageManager)
            if (resolved == null) return@runCatching false
            context.startActivity(Intent(candidate).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
        if (opened) return
    }
    Toast.makeText(
        context,
        "مش قادر أفتح المدخل من التطبيق — اختار تطبيق من الإعدادات › HDMI 1 و2 أو افتح المدخلات من الريموت",
        Toast.LENGTH_LONG,
    ).show()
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
            .size(40.dp)
            .background(
                brush = if (focused) {
                    Brush.verticalGradient(listOf(GoldSoft, Gold))
                } else {
                    Brush.verticalGradient(listOf(CardNavyHigh.copy(alpha = 0.92f), CardNavy.copy(alpha = 0.92f)))
                },
                shape = shape,
            )
            .border(if (focused) 2.dp else 1.dp, if (focused) SoftWhite else Line.copy(alpha = 0.9f), shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onSearch() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "🔍",
            color = SoftWhite,
            fontSize = 15.sp,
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
                "${progress.nextName} بعد ${ltrNumbersIn(countdownText(progress.minutesLeft))}"
            },
            color = SoftWhite,
            fontWeight = FontWeight.SemiBold,
            size = 12.sp,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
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
    val resultState = rememberLazyListState()
    rememberTvListFocus(resultState)
    DisposableEffect(Unit) {
        TvModal.enter()
        onDispose { TvModal.exit() }
    }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val results = remember(query) {
        val words = query.trim()
        if (words.isBlank()) menuItems else menuItems.filter { it.title.contains(words) }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE6000000))
            .clickable { onClose() }
            .focusProperties { canFocus = false },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.45f)
                .background(DeepNavy, RoundedCornerShape(SaqoulaRadius.M))
                .border(1.dp, Gold.copy(alpha = 0.4f), RoundedCornerShape(SaqoulaRadius.M))
                .padding(14.dp)
                .clickable { }
                .focusProperties { canFocus = false },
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
                state = resultState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .clipToBounds(),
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
            .size(40.dp)
            .background(
                brush = if (focused) {
                    Brush.verticalGradient(listOf(GoldSoft, Gold))
                } else {
                    Brush.verticalGradient(listOf(CardNavyHigh.copy(alpha = 0.92f), CardNavy.copy(alpha = 0.92f)))
                },
                shape = shape,
            )
            .border(if (focused) 2.dp else 1.dp, if (focused) SoftWhite else Line.copy(alpha = 0.9f), shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onRefresh() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "⟳",
            color = if (focused) HomeGlass.inkDark else if (refreshing) Gold else SoftWhite,
            fontSize = 17.sp,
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
            .size(40.dp)
            .background(
                brush = if (focused) {
                    Brush.verticalGradient(listOf(GoldSoft, Gold))
                } else {
                    Brush.verticalGradient(listOf(CardNavyHigh.copy(alpha = 0.92f), CardNavy.copy(alpha = 0.92f)))
                },
                shape = shape,
            )
            .border(if (focused) 2.dp else 1.dp, if (focused) SoftWhite else Line.copy(alpha = 0.9f), shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onMenu() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "≡",
            color = if (focused) HomeGlass.inkDark else SoftWhite,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * الدرج: عرض 240dp، صف 32dp، خط 13sp (0.38.0).
 * 0.90.44: الدرج كله جوه حدود الشاشة بهوامش أمان، والقايمة مسجّلة لسكرول الريموت
 * (آخر عنصر «عن التطبيق» بيبان وياخد فوكس)، ومفيش محتوى بيخرج برة.
 */
/**
 * 0.90.51: D-pad keys inside the side menu never leave it - down on the last row and
 * up on the first are swallowed, and left/right stay on the row, so the dimmed home
 * behind never takes the focus. Back still closes the menu.
 */
private fun sideMenuKey(event: KeyEvent, index: Int, lastIndex: Int): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    return when (event.key) {
        Key.DirectionDown -> index >= lastIndex
        Key.DirectionUp -> index <= 0
        Key.DirectionLeft, Key.DirectionRight -> true
        else -> false
    }
}

/** 0.91.0: أيقونة كل مدخل في الدرج — بنفس ترتيب menuItems بالظبط. */
private val menuIcons = listOf(
    "🏠", "⭐", "⚽", "📺", "📰", "📖", "🎙", "🕌", "📻", "🎬", "🎞", "🧩", "⚙", "ℹ",
)

/**
 * 0.91.0 — الدرج الديناميكي:
 * - لوحة زجاجية عايمة من ناحية الـEnd بعرض 304dp وارتفاعها كامل مساحة الأمان
 *   (overscan 54dp)، وحركة دخول/خروج 220ms بـgraphicsLayer (مفيش blur).
 * - كل مدخل: أيقونة في مربع + الاسم + شريط ذهبي للصفحة النشطة (الرئيسية).
 * - الفوكس: خلفية ذهبية متدرجة كاملة + إطار أبيض 2dp + شريط غامق — واضح من بعيد.
 * - الفوكس محبوس جوّه الدرج (TvModal + الخلفية canFocus=false + sideMenuKey).
 * - النصوص جوّه LazyColumn عادية (مفيش AutoSizeText جوّه قايمة) عشان 1GB رام.
 */
@Composable
private fun SideMenu(visible: Boolean, onClose: () -> Unit, onOpenRoute: (String) -> Unit) {
    var composed by remember { mutableStateOf(visible) }
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (visible) {
            composed = true
            opened = false
            delay(24)
            opened = true
        } else if (composed) {
            opened = false
            delay(210)
            composed = false
        }
    }
    if (!composed) return

    val reduced = LocalReducedMotion.current
    val progress by animateFloatAsState(
        targetValue = if (opened) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (reduced) 0 else SaqoulaMotion.l,
            easing = SaqoulaEase.standard,
        ),
        label = "sideMenuProgress",
    )
    val direction = LocalLayoutDirection.current
    val slideSign = if (direction == LayoutDirection.Rtl) -1f else 1f
    val panelWidth = 304.dp
    val panelWidthPx = with(LocalDensity.current) { panelWidth.toPx() }

    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    var menuIndex by remember { mutableStateOf(0) }
    DisposableEffect(Unit) {
        TvModal.enter()
        onDispose { TvModal.exit() }
    }
    rememberTvListFocus(listState)
    LaunchedEffect(opened) {
        if (opened) {
            runCatching { listState.scrollToItem(0) }
            delay(70)
            runCatching { focusRequester.requestFocus() }
        }
    }
    val safe = HomeMetrics.SAFE_INSET_DP.dp
    val panelShape = RoundedCornerShape(SaqoulaRadius.L)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.coerceIn(0f, 1f) }
                .background(Color(0xB3000000))
                .clickable { onClose() }
                .focusProperties { canFocus = false },
        )
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(vertical = safe, horizontal = safe)
                .width(panelWidth)
                .fillMaxHeight()
                .graphicsLayer {
                    translationX = slideSign * (1f - progress) * panelWidthPx
                    alpha = 0.35f + 0.65f * progress
                }
                .clip(panelShape)
                .background(
                    brush = Brush.verticalGradient(listOf(Color(0xFF16294A), DeepNavy)),
                    shape = panelShape,
                )
                .border(1.dp, Gold.copy(alpha = 0.35f), panelShape)
                .onPreviewKeyEvent { event ->
                    sideMenuKey(event, menuIndex, menuItems.lastIndex)
                },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.logo_mark),
                    contentDescription = null,
                    modifier = Modifier.size(34.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Espi TV",
                        color = Gold,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = "القائمة الرئيسية",
                        color = Muted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .height(1.dp)
                    .background(
                        brush = Brush.horizontalGradient(
                            listOf(Color.Transparent, Gold.copy(alpha = 0.65f), Color.Transparent)
                        )
                    ),
            )
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(items = menuItems) { index, item ->
                    MenuRow(
                        item = item,
                        icon = menuIcons.getOrElse(index) { "•" },
                        active = index == 0,
                        index = index,
                        onFocused = { menuIndex = it },
                        modifier = if (index == 0) {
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

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MenuRow(
    item: MenuItem,
    icon: String = "•",
    active: Boolean = false,
    modifier: Modifier = Modifier,
    index: Int = -1,
    onFocused: (Int) -> Unit = {},
    onOpen: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val bringIntoView = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(14.dp)
    val bgBrush = if (focused) {
        Brush.horizontalGradient(listOf(GoldSoft, Gold.copy(alpha = 0.96f)))
    } else {
        Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
    }
    val labelColor = when {
        focused -> HomeGlass.inkDark
        active -> Gold
        else -> SoftWhite
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .bringIntoViewRequester(bringIntoView)
            .clip(shape)
            .background(brush = bgBrush, shape = shape)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = when {
                    focused -> SoftWhite
                    active -> Gold.copy(alpha = 0.55f)
                    else -> Color.Transparent
                },
                shape = shape,
            )
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) {
                    if (index >= 0) onFocused(index)
                    scope.launch { runCatching { bringIntoView.bringIntoView() } }
                }
            }
            .clickable { onOpen() }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(24.dp)
                .background(
                    color = when {
                        focused -> HomeGlass.inkDark
                        active -> Gold
                        else -> Color.Transparent
                    },
                    shape = RoundedCornerShape(2.dp),
                ),
        )
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(32.dp)
                .background(
                    color = if (focused) Color(0x33000000) else CardNavyHigh.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(10.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = icon,
                fontSize = 16.sp,
                maxLines = 1,
                softWrap = false,
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = item.title,
            color = labelColor,
            fontSize = 15.sp,
            fontWeight = if (focused || active) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.weight(1f),
        )
        if (active && !focused) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(Gold, RoundedCornerShape(4.dp)),
            )
            Spacer(Modifier.width(6.dp))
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
            .glassPanel(shape = shape, showAccent = true),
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
private fun PrayerCard(
    prayer: PrayerTimes,
    verse: Verse?,
    onOpenSettings: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val now = rememberMinuteClock()
    val progress = prayerProgress(prayer.times, now.toLocalTime())
    val nextName = progress?.nextName
    var headerFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Column(
        modifier = modifier
            .fillMaxHeight()
            .glassPanel(shape = shape, showAccent = true)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (headerFocused) Gold.copy(alpha = 0.18f) else Color.Transparent,
                    RoundedCornerShape(SaqoulaRadius.S),
                )
                .border(
                    if (headerFocused) 2.dp else 0.dp,
                    if (headerFocused) Gold else Color.Transparent,
                    RoundedCornerShape(SaqoulaRadius.S),
                )
                .onFocusChanged { headerFocused = it.isFocused }
                .clickable { onOpenSettings(null) }
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(16.dp)
                    .background(Gold, RoundedCornerShape(2.dp)),
            )
            Spacer(Modifier.width(6.dp))
            OneLineText(
                text = "مواقيت الصلاة • ${prayer.city}",
                color = Gold,
                fontWeight = FontWeight.Bold,
                size = 16.sp,
                modifier = Modifier.weight(1f),
            )
            if (progress != null) {
                Box(
                    modifier = Modifier
                        .background(Gold.copy(alpha = 0.14f), RoundedCornerShape(SaqoulaRadius.Pill))
                        .border(1.dp, Gold.copy(alpha = 0.45f), RoundedCornerShape(SaqoulaRadius.Pill))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                ) {
                    OneLineText(
                        text = "${progress.nextName} بعد ${ltrNumbersIn(minutesLeftText(progress.minutesLeft))}",
                        color = SoftWhite,
                        fontWeight = FontWeight.SemiBold,
                        size = 14.sp,
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(HomeMetrics.PRAYER_TIMES_DP.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            prayer.times.forEach { (name, time) ->
                PrayerTimeCell(
                    name = name,
                    time = time,
                    isNext = name == nextName,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenSettings(name) },
                )
            }
        }

        if (verse != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Gold.copy(alpha = 0.08f), RoundedCornerShape(SaqoulaRadius.S))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                OneLineText(
                    text = "\uFD3F " + verse.text + " \uFD3E",
                    color = GoldSoft,
                    fontWeight = FontWeight.SemiBold,
                    size = 15.sp,
                )
                if (verse.surah.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    OneLineText(text = "سورة " + verse.surah, color = Muted, size = 12.sp)
                }
            }
        }
    }
}

/** صلاة واحدة في كارت المواقيت: فوكس واضح بالريموت والضغط يفتح إعدادات الصلاة دي. */
@Composable
private fun PrayerTimeCell(
    name: String,
    time: LocalTime,
    isNext: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxHeight()
            .background(
                color = when {
                    focused -> Gold.copy(alpha = 0.28f)
                    isNext -> Gold.copy(alpha = 0.18f)
                    else -> CardNavyHigh.copy(alpha = 0.45f)
                },
                shape = shape,
            )
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = when {
                    focused -> Gold
                    isNext -> Gold.copy(alpha = 0.85f)
                    else -> Line.copy(alpha = 0.45f)
                },
                shape = shape,
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() },
    ) {
        OneLineText(
            text = name,
            color = if (focused || isNext) Gold else Muted,
            fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal,
            size = 15.sp,
        )
        OneLineText(
            text = ltr(prayerTimeFormat.format(time)),
            color = if (focused || isNext) Gold else SoftWhite,
            fontWeight = FontWeight.SemiBold,
            size = 24.sp,
        )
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
            .glassPanel(shape = shape, focused = focused)
            .focusLift(focused, cornerRadius = SaqoulaRadius.M)
            .pressBounce()
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = ltr("${weather.now.tempC}°"),
                    color = Gold,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
                Spacer(Modifier.width(14.dp))
                Column {
                    OneLineText(
                        text = weather.now.condition,
                        color = SoftWhite,
                        fontWeight = FontWeight.SemiBold,
                        size = 18.sp,
                    )
                    val feels = weather.now.feelsLikeC
                    if (feels != null) {
                        OneLineText(
                            text = ltrNumbersIn("بيحس زي $feels°"),
                            color = Muted,
                            size = 14.sp,
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .background(Gold.copy(alpha = 0.12f), RoundedCornerShape(SaqoulaRadius.Pill))
                    .border(1.dp, Gold.copy(alpha = 0.35f), RoundedCornerShape(SaqoulaRadius.Pill))
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            ) {
                OneLineText(
                    text = ltrNumbersIn(weather.city),
                    color = GoldSoft,
                    fontWeight = FontWeight.SemiBold,
                    size = 14.sp,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            weather.forecast.take(5).forEach { day ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .background(CardNavyHigh.copy(alpha = 0.55f), RoundedCornerShape(SaqoulaRadius.S))
                        .border(1.dp, Line.copy(alpha = 0.55f), RoundedCornerShape(SaqoulaRadius.S))
                        .padding(vertical = 4.dp),
                ) {
                    OneLineText(text = ltrNumbersIn(day.day), color = Muted, size = 14.sp)
                    OneLineText(text = ltr("${day.high}°"), color = SoftWhite, fontWeight = FontWeight.SemiBold, size = 19.sp)
                }
            }
        }
    }
}

/** 0.79.0: صف تطبيقات الرئيسية — الكود كله في HomeAppsRow.kt (تطبيقات الجهاز بس). */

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

    val tickerShape = RoundedCornerShape(14.dp)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .focusLift(focused, cornerRadius = 14.dp)
            .pressBounce()
            .background(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFFF8D45E), NewsYellow, Color(0xFFE5AE2B))
                ),
                shape = tickerShape,
            )
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) SoftWhite else Color(0x66FFFFFF),
                shape = tickerShape,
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
                    fontSize = 16.sp,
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
            color = if (empty) NewsInkSoft else NewsInk,
            fontSize = 16.sp,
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
        baseStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Normal)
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
                        color = NewsInk,
                        fontSize = 16.sp,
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
    val hasScore = !data.score.isNullOrBlank()
    Column(
        modifier = modifier
            .clipToBounds()
            .glassPanel(shape = shape, focused = focused)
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
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // 1) 0.90.9: التاريخ الأصفر في النص من فوق (دايمًا)، وبعده العدّاد
        //    أو التايمر الأحمر؛ وتحته اسم البطولة والحالة.
        Column(modifier = Modifier.fillMaxWidth()) {
            CardTopCenterLine(
                date = data.topDate,
                countdown = data.topCountdown,
                liveTimer = data.topLiveTimer,
                dateSize = 16.sp,
                extraSize = 17.sp,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HomeLayout.CARD_COMP_DP.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                AutoFitOneLineText(
                    text = data.competition.orEmpty(),
                    color = Muted.copy(alpha = 0.9f),
                    baseSize = HomeLayout.CARD_COMP_DP.sp,
                    minSize = 10.sp,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.weight(1f).padding(horizontal = 2.dp),
                )
            }
            Spacer(Modifier.height(HomeLayout.CARD_COMP_TO_STATUS_DP.dp))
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
                    size = HomeLayout.CARD_STATUS_SP.sp,
                )
            }
        }

        // 2) الشعارين 96dp والأسماء 26sp والنتيجة/الوقت 26sp — الباند المتوسط
        //    بياخد الوزن عشان مايسيبش فراغ متكدّس في النص.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HomeLayout.CARD_LOGO_DP.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    TeamCrest(
                        url = data.homeLogo,
                        size = HomeLayout.CARD_LOGO_DP.dp,
                        letter = data.homeName.take(1),
                    )
                }
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    TeamCrest(
                        url = data.awayLogo,
                        size = HomeLayout.CARD_LOGO_DP.dp,
                        letter = data.awayName.take(1),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HomeLayout.CARD_NAMES_ROW_DP.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AutoFitOneLineText(
                    text = data.homeName,
                    color = SoftWhite,
                    baseSize = HomeLayout.CARD_NAME_SP.sp,
                    minSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                )
                AutoFitOneLineText(
                    text = data.awayName,
                    color = SoftWhite,
                    baseSize = HomeLayout.CARD_NAME_SP.sp,
                    minSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                )
            }

            HomeScoreLine(score = data.score, timeFallback = null)
        }

        // 3) أهداف + سطر تفاصيل أخير واحد: القناة · المعلق · الحكم · الملعب (15sp).
        val detailParts = listOfNotNull(
            data.channel?.takeIf { it.isNotBlank() }?.let { "📺 " + it },
            data.commentator?.takeIf { it.isNotBlank() }?.let { "🎙 " + it },
            data.referee?.takeIf { it.isNotBlank() }?.let { "⚖ " + it },
            data.stadium?.takeIf { it.isNotBlank() }?.let { "🏟 " + it },
        )
        val hasInfo = data.homeGoals.isNotEmpty()
            || data.awayGoals.isNotEmpty()
            || detailParts.isNotEmpty()
        if (hasInfo) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(HomeLayout.CARD_GOALS_GAP_DP.dp),
            ) {
                if (data.homeGoals.isNotEmpty()) HomeGoalRow(goals = data.homeGoals, onStart = true)
                if (data.awayGoals.isNotEmpty()) HomeGoalRow(goals = data.awayGoals, onStart = false)
                if (detailParts.isNotEmpty()) MatchDetailLine(parts = detailParts)
            }
        }

        // 4) شريط رفيع في الآخر «اضغط للتفاصيل».
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(HomeLayout.CARD_DETAILS_BAR_DP.dp)
                .background(
                    brush = Brush.horizontalGradient(
                        listOf(
                            Gold.copy(alpha = 0.10f),
                            Gold.copy(alpha = 0.26f),
                            Gold.copy(alpha = 0.10f),
                        )
                    ),
                    shape = RoundedCornerShape(SaqoulaRadius.S),
                )
                .border(1.dp, Gold.copy(alpha = 0.35f), RoundedCornerShape(SaqoulaRadius.S)),
            contentAlignment = Alignment.Center,
        ) {
            OneLineText(
                text = "اضغط للتفاصيل",
                color = Gold.copy(alpha = 0.9f),
                fontWeight = FontWeight.SemiBold,
                size = 12.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** سطر تفاصيل جوه كارت المباراة (15sp) — النص كله في سطر واحد وخط بيصغر لوحده. */
@Composable
private fun MatchDetailLine(parts: List<String>, color: Color = Muted) {
    AutoFitOneLineText(
        text = ltrNumbersIn(parts.joinToString("  ·  ")),
        color = color,
        baseSize = HomeLayout.CARD_DETAIL_SP.sp,
        minSize = 9.sp,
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

/** «2 - 1» أو الوقت/العدّاد بخط 26sp؛ ولو مش موجودين بشرطة خفيفة في النص. */
@Composable
private fun HomeScoreLine(score: String?, timeFallback: String?) {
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
        if (home != null && away != null) {
            HomeScoreDigit(refLtr(home))
            Text(
                text = "-",
                color = Muted,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 10.dp),
            )
            HomeScoreDigit(refLtr(away))
        } else {
            val fallback = timeFallback?.trim().orEmpty()
            if (fallback.isNotEmpty()) {
                Text(
                    text = ltrNumbersIn(fallback),
                    color = SoftWhite,
                    fontSize = HomeLayout.CARD_SCORE_SP.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            } else {
                Text(
                    text = "VS",
                    color = Muted.copy(alpha = 0.55f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    softWrap = false,
                )
            }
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
                text = " " + ltr("+$extra") + " ",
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
        refLtr(chip.name) + " " + ltr("(" + chip.minute + ")")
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
