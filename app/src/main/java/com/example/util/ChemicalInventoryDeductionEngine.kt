package com.example.util

import com.example.data.model.ChemicalEntity
import com.example.data.model.ServiceReport
import com.example.data.model.Technician
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

enum class ServiceChemicalType(val displayLabel: String) {
    LIQUID_CHLORINE("Liquid Chlorine"),
    MURIATIC_ACID("Muriatic Acid"),
    TRICHLOR_TABS("Trichlor Tabs"),
    SHOCK("Cal-Hypo Shock"),
    BAKING_SODA("Sodium Bicarbonate"),
    SALT("Pool Salt"),
    ALGAECIDE("Algaecide")
}

data class ChemicalDeductionItem(
    val chemicalId: String,
    val chemicalName: String,
    val type: ServiceChemicalType,
    val location: String,
    val deltaQuantity: Double,
    val unit: String,
    val remainingQuantity: Double,
    val reorderThreshold: Double,
    val unitCost: Double,
    val totalCost: Double,
    val isLowStock: Boolean
)

data class ChemicalDeductionResult(
    val updatedChemicals: List<ChemicalEntity>,
    val items: List<ChemicalDeductionItem>,
    val resolvedTruck: String,
    val netCostDelta: Double
) {
    fun formatToastSummary(): String {
        if (items.isEmpty()) return ""
        val deducted = items.filter { it.deltaQuantity > 0.0 }
        val restored = items.filter { it.deltaQuantity < 0.0 }
        val parts = mutableListOf<String>()
        if (deducted.isNotEmpty()) {
            val top = deducted.take(2).joinToString(", ") { item ->
                "${ChemicalInventoryDeductionEngine.formatQuantity(item.deltaQuantity)} ${item.unit} ${item.type.displayLabel}"
            }
            val extra = if (deducted.size > 2) " +${deducted.size - 2} more" else ""
            val costStr = String.format(Locale.US, "$%.2f", deducted.sumOf { it.totalCost })
            val loc = deducted.first().location
            parts += "Deducted $top$extra from $loc ($costStr)"
        }
        if (restored.isNotEmpty()) {
            val top = restored.take(2).joinToString(", ") { item ->
                "+${ChemicalInventoryDeductionEngine.formatQuantity(abs(item.deltaQuantity))} ${item.unit} ${item.type.displayLabel}"
            }
            parts += "Adjusted back $top"
        }
        val lowAlerts = deducted.filter { it.isLowStock }
        if (lowAlerts.isNotEmpty()) {
            val firstLow = lowAlerts.first()
            parts += "LOW STOCK: ${firstLow.chemicalName} (${ChemicalInventoryDeductionEngine.formatQuantity(firstLow.remainingQuantity)} ${firstLow.unit} left)"
        }
        return parts.joinToString(" • ")
    }
}

data class TruckChemicalUsageSummary(
    val truckLocation: String,
    val technicianNames: List<String>,
    val reportCount: Int,
    val liquidChlorineGal: Double,
    val muriaticAcidGal: Double,
    val trichlorTabs: Int,
    val shockLbs: Double,
    val bakingSodaLbs: Double,
    val saltLbs: Double,
    val algaecideQt: Double,
    val totalChemicalCost: Double
) {
    val averageCostPerVisit: Double
        get() = if (reportCount > 0) totalChemicalCost / reportCount else 0.0
}

object ChemicalInventoryDeductionEngine {

    private val bagWeightRegex = Regex("""(\d+(?:\.\d+)?)\s*lb""", RegexOption.IGNORE_CASE)

    fun round2(value: Double): Double = round(value * 100.0) / 100.0

    fun formatQuantity(value: Double): String {
        val rounded = round2(value)
        return when {
            abs(rounded - rounded.toLong().toDouble()) < 0.005 -> rounded.toLong().toString()
            abs(rounded * 10.0 - round(rounded * 10.0)) < 0.005 -> String.format(Locale.US, "%.1f", rounded)
            else -> String.format(Locale.US, "%.2f", rounded)
        }
    }

    fun formatCurrency(value: Double): String = String.format(Locale.US, "$%.2f", value)

