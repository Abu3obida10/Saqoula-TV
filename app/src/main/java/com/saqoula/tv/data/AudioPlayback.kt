package com.saqoula.tv.data

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.saqoula.tv.audio.AudioPlaybackService

/** نوع القسم اللي المشغّل شغال عليه — بيحدد شكل شاشة المشغل. */
enum class AudioKind(val label: String) {
    QURAN("القرآن الكريم"),
    EBTH("الابتهالات"),
    WAAZ("الإنشاء والابتهالات"),
    RADIO("الإذاعات"),
    OTHER("المشغل الصوتي"),
}

/** مقطع واحد في المشغّل المشترك (قارئ / ابتهال / إذاعة / توشيح). */
data class AudioTrack(
    val key: String,
    val title: String,
    val subtitle: String? = null,
    val url: String,
    val fallbacks: List<String> = emptyList(),
    val kind: AudioKind = AudioKind.OTHER,
)

/**
 * حالة المشغّل المشترك — كل الشاشات بتقرأ منها الشريط السفلي والصفوف.
 * positionMs/durationMs بتتحدّث كل 400ms والقيمة بتاعت الإذاعات المباشرة
 * مالهاش مدة (durationMs = 0) فالشريط بيعرض «بث مباشر» بدل العدّاد.
 */
data class AudioState(
    val track: AudioTrack,
    val index: Int,
    val size: Int,
    val playing: Boolean = false,
    val loading: Boolean = true,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1f,
    val sleepEndsAtMs: Long = 0L,
    val error: String? = null,
) {
    val hasNext: Boolean get() = index < size - 1
    val hasPrevious: Boolean get() = index > 0
    val isLive: Boolean get() = track.kind == AudioKind.RADIO || durationMs <= 0L
}

/**
 * 0.88.0 — المشغّل الصوتي الموحّد للتطبيق كله (قرآن · ابتهالات · إذاعات).
 *
 * - ExoPlayer واحد مشترك + قايمة كاملة (playlist) بتحمّل المقطع الجاي تلقائيًا
 *   (prefetch) وبتنقل لوحده لما يخلص المقطع.
 * - MediaSession + AudioPlaybackService فالصوت بيكمل في الخلفية والإشعار ظاهر.
 * - مؤقّت نوم، سرعة تشغيل، تقديم/تأخير، وسحب شريط التقدّم.
 */
object AudioPlayback {

    private const val TICK_MS = 400L
    private const val ERROR_TEXT = "الرابط مش شغال دلوقتي. اضغط إعادة المحاولة"
    val SPEEDS: List<Float> = listOf(0.75f, 1f, 1.25f, 1.5f)

    private var appContext: Context? = null
    private var player: ExoPlayer? = null
    private var speed = 1f
    private var activeUrls: List<String> = emptyList()
    private var activeUrlIndex = 0

    var queueState by mutableStateOf<List<AudioTrack>>(emptyList())
        private set

    /** الحالة الحالية — null لما مفيش حاجة مفتوحة. */
    var state by mutableStateOf<AudioState?>(null)
        private set

