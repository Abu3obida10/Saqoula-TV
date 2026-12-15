package com.saqoula.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.alerts.MatchAlerts
import com.saqoula.tv.alerts.SaqoulaNotifications
import com.saqoula.tv.data.ClubDirectory
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.CompetitionTable
import com.saqoula.tv.data.Fixture
import com.saqoula.tv.data.GameCard
import com.saqoula.tv.data.GameDetails
import com.saqoula.tv.data.GameDetailsSource
import com.saqoula.tv.data.GameGoal
import com.saqoula.tv.data.GameLineup
import com.saqoula.tv.data.GameStatLine
import com.saqoula.tv.data.LineupPlayer
import com.saqoula.tv.data.MatchEvent
import com.saqoula.tv.data.MatchEventKind
import com.saqoula.tv.data.MatchEventSide
import com.saqoula.tv.data.MatchEventsFeed
import com.saqoula.tv.data.MatchExtrasSource
import com.saqoula.tv.data.MatchPageExtras
import com.saqoula.tv.data.PlatformCatalog
import com.saqoula.tv.data.SaqoulaSettings
import com.saqoula.tv.data.SeedRepository
import com.saqoula.tv.data.findTick
import com.saqoula.tv.data.overlay
import com.saqoula.tv.data.StandingRow
import com.saqoula.tv.data.TeamMatch
import com.saqoula.tv.data.TeamProfile
import com.saqoula.tv.data.cleanName
import com.saqoula.tv.data.hasArabicLetters
import com.saqoula.tv.data.kickoffAt
import com.saqoula.tv.image.RemoteImage
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.DeepNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite
import com.saqoula.tv.ui.theme.Success
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 0.52.0 — صفحة تفاصيل المباراة اتكتبت من جديد:
 *
 * - الصفحة كلها LazyColumn واحدة (مفيش verticalScroll جوه verticalScroll، ومفيش
 *   weight بيمنع الحركة)، وكل قسم فيها عنصر فوكس مستقل، فالسكرول بينزل مع الفوكس
 *   من فوق لتحت لآخر عنصر (BringIntoViewRequester على القسم اللي عليه فوكس).
 * - الأقسام: البانر، سطر المعلومات، شريط القنوات، تنبيه المباراة، الأهداف بصور
 *   اللاعبين، البطاقات، التشكيل على الملعب + البدلاء، إحصائيات المباراة بالشرايط،
 *   آخر 5 مباريات لكل فريق، مركز ونقاط الفريقين، قايمة الفريقين، وأحداث المباراة.
 * - كل قسم بيختفي بالكامل لو بياناته مش موجودة، وأي قيمة null/0/—/«null» مش
 *   بتتعرض في أي سطر (التنضيف في data/GameDetails.kt: cleanName).
 * - كارت المرجع في أول الصفحة من غير اسم الدوري (الاسم في الهيدر بس) لأن الاسم
 *   كان بيتكرر فوق وتحت.
 */
private val detailsClock: java.time.format.DateTimeFormatter =
    java.time.format.DateTimeFormatter.ofPattern("h:mm a", matchLocale).withLocale(matchLocale)

private const val EVENT_REFRESH_MS = 30_000L

private val DetailsHeaderHeight = HEADER_HEIGHT_DP.dp
private val SectionTitleSize = 12.sp
private val MetaSize = 11.sp
private val MetaLine = 13.sp
private val ChannelIconSize = 24.dp
private val BannerLogoSize = 32.dp
private val CircleSize = 22.dp
private val SlotWidth = 72.dp
private val PitchHeight = 320.dp

private val PitchGreen = Color(0xFF123B25)
private val PitchLine = Color(0x66FFFFFF)

