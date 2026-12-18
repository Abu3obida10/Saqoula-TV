#!/usr/bin/env python3
"""0.90.29: التيك اللحظي — المفضلة كل 2 ثانية، العادية كل 10 ثواني، وقف في الخلفية."""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]


def read(rel):
    p = ROOT / rel
    return p.read_text(encoding="utf-8")


def rep(text, old, new, label, count=1):
    n = text.count(old)
    if n != count:
        raise SystemExit(f"ANCHOR FAIL [{label}]: expected {count}, found {n}")
    return text.replace(old, new, count)


changed = {}

# ---------------- LiveTicks.kt ----------------
p = "app/src/main/java/com/saqoula/tv/data/LiveTicks.kt"
t = read(p)
t = rep(t,
    "import android.content.Context\nimport com.saqoula.tv.net.NetGate\n",
    "import android.content.BroadcastReceiver\nimport android.content.Context\nimport android.content.Intent\nimport android.content.IntentFilter\nimport android.os.Build\nimport android.os.PowerManager\nimport com.saqoula.tv.net.NetGate\n",
    "LiveTicks imports")
t = rep(t,
    " *  2) «التيك اللحظي»: قراءة من 365scores كل **20 ثانية** وقت وجود مباراة في\n",
    " *  2) «التيك اللحظي»: قراءة من 365scores كل **2 ثانية** لمباراة مفضلة و**10 ثواني**\n *     للمباريات العادية وقت وجود مباراة في\n",
    "LiveTicks doc")
t = rep(t,
    "    /** كل قد إيه بنقرا وقت وجود مباراة في النافذة. */\n    const val TICK_INTERVAL_MS = 20_000L\n",
    "    /** 0.90.29: كل قد إيه بنقرا وقت وجود مباراة مفضلة في النافذة (1–3 ثواني). */\n    const val FAVORITE_INTERVAL_MS = 2_000L\n\n    /** 0.90.29: كل قد إيه بنقرا وقت وجود مباراة عادية في النافذة. */\n    const val NORMAL_INTERVAL_MS = 10_000L\n\n    /** اسم قديم للتوافق — القراءة العادية بقت 10 ثواني. */\n    const val TICK_INTERVAL_MS = NORMAL_INTERVAL_MS\n",
    "LiveTicks interval consts")
t = rep(t,
    "    /** تيك أقدم من كده بيتشال من الذاكرة والقرص (مش مفيد لأي شاشة). */\n    private const val KEEP_STALE_MS = 3 * 60 * 60_000L\n",
    "    /** تيك أقدم من كده بيتشال من الذاكرة والقرص (مش مفيد لأي شاشة). */\n    private const val KEEP_STALE_MS = 3 * 60 * 60_000L\n\n    /** 0.90.29: أقل مدة بين كتابتين للكاش على القرص (القراءة بقت كل 2 ثانية). */\n    private const val CACHE_SAVE_MIN_MS = 60_000L\n",
    "LiveTicks cache const")
t = rep(t,
    "    private var schedule: List<ScheduleSlot> = emptyList()\n    private var scheduleAt = 0L\n",
    "    private var schedule: List<ScheduleSlot> = emptyList()\n    private var scheduleAt = 0L\n    private var scheduleFavorites: List<String> = emptyList()\n\n    /** 0.90.29: التطبيق في المقدمة ولا لأ (MainActivity بتحدّثها في onStart/onStop). */\n    private val _foreground = MutableStateFlow(true)\n    val foreground: StateFlow<Boolean> = _foreground\n\n    /** 0.90.29: شاشة الجهاز شغالة ولا مقفولة. */\n    @Volatile\n    private var screenOn = true\n\n    private var screenReceiver: BroadcastReceiver? = null\n    private var lastCacheSaveAt = 0L\n",
    "LiveTicks state")
