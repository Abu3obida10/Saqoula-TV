package com.saqoula.tv.data

import com.saqoula.tv.net.NetGate
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 0.74.0 — نتائج وتفاصيل المباريات المنتهية من docs/data/results_details.json.
 *
 * الملف بييجي `{updated_at, count, entries: {"<gameId>": {venue, venue_ar,
 * referee, referee_ar, attendance, events: [...]}}}` وكل حدث فيه: الدقيقة،
 * الوقت بدل الضايع، الفريق (home/away)، النوع (goal / own_goal / yellow_card /
 * red_card / substitution)، اللاعب، واللاعبين المرتبطين (أسيست في الهدف،
 * واللي خرج في التبديل).
 *
 * زي باقي قارئات البيانات: أي ملف ناقص أو تالف بيرجع فاضي، ومفيش قيمة مخترعة.
 */
data class ResultEvent(
    val minute: Int?,
    val addedTime: Int,
    val side: String,
    val type: String,
    val player: String?,
    val playerAr: String?,
    val related: List<String>,
) {
    val minuteLabel: String
        get() {
            val value = minute ?: return ""
            return if (addedTime > 0) "$value+$addedTime'" else "$value'"
        }

    val displayName: String
        get() = cleanName(playerAr) ?: cleanName(player) ?: ""

    /** في التبديل: اللاعب اللي خرج. وفي الهدف: صاحب الأسيست. */
    val partner: String?
        get() = related.mapNotNull { cleanName(it) }.firstOrNull()

    val isGoal: Boolean get() = type == "goal" || type == "own_goal"
    val isOwnGoal: Boolean get() = type == "own_goal"
    val isYellow: Boolean get() = type == "yellow_card"
    val isRed: Boolean get() = type == "red_card"
    val isSubstitution: Boolean get() = type == "substitution"

    /** الحدث اللي الشاشة بتعرضه — أي نوع تاني بيتخطى. */
    val isKnown: Boolean
        get() = isGoal || isYellow || isRed || isSubstitution

    val kindLabel: String
        get() = when {
            isOwnGoal -> "هدف عكسي"
            isGoal -> "هدف"
            isYellow -> "إنذار"
            isRed -> "طرد"
            isSubstitution -> "تبديل"
            else -> "حدث"
        }
}

data class ResultDetails(
    val gameId: String,
    val venue: String?,
    val venueAr: String?,
    val referee: String?,
    val refereeAr: String?,
    val attendance: Int?,
    val events: List<ResultEvent>,
) {
    val venueLabel: String?
        get() = cleanName(venueAr) ?: cleanName(venue)

    val refereeLabel: String?
        get() = listOfNotNull(cleanName(refereeAr), cleanName(referee))
            .firstOrNull { !isNumericText(it) }

    val attendanceLabel: Int?
        get() = attendance?.takeIf { it > 0 }

    val matchEvents: List<ResultEvent>
        get() = events.filter { it.isKnown }
}

object ResultsDetailsRepository {

    fun parse(text: String): Map<String, ResultDetails> {
        val body = text.trim()
        if (body.isEmpty()) return emptyMap()
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyMap()
        val entries = root.optJSONObject("entries") ?: return emptyMap()
        val result = LinkedHashMap<String, ResultDetails>()
        val keys = entries.keys()
        while (keys.hasNext()) {
            val id = keys.next()
            val item = entries.optJSONObject(id) ?: continue
            result[id] = ResultDetails(
                gameId = id,
                venue = cleanName(item.optString("venue")),
                venueAr = cleanName(item.optString("venue_ar")),
                referee = cleanName(item.optString("referee")),
                refereeAr = cleanName(item.optString("referee_ar")),
                attendance = readInt(item, "attendance"),
                events = readEvents(item.optJSONArray("events")),
            )
        }
        return result
    }

    private fun readEvents(array: JSONArray?): List<ResultEvent> {
        if (array == null) return emptyList()
        val events = mutableListOf<ResultEvent>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val type = cleanName(item.optString("type"))?.lowercase() ?: continue
            val related = mutableListOf<String>()
            item.optJSONArray("related")?.let { list ->
                for (position in 0 until list.length()) {
                    cleanName(list.optString(position))?.let { related += it }
                }
            }
            events += ResultEvent(
                minute = readInt(item, "minute"),
                addedTime = readInt(item, "added_time") ?: 0,
                side = cleanName(item.optString("side")) ?: "home",
                type = type,
                player = cleanName(item.optString("player")),
                playerAr = cleanName(item.optString("player_ar")),
                related = related,
            )
        }
        return events.sortedBy { (it.minute ?: Int.MAX_VALUE) }
    }

    private fun readInt(item: JSONObject, key: String): Int? {
        if (!item.has(key) || item.isNull(key)) return null
        val value = item.optInt(key, Int.MIN_VALUE)
        return if (value == Int.MIN_VALUE) null else value
    }
}

object ResultsDetailsSource {

    private const val LINK =
        "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/docs/data/results_details.json"
    private const val FILE = "results_details.json"
    private const val TIMEOUT_MS = 8_000
    private const val TTL_MS = 10 * 60_000L

    @Volatile
    private var held: Map<String, ResultDetails>? = null

    @Volatile
    private var heldAt: Long = 0L

    suspend fun load(gameId: String, force: Boolean = false): ResultDetails? {
        val id = gameId.trim()
        if (id.isEmpty()) return null
        val now = System.currentTimeMillis()
        val current = held
        if (!force && current != null && now - heldAt < TTL_MS) return current[id]

        val body = readText(LINK)
        if (body != null) {
            val parsed = runCatching { ResultsDetailsRepository.parse(body) }.getOrNull()
            if (!parsed.isNullOrEmpty()) {
                withContext(Dispatchers.IO) { DataCache.write(FILE, body) }
                keep(parsed, now)
                return parsed[id]
            }
        }

        val saved = withContext(Dispatchers.IO) { DataCache.read(FILE) }
        if (saved != null) {
            val parsed = runCatching { ResultsDetailsRepository.parse(saved) }.getOrNull()
            if (!parsed.isNullOrEmpty()) {
                keep(parsed, now)
                return parsed[id]
            }
        }
        return current?.get(id)
    }

    private fun keep(value: Map<String, ResultDetails>, at: Long) {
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
