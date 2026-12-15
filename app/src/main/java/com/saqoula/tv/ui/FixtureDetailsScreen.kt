package com.saqoula.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.saqoula.tv.data.GameDetails
import com.saqoula.tv.data.GameDetailsSource
import com.saqoula.tv.data.GameLineup
import com.saqoula.tv.data.LineupPlayer
import com.saqoula.tv.data.MatchEvent
import com.saqoula.tv.data.MatchEventKind
import com.saqoula.tv.data.MatchEventSide
import com.saqoula.tv.data.MatchEventsFeed
import com.saqoula.tv.data.PlatformCatalog
import com.saqoula.tv.data.SaqoulaSettings
import com.saqoula.tv.data.SeedRepository
import com.saqoula.tv.data.StandingRow
import com.saqoula.tv.data.TeamProfile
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
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

private val fixtureDetailClock: DateTimeFormatter =
    DateTimeFormatter.ofPattern("h:mm a", matchLocale)

private const val EVENT_REFRESH_MS = 30_000L

private val DetailsHeaderHeight = 48.dp
private val ChannelIconSize = 24.dp
private val BannerLogoSize = 32.dp
private val BannerScoreSize = 24.sp
private val BannerTeamSize = 16.sp
private val MetaSize = 11.sp
private val MetaLine = 13.sp
private val CircleSize = 24.dp
private val SlotWidth = 74.dp
private val PitchHeight = 340.dp

private val PitchGreen = Color(0xFF123B25)
private val PitchLine = Color(0x66FFFFFF)

