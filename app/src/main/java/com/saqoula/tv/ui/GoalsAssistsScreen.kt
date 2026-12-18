package com.saqoula.tv.ui

import androidx.compose.foundation.layout.PaddingValues

import androidx.compose.ui.zIndex

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import java.util.Locale
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged

/**
 * شاشة «الأهداف والاسيست» — نسخة 0.79.0.
 *
 * الشكل زي ما صاحب المشروع طلبه على التلفزيون بالحرف:
 * - هيدر 46dp بالظبط: «الأهداف والاسيست» + زر «رجوع» وزر «تحديث» بارتفاع 28dp.
 * - شريط تبويبات البطولات تحته مباشرة، ارتفاع 30dp، LazyRow أفقي، بره السكرول.
 * - منطقة الجدول في Box بـclipToBounds وخلفية معتمة، والجدول LazyColumn بـweight(1f).
 * - كل الصفوف RTL بالقوة، وكل عمود عرض ثابت والصف 40dp.
 * - رقم الترتيب بيتحسب من مكان الصف في القائمة (1، 2، 3…) مش من الملف.
 * - أي عمود كله فاضي في البطولة الحالية بيتشال خالص، وأي خلية ناقصة بتفضل فاضية.
 *
 * 0.79.0 — نفس مشكلة شاشة «الهدافين»: كانت بتدور على ملفات الهدافين على الجهاز
 * (assets / كاش) ومالقياش غير 3 ملفات أندية، فطلعت 3 تبويبات بس. بقت بتقرا
 * فهرس البطولات (`scorers_index.json`) فتطلع كل البطولات المتاحة، بنفس الترتيب:
 * بطولات الفرق المفضلة الأول (المصري · الإسباني · الإنجليزي) وبعدها الباقي أبجديًا.
 */

private const val HEADER_HEIGHT = 42
private const val TABS_HEIGHT = 30
private const val TAB_HEIGHT = 26
private const val ROW_HEIGHT = 40
private const val PHOTO_SIZE = 24

private val RankWidth = 28.dp
private val PlayerPhotoWidth = SaqoulaSpace.S24

/** عمود رقمي: عنوانه وعرضه والقيمة اللي بياخدها من الصف. */
private enum class StatColumn(val label: String, val width: Dp) {
    Goals("أهداف", 52.dp),
    Assists("اسيست", 52.dp),
    Penalty("جزاء", SaqoulaSpace.S48),
    Missed("ضيّع", SaqoulaSpace.S48),
    Rating("تقييم", 52.dp),
    Yellow("إنذار", SaqoulaSpace.S48),
    Red("طرد", SaqoulaSpace.S48);

    /** القيمة المعروضة، أو null لو الرقم مش موجود في الملف (الخلية تفضل فاضية). */
    fun cell(row: PlayerStatRow): String? = when (this) {
        Goals -> row.goals?.toString()
        Assists -> row.assists?.toString()
        Penalty -> row.penaltyGoals?.toString()
        Missed -> row.penaltyMissed?.toString()
        Rating -> row.rating?.let { String.format(Locale.US, "%.1f", it) }
        Yellow -> row.yellowCards?.toString()
        Red -> row.redCards?.toString()
    }
}

/** الأعمدة اللي فيها رقم واحد على الأقل — أي عمود فاضي بالكامل بيتشال من الجدول. */
private fun visibleColumns(rows: List<PlayerStatRow>): List<StatColumn> =
    StatColumn.values().filter { column -> rows.any { column.cell(it) != null } }

