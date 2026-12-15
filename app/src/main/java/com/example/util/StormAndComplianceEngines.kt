package com.example.util

import com.example.data.model.CommercialInspectionPolicy
import com.example.data.model.CommercialInspectionRecord
import com.example.data.model.ComplianceCorrectiveAction
import com.example.data.model.CorrectiveActionSeverity
import com.example.data.model.Customer
import com.example.data.model.CustomerCommunicationConsent
import com.example.data.model.OperatorCertification
import com.example.data.model.ServiceReport
import com.example.data.model.StormAlertLevel
import com.example.data.model.StormChecklistItem
import com.example.data.model.StormEventState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// =============================================================================
// 1. FLORIDA HURRICANE & STORM MANAGEMENT ENGINE
// =============================================================================

data class AffectedStormCustomer(
    val customer: Customer,
    val riskTags: List<String>,
    val hasEmergencyConsent: Boolean,
    val isCommercial: Boolean
)

object StormManagementEngine {

    fun defaultFloridaChecklists(): List<StormChecklistItem> = listOf(
        // Pre-Storm Phase
        StormChecklistItem(
            id = "pre_hydrostatic",
            phase = "PRE_STORM",
            title = "Keep pools FULL (Never drain before a hurricane)",
            guidance = "Florida high water tables can pop fiberglass/gunite shells out of the ground if drained. Lower only 1–2 inches below coping if heavy rain is forecast."
        ),
        StormChecklistItem(
            id = "pre_breakers",
            phase = "PRE_STORM",
            title = "Advise power-off at equipment pad breaker prior to landfall",
            guidance = "Shut off pump, heater, salt cell, and automation breakers before flood surge or wind gusts hit to prevent motor burnouts and electrical shorts."
        ),
        StormChecklistItem(
            id = "pre_superchlorinate",
            phase = "PRE_STORM",
            title = "Pre-treat pools with liquid chlorine & polyquat algaecide",
            guidance = "Boost free chlorine to 5–8 ppm and add non-copper algaecide to guard against rain dilution and organic storm debris."
        ),
        StormChecklistItem(
            id = "pre_skimmers_deck",
            phase = "PRE_STORM",
            title = "Clear skimmers, check overflow drains & secure deck items",
            guidance = "Confirm deck drains are clear and remind homeowners to store poles, vacuums, and loose patio furniture indoors (never throw chairs into the pool)."
        ),
        StormChecklistItem(
            id = "pre_depot_inventory",
            phase = "PRE_STORM",
            title = "Stage hurricane recovery stock (bleach, acid, filters, seals)",
            guidance = "Verify depot stock of liquid chlorine, muriatic acid, phosphate remover, clarifier, and extra shaft seals/baskets before supplier closures."
        ),
        StormChecklistItem(
            id = "pre_customer_comms",
            phase = "PRE_STORM",
            title = "Send pre-storm route suspension & prep advisory",
            guidance = "Notify all affected route days of service shift windows and safety guidelines while respecting customer communication consent."
        ),
        // Post-Storm Recovery Phase
        StormChecklistItem(
            id = "post_electrical_safety",
            phase = "POST_STORM",
            title = "Inspect equipment pads for standing water & downed lines",
            guidance = "Never energize a submerged pump motor or automation panel. Document flood damage photos immediately for homeowner insurance."
        ),
        StormChecklistItem(
            id = "post_commercial_first",
            phase = "POST_STORM",
            title = "Prioritize commercial pools & high-debris accounts",
            guidance = "Verify commercial 64E-9 sanitizer levels, main drain visibility, and safety gates before reopening any community pool."
        ),
        StormChecklistItem(
            id = "post_debris_and_shock",
            phase = "POST_STORM",
            title = "Heavy leaf/debris extraction, filter clean & shock recovery",
            guidance = "Remove organic load with leaf rakes before vacuuming through main filtration; backwash/rinse cartridges and rebalance pH, TA, and chlorine."
        ),
        StormChecklistItem(
            id = "post_recovery_dispatch",
            phase = "POST_STORM",
            title = "Dispatch Post-Storm Recovery Work Orders & update ETAs",
            guidance = "Queue extra-billable storm cleanup / equipment repair tickets and broadcast updated recovery day schedules."
        )
    )

