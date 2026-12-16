package com.saqoula.tv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.saqoula.tv.data.GameLineup
import com.saqoula.tv.data.LineupPlayer
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SoftWhite
import java.util.Locale

/**
 * 0.85.x — التشكيل على ملعب حقيقي بدل عمود الأسماء:
 * - ملعب أخضر غامق بخطوط بيضاء رفيعة (حدود، منتصف، دايرة الوسط، جزاء، مرمى).
 * - كل لاعب دايرته 40dp فيها صورته من 365scores/الوركر لو موجودة، والرقم شارة
 *   صغيرة على الحافة، والاسم تحت بخط 12sp (بيصغر لو الاسم طويل من غير قص).
 * - الترتيب حسب الخطة (4-4-2 · 4-3-3 · 3-5-2 …) أو حسب المركز لو الخطة ناقصة.
 * - المضيف فوق بيهجم لأعلى، والضيف تحت بيهجم لأسفل، والبدلاء سطر صغير تحت الملعب.
 */

private val PitchGreen = Color(0xFF0B3B2A)
private val PitchGreenAlt = Color(0xFF0E4733)
private val PitchLineColor = Color(0xCCF5FFF8)
private val PlayerDark = Color(0xFF0A1D17)
private val NumberInk = Color(0xFF10231C)
private val PitchHeight = 356.dp
private val PlayerCircle = 40.dp

@Composable
fun LineupPitchCard(
    lineup: GameLineup,
    homeName: String,
    awayName: String,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(CardNavy, shape)
            .border(1.dp, Line, shape)
            .padding(horizontal = SaqoulaSpace.S8, vertical = SaqoulaSpace.S8),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Text(
            text = "التشكيل",
            color = Gold,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        if (lineup.home.isNotEmpty()) {
            PitchTeamBlock(
                teamName = homeName,
                players = lineup.home,
                formation = lineup.homeFormation ?: lineup.formation,
                bench = lineup.homeBench,
                accent = Gold,
                attackUp = true,
            )
        }
        if (lineup.away.isNotEmpty()) {
            PitchTeamBlock(
                teamName = awayName,
                players = lineup.away,
                formation = lineup.awayFormation ?: lineup.formation,
                bench = lineup.awayBench,
                accent = SoftWhite,
                attackUp = false,
            )
        }
    }
}

@Composable
private fun PitchTeamBlock(
    teamName: String,
    players: List<LineupPlayer>,
    formation: String?,
    bench: List<LineupPlayer>,
    accent: Color,
    attackUp: Boolean,
) {
    val lines = formationLines(players, formation)
    val ordered = if (attackUp) lines.reversed() else lines
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            Text(
                text = teamName,
                color = accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            val plan = formation?.trim().orEmpty()
            if (plan.isNotEmpty()) {
                Text(
                    text = plan,
                    color = SoftWhite.copy(alpha = 0.75f),
                    fontSize = 12.sp,
                    maxLines = 1,
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(PitchHeight)
                .clip(RoundedCornerShape(SaqoulaRadius.S)),
        ) {
            Canvas(Modifier.fillMaxSize()) { drawPitch() }
            Column(
                modifier = Modifier.fillMaxSize().padding(vertical = 6.dp, horizontal = 4.dp),
                verticalArrangement = Arrangement.SpaceEvenly,
            ) {
                ordered.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        row.forEach { player -> PlayerOnPitch(player) }
                    }
                }
            }
        }
        if (bench.isNotEmpty()) {
            BenchStrip(players = bench)
        }
    }
}

