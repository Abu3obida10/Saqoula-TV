package com.saqoula.tv.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.ClubDirectory
import com.saqoula.tv.data.H2HBlock
import com.saqoula.tv.data.H2HMeeting
import com.saqoula.tv.data.MatchPageExtras
import com.saqoula.tv.data.StatPair
import com.saqoula.tv.data.TeamResult
import com.saqoula.tv.data.TeamStatus
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SoftWhite
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * 0.58.0 — أقسام صفحة المباراة الجديدة (المواجهات / حالة الفريقين / الإحصائيات).
 *
 * بتتضاف لـLazyColumn صفحة المباراة بسطر واحد:
 * `matchExtrasItems(extras, homeName, awayName)`
 *
 * كل قسم بيضاف لعنصر مستقل بيتاخد الفوكس لوحده، فالسكرول بينزل مع فوكس الريموت
 * (focusScroller جوه كل قسم)، وأي قسم بياناته مش موجودة بيتشال خالص — مفيش قسم فاضي.
 * كل السطور في سطر واحد بـ11sp زي صفحة المباراة الحالية، ومن غير مساحات فاضية.
 */

private val ExtrasTitleSize = 12.sp
private val ExtrasMetaSize = 11.sp
private val ExtrasLine = 13.sp

/** ألوان W/D/L زي ما متفق عليها في التصميم: فوز أخضر، تعادل كهرماني، خسارة أحمر. */
private val WinGreen = Color(0xFF3FA45B)
private val DrawAmber = Color(0xFFD9A527)
private val LoseRed = Color(0xFFC8433B)

/**
 * بيضيف عناصر الأقسام الجديدة لصفحة المباراة. بيتنادى مرة واحدة جوه FixtureDetailsBody.
 * الترتيب: المواجهات ← حالة الفريقين ← الإحصائيات (زي طلب صاحب المشروع).
 */
fun LazyListScope.matchExtrasItems(
    extras: MatchPageExtras,
    homeName: String,
    awayName: String,
) {
    val h2h = extras.h2h
    if (h2h != null && h2h.meetings.isNotEmpty()) {
        item(key = "extras_h2h") { H2HSection(h2h, homeName, awayName) }
    }
    if (extras.homeStatus?.hasAnything == true || extras.awayStatus?.hasAnything == true) {
        item(key = "extras_teams") {
            TeamStateSection(homeName, extras.homeStatus, awayName, extras.awayStatus)
        }
    }
    if (extras.stats.isNotEmpty()) {
        item(key = "extras_stats") { MatchStatsSection(extras.stats, homeName, awayName) }
    }
}

// ------------------------------------------------------------------
// المواجهات المباشرة
// ------------------------------------------------------------------

