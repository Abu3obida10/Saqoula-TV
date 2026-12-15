#!/usr/bin/env python3
# -*- coding: utf-8 -*-
import io

TV = "app/src/main/java/com/saqoula/tv/ui/TvPlayerScreen.kt"
CW = "app/src/main/java/com/saqoula/tv/ui/ChannelWatchRow.kt"


def rd(p):
    with io.open(p, encoding="utf-8") as f:
        return f.read()


def wr(p, t):
    with io.open(p, "w", encoding="utf-8", newline="\n") as f:
        f.write(t)


def sub(txt, old, new, label):
    if txt.count(old) != 1:
        raise SystemExit("ANCHOR x%d: %s" % (txt.count(old), label))
    return txt.replace(old, new, 1)


def cut(txt, start, end, new, label):
    if txt.count(start) != 1:
        raise SystemExit("START x%d: %s" % (txt.count(start), label))
    i = txt.index(start)
    j = txt.find(end, i + len(start))
    if j < 0:
        raise SystemExit("END missing: %s" % label)
    return txt[:i] + new + txt[j:]


def line(txt, prefix, new, label):
    if txt.count(prefix) != 1:
        raise SystemExit("LINE x%d: %s" % (txt.count(prefix), label))
    i = txt.index(prefix)
    j = txt.index("\n", i)
    return txt[:i] + new + txt[j:]


t = rd(TV)

t = sub(t, "import androidx.compose.animation.core.animateFloatAsState\n",
        "import androidx.compose.animation.core.LinearEasing\n"
        "import androidx.compose.animation.core.animateFloat\n"
        "import androidx.compose.animation.core.animateFloatAsState\n"
        "import androidx.compose.animation.core.infiniteRepeatable\n"
        "import androidx.compose.animation.core.rememberInfiniteTransition\n", "imp-anim")

t = sub(t, "import androidx.compose.foundation.background\n",
        "import androidx.compose.foundation.Canvas\n"
        "import androidx.compose.foundation.background\n", "imp-canvas")

t = sub(t, "import androidx.compose.foundation.layout.padding\n",
        "import androidx.compose.foundation.layout.padding\n"
        "import androidx.compose.foundation.layout.size\n", "imp-size")

t = sub(t, "import androidx.compose.ui.graphics.drawscope.Stroke\n",
        "import androidx.compose.ui.graphics.StrokeCap\n"
        "import androidx.compose.ui.graphics.drawscope.Stroke\n", "imp-cap")

t = sub(t, "import androidx.compose.ui.unit.dp\n",
        "import androidx.compose.ui.unit.Dp\n"
        "import androidx.compose.ui.unit.dp\n", "imp-dp")

t = sub(t, "\nprivate data class PlayerOption(",
        "\n/** 0.63.0: رسالة مهلة التحميل — 15 ثانية من غير أول فريم. */\n"
        "private const val SLOW_SOURCE_TEXT = \"القناة مش بترد (المصدر بطيء)\"\n"
        "\nprivate data class PlayerOption(", "const-slow")

t = cut(t,
        "    val hostView = LocalView.current\n",
        "    var surface by remember { mutableStateOf<PlayerView?>(null) }\n",
        '''    // 0.63.0: ملء الشاشة بيتطبق مرة واحدة بس عند الفتح — مفيش إعادة تطبيق مع الضغط
    // ولا مع إعادة الرسم. تغيير خصائص النافذة على جهاز ضعيف زي mt5862 بيوقف الصورة.
    val hostView = LocalView.current
    val fullscreenDone = remember(hostView) { booleanArrayOf(false) }
    DisposableEffect(hostView) {
        if (!fullscreenDone[0]) {
            fullscreenDone[0] = true
            makePlayerWindowFullscreen(hostView)
        }
        onDispose { }
    }

    val trackSelector = remember { DefaultTrackSelector(context) }
    // 0.63.0: المشغل بيتعمل مرة واحدة لكل قناة — مفيش إعادة بناء من ضغطة ولا من تغيير
    // نسبة العرض ولا من إعادة رسم. fallback الديكودر شغال في المشغل نفسه.
    var audioOff by remember(url) { mutableStateOf(false) }
    var audioNote by remember(url) { mutableStateOf<String?>(null) }
    var videoMime by remember(url) { mutableStateOf<String?>(null) }
    var audioMime by remember(url) { mutableStateOf<String?>(null) }

    val exo = remember(url) {
        val renderers = DefaultRenderersFactory(context).setEnableDecoderFallback(true)
        ExoPlayer.Builder(context, renderers).setTrackSelector(trackSelector).build()
    }

''', "create-player")

