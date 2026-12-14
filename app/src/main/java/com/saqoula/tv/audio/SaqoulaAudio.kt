package com.saqoula.tv.audio

import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** حالة التشغيل الحالية: أصل واحد وصوت واحد في التطبيق كله. */
data class Playback(
    val key: String,
    val title: String,
    val subtitle: String?,
    val url: String,
    val playing: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null,
)

/**
 * مشغّل الصوت — MediaPlayer بس، مفيش مكتبات جديدة.
 *
 * - مشغّل واحد في التطبيق كله، فأي تشغيل جديد بيقفل اللي قبله (مهم على جهاز 1 جيجا).
 * - الشاشات بتنده stop() في DisposableEffect، والمشغّل بيتقفل لما التطبيق يروح للخلفية،
 *   فمفيش تشغيل في الخلفية ولا Service ولا إذن إضافي.
 * - كل الأعطال بتتحول لرسالة قصيرة في الحالة بدل ما التطبيق يقع.
 */
object SaqoulaAudio {

    var state by mutableStateOf<Playback?>(null)
        private set

    private var player: MediaPlayer? = null

    fun isCurrent(key: String): Boolean = state?.key == key

    fun isPlaying(key: String): Boolean = state?.let { it.key == key && it.playing } ?: false

    /** زرار واحد: أول ضغطة تشغّل، والتانية توقف مؤقت، والتالتة تكمّل من نفس المكان. */
    fun toggle(key: String, title: String, subtitle: String?, url: String) {
        val current = state
        if (current != null && current.key == key && current.error == null) {
            val media = player
            if (media != null) {
                if (current.playing) {
                    runCatching { media.pause() }
                    state = current.copy(playing = false, loading = false)
                } else {
                    runCatching { media.start() }
                    state = current.copy(playing = true, loading = false)
                }
                return
            }
        }
        play(key, title, subtitle, url)
    }

    fun stop() {
        release()
        state = null
    }

    private fun play(key: String, title: String, subtitle: String?, url: String) {
        release()
        state = Playback(key = key, title = title, subtitle = subtitle, url = url)
        try {
            val media = MediaPlayer()
            player = media
            media.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            media.setDataSource(url)
            media.setOnPreparedListener { prepared ->
                prepared.start()
                state = state?.copy(playing = true, loading = false, error = null)
            }
            media.setOnCompletionListener { stop() }
            media.setOnErrorListener { _, _, _ ->
                fail()
                true
            }
            media.prepareAsync()
        } catch (error: Exception) {
            fail()
        }
    }

    private fun fail() {
        val current = state
        release()
        state = current?.copy(playing = false, loading = false, error = "الرابط مش شغال دلوقتي")
    }

    private fun release() {
        val media = player
        player = null
        if (media == null) return
        runCatching { media.reset() }
        runCatching { media.release() }
    }
}
