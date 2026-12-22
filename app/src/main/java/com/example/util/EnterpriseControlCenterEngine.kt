package com.example.util

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.BuildConfig
import com.example.R
import com.example.data.model.AutomationExecutionEntity
import com.example.data.model.AutomationRuleEntity
import com.example.data.model.IntegrationConnector
import com.example.data.model.IntegrationStatus
import com.example.data.model.StripeConfig
import com.example.data.model.TenantMembership
import com.example.data.model.TenantProfile
import com.example.data.model.TenantRole
import com.example.data.repository.SyncInfo
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class HealthSeverity(val label: String) {
    HEALTHY("Healthy"),
    WARNING("Attention"),
    CRITICAL("Action Required")
}

data class DiagnosticProbeResult(
    val id: String,
    val label: String,
    val severity: HealthSeverity,
    val detail: String,
    val measuredAtMillis: Long = System.currentTimeMillis()
)

data class SystemHealthTelemetry(
    val appVersionName: String,
    val appVersionCode: Int,
    val heapUsedMb: Long,
    val heapMaxMb: Long,
    val heapUsagePercent: Int,
    val roomDbSizeKb: Long,
    val totalRoomRecords: Int,
    val customersCount: Int,
    val reportsCount: Int,
    val invoicesCount: Int,
    val equipmentCount: Int,
    val workOrdersCount: Int,
    val isNetworkConnected: Boolean,
    val networkTransportLabel: String,
    val localServerRunning: Boolean,
    val localServerRequestsServed: Long,
    val overallSeverity: HealthSeverity,
    val probes: List<DiagnosticProbeResult>
)

data class SecurityPostureTelemetry(
    val firebaseSignedIn: Boolean,
    val signedInEmail: String,
    val signedInUidShort: String,
    val activeTenantRole: TenantRole,
    val biometricLockEnabled: Boolean,
    val hasCustomMasterPin: Boolean,
    val lanSslEnabled: Boolean,
    val lanTokenProtected: Boolean,
    val lanCertFingerprintShort: String,
    val activeTeamCount: Int,
    val pendingInviteCount: Int,
    val securityScorePercent: Int,
    val recommendations: List<String>
)

data class BackupAndDrTelemetry(
    val localAutoBackupExists: Boolean,
    val localAutoBackupSizeKb: Long,
    val localAutoBackupTimestamp: Long,
    val lastCloudSyncTimestamp: Long,
    val pendingSyncTotal: Int,
    val pendingReportsCount: Int,
    val pendingPhotosCount: Int,
    val pendingEmailsCount: Int,
    val cachedDispatchStopsCount: Int,
    val localRevision: Long,
    val lastBackupMessage: String,
    val rpoStatusLabel: String,
    val drReadinessSeverity: HealthSeverity,
    val failedOfflineEmailsCount: Int = 0,
    val dispatchConflictsCount: Int = 0
)

data class AutomationHealthTelemetry(
    val totalRules: Int,
    val enabledRules: Int,
    val totalExecutions: Int,
    val queuedCount: Int,
    val awaitingApprovalCount: Int,
    val runningCount: Int,
    val succeededCount: Int,
    val retryingCount: Int,
    val failedCount: Int,
    val cancelledCount: Int,
    val cloudHostedExecutions: Int,
    val deviceHostedExecutions: Int,
    val scheduleIntervalHours: Int
)

data class IntegrationHealthSummary(
    val totalConnectors: Int,
    val connectedCount: Int,
    val attentionCount: Int,
    val availableCount: Int
)

data class TenantGovernanceSummary(
    val tenantId: String,
    val companyName: String,
    val subscriptionTier: String,
    val subscriptionStatus: String,
    val activeCustomers: Int,
    val maxCustomers: Int,
    val activeTechnicians: Int,
    val maxTechnicians: Int,
    val authorizedWorkspaceCount: Int,
    val foundingTenantPathEnabled: Boolean,
    val foundingDualWriteEnabled: Boolean
)

enum class CloudMigrationDisposition(val label: String) {
    CLOUD_INDEPENDENT("Cloud Independent"),
    CLOUD_FUNCTION_BACKED("Cloud Function Ready"),
    OPTIONAL_LAN_ACCELERATOR("Optional LAN Accelerator")
}

