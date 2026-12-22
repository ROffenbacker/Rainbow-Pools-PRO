package com.example.util

import com.example.data.model.ChemicalEntity
import com.example.data.model.CompanyBranding
import com.example.data.model.EmailConfig
import com.example.data.model.EquipmentCategory
import com.example.data.model.EstimateApprovalStatus
import com.example.data.model.EstimateLineItem
import com.example.data.model.Invoice
import com.example.data.model.JobProfitabilityVariance
import com.example.data.model.JobProfitabilityVarianceStatus
import com.example.data.model.PartReservationStatus
import com.example.data.model.PoolEquipment
import com.example.data.model.PortfolioEstimatingVarianceSummary
import com.example.data.model.RepairEstimateBreakdown
import com.example.data.model.RepairEstimateCalculation
import com.example.data.model.SupplierCatalogItem
import com.example.data.model.WorkOrder
import java.security.MessageDigest
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

/**
 * Recommended supplier catalog item enriched with live warehouse/truck inventory availability
 * and relevance match reason against the customer's equipment asset.
 */
data class SupplierRecommendation(
    val catalogItem: SupplierCatalogItem,
    val inStockQuantity: Double = 0.0,
    val matchedInventoryId: String = "",
    val stockLocation: String = "",
    val matchReason: String = ""
) {
    val isInStock: Boolean get() = inStockQuantity >= 1.0
}

/**
 * Deterministic plan describing inventory quantity adjustments when reserving or releasing
 * equipment and replacement parts for an approved repair estimate.
 */
data class EquipmentReservationPlan(
    val updatedLineItems: List<EstimateLineItem>,
    val inventoryAdjustments: List<ChemicalEntity>,
    val reservationReference: String,
    val reservedInStockCount: Int,
    val onSupplierOrderCount: Int,
    val summaryMessage: String
)

/**
 * Core pricing, supplier catalog matching, inventory reservation, and quote formatting engine
 * powering the end-to-end Intelligent Estimating workflow:
 * Equipment Database -> Supplier Pricing -> Margin Calculator -> Digital Signature Approval ->
 * Inventory Reservation -> Repair Dispatch -> Invoicing.
 */
object IntelligentEstimatingEngine {

    const val DEFAULT_PARTS_COST = 650.0
    const val DEFAULT_LABOR_HOURS = 2.5
    const val DEFAULT_HOURLY_LABOR_COST = 45.0
    const val DEFAULT_ADDITIONAL_EXPENSES = 35.0
    const val DEFAULT_TARGET_MARGIN_PERCENT = 35.0

    const val MAX_MARGIN_PERCENT = 85.0
    const val MIN_MARGIN_PERCENT = 0.0

    /**
     * Wholesale supplier pricing catalog across major pool equipment manufacturers and distributors
     * (SCP Distributors / PoolCorp, Heritage Pool Supply, HornerXpress, Leslie's Pro).
     */
    val SUPPLIER_CATALOG: List<SupplierCatalogItem> = listOf(
        // Pumps & Motors
        SupplierCatalogItem(
            id = "sup_pump_vs_std",
            sku = "PEN-011075",
            name = "Pentair IntelliFlo3 VSF 3.0 HP Variable-Speed Pump",
            equipmentCategory = EquipmentCategory.PUMP,
            manufacturer = "Pentair",
            supplierName = "SCP Distributors",
            wholesaleCost = 1485.0,
            typicalLaborHours = 3.0,
            leadTimeDays = 1,
            isFullReplacement = true,
            notes = "Includes unions & relay control; 3-yr pro warranty"
        ),
        SupplierCatalogItem(
            id = "sup_pump_superflo_vst",
            sku = "PEN-342002",
            name = "Pentair SuperFlo VST 1.5 HP Variable-Speed Pump",
            equipmentCategory = EquipmentCategory.PUMP,
            manufacturer = "Pentair",
            supplierName = "SCP Distributors",
            wholesaleCost = 920.0,
            typicalLaborHours = 2.5,
            leadTimeDays = 1,
            isFullReplacement = true,
            notes = "Direct drop-in replacement for single-speed residential pumps"
        ),
        SupplierCatalogItem(
            id = "sup_pump_hayward_tristar",
            sku = "HAY-SP32950VSP",
            name = "Hayward TriStar VS 950 2.7 HP Pump",
            equipmentCategory = EquipmentCategory.PUMP,
            manufacturer = "Hayward",
            supplierName = "Heritage Pool Supply",
            wholesaleCost = 1390.0,
            typicalLaborHours = 3.0,
            leadTimeDays = 1,
            isFullReplacement = true,
            notes = "Chemical-resistant Viton seal & digital control interface"
        ),
        SupplierCatalogItem(
            id = "sup_pump_jandy_flopro",
            sku = "JAN-VSFHP270DV2A",
            name = "Jandy VS FloPro 2.7 HP Variable-Speed Pump",
            equipmentCategory = EquipmentCategory.PUMP,
            manufacturer = "Jandy",
            supplierName = "HornerXpress",
            wholesaleCost = 1340.0,
            typicalLaborHours = 2.5,
            leadTimeDays = 2,
            isFullReplacement = true,
            notes = "Dual-voltage 115V/230V with adjustable base"
        ),
        SupplierCatalogItem(
            id = "sup_pump_vs_motor_kit",
            sku = "CEN-EVQ225",
            name = "Century V-Green Evo 2.25 HP Variable-Speed Motor + Go-Kit",
            equipmentCategory = EquipmentCategory.PUMP,
            manufacturer = "Century / Regal",
            supplierName = "SCP Distributors",
            wholesaleCost = 650.0,
            typicalLaborHours = 2.5,
            leadTimeDays = 0,
            isFullReplacement = false,
            notes = "Motor swap + Viton shaft seal, diffuser & housing O-ring kit"
        ),
        SupplierCatalogItem(
            id = "sup_pump_shaft_seal_kit",
            sku = "USO-PS3865R",
            name = "Viton Salt-Rated Shaft Seal & Complete Pump Go-Kit",
            equipmentCategory = EquipmentCategory.PUMP,
            manufacturer = "US Seal / Aladdin",
            supplierName = "SCP Distributors",
            wholesaleCost = 68.0,
            typicalLaborHours = 1.5,
            leadTimeDays = 0,
            isFullReplacement = false,
            notes = "Prevents motor bearing failure from mechanical seal leaks"
        ),
        // Filters & Cartridges
        SupplierCatalogItem(
            id = "sup_filter_ccp420",
            sku = "PEN-160301",
            name = "Pentair Clean & Clear Plus 420 Sq Ft Cartridge Filter",
            equipmentCategory = EquipmentCategory.FILTER,
            manufacturer = "Pentair",
            supplierName = "SCP Distributors",
            wholesaleCost = 1140.0,
            typicalLaborHours = 3.0,
            leadTimeDays = 1,
            isFullReplacement = true,
            notes = "Complete fiberglass tank + 4 OEM cartridge elements"
        ),
        SupplierCatalogItem(
            id = "sup_filter_cart_4pk",
            sku = "PLE-PCC105-PAK4",
            name = "OEM-Grade 4-Pack Replacement Cartridge Set (420/425 Sq Ft)",
            equipmentCategory = EquipmentCategory.FILTER,
            manufacturer = "Pleatco / Pentair / Hayward",
            supplierName = "Heritage Pool Supply",
            wholesaleCost = 295.0,
            typicalLaborHours = 1.0,
            leadTimeDays = 0,
            isFullReplacement = false,
            notes = "Includes tank O-ring lube and pressure gauge inspection"
        ),
        SupplierCatalogItem(
            id = "sup_filter_multiport",
            sku = "PEN-261185",
            name = "2\" Multiport Backwash Valve Assembly + Union Kit",
            equipmentCategory = EquipmentCategory.FILTER,
            manufacturer = "Pentair / Hayward",
            supplierName = "SCP Distributors",
            wholesaleCost = 245.0,
            typicalLaborHours = 1.5,
            leadTimeDays = 0,
            isFullReplacement = false,
            notes = "Fixes waste-line bypass leaks and broken spider gaskets"
        ),
        // Heaters & Heat Pumps
        SupplierCatalogItem(
            id = "sup_heater_mastertemp400",
            sku = "PEN-462028",
            name = "Pentair MasterTemp 400k BTU Low-NOx Gas Heater",
            equipmentCategory = EquipmentCategory.HEATER,
            manufacturer = "Pentair",
            supplierName = "SCP Distributors",
            wholesaleCost = 2690.0,
            typicalLaborHours = 4.0,
            leadTimeDays = 2,
            isFullReplacement = true,
            notes = "Smart-ready cupro-nickel / heavy-duty exchanger"
        ),
        SupplierCatalogItem(
            id = "sup_heater_hayward_h400",
            sku = "HAY-H400FDN",
            name = "Hayward Universal H-Series H400FDN Gas Heater",
            equipmentCategory = EquipmentCategory.HEATER,
            manufacturer = "Hayward",
            supplierName = "Heritage Pool Supply",
            wholesaleCost = 2620.0,
            typicalLaborHours = 4.0,
            leadTimeDays = 2,
            isFullReplacement = true,
            notes = "Cupro-nickel standard heat exchanger for salt pools"
        ),
        SupplierCatalogItem(
            id = "sup_heater_igniter_kit",
            sku = "PEN-77707-0054",
            name = "Heater Igniter, Thermal Regulator & Flue Sensor Kit",
            equipmentCategory = EquipmentCategory.HEATER,
            manufacturer = "Pentair / Hayward / Jandy",
            supplierName = "HornerXpress",
            wholesaleCost = 195.0,
            typicalLaborHours = 1.5,
            leadTimeDays = 0,
            isFullReplacement = false,
            notes = "Resolves HLS/AGS/IFS ignition and temperature fault codes"
        ),
        // Salt Chlorinators
        SupplierCatalogItem(
            id = "sup_salt_ic40",
            sku = "PEN-520555",
            name = "Pentair IntelliChlor IC40 Replacement Salt Cell (40k Gal)",
            equipmentCategory = EquipmentCategory.SALT_CHLORINATOR,
            manufacturer = "Pentair",
            supplierName = "SCP Distributors",
            wholesaleCost = 885.0,
            typicalLaborHours = 1.0,
            leadTimeDays = 0,
            isFullReplacement = true,
            notes = "Direct swap with union O-rings and firmware verification"
        ),
        SupplierCatalogItem(
            id = "sup_salt_tcell15",
            sku = "HAY-W3T-CELL-15",
            name = "Hayward TurboCell T-Cell-15 Salt Cell (40k Gal)",
            equipmentCategory = EquipmentCategory.SALT_CHLORINATOR,
            manufacturer = "Hayward",
            supplierName = "Heritage Pool Supply",
            wholesaleCost = 790.0,
            typicalLaborHours = 1.0,
            leadTimeDays = 0,
            isFullReplacement = true,
            notes = "Includes cell calibration & salt verification"
        ),
        SupplierCatalogItem(
            id = "sup_salt_flow_switch",
            sku = "PEN-520736",
            name = "Salt Cell Flow Switch & Temperature Sensor Assembly",
            equipmentCategory = EquipmentCategory.SALT_CHLORINATOR,
            manufacturer = "Pentair / Hayward",
            supplierName = "SCP Distributors",
            wholesaleCost = 135.0,
            typicalLaborHours = 1.0,
            leadTimeDays = 0,
            isFullReplacement = false,
            notes = "Fixes false red No-Flow light on salt systems"
        ),
        // Automation, Valves & Lighting
        SupplierCatalogItem(
            id = "sup_auto_actuator",
            sku = "JAN-2444",
            name = "24V Motorized Valve Actuator (JVA / CVA-24)",
            equipmentCategory = EquipmentCategory.VALVE_ACTUATOR,
            manufacturer = "Jandy / Pentair / Hayward",
            supplierName = "HornerXpress",
            wholesaleCost = 175.0,
            typicalLaborHours = 1.0,
            leadTimeDays = 0,
            isFullReplacement = true,
            notes = "Replaces stripped spa/pool return or suction actuator"
        ),
        SupplierCatalogItem(
            id = "sup_auto_intellicenter",
            sku = "PEN-522047",
            name = "Pentair IntelliCenter Upgrade Kit (Wi-Fi Automation)",
            equipmentCategory = EquipmentCategory.AUTOMATION,
            manufacturer = "Pentair",
            supplierName = "SCP Distributors",
            wholesaleCost = 1260.0,
            typicalLaborHours = 3.5,
            leadTimeDays = 2,
            isFullReplacement = true,
            notes = "Upgrades EasyTouch/IntelliTouch to modern app control"
        ),
        SupplierCatalogItem(
            id = "sup_light_led",
            sku = "PEN-602128",
            name = "IntelliBrite Architectural LED Color Pool Light (50ft)",
            equipmentCategory = EquipmentCategory.LIGHTING,
            manufacturer = "Pentair",
            supplierName = "SCP Distributors",
            wholesaleCost = 740.0,
            typicalLaborHours = 2.0,
            leadTimeDays = 1,
            isFullReplacement = true,
            notes = "Includes junction box reseal & GFCI circuit test"
        ),
        // Plumbing & Install Materials
        SupplierCatalogItem(
            id = "sup_plumb_union_kit",
            sku = "CMP-21063-200",
            name = "2\" High-Temp Sweep Elbows, Pump Unions & Schedule-40 PVC Kit",
            equipmentCategory = EquipmentCategory.OTHER,
            manufacturer = "CMP / Spears",
            supplierName = "SCP Distributors",
            wholesaleCost = 85.0,
            typicalLaborHours = 1.0,
            leadTimeDays = 0,
            isFullReplacement = false,
            notes = "Standard pad replumbing, check valve & primer/cement kit"
        )
    )

