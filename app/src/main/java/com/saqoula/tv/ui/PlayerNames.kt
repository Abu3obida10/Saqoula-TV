package com.saqoula.tv.ui

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import java.text.Normalizer
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * 0.61.2 — أسماء اللاعبين بالعربي.
 *
 * البيانات بتيجي من الوركر بأسماء إنجليزي كتير (Aboubacar Diakit، Julian Quinones)،
 * والقواعد هنا زي أسماء القنوات في ChannelNames.kt:
 *  - اللي عربي أصلًا بيفضل زي ما هو (مفيش أي ترجمة عكسية).
 *  - اللي مش معروف بيفضل إنجليزي زي ما هو، والكارت بيكتبه 9sp بـisolate LTR —
 *    أحسن من اسم مخترَع.
 *  - الترجمة بتتقرا من ملف `assets/player_names_ar.json` لو موجود؛ ولو الملف
 *    مش موجود (أو شكله اتغيّر) بنكمل بالإنجليزي عادي من غير أي كرش.
 *
 * الملف بيقبل تلات أشكال، لأن اللي بيرفعه صاحب المشروع ممكن يكون أي واحد فيهم:
 *  1) {"Aboubacar Diakité": "أبوبكر جاكيتي", ...}
 *  2) {"players": {"Aboubacar Diakité": "أبوبكر جاكيتي", ...}}
 *  3) [{"name": "Aboubacar Diakité", "name_ar": "أبوبكر جاكيتي"}, ...]
 * وقيمة العربي ممكن تكون نص، أو أوبجيكت فيه name_ar / player_ar / arabic / ar / name.
 *
 * 0.79.0 — [arabicFuzzy]: مطابقة تقريبية (تشابه ≥ 0.85) لشاشة «الهدافين»،
 * عشان فرق الهمزة والتاء المربوطة والياء في الملف ما تمنعش الترجمة.
 */
internal object PlayerNames {

    private const val ASSET = "player_names_ar.json"

    @Volatile private var loaded = false
    @Volatile private var loading = false
    @Volatile private var byLatin: Map<String, String> = emptyMap()
    private val readyState = mutableStateOf(false)

    /** true بعد ما الملف يخلص تحميله على خيط الخلفية — أي شاشة بتقراها بتتحدث لوحدها. */
    val ready: Boolean get() = readyState.value

    /** نتيجة المطابقة التقريبية لكل اسم، عشان ما تتكررش مع كل رسمة صف. */
    private val fuzzyMemo = HashMap<String, String>()

    /** فهرس المطابقة التقريبية: أول حرف من المفتاح ← قائمة (المفتاح، العربي). */
    @Volatile
    private var byFirstLetter: Map<Char, List<Pair<String, String>>>? = null

    /**
     * 0.90.30: التحميل على خيط الخلفية — ملف الأسماء 3.6 ميجا وكان قراءته على خيط
     * الواجهة بتجمّد صفحة تفاصيل المباراة أول مرة. الدالة بتبدأ التحميل لو لسه
     * ما بدأش وبترجع الجاهزية الحالية من غير أي انتظار.
     */
    fun ensureLoaded(context: Context): Boolean {
        startLoad(context)
        return readyState.value
    }

    fun preload(context: Context) {
        startLoad(context)
    }

    private fun startLoad(context: Context) {
        if (loaded || loading) return
        synchronized(this) {
            if (loaded || loading) return
            loading = true
        }
        val app = context.applicationContext
        Thread({
            val map = runCatching {
                val text = app.assets.open(ASSET).bufferedReader().use { it.readText() }
                parse(text)
            }.getOrDefault(emptyMap())
            val index = buildFirstLetterIndex(map)
            byLatin = map
            byFirstLetter = index
            loaded = true
            loading = false
            readyState.value = true
        }, "saqoula-player-names").start()
    }

    /**
     * الاسم الجاهز للعرض: عربي لو البيانات أو الملف عندهم ترجمة،
     * وإلا null (يعني الكارت يكتب الاسم الإنجليزي زي ما هو).
     */
    fun arabic(raw: String?): String? {
        val isReady = readyState.value
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        if (hasArabic(text)) return text
        if (!isReady && byLatin.isEmpty()) return null

        // «Salah 45» أو «Salah 45'» من بعض المصادر — بنشيل الدقيقة قبل المطابقة.
        val withoutMinute = text
            .substringBefore("'")
            .substringBefore("’")
            .trimEnd { character -> character.isDigit() }
            .trim()
        byLatin[key(withoutMinute)]?.let { return it }
        byLatin[key(text)]?.let { return it }
        return null
    }

