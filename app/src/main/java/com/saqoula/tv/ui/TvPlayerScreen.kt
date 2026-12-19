package com.saqoula.tv.ui

import android.app.Activity
import android.net.Uri
import android.content.Context
import android.view.View
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import com.saqoula.tv.audio.SaqoulaAudio
import com.saqoula.tv.data.PlayerResume
import com.saqoula.tv.data.PlayerSource
import com.saqoula.tv.data.SourceAttempt
import com.saqoula.tv.data.StreamHealth
import com.saqoula.tv.ui.theme.AlertRedSoft
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaEase
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SoftWhite
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/** 0.60.0: خطوات التقديم/التأخير اللي بتتختار من قايمة «±ثواني» (10 / 30 / 60). */
private val PLAYER_SEEK_STEPS = listOf(10, 30, 60)

/** 0.60.0: خيارات مؤقت النوم بالدقايق. */
private val PLAYER_SLEEP_MINUTES = listOf(15, 30, 45, 60, 90)

/** 0.60.0: مدة حركة الشرايط واختفاء الإشعار الصغير. */
private const val PLAYER_CHROME_ANIM_MS = 200
private const val PLAYER_TOAST_MS = 2_000L

/** 0.53.0: سرعات العرض المتاحة بالدورة (0.75× → 2×). */
private val PLAYER_SPEEDS = listOf(1f, 1.25f, 1.5f, 2f, 0.75f)
private val PLAYER_SPEED_LABELS = listOf("1×", "1.25×", "1.5×", "2×", "0.75×")
private const val PLAYER_CHROME_MS = 3_000L
private const val AUDIO_UNSUPPORTED_NOTE = "الصوت مش مدعوم على الجهاز — فيديو بس"

/**
 * 0.52.0 — المشغل بقى يشرح بدل ما يطلع من الشاشة:
 * - رابط فيه `__pally_pwd__` (الباسورد متقريش من الخزنة) أو رابط فاضي: رسالة عربية
 *   واضحة على الشاشة من غير ما المشغل يحاول أصلًا.
 * - أي استثناء في تجهيز المصدر أو التشغيل بيتلقط ويعرض رسالة على الشاشة.
 * - «معلومات» بقى فيها: القناة، نوع المصدر (M3U/Xtream)، وأول 30 حرف من الرابط
 *   بعد إخفاء اليوزر والباسورد.
 * 0.53.0 — زرار «السرعة»: 1× / 1.25× / 1.5× / 2× / 0.75× بالدورة، والسرعة المختارة
 * بتترجع بعد أي إعادة بناء للمشغل (1004 أو ديكودر برمجي) وبتظهر في «معلومات».
 * 0.60.0 — أربع إضافات: مؤقت نوم (15/30/45/60/90 وإيقاف)، خطوة تقديم بتتختار
 * (10/30/60)، استكمال من المكان المحفوظ لكل قناة، وحركات (slide+fade 200ms
 * للشرايط، فوكس 1.06 + هالة ذهبية 120ms، وإشعار داخلي ثانيتين).
 */
private const val PLACEHOLDER_PASSWORD = "__pally_pwd__"
private const val MISSING_ACCOUNT_TEXT =
    "مش قادر يقرا بيانات الحساب — أعد إدخال الباسورد"
private const val MISSING_ACCOUNT_HINT =
    "افتح «القوايم» واحذف الحساب وأضفه تاني بكلمة السر الصح"
private const val EMPTY_URL_TEXT = "رابط القناة فاضي — حدّث القايمة وجرّب تاني"
private const val SOURCE_BUILD_TEXT = "مش قادر أجهّز القناة دي — جرّب قناة تانية"
private const val DEFAULT_ERROR_HINT = "مفيش صورة وصلت من المصدر — جرّب تاني أو اختار"

/** 0.63.0: رسالة مهلة التحميل — 15 ثانية من غير أول فريم. */
private const val ATTEMPT_SECONDS = 10
private const val MAX_ATTEMPTS = 12
private const val SLOW_SOURCE_TEXT = "القناة مش بترد (المصدر بطيء)"

// 0.92.0: shown while another server for the same channel is being tried.
private const val TRYING_OTHER_SOURCE = "القناة مش شغالة دلوقتي — بندوّر على سيرفر تاني"

// 0.92.0: real player user agent instead of the app name alone.
private const val PLAYER_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 11; Android TV) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/120.0.0.0 Safari/537.36 SaqoulaTV/0.92"

// Referer/Origin from the same host as the stream URL.
private fun refererHeaders(raw: String): Map<String, String> {
    val uri = runCatching { Uri.parse(raw.trim()) }.getOrNull() ?: return emptyMap()
    val scheme = uri.scheme ?: return emptyMap()
    val host = uri.host ?: return emptyMap()
    if (!scheme.startsWith("http") || host.isBlank()) return emptyMap()
    val origin = scheme + "://" + host
    return mapOf("Referer" to origin + "/", "Origin" to origin)
}

// Same URL over the other scheme (http <-> https).
private fun swappedScheme(raw: String): String? {
    val url = raw.trim()
    return when {
        url.startsWith("http://", ignoreCase = true) -> "https://" + url.substring(7)
        url.startsWith("https://", ignoreCase = true) -> "http://" + url.substring(8)
        else -> null
    }
}

private data class PlayerOption(val label: String, val group: TrackGroup?, val index: Int)

private val PLAYER_ASPECTS = listOf("تمديد", "ملء", "تكبير", "16:9", "4:3")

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

private fun isSoftwareDecoder(name: String): Boolean {
    val lower = name.lowercase(Locale.US)
    return lower.startsWith("c2.android") ||
        lower.startsWith("omx.google") ||
        lower.contains("sw.decoder") ||
        lower.contains("software")
}

/** 0.49.0: أخطاء مفيش دخل للفيديو فيها — أغلبها كوديك صوت مش مدعوم (AC3/EAC3/DTS). */
private fun isRuntimeOrCodecError(error: PlaybackException): Boolean =
    error.errorCode == PlaybackException.ERROR_CODE_FAILED_RUNTIME_CHECK ||
        error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
        error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED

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

