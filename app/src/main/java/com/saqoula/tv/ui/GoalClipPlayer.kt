package com.saqoula.tv.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.input.pointer.pointerInput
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
import kotlin.math.abs
import kotlinx.coroutines.delay

/**
 * 0.90.7 — مشغّل أهداف المباريات ملء الشاشة:
 *
 * - الفيديو بيفتح «ملء الشاشة» (Crop/Zoom) افتراضيًا، وزرار «المقاس» بيبدّل بين:
 *   ملء الشاشة (Zoom) · احتواء (Fit — النسبة الأصلية) · تمديد (Stretch).
 * - شريط تقدّم ذهبي ظاهر مع التحكم دايمًا: وقت الحالي/المدة LTR، ومقبض بيتحرك،
 *   والريموت يمين/شمال = +10/-10 ثواني، و«موافقة» = تشغيل/إيقاف (أو إظهار التحكم).
 * - شريط الأزرار العائم أسفل الفيديو (مش في نص الشاشة) وبخلفية شفافة أخف عشان
 *   ما يغطّيش نص الفيديو، ومطوي تحته شريط التقدّم وبعده شريط «أهداف أكتر».
 * - سهم فوق = تنقّل بين الأزرار، وتحت = رجوع للتحكم المباشر.
 * - الضغط على الفيديو يظهر/يخفي التحكم من غير ما يوقف البث.
 * - «أهداف أكتر» و«بدائل تانية» زي ما هم.
 *
 * 0.90.19 — إصلاح رجعة المشغّل:
 * - «تشغيل» بعد نهاية الفيديو أو بعد خطأ بيعيد التشغيل من الأول (seekTo(0) + prepare
 *   لو الحالة IDLE/error)، مش مجرد play() على مشغّل واقف عند النهاية.
 * - شريط التقدّم نفسه بقى focusable وبيتسحب بالإصبع (drag) وبالريموت: يمين/شمال
 *   ±10 ثواني، والضغط على الشريط بينقل له، والـseek بيتنفّذ فورًا على المشغّل.
 * - الـseek مش بيتمسح لما المشغّل يبعت موضعه القديم: فيه pendingSeek يفضل ظاهر
 *   لحد ما المشغّل يوصل للموضع المطلوب (أو 2.5 ثانية كحد أقصى).
 */

private const val PLAYER_BLACK = 0xFF05080F
private const val SEEK_STEP_MS = 10_000L
private const val SEEK_CONFIRM_TOLERANCE_MS = 1_200L
private const val SEEK_PENDING_TIMEOUT_MS = 2_500L

