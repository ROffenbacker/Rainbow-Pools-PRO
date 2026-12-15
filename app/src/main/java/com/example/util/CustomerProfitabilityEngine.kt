package com.example.util

import com.example.data.model.ChemicalEntity
import com.example.data.model.Customer
import com.example.data.model.PropertyType
import com.example.data.model.ServiceReport
import com.example.data.model.Technician
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Editable or live-derived inputs for the Intelligent Customer Profitability Engine.
 * Supports configurable service frequencies, fully burdened hourly labor + optional paid drive time,
 * verified chemical history (including genuine $0 visits), and shared route transportation allocation.
 * Excludes general company overhead and taxes (handled separately in [BusinessIntelligenceEngine]).
 */
data class CustomerProfitabilityInputs(
    val monthlyServicePrice: Double = 150.0,
    val monthlyChemicalCost: Double = 32.0,
    val minutesPerWeeklyVisit: Int = 25,
    val hourlyLaborCost: Double = 25.0,
    val monthlyTransportationCost: Double = 15.0,
    val serviceFrequency: ServiceFrequency = ServiceFrequency.WEEKLY,
    val visitsPerYearOverride: Double? = null,
    val laborBurdenPercent: Double = 0.0,
    val allocatedDriveMinutesPerVisit: Double = 0.0,
    val includeDriveTimeInLabor: Boolean = false
) {
    val minutesPerVisit: Int
        get() = minutesPerWeeklyVisit

    val effectiveVisitsPerYear: Double
        get() = (visitsPerYearOverride ?: serviceFrequency.visitsPerYear).coerceIn(1.0, 365.0)

    val effectiveVisitsPerMonth: Double
        get() = effectiveVisitsPerYear / 12.0

    val fullyBurdenedHourlyLaborCost: Double
        get() = hourlyLaborCost.coerceAtLeast(0.0) * (1.0 + laborBurdenPercent.coerceAtLeast(0.0) / 100.0)
}

/**
 * Margin health classification for an individual pool account.
 */
enum class ProfitabilityHealthTier(val label: String) {
    HIGH_MARGIN("High Margin"),
    HEALTHY("Healthy Margin"),
    WATCH("Tight Margin"),
    UNDERPRICED("Underpriced")
}

/**
 * Result of classifying and pricing a single historical visit's chemical usage.
 */
data class VisitChemicalCostEvaluation(
    val reportId: String,
    val serviceTimestamp: Long,
    val status: VisitChemicalRecordStatus,
    val costUsd: Double,
    val unitCostProvenance: FinancialDataProvenance,
    val usedHistoricalPurchaseCost: Boolean,
    val usedCurrentInventoryCost: Boolean,
    val usedFallbackDefaultCost: Boolean
)

/**
 * Preserved granular provenance metadata describing how each live cost driver was derived from CRM records.
 */
data class ProfitabilityDataProvenance(
    val chemicalSourceLabel: String,
    val durationSourceLabel: String,
    val transportSourceLabel: String,
    val historicalReportCount: Int,
    val weeklyRouteMiles: Double,
    val usesActualChemicalHistory: Boolean,
    val usesLearnedServiceDuration: Boolean,
    val usesVerifiedRouteMileage: Boolean,
    val serviceDurationPrediction: ServiceDurationPrediction? = null,
    val revenueProvenance: FinancialDataProvenance = FinancialDataProvenance.ACTUAL,
    val chemicalProvenance: FinancialDataProvenance = if (usesActualChemicalHistory) FinancialDataProvenance.ACTUAL else FinancialDataProvenance.ESTIMATED,
    val chemicalUnitCostProvenance: FinancialDataProvenance = FinancialDataProvenance.ESTIMATED,
    val laborProvenance: FinancialDataProvenance = if (usesLearnedServiceDuration) FinancialDataProvenance.ACTUAL else FinancialDataProvenance.ESTIMATED,
    val transportProvenance: FinancialDataProvenance = if (usesVerifiedRouteMileage) FinancialDataProvenance.MIXED else FinancialDataProvenance.ESTIMATED,
    val overallProvenance: FinancialDataProvenance = FinancialDataProvenance.combine(
        revenueProvenance,
        chemicalProvenance,
        laborProvenance,
        transportProvenance
    ),
    val serviceFrequency: ServiceFrequency = ServiceFrequency.WEEKLY,
    val serviceFrequencySourceLabel: String = "Default: Weekly (52/yr)",
    val laborRateSourceLabel: String = "Base hourly wage",
    val verifiedChemicalVisitCount: Int = 0,
    val verifiedZeroChemicalVisitCount: Int = 0,
    val missingChemicalRecordCount: Int = 0,
    val usesHistoricalChemicalPurchaseCosts: Boolean = false,
    val usesCurrentInventoryUnitCosts: Boolean = false,
    val transportAllocationMethod: RouteTransportAllocationMethod = RouteTransportAllocationMethod.SHARED_STEM_AND_MARGINAL,
    val routeStopCount: Int = 1,
    val allocatedMilesPerVisit: Double = weeklyRouteMiles,
    val allocatedDriveMinutesPerVisit: Double = 0.0
)

/**
 * Complete deterministic projected unit-economics profitability evaluation for a single customer account.
 */
data class CustomerProfitabilityReport(
    val inputs: CustomerProfitabilityInputs,
    val targetMarginPercent: Double,
    val monthlyLaborCost: Double,
    val totalMonthlyDirectCost: Double,
    val monthlyContribution: Double,
    val contributionMarginPercent: Double,
    val annualContribution: Double,
    val recommendedPriceForTargetMargin: Double,
    val recommendedMonthlyIncrease: Double,
    val annualRevenueUpside: Double,
    val healthTier: ProfitabilityHealthTier,
    val primaryCostDriverLabel: String,
    val shouldRecommendPriceIncrease: Boolean,
    val recommendationSummary: String,
    val provenance: ProfitabilityDataProvenance? = null,
    val baseMonthlyLaborCost: Double = monthlyLaborCost,
    val monthlyLaborBurdenCost: Double = 0.0,
    val monthlyDriveTimeLaborCost: Double = 0.0,
    val fullyBurdenedHourlyRate: Double = inputs.fullyBurdenedHourlyLaborCost,
    val effectiveVisitsPerMonth: Double = inputs.effectiveVisitsPerMonth,
    val basisType: FinancialBasisType = FinancialBasisType.PROJECTED_RUN_RATE
)

/**
 * Portfolio-level profitability ranking across active customer accounts.
 */
data class CustomerAccountProfitabilityRow(
    val customer: Customer,
    val report: CustomerProfitabilityReport
)

