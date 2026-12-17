package com.saqoula.tv.ui

import android.content.Context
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
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * 0.89.0 — مشغّل أهداف المباريات ملء الشاشة + مشغّل ذكي بكل البدائل:
 *
 * - الترتيب: media_url ← sources[] ← alternatives[] ← telegram_link / أي لينك بديل
 *   (المصادر بتتقرا من goal_clips.json لكل هدف، ولو الشبكة فشلت بيجرّب media_url وpost_url).
 *   أول مصدر يشتغل يتشغّل؛ ولو واحد فشل ينتقل للتاني بهدوء من غير رسالة خطأ.
 * - بوستات تليجرام بتتحوّل لرابط الفيديو المباشر من صفحة embed، فلو الـCDN مات
 *   المشغل بيكمّل من تليجرام لوحده.
 * - تحت شارة المصدر: «من <المصدر>» + عدّاد المصادر + زر «بدائل تانية» لو فيه أكتر من واحد.
 * - «حاول تاني» يبدأ من أول المصادر مش نفس اللينك.
 * - تحكم كامل بالريموت: تشغيل/إيقاف · -10 ثواني · +10 ثواني · السابق/التالي ·
 *   شريط تقدّم ذهبي + الوقت LTR، والضغط يظهر/يخفي التحكم من غير ما يوقف البث.
 */