/** شوية حاجات بنعرفها من شكل الرابط عشان سطر المعلومات. */
private fun looksLikeXtream(raw: String): Boolean {
    val lower = raw.lowercase(Locale.US)
    return lower.contains("get.php") || lower.contains("/live/") ||
        lower.contains("/movie/") || lower.contains("/series/") ||
        lower.contains("player_api") || lower.contains("username=")
}

private fun sourceKindLabel(raw: String): String =
    if (looksLikeXtream(raw)) "Xtream" else "M3U"

private val querySecret = Regex("(?i)(username|user|password|pass)=([^&]*)")
private val pathSecret = Regex("(?i)/(live|movie|series|timeshift)/([^/]+)/([^/]+)/")

/** أول 30 حرف من الرابط بعد إخفاء اليوزر والباسورد. */
private fun maskedUrl(raw: String): String {
    var text = querySecret.replace(raw) { match -> match.groupValues[1] + "=***" }
    text = pathSecret.replace(text) { match ->
        "/" + match.groupValues[1] + "/***/***/"
    }
    return if (text.length > 30) text.substring(0, 30) + "…" else text
}

/**
 * 0.81.0: طلب فتح المشغل. المشغل بقى شاشة route كاملة في MainActivity (Screen.Player)
 * بدل Dialog — الطلب بيتحط هنا وMainActivity بتفتح الشاشة وتقرأ [PlayerLaunch.active].
 */
data class PlayerRequest(
    val title: String,
    val url: String,
    val subtitle: String? = null,
    val isLive: Boolean = true,
    val closeLabel: String = "قناة تانية",
    val subtitleUrl: String? = null,
    val sources: List<PlayerSource> = emptyList(),
)

object PlayerLaunch {
    /** طلب لسه ما اتفتحش. */
    var request by mutableStateOf<PlayerRequest?>(null)

    /** المشغل اللي على الشاشة دلوقتي. */
    var active by mutableStateOf<PlayerRequest?>(null)

    fun open(request: PlayerRequest) {
        this.request = request
    }

    fun close() {
        active = null
    }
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
    sources: List<PlayerSource> = emptyList(),
    onOpenIptv: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    // 0.81.0: المشغل بقى شاشة route كاملة في MainActivity (مش Dialog) والتطبيق كله
    // ملء الشاشة من onCreate — فمفيش أي لمس لخصائص النافذة هنا ولا updateViewLayout.
    // ملء الشاشة (immersive sticky + cutout ALWAYS) بيتطبق مرة واحدة بعد أول فريم
    // من onRenderedFirstFrame — مفيش أي تعديل نافذة مع الضغط ولا مع إعادة الرسم.
    val fullscreenApplied = remember { booleanArrayOf(false) }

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

    // 0.81.0: مرجع عادي للـ PlayerView مش state — إظهار/إخفاء الشرايط مايعملش
    // recomposition للـ AndroidView ولا إعادة ربط للمشغل.
    val surfaceRef = remember { arrayOfNulls<PlayerView>(1) }
    var errorText by remember(url) { mutableStateOf<String?>(null) }
    var errorHint by remember(url) { mutableStateOf(DEFAULT_ERROR_HINT) }
    var errorCode by remember(url) { mutableStateOf<String?>(null) }
    var showCode by remember { mutableStateOf(false) }
    var hasFrame by remember(url) { mutableStateOf(false) }
    var isPlaying by remember(url) { mutableStateOf(false) }
    var ready by remember(url) { mutableStateOf(false) }
    var live by remember(url) { mutableStateOf(isLive) }
    var positionMs by remember(url) { mutableStateOf(0L) }
    var durationMs by remember(url) { mutableStateOf(0L) }
    var seekable by remember(url) { mutableStateOf(false) }
    var chromeVisible by remember { mutableStateOf(true) }
    var chromeKey by remember { mutableStateOf(0) }
    // 0.63.0: مفيش زرار متحدد في الأول — أول ضغطة بتظهر/تخفي الشرايط بس.
    var selectedBar by remember { mutableStateOf(-1) }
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
    // 0.53.0: سرعة العرض — مطلوبة في جرد الميزات وكانت ناقصة خالص.
    var speedIndex by remember { mutableStateOf(0) }
    var attempt by remember { mutableStateOf(0) }
    val plan = remember(url, sources, attempt) {
        val base = if (sources.isEmpty()) {
            listOf(PlayerSource("المصدر الأساسي", url.trim()))
        } else {
            sources.filter { it.url.isNotBlank() }
        }
        val ranked = StreamHealth.rank(context, base.distinctBy { it.url })
        val expanded = ArrayList<PlayerSource>(ranked.size * 2)
        ranked.forEach { item ->
            expanded.add(item)
            swappedScheme(item.url)?.let { alt ->
                if (expanded.none { it.url == alt }) {
                    expanded.add(PlayerSource(item.label + " " + alt.substringBefore(":"), alt))
                }
            }
        }
        expanded
    }
    val maxTries = remember(plan) {
        kotlin.math.min(plan.size, MAX_ATTEMPTS).coerceAtLeast(1)
    }
    var sourceIndex by remember(url) { mutableStateOf(0) }
    var tried by remember(url) { mutableStateOf<List<SourceAttempt>>(emptyList()) }
    var activeUrl by remember(url) { mutableStateOf(url.trim()) }
    var firstFrameMs by remember(url) { mutableStateOf(0L) }
    val openedAt = remember(url) { System.currentTimeMillis() }
    // 0.63.0: عدّاد التحميل بالثواني (15 ثانية رسالة، 30 ثانية رجوع تلقائي).
    var loadSeconds by remember(url) { mutableStateOf(0) }
    // 0.60.0: خطوة التقديم، مؤقت النوم، وقايمة/سؤال «تكمل من مكانك؟».
    var seekStepSeconds by remember { mutableStateOf(PLAYER_SEEK_STEPS.first()) }
    var seekMenuOpen by remember { mutableStateOf(false) }
    var timerMenuOpen by remember { mutableStateOf(false) }
    var sleepEndsAt by remember { mutableStateOf(0L) }
    var sleepRemainingMs by remember { mutableStateOf(0L) }
    var resumeAskMs by remember { mutableStateOf(0L) }
    var resumeAsked by remember(url) { mutableStateOf(false) }
    // 0.58.3: الترجمة الخارجية من وركر صاحب المشروع (بحث ← تنزيل SRT ← ربط بالميديا).
    var subsOpen by remember { mutableStateOf(false) }
    // 0.92.3: قايمة بدائل القناة جوه المشغل.
    var sourceMenuOpen by remember { mutableStateOf(false) }
    var subsLoading by remember { mutableStateOf(false) }
    var subsMessage by remember { mutableStateOf<String?>(null) }
    var subsHits by remember { mutableStateOf<List<SubtitleHit>>(emptyList()) }
    var subsIndex by remember { mutableStateOf(0) }
    val subsScope = rememberCoroutineScope()