    fun roundCents(value: Double): Double {
        if (!value.isFinite()) return 0.0
        return java.math.BigDecimal.valueOf(value)
            .setScale(2, java.math.RoundingMode.HALF_UP)
            .toDouble()
    }

    /**
     * Exact gross-margin repair estimate pricing engine:
     * - Labor Cost = installationLaborHours * hourlyLaborCost
     * - Total Job Cost = equipmentAndPartsCost + laborCost + additionalExpenses
     * - Suggested Selling Price = Total Job Cost / (1 - targetGrossMarginPercent / 100)
     * - Estimated Gross Profit = Suggested Selling Price - Total Job Cost
     * - Achieved Gross Margin = (Estimated Gross Profit / Suggested Selling Price) * 100
     *
     * Verified against the exact prototype benchmark:
     * parts=$650, hours=2.5, rate=$45, additional=$35, margin=35%
     * -> Total Job Cost = $797.50, Suggested Selling Price = $1,226.92,
     *    Estimated Gross Profit = $429.42, Gross Margin = 35.0%
     */
    fun calculateEstimate(
        equipmentAndPartsCost: Double,
        installationLaborHours: Double,
        hourlyLaborCost: Double,
        additionalExpenses: Double,
        targetGrossMarginPercent: Double
    ): RepairEstimateCalculation {
        val safeParts = equipmentAndPartsCost.takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0
        val safeHours = installationLaborHours.takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0
        val safeHourly = hourlyLaborCost.takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0
        val safeExpenses = additionalExpenses.takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0
        val safeMargin = targetGrossMarginPercent.takeIf { it.isFinite() }
            ?.coerceIn(MIN_MARGIN_PERCENT, MAX_MARGIN_PERCENT) ?: DEFAULT_TARGET_MARGIN_PERCENT

        val laborCost = roundCents(safeHours * safeHourly)
        val totalJobCost = roundCents(safeParts + laborCost + safeExpenses)

        val divisor = (1.0 - (safeMargin / 100.0)).coerceAtLeast(0.05)
        val rawSellingPrice = if (totalJobCost <= 0.0) 0.0 else totalJobCost / divisor
        val suggestedSellingPrice = roundCents(rawSellingPrice)
        val estimatedGrossProfit = roundCents(suggestedSellingPrice - totalJobCost)
        val achievedGrossMargin = if (suggestedSellingPrice > 0.0) {
            round((estimatedGrossProfit / suggestedSellingPrice) * 1000.0) / 10.0
        } else {
            0.0
        }
        val markupPercent = if (totalJobCost > 0.0) {
            round((estimatedGrossProfit / totalJobCost) * 1000.0) / 10.0
        } else {
            0.0
        }

        return RepairEstimateCalculation(
            equipmentAndPartsCost = roundCents(safeParts),
            installationLaborHours = round(safeHours * 100.0) / 100.0,
            hourlyLaborCost = roundCents(safeHourly),
            laborCost = laborCost,
            additionalExpenses = roundCents(safeExpenses),
            targetGrossMarginPercent = round(safeMargin * 10.0) / 10.0,
            totalJobCost = totalJobCost,
            suggestedSellingPrice = suggestedSellingPrice,
            estimatedGrossProfit = estimatedGrossProfit,
            achievedGrossMarginPercent = achievedGrossMargin,
            markupPercent = markupPercent
        )
    }

