package com.saqoula.tv.net

import com.saqoula.tv.data.ClubBadge
import com.saqoula.tv.data.ClubDirectory
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.CompetitionTable
import com.saqoula.tv.data.DataCache
import com.saqoula.tv.data.Fixture
import com.saqoula.tv.data.FixturesRepository
import com.saqoula.tv.data.MatchEventsFeed
import com.saqoula.tv.data.MatchEventsRepository
import com.saqoula.tv.data.MatchExtrasRepository
import com.saqoula.tv.data.NewsFeed
import com.saqoula.tv.data.NewsItem
import com.saqoula.tv.data.PrayerCity
import com.saqoula.tv.data.PrayerTimes
import com.saqoula.tv.data.QuranRepository
import com.saqoula.tv.data.RadioStation
import com.saqoula.tv.data.Reciter
import com.saqoula.tv.data.SaqoulaSettings
import com.saqoula.tv.data.ScorersTable
import com.saqoula.tv.data.SeedRepository
import com.saqoula.tv.data.StandingsRepository
import com.saqoula.tv.data.TeamForm
import com.saqoula.tv.data.TeamProfile
import com.saqoula.tv.data.TeamRepository
import com.saqoula.tv.data.WaazScholar
import com.saqoula.tv.data.Weather
import com.saqoula.tv.data.WeatherRepository
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * قراءة ملفات طبقة البيانات المنشورة.
 *
 * 0.25.0 — يشتغل من غير نت:
 * - كل ملف JSON بيتحفظ نسخة على القرص (DataCache) بعد أول تحميل ناجح، والقراءة بقت
 *   بالترتيب: الشبكة، ثم آخر نسخة محفوظة، ثم null والشاشة بتستعمل اللي في assets.
 * - كل الطلبات بتعدّي على NetGate (3 في نفس الوقت كحد أقصى) عشان جهاز 1 جيجا.
 * - prefetch() بينزّل كل الملفات الأساسية مرة واحدة في الخلفية بعد أول تشغيل.
 *
 * 0.26.0: الطقس بقى بيجي من open-meteo مباشرة بكل تفاصيله (بيحس زي، الرطوبة،
 * الريح، الشروق والغروب) وبيتحفظ في الكاش، ولو فشل بيرجع للملف المنشور.
 *
 * 0.30.0: matchEvents(gameId) بيكلم نفس مصدر 365scores اللي بيتستخدم في السكربتات
 * (game endpoint) عشان تايملاين أحداث المباراة الجارية. مش ملف منشور، فمابيدخلش في
 * prefetch، وبيتحفظ بكاش خاص بيه icon (match_events_<id>.json) وبينضف بـprune.
 *
 * 0.58.0: waaz() — تواشيح وإنشاد (كشك/الحويني/حسان) من waaz.json لشاشة «الإنشاء والابتهالات».
 */
object RemoteData {

    private const val BASE_URL = "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/docs/data/"

    private const val PRAYER_API = "https://api.aladhan.com/v1/timings/"

    /** 0.26.0: الطقس بالتفاصيل من open-meteo مباشرة (نفس مصدر weather.json المنشور). */
    private const val WEATHER_API = "https://api.open-meteo.com/v1/forecast"

    /**
     * 0.30.0: أحداث المباراة من نفس مصدر السكربتات (365scores web API).
     * نفس النداء اللي اتجرّب على مباراة حقيقية ورجّع game.events و members و statusGroup.
     */
    private const val GAME_API =
        "https://webws.365scores.com/web/game/?appTypeId=5&langId=1&timezoneName=Africa/Cairo&userCountryId=1&gameId="

    private const val WEATHER_CACHE = "weather_full.json"

    private const val MATCH_EVENTS_PREFIX = "match_events_"

    /** آخر 6 مباريات بس تفضل في الكاش — رد المباراة الواحدة ~125 كيلو. */
    private const val MATCH_EVENTS_KEEP = 6

    private const val TIMEOUT_MS = 8_000

    /** 0.79.0: أقصى عدد أخبار في شريط الرئيسية. */
    private const val TICKER_NEWS_LIMIT = 30

