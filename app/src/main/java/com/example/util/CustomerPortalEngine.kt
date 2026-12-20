package com.example.util

import android.content.Context
import androidx.compose.runtime.Immutable
import com.example.data.model.BodyOfWater
import com.example.data.model.CompanyChemicalParameters
import com.example.data.model.Customer
import com.example.data.model.PoolEquipment
import com.example.data.model.PropertyType
import com.example.data.model.ServiceReport
import com.example.data.model.Technician
import com.example.data.model.WorkOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Immutable
data class CustomerArrivalEstimate(
    val serviceDayOfWeek: String,
    val technicianName: String,
    val truckNumber: String,
    val stopSequenceNumber: Int,
    val totalStopsOnRoute: Int,
    val estimatedArrivalTime: String,
    val estimatedDepartureTime: String,
    val estimatedServiceMinutes: Int,
    val hasVerifiedCoordinates: Boolean,
    val isEstimatedFallback: Boolean = false
)

enum class PortalRecommendationSeverity(val label: String) {
    ACTION_NEEDED("Action Needed"),
    RECOMMENDED("Recommended"),
    INFO("Advisory")
}

@Immutable
data class PortalMaintenanceRecommendation(
    val id: String,
    val title: String,
    val detail: String,
    val category: String,
    val severity: PortalRecommendationSeverity,
    val suggestedRequestCategory: String
)

@Immutable
data class CommercialComplianceRow(
    val reportId: String,
    val timestamp: Long,
    val formattedDateTime: String,
    val bodyOfWaterName: String,
    val technicianName: String,
    val freeChlorine: Double,
    val pH: Double,
    val totalAlkalinity: Int,
    val waterTempF: Int,
    val flowRateGpm: Double,
    val filterPressurePsi: Int,
    val waterClarity: String,
    val isCompliant: Boolean,
    val flags: List<String>
)

@Immutable
data class CommercialComplianceSummary(
    val facilityName: String,
    val totalLogs: Int,
    val compliantLogs: Int,
    val flaggedLogs: Int,
    val complianceRatePercent: Double,
    val rows: List<CommercialComplianceRow>
)

@Immutable
data class CustomerVacationNotice(
    val enabled: Boolean = false,
    val startDateIso: String = "",
    val endDateIso: String = "",
    val instructions: String = ""
)

@Immutable
data class CustomerAutopaySettings(
    val enabled: Boolean = false,
    val paymentMethod: String = "Card on File (Stripe)",
    val billingDay: Int = 1,
    val accountHint: String = ""
)

enum class PortalEstimateStatus(val label: String) {
    AWAITING_APPROVAL("AWAITING APPROVAL"),
    APPROVED("APPROVED"),
    CHANGE_REQUESTED("CHANGES REQUESTED"),
    IN_PROGRESS("IN PROGRESS"),
    COMPLETED("COMPLETED"),
    BILLED("BILLED")
}

/**
 * Pure domain intelligence powering the Premium Customer Portal:
 * - Real technician arrival window estimation via RouteOptimizer
 * - Automated water chemistry & equipment maintenance recommendations
 * - Commercial multi-property resolution & health-department compliance verification
 * - Digital estimate approval state helpers & self-service preference storage
 */
object CustomerPortalEngine {

    const val PORTAL_APPROVAL_MARKER = "[PORTAL APPROVED"
    const val PORTAL_DECLINE_MARKER = "[PORTAL CHANGE REQUEST"
    const val VACATION_NOTE_PREFIX = "[VACATION HOLD:"
    const val GATE_ACCESS_NOTE_PREFIX = "[GATE ACCESS:"

    val SERVICE_REQUEST_CATEGORIES = listOf(
        "Extra Cleaning / Party Prep",
        "Green Pool / Algae Treatment",
        "Filter Clean / High PSI",
        "Equipment Repair / Leak",
        "Salt Cell Inspection",
        "Heater / Automation Issue",
        "Chemical Delivery",
        "General Question / Note"
    )

    val AUTOPAY_METHODS = listOf(
        "Card on File (Stripe)",
        "ACH Bank Transfer",
        "Apple Pay / Google Pay",
        "Zelle Auto-Reminder"
    )