data class LocalServerDependencyItem(
    val localEndpoint: String,
    val capability: String,
    val cloudReplacement: String,
    val disposition: CloudMigrationDisposition,
    val worksWhenAndroidOffline: Boolean
)

data class CloudCostTierEstimate(
    val tierName: String,
    val scaleDescription: String,
    val estimatedMonthlyUsdRange: String,
    val breakdown: String
)

data class EnterpriseControlCenterSnapshot(
    val generatedAtMillis: Long,
    val firestoreDatabaseId: String,
    val systemHealth: SystemHealthTelemetry,
    val securityPosture: SecurityPostureTelemetry,
    val syncInfo: SyncInfo,
    val backupDr: BackupAndDrTelemetry,
    val aiPolicy: AiGatewayPolicyConfig,
    val aiUsage: AiGatewayUsageSummary,
    val automationHealth: AutomationHealthTelemetry,
    val integrationHealth: IntegrationHealthSummary,
    val featureFlags: FeatureFlagSnapshot,
    val tenantGovernance: TenantGovernanceSummary,
    val localServerState: LocalWebServerState,
    val cloudDependencies: List<LocalServerDependencyItem>,
    val cloudCostTiers: List<CloudCostTierEstimate>
)

/**
 * Pure real-data telemetry assembler for Module 1 (Enterprise Control Center) and
 * Module 2 (Cloud Independence Audit). Every number originates directly from live Android
 * runtime state, Room files/counts, Firestore SyncInfo, CentralAiGateway counters,
 * AutomationExecutionEntity rows, and IntegrationMarketplace connectors.
 */
object EnterpriseControlCenterEngine {

    private const val AUTO_BACKUP_FILE = "crm_auto_backup.json"
    private const val ROOM_DB_FILE = "pool_database"

    /**
     * Authoritative inventory of every Android-hosted LocalWebAdminServer endpoint,
     * its cloud-independent replacement, and whether it operates when Android is offline.
     */
    val LOCAL_SERVER_DEPENDENCY_MATRIX: List<LocalServerDependencyItem> = listOf(
        LocalServerDependencyItem(
            localEndpoint = "GET/POST /api/data & /api/status",
            capability = "Desktop Web Admin CRUD & Revision Polling",
            cloudReplacement = "Firebase Hosting (/index.html) + Firestore Named DB + IndexedDB Offline Cache",
            disposition = CloudMigrationDisposition.CLOUD_INDEPENDENT,
            worksWhenAndroidOffline = true
        ),
        LocalServerDependencyItem(
            localEndpoint = "GET /platform-admin",
            capability = "Multi-Tenant SaaS Governance & Audit Console",
            cloudReplacement = "Firebase Hosting (/platform-admin.html) + Firestore Privacy Wall Rules",
            disposition = CloudMigrationDisposition.CLOUD_INDEPENDENT,
            worksWhenAndroidOffline = true
        ),
        LocalServerDependencyItem(
            localEndpoint = "On-Device Customer Portal View",
            capability = "Client Service History, Invoices & Estimate E-Signatures",
            cloudReplacement = "Firebase Hosting (/portal -> /customer-portal.html) + Cloud Functions (getCustomerPortalSnapshot, submitCustomerPortalEstimateApproval)",
            disposition = CloudMigrationDisposition.CLOUD_FUNCTION_BACKED,
            worksWhenAndroidOffline = true
        ),
        LocalServerDependencyItem(
            localEndpoint = "WorkManager AutomationScheduleWorker",
            capability = "Scheduled Overdue Invoice, Warranty & High-PSI Automations",
            cloudReplacement = "Cloud Functions v2 (scheduledTenantAutomationScan, onServiceReportAutomationTrigger, authorizeAndExecuteSensitiveAutomation)",
            disposition = CloudMigrationDisposition.CLOUD_FUNCTION_BACKED,
            worksWhenAndroidOffline = true
        ),
        LocalServerDependencyItem(
            localEndpoint = "POST /api/send-bulk-email, /api/test-email, /api/send-sms, /api/notify-tech",
            capability = "Privileged Email, SMS & Technician Dispatch Notifications",
            cloudReplacement = "Cloud Function dispatchCloudNotification (server-side credentials & Admin RBAC) with LAN fallback",
            disposition = CloudMigrationDisposition.CLOUD_FUNCTION_BACKED,
            worksWhenAndroidOffline = true
        ),
        LocalServerDependencyItem(
            localEndpoint = "POST /api/cloud/sync-now & Auto-Backup",
            capability = "Local SHA-256 Recovery Vault & Cloud Count Telemetry",
            cloudReplacement = "Cloud Functions scheduledNightlyCloudBackup (count telemetry only — restorable snapshots stored locally in 5-slot SHA-256 Vault)",
            disposition = CloudMigrationDisposition.CLOUD_FUNCTION_BACKED,
            worksWhenAndroidOffline = true
        ),
        LocalServerDependencyItem(
            localEndpoint = "GET /api/photo, /api/ssl/*, /api/open-google-messages",
            capability = "Zero-Latency Same-Wi-Fi Photo Streaming, LAN TLS Certs & Phone SMS Handoff",
            cloudReplacement = "Preserved on Local Wi-Fi LAN for zero-egress office speed; photos also inline-cached in Firestore reports",
            disposition = CloudMigrationDisposition.OPTIONAL_LAN_ACCELERATOR,
            worksWhenAndroidOffline = false
        )
    )

