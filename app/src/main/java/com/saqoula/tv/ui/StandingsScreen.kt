package com.saqoula.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.ClubDirectory
import com.saqoula.tv.data.CompetitionTable
import com.saqoula.tv.data.StandingRow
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
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * شاشة «الترتيب» — 0.41.0: مطابقة حرفية للرندر المعتمد design/standings-v1.png.
 *
 *  - فوق اليمين «الترتيب» 14sp ذهبي، وجنبه في نفس السطر وصف 10sp خافت
 *    «<البطولة> • موسم <n>»، وعلى الشمال «كل البطولات» وزرار رجوع 28dp.
 *  - شريط تبويبات [TabStrip] (30dp / 12sp، حبة بحدود رفيعة، النشط إطاره ذهبي 2dp
 *    وخلفيته أفتح) بترتيب ثابت: المصري · الإسباني · الإنجليزي · السعودي ·
 *    أبطال أوروبا · الإيطالي · الألماني · الفرنسي · «باقي البطولات».
 *  - «باقي البطولات» بيفتح قايمة الـ15 بطولة الباقية بصفوف 32dp، والبطولة اللي
 *    تختارها بتفتح جدولها وزرار «كل البطولات» بيرجّعك للقايمة.
 *  - الجدول: صف رأس 24dp بعناوين 11sp خافتة ثم صفوف 32dp (بتمدد لحد 44dp لو
 *    المساحة تسمح) — المركز وشعار 16dp واسم الفريق 12sp أبيض والأرقام 11sp
 *    والنقاط ذهبية. أول 4 مراكز عليهم خط ذهبي رفيع على الحافة اليمنى.
 *  - الصف اللي عليه فوكس: إطار ذهبي 2dp وخلفية أفتح شوية.
 *  - الهيدر والتبويبات ثابتين، والجدول هو اللي بيسكرول، وبياخد كل المساحة
 *    المتبقية (weight) فمفيش فراغ تحته.
 *  - البطولة اللي موسمها خلص (is_current_season=false) بيتكتب «آخر نسخة» 10sp
 *    جنب اسمها.
 */

private val ChampionsMark = 3.dp
private val PositionWidth = 34.dp
private val PlayedWidth = 36.dp
private val ResultWidth = 30.dp
private val GoalsWidth = 40.dp
private val DiffWidth = SaqoulaSpace.S48
private val PointsWidth = 44.dp
private val LogoSize = SaqoulaSpace.S16

private val TitleSize = 14.sp
private val SubtitleSize = 10.sp
private val TeamNameSize = 12.sp
private val NumberSize = 11.sp
private val HeaderSize = 11.sp
private val SeasonNoteSize = 10.sp

// 0.59.1: نفس نمط «كل المباريات» — باند هيدر 62dp سطر واحد وزرار رجوع 28dp.
private val CompactHeaderHeight = 62.dp
private val CompactBackHeight = 28.dp

private val StandingRowHeight = SaqoulaSpace.S32
private val StandingHeaderHeight = SaqoulaSpace.S24
private val RowSpacing = 2.dp

/** أقصى ارتفاع للصف لو الجدول متملّي (مش بيكسر الصفوف الكبيرة على 36 فريق). */
private val MaxStandingRowHeight = 44.dp

private const val CHAMPIONS_PLACES = 4

private const val REST_LABEL = "باقي البطولات"
private const val LAST_EDITION = "آخر نسخة"

