package com.saqoula.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.ClubDirectory
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.Fixture
import com.saqoula.tv.data.GameDetails
import com.saqoula.tv.data.MatchGoal
import com.saqoula.tv.data.PlatformCatalog
import com.saqoula.tv.data.fetchedAtMillis
import com.saqoula.tv.data.kickoffAt
import com.saqoula.tv.data.parseGameTimeSeconds
import com.saqoula.tv.image.RemoteImage
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SoftWhite
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

/**
 * 0.42.0 — كارت المباراة زي صورة المرجع: صف عريض 112dp فيه 3 أقسام أفقية
 * من اليمين للشمال:
 *
 *   1) يمين: شعار 28dp + اسم الفريق 14sp، وتحتهم أهدافه: صورة اللاعب 18dp +
 *      الاسم 10sp + الدقيقة «63’»، 3 لاعيبة كحد أقصى (والباقي «+N» على آخر سطر).
 *   2) وسط: كلمة خفيفة («النهاية» / «مباشر 67:23’» / العدّاد التنازلي)، ومربع
 *      النتيجة «0 - 1» بخط 20sp ذهبي، وتحته الفريق التاني وأهدافه بنفس الشكل.
 *   3) شمال: كارت معلومات بخلفية #141C2E وحدود 1dp وحشو 6dp، 5 أسطر 10sp
 *      بالترتيب: المعلّق 🎙 · القناة 📺 · المنصة 📱 · الاستاد 🏟 · القمر والتردد 📡.
 *      أي حقل ناقص بيتشال خالص (مفيش «—» ولا «غير معروف»)، وحجم الصف ما بيتغيرش.
 *
 * خلفية الصف #0E1626، والنشط أفتح بإطار ذهبي 2dp، وفاصل 1dp بين الصفوف.
 * مفيش ellipsis ولا سطر بيتقص: كل سطر maxLines=1، والخط بيصغر لوحده.
 */
internal val MatchRowHeightDp = 112.dp

private val TeamLogoSize = 28.dp
private val TeamLogoSmall = 18.dp
private val GoalAvatarSize = 18.dp
private val GoalRowHeight = 18.dp
private val GoalLineHeight = 18.sp
private val InfoCardWidth = 250.dp
private val NameSize = 14.sp
private val GoalSize = 10.sp
private val InfoSize = 10.sp
private const val MaxGoalsPerTeam = 3
private const val DayMillis = 24L * 60L * 60L * 1000L

private val RowBackground = Color(0xFF0E1626)
private val InfoCardBackground = Color(0xFF141C2E)

private val rowClockFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("h:mm a", matchLocale)
private val rowDayFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM", matchLocale)

/** هدف واحد جاهز للعرض: اسم عربي + دقيقة + صورة. */
internal data class GoalChip(
    val name: String,
    val minute: Int?,
    val image: String?,
)

/** بيانات الكارت كاملة، محسوبة قبل الرسم (الدقيقة الحية بتتحدث كل ثانية). */
internal data class MatchRowData(
    val homeName: String,
    val awayName: String,
    val homeLogo: String?,
    val awayLogo: String?,
    val score: String,
    val status: String,
    val statusColor: Color,
    val homeGoals: List<GoalChip>,
    val awayGoals: List<GoalChip>,
    val homeExtra: Int,
    val awayExtra: Int,
    val commentator: String?,
    val channel: String?,
    val platform: String?,
    val stadium: String?,
    val satellite: String?,
    val timeLabel: String,
)

// ------------------------------------------------------------------
// الكارت
// ------------------------------------------------------------------

