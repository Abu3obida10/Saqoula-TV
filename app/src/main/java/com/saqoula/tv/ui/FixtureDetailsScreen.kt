package com.saqoula.tv.ui

import androidx.compose.foundation.layout.PaddingValues

import androidx.compose.ui.zIndex

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.saqoula.tv.data.FixtureSatellite
import com.saqoula.tv.data.MatchChannel
import com.saqoula.tv.data.GameCard
import com.saqoula.tv.data.GameDetails
import com.saqoula.tv.data.GameDetailsSource
import com.saqoula.tv.data.GameGoal
import com.saqoula.tv.data.GameStatLine
import com.saqoula.tv.data.GoalClip
import com.saqoula.tv.data.GoalClipsRepository
import com.saqoula.tv.data.GoalLink
import com.saqoula.tv.data.MatchEvent
import com.saqoula.tv.data.MatchEventKind
import com.saqoula.tv.data.MatchEventSide
import com.saqoula.tv.data.MatchEventsFeed
import com.saqoula.tv.data.MatchExtrasSource
import com.saqoula.tv.data.MatchPageExtras
import com.saqoula.tv.data.PlayerStatRow
import com.saqoula.tv.data.PlatformCatalog
import com.saqoula.tv.data.ResultDetails
import com.saqoula.tv.data.ResultEvent
import com.saqoula.tv.data.ResultsDetailsSource
import com.saqoula.tv.data.SaqoulaSettings
import com.saqoula.tv.data.ScorerCompetition
import com.saqoula.tv.data.ScorerStats
import com.saqoula.tv.data.SeedRepository
import com.saqoula.tv.data.StandingRow
import com.saqoula.tv.data.TeamMatch
import com.saqoula.tv.data.TeamProfile
import com.saqoula.tv.data.TeamProfiles
import com.saqoula.tv.data.cleanName
import com.saqoula.tv.data.normalizeArabic
import com.saqoula.tv.data.findTick
import com.saqoula.tv.data.hasArabicLetters
import com.saqoula.tv.data.kickoffAt
import com.saqoula.tv.data.overlay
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState

/**
 * 0.74.0 — صفحة تفاصيل المباراة اتكتبت من جديد واتغنت بالكامل:
 *
 * - بانر: الفريقين + الشعارين 56dp + النتيجة أو العدّاد التنازلي 36sp بيتحدث
 *   كل ثانية + البطولة + حالة المباراة.
 * - شريط أرقام سريعة 6 خانات: الوقت · الملعب · الحكم · المعلق · القناة · الحضور.
 * - 3 أعمدة بعرض الشاشة تحت البانر: معلومات المباراة (يمين) · القنوات الناقلة
 *   بالقمر والتردد وزر «شاهد» (وسط) · التشكيل الأساسي بالنص العربي، أو آخر 5
 *   مباريات لو التشكيل مش نازل (شمال).
 * - الأهداف والبطاقات والبدلاء، ثم أحداث المباراة (أهداف وتبديلات) من
 *   results_details.json أو بث 365scores، ثم الإحصائيات بالشرايط، والمواجهات
 *   وحالة الفريقين، ثم ترتيب الفريقين بأرقامهم، وآخر 5 مباريات.
 * - أي قسم مفيش له بيانات بيتشال خالص — مفيش كارت فاضي ولا صف «—».
 * - الاستاد بالعربي: venue_ar الأول، وبعده خريطة الاستادات المعروفة، وبعدها
 *   الإنجليزي 8sp LTR صغير (مش وسط الكلام).
 */
private val detailsClock: java.time.format.DateTimeFormatter =
    java.time.format.DateTimeFormatter.ofPattern("h:mm a", matchLocale).withLocale(matchLocale)

private const val EVENT_REFRESH_MS = 30_000L

private val DetailsHeaderHeight = HEADER_HEIGHT_DP.dp
private val SectionTitleSize = 13.sp
private val MetaSize = 12.sp
private val MetaLine = 15.sp
private val LabelSize = 10.sp
private val BannerLogoSize = 56.dp
private val CountdownSize = 36.sp
private val GridHeight = 310.dp

/** أسماء الاستادات اللي بتيجي إنجليزي من 365scores — عربي معروف ومنسق. */
private val venueArabicNames: Map<String, String> = mapOf(
    "maydan tamweel aloula" to "ملعب تمويل الأولى",
    "stadio renato dall'ara" to "ملعب ريناتو دالارا",
    "stadio benito stirpe" to "ملعب بينيتو ستيربي",
    "san siro" to "ملعب سان سيرو",
    "giuseppe meazza" to "ملعب جوزيبي مياتزا",
    "santiago bernabeu" to "ملعب سانتياغو برنابيو",
    "estadio santiago bernabeu" to "ملعب سانتياغو برنابيو",
    "spotify camp nou" to "ملعب كامب نو",
    "camp nou" to "ملعب كامب نو",
    "old trafford" to "ملعب أولد ترافورد",
    "cairo international stadium" to "استاد القاهرة الدولي",
    "borg el arab stadium" to "استاد برج العرب",
    "king fahd stadium" to "ملعب الملك فهد",
    "king abdullah sports city" to "مدينة الملك عبدالله الرياضية",
    "al-awwal park" to "ملعب الأول بارك",
    "prince faisal bin fahd stadium" to "ملعب الأمير فيصل بن فهد",
    "jassim bin hamad stadium" to "ملعب جاسم بن حمد",
    "stade de france" to "ملعب فرنسا",
    "wembley stadium" to "ملعب ويمبلي",
    "allianz stadium" to "ملعب أليانز",
    "signal iduna park" to "ملعب سيغنال إيدونا بارك",
    "olympiastadion berlin" to "الاستاد الأولمبي ببرلين",
    "thani bin jassim stadium" to "ملعب ثاني بن جاسم",
    "prince mohammed bin fahd stadium" to "ملعب الأمير محمد بن فهد",
)

/** 0.90.20: كاش جلسة لملفات الداتا التقيلة — الرجوع لنفس المباراة يبقى فوري. */
private object DetailsSession {
    val detailsByGame = java.util.concurrent.ConcurrentHashMap<String, GameDetails>()
    val resultsByGame = java.util.concurrent.ConcurrentHashMap<String, ResultDetails>()
    val extrasByGame = java.util.concurrent.ConcurrentHashMap<String, MatchPageExtras>()
    @Volatile var form: Map<String, List<TeamMatch>> = emptyMap()
    @Volatile var recent: List<TeamMatch> = emptyList()
    @Volatile var standings: List<CompetitionTable> = emptyList()
    @Volatile var clips: List<GoalClip>? = null
    @Volatile var loadedForms: Boolean = false
}