    val rootFocus = remember { FocusRequester() }
    val listFocus = remember { FocusRequester() }
    val menuFocus = remember { FocusRequester() }

    fun videoWidth(): Int = runCatching { exo.videoSize.width }.getOrDefault(0)

    /** الرسالة الكبيرة بتظهر بس لو مفيش صورة خالص على الشاشة. */
    fun overlayAllowed(): Boolean {
        if (hasFrame || videoWidth() > 0) return false
        val playing = runCatching { exo.isPlaying }.getOrDefault(false)
        val state = runCatching { exo.playbackState }.getOrDefault(Player.STATE_IDLE)
        return !playing || state != Player.STATE_READY
    }

    fun errorCodeLine(error: PlaybackException): String =
        error.errorCodeName + " (" + error.errorCode + ")"

    fun togglePlay() {
        if (exo.isPlaying) {
            exo.pause()
        } else {
            if (exo.playbackState == Player.STATE_ENDED) exo.seekTo(0)
            exo.play()
        }
    }

    fun seekBy(delta: Long) {
        if (!seekable) {
            note = "القناة دي مباشرة — مفيش تقديم/تأخير"
            return
        }
        val max = if (durationMs > 0L) durationMs else Long.MAX_VALUE
        exo.seekTo((exo.currentPosition + delta).coerceIn(0L, max))
        positionMs = exo.currentPosition
        // 0.60.0: الإشعار بيعرض الخطوة الحقيقية (10/30/60) مش رقم ثابت.
        val step = kotlin.math.abs(delta) / 1000L
        note = if (delta > 0L) ltr("+$step") + " ثانية" else ltr("-$step") + " ثانية"
    }

    fun applyQuality(option: PlayerOption) {
        val params = trackSelector.buildUponParameters().clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        val group = option.group
        if (group != null) params.addOverride(TrackSelectionOverride(group, listOf(option.index)))
        trackSelector.setParameters(params.build())
        qualityChoice = option.label
    }

    fun applyAudio(option: PlayerOption) {
        val params = trackSelector.buildUponParameters().clearOverridesOfType(C.TRACK_TYPE_AUDIO)
        val group = option.group
        if (group != null) {
            params.setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            params.addOverride(TrackSelectionOverride(group, listOf(option.index)))
        }
        trackSelector.setParameters(params.build())
        audioChoice = option.label
    }

    fun applySubtitle(option: PlayerOption) {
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
    }

    fun applyAspect(index: Int) {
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
        val view = surfaceRef[0] ?: return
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
    LaunchedEffect(aspectIndex, ready) {
        if (ready) applyAspect(aspectIndex)
    }

    fun cycleQuality() {
        if (quality.isEmpty()) {
            note = "المصدر مش بيوفر جودات مختلفة"
            return
        }
        val options = listOf(PlayerOption("تلقائي", null, -1)) + quality
        val at = options.indexOfFirst { it.label == qualityChoice }.coerceAtLeast(0)
        val next = options[(at + 1) % options.size]
        applyQuality(next)
        note = "الجودة: ${next.label}"
    }

    fun cycleAudio() {
        if (audioOptions.isEmpty()) {
            note = "المصدر مش بيوفر مسارات صوت مختلفة"
            return
        }
        val options = listOf(PlayerOption("تلقائي", null, -1)) + audioOptions
        val at = options.indexOfFirst { it.label == audioChoice }.coerceAtLeast(0)
        val next = options[(at + 1) % options.size]
        audioOff = false
        applyAudio(next)
        note = "الصوت: ${next.label}"
    }

    fun cycleSubtitle() {
        if (textOptions.isEmpty()) {
            note = "المصدر مش بيوفر ترجمات"
            return
        }
        val options = listOf(PlayerOption("بدون", null, -1)) + textOptions
        val at = options.indexOfFirst { it.label == subtitleChoice }.coerceAtLeast(0)
        val next = options[(at + 1) % options.size]
        applySubtitle(next)
        note = "الترجمة: ${next.label}"
    }

    /** بينزّل الـSRT ويحفظه في الكاش وبيعيد بناء الميديا بترجمة عربية. */
    fun attachSubtitle(hit: SubtitleHit) {
        subsScope.launch {
            subsMessage = null
            val saved = runCatching { exo.currentPosition }.getOrDefault(0L)
            val file = SubtitleStore.download(context, hit.fileId)
            if (file == null) {
                subsMessage = SUBTITLE_UNAVAILABLE
                return@launch
            }
            val config = MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(file))
                .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                .setLanguage("ar")
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            val previous = exo.currentMediaItem?.localConfiguration?.subtitleConfigurations
                .orEmpty()
                .filter { existing -> existing.uri != config.uri }
            val item = MediaItem.Builder()
                .setUri(url.trim())
                .setSubtitleConfigurations(previous + config)
                .build()
            val applied = runCatching {
                exo.setMediaItem(item, true)
                exo.prepare()
                exo.seekTo(saved)
                exo.playWhenReady = true
            }.isSuccess
            if (applied) {
                subtitleChoice = hit.label()
                note = "الترجمة: " + hit.label()
                subsOpen = false
            } else {
                subsMessage = SUBTITLE_UNAVAILABLE
            }
        }
    }

