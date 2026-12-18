package com.saqoula.tv.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

/**
 * مباراة واحدة من docs/data/fixtures.json: كل مباريات اليوم + الـ7 أيام الجاية
 * من الدوريات المصرية والإسبانية والإنجليزية والأوروبية والكونفدرالية.
 *
 * 0.42.0 — كارت المباراة بقى فيه النتيجة والأهداف وصور اللاعبين، فالموديل بقى
 * بياخد كمان: الأهداف (اسم عربي + دقيقة + صورة لاعب) وهدافي كل فريق كاحتياط،
 * والوقت الجاري من المصدر (game_time) ووقت تجميع الملف (fetched_at) اللي
 * الدقيقة الحية بتتحسب منه، والاستاد والمعلّق لو الملف فيهم.
 * أي حقل مش موجود بيفضل null أو فاضي — مفيش قيمة بتتألف.
 *
 * 0.46.0 — زاد `channel_en` و`platform` / `platform_ar` (زي «منصة شاهد»)
 * و`satellites` (قمر + تردد) زي ما وكيل البيانات بيكتبهم في fixtures.json.
 *
 * 0.86.0 — بيقرا كمان `results` (المباريات المنتهية في آخر الأيام) جنب `matches`،
 * عشان شاشة «كل المباريات» تعرض الأيام اللي فاتت وفلتر «انتهت» يشتغل.
 */
data class Fixture(
    val gameId: String?,
    val competition: String?,
    val competitionAr: String?,
    val home: String,
    val away: String,
    val homeAr: String?,
    val awayAr: String?,
    val kickoff: String?,
    val status: String,
    val homeScore: Int?,
    val awayScore: Int?,
    val channel: String?,
    val channelEn: String? = null,
    val platform: String? = null,
    val platformAr: String? = null,
    val satellites: List<FixtureSatellite> = emptyList(),
    /** 0.84.0: كل القنوات اللي بتنقل الماتش (channels في fixtures.json). */
    val channels: List<MatchChannel> = emptyList(),
    val commentator: String? = null,
    val venue: String? = null,
    val referee: String? = null,
    val gameTime: String? = null,
    val fetchedAt: String? = null,
    val goals: List<MatchGoal> = emptyList(),
    val scorersHome: List<String> = emptyList(),
    val scorersAway: List<String> = emptyList(),
)

/**
 * قمر وتردد واحد من fixtures.json: `{"sat": "Nilesat 7.0W", "tp": "11862 V 27500"}`.
 * القيم نصية زي ما المصدر بيبعتها — التعريب والتنسيق المضغوط في واجهة العرض بس.
 */
data class FixtureSatellite(
    val sat: String?,
    val tp: String?,
)

/** قراءة fixtures.json اللي بيجمعه scripts/collect_fixtures.py. */
object FixturesRepository {

    /** الملف بييجي {matches: [...]} أو مصفوفة مباشرة؛ أي شكل تاني بيرجع فاضي بدل كراش. */
    fun parse(text: String): List<Fixture> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()

        val arrays = mutableListOf<JSONArray>()
        val stamp: String?
        if (trimmed.startsWith("[")) {
            val array = runCatching { JSONArray(trimmed) }.getOrNull() ?: return emptyList()
            arrays += array
            stamp = null
        } else {
            val root = runCatching { JSONObject(trimmed) }.getOrNull() ?: return emptyList()
            val matches = root.optJSONArray("matches")
            val results = runCatching { root.optJSONArray("results") }.getOrNull()
            if (matches == null && results == null) return emptyList()
            matches?.let { arrays += it }
            results?.let { arrays += it }
            stamp = root.optString("updated_at").trim().ifBlank { null }
        }

        val fixtures = mutableListOf<Fixture>()
        for (array in arrays) for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val home = item.optString("home").trim()
            val away = item.optString("away").trim()
            if (home.isBlank() && away.isBlank()) continue
            fixtures += Fixture(
                gameId = item.optString("game_id").trim().ifBlank { null },
                competition = item.optString("competition").trim().ifBlank { null },
                competitionAr = item.optString("competition_ar").trim().ifBlank { null },
                home = home,
                away = away,
                homeAr = item.optString("home_ar").trim().ifBlank { null },
                awayAr = item.optString("away_ar").trim().ifBlank { null },
                kickoff = item.optString("kickoff").trim().ifBlank { null },
                status = item.optString("status", "scheduled"),
                homeScore = intOrNull(item, "home_score"),
                awayScore = intOrNull(item, "away_score"),
                channel = textOrNull(item, "channel", "channel_ar", "channel_en"),
                channelEn = textOrNull(item, "channel_en"),
                platform = textOrNull(item, "platform"),
                platformAr = textOrNull(item, "platform_ar"),
                satellites = satellitesFrom(item),
                channels = channelsFrom(item),
                commentator = textOrNull(item, "commentator_ar", "commentator", "comment"),
                venue = textOrNull(item, "venue_ar", "venue", "stadium_ar", "stadium"),
                referee = textOrNull(item, "referee_ar", "referee", "referee_name"),
                gameTime = textOrNull(item, "game_time", "gameTime", "live_time", "clock", "minute_text")
                    ?: intOrNull(item, "minute")?.toString(),
                fetchedAt = textOrNull(item, "fetched_at", "fetchedAt") ?: stamp,
                goals = goalsFrom(item),
                scorersHome = namesFrom(item.optJSONArray("scorers_home")),
                scorersAway = namesFrom(item.optJSONArray("scorers_away")),
            )
        }
        return fixtures
    }
}

