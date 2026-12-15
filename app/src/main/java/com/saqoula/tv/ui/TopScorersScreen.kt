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
import androidx.compose.foundation.layout.heightIn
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
import androidx.tv.material3.Text
import com.saqoula.tv.data.DataCache
import com.saqoula.tv.data.ScorerRow
import com.saqoula.tv.data.ScorersTable
import com.saqoula.tv.data.TeamRepository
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
 * شاشة «الهدافين» (0.26.0): تبويب لكل بطولة من ملفات scorers_*.json المنشورة.
 *
 * الصف: المركز، صورة اللاعب 40dp، الاسم، الفريق، عدد الأهداف، وضربات الجزاء في
 * عمود صغير. الصف الأول (متصلّب الهداف) عليه إطار ذهبي دايم، والصف اللي عليه فوكس
 * بيتلوّن ويتحاط بإطار ذهبي برضه، وضغطة عليه بتفتح بطاقة اللاعب بصورة أكبر.
 *
 * البيانات: النسخة اللي في الكاش (أو المضمّنة في التطبيق) بتظهر على طول، وبعدين
 * بتتجدد من الشبكة — فالشاشة عمرها ما بتفضل فاضية من غير نت.
 */

private val ScorerClubs = listOf("ahly", "madrid", "united")

private val RankWidth = 44.dp
private val GoalsWidth = 64.dp
private val PenaltyWidth = 56.dp
private val PlayerPhotoSize = 40.dp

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
                verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
                ) {
                    ScorersChip(label = "رجوع", bold = true, onAction = onBack)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "الهدافين",
                            color = Gold,
                            fontSize = SaqoulaType.title,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (table == null) {
                                "ترتيب الهدافين بالجول في كل بطولة"
                            } else {
                                "${table.clubName} • ${table.competition ?: "—"} • ${table.rows.size} لاعب • مرتب بالجول"
                            },
                            color = Muted,
                            fontSize = SaqoulaType.caption,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = "اضغط على أي لاعب تفتح بطاقته",
                        color = Muted,
                        fontSize = SaqoulaType.caption,
                    )
                }

                if (tables.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
                        tables.forEachIndexed { index, item ->
                            ScorersChip(
                                label = competitionLabel(item).ifBlank {
                                    ScorerClubs.getOrElse(index) { "بطولة" }
                                },
                                selected = index == selected,
                                count = item.rows.size,
                                onAction = { selected = index },
                            )
                        }
                        ScorersChip(label = "تحديث", bold = true, onAction = { attempt += 1 })
                    }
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
                        // ترتيب بالجول من الأعلى للأقل (الملفات بتيجي مرتبة، وده ضمان).
                        val sorted = table.rows.sortedByDescending { it.goals ?: 0 }
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4)) {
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

/** صف هداف واحد. الصف الأول عليه إطار ذهبي دايم. */
@Composable
private fun ScorerLine(
    row: ScorerRow,
    index: Int,
    onOpen: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    val leader = index == 0

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .entranceStagger(index)
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(
                width = if (leader || focused) 2.dp else 1.dp,
                color = if (leader || focused) Gold else Line,
                shape = shape,
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen() }
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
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
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.name,
                color = SoftWhite,
                fontSize = SaqoulaType.caption,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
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
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
    ) {
        HeaderCell(text = "#", width = RankWidth)
        Spacer(Modifier.size(PlayerPhotoSize))
        Text(
            text = "اللاعب",
            color = Muted,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.Bold,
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

/** تبويب بطولة / زرار — بيتكبر وبيلمع مع الفوكس. */
@Composable
private fun ScorersChip(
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
            Text(text = "$count", color = Muted, fontSize = SaqoulaType.caption)
        }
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
                .width(460.dp)
                .background(CardNavy, RoundedCornerShape(SaqoulaRadius.Card))
                .border(2.dp, Gold, RoundedCornerShape(SaqoulaRadius.Card))
                .padding(SaqoulaSpace.S24),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            RemoteImage(url = player.image, size = 128.dp, letter = player.name.take(1))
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
            )
            ScorersChip(label = "إغلاق", bold = true, onAction = onClose)
        }
    }
}

/** «الدوري المصري» → «المصري» — اسم البطولة القصير على التبويب. */
private fun competitionLabel(table: ScorersTable): String {
    val raw = table.competition?.trim().orEmpty()
    if (raw.isBlank()) return table.clubName
    return raw.removePrefix("الدوري ").trim().ifBlank { raw }
}

/** النسخة المضمّنة من ملفات الهدافين — عشان الشاشة تفتح من غير نت. */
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
