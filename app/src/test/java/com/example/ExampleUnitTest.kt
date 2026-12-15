package com.example

import com.example.data.model.Customer
import com.example.util.ChemicalCalculator
import com.example.util.ChemLevelStatus
import com.example.util.RouteOptimizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleUnitTest {

    @Test
    fun testHaversineDistance() {
        // Distance between Phoenix and Scottsdale (~9 miles)
        val dist = RouteOptimizer.calculateDistanceMiles(33.4484, -112.0740, 33.4942, -111.9261)
        assertTrue("Distance should be around 8-12 miles, was $dist", dist in 8.0..12.0)
    }

    @Test
    fun testRouteOptimizationOrder() {
        val startLat = 33.4484
        val startLon = -112.0740

        val stop1 = Customer(
            id = "c1", name = "Far Stop", phone = "555-1", email = "c1@test.com",
            address = "Far address", latitude = 33.6000, longitude = -112.0000
        )
        val stop2 = Customer(
            id = "c2", name = "Near Stop", phone = "555-2", email = "c2@test.com",
            address = "Near address", latitude = 33.4500, longitude = -112.0700
        )
        val stop3 = Customer(
            id = "c3", name = "Mid Stop", phone = "555-3", email = "c3@test.com",
            address = "Mid address", latitude = 33.5000, longitude = -112.0500
        )

        val unoptimized = listOf(stop1, stop2, stop3)
        val result = RouteOptimizer.optimizeRoute(startLat, startLon, unoptimized)

        assertEquals("First stop should be closest near stop", "c2", result.orderedCustomers.first().id)
        assertEquals("Last stop should be far stop", "c1", result.orderedCustomers.last().id)
    }

    @Test
    fun testChemicalCalculatorDosage() {
        // 15,000 gallon pool with low chlorine (1.0 ppm) and high pH (7.8)
        val plan = ChemicalCalculator.calculateDosage(
            gallons = 15000,
            freeChlorine = 1.0,
            pH = 7.8,
            alkalinity = 70,
            saltPpm = 3000,
            isSaltwater = false
        )

        assertTrue(plan.chlorineAdvice.contains("Liquid Chlorine"))
        assertTrue(plan.acidAdvice.contains("Muriatic Acid"))
        assertTrue(plan.alkalinityAdvice.contains("Sodium Bicarbonate"))
        assertEquals(false, plan.isWaterBalanced)

        // Balanced pool
        val balancedPlan = ChemicalCalculator.calculateDosage(
            gallons = 15000,
            freeChlorine = 3.0,
            pH = 7.4,
            alkalinity = 100,
            saltPpm = 3100,
            isSaltwater = true
        )
        assertEquals(true, balancedPlan.isWaterBalanced)
    }

    @Test
    fun testChemicalStatus() {
        assertEquals(ChemLevelStatus.LOW, ChemicalCalculator.getChlorineStatus(1.0))
        assertEquals(ChemLevelStatus.BALANCED, ChemicalCalculator.getChlorineStatus(3.0))
        assertEquals(ChemLevelStatus.HIGH, ChemicalCalculator.getChlorineStatus(5.5))

        assertEquals(ChemLevelStatus.LOW, ChemicalCalculator.getPhStatus(7.0))
        assertEquals(ChemLevelStatus.BALANCED, ChemicalCalculator.getPhStatus(7.4))
        assertEquals(ChemLevelStatus.HIGH, ChemicalCalculator.getPhStatus(8.0))
    }

    @Test
    fun testProfessionalEmailReportFormatting() {
        val report = com.example.data.model.ServiceReport(
            id = "rep_test_01",
            customerId = "cust_001",
            customerName = "Marcus Vance",
            address = "1420 Blue Lagoon Dr, Phoenix, AZ",
            serviceTimestamp = 1731144000000L,
            technicianName = "Robert Offenbacker",
            freeChlorine = 3.0,
            totalChlorine = 3.0,
            pH = 7.4,
            totalAlkalinity = 100,
            calciumHardness = 250,
            cyanuricAcid = 40,
            saltPpm = 3100,
            liquidChlorineOz = 32.0,
            muriaticAcidOz = 16.0
        )

        val html = com.example.util.ReportShareHelper.formatHtmlReport(report)
        assertTrue(html.contains("Your Pool Is Now Sparkling Clean!"))
        assertTrue(html.contains("ROBERT OFFENBACKER"))
        assertTrue(html.contains("Rainbow Pools", ignoreCase = true))
        assertTrue(html.contains("(813) 701-4485"))
        assertTrue(html.contains(">SERVICE</span> INFO"))
        assertTrue(html.contains("<style>"))
        assertTrue(html.contains("chem-grid"))
        assertTrue(html.contains("VERIFIED WEEKLY SERVICE REPORT"))
        assertTrue(html.contains("IDEAL"))
        assertTrue(html.contains("Don&#39;t forget to give us a Review on Google!") || html.contains("Don't forget to give us a Review on Google!"))

        val text = com.example.util.ReportShareHelper.formatReportText(report)
        assertTrue(text.contains("YOUR POOL IS NOW SPARKLING CLEAN!"))
        assertTrue(text.contains("ROBERT OFFENBACKER"))
        assertTrue(text.contains("(813) 701-4485"))
    }

    @Test
    fun testCurrentDayOfWeekDefault() {
        val today = com.example.ui.MainViewModel.getTodayDayOfWeek()
        assertTrue(listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday").contains(today))
    }

    @Test
    fun testCoordinateValidationAndRealDistanceOver25Miles() {
        // Null island (0,0) and out-of-bounds coordinates must be rejected
        assertEquals(false, RouteOptimizer.isValidCoordinate(0.0, 0.0))
        assertEquals(false, RouteOptimizer.isValidCoordinate(95.0, -82.4))
        assertEquals(false, RouteOptimizer.isValidCoordinate(27.95, -185.0))
        assertEquals(true, RouteOptimizer.isValidCoordinate(27.9506, -82.4572))

        // Tampa to Orlando (~75 miles straight-line): must NOT be fabricated/capped to 2-3.3 miles
        val haversine = RouteOptimizer.calculateDistanceMiles(27.9506, -82.4572, 28.5383, -81.3792)
        val roadDist = RouteOptimizer.calculateRoadDistanceMiles(27.9506, -82.4572, 28.5383, -81.3792)
        assertTrue("Expected real haversine distance > 65 miles, got $haversine", haversine > 65.0)
        assertTrue("Expected road distance > haversine ($roadDist vs $haversine)", roadDist > haversine * 1.2)
    }

    @Test
    fun testSeparatedRouteScheduleBreakdownMultiStop() {
        val stops = (1..8).map { idx ->
            Customer(
                id = "sched_$idx",
                name = "Pool Account $idx",
                phone = "555-010$idx",
                email = "p$idx@test.com",
                address = "$idx Bayshore Blvd, Tampa, FL",
                latitude = 27.9400 + (idx * 0.012),
                longitude = -82.4600 - (idx * 0.010),
                poolGallons = 18000,
                serviceDayOfWeek = "Monday",
                stopOrder = idx
            )
        }
        val result = RouteOptimizer.optimizeRoute(
            startLat = 27.9897,
            startLon = -82.2789,
            stops = stops
        )
        assertTrue("Driving time should be > 0", result.drivingMinutes > 0)
        assertTrue("Traffic delay should be >= 0", result.trafficDelayMinutes >= 0)
        assertTrue("Multi-stop service time must include all 8 pools (>= 160 min), was ${result.serviceMinutes}", result.serviceMinutes >= 160)
        assertTrue("8-pool route should include lunch/rest break time (> 0), was ${result.breakMinutes}", result.breakMinutes > 0)
        assertEquals(
            result.drivingMinutes + result.trafficDelayMinutes + result.serviceMinutes + result.breakMinutes,
            result.totalShiftMinutes
        )
        assertTrue(result.estimatedEndOfDayTimeFormatted.endsWith("AM") || result.estimatedEndOfDayTimeFormatted.endsWith("PM"))
    }

    @Test
    fun testMultiTechnicianDayRoutePlansNeverMergeTechnicians() {
        val techA = com.example.data.model.Technician(
            id = "tech_a",
            name = "Robert Offenbacker",
            pin = "1111",
            startLat = 27.9897,
            startLon = -82.2789
        )
        val techB = com.example.data.model.Technician(
            id = "tech_b",
            name = "Alex Martinez",
            pin = "2222",
            startLat = 28.0500,
            startLon = -82.4000
        )
        val mondayCustomers = listOf(
            Customer(
                id = "a1", name = "Alpha 1", phone = "1", email = "a1@t.com", address = "A1",
                latitude = 27.9910, longitude = -82.2800, serviceDayOfWeek = "Monday",
                assignedTechnician = "Robert Offenbacker", stopOrder = 1
            ),
            Customer(
                id = "a2", name = "Alpha 2", phone = "2", email = "a2@t.com", address = "A2",
                latitude = 27.9950, longitude = -82.2850, serviceDayOfWeek = "Monday",
                assignedTechnician = "Robert Offenbacker", stopOrder = 2
            ),
            Customer(
                id = "b1", name = "Beta 1", phone = "3", email = "b1@t.com", address = "B1",
                latitude = 28.0550, longitude = -82.4050, serviceDayOfWeek = "Monday",
                assignedTechnician = "Alex Martinez", stopOrder = 1
            ),
            Customer(
                id = "b2", name = "Beta 2", phone = "4", email = "b2@t.com", address = "B2",
                latitude = 28.0600, longitude = -82.4100, serviceDayOfWeek = "Monday",
                assignedTechnician = "Alex Martinez", stopOrder = 2
            )
        )

        val plans = RouteOptimizer.buildTechnicianDayRoutePlans(
            dayOfWeek = "Monday",
            dayCustomers = mondayCustomers,
            allTechnicians = listOf(techA, techB)
        )
        assertEquals("Should create 2 independent technician plans on Monday", 2, plans.size)
        val robertPlan = plans.first { it.technicianId == "tech_a" }
        val alexPlan = plans.first { it.technicianId == "tech_b" }
        assertEquals(setOf("a1", "a2"), robertPlan.optimizationResult.orderedCustomers.map { it.id }.toSet())
        assertEquals(setOf("b1", "b2"), alexPlan.optimizationResult.orderedCustomers.map { it.id }.toSet())
    }

    @Test
    fun testImmutableTechnicianDocIdAndBoundedWaypointRetention() {
        // Two technicians with identical display names must resolve to distinct Firestore doc IDs using immutable technicianId
        val docId1 = com.example.service.RouteTrackingService.resolveImmutableTechDocId("tech_101", "Alex Martinez")
        val docId2 = com.example.service.RouteTrackingService.resolveImmutableTechDocId("tech_202", "Alex Martinez")
        assertEquals("tech_101", docId1)
        assertEquals("tech_202", docId2)
        assertTrue(docId1 != docId2)

        // Waypoint retention must bound both age and total count
        val now = 1_700_000_000_000L
        val rawWaypoints = (1..300).map { i ->
            com.example.service.GpsWaypoint(
                latitude = 27.95 + (i * 0.0001),
                longitude = -82.45 - (i * 0.0001),
                timestamp = now - ((300 - i) * 60_000L) // 1 point per minute over 300 minutes
            )
        }
        val pruned = com.example.service.RouteTrackingService.pruneWaypoints(
            waypoints = rawWaypoints,
            nowMillis = now,
            retentionWindowMinutes = 120, // 2 hours
            maxWaypoints = 100
        )
        assertEquals("Should cap retained waypoints to maxWaypoints (100)", 100, pruned.size)
        assertTrue("All retained waypoints must be within 120-minute window", pruned.all { it.timestamp >= now - 120 * 60_000L })
    }

    @Test
    fun testDuplicateTechnicianNamesIsolatedByImmutableTechnicianId() {
        val techNorth = com.example.data.model.Technician(
            id = "tech_alex_north",
            name = "Alex Martinez",
            pin = "2111",
            startLat = 28.0800,
            startLon = -82.4200
        )
        val techSouth = com.example.data.model.Technician(
            id = "tech_alex_south",
            name = "Alex Martinez",
            pin = "2222",
            startLat = 27.8900,
            startLon = -82.5100
        )
        val mondayStops = listOf(
            Customer(
                id = "north_1", name = "North Pool 1", phone = "1", email = "n1@t.com", address = "N1",
                latitude = 28.0850, longitude = -82.4250, serviceDayOfWeek = "Monday",
                assignedTechnician = "Alex Martinez", assignedTechnicianId = "tech_alex_north", stopOrder = 1
            ),
            Customer(
                id = "north_2", name = "North Pool 2", phone = "2", email = "n2@t.com", address = "N2",
                latitude = 28.0900, longitude = -82.4300, serviceDayOfWeek = "Monday",
                assignedTechnician = "Alex Martinez", assignedTechnicianId = "tech_alex_north", stopOrder = 2
            ),
            Customer(
                id = "south_1", name = "South Pool 1", phone = "3", email = "s1@t.com", address = "S1",
                latitude = 27.8950, longitude = -82.5150, serviceDayOfWeek = "Monday",
                assignedTechnician = "Alex Martinez", assignedTechnicianId = "tech_alex_south", stopOrder = 1
            ),
            Customer(
                id = "south_2", name = "South Pool 2", phone = "4", email = "s2@t.com", address = "S2",
                latitude = 27.9000, longitude = -82.5200, serviceDayOfWeek = "Monday",
                assignedTechnician = "Alex Martinez", assignedTechnicianId = "tech_alex_south", stopOrder = 2
            )
        )

        val plans = RouteOptimizer.buildTechnicianDayRoutePlans(
            dayOfWeek = "Monday",
            dayCustomers = mondayStops,
            allTechnicians = listOf(techNorth, techSouth)
        )
        assertEquals("Two technicians with identical display names must remain separate plans", 2, plans.size)
        val northPlan = plans.first { it.technicianId == "tech_alex_north" }
        val southPlan = plans.first { it.technicianId == "tech_alex_south" }
        assertEquals(setOf("north_1", "north_2"), northPlan.assignedStops.map { it.id }.toSet())
        assertEquals(setOf("south_1", "south_2"), southPlan.assignedStops.map { it.id }.toSet())
    }

    @Test
    fun testCompletedStopsPreservedAtFrontDuringMidDayOptimization() {
        val depotLat = 27.9506
        val depotLon = -82.4572
        // Stop 1 and Stop 2 are far away from depot, but already completed earlier today.
        // Stop 3 is very close to Stop 2, and Stop 4 is far.
        val stop1Completed = Customer(
            id = "done_1", name = "Completed Stop 1", phone = "1", email = "1@t.com", address = "1",
            latitude = 28.0400, longitude = -82.4100, stopOrder = 1
        )
        val stop2Completed = Customer(
            id = "done_2", name = "Completed Stop 2", phone = "2", email = "2@t.com", address = "2",
            latitude = 28.0700, longitude = -82.3900, stopOrder = 2
        )
        val stop3PendingFar = Customer(
            id = "pend_far", name = "Pending Far Stop", phone = "3", email = "3@t.com", address = "3",
            latitude = 27.9550, longitude = -82.4550, stopOrder = 3
        )
        val stop4PendingNearLastCompleted = Customer(
            id = "pend_near_done2", name = "Pending Near Done 2", phone = "4", email = "4@t.com", address = "4",
            latitude = 28.0720, longitude = -82.3910, stopOrder = 4
        )

        val result = RouteOptimizer.optimizeRoute(
            startLat = depotLat,
            startLon = depotLon,
            stops = listOf(stop1Completed, stop2Completed, stop3PendingFar, stop4PendingNearLastCompleted),
            completedCustomerIds = setOf("done_1", "done_2")
        )

        assertEquals(2, result.preservedCompletedStopCount)
        assertEquals("Completed stop 1 must remain at index 0", "done_1", result.orderedCustomers[0].id)
        assertEquals("Completed stop 2 must remain at index 1", "done_2", result.orderedCustomers[1].id)
        assertEquals(
            "First pending stop after completed prefix should be closest to last completed stop (done_2)",
            "pend_near_done2",
            result.orderedCustomers[2].id
        )
        assertEquals("pend_far", result.orderedCustomers[3].id)
    }

    @Test
    fun testInvalidCustomerCoordinatesFlaggedWithVerificationWarningAndFallbackTravelBuffer() {
        val validStop = Customer(
            id = "v1", name = "Valid Stop", phone = "1", email = "v@t.com", address = "100 Main St",
            latitude = 27.9600, longitude = -82.4500, stopOrder = 1
        )
        val invalidStop = Customer(
            id = "inv1", name = "Unverified Address Stop", phone = "2", email = "i@t.com", address = "Unknown Rd",
            latitude = 0.0, longitude = 0.0, stopOrder = 2
        )

        val result = RouteOptimizer.optimizeRoute(
            startLat = 27.9506,
            startLon = -82.4572,
            stops = listOf(validStop, invalidStop)
        )

        assertEquals(1, result.invalidCoordinateCount)
        assertEquals(true, result.isEstimateIncomplete)
        assertEquals(com.example.util.RouteVerificationStatus.NEEDS_ADDRESS_VERIFICATION, result.verificationStatus)
        assertEquals(listOf("inv1"), result.invalidCoordinateCustomers.map { it.id })
        val invalidSchedule = result.stopSchedules.first { it.customerId == "inv1" }
        assertEquals(true, invalidSchedule.needsAddressVerification)
        assertTrue("Unverified stop must add non-zero fallback driving minutes", invalidSchedule.legDrivingMinutes >= 15)
    }

    @Test
    fun testPredictiveServiceDurationLearningExcludesAbnormalOutliersAndBlendsWithStandard() {
        val smallRes = Customer(
            id = "cust_small", name = "Small Residential", phone = "1", email = "s@t.com", address = "1 Palm",
            latitude = 27.95, longitude = -82.45, poolGallons = 12000
        )
        val largeRes = Customer(
            id = "cust_large", name = "Large Residential", phone = "2", email = "l@t.com", address = "2 Palm",
            latitude = 27.95, longitude = -82.45, poolGallons = 24000
        )
        val poolAndSpa = Customer(
            id = "cust_spa", name = "Vance Residence", phone = "3", email = "p@t.com", address = "3 Palm",
            latitude = 27.95, longitude = -82.45, poolGallons = 16000, equipmentNotes = "Pentair VS Pump + Heated Spillover Spa"
        )
        val commercialPool = Customer(
            id = "cust_comm", name = "Bayshore HOA Resort Community Pool", phone = "4", email = "c@t.com", address = "4 Palm",
            latitude = 27.95, longitude = -82.45, poolGallons = 45000, propertyType = "COMMERCIAL", commercialFacilityName = "Bayshore Resort"
        )

        // Baseline standards without history
        assertEquals(25, RouteOptimizer.predictStopServiceDuration(smallRes, emptyList()).standardEstimateMinutes)
        assertEquals(35, RouteOptimizer.predictStopServiceDuration(largeRes, emptyList()).standardEstimateMinutes)
        assertEquals(35, RouteOptimizer.predictStopServiceDuration(poolAndSpa, emptyList()).standardEstimateMinutes)
        assertEquals(50, RouteOptimizer.predictStopServiceDuration(commercialPool, emptyList()).standardEstimateMinutes)

        // Historical reports for smallRes (4 valid visits of 18 min + 2 abnormal outliers: 3 min and 240 min)
        val baseTs = 1_730_000_000_000L
        val reports = listOf(
            com.example.data.model.ServiceReport(
                id = "r1", customerId = "cust_small", customerName = "Small Residential", address = "1 Palm",
                serviceTimestamp = baseTs + 1000, technicianName = "Robert", freeChlorine = 3.0, totalChlorine = 3.0,
                pH = 7.4, totalAlkalinity = 100, calciumHardness = 250, cyanuricAcid = 40, saltPpm = 3000,
                serviceDurationMinutes = 18
            ),
            com.example.data.model.ServiceReport(
                id = "r2", customerId = "cust_small", customerName = "Small Residential", address = "1 Palm",
                serviceTimestamp = baseTs + 2000, technicianName = "Robert", freeChlorine = 3.0, totalChlorine = 3.0,
                pH = 7.4, totalAlkalinity = 100, calciumHardness = 250, cyanuricAcid = 40, saltPpm = 3000,
                serviceDurationMinutes = 18
            ),
            com.example.data.model.ServiceReport(
                id = "r3", customerId = "cust_small", customerName = "Small Residential", address = "1 Palm",
                serviceTimestamp = baseTs + 3000, technicianName = "Robert", freeChlorine = 3.0, totalChlorine = 3.0,
                pH = 7.4, totalAlkalinity = 100, calciumHardness = 250, cyanuricAcid = 40, saltPpm = 3000,
                serviceDurationMinutes = 18
            ),
            com.example.data.model.ServiceReport(
                id = "r4", customerId = "cust_small", customerName = "Small Residential", address = "1 Palm",
                serviceTimestamp = baseTs + 4000, technicianName = "Robert", freeChlorine = 3.0, totalChlorine = 3.0,
                pH = 7.4, totalAlkalinity = 100, calciumHardness = 250, cyanuricAcid = 40, saltPpm = 3000,
                serviceDurationMinutes = 18
            ),
            // Abnormal incomplete (< 8 min) and abandoned timer (> 180 min) outliers must be excluded
            com.example.data.model.ServiceReport(
                id = "r_outlier_low", customerId = "cust_small", customerName = "Small Residential", address = "1 Palm",
                serviceTimestamp = baseTs + 5000, technicianName = "Robert", freeChlorine = 3.0, totalChlorine = 3.0,
                pH = 7.4, totalAlkalinity = 100, calciumHardness = 250, cyanuricAcid = 40, saltPpm = 3000,
                serviceDurationMinutes = 3
            ),
            com.example.data.model.ServiceReport(
                id = "r_outlier_high", customerId = "cust_small", customerName = "Small Residential", address = "1 Palm",
                serviceTimestamp = baseTs + 6000, technicianName = "Robert", freeChlorine = 3.0, totalChlorine = 3.0,
                pH = 7.4, totalAlkalinity = 100, calciumHardness = 250, cyanuricAcid = 40, saltPpm = 3000,
                serviceDurationMinutes = 240
            )
        )

        val learnedSmall = RouteOptimizer.predictStopServiceDuration(smallRes, reports)
        assertEquals("Should only count the 4 valid historical visits", 4, learnedSmall.validHistoricalRecordCount)
        assertEquals("Should exclude the 2 abnormal outlier visits", 2, learnedSmall.excludedAbnormalRecordCount)
        assertEquals(25, learnedSmall.standardEstimateMinutes)
        assertEquals(18, learnedSmall.learnedEstimateMinutes)
    }

    @Test
    fun testPluggableRoadRoutingProviderDistinguishesVerifiedVsEstimatedAndReturnToDepot() = kotlinx.coroutines.runBlocking {
        val stopA = Customer(
            id = "a", name = "Stop A", phone = "1", email = "a@t.com", address = "A",
            latitude = 27.9600, longitude = -82.4400
        )
        val stopB = Customer(
            id = "b", name = "Stop B", phone = "2", email = "b@t.com", address = "B",
            latitude = 27.9800, longitude = -82.4200
        )

        val mockVerifiedProvider = object : com.example.util.RoadRoutingProvider {
            override suspend fun fetchRoadDistanceMatrixMiles(
                waypointsLatLon: List<Pair<Double, Double>>,
                timeoutMs: Long
            ): Array<DoubleArray>? {
                val n = waypointsLatLon.size
                return Array(n) { i ->
                    DoubleArray(n) { j ->
                        if (i == j) 0.0 else RouteOptimizer.calculateRoadDistanceMiles(
                            waypointsLatLon[i].first, waypointsLatLon[i].second,
                            waypointsLatLon[j].first, waypointsLatLon[j].second
                        )
                    }
                }
            }
        }

        val verifiedResult = RouteOptimizer.optimizeRouteWithRoadProvider(
            startLat = 27.9506,
            startLon = -82.4572,
            stops = listOf(stopA, stopB),
            provider = mockVerifiedProvider,
            config = com.example.util.RouteScheduleConfig(
                routeEndMode = com.example.util.RouteEndMode.RETURN_TO_START_OR_DEPOT
            )
        )
        assertEquals(com.example.util.RoutingDistanceSource.VERIFIED_ROAD_ROUTING, verifiedResult.routingSource)
        assertTrue("Return-to-depot distance should be > 0", verifiedResult.returnToDepotDistanceMiles > 0.0)

        val lastStopResult = RouteOptimizer.optimizeRoute(
            startLat = 27.9506,
            startLon = -82.4572,
            stops = listOf(stopA, stopB),
            config = com.example.util.RouteScheduleConfig(
                routeEndMode = com.example.util.RouteEndMode.LAST_STOP
            )
        )
        assertEquals(com.example.util.RoutingDistanceSource.ESTIMATED_ROAD_DISTANCE, lastStopResult.routingSource)
        assertTrue(
            "RETURN_TO_START_OR_DEPOT total miles (${verifiedResult.totalDistanceMiles}) must exceed LAST_STOP total miles (${lastStopResult.totalDistanceMiles}) by return leg (${verifiedResult.returnToDepotDistanceMiles})",
            verifiedResult.totalDistanceMiles > lastStopResult.totalDistanceMiles
        )
    }

    @Test
    fun testConcurrentDispatchEditsOfflineQueueFailedCloudBatchAndCrossTenantRestrictions() = kotlinx.coroutines.runBlocking {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            context,
            com.example.data.local.PoolDatabase::class.java
        ).allowMainThreadQueries().build()

        try {
            val repository = com.example.data.repository.PoolRepository(
                context = context,
                database = db
            )
            repository.clearQueuedDispatchOperations()
            val activeTenant = repository.activeTenantId.value

            val c1 = Customer(
                id = "c_mon_1", tenantId = activeTenant, name = "Pool One", phone = "1", email = "1@t.com",
                address = "1 Bay", latitude = 27.95, longitude = -82.45, serviceDayOfWeek = "Monday",
                assignedTechnician = "Alex Martinez", assignedTechnicianId = "tech_alex_1", stopOrder = 1
            )
            val c2 = Customer(
                id = "c_mon_2", tenantId = activeTenant, name = "Pool Two", phone = "2", email = "2@t.com",
                address = "2 Bay", latitude = 27.96, longitude = -82.46, serviceDayOfWeek = "Monday",
                assignedTechnician = "Alex Martinez", assignedTechnicianId = "tech_alex_1", stopOrder = 2
            )
            val crossTenantCust = Customer(
                id = "c_other_tenant", tenantId = "tenant_competitor_other", name = "Other Tenant Pool", phone = "3", email = "3@t.com",
                address = "3 Bay", latitude = 27.97, longitude = -82.47, serviceDayOfWeek = "Monday",
                assignedTechnician = "Alex Martinez", assignedTechnicianId = "tech_alex_1", stopOrder = 1
            )
            val otherTechCust = Customer(
                id = "c_other_tech", tenantId = activeTenant, name = "Other Tech Pool", phone = "4", email = "4@t.com",
                address = "4 Bay", latitude = 27.98, longitude = -82.48, serviceDayOfWeek = "Monday",
                assignedTechnician = "Robert Offenbacker", assignedTechnicianId = "tech_robert_1", stopOrder = 1
            )
            db.customerDao().insertCustomer(c1)
            db.customerDao().insertCustomer(c2)
            db.customerDao().insertCustomer(crossTenantCust)
            db.customerDao().insertCustomer(otherTechCust)

            // 1. Valid reorder succeeds locally and queues in persistent offline queue (CLOUD_PENDING) when unauthenticated/offline
            val initialRev = repository.getRouteRevision("Monday", "tech_alex_1")
            val appliedOutcome = repository.reorderCustomerRouteStops(
                dayOfWeek = "Monday",
                orderedCustomerIds = listOf("c_mon_2", "c_mon_1"),
                technicianName = "Alex Martinez",
                expectedRouteRevision = initialRev,
                technicianId = "tech_alex_1"
            )
            assertTrue("Expected Applied outcome, got $appliedOutcome", appliedOutcome is com.example.data.repository.RouteReorderOutcome.Applied)
            val newRev = (appliedOutcome as com.example.data.repository.RouteReorderOutcome.Applied).newRevision
            assertTrue("New revision ($newRev) must be > initial revision ($initialRev)", newRev > initialRev)
            assertTrue(
                "Sync state should be LOCAL_SAVED or CLOUD_PENDING when offline",
                repository.dispatchSyncState.value == com.example.data.repository.DispatchSyncState.LOCAL_SAVED ||
                    repository.dispatchSyncState.value == com.example.data.repository.DispatchSyncState.CLOUD_PENDING
            )
            val queuedOps = repository.getQueuedDispatchOperations()
            assertTrue("Offline queue must retain pending dispatch operation", queuedOps.isNotEmpty())
            // Simulate cloud batch failure / explicit offline queue pending state
            repository.enqueueOfflineDispatchOperation(queuedOps.first())
            assertEquals(com.example.data.repository.DispatchSyncState.CLOUD_PENDING, repository.dispatchSyncState.value)

            // 2. Concurrent dispatch edit from another device/session with stale revision is rejected and flagged CONFLICT_DETECTED
            val staleOutcome = repository.reorderCustomerRouteStops(
                dayOfWeek = "Monday",
                orderedCustomerIds = listOf("c_mon_1", "c_mon_2"),
                technicianName = "Alex Martinez",
                expectedRouteRevision = initialRev.coerceAtLeast(1L), // Stale revision (< newRev)!
                technicianId = "tech_alex_1"
            )
            assertTrue("Expected StaleRouteDetected outcome, got $staleOutcome", staleOutcome is com.example.data.repository.RouteReorderOutcome.StaleRouteDetected)
            assertEquals(com.example.data.repository.DispatchSyncState.CONFLICT_DETECTED, repository.dispatchSyncState.value)

            // 3. Cross-tenant modification attempt must be denied with CrossScopeDenied
            val crossTenantOutcome = repository.reorderCustomerRouteStops(
                dayOfWeek = "Monday",
                orderedCustomerIds = listOf("c_other_tenant"),
                technicianName = "Alex Martinez",
                technicianId = "tech_alex_1"
            )
            assertTrue("Cross-tenant reorder must be denied", crossTenantOutcome is com.example.data.repository.RouteReorderOutcome.CrossScopeDenied)

            // 4. Cross-technician modification attempt must be denied with CrossScopeDenied
            val crossTechOutcome = repository.reorderCustomerRouteStops(
                dayOfWeek = "Monday",
                orderedCustomerIds = listOf("c_other_tech"),
                technicianName = "Alex Martinez",
                technicianId = "tech_alex_1",
                allowCrossTechnicianReassignment = false
            )
            assertTrue("Cross-technician reorder must be denied", crossTechOutcome is com.example.data.repository.RouteReorderOutcome.CrossScopeDenied)
        } finally {
            db.close()
        }
    }

    @Test
    fun testLargeRouteOptimizationPerformanceAndWorkloadBalancingRecommendations() {
        // 1. 50-stop route optimization performance benchmark with O(1) matrix 2-Opt
        val fiftyStops = (1..50).map { i ->
            Customer(
                id = "perf_$i",
                name = "Tampa Stop $i",
                phone = "555-$i",
                email = "s$i@t.com",
                address = "$i Kennedy Blvd",
                latitude = 27.9000 + ((i * 17) % 50) * 0.004,
                longitude = -82.5000 + ((i * 23) % 50) * 0.004,
                serviceDayOfWeek = "Tuesday",
                assignedTechnician = "Robert Offenbacker",
                assignedTechnicianId = "tech_robert",
                stopOrder = i
            )
        }
        val t0 = System.currentTimeMillis()
        val opt50 = RouteOptimizer.optimizeRoute(
            startLat = 27.9897,
            startLon = -82.2789,
            stops = fiftyStops
        )
        val elapsedMs = System.currentTimeMillis() - t0
        assertEquals(50, opt50.orderedCustomers.size)
        assertTrue("50-stop matrix 2-Opt should complete quickly (< 1500ms), took ${elapsedMs}ms", elapsedMs < 1500L)
        assertTrue("Optimized 50-stop scrambled route should save mileage (>= 0)", opt50.savingsDistanceMiles >= 0.0)

        // 2. Intelligent Workload Balancing Recommendations (Overloaded Tech A -> Underloaded Tech B)
        val techOverloaded = com.example.data.model.Technician(
            id = "tech_over",
            name = "Robert Offenbacker",
            isLead = true,
            pin = "1111",
            startLat = 27.9897,
            startLon = -82.2789
        )
        val techUnderloaded = com.example.data.model.Technician(
            id = "tech_under",
            name = "Marcus Vance",
            isLead = true,
            pin = "2222",
            startLat = 28.0100,
            startLon = -82.3100
        )

        val overloadedStops = (1..12).map { i ->
            Customer(
                id = "over_$i",
                name = "Overloaded Account $i",
                phone = "555-01$i",
                email = "o$i@t.com",
                address = "$i Bloomingdale Ave",
                latitude = 28.0050 + (i * 0.003),
                longitude = -82.3050 - (i * 0.003),
                poolGallons = 22000,
                serviceDayOfWeek = "Wednesday",
                assignedTechnician = "Robert Offenbacker",
                assignedTechnicianId = "tech_over",
                stopOrder = i
            )
        }
        val underloadedStops = (1..3).map { i ->
            Customer(
                id = "under_$i",
                name = "Underloaded Account $i",
                phone = "555-02$i",
                email = "u$i@t.com",
                address = "$i Brandon Blvd",
                latitude = 28.0120 + (i * 0.002),
                longitude = -82.3120 - (i * 0.002),
                poolGallons = 15000,
                serviceDayOfWeek = "Wednesday",
                assignedTechnician = "Marcus Vance",
                assignedTechnicianId = "tech_under",
                stopOrder = i
            )
        }

        val plans = RouteOptimizer.buildTechnicianDayRoutePlans(
            dayOfWeek = "Wednesday",
            dayCustomers = overloadedStops + underloadedStops,
            allTechnicians = listOf(techOverloaded, techUnderloaded)
        )
        val suggestions = RouteOptimizer.generateWorkloadBalancingSuggestions(
            dayOfWeek = "Wednesday",
            plans = plans,
            allTechnicians = listOf(techOverloaded, techUnderloaded)
        )
        assertTrue("Workload balancer should suggest at least 1 stop reassignment from overloaded tech", suggestions.isNotEmpty())
        val topSuggestion = suggestions.first()
        assertEquals("tech_over", topSuggestion.fromTechnicianId)
        assertEquals("tech_under", topSuggestion.toTechnicianId)
        assertEquals(true, topSuggestion.isTargetQualified)
        assertTrue("Source technician shift minutes should decrease after reassignment", topSuggestion.fromTechAfterShiftMinutes < topSuggestion.fromTechBeforeShiftMinutes)
    }

    @Test
    fun testPredictiveServiceDurationPortfolioAndMultiFactorLearning() {
        val leadTech = com.example.data.model.Technician(
            id = "tech_lead",
            name = "Robert Offenbacker",
            isLead = true,
            truckNumber = "Truck #1"
        )
        val smallPool = Customer(
            id = "p_small", name = "Miller Small Pool", phone = "1", email = "m@t.com", address = "1 Oak",
            latitude = 27.95, longitude = -82.45, poolGallons = 11000, serviceDayOfWeek = "Monday",
            assignedTechnician = "Robert Offenbacker", assignedTechnicianId = "tech_lead"
        )
        val largePool = Customer(
            id = "p_large", name = "Henderson Large Pool", phone = "2", email = "h@t.com", address = "2 Oak",
            latitude = 27.96, longitude = -82.46, poolGallons = 24000, equipmentNotes = "DE Filter, Heater, Heavy oak leaves",
            serviceDayOfWeek = "Monday", assignedTechnician = "Robert Offenbacker", assignedTechnicianId = "tech_lead"
        )
        val spaPool = Customer(
            id = "p_spa", name = "Vance Pool & Spa", phone = "3", email = "v@t.com", address = "3 Oak",
            latitude = 27.97, longitude = -82.47, poolGallons = 16000, equipmentNotes = "Spillover Spa + Dual Pump",
            serviceDayOfWeek = "Friday", assignedTechnician = "Robert Offenbacker", assignedTechnicianId = "tech_lead"
        )
        val commPool = Customer(
            id = "p_comm", name = "Bayshore HOA Commercial", phone = "4", email = "b@t.com", address = "4 Oak",
            latitude = 27.98, longitude = -82.48, poolGallons = 45000, propertyType = "COMMERCIAL",
            commercialFacilityName = "Bayshore HOA", pumpRoomCode = "9912",
            serviceDayOfWeek = "Friday", assignedTechnician = "Robert Offenbacker", assignedTechnicianId = "tech_lead"
        )

        val baseTs = 1_750_000_000_000L // Peak summer timestamp
        val reports = listOf(
            com.example.data.model.ServiceReport(
                id = "sr_s1", customerId = "p_small", customerName = smallPool.name, address = smallPool.address,
                serviceTimestamp = baseTs, technicianName = leadTech.name, serviceDurationMinutes = 18
            ),
            com.example.data.model.ServiceReport(
                id = "sr_l1", customerId = "p_large", customerName = largePool.name, address = largePool.address,
                serviceTimestamp = baseTs, technicianName = leadTech.name, serviceDurationMinutes = 42, filterBackwashed = true, waterTempF = 88
            ),
            com.example.data.model.ServiceReport(
                id = "sr_sp1", customerId = "p_spa", customerName = spaPool.name, address = spaPool.address,
                serviceTimestamp = baseTs, technicianName = leadTech.name, serviceDurationMinutes = 48, waterTempF = 86
            ),
            com.example.data.model.ServiceReport(
                id = "sr_c1", customerId = "p_comm", customerName = commPool.name, address = commPool.address,
                serviceTimestamp = baseTs, technicianName = leadTech.name, serviceDurationMinutes = 65, filterBackwashed = true, waterTempF = 87
            )
        )

        val summary = RouteOptimizer.summarizePortfolioServiceDurations(
            customers = listOf(smallPool, largePool, spaPool, commPool),
            historicalReports = reports,
            allTechnicians = listOf(leadTech)
        )

        assertEquals(4, summary.archetypeRows.size)
        val rowByLabel = summary.archetypeRows.associateBy { it.archetypeLabel }
        assertEquals(25, rowByLabel["Small residential"]?.standardEstimateMinutes)
        assertEquals(18, rowByLabel["Small residential"]?.learnedEstimateMinutes)
        assertEquals(35, rowByLabel["Large residential"]?.standardEstimateMinutes)
        assertEquals(42, rowByLabel["Large residential"]?.learnedEstimateMinutes)
        assertEquals(50, rowByLabel["Commercial pool"]?.standardEstimateMinutes)
        assertEquals(65, rowByLabel["Commercial pool"]?.learnedEstimateMinutes)
        assertEquals(35, rowByLabel["Pool and spa"]?.standardEstimateMinutes)
        assertEquals(48, rowByLabel["Pool and spa"]?.learnedEstimateMinutes)

        assertTrue(
            "Commercial, Large Residential, and Pool & Spa accounts should be flagged as taking longer than expected",
            summary.longerThanExpectedCustomers.size >= 3
        )
        val largePred = summary.customerPredictions.first { it.customerId == "p_large" }
        assertTrue("DE Filter + heater + heavy leaves should produce positive equipment complexity", largePred.equipmentComplexityMinutes > 0)
        assertTrue("Summer water temp 88F should produce positive seasonal adjustment", largePred.seasonalAdjustmentMinutes > 0)
    }

    @Test
    fun testControlledAiDispatchAssistantQueriesAndDeterministicValidation() {
        val tenantId = "tenant_rainbow_pools"
        val techA = com.example.data.model.Technician(
            id = "tech_a", name = "Robert Offenbacker", truckNumber = "Truck #1", isLead = true, isActive = true,
            tenantId = tenantId, startLat = 27.9897, startLon = -82.2789
        )
        val techB = com.example.data.model.Technician(
            id = "tech_b", name = "Marcus Vance", truckNumber = "Truck #2", isLead = true, isActive = true,
            tenantId = tenantId, startLat = 28.0100, startLon = -82.3100
        )

        // Friday: Tech A overloaded with 11 pools; Tech B light with 2 pools
        val fridayTechACustomers = (1..11).map { i ->
            Customer(
                id = "fri_a_$i", tenantId = tenantId, name = "Friday Heavy Pool $i", phone = "555-1$i", email = "a$i@t.com",
                address = "$i Valrico Rd", latitude = 27.95 + i * 0.004, longitude = -82.30 - i * 0.004,
                poolGallons = 20000, monthlyRate = 210.0, serviceDayOfWeek = "Friday",
                assignedTechnician = techA.name, assignedTechnicianId = techA.id, stopOrder = i
            )
        }
        val fridayTechBCustomers = (1..2).map { i ->
            Customer(
                id = "fri_b_$i", tenantId = tenantId, name = "Friday Light Pool $i", phone = "555-2$i", email = "b$i@t.com",
                address = "$i Brandon Blvd", latitude = 28.01 + i * 0.002, longitude = -82.31 - i * 0.002,
                poolGallons = 14000, monthlyRate = 185.0, serviceDayOfWeek = "Friday",
                assignedTechnician = techB.name, assignedTechnicianId = techB.id, stopOrder = i
            )
        }
        val allCustomers = fridayTechACustomers + fridayTechBCustomers
        val lowChemInventory = listOf(
            com.example.data.model.ChemicalEntity(
                id = "chem_1", name = "Liquid Chlorine 12.5%", category = "Sanitizer",
                quantity = 1.0, unit = "gal", reorderThreshold = 5.0, location = "Truck #1", unitCost = 4.25, tenantId = tenantId
            ),
            com.example.data.model.ChemicalEntity(
                id = "chem_2", name = "Muriatic Acid 31.45%", category = "pH Balancer",
                quantity = 0.5, unit = "gal", reorderThreshold = 2.0, location = "Truck #1", unitCost = 6.50, tenantId = tenantId
            )
        )
        val reports = listOf(
            com.example.data.model.ServiceReport(
                id = "rep_slow_1", customerId = "fri_a_1", customerName = "Friday Heavy Pool 1", address = "1 Valrico Rd",
                technicianName = techA.name, serviceDurationMinutes = 52
            )
        )

        // 1. Additional pools tomorrow (Thursday -> Friday)
        val capEval = com.example.util.DispatchAiAssistantEngine.evaluateDispatchPrompt(
            prompt = "Which technician can handle three additional pools tomorrow?",
            activeDayOfWeek = "Thursday",
            activeTenantId = tenantId,
            customers = allCustomers,
            technicians = listOf(techA, techB),
            historicalReports = reports,
            chemicalInventory = lowChemInventory
        )
        assertTrue(capEval.isDispatchQuery)
        assertTrue("Capacity briefing should identify Marcus Vance as able to handle +3 pools", capEval.deterministicBriefing.contains("Marcus Vance"))

        // 2. Highest-cost & Most profitable route queries
        val costEval = com.example.util.DispatchAiAssistantEngine.evaluateDispatchPrompt(
            prompt = "Which routes are costing me the most money?",
            activeDayOfWeek = "Friday",
            activeTenantId = tenantId,
            customers = allCustomers,
            technicians = listOf(techA, techB),
            historicalReports = reports,
            chemicalInventory = lowChemInventory
        )
        assertTrue(costEval.deterministicBriefing.contains("HIGHEST-COST ROUTES"))

        val profitEval = com.example.util.DispatchAiAssistantEngine.evaluateDispatchPrompt(
            prompt = "Show me the most profitable route this month.",
            activeDayOfWeek = "Friday",
            activeTenantId = tenantId,
            customers = allCustomers,
            technicians = listOf(techA, techB),
            historicalReports = reports,
            chemicalInventory = lowChemInventory
        )
        assertTrue(profitEval.deterministicBriefing.contains("MOST PROFITABLE ROUTES"))

        // 3. Rebalance Friday's routes without changing customer service days
        val rebalanceEval = com.example.util.DispatchAiAssistantEngine.evaluateDispatchPrompt(
            prompt = "Rebalance Friday's routes without changing customer service days.",
            activeDayOfWeek = "Friday",
            activeTenantId = tenantId,
            customers = allCustomers,
            technicians = listOf(techA, techB),
            historicalReports = reports,
            chemicalInventory = lowChemInventory
        )
        val proposal = rebalanceEval.validatedProposal
        assertNotNull("Same-day Friday rebalance must generate a validated dispatch proposal", proposal)
        assertTrue("Proposal must pass deterministic validation", proposal!!.validation.isValid)
        assertTrue("Service days must be preserved", proposal.validation.serviceDaysPreserved)
        assertTrue("Proposal must require explicit admin approval", proposal.requiresAdminApproval)
        assertEquals("Friday", proposal.dayOfWeek)
        assertTrue(proposal.reassignments.all { it.serviceDayOfWeek == "Friday" && it.proposedServiceDayOfWeek == "Friday" })

        // 4. Deterministic validator MUST reject service-day changes or cross-tenant mutations
        val tamperedDayProposal = proposal.copy(
            reassignments = proposal.reassignments.map { it.copy(proposedServiceDayOfWeek = "Monday") }
        )
        val tamperedDayResult = com.example.util.DispatchAiAssistantEngine.validateDispatchProposal(
            proposal = tamperedDayProposal,
            activeTenantId = tenantId,
            allCustomers = allCustomers,
            allTechnicians = listOf(techA, techB),
            preserveCustomerServiceDays = true
        )
        assertFalse("Validator must reject service-day alteration when preserveCustomerServiceDays=true", tamperedDayResult.isValid)
        assertFalse(tamperedDayResult.serviceDaysPreserved)

        // 5. Truck chemicals tomorrow
        val truckEval = com.example.util.DispatchAiAssistantEngine.evaluateDispatchPrompt(
            prompt = "Which trucks need additional chemicals tomorrow?",
            activeDayOfWeek = "Thursday",
            activeTenantId = tenantId,
            customers = allCustomers,
            technicians = listOf(techA, techB),
            historicalReports = reports,
            chemicalInventory = lowChemInventory
        )
        assertTrue("Truck forecast should flag Truck #1 low stock", truckEval.deterministicBriefing.contains("Truck #1"))
        assertTrue(truckEval.deterministicBriefing.contains("Liquid Chlorine"))

        // 6. Customers taking longer than expected
        val durationEval = com.example.util.DispatchAiAssistantEngine.evaluateDispatchPrompt(
            prompt = "Which customers are consistently taking longer than expected?",
            activeDayOfWeek = "Friday",
            activeTenantId = tenantId,
            customers = allCustomers,
            technicians = listOf(techA, techB),
            historicalReports = reports,
            chemicalInventory = lowChemInventory
        )
        assertTrue("Should flag Friday Heavy Pool 1 (52m vs 35m std)", durationEval.deterministicBriefing.contains("Friday Heavy Pool 1"))
    }

    @Test
    fun testCustomerProfitabilityExactBenchmarkCalculation() {
        val report = com.example.util.CustomerProfitabilityEngine.calculateProfitability(
            inputs = com.example.util.CustomerProfitabilityInputs(
                monthlyServicePrice = 150.0,
                monthlyChemicalCost = 32.0,
                minutesPerWeeklyVisit = 25,
                hourlyLaborCost = 25.0,
                monthlyTransportationCost = 15.0
            ),
            targetMarginPercent = 40.0
        )

        assertEquals(57.86, report.monthlyContribution, 0.001)
        assertEquals(38.6, report.contributionMarginPercent, 0.05)
        assertEquals(694.33, report.annualContribution, 0.01)
        assertEquals(153.56, report.recommendedPriceForTargetMargin, 0.01)
        assertEquals(3.56, report.recommendedMonthlyIncrease, 0.01)
        assertTrue(report.shouldRecommendPriceIncrease)
        assertEquals(com.example.util.ProfitabilityHealthTier.HEALTHY, report.healthTier)
    }

    @Test
    fun testCustomerProfitabilityLiveAccountDerivationAndPriceRecommendation() {
        val tech = com.example.data.model.Technician(
            id = "tech_profit_1",
            name = "Robert Offenbacker",
            truckNumber = "Truck #1",
            isActive = true
        )
        val easyPool = Customer(
            id = "cust_easy_150",
            name = "Easy Compact Pool",
            address = "100 Main St, Seffner, FL",
            phone = "813-555-0101",
            email = "easy@example.com",
            serviceDayOfWeek = "Tuesday",
            stopOrder = 1,
            poolGallons = 10_000,
            poolType = "Chlorine",
            monthlyRate = 150.0,
            assignedTechnician = tech.name,
            assignedTechnicianId = tech.id,
            latitude = 27.9940,
            longitude = -82.2830,
            isActive = true
        )
        val heavyPool = Customer(
            id = "cust_heavy_150",
            name = "High-Demand Heavy Pool",
            address = "9900 Far Out Rd, Tampa, FL",
            phone = "813-555-0102",
            email = "heavy@example.com",
            serviceDayOfWeek = "Tuesday",
            stopOrder = 2,
            poolGallons = 32_000,
            poolType = "Chlorine + Spa",
            monthlyRate = 150.0,
            assignedTechnician = tech.name,
            assignedTechnicianId = tech.id,
            latitude = 28.1150,
            longitude = -82.4350,
            isActive = true
        )
        val now = System.currentTimeMillis()
        val reports = listOf(
            // Easy pool: fast 18-minute visits, minimal chemicals
            com.example.data.model.ServiceReport(
                id = "rep_easy_1",
                customerId = easyPool.id,
                customerName = easyPool.name,
                address = easyPool.address,
                serviceTimestamp = now - 7L * 86_400_000L,
                technicianName = tech.name,
                liquidChlorineOz = 32.0,
                muriaticAcidOz = 8.0,
                trichlorTabsCount = 1,
                serviceDurationMinutes = 18
            ),
            com.example.data.model.ServiceReport(
                id = "rep_easy_2",
                customerId = easyPool.id,
                customerName = easyPool.name,
                address = easyPool.address,
                serviceTimestamp = now - 14L * 86_400_000L,
                technicianName = tech.name,
                liquidChlorineOz = 32.0,
                muriaticAcidOz = 8.0,
                trichlorTabsCount = 1,
                serviceDurationMinutes = 18
            ),
            com.example.data.model.ServiceReport(
                id = "rep_easy_3",
                customerId = easyPool.id,
                customerName = easyPool.name,
                address = easyPool.address,
                serviceTimestamp = now - 21L * 86_400_000L,
                technicianName = tech.name,
                liquidChlorineOz = 32.0,
                muriaticAcidOz = 8.0,
                trichlorTabsCount = 1,
                serviceDurationMinutes = 18
            ),
            // Heavy pool: slow 50-minute visits, heavy chlorine + acid + shock + tabs
            com.example.data.model.ServiceReport(
                id = "rep_heavy_1",
                customerId = heavyPool.id,
                customerName = heavyPool.name,
                address = heavyPool.address,
                serviceTimestamp = now - 7L * 86_400_000L,
                technicianName = tech.name,
                liquidChlorineOz = 192.0,
                muriaticAcidOz = 32.0,
                trichlorTabsCount = 3,
                shockLbs = 1.0,
                serviceDurationMinutes = 50
            ),
            com.example.data.model.ServiceReport(
                id = "rep_heavy_2",
                customerId = heavyPool.id,
                customerName = heavyPool.name,
                address = heavyPool.address,
                serviceTimestamp = now - 14L * 86_400_000L,
                technicianName = tech.name,
                liquidChlorineOz = 192.0,
                muriaticAcidOz = 32.0,
                trichlorTabsCount = 3,
                shockLbs = 1.0,
                serviceDurationMinutes = 48
            ),
            com.example.data.model.ServiceReport(
                id = "rep_heavy_3",
                customerId = heavyPool.id,
                customerName = heavyPool.name,
                address = heavyPool.address,
                serviceTimestamp = now - 21L * 86_400_000L,
                technicianName = tech.name,
                liquidChlorineOz = 192.0,
                muriaticAcidOz = 32.0,
                trichlorTabsCount = 3,
                shockLbs = 1.0,
                serviceDurationMinutes = 52
            )
        )

        val portfolio = com.example.util.CustomerProfitabilityEngine.analyzePortfolioProfitability(
            customers = listOf(easyPool, heavyPool),
            historicalReports = reports,
            allTechnicians = listOf(tech)
        )

        val easyReport = portfolio.mostProfitableAccounts.first { it.customer.id == easyPool.id }.report
        val heavyReport = portfolio.mostProfitableAccounts.first { it.customer.id == heavyPool.id }.report

        assertTrue(
            "Easy $150/mo pool should have much higher margin than heavy $150/mo pool",
            easyReport.contributionMarginPercent > heavyReport.contributionMarginPercent + 30.0
        )
        assertTrue("Easy pool should derive actual chemical history", easyReport.provenance?.usesActualChemicalHistory == true)
        assertTrue("Heavy pool should use learned service duration", heavyReport.provenance?.usesLearnedServiceDuration == true)
        assertFalse("Easy pool should not need a price increase", easyReport.shouldRecommendPriceIncrease)
        assertTrue("Heavy $150/mo pool must recommend a price increase", heavyReport.shouldRecommendPriceIncrease)
        assertTrue(
            "Recommended price for heavy pool must be well above $150/mo (got ${heavyReport.recommendedPriceForTargetMargin})",
            heavyReport.recommendedPriceForTargetMargin > 220.0
        )
        assertEquals(heavyPool.id, portfolio.underpricedAccounts.first().customer.id)
    }

    @Test
    fun testDigitalPoolEquipmentProfilesAgeWarrantyAndMaintenanceIntelligence() {
        val now = com.example.util.EquipmentProfileEngine.parseIsoDateToMillis("2026-12-09")!!
        val install3YearsAgo = com.example.util.EquipmentProfileEngine.parseIsoDateToMillis("2023-08-09")!!
        val warrantyExpiringIn30Days = com.example.util.EquipmentProfileEngine.parseIsoDateToMillis("2027-01-08")!!
        val warrantyExpired20DaysAgo = com.example.util.EquipmentProfileEngine.parseIsoDateToMillis("2026-11-19")!!
        val maintenanceOverdue5Days = com.example.util.EquipmentProfileEngine.parseIsoDateToMillis("2026-12-04")!!

        val partsJson = com.example.util.EquipmentProfileEngine.serializeReplacementParts(
            listOf(
                com.example.util.EquipmentReplacementPart("Mechanical Shaft Seal Kit", "PS-1000", 1),
                com.example.util.EquipmentReplacementPart("Strainer Lid O-Ring", "350013", 1)
            )
        )
        val logsJson = com.example.util.EquipmentProfileEngine.serializeMaintenanceHistory(
            listOf(
                com.example.util.EquipmentMaintenanceLog(
                    id = "mnt_1",
                    dateMillis = now - 95L * 86_400_000L,
                    technicianName = "Robert Offenbacker",
                    taskSummary = "Cleaned cartridge elements & lubricated O-rings",
                    nextDueDateMillis = maintenanceOverdue5Days
                )
            )
        )
        val photosJson = com.example.util.EquipmentProfileEngine.serializePhotos(
            listOf(
                com.example.util.EquipmentPhotoEntry(
                    uri = "content://com.aistudio.poolcrm.vqrkz.fileprovider/service_photos/equipment/plate_1.jpg",
                    caption = "Data Plate Scan",
                    takenAtMillis = now,
                    isDataPlate = true
                )
            )
        )

        val pump = com.example.data.model.PoolEquipment(
            id = "eq_pump_1",
            customerId = "cust_1",
            category = com.example.data.model.EquipmentCategory.PUMP,
            manufacturer = "Pentair",
            modelNumber = "IntelliFlo3 VSF 011075",
            serialNumber = "SN-99482011",
            voltage = "230V",
            horsepowerOrCapacity = "3.0 THP",
            installDateMillis = install3YearsAgo,
            warrantyExpirationMillis = warrantyExpiringIn30Days,
            photoUrisJson = photosJson,
            replacementPartsJson = partsJson,
            maintenanceHistoryJson = logsJson,
            aiScannedDataPlate = true
        )
        val heater = com.example.data.model.PoolEquipment(
            id = "eq_heater_1",
            customerId = "cust_1",
            category = com.example.data.model.EquipmentCategory.HEATER,
            manufacturer = "Raypak",
            modelNumber = "P-R406A-EN-C",
            serialNumber = "RP-55401",
            voltage = "240V",
            horsepowerOrCapacity = "400,000 BTU",
            installDateMillis = com.example.util.EquipmentProfileEngine.parseIsoDateToMillis("2018-06-01"),
            warrantyExpirationMillis = warrantyExpired20DaysAgo
        )

        // 1. Equipment Age calculation
        val pumpAge = com.example.util.EquipmentProfileEngine.calculateEquipmentAge(pump.installDateMillis, now)
        assertNotNull(pumpAge)
        assertEquals(3, pumpAge!!.years)
        assertEquals(4, pumpAge.months)
        assertEquals("3y 4m old", pumpAge.formattedAge)
        assertFalse(pumpAge.isAgingAsset)

        val heaterAge = com.example.util.EquipmentProfileEngine.calculateEquipmentAge(heater.installDateMillis, now)
        assertNotNull(heaterAge)
        assertTrue("8+ year old heater should be flagged as an aging asset", heaterAge!!.isAgingAsset)

        // 2. Warranty status & automatic reminders
        val pumpWarranty = com.example.util.EquipmentProfileEngine.evaluateWarrantyStatus(pump.warrantyExpirationMillis, now)
        assertEquals(com.example.util.WarrantyStatusLevel.EXPIRING_SOON, pumpWarranty.level)
        assertEquals(30L, pumpWarranty.daysRemaining)
        assertNotNull(pumpWarranty.reminderMessage)

        val heaterWarranty = com.example.util.EquipmentProfileEngine.evaluateWarrantyStatus(heater.warrantyExpirationMillis, now)
        assertEquals(com.example.util.WarrantyStatusLevel.EXPIRED, heaterWarranty.level)

        // 3. Serialization round-trip
        assertEquals(2, com.example.util.EquipmentProfileEngine.parseReplacementParts(pump.replacementPartsJson).size)
        assertEquals(1, com.example.util.EquipmentProfileEngine.parsePhotos(pump.photoUrisJson).size)
        assertEquals(1, com.example.util.EquipmentProfileEngine.parseMaintenanceHistory(pump.maintenanceHistoryJson).size)

        // 4. Portfolio intelligence & automatic reminders (expiring warranty + expired warranty + overdue maintenance)
        val customer = Customer(
            id = "cust_1",
            name = "Smith Residence",
            address = "100 Pool Ln",
            phone = "813-555-0100",
            email = "smith@example.com",
            serviceDayOfWeek = "Monday",
            latitude = 27.9940,
            longitude = -82.2830
        )
        val intelligence = com.example.util.EquipmentProfileEngine.evaluatePortfolioEquipmentIntelligence(
            equipmentList = listOf(pump, heater),
            customers = listOf(customer),
            nowMillis = now
        )
        assertEquals(2, intelligence.totalEquipmentCount)
        assertEquals(1, intelligence.aiScannedCount)
        assertEquals(1, intelligence.expiringSoonWarrantiesCount)
        assertEquals(1, intelligence.expiredWarrantiesCount)
        assertEquals(1, intelligence.maintenanceRemindersCount)
        assertEquals(3, intelligence.urgentReminders.size)
    }

    @Test
    fun testPremiumCustomerPortalArrivalEtaRecommendationsAndEstimateStatus() {
        val now = com.example.util.EquipmentProfileEngine.parseIsoDateToMillis("2026-12-09")!!
        val tech = com.example.data.model.Technician(
            id = "tech_001",
            name = "Robert Offenbacker",
            truckNumber = "Truck #1",
            isLead = true,
            isActive = true
        )
        val cust1 = Customer(
            id = "cust_portal_1",
            name = "Elena Vance",
            address = "105 Harbor View Dr, Brandon, FL",
            phone = "813-555-0144",
            email = "elena@example.com",
            serviceDayOfWeek = "Tuesday",
            stopOrder = 1,
            assignedTechnician = "Robert Offenbacker",
            assignedTechnicianId = "tech_001",
            poolType = "Saltwater",
            latitude = 27.9378,
            longitude = -82.2859
        )
        val cust2 = Customer(
            id = "cust_portal_2",
            name = "Marcus Sterling",
            address = "220 Oak Crest Ct, Brandon, FL",
            phone = "813-555-0199",
            email = "marcus@example.com",
            serviceDayOfWeek = "Tuesday",
            stopOrder = 2,
            assignedTechnician = "Robert Offenbacker",
            assignedTechnicianId = "tech_001",
            latitude = 27.9420,
            longitude = -82.2901
        )

        val eta = com.example.util.CustomerPortalEngine.computeCustomerArrivalEstimate(
            customer = cust2,
            allCustomers = listOf(cust1, cust2),
            allTechnicians = listOf(tech),
            allReports = emptyList()
        )
        assertEquals("Tuesday", eta.serviceDayOfWeek)
        assertEquals("Robert Offenbacker", eta.technicianName)
        assertEquals("Truck #1", eta.truckNumber)
        assertEquals(2, eta.totalStopsOnRoute)
        assertFalse(eta.isEstimatedFallback)
        assertTrue(eta.estimatedArrivalTime.contains(":"))

        val report = com.example.data.model.ServiceReport(
            id = "rep_portal_1",
            customerId = cust1.id,
            customerName = cust1.name,
            address = cust1.address,
            serviceTimestamp = now,
            freeChlorine = 0.8,
            pH = 7.9,
            cyanuricAcid = 95,
            saltPpm = 2400,
            filterPressurePsi = 28,
            waterClarity = "Slightly Cloudy"
        )
        val equipment = com.example.data.model.PoolEquipment(
            id = "eq_portal_1",
            customerId = cust1.id,
            category = com.example.data.model.EquipmentCategory.PUMP,
            manufacturer = "Pentair",
            modelNumber = "IntelliFlo3",
            warrantyExpirationMillis = com.example.util.EquipmentProfileEngine.parseIsoDateToMillis("2027-01-01")
        )
        val recs = com.example.util.CustomerPortalEngine.buildMaintenanceRecommendations(
            customer = cust1,
            reports = listOf(report),
            equipmentList = listOf(equipment),
            nowMillis = now
        )
        assertTrue("Should generate chemistry, filter PSI, salt, clarity, and warranty recommendations", recs.size >= 5)
        assertEquals(com.example.util.PortalRecommendationSeverity.ACTION_NEEDED, recs.first().severity)

        val openWo = com.example.data.model.WorkOrder(
            id = "wo_est_1",
            customerId = cust1.id,
            customerName = cust1.name,
            category = "Pump / Motor Repair",
            estimate = 485.0,
            status = "OPEN",
            notes = "Replace shaft seal & capacitor"
        )
        assertEquals(
            com.example.util.PortalEstimateStatus.AWAITING_APPROVAL,
            com.example.util.CustomerPortalEngine.resolveEstimatePortalStatus(openWo)
        )
        val approvedWo = openWo.copy(
            status = "SCHEDULED",
            notes = "${openWo.notes}\n[PORTAL APPROVED by Elena Vance on Dec 9, 2026]"
        )
        assertEquals(
            com.example.util.PortalEstimateStatus.APPROVED,
            com.example.util.CustomerPortalEngine.resolveEstimatePortalStatus(approvedWo)
        )

        val updatedNotes = com.example.util.CustomerPortalEngine.upsertTaggedCustomerNote(
            existingNotes = "Side gate lock\n[VACATION HOLD: 2026-11-01 to 2026-11-05]",
            tagPrefix = com.example.util.CustomerPortalEngine.VACATION_NOTE_PREFIX,
            newTagLine = "[VACATION HOLD: 2026-12-20 to 2026-12-28 • Continue weekly care]"
        )
        assertEquals(1, updatedNotes.lines().count { it.startsWith("[VACATION HOLD:") })
        assertTrue(updatedNotes.contains("2026-12-20 to 2026-12-28"))
    }

    @Test
    fun testCommercialPortalMultiPropertyAndComplianceEvaluation() {
        val propA = Customer(
            id = "comm_a",
            name = "Bayside Resort — North Tower",
            commercialFacilityName = "Bayside Resort North",
            propertyType = com.example.data.model.PropertyType.COMMERCIAL.name,
            address = "100 Bayfront Blvd",
            phone = "813-555-0200",
            email = "facilities@baysideresort.com",
            latitude = 27.95,
            longitude = -82.45
        )
        val propB = Customer(
            id = "comm_b",
            name = "Bayside Resort — South Cabana",
            commercialFacilityName = "Bayside Resort South",
            propertyType = com.example.data.model.PropertyType.COMMERCIAL.name,
            address = "150 Bayfront Blvd",
            phone = "813-555-0201",
            email = "facilities@baysideresort.com",
            latitude = 27.94,
            longitude = -82.45
        )
        val managed = com.example.util.CustomerPortalEngine.findManagedProperties(propA, listOf(propA, propB))
        assertEquals(2, managed.size)

        val mainPool = com.example.data.model.BodyOfWater(
            id = "bow_main",
            customerId = propA.id,
            name = "Main Resort Pool",
            waterType = "POOL",
            gallons = 85000,
            minFlowRateGpm = 120.0,
            maxFilterPressurePsi = 25.0,
            requiresDailyLog = true
        )
        val passReport = com.example.data.model.ServiceReport(
            id = "comm_rep_pass",
            customerId = propA.id,
            customerName = propA.name,
            address = propA.address,
            bodyOfWaterId = mainPool.id,
            bodyOfWaterName = mainPool.name,
            freeChlorine = 3.2,
            pH = 7.4,
            totalAlkalinity = 100,
            waterTempF = 82,
            flowRateGpm = 140.0,
            filterPressurePsi = 18,
            waterClarity = "Crystal Clear"
        )
        val flagReport = com.example.data.model.ServiceReport(
            id = "comm_rep_flag",
            customerId = propA.id,
            customerName = propA.name,
            address = propA.address,
            bodyOfWaterId = mainPool.id,
            bodyOfWaterName = mainPool.name,
            freeChlorine = 0.5,
            pH = 8.0,
            totalAlkalinity = 110,
            waterTempF = 84,
            flowRateGpm = 95.0,
            filterPressurePsi = 30,
            waterClarity = "Cloudy"
        )

        val summary = com.example.util.CustomerPortalEngine.evaluateCommercialCompliance(
            customer = propA,
            reports = listOf(passReport, flagReport),
            bodiesOfWater = listOf(mainPool)
        )
        assertEquals(2, summary.totalLogs)
        assertEquals(1, summary.compliantLogs)
        assertEquals(1, summary.flaggedLogs)
        assertEquals(50.0, summary.complianceRatePercent, 0.01)
        val flaggedRow = summary.rows.first { it.reportId == flagReport.id }
        assertFalse(flaggedRow.isCompliant)
        assertTrue("Flagged row should catch low Cl, high pH, low GPM, high PSI, and clarity", flaggedRow.flags.size == 5)
    }

    @Test
    fun testModuleAExecutiveBiProvenanceAndOverheadTransparency() {
        val now = System.currentTimeMillis()
        val activeCustomer = Customer(
            id = "bi_c1",
            name = "Active Pool Account",
            address = "100 Main St",
            phone = "813-555-0101",
            email = "active@example.com",
            latitude = 27.9506,
            longitude = -82.4572,
            serviceDayOfWeek = "Monday",
            monthlyRate = 200.0,
            isActive = true
        )
        val inactiveCustomer = Customer(
            id = "bi_c2",
            name = "Canceled Pool Account",
            address = "200 Oak St",
            phone = "813-555-0102",
            email = "inactive@example.com",
            latitude = 27.9600,
            longitude = -82.4600,
            serviceDayOfWeek = "Monday",
            monthlyRate = 180.0,
            isActive = false
        )
        val invoices = listOf(
            com.example.data.model.Invoice(
                id = "inv_paid_recent",
                invoiceNumber = "INV-1001",
                customerId = activeCustomer.id,
                customerName = activeCustomer.name,
                customerEmail = activeCustomer.email,
                amount = 200.0,
                issueDate = now - 10L * 86_400_000L,
                dueDate = now - 5L * 86_400_000L,
                paidDate = now - 4L * 86_400_000L,
                status = "PAID"
            ),
            com.example.data.model.Invoice(
                id = "inv_overdue_45d",
                invoiceNumber = "INV-1002",
                customerId = activeCustomer.id,
                customerName = activeCustomer.name,
                customerEmail = activeCustomer.email,
                amount = 150.0,
                issueDate = now - 60L * 86_400_000L,
                dueDate = now - 45L * 86_400_000L,
                status = "OVERDUE"
            )
        )

        // Case 1: Fixed overhead NOT configured -> Net Operating Profit MUST be UNAVAILABLE (never fabricated)
        val reportWithoutOverhead = com.example.util.BusinessIntelligenceEngine.buildExecutiveReport(
            customers = listOf(activeCustomer, inactiveCustomer),
            reports = emptyList(),
            invoices = invoices,
            technicians = emptyList(),
            chemicalInventory = emptyList(),
            config = com.example.util.ExecutiveFinancialConfig(monthlyFixedOverheadUsd = null),
            nowMillis = now
        )
        assertEquals(200.0, reportWithoutOverhead.mrr.value ?: -1.0, 0.01)
        assertEquals(com.example.util.FinancialDataProvenance.ACTUAL, reportWithoutOverhead.mrr.provenance)
        assertEquals(com.example.util.FinancialDataProvenance.UNAVAILABLE, reportWithoutOverhead.monthlyFixedOverhead.provenance)
        assertEquals(com.example.util.FinancialDataProvenance.UNAVAILABLE, reportWithoutOverhead.netOperatingProfit.provenance)
        assertEquals(50.0, reportWithoutOverhead.customerRetentionRate.value ?: -1.0, 0.01)
        assertEquals(1, reportWithoutOverhead.invoiceAging.days31To60Count)
        assertEquals(150.0, reportWithoutOverhead.invoiceAging.days31To60Amount, 0.01)

        // Case 2: Fixed overhead configured -> Net Operating Profit becomes computable
        val reportWithOverhead = com.example.util.BusinessIntelligenceEngine.buildExecutiveReport(
            customers = listOf(activeCustomer, inactiveCustomer),
            reports = emptyList(),
            invoices = invoices,
            technicians = emptyList(),
            chemicalInventory = emptyList(),
            config = com.example.util.ExecutiveFinancialConfig(monthlyFixedOverheadUsd = 40.0),
            nowMillis = now
        )
        assertNotNull(reportWithOverhead.netOperatingProfit.value)
        assertNotEquals(com.example.util.FinancialDataProvenance.UNAVAILABLE, reportWithOverhead.netOperatingProfit.provenance)
    }

    @Test
    fun testModuleBWorkOrderEquipmentLinkageRoundTrip() {
        val original = com.example.data.model.WorkOrder(
            id = "wo_link_1",
            customerId = "cust_eq_1",
            customerName = "Vance Residence",
            category = com.example.data.model.WorkOrder.suggestCategoryForEquipment(com.example.data.model.EquipmentCategory.PUMP),
            notes = "Replace mechanical shaft seal",
            equipmentId = "eq_pump_42",
            equipmentSummary = "Pentair IntelliFlo3 VSF"
        )
        assertEquals("Pump / Motor Repair", original.category)
        val encoded = com.example.data.model.WorkOrderJsonCodec.toJsonArrayString(listOf(original))
        val decoded = com.example.data.model.WorkOrderJsonCodec.fromJsonArrayString(encoded)
        assertEquals(1, decoded.size)
        assertEquals("eq_pump_42", decoded.first().equipmentId)
        assertEquals("Pentair IntelliFlo3 VSF", decoded.first().equipmentSummary)
    }

    @Test
    fun testModuleCServiceQaExceptionDetectionAndNonPunitivePolicy() {
        val commercialCustomer = Customer(
            id = "qa_comm_1",
            name = "Harbor Club Pool",
            address = "500 Bayshore Blvd",
            phone = "813-555-0188",
            email = "mgr@harborclub.com",
            latitude = 27.9400,
            longitude = -82.4600,
            serviceDayOfWeek = "Monday",
            propertyType = "COMMERCIAL"
        )
        val flawedReport = com.example.data.model.ServiceReport(
            id = "rep_qa_1",
            customerId = commercialCustomer.id,
            customerName = commercialCustomer.name,
            address = commercialCustomer.address,
            freeChlorine = 0.4, // HIGH severity chemistry issue
            pH = 8.1,           // WARNING/HIGH pH issue
            filterPressurePsi = 28,
            flowRateGpm = 0.0,  // Missing required commercial flow rate
            gateLockedOnDeparture = false, // HIGH severity safety issue
            photoUri = "",      // Missing photo proof
            serviceDurationMinutes = 5,
            technicianNotes = "Pump motor making loud grinding noise and small leak at union"
        )
        val eval = com.example.util.ServiceQualityAssuranceEngine.evaluateServiceReport(
            report = flawedReport,
            customer = commercialCustomer
        )
        assertTrue("Non-punitive policy must always be enforced", eval.nonPunitivePolicyEnforced)
        assertTrue("Flawed commercial report must require human admin review", eval.requiresAdminReview)
        assertEquals(com.example.data.model.QaSeverity.HIGH, eval.overallSeverity)
        assertFalse(eval.photoVerified)
        assertTrue(eval.findings.any { it.code == "CHEM_FREE_CL_OUT_OF_RANGE" })
        assertTrue(eval.findings.any { it.code == "HIGH_FILTER_PSI" })
        assertTrue(eval.findings.any { it.code == "TECH_OBSERVATION_FOLLOWUP" })
        assertTrue(eval.findings.any { it.code == "CHECKLIST_FLOW_RATE_LOGGED" })
        assertTrue(eval.findings.any { it.code == "CHECKLIST_GATE_LOCKED" })

        val entity = com.example.util.ServiceQualityAssuranceEngine.buildReviewEntity(
            tenantId = "tenant_rainbow_pools",
            report = flawedReport,
            evaluation = eval
        )
        assertTrue(entity.nonPunitivePolicyEnforced)
        assertEquals(com.example.data.model.QaReviewStatus.PENDING_REVIEW, entity.reviewStatus)
    }

    @Test
    fun testModuleDOperationalAutomationIdempotencyApprovalGateAndRetryBackoff() {
        val tenantId = "tenant_rainbow_pools"
        val rules = com.example.util.OperationalAutomationEngine.defaultStarterRules(tenantId)
        val event = com.example.util.AutomationEventContext(
            triggerType = com.example.data.model.AutomationTriggerType.SERVICE_REPORT_SAVED,
            targetEntityId = "cust_psi_1",
            targetEntityName = "Miller Pool",
            numericMetric = 28.0, // >= 26 PSI triggers CREATE_REPAIR_WORK_ORDER
            detailSummary = "Filter pressure reached 28 PSI",
            dayBucket = "2026-12-09"
        )

        // First evaluation produces 1 approval-gated execution
        val firstPass = com.example.util.OperationalAutomationEngine.evaluateEvent(
            tenantId = tenantId,
            rules = rules,
            event = event,
            existingIdempotencyKeys = emptySet()
        )
        assertEquals(1, firstPass.size)
        val exec = firstPass.first()
        assertTrue("Sensitive work order action MUST require Admin approval", exec.requiresAuthorization)
        assertEquals(com.example.data.model.AutomationExecutionStatus.AWAITING_APPROVAL, exec.status)

        // Second evaluation with same idempotency key produces 0 duplicates
        val secondPass = com.example.util.OperationalAutomationEngine.evaluateEvent(
            tenantId = tenantId,
            rules = rules,
            event = event,
            existingIdempotencyKeys = setOf(exec.idempotencyKey)
        )
        assertTrue("Idempotency key must prevent duplicate execution", secondPass.isEmpty())

        // Retry backoff schedules attempt 1/3, then 2/3, then exhausts at 3/3 while preserving all attempts
        val retry1 = com.example.util.OperationalAutomationEngine.scheduleRetryOrFail(exec, "Network timeout #1", nowMillis = 1000L)
        assertEquals(com.example.data.model.AutomationExecutionStatus.RETRYING, retry1.status)
        assertEquals(1, retry1.retryCount)
        assertNotNull(retry1.nextRetryAtMillis)

        val retry2 = com.example.util.OperationalAutomationEngine.scheduleRetryOrFail(retry1, "Network timeout #2", nowMillis = 2000L)
        val retry3 = com.example.util.OperationalAutomationEngine.scheduleRetryOrFail(retry2, "Network timeout #3", nowMillis = 3000L)
        assertEquals(com.example.data.model.AutomationExecutionStatus.FAILED, retry3.status)
        assertEquals(3, retry3.retryCount)
        assertTrue(com.example.util.OperationalAutomationEngine.parseAuditLog(retry3.auditLogJson).size >= 4)
        val preservedAttempts = com.example.util.OperationalAutomationEngine.parseAttemptHistory(retry3.attemptHistoryJson)
        assertEquals("All 3 failed attempts must be preserved in attemptHistoryJson", 3, preservedAttempts.size)
        assertEquals("Network timeout #1", preservedAttempts[0].errorMessage)
        assertEquals("Network timeout #3", preservedAttempts[2].errorMessage)

        // Admin approval transitions status through RUNNING -> SUCCEEDED and records actor in audit log
        val approved = com.example.util.OperationalAutomationEngine.markAuthorizedAndExecuted(
            execution = exec,
            adminActor = "Robert Offenbacker",
            resultSummary = "Created filter clean work order"
        )
        assertEquals(com.example.data.model.AutomationExecutionStatus.SUCCEEDED, approved.status)
        assertEquals("Robert Offenbacker", approved.authorizedBy)
    }

    @Test
    fun testModuleECentralAiGatewayPiiRedactionAndStructuredJsonValidation() {
        val rawPrompt = "Customer elena.vance@example.com phone (813) 234-5678 gate code #4412 needs filter help."
        val (scrubbed, count) = com.example.util.CentralAiGateway.redactCustomerPii(rawPrompt)
        assertEquals(3, count)
        assertFalse("Email must be redacted", scrubbed.contains("elena.vance@example.com"))
        assertFalse("Phone must be redacted", scrubbed.contains("234-5678"))
        assertFalse("Gate code must be redacted", scrubbed.contains("#4412"))
        assertTrue(scrubbed.contains("[REDACTED_EMAIL]"))
        assertTrue(scrubbed.contains("[REDACTED_PHONE]"))
        assertTrue(scrubbed.contains("[REDACTED_ACCESS_CODE]"))

        val validJson = com.example.util.CentralAiGateway.validateStructuredJson(
            rawJson = """{"manufacturer":"Pentair","modelNumber":"011075"}""",
            requiredFields = listOf("manufacturer", "modelNumber")
        )
        assertTrue(validJson.isSuccess)

        val invalidJson = com.example.util.CentralAiGateway.validateStructuredJson(
            rawJson = """{"manufacturer":"Pentair"}""",
            requiredFields = listOf("manufacturer", "modelNumber")
        )
        assertTrue("Missing required JSON field must fail validation", invalidJson.isFailure)
    }
}





