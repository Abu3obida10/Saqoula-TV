package com.saqoula.tv.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * الطقس لقرية سقولة بس.
 *
 * 0.26.0: بقى فيه تفاصيل كاملة (بيحس زي، الرطوبة، الريح باتجاهها العربي، الشروق
 * والغروب، وحالة كل يوم) من open-meteo مباشرة، والقراءة القديمة من weather.json
 * المنشور لسه شغالة كخط تاني لو الطلب فشل. كل حقل زيادة اختياري (null) فالشاشة
 * بتعرض «—» بدل ما تقع.
 */
data class WeatherNow(
    val tempC: Int,
    val condition: String,
    val feelsLikeC: Int? = null,
    val humidity: Int? = null,
    val windKmh: Int? = null,
    val windDir: String? = null,
)

data class WeatherDay(
    val day: String,
    val high: Int,
    val low: Int,
    val condition: String? = null,
)

data class Weather(
    val city: String,
    val now: WeatherNow,
    val forecast: List<WeatherDay>,
    val updated: String?,
    val sunrise: String? = null,
    val sunset: String? = null,
)

object WeatherRepository {

    private val clockFormat = DateTimeFormatter.ofPattern("h:mm a", Locale("ar", "EG"))

    /** أسماء الأيام القصيرة المستخدمة في التطبيق من الأول. */
    private val dayShort = mapOf(
        "MONDAY" to "الاتنين",
        "TUESDAY" to "التلات",
        "WEDNESDAY" to "الأربع",
        "THURSDAY" to "الخميس",
        "FRIDAY" to "الجمعة",
        "SATURDAY" to "السبت",
        "SUNDAY" to "الأحد",
    )

    /** اتجاهات الريح بالعربي، بترتيب الدرجات من الشمال مع عقارب الساعة. */
    private val windDirs = listOf(
        "شمال",
        "شمال شرق",
        "شرق",
        "جنوب شرق",
        "جنوب",
        "جنوب غرب",
        "غرب",
        "شمال غرب",
    )

    fun load(context: Context): Weather =
        parse(context.assets.open("weather.json").bufferedReader().use { it.readText() })

    /** قراءة الملف المنشور (أو نسخته في الكاش) — الحقول الجديدة اختيارية. */
    fun parse(text: String): Weather {
        val root = JSONObject(text)
        val nowJson = root.getJSONObject("now")
        val daysJson: JSONArray = root.optJSONArray("forecast") ?: JSONArray()
        val days = (0 until daysJson.length()).map { index ->
            val day = daysJson.getJSONObject(index)
            WeatherDay(
                day = day.optString("day"),
                high = day.optInt("high"),
                low = day.optInt("low"),
                condition = day.optString("condition").trim().ifBlank { null },
            )
        }
        return Weather(
            city = root.optString("city"),
            now = WeatherNow(
                tempC = nowJson.optInt("temp_c"),
                condition = nowJson.optString("condition"),
                feelsLikeC = nowJson.optIntOrNull("feels_like_c"),
                humidity = nowJson.optIntOrNull("humidity"),
                windKmh = nowJson.optIntOrNull("wind_kmh"),
                windDir = nowJson.optString("wind_dir").trim().ifBlank { null },
            ),
            forecast = days,
            updated = root.optString("updated").ifBlank { null },
            sunrise = root.optString("sunrise").trim().ifBlank { null },
            sunset = root.optString("sunset").trim().ifBlank { null },
        )
    }

