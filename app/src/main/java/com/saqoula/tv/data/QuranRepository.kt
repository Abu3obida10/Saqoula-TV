package com.saqoula.tv.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** رواية لقارئ: اسم الرواية + سيرفر السور + قايمة السور المتاحة. */
data class Moshaf(
    val name: String,
    val server: String,
    val surahs: List<Int>,
)

/** قارئ وأحد بكل رواياته. */
data class Reciter(
    val id: Int,
    val name: String,
    val moshafs: List<Moshaf>,
) {
    val firstMoshaf: Moshaf? get() = moshafs.firstOrNull()
}

data class Surah(
    val id: Int,
    val name: String,
    val place: String = "",
    val ayahCount: Int = 0,
)

data class RadioStation(val id: Long, val name: String, val url: String)

/** ذكر واحد من حصن المسلم: النص + عدد التكرار + التخريج + رابط الصوت. */
data class AthkarLine(
    val text: String,
    val repeat: Int = 1,
    val reference: String = "",
    val audioUrl: String = "",
)

/** باب من أبواب حصن المسلم. */
data class AthkarGroup(val title: String, val lines: List<AthkarLine>)

/** سورة كاملة بنصها العثماني المشكّل لعرض المصحف. */
data class MushafSurah(
    val id: Int,
    val name: String,
    val place: String,
    val ayahs: List<String>,
)

/**
 * بيانات «القرآن والأذكار والأذكار»: قايمة القرّاء + سيرفر الصوت + أسماء السور +
 * نص المصحف العثماني الكامل (verses.json) + حصن المسلم الكامل (athkar.json).
 */
object QuranRepository {

    private const val RECITERS_ASSET = "quran_reciters.json"
    private const val RADIOS_ASSET = "quran_radios.json"
    private const val SUWAR_ASSET = "suwar.json"
    private const val ATHKAR_ASSET = "athkar.json"
    private const val VERSES_ASSET = "verses.json"
    private const val TOTAL_SURAHS = 114

    fun recitersFromAsset(context: Context): List<Reciter> =
        recitersFrom(assetText(context, RECITERS_ASSET))

    fun radiosFromAsset(context: Context): List<RadioStation> =
        radiosFrom(assetText(context, RADIOS_ASSET))

    fun suwar(context: Context): List<Surah> = suwarFrom(assetText(context, SUWAR_ASSET))

    fun athkar(context: Context): List<AthkarGroup> = athkarFrom(assetText(context, ATHKAR_ASSET))

    fun mushaf(context: Context): List<MushafSurah> = mushafFrom(assetText(context, VERSES_ASSET))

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
        val objects = root.optJSONArray("surahs") ?: root.optJSONArray("suwar")
        if (objects != null) {
            val suwar = ArrayList<Surah>(objects.length())
            for (index in 0 until objects.length()) {
                val item = objects.optJSONObject(index) ?: continue
                val name = item.optString("name").trim()
                if (name.isEmpty()) continue
                val count = item.optInt("ayahs", item.optInt("ayah_count", 0))
                suwar += Surah(
                    id = item.optInt("id", index + 1),
                    name = name,
                    place = item.optString("place").trim(),
                    ayahCount = count,
                )
            }
            if (suwar.isNotEmpty()) return suwar
        }
        val names = root.optJSONArray("names") ?: return emptyList()
        val suwar = ArrayList<Surah>(names.length())
        for (index in 0 until names.length()) {
            val name = names.optString(index).trim()
            if (name.isNotEmpty()) suwar += Surah(index + 1, name)
        }
        return suwar
    }

    fun athkarFrom(text: String): List<AthkarGroup> {
        if (text.isBlank()) return emptyList()
        val root = runCatching { JSONObject(text.trim()) }.getOrNull() ?: return emptyList()
        val groups = ArrayList<AthkarGroup>()
        val chapters = root.optJSONArray("chapters") ?: root.optJSONArray("sections")
        if (chapters != null) {
            for (index in 0 until chapters.length()) {
                val chapter = chapters.optJSONObject(index) ?: continue
                val rawItems = chapter.optJSONArray("items") ?: continue
                val lines = ArrayList<AthkarLine>(rawItems.length())
                for (itemIndex in 0 until rawItems.length()) {
                    val item = rawItems.optJSONObject(itemIndex) ?: continue
                    val body = item.optString("text").trim()
                    if (body.isEmpty()) continue
                    lines += AthkarLine(
                        text = body,
                        repeat = item.optInt("repeat", 1).coerceAtLeast(1),
                        reference = item.optString("reference", item.optString("source", "")).trim(),
                        audioUrl = item.optString("audioUrl", item.optString("audio", "")).trim(),
                    )
                }
                val title = chapter.optString("title").trim()
                if (lines.isNotEmpty() && title.isNotEmpty()) groups += AthkarGroup(title, lines)
            }
        }
        return groups
    }

    fun mushafFrom(text: String): List<MushafSurah> {
        if (text.isBlank()) return emptyList()
        val root = runCatching { JSONObject(text.trim()) }.getOrNull() ?: return emptyList()
        val array = root.optJSONArray("surahs") ?: return emptyList()
        val result = ArrayList<MushafSurah>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val ayahsArray = item.optJSONArray("ayahs") ?: continue
            val ayahs = ArrayList<String>(ayahsArray.length())
            for (a in 0 until ayahsArray.length()) {
                val verse = ayahsArray.optString(a).trim()
                if (verse.isNotEmpty()) ayahs += verse
            }
            if (ayahs.isEmpty()) continue
            result += MushafSurah(
                id = item.optInt("id", index + 1),
                name = item.optString("name").trim().ifEmpty { "سورة ${index + 1}" },
                place = item.optString("place").trim(),
                ayahs = ayahs,
            )
        }
        return result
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
