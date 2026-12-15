package com.example.util

import com.example.data.model.ChemicalEntity
import com.example.data.model.ServiceReport
import com.example.data.model.Technician
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChemicalInventoryDeductionEngineTest {

    private val technicians = listOf(
        Technician(id = "t1", name = "Robert Offenbacker", pin = "1234", truckNumber = "Truck #1"),
        Technician(id = "t2", name = "Alex Martinez", pin = "2244", truckNumber = "Truck #2")
    )

    private fun sampleInventory(): List<ChemicalEntity> = listOf(
        ChemicalEntity("c1_t1", "Liquid Chlorine (12.5%)", "Sanitizer", 35.0, "Gallons", 10.0, location = "Truck #1", unitCost = 4.50),
        ChemicalEntity("c2_t1", "31.45% Muriatic Acid", "pH Balancer", 8.0, "Gallons", 2.0, location = "Truck #1", unitCost = 7.50),
        ChemicalEntity("c3_t1", "3\" Trichlor Tablets", "Sanitizer", 100.0, "Tabs", 25.0, location = "Truck #1", unitCost = 1.65),
        ChemicalEntity("c6_t1", "Pure Pool Solar Salt", "Salt", 8.0, "Bags (40lb)", 2.0, location = "Truck #1", unitCost = 8.50),
        ChemicalEntity("c1_t2", "Liquid Chlorine (12.5%)", "Sanitizer", 20.0, "Gallons", 5.0, location = "Truck #2", unitCost = 4.50)
    )

    @Test
    fun `deducts exact converted units from submitting technician truck and computes dollar cost`() {
        val inventory = sampleInventory()
        val report = ServiceReport(
            id = "rep_1",
            customerId = "cust_1",
            customerName = "Miller Family Pool",
            address = "412 Harbor View Dr",
            technicianName = "Robert Offenbacker",
            liquidChlorineOz = 192.0, // 1.5 gal -> $6.75
            muriaticAcidOz = 32.0,    // 0.25 gal -> $1.88
            trichlorTabsCount = 2,    // 2 tabs -> $3.30
            saltLbs = 40.0            // 1 bag (40lb) -> $8.50
        )

        val result = ChemicalInventoryDeductionEngine.computeDeductionPlan(
            previousReport = null,
            newReport = report,
            inventory = inventory,
            technicians = technicians,
            saltBagWeightLbs = 40,
            nowMillis = 1_750_000_000_000L
        )

        assertEquals("Truck #1", result.resolvedTruck)
        val byId = result.updatedChemicals.associateBy { it.id }
        assertEquals(33.5, byId["c1_t1"]!!.quantity, 0.001)
        assertEquals(7.75, byId["c2_t1"]!!.quantity, 0.001)
        assertEquals(98.0, byId["c3_t1"]!!.quantity, 0.001)
        assertEquals(7.0, byId["c6_t1"]!!.quantity, 0.001)
        // Truck #2 chlorine must remain untouched!
        assertTrue(byId["c1_t2"] == null)
        assertEquals(20.43, result.netCostDelta, 0.02)
    }

    @Test
    fun `deducts from Truck 2 when Alex Martinez completes a report`() {
        val inventory = sampleInventory()
        val report = ServiceReport(
            id = "rep_2",
            customerId = "cust_2",
            customerName = "Bayshore Estate",
            address = "889 Bayshore Blvd",
            technicianName = "Alex Martinez",
            liquidChlorineOz = 128.0 // 1.0 gal
        )

        val result = ChemicalInventoryDeductionEngine.computeDeductionPlan(
            previousReport = null,
            newReport = report,
            inventory = inventory,
            technicians = technicians
        )

        assertEquals("Truck #2", result.resolvedTruck)
        assertEquals(1, result.updatedChemicals.size)
        assertEquals("c1_t2", result.updatedChemicals.first().id)
        assertEquals(19.0, result.updatedChemicals.first().quantity, 0.001)
        assertEquals(4.50, result.netCostDelta, 0.001)
    }

    @Test
    fun `editing same day report adjusts strictly by delta without double deducting`() {
        val inventory = sampleInventory()
        val initial = ServiceReport(
            id = "rep_same_day",
            customerId = "cust_1",
            customerName = "Miller Family Pool",
            address = "412 Harbor View Dr",
            technicianName = "Robert Offenbacker",
            liquidChlorineOz = 128.0 // 1.0 gal
        )

        val firstPass = ChemicalInventoryDeductionEngine.computeDeductionPlan(null, initial, inventory, technicians)
        val afterFirst = inventory.map { orig -> firstPass.updatedChemicals.find { it.id == orig.id } ?: orig }
        assertEquals(34.0, afterFirst.first { it.id == "c1_t1" }.quantity, 0.001)

        // Tech edits the same report to 1.5 gal (delta = +0.5 gal)
        val editedUp = initial.copy(liquidChlorineOz = 192.0)
        val secondPass = ChemicalInventoryDeductionEngine.computeDeductionPlan(initial, editedUp, afterFirst, technicians)
        val afterSecond = afterFirst.map { orig -> secondPass.updatedChemicals.find { it.id == orig.id } ?: orig }
        assertEquals(33.5, afterSecond.first { it.id == "c1_t1" }.quantity, 0.001)

        // Tech edits the same report down to 0.5 gal (delta = -1.0 gal -> restores +1.0 gal)
        val editedDown = editedUp.copy(liquidChlorineOz = 64.0)
        val thirdPass = ChemicalInventoryDeductionEngine.computeDeductionPlan(editedUp, editedDown, afterSecond, technicians)
        val afterThird = afterSecond.map { orig -> thirdPass.updatedChemicals.find { it.id == orig.id } ?: orig }
        assertEquals(34.5, afterThird.first { it.id == "c1_t1" }.quantity, 0.001)
    }

    @Test
    fun `buildStandardTruckLoadout adds only missing SKUs for a truck`() {
        val existing = sampleInventory() // Truck #2 only has Liquid Chlorine
        val addedForTruck2 = ChemicalInventoryDeductionEngine.buildStandardTruckLoadout(
            truckLocation = "Truck #2",
            tenantId = "tenant_rainbow_pools",
            existingInventory = existing
        )
        assertEquals(6, addedForTruck2.size)
        assertTrue(addedForTruck2.all { it.location == "Truck #2" })
        assertTrue(addedForTruck2.none { ChemicalInventoryDeductionEngine.classifyChemicalType(it.name, it.category) == ServiceChemicalType.LIQUID_CHLORINE })
    }
}
