package com.saqoula.tv.data

import android.content.Context
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 0.61.0 — جسر بين قناة المباراة وقوايم IPTV.
 *
 * قناة المباراة بتيجي من fixtures.json بشكل («بي إن سبورت 1»، «beIN Sports 1») وقوايم
 * المستخدم مكتوبة بشكل تالت («BEIN SPORTS 1 FHD»، «beIN 1 HD»، «beIN SPORTS 1 +1»).
 * فالمطابقة بتحصل على اسم مطبّع مش على النص زي ما هو:
 *
 *  - شيل الجودات واللاحقات: HD / SD / FHD / UHD / 4K / HEVC / H265 / 1080 / +1 / «اتش دي».
 *  - توحيد العربي: أ إ آ ← ا، ى ← ي، ة ← ه، ؤ ← و، ئ ← ي، وشيل التشكيل والتطويل.
 *  - توحيد العربي/الإنجليزي: شاهد ← shahid، بي إن ← bein، أون ← on، ثمانية ← thmanyah،
 *    إس إس سي ← ssc، إم بي سي ← mbc، دي إم سي ← dmc، سي بي سي ← cbc، سبورت ← sport.
 *  - أي علامة ترقيم أو رمز بيتحول لمسافة، والأرقام العربية بتتحول لاتيني.
 *
 * الفهرس بيتبني مرة واحدة في الذاكرة (الاسم المطبّع ← القنوات، وكلمة ← الأسماء اللي
 * فيها الكلمة) لكل القوايم النشطة مع بعض، فالبحث عند الضغط على «شاهد» بيلاقي النتيجة
 * على طول من غير مسح 800 ألف قناة كل مرة. والفهرس بيتبني تاني بس لو القوايم اتغيرت.
 *
 * الترتيب: تام ← جزئي (كل كلمات الاسم موجودة بنسبة تغطية 60% على الأقل) ← أقرب نتائج،
 * والنتائج مرتبة بالأعلى جودة الأول (4K ثم FHD ثم HD ثم SD).
 */
enum class ChannelQuality(val label: String, val rank: Int) {
    UHD("4K", 4),
    FHD("FHD", 3),
    HD("HD", 2),
    SD("SD", 1),
    UNKNOWN("", 0),
}

/** قناة واحدة لقيت في القوايم، مع مصدرها وجودتها. */
data class ChannelHit(
    val name: String,
    val quality: ChannelQuality,
    val sourceId: String,
    val sourceSlot: Int,
    val sourceName: String,
    val group: String,
    val url: String,
)

/** نتيجة البحث عن قناة مباراة في القوايم. */
sealed class ChannelMatch {
    /** لقيناها — [hits] مرتبة بالأعلى جودة الأول (أول واحدة هي التشغيل المباشر). */
    data class Found(val hits: List<ChannelHit>) : ChannelMatch()

    /** مفيش نسخة مطابقة؛ [suggestions] أقرب اللي في القوايم (ممكن تكون فاضية). */
    data class Missing(val suggestions: List<ChannelHit>) : ChannelMatch()

    /** مفيش أي قائمة مضافة على الجهاز. */
    object NoSources : ChannelMatch()
}

object ChannelIptvBridge {

    private const val DATA = "channels.dat"

    /** سقف الفهرس في الذاكرة — الجهاز 1 جيجا رام بـ192 ميجا heap. */
    private const val MAX_CHANNELS = 30_000
    private const val MAX_PER_KEY = 12
    private const val MAX_KEYS_PER_TOKEN = 400
    private const val MIN_COVERAGE = 60

    private val lock = Mutex()

    @Volatile
    private var signature: String = ""

    @Volatile
    private var exact: Map<String, List<ChannelHit>> = emptyMap()

    @Volatile
    private var tokens: Map<String, List<String>> = emptyMap()

    @Volatile
    private var indexed: Int = 0

    /** عدد القنوات المفهرسة دلوقتي (0 لو لسه مفيش فهرس). */
    fun indexedCount(): Int = indexed

    /**
     * بناء الفهرس مرة واحدة لشاشة المباراة (بيتنادى عند فتح الشاشة/الكارت).
     * بيرجع عدد القنوات المفهرسة.
     */
    suspend fun prepare(context: Context): Int = withContext(Dispatchers.IO) {
        val sources = activeSources(context)
        ensureIndex(context, sources)
        indexed
    }