private const val PLAYER_BLACK = 0xFF05080F
private const val SEEK_STEP_MS = 10_000L
private const val RAW_BASE = "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/"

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

    var candidates by remember(current.id) { mutableStateOf<List<ClipSource>>(emptyList()) }
    var sourcesReady by remember(current.id) { mutableStateOf(false) }
    var sourceIndex by remember(current.id) { mutableStateOf(0) }
    var attempt by remember(current.id) { mutableStateOf(0) }
    var failed by remember(current.id) { mutableStateOf(false) }
    var loading by remember(current.id) { mutableStateOf(true) }
    var isPlaying by remember(current.id) { mutableStateOf(true) }
    var durationMs by remember(current.id) { mutableStateOf(0L) }
    var positionMs by remember(current.id) { mutableStateOf(0L) }
    var controlsVisible by remember(current.id) { mutableStateOf(true) }

    val exo = remember(current.id) { ExoPlayer.Builder(context).build() }

    LaunchedEffect(current.id) {
        val remote = withContext(Dispatchers.IO) { loadRemoteSources(current.id) }
        candidates = mergeSources(current, remote)
        sourcesReady = true
    }

    LaunchedEffect(current.id, attempt, sourceIndex, candidates, sourcesReady) {
        if (!sourcesReady) return@LaunchedEffect
        failed = false
        loading = true
        positionMs = 0L
        durationMs = 0L
        controlsVisible = true
        runCatching { SaqoulaAudio.stop() }
        val source = candidates.getOrNull(sourceIndex)
        if (source == null) {
            loading = false
            failed = true
            return@LaunchedEffect
        }
        runCatching {
            exo.stop()
            exo.clearMediaItems()
        }
        val direct = withContext(Dispatchers.IO) { resolveDirect(source) }
        if (direct.isNullOrBlank()) {
            if (sourceIndex < candidates.lastIndex) {
                sourceIndex += 1
            } else {
                loading = false
                failed = true
            }
            return@LaunchedEffect
        }
        runCatching {
            exo.setMediaItem(MediaItem.fromUri(direct))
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
                if (sourceIndex < candidates.lastIndex) {
                    sourceIndex += 1
                } else {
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

    val activeSource = candidates.getOrNull(sourceIndex)
    val sourceLabel = activeSource?.label?.trim()?.takeIf { it.isNotEmpty() }
        ?: activeSource?.host?.trim()?.takeIf { it.isNotEmpty() }
        ?: current.channel?.trim().orEmpty()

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
                        text = "جرّبنا كل المصادر المتاحة — ممكن الفيديو اتشال أو النت قطع",
                        color = Muted,
                        fontSize = 12.sp,
                    )
                    WatchNowButton(
                        label = "حاول تاني",
                        onClick = {
                            sourceIndex = 0
                            attempt += 1
                        },
                    )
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
                    text = if (sourceLabel.isNotEmpty()) "بيحمّل من $sourceLabel…" else "بيحمّل الهدف…",
                    color = Live,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        if (controlsVisible) {
            // الشريط العلوي: رجوع + العنوان + شارة المصدر + عدّاد المصادر + بدائل تانية.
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
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text(
                        text = refLtr(ltrNumbersIn(current.titleLine())),
                        color = Gold,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (sourceLabel.isNotEmpty()) {
                            Text(
                                text = "من $sourceLabel",
                                color = Muted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (candidates.isNotEmpty()) {
                            Text(
                                text = ltr("${sourceIndex + 1}/${candidates.size} مصادر"),
                                color = Muted,
                                fontSize = 11.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
                if (candidates.size > 1) {
                    WatchNowButton(
                        label = "بدائل تانية",
                        compact = true,
                        onClick = { sourceIndex = (sourceIndex + 1) % candidates.size },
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

        // «أهداف أكتر» — شريط أفقي صغير تحت، وبيختفي لو مفيش أهداف تانية.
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

/** زرار ذهبي صغير بيتنقل بالريموت — «شاهد الآن» / «حاول تاني» / «بدائل تانية». */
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

/** يبني قائمة المصادر بالترتيب: media_url ← sources[] ← alternatives[] ← telegram_link. */
private data class ClipSource(
    val type: String = "web",
    val url: String = "",
    val label: String? = null,
    val host: String? = null,
)

private fun mergeSources(clip: GoalClip, remote: List<ClipSource>): List<ClipSource> {
    val out = LinkedHashMap<String, ClipSource>()
    fun add(source: ClipSource?) {
        val raw = source?.url?.trim().orEmpty()
        if (raw.isEmpty()) return
        val url = absoluteUrl(raw)
        val key = url.substringBefore('#').trimEnd('/').lowercase()
        if (!out.containsKey(key)) out[key] = source!!.copy(url = url)
    }

    clip.mediaUrl?.trim()?.takeIf { it.isNotEmpty() }?.let { media ->
        val url = absoluteUrl(media)
        val type = when {
            media.startsWith("docs/") || media.startsWith("assets/") -> "local"
            media.lowercase().contains(".mp4") || media.contains(".m3u8") -> "cdn"
            else -> "video"
        }
        val label = clip.channel?.trim()?.takeIf { it.isNotEmpty() } ?: hostOf(url)
        add(ClipSource(type = if (url.contains("t.me/")) "telegram" else type, url = url, label = label, host = hostOf(url)))
    }
    remote.forEach { add(it) }
    clip.postUrl?.trim()?.takeIf { it.isNotEmpty() }?.let { link ->
        val url = absoluteUrl(link)
        val label = clip.channel?.trim()?.takeIf { it.isNotEmpty() } ?: "تليجرام"
        add(ClipSource(type = "telegram", url = url, label = label, host = hostOf(url)))
    }
    return out.values.toList()
}

/** يقرا sources[] و alternatives[] و telegram_link لهدف واحد من goal_clips.json (كاش دقيقة). */
private fun loadRemoteSources(clipId: String): List<ClipSource> {
    val now = System.currentTimeMillis()
    synchronized(sourcesCacheLock) {
        if (sourcesCacheMap.isNotEmpty() && now - sourcesCacheAt < 60_000L) {
            return sourcesCacheMap[clipId].orEmpty()
        }
    }
    var connection: HttpURLConnection? = null
    val map = HashMap<String, List<ClipSource>>()
    try {
        val url = RAW_BASE + "docs/data/goal_clips.json"
        connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("User-Agent", "SaqoulaTV")
        }
        if (connection.responseCode !in 200..299) return emptyList()
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        val root = JSONObject(body)
        val items = root.optJSONArray("items") ?: JSONArray()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val id = item.optString("id").trim()
            if (id.isEmpty()) continue
            val list = ArrayList<ClipSource>()
            list += parseSourceArray(item.optJSONArray("sources"))
            list += parseSourceArray(item.optJSONArray("alternatives"))
            val tg = item.optString("telegram_link").trim()
            if (tg.isNotEmpty() && tg != "null") {
                list += ClipSource(type = "telegram", url = absoluteUrl(tg), label = item.optString("channel"), host = hostOf(absoluteUrl(tg)))
            }
            map[id] = list
        }
        synchronized(sourcesCacheLock) {
            sourcesCacheMap = map
            sourcesCacheAt = now
        }
        return map[clipId].orEmpty()
    } catch (error: Exception) {
        return emptyList()
    } finally {
        connection?.disconnect()
    }
}

private fun parseSourceArray(array: JSONArray?): List<ClipSource> {
    if (array == null) return emptyList()
    val out = ArrayList<ClipSource>()
    for (i in 0 until array.length()) {
        when (val raw = array.opt(i)) {
            is JSONObject -> {
                val url = raw.optString("url").trim().takeIf { it.isNotEmpty() && it != "null" } ?: continue
                val absolute = absoluteUrl(url)
                val type = raw.optString("type").trim().takeIf { it.isNotEmpty() && it != "null" } ?: guessType(absolute)
                out += ClipSource(
                    type = type,
                    url = absolute,
                    label = raw.optString("label").trim().takeIf { it.isNotEmpty() && it != "null" },
                    host = raw.optString("host").trim().takeIf { it.isNotEmpty() && it != "null" } ?: hostOf(absolute),
                )
            }
            is String -> {
                val url = raw.trim()
                if (url.isNotEmpty() && url != "null") {
                    val absolute = absoluteUrl(url)
                    out += ClipSource(type = guessType(absolute), url = absolute, host = hostOf(absolute))
                }
            }
        }
    }
    return out
}

private fun guessType(url: String): String {
    val lower = url.lowercase()
    return when {
        lower.contains("t.me/") || lower.contains("telegram.me/") -> "telegram"
        lower.contains("youtube.com") || lower.contains("youtu.be") -> "youtube"
        lower.contains("x.com/") || lower.contains("twitter.com/") -> "x"
        lower.contains("docs/assets/") -> "local"
        lower.endsWith(".mp4") || lower.contains(".mp4?") || lower.contains(".m3u8") -> "video"
        else -> "web"
    }
}

private val sourcesCacheLock = Any()
@Volatile private var sourcesCacheAt = 0L
@Volatile private var sourcesCacheMap: Map<String, List<ClipSource>> = emptyMap()

private fun absoluteUrl(raw: String): String {
    val url = raw.trim()
    if (url.startsWith("http://") || url.startsWith("https://")) return url
    if (url.startsWith("docs/") || url.startsWith("assets/")) return RAW_BASE + url.trimStart('/')
    if (url.startsWith("t.me/") || url.startsWith("telegram.me/")) return "https://$url"
    if (url.startsWith("//")) return "https:$url"
    return url
}

private fun hostOf(url: String): String? {
    val cleaned = url.substringAfter("://", url).substringBefore('/').lowercase()
    return cleaned.takeIf { it.isNotBlank() && it.contains('.') }
}

/**
 * الفيديو المباشر يفضل زي ما هو. بوست تليجرام بنجيب منه رابط الفيديو المباشر
 * من صفحة الـembed بدل ما نعرض رسالة خطأ — فلو الـCDN مات المشغل يكمّل من تليجرام.
 */
private fun resolveDirect(source: ClipSource): String? {
    val url = absoluteUrl(source.url)
    val isTelegram = source.type.equals("telegram", ignoreCase = true) ||
        url.contains("t.me/") || url.contains("telegram.me/")
    if (!isTelegram) return url

    val post = url.replace("telegram.me/", "t.me/").substringBefore("?").trimEnd('/')
    val embed = "$post?embed=1&mode=tme"
    var connection: HttpURLConnection? = null
    return try {
        connection = (URL(embed).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 7_000
            readTimeout = 7_000
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 11) SaqoulaTV")
            setRequestProperty("Accept-Language", "ar,en;q=0.8")
        }
        if (connection.responseCode !in 200..299) return null
        val html = connection.inputStream.bufferedReader().use { it.readText() }
        val patterns = listOf(
            Regex("<video[^>]+src=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE),
            Regex("[\"'](https?://[^\"']+\\.(?:mp4|m3u8|webm)(?:\\?[^\"']*)?)[\"']", RegexOption.IGNORE_CASE),
            Regex("contentUrl[\"']?\\s*[:=]\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE),
        )
        patterns.firstNotNullOfOrNull { regex ->
            regex.find(html)?.groupValues?.getOrNull(1)?.replace("\\/", "/")
        }
    } catch (error: Exception) {
        null
    } finally {
        connection?.disconnect()
    }
}
