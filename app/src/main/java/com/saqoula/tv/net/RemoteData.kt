package com.saqoula.tv.net

import com.saqoula.tv.data.ClubBadge
import com.saqoula.tv.data.ClubDirectory
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.CompetitionTable
import com.saqoula.tv.data.Fixture
import com.saqoula.tv.data.FixturesRepository
import com.saqoula.tv.data.NewsFeed
import com.saqoula.tv.data.NewsItem
import com.saqoula.tv.data.PrayerCity
import com.saqoula.tv.data.PrayerTimes
import com.saqoula.tv.data.QuranRepository
import com.saqoula.tv.data.RadioStation
import com.saqoula.tv.data.Reciter
import com.saqoula.tv.data.ScorersTable
import com.saqoula.tv.data.SeedRepository
import com.saqoula.tv.data.StandingsRepository
import com.saqoula.tv.data.TeamForm
import com.saqoula.tv.data.TeamProfile
import com.saqoula.tv.data.TeamRepository
import com.saqoula.tv.data.Weather
import com.saqoula.tv.data.WeatherRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * قراءة ملفات طبقة البيانات المنشورة. كل حاجة بترجع null لو فشلت، والتطبيق بيفضل
 * على آخر بيانات متخزنة بدل ما يعرض شاشة فاضية.
 */
object RemoteData {

    private const val BASE_URL = "raw.githubusercontent.com [[personal-link-ukv7x9jdgbxq-8SNZ]]"

    private const val PRAYER_API = "api.aladhan.com [[personal-link-phrsjn4btgnu-WNZF]]"

    private const val TIMEOUT_MS = 8_000

    suspend fun matches(): List<ClubMatch>? = fetch("matches.json") { SeedRepository.matchesFrom(it) }

    suspend fun prayer(): PrayerTimes? = fetch("prayer_times.json") { SeedRepository.prayerFrom(it) }

    suspend fun news(): List<String>? = fetch("news.json") { SeedRepository.newsFrom(it) }

    /** الأخبار بعنوانها ومصدرها ووقتها ولينكها — لشاشة «الأخبار». */
    suspend fun newsItems(): List<NewsItem>? = fetch("news.json") { NewsFeed.parse(it) }

    /** كل مباريات اليوم + الـ7 أيام الجاية من البطولات المهمة — لتبويب «كل المباريات». */
    suspend fun fixtures(): List<Fixture>? = fetch("fixtures.json") { FixturesRepository.parse(it) }

    /** جداول الترتيب الكاملة للبطولات المهمة (0.20.0) — لشاشة «الترتيب» وصفحة الفريق. */
    suspend fun standings(): List<CompetitionTable>? =
        fetch("standings.json") { StandingsRepository.parse(it) }

    suspend fun weather(): Weather? = fetch("weather.json") { WeatherRepository.parse(it) }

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

    /**
     * مواقيت الصلاة لإحداثيات المدينة المختارة في الإعدادات (طريقة الهيئة المصرية العامة للمساحة).
     * بترجع null لو مفيش نت أو الرد مش واضح، والشاشة بتفضل على آخر مواقيت عندها.
     */
    suspend fun prayerAt(city: PrayerCity): PrayerTimes? = withContext(Dispatchers.IO) {
        try {
            val date = LocalDate.now().format(DateTimeFormatter.ofPattern("dd-MM-yyyy"))
            val link = "$PRAYER_API$date?latitude=${city.latitude}&longitude=${city.longitude}&method=5"
            val connection = (URL(link).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("User-Agent", "SaqoulaTV")
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            connection.disconnect()
            prayerFromTimings(city.name, body)
        } catch (error: Exception) {
            null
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

    private suspend fun <T> fetch(file: String, parse: (String) -> T): T? = withContext(Dispatchers.IO) {
        try {
            val connection = (URL(BASE_URL + file).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Cache-Control", "no-cache")
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            connection.disconnect()
            parse(body)
        } catch (error: Exception) {
            null
        }
    }
}
