package com.saqoula.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.SeedRepository
import com.saqoula.tv.ui.theme.AlertRed
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SoftWhite
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val arabicLocale = Locale("ar", "EG")

@Composable
fun HomeScreen() {
    val context = LocalContext.current
    val matches = remember { SeedRepository.matches(context) }
    val prayer = remember { SeedRepository.prayerTimes(context) }
    val news = remember { SeedRepository.news(context) }

    val now = LocalDateTime.now()
    val nextPrayer = nextPrayer(prayer.times, now.toLocalTime())

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 40.dp, vertical = 28.dp),
    ) {
        HeaderBar(nextPrayer?.first, nextPrayer?.second)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(top = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            matches.forEach { match ->
                MatchCard(match = match, modifier = Modifier.weight(1f))
            }
        }

        NewsTicker(news)
    }
}

@Composable
private fun HeaderBar(prayerName: String?, minutesLeft: Long?) {
    val today = java.time.LocalDate.now()
    val hijri = HijrahDate.from(today)
    val hijriText = DateTimeFormatter.ofPattern("d MMMM yyyy", arabicLocale).format(hijri)
    val gregorian = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", arabicLocale).format(today)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(
                text = "Madrid",
                color = Gold,
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(text = "$gregorian • $hijriText", color = Muted, fontSize = 18.sp)
        }

        Column(horizontalAlignment = Alignment.End) {
            if (prayerName != null && minutesLeft != null) {
                Text(text = "الصلاة القادمة: $prayerName", color = SoftWhite, fontSize = 26.sp)
                Text(text = "بعد $minutesLeft دقيقة", color = Gold, fontSize = 22.sp)
            } else {
                Text(text = "الصلاة القادمة: —", color = Muted, fontSize = 22.sp)
            }
        }
    }
}

@Composable
private fun MatchCard(match: ClubMatch, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .height(360.dp)
            .background(CardNavy, RoundedCornerShape(24.dp))
            .border(
                width = if (focused) 4.dp else 1.dp,
                color = if (focused) Gold else Color(0x33FFFFFF),
                shape = RoundedCornerShape(24.dp),
            )
            .onFocusChanged { focused = it.isFocused }
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text = match.clubName, color = Gold, fontSize = 24.sp, fontWeight = FontWeight.Bold)

        Text(
            text = if (match.away.isBlank()) match.home else "${match.home}  ×  ${match.away}",
            color = SoftWhite,
            fontSize = 26.sp,
            fontWeight = FontWeight.SemiBold,
        )

        Text(text = statusLine(match), color = SoftWhite, fontSize = 22.sp)

        if (match.homeScore != null && match.awayScore != null) {
            Text(
                text = "${match.homeScore} - ${match.awayScore}",
                color = Gold,
                fontSize = 44.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        Text(text = scorersLine(match), color = Muted, fontSize = 18.sp)

        val firstChannel = match.channels.firstOrNull()
        Text(
            text = when {
                firstChannel == null -> "القناة: لم يُعلن بعد"
                firstChannel.name == null -> "القناة: لم يُعلن بعد"
                else -> "القناة: ${firstChannel.name}"
            },
            color = SoftWhite,
            fontSize = 20.sp,
        )
        Text(
            text = if (firstChannel?.commentator == null) "المعلق: لم يُعلن بعد" else "المعلق: ${firstChannel.commentator}",
            color = SoftWhite,
            fontSize = 20.sp,
        )
    }
}

private fun statusLine(match: ClubMatch): String = when (match.status) {
    "live" -> if (match.minute != null) "الدقيقة ${match.minute}" else "مباشر"
    "halftime" -> "نهاية الشوط الأول"
    "finished" -> "انتهت المباراة"
    "delayed" -> "متأجل"
    "unknown" -> "لسه"
    else -> match.kickoff?.let { kickoffText(it) } ?: "لسه"
}

private fun kickoffText(kickoff: String): String = try {
    val time = LocalDateTime.parse(kickoff.substringBeforeLast('+')).toLocalTime()
    val formatter = DateTimeFormatter.ofPattern("h:mm a", arabicLocale)
    "البداية ${formatter.format(time)}"
} catch (error: Exception) {
    "لسه"
}

private fun scorersLine(match: ClubMatch): String {
    val home = match.scorersHome
    val away = match.scorersAway
    return when {
        home.isEmpty() && away.isEmpty() -> "الهدافين: —"
        away.isEmpty() -> "${match.home}: ${home.joinToString(" | ")}"
        home.isEmpty() -> "${match.away}: ${away.joinToString(" | ")}"
        else -> "${match.home}: ${home.joinToString(" | ")}  •  ${match.away}: ${away.joinToString(" | ")}"
    }
}

@Composable
private fun NewsTicker(news: List<String>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 20.dp)
            .background(CardNavy, RoundedCornerShape(12.dp))
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = "أخبار", color = AlertRed, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Box(modifier = Modifier.width(16.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
            items(news) { item ->
                Text(text = item, color = SoftWhite, fontSize = 20.sp, textAlign = TextAlign.Start)
            }
        }
    }
}

private fun nextPrayer(times: Map<String, LocalTime>, now: LocalTime): Pair<String, Long>? {
    if (times.isEmpty()) return null
    val sorted = times.entries.sortedBy { it.value }
    val next = sorted.firstOrNull { it.value.isAfter(now) } ?: sorted.first()
    val minutes = ChronoUnit.MINUTES.between(now, next.value)
    return next.key to if (minutes < 0) minutes + 24 * 60 else minutes
}
