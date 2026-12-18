package com.saqoula.tv.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import com.saqoula.tv.net.NetGate
import com.saqoula.tv.net.RemoteData
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.OffsetDateTime
import java.util.Locale
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * 0.57.0 — طبقتين بيانات للمباريات، زي ما صاحب المشروع طلب:
 *
 *  1) «المركز»: fixtures.json اللي بيجمعه GitHub Actions كل نص ساعة (النتيجة،
 *     الحالة، الأهداف، القناة…). ده الأساس اللي الشاشة مبنية عليه.
 *  2) «التيك اللحظي»: قراءة من 365scores كل **2 ثانية** لمباراة مفضلة و**10 ثواني**
 *     للمباريات العادية وقت وجود مباراة في
 *     النافذة (جارية، أو بتبدأ خلال 30 دقيقة، أو خلصت من أقل من 160 دقيقة).
 *
 * التيك بيغطي النتيجة والدقيقة والحالة وقت ما يكون موجود؛ ولو القراءة فشلت أو
 * النت قطع، الكارت بيرجع للبيانات الأساسية من غير أي رسالة خطأ.
 *
 * البطارية والنت:
 *  - مفيش أي قراءة لو مفيش مباراة في النافذة: الشاشة بتفضل نايمة وتصحى كل
 *    10 دقايق بس تشوف الجدول.
 *  - بعد 3 قراءات فاشلة ورا بعض: مهلة بتزيد 60 ثانية ← 120 ← 240 ← 300 (سقف
 *    5 دقايق) لحد أول قراءة ناجحة.
 *  - الضغط (gzip) مطلوب صريح، وIf-None-Match لو المصدر رجّع ETag قبل كده.
 *  - كل قراءة بتعدّي على NetGate (3 طلبات في نفس الوقت كحد أقصى على الجهاز ده).
 *
 * آخر تيك سليم بيتحفظ على القرص (data-cache/live_ticks.json) عشان لو النت قطع
 * والشاشة اتقفلت، أول ما تفتح تلاقي آخر نتيجة معروفة مش فاضية.
 *
 * المصدر: /web/games/allscores/ (نفس اللي في scripts/). اتقاس على 110 مباراة:
 * 260 كيلو من غير ضغط (~20 كيلو بـgzip)، والمسارين /web/games/ و
 * /web/games/allscores/ بيرجعوا نفس الـ110 مباراة بنفس الحجم تقريبًا
 * (260.3 و260.2 كيلو) فالاختيار على allscores لأنه المسار الرسمي للنتائج.
 */
object LiveTicks {

    /** 0.90.29: كل قد إيه بنقرا وقت وجود مباراة مفضلة في النافذة (1–3 ثواني). */
    const val FAVORITE_INTERVAL_MS = 2_000L

    /** 0.90.29: كل قد إيه بنقرا وقت وجود مباراة عادية في النافذة. */
    const val NORMAL_INTERVAL_MS = 10_000L

    /** اسم قديم للتوافق — القراءة العادية بقت 10 ثواني. */
    const val TICK_INTERVAL_MS = NORMAL_INTERVAL_MS

    /** كل قد إيه بنصحى نشوف فيه مباراة ولا لأ (مفيش قراءة شبكة في الفترة دي). */
    const val IDLE_INTERVAL_MS = 10 * 60_000L

    /** المباراة بتدخل النافذة قبل انطلاقها بـ30 دقيقة. */
    const val WINDOW_BEFORE_MS = 30 * 60_000L

    /** وبتفضل في النافذة 160 دقيقة بعد الانطلاق (وقت المباراة + الوقت بدل الضايع). */
    const val WINDOW_AFTER_MS = 160 * 60_000L

    /**
     * 0.90.9: أقصى عمر للتيك الجاري — بعده بنعتبره قديم ومش بنغطي بيه بيانات
     * المباراة (عشان كارت مباراة خلصت ما يفضلش يقول «بين الشوطين» من كاش قديم).
     */
    const val LIVE_TICK_MAX_AGE_MS = 3 * 60_000L

    /** بعد كام قراءة فاشلة ورا بعض نبدأ نبطّأ. */
    private const val FAIL_THRESHOLD = 3
    private const val BACKOFF_START_MS = 60_000L
    private const val BACKOFF_MAX_MS = 5 * 60_000L

