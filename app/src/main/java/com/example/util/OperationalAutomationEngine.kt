package com.example.util

import android.content.Context
import com.example.data.model.AutomationActionType
import com.example.data.model.AutomationExecutionAttemptEntity
import com.example.data.model.AutomationExecutionEntity
import com.example.data.model.AutomationExecutionHost
import com.example.data.model.AutomationExecutionStatus
import com.example.data.model.AutomationRuleEntity
import com.example.data.model.AutomationTriggerType
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.PoolEquipment
import com.example.data.model.SyncStatus
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class AutomationAuditEntry(
    val timestampMillis: Long,
    val actor: String,
    val event: String,
    val detail: String
)

/**
 * Immutable summary of a single execution attempt preserved inside [AutomationExecutionEntity.attemptHistoryJson]
 * alongside the dedicated Room `automation_execution_attempts` table and Firestore `attempts` subcollection.
 */
data class AutomationAttemptSummary(
    val attemptNumber: Int,
    val claimToken: String,
    val workerId: String,
    val executionHost: String,
    val startedAtMillis: Long,
    val finishedAtMillis: Long,
    val outcomeStatus: String,
    val resultSummary: String = "",
    val errorMessage: String = ""
)

data class AutomationEventContext(
    val triggerType: String,
    val targetEntityId: String,
    val targetEntityName: String,
    val numericMetric: Double = 0.0,
    val severity: String = "",
    val detailSummary: String = "",
    val dayBucket: String = defaultDayBucket()
) {
    companion object {
        fun defaultDayBucket(nowMillis: Long = System.currentTimeMillis()): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMillis))
    }
}

/**
 * Per-tenant configurable schedule preferences for periodic automation scans.
 */
data class AutomationScheduleConfig(
    val tenantId: String,
    val intervalHours: Int = DEFAULT_INTERVAL_HOURS
) {
    companion object {
        const val DEFAULT_INTERVAL_HOURS = 6
        val SUPPORTED_INTERVAL_HOURS: List<Int> = listOf(1, 4, 6, 12, 24)
        private const val PREFS_NAME = "rainbow_automation_schedule"

        fun load(context: Context, tenantId: String): AutomationScheduleConfig {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val saved = prefs.getInt("interval_hours_$tenantId", DEFAULT_INTERVAL_HOURS)
            val safe = if (saved in SUPPORTED_INTERVAL_HOURS) saved else DEFAULT_INTERVAL_HOURS
            return AutomationScheduleConfig(tenantId = tenantId, intervalHours = safe)
        }

        fun save(context: Context, tenantId: String, intervalHours: Int): AutomationScheduleConfig {
            val safe = if (intervalHours in SUPPORTED_INTERVAL_HOURS) intervalHours else DEFAULT_INTERVAL_HOURS
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putInt("interval_hours_$tenantId", safe).apply()
            return AutomationScheduleConfig(tenantId = tenantId, intervalHours = safe)
        }
    }
}

/**
 * Module D — Pure Rule Evaluation & State Transition Contract for Operational Automation.
 *
 * Separation of Concerns:
 * - This engine performs PURE rule evaluation (`evaluateEvent`, `evaluateScheduledScan`) and
 *   pure state-machine transitions. It NEVER performs side-effects or marks actions `SUCCEEDED`
 *   during rule evaluation.
 * - Actual action execution, atomic claim leases, cross-device deduplication, and immutable
 *   attempt logging are orchestrated separately by [AutomationActionExecutor].
 *
 * Hardened State Machine:
 * - `QUEUED`: Non-sensitive rule matched; awaiting atomic execution claim.
 * - `AWAITING_APPROVAL`: Sensitive action matched; blocked until Admin authorization.
 * - `RUNNING`: Executor owns a valid non-expired atomic lease (`claimToken`).
 * - `SUCCEEDED`: Action completed & confirmed success (terminal).
 * - `RETRYING`: Attempt failed with retries remaining; prior attempt preserved in history.
 * - `FAILED`: Retries exhausted or fatal error (terminal).
 * - `CANCELLED`: Cancelled/rejected by Admin (terminal).
 */