    /** مدة صلاحية آخر نسخة في الذاكرة — الطلبات المتزامنة ماتكررش نفس التحميل. */
    private const val RECENT_TTL_MS = 60_000L

    private val dateStamp = DateTimeFormatter.ofPattern("dd-MM-yyyy")

    private val recent = LinkedHashMap<String, Pair<Long, String>>()

    // 0.92.3: last parsed value per file - large files are not parsed again when unchanged.
    private val parsedLock = Any()
    private val parsedCache = HashMap<String, Pair<Long, Any>>()
    private const val PARSED_TTL_MS = 120_000L

    // 0.92.3: ETag per URL - an unchanged file answers 304 with no download and no parse.
    private val httpLock = Any()
    private val httpEtags = HashMap<String, String>()
    private val httpBodies = HashMap<String, String>()

    @Volatile
    private var lastPrefetchAt = 0L

    /** الملفات اللي بتتنزّل مرة واحدة بعد أول تشغيل عشان التطبيق يبقى كامل أوفلاين. */
    private val prefetchFiles = listOf(
        "matches.json",
        "prayer_times.json",
        "weather.json",
        "news.json",
        "news_telegram.json",
        "news_by_team.json",
        "clubs.json",
        "fixtures.json",
        "standings.json",
        "reciters.json",
        "radios.json",
    )

    suspend fun matches(): List<ClubMatch>? = fetch("matches.json") { SeedRepository.matchesFrom(it) }

    suspend fun prayer(): PrayerTimes? = fetch("prayer_times.json") { SeedRepository.prayerFrom(it) }

    suspend fun news(): List<String>? = fetch("news.json") { SeedRepository.newsFrom(it) }

    /**
     * 0.79.0: أخبار شريط الرئيسية — news.json + news_telegram.json (اللي وكيل البيانات
     * بيملاهم)، أحدث 30 خبر من غير تكرار. التيليجرام الأول لأنه الأحدث، ولو ملفه لسه
     * فاضي أو مش موجود بنعرض news.json زي ما هو.
     */
    suspend fun tickerNews(): List<String>? {
        val telegram = fetch("news_telegram.json") { SeedRepository.newsFrom(it) }.orEmpty()
        val published = fetch("news.json") { SeedRepository.newsFrom(it) }.orEmpty()
        val merged = (telegram + published)
            .map { line -> line.trim() }
            .filter { line -> line.isNotEmpty() }
            .distinct()
        return if (merged.isEmpty()) null else merged.take(TICKER_NEWS_LIMIT)
    }

    /** الأخبار بعنوانها ومصدرها ووقتها ولينكها — لشاشة «الأخبار». */
    suspend fun newsItems(): List<NewsItem>? = fetch("news.json") { NewsFeed.parse(it) }

    /** 0.89.x: أخبار الفرق المفضلة من news_by_team.json — كل فريق بأخباره في شاشة «المفضلة». */
    suspend fun newsByTeam(): Map<String, List<NewsItem>>? =
        fetch("news_by_team.json") { NewsFeed.parseByTeam(it) }

    /** كل مباريات اليوم + الـ7 أيام الجاية من البطولات المهمة — لتبويب «كل المباريات». */
    suspend fun fixtures(): List<Fixture>? = fetch("fixtures.json") { FixturesRepository.parse(it) }

    /** جداول الترتيب الكاملة للبطولات المهمة (0.20.0) — لشاشة «الترتيب» وصفحة الفريق. */
    suspend fun standings(): List<CompetitionTable>? =
        fetch("standings.json") { StandingsRepository.parse(it) }

