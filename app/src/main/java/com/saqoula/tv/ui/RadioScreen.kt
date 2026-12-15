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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.audio.SaqoulaAudio
import com.saqoula.tv.data.AudioPlayback
import com.saqoula.tv.data.AudioTrack
import com.saqoula.tv.data.QuranRepository
import com.saqoula.tv.data.RadioStation
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType

/**
 * 0.60.0 — شاشة «الإذاعات» بالتصميم الموحّد (رندر radio-v1):
 * هيدر 46dp + شريط فلاتر 30dp + صفوف 34dp + كارت «شغال دلوقتي» + سطر حالة 11sp.
 *
 * القايمة بتيجي من assets الأول وبتتحدّث من radios.json على الشبكة، والفلاتر
 * بتقسّمها «كل الإذاعات» / «إذاعات» / «قرّاء».
 *
 * 0.60.0: الشاشات التلاتة التانية (الابتهالات / القرّاء / الوعظ) بتتفتح من هنا عن
 * طريق شريط التنقل — نفس الشكل الموحّد — وكده مفيش أي لمسة على MainActivity
 * (وكيل تاني شغال عليه). التوقيع القديم (onBack, onOpenQuran) زي ما هو.
 *
 * 0.64.0: كل صف بيشغّل في المشغّل المشترك مع قايمة الشاشة، والصوت بيكمل لما
 * تتنقل (مفيش stop في onDispose)، وبشريط التشغيل السفلي AudioBar.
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
                title = "الإذاعات",
                subtitle = "${radios.size} إذاعة",
                onBack = onBack,
            )

            FaithNavBar(current = "radio", onOpen = navigate)

            FaithChips(
                items = filters,
                selected = filter,
                onSelect = { filter = it },
            )

            Spacer(Modifier.height(SaqoulaSpace.S8))

            when {
                loading && radios.isEmpty() -> Text(
                    text = "بنجيب الإذاعات…",
                    color = Muted,
                    fontSize = SaqoulaType.body,
                )

                shown.isEmpty() -> ErrorPanelState(
                    title = "قايمة الإذاعات مش واصلة",
                    message = FriendlyError.noConnection(),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    onRetry = { attempt += 1 },
                )

                else -> LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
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
                            onPlay = { AudioPlayback.playList(queue, index) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(SaqoulaSpace.S8))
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
