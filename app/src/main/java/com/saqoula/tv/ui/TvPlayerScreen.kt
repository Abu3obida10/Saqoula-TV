package com.saqoula.tv.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import com.saqoula.tv.audio.SaqoulaAudio
import com.saqoula.tv.ui.theme.AlertRedSoft
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SoftWhite
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * 0.36.0 — المشغّل الاحترافي: Media3 ExoPlayer بدل VideoView.
 *
 * ليه ExoPlayer: VideoView (MediaPlayer) مش بيعرض مسارات الجودة ولا مسارات الصوت
 * ولا التراجم اللي جوه الستريم، ومش بيدعم HLS بجودة متغيرة. ExoPlayer بيعرض كل
 * التراكس في currentTracks، فبنقدر نعمل اختيار الجودة والصوت والترجمة بنفس الكود
 * للقنوات الحية وملفات الفلاشة.
 *
 * المقاسات: كل الكروم (الشريط العلوي واللوحة) جوه هامش 54dp (TvSafe.SAFE_INSET_DP)
 * وأصغر خط 16sp، والفيديو نفسه بياخد الشاشة كلها.
 *
 * الريموت: OK تشغيل/إيقاف، يمين/شمال ±10 ثواني، فوق/تحت يفتح لوحة التحكم،
 * رجوع يقفل اللوحة الأول وبعدين الشاشة.
 */
private const val PLAYER_SEEK_MS = 10_000L

/** خيار في لوحة التحكم: جودة أو مسار صوت أو ترجمة. group = null يعني «تلقائي/بدون». */
private data class PlayerOption(val label: String, val group: TrackGroup?, val index: Int)

private enum class PlayerPanel { Main, Quality, Audio, Subtitle, Aspect, Speed }

private val PLAYER_SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

private val PLAYER_ASPECTS = listOf("ملء الشاشة", "تمديد", "تكبير")

private val PLAYER_ASPECT_MODES = listOf(
    AspectRatioFrameLayout.RESIZE_MODE_FIT,
    AspectRatioFrameLayout.RESIZE_MODE_FILL,
    AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
)

