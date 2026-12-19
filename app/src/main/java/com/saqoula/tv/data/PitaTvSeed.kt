package com.saqoula.tv.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.delay

/**
 * 0.91.x — PITA TV (https://pitadz14.github.io/PITA_Tv/) كمصدر IPTV جاهز جوه التطبيق.
 *
 * القنوات والسيرفرات مسحوبة من موقع PITA TV ومحفوظة في:
 *   docs/data/pita_tv.m3u        — قايمة M3U (سيرفرات البث لكل قناة، السيرفرات البديلة كسطور إضافية)
 *   docs/data/pita_channels.json — كل القنوات وكل السيرفرات (شامل روابط الصفحات iframe)
 *
 * أول تشغيل بيسجّل المصدر باسم «PITA TV» في سجل القوايم (IptvSources.addM3u) ويفهرس
 * القايمة من رابطها الخام على GitHub، فبتظهر مع باقي قوايم M3U في شاشة IPTV وبتشغل
 * بالمشغل الداخلي (TvPlayerScreen / ExoPlayer) — من غير أي متصفح. لو النت كان مقفول
 * وقت أول تشغيل الفلاج ما بيتكتبش والزرع بيتعاد في الفتح الجاي. لو المستخدم حذف
 * القايمة بنفسه مش بترجع تاني.
 */
object PitaTvSeed {
    const val SOURCE_NAME = "PITA TV"
    const val M3U_URL =
        "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/docs/data/pita_tv.m3u"
    private const val TAG = "SaqoulaPita"
    private const val PREFS = "saqoula_iptv_pita"
    private const val KEY_DONE = "pita_seed_v2"
    private const val ATTEMPTS = 3

    @Volatile
    private var running = false

    /** الزرع التلقائي في أول تشغيل — مرة واحدة بس لما الفهرس ينجح. */
    suspend fun runIfNeeded(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_DONE, false)) return
        if (running) return
        running = true
        try {
            var attempt = 1
            while (attempt <= ATTEMPTS) {
                val ok = runCatching { seed(context) }.getOrElse { error ->
                    Log.w(TAG, "PITA TV seed error: ${error.message}")
                    false
                }
                if (ok) {
                    prefs.edit().putBoolean(KEY_DONE, true).apply()
                    Log.i(TAG, "PITA TV source ready")
                    RefreshBus.request()
                    return
                }
                Log.w(TAG, "PITA TV seed attempt $attempt/$ATTEMPTS failed")
                if (attempt < ATTEMPTS) delay(4_000L * attempt)
                attempt += 1
            }
            Log.w(TAG, "PITA TV seed failed after $ATTEMPTS attempts — next launch")
        } finally {
            running = false
        }
    }

    /** زرع يدوي/تحديث للقايمة المدمجة. */
    suspend fun seedNow(context: Context): Boolean {
        val ok = seed(context)
        if (ok) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_DONE, true).apply()
            RefreshBus.request()
        }
        return ok
    }

    private suspend fun seed(context: Context): Boolean {
        val existing = IptvSources.list(context).firstOrNull { it.endpoint == M3U_URL } ?: run {
            val added = IptvSources.addM3u(context, SOURCE_NAME, M3U_URL) ?: return false
            added
        }
        if (existing.total > 0) {
            if (!existing.active) IptvSources.setActive(context, existing.id, true)
            return true
        }
        val result = IptvRepository.build(context, M3U_URL, existing.id) { _, _ -> }
        return when (result) {
            is IptvBuildResult.Ok -> {
                if (!existing.active) IptvSources.setActive(context, existing.id, true)
                Log.i(
                    TAG,
                    "PITA TV indexed: ${result.summary.total} channels / " +
                        "${result.summary.groups.size} groups",
                )
                true
            }

            is IptvBuildResult.Error -> {
                Log.w(TAG, "PITA TV index failed: ${result.message}")
                false
            }
        }
    }
}