    /**
     * Computes a realistic technician arrival estimate for the customer on their assigned
     * service weekday using the live RouteOptimizer dispatch schedule engine.
     */
    fun computeCustomerArrivalEstimate(
        customer: Customer,
        allCustomers: List<Customer>,
        allTechnicians: List<Technician>,
        allReports: List<ServiceReport>
    ): CustomerArrivalEstimate {
        val serviceDay = customer.serviceDayOfWeek.trim().ifBlank { "Monday" }
        val dayCustomers = allCustomers.filter {
            it.isActive && it.serviceDayOfWeek.trim().equals(serviceDay, ignoreCase = true)
        }
        val effectiveDayStops = if (dayCustomers.any { it.id == customer.id }) {
            dayCustomers
        } else {
            dayCustomers + customer
        }

        val plans = RouteOptimizer.buildTechnicianDayRoutePlans(
            dayOfWeek = serviceDay,
            dayCustomers = effectiveDayStops,
            allTechnicians = allTechnicians,
            historicalReports = allReports
        )

        for (plan in plans) {
            val stopSchedule = plan.optimizationResult.stopSchedules.firstOrNull {
                it.customerId == customer.id
            }
            if (stopSchedule != null) {
                return CustomerArrivalEstimate(
                    serviceDayOfWeek = serviceDay,
                    technicianName = plan.technicianName,
                    truckNumber = plan.truckNumber,
                    stopSequenceNumber = stopSchedule.stopSequenceNumber,
                    totalStopsOnRoute = plan.optimizationResult.stopSchedules.size.coerceAtLeast(1),
                    estimatedArrivalTime = stopSchedule.estimatedArrivalTimeFormatted,
                    estimatedDepartureTime = stopSchedule.estimatedDepartureTimeFormatted,
                    estimatedServiceMinutes = stopSchedule.serviceDurationMinutes,
                    hasVerifiedCoordinates = stopSchedule.hasValidCoordinates,
                    isEstimatedFallback = false
                )
            }
        }

        val fallbackTech = customer.assignedTechnician.ifBlank { "Assigned Route Technician" }
        return CustomerArrivalEstimate(
            serviceDayOfWeek = serviceDay,
            technicianName = fallbackTech,
            truckNumber = "Service Fleet",
            stopSequenceNumber = customer.stopOrder.coerceAtLeast(1),
            totalStopsOnRoute = effectiveDayStops.size.coerceAtLeast(1),
            estimatedArrivalTime = "9:00 AM",
            estimatedDepartureTime = "9:30 AM",
            estimatedServiceMinutes = 30,
            hasVerifiedCoordinates = RouteOptimizer.isValidCoordinate(customer.latitude, customer.longitude),
            isEstimatedFallback = true
        )
    }