data class PortfolioProfitabilitySummary(
    val totalAccountsAnalyzed: Int,
    val totalMonthlyRevenue: Double,
    val totalMonthlyContribution: Double,
    val averageContributionMarginPercent: Double,
    val underpricedAccounts: List<CustomerAccountProfitabilityRow>,
    val mostProfitableAccounts: List<CustomerAccountProfitabilityRow>,
    val totalPotentialMonthlyUpside: Double
)

/**
 * Deterministic Intelligent Customer Profitability Engine (Projected Unit Economics).
 *
 * Math specification:
 * - Configurable service frequency: `visitsPerMonth = visitsPerYear / 12.0`
 *   (default Weekly = 52/12, Bi-Weekly = 26/12, Twice Weekly = 104/12, 3x Weekly = 156/12, Monthly = 12/12).
 * - Fully burdened hourly labor: `burdenedRate = baseHourlyWage * (1 + laborBurdenPercent / 100)`.
 * - Optional paid route drive time allocated per visit using the same sum-preserving route allocator.
 * - `monthlyLaborCost = ((minutesPerVisit / 60.0) * burdenedRate + (paidDriveMin / 60.0) * burdenedRate) * visitsPerMonth`
 * - `totalMonthlyDirectCost = monthlyChemicalCost + monthlyLaborCost + monthlyTransportationCost`
 * - `monthlyContribution = monthlyServicePrice - totalMonthlyDirectCost`
 * - `contributionMarginPercent = (monthlyContribution / monthlyServicePrice) * 100.0`
 * - `priceForTargetMargin = totalMonthlyDirectCost / (1.0 - targetMarginPercent / 100.0)`
 */
object CustomerProfitabilityEngine {

    const val VISITS_PER_YEAR = 52.0
    const val VISITS_PER_MONTH = VISITS_PER_YEAR / 12.0
    const val DEFAULT_HOURLY_LABOR_COST = 25.0
    const val DEFAULT_TARGET_MARGIN_PERCENT = 40.0
    const val FLEET_COST_PER_MILE = 0.67
    private const val FALLBACK_MILES_PER_VISIT = 5.17 // ~$15.00/mo at weekly cadence & $0.67/mi
    private const val FALLBACK_DRIVE_MINUTES_PER_VISIT = 10.0
    private const val PRICE_INCREASE_THRESHOLD_DOLLARS = 2.0

    // Reference fallback unit costs used ONLY when neither historical purchase costs nor inventory unitCost exist
    private const val DEFAULT_CHLORINE_PER_GALLON = 4.25
    private const val DEFAULT_ACID_PER_GALLON = 6.50
    private const val DEFAULT_TRICHLOR_PER_TAB = 1.65
    private const val DEFAULT_SHOCK_PER_LB = 4.75
    private const val DEFAULT_BAKING_SODA_PER_LB = 1.25
    private const val DEFAULT_SALT_PER_LB = 0.32
    private const val DEFAULT_ALGAECIDE_PER_OZ = 0.55

    /**
     * Pure deterministic profitability calculation from any set of live or simulated inputs.
     * Preserves full floating-point precision through intermediate steps and rounds outputs cleanly.
     */
    fun calculateProfitability(
        inputs: CustomerProfitabilityInputs,
        targetMarginPercent: Double = DEFAULT_TARGET_MARGIN_PERCENT,
        provenance: ProfitabilityDataProvenance? = null
    ): CustomerProfitabilityReport {
        val safePrice = inputs.monthlyServicePrice.coerceAtLeast(0.0)
        val safeChem = inputs.monthlyChemicalCost.coerceAtLeast(0.0)
        val safeMinutes = inputs.minutesPerWeeklyVisit.coerceIn(1, 240)
        val safeHourlyLabor = inputs.hourlyLaborCost.coerceAtLeast(0.0)
        val safeBurdenPct = inputs.laborBurdenPercent.coerceIn(0.0, 150.0)
        val safeDriveMinutes = inputs.allocatedDriveMinutesPerVisit.coerceIn(0.0, 180.0)
        val safeTransport = inputs.monthlyTransportationCost.coerceAtLeast(0.0)
        val clampedTargetMargin = targetMarginPercent.coerceIn(5.0, 85.0)
        val visitsPerMonth = inputs.effectiveVisitsPerMonth
        val burdenedHourlyRate = safeHourlyLabor * (1.0 + safeBurdenPct / 100.0)

        val rawBaseServiceLabor = (safeMinutes / 60.0) * safeHourlyLabor * visitsPerMonth
        val rawLaborBurdenCost = rawBaseServiceLabor * (safeBurdenPct / 100.0)
        val rawDriveTimeLabor = if (inputs.includeDriveTimeInLabor) {
            (safeDriveMinutes / 60.0) * burdenedHourlyRate * visitsPerMonth
        } else {
            0.0
        }
        val rawMonthlyLabor = rawBaseServiceLabor + rawLaborBurdenCost + rawDriveTimeLabor
        val rawTotalDirectCost = safeChem + rawMonthlyLabor + safeTransport
        val rawMonthlyContribution = safePrice - rawTotalDirectCost
        val rawMarginPct = if (safePrice > 0.0) (rawMonthlyContribution / safePrice) * 100.0 else 0.0
        val rawAnnualContribution = rawMonthlyContribution * 12.0
        val rawRecommendedPrice = rawTotalDirectCost / (1.0 - (clampedTargetMargin / 100.0))

        val baseLabor = roundCents(rawBaseServiceLabor)
        val burdenLabor = roundCents(rawLaborBurdenCost)
        val driveLabor = roundCents(rawDriveTimeLabor)
        val monthlyLabor = roundCents(rawMonthlyLabor)
        val totalDirectCost = roundCents(rawTotalDirectCost)
        val monthlyContribution = roundCents(rawMonthlyContribution)
        val marginPercent = roundTenths(rawMarginPct)
        val annualContribution = roundCents(rawAnnualContribution)
        val recommendedPrice = roundCents(rawRecommendedPrice)
        val rawIncrease = (rawRecommendedPrice - safePrice).coerceAtLeast(0.0)
        val recommendedIncrease = roundCents(rawIncrease)
        val annualUpside = roundCents(rawIncrease * 12.0)

        val healthTier = when {
            marginPercent >= 45.0 -> ProfitabilityHealthTier.HIGH_MARGIN
            marginPercent >= 38.0 -> ProfitabilityHealthTier.HEALTHY
            marginPercent >= 25.0 -> ProfitabilityHealthTier.WATCH
            else -> ProfitabilityHealthTier.UNDERPRICED
        }

        val freqTag = inputs.serviceFrequency.shortLabel
        val costDrivers = listOf(
            "Labor (${safeMinutes}m • $freqTag)" to rawMonthlyLabor,
            "Chemicals ($${"%.0f".format(Locale.US, safeChem)}/mo)" to safeChem,
            "Transport ($${"%.0f".format(Locale.US, safeTransport)}/mo)" to safeTransport
        ).sortedByDescending { it.second }
        val primaryCostDriverLabel = costDrivers.first().first

        val shouldRecommendIncrease = recommendedIncrease >= PRICE_INCREASE_THRESHOLD_DOLLARS
        val targetMarginLabel = "${clampedTargetMargin.roundToInt()}%"
        val recommendationSummary = when {
            rawMonthlyContribution < 0.0 ->
                "Losing $${"%.2f".format(Locale.US, abs(monthlyContribution))}/mo — raise rate by +$${"%.2f".format(Locale.US, recommendedIncrease)}/mo to $${"%.2f".format(Locale.US, recommendedPrice)}/mo for $targetMarginLabel margin. Top cost driver: $primaryCostDriverLabel."
            shouldRecommendIncrease ->
                "Below $targetMarginLabel target margin ($marginPercent%). Recommend +$${"%.2f".format(Locale.US, recommendedIncrease)}/mo increase to $${"%.2f".format(Locale.US, recommendedPrice)}/mo (+$${"%.0f".format(Locale.US, annualUpside)}/yr). Primary driver: $primaryCostDriverLabel."
            else ->
                "Account meets $targetMarginLabel target margin ($marginPercent%) with $${"%.2f".format(Locale.US, annualContribution)}/yr projected contribution."
        }

        return CustomerProfitabilityReport(
            inputs = CustomerProfitabilityInputs(
                monthlyServicePrice = roundCents(safePrice),
                monthlyChemicalCost = roundCents(safeChem),
                minutesPerWeeklyVisit = safeMinutes,
                hourlyLaborCost = roundCents(safeHourlyLabor),
                monthlyTransportationCost = roundCents(safeTransport),
                serviceFrequency = inputs.serviceFrequency,
                visitsPerYearOverride = inputs.visitsPerYearOverride,
                laborBurdenPercent = roundTenths(safeBurdenPct),
                allocatedDriveMinutesPerVisit = roundTenths(safeDriveMinutes),
                includeDriveTimeInLabor = inputs.includeDriveTimeInLabor
            ),
            targetMarginPercent = clampedTargetMargin,
            monthlyLaborCost = monthlyLabor,
            totalMonthlyDirectCost = totalDirectCost,
            monthlyContribution = monthlyContribution,
            contributionMarginPercent = marginPercent,
            annualContribution = annualContribution,
            recommendedPriceForTargetMargin = recommendedPrice,
            recommendedMonthlyIncrease = recommendedIncrease,
            annualRevenueUpside = annualUpside,
            healthTier = healthTier,
            primaryCostDriverLabel = primaryCostDriverLabel,
            shouldRecommendPriceIncrease = shouldRecommendIncrease,
            recommendationSummary = recommendationSummary,
            provenance = provenance,
            baseMonthlyLaborCost = baseLabor,
            monthlyLaborBurdenCost = burdenLabor,
            monthlyDriveTimeLaborCost = driveLabor,
            fullyBurdenedHourlyRate = roundCents(burdenedHourlyRate),
            effectiveVisitsPerMonth = roundTenths(visitsPerMonth),
            basisType = FinancialBasisType.PROJECTED_RUN_RATE
        )
    }

