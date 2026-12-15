package com.saqoula.tv.data

import android.content.Context
import org.json.JSONObject

/**
 * 0.59.0 — شريط الآية في الرئيسية.
 *
 * 30 آية قصيرة مع اسم السورة، في `assets/verses.json`:
 *
 *     {"verses":[{"text":"…","surah":"الفاتحة"}]}
 *
 * القراءة دفاعية زي بقية الملفات المحلية: أي ملف ناقص أو تالف أو آية من غير نص
 * بترجع فاضي، والشريط بيختفي بدل ما يكسر الشاشة أو يعرض آية ناقصة.
 */
data class Verse(
    val text: String,
    val surah: String,
)

object Verses {

    private var cache: List<Verse>? = null

    /** كل الآيات المحفوظة على الجهاز (مرة واحدة في الذاكرة). */
    fun all(context: Context): List<Verse> {
        cache?.let { return it }
        val parsed = try {
            val raw = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            val root = JSONObject(raw)
            val array = root.optJSONArray("verses") ?: return emptyList()
            val out = ArrayList<Verse>(array.length())
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val text = item.optString("text").trim()
                val surah = item.optString("surah").trim()
                if (text.isEmpty()) continue
                out += Verse(text = text, surah = surah)
            }
            out
        } catch (error: Exception) {
            emptyList()
        }
        cache = parsed
        return parsed
    }

    /**
     * آية الساعة: بتتغيّر كل ساعة بالظبط (نفس الآية لكل من يفتح في نفس الساعة)،
     * وبترجع null لو الملف فاضي.
     */
    fun forHour(context: Context, hourStamp: Long): Verse? {
        val list = all(context)
        if (list.isEmpty()) return null
        val index = (hourStamp % list.size.toLong()).toInt()
        return list[(index + list.size) % list.size]
    }

    private const val ASSET = "verses.json"
}