    /**
     * Generates deterministic, actionable maintenance recommendations combining:
     * 1. Latest water chemistry readings & filter pressure diagnostics
     * 2. Digital Pool Equipment Profile warranty & preventive maintenance reminders
     * 3. Aging equipment lifecycle checks
     */
    fun buildMaintenanceRecommendations(
        customer: Customer,
        reports: List<ServiceReport>,
        equipmentList: List<PoolEquipment>,
        companyParams: CompanyChemicalParameters = CompanyChemicalParameters(),
        nowMillis: Long = System.currentTimeMillis()
    ): List<PortalMaintenanceRecommendation> {
        val recs = mutableListOf<PortalMaintenanceRecommendation>()
        val latest = reports.maxByOrNull { it.serviceTimestamp }

        if (latest != null) {
            val clStatus = ChemicalCalculator.getChlorineStatus(latest.freeChlorine, companyParams.targetChlorine)
            when (clStatus) {
                ChemLevelStatus.LOW -> recs += PortalMaintenanceRecommendation(
                    id = "rec_cl_low",
                    title = "Low Sanitizer Level (${String.format(Locale.US, "%.1f", latest.freeChlorine)} ppm)",
                    detail = "Free chlorine tested below the ${String.format(Locale.US, "%.1f", companyParams.targetChlorine)} ppm target. Keep the pump running full schedule and consider an extra shock if bather load is heavy.",
                    category = "Water Chemistry",
                    severity = PortalRecommendationSeverity.ACTION_NEEDED,
                    suggestedRequestCategory = "Extra Cleaning / Party Prep"
                )
                ChemLevelStatus.HIGH -> recs += PortalMaintenanceRecommendation(
                    id = "rec_cl_high",
                    title = "Elevated Free Chlorine (${String.format(Locale.US, "%.1f", latest.freeChlorine)} ppm)",
                    detail = "Chlorine is above ideal range. Allow sunlight exposure or reduce salt-cell output slightly before heavy swimming.",
                    category = "Water Chemistry",
                    severity = PortalRecommendationSeverity.INFO,
                    suggestedRequestCategory = "General Question / Note"
                )
                ChemLevelStatus.BALANCED -> Unit
            }

            val phStatus = ChemicalCalculator.getPhStatus(latest.pH, companyParams.targetPh)
            if (phStatus != ChemLevelStatus.BALANCED) {
                recs += PortalMaintenanceRecommendation(
                    id = "rec_ph_${phStatus.name.lowercase(Locale.US)}",
                    title = if (phStatus == ChemLevelStatus.HIGH) {
                        "High pH (${String.format(Locale.US, "%.2f", latest.pH)}) — Scaling Risk"
                    } else {
                        "Low pH (${String.format(Locale.US, "%.2f", latest.pH)}) — Corrosive Water"
                    },
                    detail = if (phStatus == ChemLevelStatus.HIGH) {
                        "pH above 7.6 reduces sanitizer effectiveness and can cause calcium scaling on tile and heaters. Acid balancing is scheduled."
                    } else {
                        "pH below 7.2 can irritate eyes and corrode plaster or heater exchangers. Alkalinity/pH adjustment is recommended."
                    },
                    category = "Water Chemistry",
                    severity = PortalRecommendationSeverity.RECOMMENDED,
                    suggestedRequestCategory = "Chemical Delivery"
                )
            }

            if (latest.cyanuricAcid > 80) {
                recs += PortalMaintenanceRecommendation(
                    id = "rec_cya_high",
                    title = "High Stabilizer / CYA (${latest.cyanuricAcid} ppm)",
                    detail = "Cyanuric acid above 80 ppm reduces chlorine effectiveness. A partial drain-and-refill is recommended to bring CYA back to 30–50 ppm.",
                    category = "Water Chemistry",
                    severity = PortalRecommendationSeverity.RECOMMENDED,
                    suggestedRequestCategory = "General Question / Note"
                )
            }

            if (customer.poolType.equals("Saltwater", ignoreCase = true) && latest.saltPpm in 1..2699) {
                recs += PortalMaintenanceRecommendation(
                    id = "rec_salt_low",
                    title = "Low Salt Level (${latest.saltPpm} ppm)",
                    detail = "Saltwater chlorinators perform best between 2,700 and 3,400 ppm. Adding solar salt and inspecting the salt cell is recommended.",
                    category = "Water Chemistry",
                    severity = PortalRecommendationSeverity.RECOMMENDED,
                    suggestedRequestCategory = "Salt Cell Inspection"
                )
            }

            if (latest.filterPressurePsi >= 24) {
                recs += PortalMaintenanceRecommendation(
                    id = "rec_filter_psi",
                    title = "Elevated Filter Pressure (${latest.filterPressurePsi} PSI)",
                    detail = "Filter pressure is running high, which strains the circulation pump and reduces water turnover. Schedule a filter cartridge clean or backwash.",
                    category = "Filter & Flow",
                    severity = PortalRecommendationSeverity.ACTION_NEEDED,
                    suggestedRequestCategory = "Filter Clean / High PSI"
                )
            }

            if (!latest.waterClarity.contains("Clear", ignoreCase = true)) {
                recs += PortalMaintenanceRecommendation(
                    id = "rec_clarity",
                    title = "Water Clarity Follow-Up (${latest.waterClarity})",
                    detail = "Our last visit noted ${latest.waterClarity.lowercase(Locale.US)} water. An additional brush, vacuum, and algaecide/shock follow-up can restore sparkling clarity.",
                    category = "Water Chemistry",
                    severity = PortalRecommendationSeverity.ACTION_NEEDED,
                    suggestedRequestCategory = "Green Pool / Algae Treatment"
                )
            }
        }

        // Equipment warranty & preventive maintenance alerts
        val equipmentReminders = EquipmentProfileEngine.evaluateRemindersForEquipment(
            equipmentList = equipmentList,
            customerNamesById = mapOf(customer.id to customer.name),
            nowMillis = nowMillis
        )
        equipmentReminders.forEach { alert ->
            val severity = when (alert.type) {
                EquipmentReminderType.MAINTENANCE_OVERDUE -> PortalRecommendationSeverity.ACTION_NEEDED
                EquipmentReminderType.WARRANTY_EXPIRING_SOON,
                EquipmentReminderType.MAINTENANCE_DUE_SOON -> PortalRecommendationSeverity.RECOMMENDED
                EquipmentReminderType.WARRANTY_EXPIRED -> PortalRecommendationSeverity.INFO
            }
            val categoryLabel = when (alert.type) {
                EquipmentReminderType.WARRANTY_EXPIRING_SOON,
                EquipmentReminderType.WARRANTY_EXPIRED -> "Warranty"
                else -> "Equipment Care"
            }
            recs += PortalMaintenanceRecommendation(
                id = "rec_eq_${alert.equipmentId}_${alert.type.name}",
                title = "${alert.type.label}: ${alert.equipmentTitle}",
                detail = alert.message,
                category = categoryLabel,
                severity = severity,
                suggestedRequestCategory = "Equipment Repair / Leak"
            )
        }

        // Aging equipment proactive efficiency check
        equipmentList.forEach { eq ->
            val age = EquipmentProfileEngine.calculateEquipmentAge(eq.installDateMillis, nowMillis)
            if (age != null && age.isAgingAsset) {
                recs += PortalMaintenanceRecommendation(
                    id = "rec_age_${eq.id}",
                    title = "Aging Asset Inspection (${age.formattedAge})",
                    detail = "${EquipmentProfileEngine.formatDisplayTitle(eq)} is over ${EquipmentProfileEngine.AGING_ASSET_THRESHOLD_YEARS} years old. Schedule a preventive seal/efficiency inspection to avoid unexpected downtime.",
                    category = "Equipment Care",
                    severity = PortalRecommendationSeverity.INFO,
                    suggestedRequestCategory = "Equipment Repair / Leak"
                )
            }
        }

        return recs.sortedBy { it.severity.ordinal }
    }