t = rep(t,
    "    @Volatile\n    var lastSuccessAt: Long = 0L\n        private set\n",
    "    @Volatile\n    var lastSuccessAt: Long = 0L\n        private set\n\n    /**\n     * 0.90.29: آخر وقت اتأكد فيه التيك من المصدر. بيتحدّث كل قراءة ناجحة حتى لو\n     * البيانات نفسها ما اتغيرتش: مفيش إعادة رسم للشاشة والساعة الحية ماشية.\n     */\n    fun confirmedAt(tick: LiveTick): Long = maxOf(tick.fetchedAt, lastSuccessAt)\n",
    "LiveTicks confirmedAt")
t = rep(t,
    "    fun start(context: Context) {\n        DataCache.attach(context)\n        synchronized(lock) {\n            if (started) return\n            started = true\n            scope.launch {\n                loadCache()\n                loop()\n            }\n        }\n    }\n",
    "    fun start(context: Context) {\n        DataCache.attach(context)\n        synchronized(lock) {\n            if (started) return\n            started = true\n            watchScreen(context.applicationContext)\n            scope.launch {\n                loadCache()\n                loop()\n            }\n        }\n    }\n\n    /** 0.90.29: MainActivity بتنده عليها في onStart/onStop — بره المقدمة مفيش قراءة. */\n    fun setForeground(value: Boolean) {\n        _foreground.value = value\n    }\n\n    private fun watchScreen(app: Context) {\n        runCatching {\n            val power = app.getSystemService(Context.POWER_SERVICE) as? PowerManager\n            screenOn = power?.isInteractive ?: true\n        }\n        if (screenReceiver != null) return\n        val receiver = object : BroadcastReceiver() {\n            override fun onReceive(context: Context?, intent: Intent?) {\n                when (intent?.action) {\n                    Intent.ACTION_SCREEN_OFF -> screenOn = false\n                    Intent.ACTION_SCREEN_ON -> screenOn = true\n                }\n            }\n        }\n        screenReceiver = receiver\n        runCatching {\n            val filter = IntentFilter().apply {\n                addAction(Intent.ACTION_SCREEN_OFF)\n                addAction(Intent.ACTION_SCREEN_ON)\n            }\n            if (Build.VERSION.SDK_INT >= 33) {\n                app.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)\n            } else {\n                app.registerReceiver(receiver, filter)\n            }\n        }\n    }\n",
    "LiveTicks start/foreground")
t = rep(t,
    "    private fun wanted(): Boolean = attached > 0\n",
    "    private fun wanted(): Boolean = attached > 0 && _foreground.value && screenOn\n",
    "LiveTicks wanted")
t = rep(t,
    "                // مفيش كارت ظاهر: بنقف ونرجع نسأل تاني بعد شوية (مفيش شبكة أصلًا).\n                delay(5_000L)\n",
    "                // مفيش كارت ظاهر أو التطبيق في الخلفية/الشاشة مقفولة: مفيش شبكة.\n                delay(500L)\n",
    "LiveTicks loop delay")
t = rep(t,
    "    private fun nextDelay(): Long {\n        if (failures < FAIL_THRESHOLD) return TICK_INTERVAL_MS\n",
    "    private fun nextDelay(): Long {\n        if (failures < FAIL_THRESHOLD) {\n            return if (favoriteWindowOpen()) FAVORITE_INTERVAL_MS else NORMAL_INTERVAL_MS\n        }\n",
    "LiveTicks nextDelay")
t = rep(t,
    "    private fun windowOpen(): Boolean {\n        val now = System.currentTimeMillis()\n        if (schedule.isEmpty()) return false\n        return schedule.any { slot ->\n            now >= slot.kickoffMs - WINDOW_BEFORE_MS && now <= slot.kickoffMs + WINDOW_AFTER_MS\n        }\n    }\n",
    "    private fun windowOpen(): Boolean {\n        val now = System.currentTimeMillis()\n        if (schedule.isEmpty()) return false\n        return schedule.any { slot ->\n            now >= slot.kickoffMs - WINDOW_BEFORE_MS && now <= slot.kickoffMs + WINDOW_AFTER_MS\n        }\n    }\n\n    /** 0.90.29: فيه مباراة مفضلة (ريال مدريد/الأهلي/مانشستر يونايتد) في النافذة؟ */\n    private fun favoriteWindowOpen(): Boolean {\n        val now = System.currentTimeMillis()\n        return schedule.any { slot ->\n            slot.favorite &&\n                now >= slot.kickoffMs - WINDOW_BEFORE_MS &&\n                now <= slot.kickoffMs + WINDOW_AFTER_MS\n        }\n    }\n",
    "LiveTicks favoriteWindow")
