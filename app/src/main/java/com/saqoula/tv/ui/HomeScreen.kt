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
import com.saqoula.tv.data.TeamForm
import com.saqoula.tv.data.Weather
import com.saqoula.tv.data.WeatherRepository
import com.saqoula.tv.image.RemoteImage
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.DeepNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.NavyDeepLine
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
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
// قبل كده كان فيه 3 استدعاءات DateTimeFormatter.ofPattern جوه الرسم (التاريخ والساعة
// وشريط «آخر تحديث»)، يعني تخصيص جديد كل ما الساعة تدق كل دقيقة.
private val clockFormat = DateTimeFormatter.ofPattern("HH:mm", arabicLocale)
private val prayerTimeFormat = DateTimeFormatter.ofPattern("h:mm", arabicLocale)
private val dateFormat = DateTimeFormatter.ofPattern("EEEE d MMMM", arabicLocale)
private val hijriFormat = DateTimeFormatter.ofPattern("d MMMM yyyy", arabicLocale)
private val time12Format = DateTimeFormatter.ofPattern("h:mm a", arabicLocale)
private const val REFRESH_INTERVAL_MS = 5 * 60 * 1000L

private data class MenuItem(val title: String, val ready: Boolean, val route: String? = null)

// 0.21.0: كل الأقسام جاهزة (ready = true)، ومفيش «قريبًا» في القائمة الجانبية.
// 0.23.0: «عن التطبيق» اتضافت آخر القايمة.
// 0.26.0: «الهدافين» اتضافت جنب «الترتيب».
// 0.33.0: «المنصات» اتضافت جنب «IPTV».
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

/**
 * ساعة الدقيقة الواحدة — قابلة للحياة جوه أي كومبوزابل، وبتعيد رسم اللي بيقرأها بس.
 *
 * 0.21.0: ده أهم تغيير في الأداء. قبل كده كان فيه state واحد `now` في مستوى
 * HomeScreen، فنفسه كل دقيقة كانت بتعيد رسم الشجرة كلها (الهيدر + كروت المباريات
 * التلاتة + كارت الطقس + صف التطبيقات + الشريط + كارت الصلاة ≈ 170 عنصر).
 */
@Composable
private fun rememberMinuteClock(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            // بنستنى لبداية الدقيقة الجاية مش نعد كل ثانية، ونحط حد أدنى 250ms
            // عشان لو الإشارة وصلت في آخر الدقيقة مايبقاش فيه لفّ سريع.
            val wait = 60_000L - (System.currentTimeMillis() % 60_000L)
            delay(if (wait < 250L) 250L else wait)
        }
    }
    return now
}

