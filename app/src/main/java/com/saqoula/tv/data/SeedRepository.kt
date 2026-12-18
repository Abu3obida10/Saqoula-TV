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

/**
 * هدف واحد في مباراة المتابعة (0.31.0).
 *
 * الحقول الجديدة (`goals[]` و`venue` و`referee`) وكيل البيانات بيضيفها لملفات
 * matches.json/team_*.json. أي حقل لسه مش موجود بيتقرأ null والشاشة بتعرض
 * «لم يُعلن» / «مفيش أهداف» — مفيش كراش ولا قيمة وهمية.
 */
data class MatchGoal(
    /** اسم اللاعب زي ما المصدر قاله (بالعربي لو المصدر عرّبه). */
    val player: String,
    /** الدقيقة، أو null لو المصدر ما قالهاش. */
    val minute: Int?,
    /** true = هدف لصاحب الأرض، false = للضيف، null = المصدر ما حددش الفريق. */
    val home: Boolean?,
    /** صورة اللاعب لو موجودة. */
    val image: String?,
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
    /** 0.31.0: الاستاد اللي المباراة عليه (بالعربي لو المصدر عرّبه) — null يعني لسه مش معلن. */
    val venue: String? = null,
    /** 0.31.0: حكم المباراة — null يعني لسه مش معلن. */
    val referee: String? = null,
    /** 0.31.0: أهداف المباراة بالدقيقة وصورة اللاعب. */
    val goals: List<MatchGoal> = emptyList(),
    /**
     * 0.34.0: اسم البطولة اللي المباراة فيها («الدوري المصري» وهكذا) — بيظهر فوق
     * كارت المباراة في الرئيسية. المصدر (365scores) مش بيبعته لكل مباراة، فلو مش
     * موجود بنرجع لاسم النادي اللي الكارت بيمثله. مش قيمة وهمية: إما من الملف أو null.
     */
    val competition: String? = null,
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
                // 0.31.0: العربي الأول (venue_ar/referee_ar) وبعده الإنجليزي، وكلها
                // runCatching بره القراءة — ملف قديم أو شكل غلط بيرجّع null/فاضي،
                // مش كراش على التلفزيون.
                venue = item.firstText("venue_ar", "venue", "stadium_ar", "stadium", "venue_name"),
                referee = item.firstText("referee_ar", "referee", "referee_name"),
                goals = goalsFrom(item),
                // 0.34.0: اسم البطولة لو الملف فيه (العربي الأول).
                competition = item.firstText(
                    "competition_ar",
                    "competition",
                    "league_ar",
                    "league",
                    "tournament_ar",
                    "tournament",
                ),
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
            val root = runCatching { JSONObject(trimmed) }.getOrNull() ?: return emptyList()
            val items = root.optJSONArray("items") ?: return emptyList()
            val now = java.time.Instant.now()
            val dated = mutableListOf<Pair<String, Long>>()
            for (index in 0 until items.length()) {
                val item = items.optJSONObject(index) ?: continue
                val title = sequenceOf("title_ar", "title")
                    .mapNotNull { key -> item.optString(key).trim().takeIf { it.isNotEmpty() && it != "null" } }
                    .firstOrNull { line -> line.any { it in '\u0600'..'\u06FF' } }
                    ?: continue
                val raw = item.optString("published_at").trim()
                val moment = runCatching { java.time.OffsetDateTime.parse(raw).toInstant() }.getOrNull()
                    ?: runCatching { java.time.Instant.parse(raw) }.getOrNull()
                // أخبار آخر 48 ساعة بس
                if (moment != null && java.time.Duration.between(moment, now).toMinutes() > 48L * 60L) continue
                dated += title to (moment?.toEpochMilli() ?: Long.MIN_VALUE)
            }
            return dated.sortedByDescending { it.second }
                .map { it.first }
                .distinct()
        }
        val array = JSONArray(trimmed)
        return (0 until array.length()).mapNotNull { index ->
            when {
                array.isNull(index) -> null
                else -> array.optString(index).trim().ifBlank { null }
            }
        }.filter { line -> line.any { it in '\u0600'..'\u06FF' } }
    }

    fun today(): LocalDate = LocalDate.now()
}

private fun JSONObject.optNullableInt(key: String): Int? =
    if (has(key) && !isNull(key)) optInt(key) else null

private fun JSONArray?.toStringList(): List<String> {
    if (this == null) return emptyList()
    return (0 until length()).map { optString(it) }
}

/** أول قيمة نصية مش فاضية من قايمة أسماء مفاتيح محتملة — وإلا null. */
private fun JSONObject.firstText(vararg keys: String): String? {
    keys.forEach { key ->
        if (has(key) && !isNull(key)) {
            val value = optString(key).trim()
            if (value.isNotEmpty()) return value
        }
    }
    return null
}

/**
 * أهداف المباراة (0.31.0). الشكل الأساسي `goals: [{player, minute, team, image}]`،
 * وبنقبل كمان `goals_home` / `goals_away` (مصفوفتين منفصلتين) لو الوكيل كتبها بالشكل
 * ده. أي عنصر مش فيه اسم لاعب بيتشال — مفيش هدف متخيَّل.
 */
private fun goalsFrom(item: JSONObject): List<MatchGoal> {
    val goals = mutableListOf<MatchGoal>()

    val direct = runCatching { item.optJSONArray("goals") }.getOrNull()
    if (direct != null) {
        for (index in 0 until direct.length()) {
            val entry = runCatching { direct.optJSONObject(index) }.getOrNull() ?: continue
            parseGoal(entry, defaultHome = null)?.let { goals += it }
        }
    }

    listOf("goals_home" to true, "goals_away" to false).forEach { (key, isHome) ->
        val side = runCatching { item.optJSONArray(key) }.getOrNull() ?: return@forEach
        for (index in 0 until side.length()) {
            val entry = runCatching { side.optJSONObject(index) }.getOrNull() ?: continue
            parseGoal(entry, defaultHome = isHome)?.let { goals += it }
        }
    }

    return goals.sortedBy { goal -> goal.minute ?: Int.MAX_VALUE }
}

private fun parseGoal(item: JSONObject, defaultHome: Boolean?): MatchGoal? {
    val player = item.firstText(
        "player_ar",
        "name_ar",
        "player",
        "player_name",
        "name",
        "scorer",
    ) ?: return null

    val minute = when {
        item.has("minute") && !item.isNull("minute") ->
            item.optInt("minute", -1).takeIf { value -> value > 0 }
        else -> item.optString("time")
            .trim()
            .filter { character -> character.isDigit() }
            .toIntOrNull()
    }

    val image = item.firstText("image", "player_image", "photo", "player_photo", "image_url")

    val side = item.firstText("team", "side", "home_away", "team_side")?.lowercase()
    val home = when {
        side == null -> if (item.has("home") && item.opt("home") is Boolean) {
            item.optBoolean("home")
        } else {
            defaultHome
        }
        side == "home" || side == "h" || side == "home_team" || side == "صاحب الأرض" || side == "الأرض" -> true
        side == "away" || side == "a" || side == "away_team" || side == "الضيف" -> false
        else -> defaultHome
    }

    return MatchGoal(player = player, minute = minute, home = home, image = image)
}
