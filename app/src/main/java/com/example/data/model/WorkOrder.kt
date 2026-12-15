package com.example.data.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * Separate, dedicated Service Report assigned to a specific Repair / Work Order.
 * Kept distinct from routine weekly pool route service reports so weekly route check-offs
 * and weekly water chemistry trends stay accurate, while requiring work summary + photo proof
 * before completing or closing a repair / work order.
 */
data class WorkOrderServiceReport(
    val id: String,
    val workOrderId: String,
    val customerId: String,
    val customerName: String,
    val category: String,
    val technicianName: String,
    val workPerformed: String = "",
    val partsReplaced: String = "",
    val equipmentTested: Boolean = false,
    val customerNotified: Boolean = false,
    val photos: List<String> = emptyList(),
    val completedAt: Long? = null,
    val sentToCustomerAt: Long? = null,
    val lastModified: Long = System.currentTimeMillis()
) {
    fun hasRequiredWorkDetails(): Boolean = workPerformed.trim().isNotEmpty()
    fun hasRequiredPhotos(): Boolean = photos.any { it.isNotBlank() }
    fun isCompleteReady(): Boolean = hasRequiredWorkDetails() && hasRequiredPhotos()
}

data class WorkOrder(
    val id: String,
    val customerId: String,
    val customerName: String,
    val category: String = "Pump / Motor Repair",
    val priority: String = "Normal",
    val assignedTechnician: String = "Robert Offenbacker",
    val scheduledDate: String = "",
    val estimate: Double = 0.0,
    val status: String = "OPEN",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val lastModified: Long = System.currentTimeMillis(),
    val serviceReport: WorkOrderServiceReport? = null,
    val equipmentId: String = "",
    val equipmentSummary: String = "",
    val estimateBreakdown: RepairEstimateBreakdown? = null
) {
    fun effectiveReport(): WorkOrderServiceReport {
        val existing = serviceReport
        if (existing != null) {
            return if (existing.id.isBlank()) {
                existing.copy(id = "wo_rep_$id", workOrderId = id)
            } else {
                existing
            }
        }
        return WorkOrderServiceReport(
            id = "wo_rep_$id",
            workOrderId = id,
            customerId = customerId,
            customerName = customerName,
            category = category,
            technicianName = assignedTechnician,
            lastModified = lastModified
        )
    }

    fun missingCompletionRequirements(): List<String> {
        val report = effectiveReport()
        val missing = mutableListOf<String>()
        if (!report.hasRequiredWorkDetails()) {
            missing += "Repair service report details (Work Performed)"
        }
        if (!report.hasRequiredPhotos()) {
            missing += "At least 1 repair completion photo"
        }
        return missing
    }

    fun isRepairReportCompleteReady(): Boolean = missingCompletionRequirements().isEmpty()

    fun matchesStatusFilter(filter: String): Boolean {
        val clean = filter.trim().uppercase(java.util.Locale.US)
        val normStatus = status.trim().uppercase(java.util.Locale.US).replace(' ', '_')
        return when (clean) {
            "", "ALL" -> normStatus != "ARCHIVED"
            "ALL_WITH_ARCHIVED" -> true
            "OPEN_OR_SCHEDULED" -> normStatus == "OPEN" || normStatus == "SCHEDULED"
            "ACTIVE" -> normStatus != "COMPLETED" && normStatus != "BILLED" && normStatus != "ARCHIVED"
            else -> normStatus == clean
        }
    }

    companion object {
        val REPAIR_CATEGORIES = listOf(
            "Filter Clean",
            "Pump / Motor Repair",
            "Salt Cell Service",
            "Heater Repair",
            "Green-to-Clean",
            "Leak / Plumbing",
            "Equipment Install",
            "One-Time Visit"
        )
        val PRIORITIES = listOf("Normal", "High", "Urgent")
        val STATUSES = listOf("OPEN", "SCHEDULED", "IN_PROGRESS", "COMPLETED", "BILLED", "ARCHIVED")
        val FILTER_OPTIONS = listOf("ALL", "OPEN_OR_SCHEDULED", "OPEN", "SCHEDULED", "IN_PROGRESS", "COMPLETED", "BILLED", "ARCHIVED")

        fun suggestCategoryForEquipment(equipmentCategory: String): String = when (equipmentCategory.trim().lowercase(java.util.Locale.US)) {
            "pump" -> "Pump / Motor Repair"
            "filter" -> "Filter Clean"
            "heater" -> "Heater Repair"
            "salt chlorinator" -> "Salt Cell Service"
            "automation", "lighting", "valve / actuator", "chemical feeder" -> "Equipment Install"
            else -> "Pump / Motor Repair"
        }

        fun computeSummary(orders: List<WorkOrder>): WorkOrderSummaryMetrics {
            var openCount = 0
            var scheduledCount = 0
            var inProgressCount = 0
            var completedCount = 0
            var billedCount = 0
            var archivedCount = 0
            var readyToBillTotal = 0.0
            var activePipelineTotal = 0.0
            var totalPipelineValue = 0.0

            for (wo in orders) {
                val est = wo.estimate.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                val norm = wo.status.trim().uppercase(java.util.Locale.US).replace(' ', '_')
                if (norm != "ARCHIVED") {
                    totalPipelineValue += est
                }
                when (norm) {
                    "OPEN" -> {
                        openCount++
                        activePipelineTotal += est
                    }
                    "SCHEDULED" -> {
                        scheduledCount++
                        activePipelineTotal += est
                    }
                    "IN_PROGRESS" -> {
                        inProgressCount++
                        activePipelineTotal += est
                    }
                    "COMPLETED" -> {
                        completedCount++
                        readyToBillTotal += est
                        activePipelineTotal += est
                    }
                    "BILLED" -> {
                        billedCount++
                    }
                    "ARCHIVED" -> {
                        archivedCount++
                    }
                    else -> {
                        openCount++
                        activePipelineTotal += est
                    }
                }
            }
            return WorkOrderSummaryMetrics(
                totalCount = orders.size,
                nonArchivedCount = orders.size - archivedCount,
                openCount = openCount,
                scheduledCount = scheduledCount,
                openAndScheduledCount = openCount + scheduledCount,
                inProgressCount = inProgressCount,
                activeWorkCount = openCount + scheduledCount + inProgressCount,
                completedCount = completedCount,
                billedCount = billedCount,
                archivedCount = archivedCount,
                unbilledCount = orders.size - billedCount - archivedCount,
                readyToBillTotal = readyToBillTotal,
                activePipelineTotal = activePipelineTotal,
                totalPipelineValue = totalPipelineValue
            )
        }
    }
}

