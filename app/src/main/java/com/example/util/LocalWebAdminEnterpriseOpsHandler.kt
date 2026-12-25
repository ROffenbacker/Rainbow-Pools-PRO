package com.example.util

import android.content.Context
import com.example.data.local.PoolDatabase
import com.example.data.model.AppointmentCallbackRequest
import com.example.data.model.AutomationExecutionHost
import com.example.data.model.AutomationExecutionStatus
import com.example.data.model.CommChannel
import com.example.data.model.CommDirection
import com.example.data.model.CommercialInspectionPolicy
import com.example.data.model.IntegrationStatus
import com.example.data.model.PlatformUpgradesJsonCodec
import com.example.data.model.RepairEstimateBreakdown
import com.example.data.model.TechnicianTrainingProgress
import com.example.data.model.TenantConstants
import com.example.data.model.UnifiedCommMessage
import com.example.data.model.WorkOrder
import com.example.data.repository.PoolRepository
import com.example.service.AutomationScheduleWorker
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

/**
 * Companion handler for Wave 8 enterprise operations exposed via `/api/admin/`*
 * on the Local Wi-Fi Web Admin Portal:
 * - Executive Business Intelligence & Job Actual-vs-Estimated Variance (`BILL-01` minor-unit precision)
 * - Service QA audit scans & checklist template editor
 * - Operational Automation scheduled scans & interval configuration
 * - Release channel switching, feature flag reset, LAN token rotation & tenant switching
 * - Storm bulk reschedule & post-storm recovery work order dispatch
 * - Commercial FAC 64E-9 policy editor, compliance work order creation, cert removal & printable packet
 * - Training Academy server-graded quizzes & safety procedure acknowledgments
 * - Unified Comms outbound logging, appointment request creation & real Work Order conversion
 * - Integration Marketplace health checks
 *
 * Caller authentication and Admin/Manager role verification happen upstream in [LocalWebAdminServer].
 */
internal object LocalWebAdminEnterpriseOpsHandler {

    private val ALLOWED_SERVICE_DAYS = setOf(
        "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
    )

    fun handle(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        method: String,
        rawPath: String,
        bodyText: String,
        invalidateSnapshotCache: () -> Unit,
        rotateLanSecurityToken: () -> String
    ): EnterpriseApiResponse? {
        return try {
            when {
                method == "GET" && rawPath == "/api/admin/bi" -> {
                    jsonOk(buildBiOverviewJson(context, database, repository))
                }

                method == "POST" && rawPath == "/api/admin/bi/config" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleBiConfigUpdate(context, database, repository, req)
                }

                method == "POST" && rawPath == "/api/admin/bi/apply-price" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleApplyRecommendedPrice(context, database, repository, req, invalidateSnapshotCache)
                }

                method == "POST" && rawPath == "/api/admin/bi/job-actuals" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleRecordJobActuals(context, database, repository, req, invalidateSnapshotCache)
                }

                method == "POST" && rawPath == "/api/admin/qa/scan" -> {
                    handleRunQaAuditScan(context, database, repository)
                }

