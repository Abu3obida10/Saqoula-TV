package com.saqoula.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.alerts.MatchAlerts
import com.saqoula.tv.alerts.SaqoulaNotifications
import com.saqoula.tv.data.ClubDirectory
import com.saqoula.tv.data.Fixture
import com.saqoula.tv.data.MatchEvent
import com.saqoula.tv.data.MatchEventKind
import com.saqoula.tv.data.MatchEventSide
import com.saqoula.tv.data.MatchEventsFeed
import com.saqoula.tv.data.PlatformCatalog
import com.saqoula.tv.data.SaqoulaSettings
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
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

private val fixtureDetailClock: DateTimeFormatter =
    DateTimeFormatter.ofPattern("h:mm a", matchLocale)

/** كل قد إيه الصفحة بتسأل عن أحداث المباراة وهي شغالة (0.30.0). */
private const val EVENT_REFRESH_MS = 30_000L

/**
 * صفحة تفاصيل مباراة من «كل المباريات» (fixtures.json) — 0.29.0.
 *
 * المباريات دي مالهاش ملفات team_<club>.json (الملفات دي للتلات أندية المتابعة بس)،
 * فالشاشة دي **مابتحاولش** تنزّل team_* ولا scorers_*: بتعرض اللي متاح فعلًا من
 * fixtures.json (الفريقين، الموعد، النتيجة/الحالة، البطولة، القناة الناقلة) وبتقول
 * بصراحة إن باقي تفاصيل الفريق مش متاحة للمباراة دي.
 *
 * 0.30.0: كارت «أحداث المباراة» فوق كروت البيانات — تايملاين رأسي (الدقيقة على
 * اليمين واللاعب على الشمال) للمباريات الجارية والمنتهية بس، من نفس مصدر 365scores
 * اللي بتستخدمه سكربتات التجميع (data/MatchEvents.kt). طالما المباراة live الصفحة
 * بتسأل كل 30 ثانية، والتحديث بيقف لو الشاشة اتقفلت (الـeffect بيتلغي) أو المصدر
 * قال إن المباراة خلصت. لو المصدر رجع من غير أحداث بيظهر سطر «مفيش أحداث لسه» بس،
 * ومفيش أي بيانات وهمية.
 *
 * 0.33.0: سطر «المنصة: …» تحت شريط القناة لو اسم القناة معروف ومتطابق مع واحدة من
 * منصات assets/platforms.json (beIN، شاهد، ثمانية، SSC…). الخريطة كلمات مفتاحية،
 * وأي قناة مالهاش تطابق واضح مابتظهرش إطلاقًا — ما بنخمّنش.
 *
 * الارتفاع: ثابت ~270dp (هوامش 24 + هيدر 64 + صف الفريقين 80 + شريط القناة 40 +
 * سطر المنصة 22 + التنبيه 40) والباقي 330dp لمحتوى TvSafeScroll — تحت سقف TvSafe
 * (700dp). تايملاين الأحداث جوه الـTvSafeScroll وكل صف فيه قابل للفوكس، فالريموت
 * بيسكرول لحد آخر حدث وآخر كارت.
 */
@Composable
fun FixtureDetailsScreen(
    fixtureKey: String,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    var fixture by remember(fixtureKey) { mutableStateOf<Fixture?>(null) }
    var loading by remember(fixtureKey) { mutableStateOf(true) }
    var attempt by remember(fixtureKey) { mutableStateOf(0) }

    LaunchedEffect(fixtureKey, attempt) {
        loading = true
        val loaded = RemoteData.fixtures().orEmpty()
        fixture = loaded.firstOrNull { MatchAlerts.fixtureKey(it) == fixtureKey }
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
                modifier = Modifier.fillMaxWidth(),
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
                    )
                    Text(
                        text = current?.let { fixtureDateLine(it) } ?: "من كل المباريات",
                        color = Muted,
                        fontSize = SaqoulaType.caption,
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
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            }
        }
    }
}

