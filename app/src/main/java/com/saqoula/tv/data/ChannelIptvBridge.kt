package com.saqoula.tv.data

import android.content.Context
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 0.61.0 — جسر بين قناة المباراة وقوايم IPTV.
 *
 * 0.92.3: البحث بقى على مراحل بدل نفس الاسم المطبّع بالحرف:
 *  1) تطابق تام للاسم المطبّع.
 *  2) بداية الاسم (prefix) مع رقم أو لاحقة جودة زيادة.
 *  3) كل كلمات الاسم الأساسية موجودة (token match) بترتيب الأهمية، والأرقام لازم تتطابق.
 * والنتايج مرتبة بالأقرب وأول 18 بديل بيرجعوا.
 */
enum class ChannelQuality(val label: String, val rank: Int) {
    UHD("4K", 4),
    FHD("FHD", 3),
    HD("HD", 2),
    SD("SD", 1),
    UNKNOWN("", 0),
}

data class ChannelHit(
    val name: String,
    val quality: ChannelQuality,
    val sourceId: String,
    val sourceSlot: Int,
    val sourceName: String,
    val group: String,
    val url: String,
    val matchScore: Int = 0,
)

sealed class ChannelMatch {
    data class Found(val hits: List<ChannelHit>) : ChannelMatch()
    data class Missing(val suggestions: List<ChannelHit>) : ChannelMatch()
    object NoSources : ChannelMatch()
}

object ChannelIptvBridge {

    private const val DATA = "channels.dat"
    private const val MAX_HITS = 18

    @Volatile
    private var indexed: Int = 0

    fun indexedCount(): Int = indexed

    suspend fun prepare(context: Context): Int = withContext(Dispatchers.IO) {
        indexed = activeSources(context).sumOf { it.total }
        indexed
    }

