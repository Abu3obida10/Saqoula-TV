package com.saqoula.tv.data

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 0.90.x: التطبيق المختار لكل مدخل HDMI — المستخدم بيختاره من الإعدادات.
 *
 * التخزين: SharedPreferences باسم saqoula_hdmi_apps، القيمة اسم باكدج التطبيق
 * (فاضي = «إعدادات النظام الافتراضية» يعني شاشة مدخلات التلفاز زي الأول).
 * الحالة mutableStateOf عشان زر HDMI في الرئيسية يتحدث على طول من غير إعادة فتح.
 */
object HdmiAppsStore {

    const val PREFS = "saqoula_hdmi_apps"
    private const val KEY_HDMI_1 = "hdmi_1_package"
    private const val KEY_HDMI_2 = "hdmi_2_package"

    var hdmi1 by mutableStateOf("")
        private set
    var hdmi2 by mutableStateOf("")
        private set

    fun load(context: Context) {
        hdmi1 = read(context, KEY_HDMI_1)
        hdmi2 = read(context, KEY_HDMI_2)
    }

    /** الباكدج المختار للمدخل «1» أو «2» (فاضي = النظام الافتراضي). */
    fun packageFor(input: String): String =
        if (input.trim() == "2") hdmi2 else hdmi1

    fun set(context: Context, input: String, packageName: String) {
        val clean = packageName.trim()
        if (input.trim() == "2") {
            hdmi2 = clean
            put(context, KEY_HDMI_2, clean)
        } else {
            hdmi1 = clean
            put(context, KEY_HDMI_1, clean)
        }
    }

    fun clear(context: Context, input: String) {
        set(context, input, "")
    }

    /** اسم التطبيق المختار، أو null لو مش متثبت/مش متاح. */
    fun labelOf(context: Context, packageName: String): String? {
        if (packageName.isBlank()) return null
        return try {
            val manager = context.packageManager
            val info = manager.getApplicationInfo(packageName, 0)
            manager.getApplicationLabel(info).toString().trim().ifBlank { packageName }
        } catch (error: Exception) {
            null
        }
    }

    /** يفتح التطبيق المختار بـ getLaunchIntentForPackage؛ بيرجع true لو اتفتح فعلًا. */
    fun launchChosen(context: Context, packageName: String): Boolean {
        if (packageName.isBlank()) return false
        val manager = context.packageManager
        val intent = try {
            manager.getLaunchIntentForPackage(packageName)
                ?: manager.getLeanbackLaunchIntentForPackage(packageName)
        } catch (error: Exception) {
            null
        } ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (error: Exception) {
            false
        }
    }

    private fun read(context: Context, key: String): String = try {
        prefs(context).getString(key, "").orEmpty().trim()
    } catch (error: Exception) {
        ""
    }

    private fun put(context: Context, key: String, value: String) {
        try {
            prefs(context).edit().putString(key, value).apply()
        } catch (error: Exception) {
            Unit
        }
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
