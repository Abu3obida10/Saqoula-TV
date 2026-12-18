package com.saqoula.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState

/**
 * شاشة «الترتيب» — 0.80.0 (سكرين شوت صاحب المشروع، الدوري المصري).
 *
 * اللي اتغيّر:
 *  1) الهيدر + شريط التبويبات + صف عناوين الأعمدة بقوا **باند واحد فوق خالص**
 *     بخلفية صلبة (DeepNavy) و zIndex(1f) — مفيش صف بيعدي من تحتهم.
 *  2) القايمة (LazyColumn) واخدة الشاشة كلها بـ clipToBounds و contentPadding
 *     أعلى = ارتفاع الهيدر + التبويبات + صف العناوين بالظبط (TopInset)، فأول صف
 *     بيظهر كامل مش مقطوع تحت التبويبات.
 *  3) صفوف ثابتة 44dp، أسماء الفرق 16sp (وبتصغر لوحدها لو الاسم طويل بدل القص)،
 *     والأرقام وعناوين الأعمدة 14sp/13sp.
 *  4) مفيش فراغ فوق ولا تحت: الباند لازق في أعلى الشاشة، والقايمة لازقا في آخرها،
 *     والهامش الأفقي 8dp بس.
 *  5) شريط البطولات سطر واحد 30dp (TabStrip = LazyRow) بيتزحلق بالريموت، والبطولة
 *     المختارة بتفضل ظاهرة (التمرير بيبدأ عندها).
 *
 * «باقي البطولات» بيفتح قايمة البطولات الباقية بنفس القاعدة، والبطولة اللي
 * تختارها بتفتح جدولها وزرار «كل البطولات» بيرجّعك للقايمة.
 * أول 4 مراكز عليهم خط ذهبي رفيع على الحافة، والصف اللي عليه فوكس إطاره ذهبي 2dp.
 */

private val ChampionsMark = 3.dp
private val PositionWidth = 38.dp
private val PlayedWidth = 40.dp
private val ResultWidth = 34.dp
private val GoalsWidth = 44.dp
private val DiffWidth = SaqoulaSpace.S48
private val PointsWidth = 48.dp
private val LogoSize = SaqoulaSpace.S16

private val TitleSize = 14.sp
private val SubtitleSize = 10.sp
private val TeamNameSize = 16.sp
private val NumberSize = 14.sp
private val HeaderSize = 13.sp
private val SeasonNoteSize = 10.sp

// 0.59.1: نفس نمط «كل المباريات» — باند هيدر 62dp سطر واحد وزرار رجوع 28dp.
private val HeaderHeight = 40.dp
private val CompactBackHeight = 28.dp

private val StandingRowHeight = 44.dp
private val ColumnHeaderHeight = 22.dp
private val RowSpacing = 2.dp
private val BandGap = SaqoulaSpace.S4
private val TabsGap = 2.dp

/** شريط التبويبات TabStrip بارتفاع 30dp + حشو رأسي 2dp فوق وتحت. */
private val TabsBandHeight = TabStripHeight + 4.dp

