package com.example.util

import com.example.data.model.Customer
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

/**
 * Explicit data provenance classification so executives and account managers always distinguish:
 * - ACTUAL: Derived directly from verified historical records, ledger rows, or configured unit costs.
 * - MIXED: Combines verified actual records with fallback estimates or partial missing logs.
 * - ESTIMATED: Modeled from standard baselines, reference unit costs, or estimated road distance.
 * - UNAVAILABLE: Required source data has not been recorded/configured (never fabricated).
 */
enum class FinancialDataProvenance(val badgeLabel: String) {
    ACTUAL("ACTUAL"),
    MIXED("ACTUAL + EST"),
    ESTIMATED("ESTIMATED"),
    UNAVAILABLE("UNAVAILABLE");

    companion object {
        /**
         * Combines multiple component provenance levels without ever inflating an estimated
         * or unavailable component into ACTUAL.
         */
        fun combine(vararg levels: FinancialDataProvenance): FinancialDataProvenance {
            if (levels.isEmpty()) return UNAVAILABLE
            val set = levels.toSet()
            if (set.size == 1) return set.first()
            if (UNAVAILABLE in set && set.all { it == UNAVAILABLE }) return UNAVAILABLE
            if (ACTUAL in set || MIXED in set) return MIXED
            if (ESTIMATED in set) return ESTIMATED
            return UNAVAILABLE
        }
    }
}

/**
 * Explicitly classifies whether a financial figure represents realized historical accounting
 * (actual invoices / logged service visits) or forward-looking projected run-rate unit economics.
 */
enum class FinancialBasisType(val label: String, val badgeLabel: String) {
    REALIZED_ACCOUNTING("Realized Accounting (Ledger)", "REALIZED"),
    PROJECTED_RUN_RATE("Projected Run-Rate (Unit Economics)", "PROJECTED")
}

/**
 * Configurable pool service frequencies replacing hardcoded weekly (52 visits/yr) assumptions.
 */
enum class ServiceFrequency(
    val code: String,
    val label: String,
    val shortLabel: String,
    val visitsPerYear: Double
) {
    THREE_TIMES_WEEKLY("THREE_TIMES_WEEKLY", "3x Weekly", "3x/wk", 156.0),
    TWICE_WEEKLY("TWICE_WEEKLY", "Twice Weekly", "2x/wk", 104.0),
    WEEKLY("WEEKLY", "Weekly", "1x/wk", 52.0),
    BIWEEKLY("BIWEEKLY", "Bi-Weekly", "Bi-wk", 26.0),
    MONTHLY("MONTHLY", "Monthly", "1x/mo", 12.0);

    val visitsPerMonth: Double
        get() = visitsPerYear / 12.0

    companion object {
        fun fromCode(raw: String?): ServiceFrequency? {
            if (raw.isNullOrBlank()) return null
            val norm = raw.trim().uppercase(Locale.US)
            return entries.firstOrNull { it.code == norm || it.name == norm }
        }

        /**
         * Resolves effective service frequency for a customer in deterministic priority order:
         * 1. Explicit per-customer configured override (persisted in ExecutiveFinancialConfig).
         * 2. Customer's multi-day or explicit cadence in `serviceDayOfWeek` (e.g. "Monday,Thursday", "Bi-Weekly").
         * 3. Explicit cadence hint in `customer.notes` (e.g. "biweekly", "twice weekly", "monthly service").
         * 4. Tenant default service frequency (defaults to WEEKLY).
         */
        fun resolveForCustomer(
            customer: Customer,
            customerOverrides: Map<String, ServiceFrequency> = emptyMap(),
            defaultFrequency: ServiceFrequency = WEEKLY
        ): Pair<ServiceFrequency, String> {
            customerOverrides[customer.id]?.let { explicit ->
                return explicit to "Configured: ${explicit.label} (${explicit.visitsPerYear.toInt()}/yr)"
            }

            val dayRaw = customer.serviceDayOfWeek.trim()
            val dayLower = dayRaw.lowercase(Locale.US)
            if (dayLower.contains("bi-week") || dayLower.contains("biweek") || dayLower.contains("every 2") || dayLower.contains("alt")) {
                return BIWEEKLY to "Schedule: Bi-Weekly (26/yr)"
            }
            if (dayLower.contains("monthly") || dayLower.contains("1x/mo")) {
                return MONTHLY to "Schedule: Monthly (12/yr)"
            }
            val dayTokens = dayRaw
                .split(",", "/", "&", "+")
                .map { it.trim() }
                .filter { tok ->
                    tok.equals("Monday", true) || tok.equals("Mon", true) ||
                        tok.equals("Tuesday", true) || tok.equals("Tue", true) ||
                        tok.equals("Wednesday", true) || tok.equals("Wed", true) ||
                        tok.equals("Thursday", true) || tok.equals("Thu", true) ||
                        tok.equals("Friday", true) || tok.equals("Fri", true) ||
                        tok.equals("Saturday", true) || tok.equals("Sat", true) ||
                        tok.equals("Sunday", true) || tok.equals("Sun", true)
                }
            if (dayTokens.size >= 3) {
                return THREE_TIMES_WEEKLY to "Schedule: ${dayTokens.size}x/wk (${THREE_TIMES_WEEKLY.visitsPerYear.toInt()}/yr)"
            }
            if (dayTokens.size == 2) {
                return TWICE_WEEKLY to "Schedule: Twice Weekly (104/yr)"
            }

            val notesLower = customer.notes.lowercase(Locale.US)
            when {
                notesLower.contains("3x/wk") || notesLower.contains("3x weekly") || notesLower.contains("three times weekly") ->
                    return THREE_TIMES_WEEKLY to "Account note: 3x Weekly (156/yr)"
                notesLower.contains("2x/wk") || notesLower.contains("twice weekly") || notesLower.contains("twice a week") ->
                    return TWICE_WEEKLY to "Account note: Twice Weekly (104/yr)"
                notesLower.contains("bi-weekly") || notesLower.contains("biweekly") || notesLower.contains("every other week") ->
                    return BIWEEKLY to "Account note: Bi-Weekly (26/yr)"
                notesLower.contains("monthly service") || notesLower.contains("1x/mo") || notesLower.contains("once a month") ->
                    return MONTHLY to "Account note: Monthly (12/yr)"
            }

            return defaultFrequency to "Default: ${defaultFrequency.label} (${defaultFrequency.visitsPerYear.toInt()}/yr)"
        }
    }
}

