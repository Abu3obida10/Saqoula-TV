package com.saqoula.tv.net

import com.saqoula.tv.data.ClubBadge
import com.saqoula.tv.data.ClubDirectory
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.PrayerTimes
import com.saqoula.tv.data.QuranRepository
import com.saqoula.tv.data.RadioStation
import com.saqoula.tv.data.Reciter
import com.saqoula.tv.data.ScorersTable
import com.saqoula.tv.data.SeedRepository
import com.saqoula.tv.data.TeamForm
import com.saqoula.tv.data.TeamProfile
import com.saqoula.tv.data.TeamRepository
import com.saqoula.tv.data.Weather
import com.saqoula.tv.data.WeatherRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * قراءة ملفات طبقة البيانات المنشورة. كل حاجة بترجع null لو فشلت، والتطبيق بيفضل
 * على آخر بيانات متخزنة بدل ما يعرض شاشة فاضية.
 */
object RemoteData {

    private const val BASE_URL = "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/docs/data/"

    suspend fun matches(): List<ClubMatch>? = fetch("matches.json") { SeedRepository.matchesFrom(it) }

    suspend fun prayer(): PrayerTimes? = fetch("prayer_times.json") { SeedRepository.prayerFrom(it) }

    suspend fun news(): List<String>? = fetch("news.json") { SeedRepository.newsFrom(it) }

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

    private suspend fun <T> fetch(file: String, parse: (String) -> T): T? = withContext(Dispatchers.IO) {
        try {
            val connection = (URL(BASE_URL + file).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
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