t = rep(t,
    "    private suspend fun refreshSchedule() {\n        val now = System.currentTimeMillis()\n        if (now - scheduleAt < SCHEDULE_TTL_MS) return\n        scheduleAt = now\n        val fixtures = runCatching { RemoteData.fixtures() }.getOrNull().orEmpty()\n        val slots = fixtures.mapNotNull { fixture ->\n            val kickoff = fixture.kickoff?.let {\n                runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull()\n            } ?: return@mapNotNull null\n            ScheduleSlot(fixture.gameId?.toLongOrNull(), kickoff)\n        }\n        schedule = if (slots.isNotEmpty()) {\n            slots\n        } else {\n            _ticks.value.values.mapNotNull { tick ->\n                tick.kickoffMs?.let { ScheduleSlot(tick.gameId, it) }\n            }\n        }\n    }\n",
    "    private suspend fun refreshSchedule() {\n        val now = System.currentTimeMillis()\n        val favorites = FavoritesRepository.teams.ifEmpty { FavoritesRepository.DEFAULT_TEAMS }\n        if (now - scheduleAt < SCHEDULE_TTL_MS && favorites == scheduleFavorites) return\n        scheduleAt = now\n        scheduleFavorites = favorites\n        val fixtures = runCatching { RemoteData.fixtures() }.getOrNull().orEmpty()\n        val slots = fixtures.mapNotNull { fixture ->\n            val kickoff = fixture.kickoff?.let {\n                runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull()\n            } ?: return@mapNotNull null\n            val favorite = favorites.any { team ->\n                IslandCore.favoriteInNames(\n                    team, fixture.home, fixture.away, fixture.homeAr, fixture.awayAr,\n                    fixture.competitionAr ?: fixture.competition,\n                )\n            }\n            ScheduleSlot(fixture.gameId?.toLongOrNull(), kickoff, favorite)\n        }\n        schedule = if (slots.isNotEmpty()) {\n            slots\n        } else {\n            _ticks.value.values.mapNotNull { tick ->\n                tick.kickoffMs?.let { kickoff ->\n                    val favorite = favorites.any { team ->\n                        IslandCore.favoriteInNames(team, tick.homeName, tick.awayName, null, null, null) ||\n                            namesMatch(team, listOf(tick.homeName, tick.awayName))\n                    }\n                    ScheduleSlot(tick.gameId, kickoff, favorite)\n                }\n            }\n        }\n    }\n",
    "LiveTicks refreshSchedule")
t = rep(t,
    "        val parsed = runCatching { parse(body) }.getOrNull() ?: return\n        if (parsed.isEmpty()) return\n        _ticks.value = parsed\n        saveCache(parsed)\n    }\n",
    "        val parsed = runCatching { parse(body) }.getOrNull() ?: return\n        if (parsed.isEmpty()) return\n        val now = System.currentTimeMillis()\n        if (sameTicks(_ticks.value, parsed)) {\n            // 0.90.29: نفس البيانات بالظبط — مفيش تحديث للحالة ومفيش إعادة رسم للشاشة.\n            if (now - lastCacheSaveAt >= CACHE_SAVE_MIN_MS) {\n                lastCacheSaveAt = now\n                saveCache(parsed)\n            }\n            return\n        }\n        _ticks.value = parsed\n        lastCacheSaveAt = now\n        saveCache(parsed)\n    }\n\n    /** 0.90.29: مقارنة التيكات من غير وقت القراءة (fetchedAt بيتغير كل قراءة). */\n    private fun sameTicks(current: Map<Long, LiveTick>, next: Map<Long, LiveTick>): Boolean {\n        if (current.size != next.size) return false\n        for ((id, tick) in next) {\n            val old = current[id] ?: return false\n            if (old.statusGroup != tick.statusGroup ||\n                old.statusText != tick.statusText ||\n                old.minute != tick.minute ||\n                old.addedTime != tick.addedTime ||\n                old.clockDisplay != tick.clockDisplay ||\n                old.homeScore != tick.homeScore ||\n                old.awayScore != tick.awayScore ||\n                old.lastEvent != tick.lastEvent ||\n                old.homeName != tick.homeName ||\n                old.awayName != tick.awayName ||\n                old.kickoffMs != tick.kickoffMs\n            ) return false\n        }\n        return true\n    }\n",
    "LiveTicks pollOnce")