    /**
     * Resolves all properties managed by a commercial client (matching facility/email, or all
     * commercial properties when inspecting commercial accounts in multi-property mode).
     */
    fun findManagedProperties(
        activeCustomer: Customer,
        allCustomers: List<Customer>
    ): List<Customer> {
        val activeEmail = activeCustomer.email.trim()
        val activeFacility = activeCustomer.commercialFacilityName.trim()
        val isActiveCommercial = isCommercialAccount(activeCustomer)

        val linked = allCustomers.filter { candidate ->
            candidate.id == activeCustomer.id ||
                (activeEmail.isNotBlank() && candidate.email.trim().equals(activeEmail, ignoreCase = true)) ||
                (activeFacility.isNotBlank() && candidate.commercialFacilityName.trim().equals(activeFacility, ignoreCase = true))
        }
        if (linked.size > 1) {
            return linked.sortedBy { it.commercialFacilityName.ifBlank { it.name } }
        }
        if (isActiveCommercial) {
            val allCommercial = allCustomers.filter { isCommercialAccount(it) }
            if (allCommercial.size > 1) {
                return allCommercial.sortedBy { it.commercialFacilityName.ifBlank { it.name } }
            }
        }
        return listOf(activeCustomer)
    }

    fun isCommercialAccount(customer: Customer, bodiesOfWater: List<BodyOfWater> = emptyList()): Boolean {
        return customer.propertyType.equals(PropertyType.COMMERCIAL.name, ignoreCase = true) ||
            customer.commercialFacilityName.isNotBlank() ||
            bodiesOfWater.size > 1 ||
            bodiesOfWater.any { it.requiresDailyLog }
    }

