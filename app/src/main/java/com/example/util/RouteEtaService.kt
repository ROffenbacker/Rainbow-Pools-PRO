package com.example.util

import com.example.BuildConfig
import com.example.data.model.Customer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

enum class TrafficCondition {
    LIGHT,
    MODERATE,
    HEAVY,
    UNKNOWN
}

enum class EtaSource {
    GOOGLE_ROUTES_TRAFFIC,
    GOOGLE_DIRECTIONS_TRAFFIC,
    GPS_ESTIMATE_NO_KEY,
    GPS_ESTIMATE_OFFLINE;

    val isLiveTraffic: Boolean
        get() = this == GOOGLE_ROUTES_TRAFFIC || this == GOOGLE_DIRECTIONS_TRAFFIC
}

data class StopEtaInfo(
    val customerId: String,
    val stopNumber: Int,
    val legDistanceMiles: Double,
    val legDriveMinutes: Int,
    val legStaticDriveMinutes: Int,
    val legTrafficDelayMinutes: Int,
    val cumulativeDriveMinutes: Int,
    val estimatedArrivalMillis: Long,
    val formattedEta: String,
    val trafficCondition: TrafficCondition,
    val isFromLiveTraffic: Boolean
)

data class RouteEtaResult(
    val stopEtasByCustomerId: Map<String, StopEtaInfo>,
    val orderedStopEtas: List<StopEtaInfo>,
    val totalRemainingDriveMinutes: Int,
    val totalTrafficDelayMinutes: Int,
    val totalRemainingMiles: Double,
    val finalArrivalMillis: Long?,
    val formattedFinalEta: String?,
    val source: EtaSource,
    val originLat: Double,
    val originLon: Double,
    val originLabel: String,
    val originIsLiveGps: Boolean,
    val calculatedAtMillis: Long,
    val statusMessage: String? = null
)

internal data class ParsedRouteLeg(
    val distanceMeters: Long,
    val trafficDurationSeconds: Long,
    val staticDurationSeconds: Long
)

/**
 * Calculates traffic-aware Estimated Time of Arrival (ETA) for each remaining stop on a route
 * starting from the technician's live GPS location (or route start depot when GPS is unavailable).
 *
 * Uses Google Maps Routes API v2 (`TRAFFIC_AWARE` with `departureTime`) as primary and
 * automatically falls back to Google Maps Directions API (`departure_time=now&traffic_model=best_guess`)
 * if Routes API v2 is not enabled on the project's `MAPS_API_KEY`.
 */
object RouteEtaService {

    const val DEFAULT_SERVICE_MINUTES_PER_STOP: Int = 15
    private const val ROUTES_API_ENDPOINT = "https://routes.googleapis.com/directions/v2:computeRoutes"
    private const val DIRECTIONS_API_ENDPOINT = "https://maps.googleapis.com/maps/api/directions/json"
    private const val MAX_STOPS_PER_BATCH = 24
    private const val CACHE_TTL_MS = 120_000L
    private const val METERS_PER_MILE = 1609.344

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private data class CachedEtaEntry(
        val result: RouteEtaResult,
        val cachedAtMillis: Long
    )

    private val cache = ConcurrentHashMap<String, CachedEtaEntry>()

    fun resolveMapsApiKey(): String {
        val candidates = listOf(
            BuildConfig.MAPS_API_KEY,
            BuildConfig.OPTIONAL_MAPS_API_KEY
        )
        return candidates
            .map { it.trim() }
            .firstOrNull { key -> isUsableApiKey(key) }
            ?: ""
    }

    internal fun isUsableApiKey(key: String): Boolean {
        val trimmed = key.trim()
        return trimmed.isNotBlank() &&
            !trimmed.equals("MY_MAPS_API_KEY", ignoreCase = true) &&
            !trimmed.equals("UNCONFIGURED", ignoreCase = true) &&
            !trimmed.startsWith("YOUR_", ignoreCase = true)
    }

    fun clearCache() {
        cache.clear()
    }

