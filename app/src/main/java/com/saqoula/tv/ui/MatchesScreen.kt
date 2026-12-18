package com.saqoula.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.alerts.MatchAlerts
import com.saqoula.tv.alerts.SaqoulaNotifications
import com.saqoula.tv.data.AppPrefs
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.RefreshBus
import com.saqoula.tv.data.FavoritesRepository
import com.saqoula.tv.data.Fixture
import com.saqoula.tv.data.LiveTick
import com.saqoula.tv.data.LiveTicks
import com.saqoula.tv.data.GameDetails
import com.saqoula.tv.data.GameDetailsSource
import com.saqoula.tv.data.ResultDetails
import com.saqoula.tv.data.ResultsDetailsSource
import com.saqoula.tv.data.dayIn
import com.saqoula.tv.data.findTick
import com.saqoula.tv.data.kickoffAt
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.DeepNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SoftWhite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.chrono.HijrahChronology
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.util.Locale
import androidx.compose.runtime.mutableIntStateOf

private val GroupRowHeight = 22.dp
private val DayRowHeight = 24.dp

// 0.61.2: هيدر سطر واحد 40dp ملزوق في أول الشاشة (مفيش أي فراغ فوقه):
// يمين «كل المباريات» + التاريخ، والنص أسهم تبديل الأيام + اسم اليوم،
// وشمال «N مباراة» + الرجوع. وتحته شريط التبويبات 30dp (الكل · الترتيب · الأهداف).
private val MatchHeaderHeight = 40.dp
private val HeaderBackSize = 28.dp
private val HeaderDateSize = 10.sp
private val HeaderCountSize = 10.sp
private val DayArrowSize = 24.dp
private val DayArrowFont = 9.sp
private val DayLabelSize = 11.sp
private val BellBadgeSize = 20.dp
private val BellIconSize = 12.sp
private val TeamLogoSize = 16.dp
private val TeamNameSize = 12.sp
private val TeamNameLine = 15.sp
private val MetaSize = 11.sp
private val MetaLine = 13.sp
private val ScreenTitleSize = 14.sp

private val CairoZone: ZoneId = ZoneId.of("Africa/Cairo")

private val matchClockFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("h:mm a", matchLocale)
        .withDecimalStyle(DecimalStyle.STANDARD)
private val matchDayFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE d MMM", matchLocale)
        .withDecimalStyle(DecimalStyle.STANDARD)
private val gregorianFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE d MMMM", matchLocale)
        .withDecimalStyle(DecimalStyle.STANDARD)
private val hijriFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMMM yyyy", matchLocale)
        .withChronology(HijrahChronology.INSTANCE)

private const val TabIndexToday = 0
private const val TabIndexYesterday = 1
private const val TabIndexTomorrow = 2
private const val TabIndexAll = 3
private const val TabIndexStandings = 4
private const val TabIndexGoals = 5

/** 0.86.0: نافذة الأيام حوالين النهاردة — 7 أيام فاتوا و7 أيام جايين (15 يوم). */
private const val DAYS_BACK = 7
private const val DAYS_FORWARD = 7

/** 0.86.0: شريط الفلاتر في شاشة «كل المباريات» — بيتحفظ في AppPrefs. */
private enum class MatchesFilter(val key: String, val label: String) {
    All("all", "الكل"),
    Favorites("favorites", "المفضلة"),
    Live("live", "مباشر"),
    Finished("finished", "انتهت"),
    Upcoming("upcoming", "القادمة");

    companion object {
        fun fromKey(key: String?): MatchesFilter =
            values().firstOrNull { it.key == key } ?: All
    }
}

private sealed interface MatchListRow {
    data class Day(val title: String, val count: Int) : MatchListRow
    data class Group(val title: String, val count: Int) : MatchListRow
    data class Followed(val match: ClubMatch) : MatchListRow
    data class AnyFixture(val fixture: Fixture) : MatchListRow
}

private fun listRowKey(row: MatchListRow): String = when (row) {
    is MatchListRow.Day -> "day|${row.title}"
    is MatchListRow.Group -> "group|${row.title}"
    is MatchListRow.Followed -> "match|${MatchAlerts.matchKey(row.match)}"
    is MatchListRow.AnyFixture -> MatchAlerts.fixtureKey(row.fixture)
}

/**
 * 0.89.1: حالة شاشة «كل المباريات» بتفضل محفوظة لما ندخل تفاصيل مباراة ونرجع —
 * نفس اليوم والتبويب والفلتر وموضع السكرول (زي ViewModel بسيط على مستوى التطبيق).
 */
private object MatchesUiMemory {
    var dayOffset by mutableStateOf(0)
    var allDays by mutableStateOf(false)
    var scrollIndex by mutableStateOf(0)
    var scrollOffset by mutableStateOf(0)

    fun resetScroll() {
        scrollIndex = 0
        scrollOffset = 0
    }
}

