package com.example.util

import com.example.data.local.AutomationDao
import com.example.data.model.AutomationExecutionAttemptEntity
import com.example.data.model.AutomationExecutionEntity
import com.example.data.model.AutomationExecutionHost
import com.example.data.model.AutomationExecutionStatus
import com.example.data.model.SyncStatus

sealed class AutomationExecutionOutcome {
    data class Succeeded(
        val execution: AutomationExecutionEntity,
        val attempt: AutomationExecutionAttemptEntity
    ) : AutomationExecutionOutcome()

    data class RetryScheduled(
        val execution: AutomationExecutionEntity,
        val attempt: AutomationExecutionAttemptEntity,
        val errorMessage: String
    ) : AutomationExecutionOutcome()

    data class FailedPermanent(
        val execution: AutomationExecutionEntity,
        val attempt: AutomationExecutionAttemptEntity,
        val errorMessage: String
    ) : AutomationExecutionOutcome()

    data class SkippedAlreadyClaimedOrFinal(
        val reason: String,
        val currentExecution: AutomationExecutionEntity?
    ) : AutomationExecutionOutcome()

    data class RejectedUnauthorized(
        val reason: String
    ) : AutomationExecutionOutcome()
}

/**
 * Module D — Dedicated Action Execution Coordinator separated strictly from Rule Evaluation.
 *
 * Guarantees:
 * 1. Atomic Claim Lease: acquires both optional cross-device Firestore lease and local Room
 *    compare-and-swap lease (`claimToken` + `leaseExpiresAtMillis`) before invoking any side-effect.
 * 2. Confirmed Completion Only: NEVER marks an execution `SUCCEEDED` until [actionHandler]
 *    returns without error AND the caller still holds the winning `claimToken`.
 * 3. Preserved Attempt History: writes an immutable row to `automation_execution_attempts` for
 *    every attempt and appends a permanent entry to `attemptHistoryJson` so retries never
 *    overwrite previous failure/success history.
 * 4. Authorization Enforcement: blocks sensitive actions unless `isAdminAuthorized == true`
 *    (backed server-side by Firestore Security Rules and Cloud Functions).
 */
