package com.saqoula.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.AudioKind
import com.saqoula.tv.data.AudioPlayback
import com.saqoula.tv.data.AudioState
import com.saqoula.tv.data.AudioTrack
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SoftWhite
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

private data class AudioStyle(
    val label: String,
    val top: Color,
    val bottom: Color,
    val accent: Color,
    val soft: Color,
    val titleSize: Int,
)

@Composable
private fun audioStyleFor(kind: AudioKind): AudioStyle {
    val accent = Gold
    return when (kind) {
        AudioKind.QURAN -> AudioStyle(
            label = "القرآن الكريم",
            top = Color(0xFF06150F),
            bottom = Color(0xFF0C2E22),
            accent = accent,
            soft = Color(0xFFE8CD7A),
            titleSize = 40,
        )
        AudioKind.EBTH -> AudioStyle(
            label = "الابتهالات",
            top = Color(0xFF0E0A22),
            bottom = Color(0xFF241A46),
            accent = accent,
            soft = Color(0xFFD9C2FF),
            titleSize = 32,
        )
        AudioKind.WAAZ -> AudioStyle(
            label = "الإنشاء والابتهالات",
            top = Color(0xFF0E0A22),
            bottom = Color(0xFF241A46),
            accent = accent,
            soft = Color(0xFFD9C2FF),
            titleSize = 30,
        )
        AudioKind.RADIO -> AudioStyle(
            label = "الإذاعات",
            top = Color(0xFF160810),
            bottom = Color(0xFF351018),
            accent = Color(0xFFFF5C5C),
            soft = Color(0xFFFFC9C0),
            titleSize = 32,
        )
        AudioKind.OTHER -> AudioStyle(
            label = "المشغل الصوتي",
            top = Color(0xFF060A14),
            bottom = Color(0xFF101A2C),
            accent = accent,
            soft = Color(0xFFE8CD7A),
            titleSize = 30,
        )
    }
}

private val SLEEP_OPTIONS = listOf(10, 15, 30, 45, 60)

