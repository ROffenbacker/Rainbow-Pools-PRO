package com.example.data.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class EstimateApprovalStatus(val label: String) {
    DRAFT("Draft Estimate"),
    SENT_TO_CUSTOMER("Awaiting Customer Approval"),
    APPROVED("Digitally Approved"),
    DECLINED("Changes Requested"),
    SCHEDULED("Install Scheduled"),
    INVOICED("Invoiced");

    companion object {
        fun fromRaw(raw: String?): EstimateApprovalStatus {
            val clean = raw?.trim()?.uppercase(Locale.US).orEmpty()
            return entries.firstOrNull { it.name == clean } ?: DRAFT
        }
    }
}

enum class PartReservationStatus(val label: String) {
    NOT_RESERVED("Not Reserved"),
    RESERVED_IN_STOCK("Reserved (In Stock)"),
    ON_SUPPLIER_ORDER("Reserved (Supplier Order)"),
    CONSUMED("Installed / Consumed"),
    RELEASED("Released");

    companion object {
        fun fromRaw(raw: String?): PartReservationStatus {
            val clean = raw?.trim()?.uppercase(Locale.US).orEmpty()
            return entries.firstOrNull { it.name == clean } ?: NOT_RESERVED
        }
    }
}

/**
 * Variance classification comparing realized job profitability against the original approved estimate.
 */
enum class JobProfitabilityVarianceStatus(val label: String) {
    PENDING_ACTUALS("Actuals Not Logged"),
    BEAT_TARGET("Beat Target Margin"),
    ON_TARGET("On Target"),
    SLIGHT_OVERRUN("Minor Cost Overrun"),
    MARGIN_EROSION("Margin Erosion Alert")
}

/**
 * Configurable per-tenant estimating defaults: margin targets by service category,
 * deposit policy, proposal validity window, warranty terms, and custom supplier catalog entries.
 */