    /**
     * 0.79.0 — زي [arabic] بس بمطابقة تقريبية: لو الاسم مش موجود بالحرف في الملف،
     * بندوّر على أقرب اسم بنسبة تشابه ≥ [minScore] (0.85) على المفاتيح المطبَّعة.
     * الفرع بيتقارن مع أسماء بنفس أول حرف وفرق طول ≤ 4، فمفيش لف على الملف كله.
     */
    fun arabicFuzzy(raw: String?, minScore: Double = 0.85): String? {
        arabic(raw)?.let { return it }
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val needle = key(text)
        if (needle.isEmpty()) return null
        fuzzyMemo[needle]?.let { return it.ifBlank { null } }

        val first = needle.firstOrNull() ?: return null
        val candidates = firstLetterIndex()[first].orEmpty()
        var best = ""
        var bestScore = 0.0
        candidates.forEach { (candidate, arabicName) ->
            if (candidate.isEmpty()) return@forEach
            if (kotlin.math.abs(candidate.length - needle.length) > 4) return@forEach
            val score = similarity(needle, candidate)
            if (score > bestScore) {
                bestScore = score
                best = arabicName
            }
        }
        val result = if (bestScore >= minScore) best else ""
        fuzzyMemo[needle] = result
        return result.ifBlank { null }
    }

    private fun buildFirstLetterIndex(map: Map<String, String>): Map<Char, List<Pair<String, String>>> {
        val index = HashMap<Char, MutableList<Pair<String, String>>>()
        map.forEach { (candidate, arabicName) ->
            val first = candidate.firstOrNull() ?: return@forEach
            val bucket = index.getOrPut(first) { mutableListOf() }
            bucket += candidate to arabicName
        }
        return index
    }

    private fun firstLetterIndex(): Map<Char, List<Pair<String, String>>> =
        byFirstLetter ?: emptyMap()

    private fun similarity(first: String, second: String): Double {
        val longest = maxOf(first.length, second.length)
        if (longest == 0) return 0.0
        return 1.0 - distance(first, second).toDouble() / longest
    }

    /** مسافة ليفنشتاين بصفين بس (الذاكرة على التلفزيون مهمة). */
    private fun distance(first: String, second: String): Int {
        if (first == second) return 0
        if (first.isEmpty()) return second.length
        if (second.isEmpty()) return first.length
        var previous = IntArray(second.length + 1) { it }
        var current = IntArray(second.length + 1)
        for (row in 1..first.length) {
            current[0] = row
            val character = first[row - 1]
            for (column in 1..second.length) {
                val cost = if (character == second[column - 1]) 0 else 1
                current[column] = minOf(
                    current[column - 1] + 1,
                    previous[column] + 1,
                    previous[column - 1] + cost,
                )
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[second.length]
    }

    // ----------------------------------------------------------------
    // قراءة الملف
    // ----------------------------------------------------------------

    private fun parse(text: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        val root = runCatching { JSONObject(text) }.getOrNull()
        if (root != null) {
            val nested = root.optJSONObject("players")
                ?: root.optJSONObject("names")
                ?: root.optJSONObject("data")
            collect(nested ?: root, out)
            return out
        }

        val array = runCatching { JSONArray(text) }.getOrNull() ?: return out
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val arabicName = firstText(
                item,
                "name_ar",
                "player_ar",
                "arabic",
                "ar",
                "display_name_ar",
            )
            val latinName = firstText(
                item,
                "name",
                "player",
                "player_name",
                "name_en",
                "english",
                "latin",
            )
            if (arabicName != null && latinName != null) put(out, latinName, arabicName)
        }
        return out
    }

    private fun collect(source: JSONObject, out: MutableMap<String, String>) {
        val keys = source.keys()
        while (keys.hasNext()) {
            val latinName = keys.next()
            val arabicName = when (val value = source.opt(latinName)) {
                is String -> value.trim().takeUnless { it.isBlank() }
                is JSONObject -> firstText(
                    value,
                    "name_ar",
                    "player_ar",
                    "arabic",
                    "ar",
                    "name",
                )
                else -> null
            }
            if (arabicName != null) put(out, latinName, arabicName)
        }
    }

    private fun firstText(source: JSONObject, vararg names: String): String? {
        for (name in names) {
            val value = source.optString(name).trim()
            if (value.isNotEmpty() && value != "null") return value
        }
        return null
    }

    private fun put(out: MutableMap<String, String>, latinName: String, arabicName: String) {
        if (latinName.isBlank() || arabicName.isBlank()) return
        if (!hasArabic(arabicName)) return
        val normalized = key(latinName)
        if (normalized.isEmpty()) return
        out.putIfAbsent(normalized, arabicName.trim())
    }

    // ----------------------------------------------------------------
    // أدوات نصية
    // ----------------------------------------------------------------

    private val arabicLetters = Regex("[\\u0600-\\u06FF]")
    private val latinMarks = Regex("\\p{Mn}+")
    private val latinNoise = Regex("[^a-z0-9 ]")
    private val spaces = Regex("\\s+")

    private fun hasArabic(text: String): Boolean = arabicLetters.containsMatchIn(text)

    /**
     * مفتاح المطابقة: حروف صغيرة، من غير علامات التشكيل اللاتينية
     * (Diakité ← diakite)، ومن غير أي علامات ترقيم — عشان الاسم يطابق
     * بأي شكل اتكتب بيه.
     */
    private fun key(raw: String): String = spaces
        .replace(
            latinNoise.replace(
                latinMarks.replace(
                    Normalizer.normalize(raw.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD),
                    "",
                ),
                " ",
            ),
            " ",
        )
        .trim()
}
