package com.saqoula.tv.data

import java.util.Locale

/**
 * 0.91.1 — مطابقة أسماء قنوات IPTV في البحث.
 *
 * «بي إن 1» بيلاقي «beIN Sports 1 HD» و«BEIN 1 FHD» و«beIN 1 RAW» بنفس الكفاءة،
 * من غير ما يتغيّر الاسم المعروض — الاسم بيتكتب زي المصدر بالحرف.
 * التنطبيع للمطابقة بس: همزات/تاء مربوطة/أرقام عربي/شرطات + كلمات القناة الشائعة.
 */
object IptvSearch {

    private val spaces = Regex("\\s+")

    // Diacritics check by code point instead of a Regex per character.
    private fun isDiacritic(code: Int): Boolean =
        code in 0x064B..0x065F || code == 0x0670 || code == 0x0640

    private fun isLatin(text: String): Boolean {
        for (ch in text) if (ch.code > 0x7F) return false
        return true
    }
    private val arabicDigits = "٠١٢٣٤٥٦٧٨٩"
    private val persianDigits = "۰۱۲۳۴۵۶۷۸۹"

    fun fold(raw: String): String {
        val lowered = raw.trim().lowercase(Locale.ROOT)
        val out = StringBuilder(lowered.length)
        for (ch in lowered) {
            val mapped = when (ch) {
                'أ', 'إ', 'آ', 'ٱ', 'ٲ', 'ٳ' -> 'ا'
                'ى', 'ئ' -> 'ي'
                'ؤ' -> 'و'
                'ة' -> 'ه'
                'ک' -> 'ك'
                'ی' -> 'ي'
                else -> ch
            }
            if (isDiacritic(ch.code)) continue
            val ai = arabicDigits.indexOf(ch)
            if (ai >= 0) {
                out.append(('0'.code + ai).toChar())
                continue
            }
            val pi = persianDigits.indexOf(ch)
            if (pi >= 0) {
                out.append(('0'.code + pi).toChar())
                continue
            }
            if (mapped.isLetterOrDigit()) out.append(mapped) else out.append(' ')
        }
        return out.toString().replace(spaces, " ").trim()
    }

    /** كلمات البحث بعد التنطبيع (نفس مفاتيح ChannelIptvBridge.keyOf). */
    fun tokens(raw: String): List<String> =
        ChannelIptvBridge.keyOf(raw).split(' ').filter { it.isNotBlank() }

    /**
     * هل اسم القناة [rawName] يطابق البحث [rawQuery]؟
     * بندوّر بالنص زي ما هو، وبعد تطبيع العربي، وبكلمات البحث جوه الاسم
     * (فعربي أو إنجليزي أو خلط الاتنين يطابقوا).
     */
    fun matches(rawName: String, rawQuery: String, queryTokens: List<String> = tokens(rawQuery)): Boolean {
        val name = rawName.trim()
        val query = rawQuery.trim()
        if (name.isEmpty()) return false
        if (query.isEmpty()) return true
        if (name.contains(query, ignoreCase = true)) return true
        // Latin names: plain comparison, no Arabic folding, no regex.
        if (isLatin(name) && isLatin(query)) {
            val plain = name.lowercase(Locale.ROOT)
                .replace('-', ' ').replace('_', ' ').replace('/', ' ')
            if (plain.contains(query.lowercase(Locale.ROOT))) return true
            if (queryTokens.isEmpty()) return false
            val words = plain.split(' ').filter { it.isNotBlank() }
            return queryTokens.all { tok ->
                words.any { w -> w == tok || w.startsWith(tok) || (tok.length >= 3 && tok.startsWith(w)) }
            }
        }
        val foldedName = fold(name)
        val foldedQuery = fold(query)
        if (foldedQuery.isNotEmpty() && foldedName.contains(foldedQuery)) return true
        if (queryTokens.isEmpty()) return false
        val lowerName = name.lowercase(Locale.ROOT).replace('-', ' ').replace('_', ' ')
        if (queryTokens.all { tok -> lowerName.contains(tok) }) return true
        val nameKeyTokens = foldedName.split(' ').filter { it.isNotBlank() }
        if (nameKeyTokens.isEmpty()) return false
        return queryTokens.all { tok ->
            nameKeyTokens.any { nt -> nt == tok || nt.startsWith(tok) || tok.startsWith(nt) && nt.length >= 3 }
        }
    }

    /** درجة التطابق: 200 تام، 60–100 جزئي، أقل من كده قريب. */
    fun score(rawName: String, rawQuery: String, queryTokens: List<String>): Int {
        val nameKey = ChannelIptvBridge.keyOf(rawName)
        if (nameKey.isEmpty()) return -1
        val queryKey = ChannelIptvBridge.keyOf(rawQuery)
        if (queryKey.isNotEmpty() && nameKey == queryKey) return 200
        if (queryTokens.isEmpty()) return -1
        val nameTokens = nameKey.split(' ').filter { it.isNotBlank() }
        var matched = 0
        for (tok in queryTokens) {
            if (nameTokens.any { nt -> nt == tok || nt.startsWith(tok) || (tok.length >= 3 && tok.startsWith(nt)) }) {
                matched += 1
            }
        }
        if (matched == 0) {
            // تطابق بالنص المطبّع (عربي/إنجليزي)
            if (matches(rawName, rawQuery, queryTokens)) return 60
            return -1
        }
        val coverage = matched * 100 / queryTokens.size
        val surplus = (nameTokens.size - queryTokens.size).coerceAtLeast(0)
        return coverage - surplus * 6
    }
}
