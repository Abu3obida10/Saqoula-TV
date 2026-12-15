package com.saqoula.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.audio.SaqoulaAudio
import com.saqoula.tv.data.AudioPlayback
import com.saqoula.tv.data.AudioTrack
import com.saqoula.tv.data.Ebtihal
import com.saqoula.tv.data.EbtihalatRepository
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType

/**
 * 0.60.0 — شاشة «الابتهالات» (رندر ebtihalat-v1) بنفس الهيكل الموحّد:
 * هيدر 46dp + فلاتر 30dp (المبتهلين) + صفوف 34dp + كارت «شغال دلوقتي».
 *
 * الابتهالات مضمّنة في assets فالشاشة بتشتغل من غير إنترنت أول مرة.
 *
 * 0.64.0: الصفوف بتشغّل في المشغّل المشترك (قايمة الشاشة كلها)، والصوت بيكمل
 * لما تتنقل، والتحكم في AudioBar.
 */
@Composable
fun EbtihalatScreen(
    onBack: () -> Unit,
    onOpenRoute: (String) -> Unit = {},
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val tracks = remember { EbtihalatRepository.fromAsset(context) }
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
            )
        }
    }

    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
        ) {
            FaithHeader(
                title = "الابتهالات",
                subtitle = "${tracks.size} ابتهال • ${reciters.size} مبتهل",
                onBack = onBack,
            )

            FaithNavBar(current = "ebtihalat", onOpen = onOpenRoute)

            FaithChips(
                items = filters,
                selected = filter.coerceIn(0, (filters.size - 1).coerceAtLeast(0)),
                onSelect = { filter = it },
            )

            Spacer(Modifier.height(SaqoulaSpace.S8))

            if (shown.isEmpty()) {
                ErrorPanelState(
                    title = "الابتهالات مش موجودة",
                    message = "ملف الابتهالات مش مقروء في النسخة دي — جرّب تحديث التطبيق.",
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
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
                            onPlay = { AudioPlayback.playList(queue, index) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(SaqoulaSpace.S8))
            AudioBar()
            FaithStatus(text = "${shown.size} ابتهال • أرشيف archive.org")
        }
    }
}
