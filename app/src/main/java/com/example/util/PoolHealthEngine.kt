package com.example.util

import com.example.data.model.Customer
import com.example.data.model.ServiceReport
import com.example.data.model.WorkOrder
import com.example.ui.components.calculatePoolLsiValue
import kotlin.math.abs
import kotlin.math.roundToInt

enum class PoolHealthTier(val label: String) {
    PRISTINE("Pristine"),
    WATCH("Watch"),
    ATTENTION("Attention")
}

data class PoolWaterHealthScore(
    val customerId: String,
    val score: Int, // 0..100
    val grade: String, // A, B, C, D, F
    val tier: PoolHealthTier,
    val lsiValue: Double?,
    val daysSinceLastReport: Int?,
    val headlineReason: String,
    val avgMonthlyChemCostEstimate: Double
)

data class RoutePreFlightSummary(
    val totalStops: Int,
    val completedStops: Int,
    val totalGallons: Int,
    val estimatedChlorineGallons: Double,
    val estimatedAcidGallons: Double,
    val estimatedTabsCount: Int,
    val gateReadyCount: Int,
    val gateRequiredMissingCount: Int,
    val petWarningCount: Int,
    val openRepairsOnRouteCount: Int,
    val attentionPoolsCount: Int
)

/**
 * Computes deterministic, field-calibrated Pool Water Health Scores (0–100 / A–F)
 * and Morning Route Pre-Flight chemical & access readiness metrics directly from
 * live customer profiles, historical service reports, and active work orders.
 */
object PoolHealthEngine {

    private const val MILLIS_PER_DAY = 86_400_000L

    fun evaluateCustomerHealth(
        customer: Customer,
        reports: List<ServiceReport>,
        nowMillis: Long = System.currentTimeMillis()
    ): PoolWaterHealthScore {
        val custReports = reports
            .filter { it.customerId == customer.id }
            .sortedByDescending { it.serviceTimestamp }

        val latest = custReports.firstOrNull()
        if (latest == null) {
            return PoolWaterHealthScore(
                customerId = customer.id,
                score = 82,
                grade = "B",
                tier = PoolHealthTier.WATCH,
                lsiValue = null,
                daysSinceLastReport = null,
                headlineReason = "Awaiting baseline chemistry log",
                avgMonthlyChemCostEstimate = 0.0
            )
        }

        var score = 100
        val issues = mutableListOf<String>()

        val lsi = calculatePoolLsiValue(
            ph = latest.pH,
            alkalinity = latest.totalAlkalinity,
            calciumHardness = latest.calciumHardness,
            cyanuricAcid = latest.cyanuricAcid
        )

        // 1. Langelier Saturation Index (target -0.30..+0.30)
        val absLsi = abs(lsi)
        when {
            absLsi > 0.60 -> {
                score -= 22
                issues.add(if (lsi < 0) "Corrosive LSI" else "Scaling LSI")
            }
            absLsi > 0.30 -> {
                score -= 10
                issues.add(if (lsi < 0) "Slightly Corrosive" else "Slightly Scaling")
            }
        }

        // 2. Free Chlorine (target 2.0..5.0 ppm)
        when {
            latest.freeChlorine < 1.0 -> {
                score -= 25
                issues.add("Low Chlorine (${latest.freeChlorine} ppm)")
            }
            latest.freeChlorine < 2.0 -> {
                score -= 12
                issues.add("FC below 2.0 ppm")
            }
            latest.freeChlorine > 8.0 -> {
                score -= 8
                issues.add("High Chlorine")
            }
        }

        // 3. pH (target 7.2..7.8)
        when {
            latest.pH < 7.0 || latest.pH > 8.0 -> {
                score -= 18
                issues.add("pH out of range (${latest.pH})")
            }
            latest.pH < 7.2 || latest.pH > 7.8 -> {
                score -= 8
                issues.add("pH drift (${latest.pH})")
            }
        }

        // 4. Water clarity & algae risk
        val clarityLower = latest.waterClarity.trim().lowercase()
        when {
            clarityLower.contains("algae") || clarityLower.contains("green") -> {
                score -= 30
                issues.add("Algae Bloom Alert")
            }
            clarityLower.contains("cloudy") -> {
                score -= 14
                issues.add("Cloudy Water")
            }
        }

        // 5. Recency penalty (>10 days since service)
        val daysSince = ((nowMillis - latest.serviceTimestamp).coerceAtLeast(0L) / MILLIS_PER_DAY).toInt()
        if (daysSince > 14) {
            score -= 14
            issues.add("${daysSince}d since last test")
        } else if (daysSince > 9) {
            score -= 6
        }

        // Estimate monthly chemical spend from last up-to-4 visits
        val recentSlice = custReports.take(4)
        val avgVisitChemCost = if (recentSlice.isNotEmpty()) {
            recentSlice.map { r ->
                (r.liquidChlorineOz / 128.0) * 5.25 +
                    (r.muriaticAcidOz / 128.0) * 6.50 +
                    (r.trichlorTabsCount * 1.45) +
                    (r.shockLbs * 4.50) +
                    (r.bakingSodaLbs * 1.35) +
                    (r.saltLbs * 0.28) +
                    (r.algaecideOz * 0.45)
            }.average()
        } else 0.0
        val monthlyChemCost = (avgVisitChemCost * 4.33 * 100.0).roundToInt() / 100.0

        val clamped = score.coerceIn(20, 100)
        val grade = when {
            clamped >= 90 -> "A"
            clamped >= 80 -> "B"
            clamped >= 70 -> "C"
            clamped >= 60 -> "D"
            else -> "F"
        }
        val tier = when {
            clamped >= 85 -> PoolHealthTier.PRISTINE
            clamped >= 70 -> PoolHealthTier.WATCH
            else -> PoolHealthTier.ATTENTION
        }
        val headline = issues.firstOrNull() ?: "Sparkling balanced water"

        return PoolWaterHealthScore(
            customerId = customer.id,
            score = clamped,
            grade = grade,
            tier = tier,
            lsiValue = lsi,
            daysSinceLastReport = daysSince,
            headlineReason = headline,
            avgMonthlyChemCostEstimate = monthlyChemCost
        )
    }