/** ترتيب التبويبات الثابت المطلوب: المصري، الإسباني، الإنجليزي، السعودي، الأبطال، الإيطالي، الألماني، الفرنسي. */
private val NAMED_ORDER = listOf(552, 11, 7, 649, 572, 17, 25, 35)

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
    var restIndex by rememberSaveable { mutableStateOf(-1) }

    LaunchedEffect(attempt) {
        loading = true
        val loaded = RemoteData.standings().orEmpty()
        if (loaded.isNotEmpty()) tables = loaded
        loading = false
    }

    val named = remember(tables) { namedTables(tables) }
    val rest = remember(tables, named) { restTables(tables, named) }
    val restTab = if (rest.isNotEmpty()) named.size else -1

    val maxIndex = if (restTab >= 0) named.size else named.size - 1
    LaunchedEffect(maxIndex) {
        if (selected > maxIndex) selected = 0
        if (selected < 0) selected = 0
    }

    val onRestTab = restTab >= 0 && selected == restTab
    val restTable = if (onRestTab) rest.getOrNull(restIndex) else null
    val showingRestList = onRestTab && restTable == null
    val table = if (onRestTab) restTable else named.getOrNull(selected)

    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S12),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
        ) {
            StandingsHeader(
                table = table,
                restCount = if (showingRestList) rest.size else null,
                showAllTables = onRestTab && !showingRestList,
                onAllTables = { restIndex = -1 },
                onBack = onBack,
            )

            if (named.isNotEmpty() || rest.isNotEmpty()) {
                TabStrip(
                    tabs = named.map { TabItem(label = it.title) } +
                        listOfNotNull(if (rest.isEmpty()) null else TabItem(label = REST_LABEL)),
                    selectedIndex = selected,
                    onSelect = { index ->
                        selected = index
                        if (index != restTab) restIndex = -1
                    },
                    trailing = { TabAction(label = "تحديث", onAction = { attempt += 1 }) },
                )
            }

            when {
                loading && tables.isEmpty() -> Text(
                    text = "بيحمّل الجداول…",
                    color = SoftWhite,
                    fontSize = NumberSize,
                    maxLines = 1,
                )

                tables.isEmpty() -> ErrorPanelState(
                    title = "جداول الترتيب مش واصلة",
                    message = FriendlyError.noConnection(),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    onRetry = { attempt += 1 },
                )

                showingRestList -> RestTablesList(
                    rest = rest,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    onPick = { index -> restIndex = index },
                )

                table == null -> ErrorPanelState(
                    title = "البطولة مش موجودة",
                    message = FriendlyError.notFound(),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    onRetry = { attempt += 1 },
                )

                else -> StandingsTable(
                    table = table,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    onOpenTeam = onOpenTeam,
                )
            }
        }
    }
}

/** التبويبات الثمانية المسمّاة بترتيبها الثابت (اللي مش موجود في البيانات بيتخطّى). */
private fun namedTables(tables: List<CompetitionTable>): List<CompetitionTable> =
    NAMED_ORDER.mapNotNull { id -> tables.firstOrNull { it.competitionId == id } }

/** البطولات الباقية اللي بتتجمع في تبويب «باقي البطولات». */
private fun restTables(
    tables: List<CompetitionTable>,
    named: List<CompetitionTable>,
): List<CompetitionTable> {
    val used = named.mapNotNull { it.competitionId }.toSet()
    return tables.filter { table -> table.competitionId == null || table.competitionId !in used }
}

