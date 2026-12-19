package com.saqoula.tv.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil

/**
 * 0.90.24: «الجزيرة الديناميكية» — قلب المحرك النقي (بدون Android/Compose) عشان
 * يبقى قابل للاختبار على الـJVM بالكامل. [IslandEngine] هو الغلاف اللي بيوصّل
 * الـContext والـSharedPreferences والمفضلة والترجمة.
 *
 * كل الحالات: هدف/تبديل لايف (بصورة اللاعب واسمه والاسيست)، نتيجة حية بالدقيقة،
 * انتهاء الشوط، نهاية المباراة، بداية، قبل 15 دقيقة، التشكيل، مباراة النهاردة
 * للمفضلة بس، الصلاة، والطقس مرة واحدة في اليوم.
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
    val homeLogo: String? = null,
    val awayLogo: String? = null,
) {
    val key: String get() = IslandCore.key(home, away)

    val kickoff: OffsetDateTime?
        get() = kickoffRaw?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() }

    val homeName: String get() = homeAr?.trim()?.takeIf { it.isNotEmpty() } ?: home
    val awayName: String get() = awayAr?.trim()?.takeIf { it.isNotEmpty() } ?: away

    fun logoOf(teamHome: Boolean): String? = if (teamHome) homeLogo else awayLogo
}

enum class IslandKind {
    GOAL,
    SUBSTITUTION,
    LIVE,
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
    val route: String? = null,
    val holdUntil: Long = 0L,
) {
    val tall: Boolean
        get() = kind == IslandKind.GOAL ||
            kind == IslandKind.SUBSTITUTION ||
            kind == IslandKind.FAVORITE_MATCH
}

/** تخزين «شافه قبل كده» — SharedPreferences في التطبيق، وخريطة في الاختبارات. */
interface IslandStore {
    fun hasSeen(matchId: String, eventId: String): Boolean
    fun markSeen(matchId: String, eventId: String)
    fun weatherShownOn(date: LocalDate): Boolean
    fun markWeatherShown(date: LocalDate)
}

class MemoryIslandStore : IslandStore {
    private val seen = mutableSetOf<String>()
    private var weatherDay: String? = null
    override fun hasSeen(matchId: String, eventId: String): Boolean =
        (matchId + "_" + eventId) in seen
    override fun markSeen(matchId: String, eventId: String) {
        seen += matchId + "_" + eventId
    }
    override fun weatherShownOn(date: LocalDate): Boolean = weatherDay == date.toString()
    override fun markWeatherShown(date: LocalDate) { weatherDay = date.toString() }
}

object IslandCore {

    const val LIVE_HOLD_MS = 45_000L
    const val WEATHER_WINDOW_MS = 45_000L
    private const val SUNRISE = "الشروق"
    private val clock = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

    fun key(home: String, away: String): String =
        home.trim().lowercase(Locale.ROOT) + "|" + away.trim().lowercase(Locale.ROOT)

    /** مطابقة أسماء الفرق بنفس منطق المفضلة (بدون أي اعتماد على Android). */
    fun sameTeam(left: String, right: String): Boolean {
        val a = normalizeTeam(left)
        return a.isNotBlank() && a == normalizeTeam(right)
    }

    private fun normalizeTeam(raw: String): String = raw.trim()
        .split(' ')
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .lowercase(Locale.ROOT)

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

    fun favoriteInFixture(favorite: String, fixture: IslandFixture): Boolean =
        favoriteInNames(
            favorite, fixture.home, fixture.away, fixture.homeAr, fixture.awayAr,
            fixture.competition,
        )

    /** 0.90.29: نفس مطابقة المفضلة بس على أسماء جاهزة — بتستخدمها LiveTicks كمان. */
    fun favoriteInNames(
        favorite: String,
        home: String?,
        away: String?,
        homeAr: String?,
        awayAr: String?,
        competition: String?,
    ): Boolean {
        val ahly = isEgyptianAhly(favorite)
        val comp = compactTeam(competition)
        if (ahly && saudiCompetitionWords.any { comp.contains(compactTeam(it)) }) return false
        fun matches(candidate: String?): Boolean {
            if (candidate.isNullOrBlank()) return false
            if (ahly) {
                val c = compactTeam(candidate)
                if (c in saudiAhly) return false
                if (c in setOf("alahly", "ahly", "alahlysc")) return true
            }
            return sameTeam(favorite, candidate)
        }
        return matches(home) || matches(away) || matches(homeAr) || matches(awayAr)
    }

