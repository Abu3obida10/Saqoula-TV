package com.saqoula.tv.alerts

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * منبّهات AlarmManager: بنفضل setExactAndAllowWhileIdle، ولو النظام مانع الـexact
 * (أندرويد 12+ ولسه ماخدش إذن المنبّهات الدقيقة) بنرجع لـsetAndAllowWhileIdle
 * بدل ما نرمي SecurityException أو نخسر التنبيه.
 */
object Alarms {

    fun exactAllowed(context: Context): Boolean {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { manager.canScheduleExactAlarms() }.getOrDefault(false)
        } else {
            true
        }
    }

    /** PendingIntent للبرودكاست، بمفتاح طلب ثابت عشان الإلغاء يلاقيه. */
    fun broadcast(
        context: Context,
        requestCode: Int,
        action: String,
        target: Class<*>,
        extras: Map<String, String> = emptyMap(),
    ): PendingIntent {
        val intent = Intent(context, target).setAction(action)
        extras.forEach { (key, value) -> intent.putExtra(key, value) }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun set(context: Context, atMillis: Long, pendingIntent: PendingIntent): Boolean {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return try {
            if (exactAllowed(context)) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pendingIntent)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pendingIntent)
            }
            true
        } catch (error: SecurityException) {
            runCatching {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pendingIntent)
            }.isSuccess
        } catch (error: Exception) {
            false
        }
    }

    fun cancel(context: Context, pendingIntent: PendingIntent) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        runCatching { manager.cancel(pendingIntent) }
        runCatching { pendingIntent.cancel() }
    }
}