    /**
     * أحداث مباراة جارية/خلصت من 365scores (0.30.0).
     *
     * مفيش هنا كاش في الذاكرة زي الملفات المنشورة، وده مقصود: الشاشة بتحدّث كل 30
     * ثانية وقت المباراة، وكاش 60 ثانية كان هيخلي التحديث يرجّع نفس البيانات.
     * الترتيب: الشبكة ← كاش القرص (match_events_<id>.json) ← null.
     */
    suspend fun matchEvents(gameId: String): MatchEventsFeed? {
        val id = gameId.trim()
        if (id.isEmpty()) return null
        val file = "$MATCH_EVENTS_PREFIX$id.json"
        val body = readText(GAME_API + id)
        if (body != null) {
            // 0.90.30: تحليل رد المباراة (~125 كيلو) على خيط IO مش على خيط الواجهة.
            val parsed = withContext(Dispatchers.IO) {
                runCatching { MatchEventsRepository.parse(body, id) }.getOrNull()
            }
            if (parsed != null) {
                withContext(Dispatchers.IO) {
                    DataCache.write(file, body)
                    DataCache.prune(MATCH_EVENTS_PREFIX, MATCH_EVENTS_KEEP)
                }
                return parsed
            }
        }
        val saved = withContext(Dispatchers.IO) { DataCache.read(file) } ?: return null
        return withContext(Dispatchers.IO) {
            runCatching { MatchEventsRepository.parse(saved, id) }.getOrNull()
        }
    }

    /** الطقس لمدينة الإعدادات الحالية (النسخة القديمة من النداء لسه شغالة). */
    suspend fun weather(): Weather? = weather(SaqoulaSettings.state.city)

    /**
     * الطقس بالتفاصيل (0.26.0): بنسأل open-meteo مباشرة عن حرارة «بيحس زي» والرطوبة
     * والريح باتجاهها والشروق والغروب وحالة كل يوم من 5 أيام.
     * لو الشبكة فشلت: آخر نسخة محفوظة في الكاش، وبعدها weather.json المنشور
     * (اللي هو برضه محفوظ في الكاش)، وأخيرًا الشاشة بتستعمل اللي في assets.
     */
    suspend fun weather(city: PrayerCity): Weather? {
        val remembered = recentBody(WEATHER_CACHE)
        if (remembered != null) {
            val parsed = runCatching { WeatherRepository.parseOpenMeteo(remembered, city.name) }.getOrNull()
            if (parsed != null) return parsed
        }

        val link = buildString {
            append(WEATHER_API)
            append("?latitude=").append(city.latitude)
            append("&longitude=").append(city.longitude)
            append("&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code")
            append(",wind_speed_10m,wind_direction_10m")
            append("&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset")
            append("&forecast_days=5&timezone=auto")
        }
        val body = readText(link)
        if (body != null) {
            val parsed = runCatching { WeatherRepository.parseOpenMeteo(body, city.name) }.getOrNull()
            if (parsed != null) {
                withContext(Dispatchers.IO) { DataCache.write(WEATHER_CACHE, body) }
                rememberBody(WEATHER_CACHE, body)
                return parsed
            }
        }

        DataCache.markFailed()
        val saved = withContext(Dispatchers.IO) { DataCache.read(WEATHER_CACHE) }
        saved?.let { cached ->
            val parsed = runCatching { WeatherRepository.parseOpenMeteo(cached, city.name) }.getOrNull()
            if (parsed != null) return parsed
        }
        return fetch("weather.json") { WeatherRepository.parse(it) }
    }

    suspend fun team(clubId: String): TeamForm? = fetch("team_$clubId.json") { TeamRepository.parse(it) }

    suspend fun teamProfile(clubId: String): TeamProfile? =
        fetch("team_$clubId.json") { TeamRepository.parseProfile(it) }

    suspend fun scorers(clubId: String): ScorersTable? =
        fetch("scorers_$clubId.json") { TeamRepository.parseScorers(it) }

    /** شعارات الأندية وأسماؤها العربية من clubs.json. */
    suspend fun clubs(): List<ClubBadge>? = fetch("clubs.json") { ClubDirectory.parse(it) }

    /** قرّاء القرآن ورواياتهم من reciters.json (مجمّعة من mp3quran.net). */
    suspend fun reciters(): List<Reciter>? = fetch("reciters.json") { QuranRepository.recitersFrom(it) }

    /** الإذاعات القرآنية المتأكدة من radios.json (بس اللي بيرجع 200). */
    suspend fun radios(): List<RadioStation>? = fetch("radios.json") { QuranRepository.radiosFrom(it) }

    /** 0.58.0: تواشيح وإنشاد من waaz.json — لشاشة «الإنشاء والابتهالات». */
    suspend fun waaz(): List<WaazScholar>? =
        fetch("waaz.json") { MatchExtrasRepository.waazFrom(it) }