    private const val URL_FEED =
        "https://webws.365scores.com/web/games/allscores/" +
            "?appTypeId=5&langId=27&timezoneName=Africa/Cairo&sports=1"

    private const val CACHE_FILE = "live_ticks.json"
    private const val TIMEOUT_MS = 12_000
    private const val SCHEDULE_TTL_MS = 10 * 60_000L

    /** تيك أقدم من كده بيتشال من الذاكرة والقرص (مش مفيد لأي شاشة). */
    private const val KEEP_STALE_MS = 3 * 60 * 60_000L

    /** 0.90.29: أقل مدة بين كتابتين للكاش على القرص (القراءة بقت كل 2 ثانية). */
    private const val CACHE_SAVE_MIN_MS = 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _ticks = MutableStateFlow<Map<Long, LiveTick>>(emptyMap())

    /** خريطة gameId ← التيك الحالي. الشاشات بتقراها وبتتحدث لوحدها. */
    val ticks: StateFlow<Map<Long, LiveTick>> = _ticks

    private val lock = Any()
    private var started = false

    /** عدد الشاشات اللي بتعرض تيك دلوقتي: صفر معناها مفيش داعي لأي قراءة. */
    @Volatile
    private var attached = 0

    private var failures = 0
    private var etag: String? = null
    private var schedule: List<ScheduleSlot> = emptyList()
    private var scheduleAt = 0L
    private var scheduleFavorites: List<String> = emptyList()

    /** 0.90.29: التطبيق في المقدمة ولا لأ (MainActivity بتحدّثها في onStart/onStop). */
    private val _foreground = MutableStateFlow(true)
    val foreground: StateFlow<Boolean> = _foreground

    /**
     * 0.90.x: الجزيرة فوق التطبيقات محتاجة التيك وهي في الخلفية — بنرفع الطلب
     * طول ما العزل مفتوح، وبيرجع صفر أول ما يتقفل.
     */
    @Volatile
    private var overlayDemand = false

    fun setOverlayDemand(value: Boolean) {
        overlayDemand = value
    }

    /** 0.90.29: شاشة الجهاز شغالة ولا مقفولة. */
    @Volatile
    private var screenOn = true

    private var screenReceiver: BroadcastReceiver? = null
    private var lastCacheSaveAt = 0L

    /** آخر مرة قراءة نجحت — للتشخيص لو احتاجنا. */
    @Volatile
    var lastSuccessAt: Long = 0L
        private set

    /**
     * 0.90.29: آخر وقت اتأكد فيه التيك من المصدر. بيتحدّث كل قراءة ناجحة حتى لو
     * البيانات نفسها ما اتغيرتش: مفيش إعادة رسم للشاشة والساعة الحية ماشية.
     */
    fun confirmedAt(tick: LiveTick): Long = maxOf(tick.fetchedAt, lastSuccessAt)

    // ------------------------------------------------------------------
    // دورة الحياة
    // ------------------------------------------------------------------

    /**
     * بيبدأ حلقة التحديث مرة واحدة للتطبيق كله. آمن إنه يتنادى من كل كارت:
     * اللي بيحصل بعد أول مرة إنه بيرجع فورًا.
     */
    fun start(context: Context) {
        DataCache.attach(context)
        synchronized(lock) {
            if (started) return
            started = true
            watchScreen(context.applicationContext)
            scope.launch {
                loadCache()
                loop()
            }
        }
    }

    /** 0.90.29: MainActivity بتنده عليها في onStart/onStop — بره المقدمة مفيش قراءة. */
    fun setForeground(value: Boolean) {
        _foreground.value = value
    }

