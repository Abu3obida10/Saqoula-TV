package com.saqoula.tv.data

import com.saqoula.tv.net.NetGate
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * تفاصيل مباراة واحدة من docs/data/game_details.json (0.39.0).
 *
 * الملف المنشور حاليًا فيه لكل مباراة: status، الفريقين، الموعد، الملعب (venue /
 * venue_ar)، الحكم (referee / referee_ar)، وlineups_available، وقائمة الأهداف
 * (دقيقة، الفريق، اللاعب، الأسيست، صورة اللاعب، جزاء/عكسي).
 *
 * التشكيلات والتقييمات مش موجودة في الملف المنشور لحد دلوقتي، فالقارئ هنا بيدعمهم
 * **لو ظهروا** في الملف بعد كده: كائن lineups بيتقري لو كان فيه home/away وformation،
 * وكائن ratings بيتقري لو كان فيه تقييم لكل لاعب. أي حقل مش موجود بيتسجل null،
 * ومفيش أي رقم بيتألف من عندنا.
 */
data class GameGoal(
    val minute: Int?,
    val side: String,
    val playerId: String?,
    val player: String?,
    val playerAr: String?,
    val playerImage: String?,
    val assist: String?,
    val assistAr: String?,
    val ownGoal: Boolean,
    val penalty: Boolean,
) {
    /** الاسم اللي بيتعرض: العربي الأول، وبعده الإنجليزي. */
    val displayName: String
        get() = playerAr?.trim()?.takeUnless { it.isBlank() }
            ?: player?.trim()?.takeUnless { it.isBlank() }
            ?: "—"
}

/** لاعب واحد في التشكيل. */
data class LineupPlayer(
    val name: String?,
    val nameAr: String?,
    val number: Int?,
    val position: String?,
    val rating: Double?,
) {
    val displayName: String
        get() = nameAr?.trim()?.takeUnless { it.isBlank() }
            ?: name?.trim()?.takeUnless { it.isBlank() }
            ?: "—"
}

/** تشكيل المباراة: الخطة + 11 لاعب لكل فريق (لما تكون متاحة). */
data class GameLineup(
    val formation: String?,
    val home: List<LineupPlayer>,
    val away: List<LineupPlayer>,
) {
    val isComplete: Boolean get() = home.size >= 11 && away.size >= 11
}

/** كل اللي عارفينه عن مباراة واحدة من game_details.json. */
data class GameDetails(
    val gameId: String,
    val status: String?,
    val venue: String?,
    val venueAr: String?,
    val referee: String?,
    val refereeAr: String?,
    val lineupsAvailable: Boolean,
    val goals: List<GameGoal>,
    val lineup: GameLineup?,
    val ratings: Map<String, Double>,
) {
    val venueLabel: String?
        get() = venueAr?.trim()?.takeUnless { it.isBlank() }
            ?: venue?.trim()?.takeUnless { it.isBlank() }

    val refereeLabel: String?
        get() = refereeAr?.trim()?.takeUnless { it.isBlank() }
            ?: referee?.trim()?.takeUnless { it.isBlank() }
}

/** قراءة game_details.json بحذر: أي شكل غلط بيرجع خريطة فاضية بدل كراش. */
object GameDetailsRepository {

    fun parse(text: String): Map<String, GameDetails> {
        val body = text.trim()
        if (body.isEmpty()) return emptyMap()
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyMap()
        val games = root.optJSONObject("games") ?: return emptyMap()
        val result = LinkedHashMap<String, GameDetails>()
        val keys = games.keys()
        while (keys.hasNext()) {
            val id = keys.next()
            val item = games.optJSONObject(id) ?: continue
            result[id] = readGame(id, item)
        }
        return result
    }

    private fun readGame(id: String, item: JSONObject): GameDetails {
        val ratings = readRatings(item.optJSONObject("ratings"))
        return GameDetails(
            gameId = id,
            status = item.optString("status").trim().ifBlank { null },
            venue = item.optString("venue").trim().ifBlank { null },
            venueAr = item.optString("venue_ar").trim().ifBlank { null },
            referee = item.optString("referee").trim().ifBlank { null },
            refereeAr = item.optString("referee_ar").trim().ifBlank { null },
            lineupsAvailable = item.optBoolean("lineups_available", false),
            goals = readGoals(item.optJSONArray("goals")),
            lineup = readLineup(item),
            ratings = ratings,
        )
    }