    /** بينسى النسخ اللي في الذاكرة — بيتنادى من زرار «تحديث» عشان يجبر تحميل جديد. */
    fun forgetRecent() {
        synchronized(recent) { recent.clear() }
        synchronized(parsedLock) { parsedCache.clear() }
        synchronized(httpLock) { httpEtags.clear(); httpBodies.clear() }
        lastPrefetchAt = 0L
    }

    private fun rememberParsed(file: String, value: Any, at: Long) {
        synchronized(parsedLock) {
            parsedCache[file] = at to value
            if (parsedCache.size > 48) {
                val oldest = parsedCache.entries.minByOrNull { it.value.first }?.key
                if (oldest != null) parsedCache.remove(oldest)
            }
        }
    }

    /**
     * مواقيت الصلاة لإحداثيات المدينة المختارة في الإعدادات (طريقة الهيئة المصرية العامة
     * للمساحة). لو مفيش نت بترجع آخر مواقيت محفوظة لنفس المدينة، ولو مفيش خالص null.
     */
    suspend fun prayerAt(city: PrayerCity): PrayerTimes? {
        val file = "prayer_city_${city.latitude}_${city.longitude}.json"
        val remembered = recentBody(file)
        if (remembered != null) {
            val parsed = prayerFromTimings(city.name, remembered)
            if (parsed != null) return parsed
        }
        val date = LocalDate.now().format(dateStamp)
        val link = "$PRAYER_API$date?latitude=${city.latitude}&longitude=${city.longitude}&method=5"
        val body = readText(link)
        if (body != null) {
            val fresh = prayerFromTimings(city.name, body)
            if (fresh != null) {
                withContext(Dispatchers.IO) { DataCache.write(file, body) }
                rememberBody(file, body)
                return fresh
            }
        }
        DataCache.markFailed()
        val saved = withContext(Dispatchers.IO) { DataCache.read(file) } ?: return null
        return prayerFromTimings(city.name, saved)
    }

    /**
     * تنزيل كل الملفات الأساسية مرة واحدة (أول تشغيل، وبعد زرار «تحديث»).
     * الطلبات بتتوزّع بالتوازي لكن NetGate بيخلي الشغال 3 بس.
     */
    suspend fun prefetch() {
        val now = System.currentTimeMillis()
        if (now - lastPrefetchAt < 120_000L) return
        lastPrefetchAt = now
        coroutineScope {
            prefetchFiles.map { file -> async { fetch(file) { it } } }.forEach { it.await() }
            val matchesText = withContext(Dispatchers.IO) { DataCache.read("matches.json") }
                ?: return@coroutineScope
            val ids = withContext(Dispatchers.IO) {
                runCatching { SeedRepository.matchesFrom(matchesText) }.getOrNull()
            }
                ?.map { it.clubId }
                ?.filter { it.isNotBlank() }
                ?.distinct()
                .orEmpty()
            ids.flatMap { id ->
                listOf(
                    async { fetch("team_$id.json") { it } },
                    async { fetch("scorers_$id.json") { it } },
                )
            }.forEach { it.await() }
        }
    }

    /** أسماء المواقيت في aladhan إنجليزي، وهنا بتتحول لنفس مفاتيح prayer_times.json. */
    private fun prayerFromTimings(cityName: String, body: String): PrayerTimes? = try {
        val timings = JSONObject(body).getJSONObject("data").getJSONObject("timings")
        val pairs = listOf(
            "Fajr" to "الفجر",
            "Sunrise" to "الشروق",
            "Dhuhr" to "الظهر",
            "Asr" to "العصر",
            "Maghrib" to "المغرب",
            "Isha" to "العشاء",
        )
        val times = LinkedHashMap<String, LocalTime>()
        pairs.forEach { (key, arabic) ->
            val raw = timings.optString(key).substringBefore(' ').trim()
            if (raw.isNotEmpty()) {
                val parsed = runCatching { LocalTime.parse(raw) }.getOrNull()
                if (parsed != null) times[arabic] = parsed
            }
        }
        if (times.isEmpty()) null else PrayerTimes(city = cityName, times = times)
    } catch (error: Exception) {
        null
    }

