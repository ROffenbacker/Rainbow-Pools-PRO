package com.example.util

import com.example.data.model.Customer
import com.example.data.model.PropertyType
import com.example.data.model.ServiceReport
import com.example.data.model.Technician
import com.example.data.model.WeeklyProgressCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Distinguishes verified road-network routing from offline circuity-estimated road distances.
 */
enum class RoutingDistanceSource(val label: String) {
    VERIFIED_ROAD_ROUTING("Verified Road Network"),
    ESTIMATED_ROAD_DISTANCE("Estimated Road (1.28x)")
}

/**
 * Indicates whether all stops on a route have verified coordinates or if any stop requires
 * address verification (rendering the overall route ETA incomplete).
 */
enum class RouteVerificationStatus(val label: String) {
    VERIFIED("Coordinates Verified"),
    NEEDS_ADDRESS_VERIFICATION("Needs Address Verification")
}

/**
 * Configurable route-end destination behavior.
 */
enum class RouteEndMode(val label: String) {
    LAST_STOP("End at Last Stop"),
    RETURN_TO_START_OR_DEPOT("Return to Start / Depot"),
    CUSTOM_DESTINATION("End at Custom Destination")
}

/**
 * Pluggable road-routing provider interface. Implementations return an (N x N) matrix of
 * road-network distances in miles for the supplied (latitude, longitude) waypoints, or null
 * when offline/unavailable so the optimizer seamlessly falls back to calibrated circuity distances.
 */
interface RoadRoutingProvider {
    suspend fun fetchRoadDistanceMatrixMiles(
        waypointsLatLon: List<Pair<Double, Double>>,
        timeoutMs: Long = 3500L
    ): Array<DoubleArray>?
}

/**
 * Production OSRM road-network provider for Tampa Bay & Florida road networks with in-memory
 * coordinate matrix caching and strict timeouts.
 */
object OsrmRoadRoutingProvider : RoadRoutingProvider {
    private const val METERS_PER_MILE = 1609.344
    private const val MAX_CACHE_ENTRIES = 64
    private val matrixCache = ConcurrentHashMap<String, Array<DoubleArray>>()

    override suspend fun fetchRoadDistanceMatrixMiles(
        waypointsLatLon: List<Pair<Double, Double>>,
        timeoutMs: Long
    ): Array<DoubleArray>? = withContext(Dispatchers.IO) {
        if (waypointsLatLon.size < 2 || waypointsLatLon.size > 80) return@withContext null
        if (waypointsLatLon.any { !RouteOptimizer.isValidCoordinate(it.first, it.second) }) {
            return@withContext null
        }

        val cacheKey = waypointsLatLon.joinToString("|") { (lat, lon) ->
            String.format(Locale.US, "%.4f,%.4f", lat, lon)
        }
        matrixCache[cacheKey]?.let { cached ->
            return@withContext cached
        }

        val coordsSegment = waypointsLatLon.joinToString(";") { (lat, lon) ->
            String.format(Locale.US, "%.5f,%.5f", lon, lat)
        }
        val endpoint = "https://router.project-osrm.org/table/v1/driving/$coordsSegment?annotations=distance"

        var connection: HttpURLConnection? = null
        try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs.toInt().coerceIn(500, 10_000)
                readTimeout = timeoutMs.toInt().coerceIn(500, 10_000)
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "RainbowPoolsCRM-Dispatch/127.0")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return@withContext null
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val root = JSONObject(body)
            if (!root.optString("code").equals("Ok", ignoreCase = true)) {
                return@withContext null
            }
            val distancesJson = root.optJSONArray("distances") ?: return@withContext null
            val n = waypointsLatLon.size
            if (distancesJson.length() != n) return@withContext null

            val matrix = Array(n) { DoubleArray(n) }
            for (i in 0 until n) {
                val row = distancesJson.optJSONArray(i) ?: return@withContext null
                if (row.length() != n) return@withContext null
                for (j in 0 until n) {
                    if (i == j) {
                        matrix[i][j] = 0.0
                    } else {
                        val meters = row.optDouble(j, Double.NaN)
                        matrix[i][j] = if (meters.isFinite() && meters >= 0.0) {
                            meters / METERS_PER_MILE
                        } else {
                            RouteOptimizer.calculateRoadDistanceMiles(
                                waypointsLatLon[i].first,
                                waypointsLatLon[i].second,
                                waypointsLatLon[j].first,
                                waypointsLatLon[j].second
                            )
                        }
                    }
                }
            }
            if (matrixCache.size >= MAX_CACHE_ENTRIES) {
                matrixCache.clear()
            }
            matrixCache[cacheKey] = matrix
            matrix
        } catch (_: Exception) {
            null
        } finally {
            runCatching { connection?.disconnect() }
        }
    }
}

/**
 * Configurable parameters for realistic pool service route scheduling, road-network distance,
 * traffic delays, breaks, daily working hours, fallback estimates, and route-end destination.
 */
data class RouteScheduleConfig(
    val roadCircuityFactor: Double = RouteOptimizer.DEFAULT_ROAD_CIRCUITY_FACTOR,
    val averageRoadSpeedMph: Double = RouteOptimizer.DEFAULT_ROAD_SPEED_MPH,
    val trafficDelayMultiplier: Double = RouteOptimizer.DEFAULT_TRAFFIC_MULTIPLIER,
    val baseResidentialServiceMinutes: Int = 25,
    val largeResidentialServiceMinutes: Int = 35,
    val poolAndSpaServiceMinutes: Int = 35,
    val commercialServiceMinutes: Int = 50,
    val lunchBreakMinutes: Int = 30,
    val restBreakMinutesPerFourHours: Int = 15,
    val shiftStartHour24: Int = 8,
    val shiftStartMinute: Int = 0,
    val maxWorkingHoursPerDay: Double = 8.0,
    val unverifiedStopFallbackMiles: Double = 4.5,
    val unverifiedStopFallbackDriveMinutes: Int = 15,
    val routeEndMode: RouteEndMode = RouteEndMode.LAST_STOP,
    val customEndLat: Double? = null,
    val customEndLon: Double? = null,
    val customEndLabel: String = "HQ Depot"
)

/**
 * Predictive service duration breakdown comparing the property-tier Standard Estimate against the
 * Historical Learned Estimate for an individual customer pool, including multi-factor diagnostics
 * (historical visits, seasonal conditions, equipment complexity, technician pace, and maintenance load).
 */
data class ServiceDurationPrediction(
    val customerId: String,
    val poolTierLabel: String,
    val standardEstimateMinutes: Int,
    val learnedEstimateMinutes: Int,
    val effectiveMinutes: Int,
    val validHistoricalRecordCount: Int,
    val excludedAbnormalRecordCount: Int,
    val usesLearnedEstimate: Boolean,
    val summaryLabel: String,
    val varianceMinutes: Int = learnedEstimateMinutes - standardEstimateMinutes,
    val seasonalAdjustmentMinutes: Int = 0,
    val equipmentComplexityMinutes: Int = 0,
    val technicianPaceAdjustmentMinutes: Int = 0,
    val maintenanceLoadMinutes: Int = 0,
    val isConsistentlyLongerThanExpected: Boolean =
        usesLearnedEstimate && (learnedEstimateMinutes - standardEstimateMinutes) >= 5,
    val factorBreakdownLabel: String = ""
)

/**
 * Standard vs. Learned service duration comparison row for one of the four canonical pool archetypes:
 * - Small residential (Standard 25 min, reference learned 18 min)
 * - Large residential (Standard 35 min, reference learned 42 min)
 * - Commercial pool (Standard 50 min, reference learned 65 min)
 * - Pool and spa (Standard 35 min, reference learned 48 min)
 */
data class PoolArchetypeDurationRow(
    val archetypeLabel: String,
    val standardEstimateMinutes: Int,
    val learnedEstimateMinutes: Int,
    val customerCount: Int,
    val historicalVisitCount: Int,
    val isEmpiricalSample: Boolean,
    val varianceMinutes: Int = learnedEstimateMinutes - standardEstimateMinutes
)

/**
 * Portfolio-wide predictive duration intelligence comparing standard estimates against
 * historical learned durations across all pool tiers and highlighting outlier accounts.
 */
data class PredictiveDurationPortfolioSummary(
    val archetypeRows: List<PoolArchetypeDurationRow>,
    val customerPredictions: List<ServiceDurationPrediction>,
    val longerThanExpectedCustomers: List<Pair<Customer, ServiceDurationPrediction>>,
    val fasterThanExpectedCustomers: List<Pair<Customer, ServiceDurationPrediction>>,
    val totalStandardMinutes: Int,
    val totalLearnedMinutes: Int
)

/**
 * Per-stop arrival, service duration, departure, and leg road-mileage estimate.
 */
data class StopScheduleEstimate(
    val customerId: String,
    val customerName: String,
    val stopSequenceNumber: Int,
    val legRoadDistanceMiles: Double,
    val legDrivingMinutes: Int,
    val legTrafficDelayMinutes: Int,
    val serviceDurationMinutes: Int,
    val breakBeforeStopMinutes: Int,
    val cumulativeElapsedMinutes: Int,
    val estimatedArrivalTimeFormatted: String,
    val estimatedDepartureTimeFormatted: String,
    val hasValidCoordinates: Boolean,
    val needsAddressVerification: Boolean = !hasValidCoordinates,
    val verificationStatusLabel: String = if (hasValidCoordinates) "Verified" else "Needs Address Verification",
    val standardServiceDurationMinutes: Int = serviceDurationMinutes,
    val learnedServiceDurationMinutes: Int = serviceDurationMinutes,
    val durationSourceLabel: String = "Standard ${serviceDurationMinutes}m",
    val isCompletedPreservedStop: Boolean = false,
    val routingSource: RoutingDistanceSource = RoutingDistanceSource.ESTIMATED_ROAD_DISTANCE
)