    /**
     * Recommends ranked supplier equipment units & replacement parts for a customer's equipment
     * asset, incorporating custom replacement parts from [PoolEquipment.replacementPartsJson]
     * and live warehouse/truck inventory stock from [ChemicalEntity].
     */
    fun recommendCatalogForEquipment(
        equipment: PoolEquipment?,
        categoryHint: String = "",
        inventory: List<ChemicalEntity> = emptyList(),
        customSupplierItems: List<SupplierCatalogItem> = emptyList()
    ): List<SupplierRecommendation> {
        val targetCategory = equipment?.category?.takeIf { it.isNotBlank() }
            ?: inferEquipmentCategoryFromWorkOrder(categoryHint)
        val targetMfr = equipment?.manufacturer?.trim().orEmpty()
        val targetModel = equipment?.modelNumber?.trim().orEmpty()

        val recommendations = mutableListOf<SupplierRecommendation>()

        // 1. Surface any custom replacement parts recorded directly on this PoolEquipment asset first
        if (equipment != null) {
            val customParts = EquipmentProfileEngine.parseReplacementParts(equipment.replacementPartsJson)
            customParts.forEachIndexed { idx, part ->
                val matchedStock = findMatchingInventory(part.partName, part.partNumber, inventory)
                val estWholesale = matchedStock?.unitCost?.takeIf { it > 0.0 } ?: estimatePartCostFallback(part.partName)
                val customCatalog = SupplierCatalogItem(
                    id = "eq_part_${equipment.id}_$idx",
                    sku = part.partNumber.ifBlank { "OEM-${idx + 1}" },
                    name = part.partName,
                    equipmentCategory = equipment.category,
                    manufacturer = equipment.manufacturer.ifBlank { "OEM" },
                    supplierName = if (matchedStock != null) "Warehouse Stock (${matchedStock.location})" else "SCP Distributors",
                    wholesaleCost = estWholesale,
                    typicalLaborHours = 1.0,
                    leadTimeDays = if (matchedStock != null && matchedStock.quantity >= 1.0) 0 else 1,
                    isFullReplacement = false,
                    notes = part.notes.ifBlank { "Saved on customer equipment profile" }
                )
                recommendations += SupplierRecommendation(
                    catalogItem = customCatalog,
                    inStockQuantity = matchedStock?.quantity ?: 0.0,
                    matchedInventoryId = matchedStock?.id.orEmpty(),
                    stockLocation = matchedStock?.location.orEmpty(),
                    matchReason = "Saved on asset profile"
                )
            }
        }

        // 2. Merge custom tenant supplier SKUs / price overrides (matching SKUs override baseline pricing)
        val mergedCatalog = buildList {
            val overriddenSkus = customSupplierItems.map { it.sku.uppercase(Locale.US) }.filter { it.isNotBlank() }.toSet()
            addAll(customSupplierItems)
            SUPPLIER_CATALOG.forEach { base ->
                if (base.sku.uppercase(Locale.US) !in overriddenSkus) {
                    add(base)
                }
            }
        }

        // 3. Score and rank merged wholesale catalog items against asset category + brand + model
        val scored = mergedCatalog.map { item ->
            var score = 0
            val reasons = mutableListOf<String>()

            if (targetCategory.isNotBlank() && item.equipmentCategory.equals(targetCategory, ignoreCase = true)) {
                score += 60
                reasons += "Matches ${item.equipmentCategory}"
            }
            if (targetMfr.isNotBlank() && item.manufacturer.contains(targetMfr, ignoreCase = true)) {
                score += 35
                reasons += "$targetMfr OEM"
            }
            if (targetModel.isNotBlank()) {
                val modelTokens = targetModel.split(" ", "-", "/").filter { it.length >= 3 }
                if (modelTokens.any { tok -> item.name.contains(tok, ignoreCase = true) || item.sku.contains(tok, ignoreCase = true) }) {
                    score += 30
                    reasons += "Model match"
                }
            }
            val stockMatch = findMatchingInventory(item.name, item.sku, inventory)
            if (stockMatch != null && stockMatch.quantity >= 1.0) {
                score += 15
                reasons += "In stock (${stockMatch.location})"
            }
            Triple(score, item, Pair(stockMatch, reasons.joinToString(" • ")))
        }.sortedWith(compareByDescending<Triple<Int, SupplierCatalogItem, Pair<ChemicalEntity?, String>>> { it.first }
            .thenBy { it.second.wholesaleCost })

        scored.forEach { (_, item, meta) ->
            val (stockMatch, reason) = meta
            recommendations += SupplierRecommendation(
                catalogItem = item,
                inStockQuantity = stockMatch?.quantity ?: 0.0,
                matchedInventoryId = stockMatch?.id.orEmpty(),
                stockLocation = stockMatch?.location.orEmpty(),
                matchReason = reason.ifBlank { item.supplierName }
            )
        }

        return recommendations
    }

    /**
     * Converts a [SupplierRecommendation] into a concrete [EstimateLineItem].
     */
    fun toLineItem(
        recommendation: SupplierRecommendation,
        quantity: Int = 1
    ): EstimateLineItem {
        val cat = recommendation.catalogItem
        return EstimateLineItem(
            id = "li_${cat.id}_${System.currentTimeMillis() % 100000}",
            sku = cat.sku,
            title = cat.name,
            supplierName = cat.supplierName,
            quantity = quantity.coerceAtLeast(1),
            unitCost = cat.wholesaleCost,
            inventoryItemId = recommendation.matchedInventoryId,
            reservationStatus = PartReservationStatus.NOT_RESERVED,
            reservedLocation = recommendation.stockLocation
        )
    }

    /**
     * Builds an atomic equipment reservation plan:
     * - For each line item linked to (or matching) stocked inventory with sufficient quantity,
     *   marks [PartReservationStatus.RESERVED_IN_STOCK] and prepares the decremented [ChemicalEntity].
     * - For items not stocked locally, marks [PartReservationStatus.ON_SUPPLIER_ORDER] with supplier hold.
     */
    fun planEquipmentReservation(
        estimateId: String,
        lineItems: List<EstimateLineItem>,
        inventory: List<ChemicalEntity>,
        warehouseLocation: String = "Main Depot",
        nowMillis: Long = System.currentTimeMillis()
    ): EquipmentReservationPlan {
        val invById = inventory.associateBy { it.id }.toMutableMap()
        val adjustedIds = mutableSetOf<String>()
        var inStockCount = 0
        var supplierOrderCount = 0

        val updatedItems = lineItems.map { item ->
            if (item.reservationStatus == PartReservationStatus.RESERVED_IN_STOCK ||
                item.reservationStatus == PartReservationStatus.CONSUMED
            ) {
                inStockCount++
                return@map item
            }
            val matched = item.inventoryItemId.takeIf { it.isNotBlank() }?.let { invById[it] }
                ?: findMatchingInventory(item.title, item.sku, invById.values.toList())

            val neededQty = item.quantity.coerceAtLeast(1).toDouble()
            if (matched != null && matched.quantity >= neededQty) {
                val updatedStock = matched.copy(
                    quantity = roundCents((matched.quantity - neededQty).coerceAtLeast(0.0)),
                    lastRestocked = nowMillis
                )
                invById[matched.id] = updatedStock
                adjustedIds += matched.id
                inStockCount++
                item.copy(
                    inventoryItemId = matched.id,
                    reservationStatus = PartReservationStatus.RESERVED_IN_STOCK,
                    reservedLocation = matched.location.ifBlank { warehouseLocation }
                )
            } else {
                supplierOrderCount++
                item.copy(
                    reservationStatus = PartReservationStatus.ON_SUPPLIER_ORDER,
                    reservedLocation = item.supplierName.ifBlank { warehouseLocation }
                )
            }
        }

        val refSuffix = estimateId.takeLast(4).uppercase(Locale.US).ifBlank { (nowMillis % 10000).toString().padStart(4, '0') }
        val ref = "RES-$refSuffix"
        val adjustments = adjustedIds.mapNotNull { invById[it] }
        val summary = when {
            updatedItems.isEmpty() -> "Equipment hold $ref recorded at $warehouseLocation"
            inStockCount > 0 && supplierOrderCount > 0 ->
                "Reserved $inStockCount in-stock item(s) & placed $supplierOrderCount supplier order hold(s) ($ref)"
            inStockCount > 0 ->
                "Reserved $inStockCount stocked equipment/part item(s) ($ref)"
            else ->
                "Placed supplier reservation hold for $supplierOrderCount item(s) ($ref)"
        }

        return EquipmentReservationPlan(
            updatedLineItems = updatedItems,
            inventoryAdjustments = adjustments,
            reservationReference = ref,
            reservedInStockCount = inStockCount,
            onSupplierOrderCount = supplierOrderCount,
            summaryMessage = summary
        )
    }

