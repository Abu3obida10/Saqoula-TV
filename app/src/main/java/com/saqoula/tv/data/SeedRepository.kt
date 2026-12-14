package com.saqoula.tv.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

/**
 * عقود البيانات المشتركة بين الملفات المحلية والملفات اللي بتنشرها طبقة البيانات.
 */
data class Channel(
    val platform: String,
    val name: String?,
    val commentator: String?,
)

data class ClubMatch(
    val clubId: String,
    val clubName: String,
    val home: String,
    val away: String,
    val kickoff: String?,
    val status: String,
    val minute: Int?,
    val homeScore: Int?,
    val awayScore: Int?,
    val channels: List<Channel>,
    val scorersHome: List<String>,
    val scorersAway: List<String>,
    val homeNameAr: String? = null,
    val awayNameAr: String? = null,
)

data class PrayerTimes(
    val city: String,
    val times: Map<String, LocalTime>,
)

object SeedRepository {

    fun matches(context: Context): List<ClubMatch> =
        matchesFrom(context.assets.open("matches.json").bufferedReader().use { it.readText() })

    fun prayerTimes(context: Context): PrayerTimes =
        prayerFrom(context.assets.open("prayer_times.json").bufferedReader().use { it.readText() })

    fun news(context: Context): List<String> =
        newsFrom(context.assets.open("news.json").bufferedReader().use { it.readText() })

    fun matchesFrom(text: String): List<ClubMatch> {
        val array = JSONArray(text)
        return (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            ClubMatch(
                clubId = item.optString("club_id"),
                clubName = item.optString("club_name"),
                home = item.optString("home"),
                away = item.optString("away"),
                kickoff = item.optString("kickoff").ifBlank { null },
                status = item.optString("status", "scheduled"),
                minute = item.optNullableInt("minute"),
                homeScore = item.optNullableInt("home_score"),
                awayScore = item.optNullableInt("away_score"),
                channels = item.optJSONArray("channels")?.let { channels ->
                    (0 until channels.length()).map { channelIndex ->
                        val channel = channels.getJSONObject(channelIndex)
                        Channel(
                            platform = channel.optString("platform"),
                            name = channel.optString("name").ifBlank { null },
                            commentator = channel.optString("commentator").ifBlank { null },
                        )
                    }
                }.orEmpty(),
                scorersHome = item.optJSONArray("scorers_home").toStringList(),
                scorersAway = item.optJSONArray("scorers_away").toStringList(),
                homeNameAr = item.optString("home_name_ar").trim().ifBlank { null },
                awayNameAr = item.optString("away_name_ar").trim().ifBlank { null },
            )
        }
    }

    fun prayerFrom(text: String): PrayerTimes {
        val root = JSONObject(text)
        val timesJson = root.getJSONObject("times")
        val times = timesJson.keys().asSequence().associateWith { key ->
            LocalTime.parse(timesJson.getString(key))
        }
        return PrayerTimes(city = root.optString("city"), times = times)
    }

    fun newsFrom(text: String): List<String> {
        val trimmed = text.trim()
        if (!trimmed.startsWith("[")) {
            val root = JSONObject(trimmed)
            val items = root.optJSONArray("items") ?: return emptyList()
            return (0 until items.length()).mapNotNull { index ->
                items.optJSONObject(index)?.optString("title")?.ifBlank { null }
            }
        }
        val array = JSONArray(trimmed)
        return (0 until array.length()).mapNotNull { index ->
            when {
                array.isNull(index) -> null
                else -> array.optString(index).ifBlank { null }
            }
        }
    }

    fun today(): LocalDate = LocalDate.now()
}

private fun JSONObject.optNullableInt(key: String): Int? =
    if (has(key) && !isNull(key)) optInt(key) else null

private fun JSONArray?.toStringList(): List<String> {
    if (this == null) return emptyList()
    return (0 until length()).map { optString(it) }
}