object OperationalAutomationEngine {

    private const val ONE_DAY_MS = 24L * 60L * 60L * 1000L
    const val DEFAULT_LEASE_DURATION_MS = 5L * 60L * 1000L // 5 minutes

    /**
     * Sensitive actions cannot auto-execute without explicit Admin role authorization
     * (enforced both locally and server-side via Firestore Rules & Cloud Functions).
     */
    fun isSensitiveAction(actionType: String): Boolean = when (actionType) {
        AutomationActionType.CREATE_INVOICE_DRAFT,
        AutomationActionType.QUEUE_CUSTOMER_NOTIFICATION,
        AutomationActionType.RECOMMEND_PRICE_UPDATE,
        AutomationActionType.CREATE_REPAIR_WORK_ORDER -> true
        else -> false
    }

    fun isNonSensitiveAutoRunnable(execution: AutomationExecutionEntity): Boolean =
        !execution.requiresAuthorization && !isSensitiveAction(execution.actionType)

    fun defaultStarterRules(tenantId: String): List<AutomationRuleEntity> = listOf(
        AutomationRuleEntity(
            id = "auto_rule_qa_exception_$tenantId",
            tenantId = tenantId,
            name = "QA Exception Admin Alert",
            description = "Queues an advisory review alert whenever a completed visit flags a Warning or High QA exception.",
            triggerType = AutomationTriggerType.QA_EXCEPTION_DETECTED,
            conditionJson = """{"minSeverity":"WARNING"}""",
            actionType = AutomationActionType.CREATE_ADMIN_ALERT,
            requiresAdminApproval = false,
            isEnabled = true,
            maxRetries = 3,
            syncStatus = SyncStatus.SYNCED
        ),
        AutomationRuleEntity(
            id = "auto_rule_high_psi_$tenantId",
            tenantId = tenantId,
            name = "High Filter PSI Preventive Work Order",
            description = "Proposes a Filter Clean repair work order when a visit logs filter pressure >= 26 PSI (Admin approval required).",
            triggerType = AutomationTriggerType.SERVICE_REPORT_SAVED,
            conditionJson = """{"minMetric":26.0,"metricLabel":"filterPressurePsi"}""",
            actionType = AutomationActionType.CREATE_REPAIR_WORK_ORDER,
            requiresAdminApproval = true,
            isEnabled = true,
            maxRetries = 3,
            syncStatus = SyncStatus.SYNCED
        ),
        AutomationRuleEntity(
            id = "auto_rule_warranty_expiring_$tenantId",
            tenantId = tenantId,
            name = "Warranty Expiration Inspection Proposal",
            description = "Detects customer equipment warranties expiring within 30 days and proposes a warranty inspection notification (Admin approval required).",
            triggerType = AutomationTriggerType.EQUIPMENT_WARRANTY_EXPIRING,
            conditionJson = """{"maxDaysRemaining":30.0}""",
            actionType = AutomationActionType.QUEUE_CUSTOMER_NOTIFICATION,
            requiresAdminApproval = true,
            isEnabled = true,
            maxRetries = 3,
            syncStatus = SyncStatus.SYNCED
        ),
        AutomationRuleEntity(
            id = "auto_rule_maint_overdue_$tenantId",
            tenantId = tenantId,
            name = "Overdue Equipment Maintenance Proposal",
            description = "Detects overdue preventive maintenance on pool equipment and proposes a linked work order (Admin approval required).",
            triggerType = AutomationTriggerType.EQUIPMENT_MAINTENANCE_DUE,
            conditionJson = """{"minDaysOverdue":0.0}""",
            actionType = AutomationActionType.CREATE_REPAIR_WORK_ORDER,
            requiresAdminApproval = true,
            isEnabled = true,
            maxRetries = 3,
            syncStatus = SyncStatus.SYNCED
        ),
        AutomationRuleEntity(
            id = "auto_rule_invoice_overdue_$tenantId",
            tenantId = tenantId,
            name = "Overdue Invoice Payment Reminder",
            description = "Identifies invoices more than 7 days past due and queues a customer payment reminder for Admin approval.",
            triggerType = AutomationTriggerType.INVOICE_OVERDUE,
            conditionJson = """{"minDaysOverdue":7.0}""",
            actionType = AutomationActionType.QUEUE_CUSTOMER_NOTIFICATION,
            requiresAdminApproval = true,
            isEnabled = true,
            maxRetries = 3,
            syncStatus = SyncStatus.SYNCED
        )
    )