    private fun watchScreen(app: Context) {
        runCatching {
            val power = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
            screenOn = power?.isInteractive ?: true
        }
        if (screenReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> screenOn = false
                    Intent.ACTION_SCREEN_ON -> screenOn = true
                }
            }
        }
        screenReceiver = receiver
        runCatching {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            }
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                app.registerReceiver(receiver, filter)
            }
        }
    }

    /** شاشة بقت بتعرض تيك (الكارت ظهر). */
    fun acquire() {
        synchronized(lock) { attached += 1 }
    }

    /** شاشة اتقفلت أو الكارت خرج من الشاشة. */
    fun release() {
        synchronized(lock) { if (attached > 0) attached -= 1 }
    }

    private fun wanted(): Boolean =
        screenOn && ((attached > 0 && _foreground.value) || overlayDemand)

    // ------------------------------------------------------------------
    // الحلقة
    // ------------------------------------------------------------------

    private suspend fun loop() {
        while (true) {
            if (!wanted()) {
                // مفيش كارت ظاهر أو التطبيق في الخلفية/الشاشة مقفولة: مفيش شبكة.
                delay(500L)
                continue
            }
            refreshSchedule()
            if (!windowOpen()) {
                delay(IDLE_INTERVAL_MS)
                continue
            }
            pollOnce()
            delay(nextDelay())
        }
    }

    private fun nextDelay(): Long {
        if (failures < FAIL_THRESHOLD) {
            return if (favoriteWindowOpen()) FAVORITE_INTERVAL_MS else NORMAL_INTERVAL_MS
        }
        val step = (failures - FAIL_THRESHOLD).coerceAtMost(4)
        return (BACKOFF_START_MS shl step).coerceAtMost(BACKOFF_MAX_MS)
    }

    private fun windowOpen(): Boolean {
        val now = System.currentTimeMillis()
        if (schedule.isEmpty()) return false
        return schedule.any { slot ->
            now >= slot.kickoffMs - WINDOW_BEFORE_MS && now <= slot.kickoffMs + WINDOW_AFTER_MS
        }
    }

    /** 0.90.29: فيه مباراة مفضلة (ريال مدريد/الأهلي/مانشستر يونايتد) في النافذة؟ */
    private fun favoriteWindowOpen(): Boolean {
        val now = System.currentTimeMillis()
        return schedule.any { slot ->
            slot.favorite &&
                now >= slot.kickoffMs - WINDOW_BEFORE_MS &&
                now <= slot.kickoffMs + WINDOW_AFTER_MS
        }
    }

    /**
     * جدول مبارياتنا من fixtures.json (المركز) — بيتقرا كل 10 دقايق بس.
     * لو الملف مش متاح (نت قطع ومافيش كاش) بنستعمل أوقات التيكات المحفوظة.
     */
    private suspend fun refreshSchedule() {
        val now = System.currentTimeMillis()
        val favorites = FavoritesRepository.teams.ifEmpty { FavoritesRepository.DEFAULT_TEAMS }
        if (now - scheduleAt < SCHEDULE_TTL_MS && favorites == scheduleFavorites) return
        scheduleAt = now
        scheduleFavorites = favorites
        val fixtures = runCatching { RemoteData.fixtures() }.getOrNull().orEmpty()
        val slots = fixtures.mapNotNull { fixture ->
            val kickoff = fixture.kickoff?.let {
                runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull()
            } ?: return@mapNotNull null
            val favorite = favorites.any { team ->
                IslandCore.favoriteInNames(
                    team, fixture.home, fixture.away, fixture.homeAr, fixture.awayAr,
                    fixture.competitionAr ?: fixture.competition,
                )
            }
            ScheduleSlot(fixture.gameId?.toLongOrNull(), kickoff, favorite)
        }
        schedule = if (slots.isNotEmpty()) {
            slots
        } else {
            _ticks.value.values.mapNotNull { tick ->
                tick.kickoffMs?.let { kickoff ->
                    val favorite = favorites.any { team ->
                        IslandCore.favoriteInNames(team, tick.homeName, tick.awayName, null, null, null) ||
                            namesMatch(team, listOf(tick.homeName, tick.awayName))
                    }
                    ScheduleSlot(tick.gameId, kickoff, favorite)
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // القراءة
    // ------------------------------------------------------------------

    private suspend fun pollOnce() {
        val fetched = NetGate.limit { fetch(etag) }
        if (!fetched.ok) {
            failures += 1
            return
        }
        failures = 0
        lastSuccessAt = System.currentTimeMillis()
        if (fetched.notModified) {
            // المصدر بيقول مفيش تغيير: بنسيب التيك زي ما هو.
            return
        }
        etag = fetched.etag
        val body = fetched.body ?: return
        val parsed = runCatching { parse(body) }.getOrNull() ?: return
        if (parsed.isEmpty()) return
        val now = System.currentTimeMillis()
        if (sameTicks(_ticks.value, parsed)) {
            // 0.90.29: نفس البيانات بالظبط — مفيش تحديث للحالة ومفيش إعادة رسم للشاشة.
            if (now - lastCacheSaveAt >= CACHE_SAVE_MIN_MS) {
                lastCacheSaveAt = now
                saveCache(parsed)
            }
            return
        }
        _ticks.value = parsed
        lastCacheSaveAt = now
        saveCache(parsed)
    }

    /** 0.90.29: مقارنة التيكات من غير وقت القراءة (fetchedAt بيتغير كل قراءة). */
    private fun sameTicks(current: Map<Long, LiveTick>, next: Map<Long, LiveTick>): Boolean {
        if (current.size != next.size) return false
        for ((id, tick) in next) {
            val old = current[id] ?: return false
            if (old.statusGroup != tick.statusGroup ||
                old.statusText != tick.statusText ||
                old.minute != tick.minute ||
                old.addedTime != tick.addedTime ||
                old.clockDisplay != tick.clockDisplay ||
                old.homeScore != tick.homeScore ||
                old.awayScore != tick.awayScore ||
                old.lastEvent != tick.lastEvent ||
                old.homeName != tick.homeName ||
                old.awayName != tick.awayName ||
                old.kickoffMs != tick.kickoffMs
            ) return false
        }
        return true
    }

    private class Fetched(
        val ok: Boolean,
        val notModified: Boolean,
        val body: String?,
        val etag: String?,
    )

    private fun fetch(ifNoneMatch: String?): Fetched {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(URL_FEED).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                // 260 كيلو من غير ضغط ← ~20 كيلو بالضغط: مهم على جهاز 1 جيجا.
                setRequestProperty("Accept-Encoding", "gzip")
                setRequestProperty("User-Agent", "SaqoulaTV/1.0 (Android TV)")
                if (!ifNoneMatch.isNullOrBlank()) {
                    setRequestProperty("If-None-Match", ifNoneMatch)
                }
            }
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                return Fetched(ok = true, notModified = true, body = null, etag = ifNoneMatch)
            }
            if (code < 200 || code > 299) {
                runCatching { connection.errorStream?.close() }
                return Fetched(ok = false, notModified = false, body = null, etag = null)
            }
            val encoding = connection.getHeaderField("Content-Encoding").orEmpty()
            val text = connection.inputStream.use { stream ->
                val source: InputStream =
                    if (encoding.contains("gzip", ignoreCase = true)) GZIPInputStream(stream) else stream
                readAll(source)
            }
            val newTag = connection.getHeaderField("ETag")
            return Fetched(ok = true, notModified = false, body = text, etag = newTag)
        } catch (error: Exception) {
            return Fetched(ok = false, notModified = false, body = null, etag = null)
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    private fun readAll(input: InputStream): String {
        val out = ByteArrayOutputStream(64 * 1024)
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            out.write(buffer, 0, read)
        }
        return out.toString("UTF-8")
    }

    /**
     * شكل الرد اللي اتأكدنا منه على المباريات الحقيقية (110 مباراة):
     * games[] فيه id وstatusGroup (2 لم تبدأ / 3 جارية / 4 انتهت) وstatusText
     * («الشوط الأول»، «الشوط الثاني»، «شوط»، «انتهت»، «تأجلت») وgameTime (رقم،
     * ‎-1 لو لسه ما بدأتش) وaddedTime وstartTime وhomeCompetitor/awayCompetitor
     * بـname وscore (‎-1 لو لسه ما بدأتش).
     * الـendpoint ده ما فيهوش أحداث، فـlastEvent بيفضل null (الأحداث بتيجي من
     * /web/game/ زي ما هي في MatchEvents).
     */
    private fun parse(text: String): Map<Long, LiveTick> {
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return emptyMap()
        val games = root.optJSONArray("games") ?: return emptyMap()
        val now = System.currentTimeMillis()
        val result = LinkedHashMap<Long, LiveTick>(games.length())
        for (index in 0 until games.length()) {
            val game = runCatching { games.optJSONObject(index) }.getOrNull() ?: continue
            val id = game.optLong("id", 0L)
            if (id <= 0L) continue
            val group = game.optInt("statusGroup", 0)
            val home = game.optJSONObject("homeCompetitor")
            val away = game.optJSONObject("awayCompetitor")
            result[id] = LiveTick(
                gameId = id,
                statusGroup = group,
                statusText = game.optString("statusText").trim().ifBlank { null },
                minute = minuteOf(game),
                addedTime = intOrNull(game, "addedTime"),
                clockDisplay = clockDisplayOf(game.optString("gameTimeDisplay")),
                homeScore = scoreOf(home, group),
                awayScore = scoreOf(away, group),
                lastEvent = textOrNull(game, "lastEvent"),
                homeName = home?.optString("name")?.trim()?.ifBlank { null },
                awayName = away?.optString("name")?.trim()?.ifBlank { null },
                kickoffMs = millisOf(game.optString("startTime")),
                fetchedAt = now,
            )
        }
        return result
    }

    private fun minuteOf(game: JSONObject): Int? {
        val raw = game.optDouble("gameTime", -1.0)
        if (raw.isNaN() || raw < 0.0) return null
        return raw.toInt()
    }

    private fun scoreOf(side: JSONObject?, group: Int): Int? {
        if (side == null || group == 2) return null
        val raw = side.optDouble("score", -1.0)
        if (raw.isNaN() || raw < 0.0) return null
        return raw.toInt()
    }

    private fun intOrNull(item: JSONObject, key: String): Int? =
        if (item.has(key) && !item.isNull(key)) item.optInt(key) else null

    private fun textOrNull(item: JSONObject, key: String): String? =
        if (item.has(key) && !item.isNull(key)) item.optString(key).trim().ifBlank { null } else null

    private fun millisOf(raw: String?): Long? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        return runCatching { OffsetDateTime.parse(text).toInstant().toEpochMilli() }.getOrNull()
    }

    // ------------------------------------------------------------------
    // الكاش على القرص
    // ------------------------------------------------------------------

    private fun saveCache(map: Map<Long, LiveTick>) {
        val now = System.currentTimeMillis()
        val array = JSONArray()
        map.values.forEach { tick ->
            val kickoff = tick.kickoffMs
            val freshLive = tick.isLive && now - tick.fetchedAt <= LIVE_TICK_MAX_AGE_MS
            val keep = freshLive || (kickoff != null && now - kickoff <= WINDOW_AFTER_MS) ||
                (kickoff != null && kickoff - now <= WINDOW_BEFORE_MS)
            if (keep) array.put(tickToJson(tick))
        }
        if (array.length() == 0) return
        val root = JSONObject()
            .put("saved_at", now)
            .put("ticks", array)
        DataCache.write(CACHE_FILE, root.toString())
    }

    private fun loadCache() {
        val text = runCatching { DataCache.read(CACHE_FILE) }.getOrNull() ?: return
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return
        val array = runCatching { root.optJSONArray("ticks") }.getOrNull() ?: return
        val now = System.currentTimeMillis()
        val map = LinkedHashMap<Long, LiveTick>()
        for (index in 0 until array.length()) {
            val item = runCatching { array.optJSONObject(index) }.getOrNull() ?: continue
            val tick = tickFromJson(item) ?: continue
            if (now - tick.fetchedAt > KEEP_STALE_MS) continue
            // التيك الجاري القديم من الكاش ما يتحمّلش: بيانات المباراة الأساسية أدق منه.
            if (tick.isLive && now - tick.fetchedAt > LIVE_TICK_MAX_AGE_MS) continue
            map[tick.gameId] = tick
        }
        if (map.isNotEmpty()) _ticks.value = map
    }

    private fun tickToJson(tick: LiveTick): JSONObject = JSONObject()
        .put("game_id", tick.gameId)
        .put("status_group", tick.statusGroup)
        .put("status_text", tick.statusText)
        .put("minute", tick.minute)
        .put("added_time", tick.addedTime)
        .put("clock_display", tick.clockDisplay)
        .put("home_score", tick.homeScore)
        .put("away_score", tick.awayScore)
        .put("home_name", tick.homeName)
        .put("away_name", tick.awayName)
        .put("kickoff_ms", tick.kickoffMs)
        .put("fetched_at", tick.fetchedAt)

    private fun tickFromJson(item: JSONObject): LiveTick? {
        val id = item.optLong("game_id", 0L)
        if (id <= 0L) return null
        return LiveTick(
            gameId = id,
            statusGroup = item.optInt("status_group", 0),
            statusText = item.optString("status_text").trim().ifBlank { null },
            minute = intOrNull(item, "minute"),
            addedTime = intOrNull(item, "added_time"),
            clockDisplay = item.optString("clock_display").trim().ifBlank { null },
            homeScore = intOrNull(item, "home_score"),
            awayScore = intOrNull(item, "away_score"),
            lastEvent = null,
            homeName = item.optString("home_name").trim().ifBlank { null },
            awayName = item.optString("away_name").trim().ifBlank { null },
            kickoffMs = if (item.has("kickoff_ms") && !item.isNull("kickoff_ms")) {
                item.optLong("kickoff_ms")
            } else {
                null
            },
            fetchedAt = item.optLong("fetched_at", 0L),
        )
    }

    private class ScheduleSlot(val gameId: Long?, val kickoffMs: Long, val favorite: Boolean)
}