    fun defaultUnitCost(name: String, category: String, unit: String): Double {
        val n = name.lowercase(Locale.US)
        val c = category.lowercase(Locale.US)
        val u = unit.lowercase(Locale.US)
        return when (classifyChemicalType(name, category)) {
            ServiceChemicalType.LIQUID_CHLORINE -> when {
                u.contains("oz") -> 1.97 / 128.0
                u.contains("qt") || u.contains("quart") -> 1.97 / 4.0
                u.contains("jug") -> 4.93
                else -> 1.97 // SCP AAA-50-1010: $4.93 per 2.5-gal jug
            }
            ServiceChemicalType.MURIATIC_ACID -> when {
                u.contains("oz") -> 4.53 / 128.0
                u.contains("qt") || u.contains("quart") -> 4.53 / 4.0
                u.contains("case") || u.contains("cs") -> 18.11
                else -> 4.53 // SCP AAA-50-8602: $18.11 per 4/CS gal
            }
            ServiceChemicalType.TRICHLOR_TABS -> when {
                u.contains("lb") -> 3.30
                u.contains("bucket") || u.contains("pail") -> 165.00
                else -> 1.65
            }
            ServiceChemicalType.SHOCK -> when {
                u.contains("oz") -> 5.25 / 16.0
                else -> 5.25
            }
            ServiceChemicalType.BAKING_SODA -> when {
                u.contains("bag") -> 45.00
                u.contains("oz") -> 1.40 / 16.0
                else -> 1.40
            }
            ServiceChemicalType.SALT -> when {
                u.contains("bag") -> 6.60 // SCP AAA-50-3460: $6.60 per 40# bag
                else -> 0.17 // $6.60 / 40 lb
            }
            ServiceChemicalType.ALGAECIDE -> when {
                u.contains("gal") -> 64.00
                u.contains("oz") -> 18.00 / 32.0
                else -> 18.00
            }
            null -> when {
                n.contains("surface magic") || n.contains("jck-50-806") -> 6.77 // SCP JCK-50-806: $6.77/2oz btl
                n.contains("soda ash") || c.contains("ph") -> 2.20
                n.contains("cya") || n.contains("stabilizer") -> 3.50
                else -> 5.00
            }
        }
    }

    fun effectiveUnitCost(chem: ChemicalEntity): Double {
        return if (chem.unitCost > 0.0 && chem.unitCost.isFinite()) {
            chem.unitCost
        } else {
            defaultUnitCost(chem.name, chem.category, chem.unit)
        }
    }

    fun classifyChemicalType(name: String, category: String): ServiceChemicalType? {
        val n = name.lowercase(Locale.US)
        val c = category.lowercase(Locale.US)
        return when {
            n.contains("trichlor") || n.contains("tablet") || n.contains("tabs") || n.contains("puck") ->
                ServiceChemicalType.TRICHLOR_TABS
            n.contains("shock") || n.contains("cal-hypo") || n.contains("cal hypo") || n.contains("hypo") || c == "shock" ->
                ServiceChemicalType.SHOCK
            n.contains("liquid chlorine") || n.contains("chlorine") || n.contains("bleach") || n.contains("hypochlorite") ->
                ServiceChemicalType.LIQUID_CHLORINE
            (n.contains("muriatic") || n.contains("acid")) && !n.contains("cyanuric") && !n.contains("stabilizer") ->
                ServiceChemicalType.MURIATIC_ACID
            n.contains("bicarb") || n.contains("baking soda") || c.contains("alkalinity") ->
                ServiceChemicalType.BAKING_SODA
            n.contains("salt") || c == "salt" ->
                ServiceChemicalType.SALT
            n.contains("algaecide") || n.contains("algicide") || n.contains("poly") ->
                ServiceChemicalType.ALGAECIDE
            else -> null
        }
    }

    fun resolveTechnicianTruck(
        technicianName: String,
        technicians: List<Technician>,
        fallbackTruck: String = "Truck #1"
    ): String {
        val cleanName = technicianName.trim()
        if (cleanName.isBlank()) return fallbackTruck
        val exact = technicians.firstOrNull {
            it.name.trim().equals(cleanName, ignoreCase = true)
        }
        if (exact != null && exact.truckNumber.isNotBlank()) {
            return exact.truckNumber.trim()
        }
        val firstToken = cleanName.split(" ").firstOrNull().orEmpty()
        if (firstToken.length >= 2) {
            val firstMatches = technicians.filter {
                it.name.trim().split(" ").firstOrNull().equals(firstToken, ignoreCase = true) &&
                    it.truckNumber.isNotBlank()
            }
            if (firstMatches.size == 1) {
                return firstMatches.first().truckNumber.trim()
            }
        }
        return fallbackTruck
    }

