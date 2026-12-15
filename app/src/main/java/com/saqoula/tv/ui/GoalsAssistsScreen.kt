package com.saqoula.tv.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.data.PlayerStatRow
import com.saqoula.tv.data.PlayerStatsTable
import com.saqoula.tv.data.ScorerStats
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
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite
import java.io.File
import java.util.Locale

/**
 * شاشة «الأهداف والاسيست» (0.32.0).
 *
 * لكل بطولة ليها ملف `scorers_<club>.json` بتعرض جدول فيه: الترتيب، صورة اللاعب
 * 40dp، الاسم (سطرين لو احتاج)، الفريق سطر صغير تحته، الأهداف، الأسيست، ضربات
 * الجزاء المسجّلة، ضربات الجزاء المضيّعة، التقييم، الإنذارات، والطرد.
 *
 * - التبويبات بتتولّد من الملفات المتاحة نفسها (assets + كاش القرص + أندية
 *   matches.json لو مفيش ملفات)، فمافيش قائمة بطولات مكتوبة بالإيد: أي بطولة يطلع
 *   لها ملف هدافين بتظهر لوحدها.
 * - زرارَي «أهداف / اسيست» في الهيدر بيرتّبوا الجدول على العمود المختار؛ العمود
 *   المختار بيتلوّن ذهبي، والأول في الجدول إطاره ذهبي.
 * - أي حقل ناقص في الملف بيتعرض «—»، وأي ملف بيفشل في التحليل بيتجاهل — مفيش كرش
 *   ومفيش أرقام وهمية.
 *
 * 720dp: الهيدر 64dp + التبويبات 40dp + رأس الجدول 26dp + المسافات ≈ 154dp ثابت،
 * والباقي (≈546dp) LazyColumn، فبيبان منه 9 صفوف بارتفاع 52dp. أصغر خط 16sp
 * ([SaqoulaType.caption]) زي قاعدة TvSafe.
 */

private const val SCORERS_PREFIX = "scorers_"
private const val JSON_SUFFIX = ".json"
private const val CACHE_FOLDER = "data-cache"

private val RankWidth = 34.dp
private val NumberWidth = 46.dp
private val PlayerPhotoSize = 40.dp
private val GoalsWidth = 48.dp
private val AssistsWidth = 48.dp
private val PenaltyGoalWidth = 46.dp
private val MissedWidth = 46.dp
private val RatingWidth = 56.dp
private val YellowWidth = 46.dp
private val RedWidth = 46.dp
private val RowMinHeight = 52.dp

/** العمود اللي الجدول مرتب عليه. */
private enum class SortColumn(val label: String) {
    Goals("أهداف"),
    Assists("اسيست"),
}

@Composable
fun GoalsAssistsScreen(onBack: () -> Unit) {
    val context = LocalContext.current

    var tables by remember { mutableStateOf(loadFromDevice(context)) }
    var selected by rememberSaveable { mutableStateOf(0) }
    var sortIndex by rememberSaveable { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableStateOf(0) }

    BackHandler { onBack() }

    LaunchedEffect(attempt) {
        loading = true
        var clubIds = discoverClubIds(context)
        if (clubIds.isEmpty()) clubIds = remoteClubIds()
        if (clubIds.isNotEmpty()) {
            val fresh = clubIds.mapNotNull { clubId ->
                runCatching { ScorerStats.load(context, clubId) }.getOrNull()
            }
            if (fresh.isNotEmpty()) {
                val merged = tables.toMutableList()
                fresh.forEach { table ->
                    val position = merged.indexOfFirst { it.key == table.key }
                    if (position >= 0) merged[position] = table else merged += table
                }
                tables = merged
            }
        }
        if (selected > tables.lastIndex) selected = 0
        loading = false
    }

    val table = tables.getOrNull(selected)
    val sort = if (sortIndex == 1) SortColumn.Assists else SortColumn.Goals

    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            Row(
                // 0.55.0: هيدر ثابت 46dp بخلفية DeepNavy (بره أي سكرول).
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HEADER_HEIGHT_DP.dp)
                    .background(DeepNavy, RoundedCornerShape(SaqoulaRadius.S))
                    .padding(horizontal = SaqoulaSpace.S8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                TableChip(label = "رجوع", bold = true, onAction = onBack)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "الأهداف والاسيست",
                        color = Gold,
                        fontSize = SaqoulaType.title,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = subtitleFor(table, sort),
                        color = Muted,
                        fontSize = SaqoulaType.caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TableChip(
                    label = SortColumn.Goals.label,
                    selected = sort == SortColumn.Goals,
                    onAction = { sortIndex = 0 },
                )
                TableChip(
                    label = SortColumn.Assists.label,
                    selected = sort == SortColumn.Assists,
                    onAction = { sortIndex = 1 },
                )
                TableChip(label = "تحديث", bold = true, onAction = { attempt += 1 })
            }

            if (tables.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                ) {
                    itemsIndexed(items = tables) { index, item ->
                        TableChip(
                            label = tabLabel(item),
                            selected = index == selected,
                            count = item.rows.size,
                            onAction = { selected = index },
                        )
                    }
                }
            }

            when {
                loading && tables.isEmpty() -> Text(
                    text = "بيحمّل جدول الأهداف والاسيست…",
                    color = SoftWhite,
                    fontSize = SaqoulaType.body,
                )

                table == null -> ErrorPanelState(
                    title = "جدول الأهداف والاسيست مش واصل",
                    message = FriendlyError.noConnection(),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    onRetry = { attempt += 1 },
                )

                table.rows.isEmpty() -> Text(
                    text = "البطولة دي ملهاش هدافين لسه — جرّب «تحديث» بعد ما النت يرجع.",
                    color = SoftWhite,
                    fontSize = SaqoulaType.body,
                )

                else -> {
                    TableHeader(sort = sort)
                    val sorted = sortRows(table.rows, sort)
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
                    ) {
                        itemsIndexed(items = sorted) { index, row ->
                            PlayerRow(row = row, index = index, sort = sort)
                        }
                    }
                }
            }
        }
    }
}

