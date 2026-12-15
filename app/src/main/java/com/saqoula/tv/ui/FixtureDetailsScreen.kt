package com.saqoula.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.alerts.MatchAlerts
import com.saqoula.tv.alerts.SaqoulaNotifications
import com.saqoula.tv.data.ClubDirectory
import com.saqoula.tv.data.Fixture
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

private val fixtureDetailClock: DateTimeFormatter =
    DateTimeFormatter.ofPattern("h:mm a", matchLocale)

/**
 * صفحة تفاصيل مباراة من «كل المباريات» (fixtures.json) — 0.29.0.
 *
 * المباريات دي مالهاش ملفات team_<club>.json (الملفات دي للتلات أندية المتابعة بس)،
 * فالشاشة دي **مابتحاولش** تنزّل team_* ولا scorers_*: بتعرض اللي متاح فعلًا من
 * fixtures.json (الفريقين، الموعد، النتيجة/الحالة، البطولة، القناة الناقلة) وبتقول
 * بصراحة إن باقي تفاصيل الفريق مش متاحة للمباراة دي.
 *
 * الارتفاع: ثابت ~248dp (هوامش 24 + هيدر 64 + صف الفريقين 80 + شريط القناة 40 +
 * التنبيه 40) والباقي 352dp لمحتوى TvSafeScroll — تحت سقف TvSafe (700dp).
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
        )

        FixtureReminder(
            fixture = fixture,
            homeName = homeName,
            awayName = awayName,
        )

        TvSafeScroll(modifier = Modifier.fillMaxWidth().weight(1f)) {
            FixtureInfoCard(
                title = "بيانات المباراة",
                lines = listOfNotNull(
                    "البطولة: ${fixtureCompetitionOf(fixture)}",
                    "الموعد: ${fixtureDateLine(fixture)}",
                    "الحالة: ${fixtureStateLabel(fixture)}",
                    "القناة: " + (fixture.channel ?: "لم تُعلن"),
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

/** شريط القناة والمعلق تحت النتيجة — أبرز من سطر رمادي (زي صفحة تفاصيل المتابعة). */
@Composable
private fun FixtureBroadcastBar(channel: String, commentator: String) {
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardNavy, shape)
            .border(1.dp, Gold.copy(alpha = 0.35f), shape)
            .padding(horizontal = SaqoulaSpace.S16, vertical = SaqoulaSpace.S8),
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
