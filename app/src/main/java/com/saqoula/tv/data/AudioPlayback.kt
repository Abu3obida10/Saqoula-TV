package com.saqoula.tv.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

/** مقطع واحد في المشغّل المشترك (قارئ / ابتهال / إذاعة / محاضرة). */
data class AudioTrack(
    val key: String,
    val title: String,
    val subtitle: String? = null,
    val url: String,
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
    val error: String? = null,
) {
    val hasNext: Boolean get() = index < size - 1
    val hasPrevious: Boolean get() = index > 0
}

/**
 * 0.64.0 — المشغّل الصوتي الموحّد للتطبيق كله.
 *
 * - مشغّل واحد بس (ExoPlayer) عايش في الـobject، فالصوت بيكمل وانت بتتنقل بين
 *   الشاشات (الشاشات مبقتش بتنده stop في onDispose)، وبيفضل واحد على جهاز 1 جيجا.
 * - كل ضغطة على صف بتحضّر قايمة الشاشة كلها + العنصر المضغوط، فـ«التالي/السابق»
 *   بيمشوا في نفس القايمة.
 * - مفيش Service ولا تشغيل في الخلفية: MainActivity بيفرّغ المشغّل لما التطبيق
 *   يخرج من الشاشة (onStop).
 * - كل الأعطال بتتحول لرسالة عربية قصيرة في الحالة بدل ما التطبيق يقع.
 */
object AudioPlayback {

    private const val TICK_MS = 400L
    private const val ERROR_TEXT = "الرابط مش شغال دلوقتي"
    private val SPEEDS = listOf(1f, 1.25f, 1.5f, 0.75f)

    private var appContext: Context? = null
    private var player: ExoPlayer? = null
    private var queue: List<AudioTrack> = emptyList()
    private var index = 0
    private var speed = 1f

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            sync()
            if (state?.playing == true) handler.postDelayed(this, TICK_MS)
        }
    }

    /** الحالة الحالية — null لما مفيش حاجة مفتوحة. */
    var state by mutableStateOf<AudioState?>(null)
        private set

    /** لازم تتنادى مرة من الـActivity قبل أي تشغيل. */
    fun attach(context: Context) {
        if (appContext == null) appContext = context.applicationContext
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
        queue = tracks
        val current = state
        if (current != null && current.track.key == track.key && player != null) {
            togglePlay()
            return
        }
        start(target)
    }

    fun togglePlay() {
        val media = player ?: return
        val current = state ?: return
        if (current.playing) {
            runCatching { media.pause() }
        } else {
            runCatching { media.play() }
        }
        state = current.copy(playing = !current.playing, loading = false)
        tick()
    }

    fun next() {
        val current = state ?: return
        if (current.hasNext) start(current.index + 1) else seekTo(0L)
    }

    fun previous() {
        val current = state ?: return
        if (current.index > 0) start(current.index - 1) else seekTo(0L)
    }

    fun seekBy(deltaMs: Long) {
        val current = state ?: return
        seekTo(current.positionMs + deltaMs)
    }

    fun seekTo(positionMs: Long) {
        val media = player ?: return
        val current = state ?: return
        val limit = if (current.durationMs > 0L) current.durationMs else Long.MAX_VALUE
        val target = positionMs.coerceIn(0L, limit)
        runCatching { media.seekTo(target) }
        state = current.copy(positionMs = target)
        tick()
    }

    /** 1× ← 1.25× ← 1.5× ← 0.75× ← 1× (للمحاضرات والسور الطويلة). */
    fun cycleSpeed() {
        val at = SPEEDS.indexOf(speed).let { if (it < 0) 0 else it }
        speed = SPEEDS[(at + 1) % SPEEDS.size]
        runCatching { player?.setPlaybackParameters(PlaybackParameters(speed)) }
        state = state?.copy(speed = speed)
    }

    fun stop() {
        handler.removeCallbacks(ticker)
        val media = player
        player = null
        queue = emptyList()
        index = 0
        state = null
        if (media != null) {
            runCatching { media.stop() }
            runCatching { media.release() }
        }
    }

    private fun start(target: Int) {
        val context = appContext ?: return
        index = target
        val track = queue[target]
        val media = ensurePlayer(context)
        state = AudioState(track = track, index = target, size = queue.size, speed = speed)
        val started = runCatching {
            media.stop()
            media.clearMediaItems()
            media.setMediaItem(MediaItem.fromUri(track.url))
            media.setPlaybackParameters(PlaybackParameters(speed))
            media.prepare()
            media.play()
        }
        if (started.isFailure) fail()
        tick()
    }

    private fun ensurePlayer(context: Context): ExoPlayer {
        player?.let { return it }
        val media = ExoPlayer.Builder(context).build()
        media.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                val current = state ?: return
                when (playbackState) {
                    Player.STATE_BUFFERING -> state = current.copy(loading = true, playing = false)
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
                        state = current.copy(playing = false, loading = false)
                        next()
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                val current = state ?: return
                state = current.copy(playing = isPlaying, loading = false)
                tick()
            }

            override fun onPlayerError(error: PlaybackException) {
                fail()
            }
        })
        player = media
        return media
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

    private fun tick() {
        handler.removeCallbacks(ticker)
        if (state?.playing == true) handler.postDelayed(ticker, TICK_MS)
    }

    private fun fail() {
        state = state?.copy(playing = false, loading = false, error = ERROR_TEXT)
        handler.removeCallbacks(ticker)
    }
}