@Composable
fun FixtureDetailsScreen(
    fixtureKey: String,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    var fixture by remember(fixtureKey) { mutableStateOf<Fixture?>(null) }
    var details by remember(fixtureKey) { mutableStateOf<GameDetails?>(null) }
    var homeSide by remember(fixtureKey) { mutableStateOf<SideTable?>(null) }
    var awaySide by remember(fixtureKey) { mutableStateOf<SideTable?>(null) }
    var loading by remember(fixtureKey) { mutableStateOf(true) }
    var attempt by remember(fixtureKey) { mutableStateOf(0) }

    val context = LocalContext.current
    LaunchedEffect(fixtureKey, attempt) {
        loading = true
        val loaded = RemoteData.fixtures().orEmpty()
        val found = loaded.firstOrNull { MatchAlerts.fixtureKey(it) == fixtureKey }
        fixture = found
        val dict = GameDetailsSource.load()
        details = found?.gameId?.trim()?.takeUnless { it.isBlank() }?.let { id -> dict?.get(id) }

        if (found != null) {
            val tables = RemoteData.standings().orEmpty()
            val followed = runCatching { SeedRepository.matches(context) }.getOrDefault(emptyList())
            homeSide = sideTableFor(
                teamName = found.home,
                profile = profileFor(followed, found.home, found.homeAr),
                standing = standingRowFor(tables, found.home, found.homeAr),
                venueHint = null,
            )
            awaySide = sideTableFor(
                teamName = found.away,
                profile = profileFor(followed, found.away, found.awayAr),
                standing = standingRowFor(tables, found.away, found.awayAr),
                venueHint = null,
            )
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
                    homeSide = homeSide,
                    awaySide = awaySide,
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
    homeSide: SideTable?,
    awaySide: SideTable?,
    modifier: Modifier = Modifier,
) {
    val homeName = matchTeamName(fixture.home, fixture.homeAr)
    val awayName = matchTeamName(fixture.away, fixture.awayAr)

    val context = LocalContext.current
    val platformName = remember(fixture.channel, fixture.platformAr) {
        fixture.platformAr?.trim()?.takeUnless { it.isBlank() }
            ?: PlatformCatalog.platformForChannel(
                platforms = PlatformCatalog.load(context),
                channel = fixture.channel,
            )?.let { "منصة " + it.nameAr }
    }
    val venueLabel = details?.venueLabel?.trim()?.takeUnless { it.isBlank() }
        ?: fixture.venue?.trim()?.takeUnless { it.isBlank() }
    val satelliteLine = satellitesLabel(fixture.satellites)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        RefMatchCard(
            data = refCardForFixture(fixture, details),
            modifier = Modifier.fillMaxWidth(),
        )

        ChannelsBar(
            channels = listOfNotNull(
                fixture.channel?.trim()?.takeUnless { it.isBlank() },
                fixture.channelEn?.trim()?.takeUnless { it.isBlank() }
                    ?.takeIf { english -> english != fixture.channel?.trim() },
            ),
            platform = platformName,
            satellite = satelliteLine,
        )

        FixtureReminder(
            fixture = fixture,
            homeName = homeName,
            awayName = awayName,
        )

        TvSafeScroll(modifier = Modifier.fillMaxWidth().weight(1f)) {
            LineupCard(
                lineup = details?.lineup,
                lineupsAvailable = details?.lineupsAvailable == true,
                homeName = homeName,
                awayName = awayName,
            )

            SideTablesRow(
                home = homeSide ?: SideTable("", emptyList(), null, null, null, null),
                away = awaySide ?: SideTable("", emptyList(), null, null, null, null),
            )

            TopPlayersCard(details = details)

            MatchEventsCard(
                fixture = fixture,
                homeName = homeName,
                awayName = awayName,
            )

            FixtureInfoCard(
                title = "بيانات المباراة",
                lines = listOfNotNull(
                    "البطولة: ${fixtureCompetitionOf(fixture)}",
                    "الموعد: ${fixtureDateLine(fixture)}",
                    "الحالة: ${fixtureStateLabel(fixture)}",
                    fixture.channel?.trim()?.takeUnless { it.isBlank() }?.let { "القناة: $it" },
                    fixture.channelEn?.trim()?.takeUnless { it.isBlank() }?.let { "القناة بالإنجليزي: $it" },
                    platformName?.let { "المنصة: $it" },
                    venueLabel?.let { "الملعب: $it" },
                    details?.refereeLabel?.let { "الحكم: $it" },
                    satelliteLine?.let { "القمر والتردد: $it" },
                ),
            )
        }
    }
}

@Composable
private fun FixtureBanner(
    fixture: Fixture,
    homeName: String,
    awayName: String,
    commentator: String?,
    platform: String?,
    venue: String?,
    satellite: String?,
) {
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    val channel = fixture.channel?.trim()?.takeUnless { it.isBlank() }
    val firstLine = listOfNotNull(
        commentator?.trim()?.takeUnless { it.isBlank() }?.let { "🎙 " + it },
        channel?.let { "📺 " + it },
    ).joinToString(" · ")
    val secondLine = listOfNotNull(
        platform?.trim()?.takeUnless { it.isBlank() }?.let { "📱 " + it },
        venue?.trim()?.takeUnless { it.isBlank() }?.let { "🏟 " + it },
        satellite?.trim()?.takeUnless { it.isBlank() }?.let { "📡 " + it },
    ).joinToString(" · ")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardNavy, shape)
            .border(1.dp, Gold.copy(alpha = 0.35f), shape)
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S4),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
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
                text = homeName,
                color = SoftWhite,
                fontSize = BannerTeamSize,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = fixtureScoreOrTime(fixture),
                color = Gold,
                fontSize = BannerScoreSize,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(min = 64.dp),
            )
            Text(
                text = awayName,
                color = SoftWhite,
                fontSize = BannerTeamSize,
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

        BannerMetaLine(firstLine)
        BannerMetaLine(secondLine)
    }
}

