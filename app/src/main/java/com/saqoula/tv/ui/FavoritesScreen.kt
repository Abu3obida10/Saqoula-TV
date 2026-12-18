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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Text
import com.saqoula.tv.data.ClubDirectory
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.FavoritesRepository
import com.saqoula.tv.data.NewsFeed
import com.saqoula.tv.data.NewsItem
import com.saqoula.tv.data.TeamMatch
import com.saqoula.tv.data.TeamProfile
import com.saqoula.tv.data.TeamStanding
import com.saqoula.tv.data.findTick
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
import androidx.compose.foundation.lazy.rememberLazyListState

/**
 * شاشة «المفضلة» — كل فريق مفضل له قسم لوحده:
 * كارت الفريق بلونه وشعاره، مبارياته الجاية، آخر نتائجه، وأخباره من news_by_team.json.
 *
 * الفرق الافتراضية: الأهلي · ريال مدريد · مانشستر يونايتد (من غير برشلونة).
 */
@Composable
fun FavoritesScreen(
    matches: List<ClubMatch>,
    onOpenMatch: (ClubMatch) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val favorites = FavoritesRepository.teams
    var profiles by remember { mutableStateOf<Map<String, TeamProfile>>(emptyMap()) }
    var newsByTeam by remember { mutableStateOf<Map<String, List<NewsItem>>>(emptyMap()) }

    LaunchedEffect(matches) {
        val clubIds = matches.map { it.clubId }.filter { it.isNotBlank() }.distinct()
        if (clubIds.isEmpty()) return@LaunchedEffect
        val loaded = mutableMapOf<String, TeamProfile>()
        clubIds.forEach { clubId ->
            RemoteData.teamProfile(clubId)?.let { profile -> loaded[clubId] = profile }
        }
        if (loaded.isNotEmpty()) profiles = loaded
    }

    LaunchedEffect(Unit) {
        RemoteData.newsByTeam()?.let { loaded ->
            if (loaded.isNotEmpty()) newsByTeam = loaded
        }
    }

    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    val headerHidden = rememberHeaderHidden(listState)
    GradientBackdrop {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HEADER_HEIGHT_DP.dp)
                    .align(Alignment.TopStart)
                    .zIndex(1f)
                    .collapseOnScroll(headerHidden)
                    .clipToBounds()
                    .background(DeepNavy)
                    .padding(horizontal = SaqoulaSpace.S8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                ChipButton(label = "رجوع", onAction = onBack)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "المفضلة",
                        color = Gold,
                        fontSize = SaqoulaType.title,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (favorites.isEmpty()) {
                            "لسه مفيش فرق — ضيف فريق من صفحة تفاصيل المباراة"
                        } else {
                            "${favorites.size} فرق • مبارياتهم ونتائجهم وأخبارهم"
                        },
                        color = Muted,
                        fontSize = SaqoulaType.caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (favorites.isEmpty()) {
                TvEmptyState(
                    icon = "★",
                    title = "مفيش فرق في المفضلة لسه",
                    hint = "افتح أي مباراة من «كل المباريات» واضغط «★» جنب اسم الفريق — الفرق هتظهر هنا بمبارياتها وأخبارها.",
                    actionLabel = "رجوع للمباريات",
                    onAction = onBack,
                    tech = "saqoula_favorites • 0 فريق",
                    modifier = Modifier.fillMaxSize().padding(top = (HEADER_HEIGHT_DP + 8).dp),
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().clipToBounds(),
                    contentPadding = PaddingValues(top = (HEADER_HEIGHT_DP + 8).dp, bottom = SaqoulaSpace.S8),
                    verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
                ) {
                    favorites.forEach { team ->
                        item(key = "team-$team") {
                            FavoriteTeamSection(
                                team = team,
                                matches = matches,
                                profile = profileFor(team, profiles),
                                news = newsFor(team, newsByTeam),
                                onOpenMatch = onOpenMatch,
                                onRemove = { FavoritesRepository.remove(context, team) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoriteTeamSection(
    team: String,
    matches: List<ClubMatch>,
    profile: TeamProfile?,
    news: List<NewsItem>,
    onOpenMatch: (ClubMatch) -> Unit,
    onRemove: () -> Unit,
) {
    val accent = teamAccent(team)
    val logo = ClubDirectory.logoFor(team)
    val shape = RoundedCornerShape(SaqoulaRadius.M)

    val upcoming: List<ClubMatch> = remember(matches, team) {
        matches
            .filter { match -> match.status != "finished" && involves(match, team) }
            .sortedBy { matchOrder(it) }
            .take(3)
    }
    val nextFromProfile: List<TeamMatch> = if (upcoming.isEmpty()) {
        profile?.nextMatches.orEmpty().take(3)
    } else {
        emptyList()
    }
    val recentClub: List<ClubMatch> = remember(matches, team) {
        matches
            .filter { match -> match.status == "finished" && involves(match, team) }
            .sortedByDescending { matchOrder(it) }
            .take(3)
    }
    val recentProfile: List<TeamMatch> = if (recentClub.isEmpty()) {
        profile?.lastMatches.orEmpty()
            .filter { it.homeScore != null && it.awayScore != null }
            .takeLast(3)
            .reversed()
    } else {
        emptyList()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardNavy, shape)
            .border(1.dp, accent.copy(alpha = 0.55f), shape)
            .padding(SaqoulaSpace.S12),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        // رأس القسم: شعار الفريق ولونه المميز وترتيبه.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(accent.copy(alpha = 0.14f), RoundedCornerShape(SaqoulaRadius.S))
                .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(40.dp)
                    .background(accent, RoundedCornerShape(SaqoulaRadius.Xs)),
            )
            RemoteImage(url = logo, size = 40.dp, letter = team)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = team,
                    color = accent,
                    fontSize = SaqoulaType.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val standing = standingText(profile?.standing)
                if (standing != null) {
                    Text(
                        text = standing,
                        color = Muted,
                        fontSize = SaqoulaType.caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            ChipButton(label = "★ إزالة", onAction = onRemove)
        }

        // مباريات الفريق الجاية.
        SectionTitle(text = "مباريات $team الجاية", color = accent)
        if (upcoming.isNotEmpty()) {
            upcoming.forEach { match ->
                FavoriteMatchCard(match = match, onOpen = onOpenMatch)
            }
        } else if (nextFromProfile.isNotEmpty()) {
            nextFromProfile.forEach { teamMatch ->
                NextMatchRow(match = teamMatch, teamName = profile?.standing?.teamName ?: team)
            }
        } else {
            EmptySectionLine(text = "مفيش مباريات جاية للفريق ده في البيانات المنشورة دلوقتي")
        }

        // آخر النتائج.
        SectionTitle(text = "آخر نتائج $team", color = accent)
        if (recentClub.isNotEmpty()) {
            recentClub.forEach { match ->
                FinishedMatchRow(match = match)
            }
        } else if (recentProfile.isNotEmpty()) {
            recentProfile.forEach { teamMatch ->
                ResultRow(match = teamMatch, teamName = profile?.standing?.teamName ?: team)
            }
        } else {
            EmptySectionLine(text = "مفيش نتائج حديثة متاحة للفريق ده دلوقتي")
        }

        // أخبار الفريق.
        SectionTitle(text = "أخبار $team", color = accent)
        if (news.isNotEmpty()) {
            news.take(4).forEach { item ->
                NewsRow(item = item, accent = accent)
            }
        } else {
            EmptySectionLine(text = "مفيش أخبار للفريق ده في آخر 72 ساعة")
        }
    }
}

@Composable
private fun SectionTitle(text: String, color: Color) {
    Text(
        text = text,
        color = color,
        fontSize = SaqoulaType.caption,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun EmptySectionLine(text: String) {
    Text(
        text = text,
        color = Muted,
        fontSize = SaqoulaType.caption,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .background(CardNavyHigh, RoundedCornerShape(SaqoulaRadius.S))
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
    )
}

/** كارت مباراة جاية للفريق: بيفتح صفحة التفاصيل زي كروت الرئيسية. */
@Composable
private fun FavoriteMatchCard(
    match: ClubMatch,
    onOpen: (ClubMatch) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    // 0.90.29: نتيجة ووقت فوري من التيك اللحظي (المفضلة كل 2 ثانية).
    val ticks = rememberLiveTicks()
    val tick = findTick(
        ticks,
        null,
        match.kickoff,
        listOf(match.homeNameAr, match.home),
        listOf(match.awayNameAr, match.away),
    )
    val liveActive = isLiveMatch(match) || tick?.isLive == true
    val nowMs = rememberLiveSecond(liveActive)
    val overlay = tick?.overlay(match.homeScore, match.awayScore, nowMs)
    val scoreText = overlay?.let { o ->
        if (o.homeScore != null && o.awayScore != null) "${o.homeScore} - ${o.awayScore}" else null
    } ?: matchScoreText(match)
    val statusText = overlay?.let { o ->
        listOfNotNull(o.stateLabel, o.clock).joinToString(" · ")
    } ?: matchStatusLabel(match)
    val liveNow = overlay?.live == true || (overlay == null && liveActive)
    val statusColor = if (liveNow) Live else matchStatusColor(match)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .background(if (focused) CardNavyHigh else DeepNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen(match) }
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = matchDateLine(match),
                color = Muted,
                fontSize = SaqoulaType.caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(
                modifier = Modifier
                    .background(statusColor.copy(alpha = 0.18f), RoundedCornerShape(SaqoulaRadius.Xs))
                    .padding(horizontal = SaqoulaSpace.S8, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
            ) {
                if (liveNow) PulseDot(dotSize = 8.dp)
                Text(
                    text = statusText,
                    color = statusColor,
                    fontSize = SaqoulaType.caption,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            RemoteImage(
                url = ClubDirectory.logoFor(match.homeNameAr, match.home),
                size = 26.dp,
                letter = match.home,
            )
            Text(
                text = matchTeamName(match.home, match.homeNameAr),
                color = SoftWhite,
                fontSize = SaqoulaType.body,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = scoreText,
                color = Gold,
                fontSize = SaqoulaType.body,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = matchTeamName(match.away, match.awayNameAr),
                color = SoftWhite,
                fontSize = SaqoulaType.body,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            RemoteImage(
                url = ClubDirectory.logoFor(match.awayNameAr, match.away),
                size = 26.dp,
                letter = match.away,
            )
        }
    }
}

/** صف مباراة منتهية من matches.json. */
@Composable
private fun FinishedMatchRow(match: ClubMatch) {
    val date = dayOf(match.kickoff, matchDateLine(match))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(DeepNavy, RoundedCornerShape(SaqoulaRadius.S))
            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.S))
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Text(
            text = date,
            color = Muted,
            fontSize = SaqoulaType.caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(96.dp),
        )
        Text(
            text = matchTeamName(match.home, match.homeNameAr),
            color = SoftWhite,
            fontSize = SaqoulaType.caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = matchScoreText(match),
            color = Gold,
            fontSize = SaqoulaType.body,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = matchTeamName(match.away, match.awayNameAr),
            color = SoftWhite,
            fontSize = SaqoulaType.caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** صف مباراة منتهية من ملف الفريق (team_<club>.json). */
@Composable
private fun ResultRow(match: TeamMatch, teamName: String?) {
    val line = teamMatchLine(match, teamName)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(DeepNavy, RoundedCornerShape(SaqoulaRadius.S))
            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.S))
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Text(
            text = line.date,
            color = Muted,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = line.text,
            color = SoftWhite,
            fontSize = SaqoulaType.caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** سطر مباراة جاية من ملف الفريق (team_<club>.json) لما مفيش كارت كامل في matches.json. */
@Composable
private fun NextMatchRow(match: TeamMatch, teamName: String?) {
    val line = teamMatchLine(match, teamName)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(DeepNavy, RoundedCornerShape(SaqoulaRadius.S))
            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.S))
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Text(
            text = line.date,
            color = Gold,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = line.text,
            color = SoftWhite,
            fontSize = SaqoulaType.caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** سطر خبر للفريق: العنوان + المصدر والوقت النسبي. */
@Composable
private fun NewsRow(item: NewsItem, accent: Color) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    val meta = listOfNotNull(
        item.source?.takeIf { it.isNotBlank() },
        NewsFeed.relativeTime(item.publishedAt),
    ).joinToString(" • ")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .background(if (focused) CardNavyHigh else DeepNavy, shape)
            .border(1.dp, if (focused) accent else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = item.title,
            color = SoftWhite,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (meta.isNotEmpty()) {
            Text(
                text = meta,
                color = accent,
                fontSize = SaqoulaType.caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun profileFor(team: String, profiles: Map<String, TeamProfile>): TeamProfile? {
    val keys = teamKeys(team)
    if (keys.isEmpty()) return null
    return profiles.values.firstOrNull { profile ->
        keys.any { key -> key in teamKeys(profile.clubName, profile.standing?.teamName) }
    }
}

private fun newsFor(team: String, byTeam: Map<String, List<NewsItem>>): List<NewsItem> {
    if (byTeam.isEmpty()) return emptyList()
    val keys = teamKeys(team)
    val direct = byTeam.entries
        .filter { (key, _) -> teamKeys(key).any { it in keys } }
        .flatMap { it.value }
    val result = if (direct.isNotEmpty()) {
        direct
    } else {
        val norm = FavoritesRepository.normalize(team)
        byTeam.entries
            .filter { (key, _) -> norm.isNotBlank() && (key.contains(norm) || norm.contains(key)) }
            .flatMap { it.value }
    }
    return result
        .distinctBy { it.title }
        .sortedByDescending { it.publishedAt.orEmpty() }
}

private fun teamAccent(team: String): Color {
    val key = FavoritesRepository.normalize(team)
    val badge = ClubDirectory.badgeFor(team)
    val names = listOfNotNull(team, badge?.name, badge?.nameAr).joinToString(" ") { FavoritesRepository.normalize(it) }
    return when {
        names.contains("اهلي") || names.contains("ahly") -> Color(0xFFE53935)
        names.contains("ريال") || names.contains("real madrid") || names.contains("madrid") -> Color(0xFFF5C542)
        names.contains("يونايتد") || names.contains("united") || names.contains("مانشستر") -> Color(0xFFFF7043)
        key.isBlank() -> Gold
        else -> Gold
    }
}

private fun dayOf(kickoff: String?, fallback: String): String {
    val raw = kickoff?.trim().orEmpty()
    if (raw.length >= 10 && raw[4] == '-' && raw[7] == '-') return raw.substring(0, 10)
    return fallback
}

private fun standingText(standing: TeamStanding?): String? {
    if (standing == null) return null
    val parts = mutableListOf<String>()
    standing.position?.let { parts += "المركز $it" }
    standing.points?.let { parts += "$it نقطة" }
    standing.played?.let { parts += "من $it مباراة" }
    return if (parts.isEmpty()) null else parts.joinToString(" • ")
}

/** كل المفاتيح اللي ممكن تشير لنفس الفريق: الاسم زي ما هو + الاسمين في دليل الأندية. */
private fun teamKeys(vararg names: String?): Set<String> {
    val keys = mutableSetOf<String>()
    names.forEach { raw ->
        val name = raw?.trim().orEmpty()
        if (name.isBlank()) return@forEach
        keys += FavoritesRepository.normalize(name)
        ClubDirectory.badgeFor(name)?.let { badge ->
            keys += FavoritesRepository.normalize(badge.name)
            badge.nameAr?.let { arabic -> keys += FavoritesRepository.normalize(arabic) }
        }
    }
    return keys
}

private fun involves(match: ClubMatch, team: String): Boolean {
    val teamSet = teamKeys(team)
    if (teamSet.isEmpty()) return false
    val matchKeys = teamKeys(match.home, match.away, match.homeNameAr, match.awayNameAr)
    return matchKeys.any { it in teamSet }
}
