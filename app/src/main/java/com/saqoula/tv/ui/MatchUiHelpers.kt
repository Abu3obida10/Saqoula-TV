package com.saqoula.tv.ui

import androidx.compose.ui.graphics.Color
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.TeamMatch
import com.saqoula.tv.ui.theme.AlertRed
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Muted
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * تنسيقات مشتركة بين شاشة «كل المباريات» وصفحة تفاصيل المباراة،
 * عشان التاريخ والحالة والنتيجة يتعرضوا بنفس الشكل في المكانين.
 */
internal val matchLocale: Locale = Locale("ar", "EG")
internal val matchFullFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE d MMMM • h:mm a", matchLocale)
internal val matchShortFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM", matchLocale)

internal fun matchTeamName(raw: String): String = raw.ifBlank { "لم يُعلن" }

internal fun matchScoreText(match: ClubMatch): String {
    val home = match.homeScore
    val away = match.awayScore
    return if (home != null && away != null) "$home - $away" else "—"
}

internal fun matchStatusLabel(match: ClubMatch): String = when (match.status) {
    "live" -> if (match.minute != null) "مباشر • الدقيقة ${match.minute}" else "مباشر"
    "halftime" -> "مباشر • بين الشوطين"
    "delayed" -> "متأجلة"
    "finished" -> "انتهت"
    else -> "قادم"
}

internal fun matchStatusColor(match: ClubMatch): Color = when (match.status) {
    "live", "halftime" -> AlertRed
    "finished", "delayed" -> Muted
    else -> Gold
}

internal fun matchDateLine(match: ClubMatch): String {
    val kickoff = match.kickoff ?: return "الموعد لسه مش معروف"
    return try {
        matchFullFormat.format(OffsetDateTime.parse(kickoff))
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
    if (kickoff == null) return "—"
    return try {
        matchShortFormat.format(OffsetDateTime.parse(kickoff))
    } catch (error: Exception) {
        "—"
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
    val opponent = when {
        match.home.isBlank() -> match.away
        match.away.isBlank() -> match.home
        isHome -> match.away
        else -> match.home
    }
    val forGoals = if (isHome) match.homeScore else match.awayScore
    val againstGoals = if (isHome) match.awayScore else match.homeScore
    val score = if (forGoals != null && againstGoals != null) "$forGoals - $againstGoals" else "—"
    val result = when {
        forGoals == null || againstGoals == null -> "•"
        forGoals > againstGoals -> "ف"
        forGoals < againstGoals -> "خ"
        else -> "ت"
    }
    val color = when (result) {
        "ف" -> Gold
        "خ" -> AlertRed
        else -> Muted
    }
    return TeamMatchLine(
        date = shortKickoff(match.kickoff),
        text = "ضد ${opponent.ifBlank { "منافس مش معروف" }}  $score",
        result = result,
        color = color,
    )
}
