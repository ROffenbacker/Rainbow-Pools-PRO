package com.example.util

import android.content.Context
import com.example.data.local.PoolDatabase
import com.example.data.model.AutomationExecutionStatus
import com.example.data.model.CommercialInspectionRecord
import com.example.data.model.CompanyBranding
import com.example.data.model.ComplianceCorrectiveAction
import com.example.data.model.CorrectiveActionSeverity
import com.example.data.model.CustomerCommunicationConsent
import com.example.data.model.DigitalDocumentCategory
import com.example.data.model.DigitalDocumentRecord
import com.example.data.model.OperatorCertification
import com.example.data.model.PlatformUpgradesJsonCodec
import com.example.data.model.QaReviewStatus
import com.example.data.model.StormAlertLevel
import com.example.data.model.SyncStatus
import com.example.data.model.TenantConstants
import com.example.data.repository.PoolRepository
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Result returned by [LocalWebAdminEnterpriseHandler] so [LocalWebAdminServer] can write
 * responses with its standard security headers, CORS policy, and TLS metadata.
 */
data class EnterpriseApiResponse(
    val status: Int,
    val body: String,
    val contentType: String = "application/json; charset=utf-8",
    val extraHeaders: Map<String, String> = mapOf("Cache-Control" to "private, no-store, max-age=0")
)

/**
 * Handles all Admin-only `/api/admin/`* routes that synchronize the newer Android enterprise
 * workspaces (Enterprise Control Center, Platform Upgrades Suite, Route Conflict Recovery,
 * Service QA Coaching, Operational Automation approvals, AI Gateway/Feature Flags, and
 * Extended White-Label Branding Studio) with the Local Wi-Fi Web Admin Portal.
 *
 * Caller authorization (session token + Admin/Manager role check) is enforced upstream in
 * [LocalWebAdminServer] before any method here is invoked.
 */
internal object LocalWebAdminEnterpriseHandler {