t = rep(t,
    "    private class ScheduleSlot(val gameId: Long?, val kickoffMs: Long)\n",
    "    private class ScheduleSlot(val gameId: Long?, val kickoffMs: Long, val favorite: Boolean)\n",
    "LiveTicks ScheduleSlot")
t = rep(t,
    "    fun isFreshLive(nowMs: Long): Boolean =\n        isLive && nowMs - fetchedAt <= LiveTicks.LIVE_TICK_MAX_AGE_MS\n",
    "    fun isFreshLive(nowMs: Long): Boolean =\n        isLive && nowMs - LiveTicks.confirmedAt(this) <= LiveTicks.LIVE_TICK_MAX_AGE_MS\n",
    "LiveTick isFreshLive")
t = rep(t,
    "        val elapsed = ((nowMs - fetchedAt) / 1_000L).coerceAtLeast(0L)\n",
    "        val elapsed = ((nowMs - LiveTicks.confirmedAt(this)) / 1_000L).coerceAtLeast(0L)\n",
    "LiveTick clockText")
t = rep(t,
    "    if (statusGroup == 3 && nowMs - fetchedAt > LiveTicks.LIVE_TICK_MAX_AGE_MS) return null\n",
    "    if (statusGroup == 3 && nowMs - LiveTicks.confirmedAt(this) > LiveTicks.LIVE_TICK_MAX_AGE_MS) return null\n",
    "LiveTick overlay freshness")
changed[p] = t

# ---------------- IslandCore.kt ----------------
p = "app/src/main/java/com/saqoula/tv/data/IslandCore.kt"
t = read(p)
t = rep(t,
    "    fun favoriteInFixture(favorite: String, fixture: IslandFixture): Boolean {\n        val ahly = isEgyptianAhly(favorite)\n        val competition = compactTeam(fixture.competition)\n        if (ahly && saudiCompetitionWords.any { competition.contains(compactTeam(it)) }) return false\n        fun matches(candidate: String?): Boolean {\n            if (candidate.isNullOrBlank()) return false\n            if (ahly) {\n                val c = compactTeam(candidate)\n                if (c in saudiAhly) return false\n                if (c in setOf(\"alahly\", \"ahly\", \"alahlysc\")) return true\n            }\n            return sameTeam(favorite, candidate)\n        }\n        return matches(fixture.home) || matches(fixture.away) ||\n            matches(fixture.homeAr) || matches(fixture.awayAr)\n    }\n",
    "    fun favoriteInFixture(favorite: String, fixture: IslandFixture): Boolean =\n        favoriteInNames(\n            favorite, fixture.home, fixture.away, fixture.homeAr, fixture.awayAr,\n            fixture.competition,\n        )\n\n    /** 0.90.29: نفس مطابقة المفضلة بس على أسماء جاهزة — بتستخدمها LiveTicks كمان. */\n    fun favoriteInNames(\n        favorite: String,\n        home: String?,\n        away: String?,\n        homeAr: String?,\n        awayAr: String?,\n        competition: String?,\n    ): Boolean {\n        val ahly = isEgyptianAhly(favorite)\n        val comp = compactTeam(competition)\n        if (ahly && saudiCompetitionWords.any { comp.contains(compactTeam(it)) }) return false\n        fun matches(candidate: String?): Boolean {\n            if (candidate.isNullOrBlank()) return false\n            if (ahly) {\n                val c = compactTeam(candidate)\n                if (c in saudiAhly) return false\n                if (c in setOf(\"alahly\", \"ahly\", \"alahlysc\")) return true\n            }\n            return sameTeam(favorite, candidate)\n        }\n        return matches(home) || matches(away) || matches(homeAr) || matches(awayAr)\n    }\n",
    "IslandCore favoriteInNames")
