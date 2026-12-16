package com.saqoula.tv.ui

import androidx.compose.ui.graphics.Color
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.TeamMatch
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * تنسيقات مشتركة بين شاشة «كل المباريات» وصفحة تفاصيل المباراة،
 * عشان التاريخ والحالة والنتيجة يتعرضوا بنفس الشكل في المكانين.
 * 0.85.1: كل الأرقام والأوقات والنتايج بتتعرض بـLTR isolation (ltr()) بأرقام لاتينية.
 */
internal val matchLocale: Locale = Locale("ar", "EG")
internal val matchFullFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE d MMMM • h:mm a", matchLocale)
internal val matchShortFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM", Locale.US)

/** 0.56.0 — كل وقت بيطلع في التطبيق بيتحول للقاهرة قبل التنسيق. */
internal val cairoZone: java.time.ZoneId = java.time.ZoneId.of("Africa/Cairo")

internal fun OffsetDateTime.inCairo(): java.time.ZonedDateTime =
    atZoneSameInstant(cairoZone)

/**
 * اسم الفريق بالعربي الأول؛ لو القيمة العربية null بيرجع الاسم الإنجليزي،
 * ولو الاتنين فاضيين بيرجع نص فاضي (مفيش «لم يُعلن» في الشاشة).
 */
internal fun matchTeamName(raw: String, arabic: String?): String {
    val translated = arabic?.trim().orEmpty()
    if (translated.isNotBlank()) return translated
    return raw.trim()
}

internal fun matchScoreText(match: ClubMatch): String {
    val home = match.homeScore
    val away = match.awayScore
    return if (home != null && away != null) ltr("$home - $away") else ""
}

internal fun isLiveMatch(match: ClubMatch): Boolean =
    match.status == "live" || match.status == "halftime"

internal fun matchStatusLabel(match: ClubMatch): String = when (match.status) {
    "live" -> if (match.minute != null) "مباشر • الدقيقة " + ltr("${match.minute}") else "مباشر"
    "halftime" -> "مباشر • بين الشوطين"
    "delayed" -> "متأجلة"
    "finished" -> "انتهت"
    else -> "قادم"
}

/** الأحمر في النص هو Live؛ AlertRed محجوز للخلفيات بس عشان التباين. */
internal fun matchStatusColor(match: ClubMatch): Color = when (match.status) {
    "live", "halftime" -> Live
    "finished", "delayed" -> Muted
    else -> Gold
}

internal fun matchDateLine(match: ClubMatch): String {
    val kickoff = match.kickoff ?: return "الموعد لسه مش معروف"
    return try {
        cairoDateLine(OffsetDateTime.parse(kickoff))
    } catch (error: Exception) {
        "الموعد لسه مش معروف"
    }
}

internal fun matchOrder(match: ClubMatch): Long = try {
    match.kickoff?.let { OffsetDateTime.parse(it).toInstant().toEpochMilli() } ?: Long.MAX_VALUE
} catch (error: Exception) {
    Long.MAX_VALUE
}

internal fun shortKickoff(kickoff: String?): String {
    if (kickoff == null) return ""
    return try {
        val z = OffsetDateTime.parse(kickoff).inCairo()
        val month = when (z.monthValue) {
            1 -> "يناير"; 2 -> "فبراير"; 3 -> "مارس"; 4 -> "أبريل"
            5 -> "مايو"; 6 -> "يونيو"; 7 -> "يوليو"; 8 -> "أغسطس"
            9 -> "سبتمبر"; 10 -> "أكتوبر"; 11 -> "نوفمبر"; else -> "ديسمبر"
        }
        val day = String.format(Locale.US, "%d", z.dayOfMonth)
        "$day $month"
    } catch (error: Exception) {
        ""
    }
}

/** سطر آخر مباراة من زاوية الفريق: ضد الخصم ونتيجته، ولون النتيجة. */
internal data class TeamMatchLine(
    val date: String,
    val text: String,
    val result: String,
    val color: Color,
)

internal fun teamMatchLine(match: TeamMatch, teamName: String?): TeamMatchLine {
    val isHome = teamName != null && match.home.trim().equals(teamName.trim(), ignoreCase = true)
    val homeBlank = match.home.isBlank() && match.homeNameAr.isNullOrBlank()
    val awayBlank = match.away.isBlank() && match.awayNameAr.isNullOrBlank()
    val opponent = when {
        homeBlank -> matchTeamName(match.away, match.awayNameAr)
        awayBlank -> matchTeamName(match.home, match.homeNameAr)
        isHome -> matchTeamName(match.away, match.awayNameAr)
        else -> matchTeamName(match.home, match.homeNameAr)
    }
    val forGoals = if (isHome) match.homeScore else match.awayScore
    val againstGoals = if (isHome) match.awayScore else match.homeScore
    val score = if (forGoals != null && againstGoals != null) ltr("$forGoals - $againstGoals") else ""
    val result = when {
        forGoals == null || againstGoals == null -> "•"
        forGoals > againstGoals -> "ف"
        forGoals < againstGoals -> "خ"
        else -> "ت"
    }
    val color = when (result) {
        "ف" -> Gold
        "خ" -> Live
        else -> Muted
    }
    return TeamMatchLine(
        date = shortKickoff(match.kickoff),
        text = if (score.isEmpty()) "ضد $opponent" else "ضد $opponent  $score",
        result = result,
        color = color,
    )
}
