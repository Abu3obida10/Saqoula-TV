package com.saqoula.tv.ui

import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Locale

/**
 * 0.85.1 — عزل LTR لكل نص فيه وقت/تاريخ/أرقام (HH:mm · mm:ss · عدّاد · نتيجة · تردد)
 * عشان اتجاه RTL ما يقلبش «8:00 م» لـ«00:8 م» ولا «05:24:27» لـ«24:27:05».
 * LRI = \u2066 و PDI = \u2069.
 */
internal fun ltr(raw: String): String {
    val text = raw.trim()
    if (text.isEmpty()) return ""
    return "\u2066" + text + "\u2069"
}

/**
 * عدّاد تنازلي بصيغة HH:MM:SS أو MM:SS، بأرقام لاتينية واحتساب ثابت مهما كانت لغة الجهاز.
 */
internal fun countdownHms(remainingMs: Long): String {
    val total = (remainingMs / 1000L).coerceAtLeast(0L)
    val hours = total / 3_600L
    val minutes = (total % 3_600L) / 60L
    val seconds = total % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

private val CairoZone: ZoneId = ZoneId.of("Africa/Cairo")

/** «8:00 م» بتوقيت القاهرة وبأرقام لاتينية ومعزولة LTR. */
internal fun cairoClockText(kickoff: OffsetDateTime): String {
    val z = kickoff.atZoneSameInstant(CairoZone)
    val hour24 = z.hour
    val hour12 = if (hour24 % 12 == 0) 12 else hour24 % 12
    val suffix = if (hour24 < 12) "ص" else "م"
    return ltr(String.format(Locale.US, "%d:%02d %s", hour12, z.minute, suffix))
}

private val numericToken = Regex("\\d+(?:[.,:]\\d+)*(?:\\s*[-–×/]\\s*\\d+(?:[.,:]\\d+)*)?%?")

/**
 * يعزل كل جزء رقمي/وقت/نتيجة/نسبة/تردد جوه نص عربي من غير ما يقلب ترتيب الكلام:
 * «هدف! ⚽ هالاند (د 34) — 2 - 1» → الرقم والنتيجة معزولين LTR والعربي زي ما هو.
 */
internal fun ltrNumbersIn(raw: String): String {
    if (raw.isEmpty()) return raw
    return numericToken.replace(raw) { ltr(it.value) }
}

/** «الأربعاء 16 ديسمبر • 8:00 م» بتوقيت القاهرة. */
internal fun cairoDateLine(kickoff: OffsetDateTime): String {
    val z = kickoff.atZoneSameInstant(CairoZone)
    val weekday = when (z.dayOfWeek.value) {
        1 -> "الاثنين"
        2 -> "الثلاثاء"
        3 -> "الأربعاء"
        4 -> "الخميس"
        5 -> "الجمعة"
        6 -> "السبت"
        else -> "الأحد"
    }
    val month = when (z.monthValue) {
        1 -> "يناير"
        2 -> "فبراير"
        3 -> "مارس"
        4 -> "أبريل"
        5 -> "مايو"
        6 -> "يونيو"
        7 -> "يوليو"
        8 -> "أغسطس"
        9 -> "سبتمبر"
        10 -> "أكتوبر"
        11 -> "نوفمبر"
        else -> "ديسمبر"
    }
    val day = String.format(Locale.US, "%d", z.dayOfMonth)
    return "$weekday $day $month • ${cairoClockText(kickoff)}"
}
