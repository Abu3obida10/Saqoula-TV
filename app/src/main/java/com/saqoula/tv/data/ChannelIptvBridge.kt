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

    private const val MIN_COVERAGE = 60

    @Volatile
    private var indexed: Int = 0

    /** عدد القنوات في المصادر النشطة (من غير ما نحمّل الفهرس كله في الذاكرة). */
    fun indexedCount(): Int = indexed

    /**
     * 0.91.1: البحث بقى بيمر على كل ملفات المصادر النشطة سطر سطر — من غير سقف
     * 30 ألف قناة (كان بيرمي باقي حساب Xtream) ومن غير حد 12 نسخة للاسم.
     * الذاكرة ثابتة صغيرة على أجهزة 1 جيجا، وكل النتايج المطابقة بترجع.
     */
    suspend fun prepare(context: Context): Int = withContext(Dispatchers.IO) {
        indexed = activeSources(context).sumOf { it.total }
        indexed
    }

    /**
     * البحث عن قناة المباراة: [names] كل الأشكال المعروفة للاسم.
     * بيرجع كل النسخ المطابقة من كل المصادر — RAW/HD/FHD/4K/EN — ومن غير حد،
     * والأسماء زي ما هي في المصدر بالحرف.
     */
    suspend fun lookup(context: Context, vararg names: String?): ChannelMatch =
        withContext(Dispatchers.IO) {
            val sources = activeSources(context)
            if (sources.isEmpty()) return@withContext ChannelMatch.NoSources
            indexed = sources.sumOf { it.total }
            val queries = ArrayList<String>()
            val queryTokens = ArrayList<List<String>>()
            for (raw in names) {
                val text = raw?.trim().orEmpty()
                if (text.isEmpty()) continue
                val key = keyOf(text)
                if (key.isNotEmpty() && !queries.contains(key)) {
                    queries.add(key)
                    queryTokens.add(key.split(' ').filter { it.isNotBlank() })
                }
            }
            if (queries.isEmpty()) return@withContext ChannelMatch.Missing(emptyList())

            val exact = LinkedHashMap<String, ChannelHit>()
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
                            if (queries.indices.none { strictTokens(queryTokens[it], nameTokens) }) continue
                            val hit = ChannelHit(
                                name = name,
                                quality = qualityOf(name),
                                sourceId = source.id,
                                sourceSlot = source.slot,
                                sourceName = source.name,
                                group = parts[1].trim(),
                                url = url,
                            )
                            if (!exact.containsKey(url)) exact[url] = hit
                        }
                    }
                }
            }
            val hits = ranked(exact.values)
            if (hits.isNotEmpty()) ChannelMatch.Found(hits) else ChannelMatch.Missing(emptyList())
        }

    private fun strictTokens(q: List<String>, n: List<String>): Boolean {
        val extra = setOf(
            "raw", "hq", "lq", "hevc", "h265", "h264", "fullhd", "fhd", "uhd", "4k", "8k",
            "hd", "sd", "1080", "720", "2160", "1080p", "720p", "2160p", "backup", "alt", "ar", "en",
        )
        if (q.isEmpty() || n.size < q.size) return false
        var s = 0
        while (s < n.size && n[s] in extra) s++
        if (n.size - s < q.size) return false
        for (i in q.indices) {
            val a = q[i]
            val b = n[s + i]
            if (a == b) continue
            if (a.length < 4 || b.length < 4) return false
            var d = 0
            var x = 0
            var y = 0
            while (x < a.length && y < b.length) {
                if (a[x] == b[y]) {
                    x++
                    y++
                    continue
                }
                d++
                if (d > 1) return false
                if (a.length > b.length) x++ else if (b.length > a.length) y++ else {
                    x++
                    y++
                }
            }
            if (d + (a.length - x) + (b.length - y) > 1) return false
        }
        var p = s + q.size
        while (p < n.size) {
            val t = n[p]
            p++
            if (t in extra) continue
            if (t.length >= 3 && t.all { it.isDigit() }) continue
            return false
        }
        return true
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

    /** ترتيب: المصدر ثم الجروب ثم الأعلى جودة ثم الاسم — البداية بالسورس/الجروب. */
    private fun ranked(hits: Collection<ChannelHit>): List<ChannelHit> {
        val list = ArrayList<ChannelHit>(hits)
        list.sortWith(
            compareBy<ChannelHit> { it.sourceSlot }
                .thenBy { it.group.lowercase(Locale.ROOT) }
                .thenByDescending { it.quality.rank }
                .thenBy { it.name.length }
                .thenBy { it.name },
        )
        return list
    }
}