t = sub(t, "    var retries by remember(url) { mutableStateOf(0) }\n", "", "drop-retries")

t = line(t, "        if (software) parts.add(",
         "        // 0.63.0: الديكودر بيتقرر في المشغل نفسه (decoder fallback) — مفيش flag هنا.",
         "drop-software-info")

t = sub(t, "    var selectedBar by remember { mutableStateOf(0) }\n",
        "    // 0.63.0: مفيش زرار متحدد في الأول — أول ضغطة بتظهر/تخفي الشرايط بس.\n"
        "    var selectedBar by remember { mutableStateOf(-1) }\n", "selectedBar")

t = sub(t, "    var attempt by remember { mutableStateOf(0) }\n",
        "    var attempt by remember { mutableStateOf(0) }\n"
        "    // 0.63.0: عدّاد التحميل بالثواني (15 ثانية رسالة، 30 ثانية رجوع تلقائي).\n"
        "    var loadSeconds by remember(url) { mutableStateOf(0) }\n", "loadSeconds")

t = cut(t,
        "    fun applyAspect(index: Int) {\n",
        "    fun cycleQuality() {\n",
        '''    fun applyAspect(index: Int) {
        // 0.63.0: نسبة العرض بتتغير على المشغل نفسه (setVideoScalingMode) وعلى العرض،
        // من غير أي إعادة بناء للمشغل ومن غير setMediaItem — فالصورة ما بتتقطعش.
        runCatching {
            val scaling = if (index == 2) {
                C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
            } else {
                C.VIDEO_SCALING_MODE_SCALE_TO_FIT
            }
            exo.setVideoScalingMode(scaling)
        }
        val view = surface ?: return
        val frame = runCatching { view.getChildAt(0) as? AspectRatioFrameLayout }.getOrNull()
        when (index) {
            1 -> {
                view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                frame?.setAspectRatio(0f)
            }

            2 -> {
                view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                frame?.setAspectRatio(0f)
            }

            3 -> {
                view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                frame?.setAspectRatio(16f / 9f)
            }

            4 -> {
                view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                frame?.setAspectRatio(4f / 3f)
            }

            else -> {
                view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                frame?.setAspectRatio(0f)
            }
        }
    }

    // 0.63.0: «تمديد» بيتطبق مرة واحدة عند أول فريم — مفيش لوب كل نص ثانية.
    LaunchedEffect(aspectIndex, surface, ready) {
        if (ready) applyAspect(aspectIndex)
    }

''', "applyAspect")

