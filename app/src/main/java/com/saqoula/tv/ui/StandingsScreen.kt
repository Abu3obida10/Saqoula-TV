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
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * Ø´Ø§Ø´Ø© Â«Ø§Ù„ØªØ±ØªÙŠØ¨Â» â€” 0.41.0: Ù…Ø·Ø§Ø¨Ù‚Ø© Ø­Ø±ÙÙŠØ© Ù„Ù„Ø±Ù†Ø¯Ø± Ø§Ù„Ù…Ø¹ØªÙ…Ø¯ design/standings-v1.png.
 *
 *  - ÙÙˆÙ‚ Ø§Ù„ÙŠÙ…ÙŠÙ† Â«Ø§Ù„ØªØ±ØªÙŠØ¨Â» 14sp Ø°Ù‡Ø¨ÙŠØŒ ÙˆØªØ­ØªÙ‡ Ø³Ø·Ø± 11sp Ø®Ø§ÙØª Â«<Ø§Ù„Ø¨Ø·ÙˆÙ„Ø©> â€¢ Ù…ÙˆØ³Ù… <n>Â».
 *  - Ø´Ø±ÙŠØ· ØªØ¨ÙˆÙŠØ¨Ø§Øª [TabStrip] (30dp / 12spØŒ Ø­Ø¨Ø© Ø¨Ø­Ø¯ÙˆØ¯ Ø±ÙÙŠØ¹Ø©ØŒ Ø§Ù„Ù†Ø´Ø· Ø¥Ø·Ø§Ø±Ù‡ Ø°Ù‡Ø¨ÙŠ 2dp
 *    ÙˆØ®Ù„ÙÙŠØªÙ‡ Ø£ÙØªØ­) Ø¨ØªØ±ØªÙŠØ¨ Ø«Ø§Ø¨Øª: Ø§Ù„Ù…ØµØ±ÙŠ Â· Ø§Ù„Ø¥Ø³Ø¨Ø§Ù†ÙŠ Â· Ø§Ù„Ø¥Ù†Ø¬Ù„ÙŠØ²ÙŠ Â· Ø§Ù„Ø³Ø¹ÙˆØ¯ÙŠ Â·
 *    Ø£Ø¨Ø·Ø§Ù„ Ø£ÙˆØ±ÙˆØ¨Ø§ Â· Ø§Ù„Ø¥ÙŠØ·Ø§Ù„ÙŠ Â· Ø§Ù„Ø£Ù„Ù…Ø§Ù†ÙŠ Â· Ø§Ù„ÙØ±Ù†Ø³ÙŠ Â· Â«Ø¨Ø§Ù‚ÙŠ Ø§Ù„Ø¨Ø·ÙˆÙ„Ø§ØªÂ».
 *  - Â«Ø¨Ø§Ù‚ÙŠ Ø§Ù„Ø¨Ø·ÙˆÙ„Ø§ØªÂ» Ø¨ÙŠÙØªØ­ Ù‚Ø§ÙŠÙ…Ø© Ø§Ù„Ù€15 Ø¨Ø·ÙˆÙ„Ø© Ø§Ù„Ø¨Ø§Ù‚ÙŠØ© Ø¨ØµÙÙˆÙ 32dpØŒ ÙˆØ§Ù„Ø¨Ø·ÙˆÙ„Ø© Ø§Ù„Ù„ÙŠ
 *    ØªØ®ØªØ§Ø±Ù‡Ø§ Ø¨ØªÙØªØ­ Ø¬Ø¯ÙˆÙ„Ù‡Ø§ ÙˆØ²Ø±Ø§Ø± Â«ÙƒÙ„ Ø§Ù„Ø¨Ø·ÙˆÙ„Ø§ØªÂ» Ø¨ÙŠØ±Ø¬Ù‘Ø¹Ùƒ Ù„Ù„Ù‚Ø§ÙŠÙ…Ø©.
 *  - Ø§Ù„Ø¬Ø¯ÙˆÙ„: ØµÙ Ø±Ø£Ø³ 24dp Ø¨Ø¹Ù†Ø§ÙˆÙŠÙ† 11sp Ø®Ø§ÙØªØ© Ø«Ù… ØµÙÙˆÙ 32dp (Ø¨ØªÙ…Ø¯Ø¯ Ù„Ø­Ø¯ 44dp Ù„Ùˆ
 *    Ø§Ù„Ù…Ø³Ø§Ø­Ø© ØªØ³Ù…Ø­) â€” Ø§Ù„Ù…Ø±ÙƒØ² ÙˆØ´Ø¹Ø§Ø± 16dp ÙˆØ§Ø³Ù… Ø§Ù„ÙØ±ÙŠÙ‚ 12sp Ø£Ø¨ÙŠØ¶ ÙˆØ§Ù„Ø£Ø±Ù‚Ø§Ù… 11sp
 *    ÙˆØ§Ù„Ù†Ù‚Ø§Ø· Ø°Ù‡Ø¨ÙŠØ©. Ø£ÙˆÙ„ 4 Ù…Ø±Ø§ÙƒØ² Ø¹Ù„ÙŠÙ‡Ù… Ø®Ø· Ø°Ù‡Ø¨ÙŠ Ø±ÙÙŠØ¹ Ø¹Ù„Ù‰ Ø§Ù„Ø­Ø§ÙØ© Ø§Ù„ÙŠÙ…Ù†Ù‰.
 *  - Ø§Ù„ØµÙ Ø§Ù„Ù„ÙŠ Ø¹Ù„ÙŠÙ‡ ÙÙˆÙƒØ³: Ø¥Ø·Ø§Ø± Ø°Ù‡Ø¨ÙŠ 2dp ÙˆØ®Ù„ÙÙŠØ© Ø£ÙØªØ­ Ø´ÙˆÙŠØ©.
 *  - Ø§Ù„Ù‡ÙŠØ¯Ø± ÙˆØ§Ù„ØªØ¨ÙˆÙŠØ¨Ø§Øª Ø«Ø§Ø¨ØªÙŠÙ†ØŒ ÙˆØ§Ù„Ø¬Ø¯ÙˆÙ„ Ù‡Ùˆ Ø§Ù„Ù„ÙŠ Ø¨ÙŠØ³ÙƒØ±ÙˆÙ„ØŒ ÙˆØ¨ÙŠØ§Ø®Ø¯ ÙƒÙ„ Ø§Ù„Ù…Ø³Ø§Ø­Ø©
 *    Ø§Ù„Ù…ØªØ¨Ù‚ÙŠØ© (weight) ÙÙ…ÙÙŠØ´ ÙØ±Ø§Øº ØªØ­ØªÙ‡.
 *  - Ø§Ù„Ø¨Ø·ÙˆÙ„Ø© Ø§Ù„Ù„ÙŠ Ù…ÙˆØ³Ù…Ù‡Ø§ Ø®Ù„Øµ (is_current_season=false) Ø¨ÙŠØªÙƒØªØ¨ Â«Ø¢Ø®Ø± Ù†Ø³Ø®Ø©Â» 10sp
 *    Ø¬Ù†Ø¨ Ø§Ø³Ù…Ù‡Ø§.
 */