/** تيك لحظي لمباراة واحدة — أسماء الحقول زي ما المصدر بيبعتها بعد التحويل. */
data class LiveTick(
    val gameId: Long,
    val statusGroup: Int,
    val statusText: String?,
    val minute: Int?,
    val addedTime: Int?,
    /** نص وقت المصدر زي «90+7'» — بيظهر زي ما هو في الوقت بدل الضايع. */
    val clockDisplay: String?,
    val homeScore: Int?,
    val awayScore: Int?,
    val lastEvent: String?,
    val homeName: String?,
    val awayName: String?,
    val kickoffMs: Long?,
    val fetchedAt: Long,
) {

    /** المباراة جارية دلوقتي (statusGroup = 3). */
    val isLive: Boolean get() = statusGroup == 3

    /** المباراة خلصت أو اتأجلت أو اتوقفت (statusGroup = 4). */
    val isFinished: Boolean get() = statusGroup == 4

    /** 0.90.9: تيك جاري وطازة (مش من كاش قديم). */
    fun isFreshLive(nowMs: Long): Boolean =
        isLive && nowMs - LiveTicks.confirmedAt(this) <= LiveTicks.LIVE_TICK_MAX_AGE_MS

    /**
     * حالة المباراة بالعربي اللي بتتعرض على الكارت: الشوط الأول / بين الشوطين /
     * الشوط الثاني / انتهت. المصدر بيكتب «شوط» للمباراة الواقفة على 45 دقيقة
     * (بين الشوطين) فبنفسّرها كده، وأي حالة تانية بتتقري من نص المصدر.
     */
    fun phaseLabel(): String {
        val text = statusText.orEmpty()
        return when {
            statusGroup == 2 -> "لم تبدأ"
            statusGroup == 4 -> when {
                text.contains("تأجل") -> "متأجلة"
                text.contains("متوق") -> "متوقفة"
                else -> "انتهت"
            }
            text.contains("الأول") -> "الشوط الأول"
            text.contains("الثاني") -> "الشوط الثاني"
            text.contains("شوط") -> "بين الشوطين"
            minute != null && minute in 44..46 -> "بين الشوطين"
            else -> "مباشر"
        }
    }

    /**
     * الدقيقة والثانية الحية: «67:23». الثواني بتتعد محليًا من وقت آخر قراءة،
     * ومسموح تقدّم دقيقتين كحد أقصى قبل قراءة جديدة (عشان الساعة ما تسبقش
     * المصدر لو تأخر). في الوقت بدل الضايع بنكتب «90+7'» من غير ثواني لأن
     * المصدر ما بيبعتش ثواني الوقت الإضافي.
     */
    fun clockText(nowMs: Long): String? {
        if (!isLive) return null
        val base = minute ?: return null
        // الوقت بدل الضايع: gameTime بيبقى شامل الإضافي (97 لدقيقة 90+7) فبنكتب
        // نص المصدر زي ما هو بدل ما نجمع رقمين.
        val display = clockDisplay
        if (display != null && display.contains('+')) return "$display'"
        if (phaseLabel() == "بين الشوطين") return "$base'"
        val elapsed = ((nowMs - LiveTicks.confirmedAt(this)) / 1_000L).coerceAtLeast(0L)
        val shown = (base * 60L + elapsed).coerceAtMost((base + 2) * 60L)
        return String.format(Locale.US, "%d:%02d", shown / 60, shown % 60)
    }
}