    /**
     * Classifies a single ServiceReport's chemical record:
     * - [VisitChemicalRecordStatus.VERIFIED_DOSING]: positive chemical dosage was recorded.
     * - [VisitChemicalRecordStatus.VERIFIED_ZERO_CONSUMPTION]: verified chemistry/visit with genuine $0 dosing.
     * - [VisitChemicalRecordStatus.MISSING_CHEMICAL_RECORD]: incomplete/unrecorded chemical log (excluded from averages).
     */
    fun classifyVisitChemicalRecord(report: ServiceReport): VisitChemicalRecordStatus {
        val hasPositiveDosing = report.liquidChlorineOz > 0.0 ||
            report.muriaticAcidOz > 0.0 ||
            report.trichlorTabsCount > 0 ||
            report.shockLbs > 0.0 ||
            report.bakingSodaLbs > 0.0 ||
            report.saltLbs > 0.0 ||
            report.algaecideOz > 0.0
        if (hasPositiveDosing) {
            return VisitChemicalRecordStatus.VERIFIED_DOSING
        }

        val notesLower = report.technicianNotes.lowercase(Locale.US)
        val explicitlyMissing = notesLower.contains("chem not logged") ||
            notesLower.contains("chemicals not logged") ||
            notesLower.contains("missing chem") ||
            notesLower.contains("chem omitted") ||
            notesLower.contains("no chem log") ||
            notesLower.contains("unrecorded chem")
        if (explicitlyMissing) {
            return VisitChemicalRecordStatus.MISSING_CHEMICAL_RECORD
        }

        val hasMeasuredChemistry = (report.pH in 5.0..9.5) && (
            report.freeChlorine > 0.0 ||
                report.totalChlorine > 0.0 ||
                report.totalAlkalinity > 0 ||
                report.saltPpm > 0 ||
                report.calciumHardness > 0 ||
                report.cyanuricAcid > 0
            )
        val hasExplicitZeroNote = notesLower.contains("no chem") ||
            notesLower.contains("zero chem") ||
            notesLower.contains("no dosing") ||
            notesLower.contains("0 chem") ||
            notesLower.contains("water balanced")

        return if (hasMeasuredChemistry || hasExplicitZeroNote) {
            VisitChemicalRecordStatus.VERIFIED_ZERO_CONSUMPTION
        } else {
            VisitChemicalRecordStatus.MISSING_CHEMICAL_RECORD
        }
    }

