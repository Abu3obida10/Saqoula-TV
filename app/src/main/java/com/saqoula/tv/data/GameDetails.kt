package com.saqoula.tv.data

import com.saqoula.tv.net.NetGate
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 0.52.0 — كل قيمة فاضية أو وهمية بتيجي من المصدر بتتشال قبل العرض:
 * «null» و«undefined» و«—» و«0» والفراغ مش بيانات، فمفيش سطر بيتعرض بقيمة منهم.
 * كل الشاشات بتستعمل [cleanName] عشان الكلمة دي ما تظهرش في أي مكان تاني.
 */
internal val junkValues: Set<String> = setOf(
    "null", "nil", "undefined", "none", "n/a", "na", "nan", "-", "—", "--", "0", "٠",
)

/** نص نضيف أو null — الفراغ والقيم الوهمية بترجع null مش "". */
internal fun cleanName(raw: String?): String? {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty()) return null
    if (junkValues.contains(text.lowercase(Locale.ROOT))) return null
    return text
}

/** رقم لوحده (زي «0» أو «12») — الحكم اللي قيمته رقم مش اسم بيتشال سطره. */
internal fun isNumericText(raw: String?): Boolean {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty()) return false
    return text.all { it.isDigit() }
}

internal fun hasArabicLetters(raw: String?): Boolean =
    raw.orEmpty().any { it in '\u0600'..'\u06FF' }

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
    /** قدم/رأس/ضربة حرة لو المصدر بيبعتها — وإلا null ومفيش نوع بيتكتب. */
    val goalType: String? = null,
) {
    /** الاسم اللي بيتعرض: العربي ثم الإنجليزي ثم اسم اللاعب العام — والفراغ = "". */
    val displayName: String
        get() = cleanName(playerAr) ?: cleanName(player) ?: ""

    val assistName: String?
        get() = cleanName(assistAr) ?: cleanName(assist)
}

/** لاعب واحد في التشكيل. */
data class LineupPlayer(
    val name: String?,
    val nameAr: String?,
    val number: Int?,
    val position: String?,
    val rating: Double?,
    val image: String? = null,
    /** دور اللاعب في الخطة من المصدر: «Left Back» · «Centre Back» · «Right Forward» … */
    val role: String? = null,
    /** خط اللاعب في الخطة (1 حارس، 2 دفاع، 3/4 وسط/هجوم …) لو المصدر بعته. */
    val line: Int? = null,
    /** الإحداثي الأفقي على الملعب 0..100 (يسار ← يمين) لو المصدر بعته. */
    val fieldX: Float? = null,
    /** العمق على الملعب 0..100 (0 مرمى الفريق ← 100 مرمى الخصم) لو المصدر بعته. */
    val fieldY: Float? = null,
) {
    val displayName: String
        get() = cleanName(nameAr) ?: cleanName(name) ?: ""
}

/** تشكيل المباراة: الخطة + 11 لاعب لكل فريق + البدلاء لو موجودين. */
data class GameLineup(
    val formation: String?,
    val home: List<LineupPlayer>,
    val away: List<LineupPlayer>,
    val homeBench: List<LineupPlayer> = emptyList(),
    val awayBench: List<LineupPlayer> = emptyList(),
    val homeFormation: String? = null,
    val awayFormation: String? = null,
) {
    val isComplete: Boolean get() = home.size >= 11 && away.size >= 11
}

/** كارت (إنذار/طرد) واحد. */
data class GameCard(
    val minute: Int?,
    val side: String,
    val player: String?,
    val playerAr: String?,
    val image: String?,
    val red: Boolean,
) {
    val displayName: String
        get() = cleanName(playerAr) ?: cleanName(player) ?: ""
}