@Composable
private fun BannerMetaLine(text: String) {
    if (text.isBlank()) return
    Text(
        text = text,
        color = Muted,
        fontSize = MetaSize,
        lineHeight = MetaLine,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun LineupCard(
    lineup: GameLineup?,
    lineupsAvailable: Boolean,
    homeName: String,
    awayName: String,
) {
    if (lineup == null || !lineup.isComplete) {
        Text(
            text = "التشكيل مش متاح",
            color = Muted,
            fontSize = MetaSize,
            lineHeight = MetaLine,
            maxLines = 1,
            softWrap = false,
        )
        return
    }

    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardNavy, shape)
            .border(1.dp, Line, shape)
            .padding(SaqoulaSpace.S8),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            Text(
                text = "التشكيل",
                color = Gold,
                fontSize = SaqoulaType.body,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            lineup?.formation?.let { formation ->
                Text(
                    text = formation,
                    color = SoftWhite,
                    fontSize = MetaSize,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = homeName + " × " + awayName,
                color = Muted,
                fontSize = MetaSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        LineupPitch(lineup = lineup, homeName = homeName, awayName = awayName)
    }
}

@Composable
private fun LineupPitch(lineup: GameLineup, homeName: String, awayName: String) {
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
                    fontSize = 10.sp,
                    lineHeight = 11.sp,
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

@Composable
private fun TopPlayersCard(details: GameDetails?) {
    val players = remember(details) { topPlayers(details) }
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardNavy, shape)
            .border(1.dp, Line, shape)
            .padding(SaqoulaSpace.S8),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        Text(
            text = "أهم اللاعبين",
            color = Gold,
            fontSize = SaqoulaType.body,
            fontWeight = FontWeight.Bold,
        )

        if (players.isEmpty()) {
            Text(
                text = "مفيش أرقام لاعبين متاحة للمباراة دي",
                color = Muted,
                fontSize = SaqoulaType.body,
            )
            return@Column
        }

        players.forEach { player ->
            TopPlayerLine(player)
        }
    }
}

@Composable
private fun TopPlayerLine(player: PlayerStat) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(30.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Text(
            text = player.name,
            color = SoftWhite,
            fontSize = SaqoulaType.body,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "${player.goals} هدف • ${player.assists} أسيست",
            color = Muted,
            fontSize = MetaSize,
            maxLines = 1,
        )
        player.rating?.let { rating ->
            val color = if (rating >= 7.0) Success else Live
            Text(
                text = String.format(Locale.US, "%.1f", rating),
                color = color,
                fontSize = SaqoulaType.body,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(40.dp),
            )
        }
    }
}

internal data class PlayerStat(
    val name: String,
    val goals: Int,
    val assists: Int,
    val rating: Double?,
)

private class PlayerTally(val name: String) {
    var goals: Int = 0
    var assists: Int = 0
    var rating: Double? = null
}

private fun topPlayers(details: GameDetails?, limit: Int = 5): List<PlayerStat> {
    if (details == null) return emptyList()
    val tallies = LinkedHashMap<String, PlayerTally>()

    fun tally(key: String, name: String): PlayerTally = tallies.getOrPut(key) { PlayerTally(name) }

    details.goals.forEach { goal ->
        if (goal.ownGoal) return@forEach
        tally(goal.playerId ?: goal.displayName, goal.displayName).goals += 1
        val assistName = goal.assistAr?.trim()?.takeUnless { it.isBlank() }
            ?: goal.assist?.trim()?.takeUnless { it.isBlank() }
        if (assistName != null) tally(assistName, assistName).assists += 1
    }

    tallies.forEach { (key, value) -> value.rating = details.ratings[key] }

    return tallies.values
        .filter { it.goals > 0 || it.assists > 0 || it.rating != null }
        .sortedByDescending { tally ->
            (tally.rating ?: 0.0) + tally.goals * 2.0 + tally.assists * 1.5
        }
        .take(limit)
        .map { PlayerStat(name = it.name, goals = it.goals, assists = it.assists, rating = it.rating) }
}

@Composable
private fun MatchEventsCard(
    fixture: Fixture,
    homeName: String,
    awayName: String,
) {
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
            .padding(SaqoulaSpace.S8),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "أحداث المباراة",
                color = Gold,
                fontSize = SaqoulaType.body,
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

                loading -> Text(
                    text = "بنجيب الأحداث…",
                    color = Muted,
                    fontSize = MetaSize,
                )
            }
        }

        when {
            currentFeed != null && currentFeed.events.isNotEmpty() ->
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Column(verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4)) {
                        currentFeed.events.forEach { event ->
                            MatchEventRow(
                                event = event,
                                teamName = if (event.side == MatchEventSide.HOME) homeName else awayName,
                            )
                        }
                    }
                }

            loading -> Text(
                text = "بنجيب الأحداث…",
                color = Muted,
                fontSize = MetaSize,
            )

            unreachable -> Text(
                text = "مش قادر أجيب أحداث المباراة دلوقتي",
                color = Muted,
                fontSize = MetaSize,
            )

            else -> Text(
                text = "مفيش أحداث لسه",
                color = SoftWhite,
                fontSize = SaqoulaType.body,
            )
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
            .padding(horizontal = SaqoulaSpace.S8, vertical = 2.dp),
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
                fontWeight = if (event.kind == MatchEventKind.GOAL) FontWeight.Bold else FontWeight.Normal,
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
            text = teamName,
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

            MatchEventKind.OTHER -> Text(
                text = "•",
                color = Muted,
                fontSize = 12.sp,
            )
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
    MatchEventKind.SUBSTITUTION -> event.player?.let { "دخل: $it" } ?: "تبديل"
    else -> event.player?.trim().takeUnless { it.isNullOrBlank() }
        ?: event.apiName?.let { "حدث: $it" }
        ?: "حدث"
}

