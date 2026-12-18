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
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil

/**
 * «الجزيرة الديناميكية» — المحرك.
 *
 * بيحسب التنبيه الأنسب كل دقيقة من أربع مصادر حقيقية:
 *  1) مواقيت الصلاة المحلية (`prayer_times.json` / نفس كاش RemoteData).
 *  2) الطقس (`weather.json` / WeatherRepository).
 *  3) مباريات النهاردة من `docs/data/fixtures.json` — بالانطلاق والقناة والمعلق
 *     والحكم والتشكيل والأهداف (باسم اللاعب العربي وصورته).
 *  4) النتيجة اللايف من LiveTicks (كل 20 ثانية) وأحداث المباراة (هدف/تبديل) من
 *     RemoteData.matchEvents اللي جايّة من نفس مصدر 365scores.
 *
 * الأولوية ثابتة: اللايف فوق كل حاجة، وبعده انتهاء الشوط الأول, نهاية المباراة,
 * بداية المباراة, قبل 15 دقيقة, التشكيل, مباراة النهاردة, الصلاة, والطقس.
 *
 * الأحداث اللايف بتفضل على الشاشة 45 ثانية، وما بتتكررش في نفس المباراة:
 * كل حدث بيتسجّل في SharedPreferences بمفتاح `island_seen_<matchId>_<eventId>`.
 */
data class IslandGoal(
    val minute: Int,
    val home: Boolean,
    val player: String?,
    val playerAr: String?,
    val image: String?,
    val assist: String?,
    val assistAr: String?,
)

/** مباراة بشكل الجزيرة: بيانات fixtures.json اللي الكارت محتاجها بس. */
data class IslandFixture(
    val gameId: String?,
    val home: String,
    val away: String,
    val homeAr: String?,
    val awayAr: String?,
    val competition: String? = null,
    val kickoffRaw: String?,
    val status: String,
    val homeScore: Int?,
    val awayScore: Int?,
    val channel: String?,
    val commentator: String?,
    val referee: String?,
    val lineupsAvailable: Boolean,
    val goals: List<IslandGoal>,
) {
    /** مفتاح الربط بنفس اللي الرئيسية وشاشة التفاصيل بيستخدموه. */
    val key: String get() = IslandFixtures.key(home, away)

    val kickoff: OffsetDateTime?
        get() = kickoffRaw?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() }

    /** الاسم العربي للفريقين — من الملف، وبعده دليل الأندية، وبعده الاسم زي ما هو. */
    val homeName: String get() = homeAr ?: ClubDirectory.arabicFor(home) ?: home
    val awayName: String get() = awayAr ?: ClubDirectory.arabicFor(away) ?: away

    fun logoOf(teamHome: Boolean): String? =
        if (teamHome) ClubDirectory.logoFor(homeAr, home) else ClubDirectory.logoFor(awayAr, away)
}

enum class IslandKind {
    GOAL,
    SUBSTITUTION,
    HALF_TIME,
    FULL_TIME,
    KICKOFF,
    PRE_MATCH,
    LINEUP,
    FAVORITE_MATCH,
    PRAYER,
    WEATHER,
}

/** تنبيه واحد جاهز للرسم. */
data class IslandAlert(
    val id: String,
    val kind: IslandKind,
    val priority: Int,
    val title: String,
    val detail: String? = null,
    val icon: String? = null,
    val button: String? = null,
    val score: String? = null,
    val homeLogo: String? = null,
    val awayLogo: String? = null,
    val player: String? = null,
    val playerPhoto: String? = null,
    val partner: String? = null,
    val partnerPhoto: String? = null,
    /** اللي بيتفتح لو الفوكس داس على الجزيرة. */
    val route: String? = null,
    /** آخر لحظة يفضل فيها مثبّتًا فوق باقي التنبيهات (اللايف 45 ثانية). */
    val holdUntil: Long = 0L,
) {
    /** الحالات اللي ليها سطرين أو صور بتتمدّد الجزيرة من 56 لـ72dp. */
    val tall: Boolean
        get() = kind == IslandKind.GOAL ||
            kind == IslandKind.SUBSTITUTION ||
            kind == IslandKind.FAVORITE_MATCH
}