    fun convertReportAmountToInventoryUnits(
        type: ServiceChemicalType,
        reportAmount: Double,
        inventoryUnit: String,
        saltBagWeightLbs: Int = 40
    ): Double {
        if (abs(reportAmount) < 1e-9) return 0.0
        val u = inventoryUnit.lowercase(Locale.US)
        return when (type) {
            ServiceChemicalType.LIQUID_CHLORINE,
            ServiceChemicalType.MURIATIC_ACID -> when {
                u.contains("oz") -> reportAmount
                u.contains("qt") || u.contains("quart") -> reportAmount / 32.0
                else -> reportAmount / 128.0 // Gallons
            }
            ServiceChemicalType.ALGAECIDE -> when {
                u.contains("oz") -> reportAmount
                u.contains("gal") -> reportAmount / 128.0
                else -> reportAmount / 32.0 // Quarts
            }
            ServiceChemicalType.TRICHLOR_TABS -> when {
                u.contains("tab") || u.contains("puck") -> reportAmount
                u.contains("bucket") || u.contains("pail") -> (reportAmount * 0.5) / 50.0
                u.contains("lb") -> reportAmount * 0.5
                else -> reportAmount
            }
            ServiceChemicalType.SHOCK -> when {
                u.contains("oz") -> reportAmount * 16.0
                u.contains("bag") -> {
                    val bagLbs = bagWeightRegex.find(u)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 1.0
                    reportAmount / bagLbs.coerceAtLeast(0.5)
                }
                else -> reportAmount // Lbs
            }
            ServiceChemicalType.BAKING_SODA -> when {
                u.contains("oz") -> reportAmount * 16.0
                u.contains("bag") -> {
                    val bagLbs = bagWeightRegex.find(u)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 50.0
                    reportAmount / bagLbs.coerceAtLeast(1.0)
                }
                else -> reportAmount // Lbs
            }
            ServiceChemicalType.SALT -> when {
                u.contains("bag") -> {
                    val bagLbs = bagWeightRegex.find(u)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                        ?: saltBagWeightLbs.coerceAtLeast(1).toDouble()
                    reportAmount / bagLbs.coerceAtLeast(1.0)
                }
                else -> reportAmount // Lbs
            }
        }
    }

    fun findBestInventoryItem(
        type: ServiceChemicalType,
        preferredTruck: String,
        inventory: List<ChemicalEntity>
    ): ChemicalEntity? {
        val matchingType = inventory.filter { classifyChemicalType(it.name, it.category) == type }
        if (matchingType.isEmpty()) return null
        val normTruck = preferredTruck.trim()
        return matchingType.firstOrNull { it.location.trim().equals(normTruck, ignoreCase = true) }
            ?: matchingType.firstOrNull { it.location.trim().equals("Truck #1", ignoreCase = true) && normTruck.isBlank() }
            ?: matchingType.firstOrNull { it.location.trim().equals("Warehouse", ignoreCase = true) }
            ?: matchingType.firstOrNull { it.location.trim().equals("Truck #1", ignoreCase = true) }
            ?: matchingType.first()
    }

