package com.example.util

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ChemicalEntity
import com.example.data.model.CompanyBranding
import com.example.data.model.EstimateApprovalStatus
import com.example.data.model.EstimateLineItem
import com.example.data.model.EstimatingSettings
import com.example.data.model.Invoice
import com.example.data.model.JobProfitabilityVarianceStatus
import com.example.data.model.PartReservationStatus
import com.example.data.model.PoolEquipment
import com.example.data.model.RepairEstimateBreakdown
import com.example.data.model.SupplierCatalogItem
import com.example.data.model.WorkOrder
import com.example.data.model.WorkOrderJsonCodec
import com.example.ui.components.SignatureStrokeCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IntelligentEstimatingEngineTest {

    @Test
    fun calculateEstimate_matchesInteractivePrototypeBenchmark() {
        val calc = IntelligentEstimatingEngine.calculateEstimate(
            equipmentAndPartsCost = 650.0,
            installationLaborHours = 2.5,
            hourlyLaborCost = 45.0,
            additionalExpenses = 35.0,
            targetGrossMarginPercent = 35.0
        )

        assertEquals(650.0, calc.equipmentAndPartsCost, 0.001)
        assertEquals(112.50, calc.laborCost, 0.001)
        assertEquals(35.0, calc.additionalExpenses, 0.001)
        assertEquals(797.50, calc.totalJobCost, 0.001)
        assertEquals(1226.92, calc.suggestedSellingPrice, 0.001)
        assertEquals(429.42, calc.estimatedGrossProfit, 0.001)
        assertEquals(35.0, calc.achievedGrossMarginPercent, 0.1)
    }

    @Test
    fun calculateEstimate_clampsExtremeMarginsAndNegativeInputs() {
        val zeroMargin = IntelligentEstimatingEngine.calculateEstimate(
            equipmentAndPartsCost = 200.0,
            installationLaborHours = 1.0,
            hourlyLaborCost = 50.0,
            additionalExpenses = 0.0,
            targetGrossMarginPercent = 0.0
        )
        assertEquals(250.0, zeroMargin.totalJobCost, 0.001)
        assertEquals(250.0, zeroMargin.suggestedSellingPrice, 0.001)
        assertEquals(0.0, zeroMargin.estimatedGrossProfit, 0.001)

        val clampedHigh = IntelligentEstimatingEngine.calculateEstimate(
            equipmentAndPartsCost = -50.0,
            installationLaborHours = -2.0,
            hourlyLaborCost = 45.0,
            additionalExpenses = 100.0,
            targetGrossMarginPercent = 99.0
        )
        assertEquals(100.0, clampedHigh.totalJobCost, 0.001)
        assertEquals(85.0, clampedHigh.targetGrossMarginPercent, 0.001)
        assertTrue(clampedHigh.suggestedSellingPrice > clampedHigh.totalJobCost)
    }

    @Test
    fun recommendCatalogForEquipment_prioritizesMatchingBrandAndInventory() {
        val failingPump = PoolEquipment(
            id = "eq_pump_1",
            customerId = "cust_1",
            category = "Pump",
            manufacturer = "Pentair",
            modelNumber = "IntelliFlo3 VSF 3HP",
            replacementPartsJson = """[{"partName":"PS-1000 Shaft Seal","partNumber":"071734S"}]"""
        )
        val stock = listOf(
            ChemicalEntity(
                id = "inv_seal",
                name = "Pump Shaft Seal Rebuild Kit (PS-201 / PS-1000)",
                category = "Parts",
                quantity = 6.0,
                unit = "kit",
                reorderThreshold = 2.0,
                unitCost = 34.0
            )
        )

        val recommendations = IntelligentEstimatingEngine.recommendCatalogForEquipment(
            equipment = failingPump,
            categoryHint = "Pump Repair",
            inventory = stock
        )

        assertTrue(recommendations.isNotEmpty())
        assertTrue(recommendations.any { it.catalogItem.sku == "071734S" })
        assertTrue(recommendations.any { it.catalogItem.manufacturer.contains("Pentair", ignoreCase = true) })
    }

    @Test
    fun planEquipmentReservation_andRelease_adjustsInStockAndOrdersBackordered() {
        val stock = listOf(
            ChemicalEntity(
                id = "chem_seal",
                name = "Pump Shaft Seal",
                category = "Parts",
                quantity = 5.0,
                unit = "ea",
                reorderThreshold = 1.0,
                unitCost = 35.0
            )
        )
        val lineItems = listOf(
            EstimateLineItem(
                id = "li_1",
                sku = "SEAL-201",
                title = "Pump Shaft Seal",
                supplierName = "SCP Distributors",
                quantity = 2,
                unitCost = 35.0,
                inventoryItemId = "chem_seal"
            ),
            EstimateLineItem(
                id = "li_2",
                sku = "PEN-011075",
                title = "Pentair IntelliFlo3 VSF",
                supplierName = "SCP Distributors",
                quantity = 1,
                unitCost = 1485.0,
                inventoryItemId = ""
            )
        )

        val reservation = IntelligentEstimatingEngine.planEquipmentReservation(
            estimateId = "est_123456",
            lineItems = lineItems,
            inventory = stock
        )

        assertEquals(1, reservation.reservedInStockCount)
        assertEquals(1, reservation.onSupplierOrderCount)
        val adjusted = reservation.inventoryAdjustments.single { it.id == "chem_seal" }
        assertEquals(3.0, adjusted.quantity, 0.001)
        assertEquals(PartReservationStatus.RESERVED_IN_STOCK, reservation.updatedLineItems[0].reservationStatus)
        assertEquals(PartReservationStatus.ON_SUPPLIER_ORDER, reservation.updatedLineItems[1].reservationStatus)

        val updatedStock = listOf(adjusted)
        val (releasedItems, restoredInventory) = IntelligentEstimatingEngine.planReservationRelease(
            lineItems = reservation.updatedLineItems,
            inventory = updatedStock
        )
        val restored = restoredInventory.single { it.id == "chem_seal" }
        assertEquals(5.0, restored.quantity, 0.001)
        assertEquals(PartReservationStatus.RELEASED, releasedItems[0].reservationStatus)
    }

    @Test
    fun workOrderJsonCodec_preservesEstimateBreakdownAndLegacyBackwardCompatibility() {
        val breakdown = RepairEstimateBreakdown(
            estimateId = "est_999",
            equipmentId = "eq_1",
            equipmentSummary = "Pentair IntelliFlo3",
            equipmentAndPartsCost = 650.0,
            installationLaborHours = 2.5,
            hourlyLaborCost = 45.0,
            additionalExpenses = 35.0,
            targetGrossMarginPercent = 35.0,
            totalJobCost = 797.50,
            suggestedSellingPrice = 1226.92,
            estimatedGrossProfit = 429.42,
            achievedGrossMarginPercent = 35.0,
            approvalStatus = EstimateApprovalStatus.APPROVED,
            signedByName = "Jane Homeowner",
            signedAtMillis = 1_700_000_000_000L,
            signatureStrokeData = "0.100,0.200;0.500,0.600",
            equipmentReserved = true,
            reservationReference = "RES-999"
        )
        val wo = WorkOrder(
            id = "wo_test_1",
            customerId = "cust_1",
            customerName = "Jane Homeowner",
            category = "Pump Replacement",
            estimate = 1226.92,
            status = "SCHEDULED",
            estimateBreakdown = breakdown
        )

        val encoded = WorkOrderJsonCodec.toJsonArrayString(listOf(wo))
        val decoded = WorkOrderJsonCodec.fromJsonArrayString(encoded).single()
        assertNotNull(decoded.estimateBreakdown)
        assertEquals(1226.92, decoded.estimateBreakdown!!.suggestedSellingPrice, 0.001)
        assertEquals("Jane Homeowner", decoded.estimateBreakdown!!.signedByName)
        assertTrue(decoded.estimateBreakdown!!.hasDigitalSignature)
        assertTrue(decoded.estimateBreakdown!!.equipmentReserved)

        // Legacy JSON without estimateBreakdown decodes cleanly with null breakdown
        val legacyJson = """[{"id":"wo_legacy","customerId":"c1","customerName":"Legacy","category":"Filter","status":"OPEN","estimate":180.0}]"""
        val legacyDecoded = WorkOrderJsonCodec.fromJsonArrayString(legacyJson).single()
        assertNull(legacyDecoded.estimateBreakdown)
        assertEquals(180.0, legacyDecoded.estimate, 0.001)
    }

    @Test
    fun customerPortalStatus_andSignatureCodec_workEndToEnd() {
        val signedWo = WorkOrder(
            id = "wo_sig",
            customerId = "c1",
            customerName = "Bob",
            category = "Pump",
            status = "SCHEDULED",
            estimate = 1226.92,
            estimateBreakdown = RepairEstimateBreakdown(
                estimateId = "est_1",
                approvalStatus = EstimateApprovalStatus.APPROVED,
                signedByName = "Bob",
                signedAtMillis = 123456789L
            )
        )
        assertEquals(PortalEstimateStatus.APPROVED, CustomerPortalEngine.resolveEstimatePortalStatus(signedWo))

        val strokes = listOf(listOf(Offset(10f, 20f), Offset(40f, 50f), Offset(80f, 30f)))
        val encoded = SignatureStrokeCodec.encode(strokes, IntSize(100, 100))
        val decoded = SignatureStrokeCodec.decodeNormalized(encoded)
        assertEquals(1, decoded.size)
        assertEquals(3, decoded[0].size)
        assertFalse(encoded.isBlank())
    }

    @Test
    fun estimatingConfigStore_persistsPerTenantMarginsAndCustomSupplierSkus() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val customSku = SupplierCatalogItem(
            id = "custom_pump_override",
            sku = "PEN-011075",
            name = "Pentair IntelliFlo3 VSF 3HP (Contract Tier)",
            equipmentCategory = "Pump",
            manufacturer = "Pentair",
            supplierName = "SCP Distributors",
            wholesaleCost = 1320.0,
            typicalLaborHours = 2.0,
            leadTimeDays = 0
        )
        val settings = EstimatingSettings(
            tenantId = "tenant_alpha",
            defaultTargetGrossMarginPercent = 42.0,
            categoryTargetMargins = mapOf("Pump / Motor Repair" to 38.0, "Heater Repair" to 46.0),
            defaultDepositPercent = 50,
            defaultProposalValidDays = 21,
            defaultWarrantyTerms = "2-year commercial installation workmanship warranty.",
            customSupplierItems = listOf(customSku)
        )

        EstimatingConfigStore.save(context, settings)
        val reloaded = EstimatingConfigStore.load(context, "tenant_alpha")
        val otherTenant = EstimatingConfigStore.load(context, "tenant_beta")

        assertEquals(42.0, reloaded.defaultTargetGrossMarginPercent, 0.001)
        assertEquals(38.0, reloaded.marginForCategory("Pump / Motor Repair"), 0.001)
        assertEquals(46.0, reloaded.marginForCategory("Heater Repair"), 0.001)
        assertEquals(42.0, reloaded.marginForCategory("Unknown Category"), 0.001)
        assertEquals(1, reloaded.customSupplierItems.size)
        assertEquals(1320.0, reloaded.customSupplierItems.first().wholesaleCost, 0.001)
        assertEquals(35.0, otherTenant.defaultTargetGrossMarginPercent, 0.001)
        assertTrue(otherTenant.customSupplierItems.isEmpty())

        // Verify custom SKU overrides built-in catalog SKU pricing
        val recs = IntelligentEstimatingEngine.recommendCatalogForEquipment(
            equipment = PoolEquipment(id = "eq1", customerId = "c1", category = "Pump", manufacturer = "Pentair"),
            categoryHint = "Pump / Motor Repair",
            inventory = emptyList(),
            customSupplierItems = reloaded.customSupplierItems
        )
        val matched = recs.firstOrNull { it.catalogItem.sku == "PEN-011075" }
        assertNotNull(matched)
        assertEquals(1320.0, matched!!.catalogItem.wholesaleCost, 0.001)
    }

    @Test
    fun formatBrandedProposalHtml_escapesUntrustedInputAndSanitizesBrandColors() {
        val digest = IntelligentEstimatingEngine.computeSignatureDigest(
            workOrderId = "wo_prop_1",
            customerId = "cust_1",
            signerName = "Alice <script>alert(1)</script>",
            signedAtMillis = 1_710_000_000_000L
        )
        assertEquals(16, digest.length)
        val breakdown = RepairEstimateBreakdown(
            estimateId = "est_prop_1",
            equipmentSummary = "Hayward TriStar VS <img src=x onerror=alert(1)>",
            suggestedSellingPrice = 1450.0,
            totalJobCost = 910.0,
            estimatedGrossProfit = 540.0,
            achievedGrossMarginPercent = 37.2,
            proposalNumber = "PROP-2026-0042",
            proposalValidUntilDate = "2026-12-31",
            warrantyTerms = "1-year parts & labor warranty",
            depositPercent = 50,
            signedByName = "Alice <script>alert(1)</script>",
            signedAtMillis = 1_710_000_000_000L,
            signatureVerificationDigest = digest
        )
        val wo = WorkOrder(
            id = "wo_prop_1",
            customerId = "cust_1",
            customerName = "Alice <b>Homeowner</b>",
            category = "Pump Replacement",
            estimate = 1450.0,
            estimateBreakdown = breakdown
        )
        val branding = CompanyBranding(
            companyName = "Suncoast Pool Pros",
            primaryColorHex = "javascript:alert(1)",
            secondaryColorHex = "#0EA5E9",
            supportPhone = "(813) 555-0199"
        )

        val html = IntelligentEstimatingEngine.formatBrandedProposalHtml(
            workOrder = wo,
            breakdown = breakdown,
            branding = branding,
            customerAddress = "100 Bayshore Blvd, Tampa, FL"
        )

        assertTrue(html.contains("Suncoast Pool Pros"))
        assertTrue(html.contains("PROP-2026-0042"))
        assertTrue(html.contains("2026-12-31"))
        assertTrue(html.contains(digest))
        assertTrue(html.contains("#0B2257")) // invalid primary hex safely fell back
        assertTrue(html.contains("#0EA5E9"))
        assertFalse(html.contains("<script>"))
        assertFalse(html.contains("<img src=x"))
    }

    @Test
    fun depositCredit_andReservedConsumption_reconcileFinalBalance() {
        val reservedItems = listOf(
            EstimateLineItem(id = "l1", title = "Pump", quantity = 1, unitCost = 650.0, reservationStatus = PartReservationStatus.RESERVED_IN_STOCK),
            EstimateLineItem(id = "l2", title = "Seal", quantity = 1, unitCost = 35.0, reservationStatus = PartReservationStatus.ON_SUPPLIER_ORDER)
        )
        val consumed = IntelligentEstimatingEngine.markReservedItemsConsumed(reservedItems)
        assertTrue(consumed.all { it.reservationStatus == PartReservationStatus.CONSUMED })

        val wo = WorkOrder(
            id = "wo_dep_1",
            customerId = "cust_1",
            customerName = "Marcus",
            category = "Pump Replacement",
            estimate = 1200.0,
            estimateBreakdown = RepairEstimateBreakdown(
                estimateId = "est_dep_1",
                suggestedSellingPrice = 1200.0,
                depositInvoiceId = "inv_dep_1",
                depositPercent = 50
            )
        )
        val invoices = listOf(
            Invoice(
                id = "inv_dep_1",
                invoiceNumber = "INV-DEP-1001",
                customerId = "cust_1",
                customerName = "Marcus",
                customerEmail = "marcus@example.com",
                amount = 600.0,
                status = "PAID",
                description = "50% Repair Deposit"
            )
        )

        val (balanceDue, depositCredited) = IntelligentEstimatingEngine.calculateBalanceDueAfterDeposit(wo, invoices)
        assertEquals(600.0, balanceDue, 0.001)
        assertEquals(600.0, depositCredited, 0.001)
    }

    @Test
    fun jobAndPortfolioProfitabilityVariance_detectsBeatTargetAndMarginErosionAndRoundTripsJson() {
        val beatWo = WorkOrder(
            id = "wo_beat",
            customerId = "c1",
            customerName = "Beat Target Customer",
            category = "Pump Replacement",
            status = "BILLED",
            estimate = 1226.92,
            estimateBreakdown = RepairEstimateBreakdown(
                estimateId = "est_beat",
                equipmentAndPartsCost = 650.0,
                installationLaborHours = 2.5,
                hourlyLaborCost = 45.0,
                additionalExpenses = 35.0,
                targetGrossMarginPercent = 35.0,
                totalJobCost = 797.50,
                suggestedSellingPrice = 1226.92,
                estimatedGrossProfit = 429.42,
                achievedGrossMarginPercent = 35.0,
                approvalStatus = EstimateApprovalStatus.INVOICED,
                convertedToWorkOrderAtMillis = 1_700_000_000_000L,
                linkedInvoiceId = "inv_beat",
                actualPartsCost = 610.0,
                actualLaborHours = 2.0,
                actualHourlyLaborCost = 45.0,
                actualAdditionalExpenses = 20.0,
                actualBilledRevenue = 1226.92,
                actualRecordedAtMillis = 1_700_100_000_000L,
                actualCostNotes = "Finished 30 mins early"
            )
        )
        val erosionWo = WorkOrder(
            id = "wo_erosion",
            customerId = "c2",
            customerName = "Overrun Customer",
            category = "Heater Repair",
            status = "COMPLETED",
            estimate = 1000.0,
            estimateBreakdown = RepairEstimateBreakdown(
                estimateId = "est_erosion",
                equipmentAndPartsCost = 400.0,
                installationLaborHours = 2.0,
                hourlyLaborCost = 50.0,
                additionalExpenses = 50.0,
                targetGrossMarginPercent = 45.0,
                totalJobCost = 550.0,
                suggestedSellingPrice = 1000.0,
                estimatedGrossProfit = 450.0,
                achievedGrossMarginPercent = 45.0,
                approvalStatus = EstimateApprovalStatus.APPROVED,
                convertedToWorkOrderAtMillis = 1_700_000_000_000L,
                actualPartsCost = 420.0,
                actualLaborHours = 5.0,
                actualHourlyLaborCost = 50.0,
                actualAdditionalExpenses = 80.0,
                actualBilledRevenue = 1000.0,
                actualRecordedAtMillis = 1_700_200_000_000L,
                actualCostNotes = "Corroded header bolts added 3h labor"
            )
        )

        val beatVar = IntelligentEstimatingEngine.calculateJobProfitabilityVariance(beatWo)
        assertTrue(beatVar.hasRecordedActuals)
        assertEquals(JobProfitabilityVarianceStatus.BEAT_TARGET, beatVar.status)
        assertEquals(720.0, beatVar.actualTotalCost, 0.001)
        assertTrue(beatVar.profitVarianceDollars > 0.0)
        assertTrue(beatVar.marginVariancePoints > 5.0)

        val erosionVar = IntelligentEstimatingEngine.calculateJobProfitabilityVariance(erosionWo)
        assertEquals(JobProfitabilityVarianceStatus.MARGIN_EROSION, erosionVar.status)
        assertEquals("Labor", erosionVar.primaryOverrunDriver)
        assertEquals(200.0, erosionVar.costVarianceDollars, 0.001)
        assertEquals(-20.0, erosionVar.marginVariancePoints, 0.1)

        val portfolio = IntelligentEstimatingEngine.calculatePortfolioVariance(listOf(beatWo, erosionWo))
        assertEquals(2, portfolio.totalEstimatesCount)
        assertEquals(2, portfolio.approvedEstimatesCount)
        assertEquals(2, portfolio.convertedWorkOrdersCount)
        assertEquals(2, portfolio.jobsWithActualsCount)
        assertEquals(1, portfolio.jobsBeatingOrMeetingTarget)
        assertEquals(1, portfolio.jobsOverBudget)
        assertEquals("Labor", portfolio.topOverrunDriver)

        // Verify new Module 5 fields round-trip through WorkOrderJsonCodec
        val encoded = WorkOrderJsonCodec.toJsonArrayString(listOf(beatWo, erosionWo))
        val decoded = WorkOrderJsonCodec.fromJsonArrayString(encoded)
        val decodedBeat = decoded.first { it.id == "wo_beat" }.estimateBreakdown!!
        assertTrue(decodedBeat.isConvertedToWorkOrder)
        assertTrue(decodedBeat.hasRecordedActuals)
        assertEquals(610.0, decodedBeat.actualPartsCost!!, 0.001)
        assertEquals(2.0, decodedBeat.actualLaborHours!!, 0.001)
        assertEquals("Finished 30 mins early", decodedBeat.actualCostNotes)
    }
}
