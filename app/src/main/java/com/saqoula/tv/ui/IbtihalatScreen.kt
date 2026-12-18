package com.saqoula.tv.ui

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
 * 0.60.0 — شاشة «الابتهالات» المستقلة.
 *
 * 0.67.0 — من الحافة للحافة: هامش أفقي 8dp وبلا حشو رأسي، والهيدر والمنشدين
 * في سطر واحد (المنشدين بيمشوا أفقيًا)، والقايمة weight(1f) بصفوف 44dp
 * وخط 15sp ووصف 12sp.
 */
@Composable
fun IbtihalatScreen(onBack: () -> Unit) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val sheikhs = remember { IbtihalatRepository.sheikhs(context) }
    var activeIndex by remember { mutableStateOf(0) }
    val total = remember(sheikhs) { sheikhs.sumOf { it.tracks.size } }
    val active = sheikhs.getOrNull(activeIndex)

    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = FAITH_SIDE_PAD_DP.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(FAITH_HEADER_DP.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "الابتهالات",
                        color = Gold,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    AutoSizeText(
                        text = if (total == 0) {
                            "مفيش ابتهالات محفوظة"
                        } else {
                            "$total ابتهال • ${sheikhs.size} منشدين"
                        },
                        color = Muted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FaithBackButton(onBack = onBack)
            }

            // المنشدين في سطر واحد بيمشي أفقيًا — مفيش سطر تبويبات تاني.
            if (sheikhs.isNotEmpty()) {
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

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(CardNavy, RoundedCornerShape(SaqoulaRadius.S))
                    .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.S))
                    .padding(6.dp),
            ) {
                if (active == null) {
                    ErrorPanelState(
                        title = "الابتهالات مش متاحة",
                        message = "ملف الابتهالات مش موجود في النسخة دي — جرّب تحديث التطبيق.",
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                } else {
                    // 0.64.0: قايمة المنشد كلها في المشغّل المشترك.
                    val queue = remember(active) {
                        active.tracks.map { track ->
                            AudioTrack(
                                key = track.url,
                                title = track.title,
                                subtitle = active.name,
                                url = track.url,
                                kind = AudioKind.EBTH,
                            )
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        contentPadding = PaddingValues(vertical = 2.dp),
                    ) {
                        itemsIndexed(items = active.tracks) { index, track ->
                            IbtihalRow(
                                index = index,
                                track = track,
                                onToggle = {
                                    AudioPlayback.playList(queue, index)
                                    AudioPlayback.requestOpenPlayer()
                                },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(2.dp))
            AudioBar()
            FaithStatus(text = active?.name?.let { "$it • ${active.tracks.size} ابتهال" } ?: "اختار ابتهال من القايمة")
        }
    }
}

@Composable
private fun IbtihalRow(
    index: Int,
    track: IbtihalTrack,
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
        AutoSizeText(
            text = track.title,
            color = if (playing) Gold else SoftWhite,
            fontSize = 15.sp,
            fontWeight = if (playing) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        val line = track.note ?: trackLength(track.durationSeconds)
        if (line != null) {
            AutoSizeText(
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