/**
 * الرئيسية — 1280×720dp، المستوى الأعلى من 0.15.0.
 *
 * من فوق لتحت: هيدر (اسم المستخدم بخط كبير + التاريخ الميلادي والهجري في سطر + ساعة
 * رقمية بتتحدث كل دقيقة على الشمال + أيقونة القائمة)، شريط حالة الصلاة بشريط تقدم ذهبي
 * رفيع 4dp، كروت الفرق (اللي بتاخد weight(1f))، مواقيت الصلاة والطقس، صف التطبيقات،
 * وشريط الأخبار العاجلة تحت خالص (والضغط عليه بيفتح شاشة الأخبار الكاملة).
 *
 * 0.21.0: مفيش `now` في مستوى الشاشة خلاص. الساعة والتاريخ في HeaderBar، والتقدم
 * وحده في PrayerStrip، و«الصلاة اللي جاية» في PrayerCard — كل واحد بساعته.
 *
 * 0.25.0: زرار «تحديث» في الهيدر (بسهم بيلف)، وشريط حالة صغير تحت الأخبار بيقول لو
 * البيانات من الكاش («آخر تحديث قبل X») أو لو مفيش نت خالص.
 *
 * 0.26.0: كارت الطقس بقى قابل للفوكس والضغط وبيفتح شاشة تفاصيل الطقس.
 *
 * 0.28.0: الارتفاع الثابت للرئيسية 414dp (هوامش 24 + هيدر 56 + شريط الصلاة 44 +
 * كروت 120 + تطبيقات 88 + شريط أخبار 44 + مسافات 38) والباقي ≈306dp لكروت الفرق،
 * وهي اللي بتاخد weight(1f) فبتستحمل أي زيادة. درج الأقسام (SideMenu) كان 819dp
 * على شاشة 720dp — يعني «الإعدادات» و«عن التطبيق» كانوا تحت الحافة — وبقى LazyColumn.
 *
 * 0.31.0: كارت المباراة اتبنى من جديد على «التصميم 1 — الرئيسية الملكية» (التفاصيل
 * في [MatchCard])، وثابت الرئيسية ما اتغيرش: الكارت لسه weight(1f) ≈306dp.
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
    var forms by remember { mutableStateOf<Map<String, TeamForm>>(emptyMap()) }
    var scorerPhotos by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val apps = remember { AppsRepository.launchableApps(context) }

    // 0.25.0: بدل «offline أو لا»، بقى فيه نص حالة بيتحسب من الكاش:
    // «مفيش نت — بيعرض آخر بيانات محفوظة» أو «آخر تحديث قبل X».
    var cacheAge by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }

    val city = SaqoulaSettings.state.city

    // 0.25.0: زرار «تحديث» — بينسى النسخ المؤقتة وبيزوّد عدّاد الشاشات كلها تعيد التحميل.
    val refresh: () -> Unit = {
        RemoteData.forgetRecent()
        RefreshBus.request()
    }

    // مهلة أمان: لو الشبكة اتعلقت والسهم فضل بيلف، بيتقفل لوحده بعد 15 ثانية.
    LaunchedEffect(RefreshBus.working) {
        if (RefreshBus.working) {
            delay(15_000L)
            RefreshBus.done()
        }
    }

    // مواقيت الصلاة بتتطلب بإحداثيات المدينة المختارة في الإعدادات (aladhan.com).
    // لو مفيش نت بيفضل آخر مواقيت معروضة (الملف المضمّن أو آخر طلب ناجح).
    LaunchedEffect(city.name, RefreshBus.tick) {
        while (true) {
            val fresh = RemoteData.prayerAt(city)
            if (fresh != null) prayer = fresh
            delay(REFRESH_INTERVAL_MS)
        }
    }

    // 0.25.0: المفتاح فيه RefreshBus.tick — أول ما المستخدم يدوس «تحديث» الدورة بتبدأ
    // من الأول على طول. وأول دورة بتقفل السهم اللي بيلف في الهيدر.
    LaunchedEffect(RefreshBus.tick) {
        var firstPass = true
        while (true) {
            val freshWeather = RemoteData.weather(city)
            val freshNews = RemoteData.news()

            if (freshWeather != null) weather = freshWeather
            if (freshNews != null && freshNews.isNotEmpty()) news = freshNews

            val loadedForms = mutableMapOf<String, TeamForm>()
            val clubIds = latestMatches.map { it.clubId }.filter { it.isNotBlank() }
            for (clubId in clubIds) {
                val form = RemoteData.team(clubId)
                if (form != null) loadedForms[clubId] = form
            }
            if (loadedForms.isNotEmpty()) forms = loadedForms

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
    // 0.31.0: الكارت مابقاش بيعرض الهدافين، بس الصور دي بتكمل صورة الهداف لو
    // goals[].image ناقص في matches.json.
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

    // 0.28.0: البلوكين الثابتين (كروت الصلاة/الطقس وصف التطبيقات) بيكبروا مع الخط
    // الكبير بدل ما يتقص آخر سطر فيهم — المسافة بتتاخد من كروت الفرق اللي weight.
    val blockScale = SaqoulaSettings.state.fontScale

    GradientBackdrop {
        Box(modifier = Modifier.fillMaxSize()) {
            BackdropWatermark()

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
            ) {
                HeaderBar(
                    name = SaqoulaSettings.state.userName,
                    refreshing = RefreshBus.working,
                    onRefresh = refresh,
                    onMenu = { menuOpen = true },
                )

                Spacer(Modifier.height(SaqoulaSpace.S8))

                PrayerStrip(prayer = prayer, index = 0)

                Spacer(Modifier.height(SaqoulaSpace.S8))

                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
                ) {
                    matches.forEachIndexed { index, match ->
                        // key عشان هوية الكارت تفضل زي ما هي لما matches تتجدد كل 5 دقايق:
                        // الفوكس والحالة الداخلية مش بيتصفّروا، واللي بيتغير هو النصوص بس.
                        key(match.clubId.ifBlank { match.home + match.away }) {
                            MatchCard(
                                match = match,
                                form = forms[match.clubId],
                                photos = scorerPhotos,
                                index = index + 1,
                                onClick = { onOpenMatch(match) },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(SaqoulaSpace.S8))

                Row(
                    modifier = Modifier.fillMaxWidth().height((120 * blockScale).dp),
                    horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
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

                Spacer(Modifier.height(SaqoulaSpace.S8))

                Box(modifier = Modifier.fillMaxWidth().height((88 * blockScale).dp)) {
                    AppsRow(apps = apps, context = context)
                }

                Spacer(Modifier.height(6.dp))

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

/** شعار التطبيق watermark في الركن: 6% شفافية، مرسوم من drawable، مفيش شبكة ولا Blur. */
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
 * الهيدر: الاسم من الإعدادات بخط كبير، تحته التاريخ الميلادي والهجري في سطر واحد خفيف،
 * وعلى الشمال ساعة رقمية كبيرة بتتحدث كل دقيقة وأيقونة القائمة.
 *
 * 0.21.0: الساعة والتاريخ ليهم ساعة داخلية هنا، فالنبضة الدقيقة بتعيد رسم الهيدر بس
 * (حوالي 8 عناصر) مش الرئيسية كلها. والتاريخ بيتحسب مرة كل ما اليوم يتغير.
 *
 * 0.25.0: زرار «تحديث» بين الساعة والقائمة.
 */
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
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                color = Gold,
                fontSize = SaqoulaType.headline,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = dateLine,
                color = Muted,
                fontSize = SaqoulaType.caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S16),
        ) {
            Text(
                text = clockFormat.format(now),
                color = SoftWhite,
                fontSize = SaqoulaType.headline,
                fontWeight = FontWeight.Bold,
            )
            RefreshButton(refreshing = refreshing, onRefresh = onRefresh)
            MenuButton(onMenu)
        }
    }
}

