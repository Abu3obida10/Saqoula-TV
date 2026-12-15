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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.audio.SaqoulaAudio
import com.saqoula.tv.data.AudioPlayback
import com.saqoula.tv.data.AudioTrack
import com.saqoula.tv.data.WaazLecture
import com.saqoula.tv.data.WaazScholar
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import java.util.Locale

/**
 * 0.60.0 — شاشة «الوعظ» بقت شاشة مستقلة بالتصميم الموحّد (رندر waaz-v1):
 * هيدر 46dp + شريط اختيار الشيخ 30dp + محاضرات في صفوف 34dp + كارت «شغال دلوقتي».
 *
 * المصدر waaz.json من وركر صاحب المشروع (3 شيوخ وحوالي 1605 محاضرة)، والتحميل
 * بيحصل أول ما الشاشة تفتح؛ الفلاتر هي أسماء الشيوخ نفسها.
 *
 * 0.64.0: كل محاضرة بتشغّل في المشغّل المشترك مع قايمة الشاشة، والصوت بيكمل
 * لما تتنقل، والتحكم (تشغيل/إيقاف • التالي • السرعة) في AudioBar تحت.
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

    // 0.64.0: قايمة المحاضرات اللي على الشاشة هي قايمة المشغّل المشترك.
    val queue = remember(shown, ownerOf) {
        shown.map { lecture ->
            AudioTrack(
                key = lecture.url,
                title = lecture.title,
                subtitle = ownerOf[lecture.url],
                url = lecture.url,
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
                title = "الوعظ",
                subtitle = if (scholars.isEmpty()) "محاضرات الشيوخ" else "${scholars.size} شيوخ • $total محاضرة",
                onBack = onBack,
            )

            FaithNavBar(current = "waaz", onOpen = onOpenRoute)

            FaithChips(
                items = filters,
                selected = filter.coerceIn(0, (filters.size - 1).coerceAtLeast(0)),
                onSelect = { filter = it },
            )

            Spacer(Modifier.height(SaqoulaSpace.S8))

            when {
                loading && shown.isEmpty() -> Text(
                    text = "بنجيب المحاضرات…",
                    color = Muted,
                    fontSize = SaqoulaType.body,
                )

                shown.isEmpty() -> ErrorPanelState(
                    title = "قايمة المحاضرات مش واصلة",
                    message = FriendlyError.noConnection(),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    onRetry = { attempt += 1 },
                )

                else -> LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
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
                            onPlay = { AudioPlayback.playList(queue, index) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(SaqoulaSpace.S8))
            AudioBar()
            FaithStatus(
                text = buildString {
                    append(String.format(Locale.US, "%,d", shown.size))
                    append(" محاضرة")
                    if (loading) append(" • بنحدّث…")
                },
            )
        }
    }
}

/** «الشيخ سيد النقشبندي» ← «سيد النقشبندي» (آخر كلمتين) عشان الفلتر يبقى قصير. */
internal fun shortScholarName(name: String): String {
    val parts = name.trim().split(' ').filter { it.isNotBlank() }
    if (parts.size <= 2) return name.trim()
    return parts.takeLast(2).joinToString(" ")
}