/**
 * 0.84.0: قناة واحدة من قايمة channels بتاعة المباراة في fixtures.json:
 * {name, name_ar, name_en, platform, commentator, satellites}. 
 */
data class MatchChannel(
    val name: String? = null,
    val nameAr: String? = null,
    val nameEn: String? = null,
    val platform: String? = null,
    val commentator: String? = null,
    val kind: String? = null,
    val satellites: List<FixtureSatellite> = emptyList(),
)

private fun channelsFrom(item: JSONObject): List<MatchChannel> {
    val array = runCatching { item.optJSONArray("channels") }.getOrNull() ?: return emptyList()
    val result = mutableListOf<MatchChannel>()
    for (index in 0 until array.length()) {
        val entry = runCatching { array.optJSONObject(index) }.getOrNull() ?: continue
        val nameEn = textOrNull(entry, "name_en")
        val nameAr = textOrNull(entry, "name_ar", "name")
        val name = textOrNull(entry, "name", "name_ar", "name_en") ?: continue
        val satellites = mutableListOf<FixtureSatellite>()
        val sats = runCatching { entry.optJSONArray("satellites") }.getOrNull()
        if (sats != null) {
            for (j in 0 until sats.length()) {
                val satEntry = runCatching { sats.optJSONObject(j) }.getOrNull() ?: continue
                val satName = textOrNull(satEntry, "sat", "satellite", "name")
                val position = textOrNull(satEntry, "position")
                val sat = listOfNotNull(satName, position).joinToString(" ").trim().ifEmpty { null }
                var tp = textOrNull(satEntry, "tp", "transponder", "freq", "frequency")
                if (tp == null) {
                    val frequency = satEntry.optString("frequency").trim()
                    if (frequency.isNotEmpty()) {
                        val polarity = satEntry.optString("polarity").trim()
                        val symbolRate = satEntry.optString("symbol_rate").trim()
                        val modulation = satEntry.optString("modulation").trim()
                            .ifEmpty { satEntry.optString("standard").trim() }
                        tp = listOf(frequency, polarity, symbolRate, modulation)
                            .filter { it.isNotEmpty() }
                            .joinToString(" ")
                    }
                }
                if (sat != null || tp != null) {
                    satellites += FixtureSatellite(sat = sat, tp = tp)
                }
            }
        }
        result += MatchChannel(
            name = name,
            nameAr = nameAr ?: name,
            nameEn = nameEn,
            platform = textOrNull(entry, "platform"),
            commentator = textOrNull(entry, "commentator", "commentator_ar"),
            kind = textOrNull(entry, "kind"),
            satellites = satellites,
        )
    }
    return result
}

private fun intOrNull(item: JSONObject, key: String): Int? =
    if (item.has(key) && !item.isNull(key)) item.optInt(key) else null

/** أول قيمة نصية مش فاضية من قايمة مفاتيح محتملة — وإلا null. */
private fun textOrNull(item: JSONObject, vararg keys: String): String? {
    keys.forEach { key ->
        if (item.has(key) && !item.isNull(key)) {
            val value = item.optString(key).trim()
            if (value.isNotEmpty()) return value
        }
    }
    return null
}

/** قايمة أسماء (نصوص أو كائنات فيها player/name) من مصفوفة JSON. */
private fun namesFrom(array: JSONArray?): List<String> {
    if (array == null) return emptyList()
    val names = mutableListOf<String>()
    for (index in 0 until array.length()) {
        val plain = array.optString(index).trim()
        if (plain.isNotBlank()) {
            names += plain
            continue
        }
        val entry = array.optJSONObject(index) ?: continue
        val name = textOrNull(entry, "player_ar", "name_ar", "player", "name", "scorer")
        if (name != null) names += name
    }
    return names
}

/**
 * أقمار وترددات المباراة من `satellites: [{sat, tp}]`. بنقبل كمان القايمة النصية
 * (`["Nilesat 7.0W"]`) لو وكيل البيانات كتبها بالشكل ده، وأي عنصر من غير قمر
 * ومن غير تردد بيتشال.
 */