    fun identifyAffectedCustomers(
        customers: List<Customer>,
        storm: StormEventState,
        consentsByCustomerId: Map<String, CustomerCommunicationConsent>
    ): List<AffectedStormCustomer> {
        val activeCustomers = customers.filter { it.isActive }
        val dayFilter = storm.targetDays.map { it.trim().lowercase(Locale.US) }.filter { it.isNotBlank() }.toSet()
        val areaKeywords = storm.targetAreasCsv
            .split(",", ";", "\n")
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotBlank() }

        return activeCustomers.mapNotNull { customer ->
            val dayMatch = dayFilter.isEmpty() ||
                customer.serviceDayOfWeek.trim().lowercase(Locale.US) in dayFilter
            val addressLower = customer.address.lowercase(Locale.US)
            val areaMatch = areaKeywords.isEmpty() || areaKeywords.any { kw -> addressLower.contains(kw) }
            if (!dayMatch || !areaMatch) return@mapNotNull null

            val tags = buildList {
                if (customer.propertyType.equals("COMMERCIAL", ignoreCase = true)) {
                    add("Commercial 64E-9 Priority")
                }
                if (customer.surfaceType.contains("Fiberglass", ignoreCase = true) ||
                    customer.surfaceType.contains("Vinyl", ignoreCase = true)
                ) {
                    add("Hydrostatic Shell Risk")
                }
                if (customer.poolType.contains("Salt", ignoreCase = true)) {
                    add("Salt Cell / Pad Surge Risk")
                }
                if (customer.serviceDayOfWeek.isNotBlank()) {
                    add("${customer.serviceDayOfWeek} Route")
                }
            }
            val consent = consentsByCustomerId[customer.id]
            val hasEmergencyConsent = consent?.stormEmergencyAlertsOptIn ?: true
            AffectedStormCustomer(
                customer = customer,
                riskTags = tags,
                hasEmergencyConsent = hasEmergencyConsent,
                isCommercial = customer.propertyType.equals("COMMERCIAL", ignoreCase = true)
            )
        }.sortedWith(
            compareByDescending<AffectedStormCustomer> { it.isCommercial }
                .thenBy { it.customer.serviceDayOfWeek }
                .thenBy { it.customer.name }
        )
    }

    fun buildEmergencyAdvisoryText(
        storm: StormEventState,
        templateType: String, // "PRE_STORM", "SUSPENDED", "RECOVERY"
        companyName: String,
        rescheduledDay: String = ""
    ): String {
        val label = storm.stormName.ifBlank { "severe Florida weather" }
        val landfall = storm.expectedLandfallText.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
        return when (templateType.uppercase(Locale.US)) {
            "SUSPENDED" -> {
                val shift = if (rescheduledDay.isNotBlank()) " Your pool service has been shifted to $rescheduledDay." else " We will text your revised recovery service day as soon as roads are safe."
                "[$companyName Storm Alert] Due to $label$landfall, routine pool routes are temporarily suspended for crew safety.$shift Please keep your pool full and shut off pool equipment breakers before peak winds arrive."
            }
            "RECOVERY" -> {
                "[$companyName Post-Storm Recovery] Our crews are actively running post-storm recovery routes following $label. Please leave equipment breakers OFF if your pad flooded — reply if you have heavy debris or downed screen panels so we can prioritize your recovery visit."
            }
            else -> {
                "[$companyName Hurricane Prep Advisory] Ahead of $label$landfall: (1) Do NOT drain your pool, (2) store loose deck items indoors (never in the pool), and (3) turn off pool equipment breakers before storm arrival. We are monitoring conditions and will keep you updated."
            }
        }
    }
}