/**
 * Complete route optimization and schedule breakdown separating driving time, traffic delays,
 * on-site pool service time, break time, working hours, return-to-depot travel, and estimated
 * end-of-day completion time.
 */
data class RouteOptimizationResult(
    val orderedCustomers: List<Customer>,
    val totalDistanceMiles: Double,
    val estimatedDriveMinutes: Int,
    val savingsDistanceMiles: Double,
    val savingsMinutes: Int,
    val straightLineDistanceMiles: Double = totalDistanceMiles,
    val drivingMinutes: Int = estimatedDriveMinutes,
    val trafficDelayMinutes: Int = 0,
    val totalDriveWithTrafficMinutes: Int = estimatedDriveMinutes,
    val serviceMinutes: Int = orderedCustomers.size * 25,
    val standardServiceMinutes: Int = serviceMinutes,
    val learnedServiceMinutes: Int = serviceMinutes,
    val breakMinutes: Int = 0,
    val totalShiftMinutes: Int = estimatedDriveMinutes + (orderedCustomers.size * 25),
    val estimatedStartTimeFormatted: String = "8:00 AM",
    val estimatedEndOfDayTimeFormatted: String = "8:00 AM",
    val workingHoursLimitMinutes: Int = 480,
    val exceedsWorkingHours: Boolean = false,
    val invalidCoordinateCustomers: List<Customer> = emptyList(),
    val invalidCoordinateCount: Int = 0,
    val stopSchedules: List<StopScheduleEstimate> = emptyList(),
    val routingSource: RoutingDistanceSource = RoutingDistanceSource.ESTIMATED_ROAD_DISTANCE,
    val verificationStatus: RouteVerificationStatus = if (invalidCoordinateCount > 0) {
        RouteVerificationStatus.NEEDS_ADDRESS_VERIFICATION
    } else {
        RouteVerificationStatus.VERIFIED
    },
    val isEstimateIncomplete: Boolean = invalidCoordinateCount > 0,
    val verificationSummary: String = if (invalidCoordinateCount > 0) {
        "$invalidCoordinateCount stop(s) Need Address Verification • Incomplete ETA"
    } else {
        "All coordinates verified"
    },
    val preservedCompletedStopCount: Int = 0,
    val routeEndMode: RouteEndMode = RouteEndMode.LAST_STOP,
    val returnToDepotDistanceMiles: Double = 0.0,
    val returnToDepotDriveMinutes: Int = 0,
    val durationPredictionsByCustomerId: Map<String, ServiceDurationPrediction> = emptyMap(),
    val optimizationSummaryText: String = if (savingsDistanceMiles > 0.0) {
        "Saved ${String.format(Locale.US, "%.1f", savingsDistanceMiles)} mi (${savingsMinutes}m drive)"
    } else {
        "No further improvement found"
    }
)

/**
 * Independent per-technician daily dispatch route plan so multi-technician company routes
 * on the same weekday are never accidentally merged into a single route.
 */
data class TechnicianDayRoutePlan(
    val dayOfWeek: String,
    val technicianId: String,
    val technicianName: String,
    val truckNumber: String,
    val startLat: Double,
    val startLon: Double,
    val startLabel: String,
    val startAddress: String,
    val isCustomHomeStart: Boolean,
    val assignedStops: List<Customer>,
    val completedStopCount: Int,
    val optimizationResult: RouteOptimizationResult,
    val routeRevision: Long = 0L
)

/**
 * Administrator-approval-gated workload balancing recommendation comparing before-and-after
 * mileage, shift workload, and estimated end-of-day completion times across two technicians.
 */
data class WorkloadReassignmentSuggestion(
    val suggestionId: String,
    val dayOfWeek: String,
    val customer: Customer,
    val fromTechnicianId: String,
    val fromTechnicianName: String,
    val toTechnicianId: String,
    val toTechnicianName: String,
    val reason: String,
    val beforeTotalMileage: Double,
    val afterTotalMileage: Double,
    val mileageDelta: Double,
    val fromTechBeforeShiftMinutes: Int,
    val fromTechAfterShiftMinutes: Int,
    val fromTechBeforeEod: String,
    val fromTechAfterEod: String,
    val toTechBeforeShiftMinutes: Int,
    val toTechAfterShiftMinutes: Int,
    val toTechBeforeEod: String,
    val toTechAfterEod: String,
    val serviceDurationMinutes: Int,
    val requiresLeadQualification: Boolean,
    val isTargetQualified: Boolean
)

object RouteOptimizer {

    const val DEFAULT_ROAD_CIRCUITY_FACTOR = 1.28
    const val DEFAULT_ROAD_SPEED_MPH = 25.0
    const val DEFAULT_TRAFFIC_MULTIPLIER = 1.18
    const val EARTH_RADIUS_MILES = 3958.8
    const val MIN_VALID_SERVICE_MINUTES = 8
    const val MAX_VALID_SERVICE_MINUTES = 180

    @Volatile
    var roadRoutingProvider: RoadRoutingProvider = OsrmRoadRoutingProvider

    private val pairDistanceCache = ConcurrentHashMap<Long, Double>()

    /**
     * Validates that a latitude/longitude pair represents a real, finite geographic coordinate
     * and is not Null Island (0.0, 0.0) or out of bounds.
     */
    fun isValidCoordinate(lat: Double, lon: Double): Boolean {
        if (!lat.isFinite() || !lon.isFinite()) return false
        if (lat < -90.0 || lat > 90.0) return false
        if (lon < -180.0 || lon > 180.0) return false
        if (abs(lat) < 0.0001 && abs(lon) < 0.0001) return false
        return true
    }

    /**
     * Checks whether a customer record has valid geographic coordinates suitable for routing.
     */
    fun hasValidCoordinates(customer: Customer): Boolean =
        isValidCoordinate(customer.latitude, customer.longitude)