    /**
     * Evaluates a single historical ServiceReport's chemical cost using point-in-time historical
     * chemical purchase costs effective on [ServiceReport.serviceTimestamp], falling back cleanly
     * to current inventory unit costs and finally reference defaults while preserving exact provenance.
     */
    fun evaluateVisitChemicalCost(
        report: ServiceReport,
        chemicalInventory: List<ChemicalEntity> = emptyList(),
        historicalChemicalCosts: List<ChemicalPurchaseCostEntry> = emptyList()
    ): VisitChemicalCostEvaluation {
        val status = classifyVisitChemicalRecord(report)
        if (status == VisitChemicalRecordStatus.MISSING_CHEMICAL_RECORD) {
            return VisitChemicalCostEvaluation(
                reportId = report.id,
                serviceTimestamp = report.serviceTimestamp,
                status = status,
                costUsd = 0.0,
                unitCostProvenance = FinancialDataProvenance.UNAVAILABLE,
                usedHistoricalPurchaseCost = false,
                usedCurrentInventoryCost = false,
                usedFallbackDefaultCost = false
            )
        }
        if (status == VisitChemicalRecordStatus.VERIFIED_ZERO_CONSUMPTION) {
            return VisitChemicalCostEvaluation(
                reportId = report.id,
                serviceTimestamp = report.serviceTimestamp,
                status = status,
                costUsd = 0.0,
                unitCostProvenance = FinancialDataProvenance.ACTUAL,
                usedHistoricalPurchaseCost = false,
                usedCurrentInventoryCost = false,
                usedFallbackDefaultCost = false
            )
        }

        val resolved = resolveChemicalUnitCostsAtTimestamp(
            timestampMillis = report.serviceTimestamp,
            inventory = chemicalInventory,
            historicalCosts = historicalChemicalCosts
        )

        var totalCost = 0.0
        var usedHistorical = false
        var usedInventory = false
        var usedDefault = false

        fun accumulate(units: Double, quote: ResolvedChemicalQuote) {
            if (units <= 0.0) return
            totalCost += units * quote.unitCost
            when (quote.source) {
                UnitCostSource.HISTORICAL_PURCHASE -> usedHistorical = true
                UnitCostSource.CURRENT_INVENTORY -> usedInventory = true
                UnitCostSource.FALLBACK_DEFAULT -> usedDefault = true
            }
        }

        accumulate(report.liquidChlorineOz.coerceAtLeast(0.0) / 128.0, resolved.liquidChlorinePerGallon)
        accumulate(report.muriaticAcidOz.coerceAtLeast(0.0) / 128.0, resolved.muriaticAcidPerGallon)
        accumulate(report.trichlorTabsCount.coerceAtLeast(0).toDouble(), resolved.trichlorPerTab)
        accumulate(report.shockLbs.coerceAtLeast(0.0), resolved.shockPerLb)
        accumulate(report.bakingSodaLbs.coerceAtLeast(0.0), resolved.bakingSodaPerLb)
        accumulate(report.saltLbs.coerceAtLeast(0.0), resolved.saltPerLb)
        accumulate(report.algaecideOz.coerceAtLeast(0.0), resolved.algaecidePerOz)

        val unitProv = when {
            !usedDefault && (usedHistorical || usedInventory) -> FinancialDataProvenance.ACTUAL
            usedDefault && (usedHistorical || usedInventory) -> FinancialDataProvenance.MIXED
            else -> FinancialDataProvenance.ESTIMATED
        }

        return VisitChemicalCostEvaluation(
            reportId = report.id,
            serviceTimestamp = report.serviceTimestamp,
            status = status,
            costUsd = totalCost,
            unitCostProvenance = unitProv,
            usedHistoricalPurchaseCost = usedHistorical,
            usedCurrentInventoryCost = usedInventory,
            usedFallbackDefaultCost = usedDefault
        )
    }