    /**
     * Releases previously reserved in-stock line items back into available inventory.
     */
    fun planReservationRelease(
        lineItems: List<EstimateLineItem>,
        inventory: List<ChemicalEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<List<EstimateLineItem>, List<ChemicalEntity>> {
        val invById = inventory.associateBy { it.id }.toMutableMap()
        val adjustedIds = mutableSetOf<String>()

        val updatedItems = lineItems.map { item ->
            if (item.reservationStatus == PartReservationStatus.RESERVED_IN_STOCK && item.inventoryItemId.isNotBlank()) {
                val stock = invById[item.inventoryItemId]
                if (stock != null) {
                    val restored = stock.copy(
                        quantity = roundCents(stock.quantity + item.quantity.coerceAtLeast(1).toDouble()),
                        lastRestocked = nowMillis
                    )
                    invById[stock.id] = restored
                    adjustedIds += stock.id
                }
            }
            if (item.reservationStatus == PartReservationStatus.RESERVED_IN_STOCK ||
                item.reservationStatus == PartReservationStatus.ON_SUPPLIER_ORDER
            ) {
                item.copy(reservationStatus = PartReservationStatus.RELEASED)
            } else {
                item
            }
        }
        return updatedItems to adjustedIds.mapNotNull { invById[it] }
    }

    /**
     * Builds a concise, human-readable note block summarizing the estimate so legacy views,
     * route cards, and web admin stay completely synchronized.
     */
    fun buildWorkOrderNotesSummary(
        userNotes: String,
        breakdown: RepairEstimateBreakdown
    ): String {
        val cleaned = userNotes.lines()
            .filterNot { line ->
                val t = line.trim()
                t.startsWith("[ESTIMATE SUMMARY:") ||
                    t.startsWith("[EQUIPMENT RESERVED:") ||
                    t.startsWith("[DIGITAL SIGNATURE:")
            }
            .joinToString("\n")
            .trim()

        val fmt = NumberFormat.getCurrencyInstance(Locale.US)
        val parts = mutableListOf<String>()
        if (cleaned.isNotBlank()) parts += cleaned
        parts += "[ESTIMATE SUMMARY: Parts ${fmt.format(breakdown.equipmentAndPartsCost)} + Labor ${breakdown.installationLaborHours}h @ ${fmt.format(breakdown.hourlyLaborCost)}/hr + Addl ${fmt.format(breakdown.additionalExpenses)} • Cost ${fmt.format(breakdown.totalJobCost)} • Quote ${fmt.format(breakdown.suggestedSellingPrice)} (${breakdown.achievedGrossMarginPercent}% GM)]"
        if (breakdown.equipmentReserved) {
            parts += "[EQUIPMENT RESERVED: ${breakdown.reservationReference.ifBlank { "CONFIRMED" }} @ ${breakdown.reservedWarehouseLocation.ifBlank { breakdown.supplierName }}]"
        }
        if (breakdown.hasDigitalSignature) {
            val stamp = SimpleDateFormat("MMM d, yyyy h:mm a", Locale.US).format(Date(breakdown.signedAtMillis ?: System.currentTimeMillis()))
            val channel = breakdown.approvalChannel.ifBlank { "ON_SITE_SIGNATURE" }
            parts += "${CustomerPortalEngine.PORTAL_APPROVAL_MARKER} by ${breakdown.signedByName} on $stamp]"
            parts += "[DIGITAL SIGNATURE: ${breakdown.signedByName} ($channel) • $stamp]"
        }
        return parts.joinToString("\n")
    }

    /**
     * Formats an email-safe HTML Repair Estimate quote with itemized parts, labor, margin-derived
     * total, reservation status, and approval/signature confirmation block.
     */
    fun formatEstimateEmailHtml(
        workOrder: WorkOrder,
        breakdown: RepairEstimateBreakdown,
        companyName: String = EmailConfig.DEFAULT_SENDER_NAME,
        companyPhone: String = "(813) 701-4485",
        senderEmail: String = EmailConfig.DEFAULT_SENDER_EMAIL
    ): String {
        val currency = NumberFormat.getCurrencyInstance(Locale.US)
        val dateStr = SimpleDateFormat("MMMM d, yyyy", Locale.US).format(Date(breakdown.updatedAtMillis))
        val safeCompany = escapeHtml(companyName.ifBlank { EmailConfig.DEFAULT_SENDER_NAME })
        val safeCustomer = escapeHtml(workOrder.customerName.ifBlank { "Valued Customer" })
        val safeCategory = escapeHtml(workOrder.category)
        val safeEquipment = escapeHtml(breakdown.equipmentSummary.ifBlank { workOrder.equipmentSummary })
        val safePhone = escapeHtml(companyPhone.ifBlank { "(813) 701-4485" })
        val safeEmail = escapeHtml(senderEmail.ifBlank { EmailConfig.DEFAULT_SENDER_EMAIL })

        val lineItemsRows = if (breakdown.lineItems.isEmpty()) {
            """<tr><td style="width:72%;padding:10px 12px;border-bottom:1px solid #e2e8f0;font-size:13px;color:#0f172a;line-height:1.4;">Equipment &amp; Replacement Parts Package</td><td align="right" valign="top" style="width:28%;padding:10px 12px;border-bottom:1px solid #e2e8f0;font-size:13px;font-weight:700;color:#0f172a;text-align:right;white-space:nowrap;">Included</td></tr>"""
        } else {
            breakdown.lineItems.joinToString("") { item ->
                val skuBadge = if (item.sku.isNotBlank()) " <span style=\"color:#64748b;font-size:11px;\">(${escapeHtml(item.sku)})</span>" else ""
                val resTag = when (item.reservationStatus) {
                    PartReservationStatus.RESERVED_IN_STOCK -> " &bull; <span style=\"color:#047857;font-weight:700;\">Reserved In Stock</span>"
                    PartReservationStatus.ON_SUPPLIER_ORDER -> " &bull; <span style=\"color:#0369a1;font-weight:700;\">Supplier Hold</span>"
                    else -> ""
                }
                """<tr>
                    <td style="width:72%;padding:10px 12px;border-bottom:1px solid #e2e8f0;font-size:13px;color:#0f172a;line-height:1.4;"><strong>${escapeHtml(item.title)}</strong>$skuBadge<div style="font-size:11px;color:#64748b;margin-top:3px;line-height:1.35;">Qty ${item.quantity} &bull; ${escapeHtml(item.supplierName)}$resTag</div></td>
                    <td align="right" valign="top" style="width:28%;padding:10px 12px;border-bottom:1px solid #e2e8f0;font-size:13px;font-weight:700;color:#0f172a;text-align:right;white-space:nowrap;">Included</td>
                </tr>"""
            }
        }

        val approvalBanner = if (breakdown.hasDigitalSignature) {
            val signedDate = SimpleDateFormat("MMM d, yyyy 'at' h:mm a", Locale.US)
                .format(Date(breakdown.signedAtMillis ?: breakdown.updatedAtMillis))
            """<div style="margin-top:14px;padding:12px 14px;background:#ecfdf5;border:1px solid #10b981;border-radius:10px;color:#065f46;font-size:12.5px;line-height:1.45;">
                <strong>&#10003; Digitally Approved &amp; Signed</strong> by ${escapeHtml(breakdown.signedByName)} on $signedDate.
                ${if (breakdown.scheduledInstallDate.isNotBlank()) "<div style=\"margin-top:4px;\">Scheduled Installation: <strong>${escapeHtml(breakdown.scheduledInstallDate)}</strong></div>" else ""}
            </div>"""
        } else {
            """<div style="margin-top:14px;padding:12px 14px;background:#eff6ff;border:1px solid #38bdf8;border-radius:10px;color:#0c4a6e;font-size:12.5px;line-height:1.45;">
                <strong>Ready for Approval:</strong> Reply to this email or open your Customer Portal to digitally sign and authorize installation.
            </div>"""
        }

        return """
        <!DOCTYPE html>
        <html lang="en" xmlns="http://www.w3.org/1999/xhtml">
        <head>
          <meta charset="UTF-8"/>
          <meta name="viewport" content="width=device-width,initial-scale=1.0"/>
          <meta name="color-scheme" content="light dark"/>
          <meta name="supported-color-schemes" content="light dark"/>
          <title>$safeCategory — $safeCompany</title>
          <style>
            * { -webkit-print-color-adjust: exact !important; print-color-adjust: exact !important; box-sizing: border-box; }
            body { margin: 0; padding: 12px 6px; background-color: #0b1528; font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; color: #0f172a; }
            table { border-collapse: separate; border-spacing: 0; }
            @media only screen and (max-width: 520px) {
              body { padding: 4px 2px !important; }
              .proposal-shell { border-radius: 12px !important; }
              .banner-pad { padding: 18px 14px !important; }
              .content-pad { padding: 14px 12px !important; }
              .title-h2 { font-size: 20px !important; line-height: 1.25 !important; }
            }
          </style>
        </head>
        <body style="margin:0;padding:12px 6px;background-color:#0b1528;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;color:#0f172a;">
          <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" bgcolor="#0b1528" style="background-color:#0b1528;">
            <tr>
              <td align="center" style="padding:0;">
                <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" class="proposal-shell" style="max-width:580px;width:100%;margin:0 auto;background:#ffffff;border-radius:16px;overflow:hidden;border:1px solid #cbd5e1;">
                  <tr>
                    <td class="banner-pad" bgcolor="#0b2257" style="background:#0b2257;background:linear-gradient(155deg,#07193b 0%,#0b2257 60%,#0369a1 100%);padding:22px 20px;color:#ffffff;border-bottom:4px solid #0284c7;">
                      <div style="display:inline-block;background:rgba(255,255,255,0.15);border:1px solid rgba(255,255,255,0.28);color:#e0f2fe;border-radius:999px;padding:3px 10px;font-size:10px;font-weight:800;letter-spacing:1px;text-transform:uppercase;margin-bottom:8px;">
                        $safeCompany &bull; Equipment Repair Estimate
                      </div>
                      <h2 class="title-h2" style="margin:0 0 6px 0;font-size:22px;font-weight:900;color:#ffffff;line-height:1.24;">$safeCategory</h2>
                      <div style="font-size:13px;color:#e0f2fe;line-height:1.4;">Prepared for <strong>$safeCustomer</strong> &bull; $dateStr</div>
                      ${if (safeEquipment.isNotBlank()) "<div style=\"margin-top:8px;padding:6px 10px;background:rgba(255,255,255,0.14);border:1px solid rgba(255,255,255,0.22);border-radius:8px;font-size:12px;color:#f8fafc;\">Equipment Asset: <strong>$safeEquipment</strong></div>" else ""}
                    </td>
                  </tr>
                  <tr>
                    <td class="content-pad" style="padding:18px 20px;">
                      <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="border:1px solid #e2e8f0;border-radius:12px;overflow:hidden;width:100%;">
                        <tr style="background:#f1f5f9;">
                          <th align="left" style="width:72%;padding:10px 12px;font-size:11px;font-weight:800;text-transform:uppercase;letter-spacing:0.6px;color:#475569;">Scope &amp; Required Equipment</th>
                          <th align="right" style="width:28%;padding:10px 12px;font-size:11px;font-weight:800;text-transform:uppercase;letter-spacing:0.6px;color:#475569;text-align:right;white-space:nowrap;">Allocation</th>
                        </tr>
                        $lineItemsRows
                        <tr>
                          <td style="width:72%;padding:10px 12px;border-bottom:1px solid #e2e8f0;font-size:13px;color:#0f172a;line-height:1.4;"><strong>Certified Installation &amp; Commissioning Labor</strong><div style="font-size:11px;color:#64748b;margin-top:3px;line-height:1.35;">Estimated ${breakdown.installationLaborHours} hours on-site installation, plumbing &amp; leak-check</div></td>
                          <td align="right" valign="top" style="width:28%;padding:10px 12px;border-bottom:1px solid #e2e8f0;font-size:13px;font-weight:700;color:#0f172a;text-align:right;white-space:nowrap;">Included</td>
                        </tr>
                        <tr style="background:#f0fdf4;">
                          <td style="padding:14px 12px;font-size:14px;font-weight:800;color:#064e3b;line-height:1.3;">Total Estimate Price</td>
                          <td align="right" valign="middle" style="padding:14px 12px;font-size:20px;font-weight:900;color:#047857;text-align:right;white-space:nowrap;">${currency.format(breakdown.suggestedSellingPrice)}</td>
                        </tr>
                      </table>
                      <div style="margin-top:8px;font-size:11px;color:#64748b;">Excludes applicable sales taxes and unforeseen underground plumbing repairs.</div>
                      $approvalBanner
                      <hr style="border:none;border-top:1px solid #e2e8f0;margin:18px 0 14px 0;"/>
                      <div style="font-size:12px;color:#64748b;line-height:1.45;">Questions about this estimate? Call <strong>$safePhone</strong> or reply to <a href="mailto:$safeEmail" style="color:#0284c7;text-decoration:underline;">$safeEmail</a>.</div>
                    </td>
                  </tr>
                </table>
              </td>
            </tr>
          </table>
        </body>
        </html>
        """.trimIndent()
    }

    fun formatEstimatePlainText(
        workOrder: WorkOrder,
        breakdown: RepairEstimateBreakdown,
        companyName: String = EmailConfig.DEFAULT_SENDER_NAME,
        companyPhone: String = "(813) 701-4485"
    ): String {
        val currency = NumberFormat.getCurrencyInstance(Locale.US)
        return buildString {
            appendLine("${companyName.ifBlank { EmailConfig.DEFAULT_SENDER_NAME }} — Repair Estimate")
            appendLine("Customer: ${workOrder.customerName}")
            appendLine("Service: ${workOrder.category}")
            if (breakdown.equipmentSummary.isNotBlank()) {
                appendLine("Equipment: ${breakdown.equipmentSummary}")
            }
            appendLine("Installation Labor: ${breakdown.installationLaborHours} hrs")
            if (breakdown.lineItems.isNotEmpty()) {
                appendLine("Required Equipment & Parts:")
                breakdown.lineItems.forEach { item ->
                    appendLine(" - ${item.quantity}x ${item.title} (${item.sku.ifBlank { item.supplierName }})")
                }
            }
            appendLine("Total Estimate Price: ${currency.format(breakdown.suggestedSellingPrice)}")
            appendLine("Excludes applicable sales taxes.")
            if (breakdown.hasDigitalSignature) {
                appendLine("Approved & Signed by: ${breakdown.signedByName}")
            }
            if (breakdown.equipmentReserved) {
                appendLine("Equipment Reservation Ref: ${breakdown.reservationReference}")
            }
            if (breakdown.scheduledInstallDate.isNotBlank()) {
                appendLine("Scheduled Installation Date: ${breakdown.scheduledInstallDate}")
            }
            if (breakdown.proposalNumber.isNotBlank()) {
                appendLine("Proposal #: ${breakdown.proposalNumber}")
            }
            if (breakdown.proposalValidUntilDate.isNotBlank()) {
                appendLine("Valid Through: ${breakdown.proposalValidUntilDate}")
            }
            if (breakdown.warrantyTerms.isNotBlank()) {
                appendLine("Warranty: ${breakdown.warrantyTerms}")
            }
            appendLine("Questions? Call $companyPhone")
        }
    }

    /**
     * Generates a clean, customer-facing proposal reference code (e.g. PROP-2026-4821).
     */
    fun generateProposalNumber(
        estimateId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val year = SimpleDateFormat("yyyy", Locale.US).format(Date(nowMillis))
        val suffix = estimateId.filter { it.isLetterOrDigit() }.takeLast(4).uppercase(Locale.US)
            .ifBlank { ((nowMillis % 9000L) + 1000L).toString() }
        return "PROP-$year-$suffix"
    }

    /**
     * Computes a human-readable proposal expiration date N days from [nowMillis].
     */
    fun defaultValidUntilDate(
        validDays: Int = 14,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val targetMillis = nowMillis + validDays.coerceIn(1, 90) * 86_400_000L
        return SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(targetMillis))
    }