private fun playerClock(ms: Long): String {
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

private fun playerSpeedLabel(value: Float): String {
    val fixed = value * 100f
    val whole = fixed.toInt() / 100
    val rest = fixed.toInt() % 100
    return if (rest == 0) "$whole×" else String.format(Locale.US, "%d.%02d×", whole, rest)
}

private fun playbackErrorText(error: PlaybackException): String = when (error.errorCode) {
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
    -> "مفيش اتصال بالمصدر — اتأكد من الإنترنت وجرّب تاني"

    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
    -> "المصدر رد بخطأ — يمكن القناة اتقفلت أو الرابط اتغيّر"

    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
    PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
    -> "الصيغة دي مش مدعومة على الجهاز"

    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FAILED,
    -> "الجهاز مش قادر يفك تشفير الفيديو ده"

    else -> "مش قادر يشغّل ده دلوقتي"
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun TvPlayerScreen(
    title: String,
    subtitle: String?,
    url: String,
    isLive: Boolean,
    onClose: () -> Unit,
    closeLabel: String = "قناة تانية",
    subtitleUrl: String? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val trackSelector = remember { DefaultTrackSelector(context) }
    val exo = remember(url) { ExoPlayer.Builder(context).setTrackSelector(trackSelector).build() }

    var surface by remember { mutableStateOf<PlayerView?>(null) }
    var errorText by remember(url) { mutableStateOf<String?>(null) }
    var isPlaying by remember(url) { mutableStateOf(false) }
    var ready by remember(url) { mutableStateOf(false) }
    var live by remember(url) { mutableStateOf(isLive) }
    var positionMs by remember(url) { mutableStateOf(0L) }
    var durationMs by remember(url) { mutableStateOf(0L) }
    var seekable by remember(url) { mutableStateOf(false) }
    var panel by remember { mutableStateOf<PlayerPanel?>(null) }
    var chromeVisible by remember { mutableStateOf(true) }
    var chromeKey by remember { mutableStateOf(0) }
    var note by remember { mutableStateOf<String?>(null) }
    var quality by remember { mutableStateOf<List<PlayerOption>>(emptyList()) }
    var audioOptions by remember { mutableStateOf<List<PlayerOption>>(emptyList()) }
    var textOptions by remember { mutableStateOf<List<PlayerOption>>(emptyList()) }
    var qualityChoice by remember { mutableStateOf("تلقائي") }
    var audioChoice by remember { mutableStateOf("تلقائي") }
    var subtitleChoice by remember {
        mutableStateOf(if (subtitleUrl.isNullOrBlank()) "بدون" else "عربي")
    }
    var aspectIndex by remember { mutableStateOf(0) }
    var speed by remember { mutableStateOf(1f) }
    var attempt by remember { mutableStateOf(0) }

    val rootFocus = remember { FocusRequester() }
    val mainFocus = remember { FocusRequester() }
    val listFocus = remember { FocusRequester() }

    fun togglePlay() {
        if (exo.isPlaying) {
            exo.pause()
        } else {
            if (exo.playbackState == Player.STATE_ENDED) exo.seekTo(0)
            exo.play()
        }
        chromeKey += 1
    }

    fun seekBy(delta: Long) {
        if (!seekable) {
            note = "القناة دي مباشرة — مفيش تقديم/تأخير"
            chromeKey += 1
            return
        }
        val max = if (durationMs > 0L) durationMs else Long.MAX_VALUE
        exo.seekTo((exo.currentPosition + delta).coerceIn(0L, max))
        positionMs = exo.currentPosition
        note = if (delta > 0L) "+10 ثانية" else "-10 ثانية"
        chromeKey += 1
    }

    fun chooseQuality(option: PlayerOption) {
        val params = trackSelector.buildUponParameters().clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        val group = option.group
        if (group != null) params.addOverride(TrackSelectionOverride(group, listOf(option.index)))
        trackSelector.setParameters(params.build())
        qualityChoice = option.label
        chromeKey += 1
    }

    fun chooseAudio(option: PlayerOption) {
        val params = trackSelector.buildUponParameters().clearOverridesOfType(C.TRACK_TYPE_AUDIO)
        val group = option.group
        if (group != null) params.addOverride(TrackSelectionOverride(group, listOf(option.index)))
        trackSelector.setParameters(params.build())
        audioChoice = option.label
        chromeKey += 1
    }

    fun chooseSubtitle(option: PlayerOption) {
        val params = trackSelector.buildUponParameters().clearOverridesOfType(C.TRACK_TYPE_TEXT)
        val group = option.group
        if (group == null) {
            params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            params.addOverride(TrackSelectionOverride(group, listOf(option.index)))
        }
        trackSelector.setParameters(params.build())
        subtitleChoice = option.label
        chromeKey += 1
    }

    fun chooseAspect(index: Int) {
        aspectIndex = index
        surface?.resizeMode = PLAYER_ASPECT_MODES[index]
        chromeKey += 1
    }

    fun chooseSpeed(value: Float) {
        speed = value
        exo.playbackParameters = PlaybackParameters(value)
        chromeKey += 1
    }

    fun optionsOf(tracks: Tracks, type: Int): List<PlayerOption> {
        val list = ArrayList<PlayerOption>()
        for (group in tracks.groups) {
            if (group.type != type) continue
            for (index in 0 until group.length) {
                if (!group.isTrackSupported(index)) continue
                val format = group.getTrackFormat(index)
                val label = when (type) {
                    C.TRACK_TYPE_VIDEO -> {
                        val size = if (format.width > 0 && format.height > 0) {
                            "${format.width}×${format.height}"
                        } else {
                            ""
                        }
                        val rate = if (format.bitrate > 0) "${format.bitrate / 1000} ك.ب/ث" else ""
                        listOf(size, rate).filter { it.isNotBlank() }.joinToString(" • ")
                            .ifBlank { "جودة ${index + 1}" }
                    }

                    C.TRACK_TYPE_AUDIO -> listOfNotNull(format.label, format.language)
                        .filter { it.isNotBlank() }
                        .joinToString(" • ")
                        .ifBlank { "مسار ${index + 1}" }

                    else -> listOfNotNull(format.label, format.language)
                        .filter { it.isNotBlank() }
                        .joinToString(" • ")
                        .ifBlank { "ترجمة ${index + 1}" }
                }
                list.add(PlayerOption(label, group.mediaTrackGroup, index))
            }
        }
        return list
    }

    LaunchedEffect(exo, url, attempt) {
        SaqoulaAudio.stop()
        errorText = null
        ready = false
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("SaqoulaTV/0.36")
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(15_000)
            .setAllowCrossProtocolRedirects(true)
        val sourceFactory = DefaultDataSource.Factory(context, http)
        val builder = MediaItem.Builder().setUri(url)
        val sub = subtitleUrl?.trim().orEmpty()
        if (sub.isNotEmpty()) {
            val mime = if (sub.contains(".vtt", ignoreCase = true)) {
                MimeTypes.TEXT_VTT
            } else {
                MimeTypes.APPLICATION_SUBRIP
            }
            builder.setSubtitleConfigurations(
                listOf(
                    MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub))
                        .setMimeType(mime)
                        .setLanguage("ar")
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build(),
                ),
            )
        }
        val item = builder.build()
        val source = if (url.contains(".m3u8", ignoreCase = true)) {
            HlsMediaSource.Factory(sourceFactory).createMediaSource(item)
        } else {
            ProgressiveMediaSource.Factory(sourceFactory).createMediaSource(item)
        }
        exo.setMediaSource(source)
        exo.playWhenReady = true
        exo.prepare()
    }

    DisposableEffect(exo) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) ready = true
                if (playbackState == Player.STATE_ENDED) isPlaying = false
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                errorText = playbackErrorText(error)
            }

            override fun onTracksChanged(tracks: Tracks) {
                quality = optionsOf(tracks, C.TRACK_TYPE_VIDEO)
                audioOptions = optionsOf(tracks, C.TRACK_TYPE_AUDIO)
                textOptions = optionsOf(tracks, C.TRACK_TYPE_TEXT)
            }
        }
        exo.addListener(listener)
        onDispose {
            exo.removeListener(listener)
            exo.release()
        }
    }

    // مفيش تشغيل في الخلفية: أي خروج من الشاشة (HOME أو شاشة تانية) بيوقف الصوت.
    DisposableEffect(lifecycleOwner, exo) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) exo.pause()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(exo, ready) {
        while (true) {
            if (ready) {
                positionMs = exo.currentPosition
                durationMs = runCatching { exo.duration }.getOrDefault(0L)
                seekable = runCatching { exo.isCurrentMediaItemSeekable }.getOrDefault(false)
                live = runCatching { exo.isCurrentMediaItemLive }.getOrDefault(isLive)
            }
            delay(500)
        }
    }

    LaunchedEffect(note) {
        if (note != null) {
            delay(1100)
            note = null
        }
    }

    LaunchedEffect(chromeKey, panel, ready) {
        if (panel != null || !ready) {
            chromeVisible = true
            return@LaunchedEffect
        }
        chromeVisible = true
        delay(6000)
        chromeVisible = false
    }

    LaunchedEffect(panel) {
        delay(90)
        runCatching {
            when (panel) {
                null -> rootFocus.requestFocus()
                PlayerPanel.Main -> mainFocus.requestFocus()
                else -> listFocus.requestFocus()
            }
        }
    }

    BackHandler(enabled = panel != null) { panel = null }
    BackHandler(enabled = panel == null) { onClose() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (panel != null) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionCenter, Key.Enter, Key.MediaPlayPause -> {
                        togglePlay()
                        true
                    }

                    Key.DirectionLeft -> {
                        seekBy(-PLAYER_SEEK_MS)
                        true
                    }

                    Key.DirectionRight -> {
                        seekBy(PLAYER_SEEK_MS)
                        true
                    }

                    Key.DirectionUp, Key.DirectionDown -> {
                        panel = PlayerPanel.Main
                        true
                    }

                    else -> false
                }
            },
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    setKeepContentOnPlayerReset(true)
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    player = exo
                    surface = this
                }
            },
            modifier = Modifier.fillMaxSize(),
            update = { view ->
                if (view.player !== exo) view.player = exo
            },
        )

        val problem = errorText
        if (problem != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
                    .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = problem,
                    color = AlertRedSoft,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "جرّب تاني، ولو نفس الحكاية اختار $closeLabel",
                    color = Muted,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ChipButton(
                        label = "حاول تاني",
                        modifier = Modifier.focusRequester(listFocus),
                        onAction = {
                            errorText = null
                            attempt += 1
                        },
                    )
                    ChipButton(label = closeLabel, onAction = onClose)
                }
            }
        } else if (!ready) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(text = "بنشغّل…", color = SoftWhite, fontSize = 20.sp)
            }
        }

        if (chromeVisible || panel != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Color(0xCC000000))
                    .padding(horizontal = TvSafe.SAFE_INSET_DP.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            color = SoftWhite,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val second = subtitle.orEmpty()
                        if (second.isNotBlank()) {
                            Text(
                                text = second,
                                color = Muted,
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (live) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            PulseDot(dotSize = 8.dp)
                            Text(
                                text = "مباشر",
                                color = Live,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    } else {
                        Text(
                            text = "${playerClock(positionMs)} / ${playerClock(durationMs)}",
                            color = Gold,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = if (isPlaying) "بيشتغل" else "متوقف",
                        color = Muted,
                        fontSize = 16.sp,
                    )
                }
                if (!live && durationMs > 0L) {
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(Color(0x55FFFFFF)),
                    ) {
                        val fraction = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .fillMaxHeight()
                                .background(Gold),
                        )
                    }
                }
            }
        }

        note?.let { hint ->
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color(0xCC000000), RoundedCornerShape(SaqoulaRadius.S))
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Text(text = hint, color = Gold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }

        val current = panel
        if (current != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(0xE6000000))
                    .padding(horizontal = TvSafe.SAFE_INSET_DP.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (current) {
                    PlayerPanel.Main -> Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ChipButton(
                            label = if (isPlaying) "إيقاف" else "تشغيل",
                            modifier = Modifier.focusRequester(mainFocus),
                            onAction = { togglePlay() },
                        )
                        ChipButton(label = "-10 ثانية", onAction = { seekBy(-PLAYER_SEEK_MS) })
                        ChipButton(label = "+10 ثانية", onAction = { seekBy(PLAYER_SEEK_MS) })
                        if (quality.size > 1) {
                            ChipButton(
                                label = "الجودة: $qualityChoice",
                                onAction = { panel = PlayerPanel.Quality },
                            )
                        }
                        if (audioOptions.size > 1) {
                            ChipButton(
                                label = "الصوت: $audioChoice",
                                onAction = { panel = PlayerPanel.Audio },
                            )
                        }
                        if (textOptions.isNotEmpty()) {
                            ChipButton(
                                label = "الترجمة: $subtitleChoice",
                                onAction = { panel = PlayerPanel.Subtitle },
                            )
                        }
                        ChipButton(
                            label = "العرض: ${PLAYER_ASPECTS[aspectIndex]}",
                            onAction = { panel = PlayerPanel.Aspect },
                        )
                        if (!live) {
                            ChipButton(
                                label = "السرعة: ${playerSpeedLabel(speed)}",
                                onAction = { panel = PlayerPanel.Speed },
                            )
                        }
                        ChipButton(label = "إغلاق", onAction = onClose)
                    }

                    PlayerPanel.Quality -> OptionPanel(
                        title = "الجودة",
                        options = listOf(PlayerOption("تلقائي", null, -1)) + quality,
                        selected = qualityChoice,
                        focus = listFocus,
                        onPick = { option ->
                            chooseQuality(option)
                            panel = PlayerPanel.Main
                        },
                    )

                    PlayerPanel.Audio -> OptionPanel(
                        title = "مسار الصوت",
                        options = listOf(PlayerOption("تلقائي", null, -1)) + audioOptions,
                        selected = audioChoice,
                        focus = listFocus,
                        onPick = { option ->
                            chooseAudio(option)
                            panel = PlayerPanel.Main
                        },
                    )

                    PlayerPanel.Subtitle -> OptionPanel(
                        title = "الترجمة",
                        options = listOf(PlayerOption("بدون", null, -1)) + textOptions,
                        selected = subtitleChoice,
                        focus = listFocus,
                        onPick = { option ->
                            chooseSubtitle(option)
                            panel = PlayerPanel.Main
                        },
                    )

                    PlayerPanel.Aspect -> OptionPanel(
                        title = "نسبة العرض",
                        options = PLAYER_ASPECTS.mapIndexed { index, label ->
                            PlayerOption(label, null, index)
                        },
                        selected = PLAYER_ASPECTS[aspectIndex],
                        focus = listFocus,
                        onPick = { option ->
                            chooseAspect(option.index.coerceIn(0, PLAYER_ASPECTS.lastIndex))
                            panel = PlayerPanel.Main
                        },
                    )

                    PlayerPanel.Speed -> OptionPanel(
                        title = "سرعة التشغيل",
                        options = PLAYER_SPEEDS.map { PlayerOption(playerSpeedLabel(it), null, -1) },
                        selected = playerSpeedLabel(speed),
                        focus = listFocus,
                        onPick = { option ->
                            val match = PLAYER_SPEEDS.firstOrNull {
                                playerSpeedLabel(it) == option.label
                            }
                            if (match != null) chooseSpeed(match)
                            panel = PlayerPanel.Main
                        },
                    )
                }
                Text(
                    text = "يمين/شمال ±10 ثواني • فوق/تحت اللوحة • رجوع يقفل",
                    color = Muted,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** سطر خيارات في اللوحة (جودة/صوت/ترجمة/عرض/سرعة) بيتحرك بالريموت مع الفوكس. */
@Composable
private fun OptionPanel(
    title: String,
    options: List<PlayerOption>,
    selected: String,
    focus: FocusRequester,
    onPick: (PlayerOption) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            color = Gold,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(items = options) { index, option ->
                ChipButton(
                    label = option.label,
                    selected = option.label == selected,
                    modifier = if (index == 0) Modifier.focusRequester(focus) else Modifier,
                    onAction = { onPick(option) },
                )
            }
        }
    }
}
