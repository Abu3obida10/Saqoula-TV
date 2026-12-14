package com.saqoula.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * عناصر مشتركة بين شاشات القرآن والإذاعات والأذكار:
 * زرار صغير (رجوع / تبويب / تشغيل) وشريط «بيشتغل دلوقتي» اللي بيقفل الصوت.
 * كل عنصر بياخد فوكس بيكبر ويلمع (focusLift) وبيتضغط بضغطة الريموت (pressBounce).
 */

@Composable
fun ChipButton(
    label: String,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    onAction: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Pill)
    Box(
        modifier = modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.Pill)
            .pressBounce()
            .background(
                color = when {
                    selected -> Gold.copy(alpha = 0.20f)
                    focused -> CardNavyHigh
                    else -> CardNavy
                },
                shape = shape,
            )
            .border(1.dp, if (selected || focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onAction() }
            .padding(horizontal = SaqoulaSpace.S16, vertical = SaqoulaSpace.S8),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) Gold else SoftWhite,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** شريط السورة أو الإذاعة اللي بتشتغل دلوقتي، وزرارين: إيقاف مؤقت وسنة. */
@Composable
fun NowPlayingBar(modifier: Modifier = Modifier) {
    val playback = SaqoulaAudio.state ?: return
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(CardNavy, shape)
            .border(1.dp, Line, shape)
            .padding(horizontal = SaqoulaSpace.S16, vertical = SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
    ) {
        if (playback.playing) PulseDot(dotSize = 8.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playback.title,
                color = SoftWhite,
                fontSize = SaqoulaType.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val hint = when {
                playback.error != null -> playback.error
                playback.loading -> "بيحمّل…"
                playback.playing -> "شغال دلوقتي"
                else -> "متوقف مؤقتًا"
            }
            Text(
                text = hint,
                color = if (playback.error != null) Live else Muted,
                fontSize = SaqoulaType.caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        ChipButton(
            label = if (playback.playing) "إيقاف مؤقت" else "تشغيل",
            onAction = {
                SaqoulaAudio.toggle(playback.key, playback.title, playback.subtitle, playback.url)
            },
        )
        ChipButton(label = "إنهاء", onAction = { SaqoulaAudio.stop() })
    }
}
