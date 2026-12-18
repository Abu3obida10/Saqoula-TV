package com.saqoula.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.AudioPlayback
import com.saqoula.tv.data.AudioState
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * 0.90.8 — شريط التشغيل السفلي المشترك (56dp) اللي بيظهر في شاشات الصوت كلها
 * (القرّاء / الابتهالات / الإذاعات / الوعظ / القرآن) وبيكمل شغل وهو بيتنقل.
 *
 * المقاسات: 56dp إجمالي = شريط تقدم رفيع 2dp + صف 54dp فيه:
 *   اسم اللي شغال 11sp + سطر حالة 9sp + عدّاد + أزرار (السابق / تشغيل-إيقاف /
 *   التالي / السرعة). كل زرار عنصر فوكس لوحده بإطار ذهبي 2dp.
 *
 * لما مفيش حاجة شغالة الشريط مش بيترسم خالص عشان ما ياخدش مساحة على الفاضي.
 */
const val AUDIO_BAR_DP = 56

@Composable
fun AudioBar(modifier: Modifier = Modifier) {
    val playback = AudioPlayback.state ?: return
    val shape = RoundedCornerShape(6.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(AUDIO_BAR_DP.dp)
            .clip(shape)
            .background(CardNavy, shape)
            .border(1.dp, Gold.copy(alpha = 0.45f), shape)
            .clickable { AudioPlayback.requestOpenPlayer() },
    ) {
        val fraction = if (playback.durationMs > 0L) {
            (playback.positionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(Line)) {
            if (playback.durationMs > 0L) {
                Box(Modifier.fillMaxWidth(fraction).height(2.dp).background(Gold))
            } else if (playback.playing) {
                Box(Modifier.fillMaxWidth().height(2.dp).background(Gold.copy(alpha = 0.5f)))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (playback.playing) {
                PulseDot(color = Gold, dotSize = 6.dp)
            } else {
                Box(Modifier.size(6.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playback.track.title,
                    color = if (playback.error != null) Live else SoftWhite,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = audioBarStatus(playback),
                    color = if (playback.error != null) Live else Muted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = audioBarClock(playback),
                color = Muted,
                fontSize = 10.sp,
                maxLines = 1,
            )
            AudioBarButton(
                label = "⏮",
                width = 34.dp,
                enabled = playback.hasPrevious || playback.positionMs > 5_000L,
                onAction = { AudioPlayback.previous() },
            )
            AudioBarButton(
                label = if (playback.playing) "❚❚" else "▶",
                width = 40.dp,
                onAction = { AudioPlayback.togglePlay() },
            )
            AudioBarButton(
                label = "⏭",
                width = 34.dp,
                enabled = playback.hasNext,
                onAction = { AudioPlayback.next() },
            )
            AudioBarButton(
                label = audioBarSpeed(playback.speed),
                width = 44.dp,
                onAction = { AudioPlayback.cycleSpeed() },
            )
        }
    }
}

/** زرار 24dp في الشريط — فوكس بإطار ذهبي وخلفية أفتح، من غير تكبير. */
@Composable
private fun AudioBarButton(
    label: String,
    width: Dp = 34.dp,
    enabled: Boolean = true,
    onAction: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(5.dp)
    Box(
        modifier = Modifier
            .width(width)
            .height(32.dp)
            .background(
                when {
                    focused -> Gold.copy(alpha = 0.28f)
                    else -> Color(0x26000000)
                },
                shape,
            )
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = enabled) { onAction() }
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = when {
                !enabled -> Muted.copy(alpha = 0.55f)
                focused -> Gold
                else -> SoftWhite
            },
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** سطر الحالة تحت الاسم: المصدر + شغال/بيحمّل/متوقف + السرعة لو مش 1×. */
private fun audioBarStatus(playback: AudioState): String {
    playback.error?.let { return it }
    val parts = mutableListOf<String>()
    val subtitle = playback.track.subtitle.orEmpty()
    if (subtitle.isNotBlank()) parts += subtitle
    parts += when {
        playback.loading -> "بيحمّل…"
        playback.playing -> "شغال دلوقتي"
        else -> "متوقف مؤقتًا"
    }
    if (playback.speed != 1f) parts += "سرعة ${audioBarSpeed(playback.speed)}"
    return parts.joinToString(" • ")
}

/** «0:42 / 3:10» أو «بث مباشر» للإذاعات. */
private fun audioBarClock(playback: AudioState): String {
    if (playback.durationMs <= 0L) return "بث مباشر"
    val position = faithClock((playback.positionMs / 1000L).toInt()) ?: "0:00"
    val total = faithClock((playback.durationMs / 1000L).toInt()) ?: "0:00"
    return ltr("$position / $total")
}

/** «1×» / «1.25×» / «1.5×». */
private fun audioBarSpeed(speed: Float): String {
    val text = if (speed == speed.toInt().toFloat()) speed.toInt().toString() else speed.toString()
    return text + "×"
}