    fun computeDeductionPlan(
        previousReport: ServiceReport?,
        newReport: ServiceReport,
        inventory: List<ChemicalEntity>,
        technicians: List<Technician>,
        saltBagWeightLbs: Int = 40,
        nowMillis: Long = System.currentTimeMillis()
    ): ChemicalDeductionResult {
        val resolvedTruck = resolveTechnicianTruck(newReport.technicianName, technicians)
        val deltas = listOf(
            ServiceChemicalType.LIQUID_CHLORINE to (newReport.liquidChlorineOz - (previousReport?.liquidChlorineOz ?: 0.0)),
            ServiceChemicalType.MURIATIC_ACID to (newReport.muriaticAcidOz - (previousReport?.muriaticAcidOz ?: 0.0)),
            ServiceChemicalType.TRICHLOR_TABS to (newReport.trichlorTabsCount - (previousReport?.trichlorTabsCount ?: 0)).toDouble(),
            ServiceChemicalType.SHOCK to (newReport.shockLbs - (previousReport?.shockLbs ?: 0.0)),
            ServiceChemicalType.BAKING_SODA to (newReport.bakingSodaLbs - (previousReport?.bakingSodaLbs ?: 0.0)),
            ServiceChemicalType.SALT to (newReport.saltLbs - (previousReport?.saltLbs ?: 0.0)),
            ServiceChemicalType.ALGAECIDE to (newReport.algaecideOz - (previousReport?.algaecideOz ?: 0.0))
        )

        val workingById = inventory.associateBy { it.id }.toMutableMap()
        val updatedById = linkedMapOf<String, ChemicalEntity>()
        val deductionItems = mutableListOf<ChemicalDeductionItem>()

        for ((type, rawDelta) in deltas) {
            if (abs(rawDelta) < 1e-6) continue
            val target = findBestInventoryItem(type, resolvedTruck, workingById.values.toList()) ?: continue
            val deltaUnits = round2(convertReportAmountToInventoryUnits(type, rawDelta, target.unit, saltBagWeightLbs))
            if (abs(deltaUnits) < 0.005) continue

            val newQty = round2(maxOf(0.0, target.quantity - deltaUnits))
            val unitCost = effectiveUnitCost(target)
            val totalCost = round2(deltaUnits * unitCost)
            val updatedEntity = target.copy(
                quantity = newQty,
                lastRestocked = nowMillis
            )
            workingById[target.id] = updatedEntity
            updatedById[target.id] = updatedEntity
            deductionItems += ChemicalDeductionItem(
                chemicalId = target.id,
                chemicalName = target.name,
                type = type,
                location = target.location.ifBlank { resolvedTruck },
                deltaQuantity = deltaUnits,
                unit = target.unit,
                remainingQuantity = newQty,
                reorderThreshold = target.reorderThreshold,
                unitCost = unitCost,
                totalCost = totalCost,
                isLowStock = newQty <= target.reorderThreshold
            )
        }

        return ChemicalDeductionResult(
            updatedChemicals = updatedById.values.toList(),
            items = deductionItems,
            resolvedTruck = resolvedTruck,
            netCostDelta = round2(deductionItems.sumOf { it.totalCost })
        )
    }

    fun computeReportChemicalCost(
        report: ServiceReport,
        inventory: List<ChemicalEntity>,
        technicians: List<Technician>,
        saltBagWeightLbs: Int = 40
    ): Double {
        val truck = resolveTechnicianTruck(report.technicianName, technicians)
        val usages = listOf(
            ServiceChemicalType.LIQUID_CHLORINE to report.liquidChlorineOz,
            ServiceChemicalType.MURIATIC_ACID to report.muriaticAcidOz,
            ServiceChemicalType.TRICHLOR_TABS to report.trichlorTabsCount.toDouble(),
            ServiceChemicalType.SHOCK to report.shockLbs,
            ServiceChemicalType.BAKING_SODA to report.bakingSodaLbs,
            ServiceChemicalType.SALT to report.saltLbs,
            ServiceChemicalType.ALGAECIDE to report.algaecideOz
        )
        var total = 0.0
        for ((type, amount) in usages) {
            if (amount <= 0.0) continue
            val matched = findBestInventoryItem(type, truck, inventory)
            val unit = matched?.unit ?: defaultUnitForType(type)
            val unitsUsed = convertReportAmountToInventoryUnits(type, amount, unit, saltBagWeightLbs)
            val costPerUnit = matched?.let { effectiveUnitCost(it) }
                ?: defaultUnitCost(type.displayLabel, "", unit)
            total += unitsUsed * costPerUnit
        }
        return round2(total)
    }

    fun computeTotalInventoryValue(inventory: List<ChemicalEntity>): Double {
        return round2(inventory.sumOf { maxOf(0.0, it.quantity) * effectiveUnitCost(it) })
    }