/** أوضاع مقاس الفيديو في مشغّل الأهداف. */
private enum class GoalSizeMode(val label: String, val resizeMode: Int) {
    FILL("ملء الشاشة", AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
    FIT("احتواء", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    STRETCH("تمديد", AspectRatioFrameLayout.RESIZE_MODE_FILL);

    fun next(): GoalSizeMode = when (this) {
        FILL -> FIT
        FIT -> STRETCH
        STRETCH -> FILL
    }
}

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
    var sourceIndex by remember(current.id) { mutableStateOf(0) }
    var failed by remember(current.id) { mutableStateOf(false) }
    var loading by remember(current.id) { mutableStateOf(true) }
    var isPlaying by remember(current.id) { mutableStateOf(true) }
    var durationMs by remember(current.id) { mutableStateOf(0L) }
    var positionMs by remember(current.id) { mutableStateOf(0L) }
    // 0.90.19: موضع الـseek المطلوب لحد ما المشغّل يوصل له (عشان شريط التقدّم
    // ما يرتدّش لموضع قديم جاي من الـplayer بعد الضغط على يمين/شمال أو السحب).
    var pendingSeekMs by remember(current.id) { mutableStateOf<Long?>(null) }
    var pendingSeekAt by remember(current.id) { mutableStateOf(0L) }
    var scrubbing by remember(current.id) { mutableStateOf(false) }
    var controlsVisible by remember(current.id) { mutableStateOf(true) }
    var controlsTick by remember(current.id) { mutableStateOf(0) }
    var sizeMode by remember { mutableStateOf(GoalSizeMode.FILL) }
    var rootFocused by remember { mutableStateOf(false) }
    var seekBarFocused by remember(current.id) { mutableStateOf(false) }
    val rootFocus = remember { FocusRequester() }
    val padFocus = remember { FocusRequester() }
    val seekFocus = remember { FocusRequester() }

    val exo = remember(current.id) { ExoPlayer.Builder(context).build() }
    val candidates = remember(current.id) { candidateUris(context, current) }

    LaunchedEffect(current.id, attempt, sourceIndex) {
        failed = false
        loading = true
        positionMs = 0L
        durationMs = 0L
        pendingSeekMs = null
        scrubbing = false
        controlsVisible = true
        runCatching { SaqoulaAudio.stop() }
        val uri = candidates.getOrNull(sourceIndex) ?: candidates.firstOrNull()
        if (uri == null) {
            loading = false
            failed = true
        } else runCatching {
            exo.setMediaItem(MediaItem.fromUri(uri))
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
                if (playbackState == Player.STATE_ENDED) {
                    // 0.90.19: بعد النهاية التحكم يفضل ظاهر وزر التشغيل يرجع يشتغل من الأول.
                    isPlaying = false
                    loading = false
                    pendingSeekMs = null
                    val liveDuration = exo.duration
                    if (liveDuration > 0L) durationMs = liveDuration
                    positionMs = if (durationMs > 0L) durationMs else exo.currentPosition.coerceAtLeast(0L)
                    controlsVisible = true
                    controlsTick += 1
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                // 0.90.17: جرّب المصدر اللي بعده (sources ← alternatives ← telegram_link).
                pendingSeekMs = null
                if (sourceIndex + 1 < candidates.size) {
                    sourceIndex += 1
                    loading = true
                } else {
                    loading = false
                    failed = true
                }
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
            if (!scrubbing) {
                val pending = pendingSeekMs
                val livePosition = exo.currentPosition
                if (pending != null) {
                    val arrived = livePosition >= 0L &&
                        abs(livePosition - pending) <= SEEK_CONFIRM_TOLERANCE_MS
                    val timedOut = System.currentTimeMillis() - pendingSeekAt > SEEK_PENDING_TIMEOUT_MS
                    if (arrived || timedOut) {
                        pendingSeekMs = null
                        if (livePosition >= 0L) positionMs = livePosition
                    }
                } else if (livePosition >= 0L) {
                    positionMs = livePosition
                }
            }
            delay(200L)
        }
    }

    // التحكم يختفي لوحده بعد 6 ثواني من آخر تفاعل وهو شغّال (ومش وهو بيتسحب).
    LaunchedEffect(controlsVisible, isPlaying, current.id, controlsTick, scrubbing) {
        if (controlsVisible && isPlaying && !scrubbing) {
            delay(6_000L)
            controlsVisible = false
        }
    }

    // الفوكس يبقى على التحكم المباشر (الأسهم = تقديم/تأخير) كل ما التحكم يظهر.
    LaunchedEffect(current.id, controlsVisible) {
        runCatching { rootFocus.requestFocus() }
    }

    fun togglePlay() {
        val state = exo.playbackState
        when {
            state == Player.STATE_ENDED -> {
                // 0.90.19: بعد نهاية الفيديو — ارجع من الأول وشغّل تاني.
                positionMs = 0L
                pendingSeekMs = 0L
                pendingSeekAt = System.currentTimeMillis()
                runCatching {
                    exo.seekTo(0L)
                    exo.prepare()
                    exo.playWhenReady = true
                    exo.play()
                }
            }
            state == Player.STATE_IDLE -> {
                // 0.90.19: بعد خطأ أو قبل التحضير — لازم prepare() جديد.
                if (failed || exo.playerError != null) {
                    failed = false
                    loading = true
                    sourceIndex = 0
                    attempt += 1
                } else {
                    val uri = candidates.getOrNull(sourceIndex) ?: candidates.firstOrNull()
                    if (uri != null) {
                        loading = true
                        runCatching {
                            exo.setMediaItem(MediaItem.fromUri(uri))
                            exo.prepare()
                            exo.playWhenReady = true
                        }
                    }
                }
            }
            exo.isPlaying -> exo.pause()
            else -> {
                exo.playWhenReady = true
                exo.play()
            }
        }
    }

    fun applySeek(targetMs: Long) {
        val limit = if (durationMs > 0L) durationMs else Long.MAX_VALUE
        val target = targetMs.coerceAtLeast(0L).coerceAtMost(limit)
        positionMs = target
        pendingSeekMs = target
        pendingSeekAt = System.currentTimeMillis()
        val state = exo.playbackState
        if (state == Player.STATE_IDLE && exo.playerError != null) {
            // المشغّل واقف على خطأ: أعد التحضير من الأول.
            pendingSeekMs = null
            failed = false
            loading = true
            sourceIndex = 0
            attempt += 1
            return
        }
        runCatching {
            exo.seekTo(target)
            if (state == Player.STATE_ENDED) exo.playWhenReady = true
        }
    }

    fun seekBy(deltaMs: Long) {
        val anchor = pendingSeekMs ?: positionMs
        val limit = if (durationMs > 0L) durationMs else Long.MAX_VALUE
        val target = (anchor + deltaMs).coerceAtLeast(0L).coerceAtMost(limit)
        applySeek(target)
    }

    fun touch() {
        controlsTick += 1
        controlsVisible = true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(PLAYER_BLACK))
            .focusRequester(rootFocus)
            .onFocusChanged { rootFocused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (!rootFocused) return@onPreviewKeyEvent false
                val handledKey = event.key == Key.DirectionLeft ||
                    event.key == Key.DirectionRight ||
                    event.key == Key.DirectionCenter ||
                    event.key == Key.DirectionUp ||
                    event.key == Key.DirectionDown ||
                    event.key == Key.Enter
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent handledKey
                when (event.key) {
                    Key.DirectionLeft -> {
                        touch()
                        seekBy(-SEEK_STEP_MS)
                        true
                    }
                    Key.DirectionRight -> {
                        touch()
                        seekBy(SEEK_STEP_MS)
                        true
                    }
                    Key.DirectionCenter, Key.Enter -> {
                        // 0.90.19: بعد النهاية «موافقة» يرجّع الفيديو من الأول ويشغّله.
                        touch()
                        if (controlsVisible || exo.playbackState == Player.STATE_ENDED || !isPlaying) {
                            togglePlay()
                        }
                        true
                    }
                    Key.DirectionUp -> {
                        if (controlsVisible) {
                            touch()
                            runCatching { padFocus.requestFocus() }
                            true
                        } else {
                            false
                        }
                    }
                    Key.DirectionDown -> {
                        if (controlsVisible) {
                            touch()
                            runCatching { seekFocus.requestFocus() }
                            true
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            }
            .focusable(),
    ) {
        // الفيديو نفسه: المقاس بيتغيّر حسب الوضع (ملء الشاشة افتراضيًا).
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    setShowNextButton(false)
                    setShowPreviousButton(false)
                    resizeMode = sizeMode.resizeMode
                    setBackgroundColor(android.graphics.Color.BLACK)
                    keepScreenOn = true
                    player = exo
                }
            },
            update = { view ->
                view.resizeMode = sizeMode.resizeMode
                view.player = exo
            },
            modifier = Modifier.fillMaxSize(),
        )

        // طبقة الضغط: تظهر/تخفي التحكم من غير ما تاخد الفوكس ولا تلمس البث.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures {
                        controlsVisible = !controlsVisible
                        controlsTick += 1
                    }
                },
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
                    WatchNowButton(label = "حاول تاني", onClick = {
                        sourceIndex = 0
                        attempt += 1
                    })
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
                Text(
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
        }

