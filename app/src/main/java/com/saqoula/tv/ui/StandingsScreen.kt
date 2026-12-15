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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.data.ClubDirectory
import com.saqoula.tv.data.CompetitionTable
import com.saqoula.tv.data.StandingRow
import com.saqoula.tv.image.RemoteImage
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
 * شاشة «الترتيب» (0.20.0): تبويب لكل بطولة وجدول كامل من docs/data/standings.json.
 *
 * كل صف: المركز، شعار الفريق، الاسم العربي، لعب/ف/ت/خ، له/عليه، الفارق، النقاط.
 * أول 4 مراكز عليهم خط ذهبي رفيع على الحافة (مراكز الأبطال)، والصف اللي عليه
 * فوكس بيتلوّن ويتحاط بإطار ذهبي. الريموت بيمشي على الصفوف وLazyColumn بيعمل
 * scroll لوحده، وضغطة على أي فريق بتفتح صفحته (TeamScreen).
 *
 * لو الملف مش موجود أو مفيش نت، الشاشة بتقول كده وتدّي «تحديث» — مفيش كراش.
 */

private val PositionWidth = 40.dp
private val PlayedWidth = 48.dp
private val ResultWidth = 40.dp
private val GoalsWidth = 56.dp
private val DiffWidth = 56.dp
private val PointsWidth = 60.dp
private val LogoSize = 32.dp
private val ChampionsMark = 3.dp
private const val CHAMPIONS_PLACES = 4

