package com.saqoula.tv.data

import android.content.Context

/** مصدر أو جودة واحدة لنفس القناة. */
data class PlayerSource(val label: String, val url: String)

/** محاولة اتجربت وحالتها. */
data class SourceAttempt(val label: String, val status: String)

/** 0.67.0: ذاكرة صحة الروابط في SharedPreferences saqoula_stream_health. */
object StreamHealth {
    private const val PREFS = "saqoula_stream_health"
    private const val OK = "ok_"
    private const val BAD = "bad_"
    private const val FAILS = "fails_"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun key(url: String): String = Integer.toHexString(url.trim().hashCode())

    fun markOk(context: Context, url: String) {
        if (url.isBlank()) return
        val id = key(url)
        runCatching {
            prefs(context).edit()
                .putLong(OK + id, System.currentTimeMillis())
                .putInt(FAILS + id, 0)
                .remove(BAD + id)
                .apply()
        }
    }

    fun markFailed(context: Context, url: String) {
        if (url.isBlank()) return
        val id = key(url)
        runCatching {
            val store = prefs(context)
            val fails = store.getInt(FAILS + id, 0) + 1
            store.edit()
                .putLong(BAD + id, System.currentTimeMillis())
                .putInt(FAILS + id, fails)
                .apply()
        }
    }

    fun isKnownGood(context: Context, url: String): Boolean =
        runCatching { prefs(context).getLong(OK + key(url), 0L) > 0L }.getOrDefault(false)

    fun isKnownBad(context: Context, url: String): Boolean =
        runCatching { prefs(context).getLong(BAD + key(url), 0L) > 0L }.getOrDefault(false)

    /** الناجح الأول، والفاشل في الآخر. */
    fun rank(context: Context, candidates: List<PlayerSource>): List<PlayerSource> {
        if (candidates.size < 2) return candidates
        val good = ArrayList<PlayerSource>()
        val unknown = ArrayList<PlayerSource>()
        val bad = ArrayList<PlayerSource>()
        candidates.forEach { item ->
            when {
                isKnownGood(context, item.url) -> good.add(item)
                isKnownBad(context, item.url) -> bad.add(item)
                else -> unknown.add(item)
            }
        }
        return good + unknown + bad
    }
}
