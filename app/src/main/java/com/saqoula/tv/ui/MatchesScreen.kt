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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.alerts.MatchAlerts
import com.saqoula.tv.alerts.SaqoulaNotifications
import com.saqoula.tv.data.ClubDirectory
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.Fixture
import com.saqoula.tv.data.GameDetails
import com.saqoula.tv.data.GameDetailsSource
import com.saqoula.tv.data.dayIn
import com.saqoula.tv.data.kickoffAt
import com.saqoula.tv.image.RemoteImage
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SoftWhite
import java.time.LocalDate
import java.time.ZoneId
import java.time.chrono.HijrahChronology
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter

/**
 * شاشة «كل المباريات» (0.18.0 ← 0.39.0).
 *
 * 0.39.0 — إعادة بناء بالكثافة اللي في فيديو المرجع (كوورة):
 *
 *  - فوق على اليمين: عنوان «كل المباريات» 14sp، وتحته التاريخ الميلادي والهجري 11sp
 *    (التاريخ الهجري من java.time.chrono.HijrahDate، ولو الجهاز ما قدرش يحسبه
 *    بيفضل الميلادي بس من غير أي رسالة خطأ).
 *  - شريط تبويبات زي المرجع بالظبط ([TabStrip]): «اليوم» · «الأمس» · «بكرة» · «الكل»
 *    · «الترتيب» · «الأهداف والاسيست» · «رجوع» — ارتفاع 30dp وخط 12sp، التبويب النشط
 *    إطاره ذهبي 2dp وخلفيته أفتح، والشريط LazyRow بيتزحلق بالريموت.
 *  - «اليوم/الأمس/بكرة» بتفلتر القائمة على تاريخ المباراة (بتوقيت الجهاز)، «الكل»
 *    بترجع القائمة كاملة، و«الترتيب» و«الأهداف والاسيست» بيفتحوا شاشاتهم، «رجوع»
 *    بيرجع للرئيسية.
 *  - كل صف مباراة ارتفاع 32dp ثابت: شعار الفريقين 16dp + اسم كل فريق 12sp +
 *    الوقت/النتيجة + القناة + الاستاد لو موجود — كله في سطرين بس (خط تاني 11sp).
 *    الصف نفسه بيتفوكس وبيفتح صفحة التفاصيل، وزرار التنبيه 30dp جنبه مش جواه.
 *  - التجميع بعناوين الدوريات («الدوري المصري»، «دوري روشن السعودي»…) وكل عنوان
 *    بارتفاع 22dp مع عدّاد المباريات.
 *
 * مصدر الصفوف: fixtures.json (كل المباريات) + matches.json (أندية المتابعة) بعد
 * إزالة التكرار بينهم. الملعب بييجي من game_details.json لما يكون متاح.
 */

private val MatchRowHeight = 32.dp
private val GroupRowHeight = 22.dp
private val BellWidth = 30.dp
private val TeamLogoSize = 16.dp
private val TeamNameSize = 12.sp
private val TeamNameLine = 15.sp
private val MetaSize = 11.sp
private val MetaLine = 13.sp
private val ScreenTitleSize = 14.sp
private val MiddleWidth = 58.dp

private val matchClockFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("h:mm a", matchLocale)
private val matchDayFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE d MMM", matchLocale)
private val gregorianFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMMM yyyy", matchLocale)
private val hijriFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMMM yyyy", matchLocale)
        .withChronology(HijrahChronology.INSTANCE)

/** تبويبات الفلترة الأربعة الأولى؛ الباقي أفعال (شاشة/رجوع). */
private const val DayFilterCount = 4
private const val TabIndexToday = 0
private const val TabIndexYesterday = 1
private const val TabIndexTomorrow = 2
private const val TabIndexAll = 3
private const val TabIndexStandings = 4
private const val TabIndexGoals = 5
private const val TabIndexBack = 6

private sealed interface MatchListRow {
    data class Group(val title: String, val count: Int) : MatchListRow
    data class Followed(val match: ClubMatch) : MatchListRow
    data class AnyFixture(val fixture: Fixture) : MatchListRow
}

