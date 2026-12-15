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
import androidx.tv.material3.Text
import com.saqoula.tv.alerts.MatchAlerts
import com.saqoula.tv.alerts.SaqoulaNotifications
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.Fixture
import com.saqoula.tv.data.dayIn
import com.saqoula.tv.data.kickoffAt
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val dayHeaderFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE d MMMM", matchLocale)
private val fixtureTimeFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("h:mm a", matchLocale)

/** صف في القايمة: عنوان يوم، أو مباراة متابعة، أو مباراة من كل المباريات. */
private sealed interface MatchListRow {
    data class Day(val label: String) : MatchListRow
    data class Followed(val match: ClubMatch) : MatchListRow
    data class AnyMatch(val fixture: Fixture) : MatchListRow
}

/** مفتاح ثابت لكل صف عشان الفوكس ما يتلخبطش لما صف يفتح اختيار التنبيه. */
private fun rowKey(row: MatchListRow): String = when (row) {
    is MatchListRow.Day -> "day|${row.label}"
    is MatchListRow.Followed -> "match|${MatchAlerts.matchKey(row.match)}"
    is MatchListRow.AnyMatch -> MatchAlerts.fixtureKey(row.fixture)
}

/**
 * شاشة «كل المباريات» بتبويبين (من 0.18.0):
 *
 *  - «المتابَعين»: مباريات الأندية التلاتة من matches.json (زي الأول، وبتفتح التفاصيل).
 *  - «كل المباريات»: fixtures.json — كل مباريات اليوم والـ7 أيام الجاية من 5 بطولات.
 *
 * التجميع بعنوان يوم في التبويبين («النهاردة»، «بكرة»، وبعد كده اسم اليوم).
 * LazyColumn واحد رأسي لكل تبويب — أخف على جهاز 1 جيجا من صف أفقي طويل.
 *
 * 0.24.0: لو fixtures.json ناقص أو مفيش نت، التبويب بيعرض ErrorPanelState بنفس
 * شكل باقي الشاشات وزرار «حاول تاني» اللي بيعيد التحميل فعلًا.
 *
 * 0.29.0: كل صف في تبويب «كل المباريات» بقى فيه:
 *  - القناة الناقلة كسطر صغير (أو «القناة لم تُعلن» بلون خفيف لو لسه مش معلنة)،
 *    وشارة «مباشر» بنبض لما الحالة live.
 *  - زرار «🔔 ذكّرني» بيفتح اختيار 15 / 30 / 60 دقيقة ويستعمل MatchAlerts.
 *  - الصف نفسه بيتفتح بالريموت على صفحة تفاصيل المباراة (FixtureDetailsScreen)،
 *    والزرار جواه عنصر فوكس منفصل فالتنقل بيمشي: الصف ← الزرار ← أزرار المدة.
 *
 * 0.30.0 — بوري «الخط بيتقطع تحت حافة الكارت» من السكرين شوت:
 *  - الصف بقى مضغوط ومحسوب: هوامش رأسية 8dp + مسافة 4dp بين السطور، وارتفاع
 *    الكارت الكلي ≈ 93dp على الخط العادي و≈107dp مع fontScale 1.15 — تحت سقف
 *    120dp اللي طلبه، فالاسمين والقناة والتاريخ كاملين على 720dp من غير قص.
 *  - كل سطر في الكارت maxLines = 1 مع ellipsis (الاسمين والقناة والبطولة)،
 *    فمهما طول الاسم مفيش سطر بيتنزل تحت الحافة.
 *  - contentPadding سفلي 8dp للـLazyColumn عشان آخر كارت ما يلزقش في حافة الشاشة.
 *
 * الارتفاع الثابت للشاشة 141dp (هوامش 24 + هيدر 64 + فاصل 12 + تبويبات 41) والباقي
 * 579dp للـLazyColumn — التفاصيل في docs/SAFE-HEIGHT.md.
 *
 * 0.35.0: التبويبات بقيت 36dp وخطها 16sp (كانت 20sp) — التصغير الشامل.
 */