    fun buildIdempotencyKey(
        ruleId: String,
        targetEntityId: String,
        dayBucket: String
    ): String = "${ruleId}__${targetEntityId}__${dayBucket}"

    /**
     * Deterministic cross-device document ID shared identically by Android clients and
     * Cloud Functions (`aex_<sha256_prefix_32>`). Guarantees that concurrent devices or
     * cloud schedulers evaluating the same `(tenantId, idempotencyKey)` always target the
     * exact same Firestore document so atomic create/transaction claims prevent duplicates.
     */
    fun deterministicExecutionId(tenantId: String, idempotencyKey: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$tenantId|$idempotencyKey".toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "aex_${hex.take(32)}"
    }

    fun matchesCondition(rule: AutomationRuleEntity, event: AutomationEventContext): Boolean {
        if (!rule.isEnabled || rule.triggerType != event.triggerType) return false
        val cond = runCatching { JSONObject(rule.conditionJson.ifBlank { "{}" }) }.getOrDefault(JSONObject())

        if (cond.has("minMetric")) {
            val minVal = cond.optDouble("minMetric", Double.MIN_VALUE)
            if (event.numericMetric < minVal) return false
        }
        if (cond.has("maxDaysRemaining")) {
            val maxDays = cond.optDouble("maxDaysRemaining", 30.0)
            if (event.numericMetric > maxDays) return false
        }
        if (cond.has("minDaysOverdue")) {
            val minDays = cond.optDouble("minDaysOverdue", 0.0)
            if (event.numericMetric < minDays) return false
        }
        if (cond.has("minSeverity")) {
            val required = cond.optString("minSeverity", "WARNING")
            val sevRank = mapOf("INFO" to 1, "WARNING" to 2, "HIGH" to 3)
            if ((sevRank[event.severity] ?: 0) < (sevRank[required] ?: 2)) return false
        }
        return true
    }

    /**
     * Pure rule evaluation: produces candidate execution records with deterministic IDs.
     * NEVER executes any side-effect and NEVER outputs `RUNNING` or `SUCCEEDED`.
     * - Sensitive actions -> [AutomationExecutionStatus.AWAITING_APPROVAL]
     * - Non-sensitive actions -> [AutomationExecutionStatus.QUEUED]
     */
    fun evaluateEvent(
        tenantId: String,
        rules: List<AutomationRuleEntity>,
        event: AutomationEventContext,
        existingIdempotencyKeys: Set<String> = emptySet(),
        executionHost: String = AutomationExecutionHost.ANDROID_APP,
        nowMillis: Long = System.currentTimeMillis()
    ): List<AutomationExecutionEntity> {
        val created = mutableListOf<AutomationExecutionEntity>()
        rules.filter { matchesCondition(it, event) }.forEach { rule ->
            val idemKey = buildIdempotencyKey(rule.id, event.targetEntityId, event.dayBucket)
            if (idemKey in existingIdempotencyKeys) return@forEach

            val requiresAuth = rule.requiresAdminApproval || isSensitiveAction(rule.actionType)
            val initialStatus = if (requiresAuth) {
                AutomationExecutionStatus.AWAITING_APPROVAL
            } else {
                AutomationExecutionStatus.QUEUED
            }
            val auditEntries = listOf(
                AutomationAuditEntry(
                    timestampMillis = nowMillis,
                    actor = "RuleEvaluator:$executionHost",
                    event = if (requiresAuth) "EVALUATED_AWAITING_APPROVAL" else "EVALUATED_QUEUED",
                    detail = event.detailSummary.ifBlank { "Rule '${rule.name}' matched ${event.targetEntityName}" }
                )
            )
            created.add(
                AutomationExecutionEntity(
                    id = deterministicExecutionId(tenantId, idemKey),
                    tenantId = tenantId,
                    ruleId = rule.id,
                    ruleName = rule.name,
                    triggerType = rule.triggerType,
                    actionType = rule.actionType,
                    targetEntityId = event.targetEntityId,
                    targetEntityName = event.targetEntityName,
                    idempotencyKey = idemKey,
                    status = initialStatus,
                    requiresAuthorization = requiresAuth,
                    authorizedBy = "",
                    authorizedAtMillis = null,
                    retryCount = 0,
                    maxRetries = rule.maxRetries.coerceIn(1, 5),
                    nextRetryAtMillis = null,
                    auditLogJson = serializeAuditLog(auditEntries),
                    resultSummary = if (requiresAuth) {
                        "Awaiting Admin approval: ${event.detailSummary}"
                    } else {
                        "Queued for atomic execution: ${event.detailSummary}"
                    },
                    createdAtMillis = nowMillis,
                    lastModified = nowMillis,
                    syncStatus = SyncStatus.PENDING_SYNC,
                    claimToken = "",
                    claimedBy = "",
                    claimedAtMillis = null,
                    leaseExpiresAtMillis = null,
                    executionHost = executionHost,
                    attemptHistoryJson = "[]"
                )
            )
        }
        return created
    }