    internal fun buildCacheKey(
        originLat: Double,
        originLon: Double,
        remainingStops: List<Customer>,
        hasApiKey: Boolean,
        serviceMinutesPerStop: Int
    ): String {
        // Bucket origin to ~110m (0.001 deg) so minor GPS drift doesn't spam Google Maps API
        val latBucket = (originLat * 1000.0).roundToInt()
        val lonBucket = (originLon * 1000.0).roundToInt()
        val stopsKey = remainingStops.joinToString(",") {
            "${it.id}:${(it.latitude * 10000.0).roundToInt()}:${(it.longitude * 10000.0).roundToInt()}"
        }
        return "$latBucket,$lonBucket|$hasApiKey|$serviceMinutesPerStop|$stopsKey"
    }

    suspend fun fetchRouteEtas(
        originLat: Double,
        originLon: Double,
        originLabel: String,
        originIsLiveGps: Boolean,
        stops: List<Customer>,
        completedCustomerIds: Set<String> = emptySet(),
        stopNumbersById: Map<String, Int> = emptyMap(),
        serviceMinutesPerStop: Int = DEFAULT_SERVICE_MINUTES_PER_STOP,
        forceRefresh: Boolean = false,
        apiKeyOverride: String? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): RouteEtaResult {
        val remainingStops = stops.filter { cust ->
            cust.isActive &&
                cust.id !in completedCustomerIds &&
                hasUsableCoordinates(cust.latitude, cust.longitude)
        }

        if (remainingStops.isEmpty() || !hasUsableCoordinates(originLat, originLon)) {
            return RouteEtaResult(
                stopEtasByCustomerId = emptyMap(),
                orderedStopEtas = emptyList(),
                totalRemainingDriveMinutes = 0,
                totalTrafficDelayMinutes = 0,
                totalRemainingMiles = 0.0,
                finalArrivalMillis = null,
                formattedFinalEta = null,
                source = if (isUsableApiKey(apiKeyOverride ?: resolveMapsApiKey())) {
                    EtaSource.GOOGLE_ROUTES_TRAFFIC
                } else {
                    EtaSource.GPS_ESTIMATE_NO_KEY
                },
                originLat = originLat,
                originLon = originLon,
                originLabel = originLabel,
                originIsLiveGps = originIsLiveGps,
                calculatedAtMillis = nowMillis,
                statusMessage = null
            )
        }

        val apiKey = (apiKeyOverride ?: resolveMapsApiKey()).trim()
        val hasApiKey = isUsableApiKey(apiKey)
        val cacheKey = buildCacheKey(originLat, originLon, remainingStops, hasApiKey, serviceMinutesPerStop)

        if (!forceRefresh) {
            val cached = cache[cacheKey]
            if (cached != null && (nowMillis - cached.cachedAtMillis) < CACHE_TTL_MS) {
                return cached.result
            }
        }

        if (!hasApiKey) {
            val estimate = buildOfflineEstimateResult(
                originLat = originLat,
                originLon = originLon,
                originLabel = originLabel,
                originIsLiveGps = originIsLiveGps,
                remainingStops = remainingStops,
                stopNumbersById = stopNumbersById,
                serviceMinutesPerStop = serviceMinutesPerStop,
                source = EtaSource.GPS_ESTIMATE_NO_KEY,
                statusMessage = "Add MAPS_API_KEY in Secrets for live traffic",
                nowMillis = nowMillis
            )
            cache[cacheKey] = CachedEtaEntry(estimate, nowMillis)
            return estimate
        }

        return withContext(Dispatchers.IO) {
            try {
                val (legs, source) = fetchLegsFromGoogleMaps(
                    originLat = originLat,
                    originLon = originLon,
                    remainingStops = remainingStops,
                    apiKey = apiKey,
                    departureMillis = nowMillis,
                    serviceMinutesPerStop = serviceMinutesPerStop
                )
                if (legs.size == remainingStops.size) {
                    val liveResult = buildRouteEtaResultFromLegs(
                        legs = legs,
                        remainingStops = remainingStops,
                        stopNumbersById = stopNumbersById,
                        originLat = originLat,
                        originLon = originLon,
                        originLabel = originLabel,
                        originIsLiveGps = originIsLiveGps,
                        source = source,
                        departureMillis = nowMillis,
                        serviceMinutesPerStop = serviceMinutesPerStop,
                        statusMessage = null
                    )
                    cache[cacheKey] = CachedEtaEntry(liveResult, nowMillis)
                    liveResult
                } else {
                    buildOfflineEstimateResult(
                        originLat = originLat,
                        originLon = originLon,
                        originLabel = originLabel,
                        originIsLiveGps = originIsLiveGps,
                        remainingStops = remainingStops,
                        stopNumbersById = stopNumbersById,
                        serviceMinutesPerStop = serviceMinutesPerStop,
                        source = EtaSource.GPS_ESTIMATE_OFFLINE,
                        statusMessage = "Traffic API unavailable • Showing GPS estimate",
                        nowMillis = nowMillis
                    )
                }
            } catch (e: Exception) {
                buildOfflineEstimateResult(
                    originLat = originLat,
                    originLon = originLon,
                    originLabel = originLabel,
                    originIsLiveGps = originIsLiveGps,
                    remainingStops = remainingStops,
                    stopNumbersById = stopNumbersById,
                    serviceMinutesPerStop = serviceMinutesPerStop,
                    source = EtaSource.GPS_ESTIMATE_OFFLINE,
                    statusMessage = "Offline/API fallback • Showing GPS estimate",
                    nowMillis = nowMillis
                )
            }
        }
    }

