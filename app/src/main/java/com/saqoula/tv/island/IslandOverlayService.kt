package com.saqoula.tv.island

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.saqoula.tv.MainActivity
import com.saqoula.tv.R
import com.saqoula.tv.home.HomeLauncher

/**
 * 0.90.x: خدمة أمامية صغيرة بتفتح نافذة TYPE_APPLICATION_OVERLAY
 * (لما صلاحية الرسم فوق التطبيقات متاحة وخدمة إمكانية الدخول مقفولة).
 */
class IslandOverlayService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        startForegroundCompat()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        startForegroundCompat()
        val app = applicationContext
        val accessibility = runCatching { HomeLauncher.accessibilityEnabled(app) }.getOrDefault(false)
        val allowed = runCatching { Settings.canDrawOverlays(app) }.getOrDefault(false)
        if (accessibility || !allowed) {
            stopSelf()
            return START_NOT_STICKY
        }
        val ok = IslandOverlay.attach(
            this,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            IslandOverlay.TAG_SERVICE,
        )
        if (!ok) stopSelf()
        return START_STICKY
    }

    override fun onDestroy() {
        IslandOverlay.detach(IslandOverlay.TAG_SERVICE)
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "الجزيرة فوق التطبيقات",
            NotificationManager.IMPORTANCE_LOW,
        )
        channel.description = "بتخلي الجزيرة الديناميكية تظهر فوق كل التطبيقات"
        channel.setShowBadge(false)
        manager.createNotificationChannel(channel)
    }

    private fun startForegroundCompat() {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.logo_mark)
            .setContentTitle("Espi TV")
            .setContentText("الجزيرة الديناميكية فوق التطبيقات شغالة")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(open)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private companion object {
        const val CHANNEL_ID = "saqoula_island_overlay"
        const val NOTIFICATION_ID = 2901
    }
}
