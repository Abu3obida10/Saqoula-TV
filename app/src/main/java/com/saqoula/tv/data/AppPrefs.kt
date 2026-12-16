package com.saqoula.tv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray

/**
 * 0.65.0 — تفضيلات الشاشة والمظهر والبيانات والتحديث والإشعارات.
 *
 * كل قيمة ليها مفتاح لوحده في SharedPreferences باسم «saqoula_ui_prefs»،
 * والحالة mutableStateOf عشان أي شاشة بتقرا منها تتحدث على طول.
 */
data class UiPrefs(
    /** 0 = صغير، 1 = عادي، 2 = كبير. */
    val fontLevel: Int = 1,
    val clock24: Boolean = false,
    val showSeconds: Boolean = false,
    val dimBackground: Boolean = false,
    /** فترة تحديث البيانات بالدقايق (15/30/60). */
    val refreshMinutes: Int = 30,
    /** التحديث اللحظي وقت المباريات. */
    val liveEnabled: Boolean = false,
    /** كل كام ثانية يقرا التحديث اللحظي. */
    val liveSeconds: Int = 30,
    val favoriteTeam: String = "",
    val favoriteCompetitions: List<String> = emptyList(),
    /** تنبيه المباراة قبل الانطلاق بكام دقيقة. */
    val matchLeadMinutes: Int = 15,
    val newsAlerts: Boolean = false,
    val alertSound: Boolean = true,
    /** 0.86.0: فلتر شاشة «كل المباريات» (all · favorites · live · finished · upcoming). */
    val matchesFilter: String = "all",
) {

    /** معامل حجم الخط اللي بيتطبق على كل الشاشات من MainActivity. */
    val fontScale: Float
        get() = when (fontLevel) {
            0 -> 0.88f
            2 -> 1.16f
            else -> 1f
        }

    val fontLabel: String
        get() = when (fontLevel) {
            0 -> "صغير"
            2 -> "كبير"
            else -> "عادي"
        }
}

object AppPrefs {

    const val PREFS = "saqoula_ui_prefs"

    private const val KEY_FONT = "font_level"
    private const val KEY_CLOCK24 = "clock_24"
    private const val KEY_SECONDS = "show_seconds"
    private const val KEY_DIM = "dim_background"
    private const val KEY_REFRESH = "refresh_minutes"
    private const val KEY_LIVE = "live_enabled"
    private const val KEY_LIVE_SECONDS = "live_seconds"
    private const val KEY_FAV_TEAM = "favorite_team"
    private const val KEY_FAV_COMPS = "favorite_competitions"
    private const val KEY_MATCH_LEAD = "match_lead_minutes"
    private const val KEY_NEWS_ALERTS = "news_alerts"
    private const val KEY_ALERT_SOUND = "alert_sound"
    private const val KEY_MATCHES_FILTER = "matches_filter"

    /** فترات التحديث المتاحة بالدقايق. */
    val REFRESH_OPTIONS = listOf(15, 30, 60)

    /** فترات التحديث اللحظي بالثواني. */
    val LIVE_OPTIONS = listOf(20, 30, 60)

    /** دقايق تنبيه المباراة قبل الانطلاق. */
    val LEAD_OPTIONS = listOf(5, 10, 15, 30)

    /** 0.86.0: مفاتيح فلاتر شاشة «كل المباريات». */
    val MATCHES_FILTERS = listOf("all", "favorites", "live", "finished", "upcoming")

    /** البطولات اللي تختارها من الإعدادات. */
    val COMPETITIONS = listOf(
        "الدوري الإسباني",
        "دوري أبطال أوروبا",
        "الدوري الإنجليزي",
        "الدوري الإيطالي",
        "الدوري المصري",
        "الدوري السعودي",
    )

    var state by mutableStateOf(UiPrefs())
        private set

