package com.lane.dualtest

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

data class DailyForecast(
    val dateLabel: String,
    val icon: String,
    val desc: String,
    val minC: Int,
    val maxC: Int,
    val rainPct: Int
)

data class WeatherSnapshot(
    val locationLabel: String,
    val currentTempC: Int,
    val feelsLikeC: Int,
    val humidity: Int,
    val windKmh: Int,
    val aqi: Int,
    val currentIcon: String,
    val currentDesc: String,
    val days: List<DailyForecast>,
    val updatedAt: String
)

object WeatherRepository {
    private val executor = Executors.newSingleThreadExecutor()
    @Volatile
    var cached: WeatherSnapshot? = null
        private set
    private var lastFetchMs: Long = 0L

    fun fetch7Days(
        lat: Double,
        lon: Double,
        locationLabel: String,
        forceRefresh: Boolean = false,
        onResult: (WeatherSnapshot?) -> Unit
    ) {
        val now = System.currentTimeMillis()
        if (!forceRefresh && cached != null && (now - lastFetchMs) < 25 * 60 * 1000L) {
            onResult(cached)
            return
        }
        executor.execute {
            val snap = runCatching {
                val urlStr =
                    "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                        "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m" +
                        "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                        "&timezone=auto&forecast_days=7"
                val weatherBody = httpGet(urlStr)
                var aqiVal = -1
                runCatching {
                    val aqUrl = "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=$lat&longitude=$lon&current=us_aqi"
                    val aqRoot = JSONObject(httpGet(aqUrl)).getJSONObject("current")
                    if (!aqRoot.isNull("us_aqi")) aqiVal = aqRoot.optInt("us_aqi", -1)
                }
                parseOpenMeteo(weatherBody, locationLabel, aqiVal)
            }.onFailure {
                DiagLog.log("WEATHER", "Lỗi tải thời tiết: ${it.message}")
            }.getOrNull()

            if (snap != null) {
                cached = snap
                lastFetchMs = System.currentTimeMillis()
            }
            onResult(snap ?: cached)
        }
    }

    private fun httpGet(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 6000
            readTimeout = 6000
            requestMethod = "GET"
        }
        return try {
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun parseOpenMeteo(jsonStr: String, locationLabel: String, aqiVal: Int): WeatherSnapshot {
        val root = JSONObject(jsonStr)
        val cur = root.getJSONObject("current")
        val curTemp = cur.optDouble("temperature_2m", 29.0).toInt()
        val feels = cur.optDouble("apparent_temperature", curTemp.toDouble()).toInt()
        val humidity = cur.optInt("relative_humidity_2m", 64)
        val wind = cur.optDouble("wind_speed_10m", 14.0).toInt()
        val (curIcon, curDesc) = decodeWmo(cur.optInt("weather_code", 1))

        val daily = root.getJSONObject("daily")
        val times = daily.getJSONArray("time")
        val codes = daily.getJSONArray("weather_code")
        val maxArr = daily.getJSONArray("temperature_2m_max")
        val minArr = daily.getJSONArray("temperature_2m_min")
        val rainArr = daily.optJSONArray("precipitation_probability_max")

        val inFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val outFmt = SimpleDateFormat("EEE dd/MM", Locale("vi", "VN"))
        val days = mutableListOf<DailyForecast>()
        for (i in 0 until times.length()) {
            val raw = times.getString(i)
            val label = if (i == 0) "Hôm nay" else runCatching {
                outFmt.format(inFmt.parse(raw)!!).replaceFirstChar { it.uppercase() }
            }.getOrDefault(raw)
            val (ic, desc) = decodeWmo(codes.getInt(i))
            days.add(DailyForecast(label, ic, desc, minArr.getDouble(i).toInt(), maxArr.getDouble(i).toInt(), rainArr?.optInt(i, 0) ?: 0))
        }
        return WeatherSnapshot(locationLabel, curTemp, feels, humidity, wind, aqiVal, curIcon, curDesc, days, SimpleDateFormat("HH:mm", Locale.US).format(Date()))
    }

    private fun decodeWmo(code: Int): Pair<String, String> = when (code) {
        0 -> "☀" to "Trời quang"
        1, 2 -> "⛅" to "Ít mây"
        3 -> "☁" to "Nhiều mây"
        45, 48 -> "🌫" to "Sương mù"
        51, 53, 55, 61, 63 -> "🌦" to "Mưa nhẹ"
        65, 80, 81, 82 -> "🌧" to "Mưa rào"
        95, 96, 99 -> "⛈" to "Mưa dông"
        else -> "⛅" to "Mây rải rác"
    }

    fun formatTemp(tempC: Int, useF: Boolean): String = if (useF) "${(tempC * 9 / 5) + 32}°F" else "$tempC°C"
}