/** كل اللي بيتغطّى من فوق: الهيدر + التبويبات + رأس الأعمدة + مسافاتهم. */
private val TopInset =
    HeaderHeight + BandGap + TabsBandHeight + TabsGap + ColumnHeaderHeight + BandGap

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
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    val headerHidden = rememberHeaderHidden(listState)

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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SaqoulaSpace.S8),
        ) {

            // ------------- القايمة: هي اللي بتسكرول، والداتا بتبدأ تحت الباند -------------
            when {
                loading && tables.isEmpty() -> StateNote(text = "بيحمّل الجداول…")

                tables.isEmpty() -> ErrorPanelState(
                    title = "جداول الترتيب مش واصلة",
                    message = FriendlyError.noConnection(),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = TopInset),
                    onRetry = { attempt += 1 },
                )

                showingRestList -> RestTablesList(
                    rest = rest,
                    listState = listState,
                    modifier = Modifier.fillMaxSize(),
                    onPick = { index -> restIndex = index },
                )

                table == null -> ErrorPanelState(
                    title = "البطولة مش موجودة",
                    message = FriendlyError.notFound(),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = TopInset),
                    onRetry = { attempt += 1 },
                )

                else -> StandingsTable(
                    table = table,
                    listState = listState,
                    modifier = Modifier.fillMaxSize(),
                    onOpenTeam = onOpenTeam,
                )
            }

            // ------------- الباند العلوي فوق خالص: خلفية صلبة و zIndex(1f) -------------
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(1f)
                    .collapseOnScroll(headerHidden)
                    .background(DeepNavy),
            ) {
                StandingsHeader(
                    table = table,
                    restCount = if (showingRestList) rest.size else null,
                    showAllTables = onRestTab && !showingRestList,
                    onAllTables = { restIndex = -1 },
                    onBack = onBack,
                )
                Spacer(Modifier.height(BandGap))
                if (named.isNotEmpty() || rest.isNotEmpty()) {
                    TabStrip(
                        tabs = named.map { TabItem(label = it.title) } +
                            listOfNotNull(if (rest.isEmpty()) null else TabItem(label = REST_LABEL)),
                        selectedIndex = selected,
                        onSelect = { index ->
                            selected = index
                            if (index != restTab) restIndex = -1
                        },
                        modifier = Modifier.padding(horizontal = SaqoulaSpace.S4),
                        startIndex = selected,
                        trailing = { TabAction(label = "تحديث", onAction = { attempt += 1 }) },
                    )
                } else {
                    Spacer(Modifier.height(TabsBandHeight))
                }
                Spacer(Modifier.height(TabsGap))
                if (table != null || showingRestList) {
                    TableHeaderRow(table = if (showingRestList) null else table)
                } else {
                    Spacer(Modifier.height(ColumnHeaderHeight))
                }
                Spacer(Modifier.height(BandGap))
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

/** نص حالة (تحميل) — تحت الباند بالظبط. */
@Composable
private fun StateNote(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(top = TopInset + SaqoulaSpace.S4, start = SaqoulaSpace.S4, end = SaqoulaSpace.S4),
        contentAlignment = Alignment.TopStart,
    ) {
        Text(
            text = text,
            color = SoftWhite,
            fontSize = NumberSize,
            maxLines = 2,
        )
    }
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
            .height(HeaderHeight)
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
            val subtitleRaw = when {
                table != null && table.season != null -> "${table.title} • موسم ${ltr(table.season.toString())}"
                table != null -> table.title
                restCount != null -> "$REST_LABEL • ${ltr(restCount.toString())} بطولة"
                else -> "جداول الترتيب من طبقة البيانات"
            }
            val subtitleFit = fitLabel(subtitleRaw, SubtitleSize)
            Text(
                text = subtitleFit.first,
                color = Muted,
                fontSize = subtitleFit.second,
                maxLines = 1,
                overflow = TextOverflow.Clip,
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
    listState: LazyListState,
    modifier: Modifier,
    onOpenTeam: (String, String?) -> Unit,
) {
    val rows = table.rows
    LazyColumn(
        state = listState,
        modifier = modifier.clipToBounds(),
        contentPadding = PaddingValues(top = TopInset),
        verticalArrangement = Arrangement.spacedBy(RowSpacing),
    ) {
        itemsIndexed(items = rows) { index, row ->
            StandingLine(
                row = row,
                index = index,
                champions = (row.position ?: Int.MAX_VALUE) <= CHAMPIONS_PLACES,
                onOpen = { onOpenTeam(row.team, row.teamAr) },
            )
        }
    }
}

@Composable
private fun RestTablesList(
    rest: List<CompetitionTable>,
    listState: LazyListState,
    modifier: Modifier,
    onPick: (Int) -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier = modifier.clipToBounds(),
        contentPadding = PaddingValues(top = TopInset),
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
    val label = remember(table.title) { fitLabel(table.title, TeamNameSize) }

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
            text = label.first,
            color = SoftWhite,
            fontSize = label.second,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Clip,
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
            text = "${ltr(table.rows.size.toString())} فريق",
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
    onOpen: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)
    val label = remember(row.displayName) { fitLabel(row.displayName, TeamNameSize) }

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
            text = label.first,
            color = SoftWhite,
            fontSize = label.second,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Clip,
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

/**
 * صف عناوين الأعمدة (# · الفريق · لعب · ف · ت · خ · له · عليه · الفارق · نقاط).
 * في قايمة «باقي البطولات» مفيش أعمدة، فبيتعرض سطر فاضي بنفس الارتفاع.
 */
@Composable
private fun TableHeaderRow(table: CompetitionTable?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ColumnHeaderHeight)
            .padding(horizontal = SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (table == null) {
            Text(
                text = "البطولة",
                color = Muted,
                fontSize = HeaderSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "الفرق",
                color = Muted,
                fontSize = HeaderSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        } else {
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
}

@Composable
private fun NumberCell(
    text: String?,
    width: Dp,
    bold: Boolean = false,
    color: Color = SoftWhite,
) {
    Text(
        text = text?.let { ltr(it) }.orEmpty(),
        color = color,
        fontSize = NumberSize,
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
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = Modifier.width(width),
    )
}

/**
 * اسم بسطر واحد من غير قص: بيفضل بالمقاس الأساسي، ولو طويل بيصغر لوحده
 * (16sp ← 14sp ← 13sp) بدل ما يتقصّ بثلاث نقط.
 */
private fun fitLabel(raw: String, base: TextUnit): Pair<String, TextUnit> {
    val text = raw.trim()
    val size = when {
        text.length > 26 -> 13.sp
        text.length > 20 -> 14.sp
        else -> base
    }
    return text to size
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
    value > 0 -> ltr("+$value")
    value < 0 -> ltr("$value")
    else -> ltr("0")
}