    val CLOUD_COST_TIERS: List<CloudCostTierEstimate> = listOf(
        CloudCostTierEstimate(
            tierName = "Solo / Starter (1–80 Pools)",
            scaleDescription = "1 technician, hourly cloud scheduler, hosted Web Admin + Customer Portal",
            estimatedMonthlyUsdRange = "$0 – $8 / mo",
            breakdown = "Firebase Spark/Blaze free tier covers Hosting (10 GB), Firestore (50K reads/20K writes/day), and Functions (2M invocations/mo); only Cloud Scheduler (~$0.10/job) + light AI usage apply."
        ),
        CloudCostTierEstimate(
            tierName = "Growth Fleet (100–350 Pools)",
            scaleDescription = "3–5 technicians, active Customer Portal approvals, nightly cloud backups, Gemini AI",
            estimatedMonthlyUsdRange = "$15 – $42 / mo",
            breakdown = "Firestore reads/writes & backups ($6–$14), Cloud Functions Gen 2 + Cloud Scheduler ($3–$8), Firebase Hosting bandwidth ($1–$4), Central AI Gateway capped at $25/mo."
        ),
        CloudCostTierEstimate(
            tierName = "Commercial Enterprise (1,000+ Pools)",
            scaleDescription = "15+ technicians, multi-tenant SaaS workspaces, FAC 64E-9 compliance logs, bulk alerts",
            estimatedMonthlyUsdRange = "$65 – $185 / mo",
            breakdown = "Firestore storage/throughput ($25–$70), Cloud Functions + Scheduler ($12–$30), Cloud Storage/Hosting egress ($8–$20), Twilio/SMTP relay ($10–$35), AI Gateway ($10–$30)."
        )
    )