/** سطر إحصائية: اسم عربي + رقم الفريقين. */
data class GameStatLine(
    val label: String,
    val home: Int?,
    val away: Int?,
)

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
    /** 0.52.0: حقول اختيارية — القسم بيختفي لو مش موجودة في الملف. */
    val cards: List<GameCard> = emptyList(),
    val stats: List<GameStatLine> = emptyList(),
    val attendance: Int? = null,
    /** 0.56.0: المعلق من game_details. */
    val commentator: String? = null,
    val commentatorAr: String? = null,
) {
    val venueLabel: String?
        get() = cleanName(venueAr) ?: cleanName(venue)

    /** «0» أو رقم لوحده مش حكم — بيرجع null وسطر الحكم بيتشال. */
    val refereeLabel: String?
        get() = listOfNotNull(cleanName(refereeAr), cleanName(referee))
            .firstOrNull { !isNumericText(it) }

    val attendanceLabel: Int?
        get() = attendance?.takeIf { it > 0 }

    val commentatorLabel: String?
        get() = cleanName(commentatorAr) ?: cleanName(commentator)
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
            status = cleanName(item.optString("status")),
            venue = cleanName(item.optString("venue")),
            venueAr = cleanName(item.optString("venue_ar")),
            referee = cleanName(item.optString("referee")),
            refereeAr = cleanName(item.optString("referee_ar")),
            lineupsAvailable = item.optBoolean("lineups_available", false),
            goals = readGoals(item.optJSONArray("goals")),
            lineup = readLineup(item),
            ratings = ratings,
            cards = readCards(item.optJSONArray("cards")),
            stats = readStats(item.optJSONObject("stats")),
            attendance = readInt(item, "attendance"),
            commentator = cleanName(item.optString("commentator")),
            commentatorAr = cleanName(item.optString("commentator_ar")),
        )
    }

    private fun readGoals(array: JSONArray?): List<GameGoal> {
        if (array == null) return emptyList()
        val goals = mutableListOf<GameGoal>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            goals += GameGoal(
                minute = readInt(item, "minute"),
                side = cleanName(item.optString("team")) ?: "home",
                playerId = cleanName(item.optString("player_id")),
                player = cleanName(item.optString("player")),
                playerAr = cleanName(item.optString("player_ar")),
                playerImage = cleanName(item.optString("player_image")),
                assist = cleanName(item.optString("assist")),
                assistAr = cleanName(item.optString("assist_ar")),
                ownGoal = item.optBoolean("own_goal", false),
                penalty = item.optBoolean("penalty", false),
                goalType = cleanName(item.optString("type"))
                    ?: cleanName(item.optString("body_part"))
                    ?: cleanName(item.optString("goal_type")),
            )
        }
        return goals.sortedBy { it.minute ?: Int.MAX_VALUE }
    }

    private fun readCards(array: JSONArray?): List<GameCard> {
        if (array == null) return emptyList()
        val cards = mutableListOf<GameCard>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val kind = cleanName(item.optString("type"))?.lowercase(Locale.ROOT)
                ?: cleanName(item.optString("card"))?.lowercase(Locale.ROOT)
            val name = cleanName(item.optString("player"))
            val arabic = cleanName(item.optString("player_ar"))
            if (name == null && arabic == null) continue
            cards += GameCard(
                minute = readInt(item, "minute"),
                side = cleanName(item.optString("team")) ?: "home",
                player = name,
                playerAr = arabic,
                image = cleanName(item.optString("player_image"))
                    ?: cleanName(item.optString("image")),
                red = kind?.startsWith("red") == true || item.optBoolean("red", false),
            )
        }
        return cards.sortedBy { it.minute ?: Int.MAX_VALUE }
    }

    /** التشكيل لو الملف بقى فيه كائن lineups (أو home_lineup / away_lineup) + البدلاء. */
    private fun readLineup(item: JSONObject): GameLineup? {
        val raw = item.optJSONObject("lineups") ?: item.optJSONObject("lineup")
        val home = readPlayers(
            raw?.optJSONArray("home") ?: item.optJSONArray("home_lineup"),
        )
        val away = readPlayers(
            raw?.optJSONArray("away") ?: item.optJSONArray("away_lineup"),
        )
        val homeBench = readPlayers(
            raw?.optJSONArray("home_bench") ?: item.optJSONArray("home_bench"),
        )
        val awayBench = readPlayers(
            raw?.optJSONArray("away_bench") ?: item.optJSONArray("away_bench"),
        )
        if (home.isEmpty() && away.isEmpty()) return null
        val formation = cleanName(raw?.optString("formation"))
            ?: cleanName(item.optString("formation"))
        return GameLineup(
            formation = formation,
            home = home,
            away = away,
            homeBench = homeBench,
            awayBench = awayBench,
            homeFormation = cleanName(raw?.optString("home_formation"))
                ?: cleanName(item.optString("home_formation"))
                ?: formation,
            awayFormation = cleanName(raw?.optString("away_formation"))
                ?: cleanName(item.optString("away_formation"))
                ?: formation,
        )
    }

    private fun readPlayers(array: JSONArray?): List<LineupPlayer> {
        if (array == null) return emptyList()
        val players = mutableListOf<LineupPlayer>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index)
            if (item == null) {
                val plain = cleanName(array.optString(index)) ?: continue
                players += LineupPlayer(plain, null, null, null, null)
                continue
            }
            val yard = item.optJSONObject("yard_formation")
            val fieldPosition = item.opt("field_position")
            var fieldX: Float? = null
            var fieldY: Float? = null
            val line = readInt(item, "line") ?: yard?.let { readInt(it, "line") }
            when (fieldPosition) {
                is JSONObject -> {
                    fieldX = optFloat(fieldPosition, "x")
                    fieldY = optFloat(fieldPosition, "y")
                }
                is Number -> fieldX = fieldPosition.toFloat()
                is String -> fieldPosition.trim().toFloatOrNull()?.let { fieldX = it }
            }
            if (fieldX == null) fieldX = yard?.let { optFloat(it, "field_position") }
            if (fieldX == null) fieldX = yard?.let { optFloat(it, "fieldSide") }
            if (fieldY == null) fieldY = yard?.let { optFloat(it, "fieldLine") }
            players += LineupPlayer(
                name = cleanName(item.optString("name")),
                nameAr = cleanName(item.optString("name_ar")),
                number = readInt(item, "number"),
                position = cleanName(item.optString("position")),
                rating = readDouble(item, "rating"),
                image = cleanName(item.optString("image"))
                    ?: cleanName(item.optString("photo"))
                    ?: cleanName(item.optString("photo_url")),
                role = cleanName(item.optString("role"))
                    ?: cleanName(item.optString("formation_role")),
                line = line,
                fieldX = fieldX,
                fieldY = fieldY,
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

    /** أسماء الإحصائيات المعروفة بس — أي مفتاح تاني بيتجاهل. */
    private val knownStats: List<Pair<String, String>> = listOf(
        "possession" to "الاستحواذ",
        "shots" to "التسديدات",
        "shots_on_target" to "على المرمى",
        "corners" to "الركنيات",
        "fouls" to "الأخطاء",
        "offsides" to "التسلل",
        "yellow_cards" to "بطاقات صفراء",
        "red_cards" to "بطاقات حمراء",
        "passes_accuracy" to "دقة التمرير",
        "passes" to "التمريرات",
    )

    private fun readStats(raw: JSONObject?): List<GameStatLine> {
        if (raw == null) return emptyList()
        val rows = mutableListOf<GameStatLine>()
        knownStats.forEach { (key, label) ->
            val value = runCatching { raw.get(key) }.getOrNull()
            val pair = statPair(value)
                ?: (readInt(raw, key + "_home") to readInt(raw, key + "_away"))
            if (pair.first == null && pair.second == null) return@forEach
            rows += GameStatLine(label = label, home = pair.first, away = pair.second)
        }
        return rows
    }

    private fun statPair(value: Any?): Pair<Int?, Int?>? = when (value) {
        null -> null
        is JSONObject -> readInt(value, "home") to readInt(value, "away")
        is JSONArray -> arrayPair(value)
        is Number -> value.toInt() to null
        is String -> {
            val numbers = value.split('-', ':', '/').mapNotNull { it.trim().toIntOrNull() }
            when {
                numbers.size >= 2 -> numbers[0] to numbers[1]
                numbers.size == 1 -> numbers[0] to null
                else -> null
            }
        }

        else -> null
    }

    private fun arrayPair(array: JSONArray): Pair<Int?, Int?> {
        fun at(index: Int): Int? {
            if (index >= array.length()) return null
            return when (val item = runCatching { array.get(index) }.getOrNull()) {
                is Number -> item.toInt()
                is String -> item.trim().toIntOrNull()
                else -> null
            }
        }
        return at(0) to at(1)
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

    private fun optFloat(item: JSONObject, key: String): Float? {
        if (!item.has(key) || item.isNull(key)) return null
        val value = item.optDouble(key, Double.NaN)
        return if (value.isNaN()) null else value.toFloat()
    }
}

/**
 * تحميل game_details.json: الشبكة ← الكاش على القرص ← آخر نسخة في الذاكرة ← null.
 * بينادي عليه شاشة «كل المباريات» وصفحة التفاصيل. نسخة واحدة في الذاكرة لمدة
 * 10 دقايق عشان التنقل بين الشاشات ما يعملش تحميل جديد كل مرة على جهاز 1 جيجا.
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
