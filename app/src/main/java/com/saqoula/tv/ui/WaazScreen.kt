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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.data.AudioKind
import com.saqoula.tv.data.AudioPlayback
import com.saqoula.tv.data.AudioTrack
import com.saqoula.tv.data.WaazLecture
import com.saqoula.tv.data.WaazScholar
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaType
import java.util.Locale

/**
 * 0.60.0 — شاشة «الإنشاء والابتهالات» بقت شاشة مستقلة بالتصميم الموحّد (رندر waaz-v1).
 *
 * 0.67.0 — نفس قاعدة الشاشات: من الحافة للحافة (هامش افقي 8dp وبلا حشو رأسي)،
 * تنقل + فلاتر في سطر واحد ([FaithTabStrip])، وأول صف ملزوق تحت التبويبات،
 * والقايمة weight(1f) بصفوف 44dp وخط 15sp.
 */
@Composable
fun WaazScreen(
    onBack: () -> Unit,
    onOpenRoute: (String) -> Unit = {},
) {
    BackHandler { onBack() }

    var scholars by remember { mutableStateOf<List<WaazScholar>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableStateOf(0) }
    var filter by remember { mutableStateOf(0) }

    LaunchedEffect(attempt) {
        loading = true
        val fresh = RemoteData.waaz()
        if (!fresh.isNullOrEmpty()) {
            scholars = fresh
            if (filter >= fresh.size) filter = 0
        }
        loading = false
    }

    val total = scholars.sumOf { it.lectures.size }
    val filters = remember(scholars) {
        listOf("الكل") + scholars.map { shortScholarName(it.name) }
    }
    val shown: List<WaazLecture> = remember(scholars, filter) {
        scholars.getOrNull(filter - 1)?.lectures ?: scholars.flatMap { it.lectures }
    }
    val ownerOf: Map<String, String> = remember(scholars) {
        val map = HashMap<String, String>()
        scholars.forEach { scholar ->
            scholar.lectures.forEach { lecture -> map[lecture.url] = scholar.name }
        }
        map
    }

    // 0.64.0: قايمة التواشيح اللي على الشاشة هي قايمة المشغّل المشترك.
    val queue = remember(shown, ownerOf) {
        shown.map { lecture ->
            AudioTrack(
                key = lecture.url,
                title = lecture.title,
                subtitle = ownerOf[lecture.url],
                url = lecture.url,
                kind = AudioKind.WAAZ,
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
                title = "الإنشاء والابتهالات",
                subtitle = if (scholars.isEmpty()) "تواشيح وإنشاد" else "$total توشيح وإنشاد",
                onBack = onBack,
            )
            }

            FaithTabStrip(
                current = "waaz",
                onOpen = onOpenRoute,
                filters = filters,
                selected = filter.coerceIn(0, (filters.size - 1).coerceAtLeast(0)),
                onSelect = { filter = it },
            )

            when {
                loading && shown.isEmpty() -> Text(
                    text = "بنجيب التواشيح…",
                    color = Muted,
                    fontSize = SaqoulaType.body,
                )

                shown.isEmpty() -> ErrorPanelState(
                    title = "قايمة التواشيح مش واصلة",
                    message = FriendlyError.noConnection(),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    onRetry = { attempt += 1 },
                )

                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(top = 0.dp, bottom = 2.dp),
                ) {
                    itemsIndexed(items = shown) { index, lecture ->
                        val playing = AudioPlayback.isPlaying(lecture.url)
                        FaithRow(
                            index = index,
                            badge = shortScholarName(ownerOf[lecture.url].orEmpty()).take(1),
                            title = lecture.title,
                            hint = ownerOf[lecture.url],
                            trailing = if (playing) "شغال دلوقتي" else lecture.durationLabel,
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
                text = buildString {
                    append(String.format(Locale.US, "%,d", shown.size))
                    append(" توشيح وإنشاد")
                    if (loading) append(" • بنحدّث…")
                },
            )
        }
    }
}

/** «المنشد سيد النقشبندي» ← «سيد النقشبندي» (آخر كلمتين) عشان الفلتر يبقى قصير. */
internal fun shortScholarName(name: String): String {
    val parts = name.trim().split(' ').filter { it.isNotBlank() }
    if (parts.size <= 2) return name.trim()
    return parts.takeLast(2).joinToString(" ")
}