t = rep(t,
    "        return (favoriteLive ?: live.first()).gameId.toString()\n    }\n",
    "        return (favoriteLive ?: live.first()).gameId.toString()\n    }\n\n    /** 0.90.29: gameId لمباراة لايف لفريق مفضل بس (الجزيرة ما بتعرضش غير المفضلة). */\n    fun favoriteLiveGameId(\n        fixtures: List<IslandFixture>,\n        ticks: List<LiveTick>,\n        favorites: List<String>,\n    ): String? {\n        val live = ticks.filter { it.isLive }\n        if (live.isEmpty()) return null\n        val hit = live.firstOrNull { tick ->\n            fixtures.any { fixture ->\n                fixture.gameId == tick.gameId.toString() &&\n                    favorites.any { team -> favoriteInFixture(team, fixture) }\n            } || favorites.any { team ->\n                favoriteInNames(team, tick.homeName, tick.awayName, null, null, null)\n            }\n        }\n        return hit?.gameId?.toString()\n    }\n",
    "IslandCore favoriteLiveGameId")
changed[p] = t

# ---------------- IslandEngine.kt ----------------
p = "app/src/main/java/com/saqoula/tv/data/IslandEngine.kt"
t = read(p)
t = rep(t,
    "    fun liveGameId(fixtures: List<IslandFixture>, ticks: List<LiveTick>): String? =\n        IslandCore.liveGameId(fixtures, ticks, FavoritesRepository.teams)\n",
    "    fun liveGameId(fixtures: List<IslandFixture>, ticks: List<LiveTick>): String? =\n        IslandCore.liveGameId(fixtures, ticks, FavoritesRepository.teams)\n\n    /** 0.90.29: قراءة أحداث المفضلة الجارية بس. */\n    fun favoriteLiveGameId(fixtures: List<IslandFixture>, ticks: List<LiveTick>): String? =\n        IslandCore.favoriteLiveGameId(fixtures, ticks, FavoritesRepository.teams)\n",
    "IslandEngine favoriteLiveGameId")
changed[p] = t

# ---------------- DynamicIsland.kt ----------------
p = "app/src/main/java/com/saqoula/tv/ui/DynamicIsland.kt"
t = read(p)
t = rep(t,
    "private const val EVENTS_REFRESH_MS = 45_000L\n",
    "/** 0.90.29: أحداث المباراة المفضلة الجارية كل 2 ثانية (المطلوب 1–3 ثواني). */\nprivate const val FAVORITE_EVENTS_REFRESH_MS = 2_000L\n",
    "DynamicIsland events const")
t = rep(t,
    "    // المخرج بيتحدّث كل ثانية عشان التقليب والاختفاء بعد dwell والحدث اللايف اللي بيفضل 45 ثانية.\n    LaunchedEffect(Unit) {\n        while (true) {\n",
    "    // المخرج بيتحدّث كل ثانية عشان التقليب والاختفاء بعد dwell والحدث اللايف اللي بيفضل 45 ثانية.\n    // 0.90.29: بيقف وهو في الخلفية.\n    val appActive by LiveTicks.foreground.collectAsState()\n    LaunchedEffect(appActive) {\n        if (!appActive) return@LaunchedEffect\n        while (true) {\n",
    "DynamicIsland presenter loop")
