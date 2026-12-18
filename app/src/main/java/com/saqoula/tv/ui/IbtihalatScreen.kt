package com.saqoula.tv.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.AudioKind
import com.saqoula.tv.data.AudioPlayback
import com.saqoula.tv.data.AudioTrack
import com.saqoula.tv.data.IbtihalTrack
import com.saqoula.tv.data.IbtihalatRepository
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * 0.90.8 — شاشة «الابتهالات»: ابتهالات بس من غير تابات مختلطة ولا تبويب «الكل».
 *   • هيدر 38dp مضغوط ثابت فوق (مش بيتسحب مع القايمة).
 *   • خانة بحث بالاسم (عربي/إنجليزي) تحت الهيدر بتفلتر كل الابتهالات فورًا.
 *   • قايمة المنشدين (نفس النوع) بتظهر بس لما البحث فاضي.
 *   • القايمة weight(1f) والشريط الصوتي 56dp ثابت تحت من غير ما يغطي آخر صف.
 */
@Composable
fun IbtihalatScreen(onBack: () -> Unit) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val sheikhs = remember { IbtihalatRepository.sheikhs(context) }
    var activeIndex by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    val total = remember(sheikhs) { sheikhs.sumOf { it.tracks.size } }
    val trimmedQuery = query.trim()
    val active = sheikhs.getOrNull(activeIndex)

    // نتايج البحث عبر كل المنشدين، والافتراضي قايمة المنشد المختار.
    val visible: List<Pair<String, IbtihalTrack>> = remember(sheikhs, activeIndex, trimmedQuery) {
        if (trimmedQuery.isNotEmpty()) {
            sheikhs.flatMap { sheikh ->
                sheikh.tracks
                    .filter { track ->
                        faithNameMatches(track.title, trimmedQuery) ||
                            faithNameMatches(sheikh.name, trimmedQuery)
                    }
                    .map { track -> sheikh.name to track }
            }
        } else {
            val current = sheikhs.getOrNull(activeIndex)
            if (current == null) emptyList()
            else current.tracks.map { track -> current.name to track }
        }
    }

    // 0.64.0: القايمة الظاهرة في المشغّل المشترك.
    val queue = remember(visible) {
        visible.map { entry ->
            val owner = entry.first
            val track = entry.second
            AudioTrack(
                key = track.url,
                title = track.title,
                subtitle = owner,
                url = track.url,
                kind = AudioKind.EBTH,
            )
        }
    }

    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = FAITH_SIDE_PAD_DP.dp),
        ) {
            CollapsibleBand(listState = listState) {
            FaithHeader(
                title = "الابتهالات",
                subtitle = if (total == 0) {
                    "مفيش ابتهالات محفوظة"
                } else {
                    "$total ابتهال • ${sheikhs.size} منشدين"
                },
                onBack = onBack,
            )
            }

            FaithSearchField(
                query = query,
                placeholder = "ابحث باسم الابتهال أو المنشد (عربي أو إنجليزي)",
                onQuery = { query = it },
            )

            if (trimmedQuery.isEmpty() && sheikhs.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(FAITH_CHIP_DP.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    itemsIndexed(items = sheikhs) { index, sheikh ->
                        FaithChip(
                            label = sheikh.name,
                            selected = index == activeIndex,
                            onAction = { activeIndex = index },
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            when {
                active == null && sheikhs.isEmpty() -> TvErrorState(
                    title = "الابتهالات مش متاحة",
                    message = "ملف الابتهالات مش موجود في النسخة دي — جرّب تحديث التطبيق.",
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )

                visible.isEmpty() -> TvEmptyState(
                    icon = "🔍",
                    title = "مفيش ابتهال بالاسم ده",
                    hint = "جرّب اسم تاني، أو امسح البحث ترجع القايمة كلها.",
                    actionLabel = "امسح البحث",
                    onAction = { query = "" },
                    tech = "بحث: $query",
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )

                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(top = 0.dp, bottom = 4.dp),
                ) {
                    itemsIndexed(items = visible) { index, entry ->
                        val owner = entry.first
                        val track = entry.second
                        IbtihalRow(
                            index = index,
                            track = track,
                            hint = if (trimmedQuery.isNotEmpty()) owner else null,
                            onToggle = {
                                AudioPlayback.playList(queue, index)
                                AudioPlayback.requestOpenPlayer()
                            },
                        )
                    }
                }
            }

            Spacer(Modifier.height(2.dp))
            AudioBar()
            FaithStatus(
                text = when {
                    trimmedQuery.isNotEmpty() -> "${visible.size} نتيجة • بحث: $trimmedQuery"
                    active != null -> "${active.name} • ${active.tracks.size} ابتهال"
                    else -> "اختار ابتهال من القايمة"
                },
            )
        }
    }
}

@Composable
private fun IbtihalRow(
    index: Int,
    track: IbtihalTrack,
    hint: String? = null,
    onToggle: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val playing = AudioPlayback.isPlaying(track.url)
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(FAITH_ROW_DP.dp)
            .entranceStagger(index.coerceAtMost(6))
            .background(
                color = when {
                    playing -> Gold.copy(alpha = 0.14f)
                    focused -> CardNavyHigh
                    else -> CardNavy
                },
                shape = shape,
            )
            .border(if (playing || focused) 2.dp else 1.dp, if (playing || focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onToggle() }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (playing) {
            PulseDot(dotSize = 8.dp)
        }
        Text(
            text = track.title,
            color = if (playing) Gold else SoftWhite,
            fontSize = 15.sp,
            fontWeight = if (playing) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        val line = hint ?: track.note ?: trackLength(track.durationSeconds)
        if (line != null) {
            Text(
                text = line,
                color = Muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = if (playing) "شغال دلوقتي" else "▶",
            color = if (playing) Gold else Muted,
            fontSize = 12.sp,
            maxLines = 1,
        )
    }
}

/** طول الابتهال «6:14» — لو المصدر مبعتش طول، بيرجع null وبينكتب سطر الملاحظة بدله. */
private fun trackLength(seconds: Int?): String? {
    if (seconds == null || seconds <= 0) return null
    val minutes = seconds / 60
    val rest = seconds % 60
    return minutes.toString() + ":" + rest.toString().padStart(2, '0')
}