private fun listRowKey(row: MatchListRow): String = when (row) {
    is MatchListRow.Group -> "group|${row.title}"
    is MatchListRow.Followed -> "match|${MatchAlerts.matchKey(row.match)}"
    is MatchListRow.AnyFixture -> MatchAlerts.fixtureKey(row.fixture)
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

    var filterIndex by rememberSaveable { mutableStateOf(TabIndexAll) }
    val ordered = remember(matches) { matches.sortedBy { matchOrder(it) } }
    var competitions by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var fixtures by remember { mutableStateOf<List<Fixture>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    var details by remember { mutableStateOf<Map<String, GameDetails>>(emptyMap()) }
    // مفتاح الصف اللي اختيار التنبيه بتاعه مفتوح — صف واحد بس في نفس الوقت.
    var pickerFor by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(matches) {
        val clubIds = matches.map { it.clubId }.filter { it.isNotBlank() }.distinct()
        if (clubIds.isEmpty()) return@LaunchedEffect
        val loaded = mutableMapOf<String, String>()
        for (clubId in clubIds) {
            val name = RemoteData.teamProfile(clubId)?.competition
            if (name != null) loaded[clubId] = name
        }
        if (loaded.isNotEmpty()) competitions = loaded
    }

    LaunchedEffect(attempt) {
        loading = true
        failed = false
        val loaded = RemoteData.fixtures()
        fixtures = loaded.orEmpty()
        failed = loaded.isNullOrEmpty()
        loading = false
    }

    // الملعب في الصف بييجي من game_details.json — قراءة واحدة عند فتح الشاشة.
    LaunchedEffect(Unit) {
        val loaded = GameDetailsSource.load()
        if (!loaded.isNullOrEmpty()) details = loaded
    }

    val zone = remember { ZoneId.systemDefault() }
    val today = LocalDate.now(zone)
    val rows = remember(filterIndex, ordered, fixtures, competitions, details) {
        buildRows(
            filterIndex = filterIndex,
            followed = ordered,
            fixtures = fixtures,
            competitions = competitions,
            details = details,
            zone = zone,
            today = today,
        )
    }

    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "كل المباريات",
                        color = Gold,
                        fontSize = ScreenTitleSize,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    Text(
                        text = headerDateLine(zone),
                        color = Muted,
                        fontSize = MetaSize,
                        lineHeight = MetaLine,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "${rows.count { it !is MatchListRow.Group }} مباراة",
                    color = Muted,
                    fontSize = MetaSize,
                    maxLines = 1,
                )
            }

            TabStrip(
                tabs = buildList {
                    add(TabItem("اليوم"))
                    add(TabItem("الأمس"))
                    add(TabItem("بكرة"))
                    add(TabItem("الكل"))
                    add(TabItem("الترتيب"))
                    add(TabItem("الأهداف والاسيست"))
                    add(TabItem("رجوع"))
                },
                selectedIndex = filterIndex,
                onSelect = { index ->
                    when (index) {
                        TabIndexToday -> filterIndex = TabIndexToday
                        TabIndexYesterday -> filterIndex = TabIndexYesterday
                        TabIndexTomorrow -> filterIndex = TabIndexTomorrow
                        TabIndexAll -> filterIndex = TabIndexAll
                        TabIndexStandings -> onOpenStandings()
                        TabIndexGoals -> onOpenGoals()
                        TabIndexBack -> onBack()
                    }
                },
            )

            when {
                loading && fixtures.isEmpty() -> Text(
                    text = "بنجيب كل المباريات…",
                    color = Muted,
                    fontSize = MetaSize,
                )

                failed && fixtures.isEmpty() -> ErrorPanelState(
                    title = "كل المباريات مش واصلة",
                    message = FriendlyError.noConnection(),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    onRetry = { attempt += 1 },
                )

                rows.isEmpty() -> Text(
                    text = emptyLabel(filterIndex),
                    color = SoftWhite,
                    fontSize = TeamNameSize,
                )

                else -> LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    contentPadding = PaddingValues(bottom = SaqoulaSpace.S4),
                ) {
                    itemsIndexed(
                        items = rows,
                        key = { index, row -> "$index|${listRowKey(row)}" },
                    ) { _, row ->
                        when (row) {
                            is MatchListRow.Group -> GroupHeader(row.title, row.count)

                            is MatchListRow.Followed -> MatchLineRow(
                                homeName = matchTeamName(row.match.home, row.match.homeNameAr),
                                awayName = matchTeamName(row.match.away, row.match.awayNameAr),
                                homeLogo = ClubDirectory.logoFor(row.match.homeNameAr, row.match.home),
                                awayLogo = ClubDirectory.logoFor(row.match.awayNameAr, row.match.away),
                                middle = matchScoreText(row.match),
                                middleColor = matchStatusColor(row.match),
                                meta = matchDateLine(row.match),
                                badge = if (isLiveMatch(row.match)) "مباشر" else null,
                                onOpen = { onOpenMatch(row.match) },
                            )

                            is MatchListRow.AnyFixture -> {
                                val fixture = row.fixture
                                val key = MatchAlerts.fixtureKey(fixture)
                                FixtureRow(
                                    fixture = fixture,
                                    zone = zone,
                                    today = today,
                                    details = fixture.gameId?.let { details[it] },
                                    meta = fixtureMeta(fixture, zone, today, fixture.gameId?.let { details[it] }),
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

@Composable
private fun GroupHeader(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(GroupRowHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        Text(
            text = title,
            color = Gold,
            fontSize = TeamNameSize,
            lineHeight = TeamNameLine,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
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

/**
 * صف واحد ارتفاعه 32dp بس: سطر أول فيه الشعارات والأسماء والنتيجة/الوقت، وسطر تاني
 * 11sp فيه اليوم والقناة والاستاد. محتوى الصف 28dp فاضل 4dp تنفّس، فمفيش أي تراكب.
 */
@Composable
private fun MatchLineRow(
    homeName: String,
    awayName: String,
    homeLogo: String?,
    awayLogo: String?,
    middle: String,
    middleColor: androidx.compose.ui.graphics.Color,
    meta: String,
    badge: String? = null,
    onOpen: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(MatchRowHeight)
            .focusLift(focused, cornerRadius = SaqoulaRadius.Xs)
            .pressBounce()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen() }
            .padding(horizontal = SaqoulaSpace.S8, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        RemoteImage(url = homeLogo, size = TeamLogoSize, letter = homeName.take(1))
        Text(
            text = homeName,
            color = SoftWhite,
            fontSize = TeamNameSize,
            lineHeight = TeamNameLine,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f, fill = false),
        )
        Text(
            text = middle,
            color = middleColor,
            fontSize = TeamNameSize,
            lineHeight = TeamNameLine,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(MiddleWidth),
        )
        Text(
            text = awayName,
            color = SoftWhite,
            fontSize = TeamNameSize,
            lineHeight = TeamNameLine,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Start,
            modifier = Modifier.weight(1f, fill = false),
        )
        RemoteImage(url = awayLogo, size = TeamLogoSize, letter = awayName.take(1))
        if (badge != null) {
            Text(
                text = badge,
                color = Live,
                fontSize = MetaSize,
                lineHeight = MetaLine,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun FixtureRow(
    fixture: Fixture,
    zone: ZoneId,
    today: LocalDate,
    details: GameDetails?,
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

    // الاختيار يفتح ← الفوكس على «15 دقيقة»، ويقفل ← الفوكس يرجع لزرار التنبيه.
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
        Row(
            modifier = Modifier.fillMaxWidth().height(MatchRowHeight),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(MatchRowHeight)
                    .focusLift(false, cornerRadius = SaqoulaRadius.Xs),
            ) {
                MatchLineRow(
                    homeName = homeName,
                    awayName = awayName,
                    homeLogo = ClubDirectory.logoFor(fixture.homeAr, fixture.home),
                    awayLogo = ClubDirectory.logoFor(fixture.awayAr, fixture.away),
                    middle = fixtureMiddle(fixture),
                    middleColor = if (isLiveFixture(fixture)) Live else Gold,
                    meta = meta,
                    onOpen = onOpen,
                )
            }
            BellChip(
                active = alert != null,
                modifier = Modifier.focusRequester(chipFocus),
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
                                channelLabel = fixture.channel,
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
            Text(
                text = message,
                color = if (notificationsOn) Muted else Live,
                fontSize = MetaSize,
                lineHeight = MetaLine,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // الاستاد لو موجود — بيظهر في سطر الصف التاني (fixtureMeta)، والسطر ده
        // للتوضيح بس لما مفيش استاد مسجل للمباراة.
        if (details == null) {
            Spacer(Modifier.height(0.dp))
        }
    }
}

@Composable
private fun BellChip(
    active: Boolean,
    modifier: Modifier = Modifier,
    onAction: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)
    Box(
        modifier = modifier
            .width(BellWidth)
            .height(MatchRowHeight)
            .focusLift(focused, cornerRadius = SaqoulaRadius.Xs)
            .pressBounce()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(1.dp, if (active || focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onAction() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "🔔",
            fontSize = MetaSize,
            color = if (active) Gold else Muted,
            maxLines = 1,
        )
    }
}

// ---------------------------------------------------------------------------
// بناء الصفوف: فلترة بالتاريخ، إزالة تكرار المتابعة مع كل المباريات، وتجميع
// بعناوين الدوريات (بالترتيب اللي بيظهر بيه أقرب موعد).
// ---------------------------------------------------------------------------

private fun buildRows(
    filterIndex: Int,
    followed: List<ClubMatch>,
    fixtures: List<Fixture>,
    competitions: Map<String, String>,
    details: Map<String, GameDetails>,
    zone: ZoneId,
    today: LocalDate,
): List<MatchListRow> {
    val target: LocalDate? = when (filterIndex) {
        TabIndexToday -> today
        TabIndexYesterday -> today.minusDays(1)
        TabIndexTomorrow -> today.plusDays(1)
        else -> null
    }

    val keptFixtures = fixtures.filter { fixture ->
        target == null || fixture.dayIn(zone) == target
    }

    val dedupeKeys = fixtures.map { fixture ->
        FixtureNames(
            home = nameKeys(fixture.home, fixture.homeAr),
            away = nameKeys(fixture.away, fixture.awayAr),
        )
    }

    val keptFollowed = followed.filter { match ->
        val date = matchDate(match, zone)
        val inFilter = target == null || date == target
        inFilter && !duplicated(match, dedupeKeys)
    }

    // مفاتيح الترتيب: وقت المباراة بالمللي، والمجهول آخر القائمة.
    val entries = mutableListOf<Triple<String, Long, MatchListRow>>()

    keptFixtures.forEach { fixture ->
        val title = fixtureCompetition(fixture)
        entries += Triple(title, fixtureOrder(fixture), MatchListRow.AnyFixture(fixture))
    }
    keptFollowed.forEach { match ->
        val title = competitions[match.clubId] ?: "أندية المتابعة"
        entries += Triple(title, matchOrder(match), MatchListRow.Followed(match))
    }

    val grouped = LinkedHashMap<String, MutableList<Pair<Long, MatchListRow>>>()
    entries.forEach { (title, order, row) ->
        grouped.getOrPut(title) { mutableListOf() } += order to row
    }

    val rows = mutableListOf<MatchListRow>()
    grouped.entries
        .sortedBy { entry -> entry.value.minOfOrNull { it.first } ?: Long.MAX_VALUE }
        .forEach { entry ->
            rows += MatchListRow.Group(entry.key, entry.value.size)
            entry.value
                .sortedBy { it.first }
                .forEach { sorted -> rows += sorted.second }
        }
    return rows
}

private class FixtureNames(val home: Set<String>, val away: Set<String>)

private fun nameKeys(vararg names: String?): Set<String> = names
    .mapNotNull { it?.trim()?.lowercase()?.takeUnless { key -> key.isBlank() } }
    .toSet()

/** مباراة المتابعة بتتشال لو نفس اليوم ونفس الفريقين موجودين في جدول كل المباريات. */
private fun duplicated(match: ClubMatch, fixtures: List<FixtureNames>): Boolean {
    val home = nameKeys(match.home, match.homeNameAr)
    val away = nameKeys(match.away, match.awayNameAr)
    if (home.isEmpty() || away.isEmpty()) return false
    return fixtures.any { names ->
        names.home.any { it in home } && names.away.any { it in away }
    }
}

private fun matchDate(match: ClubMatch, zone: ZoneId): LocalDate? = match.kickoff?.let { raw ->
    runCatching { java.time.OffsetDateTime.parse(raw).atZoneSameInstant(zone).toLocalDate() }
        .getOrNull()
}

private fun fixtureOrder(fixture: Fixture): Long =
    fixture.kickoffAt()?.toInstant()?.toEpochMilli() ?: Long.MAX_VALUE

private fun emptyLabel(filterIndex: Int): String = when (filterIndex) {
    TabIndexToday -> "مفيش مباريات النهاردة"
    TabIndexYesterday -> "مفيش مباريات امبارح"
    TabIndexTomorrow -> "مفيش مباريات بكرة"
    else -> "مفيش مباريات متاحة دلوقتي"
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

private fun fixtureMiddle(fixture: Fixture): String {
    val home = fixture.homeScore
    val away = fixture.awayScore
    if (home != null && away != null) return "$home - $away"
    val kickoff = fixture.kickoffAt()
    if (kickoff != null) return matchClockFormat.format(kickoff)
    return "—"
}

private fun kickoffLabel(fixture: Fixture, zone: ZoneId, today: LocalDate): String {
    val kickoff = fixture.kickoffAt() ?: return "الموعد مش معروف"
    val date = kickoff.atZoneSameInstant(zone).toLocalDate()
    val time = matchClockFormat.format(kickoff)
    return when (date) {
        today -> "اليوم $time"
        today.minusDays(1) -> "امبارح $time"
        today.plusDays(1) -> "بكرة $time"
        else -> "${matchDayFormat.format(date)} $time"
    }
}

/** سطر الصف التاني: الحالة/الوقت • القناة • الاستاد. */
private fun fixtureMeta(
    fixture: Fixture,
    zone: ZoneId,
    today: LocalDate,
    details: GameDetails?,
): String {
    val parts = mutableListOf<String>()
    parts += if (isLiveFixture(fixture)) "مباشر" else kickoffLabel(fixture, zone, today)
    parts += fixture.channel?.trim()?.takeUnless { it.isBlank() } ?: "القناة لم تُعلن"
    details?.venueLabel?.let { parts += it }
    return parts.joinToString(" • ")
}

private fun isLiveFixture(fixture: Fixture): Boolean =
    fixture.status == "live" || fixture.status == "halftime"