private val ChampionsMark = 3.dp
private val PositionWidth = 34.dp
private val PlayedWidth = 36.dp
private val ResultWidth = 30.dp
private val GoalsWidth = 40.dp
private val DiffWidth = 48.dp
private val PointsWidth = 44.dp
private val LogoSize = 16.dp

private val TitleSize = 14.sp
private val SubtitleSize = 11.sp
private val TeamNameSize = 12.sp
private val NumberSize = 11.sp
private val HeaderSize = 11.sp
private val SeasonNoteSize = 10.sp

private val StandingRowHeight = 32.dp
private val StandingHeaderHeight = 24.dp
private val RowSpacing = 2.dp

/** Ø£Ù‚ØµÙ‰ Ø§Ø±ØªÙØ§Ø¹ Ù„Ù„ØµÙ Ù„Ùˆ Ø§Ù„Ø¬Ø¯ÙˆÙ„ Ù…ØªÙ…Ù„Ù‘ÙŠ (Ù…Ø´ Ø¨ÙŠÙƒØ³Ø± Ø§Ù„ØµÙÙˆÙ Ø§Ù„ÙƒØ¨ÙŠØ±Ø© Ø¹Ù„Ù‰ 36 ÙØ±ÙŠÙ‚). */
private val MaxStandingRowHeight = 44.dp

