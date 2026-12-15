package com.saqoula.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.audio.SaqoulaAudio
import com.saqoula.tv.data.MatchExtrasRepository
import com.saqoula.tv.data.WaazLecture
import com.saqoula.tv.data.WaazScholar
import com.saqoula.tv.net.NetGate
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * 0.58.0 — «الوعظ»: 3 شيوخ (كشك / الحويني / حسان) ومحاضراتهم (~1605 محاضرة) من
 * waaz.json اللي بيسحبه scripts/collect_worker.py من وركر صاحب المشروع.
 *
 * الشاشة نفس شكل «الإذاعات» بالحرف: هيدر فيه «رجوع» وشرائح الشيوخ، وقايمة
 * بتسكرول مع الفوكس، وشريط اللي بيشتغل دلوقتي تحت. التشغيل بالمشغل الموجود
 * (SaqoulaAudio) — مفيش مشغل جديد ولا مكتبة جديدة.
 *
 * الشاشة مش بتعمل BackHandler لوحدها: اللي بيناديها (RadioScreen) هو المسؤول
 * عن زرار الرجوع عشان مايبقاش فيه اتنين بيتنافسوا على الريديكت.
 */
@Composable
fun WaazContent(onBack: () -> Unit) {
    var scholars by remember { mutableStateOf<List<WaazScholar>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableStateOf(0) }
    var activeIndex by remember { mutableStateOf(0) }

    LaunchedEffect(attempt) {
        loading = true
        val fresh = RemoteData.waaz()
        if (!fresh.isNullOrEmpty()) {
            scholars = fresh
            if (activeIndex >= fresh.size) activeIndex = 0
        }
        loading = false
    }

    DisposableEffect(Unit) {
        onDispose { SaqoulaAudio.stop() }
    }

    val active = scholars.getOrNull(activeIndex)
    val total = scholars.sumOf { it.lectures.size }

    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
                ) {
                    ChipButton(label = "رجوع", onAction = onBack)
                    Column {
                        Text(
                            text = "الوعظ",
                            color = Gold,
                            fontSize = SaqoulaType.title,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (scholars.isEmpty()) {
                                "محاضرات الشيوخ"
                            } else {
                                "$total محاضرة ل${scholars.size} شيوخ"
                            },
                            color = Muted,
                            fontSize = SaqoulaType.caption,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
                    scholars.forEachIndexed { index, scholar ->
                        ChipButton(
                            label = shortScholarName(scholar.name),
                            selected = index == activeIndex,
                            onAction = { activeIndex = index },
                        )
                    }
                }
            }

            Spacer(Modifier.height(SaqoulaSpace.S12))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
                    .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
                    .padding(SaqoulaSpace.S12),
            ) {
                when {
                    loading && scholars.isEmpty() -> Text(
                        text = "بنجيب المحاضرات…",
                        color = Muted,
                        fontSize = SaqoulaType.body,
                    )

                    active == null -> ErrorPanelState(
                        title = "قايمة المحاضرات مش واصلة",
                        message = FriendlyError.noConnection(),
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        onRetry = { attempt += 1 },
                    )

                    else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4)) {
                        item(key = "scholar") {
                            Text(
                                text = active.name + " • " + active.lectures.size + " محاضرة",
                                color = Gold,
                                fontSize = SaqoulaType.caption,
                                maxLines = 1,
                            )
                        }
                        itemsIndexed(items = active.lectures) { index, lecture ->
                            WaazLectureRow(
                                index = index,
                                lecture = lecture,
                                playing = SaqoulaAudio.isPlaying(lecture.url),
                                onToggle = {
                                    SaqoulaAudio.toggle(
                                        key = lecture.url,
                                        title = lecture.title,
                                        subtitle = active.name,
                                        url = lecture.url,
                                    )
                                },
                            )
                        }
                    }
                }
            }

            if (SaqoulaAudio.state != null) {
                Spacer(Modifier.height(SaqoulaSpace.S8))
                NowPlayingBar()
            }
        }
    }
}

/** «الشيخ عبد الحميد كشك» ← «كشك» — اسم مختصر للشريحة. */
private fun shortScholarName(name: String): String {
    val parts = name.trim().split(' ').filter { it.isNotBlank() }
    if (parts.size <= 2) return name.trim()
    return parts.takeLast(2).joinToString(" ")
}

@Composable
private fun WaazLectureRow(
    index: Int,
    lecture: WaazLecture,
    playing: Boolean,
    onToggle: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .entranceStagger(index.coerceAtMost(6))
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .background(
                color = when {
                    playing -> Gold.copy(alpha = 0.14f)
                    focused -> CardNavyHigh
                    else -> CardNavy
                },
                shape = shape,
            )
            .border(1.dp, if (playing || focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onToggle() }
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
    ) {
        if (playing) {
            PulseDot(dotSize = 8.dp)
        }
        Text(
            text = lecture.title,
            color = if (playing) Gold else SoftWhite,
            fontSize = SaqoulaType.body,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        lecture.durationLabel?.let { duration ->
            Text(
                text = duration,
                color = Muted,
                fontSize = SaqoulaType.caption,
                maxLines = 1,
            )
        }
        Text(
            text = if (playing) "بيشتغل" else "اضغط للتشغيل",
            color = if (playing) Gold else Muted,
            fontSize = SaqoulaType.caption,
            maxLines = 1,
        )
    }
}