@Composable
internal fun MatchRowCard(
    data: MatchRowData,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(MatchRowHeightDp)
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .background(if (focused) CardNavyHigh else RowBackground, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen() }
            .padding(horizontal = SaqoulaSpace.S8),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        // ── يمين: الفريق الأول وأهدافه
        TeamBlock(
            name = data.homeName,
            logo = data.homeLogo,
            goals = data.homeGoals,
            extra = data.homeExtra,
            modifier = Modifier.weight(1.15f),
        )

        // ── وسط: الحالة + مربع النتيجة + الفريق التاني وأهدافه
        Column(
            modifier = Modifier.weight(0.95f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = data.status,
                color = data.statusColor,
                fontSize = GoalSize,
                lineHeight = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = data.score,
                color = Gold,
                fontSize = 20.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .background(CardNavyHigh, RoundedCornerShape(SaqoulaRadius.Xs))
                    .border(1.dp, Gold.copy(alpha = 0.45f), RoundedCornerShape(SaqoulaRadius.Xs))
                    .padding(horizontal = 16.dp),
            )
            Row(
                modifier = Modifier.padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
            ) {
                RemoteImage(url = data.awayLogo, size = TeamLogoSmall, letter = data.awayName.take(1))
                Text(
                    text = data.awayName,
                    color = SoftWhite,
                    fontSize = NameSize,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            GoalList(goals = data.awayGoals, extra = data.awayExtra)
        }

        // ── شمال: كارت المعلومات
        InfoCard(
            commentator = data.commentator,
            channel = data.channel,
            platform = data.platform,
            stadium = data.stadium,
            satellite = data.satellite,
        )
    }
}

/** بلوك فريق: الشعار والاسم فوق، وأهدافه تحتهم (3 كحد أقصى). */
@Composable
private fun TeamBlock(
    name: String,
    logo: String?,
    goals: List<GoalChip>,
    extra: Int,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            RemoteImage(url = logo, size = TeamLogoSize, letter = name.take(1))
            Text(
                text = name,
                color = SoftWhite,
                fontSize = NameSize,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
        GoalList(goals = goals, extra = extra, modifier = Modifier.padding(top = 4.dp))
    }
}

/** عمود أهداف فريق: صورة 18dp + الاسم 10sp + الدقيقة «63’»، و«+N» على الآخر. */
@Composable
private fun GoalList(
    goals: List<GoalChip>,
    extra: Int,
    modifier: Modifier = Modifier,
) {
    if (goals.isEmpty() && extra == 0) return
    Column(modifier = modifier) {
        goals.forEachIndexed { index, chip ->
            Row(
                modifier = Modifier.height(GoalRowHeight),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                RemoteImage(url = chip.image, size = GoalAvatarSize, letter = chip.name)
                val tail = if (index == goals.lastIndex && extra > 0) "  +" + extra else ""
                val label = if (chip.minute != null) {
                    chip.name + " (" + chip.minute + "’)" + tail
                } else {
                    chip.name + tail
                }
                Text(
                    text = label,
                    color = SoftWhite,
                    fontSize = GoalSize,
                    lineHeight = GoalLineHeight,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/** كارت المعلومات: المعلّق والقناة والمنصة والاستاد والقمر/التردد — 10sp. */
@Composable
private fun InfoCard(
    commentator: String?,
    channel: String?,
    platform: String?,
    stadium: String?,
    satellite: String?,
) {
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)
    Column(
        modifier = Modifier
            .width(InfoCardWidth)
            .background(InfoCardBackground, shape)
            .border(1.dp, Line, shape)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        InfoLine(icon = "🎙", value = commentator)
        InfoLine(icon = "📺", value = channel)
        InfoLine(icon = "📱", value = platform)
        InfoLine(icon = "🏟", value = stadium)
        InfoLine(icon = "📡", value = satellite)
    }
}

/** سطر واحد مضغوط 10sp؛ الحقل الناقص بيتشال خالص من الكارت. */
@Composable
private fun InfoLine(icon: String, value: String?) {
    val shown = value?.trim().orEmpty()
    if (shown.isBlank()) return
    Text(
        text = icon + " " + shown,
        color = Muted,
        fontSize = InfoSize,
        lineHeight = 15.sp,
        maxLines = 1,
        softWrap = false,
    )
}

// ------------------------------------------------------------------
// حساب بيانات الكارت
// ------------------------------------------------------------------

@Composable
internal fun rememberFixtureRowData(
    fixture: Fixture,
    details: GameDetails?,
    loadedAtMs: Long,
): MatchRowData {
    val live = fixture.status == "live"
    val halftime = fixture.status == "halftime"
    val finished = fixture.status == "finished"
    val kickoffMs = fixture.kickoffAt()?.toInstant()?.toEpochMilli()
    val soon = !live && !halftime && !finished &&
        kickoffMs != null && kickoffMs > System.currentTimeMillis()
    val nowMs = rememberNowMillis(
        live || soon,
        fixture.gameId,
        fixture.status,
        fixture.gameTime,
        fixture.kickoff,
    )

    val status: String
    val statusColor: Color
    when {
        halftime -> {
            status = "بين الشوطين"
            statusColor = Live
        }

        live -> {
            val base = parseGameTimeSeconds(fixture.gameTime)
            status = if (base == null) {
                "مباشر"
            } else {
                val stamp = fetchedAtMillis(fixture.fetchedAt)
                    ?.takeIf { it > 0L && it <= nowMs }
                    ?: loadedAtMs
                "مباشر " + formatLiveClock(base + secondsBetween(stamp, nowMs))
            }
            statusColor = Live
        }

        finished -> {
            status = "النهاية"
            statusColor = Muted
        }

        else -> {
            val left = kickoffMs?.let { it - nowMs }
            status = if (left != null && left in 1 until DayMillis) {
                "⏰ " + formatCountdown(left)
            } else {
                kickoffLabel(fixture.kickoff)
            }
            statusColor = Gold
        }
    }

    val context = LocalContext.current
    val platformLabel = remember(fixture.channel, fixture.platformAr) {
        fixture.platformAr?.trim()?.takeUnless { it.isBlank() }
            ?: PlatformCatalog.platformForChannel(
                platforms = PlatformCatalog.load(context),
                channel = fixture.channel,
            )?.let { "منصة " + it.nameAr }
    }

    val homeGoals = fixtureSideChips(fixture, details, home = true)
    val awayGoals = fixtureSideChips(fixture, details, home = false)

    return MatchRowData(
        homeName = matchTeamName(fixture.home, fixture.homeAr),
        awayName = matchTeamName(fixture.away, fixture.awayAr),
        homeLogo = ClubDirectory.logoFor(fixture.homeAr, fixture.home),
        awayLogo = ClubDirectory.logoFor(fixture.awayAr, fixture.away),
        score = scoreLabel(fixture.homeScore, fixture.awayScore),
        status = status,
        statusColor = statusColor,
        homeGoals = homeGoals.take(MaxGoalsPerTeam),
        awayGoals = awayGoals.take(MaxGoalsPerTeam),
        homeExtra = (homeGoals.size - MaxGoalsPerTeam).coerceAtLeast(0),
        awayExtra = (awayGoals.size - MaxGoalsPerTeam).coerceAtLeast(0),
        commentator = fixture.commentator,
        channel = fixture.channel,
        platform = platformLabel,
        stadium = details?.venueLabel ?: fixture.venue,
        satellite = satellitesCompact(fixture.satellites),
        timeLabel = kickoffClock(fixture.kickoff),
    )
}

@Composable
internal fun rememberFollowedRowData(match: ClubMatch, loadedAtMs: Long): MatchRowData {
    val live = isLiveMatch(match)
    val halftime = match.status == "halftime"
    val finished = match.status == "finished"
    val kickoffMs = kickoffMillis(match.kickoff)
    val soon = !live && !halftime && !finished &&
        kickoffMs != null && kickoffMs > System.currentTimeMillis()
    val nowMs = rememberNowMillis(
        live || soon,
        match.home,
        match.away,
        match.status,
        match.minute,
        match.kickoff,
    )

    val status: String
    val statusColor: Color
    when {
        halftime -> {
            status = "بين الشوطين"
            statusColor = Live
        }

        live -> {
            val minute = match.minute
            status = if (minute != null) {
                "مباشر " + formatLiveClock(minute * 60 + secondsBetween(loadedAtMs, nowMs))
            } else {
                "مباشر"
            }
            statusColor = Live
        }

        finished -> {
            status = "النهاية"
            statusColor = Muted
        }

        else -> {
            val left = kickoffMs?.let { it - nowMs }
            status = if (left != null && left in 1 until DayMillis) {
                "⏰ " + formatCountdown(left)
            } else {
                kickoffLabel(match.kickoff)
            }
            statusColor = Gold
        }
    }

    val channel = match.channels.firstOrNull()
    val context = LocalContext.current
    val platformLabel = remember(channel?.name) {
        PlatformCatalog.platformForChannel(
            platforms = PlatformCatalog.load(context),
            channel = channel?.name,
        )?.let { "منصة " + it.nameAr }
    }
    val homeGoals = sideChips(match.goals, match.scorersHome, home = true)
    val awayGoals = sideChips(match.goals, match.scorersAway, home = false)

    return MatchRowData(
        homeName = matchTeamName(match.home, match.homeNameAr),
        awayName = matchTeamName(match.away, match.awayNameAr),
        homeLogo = ClubDirectory.logoFor(match.homeNameAr, match.home),
        awayLogo = ClubDirectory.logoFor(match.awayNameAr, match.away),
        score = scoreLabel(match.homeScore, match.awayScore),
        status = status,
        statusColor = statusColor,
        homeGoals = homeGoals.take(MaxGoalsPerTeam),
        awayGoals = awayGoals.take(MaxGoalsPerTeam),
        homeExtra = (homeGoals.size - MaxGoalsPerTeam).coerceAtLeast(0),
        awayExtra = (awayGoals.size - MaxGoalsPerTeam).coerceAtLeast(0),
        commentator = channel?.commentator,
        channel = channel?.name,
        platform = platformLabel,
        stadium = match.venue,
        satellite = null,
        timeLabel = kickoffClock(match.kickoff),
    )
}

/** أهداف فريق من مباراة متابعة: goals الأول، وبعدها أسماء الهدافين. */
private fun sideChips(
    goals: List<MatchGoal>,
    names: List<String>,
    home: Boolean,
): List<GoalChip> {
    val fromGoals = goals
        .filter { it.home == home }
        .sortedBy { it.minute ?: Int.MAX_VALUE }
        .map { GoalChip(it.player, it.minute, it.image) }
    if (fromGoals.isNotEmpty()) return fromGoals
    return names.map { it.trim() }.filter { it.isNotBlank() }.map { GoalChip(it, null, null) }
}

/** أهداف فريق من ملف المباريات: game_details الأول (فيه صور اللاعبين)، وبعده fixtures. */
private fun fixtureSideChips(
    fixture: Fixture,
    details: GameDetails?,
    home: Boolean,
): List<GoalChip> {
    val side = if (home) "home" else "away"
    val fromDetails = details?.goals
        .orEmpty()
        .filter { it.side.trim().lowercase() == side }
        .sortedBy { it.minute ?: Int.MAX_VALUE }
        .map { GoalChip(it.displayName, it.minute, it.playerImage) }
        .filter { it.name.isNotBlank() && it.name != "—" }
    if (fromDetails.isNotEmpty()) return fromDetails

    val fromFixture = fixture.goals
        .filter { it.home == home }
        .sortedBy { it.minute ?: Int.MAX_VALUE }
        .map { GoalChip(it.player, it.minute, it.image) }
    if (fromFixture.isNotEmpty()) return fromFixture

    val names = if (home) fixture.scorersHome else fixture.scorersAway
    return names.map { it.trim() }.filter { it.isNotBlank() }.map { GoalChip(it, null, null) }
}

private fun scoreLabel(home: Int?, away: Int?): String =
    if (home != null && away != null) "$home - $away" else "×"

// ------------------------------------------------------------------
// أدوات الوقت (الدقيقة الحية والعدّاد التنازلي)
// ------------------------------------------------------------------

/**
 * تايمر ثانية واحدة بيتوقف لوحده: للمباريات الجارية أو اللي بتبدأ في أقل من
 * 24 ساعة بس، وبيتقفل مع الشاشة (LaunchedEffect بيتلغي مع الرسم).
 */
@Composable
private fun rememberNowMillis(active: Boolean, vararg keys: Any?): Long {
    var nowMs by remember(*keys) { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active, *keys) {
        if (!active) return@LaunchedEffect
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    return nowMs
}

private fun secondsBetween(baseMs: Long, nowMs: Long): Int =
    ((nowMs - baseMs) / 1000L).coerceIn(0L, 86_400L).toInt()

/** «67:23’» — الدقيقة والثانية. */
private fun formatLiveClock(totalSeconds: Int): String {
    val safe = totalSeconds.coerceIn(0, 130 * 60)
    val seconds = (safe % 60).toString().padStart(2, '0')
    return (safe / 60).toString() + ":" + seconds + "’"
}

/** «1:12:44» — العدّاد التنازلي قبل البداية (بس لو أقل من 24 ساعة). */
private fun formatCountdown(leftMs: Long): String {
    val total = (leftMs / 1000L).toInt().coerceAtLeast(0)
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val seconds = total % 60
    return hours.toString() + ":" + minutes.toString().padStart(2, '0') + ":" +
        seconds.toString().padStart(2, '0')
}

private fun kickoffMillis(raw: String?): Long? =
    raw?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() }

/** وقت الانطلاق بتوقيت القاهرة («8:00 م»). */
private fun kickoffClock(raw: String?): String {
    val kickoff = raw?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() } ?: return "—"
    return rowClockFormat.format(kickoff.inCairo())
}

/** حالة مباراة لسه ما بدأتش: «بكرة 8:00 م» / «17 ديسمبر 8:00 م». */
private fun kickoffLabel(raw: String?): String {
    val kickoff = raw?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() }
        ?: return "الموعد مش معروف"
    val zone = ZoneId.of("Africa/Cairo")
    val today = LocalDate.now(zone)
    val day = kickoff.atZoneSameInstant(zone).toLocalDate()
    val clock = rowClockFormat.format(kickoff.inCairo())
    return when {
        day == today -> clock
        day == today.plusDays(1) -> "بكرة " + clock
        day == today.minusDays(1) -> "امبارح " + clock
        else -> rowDayFormat.format(day) + " " + clock
    }
}
