package com.saqoula.tv.data

import android.content.Context

/**
 * 0.60.0 — آخر موضع تشغيل لكل قناة/ملف (مشغّل TV).
 *
 * كل رابط ليه موضع واحد محفوظ في SharedPreferences، وبيرجع بس لو عدّى 15 ثانية
 * ولسه فاضل أكتر من 10 ثواني على الآخر — عشان ما نسألش «تكمل؟» على حاجة خلصت.
 * المشغّل بيسأل مرة واحدة أول ما الملف يبقى جاهز، ولو المستخدم قال «من الأول»
 * الموضع بيتشال.
 */
object PlayerResume {

    private const val PREFS = "saqoula_player_resume"
    private const val MIN_POSITION_MS = 15_000L
    private const val TAIL_GUARD_MS = 10_000L

    /** الموضع المحفوظ بالمللي ثانية، أو 0 لو مفيش حاجة تستاهل. */
    fun position(context: Context, url: String): Long {
        if (url.isBlank()) return 0L
        val saved = prefs(context).getLong(key(url), 0L)
        return if (saved >= MIN_POSITION_MS) saved else 0L
    }

    fun save(context: Context, url: String, positionMs: Long, durationMs: Long) {
        if (url.isBlank()) return
        val editor = prefs(context).edit()
        val worthKeeping = positionMs >= MIN_POSITION_MS &&
            (durationMs <= 0L || positionMs < durationMs - TAIL_GUARD_MS)
        if (worthKeeping) {
            editor.putLong(key(url), positionMs)
        } else {
            editor.remove(key(url))
        }
        editor.apply()
    }

    fun clear(context: Context, url: String) {
        if (url.isBlank()) return
        prefs(context).edit().remove(key(url)).apply()
    }

    private fun key(url: String): String = "pos:" + url.trim()

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