    /**
     * البحث عن قناة المباراة: [names] هي كل الأشكال اللي عارفينها للاسم
     * (المعروض + الإنجليزي) وبنطابق على أي واحد فيهم.
     */
    suspend fun lookup(context: Context, vararg names: String?): ChannelMatch =
        withContext(Dispatchers.IO) {
            val sources = activeSources(context)
            if (sources.isEmpty()) return@withContext ChannelMatch.NoSources
            ensureIndex(context, sources)
            val index = exact
            if (index.isEmpty()) return@withContext ChannelMatch.Missing(emptyList())
            val tokenIndex = tokens

            val queries = ArrayList<String>(names.size)
            for (raw in names) {
                val text = raw?.trim().orEmpty()
                if (text.isEmpty()) continue
                val key = keyOf(text)
                if (key.isNotEmpty() && !queries.contains(key)) queries.add(key)
            }
            if (queries.isEmpty()) return@withContext ChannelMatch.Missing(emptyList())

            // 1) تطابق تام بعد التطبيع.
            val found = LinkedHashMap<String, ChannelHit>()
            for (query in queries) {
                index[query].orEmpty().forEach { hit ->
                    if (!found.containsKey(hit.url)) found[hit.url] = hit
                }
            }
            if (found.isNotEmpty()) {
                return@withContext ChannelMatch.Found(ranked(found.values))
            }

            // 2) تطابق جزئي: بنلمّ الأسماء اللي فيها كلمات الاسم من فهرس الكلمات.
            val scores = HashMap<String, Int>()
            for (query in queries) {
                val wanted = query.split(' ')
                if (wanted.isEmpty()) continue
                var seeds = 0
                for (word in wanted) {
                    if (word.length < 2) continue
                    seeds += 1
                    tokenIndex[word].orEmpty().forEach { key ->
                        if (key != query) {
                            val keyTokens = key.split(' ')
                            var matched = 0
                            for (token in keyTokens) {
                                if (wanted.contains(token)) matched += 1
                            }
                            if (matched > 0) {
                                val coverage = matched * 100 / wanted.size
                                val surplus = (keyTokens.size - wanted.size).coerceAtLeast(0)
                                val score = coverage - surplus * 6
                                val previous = scores[key]
                                if (previous == null || score > previous) scores[key] = score
                            }
                        }
                    }
                    if (seeds >= 2) break
                }
            }

            if (scores.isEmpty()) {
                return@withContext ChannelMatch.Missing(emptyList())
            }

            val ordered = scores.entries.sortedByDescending { it.value }
            val best = ordered.first()
            val collected = LinkedHashMap<String, ChannelHit>()
            var used = 0
            for (entry in ordered) {
                if (used >= 3) break
                index[entry.key].orEmpty().forEach { hit ->
                    if (!collected.containsKey(hit.url)) collected[hit.url] = hit
                }
                used += 1
            }
            val hits = ranked(collected.values)
            if (best.value >= MIN_COVERAGE) {
                ChannelMatch.Found(hits)
            } else {
                ChannelMatch.Missing(hits.take(6))
            }
        }

    /** جودة القناة من اسمها — «beIN Sports 1 FHD» ← FHD. */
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

    // ------------------------------------------------------------------
    // التطبيع
    // ------------------------------------------------------------------

    private val dropTokens: Set<String> = setOf(
        "hd", "sd", "fhd", "uhd", "4k", "8k", "hevc", "h265", "h264",
        "fullhd", "full", "1080", "720", "2160", "1080p", "720p", "2160p",
        "قناه", "قناة", "channel", "ch", "بث", "مباشر", "live", "tv", "iptv",
        "جوده", "جودة", "sat", "باقه", "باقة", "اتش", "دي", "اتشدي",
    )

    /** عبارات عربي/إنجليزي بتتوحّد قبل التقطيع (الأطول الأول). */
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

    /** كلمات مفردة بتتوحّد. */
    private val singleTokens: Map<String, String> = mapOf(
        "سبورت" to "sport",
        "سبور" to "sport",
        "سپورت" to "sport",
        "اكشن" to "action",
        "نيوز" to "news",
        "ماكس" to "max",
        "بريميوم" to "premium",
        "اكسترا" to "xtra",
        "برو" to "pro",
        "beinsports" to "bein sport",
        "binsports" to "bein sport",
    )