    /** عدّاد فتح شاشة المشغل من أي شاشة. */
    var openRequest by mutableStateOf(0)
        private set

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            sync()
            checkSleep()
            val current = state
            if (current != null && (current.playing || current.sleepEndsAtMs > 0L)) {
                handler.postDelayed(this, TICK_MS)
            }
        }
    }

    /** لازم تتنادى مرة من الـActivity قبل أي تشغيل. */
    fun attach(context: Context) {
        if (appContext == null) appContext = context.applicationContext
    }

    fun requestOpenPlayer() {
        openRequest += 1
    }

    fun isCurrent(key: String): Boolean = state?.track?.key == key

    fun isPlaying(key: String): Boolean = state?.let { it.track.key == key && it.playing } ?: false

    /**
     * ضغطة على صف: بتحفظ قايمة الشاشة وبتبدأ من العنصر المضغوط على طول.
     * لو العنصر ده هو اللي شغال بالفعل، الضغطة بتعمل إيقاف/استكمال.
     */
    fun playList(tracks: List<AudioTrack>, startIndex: Int) {
        if (tracks.isEmpty()) return
        val target = startIndex.coerceIn(0, tracks.size - 1)
        val track = tracks[target]
        if (track.url.isBlank()) return
        queueState = tracks
        val current = state
        if (current != null && current.track.key == track.key && player != null) {
            if (current.index != target || current.size != tracks.size) {
                state = current.copy(index = target, size = tracks.size)
            }
            togglePlay()
            return
        }
        start(target)
    }

    /** اختيار عنصر من قايمة التشغيل الجانبية. */
    fun playIndex(target: Int) {
        if (queueState.isEmpty()) return
        val index = target.coerceIn(0, queueState.size - 1)
        val current = state
        if (current != null && current.index == index && player != null) {
            togglePlay()
        } else {
            start(index)
        }
    }

    fun togglePlay() {
        val current = state ?: return
        if (current.error != null) {
            retry()
            return
        }
        val media = player ?: return
        if (current.playing) {
            runCatching { media.pause() }
        } else {
            runCatching { media.play() }
        }
        state = current.copy(playing = !current.playing, loading = false)
        tick()
    }

    /** 0.90.52: إعادة محاولة تشغيل نفس المحطة/المقطع من أول رابط (بعد خطأ). */
    fun retry() {
        val current = state ?: return
        val context = appContext ?: return
        if (queueState.isEmpty()) return
        val index = current.index.coerceIn(0, queueState.size - 1)
        val track = queueState[index]
        activeUrls = (listOf(track.url) + track.fallbacks)
            .map { it.trim() }
            .filter { it.startsWith("http") }
            .distinct()
            .ifEmpty { listOf(track.url) }
        activeUrlIndex = 0
        prepareTrack(index, track, activeUrls[0])
        ensureService(context)
    }

    fun next() {
        val current = state ?: return
        val media = player ?: return
        if (current.index < queueState.size - 1) {
            runCatching { media.seekToNextMediaItem() }
            if (media.currentMediaItemIndex <= current.index) start(current.index + 1)
        } else {
            seekTo(0L)
        }
    }

    fun previous() {
        val current = state ?: return
        val media = player ?: return
        if (current.track.kind != AudioKind.RADIO && current.positionMs > 5_000L) {
            seekTo(0L)
        } else if (current.index > 0) {
            runCatching { media.seekToPreviousMediaItem() }
            if (media.currentMediaItemIndex >= current.index) start(current.index - 1)
        } else {
            seekTo(0L)
        }
    }

    fun seekBy(deltaMs: Long) {
        val current = state ?: return
        if (current.track.kind == AudioKind.RADIO) return
        seekTo(current.positionMs + deltaMs)
    }

    fun seekTo(positionMs: Long) {
        val media = player ?: return
        val current = state ?: return
        if (current.track.kind == AudioKind.RADIO && current.durationMs <= 0L) return
        val limit = if (current.durationMs > 0L) current.durationMs else Long.MAX_VALUE
        val target = positionMs.coerceIn(0L, limit)
        runCatching { media.seekTo(target) }
        state = current.copy(positionMs = target)
        tick()
    }

    fun setSpeed(value: Float) {
        val chosen = SPEEDS.firstOrNull { kotlin.math.abs(it - value) < 0.001f } ?: 1f
        speed = chosen
        runCatching { player?.setPlaybackParameters(PlaybackParameters(speed)) }
        state = state?.copy(speed = speed)
    }

    /** 0.75× → 1× → 1.25× → 1.5× → 0.75×. */
    fun cycleSpeed() {
        val at = SPEEDS.indexOfFirst { kotlin.math.abs(it - speed) < 0.001f }.let { if (it < 0) 1 else it }
        val next = SPEEDS[(at + 1) % SPEEDS.size]
        setSpeed(next)
    }

    /** مؤقّت النوم: دقائق معدودة، أو null للإلغاء. */
    fun setSleepMinutes(minutes: Int?) {
        val current = state ?: return
        val endsAt = if (minutes == null || minutes <= 0) {
            0L
        } else {
            System.currentTimeMillis() + minutes * 60_000L
        }
        state = current.copy(sleepEndsAtMs = endsAt)
        tick()
    }

    fun stop() {
        handler.removeCallbacks(ticker)
        val media = player
        player = null
        queueState = emptyList()
        state = null
        speed = 1f
        if (media != null) {
            runCatching { media.stop() }
            runCatching { media.release() }
        }
        appContext?.let { ctx ->
            runCatching { ctx.stopService(Intent(ctx, AudioPlaybackService::class.java)) }
        }
    }

    private fun start(target: Int) {
        val context = appContext ?: return
        if (queueState.isEmpty()) return
        val indexTarget = target.coerceIn(0, queueState.size - 1)
        val track = queueState[indexTarget]
        activeUrls = (listOf(track.url) + track.fallbacks)
            .map { it.trim() }
            .filter { it.startsWith("http") }
            .distinct()
            .ifEmpty { listOf(track.url) }
        activeUrlIndex = 0
        prepareTrack(indexTarget, track, activeUrls[0])
        ensureService(context)
    }

    /** يجهّز العنصر الحالي برابط محدد (الأصلي أو fallback) ويبدأ التشغيل. */
    private fun prepareTrack(indexTarget: Int, track: AudioTrack, url: String) {
        val context = appContext ?: return
        val media = ensurePlayer(context)
        state = AudioState(
            track = track.copy(url = url),
            index = indexTarget,
            size = queueState.size,
            speed = speed,
            sleepEndsAtMs = state?.sleepEndsAtMs ?: 0L,
        )
        val started = runCatching {
            val items = queueState.mapIndexed { i, item ->
                val uri = if (i == indexTarget) url else item.url
                MediaItem.Builder()
                    .setMediaId(item.key)
                    .setUri(uri)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(item.title)
                            .setArtist(item.subtitle.orEmpty())
                            .build(),
                    )
                    .build()
            }
            media.stop()
            media.setMediaItems(items, indexTarget, 0L)
            media.setPlaybackParameters(PlaybackParameters(speed))
            media.prepare()
            media.play()
        }
        if (started.isFailure) {
            if (activeUrlIndex + 1 < activeUrls.size) {
                activeUrlIndex += 1
                prepareTrack(indexTarget, track, activeUrls[activeUrlIndex])
            } else {
                fail()
            }
        } else {
            tick()
        }
    }

    /** 0.90.52: لو الرابط فشل يجرّب البدائل بالترتيب قبل ما يعلن خطأ. */
    private fun tryNextFallback(): Boolean {
        val current = state ?: return false
        if (activeUrlIndex + 1 >= activeUrls.size) return false
        activeUrlIndex += 1
        val index = current.index.coerceIn(0, (queueState.size - 1).coerceAtLeast(0))
        val track = queueState.getOrNull(index) ?: current.track
        prepareTrack(index, track, activeUrls[activeUrlIndex])
        return true
    }

    private fun ensureService(context: Context) {
        runCatching {
            context.startForegroundService(Intent(context, AudioPlaybackService::class.java))
        }
    }

    private fun ensurePlayer(context: Context): ExoPlayer {
        player?.let { return it }
        val media = ExoPlayer.Builder(context).build()
        media.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                val current = state ?: return
                when (playbackState) {
                    Player.STATE_BUFFERING -> state = current.copy(loading = true)
                    Player.STATE_READY -> {
                        val duration = media.duration
                        state = current.copy(
                            loading = false,
                            playing = media.isPlaying,
                            durationMs = if (duration > 0L) duration else 0L,
                            error = null,
                        )
                        tick()
                    }
                    Player.STATE_ENDED -> {
                        state = current.copy(
                            playing = false,
                            loading = false,
                            positionMs = current.durationMs,
                        )
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                val current = state ?: return
                state = current.copy(
                    playing = isPlaying,
                    loading = if (isPlaying) false else current.loading,
                )
                tick()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val current = state ?: return
                val newIndex = media.currentMediaItemIndex
                if (newIndex in queueState.indices && queueState[newIndex].key != current.track.key) {
                    val newTrack = queueState[newIndex]
                    activeUrls = (listOf(newTrack.url) + newTrack.fallbacks)
                        .map { it.trim() }
                        .filter { it.startsWith("http") }
                        .distinct()
                        .ifEmpty { listOf(newTrack.url) }
                    activeUrlIndex = 0
                    state = current.copy(
                        track = queueState[newIndex],
                        index = newIndex,
                        size = queueState.size,
                        loading = true,
                        positionMs = 0L,
                        durationMs = 0L,
                        error = null,
                    )
                    tick()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!tryNextFallback()) fail()
            }
        })
        player = media
        return media
    }

    /** للمشغّل في الخدمة (MediaSession) — نفس الـExoPlayer الواحد. */
    internal fun playerForService(context: Context): Player {
        attach(context)
        return ensurePlayer(context)
    }

    private fun sync() {
        val media = player ?: return
        val current = state ?: return
        val duration = media.duration
        state = current.copy(
            positionMs = media.currentPosition.coerceAtLeast(0L),
            durationMs = if (duration > 0L) duration else 0L,
            playing = media.isPlaying,
        )
    }

    private fun checkSleep() {
        val current = state ?: return
        if (current.sleepEndsAtMs > 0L && System.currentTimeMillis() >= current.sleepEndsAtMs) {
            runCatching { player?.pause() }
            state = current.copy(playing = false, sleepEndsAtMs = 0L)
        }
    }

    private fun tick() {
        handler.removeCallbacks(ticker)
        val current = state ?: return
        if (current.playing || current.sleepEndsAtMs > 0L) {
            handler.postDelayed(ticker, TICK_MS)
        }
    }

    private fun fail() {
        state = state?.copy(playing = false, loading = false, error = ERROR_TEXT)
        handler.removeCallbacks(ticker)
    }
}