    /**
     * Produces a deterministic 16-char uppercase SHA-256 verification digest matching the
     * Cloud Customer Portal approval audit format.
     */
    fun computeSignatureDigest(
        workOrderId: String,
        customerId: String,
        signerName: String,
        signedAtMillis: Long
    ): String {
        val input = "$workOrderId|$customerId|${signerName.trim()}|$signedAtMillis"
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(16).uppercase(Locale.US)
    }

    /**
     * Marks reserved equipment/parts as CONSUMED upon work-order completion or billing.
     */
    fun markReservedItemsConsumed(lineItems: List<EstimateLineItem>): List<EstimateLineItem> =
        lineItems.map { item ->
            if (item.reservationStatus == PartReservationStatus.RESERVED_IN_STOCK ||
                item.reservationStatus == PartReservationStatus.ON_SUPPLIER_ORDER
            ) {
                item.copy(reservationStatus = PartReservationStatus.CONSUMED)
            } else {
                item
            }
        }

    /**
     * Calculates remaining balance due for final work-order invoicing after deducting any
     * linked deposit invoice so customers are never double-billed.
     */
    fun calculateBalanceDueAfterDeposit(
        workOrder: WorkOrder,
        invoices: List<Invoice>
    ): Pair<Double, Double> {
        val totalQuote = workOrder.estimateBreakdown?.suggestedSellingPrice?.takeIf { it > 0.0 }
            ?: workOrder.estimate.takeIf { it > 0.0 }
            ?: 125.0
        val depositId = workOrder.estimateBreakdown?.depositInvoiceId.orEmpty()
        val depositInv = depositId.takeIf { it.isNotBlank() }?.let { id ->
            invoices.firstOrNull { it.id == id }
        }
        val depositAmt = depositInv?.amount?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        val remaining = roundCents((totalQuote - depositAmt).coerceAtLeast(0.0))
        return remaining to roundCents(depositAmt)
    }

    /**
     * Builds a direct, self-contained Customer Portal "Sign, Approve & Pay" link so customers can tap
     * straight from Gmail/Apple Mail to review, digitally sign, approve, and pay their proposal deposit.
     */
    fun buildProposalApprovalUrl(
        workOrder: WorkOrder,
        breakdown: RepairEstimateBreakdown,
        branding: CompanyBranding,
        customerAddress: String = "",
        senderEmail: String = EmailConfig.DEFAULT_SENDER_EMAIL,
        stripeCheckoutUrl: String = "",
        portalBaseUrl: String = "https://rainbowpools.netlify.app/portal"
    ): String {
        val proposalNo = breakdown.proposalNumber.ifBlank {
            generateProposalNumber(breakdown.estimateId, breakdown.createdAtMillis)
        }
        val validUntil = breakdown.proposalValidUntilDate.ifBlank {
            defaultValidUntilDate(14, breakdown.createdAtMillis)
        }
        val depositPct = breakdown.depositPercent.coerceIn(10, 100)
        val total = roundCents(breakdown.suggestedSellingPrice.takeIf { it > 0.0 } ?: workOrder.estimate)
        val depositAmt = roundCents(total * (depositPct / 100.0))
        val balanceAmt = roundCents((total - depositAmt).coerceAtLeast(0.0))
        val itemsArr = org.json.JSONArray()
        breakdown.lineItems.take(12).forEach { item ->
            itemsArr.put(
                org.json.JSONObject().apply {
                    put("n", item.title.take(80))
                    put("q", item.quantity)
                }
            )
        }
        val payload = org.json.JSONObject().apply {
            put("p", proposalNo)
            put("w", workOrder.id)
            put("cn", workOrder.customerName.ifBlank { "Valued Customer" }.take(80))
            put("ca", customerAddress.trim().take(120))
            put("cat", workOrder.category.take(80))
            put("eq", breakdown.equipmentSummary.ifBlank { workOrder.equipmentSummary }.take(120))
            put("t", total)
            put("dp", depositPct)
            put("da", depositAmt)
            put("ba", balanceAmt)
            put("v", validUntil)
            put("wt", breakdown.warrantyTerms.ifBlank {
                "1-year installation workmanship warranty; manufacturer warranty applies to new OEM equipment."
            }.take(200))
            put("li", itemsArr)
            put("co", branding.companyName.ifBlank { EmailConfig.DEFAULT_SENDER_NAME }.take(80))
            put("ph", branding.supportPhone.ifBlank { "(813) 701-4485" }.take(32))
            put("em", branding.supportEmail.ifBlank { senderEmail.ifBlank { EmailConfig.DEFAULT_SENDER_EMAIL } }.take(100))
            put("pr", sanitizeHexColor(branding.primaryColorHex, "#0B2257"))
            if (stripeCheckoutUrl.startsWith("https://", ignoreCase = true)) {
                put("pay", stripeCheckoutUrl.trim())
            }
        }
        val encoded = encodeBase64UrlNoPadding(payload.toString().toByteArray(Charsets.UTF_8))
        return "$portalBaseUrl?proposal=$encoded"
    }