    fun buildRoutePreFlightSummary(
        dayCustomers: List<Customer>,
        completedCustomerIds: Set<String>,
        allReports: List<ServiceReport>,
        activeWorkOrders: List<WorkOrder>,
        healthScores: Map<String, PoolWaterHealthScore> = emptyMap()
    ): RoutePreFlightSummary {
        val reportsByCust = allReports.groupBy { it.customerId }
        val activeWoCustomerIds = activeWorkOrders
            .filter {
                val st = it.status.trim().uppercase()
                st != "COMPLETED" && st != "BILLED" && st != "ARCHIVED" && st != "CANCELLED"
            }
            .map { it.customerId }
            .toSet()

        var totalGallons = 0
        var totalChlorineOz = 0.0
        var totalAcidOz = 0.0
        var totalTabs = 0
        var gateReadyCount = 0
        var petWarningCount = 0
        var openRepairsCount = 0
        var attentionPoolsCount = 0

        for (cust in dayCustomers) {
            totalGallons += cust.poolGallons.coerceAtLeast(0)
            if (cust.gateCode.isNotBlank()) gateReadyCount++
            val petNorm = cust.petWarning.trim().lowercase()
            if (petNorm.isNotBlank() && petNorm !in setOf("none", "no", "no pets", "n/a")) {
                petWarningCount++
            }
            if (cust.id in activeWoCustomerIds) {
                openRepairsCount++
            }
            val health = healthScores[cust.id] ?: evaluateCustomerHealth(cust, reportsByCust[cust.id].orEmpty())
            if (health.tier == PoolHealthTier.ATTENTION) {
                attentionPoolsCount++
            }

            // Skip already-completed stops for remaining truck chemical loadout, or use baseline if none left
            val isRemaining = cust.id !in completedCustomerIds
            if (isRemaining || completedCustomerIds.size == dayCustomers.size) {
                val recent = reportsByCust[cust.id].orEmpty()
                    .sortedByDescending { it.serviceTimestamp }
                    .take(3)
                if (recent.isNotEmpty()) {
                    val avgCl = recent.map { it.liquidChlorineOz }.average().coerceAtLeast(32.0)
                    val avgAcid = recent.map { it.muriaticAcidOz }.average().coerceAtLeast(8.0)
                    val avgTabs = recent.map { it.trichlorTabsCount }.average().roundToInt()
                    totalChlorineOz += avgCl
                    totalAcidOz += avgAcid
                    totalTabs += if (cust.poolType.contains("salt", ignoreCase = true)) 0 else avgTabs.coerceAtLeast(1)
                } else {
                    val scale = (cust.poolGallons.coerceAtLeast(8000) / 15000.0)
                    totalChlorineOz += if (cust.poolType.contains("salt", ignoreCase = true)) 24.0 * scale else 64.0 * scale
                    totalAcidOz += 16.0 * scale
                    totalTabs += if (cust.poolType.contains("salt", ignoreCase = true)) 0 else 2
                }
            }
        }

        // Add 15% field safety buffer for UV/heat demand
        val clGallons = ((totalChlorineOz * 1.15) / 128.0 * 10.0).roundToInt() / 10.0
        val acidGallons = ((totalAcidOz * 1.15) / 128.0 * 10.0).roundToInt() / 10.0

        return RoutePreFlightSummary(
            totalStops = dayCustomers.size,
            completedStops = completedCustomerIds.size,
            totalGallons = totalGallons,
            estimatedChlorineGallons = clGallons,
            estimatedAcidGallons = acidGallons,
            estimatedTabsCount = totalTabs,
            gateReadyCount = gateReadyCount,
            gateRequiredMissingCount = (dayCustomers.size - gateReadyCount).coerceAtLeast(0),
            petWarningCount = petWarningCount,
            openRepairsOnRouteCount = openRepairsCount,
            attentionPoolsCount = attentionPoolsCount
        )
    }
}
