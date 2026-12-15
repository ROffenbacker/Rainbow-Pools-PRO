package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ChemicalEntity
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.ServiceReport
import com.example.data.model.Technician
import com.example.util.BusinessIntelligenceEngine
import com.example.util.ChemicalCostKeys
import com.example.util.ChemicalPurchaseCostEntry
import com.example.util.CustomerProfitabilityEngine
import com.example.util.CustomerProfitabilityInputs
import com.example.util.ExecutiveFinancialConfig
import com.example.util.FinancialBasisType
import com.example.util.FinancialDataProvenance
import com.example.util.LaborBurdenConfig
import com.example.util.RouteOptimizationResult
import com.example.util.RouteTransportAllocationMethod
import com.example.util.RoutingDistanceSource
import com.example.util.ServiceFrequency
import com.example.util.StopScheduleEstimate
import com.example.util.VisitChemicalRecordStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Priority 2 Verification Suite — Financial Accuracy across CustomerProfitabilityEngine
 * and BusinessIntelligenceEngine.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FinancialAccuracyPriority2Test {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("rainbow_bi_executive_config", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun sampleCustomer(
        id: String = "cust_1",
        name: String = "Palm Pool",
        monthlyRate: Double = 200.0,
        serviceDayOfWeek: String = "Monday",
        notes: String = "",
        lat: Double = 27.9940,
        lon: Double = -82.2830
    ) = Customer(
        id = id,
        name = name,
        phone = "813-555-0100",
        email = "$id@example.com",
        address = "100 Pool Ln",
        latitude = lat,
        longitude = lon,
        monthlyRate = monthlyRate,
        serviceDayOfWeek = serviceDayOfWeek,
        notes = notes,
        isActive = true
    )

    @Test
    fun testConfigurableServiceFrequenciesScaleCostsAndPersistOverrides() {
        val baseInputs = CustomerProfitabilityInputs(
            monthlyServicePrice = 200.0,
            monthlyChemicalCost = 20.0,
            minutesPerWeeklyVisit = 30,
            hourlyLaborCost = 30.0,
            monthlyTransportationCost = 10.0,
            serviceFrequency = ServiceFrequency.WEEKLY
        )
        val weekly = CustomerProfitabilityEngine.calculateProfitability(baseInputs)
        val biweekly = CustomerProfitabilityEngine.calculateProfitability(
            baseInputs.copy(serviceFrequency = ServiceFrequency.BIWEEKLY)
        )
        val twiceWeekly = CustomerProfitabilityEngine.calculateProfitability(
            baseInputs.copy(serviceFrequency = ServiceFrequency.TWICE_WEEKLY)
        )
        val monthly = CustomerProfitabilityEngine.calculateProfitability(
            baseInputs.copy(serviceFrequency = ServiceFrequency.MONTHLY)
        )

        // Bi-weekly labor = exactly 50% of weekly; Twice-weekly = 200% of weekly; Monthly = 12/52 of weekly
        assertEquals(weekly.monthlyLaborCost / 2.0, biweekly.monthlyLaborCost, 0.02)
        assertEquals(weekly.monthlyLaborCost * 2.0, twiceWeekly.monthlyLaborCost, 0.02)
        assertEquals(15.0, monthly.monthlyLaborCost, 0.02) // 0.5 hr * $30 * 1 visit/mo = $15.00

        // Automatic schedule resolution + explicit override priority
        val multiDayCustomer = sampleCustomer(id = "c_2x", serviceDayOfWeek = "Monday,Thursday")
        val biweeklyNoteCustomer = sampleCustomer(id = "c_bi", notes = "Winter bi-weekly maintenance")
        assertEquals(ServiceFrequency.TWICE_WEEKLY, ServiceFrequency.resolveForCustomer(multiDayCustomer).first)
        assertEquals(ServiceFrequency.BIWEEKLY, ServiceFrequency.resolveForCustomer(biweeklyNoteCustomer).first)
        assertEquals(
            ServiceFrequency.MONTHLY,
            ServiceFrequency.resolveForCustomer(
                multiDayCustomer,
                customerOverrides = mapOf("c_2x" to ServiceFrequency.MONTHLY)
            ).first
        )

        // Persistence round-trip via BusinessIntelligenceEngine.saveConfig / loadConfig
        val configToSave = ExecutiveFinancialConfig(
            targetContributionMarginPercent = 45.0,
            hourlyLaborCost = 28.0,
            payrollTaxPercent = 9.5,
            workersCompPercent = 6.5,
            benefitsAndPtoPercent = 8.0,
            includeDriveTimeInLabor = true,
            defaultServiceFrequency = ServiceFrequency.BIWEEKLY,
            customerServiceFrequencies = mapOf("c_2x" to ServiceFrequency.TWICE_WEEKLY),
            transportAllocationMethod = RouteTransportAllocationMethod.EQUAL_ROUTE_SHARE,
            historicalChemicalCosts = listOf(
                ChemicalPurchaseCostEntry(
                    id = "cost_1",
                    chemicalKey = ChemicalCostKeys.LIQUID_CHLORINE,
                    unitCost = 4.95,
                    effectiveFromMillis = 1_700_000_000_000L,
                    supplierNote = "Bulk pallet"
                )
            )
        )
        BusinessIntelligenceEngine.saveConfig(context, "tenant_fin_test", configToSave)
        val loaded = BusinessIntelligenceEngine.loadConfig(context, "tenant_fin_test")
        assertEquals(ServiceFrequency.BIWEEKLY, loaded.defaultServiceFrequency)
        assertEquals(ServiceFrequency.TWICE_WEEKLY, loaded.customerServiceFrequencies["c_2x"])
        assertEquals(24.0, loaded.laborBurdenConfig.totalBurdenPercent, 0.01)
        assertTrue(loaded.includeDriveTimeInLabor)
        assertEquals(RouteTransportAllocationMethod.EQUAL_ROUTE_SHARE, loaded.transportAllocationMethod)
        assertEquals(1, loaded.historicalChemicalCosts.size)
        assertEquals(4.95, loaded.historicalChemicalCosts.first().unitCost, 0.001)
    }

    @Test
    fun testVerifiedZeroChemicalVisitsIncludedWhileMissingRecordsAreExcluded() {
        val cust = sampleCustomer(id = "cust_salt", monthlyRate = 180.0)
        val now = 1_765_320_000_000L
        val chlorineInventory = listOf(
            ChemicalEntity(
                id = "ch_cl",
                name = "Liquid Chlorine",
                category = "Sanitizer",
                quantity = 50.0,
                unit = "gal",
                reorderThreshold = 10.0,
                unitCost = 5.00 // $5.00/gal -> 128 oz = $5.00, 256 oz = $10.00
            )
        )

        // 2 visits with 256 oz chlorine ($10.00 each) + 2 VERIFIED $0 visits (pH=7.4, FC=3.0, zero dosing)
        // + 2 MISSING chemical records (all water readings 0.0 or explicit "chemicals not logged")
        val dosingVisit1 = ServiceReport(
            id = "r_d1", customerId = cust.id, customerName = cust.name, address = cust.address,
            serviceTimestamp = now - 7L * 86_400_000L, liquidChlorineOz = 256.0, pH = 7.4, freeChlorine = 2.0
        )
        val dosingVisit2 = ServiceReport(
            id = "r_d2", customerId = cust.id, customerName = cust.name, address = cust.address,
            serviceTimestamp = now - 14L * 86_400_000L, liquidChlorineOz = 256.0, pH = 7.5, freeChlorine = 2.5
        )
        val verifiedZero1 = ServiceReport(
            id = "r_z1", customerId = cust.id, customerName = cust.name, address = cust.address,
            serviceTimestamp = now - 21L * 86_400_000L, pH = 7.4, freeChlorine = 3.2, totalAlkalinity = 95,
            technicianNotes = "Water balanced, no chemicals needed"
        )
        val verifiedZero2 = ServiceReport(
            id = "r_z2", customerId = cust.id, customerName = cust.name, address = cust.address,
            serviceTimestamp = now - 28L * 86_400_000L, pH = 7.4, freeChlorine = 3.0, totalAlkalinity = 100
        )
        val missingBlank = ServiceReport(
            id = "r_m1", customerId = cust.id, customerName = cust.name, address = cust.address,
            serviceTimestamp = now - 35L * 86_400_000L, pH = 0.0, freeChlorine = 0.0, totalChlorine = 0.0,
            totalAlkalinity = 0, calciumHardness = 0, cyanuricAcid = 0, saltPpm = 0
        )
        val missingFlagged = ServiceReport(
            id = "r_m2", customerId = cust.id, customerName = cust.name, address = cust.address,
            serviceTimestamp = now - 42L * 86_400_000L, pH = 7.4, freeChlorine = 3.0,
            technicianNotes = "Chemicals not logged due to truck sync issue"
        )

        assertEquals(VisitChemicalRecordStatus.VERIFIED_DOSING, CustomerProfitabilityEngine.classifyVisitChemicalRecord(dosingVisit1))
        assertEquals(VisitChemicalRecordStatus.VERIFIED_ZERO_CONSUMPTION, CustomerProfitabilityEngine.classifyVisitChemicalRecord(verifiedZero1))
        assertEquals(VisitChemicalRecordStatus.VERIFIED_ZERO_CONSUMPTION, CustomerProfitabilityEngine.classifyVisitChemicalRecord(verifiedZero2))
        assertEquals(VisitChemicalRecordStatus.MISSING_CHEMICAL_RECORD, CustomerProfitabilityEngine.classifyVisitChemicalRecord(missingBlank))
        assertEquals(VisitChemicalRecordStatus.MISSING_CHEMICAL_RECORD, CustomerProfitabilityEngine.classifyVisitChemicalRecord(missingFlagged))

        val (inputs, prov) = CustomerProfitabilityEngine.deriveLiveAccountInputs(
            customer = cust,
            historicalReports = listOf(dosingVisit1, dosingVisit2, verifiedZero1, verifiedZero2, missingBlank, missingFlagged),
            chemicalInventory = chlorineInventory
        )

        // Average across 4 verified visits = ($10 + $10 + $0 + $0) / 4 = $5.00/visit -> $5.00 * (52/12) = $21.67/mo
        // (Old buggy code dropped the $0 visits and reported $43.33/mo — 2x inflated!)
        assertEquals(21.67, inputs.monthlyChemicalCost, 0.02)
        assertTrue(prov.usesActualChemicalHistory)
        assertEquals(4, prov.verifiedChemicalVisitCount)
        assertEquals(2, prov.verifiedZeroChemicalVisitCount)
        assertEquals(2, prov.missingChemicalRecordCount)
        assertEquals("Missing logs present -> provenance must be MIXED, not ACTUAL", FinancialDataProvenance.MIXED, prov.chemicalProvenance)

        // All verified zero-consumption visits must yield $0.00 ACTUAL (NOT baseline fallback!)
        val (zeroInputs, zeroProv) = CustomerProfitabilityEngine.deriveLiveAccountInputs(
            customer = cust,
            historicalReports = listOf(verifiedZero1, verifiedZero2),
            chemicalInventory = chlorineInventory
        )
        assertEquals(0.0, zeroInputs.monthlyChemicalCost, 0.001)
        assertTrue(zeroProv.usesActualChemicalHistory)
        assertEquals(FinancialDataProvenance.ACTUAL, zeroProv.chemicalProvenance)

        // Only missing chemical logs must NOT be treated as $0 — must fall back to ESTIMATED baseline
        val (missingInputs, missingProv) = CustomerProfitabilityEngine.deriveLiveAccountInputs(
            customer = cust,
            historicalReports = listOf(missingBlank, missingFlagged),
            chemicalInventory = chlorineInventory
        )
        assertTrue("Missing records must NOT produce $0 actual consumption", missingInputs.monthlyChemicalCost > 15.0)
        assertFalse(missingProv.usesActualChemicalHistory)
        assertEquals(FinancialDataProvenance.ESTIMATED, missingProv.chemicalProvenance)
        assertEquals(2, missingProv.missingChemicalRecordCount)
    }

    @Test
    fun testHistoricalChemicalPurchaseCostsApplyPointInTimePricing() {
        val cust = sampleCustomer(id = "cust_hist_chem")
        val oct1 = 1_759_276_800_000L
        val nov15 = 1_763_164_800_000L
        val dec1 = 1_764_547_200_000L

        val historicalLedger = listOf(
            ChemicalPurchaseCostEntry(
                id = "hist_sep",
                chemicalKey = ChemicalCostKeys.LIQUID_CHLORINE,
                unitCost = 3.50,
                effectiveFromMillis = oct1 - 10L * 86_400_000L,
                supplierNote = "Autumn contract"
            ),
            ChemicalPurchaseCostEntry(
                id = "hist_nov",
                chemicalKey = ChemicalCostKeys.LIQUID_CHLORINE,
                unitCost = 5.50,
                effectiveFromMillis = nov15,
                supplierNote = "Winter rate increase"
            )
        )

        val octReport = ServiceReport(
            id = "rep_oct", customerId = cust.id, customerName = cust.name, address = cust.address,
            serviceTimestamp = oct1, liquidChlorineOz = 128.0 // 1 gallon -> $3.50
        )
        val decReport = ServiceReport(
            id = "rep_dec", customerId = cust.id, customerName = cust.name, address = cust.address,
            serviceTimestamp = dec1, liquidChlorineOz = 128.0 // 1 gallon -> $5.50
        )

        val octEval = CustomerProfitabilityEngine.evaluateVisitChemicalCost(octReport, historicalChemicalCosts = historicalLedger)
        val decEval = CustomerProfitabilityEngine.evaluateVisitChemicalCost(decReport, historicalChemicalCosts = historicalLedger)

        assertEquals(3.50, octEval.costUsd, 0.001)
        assertEquals(5.50, decEval.costUsd, 0.001)
        assertTrue(octEval.usedHistoricalPurchaseCost)
        assertEquals(FinancialDataProvenance.ACTUAL, octEval.unitCostProvenance)

        val (inputs, prov) = CustomerProfitabilityEngine.deriveLiveAccountInputs(
            customer = cust,
            historicalReports = listOf(octReport, decReport),
            historicalChemicalCosts = historicalLedger
        )
        // Avg per visit = ($3.50 + $5.50) / 2 = $4.50 -> weekly run-rate = $4.50 * 52/12 = $19.50/mo
        assertEquals(19.50, inputs.monthlyChemicalCost, 0.02)
        assertTrue(prov.usesHistoricalChemicalPurchaseCosts)
        assertEquals(FinancialDataProvenance.ACTUAL, prov.chemicalUnitCostProvenance)
        assertEquals(FinancialDataProvenance.ACTUAL, prov.chemicalProvenance)
    }

    @Test
    fun testFullyBurdenedLaborAndSumPreservingSharedRouteAllocation() {
        // 1. Fully burdened labor: $25/hr base + 24% burden (9.5% tax + 6.5% WC + 8% benefits) = $31.00/hr
        val burden = LaborBurdenConfig.typicalFieldService(baseHourlyWage = 25.0, includeDriveTimeInLabor = true)
        assertEquals(24.0, burden.totalBurdenPercent, 0.001)
        assertEquals(31.0, burden.fullyBurdenedHourlyRate, 0.001)

        val report = CustomerProfitabilityEngine.calculateProfitability(
            inputs = CustomerProfitabilityInputs(
                monthlyServicePrice = 200.0,
                monthlyChemicalCost = 20.0,
                minutesPerWeeklyVisit = 30,
                hourlyLaborCost = burden.baseHourlyWage,
                monthlyTransportationCost = 15.0,
                serviceFrequency = ServiceFrequency.WEEKLY,
                laborBurdenPercent = burden.totalBurdenPercent,
                allocatedDriveMinutesPerVisit = 12.0,
                includeDriveTimeInLabor = true
            )
        )
        // Base on-site: 0.5 hr * $25 * 52/12 = $54.17
        // Burden (24%): $54.17 * 0.24 = $13.00
        // Paid drive time: (12/60) hr * $31 * 52/12 = $26.87
        // Total monthly labor = $94.03
        assertEquals(54.17, report.baseMonthlyLaborCost, 0.02)
        assertEquals(13.00, report.monthlyLaborBurdenCost, 0.02)
        assertEquals(26.87, report.monthlyDriveTimeLaborCost, 0.02)
        assertEquals(94.03, report.monthlyLaborCost, 0.03)
        assertEquals(31.0, report.fullyBurdenedHourlyRate, 0.01)

        // 2. Sum-preserving shared route mileage allocation:
        // Outbound stem = 12 mi, Stop1->Stop2 = 1 mi, Stop2->Stop3 = 10 mi, Return stem = 15 mi (Total = 38.0 mi)
        val mockOpt = RouteOptimizationResult(
            orderedCustomers = listOf(sampleCustomer("s1"), sampleCustomer("s2"), sampleCustomer("s3")),
            totalDistanceMiles = 38.0,
            estimatedDriveMinutes = 66,
            savingsDistanceMiles = 0.0,
            savingsMinutes = 0,
            returnToDepotDistanceMiles = 15.0,
            returnToDepotDriveMinutes = 24,
            routingSource = RoutingDistanceSource.VERIFIED_ROAD_ROUTING,
            stopSchedules = listOf(
                StopScheduleEstimate("s1", "Stop 1", 1, legRoadDistanceMiles = 12.0, legDrivingMinutes = 20, legTrafficDelayMinutes = 0, serviceDurationMinutes = 25, breakBeforeStopMinutes = 0, cumulativeElapsedMinutes = 45, estimatedArrivalTimeFormatted = "8:20 AM", estimatedDepartureTimeFormatted = "8:45 AM", hasValidCoordinates = true),
                StopScheduleEstimate("s2", "Stop 2", 2, legRoadDistanceMiles = 1.0, legDrivingMinutes = 4, legTrafficDelayMinutes = 0, serviceDurationMinutes = 25, breakBeforeStopMinutes = 0, cumulativeElapsedMinutes = 74, estimatedArrivalTimeFormatted = "8:49 AM", estimatedDepartureTimeFormatted = "9:14 AM", hasValidCoordinates = true),
                StopScheduleEstimate("s3", "Stop 3", 3, legRoadDistanceMiles = 10.0, legDrivingMinutes = 18, legTrafficDelayMinutes = 0, serviceDurationMinutes = 25, breakBeforeStopMinutes = 0, cumulativeElapsedMinutes = 117, estimatedArrivalTimeFormatted = "9:32 AM", estimatedDepartureTimeFormatted = "9:57 AM", hasValidCoordinates = true)
            )
        )

        val hybridAlloc = CustomerProfitabilityEngine.allocateSharedRouteMetrics(
            mockOpt,
            RouteTransportAllocationMethod.SHARED_STEM_AND_MARGINAL
        )
        // Shared stem = (12 + 15) / 3 = 9.0 mi each
        // s1 = 9.0 + 0.5*(1.0) = 9.5 mi (NOT unfairly penalized with the 12-mi outbound stem!)
        // s2 = 9.0 + 0.5*(1.0) + 0.5*(10.0) = 14.5 mi
        // s3 = 9.0 + 0.5*(10.0) = 14.0 mi (far outlier pays more than tightly clustered s1!)
        assertEquals(9.5, hybridAlloc["s1"]!!.first, 0.001)
        assertEquals(14.5, hybridAlloc["s2"]!!.first, 0.001)
        assertEquals(14.0, hybridAlloc["s3"]!!.first, 0.001)
        assertEquals("Total allocated miles must equal 100% of total route miles", 38.0, hybridAlloc.values.sumOf { it.first }, 0.001)
        assertEquals("Total allocated drive minutes must equal 100% of total route drive minutes", 66.0, hybridAlloc.values.sumOf { it.second }, 0.001)

        val equalAlloc = CustomerProfitabilityEngine.allocateSharedRouteMetrics(
            mockOpt,
            RouteTransportAllocationMethod.EQUAL_ROUTE_SHARE
        )
        assertEquals(38.0 / 3.0, equalAlloc["s1"]!!.first, 0.001)
        assertEquals(38.0, equalAlloc.values.sumOf { it.first }, 0.001)
    }

    @Test
    fun testBusinessIntelligenceSeparatesRealizedAccountingFromProjectedRunRateAndPreservesProvenance() {
        val now = 1_765_320_000_000L
        val cust1 = sampleCustomer(id = "c_1", name = "Paid Client", monthlyRate = 250.0, serviceDayOfWeek = "Monday")
        val cust2 = sampleCustomer(id = "c_2", name = "Delinquent Client", monthlyRate = 250.0, serviceDayOfWeek = "Monday")

        // Realized ledger: only $250 cash collected (cust2's $250 invoice is still unpaid), while Projected MRR = $500!
        val invoices = listOf(
            Invoice(
                id = "inv_paid", invoiceNumber = "INV-1", customerId = cust1.id, customerName = cust1.name,
                customerEmail = cust1.email, amount = 250.0, issueDate = now - 10L * 86_400_000L,
                dueDate = now - 2L * 86_400_000L, status = "PAID", paidDate = now - 5L * 86_400_000L
            ),
            Invoice(
                id = "inv_unpaid", invoiceNumber = "INV-2", customerId = cust2.id, customerName = cust2.name,
                customerEmail = cust2.email, amount = 250.0, issueDate = now - 10L * 86_400_000L,
                dueDate = now - 3L * 86_400_000L, status = "OVERDUE"
            )
        )

        // Trailing 30d realized service reports: 1 dosing ($10 chem, 30m), 1 verified $0 chem (20m), 1 missing chem log (duration 0)
        val histChem = listOf(
            ChemicalPurchaseCostEntry(
                chemicalKey = ChemicalCostKeys.LIQUID_CHLORINE,
                unitCost = 5.00,
                effectiveFromMillis = now - 60L * 86_400_000L
            )
        )
        val reports = listOf(
            ServiceReport(
                id = "r_real_1", customerId = cust1.id, customerName = cust1.name, address = cust1.address,
                serviceTimestamp = now - 6L * 86_400_000L, liquidChlorineOz = 256.0, serviceDurationMinutes = 30
            ),
            ServiceReport(
                id = "r_real_2", customerId = cust1.id, customerName = cust1.name, address = cust1.address,
                serviceTimestamp = now - 13L * 86_400_000L, pH = 7.4, freeChlorine = 3.1, serviceDurationMinutes = 20
            ),
            ServiceReport(
                id = "r_real_3", customerId = cust2.id, customerName = cust2.name, address = cust2.address,
                serviceTimestamp = now - 8L * 86_400_000L, pH = 0.0, freeChlorine = 0.0, totalChlorine = 0.0,
                totalAlkalinity = 0, calciumHardness = 0, cyanuricAcid = 0, saltPpm = 0, serviceDurationMinutes = 0
            )
        )

        val config = ExecutiveFinancialConfig(
            targetContributionMarginPercent = 40.0,
            hourlyLaborCost = 25.0,
            payrollTaxPercent = 10.0,
            workersCompPercent = 10.0, // 20% burden -> $30.00/hr burdened
            fleetCostPerMile = 0.85,
            monthlyFixedOverheadUsd = null,
            historicalChemicalCosts = histChem
        )

        val biReport = BusinessIntelligenceEngine.buildExecutiveReport(
            customers = listOf(cust1, cust2),
            reports = reports,
            invoices = invoices,
            technicians = listOf(Technician(id = "t1", name = "Robert Offenbacker", isActive = true)),
            chemicalInventory = emptyList(),
            config = config,
            nowMillis = now
        )

        // 1. Explicit separation of basis types
        assertEquals(FinancialBasisType.REALIZED_ACCOUNTING, biReport.realizedAccounting.basisType)
        assertEquals(FinancialBasisType.PROJECTED_RUN_RATE, biReport.projectedRunRate.basisType)
        assertEquals(FinancialBasisType.REALIZED_ACCOUNTING, biReport.realizedAccounting.cashCollected.basisType)
        assertEquals(FinancialBasisType.PROJECTED_RUN_RATE, biReport.projectedRunRate.projectedMrr.basisType)

        // 2. Realized accounting reflects actual 30d cash ($250) & billed ($500), NOT projected MRR
        assertEquals(250.0, biReport.realizedAccounting.cashCollected.value ?: -1.0, 0.01)
        assertEquals(500.0, biReport.realizedAccounting.billedRevenue.value ?: -1.0, 0.01)
        assertEquals(3, biReport.realizedAccounting.realizedVisitCount)
        // Realized chemical cost = $10.00 (r_real_1) + $0.00 (r_real_2); r_real_3 missing excluded -> MIXED
        assertEquals(10.0, biReport.realizedAccounting.realizedChemicalCost.value ?: -1.0, 0.01)
        assertEquals(2, biReport.realizedAccounting.realizedVerifiedChemVisitCount)
        assertEquals(1, biReport.realizedAccounting.realizedZeroChemVisitCount)
        assertEquals(1, biReport.realizedAccounting.realizedMissingChemVisitCount)
        assertEquals(FinancialDataProvenance.MIXED, biReport.realizedAccounting.realizedChemicalCost.provenance)

        // Realized labor = (30 + 20) min / 60 * $30/hr burdened = $25.00; 1 visit missing duration -> MIXED
        assertEquals(25.0, biReport.realizedAccounting.realizedLaborCost.value ?: -1.0, 0.01)
        assertEquals(FinancialDataProvenance.MIXED, biReport.realizedAccounting.realizedLaborCost.provenance)

        // Realized Cash Gross Surplus = $250 - ($10 + $25) = $215.00
        assertEquals(215.0, biReport.realizedAccounting.realizedCashGrossSurplus.value ?: -1.0, 0.01)

        // 3. Projected run-rate reflects contracted MRR ($500), burdened labor, & unavailable net profit without overhead
        assertEquals(500.0, biReport.projectedRunRate.projectedMrr.value ?: -1.0, 0.01)
        assertTrue("Burdened labor portion must be explicitly tracked", biReport.projectedRunRate.projectedLaborBurdenMonthly > 0.0)
        assertNull(biReport.projectedRunRate.projectedNetOperatingProfit.value)
        assertEquals(FinancialDataProvenance.UNAVAILABLE, biReport.projectedRunRate.projectedNetOperatingProfit.provenance)

        // 4. Granular provenance preserved (estimated road routing & missing chem on cust2 prevent inflating to ACTUAL)
        assertNotNull(biReport.projectedRunRate.projectedDirectExpenses.value)
        assertEquals(FinancialDataProvenance.MIXED, biReport.projectedRunRate.projectedDirectExpenses.provenance)
        assertEquals(1, biReport.accountsWithMissingChemRecords)
        assertEquals(1, biReport.accountsUsingHistoricalChemCosts)
    }
}
