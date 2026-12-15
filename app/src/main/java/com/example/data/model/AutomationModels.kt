package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object AutomationTriggerType {
    const val SERVICE_REPORT_SAVED = "SERVICE_REPORT_SAVED"
    const val QA_EXCEPTION_DETECTED = "QA_EXCEPTION_DETECTED"
    const val EQUIPMENT_WARRANTY_EXPIRING = "EQUIPMENT_WARRANTY_EXPIRING"
    const val EQUIPMENT_MAINTENANCE_DUE = "EQUIPMENT_MAINTENANCE_DUE"
    const val INVOICE_OVERDUE = "INVOICE_OVERDUE"
    const val ESTIMATE_APPROVED = "ESTIMATE_APPROVED"
    const val DAILY_SCHEDULED_SCAN = "DAILY_SCHEDULED_SCAN"
}

object AutomationActionType {
    const val CREATE_ADMIN_ALERT = "CREATE_ADMIN_ALERT"
    const val CREATE_QA_REVIEW = "CREATE_QA_REVIEW"
    const val CREATE_REPAIR_WORK_ORDER = "CREATE_REPAIR_WORK_ORDER"
    const val QUEUE_CUSTOMER_NOTIFICATION = "QUEUE_CUSTOMER_NOTIFICATION"
    const val CREATE_INVOICE_DRAFT = "CREATE_INVOICE_DRAFT"
    const val RECOMMEND_PRICE_UPDATE = "RECOMMEND_PRICE_UPDATE"
}

/**
 * Hardened explicit execution lifecycle states.
 *
 * Canonical states:
 * - [QUEUED]: Non-sensitive rule matched; awaiting atomic execution claim.
 * - [AWAITING_APPROVAL]: Sensitive action matched; blocked until Admin authorization.
 * - [RUNNING]: Executor holds a valid non-expired atomic lease (`claimToken`) and is executing.
 * - [SUCCEEDED]: Underlying action succeeded and confirmed completion (terminal).
 * - [RETRYING]: Attempt failed; preserved in attempt history and scheduled for backoff retry.
 * - [FAILED]: Retries exhausted or non-retryable fatal error (terminal).
 * - [CANCELLED]: Cancelled or rejected by Admin (terminal).
 */
object AutomationExecutionStatus {
    const val QUEUED = "QUEUED"
    const val AWAITING_APPROVAL = "AWAITING_APPROVAL"
    const val RUNNING = "RUNNING"
    const val SUCCEEDED = "SUCCEEDED"
    const val RETRYING = "RETRYING"
    const val FAILED = "FAILED"
    const val CANCELLED = "CANCELLED"

    // Legacy status aliases preserved for backward compatibility with pre-hardening persisted rows
    const val PENDING_APPROVAL = "PENDING_APPROVAL"
    const val CLAIMED = "CLAIMED"
    const val EXECUTED = "EXECUTED"
    const val FAILED_RETRY_SCHEDULED = "FAILED_RETRY_SCHEDULED"
    const val FAILED_PERMANENT = "FAILED_PERMANENT"
    const val REJECTED = "REJECTED"

    fun normalize(raw: String): String = when (raw.trim().uppercase()) {
        QUEUED -> QUEUED
        AWAITING_APPROVAL, PENDING_APPROVAL -> AWAITING_APPROVAL
        RUNNING, CLAIMED -> RUNNING
        SUCCEEDED, EXECUTED -> SUCCEEDED
        RETRYING, FAILED_RETRY_SCHEDULED -> RETRYING
        FAILED, FAILED_PERMANENT -> FAILED
        CANCELLED, REJECTED -> CANCELLED
        else -> raw
    }

    fun isTerminal(status: String): Boolean = when (normalize(status)) {
        SUCCEEDED, FAILED, CANCELLED -> true
        else -> false
    }

    fun isAwaitingApproval(status: String): Boolean = normalize(status) == AWAITING_APPROVAL

    fun isRetryable(status: String): Boolean = normalize(status) == RETRYING

    fun isSucceeded(status: String): Boolean = normalize(status) == SUCCEEDED

    fun displayLabel(status: String): String = when (normalize(status)) {
        QUEUED -> "QUEUED"
        AWAITING_APPROVAL -> "AWAITING APPROVAL"
        RUNNING -> "RUNNING"
        SUCCEEDED -> "SUCCEEDED"
        RETRYING -> "RETRYING"
        FAILED -> "FAILED"
        CANCELLED -> "CANCELLED"
        else -> status.replace("_", " ")
    }
}