    /** الـgameId بتاع أوضح مباراة لايف (مفضلة الأول) لجلب أحداثها. */
    fun liveGameId(
        fixtures: List<IslandFixture>,
        ticks: List<LiveTick>,
        favorites: List<String>,
    ): String? {
        val live = ticks.filter { it.isLive }
        if (live.isEmpty()) return null
        val favoriteLive = live.firstOrNull { tick ->
            fixtures.any { fixture ->
                fixture.gameId == tick.gameId.toString() &&
                    favorites.any { team -> favoriteInFixture(team, fixture) }
            }
        }
        return (favoriteLive ?: live.first()).gameId.toString()
    }

    /** 0.90.29: gameId لمباراة لايف لفريق مفضل بس (الجزيرة ما بتعرضش غير المفضلة). */
    fun favoriteLiveGameId(
        fixtures: List<IslandFixture>,
        ticks: List<LiveTick>,
        favorites: List<String>,
    ): String? {
        val live = ticks.filter { it.isLive }
        if (live.isEmpty()) return null
        val hit = live.firstOrNull { tick ->
            fixtures.any { fixture ->
                fixture.gameId == tick.gameId.toString() &&
                    favorites.any { team -> favoriteInFixture(team, fixture) }
            } || favorites.any { team ->
                favoriteInNames(team, tick.homeName, tick.awayName, null, null, null)
            }
        }
        return hit?.gameId?.toString()
    }