/** القيم اللي التيك بيغطيها فوق البيانات الأساسية من fixtures.json. */
data class LiveOverlay(
    val homeScore: Int?,
    val awayScore: Int?,
    val stateLabel: String,
    val clock: String?,
    val live: Boolean,
)

/**
 * دمج التيك مع البيانات الأساسية (البند 3): التيك بيغطي النتيجة والحالة والدقيقة
 * وقت ما يكون موجود. لو التيك لسه ما بدأش (مفيش نتيجة) بنسيب بيانات fixtures.json.
 * لو التيك null (قراءة فشلت أو مفيش مباراة في النافذة) بترجع null، والشاشة بتكمل
 * بالبيانات الأساسية زي ما هي من غير أي رسالة خطأ.
 */
fun LiveTick.overlay(baseHome: Int?, baseAway: Int?, nowMs: Long): LiveOverlay? {
    if (statusGroup == 2) return null
    // 0.90.9: تيك جاري قديم (كاش قديم أو قراءة وقفت) ما يغطّيش على بيانات المباراة؛
    // التيك المنتهي بيتقبل لأنه بيقول الحالة النهائية والنتيجة النهائية.
    if (statusGroup == 3 && nowMs - LiveTicks.confirmedAt(this) > LiveTicks.LIVE_TICK_MAX_AGE_MS) return null
    if (statusGroup == 3 && minute == null && statusText == null && homeScore == null && awayScore == null) return null
    return LiveOverlay(
        homeScore = homeScore ?: baseHome,
        awayScore = awayScore ?: baseAway,
        stateLabel = phaseLabel(),
        clock = clockText(nowMs),
        live = isLive,
    )
}