/**
 * Distinguishes genuine zero-chemical-consumption visits from incomplete/missing chemical logs.
 */
enum class VisitChemicalRecordStatus {
    /** Positive chemical dosage logged on this visit. */
    VERIFIED_DOSING,
    /** Visit has verified water chemistry / service completion with genuinely $0 chemicals added. */
    VERIFIED_ZERO_CONSUMPTION,
    /** Visit lacks chemistry/dosing verification (incomplete log or explicitly unrecorded) — excluded from averages. */
    MISSING_CHEMICAL_RECORD
}

/**
 * Canonical keys for historical chemical purchase cost ledger entries.
 */
object ChemicalCostKeys {
    const val LIQUID_CHLORINE = "liquid_chlorine"
    const val MURIATIC_ACID = "muriatic_acid"
    const val TRICHLOR_TABS = "trichlor_tabs"
    const val SHOCK = "shock"
    const val BAKING_SODA = "baking_soda"
    const val SALT = "salt"
    const val ALGAECIDE = "algaecide"

    fun displayName(key: String): String = when (key) {
        LIQUID_CHLORINE -> "Liquid Chlorine"
        MURIATIC_ACID -> "Muriatic Acid"
        TRICHLOR_TABS -> "Trichlor Tabs"
        SHOCK -> "Cal-Hypo Shock"
        BAKING_SODA -> "Baking Soda"
        SALT -> "Pool Salt"
        ALGAECIDE -> "Algaecide"
        else -> key
    }

    fun defaultUnit(key: String): String = when (key) {
        LIQUID_CHLORINE, MURIATIC_ACID -> "gal"
        TRICHLOR_TABS -> "tab"
        SHOCK, BAKING_SODA, SALT -> "lb"
        ALGAECIDE -> "oz"
        else -> "unit"
    }
}

/**
 * Point-in-time historical chemical purchase cost entry.
 * Enables historical ServiceReports to be valued at the actual chemical purchase cost
 * effective on the date of service rather than retroactively repricing old visits with today's price.
 */