// =============================================================================
// 2. COMMERCIAL POOL COMPLIANCE ENGINE (FLORIDA FAC 64E-9)
// =============================================================================

data class CommercialEvaluationResult(
    val passed: Boolean,
    val findings: List<String>,
    val highestSeverity: CorrectiveActionSeverity?
)

enum class CertExpirationStatus(val label: String) {
    VALID("Active"),
    EXPIRING_SOON("Expiring <60d"),
    EXPIRED("Expired")
}

object CommercialComplianceEngine {

    fun evaluateInspection(
        record: CommercialInspectionRecord,
        policy: CommercialInspectionPolicy,
        isSpa: Boolean = false
    ): CommercialEvaluationResult {
        val findings = mutableListOf<String>()
        var severity: CorrectiveActionSeverity? = null

        fun addFinding(msg: String, sev: CorrectiveActionSeverity) {
            findings += msg
            if (severity == null || sev.ordinal < severity!!.ordinal) {
                severity = sev
            }
        }

        val fcMin = if (isSpa) policy.spaFreeChlorineMin else policy.poolFreeChlorineMin
        val fcMax = if (isSpa) policy.spaFreeChlorineMax else policy.poolFreeChlorineMax
        record.freeChlorine?.let { fc ->
            if (fc < fcMin) {
                addFinding(
                    "Free Chlorine ${String.format(Locale.US, "%.1f", fc)} ppm is below ${policy.jurisdictionLabel} minimum ($fcMin ppm).",
                    CorrectiveActionSeverity.IMMEDIATE_CLOSURE
                )
            } else if (fc > fcMax) {
                addFinding(
                    "Free Chlorine ${String.format(Locale.US, "%.1f", fc)} ppm exceeds maximum ($fcMax ppm).",
                    CorrectiveActionSeverity.IMMEDIATE_CLOSURE
                )
            }
        }

        record.ph?.let { ph ->
            if (ph < policy.phMin || ph > policy.phMax) {
                addFinding(
                    "pH ${String.format(Locale.US, "%.2f", ph)} is outside required ${policy.phMin}–${policy.phMax} range.",
                    CorrectiveActionSeverity.URGENT_24H
                )
            }
        }

        record.cyanuricAcid?.let { cya ->
            if (cya > policy.maxCyanuricAcidPpm) {
                addFinding(
                    "Cyanuric Acid ${String.format(Locale.US, "%.0f", cya)} ppm exceeds commercial limit (${policy.maxCyanuricAcidPpm.toInt()} ppm).",
                    CorrectiveActionSeverity.URGENT_24H
                )
            }
        }

        if (!record.mainDrainVisible || !record.waterClarityClear) {
            addFinding(
                "Main drain visibility / water clarity failed — pool must remain closed until bottom drain is clearly visible.",
                CorrectiveActionSeverity.IMMEDIATE_CLOSURE
            )
        }
        if (policy.requireVgbDrainVerification && !record.vgbCoversCompliant) {
            addFinding(
                "VGB anti-entrapment main drain cover damaged, loose, or expired.",
                CorrectiveActionSeverity.IMMEDIATE_CLOSURE
            )
        }
        if (policy.requireSafetyEquipmentAudit && !record.safetyEquipmentPresent) {
            addFinding(
                "Required lifesaving equipment (shepherd's hook / life ring / depth signage) incomplete.",
                CorrectiveActionSeverity.URGENT_24H
            )
        }
        if (!record.selfLatchingGateOk) {
            addFinding(
                "Perimeter barrier or self-closing/self-latching gate failed closure test.",
                CorrectiveActionSeverity.IMMEDIATE_CLOSURE
            )
        }
        if (!record.emergencyPhoneWorking) {
            addFinding(
                "Poolside emergency phone/signage check failed.",
                CorrectiveActionSeverity.URGENT_24H
            )
        }

        return CommercialEvaluationResult(
            passed = findings.isEmpty(),
            findings = findings,
            highestSeverity = severity
        )
    }