@Composable
private fun PlayerOnPitch(player: LineupPlayer) {
    val name = player.displayName.ifBlank { "لاعب" }
    val shown = shortPlayerName(name)
    val photo = player.image?.trim().orEmpty()
    val numberText = player.number?.toString().orEmpty()
    val nameSize = playerNameSize(shown)
    Column(
        modifier = Modifier.width(116.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(modifier = Modifier.size(PlayerCircle)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(PlayerDark),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = numberText.ifEmpty { initials(name) },
                    color = SoftWhite.copy(alpha = 0.85f),
                    fontSize = if (numberText.isNotEmpty()) 14.sp else 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
                if (photo.isNotEmpty()) {
                    AsyncImage(
                        model = photo,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            if (numberText.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(Gold)
                        .border(1.dp, PlayerDark, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = numberText,
                        color = NumberInk,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = shown,
            color = SoftWhite,
            fontSize = nameSize.sp,
            lineHeight = (nameSize + 1).sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BenchStrip(players: List<LineupPlayer>) {
    val names = players.mapNotNull { player ->
        val name = player.displayName
        if (name.isBlank()) {
            null
        } else {
            val number = player.number?.let { "$it " } ?: ""
            number + shortPlayerName(name, 18)
        }
    }
    if (names.isEmpty()) return
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = "البدلاء",
            color = Gold.copy(alpha = 0.9f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        names.forEach { item ->
            Text(
                text = item,
                color = SoftWhite.copy(alpha = 0.85f),
                fontSize = 11.sp,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private fun DrawScope.drawPitch() {
    drawRect(PitchGreen)
    val bands = 8
    val bandHeight = size.height / bands
    for (index in 0 until bands) {
        if (index % 2 == 0) {
            drawRect(
                color = PitchGreenAlt,
                topLeft = Offset(0f, index * bandHeight),
                size = Size(size.width, bandHeight),
            )
        }
    }
    val stroke = 1.5.dp.toPx()
    val pad = 10.dp.toPx()
    val left = pad
    val top = pad
    val width = size.width - pad * 2
    val height = size.height - pad * 2
    val right = left + width
    val bottom = top + height
    val midX = left + width / 2f
    val midY = top + height / 2f

    drawRect(PitchLineColor, topLeft = Offset(left, top), size = Size(width, height), style = Stroke(stroke))
    drawLine(PitchLineColor, Offset(left, midY), Offset(right, midY), strokeWidth = stroke)
    drawCircle(PitchLineColor, radius = 44.dp.toPx(), center = Offset(midX, midY), style = Stroke(stroke))
    drawCircle(PitchLineColor, radius = 2.5.dp.toPx(), center = Offset(midX, midY))

    val boxWidth = width * 0.58f
    val boxHeight = height * 0.20f
    val boxX = left + (width - boxWidth) / 2f
    drawRect(PitchLineColor, Offset(boxX, top), Size(boxWidth, boxHeight), style = Stroke(stroke))
    drawRect(PitchLineColor, Offset(boxX, bottom - boxHeight), Size(boxWidth, boxHeight), style = Stroke(stroke))

    val areaWidth = width * 0.28f
    val areaHeight = height * 0.08f
    val areaX = left + (width - areaWidth) / 2f
    drawRect(PitchLineColor, Offset(areaX, top), Size(areaWidth, areaHeight), style = Stroke(stroke))
    drawRect(PitchLineColor, Offset(areaX, bottom - areaHeight), Size(areaWidth, areaHeight), style = Stroke(stroke))

    val goalWidth = width * 0.12f
    val goalHeight = 3.dp.toPx()
    val goalX = left + (width - goalWidth) / 2f
    drawRect(PitchLineColor, Offset(goalX, top - goalHeight), Size(goalWidth, goalHeight), style = Stroke(stroke))
    drawRect(PitchLineColor, Offset(goalX, bottom), Size(goalWidth, goalHeight), style = Stroke(stroke))

    val spot = 2.dp.toPx()
    drawCircle(PitchLineColor, spot, Offset(midX, top + boxHeight * 0.68f))
    drawCircle(PitchLineColor, spot, Offset(midX, bottom - boxHeight * 0.68f))
}

/** صفوف الخطة من أول حارس المرمى لآخر خط هجوم. */
private fun formationLines(
    players: List<LineupPlayer>,
    formation: String?,
): List<List<LineupPlayer>> {
    val starters = players.take(11)
    if (starters.isEmpty()) return emptyList()
    val keeperIndex = starters.indexOfFirst { positionGroup(it.position) == 0 }
    val keeper = starters.getOrNull(keeperIndex) ?: starters.first()
    val skipIndex = if (keeperIndex >= 0) keeperIndex else 0
    val rest = starters.filterIndexed { index, _ -> index != skipIndex }
    if (rest.isEmpty()) return listOf(listOf(keeper))

    val counts = formation
        ?.split('-', '–', '—', ' ')
        ?.mapNotNull { it.trim().toIntOrNull() }
        ?.filter { it > 0 }
        .orEmpty()
    if (counts.size in 1..4 && counts.sum() == rest.size) {
        val lines = mutableListOf<List<LineupPlayer>>()
        var start = 0
        counts.forEach { count ->
            lines += rest.subList(start, start + count)
            start += count
        }
        return listOf(listOf(keeper)) + lines
    }

    val defenders = rest.filter { positionGroup(it.position) == 1 }.toMutableList()
    val midfielders = rest.filter { positionGroup(it.position) == 2 }.toMutableList()
    val forwards = rest.filter { positionGroup(it.position) == 3 }.toMutableList()
    val unknown = rest.filter { positionGroup(it.position) !in 1..3 }
    if (defenders.isEmpty() && midfielders.isEmpty() && forwards.isEmpty()) {
        val lines = mutableListOf<List<LineupPlayer>>()
        var start = 0
        defaultCounts(rest.size).forEach { count ->
            lines += rest.subList(start, start + count)
            start += count
        }
        return listOf(listOf(keeper)) + lines
    }
    if (unknown.isNotEmpty()) {
        when {
            midfielders.isNotEmpty() -> midfielders.addAll(unknown)
            defenders.isNotEmpty() -> defenders.addAll(unknown)
            forwards.isNotEmpty() -> forwards.addAll(unknown)
            else -> forwards.addAll(unknown)
        }
    }
    val rows = listOf(defenders, midfielders, forwards)
        .filter { it.isNotEmpty() }
        .map { it.toList() }
    return listOf(listOf(keeper)) + rows
}

private fun defaultCounts(outfield: Int): List<Int> = when {
    outfield <= 0 -> emptyList()
    outfield == 1 -> listOf(1)
    outfield == 2 -> listOf(1, 1)
    outfield == 3 -> listOf(1, 1, 1)
    outfield == 4 -> listOf(2, 1, 1)
    outfield == 5 -> listOf(2, 2, 1)
    outfield == 6 -> listOf(2, 2, 2)
    outfield == 7 -> listOf(3, 2, 2)
    outfield == 8 -> listOf(3, 3, 2)
    outfield == 9 -> listOf(4, 3, 2)
    else -> listOf(4, 4, (outfield - 8).coerceAtLeast(1))
}

private fun positionGroup(position: String?): Int {
    val key = position?.trim()?.uppercase(Locale.ROOT).orEmpty()
    if (key.isEmpty()) return -1
    return when {
        key == "GK" || key == "G" || key.startsWith("GK") ||
            key.contains("GOAL") || key.contains("حارس") -> 0
        key == "DF" || key == "D" || key.startsWith("DF") || key.startsWith("D") ||
            key.contains("DEF") || key.contains("BACK") || key.contains("مدافع") -> 1
        key == "MF" || key == "M" || key.startsWith("MF") || key.startsWith("M") ||
            key.contains("MID") || key.contains("وسط") -> 2
        key == "FW" || key == "F" || key == "ST" || key.startsWith("FW") ||
            key.startsWith("F") || key.startsWith("ST") || key.contains("FORW") ||
            key.contains("ATT") || key.contains("هجوم") || key.contains("مهاجم") -> 3
        else -> -1
    }
}

private fun shortPlayerName(raw: String, maxChars: Int = 20): String {
    val text = raw.trim().replace(Regex("\\s+"), " ")
    if (text.length <= maxChars) return text
    val parts = text.split(' ').filter { it.isNotBlank() }
    if (parts.size >= 2) {
        val lastTwo = parts.takeLast(2).joinToString(" ")
        if (lastTwo.length <= maxChars) return lastTwo
        val last = parts.last()
        if (last.length <= maxChars) return last
    }
    return text
}

private fun playerNameSize(name: String): Int = when {
    name.length <= 12 -> 12
    name.length <= 15 -> 11
    name.length <= 18 -> 10
    else -> 9
}

private fun initials(name: String): String {
    val parts = name.trim().split(' ').filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "؟"
        parts.size >= 2 -> parts.first().take(1) + parts.last().take(1)
        else -> parts.first().take(2)
    }
}