@Composable
fun StandingsScreen(
    onOpenTeam: (String, String?) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    var tables by remember { mutableStateOf<List<CompetitionTable>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableStateOf(0) }
    var selected by rememberSaveable { mutableStateOf(0) }

    LaunchedEffect(attempt) {
        loading = true
        val loaded = RemoteData.standings().orEmpty()
        if (loaded.isNotEmpty()) tables = loaded
        if (selected > tables.lastIndex) selected = 0
        loading = false
    }

    val table = tables.getOrNull(selected)

    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                StandingsBackChip(onBack)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "الترتيب",
                        color = Gold,
                        fontSize = SaqoulaType.title,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (table == null) {
                            "جداول الترتيب من طبقة البيانات"
                        } else {
                            "${table.title} • ${table.rows.size} فريق • موسم ${table.season ?: "—"}"
                        },
                        color = Muted,
                        fontSize = SaqoulaType.caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "اضغط على أي فريق تفتح صفحته",
                    color = Muted,
                    fontSize = SaqoulaType.caption,
                )
            }

            if (tables.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
                    tables.forEachIndexed { index, item ->
                        CompetitionChip(
                            title = item.title,
                            count = item.rows.size,
                            selected = index == selected,
                            onSelect = { selected = index },
                        )
                    }
                    RefreshChip(onRefresh = { attempt++ })
                }
            }

            when {
                loading && tables.isEmpty() -> Text(
                    text = "بيحمّل الجداول…",
                    color = SoftWhite,
                    fontSize = SaqoulaType.body,
                )

                table == null -> Column(verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12)) {
                    Text(
                        text = "مفيش جدول ترتيب متاح دلوقتي — يمكن مفيش نت أو الملف لسه منتشرش",
                        color = SoftWhite,
                        fontSize = SaqoulaType.body,
                    )
                    RefreshChip(onRefresh = { attempt++ })
                }

                else -> {
                    TableHeaderRow()
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4)) {
                        itemsIndexed(items = table.rows) { index, row ->
                            StandingLine(
                                row = row,
                                index = index,
                                champions = (row.position ?: Int.MAX_VALUE) <= CHAMPIONS_PLACES,
                                onOpen = { onOpenTeam(row.team, row.teamAr) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StandingLine(
    row: StandingRow,
    index: Int,
    champions: Boolean,
    onOpen: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .entranceStagger(index)
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen() }
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // خط ذهبي رفيع على الحافة = مركز أبطال (أول 4 مراكز).
        Box(
            modifier = Modifier
                .width(ChampionsMark)
                .height(28.dp)
                .background(
                    color = if (champions) Gold else Color.Transparent,
                    shape = RoundedCornerShape(SaqoulaRadius.Pill),
                ),
        )
        Spacer(Modifier.width(SaqoulaSpace.S8))
        NumberCell(
            text = row.position?.toString(),
            width = PositionWidth,
            bold = true,
            color = if (champions) Gold else SoftWhite,
        )
        RemoteImage(
            url = row.logoUrl ?: ClubDirectory.logoFor(row.teamAr, row.team),
            size = LogoSize,
            letter = row.displayName,
        )
        Spacer(Modifier.width(SaqoulaSpace.S8))
        Text(
            text = row.displayName,
            color = SoftWhite,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        NumberCell(text = row.played?.toString(), width = PlayedWidth)
        NumberCell(text = row.wins?.toString(), width = ResultWidth)
        NumberCell(text = row.draws?.toString(), width = ResultWidth)
        NumberCell(text = row.losses?.toString(), width = ResultWidth)
        NumberCell(text = row.goalsFor?.toString(), width = GoalsWidth)
        NumberCell(text = row.goalsAgainst?.toString(), width = GoalsWidth)
        NumberCell(
            text = diffText(row.goalDiff),
            width = DiffWidth,
            color = if ((row.goalDiff ?: 0) > 0) Gold else SoftWhite,
        )
        NumberCell(text = row.points?.toString(), width = PointsWidth, bold = true, color = Gold)
    }
}

@Composable
private fun TableHeaderRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(ChampionsMark + SaqoulaSpace.S8))
        HeaderCell(text = "#", width = PositionWidth)
        Spacer(Modifier.width(LogoSize))
        Spacer(Modifier.width(SaqoulaSpace.S8))
        Text(
            text = "الفريق",
            color = Muted,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        HeaderCell(text = "لعب", width = PlayedWidth)
        HeaderCell(text = "ف", width = ResultWidth)
        HeaderCell(text = "ت", width = ResultWidth)
        HeaderCell(text = "خ", width = ResultWidth)
        HeaderCell(text = "له", width = GoalsWidth)
        HeaderCell(text = "عليه", width = GoalsWidth)
        HeaderCell(text = "الفارق", width = DiffWidth)
        HeaderCell(text = "نقاط", width = PointsWidth)
    }
}

@Composable
private fun NumberCell(
    text: String?,
    width: Dp,
    bold: Boolean = false,
    color: Color = SoftWhite,
) {
    Text(
        text = text ?: "—",
        color = color,
        fontSize = SaqoulaType.caption,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = Modifier.width(width),
    )
}

@Composable
private fun HeaderCell(text: String, width: Dp) {
    NumberCell(text = text, width = width, bold = true, color = Muted)
}

@Composable
private fun CompetitionChip(
    title: String,
    count: Int,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Pill)
    Row(
        modifier = Modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.Pill)
            .pressBounce()
            .background(if (selected) Gold.copy(alpha = 0.20f) else CardNavy, shape)
            .border(1.dp, if (selected || focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onSelect() }
            .padding(horizontal = SaqoulaSpace.S16, vertical = SaqoulaSpace.S8),
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = if (selected) Gold else SoftWhite,
            fontSize = SaqoulaType.caption,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
        )
        Text(text = "$count", color = Muted, fontSize = SaqoulaType.caption)
    }
}

@Composable
private fun RefreshChip(onRefresh: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Pill)
    Box(
        modifier = Modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.Pill)
            .pressBounce()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onRefresh() }
            .padding(horizontal = SaqoulaSpace.S16, vertical = SaqoulaSpace.S8),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "تحديث",
            color = SoftWhite,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun StandingsBackChip(onBack: () -> Unit) {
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

/** الفارق بإشارة: +5 / 0 / -3. */
private fun diffText(value: Int?): String? = when {
    value == null -> null
    value > 0 -> "+$value"
    else -> "$value"
}
