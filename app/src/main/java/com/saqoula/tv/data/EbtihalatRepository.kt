package com.saqoula.tv.data

import android.content.Context
import org.json.JSONObject
import java.net.URLEncoder

/**
 * 0.60.0 — ابتهال واحد في شاشة «الابتهالات».
 *
 * الشاشة بتقرا ملف مضمّن في التطبيق فبتشتغل من غير إنترنت أول مرة:
 *  - `ibtihalat.json` (شكل {sheikhs:[{name,item,tracks:[{title,file,duration}]}]}) وده
 *    بيجي الأول لأنه أغنى،
 *  - وإلا `ebtihalat.json` (شكل {tracks:[{title,reciter,url,seconds}]}).
 * الروابط من archive.org وبتتفتح مع الـMediaPlayer مباشرة.
 */
data class Ebtihal(
    val id: Int,
    val title: String,
    val reciter: String,
    val kind: String,
    val url: String,
    val seconds: Int?,
)

object EbtihalatRepository {

    private const val ASSET_SHEIKHS = "ibtihalat.json"
    private const val ASSET_TRACKS = "ebtihalat.json"
    private const val ARCHIVE = "https://archive.org/download/"

    fun fromAsset(context: Context): List<Ebtihal> {
        val sheikhs = fromSheikhs(assetText(context, ASSET_SHEIKHS))
        if (sheikhs.isNotEmpty()) return sheikhs
        return fromTracks(assetText(context, ASSET_TRACKS))
    }

    /** الشكل الأول: شيوخ وتحته ابتهالاتهم، والملف بيتحوّل لرابط أرشيف. */
    fun fromSheikhs(text: String): List<Ebtihal> {
        if (text.isBlank()) return emptyList()
        val root = runCatching { JSONObject(text.trim()) }.getOrNull() ?: return emptyList()
        val sheikhs = root.optJSONArray("sheikhs") ?: return emptyList()
        val items = ArrayList<Ebtihal>()
        for (s in 0 until sheikhs.length()) {
            val sheikh = sheikhs.optJSONObject(s) ?: continue
            val name = repairName(sheikh.optString("name")).ifBlank { "ابتهالات" }
            val item = sheikh.optString("item").trim()
            val tracks = sheikh.optJSONArray("tracks") ?: continue
            for (t in 0 until tracks.length()) {
                val track = tracks.optJSONObject(t) ?: continue
                val title = track.optString("title").trim()
                if (title.isEmpty()) continue
                val file = track.optString("file").trim()
                val url = track.optString("url").trim().ifBlank {
                    if (item.isEmpty() || file.isEmpty()) "" else {
                        ARCHIVE + encodePath(item) + "/" + encodePath(file)
                    }
                }
                if (!url.startsWith("http")) continue
                val seconds = track.optInt("duration", 0).takeIf { it > 0 }
                    ?: track.optInt("seconds", 0).takeIf { it > 0 }
                val note = track.optString("note").trim()
                items += Ebtihal(
                    id = items.size + 1,
                    title = title,
                    reciter = name,
                    kind = note.ifBlank { "ابتهال" },
                    url = url,
                    seconds = seconds,
                )
            }
        }
        return items
    }

    /** الشكل التاني: قايمة مسطّحة فيها الرابط جاهز. */
    fun fromTracks(text: String): List<Ebtihal> {
        if (text.isBlank()) return emptyList()
        val root = runCatching { JSONObject(text.trim()) }.getOrNull() ?: return emptyList()
        val array = root.optJSONArray("tracks") ?: return emptyList()
        val items = ArrayList<Ebtihal>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val url = item.optString("url").trim()
            val title = item.optString("title").trim()
            if (!url.startsWith("http") || title.isEmpty()) continue
            val seconds = item.optInt("seconds", 0).takeIf { it > 0 }
            items += Ebtihal(
                id = item.optInt("id", items.size + 1),
                title = title,
                reciter = repairName(item.optString("reciter")).ifBlank { "ابتهالات" },
                kind = item.optString("kind").trim().ifBlank { "ابتهال" },
                url = url,
                seconds = seconds,
            )
        }
        return items
    }

    /** أسماء الملفات الجاية من البيانات ممكن تبقى مزدوجة الترميز. */
    private fun repairName(raw: String): String {
        val text = raw.trim()
        if (text.isEmpty()) return text
        if (text.none { it.code in 0x80..0xFF }) return text
        return runCatching {
            val fixed = String(text.toByteArray(Charsets.ISO_8859_1), Charsets.UTF_8)
            if (fixed.contains('\uFFFD')) text else fixed
        }.getOrDefault(text)
    }

    /** ترميز اسم الملف جوّه رابط أرشيف (المسافات والعربي لازم يبقوا %XX). */
    private fun encodePath(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun assetText(context: Context, name: String): String = try {
        context.assets.open(name).bufferedReader().use { it.readText() }
    } catch (error: Exception) {
        ""
    }
}