data class WorkOrderSummaryMetrics(
    val totalCount: Int = 0,
    val nonArchivedCount: Int = 0,
    val openCount: Int = 0,
    val scheduledCount: Int = 0,
    val openAndScheduledCount: Int = 0,
    val inProgressCount: Int = 0,
    val activeWorkCount: Int = 0,
    val completedCount: Int = 0,
    val billedCount: Int = 0,
    val archivedCount: Int = 0,
    val unbilledCount: Int = 0,
    val readyToBillTotal: Double = 0.0,
    val activePipelineTotal: Double = 0.0,
    val totalPipelineValue: Double = 0.0
)

enum class WorkOrdersSyncSource(val label: String) {
    LOCAL_ONLY("Local Storage"),
    LOCAL_AND_CLOUD("Firestore + Local Synced"),
    AUTO_BACKUP_RECOVERED("Recovered from Auto-Backup"),
    WIFI_ADMIN_SYNCED("Web Admin + Local Synced")
}

data class WorkOrdersSyncState(
    val isSyncing: Boolean = false,
    val source: WorkOrdersSyncSource = WorkOrdersSyncSource.LOCAL_ONLY,
    val lastSyncedAtMillis: Long = 0L,
    val totalCount: Int = 0,
    val openAndScheduledCount: Int = 0,
    val lastError: String? = null
)

data class RepairsTabUiState(
    val allOrders: List<WorkOrder> = emptyList(),
    val filteredOrders: List<WorkOrder> = emptyList(),
    val selectedStatusFilter: String = "ALL",
    val summary: WorkOrderSummaryMetrics = WorkOrderSummaryMetrics(),
    val syncState: WorkOrdersSyncState = WorkOrdersSyncState()
)

object WorkOrderJsonCodec {

    private fun optCleanString(obj: JSONObject, key: String, fallback: String = ""): String {
        if (!obj.has(key) || obj.isNull(key)) return fallback
        val raw = obj.optString(key, fallback).trim()
        return if (raw.isEmpty() || raw.equals("null", ignoreCase = true)) fallback else raw
    }

