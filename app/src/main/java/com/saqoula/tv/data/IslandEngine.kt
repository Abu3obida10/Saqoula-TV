package com.saqoula.tv.data

import android.content.Context
import com.saqoula.tv.net.NetGate
import com.saqoula.tv.ui.PlayerNames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

/**
 * «الجزيرة الديناميكية» — المحرك.
 *
 * 0.90.24: المنطق كله بقى في [IslandCore] النقي (بدون Android) عشان الاختبارات
 * تشتغل على الـJVM. الملف ده بقى غلاف رفيع:
 *  1) [IslandFixtures] بيقرا `docs/data/fixtures.json` (وكاش القرص).
 *  2) [IslandEngine] بيوصّل Context والـSharedPreferences والمفضلة والترجمة.
 */
object IslandFixtures {

    private const val BASE_URL =
        "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/docs/data/"
    private const val FILE = "fixtures.json"
    private const val TIMEOUT_MS = 8_000

    fun key(home: String, away: String): String = IslandCore.key(home, away)

    fun parse(text: String): List<IslandFixture> {
        val body = text.trim()
        if (body.isEmpty()) return emptyList()
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val array = root.optJSONArray("matches") ?: return emptyList()
        val out = ArrayList<IslandFixture>(array.length())
        for (index in 0 until array.length()) {
            val item = runCatching { array.optJSONObject(index) }.getOrNull() ?: continue
            val home = item.optString("home").trim()
            val away = item.optString("away").trim()
            if (home.isEmpty() && away.isEmpty()) continue
            val homeAr = textOrNull(item, "home_ar") ?: ClubDirectory.arabicFor(home)
            val awayAr = textOrNull(item, "away_ar") ?: ClubDirectory.arabicFor(away)
            out += IslandFixture(
                gameId = item.optLong("game_id", 0L).takeIf { it > 0L }?.toString(),
                home = home,
                away = away,
                homeAr = homeAr,
                awayAr = awayAr,
                competition = textOrNull(item, "competition_ar", "competition", "league_ar", "league"),
                kickoffRaw = textOrNull(item, "kickoff"),
                status = item.optString("status").trim(),
                homeScore = intOrNull(item, "home_score"),
                awayScore = intOrNull(item, "away_score"),
                channel = textOrNull(item, "channel_ar", "channel"),
                commentator = textOrNull(item, "commentator_ar", "commentator"),
                referee = textOrNull(item, "referee_ar", "referee"),
                lineupsAvailable = item.optBoolean("lineups_available", false),
                goals = goalsFrom(item),
                homeLogo = textOrNull(item, "home_logo") ?: ClubDirectory.logoFor(homeAr, home),
                awayLogo = textOrNull(item, "away_logo") ?: ClubDirectory.logoFor(awayAr, away),
            )
        }
        return out
    }

    @Volatile
    private var cachedList: List<IslandFixture> = emptyList()

    @Volatile
    private var cachedAt: Long = 0L

    private val httpLock = Any()
    private var etag: String? = null

    private class Reply(val notModified: Boolean, val body: String?, val etag: String?)

    suspend fun load(context: Context): List<IslandFixture> {
        runCatching { DataCache.attach(context) }
        val now = System.currentTimeMillis()
        val memory = cachedList
        if (memory.isNotEmpty() && now - cachedAt < 120_000L) return memory
        val reply = withContext(Dispatchers.IO) {
            runCatching { NetGate.limit { readText(BASE_URL + FILE, etag) } }.getOrNull()
        }
        if (reply != null && !reply.notModified) {
            val body = reply.body
            if (body != null) {
                // 0.92.3: parse fixtures.json (1.25MB) on IO - it used to parse on the main thread every 5 min.
                val parsed = withContext(Dispatchers.IO) { runCatching { parse(body) }.getOrNull() }
                if (parsed != null && parsed.isNotEmpty()) {
                    withContext(Dispatchers.IO) { DataCache.write(FILE, body) }
                    etag = reply.etag
                    cachedList = parsed
                    cachedAt = now
                    return parsed
                }
            }
        }
        if (reply != null && reply.notModified && memory.isNotEmpty()) {
            cachedAt = now
            return memory
        }
        if (memory.isNotEmpty()) return memory
        val saved = withContext(Dispatchers.IO) { DataCache.read(FILE) } ?: return emptyList()
        val parsed = withContext(Dispatchers.IO) { runCatching { parse(saved) }.getOrDefault(emptyList()) }
        if (parsed.isNotEmpty()) {
            cachedList = parsed
            cachedAt = now
        }
        return parsed
    }

    private fun goalsFrom(item: JSONObject): List<IslandGoal> {
        val array = runCatching { item.optJSONArray("goals") }.getOrNull() ?: return emptyList()
        val out = ArrayList<IslandGoal>(array.length())
        for (index in 0 until array.length()) {
            val goal = runCatching { array.optJSONObject(index) }.getOrNull() ?: continue
            val minute = intOrNull(goal, "minute") ?: continue
            val team = goal.optString("team").trim().lowercase(Locale.ROOT)
            out += IslandGoal(
                minute = minute,
                home = team == "home",
                player = textOrNull(goal, "player", "name"),
                playerAr = textOrNull(goal, "player_ar", "name_ar"),
                image = textOrNull(goal, "player_image", "image", "photo"),
                assist = textOrNull(goal, "assist"),
                assistAr = textOrNull(goal, "assist_ar"),
            )
        }
        return out
    }

