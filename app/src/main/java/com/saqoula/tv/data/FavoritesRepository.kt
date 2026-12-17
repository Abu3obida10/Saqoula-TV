package com.saqoula.tv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import java.util.Locale

/**
 * المفضلة — أسماء الفرق اللي المستخدم ضافها من صفحة تفاصيل المباراة.
 *
 * التخزين: SharedPreferences باسم saqoula_favorites، والقيمة نص JSONArray فيه أسماء الفرق،
 * والحالة mutableStateOf عشان أي شاشة بتقرأ منها (الرئيسية، التفاصيل، المفضلة) تتحدث
 * على طول بعد الإضافة أو الإزالة من غير إعادة تشغيل.
 *
 * أي خطأ في القراءة بيرجع قايمة فاضية — مفيش كراش لو الملف اتخرب أو الإعدادات قديمة.
 */
object FavoritesRepository {

    const val PREFS = "saqoula_favorites"

    private const val KEY_TEAMS = "teams"

    /** أقصى عدد فرق في المفضلة — الجهاز 1 جيجا، والقايمة بتتعرض كلها على الشاشة. */
    const val MAX_TEAMS = 12

    /** 0.89.x: الفرق المفضلة الافتراضية — الأهلي وريال مدريد ومانشستر يونايتد (من غير برشلونة). */
    val DEFAULT_TEAMS = listOf("الأهلي", "ريال مدريد", "مانشستر يونايتد")

    private val BLOCKED_TEAMS = setOf("برشلونة", "barcelona", "fc barcelona", "barça", "barca")

    var teams by mutableStateOf<List<String>>(emptyList())
        private set

    fun load(context: Context) {
        teams = read(context)
    }

    fun isFavorite(name: String): Boolean = teams.any { sameTeam(it, name) }

    /** بتضيف الفريق لو مش موجود وبترجع true، وبترجّعه لو موجود وبترجع false. */
    fun toggle(context: Context, name: String): Boolean {
        val clean = name.trim()
        if (clean.isBlank()) return false
        val current = currentTeams(context)
        val existing = current.firstOrNull { sameTeam(it, clean) }
        val next = if (existing != null) current - existing else (current + clean).take(MAX_TEAMS)
        save(context, next)
        return existing == null
    }

    fun add(context: Context, name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        val current = currentTeams(context)
        if (current.any { sameTeam(it, clean) }) return
        save(context, (current + clean).take(MAX_TEAMS))
    }

    fun remove(context: Context, name: String) {
        val current = currentTeams(context)
        val next = current.filterNot { sameTeam(it, name) }
        if (next.size != current.size) save(context, next)
    }

    /** مقارنة اسمين فريق: مسافات موحدة وحروف صغيرة، من غير حساسية للنوع أو الحالة. */
    fun sameTeam(left: String, right: String): Boolean {
        val a = normalize(left)
        return a.isNotBlank() && a == normalize(right)
    }

    fun normalize(raw: String): String = raw.trim()
        .split(' ')
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .lowercase(Locale.ROOT)

    private fun currentTeams(context: Context): List<String> =
        if (teams.isEmpty()) read(context) else teams

    private fun save(context: Context, values: List<String>) {
        teams = values
        try {
            val array = JSONArray()
            values.forEach { array.put(it) }
            prefs(context).edit().putString(KEY_TEAMS, array.toString()).apply()
        } catch (error: Exception) {
            Unit
        }
    }

    private fun read(context: Context): List<String> {
        val raw = try {
            prefs(context).getString(KEY_TEAMS, null)
        } catch (error: Exception) {
            null
        } ?: return DEFAULT_TEAMS
        return try {
            val array = JSONArray(raw)
            (0 until array.length())
                .mapNotNull { index -> array.optString(index).trim().ifBlank { null } }
                .distinctBy { normalize(it) }
                .filterNot { normalize(it) in BLOCKED_TEAMS }
                .take(MAX_TEAMS)
        } catch (error: Exception) {
            emptyList()
        }
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