    private fun fetchLegsFromGoogleMaps(
        originLat: Double,
        originLon: Double,
        remainingStops: List<Customer>,
        apiKey: String,
        departureMillis: Long,
        serviceMinutesPerStop: Int
    ): Pair<List<ParsedRouteLeg>, EtaSource> {
        val allLegs = mutableListOf<ParsedRouteLeg>()
        var currentOriginLat = originLat
        var currentOriginLon = originLon
        var cursorMillis = departureMillis
        var usedSource = EtaSource.GOOGLE_ROUTES_TRAFFIC
        var preferDirectionsApi = false

        val batches = remainingStops.chunked(MAX_STOPS_PER_BATCH)
        for (batch in batches) {
            var batchLegs: List<ParsedRouteLeg>? = null

            if (!preferDirectionsApi) {
                batchLegs = callGoogleRoutesApiBatch(
                    originLat = currentOriginLat,
                    originLon = currentOriginLon,
                    batchStops = batch,
                    apiKey = apiKey,
                    departureMillis = cursorMillis
                )
                if (batchLegs != null) {
                    usedSource = EtaSource.GOOGLE_ROUTES_TRAFFIC
                } else {
                    preferDirectionsApi = true
                }
            }

            if (batchLegs == null) {
                batchLegs = callGoogleDirectionsApiBatch(
                    originLat = currentOriginLat,
                    originLon = currentOriginLon,
                    batchStops = batch,
                    apiKey = apiKey,
                    departureMillis = cursorMillis
                )
                if (batchLegs != null) {
                    usedSource = EtaSource.GOOGLE_DIRECTIONS_TRAFFIC
                }
            }

            if (batchLegs == null || batchLegs.size != batch.size) {
                return emptyList<ParsedRouteLeg>() to EtaSource.GPS_ESTIMATE_OFFLINE
            }

            allLegs.addAll(batchLegs)
            batchLegs.forEach { leg ->
                cursorMillis += leg.trafficDurationSeconds * 1000L
                cursorMillis += serviceMinutesPerStop * 60_000L
            }
            val lastStop = batch.last()
            currentOriginLat = lastStop.latitude
            currentOriginLon = lastStop.longitude
        }

        return allLegs to usedSource
    }