    /**
     * Derives live account inputs directly from a customer's monthly rate, configurable service frequency,
     * historical ServiceReports (including verified zero-chemical visits and excluding missing records),
     * historical chemical purchase costs, fully burdened labor config, learned duration, and sum-preserving
     * shared route transportation allocation.
     */
    fun deriveLiveAccountInputs(
        customer: Customer,
        dayCustomers: List<Customer> = listOf(customer),
        historicalReports: List<ServiceReport> = emptyList(),
        chemicalInventory: List<ChemicalEntity> = emptyList(),
        allTechnicians: List<Technician> = emptyList(),
        hourlyLaborCost: Double = DEFAULT_HOURLY_LABOR_COST,
        laborBurdenConfig: LaborBurdenConfig? = null,
        fleetCostPerMile: Double = FLEET_COST_PER_MILE,
        serviceFrequencyOverride: ServiceFrequency? = null,
        customerFrequencyOverrides: Map<String, ServiceFrequency> = emptyMap(),
        defaultServiceFrequency: ServiceFrequency = ServiceFrequency.WEEKLY,
        historicalChemicalCosts: List<ChemicalPurchaseCostEntry> = emptyList(),
        transportAllocationMethod: RouteTransportAllocationMethod = RouteTransportAllocationMethod.SHARED_STEM_AND_MARGINAL
    ): Pair<CustomerProfitabilityInputs, ProfitabilityDataProvenance> {
        val hasActualPrice = customer.monthlyRate > 0.0
        val monthlyPrice = if (hasActualPrice) customer.monthlyRate else 150.0
        val revenueProvenance = if (hasActualPrice) FinancialDataProvenance.ACTUAL else FinancialDataProvenance.ESTIMATED

        // 0. Service Frequency Resolution (no longer hardcoded to weekly 52/yr)
        val (resolvedFrequency, freqSourceLabel) = if (serviceFrequencyOverride != null) {
            serviceFrequencyOverride to "Configured: ${serviceFrequencyOverride.label} (${serviceFrequencyOverride.visitsPerYear.toInt()}/yr)"
        } else {
            ServiceFrequency.resolveForCustomer(
                customer = customer,
                customerOverrides = customerFrequencyOverrides,
                defaultFrequency = defaultServiceFrequency
            )
        }
        val visitsPerMonth = resolvedFrequency.visitsPerMonth

        // 1. Fully burdened labor rate & predictive per-visit duration
        val effectiveLaborConfig = laborBurdenConfig ?: LaborBurdenConfig(baseHourlyWage = hourlyLaborCost)
        val durationPrediction = RouteOptimizer.predictStopServiceDuration(
            customer = customer,
            historicalReports = historicalReports,
            allTechnicians = allTechnicians
        )
        val visitMinutes = durationPrediction.effectiveMinutes.coerceIn(10, 150)
        val durationLabel = if (durationPrediction.usesLearnedEstimate) {
            "Learned ${visitMinutes}m/visit • ${resolvedFrequency.shortLabel} (${durationPrediction.validHistoricalRecordCount} visits)"
        } else {
            "Standard ${visitMinutes}m/visit • ${resolvedFrequency.shortLabel} (${durationPrediction.poolTierLabel})"
        }
        val laborProvenance = if (durationPrediction.usesLearnedEstimate) {
            FinancialDataProvenance.ACTUAL
        } else {
            FinancialDataProvenance.ESTIMATED
        }

        // 2. Historical chemical cost: include verified $0 visits, exclude missing records, use point-in-time purchase costs
        val customerReports = historicalReports
            .filter { it.customerId == customer.id }
            .sortedByDescending { it.serviceTimestamp }
            .take(12)

        val visitEvals = customerReports.map { rep ->
            evaluateVisitChemicalCost(
                report = rep,
                chemicalInventory = chemicalInventory,
                historicalChemicalCosts = historicalChemicalCosts
            )
        }
        val verifiedEvals = visitEvals.filter {
            it.status == VisitChemicalRecordStatus.VERIFIED_DOSING ||
                it.status == VisitChemicalRecordStatus.VERIFIED_ZERO_CONSUMPTION
        }
        val verifiedZeroCount = visitEvals.count { it.status == VisitChemicalRecordStatus.VERIFIED_ZERO_CONSUMPTION }
        val missingCount = visitEvals.count { it.status == VisitChemicalRecordStatus.MISSING_CHEMICAL_RECORD }
        val usesActualChem = verifiedEvals.isNotEmpty()
        val usedHistoricalPurchaseCosts = verifiedEvals.any { it.usedHistoricalPurchaseCost }
        val usedInventoryCosts = verifiedEvals.any { it.usedCurrentInventoryCost }

        val monthlyChemicalCost = if (usesActualChem) {
            val avgPerVisit = verifiedEvals.map { it.costUsd }.average()
            roundCents(avgPerVisit * visitsPerMonth)
        } else {
            roundCents(estimateBaselineMonthlyChemicalCost(customer, resolvedFrequency))
        }

        val unitCostProv = if (!usesActualChem) {
            FinancialDataProvenance.ESTIMATED
        } else {
            val dosingEvals = verifiedEvals.filter { it.status == VisitChemicalRecordStatus.VERIFIED_DOSING }
            if (dosingEvals.isEmpty()) {
                FinancialDataProvenance.ACTUAL
            } else {
                FinancialDataProvenance.combine(*dosingEvals.map { it.unitCostProvenance }.toTypedArray())
            }
        }

        val chemicalProvenance = when {
            !usesActualChem -> FinancialDataProvenance.ESTIMATED
            missingCount > 0 -> FinancialDataProvenance.MIXED
            unitCostProv == FinancialDataProvenance.ACTUAL -> FinancialDataProvenance.ACTUAL
            else -> FinancialDataProvenance.MIXED
        }

        val chemicalLabel = when {
            usesActualChem && verifiedZeroCount == verifiedEvals.size -> {
                val missNote = if (missingCount > 0) ", $missingCount missing excluded" else ""
                "Actual $0.00 ($verifiedZeroCount verified zero-dose visits$missNote)"
            }
            usesActualChem -> {
                val zeroNote = if (verifiedZeroCount > 0) " incl. $verifiedZeroCount $0" else ""
                val missNote = if (missingCount > 0) ", $missingCount missing excluded" else ""
                val costNote = when {
                    usedHistoricalPurchaseCosts -> " • hist. cost"
                    usedInventoryCosts -> " • inv. cost"
                    else -> " • ref. cost"
                }
                "Actual avg (${verifiedEvals.size} visits$zeroNote$missNote$costNote)"
            }
            missingCount > 0 ->
                "Estimated baseline ($missingCount visit(s) missing chem log)"
            else ->
                "Estimated (${"%,d".format(Locale.US, customer.poolGallons)} gal • ${resolvedFrequency.shortLabel})"
        }

        // 3. Improved sum-preserving shared route transportation & drive-time allocation
        val routeAllocation = computeCustomerPerVisitRouteAllocation(
            customer = customer,
            dayCustomers = dayCustomers,
            historicalReports = historicalReports,
            allTechnicians = allTechnicians,
            allocationMethod = transportAllocationMethod
        )
        val safeFleetCostPerMile = fleetCostPerMile.coerceIn(0.10, 5.0)
        val monthlyTransportCost = roundCents(routeAllocation.allocatedMilesPerVisit * safeFleetCostPerMile * visitsPerMonth)
        val transportLabel = if (routeAllocation.verifiedCoordinates) {
            "${transportAllocationMethod.shortLabel}: ${"%.1f".format(Locale.US, routeAllocation.allocatedMilesPerVisit)} mi/visit (${routeAllocation.routeStopCount}-stop route @ $${"%.2f".format(Locale.US, safeFleetCostPerMile)}/mi)"
        } else {
            "Estimated route avg (${"%.1f".format(Locale.US, routeAllocation.allocatedMilesPerVisit)} mi/visit • ${resolvedFrequency.shortLabel})"
        }

        val inputs = CustomerProfitabilityInputs(
            monthlyServicePrice = roundCents(monthlyPrice),
            monthlyChemicalCost = monthlyChemicalCost,
            minutesPerWeeklyVisit = visitMinutes,
            hourlyLaborCost = roundCents(effectiveLaborConfig.baseHourlyWage),
            monthlyTransportationCost = monthlyTransportCost,
            serviceFrequency = resolvedFrequency,
            laborBurdenPercent = roundTenths(effectiveLaborConfig.totalBurdenPercent),
            allocatedDriveMinutesPerVisit = roundTenths(routeAllocation.allocatedDriveMinutesPerVisit),
            includeDriveTimeInLabor = effectiveLaborConfig.includeDriveTimeInLabor
        )
        val provenance = ProfitabilityDataProvenance(
            chemicalSourceLabel = chemicalLabel,
            durationSourceLabel = durationLabel,
            transportSourceLabel = transportLabel,
            historicalReportCount = customerReports.size,
            weeklyRouteMiles = roundTenths(routeAllocation.allocatedMilesPerVisit),
            usesActualChemicalHistory = usesActualChem,
            usesLearnedServiceDuration = durationPrediction.usesLearnedEstimate,
            usesVerifiedRouteMileage = routeAllocation.verifiedCoordinates,
            serviceDurationPrediction = durationPrediction,
            revenueProvenance = revenueProvenance,
            chemicalProvenance = chemicalProvenance,
            chemicalUnitCostProvenance = unitCostProv,
            laborProvenance = laborProvenance,
            transportProvenance = routeAllocation.transportProvenance,
            overallProvenance = FinancialDataProvenance.combine(
                revenueProvenance,
                chemicalProvenance,
                laborProvenance,
                routeAllocation.transportProvenance
            ),
            serviceFrequency = resolvedFrequency,
            serviceFrequencySourceLabel = freqSourceLabel,
            laborRateSourceLabel = effectiveLaborConfig.summaryLabel(),
            verifiedChemicalVisitCount = verifiedEvals.size,
            verifiedZeroChemicalVisitCount = verifiedZeroCount,
            missingChemicalRecordCount = missingCount,
            usesHistoricalChemicalPurchaseCosts = usedHistoricalPurchaseCosts,
            usesCurrentInventoryUnitCosts = usedInventoryCosts,
            transportAllocationMethod = transportAllocationMethod,
            routeStopCount = routeAllocation.routeStopCount,
            allocatedMilesPerVisit = roundTenths(routeAllocation.allocatedMilesPerVisit),
            allocatedDriveMinutesPerVisit = roundTenths(routeAllocation.allocatedDriveMinutesPerVisit)
        )
        return inputs to provenance
    }

