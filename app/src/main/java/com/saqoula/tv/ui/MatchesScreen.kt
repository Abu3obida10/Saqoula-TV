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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Muted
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 24.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(text = "كل المباريات", color = Gold, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "${ordered.size} مباراة • مرتبة من الأقرب",
                    color = Muted,
                    fontSize = 16.sp,
                )
            }
            Text(
                text = "زر الرجوع في الريموت يرجعك للرئيسية",
                color = Muted,
                fontSize = 16.sp,
            )
        }

        Spacer(Modifier.height(8.dp))

        if (ordered.isEmpty()) {
            Text(text = "مفيش مباريات متاحة دلوقتي", color = SoftWhite, fontSize = 20.sp)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(items = ordered) { _, match ->
                    MatchRow(
                        match = match,
                        competition = competitions[match.clubId],
                        onOpen = onOpenMatch,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun MatchRow(
    match: ClubMatch,
    competition: String?,
    onOpen: (ClubMatch) -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    val statusColor = matchStatusColor(match)

    Column(
        modifier = modifier
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(
                width = if (focused) 4.dp else 1.dp,
                color = if (focused) Gold else Color(0x33FFFFFF),
                shape = shape,
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen(match) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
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
                fontSize = 16.sp,
            )
            Box(
                modifier = Modifier
                    .background(statusColor.copy(alpha = 0.18f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = matchStatusLabel(match),
                    color = statusColor,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = matchTeamName(match.home),
                color = SoftWhite,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Start,
            )
            Text(
                text = matchScoreText(match),
                color = Gold,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            Text(
                text = matchTeamName(match.away),
                color = SoftWhite,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End,
            )
        }

        Text(text = matchDateLine(match), color = Muted, fontSize = 16.sp)
    }
}