@Composable
private fun FixtureDetailsBody(fixture: Fixture, modifier: Modifier = Modifier) {
    val homeName = matchTeamName(fixture.home, fixture.homeAr)
    val awayName = matchTeamName(fixture.away, fixture.awayAr)

    // 0.33.0: المنصة اللي بتذيع القناة دي، لو الاسم متطابق مع platforms.json.
    val context = LocalContext.current
    val platformName = remember(fixture.channel) {
        PlatformCatalog.platformForChannel(
            platforms = PlatformCatalog.load(context),
            channel = fixture.channel,
        )?.nameAr
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FixtureTeamTitle(
                name = homeName,
                logo = ClubDirectory.logoFor(fixture.homeAr, fixture.home),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = fixtureScoreOrTime(fixture),
                color = Gold,
                fontSize = SaqoulaType.score,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = SaqoulaSpace.S16),
            )
            FixtureTeamTitle(
                name = awayName,
                logo = ClubDirectory.logoFor(fixture.awayAr, fixture.away),
                modifier = Modifier.weight(1f),
                alignEnd = true,
            )
        }

        FixtureBroadcastBar(
            channel = fixture.channel?.trim()?.takeUnless { it.isNullOrBlank() } ?: "لم يُعلن بعد",
            commentator = "لم يُعلن بعد",
            platform = platformName,
        )

        FixtureReminder(
            fixture = fixture,
            homeName = homeName,
            awayName = awayName,
        )

        TvSafeScroll(modifier = Modifier.fillMaxWidth().weight(1f)) {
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
                    "القناة: " + (fixture.channel ?: "لم تُعلن"),
                    platformName?.let { "المنصة: $it" },
                ),
            )
            FixtureInfoCard(
                title = "تفاصيل الفريق",
                lines = listOf(
                    "آخر 5 مباريات والترتيب والهدافين متاحين لأندية المتابعة التلاتة بس.",
                    "المباراة دي من جدول «كل المباريات»، فمفيش ملف بيانات للفريقين.",
                ),
            )
        }
    }
}

/**
 * كارت «أحداث المباراة» (0.30.0).
 *
 * بيظهر للمباريات الجارية (`live`/`halftime`) والمنتهية (`finished`) بس، وما بيظهرش
 * خالص لمباراة لسه ما بدأتش. المصدر هو نفس نداء 365scores بتاع السكربتات، ونفس
 * الدالة بترجع null لو المصدر رجع شكل غلط أو مفيش نت، وساعتها السطر الوحيد اللي
 * بيتعرض هو «مفيش أحداث لسه» — مفيش أي حدث بيتألّف من عندنا.
 */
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

    // المباراة الجارية: قراءة كل 30 ثانية. اللوب بيخلص لو الشاشة اتقفلت (الـeffect
    // بيتلغي مع الكومبوزيشن) أو لو الرد نفسه قال إن المباراة خلصت.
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

    val current = feed
    val liveMinute = current?.takeIf { it.isLive }?.minute

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
            .padding(SaqoulaSpace.S16),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "أحداث المباراة",
                color = Gold,
                fontSize = SaqoulaType.bodyLarge,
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
                        fontSize = SaqoulaType.caption,
                        fontWeight = FontWeight.Bold,
                    )
                }

                current?.hasEnded == true -> Text(
                    text = "انتهت",
                    color = Muted,
                    fontSize = SaqoulaType.caption,
                    fontWeight = FontWeight.Bold,
                )

                loading -> Text(
                    text = "بنجيب الأحداث…",
                    color = Muted,
                    fontSize = SaqoulaType.caption,
                )
            }
        }

        if (liveNow) {
            Text(
                text = "بيتحدّث لوحده كل 30 ثانية",
                color = Muted,
                fontSize = SaqoulaType.caption,
            )
        }

        when {
            current != null && current.events.isNotEmpty() -> CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4)) {
                    current.events.forEach { event ->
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
                fontSize = SaqoulaType.caption,
            )

            unreachable -> Text(
                text = "مش قادر أجيب أحداث المباراة دلوقتي",
                color = Muted,
                fontSize = SaqoulaType.caption,
            )

            else -> Text(
                text = "مفيش أحداث لسه",
                color = SoftWhite,
                fontSize = SaqoulaType.body,
            )
        }
    }
}

/**
 * صف حدث واحد: الدقيقة على اليمين، الأيقونة، اللاعب/الحدث، وبعدها اسم الفريق على
 * الشمال. الصف نفسه قابل للفوكس (مش جوّه عنصر فوكس) عشان الريموت يوصل لكل حدث
 * ويسكرول الـTvSafeScroll لو الأحداث كتير.
 */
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
            .padding(horizontal = SaqoulaSpace.S8, vertical = SaqoulaSpace.S4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Text(
            text = event.minuteLabel,
            color = Gold,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            modifier = Modifier.width(52.dp),
        )
        EventGlyph(kind = event.kind)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = eventPrimary(event),
                color = SoftWhite,
                fontSize = SaqoulaType.caption,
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
                fontSize = SaqoulaType.caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = teamName,
            color = Muted.copy(alpha = 0.85f),
            fontSize = SaqoulaType.caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(max = 120.dp),
        )
    }
}

