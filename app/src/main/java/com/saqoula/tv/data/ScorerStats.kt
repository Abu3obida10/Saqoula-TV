package com.saqoula.tv.data

import android.content.Context
import com.saqoula.tv.net.NetGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** صف لاعب في جدول «الأهداف والاسيست» (0.32.0). أي حقل ناقص في الملف = null. */
data class PlayerStatRow(
    val rank: Int?,
    val name: String,
    val team: String?,
    val goals: Int?,
    val assists: Int?,
    val penaltyGoals: Int?,
    val penaltyMissed: Int?,
    val rating: Double?,
    val yellowCards: Int?,
    val redCards: Int?,
    val image: String?,
    /** رقم القميص لو موجود في الملف. */
    val number: Int? = null,
)

/** جدول بطولة واحدة: اسم النادي والبطولة واللاعبين. */
data class PlayerStatsTable(
    val clubName: String,
    val competition: String?,
    val rows: List<PlayerStatRow>,
    /**
     * 0.56.0 — مفتاح ثابت للجدول (رقم البطولة أو اسم النادي).
     * الدمج بعد التحديث كان بـ clubName اللي فاضي في كل ملفات البطولات.
     */
    val key: String = clubName,
)

/**
 * قراءة `scorers_<club>.json` لشاشة «الأهداف والاسيست».
 *
 * ليه ملف جديد مش [TeamRepository]؟ عشان شاشة «الهدافين» القديمة تقرا نفس الملفات
 * بنفس الشكل وما تتغيرش. هنا بنقرا الحقول الزيادة كمان (assists / penalty_goals /
 * penalty_missed / rating / yellow_cards / red_cards)، وأي حقل مش موجود بيفضل null
 * عشان الشاشة تكتب «—» بدل رقم مش حقيقي.
 *
 * الشبكة بتمشي على نفس بوابة [NetGate] (حد 3 طلبات في نفس الوقت) وبتتحفظ في
 * [DataCache]، ولو النت قطع بترجع آخر نسخة محفوظة، ولو مفيش خالص بترجع null من غير كرش.
 */
object ScorerStats {

    private const val BASE_URL =
        "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/docs/data/"

    private const val TIMEOUT_MS = 15000

    fun parse(text: String): PlayerStatsTable {
        val root = JSONObject(text)
        val competition = root.optJSONObject("competition")
        val competitionName = competition?.optString("name_ar")?.trim()?.ifBlank { null }
            ?: competition?.optString("name")?.trim()?.ifBlank { null }
        return PlayerStatsTable(
            clubName = root.optString("club_name").trim(),
            competition = competitionName,
            rows = rows(root.optJSONArray("scorers")),
            key = competition?.optInt("id", -1)?.takeIf { it > 0 }?.toString()
                ?: root.optString("club_name").trim().ifBlank {
                    cleanName(competitionName) ?: "table"
                },
        )
    }

    /**
     * الجدول من الشبكة (وبيتحفظ في الكاش)، وإلا آخر نسخة محفوظة، وإلا الملف
     * المضمّن في التطبيق، وإلا null.
     */
    suspend fun load(context: Context, clubId: String): PlayerStatsTable? {
        val fileName = "scorers_$clubId.json"
        val fresh = fetch(BASE_URL + fileName)
        if (fresh != null) {
            val parsed = runCatching { parse(fresh) }.getOrNull()
            if (parsed != null) {
                withContext(Dispatchers.IO) { DataCache.write(fileName, fresh) }
                return parsed
            }
        }
        val saved = withContext(Dispatchers.IO) {
            DataCache.read(fileName) ?: readAsset(context, fileName)
        } ?: return null
        return runCatching { parse(saved) }.getOrNull()
    }

    private fun readAsset(context: Context, fileName: String): String? = runCatching {
        context.assets.open(fileName).bufferedReader().use { it.readText() }
    }.getOrNull()

    private suspend fun fetch(url: String): String? = withContext(Dispatchers.IO) {
        NetGate.limit {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(url).openConnection() as HttpURLConnection).apply {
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

    private fun rows(array: JSONArray?): List<PlayerStatRow> {
        if (array == null) return emptyList()
        val rows = mutableListOf<PlayerStatRow>()
        for (position in 0 until array.length()) {
            val item = array.optJSONObject(position) ?: continue
            // 0.56.0: العربي الأول (player_ar / team_ar).
            val name = item.optString("player_ar").trim()
                .ifBlank { item.optString("name").trim() }
            if (name.isBlank()) continue
            rows += PlayerStatRow(
                rank = item.intOrNull("rank"),
                name = name,
                team = item.optString("team_ar").trim().ifBlank {
                    item.optString("team").trim().ifBlank { null }
                },
                goals = item.intOrNull("goals"),
                assists = item.intOrNull("assists") ?: item.intOrNull("assists_total"),
                penaltyGoals = item.intOrNull("penalty_goals")
                    ?: item.intOrNull("penalties_goals")
                    ?: item.intOrNull("penalties"),
                penaltyMissed = item.intOrNull("penalty_missed")
                    ?: item.intOrNull("penalties_missed"),
                rating = item.doubleOrNull("rating") ?: item.doubleOrNull("top_rating"),
                yellowCards = item.intOrNull("yellow_cards") ?: item.intOrNull("yellow"),
                redCards = item.intOrNull("red_cards") ?: item.intOrNull("red"),
                image = item.optString("player_image").trim().ifBlank { null },
                number = item.intOrNull("number"),
            )
        }
        return rows
    }

    private fun JSONObject.intOrNull(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        val value = optInt(key, -1)
        return if (value >= 0) value else null
    }

    private fun JSONObject.doubleOrNull(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        val value = optDouble(key, Double.NaN)
        return if (value.isNaN() || value <= 0.0) null else value
    }
}