    /**
     * Evaluates commercial health-department aquatic compliance across all logged ServiceReports
     * for a facility, cross-checking each BodyOfWater's flow rate and filter pressure thresholds.
     */
    fun evaluateCommercialCompliance(
        customer: Customer,
        reports: List<ServiceReport>,
        bodiesOfWater: List<BodyOfWater>
    ): CommercialComplianceSummary {
        val bodiesById = bodiesOfWater.associateBy { it.id }
        val bodiesByName = bodiesOfWater.associateBy { it.name.trim().lowercase(Locale.US) }
        val dateFmt = SimpleDateFormat("MMM d, yyyy h:mm a", Locale.US)

        val rows = reports
            .sortedByDescending { it.serviceTimestamp }
            .map { report ->
                val matchedBody = bodiesById[report.bodyOfWaterId]
                    ?: bodiesByName[report.bodyOfWaterName.trim().lowercase(Locale.US)]
                    ?: bodiesOfWater.firstOrNull()

                val flags = mutableListOf<String>()
                if (report.freeChlorine < 1.0) {
                    flags += "Low Free Cl (${String.format(Locale.US, "%.1f", report.freeChlorine)} < 1.0 ppm)"
                } else if (report.freeChlorine > 10.0) {
                    flags += "High Free Cl (${String.format(Locale.US, "%.1f", report.freeChlorine)} > 10.0 ppm)"
                }
                if (report.pH < 7.2 || report.pH > 7.8) {
                    flags += "pH Out of Code (${String.format(Locale.US, "%.2f", report.pH)} vs 7.2–7.8)"
                }
                val minGpm = matchedBody?.minFlowRateGpm ?: 0.0
                if (minGpm > 0.0 && report.flowRateGpm > 0.0 && report.flowRateGpm < minGpm) {
                    flags += "Low Flow (${String.format(Locale.US, "%.0f", report.flowRateGpm)} < ${String.format(Locale.US, "%.0f", minGpm)} GPM)"
                }
                val maxPsi = matchedBody?.maxFilterPressurePsi ?: 35.0
                if (maxPsi > 0.0 && report.filterPressurePsi > maxPsi) {
                    flags += "High PSI (${report.filterPressurePsi} > ${String.format(Locale.US, "%.0f", maxPsi)} PSI)"
                }
                if (!report.waterClarity.contains("Clear", ignoreCase = true)) {
                    flags += "Clarity: ${report.waterClarity}"
                }

                CommercialComplianceRow(
                    reportId = report.id,
                    timestamp = report.serviceTimestamp,
                    formattedDateTime = dateFmt.format(Date(report.serviceTimestamp)),
                    bodyOfWaterName = report.bodyOfWaterName.ifBlank { matchedBody?.name ?: "Main Pool" },
                    technicianName = report.technicianName.ifBlank { "Certified Operator" },
                    freeChlorine = report.freeChlorine,
                    pH = report.pH,
                    totalAlkalinity = report.totalAlkalinity,
                    waterTempF = report.waterTempF,
                    flowRateGpm = report.flowRateGpm,
                    filterPressurePsi = report.filterPressurePsi,
                    waterClarity = report.waterClarity,
                    isCompliant = flags.isEmpty(),
                    flags = flags
                )
            }

        val compliantCount = rows.count { it.isCompliant }
        val total = rows.size
        val rate = if (total == 0) 100.0 else (compliantCount.toDouble() / total.toDouble()) * 100.0

        return CommercialComplianceSummary(
            facilityName = customer.commercialFacilityName.ifBlank { customer.name },
            totalLogs = total,
            compliantLogs = compliantCount,
            flaggedLogs = total - compliantCount,
            complianceRatePercent = rate,
            rows = rows
        )
    }

