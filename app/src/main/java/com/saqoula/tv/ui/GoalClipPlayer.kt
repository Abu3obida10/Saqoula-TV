package com.saqoula.tv.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import com.saqoula.tv.audio.SaqoulaAudio
import com.saqoula.tv.data.GoalClip
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.DeepNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SoftWhite
import java.io.File
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * 0.88.6 — مشغّل أهداف المباريات ملء الشاشة:
 *
 * - الفيديو ملء الشاشة Crop-to-fill (RESIZE_MODE_ZOOM) — مفيش حواف سودا يمين ولا شمال
 *   ولا نص شاشة فاضي.
 * - تحكم كامل بالريموت: تشغيل/إيقاف · -10 ثواني · +10 ثواني · السابق/التالي ·
 *   شريط تقدّم ذهبي + الوقت LTR، وشريط علوي (رجوع + عنوان + المصدر).
 * - الضغط على الفيديو يظهر/يخفي التحكم والشريط العلوي من غير ما يوقف البث.
 * - «أهداف أكث» شريط أفقي صغير تحت؛ لو مفيش أهداف تانية بيختفي وياخد الفيديو الشاشة.
 */

private const val PLAYER_BLACK = 0xFF05080F
private const val SEEK_STEP_MS = 10_000L

@Composable
fun GoalClipPlayerScreen(
    clips: List<GoalClip>,
    startClipId: String?,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    val playable = remember(clips) { clips.filter { it.playable } }
    var currentId by remember(playable, startClipId) {
        mutableStateOf(
            playable.firstOrNull { it.id == startClipId }?.id ?: playable.firstOrNull()?.id,
        )
    }
    val current = playable.firstOrNull { it.id == currentId }

    if (current == null) {
        GradientBackdrop {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ChipButton(label = "رجوع", onAction = onBack)
                    Text(
                        text = "فيديو الهدف",
                        color = Gold,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = "مفيش فيديو للهدف ده لسه — هيظهر أول ما ينزل",
                    color = SoftWhite,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "بنحدّث الأهداف أول ما تتوفر، اقدر ترجع تشوفها بعد شوية",
                    color = Muted,
                    fontSize = 12.sp,
                )
            }
        }
        return
    }

    val context = LocalContext.current
    val others = playable.filter { it.id != current.id }
    val index = playable.indexOfFirst { it.id == current.id }
    val previous = playable.getOrNull(index - 1)
    val next = playable.getOrNull(index + 1)

    var attempt by remember(current.id) { mutableStateOf(0) }
    var failed by remember(current.id) { mutableStateOf(false) }
    var loading by remember(current.id) { mutableStateOf(true) }
    var isPlaying by remember(current.id) { mutableStateOf(true) }
    var durationMs by remember(current.id) { mutableStateOf(0L) }
    var positionMs by remember(current.id) { mutableStateOf(0L) }
    var controlsVisible by remember(current.id) { mutableStateOf(true) }

    val exo = remember(current.id) { ExoPlayer.Builder(context).build() }

    LaunchedEffect(current.id, attempt) {
        failed = false
        loading = true
        positionMs = 0L
        durationMs = 0L
        controlsVisible = true
        runCatching { SaqoulaAudio.stop() }
        runCatching {
            exo.setMediaItem(MediaItem.fromUri(mediaUri(context, current)))
            exo.prepare()
            exo.playWhenReady = true
        }
    }

    DisposableEffect(exo) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                loading = playbackState == Player.STATE_BUFFERING ||
                    playbackState == Player.STATE_IDLE
                if (playbackState == Player.STATE_READY) {
                    durationMs = exo.duration.coerceAtLeast(0L)
                    isPlaying = exo.playWhenReady
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                loading = false
                failed = true
            }
        }
        exo.addListener(listener)
        onDispose {
            runCatching { exo.removeListener(listener) }
            runCatching { exo.stop() }
            runCatching { exo.release() }
        }
    }

    LaunchedEffect(exo) {
        while (true) {
            val liveDuration = exo.duration
            if (liveDuration > 0L) durationMs = liveDuration
            val livePosition = exo.currentPosition
            if (livePosition >= 0L) positionMs = livePosition
            delay(300L)
        }
    }

    LaunchedEffect(controlsVisible, isPlaying, current.id) {
        if (controlsVisible && isPlaying) {
            delay(4_000L)
            controlsVisible = false
        }
    }

    fun togglePlay() {
        if (exo.isPlaying) exo.pause() else exo.play()
    }

    fun seekBy(deltaMs: Long) {
        val target = (exo.currentPosition + deltaMs).coerceAtLeast(0L)
        val limit = if (durationMs > 0L) durationMs else target
        exo.seekTo(target.coerceAtMost(limit))
        positionMs = target
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(PLAYER_BLACK)),
    ) {
        // الفيديو نفسه: Crop-to-fill عشان يملا الشاشة كلها من غير حواف سودا.
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    setShowNextButton(false)
                    setShowPreviousButton(false)
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    setBackgroundColor(android.graphics.Color.BLACK)
                    keepScreenOn = true
                    player = exo
                }
            },
            update = { view ->
                view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                view.player = exo
            },
            modifier = Modifier.fillMaxSize(),
        )

        // طبقة الضغط: تظهر/تخفي التحكم من غير ما تلمس البث.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { controlsVisible = !controlsVisible },
        )

        if (failed) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color(0xE605080F)),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "الهدف مش متاح دلوقتي",
                        color = SoftWhite,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "ممكن يكون الفيديو اتشال أو النت قطع",
                        color = Muted,
                        fontSize = 12.sp,
                    )
                    WatchNowButton(label = "حاول تاني", onClick = { attempt += 1 })
                }
            }
        } else if (loading) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .background(Color(0xB305080F), RoundedCornerShape(SaqoulaRadius.Pill))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PulseDot(dotSize = 8.dp)
                Text(
                    text = "بيحمّل الهدف…",
                    color = Live,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        if (controlsVisible) {
            // الشريط العلوي: رجوع + العنوان + المصدر.
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Color(0xCC05080F))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ChipButton(label = "رجوع", onAction = onBack)
                AutoSizeText(
                    text = refLtr(ltrNumbersIn(current.titleLine())),
                    color = Gold,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                val channel = current.channel?.trim().orEmpty()
                if (channel.isNotEmpty()) {
                    Text(
                        text = "من " + channel,
                        color = Muted,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
            }

            // أزرار التحكم في النص.
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color(0xB305080F), RoundedCornerShape(SaqoulaRadius.M))
                    .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PlayerActionButton(
                    label = "السابق",
                    enabled = previous != null,
                    onClick = { previous?.let { currentId = it.id } },
                )
                PlayerActionButton(label = "-10 ث", onClick = { seekBy(-SEEK_STEP_MS) })
                PlayerActionButton(
                    label = if (exo.isPlaying) "إيقاف" else "تشغيل",
                    primary = true,
                    onClick = { togglePlay() },
                )
                PlayerActionButton(label = "+10 ث", onClick = { seekBy(SEEK_STEP_MS) })
                PlayerActionButton(
                    label = "التالي",
                    enabled = next != null,
                    onClick = { next?.let { currentId = it.id } },
                )
            }

            // شريط التقدّم الذهبي + الوقت LTR.
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = if (others.isEmpty()) 12.dp else 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val fraction = if (durationMs > 0L) {
                    (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .background(Line, RoundedCornerShape(3.dp)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(6.dp)
                            .background(Gold, RoundedCornerShape(3.dp)),
                    )
                }
                Text(
                    text = ltr(
                        String.format(
                            Locale.US,
                            "%s / %s",
                            formatClock(positionMs),
                            formatClock(durationMs),
                        ),
                    ),
                    color = SoftWhite,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }

        // «أهداف أكث» — شريط أفقي صغير تحت، وبيختفي لو مفيش أهداف تانية.
        if (others.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(if (controlsVisible) Color(0xE605080F) else Color(0x9905080F))
                    .padding(vertical = 3.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "أهداف أكتر",
                    color = Gold,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 14.dp),
                )
                LazyRow(
                    modifier = Modifier.fillMaxWidth().height(30.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp),
                ) {
                    items(others, key = { it.id }) { clip ->
                        MoreGoalChip(clip = clip, onPlay = { currentId = clip.id })
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerActionButton(
    label: String,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Pill)
    val background = when {
        !enabled -> DeepNavy.copy(alpha = 0.45f)
        focused -> Gold.copy(alpha = 0.30f)
        primary -> Gold.copy(alpha = 0.22f)
        else -> DeepNavy
    }
    val borderColor = when {
        !enabled -> Line.copy(alpha = 0.4f)
        focused || primary -> Gold
        else -> Line
    }
    Box(
        modifier = Modifier
            .height(if (primary) 40.dp else 34.dp)
            .onFocusChanged { focused = it.isFocused }
            .background(background, shape)
            .border(if (focused) 2.dp else 1.dp, borderColor, shape)
            .focusable(enabled)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = if (primary) 16.dp else 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (enabled) (if (focused || primary) Gold else SoftWhite) else Muted,
            fontSize = if (primary) 14.sp else 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun MoreGoalChip(clip: GoalClip, onPlay: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)
    Row(
        modifier = Modifier
            .height(26.dp)
            .onFocusChanged { focused = it.isFocused }
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Color.Transparent, shape)
            .focusable()
            .clickable { onPlay() }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = clip.minute?.let { ltr("د $it") } ?: "",
            color = Gold,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Text(
            text = refLtr(ltrNumbersIn(clip.titleLine().removePrefix("هدف: "))),
            color = SoftWhite,
            fontSize = 11.sp,
            maxLines = 1,
            modifier = Modifier.width(150.dp),
        )
    }
}

/** زرار ذهبي صغير بيتنقل بالريموت — «شاهد الآن» / «حاول تاني». */
@Composable
fun WatchNowButton(
    label: String = "شاهد الآن",
    compact: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Pill)
    Box(
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .background(if (focused) Gold.copy(alpha = 0.24f) else Gold.copy(alpha = 0.12f), shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .clickable { onClick() }
            .padding(
                horizontal = if (compact) 10.dp else 14.dp,
                vertical = if (compact) 2.dp else 6.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Gold,
            fontSize = if (compact) 11.sp else 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

private fun formatClock(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}

/** المسار المحلي الأول، وبعده لينك media_url. */
private fun mediaUri(context: Context, clip: GoalClip): Uri {
    val local = localFile(context, clip)
    if (local != null) return Uri.fromFile(local)
    return Uri.parse(clip.videoUrl.orEmpty())
}

private fun localFile(context: Context, clip: GoalClip): File? {
    val name = clip.id
        .filter { char -> char.isLetterOrDigit() || char == '-' || char == '_' }
        .ifBlank { "clip" }
    val folders = listOf(
        File(context.filesDir, "goal_clips"),
        File(context.cacheDir, "goal_clips"),
    )
    folders.forEach { folder ->
        listOf("mp4", "mkv", "webm", "m4a", "mp3").forEach { suffix ->
            val file = File(folder, "$name.$suffix")
            if (file.isFile && file.length() > 0L) return file
        }
    }
    return null
}