/** قراءة fixtures.json + كاش على القرص، زي باقي ملفات البيانات في التطبيق. */
object IslandFixtures {

    private const val BASE_URL =
        "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/docs/data/"
    private const val FILE = "fixtures.json"
    private const val TIMEOUT_MS = 8_000

    fun key(home: String, away: String): String =
        home.trim().lowercase(Locale.ROOT) + "|" + away.trim().lowercase(Locale.ROOT)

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
            out += IslandFixture(
                gameId = item.optLong("game_id", 0L).takeIf { it > 0L }?.toString(),
                home = home,
                away = away,
                homeAr = textOrNull(item, "home_ar"),
                awayAr = textOrNull(item, "away_ar"),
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
            )
        }
        return out
    }

    suspend fun load(context: Context): List<IslandFixture> {
        runCatching { DataCache.attach(context) }
        val fresh = withContext(Dispatchers.IO) {
            runCatching { NetGate.limit { readText(BASE_URL + FILE) } }.getOrNull()
        }
        if (fresh != null) {
            val parsed = runCatching { parse(fresh) }.getOrNull()
            if (parsed != null && parsed.isNotEmpty()) {
                withContext(Dispatchers.IO) { DataCache.write(FILE, fresh) }
                return parsed
            }
        }
        val saved = withContext(Dispatchers.IO) { DataCache.read(FILE) } ?: return emptyList()
        return runCatching { parse(saved) }.getOrDefault(emptyList())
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

    private fun readText(link: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(link).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "SaqoulaTV")
            }
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.bufferedReader().use { it.readText() }
        } catch (error: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }
}

object IslandEngine {

    /** الحدث اللايف بيفضل على الشاشة قد إيه. */
    const val LIVE_HOLD_MS = 45_000L

    /** الطقس بيظهر أول ما الشاشة تفتح قد إيه (وبعدها الجزيرة تختفي لو مفيش حاجة). */
    const val WEATHER_WINDOW_MS = 45_000L

    /** أوقات الصلاة اللي بتظهر في الجزيرة (الشروق مش أذان). */
    private const val SUNRISE = "الشروق"

    private const val PREFS = "island_seen"
    private const val KEY_PREFIX = "island_seen_"
    private const val KEY_WEATHER_DAY = "island_weather_day"
    private const val SEEN_LIMIT = 400
    private const val SEEN_KEEP = 300

    private val clock = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

    /** آخر نتيجة شفناها لكل مباراة في الجلسة — عشان نعرف الهدف من تغيّر النتيجة. */
    private val lastScore = HashMap<Long, Pair<Int?, Int?>>()

    /** الـgameId بتاع أوضح مباراة لايف، للقراءة الدورية لأحداثها. */
    fun liveGameId(fixtures: List<IslandFixture>, ticks: List<LiveTick>): String? {
        val live = ticks.filter { it.isLive }
        if (live.isEmpty()) return null
        val favorites = FavoritesRepository.teams
        val favoriteLive = live.firstOrNull { tick ->
            fixtures.any { fixture ->
                fixture.gameId == tick.gameId.toString() && favorites.any { team ->
                    favoriteInFixture(team, fixture)
                }
            }
        }
        return (favoriteLive ?: live.first()).gameId.toString()
    }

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
        val out = mutableListOf<IslandAlert>()
        val zone = ZoneId.systemDefault()
        val today = now.toLocalDate()
        val nowMs = System.currentTimeMillis()
        val tickMap = ticks.associateBy { it.gameId }
        val favorites = FavoritesRepository.teams