    fun buildSnapshot(
        context: Context,
        customersCount: Int,
        activeCustomersCount: Int,
        reportsCount: Int,
        invoicesCount: Int,
        equipmentCount: Int,
        workOrdersCount: Int,
        activeTechniciansCount: Int,
        syncInfo: SyncInfo,
        stripeConfig: StripeConfig?,
        localWebServerState: LocalWebServerState,
        aiPolicy: AiGatewayPolicyConfig,
        aiUsage: AiGatewayUsageSummary,
        automationRules: List<AutomationRuleEntity>,
        automationExecutions: List<AutomationExecutionEntity>,
        automationScheduleIntervalHours: Int,
        integrations: List<IntegrationConnector>,
        featureFlags: FeatureFlagSnapshot,
        activeTenantProfile: TenantProfile,
        activeTenantRole: TenantRole,
        memberships: List<TenantMembership>,
        pendingInviteCount: Int,
        foundingTenantPathEnabled: Boolean,
        foundingDualWriteEnabled: Boolean,
        firebaseSignedIn: Boolean,
        signedInEmail: String,
        signedInUid: String,
        lastBackupMessage: String,
        nowMillis: Long = System.currentTimeMillis()
    ): EnterpriseControlCenterSnapshot {
        val dbId = runCatching { context.getString(R.string.firestore_database_id) }
            .getOrDefault("unconfigured")

        // 1. Real JVM memory + Room SQLite DB size + Connectivity
        val runtime = Runtime.getRuntime()
        val heapMaxMb = (runtime.maxMemory() / (1024L * 1024L)).coerceAtLeast(1L)
        val heapUsedMb = ((runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L)).coerceAtLeast(0L)
        val heapPct = ((heapUsedMb * 100L) / heapMaxMb).toInt().coerceIn(0, 100)

        val roomDbFile = runCatching { context.getDatabasePath(ROOM_DB_FILE) }.getOrNull()
        val roomWalFile = roomDbFile?.let { File(it.parentFile, "$ROOM_DB_FILE-wal") }
        val roomBytes = (roomDbFile?.takeIf { it.exists() }?.length() ?: 0L) +
            (roomWalFile?.takeIf { it.exists() }?.length() ?: 0L)
        val roomDbSizeKb = roomBytes / 1024L

        val (netConnected, netLabel) = resolveNetworkStatus(context, syncInfo.isOnline)
        val totalRecords = customersCount + reportsCount + invoicesCount + equipmentCount + workOrdersCount + automationExecutions.size

        val probes = mutableListOf<DiagnosticProbeResult>()
        probes += DiagnosticProbeResult(
            id = "probe_room",
            label = "Local Room Database (Offline-First)",
            severity = if (roomDbFile?.exists() == true || totalRecords > 0) HealthSeverity.HEALTHY else HealthSeverity.WARNING,
            detail = "$totalRecords persisted records • ${roomDbSizeKb} KB on disk",
            measuredAtMillis = nowMillis
        )
        probes += DiagnosticProbeResult(
            id = "probe_firebase",
            label = "Firebase Named Database Sync",
            severity = when {
                !firebaseSignedIn -> HealthSeverity.WARNING
                !netConnected -> HealthSeverity.WARNING
                syncInfo.pendingCount > 25 -> HealthSeverity.WARNING
                else -> HealthSeverity.HEALTHY
            },
            detail = when {
                !firebaseSignedIn -> "Sign in with Google to enable cloud sync (${syncInfo.pendingCount} local queued)"
                !netConnected -> "Offline — ${syncInfo.pendingCount} item(s) safely buffered in durable Room queue"
                syncInfo.pendingCount > 0 -> "Online ($netLabel) • ${syncInfo.pendingCount} item(s) pending cloud push"
                else -> "Online ($netLabel) • Fully synced with Firestore"
            },
            measuredAtMillis = nowMillis
        )
        probes += DiagnosticProbeResult(
            id = "probe_memory",
            label = "Runtime Memory Headroom",
            severity = when {
                heapPct >= 88 -> HealthSeverity.CRITICAL
                heapPct >= 75 -> HealthSeverity.WARNING
                else -> HealthSeverity.HEALTHY
            },
            detail = "${heapUsedMb} MB / ${heapMaxMb} MB JVM heap ($heapPct%)",
            measuredAtMillis = nowMillis
        )
        probes += DiagnosticProbeResult(
            id = "probe_lan_server",
            label = "Optional Local Wi-Fi Server",
            severity = HealthSeverity.HEALTHY,
            detail = if (localWebServerState.isRunning) {
                "Running on ${localWebServerState.preferredUrl.ifBlank { "port ${localWebServerState.port}" }} • ${localWebServerState.totalRequestsServed} reqs"
            } else {
                "Idle (Cloud portal operates independently without LAN server)"
            },
            measuredAtMillis = nowMillis
        )
        val overallSeverity = when {
            probes.any { it.severity == HealthSeverity.CRITICAL } -> HealthSeverity.CRITICAL
            probes.any { it.severity == HealthSeverity.WARNING } -> HealthSeverity.WARNING
            else -> HealthSeverity.HEALTHY
        }

        val systemHealth = SystemHealthTelemetry(
            appVersionName = BuildConfig.VERSION_NAME,
            appVersionCode = BuildConfig.VERSION_CODE,
            heapUsedMb = heapUsedMb,
            heapMaxMb = heapMaxMb,
            heapUsagePercent = heapPct,
            roomDbSizeKb = roomDbSizeKb,
            totalRoomRecords = totalRecords,
            customersCount = customersCount,
            reportsCount = reportsCount,
            invoicesCount = invoicesCount,
            equipmentCount = equipmentCount,
            workOrdersCount = workOrdersCount,
            isNetworkConnected = netConnected,
            networkTransportLabel = netLabel,
            localServerRunning = localWebServerState.isRunning,
            localServerRequestsServed = localWebServerState.totalRequestsServed,
            overallSeverity = overallSeverity,
            probes = probes
        )

        // 2. Real Security & Access Management posture
        val biometricOn = stripeConfig?.biometricLockEnabled ?: true
        val rawPin = stripeConfig?.masterPin.orEmpty()
        val hasCustomPin = rawPin.isNotBlank() && rawPin != "1234"
        val lanSsl = localWebServerState.sslEnabled
        val lanToken = localWebServerState.requireTokenOnLan
        val secChecks = listOf(
            firebaseSignedIn,
            biometricOn,
            hasCustomPin,
            lanToken,
            aiPolicy.redactCustomerPii
        )
        val secScore = ((secChecks.count { it } * 100) / secChecks.size).coerceIn(0, 100)
        val secRecs = buildList {
            if (!firebaseSignedIn) add("Connect Google Sign-In to enforce server-verified Firestore access and cloud backups.")
            if (!hasCustomPin) add("Replace default Admin PIN (1234) in Settings with a strong custom passcode.")
            if (!biometricOn) add("Enable Biometric Admin Lock to protect financial and customer records.")
            if (!aiPolicy.redactCustomerPii) add("Enable Central AI Gateway PII redaction guardrail.")
            if (localWebServerState.isRunning && !lanSsl) add("Enable Local HTTPS/TLS on the Wi-Fi server for encrypted LAN sessions.")
        }
        val securityPosture = SecurityPostureTelemetry(
            firebaseSignedIn = firebaseSignedIn,
            signedInEmail = signedInEmail.ifBlank { "Local Device Mode (Not signed in)" },
            signedInUidShort = if (signedInUid.length > 10) "${signedInUid.take(6)}…${signedInUid.takeLast(4)}" else signedInUid,
            activeTenantRole = activeTenantRole,
            biometricLockEnabled = biometricOn,
            hasCustomMasterPin = hasCustomPin,
            lanSslEnabled = lanSsl,
            lanTokenProtected = lanToken,
            lanCertFingerprintShort = localWebServerState.certFingerprintSha256.take(16),
            activeTeamCount = activeTechniciansCount,
            pendingInviteCount = pendingInviteCount,
            securityScorePercent = secScore,
            recommendations = secRecs
        )

        // 3. Real Backup & Disaster Recovery telemetry
        val autoBackupFile = File(context.filesDir, AUTO_BACKUP_FILE)
        val backupExists = autoBackupFile.exists()
        val backupSizeKb = if (backupExists) (autoBackupFile.length() / 1024L).coerceAtLeast(1L) else 0L
        val backupTs = if (backupExists) autoBackupFile.lastModified() else 0L
        val latestBackupOrSync = maxOf(backupTs, syncInfo.lastSyncTimestamp)
        val ageHours = if (latestBackupOrSync > 0L) ((nowMillis - latestBackupOrSync) / 3_600_000L).coerceAtLeast(0L) else Long.MAX_VALUE
        val activeTid = activeTenantProfile.id.ifBlank { com.example.data.model.TenantConstants.FOUNDING_TENANT_ID }
        val failedEmailsCount = runCatching {
            DailyDispatchCacheManager.getFailedEmailDispatches(context, activeTid).size
        }.getOrDefault(0)
        val dispatchConflictsCount = runCatching {
            val raw = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
                .getString("dispatch_route_conflicts_v1", "[]") ?: "[]"
            val arr = JSONArray(raw)
            var count = 0
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val tid = obj.optString("tenantId", com.example.data.model.TenantConstants.FOUNDING_TENANT_ID)
                    .ifBlank { com.example.data.model.TenantConstants.FOUNDING_TENANT_ID }
                if (tid == activeTid) count++
            }
            count
        }.getOrDefault(0)