    fun load(context: Context) {
        val prefs = prefs(context)
        val defaults = UiPrefs()
        state = UiPrefs(
            fontLevel = prefs.getInt(KEY_FONT, defaults.fontLevel).coerceIn(0, 2),
            clock24 = prefs.getBoolean(KEY_CLOCK24, defaults.clock24),
            showSeconds = prefs.getBoolean(KEY_SECONDS, defaults.showSeconds),
            dimBackground = prefs.getBoolean(KEY_DIM, defaults.dimBackground),
            refreshMinutes = prefs.getInt(KEY_REFRESH, defaults.refreshMinutes)
                .let { if (it in REFRESH_OPTIONS) it else defaults.refreshMinutes },
            liveEnabled = prefs.getBoolean(KEY_LIVE, defaults.liveEnabled),
            liveSeconds = prefs.getInt(KEY_LIVE_SECONDS, defaults.liveSeconds)
                .let { if (it in LIVE_OPTIONS) it else defaults.liveSeconds },
            favoriteTeam = prefs.getString(KEY_FAV_TEAM, "").orEmpty(),
            favoriteCompetitions = readList(prefs.getString(KEY_FAV_COMPS, null)),
            matchLeadMinutes = prefs.getInt(KEY_MATCH_LEAD, defaults.matchLeadMinutes)
                .let { if (it in LEAD_OPTIONS) it else defaults.matchLeadMinutes },
            newsAlerts = prefs.getBoolean(KEY_NEWS_ALERTS, defaults.newsAlerts),
            alertSound = prefs.getBoolean(KEY_ALERT_SOUND, defaults.alertSound),
            matchesFilter = prefs.getString(KEY_MATCHES_FILTER, defaults.matchesFilter)
                ?.takeIf { it in MATCHES_FILTERS } ?: defaults.matchesFilter,
        )
    }

    fun setFontLevel(context: Context, level: Int) {
        val safe = level.coerceIn(0, 2)
        state = state.copy(fontLevel = safe)
        prefs(context).edit().putInt(KEY_FONT, safe).apply()
    }

    fun setClock24(context: Context, enabled: Boolean) {
        state = state.copy(clock24 = enabled)
        prefs(context).edit().putBoolean(KEY_CLOCK24, enabled).apply()
    }

    fun setShowSeconds(context: Context, enabled: Boolean) {
        state = state.copy(showSeconds = enabled)
        prefs(context).edit().putBoolean(KEY_SECONDS, enabled).apply()
    }

    fun setDimBackground(context: Context, enabled: Boolean) {
        state = state.copy(dimBackground = enabled)
        prefs(context).edit().putBoolean(KEY_DIM, enabled).apply()
    }

    fun setRefreshMinutes(context: Context, minutes: Int) {
        val safe = if (minutes in REFRESH_OPTIONS) minutes else 30
        state = state.copy(refreshMinutes = safe)
        prefs(context).edit().putInt(KEY_REFRESH, safe).apply()
    }

    fun setLiveEnabled(context: Context, enabled: Boolean) {
        state = state.copy(liveEnabled = enabled)
        prefs(context).edit().putBoolean(KEY_LIVE, enabled).apply()
    }

    fun setLiveSeconds(context: Context, seconds: Int) {
        val safe = if (seconds in LIVE_OPTIONS) seconds else 30
        state = state.copy(liveSeconds = safe)
        prefs(context).edit().putInt(KEY_LIVE_SECONDS, safe).apply()
    }

    fun setFavoriteTeam(context: Context, team: String) {
        val clean = team.trim()
        state = state.copy(favoriteTeam = clean)
        prefs(context).edit().putString(KEY_FAV_TEAM, clean).apply()
    }

    fun toggleCompetition(context: Context, name: String) {
        val current = state.favoriteCompetitions
        val next = if (current.any { it == name }) current - name else current + name
        state = state.copy(favoriteCompetitions = next)
        val array = JSONArray()
        next.forEach { array.put(it) }
        prefs(context).edit().putString(KEY_FAV_COMPS, array.toString()).apply()
    }

    fun setMatchLeadMinutes(context: Context, minutes: Int) {
        val safe = if (minutes in LEAD_OPTIONS) minutes else 15
        state = state.copy(matchLeadMinutes = safe)
        prefs(context).edit().putInt(KEY_MATCH_LEAD, safe).apply()
    }

    fun setNewsAlerts(context: Context, enabled: Boolean) {
        state = state.copy(newsAlerts = enabled)
        prefs(context).edit().putBoolean(KEY_NEWS_ALERTS, enabled).apply()
    }

    fun setAlertSound(context: Context, enabled: Boolean) {
        state = state.copy(alertSound = enabled)
        prefs(context).edit().putBoolean(KEY_ALERT_SOUND, enabled).apply()
    }

    /** 0.86.0: حفظ فلتر شاشة «كل المباريات» بين الفتحات. */
    fun setMatchesFilter(context: Context, key: String) {
        val safe = if (key in MATCHES_FILTERS) key else "all"
        state = state.copy(matchesFilter = safe)
        prefs(context).edit().putString(KEY_MATCHES_FILTER, safe).apply()
    }

    private fun readList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                array.optString(index).trim().ifBlank { null }
            }
        }.getOrDefault(emptyList())
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
