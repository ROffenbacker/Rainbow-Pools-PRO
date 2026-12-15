package com.example.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class WeatherAlertSeverity(val rank: Int, val label: String) {
    EXTREME(4, "EXTREME"),
    SEVERE(3, "SEVERE"),
    MODERATE(2, "MODERATE"),
    MINOR(1, "ADVISORY");

    companion object {
        fun fromNws(raw: String?): WeatherAlertSeverity {
            return when (raw?.trim()?.lowercase(Locale.US)) {
                "extreme" -> EXTREME
                "severe" -> SEVERE
                "moderate" -> MODERATE
                else -> MINOR
            }
        }
    }
}

data class WeatherAlertItem(
    val id: String,
    val event: String,
    val severity: WeatherAlertSeverity,
    val urgency: String,
    val headline: String,
    val description: String,
    val instruction: String,
    val areaDesc: String,
    val expiresDisplay: String
) {
    val isMajor: Boolean
        get() = severity.rank >= WeatherAlertSeverity.MODERATE.rank ||
            event.contains("warning", ignoreCase = true) ||
            event.contains("watch", ignoreCase = true) ||
            event.contains("advisory", ignoreCase = true) ||
            event.contains("hurricane", ignoreCase = true) ||
            event.contains("tropical", ignoreCase = true) ||
            event.contains("tornado", ignoreCase = true) ||
            event.contains("lightning", ignoreCase = true) ||
            event.contains("flood", ignoreCase = true)
}

data class LiveWeatherSnapshot(
    val latitude: Double,
    val longitude: Double,
    val locationLabel: String,
    val temperatureF: Int,
    val feelsLikeF: Int,
    val highF: Int?,
    val lowF: Int?,
    val humidityPct: Int,
    val windMph: Int,
    val windGustsMph: Int,
    val rainChancePct: Int?,
    val uvIndexMax: Double?,
    val weatherCode: Int,
    val isDay: Boolean,
    val conditionLabel: String,
    val conditionEmoji: String,
    val alerts: List<WeatherAlertItem>,
    val fetchedAtMillis: Long
) {
    val majorAlerts: List<WeatherAlertItem>
        get() = alerts.filter { it.isMajor }.sortedByDescending { it.severity.rank }

    val shortHeaderNote: String
        get() {
            val rainSuffix = rainChancePct?.takeIf { it >= 25 }?.let { " • $it% rain" } ?: ""
            return "$conditionEmoji ${temperatureF}°F • $conditionLabel$rainSuffix"
        }

    val poolsideSafetyNote: String
        get() = when {
            majorAlerts.isNotEmpty() -> "${majorAlerts.first().event} active — check radar before outdoor chemical/deck work."
            weatherCode in setOf(95, 96, 99) -> "Thunderstorms nearby — pause metal pole skimming & wait out lightning."
            windGustsMph >= 25 -> "Gusty winds (${windGustsMph} mph) — expect heavier surface debris & skim load."
            (rainChancePct ?: 0) >= 60 -> "High rain chance (${rainChancePct}%) — monitor sanitizer dilution & overflow."
            (uvIndexMax ?: 0.0) >= 8.0 -> "High UV (${uvIndexMax?.roundToInt()}) — verify CYA stabilizer to prevent chlorine burn-off."
            else -> "Good poolside route conditions across $locationLabel."
        }
}

object LiveWeatherService {
    private const val CACHE_TTL_MS = 10 * 60 * 1000L
    private const val HTTP_TIMEOUT_MS = 8000
    private const val NWS_USER_AGENT = "RainbowPoolsCRM/1.0 (dispatch@rainbowpoolsunlimited.com)"

    @Volatile
    private var cachedSnapshot: LiveWeatherSnapshot? = null

    fun formatGreetingWithDate(nowMillis: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val greeting = when {
            hour < 12 -> "Good Morning"
            hour < 17 -> "Good Afternoon"
            else -> "Good Evening"
        }
        val dateStr = SimpleDateFormat("EEE, MMM d", Locale.US).format(Date(nowMillis))
        return "$greeting • $dateStr"
    }