object AutomationExecutionHost {
    const val ANDROID_WORKMANAGER = "ANDROID_WORKMANAGER"
    const val ANDROID_APP = "ANDROID_APP"
    const val CLOUD_FUNCTION = "CLOUD_FUNCTION"
}

/**
 * Module D — Reusable Trigger-Condition-Action automation rule persisted in Room and synced per tenant.
 */
@Entity(
    tableName = "automation_rules",
    indices = [
        Index(value = ["tenantId"], name = "index_automation_rules_tenantId"),
        Index(value = ["tenantId", "triggerType", "isEnabled"], name = "index_automation_rules_tenant_trigger"),
        Index(value = ["tenantId", "syncStatus"], name = "index_automation_rules_tenant_syncStatus")
    ]
)
data class AutomationRuleEntity(
    @PrimaryKey val id: String,
    val tenantId: String = "tenant_rainbow_pools",
    val name: String,
    val description: String = "",
    val triggerType: String,
    val conditionJson: String = "{}",
    val actionType: String,
    val requiresAdminApproval: Boolean = true,
    val isEnabled: Boolean = true,
    val maxRetries: Int = 3,
    val lastTriggeredAtMillis: Long? = null,
    val syncStatus: SyncStatus = SyncStatus.PENDING_SYNC,
    val lastModified: Long = System.currentTimeMillis()
)

/**
 * Module D — Durable execution record with deterministic cross-device idempotency key,
 * atomic claim lease metadata (`claimToken`, `claimedBy`, `leaseExpiresAtMillis`),
 * server-enforced authorization gate, exponential-backoff retry scheduling,
 * preserved attempt history, and structured audit trail.
 */
@Entity(
    tableName = "automation_executions",
    indices = [
        Index(value = ["tenantId"], name = "index_automation_executions_tenantId"),
        Index(value = ["tenantId", "idempotencyKey"], name = "index_automation_executions_tenant_idempotency", unique = true),
        Index(value = ["tenantId", "status", "createdAtMillis"], name = "index_automation_executions_tenant_status_time"),
        Index(value = ["tenantId", "syncStatus"], name = "index_automation_executions_tenant_syncStatus")
    ]
)
data class AutomationExecutionEntity(
    @PrimaryKey val id: String,
    val tenantId: String = "tenant_rainbow_pools",
    val ruleId: String,
    val ruleName: String,
    val triggerType: String,
    val actionType: String,
    val targetEntityId: String = "",
    val targetEntityName: String = "",
    val idempotencyKey: String,
    val status: String = AutomationExecutionStatus.AWAITING_APPROVAL,
    val requiresAuthorization: Boolean = true,
    val authorizedBy: String = "",
    val authorizedAtMillis: Long? = null,
    val retryCount: Int = 0,
    val maxRetries: Int = 3,
    val nextRetryAtMillis: Long? = null,
    val auditLogJson: String = "[]",
    val resultSummary: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val lastModified: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.PENDING_SYNC,
    val claimToken: String = "",
    val claimedBy: String = "",
    val claimedAtMillis: Long? = null,
    val leaseExpiresAtMillis: Long? = null,
    val executionHost: String = AutomationExecutionHost.ANDROID_APP,
    val attemptHistoryJson: String = "[]"
)

/**
 * Immutable per-attempt history record persisted in Room and mirrored to Firestore
 * `automation_executions/{id}/attempts/{attemptNumber}` so retries NEVER overwrite
 * previous execution attempt timestamps, claim tokens, workers, errors, or summaries.
 */
@Entity(
    tableName = "automation_execution_attempts",
    indices = [
        Index(value = ["tenantId", "executionId", "attemptNumber"], name = "index_automation_attempts_unique", unique = true),
        Index(value = ["tenantId", "executionId"], name = "index_automation_attempts_exec"),
        Index(value = ["tenantId", "syncStatus"], name = "index_automation_attempts_sync")
    ]
)
data class AutomationExecutionAttemptEntity(
    @PrimaryKey val id: String,
    val tenantId: String,
    val executionId: String,
    val idempotencyKey: String,
    val attemptNumber: Int,
    val claimToken: String,
    val workerId: String,
    val executionHost: String = AutomationExecutionHost.ANDROID_APP,
    val startedAtMillis: Long,
    val finishedAtMillis: Long? = null,
    val outcomeStatus: String = AutomationExecutionStatus.RUNNING,
    val resultSummary: String = "",
    val errorMessage: String = "",
    val syncStatus: SyncStatus = SyncStatus.PENDING_SYNC
)
