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

/**
 * صف مباراة في تبويب «كل المباريات»: الكارت نفسه هو اللي بياخد الفوكس وبيفتح صفحة
 * التفاصيل، وزرار «🔔 ذكّرني» عنصر فوكس مستقل **جنب** الكارت مش جواه — أي عنصر
 * فوكس جوه عنصر فوكس تاني مش بيوصله الريموت، فالزرار هنا شريك للكارت واليمين/الشمال
 * بينقل بينهم على طول، والدوسة بتفتح اختيار 15 / 30 / 60 دقيقة.
 *
 * 0.30.0: المسافات جوّا الكارت اتضغطت (8dp هوامش + 4dp بين السطور) وكل سطر
 * maxLines=1، فسطر القناة مايتقطعش تحت حافة الكارت، والارتفاع الكلي تحـت 120dp.
 */
@Composable
private fun FixtureRow(
    fixture: Fixture,
    index: Int,
    pickerOpen: Boolean,
    onTogglePicker: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    val live = isLiveFixture(fixture)
    val statusColor = when {
        live -> Live
        fixture.status == "finished" || fixture.status == "delayed" -> Muted
        else -> Gold
    }
    val alertKey = remember(fixture) { MatchAlerts.fixtureKey(fixture) }
    val homeName = fixtureTeamName(fixture.home, fixture.homeAr)
    val awayName = fixtureTeamName(fixture.away, fixture.awayAr)
    var focused by remember { mutableStateOf(false) }
    var version by remember(alertKey) { mutableStateOf(0) }
    var note by remember(alertKey) { mutableStateOf<String?>(null) }
    val alert = remember(version, alertKey) { MatchAlerts.findByKey(context, alertKey) }
    val notificationsOn = remember { SaqoulaNotifications.canPost(context) }
    val chipFocus = remember(alertKey) { FocusRequester() }
    val firstOption = remember(alertKey) { FocusRequester() }
    var wasOpen by remember(alertKey) { mutableStateOf(false) }

    // الاختيار يفتح → الفوكس على «15 دقيقة»، ويقفل → الفوكس يرجع لزرار التنبيه.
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

    Column(
        modifier = modifier.entranceStagger(index),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .focusLift(focused, cornerRadius = SaqoulaRadius.M)
                    .pressBounce()
                    .background(if (focused) CardNavyHigh else CardNavy, shape)
                    .border(1.dp, if (focused) Gold else Line, shape)
                    .onFocusChanged { focused = it.isFocused }
                    .clickable { onOpen() }
                    .padding(horizontal = SaqoulaSpace.S16, vertical = SaqoulaSpace.S8),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = fixtureCompetition(fixture),
                        color = Muted,
                        fontSize = SaqoulaType.caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Row(
                        modifier = Modifier
                            .background(
                                statusColor.copy(alpha = 0.18f),
                                RoundedCornerShape(SaqoulaRadius.Xs),
                            )
                            .padding(horizontal = SaqoulaSpace.S12, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                    ) {
                        if (live) PulseDot(dotSize = 8.dp)
                        Text(
                            text = fixtureStatusLabel(fixture),
                            color = statusColor,
                            fontSize = SaqoulaType.caption,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = homeName,
                        color = SoftWhite,
                        fontSize = SaqoulaType.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Start,
                    )
                    Text(
                        text = fixtureMiddle(fixture),
                        color = Gold,
                        fontSize = SaqoulaType.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = SaqoulaSpace.S12),
                    )
                    Text(
                        text = awayName,
                        color = SoftWhite,
                        fontSize = SaqoulaType.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.End,
                    )
                }

                Text(
                    text = fixture.channel ?: "القناة لم تُعلن",
                    color = if (fixture.channel == null) Muted.copy(alpha = 0.7f) else SoftWhite,
                    fontSize = SaqoulaType.caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            ChipButton(
                label = alert?.let { "🔔 قبل ${it.minutesBefore} دقيقة" } ?: "🔔 ذكّرني",
                selected = alert != null,
                modifier = Modifier.focusRequester(chipFocus),
                onAction = onTogglePicker,
            )
        }

        if (pickerOpen) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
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
                        label = "\u0625\u0644\u063A\u0627\u0621 \u0627\u0644\u062A\u0646\u0628\u064A\u0647",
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
                fontSize = SaqoulaType.caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MatchRow(
    match: ClubMatch,
    competition: String?,
    index: Int,
    onOpen: (ClubMatch) -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    val statusColor = matchStatusColor(match)

    Column(
        modifier = modifier
            .entranceStagger(index)
            .focusLift(focused, cornerRadius = SaqoulaRadius.M)
            .pressBounce()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen(match) }
            .padding(horizontal = SaqoulaSpace.S16, vertical = SaqoulaSpace.S8),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = competition ?: "البطولة لسه مش معروفة",
                color = Muted,
                fontSize = SaqoulaType.caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(
                modifier = Modifier
                    .background(statusColor.copy(alpha = 0.18f), RoundedCornerShape(SaqoulaRadius.Xs))
                    .padding(horizontal = SaqoulaSpace.S12, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            ) {
                if (isLiveMatch(match)) PulseDot(dotSize = 8.dp)
                Text(
                    text = matchStatusLabel(match),
                    color = statusColor,
                    fontSize = SaqoulaType.caption,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = matchTeamName(match.home, match.homeNameAr),
                color = SoftWhite,
                fontSize = SaqoulaType.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Start,
            )
            Text(
                text = matchScoreText(match),
                color = Gold,
                fontSize = SaqoulaType.bodyLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = SaqoulaSpace.S12),
            )
            Text(
                text = matchTeamName(match.away, match.awayNameAr),
                color = SoftWhite,
                fontSize = SaqoulaType.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End,
            )
        }

        Text(
            text = matchDateLine(match),
            color = Muted,
            fontSize = SaqoulaType.caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
