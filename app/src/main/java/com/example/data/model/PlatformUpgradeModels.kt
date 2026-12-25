package com.example.data.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

// =============================================================================
// 1. FLORIDA HURRICANE & STORM MANAGEMENT MODELS
// =============================================================================

enum class StormAlertLevel(val label: String, val badgeText: String) {
    ALL_CLEAR("All Clear — Blue Sky Operations", "ALL CLEAR"),
    TROPICAL_WATCH("Tropical Storm Watch", "TS WATCH"),
    HURRICANE_WATCH("Hurricane Watch (48h)", "HURR WATCH"),
    HURRICANE_WARNING("Hurricane Warning (Cat 1–5)", "WARNING"),
    POST_STORM_RECOVERY("Post-Storm Recovery Dispatch", "RECOVERY")
}

data class StormChecklistItem(
    val id: String,
    val phase: String, // "PRE_STORM" or "POST_STORM"
    val title: String,
    val guidance: String,
    val completed: Boolean = false,
    val completedBy: String = "",
    val completedAtMillis: Long = 0L
)

data class StormEventState(
    val id: String = "storm_active",
    val stormName: String = "",
    val alertLevel: StormAlertLevel = StormAlertLevel.ALL_CLEAR,
    val targetAreasCsv: String = "",
    val targetDays: List<String> = emptyList(),
    val expectedLandfallText: String = "",
    val checklists: List<StormChecklistItem> = emptyList(),
    val rescheduledCustomerCount: Int = 0,
    val emergencyAlertsSentCount: Int = 0,
    val recoveryWorkOrdersCreated: Int = 0,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

// =============================================================================
// 2. COMMERCIAL POOL COMPLIANCE MODELS (FLORIDA FAC 64E-9)
// =============================================================================

data class CommercialInspectionPolicy(
    val jurisdictionLabel: String = "Florida DOH FAC 64E-9",
    val poolFreeChlorineMin: Double = 1.0,
    val poolFreeChlorineMax: Double = 10.0,
    val spaFreeChlorineMin: Double = 2.0,
    val spaFreeChlorineMax: Double = 10.0,
    val phMin: Double = 7.2,
    val phMax: Double = 7.8,
    val maxCyanuricAcidPpm: Double = 40.0,
    val maxCombinedChlorinePpm: Double = 0.2,
    val requiredDailyChecksPerDay: Int = 1,
    val requireSafetyEquipmentAudit: Boolean = true,
    val requireVgbDrainVerification: Boolean = true
)

data class CommercialInspectionRecord(
    val id: String = "insp_${UUID.randomUUID().toString().take(8)}",
    val customerId: String,
    val customerName: String,
    val bodyName: String = "Main Commercial Pool",
    val inspectorName: String,
    val inspectedAtMillis: Long = System.currentTimeMillis(),
    val freeChlorine: Double? = null,
    val ph: Double? = null,
    val cyanuricAcid: Double? = null,
    val flowRateGpm: Double? = null,
    val waterClarityClear: Boolean = true,
    val mainDrainVisible: Boolean = true,
    val safetyEquipmentPresent: Boolean = true,
    val selfLatchingGateOk: Boolean = true,
    val emergencyPhoneWorking: Boolean = true,
    val vgbCoversCompliant: Boolean = true,
    val notes: String = "",
    val passed: Boolean = true,
    val findings: List<String> = emptyList()
)

enum class CorrectiveActionSeverity(val label: String) {
    IMMEDIATE_CLOSURE("Immediate Closure Required"),
    URGENT_24H("24-Hour Correction"),
    ROUTINE("Routine Follow-Up")
}

data class ComplianceCorrectiveAction(
    val id: String = "ca_${UUID.randomUUID().toString().take(8)}",
    val customerId: String,
    val customerName: String,
    val issueSummary: String,
    val severity: CorrectiveActionSeverity = CorrectiveActionSeverity.URGENT_24H,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val resolved: Boolean = false,
    val resolutionNotes: String = "",
    val resolvedBy: String = "",
    val resolvedAtMillis: Long = 0L,
    val linkedWorkOrderId: String = ""
)

data class OperatorCertification(
    val id: String = "cert_${UUID.randomUUID().toString().take(8)}",
    val holderName: String,
    val roleLabel: String = "Field Technician",
    val certificationTitle: String = "Certified Pool Operator (CPO)",
    val licenseNumber: String,
    val issuingBody: String = "PHTA / Florida DOH",
    val issuedAtMillis: Long = System.currentTimeMillis(),
    val expiresAtMillis: Long = System.currentTimeMillis() + 365L * 24 * 60 * 60 * 1000L * 2
)

// =============================================================================
// 3. RAINBOW POOLS TRAINING ACADEMY MODELS
// =============================================================================

data class TrainingQuizQuestion(
    val id: String,
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

data class TrainingModuleDefinition(
    val id: String,
    val title: String,
    val category: String,
    val durationMinutes: Int,
    val difficulty: String,
    val summary: String,
    val keyLessons: List<String>,
    val quiz: List<TrainingQuizQuestion>,
    val track: String = "Core Foundation",
    val passThresholdPercent: Int = 80,
    val xpPoints: Int = 100,
    val videoUrl: String = "",
    val videoTitle: String = "",
    val videoChannel: String = ""
)

data class TrainingVideoResource(
    val id: String,
    val title: String,
    val channel: String,
    val topic: String,
    val durationLabel: String,
    val description: String,
    val url: String
)

data class EquipmentErrorCodeRef(
    val brand: String,
    val code: String,
    val equipment: String,
    val meaning: String,
    val quickFix: String
)

data class StudyFlashcard(
    val id: String,
    val category: String,
    val front: String,
    val back: String
)

data class TechCareerTier(
    val title: String,
    val levelNumber: Int,
    val currentXp: Int,
    val nextTierXp: Int,
    val nextTierTitle: String,
    val badgeSummary: String
)

data class EquipmentTroubleshootingGuide(
    val id: String,
    val equipmentCategory: String,
    val symptomTitle: String,
    val urgency: String,
    val diagnosticSteps: List<String>,
    val probableCauses: List<String>,
    val fieldFixes: List<String>
)

data class ChemicalSafetyProcedure(
    val id: String,
    val title: String,
    val hazardClass: String,
    val requiredPpe: String,
    val handlingSteps: List<String>,
    val emergencyResponse: String
)

data class TechnicianTrainingProgress(
    val id: String = "prog_${UUID.randomUUID().toString().take(8)}",
    val tenantId: String = "",
    val technicianId: String = "",
    val technicianName: String,
    val moduleId: String,
    val curriculumVersion: String = "v2.0",
    val attemptId: String = "",
    val completedLessonsCount: Int = 0,
    val bestQuizScorePercent: Int = 0,
    val passed: Boolean = false,
    val passedAtMillis: Long = 0L,
    val completedAtMillis: Long = 0L,
    val certificateCode: String = "",
    val syncStatus: String = "SAVED_LOCAL"
)

// =============================================================================
// 4. UNIFIED COMMUNICATIONS CENTER MODELS
// =============================================================================

enum class CommChannel(val label: String) {
    SMS("SMS"),
    EMAIL("Email"),
    PHONE("Phone Call"),
    PORTAL("Portal")
}

enum class CommDirection(val label: String) {
    OUTBOUND("Outbound"),
    INBOUND("Inbound")
}

data class UnifiedCommMessage(
    val id: String = "comm_${UUID.randomUUID().toString().take(8)}",
    val customerId: String,
    val customerName: String,
    val channel: CommChannel,
    val direction: CommDirection = CommDirection.OUTBOUND,
    val subject: String = "",
    val body: String,
    val authorName: String = "",
    val status: String = "Logged", // "Sent", "Logged", "Draft", "Opened App", "Failed"
    val aiAssisted: Boolean = false,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class AppointmentCallbackRequest(
    val id: String = "appt_${UUID.randomUUID().toString().take(8)}",
    val customerId: String,
    val customerName: String,
    val requestType: String, // "Repair Visit", "Filter Clean", "Green Pool Recovery", "Callback", "Quote Review"
    val preferredDate: String,
    val notes: String,
    val status: String = "PENDING", // "PENDING", "CONFIRMED", "CONVERTED_TO_WO", "DECLINED"
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class CustomerCommunicationConsent(
    val customerId: String,
    val smsServiceAlertsOptIn: Boolean = true,
    val emailReportsAndBillingOptIn: Boolean = true,
    val stormEmergencyAlertsOptIn: Boolean = true,
    val marketingOffersOptIn: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val updatedBy: String = "Default Policy"
)

// =============================================================================
// 5. INTEGRATION MARKETPLACE MODELS
// =============================================================================

enum class IntegrationCategory(val label: String) {
    ACCOUNTING("Accounting"),
    PAYMENTS("Payments"),
    SUPPLIERS("Suppliers"),
    MAPPING("Mapping"),
    WEATHER("Weather"),
    AI_PROVIDERS("AI Providers")
}

enum class IntegrationStatus(val label: String) {
    CONNECTED("Connected"),
    CONFIGURED("Configured"),
    AVAILABLE("Available"),
    ATTENTION("Needs Setup")
}

data class IntegrationConnector(
    val id: String,
    val name: String,
    val category: IntegrationCategory,
    val description: String,
    val capabilities: List<String>,
    val enabled: Boolean = false,
    val status: IntegrationStatus = IntegrationStatus.AVAILABLE,
    val syncMode: String = "Manual / On-Demand",
    val endpointOrAccountLabel: String = "",
    val lastSyncMillis: Long = 0L,
    val lastHealthMessage: String = "Ready to connect"
)

// =============================================================================
// 6. DIGITAL DOCUMENT MANAGEMENT MODELS
// =============================================================================

enum class DigitalDocumentCategory(val label: String) {
    SERVICE_AGREEMENT("Service Agreements"),
    WARRANTY("Warranties"),
    SAFETY_DATA_SHEET("Safety Data Sheets"),
    EMPLOYEE_DOCUMENT("Employee Docs"),
    BRANDED_REPORT("Branded Reports")
}

data class DigitalDocumentRecord(
    val id: String = "doc_${UUID.randomUUID().toString().take(8)}",
    val title: String,
    val category: DigitalDocumentCategory,
    val relatedEntityId: String = "", // customerId, technicianId, equipmentId, or chemical name
    val relatedEntityName: String = "",
    val summary: String = "",
    val bodyContent: String = "",
    val version: String = "1.0",
    val requiresSignature: Boolean = false,
    val signedByName: String = "",
    val signatureStrokeData: String = "",
    val signedAtMillis: Long = 0L,
    val signatureDigest: String = "",
    val expiresAtMillis: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val isSigned: Boolean get() = signedByName.isNotBlank() && signedAtMillis > 0L
}

// =============================================================================
// AGGREGATE PERSISTED STATE & JSON CODEC
// =============================================================================

data class PlatformUpgradesState(
    val stormEvent: StormEventState = StormEventState(),
    val compliancePolicy: CommercialInspectionPolicy = CommercialInspectionPolicy(),
    val inspections: List<CommercialInspectionRecord> = emptyList(),
    val correctiveActions: List<ComplianceCorrectiveAction> = emptyList(),
    val operatorCertifications: List<OperatorCertification> = emptyList(),
    val trainingProgress: List<TechnicianTrainingProgress> = emptyList(),
    val safetyAcknowledgments: Map<String, Long> = emptyMap(), // "tenantId::techId::procedureId" (legacy: "techName::procedureId") -> timestamp
    val commMessages: List<UnifiedCommMessage> = emptyList(),
    val appointmentRequests: List<AppointmentCallbackRequest> = emptyList(),
    val commConsents: Map<String, CustomerCommunicationConsent> = emptyMap(),
    val integrations: List<IntegrationConnector> = emptyList(),
    val documents: List<DigitalDocumentRecord> = emptyList()
)

object PlatformUpgradesJsonCodec {
    fun encode(state: PlatformUpgradesState): String {
        val root = JSONObject()
        // 1. Storm
        val storm = JSONObject().apply {
            put("id", state.stormEvent.id)
            put("stormName", state.stormEvent.stormName)
            put("alertLevel", state.stormEvent.alertLevel.name)
            put("targetAreasCsv", state.stormEvent.targetAreasCsv)
            put("targetDays", JSONArray(state.stormEvent.targetDays))
            put("expectedLandfallText", state.stormEvent.expectedLandfallText)
            put("rescheduledCustomerCount", state.stormEvent.rescheduledCustomerCount)
            put("emergencyAlertsSentCount", state.stormEvent.emergencyAlertsSentCount)
            put("recoveryWorkOrdersCreated", state.stormEvent.recoveryWorkOrdersCreated)
            put("updatedAtMillis", state.stormEvent.updatedAtMillis)
            put("checklists", JSONArray().apply {
                state.stormEvent.checklists.forEach { item ->
                    put(JSONObject().apply {
                        put("id", item.id)
                        put("phase", item.phase)
                        put("title", item.title)
                        put("guidance", item.guidance)
                        put("completed", item.completed)
                        put("completedBy", item.completedBy)
                        put("completedAtMillis", item.completedAtMillis)
                    })
                }
            })
        }
        root.put("stormEvent", storm)

        // 2. Compliance
        val pol = state.compliancePolicy
        root.put("compliancePolicy", JSONObject().apply {
            put("jurisdictionLabel", pol.jurisdictionLabel)
            put("poolFreeChlorineMin", pol.poolFreeChlorineMin)
            put("poolFreeChlorineMax", pol.poolFreeChlorineMax)
            put("spaFreeChlorineMin", pol.spaFreeChlorineMin)
            put("spaFreeChlorineMax", pol.spaFreeChlorineMax)
            put("phMin", pol.phMin)
            put("phMax", pol.phMax)
            put("maxCyanuricAcidPpm", pol.maxCyanuricAcidPpm)
            put("maxCombinedChlorinePpm", pol.maxCombinedChlorinePpm)
            put("requiredDailyChecksPerDay", pol.requiredDailyChecksPerDay)
            put("requireSafetyEquipmentAudit", pol.requireSafetyEquipmentAudit)
            put("requireVgbDrainVerification", pol.requireVgbDrainVerification)
        })
        root.put("inspections", JSONArray().apply {
            state.inspections.forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id)
                    put("customerId", r.customerId)
                    put("customerName", r.customerName)
                    put("bodyName", r.bodyName)
                    put("inspectorName", r.inspectorName)
                    put("inspectedAtMillis", r.inspectedAtMillis)
                    if (r.freeChlorine != null) put("freeChlorine", r.freeChlorine)
                    if (r.ph != null) put("ph", r.ph)
                    if (r.cyanuricAcid != null) put("cyanuricAcid", r.cyanuricAcid)
                    if (r.flowRateGpm != null) put("flowRateGpm", r.flowRateGpm)
                    put("waterClarityClear", r.waterClarityClear)
                    put("mainDrainVisible", r.mainDrainVisible)
                    put("safetyEquipmentPresent", r.safetyEquipmentPresent)
                    put("selfLatchingGateOk", r.selfLatchingGateOk)
                    put("emergencyPhoneWorking", r.emergencyPhoneWorking)
                    put("vgbCoversCompliant", r.vgbCoversCompliant)
                    put("notes", r.notes)
                    put("passed", r.passed)
                    put("findings", JSONArray(r.findings))
                })
            }
        })
        root.put("correctiveActions", JSONArray().apply {
            state.correctiveActions.forEach { a ->
                put(JSONObject().apply {
                    put("id", a.id)
                    put("customerId", a.customerId)
                    put("customerName", a.customerName)
                    put("issueSummary", a.issueSummary)
                    put("severity", a.severity.name)
                    put("createdAtMillis", a.createdAtMillis)
                    put("resolved", a.resolved)
                    put("resolutionNotes", a.resolutionNotes)
                    put("resolvedBy", a.resolvedBy)
                    put("resolvedAtMillis", a.resolvedAtMillis)
                    put("linkedWorkOrderId", a.linkedWorkOrderId)
                })
            }
        })
        root.put("operatorCertifications", JSONArray().apply {
            state.operatorCertifications.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id)
                    put("holderName", c.holderName)
                    put("roleLabel", c.roleLabel)
                    put("certificationTitle", c.certificationTitle)
                    put("licenseNumber", c.licenseNumber)
                    put("issuingBody", c.issuingBody)
                    put("issuedAtMillis", c.issuedAtMillis)
                    put("expiresAtMillis", c.expiresAtMillis)
                })
            }
        })

        // 3. Training Academy
        root.put("trainingProgress", JSONArray().apply {
            state.trainingProgress.forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id)
                    put("tenantId", p.tenantId)
                    put("technicianId", p.technicianId)
                    put("technicianName", p.technicianName)
                    put("moduleId", p.moduleId)
                    put("curriculumVersion", p.curriculumVersion)
                    put("attemptId", p.attemptId)
                    put("completedLessonsCount", p.completedLessonsCount)
                    put("bestQuizScorePercent", p.bestQuizScorePercent)
                    put("passed", p.passed)
                    put("passedAtMillis", p.passedAtMillis)
                    put("completedAtMillis", p.completedAtMillis)
                    put("certificateCode", p.certificateCode)
                    put("syncStatus", p.syncStatus)
                })
            }
        })
        root.put("safetyAcknowledgments", JSONObject().apply {
            state.safetyAcknowledgments.forEach { (k, v) -> put(k, v) }
        })

        // 4. Unified Communications
        root.put("commMessages", JSONArray().apply {
            state.commMessages.take(250).forEach { m ->
                put(JSONObject().apply {
                    put("id", m.id)
                    put("customerId", m.customerId)
                    put("customerName", m.customerName)
                    put("channel", m.channel.name)
                    put("direction", m.direction.name)
                    put("subject", m.subject)
                    put("body", m.body)
                    put("authorName", m.authorName)
                    put("status", m.status)
                    put("aiAssisted", m.aiAssisted)
                    put("timestampMillis", m.timestampMillis)
                })
            }
        })
        root.put("appointmentRequests", JSONArray().apply {
            state.appointmentRequests.forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id)
                    put("customerId", r.customerId)
                    put("customerName", r.customerName)
                    put("requestType", r.requestType)
                    put("preferredDate", r.preferredDate)
                    put("notes", r.notes)
                    put("status", r.status)
                    put("createdAtMillis", r.createdAtMillis)
                })
            }
        })
        root.put("commConsents", JSONArray().apply {
            state.commConsents.values.forEach { c ->
                put(JSONObject().apply {
                    put("customerId", c.customerId)
                    put("smsServiceAlertsOptIn", c.smsServiceAlertsOptIn)
                    put("emailReportsAndBillingOptIn", c.emailReportsAndBillingOptIn)
                    put("stormEmergencyAlertsOptIn", c.stormEmergencyAlertsOptIn)
                    put("marketingOffersOptIn", c.marketingOffersOptIn)
                    put("updatedAtMillis", c.updatedAtMillis)
                    put("updatedBy", c.updatedBy)
                })
            }
        })

        // 5. Integrations
        root.put("integrations", JSONArray().apply {
            state.integrations.forEach { i ->
                put(JSONObject().apply {
                    put("id", i.id)
                    put("name", i.name)
                    put("category", i.category.name)
                    put("description", i.description)
                    put("capabilities", JSONArray(i.capabilities))
                    put("enabled", i.enabled)
                    put("status", i.status.name)
                    put("syncMode", i.syncMode)
                    put("endpointOrAccountLabel", i.endpointOrAccountLabel)
                    put("lastSyncMillis", i.lastSyncMillis)
                    put("lastHealthMessage", i.lastHealthMessage)
                })
            }
        })

        // 6. Digital Documents
        root.put("documents", JSONArray().apply {
            state.documents.forEach { d ->
                put(JSONObject().apply {
                    put("id", d.id)
                    put("title", d.title)
                    put("category", d.category.name)
                    put("relatedEntityId", d.relatedEntityId)
                    put("relatedEntityName", d.relatedEntityName)
                    put("summary", d.summary)
                    put("bodyContent", d.bodyContent)
                    put("version", d.version)
                    put("requiresSignature", d.requiresSignature)
                    put("signedByName", d.signedByName)
                    put("signatureStrokeData", d.signatureStrokeData)
                    put("signedAtMillis", d.signedAtMillis)
                    put("signatureDigest", d.signatureDigest)
                    put("expiresAtMillis", d.expiresAtMillis)
                    put("createdAtMillis", d.createdAtMillis)
                })
            }
        })
        return root.toString()
    }

    fun decode(rawJson: String?): PlatformUpgradesState? {
        if (rawJson.isNullOrBlank()) return null
        return runCatching {
            val root = JSONObject(rawJson)
            val stormObj = root.optJSONObject("stormEvent")
            val stormEvent = if (stormObj != null) {
                val daysArr = stormObj.optJSONArray("targetDays")
                val days = buildList {
                    if (daysArr != null) {
                        for (i in 0 until daysArr.length()) {
                            val d = daysArr.optString(i)
                            if (d.isNotBlank()) add(d)
                        }
                    }
                }
                val chkArr = stormObj.optJSONArray("checklists")
                val checklists = buildList {
                    if (chkArr != null) {
                        for (i in 0 until chkArr.length()) {
                            val o = chkArr.optJSONObject(i) ?: continue
                            add(
                                StormChecklistItem(
                                    id = o.optString("id"),
                                    phase = o.optString("phase", "PRE_STORM"),
                                    title = o.optString("title"),
                                    guidance = o.optString("guidance"),
                                    completed = o.optBoolean("completed", false),
                                    completedBy = o.optString("completedBy"),
                                    completedAtMillis = o.optLong("completedAtMillis", 0L)
                                )
                            )
                        }
                    }
                }
                StormEventState(
                    id = stormObj.optString("id", "storm_active"),
                    stormName = stormObj.optString("stormName"),
                    alertLevel = runCatching { StormAlertLevel.valueOf(stormObj.optString("alertLevel")) }
                        .getOrDefault(StormAlertLevel.ALL_CLEAR),
                    targetAreasCsv = stormObj.optString("targetAreasCsv"),
                    targetDays = days,
                    expectedLandfallText = stormObj.optString("expectedLandfallText"),
                    checklists = checklists,
                    rescheduledCustomerCount = stormObj.optInt("rescheduledCustomerCount", 0),
                    emergencyAlertsSentCount = stormObj.optInt("emergencyAlertsSentCount", 0),
                    recoveryWorkOrdersCreated = stormObj.optInt("recoveryWorkOrdersCreated", 0),
                    updatedAtMillis = stormObj.optLong("updatedAtMillis", System.currentTimeMillis())
                )
            } else StormEventState()

            val polObj = root.optJSONObject("compliancePolicy")
            val policy = if (polObj != null) {
                CommercialInspectionPolicy(
                    jurisdictionLabel = polObj.optString("jurisdictionLabel", "Florida DOH FAC 64E-9"),
                    poolFreeChlorineMin = polObj.optDouble("poolFreeChlorineMin", 1.0),
                    poolFreeChlorineMax = polObj.optDouble("poolFreeChlorineMax", 10.0),
                    spaFreeChlorineMin = polObj.optDouble("spaFreeChlorineMin", 2.0),
                    spaFreeChlorineMax = polObj.optDouble("spaFreeChlorineMax", 10.0),
                    phMin = polObj.optDouble("phMin", 7.2),
                    phMax = polObj.optDouble("phMax", 7.8),
                    maxCyanuricAcidPpm = polObj.optDouble("maxCyanuricAcidPpm", 40.0),
                    maxCombinedChlorinePpm = polObj.optDouble("maxCombinedChlorinePpm", 0.2),
                    requiredDailyChecksPerDay = polObj.optInt("requiredDailyChecksPerDay", 1),
                    requireSafetyEquipmentAudit = polObj.optBoolean("requireSafetyEquipmentAudit", true),
                    requireVgbDrainVerification = polObj.optBoolean("requireVgbDrainVerification", true)
                )
            } else CommercialInspectionPolicy()

            val inspections = buildList {
                val arr = root.optJSONArray("inspections") ?: return@buildList
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val fArr = o.optJSONArray("findings")
                    val findings = buildList {
                        if (fArr != null) {
                            for (j in 0 until fArr.length()) {
                                val f = fArr.optString(j)
                                if (f.isNotBlank()) add(f)
                            }
                        }
                    }
                    add(
                        CommercialInspectionRecord(
                            id = o.optString("id"),
                            customerId = o.optString("customerId"),
                            customerName = o.optString("customerName"),
                            bodyName = o.optString("bodyName", "Main Commercial Pool"),
                            inspectorName = o.optString("inspectorName"),
                            inspectedAtMillis = o.optLong("inspectedAtMillis"),
                            freeChlorine = if (o.has("freeChlorine")) o.optDouble("freeChlorine") else null,
                            ph = if (o.has("ph")) o.optDouble("ph") else null,
                            cyanuricAcid = if (o.has("cyanuricAcid")) o.optDouble("cyanuricAcid") else null,
                            flowRateGpm = if (o.has("flowRateGpm")) o.optDouble("flowRateGpm") else null,
                            waterClarityClear = o.optBoolean("waterClarityClear", true),
                            mainDrainVisible = o.optBoolean("mainDrainVisible", true),
                            safetyEquipmentPresent = o.optBoolean("safetyEquipmentPresent", true),
                            selfLatchingGateOk = o.optBoolean("selfLatchingGateOk", true),
                            emergencyPhoneWorking = o.optBoolean("emergencyPhoneWorking", true),
                            vgbCoversCompliant = o.optBoolean("vgbCoversCompliant", true),
                            notes = o.optString("notes"),
                            passed = o.optBoolean("passed", true),
                            findings = findings
                        )
                    )
                }
            }

            val actions = buildList {
                val arr = root.optJSONArray("correctiveActions") ?: return@buildList
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        ComplianceCorrectiveAction(
                            id = o.optString("id"),
                            customerId = o.optString("customerId"),
                            customerName = o.optString("customerName"),
                            issueSummary = o.optString("issueSummary"),
                            severity = runCatching { CorrectiveActionSeverity.valueOf(o.optString("severity")) }
                                .getOrDefault(CorrectiveActionSeverity.URGENT_24H),
                            createdAtMillis = o.optLong("createdAtMillis"),
                            resolved = o.optBoolean("resolved", false),
                            resolutionNotes = o.optString("resolutionNotes"),
                            resolvedBy = o.optString("resolvedBy"),
                            resolvedAtMillis = o.optLong("resolvedAtMillis", 0L),
                            linkedWorkOrderId = o.optString("linkedWorkOrderId")
                        )
                    )
                }
            }

            val certs = buildList {
                val arr = root.optJSONArray("operatorCertifications") ?: return@buildList
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        OperatorCertification(
                            id = o.optString("id"),
                            holderName = o.optString("holderName"),
                            roleLabel = o.optString("roleLabel"),
                            certificationTitle = o.optString("certificationTitle"),
                            licenseNumber = o.optString("licenseNumber"),
                            issuingBody = o.optString("issuingBody"),
                            issuedAtMillis = o.optLong("issuedAtMillis"),
                            expiresAtMillis = o.optLong("expiresAtMillis")
                        )
                    )
                }
            }

            val progress = buildList {
                val arr = root.optJSONArray("trainingProgress") ?: return@buildList
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        TechnicianTrainingProgress(
                            id = o.optString("id"),
                            tenantId = o.optString("tenantId"),
                            technicianId = o.optString("technicianId"),
                            technicianName = o.optString("technicianName"),
                            moduleId = o.optString("moduleId"),
                            curriculumVersion = o.optString("curriculumVersion", "v2.0").ifBlank { "v2.0" },
                            attemptId = o.optString("attemptId"),
                            completedLessonsCount = o.optInt("completedLessonsCount", 0),
                            bestQuizScorePercent = o.optInt("bestQuizScorePercent", 0),
                            passed = o.optBoolean("passed", false),
                            passedAtMillis = o.optLong("passedAtMillis", 0L),
                            completedAtMillis = o.optLong("completedAtMillis", o.optLong("passedAtMillis", 0L)),
                            certificateCode = o.optString("certificateCode"),
                            syncStatus = o.optString("syncStatus", "SAVED_LOCAL").ifBlank { "SAVED_LOCAL" }
                        )
                    )
                }
            }

            val safetyAcks = buildMap {
                val obj = root.optJSONObject("safetyAcknowledgments") ?: return@buildMap
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    put(k, obj.optLong(k, 0L))
                }
            }

            val commMessages = buildList {
                val arr = root.optJSONArray("commMessages") ?: return@buildList
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        UnifiedCommMessage(
                            id = o.optString("id"),
                            customerId = o.optString("customerId"),
                            customerName = o.optString("customerName"),
                            channel = runCatching { CommChannel.valueOf(o.optString("channel")) }.getOrDefault(CommChannel.SMS),
                            direction = runCatching { CommDirection.valueOf(o.optString("direction")) }.getOrDefault(CommDirection.OUTBOUND),
                            subject = o.optString("subject"),
                            body = o.optString("body"),
                            authorName = o.optString("authorName"),
                            status = o.optString("status", "Logged"),
                            aiAssisted = o.optBoolean("aiAssisted", false),
                            timestampMillis = o.optLong("timestampMillis")
                        )
                    )
                }
            }

            val appts = buildList {
                val arr = root.optJSONArray("appointmentRequests") ?: return@buildList
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        AppointmentCallbackRequest(
                            id = o.optString("id"),
                            customerId = o.optString("customerId"),
                            customerName = o.optString("customerName"),
                            requestType = o.optString("requestType"),
                            preferredDate = o.optString("preferredDate"),
                            notes = o.optString("notes"),
                            status = o.optString("status", "PENDING"),
                            createdAtMillis = o.optLong("createdAtMillis")
                        )
                    )
                }
            }

            val consents = buildMap {
                val arr = root.optJSONArray("commConsents") ?: return@buildMap
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val cid = o.optString("customerId")
                    if (cid.isNotBlank()) {
                        put(
                            cid,
                            CustomerCommunicationConsent(
                                customerId = cid,
                                smsServiceAlertsOptIn = o.optBoolean("smsServiceAlertsOptIn", true),
                                emailReportsAndBillingOptIn = o.optBoolean("emailReportsAndBillingOptIn", true),
                                stormEmergencyAlertsOptIn = o.optBoolean("stormEmergencyAlertsOptIn", true),
                                marketingOffersOptIn = o.optBoolean("marketingOffersOptIn", false),
                                updatedAtMillis = o.optLong("updatedAtMillis"),
                                updatedBy = o.optString("updatedBy")
                            )
                        )
                    }
                }
            }

            val integrations = buildList {
                val arr = root.optJSONArray("integrations") ?: return@buildList
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val capArr = o.optJSONArray("capabilities")
                    val caps = buildList {
                        if (capArr != null) {
                            for (j in 0 until capArr.length()) {
                                val c = capArr.optString(j)
                                if (c.isNotBlank()) add(c)
                            }
                        }
                    }
                    add(
                        IntegrationConnector(
                            id = o.optString("id"),
                            name = o.optString("name"),
                            category = runCatching { IntegrationCategory.valueOf(o.optString("category")) }
                                .getOrDefault(IntegrationCategory.ACCOUNTING),
                            description = o.optString("description"),
                            capabilities = caps,
                            enabled = o.optBoolean("enabled", false),
                            status = runCatching { IntegrationStatus.valueOf(o.optString("status")) }
                                .getOrDefault(IntegrationStatus.AVAILABLE),
                            syncMode = o.optString("syncMode", "Manual / On-Demand"),
                            endpointOrAccountLabel = o.optString("endpointOrAccountLabel"),
                            lastSyncMillis = o.optLong("lastSyncMillis", 0L),
                            lastHealthMessage = o.optString("lastHealthMessage")
                        )
                    )
                }
            }

            val docs = buildList {
                val arr = root.optJSONArray("documents") ?: return@buildList
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        DigitalDocumentRecord(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            category = runCatching { DigitalDocumentCategory.valueOf(o.optString("category")) }
                                .getOrDefault(DigitalDocumentCategory.SERVICE_AGREEMENT),
                            relatedEntityId = o.optString("relatedEntityId"),
                            relatedEntityName = o.optString("relatedEntityName"),
                            summary = o.optString("summary"),
                            bodyContent = o.optString("bodyContent"),
                            version = o.optString("version", "1.0"),
                            requiresSignature = o.optBoolean("requiresSignature", false),
                            signedByName = o.optString("signedByName"),
                            signatureStrokeData = o.optString("signatureStrokeData"),
                            signedAtMillis = o.optLong("signedAtMillis", 0L),
                            signatureDigest = o.optString("signatureDigest"),
                            expiresAtMillis = o.optLong("expiresAtMillis", 0L),
                            createdAtMillis = o.optLong("createdAtMillis")
                        )
                    )
                }
            }

            PlatformUpgradesState(
                stormEvent = stormEvent,
                compliancePolicy = policy,
                inspections = inspections,
                correctiveActions = actions,
                operatorCertifications = certs,
                trainingProgress = progress,
                safetyAcknowledgments = safetyAcks,
                commMessages = commMessages,
                appointmentRequests = appts,
                commConsents = consents,
                integrations = integrations,
                documents = docs
            )
        }.getOrNull()
    }
}
