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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SoftWhite
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

private val arabicLocale = Locale("ar", "EG")

// 0.21.0: الفورماتير بتتعمل مرة واحدة مع تحميل الكلاس، مش عند كل إعادة رسم.
private val clockFormat = DateTimeFormatter.ofPattern("HH:mm", arabicLocale)
private val prayerTimeFormat = DateTimeFormatter.ofPattern("h:mm", arabicLocale)
private val dateFormat = DateTimeFormatter.ofPattern("EEEE d MMMM", arabicLocale)
private val hijriFormat = DateTimeFormatter.ofPattern("d MMMM yyyy", arabicLocale)
private val time12Format = DateTimeFormatter.ofPattern("h:mm a", arabicLocale)
private const val REFRESH_INTERVAL_MS = 5 * 60 * 1000L

// ---------------------------------------------------------------------------
// 0.34.0: أرقام الشاشة الحقيقية للتلفزيون (مش 720dp اللي كنا بنحسب عليها):
//   1080×1920 بيكسل / density 1.17 → 923dp ارتفاع × 1641dp عرض.
//   overscan (الحافة المقطوعة) 54dp من كل ناحية → المساحة الآمنة 815dp ارتفاع.
//   TvSafe هي اللي شايلة الأرقام دي، وهنا بنستهلكها بس.
//
// توزيع ارتفاع الرئيسية (815dp):
//   هوامش آمنة 108 (54 فوق + 54 تحت — الفرق بين 923 و 815)
//   + هيدر 60 (اسم 24sp = 34dp + تاريخ 16sp = 22dp، والزراير 44dp)
//   + شريط الصلاة 52 (سطر 18sp = 25 + فاصل 6 + شريط 4 + بادينج 16)
//   + كروت المباريات 330 (ثابت — مش weight)
//   + صف (الصلاة + الطقس) 199 (الباقي)
//   + صف التطبيقات 72 (0.35.0: كان 96)
//   + شريط الأخبار 36 (كان 40)
//   + المسافات 40 (8 + 8 + 8 + 8 + 8)
//   = 815dp بالظبط، يعني مفيش حاجة تحت الحافة.
//
// مع الخط الكبير (largeFont) الكروت بقت 360 واللي بيتقلص هو صف الصلاة والطقس (169).
// ---------------------------------------------------------------------------
private const val HOME_HEADER_DP = 60
private const val HOME_PRAYER_STRIP_DP = 52
private const val HOME_NEWS_DP = 36
private const val HOME_GAPS_DP = 40
private const val HOME_CARD_ROW_DP = 330
private const val HOME_CARD_ROW_LARGE_DP = 360
private const val HOME_APPS_ROW_DP = 72
private const val HOME_MIN_PRAYER_ROW_DP = 140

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
 * الرئيسية — 1641×923dp (density 1.17)، المساحة الآمنة 1533×815dp بعد overscan 54dp.
 *
 * من فوق لتحت: هيدر، شريط حالة الصلاة، صف كروت المباريات (ارتفاع ثابت)، مواقيت الصلاة
 * والطقس، صف التطبيقات، وشريط الأخبار العاجلة تحت خالص.
 *
 * 0.34.0: صف الكروت بقى بارتفاع ثابت محسوب (HOME_CARD_ROW_DP) مش weight(1f) — صف
 * الوزن كان بقى صفر لما البلوكات الثابتة كبرت، فالكروت اختفت من الشاشة. ولما مفيش
 * بيانات خالص بنعرض 3 كروت بحالة تحميل بنفس الارتفاع (مش صفر).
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
    LaunchedEffect(matches) {
        if (scorerPhotos.isNotEmpty()) return@LaunchedEffect
        val photos = mutableMapOf<String, String>()
        val clubIds = matches.map { it.clubId }.filter { it.isNotBlank() }.distinct()
        for (clubId in clubIds) {
            val table = RemoteData.scorers(clubId) ?: continue
            table.rows.forEach { row ->
                val url = row.image
                if (url != null) photos[scorerKey(row.name)] = url
            }
        }
        if (photos.isNotEmpty()) scorerPhotos = photos
    }

    // 0.34.0: الارتفاعات محسوبة من أرقام الشاشة الحقيقية (TvSafe).
    val largeFont = SaqoulaSettings.state.largeFont
    val cardRowDp = if (largeFont) HOME_CARD_ROW_LARGE_DP else HOME_CARD_ROW_DP
    val availableDp = TvSafe.TV_SAFE_HEIGHT_DP - TvSafe.SCREEN_PADDING_DP
    val fixedDp = HOME_HEADER_DP + HOME_PRAYER_STRIP_DP + HOME_NEWS_DP + HOME_GAPS_DP + cardRowDp
    val prayerRowDp = (availableDp - fixedDp - HOME_APPS_ROW_DP).coerceAtLeast(HOME_MIN_PRAYER_ROW_DP)

    GradientBackdrop {
        Box(modifier = Modifier.fillMaxSize()) {
            BackdropWatermark()

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal = TvSafe.SAFE_INSET_DP.dp,
                        vertical = TvSafe.SAFE_INSET_DP.dp,
                    ),
            ) {
                HeaderBar(
                    name = SaqoulaSettings.state.userName,
                    refreshing = RefreshBus.working,
                    onRefresh = refresh,
                    onMenu = { menuOpen = true },
                )

                Spacer(Modifier.height(8.dp))

                PrayerStrip(prayer = prayer, index = 0)

                Spacer(Modifier.height(8.dp))

                // 0.34.0: ارتفاع ثابت محسوب — مش weight. ولو مفيش بيانات: 3 كروت تحميل.
                Row(
                    modifier = Modifier.fillMaxWidth().height(cardRowDp.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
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

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth().height(prayerRowDp.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PrayerCard(
                        prayer = prayer,
                        modifier = Modifier.weight(1.4f),
                    )
                    WeatherCard(
                        weather = weather,
                        onClick = onOpenWeather,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.height(8.dp))

                Box(modifier = Modifier.fillMaxWidth().height(HOME_APPS_ROW_DP.dp)) {
                    AppsRow(apps = apps, context = context)
                }

                Spacer(Modifier.height(8.dp))

                NewsTicker(news, onClick = onOpenNews)

                val notice = cacheAge
                if (notice != null) {
                    Spacer(Modifier.height(4.dp))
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

/** الهيدر: الاسم 24sp والتاريـخ 16sp والساعة 32sp (0.34.0: كانوا 40/16/40). */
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
        "$gregorian  •  $hijri هـ"
    }

    Row(
        modifier = Modifier.fillMaxWidth().height(HOME_HEADER_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                color = Gold,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = dateLine,
                color = Muted,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = clockFormat.format(now),
                color = SoftWhite,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
            )
            RefreshButton(refreshing = refreshing, onRefresh = onRefresh)
            MenuButton(onMenu)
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
            .size(32.dp)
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
            .size(32.dp)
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
                .width(280.dp)
                .fillMaxHeight()
                .background(DeepNavy)
                .border(1.dp, Line)
                .padding(TvSafe.SAFE_INSET_DP.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "الأقسام",
                color = Gold,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
            .height(40.dp)
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .background(if (focused) Gold.copy(alpha = 0.18f) else Color.Transparent, shape)
            .border(1.dp, if (focused) Gold else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen() }
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = item.title,
            color = if (item.ready) SoftWhite else Muted.copy(alpha = 0.7f),
            fontSize = 16.sp,
        )
        if (!item.ready) {
            Text(
                text = "قريباً",
                color = Muted.copy(alpha = 0.7f),
                fontSize = 16.sp,
            )
        }
    }
}

/**
 * شريط حالة الصلاة: «العشاء بعد 23 دقيقة» + شريط تقدم 4dp بين الصلاة اللي فاتت
 * واللي جاية. ارتفاعه الثابت في حساب الرئيسية = HOME_PRAYER_STRIP_DP (52dp).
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
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (progress == null) {
                    "مواقيت الصلاة لسه مش متاحة"
                } else {
                    "${progress.nextName} بعد ${minutesLeftText(progress.minutesLeft)}"
                },
                color = SoftWhite,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = prayer.city,
                color = Muted,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
 * كارت المباراة — نسخة 0.34.0 على المرجع اللي بعته صاحب المشروع:
 *
 * 1. فوق في النص: اسم البطولة بلون فاتح خفيف (16sp).
 * 2. شعارين 32dp على الطرفين، وتحتهما اسم الفريق بالعربي (16sp) عبر matchTeamName.
 * 3. النتيجة الكبيرة في النص (22sp) وتحتها حالة «النهائية» / «الدقيقة X» (16sp).
 * 4. سطر أهداف لكل فريق: صورة اللاعب 20dp (أو كورة) + الاسم + الدقيقة بين قوسين «(63)».
 * 5. تحت: القناة على اليمين والمعلق تحتها، والاستاد والحكم على الشمال.
 *
 * المحتوى ~199dp والكارت 330dp ثابت، والتوزيع SpaceBetween فالكارت بيمتلى من فوق
 * لتحت من غير أي فراغ ميت ومن غير أي قص.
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
            .padding(10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // 1) اسم البطولة في النص بلون فاتح خفيف.
        Text(
            text = match.competition ?: match.clubName,
            color = GoldSoft.copy(alpha = 0.85f),
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

        // 2 + 3) الشعارين والنتيجة والحالة.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            TeamBadge(name = homeName, logo = homeLogo, modifier = Modifier.weight(1f))
            Column(
                modifier = Modifier.width(110.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = cardStatusText(match),
                    color = matchStatusColor(match),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = scoreText(match),
                    color = Gold,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
            TeamBadge(name = awayName, logo = awayLogo, modifier = Modifier.weight(1f))
        }

        // 4) سطر أهداف لكل فريق.
        if (noGoals) {
            Text(
                text = "مفيش أهداف",
                color = Muted,
                fontSize = 16.sp,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        } else {
            TeamGoalsLine(goals = homeGoals, names = match.scorersHome, photos = photos)
            TeamGoalsLine(goals = awayGoals, names = match.scorersAway, photos = photos)
        }

        // 5) القناة والمعلق على اليمين، والاستاد والحكم على الشمال.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "القناة: ${channel?.name ?: "لم يُعلن"}",
                    color = Muted,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "المعلق: ${channel?.commentator ?: "لم يُعلن"}",
                    color = Muted.copy(alpha = 0.8f),
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.Start,
            ) {
                Text(
                    text = "🏟 ${match.venue ?: "لم يُعلن"}",
                    color = Muted,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "⚖ ${match.referee ?: "لم يُعلن"}",
                    color = Muted.copy(alpha = 0.8f),
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** كارت تحميل بنفس الارتفاع الثابت — بيظهر 3 مرات لو المباريات لسه مجاتش. */
@Composable
private fun MatchCardPlaceholder(index: Int, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(SaqoulaRadius.Card)
    Column(
        modifier = modifier
            .entranceStagger(index)
            .background(CardNavy.copy(alpha = 0.55f), shape)
            .border(1.dp, Line, shape)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        PulseDot(dotSize = 10.dp)
        Spacer(Modifier.height(8.dp))
        Text(
            text = "بيتم التحميل…",
            color = Muted,
            fontSize = 16.sp,
            maxLines = 1,
        )
    }
}

/** شعار الفريق 32dp (كان 40) واسمه بالعربي تحته 16sp (كان 18). */
@Composable
private fun TeamBadge(name: String, logo: String?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        RemoteImage(url = logo, size = 32.dp, letter = name)
        Text(
            text = name,
            color = SoftWhite,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * سطر أهداف فريق واحد: صورة اللاعب 20dp (أو كورة) + الاسم + الدقيقة بين قوسين.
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (goals.isNotEmpty()) {
            goals.forEach { goal ->
                RemoteImage(
                    url = goal.image ?: photos[scorerKey(goal.player)],
                    size = 20.dp,
                    letter = goal.player,
                )
                Text(
                    text = if (goal.minute == null) goal.player else "${goal.player} (${goal.minute})",
                    color = SoftWhite,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        } else {
            Text(text = "⚽", color = Gold, fontSize = 16.sp)
            Text(
                text = names.joinToString(" • "),
                color = SoftWhite,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** شارة «مباشر»: خلفية حمراء خفيفة + نقطة نبض. */
@Composable
private fun LiveBadge() {
    Row(
        modifier = Modifier
            .background(Live.copy(alpha = 0.18f), RoundedCornerShape(SaqoulaRadius.Pill))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PulseDot(dotSize = 8.dp)
        Text(
            text = "مباشر",
            color = Live,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** كارت مواقيت الصلاة — «الصلاة اللي جاية» بتتحسب من ساعة داخلية. */
@Composable
private fun PrayerCard(prayer: PrayerTimes, modifier: Modifier = Modifier) {
    val now = rememberMinuteClock()
    val nextName = prayerProgress(prayer.times, now.toLocalTime())?.nextName
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "مواقيت الصلاة • ${prayer.city}",
            color = Gold,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            prayer.times.forEach { (name, time) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = name,
                        color = if (name == nextName) Gold else Muted,
                        fontSize = 16.sp,
                        fontWeight = if (name == nextName) FontWeight.Bold else FontWeight.Normal,
                    )
                    Text(
                        text = prayerTimeFormat.format(time),
                        color = if (name == nextName) Gold else SoftWhite,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

/** كارت الطقس في الرئيسية — عليه فوكس وضغطة بتفتح شاشة تفاصيل الطقس. */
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
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${weather.now.tempC}°",
                color = Gold,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.width(8.dp))
            Column {
                Text(text = weather.now.condition, color = SoftWhite, fontSize = 16.sp)
                Text(
                    text = weather.now.feelsLikeC?.let { "بيحس زي $it°" } ?: weather.city,
                    color = Muted,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            weather.forecast.take(5).forEach { day ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = day.day, color = Muted, fontSize = 16.sp)
                    Text(text = "${day.high}°", color = SoftWhite, fontSize = 16.sp)
                }
            }
        }
    }
}

/** صف التطبيقات (0.35.0): مربع 64dp، أيقونة 24dp، اسم 16sp سطر واحد (كان 88/32/سطرين). */
@Composable
private fun AppsRow(apps: List<DeviceApp>, context: Context) {
    if (apps.isEmpty()) return
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(items = apps, key = { app -> app.packageName }) { app ->
            var focused by remember { mutableStateOf(false) }
            val shape = RoundedCornerShape(SaqoulaRadius.S)
            Column(
                modifier = Modifier
                    .focusLift(focused, cornerRadius = SaqoulaRadius.S)
                    .pressBounce()
                    .width(64.dp)
                    .fillMaxHeight()
                    .background(CardNavy, shape)
                    .border(1.dp, if (focused) Gold else Line, shape)
                    .onFocusChanged { focused = it.isFocused }
                    .clickable { AppsRepository.launch(context, app.packageName) }
                    .padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val icon = app.icon
                if (icon != null) {
                    Image(
                        bitmap = icon,
                        contentDescription = app.label,
                        modifier = Modifier.size(24.dp),
                    )
                } else {
                    Box(modifier = Modifier.size(24.dp).background(Gold.copy(alpha = 0.2f), CircleShape))
                }
                Text(
                    text = app.label,
                    color = SoftWhite,
                    fontSize = 16.sp,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** شريط الأخبار العاجلة — الإزاحة بتتقري جوه offset { } فمفيش recomposition كل فريم. */
@Composable
private fun NewsTicker(news: List<String>, onClick: () -> Unit) {
    if (news.isEmpty()) return
    var focused by remember { mutableStateOf(false) }
    val line = news.joinToString("     •     ")

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(HOME_NEWS_DP.dp)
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
            .padding(horizontal = 10.dp),
    ) {
        val density = LocalDensity.current
        val containerWidth = constraints.maxWidth.toFloat()
        val textWidth = with(density) { (line.length * 8).dp.toPx() }
        val duration = ((textWidth + containerWidth) / 40f).toInt().coerceIn(15000, 90000)

        val transition = rememberInfiniteTransition(label = "news")
        val shift by transition.animateFloat(
            initialValue = containerWidth * 0.95f,
            targetValue = -textWidth,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = duration, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "newsShift",
        )

        Row(
            modifier = Modifier.fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "عاجل",
                color = Live,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier.weight(1f).fillMaxHeight().clipToBounds(),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = line,
                    color = SoftWhite,
                    fontSize = 16.sp,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.offset { IntOffset(shift.roundToInt(), 0) },
                )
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
        Text(
            text = text,
            color = Muted,
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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
    "live" -> if (match.minute != null) "الدقيقة ${match.minute}" else "مباشر"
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