private fun eventSecondary(event: MatchEvent): String = when (event.kind) {
    MatchEventKind.GOAL -> buildString {
        append(if (event.penalty) "هدف من ضربة جزاء" else "هدف")
        event.partner?.let { append(" • صناعة: $it") }
    }

    MatchEventKind.PENALTY_MISS -> "ضربة جزاء ضائعة"
    MatchEventKind.YELLOW_CARD -> "كارت أصفر"
    MatchEventKind.RED_CARD -> "كارت أحمر"
    MatchEventKind.SUBSTITUTION -> event.partner?.let { "خرج: $it" } ?: "تبديل"
    MatchEventKind.OTHER -> event.apiName ?: "حدث"
}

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

@Composable
private fun FixtureInfoCard(title: String, lines: List<String>) {
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardNavy, shape)
            .border(1.dp, Line, shape)
            .padding(SaqoulaSpace.S8),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = title,
            color = Gold,
            fontSize = SaqoulaType.body,
            fontWeight = FontWeight.Bold,
        )
        lines.forEach { line ->
            Text(
                text = line,
                color = SoftWhite,
                fontSize = MetaSize,
                lineHeight = MetaLine,
            )
        }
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
    fixture.competitionAr?.trim().takeUnless { it.isNullOrBlank() }
        ?: fixture.competition?.trim().takeUnless { it.isNullOrBlank() }
        ?: "بطولة"

private fun fixtureDateLine(fixture: Fixture): String {
    val kickoff = fixture.kickoffAt() ?: return "الموعد لسه مش معروف"
    return matchFullFormat.format(kickoff)
}

private fun fixtureScoreOrTime(fixture: Fixture): String {
    val home = fixture.homeScore
    val away = fixture.awayScore
    if (home != null && away != null) return "$home - $away"
    val kickoff = fixture.kickoffAt() ?: return "—"
    return fixtureDetailClock.format(kickoff)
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

@Composable
private fun ChannelsBar(
    channels: List<String>,
    platform: String?,
    satellite: String?,
) {
    val platformLine = platform?.trim()?.takeUnless { it.isBlank() }
    val satelliteLine = satellite?.trim()?.takeUnless { it.isBlank() }
    if (channels.isEmpty() && platformLine == null && satelliteLine == null) return

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (channels.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            ) {
                channels.forEach { name ->
                    ChannelChip(name = name)
                }
            }
        }
        Text(
            text = listOfNotNull(
                platformLine?.let { "📱 " + refLtr(it) },
                satelliteLine?.let { "📡 " + refLtr(it) },
            ).joinToString(" · "),
            color = Muted,
            fontSize = MetaSize,
            lineHeight = MetaLine,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun ChannelChip(name: String) {
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)
    Row(
        modifier = Modifier
            .background(CardNavy, shape)
            .border(1.dp, Line, shape)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(ChannelIconSize)
                .background(CardNavyHigh, RoundedCornerShape(4.dp))
                .border(1.dp, Gold.copy(alpha = 0.35f), RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.trim().take(1),
                color = Gold,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
        }
        Text(
            text = refLtr(name),
            color = SoftWhite,
            fontSize = MetaSize,
            lineHeight = MetaLine,
            maxLines = 1,
            softWrap = false,
        )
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
                (!arabic.isNullOrBlank() && row.teamAr?.trim()?.equals(arabic.trim(), ignoreCase = true) == true)
        }?.let { return it }
    }
    return null
}