    /**
     * قراءة رد open-meteo الكامل (current + daily) وتحويله لعقد التطبيق.
     * بيرجع null لو الرد مش فيه حرارة صالحة، عشان اللي بعده ياخد دوره.
     */
    fun parseOpenMeteo(text: String, cityName: String): Weather? {
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val current = root.optJSONObject("current") ?: return null
        val temp = current.optDouble("temperature_2m", Double.NaN)
        if (temp.isNaN()) return null

        val daily = root.optJSONObject("daily")
        val codes = daily?.optJSONArray("weather_code")
        val times = daily?.optJSONArray("time")
        val highs = daily?.optJSONArray("temperature_2m_max")
        val lows = daily?.optJSONArray("temperature_2m_min")

        val days = mutableListOf<WeatherDay>()
        if (highs != null && lows != null) {
            val count = minOf(highs.length(), lows.length(), 5)
            for (index in 0 until count) {
                val high = highs.optDouble(index, Double.NaN)
                val low = lows.optDouble(index, Double.NaN)
                if (high.isNaN() || low.isNaN()) continue
                days += WeatherDay(
                    day = dayLabel(index, times?.optString(index)),
                    high = Math.round(high).toInt(),
                    low = Math.round(low).toInt(),
                    condition = codes?.let { codeAr(it.optInt(index, -1)) },
                )
            }
        }

        val sunrise = daily?.optJSONArray("sunrise")?.optString(0).toClock()
        val sunset = daily?.optJSONArray("sunset")?.optString(0).toClock()

        return Weather(
            city = cityName,
            now = WeatherNow(
                tempC = Math.round(temp).toInt(),
                condition = codeAr(current.optInt("weather_code", -1)) ?: "طقس",
                feelsLikeC = current.optDouble("apparent_temperature", Double.NaN)
                    .takeIf { !it.isNaN() }?.let { Math.round(it).toInt() },
                humidity = current.optDouble("relative_humidity_2m", Double.NaN)
                    .takeIf { !it.isNaN() }?.let { Math.round(it).toInt() },
                windKmh = current.optDouble("wind_speed_10m", Double.NaN)
                    .takeIf { !it.isNaN() }?.let { Math.round(it).toInt() },
                windDir = current.optDouble("wind_direction_10m", Double.NaN)
                    .takeIf { !it.isNaN() }?.let { windDirAr(it) },
            ),
            forecast = days,
            updated = clockFormat.format(LocalTime.now()),
            sunrise = sunrise,
            sunset = sunset,
        )
    }

    /** «شمال شرق» من الدرجات. */
    fun windDirAr(degrees: Double): String {
        val normalized = ((degrees % 360) + 360) % 360
        val index = ((normalized + 22.5) / 45.0).toInt() % windDirs.size
        return windDirs[index]
    }

    /** كود الطقس في open-meteo (WMO) → وصف عربي قصير. */
    fun codeAr(code: Int): String? = when (code) {
        0 -> "صافي"
        1 -> "صافي في الغالب"
        2 -> "غيوم متفرقة"
        3 -> "غايم"
        45, 48 -> "شبورة"
        51, 53, 55 -> "رذاذ"
        56, 57 -> "رذاذ متجمّد"
        61 -> "مطر خفيف"
        63 -> "مطر"
        65 -> "مطر غزير"
        66, 67 -> "مطر متجمّد"
        71 -> "تلج خفيف"
        73 -> "تلج"
        75 -> "تلج كثيف"
        77 -> "حبيبات تلج"
        80 -> "زخات مطر خفيفة"
        81 -> "زخات مطر"
        82 -> "زخات مطر غزيرة"
        85, 86 -> "زخات تلج"
        95 -> "عاصفة رعدية"
        96, 99 -> "عاصفة رعدية بتلج"
        else -> null
    }

    private fun dayLabel(index: Int, isoDate: String?): String = when (index) {
        0 -> "النهاردة"
        1 -> "بكرة"
        else -> {
            val parsed = isoDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            parsed?.dayOfWeek?.name?.let { dayShort[it] } ?: "يوم ${index + 1}"
        }
    }

    /** "2026-12-15T06:41" → "6:41 ص" */
    private fun String?.toClock(): String? {
        val raw = this?.substringAfter('T', "")?.take(5)
        if (raw.isNullOrBlank()) return null
        val parsed = runCatching { LocalTime.parse(raw) }.getOrNull() ?: return null
        return clockFormat.format(parsed)
    }
}

private fun JSONObject.optIntOrNull(key: String): Int? =
    if (has(key) && !isNull(key)) optInt(key) else null
