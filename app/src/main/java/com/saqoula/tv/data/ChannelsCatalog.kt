package com.saqoula.tv.data

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 0.73.0 — كتالوج القنوات: كل قنوات الأقمار بتردداتها + البحث الذكي.
 *
 * الملف [FILE] بيتبني وقت البناء من docs/data/channels.json (917 قناة، 729 بتردد،
 * 31 قمر) وبيبقى مختصر: الاسم العربي والإنجليزي، القمر وموضعه، التردد/القطبية/
 * معدل الرمز، والتشفير. الترتيب في القراءة: الذاكرة ← كاش القرص (DataCache) ←
 * الشبكة، ولو كله فشل بترجع قايمة فاضية والشاشة بتقول «مش واصل».
 *
 * البحث بيطابق على الاسم المطبّع من [ChannelIptvBridge.keyOf] — يعني «شاهد» و
 * «Shahid» و«بي إن» و«beIN» و«دي إم سي» و«DMC» كلهم بيوصلوا لنفس القناة، واللاحقات
 * (HD/FHD/4K/HEVC/+1) بتتشال — والترتيب: تطابق تام ← جزئي ← أقرب.
 */
data class SatelliteChannel(
    val id: String,
    val name: String,
    val nameEn: String?,
    val satellite: String?,
    val frequency: String?,
    val standard: String?,
    val encryption: String?,
    val appOnly: Boolean,
    val searchKey: String,
)

/** فلتر قمر: الاسم المعروض وعدد القنوات اللي عليه. */
data class SatelliteFilter(val satellite: String, val count: Int)

object ChannelsCatalog {

    /** الملف المختصر المنشور مع باقي ملفات البيانات. */
    private const val FILE = "channels_ui.json"

    /** نفس مجلد docs/data اللي التطبيق بيقرا منه باقي الملفات. */
    private const val LINK =
        "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/docs/data/channels_ui.json"

    private const val TIMEOUT_MS = 12_000

    @Volatile
    private var memory: List<SatelliteChannel> = emptyList()

    @Volatile
    private var loaded = false

    @Volatile
    private var failed = false

    /** اللي في الذاكرة دلوقتي (ممكن تكون فاضية قبل أول تحميل). */
    fun cached(): List<SatelliteChannel> = memory

    /** آخر تحميل فشل من الشبكة ومن الكاش. */
    fun lastLoadFailed(): Boolean = failed

    suspend fun load(context: Context, force: Boolean = false): List<SatelliteChannel> =
        withContext(Dispatchers.IO) {
            if (loaded && !force) return@withContext memory

            if (memory.isEmpty()) {
                val saved = runCatching { DataCache.read(FILE) }.getOrNull()
                if (!saved.isNullOrBlank()) {
                    val parsed = parse(saved)
                    if (parsed.isNotEmpty()) {
                        memory = parsed
                        loaded = true
                        failed = false
                    }
                }
            }
            if (loaded) return@withContext memory

            val body = download()
            if (body != null) {
                val parsed = parse(body)
                if (parsed.isNotEmpty()) {
                    runCatching { DataCache.write(FILE, body) }
                    memory = parsed
                    loaded = true
                    failed = false
                    return@withContext memory
                }
            }
            loaded = true
            failed = true
            memory
        }

    /** بترجع الكتالوج كله مفلتر ومرتب على البحث والفلتر اللي اتحددوا. */
    fun visible(
        all: List<SatelliteChannel>,
        rawQuery: String,
        satellite: String?,
    ): List<SatelliteChannel> {
        val bySatellite = if (satellite.isNullOrBlank()) {
            all
        } else {
            all.filter { it.satellite == satellite }
        }
        return search(bySatellite, rawQuery)
    }

    /** البحث الذكي: تام ← جزئي ← أقرب، على الاسم العربي أو الإنجليزي. */
    fun search(all: List<SatelliteChannel>, rawQuery: String): List<SatelliteChannel> {
        val query = ChannelIptvBridge.keyOf(rawQuery)
        if (query.isEmpty()) return all
        val words = query.split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return all

        val exact = ArrayList<SatelliteChannel>()
        val partial = ArrayList<SatelliteChannel>()
        val near = ArrayList<SatelliteChannel>()
        for (channel in all) {
            val key = channel.searchKey
            if (key.isEmpty()) continue
            val tokens = key.split(' ')
            when {
                key == query -> exact.add(channel)
                key.startsWith(query + " ") || key.endsWith(" " + query) ||
                    key.contains(" " + query + " ") -> partial.add(channel)
                words.all { wanted -> tokens.any { it == wanted } } -> partial.add(channel)
                words.any { wanted ->
                    wanted.length >= 2 && tokens.any { it.contains(wanted) }
                } -> near.add(channel)
            }
        }
        if (exact.isEmpty() && partial.isEmpty() && near.isEmpty()) return emptyList()
        val out = ArrayList<SatelliteChannel>(exact.size + partial.size + near.size)
        out.addAll(exact)
        out.addAll(partial)
        out.addAll(near)
        return out
    }

    /** أزرار الأقمار: الأكثر قنوات الأول، واللي مش معروف بيتشال. */
    fun satellites(all: List<SatelliteChannel>): List<SatelliteFilter> {
        val counts = LinkedHashMap<String, Int>()
        all.forEach { channel ->
            val satellite = channel.satellite
            if (!satellite.isNullOrBlank()) {
                counts[satellite] = (counts[satellite] ?: 0) + 1
            }
        }
        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { SatelliteFilter(it.key, it.value) }
    }

    // ------------------------------------------------------------------
    // القراءة
    // ------------------------------------------------------------------

    private fun download(): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(LINK).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", "SaqoulaTV")
            }
            if (connection.responseCode !in 200..299) {
                null
            } else {
                connection.inputStream.bufferedReader().use { it.readText() }
            }
        } catch (error: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    fun parse(body: String): List<SatelliteChannel> {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val array = root.optJSONArray("channels") ?: return emptyList()
        val out = ArrayList<SatelliteChannel>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val id = text(item, "i")
            val arabic = text(item, "a")
            val english = text(item, "e")
            val name = arabic.ifBlank { english }
            if (name.isBlank()) continue
            val key = ChannelIptvBridge.keyOf(name + " " + english)
            if (key.isEmpty()) continue
            out.add(
                SatelliteChannel(
                    id = id.ifBlank { key },
                    name = name,
                    nameEn = english.ifBlank { null },
                    satellite = text(item, "s").ifBlank { null },
                    frequency = text(item, "f").ifBlank { null },
                    standard = text(item, "st").ifBlank { null },
                    encryption = text(item, "c").ifBlank { null },
                    appOnly = item.optBoolean("x", false),
                    searchKey = key,
                ),
            )
        }
        out.sortWith(
            compareByDescending<SatelliteChannel> { it.frequency != null }
                .thenBy { it.searchKey }
                .thenBy { it.id },
        )
        return out
    }

    /** نص من JSON بجدول من غير ما «null» تتكتب كاسم. */
    private fun text(item: JSONObject, key: String): String {
        val value = item.opt(key) ?: return ""
        if (value == JSONObject.NULL) return ""
        return value.toString().trim()
    }
}