class AutomationActionExecutor(
    private val automationDao: AutomationDao,
    private val distributedClaimAcquirer: (suspend (AutomationExecutionEntity) -> Boolean)? = null,
    private val onExecutionPersisted: (suspend (AutomationExecutionEntity, AutomationExecutionAttemptEntity?) -> Unit)? = null
) {

    /**
     * Atomically registers newly evaluated rule candidates using deterministic cross-device IDs
     * and Room's unique `(tenantId, idempotencyKey)` index. Returns only newly created records.
     */
    suspend fun enqueueEvaluatedCandidates(
        candidates: List<AutomationExecutionEntity>,
        distributedCreateGate: (suspend (AutomationExecutionEntity) -> Boolean)? = null
    ): List<AutomationExecutionEntity> {
        if (candidates.isEmpty()) return emptyList()
        val created = mutableListOf<AutomationExecutionEntity>()
        for (candidate in candidates) {
            val normalizedStatus = AutomationExecutionStatus.normalize(candidate.status)
            require(
                normalizedStatus == AutomationExecutionStatus.QUEUED ||
                    normalizedStatus == AutomationExecutionStatus.AWAITING_APPROVAL
            ) {
                "Rule evaluation candidate must start in QUEUED or AWAITING_APPROVAL, never '$normalizedStatus'."
            }
            val rowId = automationDao.tryClaimExecution(candidate)
            if (rowId < 0L) {
                // Already exists locally (durable idempotency across entire table)
                continue
            }
            if (distributedCreateGate != null) {
                val wonDistributedCreate = distributedCreateGate(candidate)
                if (!wonDistributedCreate) {
                    // Another device already created this exact deterministic execution ID in cloud
                    continue
                }
            }
            created.add(candidate)
        }
        return created
    }

    /**
     * Executes a single claimed automation with durable atomic leasing, immutable attempt logging,
     * confirmed completion, and retry history preservation.
     */
    suspend fun execute(
        execution: AutomationExecutionEntity,
        workerId: String,
        executionHost: String = AutomationExecutionHost.ANDROID_APP,
        isAdminAuthorized: Boolean = false,
        nowMillis: Long = System.currentTimeMillis(),
        actionHandler: suspend (AutomationExecutionEntity) -> String
    ): AutomationExecutionOutcome {
        val current = automationDao.getExecutionById(execution.tenantId, execution.id) ?: execution
        val normalized = AutomationExecutionStatus.normalize(current.status)
        if (AutomationExecutionStatus.isTerminal(normalized)) {
            return AutomationExecutionOutcome.SkippedAlreadyClaimedOrFinal(
                reason = "Execution is already in terminal state '$normalized'.",
                currentExecution = current
            )
        }

        val sensitive = current.requiresAuthorization || OperationalAutomationEngine.isSensitiveAction(current.actionType)
        if (sensitive && !isAdminAuthorized) {
            return AutomationExecutionOutcome.RejectedUnauthorized(
                "Sensitive action '${current.actionType}' requires verified Admin authorization."
            )
        }

        // Compute candidate RUNNING state with a unique claimToken + lease
        val runningCandidate = runCatching {
            OperationalAutomationEngine.beginRunningWithLease(
                execution = current,
                workerId = workerId,
                executionHost = executionHost,
                isAdminAuthorization = isAdminAuthorized,
                nowMillis = nowMillis
            )
        }.getOrElse { err ->
            return AutomationExecutionOutcome.SkippedAlreadyClaimedOrFinal(
                reason = err.localizedMessage ?: "Execution cannot be claimed right now.",
                currentExecution = current
            )
        }

        // 1. Acquire distributed cross-device Firestore claim lease first (if online/wired)
        if (distributedClaimAcquirer != null) {
            val wonDistributedLease = distributedClaimAcquirer.invoke(runningCandidate)
            if (!wonDistributedLease) {
                return AutomationExecutionOutcome.SkippedAlreadyClaimedOrFinal(
                    reason = "Another device or cloud worker already claimed or completed '${current.id}'.",
                    currentExecution = automationDao.getExecutionById(current.tenantId, current.id)
                )
            }
        }

        // 2. Acquire local Room atomic lease (protects against concurrent WorkManager + UI threads)
        val allowedSources = if (isAdminAuthorized) {
            listOf(
                AutomationExecutionStatus.QUEUED,
                AutomationExecutionStatus.AWAITING_APPROVAL,
                AutomationExecutionStatus.PENDING_APPROVAL,
                AutomationExecutionStatus.RETRYING,
                AutomationExecutionStatus.FAILED_RETRY_SCHEDULED
            )
        } else {
            listOf(
                AutomationExecutionStatus.QUEUED,
                AutomationExecutionStatus.RETRYING,
                AutomationExecutionStatus.FAILED_RETRY_SCHEDULED
            )
        }
        val claimedRows = automationDao.tryAcquireExecutionLease(
            tenantId = runningCandidate.tenantId,
            id = runningCandidate.id,
            allowedSourceStatuses = allowedSources,
            claimToken = runningCandidate.claimToken,
            claimedBy = runningCandidate.claimedBy,
            claimedAtMillis = runningCandidate.claimedAtMillis ?: nowMillis,
            leaseExpiresAtMillis = runningCandidate.leaseExpiresAtMillis
                ?: (nowMillis + OperationalAutomationEngine.DEFAULT_LEASE_DURATION_MS),
            executionHost = runningCandidate.executionHost,
            authorizedBy = runningCandidate.authorizedBy,
            authorizedAtMillis = runningCandidate.authorizedAtMillis,
            auditLogJson = runningCandidate.auditLogJson,
            resultSummary = runningCandidate.resultSummary,
            lastModified = runningCandidate.lastModified,
            syncStatus = SyncStatus.PENDING_SYNC
        )
        if (claimedRows == 0) {
            return AutomationExecutionOutcome.SkippedAlreadyClaimedOrFinal(
                reason = "Local atomic claim lost race — another executor already claimed '${current.id}'.",
                currentExecution = automationDao.getExecutionById(current.tenantId, current.id)
            )
        }

        // 3. Insert immutable attempt record BEFORE running the side-effect (retry history preserved!)
        val priorAttemptsCount = automationDao.getAttemptsForExecution(current.tenantId, current.id).size
        val attemptNumber = maxOf(current.retryCount + 1, priorAttemptsCount + 1)
        val attemptStart = OperationalAutomationEngine.buildAttemptStartRecord(
            runningExecution = runningCandidate,
            attemptNumber = attemptNumber,
            nowMillis = nowMillis
        )
        automationDao.insertAttemptImmutable(attemptStart)

        // 4. Execute actual underlying action — status remains RUNNING until actionHandler succeeds
        val actionResult = runCatching { actionHandler(runningCandidate) }
        val finishedAt = maxOf(System.currentTimeMillis(), nowMillis + 1L)

        return actionResult.fold(
            onSuccess = { confirmedSummary ->
                val succeededExec = OperationalAutomationEngine.markSucceeded(
                    runningExecution = runningCandidate,
                    claimToken = runningCandidate.claimToken,
                    actor = runningCandidate.claimedBy,
                    resultSummary = confirmedSummary,
                    nowMillis = finishedAt
                )
                val updated = automationDao.finalizeWithClaimToken(
                    tenantId = succeededExec.tenantId,
                    id = succeededExec.id,
                    expectedClaimToken = runningCandidate.claimToken,
                    newStatus = succeededExec.status,
                    retryCount = succeededExec.retryCount,
                    nextRetryAtMillis = null,
                    auditLogJson = succeededExec.auditLogJson,
                    attemptHistoryJson = succeededExec.attemptHistoryJson,
                    resultSummary = succeededExec.resultSummary,
                    lastModified = succeededExec.lastModified,
                    syncStatus = SyncStatus.PENDING_SYNC
                )
                if (updated == 0) {
                    return AutomationExecutionOutcome.SkippedAlreadyClaimedOrFinal(
                        reason = "Claim lease expired before finalization.",
                        currentExecution = automationDao.getExecutionById(current.tenantId, current.id)
                    )
                }
                val finalizedAttempt = attemptStart.copy(
                    finishedAtMillis = finishedAt,
                    outcomeStatus = AutomationExecutionStatus.SUCCEEDED,
                    resultSummary = confirmedSummary
                )
                automationDao.finalizeAttemptOutcome(
                    tenantId = finalizedAttempt.tenantId,
                    attemptId = finalizedAttempt.id,
                    finishedAtMillis = finishedAt,
                    outcomeStatus = AutomationExecutionStatus.SUCCEEDED,
                    resultSummary = confirmedSummary,
                    errorMessage = "",
                    syncStatus = SyncStatus.PENDING_SYNC
                )
                onExecutionPersisted?.invoke(succeededExec, finalizedAttempt)
                AutomationExecutionOutcome.Succeeded(succeededExec, finalizedAttempt)
            },
            onFailure = { err ->
                val errorMsg = err.localizedMessage?.ifBlank { err.javaClass.simpleName }
                    ?: "Action execution error"
                val failedOrRetrying = OperationalAutomationEngine.scheduleRetryOrFail(
                    execution = runningCandidate,
                    errorMessage = errorMsg,
                    actor = runningCandidate.claimedBy,
                    nowMillis = finishedAt
                )
                val updated = automationDao.finalizeWithClaimToken(
                    tenantId = failedOrRetrying.tenantId,
                    id = failedOrRetrying.id,
                    expectedClaimToken = runningCandidate.claimToken,
                    newStatus = failedOrRetrying.status,
                    retryCount = failedOrRetrying.retryCount,
                    nextRetryAtMillis = failedOrRetrying.nextRetryAtMillis,
                    auditLogJson = failedOrRetrying.auditLogJson,
                    attemptHistoryJson = failedOrRetrying.attemptHistoryJson,
                    resultSummary = failedOrRetrying.resultSummary,
                    lastModified = failedOrRetrying.lastModified,
                    syncStatus = SyncStatus.PENDING_SYNC
                )
                if (updated == 0) {
                    return AutomationExecutionOutcome.SkippedAlreadyClaimedOrFinal(
                        reason = "Claim lease expired before failure finalization.",
                        currentExecution = automationDao.getExecutionById(current.tenantId, current.id)
                    )
                }
                val finalizedAttempt = attemptStart.copy(
                    finishedAtMillis = finishedAt,
                    outcomeStatus = failedOrRetrying.status,
                    errorMessage = errorMsg
                )
                automationDao.finalizeAttemptOutcome(
                    tenantId = finalizedAttempt.tenantId,
                    attemptId = finalizedAttempt.id,
                    finishedAtMillis = finishedAt,
                    outcomeStatus = failedOrRetrying.status,
                    resultSummary = "",
                    errorMessage = errorMsg,
                    syncStatus = SyncStatus.PENDING_SYNC
                )
                onExecutionPersisted?.invoke(failedOrRetrying, finalizedAttempt)
                if (failedOrRetrying.status == AutomationExecutionStatus.FAILED) {
                    AutomationExecutionOutcome.FailedPermanent(failedOrRetrying, finalizedAttempt, errorMsg)
                } else {
                    AutomationExecutionOutcome.RetryScheduled(failedOrRetrying, finalizedAttempt, errorMsg)
                }
            }
        )
    }

    /**
     * Atomically cancels a non-terminal execution (`QUEUED`, `AWAITING_APPROVAL`, `RETRYING`).
     */
    suspend fun cancel(
        execution: AutomationExecutionEntity,
        actor: String,
        reason: String,
        isAdminActor: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<AutomationExecutionEntity> {
        val current = automationDao.getExecutionById(execution.tenantId, execution.id) ?: execution
        val cancelled = runCatching {
            OperationalAutomationEngine.markCancelled(
                execution = current,
                actor = actor,
                reason = reason,
                isAdminActor = isAdminActor,
                nowMillis = nowMillis
            )
        }.getOrElse { return Result.failure(it) }

        val updated = automationDao.atomicCancelExecution(
            tenantId = cancelled.tenantId,
            id = cancelled.id,
            authorizedBy = cancelled.authorizedBy,
            authorizedAtMillis = cancelled.authorizedAtMillis ?: nowMillis,
            auditLogJson = cancelled.auditLogJson,
            resultSummary = cancelled.resultSummary,
            lastModified = cancelled.lastModified,
            syncStatus = SyncStatus.PENDING_SYNC
        )
        if (updated == 0) {
            return Result.failure(IllegalStateException("Execution is already running or finalized and could not be cancelled."))
        }
        onExecutionPersisted?.invoke(cancelled, null)
        return Result.success(cancelled)
    }
}
