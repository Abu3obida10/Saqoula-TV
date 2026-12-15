package com.saqoula.tv.data

import android.content.Context
import android.net.Uri
import org.json.JSONObject

/**
 * 0.60.0 — «الابتهالات»: قايمة ابتهالات صوتية محفوظة في assets/ibtihalat.json.
 *
 * المصدر أرشيف الإنترنت (archive.org): كل منشد له item مستقل، وكل ابتهال ملف mp3
 * جوه نفس الـitem. الرابط بيتبني وقت التشغيل من رقم الـitem واسم الملف، فالمحفوظ
 * في الـassets أسماء عربية صافية مش روابط مشفّرة.
 *
 * كل قراءة آمنة: لو الملف مش موجود أو شكله غلط بترجع قايمة فاضية والشاشة بتقول كده،
 * ومفيش أي كراش ولا بيانات مخترعة.
 */
data class IbtihalTrack(
    val title: String,
    val note: String?,
    val url: String,
    val durationSeconds: Int?,
)

data class IbtihalSheikh(
    val name: String,
    val tracks: List<IbtihalTrack>,
)

object IbtihalatRepository {

    private const val ASSET = "ibtihalat.json"
    private const val BASE = "https://archive.org/download/"

    fun sheikhs(context: Context): List<IbtihalSheikh> = from(assetText(context))

    fun from(text: String): List<IbtihalSheikh> {
        if (text.isBlank()) return emptyList()
        val root = runCatching { JSONObject(text.trim()) }.getOrNull() ?: return emptyList()
        val array = root.optJSONArray("sheikhs") ?: return emptyList()
        val out = ArrayList<IbtihalSheikh>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val name = item.optString("name").trim()
            val itemId = item.optString("item").trim()
            val tracksJson = item.optJSONArray("tracks") ?: continue
            if (name.isEmpty() || itemId.isEmpty()) continue
            val tracks = ArrayList<IbtihalTrack>(tracksJson.length())
            for (trackIndex in 0 until tracksJson.length()) {
                val track = tracksJson.optJSONObject(trackIndex) ?: continue
                val title = track.optString("title").trim()
                val file = track.optString("file").trim()
                if (title.isEmpty() || file.isEmpty()) continue
                val noteText = track.optString("note").trim()
                val note: String? = if (noteText.isEmpty()) null else noteText
                val seconds = track.optInt("duration", 0)
                tracks += IbtihalTrack(
                    title = title,
                    note = note,
                    url = trackUrl(itemId, file),
                    durationSeconds = if (seconds > 0) seconds else null,
                )
            }
            if (tracks.isEmpty()) continue
            out += IbtihalSheikh(name = name, tracks = tracks)
        }
        return out
    }

    /** رابط الملف على أرشيف الإنترنت: رقم الـitem + اسم الملف متشفّر. */
    private fun trackUrl(itemId: String, file: String): String =
        BASE + Uri.encode(itemId, "/") + "/" + Uri.encode(file, "/")

    private fun assetText(context: Context): String = runCatching {
        context.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }.getOrDefault("")
}