@Composable
fun MatchesScreen(
    matches: List<ClubMatch>,
    onOpenMatch: (ClubMatch) -> Unit,
    onOpenFixture: (Fixture) -> Unit = {},
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    var tab by rememberSaveable { mutableStateOf(0) }
    val ordered = remember(matches) { matches.sortedBy { matchOrder(it) } }
    var competitions by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var fixtures by remember { mutableStateOf<List<Fixture>>(emptyList()) }
    var fixturesLoading by remember { mutableStateOf(false) }
    var fixturesFailed by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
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

    // كل المباريات: ملف واحد بيتقرأ مرة واحدة عند فتح الشاشة (على IO جوه RemoteData).
    LaunchedEffect(attempt) {
        fixturesLoading = true
        fixturesFailed = false
        val loaded = RemoteData.fixtures()
        fixtures = loaded.orEmpty()
        fixturesFailed = loaded.isNullOrEmpty()
        fixturesLoading = false
    }

    val zone = remember { ZoneId.systemDefault() }
    val today = LocalDate.now()
    val rows = remember(tab, ordered, fixtures, today) {
        if (tab == 0) followedRows(ordered, zone, today) else fixtureRows(fixtures, zone, today)
    }
    val total = if (tab == 0) ordered.size else fixtures.size

    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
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
                        fontSize = SaqoulaType.title,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "$total مباراة • مرتبة من الأقرب",
                        color = Muted,
                        fontSize = SaqoulaType.caption,
                    )
                }
                Text(
                    text = "اضغط على أي مباراة تفتح تفاصيلها، و🔔 في الصف بيظبط تنبيه",
                    color = Muted,
                    fontSize = SaqoulaType.caption,
                )
            }

            Spacer(Modifier.height(SaqoulaSpace.S8))

            Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
                TabButton(
                    title = "المتابَعين",
                    count = ordered.size,
                    selected = tab == 0,
                    onSelect = { tab = 0 },
                )
                TabButton(
                    title = "كل المباريات",
                    count = fixtures.size,
                    selected = tab == 1,
                    onSelect = { tab = 1 },
                )
            }

            Spacer(Modifier.height(SaqoulaSpace.S8))

            when {
                tab == 1 && fixturesFailed -> ErrorPanelState(
                    title = "كل المباريات مش واصلة",
                    message = FriendlyError.noConnection(),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    onRetry = { attempt += 1 },
                )

                tab == 1 && fixturesLoading && fixtures.isEmpty() -> Text(
                    text = "بنجيب كل المباريات…",
                    color = Muted,
                    fontSize = SaqoulaType.body,
                )

                rows.isEmpty() -> Text(
                    text = if (tab == 0) "مفيش مباريات متابعة دلوقتي" else "مفيش مباريات متاحة دلوقتي",
                    color = SoftWhite,
                    fontSize = SaqoulaType.body,
                )

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                        contentPadding = PaddingValues(bottom = SaqoulaSpace.S8),
                    ) {
                        itemsIndexed(
                            items = rows,
                            key = { index, row -> "$index|${rowKey(row)}" },
                        ) { index, row ->
                            when (row) {
                                is MatchListRow.Day -> DayHeader(row.label)
                                is MatchListRow.Followed -> MatchRow(
                                    match = row.match,
                                    competition = competitions[row.match.clubId],
                                    index = index,
                                    onOpen = onOpenMatch,
                                    modifier = Modifier.fillMaxWidth(),
                                )

                                is MatchListRow.AnyMatch -> {
                                    val key = MatchAlerts.fixtureKey(row.fixture)
                                    FixtureRow(
                                        fixture = row.fixture,
                                        index = index,
                                        pickerOpen = pickerFor == key,
                                        onTogglePicker = {
                                            pickerFor = if (pickerFor == key) null else key
                                        },
                                        onOpen = { onOpenFixture(row.fixture) },
                                        modifier = Modifier.fillMaxWidth(),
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

/** 0.35.0: تبويب المباريات ارتفاعه 36dp وخطه 16sp (كان 20sp وارتفاعه من البادينج). */
private val TabHeight = 36.dp

@Composable
private fun TabButton(title: String, count: Int, selected: Boolean, onSelect: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Pill)
    Row(
        modifier = Modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.Pill)
            .pressBounce()
            .background(if (selected) Gold.copy(alpha = 0.20f) else CardNavy, shape)
            .height(TabHeight)
            .border(1.dp, if (focused || selected) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onSelect() }
            .padding(horizontal = SaqoulaSpace.S12),
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = if (selected) Gold else SoftWhite,
            fontSize = SaqoulaType.caption,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
        )
        Text(text = "$count", color = Muted, fontSize = SaqoulaType.caption, maxLines = 1)
    }
}

@Composable
private fun DayHeader(label: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = SaqoulaSpace.S8, bottom = SaqoulaSpace.S4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Text(
            text = label,
            color = Gold,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Box(modifier = Modifier.weight(1f).height(1.dp).background(Line))
    }
}

private fun dayLabel(date: LocalDate?, today: LocalDate): String = when {
    date == null -> "المواعيد لسه مش معروفة"
    date == today -> "النهاردة"
    date == today.plusDays(1) -> "بكرة"
    date == today.minusDays(1) -> "امبارح"
    else -> dayHeaderFormat.format(date)
}

private fun followedRows(
    matches: List<ClubMatch>,
    zone: ZoneId,
    today: LocalDate,
): List<MatchListRow> {
    val rows = mutableListOf<MatchListRow>()
    var current: LocalDate? = null
    var first = true
    matches.forEach { match ->
        val date = match.kickoff?.let {
            runCatching { OffsetDateTime.parse(it).atZoneSameInstant(zone).toLocalDate() }.getOrNull()
        }
        if (first || date != current) {
            rows += MatchListRow.Day(dayLabel(date, today))
            current = date
            first = false
        }
        rows += MatchListRow.Followed(match)
    }
    return rows
}

private fun fixtureRows(
    fixtures: List<Fixture>,
    zone: ZoneId,
    today: LocalDate,
): List<MatchListRow> {
    val ordered = fixtures.sortedBy {
        it.kickoffAt()?.toInstant()?.toEpochMilli() ?: Long.MAX_VALUE
    }
    val rows = mutableListOf<MatchListRow>()
    var current: LocalDate? = null
    var first = true
    ordered.forEach { fixture ->
        val date = fixture.dayIn(zone)
        if (first || date != current) {
            rows += MatchListRow.Day(dayLabel(date, today))
            current = date
            first = false
        }
        rows += MatchListRow.AnyMatch(fixture)
    }
    return rows
}

private fun fixtureCompetition(fixture: Fixture): String =
    fixture.competitionAr ?: fixture.competition ?: "بطولة"

private fun fixtureTeamName(name: String, arabic: String?): String {
    val translated = arabic?.trim().orEmpty()
    if (translated.isNotBlank()) return translated
    return name.trim().ifBlank { "لم يُعلن" }
}

private fun fixtureMiddle(fixture: Fixture): String {
    val home = fixture.homeScore
    val away = fixture.awayScore
    if (home != null && away != null) return "$home - $away"
    val kickoff = fixture.kickoffAt()
    if (kickoff != null) return fixtureTimeFormat.format(kickoff)
    return "—"
}

private fun fixtureStatusLabel(fixture: Fixture): String = when (fixture.status) {
    "live", "halftime" -> "مباشر"
    "finished" -> "انتهت"
    "delayed" -> "متأجلة"
    else -> "قادمة"
}

private fun isLiveFixture(fixture: Fixture): Boolean =
    fixture.status == "live" || fixture.status == "halftime"