t = cut(t,
        "    LaunchedEffect(exo, url, attempt, audioOff) {\n",
        "    DisposableEffect(lifecycleOwner, exo) {\n",
        '''    LaunchedEffect(exo, url, attempt) {
        SaqoulaAudio.stop()
        errorText = null
        errorHint = DEFAULT_ERROR_HINT
        showCode = false
        hasFrame = false
        ready = false
        val clean = url.trim()
        if (clean.isEmpty()) {
            errorHint = EMPTY_URL_TEXT
            errorText = EMPTY_URL_TEXT
            ready = true
            return@LaunchedEffect
        }
        if (clean.contains(PLACEHOLDER_PASSWORD)) {
            errorHint = MISSING_ACCOUNT_HINT
            errorText = MISSING_ACCOUNT_TEXT
            ready = true
            return@LaunchedEffect
        }
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("SaqoulaTV/0.63")
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(15_000)
            .setAllowCrossProtocolRedirects(true)
        val sourceFactory = DefaultDataSource.Factory(context, http)
        val builder = MediaItem.Builder().setUri(clean)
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
        // 0.63.0: نوع المصدر صريح: .m3u8 ← HLS، .ts ← Progressive، وغير كده Progressive.
        val lower = clean.lowercase(Locale.US)
        val source = runCatching {
            when {
                lower.contains(".m3u8") ->
                    HlsMediaSource.Factory(sourceFactory).createMediaSource(item)

                lower.contains(".ts") ->
                    ProgressiveMediaSource.Factory(sourceFactory).createMediaSource(item)

                else ->
                    ProgressiveMediaSource.Factory(sourceFactory).createMediaSource(item)
            }
        }.getOrNull()
        if (source == null) {
            errorText = SOURCE_BUILD_TEXT
            errorHint = "اتأكد من الرابط أو جرّب قناة تانية"
            ready = true
            return@LaunchedEffect
        }
        val started = runCatching {
            exo.setMediaSource(source)
            exo.playWhenReady = true
            exo.prepare()
        }.isSuccess
        if (!started) {
            errorText = SOURCE_BUILD_TEXT
            errorHint = "اتأكد من الرابط أو جرّب قناة تانية"
            ready = true
            return@LaunchedEffect
        }

        // 0.53.0: السرعة المختارة بتترجع بعد أي تحميل جديد.
        applySpeed()

        // 0.49.0: لو الصوت مقفول — الفيديو يكمل من غير تراك صوت خالص.
        if (audioOff) {
            trackSelector.setParameters(
                trackSelector.buildUponParameters()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build(),
            )
        }
        // 0.63.0: مفيش إعادة تحميل تلقائية — التحميل بيقف على «بيشتغل…» مع عدّاد،
        // وإعادة المحاولة بضغطة صريحة على «حاول تاني».
    }

    // 0.63.0: مهل التحميل: 15 ثانية من غير أول فريم ← «القناة مش بترد» + أزرار،
    // و30 ثانية من غير فريم ← رجوع تلقائي للقناة السابقة.
    LaunchedEffect(exo, url, attempt) {
        loadSeconds = 0
        while (true) {
            delay(1_000)
            if (hasFrame || videoWidth() > 0) break
            loadSeconds += 1
            if (loadSeconds == 15 && errorText == null) {
                errorCode = errorCode ?: "NO_FIRST_FRAME_15S"
                errorHint = "المصدر بطيء — جرّب تاني أو اختار قناة تانية"
                errorText = SLOW_SOURCE_TEXT
            }
            if (loadSeconds >= 30) {
                onClose()
                break
            }
        }
    }

    DisposableEffect(exo) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    ready = true
                    if (errorText != null && exo.isPlaying) errorText = null
                    // 0.63.0: الصورة ماشية — بنشيل سطر الصوت من غير أي إعادة بناء.
                    if (!audioOff && hasFrame) audioNote = null
                }
                if (playbackState == Player.STATE_ENDED) isPlaying = false
            }

            override fun onRenderedFirstFrame() {
                hasFrame = true
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                errorCode = errorCodeLine(error)
                val picture = hasFrame || videoWidth() > 0
                val codec = isRuntimeOrCodecError(error)

                // 0.63.0: خطأ كوديك والصورة موجودة ← نقفل تراك الصوت على المشغل نفسه،
                // من غير إعادة بناء ومن غير ما البث يتقطع.
                if (codec && !audioOff && picture) {
                    audioOff = true
                    audioNote = AUDIO_UNSUPPORTED_NOTE
                    runCatching {
                        trackSelector.setParameters(
                            trackSelector.buildUponParameters()
                                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                                .build(),
                        )
                    }
                    return
                }

                // 0.63.0: مفيش إعادة تحميل تلقائية — الرسالة بس، وإعادة المحاولة بضغطة.
                if (overlayAllowed()) {
                    errorHint = DEFAULT_ERROR_HINT
                    errorText = playbackErrorText(error)
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                quality = optionsOf(tracks, C.TRACK_TYPE_VIDEO)
                audioOptions = optionsOf(tracks, C.TRACK_TYPE_AUDIO)
                textOptions = optionsOf(tracks, C.TRACK_TYPE_TEXT)
                videoMime = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO }
                    ?.takeIf { it.length > 0 }
                    ?.getTrackFormat(0)?.sampleMimeType
                audioMime = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO }
                    ?.takeIf { it.length > 0 }
                    ?.getTrackFormat(0)?.sampleMimeType
            }
        }
        exo.addListener(listener)
        onDispose {
            exo.removeListener(listener)
            exo.release()
        }
    }

''', "load")

