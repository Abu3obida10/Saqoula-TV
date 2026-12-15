package com.saqoula.tv.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.saqoula.tv.data.SaqoulaSettings

/**
 * مستقبل إشعار المباراة: بيتنادى من AlarmManager والتطبيق ممكن يكون مقفول.
 * بيطلع الإشعار (بضغطة تفتح صفحة التفاصيل) وبعدين بيشيل التنبيه من المخزون
 * عشان ميطلعش مرتين وميفضلش معلق.
 */
class MatchAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        SaqoulaNotifications.ensureChannels(context)
        val id = intent.getStringExtra(MatchAlerts.EXTRA_ALERT_ID)
        if (id.isNullOrBlank()) return
        val alert = MatchAlerts.findById(context, id)
        if (alert != null) {
            val shown = SaqoulaNotifications.show(
                context = context,
                id = alert.notificationId,
                channel = SaqoulaNotifications.CHANNEL_MATCH,
                title = alert.title,
                text = alert.text,
                matchKey = alert.matchKey,
            )
            if (!shown) AlertStore.recordState(context, AlertStore.STATE_BLOCKED)
        }
        MatchAlerts.removeById(context, id)
    }
}

/**
 * مستقبل تنبيه الأذان ومنبّه منتصف الليل. كل حاجة بتتحسب من المخزون المحلي،
 * فالتطبيق مش محتاج يكون شغال.
 */
class PrayerAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        SaqoulaNotifications.ensureChannels(context)
        when (intent.action) {
            PrayerAlerts.ACTION_PRAYER_TICK -> PrayerAlerts.onTick(context)
            else -> PrayerAlerts.onAlarm(
                context,
                intent.getStringExtra(PrayerAlerts.EXTRA_PRAYER_NAME),
                intent.getStringExtra(PrayerAlerts.EXTRA_PRAYER_DAY),
            )
        }
    }
}

/**
 * مستقبل «ملخص الصباح» (0.26.0): بيطلّع الإشعار من المخزون المحلي (من غير نت)
 * وبعدها بيجدول نفسه لبكرة.
 */
class MorningBriefReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        SaqoulaNotifications.ensureChannels(context)
        MorningBrief.show(context)
    }
}

/**
 * بعد ريستارت الجهاز أو تحديث التطبيق أو تغيير الوقت/المنطقة الزمنية:
 * الإعدادات بتتقري من جديد وكل التنبيهات اللي لسه جاية بتتجدول من المخزون.
 */
class SaqoulaBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        SaqoulaSettings.load(context)
        SaqoulaNotifications.ensureChannels(context)
        MatchAlerts.reconcile(context, null)
        PrayerAlerts.reschedule(context)
        MorningBrief.schedule(context)
    }
}
