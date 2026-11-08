package com.example

import com.example.data.model.Customer
import com.example.util.ChemicalCalculator
import com.example.util.ChemLevelStatus
import com.example.util.RouteOptimizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
