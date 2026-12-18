package com.saqoula.tv.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues

import com.saqoula.tv.ui.theme.DeepNavy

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.data.ClubDirectory
import com.saqoula.tv.data.CompetitionTable
import com.saqoula.tv.data.FavoritesRepository
import com.saqoula.tv.data.ScorerRow
import com.saqoula.tv.data.ScorersTable
import com.saqoula.tv.data.StandingRow
import com.saqoula.tv.data.TeamMatch
import com.saqoula.tv.data.TeamProfile
import com.saqoula.tv.image.RemoteImage
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite

/** الأندية اللي عندها ملفات team_*.json و scorers_*.json في طبقة البيانات دلوقتي. */
private val TeamsWithFiles = listOf("ahly", "madrid", "united")

/**
 * صفحة الفريق (0.20.0): بتتفتح من صف في جدول الترتيب أو من اسم الفريق في صفحة
 * تفاصيل المباراة.
 *
 * بتعرض اللي إحنا متأكدين منه بس: من standings.json المركز والنقاط والأرقام، ولو
 * للفريق ملف team_<club>.json يبقى كمان آخر 5 مباريات وأقرب 3، وهدافيه من
 * scorers_<club>.json. أي فريق مش من التلاتة المفضلين مفيش ملفاته، فبيظهر
 * «تفاصيل الفريق لسه مش متاحة» — من غير كراش.
 */