@Composable
private fun H2HSection(block: H2HBlock, homeName: String, awayName: String) {
    ExtrasSection(title = "وجه لوجه") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            Text(
                text = block.total?.let { "إجمالي $it مباراة" } ?: "المواجهات السابقة",
                color = Gold,
                fontSize = ExtrasMetaSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            block.homeWins?.let { wins ->
                SplitChip(label = homeName, value = wins, color = WinGreen)
            }
            block.draws?.let { draws ->
                SplitChip(label = "تعادل", value = draws, color = DrawAmber)
            }
            block.awayWins?.let { wins ->
                SplitChip(label = awayName, value = wins, color = LoseRed)
            }
        }
        block.meetings.take(5).forEach { meeting ->
            val line = h2hMeetingLine(meeting, homeName, awayName)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = ltr(meeting.dateLabel),
                    color = Muted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    modifier = Modifier.width(62.dp),
                )
                Text(
                    text = line.text,
                    color = SoftWhite,
                    fontSize = ExtrasMetaSize,
                    lineHeight = ExtrasLine,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                if (line.result.isNotBlank()) {
                    Text(
                        text = line.result,
                        color = line.color,
                        fontSize = ExtrasMetaSize,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private data class H2HLine(
    val text: String,
    val result: String,
    val color: Color,
)

private fun h2hNameKey(raw: String?): String {
    if (raw == null) return ""
    return raw.trim()
        .lowercase(Locale.ROOT)
        .replace(Regex("[\\u064B-\\u0652\\u0670\\u0640]"), "")
        .replace('أ', 'ا')
        .replace('إ', 'ا')
        .replace('آ', 'ا')
        .replace('ى', 'ي')
        .replace('ة', 'ه')
        .replace(Regex("[\\s\\p{P}\\p{S}]+"), "")
        .let { if (it.length > 2 && it.startsWith("ال")) it.substring(2) else it }
}

private fun h2hNameMatches(first: String?, second: String?): Boolean {
    val a = h2hNameKey(first)
    val b = h2hNameKey(second)
    if (a.isEmpty() || b.isEmpty()) return false
    if (a == b) return true
    val shorter = if (a.length <= b.length) a else b
    val longer = if (a.length <= b.length) b else a
    return shorter.length >= 3 && longer.contains(shorter)
}

private fun h2hMeetingLine(
    meeting: H2HMeeting,
    homeName: String,
    awayName: String,
): H2HLine {
    val meetingHome = meeting.homeAr.orEmpty()
    val meetingAway = meeting.awayAr.orEmpty()
    val homeIsMeetingHome = h2hNameMatches(meetingHome, homeName)
    val homeIsMeetingAway = h2hNameMatches(meetingAway, homeName)
    val awayIsMeetingHome = h2hNameMatches(meetingHome, awayName)
    val awayIsMeetingAway = h2hNameMatches(meetingAway, awayName)
    val followHome = when {
        homeIsMeetingHome && !homeIsMeetingAway -> true
        homeIsMeetingAway && !homeIsMeetingHome -> false
        awayIsMeetingAway && !awayIsMeetingHome -> true
        awayIsMeetingHome && !awayIsMeetingAway -> false
        else -> true
    }
    val opponentRaw = if (followHome) meetingAway else meetingHome
    val opponent = ClubDirectory.arabicFor(opponentRaw)?.trim().orEmpty().ifBlank { opponentRaw }
    val forGoals = if (followHome) meeting.scoreHome else meeting.scoreAway
    val againstGoals = if (followHome) meeting.scoreAway else meeting.scoreHome
    val score = if (forGoals != null && againstGoals != null) {
        ltr("$forGoals - $againstGoals")
    } else {
        ""
    }
    val code = when {
        forGoals == null || againstGoals == null -> "•"
        forGoals > againstGoals -> "ف"
        forGoals < againstGoals -> "خ"
        else -> "ت"
    }
    val outcome = when (code) {
        "ف" -> "فوز"
        "خ" -> "خسارة"
        "ت" -> "تعادل"
        else -> ""
    }
    val color = when (code) {
        "ف" -> WinGreen
        "خ" -> LoseRed
        else -> Muted
    }
    val text = if (score.isEmpty()) "ضد $opponent" else "ضد $opponent  $score"
    val result = listOf(outcome, code).filter { it.isNotBlank() }.joinToString(" · ")
    return H2HLine(text = text, result = result, color = color)
}

@Composable
private fun SplitChip(label: String, value: Int, color: Color) {
    Row(
        modifier = Modifier
            .background(color.copy(alpha = 0.16f), RoundedCornerShape(SaqoulaRadius.Pill))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            color = Muted,
            fontSize = ExtrasMetaSize,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value.toString(),
            color = color,
            fontSize = ExtrasMetaSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

// ------------------------------------------------------------------
// حالة الفريقين
// ------------------------------------------------------------------

@Composable
private fun TeamStateSection(
    homeName: String,
    homeStatus: TeamStatus?,
    awayName: String,
    awayStatus: TeamStatus?,
) {
    ExtrasSection(title = "حالة الفريقين") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
        ) {
            TeamStateColumn(
                teamName = homeName,
                status = homeStatus,
                accent = Gold,
                modifier = Modifier.weight(1f),
            )
            TeamStateColumn(
                teamName = awayName,
                status = awayStatus,
                accent = Muted,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun TeamStateColumn(
    teamName: String,
    status: TeamStatus?,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = teamName,
            color = accent,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val results = status?.results.orEmpty()
        if (results.isEmpty()) {
            Text(
                text = "مفيش نتايج محفوظة للفريق",
                color = Muted,
                fontSize = ExtrasMetaSize,
                maxLines = 1,
            )
        } else {
            results.forEach { result -> TeamResultRow(result) }
            Text(
                text = "أهداف " + (status?.goalsFor ?: 0) + " / عليه " + (status?.goalsAgainst ?: 0) + " في آخر " + results.size,
                color = SoftWhite,
                fontSize = ExtrasMetaSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        status?.coach?.let { coach ->
            Text(
                text = "المدرب: " + coach,
                color = SoftWhite,
                fontSize = ExtrasMetaSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        status?.stadium?.let { stadium ->
            Text(
                text = "الملعب: " + stadium,
                color = Muted,
                fontSize = ExtrasMetaSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun TeamResultRow(result: TeamResult) {
    val color = when (result.result) {
        "W" -> WinGreen
        "D" -> DrawAmber
        "L" -> LoseRed
        else -> Muted
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .background(color.copy(alpha = 0.22f), RoundedCornerShape(3.dp))
                .border(1.dp, color, RoundedCornerShape(3.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = result.result ?: "•",
                color = color,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
        Text(
            text = buildString {
                result.opponent?.let { append(it) }
                result.score?.let { score ->
                    if (isNotEmpty()) append(" ")
                    append(score)
                }
                if (isEmpty()) append("مفيش بيانات")
            },
            color = SoftWhite,
            fontSize = ExtrasMetaSize,
            lineHeight = ExtrasLine,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

// ------------------------------------------------------------------
// إحصائيات المباراة
// ------------------------------------------------------------------

@Composable
private fun MatchStatsSection(stats: List<StatPair>, homeName: String, awayName: String) {
    ExtrasSection(title = "إحصائيات المباراة") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            Text(
                text = homeName,
                color = Gold,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = awayName,
                color = Muted,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
        }
        stats.forEach { stat -> StatBar(stat) }
    }
}

@Composable
private fun StatBar(stat: StatPair) {
    val home = stat.home ?: 0.0
    val away = stat.away ?: 0.0
    val total = home + away
    val homeFraction = when {
        total <= 0.0 -> 0.5f
        else -> (home / total).toFloat()
    }.coerceIn(0.02f, 0.98f)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            Text(
                text = stat.label,
                color = SoftWhite,
                fontSize = ExtrasMetaSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = statText(stat.home, stat.percent),
                color = Gold,
                fontSize = ExtrasMetaSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                textAlign = TextAlign.End,
                modifier = Modifier.width(52.dp),
            )
            Text(
                text = statText(stat.away, stat.percent),
                color = Muted,
                fontSize = ExtrasMetaSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                textAlign = TextAlign.End,
                modifier = Modifier.width(52.dp),
            )
        }
        Row(modifier = Modifier.fillMaxWidth().height(4.dp)) {
            Box(
                modifier = Modifier
                    .weight(homeFraction)
                    .fillMaxHeight()
                    .background(Gold, RoundedCornerShape(2.dp)),
            )
            Spacer(Modifier.width(2.dp))
            Box(
                modifier = Modifier
                    .weight(1f - homeFraction)
                    .fillMaxHeight()
                    .background(Line, RoundedCornerShape(2.dp)),
            )
        }
    }
}

/** «12» أو «45%» أو «1.86» — الأرقام العشرية بيتعرض منها اثنين بس. */
private fun statText(value: Double?, percent: Boolean): String {
    if (value == null) return "مش متاح"
    val rounded = Math.round(value * 100.0) / 100.0
    val text = if (rounded % 1.0 == 0.0) rounded.toInt().toString() else rounded.toString()
    return if (percent) "$text%" else text
}

// ------------------------------------------------------------------
// غلاف القسم: فوكس + سكرول مع الفوكس (نفس DetailSection بتاع صفحة المباراة)
// ------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.extrasFocusScroller(): Modifier {
    val requester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    return this
        .bringIntoViewRequester(requester)
        .onFocusChanged { focusState ->
            if (focusState.isFocused) {
                scope.launch { runCatching { requester.bringIntoView() } }
            }
        }
}

@Composable
private fun ExtrasSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .extrasFocusScroller()
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .padding(horizontal = SaqoulaSpace.S8, vertical = SaqoulaSpace.S4),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = title,
            color = Gold,
            fontSize = ExtrasTitleSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        content()
    }
}
