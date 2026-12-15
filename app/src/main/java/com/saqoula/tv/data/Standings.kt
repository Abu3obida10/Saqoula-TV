package com.saqoula.tv.data

import org.json.JSONArray
import org.json.JSONObject

/** صف واحد في جدول الترتيب من docs/data/standings.json. */
data class StandingRow(
    val position: Int?,
    val team: String,
    val teamAr: String?,
    val played: Int?,
    val wins: Int?,
    val draws: Int?,
    val losses: Int?,
    val goalsFor: Int?,
    val goalsAgainst: Int?,
    val goalDiff: Int?,
    val points: Int?,
    val logoUrl: String?,
    val form: String?,
) {
    /** الاسم المعروض: العربي الأول، ولو مفيش يبقى الإنجليزي. */
    val displayName: String
        get() = teamAr?.trim().takeUnless { it.isNullOrBlank() } ?: team
}

/** جدول بطولة واحدة في standings.json: الاسم بالعربي وبعده صف لكل فريق. */
data class CompetitionTable(
    val competitionId: Int?,
    val competition: String?,
    val competitionAr: String?,
    val season: Int?,
    val updatedAt: String?,
    val rows: List<StandingRow>,
    /**
     * 0.41.0: من `is_current_season` في الملف. false = الموسم خلص، والشاشة
     * بتكتب «آخر نسخة» جنب الاسم. null = المصدر ما قالش.
     */
    val isCurrentSeason: Boolean? = null,
    val seasonNoteAr: String? = null,
) {
    val title: String
        get() = competitionAr?.trim().takeUnless { it.isNullOrBlank() }
            ?: competition?.trim().takeUnless { it.isNullOrBlank() }
            ?: "بطولة"

    /** صف الفريق بأي من أسمائه (إنجليزي أو عربي). */
    fun rowFor(vararg names: String?): StandingRow? = rows.firstOrNull { row ->
        names.any { name -> matches(row, name) }
    }

    private fun matches(row: StandingRow, name: String?): Boolean {
        val value = name?.trim().orEmpty()
        if (value.isEmpty()) return false
        if (value.equals(row.team, ignoreCase = true)) return true
        val arabic = row.teamAr?.trim().orEmpty()
        return arabic.isNotEmpty() && value == arabic
    }
}

/**
 * قراءة standings.json اللي بيجمعه scripts/collect_standings.py.
 *
 * الملف مصفوفة بطولات، وبيقبل كمان شكل {competitions: [...]}. أي ملف ناقص أو
 * شكله غلط أو صف ناقص بيانات بيرجع فاضي أو بيتشال من غير كراش.
 */
object StandingsRepository {

    private fun readInt(item: JSONObject, key: String): Int? =
        if (item.has(key) && !item.isNull(key)) item.optInt(key) else null

    private fun readBool(item: JSONObject, key: String): Boolean? =
        if (item.has(key) && !item.isNull(key)) item.optBoolean(key) else null

    private fun readText(item: JSONObject, key: String): String? =
        item.optString(key).trim().ifBlank { null }

    fun parse(text: String): List<CompetitionTable> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        val array: JSONArray = if (trimmed.startsWith("[")) {
            runCatching { JSONArray(trimmed) }.getOrNull() ?: return emptyList()
        } else {
            val root = runCatching { JSONObject(trimmed) }.getOrNull() ?: return emptyList()
            root.optJSONArray("competitions") ?: return emptyList()
        }

        val tables = mutableListOf<CompetitionTable>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val rowsArray = item.optJSONArray("rows") ?: continue
            val rows = mutableListOf<StandingRow>()
            for (position in 0 until rowsArray.length()) {
                val row = rowsArray.optJSONObject(position) ?: continue
                val team = row.optString("team").trim()
                if (team.isBlank()) continue
                rows += StandingRow(
                    position = readInt(row, "position"),
                    team = team,
                    teamAr = readText(row, "team_ar"),
                    played = readInt(row, "played"),
                    wins = readInt(row, "wins"),
                    draws = readInt(row, "draws"),
                    losses = readInt(row, "losses"),
                    goalsFor = readInt(row, "goals_for"),
                    goalsAgainst = readInt(row, "goals_against"),
                    goalDiff = readInt(row, "goal_diff"),
                    points = readInt(row, "points"),
                    logoUrl = readText(row, "logo_url"),
                    form = readText(row, "form"),
                )
            }
            if (rows.isEmpty()) continue
            tables += CompetitionTable(
                competitionId = readInt(item, "competition_id"),
                competition = readText(item, "competition"),
                competitionAr = readText(item, "competition_ar"),
                season = readInt(item, "season"),
                updatedAt = readText(item, "updated_at"),
                rows = rows.sortedBy { it.position ?: Int.MAX_VALUE },
                isCurrentSeason = readBool(item, "is_current_season"),
                seasonNoteAr = readText(item, "season_note_ar"),
            )
        }
        return tables
    }
}
