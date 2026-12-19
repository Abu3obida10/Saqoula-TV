package com.saqoula.tv.data

import com.saqoula.tv.net.NetGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 0.62.0 — تفاصيل كارت الرئيسية من docs/data/fixtures.json:
 * القناة والمعلق والحكم والاستاد وأهداف كل فريق.
 *
 * الملف نفسه اللي بيستخدمه باقي التطبيق (نفس الرابط ونفس الكاش في DataCache)،
 * والقراءة هنا خفيفة: بنقرا من جوه كل مباراة الحقول اللي الكارت بيرسمها بس،
 * وبنفهرسها على (الفريق الأرضي، الفريق الضيف) عشان الربط مع matches.json.
 *
 * أي حقل مش موجود أو فاضي أو «0» بيتسجّل null، والكارت بيشيل سطره.
 */
data class HomeFixtureDetail(
    val channel: String?,
    val commentator: String?,
    val referee: String?,
    val venue: String?,
    val homeGoals: List<MatchGoal>,
    val awayGoals: List<MatchGoal>,
)

object HomeFixtureDetails {

    private const val BASE_URL =
        "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/docs/data/"
    private const val FILE = "fixtures.json"
    private const val TIMEOUT_MS = 8_000

    /** مفتاح الربط: اسم الفريق الأرضي والضيف بعد التطبيع. */
    fun key(home: String, away: String): String = normalize(home) + "|" + normalize(away)

    /** بيقرا {matches: [...]} ويرجّع خريطة مفتاحها الفريقين. */
    fun from(text: String): Map<String, HomeFixtureDetail> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyMap()
        val root = runCatching { JSONObject(trimmed) }.getOrNull() ?: return emptyMap()
        val matches = runCatching { root.optJSONArray("matches") }.getOrNull() ?: return emptyMap()
        val table = HashMap<String, HomeFixtureDetail>(matches.length())
        for (index in 0 until matches.length()) {
            val item = runCatching { matches.optJSONObject(index) }.getOrNull() ?: continue
            val home = item.optString("home").trim()
            val away = item.optString("away").trim()
            if (home.isEmpty() && away.isEmpty()) continue
            val goals = goalsFrom(item)
            table[key(home, away)] = HomeFixtureDetail(
                channel = textOrNull(item, "channel_ar", "channel", "channel_en"),
                commentator = textOrNull(item, "commentator_ar", "commentator", "comment"),
                referee = textOrNull(item, "referee_ar", "referee", "referee_name"),
                venue = textOrNull(item, "venue_ar", "venue", "stadium_ar", "stadium"),
                homeGoals = goals.filter { it.home == true },
                awayGoals = goals.filter { it.home == false },
            )
        }
        return table
    }

    /** بيحمّل الملف من الشبكة (وبيكتبه في الكاش) ولو فشل بيقرا آخر نسخة محفوظة. */
    @Volatile
    private var cached: Map<String, HomeFixtureDetail> = emptyMap()

    @Volatile
    private var cachedAt: Long = 0L

    private val httpLock = Any()
    private var etag: String? = null

    private class Reply(val notModified: Boolean, val body: String?, val etag: String?)

    // 0.92.3: memory cache + ETag - the 1.25MB file is not downloaded and parsed on every Home open.
    suspend fun load(): Map<String, HomeFixtureDetail> {
        val now = System.currentTimeMillis()
        val memory = cached
        if (memory.isNotEmpty() && now - cachedAt < 120_000L) return memory
        val reply = withContext(Dispatchers.IO) {
            runCatching { NetGate.limit { readText(BASE_URL + FILE, etag) } }.getOrNull()
        }
        if (reply != null && reply.notModified && memory.isNotEmpty()) {
            cachedAt = now
            return memory
        }
        val fresh = if (reply != null && !reply.notModified) reply.body else null
        if (fresh != null) {
            val parsed = withContext(Dispatchers.IO) { runCatching { from(fresh) }.getOrNull() }
            if (parsed != null && parsed.isNotEmpty()) {
                withContext(Dispatchers.IO) { DataCache.write(FILE, fresh) }
                etag = reply?.etag
                cached = parsed
                cachedAt = now
                return parsed
            }
        }
        DataCache.markFailed()
        if (memory.isNotEmpty()) return memory
        val saved = withContext(Dispatchers.IO) { DataCache.read(FILE) } ?: return emptyMap()
        val parsed = withContext(Dispatchers.IO) { runCatching { from(saved) }.getOrDefault(emptyMap()) }
        if (parsed.isNotEmpty()) {
            cached = parsed
            cachedAt = now
        }
        return parsed
    }

    private fun goalsFrom(item: JSONObject): List<MatchGoal> {
        val array = runCatching { item.optJSONArray("goals") }.getOrNull() ?: return emptyList()
        val goals = ArrayList<MatchGoal>(array.length())
        for (index in 0 until array.length()) {
            val row = runCatching { array.optJSONObject(index) }.getOrNull() ?: continue
            val name = textOrNull(row, "player_ar", "player", "name", "scorer") ?: continue
            val minute = if (row.has("minute") && !row.isNull("minute")) {
                row.optInt("minute", -1).takeIf { it > 0 }
            } else {
                null
            }
            val side = row.optString("team").trim().lowercase()
            val home = when {
                side.startsWith("h") -> true
                side.startsWith("a") -> false
                else -> null
            }
            goals += MatchGoal(
                player = name,
                minute = minute,
                home = home,
                image = textOrNull(row, "player_image", "image", "player_photo"),
            )
        }
        return goals.sortedBy { it.minute ?: Int.MAX_VALUE }
    }

    /** أول قيمة نصية موجودة ومفهومة (مش فاضية ومش «0» ومش «null»). */
    private fun textOrNull(item: JSONObject, vararg keys: String): String? {
        keys.forEach { key ->
            if (item.has(key) && !item.isNull(key)) {
                val value = runCatching { item.optString(key).trim() }.getOrNull()
                if (!value.isNullOrEmpty() && value != "0" && value != "null" && value != "—") {
                    return value
                }
            }
        }
        return null
    }

    /** تطبيع الأسماء: حروف صغيرة من غير مسافات وعلامات، عشان «Al Hazm» = «al-hazm». */
    private fun normalize(raw: String): String = buildString {
        raw.lowercase().forEach { char ->
            when {
                char.isLetterOrDigit() -> append(char)
                else -> Unit
            }
        }
    }

    private fun readText(link: String, ifNoneMatch: String?): Reply {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(link).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Cache-Control", "no-cache")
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