        val todayFixtures = fixtures.filter { fixture ->
            val start = fixture.kickoff ?: return@filter false
            start.atZoneSameInstant(zone).toLocalDate() == today
        }
        // 0.90.9: التنبيهات والجزيرة للمفضلة بس — أي فريق تاني ما يطلعش إشعار،
        // ومفيش بديل بيغطي مباريات مش من فرقه لما المفضلة فاضية.
        val relevant = todayFixtures.filter { fixture ->
            favorites.any { team -> favoriteInFixture(team, fixture) }
        }

        relevant.forEach { fixture ->
            val tick = tickOf(tickMap, fixture)
            val startMs = fixture.kickoff?.toInstant()?.toEpochMilli()
            val minutesToStart = if (startMs == null) Long.MAX_VALUE else (startMs - nowMs) / 60_000L
            val home = fixture.homeName
            val away = fixture.awayName
            val matchId = fixture.gameId ?: fixture.key
            val homeScore = tick?.homeScore ?: fixture.homeScore
            val awayScore = tick?.awayScore ?: fixture.awayScore
            val scoreText = if (homeScore != null && awayScore != null) "$homeScore - $awayScore" else null
            val homeLogo = fixture.logoOf(true)
            val awayLogo = fixture.logoOf(false)
            val route = "fixture/${fixture.key}"
            val live = tick?.isLive == true
            val halftime = tick != null && tick.statusGroup == 3 && isHalftime(tick)
            val finished = tick?.isFinished == true || isFinished(fixture)

            // 1) لايف: هدف أو تبديل — بيظهر فورًا وبيفضل 45 ثانية.
            if (live || halftime) {
                liveAlert(context, fixture, tick, events, matchId, nowMs)?.let { out += it }
            }

            // 2) انتهاء الشوط الأول.
            if (halftime) {
                out += IslandAlert(
                    id = "${matchId}_ht",
                    kind = IslandKind.HALF_TIME,
                    priority = 2,
                    title = "انتهاء الشوط الأول" + (scoreText?.let { " · $it" }.orEmpty()),
                    detail = "الشوط الأول",
                    icon = "⏸",
                    score = scoreText,
                    homeLogo = homeLogo,
                    awayLogo = awayLogo,
                    route = route,
                )
            }

            // 3) نهاية المباراة.
            if (finished && startMs != null && nowMs - startMs <= 8 * 60 * 60_000L) {
                val score = scoreText ?: "-"
                out += IslandAlert(
                    id = "${matchId}_ft",
                    kind = IslandKind.FULL_TIME,
                    priority = 3,
                    title = "انتهت · $home $score $away",
                    icon = "🏁",
                    score = scoreText,
                    homeLogo = homeLogo,
                    awayLogo = awayLogo,
                    route = route,
                )
            }

            // 4) بداية المباراة.
            val justStarted = startMs != null && nowMs >= startMs && nowMs - startMs <= 3 * 60_000L
            if (!halftime && !finished && (live || justStarted)) {
                out += IslandAlert(
                    id = "${matchId}_kickoff",
                    kind = IslandKind.KICKOFF,
                    priority = 4,
                    title = "بدأت الآن: $home × $away" +
                        (fixture.channel?.let { " · $it" }.orEmpty()),
                    icon = "▶",
                    score = scoreText,
                    homeLogo = homeLogo,
                    awayLogo = awayLogo,
                    route = route,
                )
            }

            if (!finished && !live) {
                // 5) قبل 15 دقيقة.
                if (minutesToStart in 1L..15L) {
                    out += IslandAlert(
                        id = "${matchId}_pre15",
                        kind = IslandKind.PRE_MATCH,
                        priority = 5,
                        title = "قربت تبدأ · $home × $away" +
                            (timeText(fixture, zone)?.let { " · $it" }.orEmpty()),
                        icon = "⏰",
                        homeLogo = homeLogo,
                        awayLogo = awayLogo,
                        route = route,
                    )
                }

                // 6) التشكيل قبل ساعة.
                if (minutesToStart in 16L..60L && fixture.lineupsAvailable) {
                    out += IslandAlert(
                        id = "${matchId}_lineup",
                        kind = IslandKind.LINEUP,
                        priority = 6,
                        title = "التشكيل نزل · $home × $away",
                        detail = timeText(fixture, zone)?.let { "الانطلاق $it" },
                        icon = "📋",
                        button = "شوف التشكيل",
                        homeLogo = homeLogo,
                        awayLogo = awayLogo,
                        route = route,
                    )
                }

                // 7) مباريات فرقك المفضلة النهاردة.
                if (minutesToStart > 60L) {
                    val head = mutableListOf("عندك مباراة النهاردة", "$home × $away")
                    timeText(fixture, zone)?.let { head += it }
                    val extras = mutableListOf<String>()
                    fixture.channel?.let { extras += "قناة $it" }
                    fixture.commentator?.let { extras += "معلق $it" }
                    fixture.referee?.let { extras += "حكم $it" }
                    out += IslandAlert(
                        id = "${matchId}_today",
                        kind = IslandKind.FAVORITE_MATCH,
                        priority = 7,
                        title = head.joinToString(" · "),
                        detail = extras.takeIf { it.isNotEmpty() }?.joinToString(" · "),
                        icon = "⭐",
                        homeLogo = homeLogo,
                        awayLogo = awayLogo,
                        route = route,
                    )
                }
            }
        }