@Composable
fun GoalsAssistsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    PlayerNames.ensureLoaded(context)

    var competitions by remember { mutableStateOf(emptyList<ScorerCompetition>()) }
    var tables by remember { mutableStateOf<Map<Int, PlayerStatsTable>>(emptyMap()) }
    var selected by rememberSaveable { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableStateOf(0) }

    BackHandler { onBack() }

    LaunchedEffect(attempt) {
        loading = true
        val index = runCatching { ScorerStats.competitions(context) }.getOrNull().orEmpty()
        if (index.isNotEmpty()) competitions = index
        if (selected > index.lastIndex) selected = 0

        val current = index.getOrNull(selected)
        if (current != null) {
            runCatching { ScorerStats.load(context, current) }.getOrNull()?.let { table ->
                if (table.rows.isNotEmpty()) tables = tables + (current.id to table)
            }
        }
        loading = false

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
    val rows = remember(table) { sortRows(table?.rows ?: emptyList()) }
    val columns = remember(rows) { visibleColumns(rows) }

    // كل الشاشة من اليمين للشمال، مهما كانت لغة الجهاز.
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    val headerHidden = rememberHeaderHidden(listState)
    var headerPx by remember { mutableIntStateOf(0) }
    val headerDp = with(LocalDensity.current) { headerPx.toDp() }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        GradientBackdrop {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = SaqoulaSpace.S8, vertical = SaqoulaSpace.S8),
            ) {
                when {
                    loading && table == null -> Text(
                        text = "بيحمّل جدول الأهداف والاسيست…",
                        color = SoftWhite,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = headerDp),
                    )

                    competition == null -> ErrorPanelState(
                        title = "جدول الأهداف والاسيست مش واصل",
                        message = FriendlyError.noConnection(),
                        modifier = Modifier.fillMaxSize().padding(top = headerDp),
                        onRetry = { attempt += 1 },
                    )

                    rows.isEmpty() -> Text(
                        text = "البطولة دي ملهاش هدافين لسه — جرّب «تحديث» بعد ما النت يرجع.",
                        color = SoftWhite,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = headerDp),
                    )

                    else -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds()
                            .background(
                                DeepNavy,
                                RoundedCornerShape(SaqoulaRadius.S),
                            ),
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize().clipToBounds(),
                            contentPadding = PaddingValues(top = headerDp, bottom = SaqoulaSpace.S4),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            item(key = "table-header") {
                                TableHeader(columns = columns)
                            }
                            itemsIndexed(items = rows) { index, row ->
                                PlayerRow(row = row, index = index, columns = columns)
                            }
                        }
                    }
                }

                // الهيدر والتبويبات فوق خالص — يختفوا مع بعض لما تنزل بالسكرول.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopStart)
                        .zIndex(1f)
                        .onSizeChanged { headerPx = it.height }
                        .collapseOnScroll(headerHidden)
                        .background(DeepNavy),
                    verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
                ) {
                    ScreenHeader(
                        onBack = onBack,
                        onRefresh = { attempt += 1 },
                    )

                    if (competitions.isNotEmpty()) {
                        CompetitionTabs(
                            competitions = competitions,
                            selected = selected,
                            onSelect = { selected = it },
                        )
                    }
                }
            }
        }
    }
}

/** هيدر 46dp: عنوان 14sp يمين، وزر «رجوع» وزر «تحديث» 28dp شمال. مفيش غيره. */
@Composable
private fun ScreenHeader(onBack: () -> Unit, onRefresh: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(HEADER_HEIGHT.dp)
            .zIndex(1f)
            .clipToBounds()
            .background(DeepNavy)
            .padding(horizontal = SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "الأهداف والاسيست",
            color = Gold,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        HeaderButton(label = "رجوع", onAction = onBack)
        Spacer(Modifier.width(SaqoulaSpace.S8))
        HeaderButton(label = "تحديث", onAction = onRefresh)
    }
}

/** زرار الهيدر: 28dp ارتفاع، خط 11sp، بيتنقل بالريموت. */
@Composable
private fun HeaderButton(label: String, onAction: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)

    Box(
        modifier = Modifier
            .height(28.dp)
            .focusLift(focused, cornerRadius = SaqoulaRadius.Xs)
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onAction() }
            .padding(horizontal = SaqoulaSpace.S12),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (focused) Gold else SoftWhite,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** تبويبات البطولات: شريط 30dp تحت الهيدر مباشرة، بره السكرول. */
