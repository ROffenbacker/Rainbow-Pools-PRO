package com.example.util

import com.example.data.model.Customer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
class RouteEtaServiceTest {

    @Before
    fun setUp() {
        RouteEtaService.clearCache()
    }

    private fun sampleCustomer(
        id: String,
        name: String,
        lat: Double,
        lon: Double,
        stopOrder: Int
    ): Customer = Customer(
        id = id,
        name = name,
        phone = "813-555-0100",
        email = "$id@example.com",
        address = "${stopOrder}00 Poolside Ln, Tampa, FL",
        latitude = lat,
        longitude = lon,
        stopOrder = stopOrder,
        serviceDayOfWeek = "Monday",
        isActive = true
    )

    @Test
    fun parseRoutesApiLegs_extractsTrafficAndStaticDurationsAndDistances() {
        val routesJson = """
            {
              "routes": [
                {
                  "legs": [
                    { "distanceMeters": 4828, "duration": "600s", "staticDuration": "540s" },
                    { "distanceMeters": 8047, "duration": "900s", "staticDuration": "720s" },
                    { "distanceMeters": 6437, "duration": "1260s", "staticDuration": "660s" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val legs = RouteEtaService.parseRoutesApiLegs(routesJson)
        assertEquals(3, legs.size)
        assertEquals(4828L, legs[0].distanceMeters)
        assertEquals(600L, legs[0].trafficDurationSeconds)
        assertEquals(540L, legs[0].staticDurationSeconds)

        assertEquals(TrafficCondition.LIGHT, RouteEtaService.classifyTraffic(legs[0].trafficDurationSeconds, legs[0].staticDurationSeconds))
        assertEquals(TrafficCondition.MODERATE, RouteEtaService.classifyTraffic(legs[1].trafficDurationSeconds, legs[1].staticDurationSeconds))
        assertEquals(TrafficCondition.HEAVY, RouteEtaService.classifyTraffic(legs[2].trafficDurationSeconds, legs[2].staticDurationSeconds))
    }

    @Test
    fun parseDirectionsApiLegs_extractsDurationInTrafficAndDistance() {
        val directionsJson = """
            {
              "status": "OK",
              "routes": [
                {
                  "legs": [
                    {
                      "distance": { "value": 3219 },
                      "duration": { "value": 420 },
                      "duration_in_traffic": { "value": 480 }
                    },
                    {
                      "distance": { "value": 9656 },
                      "duration": { "value": 720 },
                      "duration_in_traffic": { "value": 1260 }
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val legs = RouteEtaService.parseDirectionsApiLegs(directionsJson)
        assertEquals(2, legs.size)
        assertEquals(480L, legs[0].trafficDurationSeconds)
        assertEquals(420L, legs[0].staticDurationSeconds)
        assertEquals(1260L, legs[1].trafficDurationSeconds)
        assertEquals(720L, legs[1].staticDurationSeconds)
    }

    @Test
    fun buildRouteEtaResultFromLegs_computesCumulativeClockTimesWithServiceDurationAndTrafficDelays() {
        val utc = TimeZone.getTimeZone("UTC")
        val departureMillis = Calendar.getInstance(utc).apply {
            set(2026, Calendar.MAY, 18, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val stops = listOf(
            sampleCustomer("c1", "Alice", 27.995, -82.275, 1),
            sampleCustomer("c2", "Bob", 28.010, -82.260, 2)
        )
        val legs = listOf(
            ParsedRouteLeg(distanceMeters = 4828L, trafficDurationSeconds = 600L, staticDurationSeconds = 540L), // 10 min (+1m light)
            ParsedRouteLeg(distanceMeters = 6437L, trafficDurationSeconds = 900L, staticDurationSeconds = 720L)  // 15 min (+3m moderate)
        )

        val result = RouteEtaService.buildRouteEtaResultFromLegs(
            legs = legs,
            remainingStops = stops,
            stopNumbersById = mapOf("c1" to 1, "c2" to 2),
            originLat = 27.9897,
            originLon = -82.2789,
            originLabel = "Live GPS",
            originIsLiveGps = true,
            source = EtaSource.GOOGLE_ROUTES_TRAFFIC,
            departureMillis = departureMillis,
            serviceMinutesPerStop = 15,
            timeZone = utc
        )

        assertTrue(result.source.isLiveTraffic)
        assertTrue(result.originIsLiveGps)
        assertEquals(25, result.totalRemainingDriveMinutes)
        assertEquals(4, result.totalTrafficDelayMinutes)

        // Stop 1: 9:00 AM + 10 min drive = 9:10 AM
        val eta1 = result.stopEtasByCustomerId["c1"]
        assertNotNull(eta1)
        assertEquals("9:10 AM", eta1!!.formattedEta)
        assertEquals(10, eta1.legDriveMinutes)
        assertEquals(1, eta1.legTrafficDelayMinutes)
        assertEquals(TrafficCondition.LIGHT, eta1.trafficCondition)

        // Stop 2: 9:10 AM + 15 min service + 15 min drive = 9:40 AM
        val eta2 = result.stopEtasByCustomerId["c2"]
        assertNotNull(eta2)
        assertEquals("9:40 AM", eta2!!.formattedEta)
        assertEquals(15, eta2.legDriveMinutes)
        assertEquals(3, eta2.legTrafficDelayMinutes)
        assertEquals(TrafficCondition.MODERATE, eta2.trafficCondition)
        assertEquals("9:40 AM", result.formattedFinalEta)
    }

    @Test
    fun fetchRouteEtas_skipsCompletedStopsAndFallsBackGracefullyWhenKeyBlank() = runBlocking {
        val stops = listOf(
            sampleCustomer("c1", "Done Stop", 27.995, -82.275, 1),
            sampleCustomer("c2", "Next Stop", 28.015, -82.255, 2),
            sampleCustomer("c3", "Final Stop", 28.035, -82.235, 3)
        )

        val result = RouteEtaService.fetchRouteEtas(
            originLat = 27.9897,
            originLon = -82.2789,
            originLabel = "Live GPS",
            originIsLiveGps = true,
            stops = stops,
            completedCustomerIds = setOf("c1"),
            stopNumbersById = mapOf("c1" to 1, "c2" to 2, "c3" to 3),
            apiKeyOverride = "MY_MAPS_API_KEY"
        )

        assertEquals(EtaSource.GPS_ESTIMATE_NO_KEY, result.source)
        assertFalse(result.source.isLiveTraffic)
        assertNull(result.stopEtasByCustomerId["c1"])
        assertNotNull(result.stopEtasByCustomerId["c2"])
        assertNotNull(result.stopEtasByCustomerId["c3"])
        assertEquals(2, result.orderedStopEtas.size)
        assertTrue(result.totalRemainingDriveMinutes > 0)
        assertTrue(result.orderedStopEtas[1].estimatedArrivalMillis > result.orderedStopEtas[0].estimatedArrivalMillis)
    }

    @Test
    fun buildCacheKey_bucketsMinorGpsJitterIntoSameKey() {
        val stops = listOf(sampleCustomer("c1", "Alice", 27.995, -82.275, 1))
        val keyA = RouteEtaService.buildCacheKey(27.98971, -82.27891, stops, hasApiKey = true, serviceMinutesPerStop = 15)
        val keyB = RouteEtaService.buildCacheKey(27.98974, -82.27889, stops, hasApiKey = true, serviceMinutesPerStop = 15)
        val keyFar = RouteEtaService.buildCacheKey(27.99500, -82.27891, stops, hasApiKey = true, serviceMinutesPerStop = 15)

        assertEquals(keyA, keyB)
        assertFalse(keyA == keyFar)
    }
}