    /**
     * Pure scheduled rule evaluation across real tenant equipment and invoice data.
     * Never executes side-effects during evaluation.
     */
    fun evaluateScheduledScan(
        tenantId: String,
        rules: List<AutomationRuleEntity>,
        customers: List<Customer>,
        equipment: List<PoolEquipment>,
        invoices: List<Invoice>,
        existingIdempotencyKeys: Set<String> = emptySet(),
        executionHost: String = AutomationExecutionHost.ANDROID_WORKMANAGER,
        nowMillis: Long = System.currentTimeMillis()
    ): List<AutomationExecutionEntity> {
        val customerById = customers.associateBy { it.id }
        val dayBucket = AutomationEventContext.defaultDayBucket(nowMillis)
        val generated = mutableListOf<AutomationExecutionEntity>()
        val seenKeys = existingIdempotencyKeys.toMutableSet()

        equipment.forEach { eq ->
            val customerName = customerById[eq.customerId]?.name ?: eq.customerId
            val eqTitle = EquipmentProfileEngine.formatDisplayTitle(eq)

            val warranty = EquipmentProfileEngine.evaluateWarrantyStatus(eq.warrantyExpirationMillis, nowMillis)
            if (warranty.level == WarrantyStatusLevel.EXPIRING_SOON && warranty.daysRemaining != null) {
                val event = AutomationEventContext(
                    triggerType = AutomationTriggerType.EQUIPMENT_WARRANTY_EXPIRING,
                    targetEntityId = eq.id,
                    targetEntityName = "$customerName — $eqTitle",
                    numericMetric = warranty.daysRemaining.toDouble(),
                    detailSummary = "Warranty expires in ${warranty.daysRemaining} days for $eqTitle ($customerName).",
                    dayBucket = dayBucket
                )
                val execs = evaluateEvent(tenantId, rules, event, seenKeys, executionHost, nowMillis)
                execs.forEach { seenKeys.add(it.idempotencyKey) }
                generated.addAll(execs)
            }

            val maintDue = EquipmentProfileEngine.parseMaintenanceHistory(eq.maintenanceHistoryJson)
                .mapNotNull { it.nextDueDateMillis }
                .minOrNull()
            if (maintDue != null && maintDue <= nowMillis) {
                val daysOverdue = ((nowMillis - maintDue) / ONE_DAY_MS).toDouble()
                val event = AutomationEventContext(
                    triggerType = AutomationTriggerType.EQUIPMENT_MAINTENANCE_DUE,
                    targetEntityId = eq.id,
                    targetEntityName = "$customerName — $eqTitle",
                    numericMetric = daysOverdue,
                    detailSummary = "Preventive maintenance overdue by ${daysOverdue.toInt()} day(s) on $eqTitle ($customerName).",
                    dayBucket = dayBucket
                )
                val execs = evaluateEvent(tenantId, rules, event, seenKeys, executionHost, nowMillis)
                execs.forEach { seenKeys.add(it.idempotencyKey) }
                generated.addAll(execs)
            }
        }

        invoices.filter {
            val st = it.status.trim().uppercase(Locale.US)
            st == "PENDING" || st == "OVERDUE" || st == "UNPAID"
        }.forEach { inv ->
            if (inv.dueDate < nowMillis) {
                val daysOverdue = ((nowMillis - inv.dueDate) / ONE_DAY_MS).toDouble()
                val event = AutomationEventContext(
                    triggerType = AutomationTriggerType.INVOICE_OVERDUE,
                    targetEntityId = inv.id,
                    targetEntityName = inv.customerName,
                    numericMetric = daysOverdue,
                    detailSummary = String.format(
                        Locale.US,
                        "Invoice %s ($%.2f) for %s is %d days past due.",
                        inv.id.takeLast(8),
                        inv.amount,
                        inv.customerName,
                        daysOverdue.toInt()
                    ),
                    dayBucket = dayBucket
                )
                val execs = evaluateEvent(tenantId, rules, event, seenKeys, executionHost, nowMillis)
                execs.forEach { seenKeys.add(it.idempotencyKey) }
                generated.addAll(execs)
            }
        }

        return generated
    }

