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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Text
import com.saqoula.tv.data.PlayerStatRow
import com.saqoula.tv.data.PlayerStatsTable
import com.saqoula.tv.data.ScorerCompetition
import com.saqoula.tv.data.ScorerStats
import com.saqoula.tv.image.RemoteImage
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.DeepNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SoftWhite
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import androidx.compose.foundation.lazy.rememberLazyListState

/**
 * شاشة «الهدافين» — 0.79.0.
 *
 * اللي اتغيّر عن 0.78.0 (شكوى صاحب المشروع من السكرين شوت):
 *  1) التبويبات بقت **كل بطولات الفهرس** (scorers_index.json) — 22 بطولة — مش 3
 *     ملفات أندية (scorers_ahly / madrid / united). الترتيب: بطولات فرقه المفضلة
 *     الأول (المصري · الإسباني · الإنجليزي) وبعدها الباقي أبجديًا، في شريط
 *     أفقي سطر واحد 30dp (TabStrip) بيتزحلق بالريموت.
 *  2) الهيدر والتبويبات فوق خالص بـ zIndex(1f) وخلفية صلبة (DeepNavy)، والقايمة
 *     تحتها بـ clipToBounds و contentPadding top = ارتفاع الهيدر + التبويبات +
 *     رأس الأعمدة — مفيش صف بيعدي تحتهم ولا فراغ فوق.
 *  3) الأسماء عربي من `player_ar` في الملف، وإلا من `assets/player_names_ar.json`
 *     بمطابقة مطبّعة + تشابه ≥ 0.85. اللي مش موجود يفضل إنجليزي 10sp بـLTR
 *     مثبّت بعلامات العزل (LRI…PDI).
 *  4) الصف 46dp، الاسم 16sp، والأعمدة (# / اللاعب / أهداف / جزاء) 14sp، والترتيب
 *     بيتحسب من مكان الصف في القايمة (1، 2، 3…).
 *  5) مفيش فراغ: القايمة واخدة باقي الشاشة بالظبط.
 *
 * البيانات: الشبكة ← الكاش ← assets، وكل جدول بيتحمّل لوحده على NetGate (3 طلبات
 * في نفس الوقت)، والتبويب المختار بيتحمّل الأول. النسخة اللي في الكاش بتظهر على
 * طول فالشاشة عمرها ما بتفضل فاضية.
 */

// مقاسات الشاشة (أرقام صاحب المشروع بالحرف).
private val HeaderHeight = 44.dp
private val ColumnHeaderHeight = 22.dp
private val BandGap = SaqoulaSpace.S4
private val TabsGap = 2.dp

/** شريط التبويبات TabStrip بارتفاع 30dp + حشو رأسي 2dp فوق وتحت. */
private val TabsBandHeight = TabStripHeight + 4.dp

/** كل اللي بيتغطّى من فوق: الهيدر + التبويبات + رأس الأعمدة + مسافاتهم. */
private val TopInset = HeaderHeight + BandGap + TabsBandHeight + TabsGap + ColumnHeaderHeight + BandGap

private val ScorerRowHeight = 46.dp
private val RankWidth = 30.dp
private val GoalsWidth = 56.dp
private val PenaltyWidth = 56.dp
private val PlayerPhotoSize = 26.dp
private val NameSize = 16.sp
private val ColumnSize = 14.sp