    fun alerts(
        now: LocalDateTime,
        nowMs: Long,
        fixtures: List<IslandFixture>,
        ticks: List<LiveTick>,
        prayer: PrayerTimes?,
        weather: Weather?,
        events: MatchEventsFeed?,
        weatherUntil: Long,
        favorites: List<String>,
        store: IslandStore,
        scoreMemory: MutableMap<Long, Pair<Int?, Int?>>,
        arabicName: (String?) -> String? = { raw -> raw?.trim()?.takeIf { it.isNotEmpty() } },
        prayerEnabled: (String) -> Boolean = { true },
        liveHoldMs: Long = LIVE_HOLD_MS,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<IslandAlert> {
        val out = mutableListOf<IslandAlert>()
        val today = now.toLocalDate()
        val tickMap = ticks.associateBy { it.gameId }

        val todayFixtures = fixtures.filter { fixture ->
            val start = fixture.kickoff ?: return@filter false
            start.atZoneSameInstant(zone).toLocalDate() == today
        }
        // التنبيهات والجزيرة للمفضلة بس — أي فريق تاني ما يطلعش إشعار.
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
            val justStarted = startMs != null && nowMs >= startMs && nowMs - startMs <= 3 * 60_000L

            // 1) لايف: هدف أو تبديل — بيظهر فورًا وبيفضل نفس مدة إعدادات الجزيرة (3–5 ثواني).
            if (live || halftime) {
                liveAlert(store, scoreMemory, fixture, tick, events, matchId, nowMs, arabicName, liveHoldMs)?.let { out += it }
            }

            // 1.5) نتيجة حية + الدقيقة الحمراء طول ما المباراة شغالة (ومش بين الشوطين).
            if (live && !halftime && !finished && !justStarted) {
                val minuteText = liveMinuteText(tick, events)
                val title = buildString {
                    append("مباشر · ").append(home)
                    if (scoreText != null) append(" ").append(scoreText).append(" ") else append(" × ")
                    append(away)
                    if (minuteText != null) append(" · ").append(minuteText)
                }
                out += IslandAlert(
                    id = "${matchId}_live",
                    kind = IslandKind.LIVE,
                    priority = 2,
                    title = title,
                    icon = "🔴",
                    score = scoreText,
                    homeLogo = homeLogo,
                    awayLogo = awayLogo,
                    route = route,
                )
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

            // 3) نهاية المباراة — أول 8 ساعات بس بعد الانطلاق.
            if (finished && startMs != null && nowMs - startMs <= 8 * 60 * 60_000L) {
                val title = if (scoreText != null) {
                    "انتهت · $home $scoreText $away"
                } else {
                    "انتهت · $home × $away"
                }
                out += IslandAlert(
                    id = "${matchId}_ft",
                    kind = IslandKind.FULL_TIME,
                    priority = 3,
                    title = title,
                    icon = "🏁",
                    score = scoreText,
                    homeLogo = homeLogo,
                    awayLogo = awayLogo,
                    route = route,
                )
            }

            // 4) بداية المباراة — أول 3 دقايق بس (مش طول الماتش).
            if (!halftime && !finished && justStarted) {
                val minuteText = if (live) liveMinuteText(tick, events) else null
                out += IslandAlert(
                    id = "${matchId}_kickoff",
                    kind = IslandKind.KICKOFF,
                    priority = 4,
                    title = "بدأت الآن: $home × $away" +
                        (fixture.channel?.let { " · $it" }.orEmpty()) +
                        (minuteText?.let { " · $it" }.orEmpty()),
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
        prayerAlert(prayer, now, prayerEnabled)?.let { out += it }

        // 9) الطقس: مرة واحدة في اليوم بس.
        if (weather != null && nowMs < weatherUntil && !store.weatherShownOn(today)) {
            weatherAlert(weather)?.let { out += it }
        }

        return out
            .distinctBy { it.id }
            .sortedWith(compareBy({ it.priority }, { it.id }))
    }

    // ------------------------------------------------------------------
    // اللايف
    // ------------------------------------------------------------------

    private fun liveAlert(
        store: IslandStore,
        scoreMemory: MutableMap<Long, Pair<Int?, Int?>>,
        fixture: IslandFixture,
        tick: LiveTick?,
        events: MatchEventsFeed?,
        matchId: String,
        nowMs: Long,
        arabicName: (String?) -> String?,
        liveHoldMs: Long,
    ): IslandAlert? {
        val scoreText = scoreText(tick, fixture)
        val route = "fixture/${fixture.key}"

        // أحداث 365scores: فيها الهدف وصانعه والتبديل (داخل/خارج) بالدقيقة + صورة اللاعبين.
        if (events != null && events.events.isNotEmpty() &&
            (fixture.gameId == null || events.gameId == fixture.gameId || events.gameId.isBlank())
        ) {
            val minuteNow = tick?.minute ?: events.minute ?: 0
            val fresh = events.events
                .filter { it.kind == MatchEventKind.GOAL || it.kind == MatchEventKind.SUBSTITUTION }
                .filter { it.minute >= minuteNow - 5 }
                .lastOrNull { !store.hasSeen(matchId, eventKey(it)) }
            if (fresh != null) {
                store.markSeen(matchId, eventKey(fresh))
                return feedAlert(fixture, fresh, scoreText, route, nowMs, arabicName, liveHoldMs)
            }
            return null
        }

        // مفيش فيد: نعرف الهدف من تغيّر النتيجة في LiveTicks، واللاعب من أهداف fixtures.json.
        val gameId = fixture.gameId?.toLongOrNull() ?: return null
        val home = tick?.homeScore
        val away = tick?.awayScore
        if (home == null || away == null) return null
        val previous = scoreMemory[gameId]
        scoreMemory[gameId] = Pair(home, away)
        if (previous == null || previous == Pair(home, away)) return null

        val homeScored = home > (previous.first ?: 0)
        val minuteNow = tick?.minute
        val goal = fixture.goals
            .filter { it.home == homeScored }
            .filter { minuteNow == null || it.minute <= minuteNow }
            .maxByOrNull { it.minute } ?: return null
        val eventId = "goal_${goal.minute}"
        if (store.hasSeen(matchId, eventId)) return null
        store.markSeen(matchId, eventId)
        return goalAlert(fixture, goal, scoreText, route, nowMs, arabicName, liveHoldMs)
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
        arabicName: (String?) -> String?,
        liveHoldMs: Long,
    ): IslandAlert {
        if (event.kind == MatchEventKind.SUBSTITUTION) {
            val inside = arabicName(event.player) ?: arabic(event.player)
            val outside = arabicName(event.partner) ?: arabic(event.partner)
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
                playerPhoto = event.playerPhoto ?: photoOf(fixture, event.player),
                partnerPhoto = event.partnerPhoto ?: photoOf(fixture, event.partner),
                route = route,
                holdUntil = nowMs + liveHoldMs,
            )
        }
        val scorer = arabicName(event.player) ?: arabic(event.player)
        val assist = arabicName(event.partner) ?: arabic(event.partner)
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
            playerPhoto = event.playerPhoto ?: photoOf(fixture, event.player),
            partnerPhoto = event.partnerPhoto ?: photoOf(fixture, event.partner),
            route = route,
            holdUntil = nowMs + liveHoldMs,
        )
    }

    private fun goalAlert(
        fixture: IslandFixture,
        goal: IslandGoal,
        scoreText: String?,
        route: String,
        nowMs: Long,
        arabicName: (String?) -> String?,
        liveHoldMs: Long,
    ): IslandAlert {
        val scorer = arabic(goal.playerAr) ?: arabicName(goal.player) ?: arabic(goal.player)
        val assist = arabic(goal.assistAr) ?: arabicName(goal.assist) ?: arabic(goal.assist)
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
            holdUntil = nowMs + liveHoldMs,
        )
    }

    /** صورة لاعب من أهداف fixtures.json لو الاسم متطابق (بالإنجليزي أو العربي). */
    private fun photoOf(fixture: IslandFixture, player: String?): String? {
        val wanted = player?.trim().orEmpty()
        if (wanted.isEmpty()) return null
        val needle = wanted.lowercase(Locale.ROOT)
        return fixture.goals.firstOrNull { goal ->
            val names = listOfNotNull(goal.player, goal.playerAr)
                .map { it.trim().lowercase(Locale.ROOT) }
                .filter { it.isNotEmpty() }
            names.any { name -> name == needle || name.contains(needle) || needle.contains(name) }
        }?.image
    }

    // ------------------------------------------------------------------
    // الصلاة والطقس
    // ------------------------------------------------------------------

    private fun prayerAlert(
        prayer: PrayerTimes?,
        now: LocalDateTime,
        prayerEnabled: (String) -> Boolean,
    ): IslandAlert? {
        val times = prayer?.times?.filterKeys { it != SUNRISE }.orEmpty()
        if (times.isEmpty()) return null
        val sorted = times.entries.sortedBy { it.value }
        val nowTime = now.toLocalTime()
        val next = sorted.firstOrNull { it.value.isAfter(nowTime) } ?: sorted.first()
        if (!prayerEnabled(next.key)) return null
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
        // 0.90.28: «2nd Half» مش بين الشوطين — بس النصوص اللي معناها استراحة.
        val text = tick.statusText?.lowercase(Locale.ROOT).orEmpty().trim()
        if (text.isEmpty()) return false
        if (text == "ht" || text == "halftime" || text == "half time" || text == "half-time") return true
        if (text.contains("halftime") || text.contains("half time") || text.contains("half-time")) return true
        return text.contains("بين الشوطين") || text.contains("استراحة")
    }

    private fun isFinished(fixture: IslandFixture): Boolean {
        val status = fixture.status.lowercase(Locale.ROOT)
        return status == "finished" || status == "ft" || status == "ended" ||
            status == "after" || status == "match finished"
    }

    private fun scoreText(tick: LiveTick?, fixture: IslandFixture): String? {
        val home = tick?.homeScore ?: fixture.homeScore
        val away = tick?.awayScore ?: fixture.awayScore
        return if (home != null && away != null) "$home - $away" else null
    }

    private fun liveMinuteText(tick: LiveTick?, events: MatchEventsFeed?): String? {
        val minute = tick?.minute ?: events?.minute ?: return null
        val added = tick?.addedTime ?: 0
        return if (added > 0) "د $minute+$added" else "د $minute"
    }

    private fun timeText(fixture: IslandFixture, zone: ZoneId): String? =
        fixture.kickoff?.atZoneSameInstant(zone)?.toLocalTime()?.format(clock)

    /**
     * 0.90.53: يقسّم عنوان التنبيه لـ(النص، الدقيقة) عشان الدقيقة تترسم حمرا لوحدها
     * زي «هدف! ⚽ كيليان مبابي» + «د 67».
     */
    fun splitTitleMinute(title: String): Pair<String, String?> {
        val trimmed = title.trim()
        val open = trimmed.lastIndexOf('(')
        val close = trimmed.lastIndexOf(')')
        if (open > 0 && close == trimmed.lastIndex && close > open) {
            val inside = trimmed.substring(open + 1, close).trim()
            if (inside.startsWith("د") && inside.length <= 12) {
                val head = trimmed.substring(0, open).trimEnd()
                if (head.isNotEmpty()) return head to inside
            }
        }
        return trimmed to null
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

}

/**
 * 0.90.24: مخرج الجزيرة (ظهور/اختفاء/تقليب/فوكس/أولوية اللايف) — نقي وقابل للاختبار.
 * كل تنبيه بيظهر مرة واحدة مدة dwell، ولو فيه تنبيهات تانية بيلف عليهم، وبعد ما
 * يخلصوا الجزيرة تختفي. الحدث اللايف (أولوية 1 وله holdUntil) بيقاطع فورًا ويفضل
 * لمدة holdUntil حتى لو disappeared من قايمة المحرك.
 */
class IslandPresenter {
    var current: IslandAlert? = null
        private set
    var visible: Boolean = false
        private set
    var shownAt: Long = 0L
        private set
    private var focused = false
    private val shownIds = mutableSetOf<String>()
    private var lastIds: List<String> = emptyList()
    private var lastAlerts: Map<String, IslandAlert> = emptyMap()

    fun onFocus(focused: Boolean) {
        this.focused = focused
        if (focused && current != null) visible = true
    }

    fun update(alerts: List<IslandAlert>, nowMs: Long, dwellMs: Long) {
        val ordered = alerts.distinctBy { it.id }
            .sortedWith(compareBy({ it.priority }, { it.id }))
        val ids = ordered.map { it.id }
        lastAlerts = ordered.associateBy { it.id }

        // تنبيه لايف لسه في مدته: يفضل ظاهر لحد holdUntil حتى لو المحرك ما رجعوش تاني.
        val held = current
        if (held != null && held.holdUntil > nowMs) {
            val fresh = ordered.firstOrNull { it.id == held.id }
            if (fresh != null) current = fresh
            if (focused) {
                visible = true
                return
            }
            // حدث لايف جديد أعلى أولوية يقاطع فورًا.
            val urgent = ordered.firstOrNull {
                it.holdUntil > nowMs && it.priority == 1 && it.id != held.id && it.id !in shownIds
            }
            if (urgent != null) {
                show(urgent, nowMs)
                return
            }
            visible = true
            return
        }

        if (ids != lastIds) {
            shownIds.retainAll(ids.toSet())
            lastIds = ids
        }
        if (ordered.isEmpty()) {
            current = null
            visible = false
            shownIds.clear()
            lastIds = emptyList()
            return
        }

        val cur = current
        if (cur != null && focused) {
            val fresh = ordered.firstOrNull { it.id == cur.id }
            if (fresh != null) {
                current = fresh
                visible = true
                return
            }
        }

        // حدث لايف جديد بيقاطع أي حاجة معروضة.
        val urgent = ordered.firstOrNull {
            it.holdUntil > nowMs && it.priority == 1 && it.id != cur?.id && it.id !in shownIds
        }
        if (urgent != null) {
            show(urgent, nowMs)
            return
        }

        if (cur != null && visible) {
            val fresh = ordered.firstOrNull { it.id == cur.id }
            if (fresh == null) {
                current = null
                visible = false
            } else {
                current = fresh
                if (nowMs - shownAt < dwellMs) return
                visible = false
            }
        }

        val next = ordered.firstOrNull {
            it.id !in shownIds && (it.holdUntil == 0L || it.holdUntil > nowMs)
        }
        if (next != null) {
            show(next, nowMs)
            return
        }

        // 0.90.28: مفيش جديد — بعد ما مدة العرض تخلص الجزيرة تختفي والتنبيه يتفضّى.
        if (!visible) {
            current = null
        }
    }

    private fun show(alert: IslandAlert, nowMs: Long) {
        current = alert
        visible = true
        shownAt = nowMs
        shownIds += alert.id
    }
}