    /**
     * Explicit state transition: acquire an atomic claim lease and enter [AutomationExecutionStatus.RUNNING].
     *
     * Guardrails:
     * - Rejects terminal states (`SUCCEEDED`, `FAILED`, `CANCELLED`).
     * - Rejects active non-expired `RUNNING` leases owned by another worker.
     * - Rejects sensitive / approval-gated executions unless [isAdminAuthorization] is true.
     */
    fun beginRunningWithLease(
        execution: AutomationExecutionEntity,
        workerId: String,
        executionHost: String = AutomationExecutionHost.ANDROID_APP,
        claimToken: String = "clm_${UUID.randomUUID().toString().replace("-", "").take(16)}",
        leaseDurationMs: Long = DEFAULT_LEASE_DURATION_MS,
        isAdminAuthorization: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): AutomationExecutionEntity {
        val normalized = AutomationExecutionStatus.normalize(execution.status)
        require(!AutomationExecutionStatus.isTerminal(normalized)) {
            "Execution '${execution.id}' is already in terminal state '$normalized' and cannot run again."
        }
        if (normalized == AutomationExecutionStatus.RUNNING) {
            val leaseExp = execution.leaseExpiresAtMillis ?: Long.MAX_VALUE
            require(leaseExp <= nowMillis) {
                "Execution '${execution.id}' already has an active lease held by '${execution.claimedBy}' until $leaseExp."
            }
        }
        val sensitive = execution.requiresAuthorization || isSensitiveAction(execution.actionType)
        if (sensitive && !isAdminAuthorization) {
            throw SecurityException(
                "Sensitive action '${execution.actionType}' requires verified Admin authorization before execution."
            )
        }
        val safeWorker = workerId.ifBlank { if (isAdminAuthorization) "Administrator" else "AutomationWorker" }
        val leaseExpiresAt = nowMillis + leaseDurationMs.coerceIn(15_000L, 30L * 60L * 1000L)
        val attemptNum = execution.retryCount + 1
        val logs = parseAuditLog(execution.auditLogJson) + AutomationAuditEntry(
            timestampMillis = nowMillis,
            actor = safeWorker,
            event = if (isAdminAuthorization) "ADMIN_AUTHORIZED_AND_RUNNING" else "LEASE_CLAIMED_RUNNING",
            detail = "Attempt #$attemptNum claimed by $safeWorker on $executionHost (token=${claimToken.take(10)})"
        )
        return execution.copy(
            status = AutomationExecutionStatus.RUNNING,
            claimToken = claimToken,
            claimedBy = safeWorker,
            claimedAtMillis = nowMillis,
            leaseExpiresAtMillis = leaseExpiresAt,
            executionHost = executionHost,
            authorizedBy = if (isAdminAuthorization) safeWorker else execution.authorizedBy.ifBlank { "SYSTEM_NON_SENSITIVE" },
            authorizedAtMillis = if (isAdminAuthorization) nowMillis else execution.authorizedAtMillis ?: nowMillis,
            auditLogJson = serializeAuditLog(logs),
            resultSummary = "Running attempt #$attemptNum on $executionHost...",
            lastModified = nowMillis,
            syncStatus = SyncStatus.PENDING_SYNC
        )
    }