    private fun callGoogleRoutesApiBatch(
        originLat: Double,
        originLon: Double,
        batchStops: List<Customer>,
        apiKey: String,
        departureMillis: Long
    ): List<ParsedRouteLeg>? {
        if (batchStops.isEmpty()) return emptyList()

        val destinationStop = batchStops.last()
        val intermediateStops = if (batchStops.size > 1) batchStops.dropLast(1) else emptyList()

        val payload = JSONObject().apply {
            put("origin", buildWaypointJson(originLat, originLon))
            put("destination", buildWaypointJson(destinationStop.latitude, destinationStop.longitude))
            if (intermediateStops.isNotEmpty()) {
                val arr = JSONArray()
                intermediateStops.forEach { stop ->
                    arr.put(buildWaypointJson(stop.latitude, stop.longitude))
                }
                put("intermediates", arr)
            }
            put("travelMode", "DRIVE")
            put("routingPreference", "TRAFFIC_AWARE")
            // Ensure departureTime is strictly in the future (+90s buffer) per Routes API v2 requirement
            val safeDeparture = maxOf(departureMillis, System.currentTimeMillis() + 90_000L)
            put("departureTime", formatRfc3339Utc(safeDeparture))
            put("units", "IMPERIAL")
        }

        val request = Request.Builder()
            .url(ROUTES_API_ENDPOINT)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .addHeader("X-Goog-Api-Key", apiKey)
            .addHeader(
                "X-Goog-FieldMask",
                "routes.legs.duration,routes.legs.staticDuration,routes.legs.distanceMeters,routes.duration,routes.staticDuration,routes.distanceMeters"
            )
            .build()

        return try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string().orEmpty()
                val parsed = parseRoutesApiLegs(body)
                if (parsed.size == batchStops.size) parsed else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun callGoogleDirectionsApiBatch(
        originLat: Double,
        originLon: Double,
        batchStops: List<Customer>,
        apiKey: String,
        departureMillis: Long
    ): List<ParsedRouteLeg>? {
        if (batchStops.isEmpty()) return emptyList()

        val destinationStop = batchStops.last()
        val intermediateStops = if (batchStops.size > 1) batchStops.dropLast(1) else emptyList()

        val originParam = String.format(Locale.US, "%.6f,%.6f", originLat, originLon)
        val destParam = String.format(Locale.US, "%.6f,%.6f", destinationStop.latitude, destinationStop.longitude)
        val departureSec = maxOf(departureMillis / 1000L, (System.currentTimeMillis() / 1000L) + 60L)

        val urlBuilder = StringBuilder(DIRECTIONS_API_ENDPOINT)
            .append("?origin=").append(URLEncoder.encode(originParam, "UTF-8"))
            .append("&destination=").append(URLEncoder.encode(destParam, "UTF-8"))
            .append("&mode=driving")
            .append("&departure_time=").append(departureSec)
            .append("&traffic_model=best_guess")
            .append("&units=imperial")

        if (intermediateStops.isNotEmpty()) {
            val wpValue = intermediateStops.joinToString("|") { stop ->
                String.format(Locale.US, "%.6f,%.6f", stop.latitude, stop.longitude)
            }
            urlBuilder.append("&waypoints=").append(URLEncoder.encode(wpValue, "UTF-8"))
        }
        urlBuilder.append("&key=").append(URLEncoder.encode(apiKey, "UTF-8"))

        val request = Request.Builder()
            .url(urlBuilder.toString())
            .get()
            .build()

        return try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string().orEmpty()
                val parsed = parseDirectionsApiLegs(body)
                if (parsed.size == batchStops.size) parsed else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun buildWaypointJson(lat: Double, lon: Double): JSONObject {
        return JSONObject().put(
            "location",
            JSONObject().put(
                "latLng",
                JSONObject()
                    .put("latitude", lat)
                    .put("longitude", lon)
            )
        )
    }

    internal fun parseRoutesApiLegs(jsonBody: String): List<ParsedRouteLeg> {
        if (jsonBody.isBlank()) return emptyList()
        return try {
            val root = JSONObject(jsonBody)
            val routes = root.optJSONArray("routes") ?: return emptyList()
            if (routes.length() == 0) return emptyList()
            val firstRoute = routes.getJSONObject(0)
            val legs = firstRoute.optJSONArray("legs") ?: return emptyList()
            buildList {
                for (i in 0 until legs.length()) {
                    val leg = legs.getJSONObject(i)
                    val distanceMeters = leg.optLong("distanceMeters", 0L).coerceAtLeast(0L)
                    val trafficSec = parseProtobufDurationSeconds(leg.optString("duration", ""))
                    val staticSec = parseProtobufDurationSeconds(leg.optString("staticDuration", ""))
                        .takeIf { it > 0L } ?: trafficSec
                    add(
                        ParsedRouteLeg(
                            distanceMeters = distanceMeters,
                            trafficDurationSeconds = trafficSec.coerceAtLeast(60L),
                            staticDurationSeconds = staticSec.coerceAtLeast(60L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    internal fun parseDirectionsApiLegs(jsonBody: String): List<ParsedRouteLeg> {
        if (jsonBody.isBlank()) return emptyList()
        return try {
            val root = JSONObject(jsonBody)
            val status = root.optString("status", "")
            if (!status.equals("OK", ignoreCase = true)) return emptyList()
            val routes = root.optJSONArray("routes") ?: return emptyList()
            if (routes.length() == 0) return emptyList()
            val legs = routes.getJSONObject(0).optJSONArray("legs") ?: return emptyList()
            buildList {
                for (i in 0 until legs.length()) {
                    val leg = legs.getJSONObject(i)
                    val distanceMeters = leg.optJSONObject("distance")?.optLong("value", 0L)?.coerceAtLeast(0L) ?: 0L
                    val staticSec = leg.optJSONObject("duration")?.optLong("value", 0L)?.coerceAtLeast(0L) ?: 0L
                    val trafficSec = leg.optJSONObject("duration_in_traffic")?.optLong("value", 0L)
                        ?.takeIf { it > 0L } ?: staticSec
                    add(
                        ParsedRouteLeg(
                            distanceMeters = distanceMeters,
                            trafficDurationSeconds = trafficSec.coerceAtLeast(60L),
                            staticDurationSeconds = staticSec.coerceAtLeast(60L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    internal fun parseProtobufDurationSeconds(durationStr: String): Long {
        val cleaned = durationStr.trim()
        if (!cleaned.endsWith("s")) return 0L
        val numeric = cleaned.dropLast(1).toDoubleOrNull() ?: return 0L
        return numeric.roundToInt().toLong().coerceAtLeast(0L)
    }

    internal fun classifyTraffic(trafficDurationSeconds: Long, staticDurationSeconds: Long): TrafficCondition {
        if (trafficDurationSeconds <= 0L || staticDurationSeconds <= 0L) return TrafficCondition.UNKNOWN
        val delaySeconds = (trafficDurationSeconds - staticDurationSeconds).coerceAtLeast(0L)
        val delayMinutes = (delaySeconds / 60.0).roundToInt()
        val ratio = trafficDurationSeconds.toDouble() / staticDurationSeconds.toDouble()
        return when {
            delayMinutes >= 8 || (delayMinutes >= 4 && ratio >= 1.35) -> TrafficCondition.HEAVY
            delayMinutes >= 3 || (delayMinutes >= 2 && ratio >= 1.18) -> TrafficCondition.MODERATE
            else -> TrafficCondition.LIGHT
        }
    }

    internal fun buildRouteEtaResultFromLegs(
        legs: List<ParsedRouteLeg>,
        remainingStops: List<Customer>,
        stopNumbersById: Map<String, Int>,
        originLat: Double,
        originLon: Double,
        originLabel: String,
        originIsLiveGps: Boolean,
        source: EtaSource,
        departureMillis: Long,
        serviceMinutesPerStop: Int = DEFAULT_SERVICE_MINUTES_PER_STOP,
        statusMessage: String? = null,
        timeZone: TimeZone = TimeZone.getDefault()
    ): RouteEtaResult {
        var cursorMillis = departureMillis
        var cumulativeDriveSec = 0L
        var totalTrafficDelayMin = 0
        var totalMiles = 0.0

        val orderedEtas = mutableListOf<StopEtaInfo>()
        val byCustomer = linkedMapOf<String, StopEtaInfo>()

        remainingStops.forEachIndexed { idx, customer ->
            val leg = legs.getOrNull(idx) ?: return@forEachIndexed
            if (idx > 0 && serviceMinutesPerStop > 0) {
                cursorMillis += serviceMinutesPerStop * 60_000L
            }

            val legDriveSec = leg.trafficDurationSeconds.coerceAtLeast(60L)
            val legStaticSec = leg.staticDurationSeconds.coerceAtLeast(60L)
            val legDelaySec = (legDriveSec - legStaticSec).coerceAtLeast(0L)

            cursorMillis += legDriveSec * 1000L
            cumulativeDriveSec += legDriveSec

            val legMiles = ((leg.distanceMeters / METERS_PER_MILE) * 10.0).roundToInt() / 10.0
            val legDriveMin = (legDriveSec / 60.0).roundToInt().coerceAtLeast(1)
            val legStaticMin = (legStaticSec / 60.0).roundToInt().coerceAtLeast(1)
            val legDelayMin = if (source.isLiveTraffic) (legDelaySec / 60.0).roundToInt() else 0
            val trafficCondition = if (source.isLiveTraffic) {
                classifyTraffic(legDriveSec, legStaticSec)
            } else {
                TrafficCondition.UNKNOWN
            }

            totalTrafficDelayMin += legDelayMin
            totalMiles += legMiles

            val stopNumber = stopNumbersById[customer.id] ?: customer.stopOrder.takeIf { it > 0 } ?: (idx + 1)
            val etaInfo = StopEtaInfo(
                customerId = customer.id,
                stopNumber = stopNumber,
                legDistanceMiles = legMiles,
                legDriveMinutes = legDriveMin,
                legStaticDriveMinutes = legStaticMin,
                legTrafficDelayMinutes = legDelayMin,
                cumulativeDriveMinutes = (cumulativeDriveSec / 60.0).roundToInt().coerceAtLeast(1),
                estimatedArrivalMillis = cursorMillis,
                formattedEta = formatArrivalTime(cursorMillis, timeZone),
                trafficCondition = trafficCondition,
                isFromLiveTraffic = source.isLiveTraffic
            )
            orderedEtas.add(etaInfo)
            byCustomer[customer.id] = etaInfo
        }

        val finalMillis = orderedEtas.lastOrNull()?.estimatedArrivalMillis
        return RouteEtaResult(
            stopEtasByCustomerId = byCustomer,
            orderedStopEtas = orderedEtas,
            totalRemainingDriveMinutes = (cumulativeDriveSec / 60.0).roundToInt(),
            totalTrafficDelayMinutes = totalTrafficDelayMin,
            totalRemainingMiles = (totalMiles * 10.0).roundToInt() / 10.0,
            finalArrivalMillis = finalMillis,
            formattedFinalEta = finalMillis?.let { formatArrivalTime(it, timeZone) },
            source = source,
            originLat = originLat,
            originLon = originLon,
            originLabel = originLabel,
            originIsLiveGps = originIsLiveGps,
            calculatedAtMillis = departureMillis,
            statusMessage = statusMessage
        )
    }

    internal fun buildOfflineEstimateResult(
        originLat: Double,
        originLon: Double,
        originLabel: String,
        originIsLiveGps: Boolean,
        remainingStops: List<Customer>,
        stopNumbersById: Map<String, Int>,
        serviceMinutesPerStop: Int = DEFAULT_SERVICE_MINUTES_PER_STOP,
        source: EtaSource = EtaSource.GPS_ESTIMATE_NO_KEY,
        statusMessage: String? = null,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): RouteEtaResult {
        var prevLat = originLat
        var prevLon = originLon
        val syntheticLegs = remainingStops.map { stop ->
            val roadMiles = RouteOptimizer.calculateRoadDistanceMiles(prevLat, prevLon, stop.latitude, stop.longitude).coerceAtLeast(0.1)
            val estSeconds = ((roadMiles / 28.0) * 3600.0).roundToInt().toLong().coerceAtLeast(60L)
            prevLat = stop.latitude
            prevLon = stop.longitude
            ParsedRouteLeg(
                distanceMeters = (roadMiles * METERS_PER_MILE).roundToInt().toLong(),
                trafficDurationSeconds = estSeconds,
                staticDurationSeconds = estSeconds
            )
        }
        return buildRouteEtaResultFromLegs(
            legs = syntheticLegs,
            remainingStops = remainingStops,
            stopNumbersById = stopNumbersById,
            originLat = originLat,
            originLon = originLon,
            originLabel = originLabel,
            originIsLiveGps = originIsLiveGps,
            source = source,
            departureMillis = nowMillis,
            serviceMinutesPerStop = serviceMinutesPerStop,
            statusMessage = statusMessage,
            timeZone = timeZone
        )
    }

    internal fun formatArrivalTime(epochMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val formatter = SimpleDateFormat("h:mm a", Locale.US)
        formatter.timeZone = timeZone
        return formatter.format(Date(epochMillis))
    }

    internal fun formatRfc3339Utc(epochMillis: Long): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        formatter.timeZone = TimeZone.getTimeZone("UTC")
        return formatter.format(Date(epochMillis))
    }

    internal fun hasUsableCoordinates(lat: Double, lon: Double): Boolean {
        return lat.isFinite() && lon.isFinite() &&
            !(abs(lat) < 1e-6 && abs(lon) < 1e-6) &&
            lat in -85.0..85.0 && lon in -180.0..180.0
    }
}