        // الجزء السفلي: شريط الأزرار العائم، وتحته شريط التقدّم، وبعده «أهداف أكتر».
        if (controlsVisible || others.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
            ) {
                if (controlsVisible) {
                    // شريط الأزرار تحت الفيديو (مش في نص الشاشة) وبشفافية أخف.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0x7305080F))
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown &&
                                    event.key == Key.DirectionDown
                                ) {
                                    touch()
                                    runCatching { rootFocus.requestFocus() }
                                    true
                                } else {
                                    false
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    ) {
                        PlayerActionButton(
                            label = "السابق",
                            enabled = previous != null,
                            onClick = {
                                touch()
                                previous?.let { currentId = it.id }
                            },
                        )
                        PlayerActionButton(
                            label = "-10 ث",
                            onClick = {
                                touch()
                                seekBy(-SEEK_STEP_MS)
                            },
                        )
                        PlayerActionButton(
                            label = if (isPlaying) "إيقاف" else "تشغيل",
                            primary = true,
                            onClick = {
                                touch()
                                togglePlay()
                            },
                        )
                        PlayerActionButton(
                            label = "+10 ث",
                            onClick = {
                                touch()
                                seekBy(SEEK_STEP_MS)
                            },
                        )
                        PlayerActionButton(
                            label = "المقاس: " + sizeMode.label,
                            modifier = Modifier.focusRequester(padFocus),
                            onClick = {
                                touch()
                                sizeMode = sizeMode.next()
                            },
                        )
                        PlayerActionButton(
                            label = "التالي",
                            enabled = next != null,
                            onClick = {
                                touch()
                                next?.let { currentId = it.id }
                            },
                        )
                    }

                    // شريط تقدّم الهدف — ظاهر مع التحكم دايمًا وبيتسحب بالريموت يمين/شمال.
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0x8005080F))
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        GoalSeekBar(
                            positionMs = positionMs,
                            durationMs = durationMs,
                            focused = rootFocused || seekBarFocused,
                            onScrubStart = {
                                scrubbing = true
                                touch()
                            },
                            onScrub = { target ->
                                positionMs = target
                            },
                            onScrubEnd = { target ->
                                scrubbing = false
                                touch()
                                applySeek(target)
                            },
                            modifier = Modifier
                                .focusRequester(seekFocus)
                                .onFocusChanged { seekBarFocused = it.isFocused }
                                .onPreviewKeyEvent { event ->
                                    val handled = event.key == Key.DirectionLeft ||
                                        event.key == Key.DirectionRight ||
                                        event.key == Key.DirectionCenter ||
                                        event.key == Key.DirectionUp ||
                                        event.key == Key.DirectionDown ||
                                        event.key == Key.Enter
                                    if (event.type != KeyEventType.KeyDown) {
                                        return@onPreviewKeyEvent handled
                                    }
                                    when (event.key) {
                                        Key.DirectionLeft -> {
                                            touch()
                                            seekBy(-SEEK_STEP_MS)
                                            true
                                        }
                                        Key.DirectionRight -> {
                                            touch()
                                            seekBy(SEEK_STEP_MS)
                                            true
                                        }
                                        Key.DirectionCenter, Key.Enter -> {
                                            touch()
                                            togglePlay()
                                            true
                                        }
                                        Key.DirectionUp, Key.DirectionDown -> {
                                            touch()
                                            runCatching { rootFocus.requestFocus() }
                                            true
                                        }
                                        else -> false
                                    }
                                }
                                .focusable(),
                        )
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

                // «أهداف أكتر» — شريط أفقي صغير تحت، وبيختفي لو مفيش أهداف تانية.
                if (others.isNotEmpty()) {
                    Column(
                        modifier = Modifier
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
    }
}