    /**
     * Builds the immutable attempt record written at the start of each execution attempt.
     */
    fun buildAttemptStartRecord(
        runningExecution: AutomationExecutionEntity,
        attemptNumber: Int = runningExecution.retryCount + 1,
        nowMillis: Long = System.currentTimeMillis()
    ): AutomationExecutionAttemptEntity {
        require(AutomationExecutionStatus.normalize(runningExecution.status) == AutomationExecutionStatus.RUNNING) {
            "Attempt record can only be started for a RUNNING execution."
        }
        require(runningExecution.claimToken.isNotBlank()) {
            "RUNNING execution must hold a non-empty claimToken."
        }
        return AutomationExecutionAttemptEntity(
            id = "${runningExecution.id}_att_$attemptNumber",
            tenantId = runningExecution.tenantId,
            executionId = runningExecution.id,
            idempotencyKey = runningExecution.idempotencyKey,
            attemptNumber = attemptNumber,
            claimToken = runningExecution.claimToken,
            workerId = runningExecution.claimedBy.ifBlank { "AutomationWorker" },
            executionHost = runningExecution.executionHost,
            startedAtMillis = runningExecution.claimedAtMillis ?: nowMillis,
            finishedAtMillis = null,
            outcomeStatus = AutomationExecutionStatus.RUNNING,
            resultSummary = "",
            errorMessage = "",
            syncStatus = SyncStatus.PENDING_SYNC
        )
    }

    /**
     * Explicit state transition: confirm underlying action succeeded and mark [AutomationExecutionStatus.SUCCEEDED].
     * Strictly requires the execution to be `RUNNING` with a matching `claimToken`.
     * Preserves all prior attempt records and appends the winning attempt to `attemptHistoryJson`.
     */
    fun markSucceeded(
        runningExecution: AutomationExecutionEntity,
        claimToken: String,
        actor: String,
        resultSummary: String,
        nowMillis: Long = System.currentTimeMillis()
    ): AutomationExecutionEntity {
        require(AutomationExecutionStatus.normalize(runningExecution.status) == AutomationExecutionStatus.RUNNING) {
            "Execution must be RUNNING with confirmed action completion before marking SUCCEEDED (current: '${runningExecution.status}')."
        }
        require(claimToken.isNotBlank() && runningExecution.claimToken == claimToken) {
            "Claim token mismatch — refusing to finalize execution without active lease ownership."
        }
        val safeActor = actor.ifBlank { runningExecution.claimedBy.ifBlank { "AutomationWorker" } }
        val attemptNum = runningExecution.retryCount + 1
        val preservedHistory = parseAttemptHistory(runningExecution.attemptHistoryJson) + AutomationAttemptSummary(
            attemptNumber = attemptNum,
            claimToken = claimToken,
            workerId = safeActor,
            executionHost = runningExecution.executionHost,
            startedAtMillis = runningExecution.claimedAtMillis ?: nowMillis,
            finishedAtMillis = nowMillis,
            outcomeStatus = AutomationExecutionStatus.SUCCEEDED,
            resultSummary = resultSummary
        )
        val logs = parseAuditLog(runningExecution.auditLogJson) + AutomationAuditEntry(
            timestampMillis = nowMillis,
            actor = safeActor,
            event = "ACTION_SUCCEEDED",
            detail = resultSummary
        )
        return runningExecution.copy(
            status = AutomationExecutionStatus.SUCCEEDED,
            claimToken = "",
            leaseExpiresAtMillis = null,
            nextRetryAtMillis = null,
            auditLogJson = serializeAuditLog(logs),
            attemptHistoryJson = serializeAttemptHistory(preservedHistory),
            resultSummary = resultSummary,
            lastModified = nowMillis,
            syncStatus = SyncStatus.PENDING_SYNC
        )
    }