@Composable
fun FixtureDetailsScreen(
    fixtureKey: String,
    onBack: () -> Unit,
    onOpenChannels: (String?) -> Unit = {},
) {
    BackHandler { onBack() }

    var fixture by remember(fixtureKey) { mutableStateOf<Fixture?>(null) }
    var details by remember(fixtureKey) { mutableStateOf<GameDetails?>(null) }
    var results by remember(fixtureKey) { mutableStateOf<ResultDetails?>(null) }
    var homeProfile by remember(fixtureKey) { mutableStateOf<TeamProfile?>(null) }
    var awayProfile by remember(fixtureKey) { mutableStateOf<TeamProfile?>(null) }
    var homeStanding by remember(fixtureKey) { mutableStateOf<StandingRow?>(null) }
    var awayStanding by remember(fixtureKey) { mutableStateOf<StandingRow?>(null) }
    var loading by remember(fixtureKey) { mutableStateOf(true) }
    var detailsPending by remember(fixtureKey) { mutableStateOf(true) }
    var attempt by remember(fixtureKey) { mutableStateOf(0) }
    // 0.74.0: أهداف المباراة كفيديو (goal_clips.json) والمشغّل الداخلي.
    var goalClips by remember(fixtureKey) { mutableStateOf<List<GoalClip>>(emptyList()) }
    var playingClip by remember(fixtureKey) { mutableStateOf<GoalClip?>(null) }

    val context = LocalContext.current
    LaunchedEffect(fixtureKey, attempt) {
        loading = true
        detailsPending = true
        val found = withContext(Dispatchers.IO) {
            runCatching {
                RemoteData.fixtures().orEmpty()
                    .firstOrNull { MatchAlerts.fixtureKey(it) == fixtureKey }
            }.getOrNull()
        }
        fixture = found
        // 0.90.20: أول إطار يعرض الأسماء والنتيجة/الموعد والقناة والملعب من الكاش فورًا.
        loading = false
        if (found == null) {
            detailsPending = false
            return@LaunchedEffect
        }
        val gameId = found.gameId?.trim()?.takeUnless { it.isBlank() }

        // التفاصيل التقيلة (الأحداث · التشكيل · الإحصائيات) — كاش الجلسة الأول وبعده الخلفية.
        val cachedDetails = gameId?.let { DetailsSession.detailsByGame[it] }
        if (cachedDetails != null) {
            details = cachedDetails
        } else if (gameId != null) {
            val loaded = withContext(Dispatchers.IO) {
                runCatching { GameDetailsSource.load()?.get(gameId) }.getOrNull()
            }
            if (loaded != null) {
                DetailsSession.detailsByGame[gameId] = loaded
                details = loaded
            }
        }
        val cachedResults = gameId?.let { DetailsSession.resultsByGame[it] }
        if (cachedResults != null) {
            results = cachedResults
        } else if (gameId != null) {
            val loaded = withContext(Dispatchers.IO) {
                runCatching { ResultsDetailsSource.load(gameId) }.getOrNull()
            }
            if (loaded != null) {
                DetailsSession.resultsByGame[gameId] = loaded
                results = loaded
            }
        }
        detailsPending = false

        if (DetailsSession.standings.isEmpty()) {
            DetailsSession.standings = withContext(Dispatchers.IO) {
                runCatching { RemoteData.standings() }.getOrNull().orEmpty()
            }
        }
        val tables = DetailsSession.standings
        if (!DetailsSession.loadedForms) {
            val forms = withContext(Dispatchers.IO) {
                val form = runCatching { TeamProfiles.teamForm() }.getOrNull().orEmpty()
                val recent = runCatching { TeamProfiles.recentResults() }.getOrNull().orEmpty()
                form to recent
            }
            DetailsSession.form = forms.first
            DetailsSession.recent = forms.second
            DetailsSession.loadedForms = true
        }
        val followed = withContext(Dispatchers.IO) {
            runCatching { SeedRepository.matches(context) }.getOrDefault(emptyList())
        }
        val homeFull = withContext(Dispatchers.IO) {
            runCatching { profileFor(followed, found.home, found.homeAr) }.getOrNull()
        }
        val awayFull = withContext(Dispatchers.IO) {
            runCatching { profileFor(followed, found.away, found.awayAr) }.getOrNull()
        }
        homeProfile = withFallbackMatches(
            homeFull,
            listOfNotNull(found.home, found.homeAr),
            DetailsSession.form,
            DetailsSession.recent,
        )
        awayProfile = withFallbackMatches(
            awayFull,
            listOfNotNull(found.away, found.awayAr),
            DetailsSession.form,
            DetailsSession.recent,
        )
        homeStanding = standingRowFor(tables, found.home, found.homeAr)
        awayStanding = standingRowFor(tables, found.away, found.awayAr)
        // 0.74.0: game_id الأول، وإلا الفريق + نفس اليوم ± يوم (GoalLink).
        val everyClip = DetailsSession.clips ?: withContext(Dispatchers.IO) {
            runCatching { GoalClipsRepository.all() }.getOrDefault(emptyList())
        }.also { DetailsSession.clips = it }
        goalClips = GoalLink.forFixture(
            clips = everyClip,
            gameId = found.gameId,
            teamNames = listOfNotNull(found.homeAr, found.awayAr, found.home, found.away),
            kickoff = found.kickoff,
        )
    }

    val current = fixture
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(current != null) {
        if (current != null) {
            delay(160L)
            runCatching { firstFocus.requestFocus() }
        }
    }
    val headerHidden = rememberHeaderHidden(listState)

    Box(modifier = Modifier.fillMaxSize()) {
    GradientBackdrop {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(DetailsHeaderHeight)
                    .align(Alignment.TopStart)
                    .zIndex(1f)
                    .collapseOnScroll(headerHidden)
                    .clipToBounds()
                    .background(DeepNavy)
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
                    AutoSizeText(
                        text = current?.let { fixtureDateLine(it) } ?: "من كل المباريات",
                        color = Muted,
                        fontSize = LabelSize,
                        lineHeight = 12.sp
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
                    modifier = Modifier.padding(top = DetailsHeaderHeight + SaqoulaSpace.S8),
                )

                current == null -> ErrorPanelState(
                    title = "المباراة مش واصلة",
                    message = FriendlyError.noConnection(),
                    modifier = Modifier.fillMaxSize().padding(top = DetailsHeaderHeight + SaqoulaSpace.S8),
                    onRetry = { attempt += 1 },
                )

                else -> FixtureDetailsBody(
                    fixture = current,
                    details = details,
                    results = results,
                    detailsPending = detailsPending,
                    onOpenChannels = onOpenChannels,
                    clips = goalClips,
                    onPlayClip = { playingClip = it },
                    homeProfile = homeProfile,
                    awayProfile = awayProfile,
                    homeStanding = homeStanding,
                    awayStanding = awayStanding,
                    listState = listState,
                    firstFocus = firstFocus,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

        // 0.74.0: المشغّل الداخلي فوق الصفحة — رجوع واحد بيرجع للتفاصيل.
        val playing = playingClip
        if (playing != null) {
            GoalClipPlayerScreen(
                clips = goalClips,
                startClipId = playing.id,
                onBack = { playingClip = null },
            )
        }
    }
}

@Composable
private fun FixtureDetailsBody(
    fixture: Fixture,
    details: GameDetails?,
    results: ResultDetails?,
    detailsPending: Boolean = false,
    onOpenChannels: (String?) -> Unit = {},
    clips: List<GoalClip> = emptyList(),
    onPlayClip: (GoalClip) -> Unit = {},
    homeProfile: TeamProfile?,
    awayProfile: TeamProfile?,
    homeStanding: StandingRow?,
    awayStanding: StandingRow?,
    listState: LazyListState,
    firstFocus: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    val homeName = matchTeamName(fixture.home, fixture.homeAr)
    val awayName = matchTeamName(fixture.away, fixture.awayAr)
    val context = LocalContext.current
    // 0.90.30: أسماء اللاعبين بتتحمّل على خيط الخلفية؛ بنقرا الجاهزية عشان الشاشة تتحدث لما تخلص.
    val namesReady = PlayerNames.ensureLoaded(context)

    val platform = remember(fixture.channel, fixture.channelEn, fixture.platformAr) {
        cleanName(fixture.platformAr)
            ?: PlatformCatalog.platformForChannel(
                platforms = PlatformCatalog.load(context),
                channel = fixture.channel ?: fixture.channelEn,
            )?.nameAr
    }
    val channel = channelLabel(fixture.channel, fixture.channelEn)
    val channelEn = cleanName(fixture.channelEn)
    val satLines = satelliteLines(fixture.satellites)
    val commentator = cleanName(fixture.commentator) ?: details?.commentatorLabel
    val referee = details?.refereeLabel ?: results?.refereeLabel ?: cleanName(fixture.referee)
    val attendance = details?.attendanceLabel ?: results?.attendanceLabel

    val venueRaw = details?.venueLabel ?: results?.venueLabel ?: cleanName(fixture.venue)
    val venueAr = cleanName(venueRaw)?.takeIf { hasArabicLetters(it) } ?: venueArabicName(venueRaw)
    val venueEn = if (venueAr == null) venueRaw else null
    val venueLine = venueAr ?: venueEn

    val clock = fixture.kickoffAt()?.let { cairoClockText(it) }
    val competition = fixtureCompetitionOf(fixture)

    val goals = details?.goals.orEmpty()
    val cards = details?.cards.orEmpty()
    val resultEvents = results?.matchEvents.orEmpty()

    // 0.90.20: بث 365scores بيتجاب مرة واحدة للصفحة: منه الأحداث الحية والتشكيلة
    // الكاملة (formation + role + line + field positions) لكل مباراة ليها gameId،
    // حتى لو game_details ما فيهاش تشكيلة (زي المباريات المنتهية).
    val gameId = fixture.gameId?.trim().takeUnless { it.isNullOrBlank() }
    val liveNow = fixtureIsLive(fixture)
    var feed by remember(gameId) { mutableStateOf<MatchEventsFeed?>(null) }
    var feedLoading by remember(gameId) { mutableStateOf(gameId != null) }
    var feedUnreachable by remember(gameId) { mutableStateOf(false) }
    LaunchedEffect(gameId, liveNow) {
        if (gameId == null) {
            feedLoading = false
            return@LaunchedEffect
        }
        while (true) {
            val loaded = RemoteData.matchEvents(gameId)
            if (loaded != null) {
                feed = loaded
                feedUnreachable = false
            } else if (feed == null) {
                feedUnreachable = true
            }
            feedLoading = false
            if (!liveNow) break
            if (loaded != null && !loaded.isLive) break
            delay(EVENT_REFRESH_MS)
        }
    }

    val lineup = details?.lineup?.takeIf { it.home.isNotEmpty() || it.away.isNotEmpty() }
        ?: feed?.lineup?.takeIf { it.home.isNotEmpty() || it.away.isNotEmpty() }
    val stats = details?.stats.orEmpty().ifEmpty { results?.stats.orEmpty() }
    val timeline = remember(goals, cards, resultEvents, feed, clips, homeName, awayName, namesReady) {
        buildTimelineEvents(goals, cards, resultEvents, feed, homeName, awayName, clips)
    }
    val marks = remember(timeline) { buildLineupMarks(timeline) }

    var extras by remember(fixture.gameId) {
        mutableStateOf(
            fixture.gameId?.trim()?.takeUnless { it.isBlank() }
                ?.let { DetailsSession.extrasByGame[it] } ?: MatchPageExtras(),
        )
    }
    var extrasPending by remember(fixture.gameId) { mutableStateOf(extras.isEmpty) }
    LaunchedEffect(fixture.gameId) {
        val key = fixture.gameId?.trim()?.takeUnless { it.isBlank() }
        if (key != null && DetailsSession.extrasByGame.containsKey(key)) {
            extras = DetailsSession.extrasByGame.getValue(key)
            extrasPending = false
            return@LaunchedEffect
        }
        extrasPending = true
        val loaded = withContext(Dispatchers.IO) {
            runCatching { MatchExtrasSource.load(fixture.gameId) }.getOrDefault(MatchPageExtras())
        }
        if (key != null && !loaded.isEmpty) DetailsSession.extrasByGame[key] = loaded
        extras = loaded
        extrasPending = false
    }
    val extrasForUi = if (stats.isNotEmpty() && extras.stats.isNotEmpty()) {
        extras.copy(stats = emptyList())
    } else {
        extras
    }

    // 0.87.0: أول 3 هدافين لكل فريق من ملف هدافين البطولة (scorers_index → scorers_<id>.json).
    // لو البطولة مالّهاش ملف، الكارت بيختفي خالص.
    var teamScorers by remember(fixture.gameId) {
        mutableStateOf<Map<String, List<PlayerStatRow>>>(emptyMap())
    }
    var teamAssisters by remember(fixture.gameId) {
        mutableStateOf<Map<String, List<PlayerStatRow>>>(emptyMap())
    }
    LaunchedEffect(fixture.gameId, homeName, awayName) {
        // 0.90.30: كل القراءة والتحليل على خيط IO — الشاشة تفضل مستجيبة للريموت وهي بتجيب الهدافين.
        val next = withContext(Dispatchers.IO) {
            runCatching {
                val competitions = ScorerStats.competitions(context)
                val competition = scorersCompetitionFor(fixture, competitions) ?: return@runCatching null
                val table = ScorerStats.load(context, competition) ?: return@runCatching null
                val homeRows = topScorersFor(
                    table.rows,
                    listOfNotNull(cleanName(fixture.homeAr), cleanName(fixture.home), cleanName(homeName)),
                )
                val awayRows = topScorersFor(
                    table.rows,
                    listOfNotNull(cleanName(fixture.awayAr), cleanName(fixture.away), cleanName(awayName)),
                )
                val homeAssists = topAssistersFor(table.rows, listOfNotNull(cleanName(fixture.homeAr), cleanName(fixture.home), cleanName(homeName)))
                val awayAssists = topAssistersFor(table.rows, listOfNotNull(cleanName(fixture.awayAr), cleanName(fixture.away), cleanName(awayName)))
                if (homeRows.isEmpty() && awayRows.isEmpty() && homeAssists.isEmpty() && awayAssists.isEmpty()) null
                else (mapOf("home" to homeRows, "away" to awayRows) to mapOf("home" to homeAssists, "away" to awayAssists))
            }.getOrNull()
        }
        if (next != null) {
            teamScorers = next.first
            teamAssisters = next.second
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.clipToBounds(),
        contentPadding = PaddingValues(top = DetailsHeaderHeight + SaqoulaSpace.S8, bottom = SaqoulaSpace.S4),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        item(key = "banner") {
            BannerSection(fixture = fixture, homeName = homeName, awayName = awayName)
        }

        item(key = "grid") {
            DetailsGrid(
                competition = competition,
                venueLine = venueLine,
                venueEn = venueEn,
                referee = referee,
                attendance = attendance,
                clock = clock,
                channel = channel,
                channelEn = channelEn,
                satLines = satLines,
                commentator = commentator,
                platform = platform,
                homeName = homeName,
                awayName = awayName,
                channels = cleanMatchChannels(fixture),
                homeProfile = homeProfile,
                awayProfile = awayProfile,
                onOpenChannels = onOpenChannels,
                firstFocus = firstFocus,
            )
        }

        if (lineup != null && (lineup.home.isNotEmpty() || lineup.away.isNotEmpty())) {
            item(key = "lineupPitch") {
                LineupPitchCard(
                    lineup = lineup,
                    homeName = homeName,
                    awayName = awayName,
                    homeMarks = marks.first,
                    awayMarks = marks.second,
                )
            }
        } else if (lineup == null && feedLoading && gameId != null) {
            item(key = "lineupPitchLoading") {
                DetailSection(title = "التشكيل") {
                    Text(text = "بنجيب التشكيل…", color = Muted, fontSize = MetaSize)
                }
            }
        }

        item(key = "reminder") { FixtureReminderCard(fixture, homeName, awayName) }

        if (teamScorers.isNotEmpty() || teamAssisters.isNotEmpty()) {
            item(key = "teamScorers") {
                TeamScorersCard(
                    homeName = homeName,
                    awayName = awayName,
                    homeScorers = teamScorers["home"].orEmpty(),
                    awayScorers = teamScorers["away"].orEmpty(),
                    homeAssisters = teamAssisters["home"].orEmpty(),
                    awayAssisters = teamAssisters["away"].orEmpty(),
                )
            }
        }

        // 0.90.1: تايملاين واحد لأحداث المباراة (أهداف · بطاقات · تبديلات) من كل المصادر
        // مع dedupe موحّد (دقيقة + نوع + لاعب + فريق) — كل حدث مرة واحدة بس وزر ▶ لكل هدف.
        if (fixtureIsLive(fixture) || fixture.status == "finished") {
            item(key = "events") {
                MatchEventsCard(
                    fixture = fixture,
                    homeName = homeName,
                    awayName = awayName,
                    events = timeline,
                    feed = feed,
                    loading = feedLoading,
                    unreachable = feedUnreachable,
                    clips = clips,
                    onPlayClip = onPlayClip,
                )
            }
        }

        if (stats.isNotEmpty()) {
            item(key = "stats") { StatsSection(stats, homeName, awayName) }
        }

        matchExtrasItems(extras = extrasForUi, homeName = homeName, awayName = awayName)

        // 0.90.20: هيكل خفيف لحد ما التفاصيل التقيلة توصل (بدل شاشة فاضية) — وآخر 5 مرة واحدة بس.
        if (detailsPending || (extrasPending && extras.isEmpty)) {
            item(key = "skeleton") { DetailsSkeleton() }
        }

        if (homeStanding != null || awayStanding != null) {
            item(key = "standings") {
                DetailSection(title = "ترتيب الفريقين") {
                    StandingDetailLine(homeName, homeStanding, Gold)
                    StandingDetailLine(awayName, awayStanding, Muted)
                }
            }
        }
    }
}

// ------------------------------------------------------------------
// البانر والعدّاد
// ------------------------------------------------------------------

@Composable
private fun BannerSection(fixture: Fixture, homeName: String, awayName: String) {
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
    val clock = fixture.kickoffAt()?.let { cairoClockText(it) }

    DetailSection(title = null, focusable = false) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
        ) {
            RemoteImage(
                url = ClubDirectory.logoFor(fixture.homeAr, fixture.home),
                size = BannerLogoSize,
                letter = homeName.take(1),
            )
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End,
            ) {
                AutoSizeText(
                    text = refLtr(homeName),
                    color = SoftWhite,
                    fontSize = 20.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End
                )
                Text(
                    text = "صاحب الأرض",
                    color = Muted,
                    fontSize = LabelSize,
                    maxLines = 1,
                    textAlign = TextAlign.End,
                )
            }
            ScoreOrCountdown(
                fixture = fixture,
                score = score,
                clock = clock,
                overlay = overlay,
            )
            Column(modifier = Modifier.weight(1f)) {
                AutoSizeText(
                    text = refLtr(awayName),
                    color = SoftWhite,
                    fontSize = 20.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Start
                )
                Text(
                    text = "الضيف",
                    color = Muted,
                    fontSize = LabelSize,
                    maxLines = 1,
                    textAlign = TextAlign.Start,
                )
            }
            RemoteImage(
                url = ClubDirectory.logoFor(fixture.awayAr, fixture.away),
                size = BannerLogoSize,
                letter = awayName.take(1),
            )
        }
    }
}