    private fun readGoals(array: JSONArray?): List<GameGoal> {
        if (array == null) return emptyList()
        val goals = mutableListOf<GameGoal>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            goals += GameGoal(
                minute = readInt(item, "minute"),
                side = item.optString("team").trim().ifBlank { "home" },
                playerId = item.optString("player_id").trim().ifBlank { null },
                player = item.optString("player").trim().ifBlank { null },
                playerAr = item.optString("player_ar").trim().ifBlank { null },
                playerImage = item.optString("player_image").trim().ifBlank { null },
                assist = item.optString("assist").trim().ifBlank { null },
                assistAr = item.optString("assist_ar").trim().ifBlank { null },
                ownGoal = item.optBoolean("own_goal", false),
                penalty = item.optBoolean("penalty", false),
            )
        }
        return goals
    }

    /** التشكيل لو الملف بقى فيه كائن lineups (أو home_lineup / away_lineup). */
    private fun readLineup(item: JSONObject): GameLineup? {
        val raw = item.optJSONObject("lineups") ?: item.optJSONObject("lineup")
        val home = readPlayers(
            raw?.optJSONArray("home") ?: item.optJSONArray("home_lineup"),
        )
        val away = readPlayers(
            raw?.optJSONArray("away") ?: item.optJSONArray("away_lineup"),
        )
        if (home.isEmpty() && away.isEmpty()) return null
        val formation = raw?.optString("formation")?.trim()?.ifBlank { null }
            ?: item.optString("formation").trim().ifBlank { null }
        return GameLineup(formation = formation, home = home, away = away)
    }

    private fun readPlayers(array: JSONArray?): List<LineupPlayer> {
        if (array == null) return emptyList()
        val players = mutableListOf<LineupPlayer>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index)
            if (item == null) {
                val plain = array.optString(index).trim()
                if (plain.isNotBlank()) {
                    players += LineupPlayer(plain, null, null, null, null)
                }
                continue
            }
            players += LineupPlayer(
                name = item.optString("name").trim().ifBlank { null },
                nameAr = item.optString("name_ar").trim().ifBlank { null },
                number = readInt(item, "number"),
                position = item.optString("position").trim().ifBlank { null },
                rating = readDouble(item, "rating"),
            )
        }
        return players
    }

    private fun readRatings(raw: JSONObject?): Map<String, Double> {
        if (raw == null) return emptyMap()
        val result = LinkedHashMap<String, Double>(raw.length())
        val keys = raw.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = raw.optDouble(key, Double.NaN)
            if (!value.isNaN()) result[key] = value
        }
        return result
    }

    private fun readInt(item: JSONObject, key: String): Int? {
        if (!item.has(key) || item.isNull(key)) return null
        val value = item.optInt(key, Int.MIN_VALUE)
        return if (value == Int.MIN_VALUE) null else value
    }

    private fun readDouble(item: JSONObject, key: String): Double? {
        if (!item.has(key) || item.isNull(key)) return null
        val value = item.optDouble(key, Double.NaN)
        return if (value.isNaN()) null else value
    }
}

/**
 * تحميل game_details.json: الشبكة ← الكاش على القرص ← آخر نسخة في الذاكرة ← null.
 * بينادي عليه شاشة «كل المباريات» (الملعب في الصف) وصفحة التفاصيل (التشكيل
 * وأهم اللاعبين). نسخة واحدة في الذاكرة لمدة 10 دقايق عشان التنقل بين الشاشات
 * ما يعملش تحميل جديد كل مرة على جهاز 1 جيجا.
 */
object GameDetailsSource {

    private const val LINK =
        "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/docs/data/game_details.json"
    private const val FILE = "game_details.json"
    private const val TIMEOUT_MS = 8_000
    private const val TTL_MS = 10 * 60_000L

    @Volatile
    private var held: Map<String, GameDetails>? = null

    @Volatile
    private var heldAt: Long = 0L

    suspend fun load(force: Boolean = false): Map<String, GameDetails>? {
        val now = System.currentTimeMillis()
        val current = held
        if (!force && current != null && now - heldAt < TTL_MS) return current

        val body = readText(LINK)
        if (body != null) {
            val parsed = runCatching { GameDetailsRepository.parse(body) }.getOrNull()
            if (!parsed.isNullOrEmpty()) {
                withContext(Dispatchers.IO) { DataCache.write(FILE, body) }
                keep(parsed, now)
                return parsed
            }
        }

        val saved = withContext(Dispatchers.IO) { DataCache.read(FILE) }
        if (saved != null) {
            val parsed = runCatching { GameDetailsRepository.parse(saved) }.getOrNull()
            if (!parsed.isNullOrEmpty()) {
                keep(parsed, now)
                return parsed
            }
        }
        return current
    }

    private fun keep(value: Map<String, GameDetails>, at: Long) {
        held = value
        heldAt = at
    }

    private suspend fun readText(link: String): String? = withContext(Dispatchers.IO) {
        NetGate.limit {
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
}