    /**
     * Preserves the failed attempt in `attemptHistoryJson` and transitions to [AutomationExecutionStatus.RETRYING]
     * (bounded exponential backoff: 5m -> 15m -> 60m) or terminal [AutomationExecutionStatus.FAILED].
     */
    fun scheduleRetryOrFail(
        execution: AutomationExecutionEntity,
        errorMessage: String,
        actor: String = execution.claimedBy.ifBlank { "AutomationEngine" },
        nowMillis: Long = System.currentTimeMillis()
    ): AutomationExecutionEntity {
        val nextRetryCount = execution.retryCount + 1
        val exhausted = nextRetryCount >= execution.maxRetries
        val backoffMinutes = when (nextRetryCount) {
            1 -> 5L
            2 -> 15L
            else -> 60L
        }
        val nextRetryAt = if (exhausted) null else nowMillis + backoffMinutes * 60_000L
        val nextStatus = if (exhausted) {
            AutomationExecutionStatus.FAILED
        } else {
            AutomationExecutionStatus.RETRYING
        }
        val preservedHistory = parseAttemptHistory(execution.attemptHistoryJson) + AutomationAttemptSummary(
            attemptNumber = nextRetryCount,
            claimToken = execution.claimToken.ifBlank { "unclaimed" },
            workerId = actor,
            executionHost = execution.executionHost,
            startedAtMillis = execution.claimedAtMillis ?: nowMillis,
            finishedAtMillis = nowMillis,
            outcomeStatus = nextStatus,
            errorMessage = errorMessage
        )
        val logs = parseAuditLog(execution.auditLogJson) + AutomationAuditEntry(
            timestampMillis = nowMillis,
            actor = actor,
            event = if (exhausted) "ATTEMPT_FAILED_PERMANENT" else "ATTEMPT_FAILED_RETRYING",
            detail = "Attempt $nextRetryCount/${execution.maxRetries} failed: $errorMessage"
        )
        return execution.copy(
            status = nextStatus,
            claimToken = "",
            leaseExpiresAtMillis = null,
            retryCount = nextRetryCount,
            nextRetryAtMillis = nextRetryAt,
            auditLogJson = serializeAuditLog(logs),
            attemptHistoryJson = serializeAttemptHistory(preservedHistory),
            resultSummary = if (exhausted) {
                "Failed permanently after $nextRetryCount attempt(s): $errorMessage"
            } else {
                "Retrying (#$nextRetryCount/${execution.maxRetries}) in ${backoffMinutes}m: $errorMessage"
            },
            lastModified = nowMillis,
            syncStatus = SyncStatus.PENDING_SYNC
        )
    }

    /**
     * Explicit state transition: cancel/reject a non-terminal execution to [AutomationExecutionStatus.CANCELLED].
     */
    fun markCancelled(
        execution: AutomationExecutionEntity,
        actor: String,
        reason: String,
        isAdminActor: Boolean = true,
        nowMillis: Long = System.currentTimeMillis()
    ): AutomationExecutionEntity {
        val normalized = AutomationExecutionStatus.normalize(execution.status)
        require(!AutomationExecutionStatus.isTerminal(normalized)) {
            "Cannot cancel execution already in terminal state '$normalized'."
        }
        val sensitive = execution.requiresAuthorization || isSensitiveAction(execution.actionType)
        if (sensitive && !isAdminActor) {
            throw SecurityException("Admin authorization is required to cancel sensitive automation '${execution.id}'.")
        }
        val safeActor = actor.ifBlank { "Administrator" }
        val safeReason = reason.ifBlank { "Cancelled by administrator" }
        val logs = parseAuditLog(execution.auditLogJson) + AutomationAuditEntry(
            timestampMillis = nowMillis,
            actor = safeActor,
            event = "EXECUTION_CANCELLED",
            detail = safeReason
        )
        return execution.copy(
            status = AutomationExecutionStatus.CANCELLED,
            claimToken = "",
            leaseExpiresAtMillis = null,
            nextRetryAtMillis = null,
            authorizedBy = safeActor,
            authorizedAtMillis = nowMillis,
            auditLogJson = serializeAuditLog(logs),
            resultSummary = "Cancelled: $safeReason",
            lastModified = nowMillis,
            syncStatus = SyncStatus.PENDING_SYNC
        )
    }

