package com.saqoula.tv.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** رواية لقارئ: اسم الرواية + سيرفر الصوت + أرقام السور المتاحة. */
data class Moshaf(
    val name: String,
    val server: String,
    val surahs: List<Int>,
)

/** قارئ واحد بكل رواياته. */
data class Reciter(
    val id: Int,
    val name: String,
    val moshafs: List<Moshaf>,
) {
    val firstMoshaf: Moshaf? get() = moshafs.firstOrNull()
}

data class Surah(val id: Int, val name: String)

data class RadioStation(val id: Long, val name: String, val url: String)

data class AthkarLine(val text: String, val repeat: Int)

data class AthkarGroup(val title: String, val lines: List<AthkarLine>)

/**
 * بيانات «القرآن والإذاعات والأذكار». المصادر كلها مجانية وما بتحتاجش مفتاح:
 * - القراء والإذاعات: mp3quran.net API v3، وبتتجمّع في docs/data بواسطة scripts/collect_quran.py
 *   (الإذاعات بتتختبر قبل النشر، واللي بيرجع غير 200 بيتشال).
 *   الرواية اللي فيها السور الـ114 كاملة ما بتتخزنش أرقامها (بتوفر حجم على جهاز 1 جيجا).
 * - أسماء السور: mp3quran.net/api/v3/suwar محفوظة في assets/suwar.json.
 * - الأذكار: حصن المسلم (hisnmuslim.com) محفوظة في assets/athkar.json.
 * كل قراءة آمنة: لو الملف مش موجود أو باظ بترجع قايمة فاضية والشاشة بتقول كده.
 */
object QuranRepository {

    private const val RECITERS_ASSET = "quran_reciters.json"
    private const val RADIOS_ASSET = "quran_radios.json"
    private const val SUWAR_ASSET = "suwar.json"
    private const val ATHKAR_ASSET = "athkar.json"
    private const val TOTAL_SURAHS = 114

    fun recitersFromAsset(context: Context): List<Reciter> =
        recitersFrom(assetText(context, RECITERS_ASSET))

    fun radiosFromAsset(context: Context): List<RadioStation> =
        radiosFrom(assetText(context, RADIOS_ASSET))

    fun suwar(context: Context): List<Surah> = suwarFrom(assetText(context, SUWAR_ASSET))

    fun athkar(context: Context): List<AthkarGroup> = athkarFrom(assetText(context, ATHKAR_ASSET))

    /** رابط صوت سورة: سيرفر القارئ + رقم السورة بثلاث خانات + mp3. */
    fun surahUrl(moshaf: Moshaf, surahId: Int): String {
        val base = moshaf.server.trim().trimEnd('/')
        val file = surahId.toString().padStart(3, '0') + ".mp3"
        return "$base/$file"
    }

    fun recitersFrom(text: String): List<Reciter> {
        if (text.isBlank()) return emptyList()
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return emptyList()
        val array = root.optJSONArray("reciters") ?: return emptyList()
        val reciters = ArrayList<Reciter>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val name = item.optString("name").trim()
            val moshafs = item.optJSONArray("moshaf").toMoshafList()
            if (name.isEmpty() || moshafs.isEmpty()) continue
            reciters += Reciter(id = item.optInt("id", index), name = name, moshafs = moshafs)
        }
        return reciters
    }

    fun radiosFrom(text: String): List<RadioStation> {
        if (text.isBlank()) return emptyList()
        val trimmed = text.trim()
        val array = if (trimmed.startsWith("[")) {
            runCatching { JSONArray(trimmed) }.getOrNull()
        } else {
            runCatching { JSONObject(trimmed).optJSONArray("radios") }.getOrNull()
        } ?: return emptyList()
        val radios = ArrayList<RadioStation>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val url = item.optString("url").trim()
            val name = item.optString("name").trim()
            if (!url.startsWith("http") || name.isEmpty()) continue
            radios += RadioStation(item.optLong("id", index.toLong()), name, url)
        }
        return radios
    }

    fun suwarFrom(text: String): List<Surah> {
        if (text.isBlank()) return emptyList()
        val root = runCatching { JSONObject(text.trim()) }.getOrNull() ?: return emptyList()
        val names = root.optJSONArray("names")
        if (names != null) {
            val suwar = ArrayList<Surah>(names.length())
            for (index in 0 until names.length()) {
                val name = names.optString(index).trim()
                if (name.isNotEmpty()) suwar += Surah(index + 1, name)
            }
            return suwar
        }
        val objects = root.optJSONArray("suwar") ?: return emptyList()
        val suwar = ArrayList<Surah>(objects.length())
        for (index in 0 until objects.length()) {
            val item = objects.optJSONObject(index) ?: continue
            val name = item.optString("name").trim()
            if (name.isEmpty()) continue
            suwar += Surah(item.optInt("id", index + 1), name)
        }
        return suwar
    }

    fun athkarFrom(text: String): List<AthkarGroup> {
        if (text.isBlank()) return emptyList()
        val root = runCatching { JSONObject(text.trim()) }.getOrNull() ?: return emptyList()
        val sections = root.optJSONArray("sections") ?: return emptyList()
        val groups = ArrayList<AthkarGroup>(sections.length())
        for (index in 0 until sections.length()) {
            val section = sections.optJSONObject(index) ?: continue
            val items = section.optJSONArray("items") ?: continue
            val lines = ArrayList<AthkarLine>(items.length())
            for (itemIndex in 0 until items.length()) {
                val item = items.optJSONObject(itemIndex) ?: continue
                val body = item.optString("text").trim()
                if (body.isEmpty()) continue
                lines += AthkarLine(body, item.optInt("repeat", 1).coerceAtLeast(1))
            }
            val title = section.optString("title").trim()
            if (lines.isNotEmpty() && title.isNotEmpty()) groups += AthkarGroup(title, lines)
        }
        return groups
    }

    private fun JSONArray?.toMoshafList(): List<Moshaf> {
        if (this == null) return emptyList()
        val moshafs = ArrayList<Moshaf>(length())
        for (index in 0 until length()) {
            val item = optJSONObject(index) ?: continue
            val server = item.optString("server").trim()
            if (server.isEmpty()) continue
            val listed = item.optJSONArray("surahs")?.toIntList()
                ?: item.optString("surah_list").split(',').mapNotNull { it.trim().toIntOrNull() }
            moshafs += Moshaf(
                name = item.optString("name").trim(),
                server = server.trimEnd('/'),
                surahs = if (listed.isEmpty()) (1..TOTAL_SURAHS).toList() else listed,
            )
        }
        return moshafs
    }

    private fun JSONArray.toIntList(): List<Int> {
        val values = ArrayList<Int>(length())
        for (index in 0 until length()) {
            val value = optInt(index, -1)
            if (value > 0) values += value
        }
        return values
    }

    private fun assetText(context: Context, name: String): String = try {
        context.assets.open(name).bufferedReader().use { it.readText() }
    } catch (error: Exception) {
        ""
    }
}