/** النتيجة لو بدأت/خلصت، والعدّاد التنازلي 36sp بيتحدث كل ثانية لو لسه. */
@Composable
private fun ScoreOrCountdown(
    fixture: Fixture,
    score: String?,
    clock: String?,
    overlay: com.saqoula.tv.data.LiveOverlay?,
) {
    val kickoffMs = remember(fixture.kickoff) {
        fixture.kickoffAt()?.toInstant()?.toEpochMilli()
    }
    var nowMs by remember(fixture.kickoff) { mutableStateOf(System.currentTimeMillis()) }
    val upcoming = score == null && !fixtureIsLive(fixture) && fixture.status != "finished"
    val remaining = kickoffMs?.let { it - nowMs }
    val counting = upcoming && remaining != null && remaining > 0L
    LaunchedEffect(counting) {
        if (counting) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1_000L)
            }
        }
    }
    val big = when {
        score != null -> refLtr(score)
        counting -> ltr(countdownLabel(remaining ?: 0L))
        clock != null -> refLtr(clock)
        else -> null
    }
    val state = liveStateText(fixture, overlay)
    Column(
        modifier = Modifier.widthIn(min = 136.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (big != null) {
            Text(
                text = big,
                color = Gold,
                fontSize = CountdownSize,
                lineHeight = 38.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
        Text(
            text = if (counting) "باقي على المباراة" else state,
            color = when {
                counting -> Muted
                overlay?.live == true -> Live
                else -> fixtureStateColor(fixture)
            },
            fontSize = LabelSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

private fun countdownLabel(remainingMs: Long): String = countdownHms(remainingMs)

// ------------------------------------------------------------------
// شريط الأرقام السريعة
// ------------------------------------------------------------------

@Composable
private fun QuickFactsStrip(facts: List<Pair<String, String>>) {
    if (facts.isEmpty()) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        facts.take(6).forEach { fact ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .background(CardNavy, RoundedCornerShape(SaqoulaRadius.S))
                    .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.S))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = fact.first,
                    color = Muted,
                    fontSize = LabelSize,
                    lineHeight = 11.sp,
                    maxLines = 1,
                )
                AutoSizeText(
                    text = fact.second,
                    color = SoftWhite,
                    fontSize = MetaSize,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

// ------------------------------------------------------------------
// 3 أعمدة: معلومات · قنوات · تشكيل/آخر 5
// ------------------------------------------------------------------

@Composable
private fun DetailsGrid(
    competition: String,
    venueLine: String?,
    venueEn: String?,
    referee: String?,
    attendance: Int?,
    clock: String?,
    channel: String?,
    channelEn: String?,
    satLines: List<String>,
    commentator: String?,
    platform: String?,
    channels: List<MatchChannel> = emptyList(),
    homeName: String,
    awayName: String,
    homeProfile: TeamProfile?,
    awayProfile: TeamProfile?,
    onOpenChannels: (String?) -> Unit,
    firstFocus: FocusRequester? = null,
) {
    val infoRows = listOfNotNull(
        clock?.let { "الموعد" to it },
        venueLine?.let { "الملعب" to it },
        referee?.let { "الحكم" to refLtr(it) },
        attendance?.let { "الحضور" to refLtr(it.toString()) },
        platform?.let { "المنصة" to refLtr(it) },
    )
    val homeLast = homeProfile?.lastMatches.orEmpty()
    val awayLast = awayProfile?.lastMatches.orEmpty()
    val showLast = homeLast.isNotEmpty() || awayLast.isNotEmpty()
    val channelRows = channels.ifEmpty {
        if (channel != null) {
            listOf(
                MatchChannel(
                    name = channel,
                    nameAr = channel,
                    nameEn = channelEn,
                    commentator = commentator,
                    satellites = satLines.map { FixtureSatellite(sat = it, tp = null) },
                ),
            )
        } else {
            emptyList()
        }
    }
    // 0.90.26: الكارت الجانبي يعرض القنوات العربية بس — الأجنبية والمشتركة (EN/4K)
    // في صفحة «قنوات المباراة» بس. لو مفيش عربية يظهر زر «قنوات المباراة» لوحده.
    val arabicChannels = channelRows.filter { isArabicChannel(it) }
    // 0.90.24: معلّق واحد مشترك على كل القنوات يتكتب مرة واحدة في المعلومات
    // بدل ما يتكرر 27 سطر في عمود القنوات.
    val sharedCommentator = arabicChannels
        .mapNotNull { cleanName(it.commentator) }
        .distinct()
        .singleOrNull()
    val rowsWithCommentator = if (sharedCommentator != null) infoRows + ("المعلق" to refLtr(sharedCommentator)) else infoRows
    val visibleChannels = arabicChannels.take(5)
    val hiddenChannels = (arabicChannels.size - visibleChannels.size).coerceAtLeast(0)

    // 0.90.37: ممنوع IntrinsicSize هنا — جواه AutoSizeText/BoxWithConstraints (SubcomposeLayout)
    // وقياس الـintrinsics عليهم بيرمي IllegalStateException ويقفل التطبيق أول ما تفتح أي مباراة.
    // الارتفاع بقى تلقائي (أطول عمود) وكل عمود بياخد وزنه من غير fillMaxHeight.
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        // الكارت الجانبي على اليمين: معلومات المباراة + قنوات الماتش + زر «قنوات المباراة».
        DetailSection(
            title = "معلومات المباراة",
            modifier = Modifier.weight(if (showLast) 1.2f else 1f),
        ) {
            rowsWithCommentator.forEach { row -> InfoRow(row.first, row.second) }
            if (venueEn != null) {
                ShrinkText(
                    text = refLtr(venueEn),
                    color = Muted,
                    maxFontSize = 8.sp,
                    minFontSize = 7.sp,
                    modifier = Modifier.fillMaxWidth().padding(start = 62.dp),
                )
            }
            Spacer(Modifier.height(3.dp))
            if (arabicChannels.isNotEmpty()) {
                visibleChannels.forEach { row ->
                    ChannelInfoBlock(row, showCommentator = sharedCommentator == null)
                }
                if (hiddenChannels > 0) {
                    ShrinkText(
                        text = "+ $hiddenChannels قناة تانية",
                        color = Muted,
                        maxFontSize = 10.sp,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    )
                }
            }
            Spacer(Modifier.height(3.dp))
            OpenChannelsRow(
                onOpen = { onOpenChannels(channel) },
                modifier = if (firstFocus != null) Modifier.focusRequester(firstFocus) else Modifier,
            )
        }

        if (showLast) {
            DetailSection(
                title = "آخر 5 مباريات",
                modifier = Modifier.weight(1f),
            ) {
                LastFiveColumn(
                    teamName = homeName,
                    matches = homeLast,
                    modifier = Modifier.fillMaxWidth(),
                )
                LastFiveColumn(
                    teamName = awayName,
                    matches = awayLast,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** قناة واحدة في الكارت الجانبي: سطر واحد بالاسم + المعلق/المنصة — الأقمار والتردد في شاشة القنوات. */
@Composable
private fun ChannelInfoBlock(channel: MatchChannel, showCommentator: Boolean = true) {
    val label = channelArabicLabel(channel.name) ?: cleanName(channel.nameAr) ?: cleanName(channel.nameEn)
        ?: cleanName(channel.name)
    val detail = if (showCommentator) {
        cleanName(channel.commentator)?.let { "المعلق: $it" } ?: cleanName(channel.platform)
    } else {
        cleanName(channel.platform)
    }
    val line = listOfNotNull(label, detail).filter { it.isNotBlank() }.joinToString(" · ")
    if (line.isNotBlank()) {
        ShrinkText(
            text = refLtr(line),
            color = SoftWhite,
            maxFontSize = MetaSize,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().height(26.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ShrinkText(
            text = label,
            color = Muted,
            maxFontSize = LabelSize,
            minFontSize = 8.sp,
            modifier = Modifier.width(58.dp),
        )
        ShrinkText(
            text = value,
            color = SoftWhite,
            maxFontSize = MetaSize,
            minFontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
    }
}

/** سطر واحد بيصغر خطه لوحده بدل «...» — مفيش نص مقطوع في صفحة التفاصيل. */
@Composable
private fun ShrinkText(
    text: String,
    color: Color,
    maxFontSize: androidx.compose.ui.unit.TextUnit,
    minFontSize: androidx.compose.ui.unit.TextUnit = 8.sp,
    fontWeight: FontWeight = FontWeight.Normal,
    textAlign: TextAlign? = null,
    modifier: Modifier = Modifier,
) {
    val length = text.length
    val factor = when {
        length <= 16 -> 1f
        length <= 22 -> 0.90f
        length <= 30 -> 0.80f
        length <= 40 -> 0.72f
        length <= 52 -> 0.64f
        else -> 0.56f
    }
    val size = (maxFontSize.value * factor).coerceAtLeast(minFontSize.value).sp
    // 0.90.37: Text عادي بدل AutoSizeText — الـSubcomposeLayout مش متوافق مع IntrinsicSize
    // وسطر فيه نص طويل بيتصغّر بالفعل من الحسبة اللي فوق.
    Text(
        text = text,
        color = color,
        fontSize = size,
        lineHeight = (size.value + 2f).sp,
        fontWeight = fontWeight,
        textAlign = textAlign,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        modifier = modifier
    )
}

/** زر «قنوات» — بيفتح شاشة القنوات على قناة الماتش. */
@Composable
private fun OpenChannelsRow(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .background(if (focused) CardNavyHigh else DeepNavy, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onOpen() }
            .padding(horizontal = SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "قنوات المباراة",
            color = if (focused) Gold else SoftWhite,
            fontSize = MetaSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "افتح",
            color = if (focused) Gold else Muted,
            fontSize = LabelSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

// ------------------------------------------------------------------
// الأهداف والبطاقات والأحداث
// ------------------------------------------------------------------

@Composable
private fun GoalRow(
    minute: Int?,
    image: String?,
    name: String,
    detail: String?,
    team: String,
    clip: GoalClip? = null,
    onPlay: (GoalClip) -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(30.dp),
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
            modifier = Modifier.width(36.dp),
        )
        RemoteImage(url = image, size = 22.dp, letter = name.take(1))
        AutoSizeText(
            text = refLtr(name),
            color = SoftWhite,
            fontSize = MetaSize,
            lineHeight = MetaLine,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
            expand = true
        )
        if (!detail.isNullOrBlank()) {
            AutoSizeText(
                text = detail,
                color = Success,
                fontSize = LabelSize
            )
        }
        // 0.74.0: «شاهد الآن» قدام كل هدف ليه فيديو، وحالة صريحة لو لسه مفيش.
        when {
            clip != null && clip.playable -> WatchNowButton(
                compact = true,
                onClick = { onPlay(clip) },
            )

            clip == null -> Text(
                text = "مفيش فيديو لسه",
                color = Muted,
                fontSize = LabelSize,
                maxLines = 1,
            )
        }
        Text(
            text = refLtr(team),
            color = Muted,
            fontSize = LabelSize,
            maxLines = 1,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(max = 110.dp),
        )
    }
}

/** صف هدف فيديو: الدقيقة + صاحب الهدف + الفريق/القناة + «شاهد الآن». */
@Composable
private fun GoalClipRow(clip: GoalClip, onPlay: (GoalClip) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(30.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Text(
            text = clip.minute?.let { refLtr(it.toString() + "'") } ?: "",
            color = Gold,
            fontSize = MetaSize,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(36.dp),
        )
        RemoteImage(
            url = clip.thumb,
            size = 22.dp,
            letter = (clip.playerAr ?: clip.team).orEmpty().take(1),
        )
        Column(modifier = Modifier.weight(1f)) {
            AutoSizeText(
                text = refLtr(clip.playerAr ?: clip.playerEn ?: "هدف"),
                color = SoftWhite,
                fontSize = MetaSize,
                lineHeight = MetaLine,
                fontWeight = FontWeight.Bold
            )
            AutoSizeText(
                text = listOfNotNull(
                    clip.team ?: clip.teamEn,
                    clip.channel?.let { "من " + refLtr(it) },
                ).joinToString(" • "),
                color = Muted,
                fontSize = LabelSize
            )
        }
        if (clip.playable) {
            WatchNowButton(compact = true, onClick = { onPlay(clip) })
        } else {
            Text(
                text = "مفيش فيديو لسه",
                color = Muted,
                fontSize = LabelSize,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CardRow(card: GameCard, homeName: String, awayName: String) {
    val team = if (card.side.trim().startsWith("a", ignoreCase = true)) awayName else homeName
    val name = card.displayName.ifBlank { team }
    Row(
        modifier = Modifier.fillMaxWidth().height(30.dp),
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
            modifier = Modifier.width(36.dp),
        )
        Box(
            modifier = Modifier
                .width(9.dp)
                .height(13.dp)
                .background(if (card.red) Live else Color(0xFFF2C230), RoundedCornerShape(2.dp)),
        )
        AutoSizeText(
            text = refLtr(name),
            color = SoftWhite,
            fontSize = MetaSize,
            lineHeight = MetaLine,
            modifier = Modifier.weight(1f),
            expand = true
        )
        Text(
            text = if (card.red) "طرد" else "إنذار",
            color = if (card.red) Live else Color(0xFFF2C230),
            fontSize = LabelSize,
            maxLines = 1,
        )
        Text(
            text = refLtr(team),
            color = Muted,
            fontSize = LabelSize,
            maxLines = 1,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(max = 110.dp),
        )
    }
}

/** أحداث المباريات المنتهية من results_details.json (أهداف · بطاقات · تبديلات). */
@Composable
private fun ResultEventsSection(events: List<ResultEvent>, homeName: String, awayName: String) {
    DetailSection(title = "الأهداف والبطاقات والتبديلات") {
        events.forEach { event ->
            val team = if (event.side.trim().startsWith("a", ignoreCase = true)) awayName else homeName
            val name = PlayerNames.arabic(event.displayName) ?: event.displayName.ifBlank { team }
            Row(
                modifier = Modifier.fillMaxWidth().height(30.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            ) {
                Text(
                    text = refLtr(event.minuteLabel),
                    color = Gold,
                    fontSize = MetaSize,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier.width(46.dp),
                )
                Box(modifier = Modifier.width(20.dp), contentAlignment = Alignment.Center) {
                    when {
                        event.isGoal -> GoalBall()
                        event.isYellow -> CardGlyph(Color(0xFFF2C230))
                        event.isRed -> CardGlyph(Color(0xFFE23B3B))
                        else -> Text(
                            text = "⇄",
                            color = Gold,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    AutoSizeText(
                        text = refLtr(name),
                        color = SoftWhite,
                        fontSize = MetaSize,
                        lineHeight = MetaLine,
                        fontWeight = if (event.isGoal) FontWeight.Bold else FontWeight.Normal
                    )
                    AutoSizeText(
                        text = resultEventDetail(event),
                        color = Muted,
                        fontSize = LabelSize,
                        lineHeight = 12.sp
                    )
                }
                Text(
                    text = refLtr(team),
                    color = Muted,
                    fontSize = LabelSize,
                    maxLines = 1,
                    textAlign = TextAlign.End,
                    modifier = Modifier.widthIn(max = 120.dp),
                )
            }
        }
    }
}

private fun resultEventDetail(event: ResultEvent): String {
    val partner = PlayerNames.arabic(event.partner) ?: event.partner
    return when {
        event.isSubstitution -> partner?.let { "خرج: " + refLtr(it) } ?: "تبديل"
        event.isGoal -> if (partner != null) {
            event.kindLabel + " • صناعة: " + refLtr(partner)
        } else {
            event.kindLabel
        }

        else -> event.kindLabel
    }
}

// ------------------------------------------------------------------
// الإحصائيات
// ------------------------------------------------------------------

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
                fontSize = MetaSize,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = refLtr(awayName),
                color = Muted,
                fontSize = MetaSize,
                maxLines = 1,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
        }
        stats.filter { it.home != null && it.away != null }.forEach { stat -> StatRow(stat) }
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
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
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
                text = home?.let { refLtr(it.toString() + percentSuffix(stat)) }.orEmpty(),
                color = Gold,
                fontSize = MetaSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                textAlign = TextAlign.End,
                modifier = Modifier.width(56.dp),
            )
            Text(
                text = away?.let { refLtr(it.toString() + percentSuffix(stat)) }.orEmpty(),
                color = Muted,
                fontSize = MetaSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                textAlign = TextAlign.End,
                modifier = Modifier.width(56.dp),
            )
        }
        Row(modifier = Modifier.fillMaxWidth().height(5.dp)) {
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

// ------------------------------------------------------------------
// آخر 5 مباريات وترتيب الفريقين
// ------------------------------------------------------------------

@Composable
private fun LastFiveColumn(teamName: String, matches: List<TeamMatch>, modifier: Modifier = Modifier) {
    val lines = matches
        .map { match -> teamMatchLine(match, teamName) }
        .filterNot { line -> line.selfMatch || line.text.isBlank() }
        .distinctBy { line -> line.date + "|" + line.text }
        .take(5)
    if (lines.isEmpty()) return
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        ShrinkText(
            text = refLtr(teamName),
            color = Gold,
            maxFontSize = MetaSize,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth(),
        )
        lines.forEach { line ->
            Row(
                modifier = Modifier.fillMaxWidth().height(25.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ShrinkText(
                    text = refLtr(line.date),
                    color = Muted,
                    maxFontSize = LabelSize,
                    minFontSize = 7.sp,
                    modifier = Modifier.width(52.dp),
                )
                ShrinkText(
                    text = line.text,
                    color = SoftWhite,
                    maxFontSize = MetaSize,
                    minFontSize = 8.sp,
                    modifier = Modifier.weight(1f),
                )
                val resultLabel = listOf(line.outcome, line.result)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                ShrinkText(
                    text = resultLabel,
                    color = line.color,
                    maxFontSize = MetaSize,
                    minFontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun StandingDetailLine(teamName: String, row: StandingRow?, color: Color) {
    if (row == null) return
    val numbers = listOfNotNull(
        row.wins?.let { "ف " + refLtr(it.toString()) },
        row.draws?.let { "ت " + refLtr(it.toString()) },
        row.losses?.let { "خ " + refLtr(it.toString()) },
        row.goalsFor?.let { "له " + refLtr(it.toString()) },
        row.goalsAgainst?.let { "عليه " + refLtr(it.toString()) },
    ).joinToString("  ")
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(26.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            AutoSizeText(
                text = refLtr(teamName),
                color = color,
                fontSize = MetaSize,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                expand = true
            )
            Text(
                text = listOfNotNull(
                    row.position?.let { "المركز " + refLtr(it.toString()) },
                    row.points?.let { refLtr(it.toString()) + " نقطة" },
                    row.played?.let { refLtr(it.toString()) + " مباراة" },
                ).joinToString(" • "),
                color = SoftWhite,
                fontSize = MetaSize,
                maxLines = 1,
            )
        }
        if (numbers.isNotBlank()) {
            Text(
                text = numbers,
                color = Muted,
                fontSize = LabelSize,
                lineHeight = 12.sp,
                maxLines = 1,
                modifier = Modifier.padding(bottom = 3.dp),
            )
        }
    }
}

// ------------------------------------------------------------------
// تنبيه المباراة
// ------------------------------------------------------------------

@Composable
private fun FixtureReminderCard(fixture: Fixture, homeName: String, awayName: String) {
    val context = LocalContext.current
    val key = remember(fixture) { MatchAlerts.fixtureKey(fixture) }
    val masterOn = SaqoulaSettings.state.matchAlertsEnabled
    val notificationsOn = remember { SaqoulaNotifications.canPost(context) }
    var pickerOpen by remember { mutableStateOf(false) }
    var version by remember(key) { mutableStateOf(0) }
    var note by remember(key) { mutableStateOf<String?>(null) }
    val alert = remember(version, key, masterOn) { MatchAlerts.findByKey(context, key) }

    DetailSection(title = "تنبيه المباراة", focusable = false) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            ChipButton(
                label = when {
                    !masterOn -> "التنبيهات مقفولة من الإعدادات"
                    alert != null -> "قبل " + alert.minutesBefore + " دقيقة"
                    else -> "ذكّرني قبل المباراة"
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
                        label = minutes.toString() + " دقيقة",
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
                            } else if (!notificationsOn) {
                                "التنبيه اتظبط — بس الإشعارات مقفولة من النظام"
                            } else {
                                "التنبيه اتظبط قبل المباراة بـ" + minutes + " دقيقة"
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
            AutoSizeText(
                text = message,
                color = if (notificationsOn) Muted else Live,
                fontSize = MetaSize
            )
        }
    }
}

// ------------------------------------------------------------------
// أحداث المباراة (مباشر) — من بث 365scores
// ------------------------------------------------------------------

// ------------------------------------------------------------------
// أحداث المباراة (تايملاين موحّد: أهداف · بطاقات · تبديلات — من غير تكرار)
// ------------------------------------------------------------------

private enum class TimelineKind { GOAL, OWN_GOAL, YELLOW_CARD, RED_CARD, SUBSTITUTION, PENALTY_MISS, OTHER }

private data class TimelineEvent(
    val minute: Int?,
    val addedTime: Int,
    val kind: TimelineKind,
    val side: String,
    val player: String?,
    val playerAr: String?,
    val partner: String?,
    val partnerAr: String?,
    val penalty: Boolean,
    val clip: GoalClip? = null,
)

private fun timelineMinuteLabel(event: TimelineEvent): String {
    val minute = event.minute ?: return ""
    return if (event.addedTime > 0) "$minute+${event.addedTime}'" else "$minute'"
}

private fun timelineNameKey(raw: String?): String {
    val text = raw.orEmpty().trim().lowercase(Locale.ROOT)
    if (text.isEmpty()) return ""
    return text
        .replace(Regex("[\\u064B-\\u0652\\u0670\\u0640]"), "")
        .replace(Regex("[^a-z0-9\\u0600-\\u06FF]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
}

private fun timelineKey(event: TimelineEvent): String {
    val kindKey = if (event.kind == TimelineKind.OWN_GOAL) "GOAL" else event.kind.name
    val player = timelineNameKey(event.player ?: event.playerAr)
    val team = event.side.trim().lowercase(Locale.ROOT)
    return "${event.minute ?: -1}|$kindKey|$player|$team"
}

private fun mergeTimeline(raw: List<TimelineEvent>): List<TimelineEvent> {
    val merged = LinkedHashMap<String, TimelineEvent>()
    raw.forEach { event ->
        val key = timelineKey(event)
        val existingKey = if (merged.containsKey(key)) {
            key
        } else {
            merged.entries.firstOrNull { (_, other) ->
                val sameKind = (if (other.kind == TimelineKind.OWN_GOAL) "GOAL" else other.kind.name) ==
                    (if (event.kind == TimelineKind.OWN_GOAL) "GOAL" else event.kind.name)
                val sameMinute = (other.minute ?: -1) == (event.minute ?: -1)
                val sameSide = other.side.trim().lowercase(Locale.ROOT) ==
                    event.side.trim().lowercase(Locale.ROOT)
                if (!sameKind || !sameMinute || !sameSide) return@firstOrNull false
                val a = timelineNameKey(other.player ?: other.playerAr)
                val b = timelineNameKey(event.player ?: event.playerAr)
                a.isEmpty() || b.isEmpty() || a == b ||
                    (a.length >= 3 && b.length >= 3 && (a.contains(b) || b.contains(a)))
            }?.key
        }
        val targetKey = existingKey ?: key
        val kept = merged[targetKey]
        merged[targetKey] = if (kept == null) {
            event
        } else {
            TimelineEvent(
                minute = kept.minute ?: event.minute,
                addedTime = if (kept.addedTime > 0) kept.addedTime else event.addedTime,
                kind = if (kept.kind == TimelineKind.OWN_GOAL || event.kind == TimelineKind.OWN_GOAL) {
                    TimelineKind.OWN_GOAL
                } else {
                    kept.kind
                },
                side = kept.side,
                player = kept.player ?: event.player,
                playerAr = kept.playerAr ?: event.playerAr,
                partner = kept.partner ?: event.partner,
                partnerAr = kept.partnerAr ?: event.partnerAr,
                penalty = kept.penalty || event.penalty,
                clip = kept.clip ?: event.clip,
            )
        }
    }
    return merged.values.sortedWith(
        compareBy<TimelineEvent>(
            { it.minute ?: Int.MAX_VALUE },
            { it.addedTime },
            { timelineKindRank(it.kind) },
        ),
    )
}

private fun timelineKindRank(kind: TimelineKind): Int = when (kind) {
    TimelineKind.GOAL, TimelineKind.OWN_GOAL -> 0
    TimelineKind.YELLOW_CARD -> 1
    TimelineKind.RED_CARD -> 2
    TimelineKind.SUBSTITUTION -> 3
    TimelineKind.PENALTY_MISS -> 4
    TimelineKind.OTHER -> 5
}

private fun buildTimelineEvents(
    goals: List<GameGoal>,
    cards: List<GameCard>,
    resultEvents: List<ResultEvent>,
    feed: MatchEventsFeed?,
    homeName: String,
    awayName: String,
    clips: List<GoalClip>,
): List<TimelineEvent> {
    val raw = mutableListOf<TimelineEvent>()
    fun teamOf(side: String): String = if (side == "away") awayName else homeName
    fun clipFor(team: String, minute: Int?, english: String?, arabic: String?): GoalClip? {
        val candidates = buildList {
            cleanName(english)?.let { add(it) }
            cleanName(arabic)?.let { add(it) }
            cleanName(english)?.let { name ->
                if (!hasArabicLetters(name)) PlayerNames.arabic(name)?.let { add(it) }
            }
            cleanName(arabic)?.let { name ->
                if (!hasArabicLetters(name)) PlayerNames.arabic(name)?.let { add(it) }
            }
        }.distinct()
        candidates.forEach { name ->
            GoalLink.clipFor(clips, team, minute, name)?.let { return it }
        }
        return GoalLink.clipFor(clips, team, minute, null)
    }

    goals.forEach { goal ->
        val side = if (goal.side.trim().startsWith("a", ignoreCase = true)) "away" else "home"
        val team = teamOf(side)
        raw += TimelineEvent(
            minute = goal.minute,
            addedTime = 0,
            kind = if (goal.ownGoal) TimelineKind.OWN_GOAL else TimelineKind.GOAL,
            side = side,
            player = cleanName(goal.player),
            playerAr = cleanName(goal.playerAr),
            partner = cleanName(goal.assist),
            partnerAr = cleanName(goal.assistAr),
            penalty = goal.penalty,
            clip = clipFor(team, goal.minute, cleanName(goal.player), cleanName(goal.playerAr)),
        )
    }

    cards.forEach { card ->
        val side = if (card.side.trim().startsWith("a", ignoreCase = true)) "away" else "home"
        raw += TimelineEvent(
            minute = card.minute,
            addedTime = 0,
            kind = if (card.red) TimelineKind.RED_CARD else TimelineKind.YELLOW_CARD,
            side = side,
            player = cleanName(card.player),
            playerAr = cleanName(card.playerAr),
            partner = null,
            partnerAr = null,
            penalty = false,
        )
    }

    resultEvents.forEach { event ->
        val kind = when {
            event.isSubstitution -> TimelineKind.SUBSTITUTION
            event.isOwnGoal -> TimelineKind.OWN_GOAL
            event.isGoal -> TimelineKind.GOAL
            event.isYellow -> TimelineKind.YELLOW_CARD
            event.isRed -> TimelineKind.RED_CARD
            else -> TimelineKind.OTHER
        }
        if (kind == TimelineKind.OTHER) return@forEach
        val side = if (event.side.trim().startsWith("a", ignoreCase = true)) "away" else "home"
        val team = teamOf(side)
        raw += TimelineEvent(
            minute = event.minute,
            addedTime = event.addedTime,
            kind = kind,
            side = side,
            player = cleanName(event.player),
            playerAr = cleanName(event.playerAr),
            partner = event.partner,
            partnerAr = null,
            penalty = event.isPenaltyGoal,
            clip = if (kind == TimelineKind.GOAL || kind == TimelineKind.OWN_GOAL) {
                clipFor(team, event.minute, cleanName(event.player), cleanName(event.playerAr))
            } else {
                null
            },
        )
    }

    feed?.events?.forEach { event ->
        val kind = when (event.kind) {
            MatchEventKind.GOAL -> TimelineKind.GOAL
            MatchEventKind.YELLOW_CARD -> TimelineKind.YELLOW_CARD
            MatchEventKind.RED_CARD -> TimelineKind.RED_CARD
            MatchEventKind.SUBSTITUTION -> TimelineKind.SUBSTITUTION
            MatchEventKind.PENALTY_MISS -> TimelineKind.PENALTY_MISS
            MatchEventKind.OTHER -> TimelineKind.OTHER
        }
        val side = if (event.side == MatchEventSide.AWAY) "away" else "home"
        val team = teamOf(side)
        raw += TimelineEvent(
            minute = event.minute,
            addedTime = event.addedTime,
            kind = kind,
            side = side,
            player = cleanName(event.player),
            playerAr = null,
            partner = cleanName(event.partner),
            partnerAr = null,
            penalty = event.penalty,
            clip = if (kind == TimelineKind.GOAL) {
                clipFor(team, event.minute, cleanName(event.player), null)
            } else {
                null
            },
        )
    }

    return mergeTimeline(raw)
}

@Composable
private fun MatchEventsCard(
    fixture: Fixture,
    homeName: String,
    awayName: String,
    events: List<TimelineEvent>,
    feed: MatchEventsFeed?,
    loading: Boolean,
    unreachable: Boolean,
    clips: List<GoalClip> = emptyList(),
    onPlayClip: (GoalClip) -> Unit = {},
) {
    val context = LocalContext.current
    val namesReady = PlayerNames.ensureLoaded(context)
    val liveNow = fixtureIsLive(fixture)
    val finished = fixture.status == "finished"
    if (!liveNow && !finished) return
    val liveMinute = feed?.takeIf { it.isLive }?.minute
    val usedClipIds = remember(events, namesReady) { events.mapNotNull { it.clip?.id }.toSet() }
    val extraClips = remember(clips, usedClipIds) { clips.filter { it.id !in usedClipIds } }

    DetailSection(title = "أحداث المباراة", focusable = false) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = when {
                    liveMinute != null -> "مباشر • الدقيقة " + ltr(liveMinute.toString())
                    feed?.hasEnded == true -> "انتهت"
                    events.isNotEmpty() -> "أحداث المباراة"
                    loading -> "بنجيب الأحداث…"
                    else -> ""
                },
                color = if (liveMinute != null) Live else Muted,
                fontSize = MetaSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            if (liveMinute != null) PulseDot(dotSize = 8.dp)
        }

        when {
            events.isNotEmpty() ->
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        events.forEach { event ->
                            TimelineEventRow(
                                event = event,
                                teamName = if (event.side == "away") awayName else homeName,
                                onPlayClip = onPlayClip,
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

        // 0.90.20: أي هدف فيديو للمباراة مش مربوط بحدث في التايملاين يظهر هنا
        // بزر ▶ برضه — عشان كل الأهداف اللي عندنا تتشغل.
        if (extraClips.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "فيديوهات الأهداف",
                color = Gold,
                fontSize = MetaSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    extraClips.forEach { clip ->
                        GoalClipRow(clip = clip, onPlay = onPlayClip)
                    }
                }
            }
        }
    }
}

/** علامات ⚽ (هداف) و👟 (صاحب أسيست) لكل فريق من التايملاين الموحد. */
private fun buildLineupMarks(
    timeline: List<TimelineEvent>,
): Pair<Map<String, LineupMark>, Map<String, LineupMark>> {
    val home = LinkedHashMap<String, LineupMark>()
    val away = LinkedHashMap<String, LineupMark>()
    fun addNames(map: MutableMap<String, LineupMark>, names: List<String?>, goal: Boolean, assist: Boolean) {
        val keys = names.mapNotNull { cleanName(it) }
            .map { normalizeArabic(it) }
            .filter { it.isNotEmpty() }
            .distinct()
        keys.forEach { key ->
            val current = map[key] ?: LineupMark()
            map[key] = current.copy(
                goals = current.goals + if (goal) 1 else 0,
                assists = current.assists + if (assist) 1 else 0,
            )
        }
    }
    timeline.forEach { event ->
        if (event.kind != TimelineKind.GOAL) return@forEach
        val map = if (event.side == "away") away else home
        val scorerNames = listOf(
            event.player,
            event.playerAr,
            timelineDisplayName(event.playerAr, event.player),
        )
        addNames(map, scorerNames, goal = true, assist = false)
        val partnerRaw = cleanTimelinePartner(event.partner)
        val assistNames = listOf(
            partnerRaw,
            event.partnerAr,
            timelineDisplayName(event.partnerAr, partnerRaw),
        )
        if (assistNames.any { !cleanName(it).isNullOrBlank() }) {
            addNames(map, assistNames, goal = false, assist = true)
        }
    }
    return home to away
}

@Composable
private fun TimelineEventRow(
    event: TimelineEvent,
    teamName: String,
    onPlayClip: (GoalClip) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)
    val playerName = timelineDisplayName(event.playerAr, event.player) ?: "حدث"
    val partnerName = timelineDisplayName(event.partnerAr, cleanTimelinePartner(event.partner))
    val secondary = when (event.kind) {
        TimelineKind.GOAL -> {
            val base = if (event.penalty) "هدف من ضربة جزاء" else "هدف"
            if (partnerName != null) base + " • صناعة: " + partnerName else base
        }
        TimelineKind.OWN_GOAL -> "هدف عكسي"
        TimelineKind.PENALTY_MISS -> "ضربة جزاء ضائعة"
        TimelineKind.YELLOW_CARD -> "إنذار"
        TimelineKind.RED_CARD -> "طرد"
        TimelineKind.SUBSTITUTION -> partnerName?.let { "خرج: " + it } ?: "تبديل"
        TimelineKind.OTHER -> "حدث"
    }
    val isGoal = event.kind == TimelineKind.GOAL || event.kind == TimelineKind.OWN_GOAL
    val primary = if (event.kind == TimelineKind.SUBSTITUTION) "دخل: " + playerName else playerName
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
            text = refLtr(timelineMinuteLabel(event)),
            color = Gold,
            fontSize = MetaSize,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(46.dp),
        )
        TimelineGlyph(kind = event.kind)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            AutoSizeText(
                text = primary,
                color = SoftWhite,
                fontSize = MetaSize,
                lineHeight = MetaLine,
                fontWeight = if (isGoal) FontWeight.Bold else FontWeight.Normal
            )
            AutoSizeText(
                text = secondary,
                color = Muted,
                fontSize = MetaSize,
                lineHeight = MetaLine
            )
        }
        if (isGoal) {
            GoalPlayButton(event.clip, onPlayClip)
        }
        AutoSizeText(
            text = refLtr(teamName),
            color = Muted.copy(alpha = 0.85f),
            fontSize = MetaSize,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(max = 110.dp)
        )
    }
}

private fun timelineDisplayName(arabic: String?, english: String?): String? {
    cleanName(arabic)?.let { if (hasArabicLetters(it)) return it }
    val raw = cleanName(english) ?: cleanName(arabic) ?: return null
    if (hasArabicLetters(raw)) return raw
    return PlayerNames.arabic(raw) ?: PlayerNames.arabicFuzzy(raw) ?: raw
}

private fun cleanTimelinePartner(raw: String?): String? {
    val text = cleanName(raw) ?: return null
    val stripped = text.replace(Regex("^(خرج|خروج)\\s*[:：]?\\s*"), "").trim()
    return stripped.ifEmpty { null }
}

@Composable
private fun GoalPlayButton(clip: GoalClip?, onPlayClip: (GoalClip) -> Unit) {
    val playable = clip?.takeIf { it.playable }
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)
    Box(
        modifier = Modifier
            .height(22.dp)
            .widthIn(min = 30.dp)
            .background(if (focused && playable != null) CardNavyHigh else DeepNavy, shape)
            .border(1.dp, if (playable != null) Gold else Line, shape)
            .then(
                if (playable != null) {
                    Modifier
                        .onFocusChanged { focused = it.isFocused }
                        .focusable()
                        .clickable { onPlayClip(playable) }
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "▶",
            color = if (playable != null) Gold else Muted.copy(alpha = 0.5f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun TimelineGlyph(kind: TimelineKind) {
    Box(modifier = Modifier.width(20.dp), contentAlignment = Alignment.Center) {
        when (kind) {
            TimelineKind.GOAL, TimelineKind.OWN_GOAL -> GoalBall()
            TimelineKind.YELLOW_CARD -> CardGlyph(Color(0xFFF2C230))
            TimelineKind.RED_CARD -> CardGlyph(Color(0xFFE23B3B))
            TimelineKind.SUBSTITUTION -> Text(
                text = "⇄",
                color = Gold,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
            TimelineKind.PENALTY_MISS -> Text(
                text = "✕",
                color = Live,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
            TimelineKind.OTHER -> Text(text = "•", color = Muted, fontSize = 12.sp)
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
    // 0.90.24: الكارت الكبير مش عنصر فوكس واحد — العناصر الداخلية (زر القنوات،
    // أحداث التايملاين، زر التشغيل) هي اللي بتاخد الفوكس، والبطاقة نفسها للسكرول.
    val trap = if (focusable) {
        Modifier.focusScroller().onFocusChanged { focused = it.isFocused }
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

// ------------------------------------------------------------------
// قطع صغيرة
// ------------------------------------------------------------------

/** «نايل سات 7W · 11470 V» لكل قمر وتردد في الماتش. */
private fun satelliteLines(satellites: List<FixtureSatellite>): List<String> =
    satellites.mapNotNull { item ->
        val sat = cleanName(item.sat)
        val tp = cleanName(item.tp)
        when {
            sat != null && tp != null -> sat + " · " + tp
            sat != null -> sat
            tp != null -> tp
            else -> null
        }
    }.distinct()

/** الاستاد بالعربي: العربي الأول، وبعده خريطة الاستادات المعروفة، وبعده null. */
private fun venueArabicName(raw: String?): String? {
    val text = cleanName(raw) ?: return null
    if (hasArabicLetters(text)) return text
    val key = text.lowercase(Locale.ROOT).trim()
    return venueArabicNames[key]
}

private fun fixtureCompetitionOf(fixture: Fixture): String =
    cleanName(fixture.competitionAr) ?: cleanName(fixture.competition) ?: "بطولة"

// ------------------------------------------------------------------
// كارت هدافي الفريقين
// ------------------------------------------------------------------

@Composable
private fun TeamScorersCard(
    homeName: String,
    awayName: String,
    homeScorers: List<PlayerStatRow>,
    awayScorers: List<PlayerStatRow>,
    homeAssisters: List<PlayerStatRow> = emptyList(),
    awayAssisters: List<PlayerStatRow> = emptyList(),
) {
    val homeRows = mergeLeaders(homeScorers, homeAssisters)
    val awayRows = mergeLeaders(awayScorers, awayAssisters)
    DetailSection(title = "هدافين وصنّاع الأسيست") {
        if (homeRows.isNotEmpty() && awayRows.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                TeamScorersColumn(
                    teamName = homeName,
                    rows = homeRows,
                    modifier = Modifier.weight(1f),
                )
                TeamScorersColumn(
                    teamName = awayName,
                    rows = awayRows,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            TeamScorersColumn(
                teamName = if (homeRows.isNotEmpty()) homeName else awayName,
                rows = if (homeRows.isNotEmpty()) homeRows else awayRows,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun TeamScorersColumn(
    teamName: String,
    rows: List<PlayerStatRow>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        AutoSizeText(
            text = teamName,
            color = Muted,
            fontSize = MetaSize,
            fontWeight = FontWeight.Bold
        )
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().height(30.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
            ) {
                RemoteImage(
                    url = row.image,
                    size = 24.dp,
                    letter = row.name.take(1),
                )
                AutoSizeText(
                    text = row.name,
                    color = SoftWhite,
                    fontSize = MetaSize,
                    modifier = Modifier.weight(1f),
                    expand = true
                )
                val stat = listOfNotNull(
                    row.goals?.takeIf { it > 0 }?.let { ltr("$it") + " هدف" },
                    row.assists?.takeIf { it > 0 }?.let { ltr("$it") + " أسيست" },
                ).joinToString(" • ")
                if (stat.isNotBlank()) {
                    Text(
                        text = stat,
                        color = Gold,
                        fontSize = MetaSize,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** بطولة الهدافين المطابقة: العربي (competitionAr) الأول، وبعده الإنجليزي. */
private fun scorersCompetitionFor(
    fixture: Fixture,
    competitions: List<ScorerCompetition>,
): ScorerCompetition? {
    if (competitions.isEmpty()) return null
    val arabic = cleanName(fixture.competitionAr)?.substringBefore(" - ")?.trim()
    if (!arabic.isNullOrBlank()) {
        competitions.firstOrNull { it.nameAr.trim() == arabic }?.let { return it }
    }
    val english = cleanName(fixture.competition)?.substringBefore(" - ")?.trim()
    if (!english.isNullOrBlank()) {
        competitions.firstOrNull { it.name.trim().equals(english, ignoreCase = true) }?.let { return it }
    }
    return null
}

private fun mergeLeaders(scorers: List<PlayerStatRow>, assisters: List<PlayerStatRow>): List<PlayerStatRow> {
    val byName = LinkedHashMap<String, PlayerStatRow>()
    scorers.forEach { byName[it.name] = it }
    assisters.forEach { row ->
        val old = byName[row.name]
        byName[row.name] = if (old == null) row else old.copy(assists = old.assists ?: row.assists)
    }
    return byName.values.take(5)
}

/** أول 3 هدافين لفريق واحد (بعدد الأهداف) من صفوف جدول الهدافين. */
private fun topScorersFor(rows: List<PlayerStatRow>, teamNames: List<String>): List<PlayerStatRow> {
    val keys = teamNames.map { teamKey(it) }.filter { it.isNotBlank() }.toSet()
    if (keys.isEmpty()) return emptyList()
    return rows
        .filter { teamKey(it.team) in keys && (it.goals ?: 0) > 0 }
        .sortedByDescending { it.goals ?: 0 }
        .take(3)
}

/** أول صانعي أسيست لفريق واحد (بعدد الأسيست) من صفوف جدول الهدافين. */
private fun topAssistersFor(rows: List<PlayerStatRow>, teamNames: List<String>): List<PlayerStatRow> {
    val keys = teamNames.map { teamKey(it) }.filter { it.isNotBlank() }.toSet()
    if (keys.isEmpty()) return emptyList()
    return rows
        .filter { teamKey(it.team) in keys && (it.assists ?: 0) > 0 }
        .sortedByDescending { it.assists ?: 0 }
        .take(2)
}

private fun teamKey(raw: String?): String {
    val text = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
    if (text.isEmpty()) return ""
    return text
        .replace('أ', 'ا')
        .replace('إ', 'ا')
        .replace('آ', 'ا')
        .replace('ى', 'ي')
        .replace('ة', 'ه')
        .replace(Regex("\\s+"), " ")
}

private fun fixtureDateLine(fixture: Fixture): String {
    val kickoff = fixture.kickoffAt() ?: return "الموعد لسه مش معروف"
    return cairoDateLine(kickoff)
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

private fun liveStateText(
    fixture: Fixture,
    overlay: com.saqoula.tv.data.LiveOverlay?,
): String {
    val base = overlay?.stateLabel ?: fixtureStateLabel(fixture)
    val stateClock = overlay?.clock ?: return base
    return base + " • " + ltr(stateClock)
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

/** هيكل خفيف (Skeleton) لحد ما التفاصيل التقيلة توصل. */
@Composable
private fun DetailsSkeleton() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        listOf(72.dp, 56.dp, 44.dp).forEach { boxHeight ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(boxHeight)
                    .background(CardNavy, RoundedCornerShape(SaqoulaRadius.S))
                    .border(1.dp, Line.copy(alpha = 0.35f), RoundedCornerShape(SaqoulaRadius.S)),
            )
        }
    }
}

/** آخر 5 مباريات بديلة من team_form.json أو results_recent.json لو ملف الفريق فاضي. */
private fun withFallbackMatches(
    profile: TeamProfile?,
    names: List<String>,
    form: Map<String, List<TeamMatch>>,
    recent: List<TeamMatch>,
): TeamProfile? {
    if (profile != null && profile.lastMatches.isNotEmpty()) return profile
    val wanted = names.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
    if (wanted.isEmpty()) return profile
    val fromForm = form.entries
        .firstOrNull { wanted.any { name -> name == it.key.trim().lowercase() } }
        ?.value
        .orEmpty()
        .sortedByDescending { it.kickoff ?: "" }
    val extras = fromForm.ifEmpty {
        recent.filter { match ->
            val pool = listOfNotNull(match.home, match.away, match.homeNameAr, match.awayNameAr)
                .map { it.trim().lowercase() }
            wanted.any { it in pool }
        }.sortedByDescending { it.kickoff ?: "" }
    }.take(5)
    if (extras.isEmpty()) return profile
    return if (profile != null) {
        profile.copy(lastMatches = extras)
    } else {
        TeamProfile(
            clubName = names.firstOrNull().orEmpty(),
            competition = null,
            standing = null,
            lastMatches = extras,
            nextMatches = emptyList(),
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
                (!arabic.isNullOrBlank() &&
                    row.teamAr?.trim()?.equals(arabic.trim(), ignoreCase = true) == true)
        }?.let { return it }
    }
    return null
}
