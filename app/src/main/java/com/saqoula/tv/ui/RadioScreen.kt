package com.saqoula.tv.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.draw.clipToBounds

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.saqoula.tv.data.AudioKind
import com.saqoula.tv.data.AudioPlayback
import com.saqoula.tv.data.AudioTrack
import com.saqoula.tv.data.QuranRepository
import com.saqoula.tv.data.RadioStation
import com.saqoula.tv.net.RemoteData

/**
 * 0.90.8 — شاشة «الإذاعات»: إذاعات بس (163 إذاعة) من غير أي تابات مختلطة —
 * مفيش تنقّل لشاشات تانية ولا تبويب «الكل»؛ اللي عايز القرّاء أو الابتهالات
 * يروح لهم من الدرج.
 *   • هيدر 38dp مضغوط وثابت فوق (مش بيتسحب مع القايمة).
 *   • خانة بحث بالاسم (عربي/إنجليزي) تحت الهيدر بتفلتر القايمة فورًا.
 *   • القايمة weight(1f) مقصوصة تحت الهيدر، والشريط الصوتي 56dp ثابت تحت
 *     من غير ما يغطي آخر صف.
 */
@Composable
fun RadioScreen(
    onBack: () -> Unit,
    onOpenQuran: () -> Unit = {},
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var radios by remember { mutableStateOf(QuranRepository.radiosFromAsset(context)) }
    var loading by remember { mutableStateOf(radios.isEmpty()) }
    var attempt by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(attempt) {
        if (radios.isNotEmpty() && attempt == 0) return@LaunchedEffect
        loading = true
        val fresh = RemoteData.radios()
        if (!fresh.isNullOrEmpty()) radios = fresh
        loading = false
    }

    val shown = remember(radios, query) {
        radios.filter { faithNameMatches(it.name, query) }
    }

    // 0.64.0: القايمة الظاهرة في المشغّل المشترك — الضغطة على أي صف بتشغّله
    // و«التالي/السابق» في الشريط بيمشوا في نفس القايمة.
    val queue = remember(shown) {
        shown.map { radio: RadioStation ->
            AudioTrack(
                key = radio.url,
                title = radio.name,
                subtitle = "إذاعة • بث مباشر",
                url = radio.url,
                kind = AudioKind.RADIO,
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
                title = "الإذاعات",
                subtitle = "${radios.size} إذاعة",
                onBack = onBack,
            )
            }

            FaithSearchField(
                query = query,
                placeholder = "ابحث باسم الإذاعة (عربي أو إنجليزي)",
                onQuery = { query = it },
            )

            when {
                loading && radios.isEmpty() -> TvLoadingState(
                    label = "بنجيب الإذاعات…",
                    rows = 7,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )

                radios.isEmpty() -> TvErrorState(
                    title = "قايمة الإذاعات مش واصلة",
                    message = FriendlyError.noConnection(),
                    tech = "radios.json • محاولة $attempt",
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    onRetry = { attempt += 1 },
                )

                shown.isEmpty() -> TvEmptyState(
                    icon = "🔍",
                    title = "مفيش إذاعة بالاسم ده",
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
                    itemsIndexed(items = shown) { index, radio ->
                        val playing = AudioPlayback.isPlaying(radio.url)
                        FaithRow(
                            index = index,
                            badge = radio.name.take(1),
                            title = radio.name,
                            hint = "إذاعة",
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

            AudioBar()
            FaithStatus(
                text = buildString {
                    if (query.isNotBlank()) append("${shown.size} من ${radios.size} إذاعة")
                    else append("${radios.size} إذاعة")
                    if (loading) append(" • بنحدّث…")
                },
            )
        }
    }
}
