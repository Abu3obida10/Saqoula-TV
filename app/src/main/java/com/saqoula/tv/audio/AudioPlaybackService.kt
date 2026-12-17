package com.saqoula.tv.audio

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.saqoula.tv.data.AudioPlayback

/**
 * 0.88.0 — خدمة التشغيل في الخلفية: MediaSession على نفس الـExoPlayer المشترك
 * بتطلع الإشعار وتخلي الصوت يكمل لو خرجت من شاشة المشغل.
 */
@OptIn(UnstableApi::class)
class AudioPlaybackService : MediaSessionService() {

    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        AudioPlayback.attach(this)
        val player = AudioPlayback.playerForService(this)
        session = MediaSession.Builder(this, player)
            .setId("espi_tv_audio")
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        session?.release()
        session = null
        super.onDestroy()
    }
}
