package com.saqoula.tv.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.delay

/**
 * 0.92.1 — ONE+ (تطبيق One+) كمصدر IPTV جاهز جوه التطبيق.
 *
 * القنوات مسحوبة من كتالوج التطبيق ومحفوظة في:
 *   docs/data/one_plus.json — الملف الكامل (61 قناة / 61 سيرفر / 8 مجموعات، فيه روابط DASH كمان)
 *   docs/data/one_plus.m3u  — اللي بيتسجل في التطبيق: 50 قناة في 7 مجموعات بروابط HLS
 *
 * أول تشغيل بيسجّل المصدر باسم «ONE+» في سجل القوايم (IptvSources.addM3u) ويفهرس
 * القايمة من رابطها الخام على GitHub، فبتظهر مع باقي قوايم M3U في شاشة IPTV وبتشغل
 * بالمشغل الداخلي (TvPlayerScreen / ExoPlayer) — من غير أي متصفح. زي PITA TV:
 * 3 محاولات بمهل، والعلامة ما بتتكتبش لو كله فشل فالزرع بيتعاد في الفتح الجاي،
 * وRefreshBus بعد النجاح فالقايمة تظهر من غير إعادة تشغيل.
 */
object OnePlusSeed {
    const val SOURCE_NAME = "ONE+"
    const val M3U_URL =
        "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/docs/data/one_plus.m3u"
    private const val TAG = "SaqoulaOnePlus"
    private const val PREFS = "saqoula_iptv_oneplus"
    private const val KEY_DONE = "oneplus_seed_v1"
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
                    Log.w(TAG, "ONE+ seed error: ${error.message}")
                    false
                }
                if (ok) {
                    prefs.edit().putBoolean(KEY_DONE, true).apply()
                    Log.i(TAG, "ONE+ source ready")
                    RefreshBus.request()
                    return
                }
                Log.w(TAG, "ONE+ seed attempt $attempt/$ATTEMPTS failed")
                if (attempt < ATTEMPTS) delay(4_000L * attempt)
                attempt += 1
            }
            Log.w(TAG, "ONE+ seed failed after $ATTEMPTS attempts — next launch")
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
                    "ONE+ indexed: ${result.summary.total} channels / " +
                        "${result.summary.groups.size} groups",
                )
                true
            }

            is IptvBuildResult.Error -> {
                Log.w(TAG, "ONE+ index failed: ${result.message}")
                false
            }
        }
    }
}