@Composable
fun TopScorersScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    PlayerNames.ensureLoaded(context)

    var competitions by remember { mutableStateOf(emptyList<ScorerCompetition>()) }
    var tables by remember { mutableStateOf<Map<Int, PlayerStatsTable>>(emptyMap()) }
    var selected by rememberSaveable { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableStateOf(0) }
    var openedPlayer by remember { mutableStateOf<PlayerStatRow?>(null) }
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    val headerHidden = rememberHeaderHidden(listState)

    BackHandler {
        if (openedPlayer != null) openedPlayer = null else onBack()
    }

    LaunchedEffect(attempt) {
        loading = true
        val index = runCatching { ScorerStats.competitions(context) }.getOrNull().orEmpty()
        if (index.isNotEmpty()) competitions = index
        if (selected > index.lastIndex) selected = 0

        // التبويب المختار الأول — عشان الشاشة تبقى مليانة من أول ثانية.
        val current = index.getOrNull(selected)
        if (current != null) {
            runCatching { ScorerStats.load(context, current) }.getOrNull()?.let { table ->
                if (table.rows.isNotEmpty()) tables = tables + (current.id to table)
            }
        }
        loading = false

        // وبعدها كل الباقي في الخلفية، على NetGate.
        if (index.size > 1) {
            coroutineScope {
                index.filter { it.id != current?.id }.map { competition ->
                    async {
                        runCatching { ScorerStats.load(context, competition) }.getOrNull()?.let { table ->
                            if (table.rows.isNotEmpty()) tables = tables + (competition.id to table)
                        }
                    }
                }.forEach { it.await() }
            }
        }
    }

    val competition = competitions.getOrNull(selected)
    val table = competition?.let { tables[it.id] }
    val rows = remember(table) { sortedRows(table) }

    // كل الشاشة من اليمين للشمال، مهما كانت لغة الجهاز.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        GradientBackdrop {
            Box(modifier = Modifier.fillMaxSize()) {

                // ------------- القايمة (بتعدّي تحت الهيدر بالـ padding) -------------
                when {
                    table != null && rows.isNotEmpty() -> LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds(),
                        contentPadding = PaddingValues(top = TopInset, bottom = SaqoulaSpace.S4),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        itemsIndexed(items = rows) { index, row ->
                            ScorerLine(
                                row = row,
                                index = index,
                                onOpen = { openedPlayer = row },
                            )
                        }
                    }

                    loading || competitions.isEmpty() -> StateNote(
                        text = "بيحمّل جدول الهدافين…",
                        modifier = Modifier.fillMaxSize(),
                    )

                    competition == null -> ErrorPanelState(
                        title = "جدول الهدافين مش واصل",
                        message = FriendlyError.noConnection(),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = TopInset, start = SaqoulaSpace.S8, end = SaqoulaSpace.S8),
                        onRetry = { attempt += 1 },
                    )

                    else -> StateNote(
                        text = "جدول ${competition.nameAr} لسه مش واصل — جرّب «تحديث» بعد ما النت يرجع.",
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // ------------- الهيدر فوق خالص: خلفية صلبة و zIndex(1f) -------------
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(1f)
                        .collapseOnScroll(headerHidden)
                        .background(DeepNavy),
                ) {
                    ScorersHeader(
                        competition = competition,
                        players = rows.size,
                        onBack = onBack,
                    )
                    Spacer(Modifier.height(BandGap))
                    if (competitions.isNotEmpty()) {
                        TabStrip(
                            tabs = competitions.map { item ->
                                TabItem(label = item.nameAr.ifBlank { "بطولة" })
                            },
                            selectedIndex = selected,
                            onSelect = { index -> selected = index },
                            modifier = Modifier.padding(horizontal = SaqoulaSpace.S8),
                            trailing = { TabAction(label = "تحديث", onAction = { attempt += 1 }) },
                        )
                    } else {
                        Spacer(Modifier.height(TabsBandHeight))
                    }
                    Spacer(Modifier.height(TabsGap))
                    ScorersHeaderRow()
                    Spacer(Modifier.height(BandGap))
                }

                val player = openedPlayer
                if (player != null) {
                    PlayerCard(player = player, onClose = { openedPlayer = null })
                }
            }
        }
    }
}

/** نص حالة (تحميل / فاضي) — تحت الهيدر بالظبط. */
@Composable
private fun StateNote(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.padding(top = TopInset, start = SaqoulaSpace.S8, end = SaqoulaSpace.S8),
        contentAlignment = Alignment.TopStart,
    ) {
        Text(
            text = text,
            color = SoftWhite,
            fontSize = ColumnSize,
            maxLines = 2,
        )
    }
}