    /**
     * Convenience entry point that derives live CRM metrics and computes the full profitability report.
     */
    fun analyzeCustomerAccount(
        customer: Customer,
        dayCustomers: List<Customer> = listOf(customer),
        historicalReports: List<ServiceReport> = emptyList(),
        chemicalInventory: List<ChemicalEntity> = emptyList(),
        allTechnicians: List<Technician> = emptyList(),
        hourlyLaborCost: Double = DEFAULT_HOURLY_LABOR_COST,
        targetMarginPercent: Double = DEFAULT_TARGET_MARGIN_PERCENT,
        laborBurdenConfig: LaborBurdenConfig? = null,
        fleetCostPerMile: Double = FLEET_COST_PER_MILE,
        serviceFrequencyOverride: ServiceFrequency? = null,
        customerFrequencyOverrides: Map<String, ServiceFrequency> = emptyMap(),
        defaultServiceFrequency: ServiceFrequency = ServiceFrequency.WEEKLY,
        historicalChemicalCosts: List<ChemicalPurchaseCostEntry> = emptyList(),
        transportAllocationMethod: RouteTransportAllocationMethod = RouteTransportAllocationMethod.SHARED_STEM_AND_MARGINAL
    ): CustomerProfitabilityReport {
        val (inputs, provenance) = deriveLiveAccountInputs(
            customer = customer,
            dayCustomers = dayCustomers,
            historicalReports = historicalReports,
            chemicalInventory = chemicalInventory,
            allTechnicians = allTechnicians,
            hourlyLaborCost = hourlyLaborCost,
            laborBurdenConfig = laborBurdenConfig,
            fleetCostPerMile = fleetCostPerMile,
            serviceFrequencyOverride = serviceFrequencyOverride,
            customerFrequencyOverrides = customerFrequencyOverrides,
            defaultServiceFrequency = defaultServiceFrequency,
            historicalChemicalCosts = historicalChemicalCosts,
            transportAllocationMethod = transportAllocationMethod
        )
        return calculateProfitability(
            inputs = inputs,
            targetMarginPercent = targetMarginPercent,
            provenance = provenance
        )
    }

    /**
     * Evaluates every active account in the portfolio to identify underpriced accounts needing
     * rate increases and top-contributing accounts.
     */
    fun analyzePortfolioProfitability(
        customers: List<Customer>,
        historicalReports: List<ServiceReport>,
        chemicalInventory: List<ChemicalEntity> = emptyList(),
        allTechnicians: List<Technician> = emptyList(),
        hourlyLaborCost: Double = DEFAULT_HOURLY_LABOR_COST,
        targetMarginPercent: Double = DEFAULT_TARGET_MARGIN_PERCENT,
        laborBurdenConfig: LaborBurdenConfig? = null,
        fleetCostPerMile: Double = FLEET_COST_PER_MILE,
        customerFrequencyOverrides: Map<String, ServiceFrequency> = emptyMap(),
        defaultServiceFrequency: ServiceFrequency = ServiceFrequency.WEEKLY,
        historicalChemicalCosts: List<ChemicalPurchaseCostEntry> = emptyList(),
        transportAllocationMethod: RouteTransportAllocationMethod = RouteTransportAllocationMethod.SHARED_STEM_AND_MARGINAL
    ): PortfolioProfitabilitySummary {
        val activeCustomers = customers.filter { it.isActive }
        if (activeCustomers.isEmpty()) {
            return PortfolioProfitabilitySummary(
                totalAccountsAnalyzed = 0,
                totalMonthlyRevenue = 0.0,
                totalMonthlyContribution = 0.0,
                averageContributionMarginPercent = 0.0,
                underpricedAccounts = emptyList(),
                mostProfitableAccounts = emptyList(),
                totalPotentialMonthlyUpside = 0.0
            )
        }

        val customersByDay = activeCustomers.groupBy { it.serviceDayOfWeek.trim().lowercase(Locale.US) }
        val rows = activeCustomers.map { cust ->
            val sameDay = customersByDay[cust.serviceDayOfWeek.trim().lowercase(Locale.US)].orEmpty()
            val report = analyzeCustomerAccount(
                customer = cust,
                dayCustomers = sameDay,
                historicalReports = historicalReports,
                chemicalInventory = chemicalInventory,
                allTechnicians = allTechnicians,
                hourlyLaborCost = hourlyLaborCost,
                targetMarginPercent = targetMarginPercent,
                laborBurdenConfig = laborBurdenConfig,
                fleetCostPerMile = fleetCostPerMile,
                customerFrequencyOverrides = customerFrequencyOverrides,
                defaultServiceFrequency = defaultServiceFrequency,
                historicalChemicalCosts = historicalChemicalCosts,
                transportAllocationMethod = transportAllocationMethod
            )
            CustomerAccountProfitabilityRow(customer = cust, report = report)
        }

        val totalRev = roundCents(rows.sumOf { it.report.inputs.monthlyServicePrice })
        val totalContrib = roundCents(rows.sumOf { it.report.monthlyContribution })
        val avgMargin = if (totalRev > 0.0) roundTenths((totalContrib / totalRev) * 100.0) else 0.0
        val underpriced = rows
            .filter { it.report.shouldRecommendPriceIncrease }
            .sortedWith(
                compareBy<CustomerAccountProfitabilityRow> { it.report.contributionMarginPercent }
                    .thenByDescending { it.report.recommendedMonthlyIncrease }
            )
        val topProfitable = rows.sortedByDescending { it.report.monthlyContribution }
        val totalUpside = roundCents(underpriced.sumOf { it.report.recommendedMonthlyIncrease })

        return PortfolioProfitabilitySummary(
            totalAccountsAnalyzed = rows.size,
            totalMonthlyRevenue = totalRev,
            totalMonthlyContribution = totalContrib,
            averageContributionMarginPercent = avgMargin,
            underpricedAccounts = underpriced,
            mostProfitableAccounts = topProfitable,
            totalPotentialMonthlyUpside = totalUpside
        )
    }

