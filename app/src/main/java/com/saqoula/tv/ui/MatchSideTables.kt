package com.saqoula.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.StandingRow
import com.saqoula.tv.data.TeamMatch
import com.saqoula.tv.data.TeamProfile
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SoftWhite
import com.saqoula.tv.ui.theme.Success
import com.saqoula.tv.ui.theme.Warning

/**
 * 0.48.0 — جدول فريق صغير في صفحة المباراة: آخر 5 نتائج ملونة (ف/ت/خ) +
 * المركز والنقاط + الملعب.
 *
 * المصدر: team_<club>.json (النتايج) وstandings.json (المركز والنقاط وآخر
 * النتايج). أي حقل مش موجود بيتشال سطره — مفيش «لم يُعلن» ولا رقم بيتألف.
 */
internal data class SideTable(
    val teamName: String,
    val form: List<Char>,
    val position: Int?,
    val points: Int?,
    val coach: String?,
    val venue: String?,
) {
    val hasAny: Boolean
        get() = form.isNotEmpty() || position != null || points != null ||
            !coach.isNullOrBlank() || !venue.isNullOrBlank()
}

/** بيبني جدول الفريق من ملفه، وبيرجع لصفحة الترتيب لو الملف مش موجود. */
internal fun sideTableFor(
    teamName: String,
    profile: TeamProfile?,
    standing: StandingRow?,
    venueHint: String?,
): SideTable {
    val fromProfile = profile?.lastMatches.orEmpty()
        .mapNotNull { resultLetter(it, teamName) }
        .takeLast(5)
    val fromStanding = standing?.form.orEmpty()
        .map { character -> character.uppercaseChar() }
        .filter { it == 'W' || it == 'D' || it == 'L' }
        .map { if (it == 'W') 'ف' else if (it == 'D') 'ت' else 'خ' }
        .takeLast(5)

    return SideTable(
        teamName = teamName,
        form = if (fromProfile.isNotEmpty()) fromProfile else fromStanding,
        position = profile?.standing?.position ?: standing?.position,
        points = profile?.standing?.points ?: standing?.points,
        coach = null,
        venue = venueHint?.trim()?.takeUnless { it.isBlank() },
    )
}

/** حرف نتيجة مباراة من زاوية الفريق: ف / ت / خ. */
private fun resultLetter(match: TeamMatch, teamName: String): Char? {
    val home = match.homeScore ?: return null
    val away = match.awayScore ?: return null
    val isHome = match.home.trim().equals(teamName.trim(), ignoreCase = true)
    val isAway = match.away.trim().equals(teamName.trim(), ignoreCase = true)
    if (!isHome && !isAway) return null
    val forGoals = if (isHome) home else away
    val againstGoals = if (isHome) away else home
    return when {
        forGoals > againstGoals -> 'ف'
        forGoals < againstGoals -> 'خ'
        else -> 'ت'
    }
}

/** الجدولين جنب بعض — لو الاتنين فاضيين القسم كله مش بيتعرض. */
@Composable
internal fun SideTablesRow(
    home: SideTable,
    away: SideTable,
    modifier: Modifier = Modifier,
) {
    if (!home.hasAny && !away.hasAny) return
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        if (home.hasAny) SideTableCard(table = home, modifier = Modifier.weight(1f))
        if (away.hasAny) SideTableCard(table = away, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SideTableCard(table: SideTable, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Column(
        modifier = modifier
            .background(CardNavy, shape)
            .border(1.dp, Line, shape)
            .padding(horizontal = SaqoulaSpace.S8, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        TableLine(text = table.teamName, color = Gold, size = 12.sp, bold = true)

        if (table.form.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                table.form.forEach { letter ->
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .background(
                                formColor(letter).copy(alpha = 0.22f),
                                RoundedCornerShape(4.dp),
                            )
                            .border(1.dp, formColor(letter), RoundedCornerShape(4.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = letter.toString(),
                            color = formColor(letter),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        TableLine(text = standingLine(table.position, table.points), color = SoftWhite, size = 10.sp)
        TableLine(
            text = table.coach?.let { "المدرب: " + refLtr(it) },
            color = Muted,
            size = 10.sp,
        )
        TableLine(
            text = table.venue?.let { "الملعب: " + refLtr(it) },
            color = Muted,
            size = 10.sp,
        )
    }
}

/** «المركز 2 • 26 نقطة» — وبينشال الجزء الناقص. */
private fun standingLine(position: Int?, points: Int?): String? {
    val parts = listOfNotNull(
        position?.let { "المركز $it" },
        points?.let { "$it نقطة" },
    )
    return if (parts.isEmpty()) null else parts.joinToString(" • ")
}

private fun formColor(letter: Char): Color = when (letter) {
    'ف' -> Success
    'خ' -> Live
    else -> Warning
}

@Composable
private fun TableLine(
    text: String?,
    color: Color,
    size: TextUnit,
    bold: Boolean = false,
) {
    val shown = text?.trim().orEmpty()
    if (shown.isBlank()) return
    Text(
        text = shown,
        color = color,
        fontSize = size,
        lineHeight = (size.value + 3).sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        maxLines = 1,
        softWrap = false,
    )
}