    fun describeWmoCode(code: Int, isDay: Boolean): Pair<String, String> {
        return when (code) {
            0 -> if (isDay) "Clear" to "☀️" else "Clear" to "🌙"
            1 -> if (isDay) "Mostly Clear" to "🌤️" else "Mostly Clear" to "🌙"
            2 -> if (isDay) "Partly Cloudy" to "⛅" else "Partly Cloudy" to "☁️"
            3 -> "Overcast" to "☁️"
            45, 48 -> "Foggy" to "🌫️"
            51, 53, 55 -> "Drizzle" to "🌦️"
            56, 57 -> "Freezing Drizzle" to "🌧️"
            61, 63 -> "Rain" to "🌧️"
            65 -> "Heavy Rain" to "🌧️"
            66, 67 -> "Freezing Rain" to "🌧️"
            71, 73, 75, 77 -> "Snow" to "❄️"
            80, 81 -> "Showers" to "🌦️"
            82 -> "Heavy Showers" to "⛈️"
            85, 86 -> "Snow Showers" to "❄️"
            95 -> "Thunderstorm" to "⛈️"
            96, 99 -> "Severe Storm" to "⛈️"
            else -> if (isDay) "Fair" to "⛅" else "Fair" to "🌙"
        }
    }

    suspend fun fetchLiveWeather(
        latitude: Double,
        longitude: Double,
        locationLabel: String = "Seffner / Tampa Bay, FL",
        forceRefresh: Boolean = false
    ): Result<LiveWeatherSnapshot> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cached = cachedSnapshot
        if (!forceRefresh && cached != null &&
            (now - cached.fetchedAtMillis) < CACHE_TTL_MS &&
            kotlin.math.abs(cached.latitude - latitude) < 0.05 &&
            kotlin.math.abs(cached.longitude - longitude) < 0.05
        ) {
            return@withContext Result.success(cached)
        }