    /** أول صف = مسارات القناة لو موجودة، بعده نتايج الوركر، وآخر صف إغلاق. */
    fun activateSubsRow(index: Int) {
        val embedded = if (textOptions.isEmpty()) 0 else 1
        if (embedded == 1 && index == 0) {
            cycleSubtitle()
            subsOpen = false
            return
        }
        val hit = subsHits.getOrNull(index - embedded)
        if (hit == null) {
            subsOpen = false
        } else {
            attachSubtitle(hit)
        }
    }

    fun cycleAspect() {
        aspectIndex = (aspectIndex + 1) % PLAYER_ASPECTS.size
        applyAspect(aspectIndex)
        note = "نسبة العرض: " + ltr(PLAYER_ASPECTS[aspectIndex])
    }

    /** 0.53.0: سرعة العرض بالدورة. */
    fun applySpeed() {
        runCatching { exo.setPlaybackSpeed(PLAYER_SPEEDS[speedIndex]) }
    }

    fun cycleSpeed() {
        speedIndex = (speedIndex + 1) % PLAYER_SPEEDS.size
        applySpeed()
        note = "السرعة: ${PLAYER_SPEED_LABELS[speedIndex]}"
    }

    /** 0.60.0: مؤقت النوم — من قايمة 15/30/45/60/90 أو «إيقاف المؤقت». */
    fun setSleepTimer(minutes: Int) {
        timerMenuOpen = false
        if (minutes <= 0) {
            sleepEndsAt = 0L
            sleepRemainingMs = 0L
            note = "المؤقت اتقفّل"
            return
        }
        sleepEndsAt = System.currentTimeMillis() + minutes * 60_000L
        sleepRemainingMs = minutes * 60_000L
        note = "المؤقت: " + ltr(minutes.toString()) + " دقيقة"
    }

    /** 0.60.0: خطوة التقديم/التأخير من قايمة 10/30/60. */
    fun setSeekStep(seconds: Int) {
        seekStepSeconds = seconds
        seekMenuOpen = false
        note = "التقديم بقى " + ltr("±$seconds") + " ثانية"
    }

    fun showInfo() {
        val size = runCatching {
            val video = exo.videoSize
            if (video.width > 0 && video.height > 0) ltr("${video.width}×${video.height}") else null
        }.getOrNull()
        val host = runCatching { Uri.parse(url).host.orEmpty() }.getOrDefault("")
        val parts = ArrayList<String>()
        // 0.52.0: سطر اللوج الثابت — القناة، نوع المصدر، وأول 30 حرف من الرابط مخفي.
        parts.add("القناة $title")
        parts.add("المصدر ${sourceKindLabel(url)}")
        parts.add("الرابط ${maskedUrl(activeUrl)}")
        parts.add("الصيغة " + if (activeUrl.lowercase(Locale.US).contains(".m3u8")) "HLS" else "TS")
        parts.add(if (firstFrameMs > 0L) "أول فريم وصل" else "أول فريم لسه")
        parts.add("من البدء " + ltr(playerClock(System.currentTimeMillis() - openedAt)))
        parts.add("المحاولة " + ltr((sourceIndex + 1).toString()) + " من " + ltr(maxTries.toString()))
        parts.add(if (live) "مباشر" else "مسجّل")
        if (!size.isNullOrBlank()) parts.add("الدقة $size")
        if (host.isNotBlank()) parts.add(host)
        videoMime?.let { parts.add("فيديو $it") }
        audioMime?.let { parts.add("صوت $it") }
        if (audioOff) parts.add("الصوت مقفول")
        parts.add("الجودة $qualityChoice")
        parts.add("العرض ${PLAYER_ASPECTS[aspectIndex]}")
        parts.add("السرعة ${PLAYER_SPEED_LABELS[speedIndex]}")
        parts.add("التقديم " + ltr("±$seekStepSeconds") + " ثانية")
        if (sleepEndsAt > 0L) parts.add("المؤقت " + ltr(playerClock(sleepRemainingMs)))
        // 0.63.0: الديكودر بيتقرر في المشغل نفسه (decoder fallback) — مفيش flag هنا.
        val code = errorCode
        if (code != null) parts.add("كود الخطأ $code")
        note = parts.joinToString(" • ")
    }

    fun failedSource(status: String) {
        val index = sourceIndex
        val source = plan.getOrNull(index) ?: plan.firstOrNull()
        val target = source?.url ?: activeUrl
        val label = source?.label ?: ("المصدر " + (index + 1))
        StreamHealth.markFailed(context, target)
        tried = tried + SourceAttempt(label, status)
        val next = index + 1
        if (next < plan.size && next < maxTries) {
            sourceIndex = next
            errorText = TRYING_OTHER_SOURCE
            errorHint = "بندوّر على سيرفر تاني لنفس القناة"
            errorCode = null
            note = "محاولة " + (next + 1) + " من " + maxTries
            activeUrl = plan[next].url
        } else {
            errorCode = status
            errorText = "القناة دي مش شغالة في قوايمك (جربت " + ltr(tried.size.toString()) + " مصدر)"
            errorHint = "اتجرب كل المصادر والجودات اللي عندك"
        }
    }

