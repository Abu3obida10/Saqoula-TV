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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.DataCache
import com.saqoula.tv.data.ScorerRow
import com.saqoula.tv.data.ScorersTable
import com.saqoula.tv.data.TeamRepository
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

/**
 * شاشة «الهدافين» (0.26.0): تبويب لكل بطولة من ملفات scorers_*.json المنشورة.
 *
 * 0.39.0: تبويبات البطولات بقت بشريط [TabStrip] الموحّد (30dp وخط 12sp وLazyRow
 * بيتزحلق بالريموت)، وصف الهداف بقى 32dp زي باقي الشاشات: المركز، صورة 22dp،
 * الاسم والفريق في سطرين، الأهداف والجزاء في عمودين. الصف الأول (المتصدّر) عليه
 * إطار ذهبي دائم، وضغظة على أي صف بتفتح بطاقة اللاعب.
 *
 * 0.59.1: الهيدر بقى باند سطر واحد 62dp زي «كل المباريات» — العنوان والوصف
 * جنب بعض، وزرار رجوع 28dp على الشمال، والتبويبات 30dp تحته.
 *
 * البيانات: النسخة اللي في الكاش (أو المضمّنة في التطبيق) بتظهر على طول، وبعدين
 * بتتجدد من الشبكة — فالشاشة عمرها ما بتفضل فاضية من غير نت.
 */

private val ScorerClubs = listOf("ahly", "madrid", "united")

private val RankWidth = 26.dp
private val GoalsWidth = 44.dp
private val PenaltyWidth = 40.dp
private val PlayerPhotoSize = 22.dp
private val ScorerRowHeight = SaqoulaSpace.S32

// 0.59.1: نفس نمط «كل المباريات» — باند 62dp سطر واحد وزرار رجوع 28dp.
private val CompactHeaderHeight = 62.dp
private val CompactBackSize = 28.dp

@Composable
fun TopScorersScreen(onBack: () -> Unit) {
    val context = LocalContext.current

    var tables by remember { mutableStateOf(loadBundled(context)) }
    var selected by rememberSaveable { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableStateOf(0) }
    var openedPlayer by remember { mutableStateOf<ScorerRow?>(null) }

    BackHandler {
        if (openedPlayer != null) openedPlayer = null else onBack()
    }

    LaunchedEffect(attempt) {
        loading = true
        val fresh = ScorerClubs.mapNotNull { clubId -> RemoteData.scorers(clubId) }
        if (fresh.isNotEmpty()) {
            val merged = tables.toMutableList()
            fresh.forEach { table ->
                val index = merged.indexOfFirst { it.clubName == table.clubName }
                if (index >= 0) merged[index] = table else merged += table
            }
            tables = merged
        }
        if (selected > tables.lastIndex) selected = 0
        loading = false
    }

    val table = tables.getOrNull(selected)

    GradientBackdrop {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
                verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
            ) {
                Row(
                    // 0.59.1: هيدر 62dp سطر واحد — العنوان والوصف جنب بعض، والرجوع 28dp على الشمال.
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
                            text = "الهدافين",
                            color = Gold,
                            fontSize = SaqoulaType.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Text(
                            text = if (table == null) {
                                "ترتيب الهدافين بالجول في كل بطولة"
                            } else {
                                "${table.clubName} • ${table.competition ?: "—"} • ${table.rows.size} لاعب"
                            },
                            color = Muted,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    Text(
                        text = "اضغط على أي لاعب تفتح بطاقته",
                        color = Muted,
                        fontSize = 10.sp,
                        maxLines = 1,
                    )
                    ScorersBackChip(onBack)
                }

                if (tables.isNotEmpty()) {
                    TabStrip(
                        tabs = tables.map { item ->
                            TabItem(
                                label = competitionLabel(item).ifBlank {
                                    ScorerClubs.getOrElse(0) { "بطولة" }
                                },
                                count = item.rows.size,
                            )
                        },
                        selectedIndex = selected,
                        onSelect = { index -> selected = index },
                        trailing = { TabAction(label = "تحديث", onAction = { attempt += 1 }) },
                    )
                }

                when {
                    loading && tables.isEmpty() -> Text(
                        text = "بيحمّل جدول الهدافين…",
                        color = SoftWhite,
                        fontSize = SaqoulaType.body,
                    )

                    table == null -> ErrorPanelState(
                        title = "جدول الهدافين مش واصل",
                        message = FriendlyError.noConnection(),
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        onRetry = { attempt += 1 },
                    )

                    table.rows.isEmpty() -> Text(
                        text = "الجدول لسه فاضي — جرّب «تحديث» بعد ما النت يرجع.",
                        color = SoftWhite,
                        fontSize = SaqoulaType.body,
                    )

                    else -> {
                        ScorersHeaderRow()
                        val sorted = table.rows.sortedByDescending { it.goals ?: 0 }
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            itemsIndexed(items = sorted) { index, row ->
                                ScorerLine(
                                    row = row,
                                    index = index,
                                    onOpen = { openedPlayer = row },
                                )
                            }
                        }
                    }
                }
            }

            val player = openedPlayer
            if (player != null) {
                PlayerCard(player = player, onClose = { openedPlayer = null })
            }
        }
    }
}