        try {
            val latStr = String.format(Locale.US, "%.4f", latitude)
            val lonStr = String.format(Locale.US, "%.4f", longitude)

            val (forecastJson, alertsList) = coroutineScope {
                val forecastDeferred = async {
                    val url = "https://api.open-meteo.com/v1/forecast" +
                        "?latitude=$latStr&longitude=$lonStr" +
                        "&current=temperature_2m,relative_humidity_2m,apparent_temperature,precipitation,weather_code,wind_speed_10m,wind_gusts_10m,is_day" +
                        "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max,uv_index_max" +
                        "&temperature_unit=fahrenheit&wind_speed_unit=mph&precipitation_unit=inch&timezone=auto&forecast_days=1"
                    httpGetJson(url, sendNwsHeaders = false)
                }
                val alertsDeferred = async {
                    runCatching {
                        val nwsUrl = "https://api.weather.gov/alerts/active?point=$latStr,$lonStr"
                        val rawAlerts = httpGetJson(nwsUrl, sendNwsHeaders = true)
                        parseNwsAlerts(rawAlerts)
                    }.getOrDefault(emptyList())
                }
                forecastDeferred.await() to alertsDeferred.await()
            }

            val current = forecastJson.getJSONObject("current")
            val daily = forecastJson.optJSONObject("daily")
            val weatherCode = current.optInt("weather_code", 0)
            val isDay = current.optInt("is_day", 1) == 1
            val (conditionLabel, conditionEmoji) = describeWmoCode(weatherCode, isDay)

            val highF = daily?.optJSONArray("temperature_2m_max")?.takeIf { it.length() > 0 && !it.isNull(0) }
                ?.optDouble(0)?.roundToInt()
            val lowF = daily?.optJSONArray("temperature_2m_min")?.takeIf { it.length() > 0 && !it.isNull(0) }
                ?.optDouble(0)?.roundToInt()
            val rainChance = daily?.optJSONArray("precipitation_probability_max")?.takeIf { it.length() > 0 && !it.isNull(0) }
                ?.optInt(0)
            val uvMax = daily?.optJSONArray("uv_index_max")?.takeIf { it.length() > 0 && !it.isNull(0) }
                ?.optDouble(0)?.takeIf { it.isFinite() }

            val snapshot = LiveWeatherSnapshot(
                latitude = latitude,
                longitude = longitude,
                locationLabel = locationLabel,
                temperatureF = current.optDouble("temperature_2m", 75.0).roundToInt(),
                feelsLikeF = current.optDouble("apparent_temperature", current.optDouble("temperature_2m", 75.0)).roundToInt(),
                highF = highF,
                lowF = lowF,
                humidityPct = current.optDouble("relative_humidity_2m", 0.0).roundToInt(),
                windMph = current.optDouble("wind_speed_10m", 0.0).roundToInt(),
                windGustsMph = current.optDouble("wind_gusts_10m", 0.0).roundToInt(),
                rainChancePct = rainChance,
                uvIndexMax = uvMax,
                weatherCode = weatherCode,
                isDay = isDay,
                conditionLabel = conditionLabel,
                conditionEmoji = conditionEmoji,
                alerts = alertsList,
                fetchedAtMillis = now
            )
            cachedSnapshot = snapshot
            Result.success(snapshot)
        } catch (e: Exception) {
            if (cached != null) {
                Result.success(cached)
            } else {
                Result.failure(e)
            }
        }
    }

    internal fun parseNwsAlerts(root: JSONObject): List<WeatherAlertItem> {
        val features = root.optJSONArray("features") ?: return emptyList()
        val list = mutableListOf<WeatherAlertItem>()
        for (i in 0 until features.length()) {
            val feature = features.optJSONObject(i) ?: continue
            val props = feature.optJSONObject("properties") ?: continue
            val status = props.optString("status", "Actual")
            if (status.equals("Test", ignoreCase = true) || status.equals("Exercise", ignoreCase = true)) continue
            val event = props.optString("event", "").trim()
            if (event.isBlank()) continue
            val id = feature.optString("id").ifBlank { props.optString("id", "nws_$i") }
            val severity = WeatherAlertSeverity.fromNws(props.optString("severity"))
            val urgency = props.optString("urgency", "").trim()
            val headline = props.optString("headline", "").trim().ifBlank { event }
            val description = props.optString("description", "").trim()
            val instruction = props.optString("instruction", "").trim()
            val areaDesc = props.optString("areaDesc", "").trim()
            val rawExpires = props.optString("ends").ifBlank { props.optString("expires", "") }
            list.add(
                WeatherAlertItem(
                    id = id,
                    event = event,
                    severity = severity,
                    urgency = urgency,
                    headline = headline,
                    description = description,
                    instruction = instruction,
                    areaDesc = areaDesc,
                    expiresDisplay = formatIsoTimeShort(rawExpires)
                )
            )
        }
        return list.sortedByDescending { it.severity.rank }
    }

    private fun formatIsoTimeShort(iso: String): String {
        val trimmed = iso.trim()
        if (trimmed.isEmpty()) return ""
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ssZ",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
        for (p in patterns) {
            try {
                val parsed = SimpleDateFormat(p, Locale.US).parse(trimmed)
                if (parsed != null) {
                    return SimpleDateFormat("EEE h:mm a", Locale.US).format(parsed)
                }
            } catch (_: Exception) {
                // try next pattern
            }
        }
        return trimmed.take(16)
    }

    private const val MAX_WEATHER_RESPONSE_BYTES = 512 * 1024

    private fun httpGetJson(urlString: String, sendNwsHeaders: Boolean): JSONObject {
        val parsedUrl = URL(urlString)
        require(parsedUrl.protocol.equals("https", ignoreCase = true)) {
            "Only HTTPS weather endpoints are permitted"
        }
        val conn = (parsedUrl.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = HTTP_TIMEOUT_MS
            readTimeout = HTTP_TIMEOUT_MS
            if (sendNwsHeaders) {
                setRequestProperty("User-Agent", NWS_USER_AGENT)
                setRequestProperty("Accept", "application/geo+json")
            } else {
                setRequestProperty("Accept", "application/json")
            }
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    total += read
                    if (total > MAX_WEATHER_RESPONSE_BYTES) {
                        throw IllegalStateException("Weather response exceeded size limit")
                    }
                    out.write(buf, 0, read)
                }
                out.toString(Charsets.UTF_8.name())
            }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }
}
