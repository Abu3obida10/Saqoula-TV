package com.saqoula.tv.ui

import com.saqoula.tv.ui.theme.DeepNavy

import androidx.compose.ui.draw.clipToBounds

import androidx.compose.ui.zIndex

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.AthkarGroup
import com.saqoula.tv.data.AthkarLine
import com.saqoula.tv.data.QuranRepository
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SoftWhite
import com.saqoula.tv.ui.theme.Success

/**
 * شاشة «الأذكار»: أذكار الصباح والمساء وأذكار النوم بنصها الكامل.
 *
 * 0.67.0 — من الحافة للحافة (هامش 8dp أفقي وبلا حشو رأسي)، والتبويبات
 * (المجموعات + تصفير العدادات) في سطر واحد بيمشي أفقيًا، والقايمة weight(1f)
 * بنص 15sp وعدّاد 12sp.
 */
@Composable
fun AthkarScreen(onBack: () -> Unit) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var attempt by remember { mutableStateOf(0) }
    val groups = remember(attempt) { QuranRepository.athkar(context) }
    var selected by remember { mutableStateOf(0) }
    val counters = remember { mutableStateMapOf<String, Int>() }
    val group: AthkarGroup? = groups.getOrNull(selected) ?: groups.firstOrNull()

    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = FAITH_SIDE_PAD_DP.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(FAITH_HEADER_DP.dp)
                    .zIndex(1f)
                    .clipToBounds()
                    .background(DeepNavy),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "الأذكار",
                        color = Gold,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    Text(
                        text = "حصن المسلم • ${group?.lines?.size ?: 0} ذكر",
                        color = Muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FaithBackButton(onBack = onBack)
            }

            // 0.67.0: المجموعات + تصفير العدادات في سطر واحد بس.
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(FAITH_CHIP_DP.dp)
                    .zIndex(1f)
                    .clipToBounds()
                    .background(DeepNavy),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                itemsIndexed(items = groups) { index, item ->
                    FaithChip(
                        label = item.title,
                        selected = index == selected,
                        onAction = { selected = index },
                    )
                }
                item {
                    FaithChip(
                        label = "تصفير العدادات",
                        selected = false,
                        onAction = { counters.clear() },
                    )
                }
            }

            if (group == null) {
                TvEmptyState(
                    icon = "📿",
                    title = "مفيش أذكار لسه",
                    hint = "ملف الأذكار مش مقروء دلوقتي — جرّب تحدّث أو حاول تاني.",
                    actionLabel = "حاول تاني",
                    onAction = { attempt += 1 },
                    tech = "assets/athkar • 0 ذكر",
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(top = 0.dp, bottom = 2.dp),
                ) {
                    itemsIndexed(items = group.lines) { index, line ->
                        val key = "$selected|$index"
                        val done = counters[key] ?: 0
                        AthkarCard(
                            index = index,
                            line = line,
                            count = done,
                            onTap = {
                                val next = done + 1
                                counters[key] = if (next > line.repeat) 0 else next
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AthkarCard(
    index: Int,
    line: AthkarLine,
    count: Int,
    onTap: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    val finished = count >= line.repeat
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .entranceStagger(index.coerceAtMost(6))
            .background(
                color = when {
                    finished -> CardNavy.copy(alpha = 0.55f)
                    focused -> CardNavyHigh
                    else -> CardNavy
                },
                shape = shape,
            )
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onTap() }
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
    ) {
        Column(
            modifier = Modifier.width(72.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "${index + 1}",
                color = Gold,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = when {
                    finished -> "تمّ"
                    line.repeat > 1 -> "${line.repeat - count}×"
                    else -> "×1"
                },
                color = if (finished) Success else Muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            text = line.text,
            color = if (finished) Muted else SoftWhite,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            modifier = Modifier.weight(1f),
        )
    }
}