@Composable
private fun StandingsHeader(
    table: CompetitionTable?,
    restCount: Int?,
    showAllTables: Boolean,
    onAllTables: () -> Unit,
    onBack: () -> Unit,
) {
    Row(
        // 0.59.1: هيدر 62dp سطر واحد — العنوان والوصف جنب بعض، وزرار الرجوع 28dp على الشمال.
        modifier = Modifier
            .fillMaxWidth()
            .height(CompactHeaderHeight)
            .background(DeepNavy, RoundedCornerShape(SaqoulaRadius.S))
            .padding(horizontal = SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            Text(
                text = "الترتيب",
                color = Gold,
                fontSize = TitleSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = when {
                    table != null -> "${table.title} • موسم ${table.season ?: "—"}"
                    restCount != null -> "$REST_LABEL • $restCount بطولة"
                    else -> "جداول الترتيب من طبقة البيانات"
                },
                color = Muted,
                fontSize = SubtitleSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (table != null && table.isCurrentSeason == false) {
                Text(
                    text = LAST_EDITION,
                    color = Muted.copy(alpha = 0.75f),
                    fontSize = SeasonNoteSize,
                    maxLines = 1,
                )
            }
        }
        if (showAllTables) SmallChip(label = "كل البطولات", onAction = onAllTables)
        StandingsBackChip(onBack)
    }
}

@Composable
private fun StandingsTable(
    table: CompetitionTable,
    modifier: Modifier,
    onOpenTeam: (String, String?) -> Unit,
) {
    BoxWithConstraints(modifier) {
        val rows = table.rows
        val available = maxHeight - StandingHeaderHeight - SaqoulaSpace.S4 - RowSpacing * rows.size
        val rowHeight = if (rows.isEmpty()) {
            StandingRowHeight
        } else {
            (available / rows.size.toFloat()).coerceIn(StandingRowHeight, MaxStandingRowHeight)
        }

        Column(modifier = Modifier.fillMaxSize()) {
            TableHeaderRow()
            Spacer(Modifier.height(SaqoulaSpace.S4))
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                verticalArrangement = Arrangement.spacedBy(RowSpacing),
            ) {
                itemsIndexed(items = rows) { index, row ->
                    StandingLine(
                        row = row,
                        index = index,
                        champions = (row.position ?: Int.MAX_VALUE) <= CHAMPIONS_PLACES,
                        rowHeight = rowHeight,
                        onOpen = { onOpenTeam(row.team, row.teamAr) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RestTablesList(
    rest: List<CompetitionTable>,
    modifier: Modifier,
    onPick: (Int) -> Unit,
) {
    LazyColumn(
        modifier = modifier.clipToBounds(),
        verticalArrangement = Arrangement.spacedBy(RowSpacing),
    ) {
        itemsIndexed(items = rest) { index, table ->
            RestTableLine(
                table = table,
                index = index,
                onOpen = { onPick(index) },
            )
        }
    }
}

@Composable
private fun RestTableLine(
    table: CompetitionTable,
    index: Int,
    onOpen: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(StandingRowHeight)
            .entranceStagger(index)
            .focusLift(focused, cornerRadius = SaqoulaRadius.Xs)
            .pressBounce()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen() }
            .padding(horizontal = SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Text(
            text = table.title,
            color = SoftWhite,
            fontSize = TeamNameSize,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (table.isCurrentSeason == false) {
            Text(
                text = LAST_EDITION,
                color = Muted.copy(alpha = 0.75f),
                fontSize = SeasonNoteSize,
                maxLines = 1,
            )
        }
        Text(
            text = "${table.rows.size} فريق",
            color = Muted,
            fontSize = NumberSize,
            maxLines = 1,
        )
    }
}

@Composable
private fun StandingLine(
    row: StandingRow,
    index: Int,
    champions: Boolean,
    rowHeight: Dp,
    onOpen: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeight)
            .entranceStagger(index)
            .focusLift(focused, cornerRadius = SaqoulaRadius.Xs)
            .pressBounce()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen() }
            .padding(horizontal = SaqoulaSpace.S8, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // خط ذهبي رفيع على الحافة = أول 4 مراكز.
        Box(
            modifier = Modifier
                .width(ChampionsMark)
                .height(20.dp)
                .background(
                    color = if (champions) Gold else Color.Transparent,
                    shape = RoundedCornerShape(SaqoulaRadius.Pill),
                ),
        )
        Spacer(Modifier.width(SaqoulaSpace.S4))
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
        Spacer(Modifier.width(SaqoulaSpace.S4))
        Text(
            text = row.displayName,
            color = SoftWhite,
            fontSize = TeamNameSize,
            lineHeight = 14.sp,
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
            .height(StandingHeaderHeight)
            .padding(horizontal = SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(ChampionsMark + SaqoulaSpace.S4))
        HeaderCell(text = "#", width = PositionWidth)
        Spacer(Modifier.width(LogoSize))
        Spacer(Modifier.width(SaqoulaSpace.S4))
        Text(
            text = "الفريق",
            color = Muted,
            fontSize = HeaderSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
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
        fontSize = NumberSize,
        lineHeight = 13.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = Modifier.width(width),
    )
}

@Composable
private fun HeaderCell(text: String, width: Dp) {
    Text(
        text = text,
        color = Muted,
        fontSize = HeaderSize,
        lineHeight = 13.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = Modifier.width(width),
    )
}

@Composable
private fun SmallChip(label: String, onAction: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Pill)
    Box(
        modifier = Modifier
            .height(CompactBackHeight)
            .focusLift(focused, cornerRadius = SaqoulaRadius.Pill)
            .pressBounce()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onAction() }
            .padding(horizontal = SaqoulaSpace.S8),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (focused) Gold else SoftWhite,
            fontSize = SeasonNoteSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun StandingsBackChip(onBack: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Pill)
    Box(
        modifier = Modifier
            .height(CompactBackHeight)
            .focusLift(focused, cornerRadius = SaqoulaRadius.Pill)
            .pressBounce()
            .background(if (focused) Gold.copy(alpha = 0.25f) else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onBack() }
            .padding(horizontal = SaqoulaSpace.S8),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "رجوع",
            color = SoftWhite,
            fontSize = SeasonNoteSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/**
 * الفارق بإشارة في وحدة معزولة LTR (U+2066 … U+2069) — في واجهة عربية الـbidi
 * بيقلب مكان الـ«+»، والعزل ده بيخلي الرقم يتعرض بترتيب LTR الصحيح.
 */
private fun diffText(value: Int?): String? = when {
    value == null -> null
    value > 0 -> "\u2066+$value\u2069"
    value < 0 -> "\u2066$value\u2069"
    else -> "0"
}
