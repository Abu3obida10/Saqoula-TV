package com.saqoula.tv.net

import com.saqoula.tv.data.PrayerCity
import com.saqoula.tv.data.PrayerTimes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * قراءة مواقيت الصلاة لتاريخ معيّن من aladhan (نفس مصدر الرئيسية وطريقة مصر method=5).
 * بتتنادى من جدولة تنبيهات الأذان لبكرة وبعده، عشان التنبيهات تشتغل حتى لو التطبيق
 * ما فتحش بكرة. أي فشل بيرجع null والجدولة بتكمل باللي عندها.
 */
object PrayerScheduleApi {

    private const val ENDPOINT = "https://api.aladhan.com/v1/timings"
    private const val TIMEOUT_MS = 8_000

    private val stampFormat = DateTimeFormatter.ofPattern("dd-MM-yyyy")

    private val names = listOf(
        "Fajr" to "الفجر",
        "Sunrise" to "الشروق",
        "Dhuhr" to "الظهر",
        "Asr" to "العصر",
        "Maghrib" to "المغرب",
        "Isha" to "العشاء",
    )

    suspend fun times(city: PrayerCity, date: LocalDate): PrayerTimes? = withContext(Dispatchers.IO) {
        // 0.25.0: الطلب بيعدّي على NetGate (3 طلبات في نفس الوقت كحد أقصى).
        val body = NetGate.limit {
            var connection: HttpURLConnection? = null
            try {
                val link = "$ENDPOINT/${date.format(stampFormat)}" +
                    "?latitude=${city.latitude}&longitude=${city.longitude}&method=5"
                connection = (URL(link).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    setRequestProperty("User-Agent", "SaqoulaTV")
                }
                if (connection.responseCode !in 200..299) {
                    null
                } else {
                    connection.inputStream.bufferedReader().use { it.readText() }
                }
            } catch (error: Exception) {
                null
            } finally {
                connection?.disconnect()
            }
        }
        if (body == null) null else parse(city.name, body)
    }

    private fun parse(cityName: String, body: String): PrayerTimes? = try {
        val timings = JSONObject(body).getJSONObject("data").getJSONObject("timings")
        val times = LinkedHashMap<String, LocalTime>()
        names.forEach { (key, arabic) ->
            val raw = timings.optString(key).substringBefore(' ').trim()
            if (raw.isNotEmpty()) {
                runCatching { LocalTime.parse(raw) }.getOrNull()?.let { times[arabic] = it }
            }
        }
        if (times.isEmpty()) null else PrayerTimes(city = cityName, times = times)
    } catch (error: Exception) {
        null
    }
}
