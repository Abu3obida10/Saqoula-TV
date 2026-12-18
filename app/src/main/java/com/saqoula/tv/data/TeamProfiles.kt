package com.saqoula.tv.data

import com.saqoula.tv.net.NetGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 0.88.6 — آخر 5 مباريات لكل فريق من ملفات البيانات العامة:
 * team_form.json (لكل فريق) و results_recent.json (المباريات اللي خلصت آخر أيام).
 * لما team_<id>.json يكون فاضي أو الفريق مش متابع، دي بتملا خانة «آخر 5 مباريات»
 * ببيانات حقيقية من المصدر — مفيش صفوف وهمية.
 */
object TeamProfiles {

    private const val BASE_URL =
        "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/docs/data/"
    private const val TIMEOUT_MS = 8_000

    suspend fun teamForm(): Map<String, List<TeamMatch>> {
        val text = load("team_form.json") ?: return emptyMap()
        return runCatching { parseTeamForm(text) }.getOrDefault(emptyMap())
    }

    suspend fun recentResults(): List<TeamMatch> {
        val text = load("results_recent.json") ?: return emptyList()
        return runCatching { parseRecentResults(text) }.getOrDefault(emptyList())
    }

    fun parseTeamForm(text: String): Map<String, List<TeamMatch>> {
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return emptyMap()
        val out = HashMap<String, List<TeamMatch>>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val team = root.optJSONObject(key) ?: continue
            val name = team.optString("name").trim()
            val nameAr = team.optString("name_ar").trim()
            val label = nameAr.ifBlank { name }
            val matches = team.optJSONArray("matches") ?: continue
            val rows = ArrayList<TeamMatch>()
            for (i in 0 until matches.length()) {
                val item = matches.optJSONObject(i) ?: continue
                val side = item.optString("side").trim().lowercase()
                val opponent = item.optString("opponent").trim()
                val gf = if (item.has("goals_for") && !item.isNull("goals_for")) {
                    item.optInt("goals_for")
                } else {
                    null
                }
                val ga = if (item.has("goals_against") && !item.isNull("goals_against")) {
                    item.optInt("goals_against")
                } else {
                    null
                }
                if (gf == null || ga == null) continue
                if (opponent.isBlank()) continue
                val ownKeys = listOf(name, label, nameAr).map { teamKey(it) }.filter { it.isNotEmpty() }
                val opponentKey = teamKey(opponent)
                if (opponentKey.isNotEmpty() && opponentKey in ownKeys) continue
                val isHome = side == "home"
                val kickoff = item.optString("kickoff").trim()
                    .ifBlank { item.optString("date").trim().ifBlank { null } }
                rows += TeamMatch(
                    home = if (isHome) name else opponent,
                    away = if (isHome) opponent else name,
                    homeScore = if (isHome) gf else ga,
                    awayScore = if (isHome) ga else gf,
                    kickoff = kickoff,
                    status = "finished",
                    competition = item.optString("competition").trim().ifBlank { null },
                    homeNameAr = if (isHome) label.ifBlank { null } else null,
                    awayNameAr = if (isHome) null else label.ifBlank { null },
                )
            }
            if (label.isNotBlank() && rows.isNotEmpty()) {
                out[label] = rows
                if (name.isNotBlank() && name != label) out[name] = rows
            }
        }
        return out
    }

    fun parseRecentResults(text: String): List<TeamMatch> {
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return emptyList()
        val matches = root.optJSONArray("matches") ?: return emptyList()
        val rows = ArrayList<TeamMatch>()
        for (i in 0 until matches.length()) {
            val item = matches.optJSONObject(i) ?: continue
            if (!item.optString("status").trim().equals("finished", ignoreCase = true)) continue
            if (item.isNull("home_score") || item.isNull("away_score")) continue
            rows += TeamMatch(
                home = item.optString("home").trim(),
                away = item.optString("away").trim(),
                homeScore = item.optInt("home_score"),
                awayScore = item.optInt("away_score"),
                kickoff = item.optString("kickoff").trim().ifBlank { null },
                status = "finished",
                competition = item.optString("competition_ar").trim()
                    .ifBlank { item.optString("competition").trim().ifBlank { null } },
                homeNameAr = item.optString("home_ar").trim().ifBlank { null },
                awayNameAr = item.optString("away_ar").trim().ifBlank { null },
            )
        }
        return rows
    }

    private fun teamKey(raw: String?): String {
        val text = raw?.trim().orEmpty().lowercase()
        if (text.isEmpty()) return ""
        return text
            .replace(Regex("[\\u064B-\\u0652\\u0670\\u0640]"), "")
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ى', 'ي')
            .replace('ة', 'ه')
            .replace(Regex("[\\s\\p{P}\\p{S}]+"), "")
    }

    private suspend fun load(file: String): String? {
        val fresh = withContext(Dispatchers.IO) {
            runCatching { NetGate.limit { readText(BASE_URL + file) } }.getOrNull()
        }
        if (fresh != null) {
            withContext(Dispatchers.IO) { DataCache.write(file, fresh) }
            return fresh
        }
        return withContext(Dispatchers.IO) { DataCache.read(file) }
    }

    private suspend fun readText(link: String): String? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(link).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", "SaqoulaTV")
            }
            if (connection.responseCode !in 200..299) {
                null
            } else {
                connection.inputStream.bufferedReader().use { it.readText() }
            }
        } catch (error: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }
}
