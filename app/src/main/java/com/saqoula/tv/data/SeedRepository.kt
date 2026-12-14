package com.saqoula.tv.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

/**
 * بيانات المرحلة الأولى: بتتقرا من ملفات JSON محلية (assets) بنفس عقد البيانات
 * اللي هيجي من طبقة البيانات المنشورة على الشبكة. ممنوع اختراع قناة أو معلق:
 * الحقل الفاضي بيتعرض كحالة واضحة في الواجهة.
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
)

data class PrayerTimes(
    val city: String,
    val times: Map<String, LocalTime>,
)

object SeedRepository {

    fun matches(context: Context): List<ClubMatch> {
        val text = context.assets.open("matches.json").bufferedReader().use { it.readText() }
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
                    (0 until channels.length()).map { index2 ->
                        val channel = channels.getJSONObject(index2)
                        Channel(
                            platform = channel.optString("platform"),
                            name = channel.optString("name").ifBlank { null },
                            commentator = channel.optString("commentator").ifBlank { null },
                        )
                    }
                }.orEmpty(),
                scorersHome = item.optJSONArray("scorers_home").toStringList(),
                scorersAway = item.optJSONArray("scorers_away").toStringList(),
            )
        }
    }

    fun prayerTimes(context: Context): PrayerTimes {
        val text = context.assets.open("prayer_times.json").bufferedReader().use { it.readText() }
        val root = JSONObject(text)
        val timesJson = root.getJSONObject("times")
        val times = timesJson.keys().asSequence().associateWith { key ->
            LocalTime.parse(timesJson.getString(key))
        }
        return PrayerTimes(city = root.optString("city"), times = times)
    }

    fun news(context: Context): List<String> {
        val text = context.assets.open("news.json").bufferedReader().use { it.readText() }
        val array = JSONArray(text)
        return (0 until array.length()).map { array.getString(it) }
    }

    fun today(): LocalDate = LocalDate.now()
}

private fun JSONObject.optNullableInt(key: String): Int? =
    if (has(key) && !isNull(key)) getInt(key) else null

private fun JSONArray?.toStringList(): List<String> {
    if (this == null) return emptyList()
    return (0 until length()).map { getString(it) }
}