    /**
     * Formats a print/PDF/email-ready Professional Branded Proposal HTML document using
     * the tenant's live [CompanyBranding] colors, proposal metadata, warranty terms,
     * deposit schedule, and verified digital signature audit block.
     */
    fun formatBrandedProposalHtml(
        workOrder: WorkOrder,
        breakdown: RepairEstimateBreakdown,
        branding: CompanyBranding,
        customerAddress: String = "",
        senderEmail: String = EmailConfig.DEFAULT_SENDER_EMAIL,
        stripeCheckoutUrl: String = ""
    ): String {
        val currency = NumberFormat.getCurrencyInstance(Locale.US)
        val primaryHex = sanitizeHexColor(branding.primaryColorHex, "#0B2257")
        val accentHex = sanitizeHexColor(branding.secondaryColorHex, "#0284C7")
        val safeCompany = escapeHtml(branding.companyName.ifBlank { EmailConfig.DEFAULT_SENDER_NAME })
        val safePhone = escapeHtml(branding.supportPhone.ifBlank { "(813) 701-4485" })
        val safeEmail = escapeHtml(branding.supportEmail.ifBlank { senderEmail.ifBlank { EmailConfig.DEFAULT_SENDER_EMAIL } })
        val safeCustomer = escapeHtml(workOrder.customerName.ifBlank { "Valued Customer" })
        val safeAddress = escapeHtml(customerAddress.trim())
        val safeCategory = escapeHtml(workOrder.category)
        val safeEquipment = escapeHtml(breakdown.equipmentSummary.ifBlank { workOrder.equipmentSummary })
        val proposalNo = escapeHtml(breakdown.proposalNumber.ifBlank { generateProposalNumber(breakdown.estimateId, breakdown.createdAtMillis) })
        val validUntil = escapeHtml(breakdown.proposalValidUntilDate.ifBlank { defaultValidUntilDate(14, breakdown.createdAtMillis) })
        val warranty = escapeHtml(
            breakdown.warrantyTerms.ifBlank {
                "1-year installation workmanship warranty; manufacturer warranty applies to new OEM equipment."
            }
        )
        val depositPct = breakdown.depositPercent.coerceIn(10, 100)
        val depositAmt = roundCents(breakdown.suggestedSellingPrice * (depositPct / 100.0))
        val balanceAmt = roundCents((breakdown.suggestedSellingPrice - depositAmt).coerceAtLeast(0.0))
        val dateStr = SimpleDateFormat("MMMM d, yyyy", Locale.US).format(Date(breakdown.updatedAtMillis))
        val approvalUrl = escapeHtml(
            buildProposalApprovalUrl(
                workOrder = workOrder,
                breakdown = breakdown,
                branding = branding,
                customerAddress = customerAddress,
                senderEmail = senderEmail,
                stripeCheckoutUrl = stripeCheckoutUrl
            )
        )
        val ctaLabel = if (depositPct >= 100) {
            "Sign, Approve &amp; Pay (${currency.format(depositAmt)})"
        } else {
            "Sign, Approve &amp; Pay Deposit (${currency.format(depositAmt)})"
        }

        val lineItemsRows = if (breakdown.lineItems.isEmpty()) {
            """<tr><td style="width:72%;padding:10px 12px;border-bottom:1px solid #e2e8f0;font-size:13px;color:#0f172a;line-height:1.4;"><strong>Equipment &amp; Replacement Parts Package</strong></td><td align="right" valign="top" style="width:28%;padding:10px 12px;border-bottom:1px solid #e2e8f0;font-size:13px;font-weight:700;color:#0f172a;text-align:right;white-space:nowrap;">Included</td></tr>"""
        } else {
            breakdown.lineItems.joinToString("") { item ->
                val skuBadge = if (item.sku.isNotBlank()) " <span style=\"color:#64748b;font-size:11px;\">(${escapeHtml(item.sku)})</span>" else ""
                val resTag = when (item.reservationStatus) {
                    PartReservationStatus.RESERVED_IN_STOCK -> " &bull; <span style=\"color:#047857;font-weight:700;\">Reserved In Stock</span>"
                    PartReservationStatus.ON_SUPPLIER_ORDER -> " &bull; <span style=\"color:#0369a1;font-weight:700;\">Supplier Hold</span>"
                    PartReservationStatus.CONSUMED -> " &bull; <span style=\"color:#047857;font-weight:700;\">Installed</span>"
                    else -> ""
                }
                """<tr>
                    <td style="width:72%;padding:10px 12px;border-bottom:1px solid #e2e8f0;font-size:13px;color:#0f172a;line-height:1.4;"><strong>${escapeHtml(item.title)}</strong>$skuBadge<div style="font-size:11px;color:#64748b;margin-top:3px;line-height:1.35;">Qty ${item.quantity} &bull; ${escapeHtml(item.supplierName)}$resTag</div></td>
                    <td align="right" valign="top" style="width:28%;padding:10px 12px;border-bottom:1px solid #e2e8f0;font-size:13px;font-weight:700;color:#0f172a;text-align:right;white-space:nowrap;">Included</td>
                </tr>"""
            }
        }

        val signatureBlock = if (breakdown.hasDigitalSignature) {
            val signedDate = SimpleDateFormat("MMM d, yyyy 'at' h:mm a", Locale.US)
                .format(Date(breakdown.signedAtMillis ?: breakdown.updatedAtMillis))
            val digest = escapeHtml(
                breakdown.signatureVerificationDigest.ifBlank {
                    computeSignatureDigest(workOrder.id, workOrder.customerId, breakdown.signedByName, breakdown.signedAtMillis ?: breakdown.updatedAtMillis)
                }
            )
            """<div style="margin-top:14px;padding:12px 14px;background:#ecfdf5;border:1.5px solid #10b981;border-radius:10px;color:#065f46;font-size:12.5px;line-height:1.45;">
                <div style="font-weight:800;font-size:13.5px;color:#065f46;">&#10003; Customer Authorized &amp; Digitally Signed</div>
                <div style="margin-top:4px;">Signed by <strong>${escapeHtml(breakdown.signedByName)}</strong> on $signedDate</div>
                <div style="margin-top:4px;font-size:11px;color:#047857;word-break:break-all;">Verification Digest: <code style="background:#d1fae5;padding:1px 5px;border-radius:4px;font-size:10.5px;">$digest</code> &bull; Channel: ${escapeHtml(breakdown.approvalChannel.ifBlank { "ON_SITE_SIGNATURE" })}</div>
                ${if (breakdown.scheduledInstallDate.isNotBlank()) "<div style=\"margin-top:6px;font-weight:700;\">Scheduled Installation: ${escapeHtml(breakdown.scheduledInstallDate)}</div>" else ""}
            </div>"""
        } else {
            """<div style="margin-top:14px;padding:14px 16px;background:#f8fafc;border:1.5px solid #0284c7;border-radius:12px;color:#334155;font-size:12.5px;line-height:1.45;">
                <div style="font-weight:800;color:#0f172a;font-size:13.5px;">Customer Approval &amp; Authorization</div>
                <div style="margin-top:4px;">Tap below to review, digitally sign, approve, and pay your deposit online to authorize parts reservation and installation scheduling.</div>
                <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="margin-top:12px;">
                  <tr>
                    <td align="center" bgcolor="#059669" style="background-color:#059669;border-radius:10px;">
                      <a href="$approvalUrl" target="_blank" rel="noopener noreferrer" style="display:block;padding:13px 18px;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;font-size:14px;font-weight:800;color:#ffffff;text-decoration:none;text-align:center;">&#9997;&#65039; $ctaLabel &rarr;</a>
                    </td>
                  </tr>
                </table>
                <div style="margin-top:9px;text-align:center;font-size:11.5px;">
                  <a href="$approvalUrl" target="_blank" rel="noopener noreferrer" style="color:#0284c7;font-weight:700;text-decoration:underline;">Open Customer Portal to Sign, Approve &amp; Pay</a>
                </div>
                <div style="margin-top:8px;font-size:11px;color:#64748b;text-align:center;">Proposal valid through <strong>$validUntil</strong>.</div>
            </div>"""
        }

        return """
        <!DOCTYPE html>
        <html lang="en" xmlns="http://www.w3.org/1999/xhtml">
        <head>
          <meta charset="UTF-8"/>
          <meta name="viewport" content="width=device-width,initial-scale=1.0"/>
          <meta name="color-scheme" content="light dark"/>
          <meta name="supported-color-schemes" content="light dark"/>
          <title>$proposalNo — $safeCompany</title>
          <style>
            * { -webkit-print-color-adjust: exact !important; print-color-adjust: exact !important; box-sizing: border-box; }
            body { margin: 0; padding: 12px 6px; background-color: #0b1528; font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; color: #0f172a; }
            table { border-collapse: separate; border-spacing: 0; }
            @media only screen and (max-width: 520px) {
              body { padding: 4px 2px !important; }
              .proposal-shell { border-radius: 12px !important; }
              .banner-pad { padding: 18px 14px !important; }
              .content-pad { padding: 14px 12px !important; }
              .title-h1 { font-size: 20px !important; line-height: 1.25 !important; }
              .table-cell-pad { padding: 9px 10px !important; }
            }
          </style>
        </head>
        <body style="margin:0;padding:12px 6px;background-color:#0b1528;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;color:#0f172a;">
          <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" bgcolor="#0b1528" style="background-color:#0b1528;">
            <tr>
              <td align="center" style="padding:0;">
                <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" class="proposal-shell" style="max-width:580px;width:100%;margin:0 auto;background:#ffffff;border-radius:16px;overflow:hidden;border:1px solid #cbd5e1;">
                  <tr>
                    <td class="banner-pad" bgcolor="$primaryHex" style="background-color:$primaryHex;background:linear-gradient(155deg, $primaryHex 0%, #0369a1 100%);padding:22px 20px;color:#ffffff;border-bottom:4px solid $accentHex;">
                      <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="margin-bottom:8px;">
                        <tr>
                          <td align="left" valign="middle">
                            <span style="display:inline-block;background:rgba(255,255,255,0.18);border:1px solid rgba(255,255,255,0.32);color:#f0f9ff;border-radius:999px;padding:3px 10px;font-size:10px;font-weight:800;letter-spacing:1px;text-transform:uppercase;">
                              $safeCompany &bull; Official Repair Proposal
                            </span>
                          </td>
                          <td align="right" valign="middle">
                            <span style="display:inline-block;background:rgba(255,255,255,0.24);border:1px solid rgba(255,255,255,0.35);color:#ffffff;border-radius:6px;padding:3px 8px;font-size:11px;font-weight:800;letter-spacing:0.5px;">
                              $proposalNo
                            </span>
                          </td>
                        </tr>
                      </table>

                      <h1 class="title-h1" style="margin:0 0 10px 0;font-size:23px;font-weight:900;color:#ffffff;line-height:1.24;letter-spacing:-0.2px;">$safeCategory</h1>

                      <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" bgcolor="rgba(0,0,0,0.22)" style="background:rgba(0,0,0,0.22);border:1px solid rgba(255,255,255,0.20);border-radius:10px;">
                        <tr>
                          <td style="padding:10px 12px;text-align:left;">
                            <div style="font-size:13px;color:#f8fafc;line-height:1.45;">
                              Prepared for <strong style="color:#ffffff;">$safeCustomer</strong>
                              ${if (safeAddress.isNotBlank()) "<div style=\"margin-top:3px;font-size:12px;color:#e2e8f0;line-height:1.4;\">&#128205; $safeAddress</div>" else ""}
                            </div>
                            <div style="margin-top:6px;padding-top:6px;border-top:1px solid rgba(255,255,255,0.18);font-size:11.5px;color:#bae6fd;line-height:1.4;">
                              Issued: <strong style="color:#ffffff;">$dateStr</strong> &bull; Valid Until: <strong style="color:#ffffff;">$validUntil</strong>
                            </div>
                          </td>
                        </tr>
                      </table>

                      ${if (safeEquipment.isNotBlank()) "<div style=\"margin-top:8px;padding:7px 11px;background:rgba(255,255,255,0.15);border:1px solid rgba(255,255,255,0.28);border-radius:8px;font-size:12px;color:#f8fafc;line-height:1.35;\">Target Equipment Asset: <strong>$safeEquipment</strong></div>" else ""}
                    </td>
                  </tr>
                  <tr>
                    <td class="content-pad" style="padding:18px 20px;">
                      <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="border:1px solid #e2e8f0;border-radius:12px;overflow:hidden;width:100%;">
                        <tr style="background:#f1f5f9;">
                          <th align="left" style="width:72%;padding:10px 12px;font-size:11px;font-weight:800;text-transform:uppercase;letter-spacing:0.6px;color:#475569;">Scope of Work &amp; Equipment</th>
                          <th align="right" style="width:28%;padding:10px 12px;font-size:11px;font-weight:800;text-transform:uppercase;letter-spacing:0.6px;color:#475569;text-align:right;white-space:nowrap;">Allocation</th>
                        </tr>
                        $lineItemsRows
                        <tr>
                          <td class="table-cell-pad" style="width:72%;padding:10px 12px;border-bottom:1px solid #e2e8f0;font-size:13px;color:#0f172a;line-height:1.4;"><strong>Certified Installation, Plumbing &amp; Commissioning</strong><div style="font-size:11px;color:#64748b;margin-top:3px;line-height:1.35;">Estimated ${breakdown.installationLaborHours} hrs technician installation, pressure check &amp; startup test</div></td>
                          <td align="right" valign="top" class="table-cell-pad" style="width:28%;padding:10px 12px;border-bottom:1px solid #e2e8f0;font-size:13px;font-weight:700;color:#0f172a;text-align:right;white-space:nowrap;">Included</td>
                        </tr>
                        <tr style="background:#f0fdf4;">
                          <td class="table-cell-pad" style="padding:14px 12px;font-size:14px;font-weight:800;color:#064e3b;line-height:1.3;">
                            Total Proposal Investment
                            <div style="font-size:11px;font-weight:500;color:#047857;margin-top:2px;">Complete equipment, parts, labor &amp; warranty</div>
                          </td>
                          <td align="right" valign="middle" class="table-cell-pad" style="padding:14px 12px;font-size:21px;font-weight:900;color:#047857;text-align:right;white-space:nowrap;">${currency.format(breakdown.suggestedSellingPrice)}</td>
                        </tr>
                      </table>

                      <div style="margin-top:14px;padding:12px 14px;background:#f8fafc;border:1px solid #e2e8f0;border-radius:10px;font-size:12px;color:#334155;line-height:1.5;">
                        <div><strong>Payment Schedule:</strong> $depositPct% Equipment Deposit (${currency.format(depositAmt)}) upon approval &bull; Balance (${currency.format(balanceAmt)}) due upon completion.</div>
                        <div style="margin-top:5px;"><strong>Warranty Coverage:</strong> $warranty</div>
                        <div style="margin-top:4px;font-size:11px;color:#64748b;">Excludes applicable sales taxes and unforeseen underground plumbing repairs.</div>
                      </div>

                      $signatureBlock

                      <hr style="border:none;border-top:1px solid #e2e8f0;margin:18px 0 14px 0;"/>
                      <div style="font-size:12px;color:#64748b;line-height:1.45;">Questions? Contact <strong>$safeCompany</strong> at <strong>$safePhone</strong> or <a href="mailto:$safeEmail" style="color:$accentHex;text-decoration:underline;">$safeEmail</a>.</div>
                    </td>
                  </tr>
                </table>
              </td>
            </tr>
          </table>
        </body>
        </html>
        """.trimIndent()
    }