        val drSeverity = when {
            latestBackupOrSync == 0L -> HealthSeverity.CRITICAL
            !firebaseSignedIn || ageHours > 48L || failedEmailsCount > 0 || dispatchConflictsCount > 0 -> HealthSeverity.WARNING
            else -> HealthSeverity.HEALTHY
        }
        val rpoLabel = when {
            latestBackupOrSync == 0L -> "No verified local snapshot yet"
            failedEmailsCount > 0 || dispatchConflictsCount > 0 -> "Action needed: $failedEmailsCount failed email(s), $dispatchConflictsCount route conflict(s)"
            ageHours < 1L -> "RPO < 1 hour (Fresh local SHA-256 + cloud sync)"
            ageHours <= 24L -> "RPO ~${ageHours}h (Within 24-hour local snapshot window)"
            else -> "Last backup ${ageHours}h ago — run Verified Backup now"
        }
        val backupDr = BackupAndDrTelemetry(
            localAutoBackupExists = backupExists,
            localAutoBackupSizeKb = backupSizeKb,
            localAutoBackupTimestamp = backupTs,
            lastCloudSyncTimestamp = syncInfo.lastSyncTimestamp,
            pendingSyncTotal = syncInfo.pendingCount,
            pendingReportsCount = syncInfo.pendingReportsCount,
            pendingPhotosCount = syncInfo.pendingPhotosCount,
            pendingEmailsCount = syncInfo.pendingEmailsCount,
            cachedDispatchStopsCount = syncInfo.cachedDispatchStopsCount,
            localRevision = BackupManager.getRevision(context),
            lastBackupMessage = lastBackupMessage.ifBlank { syncInfo.message },
            rpoStatusLabel = rpoLabel,
            drReadinessSeverity = drSeverity,
            failedOfflineEmailsCount = failedEmailsCount,
            dispatchConflictsCount = dispatchConflictsCount
        )

