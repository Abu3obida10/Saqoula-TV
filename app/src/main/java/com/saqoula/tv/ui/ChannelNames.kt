package com.saqoula.tv.ui

import com.saqoula.tv.data.MatchChannel

/**
 * 0.59.1 — أسماء القنوات بالعربي.
 *
 * البيانات بتيجي من الوركر بأسماء إنجليزي أحيانًا («Shahid»، «beIN Sports 1»)،
 * والقايمة دي بتحوّلها لعربي قبل ما تتكتب على كارت المباراة. القواعد:
 *  - اللي عربي أصلًا بيفضل زي ما هو (مفيش أي ترجمة عكسية).
 *  - اللي مش في القايمة بيفضل زي ما هو (أحسن من اسم مخترع).
 *  - الرقم اللي بعد الاسم بيتحفظ («beIN Sports 1» ← «بي إن سبورت 1»).
 */
private val channelNames: List<Pair<String, String>> = listOf(
    "bein sports premier" to "بي إن سبورت بريميوم",
    "bein sports xtra" to "بي إن سبورت إكسترا",
    "bein sports max" to "بي إن سبورت ماكس",
    "bein sports news" to "بي إن سبورت نيوز",
    "beinsports" to "بي إن سبورت",
    "bein sports" to "بي إن سبورت",
    "shahid tv" to "شاهد",
    "shahid" to "شاهد",
    "ssc extra" to "إس إس سي إكسترا",
    "ssc news" to "إس إس سي نيوز",
    "ssc" to "إس إس سي",
    "mbc action" to "إم بي سي أكشن",
    "mbc masr" to "إم بي سي مصر",
    "mbc" to "إم بي سي",
    "dubai sports" to "دبي الرياضية",
    "abu dhabi sports" to "أبوظبي الرياضية",
    "ad sports" to "أبوظبي الرياضية",
    "sharjah sports" to "الشارقة الرياضية",
    "al kass" to "الكأس",
    "alkass" to "الكأس",
    "nile sports" to "النيل للرياضة",
    "on sport" to "أون سبورت",
    "on sports" to "أون سبورت",
    "on time sports" to "أون تايم سبورت",
    "time sports" to "تايم سبورت",
    "al nahar" to "النهار",
    "el nahar" to "النهار",
    "dmc sports" to "دي إم سي سبورت",
    "dmc" to "دي إم سي",
    "cbc" to "سي بي سي",
    "al hayah" to "الحياة",
    "el hayah" to "الحياة",
    "rotana" to "روتانا",
    "sada" to "صدى",
    "al masry" to "المصري",
    "el masry" to "المصري",
    "thmanyah" to "ثمانية",
    "youtube" to "يوتيوب",
    "facebook" to "فيسبوك",
)

/** حروف عربية — لو النص فيه حرف عربي مش بنلمسه. */
private val arabicLetters = Regex("[\\u0600-\\u06FF]")

/**
 * اسم القناة جاهز للعرض: عربي لو معروف في القايمة، وإلا النص الأصلي،
 * وnull لو مفيش قناة.
 */
internal fun channelArabicLabel(raw: String?): String? {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty()) return null
    if (arabicLetters.containsMatchIn(text)) return text

    val key = text.lowercase()
    val hit = channelNames.firstOrNull { (latin, _) ->
        key == latin || key.startsWith("$latin ") || key.startsWith("$latin-")
    } ?: return text

    val rest = text.substring(hit.first.length).trim().trim('-', '_', ':')
    return listOf(hit.second, rest).filter { it.isNotBlank() }.joinToString(" ")
}

/**
 * 0.90.26 — القناة دي عربية ولا أجنبية؟ (للكارت الجانبي في صفحة المباراة بس)
 *
 * القواعد:
 *  - «المشتركة» (تعليق إنجليزي زي «1 EN» أو «4K»/UHD) تبقى أجنبية حتى لو على قمر عربي.
 *  - الاسم الأصلي فيه حروف عربية = عربية.
 *  - اسم/علامة قناة عربية معروفة (beIN MENA · أون سبورت · SSC · MBC/شاهد · ثمانية ·
 *    الكأس · stc tv / StarzPlay · TOD · القنوات المصرية والخليجية) = عربية.
 *  - القمر عربي (نايل سات / عرب سات / بدر / إسهيل 26 شرق / يوتلسات 7 و8 غرب) = عربية.
 *  - ملاحظة: nameAr لوحده مش دليل — الترجمة الآلية كتبت عربي لكل قناة أجنبية.
 */
private val arabicChannelBrands: List<String> = listOf(
    "bein sports", "beinsports", "bein sports mena", "bein sports xtra",
    "on sport", "on sports", "on time sports",
    "mbc", "shahid", "ssc", "thmanyah", "stc tv", "starzplay", "tod",
    "jordan sport", "al kass", "dubai sports", "abu dhabi sports", "ad sports",
    "sharjah sports", "nile sports", "dmc sports", "al nahar", "el nahar",
    "cbc", "al hayah", "el hayah", "rotana", "sada", "al masry", "el masry",
    "ksa sports", "saudi sports",
)

private val sharedFeedMarker = Regex(
    "(^|[^a-z])(en|eng|english)([^a-z]|$)|إنجليزية|\\b4k\\b|\\buhd\\b",
    RegexOption.IGNORE_CASE,
)

private val arabicSatelliteMarker = Regex(
    "nilesat|nile sat|arabsat|badr|es.?hail|eutelsat 7 west|eutelsat 8 west",
    RegexOption.IGNORE_CASE,
)

internal fun isArabicChannel(channel: MatchChannel): Boolean {
    val names = listOfNotNull(channel.name, channel.nameEn)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    if (names.isEmpty()) return false
    val joined = names.joinToString(" ")
    if (sharedFeedMarker.containsMatchIn(joined)) return false
    if (arabicLetters.containsMatchIn(joined)) return true
    val key = joined.lowercase()
        .replace("beinsports", "bein sports")
        .replace(Regex("[\\s\\-_]+"), " ")
        .trim()
    if (arabicChannelBrands.any { brand ->
            key == brand || key.startsWith("$brand ") ||
                key.contains(" $brand ") || key.endsWith(" $brand")
        }) return true
    if (channel.satellites.any { arabicSatelliteMarker.containsMatchIn(it.sat.orEmpty()) }) return true
    return false
}