private fun satellitesFrom(item: JSONObject): List<FixtureSatellite> {
    val array = runCatching { item.optJSONArray("satellites") }.getOrNull() ?: return emptyList()
    val result = mutableListOf<FixtureSatellite>()
    for (index in 0 until array.length()) {
        val raw = runCatching { array.get(index) }.getOrNull()
        if (raw is String) {
            val text = raw.trim()
            if (text.isNotEmpty()) result += FixtureSatellite(sat = text, tp = null)
            continue
        }
        val entry = array.optJSONObject(index) ?: continue
        val sat = textOrNull(entry, "sat", "satellite", "name")
        val tp = textOrNull(entry, "tp", "transponder", "freq", "frequency")
        if (sat != null || tp != null) result += FixtureSatellite(sat = sat, tp = tp)
    }
    return result
}

/**
 * أهداف المباراة من fixtures.json. بنقبل `goals: [{...}]` و`goals_home` /
 * `goals_away`، والمفاتيح اللي وكيل البيانات بيكتبها: player_ar / player /
 * player_image / minute / team. أي هدف من غير اسم بيتشال.
 */
private fun goalsFrom(item: JSONObject): List<MatchGoal> {
    val goals = mutableListOf<MatchGoal>()

    runCatching { item.optJSONArray("goals") }.getOrNull()?.let { direct ->
        for (index in 0 until direct.length()) {
            val entry = runCatching { direct.optJSONObject(index) }.getOrNull() ?: continue
            goalFrom(entry, null)?.let { goals += it }
        }
    }

    listOf("goals_home" to true, "goals_away" to false).forEach { (key, isHome) ->
        val side = runCatching { item.optJSONArray(key) }.getOrNull() ?: return@forEach
        for (index in 0 until side.length()) {
            val entry = runCatching { side.optJSONObject(index) }.getOrNull() ?: continue
            goalFrom(entry, isHome)?.let { goals += it }
        }
    }

    return goals.sortedBy { goal -> goal.minute ?: Int.MAX_VALUE }
}

private fun goalFrom(item: JSONObject, defaultHome: Boolean?): MatchGoal? {
    val player = textOrNull(item, "player_ar", "name_ar", "player", "player_name", "name", "scorer")
        ?: return null

    val minute = intOrNull(item, "minute")
        ?: item.optString("time").trim().filter { it.isDigit() }.toIntOrNull()

    val image = textOrNull(item, "player_image", "image", "photo", "player_photo", "image_url")

    val side = textOrNull(item, "team", "side", "home_away", "team_side")?.lowercase()
    val home = when {
        side == null -> if (item.has("home") && item.opt("home") is Boolean) {
            item.optBoolean("home")
        } else {
            defaultHome
        }
        side == "home" || side == "h" || side == "home_team" -> true
        side == "away" || side == "a" || side == "away_team" -> false
        else -> defaultHome
    }

    return MatchGoal(player = player, minute = minute, home = home, image = image)
}

/** وقت انطلاق المباراة كامل، أو null لو النص مش بصيغة صالحة. */
fun Fixture.kickoffAt(): OffsetDateTime? =
    kickoff?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() }

/** يوم المباراة بتوقيت القاهرة (0.40.0) — بيتستخدم في تبويبات اليوم/الأمس/بكرة. */
fun Fixture.dayIn(zone: ZoneId = ZoneId.of("Africa/Cairo")): LocalDate? =
    kickoffAt()?.atZoneSameInstant(zone)?.toLocalDate()

private val digitsRun = Regex("[0-9]{1,3}")

/**
 * وقت المباراة الجاري من المصدر ← ثواني من بداية المباراة (0.42.0).
 * بيقبل «67» و«67:23» و«45+2»؛ ولو مفيش رقم بيرجع null.
 */
fun parseGameTimeSeconds(raw: String?): Int? {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty()) return null
    if (!text.any { it.isDigit() }) return null
    val pieces = text.split('+')
    val head = pieces.firstOrNull()?.trim().orEmpty()
    val minutes = digitsRun.find(head.substringBefore(':'))?.value?.toIntOrNull() ?: return null
    val seconds = digitsRun.find(head.substringAfter(':', ""))?.value?.toIntOrNull() ?: 0
    val added = pieces.drop(1).sumOf { piece ->
        digitsRun.find(piece)?.value?.toIntOrNull() ?: 0
    }
    return minutes * 60 + seconds.coerceIn(0, 59) + added * 60
}

/** وقت تجميع الملف (fetched_at) بالمللي — الأساس اللي الدقيقة الحية بتتحسب منه. */
fun fetchedAtMillis(raw: String?): Long? =
    raw?.trim()?.takeUnless { it.isBlank() }?.let {
        runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull()
    }