    /**
     * Sum-preserving shared route mileage and drive-time allocator.
     * Guarantees that across all valid stops on a technician's daily route:
     * `sum(allocatedMilesPerStop) == outboundStem + sum(interStopLegs) + returnStem`.
     *
     * When depot coordinates and distinct stop coordinates are available, uses order-invariant
     * depot-radial + marginal-detour proportional weighting so neither Stop #1 nor depot-adjacent
     * stops subsidize far geographic outliers.
     */
    fun allocateSharedRouteMetrics(
        optimizationResult: RouteOptimizationResult,
        allocationMethod: RouteTransportAllocationMethod = RouteTransportAllocationMethod.SHARED_STEM_AND_MARGINAL,
        depotLat: Double? = null,
        depotLon: Double? = null
    ): Map<String, Pair<Double, Double>> {
        val validStops = optimizationResult.stopSchedules.filter { it.hasValidCoordinates }
        val n = validStops.size
        if (n == 0) return emptyMap()

        val outboundStemMiles = validStops.first().legRoadDistanceMiles.coerceIn(0.0, 120.0)
        val returnStemMiles = optimizationResult.returnToDepotDistanceMiles.coerceIn(0.0, 120.0)
        val outboundStemMin = (validStops.first().legDrivingMinutes + validStops.first().legTrafficDelayMinutes)
            .coerceAtLeast(0).toDouble()
        val returnStemMin = optimizationResult.returnToDepotDriveMinutes.coerceAtLeast(0).toDouble()

        val interStopMiles = (1 until n).map { idx ->
            validStops[idx].legRoadDistanceMiles.coerceIn(0.0, 120.0)
        }
        val interStopMinutes = (1 until n).map { idx ->
            (validStops[idx].legDrivingMinutes + validStops[idx].legTrafficDelayMinutes)
                .coerceAtLeast(0).toDouble()
        }

        val totalRouteMiles = outboundStemMiles + interStopMiles.sum() + returnStemMiles
        val totalRouteMinutes = outboundStemMin + interStopMinutes.sum() + returnStemMin

        if (allocationMethod == RouteTransportAllocationMethod.EQUAL_ROUTE_SHARE || n == 1) {
            return validStops.associate { stop ->
                stop.customerId to ((totalRouteMiles / n) to (totalRouteMinutes / n))
            }
        }

        // Check if we have real depot + distinct customer coordinates for radial + marginal-detour weighting
        val customerById = optimizationResult.orderedCustomers.associateBy { it.id }
        val coordsList = validStops.mapNotNull { s ->
            val c = customerById[s.customerId]
            if (c != null && RouteOptimizer.hasValidCoordinates(c)) s.customerId to (c.latitude to c.longitude) else null
        }
        val hasDistinctCoords = depotLat != null && depotLon != null &&
            coordsList.size == n &&
            coordsList.map { it.second }.toSet().size > 1

        if (hasDistinctCoords && depotLat != null && depotLon != null) {
            val weights = validStops.mapIndexed { idx, stop ->
                val (lat, lon) = coordsList[idx].second
                val depotRoadDist = RouteOptimizer.calculateRoadDistanceMiles(depotLat, depotLon, lat, lon)
                val prevCoords = if (idx == 0) (depotLat to depotLon) else coordsList[idx - 1].second
                val nextCoords = if (idx == n - 1) (depotLat to depotLon) else coordsList[idx + 1].second
                val inLeg = RouteOptimizer.calculateRoadDistanceMiles(prevCoords.first, prevCoords.second, lat, lon)
                val outLeg = RouteOptimizer.calculateRoadDistanceMiles(lat, lon, nextCoords.first, nextCoords.second)
                val directBypass = RouteOptimizer.calculateRoadDistanceMiles(
                    prevCoords.first, prevCoords.second, nextCoords.first, nextCoords.second
                )
                val marginalDetour = (inLeg + outLeg - directBypass).coerceAtLeast(0.0)
                maxOf(0.5, depotRoadDist) + 0.5 * marginalDetour
            }
            val weightSum = weights.sum().coerceAtLeast(1e-6)
            return validStops.mapIndexed { idx, stop ->
                val share = weights[idx] / weightSum
                stop.customerId to ((totalRouteMiles * share) to (totalRouteMinutes * share))
            }.toMap()
        }

        // Fallback when only leg distances are available (no distinct coordinates):
        // Shared depot stem equally + half of each adjacent inter-stop leg (sum-preserving)
        val sharedStemMilesPerStop = (outboundStemMiles + returnStemMiles) / n
        val sharedStemMinPerStop = (outboundStemMin + returnStemMin) / n

        return validStops.mapIndexed { idx, stop ->
            val incomingMiles = if (idx > 0) interStopMiles[idx - 1] else 0.0
            val outgoingMiles = if (idx < n - 1) interStopMiles[idx] else 0.0
            val incomingMin = if (idx > 0) interStopMinutes[idx - 1] else 0.0
            val outgoingMin = if (idx < n - 1) interStopMinutes[idx] else 0.0
            val miles = sharedStemMilesPerStop + 0.5 * incomingMiles + 0.5 * outgoingMiles
            val minutes = sharedStemMinPerStop + 0.5 * incomingMin + 0.5 * outgoingMin
            stop.customerId to (miles to minutes)
        }.toMap()
    }

    private enum class UnitCostSource {
        HISTORICAL_PURCHASE,
        CURRENT_INVENTORY,
        FALLBACK_DEFAULT
    }

    private data class ResolvedChemicalQuote(
        val unitCost: Double,
        val source: UnitCostSource
    )

    private data class ResolvedUnitCosts(
        val liquidChlorinePerGallon: ResolvedChemicalQuote,
        val muriaticAcidPerGallon: ResolvedChemicalQuote,
        val trichlorPerTab: ResolvedChemicalQuote,
        val shockPerLb: ResolvedChemicalQuote,
        val bakingSodaPerLb: ResolvedChemicalQuote,
        val saltPerLb: ResolvedChemicalQuote,
        val algaecidePerOz: ResolvedChemicalQuote
    )