    private const val ARABIC_DIGITS = "٠١٢٣٤٥٦٧٨٩"
    private const val PERSIAN_DIGITS = "۰۱۲۳۴۵۶۷۸۹"

    /** الاسم المطبّع اللي بنطابق عليه. */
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
            // التشكيل والتطويل مش جزء من الاسم.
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
            parts.add(singleTokens[token] ?: token)
        }
        if (parts.isEmpty()) return ""
        // «ssc» و«mbc» بعد التطبيع ممكن تطلع حروف مفصولة.
        if (parts.size >= 2 && parts.all { it.length == 1 }) {
            return parts.joinToString("")
        }
        return parts.joinToString(" ")
    }

    // ------------------------------------------------------------------
    // الفهرس
    // ------------------------------------------------------------------

    private fun activeSources(context: Context): List<IptvSource> =
        runCatching { IptvSources.list(context) }
            .getOrDefault(emptyList())
            .filter { it.active && it.total > 0 }

    private suspend fun ensureIndex(context: Context, sources: List<IptvSource>) {
        val sig = sources.joinToString("|") { it.id + ":" + it.total + ":" + it.builtAtMs }
        if (sig == signature) return
        lock.withLock {
            if (sig == signature) return@withLock
            val built = build(context, sources)
            exact = built.first
            tokens = built.second
            indexed = built.third
            signature = sig
        }
    }

    private fun build(
        context: Context,
        sources: List<IptvSource>,
    ): Triple<Map<String, List<ChannelHit>>, Map<String, List<String>>, Int> {
        val byKey = HashMap<String, MutableList<ChannelHit>>(4096)
        val byToken = HashMap<String, MutableList<String>>(4096)
        var count = 0
        for (source in sources) {
            if (count >= MAX_CHANNELS) break
            val file = File(IptvSources.dir(context, source.id), DATA)
            if (!file.isFile) continue
            runCatching {
                val reader = BufferedReader(
                    InputStreamReader(FileInputStream(file), Charsets.UTF_8),
                    1 shl 15,
                )
                try {
                    while (count < MAX_CHANNELS) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) continue
                        val parts = line.split('\t')
                        if (parts.size < 4) continue
                        val name = parts[0].trim()
                        val url = parts[3].trim()
                        if (name.isEmpty() || url.isEmpty()) continue
                        val key = keyOf(name)
                        if (key.isEmpty()) continue
                        val hit = ChannelHit(
                            name = name,
                            quality = qualityOf(name),
                            sourceId = source.id,
                            sourceSlot = source.slot,
                            sourceName = source.name,
                            group = parts[1].trim(),
                            url = url,
                        )
                        val bucket = byKey[key]
                        if (bucket == null) {
                            byKey[key] = arrayListOf(hit)
                        } else if (bucket.size < MAX_PER_KEY && bucket.none { it.url == url }) {
                            bucket.add(hit)
                        }
                        for (token in key.split(' ')) {
                            if (token.length < 2) continue
                            val keys = byToken[token]
                            if (keys == null) {
                                byToken[token] = arrayListOf(key)
                            } else if (keys.size < MAX_KEYS_PER_TOKEN && keys.none { it == key }) {
                                keys.add(key)
                            }
                        }
                        count += 1
                    }
                } finally {
                    runCatching { reader.close() }
                }
            }
        }
        val exactIndex = HashMap<String, List<ChannelHit>>(byKey.size)
        byKey.forEach { (key, value) -> exactIndex[key] = value.toList() }
        val tokenIndex = HashMap<String, List<String>>(byToken.size)
        byToken.forEach { (key, value) -> tokenIndex[key] = value.toList() }
        return Triple(exactIndex, tokenIndex, count)
    }

    /** ترتيب: الأعلى جودة الأول، وبعدين ترتيب القايمة، وبعدين الاسم الأقصر. */
    private fun ranked(hits: Collection<ChannelHit>): List<ChannelHit> {
        val list = ArrayList<ChannelHit>(hits)
        list.sortWith(
            compareByDescending<ChannelHit> { it.quality.rank }
                .thenBy { it.sourceSlot }
                .thenBy { it.name.length }
                .thenBy { it.name },
        )
        return list
    }
}