    fun evaluateServiceReportAgainstPolicy(
        report: ServiceReport,
        policy: CommercialInspectionPolicy
    ): CommercialEvaluationResult {
        val synthetic = CommercialInspectionRecord(
            customerId = report.customerId,
            customerName = report.customerName,
            inspectorName = report.technicianName,
            inspectedAtMillis = report.serviceTimestamp,
            freeChlorine = report.freeChlorine,
            ph = report.pH,
            cyanuricAcid = report.cyanuricAcid.toDouble(),
            flowRateGpm = report.flowRateGpm,
            waterClarityClear = true,
            mainDrainVisible = true,
            safetyEquipmentPresent = true,
            selfLatchingGateOk = true,
            emergencyPhoneWorking = true,
            vgbCoversCompliant = true
        )
        return evaluateInspection(synthetic, policy, isSpa = false)
    }

    fun evaluateCertificationStatus(
        cert: OperatorCertification,
        nowMillis: Long = System.currentTimeMillis()
    ): CertExpirationStatus {
        val daysLeft = (cert.expiresAtMillis - nowMillis) / (24L * 60 * 60 * 1000L)
        return when {
            daysLeft < 0 -> CertExpirationStatus.EXPIRED
            daysLeft <= 60 -> CertExpirationStatus.EXPIRING_SOON
            else -> CertExpirationStatus.VALID
        }
    }