    /**
     * Calculates exact great-circle (Haversine) distance in miles between two coordinates.
     * Returns 0.0 if either coordinate is invalid. Never fabricates or caps distances.
     */
    fun calculateDistanceMiles(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        if (!isValidCoordinate(lat1, lon1) || !isValidCoordinate(lat2, lon2)) {
            return 0.0
        }
        val qLat1 = (lat1 * 100_000.0).roundToInt()
        val qLon1 = (lon1 * 100_000.0).roundToInt()
        val qLat2 = (lat2 * 100_000.0).roundToInt()
        val qLon2 = (lon2 * 100_000.0).roundToInt()
        if (qLat1 == qLat2 && qLon1 == qLon2) return 0.0

        val cacheKey = ((qLat1.toLong() and 0xFFFFL) shl 48) xor
            ((qLon1.toLong() and 0xFFFFL) shl 32) xor
            ((qLat2.toLong() and 0xFFFFL) shl 16) xor
            (qLon2.toLong() and 0xFFFFL)
        pairDistanceCache[cacheKey]?.let { cached ->
            // Verify quantized key collision safety for high precision
            val dLatCheck = Math.toRadians(lat2 - lat1)
            val dLonCheck = Math.toRadians(lon2 - lon1)
            if (abs(dLatCheck) < 0.5 && abs(dLonCheck) < 0.5) {
                val a = sin(dLatCheck / 2) * sin(dLatCheck / 2) +
                    cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                    sin(dLonCheck / 2) * sin(dLonCheck / 2)
                val c = 2 * atan2(sqrt(a.coerceIn(0.0, 1.0)), sqrt((1.0 - a).coerceIn(0.0, 1.0)))
                val exact = EARTH_RADIUS_MILES * c
                if (abs(exact - cached) < 0.001) return cached
            }
        }

        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a.coerceIn(0.0, 1.0)), sqrt((1.0 - a).coerceIn(0.0, 1.0)))
        val miles = EARTH_RADIUS_MILES * c
        if (pairDistanceCache.size < 4096) {
            pairDistanceCache[cacheKey] = miles
        }
        return miles
    }

    /**
     * Estimates actual road-network driving distance between two coordinates by applying
     * a calibrated road-winding circuity factor (default 1.28x) over validated Haversine distance.
     */
    fun calculateRoadDistanceMiles(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
        circuityFactor: Double = DEFAULT_ROAD_CIRCUITY_FACTOR
    ): Double {
        val straightMiles = calculateDistanceMiles(lat1, lon1, lat2, lon2)
        val safeFactor = if (circuityFactor.isFinite() && circuityFactor >= 1.0) circuityFactor else DEFAULT_ROAD_CIRCUITY_FACTOR
        return straightMiles * safeFactor
    }

    /**
     * Calculates total road-network path distance for a sequence of customer stops from a starting point.
     * Skips stops with invalid coordinates so bad coordinates never corrupt route mileage.
     */
    fun calculateTotalPathDistance(
        startLat: Double,
        startLon: Double,
        stops: List<Customer>,
        circuityFactor: Double = DEFAULT_ROAD_CIRCUITY_FACTOR
    ): Double {
        val validStops = stops.filter { hasValidCoordinates(it) }
        if (validStops.isEmpty()) return 0.0
        var total = if (isValidCoordinate(startLat, startLon)) {
            calculateRoadDistanceMiles(startLat, startLon, validStops[0].latitude, validStops[0].longitude, circuityFactor)
        } else {
            0.0
        }
        for (i in 0 until validStops.size - 1) {
            total += calculateRoadDistanceMiles(
                validStops[i].latitude,
                validStops[i].longitude,
                validStops[i + 1].latitude,
                validStops[i + 1].longitude,
                circuityFactor
            )
        }
        return roundToTenths(total)
    }

    /**
     * Calculates total straight-line Haversine distance for a sequence of customer stops.
     */
    fun calculateTotalStraightLineDistance(
        startLat: Double,
        startLon: Double,
        stops: List<Customer>
    ): Double {
        return calculateTotalPathDistance(startLat, startLon, stops, circuityFactor = 1.0)
    }

    /**
     * Classifies a customer pool into one of four operational service tiers:
     * - Commercial Pool (50 min standard)
     * - Pool & Spa (35 min standard)
     * - Large Residential >= 18,000 gal (35 min standard)
     * - Small Residential < 18,000 gal (25 min standard)
     */
    fun classifyPoolTierAndStandardMinutes(
        customer: Customer,
        config: RouteScheduleConfig = RouteScheduleConfig()
    ): Pair<String, Int> {
        val isCommercial = customer.propertyType.equals(PropertyType.COMMERCIAL.name, ignoreCase = true) ||
            customer.commercialFacilityName.isNotBlank() ||
            customer.poolGallons >= 35_000
        if (isCommercial) {
            return "Commercial pool" to config.commercialServiceMinutes
        }
        val combinedNotes = "${customer.equipmentNotes} ${customer.notes}".lowercase(Locale.US)
        val hasSpa = combinedNotes.contains("spa") ||
            combinedNotes.contains("hot tub") ||
            combinedNotes.contains("spillover") ||
            combinedNotes.contains("jacuzzi")
        if (hasSpa) {
            return "Pool and spa" to config.poolAndSpaServiceMinutes
        }
        if (customer.poolGallons >= 18_000) {
            return "Large residential" to config.largeResidentialServiceMinutes
        }
        return "Small residential" to config.baseResidentialServiceMinutes
    }

    /**
     * Estimates standard on-site pool service duration in minutes for a customer based on property type,
     * spa presence, and pool volume.
     */
    fun estimateStopServiceMinutes(
        customer: Customer,
        config: RouteScheduleConfig = RouteScheduleConfig()
    ): Int = classifyPoolTierAndStandardMinutes(customer, config).second

    /**
     * Evaluates equipment and property complexity overhead in minutes from customer notes and equipment specifications.
     */
    fun computeEquipmentComplexityMinutes(customer: Customer): Int {
        val combined = "${customer.equipmentNotes} ${customer.notes}".lowercase(Locale.US)
        var extraMins = 0
        if (combined.contains("de filter") || combined.contains("diatomaceous")) extraMins += 4
        if (combined.contains("heater") || combined.contains("heat pump")) extraMins += 2
        if (combined.contains("booster") || combined.contains("waterfall") || combined.contains("fountain") || combined.contains("dual pump")) {
            extraMins += 3
        }
        if (combined.contains("no screen") || combined.contains("oak") || combined.contains("heavy leaves") || combined.contains("heavy debris")) {
            extraMins += 4
        }
        if (customer.pumpRoomCode.isNotBlank()) extraMins += 4
        return extraMins.coerceIn(0, 18)
    }

    /**
     * Evaluates seasonal service duration adjustment in minutes (e.g. peak summer bather/algae load vs cool winter).
     */
    fun computeSeasonalAdjustmentMinutes(referenceTimestampMillis: Long, avgWaterTempF: Double): Int {
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = referenceTimestampMillis }
        val month0 = cal.get(java.util.Calendar.MONTH) // 0 = Jan .. 11 = Dec
        return when {
            avgWaterTempF >= 85.0 || month0 in 4..8 -> 3 // May - Sep peak Florida summer heat/UV/algae season
            avgWaterTempF in 1.0..66.0 || month0 == 11 || month0 <= 1 -> -2 // Dec - Feb winter maintenance
            else -> 0
        }
    }

    /**
     * Calculates the predictive service duration for an individual customer using historical
     * ServiceReport records, seasonal conditions, equipment complexity, technician experience,
     * and additional maintenance requirements, while excluding abnormal or incomplete records (< 8m or > 180m)
     * and falling back to configurable standard estimates when historical data is insufficient.
     */
    fun predictStopServiceDuration(
        customer: Customer,
        historicalReports: List<ServiceReport>,
        config: RouteScheduleConfig = RouteScheduleConfig(),
        allTechnicians: List<Technician> = emptyList()
    ): ServiceDurationPrediction {
        val (tierLabel, standardMins) = classifyPoolTierAndStandardMinutes(customer, config)
        val equipMins = computeEquipmentComplexityMinutes(customer)
        val customerReports = historicalReports
            .filter { it.customerId == customer.id }
            .sortedByDescending { it.serviceTimestamp }

        val assignedTech = allTechnicians.firstOrNull {
            (customer.assignedTechnicianId.isNotBlank() && it.id.equals(customer.assignedTechnicianId, ignoreCase = true)) ||
                WeeklyProgressCalculator.matchesTechnician(it.name, customer.assignedTechnician)
        }
        val techPaceAdj = if (assignedTech?.isLead == true) -2 else 0

        if (customerReports.isEmpty()) {
            val factorText = buildList {
                add("Standard ${standardMins}m ($tierLabel)")
                if (equipMins > 0) add("+${equipMins}m equipment")
                if (techPaceAdj != 0) add("${techPaceAdj}m lead tech pace")
            }.joinToString(" • ")
            return ServiceDurationPrediction(
                customerId = customer.id,
                poolTierLabel = tierLabel,
                standardEstimateMinutes = standardMins,
                learnedEstimateMinutes = standardMins,
                effectiveMinutes = standardMins,
                validHistoricalRecordCount = 0,
                excludedAbnormalRecordCount = 0,
                usesLearnedEstimate = false,
                summaryLabel = "Standard ${standardMins}m ($tierLabel)",
                varianceMinutes = 0,
                seasonalAdjustmentMinutes = 0,
                equipmentComplexityMinutes = equipMins,
                technicianPaceAdjustmentMinutes = techPaceAdj,
                maintenanceLoadMinutes = 0,
                isConsistentlyLongerThanExpected = false,
                factorBreakdownLabel = factorText
            )
        }

        // Precompute same-day sequential report intervals per technician so visits without
        // explicit serviceDurationMinutes can still derive realistic on-site duration when valid
        val sameTechIntervalById = mutableMapOf<String, Int>()
        val reportsByTech = historicalReports.groupBy { it.technicianName.trim().lowercase(Locale.US) }
        for ((_, techReps) in reportsByTech) {
            val sorted = techReps.sortedBy { it.serviceTimestamp }
            for (i in 1 until sorted.size) {
                val prev = sorted[i - 1]
                val curr = sorted[i]
                val deltaMins = ((curr.serviceTimestamp - prev.serviceTimestamp) / 60_000L).toInt()
                // Subtract typical 8-minute inter-stop drive when two stops occur on the same shift
                if (deltaMins in 14..150) {
                    sameTechIntervalById[curr.id] = (deltaMins - 8).coerceIn(MIN_VALID_SERVICE_MINUTES, MAX_VALID_SERVICE_MINUTES)
                }
            }
        }

        val validSamples = mutableListOf<Double>()
        var excludedCount = 0
        var backwashOrHeavyMaintHits = 0
        var tempSum = 0.0
        var tempCount = 0

        for (report in customerReports.take(24)) {
            val explicitMins = report.serviceDurationMinutes
            // Check for abnormal or incomplete service records
            val isChemistryValid = report.pH.isFinite() && report.pH in 5.5..9.5 &&
                report.freeChlorine.isFinite() && report.freeChlorine in 0.0..35.0
            val checklistCount = listOf(
                report.skimmerBasketsEmptied,
                report.pumpBasketEmptied,
                report.surfaceSkimmed,
                report.wallsBrushed,
                report.vacuumedOrRoboticChecked,
                report.equipmentInspected
            ).count { it }

            if (report.waterTempF in 40..108) {
                tempSum += report.waterTempF
                tempCount++
            }
            if (report.filterBackwashed ||
                report.waterClarity.contains("Algae", ignoreCase = true) ||
                report.waterClarity.contains("Cloudy", ignoreCase = true) ||
                report.shockLbs >= 1.0 ||
                report.algaecideOz >= 8.0
            ) {
                backwashOrHeavyMaintHits++
            }

            if (explicitMins > 0) {
                if (explicitMins in MIN_VALID_SERVICE_MINUTES..MAX_VALID_SERVICE_MINUTES && isChemistryValid) {
                    validSamples.add(explicitMins.toDouble())
                } else {
                    excludedCount++
                }
                continue
            }

            // If record has neither valid chemistry nor minimal checklist completion, exclude as incomplete
            if (!isChemistryValid || checklistCount < 2) {
                excludedCount++
                continue
            }

            val intervalMins = sameTechIntervalById[report.id]
            val workloadDerivedMins = run {
                var mins = standardMins.toDouble() + equipMins.toDouble() + techPaceAdj.toDouble()
                if (report.filterBackwashed) mins += 10.0
                if (report.waterClarity.contains("Algae", ignoreCase = true) ||
                    report.waterClarity.contains("Cloudy", ignoreCase = true)
                ) {
                    mins += 14.0
                }
                if (report.shockLbs >= 1.0 || report.algaecideOz >= 8.0 || report.liquidChlorineOz >= 96.0) {
                    mins += 6.0
                }
                if (report.waterTempF >= 84) {
                    mins += 3.0
                }
                if (checklistCount == 6 && report.liquidChlorineOz == 0.0 && report.muriaticAcidOz == 0.0 && !report.filterBackwashed && standardMins == 25) {
                    // Clean maintenance visit on a small residential pool
                    mins -= 4.0
                }
                mins.coerceIn(MIN_VALID_SERVICE_MINUTES.toDouble(), MAX_VALID_SERVICE_MINUTES.toDouble())
            }

            val sampleMins = if (intervalMins != null) {
                (intervalMins * 0.65) + (workloadDerivedMins * 0.35)
            } else {
                workloadDerivedMins
            }

            if (sampleMins in MIN_VALID_SERVICE_MINUTES.toDouble()..MAX_VALID_SERVICE_MINUTES.toDouble()) {
                validSamples.add(sampleMins)
            } else {
                excludedCount++
            }
        }

        if (validSamples.isEmpty()) {
            return ServiceDurationPrediction(
                customerId = customer.id,
                poolTierLabel = tierLabel,
                standardEstimateMinutes = standardMins,
                learnedEstimateMinutes = standardMins,
                effectiveMinutes = standardMins,
                validHistoricalRecordCount = 0,
                excludedAbnormalRecordCount = excludedCount,
                usesLearnedEstimate = false,
                summaryLabel = "Standard ${standardMins}m ($tierLabel)",
                varianceMinutes = 0,
                seasonalAdjustmentMinutes = 0,
                equipmentComplexityMinutes = equipMins,
                technicianPaceAdjustmentMinutes = techPaceAdj,
                maintenanceLoadMinutes = 0,
                isConsistentlyLongerThanExpected = false,
                factorBreakdownLabel = "Standard ${standardMins}m ($tierLabel)"
            )
        }

        // Recency-weighted historical average + Empirical Bayes shrinkage toward standard tier prior
        var weightedSum = 0.0
        var weightTotal = 0.0
        validSamples.forEachIndexed { idx, sample ->
            val recencyWeight = 1.0 / (1.0 + idx * 0.25)
            weightedSum += sample * recencyWeight
            weightTotal += recencyWeight
        }
        val historicalMean = if (weightTotal > 0.0) weightedSum / weightTotal else standardMins.toDouble()
        val n = validSamples.size
        val empiricalBayesWeight = min(0.88, n.toDouble() / (n.toDouble() + 1.5))
        val blendedMins = ((historicalMean * empiricalBayesWeight) + (standardMins * (1.0 - empiricalBayesWeight)))
            .roundToInt()
            .coerceIn(MIN_VALID_SERVICE_MINUTES, MAX_VALID_SERVICE_MINUTES)

        val rawLearnedMins = historicalMean.roundToInt().coerceIn(MIN_VALID_SERVICE_MINUTES, MAX_VALID_SERVICE_MINUTES)
        val latestTs = customerReports.firstOrNull()?.serviceTimestamp ?: System.currentTimeMillis()
        val avgTemp = if (tempCount > 0) tempSum / tempCount else 78.0
        val seasonalAdj = computeSeasonalAdjustmentMinutes(latestTs, avgTemp)
        val maintLoadMins = if (n > 0) ((backwashOrHeavyMaintHits.toDouble() / n.toDouble()) * 8.0).roundToInt() else 0
        val variance = rawLearnedMins - standardMins

        val factorBreakdown = buildList {
            add("$n historical visit${if (n == 1) "" else "s"}")
            if (equipMins > 0) add("+${equipMins}m equipment")
            if (maintLoadMins > 0) add("+${maintLoadMins}m filter/chem load")
            if (seasonalAdj != 0) add("${if (seasonalAdj > 0) "+$seasonalAdj" else "$seasonalAdj"}m seasonal")
            if (techPaceAdj != 0) add("${techPaceAdj}m tech experience")
        }.joinToString(" • ")

        return ServiceDurationPrediction(
            customerId = customer.id,
            poolTierLabel = tierLabel,
            standardEstimateMinutes = standardMins,
            learnedEstimateMinutes = rawLearnedMins,
            effectiveMinutes = blendedMins,
            validHistoricalRecordCount = n,
            excludedAbnormalRecordCount = excludedCount,
            usesLearnedEstimate = true,
            summaryLabel = "Standard ${standardMins}m • Learned ${blendedMins}m ($n visit${if (n == 1) "" else "s"})",
            varianceMinutes = variance,
            seasonalAdjustmentMinutes = seasonalAdj,
            equipmentComplexityMinutes = equipMins,
            technicianPaceAdjustmentMinutes = techPaceAdj,
            maintenanceLoadMinutes = maintLoadMins,
            isConsistentlyLongerThanExpected = variance >= 5,
            factorBreakdownLabel = factorBreakdown
        )
    }

    /**
     * Generates a portfolio-wide comparison of Standard Estimate vs. Historical Learned Estimate
     * across the four canonical pool archetypes (`Small residential`, `Large residential`,
     * `Commercial pool`, `Pool and spa`) and identifies individual customers taking consistently
     * longer or shorter than their standard tier estimate.
     */
    fun summarizePortfolioServiceDurations(
        customers: List<Customer>,
        historicalReports: List<ServiceReport>,
        config: RouteScheduleConfig = RouteScheduleConfig(),
        allTechnicians: List<Technician> = emptyList()
    ): PredictiveDurationPortfolioSummary {
        val activeCustomers = customers.filter { it.isActive }
        val predictionsByCustomer = activeCustomers.map { customer ->
            customer to predictStopServiceDuration(customer, historicalReports, config, allTechnicians)
        }

        // Reference archetype benchmarks when an archetype has 0 recorded historical visits yet
        val archetypeDefinitions = listOf(
            Triple("Small residential", config.baseResidentialServiceMinutes, 18),
            Triple("Large residential", config.largeResidentialServiceMinutes, 42),
            Triple("Commercial pool", config.commercialServiceMinutes, 65),
            Triple("Pool and spa", config.poolAndSpaServiceMinutes, 48)
        )

        val archetypeRows = archetypeDefinitions.map { (label, standardMins, referenceLearnedMins) ->
            val matching = predictionsByCustomer.filter { (_, pred) ->
                pred.poolTierLabel.equals(label, ignoreCase = true)
            }
            val empiricalMatching = matching.filter { (_, pred) -> pred.usesLearnedEstimate && pred.validHistoricalRecordCount > 0 }
            val totalVisits = matching.sumOf { (_, pred) -> pred.validHistoricalRecordCount }
            val learnedMins = if (empiricalMatching.isNotEmpty()) {
                empiricalMatching.map { (_, pred) -> pred.learnedEstimateMinutes }.average().roundToInt()
            } else {
                referenceLearnedMins
            }
            PoolArchetypeDurationRow(
                archetypeLabel = label,
                standardEstimateMinutes = standardMins,
                learnedEstimateMinutes = learnedMins,
                customerCount = matching.size,
                historicalVisitCount = totalVisits,
                isEmpiricalSample = empiricalMatching.isNotEmpty()
            )
        }

        val longerOutliers = predictionsByCustomer
            .filter { (_, pred) -> pred.isConsistentlyLongerThanExpected || (pred.effectiveMinutes - pred.standardEstimateMinutes) >= 5 }
            .sortedByDescending { (_, pred) -> pred.learnedEstimateMinutes - pred.standardEstimateMinutes }

        val fasterOutliers = predictionsByCustomer
            .filter { (_, pred) -> pred.usesLearnedEstimate && (pred.standardEstimateMinutes - pred.learnedEstimateMinutes) >= 4 }
            .sortedByDescending { (_, pred) -> pred.standardEstimateMinutes - pred.learnedEstimateMinutes }

        val totalStd = predictionsByCustomer.sumOf { (_, pred) -> pred.standardEstimateMinutes }
        val totalLearned = predictionsByCustomer.sumOf { (_, pred) -> pred.effectiveMinutes }

        return PredictiveDurationPortfolioSummary(
            archetypeRows = archetypeRows,
            customerPredictions = predictionsByCustomer.map { it.second },
            longerThanExpectedCustomers = longerOutliers,
            fasterThanExpectedCustomers = fasterOutliers,
            totalStandardMinutes = totalStd,
            totalLearnedMinutes = totalLearned
        )
    }

    /**
     * Formats minutes from midnight (e.g. 480 -> "8:00 AM", 945 -> "3:45 PM").
     */
    fun formatTimeOfDay(totalMinutesFromMidnight: Int): String {
        val normalized = ((totalMinutesFromMidnight % 1440) + 1440) % 1440
        val hour24 = normalized / 60
        val minute = normalized % 60
        val amPm = if (hour24 < 12) "AM" else "PM"
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format(Locale.US, "%d:%02d %s", hour12, minute, amPm)
    }

    /**
     * Formats a duration in minutes as a human-readable string (e.g. "6h 45m" or "42m").
     */
    fun formatDurationHoursMinutes(totalMinutes: Int): String {
        val safe = totalMinutes.coerceAtLeast(0)
        val hours = safe / 60
        val mins = safe % 60
        return if (hours > 0) {
            if (mins > 0) "${hours}h ${mins}m" else "${hours}h"
        } else {
            "${mins}m"
        }
    }

    /**
     * Builds an (N + 1) x (N + 1) road-distance matrix where index 0 is the anchor start coordinate
     * and indices 1..N correspond to `stops[0..N-1]`.
     */
    fun buildRoadDistanceMatrix(
        anchorLat: Double,
        anchorLon: Double,
        stops: List<Customer>,
        circuityFactor: Double = DEFAULT_ROAD_CIRCUITY_FACTOR,
        externalRoadMatrix: Array<DoubleArray>? = null
    ): Array<DoubleArray> {
        val n = stops.size
        if (externalRoadMatrix != null &&
            externalRoadMatrix.size == n + 1 &&
            externalRoadMatrix.all { it.size == n + 1 }
        ) {
            return externalRoadMatrix
        }

        val matrix = Array(n + 1) { DoubleArray(n + 1) }
        val validAnchor = isValidCoordinate(anchorLat, anchorLon)
        for (i in 0 until n) {
            val d0 = if (validAnchor) {
                calculateRoadDistanceMiles(anchorLat, anchorLon, stops[i].latitude, stops[i].longitude, circuityFactor)
            } else {
                0.0
            }
            matrix[0][i + 1] = d0
            matrix[i + 1][0] = d0
            for (j in i + 1 until n) {
                val dij = calculateRoadDistanceMiles(
                    stops[i].latitude,
                    stops[i].longitude,
                    stops[j].latitude,
                    stops[j].longitude,
                    circuityFactor
                )
                matrix[i + 1][j + 1] = dij
                matrix[j + 1][i + 1] = dij
            }
        }
        return matrix
    }

    /**
     * Solves Nearest-Neighbor + O(1)-delta 2-Opt local search using a precomputed (N + 1) x (N + 1)
     * distance matrix. Never allocates intermediate lists or recalculates full path distances
     * inside the 2-Opt inner loop.
     */
    private fun solveNearestNeighborAndFast2Opt(
        stops: List<Customer>,
        matrix: Array<DoubleArray>
    ): List<Customer> {
        val n = stops.size
        if (n <= 1) return stops

        // 1. Nearest-Neighbor construction over matrix indices (1..n)
        val visited = BooleanArray(n + 1)
        val routeNodes = IntArray(n)
        var currentNode = 0

        for (step in 0 until n) {
            var nearestNode = -1
            var minDist = Double.MAX_VALUE
            for (candidateNode in 1..n) {
                if (!visited[candidateNode]) {
                    val d = matrix[currentNode][candidateNode]
                    if (d < minDist) {
                        minDist = d
                        nearestNode = candidateNode
                    }
                }
            }
            if (nearestNode == -1) break
            visited[nearestNode] = true
            routeNodes[step] = nearestNode
            currentNode = nearestNode
        }

        // 2. O(1) incremental edge-swap delta 2-Opt refinement
        var improved = true
        var iteration = 0
        val maxIterations = 40
        while (improved && iteration < maxIterations) {
            improved = false
            iteration++
            for (i in 0 until n - 1) {
                val prevNode = if (i == 0) 0 else routeNodes[i - 1]
                val nodeI = routeNodes[i]
                for (j in i + 1 until n) {
                    val nodeJ = routeNodes[j]
                    val nextNode = if (j + 1 < n) routeNodes[j + 1] else -1

                    // For symmetric and near-symmetric road matrices, reversing segment [i..j]
                    // replaces edges (prevNode -> nodeI) and (nodeJ -> nextNode)
                    // with edges (prevNode -> nodeJ) and (nodeI -> nextNode).
                    val oldEdges = matrix[prevNode][nodeI] +
                        (if (nextNode != -1) matrix[nodeJ][nextNode] else 0.0)
                    val newEdges = matrix[prevNode][nodeJ] +
                        (if (nextNode != -1) matrix[nodeI][nextNode] else 0.0)

                    if (newEdges < oldEdges - 0.001) {
                        var left = i
                        var right = j
                        while (left < right) {
                            val tmp = routeNodes[left]
                            routeNodes[left] = routeNodes[right]
                            routeNodes[right] = tmp
                            left++
                            right--
                        }
                        improved = true
                        break
                    }
                }
                if (improved) break
            }
        }

        return List(n) { idx -> stops[routeNodes[idx] - 1] }
    }

    /**
     * Async route optimization that queries the pluggable [roadRoutingProvider] when online
     * and falls back to calibrated 1.28x circuity road distances when offline.
     */
    suspend fun optimizeRouteWithRoadProvider(
        startLat: Double,
        startLon: Double,
        stops: List<Customer>,
        config: RouteScheduleConfig = RouteScheduleConfig(),
        completedCustomerIds: Set<String> = emptySet(),
        historicalReports: List<ServiceReport> = emptyList(),
        provider: RoadRoutingProvider = roadRoutingProvider
    ): RouteOptimizationResult = withContext(Dispatchers.Default) {
        val completedPreserved = stops.filter { it.id in completedCustomerIds }
        val remainingStops = stops.filterNot { it.id in completedCustomerIds }
        val validRemaining = remainingStops.filter { hasValidCoordinates(it) }

        val anchorStop = completedPreserved.lastOrNull { hasValidCoordinates(it) }
        val anchorLat = anchorStop?.latitude ?: startLat
        val anchorLon = anchorStop?.longitude ?: startLon

        val externalMatrix = if (validRemaining.size >= 2 && isValidCoordinate(anchorLat, anchorLon)) {
            val waypoints = buildList {
                add(anchorLat to anchorLon)
                validRemaining.forEach { add(it.latitude to it.longitude) }
            }
            provider.fetchRoadDistanceMatrixMiles(waypoints)
        } else {
            null
        }

        val source = if (externalMatrix != null) {
            RoutingDistanceSource.VERIFIED_ROAD_ROUTING
        } else {
            RoutingDistanceSource.ESTIMATED_ROAD_DISTANCE
        }

        optimizeRoute(
            startLat = startLat,
            startLon = startLon,
            stops = stops,
            config = config,
            completedCustomerIds = completedCustomerIds,
            historicalReports = historicalReports,
            externalRoadMatrix = externalMatrix,
            routingSource = source
        )
    }

    /**
     * Solves the route scheduling problem for a single technician's route using
     * Nearest-Neighbor construction followed by O(1)-delta 2-Opt refinement on validated coordinates.
     * - Preserves already-completed stops (`completedCustomerIds`) in their existing prefix sequence
     *   during mid-day route optimization.
     * - Flags stops with invalid coordinates as `Needs Address Verification`, adds a configurable
     *   fallback travel buffer so ETAs are never understated, and marks the route estimate incomplete.
     * - Integrates per-customer learned service durations from `historicalReports`.
     * - Supports configurable route-end destinations and return-to-depot travel.
     */
    fun optimizeRoute(
        startLat: Double,
        startLon: Double,
        stops: List<Customer>,
        config: RouteScheduleConfig = RouteScheduleConfig(),
        completedCustomerIds: Set<String> = emptySet(),
        historicalReports: List<ServiceReport> = emptyList(),
        externalRoadMatrix: Array<DoubleArray>? = null,
        routingSource: RoutingDistanceSource = if (externalRoadMatrix != null) {
            RoutingDistanceSource.VERIFIED_ROAD_ROUTING
        } else {
            RoutingDistanceSource.ESTIMATED_ROAD_DISTANCE
        }
    ): RouteOptimizationResult {
        // Partition completed stops (locked in existing sequence) vs remaining uncompleted stops
        val completedPreserved = stops.filter { it.id in completedCustomerIds }
        val remainingStops = stops.filterNot { it.id in completedCustomerIds }
        val (validRemaining, invalidRemaining) = remainingStops.partition { hasValidCoordinates(it) }
        val allInvalidStops = stops.filterNot { hasValidCoordinates(it) }

        val allValidInitial = stops.filter { hasValidCoordinates(it) }
        val initialRoadDistance = calculateTotalPathDistance(
            startLat = startLat,
            startLon = startLon,
            stops = allValidInitial,
            circuityFactor = config.roadCircuityFactor
        )

        // Anchor for remaining stops is the last completed stop with valid coordinates, or the route start point
        val lastValidCompleted = completedPreserved.lastOrNull { hasValidCoordinates(it) }
        val anchorLat = lastValidCompleted?.latitude ?: startLat
        val anchorLon = lastValidCompleted?.longitude ?: startLon

        val distanceMatrix = buildRoadDistanceMatrix(
            anchorLat = anchorLat,
            anchorLon = anchorLon,
            stops = validRemaining,
            circuityFactor = config.roadCircuityFactor,
            externalRoadMatrix = externalRoadMatrix
        )

        val orderedValidRemaining = solveNearestNeighborAndFast2Opt(
            stops = validRemaining,
            matrix = distanceMatrix
        )

        val finalOrderedCustomers = completedPreserved + orderedValidRemaining + invalidRemaining
        val validIndexInMatrix = validRemaining.withIndex().associate { (idx, cust) -> cust.id to (idx + 1) }

        // Precompute predictive service duration for every stop
        val predictionsByCustomerId = finalOrderedCustomers.associate { cust ->
            cust.id to predictStopServiceDuration(cust, historicalReports, config)
        }

        val safeSpeedMph = config.averageRoadSpeedMph.takeIf { it.isFinite() && it > 1.0 } ?: DEFAULT_ROAD_SPEED_MPH
        val safeTrafficMult = config.trafficDelayMultiplier.takeIf { it.isFinite() && it >= 1.0 } ?: DEFAULT_TRAFFIC_MULTIPLIER
        val shiftStartMinutes = (config.shiftStartHour24.coerceIn(0, 23) * 60) + config.shiftStartMinute.coerceIn(0, 59)

        var prevLat = startLat
        var prevLon = startLon
        var prevMatrixNode = if (completedPreserved.isEmpty()) 0 else -1
        var hasPrevCoord = isValidCoordinate(startLat, startLon)
        var cumulativeRoadMiles = 0.0
        var verifiedOnlyRoadMiles = 0.0
        var cumulativeDrivingMinutes = 0
        var cumulativeTrafficMinutes = 0
        var cumulativeServiceMinutes = 0
        var cumulativeStandardServiceMinutes = 0
        var cumulativeBreakMinutes = 0
        var lunchInserted = false
        var restBreakCount = 0

        val stopSchedules = mutableListOf<StopScheduleEstimate>()

        finalOrderedCustomers.forEachIndexed { index, customer ->
            val validCoord = hasValidCoordinates(customer)
            val isCompletedStop = customer.id in completedCustomerIds
            val currMatrixNode = validIndexInMatrix[customer.id] ?: -1

            val legRoadMiles = when {
                validCoord && prevMatrixNode != -1 && currMatrixNode != -1 -> {
                    roundToTenths(distanceMatrix[prevMatrixNode][currMatrixNode])
                }
                validCoord && hasPrevCoord -> {
                    roundToTenths(
                        calculateRoadDistanceMiles(
                            prevLat,
                            prevLon,
                            customer.latitude,
                            customer.longitude,
                            config.roadCircuityFactor
                        )
                    )
                }
                !validCoord -> {
                    // Fallback road distance buffer for unverified addresses so completion estimates are never understated
                    roundToTenths(config.unverifiedStopFallbackMiles.coerceAtLeast(1.0))
                }
                else -> 0.0
            }

            if (validCoord) {
                prevLat = customer.latitude
                prevLon = customer.longitude
                hasPrevCoord = true
                prevMatrixNode = if (customer.id == lastValidCompleted?.id) 0 else currMatrixNode
                verifiedOnlyRoadMiles += legRoadMiles
            }
            cumulativeRoadMiles += legRoadMiles

            val baseLegDriveMins = when {
                !validCoord -> config.unverifiedStopFallbackDriveMinutes.coerceAtLeast(5)
                legRoadMiles > 0.0 -> ((legRoadMiles / safeSpeedMph) * 60.0).roundToInt().coerceAtLeast(1)
                else -> 0
            }
            val legTrafficMins = if (baseLegDriveMins > 0) {
                (baseLegDriveMins * (safeTrafficMult - 1.0)).roundToInt().coerceAtLeast(0)
            } else {
                0
            }

            // Check if a break should occur before this stop based on elapsed shift work
            val elapsedBeforeStop = cumulativeDrivingMinutes + cumulativeTrafficMinutes + cumulativeServiceMinutes + cumulativeBreakMinutes
            var breakBeforeStop = 0
            if (!lunchInserted && index > 0 && (elapsedBeforeStop >= 240 || index >= 7)) {
                breakBeforeStop += config.lunchBreakMinutes
                lunchInserted = true
            } else if (restBreakCount == 0 && index > 0 && elapsedBeforeStop >= 120) {
                breakBeforeStop += config.restBreakMinutesPerFourHours
                restBreakCount++
            } else if (restBreakCount == 1 && lunchInserted && elapsedBeforeStop >= 360) {
                breakBeforeStop += config.restBreakMinutesPerFourHours
                restBreakCount++
            }

            cumulativeBreakMinutes += breakBeforeStop
            cumulativeDrivingMinutes += baseLegDriveMins
            cumulativeTrafficMinutes += legTrafficMins

            val arrivalMinutesFromStart = cumulativeDrivingMinutes + cumulativeTrafficMinutes + cumulativeServiceMinutes + cumulativeBreakMinutes
            val prediction = predictionsByCustomerId[customer.id]
            val stopServiceMins = prediction?.effectiveMinutes ?: estimateStopServiceMinutes(customer, config)
            val stdServiceMins = prediction?.standardEstimateMinutes ?: stopServiceMins
            cumulativeServiceMinutes += stopServiceMins
            cumulativeStandardServiceMinutes += stdServiceMins
            val departureMinutesFromStart = arrivalMinutesFromStart + stopServiceMins

            stopSchedules.add(
                StopScheduleEstimate(
                    customerId = customer.id,
                    customerName = customer.name,
                    stopSequenceNumber = index + 1,
                    legRoadDistanceMiles = legRoadMiles,
                    legDrivingMinutes = baseLegDriveMins,
                    legTrafficDelayMinutes = legTrafficMins,
                    serviceDurationMinutes = stopServiceMins,
                    breakBeforeStopMinutes = breakBeforeStop,
                    cumulativeElapsedMinutes = departureMinutesFromStart,
                    estimatedArrivalTimeFormatted = formatTimeOfDay(shiftStartMinutes + arrivalMinutesFromStart),
                    estimatedDepartureTimeFormatted = formatTimeOfDay(shiftStartMinutes + departureMinutesFromStart),
                    hasValidCoordinates = validCoord,
                    needsAddressVerification = !validCoord,
                    verificationStatusLabel = if (validCoord) "Coordinates Verified" else "Needs Address Verification",
                    standardServiceDurationMinutes = stdServiceMins,
                    learnedServiceDurationMinutes = stopServiceMins,
                    durationSourceLabel = prediction?.summaryLabel ?: "Standard ${stopServiceMins}m",
                    isCompletedPreservedStop = isCompletedStop,
                    routingSource = if (validCoord) routingSource else RoutingDistanceSource.ESTIMATED_ROAD_DISTANCE
                )
            )
        }

        // Compute return-to-depot / route-end destination leg
        val endDestLat = when (config.routeEndMode) {
            RouteEndMode.CUSTOM_DESTINATION -> config.customEndLat ?: startLat
            else -> startLat
        }
        val endDestLon = when (config.routeEndMode) {
            RouteEndMode.CUSTOM_DESTINATION -> config.customEndLon ?: startLon
            else -> startLon
        }
        val returnLegMiles = if (hasPrevCoord && isValidCoordinate(endDestLat, endDestLon) && finalOrderedCustomers.any { hasValidCoordinates(it) }) {
            roundToTenths(
                calculateRoadDistanceMiles(
                    prevLat,
                    prevLon,
                    endDestLat,
                    endDestLon,
                    config.roadCircuityFactor
                )
            )
        } else {
            0.0
        }
        val returnLegBaseDriveMins = if (returnLegMiles > 0.0) {
            ((returnLegMiles / safeSpeedMph) * 60.0).roundToInt().coerceAtLeast(1)
        } else {
            0
        }
        val returnLegTrafficMins = if (returnLegBaseDriveMins > 0) {
            (returnLegBaseDriveMins * (safeTrafficMult - 1.0)).roundToInt().coerceAtLeast(0)
        } else {
            0
        }
        val returnLegTotalDriveMins = returnLegBaseDriveMins + returnLegTrafficMins

        if (config.routeEndMode != RouteEndMode.LAST_STOP && returnLegMiles > 0.0) {
            cumulativeRoadMiles += returnLegMiles
            verifiedOnlyRoadMiles += returnLegMiles
            cumulativeDrivingMinutes += returnLegBaseDriveMins
            cumulativeTrafficMinutes += returnLegTrafficMins
        }

        val finalOrderedValidStops = finalOrderedCustomers.filter { hasValidCoordinates(it) }
        val straightLineDistance = calculateTotalStraightLineDistance(
            startLat = startLat,
            startLon = startLon,
            stops = finalOrderedValidStops
        )
        val totalRoadDistanceRounded = roundToTenths(
            if (allInvalidStops.isEmpty()) verifiedOnlyRoadMiles else cumulativeRoadMiles
        )
        val distanceSaved = maxOf(0.0, roundToTenths(initialRoadDistance - roundToTenths(verifiedOnlyRoadMiles)))

        val totalDriveWithTraffic = cumulativeDrivingMinutes + cumulativeTrafficMinutes
        val totalShiftMins = totalDriveWithTraffic + cumulativeServiceMinutes + cumulativeBreakMinutes
        val workingHoursLimitMins = (config.maxWorkingHoursPerDay * 60.0).roundToInt()

        val initialDriveMins = ((initialRoadDistance / safeSpeedMph) * 60.0 * safeTrafficMult).roundToInt()
        val verifiedDriveMins = ((verifiedOnlyRoadMiles / safeSpeedMph) * 60.0 * safeTrafficMult).roundToInt()
        val timeSavedMinutes = maxOf(0, initialDriveMins - verifiedDriveMins)

        val verificationStatus = if (allInvalidStops.isNotEmpty()) {
            RouteVerificationStatus.NEEDS_ADDRESS_VERIFICATION
        } else {
            RouteVerificationStatus.VERIFIED
        }
        val fallbackAddedMins = allInvalidStops.size * config.unverifiedStopFallbackDriveMinutes
        val verificationSummaryText = if (allInvalidStops.isNotEmpty()) {
            "${allInvalidStops.size} stop(s) Need Address Verification • Incomplete ETA (+${fallbackAddedMins}m fallback travel buffer)"
        } else {
            "All coordinates verified (${routingSource.label})"
        }
        val optSummaryText = if (distanceSaved > 0.0) {
            "Saved ${String.format(Locale.US, "%.1f", distanceSaved)} mi (${timeSavedMinutes}m drive)"
        } else {
            "No further improvement found"
        }

        return RouteOptimizationResult(
            orderedCustomers = finalOrderedCustomers,
            totalDistanceMiles = totalRoadDistanceRounded,
            estimatedDriveMinutes = totalDriveWithTraffic,
            savingsDistanceMiles = distanceSaved,
            savingsMinutes = timeSavedMinutes,
            straightLineDistanceMiles = straightLineDistance,
            drivingMinutes = cumulativeDrivingMinutes,
            trafficDelayMinutes = cumulativeTrafficMinutes,
            totalDriveWithTrafficMinutes = totalDriveWithTraffic,
            serviceMinutes = cumulativeServiceMinutes,
            standardServiceMinutes = cumulativeStandardServiceMinutes,
            learnedServiceMinutes = cumulativeServiceMinutes,
            breakMinutes = cumulativeBreakMinutes,
            totalShiftMinutes = totalShiftMins,
            estimatedStartTimeFormatted = formatTimeOfDay(shiftStartMinutes),
            estimatedEndOfDayTimeFormatted = formatTimeOfDay(shiftStartMinutes + totalShiftMins),
            workingHoursLimitMinutes = workingHoursLimitMins,
            exceedsWorkingHours = totalShiftMins > workingHoursLimitMins,
            invalidCoordinateCustomers = allInvalidStops,
            invalidCoordinateCount = allInvalidStops.size,
            stopSchedules = stopSchedules,
            routingSource = routingSource,
            verificationStatus = verificationStatus,
            isEstimateIncomplete = allInvalidStops.isNotEmpty(),
            verificationSummary = verificationSummaryText,
            preservedCompletedStopCount = completedPreserved.size,
            routeEndMode = config.routeEndMode,
            returnToDepotDistanceMiles = returnLegMiles,
            returnToDepotDriveMinutes = returnLegTotalDriveMins,
            durationPredictionsByCustomerId = predictionsByCustomerId,
            optimizationSummaryText = optSummaryText
        )
    }

    /**
     * Resolves a canonical technician record and immutable technician ID for a customer stop.
     * Prioritizes `customer.assignedTechnicianId` so two technicians with identical display names
     * never collide or merge routes.
     */
    fun resolveTechnicianForCustomer(
        customer: Customer,
        allTechnicians: List<Technician>
    ): Pair<Technician?, String> {
        val activeTechs = allTechnicians.filter { it.isActive }
        val explicitId = customer.assignedTechnicianId.trim()
        if (explicitId.isNotBlank() && !explicitId.equals("ALL", ignoreCase = true)) {
            val byId = activeTechs.find { it.id.equals(explicitId, ignoreCase = true) }
                ?: allTechnicians.find { it.id.equals(explicitId, ignoreCase = true) }
            return byId to (byId?.id ?: explicitId)
        }

        val cleanName = customer.assignedTechnician.trim()
        if (cleanName.isBlank()) {
            return null to "tech_unassigned"
        }
        val byExactName = activeTechs.find { it.name.equals(cleanName, ignoreCase = true) }
            ?: activeTechs.find { WeeklyProgressCalculator.matchesTechnician(it.name, cleanName) }
            ?: allTechnicians.find { WeeklyProgressCalculator.matchesTechnician(it.name, cleanName) }
        val canonicalId = byExactName?.id
            ?: "tech_${cleanName.lowercase(Locale.US).replace(Regex("[^a-z0-9_\\-]"), "_").trim('_').ifBlank { "unassigned" }}"
        return byExactName to canonicalId
    }

    /**
     * Organizes a weekday's stops by assigned technician (keyed by immutable `technicianId`) and
     * optimizes each technician's route independently from their own starting point (home base or HQ depot).
     * Never combines two technicians' stops into a single shared route—even if two technicians have
     * the exact same display name.
     */
    fun buildTechnicianDayRoutePlans(
        dayOfWeek: String,
        dayCustomers: List<Customer>,
        allTechnicians: List<Technician>,
        completedCustomerIds: Set<String> = emptySet(),
        historicalReports: List<ServiceReport> = emptyList(),
        defaultDepotLat: Double = 27.9897,
        defaultDepotLon: Double = -82.2789,
        defaultDepotLabel: String = "HQ Depot",
        defaultDepotAddress: String = "5350 Bogdonoff Dr, Seffner, FL",
        routeRevisionResolver: (String, String) -> Long = { _, _ -> 0L },
        config: RouteScheduleConfig = RouteScheduleConfig()
    ): List<TechnicianDayRoutePlan> {
        if (dayCustomers.isEmpty()) return emptyList()

        val grouped = linkedMapOf<String, MutableList<Customer>>()
        val techByGroupKey = linkedMapOf<String, Technician?>()

        dayCustomers.sortedBy { it.stopOrder }.forEach { customer ->
            val (matchedTech, canonicalTechId) = resolveTechnicianForCustomer(customer, allTechnicians)
            techByGroupKey.putIfAbsent(canonicalTechId, matchedTech)
            grouped.getOrPut(canonicalTechId) { mutableListOf() }.add(customer)
        }

        return grouped.entries.map { (techId, techStops) ->
            val tech = techByGroupKey[techId]
            val techName = tech?.name ?: techStops.firstOrNull()?.assignedTechnician?.ifBlank { "Unassigned" } ?: "Unassigned"
            val truckNum = tech?.truckNumber?.ifBlank { "Fleet Truck" } ?: "Fleet Truck"

            val hasCustomStart = tech?.startLat != null && tech.startLon != null &&
                isValidCoordinate(tech.startLat, tech.startLon)
            val startLat = if (hasCustomStart) tech!!.startLat!! else defaultDepotLat
            val startLon = if (hasCustomStart) tech!!.startLon!! else defaultDepotLon
            val firstName = techName.split(" ").firstOrNull().orEmpty().ifBlank { "Tech" }
            val startLabel = if (hasCustomStart) "$firstName Home Start" else defaultDepotLabel
            val startAddress = if (hasCustomStart) {
                tech!!.homeAddress.ifBlank { "Technician Home Base" }
            } else {
                defaultDepotAddress
            }

            val optResult = optimizeRoute(
                startLat = startLat,
                startLon = startLon,
                stops = techStops,
                config = config,
                completedCustomerIds = completedCustomerIds,
                historicalReports = historicalReports
            )
            val completedCount = techStops.count { it.id in completedCustomerIds }
            val revision = maxOf(
                routeRevisionResolver(dayOfWeek, techId),
                routeRevisionResolver(dayOfWeek, techName)
            )

            TechnicianDayRoutePlan(
                dayOfWeek = dayOfWeek,
                technicianId = techId,
                technicianName = techName,
                truckNumber = truckNum,
                startLat = startLat,
                startLon = startLon,
                startLabel = startLabel,
                startAddress = startAddress,
                isCustomHomeStart = hasCustomStart,
                assignedStops = techStops,
                completedStopCount = completedCount,
                optimizationResult = optResult,
                routeRevision = revision
            )
        }
    }

    /**
     * Async version of [buildTechnicianDayRoutePlans] executing on [Dispatchers.Default] and
     * querying the pluggable [roadRoutingProvider] with automatic offline fallback.
     */
    suspend fun buildTechnicianDayRoutePlansAsync(
        dayOfWeek: String,
        dayCustomers: List<Customer>,
        allTechnicians: List<Technician>,
        completedCustomerIds: Set<String> = emptySet(),
        historicalReports: List<ServiceReport> = emptyList(),
        defaultDepotLat: Double = 27.9897,
        defaultDepotLon: Double = -82.2789,
        defaultDepotLabel: String = "HQ Depot",
        defaultDepotAddress: String = "5350 Bogdonoff Dr, Seffner, FL",
        routeRevisionResolver: (String, String) -> Long = { _, _ -> 0L },
        config: RouteScheduleConfig = RouteScheduleConfig(),
        provider: RoadRoutingProvider = roadRoutingProvider
    ): List<TechnicianDayRoutePlan> = withContext(Dispatchers.Default) {
        if (dayCustomers.isEmpty()) return@withContext emptyList()

        val grouped = linkedMapOf<String, MutableList<Customer>>()
        val techByGroupKey = linkedMapOf<String, Technician?>()

        dayCustomers.sortedBy { it.stopOrder }.forEach { customer ->
            val (matchedTech, canonicalTechId) = resolveTechnicianForCustomer(customer, allTechnicians)
            techByGroupKey.putIfAbsent(canonicalTechId, matchedTech)
            grouped.getOrPut(canonicalTechId) { mutableListOf() }.add(customer)
        }

        grouped.entries.map { (techId, techStops) ->
            val tech = techByGroupKey[techId]
            val techName = tech?.name ?: techStops.firstOrNull()?.assignedTechnician?.ifBlank { "Unassigned" } ?: "Unassigned"
            val truckNum = tech?.truckNumber?.ifBlank { "Fleet Truck" } ?: "Fleet Truck"

            val hasCustomStart = tech?.startLat != null && tech.startLon != null &&
                isValidCoordinate(tech.startLat, tech.startLon)
            val startLat = if (hasCustomStart) tech!!.startLat!! else defaultDepotLat
            val startLon = if (hasCustomStart) tech!!.startLon!! else defaultDepotLon
            val firstName = techName.split(" ").firstOrNull().orEmpty().ifBlank { "Tech" }
            val startLabel = if (hasCustomStart) "$firstName Home Start" else defaultDepotLabel
            val startAddress = if (hasCustomStart) {
                tech!!.homeAddress.ifBlank { "Technician Home Base" }
            } else {
                defaultDepotAddress
            }

            val optResult = optimizeRouteWithRoadProvider(
                startLat = startLat,
                startLon = startLon,
                stops = techStops,
                config = config,
                completedCustomerIds = completedCustomerIds,
                historicalReports = historicalReports,
                provider = provider
            )
            val completedCount = techStops.count { it.id in completedCustomerIds }
            val revision = maxOf(
                routeRevisionResolver(dayOfWeek, techId),
                routeRevisionResolver(dayOfWeek, techName)
            )

            TechnicianDayRoutePlan(
                dayOfWeek = dayOfWeek,
                technicianId = techId,
                technicianName = techName,
                truckNumber = truckNum,
                startLat = startLat,
                startLon = startLon,
                startLabel = startLabel,
                startAddress = startAddress,
                isCustomHomeStart = hasCustomStart,
                assignedStops = techStops,
                completedStopCount = completedCount,
                optimizationResult = optResult,
                routeRevision = revision
            )
        }
    }

    /**
     * Priority 3: Intelligent Dispatch Recommendations (Workload Balancing).
     * Evaluates working hours, travel time, historical learned service duration, technician
     * qualifications (Commercial/Lead requirements), and customer scheduling constraints to suggest
     * high-value stop reassignments with full before-and-after mileage, workload, and EOD comparisons.
     * Never automatically modifies routes; suggestions require explicit administrator approval.
     */
    fun generateWorkloadBalancingSuggestions(
        dayOfWeek: String,
        plans: List<TechnicianDayRoutePlan>,
        allTechnicians: List<Technician>,
        historicalReports: List<ServiceReport> = emptyList(),
        completedCustomerIds: Set<String> = emptySet(),
        config: RouteScheduleConfig = RouteScheduleConfig()
    ): List<WorkloadReassignmentSuggestion> {
        if (plans.size < 2) return emptyList()
        val techById = allTechnicians.associateBy { it.id }

        val sortedByWorkloadDesc = plans.sortedByDescending { it.optimizationResult.totalShiftMinutes }
        val sortedByWorkloadAsc = plans.sortedBy { it.optimizationResult.totalShiftMinutes }

        val suggestions = mutableListOf<WorkloadReassignmentSuggestion>()
        val usedCustomerIds = mutableSetOf<String>()

        for (overloadedPlan in sortedByWorkloadDesc) {
            val fromOpt = overloadedPlan.optimizationResult
            for (underloadedPlan in sortedByWorkloadAsc) {
                if (overloadedPlan.technicianId == underloadedPlan.technicianId) continue
                val toOpt = underloadedPlan.optimizationResult
                val shiftGapMinutes = fromOpt.totalShiftMinutes - toOpt.totalShiftMinutes

                // Only recommend balancing if the sender exceeds working hours OR has >= 55m more work than receiver
                if (!fromOpt.exceedsWorkingHours && shiftGapMinutes < 55) continue

                val toTechRecord = techById[underloadedPlan.technicianId]
                    ?: allTechnicians.find { it.name.equals(underloadedPlan.technicianName, ignoreCase = true) }

                // Compute receiver route centroid for geographic fit
                val receiverValidStops = underloadedPlan.assignedStops.filter { hasValidCoordinates(it) }
                val receiverCenterLat = if (receiverValidStops.isNotEmpty()) {
                    receiverValidStops.map { it.latitude }.average()
                } else {
                    underloadedPlan.startLat
                }
                val receiverCenterLon = if (receiverValidStops.isNotEmpty()) {
                    receiverValidStops.map { it.longitude }.average()
                } else {
                    underloadedPlan.startLon
                }

                // Candidate stops: uncompleted stops with valid coordinates that are not locked by customer notes
                val candidates = overloadedPlan.assignedStops.filter { stop ->
                    stop.id !in completedCustomerIds &&
                        stop.id !in usedCustomerIds &&
                        hasValidCoordinates(stop) &&
                        !stop.notes.contains("do not reassign", ignoreCase = true) &&
                        !stop.notes.contains("locked tech", ignoreCase = true)
                }
                if (candidates.isEmpty() || overloadedPlan.assignedStops.size <= 1) continue

                var bestCandidate: WorkloadReassignmentSuggestion? = null
                var bestScore = Double.MAX_VALUE

                for (candidate in candidates) {
                    val requiresLead = candidate.propertyType.equals(PropertyType.COMMERCIAL.name, ignoreCase = true) ||
                        candidate.commercialFacilityName.isNotBlank() ||
                        candidate.pumpRoomCode.isNotBlank() ||
                        candidate.poolGallons >= 35_000
                    val isTargetQualified = !requiresLead || (toTechRecord?.isLead == true)
                    if (!isTargetQualified) continue

                    val prediction = predictStopServiceDuration(candidate, historicalReports, config)
                    // Make sure moving this stop won't push receiver over their working hours limit
                    if (toOpt.totalShiftMinutes + prediction.effectiveMinutes + 15 > toOpt.workingHoursLimitMinutes) {
                        continue
                    }

                    val afterFromStops = overloadedPlan.assignedStops.filterNot { it.id == candidate.id }
                    val afterToStops = underloadedPlan.assignedStops + candidate.copy(
                        assignedTechnician = underloadedPlan.technicianName,
                        assignedTechnicianId = underloadedPlan.technicianId
                    )

                    val afterFromOpt = optimizeRoute(
                        startLat = overloadedPlan.startLat,
                        startLon = overloadedPlan.startLon,
                        stops = afterFromStops,
                        config = config,
                        completedCustomerIds = completedCustomerIds,
                        historicalReports = historicalReports
                    )
                    val afterToOpt = optimizeRoute(
                        startLat = underloadedPlan.startLat,
                        startLon = underloadedPlan.startLon,
                        stops = afterToStops,
                        config = config,
                        completedCustomerIds = completedCustomerIds,
                        historicalReports = historicalReports
                    )

                    val beforeCombinedMiles = roundToTenths(fromOpt.totalDistanceMiles + toOpt.totalDistanceMiles)
                    val afterCombinedMiles = roundToTenths(afterFromOpt.totalDistanceMiles + afterToOpt.totalDistanceMiles)
                    val mileageDelta = roundToTenths(afterCombinedMiles - beforeCombinedMiles)
                    val afterWorkloadGap = abs(afterFromOpt.totalShiftMinutes - afterToOpt.totalShiftMinutes)

                    val distToReceiverCenter = calculateRoadDistanceMiles(
                        candidate.latitude,
                        candidate.longitude,
                        receiverCenterLat,
                        receiverCenterLon,
                        config.roadCircuityFactor
                    )
                    val score = (afterWorkloadGap * 1.2) + (mileageDelta * 4.0) + distToReceiverCenter

                    if (score < bestScore) {
                        bestScore = score
                        val reasonText = buildString {
                            if (fromOpt.exceedsWorkingHours) {
                                append("${overloadedPlan.technicianName} exceeds ${config.maxWorkingHoursPerDay.toInt()}h shift (${formatDurationHoursMinutes(fromOpt.totalShiftMinutes)})")
                            } else {
                                append("Balances ${formatDurationHoursMinutes(shiftGapMinutes)} workload gap")
                            }
                            append(" • ${candidate.name} (${prediction.summaryLabel})")
                            if (requiresLead) append(" • Lead-qualified commercial pool")
                        }
                        bestCandidate = WorkloadReassignmentSuggestion(
                            suggestionId = "rebalance_${dayOfWeek}_${candidate.id}_${overloadedPlan.technicianId}_${underloadedPlan.technicianId}",
                            dayOfWeek = dayOfWeek,
                            customer = candidate,
                            fromTechnicianId = overloadedPlan.technicianId,
                            fromTechnicianName = overloadedPlan.technicianName,
                            toTechnicianId = underloadedPlan.technicianId,
                            toTechnicianName = underloadedPlan.technicianName,
                            reason = reasonText,
                            beforeTotalMileage = beforeCombinedMiles,
                            afterTotalMileage = afterCombinedMiles,
                            mileageDelta = mileageDelta,
                            fromTechBeforeShiftMinutes = fromOpt.totalShiftMinutes,
                            fromTechAfterShiftMinutes = afterFromOpt.totalShiftMinutes,
                            fromTechBeforeEod = fromOpt.estimatedEndOfDayTimeFormatted,
                            fromTechAfterEod = afterFromOpt.estimatedEndOfDayTimeFormatted,
                            toTechBeforeShiftMinutes = toOpt.totalShiftMinutes,
                            toTechAfterShiftMinutes = afterToOpt.totalShiftMinutes,
                            toTechBeforeEod = toOpt.estimatedEndOfDayTimeFormatted,
                            toTechAfterEod = afterToOpt.estimatedEndOfDayTimeFormatted,
                            serviceDurationMinutes = prediction.effectiveMinutes,
                            requiresLeadQualification = requiresLead,
                            isTargetQualified = isTargetQualified
                        )
                    }
                }

                if (bestCandidate != null) {
                    suggestions.add(bestCandidate)
                    usedCustomerIds.add(bestCandidate.customer.id)
                }
            }
        }
        return suggestions
    }

    private fun roundToTenths(value: Double): Double {
        if (!value.isFinite()) return 0.0
        return (value * 10.0).roundToInt() / 10.0
    }
}