    fun computeTruckUsageBreakdown(
        reports: List<ServiceReport>,
        inventory: List<ChemicalEntity>,
        technicians: List<Technician>,
        saltBagWeightLbs: Int = 40
    ): List<TruckChemicalUsageSummary> {
        val grouped = linkedMapOf<String, MutableList<ServiceReport>>()
        for (rep in reports) {
            val truck = resolveTechnicianTruck(rep.technicianName, technicians)
            grouped.getOrPut(truck) { mutableListOf() }.add(rep)
        }
        return grouped.map { (truck, reps) ->
            val techNames = reps.map { it.technicianName.trim() }.filter { it.isNotBlank() }.distinct().sorted()
            TruckChemicalUsageSummary(
                truckLocation = truck,
                technicianNames = techNames,
                reportCount = reps.size,
                liquidChlorineGal = round2(reps.sumOf { it.liquidChlorineOz } / 128.0),
                muriaticAcidGal = round2(reps.sumOf { it.muriaticAcidOz } / 128.0),
                trichlorTabs = reps.sumOf { it.trichlorTabsCount },
                shockLbs = round2(reps.sumOf { it.shockLbs }),
                bakingSodaLbs = round2(reps.sumOf { it.bakingSodaLbs }),
                saltLbs = round2(reps.sumOf { it.saltLbs }),
                algaecideQt = round2(reps.sumOf { it.algaecideOz } / 32.0),
                totalChemicalCost = round2(
                    reps.sumOf { computeReportChemicalCost(it, inventory, technicians, saltBagWeightLbs) }
                )
            )
        }.sortedByDescending { it.totalChemicalCost }
    }

    fun buildStandardTruckLoadout(
        truckLocation: String,
        tenantId: String,
        existingInventory: List<ChemicalEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<ChemicalEntity> {
        val cleanLoc = truckLocation.trim().ifBlank { "Truck #1" }
        val existingOnTruck = existingInventory.filter {
            it.location.trim().equals(cleanLoc, ignoreCase = true)
        }
        val existingTypes = existingOnTruck.mapNotNull { classifyChemicalType(it.name, it.category) }.toSet()
        val slug = cleanLoc.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "truck" }

        val template = listOf(
            Triple(ServiceChemicalType.LIQUID_CHLORINE, "Liquid Chlorine (12.5%)", "Sanitizer") to Triple(14.0, "Gallons", 4.0 to 1.97),
            Triple(ServiceChemicalType.MURIATIC_ACID, "31.45% Muriatic Acid", "pH Balancer") to Triple(8.0, "Gallons", 2.0 to 4.53),
            Triple(ServiceChemicalType.TRICHLOR_TABS, "3\" Trichlor Tablets", "Sanitizer") to Triple(100.0, "Tabs", 25.0 to 1.65),
            Triple(ServiceChemicalType.SHOCK, "Cal-Hypo 73% Shock", "Shock") to Triple(20.0, "Lbs", 5.0 to 5.25),
            Triple(ServiceChemicalType.BAKING_SODA, "Sodium Bicarbonate", "Alkalinity") to Triple(25.0, "Lbs", 8.0 to 1.40),
            Triple(ServiceChemicalType.SALT, "Pure Pool Solar Salt", "Salt") to Triple(6.0, "Bags (40lb)", 2.0 to 6.60),
            Triple(ServiceChemicalType.ALGAECIDE, "60% Poly Algaecide", "Specialty") to Triple(4.0, "Quarts", 1.0 to 18.00)
        )

        return template.mapIndexedNotNull { idx, (meta, specs) ->
            val (type, name, category) = meta
            if (type in existingTypes) return@mapIndexedNotNull null
            val (qty, unit, threshCost) = specs
            val (threshold, defaultCost) = threshCost
            val donor = existingInventory.firstOrNull { classifyChemicalType(it.name, it.category) == type }
            ChemicalEntity(
                id = "chem_${slug}_${idx + 1}",
                name = donor?.name ?: name,
                category = donor?.category ?: category,
                quantity = qty,
                unit = donor?.unit ?: unit,
                reorderThreshold = threshold,
                location = cleanLoc,
                unitCost = donor?.unitCost?.takeIf { it > 0.0 } ?: defaultCost,
                tenantId = tenantId,
                lastRestocked = nowMillis
            )
        }
    }

    private fun defaultUnitForType(type: ServiceChemicalType): String = when (type) {
        ServiceChemicalType.LIQUID_CHLORINE -> "Gallons"
        ServiceChemicalType.MURIATIC_ACID -> "Gallons"
        ServiceChemicalType.TRICHLOR_TABS -> "Tabs"
        ServiceChemicalType.SHOCK -> "Lbs"
        ServiceChemicalType.BAKING_SODA -> "Lbs"
        ServiceChemicalType.SALT -> "Bags (40lb)"
        ServiceChemicalType.ALGAECIDE -> "Quarts"
    }
}
