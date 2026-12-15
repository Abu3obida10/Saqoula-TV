package com.saqoula.tv.audio

import com.saqoula.tv.data.AudioPlayback
import com.saqoula.tv.data.AudioTrack

/** حالة التشغيل بصيغة الشاشات القديمة — مصدر واحد للصوت في التطبيق كله. */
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
 * 0.64.0 — واجهة متوافقة فوق المشغّل الموحّد [AudioPlayback] (data/AudioPlayback.kt).
 *
 * الشاشات القديمة (القرآن / الوسائط / المشغّل) لسه بتنادي نفس الأسماء، والنداءات
 * كلها بتروح للمشغّل المشترك نفسه، فمفيش صوتين شغالين في نفس الوقت.
 *
 * التشغيل بقى بيكمل وانت بتتنقل بين الشاشات، وبيتوقف لما التطبيق يخرج (MainActivity).
 */
object SaqoulaAudio {

    val state: Playback?
        get() = AudioPlayback.state?.let { current ->
            Playback(
                key = current.track.key,
                title = current.track.title,
                subtitle = current.track.subtitle,
                url = current.track.url,
                playing = current.playing,
                loading = current.loading,
                error = current.error,
            )
        }

    fun isCurrent(key: String): Boolean = AudioPlayback.isCurrent(key)

    fun isPlaying(key: String): Boolean = AudioPlayback.isPlaying(key)

    /** زرار واحد: أول ضغطة تشغّل، والتانية توقف مؤقت، والتالتة تكمّل من نفس المكان. */
    fun toggle(key: String, title: String, subtitle: String?, url: String) {
        AudioPlayback.playList(
            listOf(AudioTrack(key = key, title = title, subtitle = subtitle, url = url)),
            0,
        )
    }

    fun stop() {
        AudioPlayback.stop()
    }
}
