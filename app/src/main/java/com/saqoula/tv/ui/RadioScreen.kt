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
import androidx.compose.runtime.LaunchedEffect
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
import com.saqoula.tv.data.QuranRepository
import com.saqoula.tv.data.RadioStation
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaType

/**
 * 0.60.0 — شاشة «الإذاعات» بالتصميم الموحّد (رندر radio-v1).
 *
 * 0.67.0 — على ملاحظات صاحب المشروع على الشاشة نفسها:
 *   • الجذر fillMaxSize وبلا حشو رأسي، والهامش الأفقي 8dp بس (كان 24dp).
 *   • التنقل والفلاتر في سطر واحد ([FaithTabStrip]) — مفيش سطر تبويبات تاني.
 *   • أول صف ملزوق في التبويبات (مفيش Spacer قبل القايمة).
 *   • القايمة weight(1f) = باقي الشاشة كلها، والصفوف 44dp بخط 15sp.
 */
@Composable
fun RadioScreen(
    onBack: () -> Unit,
    onOpenQuran: () -> Unit = {},
) {
    var section by remember { mutableStateOf<String?>(null) }

    val navigate: (String) -> Unit = { route ->
        when (route) {
            "quran" -> onOpenQuran()
            "radio" -> section = null
            "ebtihalat", "reciters", "waaz" -> section = route
            else -> Unit
        }
    }

    val hosted = section
    if (hosted != null) {
        when (hosted) {
            "ebtihalat" -> EbtihalatScreen(onBack = { section = null }, onOpenRoute = navigate)
            "reciters" -> RecitersScreen(onBack = { section = null }, onOpenRoute = navigate)
            else -> WaazScreen(onBack = { section = null }, onOpenRoute = navigate)
        }
        return
    }

    BackHandler { onBack() }

    val context = LocalContext.current
    var radios by remember { mutableStateOf(QuranRepository.radiosFromAsset(context)) }
    var loading by remember { mutableStateOf(radios.isEmpty()) }
    var attempt by remember { mutableStateOf(0) }
    var filter by remember { mutableStateOf(0) }

    LaunchedEffect(attempt) {
        if (radios.isNotEmpty() && attempt == 0) return@LaunchedEffect
        loading = true
        val fresh = RemoteData.radios()
        if (!fresh.isNullOrEmpty()) radios = fresh
        loading = false
    }

    val filters = listOf("الكل", "إذاعات", "قرّاء")
    val shown = remember(radios, filter) {
        when (filter) {
            1 -> radios.filter { it.name.contains("إذاعة") }
            2 -> radios.filterNot { it.name.contains("إذاعة") }
            else -> radios
        }
    }

    // 0.64.0: قايمة الشاشة كلها في المشغّل المشترك — الضغطة على أي صف بتشغّله
    // و«التالي/السابق» في الشريط بيمشوا في نفس القايمة.
    val queue = remember(shown) {
        shown.map { radio: RadioStation ->
            AudioTrack(
                key = radio.url,
                title = radio.name,
                subtitle = if (radio.name.contains("إذاعة")) "إذاعة • بث مباشر" else "قارئ • بث مباشر",
                url = radio.url,
                kind = AudioKind.RADIO,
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
                title = "الإذاعات",
                subtitle = "${radios.size} إذاعة",
                onBack = onBack,
            )

            // 0.67.0: التنقل بين شاشات الدين + فلاتر الشاشة في سطر واحد بس.
            FaithTabStrip(
                current = "radio",
                onOpen = navigate,
                filters = filters,
                selected = filter,
                onSelect = { filter = it },
            )

            when {
                loading && radios.isEmpty() -> TvLoadingState(
                    label = "بنجيب الإذاعات…",
                    rows = 7,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )

                shown.isEmpty() -> TvErrorState(
                    title = "قايمة الإذاعات مش واصلة",
                    message = FriendlyError.noConnection(),
                    tech = "radios.json • محاولة $attempt",
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    onRetry = { attempt += 1 },
                )

                else -> LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(top = 0.dp, bottom = 2.dp),
                ) {
                    itemsIndexed(items = shown) { index, radio ->
                        val playing = AudioPlayback.isPlaying(radio.url)
                        FaithRow(
                            index = index,
                            badge = radio.name.take(1),
                            title = radio.name,
                            hint = if (radio.name.contains("إذاعة")) "إذاعة" else "قارئ",
                            trailing = if (playing) "شغال دلوقتي" else null,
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
                    append("${shown.size} إذاعة • ${radios.size} في القايمة")
                    if (loading) append(" • بنحدّث…")
                },
            )
        }
    }
}
