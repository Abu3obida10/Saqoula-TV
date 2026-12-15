package com.saqoula.tv.alerts

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * كل حالة التنبيهات المحلية في ملف SharedPreferences واحد (saqoula_alerts):
 * حالة إذن الإشعارات اللي بنسجلها في الإعدادات، وآخر مرة فحصناها.
 * تنبيهات المباريات والأذان بيسجلوا في نفس الملف تحت مفاتيح خاصة بيهم.
 */
object AlertStore {

    const val PREFS = "saqoula_alerts"

    const val STATE_GRANTED = "ممنوح"
    const val STATE_DENIED = "مرفوض"
    const val STATE_BLOCKED = "مقفول من النظام"

    private const val KEY_PERMISSION_ASKED = "notif_asked"
    private const val KEY_PERMISSION_STATE = "notif_state"
    private const val KEY_PERMISSION_CHECKED_AT = "notif_checked_at"

    private val stampFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale("ar", "EG"))

    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** طلبنا الإذن قبل كده؟ (سواء المستخدم وافق أو رفض، مش بنسأل تاني). */
    fun permissionAsked(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PERMISSION_ASKED, false)

    fun markPermissionAsked(context: Context) {
        prefs(context).edit().putBoolean(KEY_PERMISSION_ASKED, true).apply()
    }

    /** الحالة الحالية من النظام: ممنوح / مرفوض / مقفول من النظام. */
    fun currentState(context: Context): String = when {
        !SaqoulaNotifications.permissionGranted(context) -> STATE_DENIED
        !SaqoulaNotifications.canPost(context) -> STATE_BLOCKED
        else -> STATE_GRANTED
    }

    /** بيسجل الحالة في الإعدادات بوقتها (اللي بتظهر في شاشة الإعدادات). */
    fun recordCurrentState(context: Context): String {
        val state = currentState(context)
        prefs(context).edit()
            .putString(KEY_PERMISSION_STATE, state)
            .putString(KEY_PERMISSION_CHECKED_AT, stampFormat.format(LocalDateTime.now()))
            .apply()
        return state
    }

    fun recordState(context: Context, state: String) {
        prefs(context).edit()
            .putString(KEY_PERMISSION_STATE, state)
            .putString(KEY_PERMISSION_CHECKED_AT, stampFormat.format(LocalDateTime.now()))
            .apply()
    }

    fun savedState(context: Context): String =
        prefs(context).getString(KEY_PERMISSION_STATE, "").orEmpty()

    fun lastChecked(context: Context): String =
        prefs(context).getString(KEY_PERMISSION_CHECKED_AT, "").orEmpty()
}