@Composable
private fun EventGlyph(kind: MatchEventKind) {
    Box(modifier = Modifier.width(22.dp), contentAlignment = Alignment.Center) {
        when (kind) {
            MatchEventKind.GOAL -> GoalBall()
            MatchEventKind.YELLOW_CARD -> CardGlyph(Color(0xFFF2C230))
            MatchEventKind.RED_CARD -> CardGlyph(Color(0xFFE23B3B))
            MatchEventKind.SUBSTITUTION -> Text(
                text = "⇄",
                color = Gold,
                fontSize = SaqoulaType.body,
                fontWeight = FontWeight.Bold,
            )

            MatchEventKind.PENALTY_MISS -> Text(
                text = "✕",
                color = Live,
                fontSize = SaqoulaType.body,
                fontWeight = FontWeight.Bold,
            )

            MatchEventKind.OTHER -> Text(
                text = "•",
                color = Muted,
                fontSize = SaqoulaType.body,
            )
        }
    }
}

/** كورة صغيرة ذهبية بأضلاع كحلي — أيقونة الهدف. */
@Composable
private fun GoalBall() {
    Canvas(modifier = Modifier.size(16.dp)) {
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

/** كارت أصفر أو أحمر — مستطيل صغير بلون الكارت. */
@Composable
private fun CardGlyph(color: Color) {
    Box(
        modifier = Modifier
            .width(11.dp)
            .height(15.dp)
            .background(color, RoundedCornerShape(2.dp)),
    )
}

/** السطر الأول في صف الحدث: اللاعب (أو اللي دخل في التبديل). */
private fun eventPrimary(event: MatchEvent): String = when (event.kind) {
    MatchEventKind.SUBSTITUTION -> event.player?.let { "دخل: $it" } ?: "تبديل"
    else -> event.player?.trim().takeUnless { it.isNullOrBlank() }
        ?: event.apiName?.let { "حدث: $it" }
        ?: "حدث"
}

/** السطر التاني: نوع الحدث والأسيست/اللي خرج. */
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

/**
 * شريط القناة والمعلق تحت النتيجة — أبرز من سطر رمادي (زي صفحة تفاصيل المتابعة).
 * 0.33.0: لو القناة معروفة في platforms.json بيظهر سطر صغير تحتهم: «المنصة: …».
 */
@Composable
private fun FixtureBroadcastBar(
    channel: String,
    commentator: String,
    platform: String? = null,
) {
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardNavy, shape)
            .border(1.dp, Gold.copy(alpha = 0.35f), shape)
            .padding(horizontal = SaqoulaSpace.S16, vertical = SaqoulaSpace.S8),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
        ) {
            Text(
                text = "القناة",
                color = Muted,
                fontSize = SaqoulaType.caption,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = channel,
                color = Gold,
                fontSize = SaqoulaType.body,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "المعلق",
                color = Muted,
                fontSize = SaqoulaType.caption,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = commentator,
                color = SoftWhite,
                fontSize = SaqoulaType.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        if (platform != null) {
            Text(
                text = "المنصة: $platform",
                color = Gold.copy(alpha = 0.9f),
                fontSize = SaqoulaType.caption,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * زر «🔔 ذكّرني» باختيار 15 / 30 / 60 دقيقة لمباراة من fixtures.json — بيستعمل
 * MatchAlerts.scheduleTarget بنفس المنبّه بتاع مباريات المتابعة.
 */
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

    Column(verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            Text(
                text = "تنبيه المباراة",
                color = Gold,
                fontSize = SaqoulaType.caption,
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
                fontSize = SaqoulaType.caption,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun FixtureTeamTitle(
    name: String,
    logo: String?,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (alignEnd) Arrangement.End else Arrangement.Start,
    ) {
        if (!alignEnd) {
            RemoteImage(url = logo, size = 48.dp, letter = name)
            Spacer(Modifier.width(SaqoulaSpace.S12))
        }
        Text(
            text = name,
            color = SoftWhite,
            fontSize = SaqoulaType.title,
            fontWeight = FontWeight.Bold,
            textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
        )
        if (alignEnd) {
            Spacer(Modifier.width(SaqoulaSpace.S12))
            RemoteImage(url = logo, size = 48.dp, letter = name)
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
            .padding(SaqoulaSpace.S16),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        Text(
            text = title,
            color = Gold,
            fontSize = SaqoulaType.body,
            fontWeight = FontWeight.Bold,
        )
        lines.forEach { line ->
            Text(text = line, color = SoftWhite, fontSize = SaqoulaType.caption)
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
            .padding(horizontal = SaqoulaSpace.S16, vertical = SaqoulaSpace.S8),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "رجوع",
            color = SoftWhite,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.Bold,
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
