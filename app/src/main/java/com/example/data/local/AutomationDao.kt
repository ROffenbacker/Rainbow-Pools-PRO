package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.AutomationExecutionAttemptEntity
import com.example.data.model.AutomationExecutionEntity
import com.example.data.model.AutomationExecutionStatus
import com.example.data.model.AutomationRuleEntity
import com.example.data.model.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface AutomationDao {

    @Query("SELECT * FROM automation_rules WHERE tenantId = :tenantId ORDER BY name ASC")
    fun getRulesForTenant(tenantId: String): Flow<List<AutomationRuleEntity>>

    @Query("SELECT * FROM automation_rules WHERE tenantId = :tenantId ORDER BY name ASC")
    suspend fun getRulesForTenantDirect(tenantId: String): List<AutomationRuleEntity>

    @Query("SELECT * FROM automation_rules WHERE tenantId = :tenantId AND syncStatus = :status")
    suspend fun getPendingSyncRules(tenantId: String, status: SyncStatus = SyncStatus.PENDING_SYNC): List<AutomationRuleEntity>

    @Query("SELECT COUNT(*) FROM automation_rules WHERE tenantId = :tenantId AND syncStatus = :status")
    suspend fun countPendingSyncRules(tenantId: String, status: SyncStatus = SyncStatus.PENDING_SYNC): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRule(rule: AutomationRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRules(rules: List<AutomationRuleEntity>)

    @Query("DELETE FROM automation_rules WHERE tenantId = :tenantId AND id = :id")
    suspend fun deleteRule(tenantId: String, id: String)

    @Query("SELECT * FROM automation_executions WHERE tenantId = :tenantId ORDER BY createdAtMillis DESC LIMIT :limit")
    fun getExecutionsForTenant(tenantId: String, limit: Int = 200): Flow<List<AutomationExecutionEntity>>

    @Query("SELECT * FROM automation_executions WHERE tenantId = :tenantId ORDER BY createdAtMillis DESC LIMIT :limit")
    suspend fun getExecutionsForTenantDirect(tenantId: String, limit: Int = 200): List<AutomationExecutionEntity>

    @Query("SELECT * FROM automation_executions WHERE tenantId = :tenantId AND idempotencyKey = :key LIMIT 1")
    suspend fun getExecutionByIdempotencyKey(tenantId: String, key: String): AutomationExecutionEntity?

    /**
     * Authoritative full-table existence check by unique `(tenantId, idempotencyKey)` index.
     */
    @Query("SELECT EXISTS(SELECT 1 FROM automation_executions WHERE tenantId = :tenantId AND idempotencyKey = :key)")
    suspend fun hasExecutionForIdempotencyKey(tenantId: String, key: String): Boolean

    @Query("SELECT idempotencyKey FROM automation_executions WHERE tenantId = :tenantId AND idempotencyKey IN (:keys)")
    suspend fun getExistingIdempotencyKeysForKeys(tenantId: String, keys: List<String>): List<String>

    @Query("SELECT * FROM automation_executions WHERE tenantId = :tenantId AND id = :id LIMIT 1")
    suspend fun getExecutionById(tenantId: String, id: String): AutomationExecutionEntity?

    @Query("SELECT * FROM automation_executions WHERE tenantId = :tenantId AND status IN (:statuses) ORDER BY createdAtMillis ASC LIMIT :limit")
    suspend fun getExecutionsByStatuses(
        tenantId: String,
        statuses: List<String>,
        limit: Int = 50
    ): List<AutomationExecutionEntity>

    @Query("SELECT * FROM automation_executions WHERE tenantId = :tenantId AND status = :status ORDER BY createdAtMillis ASC LIMIT :limit")
    suspend fun getExecutionsByStatus(
        tenantId: String,
        status: String,
        limit: Int = 50
    ): List<AutomationExecutionEntity>

    /**
     * Finds executions eligible for retry (RETRYING / legacy FAILED_RETRY_SCHEDULED whose backoff
     * elapsed) OR orphaned RUNNING executions whose claim lease has expired.
     */
    @Query(
        """
        SELECT * FROM automation_executions
        WHERE tenantId = :tenantId
          AND (
            (status IN ('RETRYING', 'FAILED_RETRY_SCHEDULED') AND (nextRetryAtMillis IS NULL OR nextRetryAtMillis <= :nowMillis))
            OR (status = 'RUNNING' AND leaseExpiresAtMillis IS NOT NULL AND leaseExpiresAtMillis <= :nowMillis)
          )
        ORDER BY createdAtMillis ASC
        LIMIT :limit
        """
    )
    suspend fun getDueRetryOrExpiredLeaseExecutions(
        tenantId: String,
        nowMillis: Long,
        limit: Int = 50
    ): List<AutomationExecutionEntity>

    @Query("SELECT * FROM automation_executions WHERE tenantId = :tenantId AND status IN ('RETRYING', 'FAILED_RETRY_SCHEDULED') AND nextRetryAtMillis IS NOT NULL AND nextRetryAtMillis <= :nowMillis")
    suspend fun getRetryableExecutions(
        tenantId: String,
        nowMillis: Long
    ): List<AutomationExecutionEntity>

    @Query("SELECT * FROM automation_executions WHERE tenantId = :tenantId AND syncStatus = :status")
    suspend fun getPendingSyncExecutions(tenantId: String, status: SyncStatus = SyncStatus.PENDING_SYNC): List<AutomationExecutionEntity>

    @Query("SELECT COUNT(*) FROM automation_executions WHERE tenantId = :tenantId AND syncStatus = :status")
    suspend fun countPendingSyncExecutions(tenantId: String, status: SyncStatus = SyncStatus.PENDING_SYNC): Int

    /**
     * Authoritative atomic idempotent insertion backed by the unique `(tenantId, idempotencyKey)` index.
     * Returns rowId >= 0 if atomically created, or -1L if already present anywhere in history.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun tryClaimExecution(execution: AutomationExecutionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun tryClaimExecutions(executions: List<AutomationExecutionEntity>): List<Long>

    /**
     * Atomically acquires an execution lease and transitions the record to `RUNNING`.
     * Succeeds ONLY if the row is in one of [allowedSourceStatuses] (or is an expired `RUNNING` lease),
     * preventing duplicate execution across concurrent workers or retries.
     */
    @Query(
        """
        UPDATE automation_executions
        SET status = 'RUNNING',
            claimToken = :claimToken,
            claimedBy = :claimedBy,
            claimedAtMillis = :claimedAtMillis,
            leaseExpiresAtMillis = :leaseExpiresAtMillis,
            executionHost = :executionHost,
            authorizedBy = :authorizedBy,
            authorizedAtMillis = :authorizedAtMillis,
            auditLogJson = :auditLogJson,
            resultSummary = :resultSummary,
            lastModified = :lastModified,
            syncStatus = :syncStatus
        WHERE tenantId = :tenantId
          AND id = :id
          AND (
            status IN (:allowedSourceStatuses)
            OR (status = 'RUNNING' AND leaseExpiresAtMillis IS NOT NULL AND leaseExpiresAtMillis <= :claimedAtMillis)
          )
        """
    )
    suspend fun tryAcquireExecutionLease(
        tenantId: String,
        id: String,
        allowedSourceStatuses: List<String>,
        claimToken: String,
        claimedBy: String,
        claimedAtMillis: Long,
        leaseExpiresAtMillis: Long,
        executionHost: String,
        authorizedBy: String,
        authorizedAtMillis: Long?,
        auditLogJson: String,
        resultSummary: String,
        lastModified: Long,
        syncStatus: SyncStatus = SyncStatus.PENDING_SYNC
    ): Int

    /**
     * Atomically finalizes a `RUNNING` execution ONLY if the caller still owns [expectedClaimToken].
     * Prevents a stalled worker whose lease expired from clobbering a newer worker's outcome.
     */
    @Query(
        """
        UPDATE automation_executions
        SET status = :newStatus,
            claimToken = '',
            leaseExpiresAtMillis = NULL,
            retryCount = :retryCount,
            nextRetryAtMillis = :nextRetryAtMillis,
            auditLogJson = :auditLogJson,
            attemptHistoryJson = :attemptHistoryJson,
            resultSummary = :resultSummary,
            lastModified = :lastModified,
            syncStatus = :syncStatus
        WHERE tenantId = :tenantId
          AND id = :id
          AND status = 'RUNNING'
          AND claimToken = :expectedClaimToken
        """
    )
    suspend fun finalizeWithClaimToken(
        tenantId: String,
        id: String,
        expectedClaimToken: String,
        newStatus: String,
        retryCount: Int,
        nextRetryAtMillis: Long?,
        auditLogJson: String,
        attemptHistoryJson: String,
        resultSummary: String,
        lastModified: Long,
        syncStatus: SyncStatus = SyncStatus.PENDING_SYNC
    ): Int

    /**
     * Atomically cancels a non-terminal execution (`QUEUED`, `AWAITING_APPROVAL`, `RETRYING`).
     */
    @Query(
        """
        UPDATE automation_executions
        SET status = 'CANCELLED',
            claimToken = '',
            leaseExpiresAtMillis = NULL,
            nextRetryAtMillis = NULL,
            authorizedBy = :authorizedBy,
            authorizedAtMillis = :authorizedAtMillis,
            auditLogJson = :auditLogJson,
            resultSummary = :resultSummary,
            lastModified = :lastModified,
            syncStatus = :syncStatus
        WHERE tenantId = :tenantId
          AND id = :id
          AND status IN ('QUEUED', 'AWAITING_APPROVAL', 'PENDING_APPROVAL', 'RETRYING', 'FAILED_RETRY_SCHEDULED')
        """
    )
    suspend fun atomicCancelExecution(
        tenantId: String,
        id: String,
        authorizedBy: String,
        authorizedAtMillis: Long,
        auditLogJson: String,
        resultSummary: String,
        lastModified: Long,
        syncStatus: SyncStatus = SyncStatus.PENDING_SYNC
    ): Int

    /**
     * Compare-and-swap status update for explicit state transitions.
     */
    @Query(
        """
        UPDATE automation_executions
        SET status = :newStatus,
            authorizedBy = :authorizedBy,
            authorizedAtMillis = :authorizedAtMillis,
            auditLogJson = :auditLogJson,
            resultSummary = :resultSummary,
            lastModified = :lastModified,
            syncStatus = :syncStatus
        WHERE tenantId = :tenantId AND id = :id AND status = :expectedStatus
        """
    )
    suspend fun compareAndSwapStatus(
        tenantId: String,
        id: String,
        expectedStatus: String,
        newStatus: String,
        authorizedBy: String,
        authorizedAtMillis: Long?,
        auditLogJson: String,
        resultSummary: String,
        lastModified: Long,
        syncStatus: SyncStatus = SyncStatus.PENDING_SYNC
    ): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExecution(execution: AutomationExecutionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExecutions(executions: List<AutomationExecutionEntity>)

    // ---- Immutable Execution Attempt History (preserved across all retries) ----

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAttemptImmutable(attempt: AutomationExecutionAttemptEntity): Long

    @Query(
        """
        UPDATE automation_execution_attempts
        SET finishedAtMillis = :finishedAtMillis,
            outcomeStatus = :outcomeStatus,
            resultSummary = :resultSummary,
            errorMessage = :errorMessage,
            syncStatus = :syncStatus
        WHERE tenantId = :tenantId
          AND id = :attemptId
          AND outcomeStatus = 'RUNNING'
        """
    )
    suspend fun finalizeAttemptOutcome(
        tenantId: String,
        attemptId: String,
        finishedAtMillis: Long,
        outcomeStatus: String,
        resultSummary: String,
        errorMessage: String,
        syncStatus: SyncStatus = SyncStatus.PENDING_SYNC
    ): Int

    @Query("SELECT * FROM automation_execution_attempts WHERE tenantId = :tenantId AND executionId = :executionId ORDER BY attemptNumber ASC")
    suspend fun getAttemptsForExecution(tenantId: String, executionId: String): List<AutomationExecutionAttemptEntity>

    @Query("SELECT * FROM automation_execution_attempts WHERE tenantId = :tenantId AND executionId = :executionId ORDER BY attemptNumber ASC")
    fun observeAttemptsForExecution(tenantId: String, executionId: String): Flow<List<AutomationExecutionAttemptEntity>>

    @Query("SELECT * FROM automation_execution_attempts WHERE tenantId = :tenantId ORDER BY startedAtMillis DESC LIMIT :limit")
    suspend fun getRecentAttemptsForTenant(tenantId: String, limit: Int = 200): List<AutomationExecutionAttemptEntity>
}