/**
 * 0.25.0: زرار «تحديث» في الهيدر: سهم بيلف طول ما الشغل شغال، وضغطة واحدة
 * بتجبر كل البيانات إنها تتنزّل من الشبكة على طول (بعده بيتقفل لوحده).
 */
@Composable
private fun RefreshButton(refreshing: Boolean, onRefresh: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    // السهم بيلف وقت التحديث بس — مفيش أنيميشن شغال على الفاضي على جهاز 1 جيجا.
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
            .size(48.dp)
            .background(if (focused) Gold.copy(alpha = 0.25f) else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onRefresh() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "⟳",
            color = if (refreshing) Gold else SoftWhite,
            fontSize = SaqoulaType.body,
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
            .size(48.dp)
            .background(if (focused) Gold.copy(alpha = 0.25f) else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onMenu() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "≡",
            color = SoftWhite,
            fontSize = SaqoulaType.body,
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
        // 0.28.0: 12 قسم في عمود ثابت كانوا 819dp (24 هوامش + 39 عنوان + 4 + 12×52 صف
        // + 11×8 مسافات) على شاشة 720dp، فآخر قسمين «الإعدادات» و«عن التطبيق» كانوا
        // بيقعوا تحت الحافة ومافيش طريقة توصلهم بالريموت. LazyColumn بتسكرول مع الفوكس.
        LazyColumn(
            modifier = Modifier
                .width(360.dp)
                .fillMaxHeight()
                .background(CardNavy)
                .padding(SaqoulaSpace.S24),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            item(key = "title") {
                Column {
                    Text(
                        text = "الأقسام",
                        color = Gold,
                        fontSize = SaqoulaType.title,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(SaqoulaSpace.S4))
                }
            }
            itemsIndexed(items = menuItems, key = { _, item -> item.title }) { index, item ->
                MenuRow(
                    item = item,
                    index = index,
                    onClose = onClose,
                    onOpenRoute = onOpenRoute,
                    modifier = if (index == 0) Modifier.focusRequester(focusRequester) else Modifier,
                )
            }
        }
    }
}

@Composable
private fun MenuRow(
    item: MenuItem,
    index: Int,
    onClose: () -> Unit,
    onOpenRoute: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)

    val base = modifier
        .entranceStagger(index)
        .focusLift(focused, cornerRadius = SaqoulaRadius.S)
        .pressBounce()
        .fillMaxWidth()
        .background(if (focused) Gold.copy(alpha = 0.18f) else Color.Transparent, shape)
        .border(1.dp, if (focused) Gold else Line, shape)
        .padding(horizontal = SaqoulaSpace.S16, vertical = SaqoulaSpace.S12)

    val interactive = if (item.ready) {
        base.onFocusChanged { focused = it.isFocused }.clickable {
            onClose()
            val route = item.route
            if (route != null) onOpenRoute(route)
        }
    } else {
        base
    }

    Row(
        modifier = interactive,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = item.title,
            color = if (item.ready) SoftWhite else Muted.copy(alpha = 0.7f),
            fontSize = SaqoulaType.body,
        )
        if (!item.ready) {
            Text(
                text = "قريبًا",
                color = Muted.copy(alpha = 0.7f),
                fontSize = SaqoulaType.caption,
            )
        }
    }
}

