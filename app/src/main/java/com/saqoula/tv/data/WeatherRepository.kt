package com.saqoula.tv.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * الطقس لقرية سقولة بس. البيانات مؤقتاً من ملف محلي لحد ما تتربط طبقة البيانات.
 */
data class WeatherNow(val tempC: Int, val condition: String)

data class WeatherDay(val day: String, val high: Int, val low: Int)

data class Weather(
    val city: String,
    val now: WeatherNow,
    val forecast: List<WeatherDay>,
    val updated: String?,
)

object WeatherRepository {

    fun load(context: Context): Weather {
        val text = context.assets.open("weather.json").bufferedReader().use { it.readText() }
        val root = JSONObject(text)
        val nowJson = root.getJSONObject("now")
        val daysJson: JSONArray = root.optJSONArray("forecast") ?: JSONArray()
        val days = (0 until daysJson.length()).map { index ->
            val day = daysJson.getJSONObject(index)
            WeatherDay(
                day = day.optString("day"),
                high = day.optInt("high"),
                low = day.optInt("low"),
            )
        }
        return Weather(
            city = root.optString("city"),
            now = WeatherNow(tempC = nowJson.optInt("temp_c"), condition = nowJson.optString("condition")),
            forecast = days,
            updated = root.optString("updated").ifBlank { null },
        )
    }
}
