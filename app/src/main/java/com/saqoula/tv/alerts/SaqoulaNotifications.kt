package com.saqoula.tv.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.saqoula.tv.MainActivity
import com.saqoula.tv.R

/**
 * قنوات الإشعارات ونشرها.
 *
 * تلات قنوات بأسامي عربية وأهمية مناسبة:
 * - «تنبيهات المباريات» (IMPORTANCE_HIGH): تنبيه قبل المباراة بدقايق.
 * - «تنبيهات الأذان» (IMPORTANCE_DEFAULT): تنبيه عند دخول وقت الصلاة، وبيبقى صامت
 *   لو مفتاح «صوت الإشعار» مقفول (بنستخدم النغمة الافتراضية للنظام، مفيش ملفات صوت).
 * - «ملخص الصباح» (0.26.0، IMPORTANCE_DEFAULT): إشعار يومي فيه أقرب مباراة
 *   وأول 3 مواقيت صلاة.
 *
 * كل إشعار ليه id ثابت (تنبيه مباراة واحد لكل مباراة، وإشعار واحد لكل صلاة،
 * وإشعار واحد للصباح)، فمفيش إشعار بيتكرر أو بيفضل معلق: autoCancel + id واحد +
 * إلغاء صريح لما المفتاح يتقفل.
 */
object SaqoulaNotifications {

    const val CHANNEL_MATCH = "saqoula_match_alerts"
    const val CHANNEL_PRAYER = "saqoula_prayer_alerts"

    /** 0.26.0: ملخص الصباح — إشعار يومي فيه أقرب مباراة ومواقيت الصلاة الجاية. */
    const val CHANNEL_MORNING = "saqoula_morning_brief"

    const val EXTRA_MATCH_KEY = "saqoula_extra_match_key"

    private const val ID_MATCH_BASE = 1_000
    private const val ID_PRAYER_BASE = 2_100

    fun matchNotificationId(requestCode: Int): Int = ID_MATCH_BASE + (requestCode and 0x3FFF)

    fun prayerNotificationId(index: Int): Int = ID_PRAYER_BASE + index

    fun channelLabel(channel: String): String = when (channel) {
        CHANNEL_PRAYER -> "تنبيهات الأذان"
        CHANNEL_MORNING -> "ملخص الصباح"
        else -> "تنبيهات المباريات"
    }

    /** بينشئ القنوات لو مش موجودة (آمن يتنادى كل مرة). */
    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val matchChannel = NotificationChannel(
            CHANNEL_MATCH,
            "تنبيهات المباريات",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "تنبيه قبل بداية المباراة بالمدة اللي تختارها من صفحة المباراة"
            setShowBadge(true)
            enableVibration(true)
        }
        val prayerChannel = NotificationChannel(
            CHANNEL_PRAYER,
            "تنبيهات الأذان",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "تنبيه عند دخول وقت كل صلاة من المواقيت المحسوبة للمدينة المختارة"
            setShowBadge(true)
        }
        val morningChannel = NotificationChannel(
            CHANNEL_MORNING,
            "ملخص الصباح",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "إشعار كل صباح فيه أقرب مباراة النهاردة ومواقيت الصلاة الجاية"
            setShowBadge(true)
        }
        manager.createNotificationChannels(listOf(matchChannel, prayerChannel, morningChannel))
    }

    /** إذن POST_NOTIFICATIONS (أندرويد 13+) ممنوح؟ قبل 13 مفيش إذن أصلاً. */
    fun permissionGranted(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /** الإشعارات مسموحة فعليًا: الإذن ممنوح والتطبيق مش مقفول من إعدادات النظام. */
    fun canPost(context: Context): Boolean {
        if (!permissionGranted(context)) return false
        return runCatching { NotificationManagerCompat.from(context).areNotificationsEnabled() }.getOrDefault(true)
    }

    /**
     * بينشر إشعار. بيرجع false لو مقدرناش (إذن مرفوض أو الإشعارات مقفولة أو استثناء)
     * من غير ما يرمي أي كراش.
     */
    fun show(
        context: Context,
        id: Int,
        channel: String,
        title: String,
        text: String,
        matchKey: String? = null,
        silent: Boolean = false,
    ): Boolean {
        if (!permissionGranted(context)) return false
        ensureChannels(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP,
            )
            if (!matchKey.isNullOrBlank()) putExtra(EXTRA_MATCH_KEY, matchKey)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.logo_mark)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(
                if (channel == CHANNEL_MATCH) NotificationCompat.CATEGORY_EVENT
                else NotificationCompat.CATEGORY_REMINDER,
            )
            .setPriority(
                if (channel == CHANNEL_MATCH) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT,
            )
        if (silent) builder.setSilent(true)

        return try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
            true
        } catch (error: SecurityException) {
            false
        } catch (error: Exception) {
            false
        }
    }

    /** بيشيل إشعار معلق (لما المستخدم يقفل تنبيه صلاة أو يلغي تنبيه مباراة). */
    fun cancel(context: Context, id: Int) {
        runCatching { NotificationManagerCompat.from(context).cancel(id) }
    }
}
