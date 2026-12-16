package com.saqoula.tv.data

import android.content.Context
import java.math.BigDecimal
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 0.85.3 — كتالوج القنوات: كل قنوات الأقمار بتردداتها + البحث الذكي.
 *
 * المصدر الأساسي بقى [FULL_FILE] (`channels.json`): 924 قناة، منهم 729 بتردد
 * على 30 قمر (923 سطر تردد لأن بعض القنوات على أكتر من قمر). النسخة المختصرة
 * [UI_FILE] (`channels_ui.json`) بقت fallback بس لو الكامل مش واصل، لأنها كانت
 * بتحتفظ بقمر واحد لكل قناة (917 قناة/20 قمر) فبتخفي القنوات عن باقي الأقمار.
 *
 * كل قناة بتحتفظ بكل سطور أقمارها في [SatelliteChannel.lines]؛ فلتر «كل الأقمار»
 * بيعرض كل القناة مرة واحدة (924)، وفلتر أي قمر بيعرض كل القنوات اللي عليه بالقمر
 * والتردد بتاعه (واحدة لكل قناة حتى لو ليها أكتر من تردد على نفس القمر). القنوات
 * اللي مالهاش تردد بتفضل آخر القايمة.
 *
 * الترتيب في القراءة: الذاكرة ← الشبكة (الكامل ثم المختصر) ← كاش القرص (الكامل
 * ثم المختصر)، ولو كله فشل بترجع قايمة فاضية والشاشة بتقول «مش واصل».
 */
data class SatelliteLine(
    val satellite: String?,
    val frequency: String?,
    val standard: String?,
    val encryption: String?,
    val primary: Boolean,
)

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
    val lines: List<SatelliteLine> = emptyList(),
)

/** فلتر قمر: الاسم المعروض وعدد القنوات اللي عليه. */
data class SatelliteFilter(val satellite: String, val count: Int)

object ChannelsCatalog {

    /** المصدر الكامل المنشور مع باقي ملفات البيانات. */
    private const val FULL_FILE = "channels.json"

    private const val FULL_LINK =
        "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/docs/data/channels.json"

    /** النسخة المختصرة: fallback أخير لو المصدر الكامل مش واصل. */
    private const val UI_FILE = "channels_ui.json"

    private const val UI_LINK =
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

            // 1) الشبكة: المصدر الكامل channels.json الأول (924 قناة / 30 قمر).
            val fullBody = download(FULL_LINK)
            if (fullBody != null) {
                val parsed = parse(fullBody)
                if (parsed.isNotEmpty()) {
                    runCatching { DataCache.write(FULL_FILE, fullBody) }
                    memory = parsed
                    loaded = true
                    failed = false
                    return@withContext memory
                }
            }

            // 2) كاش المصدر الكامل.
            val fullCache = runCatching { DataCache.read(FULL_FILE) }.getOrNull()
            if (!fullCache.isNullOrBlank()) {
                val parsed = parse(fullCache)
                if (parsed.isNotEmpty()) {
                    memory = parsed
                    loaded = true
                    failed = false
                    return@withContext memory
                }
            }

            // 3) كاش النسخة المختصرة (قديم من 0.73–0.85.2).
            val uiCache = runCatching { DataCache.read(UI_FILE) }.getOrNull()
            if (!uiCache.isNullOrBlank()) {
                val parsed = parse(uiCache)
                if (parsed.isNotEmpty()) {
                    memory = parsed
                    loaded = true
                    failed = false
                    return@withContext memory
                }
            }

            // 4) الشبكة: النسخة المختصرة كآخر محاولة.
            val uiBody = download(UI_LINK)
            if (uiBody != null) {
                val parsed = parse(uiBody)
                if (parsed.isNotEmpty()) {
                    runCatching { DataCache.write(UI_FILE, uiBody) }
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
            expandForSatellite(all, satellite)
        }
        return search(bySatellite, rawQuery)
    }

    /**
     * كل القنوات اللي على القمر المختار، كل قناة مرة واحدة وبتردد القمر ده.
     * القناة اللي عليها أكتر من قمر بتظهر تحت كل قمر بالتردد بتاعه.
     */
    private fun expandForSatellite(
        all: List<SatelliteChannel>,
        satellite: String,
    ): List<SatelliteChannel> {
        val out = ArrayList<SatelliteChannel>()
        for (channel in all) {
            val lines = channel.lines
            if (lines.isEmpty()) {
                if (channel.satellite == satellite) out.add(channel)
                continue
            }
            val line = lines.firstOrNull { it.satellite == satellite } ?: continue
            out.add(
                channel.copy(
                    id = channel.id + "@" + lineIndex(channel, line),
                    satellite = line.satellite,
                    frequency = line.frequency,
                    standard = line.standard,
                    encryption = line.encryption,
                ),
            )
        }
        return out
    }

