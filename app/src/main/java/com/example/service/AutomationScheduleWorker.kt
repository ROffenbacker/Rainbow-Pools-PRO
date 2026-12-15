package com.example.service

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.PoolDatabase
import com.example.data.model.AutomationActionType
import com.example.data.model.AutomationExecutionHost
import com.example.data.model.AutomationExecutionStatus
import com.example.util.AutomationActionExecutor
import com.example.util.AutomationExecutionOutcome
import com.example.util.AutomationScheduleConfig
import com.example.util.FeatureFlagRegistry
import com.example.util.OperationalAutomationEngine
import com.example.util.PlatformFeatureFlag
import com.example.util.TenantContextManager
import java.util.concurrent.TimeUnit

/**
 * Module D — Per-tenant Android WorkManager fallback scheduler & executor.
 *
 * Strictly separates:
 * - Phase 1 (Rule Evaluation): pure evaluation via [OperationalAutomationEngine.evaluateScheduledScan]
 *   producing `QUEUED` (non-sensitive) or `AWAITING_APPROVAL` (sensitive) records with deterministic
 *   cross-device SHA-256 IDs (`aex_<sha256>`).
 * - Phase 2 (Action Execution): atomic lease acquisition, immutable attempt history logging,
 *   and confirmed completion via [AutomationActionExecutor].
 *
 * Trusted cloud scheduling independent of Android device availability is implemented in
 * `functions/src/index.ts` (`scheduledTenantAutomationScan`, `onServiceReportAutomationTrigger`,
 * `authorizeAndExecuteSensitiveAutomation`) sharing the exact same deterministic IDs, lease
 * fields, Firestore rules, and immutable `attempts` subcollection contract.
 */
class AutomationScheduleWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val tenantManager = TenantContextManager(applicationContext)
            val requestedTenant = inputData.getString(INPUT_TENANT_ID)
                ?.takeIf { it.isNotBlank() }
                ?: tenantManager.activeTenantId.value

            val authorizedTenantIds = tenantManager.availableMemberships.value
                .filter { it.isActiveMembership() }
                .map { TenantContextManager.sanitizeTenantId(it.tenantId) }
                .toSet()

            if (authorizedTenantIds.isNotEmpty() && requestedTenant !in authorizedTenantIds) {
                Log.w(TAG, "Skipping automation scan for unauthorized tenant '$requestedTenant'")
                return Result.success()
            }

            FeatureFlagRegistry.loadForTenant(applicationContext, requestedTenant)
            if (!FeatureFlagRegistry.isEnabled(PlatformFeatureFlag.MODULE_D_OPERATIONAL_AUTOMATION)) {
                return Result.success()
            }

            val db = PoolDatabase.getInstance(applicationContext)
            val automationDao = db.automationDao()
            var rules = automationDao.getRulesForTenantDirect(requestedTenant)
            if (rules.isEmpty()) {
                rules = OperationalAutomationEngine.defaultStarterRules(requestedTenant)
                automationDao.insertRules(rules)
            }

            val customers = db.customerDao().getAllCustomersDirectForTenant(requestedTenant)
            val equipment = db.poolEquipmentDao().getAllEquipmentDirect().filter { it.tenantId == requestedTenant }
            val invoices = db.invoiceDao().getAllInvoicesDirectForTenant(requestedTenant)

            val executor = AutomationActionExecutor(automationDao = automationDao)

            // Phase 1: Pure rule evaluation + authoritative atomic idempotent enqueue
            val candidates = OperationalAutomationEngine.evaluateScheduledScan(
                tenantId = requestedTenant,
                rules = rules,
                customers = customers,
                equipment = equipment,
                invoices = invoices,
                existingIdempotencyKeys = emptySet(),
                executionHost = AutomationExecutionHost.ANDROID_WORKMANAGER
            )
            val newlyEnqueued = executor.enqueueEvaluatedCandidates(candidates)

            // Phase 2: Execute due non-sensitive QUEUED, RETRYING, or expired-lease items via atomic claim lease
            val nowMillis = System.currentTimeMillis()
            val queued = automationDao.getExecutionsByStatus(
                tenantId = requestedTenant,
                status = AutomationExecutionStatus.QUEUED,
                limit = 50
            )
            val dueRetriesOrExpired = automationDao.getDueRetryOrExpiredLeaseExecutions(
                tenantId = requestedTenant,
                nowMillis = nowMillis,
                limit = 50
            )

            var succeededCount = 0
            (queued + dueRetriesOrExpired)
                .distinctBy { it.id }
                .filter { OperationalAutomationEngine.isNonSensitiveAutoRunnable(it) }
                .forEach { target ->
                    val outcome = executor.execute(
                        execution = target,
                        workerId = "WorkManager:$requestedTenant",
                        executionHost = AutomationExecutionHost.ANDROID_WORKMANAGER,
                        isAdminAuthorized = false,
                        nowMillis = System.currentTimeMillis()
                    ) { claimedExec ->
                        when (claimedExec.actionType) {
                            AutomationActionType.CREATE_ADMIN_ALERT -> {
                                "Confirmed advisory Admin alert recorded for ${claimedExec.targetEntityName}"
                            }
                            AutomationActionType.CREATE_QA_REVIEW -> {
                                "Confirmed QA review follow-up queued for ${claimedExec.targetEntityName}"
                            }
                            else -> throw IllegalStateException(
                                "Sensitive action '${claimedExec.actionType}' requires verified Admin authorization."
                            )
                        }
                    }
                    if (outcome is AutomationExecutionOutcome.Succeeded) {
                        succeededCount++
                    }
                }

            if (newlyEnqueued.isNotEmpty() || succeededCount > 0) {
                Log.d(
                    TAG,
                    "Tenant '$requestedTenant': enqueued ${newlyEnqueued.size} candidate(s), confirmed $succeededCount non-sensitive execution(s)"
                )
            }
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Scheduled automation scan failed: ${e.message}", e)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "AutomationScheduleWorker"
        const val INPUT_TENANT_ID = "automation_tenant_id"
        private const val LEGACY_WORK_NAME = "pool_crm_daily_automation_scan"

        fun uniquePeriodicWorkName(tenantId: String): String =
            "pool_crm_automation_scan_${TenantContextManager.sanitizeTenantId(tenantId)}"

        fun uniqueEventWorkName(tenantId: String): String =
            "pool_crm_automation_event_${TenantContextManager.sanitizeTenantId(tenantId)}"

        fun scheduleForAllAuthorizedTenants(context: Context) {
            val appCtx = context.applicationContext
            val memberships = TenantContextManager(appCtx).availableMemberships.value
                .filter { it.isActiveMembership() }
                .map { TenantContextManager.sanitizeTenantId(it.tenantId) }
                .distinct()
            val targetTenants = if (memberships.isEmpty()) {
                listOf(TenantContextManager(appCtx).currentTenantId())
            } else {
                memberships
            }
            runCatching {
                WorkManager.getInstance(appCtx).cancelUniqueWork(LEGACY_WORK_NAME)
            }
            targetTenants.forEach { tid ->
                val config = AutomationScheduleConfig.load(appCtx, tid)
                scheduleForTenant(
                    context = appCtx,
                    tenantId = tid,
                    intervalHours = config.intervalHours,
                    replaceExisting = false
                )
            }
        }

        fun scheduleForTenant(
            context: Context,
            tenantId: String,
            intervalHours: Int,
            replaceExisting: Boolean = true
        ) {
            val safeTenantId = TenantContextManager.sanitizeTenantId(tenantId)
            val safeHours = intervalHours.coerceIn(1, 24).toLong()
            runCatching {
                val request = PeriodicWorkRequestBuilder<AutomationScheduleWorker>(
                    safeHours, TimeUnit.HOURS
                )
                    .setInputData(
                        Data.Builder()
                            .putString(INPUT_TENANT_ID, safeTenantId)
                            .build()
                    )
                    .setConstraints(
                        Constraints.Builder()
                            .setRequiresBatteryNotLow(true)
                            .build()
                    )
                    .build()
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    uniquePeriodicWorkName(safeTenantId),
                    if (replaceExisting) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            }.onFailure {
                Log.w(TAG, "WorkManager unavailable for $safeTenantId: ${it.message}")
            }
        }

        fun enqueueEventDrivenRun(context: Context, tenantId: String) {
            val safeTenantId = TenantContextManager.sanitizeTenantId(tenantId)
            runCatching {
                val request = OneTimeWorkRequestBuilder<AutomationScheduleWorker>()
                    .setInputData(
                        Data.Builder()
                            .putString(INPUT_TENANT_ID, safeTenantId)
                            .build()
                    )
                    .build()
                WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                    uniqueEventWorkName(safeTenantId),
                    ExistingWorkPolicy.REPLACE,
                    request
                )
            }.onFailure {
                Log.w(TAG, "Event-driven WorkManager dispatch unavailable for $safeTenantId: ${it.message}")
            }
        }

        fun schedulePeriodicScan(context: Context) {
            scheduleForAllAuthorizedTenants(context)
        }
    }
}
