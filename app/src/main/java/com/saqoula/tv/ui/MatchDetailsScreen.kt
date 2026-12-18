package com.saqoula.tv.ui

import androidx.compose.ui.draw.clipToBounds

import androidx.compose.ui.zIndex

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.FavoritesRepository
import com.saqoula.tv.data.MatchGoal
import com.saqoula.tv.data.SaqoulaSettings
import com.saqoula.tv.data.ScorerRow
import com.saqoula.tv.data.ScorersTable
import com.saqoula.tv.data.TeamMatch
import com.saqoula.tv.data.TeamProfile
import com.saqoula.tv.data.TeamStanding
import com.saqoula.tv.image.RemoteImage
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.DeepNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * صفحة تفاصيل المباراة: الفريقين والشعارين والنتيجة والقناة والمعلق، وآخر 5 مباريات
 * وترتيب كل فريق من team_<club>.json، وجدول الهدافين بصورهم من scorers_<club>.json،
 * ونجمة «★» لكل فريق لإضافته للمفضلة، ومن 0.16.0 زر «🔔 ذكّرني قبل المباراة»
 * (15 / 30 / 60 دقيقة) اللي بيجدول تنبيه بـAlarmManager.
 * من 0.20.0 اسم كل فريق بقى قابل للضغط وبيفتح صفحة الفريق.
 * من 0.29.0 القناة والمعلق بقوا في شريط بارز تحت النتيجة (BroadcastBar) بدل سطرين
 * رماديين — نفس الشكل اللي صفحة مباريات «كل المباريات» بتستخدمه.
 * من 0.31.0 عمود رابع «أحداث المباراة»: الاستاد والحكم والأهداف بصور اللاعبين
 * (نفس تخطيط الرئيسية الملكية).
 * زر الرجوع في الريموت بيرجع خطوة (للرئيسية).
 *
 * الارتفاع على 720dp: ثابت 325dp (24 هوامش + 64 هيدر + 80 صف الفريقين + 40 شريط
 * القناة + 40 مفضلة + 40 تنبيه + 37 مسافات) والباقي 395dp للأعمدة الأربعة.
 * عمود «أحداث المباراة» محسوب على 5 أهداف كحد أقصى = ~282dp، فمفيش قص.
 */
