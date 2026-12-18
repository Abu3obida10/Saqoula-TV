package com.saqoula.tv.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.saqoula.tv.MainActivity
import com.saqoula.tv.R
import com.saqoula.tv.data.AudioPlayback

/**
 * 0.88.0 — خدمة التشغيل في الخلفية: MediaSession على نفس الـExoPlayer المشترك
 * بتطلع الإشعار وتخلي الصوت يكمل لو خرجت من شاشة المشغل.
 *
 * 0.90.37: إصلاح ForegroundServiceDidNotStartInTimeException —
 * startForeground() بيتنادى فورًا في أول onCreate (بعد إنشاء قناة الإشعار)
 * قبل أي شغل، فمفيش انتظار لـExoPlayer prepare أو تحميل رابط الصوت.
 */
@OptIn(UnstableApi::class)
class AudioPlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    private var foregroundStarted = false

    override fun onCreate() {
        super.onCreate()
        // أول حاجة: ندخل الـforeground فورًا عشان مهلة الـ5 ثواني على أندرويد 12+.
        ensureForeground()
        AudioPlayback.attach(this)
        val player = AudioPlayback.playerForService(this)
        session = MediaSession.Builder(this, player)
            .setId("espi_tv_audio")
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // لو حصل startForegroundService تاني والخدمة لسه مش foreground، نضمنها فورًا.
        ensureForeground()
        return super.onStartCommand(intent, flags, startId)
    }

    private fun ensureForeground() {
        if (foregroundStarted) return
        ensureNotificationChannel()
        startForeground(NOTIFICATION_ID, placeholderNotification())
        foregroundStarted = true
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "تشغيل الصوت",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "إشعار التشغيل في الخلفية للقرآن والإذاعة والابتهالات"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun placeholderNotification(): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.logo_mark)
            .setContentTitle("Espi TV")
            .setContentText("جارٍ التشغيل…")
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        session?.release()
        session = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "espi_tv_audio_playback"
        private const val NOTIFICATION_ID = 8801
    }
}