t = rep(t,
    "    val weather = remember { WeatherRepository.load(app) }\n    val ticks by LiveTicks.ticks.collectAsState()\n\n    LaunchedEffect(Unit) {\n        while (true) {\n            now = LocalDateTime.now()\n            delay(TICK_MS)\n        }\n    }\n\n    LaunchedEffect(Unit) {\n        fixtures = IslandFixtures.load(app)\n        while (true) {\n            delay(FIXTURES_REFRESH_MS)\n            fixtures = IslandFixtures.load(app)\n        }\n    }\n\n    LaunchedEffect(Unit) {\n        while (true) {\n            val fresh = RemoteData.prayerAt(SaqoulaSettings.state.city)\n            if (fresh != null) prayer = fresh\n            delay(PRAYER_REFRESH_MS)\n        }\n    }\n",
    "    val weather = remember { WeatherRepository.load(app) }\n    val ticks by LiveTicks.ticks.collectAsState()\n    val active by LiveTicks.foreground.collectAsState()\n\n    LaunchedEffect(active) {\n        if (!active) return@LaunchedEffect\n        while (true) {\n            now = LocalDateTime.now()\n            delay(TICK_MS)\n        }\n    }\n\n    LaunchedEffect(active) {\n        if (!active) return@LaunchedEffect\n        fixtures = IslandFixtures.load(app)\n        while (true) {\n            delay(FIXTURES_REFRESH_MS)\n            fixtures = IslandFixtures.load(app)\n        }\n    }\n\n    LaunchedEffect(active) {\n        if (!active) return@LaunchedEffect\n        while (true) {\n            val fresh = RemoteData.prayerAt(SaqoulaSettings.state.city)\n            if (fresh != null) prayer = fresh\n            delay(PRAYER_REFRESH_MS)\n        }\n    }\n",
    "DynamicIsland loops gated")
t = rep(t,
    "    // أحداث المباراة اللايف (هدف/تبديل) من نفس مصدر 365scores.\n    val liveGameId = remember(ticks, fixtures) {\n        IslandEngine.liveGameId(fixtures, ticks.values.toList())\n    }\n    LaunchedEffect(liveGameId) {\n        if (liveGameId == null) {\n            events = null\n            return@LaunchedEffect\n        }\n        while (true) {\n            events = RemoteData.matchEvents(liveGameId)\n            delay(EVENTS_REFRESH_MS)\n        }\n    }\n",
    "    // أحداث المباراة اللايف (هدف/تبديل) من نفس مصدر 365scores — للمفضلة بس كل 2 ثانية.\n    val liveGameId = remember(ticks, fixtures) {\n        IslandEngine.favoriteLiveGameId(fixtures, ticks.values.toList())\n    }\n    LaunchedEffect(liveGameId, active) {\n        if (!active || liveGameId == null) {\n            if (liveGameId == null) events = null\n            return@LaunchedEffect\n        }\n        while (true) {\n            events = RemoteData.matchEvents(liveGameId)\n            delay(FAVORITE_EVENTS_REFRESH_MS)\n        }\n    }\n",
    "DynamicIsland events loop")
changed[p] = t

# ---------------- MainActivity.kt ----------------
p = "app/src/main/java/com/saqoula/tv/MainActivity.kt"
t = read(p)
t = rep(t,
    "import androidx.compose.runtime.Composable\nimport androidx.compose.runtime.CompositionLocalProvider\n",
    "import androidx.compose.runtime.Composable\nimport androidx.compose.runtime.CompositionLocalProvider\nimport androidx.compose.runtime.collectAsState\n",
    "MainActivity import collectAsState")
t = rep(t,
    "import com.saqoula.tv.data.Fixture\nimport com.saqoula.tv.data.PrayerSettings\n",
    "import com.saqoula.tv.data.Fixture\nimport com.saqoula.tv.data.LiveTicks\nimport com.saqoula.tv.data.PrayerSettings\n",
    "MainActivity import LiveTicks")
t = rep(t,
    "    /** 0.84.0: كل رجوع للتطبيق بيعيد فحص اللانشر والصلاحية. */\n    override fun onResume() {\n",
    "    /** 0.90.29: التطبيق في المقدمة — التيك اللحظي شغال؛ بره المقدمة بيقف خالص. */\n    override fun onStart() {\n        super.onStart()\n        LiveTicks.setForeground(true)\n    }\n\n    override fun onStop() {\n        super.onStop()\n        LiveTicks.setForeground(false)\n    }\n\n    /** 0.84.0: كل رجوع للتطبيق بيعيد فحص اللانشر والصلاحية. */\n    override fun onResume() {\n",
    "MainActivity onStart/onStop")