    private fun lineIndex(channel: SatelliteChannel, line: SatelliteLine): Int {
        val index = channel.lines.indexOf(line)
        return if (index >= 0) index else 0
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

    /** أزرار الأقمار: كل الأقمار اللي عليها قنوات، الأكثر قنوات الأول. */
    fun satellites(all: List<SatelliteChannel>): List<SatelliteFilter> {
        val counts = LinkedHashMap<String, MutableSet<String>>()
        all.forEach { channel ->
            val lines = channel.lines
            if (lines.isNotEmpty()) {
                lines.forEach { line ->
                    val satellite = line.satellite
                    if (!satellite.isNullOrBlank()) {
                        val ids = counts.getOrPut(satellite) { LinkedHashSet() }
                        ids.add(channel.id)
                    }
                }
            } else {
                val satellite = channel.satellite
                if (!satellite.isNullOrBlank()) {
                    val ids = counts.getOrPut(satellite) { LinkedHashSet() }
                    ids.add(channel.id)
                }
            }
        }
        return counts.entries
            .map { SatelliteFilter(it.key, it.value.size) }
            .sortedWith(compareByDescending<SatelliteFilter> { it.count }.thenBy { it.satellite })
    }

    // ------------------------------------------------------------------
    // القراءة
    // ------------------------------------------------------------------

    private fun download(link: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(link).openConnection() as HttpURLConnection).apply {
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
        val sample = array.optJSONObject(0)
        val full = sample != null && (sample.has("channel_id") || sample.has("satellites"))
        return if (full) parseFull(array) else parseUi(array)
    }

    /** المصدر الكامل channels.json — كل السطور والأقمار لكل قناة. */
    private fun parseFull(array: JSONArray): List<SatelliteChannel> {
        val out = ArrayList<SatelliteChannel>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val id = text(item, "channel_id")
            val arabic = text(item, "name_ar")
            val english = text(item, "name_en")
            val name = arabic.ifBlank { english }.ifBlank { id }
            if (name.isBlank()) continue
            val key = ChannelIptvBridge.keyOf(name + " " + english)
                .ifBlank { ChannelIptvBridge.keyOf(name) }
            if (key.isEmpty()) continue
            val lines = parseLines(item.optJSONArray("satellites"))
            val primary = lines.firstOrNull { it.primary } ?: lines.firstOrNull()
            out.add(
                SatelliteChannel(
                    id = id.ifBlank { key },
                    name = name,
                    nameEn = english.ifBlank { null },
                    satellite = primary?.satellite,
                    frequency = primary?.frequency,
                    standard = primary?.standard,
                    encryption = primary?.encryption,
                    appOnly = item.optBoolean("app_only", false),
                    searchKey = key,
                    lines = lines,
                ),
            )
        }
        sortChannels(out)
        return out
    }

    /** النسخة المختصرة channels_ui.json — fallback لو المصدر الكامل مش واصل. */
    private fun parseUi(array: JSONArray): List<SatelliteChannel> {
        val out = ArrayList<SatelliteChannel>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val id = text(item, "i")
            val arabic = text(item, "a")
            val english = text(item, "e")
            val name = arabic.ifBlank { english }.ifBlank { id }
            if (name.isBlank()) continue
            val key = ChannelIptvBridge.keyOf(name + " " + english)
                .ifBlank { ChannelIptvBridge.keyOf(name) }
            if (key.isEmpty()) continue
            val satellite = text(item, "s").ifBlank { null }
            val frequency = text(item, "f").ifBlank { null }
            val standard = text(item, "st").ifBlank { null }
            val encryption = text(item, "c").ifBlank { null }
            val lines = if (satellite != null || frequency != null) {
                listOf(
                    SatelliteLine(
                        satellite = satellite,
                        frequency = frequency,
                        standard = standard,
                        encryption = encryption,
                        primary = true,
                    ),
                )
            } else {
                emptyList()
            }
            out.add(
                SatelliteChannel(
                    id = id.ifBlank { key },
                    name = name,
                    nameEn = english.ifBlank { null },
                    satellite = satellite,
                    frequency = frequency,
                    standard = standard,
                    encryption = encryption,
                    appOnly = item.optBoolean("x", false),
                    searchKey = key,
                    lines = lines,
                ),
            )
        }
        sortChannels(out)
        return out
    }

    private fun parseLines(array: JSONArray?): List<SatelliteLine> {
        if (array == null) return emptyList()
        val out = ArrayList<SatelliteLine>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val satellite = text(item, "satellite")
                .ifBlank { text(item, "position") }
                .ifBlank { null }
            val frequency = frequencyText(item)
            val standard = text(item, "standard").ifBlank { null }
            val encryption = text(item, "encryption").ifBlank { null }
            if (satellite == null && frequency == null) continue
            out.add(
                SatelliteLine(
                    satellite = satellite,
                    frequency = frequency,
                    standard = standard,
                    encryption = encryption,
                    primary = item.optBoolean("primary", false),
                ),
            )
        }
        return out
    }

    /** «10817.5 V 22000» — من حقول المصدر من غير اختراع قيمة ناقصة. */
    private fun frequencyText(item: JSONObject): String? {
        val frequency = numberText(item.opt("frequency"))
        val polarity = text(item, "polarity")
        val symbol = numberText(item.opt("symbol_rate"))
        val line = listOf(frequency, polarity, symbol)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        return line.ifBlank { null }
    }

    private fun numberText(value: Any?): String {
        if (value == null || value == JSONObject.NULL) return ""
        return when (value) {
            is Number -> formatNumber(value.toDouble())
            else -> value.toString().trim()
        }
    }

    private fun formatNumber(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return ""
        if (value == Math.floor(value)) return value.toLong().toString()
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
    }

    /** القنوات اللي ليها تردد الأول، واللي مالهاش تردد آخر القايمة. */
    private fun sortChannels(out: MutableList<SatelliteChannel>) {
        out.sortWith(
            compareByDescending<SatelliteChannel> { channel ->
                channel.frequency != null || channel.lines.any { it.frequency != null }
            }
                .thenBy { it.searchKey }
                .thenBy { it.id },
        )
    }

    /** نص من JSON بجدول من غير ما «null» تتكتب كاسم. */
    private fun text(item: JSONObject, key: String): String {
        val value = item.opt(key) ?: return ""
        if (value == JSONObject.NULL) return ""
        return value.toString().trim()
    }
}
