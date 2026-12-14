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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * شاشة «كل المباريات»: كل مباريات matches.json مرتبة بالتاريخ، وكل صف بيفتح تفاصيل المباراة.
 * زر الرجوع في الريموت بيرجع للرئيسية.
 *
 * LazyColumn رأسي لأن الريموت بيتحرك فوق وتحت، وده أخف على جهاز 1 جيجا من صف أفقي طويل.
 */
@Composable
fun MatchesScreen(
    matches: List<ClubMatch>,
    onOpenMatch: (ClubMatch) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    val ordered = remember(matches) { matches.sortedBy { matchOrder(it) } }
    var competitions by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    LaunchedEffect(matches) {
        val clubIds = matches.map { it.clubId }.filter { it.isNotBlank() }.distinct()
        if (clubIds.isEmpty()) return@LaunchedEffect
        val loaded = mutableMapOf<String, String>()
        for (clubId in clubIds) {
            val name = RemoteData.teamProfile(clubId)?.competition
            if (name != null) loaded[clubId] = name
        }
        if (loaded.isNotEmpty()) competitions = loaded
    }

    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "كل المباريات",
                        color = Gold,
                        fontSize = SaqoulaType.title,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${ordered.size} مباراة • مرتبة من الأقرب",
                        color = Muted,
                        fontSize = SaqoulaType.caption,
                    )
                }
                Text(
                    text = "زر الرجوع في الريموت يرجعك للرئيسية",
                    color = Muted,
                    fontSize = SaqoulaType.caption,
                )
            }

            Spacer(Modifier.height(SaqoulaSpace.S12))

            if (ordered.isEmpty()) {
                Text(
                    text = "مفيش مباريات متاحة دلوقتي",
                    color = SoftWhite,
                    fontSize = SaqoulaType.body,
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
                    itemsIndexed(items = ordered) { index, match ->
                        MatchRow(
                            match = match,
                            competition = competitions[match.clubId],
                            index = index,
                            onOpen = onOpenMatch,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchRow(
    match: ClubMatch,
    competition: String?,
    index: Int,
    onOpen: (ClubMatch) -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    val statusColor = matchStatusColor(match)

    Column(
        modifier = modifier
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
                text = competition ?: "البطولة لسه مش معروفة",
                color = Muted,
                fontSize = SaqoulaType.caption,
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
        ) {
            Text(
                text = matchTeamName(match.home, match.homeNameAr),
                color = SoftWhite,
                fontSize = SaqoulaType.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Start,
            )
            Text(
                text = matchScoreText(match),
                color = Gold,
                fontSize = SaqoulaType.bodyLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = SaqoulaSpace.S12),
            )
            Text(
                text = matchTeamName(match.away, match.awayNameAr),
                color = SoftWhite,
                fontSize = SaqoulaType.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End,
            )
        }

        Text(text = matchDateLine(match), color = Muted, fontSize = SaqoulaType.caption)
    }
}
