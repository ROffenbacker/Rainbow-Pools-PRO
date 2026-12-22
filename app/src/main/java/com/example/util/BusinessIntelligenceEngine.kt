package com.example.util

import android.content.Context
import com.example.data.model.ChemicalEntity
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.ServiceReport
import com.example.data.model.Technician
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

data class ExecutiveFinancialConfig(
    val targetContributionMarginPercent: Double = CustomerProfitabilityEngine.DEFAULT_TARGET_MARGIN_PERCENT,
    val hourlyLaborCost: Double = CustomerProfitabilityEngine.DEFAULT_HOURLY_LABOR_COST,
    val fleetCostPerMile: Double = CustomerProfitabilityEngine.FLEET_COST_PER_MILE,
    val monthlyFixedOverheadUsd: Double? = null,
    val payrollTaxPercent: Double = 0.0,
    val workersCompPercent: Double = 0.0,
    val benefitsAndPtoPercent: Double = 0.0,
    val nonBillableTimeFactorPercent: Double = 0.0,
    val includeDriveTimeInLabor: Boolean = false,
    val defaultServiceFrequency: ServiceFrequency = ServiceFrequency.WEEKLY,
    val customerServiceFrequencies: Map<String, ServiceFrequency> = emptyMap(),
    val historicalChemicalCosts: List<ChemicalPurchaseCostEntry> = emptyList(),
    val transportAllocationMethod: RouteTransportAllocationMethod = RouteTransportAllocationMethod.SHARED_STEM_AND_MARGINAL
) {
    val laborBurdenConfig: LaborBurdenConfig
        get() = LaborBurdenConfig(
            baseHourlyWage = hourlyLaborCost,
            payrollTaxPercent = payrollTaxPercent,
            workersCompPercent = workersCompPercent,
            benefitsAndPtoPercent = benefitsAndPtoPercent,
            nonBillableTimeFactorPercent = nonBillableTimeFactorPercent,
            includeDriveTimeInLabor = includeDriveTimeInLabor
        )
}

data class ExecutiveMetric(
    val title: String,
    val value: Double?,
    val formattedValue: String,
    val provenance: FinancialDataProvenance,
    val explanation: String,
    val basisType: FinancialBasisType = FinancialBasisType.PROJECTED_RUN_RATE
)

data class InvoiceAgingSummary(
    val currentCount: Int,
    val currentAmount: Double,
    val days1To30Count: Int,
    val days1To30Amount: Double,
    val days31To60Count: Int,
    val days31To60Amount: Double,
    val days60PlusCount: Int,
    val days60PlusAmount: Double
) {
    val totalOverdueCount: Int get() = days1To30Count + days31To60Count + days60PlusCount
    val totalOverdueAmount: Double get() = days1To30Amount + days31To60Amount + days60PlusAmount
}

/**
 * Realized accounting ledger results computed exclusively from actual recorded invoices
 * and actual logged ServiceReports over the trailing 30-day period.
 * Strictly separated from forward-looking projected monthly run-rate profitability.
 */
data class RealizedAccountingPeriodSummary(
    val periodLabel: String = "Trailing 30 Days",
    val basisType: FinancialBasisType = FinancialBasisType.REALIZED_ACCOUNTING,
    val cashCollected: ExecutiveMetric,
    val billedRevenue: ExecutiveMetric,
    val outstandingReceivables: ExecutiveMetric,
    val overdueReceivables: ExecutiveMetric,
    val realizedVisitCount: Int,
    val realizedChemicalCost: ExecutiveMetric,
    val realizedLaborCost: ExecutiveMetric,
    val realizedCashGrossSurplus: ExecutiveMetric,
    val realizedVerifiedChemVisitCount: Int,
    val realizedZeroChemVisitCount: Int,
    val realizedMissingChemVisitCount: Int,
    val realizedLoggedDurationVisitCount: Int,
    val realizedMissingDurationVisitCount: Int,
    val invoiceAging: InvoiceAgingSummary
)

/**
 * Forward-looking projected monthly unit economics across active service contracts,
 * using configurable service frequencies, fully burdened labor, verified chemical averages,
 * and sum-preserving shared route transportation allocation.
 */
data class ProjectedRunRateSummary(
    val basisType: FinancialBasisType = FinancialBasisType.PROJECTED_RUN_RATE,
    val projectedMrr: ExecutiveMetric,
    val projectedDirectExpenses: ExecutiveMetric,
    val projectedFixedOverhead: ExecutiveMetric,
    val projectedMonthlyContribution: ExecutiveMetric,
    val projectedContributionMarginPercent: ExecutiveMetric,
    val projectedNetOperatingProfit: ExecutiveMetric,
    val projectedBaseLaborMonthly: Double,
    val projectedLaborBurdenMonthly: Double,
    val projectedDriveTimeLaborMonthly: Double,
    val projectedChemicalMonthly: Double,
    val projectedTransportMonthly: Double,
    val frequencyDistributionSummary: String
)