/**
 * شريط حالة الصلاة: «العشاء بعد 23 دقيقة» + شريط تقدم أفقي رفيع 4dp بيوضح
 * الوقت اللي عدّى بين الصلاة اللي فاتت واللي جاية (ذهبي على مسار كحلي).
 *
 * 0.21.0: التقدم بيتحسب هنا من ساعة داخلية، فالتحديث الدقيق بيعيد رسم الشريط بس.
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
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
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
                fontSize = SaqoulaType.body,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = prayer.city,
                color = Muted,
                fontSize = SaqoulaType.caption,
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
 * كارت المباراة في الرئيسية — «التصميم 1: الرئيسية الملكية» (0.31.0).
 *
 * ستة سطور بالترتيب اللي التصميم طلبه:
 * 1. اسم النادي بخط ذهبي، وعلى الشمال «المركز X • Y نقطة» بخط صغير خفيف.
 * 2. شعارين 56dp جنب بعض، تحت كل شعار اسم فريقه، وبينهم النتيجة (أو «×» ذهبي
 *    كبير لو المباراة لسه ما بدأتش) — الشعار والاسم في النص.
 * 3. شارة «مباشر» بنبض لو المباراة شغالة، أو العدّاد التنازلي لو قادمة.
 * 4. الاستاد والحكم كل واحد بأيقونة صغيرة في صف واحد — وبيظهروا بس لو موجودين.
 * 5. القناة والمعلق في صف واحد.
 * 6. «الأهداف»: كل هدف بصورة اللاعب الدائرية 24dp واسمه ودقيقته (+شعار فريقه 16dp)،
 *    ولو مفيش أهداف: «مفيش أهداف».
 *
 * الارتفاع على شاشة 720dp: هامش 12 + اسم النادي 28 + المسافات 6 + الشعارين والاسم
 * 82 + 6 + الحالة 22 + 6 + الاستاد/الحكم 22 + 6 + القناة/المعلق 22 + 6 + سطر الأهداف
 * 26 + هامش 12 = **256dp**، والكارت بياخد weight(1f) (≈306dp) — يعني ~50dp احتياطي
 * حتى مع الخط الكبير (18.4sp للـcaption). مفيش سطر بيتقص.
 */
