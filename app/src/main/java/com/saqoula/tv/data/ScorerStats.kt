package com.saqoula.tv.data

import android.content.Context
import com.saqoula.tv.net.NetGate
import java.text.Collator
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** صف لاعب في جدول الهــدافين (0.79.0). أي حقل ناقص في الملف = null. */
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
 * 0.79.0 — بطولة واحدة من فهرس الهدافين `scorers_index.json`.
 *
 * التطبيق بيتابع 23 بطولة في السكربت، 22 منهم ليهم ملف هدافين فعلي (كأس العالم
 * تحت 17 بيرجع صفر لاعبين فمش بيدخل الفهرس). كل ملف فيه 15 هداف بالعربي والإنجليزي.
 */
data class ScorerCompetition(
    val id: Int,
    val name: String,
    val nameAr: String,
    val file: String,
    val players: Int,
    val currentSeason: Boolean,
)

/**
 * قراءة `scorers_index.json` وملفات `scorers_<id>.json` لشاشة «الهدافين».
 *
 * ليه ملف جديد مش [TeamRepository]؟ عشان الشاشة القديمة كانت بتقرا 3 ملفات أندية
 * بس (scorers_ahly / madrid / united) وبتاخد الاسم الإنجليزي `name`، فطلعت 3 تبويبات
 * وأسماء إنجليزي. هنا بنقرا فهرس البطولات وبنفضّل `player_ar` على `name`، وأي حقل
 * مش موجود بيفضل null عشان الشاشة ما تكتبش رقم مش حقيقي.
 *
 * الشبكة بتمشي على نفس بوابة [NetGate] (حد 3 طلبات في نفس الوقت) وبتتحفظ في
 * [DataCache]، ولو النت قطع بترجع آخر نسخة محفوظة، ولو مفيش خالص بترجع null من غير كرش.
 */
object ScorerStats {

    private const val BASE_URL =
        "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/docs/data/"

    private const val TIMEOUT_MS = 15000

    /** فهرس البطولات. */
    private const val INDEX_FILE = "scorers_index.json"

    /** بطولات فرق صاحب المشروع المفضلة (الأهلي · ريال مدريد · مانشستر يونايتد) — الأول في الشريط. */
    private val FavoriteCompetitions = listOf(552, 11, 7)

    // ----------------------------------------------------------------
    // الفهرس
    // ----------------------------------------------------------------

    /**
     * كل البطولات اللي ليها ملف هدافين، مرتّبة: بطولات الفرق المفضلة الأول
     * (المصري · الإسباني · الإنجليزي) وبعدها الباقي أبجديًا بالاسم العربي.
     */
    suspend fun competitions(context: Context): List<ScorerCompetition> {
        val fresh = fetch(BASE_URL + INDEX_FILE)
        val text = if (fresh != null) {
            withContext(Dispatchers.IO) { DataCache.write(INDEX_FILE, fresh) }
            fresh
        } else {
            withContext(Dispatchers.IO) { DataCache.read(INDEX_FILE) ?: readAsset(context, INDEX_FILE) }
        } ?: return emptyList()
        return withContext(Dispatchers.IO) {
            runCatching { parseIndex(text) }.getOrDefault(emptyList())
        }
    }

    /** قراءة الفهرس من نص JSON. */
    fun parseIndex(text: String): List<ScorerCompetition> {
        val root = JSONObject(text)
        val array = root.optJSONArray("competitions") ?: return emptyList()
        val list = mutableListOf<ScorerCompetition>()
        for (position in 0 until array.length()) {
            val item = array.optJSONObject(position) ?: continue
            val id = item.optInt("competition_id", -1)
            if (id <= 0) continue
            // 5582 (كأس العالم تحت 17) بيرجع صفر لاعبين — تبويب فاضي مش بيدخل الشريط.
            if (item.optInt("players", 0) <= 0) continue
            val nameAr = item.optString("name_ar").trim().ifBlank {
                item.optString("competition").trim()
            }
            if (nameAr.isBlank()) continue
            list += ScorerCompetition(
                id = id,
                name = item.optString("competition").trim(),
                nameAr = nameAr,
                file = item.optString("file").trim().ifBlank { "scorers_$id.json" },
                players = item.optInt("players", 0),
                currentSeason = item.optBoolean("is_current_season", false),
            )
        }
        return order(list)
    }

    /** المفضلة الأول بترتيبها، والباقي أبجديًا (ترتيب عربي حقيقي مش ترتيب يونيكود). */
    private fun order(list: List<ScorerCompetition>): List<ScorerCompetition> {
        if (list.isEmpty()) return emptyList()
        val collator = runCatching { Collator.getInstance(Locale("ar", "EG")) }.getOrNull()
        val comparator = Comparator<ScorerCompetition> { first, second ->
            collator?.compare(first.nameAr, second.nameAr)
                ?: first.nameAr.compareTo(second.nameAr)
        }
        val favorites = FavoriteCompetitions.mapNotNull { id ->
            list.firstOrNull { it.id == id }
        }
        val rest = list
            .filter { competition -> FavoriteCompetitions.none { it == competition.id } }
            .sortedWith(comparator)
        return favorites + rest
    }

    // ----------------------------------------------------------------
    // الجداول
    // ----------------------------------------------------------------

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

    /** جدول بطولة من الفهرس. */
    suspend fun load(context: Context, competition: ScorerCompetition): PlayerStatsTable? =
        loadFile(context, competition.file)

    /** جدول من ملف نادي (`scorers_<club>.json`) — الشاشات القديمة. */
    suspend fun load(context: Context, clubId: String): PlayerStatsTable? =
        loadFile(context, "scorers_$clubId.json")

    /**
     * الجدول من الشبكة (وبيتحفظ في الكاش)، وإلا آخر نسخة محفوظة، وإلا الملف
     * المضمّن في التطبيق، وإلا null.
     */
    private suspend fun loadFile(context: Context, fileName: String): PlayerStatsTable? {
        val fresh = fetch(BASE_URL + fileName)
        if (fresh != null) {
            val parsed = withContext(Dispatchers.IO) { runCatching { parse(fresh) }.getOrNull() }
            if (parsed != null && parsed.rows.isNotEmpty()) {
                withContext(Dispatchers.IO) { DataCache.write(fileName, fresh) }
                return parsed
            }
        }
        val saved = withContext(Dispatchers.IO) {
            DataCache.read(fileName) ?: readAsset(context, fileName)
        } ?: return null
        return withContext(Dispatchers.IO) { runCatching { parse(saved) }.getOrNull() }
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

    private fun cleanName(raw: String?): String? = raw?.trim()?.takeUnless { it.isBlank() }
}