    /**
     * Classifies a WorkOrder / Repair Estimate for display in the customer's Billing & Estimates Inbox.
     */
    fun resolveEstimatePortalStatus(workOrder: WorkOrder): PortalEstimateStatus {
        val normStatus = workOrder.status.trim().uppercase(Locale.US)
        val breakdown = workOrder.estimateBreakdown
        return when {
            normStatus == "BILLED" || breakdown?.approvalStatus == com.example.data.model.EstimateApprovalStatus.INVOICED ->
                PortalEstimateStatus.BILLED
            normStatus == "COMPLETED" -> PortalEstimateStatus.COMPLETED
            normStatus == "IN_PROGRESS" -> PortalEstimateStatus.IN_PROGRESS
            normStatus == "SCHEDULED" ||
                breakdown?.approvalStatus == com.example.data.model.EstimateApprovalStatus.APPROVED ||
                breakdown?.approvalStatus == com.example.data.model.EstimateApprovalStatus.SCHEDULED ||
                breakdown?.hasDigitalSignature == true ||
                workOrder.notes.contains(PORTAL_APPROVAL_MARKER, ignoreCase = true) ->
                PortalEstimateStatus.APPROVED
            breakdown?.approvalStatus == com.example.data.model.EstimateApprovalStatus.DECLINED ||
                workOrder.notes.contains(PORTAL_DECLINE_MARKER, ignoreCase = true) ->
                PortalEstimateStatus.CHANGE_REQUESTED
            else -> PortalEstimateStatus.AWAITING_APPROVAL
        }
    }

    fun isInvoiceOverdue(invoice: com.example.data.model.Invoice, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (invoice.status.equals("PAID", ignoreCase = true)) return false
        return invoice.status.equals("OVERDUE", ignoreCase = true) ||
            (invoice.dueDate > 0L && invoice.dueDate < nowMillis)
    }

    // ---- Persistent Per-Customer Portal Self-Service Preferences ----

    private const val PREFS_NAME = "customer_portal_self_service_prefs"

    fun loadVacationNotice(context: Context, customerId: String): CustomerVacationNotice {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return CustomerVacationNotice(
            enabled = prefs.getBoolean("vac_enabled_$customerId", false),
            startDateIso = prefs.getString("vac_start_$customerId", "").orEmpty(),
            endDateIso = prefs.getString("vac_end_$customerId", "").orEmpty(),
            instructions = prefs.getString("vac_instr_$customerId", "").orEmpty()
        )
    }

    fun saveVacationNotice(context: Context, customerId: String, notice: CustomerVacationNotice) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean("vac_enabled_$customerId", notice.enabled)
            .putString("vac_start_$customerId", notice.startDateIso.trim())
            .putString("vac_end_$customerId", notice.endDateIso.trim())
            .putString("vac_instr_$customerId", notice.instructions.trim())
            .apply()
    }

    fun loadAutopaySettings(context: Context, customerId: String): CustomerAutopaySettings {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return CustomerAutopaySettings(
            enabled = prefs.getBoolean("autopay_enabled_$customerId", false),
            paymentMethod = prefs.getString("autopay_method_$customerId", AUTOPAY_METHODS.first())
                .orEmpty()
                .ifBlank { AUTOPAY_METHODS.first() },
            billingDay = prefs.getInt("autopay_day_$customerId", 1).coerceIn(1, 28),
            accountHint = prefs.getString("autopay_hint_$customerId", "").orEmpty()
        )
    }

    fun saveAutopaySettings(context: Context, customerId: String, settings: CustomerAutopaySettings) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean("autopay_enabled_$customerId", settings.enabled)
            .putString("autopay_method_$customerId", settings.paymentMethod.trim())
            .putInt("autopay_day_$customerId", settings.billingDay.coerceIn(1, 28))
            .putString("autopay_hint_$customerId", settings.accountHint.trim().take(24))
            .apply()
    }

    /**
     * Replaces or appends a tagged single-line marker (such as `[VACATION HOLD: ...]`) inside
     * `Customer.notes` so route technicians immediately see customer portal updates without
     * duplicating stale lines.
     */
    fun upsertTaggedCustomerNote(existingNotes: String, tagPrefix: String, newTagLine: String?): String {
        val retainedLines = existingNotes
            .lines()
            .filterNot { it.trim().startsWith(tagPrefix, ignoreCase = true) }
            .filter { it.isNotBlank() }
            .toMutableList()
        if (!newTagLine.isNullOrBlank()) {
            retainedLines.add(newTagLine.trim())
        }
        return retainedLines.joinToString("\n")
    }
}