@Composable
fun MatchDetailsScreen(
    match: ClubMatch,
    matches: List<ClubMatch>,
    onBack: () -> Unit,
    onOpenTeam: (String, String?) -> Unit,
) {
    BackHandler { onBack() }

    var profiles by remember { mutableStateOf<Map<String, TeamProfile>>(emptyMap()) }
    var scorers by remember { mutableStateOf<Map<String, ScorersTable>>(emptyMap()) }

    LaunchedEffect(match.clubId, matches) {
        val clubIds = (matches.map { it.clubId } + match.clubId).filter { it.isNotBlank() }.distinct()
        val loadedProfiles = mutableMapOf<String, TeamProfile>()
        val loadedScorers = mutableMapOf<String, ScorersTable>()
        for (clubId in clubIds) {
            RemoteData.teamProfile(clubId)?.let { loadedProfiles[clubId] = it }
            RemoteData.scorers(clubId)?.let { loadedScorers[clubId] = it }
        }
        profiles = loadedProfiles
        scorers = loadedScorers
    }

    val arabicNames = remember(matches) {
        matches.groupBy { it.clubId }.mapValues { entry -> entry.value.first().clubName }
    }
    val homeClubId = remember(match.home, match.homeNameAr, profiles, arabicNames) {
        clubIdOf(match.home, match.homeNameAr, profiles, arabicNames)
    }
    val awayClubId = remember(match.away, match.awayNameAr, profiles, arabicNames) {
        clubIdOf(match.away, match.awayNameAr, profiles, arabicNames)
    }
    val homeProfile = homeClubId?.let { profiles[it] }
    val awayProfile = awayClubId?.let { profiles[it] }
    val scorersTable = scorers[match.clubId] ?: scorers.values.firstOrNull()
    val competition = profiles[match.clubId]?.competition ?: scorersTable?.competition

    val homeName = matchTeamName(match.home, match.homeNameAr)
    val awayName = matchTeamName(match.away, match.awayNameAr)
    val homeLogo = ClubDirectory.logoFor(match.homeNameAr, match.home)
    val awayLogo = ClubDirectory.logoFor(match.awayNameAr, match.away)

    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            Row(
                // 0.55.0: هيدر ثابت 46dp بخلفية DeepNavy (بره أي سكرول).
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HEADER_HEIGHT_DP.dp)
                    .zIndex(1f)
                    .clipToBounds()
                    .background(DeepNavy)
                    .padding(horizontal = SaqoulaSpace.S8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                BackButton(onBack)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = competition ?: "تفاصيل المباراة",
                        color = Gold,
                        fontSize = SaqoulaType.body,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(text = matchDateLine(match), color = Muted, fontSize = SaqoulaType.caption)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                ) {
                    if (isLiveMatch(match)) PulseDot(dotSize = SaqoulaSpace.S8)
                    Text(
                        text = matchStatusLabel(match),
                        color = matchStatusColor(match),
                        fontSize = SaqoulaType.body,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TeamTitle(
                    name = homeName,
                    logo = homeLogo,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenTeam(match.home, match.homeNameAr) },
                )
                Text(
                    text = matchScoreText(match),
                    color = Gold,
                    fontSize = SaqoulaType.score,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = SaqoulaSpace.S16),
                )
                TeamTitle(
                    name = awayName,
                    logo = awayLogo,
                    modifier = Modifier.weight(1f),
                    alignEnd = true,
                    onClick = { onOpenTeam(match.away, match.awayNameAr) },
                )
            }

            val channelLine = channelName(match)
            val commentatorLine = commentatorName(match)
            if (channelLine != null || commentatorLine != null) {
                BroadcastBar(channel = channelLine, commentator = commentatorLine)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            ) {
                Text(
                    text = "★ المفضلة",
                    color = Gold,
                    fontSize = SaqoulaType.caption,
                    fontWeight = FontWeight.Bold,
                )
                FavoriteChip(teamName = homeName)
                FavoriteChip(teamName = awayName)
            }

            ReminderRow(match = match, homeName = homeName, awayName = awayName)

            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                TeamColumn(
                    title = homeName,
                    logo = homeLogo,
                    profile = homeProfile,
                    modifier = Modifier.weight(1.15f),
                )
                TeamColumn(
                    title = awayName,
                    logo = awayLogo,
                    profile = awayProfile,
                    modifier = Modifier.weight(1.15f),
                )
                // 0.31.0: عمود «أحداث المباراة» جنب الهدافين — نفس الحقول الجديدة
                // اللي في matches.json (استاد/حكم/أهداف)، وبيظهر «لم يُعلن» لو لسه مش موجودة.
                EventsColumn(
                    match = match,
                    homeName = homeName,
                    awayName = awayName,
                    homeLogo = homeLogo,
                    awayLogo = awayLogo,
                    modifier = Modifier.weight(1f),
                )
                ScorersColumn(
                    title = scorersTable?.competition ?: competition,
                    table = scorersTable,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * عمود «أحداث المباراة» (0.31.0): الاستاد والحكم والأهداف بصور اللاعبين.
 *
 * - الاستاد والحكم بيقرأوا من الحقول الجديدة، ولو الحقل null بيتكتب «لم يُعلن»
 *   (مش سطر فاضي ولا كراش).
 * - الأهداف: صورة دائرية 24dp + اسم اللاعب + الدقيقة، وشعار الفريق 16dp لو المصدر
 *   حدد الهدف لمين. بحد أقصى 5 أهداف عشان العمود يفضل جوه الـ395dp.
 * - لو مفيش أهداف خالص: «مفيش أهداف».
 */
@Composable
private fun EventsColumn(
    match: ClubMatch,
    homeName: String,
    awayName: String,
    homeLogo: String?,
    awayLogo: String?,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    val goals = match.goals
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(CardNavy, shape)
            .border(1.dp, Line, shape)
            .padding(SaqoulaSpace.S12),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        AutoSizeText(
            text = "أحداث المباراة",
            color = Gold,
            fontSize = SaqoulaType.bodyLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        FieldLine(label = "الاستاد", value = match.venue)
        FieldLine(label = "الحكم", value = match.referee)
        Text(text = "الأهداف", color = Muted, fontSize = SaqoulaType.caption)
        if (goals.isEmpty()) {
            Text(text = "مفيش أهداف", color = Muted, fontSize = SaqoulaType.caption)
            if (match.venue == null && match.referee == null) {
                Text(
                    text = "بيانات المباراة لسه واصلة من المصدر",
                    color = Muted,
                    fontSize = SaqoulaType.caption,
                    maxLines = 2,
                )
            }
        } else {
            val shown = goals.take(5)
            shown.forEach { goal ->
                GoalLine(goal = goal, homeLogo = homeLogo, awayLogo = awayLogo)
            }
            if (goals.size > shown.size) {
                Text(
                    text = "+${goals.size - shown.size} هدف كمان",
                    color = Muted,
                    fontSize = SaqoulaType.caption,
                )
            }
        }
    }
}

/** سطر حقل واحد: «الاستاد: …» — و«لم يُعلن» لو الحقل null. */
@Composable
private fun FieldLine(label: String, value: String?) {
    val text = value?.trim().orEmpty()
    if (text.isEmpty()) return
    AutoSizeText(
        text = "$label: $text",
        color = SoftWhite,
        fontSize = SaqoulaType.caption,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** هدف واحد في عمود الأحداث: شعار الفريق 16dp + صورة اللاعب 24dp + الاسم والدقيقة. */
@Composable
private fun GoalLine(goal: MatchGoal, homeLogo: String?, awayLogo: String?) {
    val teamLogo = when (goal.home) {
        true -> homeLogo
        false -> awayLogo
        null -> null
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        if (teamLogo != null) RemoteImage(url = teamLogo, size = SaqoulaSpace.S16, letter = "")
        RemoteImage(url = goal.image, size = SaqoulaSpace.S24, letter = goal.player)
        AutoSizeText(
            text = if (goal.minute == null) goal.player else "${goal.player}  ${goal.minute}'",
            color = SoftWhite,
            fontSize = SaqoulaType.caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * تنبيه المباراة: زر «🔔 ذكّرني قبل المباراة» بيفتح اختيار 15 / 30 / 60 دقيقة،
 * ولو فيه تنبيه موجود بيظهر باقي قد إيه وبيكون فيه «إلغاء التنبيه».
 */
@Composable
private fun ReminderRow(match: ClubMatch, homeName: String, awayName: String) {
    val context = LocalContext.current
    val masterOn = SaqoulaSettings.state.matchAlertsEnabled
    val notificationsOn = SaqoulaNotifications.canPost(context)
    var pickerOpen by remember { mutableStateOf(false) }
    var version by remember { mutableStateOf(0) }
    var note by remember { mutableStateOf<String?>(null) }
    val alert = remember(version, masterOn) { MatchAlerts.find(context, match) }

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
                            val error = MatchAlerts.schedule(context, match, homeName, awayName, minutes)
                            note = if (error != null) {
                                error
                            } else {
                                buildString {
                                    append("التنبيه اتظبط قبل المباراة بـ$minutes دقيقة")
                                    if (!notificationsOn) {
                                        append(" — بس الإشعارات مقفولة من النظام، فعّلها من الإعدادات")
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
                            MatchAlerts.cancelForMatch(context, match)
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
private fun TeamTitle(
    name: String,
    logo: String?,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)

    val interactive = if (onClick != null) {
        Modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .border(1.dp, if (focused) Gold else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = SaqoulaSpace.S8, vertical = SaqoulaSpace.S4)
    } else {
        Modifier
    }

    Row(
        modifier = modifier.then(interactive),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (alignEnd) Arrangement.End else Arrangement.Start,
    ) {
        if (!alignEnd) {
            RemoteImage(url = logo, size = 40.dp, letter = name)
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
            RemoteImage(url = logo, size = 40.dp, letter = name)
        }
    }
}

/**
 * نجمة الفريق في المفضلة: «☆ الفريق» للإضافة و«★ الفريق» للإزالة.
 * الاسم بيتحفظ في SharedPreferences (saqoula_favorites) عن طريق FavoritesRepository.
 */
@Composable
private fun FavoriteChip(teamName: String) {
    val context = LocalContext.current
    val favorite = FavoritesRepository.isFavorite(teamName)
    ChipButton(
        label = if (favorite) "★ $teamName" else "☆ $teamName",
        selected = favorite,
        onAction = { FavoritesRepository.toggle(context, teamName) },
    )
}

@Composable
private fun BackButton(onBack: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Box(
        modifier = Modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .background(if (focused) Gold.copy(alpha = 0.25f) else CardNavy, shape)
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

@Composable
private fun TeamColumn(
    title: String,
    logo: String?,
    profile: TeamProfile?,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(CardNavy, shape)
            .border(1.dp, Line, shape)
            .padding(SaqoulaSpace.S12),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            RemoteImage(url = logo, size = SaqoulaSpace.S32, letter = title)
            Text(
                text = title,
                color = Gold,
                fontSize = SaqoulaType.bodyLarge,
                fontWeight = FontWeight.Bold,
            )
        }

        val standing = profile?.standing
        if (standing != null) {
            Text(
                text = standingLine(standing),
                color = SoftWhite,
                fontSize = SaqoulaType.caption,
            )
        }

        Text(text = "آخر 5 مباريات", color = Muted, fontSize = SaqoulaType.caption)
        val lastMatches = profile?.lastMatches.orEmpty().take(5)
        if (lastMatches.isEmpty()) {
            Text(
                text = if (profile == null) {
                    "مفيش بيانات للفريق ده في طبقة البيانات"
                } else {
                    "مفيش مباريات مسجلة"
                },
                color = Muted,
                fontSize = SaqoulaType.caption,
            )
        } else {
            lastMatches.forEach { teamMatch ->
                TeamMatchRow(match = teamMatch, teamName = standing?.teamName)
            }
        }
    }
}

@Composable
private fun TeamMatchRow(match: TeamMatch, teamName: String?) {
    val line = teamMatchLine(match, teamName)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(10.dp).background(line.color, CircleShape))
        Spacer(Modifier.width(SaqoulaSpace.S8))
        Text(
            text = "${line.date} • ${line.text}",
            color = SoftWhite,
            fontSize = SaqoulaType.caption,
        )
    }
}

@Composable
private fun ScorersColumn(title: String?, table: ScorersTable?, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(CardNavy, shape)
            .border(1.dp, Line, shape)
            .padding(SaqoulaSpace.S12),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        Text(
            text = if (title == null) "الهدافين" else "هدافين $title",
            color = Gold,
            fontSize = SaqoulaType.bodyLarge,
            fontWeight = FontWeight.Bold,
        )
        val rows = table?.rows.orEmpty().take(6)
        if (rows.isEmpty()) {
            Text(text = "جدول الهدافين لسه مش متاح", color = Muted, fontSize = SaqoulaType.caption)
        } else {
            rows.forEach { row ->
                ScorerLine(row)
            }
            val total = table?.rows?.size ?: 0
            if (total > rows.size) {
                Text(
                    text = "أول ${rows.size} من $total",
                    color = Muted,
                    fontSize = SaqoulaType.caption,
                )
            }
        }
    }
}

@Composable
private fun ScorerLine(row: ScorerRow) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        RemoteImage(url = row.image, size = 28.dp, letter = row.name)
        Text(
            text = scorerLine(row),
            color = SoftWhite,
            fontSize = SaqoulaType.caption,
        )
    }
}

private fun standingLine(standing: TeamStanding): String {
    val parts = mutableListOf<String>()
    standing.position?.let { parts += "المركز $it" }
    standing.points?.let { parts += "$it نقطة" }
    standing.played?.let { parts += "من $it مباراة" }
    return if (parts.isEmpty()) "الترتيب لسه مش معروف" else parts.joinToString(" • ")
}

private fun scorerLine(row: ScorerRow): String {
    val rank = row.rank?.let { "$it • " }.orEmpty()
    val goals = row.goals?.let { "  $it هدف" }.orEmpty()
    return "$rank${row.name}$goals"
}

private fun channelName(match: ClubMatch): String? {
    val names = match.channels.mapNotNull { it.name?.trim()?.ifBlank { null } }.distinct()
    return names.joinToString(" • ").ifBlank { null }
}

private fun commentatorName(match: ClubMatch): String? {
    val names = match.channels.mapNotNull { it.commentator?.trim()?.ifBlank { null } }.distinct()
    return names.joinToString(" • ").ifBlank { null }
}

/**
 * شريط القناة والمعلق تحت النتيجة (0.29.0): خلفية وإطار ذهبي خفيف وخط أكبر من
 * السطر الرمادي القديم، عشان أهم معلومة قبل ما تتفرج تبقى واضحة من بعيد.
 * ارتفاعه ~40dp، فمش بيزوّد ثابت الشاشة (325dp) عن سقف TvSafe.
 */
@Composable
private fun BroadcastBar(channel: String?, commentator: String?) {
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
        if (channel != null) {
            Text(
                text = "القناة",
                color = Muted,
                fontSize = SaqoulaType.caption,
                fontWeight = FontWeight.Bold,
            )
            AutoSizeText(
                text = channel,
                color = Gold,
                fontSize = SaqoulaType.body,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        if (commentator != null) {
            Text(
                text = "المعلق",
                color = Muted,
                fontSize = SaqoulaType.caption,
                fontWeight = FontWeight.Bold,
            )
            AutoSizeText(
                text = commentator,
                color = SoftWhite,
                fontSize = SaqoulaType.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** بيربط اسم الفريق في matches.json بملف team_<club>.json بتاعه (بالعربي أو الإنجليزي). */
private fun clubIdOf(
    name: String,
    arabic: String?,
    profiles: Map<String, TeamProfile>,
    arabicNames: Map<String, String>,
): String? {
    val english = name.trim()
    val ar = arabic?.trim().orEmpty()
    return profiles.entries.firstOrNull { (clubId, profile) ->
        matchesName(profile.standing?.teamName, english, ar) ||
            matchesName(profile.clubName, english, ar) ||
            matchesName(arabicNames[clubId], english, ar)
    }?.key
}

private fun matchesName(candidate: String?, english: String, arabic: String): Boolean {
    val value = candidate?.trim().orEmpty()
    if (value.isBlank()) return false
    if (english.isNotBlank() && value.equals(english, ignoreCase = true)) return true
    return arabic.isNotBlank() && value == arabic
}