        // 8) الصلاة: قبل كل صلاة بعشر دقايق، وعند دخول الوقت.
        prayerAlert(prayer, now)?.let { out += it }

        // 9) الطقس: مرة واحدة في اليوم بس — أول فتح للتطبيق في اليوم.
        if (weather != null && nowMs < weatherUntil && !weatherShownOn(context, today)) {
            weatherAlert(weather)?.let { out += it }
        }

        return out.sortedBy { it.priority }
    }

    // ------------------------------------------------------------------
    // اللايف
    // ------------------------------------------------------------------

    private fun liveAlert(
        context: Context,
        fixture: IslandFixture,
        tick: LiveTick?,
        events: MatchEventsFeed?,
        matchId: String,
        nowMs: Long,
    ): IslandAlert? {
        val scoreText = scoreText(tick, fixture)
        val route = "fixture/${fixture.key}"

        // أحداث 365scores: فيها الهدف وصانعه والتبديل (داخل/خارج) بالدقيقة.
        if (events != null && events.events.isNotEmpty() &&
            (fixture.gameId == null || events.gameId == fixture.gameId || events.gameId.isBlank())
        ) {
            val minuteNow = tick?.minute ?: events.minute ?: 0
            val fresh = events.events
                .filter { it.kind == MatchEventKind.GOAL || it.kind == MatchEventKind.SUBSTITUTION }
                .filter { it.minute >= minuteNow - 5 }
                .lastOrNull { !hasSeen(context, matchId, eventKey(it)) }
            if (fresh != null) {
                markSeen(context, matchId, eventKey(fresh))
                return feedAlert(fixture, fresh, scoreText, route, nowMs)
            }
            return null
        }

        // مفيش فيد: نعرف الهدف من تغيّر النتيجة في LiveTicks، واللاعب من أهداف fixtures.json.
        val gameId = fixture.gameId?.toLongOrNull() ?: return null
        val home = tick?.homeScore
        val away = tick?.awayScore
        if (home == null || away == null) return null
        val previous = lastScore[gameId]
        lastScore[gameId] = Pair(home, away)
        if (previous == null || previous == Pair(home, away)) return null

        val homeScored = home > (previous.first ?: 0)
        val minuteNow = tick?.minute
        val goal = fixture.goals
            .filter { it.home == homeScored }
            .filter { minuteNow == null || it.minute <= minuteNow }
            .maxByOrNull { it.minute } ?: return null
        val eventId = "goal_${goal.minute}"
        if (hasSeen(context, matchId, eventId)) return null
        markSeen(context, matchId, eventId)
        return goalAlert(fixture, goal, scoreText, route, nowMs)
    }

    private fun eventKey(event: MatchEvent): String = when (event.kind) {
        MatchEventKind.GOAL -> "goal_${event.order}"
        MatchEventKind.SUBSTITUTION -> "sub_${event.order}"
        else -> "event_${event.order}"
    }

    private fun feedAlert(
        fixture: IslandFixture,
        event: MatchEvent,
        scoreText: String?,
        route: String,
        nowMs: Long,
    ): IslandAlert {
        if (event.kind == MatchEventKind.SUBSTITUTION) {
            val inside = PlayerNames.arabic(event.player) ?: arabic(event.player)
            val outside = PlayerNames.arabic(event.partner) ?: arabic(event.partner)
            return IslandAlert(
                id = "${fixture.gameId ?: fixture.key}_${eventKey(event)}",
                kind = IslandKind.SUBSTITUTION,
                priority = 1,
                title = "تبديل: خارج ${outside ?: "لاعب"} → داخل ${inside ?: "لاعب"} (د ${event.minuteLabel})",
                detail = "${fixture.homeName} × ${fixture.awayName}",
                icon = "🔁",
                score = scoreText,
                homeLogo = fixture.logoOf(true),
                awayLogo = fixture.logoOf(false),
                player = inside,
                partner = outside,
                playerPhoto = photoOf(fixture, event.player),
                partnerPhoto = photoOf(fixture, event.partner),
                route = route,
                holdUntil = nowMs + LIVE_HOLD_MS,
            )
        }
        val scorer = PlayerNames.arabic(event.player) ?: arabic(event.player)
        val assist = PlayerNames.arabic(event.partner) ?: arabic(event.partner)
        val teamName = if (event.side == MatchEventSide.HOME) fixture.homeName else fixture.awayName
        return IslandAlert(
            id = "${fixture.gameId ?: fixture.key}_${eventKey(event)}",
            kind = IslandKind.GOAL,
            priority = 1,
            title = "هدف! ⚽ ${scorer ?: "لاعب"} (د ${event.minuteLabel})",
            detail = listOfNotNull(teamName, assist?.let { "صناعة: $it" }).joinToString(" · "),
            icon = "⚽",
            score = scoreText,
            homeLogo = fixture.logoOf(true),
            awayLogo = fixture.logoOf(false),
            player = scorer,
            partner = assist,
            playerPhoto = photoOf(fixture, event.player),
            partnerPhoto = photoOf(fixture, event.partner),
            route = route,
            holdUntil = nowMs + LIVE_HOLD_MS,
        )
    }

    private fun goalAlert(
        fixture: IslandFixture,
        goal: IslandGoal,
        scoreText: String?,
        route: String,
        nowMs: Long,
    ): IslandAlert {
        val scorer = arabic(goal.playerAr) ?: PlayerNames.arabic(goal.player) ?: arabic(goal.player)
        val assist = arabic(goal.assistAr) ?: PlayerNames.arabic(goal.assist) ?: arabic(goal.assist)
        val teamName = if (goal.home) fixture.homeName else fixture.awayName
        return IslandAlert(
            id = "${fixture.gameId ?: fixture.key}_goal_${goal.minute}",
            kind = IslandKind.GOAL,
            priority = 1,
            title = "هدف! ⚽ ${scorer ?: "لاعب"} (د ${goal.minute})",
            detail = listOfNotNull(teamName, assist?.let { "صناعة: $it" }).joinToString(" · "),
            icon = "⚽",
            score = scoreText,
            homeLogo = fixture.logoOf(true),
            awayLogo = fixture.logoOf(false),
            player = scorer,
            partner = assist,
            playerPhoto = goal.image ?: photoOf(fixture, goal.player),
            partnerPhoto = photoOf(fixture, goal.assist),
            route = route,
            holdUntil = nowMs + LIVE_HOLD_MS,
        )
    }

    /** صورة لاعب من أهداف fixtures.json لو الاسم متطابق. */
    private fun photoOf(fixture: IslandFixture, player: String?): String? {
        val wanted = player?.trim().orEmpty()
        if (wanted.isEmpty()) return null
        val needle = wanted.lowercase(Locale.ROOT)
        return fixture.goals.firstOrNull { goal ->
            val name = goal.player?.trim()?.lowercase(Locale.ROOT).orEmpty()
            name.isNotEmpty() && (name == needle || name.contains(needle) || needle.contains(name))
        }?.image
    }

    // ------------------------------------------------------------------
    // الصلاة والطقس
    // ------------------------------------------------------------------

    private fun prayerAlert(prayer: PrayerTimes?, now: LocalDateTime): IslandAlert? {
        val times = prayer?.times?.filterKeys { it != SUNRISE }.orEmpty()
        if (times.isEmpty()) return null
        val sorted = times.entries.sortedBy { it.value }
        val nowTime = now.toLocalTime()
        val next = sorted.firstOrNull { it.value.isAfter(nowTime) } ?: sorted.first()
        if (!SaqoulaSettings.state.prayerEnabled(next.key)) return null
        val seconds = forwardSeconds(nowTime, next.value)
        val minutes = ceil(seconds / 60.0).toLong()
        return when {
            seconds <= 90L -> IslandAlert(
                id = "prayer_${next.key}_now",
                kind = IslandKind.PRAYER,
                priority = 8,
                title = "حان وقت ${next.key} الآن",
                detail = "الأذان · ${next.value.format(clock)}",
                icon = "🕌",
                route = "athkar",
            )
            minutes in 1L..10L -> IslandAlert(
                id = "prayer_${next.key}_soon",
                kind = IslandKind.PRAYER,
                priority = 8,
                title = "${next.key} بعد $minutes دقايق",
                detail = "الأذان · ${next.value.format(clock)}",
                icon = "🕌",
                route = "athkar",
            )
            else -> null
        }
    }

    private fun weatherAlert(weather: Weather): IslandAlert? {
        val city = weather.city
            .substringBefore("،")
            .substringBefore(",")
            .trim()
            .ifBlank { "سقولة" }
        val day = weather.forecast.firstOrNull()
        val title = buildString {
            append("$city النهاردة · ${weather.now.tempC}°")
            if (day != null) append(" · الكبرى ${day.high}° · الصغرى ${day.low}°")
        }
        return IslandAlert(
            id = "weather",
            kind = IslandKind.WEATHER,
            priority = 9,
            title = title,
            detail = weather.now.condition,
            icon = "🌤",
            route = "weather",
        )
    }

    // ------------------------------------------------------------------
    // أدوات
    // ------------------------------------------------------------------

    private fun tickOf(ticks: Map<Long, LiveTick>, fixture: IslandFixture): LiveTick? {
        val id = fixture.gameId?.toLongOrNull()
        if (id != null) ticks[id]?.let { return it }
        return findTick(
            ticks = ticks,
            gameId = fixture.gameId,
            kickoff = fixture.kickoffRaw,
            homeNames = listOf(fixture.home, fixture.homeAr),
            awayNames = listOf(fixture.away, fixture.awayAr),
        )
    }

    private fun isHalftime(tick: LiveTick): Boolean {
        val text = tick.statusText?.lowercase(Locale.ROOT).orEmpty()
        return text.contains("half")
    }

    private fun isFinished(fixture: IslandFixture): Boolean {
        val status = fixture.status.lowercase(Locale.ROOT)
        return status == "finished" || status == "ft" || status == "ended" || status == "after"
    }

    private fun scoreText(tick: LiveTick?, fixture: IslandFixture): String? {
        val home = tick?.homeScore ?: fixture.homeScore
        val away = tick?.awayScore ?: fixture.awayScore
        return if (home != null && away != null) "$home - $away" else null
    }

    private fun timeText(fixture: IslandFixture, zone: ZoneId): String? =
        fixture.kickoff?.atZoneSameInstant(zone)?.toLocalTime()?.format(clock)

    private fun isTeam(known: String, candidate: String?): Boolean {
        if (candidate.isNullOrBlank()) return false
        if (FavoritesRepository.sameTeam(known, candidate)) return true
        val arabic = ClubDirectory.arabicFor(candidate) ?: return false
        return FavoritesRepository.sameTeam(known, arabic)
    }

    // 0.90.9: مطابقة المفضلة بدقة — «الأهلي» المقصود بيه الأهلي المصري مش أهلي جدة.
    private fun compactTeam(raw: String?): String = raw.orEmpty().trim().lowercase(Locale.ROOT)
        .replace(Regex("[\\u064B-\\u0652\\u0670\\u0640]"), "")
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
        .replace('ى', 'ي').replace('ة', 'ه')
        .replace(Regex("[\\s\\p{P}\\p{S}]+"), "")

    private fun isEgyptianAhly(raw: String?): Boolean =
        compactTeam(raw) in setOf("الاهلي", "اهلي", "alahly", "ahly", "alahlysc")

    private val saudiAhly = setOf(
        "alahli", "alahlijeddah", "alahlisaudi", "alahlysaudi",
        "الاهليالسعودي", "اهليجدة",
    )

    private val saudiCompetitionWords = listOf("السعودي", "روشن", "saudi", "roshn", "كأسالملك")

    private fun favoriteInFixture(favorite: String, fixture: IslandFixture): Boolean {
        val ahly = isEgyptianAhly(favorite)
        val competition = compactTeam(fixture.competition)
        if (ahly && saudiCompetitionWords.any { competition.contains(compactTeam(it)) }) return false
        fun matches(candidate: String?): Boolean {
            if (candidate.isNullOrBlank()) return false
            if (ahly) {
                val c = compactTeam(candidate)
                if (c in saudiAhly) return false
                if (c in setOf("alahly", "ahly", "alahlysc")) return true
            }
            return isTeam(favorite, candidate)
        }
        return matches(fixture.home) || matches(fixture.away) ||
            matches(fixture.homeAr) || matches(fixture.awayAr)
    }

    private fun arabic(value: String?): String? {
        val text = value?.trim().orEmpty()
        if (text.isEmpty() || text == "0") return null
        return text
    }

    private fun forwardSeconds(from: LocalTime, to: LocalTime): Long {
        var seconds = java.time.Duration.between(from, to).seconds
        if (seconds < 0L) seconds += 24L * 60L * 60L
        return seconds
    }

    // ------------------------------------------------------------------
    // التكرار: island_seen_<matchId>_<eventId>
    // ------------------------------------------------------------------

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** 0.90.15: الطقس بيظهر مرة واحدة في اليوم — بنحفظ تاريخ آخر ظهور. */
    fun weatherShownOn(context: Context, date: LocalDate): Boolean =
        prefs(context).getString(KEY_WEATHER_DAY, null) == date.toString()

    fun markWeatherShown(context: Context, date: LocalDate) {
        prefs(context).edit().putString(KEY_WEATHER_DAY, date.toString()).apply()
    }

    private fun hasSeen(context: Context, matchId: String, eventId: String): Boolean =
        prefs(context).getBoolean(KEY_PREFIX + matchId + "_" + eventId, false)

    private fun markSeen(context: Context, matchId: String, eventId: String) {
        val store = prefs(context)
        store.edit().putBoolean(KEY_PREFIX + matchId + "_" + eventId, true).apply()
        val seen = store.all.keys.filter { it.startsWith(KEY_PREFIX) }
        if (seen.size > SEEN_LIMIT) {
            val editor = store.edit()
            seen.take(seen.size - SEEN_KEEP).forEach { editor.remove(it) }
            editor.apply()
        }
    }
}
