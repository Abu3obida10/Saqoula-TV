package com.saqoula.tv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray

/**
 * تطبيقات الرئيسية اللي المستخدم ضافها بنفسه — مفيش أي تطبيق افتراضي ولا مقترح.
 *
 * التخزين: SharedPreferences باسم saqoula_home_apps، والقيمة JSONArray فيها باكدجات
 * التطبيقات بالترتيب اللي المستخدم ضافها بيه. الحالة mutableStateOf عشان صف
 * الرئيسية وشاشة الإضافة يتحدثوا على طول من غير إعادة فتح التطبيق.
 */
object HomeAppsStore {

    const val PREFS = "saqoula_home_apps"
    private const val KEY_PACKAGES = "packages"

    var packages by mutableStateOf<List<String>>(emptyList())
        private set

    fun load(context: Context) {
        packages = read(context)
    }

    /** يضيف التطبيق في آخر الصف لو مش موجود؛ بيرجع true لو اتضاف فعلًا. */
    fun add(context: Context, packageName: String): Boolean {
        val clean = packageName.trim()
        if (clean.isBlank()) return false
        val current = read(context)
        if (current.any { it == clean }) {
            if (packages != current) packages = current
            return false
        }
        save(context, current + clean)
        return true
    }

    fun remove(context: Context, packageName: String) {
        val current = read(context)
        val next = current.filterNot { it == packageName }
        if (next.size != current.size) save(context, next)
    }

    fun clear(context: Context) {
        save(context, emptyList())
    }

    private fun save(context: Context, values: List<String>) {
        packages = values
        try {
            val array = JSONArray()
            values.forEach { array.put(it) }
            prefs(context).edit().putString(KEY_PACKAGES, array.toString()).apply()
        } catch (error: Exception) {
            Unit
        }
    }

    private fun read(context: Context): List<String> {
        val raw = try {
            prefs(context).getString(KEY_PACKAGES, null)
        } catch (error: Exception) {
            null
        } ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length())
                .mapNotNull { index -> array.optString(index).trim().ifBlank { null } }
                .distinct()
        } catch (error: Exception) {
            emptyList()
        }
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
