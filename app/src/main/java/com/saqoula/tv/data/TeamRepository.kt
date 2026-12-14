package com.saqoula.tv.data

import org.json.JSONArray
import org.json.JSONObject

/** ترتيب النادي في بطولته وآخر نتايجله، من ملفات team_*.json */
data class TeamForm(
    val position: Int?,
    val points: Int?,
    val played: Int?,
    val competition: String?,
    val results: List<String>,
)

/** نادي بكل تفاصيله من team_<club>.json — لصفحة تفاصيل المباراة. */
data class TeamProfile(
    val clubName: String,
    val competition: String?,
    val standing: TeamStanding?,
    val lastMatches: List<TeamMatch>,
    val nextMatches: List<TeamMatch>,
)

data class TeamStanding(
    val teamName: String,
    val position: Int?,
    val points: Int?,
    val played: Int?,
    val wins: Int?,
    val draws: Int?,
    val losses: Int?,
)

data class TeamMatch(
    val home: String,
    val away: String,
    val homeScore: Int?,
    val awayScore: Int?,
    val kickoff: String?,
    val status: String,
    val competition: String?,
)

/** صف في جدول هدافي البطولة من scorers_<club>.json. */
data class ScorerRow(
    val rank: Int?,
    val name: String,
    val team: String?,
    val goals: Int?,
    val penalties: Int?,
)

data class ScorersTable(
    val clubName: String,
    val competition: String?,
    val rows: List<ScorerRow>,
)

object TeamRepository {

    fun parse(text: String): TeamForm {
        val root = JSONObject(text)
        val standing = root.optJSONObject("standing")
        val competition = root.optJSONObject("competition")
        val teamName = standing?.optString("team").orEmpty()

        val results = mutableListOf<String>()
        val lastMatches: JSONArray = root.optJSONArray("last_matches") ?: JSONArray()
        for (index in 0 until lastMatches.length()) {
            val match = lastMatches.optJSONObject(index) ?: continue
            val home = match.optString("home")
            val homeScore = if (match.has("home_score") && !match.isNull("home_score")) match.optInt("home_score") else null
            val awayScore = if (match.has("away_score") && !match.isNull("away_score")) match.optInt("away_score") else null
            if (homeScore == null || awayScore == null) continue
            val isHome = home == teamName
            val forGoals = if (isHome) homeScore else awayScore
            val againstGoals = if (isHome) awayScore else homeScore
            results += when {
                forGoals > againstGoals -> "ف"
                forGoals < againstGoals -> "خ"
                else -> "ت"
            }
        }

        return TeamForm(
            position = standing?.let { if (it.has("position")) it.optInt("position") else null },
            points = standing?.let { if (it.has("points")) it.optInt("points") else null },
            played = standing?.let { if (it.has("played")) it.optInt("played") else null },
            competition = competition?.optString("name_ar")?.ifBlank { null }
                ?: standing?.optString("competition_name")?.ifBlank { null },
            results = results.takeLast(5),
        )
    }

    /** الترتيب وآخر 5 مباريات وأقرب 3 مباريات، لعرضها في صفحة التفاصيل. */
    fun parseProfile(text: String): TeamProfile {
        val root = JSONObject(text)
        val standingJson = root.optJSONObject("standing")
        val competitionJson = root.optJSONObject("competition")
        return TeamProfile(
            clubName = root.optString("club_name"),
            competition = competitionJson?.optString("name_ar")?.ifBlank { null }
                ?: competitionJson?.optString("name")?.ifBlank { null },
            standing = standingJson?.let { json ->
                TeamStanding(
                    teamName = json.optString("team"),
                    position = json.optIntOrNull("position"),
                    points = json.optIntOrNull("points"),
                    played = json.optIntOrNull("played"),
                    wins = json.optIntOrNull("wins"),
                    draws = json.optIntOrNull("draws"),
                    losses = json.optIntOrNull("losses"),
                )
            },
            lastMatches = root.optJSONArray("last_matches").toTeamMatches(),
            nextMatches = root.optJSONArray("next_matches").toTeamMatches(),
        )
    }

    /** جدول هدافي البطولة من scorers_<club>.json. */
    fun parseScorers(text: String): ScorersTable {
        val root = JSONObject(text)
        val competitionJson = root.optJSONObject("competition")
        return ScorersTable(
            clubName = root.optString("club_name"),
            competition = competitionJson?.optString("name_ar")?.ifBlank { null }
                ?: competitionJson?.optString("name")?.ifBlank { null },
            rows = root.optJSONArray("scorers").toScorerRows(),
        )
    }
}

private fun JSONObject.optIntOrNull(key: String): Int? =
    if (has(key) && !isNull(key)) optInt(key) else null

private fun JSONArray?.toTeamMatches(): List<TeamMatch> {
    if (this == null) return emptyList()
    val matches = mutableListOf<TeamMatch>()
    for (index in 0 until length()) {
        val item = optJSONObject(index) ?: continue
        matches += TeamMatch(
            home = item.optString("home"),
            away = item.optString("away"),
            homeScore = item.optIntOrNull("home_score"),
            awayScore = item.optIntOrNull("away_score"),
            kickoff = item.optString("kickoff").ifBlank { null },
            status = item.optString("status", "scheduled"),
            competition = item.optString("competition").ifBlank { null },
        )
    }
    return matches
}

private fun JSONArray?.toScorerRows(): List<ScorerRow> {
    if (this == null) return emptyList()
    val rows = mutableListOf<ScorerRow>()
    for (index in 0 until length()) {
        val item = optJSONObject(index) ?: continue
        val name = item.optString("name").ifBlank { null } ?: continue
        rows += ScorerRow(
            rank = item.optIntOrNull("rank"),
            name = name,
            team = item.optString("team").ifBlank { null },
            goals = item.optIntOrNull("goals"),
            penalties = item.optIntOrNull("penalties"),
        )
    }
    return rows
}