t = rep(t,
    "    // 0.65.0: دورة تحديث البيانات (15/30/60 دقيقة) والتحديث اللحظي (كل 20/30/60 ثانية).\n    LaunchedEffect(\n        AppPrefs.state.refreshMinutes,\n        AppPrefs.state.liveEnabled,\n        AppPrefs.state.liveSeconds,\n    ) {\n        val live = AppPrefs.state.liveEnabled\n",
    "    // 0.65.0: دورة تحديث البيانات (15/30/60 دقيقة) والتحديث اللحظي (كل 20/30/60 ثانية).\n    // 0.90.29: بتقف وهي في الخلفية (توفير بطارية ونت على 1GB).\n    val appForeground by LiveTicks.foreground.collectAsState()\n    LaunchedEffect(\n        AppPrefs.state.refreshMinutes,\n        AppPrefs.state.liveEnabled,\n        AppPrefs.state.liveSeconds,\n        appForeground,\n    ) {\n        if (!appForeground) return@LaunchedEffect\n        val live = AppPrefs.state.liveEnabled\n",
    "MainActivity refresh loop gated")
changed[p] = t

# ---------------- FavoritesScreen.kt ----------------
p = "app/src/main/java/com/saqoula/tv/ui/FavoritesScreen.kt"
t = read(p)
t = rep(t,
    "import com.saqoula.tv.data.TeamStanding\n",
    "import com.saqoula.tv.data.TeamStanding\nimport com.saqoula.tv.data.findTick\nimport com.saqoula.tv.data.overlay\n",
    "FavoritesScreen tick imports")
t = rep(t,
    "import com.saqoula.tv.ui.theme.Line\nimport com.saqoula.tv.ui.theme.Muted\n",
    "import com.saqoula.tv.ui.theme.Line\nimport com.saqoula.tv.ui.theme.Live\nimport com.saqoula.tv.ui.theme.Muted\n",
    "FavoritesScreen Live import")
t = rep(t,
    "    var focused by remember { mutableStateOf(false) }\n    val shape = RoundedCornerShape(SaqoulaRadius.S)\n    val statusColor = matchStatusColor(match)\n\n    Column(\n        modifier = Modifier\n            .fillMaxWidth()\n            .focusLift(focused, cornerRadius = SaqoulaRadius.S)\n            .pressBounce()\n            .background(if (focused) CardNavyHigh else DeepNavy, shape)\n            .border(1.dp, if (focused) Gold else Line, shape)\n            .onFocusChanged { focused = it.isFocused }\n            .clickable { onOpen(match) }\n",
    "    var focused by remember { mutableStateOf(false) }\n    val shape = RoundedCornerShape(SaqoulaRadius.S)\n    // 0.90.29: نتيجة ووقت فوري من التيك اللحظي (المفضلة كل 2 ثانية).\n    val ticks = rememberLiveTicks()\n    val tick = findTick(\n        ticks,\n        null,\n        match.kickoff,\n        listOf(match.homeNameAr, match.home),\n        listOf(match.awayNameAr, match.away),\n    )\n    val liveActive = isLiveMatch(match) || tick?.isLive == true\n    val nowMs = rememberLiveSecond(liveActive)\n    val overlay = tick?.overlay(match.homeScore, match.awayScore, nowMs)\n    val scoreText = overlay?.let { o ->\n        if (o.homeScore != null && o.awayScore != null) \"${o.homeScore} - ${o.awayScore}\" else null\n    } ?: matchScoreText(match)\n    val statusText = overlay?.let { o ->\n        listOfNotNull(o.stateLabel, o.clock).joinToString(\" · \")\n    } ?: matchStatusLabel(match)\n    val liveNow = overlay?.live == true || (overlay == null && liveActive)\n    val statusColor = if (liveNow) Live else matchStatusColor(match)\n\n    Column(\n        modifier = Modifier\n            .fillMaxWidth()\n            .focusLift(focused, cornerRadius = SaqoulaRadius.S)\n            .pressBounce()\n            .background(if (focused) CardNavyHigh else DeepNavy, shape)\n            .border(1.dp, if (focused) Gold else Line, shape)\n            .onFocusChanged { focused = it.isFocused }\n            .clickable { onOpen(match) }\n",
    "FavoritesScreen card live")