    fun fromJsonArrayString(raw: String?): List<WorkOrder> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val result = mutableListOf<WorkOrder>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                runCatching { fromJsonObject(obj) }.getOrNull()?.let { result += it }
            }
            result
        }.getOrDefault(emptyList())
    }

    fun toJsonArrayString(list: List<WorkOrder>): String {
        val arr = JSONArray()
        list.forEach { arr.put(toJsonObject(it)) }
        return arr.toString()
    }

    fun fromJsonObject(obj: JSONObject): WorkOrder {
        val id = optCleanString(obj, "id", "").ifBlank { "wo_${System.currentTimeMillis()}" }
        val custId = optCleanString(obj, "customerId", "")
        val custName = optCleanString(obj, "customerName", "Pool Client")
        val category = optCleanString(obj, "category", "Pump / Motor Repair")
        val tech = optCleanString(obj, "assignedTechnician", "Robert Offenbacker")
        val reportObj = obj.optJSONObject("serviceReport")
        val parsedReport = if (reportObj != null) {
            val photosArr = reportObj.optJSONArray("photos")
            val photosList = buildList {
                if (photosArr != null) {
                    for (idx in 0 until photosArr.length()) {
                        if (photosArr.isNull(idx)) continue
                        val p = photosArr.optString(idx, "").trim()
                        if (p.isNotEmpty() && !p.equals("null", ignoreCase = true)) add(p)
                    }
                }
            }
            WorkOrderServiceReport(
                id = optCleanString(reportObj, "id", "wo_rep_$id").ifBlank { "wo_rep_$id" },
                workOrderId = optCleanString(reportObj, "workOrderId", id).ifBlank { id },
                customerId = optCleanString(reportObj, "customerId", custId),
                customerName = optCleanString(reportObj, "customerName", custName),
                category = optCleanString(reportObj, "category", category),
                technicianName = optCleanString(reportObj, "technicianName", tech),
                workPerformed = optCleanString(reportObj, "workPerformed", ""),
                partsReplaced = optCleanString(reportObj, "partsReplaced", ""),
                equipmentTested = reportObj.optBoolean("equipmentTested", false),
                customerNotified = reportObj.optBoolean("customerNotified", false),
                photos = photosList,
                completedAt = if (reportObj.has("completedAt") && !reportObj.isNull("completedAt")) {
                    reportObj.optLong("completedAt", 0L).takeIf { it > 0L }
                } else null,
                sentToCustomerAt = if (reportObj.has("sentToCustomerAt") && !reportObj.isNull("sentToCustomerAt")) {
                    reportObj.optLong("sentToCustomerAt", 0L).takeIf { it > 0L }
                } else null,
                lastModified = reportObj.optLong("lastModified", obj.optLong("lastModified", System.currentTimeMillis()))
            )
        } else {
            WorkOrderServiceReport(
                id = "wo_rep_$id",
                workOrderId = id,
                customerId = custId,
                customerName = custName,
                category = category,
                technicianName = tech,
                lastModified = obj.optLong("lastModified", obj.optLong("createdAt", System.currentTimeMillis()))
            )
        }

        val parsedEstimate = obj.optDouble("estimate", 0.0).takeIf { it.isFinite() } ?: 0.0
        val normalizedStatus = optCleanString(obj, "status", "OPEN")
            .uppercase(java.util.Locale.US)
            .replace(' ', '_')
            .ifBlank { "OPEN" }

        return WorkOrder(
            id = id,
            customerId = custId,
            customerName = custName,
            category = category,
            priority = optCleanString(obj, "priority", "Normal"),
            assignedTechnician = tech,
            scheduledDate = optCleanString(obj, "scheduledDate", ""),
            estimate = parsedEstimate,
            status = normalizedStatus,
            notes = optCleanString(obj, "notes", ""),
            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
            lastModified = obj.optLong("lastModified", obj.optLong("createdAt", System.currentTimeMillis())),
            serviceReport = parsedReport,
            equipmentId = optCleanString(obj, "equipmentId", ""),
            equipmentSummary = optCleanString(obj, "equipmentSummary", ""),
            estimateBreakdown = EstimateBreakdownJsonCodec.fromJsonObject(obj.optJSONObject("estimateBreakdown"))
        )
    }

    fun toJsonObject(wo: WorkOrder): JSONObject {
        val rep = wo.effectiveReport()
        val reportJson = JSONObject().apply {
            put("id", rep.id)
            put("workOrderId", wo.id)
            put("customerId", wo.customerId)
            put("customerName", wo.customerName)
            put("category", wo.category)
            put("technicianName", rep.technicianName.ifBlank { wo.assignedTechnician })
            put("workPerformed", rep.workPerformed)
            put("partsReplaced", rep.partsReplaced)
            put("equipmentTested", rep.equipmentTested)
            put("customerNotified", rep.customerNotified)
            put("photos", JSONArray().apply { rep.photos.forEach { put(it) } })
            if (rep.completedAt != null && rep.completedAt > 0L) {
                put("completedAt", rep.completedAt)
            } else {
                put("completedAt", JSONObject.NULL)
            }
            if (rep.sentToCustomerAt != null && rep.sentToCustomerAt > 0L) {
                put("sentToCustomerAt", rep.sentToCustomerAt)
            } else {
                put("sentToCustomerAt", JSONObject.NULL)
            }
            put("lastModified", rep.lastModified)
        }
        return JSONObject().apply {
            put("id", wo.id)
            put("customerId", wo.customerId)
            put("customerName", wo.customerName)
            put("category", wo.category)
            put("priority", wo.priority)
            put("assignedTechnician", wo.assignedTechnician)
            put("scheduledDate", wo.scheduledDate)
            put("estimate", wo.estimate)
            put("status", wo.status)
            put("notes", wo.notes)
            put("createdAt", wo.createdAt)
            put("lastModified", wo.lastModified)
            put("serviceReport", reportJson)
            if (wo.equipmentId.isNotBlank()) put("equipmentId", wo.equipmentId)
            if (wo.equipmentSummary.isNotBlank()) put("equipmentSummary", wo.equipmentSummary)
            wo.estimateBreakdown?.let { put("estimateBreakdown", EstimateBreakdownJsonCodec.toJsonObject(it)) }
        }
    }
}