    fun activate(index: Int) {
        when (index) {
            11 -> {
                if (sources.size > 1) sourceMenuOpen = true else note = "مفيش بدائل تانية للقناة دي"
            }
            0 -> togglePlay()
            1 -> seekBy(-seekStepSeconds * 1000L)
            2 -> seekBy(seekStepSeconds * 1000L)
            3 -> seekMenuOpen = true
            4 -> timerMenuOpen = true
            5 -> cycleQuality()
            6 -> cycleAudio()
            7 -> subsOpen = true
            8 -> cycleAspect()
            9 -> cycleSpeed()
            else -> showInfo()
        }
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

    LaunchedEffect(exo, activeUrl, attempt) {
        SaqoulaAudio.stop()
        // 0.92.3: رسالة «بندوّر على سيرفر تاني» تفضل ظاهرة لحد ما أول فريم يوصل.
        val searchingOther = errorText == TRYING_OTHER_SOURCE
        if (!searchingOther) {
            errorText = null
            errorHint = DEFAULT_ERROR_HINT
        }
        showCode = false
        hasFrame = false
        ready = false
        val clean = activeUrl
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
            .setUserAgent(PLAYER_USER_AGENT)
            .setDefaultRequestProperties(refererHeaders(clean))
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
                // 0.92.1: مصدر ONE+ بيخدم ماستر بلاي‌ليست HLS بامتداد .css
                // (زي /assets/.../1325.css) — النوع بيتحدد من المحتوى مش من الاسم.
                lower.contains(".m3u8") || lower.contains(".css") ->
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
    LaunchedEffect(exo, activeUrl, attempt) {
        loadSeconds = 0
        while (true) {
            delay(1_000)
            if (hasFrame || videoWidth() > 0) {
                if (firstFrameMs == 0L) firstFrameMs = System.currentTimeMillis()
                StreamHealth.markOk(context, activeUrl)
                if (errorText == TRYING_OTHER_SOURCE) errorText = null
                break
            }
            loadSeconds += 1
            if (loadSeconds >= ATTEMPT_SECONDS) {
                failedSource(errorCode ?: ("مفيش فريم في " + ATTEMPT_SECONDS + " ثواني"))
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
                if (errorText == TRYING_OTHER_SOURCE) errorText = null
                // 0.81.0: ملء الشاشة مرة واحدة بس بعد أول فريم — مش مع أي ضغطة.
                if (!fullscreenApplied[0]) {
                    fullscreenApplied[0] = true
                    applyPlayerFullscreen(context)
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                val httpStatus = httpStatusOf(error)
                errorCode = if (httpStatus != null) "HTTP " + httpStatus else errorCodeLine(error)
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
                // 0.92.0: network/HTTP errors (403...) try the other servers first.
                val moreTries = sourceIndex + 1 < plan.size && sourceIndex + 1 < maxTries
                if (!codec && moreTries) {
                    failedSource(
                        if (httpStatus != null) "HTTP " + httpStatus else playbackErrorText(error),
                    )
                    errorText = TRYING_OTHER_SOURCE
                    errorHint = "بندوّر على سيرفر تاني لنفس القناة"
                    return
                }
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

    DisposableEffect(lifecycleOwner, exo) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) exo.pause()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 0.60.0: استكمال من مكانه — أول ما الملف يبقى قابل للتنقل بنسأل لو فيه موضع محفوظ.
    LaunchedEffect(exo, ready, seekable, url) {
        if (!ready || resumeAsked) return@LaunchedEffect
        if (!seekable || live) return@LaunchedEffect
        val saved = PlayerResume.position(context, url)
        resumeAsked = true
        if (saved <= 0L) return@LaunchedEffect
        if (durationMs > 0L && saved >= durationMs - 10_000L) {
            PlayerResume.clear(context, url)
            return@LaunchedEffect
        }
        resumeAskMs = saved
        runCatching { exo.pause() }
    }

    // 0.60.0: مؤقت النوم — عدّاد كل نص ثانية، ولما يخلص بيوقف ويقفل برسالة صغيرة.
    LaunchedEffect(sleepEndsAt) {
        if (sleepEndsAt <= 0L) {
            sleepRemainingMs = 0L
            return@LaunchedEffect
        }
        while (true) {
            val left = sleepEndsAt - System.currentTimeMillis()
            sleepRemainingMs = if (left > 0L) left else 0L
            if (left <= 0L) break
            delay(500)
        }
        sleepEndsAt = 0L
        runCatching { exo.pause() }
        note = "المؤقت خلص — وقفت التشغيل"
        delay(1_500)
        onClose()
    }

    // 0.63.0: عدّاد الموضع للتسجيلات بس — القناة المباشرة مش محتاجة لوب كل نص ثانية،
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

    LaunchedEffect(note) {
        if (note != null) {
            delay(PLAYER_TOAST_MS)
            note = null
        }
    }

    // 0.60.0: أول خيار في القايمة المفتوحة بياخد الفوكس عشان الريموت يشتغل على طول.
    LaunchedEffect(timerMenuOpen, seekMenuOpen, sourceMenuOpen, resumeAskMs) {
        if (timerMenuOpen || seekMenuOpen || sourceMenuOpen || resumeAskMs > 0L) {
            delay(60)
            runCatching { menuFocus.requestFocus() }
        }
    }

    // 0.58.3: أول 10 نتايج من وركر الترجمات لما الـoverlay يتفتح.
    LaunchedEffect(subsOpen) {
        if (!subsOpen) return@LaunchedEffect
        subsLoading = true
        subsMessage = null
        subsIndex = 0
        subsHits = SubtitleStore.search(title)
        if (subsHits.isEmpty()) subsMessage = SUBTITLE_UNAVAILABLE
        subsLoading = false
    }

    LaunchedEffect(chromeKey, hasFrame) {
        chromeVisible = true
        // 0.63.0: الشرايط ما بتختفيش قبل أول فريم ولا مع رسالة خطأ.
        if (errorText != null || !hasFrame) return@LaunchedEffect
        delay(PLAYER_CHROME_MS)
        if (!hasFrame) return@LaunchedEffect
        chromeVisible = false
        selectedBar = -1
    }

    LaunchedEffect(Unit) {
        delay(120)
        runCatching { rootFocus.requestFocus() }
    }

    LaunchedEffect(errorText) {
        if (errorText != null) {
            delay(120)
            runCatching { listFocus.requestFocus() }
        }
    }

    BackHandler {
        if (sourceMenuOpen) {
            sourceMenuOpen = false
        } else if (timerMenuOpen) {
            timerMenuOpen = false
        } else if (seekMenuOpen) {
            seekMenuOpen = false
        } else if (resumeAskMs > 0L) {
            resumeAskMs = 0L
        } else if (subsOpen) {
            subsOpen = false
        } else if (errorText != null) {
            if (hasFrame || runCatching { exo.isPlaying }.getOrDefault(false)) {
                errorText = null
            } else {
                onClose()
            }
        } else if (chromeVisible) {
            chromeVisible = false
        } else {
            onClose()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (errorText != null) return@onPreviewKeyEvent false
                // 0.58.0: الرجوع الأول بيخفي الشرائط، والتاني بيوقف ويعمل release
                // (onClose بيشيل المشغّل فبيتنفذ onDispose) ويرجع للقنوات.
                if (event.key == Key.Back) {
                    if (sourceMenuOpen) {
                        sourceMenuOpen = false
                    } else if (timerMenuOpen) {
                        timerMenuOpen = false
                    } else if (seekMenuOpen) {
                        seekMenuOpen = false
                    } else if (resumeAskMs > 0L) {
                        resumeAskMs = 0L
                    } else if (subsOpen) {
                        subsOpen = false
                    } else if (chromeVisible) {
                        chromeVisible = false
                    } else {
                        onClose()
                    }
                    return@onPreviewKeyEvent true
                }
                // 0.60.0: القوايم المفتوحة (المؤقت/الثواني/الاستكمال) بتاخد الريموت
                // بفوكس عادي على أزرارها، فسايبين الأسهم تعدي.
                if (timerMenuOpen || seekMenuOpen || sourceMenuOpen || resumeAskMs > 0L) {
                    return@onPreviewKeyEvent false
                }
                if (subsOpen) {
                    val total = subtitleRowCount(subsHits, textOptions.isNotEmpty())
                    when (event.key) {
                        Key.DirectionUp -> subsIndex = (subsIndex - 1 + total) % total
                        Key.DirectionDown -> subsIndex = (subsIndex + 1) % total
                        Key.DirectionCenter, Key.Enter -> activateSubsRow(subsIndex)
                        else -> return@onPreviewKeyEvent false
                    }
                    return@onPreviewKeyEvent true
                }
                // 0.63.0: أي ضغطة والشرايط مخفية = الشرايط تظهر بس. المشغل مايتلمسش.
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
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                    player = exo
                    surfaceRef[0] = this
                }
            },
            modifier = Modifier.fillMaxSize(),
            update = {},
        )

        // 0.88.4: الضغط باللمس على الشاشة يظهر/يخفي الشرايط بس — المشغل ما يتلمسش.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            if (errorText == null && !timerMenuOpen && !seekMenuOpen && !sourceMenuOpen && !subsOpen && resumeAskMs <= 0L) {
                                if (chromeVisible) {
                                    chromeVisible = false
                                    selectedBar = -1
                                } else {
                                    chromeKey += 1
                                }
                            }
                        },
                    )
                },
        )

        // 0.81.0: ربط المشغل بالعرض مرة واحدة لكل مشغل — من غير update.
        DisposableEffect(exo) {
            surfaceRef[0]?.player = exo
            onDispose { }
        }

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
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = errorHint,
                    color = Muted,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                )
                if (showCode) {
                    Text(
                        text = errorCode?.let { "كود الخطأ: $it" }.orEmpty(),
                        color = Gold,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                    )
                }
                if (tried.isNotEmpty()) {
                    Text(
                        text = "المصادر اللي اتجربت:",
                        color = SoftWhite,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        tried.forEach { item ->
                            Text(
                                text = item.label + " — " + item.status,
                                color = Muted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (sources.size > 1) {
                        ChipButton(label = "بدائل القناة", onAction = { sourceMenuOpen = true })
                    }
                    ChipButton(
                        label = "حاول تاني",
                        modifier = Modifier.focusRequester(listFocus),
                        onAction = {
                            errorText = null
                            errorCode = null
                            tried = emptyList()
                            sourceIndex = 0
                            activeUrl = plan.firstOrNull()?.url ?: url.trim()
                            attempt += 1
                        },
                    )
                    ChipButton(label = closeLabel, onAction = onClose)
                    onOpenIptv?.let { open ->
                        ChipButton(label = "افتح IPTV", onAction = open)
                    }
                    ChipButton(label = "معلومات", onAction = { showCode = true })
                }
            }
        } else if (!ready || !hasFrame) {
            // 0.63.0: «بيشتغل…» + سبينر ذهبي صغير + عدّاد ثواني عشان تعرف إنه بيحاول.
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GoldSpinner(size = 14.dp, stroke = 2.dp)
                        Text(
                            text = "  بيشتغل… (" + loadSeconds + " ث)",
                            color = SoftWhite,
                            fontSize = 16.sp,
                        )
                    }
                    Text(
                        text = title,
                        color = Gold,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "المصدر " + (plan.getOrNull(sourceIndex)?.label ?: "الأساسي"),
                        color = Muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                    if (maxTries > 1) {
                        Text(
                            text = "محاولة " + (sourceIndex + 1) + " من " + maxTries,
                            color = Muted,
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // 0.49.0: سطر صغير بدل الرسالة الكبيرة لما الصوت بس هو المشكلة.
        val sound = audioNote
        if (sound != null && problem == null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 48.dp)
                    .background(Color(0xCC000000), RoundedCornerShape(SaqoulaRadius.S))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text(
                    text = sound,
                    color = Gold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }

        // 0.60.0: الشرايط بتظهر وتختفي بـslide + fade في 200ms.
        AnimatedVisibility(
            visible = chromeVisible,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = fadeIn(tween(PLAYER_CHROME_ANIM_MS, easing = SaqoulaEase.standard)) +
                slideInVertically(tween(PLAYER_CHROME_ANIM_MS, easing = SaqoulaEase.standard)) { -it },
            exit = fadeOut(tween(PLAYER_CHROME_ANIM_MS, easing = SaqoulaEase.standard)) +
                slideOutVertically(tween(PLAYER_CHROME_ANIM_MS, easing = SaqoulaEase.standard)) { -it },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .background(Color(0xD9000000))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    AutoSizeText(
                        text = title,
                        color = SoftWhite,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    val second = subtitle.orEmpty()
                    if (second.isNotBlank()) {
                        AutoSizeText(
                            text = second,
                            color = Muted,
                            fontSize = 10.sp
                        )
                    }
                }
                if (live) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        PulseDot(dotSize = 6.dp)
                        Text(
                            text = "مباشر",
                            color = Live,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                } else {
                    Text(
                        text = ltr("${playerClock(positionMs)} / ${playerClock(durationMs)}"),
                        color = Gold,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
                if (sleepRemainingMs > 0L) {
                    Text(
                        text = "⏱ " + ltr(playerClock(sleepRemainingMs)),
                        color = Gold,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 8.dp),
                        maxLines = 1,
                    )
                }
                Text(
                    text = qualityChoice,
                    color = Gold,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(start = 8.dp),
                    maxLines = 1,
                )
            }
        }

        // 0.60.0: إشعار داخلي لأي تغيير (سرعة/مؤقت/جودة/تقديم) — بيختفي بعد ثانيتين
        // وبيبان حتى لو الشرايط مخفية.
        val hint = note
        AnimatedVisibility(
            visible = hint != null,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 44.dp),
            enter = fadeIn(tween(PLAYER_CHROME_ANIM_MS, easing = SaqoulaEase.standard)),
            exit = fadeOut(tween(PLAYER_CHROME_ANIM_MS, easing = SaqoulaEase.standard)),
        ) {
            Box(
                modifier = Modifier
                    .background(Color(0xCC000000), RoundedCornerShape(SaqoulaRadius.S))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text(
                    text = hint.orEmpty(),
                    color = Gold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                )
            }
        }

        AnimatedVisibility(
            visible = chromeVisible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(PLAYER_CHROME_ANIM_MS, easing = SaqoulaEase.standard)) +
                slideInVertically(tween(PLAYER_CHROME_ANIM_MS, easing = SaqoulaEase.standard)) { it },
            exit = fadeOut(tween(PLAYER_CHROME_ANIM_MS, easing = SaqoulaEase.standard)) +
                slideOutVertically(tween(PLAYER_CHROME_ANIM_MS, easing = SaqoulaEase.standard)) { it },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .background(Color(0xD9000000))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PlayerBarButton(
                    label = if (isPlaying) "إيقاف" else "تشغيل",
                    selected = selectedBar == 0,
                    onAction = { selectedBar = 0; activate(0) },
                )
                PlayerBarButton(
                    label = ltr("−${seekStepSeconds}ث"),
                    selected = selectedBar == 1,
                    onAction = { selectedBar = 1; activate(1) },
                )
                PlayerBarButton(
                    label = ltr("+${seekStepSeconds}ث"),
                    selected = selectedBar == 2,
                    onAction = { selectedBar = 2; activate(2) },
                )
                PlayerBarButton(
                    label = "±ثواني",
                    selected = selectedBar == 3 || seekMenuOpen,
                    onAction = { selectedBar = 3; activate(3) },
                )
                PlayerBarButton(
                    label = if (sleepEndsAt > 0L) "المؤقت " + ltr(playerClock(sleepRemainingMs)) else "المؤقت",
                    selected = selectedBar == 4 || timerMenuOpen,
                    onAction = { selectedBar = 4; activate(4) },
                )
                PlayerBarButton(
                    label = "الجودة",
                    selected = selectedBar == 5,
                    onAction = { selectedBar = 5; activate(5) },
                )
                PlayerBarButton(
                    label = "الصوت",
                    selected = selectedBar == 6,
                    onAction = { selectedBar = 6; activate(6) },
                )
                PlayerBarButton(
                    label = "الترجمة",
                    selected = selectedBar == 7,
                    onAction = { selectedBar = 7; activate(7) },
                )
                PlayerBarButton(
                    label = "نسبة العرض: " + ltr(PLAYER_ASPECTS[aspectIndex]),
                    selected = selectedBar == 8,
                    onAction = { selectedBar = 8; activate(8) },
                )
                PlayerBarButton(
                    label = "السرعة ${PLAYER_SPEED_LABELS[speedIndex]}",
                    selected = selectedBar == 9,
                    onAction = { selectedBar = 9; activate(9) },
                )
                PlayerBarButton(
                    label = "معلومات",
                    selected = selectedBar == 10,
                    onAction = { selectedBar = 10; activate(10) },
                )
                PlayerBarButton(
                    label = "البدائل",
                    selected = selectedBar == 11 || sourceMenuOpen,
                    onAction = { selectedBar = 11; activate(11) },
                )
            }
        }

        // 0.60.0: قايمة المؤقت، وقايمة خطوة التقديم، وسؤال «تكمل من مكانك؟».
        if (timerMenuOpen) {
            PlayerMenuOverlay(
                title = "مؤقت النوم",
                options = PLAYER_SLEEP_MINUTES.map { ltr(it.toString()) + " دقيقة" } + "إيقاف المؤقت",
                selected = -1,
                firstFocus = menuFocus,
                onPick = { index ->
                    if (index < PLAYER_SLEEP_MINUTES.size) {
                        setSleepTimer(PLAYER_SLEEP_MINUTES[index])
                    } else {
                        setSleepTimer(0)
                    }
                },
                onClose = { timerMenuOpen = false },
            )
        }

        if (seekMenuOpen) {
            PlayerMenuOverlay(
                title = "خطوة التقديم/التأخير",
                options = PLAYER_SEEK_STEPS.map { ltr("±$it") + " ثانية" },
                selected = PLAYER_SEEK_STEPS.indexOf(seekStepSeconds),
                firstFocus = menuFocus,
                onPick = { index -> setSeekStep(PLAYER_SEEK_STEPS[index]) },
                onClose = { seekMenuOpen = false },
            )
        }

        if (resumeAskMs > 0L) {
            PlayerMenuOverlay(
                title = "تكمل من " + ltr(playerClock(resumeAskMs)) + "؟",
                options = listOf("نعم، كمّل", "من الأول"),
                selected = 0,
                firstFocus = menuFocus,
                onPick = { index ->
                    val target = if (index == 0) resumeAskMs else 0L
                    if (index != 0) PlayerResume.clear(context, url)
                    runCatching {
                        exo.seekTo(target)
                        exo.play()
                    }
                    resumeAskMs = 0L
                    note = if (index == 0) "بنكمّل من " + ltr(playerClock(target)) else "من الأول"
                },
                onClose = {
                    resumeAskMs = 0L
                    runCatching { exo.play() }
                },
            )
        }

        // 0.92.3: قايمة بدائل القناة — أي سيرفر/نسخة تانية تتشغّل بضغطة.
        if (sourceMenuOpen) {
            val alternatives = remember(sources) { sources.distinctBy { it.url } }
            PlayerMenuOverlay(
                title = "بدائل القناة",
                options = alternatives.map { it.label },
                selected = -1,
                firstFocus = menuFocus,
                onPick = { index ->
                    sourceMenuOpen = false
                    val picked = alternatives.getOrNull(index)?.url
                    val planAt = plan.indexOfFirst { it.url == picked }
                    if (planAt >= 0) {
                        errorText = null
                        errorCode = null
                        tried = emptyList()
                        sourceIndex = planAt
                        activeUrl = plan[planAt].url
                    }
                },
                onClose = { sourceMenuOpen = false },
            )
        }

        if (subsOpen) {
            SubtitleOverlay(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 620.dp),
                hits = subsHits,
                loading = subsLoading,
                message = subsMessage,
                embeddedLabel = if (textOptions.isEmpty()) null else "مسارات القناة • " + ltr(textOptions.size.toString()),
                selected = subsIndex,
            )
        }
    }
}