    fun buildRegulatoryComplianceHtml(
        companyName: String,
        policy: CommercialInspectionPolicy,
        commercialCustomers: List<Customer>,
        inspections: List<CommercialInspectionRecord>,
        reports: List<ServiceReport>,
        correctiveActions: List<ComplianceCorrectiveAction>,
        certifications: List<OperatorCertification>
    ): String {
        val df = SimpleDateFormat("MMM d, yyyy h:mm a", Locale.US)
        val shortDate = SimpleDateFormat("MMM d, yyyy", Locale.US)
        val generated = df.format(Date())
        fun esc(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

        val inspRows = inspections.take(30).joinToString("") { r ->
            val statusColor = if (r.passed) "#047857" else "#B91C1C"
            val statusLabel = if (r.passed) "PASS" else "ACTION REQ"
            """
            <tr>
              <td>${esc(df.format(Date(r.inspectedAtMillis)))}</td>
              <td>${esc(r.customerName)} (${esc(r.bodyName)})</td>
              <td>${r.freeChlorine?.let { String.format(Locale.US, "%.1f", it) } ?: "—"}</td>
              <td>${r.ph?.let { String.format(Locale.US, "%.2f", it) } ?: "—"}</td>
              <td>${r.cyanuricAcid?.let { String.format(Locale.US, "%.0f", it) } ?: "—"}</td>
              <td style="color:$statusColor;font-weight:700;">$statusLabel</td>
              <td>${esc(r.inspectorName)}</td>
            </tr>
            """.trimIndent()
        }.ifBlank { "<tr><td colspan='7'>No dedicated health-department inspections logged yet.</td></tr>" }

        val chemRows = reports.filter { rep ->
            commercialCustomers.any { it.id == rep.customerId }
        }.sortedByDescending { it.serviceTimestamp }.take(25).joinToString("") { rep ->
            val eval = evaluateServiceReportAgainstPolicy(rep, policy)
            val color = if (eval.passed) "#047857" else "#B91C1C"
            """
            <tr>
              <td>${esc(df.format(Date(rep.serviceTimestamp)))}</td>
              <td>${esc(rep.customerName)}</td>
              <td>${String.format(Locale.US, "%.1f", rep.freeChlorine)}</td>
              <td>${String.format(Locale.US, "%.2f", rep.pH)}</td>
              <td>${rep.cyanuricAcid}</td>
              <td style="color:$color;font-weight:700;">${if (eval.passed) "COMPLIANT" else "OUT OF RANGE"}</td>
            </tr>
            """.trimIndent()
        }.ifBlank { "<tr><td colspan='6'>No commercial service chemical logs recorded yet.</td></tr>" }

        val caRows = correctiveActions.take(25).joinToString("") { a ->
            """
            <tr>
              <td>${esc(a.customerName)}</td>
              <td>${esc(a.severity.label)}</td>
              <td>${esc(a.issueSummary)}</td>
              <td>${if (a.resolved) "Resolved by ${esc(a.resolvedBy)}: ${esc(a.resolutionNotes)}" else "OPEN"}</td>
            </tr>
            """.trimIndent()
        }.ifBlank { "<tr><td colspan='4'>No corrective actions logged.</td></tr>" }

        val certRows = certifications.joinToString("") { c ->
            val status = evaluateCertificationStatus(c)
            """
            <tr>
              <td>${esc(c.holderName)} (${esc(c.roleLabel)})</td>
              <td>${esc(c.certificationTitle)}</td>
              <td>${esc(c.licenseNumber)}</td>
              <td>${esc(shortDate.format(Date(c.expiresAtMillis)))} (${esc(status.label)})</td>
            </tr>
            """.trimIndent()
        }.ifBlank { "<tr><td colspan='4'>No operator certifications entered yet.</td></tr>" }

        return """
        <!DOCTYPE html>
        <html>
        <head>
          <meta charset="utf-8" />
          <style>
            body { font-family: Arial, sans-serif; color: #0F172A; margin: 24px; font-size: 12px; }
            h1 { color: #0C4A6E; margin-bottom: 4px; font-size: 20px; }
            h2 { color: #0369A1; margin-top: 18px; border-bottom: 1px solid #CBD5E1; padding-bottom: 4px; font-size: 14px; }
            .meta { color: #475569; margin-bottom: 14px; }
            .policy-box { background: #F0F9FF; border: 1px solid #BAE6FD; border-radius: 8px; padding: 10px; }
            table { width: 100%; border-collapse: collapse; margin-top: 8px; }
            th, td { border: 1px solid #CBD5E1; padding: 6px; text-align: left; }
            th { background: #F1F5F9; font-weight: 700; }
          </style>
        </head>
        <body>
          <h1>${esc(companyName)} — Commercial Pool Regulatory Compliance Packet</h1>
          <div class="meta">Jurisdiction Standard: <strong>${esc(policy.jurisdictionLabel)}</strong> • Generated $generated • Tracked Commercial Facilities: ${commercialCustomers.size}</div>
          <div class="policy-box">
            <strong>Configured Standards:</strong>
            Pool FC ${policy.poolFreeChlorineMin}–${policy.poolFreeChlorineMax} ppm •
            Spa FC ${policy.spaFreeChlorineMin}–${policy.spaFreeChlorineMax} ppm •
            pH ${policy.phMin}–${policy.phMax} •
            Max CYA ${policy.maxCyanuricAcidPpm.toInt()} ppm •
            Safety Audit: ${if (policy.requireSafetyEquipmentAudit) "Required" else "Optional"} •
            VGB Main Drain Check: ${if (policy.requireVgbDrainVerification) "Required" else "Optional"}
          </div>
          <h2>1. Operator & CPO Certifications</h2>
          <table>
            <tr><th>Operator</th><th>Certification</th><th>License #</th><th>Expiration</th></tr>
            $certRows
          </table>
          <h2>2. Formal Regulatory Inspection Logs</h2>
          <table>
            <tr><th>Date</th><th>Facility / Body</th><th>FC</th><th>pH</th><th>CYA</th><th>Result</th><th>Inspector</th></tr>
            $inspRows
          </table>
          <h2>3. Commercial Water Chemistry Service Logs</h2>
          <table>
            <tr><th>Date</th><th>Facility</th><th>FC</th><th>pH</th><th>CYA</th><th>Compliance</th></tr>
            $chemRows
          </table>
          <h2>4. Corrective Actions Audit Trail</h2>
          <table>
            <tr><th>Facility</th><th>Severity</th><th>Finding</th><th>Resolution</th></tr>
            $caRows
          </table>
        </body>
        </html>
        """.trimIndent()
    }
}