@Composable
private fun CompetitionTabs(
    competitions: List<ScorerCompetition>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .height(TABS_HEIGHT.dp)
            .zIndex(1f)
            .clipToBounds()
            .background(DeepNavy),
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(items = competitions) { index, item ->
            TabChip(
                label = item.nameAr.ifBlank { "بطولة" },
                selected = index == selected,
                onAction = { onSelect(index) },
            )
        }
    }
}

/** تبويب بطولة: خط 11sp وارتفاع 26dp جوه شريط الـ30dp. */
@Composable
private fun TabChip(label: String, selected: Boolean, onAction: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Pill)

    Box(
        modifier = Modifier
            .height(TAB_HEIGHT.dp)
            .focusLift(focused, cornerRadius = SaqoulaRadius.Pill)
            .pressBounce()
            .background(if (selected) Gold.copy(alpha = 0.22f) else CardNavy, shape)
            .border(1.dp, if (selected || focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onAction() }
            .padding(horizontal = SaqoulaSpace.S12),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) Gold else SoftWhite,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** رأس الجدول: نفس عروض الأعمدة بالظبط عشان مايحصلش إزاحة. */
@Composable
private fun TableHeader(columns: List<StatColumn>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(30.dp)
            .padding(horizontal = SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeadCell(text = "#", width = RankWidth)
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(PlayerPhotoWidth))
            Spacer(Modifier.width(SaqoulaSpace.S4))
            Column {
                Text(
                    text = "اللاعب",
                    color = Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    text = "الفريق",
                    color = Muted.copy(alpha = 0.7f),
                    fontSize = 10.sp,
                    maxLines = 1,
                )
            }
        }
        columns.forEach { column ->
            HeadCell(text = column.label, width = column.width)
        }
    }
}

@Composable
private fun HeadCell(text: String, width: Dp) {
    Text(
        text = text,
        color = Muted,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = Modifier.width(width),
    )
}

/** صف لاعب: 40dp، صورة 24dp، الاسم 12sp والفريق 10sp تحته. الأول إطاره ذهبي. */
@Composable
private fun PlayerRow(row: PlayerStatRow, index: Int, columns: List<StatColumn>) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)
    val leader = index == 0
    val label = remember(row.name) { scorerLabel(row.name).first }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ROW_HEIGHT.dp)
            .entranceStagger(index)
            .focusLift(focused, cornerRadius = SaqoulaRadius.Xs)
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(
                width = if (leader || focused) 1.dp else 0.dp,
                color = if (leader || focused) Gold else Line,
                shape = shape,
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .padding(horizontal = SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = ltr("${index + 1}"),
            color = if (leader) Gold else SoftWhite,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.width(RankWidth),
        )
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RemoteImage(
                url = row.image,
                size = PHOTO_SIZE.dp,
                letter = row.name.take(1),
            )
            Spacer(Modifier.width(SaqoulaSpace.S4))
            Column {
                Text(
                    text = label,
                    color = SoftWhite,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = row.team.orEmpty(),
                    color = Muted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        columns.forEach { column ->
            Text(
                text = column.cell(row)?.let { ltr(it) }.orEmpty(),
                color = SoftWhite,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.width(column.width),
            )
        }
    }
}

/** ترتيب الصفوف: الأهداف ثم الأسيست ثم الجزاء ثم ترتيب الملف. */
private fun sortRows(rows: List<PlayerStatRow>): List<PlayerStatRow> =
    rows.sortedWith(
        compareByDescending<PlayerStatRow> { it.goals ?: -1 }
            .thenByDescending { it.assists ?: -1 }
            .thenByDescending { it.penaltyGoals ?: -1 }
            .thenBy { it.rank ?: Int.MAX_VALUE }
    )