    /**
     * Backward-compatible helper for callers/tests driving a sensitive execution through
     * `beginRunningWithLease` -> `markSucceeded` after an action has been confirmed.
     */
    fun markAuthorizedAndExecuted(
        execution: AutomationExecutionEntity,
        adminActor: String,
        resultSummary: String,
        nowMillis: Long = System.currentTimeMillis()
    ): AutomationExecutionEntity {
        val safeAdmin = adminActor.ifBlank { "Administrator" }
        val running = if (AutomationExecutionStatus.normalize(execution.status) == AutomationExecutionStatus.RUNNING && execution.claimToken.isNotBlank()) {
            execution
        } else {
            beginRunningWithLease(
                execution = execution,
                workerId = safeAdmin,
                executionHost = AutomationExecutionHost.ANDROID_APP,
                isAdminAuthorization = true,
                nowMillis = nowMillis
            )
        }
        return markSucceeded(
            runningExecution = running,
            claimToken = running.claimToken,
            actor = safeAdmin,
            resultSummary = resultSummary,
            nowMillis = nowMillis
        )
    }

    fun markRejected(
        execution: AutomationExecutionEntity,
        adminActor: String,
        reason: String,
        nowMillis: Long = System.currentTimeMillis()
    ): AutomationExecutionEntity = markCancelled(
        execution = execution,
        actor = adminActor,
        reason = reason,
        isAdminActor = true,
        nowMillis = nowMillis
    )

    fun serializeAuditLog(entries: List<AutomationAuditEntry>): String {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("timestampMillis", e.timestampMillis)
                    put("actor", e.actor)
                    put("event", e.event)
                    put("detail", e.detail)
                }
            )
        }
        return arr.toString()
    }

    fun parseAuditLog(json: String): List<AutomationAuditEntry> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        AutomationAuditEntry(
                            timestampMillis = obj.optLong("timestampMillis", 0L),
                            actor = obj.optString("actor", ""),
                            event = obj.optString("event", ""),
                            detail = obj.optString("detail", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun serializeAttemptHistory(attempts: List<AutomationAttemptSummary>): String {
        val arr = JSONArray()
        attempts.forEach { a ->
            arr.put(
                JSONObject().apply {
                    put("attemptNumber", a.attemptNumber)
                    put("claimToken", a.claimToken)
                    put("workerId", a.workerId)
                    put("executionHost", a.executionHost)
                    put("startedAtMillis", a.startedAtMillis)
                    put("finishedAtMillis", a.finishedAtMillis)
                    put("outcomeStatus", a.outcomeStatus)
                    put("resultSummary", a.resultSummary)
                    put("errorMessage", a.errorMessage)
                }
            )
        }
        return arr.toString()
    }

    fun parseAttemptHistory(json: String): List<AutomationAttemptSummary> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        AutomationAttemptSummary(
                            attemptNumber = o.optInt("attemptNumber", i + 1),
                            claimToken = o.optString("claimToken", ""),
                            workerId = o.optString("workerId", ""),
                            executionHost = o.optString("executionHost", AutomationExecutionHost.ANDROID_APP),
                            startedAtMillis = o.optLong("startedAtMillis", 0L),
                            finishedAtMillis = o.optLong("finishedAtMillis", 0L),
                            outcomeStatus = o.optString("outcomeStatus", ""),
                            resultSummary = o.optString("resultSummary", ""),
                            errorMessage = o.optString("errorMessage", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
