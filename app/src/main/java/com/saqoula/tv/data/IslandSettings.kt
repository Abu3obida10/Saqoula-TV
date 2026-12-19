package com.saqoula.tv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 0.90.53: إعدادات «الجزيرة الديناميكية» — مدة الظهور (3–5 ثواني) والحجم وشفافية الخلفية.
 *
 * مفتاح واحد لكل المدد: نفس القيمة هي مدة عرض أي تنبيه عادي، وهي كمان مدة
 * استمرار تنبيه الهدف/التبديل اللايف (كان 45 ثانية) — فالجزيرة ما تقعدش وقت طويل.
 * بتتحفظ في SharedPreferences «saqoula_island» (نفس الملف القديم اللي كان فيه
 * مفتاح seconds) والحالة mutableStateOf عشان الشاشة والجزيرة يقرؤوا نفس القيمة فورًا.
 */
data class IslandPrefs(
    val seconds: Int = IslandSettings.DEFAULT_SECONDS,
    val size: String = IslandSettings.SIZE_NORMAL,
    val background: String = IslandSettings.BG_MEDIUM,
) {
    /** مدة الظهور بالملي ثانية — نفسها للتنبيه العادي والهدف اللايف. */
    val dwellMs: Long get() = seconds * 1_000L

    /** معامل الحجم: عادي 1.0 وكبير 1.18. */
    val scale: Float get() = if (size == IslandSettings.SIZE_LARGE) 1.18f else 1f

    /** شفافية الخلفية الداكنة للبيل. */
    val backgroundAlpha: Float get() = when (background) {
        IslandSettings.BG_LIGHT -> 0.78f
        IslandSettings.BG_SOLID -> 1f
        else -> 0.88f
    }
}

object IslandSettings {

    const val PREFS = "saqoula_island"
    private const val KEY_SECONDS = "seconds"
    private const val KEY_SIZE = "size"
    private const val KEY_BACKGROUND = "background"

    const val MIN_SECONDS = 3
    const val MAX_SECONDS = 5
    const val DEFAULT_SECONDS = 5

    const val SIZE_NORMAL = "normal"
    const val SIZE_LARGE = "large"

    const val BG_LIGHT = "light"
    const val BG_MEDIUM = "medium"
    const val BG_SOLID = "solid"

    val SECONDS_OPTIONS = listOf(3, 4, 5)
    val SIZE_OPTIONS = listOf(SIZE_NORMAL to "عادي", SIZE_LARGE to "كبير")
    val BACKGROUND_OPTIONS = listOf(
        BG_LIGHT to "شفافة",
        BG_MEDIUM to "متوسطة",
        BG_SOLID to "معتمة",
    )

    /** ارتفاعات البيل الأساسية (عادي) — الحجم الكبير بيرفعها بنسبة [IslandPrefs.scale]. */
    const val HEIGHT_SMALL_DP = 48f
    const val HEIGHT_LIVE_DP = 58f

    var state by mutableStateOf(IslandPrefs())
        private set

    fun load(context: Context) {
        val prefs = prefs(context)
        val seconds = prefs.getInt(KEY_SECONDS, DEFAULT_SECONDS).coerceIn(MIN_SECONDS, MAX_SECONDS)
        val size = prefs.getString(KEY_SIZE, null)
            ?.takeIf { id -> SIZE_OPTIONS.any { it.first == id } } ?: SIZE_NORMAL
        val background = prefs.getString(KEY_BACKGROUND, null)
            ?.takeIf { id -> BACKGROUND_OPTIONS.any { it.first == id } } ?: BG_MEDIUM
        state = IslandPrefs(seconds = seconds, size = size, background = background)
    }

    fun setSeconds(context: Context, seconds: Int) {
        val safe = seconds.coerceIn(MIN_SECONDS, MAX_SECONDS)
        state = state.copy(seconds = safe)
        prefs(context).edit().putInt(KEY_SECONDS, safe).apply()
    }

    fun setSize(context: Context, size: String) {
        val safe = if (SIZE_OPTIONS.any { it.first == size }) size else SIZE_NORMAL
        if (state.size == safe) return
        state = state.copy(size = safe)
        prefs(context).edit().putString(KEY_SIZE, safe).apply()
    }

    fun setBackground(context: Context, background: String) {
        val safe = if (BACKGROUND_OPTIONS.any { it.first == background }) background else BG_MEDIUM
        if (state.background == safe) return
        state = state.copy(background = safe)
        prefs(context).edit().putString(KEY_BACKGROUND, safe).apply()
    }

    /** مدة الظهور الفعلية بالملي ثانية (3–5 ثواني) — المصدر الوحيد لكل مدد الجزيرة. */
    fun dwellMillis(): Long = state.dwellMs

    /** ارتفاع البيل بالـdp حسب الحجم المختار ونوع التنبيه. */
    fun heightDp(live: Boolean): Float =
        (if (live) HEIGHT_LIVE_DP else HEIGHT_SMALL_DP) * state.scale

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
