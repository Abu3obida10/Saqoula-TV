package com.saqoula.tv.ui

import androidx.activity.compose.BackHandler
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
import androidx.tv.material3.Text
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
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * 0.60.0 — شاشة «الابتهالات» المستقلة: زرار في صف التطبيقات في الرئيسية بيفتحها.
 *
 * نفس شكل «الإذاعات» بالحرف (هيدر + شرائح للمنشدين + قايمة بتسكرول + شريط اللي
 * بيشتغل دلوقتي).
 *
 * 0.64.0: بقت على المشغّل المشترك AudioPlayback (نفس مشغّل القرّاء والإذاعات
 * والوعظ) مع قايمة المنشد اللي على الشاشة، والصوت بيكمل مع التنقل، والتحكم في
 * شريط التشغيل السفلي AudioBar. مفيش مشغل جديد ولا مكتبة جديدة.
 *
 * البيانات من assets/ibtihalat.json (IbtihalatRepository) — قراءة آمنة، ولو الملف
 * مش موجود بتظهر لوحة خطأ عربية بدل شاشة فاضية.
 */
@Composable
fun IbtihalatScreen(onBack: () -> Unit) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val sheikhs = remember { IbtihalatRepository.sheikhs(context) }
    var activeIndex by remember { mutableStateOf(0) }
    val total = remember(sheikhs) { sheikhs.sumOf { it.tracks.size } }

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
                            text = "الابتهالات",
                            color = Gold,
                            fontSize = SaqoulaType.title,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (total == 0) {
                                "مفيش ابتهالات محفوظة"
                            } else {
                                "$total ابتهال • ${sheikhs.size} منشدين"
                            },
                            color = Muted,
                            fontSize = SaqoulaType.caption,
                        )
                    }
                }
                if (sheikhs.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
                        sheikhs.forEachIndexed { index, sheikh ->
                            ChipButton(
                                label = sheikh.name,
                                selected = index == activeIndex,
                                onAction = { activeIndex = index },
                            )
                        }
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
                val sheikh = sheikhs.getOrNull(activeIndex)
                if (sheikh == null) {
                    ErrorPanelState(
                        title = "الابتهالات مش متاحة",
                        message = "ملف الابتهالات مش موجود في النسخة دي — جرّب تحديث التطبيق.",
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                } else {
                    // 0.64.0: قايمة المنشد كلها في المشغّل المشترك.
                    val queue = remember(sheikh) {
                        sheikh.tracks.map { track ->
                            AudioTrack(
                                key = track.url,
                                title = track.title,
                                subtitle = sheikh.name,
                                url = track.url,
                            )
                        }
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4)) {
                        itemsIndexed(items = sheikh.tracks) { index, track ->
                            IbtihalRow(
                                index = index,
                                track = track,
                                onToggle = { AudioPlayback.playList(queue, index) },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(SaqoulaSpace.S8))
            AudioBar()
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
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (playing) Gold else SoftWhite,
                fontSize = SaqoulaType.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val line = track.note ?: trackLength(track.durationSeconds)
            if (line != null) {
                Text(
                    text = line,
                    color = Muted,
                    fontSize = SaqoulaType.caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            text = if (playing) "شغال دلوقتي" else "اضغط للتشغيل",
            color = if (playing) Gold else Muted,
            fontSize = SaqoulaType.caption,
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