    /**
     * Computes deterministic Actual vs. Estimated Job Profitability variance for a single [WorkOrder].
     * Clearly distinguishes estimated projections from realized post-installation job costs & billed revenue.
     */
    fun calculateJobProfitabilityVariance(
        workOrder: WorkOrder,
        invoices: List<Invoice> = emptyList()
    ): JobProfitabilityVariance {
        val eb = workOrder.estimateBreakdown
        val estRevenue = roundCents(eb?.suggestedSellingPrice?.takeIf { it > 0.0 } ?: workOrder.estimate.coerceAtLeast(0.0))
        val estParts = roundCents(eb?.equipmentAndPartsCost ?: 0.0)
        val estHours = eb?.installationLaborHours ?: 0.0
        val estHourly = eb?.hourlyLaborCost ?: DEFAULT_HOURLY_LABOR_COST
        val estLabor = roundCents(estHours * estHourly)
        val estExpenses = roundCents(eb?.additionalExpenses ?: 0.0)
        val estTotalCost = roundCents(eb?.totalJobCost?.takeIf { it > 0.0 } ?: (estParts + estLabor + estExpenses))
        val estProfit = roundCents(estRevenue - estTotalCost)
        val estMargin = if (estRevenue > 0.0) round((estProfit / estRevenue) * 1000.0) / 10.0 else 0.0

        val hasActuals = eb?.hasRecordedActuals == true
        val linkedInvoiceSum = if (eb != null) {
            val ids = setOf(eb.linkedInvoiceId, eb.depositInvoiceId).filter { it.isNotBlank() }.toSet()
            invoices.filter { it.id in ids }.sumOf { it.amount }.takeIf { it > 0.0 }
        } else null

        val actRevenue = roundCents(eb?.actualBilledRevenue ?: linkedInvoiceSum ?: estRevenue)
        val actParts = roundCents(eb?.actualPartsCost ?: estParts)
        val actHours = eb?.actualLaborHours ?: estHours
        val actHourly = eb?.actualHourlyLaborCost ?: estHourly
        val actLabor = roundCents(actHours * actHourly)
        val actExpenses = roundCents(eb?.actualAdditionalExpenses ?: estExpenses)
        val actTotalCost = roundCents(actParts + actLabor + actExpenses)
        val actProfit = roundCents(actRevenue - actTotalCost)
        val actMargin = if (actRevenue > 0.0) round((actProfit / actRevenue) * 1000.0) / 10.0 else 0.0

        val costVarDollars = roundCents(actTotalCost - estTotalCost)
        val costVarPct = if (estTotalCost > 0.0) round((costVarDollars / estTotalCost) * 1000.0) / 10.0 else 0.0
        val profitVarDollars = roundCents(actProfit - estProfit)
        val marginVarPts = round((actMargin - estMargin) * 10.0) / 10.0

        val partsDelta = actParts - estParts
        val laborDelta = actLabor - estLabor
        val expDelta = actExpenses - estExpenses
        val driver = when {
            !hasActuals -> "Awaiting Actuals"
            partsDelta <= 0.0 && laborDelta <= 0.0 && expDelta <= 0.0 -> "Under Budget"
            partsDelta >= laborDelta && partsDelta >= expDelta && partsDelta > 0.01 -> "Parts"
            laborDelta >= partsDelta && laborDelta >= expDelta && laborDelta > 0.01 -> "Labor"
            expDelta > 0.01 -> "Expenses"
            else -> "On Budget"
        }

        val status = when {
            !hasActuals -> JobProfitabilityVarianceStatus.PENDING_ACTUALS
            marginVarPts >= 1.0 -> JobProfitabilityVarianceStatus.BEAT_TARGET
            marginVarPts >= -2.0 -> JobProfitabilityVarianceStatus.ON_TARGET
            marginVarPts >= -6.0 -> JobProfitabilityVarianceStatus.SLIGHT_OVERRUN
            else -> JobProfitabilityVarianceStatus.MARGIN_EROSION
        }

        return JobProfitabilityVariance(
            workOrderId = workOrder.id,
            customerName = workOrder.customerName,
            category = workOrder.category,
            hasRecordedActuals = hasActuals,
            estimatedRevenue = estRevenue,
            actualRevenue = actRevenue,
            estimatedPartsCost = estParts,
            actualPartsCost = actParts,
            estimatedLaborHours = estHours,
            actualLaborHours = actHours,
            estimatedLaborCost = estLabor,
            actualLaborCost = actLabor,
            estimatedAdditionalExpenses = estExpenses,
            actualAdditionalExpenses = actExpenses,
            estimatedTotalCost = estTotalCost,
            actualTotalCost = actTotalCost,
            estimatedGrossProfit = estProfit,
            actualGrossProfit = actProfit,
            estimatedGrossMarginPercent = estMargin,
            actualGrossMarginPercent = actMargin,
            costVarianceDollars = costVarDollars,
            costVariancePercent = costVarPct,
            profitVarianceDollars = profitVarDollars,
            marginVariancePoints = marginVarPts,
            primaryOverrunDriver = driver,
            status = status
        )
    }