    private fun textOrNull(item: JSONObject, vararg keys: String): String? {
        keys.forEach { key ->
            val value = item.optString(key).trim()
            if (value.isNotEmpty() && value != "0" && value != "null") return value
        }
        return null
    }

    private fun intOrNull(item: JSONObject, vararg keys: String): Int? {
        keys.forEach { key ->
            if (!item.has(key) || item.isNull(key)) return@forEach
            when (val value = item.opt(key)) {
                is Number -> return value.toInt()
                is String -> value.trim().toIntOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun readText(link: String, ifNoneMatch: String?): Reply {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(link).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "SaqoulaTV")
                setRequestProperty("Accept-Encoding", "gzip")
                if (!ifNoneMatch.isNullOrBlank()) setRequestProperty("If-None-Match", ifNoneMatch)
            }
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED) return Reply(true, null, ifNoneMatch)
            if (code !in 200..299) return Reply(false, null, null)
            val encoding = connection.getHeaderField("Content-Encoding").orEmpty()
            val stream = connection.inputStream
            val text = if (encoding.contains("gzip", ignoreCase = true)) {
                java.util.zip.GZIPInputStream(stream).bufferedReader().use { it.readText() }
            } else {
                stream.bufferedReader().use { it.readText() }
            }
            Reply(false, text, connection.getHeaderField("ETag"))
        } catch (error: Exception) {
            Reply(false, null, null)
        } finally {
            connection?.disconnect()
        }
    }
}

object IslandEngine {

    /** الحدث اللايف بيفضل على الشاشة قد إيه. */
    const val LIVE_HOLD_MS = IslandCore.LIVE_HOLD_MS

    /** الطقس بيظهر أول ما الشاشة تفتح قد إيه. */
    const val WEATHER_WINDOW_MS = IslandCore.WEATHER_WINDOW_MS

    private const val PREFS = "island_seen"
    private const val KEY_PREFIX = "island_seen_"
    private const val KEY_WEATHER_DAY = "island_weather_day"
    private const val SEEN_LIMIT = 400
    private const val SEEN_KEEP = 300

    /** آخر نتيجة شفناها لكل مباراة في الجلسة — عشان نعرف الهدف من تغيّر النتيجة. */
    private val scoreMemory = HashMap<Long, Pair<Int?, Int?>>()

    /** الـgameId بتاع أوضح مباراة لايف، للقراءة الدورية لأحداثها. */
    fun liveGameId(fixtures: List<IslandFixture>, ticks: List<LiveTick>): String? =
        IslandCore.liveGameId(fixtures, ticks, FavoritesRepository.teams)

    /** 0.90.29: قراءة أحداث المفضلة الجارية بس. */
    fun favoriteLiveGameId(fixtures: List<IslandFixture>, ticks: List<LiveTick>): String? =
        IslandCore.favoriteLiveGameId(fixtures, ticks, FavoritesRepository.teams)

    fun alerts(
        context: Context,
        now: LocalDateTime,
        fixtures: List<IslandFixture>,
        ticks: List<LiveTick>,
        prayer: PrayerTimes?,
        weather: Weather?,
        events: MatchEventsFeed?,
        weatherUntil: Long,
    ): List<IslandAlert> {
        val nowMs = System.currentTimeMillis()
        val test = IslandTestAlert.alerts(nowMs)
        if (test.isNotEmpty()) return test
        // 0.90.53: نفس مدة إعدادات الجزيرة (3–5 ثواني) للتنبيهات العادية والهدف اللايف.
        val liveHoldMs = IslandSettings.dwellMillis()
        return IslandCore.alerts(
        now = now,
        nowMs = nowMs,
        fixtures = fixtures,
        ticks = ticks,
        prayer = prayer,
        weather = weather,
        events = events,
        weatherUntil = weatherUntil,
        favorites = FavoritesRepository.teams,
        store = prefsStore(context),
        scoreMemory = scoreMemory,
        arabicName = { PlayerNames.arabic(it) },
        prayerEnabled = { name -> SaqoulaSettings.state.prayerEnabled(name) },
        liveHoldMs = liveHoldMs,
        )
    }

    private fun prefsStore(context: Context): IslandStore = object : IslandStore {
        private val app = context.applicationContext
        private val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        override fun hasSeen(matchId: String, eventId: String): Boolean =
            prefs.getBoolean(KEY_PREFIX + matchId + "_" + eventId, false)

        override fun markSeen(matchId: String, eventId: String) {
            prefs.edit().putBoolean(KEY_PREFIX + matchId + "_" + eventId, true).apply()
            val seen = prefs.all.keys.filter { it.startsWith(KEY_PREFIX) }
            if (seen.size > SEEN_LIMIT) {
                val editor = prefs.edit()
                seen.take(seen.size - SEEN_KEEP).forEach { editor.remove(it) }
                editor.apply()
            }
        }

        override fun weatherShownOn(date: LocalDate): Boolean =
            prefs.getString(KEY_WEATHER_DAY, null) == date.toString()

        override fun markWeatherShown(date: LocalDate) {
            prefs.edit().putString(KEY_WEATHER_DAY, date.toString()).apply()
        }
    }

    /** 0.90.15: الطقس بيظهر مرة واحدة في اليوم — بنحفظ تاريخ آخر ظهور. */
    fun weatherShownOn(context: Context, date: LocalDate): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_WEATHER_DAY, null) == date.toString()

    fun markWeatherShown(context: Context, date: LocalDate) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_WEATHER_DAY, date.toString()).apply()
    }
}
