package com.example.util

import com.example.data.model.Customer
import com.example.data.model.ServiceReport
import com.example.data.model.WorkOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PoolHealthEngineTest {

    private fun sampleCustomer(
        id: String = "cust_1",
        gallons: Int = 15000,
        poolType: String = "Chlorine",
        gateCode: String = "1234",
        petWarning: String = "",
        rate: Double = 175.0
    ) = Customer(
        id = id,
        name = "Test Pool $id",
        phone = "813-555-0100",
        email = "$id@example.com",
        address = "100 Palm Blvd",
        latitude = 27.99,
        longitude = -82.28,
        gateCode = gateCode,
        petWarning = petWarning,
        poolGallons = gallons,
        poolType = poolType,
        monthlyRate = rate,
        serviceDayOfWeek = "Monday"
    )

    @Test
    fun `pristine balanced report yields grade A and pristine tier`() {
        val now = 1_700_000_000_000L
        val cust = sampleCustomer()
        val report = ServiceReport(
            id = "rep_1",
            customerId = cust.id,
            customerName = cust.name,
            address = cust.address,
            serviceTimestamp = now - 86_400_000L, // 1 day ago
            freeChlorine = 3.2,
            pH = 7.5,
            totalAlkalinity = 100,
            calciumHardness = 300,
            cyanuricAcid = 40,
            waterClarity = "Crystal Clear",
            liquidChlorineOz = 64.0,
            muriaticAcidOz = 16.0,
            trichlorTabsCount = 2
        )

        val health = PoolHealthEngine.evaluateCustomerHealth(cust, listOf(report), nowMillis = now)
        assertEquals("A", health.grade)
        assertEquals(PoolHealthTier.PRISTINE, health.tier)
        assertTrue(health.score >= 90)
        assertTrue(health.avgMonthlyChemCostEstimate > 0.0)
    }

    @Test
    fun `algae bloom and low chlorine triggers attention tier`() {
        val now = 1_700_000_000_000L
        val cust = sampleCustomer()
        val report = ServiceReport(
            id = "rep_bad",
            customerId = cust.id,
            customerName = cust.name,
            address = cust.address,
            serviceTimestamp = now - (16L * 86_400_000L),
            freeChlorine = 0.2,
            pH = 8.2,
            totalAlkalinity = 180,
            calciumHardness = 450,
            cyanuricAcid = 40,
            waterClarity = "Algae Bloom"
        )

        val health = PoolHealthEngine.evaluateCustomerHealth(cust, listOf(report), nowMillis = now)
        assertEquals(PoolHealthTier.ATTENTION, health.tier)
        assertTrue(health.score < 70)
    }

    @Test
    fun `route preflight calculates loadout gate counts and active repairs accurately`() {
        val c1 = sampleCustomer(id = "c1", gateCode = "4411", petWarning = "Dog in yard")
        val c2 = sampleCustomer(id = "c2", poolType = "Saltwater", gateCode = "")
        val wo = WorkOrder(
            id = "wo_1",
            customerId = "c1",
            customerName = c1.name,
            category = "Pump Repair",
            status = "OPEN"
        )

        val preFlight = PoolHealthEngine.buildRoutePreFlightSummary(
            dayCustomers = listOf(c1, c2),
            completedCustomerIds = emptySet(),
            allReports = emptyList(),
            activeWorkOrders = listOf(wo)
        )

        assertEquals(2, preFlight.totalStops)
        assertEquals(30_000, preFlight.totalGallons)
        assertEquals(1, preFlight.gateReadyCount)
        assertEquals(1, preFlight.gateRequiredMissingCount)
        assertEquals(1, preFlight.petWarningCount)
        assertEquals(1, preFlight.openRepairsOnRouteCount)
        assertTrue(preFlight.estimatedChlorineGallons > 0.0)
        assertTrue(preFlight.estimatedAcidGallons > 0.0)
        assertEquals(2, preFlight.estimatedTabsCount) // only non-salt pool c1 uses tabs
    }
}