    private val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}$")
    private val ALLOWED_APPOINTMENT_STATUSES = setOf("PENDING", "CONFIRMED", "CONVERTED_TO_WO", "DECLINED")
    private val ALLOWED_AUTOMATION_DECISIONS = setOf(
        "APPROVED",
        AutomationExecutionStatus.REJECTED,
        AutomationExecutionStatus.CANCELLED
    )
    private val ALLOWED_QA_STATUSES = QaReviewStatus.ALL.toSet()

    fun handle(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        serverState: LocalWebServerState,
        method: String,
        rawPath: String,
        bodyText: String,
        invalidateSnapshotCache: () -> Unit,
        rotateLanSecurityToken: () -> String = { "" }
    ): EnterpriseApiResponse? {
        return try {
            when {
                method == "GET" && rawPath == "/api/admin/overview" -> {
                    jsonOk(buildOverviewJson(context, database, repository, serverState))
                }

                method == "GET" && rawPath == "/api/admin/diagnostics" -> {
                    val snapshot = buildControlCenterSnapshot(context, database, repository, serverState)
                    val safeJson = EnterpriseControlCenterEngine.buildSafeDiagnosticReportJson(snapshot)
                    EnterpriseApiResponse(
                        status = 200,
                        body = safeJson,
                        contentType = "application/json; charset=utf-8",
                        extraHeaders = mapOf(
                            "Cache-Control" to "private, no-store, max-age=0",
                            "Content-Disposition" to "attachment; filename=\"rainbow-pools-safe-diagnostics.json\""
                        )
                    )
                }

                method == "POST" && rawPath == "/api/admin/vault/backup" -> {
                    val health = runBlocking {
                        BackupManager.createAutoBackup(context, database, bumpRevision = true, allowShrink = false)
                        BackupManager.getDatabaseHealthSnapshot(context, database)
                    }
                    jsonOk(
                        JSONObject()
                            .put("ok", true)
                            .put("message", "Verified local SHA-256 backup created.")
                            .put("databaseHealth", serializeDatabaseHealth(health))
                    )
                }

                method == "POST" && rawPath == "/api/admin/vault/verify" -> {
                    val health = runBlocking {
                        BackupManager.getDatabaseHealthSnapshot(context, database)
                    }
                    jsonOk(
                        JSONObject()
                            .put("ok", true)
                            .put("databaseHealth", serializeDatabaseHealth(health))
                    )
                }

                method == "POST" && rawPath == "/api/admin/dispatch/conflicts/dismiss" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    val opId = req.optString("operationId", "").trim()
                    if (opId.isBlank()) return jsonError(400, "operationId is required")
                    repository.dismissDispatchConflict(opId)
                    BackupManager.bumpRevision(context)
                    invalidateSnapshotCache()
                    jsonOk(JSONObject().put("ok", true).put("remainingCount", repository.getDispatchConflicts(activeTenantId(repository)).size))
                }

                method == "POST" && rawPath == "/api/admin/dispatch/conflicts/retry" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    val opId = req.optString("operationId", "").trim()
                    if (opId.isBlank()) return jsonError(400, "operationId is required")
                    val reconciled = runBlocking { repository.retryDispatchConflictWithLatestRevision(opId) }
                    BackupManager.bumpRevision(context)
                    invalidateSnapshotCache()
                    jsonOk(
                        JSONObject()
                            .put("ok", true)
                            .put("reconciledCount", reconciled)
                            .put("remainingCount", repository.getDispatchConflicts(activeTenantId(repository)).size)
                    )
                }

                method == "POST" && rawPath == "/api/admin/platform-upgrades/storm" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleStormUpdate(context, database, repository, req)
                }

                method == "POST" && rawPath == "/api/admin/platform-upgrades/compliance" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleComplianceUpdate(context, database, repository, req)
                }

                method == "POST" && rawPath == "/api/admin/platform-upgrades/integrations" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleIntegrationToggle(context, database, repository, req)
                }

                method == "POST" && rawPath == "/api/admin/platform-upgrades/comms-consent" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleConsentUpdate(context, database, repository, req)
                }

                method == "POST" && rawPath == "/api/admin/platform-upgrades/appointment-status" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleAppointmentStatusUpdate(context, database, repository, req)
                }

                method == "POST" && rawPath == "/api/admin/documents/save" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleDocumentSave(context, database, repository, req)
                }

                method == "POST" && rawPath == "/api/admin/documents/reset-signature" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleDocumentResetSignature(context, database, repository, req)
                }

                method == "POST" && rawPath == "/api/admin/documents/delete" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleDocumentDelete(context, database, repository, req)
                }

                method == "POST" && rawPath == "/api/admin/automation/rule-toggle" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleAutomationRuleToggle(context, database, repository, req)
                }

                method == "POST" && rawPath == "/api/admin/automation/execution-decision" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleAutomationExecutionDecision(context, database, repository, req)
                }

                method == "POST" && rawPath == "/api/admin/flags/toggle" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleFeatureFlagToggle(context, repository, req)
                }

                method == "POST" && rawPath == "/api/admin/ai-gateway/policy" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleAiPolicyUpdate(context, repository, req)
                }

                method == "POST" && rawPath == "/api/admin/branding" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleBrandingUpdate(context, repository, req, invalidateSnapshotCache)
                }

                method == "POST" && rawPath == "/api/admin/qa/review-status" -> {
                    val req = parseJsonObject(bodyText) ?: return jsonError(400, "Invalid JSON payload")
                    handleQaReviewUpdate(context, database, repository, req)
                }

                else -> LocalWebAdminEnterpriseOpsHandler.handle(
                    context = context,
                    database = database,
                    repository = repository,
                    method = method,
                    rawPath = rawPath,
                    bodyText = bodyText,
                    invalidateSnapshotCache = invalidateSnapshotCache,
                    rotateLanSecurityToken = rotateLanSecurityToken
                )
            }
        } catch (e: IllegalArgumentException) {
            jsonError(400, e.message ?: "Invalid request")
        } catch (e: Exception) {
            jsonError(500, "Admin action failed: ${e.message ?: "unexpected error"}")
        }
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

    private fun buildControlCenterSnapshot(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        serverState: LocalWebServerState
    ): EnterpriseControlCenterSnapshot = runBlocking {
        val tenantId = activeTenantId(repository)
        val customers = database.customerDao().getAllCustomersDirectForTenant(tenantId)
        val activeCustomers = customers.count { it.isActive }
        val reportsCount = database.serviceReportDao().getAllReportsDirectForTenant(tenantId).size
        val invoicesCount = database.invoiceDao().getAllInvoicesDirectForTenant(tenantId).size
        val equipmentCount = database.poolEquipmentDao().getAllEquipmentDirect().count { it.tenantId == tenantId || tenantId == TenantConstants.FOUNDING_TENANT_ID }
        val activeTechs = database.technicianDao().getAllTechniciansDirectForTenant(tenantId).count { it.isActive }
        val stripe = database.stripeConfigDao().getConfigDirect()
        val rules = database.automationDao().getRulesForTenantDirect(tenantId)
        val executions = database.automationDao().getExecutionsForTenantDirect(tenantId, 200)
        val upgrades = loadUpgradesState(context, database, repository)
        val flags = FeatureFlagRegistry.loadForTenant(context, tenantId)
        val fbUser = runCatching {
            if (com.google.firebase.FirebaseApp.getApps(context).isNotEmpty()) {
                com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
            } else null
        }.getOrNull()
        val companyPrefs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
        val scheduleHours = companyPrefs.getInt("automation_schedule_interval_hours", 6).coerceIn(1, 24)
        val foundingPath = companyPrefs.getBoolean("founding_tenant_path_enabled", true)
        val dualWrite = companyPrefs.getBoolean("founding_dual_write_enabled", true)

        EnterpriseControlCenterEngine.buildSnapshot(
            context = context,
            customersCount = customers.size,
            activeCustomersCount = activeCustomers,
            reportsCount = reportsCount,
            invoicesCount = invoicesCount,
            equipmentCount = equipmentCount,
            workOrdersCount = repository.workOrders.value.size,
            activeTechniciansCount = activeTechs,
            syncInfo = repository.syncInfo.value,
            stripeConfig = stripe,
            localWebServerState = serverState,
            aiPolicy = CentralAiGateway.policy.value,
            aiUsage = CentralAiGateway.usageSummary.value,
            automationRules = rules,
            automationExecutions = executions,
            automationScheduleIntervalHours = scheduleHours,
            integrations = upgrades.integrations,
            featureFlags = flags,
            activeTenantProfile = repository.activeTenantProfile.value,
            activeTenantRole = repository.activeTenantRole.value,
            memberships = repository.availableTenantMemberships.value,
            pendingInviteCount = 0,
            foundingTenantPathEnabled = foundingPath,
            foundingDualWriteEnabled = dualWrite,
            firebaseSignedIn = fbUser != null,
            signedInEmail = if (fbUser != null) "Connected" else "",
            signedInUid = "",
            lastBackupMessage = repository.syncInfo.value.message
        )
    }

    private fun buildOverviewJson(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        serverState: LocalWebServerState
    ): JSONObject = runBlocking {
        val tenantId = activeTenantId(repository)
        val snapshot = buildControlCenterSnapshot(context, database, repository, serverState)
        val dbHealth = BackupManager.getDatabaseHealthSnapshot(context, database)
        val upgrades = loadUpgradesState(context, database, repository)
        val conflicts = repository.getDispatchConflicts(tenantId)
        val failedEmails = runCatching { DailyDispatchCacheManager.getFailedEmailDispatches(context, tenantId) }.getOrDefault(emptyList())
        val qaReviews = database.serviceQaDao().getReviewsForTenantDirect(tenantId, 100)
        val rules = database.automationDao().getRulesForTenantDirect(tenantId)
        val executions = database.automationDao().getExecutionsForTenantDirect(tenantId, 80)
        val branding = repository.activeBranding.value

        JSONObject().apply {
            put("ok", true)
            put("generatedAtMillis", System.currentTimeMillis())
            put("tenantId", tenantId)
            put("controlCenter", serializeControlCenter(snapshot, dbHealth))
            put("platformUpgrades", JSONObject(PlatformUpgradesJsonCodec.encode(upgrades)))
            put("trainingCatalog", serializeTrainingCatalog())
            put("dispatchConflicts", serializeConflicts(conflicts))
            put("failedOfflineEmails", serializeFailedEmails(failedEmails))
            put("serviceQaReviews", serializeQaReviews(qaReviews))
            put("automationRules", serializeAutomationRules(rules))
            put("automationExecutions", serializeAutomationExecutions(executions))
            put("branding", serializeBranding(branding))
            LocalWebAdminEnterpriseOpsHandler.appendExtrasToOverview(this, context, database, repository)
        }
    }

    private fun serializeControlCenter(
        s: EnterpriseControlCenterSnapshot,
        dbHealth: BackupManager.DatabaseHealthSnapshot
    ): JSONObject = JSONObject().apply {
        put("generatedAtMillis", s.generatedAtMillis)
        put("systemHealth", JSONObject().apply {
            put("appVersionName", s.systemHealth.appVersionName)
            put("appVersionCode", s.systemHealth.appVersionCode)
            put("heapUsedMb", s.systemHealth.heapUsedMb)
            put("heapMaxMb", s.systemHealth.heapMaxMb)
            put("heapUsagePercent", s.systemHealth.heapUsagePercent)
            put("roomDbSizeKb", s.systemHealth.roomDbSizeKb)
            put("totalRoomRecords", s.systemHealth.totalRoomRecords)
            put("customersCount", s.systemHealth.customersCount)
            put("reportsCount", s.systemHealth.reportsCount)
            put("invoicesCount", s.systemHealth.invoicesCount)
            put("equipmentCount", s.systemHealth.equipmentCount)
            put("workOrdersCount", s.systemHealth.workOrdersCount)
            put("isNetworkConnected", s.systemHealth.isNetworkConnected)
            put("networkTransportLabel", s.systemHealth.networkTransportLabel)
            put("localServerRunning", s.systemHealth.localServerRunning)
            put("localServerRequestsServed", s.systemHealth.localServerRequestsServed)
            put("overallSeverity", s.systemHealth.overallSeverity.name)
            put("probes", JSONArray().apply {
                s.systemHealth.probes.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id)
                        put("label", p.label)
                        put("value", p.severity.label)
                        put("detail", p.detail)
                        put("severity", p.severity.name)
                    })
                }
            })
        })
        put("securityPosture", JSONObject().apply {
            put("firebaseSignedIn", s.securityPosture.firebaseSignedIn)
            put("activeTenantRole", s.securityPosture.activeTenantRole.name)
            put("biometricLockEnabled", s.securityPosture.biometricLockEnabled)
            put("hasCustomMasterPin", s.securityPosture.hasCustomMasterPin)
            put("lanSslEnabled", s.securityPosture.lanSslEnabled)
            put("lanTokenProtected", s.securityPosture.lanTokenProtected)
            put("activeTeamCount", s.securityPosture.activeTeamCount)
            put("securityScorePercent", s.securityPosture.securityScorePercent)
            put("recommendations", JSONArray(s.securityPosture.recommendations))
        })
        put("backupDr", JSONObject().apply {
            put("localAutoBackupExists", s.backupDr.localAutoBackupExists)
            put("localAutoBackupSizeKb", s.backupDr.localAutoBackupSizeKb)
            put("localAutoBackupTimestamp", s.backupDr.localAutoBackupTimestamp)
            put("lastCloudSyncTimestamp", s.backupDr.lastCloudSyncTimestamp)
            put("pendingSyncTotal", s.backupDr.pendingSyncTotal)
            put("pendingReportsCount", s.backupDr.pendingReportsCount)
            put("pendingPhotosCount", s.backupDr.pendingPhotosCount)
            put("pendingEmailsCount", s.backupDr.pendingEmailsCount)
            put("cachedDispatchStopsCount", s.backupDr.cachedDispatchStopsCount)
            put("localRevision", s.backupDr.localRevision)
            put("rpoStatusLabel", s.backupDr.rpoStatusLabel)
            put("drReadinessSeverity", s.backupDr.drReadinessSeverity.name)
            put("failedOfflineEmailsCount", s.backupDr.failedOfflineEmailsCount)
            put("dispatchConflictsCount", s.backupDr.dispatchConflictsCount)
            put("cloudScheduleKind", "COUNT_TELEMETRY_ONLY")
            put("cloudScheduleRestorable", false)
        })
        put("databaseHealth", serializeDatabaseHealth(dbHealth))
        put("automationHealth", JSONObject().apply {
            put("totalRules", s.automationHealth.totalRules)
            put("enabledRules", s.automationHealth.enabledRules)
            put("totalExecutions", s.automationHealth.totalExecutions)
            put("queuedCount", s.automationHealth.queuedCount)
            put("awaitingApprovalCount", s.automationHealth.awaitingApprovalCount)
            put("runningCount", s.automationHealth.runningCount)
            put("succeededCount", s.automationHealth.succeededCount)
            put("retryingCount", s.automationHealth.retryingCount)
            put("failedCount", s.automationHealth.failedCount)
            put("cancelledCount", s.automationHealth.cancelledCount)
            put("cloudHostedExecutions", s.automationHealth.cloudHostedExecutions)
            put("deviceHostedExecutions", s.automationHealth.deviceHostedExecutions)
            put("scheduleIntervalHours", s.automationHealth.scheduleIntervalHours)
        })
        put("syncInfo", JSONObject().apply {
            put("firestoreDatabaseId", s.firestoreDatabaseId)
            put("isOnline", s.syncInfo.isOnline)
            put("isSyncing", s.syncInfo.isSyncing)
            put("pendingCount", s.syncInfo.pendingCount)
            put("message", s.syncInfo.message)
            put("lastSyncTimestamp", s.syncInfo.lastSyncTimestamp)
            put("cachedDispatchDay", s.syncInfo.cachedDispatchDay)
            put("cachedDispatchStopsCount", s.syncInfo.cachedDispatchStopsCount)
            put("lastDispatchCachedAt", s.syncInfo.lastDispatchCachedAt)
        })
        put("integrationHealth", JSONObject().apply {
            put("totalConnectors", s.integrationHealth.totalConnectors)
            put("connectedCount", s.integrationHealth.connectedCount)
            put("attentionCount", s.integrationHealth.attentionCount)
            put("availableCount", s.integrationHealth.availableCount)
        })
        put("aiPolicy", JSONObject().apply {
            put("activeProviderId", s.aiPolicy.activeProviderId)
            put("dailyCallLimit", s.aiPolicy.dailyCallLimit)
            put("monthlySpendLimitUsd", s.aiPolicy.monthlySpendLimitUsd)
            put("redactCustomerPii", s.aiPolicy.redactCustomerPii)
            put("enforcePhotoPiiGuardrail", s.aiPolicy.enforcePhotoPiiGuardrail)
            put("enforceDeterministicFinancialAndChemGuardrail", s.aiPolicy.enforceDeterministicFinancialAndChemGuardrail)
            put("supportedModels", JSONArray(CentralAiGateway.supportedModelsForActiveProvider(s.aiPolicy.activeProviderId)))
            put("taskRoutes", JSONArray().apply {
                AiTaskType.entries.forEach { task ->
                    val route = s.aiPolicy.taskRoutes[task]
                        ?: AiModelRouteConfig(task, task.defaultPrimaryModel, task.defaultFallbackModel)
                    put(JSONObject().apply {
                        put("taskType", task.name)
                        put("label", task.label)
                        put("primaryModel", route.primaryModel)
                        put("fallbackModel", route.fallbackModel)
                        put("estimatedCostPerCallUsd", task.estimatedCostPerCallUsd)
                    })
                }
            })
        })
        put("aiUsage", JSONObject().apply {
            put("todayCalls", s.aiUsage.todayCalls)
            put("dailyCallLimit", s.aiUsage.dailyCallLimit)
            put("monthCalls", s.aiUsage.monthCalls)
            put("monthEstimatedSpendUsd", s.aiUsage.monthEstimatedSpendUsd)
            put("monthlySpendLimitUsd", s.aiUsage.monthlySpendLimitUsd)
            put("todayInputTokens", s.aiUsage.todayInputTokens)
            put("todayOutputTokens", s.aiUsage.todayOutputTokens)
            put("monthInputTokens", s.aiUsage.monthInputTokens)
            put("monthOutputTokens", s.aiUsage.monthOutputTokens)
            put("actualTokenTrackedCalls", s.aiUsage.actualTokenTrackedCalls)
            put("fallbackCount", s.aiUsage.fallbackCount)
            put("failureCount", s.aiUsage.failureCount)
            put("totalPiiRedactions", s.aiUsage.totalPiiRedactions)
            put("photoPrivacyGuardrailCount", s.aiUsage.photoPrivacyGuardrailCount)
        })
        put("featureFlags", JSONObject().apply {
            put("releaseChannel", s.featureFlags.releaseChannel.name)
            put("enabledCount", s.featureFlags.enabledCount())
            put("items", JSONArray().apply {
                PlatformFeatureFlag.entries.forEach { flag ->
                    put(JSONObject().apply {
                        put("key", flag.name)
                        put("prefKey", flag.key)
                        put("displayName", flag.displayName)
                        put("moduleCode", flag.moduleCode)
                        put("description", flag.description)
                        put("releaseStage", flag.releaseStage)
                        put("enabled", s.featureFlags.isEnabled(flag))
                    })
                }
            })
        })
        put("tenantGovernance", JSONObject().apply {
            put("tenantId", s.tenantGovernance.tenantId)
            put("companyName", s.tenantGovernance.companyName)
            put("subscriptionTier", s.tenantGovernance.subscriptionTier)
            put("subscriptionStatus", s.tenantGovernance.subscriptionStatus)
            put("activeCustomers", s.tenantGovernance.activeCustomers)
            put("maxCustomers", s.tenantGovernance.maxCustomers)
            put("activeTechnicians", s.tenantGovernance.activeTechnicians)
            put("maxTechnicians", s.tenantGovernance.maxTechnicians)
            put("authorizedWorkspaceCount", s.tenantGovernance.authorizedWorkspaceCount)
        })
        put("cloudDependencies", JSONArray().apply {
            s.cloudDependencies.forEach { dep ->
                put(JSONObject().apply {
                    put("component", dep.capability)
                    put("currentState", dep.localEndpoint)
                    put("targetState", dep.cloudReplacement)
                    put("status", dep.disposition.label)
                    put("worksWhenAndroidOffline", dep.worksWhenAndroidOffline)
                })
            }
        })
    }

    private fun serializeDatabaseHealth(h: BackupManager.DatabaseHealthSnapshot): JSONObject = JSONObject().apply {
        put("quickCheckOk", h.quickCheckOk)
        put("walMode", h.walMode)
        put("lastVerifiedBackupMillis", h.lastVerifiedBackupMillis)
        put("rollingSnapshotCount", h.rollingSnapshotCount)
        put("primaryChecksumPrefix", h.primaryChecksumSha256.take(16))
        put("primaryFileBytes", h.primaryFileBytes)
        put("primaryCustomerCount", h.primaryCustomerCount)
        put("primaryInvoiceCount", h.primaryInvoiceCount)
        put("primaryReportCount", h.primaryReportCount)
        put("primaryChecksumValid", h.primaryChecksumValid)
    }

    private fun serializeTrainingCatalog(): JSONObject = JSONObject().apply {
        put("passThresholdPercent", TrainingAcademyEngine.PASS_THRESHOLD_PERCENT)
        put("modules", JSONArray().apply {
            TrainingAcademyEngine.MODULES.forEach { m ->
                put(JSONObject().apply {
                    put("id", m.id)
                    put("title", m.title)
                    put("category", m.category)
                    put("durationMinutes", m.durationMinutes)
                    put("difficulty", m.difficulty)
                    put("summary", m.summary)
                    put("keyLessons", JSONArray(m.keyLessons))
                    put("quizCount", m.quiz.size)
                })
            }
        })
        put("troubleshootingGuides", JSONArray().apply {
            TrainingAcademyEngine.TROUBLESHOOTING_GUIDES.forEach { g ->
                put(JSONObject().apply {
                    put("id", g.id)
                    put("equipmentCategory", g.equipmentCategory)
                    put("symptomTitle", g.symptomTitle)
                    put("urgency", g.urgency)
                    put("diagnosticSteps", JSONArray(g.diagnosticSteps))
                    put("probableCauses", JSONArray(g.probableCauses))
                    put("fieldFixes", JSONArray(g.fieldFixes))
                })
            }
        })
        put("safetyProcedures", JSONArray().apply {
            TrainingAcademyEngine.CHEMICAL_SAFETY_PROCEDURES.forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id)
                    put("title", s.title)
                    put("hazardClass", s.hazardClass)
                    put("requiredPpe", s.requiredPpe)
                    put("handlingSteps", JSONArray(s.handlingSteps))
                    put("emergencyResponse", s.emergencyResponse)
                })
            }
        })
    }

    private fun serializeConflicts(conflicts: List<com.example.data.repository.DispatchConflictRecord>): JSONArray = JSONArray().apply {
        conflicts.forEach { c ->
            put(JSONObject().apply {
                put("operationId", c.operation.operationId)
                put("dayOfWeek", c.operation.dayOfWeek)
                put("serviceDate", c.operation.serviceDate)
                put("technicianName", c.operation.technicianName)
                put("expectedRevision", c.operation.expectedRevision)
                put("newRevision", c.operation.newRevision)
                put("remoteRevision", c.remoteRevision)
                put("stopCount", c.operation.orderedCustomerIds.size)
                put("detectedAtMillis", c.detectedAtMillis)
            })
        }
    }

    private fun serializeFailedEmails(items: List<DailyDispatchCacheManager.FailedEmailDispatch>): JSONArray = JSONArray().apply {
        items.forEach { e ->
            put(JSONObject().apply {
                put("reportId", e.reportId)
                put("customerName", e.customerName)
                put("customerEmail", e.customerEmail)
                put("reason", e.reason)
                put("failedAtMillis", e.failedAtMillis)
            })
        }
    }

    private fun serializeQaReviews(items: List<com.example.data.model.ServiceQaReviewEntity>): JSONArray = JSONArray().apply {
        items.forEach { r ->
            put(JSONObject().apply {
                put("id", r.id)
                put("reportId", r.reportId)
                put("customerName", r.customerName)
                put("technicianName", r.technicianName)
                put("serviceTimestamp", r.serviceTimestamp)
                put("severity", r.severity)
                put("checklistCompletionPercent", r.checklistCompletionPercent)
                put("photoVerified", r.photoVerified)
                put("aiAdvisorySummary", r.aiAdvisorySummary)
                put("reviewStatus", r.reviewStatus)
                put("adminNotes", r.adminNotes)
                put("reviewedBy", r.reviewedBy)
                put("reviewedAtMillis", r.reviewedAtMillis ?: 0L)
                put("exceptionsJson", r.exceptionsJson)
            })
        }
    }

    private fun serializeAutomationRules(items: List<com.example.data.model.AutomationRuleEntity>): JSONArray = JSONArray().apply {
        items.forEach { r ->
            put(JSONObject().apply {
                put("id", r.id)
                put("name", r.name)
                put("description", r.description)
                put("triggerType", r.triggerType)
                put("actionType", r.actionType)
                put("requiresAdminApproval", r.requiresAdminApproval)
                put("isEnabled", r.isEnabled)
                put("maxRetries", r.maxRetries)
                put("lastTriggeredAtMillis", r.lastTriggeredAtMillis ?: 0L)
            })
        }
    }

    private fun serializeAutomationExecutions(items: List<com.example.data.model.AutomationExecutionEntity>): JSONArray = JSONArray().apply {
        items.forEach { x ->
            put(JSONObject().apply {
                put("id", x.id)
                put("ruleId", x.ruleId)
                put("ruleName", x.ruleName)
                put("triggerType", x.triggerType)
                put("actionType", x.actionType)
                put("targetEntityName", x.targetEntityName)
                put("status", x.status)
                put("requiresAuthorization", x.requiresAuthorization)
                put("authorizedBy", x.authorizedBy)
                put("retryCount", x.retryCount)
                put("maxRetries", x.maxRetries)
                put("resultSummary", x.resultSummary)
                put("executionHost", x.executionHost)
                put("createdAtMillis", x.createdAtMillis)
            })
        }
    }

    private fun serializeBranding(b: CompanyBranding): JSONObject = JSONObject().apply {
        put("companyName", b.companyName)
        put("primaryColorHex", b.primaryColorHex)
        put("secondaryColorHex", b.secondaryColorHex)
        put("accentColorHex", b.accentColorHex)
        put("logoUrl", b.logoUrl)
        put("customerPortalTitle", b.customerPortalTitle)
        put("supportPhone", b.supportPhone)
        put("supportEmail", b.supportEmail)
        put("tagline", b.tagline)
        put("licenseNumber", b.licenseNumber)
        put("websiteUrl", b.websiteUrl)
        put("officeAddress", b.officeAddress)
        put("isCustomThemeEnabled", b.isCustomThemeEnabled)
    }

    private fun handleStormUpdate(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse {
        val tenantId = activeTenantId(repository)
        val current = loadUpgradesState(context, database, repository)
        val action = req.optString("action", "update").trim().lowercase()
        val nextStorm = when (action) {
            "toggle_checklist" -> {
                val itemId = req.optString("itemId", "").trim()
                if (itemId.isBlank()) return jsonError(400, "itemId is required")
                val updatedItems = current.stormEvent.checklists.map { item ->
                    if (item.id == itemId) {
                        val nextDone = !item.completed
                        item.copy(
                            completed = nextDone,
                            completedBy = if (nextDone) "Web Admin" else "",
                            completedAtMillis = if (nextDone) System.currentTimeMillis() else 0L
                        )
                    } else item
                }
                current.stormEvent.copy(checklists = updatedItems, updatedAtMillis = System.currentTimeMillis())
            }
            "reset_checklists" -> {
                current.stormEvent.copy(
                    checklists = StormManagementEngine.defaultFloridaChecklists(),
                    updatedAtMillis = System.currentTimeMillis()
                )
            }
            else -> {
                val levelRaw = req.optString("alertLevel", current.stormEvent.alertLevel.name).trim()
                val level = StormAlertLevel.entries.firstOrNull { it.name.equals(levelRaw, ignoreCase = true) }
                    ?: return jsonError(400, "Invalid alertLevel")
                current.stormEvent.copy(
                    stormName = req.optString("stormName", current.stormEvent.stormName).trim().take(80),
                    alertLevel = level,
                    targetAreasCsv = req.optString("targetAreasCsv", current.stormEvent.targetAreasCsv).trim().take(240),
                    expectedLandfallText = req.optString("expectedLandfallText", current.stormEvent.expectedLandfallText).trim().take(120),
                    updatedAtMillis = System.currentTimeMillis()
                )
            }
        }
        val nextState = current.copy(stormEvent = nextStorm)
        PlatformUpgradesStore.save(context, tenantId, nextState)
        return jsonOk(JSONObject().put("ok", true).put("platformUpgrades", JSONObject(PlatformUpgradesJsonCodec.encode(nextState))))
    }

    private fun handleComplianceUpdate(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse {
        val tenantId = activeTenantId(repository)
        val current = loadUpgradesState(context, database, repository)
        val action = req.optString("action", "").trim().lowercase()
        val nextState = when (action) {
            "record_inspection" -> {
                val customerName = req.optString("customerName", "").trim().take(120)
                if (customerName.isBlank()) return jsonError(400, "customerName is required")
                val fc = if (req.has("freeChlorine") && !req.isNull("freeChlorine")) req.optDouble("freeChlorine") else null
                val ph = if (req.has("ph") && !req.isNull("ph")) req.optDouble("ph") else null
                val cya = if (req.has("cyanuricAcid") && !req.isNull("cyanuricAcid")) req.optDouble("cyanuricAcid") else null
                val flow = if (req.has("flowRateGpm") && !req.isNull("flowRateGpm")) req.optDouble("flowRateGpm") else null
                val baseRecord = CommercialInspectionRecord(
                    customerId = req.optString("customerId", "").trim(),
                    customerName = customerName,
                    bodyName = req.optString("bodyName", "Main Commercial Pool").trim().ifBlank { "Main Commercial Pool" }.take(80),
                    inspectorName = req.optString("inspectorName", "Web Admin").trim().ifBlank { "Web Admin" }.take(80),
                    freeChlorine = fc?.takeIf { !it.isNaN() && it in 0.0..50.0 },
                    ph = ph?.takeIf { !it.isNaN() && it in 0.0..14.0 },
                    cyanuricAcid = cya?.takeIf { !it.isNaN() && it in 0.0..300.0 },
                    flowRateGpm = flow?.takeIf { !it.isNaN() && it in 0.0..5000.0 },
                    waterClarityClear = req.optBoolean("waterClarityClear", true),
                    mainDrainVisible = req.optBoolean("mainDrainVisible", true),
                    safetyEquipmentPresent = req.optBoolean("safetyEquipmentPresent", true),
                    selfLatchingGateOk = req.optBoolean("selfLatchingGateOk", true),
                    emergencyPhoneWorking = req.optBoolean("emergencyPhoneWorking", true),
                    vgbCoversCompliant = req.optBoolean("vgbCoversCompliant", true),
                    notes = req.optString("notes", "").trim().take(500)
                )
                val eval = CommercialComplianceEngine.evaluateInspection(baseRecord, current.compliancePolicy)
                val evaluated = baseRecord.copy(passed = eval.passed, findings = eval.findings)
                val newActions = if (!eval.passed && eval.findings.isNotEmpty()) {
                    listOf(
                        ComplianceCorrectiveAction(
                            customerId = evaluated.customerId,
                            customerName = evaluated.customerName,
                            issueSummary = eval.findings.joinToString(" • ").take(400),
                            severity = eval.highestSeverity ?: CorrectiveActionSeverity.URGENT_24H
                        )
                    )
                } else emptyList()
                current.copy(
                    inspections = listOf(evaluated) + current.inspections,
                    correctiveActions = newActions + current.correctiveActions
                )
            }
            "resolve_action" -> {
                val actionId = req.optString("actionId", "").trim()
                if (actionId.isBlank()) return jsonError(400, "actionId is required")
                val note = req.optString("resolutionNotes", "Resolved via Local Wi-Fi Admin Portal").trim().take(400)
                val updated = current.correctiveActions.map { a ->
                    if (a.id == actionId) {
                        a.copy(resolved = true, resolutionNotes = note, resolvedBy = "Web Admin", resolvedAtMillis = System.currentTimeMillis())
                    } else a
                }
                current.copy(correctiveActions = updated)
            }
            "add_certification" -> {
                val holder = req.optString("holderName", "").trim().take(100)
                val license = req.optString("licenseNumber", "").trim().take(80)
                if (holder.isBlank() || license.isBlank()) return jsonError(400, "holderName and licenseNumber are required")
                val cert = OperatorCertification(
                    holderName = holder,
                    certificationTitle = req.optString("certificationTitle", "Certified Pool Operator (CPO)").trim().take(100),
                    licenseNumber = license,
                    issuingBody = req.optString("issuingBody", "PHTA / Florida DOH").trim().take(80)
                )
                current.copy(operatorCertifications = listOf(cert) + current.operatorCertifications)
            }
            else -> return jsonError(400, "Unsupported compliance action")
        }
        PlatformUpgradesStore.save(context, tenantId, nextState)
        return jsonOk(JSONObject().put("ok", true).put("platformUpgrades", JSONObject(PlatformUpgradesJsonCodec.encode(nextState))))
    }

    private fun handleIntegrationToggle(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse {
        val tenantId = activeTenantId(repository)
        val current = loadUpgradesState(context, database, repository)
        val connectorId = req.optString("connectorId", "").trim()
        val enabled = req.optBoolean("enabled", false)
        if (connectorId.isBlank()) return jsonError(400, "connectorId is required")
        val updated = current.integrations.map { c ->
            if (c.id == connectorId) {
                c.copy(
                    enabled = enabled,
                    lastSyncMillis = System.currentTimeMillis(),
                    lastHealthMessage = if (enabled) "Enabled from Web Admin Portal" else "Disabled from Web Admin Portal"
                )
            } else c
        }
        val nextState = current.copy(integrations = updated)
        PlatformUpgradesStore.save(context, tenantId, nextState)
        return jsonOk(JSONObject().put("ok", true).put("platformUpgrades", JSONObject(PlatformUpgradesJsonCodec.encode(nextState))))
    }

    private fun handleConsentUpdate(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse {
        val tenantId = activeTenantId(repository)
        val current = loadUpgradesState(context, database, repository)
        val customerId = req.optString("customerId", "").trim()
        if (customerId.isBlank()) return jsonError(400, "customerId is required")
        val existing = current.commConsents[customerId] ?: CustomerCommunicationConsent(customerId = customerId)
        val updatedConsent = existing.copy(
            smsServiceAlertsOptIn = if (req.has("smsServiceAlertsOptIn")) req.optBoolean("smsServiceAlertsOptIn") else existing.smsServiceAlertsOptIn,
            emailReportsAndBillingOptIn = if (req.has("emailReportsAndBillingOptIn")) req.optBoolean("emailReportsAndBillingOptIn") else existing.emailReportsAndBillingOptIn,
            stormEmergencyAlertsOptIn = if (req.has("stormEmergencyAlertsOptIn")) req.optBoolean("stormEmergencyAlertsOptIn") else existing.stormEmergencyAlertsOptIn,
            marketingOffersOptIn = if (req.has("marketingOffersOptIn")) req.optBoolean("marketingOffersOptIn") else existing.marketingOffersOptIn,
            updatedAtMillis = System.currentTimeMillis(),
            updatedBy = "Web Admin"
        )
        val nextMap = current.commConsents.toMutableMap().apply { put(customerId, updatedConsent) }
        val nextState = current.copy(commConsents = nextMap)
        PlatformUpgradesStore.save(context, tenantId, nextState)
        return jsonOk(JSONObject().put("ok", true).put("platformUpgrades", JSONObject(PlatformUpgradesJsonCodec.encode(nextState))))
    }

    private fun handleAppointmentStatusUpdate(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse {
        val tenantId = activeTenantId(repository)
        val current = loadUpgradesState(context, database, repository)
        val requestId = req.optString("requestId", "").trim()
        val newStatus = req.optString("status", "").trim().uppercase()
        if (requestId.isBlank() || newStatus !in ALLOWED_APPOINTMENT_STATUSES) {
            return jsonError(400, "Valid requestId and status are required")
        }
        val updated = current.appointmentRequests.map { r ->
            if (r.id == requestId) r.copy(status = newStatus) else r
        }
        val nextState = current.copy(appointmentRequests = updated)
        PlatformUpgradesStore.save(context, tenantId, nextState)
        return jsonOk(JSONObject().put("ok", true).put("platformUpgrades", JSONObject(PlatformUpgradesJsonCodec.encode(nextState))))
    }

    private fun handleDocumentSave(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse {
        val tenantId = activeTenantId(repository)
        val current = loadUpgradesState(context, database, repository)
        val title = req.optString("title", "").trim().take(140)
        if (title.isBlank()) return jsonError(400, "Document title is required")
        val catRaw = req.optString("category", DigitalDocumentCategory.SERVICE_AGREEMENT.name).trim()
        val category = DigitalDocumentCategory.entries.firstOrNull { it.name.equals(catRaw, ignoreCase = true) }
            ?: return jsonError(400, "Invalid document category")
        // Intentionally never accept forged signature fields from the admin portal API.
        val doc = DigitalDocumentRecord(
            id = "doc_${UUID.randomUUID().toString().take(8)}",
            title = title,
            category = category,
            relatedEntityId = req.optString("relatedEntityId", "").trim().take(80),
            relatedEntityName = req.optString("relatedEntityName", "").trim().take(120),
            summary = req.optString("summary", "").trim().take(300),
            bodyContent = req.optString("bodyContent", "").trim().take(12_000),
            version = req.optString("version", "1.0").trim().ifBlank { "1.0" }.take(20),
            requiresSignature = req.optBoolean("requiresSignature", category == DigitalDocumentCategory.SERVICE_AGREEMENT)
        )
        val nextState = current.copy(documents = listOf(doc) + current.documents)
        PlatformUpgradesStore.save(context, tenantId, nextState)
        return jsonOk(JSONObject().put("ok", true).put("platformUpgrades", JSONObject(PlatformUpgradesJsonCodec.encode(nextState))))
    }

    private fun handleDocumentResetSignature(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse {
        val tenantId = activeTenantId(repository)
        val current = loadUpgradesState(context, database, repository)
        val documentId = req.optString("documentId", "").trim()
        if (documentId.isBlank()) return jsonError(400, "documentId is required")
        val updated = current.documents.map { doc ->
            if (doc.id == documentId) {
                doc.copy(
                    signedByName = "",
                    signatureStrokeData = "",
                    signedAtMillis = 0L,
                    signatureDigest = ""
                )
            } else doc
        }
        val nextState = current.copy(documents = updated)
        PlatformUpgradesStore.save(context, tenantId, nextState)
        return jsonOk(JSONObject().put("ok", true).put("platformUpgrades", JSONObject(PlatformUpgradesJsonCodec.encode(nextState))))
    }

    private fun handleDocumentDelete(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse {
        val tenantId = activeTenantId(repository)
        val current = loadUpgradesState(context, database, repository)
        val documentId = req.optString("documentId", "").trim()
        if (documentId.isBlank()) return jsonError(400, "documentId is required")
        val nextState = current.copy(documents = current.documents.filterNot { it.id == documentId })
        PlatformUpgradesStore.save(context, tenantId, nextState)
        return jsonOk(JSONObject().put("ok", true).put("platformUpgrades", JSONObject(PlatformUpgradesJsonCodec.encode(nextState))))
    }

    private fun handleAutomationRuleToggle(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse = runBlocking {
        val tenantId = activeTenantId(repository)
        val ruleId = req.optString("ruleId", "").trim()
        val enabled = req.optBoolean("isEnabled", true)
        if (ruleId.isBlank()) return@runBlocking jsonError(400, "ruleId is required")
        val existing = database.automationDao().getRulesForTenantDirect(tenantId).firstOrNull { it.id == ruleId }
            ?: return@runBlocking jsonError(404, "Automation rule not found")
        repository.saveAutomationRule(
            existing.copy(
                isEnabled = enabled,
                syncStatus = SyncStatus.PENDING_SYNC,
                lastModified = System.currentTimeMillis()
            )
        )
        jsonOk(JSONObject().put("ok", true).put("ruleId", ruleId).put("isEnabled", enabled))
    }

    private fun handleAutomationExecutionDecision(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse = runBlocking {
        val tenantId = activeTenantId(repository)
        val executionId = req.optString("executionId", "").trim()
        val decision = req.optString("decision", "").trim().uppercase()
        if (executionId.isBlank() || decision !in ALLOWED_AUTOMATION_DECISIONS) {
            return@runBlocking jsonError(400, "Valid executionId and allowlisted decision (APPROVED, REJECTED, CANCELLED) required")
        }
        val existing = database.automationDao().getExecutionById(tenantId, executionId)
            ?: return@runBlocking jsonError(404, "Automation execution not found")
        val now = System.currentTimeMillis()
        // Never allow client-side transition to RUNNING or mutation of claimToken/attempts.
        val updated = existing.copy(
            status = decision,
            authorizedBy = "Web Admin",
            authorizedAtMillis = now,
            resultSummary = when (decision) {
                "APPROVED" -> "Approved via Local Wi-Fi Admin Portal"
                AutomationExecutionStatus.REJECTED -> "Rejected via Local Wi-Fi Admin Portal"
                else -> "Cancelled via Local Wi-Fi Admin Portal"
            },
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = now
        )
        repository.saveAutomationExecution(updated)
        jsonOk(JSONObject().put("ok", true).put("executionId", executionId).put("status", decision))
    }

    private fun handleFeatureFlagToggle(
        context: Context,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse {
        val tenantId = activeTenantId(repository)
        val flagKey = req.optString("flagKey", "").trim()
        val enabled = req.optBoolean("enabled", false)
        val flag = PlatformFeatureFlag.entries.firstOrNull {
            it.name.equals(flagKey, ignoreCase = true) || it.key.equals(flagKey, ignoreCase = true)
        } ?: return jsonError(400, "Unknown feature flag")
        val updated = FeatureFlagRegistry.setFlag(context, tenantId, flag, enabled, updatedBy = "Web Admin")
        return jsonOk(JSONObject().put("ok", true).put("flagKey", flag.name).put("enabled", updated.isEnabled(flag)))
    }

    private fun handleAiPolicyUpdate(
        context: Context,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse {
        val current = CentralAiGateway.policy.value
        val nextDaily = req.optInt("dailyCallLimit", current.dailyCallLimit).coerceIn(10, 5000)
        val nextMonthly = req.optDouble("monthlySpendLimitUsd", current.monthlySpendLimitUsd).let {
            if (it.isNaN()) current.monthlySpendLimitUsd else it.coerceIn(1.0, 5000.0)
        }
        val updated = current.copy(
            tenantId = activeTenantId(repository),
            dailyCallLimit = nextDaily,
            monthlySpendLimitUsd = nextMonthly,
            redactCustomerPii = if (req.has("redactCustomerPii")) req.optBoolean("redactCustomerPii") else current.redactCustomerPii,
            enforcePhotoPiiGuardrail = if (req.has("enforcePhotoPiiGuardrail")) req.optBoolean("enforcePhotoPiiGuardrail") else current.enforcePhotoPiiGuardrail,
            enforceDeterministicFinancialAndChemGuardrail = if (req.has("enforceDeterministicFinancialAndChemGuardrail")) {
                req.optBoolean("enforceDeterministicFinancialAndChemGuardrail")
            } else {
                current.enforceDeterministicFinancialAndChemGuardrail
            }
        )
        CentralAiGateway.updatePolicy(context, updated, triggerCloudSync = true)
        return jsonOk(
            JSONObject()
                .put("ok", true)
                .put("dailyCallLimit", updated.dailyCallLimit)
                .put("monthlySpendLimitUsd", updated.monthlySpendLimitUsd)
                .put("redactCustomerPii", updated.redactCustomerPii)
                .put("enforcePhotoPiiGuardrail", updated.enforcePhotoPiiGuardrail)
        )
    }

    private fun handleBrandingUpdate(
        context: Context,
        repository: PoolRepository,
        req: JSONObject,
        invalidateSnapshotCache: () -> Unit
    ): EnterpriseApiResponse {
        val current = repository.activeBranding.value
        fun validHex(raw: String, fallback: String): String {
            val trimmed = raw.trim()
            return if (HEX_COLOR_REGEX.matches(trimmed)) trimmed.uppercase() else fallback
        }
        fun validUrl(raw: String, fallback: String): String {
            val trimmed = raw.trim().take(240)
            if (trimmed.isEmpty()) return ""
            return if (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) {
                trimmed
            } else fallback
        }
        val updated = current.copy(
            companyName = req.optString("companyName", current.companyName).trim().ifBlank { current.companyName }.take(80),
            tagline = req.optString("tagline", current.tagline).trim().take(120),
            licenseNumber = req.optString("licenseNumber", current.licenseNumber).trim().take(60),
            websiteUrl = if (req.has("websiteUrl")) validUrl(req.optString("websiteUrl", ""), current.websiteUrl) else current.websiteUrl,
            officeAddress = req.optString("officeAddress", current.officeAddress).trim().take(180),
            supportPhone = req.optString("supportPhone", current.supportPhone).trim().take(40),
            supportEmail = req.optString("supportEmail", current.supportEmail).trim().take(100),
            primaryColorHex = if (req.has("primaryColorHex")) validHex(req.optString("primaryColorHex", ""), current.primaryColorHex) else current.primaryColorHex,
            secondaryColorHex = if (req.has("secondaryColorHex")) validHex(req.optString("secondaryColorHex", ""), current.secondaryColorHex) else current.secondaryColorHex,
            accentColorHex = if (req.has("accentColorHex")) validHex(req.optString("accentColorHex", ""), current.accentColorHex) else current.accentColorHex,
            isCustomThemeEnabled = if (req.has("isCustomThemeEnabled")) req.optBoolean("isCustomThemeEnabled") else true
        )
        repository.updateCompanyBranding(updated)
        BackupManager.bumpRevision(context)
        invalidateSnapshotCache()
        return jsonOk(JSONObject().put("ok", true).put("branding", serializeBranding(updated)))
    }

    private fun handleQaReviewUpdate(
        context: Context,
        database: PoolDatabase,
        repository: PoolRepository,
        req: JSONObject
    ): EnterpriseApiResponse = runBlocking {
        val tenantId = activeTenantId(repository)
        val reviewId = req.optString("reviewId", "").trim()
        val status = req.optString("reviewStatus", "").trim().uppercase()
        if (reviewId.isBlank() || status !in ALLOWED_QA_STATUSES) {
            return@runBlocking jsonError(400, "Valid reviewId and reviewStatus are required")
        }
        val existing = database.serviceQaDao().getById(tenantId, reviewId)
            ?: return@runBlocking jsonError(404, "QA review not found")
        val note = req.optString("adminNotes", existing.adminNotes).trim().take(600)
        val updated = existing.copy(
            reviewStatus = status,
            adminNotes = note,
            reviewedBy = "Web Admin",
            reviewedAtMillis = System.currentTimeMillis(),
            nonPunitivePolicyEnforced = true,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = System.currentTimeMillis()
        )
        repository.saveServiceQaReview(updated)
        jsonOk(JSONObject().put("ok", true).put("reviewId", reviewId).put("reviewStatus", status))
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