private const val CHAMPIONS_PLACES = 4

private const val REST_LABEL = "Ø¨Ø§Ù‚ÙŠ Ø§Ù„Ø¨Ø·ÙˆÙ„Ø§Øª"
private const val LAST_EDITION = "Ø¢Ø®Ø± Ù†Ø³Ø®Ø©"

/** ØªØ±ØªÙŠØ¨ Ø§Ù„ØªØ¨ÙˆÙŠØ¨Ø§Øª Ø§Ù„Ø«Ø§Ø¨Øª Ø§Ù„Ù…Ø·Ù„ÙˆØ¨: Ø§Ù„Ù…ØµØ±ÙŠØŒ Ø§Ù„Ø¥Ø³Ø¨Ø§Ù†ÙŠØŒ Ø§Ù„Ø¥Ù†Ø¬Ù„ÙŠØ²ÙŠØŒ Ø§Ù„Ø³Ø¹ÙˆØ¯ÙŠØŒ Ø§Ù„Ø£Ø¨Ø·Ø§Ù„ØŒ Ø§Ù„Ø¥ÙŠØ·Ø§Ù„ÙŠØŒ Ø§Ù„Ø£Ù„Ù…Ø§Ù†ÙŠØŒ Ø§Ù„ÙØ±Ù†Ø³ÙŠ. */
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
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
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
                    trailing = { TabAction(label = "ØªØ­Ø¯ÙŠØ«", onAction = { attempt += 1 }) },
                )
            }

            when {
                loading && tables.isEmpty() -> Text(
                    text = "Ø¨ÙŠØ­Ù…Ù‘Ù„ Ø§Ù„Ø¬Ø¯Ø§ÙˆÙ„â€¦",
                    color = SoftWhite,
                    fontSize = NumberSize,
                    maxLines = 1,
                )

                tables.isEmpty() -> ErrorPanelState(
                    title = "Ø¬Ø¯Ø§ÙˆÙ„ Ø§Ù„ØªØ±ØªÙŠØ¨ Ù…Ø´ ÙˆØ§ØµÙ„Ø©",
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
                    title = "Ø§Ù„Ø¨Ø·ÙˆÙ„Ø© Ù…Ø´ Ù…ÙˆØ¬ÙˆØ¯Ø©",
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

/** Ø§Ù„ØªØ¨ÙˆÙŠØ¨Ø§Øª Ø§Ù„Ø«Ù…Ø§Ù†ÙŠØ© Ø§Ù„Ù…Ø³Ù…Ù‘Ø§Ø© Ø¨ØªØ±ØªÙŠØ¨Ù‡Ø§ Ø§Ù„Ø«Ø§Ø¨Øª (Ø§Ù„Ù„ÙŠ Ù…Ø´ Ù…ÙˆØ¬ÙˆØ¯ ÙÙŠ Ø§Ù„Ø¨ÙŠØ§Ù†Ø§Øª Ø¨ÙŠØªØ®Ø·Ù‘Ù‰). */
private fun namedTables(tables: List<CompetitionTable>): List<CompetitionTable> =
    NAMED_ORDER.mapNotNull { id -> tables.firstOrNull { it.competitionId == id } }

/** Ø§Ù„Ø¨Ø·ÙˆÙ„Ø§Øª Ø§Ù„Ø¨Ø§Ù‚ÙŠØ© Ø§Ù„Ù„ÙŠ Ø¨ØªØªØ¬Ù…Ø¹ ÙÙŠ ØªØ¨ÙˆÙŠØ¨ Â«Ø¨Ø§Ù‚ÙŠ Ø§Ù„Ø¨Ø·ÙˆÙ„Ø§ØªÂ». */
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
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Ø§Ù„ØªØ±ØªÙŠØ¨",
                color = Gold,
                fontSize = TitleSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
            ) {
                Text(
                    text = when {
                        table != null -> "${table.title} â€¢ Ù…ÙˆØ³Ù… ${table.season ?: "â€”"}"
                        restCount != null -> "$REST_LABEL â€¢ $restCount Ø¨Ø·ÙˆÙ„Ø©"
                        else -> "Ø¬Ø¯Ø§ÙˆÙ„ Ø§Ù„ØªØ±ØªÙŠØ¨ Ù…Ù† Ø·Ø¨Ù‚Ø© Ø§Ù„Ø¨ÙŠØ§Ù†Ø§Øª"
                    },
                    color = Muted,
                    fontSize = SubtitleSize,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
        }
        if (showAllTables) SmallChip(label = "ÙƒÙ„ Ø§Ù„Ø¨Ø·ÙˆÙ„Ø§Øª", onAction = onAllTables)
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
                modifier = Modifier.fillMaxWidth().weight(1f),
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
        modifier = modifier,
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
            text = "${table.rows.size} ÙØ±ÙŠÙ‚",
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
        // Ø®Ø· Ø°Ù‡Ø¨ÙŠ Ø±ÙÙŠØ¹ Ø¹Ù„Ù‰ Ø§Ù„Ø­Ø§ÙØ© = Ø£ÙˆÙ„ 4 Ù…Ø±Ø§ÙƒØ².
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
        Spacer(KÙYšY\‹ÚY
Ø\[İ[TÜXÙK”Í
JBˆ^
ˆ^H›İË™\Ü^S˜[YKˆÛÛÜˆHÛÙÚ]Kˆ›ÛÚ^™HHX[S˜[YTÚ^™Kˆ[™RZYÚHMœÜˆ›ÛÙZYÚH›ÛÙZYÚ”Ù[ZP›ÛˆX^[™\ÈHKˆİ™\™›İÈH^İ™\™›İË‘[\Ú\Ëˆ[ÙYšY\ˆH[ÙYšY\‹ÙZYÚ
YŠKˆ
Bˆ[X™\Ù[
^H›İËœ^YYËÔİš[™Ê
KÚYH^YYÚY
Bˆ[X™\Ù[
^H›İËÚ[œÏËÔİš[™Ê
KÚYH™\İ[ÚY
Bˆ[X™\Ù[
^H›İË™˜]ÜÏËÔİš[™Ê
KÚYH™\İ[ÚY
Bˆ[X™\Ù[
^H›İË›ÜÜÙ\ÏËÔİš[™Ê
KÚYH™\İ[ÚY
Bˆ[X™\Ù[
^H›İË™ÛØ[Ñ›ÜËÔİš[™Ê
KÚYHÛØ[ÕÚY
Bˆ[X™\Ù[
^H›İË™ÛØ[ĞYØZ[œİËÔİš[™Ê
KÚYHÛØ[ÕÚY
Bˆ[X™\Ù[
ˆ^HY™•^
›İË™ÛØ[Y™ŠKˆÚYHY™•ÚYˆÛÛÜˆHYˆ

›İË™ÛØ[Y™ˆÎˆ
Hˆ
HÛÛ[ÙHÛÙÚ]Kˆ
Bˆ[X™\Ù[
^H›İËœÚ[ÏËÔİš[™Ê
KÚYHÚ[ÕÚY›ÛHYKÛÛÜˆHÛÛ
BˆBŸB‚ÛÛ\ÜØX›Bœš]˜]H[ˆX›RXY\”›İÊ
HÂˆ›İÊˆ[ÙYšY\ˆH[ÙYšY\‚ˆ™š[X^ÚY

BˆšZYÚ
İ[™[™ÒXY\’ZYÚ
BˆœY[™ÊÜš^›Û[HØ\[İ[TÜXÙK”Î
Kˆ™\XØ[[YÛ›Y[H[YÛ›Y[Ù[\•™\XØ[Kˆ
HÂˆÜXÙ\Š[ÙYšY\‹ÚY
Ú[\[ÛœÓX\šÈ
ÈØ\[İ[TÜXÙK”Í
JBˆXY\Ù[
^HˆÈ‹ÚYHÜÚ][Û•ÚY
BˆÜXÙ\Š[ÙYšY\‹ÚY
ÙÛÔÚ^™JJBˆÜXÙ\Š[ÙYšY\‹ÚY
Ø\[İ[TÜXÙK”Í
JBˆ^
ˆ^H¶)öa6`v,vb¶`ˆ‹ˆÛÛÜˆH]]Yˆ›ÛÚ^™HHXY\”Ú^™Kˆ›ÛÙZYÚH›ÛÙZYÚ›ÛˆX^[™\ÈHKˆ[ÙYšY\ˆH[ÙYšY\‹ÙZYÚ
YŠKˆ
BˆXY\Ù[
^H¶a6.v*‹ÚYH^YYÚY
BˆXY\Ù[
^H¶`H‹ÚYH™\İ[ÚY
BˆXY\Ù[
^H¶*ˆ‹ÚYH™\İ[ÚY
BˆXY\Ù[
^H¶+ˆ‹ÚYH™\İ[ÚY
BˆXY\Ù[
^H¶a6aÈ‹ÚYHÛØ[ÕÚY
BˆXY\Ù[
^H¶.va6b¶aÈ‹ÚYHÛØ[ÕÚY
BˆXY\Ù[
^H¶)öa6`v)ö,v`ˆ‹ÚYHY™•ÚY
BˆXY\Ù[
^H¶a¶`¶)ö-È‹ÚYHÚ[ÕÚY
BˆBŸB‚ÛÛ\ÜØX›Bœš]˜]H[ˆ[X™\Ù[
ˆ^ˆİš[™ÏËˆÚYˆˆ›Ûˆ›ÛÛX[ˆH˜[ÙKˆÛÛÜˆÛÛÜˆHÛÙÚ]KŠHÂˆ^
ˆ^H^Îˆ¸ %‹ˆÛÛÜˆHÛÛÜ‹ˆ›ÛÚ^™HH[X™\”Ú^™Kˆ[™RZYÚHLËœÜˆ›ÛÙZYÚHYˆ
›Û
H›ÛÙZYÚ›Û[ÙH›ÛÙZYÚ“›Ü›X[ˆ^[YÛˆH^[YÛ‹Ù[\‹ˆX^[™\ÈHKˆ[ÙYšY\ˆH[ÙYšY\‹ÚY
ÚY
Kˆ
BŸB‚ÛÛ\ÜØX›Bœš]˜]H[ˆXY\Ù[
^ˆİš[™ËÚYˆ
HÂˆ^
ˆ^H^ˆÛÛÜˆH]]Yˆ›ÛÚ^™HHXY\”Ú^™Kˆ[™RZYÚHLËœÜˆ›ÛÙZYÚH›ÛÙZYÚ›Ûˆ^[YÛˆH^[YÛ‹Ù[\‹ˆX^[™\ÈHKˆ[ÙYšY\ˆH[ÙYšY\‹ÚY
ÚY
Kˆ
BŸB‚ÛÛ\ÜØX›Bœš]˜]H[ˆÛX[Ú\
X™[ˆİš[™ËÛXİ[Ûˆ

HOˆ[š]
HÂˆ˜\ˆ›Øİ\ÙYH™[Y[X™\ˆÈ]]X›Tİ]SÙŠ˜[ÙJHBˆ˜[Ú\HH›İ[™YÛÜ›™\”Ú\JØ\[İ[T˜Y]\Ë”[
Bˆ›Ş
ˆ[ÙYšY\ˆH[ÙYšY\‚ˆšZYÚ
™
Bˆ™›Øİ\ÓY
›Øİ\ÙYÛÜ›™\”˜Y]\ÈHØ\[İ[T˜Y]\Ë”[
Bˆœ™\ÜĞ›İ[˜ÙJ
Bˆ˜˜XÚÙÜ›İ[™
Yˆ
›Øİ\ÙY
HØ\™˜]RYÚ[ÙHØ\™˜]KÚ\JBˆ˜›Ü™\ŠK™Yˆ
›Øİ\ÙY
HÛÛ[ÙH[™KÚ\JBˆ›Û‘›Øİ\ĞÚ[™ÙYÈ›Øİ\ÙYH]š\Ñ›Øİ\ÙYBˆ˜ÛXÚØX›HÈÛXİ[ÛŠ
HBˆœY[™ÊÜš^›Û[HØ\[İ[TÜXÙK”Î
KˆÛÛ[[YÛ›Y[H[YÛ›Y[Ù[\‹ˆ
HÂˆ^
ˆ^HX™[ˆÛÛÜˆHYˆ
›Øİ\ÙY
HÛÛ[ÙHÛÙÚ]Kˆ›ÛÚ^™HHÙX\ÛÛ“›İTÚ^™Kˆ›ÛÙZYÚH›ÛÙZYÚ›ÛˆX^[™\ÈHKˆ
BˆBŸB‚ÛÛ\ÜØX›Bœš]˜]H[ˆİ[™[™ÜĞ˜XÚĞÚ\
Û˜XÚÎˆ

HOˆ[š]
HÂˆ˜\ˆ›Øİ\ÙYH™[Y[X™\ˆÈ]]X›Tİ]SÙŠ˜[ÙJHBˆ˜[Ú\HH›İ[™YÛÜ›™\”Ú\JØ\[İ[T˜Y]\Ë”[
Bˆ›Ş
ˆ[ÙYšY\ˆH[ÙYšY\‚ˆšZYÚ
™
Bˆ™›Øİ\ÓY
›Øİ\ÙYÛÜ›™\”˜Y]\ÈHØ\[İ[T˜Y]\Ë”[
Bˆœ™\ÜĞ›İ[˜ÙJ
Bˆ˜˜XÚÙÜ›İ[™
Yˆ
›Øİ\ÙY
HÛÛ˜ÛÜJ[HHŒYŠH[ÙHØ\™˜]KÚ\JBˆ˜›Ü™\ŠK™Yˆ
›Øİ\ÙY
HÛÛ[ÙH[™KÚ\JBˆ›Û‘›Øİ\ĞÚ[™ÙYÈ›Øİ\ÙYH]š\Ñ›Øİ\ÙYBˆ˜ÛXÚØX›HÈÛ˜XÚÊ
HBˆœY[™ÊÜš^›Û[HØ\[İ[TÜXÙK”Î
KˆÛÛ[[YÛ›Y[H[YÛ›Y[Ù[\‹ˆ
HÂˆ^
ˆ^H¶,v+6b6.H‹ˆÛÛÜˆHÛÙÚ]Kˆ›ÛÚ^™HHÙX\ÛÛ“›İTÚ^™Kˆ›ÛÙZYÚH›ÛÙZYÚ›ÛˆX^[™\ÈHKˆ
BˆBŸB‚‹ÊŠ‚ˆ
ˆ6)öa6`v)ö,v`ˆ6*6)v-6)ö,v*H6`vbˆ6b6+v+ö*H6av.v,¶b6a6*Hˆ
JÌŒˆ8 )ˆJÌŒJH8 %6`vbˆ6b6)ö+6aö*H6.v,v*6b¶*H6)öa6`šYBˆ
ˆ6*6b¶`¶a6*6av`ö)öaˆ6)öa6`0ªÊğ®ö#6b6)öa6.v,¶a6+öaÈ6*6b¶+¶a6bˆ6)öa6,v`¶aH6b¶*¶.v,v-ˆ6*6*¶,v*¶b¶*ˆ6)öa6-v+vb¶+K‚ˆ
‹Âœš]˜]H[ˆY™•^
˜[YNˆ[ÊNˆİš[™ÏÈHÚ[ˆÂˆ˜[YHOH[Oˆ[ˆ˜[YHˆOˆ—LŒŠÉ˜[YWLŒH‚ˆ˜[YHOˆ—LŒ‰˜[YWLŒH‚ˆ[ÙHOˆŒ‚ŸB