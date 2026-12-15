package com.example.util

import android.content.Context
import com.example.data.model.Customer
import com.example.data.model.QaReviewStatus
import com.example.data.model.QaSeverity
import com.example.data.model.ServiceQaReviewEntity
import com.example.data.model.ServiceReport
import com.example.data.model.SyncStatus
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class QaChecklistTemplateItem(
    val key: String,
    val label: String,
    val propertyType: String, // "RESIDENTIAL" or "COMMERCIAL"
    val isRequired: Boolean = true
)

data class QaExceptionFinding(
    val code: String,
    val title: String,
    val detail: String,
    val severity: String // QaSeverity.INFO / WARNING / HIGH
)

data class ServiceQaEvaluation(
    val reportId: String,
    val checklistCompletionPercent: Int,
    val photoVerified: Boolean,
    val overallSeverity: String,
    val findings: List<QaExceptionFinding>,
    val nonPunitivePolicyEnforced: Boolean = true
) {
    val requiresAdminReview: Boolean
        get() = findings.any { it.severity == QaSeverity.HIGH || it.severity == QaSeverity.WARNING }
}

/**
 * Module C — Deterministic Service Quality Assurance Engine.
 *
 * Evaluates completed service reports against configurable Residential & Commercial checklists,
 * verifies photo proof, timestamp/duration plausibility, water chemistry safety bounds,
 * filter PSI, gate security, and technician observations.
 *
 * HARD ARCHITECTURAL INVARIANT:
 * This engine NEVER automatically penalizes technicians, docks pay, or auto-reduces performance scores.
 * All exceptions flow to human Administrators for review, coaching, or customer follow-up.
 */
object ServiceQualityAssuranceEngine {

    const val NON_PUNITIVE_POLICY_NOTICE =
        "Advisory QA Review Only — AI or automated QA findings never automatically penalize technicians or alter pay. Human administrator judgment is required."

    private const val PREFS_NAME = "service_qa_templates_prefs"

    private val OBSERVATION_ISSUE_KEYWORDS = listOf(
        "leak", "leaking", "broken", "crack", "cracked", "noise", "grinding",
        "algae", "green", "cloudy", "pump down", "no flow", "tripped", "motor", "heater error"
    )

    fun defaultChecklistTemplates(): List<QaChecklistTemplateItem> = listOf(
        // Residential Checklist
        QaChecklistTemplateItem("skimmer_baskets", "Skimmer baskets emptied", "RESIDENTIAL", true),
        QaChecklistTemplateItem("pump_basket", "Pump basket emptied", "RESIDENTIAL", true),
        QaChecklistTemplateItem("surface_skimmed", "Water surface skimmed", "RESIDENTIAL", true),
        QaChecklistTemplateItem("walls_brushed", "Pool walls & steps brushed", "RESIDENTIAL", true),
        QaChecklistTemplateItem("vacuumed", "Vacuumed or robotic cleaner checked", "RESIDENTIAL", true),
        QaChecklistTemplateItem("equipment_inspected", "Equipment pad inspected", "RESIDENTIAL", true),
        QaChecklistTemplateItem("gate_locked", "Gate latched & secured on departure", "RESIDENTIAL", true),
        QaChecklistTemplateItem("photo_proof", "Timestamped completion photo attached", "RESIDENTIAL", true),

        // Commercial Checklist (stricter health-code compliance)
        QaChecklistTemplateItem("skimmer_baskets", "Skimmer/gutter baskets cleared", "COMMERCIAL", true),
        QaChecklistTemplateItem("pump_basket", "Strainer basket inspected", "COMMERCIAL", true),
        QaChecklistTemplateItem("surface_skimmed", "Surface & deck debris removed", "COMMERCIAL", true),
        QaChecklistTemplateItem("walls_brushed", "Walls, tile & main drain visible", "COMMERCIAL", true),
        QaChecklistTemplateItem("vacuumed", "Pool floor vacuumed", "COMMERCIAL", true),
        QaChecklistTemplateItem("equipment_inspected", "Pump room & chemical feeders checked", "COMMERCIAL", true),
        QaChecklistTemplateItem("gate_locked", "Facility gate & pump room secured", "COMMERCIAL", true),
        QaChecklistTemplateItem("photo_proof", "Compliance photo proof attached", "COMMERCIAL", true),
        QaChecklistTemplateItem("flow_rate_logged", "Commercial flow rate (GPM) logged", "COMMERCIAL", true)
    )