data class ExecutiveBiDashboardReport(
    val config: ExecutiveFinancialConfig,
    val activeCustomerCount: Int,
    val inactiveCustomerCount: Int,
    val mrr: ExecutiveMetric,
    val collectedLast30Days: ExecutiveMetric,
    val outstandingInvoices: ExecutiveMetric,
    val overdueInvoices: ExecutiveMetric,
    val monthlyDirectExpenses: ExecutiveMetric,
    val monthlyFixedOverhead: ExecutiveMetric,
    val monthlyContribution: ExecutiveMetric,
    val contributionMarginPercent: ExecutiveMetric,
    val netOperatingProfit: ExecutiveMetric,
    val customerRetentionRate: ExecutiveMetric,
    val directLaborCostMonthly: Double,
    val directChemicalCostMonthly: Double,
    val directTransportCostMonthly: Double,
    val accountsWithActualChemHistory: Int,
    val accountsWithLearnedDuration: Int,
    val accountsWithVerifiedMileage: Int,
    val invoiceAging: InvoiceAgingSummary,
    val customerRows: List<CustomerAccountProfitabilityRow>,
    val underpricedAccounts: List<CustomerAccountProfitabilityRow>,
    val potentialMonthlyPricingUpside: Double,
    val potentialAnnualPricingUpside: Double,
    val realizedAccounting: RealizedAccountingPeriodSummary,
    val projectedRunRate: ProjectedRunRateSummary,
    val accountsWithVerifiedZeroChemVisits: Int = 0,
    val accountsWithMissingChemRecords: Int = 0,
    val accountsUsingHistoricalChemCosts: Int = 0
)

/**
 * Module A — Business Intelligence Engine.
 *
 * Reuses [CustomerProfitabilityEngine] (zero duplicate cost math) to deliver deterministic
 * executive analytics that:
 * 1. Clearly separate **Realized Accounting Results** (trailing 30-day ledger invoices & logged visits)
 *    from **Projected Monthly Run-Rate Profitability** (forward-looking unit economics).
 * 2. Support configurable per-account service frequencies, fully burdened labor, verified zero-chemical
 *    visits vs missing records, point-in-time historical chemical purchase costs, and shared route
 *    transportation allocation.
 * 3. Preserve granular financial data provenance without ever inflating estimates to ACTUAL.
 */
object BusinessIntelligenceEngine {

    private const val PREFS_NAME = "rainbow_bi_executive_config"
    private const val MILLIS_PER_DAY = 86_400_000L

    fun loadConfig(context: Context, tenantId: String): ExecutiveFinancialConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val hasOverhead = prefs.getBoolean("${tenantId}_has_overhead", false)
        val overhead = if (hasOverhead) {
            prefs.getFloat("${tenantId}_fixed_overhead", 0f).toDouble().coerceAtLeast(0.0)
        } else {
            null
        }
        val defaultFreq = ServiceFrequency.fromCode(
            prefs.getString("${tenantId}_default_frequency", ServiceFrequency.WEEKLY.code)
        ) ?: ServiceFrequency.WEEKLY

        val freqOverrides = parseFrequencyOverrides(
            prefs.getString("${tenantId}_customer_frequencies_json", null)
        )
        val histChemCosts = ChemicalPurchaseCostEntry.parseList(
            prefs.getString("${tenantId}_historical_chem_costs_json", null)
        )
        val allocMethodName = prefs.getString(
            "${tenantId}_transport_alloc_method",
            RouteTransportAllocationMethod.SHARED_STEM_AND_MARGINAL.name
        )
        val allocMethod = RouteTransportAllocationMethod.entries.firstOrNull { it.name == allocMethodName }
            ?: RouteTransportAllocationMethod.SHARED_STEM_AND_MARGINAL

