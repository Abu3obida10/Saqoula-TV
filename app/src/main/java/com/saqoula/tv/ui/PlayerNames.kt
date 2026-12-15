package com.saqoula.tv.ui

import android.content.Context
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
 *    مش موجود (أو شكله اتغيّر) بنكمل بالإنجليزي عادي من غير أي كراش.
 *
 * الملف بيقبل تلات أشكال، لأن اللي بيرفعه صاحب المشروع ممكن يكون أي واحد فيهم:
 *  1) {"Aboubacar Diakité": "أبوبكر جاكيتي", ...}
 *  2) {"players": {"Aboubacar Diakité": "أبوبكر جاكيتي", ...}}
 *  3) [{"name": "Aboubacar Diakité", "name_ar": "أبوبكر جاكيتي"}, ...]
 * وقيمة العربي ممكن تكون نص، أو أوبجيكت فيه name_ar / player_ar / arabic / ar / name.
 */
internal object PlayerNames {

    private const val ASSET = "player_names_ar.json"

    private var loaded = false
    private var byLatin: Map<String, String> = emptyMap()

    /** بتتنادى مرة واحدة لكل عملية (الشاشة بتناديها في remember). */
    fun ensureLoaded(context: Context) {
        if (loaded) return
        loaded = true
        byLatin = runCatching {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            parse(text)
        }.getOrDefault(emptyMap())
    }

    /**
     * الاسم الجاهز للعرض: عربي لو البيانات أو الملف عندهم ترجمة،
     * وإلا null (يعني الكارت يكتب الاسم الإنجليزي زي ما هو).
     */
    fun arabic(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        if (hasArabic(text)) return text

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
