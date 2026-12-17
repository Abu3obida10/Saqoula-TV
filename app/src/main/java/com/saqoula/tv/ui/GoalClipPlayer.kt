package com.saqoula.tv.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import com.saqoula.tv.audio.SaqoulaAudio
import com.saqoula.tv.data.GoalClip
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SoftWhite
import java.io.File

/**
 * 0.75.0 — مشغّل أهداف المباريات جوه التطبيق نفسه.
 *
 * - شاشة كاملة Media3 (نفس المشغّل اللي التطبيق بيستخدمه، من غير متصفح).
 * - شريط علوي 46dp: «هدف: اللاعب (د X) — الفريق» وزرار رجوع.
 * - تحت الفيديو قايمة «أهداف أكتر» بتتنقل بالريموت وبتشغّل الهدف التاني على طول.
 * - المسار المحلي أولًا (files/goal_clips أو cache/goal_clips)، وبعده media_url.
 * - لو الفيديو مش متاح: «الهدف مش متاح دلوقتي» + «حاول تاني»، ومفيش أي متصفح.
 */

private val PlayerBarHeight = 46.dp
private val MoreListHeight = 128.dp

private const val PLAYER_BLACK = 0xFF05080F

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

    val others = playable.filter { it.id != current.id }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(PLAYER_BLACK)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(PlayerBarHeight)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ChipButton(label = "رجوع", onAction = onBack)
            Text(
                text = ltrNumbersIn(current.titleLine()),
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

        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            ClipVideo(clip = current, modifier = Modifier.fillMaxSize())
        }

        if (others.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(MoreListHeight)
                    .background(CardNavy)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "أهداف أكتر",
                    color = Gold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(others, key = { it.id }) { clip ->
                        MoreGoalRow(
                            clip = clip,
                            onPlay = { currentId = clip.id },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MoreGoalRow(clip: GoalClip, onPlay: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(30.dp)
            .onFocusChanged { focused = it.isFocused }
            .background(if (focused) CardNavyHigh else Color.Transparent, shape)
            .border(1.dp, if (focused) Gold else Color.Transparent, shape)
            .clickable { onPlay() }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = clip.minute?.let { ltr("د $it") } ?: "",
            color = Gold,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Text(
            text = ltrNumbersIn(clip.titleLine().removePrefix("هدف: ")),
            color = SoftWhite,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (focused) {
            Text(
                text = "شاهد الآن",
                color = Gold,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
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

/** الفيديو: ExoPlayer واحد لكل هدف، بيتقفل أول ما الهدف يتغير أو الشاشة تتقفل. */
@Composable
private fun ClipVideo(clip: GoalClip, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var attempt by remember(clip.id) { mutableStateOf(0) }
    var failed by remember(clip.id) { mutableStateOf(false) }
    var loading by remember(clip.id) { mutableStateOf(true) }

    val exo = remember(clip.id) { ExoPlayer.Builder(context).build() }

    LaunchedEffect(clip.id, attempt) {
        failed = false
        loading = true
        // صوت الأذكار/القرآن بيتقفل عشان الصوت يبقى للهدف بس.
        runCatching { SaqoulaAudio.stop() }
        runCatching {
            exo.setMediaItem(MediaItem.fromUri(mediaUri(context, clip)))
            exo.prepare()
            exo.playWhenReady = true
        }
    }

    DisposableEffect(exo) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                loading = playbackState == Player.STATE_BUFFERING ||
                    playbackState == Player.STATE_IDLE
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

    Box(modifier = modifier.background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = true
                    controllerShowTimeoutMs = 4_000
                    setShowNextButton(false)
                    setShowPreviousButton(false)
                    setBackgroundColor(android.graphics.Color.BLACK)
                    player = exo
                }
            },
            update = { view -> view.player = exo },
            modifier = Modifier.fillMaxSize(),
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
                modifier = Modifier.fillMaxWidth().padding(10.dp),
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
    }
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
