package com.saqoula.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.audio.SaqoulaAudio
import com.saqoula.tv.data.QuranRepository
import com.saqoula.tv.data.RadioStation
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
 * شاشة «الإذاعات»: الإذاعات القرآنية اللي روابطها اتأكدت (بترجع 200) قبل النشر.
 * نفس مشغّل الصوت: ضغطة تشغّل، وضغطة تانية توقف، والخروج من الشاشة بيقفل الصوت.
 */
@Composable
fun RadioScreen(
    onBack: () -> Unit,
    onOpenQuran: () -> Unit,
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var radios by remember { mutableStateOf(QuranRepository.radiosFromAsset(context)) }
    var loading by remember { mutableStateOf(radios.isEmpty()) }

    LaunchedEffect(Unit) {
        if (radios.isNotEmpty()) return@LaunchedEffect
        val fresh = RemoteData.radios()
        if (!fresh.isNullOrEmpty()) radios = fresh
        loading = false
    }

    DisposableEffect(Unit) {
        onDispose { SaqoulaAudio.stop() }
    }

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
                            text = "إذاعات القرآن",
                            color = Gold,
                            fontSize = SaqoulaType.title,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${radios.size} إذاعة متأكدة • بث مباشر",
                            color = Muted,
                            fontSize = SaqoulaType.caption,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
                    ChipButton(label = "القرآن", onAction = onOpenQuran)
                    ChipButton(label = "الإذاعات", selected = true, onAction = {})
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
                    loading -> Text(
                        text = "بنجيب الإذاعات…",
                        color = Muted,
                        fontSize = SaqoulaType.body,
                    )

                    radios.isEmpty() -> Text(
                        text = "قايمة الإذاعات محتاجة إنترنت أول مرة، جرّب تاني بعد شوية",
                        color = Muted,
                        fontSize = SaqoulaType.body,
                    )

                    else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4)) {
                        itemsIndexed(items = radios) { index, radio ->
                            RadioRow(
                                index = index,
                                radio = radio,
                                playing = SaqoulaAudio.isPlaying(radio.url),
                                onToggle = {
                                    SaqoulaAudio.toggle(
                                        key = radio.url,
                                        title = radio.name,
                                        subtitle = "إذاعة قرآنية • بث مباشر",
                                        url = radio.url,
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

@Composable
private fun RadioRow(
    index: Int,
    radio: RadioStation,
    playing: Boolean,
    onToggle: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.16f)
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
            text = radio.name,
            color = if (playing) Gold else SoftWhite,
            fontSize = SaqoulaType.body,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = if (playing) "بيشتغل • اضغط للإيقاف" else "اضغط للتشغيل",
            color = if (playing) Gold else Muted,
            fontSize = SaqoulaType.caption,
        )
    }
}
