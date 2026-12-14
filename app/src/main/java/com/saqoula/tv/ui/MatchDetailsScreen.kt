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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.ScorerRow
import com.saqoula.tv.data.ScorersTable
import com.saqoula.tv.data.TeamMatch
import com.saqoula.tv.data.TeamProfile
import com.saqoula.tv.data.TeamStanding
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * صفحة تفاصيل المباراة: الفريقين والنتيجة والقناة والمعلق، وآخر 5 مباريات وترتيب كل فريق
 * من team_<club>.json، وجدول الهدافين من scorers_<club>.json.
 * زر الرجوع في الريموت بيرجع خطوة (للرئيسية).
 */
@Composable
fun MatchDetailsScreen(
    match: ClubMatch,
    matches: List<ClubMatch>,
    onBack: () -> Unit,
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
    val homeClubId = remember(match.home, profiles, arabicNames) {
        clubIdOf(match.home, profiles, arabicNames)
    }
    val awayClubId = remember(match.away, profiles, arabicNames) {
        clubIdOf(match.away, profiles, arabicNames)
    }
    val homeProfile = homeClubId?.let { profiles[it] }
    val awayProfile = awayClubId?.let { profiles[it] }
    val scorersTable = scorers[match.clubId] ?: scorers.values.firstOrNull()
    val competition = profiles[match.clubId]?.competition ?: scorersTable?.competition

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BackButton(onBack)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = competition ?: "تفاصيل المباراة",
                    color = Gold,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(text = matchDateLine(match), color = Muted, fontSize = 16.sp)
            }
            Text(
                text = matchStatusLabel(match),
                color = matchStatusColor(match),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = matchTeamName(match.home),
                color = SoftWhite,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Start,
            )
            Text(
                text = matchScoreText(match),
                color = Gold,
                fontSize = 44.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Text(
                text = matchTeamName(match.away),
                color = SoftWhite,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End,
            )
        }

        Text(text = channelLine(match), color = SoftWhite, fontSize = 16.sp)
        Text(text = commentatorLine(match), color = Muted, fontSize = 16.sp)

        Row(
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TeamColumn(
                title = matchTeamName(match.home),
                profile = homeProfile,
                modifier = Modifier.weight(1.15f),
            )
            TeamColumn(
                title = matchTeamName(match.away),
                profile = awayProfile,
                modifier = Modifier.weight(1.15f),
            )
            ScorersColumn(
                title = scorersTable?.competition ?: competition,
                table = scorersTable,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun BackButton(onBack: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .background(if (focused) Gold.copy(alpha = 0.25f) else CardNavy, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Color(0x33FFFFFF), shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onBack() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = "رجوع", color = SoftWhite, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TeamColumn(title: String, profile: TeamProfile?, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(CardNavy, shape)
            .border(1.dp, Line, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = title, color = Gold, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        val standing = profile?.standing
        if (standing != null) {
            Text(text = standingLine(standing), color = SoftWhite, fontSize = 16.sp)
        }
        Text(text = "آخر 5 مباريات", color = Muted, fontSize = 16.sp)
        val lastMatches = profile?.lastMatches.orEmpty().take(5)
        if (lastMatches.isEmpty()) {
            Text(
                text = if (profile == null) {
                    "مفيش بيانات للفريق ده في طبقة البيانات"
                } else {
                    "مفيش مباريات مسجلة"
                },
                color = Muted,
                fontSize = 16.sp,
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
        Spacer(Modifier.width(6.dp))
        Text(text = "${line.date} • ${line.text}", color = SoftWhite, fontSize = 16.sp)
    }
}

@Composable
private fun ScorersColumn(title: String?, table: ScorersTable?, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(CardNavy, shape)
            .border(1.dp, Line, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = if (title == null) "الهدافين" else "هدافين $title",
            color = Gold,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
        )
        val rows = table?.rows.orEmpty().take(6)
        if (rows.isEmpty()) {
            Text(text = "جدول الهدافين لسه مش متاح", color = Muted, fontSize = 16.sp)
        } else {
            rows.forEach { row ->
                Text(text = scorerLine(row), color = SoftWhite, fontSize = 16.sp)
            }
            val total = table?.rows?.size ?: 0
            if (total > rows.size) {
                Text(text = "أول ${rows.size} من $total", color = Muted, fontSize = 16.sp)
            }
        }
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
    val goals = row.goals?.let { "$it هدف" } ?: "—"
    return "$rank${row.name}  $goals"
}

private fun channelLine(match: ClubMatch): String {
    val names = match.channels.mapNotNull { it.name?.trim()?.ifBlank { null } }.distinct()
    return if (names.isEmpty()) "القناة: لم يُعلن بعد" else "القناة: ${names.joinToString(" • ")}"
}

private fun commentatorLine(match: ClubMatch): String {
    val names = match.channels.mapNotNull { it.commentator?.trim()?.ifBlank { null } }.distinct()
    return if (names.isEmpty()) "المعلق: لم يُعلن بعد" else "المعلق: ${names.joinToString(" • ")}"
}

/** بيربط اسم الفريق في matches.json بملف team_<club>.json بتاعه (بالعربي أو الإنجليزي). */
private fun clubIdOf(
    name: String,
    profiles: Map<String, TeamProfile>,
    arabicNames: Map<String, String>,
): String? {
    val clean = name.trim()
    if (clean.isBlank()) return null
    return profiles.entries.firstOrNull { (clubId, profile) ->
        profile.standing?.teamName?.trim().equals(clean, ignoreCase = true) ||
            profile.clubName.trim() == clean ||
            arabicNames[clubId]?.trim() == clean
    }?.key
}