data class ChemicalPurchaseCostEntry(
    val id: String = "chcost_${UUID.randomUUID().toString().replace("-", "").take(12)}",
    val chemicalKey: String,
    val unitCost: Double,
    val unitLabel: String = ChemicalCostKeys.defaultUnit(chemicalKey),
    val effectiveFromMillis: Long,
    val supplierNote: String = ""
) {
    companion object {
        fun serializeList(entries: List<ChemicalPurchaseCostEntry>): String {
            val arr = JSONArray()
            entries.forEach { e ->
                arr.put(
                    JSONObject().apply {
                        put("id", e.id)
                        put("chemicalKey", e.chemicalKey)
                        put("unitCost", e.unitCost)
                        put("unitLabel", e.unitLabel)
                        put("effectiveFromMillis", e.effectiveFromMillis)
                        put("supplierNote", e.supplierNote)
                    }
                )
            }
            return arr.toString()
        }

        fun parseList(json: String?): List<ChemicalPurchaseCostEntry> {
            if (json.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(json)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val key = o.optString("chemicalKey", "")
                        val cost = o.optDouble("unitCost", 0.0)
                        val eff = o.optLong("effectiveFromMillis", 0L)
                        if (key.isNotBlank() && cost > 0.0) {
                            add(
                                ChemicalPurchaseCostEntry(
                                    id = o.optString("id", "chcost_$i"),
                                    chemicalKey = key,
                                    unitCost = cost,
                                    unitLabel = o.optString("unitLabel", ChemicalCostKeys.defaultUnit(key)),
                                    effectiveFromMillis = eff,
                                    supplierNote = o.optString("supplierNote", "")
                                )
                            )
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}

/**
 * Fully burdened field labor cost model.
 * Captures base technician wage plus employer payroll taxes (FICA/FUTA/SUTA),
 * workers' compensation, health/PTO benefits, non-billable paid prep/depot overhead,
 * and optional inclusion of allocated route drive time in labor cost.
 */
data class LaborBurdenConfig(
    val baseHourlyWage: Double = CustomerProfitabilityEngine.DEFAULT_HOURLY_LABOR_COST,
    val payrollTaxPercent: Double = 0.0,
    val workersCompPercent: Double = 0.0,
    val benefitsAndPtoPercent: Double = 0.0,
    val nonBillableTimeFactorPercent: Double = 0.0,
    val includeDriveTimeInLabor: Boolean = false
) {
    val totalBurdenPercent: Double
        get() = payrollTaxPercent.coerceAtLeast(0.0) +
            workersCompPercent.coerceAtLeast(0.0) +
            benefitsAndPtoPercent.coerceAtLeast(0.0) +
            nonBillableTimeFactorPercent.coerceAtLeast(0.0)

    val burdenMultiplier: Double
        get() = 1.0 + (totalBurdenPercent / 100.0)

    val fullyBurdenedHourlyRate: Double
        get() = baseHourlyWage.coerceAtLeast(0.0) * burdenMultiplier

    val hasBurdenApplied: Boolean
        get() = totalBurdenPercent > 0.001 || includeDriveTimeInLabor

    fun summaryLabel(): String {
        val rateStr = String.format(Locale.US, "$%.2f/hr", fullyBurdenedHourlyRate)
        if (totalBurdenPercent <= 0.001 && !includeDriveTimeInLabor) {
            return "$rateStr base wage (0% burden)"
        }
        val driveNote = if (includeDriveTimeInLabor) " + paid drive time" else ""
        return "$rateStr burdened (+${String.format(Locale.US, "%.1f", totalBurdenPercent)}%$driveNote)"
    }

    companion object {
        /**
         * Realistic field-service employer burden preset:
         * 9.5% payroll taxes (FICA/FUTA/SUTA) + 6.5% workers' comp + 8.0% benefits/PTO = 24.0% burden.
         */
        fun typicalFieldService(
            baseHourlyWage: Double = CustomerProfitabilityEngine.DEFAULT_HOURLY_LABOR_COST,
            includeDriveTimeInLabor: Boolean = true
        ): LaborBurdenConfig = LaborBurdenConfig(
            baseHourlyWage = baseHourlyWage,
            payrollTaxPercent = 9.5,
            workersCompPercent = 6.5,
            benefitsAndPtoPercent = 8.0,
            nonBillableTimeFactorPercent = 0.0,
            includeDriveTimeInLabor = includeDriveTimeInLabor
        )
    }
}

/**
 * Shared route transportation cost allocation policy across stops on the same technician day route.
 */
enum class RouteTransportAllocationMethod(val label: String, val shortLabel: String) {
    /**
     * Sum-preserving hybrid allocation:
     * - Shares depot outbound + return stem miles equally across all N stops on the route so
     *   Stop #1 is never unfairly penalized for the depot-to-cluster stem.
     * - Allocates half of each inter-stop leg to the two adjacent stops it connects, preserving
     *   marginal distance penalties for geographic outliers while guaranteeing
     *   `sum(allocatedMiles) == totalRouteMiles`.
     */
    SHARED_STEM_AND_MARGINAL("Shared Stem + Marginal Legs", "Shared Stem + Marginal"),

    /**
     * Divides total daily route round-trip mileage equally across all N stops (`totalRouteMiles / N`).
     */
    EQUAL_ROUTE_SHARE("Equal Route Share", "Equal Share")
}