/** هيدر 46dp: «الهدافين» + اسم البطولة وعدد اللاعبين + زرار رجوع 28dp. */
@Composable
private fun ScorersHeader(
    competition: ScorerCompetition?,
    players: Int,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(HeaderHeight)
            .padding(horizontal = SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Text(
            text = "الهدافين",
            color = Gold,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Text(
            text = if (competition == null) {
                "ترتيب هدافي كل البطولات"
            } else {
                "${competition.nameAr} • ${ltr(players.toString())} لاعب"
            },
            color = Muted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        ScorersBackChip(onBack)
    }
}

/** رأس الأعمدة: # · اللاعب · أهداف · جزاء — بنفس عرض عمود كل خانة. */
@Composable
private fun ScorersHeaderRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ColumnHeaderHeight)
            .padding(horizontal = SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        HeaderCell(text = "#", width = RankWidth)
        Spacer(Modifier.size(PlayerPhotoSize))
        Text(
            text = "اللاعب",
            color = Muted,
            fontSize = ColumnSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        HeaderCell(text = "أهداف", width = GoalsWidth)
        HeaderCell(text = "جزاء", width = PenaltyWidth)
    }
}

/** صف هداف واحد — 46dp. الصف الأول عليه إطار ذهبي دايم. */
@Composable
private fun ScorerLine(
    row: PlayerStatRow,
    index: Int,
    onOpen: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)
    val leader = index == 0
    val label = remember(row.name) { scorerLabel(row.name) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ScorerRowHeight)
            .entranceStagger(index)
            .focusLift(focused, cornerRadius = SaqoulaRadius.Xs)
            .pressBounce()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(
                width = if (leader || focused) 2.dp else 1.dp,
                color = if (leader || focused) Gold else Line,
                shape = shape,
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen() }
            .padding(horizontal = SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        Text(
            text = ltr("${index + 1}"),
            color = if (leader) Gold else SoftWhite,
            fontSize = ColumnSize,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.width(RankWidth),
        )
        RemoteImage(
            url = row.image,
            size = PlayerPhotoSize,
            letter = row.name.take(1),
        )
        Text(
            text = label.first,
            color = SoftWhite,
            fontSize = label.second,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Clip,
            modifier = Modifier.weight(1f),
        )
        ScoreCell(text = row.goals?.toString(), width = GoalsWidth, bold = true, color = Gold)
        ScoreCell(
            text = row.penaltyGoals?.toString(),
            width = PenaltyWidth,
            bold = false,
            color = Muted,
        )
    }
}

/**
 * الاسم اللي بيتعرض وحجمه: عربي 16sp (وبيصغر لوحده لو طويل)، أو إنجليزي 10sp
 * بـLTR مثبّت بعلامات العزل U+2066/U+2069 — عشان ما يتقلبش جوه واجهة عربية.
 */
internal fun scorerLabel(raw: String): Pair<String, TextUnit> {
    val arabic = PlayerNames.arabicFuzzy(raw)
    if (arabic != null) {
        val size = when {
            arabic.length > 26 -> 13.sp
            arabic.length > 20 -> 14.sp
            else -> NameSize
        }
        return arabic to size
    }
    return ltr(raw) to 10.sp
}

@Composable
private fun ScoreCell(
    text: String?,
    width: Dp,
    bold: Boolean = false,
    color: Color = SoftWhite,
) {
    Text(
        text = text?.let { ltr(it) }.orEmpty(),
        color = color,
        fontSize = ColumnSize,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = Modifier.width(width),
    )
}

@Composable
private fun HeaderCell(text: String, width: Dp) {
    ScoreCell(text = text, width = width, bold = true, color = Muted)
}

@Composable
private fun ScorersBackChip(onBack: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)
    Box(
        modifier = Modifier
            .height(28.dp)
            .focusLift(focused, cornerRadius = SaqoulaRadius.Xs)
            .pressBounce()
            .background(if (focused) Gold.copy(alpha = 0.22f) else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onBack() }
            .padding(horizontal = SaqoulaSpace.S12),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "رجوع",
            color = SoftWhite,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** بطاقة اللاعب: صورته أكبر مع أهدافه وجزاءاته. */
@Composable
private fun PlayerCard(player: PlayerStatRow, onClose: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB3000000))
            .padding(SaqoulaSpace.S48),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(420.dp)
                .background(CardNavy, RoundedCornerShape(SaqoulaRadius.Card))
                .border(2.dp, Gold, RoundedCornerShape(SaqoulaRadius.Card))
                .padding(SaqoulaSpace.S16),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            RemoteImage(url = player.image, size = 96.dp, letter = player.name.take(1))
            Text(
                text = scorerLabel(player.name).first,
                color = SoftWhite,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            if (!player.team.isNullOrBlank()) {
                Text(
                    text = player.team.orEmpty(),
                    color = Muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "${ltr((player.goals ?: 0).toString())} هدف • ${ltr((player.penaltyGoals ?: 0).toString())} من ضربات الجزاء",
                color = Gold,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            TabAction(label = "إغلاق", onAction = onClose)
        }
    }
}

/** ترتيب الصفوف: الأهداف من الأعلى، وبعدين رقم الترتيب في الملف. */
private fun sortedRows(table: PlayerStatsTable?): List<PlayerStatRow> {
    val rows = table?.rows ?: return emptyList()
    return rows.sortedWith(
        compareByDescending<PlayerStatRow> { it.goals ?: -1 }
            .thenBy { it.rank ?: Int.MAX_VALUE }
    )
}
