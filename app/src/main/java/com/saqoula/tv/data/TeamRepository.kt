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
}