    fun loadTemplates(context: Context, tenantId: String): List<QaChecklistTemplateItem> {
        return runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString("templates_$tenantId", null)
            if (raw.isNullOrBlank()) return defaultChecklistTemplates()
            parseTemplatesJson(raw).ifEmpty { defaultChecklistTemplates() }
        }.getOrDefault(defaultChecklistTemplates())
    }

    fun saveTemplates(context: Context, tenantId: String, templates: List<QaChecklistTemplateItem>) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString("templates_$tenantId", serializeTemplatesJson(templates)).apply()
        }
    }

    fun serializeTemplatesJson(templates: List<QaChecklistTemplateItem>): String {
        val arr = JSONArray()
        templates.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("key", item.key)
                    put("label", item.label)
                    put("propertyType", item.propertyType)
                    put("isRequired", item.isRequired)
                }
            )
        }
        return arr.toString()
    }

    fun parseTemplatesJson(json: String): List<QaChecklistTemplateItem> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val key = obj.optString("key").trim()
                    val label = obj.optString("label").trim()
                    if (key.isNotBlank() && label.isNotBlank()) {
                        add(
                            QaChecklistTemplateItem(
                                key = key,
                                label = label,
                                propertyType = obj.optString("propertyType", "RESIDENTIAL"),
                                isRequired = obj.optBoolean("isRequired", true)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun serializeFindings(findings: List<QaExceptionFinding>): String {
        val arr = JSONArray()
        findings.forEach { f ->
            arr.put(
                JSONObject().apply {
                    put("code", f.code)
                    put("title", f.title)
                    put("detail", f.detail)
                    put("severity", f.severity)
                }
            )
        }
        return arr.toString()
    }

    fun parseFindings(json: String): List<QaExceptionFinding> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        QaExceptionFinding(
                            code = obj.optString("code", "QA_CHECK"),
                            title = obj.optString("title", "Quality Check"),
                            detail = obj.optString("detail", ""),
                            severity = obj.optString("severity", QaSeverity.INFO)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun evaluateServiceReport(
        report: ServiceReport,
        customer: Customer?,
        templates: List<QaChecklistTemplateItem> = defaultChecklistTemplates()
    ): ServiceQaEvaluation {
        val propertyType = if (customer?.propertyType.equals("COMMERCIAL", ignoreCase = true)) {
            "COMMERCIAL"
        } else {
            "RESIDENTIAL"
        }

        val applicableRequired = templates.filter {
            it.propertyType.equals(propertyType, ignoreCase = true) && it.isRequired
        }.ifEmpty {
            defaultChecklistTemplates().filter { it.propertyType == propertyType && it.isRequired }
        }

        val photoVerified = report.photoUri.isNotBlank()
        val findings = mutableListOf<QaExceptionFinding>()

        // 1. Evaluate configurable required checklist items
        var completedRequired = 0
        applicableRequired.forEach { item ->
            val passed = when (item.key) {
                "skimmer_baskets" -> report.skimmerBasketsEmptied
                "pump_basket" -> report.pumpBasketEmptied
                "surface_skimmed" -> report.surfaceSkimmed
                "walls_brushed" -> report.wallsBrushed
                "vacuumed" -> report.vacuumedOrRoboticChecked
                "equipment_inspected" -> report.equipmentInspected
                "gate_locked" -> report.gateLockedOnDeparture
                "photo_proof" -> photoVerified
                "flow_rate_logged" -> report.flowRateGpm > 0.0
                else -> true
            }
            if (passed) {
                completedRequired++
            } else {
                val sev = when (item.key) {
                    "gate_locked" -> QaSeverity.HIGH
                    "photo_proof", "flow_rate_logged" -> QaSeverity.WARNING
                    else -> QaSeverity.WARNING
                }
                findings.add(
                    QaExceptionFinding(
                        code = "CHECKLIST_${item.key.uppercase(Locale.US)}",
                        title = "Incomplete Required Step: ${item.label}",
                        detail = "$propertyType template requires '${item.label}' to be verified.",
                        severity = sev
                    )
                )
            }
        }

        val checklistPct = if (applicableRequired.isEmpty()) {
            100
        } else {
            ((completedRequired.toDouble() / applicableRequired.size.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        }

        // 2. Water chemistry safety bounds (deterministic)
        if (report.freeChlorine < 1.0 || report.freeChlorine > 7.5) {
            findings.add(
                QaExceptionFinding(
                    code = "CHEM_FREE_CL_OUT_OF_RANGE",
                    title = "Free Chlorine Out of Target Range",
                    detail = String.format(Locale.US, "Measured %.1f ppm (target 2.0–4.0 ppm).", report.freeChlorine),
                    severity = if (report.freeChlorine < 0.5 || report.freeChlorine > 10.0) QaSeverity.HIGH else QaSeverity.WARNING
                )
            )
        }
        if (report.pH < 7.0 || report.pH > 7.9) {
            findings.add(
                QaExceptionFinding(
                    code = "CHEM_PH_OUT_OF_RANGE",
                    title = "pH Balance Exception",
                    detail = String.format(Locale.US, "Measured pH %.2f (target 7.2–7.6).", report.pH),
                    severity = if (report.pH < 6.8 || report.pH > 8.2) QaSeverity.HIGH else QaSeverity.WARNING
                )
            )
        }
        if (report.totalAlkalinity < 60 || report.totalAlkalinity > 160) {
            findings.add(
                QaExceptionFinding(
                    code = "CHEM_TA_OUT_OF_RANGE",
                    title = "Total Alkalinity Drift",
                    detail = "Measured ${report.totalAlkalinity} ppm (target 80–120 ppm).",
                    severity = QaSeverity.INFO
                )
            )
        }

        // 3. Water clarity & filter pressure
        if (!report.waterClarity.equals("Crystal Clear", ignoreCase = true) && report.waterClarity.isNotBlank()) {
            findings.add(
                QaExceptionFinding(
                    code = "WATER_CLARITY_ALERT",
                    title = "Water Clarity Flag: ${report.waterClarity}",
                    detail = "Pool was not crystal clear at visit completion; review chemical follow-up.",
                    severity = if (report.waterClarity.contains("Algae", ignoreCase = true)) QaSeverity.HIGH else QaSeverity.WARNING
                )
            )
        }
        if (report.filterPressurePsi >= 24) {
            findings.add(
                QaExceptionFinding(
                    code = "HIGH_FILTER_PSI",
                    title = "Elevated Filter Pressure (${report.filterPressurePsi} PSI)",
                    detail = "Pressure is >= 24 PSI; consider scheduling a filter cleaning or backwash.",
                    severity = QaSeverity.WARNING
                )
            )
        }

        // 4. Service duration sanity check (advisory only — could be quick check or timer started late)
        if (report.serviceDurationMinutes in 1..7) {
            findings.add(
                QaExceptionFinding(
                    code = "SHORT_VISIT_DURATION",
                    title = "Short Logged Visit (${report.serviceDurationMinutes} min)",
                    detail = "Logged duration is under 8 minutes. Confirm whether timer started late or stop was a quick check (advisory only).",
                    severity = QaSeverity.INFO
                )
            )
        }

        // 5. Technician observation scan for repair/equipment issues
        val notesLower = report.technicianNotes.lowercase(Locale.US)
        val matchedKeywords = OBSERVATION_ISSUE_KEYWORDS.filter { notesLower.contains(it) }
        if (matchedKeywords.isNotEmpty()) {
            findings.add(
                QaExceptionFinding(
                    code = "TECH_OBSERVATION_FOLLOWUP",
                    title = "Technician Reported Potential Issue",
                    detail = "Notes mention: ${matchedKeywords.joinToString(", ")}. Review for possible repair work order.",
                    severity = QaSeverity.WARNING
                )
            )
        }

        val overallSeverity = when {
            findings.any { it.severity == QaSeverity.HIGH } -> QaSeverity.HIGH
            findings.any { it.severity == QaSeverity.WARNING } -> QaSeverity.WARNING
            else -> QaSeverity.INFO
        }

        return ServiceQaEvaluation(
            reportId = report.id,
            checklistCompletionPercent = checklistPct,
            photoVerified = photoVerified,
            overallSeverity = overallSeverity,
            findings = findings,
            nonPunitivePolicyEnforced = true
        )
    }

    fun buildReviewEntity(
        tenantId: String,
        report: ServiceReport,
        evaluation: ServiceQaEvaluation,
        existingReview: ServiceQaReviewEntity? = null
    ): ServiceQaReviewEntity {
        val now = System.currentTimeMillis()
        return ServiceQaReviewEntity(
            id = existingReview?.id ?: "qa_${report.id}",
            tenantId = tenantId,
            reportId = report.id,
            customerId = report.customerId,
            customerName = report.customerName,
            technicianName = report.technicianName,
            serviceTimestamp = report.serviceTimestamp,
            severity = evaluation.overallSeverity,
            exceptionsJson = serializeFindings(evaluation.findings),
            checklistCompletionPercent = evaluation.checklistCompletionPercent,
            photoVerified = evaluation.photoVerified,
            aiAdvisorySummary = existingReview?.aiAdvisorySummary.orEmpty(),
            nonPunitivePolicyEnforced = true,
            reviewStatus = existingReview?.reviewStatus ?: if (evaluation.requiresAdminReview) {
                QaReviewStatus.PENDING_REVIEW
            } else {
                QaReviewStatus.APPROVED
            },
            reviewedBy = existingReview?.reviewedBy.orEmpty(),
            reviewedAtMillis = existingReview?.reviewedAtMillis,
            adminNotes = existingReview?.adminNotes.orEmpty(),
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = now
        )
    }
}
