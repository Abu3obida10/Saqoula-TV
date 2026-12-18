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
import com.saqoula.tv.data.normalizeArabic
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

/** علامات لاعب واحد: عدد أهدافه وعدد الأسيستات من أحداث المباراة. */
data class LineupMark(
    val goals: Int = 0,
    val assists: Int = 0,
)

@Composable
fun LineupPitchCard(
    lineup: GameLineup,
    homeName: String,
    awayName: String,
    homeMarks: Map<String, LineupMark> = emptyMap(),
    awayMarks: Map<String, LineupMark> = emptyMap(),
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
                marks = homeMarks,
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
                marks = awayMarks,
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
    marks: Map<String, LineupMark> = emptyMap(),
    accent: Color,
    attackUp: Boolean,
) {
    val plan = androidx.compose.runtime.remember(players, formation) {
        buildPitchPlan(players, formation)
    }
    val ordered = if (attackUp) plan.rows.reversed() else plan.rows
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
            val planLabel = plan.label
            if (!planLabel.isNullOrBlank()) {
                Text(
                    // 0.90.24: أرقام الخطة معزولة LTR عشان RTL ما يقلبهاش (4-3-2-1 مش 2-4-3-1)
                    text = "الخطة " + ltr(planLabel),
                    color = SoftWhite.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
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
                        row.forEach { player -> PlayerOnPitch(player, markFor(player, marks)) }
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
private fun PlayerOnPitch(player: LineupPlayer, mark: LineupMark?) {
    val name = player.displayName.ifBlank { "لاعب" }
    val shown = shortPlayerName(name)
    val photo = player.image?.trim().orEmpty()
    val numberText = player.number?.toString().orEmpty()
    val nameSize = playerNameSize(shown)
    val markLine = markText(mark)
    Column(
        modifier = Modifier.width(116.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(modifier = Modifier.height(12.dp), contentAlignment = Alignment.Center) {
            if (markLine.isNotEmpty()) {
                Text(
                    text = markLine,
                    color = Gold,
                    fontSize = 9.sp,
                    lineHeight = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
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

/** «⚽» أو «⚽×2» مع «👟» لصاحب الأسيست (جزمة كورة) — والاتنين لو الاتنين. */
private fun markText(mark: LineupMark?): String {
    if (mark == null) return ""
    val parts = mutableListOf<String>()
    if (mark.goals > 0) parts += if (mark.goals > 1) "⚽×${mark.goals}" else "⚽"
    if (mark.assists > 0) parts += if (mark.assists > 1) "👟×${mark.assists}" else "👟"
    return parts.joinToString(" ")
}

private fun markFor(player: LineupPlayer, marks: Map<String, LineupMark>): LineupMark? {
    if (marks.isEmpty()) return null
    val keys = listOfNotNull(player.displayName, player.name, player.nameAr)
        .map { normalizeArabic(it) }
        .filter { it.isNotEmpty() }
        .distinct()
    keys.forEach { key ->
        val hit = marks[key]
        if (hit != null && (hit.goals > 0 || hit.assists > 0)) return hit
    }
    keys.forEach { key ->
        if (key.length >= 4) {
            val hit = marks.entries.firstOrNull { (name, mark) ->
                (mark.goals > 0 || mark.assists > 0) && name.length >= 4 &&
                    (name == key || name.contains(key) || key.contains(name))
            }
            if (hit != null) return hit.value
        }
    }
    return null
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

private data class PitchPlan(
    val label: String?,
    val rows: List<List<LineupPlayer>>,
)

/**
 * صفوف الخطة من أول حارس المرمى لآخر خط هجوم + اسم الخطة المعروض.
 * الترتيب بيعتمد على الخطة (4-3-3 …) ومركز كل لاعب ودوره/خطه من المصدر،
 * ولو الخطة ناقصة بتتستنتج من عدد المدافعين والوسط والمهاجمين (GK=1, DEF, MID, FWD).
 */
private fun buildPitchPlan(players: List<LineupPlayer>, formation: String?): PitchPlan {
    val starters = players.take(11)
    if (starters.isEmpty()) return PitchPlan(null, emptyList())
    val keeperIndex = starters.indexOfFirst { zoneOf(it) == 0 }
    val keeper = starters.getOrNull(keeperIndex) ?: starters.first()
    val keeperPos = if (keeperIndex >= 0) keeperIndex else 0
    val outfield = starters.filterIndexed { index, _ -> index != keeperPos }
    if (outfield.isEmpty()) return PitchPlan("1", listOf(listOf(keeper)))

    val zones = outfield.map { zoneOf(it) }
    val defs = outfield.filterIndexed { index, _ -> zones[index] == 1 }.sortedBy { sideOf(it) }
    val fwds = outfield.filterIndexed { index, _ -> zones[index] == 3 }.sortedBy { sideOf(it) }
    val mids = outfield.filterIndexed { index, _ -> zones[index] != 1 && zones[index] != 3 }
        .sortedWith(compareBy({ midDepthRank(it) }, { sideOf(it) }))
    val allUnknown = defs.isEmpty() && fwds.isEmpty()

    val supplied = parseFormation(formation)?.takeIf { it.sum() == outfield.size }
    val counts = supplied ?: when {
        allUnknown -> defaultCounts(outfield.size)
        else -> {
            val inferred = listOfNotNull(
                defs.size.takeIf { it > 0 },
                mids.size.takeIf { it > 0 },
                fwds.size.takeIf { it > 0 },
            )
            if (inferred.isNotEmpty() && inferred.sum() == outfield.size) inferred
            else defaultCounts(outfield.size)
        }
    }
    val planLabel = counts.joinToString("-")

    if (counts.size <= 1) {
        val row = (defs + mids + fwds).sortedBy { sideOf(it) }
        return PitchPlan(planLabel, listOf(listOf(keeper), row))
    }

    val rows = MutableList(counts.size) { mutableListOf<LineupPlayer>() }
    val defsLeft = defs.toMutableList()
    val defNeed = counts.first()
    while (rows[0].size < defNeed && defsLeft.isNotEmpty()) rows[0] += defsLeft.removeAt(0)

    val last = counts.size - 1
    val fwdsLeft = fwds.toMutableList()
    val fwdNeed = counts.last()
    while (rows[last].size < fwdNeed && fwdsLeft.isNotEmpty()) rows[last] += fwdsLeft.removeAt(0)

    val middle = (mids + defsLeft + fwdsLeft)
        .sortedWith(compareBy({ midDepthRank(it) }, { sideOf(it) }))
    var cursor = 0
    for (rowIndex in 1 until last) {
        val need = counts[rowIndex]
        while (rows[rowIndex].size < need && cursor < middle.size) {
            rows[rowIndex] += middle[cursor]
            cursor++
        }
    }
    while (cursor < middle.size) {
        val player = middle[cursor]
        cursor++
        val target = when (zoneOf(player)) {
            1 -> 0
            3 -> last
            else -> 1.coerceAtMost(last - 1)
        }
        rows[target].add(player)
    }

    val orderedRows = rows
        .map { row -> row.sortedBy { sideOf(it) } }
        .filter { it.isNotEmpty() }
    return PitchPlan(planLabel, listOf(listOf(keeper)) + orderedRows)
}

private fun parseFormation(formation: String?): List<Int>? {
    val raw = formation?.trim().orEmpty()
    if (raw.isEmpty()) return null
    val counts = raw.split('-', '–', '—', ' ', '/')
        .mapNotNull { it.trim().toIntOrNull() }
        .filter { it > 0 && it <= 10 }
    return counts.takeIf { it.isNotEmpty() && it.size <= 4 }
}

private fun zoneOf(player: LineupPlayer): Int {
    val byPosition = positionGroup(player.position)
    if (byPosition in 0..3) return byPosition
    val role = player.role.orEmpty().lowercase(Locale.ROOT)
    if (role.isNotEmpty()) {
        return when {
            role.contains("goalkeep") || role.contains("keeper") || role.contains("حارس") -> 0
            role.contains("back") || role.contains("defend") || role.contains("دفاع") -> 1
            role.contains("midfield") || role.contains("middle") || role.contains("وسط") -> 2
            role.contains("forward") || role.contains("striker") || role.contains("winger") ||
                role.contains("attack") || role.contains("هجوم") || role.contains("مهاجم") -> 3
            else -> -1
        }
    }
    val line = player.line ?: return -1
    return when {
        line <= 1 -> 0
        line == 2 -> 1
        line == 3 || line == 4 -> 2
        else -> 3
    }
}

private fun midDepthRank(player: LineupPlayer): Int {
    val role = player.role.orEmpty().lowercase(Locale.ROOT)
    val fromRole = when {
        role.contains("defensive") || role.contains("holding") || role.contains("anchor") -> 0
        role.contains("attacking") || role.contains("offensive") -> 3
        role.contains("central") || role.contains("midfield") -> 1
        role.isEmpty() -> null
        else -> 2
    }
    val fromDepth = player.fieldY?.let { (it / 20f).toInt().coerceIn(0, 5) }
    val fromLine = player.line?.let { (it - 2).coerceIn(0, 4) }
    return fromDepth ?: fromRole ?: fromLine ?: 2
}

private fun sideOf(player: LineupPlayer): Float {
    player.fieldX?.let { value ->
        if (value in 0f..100f) return value
    }
    val role = player.role.orEmpty().lowercase(Locale.ROOT)
    return when {
        role.contains("left") || role.contains("أيسر") || role.contains("يسار") -> 20f
        role.contains("right") || role.contains("أيمن") || role.contains("يمين") -> 80f
        else -> 50f
    }
}

private fun defaultCounts(outfield: Int): List<Int> = when {
    outfield <= 0 -> emptyList()
    outfield == 1 -> listOf(1)
    outfield == 2 -> listOf(1, 1)
    outfield == 3 -> listOf(1, 1, 1)
    outfield == 4 -> listOf(3, 1)
    outfield == 5 -> listOf(3, 1, 1)
    outfield == 6 -> listOf(3, 2, 1)
    outfield == 7 -> listOf(4, 2, 1)
    outfield == 8 -> listOf(4, 3, 1)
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