t = rep(t,
    "                if (isLiveMatch(match)) PulseDot(dotSize = 8.dp)\n                Text(\n                    text = matchStatusLabel(match),\n",
    "                if (liveNow) PulseDot(dotSize = 8.dp)\n                Text(\n                    text = statusText,\n",
    "FavoritesScreen status text")
t = rep(t,
    "            Text(\n                text = matchScoreText(match),\n                color = Gold,\n                fontSize = SaqoulaType.body,\n                fontWeight = FontWeight.Bold,\n            )\n",
    "            Text(\n                text = scoreText,\n                color = Gold,\n                fontSize = SaqoulaType.body,\n                fontWeight = FontWeight.Bold,\n            )\n",
    "FavoritesScreen score text")
changed[p] = t

# ---------------- RemoteData.kt (gzip) ----------------
p = "app/src/main/java/com/saqoula/tv/net/RemoteData.kt"
t = read(p)
t = rep(t,
    "                    setRequestProperty(\"Cache-Control\", \"no-cache\")\n                    setRequestProperty(\"User-Agent\", \"SaqoulaTV\")\n                }\n                if (connection.responseCode !in 200..299) {\n                    null\n                } else {\n                    connection.inputStream.bufferedReader().use { it.readText() }\n                }\n",
    "                    setRequestProperty(\"Cache-Control\", \"no-cache\")\n                    setRequestProperty(\"User-Agent\", \"SaqoulaTV\")\n                    // 0.90.29: gzip — أحداث المباراة 125 كيلو بتبقى ~20 كيلو على جهاز 1GB.\n                    setRequestProperty(\"Accept-Encoding\", \"gzip\")\n                }\n                if (connection.responseCode !in 200..299) {\n                    null\n                } else {\n                    val encoding = connection.getHeaderField(\"Content-Encoding\").orEmpty()\n                    val stream = connection.inputStream\n                    if (encoding.contains(\"gzip\", ignoreCase = true)) {\n                        java.util.zip.GZIPInputStream(stream).bufferedReader().use { it.readText() }\n                    } else {\n                        stream.bufferedReader().use { it.readText() }\n                    }\n                }\n",
    "RemoteData gzip")
changed[p] = t

# ---------------- build.gradle.kts version bump ----------------
p = "app/build.gradle.kts"
t = read(p)
m = re.search(r"versionCode\s*=\s*(\d+)", t)
if not m:
    raise SystemExit("ANCHOR FAIL [versionCode]")
code = int(m.group(1)) + 1
t = t[:m.start(1)] + str(code) + t[m.end(1):]
m = re.search(r'versionName\s*=\s*"([^"]+)"', t)
if not m:
    raise SystemExit("ANCHOR FAIL [versionName]")
old_name = m.group(1)
parts = old_name.split(".")
parts[-1] = str(int(parts[-1]) + 1)
new_name = ".".join(parts)
t = t[:m.start(1)] + new_name + t[m.end(1):]
changed[p] = t

# اكتب كله مرة واحدة بعد ما كل الـanchors نجحت
for rel, content in changed.items():
    (ROOT / rel).write_text(content, encoding="utf-8")
    print(f"patched {rel} ({len(content)} chars)")
print(f"version {old_name} -> {new_name} (code {code})")

# امسح الملفات المؤقتة في نفس الكوميت
for tmp in ("scripts/_tmp_live2s.py", ".github/workflows/tmp-live2s.yml"):
    target = ROOT / tmp
    if target.exists():
        target.unlink()
        print(f"removed {tmp}")