    suspend fun lookup(context: Context, vararg names: String?): ChannelMatch =
        withContext(Dispatchers.IO) {
            val sources = activeSources(context)
            if (sources.isEmpty()) return@withContext ChannelMatch.NoSources
            indexed = sources.sumOf { it.total }
            val specs = ArrayList<QuerySpec>()
            for (raw in names) {
                val text = raw?.trim().orEmpty()
                if (text.isEmpty()) continue
                val key = keyOf(text)
                if (key.isEmpty()) continue
                val tokens = key.split(' ').filter { it.isNotBlank() }
                if (tokens.isEmpty()) continue
                if (specs.none { it.key == key }) {
                    specs.add(QuerySpec(key, tokens, tokens.filter { isNumber(it) }))
                }
            }
            if (specs.isEmpty()) return@withContext ChannelMatch.Missing(emptyList())

            val hits = LinkedHashMap<String, ChannelHit>()
            for (source in sources) {
                val file = File(IptvSources.dir(context, source.id), DATA)
                if (!file.isFile) continue
                runCatching {
                    BufferedReader(
                        InputStreamReader(FileInputStream(file), Charsets.UTF_8),
                        1 shl 15,
                    ).use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) continue
                            val parts = line.split('\t')
                            if (parts.size < 4) continue
                            val name = parts[0].trim()
                            val url = parts[3].trim()
                            if (name.isEmpty() || url.isEmpty()) continue
                            val nameKey = keyOf(name)
                            if (nameKey.isEmpty()) continue
                            val nameTokens = nameKey.split(' ').filter { it.isNotBlank() }
                            var best = Int.MAX_VALUE
                            for (spec in specs) {
                                val score = scoreName(spec, nameKey, nameTokens)
                                if (score in 0 until best) best = score
                            }
                            if (best == Int.MAX_VALUE) continue
                            val hit = ChannelHit(
                                name = name,
                                quality = qualityOf(name),
                                sourceId = source.id,
                                sourceSlot = source.slot,
                                sourceName = source.name,
                                group = parts[1].trim(),
                                url = url,
                                matchScore = best,
                            )
                            val old = hits[url]
                            if (old == null || best < old.matchScore) hits[url] = hit
                        }
                    }
                }
            }
            val rankedHits = ranked(hits.values)
            if (rankedHits.isNotEmpty()) ChannelMatch.Found(rankedHits) else ChannelMatch.Missing(emptyList())
        }

    private data class QuerySpec(val key: String, val tokens: List<String>, val numbers: List<String>)

    private fun scoreName(spec: QuerySpec, nameKey: String, nameTokens: List<String>): Int {
        if (nameKey == spec.key) return 0
        val prefix = prefixPenalty(spec.tokens, nameTokens)
        if (prefix >= 0) return 1000 + prefix
        val token = tokenPenalty(spec.tokens, spec.numbers, nameTokens)
        if (token >= 0) return 2000 + token
        return -1
    }

    private fun prefixPenalty(query: List<String>, name: List<String>): Int {
        if (query.isEmpty() || name.size < query.size) return -1
        var cost = 0
        for (i in query.indices) {
            val match = tokenMatch(query[i], name[i])
            if (match < 0) return -1
            cost += match * 5
        }
        for (i in query.size until name.size) {
            val token = name[i]
            if (!isNeutralSuffix(token)) return -1
            cost += 6
        }
        return cost
    }

    private fun tokenPenalty(query: List<String>, numbers: List<String>, name: List<String>): Int {
        if (query.isEmpty() || name.isEmpty()) return -1
        for (number in numbers) {
            if (name.none { it == number }) return -1
        }
        val used = BooleanArray(name.size)
        val positions = IntArray(query.size) { -1 }
        var cost = 0
        for (i in query.indices) {
            val wanted = query[i]
            var bestAt = -1
            var bestMatch = 99
            for (j in name.indices) {
                if (used[j]) continue
                val match = tokenMatch(wanted, name[j])
                if (match < 0) continue
                if (match < bestMatch) {
                    bestMatch = match
                    bestAt = j
                    if (match == 0) break
                }
            }
            if (bestAt < 0) return -1
            used[bestAt] = true
            positions[i] = bestAt
            cost += bestMatch * 5
        }
        var inversions = 0
        for (i in positions.indices) {
            for (j in i + 1 until positions.size) {
                if (positions[i] > positions[j]) inversions++
            }
        }
        cost += inversions * 4
        val extra = (name.size - query.size).coerceAtLeast(0)
        if (extra > 4) return -1
        cost += extra * 5
        return cost
    }

    private val neutralSuffix: Set<String> = setOf(
        "raw", "hq", "lq", "hevc", "h265", "h264", "fullhd", "fhd", "uhd", "4k", "8k",
        "hd", "sd", "1080", "720", "2160", "1080p", "720p", "2160p",
        "backup", "alt", "ar", "en", "us", "uk", "fr",
    )

    private fun isNumber(token: String): Boolean =
        token.isNotEmpty() && token.all { it.isDigit() }

    private fun isNeutralSuffix(token: String): Boolean =
        isNumber(token) || token in neutralSuffix

    private fun tokenMatch(a: String, b: String): Int {
        if (a == b) return 0
        if (isNumber(a) || isNumber(b)) return -1
        if (a.length >= 3 && b.length >= 3 && (a.startsWith(b) || b.startsWith(a))) return 1
        if (a.length >= 4 && b.length >= 4 && oneEditApart(a, b)) return 2
        return -1
    }

    private fun oneEditApart(a: String, b: String): Boolean {
        val diff = a.length - b.length
        if (diff > 1 || diff < -1) return false
        var i = 0
        var j = 0
        var edits = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) {
                i++
                j++
                continue
            }
            if (++edits > 1) return false
            when {
                diff == 0 -> {
                    i++
                    j++
                }
                diff > 0 -> i++
                else -> j++
            }
        }
        if (i < a.length || j < b.length) edits++
        return edits <= 1
    }

    fun qualityOf(raw: String): ChannelQuality {
        val text = raw.lowercase(Locale.ROOT)
        return when {
            text.contains("4k") || text.contains("uhd") || text.contains("2160") ->
                ChannelQuality.UHD

            text.contains("fhd") || text.contains("fullhd") || text.contains("full hd") ||
                text.contains("1080") || text.contains("hevc") || text.contains("h265") ||
                text.contains("h 265") -> ChannelQuality.FHD

            text.contains(" hd") || text.contains("hd ") || text.endsWith("hd") ||
                text.contains("[hd]") -> ChannelQuality.HD

            text.contains(" sd") || text.contains("sd ") || text.endsWith("sd") ->
                ChannelQuality.SD

            else -> ChannelQuality.UNKNOWN
        }
    }

    private val dropTokens: Set<String> = setOf(
        "hd", "sd", "fhd", "uhd", "4k", "8k", "hevc", "h265",
        "h264", "fullhd", "full", "1080", "720", "2160", "1080p", "720p", "2160p",
        "قناه", "قناة", "channel", "ch", "بث", "مباشر", "live", "tv", "iptv",
        "جوده", "جودة", "sat", "باقه", "باقة", "اتش", "دي", "اتشدي", "plus",
    )

    private val phrases: List<Pair<String, String>> = listOf(
        " اون تايم سبورت " to " on time sport ",
        " اون سبورت " to " on sport ",
        " بي ان سبورت " to " bein sport ",
        " بين سبورت " to " bein sport ",
        " بي ان " to " bein ",
        " بين " to " bein ",
        " اس اس سي " to " ssc ",
        " ام بي سي " to " mbc ",
        " دي ام سي " to " dmc ",
        " سي بي سي " to " cbc ",
        " ابو ظبي " to " abu dhabi ",
        " ابوظبي " to " abu dhabi ",
        " شاهد نت " to " shahid ",
        " شاهد " to " shahid ",
        " ثمانيه " to " thmanyah ",
        " اون " to " on ",
        " الكاس " to " alkass ",
        " نايل سات " to " nilesat ",
        " روتانا " to " rotana ",
        " النهار " to " nahar ",
        " الحياه " to " hayah ",
        " المصري " to " masry ",
        " دبي " to " dubai ",
        " صدى " to " sada ",
        " يوتيوب " to " youtube ",
        " اتش دي " to " ",
    )

    private val singleTokens: Map<String, String> = mapOf(
        "سبورت" to "sport",
        "سبور" to "sport",
        "سپورت" to "sport",
        "اكشن" to "action",
        "نيوز" to "news",
        "ماكس" to "max",
        "بريميوم" to "premium",
        "اكسترا" to "extra",
        "برو" to "pro",
        "beinsports" to "bein sport",
        "binsports" to "bein sport",
        "xtra" to "extra",
        "sports" to "sport",
        "serbia" to "srb",
        "srbija" to "srb",
    )

    private const val ARABIC_DIGITS = "٠١٢٣٤٥٦٧٨٩"
    private const val PERSIAN_DIGITS = "۰۱۲۳۴۵۶۷۸۹"

    fun keyOf(raw: String): String {
        val lowered = raw.lowercase(Locale.ROOT)
        val folded = StringBuilder(lowered.length)
        for (character in lowered) {
            val mapped = when (character) {
                'أ', 'إ', 'آ', 'ٱ', 'ٲ', 'ٳ' -> 'ا'
                'ى', 'ئ' -> 'ي'
                'ؤ' -> 'و'
                'ة' -> 'ه'
                'ک' -> 'ك'
                'ی' -> 'ي'
                else -> character
            }
            val code = mapped.code
            if (code in 0x064B..0x065F || code == 0x0670 || code == 0x0640) continue
            if (character in ARABIC_DIGITS) {
                folded.append('0' + ARABIC_DIGITS.indexOf(character))
                continue
            }
            if (character in PERSIAN_DIGITS) {
                folded.append('0' + PERSIAN_DIGITS.indexOf(character))
                continue
            }
            folded.append(mapped)
        }

        val builder = StringBuilder(folded.length)
        for (character in folded) {
            if (character.isLetterOrDigit()) builder.append(character) else builder.append(' ')
        }

        var spaced = " " + builder.toString().trim() + " "
        for (pair in phrases) {
            if (spaced.contains(pair.first)) spaced = spaced.replace(pair.first, pair.second)
        }

        val parts = ArrayList<String>(6)
        for (piece in spaced.split(' ')) {
            val token = piece.trim()
            if (token.isEmpty()) continue
            if (dropTokens.contains(token)) continue
            val mapped = singleTokens[token] ?: token
            if (mapped.isNotEmpty()) parts.add(mapped)
        }
        if (parts.isEmpty()) return ""
        if (parts.size >= 2 && parts.all { it.length == 1 }) {
            return parts.joinToString("")
        }
        return parts.joinToString(" ")
    }

    private fun activeSources(context: Context): List<IptvSource> =
        runCatching { IptvSources.list(context) }
            .getOrDefault(emptyList())
            .filter { it.active && it.total > 0 }

    private fun ranked(hits: Collection<ChannelHit>): List<ChannelHit> {
        val list = ArrayList(hits)
        list.sortWith(
            compareBy<ChannelHit> { it.matchScore }
                .thenByDescending { it.quality.rank }
                .thenBy { it.sourceSlot }
                .thenBy { it.name.length }
                .thenBy { it.name },
        )
        return if (list.size > MAX_HITS) ArrayList(list.subList(0, MAX_HITS)) else list
    }
}