    private fun resolveChemicalUnitCostsAtTimestamp(
        timestampMillis: Long,
        inventory: List<ChemicalEntity>,
        historicalCosts: List<ChemicalPurchaseCostEntry>
    ): ResolvedUnitCosts {
        fun resolveOne(
            chemicalKey: String,
            inventoryKeywords: List<String>,
            fallbackDefault: Double,
            normalizeInventoryUnit: (Double) -> Double = { it }
        ): ResolvedChemicalQuote {
            val historicalMatch = historicalCosts
                .filter {
                    it.chemicalKey.equals(chemicalKey, ignoreCase = true) &&
                        it.unitCost > 0.0 &&
                        it.effectiveFromMillis <= timestampMillis
                }
                .maxByOrNull { it.effectiveFromMillis }
            if (historicalMatch != null) {
                return ResolvedChemicalQuote(
                    unitCost = normalizeInventoryUnit(historicalMatch.unitCost),
                    source = UnitCostSource.HISTORICAL_PURCHASE
                )
            }

            val inventoryMatch = inventory.firstOrNull { item ->
                item.unitCost > 0.0 && inventoryKeywords.any { kw ->
                    item.name.contains(kw, ignoreCase = true) || item.category.contains(kw, ignoreCase = true)
                }
            }
            if (inventoryMatch != null) {
                return ResolvedChemicalQuote(
                    unitCost = normalizeInventoryUnit(inventoryMatch.unitCost),
                    source = UnitCostSource.CURRENT_INVENTORY
                )
            }

            return ResolvedChemicalQuote(
                unitCost = fallbackDefault,
                source = UnitCostSource.FALLBACK_DEFAULT
            )
        }

        return ResolvedUnitCosts(
            liquidChlorinePerGallon = resolveOne(
                ChemicalCostKeys.LIQUID_CHLORINE,
                listOf("liquid chlorine", "chlorine", "bleach"),
                DEFAULT_CHLORINE_PER_GALLON
            ),
            muriaticAcidPerGallon = resolveOne(
                ChemicalCostKeys.MURIATIC_ACID,
                listOf("muriatic", "acid"),
                DEFAULT_ACID_PER_GALLON
            ),
            trichlorPerTab = resolveOne(
                ChemicalCostKeys.TRICHLOR_TABS,
                listOf("trichlor", "tab", "puck"),
                DEFAULT_TRICHLOR_PER_TAB
            ),
            shockPerLb = resolveOne(
                ChemicalCostKeys.SHOCK,
                listOf("shock", "cal-hypo", "cal hypo"),
                DEFAULT_SHOCK_PER_LB
            ),
            bakingSodaPerLb = resolveOne(
                ChemicalCostKeys.BAKING_SODA,
                listOf("baking soda", "bicarb", "alkalinity"),
                DEFAULT_BAKING_SODA_PER_LB
            ),
            saltPerLb = resolveOne(
                ChemicalCostKeys.SALT,
                listOf("salt"),
                DEFAULT_SALT_PER_LB,
                normalizeInventoryUnit = { raw -> if (raw > 3.0) raw / 40.0 else raw }
            ),
            algaecidePerOz = resolveOne(
                ChemicalCostKeys.ALGAECIDE,
                listOf("algaecide", "algicide"),
                DEFAULT_ALGAECIDE_PER_OZ,
                normalizeInventoryUnit = { raw -> if (raw > 2.5) raw / 32.0 else raw }
            )
        )
    }

    private fun estimateBaselineMonthlyChemicalCost(
        customer: Customer,
        serviceFrequency: ServiceFrequency
    ): Double {
        val gallons = customer.poolGallons.coerceIn(5_000, 150_000)
        val isSalt = customer.poolType.contains("salt", ignoreCase = true)
        val isCommercial = customer.propertyType.equals(PropertyType.COMMERCIAL.name, ignoreCase = true)
        val hasSpa = customer.poolType.contains("spa", ignoreCase = true) ||
            customer.notes.contains("spa", ignoreCase = true)

        val perVisitBaseline = (gallons / 15_000.0) * (if (isSalt) 5.10 else 7.35) +
            (if (isCommercial) 5.50 else 0.0) +
            (if (hasSpa) 1.50 else 0.0)
        return perVisitBaseline.coerceAtLeast(3.50) * serviceFrequency.visitsPerMonth
    }

    private data class RouteAllocationResult(
        val allocatedMilesPerVisit: Double,
        val allocatedDriveMinutesPerVisit: Double,
        val verifiedCoordinates: Boolean,
        val routeStopCount: Int,
        val transportProvenance: FinancialDataProvenance
    )

    private fun computeCustomerPerVisitRouteAllocation(
        customer: Customer,
        dayCustomers: List<Customer>,
        historicalReports: List<ServiceReport>,
        allTechnicians: List<Technician>,
        allocationMethod: RouteTransportAllocationMethod
    ): RouteAllocationResult {
        if (!RouteOptimizer.hasValidCoordinates(customer)) {
            return RouteAllocationResult(
                allocatedMilesPerVisit = FALLBACK_MILES_PER_VISIT,
                allocatedDriveMinutesPerVisit = FALLBACK_DRIVE_MINUTES_PER_VISIT,
                verifiedCoordinates = false,
                routeStopCount = 1,
                transportProvenance = FinancialDataProvenance.ESTIMATED
            )
        }
        val effectiveDayList = if (dayCustomers.any { it.id == customer.id }) {
            dayCustomers
        } else {
            dayCustomers + customer
        }
        val primaryDay = customer.serviceDayOfWeek
            .split(",", "/", "&", "+")
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?: "Monday"
        val plans = RouteOptimizer.buildTechnicianDayRoutePlans(
            dayOfWeek = primaryDay,
            dayCustomers = effectiveDayList,
            allTechnicians = allTechnicians,
            historicalReports = historicalReports
        )
        val matchingPlan = plans.firstOrNull { plan ->
            plan.assignedStops.any { it.id == customer.id }
        }
        val opt = matchingPlan?.optimizationResult
        if (opt != null) {
            val allocations = allocateSharedRouteMetrics(
                optimizationResult = opt,
                allocationMethod = allocationMethod,
                depotLat = matchingPlan.startLat,
                depotLon = matchingPlan.startLon
            )
            val pair = allocations[customer.id]
            if (pair != null && pair.first > 0.0) {
                val validStopCount = opt.stopSchedules.count { it.hasValidCoordinates }.coerceAtLeast(1)
                val prov = if (opt.routingSource == RoutingDistanceSource.VERIFIED_ROAD_ROUTING) {
                    FinancialDataProvenance.ACTUAL
                } else {
                    // Verified GPS coordinates with estimated 1.28x road factor -> MIXED (transparent!)
                    FinancialDataProvenance.MIXED
                }
                return RouteAllocationResult(
                    allocatedMilesPerVisit = pair.first.coerceIn(0.2, 60.0),
                    allocatedDriveMinutesPerVisit = pair.second.coerceIn(1.0, 120.0),
                    verifiedCoordinates = true,
                    routeStopCount = validStopCount,
                    transportProvenance = prov
                )
            }
        }
        return RouteAllocationResult(
            allocatedMilesPerVisit = FALLBACK_MILES_PER_VISIT,
            allocatedDriveMinutesPerVisit = FALLBACK_DRIVE_MINUTES_PER_VISIT,
            verifiedCoordinates = false,
            routeStopCount = 1,
            transportProvenance = FinancialDataProvenance.ESTIMATED
        )
    }

    private fun roundCents(value: Double): Double {
        if (!value.isFinite()) return 0.0
        return (value * 100.0).roundToInt() / 100.0
    }

    private fun roundTenths(value: Double): Double {
        if (!value.isFinite()) return 0.0
        return (value * 10.0).roundToInt() / 10.0
    }
}