        // 4. Real Automation Execution History telemetry
        val statusCounts = automationExecutions.groupingBy { it.status.uppercase() }.eachCount()
        val cloudExecs = automationExecutions.count { it.executionHost.contains("CLOUD", ignoreCase = true) }
        val deviceExecs = automationExecutions.size - cloudExecs
        val automationHealth = AutomationHealthTelemetry(
            totalRules = automationRules.size,
            enabledRules = automationRules.count { it.isEnabled },
            totalExecutions = automationExecutions.size,
            queuedCount = statusCounts["QUEUED"] ?: 0,
            awaitingApprovalCount = (statusCounts["AWAITING_APPROVAL"] ?: 0) + (statusCounts["PENDING_APPROVAL"] ?: 0),
            runningCount = statusCounts["RUNNING"] ?: 0,
            succeededCount = (statusCounts["SUCCEEDED"] ?: 0) + (statusCounts["EXECUTED"] ?: 0),
            retryingCount = statusCounts["RETRYING"] ?: 0,
            failedCount = (statusCounts["FAILED"] ?: 0) + (statusCounts["FAILED_PERMANENT"] ?: 0),
            cancelledCount = (statusCounts["CANCELLED"] ?: 0) + (statusCounts["REJECTED"] ?: 0),
            cloudHostedExecutions = cloudExecs,
            deviceHostedExecutions = deviceExecs,
            scheduleIntervalHours = automationScheduleIntervalHours
        )

        // 5. Real Integration Health summary
        val integrationHealth = IntegrationHealthSummary(
            totalConnectors = integrations.size,
            connectedCount = integrations.count { it.status == IntegrationStatus.CONNECTED || it.enabled },
            attentionCount = integrations.count { it.status == IntegrationStatus.ATTENTION },
            availableCount = integrations.count { it.status == IntegrationStatus.AVAILABLE && !it.enabled }
        )