t = cut(t,
        "    LaunchedEffect(exo, ready) {\n",
        "    LaunchedEffect(note) {\n",
        '''    // 0.63.0: عدّاد الموضع للتسجيلات بس — القناة المباشرة مش محتاجة لوب كل نص ثانية،
    // واللوب ده كان بيسبب إعادة رسم مستمرة على جهاز 1 جيجا.
    LaunchedEffect(exo, ready, live) {
        if (!ready) return@LaunchedEffect
        if (!hasFrame && videoWidth() > 0) hasFrame = true
        while (!live) {
            positionMs = exo.currentPosition
            durationMs = runCatching { exo.duration }.getOrDefault(0L)
            seekable = runCatching { exo.isCurrentMediaItemSeekable }.getOrDefault(false)
            if (seekable) PlayerResume.save(context, url, positionMs, durationMs)
            live = runCatching { exo.isCurrentMediaItemLive }.getOrDefault(isLive)
            delay(1_000)
        }
    }

''', "poll")

t = cut(t,
        "    LaunchedEffect(chromeKey) {\n",
        "    LaunchedEffect(Unit) {\n",
        '''    LaunchedEffect(chromeKey, hasFrame) {
        chromeVisible = true
        // 0.63.0: الشرايط ما بتختفيش قبل أول فريم ولا مع رسالة خطأ.
        if (errorText != null || !hasFrame) return@LaunchedEffect
        delay(PLAYER_CHROME_MS)
        if (!hasFrame) return@LaunchedEffect
        chromeVisible = false
        selectedBar = -1
    }

''', "chrome")

t = cut(t,
        "                if (!chromeVisible) {\n",
        "                    else -> false\n                }\n",
        '''                // 0.63.0: أي ضغطة والشرايط مخفية = الشرايط تظهر بس. المشغل مايتلمسش.
                if (!chromeVisible) {
                    chromeKey += 1
                    return@onPreviewKeyEvent true
                }
                when (event.key) {
                    Key.DirectionLeft -> {
                        selectedBar = if (selectedBar < 0) {
                            0
                        } else if (rtl) {
                            (selectedBar + 1) % PLAYER_BAR_COUNT
                        } else {
                            (selectedBar - 1 + PLAYER_BAR_COUNT) % PLAYER_BAR_COUNT
                        }
                        chromeKey += 1
                        true
                    }

                    Key.DirectionRight -> {
                        selectedBar = if (selectedBar < 0) {
                            0
                        } else if (rtl) {
                            (selectedBar - 1 + PLAYER_BAR_COUNT) % PLAYER_BAR_COUNT
                        } else {
                            (selectedBar + 1) % PLAYER_BAR_COUNT
                        }
                        chromeKey += 1
                        true
                    }

                    // 0.63.0: الضغط على الشاشة بيغيّر الواجهة بس: مفيش زرار متحدد ←
                    // الشرايط تختفي، والتنفيذ بعد ما تحدد زرار بالأسهم.
                    Key.DirectionCenter, Key.Enter -> {
                        if (selectedBar in 0 until PLAYER_BAR_COUNT) {
                            activate(selectedBar)
                        } else {
                            chromeVisible = false
                        }
                        true
                    }

                    // زر التشغيل/الإيقاف في الريموت قصد صريح — بيوقف/يشغّل.
                    Key.MediaPlayPause -> {
                        togglePlay()
                        chromeKey += 1
                        true
                    }

                    Key.DirectionUp, Key.DirectionDown -> {
                        chromeKey += 1
                        true
                    }

''', "keys")

t = cut(t,
        "        } else if (!ready) {\n",
        "        // 0.49.0:",
        '''        } else if (!ready || !hasFrame) {
            // 0.63.0: «بيشتغل…» + سبينر ذهبي صغير + عدّاد ثواني عشان تعرف إنه بيحاول.
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GoldSpinner(size = 14.dp, stroke = 2.dp)
                    Text(
                        text = "  بيشتغل… " + loadSeconds + " ثانية",
                        color = SoftWhite,
                        fontSize = 16.sp,
                    )
                }
            }
        }

''', "loading-ui")