    /**
     * Aggregates portfolio-wide Actual vs. Estimated profitability and conversion funnel metrics
     * across all estimated repair work orders.
     */
    fun calculatePortfolioVariance(
        workOrders: List<WorkOrder>,
        invoices: List<Invoice> = emptyList()
    ): PortfolioEstimatingVarianceSummary {
        val estimatedOrders = workOrders.filter { it.estimateBreakdown != null && !it.status.equals("ARCHIVED", ignoreCase = true) }
        val variances = estimatedOrders.map { calculateJobProfitabilityVariance(it, invoices) }

        val approvedCount = estimatedOrders.count { wo ->
            val eb = wo.estimateBreakdown!!
            eb.hasDigitalSignature || eb.approvalStatus in setOf(
                EstimateApprovalStatus.APPROVED,
                EstimateApprovalStatus.SCHEDULED,
                EstimateApprovalStatus.INVOICED
            )
        }
        val convertedCount = estimatedOrders.count { wo ->
            val eb = wo.estimateBreakdown!!
            eb.isConvertedToWorkOrder || wo.status.uppercase(Locale.US) in setOf("SCHEDULED", "IN_PROGRESS", "COMPLETED", "BILLED")
        }
        val invoicedCount = estimatedOrders.count { wo ->
            val eb = wo.estimateBreakdown!!
            eb.linkedInvoiceId.isNotBlank() || eb.depositInvoiceId.isNotBlank() ||
                eb.approvalStatus == EstimateApprovalStatus.INVOICED ||
                wo.status.equals("BILLED", ignoreCase = true)
        }

        val actualized = variances.filter { it.hasRecordedActuals }
        val estRevAct = roundCents(actualized.sumOf { it.estimatedRevenue })
        val actRevAct = roundCents(actualized.sumOf { it.actualRevenue })
        val estCostAct = roundCents(actualized.sumOf { it.estimatedTotalCost })
        val actCostAct = roundCents(actualized.sumOf { it.actualTotalCost })
        val estProfitAct = roundCents(estRevAct - estCostAct)
        val actProfitAct = roundCents(actRevAct - actCostAct)

        val avgEstMargin = if (estRevAct > 0.0) {
            round((estProfitAct / estRevAct) * 1000.0) / 10.0
        } else if (variances.isNotEmpty()) {
            round(variances.map { it.estimatedGrossMarginPercent }.average() * 10.0) / 10.0
        } else 0.0

        val avgActMargin = if (actRevAct > 0.0) {
            round((actProfitAct / actRevAct) * 1000.0) / 10.0
        } else 0.0

        val marginVarPts = if (actualized.isNotEmpty()) {
            round((avgActMargin - avgEstMargin) * 10.0) / 10.0
        } else 0.0

        val beatOrMeet = actualized.count {
            it.status == JobProfitabilityVarianceStatus.BEAT_TARGET || it.status == JobProfitabilityVarianceStatus.ON_TARGET
        }
        val overBudget = actualized.count {
            it.status == JobProfitabilityVarianceStatus.SLIGHT_OVERRUN || it.status == JobProfitabilityVarianceStatus.MARGIN_EROSION
        }

        val driverCounts = actualized
            .filter { it.costVarianceDollars > 0.01 && it.primaryOverrunDriver in setOf("Parts", "Labor", "Expenses") }
            .groupingBy { it.primaryOverrunDriver }
            .eachCount()
        val topDriver = driverCounts.maxByOrNull { it.value }?.key ?: if (actualized.isEmpty()) "No Actuals Yet" else "On Budget"

        val totalCount = estimatedOrders.size
        val approvalRate = if (totalCount > 0) round((approvedCount.toDouble() / totalCount) * 1000.0) / 10.0 else 0.0
        val conversionRate = if (totalCount > 0) round((convertedCount.toDouble() / totalCount) * 1000.0) / 10.0 else 0.0

        return PortfolioEstimatingVarianceSummary(
            totalEstimatesCount = totalCount,
            approvedEstimatesCount = approvedCount,
            convertedWorkOrdersCount = convertedCount,
            invoicedJobsCount = invoicedCount,
            jobsWithActualsCount = actualized.size,
            approvalRatePercent = approvalRate,
            conversionRatePercent = conversionRate,
            totalEstimatedPipelineValue = roundCents(variances.sumOf { it.estimatedRevenue }),
            totalEstimatedRevenueForActualizedJobs = estRevAct,
            totalActualRevenueForActualizedJobs = actRevAct,
            totalEstimatedCostForActualizedJobs = estCostAct,
            totalActualCostForActualizedJobs = actCostAct,
            totalEstimatedProfitForActualizedJobs = estProfitAct,
            totalActualProfitForActualizedJobs = actProfitAct,
            avgEstimatedMarginPercent = avgEstMargin,
            avgActualMarginPercent = avgActMargin,
            marginVariancePoints = marginVarPts,
            jobsBeatingOrMeetingTarget = beatOrMeet,
            jobsOverBudget = overBudget,
            topOverrunDriver = topDriver,
            jobVariances = variances.sortedByDescending { abs(it.costVarianceDollars) }
        )
    }

    private fun sanitizeHexColor(raw: String?, fallback: String): String {
        val clean = raw?.trim().orEmpty()
        return if (Regex("^#[0-9a-fA-F]{6}$").matches(clean)) clean else fallback
    }

    private fun inferEquipmentCategoryFromWorkOrder(categoryHint: String): String {
        val lower = categoryHint.lowercase(Locale.US)
        return when {
            lower.contains("pump") || lower.contains("motor") -> EquipmentCategory.PUMP
            lower.contains("filter") -> EquipmentCategory.FILTER
            lower.contains("heater") -> EquipmentCategory.HEATER
            lower.contains("salt") -> EquipmentCategory.SALT_CHLORINATOR
            lower.contains("auto") -> EquipmentCategory.AUTOMATION
            lower.contains("light") -> EquipmentCategory.LIGHTING
            lower.contains("valve") || lower.contains("actuator") -> EquipmentCategory.VALVE_ACTUATOR
            else -> ""
        }
    }

    private fun findMatchingInventory(
        title: String,
        sku: String,
        inventory: List<ChemicalEntity>
    ): ChemicalEntity? {
        if (inventory.isEmpty()) return null
        val cleanSku = sku.trim()
        if (cleanSku.length >= 4) {
            inventory.firstOrNull { it.name.contains(cleanSku, ignoreCase = true) }?.let { return it }
        }
        val tokens = title.lowercase(Locale.US)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 4 && it !in setOf("pool", "pump", "kit", "with", "replacement", "series") }
        if (tokens.isEmpty()) return null
        return inventory.firstOrNull { inv ->
            val invLower = inv.name.lowercase(Locale.US)
            tokens.count { tok -> invLower.contains(tok) } >= minOf(2, tokens.size)
        }
    }

    private fun estimatePartCostFallback(partName: String): Double {
        val lower = partName.lowercase(Locale.US)
        return when {
            lower.contains("motor") -> 485.0
            lower.contains("cell") -> 790.0
            lower.contains("cartridge") -> 280.0
            lower.contains("seal") || lower.contains("o-ring") || lower.contains("gasket") -> 48.0
            lower.contains("gauge") -> 24.0
            lower.contains("valve") || lower.contains("actuator") -> 175.0
            lower.contains("igniter") || lower.contains("sensor") -> 145.0
            else -> 95.0
        }
    }

    private fun encodeBase64UrlNoPadding(bytes: ByteArray): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        val out = StringBuilder((bytes.size * 4 + 2) / 3)
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val hasB1 = i + 1 < bytes.size
            val hasB2 = i + 2 < bytes.size
            val b1 = if (hasB1) bytes[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) bytes[i + 2].toInt() and 0xFF else 0
            out.append(alphabet[b0 ushr 2])
            out.append(alphabet[((b0 and 0x03) shl 4) or (b1 ushr 4)])
            if (hasB1) {
                out.append(alphabet[((b1 and 0x0F) shl 2) or (b2 ushr 6)])
            }
            if (hasB2) {
                out.append(alphabet[b2 and 0x3F])
            }
            i += 3
        }
        return out.toString()
    }

    private fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")
}