/**
 * إيجاد تيك مباراة: بالـgameId الأول (أدق حاجة)، ولو المباراة جاية من matches.json
 * اللي مفيهوش game_id، بنطابق وقت الانطلاق (±10 دقايق) واسمي الفريقين.
 * المطابقة بالاسمين مع بعض وقت متقارب — مش باسم واحد — عشان ما نعرضش نتيجة
 * مباراة تانية بالغلط.
 */
fun findTick(
    ticks: Map<Long, LiveTick>,
    gameId: String?,
    kickoff: String?,
    homeNames: List<String?>,
    awayNames: List<String?>,
): LiveTick? {
    if (ticks.isEmpty()) return null
    val id = gameId?.trim()?.toLongOrNull()
    if (id != null) {
        ticks[id]?.let { return it }
    }
    val kickoffMs = kickoff?.trim()?.takeIf { it.isNotEmpty() }?.let {
        runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull()
    } ?: return null
    return ticks.values.firstOrNull { tick ->
        val tickKickoff = tick.kickoffMs ?: return@firstOrNull false
        val near = kotlin.math.abs(tickKickoff - kickoffMs) <= 10 * 60_000L
        near && namesMatch(tick.homeName, homeNames) && namesMatch(tick.awayName, awayNames)
    }
}

private fun namesMatch(known: String?, candidates: List<String?>): Boolean {
    val one = normalizeName(known)
    if (one.length < 4) return false
    return candidates.any { candidate ->
        val other = normalizeName(candidate)
        if (other.length < 4) return@any false
        val short = if (one.length <= other.length) one else other
        val long = if (one.length <= other.length) other else one
        // «الأهلي» و«أهلي»: بنقارن كمان بعد شيل «ال» من الاتنين.
        long.contains(short) || long.replace("ال", "").contains(short.replace("ال", ""))
    }
}


/** وقت المصدر كما هو («90+7'» ← «90+7») — بيستخدم في الوقت بدل الضايع. */
private fun clockDisplayOf(raw: String?): String? {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty()) return null
    val clean = text.trimEnd('\'', '\u2019', ' ')
    return clean.ifBlank { null }
}

private val nameNoise = Regex("[\\s\\p{P}\\p{S}\\u064B-\\u0652\\u0670]+")

private fun normalizeName(raw: String?): String =
    raw.orEmpty().lowercase(Locale.ROOT).replace(nameNoise, "")