@Composable
private fun MatchCard(
    match: ClubMatch,
    form: TeamForm?,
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
            .padding(SaqoulaSpace.S12),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        // سطر 1: اسم النادي (ذهبي) + المركز والنقاط (صغير خفيف على الشمال).
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = match.clubName,
                color = Gold,
                fontSize = SaqoulaType.body,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (form?.position != null) {
                Spacer(Modifier.width(SaqoulaSpace.S8))
                Text(
                    text = "المركز ${form.position} • ${form.points ?: 0} نقطة",
                    color = Muted.copy(alpha = 0.8f),
                    fontSize = SaqoulaType.caption,
                    maxLines = 1,
                )
            }
        }

        // سطر 2: الشعارين 56dp والاسم تحت كل واحد، والنتيجة (أو × ذهبي) بينهم.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TeamBadge(name = homeName, logo = homeLogo, modifier = Modifier.weight(1f))
            Text(
                text = scoreText(match),
                color = Gold,
                fontSize = SaqoulaType.title,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            TeamBadge(name = awayName, logo = awayLogo, modifier = Modifier.weight(1f))
        }

        // سطر 3: «مباشر» بنبض لو شغالة، أو العدّاد التنازلي لو قادمة.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (isLiveMatch(match)) {
                LiveBadge()
                Spacer(Modifier.width(SaqoulaSpace.S8))
                Text(
                    text = liveMinuteText(match),
                    color = SoftWhite,
                    fontSize = SaqoulaType.caption,
                )
            } else {
                Text(
                    text = statusLine(match),
                    color = matchStatusColor(match),
                    fontSize = SaqoulaType.caption,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // سطر 4: الاستاد والحكم — كل واحد بأيقونة، وبيظهر بس لو المصدر قاله.
        val venue = match.venue
        val referee = match.referee
        if (venue != null || referee != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            ) {
                if (venue != null) {
                    VenueLine(
                        icon = "🏟",
                        text = venue,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                if (referee != null) {
                    VenueLine(
                        icon = "⚖",
                        text = referee,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }
        }

        // سطر 5: القناة والمعلق في صف واحد.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            Text(
                text = "القناة: ${channel?.name ?: "لم يُعلن"}",
                color = Muted,
                fontSize = SaqoulaType.caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "المعلق: ${channel?.commentator ?: "لم يُعلن"}",
                color = Muted,
                fontSize = SaqoulaType.caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        // سطر 6: الأهداف بصور اللاعبين، أو «مفيش أهداف».
        GoalsRow(
            goals = match.goals,
            photos = photos,
            homeLogo = homeLogo,
            awayLogo = awayLogo,
        )
    }
}

/** سطر «الاستاد / الحكم»: أيقونة صغيرة + النص، بحد أقصى سطر واحد. */
@Composable
private fun VenueLine(icon: String, text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        Text(text = icon, color = Gold, fontSize = SaqoulaType.caption)
        Text(
            text = text,
            color = Muted,
            fontSize = SaqoulaType.caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** شعار الفريق 56dp واسمه تحته في النص (سطر 2 في الكارت). */
@Composable
private fun TeamBadge(name: String, logo: String?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        RemoteImage(url = logo, size = 56.dp, letter = name)
        Text(
            text = name,
            color = SoftWhite,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * سطر «الأهداف» في الكارت (0.31.0): أول 3 أهداف بس في صف أفقي، والباقي بيتلخّص
 * في «+N» — الزيادة عن كده كانت هتخلي الكارت أطول من المساحة المتاحة.
 * لو الهدف مالوش صورة في matches.json، بنجيب صورة اللاعب من جدول الهدافين بالاسم
 * (نفس مفتاح scorerKey اللي كان مستعمل قبل كده).
 */
@Composable
private fun GoalsRow(
    goals: List<MatchGoal>,
    photos: Map<String, String>,
    homeLogo: String?,
    awayLogo: String?,
) {
    val shown = goals.take(3)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Text(
            text = "الأهداف",
            color = Gold,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.Bold,
        )
        if (shown.isEmpty()) {
            Text(text = "مفيش أهداف", color = Muted, fontSize = SaqoulaType.caption)
        } else {
            LazyRow(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                itemsIndexed(
                    items = shown,
                    key = { goalIndex, goal -> "goal-$goalIndex-${goal.player}" },
                ) { _, goal ->
                    GoalChip(
                        goal = goal,
                        photos = photos,
                        homeLogo = homeLogo,
                        awayLogo = awayLogo,
                    )
                }
                if (goals.size > shown.size) {
                    item(key = "goal-more") {
                        Text(
                            text = "+${goals.size - shown.size}",
                            color = Muted,
                            fontSize = SaqoulaType.caption,
                        )
                    }
                }
            }
        }
    }
}

/** هدف واحد: شعار الفريق 16dp + صورة اللاعب 24dp + الاسم والدقيقة. */
@Composable
private fun GoalChip(
    goal: MatchGoal,
    photos: Map<String, String>,
    homeLogo: String?,
    awayLogo: String?,
) {
    val teamLogo = when (goal.home) {
        true -> homeLogo
        false -> awayLogo
        null -> null
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        if (teamLogo != null) RemoteImage(url = teamLogo, size = 16.dp, letter = "")
        RemoteImage(
            url = goal.image ?: photos[scorerKey(goal.player)],
            size = 24.dp,
            letter = goal.player,
        )
        Text(
            text = if (goal.minute == null) goal.player else "${goal.player} ${goal.minute}'" ,
            color = SoftWhite,
            fontSize = SaqoulaType.caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** شارة «مباشر»: خلفية حمراء خفيفة + نقطة نبض. */
@Composable
private fun LiveBadge() {
    Row(
        modifier = Modifier
            .background(Live.copy(alpha = 0.18f), RoundedCornerShape(SaqoulaRadius.Pill))
            .padding(horizontal = SaqoulaSpace.S8, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        PulseDot(dotSize = 8.dp)
        Text(
            text = "مباشر",
            color = Live,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.Bold,
        )
    }
}

private fun liveMinuteText(match: ClubMatch): String = when {
    match.status == "halftime" -> "بين الشوطين"
    match.minute != null -> "الدقيقة ${match.minute}"
    else -> "شغالة دلوقتي"
}

/**
 * كارت مواقيت الصلاة. 0.21.0: «الصلاة اللي جاية» بتتحسب هنا من ساعة داخلية،
 * عشان تفضل مضبوطة بعد نص الليل من غير ما الشاشة كلها تترسم تاني كل دقيقة.
 */
@Composable
private fun PrayerCard(prayer: PrayerTimes, modifier: Modifier = Modifier) {
    val now = rememberMinuteClock()
    val nextName = prayerProgress(prayer.times, now.toLocalTime())?.nextName
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
            .padding(SaqoulaSpace.S12),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        Text(
            text = "مواقيت الصلاة • ${prayer.city}",
            color = Gold,
            fontSize = SaqoulaType.caption,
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
                        fontSize = SaqoulaType.caption,
                        fontWeight = if (name == nextName) FontWeight.Bold else FontWeight.Normal,
                    )
                    Text(
                        text = prayerTimeFormat.format(time),
                        color = if (name == nextName) Gold else SoftWhite,
                        fontSize = SaqoulaType.caption,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

/**
 * كارت الطقس في الرئيسية (0.26.0): بقى عليه فوكس وضغطة بتفتح شاشة تفاصيل الطقس
 * (بيحس زي، الرطوبة، الريح، الشروق والغروب، وتوقعات 5 أيام).
 */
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
            .padding(SaqoulaSpace.S12),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${weather.now.tempC}°",
                color = Gold,
                fontSize = SaqoulaType.bodyLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.width(SaqoulaSpace.S8))
            Column {
                Text(text = weather.now.condition, color = SoftWhite, fontSize = SaqoulaType.caption)
                Text(
                    text = weather.now.feelsLikeC?.let { "بيحس زي $it°" } ?: weather.city,
                    color = Muted,
                    fontSize = SaqoulaType.caption,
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
                    Text(text = day.day, color = Muted, fontSize = SaqoulaType.caption)
                    Text(text = "${day.high}°", color = SoftWhite, fontSize = SaqoulaType.caption)
                }
            }
        }
    }
}

@Composable
private fun AppsRow(apps: List<DeviceApp>, context: Context) {
    if (apps.isEmpty()) return
    // 0.21.0: مفتاح لكل أيقونة (اسم الباكيج) — لما القايمة تتحدث الأيقونات اللي
    // موجودة بيفضلوا بنفس الهوية، مش بيتعاد بناؤهم ولا بيتعاد فك تحميل أيقوناتهم.
    LazyRow(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12)) {
        items(items = apps, key = { app -> app.packageName }) { app ->
            var focused by remember { mutableStateOf(false) }
            val shape = RoundedCornerShape(SaqoulaRadius.S)
            Column(
                modifier = Modifier
                    .focusLift(focused, cornerRadius = SaqoulaRadius.S)
                    .pressBounce()
                    .width(104.dp)
                    .fillMaxHeight()
                    .background(CardNavy, shape)
                    .border(1.dp, if (focused) Gold else Line, shape)
                    .onFocusChanged { focused = it.isFocused }
                    .clickable { AppsRepository.launch(context, app.packageName) }
                    .padding(SaqoulaSpace.S8),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
            ) {
                val icon = app.icon
                if (icon != null) {
                    Image(
                        bitmap = icon,
                        contentDescription = app.label,
                        modifier = Modifier.size(40.dp),
                    )
                } else {
                    Box(modifier = Modifier.size(40.dp).background(Gold.copy(alpha = 0.2f), CircleShape))
                }
                Text(
                    text = app.label,
                    color = SoftWhite,
                    fontSize = SaqoulaType.caption,
                    maxLines = 2,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * شريط الأخبار العاجلة اللي بيمشي لوحده. من 0.18.0 بقى قابل للفوكس والضغط:
 * زر الوسط في الريموت بيفتح شاشة «الأخبار» الكاملة.
 *
 * ملاحظة أداء: إزاحة النص بتتقري جوه offset { } (مرحلة الـlayout)، فالشريط بيعمل
 * relayout كل فريم من غير أي recomposition — ده أهم من أي تحسين تاني هنا.
 */
@Composable
private fun NewsTicker(news: List<String>, onClick: () -> Unit) {
    if (news.isEmpty()) return
    var focused by remember { mutableStateOf(false) }
    val line = news.joinToString("     •     ")

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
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
            .padding(horizontal = SaqoulaSpace.S12),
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
                fontSize = SaqoulaType.caption,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.width(SaqoulaSpace.S12))
            Box(
                modifier = Modifier.weight(1f).fillMaxHeight().clipToBounds(),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = line,
                    color = SoftWhite,
                    fontSize = SaqoulaType.caption,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.offset { IntOffset(shift.roundToInt(), 0) },
                )
            }
        }
    }
}

/**
 * 0.25.0: شريط حالة صغير تحت الأخبار (سطر واحد، بلون هادي، مش واخد مساحة):
 * «مفيش نت — بيعرض آخر بيانات محفوظة» أو «آخر تحديث قبل X دقيقة/ساعة».
 * بيفضل مخفي طول ما البيانات جاية من الشبكة في نفس الدورة.
 */
@Composable
private fun CacheStatusBar(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardNavy.copy(alpha = 0.55f), RoundedCornerShape(SaqoulaRadius.Xs))
            .padding(horizontal = SaqoulaSpace.S12, vertical = 2.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = text,
            color = Muted,
            fontSize = SaqoulaType.caption,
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

private fun statusLine(match: ClubMatch): String = when (match.status) {
    "live" -> if (match.minute != null) "الدقيقة ${match.minute}" else "مباشر"
    "halftime" -> "نهاية الشوط الأول"
    "finished" -> "انتهت المباراة"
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