/** صف لاعب واحد. الأول في الجدول إطاره ذهبي. */
@Composable
private fun PlayerRow(row: PlayerStatRow, index: Int, sort: SortColumn) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    val leader = index == 0

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = RowMinHeight)
            .entranceStagger(index)
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(
                width = if (leader || focused) 2.dp else 1.dp,
                color = if (leader || focused) Gold else Line,
                shape = shape,
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Text(
            text = row.rank?.toString() ?: "${index + 1}",
            color = if (leader) Gold else SoftWhite,
            fontSize = SaqoulaType.caption,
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
        NumberCell(text = row.number?.toString(), width = NumberWidth)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.name,
                color = SoftWhite,
                fontSize = SaqoulaType.caption,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = row.team ?: "—",
                color = Muted,
                fontSize = SaqoulaType.caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        NumberCell(
            text = row.goals?.toString(),
            width = GoalsWidth,
            active = sort == SortColumn.Goals,
        )
        NumberCell(
            text = row.assists?.toString(),
            width = AssistsWidth,
            active = sort == SortColumn.Assists,
        )
        NumberCell(text = row.penaltyGoals?.toString(), width = PenaltyGoalWidth)
        NumberCell(text = row.penaltyMissed?.toString(), width = MissedWidth)
        NumberCell(text = ratingText(row.rating), width = RatingWidth)
        NumberCell(text = row.yellowCards?.toString(), width = YellowWidth)
        NumberCell(text = row.redCards?.toString(), width = RedWidth)
    }
}

@Composable
private fun TableHeader(sort: SortColumn) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        HeadCell(text = "#", width = RankWidth)
        Spacer(Modifier.size(PlayerPhotoSize))
        HeadCell(text = "رقم", width = NumberWidth)
        Text(
            text = "اللاعب",
            color = Muted,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        HeadCell(text = "أهداف", width = GoalsWidth, active = sort == SortColumn.Goals)
        HeadCell(text = "اسيست", width = AssistsWidth, active = sort == SortColumn.Assists)
        HeadCell(text = "جزاء", width = PenaltyGoalWidth)
        HeadCell(text = "ضيّع", width = MissedWidth)
        HeadCell(text = "تقييم", width = RatingWidth)
        HeadCell(text = "إنذار", width = YellowWidth)
        HeadCell(text = "طرد", width = RedWidth)
    }
}

@Composable
private fun HeadCell(text: String, width: Dp, active: Boolean = false) {
    Text(
        text = text,
        color = if (active) Gold else Muted,
        fontSize = SaqoulaType.caption,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = Modifier.width(width),
    )
}

/** خانة رقم. العمود المختار عليه اللون الذهبي، والناقص بيتعرض «—» بلون خفيف. */
@Composable
private fun NumberCell(text: String?, width: Dp, active: Boolean = false) {
    Text(
        text = text ?: "—",
        color = when {
            active -> Gold
            text == null -> Muted.copy(alpha = 0.7f)
            else -> SoftWhite
        },
        fontSize = SaqoulaType.caption,
        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = Modifier.width(width),
    )
}