@Composable
fun FixtureDetailsScreen(
    fixtureKey: String,
    onBack: () -> Unit,
    onOpenChannels: (String?) -> Unit = {},
) {
    BackHandler { onBack() }

    var fixture by remember(fixtureKey) { mutableStateOf<Fixture?>(null) }
    var details by remember(fixtureKey) { mutableStateOf<GameDetails?>(null) }
    var homeProfile by remember(fixtureKey) { mutableStateOf<TeamProfile?>(null) }
    var awayProfile by remember(fixtureKey) { mutableStateOf<TeamProfile?>(null) }
    var homeStanding by remember(fixtureKey) { mutableStateOf<StandingRow?>(null) }
    var awayStanding by remember(fixtureKey) { mutableStateOf<StandingRow?>(null) }
    var loading by remember(fixtureKey) { mutableStateOf(true) }
    var attempt by remember(fixtureKey) { mutableStateOf(0) }

    val context = LocalContext.current
    LaunchedEffect(fixtureKey, attempt) {
        loading = true
        val found = RemoteData.fixtures().orEmpty()
            .firstOrNull { MatchAlerts.fixtureKey(it) == fixtureKey }
        fixture = found
        val dictionary = GameDetailsSource.load()
        details = found?.gameId?.trim()?.takeUnless { it.isBlank() }
            ?.let { id -> dictionary?.get(id) }

        if (found != null) {
            val tables = RemoteData.standings().orEmpty()
            val followed = runCatching { SeedRepository.matches(context) }.getOrDefault(emptyList())
            homeProfile = profileFor(followed, found.home, found.homeAr)
            awayProfile = profileFor(followed, found.away, found.awayAr)
            homeStanding = standingRowFor(tables, found.home, found.homeAr)
            awayStanding = standingRowFor(tables, found.away, found.awayAr)
        }
        loading = false
    }

    val current = fixture

    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(DetailsHeaderHeight)
                    .background(DeepNavy, RoundedCornerShape(SaqoulaRadius.S))
                    .padding(horizontal = SaqoulaSpace.S8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                FixtureBackChip(onBack)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = current?.let { fixtureCompetitionOf(it) } ?: "تفاصيل المباراة",
                        color = Gold,
                        fontSize = SaqoulaType.body,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    Text(
                        text = current?.let { fixtureDateLine(it) } ?: "من كل المباريات",
                        color = Muted,
                        fontSize = MetaSize,
                        lineHeight = MetaLine,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (current != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                    ) {
                        if (fixtureIsLive(current)) PulseDot(dotSize = 8.dp)
                        Text(
                            text = fixtureStateLabel(current),
                            color = fixtureStateColor(current),
                            fontSize = SaqoulaType.body,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
            }

            when {
                current == null && loading -> Text(
                    text = "بنجيب تفاصيل المباراة…",
                    color = Muted,
                    fontSize = SaqoulaType.body,
                )

                current == null -> ErrorPanelState(
                    title = "المباراة مش واصلة",
                    message = FriendlyError.noConnection(),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    onRetry = { attempt += 1 },
                )

                else -> FixtureDetailsBody(
                    fixture = current,
                    details = details,
                    onOpenChannels = onOpenChannels,
                    homeProfile = homeProfile,
                    awayProfile = awayProfile,
                    homeStanding = homeStanding,
                    awayStanding = awayStanding,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            }
        }
    }
}

@Composable
private fun FixtureDetailsBody(
    fixture: Fixture,
    details: GameDetails?,
    homeProfile: TeamProfile?,
    awayProfile: TeamProfile?,
    homeStanding: StandingRow?,
    awayStanding: StandingRow?,
    onOpenChannels: (String?) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val homeName = matchTeamName(fixture.home, fixture.homeAr)
    val awayName = matchTeamName(fixture.away, fixture.awayAr)
    val context = LocalContext.current

    val platform = remember(fixture.channel, fixture.channelEn, fixture.platformAr) {
        cleanName(fixture.platformAr)?.let { "منصة " + refLtr(it) }
            ?: PlatformCatalog.platformForChannel(
                platforms = PlatformCatalog.load(context),
                channel = fixture.channel ?: fixture.channelEn,
            )?.let { "منصة " + it.nameAr }
    }
    val channel = channelLabel(fixture.channel, fixture.channelEn)
    val channelEn = cleanName(fixture.channelEn)
    val satellite = satellitesLabel(fixture.satellites)
    val commentator = cleanName(fixture.commentator) ?: details?.commentatorLabel
    val referee = details?.refereeLabel
    val venue = details?.venueLabel ?: cleanName(fixture.venue)
    val attendance = details?.attendanceLabel

    // 0.73.0: الحكم والاستاد والقناة والمعلق في سطر واحد دايماً — الحقول
    // الناقصة بتتخطى، والسطر كله بيتحذف لو مفيش ولا حقل.
    val crewLine = listOfNotNull(
        referee?.let { "الحكم: " + refLtr(it) },
        venue?.let { "الاستاد: " + refLtr(it) },
        channel?.let { "القناة: " + refLtr(it) },
        commentator?.let { "المعلق: " + refLtr(it) },
    ).joinToString("  •  ")

    // 0.73.0: المعلق والحكم والاستاد والقناة اتشالوا من هنا وبيتعرضوا في سطر
    // «الحكم والاستاد» تحت (سطر واحد واضح دايماً).
    val metaRows = listOfNotNull(
        platform?.let { "المنصة: " + refLtr(it) },
        satellite?.let { "القمر والتردد: " + refLtr(it) },
        attendance?.let { "الحضور: " + refLtr(it.toString()) },
    )

    val goals = details?.goals.orEmpty()
    val cards = details?.cards.orEmpty()
    val lineup = details?.lineup
    val stats = details?.stats.orEmpty()
    val hasLastFive = homeProfile?.lastMatches.orEmpty().isNotEmpty() ||
        awayProfile?.lastMatches.orEmpty().isNotEmpty()
    val hasSquad = lineup != null && (lineup.home.isNotEmpty() || lineup.away.isNotEmpty())

    // 0.58.3: أقسام صفحة المباراة الجديدة (المواجهات / حالة الفريقين / الإحصائيات).
    var extras by remember(fixture.gameId) { mutableStateOf(MatchPageExtras()) }
    LaunchedEffect(fixture.gameId) { extras = MatchExtrasSource.load(fixture.gameId) }

    LazyColumn(
        modifier = modifier.clipToBounds(),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        item(key = "banner") {
            BannerSection(fixture = fixture, homeName = homeName, awayName = awayName)
        }
        // 0.73.0: زر «قنوات» الكبير — لوحة بعرض السطر، وتحتها «الترددات والأقمار».
        item(key = "channelsPanel") {
            ChannelsPanelButton(onOpen = { onOpenChannels(channel) })
        }
        if (channel != null || metaRows.isNotEmpty()) {
            item(key = "meta") { MetaSection(channel = channel, rows = metaRows) }
        }
        if (crewLine.isNotBlank()) {
            item(key = "crew") { CrewSection(crewLine) }
        }
        if (channel != null) {
            item(key = "channels") {
                ChannelsSection(
                    channel = channel,
                    channelEn = channelEn,
                    platform = platform,
                    satellite = satellite,
                )
            }
        }
        item(key = "reminder") { FixtureReminder(fixture, homeName, awayName) }
        if (goals.isNotEmpty()) {
            item(key = "goals") { GoalsSection(goals, homeName, awayName) }
        }
        if (cards.isNotEmpty()) {
            item(key = "cards") { CardsSection(cards, homeName, awayName) }
        }
        if (lineup != null && lineup.isComplete) {
            item(key = "lineup") { LineupSection(lineup, homeName, awayName) }
        }
        if (stats.isNotEmpty()) {
            item(key = "stats") { StatsSection(stats, homeName, awayName) }
        }
        if (hasLastFive) {
            item(key = "last5") { LastFiveSection(homeName, homeProfile, awayName, awayProfile) }
        }
        matchExtrasItems(extras = extras, homeName = homeName, awayName = awayName)
        if (homeStanding != null || awayStanding != null) {
            item(key = "standings") {
                StandingsSection(homeName, homeStanding, awayName, awayStanding)
            }
        }
        if (hasSquad && lineup != null) {
            item(key = "squads") { SquadsSection(lineup, homeName, awayName) }
        }
        item(key = "live") { MatchEventsCard(fixture, homeName, awayName) }
    }
}

// ------------------------------------------------------------------
// أقسام الصفحة
// ------------------------------------------------------------------

@Composable
private fun BannerSection(fixture: Fixture, homeName: String, awayName: String) {

    // 0.57.0: التيك اللحظي بيغطي النتيجة والحالة والدقيقة:الثانية وقت المباراة.
    val ticks = rememberLiveTicks()
    val tick = findTick(
        ticks,
        fixture.gameId,
        fixture.kickoff,
        listOf(fixture.homeAr, fixture.home),
        listOf(fixture.awayAr, fixture.away),
    )
    val liveNow = rememberLiveSecond(tick?.isLive == true)
    val overlay = tick?.overlay(fixture.homeScore, fixture.awayScore, liveNow)
    val baseScore = listOfNotNull(fixture.homeScore, fixture.awayScore)
        .takeIf { it.size == 2 }
        ?.joinToString(" - ")
    val score = overlay?.let { live ->
        listOfNotNull(live.homeScore, live.awayScore)
            .takeIf { it.size == 2 }
            ?.joinToString(" - ")
    } ?: baseScore
    val clock = fixture.kickoffAt()?.let { detailsClock.format(it.inCairo()) }
    DetailSection(title = null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            RemoteImage(
                url = ClubDirectory.logoFor(fixture.homeAr, fixture.home),
                size = BannerLogoSize,
                letter = homeName.take(1),
            )
            Text(
                text = refLtr(homeName),
                color = SoftWhite,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.widthIn(min = 76.dp),
            ) {
                Text(
                    text = score?.let { refLtr(it) } ?: clock ?: "—",
                    color = Gold,
                    fontSize = if (score != null) 24.sp else 16.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    text = liveStateText(fixture, overlay),
                    color = overlay?.let { if (it.live) Live else Muted }
                        ?: fixtureStateColor(fixture),
                    fontSize = MetaSize,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
            Text(
                text = refLtr(awayName),
                color = SoftWhite,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Start,
                modifier = Modifier.weight(1f),
            )
            RemoteImage(
                url = ClubDirectory.logoFor(fixture.awayAr, fixture.away),
                size = BannerLogoSize,
                letter = awayName.take(1),
            )
        }
        if (score != null && clock != null) {
            Text(
                text = "انطلقت " + refLtr(clock),
                color = Muted,
                fontSize = MetaSize,
                lineHeight = MetaLine,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun MetaSection(channel: String?, rows: List<String>) {
    DetailSection(title = "معلومات المباراة") {
        if (channel != null) {
            ChannelChip(name = channel, logo = null)
        }
        rows.forEach { line ->
            Text(
                text = line,
                color = SoftWhite,
                fontSize = MetaSize,
                lineHeight = MetaLine,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChannelsSection(
    channel: String,
    channelEn: String?,
    platform: String?,
    satellite: String?,
) {
    // 0.61.0: القسم مش عنصر فوكس — الفوكس جوه على القناة وزر «شاهد» (عنصرين منفصلين).
    DetailSection(title = "القنوات الناقلة", focusable = false) {
        ChannelWatchRow(
            name = channel,
            nameEn = channelEn,
            satellite = satellite,
        )
        val extra = listOfNotNull(
            platform?.let { "المنصة: " + refLtr(it) },
        ).joinToString("  •  ")
        if (extra.isNotBlank()) {
            Text(
                text = extra,
                color = Muted,
                fontSize = MetaSize,
                lineHeight = MetaLine,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 0.73.0: زر «قنوات» الكبير في صفحة المباراة — لوحة كاملة العرض، وخط واضح
 * تحتها «الترددات والأقمار»، وبيفتح شاشة القنوات (مفلترة على قناة الماتش لو موجودة).
 */
@Composable
private fun ChannelsPanelButton(onOpen: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onOpen() }
            .padding(horizontal = SaqoulaSpace.S12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "قنوات",
                color = Gold,
                fontSize = 15.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = "الترددات والأقمار",
                color = Muted,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                maxLines = 1,
            )
        }
        Text(
            text = "افتح",
            color = if (focused) Gold else SoftWhite,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** الحكم والاستاد والقناة والمعلق في سطر واحد. */
@Composable
private fun CrewSection(line: String) {
    DetailSection(title = "الحكم والاستاد") {
        Text(
            text = line,
            color = SoftWhite,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GoalsSection(goals: List<GameGoal>, homeName: String, awayName: String) {
    DetailSection(title = "الأهداف") {
        goals.forEach { goal ->
            val team = if (goal.side.trim().startsWith("a", ignoreCase = true)) awayName else homeName
            val name = goal.displayName.ifBlank {
                goal.minute?.let { "$team ($it)" } ?: team
            }
            GoalRow(
                minute = goal.minute,
                image = goal.playerImage,
                name = name,
                detail = goalDetailLabel(goal),
                team = team,
            )
        }
    }
}

@Composable
private fun GoalRow(
    minute: Int?,
    image: String?,
    name: String,
    detail: String?,
    team: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(26.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Text(
            text = minute?.let { refLtr(it.toString() + "'") } ?: "",
            color = Gold,
            fontSize = MetaSize,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(34.dp),
        )
        RemoteImage(url = image, size = 20.dp, letter = name.take(1))
        Text(
            text = refLtr(name),
            color = SoftWhite,
            fontSize = MetaSize,
            lineHeight = MetaLine,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!detail.isNullOrBlank()) {
            Text(
                text = detail,
                color = Success,
                fontSize = 10.sp,
                maxLines = 1,
            )
        }
        Text(
            text = refLtr(team),
            color = Muted,
            fontSize = 10.sp,
            maxLines = 1,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(max = 110.dp),
        )
    }
}

@Composable
private fun CardsSection(cards: List<GameCard>, homeName: String, awayName: String) {
    DetailSection(title = "البطاقات") {
        cards.forEach { card ->
            val team = if (card.side.trim().startsWith("a", ignoreCase = true)) awayName else homeName
            val name = card.displayName.ifBlank { team }
            Row(
                modifier = Modifier.fillMaxWidth().height(26.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            ) {
                Text(
                    text = card.minute?.let { refLtr(it.toString() + "'") } ?: "",
                    color = Gold,
                    fontSize = MetaSize,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier.width(34.dp),
                )
                Box(
                    modifier = Modifier
                        .width(9.dp)
                        .height(13.dp)
                        .background(
                            if (card.red) Live else Color(0xFFF2C230),
                            RoundedCornerShape(2.dp),
                        ),
                )
                RemoteImage(url = card.image, size = 20.dp, letter = name.take(1))
                Text(
                    text = refLtr(name),
                    color = SoftWhite,
                    fontSize = MetaSize,
                    lineHeight = MetaLine,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (card.red) "طرد" else "إنذار",
                    color = if (card.red) Live else Color(0xFFF2C230),
                    fontSize = 10.sp,
                    maxLines = 1,
                )
                Text(
                    text = refLtr(team),
                    color = Muted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    textAlign = TextAlign.End,
                    modifier = Modifier.widthIn(max = 110.dp),
                )
            }
        }
    }
}

@Composable
private fun LineupSection(lineup: GameLineup, homeName: String, awayName: String) {
    DetailSection(title = "التشكيل" + (lineup.formation?.let { " • $it" } ?: "")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            Text(
                text = refLtr(homeName),
                color = SoftWhite,
                fontSize = MetaSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = refLtr(awayName),
                color = Muted,
                fontSize = MetaSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
        }
        LineupPitch(lineup = lineup)
        if (lineup.homeBench.isNotEmpty() || lineup.awayBench.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                BenchColumn(
                    title = "بدلاء " + refLtr(homeName),
                    players = lineup.homeBench,
                    modifier = Modifier.weight(1f),
                )
                BenchColumn(
                    title = "بدلاء " + refLtr(awayName),
                    players = lineup.awayBench,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun BenchColumn(title: String, players: List<LineupPlayer>, modifier: Modifier = Modifier) {
    if (players.isEmpty()) return
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(text = title, color = Muted, fontSize = 10.sp, maxLines = 1)
        players.forEach { player ->
            val name = player.displayName
            if (name.isBlank()) return@forEach
            Text(
                text = player.number?.let { refLtr(it.toString()) + "  " }?.plus(refLtr(name))
                    ?: refLtr(name),
                color = SoftWhite,
                fontSize = MetaSize,
                lineHeight = MetaLine,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun StatsSection(stats: List<GameStatLine>, homeName: String, awayName: String) {
    DetailSection(title = "إحصائيات المباراة") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            Text(
                text = refLtr(homeName),
                color = Gold,
                fontSize = 10.sp,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = refLtr(awayName),
                color = Muted,
                fontSize = 10.sp,
                maxLines = 1,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
        }
        stats.forEach { stat -> StatRow(stat) }
    }
}

@Composable
private fun StatRow(stat: GameStatLine) {
    val home = stat.home
    val away = stat.away
    val total = (home ?: 0) + (away ?: 0)
    val homeFraction = when {
        total <= 0 -> 0.5f
        else -> (home ?: 0).toFloat() / total.toFloat()
    }.coerceIn(0.02f, 0.98f)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            Text(
                text = stat.label,
                color = SoftWhite,
                fontSize = MetaSize,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = home?.let { refLtr(it.toString() + percentSuffix(stat)) } ?: "—",
                color = Gold,
                fontSize = MetaSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                textAlign = TextAlign.End,
                modifier = Modifier.width(48.dp),
            )
            Text(
                text = away?.let { refLtr(it.toString() + percentSuffix(stat)) } ?: "—",
                color = Muted,
                fontSize = MetaSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                textAlign = TextAlign.End,
                modifier = Modifier.width(48.dp),
            )
        }
        Row(modifier = Modifier.fillMaxWidth().height(4.dp)) {
            Box(
                modifier = Modifier
                    .weight(homeFraction)
                    .fillMaxHeight()
                    .background(Gold, RoundedCornerShape(2.dp)),
            )
            Spacer(Modifier.width(2.dp))
            Box(
                modifier = Modifier
                    .weight(1f - homeFraction)
                    .fillMaxHeight()
                    .background(Line, RoundedCornerShape(2.dp)),
            )
        }
    }
}

private fun percentSuffix(stat: GameStatLine): String =
    if (stat.label.startsWith("الاستحواذ") || stat.label.startsWith("دقة")) "%" else ""

@Composable
private fun LastFiveSection(
    homeName: String,
    homeProfile: TeamProfile?,
    awayName: String,
    awayProfile: TeamProfile?,
) {
    DetailSection(title = "آخر 5 مباريات") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
        ) {
            LastFiveColumn(
                teamName = homeName,
                matches = homeProfile?.lastMatches.orEmpty(),
                modifier = Modifier.weight(1f),
            )
            LastFiveColumn(
                teamName = awayName,
                matches = awayProfile?.lastMatches.orEmpty(),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun LastFiveColumn(teamName: String, matches: List<TeamMatch>, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = refLtr(teamName),
            color = Gold,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        if (matches.isEmpty()) {
            Text(text = "مفيش نتائج محفوظة", color = Muted, fontSize = 10.sp, maxLines = 1)
            return@Column
        }
        matches.take(5).forEach { match ->
            val line = teamMatchLine(match, teamName)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = refLtr(line.date),
                    color = Muted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    modifier = Modifier.width(50.dp),
                )
                Text(
                    text = line.text,
                    color = SoftWhite,
                    fontSize = MetaSize,
                    lineHeight = MetaLine,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = line.result,
                    color = line.color,
                    fontSize = MetaSize,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun StandingsSection(
    homeName: String,
    homeStanding: StandingRow?,
    awayName: String,
    awayStanding: StandingRow?,
) {
    DetailSection(title = "الترتيب") {
        StandingLine(teamName = homeName, row = homeStanding, color = Gold)
        StandingLine(teamName = awayName, row = awayStanding, color = Muted)
    }
}

@Composable
private fun StandingLine(teamName: String, row: StandingRow?, color: Color) {
    val position = row?.position
    val points = row?.points
    if (position == null && points == null) return
    val parts = listOfNotNull(
        position?.let { "المركز " + refLtr(it.toString()) },
        points?.let { refLtr(it.toString()) + " نقطة" },
        row?.played?.let { refLtr(it.toString()) + " مباراة" },
    )
    Row(
        modifier = Modifier.fillMaxWidth().height(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Text(
            text = refLtr(teamName),
            color = color,
            fontSize = MetaSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = parts.joinToString(" • "),
            color = SoftWhite,
            fontSize = MetaSize,
            maxLines = 1,
        )
    }
}

@Composable
private fun SquadsSection(lineup: GameLineup, homeName: String, awayName: String) {
    DetailSection(title = "قايمة الفريقين") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
        ) {
            SquadColumn(
                teamName = homeName,
                starters = lineup.home,
                bench = lineup.homeBench,
                modifier = Modifier.weight(1f),
            )
            SquadColumn(
                teamName = awayName,
                starters = lineup.away,
                bench = lineup.awayBench,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SquadColumn(
    teamName: String,
    starters: List<LineupPlayer>,
    bench: List<LineupPlayer>,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = refLtr(teamName),
            color = Gold,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        starters.forEach { player ->
            val name = player.displayName
            if (name.isBlank()) return@forEach
            Text(
                text = player.number?.let { refLtr(it.toString()) + "  " }?.plus(refLtr(name))
                    ?: refLtr(name),
                color = SoftWhite,
                fontSize = MetaSize,
                lineHeight = MetaLine,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (bench.isNotEmpty()) {
            Text(
                text = "بدلاء",
                color = Muted,
                fontSize = 10.sp,
                maxLines = 1,
                modifier = Modifier.padding(top = 2.dp),
            )
            bench.forEach { player ->
                val name = player.displayName
                if (name.isBlank()) return@forEach
                Text(
                    text = player.number?.let { refLtr(it.toString()) + "  " }?.plus(refLtr(name))
                        ?: refLtr(name),
                    color = Muted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// ------------------------------------------------------------------
// غلاف القسم: فوكس + سكرول مع الفوكس
// ------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.focusScroller(): Modifier {
    val requester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    return this
        .bringIntoViewRequester(requester)
        .onFocusChanged { focusState ->
            if (focusState.isFocused) {
                scope.launch { runCatching { requester.bringIntoView() } }
            }
        }
}

@Composable
private fun DetailSection(
    title: String?,
    modifier: Modifier = Modifier,
    focusable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    // 0.61.0: قسم فيه عناصر فوكس جواه (زي زر «شاهد») بيمشي بـfocusable = false
    // عشان مايبقاش فوكس جوه فوكس.
    val trap = if (focusable) {
        Modifier
            .focusScroller()
            .onFocusChanged { focused = it.isFocused }
            .focusable()
    } else {
        Modifier
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(trap)
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .padding(horizontal = SaqoulaSpace.S8, vertical = SaqoulaSpace.S4),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                color = Gold,
                fontSize = SectionTitleSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
        content()
    }
}

// ------------------------------------------------------------------
// التشكيل على أرضية الملعب
// ------------------------------------------------------------------

@Composable
private fun LineupPitch(lineup: GameLineup) {
    val rows = remember(lineup.formation) { formationRows(lineup.formation) }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(PitchHeight)
            .background(PitchGreen, RoundedCornerShape(SaqoulaRadius.S))
            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.S)),
    ) {
        val pitchWidth = maxWidth
        val pitchHeight = maxHeight

        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 1.5.dp.toPx()
            drawRect(
                color = PitchLine,
                topLeft = Offset(size.width * 0.035f, size.height * 0.03f),
                size = Size(size.width * 0.93f, size.height * 0.94f),
                style = Stroke(stroke),
            )
            drawLine(
                color = PitchLine,
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = stroke,
            )
            drawCircle(
                color = PitchLine,
                radius = size.height * 0.12f,
                center = Offset(size.width / 2f, size.height / 2f),
                style = Stroke(stroke),
            )
            drawRect(
                color = PitchLine,
                topLeft = Offset(size.width * 0.24f, 0f),
                size = Size(size.width * 0.52f, size.height * 0.15f),
                style = Stroke(stroke),
            )
            drawRect(
                color = PitchLine,
                topLeft = Offset(size.width * 0.24f, size.height * 0.85f),
                size = Size(size.width * 0.52f, size.height * 0.15f),
                style = Stroke(stroke),
            )
        }

        TeamOnPitch(
            players = lineup.away,
            rows = rows,
            bottomHalf = false,
            accent = SoftWhite,
            pitchWidth = pitchWidth,
            pitchHeight = pitchHeight,
        )
        TeamOnPitch(
            players = lineup.home,
            rows = rows,
            bottomHalf = true,
            accent = Gold,
            pitchWidth = pitchWidth,
            pitchHeight = pitchHeight,
        )
    }
}

@Composable
private fun BoxScope.TeamOnPitch(
    players: List<LineupPlayer>,
    rows: List<Int>,
    bottomHalf: Boolean,
    accent: Color,
    pitchWidth: Dp,
    pitchHeight: Dp,
) {
    val start = if (bottomHalf) 0.90f else 0.10f
    val end = if (bottomHalf) 0.54f else 0.46f
    val rowCount = rows.size.coerceAtLeast(1)
    var index = 0
    rows.forEachIndexed { rowIndex, inRow ->
        val fraction = if (rowCount == 1) {
            start
        } else {
            start + (end - start) * (rowIndex.toFloat() / (rowCount - 1).toFloat())
        }
        repeat(inRow) { columnIndex ->
            val player = players.getOrNull(index)
            index += 1
            if (player == null) return@repeat
            val xFraction = (columnIndex + 1f) / (inRow + 1f)
            val x = pitchWidth * xFraction - SlotWidth / 2
            val y = pitchHeight * fraction - CircleSize / 2
            Column(
                modifier = Modifier.offset(x = x, y = y).width(SlotWidth),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(CircleSize)
                        .background(accent.copy(alpha = 0.28f), CircleShape)
                        .border(1.5.dp, accent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = player.number?.toString() ?: "",
                        color = SoftWhite,
                        fontSize = 10.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
                Text(
                    text = player.displayName,
                    color = SoftWhite,
                    fontSize = 9.sp,
                    lineHeight = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

private fun formationRows(formation: String?): List<Int> {
    val parts = formation
        ?.split('-', ' ')
        ?.mapNotNull { piece -> piece.trim().toIntOrNull() }
        ?.filter { it > 0 }
        .orEmpty()
    val valid = parts.size in 2..4 && parts.sum() == 10
    return if (valid) listOf(1) + parts else listOf(1, 4, 3, 3)
}

// ------------------------------------------------------------------
// أحداث المباراة (مباشر)
// ------------------------------------------------------------------

@Composable
private fun MatchEventsCard(fixture: Fixture, homeName: String, awayName: String) {
    val gameId = fixture.gameId?.trim().takeUnless { it.isNullOrBlank() } ?: return
    val liveNow = fixtureIsLive(fixture)
    val finished = fixture.status == "finished"
    if (!liveNow && !finished) return

    var feed by remember(gameId) { mutableStateOf<MatchEventsFeed?>(null) }
    var loading by remember(gameId) { mutableStateOf(true) }
    var unreachable by remember(gameId) { mutableStateOf(false) }

    LaunchedEffect(gameId, liveNow) {
        while (true) {
            val loaded = RemoteData.matchEvents(gameId)
            if (loaded != null) {
                feed = loaded
                unreachable = false
            } else if (feed == null) {
                unreachable = true
            }
            loading = false
            if (!liveNow) break
            if (loaded != null && !loaded.isLive) break
            delay(EVENT_REFRESH_MS)
        }
    }

    val currentFeed = feed
    val liveMinute = currentFeed?.takeIf { it.isLive }?.minute

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
            .padding(horizontal = SaqoulaSpace.S8, vertical = SaqoulaSpace.S4),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "أحداث المباراة",
                color = Gold,
                fontSize = SectionTitleSize,
                fontWeight = FontWeight.Bold,
            )
            when {
                liveMinute != null -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                ) {
                    PulseDot(dotSize = 8.dp)
                    Text(
                        text = "مباشر • الدقيقة $liveMinute",
                        color = Live,
                        fontSize = MetaSize,
                        fontWeight = FontWeight.Bold,
                    )
                }

                currentFeed?.hasEnded == true -> Text(
                    text = "انتهت",
                    color = Muted,
                    fontSize = MetaSize,
                    fontWeight = FontWeight.Bold,
                )

                loading -> Text(text = "بنجيب الأحداث…", color = Muted, fontSize = MetaSize)
            }
        }

        when {
            currentFeed != null && currentFeed.events.isNotEmpty() ->
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        currentFeed.events.forEach { event ->
                            MatchEventRow(
                                event = event,
                                teamName = if (event.side == MatchEventSide.HOME) homeName else awayName,
                            )
                        }
                    }
                }

            loading -> Text(text = "بنجيب الأحداث…", color = Muted, fontSize = MetaSize)

            unreachable -> Text(
                text = "مش قادر أجيب أحداث المباراة دلوقتي",
                color = Muted,
                fontSize = MetaSize,
            )

            else -> Text(text = "مفيش أحداث لسه", color = SoftWhite, fontSize = MetaSize)
        }
    }
}

@Composable
private fun MatchEventRow(event: MatchEvent, teamName: String) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .background(if (focused) CardNavyHigh else Color.Transparent, shape)
            .border(1.dp, if (focused) Gold else Color.Transparent, shape)
            .padding(horizontal = SaqoulaSpace.S8, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Text(
            text = event.minuteLabel,
            color = Gold,
            fontSize = MetaSize,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            modifier = Modifier.width(46.dp),
        )
        EventGlyph(kind = event.kind)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            Text(
                text = eventPrimary(event),
                color = SoftWhite,
                fontSize = MetaSize,
                lineHeight = MetaLine,
                fontWeight = if (event.kind == MatchEventKind.GOAL) {
                    FontWeight.Bold
                } else {
                    FontWeight.Normal
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = eventSecondary(event),
                color = Muted,
                fontSize = MetaSize,
                lineHeight = MetaLine,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = refLtr(teamName),
            color = Muted.copy(alpha = 0.85f),
            fontSize = MetaSize,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(max = 120.dp),
        )
    }
}

@Composable
private fun EventGlyph(kind: MatchEventKind) {
    Box(modifier = Modifier.width(20.dp), contentAlignment = Alignment.Center) {
        when (kind) {
            MatchEventKind.GOAL -> GoalBall()
            MatchEventKind.YELLOW_CARD -> CardGlyph(Color(0xFFF2C230))
            MatchEventKind.RED_CARD -> CardGlyph(Color(0xFFE23B3B))
            MatchEventKind.SUBSTITUTION -> Text(
                text = "⇄",
                color = Gold,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )

            MatchEventKind.PENALTY_MISS -> Text(
                text = "✕",
                color = Live,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )

            MatchEventKind.OTHER -> Text(text = "•", color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun GoalBall() {
    Canvas(modifier = Modifier.size(14.dp)) {
        val radius = size.minDimension / 2f
        drawCircle(color = Gold, radius = radius)
        val centerX = size.width / 2f
        val centerY = size.height / 2f
        val inner = radius * 0.45f
        val pentagon = Path()
        for (index in 0 until 5) {
            val angle = (-90.0 + index * 72.0) * PI / 180.0
            val x = centerX + (inner * cos(angle)).toFloat()
            val y = centerY + (inner * sin(angle)).toFloat()
            if (index == 0) pentagon.moveTo(x, y) else pentagon.lineTo(x, y)
        }
        pentagon.close()
        drawPath(path = pentagon, color = Color(0xFF0B1B2B))
    }
}

@Composable
private fun CardGlyph(color: Color) {
    Box(
        modifier = Modifier
            .width(9.dp)
            .height(13.dp)
            .background(color, RoundedCornerShape(2.dp)),
    )
}

private fun eventPrimary(event: MatchEvent): String = when (event.kind) {
    MatchEventKind.SUBSTITUTION -> cleanName(event.player)?.let { "دخل: $it" } ?: "تبديل"
    else -> cleanName(event.player) ?: "حدث"
}

private fun eventSecondary(event: MatchEvent): String = when (event.kind) {
    MatchEventKind.GOAL -> buildString {
        append(if (event.penalty) "هدف من ضربة جزاء" else "هدف")
        cleanName(event.partner)?.let { append(" • صناعة: $it") }
    }

    MatchEventKind.PENALTY_MISS -> "ضربة جزاء ضائعة"
    MatchEventKind.YELLOW_CARD -> "كارت أصفر"
    MatchEventKind.RED_CARD -> "كارت أحمر"
    MatchEventKind.SUBSTITUTION -> cleanName(event.partner)?.let { "خرج: $it" } ?: "تبديل"
    MatchEventKind.OTHER -> cleanName(event.apiName) ?: "حدث"
}

// ------------------------------------------------------------------
// تنبيه المباراة
// ------------------------------------------------------------------

@Composable
private fun FixtureReminder(fixture: Fixture, homeName: String, awayName: String) {
    val context = LocalContext.current
    val key = remember(fixture) { MatchAlerts.fixtureKey(fixture) }
    val masterOn = SaqoulaSettings.state.matchAlertsEnabled
    val notificationsOn = remember { SaqoulaNotifications.canPost(context) }
    var pickerOpen by remember { mutableStateOf(false) }
    var version by remember(key) { mutableStateOf(0) }
    var note by remember(key) { mutableStateOf<String?>(null) }
    val alert = remember(version, key, masterOn) { MatchAlerts.findByKey(context, key) }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            Text(
                text = "تنبيه المباراة",
                color = Gold,
                fontSize = MetaSize,
                fontWeight = FontWeight.Bold,
            )
            ChipButton(
                label = when {
                    !masterOn -> "🔔 التنبيهات مقفولة من الإعدادات"
                    alert != null -> "🔔 قبل ${alert.minutesBefore} دقيقة"
                    else -> "🔔 ذكّرني قبل المباراة"
                },
                selected = alert != null,
                onAction = {
                    if (masterOn) {
                        pickerOpen = !pickerOpen
                    } else {
                        note = "افتح «تنبيهات المباريات» من الإعدادات الأول"
                    }
                },
            )
            if (pickerOpen && masterOn) {
                listOf(15, 30, 60).forEach { minutes ->
                    ChipButton(
                        label = "$minutes دقيقة",
                        selected = alert?.minutesBefore == minutes,
                        onAction = {
                            val error = MatchAlerts.scheduleTarget(
                                context = context,
                                key = key,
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
                            pickerOpen = false
                            version++
                        },
                    )
                }
                if (alert != null) {
                    ChipButton(
                        label = "إلغاء التنبيه",
                        onAction = {
                            MatchAlerts.cancelForKey(context, key)
                            note = "التنبيه اتلغى"
                            pickerOpen = false
                            version++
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
                maxLines = 1,
            )
        }
    }
}

// ------------------------------------------------------------------
// قطع صغيرة
// ------------------------------------------------------------------

@Composable
private fun ChannelChip(name: String, logo: String?) {
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)
    Row(
        modifier = Modifier
            .background(CardNavyHigh, shape)
            .border(1.dp, Line, shape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (logo != null) {
            RemoteImage(url = logo, size = ChannelIconSize, letter = platformMark(name))
        } else {
            Box(
                modifier = Modifier
                    .size(ChannelIconSize)
                    .background(DeepNavy, RoundedCornerShape(5.dp))
                    .border(1.dp, Gold.copy(alpha = 0.45f), RoundedCornerShape(5.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = platformMark(name),
                    color = Gold,
                    fontSize = 9.sp,
                    lineHeight = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Text(
            text = refLtr(name),
            color = SoftWhite,
            fontSize = MetaSize,
            lineHeight = MetaLine,
            maxLines = 1,
        )
    }
}

/** علامة المنصة اللي بتتحط جوه مربع الأيقونة 24dp بدل حرف القناة اللاتيني. */
private fun platformMark(name: String): String {
    val lower = name.lowercase(Locale.ROOT)
    return when {
        lower.contains("شاهد") -> "شاهد"
        lower.contains("ثمانية") || lower.contains("thmanyah") -> "ثم"
        lower.contains("bein") || lower.contains("بي إن") || lower.contains("بى ان") ||
            lower.contains("بي ان") -> "be"
        lower.contains("on sport") || lower.contains("أون") || lower.contains("اون") -> "on"
        lower.contains("mbc") -> "mbc"
        lower.contains("ssc") -> "ssc"
        lower.contains("دبي") -> "دبي"
        lower.contains("أبوظبي") || lower.contains("ابوظبي") -> "ad"
        else -> name.trim().take(2)
    }
}

@Composable
private fun FixtureBackChip(onBack: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Box(
        modifier = Modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onBack() }
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S4),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "رجوع",
            color = SoftWhite,
            fontSize = MetaSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

private fun fixtureCompetitionOf(fixture: Fixture): String =
    cleanName(fixture.competitionAr) ?: cleanName(fixture.competition) ?: "بطولة"

private fun fixtureDateLine(fixture: Fixture): String {
    val kickoff = fixture.kickoffAt() ?: return "الموعد لسه مش معروف"
    return matchFullFormat.format(kickoff.inCairo())
}

private fun fixtureIsLive(fixture: Fixture): Boolean =
    fixture.status == "live" || fixture.status == "halftime"

private fun fixtureStateLabel(fixture: Fixture): String = when (fixture.status) {
    "live" -> "مباشر"
    "halftime" -> "مباشر • بين الشوطين"
    "finished" -> "انتهت"
    "delayed" -> "متأجلة"
    else -> "قادمة"
}

private fun fixtureStateColor(fixture: Fixture): Color = when (fixture.status) {
    "live", "halftime" -> Live
    "finished", "delayed" -> Muted
    else -> Gold
}

/**
 * 0.57.0 — حالة المباراة مع الدقيقة:الثانية الحية من التيك لو موجود:
 * «الشوط الثاني • 67:23» / «بين الشوطين» / «انتهت». من غير تيك بترجع الحالة
 * اللي من fixtures.json زي ما كانت.
 */
private fun liveStateText(
    fixture: Fixture,
    overlay: com.saqoula.tv.data.LiveOverlay?,
): String {
    val base = overlay?.stateLabel ?: fixtureStateLabel(fixture)
    val clock = overlay?.clock ?: return base
    return base + " • " + clock
}

/** قناة واحدة: العربي لو موجود، والإنجليزي بس لو العربي مش موجود. */
private fun channelLabel(channel: String?, channelEn: String?): String? {
    val first = cleanName(channel)
    val second = cleanName(channelEn)
    return when {
        first == null -> second
        second == null -> first
        hasArabicLetters(first) -> first
        hasArabicLetters(second) -> second
        first.trim().equals(second.trim(), ignoreCase = true) -> first
        else -> first
    }
}

/** سطر الهدف: نوع الهدف + صاحب الأسيست. */
private fun goalDetailLabel(goal: GameGoal): String? =
    listOfNotNull(
        goalTypeLabel(goal),
        goal.assistName?.let { "أسيست: " + refLtr(it) },
    ).joinToString(" • ").ifBlank { null }

private fun goalTypeLabel(goal: GameGoal): String? {
    if (goal.ownGoal) return "هدف عكسي"
    if (goal.penalty) return "جزاء"
    val raw = cleanName(goal.goalType)?.lowercase(Locale.ROOT) ?: return null
    return when {
        raw.contains("head") -> "بالرأس"
        raw.contains("right") -> "بالقدم اليمين"
        raw.contains("left") -> "بالقدم الشمال"
        raw.contains("free") -> "ضربة حرة"
        raw.contains("volley") -> "تسديدة طايرة"
        else -> null
    }
}

private suspend fun profileFor(
    followed: List<ClubMatch>,
    name: String,
    arabic: String?,
): TeamProfile? {
    val club = followed.firstOrNull { match ->
        matchNames(match).any { candidate ->
            candidate.isNotBlank() &&
                (candidate.equals(name, ignoreCase = true) ||
                    (!arabic.isNullOrBlank() && candidate.equals(arabic, ignoreCase = true)))
        }
    } ?: return null
    val clubId = club.clubId.trim()
    if (clubId.isBlank()) return null
    return RemoteData.teamProfile(clubId)
}

private fun matchNames(match: ClubMatch): List<String> = listOfNotNull(
    match.home,
    match.away,
    match.homeNameAr,
    match.awayNameAr,
)

private fun standingRowFor(
    tables: List<CompetitionTable>,
    name: String,
    arabic: String?,
): StandingRow? {
    tables.forEach { table ->
        table.rows.firstOrNull { row ->
            row.team.trim().equals(name.trim(), ignoreCase = true) ||
                (!arabic.isNullOrBlank() &&
                    row.teamAr?.trim()?.equals(arabic.trim(), ignoreCase = true) == true)
        }?.let { return it }
    }
    return null
}