@Composable
fun TeamScreen(
    teamName: String,
    teamNameAr: String?,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    var table by remember { mutableStateOf<CompetitionTable?>(null) }
    var row by remember { mutableStateOf<StandingRow?>(null) }
    var profile by remember { mutableStateOf<TeamProfile?>(null) }
    var scorers by remember { mutableStateOf<ScorersTable?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(teamName, teamNameAr) {
        loading = true

        // 1) صف الفريق من جدول الترتيب (بيحدد المركز والنقاط والبطولة).
        val tables = RemoteData.standings().orEmpty()
        val found = tables.firstNotNullOfOrNull { candidate ->
            candidate.rowFor(teamName, teamNameAr)?.let { line -> candidate to line }
        }
        table = found?.first
        row = found?.second

        // 2) ملفات الفريق لو موجودة (تلات أندية بس دلوقتي).
        val names = listOfNotNull(teamName, teamNameAr, row?.team, row?.teamAr)
        var loadedProfile: TeamProfile? = null
        var loadedScorers: ScorersTable? = null
        for (clubId in TeamsWithFiles) {
            val candidate = RemoteData.teamProfile(clubId) ?: continue
            if (!profileMatches(candidate, names)) continue
            loadedProfile = candidate
            loadedScorers = RemoteData.scorers(clubId)
            break
        }
        profile = loadedProfile
        scorers = loadedScorers
        loading = false
    }

    val context = LocalContext.current
    val display = teamNameAr?.trim().takeUnless { it.isNullOrBlank() }
        ?: row?.displayName
        ?: teamName.trim().ifBlank { "الفريق" }
    val logo = row?.logoUrl ?: ClubDirectory.logoFor(teamNameAr, teamName, row?.teamAr, row?.team)

    val subtitle = listOfNotNull(
        table?.title,
        row?.position?.let { "المركز $it" },
        row?.points?.let { "$it نقطة" },
        row?.played?.let { "من $it مباراة" },
    ).joinToString(" • ").ifBlank { "بيانات الفريق" }

    val numbers = listOfNotNull(
        row?.wins?.let { "ف $it" },
        row?.draws?.let { "ت $it" },
        row?.losses?.let { "خ $it" },
        row?.goalsFor?.let { "له $it" },
        row?.goalsAgainst?.let { "عليه $it" },
        row?.goalDiff?.let { "الفارق " + if (it > 0) "+$it" else "$it" },
    ).joinToString(" • ")

    val formLine = row?.form?.takeIf { it.isNotBlank() }?.let { form ->
        "آخر 5: " + form.map { letter ->
            when (letter) {
                'W' -> "ف"
                'D' -> "ت"
                'L' -> "خ"
                else -> "•"
            }
        }.joinToString(" ")
    }

    val teamProfile = profile
    val teamScorers = scorers

    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
CollapsibleBand(listState = listState) {
                        Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .zIndex(1f)
                    .clipToBounds()
                    .background(DeepNavy),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                TeamBackChip(onBack)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = display,
                        color = Gold,
                        fontSize = SaqoulaType.title,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        color = Muted,
                        fontSize = SaqoulaType.caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TeamFavoriteChip(name = display, context = context)
            }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S16),
            ) {
                RemoteImage(url = logo, size = 96.dp, letter = display)
                Column(verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4)) {
                    if (numbers.isNotBlank()) {
                        Text(
                            text = numbers,
                            color = SoftWhite,
                            fontSize = SaqoulaType.caption,
                        )
                    }
                    if (formLine != null) {
                        Text(
                            text = formLine,
                            color = SoftWhite,
                            fontSize = SaqoulaType.caption,
                        )
                    }
                    if (numbers.isBlank() && formLine == null && !loading) {
                        Text(
                            text = "أرقام الفريق لسه مش متاحة",
                            color = Muted,
                            fontSize = SaqoulaType.caption,
                        )
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                contentPadding = PaddingValues(top = 0.dp),
                verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            ) {
                if (loading) {
                    item {
                        Text(
                            text = "بيحمّل بيانات الفريق…",
                            color = SoftWhite,
                            fontSize = SaqoulaType.body,
                        )
                    }
                }

                if (teamProfile == null) {
                    item {
                        Text(
                            text = "تفاصيل الفريق لسه مش متاحة",
                            color = Gold,
                            fontSize = SaqoulaType.bodyLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    if (!loading) {
                        item {
                            Text(
                                text = "اللي عندنا دلوقتي من جدول الترتيب بس: المركز والنقاط والأرقام.",
                                color = Muted,
                                fontSize = SaqoulaType.caption,
                            )
                        }
                    }
                } else {
                    val lastMatches = teamProfile.lastMatches.take(5)
                    item { TeamSectionTitle("آخر 5 مباريات") }
                    if (lastMatches.isEmpty()) {
                        item { TeamNote("مفيش نتائج مسجلة للفريق ده") }
                    } else {
                        items(lastMatches) { match ->
                            TeamLastMatchLine(
                                match = match,
                                teamName = teamProfile.standing?.teamName,
                            )
                        }
                    }

                    val nextMatches = teamProfile.nextMatches.take(3)
                    item { TeamSectionTitle("أقرب 3 مباريات") }
                    if (nextMatches.isEmpty()) {
                        item { TeamNote("مفيش مباريات جاية معروفة") }
                    } else {
                        items(nextMatches) { match -> TeamNextMatchLine(match) }
                    }

                    val clubScorers = teamScorers?.rows
                        ?.filter { scorer -> matchesTeam(scorer, teamProfile, teamName) }
                        ?.take(3)
                        .orEmpty()
                    if (clubScorers.isNotEmpty()) {
                        item { TeamSectionTitle("هدافين الفريق") }
                        items(clubScorers) { scorer -> TeamScorerLine(scorer) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamSectionTitle(text: String) {
    Text(
        text = text,
        color = Gold,
        fontSize = SaqoulaType.body,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = SaqoulaSpace.S8),
    )
}

@Composable
private fun TeamNote(text: String) {
    Text(text = text, color = Muted, fontSize = SaqoulaType.caption)
}

@Composable
private fun TeamLastMatchLine(match: TeamMatch, teamName: String?) {
    val line = teamMatchLine(match, teamName)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(10.dp).background(line.color, CircleShape))
        Spacer(Modifier.width(SaqoulaSpace.S8))
        Text(
            text = "${line.date} • ${line.text}",
            color = SoftWhite,
            fontSize = SaqoulaType.caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TeamNextMatchLine(match: TeamMatch) {
    val home = matchTeamName(match.home, match.homeNameAr)
    val away = matchTeamName(match.away, match.awayNameAr)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Text(
            text = shortKickoff(match.kickoff),
            color = Gold,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "$home × $away",
            color = SoftWhite,
            fontSize = SaqoulaType.caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TeamScorerLine(scorer: ScorerRow) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        RemoteImage(url = scorer.image, size = 28.dp, letter = scorer.name)
        val rank = scorer.rank?.let { "$it • " }.orEmpty()
        val goals = scorer.goals?.let { "$it هدف" }.orEmpty()
        Text(
            text = "$rank${scorer.name}  $goals",
            color = SoftWhite,
            fontSize = SaqoulaType.caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TeamBackChip(onBack: () -> Unit) {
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
private fun TeamFavoriteChip(name: String, context: android.content.Context) {
    var focused by remember { mutableStateOf(false) }
    val favorite = FavoritesRepository.isFavorite(name)
    val shape = RoundedCornerShape(SaqoulaRadius.Pill)
    Box(
        modifier = Modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.Pill)
            .pressBounce()
            .background(if (favorite) Gold.copy(alpha = 0.20f) else CardNavy, shape)
            .border(1.dp, if (favorite || focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { FavoritesRepository.toggle(context, name) }
            .padding(horizontal = SaqoulaSpace.S16, vertical = SaqoulaSpace.S8),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (favorite) "★ في المفضلة" else "☆ ضيف للمفضلة",
            color = if (favorite) Gold else SoftWhite,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** الفريق في ملف team_<club>.json هو نفسه اللي في الجدول؟ (بالعربي أو الإنجليزي) */
private fun profileMatches(profile: TeamProfile, names: List<String>): Boolean {
    val candidates = listOfNotNull(profile.clubName, profile.standing?.teamName)
    return candidates.any { candidate ->
        val value = candidate.trim()
        value.isNotEmpty() && names.any { name ->
            val wanted = name.trim()
            wanted.isNotEmpty() && (value.equals(wanted, ignoreCase = true) || value == wanted)
        }
    }
}

/** هداف من نفس الفريق؟ (اسم الفريق في scorers_<club>.json إنجليزي زي المصدر) */
private fun matchesTeam(scorer: ScorerRow, profile: TeamProfile, englishName: String): Boolean {
    val team = scorer.team?.trim().orEmpty()
    if (team.isEmpty()) return false
    val candidates = listOfNotNull(profile.clubName, profile.standing?.teamName, englishName)
    return candidates.any { candidate ->
        val value = candidate.trim()
        value.isNotEmpty() && value.equals(team, ignoreCase = true)
    }
}
