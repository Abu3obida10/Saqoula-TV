package com.saqoula.tv.ui

import com.saqoula.tv.data.FixtureSatellite

/**
 * 0.46.0 — سطر «القمر/التردد» لكارت المباراة وصفحة التفاصيل.
 *
 * المصدر بيكتب القمر إنجليزي («Nilesat 7.0W»، «Badrsat 26.0E») والتردد
 * «11862 V 27500». بنعرضه بالشكل المضغوط المتفق عليه: «نايل سات 7W • 11862 V» —
 * اسم القمر بالعربي لو معروف، والدرجة من غير كسر صفري، والتردد على الترميز
 * والقطبية. القمر اللي مش في القايمة بيتكتب زي ما هو من المصدر (مفيش ترجمة حرفية).
 */
private val satelliteNames: List<Pair<String, String>> = listOf(
    "nilesat" to "نايل سات",
    "badrsat" to "بدر سات",
    "badr" to "بدر",
    "arabsat" to "عرب سات",
    "hotbird" to "هوت بيرد",
    "eutelsat" to "يوتلسات",
    "hellassat" to "هيلاس سات",
    "hellas" to "هيلاس سات",
    "turksat" to "ترك سات",
    "intelsat" to "إنتل سات",
    "yamal" to "يامال",
    "astra" to "أسترا",
    "express" to "إكسبريس",
    "eshail" to "إسهيل",
    "amos" to "عاموس",
    "azerspace" to "آزرسبيس",
    "bulgariasat" to "بلغاريا سات",
    "thaicom" to "ثايكوم",
    "kazsat" to "كاز سات",
    "dror" to "درور",
    "hispasat" to "هسباسات",
)

/** آخر جزء في اسم القمر: الدرجة والاتجاه («7.0W»، «26.0E»). */
private val satelliteDegrees = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*([EW])$")

/** «نايل سات 7W • 11862 V» لقمر واحد، وnull لو مفيش قمر ولا تردد. */
internal fun satelliteLabel(satellite: FixtureSatellite): String? {
    val sat = satellite.sat?.trim().orEmpty()
    val tp = satellite.tp?.trim().orEmpty()
    val parts = listOf(satelliteName(sat), frequencyLabel(tp)).filter { it.isNotBlank() }
    if (parts.isEmpty()) return null
    return parts.joinToString(" • ")
}

/** كل الأقمار في سطر واحد (صفحة التفاصيل). */
internal fun satellitesLabel(satellites: List<FixtureSatellite>): String? {
    val labels = satellites.mapNotNull { satelliteLabel(it) }
    if (labels.isEmpty()) return null
    return labels.joinToString(" | ")
}

/** نسخة الكارت: أول قمرين بس و«+N» لو فيه أكتر — عشان السطر ما يتقصش. */
internal fun satellitesCompact(satellites: List<FixtureSatellite>): String? {
    val labels = satellites.mapNotNull { satelliteLabel(it) }
    if (labels.isEmpty()) return null
    val shown = labels.take(2).joinToString(" | ")
    val extra = labels.size - 2
    return if (extra > 0) shown + " +" + extra else shown
}

/** اسم القمر بالعربي + الدرجة؛ اللي مش في القايمة بيتكتب زي ما هو. */
private fun satelliteName(raw: String): String {
    if (raw.isBlank()) return ""
    val match = satelliteDegrees.find(raw)
    val head = (match?.let { raw.substring(0, it.range.first) } ?: raw).trim().trim('-', '_', '/')
    val key = head.lowercase().filter { it.isLetter() }
    val label = satelliteNames.firstOrNull { (latin, _) -> key.contains(latin) }?.second
        ?: head.ifBlank { raw }
    val degrees = match?.let { cleanDegrees(it.groupValues[1]) + it.groupValues[2].uppercase() }
    return listOf(label, degrees.orEmpty()).filter { it.isNotBlank() }.joinToString(" ")
}

/** «7.0» ← «7» و«7.5» تفضل «7.5». */
private fun cleanDegrees(raw: String): String =
    if (raw.contains('.') && raw.endsWith(".0")) raw.dropLast(2) else raw

/** «11862 V 27500» ← «11862 V» (التردد والقطبية بس). */
private fun frequencyLabel(tp: String): String {
    if (tp.isBlank()) return ""
    val tokens = tp.split(' ', '\t', '\n').filter { it.isNotBlank() }
    return tokens.take(2).joinToString(" ")
}