/** شريط تقدّم الهدف: خلفية + جزء ذهبي متحرك + مقبض، والوقت جنبه. */
@Composable
private fun GoalSeekBar(
    positionMs: Long,
    durationMs: Long,
    focused: Boolean,
    onScrubStart: () -> Unit,
    onScrub: (Long) -> Unit,
    onScrubEnd: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fraction = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    var dragTargetMs by remember { mutableStateOf<Long?>(null) }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(26.dp)
            .pointerInput(durationMs) {
                if (durationMs <= 0L) return@pointerInput
                detectDragGestures(
                    onDragStart = { offset ->
                        onScrubStart()
                        val f = if (size.width > 0) {
                            (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        val target = (f * durationMs).toLong()
                        dragTargetMs = target
                        onScrub(target)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val f = if (size.width > 0) {
                            (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        val target = (f * durationMs).toLong()
                        dragTargetMs = target
                        onScrub(target)
                    },
                    onDragEnd = {
                        val target = dragTargetMs ?: (fraction * durationMs).toLong()
                        dragTargetMs = null
                        onScrubEnd(target)
                    },
                    onDragCancel = {
                        val target = dragTargetMs ?: (fraction * durationMs).toLong()
                        dragTargetMs = null
                        onScrubEnd(target)
                    },
                )
            }
            .pointerInput(durationMs) {
                if (durationMs <= 0L) return@pointerInput
                detectTapGestures { offset ->
                    val f = if (size.width > 0) {
                        (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val target = (f * durationMs).toLong()
                    onScrubStart()
                    onScrub(target)
                    onScrubEnd(target)
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val trackHeight = if (focused) 10.dp else 8.dp
        val thumbSize = if (focused) 18.dp else 14.dp
        val shape = RoundedCornerShape(trackHeight / 2)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .background(Line, shape),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceAtLeast(0.02f))
                .height(trackHeight)
                .background(Gold, shape),
        )
        Box(
            modifier = Modifier
                .offset(x = (maxWidth - thumbSize) * fraction)
                .size(thumbSize)
                .background(if (focused) Gold else SoftWhite, CircleShape),
        )
    }
}

@Composable
private fun PlayerActionButton(
    label: String,
    primary: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Pill)
    val background = when {
        !enabled -> DeepNavy.copy(alpha = 0.45f)
        focused -> Gold.copy(alpha = 0.34f)
        primary -> Gold.copy(alpha = 0.24f)
        else -> DeepNavy.copy(alpha = 0.72f)
    }
    val borderColor = when {
        !enabled -> Line.copy(alpha = 0.4f)
        focused || primary -> Gold
        else -> Line
    }
    Box(
        modifier = modifier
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

/** كل مسارات التشغيل بالترتيب: الملف المحلي ← media_url ← sources ← alternatives ← telegram_link. */
private fun candidateUris(context: Context, clip: GoalClip): List<Uri> {
    val local = localFile(context, clip)?.let { Uri.fromFile(it) }
    val remote = clip.playbackUrls.map { Uri.parse(it) }
    return (listOfNotNull(local) + remote).distinct()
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
