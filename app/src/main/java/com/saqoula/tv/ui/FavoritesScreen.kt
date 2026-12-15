package com.saqoula.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.data.ClubDirectory
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.FavoritesRepository
import com.saqoula.tv.data.TeamMatch
import com.saqoula.tv.data.TeamProfile
import com.saqoula.tv.data.TeamStanding
import com.saqoula.tv.image.RemoteImage
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.DeepNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * شاشة «المفضلة» — الفرق اللي المستخدم ضافها بـ«★» من صفحة تفاصيل المباراة.
 *
 * على اليمين قايمة الفرق المفضلة (بتتحفظ في SharedPreferences باسم saqoula_favorites)،
 * وعلى الشمال مباريات الفريق المختار الجاية: كروت من matches.json بتفتح صفحة التفاصيل،
 * ولو مفيش كروت بيعرض أقرب مبارياته من ملف الفريق team_<club>.json.
 * كل البيانات من الملفات المنشورة؛ لو مفيش نت الشاشة بتعرض اللي عندها من غير كراش.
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
    var selectedTeam by remember { mutableStateOf("") }
    var profiles by remember { mutableStateOf<Map<String, TeamProfile>>(emptyMap()) }

    LaunchedEffect(matches) {
        val clubIds = matches.map { it.clubId }.filter { it.isNotBlank() }.distinct()
        if (clubIds.isEmpty()) return@LaunchedEffect
        val loaded = mutableMapOf<String, TeamProfile>()
        clubIds.forEach { clubId ->
            RemoteData.teamProfile(clubId)?.let { profile -> loaded[clubId] = profile }
        }
        if (loaded.isNotEmpty()) profiles = loaded
    }

    // الفريق المختار، ولو مفيش اختيار (أو اتشال) بنرجع لأول فريق في المفضلة.
    val activeName: String = favorites
        .firstOrNull { FavoritesRepository.sameTeam(it, selectedTeam) }
        ?: favorites.firstOrNull().orEmpty()

    val activeProfile: TeamProfile? = if (activeName.isBlank()) {
        null
    } else {
        profiles.values.firstOrNull { profile ->
            teamKeys(activeName).any { key -> key in teamKeys(profile.clubName, profile.standing?.teamName) }
        }
    }

    val upcoming: List<ClubMatch> = remember(matches, activeName) {
        if (activeName.isBlank()) {
            emptyList()
        } else {
            matches
                .filter { match -> match.status != "finished" && involves(match, activeName) }
                .sortedBy { matchOrder(it) }
        }
    }

    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
        ) {
            Row(
                // 0.55.0: هيدر ثابت 46dp بخلفية DeepNavy (بره أي سكرول).
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HEADER_HEIGHT_DP.dp)
                    .background(DeepNavy, RoundedCornerShape(SaqoulaRadius.S))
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
                            "${favorites.size} فريق • مبارياتهم الجاية"
                        },
                        color = Muted,
                        fontSize = SaqoulaType.caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (activeName.isNotBlank()) {
                    val teamToRemove = activeName
                    ChipButton(
                        label = "★ إزالة $teamToRemove",
                        onAction = {
                            FavoritesRepository.remove(context, teamToRemove)
                            selectedTeam = ""
                        },
                    )
                }
            }

            if (favorites.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
                    ) {
                        Text(
                            text = "★",
                            color = Gold,
                            fontSize = SaqoulaType.score,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "افتح أي مباراة من «كل المباريات» واضغط «★» جنب اسم الفريق",
                            color = SoftWhite,
                            fontSize = SaqoulaType.body,
                        )
                        Text(
                            text = "الفرق المفضلة بتظهر هنا بمبارياتها الجاية",
                            color = Muted,
                            fontSize = SaqoulaType.caption,
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
                ) {
                    LazyColumn(
                        modifier = Modifier.width(340.dp).fillMaxHeight().clipToBounds(),
                        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                    ) {
                        itemsIndexed(items = favorites) { index, team ->
                            FavoriteTeamRow(
                                team = team,
                                index = index,
                                selected = FavoritesRepository.sameTeam(team, activeName),
                                onSelect = { selectedTeam = team },
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                    ) {
                        Text(
                            text = if (activeName.isBlank()) "اختار فريق" else "مباريات $activeName الجاية",
                            color = SoftWhite,
                            fontSize = SaqoulaType.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val standing = standingText(activeProfile?.standing)
                        if (standing != null) {
                            Text(
                                text = standing,
                                color = Gold,
                                fontSize = SaqoulaType.caption,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (upcoming.isNotEmpty()) {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
                                itemsIndexed(items = upcoming) { index, match ->
                                    FavoriteMatchCard(
                                        match = match,
                                        index = index,
                                        onOpen = onOpenMatch,
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "مفيش مباريات جاية للفريق ده في البيانات المنشورة دلوقتي",
                                color = Muted,
                                fontSize = SaqoulaType.caption,
                            )
                            val next: List<TeamMatch> = activeProfile?.nextMatches.orEmpty().take(6)
                            if (next.isEmpty()) {
                                Text(
                                    text = "ملف الفريق لسه مش متاح — لو النت رجع هيتحدث لوحده",
                                    color = Muted,
                                    fontSize = SaqoulaType.caption,
                                )
                            } else {
                                Text(
                                    text = "من ملف الفريق",
                                    color = Gold,
                                    fontSize = SaqoulaType.caption,
                                    fontWeight = FontWeight.Bold,
                                )
                                next.forEach { teamMatch ->
                                    NextMatchRow(
                                        match = teamMatch,
                                        teamName = activeProfile?.standing?.teamName ?: activeName,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoriteTeamRow(
    team: String,
    index: Int,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    val logo = ClubDirectory.logoFor(team)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .entranceStagger(index)
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .background(
                color = when {
                    selected -> Gold.copy(alpha = 0.16f)
                    focused -> CardNavyHigh
                    else -> CardNavy
                },
                shape = shape,
            )
            .border(1.dp, if (selected || focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onSelect() }
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        RemoteImage(url = logo, size = 32.dp, letter = team)
        Text(
            text = team,
            color = if (selected) Gold else SoftWhite,
            fontSize = SaqoulaType.body,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = if (selected) "★ مختار" else "★",
            color = if (selected) Gold else Muted,
            fontSize = SaqoulaType.caption,
        )
    }
}

/** كارت مباراة جاية للفريق: بيفتح صفحة التفاصيل زي كروت الرئيسية. */
@Composable
private fun FavoriteMatchCard(
    match: ClubMatch,
    index: Int,
    onOpen: (ClubMatch) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    val statusColor = matchStatusColor(match)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .entranceStagger(index)
            .focusLift(focused, cornerRadius = SaqoulaRadius.M)
            .pressBounce()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen(match) }
            .padding(horizontal = SaqoulaSpace.S16, vertical = SaqoulaSpace.S12),
        verticalArrangement = Arrangement.spacedBy(6.dp),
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
                    .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S4),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            ) {
                if (isLiveMatch(match)) PulseDot(dotSize = 8.dp)
                Text(
                    text = matchStatusLabel(match),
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
                size = 28.dp,
                letter = match.home,
            )
            Text(
                text = matchTeamName(match.home, match.homeNameAr),
                color = SoftWhite,
                fontSize = SaqoulaType.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = matchScoreText(match),
                color = Gold,
                fontSize = SaqoulaType.bodyLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = matchTeamName(match.away, match.awayNameAr),
                color = SoftWhite,
                fontSize = SaqoulaType.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            RemoteImage(
                url = ClubDirectory.logoFor(match.awayNameAr, match.away),
                size = 28.dp,
                letter = match.away,
            )
        }
    }
}

/** سطر مباراة من ملف الفريق (team_<club>.json) لما مفيش كارت كامل في matches.json. */
@Composable
private fun NextMatchRow(match: TeamMatch, teamName: String?) {
    val line = teamMatchLine(match, teamName)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.S))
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