SPINNER = '''/** 0.63.0: سبينر ذهبي صغير لشاشة التحميل — رسم بسيط من غير أي مكتبة زيادة. */
@Composable
private fun GoldSpinner(size: Dp = 14.dp, stroke: Dp = 2.dp) {
    val reduced = LocalReducedMotion.current
    val transition = rememberInfiniteTransition(label = "playerSpinner")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(animation = tween(900, easing = LinearEasing)),
        label = "playerSpinnerAngle",
    )
    Canvas(modifier = Modifier.size(size)) {
        drawArc(
            color = Gold,
            startAngle = if (reduced) 0f else angle,
            sweepAngle = 280f,
            useCenter = false,
            style = Stroke(width = stroke.toPx(), cap = StrokeCap.Round),
        )
    }
}

'''
t = sub(t, "private const val PLAYER_BAR_COUNT = 11\n",
        SPINNER + "private const val PLAYER_BAR_COUNT = 11\n", "spinner")

FULLSCREEN = '''/**
 * 0.63.0: بيخلي نافذة المشغّل (نافذة الحوار اللي شايلاه) ملء الشاشة من الحافة للحافة.
 *
 * بيتنفذ مرة واحدة بس عند الفتح، وبيرجع على طول لو النافذة ملء الشاشة أصلًا — لأن
 * updateViewLayout مع كل ضغطة أو رسمة بيوقف الصورة على أجهزة ضعيفة زي mt5862.
 */
@Suppress("DEPRECATION")
private fun makePlayerWindowFullscreen(view: View) {
    val root = runCatching { view.rootView }.getOrNull() ?: return
    runCatching {
        if (root is android.view.ViewGroup) {
            root.setPadding(0, 0, 0, 0)
            root.fitsSystemWindows = false
        }
        root.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        val manager = view.context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val params = root.layoutParams as? WindowManager.LayoutParams ?: return
        val already = params.width == WindowManager.LayoutParams.MATCH_PARENT &&
            params.height == WindowManager.LayoutParams.MATCH_PARENT &&
            params.flags and WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS != 0
        if (already) return
        params.width = WindowManager.LayoutParams.MATCH_PARENT
        params.height = WindowManager.LayoutParams.MATCH_PARENT
        params.flags = params.flags or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        manager.updateViewLayout(root, params)
    }
}
'''
k = t.index("private fun makePlayerWindowFullscreen(view: View) {")
k = t.rindex("/**", 0, k)
t = t[:k] + FULLSCREEN

wr(TV, t)

c = rd(CW)

c = sub(c, "import androidx.compose.runtime.Composable\n",
        "import androidx.compose.runtime.Composable\n"
        "import androidx.compose.runtime.DisposableEffect\n", "cw-imp-disposable")

c = sub(c, "import androidx.compose.ui.Alignment\n",
        "import androidx.compose.ui.Alignment\n"
        "import androidx.compose.ui.ExperimentalComposeUiApi\n", "cw-imp-exp")

c = sub(c, "import androidx.compose.ui.platform.LocalContext\n",
        "import androidx.compose.ui.platform.LocalContext\n"
        "import androidx.compose.ui.platform.LocalView\n", "cw-imp-view")

c = sub(c, "import androidx.compose.ui.window.DialogProperties\n",
        "import androidx.compose.ui.window.DialogProperties\n"
        "import androidx.compose.ui.window.DialogWindowProvider\n", "cw-imp-dwp")

c = sub(c, "import androidx.tv.material3.Text\n",
        "import android.view.WindowManager\n"
        "import androidx.tv.material3.Text\n", "cw-imp-wm")

OLD_OVERLAY = '''@Composable
private fun FullScreenOverlay(onClose: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF06090F))) {
            content()
        }
    }
}'''

NEW_OVERLAY = '''/**
 * 0.63.0: حوار المشغل بيغطي الشاشة كلها — من غير حواف ولا أي جزء من الشاشة اللي ورا:
 * usePlatformDefaultWidth = false + decorFitsSystemWindows = false، والنافذة MATCH_PARENT
 * بـFLAG_LAYOUT_NO_LIMITS. بيتطبق مرة واحدة عند الفتح بس.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun FullScreenOverlay(onClose: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        val view = LocalView.current
        DisposableEffect(view) {
            runCatching {
                val window = (view.parent as? DialogWindowProvider)?.window
                if (window != null) {
                    window.setLayout(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT,
                    )
                    window.addFlags(
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    )
                    window.decorView.setPadding(0, 0, 0, 0)
                }
            }
            onDispose { }
        }
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF06090F))) {
            content()
        }
    }
}'''

c = sub(c, OLD_OVERLAY, NEW_OVERLAY, "cw-overlay")

wr(CW, c)
print("OK patched")