        return ExecutiveFinancialConfig(
            targetContributionMarginPercent = prefs.getFloat(
                "${tenantId}_target_margin",
                CustomerProfitabilityEngine.DEFAULT_TARGET_MARGIN_PERCENT.toFloat()
            ).toDouble().coerceIn(10.0, 80.0),
            hourlyLaborCost = prefs.getFloat(
                "${tenantId}_hourly_labor",
                CustomerProfitabilityEngine.DEFAULT_HOURLY_LABOR_COST.toFloat()
            ).toDouble().coerceIn(10.0, 200.0),
            fleetCostPerMile = prefs.getFloat(
                "${tenantId}_cost_per_mile",
                CustomerProfitabilityEngine.FLEET_COST_PER_MILE.toFloat()
            ).toDouble().coerceIn(0.10, 5.0),
            monthlyFixedOverheadUsd = overhead,
            payrollTaxPercent = prefs.getFloat("${tenantId}_payroll_tax_pct", 0f).toDouble().coerceIn(0.0, 50.0),
            workersCompPercent = prefs.getFloat("${tenantId}_workers_comp_pct", 0f).toDouble().coerceIn(0.0, 50.0),
            benefitsAndPtoPercent = prefs.getFloat("${tenantId}_benefits_pto_pct", 0f).toDouble().coerceIn(0.0, 60.0),
            nonBillableTimeFactorPercent = prefs.getFloat("${tenantId}_non_billable_pct", 0f).toDouble().coerceIn(0.0, 60.0),
            includeDriveTimeInLabor = prefs.getBoolean("${tenantId}_include_drive_labor", false),
            defaultServiceFrequency = defaultFreq,
            customerServiceFrequencies = freqOverrides,
            historicalChemicalCosts = histChemCosts,
            transportAllocationMethod = allocMethod
        )
    }

    fun saveConfig(context: Context, tenantId: String, config: ExecutiveFinancialConfig) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
            .putFloat("${tenantId}_target_margin", config.targetContributionMarginPercent.coerceIn(10.0, 80.0).toFloat())
            .putFloat("${tenantId}_hourly_labor", config.hourlyLaborCost.coerceIn(10.0, 200.0).toFloat())
            .putFloat("${tenantId}_cost_per_mile", config.fleetCostPerMile.coerceIn(0.10, 5.0).toFloat())
            .putFloat("${tenantId}_payroll_tax_pct", config.payrollTaxPercent.coerceIn(0.0, 50.0).toFloat())
            .putFloat("${tenantId}_workers_comp_pct", config.workersCompPercent.coerceIn(0.0, 50.0).toFloat())
            .putFloat("${tenantId}_benefits_pto_pct", config.benefitsAndPtoPercent.coerceIn(0.0, 60.0).toFloat())
            .putFloat("${tenantId}_non_billable_pct", config.nonBillableTimeFactorPercent.coerceIn(0.0, 60.0).toFloat())
            .putBoolean("${tenantId}_include_drive_labor", config.includeDriveTimeInLabor)
            .putString("${tenantId}_default_frequency", config.defaultServiceFrequency.code)
            .putString("${tenantId}_customer_frequencies_json", serializeFrequencyOverrides(config.customerServiceFrequencies))
            .putString("${tenantId}_historical_chem_costs_json", ChemicalPurchaseCostEntry.serializeList(config.historicalChemicalCosts))
            .putString("${tenantId}_transport_alloc_method", config.transportAllocationMethod.name)
        if (config.monthlyFixedOverheadUsd != null && config.monthlyFixedOverheadUsd >= 0.0) {
            editor.putBoolean("${tenantId}_has_overhead", true)
            editor.putFloat("${tenantId}_fixed_overhead", config.monthlyFixedOverheadUsd.toFloat())
        } else {
            editor.putBoolean("${tenantId}_has_overhead", false)
            editor.remove("${tenantId}_fixed_overhead")
        }
        editor.apply()
    }

    fun buildExecutiveReport(
        customers: List<Customer>,
        reports: List<ServiceReport>,
        invoices: List<Invoice>,
        technicians: List<Technician>,
        chemicalInventory: List<ChemicalEntity>,
        config: ExecutiveFinancialConfig = ExecutiveFinancialConfig(),
        nowMillis: Long = System.currentTimeMillis()
    ): ExecutiveBiDashboardReport {
        val activeCustomers = customers.filter { it.isActive }
        val inactiveCustomers = customers.filter { !it.isActive }
        val totalCustomers = customers.size
        val laborBurden = config.laborBurdenConfig

        // =========================================================================
        // PART A: PROJECTED MONTHLY RUN-RATE PROFITABILITY (Unit Economics)
        // Reuses CustomerProfitabilityEngine directly with full config & provenance
        // =========================================================================
        val customerRows = activeCustomers.map { customer ->
            val primaryDay = customer.serviceDayOfWeek
                .split(",", "/", "&", "+")
                .firstOrNull { it.isNotBlank() }
                ?.trim()
                .orEmpty()
            val dayStops = activeCustomers.filter { other ->
                val otherPrimary = other.serviceDayOfWeek
                    .split(",", "/", "&", "+")
                    .firstOrNull { it.isNotBlank() }
                    ?.trim()
                    .orEmpty()
                otherPrimary.equals(primaryDay, ignoreCase = true)
            }
            val accountReport = CustomerProfitabilityEngine.analyzeCustomerAccount(
                customer = customer,
                dayCustomers = dayStops,
                allTechnicians = technicians,
                historicalReports = reports,
                chemicalInventory = chemicalInventory,
                hourlyLaborCost = config.hourlyLaborCost,
                targetMarginPercent = config.targetContributionMarginPercent,
                laborBurdenConfig = laborBurden,
                fleetCostPerMile = config.fleetCostPerMile,
                customerFrequencyOverrides = config.customerServiceFrequencies,
                defaultServiceFrequency = config.defaultServiceFrequency,
                historicalChemicalCosts = config.historicalChemicalCosts,
                transportAllocationMethod = config.transportAllocationMethod
            )
            CustomerAccountProfitabilityRow(customer = customer, report = accountReport)
        }.sortedBy { it.report.contributionMarginPercent }

        val totalMrr = roundCents(activeCustomers.sumOf { it.monthlyRate.coerceAtLeast(0.0) })
        val totalBaseLabor = roundCents(customerRows.sumOf { it.report.baseMonthlyLaborCost })
        val totalLaborBurden = roundCents(customerRows.sumOf { it.report.monthlyLaborBurdenCost })
        val totalDriveLabor = roundCents(customerRows.sumOf { it.report.monthlyDriveTimeLaborCost })
        val totalLabor = roundCents(customerRows.sumOf { it.report.monthlyLaborCost })
        val totalChem = roundCents(customerRows.sumOf { it.report.inputs.monthlyChemicalCost })
        val totalTransport = roundCents(customerRows.sumOf { it.report.inputs.monthlyTransportationCost })
        val totalDirectExpenses = roundCents(totalLabor + totalChem + totalTransport)
        val totalContribution = roundCents(totalMrr - totalDirectExpenses)
        val avgMarginPct = if (totalMrr > 0.0) roundTenths((totalContribution / totalMrr) * 100.0) else null

        val actualChemCount = customerRows.count { it.report.provenance?.usesActualChemicalHistory == true }
        val learnedDurationCount = customerRows.count { it.report.provenance?.usesLearnedServiceDuration == true }
        val verifiedMilesCount = customerRows.count { it.report.provenance?.usesVerifiedRouteMileage == true }
        val zeroChemAccountCount = customerRows.count { (it.report.provenance?.verifiedZeroChemicalVisitCount ?: 0) > 0 }
        val missingChemAccountCount = customerRows.count { (it.report.provenance?.missingChemicalRecordCount ?: 0) > 0 }
        val historicalChemCostAccountCount = customerRows.count { it.report.provenance?.usesHistoricalChemicalPurchaseCosts == true }

        // Preserve granular provenance — NEVER upgrade ESTIMATED/MIXED components to ACTUAL
        val expenseProvenance = if (activeCustomers.isEmpty()) {
            FinancialDataProvenance.UNAVAILABLE
        } else {
            val driverProvenances = customerRows.flatMap { row ->
                val p = row.report.provenance
                if (p != null) {
                    listOf(p.chemicalProvenance, p.laborProvenance, p.transportProvenance)
                } else {
                    listOf(FinancialDataProvenance.ESTIMATED)
                }
            }
            FinancialDataProvenance.combine(*driverProvenances.toTypedArray())
        }

        val freqDistributionSummary = if (customerRows.isEmpty()) {
            "No active service schedules"
        } else {
            customerRows
                .groupingBy { it.report.inputs.serviceFrequency }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .joinToString(" • ") { (freq, count) -> "$count ${freq.label}" }
        }

        val overheadMetric = if (config.monthlyFixedOverheadUsd != null) {
            ExecutiveMetric(
                title = "Monthly Fixed Overhead",
                value = roundCents(config.monthlyFixedOverheadUsd),
                formattedValue = formatCurrency(config.monthlyFixedOverheadUsd),
                provenance = FinancialDataProvenance.ACTUAL,
                explanation = "Admin-configured monthly overhead (insurance, rent, software, admin)",
                basisType = FinancialBasisType.PROJECTED_RUN_RATE
            )
        } else {
            ExecutiveMetric(
                title = "Monthly Fixed Overhead",
                value = null,
                formattedValue = "Not Configured",
                provenance = FinancialDataProvenance.UNAVAILABLE,
                explanation = "Enter fixed monthly overhead in Targets to calculate Projected Net Profit",
                basisType = FinancialBasisType.PROJECTED_RUN_RATE
            )
        }

        val netProfitMetric = if (config.monthlyFixedOverheadUsd != null && activeCustomers.isNotEmpty()) {
            val net = roundCents(totalContribution - config.monthlyFixedOverheadUsd)
            ExecutiveMetric(
                title = "Projected Net Operating Profit",
                value = net,
                formattedValue = formatCurrency(net),
                provenance = expenseProvenance,
                explanation = "Projected Contribution (${formatCurrency(totalContribution)}) minus configured fixed overhead (${formatCurrency(config.monthlyFixedOverheadUsd)})",
                basisType = FinancialBasisType.PROJECTED_RUN_RATE
            )
        } else {
            ExecutiveMetric(
                title = "Projected Net Operating Profit",
                value = null,
                formattedValue = "Unavailable",
                provenance = FinancialDataProvenance.UNAVAILABLE,
                explanation = "Requires monthly fixed overhead input — never fabricated",
                basisType = FinancialBasisType.PROJECTED_RUN_RATE
            )
        }

        val mrrMetric = ExecutiveMetric(
            title = "Projected MRR (Contracts)",
            value = if (activeCustomers.isEmpty()) null else totalMrr,
            formattedValue = if (activeCustomers.isEmpty()) "No Active Accounts" else formatCurrency(totalMrr),
            provenance = if (activeCustomers.isEmpty()) FinancialDataProvenance.UNAVAILABLE else FinancialDataProvenance.ACTUAL,
            explanation = "Contracted monthly recurring rates across ${activeCustomers.size} active accounts ($freqDistributionSummary)",
            basisType = FinancialBasisType.PROJECTED_RUN_RATE
        )

        val burdenTag = if (laborBurden.hasBurdenApplied) {
            "burdened @ ${String.format(Locale.US, "$%.2f", laborBurden.fullyBurdenedHourlyRate)}/hr"
        } else {
            "base @ ${String.format(Locale.US, "$%.2f", laborBurden.baseHourlyWage)}/hr"
        }
        val directExpensesMetric = ExecutiveMetric(
            title = "Projected Direct Expenses",
            value = if (activeCustomers.isEmpty()) null else totalDirectExpenses,
            formattedValue = if (activeCustomers.isEmpty()) "Unavailable" else formatCurrency(totalDirectExpenses),
            provenance = expenseProvenance,
            explanation = "Labor (${formatCurrency(totalLabor)}, $burdenTag) + Chem (${formatCurrency(totalChem)}) + Fleet (${formatCurrency(totalTransport)})",
            basisType = FinancialBasisType.PROJECTED_RUN_RATE
        )

        val contributionMetric = ExecutiveMetric(
            title = "Projected Monthly Contribution",
            value = if (activeCustomers.isEmpty()) null else totalContribution,
            formattedValue = if (activeCustomers.isEmpty()) "Unavailable" else formatCurrency(totalContribution),
            provenance = expenseProvenance,
            explanation = "Projected MRR minus frequency-weighted burdened labor, chemicals, and shared route mileage",
            basisType = FinancialBasisType.PROJECTED_RUN_RATE
        )

        val marginMetric = ExecutiveMetric(
            title = "Projected Contribution Margin",
            value = avgMarginPct,
            formattedValue = avgMarginPct?.let { "${String.format(Locale.US, "%.1f", it)}%" } ?: "Unavailable",
            provenance = expenseProvenance,
            explanation = "Forward run-rate vs ${config.targetContributionMarginPercent.roundToInt()}% target (excludes overhead & taxes)",
            basisType = FinancialBasisType.PROJECTED_RUN_RATE
        )

        val projectedRunRate = ProjectedRunRateSummary(
            projectedMrr = mrrMetric,
            projectedDirectExpenses = directExpensesMetric,
            projectedFixedOverhead = overheadMetric,
            projectedMonthlyContribution = contributionMetric,
            projectedContributionMarginPercent = marginMetric,
            projectedNetOperatingProfit = netProfitMetric,
            projectedBaseLaborMonthly = totalBaseLabor,
            projectedLaborBurdenMonthly = totalLaborBurden,
            projectedDriveTimeLaborMonthly = totalDriveLabor,
            projectedChemicalMonthly = totalChem,
            projectedTransportMonthly = totalTransport,
            frequencyDistributionSummary = freqDistributionSummary
        )

        // =========================================================================
        // PART B: REALIZED ACCOUNTING RESULTS (Trailing 30-Day Actual Ledger)
        // Strictly computed from recorded invoices & actual logged ServiceReports
        // =========================================================================
        val thirtyDaysAgo = nowMillis - (30L * MILLIS_PER_DAY)

        val billedLast30 = invoices.filter { inv -> inv.issueDate in thirtyDaysAgo..nowMillis }
        val billed30dAmount = roundCents(billedLast30.sumOf { it.amount.coerceAtLeast(0.0) })

        val paidLast30 = invoices.filter { inv ->
            inv.status.equals("PAID", ignoreCase = true) &&
                (inv.paidDate ?: inv.issueDate) >= thirtyDaysAgo
        }
        val collected30dAmount = roundCents(paidLast30.sumOf { it.amount.coerceAtLeast(0.0) })

        val unpaidInvoices = invoices.filter { !it.status.equals("PAID", ignoreCase = true) }
        val outstandingTotal = roundCents(unpaidInvoices.sumOf { it.amount.coerceAtLeast(0.0) })

        var currentCount = 0
        var currentAmt = 0.0
        var d1To30Count = 0
        var d1To30Amt = 0.0
        var d31To60Count = 0
        var d31To60Amt = 0.0
        var d60PlusCount = 0
        var d60PlusAmt = 0.0

        unpaidInvoices.forEach { inv ->
            val amt = inv.amount.coerceAtLeast(0.0)
            val overdueDays = if (inv.dueDate > 0L && inv.dueDate < nowMillis) {
                ((nowMillis - inv.dueDate) / MILLIS_PER_DAY).toInt().coerceAtLeast(1)
            } else if (inv.status.equals("OVERDUE", ignoreCase = true)) {
                1
            } else {
                0
            }
            when {
                overdueDays <= 0 -> {
                    currentCount++
                    currentAmt += amt
                }
                overdueDays <= 30 -> {
                    d1To30Count++
                    d1To30Amt += amt
                }
                overdueDays <= 60 -> {
                    d31To60Count++
                    d31To60Amt += amt
                }
                else -> {
                    d60PlusCount++
                    d60PlusAmt += amt
                }
            }
        }
        val aging = InvoiceAgingSummary(
            currentCount = currentCount,
            currentAmount = roundCents(currentAmt),
            days1To30Count = d1To30Count,
            days1To30Amount = roundCents(d1To30Amt),
            days31To60Count = d31To60Count,
            days31To60Amount = roundCents(d31To60Amt),
            days60PlusCount = d60PlusCount,
            days60PlusAmount = roundCents(d60PlusAmt)
        )

        // Realized service reports logged in trailing 30 days (actuals only — never fabricated)
        val reportsLast30 = reports.filter { it.serviceTimestamp in thirtyDaysAgo..nowMillis }
        val realizedChemEvals = reportsLast30.map { rep ->
            CustomerProfitabilityEngine.evaluateVisitChemicalCost(
                report = rep,
                chemicalInventory = chemicalInventory,
                historicalChemicalCosts = config.historicalChemicalCosts
            )
        }
        val verifiedRealizedChem = realizedChemEvals.filter {
            it.status == VisitChemicalRecordStatus.VERIFIED_DOSING ||
                it.status == VisitChemicalRecordStatus.VERIFIED_ZERO_CONSUMPTION
        }
        val realizedZeroChemCount = realizedChemEvals.count { it.status == VisitChemicalRecordStatus.VERIFIED_ZERO_CONSUMPTION }
        val realizedMissingChemCount = realizedChemEvals.count { it.status == VisitChemicalRecordStatus.MISSING_CHEMICAL_RECORD }
        val realizedChemTotal: Double? = if (verifiedRealizedChem.isNotEmpty()) {
            roundCents(verifiedRealizedChem.sumOf { it.costUsd })
        } else {
            null
        }
        val realizedChemProv = when {
            verifiedRealizedChem.isEmpty() -> FinancialDataProvenance.UNAVAILABLE
            realizedMissingChemCount > 0 -> FinancialDataProvenance.MIXED
            else -> {
                val dosingEvals = verifiedRealizedChem.filter { it.status == VisitChemicalRecordStatus.VERIFIED_DOSING }
                if (dosingEvals.isEmpty()) {
                    FinancialDataProvenance.ACTUAL
                } else {
                    FinancialDataProvenance.combine(*dosingEvals.map { it.unitCostProvenance }.toTypedArray())
                }
            }
        }
        val realizedChemMetric = ExecutiveMetric(
            title = "Realized Chemical Spend (30d)",
            value = realizedChemTotal,
            formattedValue = realizedChemTotal?.let { formatCurrency(it) } ?: "Unavailable",
            provenance = realizedChemProv,
            explanation = when {
                reportsLast30.isEmpty() -> "No service reports recorded in trailing 30 days"
                verifiedRealizedChem.isEmpty() -> "${reportsLast30.size} visit(s) recorded, all missing chemical logs"
                else -> "${verifiedRealizedChem.size} verified visit(s) (incl. $realizedZeroChemCount $0, $realizedMissingChemCount missing excluded)"
            },
            basisType = FinancialBasisType.REALIZED_ACCOUNTING
        )

        // Realized field labor from actual logged service durations in trailing 30d
        val loggedDurationReports = reportsLast30.filter { it.serviceDurationMinutes > 0 }
        val missingDurationCount = reportsLast30.size - loggedDurationReports.size
        val burdenedHourlyRate = laborBurden.fullyBurdenedHourlyRate
        val realizedLaborTotal: Double? = if (loggedDurationReports.isNotEmpty()) {
            roundCents(loggedDurationReports.sumOf { (it.serviceDurationMinutes / 60.0) * burdenedHourlyRate })
        } else {
            null
        }
        val realizedLaborProv = when {
            loggedDurationReports.isEmpty() -> FinancialDataProvenance.UNAVAILABLE
            missingDurationCount > 0 -> FinancialDataProvenance.MIXED
            else -> FinancialDataProvenance.ACTUAL
        }
        val realizedLaborMetric = ExecutiveMetric(
            title = "Realized Field Labor (30d)",
            value = realizedLaborTotal,
            formattedValue = realizedLaborTotal?.let { formatCurrency(it) } ?: "Unavailable",
            provenance = realizedLaborProv,
            explanation = when {
                reportsLast30.isEmpty() -> "No service reports recorded in trailing 30 days"
                loggedDurationReports.isEmpty() -> "${reportsLast30.size} visit(s) lack logged service durations"
                else -> "${loggedDurationReports.size}/${reportsLast30.size} visits with logged duration @ ${String.format(Locale.US, "$%.2f", burdenedHourlyRate)}/hr"
            },
            basisType = FinancialBasisType.REALIZED_ACCOUNTING
        )

        val collectedMetric = ExecutiveMetric(
            title = "Cash Collected (30d)",
            value = if (invoices.isEmpty()) null else collected30dAmount,
            formattedValue = if (invoices.isEmpty()) "No Invoices" else formatCurrency(collected30dAmount),
            provenance = if (invoices.isEmpty()) FinancialDataProvenance.UNAVAILABLE else FinancialDataProvenance.ACTUAL,
            explanation = "${paidLast30.size} paid invoice(s) settled in trailing 30 days",
            basisType = FinancialBasisType.REALIZED_ACCOUNTING
        )
        val billedMetric = ExecutiveMetric(
            title = "Billed Revenue (30d)",
            value = if (invoices.isEmpty()) null else billed30dAmount,
            formattedValue = if (invoices.isEmpty()) "No Invoices" else formatCurrency(billed30dAmount),
            provenance = if (invoices.isEmpty()) FinancialDataProvenance.UNAVAILABLE else FinancialDataProvenance.ACTUAL,
            explanation = "${billedLast30.size} invoice(s) issued in trailing 30 days (accrual ledger)",
            basisType = FinancialBasisType.REALIZED_ACCOUNTING
        )
        val outstandingMetric = ExecutiveMetric(
            title = "Outstanding Invoices",
            value = outstandingTotal,
            formattedValue = formatCurrency(outstandingTotal),
            provenance = if (invoices.isEmpty()) FinancialDataProvenance.UNAVAILABLE else FinancialDataProvenance.ACTUAL,
            explanation = "${unpaidInvoices.size} unpaid invoice(s) across active & historical ledger",
            basisType = FinancialBasisType.REALIZED_ACCOUNTING
        )
        val overdueMetric = ExecutiveMetric(
            title = "Overdue Balance",
            value = aging.totalOverdueAmount,
            formattedValue = formatCurrency(aging.totalOverdueAmount),
            provenance = if (invoices.isEmpty()) FinancialDataProvenance.UNAVAILABLE else FinancialDataProvenance.ACTUAL,
            explanation = "${aging.totalOverdueCount} invoice(s) past due date",
            basisType = FinancialBasisType.REALIZED_ACCOUNTING
        )

        val realizedCashSurplusMetric = if (invoices.isNotEmpty() && (realizedChemTotal != null || realizedLaborTotal != null)) {
            val recordedDirectCosts = (realizedChemTotal ?: 0.0) + (realizedLaborTotal ?: 0.0)
            val surplus = roundCents(collected30dAmount - recordedDirectCosts)
            val surplusProv = if (realizedChemTotal != null && realizedLaborTotal != null) {
                FinancialDataProvenance.combine(FinancialDataProvenance.ACTUAL, realizedChemProv, realizedLaborProv)
            } else {
                FinancialDataProvenance.MIXED
            }
            ExecutiveMetric(
                title = "Realized Cash Surplus (30d)",
                value = surplus,
                formattedValue = formatCurrency(surplus),
                provenance = surplusProv,
                explanation = "Cash collected minus logged 30d chemical & field labor costs (excludes unrecorded fleet/overhead)",
                basisType = FinancialBasisType.REALIZED_ACCOUNTING
            )
        } else {
            ExecutiveMetric(
                title = "Realized Cash Surplus (30d)",
                value = null,
                formattedValue = "Unavailable",
                provenance = FinancialDataProvenance.UNAVAILABLE,
                explanation = "Requires recorded invoices and logged 30d visit costs — never fabricated",
                basisType = FinancialBasisType.REALIZED_ACCOUNTING
            )
        }

        val realizedAccounting = RealizedAccountingPeriodSummary(
            periodLabel = "Trailing 30 Days",
            cashCollected = collectedMetric,
            billedRevenue = billedMetric,
            outstandingReceivables = outstandingMetric,
            overdueReceivables = overdueMetric,
            realizedVisitCount = reportsLast30.size,
            realizedChemicalCost = realizedChemMetric,
            realizedLaborCost = realizedLaborMetric,
            realizedCashGrossSurplus = realizedCashSurplusMetric,
            realizedVerifiedChemVisitCount = verifiedRealizedChem.size,
            realizedZeroChemVisitCount = realizedZeroChemCount,
            realizedMissingChemVisitCount = realizedMissingChemCount,
            realizedLoggedDurationVisitCount = loggedDurationReports.size,
            realizedMissingDurationVisitCount = missingDurationCount,
            invoiceAging = aging
        )

        // Customer Retention Rate
        val retentionValue = if (totalCustomers > 0) {
            roundTenths((activeCustomers.size.toDouble() / totalCustomers.toDouble()) * 100.0)
        } else {
            null
        }
        val retentionMetric = ExecutiveMetric(
            title = "Customer Retention",
            value = retentionValue,
            formattedValue = retentionValue?.let { "${String.format(Locale.US, "%.1f", it)}%" } ?: "Unavailable",
            provenance = if (retentionValue == null) FinancialDataProvenance.UNAVAILABLE else FinancialDataProvenance.ACTUAL,
            explanation = "${activeCustomers.size} active of $totalCustomers total accounts (${inactiveCustomers.size} inactive/churned)",
            basisType = FinancialBasisType.REALIZED_ACCOUNTING
        )

        val underpriced = customerRows
            .filter { it.report.shouldRecommendPriceIncrease }
            .sortedByDescending { it.report.recommendedMonthlyIncrease }
        val monthlyUpside = roundCents(underpriced.sumOf { it.report.recommendedMonthlyIncrease })

        return ExecutiveBiDashboardReport(
            config = config,
            activeCustomerCount = activeCustomers.size,
            inactiveCustomerCount = inactiveCustomers.size,
            mrr = mrrMetric,
            collectedLast30Days = collectedMetric,
            outstandingInvoices = outstandingMetric,
            overdueInvoices = overdueMetric,
            monthlyDirectExpenses = directExpensesMetric,
            monthlyFixedOverhead = overheadMetric,
            monthlyContribution = contributionMetric,
            contributionMarginPercent = marginMetric,
            netOperatingProfit = netProfitMetric,
            customerRetentionRate = retentionMetric,
            directLaborCostMonthly = totalLabor,
            directChemicalCostMonthly = totalChem,
            directTransportCostMonthly = totalTransport,
            accountsWithActualChemHistory = actualChemCount,
            accountsWithLearnedDuration = learnedDurationCount,
            accountsWithVerifiedMileage = verifiedMilesCount,
            invoiceAging = aging,
            customerRows = customerRows,
            underpricedAccounts = underpriced,
            potentialMonthlyPricingUpside = monthlyUpside,
            potentialAnnualPricingUpside = roundCents(monthlyUpside * 12.0),
            realizedAccounting = realizedAccounting,
            projectedRunRate = projectedRunRate,
            accountsWithVerifiedZeroChemVisits = zeroChemAccountCount,
            accountsWithMissingChemRecords = missingChemAccountCount,
            accountsUsingHistoricalChemCosts = historicalChemCostAccountCount
        )
    }

    private fun serializeFrequencyOverrides(map: Map<String, ServiceFrequency>): String {
        val obj = JSONObject()
        map.forEach { (custId, freq) -> obj.put(custId, freq.code) }
        return obj.toString()
    }

    private fun parseFrequencyOverrides(json: String?): Map<String, ServiceFrequency> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(json)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val custId = keys.next()
                    val freq = ServiceFrequency.fromCode(obj.optString(custId, ""))
                    if (custId.isNotBlank() && freq != null) {
                        put(custId, freq)
                    }
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun formatCurrency(amount: Double): String {
        val sign = if (amount < 0.0) "-" else ""
        return "$sign$${String.format(Locale.US, "%,.2f", kotlin.math.abs(amount))}"
    }

    private fun roundCents(v: Double): Double {
        if (!v.isFinite()) return 0.0
        return java.math.BigDecimal.valueOf(v)
            .setScale(2, java.math.RoundingMode.HALF_UP)
            .toDouble()
    }
    private fun roundTenths(v: Double): Double = kotlin.math.round(v * 10.0) / 10.0
}
