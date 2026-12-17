package com.saqoula.tv.ui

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
import androidx.tv.material3.Text
import com.saqoula.tv.data.AudioKind
import com.saqoula.tv.data.AudioPlayback
import com.saqoula.tv.data.AudioTrack
import com.saqoula.tv.data.Ebtihal
import com.saqoula.tv.data.EbtihalatRepository

/**
 * 0.60.0 — شاشة «الابتهالات» بنفس الهيكل الموحّد.
 *
 * 0.67.0 — من الحافة للحافة (هامش 8dp أفقي وبلا حشو رأسي)، تنقل + فلاتر في سطر
 * واحد ([FaithTabStrip])، أول صف ملزوق تحت التبويبات، والقايمة weight(1f)
 * بصفوف 44dp وخط 15sp.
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
    var filter by remember { mutableStateOf(0) }

    val reciters = remember(tracks) {
        tracks.map { it.reciter }.distinct().filter { it.isNotBlank() }
    }
    val filters = remember(reciters) { listOf("الكل") + reciters }
    val shown: List<Ebtihal> = remember(tracks, filter) {
        val name = reciters.getOrNull(filter - 1)
        if (name == null) tracks else tracks.filter { it.reciter == name }
    }

    // 0.64.0: قايمة الشاشة كلها في المشغّل المشترك.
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

    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = FAITH_SIDE_PAD_DP.dp),
        ) {
            FaithHeader(
                title = "الابتهالات",
                subtitle = "${tracks.size} ابتهال • ${reciters.size} مبتهل",
                onBack = onBack,
            )

            FaithTabStrip(
                current = "ebtihalat",
                onOpen = onOpenRoute,
                filters = filters,
                selected = filter.coerceIn(0, (filters.size - 1).coerceAtLeast(0)),
                onSelect = { filter = it },
            )

            if (shown.isEmpty()) {
                TvEmptyState(
                    icon = "🎧",
                    title = "مفيش ابتهالات لسه",
                    hint = "ملف الابتهالات مش مقروء في النسخة دي — حاول تاني، ولو فضل فاضي حمّل النسخة من جديد.",
                    actionLabel = "حاول تاني",
                    onAction = { attempt += 1 },
                    tech = "assets/ebtihalat • 0 ابتهال",
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(top = 0.dp, bottom = 2.dp),
                ) {
                    itemsIndexed(items = shown) { index, track ->
                        val playing = AudioPlayback.isPlaying(track.url)
                        FaithRow(
                            index = index,
                            badge = track.title.take(1),
                            title = track.title,
                            hint = track.kind,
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
            FaithStatus(text = "${shown.size} ابتهال • أرشيف archive.org")
        }
    }
}