@Composable
fun AudioPlayerScreen(onBack: () -> Unit, onOpenRoute: (String) -> Unit = {}) {
    BackHandler { onBack() }
    val playback = AudioPlayback.state
    val style = audioStyleFor(playback?.track?.kind ?: AudioKind.OTHER)
    val queue = AudioPlayback.queueState
    val seekFocus = remember { FocusRequester() }
    var playlistOpen by remember { mutableStateOf(true) }
    var sleepOpen by remember { mutableStateOf(false) }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) { runCatching { seekFocus.requestFocus() } }

    if (playback == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(style.top, style.bottom)))
                .padding(horizontal = 8.dp),
        ) {
            FaithHeader(title = style.label, subtitle = "مفيش حاجة شغالة", onBack = onBack)
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "اختار سورة أو ابتهال أو إذاعة عشان المشغّل يشتغل",
                        color = Muted,
                        fontSize = 18.sp,
                        textAlign = TextAlign.Center,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FaithChip(label = "القرآن", selected = false, onAction = { onOpenRoute("quran") })
                        FaithChip(label = "القرّاء", selected = false, onAction = { onOpenRoute("reciters") })
                        FaithChip(label = "الابتهالات", selected = false, onAction = { onOpenRoute("ibtihalat") })
                        FaithChip(label = "الإذاعات", selected = false, onAction = { onOpenRoute("radio") })
                    }
                }
            }
        }
        return
    }

    val sleepEnds = playback.sleepEndsAtMs
    LaunchedEffect(sleepEnds) {
        while (sleepEnds > 0L) {
            nowMs = System.currentTimeMillis()
            delay(500L)
        }
    }
    val sleepRemaining = (sleepEnds - nowMs).coerceAtLeast(0L)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(style.top, style.bottom))),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.45f, size.height * 0.38f)
            val radius = size.maxDimension * 0.55f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(style.accent.copy(alpha = 0.18f), Color.Transparent),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(FAITH_HEADER_DP.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FaithBackButton(onBack = onBack)
                Column(modifier = Modifier.weight(1f)) {
                    AutoSizeText(
                        text = style.label,
                        color = style.accent,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    AutoSizeText(
                        text = buildString {
                            append(playback.track.title)
                            val sub = playback.track.subtitle.orEmpty()
                            if (sub.isNotBlank()) append(" — ").append(sub)
                        },
                        color = Muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (playback.track.kind != AudioKind.RADIO) {
                    FaithChip(
                        label = "السرعة " + audioSpeedLabel(playback.speed),
                        selected = playback.speed != 1f,
                        onAction = { AudioPlayback.cycleSpeed() },
                    )
                }
                FaithChip(
                    label = if (sleepEnds > 0L) "النوم " + ltr(countdownHms(sleepRemaining)) else "مؤقت النوم",
                    selected = sleepEnds > 0L || sleepOpen,
                    onAction = { sleepOpen = !sleepOpen },
                )
                FaithChip(
                    label = if (playlistOpen) "قائمة التشغيل" else "القائمة",
                    selected = playlistOpen,
                    onAction = { playlistOpen = !playlistOpen },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    HeroPanel(
                        playback = playback,
                        style = style,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )

                    SeekBar(
                        playback = playback,
                        style = style,
                        focusRequester = seekFocus,
                        modifier = Modifier.fillMaxWidth().height(34.dp),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().height(22.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val live = playback.track.kind == AudioKind.RADIO
                        val dragNote = if (live) {
                            "مدة الاستماع " + ltr(countdownHms(playback.positionMs))
                        } else {
                            ltr(audioClock(playback.positionMs) + " / " + audioClock(playback.durationMs))
                        }
                        Text(
                            text = dragNote,
                            color = style.soft,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Text(
                            text = when {
                                playback.error != null -> playback.error
                                playback.loading -> "بيحمّل…"
                                playback.playing -> "شغال"
                                else -> "متوقف مؤقتًا"
                            },
                            color = if (playback.error != null) Color(0xFFFF5C5C) else Muted,
                            fontSize = 13.sp,
                            maxLines = 1,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().height(70.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        ControlButton(
                            label = "⏮",
                            accent = style.accent,
                            enabled = playback.hasPrevious || playback.positionMs > 5_000L,
                            onAction = { AudioPlayback.previous() },
                        )
                        Spacer(Modifier.width(10.dp))
                        ControlButton(
                            label = ltr("-10"),
                            accent = style.accent,
                            enabled = playback.track.kind != AudioKind.RADIO,
                            onAction = { AudioPlayback.seekBy(-10_000L) },
                        )
                        Spacer(Modifier.width(10.dp))
                        ControlButton(
                            label = if (playback.playing) "❚❚" else "▶",
                            accent = style.accent,
                            primary = true,
                            size = 66.dp,
                            onAction = { AudioPlayback.togglePlay() },
                        )
                        Spacer(Modifier.width(10.dp))
                        ControlButton(
                            label = ltr("+10"),
                            accent = style.accent,
                            enabled = playback.track.kind != AudioKind.RADIO,
                            onAction = { AudioPlayback.seekBy(10_000L) },
                        )
                        Spacer(Modifier.width(10.dp))
                        ControlButton(
                            label = "⏭",
                            accent = style.accent,
                            enabled = playback.hasNext,
                            onAction = { AudioPlayback.next() },
                        )
                    }

                    if (playback.track.kind != AudioKind.RADIO) {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(FAITH_CHIP_DP.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "سرعة القراءة",
                                color = Muted,
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                            AudioPlayback.SPEEDS.forEach { value ->
                                FaithChip(
                                    label = audioSpeedLabel(value),
                                    selected = abs(playback.speed - value) < 0.001f,
                                    onAction = { AudioPlayback.setSpeed(value) },
                                )
                            }
                        }
                    }

                    if (sleepOpen) {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(FAITH_CHIP_DP.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "مؤقت النوم",
                                color = Muted,
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                            SLEEP_OPTIONS.forEach { minutes ->
                                FaithChip(
                                    label = ltr(minutes.toString()) + " دقيقة",
                                    selected = false,
                                    onAction = {
                                        AudioPlayback.setSleepMinutes(minutes)
                                        sleepOpen = false
                                    },
                                )
                            }
                            FaithChip(
                                label = "إلغاء",
                                selected = false,
                                onAction = {
                                    AudioPlayback.setSleepMinutes(null)
                                    sleepOpen = false
                                },
                            )
                        }
                    }

                    FaithStatus(
                        text = buildString {
                            append(style.label)
                            append(" • ")
                            append(ltr((playback.index + 1).toString()))
                            append(" من ")
                            append(ltr(queue.size.toString()))
                            if (playback.speed != 1f && playback.track.kind != AudioKind.RADIO) {
                                append(" • سرعة ")
                                append(audioSpeedLabel(playback.speed))
                            }
                            if (sleepEnds > 0L) {
                                append(" • النوم بعد ")
                                append(ltr(countdownHms(sleepRemaining)))
                            }
                        },
                    )
                }

                if (playlistOpen) {
                    PlaylistPanel(
                        queue = queue,
                        currentIndex = playback.index,
                        accent = style.accent,
                        modifier = Modifier.width(420.dp).fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroPanel(
    playback: AudioState,
    style: AudioStyle,
    modifier: Modifier = Modifier,
) {
    val kind = playback.track.kind
    val transition = rememberInfiniteTransition(label = "audioHero")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 26000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "audioOrnament",
    )
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "audioWave",
    )
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(style.accent.copy(alpha = 0.07f), shape)
            .border(1.dp, style.accent.copy(alpha = 0.38f), shape),
        contentAlignment = Alignment.Center,
    ) {
        when (kind) {
            AudioKind.QURAN -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val c = center
                    val base = minOf(size.width, size.height) * 0.34f
                    drawCircle(
                        color = style.accent.copy(alpha = 0.18f),
                        radius = base,
                        center = c,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                    drawCircle(
                        color = style.accent.copy(alpha = 0.12f),
                        radius = base * 0.78f,
                        center = c,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                    val inner = base * 0.56f
                    for (k in 0..1) {
                        rotate(degrees = spin + k * 45f, pivot = c) {
                            drawRect(
                                color = style.accent.copy(alpha = 0.20f),
                                topLeft = Offset(c.x - inner, c.y - inner),
                                size = Size(inner * 2f, inner * 2f),
                                style = Stroke(width = 2.dp.toPx()),
                            )
                        }
                    }
                    val dots = 16
                    for (i in 0 until dots) {
                        val angle = (i.toFloat() / dots) * 2f * PI.toFloat() + spin * PI.toFloat() / 180f
                        val px = c.x + cos(angle) * base * 1.12f
                        val py = c.y + sin(angle) * base * 1.12f
                        drawCircle(
                            color = style.accent.copy(alpha = 0.28f),
                            radius = 2.5.dp.toPx(),
                            center = Offset(px, py),
                        )
                    }
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) {
                    AutoSizeText(
                        text = playback.track.title,
                        color = SoftWhite,
                        fontSize = style.titleSize.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    playback.track.subtitle?.takeIf { it.isNotBlank() }?.let { reciter ->
                        AutoSizeText(
                            text = "القارئ: $reciter",
                            color = style.soft,
                            fontSize = 20.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            AudioKind.EBTH, AudioKind.WAAZ -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    playback.track.subtitle?.takeIf { it.isNotBlank() }?.let { reciter ->
                        AutoSizeText(
                            text = reciter,
                            color = style.soft,
                            fontSize = 20.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    AutoSizeText(
                        text = playback.track.title,
                        color = SoftWhite,
                        fontSize = style.titleSize.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(10.dp))
                    Canvas(modifier = Modifier.fillMaxWidth().height(56.dp)) {
                        val bars = 44
                        val barWidth = size.width / (bars * 1.7f)
                        val gap = (size.width - bars * barWidth) / (bars - 1).coerceAtLeast(1)
                        for (i in 0 until bars) {
                            val t = i.toFloat() / bars
                            val wave = abs(sin((t * 8f + phase) * PI.toFloat()))
                            val amp = if (playback.playing) 0.22f + 0.78f * wave else 0.16f + 0.14f * wave
                            val h = size.height * amp.coerceIn(0.08f, 1f)
                            val x = i * (barWidth + gap)
                            drawRoundRect(
                                color = style.accent.copy(alpha = 0.35f + 0.55f * amp),
                                topLeft = Offset(x, (size.height - h) / 2f),
                                size = Size(barWidth, h),
                                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                            )
                        }
                    }
                }
            }
            AudioKind.RADIO -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PulseDot(color = style.accent, dotSize = 14.dp)
                        Box(
                            modifier = Modifier
                                .background(style.accent.copy(alpha = 0.20f), RoundedCornerShape(99.dp))
                                .border(1.dp, style.accent.copy(alpha = 0.7f), RoundedCornerShape(99.dp))
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "بث مباشر",
                                color = style.soft,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }
                    AutoSizeText(
                        text = playback.track.title,
                        color = SoftWhite,
                        fontSize = style.titleSize.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    playback.track.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                        AutoSizeText(
                            text = sub,
                            color = style.soft,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            AudioKind.OTHER -> {
                AutoSizeText(
                    text = playback.track.title,
                    color = SoftWhite,
                    fontSize = style.titleSize.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun SeekBar(
    playback: AudioState,
    style: AudioStyle,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val live = playback.track.kind == AudioKind.RADIO
    val duration = playback.durationMs
    val fraction = dragFraction ?: if (!live && duration > 0L) {
        (playback.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) {
                    false
                } else {
                    when (event.key) {
                        Key.DirectionLeft -> {
                            AudioPlayback.seekBy(-10_000L)
                            true
                        }
                        Key.DirectionRight -> {
                            AudioPlayback.seekBy(10_000L)
                            true
                        }
                        Key.DirectionCenter, Key.Enter -> {
                            AudioPlayback.togglePlay()
                            true
                        }
                        else -> false
                    }
                }
            }
            .focusable()
            .pointerInput(live, duration) {
                detectTapGestures { offset ->
                    if (!live && duration > 0L) {
                        val f = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        AudioPlayback.seekTo((duration * f).toLong())
                    }
                }
            }
            .pointerInput(live, duration) {
                if (!live && duration > 0L) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            val f = dragFraction
                            if (f != null) AudioPlayback.seekTo((duration * f).toLong())
                            dragFraction = null
                        },
                        onDragCancel = { dragFraction = null },
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp)) {
            val cy = size.height / 2f
            val trackHeight = 8.dp.toPx()
            val radius = CornerRadius(trackHeight, trackHeight)
            drawRoundRect(
                color = Color.White.copy(alpha = 0.14f),
                topLeft = Offset(0f, cy - trackHeight / 2f),
                size = Size(size.width, trackHeight),
                cornerRadius = radius,
            )
            if (!live) {
                drawRoundRect(
                    color = style.accent.copy(alpha = 0.85f),
                    topLeft = Offset(0f, cy - trackHeight / 2f),
                    size = Size(size.width * fraction, trackHeight),
                    cornerRadius = radius,
                )
                val thumbX = (size.width * fraction).coerceIn(8.dp.toPx(), size.width - 8.dp.toPx())
                drawCircle(
                    color = style.accent,
                    radius = if (focused) 10.dp.toPx() else 8.dp.toPx(),
                    center = Offset(thumbX, cy),
                )
            } else {
                drawRoundRect(
                    color = style.accent.copy(alpha = 0.55f),
                    topLeft = Offset(0f, cy - trackHeight / 2f),
                    size = Size(size.width, trackHeight),
                    cornerRadius = radius,
                )
            }
            if (focused) {
                drawRoundRect(
                    color = style.accent,
                    topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
                    size = Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()),
                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }
    }
}

@Composable
private fun ControlButton(
    label: String,
    accent: Color,
    size: Dp = 56.dp,
    primary: Boolean = false,
    enabled: Boolean = true,
    onAction: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(99.dp)
    Box(
        modifier = Modifier
            .size(size)
            .focusLift(focused, cornerRadius = 99.dp)
            .pressBounce()
            .background(
                when {
                    primary -> accent
                    focused -> accent.copy(alpha = 0.28f)
                    else -> accent.copy(alpha = 0.12f)
                },
                shape,
            )
            .border(if (focused) 3.dp else 1.dp, accent, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = enabled) { onAction() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = when {
                primary -> Color(0xFF06120D)
                !enabled -> Muted.copy(alpha = 0.55f)
                focused -> accent
                else -> SoftWhite
            },
            fontSize = if (size >= 64.dp) 24.sp else 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun PlaylistPanel(
    queue: List<AudioTrack>,
    currentIndex: Int,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(queue.size) {
        if (queue.isNotEmpty()) {
            runCatching { listState.scrollToItem(currentIndex.coerceIn(0, queue.size - 1)) }
        }
    }
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(Color(0xB30B1220), shape)
            .border(1.dp, accent.copy(alpha = 0.35f), shape)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "قائمة التشغيل",
                color = accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = ltr((currentIndex + 1).toString()) + " من " + ltr(queue.size.toString()),
                color = Muted,
                fontSize = 12.sp,
                maxLines = 1,
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            itemsIndexed(items = queue) { index, track ->
                PlaylistRow(
                    index = index,
                    track = track,
                    current = index == currentIndex,
                    accent = accent,
                    onClick = { AudioPlayback.playIndex(index) },
                )
            }
        }
    }
}

@Composable
private fun PlaylistRow(
    index: Int,
    track: AudioTrack,
    current: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .background(
                when {
                    focused -> accent.copy(alpha = 0.22f)
                    current -> accent.copy(alpha = 0.14f)
                    else -> Color(0x33000000)
                },
                shape,
            )
            .border(if (current || focused) 2.dp else 1.dp, if (current || focused) accent else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = ltr((index + 1).toString()),
            color = if (current) accent else Muted,
            fontSize = 11.sp,
            maxLines = 1,
        )
        Column(modifier = Modifier.weight(1f)) {
            AutoSizeText(
                text = track.title,
                color = if (current) accent else SoftWhite,
                fontSize = 13.sp,
                fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            track.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                AutoSizeText(
                    text = sub,
                    color = Muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (current) PulseDot(color = accent, dotSize = 7.dp)
    }
}

/** «3:07» أو «1:02:44» بأرقام لاتينية. */
private fun audioClock(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    val hours = total / 3600L
    val minutes = (total % 3600L) / 60L
    val seconds = total % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

/** «0.75×» / «1×» / «1.25×» / «1.5×» معزولة LTR. */
private fun audioSpeedLabel(speed: Float): String {
    val raw = if (speed == speed.toInt().toFloat()) {
        speed.toInt().toString()
    } else {
        speed.toString()
    }
    return ltr(raw + "×")
}