/** صف هداف واحد — 32dp. الصف الأول عليه إطار ذهبي دايم. */
@Composable
private fun ScorerLine(
    row: ScorerRow,
    index: Int,
    onOpen: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)
    val leader = index == 0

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
            .padding(horizontal = SaqoulaSpace.S8, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        Text(
            text = row.rank?.toString() ?: "${index + 1}",
            color = if (leader) Gold else SoftWhite,
            fontSize = 11.sp,
            lineHeight = 13.sp,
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
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.name,
                color = SoftWhite,
                fontSize = SaqoulaType.caption,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = row.team ?: "—",
                color = Muted,
                fontSize = 11.sp,
                lineHeight = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        ScoreCell(text = row.goals?.toString(), width = GoalsWidth, bold = true, color = Gold)
        ScoreCell(
            text = row.penalties?.toString(),
            width = PenaltyWidth,
            bold = false,
            color = Muted,
        )
    }
}

@Composable
private fun ScorersHeaderRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SaqoulaSpace.S8, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        HeaderCell(text = "#", width = RankWidth)
        Spacer(Modifier.size(PlayerPhotoSize))
        Text(
            text = "اللاعب",
            color = Muted,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        HeaderCell(text = "أهداف", width = GoalsWidth)
        HeaderCell(text = "جزاء", width = PenaltyWidth)
    }
}

@Composable
private fun ScoreCell(
    text: String?,
    width: Dp,
    bold: Boolean = false,
    color: Color = SoftWhite,
) {
    Text(
        text = text ?: "—",
        color = color,
        fontSize = SaqoulaType.caption,
        lineHeight = 14.sp,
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
            .size(CompactBackSize)
            .focusLift(focused, cornerRadius = SaqoulaRadius.Xs)
            .pressBounce()
            .background(if (focused) Gold.copy(alpha = 0.22f) else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onBack() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "رجوع",
            color = SoftWhite,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** بطاقة اللاعب: صورته أكبر مع أهدافه وجزاءاته. */
@Composable
private fun PlayerCard(player: ScorerRow, onClose: () -> Unit) {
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
                text = player.name,
                color = SoftWhite,
                fontSize = SaqoulaType.bodyLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Text(
                text = player.team ?: "—",
                color = Muted,
                fontSize = SaqoulaType.caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${player.goals ?: 0} هدف • ${player.penalties ?: 0} من ضربات الجزاء",
                color = Gold,
                fontSize = SaqoulaType.caption,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            TabAction(label = "إغلاق", onAction = onClose)
        }
    }
}

/** «الدوري المصري» → «المصري» — اسم البطولة القصير على التبويب. */
private fun competitionLabel(table: ScorersTable): String {
    val raw = table.competition?.trim().orEmpty()
    if (raw.isBlank()) return table.clubName
    return raw.removePrefix("الدوري ").trim().ifBlank { raw }
}

/** النسخة المضمنة من ملفات الهدافين — عشان الشاشة تفتح من غير نت. */
private fun loadBundled(context: android.content.Context): List<ScorersTable> {
    val loaded = mutableListOf<ScorersTable>()
    ScorerClubs.forEach { clubId ->
        val text = runCatching {
            context.assets.open("scorers_$clubId.json").bufferedReader().use { it.readText() }
        }.getOrNull() ?: return@forEach
        runCatching { TeamRepository.parseScorers(text) }.getOrNull()?.let { loaded += it }
    }
    if (loaded.isNotEmpty()) return loaded

    // لو مفيش ملفات مضمّنة (نسخة قديمة)، بنجرّب النسخة المحفوظة في الكاش.
    ScorerClubs.forEach { clubId ->
        val text = DataCache.read("scorers_$clubId.json") ?: return@forEach
        runCatching { TeamRepository.parseScorers(text) }.getOrNull()?.let { loaded += it }
    }
    return loaded
}