/** 0.63.0: سبينر ذهبي صغير لشاشة التحميل — رسم بسيط من غير أي مكتبة زيادة. */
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

private const val PLAYER_BAR_COUNT = 12

/**
 * 0.60.0: زرار الشريط السفلي — فوكس بتكبير 1.06 وهالة ذهبية في 120ms (زي ما التصميم
 * بيطلب)، والاختيار الحالي بإطار ذهبي ثابت.
 */
@Composable
private fun PlayerBarButton(
    label: String,
    selected: Boolean,
    onAction: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val reduced = LocalReducedMotion.current
    val duration = if (reduced) 0 else 120
    val scale by animateFloatAsState(
        targetValue = if (focused && !reduced) 1.06f else 1f,
        animationSpec = tween(durationMillis = duration, easing = SaqoulaEase.standard),
        label = "playerBarScale",
    )
    val halo by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = tween(durationMillis = duration, easing = SaqoulaEase.standard),
        label = "playerBarHalo",
    )
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Box(
        modifier = Modifier
            .height(32.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .drawBehind {
                if (halo > 0.01f) {
                    val out = 3.dp.toPx() * halo
                    drawRoundRect(
                        color = Gold.copy(alpha = 0.45f * halo),
                        topLeft = Offset(-out, -out),
                        size = Size(size.width + out * 2f, size.height + out * 2f),
                        cornerRadius = CornerRadius(6.dp.toPx() + out, 6.dp.toPx() + out),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            }
            .background(
                if (selected) Gold.copy(alpha = 0.22f) else Color(0x33FFFFFF),
                shape,
            )
            .border(if (selected || focused) 2.dp else 1.dp, if (selected || focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onAction() }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected || focused) Gold else SoftWhite,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/**
 * 0.60.0: قايمة صغيرة وسط الشاشة (مؤقت النوم / خطوة التقديم / الاستكمال).
 * أول خيار بياخد الفوكس، والأسهم بتنقل عادي، و«قفل» أو زر الرجوع بيقفلها.
 */
@Composable
private fun PlayerMenuOverlay(
    title: String,
    options: List<String>,
    selected: Int,
    firstFocus: FocusRequester,
    onPick: (Int) -> Unit,
    onClose: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 260.dp, max = 420.dp)
                .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
                .border(1.dp, Gold.copy(alpha = 0.5f), RoundedCornerShape(SaqoulaRadius.M))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                AutoSizeText(
                    text = title,
                    color = Gold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                PlayerBarButton(label = "قفل", selected = false, onAction = onClose)
            }
            options.forEachIndexed { index, option ->
                var focused by remember { mutableStateOf(false) }
                val shape = RoundedCornerShape(SaqoulaRadius.S)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .then(if (index == 0) Modifier.focusRequester(firstFocus) else Modifier)
                        .background(
                            when {
                                focused -> Gold.copy(alpha = 0.18f)
                                index == selected -> Gold.copy(alpha = 0.10f)
                                else -> Color(0x1AFFFFFF)
                            },
                            shape,
                        )
                        .border(
                            if (focused) 2.dp else 1.dp,
                            if (focused || index == selected) Gold else Line,
                            shape,
                        )
                        .onFocusChanged { focused = it.isFocused }
                        .clickable { onPick(index) }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = option,
                        color = if (focused || index == selected) Gold else SoftWhite,
                        fontSize = 11.sp,
                        fontWeight = if (focused || index == selected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private fun httpStatusOf(error: Throwable?): Int? {
    var cause: Throwable? = error
    var guard = 0
    while (cause != null && guard < 6) {
        if (cause is HttpDataSource.InvalidResponseCodeException) return cause.responseCode
        cause = cause.cause
        guard += 1
    }
    return null
}

/**
 * 0.63.0: بيخلي نافذة المشغّل (نافذة الحوار اللي شايلاه) ملء الشاشة من الحافة للحافة.
 *
 * بيتنفذ مرة واحدة بس عند الفتح، وبيرجع على طول لو النافذة ملء الشاشة أصلًا — لأن
 * updateViewLayout مع كل ضغطة أو رسمة بيوقف الصورة على أجهزة ضعيفة زي mt5862.
 */
@Suppress("DEPRECATION")
/** 0.81.0: ملء الشاشة للمشغل — immersive sticky + cutout ALWAYS، مرة واحدة بعد أول فريم. */
private fun applyPlayerFullscreen(context: Context) {
    val activity = context.findPlayerActivity() ?: return
    runCatching {
        val window = activity.window
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}

/** المشغل ممكن يشتغل من الأكتيفيتي أو من Context ملفوف — بنطلع للأكتيفيتي. */
private fun Context.findPlayerActivity(): Activity? {
    var current: Context? = this
    while (current is android.content.ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