/** زرار صغير (رجوع / أهداف / اسيست / تحديث / تبويب بطولة) بيتنقل بالريموت. */
@Composable
private fun TableChip(
    label: String,
    selected: Boolean = false,
    bold: Boolean = false,
    count: Int? = null,
    onAction: () -> Unit,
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
            .clickable { onAction() }
            .padding(horizontal = SaqoulaSpace.S16, vertical = SaqoulaSpace.S8),
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = if (selected) Gold else SoftWhite,
            fontSize = SaqoulaType.caption,
            fontWeight = if (bold || selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (count != null) {
            Text(
                text = "$count",
                color = Muted,
                fontSize = SaqoulaType.caption,
                maxLines = 1,
            )
        }
    }
}

/** الترتيب على العمود المختار، وبعده الأهداف فالأسيست فالجزاء فالترتيب الأصلي. */
private fun sortRows(rows: List<PlayerStatRow>, sort: SortColumn): List<PlayerStatRow> =
    rows.sortedWith(
        compareByDescending<PlayerStatRow> { row ->
            when (sort) {
                SortColumn.Goals -> row.goals ?: -1
                SortColumn.Assists -> row.assists ?: -1
            }
        }
            .thenByDescending { it.goals ?: -1 }
            .thenByDescending { it.assists ?: -1 }
            .thenByDescending { it.penaltyGoals ?: -1 }
            .thenBy { it.rank ?: Int.MAX_VALUE }
    )

private fun ratingText(rating: Double?): String? =
    rating?.let { String.format(Locale.ROOT, "%.1f", it) }

/** سطر الهيدر: البطولة والعدد والعمود اللي الجدول مرتب عليه. */
private fun subtitleFor(table: PlayerStatsTable?, sort: SortColumn): String {
    if (table == null) return "أهداف وأسيست وجزاء وتقييم وكروت لكل بطولة"
    val competition = table.competition?.trim().orEmpty().ifBlank { "—" }
    return "${table.clubName} • $competition • ${table.rows.size} لاعب • مرتب بال${sort.label}"
}

/** اسم التبويب: اسم البطولة العربي من غير «الدوري»، وإلا اسم النادي. */
private fun tabLabel(table: PlayerStatsTable): String {
    val raw = table.competition?.trim().orEmpty()
    if (raw.isBlank()) return table.clubName.ifBlank { "بطولة" }
    return raw.removePrefix("الدوري ").trim().ifBlank { raw }
}

/** أندية ليها ملف هدافين متاح على الجهاز (assets أو كاش القرص). */
private fun discoverClubIds(context: Context): List<String> {
    val ids = linkedSetOf<String>()
    runCatching {
        context.assets.list("")?.forEach { name ->
            if (name.startsWith(SCORERS_PREFIX) && name.endsWith(JSON_SUFFIX)) {
                ids += name.removePrefix(SCORERS_PREFIX).removeSuffix(JSON_SUFFIX)
            }
        }
    }
    runCatching {
        val dir = File(context.filesDir, CACHE_FOLDER)
        if (dir.isDirectory) {
            dir.listFiles()?.forEach { file ->
                val name = file.name
                if (file.isFile &&
                    name.startsWith(SCORERS_PREFIX) &&
                    name.endsWith(JSON_SUFFIX)
                ) {
                    ids += name.removePrefix(SCORERS_PREFIX).removeSuffix(JSON_SUFFIX)
                }
            }
        }
    }
    return ids.toList()
}

/** لو مفيش ملفات على الجهاز لسه: أندية matches.json — أقل حاجة تخلي الشاشة تشتغل. */
private suspend fun remoteClubIds(): List<String> =
    runCatching { RemoteData.matches() }.getOrNull()
        ?.map { it.clubId }
        ?.filter { it.isNotBlank() }
        ?.distinct()
        ?: emptyList()

/** النسخة المحفوظة على الجهاز — الشاشة بتفتح على بيانات فورًا قبل الشبكة. */
private fun loadFromDevice(context: Context): List<PlayerStatsTable> {
    val tables = mutableListOf<PlayerStatsTable>()
    discoverClubIds(context).forEach { clubId ->
        val fileName = "$SCORERS_PREFIX$clubId$JSON_SUFFIX"
        val text = runCatching {
            context.assets.open(fileName).bufferedReader().use { it.readText() }
        }.getOrNull() ?: runCatching {
            val file = File(File(context.filesDir, CACHE_FOLDER), fileName)
            if (file.isFile && file.length() > 0L) file.readText() else null
        }.getOrNull()
        if (text != null) {
            runCatching { ScorerStats.parse(text) }.getOrNull()?.let { tables += it }
        }
    }
    return tables
}