data class EstimatingSettings(
    val tenantId: String = "tenant_rainbow_pools",
    val defaultTargetGrossMarginPercent: Double = 35.0,
    val categoryTargetMargins: Map<String, Double> = mapOf(
        "Pump / Motor Repair" to 38.0,
        "Filter Clean" to 45.0,
        "Heater Repair" to 35.0,
        "Salt Cell Service" to 36.0,
        "Equipment Install" to 35.0,
        "Leak / Plumbing" to 42.0,
        "Commercial Equipment" to 32.0
    ),
    val defaultDepositPercent: Int = 50,
    val defaultProposalValidDays: Int = 14,
    val defaultWarrantyTerms: String = "1-year installation workmanship warranty; manufacturer warranty applies to new OEM equipment.",
    val defaultTaxRatePercent: Double = 0.0,
    val customSupplierItems: List<SupplierCatalogItem> = emptyList(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun marginForCategory(category: String): Double {
        val exact = categoryTargetMargins.entries.firstOrNull {
            it.key.equals(category.trim(), ignoreCase = true)
        }?.value
        return (exact ?: defaultTargetGrossMarginPercent).coerceIn(5.0, 85.0)
    }
}

/**
 * Wholesale supplier catalog entry representing a pool equipment unit, repair kit,
 * or installation material with wholesale cost, supplier source, and typical install labor.
 */
data class SupplierCatalogItem(
    val id: String,
    val sku: String,
    val name: String,
    val equipmentCategory: String, // Matches EquipmentCategory (Pump, Filter, Heater, etc.)
    val manufacturer: String,
    val supplierName: String,
    val wholesaleCost: Double,
    val typicalLaborHours: Double,
    val leadTimeDays: Int = 0,
    val isFullReplacement: Boolean = false,
    val notes: String = ""
)

/**
 * Individual equipment/part line item attached to a repair estimate.
 */
data class EstimateLineItem(
    val id: String,
    val sku: String = "",
    val title: String,
    val supplierName: String = "SCP Distributors",
    val quantity: Int = 1,
    val unitCost: Double = 0.0,
    val inventoryItemId: String = "",
    val reservationStatus: PartReservationStatus = PartReservationStatus.NOT_RESERVED,
    val reservedLocation: String = ""
) {
    val lineCost: Double
        get() = (quantity.coerceAtLeast(0) * unitCost.coerceAtLeast(0.0))
}

/**
 * Pure financial calculation result produced by [com.example.util.IntelligentEstimatingEngine].
 */
data class RepairEstimateCalculation(
    val equipmentAndPartsCost: Double,
    val installationLaborHours: Double,
    val hourlyLaborCost: Double,
    val laborCost: Double,
    val additionalExpenses: Double,
    val targetGrossMarginPercent: Double,
    val totalJobCost: Double,
    val suggestedSellingPrice: Double,
    val estimatedGrossProfit: Double,
    val achievedGrossMarginPercent: Double,
    val markupPercent: Double
)

/**
 * Deterministic Actual vs. Estimated profitability breakdown for a single repair job.
 */
data class JobProfitabilityVariance(
    val workOrderId: String,
    val customerName: String,
    val category: String,
    val hasRecordedActuals: Boolean,
    val estimatedRevenue: Double,
    val actualRevenue: Double,
    val estimatedPartsCost: Double,
    val actualPartsCost: Double,
    val estimatedLaborHours: Double,
    val actualLaborHours: Double,
    val estimatedLaborCost: Double,
    val actualLaborCost: Double,
    val estimatedAdditionalExpenses: Double,
    val actualAdditionalExpenses: Double,
    val estimatedTotalCost: Double,
    val actualTotalCost: Double,
    val estimatedGrossProfit: Double,
    val actualGrossProfit: Double,
    val estimatedGrossMarginPercent: Double,
    val actualGrossMarginPercent: Double,
    val costVarianceDollars: Double,        // actualTotalCost - estimatedTotalCost (negative = saved money)
    val costVariancePercent: Double,
    val profitVarianceDollars: Double,      // actualGrossProfit - estimatedGrossProfit (positive = beat estimate)
    val marginVariancePoints: Double,       // actualGM% - estimatedGM% (percentage points)
    val primaryOverrunDriver: String,       // "Parts", "Labor", "Expenses", or "Under Budget"
    val status: JobProfitabilityVarianceStatus
)

/**
 * Portfolio-level summary across all estimated repair jobs: conversion funnel + realized vs estimated margin.
 */
data class PortfolioEstimatingVarianceSummary(
    val totalEstimatesCount: Int,
    val approvedEstimatesCount: Int,
    val convertedWorkOrdersCount: Int,
    val invoicedJobsCount: Int,
    val jobsWithActualsCount: Int,
    val approvalRatePercent: Double,
    val conversionRatePercent: Double,
    val totalEstimatedPipelineValue: Double,
    val totalEstimatedRevenueForActualizedJobs: Double,
    val totalActualRevenueForActualizedJobs: Double,
    val totalEstimatedCostForActualizedJobs: Double,
    val totalActualCostForActualizedJobs: Double,
    val totalEstimatedProfitForActualizedJobs: Double,
    val totalActualProfitForActualizedJobs: Double,
    val avgEstimatedMarginPercent: Double,
    val avgActualMarginPercent: Double,
    val marginVariancePoints: Double,
    val jobsBeatingOrMeetingTarget: Int,
    val jobsOverBudget: Int,
    val topOverrunDriver: String,
    val jobVariances: List<JobProfitabilityVariance>
)

/**
 * Complete structured estimate breakdown embedded inside a [WorkOrder] so equipment diagnostics,
 * supplier pricing, margin math, branded proposals, inventory reservations, customer digital
 * signature approval, work-order conversion, invoicing, and actual vs. estimated profitability
 * stay unified in one durable record.
 */
data class RepairEstimateBreakdown(
    val estimateId: String,
    val equipmentId: String = "",
    val equipmentSummary: String = "",
    val supplierName: String = "SCP Distributors",
    val lineItems: List<EstimateLineItem> = emptyList(),
    val equipmentAndPartsCost: Double = 650.0,
    val installationLaborHours: Double = 2.5,
    val hourlyLaborCost: Double = 45.0,
    val additionalExpenses: Double = 35.0,
    val targetGrossMarginPercent: Double = 35.0,
    val totalJobCost: Double = 797.50,
    val suggestedSellingPrice: Double = 1226.92,
    val estimatedGrossProfit: Double = 429.42,
    val achievedGrossMarginPercent: Double = 35.0,
    val approvalStatus: EstimateApprovalStatus = EstimateApprovalStatus.DRAFT,
    val signedByName: String = "",
    val signedAtMillis: Long? = null,
    val signatureStrokeData: String = "",
    val approvalChannel: String = "",
    val signatureVerificationDigest: String = "",
    val proposalNumber: String = "",
    val proposalValidUntilDate: String = "",
    val warrantyTerms: String = "",
    val convertedToWorkOrderAtMillis: Long? = null,
    val equipmentReserved: Boolean = false,
    val reservedAtMillis: Long? = null,
    val reservationReference: String = "",
    val reservedWarehouseLocation: String = "Main Depot",
    val scheduledInstallDate: String = "",
    val assignedInstaller: String = "",
    val linkedInvoiceId: String = "",
    val depositInvoiceId: String = "",
    val depositPercent: Int = 50,
    // Realized Actual Job Costing (Module 5 — Actual vs. Estimated Job Profitability)
    val actualPartsCost: Double? = null,
    val actualLaborHours: Double? = null,
    val actualHourlyLaborCost: Double? = null,
    val actualAdditionalExpenses: Double? = null,
    val actualBilledRevenue: Double? = null,
    val actualRecordedAtMillis: Long? = null,
    val actualCostNotes: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val hasDigitalSignature: Boolean
        get() = signedByName.isNotBlank() && (signedAtMillis ?: 0L) > 0L

    val hasDrawnSignatureStrokes: Boolean
        get() = signatureStrokeData.isNotBlank()

    val hasRecordedActuals: Boolean
        get() = actualRecordedAtMillis != null && actualRecordedAtMillis > 0L &&
            (actualPartsCost != null || actualLaborHours != null || actualAdditionalExpenses != null || actualBilledRevenue != null)

    val isConvertedToWorkOrder: Boolean
        get() = (convertedToWorkOrderAtMillis ?: 0L) > 0L ||
            approvalStatus == EstimateApprovalStatus.SCHEDULED ||
            approvalStatus == EstimateApprovalStatus.INVOICED
}

object EstimateBreakdownJsonCodec {

    private fun optCleanString(obj: JSONObject, key: String, fallback: String = ""): String {
        if (!obj.has(key) || obj.isNull(key)) return fallback
        val raw = obj.optString(key, fallback).trim()
        return if (raw.isEmpty() || raw.equals("null", ignoreCase = true)) fallback else raw
    }

    private fun optFiniteDouble(obj: JSONObject, key: String, fallback: Double): Double {
        if (!obj.has(key) || obj.isNull(key)) return fallback
        val v = obj.optDouble(key, fallback)
        return if (v.isFinite()) v else fallback
    }

    private fun optNullableFiniteDouble(obj: JSONObject, key: String): Double? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val v = obj.optDouble(key, Double.NaN)
        return if (v.isFinite() && v >= 0.0) v else null
    }

    private fun optNullablePositiveLong(obj: JSONObject, key: String): Long? {
        if (!obj.has(key) || obj.isNull(key)) return null
        return obj.optLong(key, 0L).takeIf { it > 0L }
    }

    fun toJsonObject(breakdown: RepairEstimateBreakdown): JSONObject {
        val itemsArr = JSONArray()
        breakdown.lineItems.forEach { item ->
            itemsArr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("sku", item.sku)
                    put("title", item.title)
                    put("supplierName", item.supplierName)
                    put("quantity", item.quantity)
                    put("unitCost", item.unitCost)
                    if (item.inventoryItemId.isNotBlank()) put("inventoryItemId", item.inventoryItemId)
                    put("reservationStatus", item.reservationStatus.name)
                    if (item.reservedLocation.isNotBlank()) put("reservedLocation", item.reservedLocation)
                }
            )
        }
        return JSONObject().apply {
            put("estimateId", breakdown.estimateId)
            put("equipmentId", breakdown.equipmentId)
            put("equipmentSummary", breakdown.equipmentSummary)
            put("supplierName", breakdown.supplierName)
            put("lineItems", itemsArr)
            put("equipmentAndPartsCost", breakdown.equipmentAndPartsCost)
            put("installationLaborHours", breakdown.installationLaborHours)
            put("hourlyLaborCost", breakdown.hourlyLaborCost)
            put("additionalExpenses", breakdown.additionalExpenses)
            put("targetGrossMarginPercent", breakdown.targetGrossMarginPercent)
            put("totalJobCost", breakdown.totalJobCost)
            put("suggestedSellingPrice", breakdown.suggestedSellingPrice)
            put("estimatedGrossProfit", breakdown.estimatedGrossProfit)
            put("achievedGrossMarginPercent", breakdown.achievedGrossMarginPercent)
            put("approvalStatus", breakdown.approvalStatus.name)
            put("signedByName", breakdown.signedByName)
            put("signedAtMillis", breakdown.signedAtMillis?.takeIf { it > 0L } ?: JSONObject.NULL)
            // Cap stroke data cleanly so cloud JSON stays compact
            put("signatureStrokeData", breakdown.signatureStrokeData.take(12_000))
            put("approvalChannel", breakdown.approvalChannel)
            if (breakdown.signatureVerificationDigest.isNotBlank()) {
                put("signatureVerificationDigest", breakdown.signatureVerificationDigest)
            }
            if (breakdown.proposalNumber.isNotBlank()) put("proposalNumber", breakdown.proposalNumber)
            if (breakdown.proposalValidUntilDate.isNotBlank()) put("proposalValidUntilDate", breakdown.proposalValidUntilDate)
            if (breakdown.warrantyTerms.isNotBlank()) put("warrantyTerms", breakdown.warrantyTerms)
            put("convertedToWorkOrderAtMillis", breakdown.convertedToWorkOrderAtMillis?.takeIf { it > 0L } ?: JSONObject.NULL)
            put("equipmentReserved", breakdown.equipmentReserved)
            put("reservedAtMillis", breakdown.reservedAtMillis?.takeIf { it > 0L } ?: JSONObject.NULL)
            put("reservationReference", breakdown.reservationReference)
            put("reservedWarehouseLocation", breakdown.reservedWarehouseLocation)
            put("scheduledInstallDate", breakdown.scheduledInstallDate)
            put("assignedInstaller", breakdown.assignedInstaller)
            put("linkedInvoiceId", breakdown.linkedInvoiceId)
            put("depositInvoiceId", breakdown.depositInvoiceId)
            put("depositPercent", breakdown.depositPercent)
            put("actualPartsCost", breakdown.actualPartsCost ?: JSONObject.NULL)
            put("actualLaborHours", breakdown.actualLaborHours ?: JSONObject.NULL)
            put("actualHourlyLaborCost", breakdown.actualHourlyLaborCost ?: JSONObject.NULL)
            put("actualAdditionalExpenses", breakdown.actualAdditionalExpenses ?: JSONObject.NULL)
            put("actualBilledRevenue", breakdown.actualBilledRevenue ?: JSONObject.NULL)
            put("actualRecordedAtMillis", breakdown.actualRecordedAtMillis?.takeIf { it > 0L } ?: JSONObject.NULL)
            if (breakdown.actualCostNotes.isNotBlank()) put("actualCostNotes", breakdown.actualCostNotes)
            put("createdAtMillis", breakdown.createdAtMillis)
            put("updatedAtMillis", breakdown.updatedAtMillis)
        }
    }

    fun fromJsonObject(obj: JSONObject?): RepairEstimateBreakdown? {
        if (obj == null) return null
        val estimateId = optCleanString(obj, "estimateId", "")
            .ifBlank { "est_${System.currentTimeMillis()}" }
        val itemsArr = obj.optJSONArray("lineItems")
        val items = buildList {
            if (itemsArr != null) {
                for (i in 0 until itemsArr.length()) {
                    val itemObj = itemsArr.optJSONObject(i) ?: continue
                    val title = optCleanString(itemObj, "title", "")
                    if (title.isBlank()) continue
                    add(
                        EstimateLineItem(
                            id = optCleanString(itemObj, "id", "li_${i + 1}"),
                            sku = optCleanString(itemObj, "sku", ""),
                            title = title,
                            supplierName = optCleanString(itemObj, "supplierName", "SCP Distributors"),
                            quantity = itemObj.optInt("quantity", 1).coerceAtLeast(1),
                            unitCost = optFiniteDouble(itemObj, "unitCost", 0.0).coerceAtLeast(0.0),
                            inventoryItemId = optCleanString(itemObj, "inventoryItemId", ""),
                            reservationStatus = PartReservationStatus.fromRaw(
                                optCleanString(itemObj, "reservationStatus", "")
                            ),
                            reservedLocation = optCleanString(itemObj, "reservedLocation", "")
                        )
                    )
                }
            }
        }

        return RepairEstimateBreakdown(
            estimateId = estimateId,
            equipmentId = optCleanString(obj, "equipmentId", ""),
            equipmentSummary = optCleanString(obj, "equipmentSummary", ""),
            supplierName = optCleanString(obj, "supplierName", "SCP Distributors"),
            lineItems = items,
            equipmentAndPartsCost = optFiniteDouble(obj, "equipmentAndPartsCost", 0.0).coerceAtLeast(0.0),
            installationLaborHours = optFiniteDouble(obj, "installationLaborHours", 0.0).coerceAtLeast(0.0),
            hourlyLaborCost = optFiniteDouble(obj, "hourlyLaborCost", 45.0).coerceAtLeast(0.0),
            additionalExpenses = optFiniteDouble(obj, "additionalExpenses", 0.0).coerceAtLeast(0.0),
            targetGrossMarginPercent = optFiniteDouble(obj, "targetGrossMarginPercent", 35.0).coerceIn(0.0, 85.0),
            totalJobCost = optFiniteDouble(obj, "totalJobCost", 0.0).coerceAtLeast(0.0),
            suggestedSellingPrice = optFiniteDouble(obj, "suggestedSellingPrice", 0.0).coerceAtLeast(0.0),
            estimatedGrossProfit = optFiniteDouble(obj, "estimatedGrossProfit", 0.0),
            achievedGrossMarginPercent = optFiniteDouble(obj, "achievedGrossMarginPercent", 0.0).coerceIn(0.0, 99.9),
            approvalStatus = EstimateApprovalStatus.fromRaw(optCleanString(obj, "approvalStatus", "")),
            signedByName = optCleanString(obj, "signedByName", ""),
            signedAtMillis = optNullablePositiveLong(obj, "signedAtMillis"),
            signatureStrokeData = optCleanString(obj, "signatureStrokeData", ""),
            approvalChannel = optCleanString(obj, "approvalChannel", ""),
            signatureVerificationDigest = optCleanString(obj, "signatureVerificationDigest", ""),
            proposalNumber = optCleanString(obj, "proposalNumber", ""),
            proposalValidUntilDate = optCleanString(obj, "proposalValidUntilDate", ""),
            warrantyTerms = optCleanString(obj, "warrantyTerms", ""),
            convertedToWorkOrderAtMillis = optNullablePositiveLong(obj, "convertedToWorkOrderAtMillis"),
            equipmentReserved = obj.optBoolean("equipmentReserved", false),
            reservedAtMillis = optNullablePositiveLong(obj, "reservedAtMillis"),
            reservationReference = optCleanString(obj, "reservationReference", ""),
            reservedWarehouseLocation = optCleanString(obj, "reservedWarehouseLocation", "Main Depot"),
            scheduledInstallDate = optCleanString(obj, "scheduledInstallDate", ""),
            assignedInstaller = optCleanString(obj, "assignedInstaller", ""),
            linkedInvoiceId = optCleanString(obj, "linkedInvoiceId", ""),
            depositInvoiceId = optCleanString(obj, "depositInvoiceId", ""),
            depositPercent = obj.optInt("depositPercent", 50).coerceIn(10, 100),
            actualPartsCost = optNullableFiniteDouble(obj, "actualPartsCost"),
            actualLaborHours = optNullableFiniteDouble(obj, "actualLaborHours"),
            actualHourlyLaborCost = optNullableFiniteDouble(obj, "actualHourlyLaborCost"),
            actualAdditionalExpenses = optNullableFiniteDouble(obj, "actualAdditionalExpenses"),
            actualBilledRevenue = optNullableFiniteDouble(obj, "actualBilledRevenue"),
            actualRecordedAtMillis = optNullablePositiveLong(obj, "actualRecordedAtMillis"),
            actualCostNotes = optCleanString(obj, "actualCostNotes", ""),
            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
            updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis())
        )
    }
}