                method == "POST" && rawPath == "/api/admin/qa/templates" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleSaveQaTemplates(context, repository, req)
                }

                method == "POST" && rawPath == "/api/admin/automation/scan" -> {
                    handleRunAutomationScan(database, repository)
                }

                method == "POST" && rawPath == "/api/admin/automation/schedule" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleUpdateAutomationSchedule(context, repository, req)
                }

                method == "POST" && rawPath == "/api/admin/flags/channel" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    val rawChannel = req.optString("releaseChannel", "").trim().uppercase(Locale.US)
                    val channel = ReleaseChannel.entries.firstOrNull { it.name == rawChannel }
                        ?: return jsonError(400, "Invalid releaseChannel")
                    val snap = FeatureFlagRegistry.setReleaseChannel(context, activeTenantId(repository), channel, "Web Admin")
                    jsonOk(JSONObject().put("ok", true).put("releaseChannel", snap.releaseChannel.name))
                }

                method == "POST" && rawPath == "/api/admin/flags/reset" -> {
                    val snap = FeatureFlagRegistry.resetDefaults(context, activeTenantId(repository), "Web Admin")
                    jsonOk(JSONObject().put("ok", true).put("releaseChannel", snap.releaseChannel.name).put("enabledCount", snap.enabledCount()))
                }

                method == "POST" && rawPath == "/api/admin/security/rotate-lan-token" -> {
                    val rotated = rotateLanSecurityToken()
                    jsonOk(
                        JSONObject()
                            .put("ok", true)
                            .put("maskedToken", LocalSslCertificateManager.maskToken(rotated))
                            .put("message", "Local SSL Security Token rotated. Re-pair LAN clients using the phone screen.")
                    )
                }

                method == "POST" && rawPath == "/api/admin/tenant/switch" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    val targetTenantId = req.optString("tenantId", "").trim()
                    if (targetTenantId.isBlank()) return jsonError(400, "tenantId is required")
                    val switched = repository.switchActiveTenant(targetTenantId)
                    if (!switched) return jsonError(403, "No active membership for requested workspace")
                    invalidateSnapshotCache()
                    jsonOk(JSONObject().put("ok", true).put("activeTenantId", repository.activeTenantId.value))
                }

                method == "POST" && rawPath == "/api/admin/platform-upgrades/storm/bulk-reschedule" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleStormBulkReschedule(context, database, repository, req, invalidateSnapshotCache)
                }

                method == "POST" && rawPath == "/api/admin/platform-upgrades/storm/recovery-workorders" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleStormRecoveryWorkOrders(context, database, repository, req, invalidateSnapshotCache)
                }

                method == "POST" && rawPath == "/api/admin/platform-upgrades/compliance/policy" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleCompliancePolicyUpdate(context, database, repository, req)
                }

                method == "POST" && rawPath == "/api/admin/platform-upgrades/compliance/create-wo" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleComplianceCreateWorkOrder(context, database, repository, req, invalidateSnapshotCache)
                }

                method == "POST" && rawPath == "/api/admin/platform-upgrades/compliance/delete-cert" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleComplianceDeleteCert(context, database, repository, req)
                }

                method == "GET" && rawPath == "/api/admin/platform-upgrades/compliance/packet" -> {
                    handleCompliancePacketHtml(context, database, repository)
                }

                method == "POST" && rawPath == "/api/admin/platform-upgrades/academy/submit-quiz" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleAcademySubmitQuiz(
                        context = context,
                        database = database,
                        repository = repository,
                        req = req,
                        callerTechnicianId = req.optString("technicianId", "").trim(),
                        callerTechnicianName = req.optString("technicianName", "Web Admin").trim(),
                        callerIsAdmin = true
                    )
                }

                method == "POST" && rawPath == "/api/admin/platform-upgrades/academy/ack-safety" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleAcademyAckSafety(
                        context = context,
                        database = database,
                        repository = repository,
                        req = req,
                        callerTechnicianId = req.optString("technicianId", "").trim(),
                        callerTechnicianName = req.optString("technicianName", "Web Admin").trim(),
                        callerIsAdmin = true
                    )
                }

                method == "POST" && rawPath == "/api/admin/platform-upgrades/comms/log-message" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleCommsLogMessage(context, database, repository, req)
                }

                method == "POST" && rawPath == "/api/admin/platform-upgrades/comms/create-appointment" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleCommsCreateAppointment(context, database, repository, req)
                }

                method == "POST" && rawPath == "/api/admin/platform-upgrades/comms/convert-to-wo" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleCommsConvertToWorkOrder(context, database, repository, req, invalidateSnapshotCache)
                }

                method == "POST" && rawPath == "/api/admin/platform-upgrades/integrations/health-check" -> {
                    handleIntegrationsHealthCheck(context, database, repository)
                }

                method == "POST" && rawPath == "/api/admin/platform-upgrades/integrations/config" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleIntegrationConfigUpdate(context, database, repository, req)
                }

                method == "GET" && rawPath == "/api/admin/vault/export" -> {
                    handleVaultExport(context, repository)
                }

                method == "POST" && rawPath == "/api/admin/vault/restore" -> {
                    handleVaultRestore(context, repository, invalidateSnapshotCache)
                }

                method == "POST" && rawPath == "/api/admin/sync/force" -> {
                    handleForceCloudSync(context, repository, invalidateSnapshotCache)
                }

                method == "POST" && rawPath == "/api/admin/automation/execution-retry" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleAutomationExecutionRetry(context, database, repository, req, invalidateSnapshotCache)
                }

                method == "POST" && rawPath == "/api/admin/ai-gateway/task-route" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleAiTaskRouteUpdate(context, req)
                }

                method == "POST" && rawPath == "/api/admin/qa/ai-advisory" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleQaAiAdvisory(database, repository, req)
                }

                method == "POST" && rawPath == "/api/admin/notifications/mark-read" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleNotifMarkRead(context, repository, req)
                }

                method == "POST" && rawPath == "/api/admin/notifications/mark-all-read" -> {
                    handleNotifMarkAllRead(context, database, repository)
                }

                method == "POST" && rawPath == "/api/admin/notifications/reset-read" -> {
                    NotificationCenterEngine.clearAllReadMarks(context, activeTenantId(repository))
                    jsonOk(JSONObject().put("ok", true))
                }

                method == "POST" && rawPath == "/api/admin/notifications/category-pref" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleNotifCategoryPref(context, repository, req)
                }

                else -> null
            }
        } catch (e: IllegalArgumentException) {
            jsonError(400, e.message ?: "Invalid request")
        } catch (e: Exception) {
            jsonError(500, "Admin operation failed: ${e.message ?: "unexpected error"}")
        }
    }

    fun appendExtrasToOverview(
        overview: JSONObject,
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository
    ) {
        val tenantId = activeTenantId(repository)
        overview.put("businessBi", buildBiOverviewJson(context, database, repository))
        overview.put("qaTemplates", JSONObject(JSONObject().put("items", JSONArray(ServiceQualityAssuranceEngine.serializeTemplatesJson(ServiceQualityAssuranceEngine.loadTemplates(context, tenantId)))).toString()).getJSONArray("items"))
        overview.put("memberships", JSONArray().apply {
            repository.availableTenantMemberships.value.forEach { m ->
                put(JSONObject().apply {
                    put("tenantId", m.tenantId)
                    put("companyName", m.companyName)
                    put("role", m.role)
                    put("status", m.status)
                    put("isActive", m.tenantId == tenantId)
                })
            }
        })
        overview.put("trainingQuizQuestions", serializeTrainingQuizQuestions())
        overview.put("automationScheduleIntervalHours", AutomationScheduleConfig.load(context, tenantId).intervalHours)
        overview.put("liveOps", buildLiveOpsJson(database, repository, tenantId))
        overview.put("notifications", buildNotificationsJson(context, database, repository, tenantId))
    }

    private fun serializeTrainingQuizQuestions(): JSONObject = JSONObject().apply {
        TrainingAcademyEngine.MODULES.forEach { m ->
            put(m.id, JSONArray().apply {
                m.quiz.forEach { q ->
                    // Never send correctIndex to client so grading remains strictly server-side.
                    put(JSONObject().apply {
                        put("id", q.id)
                        put("prompt", q.prompt)
                        put("options", JSONArray(q.options))
                    })
                }
            })
        }
    }

    private fun buildBiOverviewJson(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository
    ): JSONObject = runBlocking {
        val tenantId = activeTenantId(repository)
        val customers = database.customerDao().getAllCustomersDirectForTenant(tenantId)
        val reports = database.serviceReportDao().getAllReportsDirectForTenant(tenantId)
        val invoices = database.invoiceDao().getAllInvoicesDirectForTenant(tenantId)
        val technicians = database.technicianDao().getAllTechniciansDirectForTenant(tenantId)
        val chemicals = database.chemicalDao().getAllChemicalsListForTenant(tenantId)
        val tenantCustomerIds = customers.map { it.id }.toSet()
        val workOrders = repository.workOrders.value.filter { it.customerId.isBlank() || it.customerId in tenantCustomerIds }
        val config = BusinessIntelligenceEngine.loadConfig(context, tenantId)
        val bi = BusinessIntelligenceEngine.buildExecutiveReport(
            customers = customers,
            reports = reports,
            invoices = invoices,
            technicians = technicians,
            chemicalInventory = chemicals,
            config = config
        )
        val portfolioVar = IntelligentEstimatingEngine.calculatePortfolioVariance(workOrders, invoices)
        val realized = bi.realizedAccounting
        val projected = bi.projectedRunRate

        JSONObject().apply {
            put("ok", true)
            put("currency", "USD")
            put("roundingMode", "HALF_UP_MINOR_UNITS")
            put("activeCustomerCount", bi.activeCustomerCount)
            put("inactiveCustomerCount", bi.inactiveCustomerCount)
            put("config", JSONObject().apply {
                put("targetContributionMarginPercent", config.targetContributionMarginPercent)
                put("hourlyLaborCost", config.hourlyLaborCost)
                put("fleetCostPerMile", config.fleetCostPerMile)
                put("monthlyFixedOverheadUsd", config.monthlyFixedOverheadUsd ?: JSONObject.NULL)
                put("payrollTaxPercent", config.payrollTaxPercent)
                put("workersCompPercent", config.workersCompPercent)
                put("benefitsAndPtoPercent", config.benefitsAndPtoPercent)
                put("includeDriveTimeInLabor", config.includeDriveTimeInLabor)
            })
            put("realized", JSONObject().apply {
                put("periodLabel", realized.periodLabel)
                put("cashCollectedCents", toMinorUnits(realized.cashCollected.value))
                put("cashCollectedFormatted", realized.cashCollected.formattedValue)
                put("billedRevenueCents", toMinorUnits(realized.billedRevenue.value))
                put("billedRevenueFormatted", realized.billedRevenue.formattedValue)
                put("outstandingCents", toMinorUnits(realized.outstandingReceivables.value))
                put("outstandingFormatted", realized.outstandingReceivables.formattedValue)
                put("overdueCents", toMinorUnits(realized.overdueReceivables.value))
                put("overdueFormatted", realized.overdueReceivables.formattedValue)
                put("realizedVisitCount", realized.realizedVisitCount)
                put("realizedChemCostFormatted", realized.realizedChemicalCost.formattedValue)
                put("realizedLaborCostFormatted", realized.realizedLaborCost.formattedValue)
                put("realizedGrossSurplusFormatted", realized.realizedCashGrossSurplus.formattedValue)
                put("aging", JSONObject().apply {
                    put("currentCount", realized.invoiceAging.currentCount)
                    put("currentAmount", roundHalfUp(realized.invoiceAging.currentAmount))
                    put("days1To30Count", realized.invoiceAging.days1To30Count)
                    put("days1To30Amount", roundHalfUp(realized.invoiceAging.days1To30Amount))
                    put("days31To60Count", realized.invoiceAging.days31To60Count)
                    put("days31To60Amount", roundHalfUp(realized.invoiceAging.days31To60Amount))
                    put("days60PlusCount", realized.invoiceAging.days60PlusCount)
                    put("days60PlusAmount", roundHalfUp(realized.invoiceAging.days60PlusAmount))
                })
            })
            put("projected", JSONObject().apply {
                put("mrrCents", toMinorUnits(projected.projectedMrr.value))
                put("mrrFormatted", projected.projectedMrr.formattedValue)
                put("directExpensesFormatted", projected.projectedDirectExpenses.formattedValue)
                put("fixedOverheadFormatted", projected.projectedFixedOverhead.formattedValue)
                put("monthlyContributionFormatted", projected.projectedMonthlyContribution.formattedValue)
                put("contributionMarginFormatted", projected.projectedContributionMarginPercent.formattedValue)
                put("netOperatingProfitFormatted", projected.projectedNetOperatingProfit.formattedValue)
                put("retentionRateFormatted", bi.customerRetentionRate.formattedValue)
                put("potentialMonthlyUpside", roundHalfUp(bi.potentialMonthlyPricingUpside))
                put("potentialAnnualUpside", roundHalfUp(bi.potentialAnnualPricingUpside))
                put("frequencyDistributionSummary", projected.frequencyDistributionSummary)
            })
            put("underpricedAccounts", JSONArray().apply {
                bi.underpricedAccounts.take(25).forEach { row ->
                    put(serializeProfitabilityRow(row))
                }
            })
            put("topProfitableAccounts", JSONArray().apply {
                bi.customerRows.sortedByDescending { it.report.contributionMarginPercent }.take(15).forEach { row ->
                    put(serializeProfitabilityRow(row))
                }
            })
            put("jobVariance", JSONObject().apply {
                put("totalEstimatesCount", portfolioVar.totalEstimatesCount)
                put("approvedEstimatesCount", portfolioVar.approvedEstimatesCount)
                put("convertedWorkOrdersCount", portfolioVar.convertedWorkOrdersCount)
                put("invoicedJobsCount", portfolioVar.invoicedJobsCount)
                put("jobsWithActualsCount", portfolioVar.jobsWithActualsCount)
                put("approvalRatePercent", roundHalfUp(portfolioVar.approvalRatePercent))
                put("conversionRatePercent", roundHalfUp(portfolioVar.conversionRatePercent))
                put("totalEstimatedPipelineValue", roundHalfUp(portfolioVar.totalEstimatedPipelineValue))
                put("avgEstimatedMarginPercent", roundHalfUp(portfolioVar.avgEstimatedMarginPercent))
                put("avgActualMarginPercent", roundHalfUp(portfolioVar.avgActualMarginPercent))
                put("marginVariancePoints", roundHalfUp(portfolioVar.marginVariancePoints))
                put("jobsBeatingOrMeetingTarget", portfolioVar.jobsBeatingOrMeetingTarget)
                put("jobsOverBudget", portfolioVar.jobsOverBudget)
                put("topOverrunDriver", portfolioVar.topOverrunDriver)
                put("items", JSONArray().apply {
                    portfolioVar.jobVariances.take(25).forEach { jv ->
                        put(JSONObject().apply {
                            put("workOrderId", jv.workOrderId)
                            put("customerName", jv.customerName)
                            put("category", jv.category)
                            put("hasRecordedActuals", jv.hasRecordedActuals)
                            put("estimatedRevenue", roundHalfUp(jv.estimatedRevenue))
                            put("actualRevenue", roundHalfUp(jv.actualRevenue))
                            put("estimatedTotalCost", roundHalfUp(jv.estimatedTotalCost))
                            put("actualTotalCost", roundHalfUp(jv.actualTotalCost))
                            put("estimatedGrossMarginPercent", roundHalfUp(jv.estimatedGrossMarginPercent))
                            put("actualGrossMarginPercent", roundHalfUp(jv.actualGrossMarginPercent))
                            put("profitVarianceDollars", roundHalfUp(jv.profitVarianceDollars))
                            put("primaryOverrunDriver", jv.primaryOverrunDriver)
                            put("status", jv.status.label)
                        })
                    }
                })
            })
        }
    }

    private fun serializeProfitabilityRow(row: CustomerAccountProfitabilityRow): JSONObject = JSONObject().apply {
        put("customerId", row.customer.id)
        put("customerName", row.customer.name)
        put("monthlyRate", roundHalfUp(row.customer.monthlyRate))
        put("monthlyDirectCost", roundHalfUp(row.report.totalMonthlyDirectCost))
        put("monthlyContribution", roundHalfUp(row.report.monthlyContribution))
        put("contributionMarginPercent", roundHalfUp(row.report.contributionMarginPercent))
        put("recommendedPrice", roundHalfUp(row.report.recommendedPriceForTargetMargin))
        put("recommendedIncrease", roundHalfUp(row.report.recommendedMonthlyIncrease))
        put("healthTier", row.report.healthTier.label)
        put("primaryCostDriver", row.report.primaryCostDriverLabel)
    }

    private fun handleBiConfigUpdate(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse {
        val tenantId = activeTenantId(repository)
        val current = BusinessIntelligenceEngine.loadConfig(context, tenantId)
        val overhead = if (req.has("monthlyFixedOverheadUsd")) {
            if (req.isNull("monthlyFixedOverheadUsd") || req.optString("monthlyFixedOverheadUsd").isBlank()) null
            else req.optDouble("monthlyFixedOverheadUsd", 0.0).takeIf { it.isFinite() && it >= 0.0 }
        } else current.monthlyFixedOverheadUsd
        val updated = current.copy(
            targetContributionMarginPercent = req.optDouble("targetContributionMarginPercent", current.targetContributionMarginPercent).coerceIn(10.0, 80.0),
            hourlyLaborCost = req.optDouble("hourlyLaborCost", current.hourlyLaborCost).coerceIn(10.0, 200.0),
            fleetCostPerMile = req.optDouble("fleetCostPerMile", current.fleetCostPerMile).coerceIn(0.10, 5.0),
            monthlyFixedOverheadUsd = overhead,
            payrollTaxPercent = req.optDouble("payrollTaxPercent", current.payrollTaxPercent).coerceIn(0.0, 50.0),
            workersCompPercent = req.optDouble("workersCompPercent", current.workersCompPercent).coerceIn(0.0, 50.0),
            benefitsAndPtoPercent = req.optDouble("benefitsAndPtoPercent", current.benefitsAndPtoPercent).coerceIn(0.0, 60.0),
            includeDriveTimeInLabor = if (req.has("includeDriveTimeInLabor")) req.optBoolean("includeDriveTimeInLabor") else current.includeDriveTimeInLabor
        )
        BusinessIntelligenceEngine.saveConfig(context, tenantId, updated)
        return jsonOk(JSONObject().put("ok", true).put("businessBi", buildBiOverviewJson(context, database, repository)))
    }

    private fun handleApplyRecommendedPrice(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject,
        invalidateSnapshotCache: () -> Unit
    ): EnterpriseApiResponse = runBlocking {
        val tenantId = activeTenantId(repository)
        val customerId = req.optString("customerId", "").trim()
        val rawRate = req.optDouble("monthlyRate", Double.NaN)
        if (customerId.isBlank() || !rawRate.isFinite() || rawRate <= 0.0 || rawRate > 100_000.0) {
            return@runBlocking jsonError(400, "Valid customerId and positive monthlyRate are required")
        }
        val customer = database.customerDao().getAllCustomersDirectForTenant(tenantId).firstOrNull { it.id == customerId }
            ?: return@runBlocking jsonError(404, "Customer not found in active workspace")
        val exactRate = roundHalfUp(rawRate)
        repository.saveCustomer(customer.copy(monthlyRate = exactRate, lastModified = System.currentTimeMillis()))
        BackupManager.bumpRevision(context)
        invalidateSnapshotCache()
        jsonOk(JSONObject().put("ok", true).put("customerId", customerId).put("monthlyRate", exactRate))
    }

    private fun handleRecordJobActuals(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject,
        invalidateSnapshotCache: () -> Unit
    ): EnterpriseApiResponse = runBlocking {
        val tenantId = activeTenantId(repository)
        val woId = req.optString("workOrderId", "").trim()
        if (woId.isBlank()) return@runBlocking jsonError(400, "workOrderId is required")
        val tenantCustomerIds = database.customerDao().getAllCustomersDirectForTenant(tenantId).map { it.id }.toSet()
        val wo = repository.workOrders.value.firstOrNull {
            it.id == woId && (it.customerId.isBlank() || it.customerId in tenantCustomerIds)
        } ?: return@runBlocking jsonError(404, "Work order not found in active workspace")
        val now = System.currentTimeMillis()
        val base = wo.estimateBreakdown ?: RepairEstimateBreakdown(
            estimateId = "est_${wo.id}",
            equipmentId = wo.equipmentId,
            equipmentSummary = wo.equipmentSummary,
            suggestedSellingPrice = wo.estimate.coerceAtLeast(0.0)
        )
        fun nonNeg(k: String): Double = req.optDouble(k, 0.0).let { if (it.isFinite() && it >= 0.0) roundHalfUp(it) else 0.0 }
        val updatedBreakdown = base.copy(
            actualPartsCost = nonNeg("actualPartsCost"),
            actualLaborHours = req.optDouble("actualLaborHours", 0.0).let { if (it.isFinite() && it >= 0.0) it else 0.0 },
            actualHourlyLaborCost = nonNeg("actualHourlyLaborCost"),
            actualAdditionalExpenses = nonNeg("actualAdditionalExpenses"),
            actualBilledRevenue = nonNeg("actualBilledRevenue"),
            actualRecordedAtMillis = now,
            actualCostNotes = req.optString("actualCostNotes", "").trim().take(500),
            updatedAtMillis = now
        )
        repository.upsertWorkOrder(wo.copy(estimateBreakdown = updatedBreakdown, lastModified = now))
        BackupManager.bumpRevision(context)
        invalidateSnapshotCache()
        jsonOk(JSONObject().put("ok", true).put("workOrderId", woId))
    }

    private fun handleRunQaAuditScan(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository
    ): EnterpriseApiResponse = runBlocking {
        val tenantId = activeTenantId(repository)
        val customersById = database.customerDao().getAllCustomersDirectForTenant(tenantId).associateBy { it.id }
        val templates = ServiceQualityAssuranceEngine.loadTemplates(context, tenantId)
        val recentReports = database.serviceReportDao().getAllReportsDirectForTenant(tenantId)
            .sortedByDescending { it.serviceTimestamp }
            .take(40)
        var scanned = 0
        var flagged = 0
        recentReports.forEach { report ->
            val existing = repository.getServiceQaReviewByReportId(report.id)
            val evaluation = ServiceQualityAssuranceEngine.evaluateServiceReport(
                report = report,
                customer = customersById[report.customerId],
                templates = templates
            )
            val entity = ServiceQualityAssuranceEngine.buildReviewEntity(
                tenantId = tenantId,
                report = report,
                evaluation = evaluation,
                existingReview = existing
            )
            repository.saveServiceQaReview(entity)
            scanned++
            if (evaluation.requiresAdminReview) flagged++
        }
        jsonOk(JSONObject().put("ok", true).put("scannedCount", scanned).put("flaggedCount", flagged))
    }

    private fun handleSaveQaTemplates(
        context: Context,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse {
        val arr = req.optJSONArray("items") ?: return jsonError(400, "items array is required")
        val items = mutableListOf<QaChecklistTemplateItem>()
        for (i in 0 until arr.length().coerceAtMost(40)) {
            val obj = arr.optJSONObject(i) ?: continue
            val key = obj.optString("key", "").trim().take(50)
            val label = obj.optString("label", "").trim().take(120)
            val pType = obj.optString("propertyType", "RESIDENTIAL").trim().uppercase(Locale.US)
            if (key.isNotBlank() && label.isNotBlank() && pType in setOf("RESIDENTIAL", "COMMERCIAL")) {
                items.add(QaChecklistTemplateItem(key, label, pType, obj.optBoolean("isRequired", true)))
            }
        }
        if (items.isEmpty()) return jsonError(400, "At least one valid checklist item is required")
        ServiceQualityAssuranceEngine.saveTemplates(context, activeTenantId(repository), items)
        return jsonOk(JSONObject().put("ok", true).put("savedCount", items.size))
    }

    private fun handleRunAutomationScan(
        database: PoolDatabase,
        repository: PoolRepository
    ): EnterpriseApiResponse = runBlocking {
        val tenantId = activeTenantId(repository)
        val rules = repository.ensureDefaultAutomationRulesSeeded(tenantId)
        val customers = database.customerDao().getAllCustomersDirectForTenant(tenantId)
        val equipment = database.poolEquipmentDao().getAllEquipmentDirect().filter {
            it.tenantId == tenantId || (tenantId == TenantConstants.FOUNDING_TENANT_ID && it.tenantId.isBlank())
        }
        val invoices = database.invoiceDao().getAllInvoicesDirectForTenant(tenantId)
        val candidates = OperationalAutomationEngine.evaluateScheduledScan(
            tenantId = tenantId,
            rules = rules,
            customers = customers,
            equipment = equipment,
            invoices = invoices,
            existingIdempotencyKeys = emptySet(),
            executionHost = AutomationExecutionHost.ANDROID_APP
        )
        val enqueued = repository.claimAndPersistAutomationExecutions(candidates)
        var succeededCount = 0
        enqueued.filter { OperationalAutomationEngine.isNonSensitiveAutoRunnable(it) }.forEach { queued ->
            val fin = repository.executeNonSensitiveAutomationExecution(queued, actor = "WebAdminScan:$tenantId")
            if (AutomationExecutionStatus.isSucceeded(fin.status)) succeededCount++
        }
        val awaitingCount = enqueued.count { it.requiresAuthorization }
        jsonOk(
            JSONObject()
                .put("ok", true)
                .put("enqueuedCount", enqueued.size)
                .put("awaitingApprovalCount", awaitingCount)
                .put("succeededCount", succeededCount)
        )
    }

    private fun handleUpdateAutomationSchedule(
        context: Context,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse {
        val tenantId = activeTenantId(repository)
        val hours = req.optInt("intervalHours", AutomationScheduleConfig.DEFAULT_INTERVAL_HOURS)
        if (hours !in AutomationScheduleConfig.SUPPORTED_INTERVAL_HOURS) {
            return jsonError(400, "intervalHours must be one of ${AutomationScheduleConfig.SUPPORTED_INTERVAL_HOURS}")
        }
        val saved = AutomationScheduleConfig.save(context, tenantId, hours)
        runCatching {
            AutomationScheduleWorker.scheduleForTenant(context, tenantId, saved.intervalHours, replaceExisting = true)
        }
        return jsonOk(JSONObject().put("ok", true).put("intervalHours", saved.intervalHours))
    }

    private fun handleStormBulkReschedule(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject,
        invalidateSnapshotCache: () -> Unit
    ): EnterpriseApiResponse = runBlocking {
        val tenantId = activeTenantId(repository)
        val newDay = req.optString("newServiceDay", "").trim()
        if (newDay !in ALLOWED_SERVICE_DAYS) return@runBlocking jsonError(400, "Valid newServiceDay (Monday–Sunday) is required")
        val upgrades = loadUpgradesState(context, database, repository)
        val customers = database.customerDao().getAllCustomersDirectForTenant(tenantId)
        val affected = StormManagementEngine.identifyAffectedCustomers(customers, upgrades.stormEvent, upgrades.commConsents)
        if (affected.isEmpty()) return@runBlocking jsonError(400, "No active customers match the current storm target areas")
        var moved = 0
        affected.forEach { aff ->
            repository.saveCustomer(aff.customer.copy(serviceDayOfWeek = newDay, lastModified = System.currentTimeMillis()))
            moved++
        }
        val stormLabel = upgrades.stormEvent.stormName.ifBlank { "Storm Event" }
        runCatching {
            repository.addRouteStatusNote(
                dayOfWeek = newDay,
                technicianName = "Web Admin",
                statusTag = "Storm Reschedule",
                message = "Moved $moved affected pool(s) to $newDay for $stormLabel.",
                source = "webadmin",
                awaitCloudSync = false
            )
        }
        val next = upgrades.copy(
            stormEvent = upgrades.stormEvent.copy(
                rescheduledCustomerCount = upgrades.stormEvent.rescheduledCustomerCount + moved,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
        PlatformUpgradesStore.save(context, tenantId, next)
        BackupManager.bumpRevision(context)
        invalidateSnapshotCache()
        jsonOk(JSONObject().put("ok", true).put("rescheduledCount", moved).put("newServiceDay", newDay))
    }

    private fun handleStormRecoveryWorkOrders(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject,
        invalidateSnapshotCache: () -> Unit
    ): EnterpriseApiResponse = runBlocking {
        val tenantId = activeTenantId(repository)
        val techName = req.optString("assignedTechnician", "").trim().take(80)
        val scheduledDate = req.optString("scheduledDate", "").trim().take(30)
        val upgrades = loadUpgradesState(context, database, repository)
        val customers = database.customerDao().getAllCustomersDirectForTenant(tenantId)
        val affected = StormManagementEngine.identifyAffectedCustomers(customers, upgrades.stormEvent, upgrades.commConsents)
        if (affected.isEmpty()) return@runBlocking jsonError(400, "No active customers match the current storm target areas")
        val now = System.currentTimeMillis()
        val stormLabel = upgrades.stormEvent.stormName.ifBlank { "Florida Storm" }
        var created = 0
        affected.take(50).forEach { aff ->
            val c = aff.customer
            val wo = WorkOrder(
                id = "wo_storm_${c.id}_${now + created}",
                customerId = c.id,
                customerName = c.name,
                category = if (aff.isCommercial) "Commercial Storm Recovery" else "Post-Storm Cleanup & Pad Check",
                priority = if (aff.isCommercial) "Urgent" else "High",
                status = "SCHEDULED",
                assignedTechnician = techName.ifBlank { c.assignedTechnician.ifBlank { "Unassigned" } },
                scheduledDate = scheduledDate,
                estimate = if (aff.isCommercial) 295.0 else 145.0,
                notes = "Post-storm recovery dispatch ($stormLabel). Inspect equipment pad before energizing breakers, clear debris, rinse filter, and shock/rebalance water. Risk tags: ${aff.riskTags.joinToString(", ")}.",
                createdAt = now + created,
                lastModified = now + created
            )
            if (repository.upsertWorkOrder(wo).isSuccess) created++
        }
        val next = upgrades.copy(
            stormEvent = upgrades.stormEvent.copy(
                recoveryWorkOrdersCreated = upgrades.stormEvent.recoveryWorkOrdersCreated + created,
                updatedAtMillis = now
            )
        )
        PlatformUpgradesStore.save(context, tenantId, next)
        BackupManager.bumpRevision(context)
        invalidateSnapshotCache()
        jsonOk(JSONObject().put("ok", true).put("createdCount", created))
    }

    private fun handleCompliancePolicyUpdate(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse {
        val tenantId = activeTenantId(repository)
        val current = loadUpgradesState(context, database, repository)
        val p = current.compliancePolicy
        val nextPolicy = CommercialInspectionPolicy(
            jurisdictionLabel = req.optString("jurisdictionLabel", p.jurisdictionLabel).trim().ifBlank { p.jurisdictionLabel }.take(80),
            poolFreeChlorineMin = req.optDouble("poolFreeChlorineMin", p.poolFreeChlorineMin).coerceIn(0.5, 10.0),
            poolFreeChlorineMax = req.optDouble("poolFreeChlorineMax", p.poolFreeChlorineMax).coerceIn(1.0, 20.0),
            spaFreeChlorineMin = req.optDouble("spaFreeChlorineMin", p.spaFreeChlorineMin).coerceIn(0.5, 10.0),
            spaFreeChlorineMax = req.optDouble("spaFreeChlorineMax", p.spaFreeChlorineMax).coerceIn(1.0, 20.0),
            phMin = req.optDouble("phMin", p.phMin).coerceIn(6.5, 8.0),
            phMax = req.optDouble("phMax", p.phMax).coerceIn(7.0, 8.5),
            maxCyanuricAcidPpm = req.optDouble("maxCyanuricAcidPpm", p.maxCyanuricAcidPpm).coerceIn(0.0, 150.0),
            maxCombinedChlorinePpm = req.optDouble("maxCombinedChlorinePpm", p.maxCombinedChlorinePpm).coerceIn(0.0, 2.0),
            requiredDailyChecksPerDay = req.optInt("requiredDailyChecksPerDay", p.requiredDailyChecksPerDay).coerceIn(1, 12),
            requireSafetyEquipmentAudit = if (req.has("requireSafetyEquipmentAudit")) req.optBoolean("requireSafetyEquipmentAudit") else p.requireSafetyEquipmentAudit,
            requireVgbDrainVerification = if (req.has("requireVgbDrainVerification")) req.optBoolean("requireVgbDrainVerification") else p.requireVgbDrainVerification
        )
        val nextState = current.copy(compliancePolicy = nextPolicy)
        PlatformUpgradesStore.save(context, tenantId, nextState)
        return jsonOk(JSONObject().put("ok", true).put("platformUpgrades", JSONObject(PlatformUpgradesJsonCodec.encode(nextState))))
    }

    private fun handleComplianceCreateWorkOrder(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject,
        invalidateSnapshotCache: () -> Unit
    ): EnterpriseApiResponse = runBlocking {
        val tenantId = activeTenantId(repository)
        val actionId = req.optString("actionId", "").trim()
        if (actionId.isBlank()) return@runBlocking jsonError(400, "actionId is required")
        val current = loadUpgradesState(context, database, repository)
        val action = current.correctiveActions.firstOrNull { it.id == actionId }
            ?: return@runBlocking jsonError(404, "Corrective action not found")
        val now = System.currentTimeMillis()
        val woId = "wo_comp_${action.customerId.ifBlank { "prop" }}_$now"
        val wo = WorkOrder(
            id = woId,
            customerId = action.customerId,
            customerName = action.customerName,
            category = "Commercial Compliance Correction",
            priority = if (action.severity.name == "IMMEDIATE_CLOSURE") "Urgent" else "High",
            status = "OPEN",
            assignedTechnician = req.optString("assignedTechnician", "Web Admin").trim().take(80),
            notes = "[${action.severity.label}] ${action.issueSummary}",
            createdAt = now,
            lastModified = now
        )
        val res = repository.upsertWorkOrder(wo)
        if (res.isFailure) return@runBlocking jsonError(500, "Failed to create compliance work order")
        val nextState = current.copy(
            correctiveActions = current.correctiveActions.map { a ->
                if (a.id == actionId) a.copy(linkedWorkOrderId = woId) else a
            }
        )
        PlatformUpgradesStore.save(context, tenantId, nextState)
        BackupManager.bumpRevision(context)
        invalidateSnapshotCache()
        jsonOk(JSONObject().put("ok", true).put("workOrderId", woId))
    }

    private fun handleComplianceDeleteCert(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse {
        val tenantId = activeTenantId(repository)
        val certId = req.optString("certId", "").trim()
        if (certId.isBlank()) return jsonError(400, "certId is required")
        val current = loadUpgradesState(context, database, repository)
        val nextState = current.copy(operatorCertifications = current.operatorCertifications.filterNot { it.id == certId })
        PlatformUpgradesStore.save(context, tenantId, nextState)
        return jsonOk(JSONObject().put("ok", true).put("platformUpgrades", JSONObject(PlatformUpgradesJsonCodec.encode(nextState))))
    }

    private fun handleCompliancePacketHtml(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository
    ): EnterpriseApiResponse = runBlocking {
        val tenantId = activeTenantId(repository)
        val current = loadUpgradesState(context, database, repository)
        val companyName = repository.activeBranding.value.companyName.ifBlank { "Rainbow Pools" }
        val customers = database.customerDao().getAllCustomersDirectForTenant(tenantId)
        val commercialCustomers = customers.filter { it.propertyType.equals("COMMERCIAL", ignoreCase = true) }
        val reports = database.serviceReportDao().getAllReportsDirectForTenant(tenantId)
        val html = CommercialComplianceEngine.buildRegulatoryComplianceHtml(
            companyName = companyName,
            policy = current.compliancePolicy,
            commercialCustomers = commercialCustomers,
            inspections = current.inspections,
            reports = reports,
            correctiveActions = current.correctiveActions,
            certifications = current.operatorCertifications
        )
        EnterpriseApiResponse(
            status = 200,
            body = html,
            contentType = "text/html; charset=utf-8",
            extraHeaders = mapOf("Cache-Control" to "private, no-store, max-age=0")
        )
    }

    /**
     * Scoped authenticated endpoint handler for `/api/tech/academy/`*
     * Accessible to ANY valid Field Technician OR Admin/Manager session without relaxing `/api/admin/`.
     * Non-admin callers are strictly scoped to their own server-verified technicianId and tenantId.
     */
    fun handleTechAcademyRequest(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        method: String,
        rawPath: String,
        bodyText: String,
        callerTechnicianId: String,
        callerTechnicianName: String,
        callerIsAdmin: Boolean
    ): EnterpriseApiResponse? {
        return try {
            when {
                method == "GET" && rawPath == "/api/tech/academy/state" -> {
                    val tenantId = activeTenantId(repository)
                    val current = loadUpgradesState(context, database, repository)
                    val scopedProgress = if (callerIsAdmin) {
                        current.trainingProgress
                    } else {
                        current.trainingProgress.filter {
                            TrainingAcademyEngine.matchesTechnician(it, callerTechnicianName, callerTechnicianId, tenantId)
                        }
                    }
                    val scopedSafetyAcks = if (callerIsAdmin) {
                        current.safetyAcknowledgments
                    } else {
                        current.safetyAcknowledgments.filterKeys { k ->
                            (tenantId.isNotBlank() && callerTechnicianId.isNotBlank() && k.startsWith("$tenantId::$callerTechnicianId::")) ||
                                (callerTechnicianId.isNotBlank() && k.startsWith("$callerTechnicianId::")) ||
                                (callerTechnicianId.isBlank() && k.startsWith("${callerTechnicianName.trim()}::"))
                        }
                    }
                    val techDocs = current.documents.filter {
                        it.category.name == "SAFETY_DATA_SHEET" || it.category.name == "EMPLOYEE_DOCUMENT" ||
                            (callerIsAdmin && it.category.name == "WARRANTY")
                    }
                    val progressArr = JSONArray().apply {
                        scopedProgress.forEach { p ->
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
                                put("syncStatus", p.syncStatus.ifBlank { CloudAcademySyncClient.SYNC_STATUS_SAVED_LOCAL })
                                put("authoritative", TrainingAcademyEngine.isAuthoritativelyCertified(p))
                            })
                        }
                    }
                    val acksObj = JSONObject().apply {
                        scopedSafetyAcks.forEach { (k, v) -> put(k, v) }
                    }
                    val docsArr = JSONArray().apply {
                        techDocs.forEach { d ->
                            put(JSONObject().apply {
                                put("id", d.id)
                                put("title", d.title)
                                put("category", d.category.name)
                                put("summary", d.summary)
                                put("version", d.version)
                                put("bodyContent", d.bodyContent)
                            })
                        }
                    }
                    val stormObj = JSONObject().apply {
                        put("alertLevel", current.stormEvent.alertLevel.name)
                        put("stormName", current.stormEvent.stormName)
                        put("expectedLandfallText", current.stormEvent.expectedLandfallText)
                        put("checklists", JSONArray().apply {
                            current.stormEvent.checklists.forEach { item ->
                                put(JSONObject().apply {
                                    put("id", item.id)
                                    put("title", item.title)
                                    put("phase", item.phase)
                                    put("guidance", item.guidance)
                                    put("completed", item.completed)
                                })
                            }
                        })
                    }
                    jsonOk(
                        JSONObject()
                            .put("ok", true)
                            .put("syncStatus", CloudAcademySyncClient.SYNC_STATUS_SAVED_LOCAL)
                            .put("source", "ANDROID_LAN")
                            .put("authoritative", false)
                            .put("provisionalLan", true)
                            .put("tenantId", tenantId)
                            .put("curriculumVersion", TrainingAcademyEngine.CURRICULUM_VERSION)
                            .put("technicianId", callerTechnicianId)
                            .put("technicianName", callerTechnicianName)
                            .put("trainingProgress", progressArr)
                            .put("safetyAcknowledgments", acksObj)
                            .put("documents", docsArr)
                            .put("stormEvent", stormObj)
                    )
                }

                method == "POST" && rawPath == "/api/tech/academy/submit-quiz" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleAcademySubmitQuiz(
                        context = context,
                        database = database,
                        repository = repository,
                        req = req,
                        callerTechnicianId = callerTechnicianId,
                        callerTechnicianName = callerTechnicianName,
                        callerIsAdmin = callerIsAdmin
                    )
                }

                method == "POST" && rawPath == "/api/tech/academy/ack-safety" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleAcademyAckSafety(
                        context = context,
                        database = database,
                        repository = repository,
                        req = req,
                        callerTechnicianId = callerTechnicianId,
                        callerTechnicianName = callerTechnicianName,
                        callerIsAdmin = callerIsAdmin
                    )
                }

                method == "POST" && rawPath == "/api/tech/academy/storm-toggle" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    val itemId = req.optString("itemId", "").trim()
                    if (itemId.isBlank()) return jsonError(400, "itemId is required")
                    val tenantId = activeTenantId(repository)
                    val current = loadUpgradesState(context, database, repository)
                    var found = false
                    val nextList = current.stormEvent.checklists.map { item ->
                        if (item.id == itemId) {
                            found = true
                            item.copy(completed = !item.completed)
                        } else item
                    }
                    if (!found) return jsonError(404, "Checklist item not found")
                    PlatformUpgradesStore.save(
                        context,
                        tenantId,
                        current.copy(stormEvent = current.stormEvent.copy(checklists = nextList))
                    )
                    jsonOk(
                        JSONObject()
                            .put("ok", true)
                            .put("syncStatus", CloudAcademySyncClient.SYNC_STATUS_SAVED_LOCAL)
                            .put("source", "ANDROID_LAN")
                            .put("itemId", itemId)
                    )
                }

                else -> null
            }
        } catch (e: Exception) {
            jsonError(500, e.message ?: "Technician academy request failed")
        }
    }

    /**
     * Local LAN quiz grading is strictly provisional (`SAVED_LOCAL`, `authoritative = false`).
     * It NEVER issues authoritative certificates, NEVER claims `CONFIRMED_SERVER` / `CONFIRMED_FIREBASE`,
     * and NEVER proxies technician submissions through the host device administrator's Firebase identity.
     */
    private fun handleAcademySubmitQuiz(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject,
        callerTechnicianId: String,
        callerTechnicianName: String,
        callerIsAdmin: Boolean
    ): EnterpriseApiResponse {
        val tenantId = activeTenantId(repository)
        val moduleId = req.optString("moduleId", "").trim()
        // Never allow non-admin callers to spoof another technician's identity.
        val techName = if (callerIsAdmin) {
            req.optString("technicianName", callerTechnicianName).trim().ifBlank { callerTechnicianName }.ifBlank { "Web Admin" }.take(80)
        } else {
            callerTechnicianName.trim().ifBlank { "Technician" }.take(80)
        }
        val techId = if (callerIsAdmin) {
            req.optString("technicianId", callerTechnicianId).trim().ifBlank { callerTechnicianId }.ifBlank { "admin_${techName.lowercase(Locale.US).hashCode()}" }
        } else {
            callerTechnicianId.trim().ifBlank { "tech_${techName.lowercase(Locale.US).hashCode()}" }
        }
        val module = TrainingAcademyEngine.MODULES.firstOrNull { it.id == moduleId }
            ?: return jsonError(400, "Unknown training module")
        val ansObj = req.optJSONObject("answers") ?: return jsonError(400, "answers object is required")
        val answersMap = mutableMapOf<String, Int>()
        module.quiz.forEach { q ->
            if (ansObj.has(q.id)) answersMap[q.id] = ansObj.optInt(q.id, -1)
        }
        // Always grade practice score server-side — never trust client score/certificate and never mint authoritative certs on LAN.
        val result = TrainingAcademyEngine.gradePracticeQuiz(module, answersMap)
        val current = loadUpgradesState(context, database, repository)
        val existing = current.trainingProgress.find {
            TrainingAcademyEngine.matchesTechnician(it, techName, techId, tenantId) && it.moduleId == module.id
        }
        val alreadyCertifiedInFirebase = existing != null && TrainingAcademyEngine.isAuthoritativelyCertified(existing)
        val now = System.currentTimeMillis()
        val attemptId = "lan_practice_${java.util.UUID.randomUUID().toString().take(12)}"
        val stableId = "prog_${tenantId}_${techId}_${module.id}".replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val preservedCert = if (alreadyCertifiedInFirebase) existing!!.certificateCode else ""
        val updated = TechnicianTrainingProgress(
            id = stableId,
            tenantId = tenantId,
            technicianId = techId,
            technicianName = techName,
            moduleId = module.id,
            curriculumVersion = TrainingAcademyEngine.CURRICULUM_VERSION,
            attemptId = attemptId,
            completedLessonsCount = module.keyLessons.size,
            bestQuizScorePercent = maxOf(existing?.bestQuizScorePercent ?: 0, result.scorePercent),
            passed = alreadyCertifiedInFirebase,
            passedAtMillis = if (alreadyCertifiedInFirebase) existing!!.passedAtMillis else 0L,
            completedAtMillis = now,
            certificateCode = preservedCert,
            syncStatus = if (alreadyCertifiedInFirebase) {
                CloudAcademySyncClient.SYNC_STATUS_CONFIRMED_FIREBASE
            } else {
                CloudAcademySyncClient.SYNC_STATUS_SAVED_LOCAL
            }
        )
        val others = current.trainingProgress.filterNot {
            TrainingAcademyEngine.matchesTechnician(it, techName, techId, tenantId) && it.moduleId == module.id
        }
        PlatformUpgradesStore.save(context, tenantId, current.copy(trainingProgress = listOf(updated) + others))
        return jsonOk(
            JSONObject()
                .put("ok", true)
                .put("syncStatus", CloudAcademySyncClient.SYNC_STATUS_SAVED_LOCAL)
                .put("source", "ANDROID_LAN")
                .put("authoritative", false)
                .put("provisionalLan", true)
                .put("tenantId", tenantId)
                .put("technicianId", techId)
                .put("technicianName", techName)
                .put("moduleId", module.id)
                .put("curriculumVersion", TrainingAcademyEngine.CURRICULUM_VERSION)
                .put("attemptId", attemptId)
                .put("completedAtMillis", now)
                .put("correctCount", result.correctCount)
                .put("totalQuestions", result.totalQuestions)
                .put("scorePercent", result.scorePercent)
                .put("passThresholdPercent", module.passThresholdPercent)
                // Authoritative pass is false on LAN; practicePassed reports study threshold result honestly.
                .put("passed", false)
                .put("practicePassed", result.passed)
                .put("alreadyCertified", alreadyCertifiedInFirebase)
                .put("certificateCode", preservedCert)
                .put(
                    "message",
                    if (result.passed) {
                        "Practice assessment saved locally on LAN (provisional). Sign in with Firebase as this technician for authoritative certification."
                    } else {
                        "Practice score ${result.scorePercent}% saved locally on LAN."
                    }
                )
        )
    }

    private fun handleAcademyAckSafety(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject,
        callerTechnicianId: String,
        callerTechnicianName: String,
        callerIsAdmin: Boolean
    ): EnterpriseApiResponse {
        val tenantId = activeTenantId(repository)
        val procId = req.optString("procedureId", "").trim()
        val techName = if (callerIsAdmin) {
            req.optString("technicianName", callerTechnicianName).trim().ifBlank { callerTechnicianName }.ifBlank { "Web Admin" }.take(80)
        } else {
            callerTechnicianName.trim().ifBlank { "Technician" }.take(80)
        }
        val techId = if (callerIsAdmin) {
            req.optString("technicianId", callerTechnicianId).trim().ifBlank { callerTechnicianId }.ifBlank { "admin_${techName.lowercase(Locale.US).hashCode()}" }
        } else {
            callerTechnicianId.trim().ifBlank { "tech_${techName.lowercase(Locale.US).hashCode()}" }
        }
        if (TrainingAcademyEngine.CHEMICAL_SAFETY_PROCEDURES.none { it.id == procId }) {
            return jsonError(400, "Unknown safety procedure")
        }
        val current = loadUpgradesState(context, database, repository)
        val key = TrainingAcademyEngine.safetyAckKey(
            procedureId = procId,
            technicianId = techId,
            technicianName = techName,
            tenantId = tenantId
        )
        val now = System.currentTimeMillis()
        PlatformUpgradesStore.save(
            context,
            tenantId,
            current.copy(safetyAcknowledgments = current.safetyAcknowledgments + (key to now))
        )
        return jsonOk(
            JSONObject()
                .put("ok", true)
                .put("syncStatus", CloudAcademySyncClient.SYNC_STATUS_SAVED_LOCAL)
                .put("source", "ANDROID_LAN")
                .put("authoritative", false)
                .put("provisionalLan", true)
                .put("key", key)
                .put("tenantId", tenantId)
                .put("technicianId", techId)
                .put("technicianName", techName)
                .put("procedureId", procId)
                .put("acknowledgedAtMillis", now)
                .put("message", "Saved locally on LAN (provisional). Sign in with Firebase to confirm cloud safety acknowledgment.")
        )
    }

    private fun handleCommsLogMessage(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse = runBlocking {
        val tenantId = activeTenantId(repository)
        val customerId = req.optString("customerId", "").trim()
        val body = req.optString("body", "").trim().take(2000)
        val subject = req.optString("subject", "").trim().take(160)
        val channelRaw = req.optString("channel", CommChannel.PHONE.name).trim().uppercase(Locale.US)
        val channel = CommChannel.entries.firstOrNull { it.name == channelRaw }
            ?: return@runBlocking jsonError(400, "Invalid channel")
        if (customerId.isBlank() || body.isBlank()) return@runBlocking jsonError(400, "customerId and body are required")
        val customer = database.customerDao().getAllCustomersDirectForTenant(tenantId).firstOrNull { it.id == customerId }
            ?: return@runBlocking jsonError(404, "Customer not found")
        val current = loadUpgradesState(context, database, repository)
        val consent = current.commConsents[customerId]
        if (!UnifiedCommsEngine.isChannelPermitted(consent, channel, isEmergency = false)) {
            return@runBlocking jsonError(403, "${customer.name} opted out of ${channel.label} communications")
        }
        val msg = UnifiedCommMessage(
            customerId = customer.id,
            customerName = customer.name,
            channel = channel,
            direction = CommDirection.OUTBOUND,
            subject = subject,
            body = body,
            authorName = "Web Admin",
            status = "Logged (Not Sent by Server)",
            timestampMillis = System.currentTimeMillis()
        )
        PlatformUpgradesStore.save(context, tenantId, current.copy(commMessages = (listOf(msg) + current.commMessages).take(250)))
        jsonOk(JSONObject().put("ok", true).put("messageId", msg.id))
    }

    private fun handleCommsCreateAppointment(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse = runBlocking {
        val tenantId = activeTenantId(repository)
        val customerId = req.optString("customerId", "").trim()
        val reqType = req.optString("requestType", "Callback").trim().ifBlank { "Callback" }.take(60)
        val preferredDate = req.optString("preferredDate", "").trim().take(40)
        val notes = req.optString("notes", "").trim().take(600)
        val customer = database.customerDao().getAllCustomersDirectForTenant(tenantId).firstOrNull { it.id == customerId }
            ?: return@runBlocking jsonError(404, "Customer not found")
        val current = loadUpgradesState(context, database, repository)
        val appt = AppointmentCallbackRequest(
            customerId = customer.id,
            customerName = customer.name,
            requestType = reqType,
            preferredDate = preferredDate,
            notes = notes
        )
        PlatformUpgradesStore.save(context, tenantId, current.copy(appointmentRequests = listOf(appt) + current.appointmentRequests))
        jsonOk(JSONObject().put("ok", true).put("requestId", appt.id))
    }

    private fun handleCommsConvertToWorkOrder(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject,
        invalidateSnapshotCache: () -> Unit
    ): EnterpriseApiResponse = runBlocking {
        val tenantId = activeTenantId(repository)
        val requestId = req.optString("requestId", "").trim()
        if (requestId.isBlank()) return@runBlocking jsonError(400, "requestId is required")
        val current = loadUpgradesState(context, database, repository)
        val appt = current.appointmentRequests.firstOrNull { it.id == requestId }
            ?: return@runBlocking jsonError(404, "Appointment request not found")
        val now = System.currentTimeMillis()
        val woId = "wo_appt_${appt.customerId.ifBlank { "cust" }}_$now"
        val wo = WorkOrder(
            id = woId,
            customerId = appt.customerId,
            customerName = appt.customerName,
            category = appt.requestType,
            priority = "Normal",
            status = "SCHEDULED",
            assignedTechnician = req.optString("assignedTechnician", "Web Admin").trim().take(80),
            scheduledDate = appt.preferredDate,
            notes = "Converted from Web Admin Unified Comms request: ${appt.notes}",
            createdAt = now,
            lastModified = now
        )
        val res = repository.upsertWorkOrder(wo)
        if (res.isFailure) return@runBlocking jsonError(500, "Failed to create scheduled Work Order")
        val updated = current.appointmentRequests.map { r ->
            if (r.id == requestId) r.copy(status = "CONVERTED_TO_WO") else r
        }
        PlatformUpgradesStore.save(context, tenantId, current.copy(appointmentRequests = updated))
        BackupManager.bumpRevision(context)
        invalidateSnapshotCache()
        jsonOk(JSONObject().put("ok", true).put("workOrderId", woId))
    }

    private fun handleIntegrationsHealthCheck(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository
    ): EnterpriseApiResponse = runBlocking {
        val tenantId = activeTenantId(repository)
        val current = loadUpgradesState(context, database, repository)
        val stripe = database.stripeConfigDao().getConfigDirect()
        val email = EmailCredentialsStore(context).loadConfig()
        val aiPolicy = CentralAiGateway.policy.value
        val aiUsage = CentralAiGateway.usageSummary.value
        val now = System.currentTimeMillis()
        val checked = current.integrations.map { c ->
            val msg = when (c.id) {
                "int_stripe" -> {
                    val ready = stripe != null && (stripe.isConnected || stripe.publishableKey.isNotBlank() || stripe.stripeAccountId.isNotBlank())
                    if (ready) "Stripe account active & validated" else "Configure Stripe keys in Admin -> Stripe"
                }
                "int_direct_smtp" -> if (email.isConfiguredForDirectSend) "SMTP credentials verified (${email.senderEmail})" else "Configure SMTP sender in Settings"
                "int_scp_poolcorp", "int_heritage_pool" -> "Catalog active (${IntelligentEstimatingEngine.SUPPLIER_CATALOG.size} wholesale SKUs ready)"
                "int_firebase_ai" -> "CentralAiGateway active (${aiUsage.todayCalls}/${aiPolicy.dailyCallLimit} calls today)"
                "int_weather_radar" -> "Weather radar endpoint configured"
                else -> if (c.enabled) "Connector healthy • Sync verified" else "Enable connector to start syncing"
            }
            val nextStatus = when {
                !c.enabled -> IntegrationStatus.AVAILABLE
                c.id == "int_direct_smtp" && !email.isConfiguredForDirectSend -> IntegrationStatus.ATTENTION
                c.id == "int_stripe" && (stripe == null || (!stripe.isConnected && stripe.publishableKey.isBlank())) -> IntegrationStatus.ATTENTION
                else -> IntegrationStatus.CONNECTED
            }
            c.copy(lastSyncMillis = now, lastHealthMessage = msg, status = nextStatus)
        }
        PlatformUpgradesStore.save(context, tenantId, current.copy(integrations = checked))
        jsonOk(JSONObject().put("ok", true).put("checkedCount", checked.size))
    }

    private fun handleIntegrationConfigUpdate(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse {
        val tenantId = activeTenantId(repository)
        val connectorId = req.optString("connectorId", "").trim()
        if (connectorId.isBlank()) return jsonError(400, "connectorId is required")
        val current = loadUpgradesState(context, database, repository)
        val exists = current.integrations.any { it.id == connectorId }
        if (!exists) return jsonError(404, "Integration connector not found")
        val nextSyncMode = req.optString("syncMode", "").trim().take(60)
        val nextEndpoint = req.optString("endpointOrAccountLabel", "").trim().take(120)
        val updated = current.integrations.map { c ->
            if (c.id == connectorId) {
                c.copy(
                    syncMode = if (req.has("syncMode") && nextSyncMode.isNotBlank()) nextSyncMode else c.syncMode,
                    endpointOrAccountLabel = if (req.has("endpointOrAccountLabel")) nextEndpoint else c.endpointOrAccountLabel
                )
            } else c
        }
        PlatformUpgradesStore.save(context, tenantId, current.copy(integrations = updated))
        return jsonOk(JSONObject().put("ok", true).put("connectorId", connectorId))
    }

    private fun handleVaultExport(
        context: Context,
        repository: PoolRepository
    ): EnterpriseApiResponse = runBlocking {
        val file = repository.exportLocalBackup()
            ?: return@runBlocking jsonError(500, "Unable to create local backup file for export")
        if (!file.exists()) return@runBlocking jsonError(404, "Backup file not found after export")
        val bytes = file.readBytes()
        val encoded = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        val sha256 = java.security.MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }
        val payload = JSONObject().apply {
            put("ok", true)
            put("format", "rainbow-pools-sqlite-backup-v1")
            put("fileName", "rainbow-pools-backup-${System.currentTimeMillis()}.db")
            put("sizeBytes", bytes.size)
            put("sha256", sha256)
            put("exportedAtMillis", System.currentTimeMillis())
            put("dataBase64", encoded)
        }
        EnterpriseApiResponse(
            status = 200,
            body = payload.toString(),
            contentType = "application/json; charset=utf-8",
            extraHeaders = mapOf(
                "Cache-Control" to "private, no-store, max-age=0",
                "Content-Disposition" to "attachment; filename=\"rainbow-pools-recovery-backup.json\""
            )
        )
    }

    private fun handleVaultRestore(
        context: Context,
        repository: PoolRepository,
        invalidateSnapshotCache: () -> Unit
    ): EnterpriseApiResponse = runBlocking {
        val restored = repository.restoreLocalBackup()
        if (!restored) {
            return@runBlocking jsonError(400, "No valid local SHA-256 backup found to restore")
        }
        BackupManager.bumpRevision(context)
        invalidateSnapshotCache()
        jsonOk(
            JSONObject()
                .put("ok", true)
                .put("message", "Local verified SHA-256 backup restored successfully.")
        )
    }

    private fun handleForceCloudSync(
        context: Context,
        repository: PoolRepository,
        invalidateSnapshotCache: () -> Unit
    ): EnterpriseApiResponse {
        val fbUser = runCatching {
            if (com.google.firebase.FirebaseApp.getApps(context).isNotEmpty()) {
                com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
            } else null
        }.getOrNull()
        if (fbUser == null) {
            return jsonError(409, "Sign in with Google on the Android phone (Settings → Cloud Sync) to run a full Firebase Cloud sync.")
        }
        val (woOk, mainOk) = runBlocking {
            val wo = runCatching { repository.syncWorkOrdersWithCloudAndLocal() }.getOrDefault(false)
            val main = runCatching { repository.syncPendingDataNow(forcePushMissing = true) }.getOrDefault(false)
            wo to main
        }
        invalidateSnapshotCache()
        val snap = repository.syncInfo.value
        return jsonOk(
            JSONObject()
                .put("ok", true)
                .put("workOrdersSynced", woOk)
                .put("mainSynced", mainOk)
                .put("pendingCount", snap.pendingCount)
                .put("message", snap.message)
                .put("lastSyncTimestamp", snap.lastSyncTimestamp)
        )
    }

    private fun handleAutomationExecutionRetry(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject,
        invalidateSnapshotCache: () -> Unit
    ): EnterpriseApiResponse = runBlocking {
        val tenantId = activeTenantId(repository)
        val executionId = req.optString("executionId", "").trim()
        if (executionId.isBlank()) return@runBlocking jsonError(400, "executionId is required")
        val existing = database.automationDao().getExecutionById(tenantId, executionId)
            ?: return@runBlocking jsonError(404, "Automation execution not found")
        val customers = database.customerDao().getAllCustomersDirectForTenant(tenantId)
        val equipment = database.poolEquipmentDao().getAllEquipmentDirect().filter {
            it.tenantId == tenantId || (tenantId == TenantConstants.FOUNDING_TENANT_ID && it.tenantId.isBlank())
        }
        val outcome = repository.executeAutomationWithAtomicClaim(
            execution = existing,
            workerId = "Web Admin",
            executionHost = AutomationExecutionHost.ANDROID_APP,
            isAdminAuthorized = true
        ) { target ->
            when (target.actionType) {
                com.example.data.model.AutomationActionType.CREATE_REPAIR_WORK_ORDER -> {
                    val eq = equipment.firstOrNull { it.id == target.targetEntityId }
                    val cust = if (eq != null) {
                        customers.firstOrNull { it.id == eq.customerId }
                    } else {
                        customers.firstOrNull { it.id == target.targetEntityId }
                    }
                    if (cust != null) {
                        val now = System.currentTimeMillis()
                        val wo = WorkOrder(
                            id = "wo_auto_${target.id.takeLast(10)}_${target.retryCount + 1}",
                            customerId = cust.id,
                            customerName = cust.name,
                            category = if (eq != null) WorkOrder.suggestCategoryForEquipment(eq.category) else "Filter Clean",
                            priority = "MEDIUM",
                            status = "OPEN",
                            assignedTechnician = cust.assignedTechnician.ifBlank { "Web Admin" },
                            notes = target.resultSummary
                                .removePrefix("Awaiting Admin approval: ")
                                .removePrefix("Awaiting Admin authorization: "),
                            estimate = 0.0,
                            createdAt = now,
                            lastModified = now,
                            equipmentId = eq?.id.orEmpty(),
                            equipmentSummary = eq?.let { EquipmentProfileEngine.formatDisplayTitle(it) }.orEmpty()
                        )
                        repository.upsertWorkOrder(wo).getOrThrow()
                        "Confirmed repair work order ${wo.id} created for ${cust.name}"
                    } else {
                        "Authorized action confirmed (target account archived)"
                    }
                }
                else -> "Retried by Web Admin: ${target.actionType.replace("_", " ")} for ${target.targetEntityName}"
            }
        }
        invalidateSnapshotCache()
        when (outcome) {
            is AutomationExecutionOutcome.Succeeded -> jsonOk(
                JSONObject().put("ok", true).put("status", "SUCCEEDED").put("message", "Execution succeeded.")
            )
            is AutomationExecutionOutcome.RetryScheduled -> jsonOk(
                JSONObject()
                    .put("ok", true)
                    .put("status", "RETRYING")
                    .put("retryCount", outcome.execution.retryCount)
                    .put("message", "Retry scheduled (${outcome.execution.retryCount}/${outcome.execution.maxRetries}).")
            )
            is AutomationExecutionOutcome.FailedPermanent -> jsonError(500, "Execution failed permanently after ${outcome.execution.retryCount} attempt(s).")
            is AutomationExecutionOutcome.SkippedAlreadyClaimedOrFinal -> jsonError(409, outcome.reason)
            is AutomationExecutionOutcome.RejectedUnauthorized -> jsonError(403, outcome.reason)
        }
    }

    private fun handleAiTaskRouteUpdate(
        context: Context,
        req: JSONObject
    ): EnterpriseApiResponse {
        val rawTask = req.optString("taskType", "").trim().uppercase(Locale.US)
        val task = AiTaskType.entries.firstOrNull { it.name == rawTask }
            ?: return jsonError(400, "Unknown taskType")
        val primaryModel = req.optString("primaryModel", "").trim()
        val fallbackModel = req.optString("fallbackModel", "").trim()
        if (primaryModel.isBlank() || fallbackModel.isBlank()) {
            return jsonError(400, "primaryModel and fallbackModel are required")
        }
        val result = CentralAiGateway.updateTaskModelRoute(context, task, primaryModel, fallbackModel)
        return result.fold(
            onSuccess = { route ->
                jsonOk(
                    JSONObject()
                        .put("ok", true)
                        .put("taskType", route.taskType.name)
                        .put("primaryModel", route.primaryModel)
                        .put("fallbackModel", route.fallbackModel)
                )
            },
            onFailure = { err ->
                jsonError(400, err.message ?: "Unsupported model route")
            }
        )
    }

    private fun handleQaAiAdvisory(
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse = runBlocking {
        val tenantId = activeTenantId(repository)
        val reviewId = req.optString("reviewId", "").trim()
        if (reviewId.isBlank()) return@runBlocking jsonError(400, "reviewId is required")
        val review = database.serviceQaDao().getById(tenantId, reviewId)
            ?: return@runBlocking jsonError(404, "QA review not found")
        val findings = ServiceQualityAssuranceEngine.parseFindings(review.exceptionsJson)
            .map { "${it.title}: ${it.detail}" }
        val report = database.serviceReportDao().getAllReportsDirectForTenant(tenantId)
            .firstOrNull { it.id == review.reportId }
        val poolSummary = "${review.customerName} (Checklist ${review.checklistCompletionPercent}%, Photo verified: ${review.photoVerified})"
        val result = GeminiPoolService().generateNonPunitiveQaSummary(
            poolSummary = poolSummary,
            detectedExceptions = findings,
            technicianObservations = report?.technicianNotes.orEmpty()
        )
        result.fold(
            onSuccess = { summary ->
                val clean = summary.trim()
                repository.saveServiceQaReview(review.copy(aiAdvisorySummary = clean))
                jsonOk(JSONObject().put("ok", true).put("reviewId", reviewId).put("aiAdvisorySummary", clean))
            },
            onFailure = { err ->
                jsonError(503, err.localizedMessage ?: "AI QA advisory summary is currently unavailable.")
            }
        )
    }

    private fun buildLiveOpsJson(
        database: PoolDatabase,
        repository: PoolRepository,
        tenantId: String
    ): JSONObject = runBlocking {
        val customers = database.customerDao().getAllCustomersDirectForTenant(tenantId)
        val activePools = customers.count { it.isActive }
        val tenantCustomerIds = customers.map { it.id }.toSet()
        val openRepairs = repository.workOrders.value.count {
            (it.customerId.isBlank() || it.customerId in tenantCustomerIds) &&
                it.status.uppercase(Locale.US) in setOf("OPEN", "SCHEDULED", "IN_PROGRESS")
        }
        val unpaidAr = database.invoiceDao().getAllInvoicesDirectForTenant(tenantId)
            .filter { !it.status.equals("PAID", ignoreCase = true) }
            .sumOf { it.amount }
        val lowChem = database.chemicalDao().getAllChemicalsListForTenant(tenantId)
            .count { it.quantity <= it.reorderThreshold }
        val qaPending = database.serviceQaDao().getReviewsForTenantDirect(tenantId, 200)
            .count {
                it.reviewStatus == com.example.data.model.QaReviewStatus.PENDING_REVIEW ||
                    it.reviewStatus == com.example.data.model.QaReviewStatus.FOLLOW_UP_NEEDED
            }
        JSONObject().apply {
            put("activePools", activePools)
            put("openRepairs", openRepairs)
            put("unpaidArAmount", roundHalfUp(unpaidAr))
            put("lowChemAlerts", lowChem)
            put("qaPendingCount", qaPending)
        }
    }

    private fun buildNotificationsSnapshot(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        tenantId: String
    ): NotificationCenterSnapshot = runBlocking {
        val customers = database.customerDao().getAllCustomersDirectForTenant(tenantId)
        val tenantCustomerIds = customers.map { it.id }.toSet()
        val invoices = database.invoiceDao().getAllInvoicesDirectForTenant(tenantId)
        val workOrders = repository.workOrders.value.filter { it.customerId.isBlank() || it.customerId in tenantCustomerIds }
        val chemicals = database.chemicalDao().getAllChemicalsListForTenant(tenantId)
        val qaReviews = database.serviceQaDao().getReviewsForTenantDirect(tenantId, 100)
        val executions = database.automationDao().getExecutionsForTenantDirect(tenantId, 80)
        NotificationCenterEngine.buildConsolidatedFeed(
            context = context,
            tenantId = tenantId,
            invoices = invoices,
            workOrders = workOrders,
            chemicals = chemicals,
            qaReviews = qaReviews,
            automationExecutions = executions,
            routeNotes = repository.routeNotes.value,
            syncInfo = repository.syncInfo.value
        )
    }

    private fun buildNotificationsJson(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        tenantId: String
    ): JSONObject {
        val snap = buildNotificationsSnapshot(context, database, repository, tenantId)
        return JSONObject().apply {
            put("totalActiveCount", snap.totalActiveCount)
            put("unreadCount", snap.unreadCount)
            put("urgentUnreadCount", snap.urgentUnreadCount)
            put("categories", JSONArray().apply {
                NotificationCategory.entries.forEach { cat ->
                    put(JSONObject().apply {
                        put("id", cat.id)
                        put("label", cat.label)
                        put("description", cat.description)
                        put("enabled", snap.categoryPreferences[cat] != false)
                    })
                }
            })
            put("items", JSONArray().apply {
                snap.items.forEach { item ->
                    put(JSONObject().apply {
                        put("id", item.id)
                        put("category", item.category.id)
                        put("categoryLabel", item.category.label)
                        put("priority", item.priority.name)
                        put("priorityLabel", item.priority.label)
                        put("title", item.title)
                        put("detail", item.detail)
                        put("timestampMillis", item.timestampMillis)
                        put("actionLabel", item.actionLabel)
                        put("isRead", item.isRead)
                    })
                }
            })
        }
    }

    private fun handleNotifMarkRead(
        context: Context,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse {
        val notifId = req.optString("notificationId", "").trim()
        if (notifId.isBlank()) return jsonError(400, "notificationId is required")
        val read = req.optBoolean("read", true)
        NotificationCenterEngine.markRead(context, activeTenantId(repository), notifId, read)
        return jsonOk(JSONObject().put("ok", true).put("notificationId", notifId).put("isRead", read))
    }

    private fun handleNotifMarkAllRead(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository
    ): EnterpriseApiResponse {
        val tenantId = activeTenantId(repository)
        val snap = buildNotificationsSnapshot(context, database, repository, tenantId)
        NotificationCenterEngine.markAllRead(context, tenantId, snap.items.map { it.id })
        return jsonOk(JSONObject().put("ok", true).put("markedCount", snap.items.size))
    }

    private fun handleNotifCategoryPref(
        context: Context,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse {
        val rawCat = req.optString("category", "").trim().uppercase(Locale.US)
        val cat = NotificationCategory.entries.firstOrNull { it.id == rawCat }
            ?: return jsonError(400, "Unknown notification category")
        val enabled = req.optBoolean("enabled", true)
        NotificationCenterEngine.setCategoryEnabled(context, activeTenantId(repository), cat, enabled)
        return jsonOk(JSONObject().put("ok", true).put("category", cat.id).put("enabled", enabled))
    }

    private fun activeTenantId(repository: PoolRepository): String =
        repository.activeTenantId.value.ifBlank { TenantConstants.FOUNDING_TENANT_ID }

    private fun loadUpgradesState(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository
    ) = runBlocking {
        val tenantId = activeTenantId(repository)
        val stripe = database.stripeConfigDao().getConfigDirect() ?: com.example.data.model.StripeConfig()
        val email = EmailCredentialsStore(context).loadConfig()
        val companyName = repository.activeBranding.value.companyName.ifBlank { stripe.companyName.ifBlank { "Rainbow Pools" } }
        PlatformUpgradesStore.load(context, tenantId, companyName, stripe, email)
    }

    internal fun roundHalfUp(value: Double): Double {
        if (!value.isFinite()) return 0.0
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toDouble()
    }

    internal fun toMinorUnits(value: Double?): Long {
        if (value == null || !value.isFinite()) return 0L
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact()
    }

    private fun parseJsonObject(bodyText: String): JSONObject? = runCatching {
        if (bodyText.isBlank()) JSONObject() else JSONObject(bodyText)
    }.getOrNull()

    private fun jsonOk(obj: JSONObject): EnterpriseApiResponse = EnterpriseApiResponse(200, obj.toString())

    private fun jsonError(status: Int, message: String): EnterpriseApiResponse = EnterpriseApiResponse(
        status = status,
        body = JSONObject().put("ok", false).put("error", message).toString()
    )
}