    private fun recentBody(file: String): String? = synchronized(recent) {
        val entry = recent[file] ?: return null
        if (System.currentTimeMillis() - entry.first > RECENT_TTL_MS) {
            recent.remove(file)
            null
        } else {
            entry.second
        }
    }

    private fun rememberBody(file: String, body: String) {
        synchronized(recent) {
            recent[file] = System.currentTimeMillis() to body
            if (recent.size > 24) {
                val oldest = recent.keys.firstOrNull()
                if (oldest != null) recent.remove(oldest)
            }
        }
    }

    /**
     * الشبكة الأول ← الكاش على القرص ← null (والشاشة بترجع للي في assets).
     * بنكتب في الكاش بس لو التحليل نجح، فملف تالف عمره ما يبوّظ النسخة الحلوة.
     */
    private suspend fun <T> fetch(file: String, parse: (String) -> T): T? {
        val now = System.currentTimeMillis()
        val cached = synchronized(parsedLock) { parsedCache[file] }
        if (cached != null && now - cached.first < PARSED_TTL_MS) {
            @Suppress("UNCHECKED_CAST")
            return cached.second as T
        }
        val remembered = recentBody(file)
        if (remembered != null) {
            val parsed = withContext(Dispatchers.IO) { runCatching { parse(remembered) }.getOrNull() }
            if (parsed != null) {
                rememberParsed(file, parsed, now)
                return parsed
            }
        }
        val reply = readTextReply(BASE_URL + file)
        if (reply.notModified && cached != null) {
            rememberParsed(file, cached.second, now)
            @Suppress("UNCHECKED_CAST")
            return cached.second as T
        }
        val body = reply.body
        if (body != null) {
            val parsed = withContext(Dispatchers.IO) { runCatching { parse(body) }.getOrNull() }
            if (parsed != null) {
                withContext(Dispatchers.IO) { DataCache.write(file, body) }
                rememberBody(file, body)
                rememberParsed(file, parsed, now)
                return parsed
            }
        }
        DataCache.markFailed()
        val saved = withContext(Dispatchers.IO) { DataCache.read(file) } ?: return null
        val parsedSaved = withContext(Dispatchers.IO) { runCatching { parse(saved) }.getOrNull() }
        if (parsedSaved != null) rememberParsed(file, parsedSaved, now)
        return parsedSaved
    }

    private class HttpReply(val body: String?, val notModified: Boolean)

    private suspend fun readText(link: String): String? = readTextReply(link).body

    private suspend fun readTextReply(link: String): HttpReply = withContext(Dispatchers.IO) {
        NetGate.limit {
            var connection: HttpURLConnection? = null
            try {
                val tag = synchronized(httpLock) { httpEtags[link] }
                connection = (URL(link).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    setRequestProperty("Cache-Control", "no-cache")
                    setRequestProperty("User-Agent", "SaqoulaTV")
                    setRequestProperty("Accept-Encoding", "gzip")
                    if (!tag.isNullOrBlank()) setRequestProperty("If-None-Match", tag)
                }
                val code = connection.responseCode
                if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                    val saved = synchronized(httpLock) { httpBodies[link] }
                    return@limit HttpReply(saved, saved != null)
                }
                if (code !in 200..299) {
                    HttpReply(null, false)
                } else {
                    val encoding = connection.getHeaderField("Content-Encoding").orEmpty()
                    val stream = connection.inputStream
                    val text = if (encoding.contains("gzip", ignoreCase = true)) {
                        java.util.zip.GZIPInputStream(stream).bufferedReader().use { it.readText() }
                    } else {
                        stream.bufferedReader().use { it.readText() }
                    }
                    val newTag = connection.getHeaderField("ETag")
                    synchronized(httpLock) {
                        if (!newTag.isNullOrBlank()) httpEtags[link] = newTag
                        if (httpBodies.size > 32) httpBodies.clear()
                        httpBodies[link] = text
                    }
                    HttpReply(text, false)
                }
            } catch (error: Exception) {
                HttpReply(null, false)
            } finally {
                connection?.disconnect()
            }
        }
    }
}
