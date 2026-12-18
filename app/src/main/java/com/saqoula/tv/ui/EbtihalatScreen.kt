package com.saqoula.tv.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.draw.clipToBounds

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.saqoula.tv.data.AudioKind
import com.saqoula.tv.data.AudioPlayback
import com.saqoula.tv.data.AudioTrack
import com.saqoula.tv.data.Ebtihal
import com.saqoula.tv.data.EbtihalatRepository

/**
 * 0.90.8 — شاشة «الابتهالات» (أرشيف archive.org): ابتهالات بس من غير تابات مختلطة
 * ولا تبويب «الكل»، مع بحث بالاسم (عربي/إنجليزي)، وهيدر 38dp ثابت مضغوط،
 * وشريط صوتي 56dp ثابت تحت من غير ما يغطي آخر صف.
 */
@Composable
fun EbtihalatScreen(
    onBack: () -> Unit,
    onOpenRoute: (String) -> Unit = {},
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var attempt by remember { mutableStateOf(0) }
    val tracks = remember(attempt) { EbtihalatRepository.fromAsset(context) }
    var query by remember { mutableStateOf("") }

    val shown: List<Ebtihal> = remember(tracks, query) {
        tracks.filter {
            faithNameMatches(it.title, query) || faithNameMatches(it.reciter, query)
        }
    }

    // 0.64.0: القايمة الظاهرة في المشغّل المشترك.
    val queue = remember(shown) {
        shown.map { track ->
            AudioTrack(
                key = track.url,
                title = track.title,
                subtitle = track.reciter,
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
                subtitle = "${tracks.size} ابتهال",
                onBack = onBack,
            )
            }

            FaithSearchField(
                query = query,
                placeholder = "ابحث باسم الابتهال أو المنشد (عربي أو إنجليزي)",
                onQuery = { query = it },
            )

            when {
                tracks.isEmpty() -> TvEmptyState(
                    icon = "🎧",
                    title = "مفيش ابتهالات لسه",
                    hint = "ملف الابتهالات مش مقروء في النسخة دي — حاول تاني، ولو فضل فاضي حمّل النسخة من جديد.",
                    actionLabel = "حاول تاني",
                    onAction = { attempt += 1 },
                    tech = "assets/ebtihalat • 0 ابتهال",
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )

                shown.isEmpty() -> TvEmptyState(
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
                    itemsIndexed(items = shown) { index, track ->
                        val playing = AudioPlayback.isPlaying(track.url)
                        FaithRow(
                            index = index,
                            badge = track.title.take(1),
                            title = track.title,
                            hint = track.reciter,
                            trailing = if (playing) "شغال دلوقتي" else faithClock(track.seconds),
                            playing = playing,
                            onPlay = {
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
                text = if (query.isNotBlank()) {
                    "${shown.size} من ${tracks.size} ابتهال"
                } else {
                    "${tracks.size} ابتهال • أرشيف archive.org"
                },
            )
        }
    }
}