@Composable
fun MatchesScreen(
    matches: List<ClubMatch>,
    onOpenMatch: (ClubMatch) -> Unit,
    onOpenFixture: (Fixture) -> Unit = {},
    onBack: () -> Unit,
    onOpenStandings: () -> Unit = {},
    onOpenGoals: () -> Unit = {},
) {
    BackHandler { onBack() }

    // 0.61.2: الأيام بتتقلب بالأسهم اللي في نص الهيدر، والتبويبات بقت
    // (الكل · الترتيب · الأهداف والاسيست) بس — اليوم والأمس وبكرة مش تبويبات.
    val context = LocalContext.current
    // 0.90.37: بنسمع للتيك اللحظي من غير ما كل تحديث (نتيجة/دقيقة كل 2 ثانية) يعيد رسم
    // الشاشة كلها. بنسجّل بس بصمة حالة المباريات (جاري / منتهي / عادي) وبتتغير بس لما
    // حالة مباراة تتغير — فالقايمة مش بتتبني تاني ولا الكروت بتتعاد كل ثانية.
    var liveStatusTick by remember { mutableStateOf(0) }
    var liveStatusSignature by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        LiveTicks.start(context.applicationContext)
        LiveTicks.acquire()
        try {
            LiveTicks.ticks.collect { map ->
                val next = map.values.joinToString("|") { t ->
                    val state = when {
                        t.isLive -> 1
                        t.isFinished -> 2
                        else -> 0
                    }
                    t.gameId.toString() + ":" + state
                }
                if (next != liveStatusSignature) {
                    liveStatusSignature = next
                    liveStatusTick += 1
                }
            }
        } finally {
            LiveTicks.release()
        }
    }
    val activeFilter = MatchesFilter.fromKey(AppPrefs.state.matchesFilter)
    val dayOffset = MatchesUiMemory.dayOffset
    val allDays = MatchesUiMemory.allDays
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    // 0.90.37: أول فوكس في الشاشة على فلتر «الكل» — من غيرها الشاشة كانت بتفتح
    // والفوكس ضايع على الجذر فأسهم الريموت مش بتنقل بين التبويبات/الفلاتر/الكروت.
    val initialFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        delay(240L)
        runCatching { initialFocus.requestFocus() }
    }
    var restorePending by remember { mutableStateOf(true) }
    var launchedOnce by remember { mutableStateOf(false) }
    val filterIndex = when {
        allDays -> TabIndexAll
        dayOffset < 0 -> TabIndexYesterday
        dayOffset > 0 -> TabIndexTomorrow
        else -> TabIndexToday
    }
    val ordered = remember(matches) { matches.sortedBy { matchOrder(it) } }
    var competitions by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var fixtures by remember { mutableStateOf<List<Fixture>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    var details by remember { mutableStateOf<Map<String, GameDetails>>(emptyMap()) }
    var resultDetails by remember { mutableStateOf<Map<String, ResultDetails>>(emptyMap()) }
    var pickerFor by remember { mutableStateOf<String?>(null) }
    var fixturesLoadedAt by remember { mutableStateOf(System.currentTimeMillis()) }
    val matchesLoadedAt = remember { System.currentTimeMillis() }

    LaunchedEffect(matches) {
        val clubIds = matches.map { it.clubId }.filter { it.isNotBlank() }.distinct()
        if (clubIds.isEmpty()) return@LaunchedEffect
        val loaded = runCatching {
            withContext(Dispatchers.IO) {
                val map = mutableMapOf<String, String>()
                for (clubId in clubIds) {
                    val name = RemoteData.teamProfile(clubId)?.competition
                    if (name != null) map[clubId] = name
                }
                map
            }
        }.getOrDefault(emptyMap())
        if (loaded.isNotEmpty()) competitions = loaded
    }

    LaunchedEffect(attempt) {
        loading = true
        failed = false
        // 0.90.37: قراءة الشبكة والتحليل على خيط IO — مفيش شغل تقيل على خيط الواجهة.
        val loaded = runCatching {
            withContext(Dispatchers.IO) { RemoteData.fixtures() }
        }.getOrNull()
        fixtures = loaded.orEmpty()
        fixturesLoadedAt = System.currentTimeMillis()
        failed = loaded.isNullOrEmpty()
        loading = false
    }

    // 0.90.9: «كل المباريات» بتحدّث الحالة والنتائج كل دقيقة وكل ما التحديث يشتغل.
    var fixturesTick by remember { mutableStateOf(0) }
    LaunchedEffect(RefreshBus.tick) { fixturesTick += 1 }
    LaunchedEffect(fixturesTick) {
        if (fixturesTick == 0) return@LaunchedEffect
        while (true) {
            val fresh = runCatching {
                withContext(Dispatchers.IO) { RemoteData.fixtures() }
            }.getOrNull()
            if (!fresh.isNullOrEmpty()) {
                fixtures = fresh
                fixturesLoadedAt = System.currentTimeMillis()
                failed = false
            }
            delay(60_000L)
        }
    }

    // 0.90.37: game_details (~1MB) وresults_details بيتحللوا على IO مش على خيط الواجهة؛
    // قبل كده كانوا بيجمّدوا الشاشة ثواني أول ما تفتح (وكانت بتوصل لشاشة «مفيش استجابة»).
    LaunchedEffect(attempt) {
        val loaded = runCatching {
            withContext(Dispatchers.IO) {
                val gameMap = runCatching { GameDetailsSource.load() }.getOrNull()
                val resultsMap = runCatching { ResultsDetailsSource.loadAll() }.getOrNull()
                gameMap to resultsMap
            }
        }.getOrNull()
        val gameMap = loaded?.first
        val resultsMap = loaded?.second
        if (!gameMap.isNullOrEmpty()) details = gameMap
        if (!resultsMap.isNullOrEmpty()) resultDetails = resultsMap
    }

    val zone = remember { CairoZone }
    // 0.90.37: دقيقة واحدة بتغيّر مفاتيح الفلترة الزمنية (قادمة ← مباشر ← انتهت) من غير
    // ما القايمة تتبني كل ثانيتين مع كل تيك.
    var minuteBucket by remember { mutableStateOf(System.currentTimeMillis() / 60_000L) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            val next = System.currentTimeMillis() / 60_000L
            if (next != minuteBucket) minuteBucket = next
        }
    }
    val today = LocalDate.now(CairoZone)
    val favoriteTeams = (FavoritesRepository.teams + AppPrefs.state.favoriteTeam)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    val favoriteCompetitions = AppPrefs.state.favoriteCompetitions
    val rows = remember(
        filterIndex,
        dayOffset,
        allDays,
        activeFilter,
        ordered,
        fixtures,
        competitions,
        details,
        liveStatusTick,
        minuteBucket,
        today,
        favoriteTeams,
        favoriteCompetitions,
    ) {
        buildRows(
            filterIndex = filterIndex,
            dayOffset = dayOffset,
            filter = activeFilter,
            ticks = LiveTicks.ticks.value,
            followed = ordered,
            fixtures = fixtures,
            competitions = competitions,
            details = details,
            favoriteTeams = favoriteTeams,
            favoriteCompetitions = favoriteCompetitions,
            zone = zone,
            today = today,
        )
    }
    val matchCount = remember(rows) {
        rows.count { it is MatchListRow.Followed || it is MatchListRow.AnyFixture }
    }
    val nearestLine = remember(fixtures, ordered) {
        nearestMatchLabel(fixtures, ordered, zone, today)
    }

    // 0.89.1: الرجوع من تفاصيل المباراة لنفس مكان السكرول — بنستنى القايمة تترسم
    // وبعدين نظبط أول عنصر ظاهر على المكان المحفوظ.
    LaunchedEffect(rows.size, loading) {
        if (restorePending && rows.isNotEmpty()) {
            val targetIndex = MatchesUiMemory.scrollIndex.coerceIn(0, rows.lastIndex)
            val targetOffset = MatchesUiMemory.scrollOffset.coerceAtLeast(0)
            if (targetIndex > 0 || targetOffset > 0) {
                runCatching { listState.scrollToItem(targetIndex, targetOffset) }
            }
            restorePending = false
        }
    }
    DisposableEffect(listState) {
        onDispose {
            if (!restorePending) {
                MatchesUiMemory.scrollIndex = listState.firstVisibleItemIndex
                MatchesUiMemory.scrollOffset = listState.firstVisibleItemScrollOffset
            }
        }
    }
    LaunchedEffect(dayOffset, allDays, activeFilter) {
        if (!launchedOnce) {
            launchedOnce = true
            return@LaunchedEffect
        }
        // تغيير اليوم/الفلتر بيرجّع القايمة لأولها؛ الرجوع من التفاصيل مش بيمسها.
        MatchesUiMemory.resetScroll()
        restorePending = false
        runCatching { listState.scrollToItem(0) }
    }

    GradientBackdrop {
        // 0.61.2: مفيش أي فراغ فوق الهيدر ولا على الجنبين غير 8dp، والهيدر
        // والتبويبات باند صلب فوق القايمة (zIndex 1f) والقايمة نفسها مقصوصة
        // (clipToBounds)، فمفيش كارت بيعدي من تحتهم.
        val matchHeaderHidden = rememberHeaderHidden(listState)
        var matchHeaderPx by remember { mutableIntStateOf(0) }
        val matchHeaderDp = with(LocalDensity.current) { matchHeaderPx.toDp() }
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopStart)
                    .zIndex(1f)
                    .onSizeChanged { matchHeaderPx = it.height }
                    .collapseOnScroll(matchHeaderHidden)
                    .background(DeepNavy),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(MatchHeaderHeight)
                        .padding(horizontal = SaqoulaSpace.S8),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                ) {
                    // يمين: «كل المباريات» والتاريخ في سطر واحد (مش تحته)
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                    ) {
                        Text(
                            text = "كل المباريات",
                            color = Gold,
                            fontSize = ScreenTitleSize,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        AutoSizeText(
                            text = headerDateLine(zone),
                            color = Muted,
                            fontSize = HeaderDateSize,
                            lineHeight = MetaLine,
                            modifier = Modifier.weight(1f, fill = false),
                            expand = true
                        )
                    }
                    // النص: سهم يمين (اليوم اللي قبله) + اسم اليوم + سهم شمال (اللي بعده)
                    DaySwitcher(
                        label = if (allDays) "كل الأيام" else daySwitchLabel(zone, dayOffset),
                        canPrev = dayOffset > -DAYS_BACK,
                        canNext = dayOffset < DAYS_FORWARD,
                        onPrev = {
                            MatchesUiMemory.dayOffset = (dayOffset - 1).coerceAtLeast(-DAYS_BACK)
                            MatchesUiMemory.allDays = false
                        },
                        onNext = {
                            MatchesUiMemory.dayOffset = (dayOffset + 1).coerceAtMost(DAYS_FORWARD)
                            MatchesUiMemory.allDays = false
                        },
                    )

                    // شمال: عدد المباريات وزر الرجوع 28dp
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                    ) {
                        Text(
                            text = "$matchCount مباراة",
                            color = Muted,
                            fontSize = HeaderCountSize,
                            maxLines = 1,
                        )
                        HeaderBackButton(onBack = onBack)
                    }
                }

                // التبويبات في سطر واحد تحت: الكل · الترتيب · الأهداف والاسيست
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SaqoulaSpace.S8, vertical = SaqoulaSpace.S4),
                ) {
                    TabStrip(
                        tabs = listOf(
                            TabItem("الكل"),
                            TabItem("الترتيب"),
                            TabItem("الأهداف والاسيست"),
                        ),
                        selectedIndex = if (allDays) 0 else -1,
                        onSelect = { index ->
                            when (index) {
                                0 -> MatchesUiMemory.allDays = true
                                1 -> onOpenStandings()
                                2 -> onOpenGoals()
                            }
                        },
                    )
                }

                // 0.86.0: شريط الفلاتر — سطر واحد 32dp تحت شريط الأيام والتبويبات.
                // الفلتر المختار عليه إطار ذهبي (ChipButton)، ومحفوظ في AppPrefs.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                        .padding(horizontal = SaqoulaSpace.S8),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
                ) {
                    MatchesFilter.values().forEach { filter ->
                        ChipButton(
                            label = filter.label,
                            selected = activeFilter == filter,
                            modifier = if (filter == activeFilter) {
                                Modifier.focusRequester(initialFocus)
                            } else {
                                Modifier
                            },
                            onAction = {
                                AppPrefs.setMatchesFilter(context, filter.key)
                            },
                        )
                    }
                    if (activeFilter == MatchesFilter.Live || activeFilter == MatchesFilter.Finished) {
                        ChipButton(
                            label = "كل الأيام",
                            selected = allDays,
                            onAction = {
                                val next = !allDays
                                MatchesUiMemory.allDays = next
                                if (!next) MatchesUiMemory.dayOffset = 0
                            },
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .background(DeepNavy)
                    .padding(horizontal = SaqoulaSpace.S8),
            ) {
                when {
                    loading && fixtures.isEmpty() -> Text(
                        text = "بنجيب كل المباريات…",
                        color = Muted,
                        fontSize = MetaSize,
                        modifier = Modifier.padding(top = matchHeaderDp),
                    )

                    failed && fixtures.isEmpty() -> ErrorPanelState(
                        title = "كل المباريات مش واصلة",
                        message = FriendlyError.noConnection(),
                        modifier = Modifier.fillMaxSize().padding(top = matchHeaderDp),
                        onRetry = { attempt += 1 },
                    )

                    rows.isEmpty() -> Column(
                        modifier = Modifier.fillMaxSize().padding(top = matchHeaderDp),
                        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                    ) {
                        if (activeFilter != MatchesFilter.All) {
                            AutoSizeText(
                                text = "مفيش مباريات في فلتر ${activeFilter.label} " +
                                    dayScopeWord(zone, dayOffset, allDays),
                                color = SoftWhite,
                                fontSize = TeamNameSize
                            )
                            ChipButton(
                                label = "شيل الفلتر",
                                onAction = {
                                    AppPrefs.setMatchesFilter(context, MatchesFilter.All.key)
                                },
                            )
                        } else {
                            Text(
                                text = emptyLabel(filterIndex, dayOffset),
                                color = SoftWhite,
                                fontSize = TeamNameSize,
                                maxLines = 1,
                            )
                        }
                        if (filterIndex == TabIndexToday && nearestLine != null) {
                            AutoSizeText(
                                text = "أقرب مباراة: $nearestLine",
                                color = Muted,
                                fontSize = MetaSize,
                                lineHeight = MetaLine
                            )
                        }
                    }

                    else -> LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().clipToBounds(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        // 0.90.9: القايمة تحت الهيدر وهي في الأول، وبتاخد المساحة كلها لما الهيدر يختفي
                        contentPadding = PaddingValues(top = matchHeaderDp, bottom = SaqoulaSpace.S4),
                    ) {
                        itemsIndexed(
                            items = rows,
                            key = { index, row -> "$index|${listRowKey(row)}" },
                        ) { _, row ->
                            when (row) {
                                is MatchListRow.Day -> DayHeader(row.title, row.count)

                                is MatchListRow.Group -> GroupHeader(row.title, row.count)

                                is MatchListRow.Followed -> RefMatchCard(
                                    data = withArabicGoals(
                                        refCardForFollowed(row.match, emptyMap()).let { card ->
                                            card.copy(channel = channelArabicLabel(card.channel))
                                        },
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { onOpenMatch(row.match) },
                                )

                                is MatchListRow.AnyFixture -> {
                                    val fixture = row.fixture
                                    val key = MatchAlerts.fixtureKey(fixture)
                                    FixtureRow(
                                        fixture = fixture,
                                        zone = zone,
                                        today = today,
                                        details = fixture.gameId?.let { details[it] },
                                        resultDetails = fixture.gameId?.let { resultDetails[it] },
                                        meta = "",
                                        pickerOpen = pickerFor == key,
                                        onTogglePicker = {
                                            pickerFor = if (pickerFor == key) null else key
                                        },
                                        onOpen = { onOpenFixture(fixture) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** سهم صغير 24dp لتبديل اليوم في نص الهيدر. */
@Composable
private fun DayArrow(glyph: String, enabled: Boolean, onAction: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)
    Box(
        modifier = Modifier
            .size(DayArrowSize)
            .focusLift(focused, cornerRadius = SaqoulaRadius.Xs)
            .pressBounce()
            .background(if (focused) Gold.copy(alpha = 0.22f) else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = enabled) { onAction() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = glyph,
            color = if (enabled) SoftWhite else Muted.copy(alpha = 0.55f),
            fontSize = DayArrowFont,
            maxLines = 1,
        )
    }
}

/**
 * 0.61.2 — تبديل الأيام من نص الهيدر: سهم يمين (امبارح) + «اليوم · الثلاثاء 15 ديسمبر»
 * + سهم شمال (بكرة). الاسم بيفضل ظاهر حتى لو التبويب المختار «الكل».
 */
@Composable
private fun DaySwitcher(
    label: String,
    canPrev: Boolean,
    canNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        DayArrow(glyph = "\u25B6", enabled = canPrev, onAction = onPrev)
        AutoSizeText(
            text = label,
            color = Gold,
            fontSize = DayLabelSize,
            lineHeight = MetaLine,
            fontWeight = FontWeight.Bold
        )
        DayArrow(glyph = "\u25C0", enabled = canNext, onAction = onNext)
    }
}

private fun daySwitchLabel(zone: ZoneId, offset: Int): String {
    val day = LocalDate.now(zone).plusDays(offset.toLong())
    val prefix = when (offset) {
        0 -> "اليوم"
        -1 -> "الأمس"
        1 -> "بكرة"
        else -> return gregorianFormat.format(day)
    }
    return prefix + " · " + gregorianFormat.format(day)
}

/** 0.86.0: نطاق اليوم المختار في رسالة الفلتر الفاضي. */
private fun dayScopeWord(zone: ZoneId, offset: Int, allDays: Boolean): String {
    if (allDays) return "في كل الأيام"
    return when (offset) {
        0 -> "النهاردة"
        -1 -> "امبارح"
        1 -> "بكرة"
        else -> "يوم " + gregorianFormat.format(LocalDate.now(zone).plusDays(offset.toLong()))
    }
}

/**
 * 0.61.2 — أسماء الهدافين بالعربي: البيانات نفسها لو فيها player_ar، وإلا من ملف
 * أسماء اللاعبين اللي في الأصول، وإلا الاسم الإنجليزي زي ما هو (9sp بـisolate LTR
 * في الكارت). أسماء المواسم اللي فيها عربي أصلًا مش بتتلمس.
 */
@Composable
private fun withArabicGoals(data: RefCardData): RefCardData {
    val context = LocalContext.current
    remember(context) {
        PlayerNames.ensureLoaded(context)
        true
    }
    if (data.homeGoals.isEmpty() && data.awayGoals.isEmpty()) return data
    return data.copy(
        homeGoals = data.homeGoals.map { chip -> chip.copy(name = PlayerNames.arabic(chip.name) ?: chip.name) },
        awayGoals = data.awayGoals.map { chip -> chip.copy(name = PlayerNames.arabic(chip.name) ?: chip.name) },
    )
}

/** زرار «رجوع» مربّع 28dp في الهيدر — نفس لغة زرار الرجوع في الشاشات التانية. */
@Composable
private fun HeaderBackButton(onBack: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)
    Box(
        modifier = Modifier
            .size(HeaderBackSize)
            .focusLift(focused, cornerRadius = SaqoulaRadius.Xs)
            .pressBounce()
            .background(if (focused) Gold.copy(alpha = 0.22f) else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onBack() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "رجوع",
            color = SoftWhite,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun DayHeader(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(DayRowHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        AutoSizeText(
            text = title,
            color = Gold,
            fontSize = ScreenTitleSize,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "$count",
            color = Muted,
            fontSize = MetaSize,
            maxLines = 1,
        )
        Box(modifier = Modifier.weight(1f).height(1.dp).background(Gold))
    }
}

@Composable
private fun GroupHeader(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(GroupRowHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        AutoSizeText(
            text = title,
            color = Gold,
            fontSize = TeamNameSize,
            lineHeight = TeamNameLine,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "$count",
            color = Muted,
            fontSize = MetaSize,
            maxLines = 1,
        )
        Box(modifier = Modifier.weight(1f).height(1.dp).background(Line))
    }
}

@Composable
private fun FixtureRow(
    fixture: Fixture,
    zone: ZoneId,
    today: LocalDate,
    details: GameDetails?,
    resultDetails: ResultDetails? = null,
    meta: String,
    pickerOpen: Boolean,
    onTogglePicker: () -> Unit,
    onOpen: () -> Unit,
) {
    val context = LocalContext.current
    val alertKey = remember(fixture) { MatchAlerts.fixtureKey(fixture) }
    val homeName = matchTeamName(fixture.home, fixture.homeAr)
    val awayName = matchTeamName(fixture.away, fixture.awayAr)
    var version by remember(alertKey) { mutableStateOf(0) }
    var note by remember(alertKey) { mutableStateOf<String?>(null) }
    val alert = remember(version, alertKey) { MatchAlerts.findByKey(context, alertKey) }
    val notificationsOn = remember { SaqoulaNotifications.canPost(context) }
    val chipFocus = remember(alertKey) { FocusRequester() }
    val firstOption = remember(alertKey) { FocusRequester() }
    var wasOpen by remember(alertKey) { mutableStateOf(false) }

    LaunchedEffect(pickerOpen) {
        if (pickerOpen) {
            wasOpen = true
            withFrameNanos { }
            runCatching { firstOption.requestFocus() }
        } else if (wasOpen) {
            wasOpen = false
            withFrameNanos { }
            runCatching { chipFocus.requestFocus() }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(modifier = Modifier.fillMaxWidth()) {
            RefMatchCard(
                data = withArabicGoals(
                    refCardForFixture(fixture, details, resultDetails).let { card ->
                        card.copy(channel = channelArabicLabel(card.channel))
                    },
                ),
                modifier = Modifier.fillMaxWidth(),
                onClick = onOpen,
            )
            BellBadge(
                active = alert != null,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = 4.dp)
                    .focusRequester(chipFocus),
                onAction = onTogglePicker,
            )
        }

        if (pickerOpen) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
            ) {
                listOf(15, 30, 60).forEachIndexed { option, minutes ->
                    ChipButton(
                        label = "$minutes دقيقة",
                        selected = alert?.minutesBefore == minutes,
                        modifier = if (option == 0) {
                            Modifier.focusRequester(firstOption)
                        } else {
                            Modifier
                        },
                        onAction = {
                            val error = MatchAlerts.scheduleTarget(
                                context = context,
                                key = alertKey,
                                kickoffRaw = fixture.kickoff,
                                homeName = homeName,
                                awayName = awayName,
                                channelLabel = channelArabicLabel(fixture.channel) ?: "",
                                minutesBefore = minutes,
                            )
                            note = if (error != null) {
                                error
                            } else {
                                buildString {
                                    append("التنبيه اتظبط قبل المباراة بـ$minutes دقيقة")
                                    if (!notificationsOn) {
                                        append(" — بس الإشعارات مقفولة من النظام")
                                    }
                                }
                            }
                            version++
                            onTogglePicker()
                        },
                    )
                }
                if (alert != null) {
                    ChipButton(
                        label = "إلغاء التنبيه",
                        onAction = {
                            MatchAlerts.cancelForKey(context, alertKey)
                            note = "التنبيه اتلغى"
                            version++
                            onTogglePicker()
                        },
                    )
                }
            }
        }

        note?.let { message ->
            AutoSizeText(
                text = message,
                color = if (notificationsOn) Muted else Live,
                fontSize = MetaSize,
                lineHeight = MetaLine
            )
        }
    }
}

@Composable
private fun BellBadge(
    active: Boolean,
    modifier: Modifier = Modifier,
    onAction: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)
    Box(
        modifier = modifier
            .size(BellBadgeSize)
            .background(
                if (active) Gold.copy(alpha = 0.18f) else Color.Transparent,
                shape,
            )
            .border(1.dp, if (active || focused) Gold else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onAction() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "🔔",
            fontSize = BellIconSize,
            color = if (active) Gold else Muted,
            maxLines = 1,
        )
    }
}

private fun buildRows(
    filterIndex: Int,
    dayOffset: Int,
    filter: MatchesFilter,
    ticks: Map<Long, LiveTick>,
    followed: List<ClubMatch>,
    fixtures: List<Fixture>,
    competitions: Map<String, String>,
    details: Map<String, GameDetails>,
    favoriteTeams: List<String>,
    favoriteCompetitions: List<String>,
    zone: ZoneId,
    today: LocalDate,
): List<MatchListRow> {
    // يوم محدد بالظبط بتوقيت القاهرة: اليوم اللي عليه dayOffset مش أي يوم قريب منه.
    val target: LocalDate? = if (filterIndex == TabIndexAll) {
        null
    } else {
        today.plusDays(dayOffset.toLong())
    }
    val minDay = today.minusDays(DAYS_BACK.toLong())
    val maxDay = today.plusDays(DAYS_FORWARD.toLong())
    val now = System.currentTimeMillis()

    fun inDayWindow(day: LocalDate?): Boolean =
        if (target != null) {
            day == target
        } else {
            day != null && !day.isBefore(minDay) && !day.isAfter(maxDay)
        }

    val uniqueFixtures = mutableListOf<Fixture>()
    val seenGames = mutableSetOf<String>()
    fixtures.forEach { fixture ->
        if (seenGames.add(fixtureIdentity(fixture))) uniqueFixtures += fixture
    }

    val keptFixtures = uniqueFixtures.filter { fixture ->
        if (!inDayWindow(fixture.dayIn(zone))) return@filter false
        val tick = tickForFixture(ticks, fixture)
        filterAcceptsFixture(
            filter = filter,
            fixture = fixture,
            tick = tick,
            nowMs = now,
            favoriteTeams = favoriteTeams,
            favoriteCompetitions = favoriteCompetitions,
        )
    }

    val dedupeKeys = uniqueFixtures.map { fixture ->
        FixtureNames(
            home = nameKeys(fixture.home, fixture.homeAr),
            away = nameKeys(fixture.away, fixture.awayAr),
            day = fixture.dayIn(zone),
        )
    }

    val keptFollowed = followed.filter { match ->
        val date = matchDate(match, zone)
        if (!inDayWindow(date)) return@filter false
        val tick = findTick(
            ticks,
            null,
            match.kickoff,
            listOf(match.homeNameAr, match.home),
            listOf(match.awayNameAr, match.away),
        )
        filterAcceptsMatch(
            filter = filter,
            match = match,
            tick = tick,
            nowMs = now,
            favoriteTeams = favoriteTeams,
            favoriteCompetitions = favoriteCompetitions,
        ) && !duplicated(match, date, dedupeKeys)
    }

    val entries = mutableListOf<RowEntry>()

    keptFixtures.forEach { fixture ->
        entries += RowEntry(
            title = fixtureCompetition(fixture),
            order = fixtureOrder(fixture),
            day = fixture.dayIn(zone),
            row = MatchListRow.AnyFixture(fixture),
        )
    }
    keptFollowed.forEach { match ->
        val date = matchDate(match, zone)
        val title = match.competition?.trim()?.takeUnless { it.isBlank() }
            ?: fixtureCompetitionFor(match, date, uniqueFixtures, zone)
            ?: competitions[match.clubId]
            ?: "أندية المتابعة"
        entries += RowEntry(
            title = title,
            order = matchOrder(match),
            day = date,
            row = MatchListRow.Followed(match),
        )
    }

    val rows = mutableListOf<MatchListRow>()

    if (target != null) {
        groupedByLeague(entries)
            .entries
            .sortedWith(
                compareBy<Map.Entry<String, MutableList<RowEntry>>>(
                    { entry -> if (entry.value.any { it.day == target }) 0 else 1 },
                    { entry -> entry.value.minOfOrNull { it.order } ?: Long.MAX_VALUE },
                ),
            )
            .forEach { entry ->
                val inGroup = entry.value.sortedBy { it.order }
                rows += MatchListRow.Group(entry.key, inGroup.size)
                inGroup.forEach { sorted -> rows += sorted.row }
            }
        return rows
    }

    val byDay = LinkedHashMap<LocalDate?, MutableList<RowEntry>>()
    entries.forEach { entry ->
        byDay.getOrPut(entry.day) { mutableListOf() } += entry
    }
    byDay.entries
        .sortedWith(
            compareBy<Map.Entry<LocalDate?, MutableList<RowEntry>>>(
                { day -> day.key ?: LocalDate.MAX },
                { day -> day.value.minOfOrNull { it.order } ?: Long.MAX_VALUE },
            ),
        )
        .forEach { dayEntry ->
            val inDay = dayEntry.value
            rows += MatchListRow.Day(dayTitle(dayEntry.key, today), inDay.size)
            groupedByLeague(inDay)
                .entries
                .sortedBy { entry -> entry.value.minOfOrNull { it.order } ?: Long.MAX_VALUE }
                .forEach { league ->
                    val inGroup = league.value.sortedBy { it.order }
                    rows += MatchListRow.Group(league.key, inGroup.size)
                    inGroup.forEach { sorted -> rows += sorted.row }
                }
        }
    return rows
}

private fun groupedByLeague(entries: List<RowEntry>): LinkedHashMap<String, MutableList<RowEntry>> {
    val grouped = LinkedHashMap<String, MutableList<RowEntry>>()
    entries.forEach { entry ->
        grouped.getOrPut(entry.title) { mutableListOf() } += entry
    }
    return grouped
}

private fun dayTitle(day: LocalDate?, today: LocalDate): String = when {
    day == null -> "مواعيد لسه مش معروفة"
    day == today -> "النهاردة"
    day == today.plusDays(1) -> "بكرة"
    day == today.minusDays(1) -> "امبارح"
    else -> gregorianFormat.format(day)
}

private class RowEntry(
    val title: String,
    val order: Long,
    val day: LocalDate?,
    val row: MatchListRow,
)

private class FixtureNames(
    val home: Set<String>,
    val away: Set<String>,
    val day: LocalDate?,
)

private fun nameKeys(vararg names: String?): Set<String> = names
    .mapNotNull { it?.trim()?.lowercase()?.takeUnless { key -> key.isBlank() } }
    .toSet()

private fun fixtureIdentity(fixture: Fixture): String {
    val gameId = fixture.gameId?.trim().orEmpty()
    if (gameId.isNotEmpty()) return "id|$gameId"
    val home = nameKeys(fixture.home, fixture.homeAr).sorted().joinToString(",")
    val away = nameKeys(fixture.away, fixture.awayAr).sorted().joinToString(",")
    return "pair|${fixture.kickoff.orEmpty()}|$home|$away"
}

private fun duplicated(
    match: ClubMatch,
    day: LocalDate?,
    fixtures: List<FixtureNames>,
): Boolean {
    if (day == null) return false
    val home = nameKeys(match.home, match.homeNameAr)
    val away = nameKeys(match.away, match.awayNameAr)
    if (home.isEmpty() || away.isEmpty()) return false
    return fixtures.any { names ->
        names.day == day && names.home.any { it in home } && names.away.any { it in away }
    }
}

private fun fixtureCompetitionFor(
    match: ClubMatch,
    day: LocalDate?,
    fixtures: List<Fixture>,
    zone: ZoneId,
): String? {
    if (day == null) return null
    val home = nameKeys(match.home, match.homeNameAr)
    val away = nameKeys(match.away, match.awayNameAr)
    if (home.isEmpty() || away.isEmpty()) return null
    val hit = fixtures.firstOrNull { fixture ->
        fixture.dayIn(zone) == day &&
            nameKeys(fixture.home, fixture.homeAr).any { it in home } &&
            nameKeys(fixture.away, fixture.awayAr).any { it in away }
    } ?: return null
    return fixtureCompetition(hit)
}

private fun matchDate(match: ClubMatch, zone: ZoneId): LocalDate? = match.kickoff?.let { raw ->
    runCatching { OffsetDateTime.parse(raw).atZoneSameInstant(zone).toLocalDate() }
        .getOrNull()
}

private fun fixtureOrder(fixture: Fixture): Long =
    fixture.kickoffAt()?.toInstant()?.toEpochMilli() ?: Long.MAX_VALUE

private fun nearestMatchLabel(
    fixtures: List<Fixture>,
    followed: List<ClubMatch>,
    zone: ZoneId,
    today: LocalDate,
): String? {
    val now = System.currentTimeMillis()
    val candidates = mutableListOf<Pair<Long, String>>()

    fixtures.forEach { fixture ->
        val at = fixture.kickoffAt()?.toInstant()?.toEpochMilli() ?: return@forEach
        val home = matchTeamName(fixture.home, fixture.homeAr)
        val away = matchTeamName(fixture.away, fixture.awayAr)
        val whenText = kickoffLabelOf(fixture.kickoff, zone, today)
        candidates += at to "${fixtureCompetition(fixture)} • $home × $away • $whenText"
    }
    followed.forEach { match ->
        val at = match.kickoff?.let {
            runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull()
        } ?: return@forEach
        val home = matchTeamName(match.home, match.homeNameAr)
        val away = matchTeamName(match.away, match.awayNameAr)
        val league = match.competition?.trim()?.takeUnless { it.isBlank() } ?: "نادي متابَع"
        val whenText = kickoffLabelOf(match.kickoff, zone, today)
        candidates += at to "$league • $home × $away • $whenText"
    }

    if (candidates.isEmpty()) return null
    val upcoming = candidates.filter { it.first >= now }.minByOrNull { it.first }
    return (upcoming ?: candidates.maxByOrNull { it.first })?.second
}

// ------------------------------------------------------------------
// 0.86.0: الفلاتر — المفضلة · مباشر · انتهت · القادمة
// ------------------------------------------------------------------

private val fixedFavoriteTeams: List<String> = listOf(
    "ريال مدريد", "real madrid",
    "الأهلي", "الاهلي", "al ahly", "ahly",
    "مانشستر يونايتد", "manchester united", "man utd", "man united",
)

private fun normalizeTeamKey(raw: String?): String {
    if (raw == null) return ""
    return raw.trim()
        .lowercase(Locale.ROOT)
        .replace(Regex("[\\u064B-\\u0652\\u0670\\u0640]"), "")
        .replace('أ', 'ا')
        .replace('إ', 'ا')
        .replace('آ', 'ا')
        .replace('ى', 'ي')
        .replace('ة', 'ه')
        .replace(Regex("[\\s\\p{P}\\p{S}]+"), "")
}

private fun teamMatchKey(raw: String?): String {
    val norm = normalizeTeamKey(raw)
    return if (norm.length > 2 && norm.startsWith("ال")) norm.substring(2) else norm
}

private fun matchesAnyTeam(raw: String?, extraTeams: List<String>): Boolean {
    val norm = teamMatchKey(raw)
    if (norm.isEmpty()) return false
    val keys = fixedFavoriteTeams + extraTeams
    return keys.any { key -> teamMatchKey(key) == norm }
}

private fun isFavoriteFixture(
    fixture: Fixture,
    favoriteTeams: List<String>,
    favoriteCompetitions: List<String>,
): Boolean {
    if (listOf(fixture.home, fixture.away, fixture.homeAr, fixture.awayAr)
            .any { matchesAnyTeam(it, favoriteTeams) }
    ) return true
    val comps = listOfNotNull(fixture.competitionAr, fixture.competition)
    return comps.any { comp ->
        val norm = normalizeTeamKey(comp)
        norm.isNotEmpty() && favoriteCompetitions.any { fav ->
            val f = normalizeTeamKey(fav)
            f.isNotEmpty() && (norm == f || norm.contains(f) || f.contains(norm))
        }
    }
}

private fun isFavoriteMatch(
    match: ClubMatch,
    favoriteTeams: List<String>,
    favoriteCompetitions: List<String>,
): Boolean {
    if (listOf(match.home, match.away, match.homeNameAr, match.awayNameAr)
            .any { matchesAnyTeam(it, favoriteTeams) }
    ) return true
    val norm = normalizeTeamKey(match.competition)
    return norm.isNotEmpty() && favoriteCompetitions.any { fav ->
        val f = normalizeTeamKey(fav)
        f.isNotEmpty() && (norm == f || norm.contains(f) || f.contains(norm))
    }
}

private fun tickForFixture(ticks: Map<Long, LiveTick>, fixture: Fixture): LiveTick? =
    findTick(
        ticks,
        fixture.gameId,
        fixture.kickoff,
        listOf(fixture.homeAr, fixture.home),
        listOf(fixture.awayAr, fixture.away),
    )

private fun fixtureKickoffMs(fixture: Fixture): Long? =
    fixture.kickoffAt()?.toInstant()?.toEpochMilli()

private fun matchKickoffMs(match: ClubMatch): Long? =
    match.kickoff?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() }

private fun filterAcceptsFixture(
    filter: MatchesFilter,
    fixture: Fixture,
    tick: LiveTick?,
    nowMs: Long,
    favoriteTeams: List<String>,
    favoriteCompetitions: List<String>,
): Boolean {
    return when (filter) {
        MatchesFilter.All -> true
        MatchesFilter.Favorites -> isFavoriteFixture(fixture, favoriteTeams, favoriteCompetitions)
        MatchesFilter.Live -> {
            val liveStatus = fixture.status == "live" || fixture.status == "halftime"
            val tickLive = tick?.isFreshLive(nowMs) == true
            liveStatus || tickLive
        }
        MatchesFilter.Finished -> {
            val liveNow = tick?.isFreshLive(nowMs) == true ||
                fixture.status == "live" || fixture.status == "halftime"
            val hasScore = fixture.homeScore != null && fixture.awayScore != null
            val kickoffMs = fixtureKickoffMs(fixture)
            val kickoffPast = kickoffMs != null && kickoffMs < nowMs
            !liveNow && hasScore && (
                fixture.status == "finished" ||
                    tick?.isFinished == true ||
                    kickoffPast
                )
        }
        MatchesFilter.Upcoming -> {
            val kickoffMs = fixtureKickoffMs(fixture)
            val liveNow = tick?.isFreshLive(nowMs) == true ||
                fixture.status == "live" || fixture.status == "halftime"
            !liveNow && fixture.status != "finished" && kickoffMs != null && kickoffMs > nowMs
        }
    }
}

private fun filterAcceptsMatch(
    filter: MatchesFilter,
    match: ClubMatch,
    tick: LiveTick?,
    nowMs: Long,
    favoriteTeams: List<String>,
    favoriteCompetitions: List<String>,
): Boolean {
    return when (filter) {
        MatchesFilter.All -> true
        MatchesFilter.Favorites -> isFavoriteMatch(match, favoriteTeams, favoriteCompetitions)
        MatchesFilter.Live -> {
            val liveStatus = match.status == "live" || match.status == "halftime"
            val tickLive = tick?.isFreshLive(nowMs) == true
            liveStatus || tickLive
        }
        MatchesFilter.Finished -> {
            val liveNow = tick?.isFreshLive(nowMs) == true ||
                match.status == "live" || match.status == "halftime"
            val hasScore = match.homeScore != null && match.awayScore != null
            val kickoffMs = matchKickoffMs(match)
            val kickoffPast = kickoffMs != null && kickoffMs < nowMs
            !liveNow && hasScore && (
                match.status == "finished" ||
                    tick?.isFinished == true ||
                    kickoffPast
                )
        }
        MatchesFilter.Upcoming -> {
            val kickoffMs = matchKickoffMs(match)
            val liveNow = tick?.isFreshLive(nowMs) == true ||
                match.status == "live" || match.status == "halftime"
            !liveNow && match.status != "finished" && kickoffMs != null && kickoffMs > nowMs
        }
    }
}

private fun emptyLabel(filterIndex: Int, dayOffset: Int): String = when {
    filterIndex == TabIndexAll -> "مفيش مباريات متاحة دلوقتي"
    dayOffset == 0 -> "مفيش مباريات النهاردة"
    dayOffset == -1 -> "مفيش مباريات امبارح"
    dayOffset == 1 -> "مفيش مباريات بكرة"
    else -> "مفيش مباريات في اليوم ده"
}

private fun headerDateLine(zone: ZoneId): String {
    val today = LocalDate.now(zone)
    val gregorian = gregorianFormat.format(today)
    val hijri = runCatching { hijriFormat.format(HijrahDate.now(zone)) }.getOrNull()
    return if (hijri.isNullOrBlank()) gregorian else "$gregorian • $hijri هـ"
}

private fun fixtureCompetition(fixture: Fixture): String =
    fixture.competitionAr?.trim()?.takeUnless { it.isBlank() }
        ?: fixture.competition?.trim()?.takeUnless { it.isBlank() }
        ?: "بطولات تانية"


private fun kickoffLabelOf(raw: String?, zone: ZoneId, today: LocalDate): String {
    val kickoff = raw?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() }
        ?: return "الموعد مش معروف"
    val date = kickoff.atZoneSameInstant(zone).toLocalDate()
    val time = matchClockFormat.format(kickoff.inCairo())
    return when (date) {
        today -> "اليوم $time"
        today.minusDays(1) -> "امبارح $time"
        today.plusDays(1) -> "بكرة $time"
        else -> "${matchDayFormat.format(date)} $time"
    }
}

private fun kickoffLabel(fixture: Fixture, zone: ZoneId, today: LocalDate): String =
    kickoffLabelOf(fixture.kickoff, zone, today)


private fun isLiveFixture(fixture: Fixture): Boolean =
    fixture.status == "live" || fixture.status == "halftime"