        // 6. Real Tenant Governance summary
        val tenantGovernance = TenantGovernanceSummary(
            tenantId = activeTenantProfile.id,
            companyName = activeTenantProfile.name,
            subscriptionTier = activeTenantProfile.subscriptionTier,
            subscriptionStatus = activeTenantProfile.subscriptionStatus,
            activeCustomers = activeCustomersCount,
            maxCustomers = activeTenantProfile.limits.maxCustomers,
            activeTechnicians = activeTechniciansCount,
            maxTechnicians = activeTenantProfile.limits.maxTechnicians,
            authorizedWorkspaceCount = memberships.size.coerceAtLeast(1),
            foundingTenantPathEnabled = foundingTenantPathEnabled,
            foundingDualWriteEnabled = foundingDualWriteEnabled
        )

        return EnterpriseControlCenterSnapshot(
            generatedAtMillis = nowMillis,
            firestoreDatabaseId = dbId,
            systemHealth = systemHealth,
            securityPosture = securityPosture,
            syncInfo = syncInfo,
            backupDr = backupDr,
            aiPolicy = aiPolicy,
            aiUsage = aiUsage,
            automationHealth = automationHealth,
            integrationHealth = integrationHealth,
            featureFlags = featureFlags,
            tenantGovernance = tenantGovernance,
            localServerState = localWebServerState,
            cloudDependencies = LOCAL_SERVER_DEPENDENCY_MATRIX,
            cloudCostTiers = CLOUD_COST_TIERS
        )
    }

    private fun resolveNetworkStatus(context: Context, fallbackOnline: Boolean): Pair<Boolean, String> {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return fallbackOnline to if (fallbackOnline) "Online" else "Offline"
            val network = cm.activeNetwork ?: return false to "Offline"
            val caps = cm.getNetworkCapabilities(network) ?: return false to "Offline"
            val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val label = when {
                !hasInternet -> "Offline"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                else -> "Online"
            }
            hasInternet to label
        }.getOrDefault(fallbackOnline to if (fallbackOnline) "Online" else "Offline")
    }

    /**
     * Generates a strictly redacted diagnostic JSON snapshot suitable for troubleshooting or
     * support sharing. Never includes emails, Firebase UIDs, LAN tokens, cert fingerprints,
     * passwords, API keys, or customer PII.
     */
    fun buildSafeDiagnosticReportJson(snapshot: EnterpriseControlCenterSnapshot): String {
        val root = JSONObject()
        root.put("schema", "project_elevate_safe_diagnostics_v1")
        root.put("generatedAtMillis", snapshot.generatedAtMillis)
        root.put("redactionPolicy", "No emails, UIDs, passwords, tokens, API keys, fingerprints, or customer PII")

        root.put(
            "systemHealth",
            JSONObject()
                .put("appVersionName", snapshot.systemHealth.appVersionName)
                .put("appVersionCode", snapshot.systemHealth.appVersionCode)
                .put("overallSeverity", snapshot.systemHealth.overallSeverity.name)
                .put("heapUsedMb", snapshot.systemHealth.heapUsedMb)
                .put("heapMaxMb", snapshot.systemHealth.heapMaxMb)
                .put("heapUsagePercent", snapshot.systemHealth.heapUsagePercent)
                .put("roomDbSizeKb", snapshot.systemHealth.roomDbSizeKb)
                .put("totalRoomRecords", snapshot.systemHealth.totalRoomRecords)
                .put("customersCount", snapshot.systemHealth.customersCount)
                .put("reportsCount", snapshot.systemHealth.reportsCount)
                .put("invoicesCount", snapshot.systemHealth.invoicesCount)
                .put("equipmentCount", snapshot.systemHealth.equipmentCount)
                .put("workOrdersCount", snapshot.systemHealth.workOrdersCount)
                .put("networkConnected", snapshot.systemHealth.isNetworkConnected)
                .put("networkTransport", snapshot.systemHealth.networkTransportLabel)
                .put("localServerRunning", snapshot.systemHealth.localServerRunning)
                .put("localServerRequestsServed", snapshot.systemHealth.localServerRequestsServed)
                .put(
                    "probes",
                    JSONArray().apply {
                        snapshot.systemHealth.probes.forEach { probe ->
                            put(
                                JSONObject()
                                    .put("id", probe.id)
                                    .put("severity", probe.severity.name)
                                    .put("measuredAtMillis", probe.measuredAtMillis)
                            )
                        }
                    }
                )
        )

        root.put(
            "syncAndConnectivity",
            JSONObject()
                .put("isOnline", snapshot.syncInfo.isOnline)
                .put("isSyncing", snapshot.syncInfo.isSyncing)
                .put("pendingCount", snapshot.syncInfo.pendingCount)
                .put("pendingReportsCount", snapshot.syncInfo.pendingReportsCount)
                .put("pendingReadingsCount", snapshot.syncInfo.pendingReadingsCount)
                .put("pendingPhotosCount", snapshot.syncInfo.pendingPhotosCount)
                .put("pendingStopsCount", snapshot.syncInfo.pendingStopsCount)
                .put("pendingEmailsCount", snapshot.syncInfo.pendingEmailsCount)
                .put("failedOfflineEmailsCount", snapshot.backupDr.failedOfflineEmailsCount)
                .put("dispatchConflictsCount", snapshot.backupDr.dispatchConflictsCount)
                .put("cachedDispatchStopsCount", snapshot.syncInfo.cachedDispatchStopsCount)
                .put("lastSyncTimestamp", snapshot.syncInfo.lastSyncTimestamp)
                .put("localAutoBackupExists", snapshot.backupDr.localAutoBackupExists)
                .put("localAutoBackupSizeKb", snapshot.backupDr.localAutoBackupSizeKb)
                .put("localAutoBackupTimestamp", snapshot.backupDr.localAutoBackupTimestamp)
                .put("localRevision", snapshot.backupDr.localRevision)
                .put("cloudScheduleKind", "COUNT_TELEMETRY_ONLY")
                .put("drReadinessSeverity", snapshot.backupDr.drReadinessSeverity.name)
        )

        root.put(
            "securityPosture",
            JSONObject()
                .put("firebaseSignedIn", snapshot.securityPosture.firebaseSignedIn)
                .put("activeRole", snapshot.securityPosture.activeTenantRole.name)
                .put("biometricLockEnabled", snapshot.securityPosture.biometricLockEnabled)
                .put("hasCustomMasterPin", snapshot.securityPosture.hasCustomMasterPin)
                .put("lanSslEnabled", snapshot.securityPosture.lanSslEnabled)
                .put("lanTokenProtected", snapshot.securityPosture.lanTokenProtected)
                .put("activeTeamCount", snapshot.securityPosture.activeTeamCount)
                .put("pendingInviteCount", snapshot.securityPosture.pendingInviteCount)
                .put("securityScorePercent", snapshot.securityPosture.securityScorePercent)
        )

        root.put(
            "operations",
            JSONObject()
                .put("releaseChannel", snapshot.featureFlags.releaseChannel.name)
                .put("enabledFlagsCount", snapshot.featureFlags.enabledCount())
                .put("totalFlagsCount", PlatformFeatureFlag.entries.size)
                .put("automationEnabledRules", snapshot.automationHealth.enabledRules)
                .put("automationAwaitingApproval", snapshot.automationHealth.awaitingApprovalCount)
                .put("automationFailed", snapshot.automationHealth.failedCount)
                .put("integrationsConnected", snapshot.integrationHealth.connectedCount)
                .put("integrationsAttention", snapshot.integrationHealth.attentionCount)
                .put("aiTodayCalls", snapshot.aiUsage.todayCalls)
                .put("aiDailyCallLimit", snapshot.aiPolicy.dailyCallLimit)
                .put("tenantSubscriptionTier", snapshot.tenantGovernance.subscriptionTier)
                .put("tenantSubscriptionStatus", snapshot.tenantGovernance.subscriptionStatus)
                .put("tenantActiveCustomers", snapshot.tenantGovernance.activeCustomers)
                .put("tenantActiveTechnicians", snapshot.tenantGovernance.activeTechnicians)
        )

        return root.toString(2)
    }

    fun shareSafeDiagnosticReport(context: Context, snapshot: EnterpriseControlCenterSnapshot) {
        val json = buildSafeDiagnosticReportJson(snapshot)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Safe System Diagnostics v${snapshot.systemHealth.appVersionName}")
            putExtra(Intent.EXTRA_TEXT, json)
        }
        val chooser = Intent.createChooser(sendIntent, "Share Safe Diagnostics")
        if (context !is android.app.Activity) {
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }
}
