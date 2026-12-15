package com.example.util

import com.example.data.model.ChemicalEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SupplierInvoicePriceParserTest {

    private fun resolveWorkspaceFile(relPath: String): File {
        val candidates = listOf(File(relPath), File("..", relPath), File("../..", relPath))
        return candidates.first { it.exists() }
    }

    @Test
    fun `parses uploaded SCP Distributors PDF invoices accurately with exact container unit math`() {
        val inv1File = resolveWorkspaceFile("public/assets/aistudio/56020161_9d78e9eb.pdf")
        val inv1 = SupplierInvoicePriceParser.parsePdfInvoice(inv1File.readBytes(), inv1File.name)
        assertNotNull("Expected Invoice #56020161 to parse cleanly", inv1)
        assertEquals("56020161", inv1!!.invoiceNumber)
        assertEquals("09/14/26", inv1.invoiceDate)
        assertEquals(0.075, inv1.taxRate, 0.002)
        assertEquals(3, inv1.lineItems.size)

        val chlorine = inv1.lineItems.first { it.sku == "AAA-50-1010" }
        assertEquals(ServiceChemicalType.LIQUID_CHLORINE, chlorine.serviceChemicalType)
        assertEquals(2.5, chlorine.inventoryUnitsPerInvoiceUnit, 0.001)
        assertEquals(4.93, chlorine.rawInvoiceUnitPrice, 0.001)
        assertEquals(1.97, chlorine.normalizedUnitCostPreTax, 0.001)
        assertEquals(2.12, chlorine.effectiveUnitCost(includeTax = true, taxRate = inv1.taxRate), 0.01)

        val acid = inv1.lineItems.first { it.sku == "AAA-50-8602" }
        assertEquals(ServiceChemicalType.MURIATIC_ACID, acid.serviceChemicalType)
        assertEquals(4.0, acid.inventoryUnitsPerInvoiceUnit, 0.001)
        assertEquals(18.11, acid.rawInvoiceUnitPrice, 0.001)
        assertEquals(4.53, acid.normalizedUnitCostPreTax, 0.001)
        assertEquals(4.87, acid.effectiveUnitCost(includeTax = true, taxRate = inv1.taxRate), 0.01)

        val surfaceMagic = inv1.lineItems.first { it.sku == "JCK-50-806" }
        assertEquals(6.77, surfaceMagic.normalizedUnitCostPreTax, 0.001)

        val inv2File = resolveWorkspaceFile("public/assets/aistudio/T9001354_812a007e.pdf")
        val inv2 = SupplierInvoicePriceParser.parsePdfInvoice(inv2File.readBytes(), inv2File.name)
        assertNotNull("Expected Invoice #T9001354 to parse cleanly", inv2)
        assertEquals("T9001354", inv2!!.invoiceNumber)
        val salt = inv2.lineItems.first { it.sku == "AAA-50-3460" }
        assertEquals(ServiceChemicalType.SALT, salt.serviceChemicalType)
        assertEquals(6.60, salt.normalizedUnitCostPreTax, 0.001)
        assertEquals("Bags (40lb)", salt.inventoryUnit)

        val inv3File = resolveWorkspaceFile("public/assets/aistudio/T9004281_3535c081.pdf")
        val inv3 = SupplierInvoicePriceParser.parsePdfInvoice(inv3File.readBytes(), inv3File.name)
        assertNotNull("Expected Invoice #T9004281 to parse cleanly", inv3)
        assertEquals("T9004281", inv3!!.invoiceNumber)
        assertEquals(2, inv3.lineItems.size)
    }

    @Test
    fun `auto calibration updates legacy placeholder costs across all trucks and adds Surface Magic`() {
        val existing = listOf(
            ChemicalEntity("c1_t1", "Liquid Chlorine (12.5%)", "Sanitizer", 35.0, "Gallons", 10.0, location = "Truck #1", unitCost = 4.50),
            ChemicalEntity("c1_t2", "Liquid Chlorine (12.5%)", "Sanitizer", 20.0, "Gallons", 5.0, location = "Truck #2", unitCost = 0.0),
            ChemicalEntity("c2_t1", "31.45% Muriatic Acid", "pH Balancer", 8.0, "Gallons", 2.0, location = "Truck #1", unitCost = 7.50),
            ChemicalEntity("c6_t1", "Pure Pool Solar Salt", "Salt", 8.0, "Bags (40lb)", 2.0, location = "Truck #1", unitCost = 8.50),
            // Custom user-overridden price should NOT be overwritten when onlyOverwriteLegacyDefaults = true
            ChemicalEntity("c6_t2", "Pure Pool Solar Salt", "Salt", 5.0, "Bags (40lb)", 2.0, location = "Truck #2", unitCost = 9.99)
        )

        val consolidated = SupplierInvoicePriceParser.consolidateLatestLineItems(
            SupplierInvoicePriceParser.BUNDLED_SCP_INVOICES
        )
        val res = SupplierInvoicePriceParser.applyInvoicePricesToInventory(
            lineItems = consolidated,
            existingInventory = existing,
            tenantId = "tenant_rainbow_pools",
            includeTax = false,
            onlyOverwriteLegacyDefaults = true,
            addPurchasedQtyToLocation = null,
            createMissingSkusAtLocation = "Truck #1"
        )

        val updatedById = res.updatedChemicals.associateBy { it.id }
        assertEquals(1.97, updatedById["c1_t1"]!!.unitCost, 0.001)
        assertEquals(1.97, updatedById["c1_t2"]!!.unitCost, 0.001)
        assertEquals(4.53, updatedById["c2_t1"]!!.unitCost, 0.001)
        assertEquals(6.60, updatedById["c6_t1"]!!.unitCost, 0.001)
        assertTrue("Custom price on Truck #2 salt should be preserved during legacy-only calibration", updatedById["c6_t2"] == null)

        assertEquals(1, res.newlyCreatedChemicals.size)
        val created = res.newlyCreatedChemicals.first()
        assertEquals("Surface Magic Cleaner (2oz)", created.name)
        assertEquals(6.77, created.unitCost, 0.001)
    }

    @Test
    fun `explicit invoice apply with tax and restock updates costs and adds converted gallon quantities`() {
        val existing = listOf(
            ChemicalEntity("c1_t1", "Liquid Chlorine (12.5%)", "Sanitizer", 10.0, "Gallons", 4.0, location = "Truck #1", unitCost = 4.50),
            ChemicalEntity("c2_t1", "31.45% Muriatic Acid", "pH Balancer", 4.0, "Gallons", 2.0, location = "Truck #1", unitCost = 7.50)
        )
        val latestInv = SupplierInvoicePriceParser.BUNDLED_SCP_INVOICES.last() // #T9004281: 12 jugs (30 gal) chlorine + 1 cs (4 gal) acid
        val res = SupplierInvoicePriceParser.applyInvoicePricesToInventory(
            lineItems = latestInv.lineItems,
            existingInventory = existing,
            tenantId = "tenant_rainbow_pools",
            includeTax = true,
            taxRate = latestInv.taxRate,
            onlyOverwriteLegacyDefaults = false,
            addPurchasedQtyToLocation = "Truck #1",
            createMissingSkusAtLocation = "Truck #1"
        )

        val byId = res.updatedChemicals.associateBy { it.id }
        assertEquals(2.12, byId["c1_t1"]!!.unitCost, 0.01)
        assertEquals(40.0, byId["c1_t1"]!!.quantity, 0.001) // 10 + (12 * 2.5)
        assertEquals(4.87, byId["c2_t1"]!!.unitCost, 0.01)
        assertEquals(8.0, byId["c2_t1"]!!.quantity, 0.001) // 4 + (1 * 4)
    }

    @Test
    fun `restocking invoice to Truck #2 creates Truck #2 SKUs without modifying Truck #1 quantities`() {
        val existing = listOf(
            ChemicalEntity("c1_t1", "Liquid Chlorine (12.5%)", "Sanitizer", 10.0, "Gallons", 4.0, location = "Truck #1", unitCost = 4.50),
            ChemicalEntity("c2_t1", "31.45% Muriatic Acid", "pH Balancer", 4.0, "Gallons", 2.0, location = "Truck #1", unitCost = 7.50)
        )
        val latestInv = SupplierInvoicePriceParser.BUNDLED_SCP_INVOICES.last() // #T9004281: 12 jugs (30 gal) chlorine + 1 cs (4 gal) acid
        val res = SupplierInvoicePriceParser.applyInvoicePricesToInventory(
            lineItems = latestInv.lineItems,
            existingInventory = existing,
            tenantId = "tenant_rainbow_pools",
            includeTax = false,
            taxRate = latestInv.taxRate,
            onlyOverwriteLegacyDefaults = false,
            addPurchasedQtyToLocation = "Truck #2",
            createMissingSkusAtLocation = "Truck #2"
        )

        // Truck #1 gets updated unit prices only — its quantities stay untouched!
        val updatedById = res.updatedChemicals.associateBy { it.id }
        assertEquals(1.97, updatedById["c1_t1"]!!.unitCost, 0.001)
        assertEquals(10.0, updatedById["c1_t1"]!!.quantity, 0.001)
        assertEquals(4.53, updatedById["c2_t1"]!!.unitCost, 0.001)
        assertEquals(4.0, updatedById["c2_t1"]!!.quantity, 0.001)

        // Truck #2 receives newly created SKUs with the exact purchased quantities!
        assertEquals(2, res.newlyCreatedChemicals.size)
        val createdCl = res.newlyCreatedChemicals.first { it.name.contains("Chlorine") }
        val createdAcid = res.newlyCreatedChemicals.first { it.name.contains("Acid") }
        assertEquals("Truck #2", createdCl.location)
        assertEquals(30.0, createdCl.quantity, 0.001)
        assertEquals(1.97, createdCl.unitCost, 0.001)
        assertEquals("Truck #2", createdAcid.location)
        assertEquals(4.0, createdAcid.quantity, 0.001)
        assertEquals(4.53, createdAcid.unitCost, 0.001)
    }
}
