package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PoolDatabase
import com.example.data.model.AutomationActionType
import com.example.data.model.AutomationExecutionAttemptEntity
import com.example.data.model.AutomationExecutionEntity
import com.example.data.model.AutomationExecutionHost
import com.example.data.model.AutomationExecutionStatus
import com.example.data.model.AutomationRuleEntity
import com.example.data.model.AutomationTriggerType
import com.example.data.model.ChemicalEntity
import com.example.data.model.Customer
import com.example.data.model.EquipmentCategory
import com.example.data.model.Invoice
import com.example.data.model.PoolEquipment
import com.example.data.model.ServiceQaReviewEntity
import com.example.data.model.ServiceReport
import com.example.data.model.SyncStatus
import com.example.data.model.TenantConstants
import com.example.data.repository.PoolRepository
import com.example.util.AiCumulativeCounters
import com.example.util.AiGatewayPolicyConfig
import com.example.util.AiGatewayRequest
import com.example.util.AiProvider
import com.example.util.AiProviderResult
import com.example.util.AiTaskType
import com.example.util.AutomationActionExecutor
import com.example.util.AutomationEventContext
import com.example.util.AutomationExecutionOutcome
import com.example.util.BackupManager
import com.example.util.BusinessIntelligenceEngine
import com.example.util.CentralAiGateway
import com.example.util.CustomerProfitabilityEngine
import com.example.util.ExecutiveFinancialConfig
import com.example.util.FeatureFlagRegistry
import com.example.util.FinancialDataProvenance
import com.example.util.LaborBurdenConfig
import com.example.util.LocalWebAdminServer
import com.example.util.OperationalAutomationEngine
import com.example.util.PlatformFeatureFlag
import com.example.util.ServiceFrequency
import com.example.util.ServiceReportDeduplicator
import com.example.util.SyncTimestampPolicy
import com.example.util.VisitChemicalRecordStatus
import com.google.firebase.ai.type.Schema
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Priority 5 — Production Verification Automated Regression Suite.
 *
 * Verifies real production engines, DAOs, repositories, sync conflict rules,
 * concurrency controls, tenant isolation, and Room migrations across all 9
 * Priority 5 production readiness pillars without fabricating data or mocking out core logic.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProductionVerificationPriority5Test {

    private lateinit var context: Context
    private lateinit var db: PoolDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        (context as? PoolApplication)?.repository?.close()
        clearAllTestState()
        db = Room.inMemoryDatabaseBuilder(context, PoolDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        CentralAiGateway.resetUsageForTesting()
        FeatureFlagRegistry.setFlag(
            context,
            TenantConstants.FOUNDING_TENANT_ID,
            PlatformFeatureFlag.MODULE_E_CENTRAL_AI_GATEWAY,
            true
        )
    }

    @After
    fun tearDown() {
        CentralAiGateway.resetUsageForTesting()
        db.close()
        clearAllTestState()
    }

    private fun clearAllTestState() {
        File(context.filesDir, "crm_auto_backup.json").delete()
        listOf(
            "rainbow_central_ai_gateway",
            "rainbow_automation_schedule",
            "rainbow_business_intelligence_prefs",
            "tenant_context_prefs",
            "tenant_routing_prefs",
            "sync_tombstones",
            "pool_sync_tombstones",
            "offline_field_dispatch_cache",
            "company_settings"
        ).forEach { prefsName ->
            context.getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit().clear().commit()
        }
        context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("initial_seed_completed", true)
            .commit()
    }

    private fun fakeAiProvider(
        providerId: String = "p5_test_provider",
        latencyMs: Long = 0L,
        inputTokens: Int = 100,
        outputTokens: Int = 50,
        callCounter: AtomicInteger = AtomicInteger(0)
    ): AiProvider = object : AiProvider {
        override val providerId: String = providerId
        override val displayName: String = "Priority 5 Verification Provider"
        override val usesServerSideAuthOnly: Boolean = true
        override val supportedModels: Set<String> = setOf(
            CentralAiGateway.MODEL_GEMINI_4_HYDROGEN,
            CentralAiGateway.MODEL_GEMINI_35_FLASH_LITE,
            CentralAiGateway.MODEL_GEMINI_38_FLASH
        )

        override suspend fun generate(
            modelName: String,
            promptText: String,
            imageBitmap: Bitmap?,
            responseSchema: Schema?,
            maxOutputTokens: Int
        ): AiProviderResult {
            val n = callCounter.incrementAndGet()
            if (latencyMs > 0L) delay(latencyMs)
            return AiProviderResult(
                text = "Verified response #$n",
                inputTokens = inputTokens,
                outputTokens = outputTokens,
                totalTokens = inputTokens + outputTokens
            )
        }
    }

    // =========================================================================
    // 1. AI Quota Accounting After Log Truncation (Including Cold Restart)
    // =========================================================================

    @Test
    fun regression1_aiQuotaAccountingSurvivesLogTruncationAndColdRestart() = runBlocking {
        val tenantId = "tenant_p5_truncation"
        val calls = AtomicInteger(0)
        val provider = fakeAiProvider(providerId = "p5_trunc_provider", callCounter = calls)
        CentralAiGateway.registerProvider(provider)
        CentralAiGateway.initialize(context, tenantId)
        CentralAiGateway.updatePolicy(
            context = context,
            updated = AiGatewayPolicyConfig(
                tenantId = tenantId,
                activeProviderId = provider.providerId,
                dailyCallLimit = 55,
                monthlySpendLimitUsd = 25.0
            ),
            triggerCloudSync = false
        )

        val now = System.currentTimeMillis()
        var succeeded = 0
        var blocked = 0
        for (i in 1..65) {
            val res = CentralAiGateway.execute(
                request = AiGatewayRequest(AiTaskType.GENERAL_CHAT, "Status check #$i"),
                providerOverride = provider,
                nowMillis = now
            )
            if (res.isSuccess) succeeded++ else blocked++
        }

        assertEquals("Exactly 55 calls must succeed before daily cap trips", 55, succeeded)
        assertEquals("Calls 56..65 must be blocked", 10, blocked)
        assertEquals("Provider call count must equal daily cap", 55, calls.get())
        assertEquals(
            "Recent activity log must remain truncated at 40 entries",
            CentralAiGateway.MAX_STORED_LOGS,
            CentralAiGateway.storedRecentLogCountForTesting()
        )
        assertEquals(55, CentralAiGateway.usageSummary.value.todayCalls)
        assertEquals(55, CentralAiGateway.usageSummary.value.monthCalls)
        assertTrue(CentralAiGateway.usageSummary.value.isDailyQuotaReached)

        // Simulate full cold app restart: wipe in-memory state and reload strictly from SharedPreferences
        CentralAiGateway.resetUsageForTesting()
        CentralAiGateway.initialize(context, tenantId)

        val reloadedSummary = CentralAiGateway.usageSummary.value
        assertEquals(
            "Reloaded todayCalls after log truncation must remain 55 (never 40)",
            55,
            reloadedSummary.todayCalls
        )
        assertEquals("Reloaded monthCalls must remain 55", 55, reloadedSummary.monthCalls)
        assertEquals(
            "Persisted recent log stays bounded at 40",
            CentralAiGateway.MAX_STORED_LOGS,
            CentralAiGateway.storedRecentLogCountForTesting()
        )

        val postRestartAttempt = CentralAiGateway.execute(
            request = AiGatewayRequest(AiTaskType.GENERAL_CHAT, "Post-restart call #56"),
            providerOverride = provider,
            nowMillis = System.currentTimeMillis()
        )
        assertTrue("Post-restart request #56 must remain blocked by cumulative counter", postRestartAttempt.isFailure)
        assertEquals("Provider must not be called after restart cap check", 55, calls.get())
    }

    // =========================================================================
    // 2. Concurrent AI Requests (Daily Cap, Monthly Spend Cap, Cancellation)
    // =========================================================================

    @Test
    fun regression2_concurrentAiRequestsEnforceDailyCapMonthlyBudgetAndReleaseOnCancellation() = runBlocking {
        // 2A. 30 concurrent requests against dailyCallLimit = 10 -> strictly <= 10 execute
        val dailyCalls = AtomicInteger(0)
        val slowProvider = fakeAiProvider(
            providerId = "p5_concurrent_daily",
            latencyMs = 40L,
            callCounter = dailyCalls
        )
        CentralAiGateway.resetUsageForTesting(
            AiGatewayPolicyConfig(
                tenantId = TenantConstants.FOUNDING_TENANT_ID,
                activeProviderId = slowProvider.providerId,
                dailyCallLimit = 10,
                monthlySpendLimitUsd = 50.0
            )
        )

        val now = System.currentTimeMillis()
        val dailyResults = coroutineScope {
            (1..30).map { idx ->
                async(Dispatchers.Default) {
                    CentralAiGateway.execute(
                        request = AiGatewayRequest(AiTaskType.GENERAL_CHAT, "Concurrent req #$idx"),
                        providerOverride = slowProvider,
                        nowMillis = now
                    )
                }
            }.awaitAll()
        }

        assertEquals("Exactly 10 concurrent requests must succeed", 10, dailyResults.count { it.isSuccess })
        assertEquals("Exactly 20 concurrent requests must be rejected", 20, dailyResults.count { it.isFailure })
        assertEquals("Provider must never be invoked more than dailyCallLimit under concurrency", 10, dailyCalls.get())
        assertEquals(10, CentralAiGateway.usageSummary.value.todayCalls)
        assertEquals("Zero in-flight reservations may leak after completion", 0, CentralAiGateway.inFlightReservationCountForTesting())

        // 2B. Concurrent requests near monthly spend ceiling ($0.99 spent of $1.00 cap; task est $0.0045)
        val budgetCalls = AtomicInteger(0)
        val budgetProvider = fakeAiProvider(
            providerId = "p5_concurrent_budget",
            latencyMs = 35L,
            inputTokens = 1000,
            outputTokens = 1000,
            callCounter = budgetCalls
        )
        CentralAiGateway.registerProvider(budgetProvider)
        CentralAiGateway.initialize(context, "tenant_p5_budget")
        CentralAiGateway.mergeCloudPolicyAndUsage(
            context = context,
            tenantId = "tenant_p5_budget",
            policyData = mapOf(
                "activeProviderId" to budgetProvider.providerId,
                "dailyCallLimit" to 200,
                "monthlySpendLimitUsd" to 1.0
            ),
            usageData = mapOf(
                "dayKey" to AiCumulativeCounters.currentDayKey(now),
                "monthKey" to AiCumulativeCounters.currentMonthKey(now),
                "todayCalls" to 10,
                "monthCalls" to 100,
                "monthSpendUsd" to 0.992
            ),
            nowMillis = now
        )

        val budgetResults = coroutineScope {
            (1..20).map { idx ->
                async(Dispatchers.Default) {
                    CentralAiGateway.execute(
                        request = AiGatewayRequest(AiTaskType.EQUIPMENT_DATA_PLATE, "Concurrent plate #$idx"),
                        providerOverride = budgetProvider,
                        nowMillis = now
                    )
                }
            }.awaitAll()
        }

        val budgetSucceeded = budgetResults.count { it.isSuccess }
        val budgetBlocked = budgetResults.count { it.isFailure }
        assertTrue(
            "Concurrent monthly budget reservations must cap burst to <= 2 calls (got $budgetSucceeded)",
            budgetSucceeded in 1..2
        )
        assertEquals(20 - budgetSucceeded, budgetBlocked)
        assertEquals(budgetSucceeded, budgetCalls.get())
        assertEquals(0, CentralAiGateway.inFlightReservationCountForTesting())

        // 2C. Cancelled in-flight coroutines MUST release reserved quota slots cleanly
        val cancelCalls = AtomicInteger(0)
        val cancellableProvider = fakeAiProvider(
            providerId = "p5_cancel_provider",
            latencyMs = 5_000L,
            callCounter = cancelCalls
        )
        CentralAiGateway.resetUsageForTesting(
            AiGatewayPolicyConfig(
                tenantId = TenantConstants.FOUNDING_TENANT_ID,
                activeProviderId = cancellableProvider.providerId,
                dailyCallLimit = 5,
                monthlySpendLimitUsd = 25.0
            )
        )

        val jobs = (1..5).map { idx ->
            launch(Dispatchers.Default) {
                try {
                    CentralAiGateway.execute(
                        request = AiGatewayRequest(AiTaskType.GENERAL_CHAT, "Cancellable #$idx"),
                        providerOverride = cancellableProvider,
                        nowMillis = now
                    )
                } catch (_: CancellationException) {
                    // Expected on cancelAndJoin
                }
            }
        }
        delay(50L)
        jobs.forEach { it.cancelAndJoin() }
        assertEquals(
            "All 5 cancelled in-flight reservations must be released",
            0,
            CentralAiGateway.inFlightReservationCountForTesting()
        )

        // All 5 daily slots must remain available after cancellation
        val fastProvider = fakeAiProvider(providerId = "p5_fast_after_cancel", latencyMs = 0L)
        val postCancelSuccess = (1..5).count { idx ->
            CentralAiGateway.execute(
                request = AiGatewayRequest(AiTaskType.GENERAL_CHAT, "Post-cancel #$idx"),
                providerOverride = fastProvider,
                nowMillis = now
            ).isSuccess
        }
        assertEquals("All 5 slots must be usable after prior in-flight cancellations", 5, postCancelSuccess)
    }

    // =========================================================================
    // 3. Cross-Device Automation Deduplication
    // =========================================================================

    @Test
    fun regression3_crossDeviceAutomationDeduplicationPreventsConcurrentDuplicatesAndScalesBeyond500Rows() = runBlocking {
        val tenantId = "tenant_p5_dedup"
        val rules = OperationalAutomationEngine.defaultStarterRules(tenantId)
        val event = AutomationEventContext(
            triggerType = AutomationTriggerType.QA_EXCEPTION_DETECTED,
            targetEntityId = "rep_multi_device_1",
            targetEntityName = "Bayshore Estates",
            severity = "HIGH",
            detailSummary = "Free chlorine below 1.0 ppm",
            dayBucket = "2026-12-09"
        )

        // 3 independent devices evaluate the identical event
        val candidateA = OperationalAutomationEngine.evaluateEvent(tenantId, rules, event, executionHost = AutomationExecutionHost.ANDROID_APP).single()
        val candidateB = OperationalAutomationEngine.evaluateEvent(tenantId, rules, event, executionHost = AutomationExecutionHost.ANDROID_WORKMANAGER).single()
        val candidateC = OperationalAutomationEngine.evaluateEvent(tenantId, rules, event, executionHost = AutomationExecutionHost.CLOUD_FUNCTION).single()

        assertEquals(candidateA.id, candidateB.id)
        assertEquals(candidateB.id, candidateC.id)
        assertTrue(candidateA.id.startsWith("aex_"))

        // Shared atomic cloud claim registry simulating Firestore transaction create/claim semantics
        val cloudCreatedDocs = ConcurrentHashMap.newKeySet<String>()
        val cloudClaimedLeases = ConcurrentHashMap.newKeySet<String>()
        val dao = db.automationDao()

        val deviceExecutors = listOf("Device-A", "Device-B", "Device-C").map { workerName ->
            workerName to AutomationActionExecutor(
                automationDao = dao,
                distributedClaimAcquirer = { runningExec -> cloudClaimedLeases.add(runningExec.id) }
            )
        }

        val enqueueResults = coroutineScope {
            listOf(candidateA, candidateB, candidateC).zip(deviceExecutors).map { (cand, pair) ->
                async(Dispatchers.Default) {
                    pair.second.enqueueEvaluatedCandidates(
                        candidates = listOf(cand),
                        distributedCreateGate = { cloudCreatedDocs.add(it.id) }
                    )
                }
            }.awaitAll()
        }
        assertEquals(
            "Exactly ONE device may win initial enqueue creation",
            1,
            enqueueResults.sumOf { it.size }
        )

        // All 3 devices race concurrently to execute the same deterministic execution ID
        val sideEffectExecutions = AtomicInteger(0)
        val execOutcomes = coroutineScope {
            deviceExecutors.mapIndexed { idx, (workerName, executor) ->
                val cand = listOf(candidateA, candidateB, candidateC)[idx]
                async(Dispatchers.Default) {
                    executor.execute(
                        execution = cand,
                        workerId = workerName,
                        executionHost = AutomationExecutionHost.ANDROID_WORKMANAGER,
                        isAdminAuthorized = false,
                        nowMillis = 50_000L
                    ) {
                        delay(25L)
                        sideEffectExecutions.incrementAndGet()
                        "Alert dispatched by $workerName"
                    }
                }
            }.awaitAll()
        }

        assertEquals(
            "Underlying side-effect MUST execute exactly once across all racing devices",
            1,
            sideEffectExecutions.get()
        )
        assertEquals(1, execOutcomes.count { it is AutomationExecutionOutcome.Succeeded })
        assertEquals(2, execOutcomes.count { it is AutomationExecutionOutcome.SkippedAlreadyClaimedOrFinal })

        // Verify full-table Room deduplication beyond 500 historical rows
        val bulkRows = (1..520).map { idx ->
            val key = "bulk_rule__entity_${idx}__2026-12-09"
            AutomationExecutionEntity(
                id = OperationalAutomationEngine.deterministicExecutionId(tenantId, key),
                tenantId = tenantId,
                ruleId = "bulk_rule",
                ruleName = "Bulk Rule",
                triggerType = AutomationTriggerType.INVOICE_OVERDUE,
                actionType = AutomationActionType.QUEUE_CUSTOMER_NOTIFICATION,
                targetEntityId = "entity_$idx",
                targetEntityName = "Account $idx",
                idempotencyKey = key,
                status = AutomationExecutionStatus.AWAITING_APPROVAL,
                createdAtMillis = 1_700_000_000_000L + idx * 1000L
            )
        }
        assertEquals(520, dao.tryClaimExecutions(bulkRows).count { it >= 0L })
        val dupOldest = bulkRows.first().copy(id = "aex_different_id_dup_key")
        assertEquals(
            "Unique (tenantId, idempotencyKey) index must block duplicate even past 500 rows",
            -1L,
            dao.tryClaimExecution(dupOldest)
        )
    }

    // =========================================================================
    // 4. Failed Action Execution and Retry Recovery (Plus Exhaustion & Lease Takeover)
    // =========================================================================

    @Test
    fun regression4_failedActionExecutionRetryRecoveryExhaustionAndExpiredLeaseTakeover() = runBlocking {
        val dao = db.automationDao()
        val tenantId = "tenant_p5_retry"
        val rules = OperationalAutomationEngine.defaultStarterRules(tenantId)
        val executor = AutomationActionExecutor(automationDao = dao)

        // 4A. Transient failure -> RETRYING -> second failure -> RETRYING -> third attempt SUCCEEDED
        val event = AutomationEventContext(
            triggerType = AutomationTriggerType.QA_EXCEPTION_DETECTED,
            targetEntityId = "rep_retry_rec_1",
            targetEntityName = "Harbor View Pool",
            severity = "WARNING",
            detailSummary = "Checklist incomplete",
            dayBucket = "2026-12-09"
        )
        val exec = executor.enqueueEvaluatedCandidates(
            OperationalAutomationEngine.evaluateEvent(tenantId, rules, event, nowMillis = 1_000L)
        ).single()

        val out1 = executor.execute(exec, "Worker-1", nowMillis = 10_000L) {
            throw RuntimeException("503 Service Unavailable")
        }
        assertTrue(out1 is AutomationExecutionOutcome.RetryScheduled)
        val after1 = dao.getExecutionById(tenantId, exec.id)!!
        assertEquals(AutomationExecutionStatus.RETRYING, after1.status)
        assertEquals(1, after1.retryCount)
        assertNotNull(after1.nextRetryAtMillis)
        assertTrue("First retry backoff must be ~5 minutes", after1.nextRetryAtMillis!! >= 10_000L + 5 * 60_000L)

        val out2 = executor.execute(after1, "Worker-2", nowMillis = 400_000L) {
            throw RuntimeException("Gateway timeout")
        }
        assertTrue(out2 is AutomationExecutionOutcome.RetryScheduled)
        val after2 = dao.getExecutionById(tenantId, exec.id)!!
        assertEquals(AutomationExecutionStatus.RETRYING, after2.status)
        assertEquals(2, after2.retryCount)

        val out3 = executor.execute(after2, "CloudWorker-3", AutomationExecutionHost.CLOUD_FUNCTION, nowMillis = 1_600_000L) {
            "QA alert persisted after retry recovery"
        }
        assertTrue(out3 is AutomationExecutionOutcome.Succeeded)
        val finalExec = dao.getExecutionById(tenantId, exec.id)!!
        assertEquals(AutomationExecutionStatus.SUCCEEDED, finalExec.status)

        val attempts = dao.getAttemptsForExecution(tenantId, exec.id)
        assertEquals("All 3 attempts must be preserved immutably", 3, attempts.size)
        assertEquals(listOf(AutomationExecutionStatus.RETRYING, AutomationExecutionStatus.RETRYING, AutomationExecutionStatus.SUCCEEDED), attempts.map { it.outcomeStatus })
        assertTrue(attempts[0].errorMessage.contains("503"))
        assertTrue(attempts[1].errorMessage.contains("Gateway timeout"))
        assertEquals("QA alert persisted after retry recovery", attempts[2].resultSummary)

        // 4B. Exhausted retries -> terminal FAILED (never retried again)
        val exhaustExec = AutomationExecutionEntity(
            id = OperationalAutomationEngine.deterministicExecutionId(tenantId, "exhaust_key"),
            tenantId = tenantId,
            ruleId = "rule_exhaust",
            ruleName = "Exhaust Rule",
            triggerType = AutomationTriggerType.QA_EXCEPTION_DETECTED,
            actionType = AutomationActionType.CREATE_ADMIN_ALERT,
            targetEntityId = "rep_exhaust",
            targetEntityName = "Sunset Villa",
            idempotencyKey = "exhaust_key",
            status = AutomationExecutionStatus.QUEUED,
            requiresAuthorization = false,
            maxRetries = 2,
            createdAtMillis = 1_000L
        )
        dao.insertExecution(exhaustExec)

        val f1 = executor.execute(exhaustExec, "Worker-E1", nowMillis = 2_000L) { throw IllegalStateException("Err 1") }
        assertTrue(f1 is AutomationExecutionOutcome.RetryScheduled)
        val f2 = executor.execute(dao.getExecutionById(tenantId, exhaustExec.id)!!, "Worker-E2", nowMillis = 500_000L) {
            throw IllegalStateException("Fatal Err 2")
        }
        assertTrue(f2 is AutomationExecutionOutcome.FailedPermanent)
        val deadExec = dao.getExecutionById(tenantId, exhaustExec.id)!!
        assertEquals(AutomationExecutionStatus.FAILED, deadExec.status)
        assertNull(deadExec.nextRetryAtMillis)
        assertEquals(2, dao.getAttemptsForExecution(tenantId, exhaustExec.id).size)

        val f3 = executor.execute(deadExec, "Worker-E3", nowMillis = 900_000L) { "Must not execute" }
        assertTrue("Terminal FAILED execution must refuse further retries", f3 is AutomationExecutionOutcome.SkippedAlreadyClaimedOrFinal)

        // 4C. Orphaned RUNNING worker crash -> expired lease takeover succeeds cleanly
        val orphaned = AutomationExecutionEntity(
            id = OperationalAutomationEngine.deterministicExecutionId(tenantId, "orphan_lease_key"),
            tenantId = tenantId,
            ruleId = "rule_qa",
            ruleName = "QA Alert",
            triggerType = AutomationTriggerType.QA_EXCEPTION_DETECTED,
            actionType = AutomationActionType.CREATE_ADMIN_ALERT,
            targetEntityId = "rep_orphan",
            targetEntityName = "Palm Terrace",
            idempotencyKey = "orphan_lease_key",
            status = AutomationExecutionStatus.RUNNING,
            requiresAuthorization = false,
            claimToken = "clm_crashed_node",
            claimedBy = "DeadWorker",
            claimedAtMillis = 10_000L,
            leaseExpiresAtMillis = 30_000L,
            createdAtMillis = 9_000L
        )
        dao.insertExecution(orphaned)

        val tooEarly = executor.execute(orphaned, "HealthyWorker", nowMillis = 20_000L) { "Too early" }
        assertTrue("Active lease must not be stolen before expiration", tooEarly is AutomationExecutionOutcome.SkippedAlreadyClaimedOrFinal)

        val takenOver = executor.execute(orphaned, "HealthyWorker", nowMillis = 35_000L) { "Recovered cleanly" }
        assertTrue("Expired RUNNING lease must be recovered by healthy worker", takenOver is AutomationExecutionOutcome.Succeeded)
        assertEquals(AutomationExecutionStatus.SUCCEEDED, dao.getExecutionById(tenantId, orphaned.id)?.status)
    }

    // =========================================================================
    // 5. Non-Weekly Service Schedules
    // =========================================================================

    @Test
    fun regression5_nonWeeklyServiceSchedulesScaleProfitabilityAndBiCorrectly() {
        val now = 1_765_320_000_000L
        val biweeklyCustomer = Customer(
            id = "cust_p5_biweekly",
            name = "Biweekly Palms",
            phone = "813-555-0140",
            email = "biweekly@example.com",
            address = "100 Cypress Ln",
            latitude = 27.95,
            longitude = -82.45,
            monthlyRate = 160.0,
            serviceDayOfWeek = "Tuesday",
            isActive = true
        )
        val twiceWeeklyCustomer = biweeklyCustomer.copy(
            id = "cust_p5_twice",
            name = "Commercial Resort Pool",
            monthlyRate = 480.0
        )
        val monthlyCustomer = biweeklyCustomer.copy(
            id = "cust_p5_monthly",
            name = "Seasonal Vacation Home",
            monthlyRate = 110.0
        )

        val sampleReportFor: (Customer) -> List<ServiceReport> = { c ->
            listOf(
                ServiceReport(
                    id = "rep_${c.id}_1",
                    customerId = c.id,
                    customerName = c.name,
                    address = c.address,
                    serviceTimestamp = now - 5L * 86_400_000L,
                    pH = 7.4,
                    freeChlorine = 3.0,
                    liquidChlorineOz = 128.0, // 1 gal -> $4.00 at unitCost 4.00
                    serviceDurationMinutes = 30
                )
            )
        }
        val chemInventory = listOf(
            ChemicalEntity(
                id = "chem_p5_cl",
                name = "Liquid Chlorine (12.5%)",
                category = "Sanitizer",
                quantity = 50.0,
                unit = "Gallons",
                reorderThreshold = 10.0,
                location = "Truck #1",
                unitCost = 4.00
            )
        )

        val biweeklyReport = CustomerProfitabilityEngine.analyzeCustomerAccount(
            customer = biweeklyCustomer,
            historicalReports = sampleReportFor(biweeklyCustomer),
            chemicalInventory = chemInventory,
            serviceFrequencyOverride = ServiceFrequency.BIWEEKLY,
            hourlyLaborCost = 30.0,
            laborBurdenConfig = LaborBurdenConfig(baseHourlyWage = 30.0, payrollTaxPercent = 0.0, workersCompPercent = 0.0, benefitsAndPtoPercent = 0.0)
        )
        val twiceWeeklyReport = CustomerProfitabilityEngine.analyzeCustomerAccount(
            customer = twiceWeeklyCustomer,
            historicalReports = sampleReportFor(twiceWeeklyCustomer),
            chemicalInventory = chemInventory,
            serviceFrequencyOverride = ServiceFrequency.TWICE_WEEKLY,
            hourlyLaborCost = 30.0,
            laborBurdenConfig = LaborBurdenConfig(baseHourlyWage = 30.0, payrollTaxPercent = 0.0, workersCompPercent = 0.0, benefitsAndPtoPercent = 0.0)
        )
        val monthlyReport = CustomerProfitabilityEngine.analyzeCustomerAccount(
            customer = monthlyCustomer,
            historicalReports = sampleReportFor(monthlyCustomer),
            chemicalInventory = chemInventory,
            serviceFrequencyOverride = ServiceFrequency.MONTHLY,
            hourlyLaborCost = 30.0,
            laborBurdenConfig = LaborBurdenConfig(baseHourlyWage = 30.0, payrollTaxPercent = 0.0, workersCompPercent = 0.0, benefitsAndPtoPercent = 0.0)
        )

        // Exact unrounded frequency math in inputs + rounded tenths for display + exact chemical & proportional labor scaling
        assertEquals(ServiceFrequency.BIWEEKLY.visitsPerMonth, biweeklyReport.inputs.effectiveVisitsPerMonth, 0.001)
        assertEquals(2.2, biweeklyReport.effectiveVisitsPerMonth, 0.001)
        val biweeklyExpectedLabor = (biweeklyReport.inputs.minutesPerWeeklyVisit / 60.0) * 30.0 * ServiceFrequency.BIWEEKLY.visitsPerMonth
        assertEquals(biweeklyExpectedLabor, biweeklyReport.monthlyLaborCost, 0.05)
        assertEquals(4.0 * ServiceFrequency.BIWEEKLY.visitsPerMonth, biweeklyReport.inputs.monthlyChemicalCost, 0.05)

        assertEquals(ServiceFrequency.TWICE_WEEKLY.visitsPerMonth, twiceWeeklyReport.inputs.effectiveVisitsPerMonth, 0.001)
        assertEquals(8.7, twiceWeeklyReport.effectiveVisitsPerMonth, 0.001)
        assertEquals(biweeklyReport.monthlyLaborCost * 4.0, twiceWeeklyReport.monthlyLaborCost, 0.10)
        assertEquals(4.0 * ServiceFrequency.TWICE_WEEKLY.visitsPerMonth, twiceWeeklyReport.inputs.monthlyChemicalCost, 0.05)

        assertEquals(1.0, monthlyReport.inputs.effectiveVisitsPerMonth, 0.001)
        assertEquals(1.0, monthlyReport.effectiveVisitsPerMonth, 0.001)
        val monthlyExpectedLabor = (monthlyReport.inputs.minutesPerWeeklyVisit / 60.0) * 30.0 * 1.0
        assertEquals(monthlyExpectedLabor, monthlyReport.monthlyLaborCost, 0.05)
        assertEquals(4.0, monthlyReport.inputs.monthlyChemicalCost, 0.05)

        // Persist per-customer non-weekly frequencies through BusinessIntelligenceEngine
        val tenantId = "tenant_p5_freq"
        val savedCfg = ExecutiveFinancialConfig(
            defaultServiceFrequency = ServiceFrequency.WEEKLY,
            customerServiceFrequencies = mapOf(
                biweeklyCustomer.id to ServiceFrequency.BIWEEKLY,
                twiceWeeklyCustomer.id to ServiceFrequency.TWICE_WEEKLY,
                monthlyCustomer.id to ServiceFrequency.MONTHLY
            )
        )
        BusinessIntelligenceEngine.saveConfig(context, tenantId, savedCfg)
        val loadedCfg = BusinessIntelligenceEngine.loadConfig(context, tenantId)
        assertEquals(ServiceFrequency.BIWEEKLY, loadedCfg.customerServiceFrequencies[biweeklyCustomer.id])
        assertEquals(ServiceFrequency.TWICE_WEEKLY, loadedCfg.customerServiceFrequencies[twiceWeeklyCustomer.id])
        assertEquals(ServiceFrequency.MONTHLY, loadedCfg.customerServiceFrequencies[monthlyCustomer.id])

        val dashboard = BusinessIntelligenceEngine.buildExecutiveReport(
            customers = listOf(biweeklyCustomer, twiceWeeklyCustomer, monthlyCustomer),
            reports = sampleReportFor(biweeklyCustomer) + sampleReportFor(twiceWeeklyCustomer) + sampleReportFor(monthlyCustomer),
            invoices = emptyList(),
            technicians = emptyList(),
            chemicalInventory = chemInventory,
            config = loadedCfg,
            nowMillis = now
        )
        val byId = dashboard.customerRows.associateBy { it.customer.id }
        assertEquals(ServiceFrequency.BIWEEKLY, byId[biweeklyCustomer.id]?.report?.inputs?.serviceFrequency)
        assertEquals(ServiceFrequency.TWICE_WEEKLY, byId[twiceWeeklyCustomer.id]?.report?.inputs?.serviceFrequency)
        assertEquals(ServiceFrequency.MONTHLY, byId[monthlyCustomer.id]?.report?.inputs?.serviceFrequency)
    }

    // =========================================================================
    // 6. Zero-Chemical Service Visits vs Missing Chemical Records
    // =========================================================================

    @Test
    fun regression6_zeroChemicalVisitsIncludedWhileMissingRecordsRemainDistinguished() {
        val now = 1_765_320_000_000L
        val customer = Customer(
            id = "cust_p5_zero_chem",
            name = "Saltwater Balanced Residence",
            phone = "813-555-0155",
            email = "salt@example.com",
            address = "500 Saltwater Blvd",
            latitude = 27.95,
            longitude = -82.45,
            monthlyRate = 195.0,
            serviceDayOfWeek = "Wednesday",
            isActive = true
        )
        val chemInventory = listOf(
            ChemicalEntity(
                id = "chem_p5_lc",
                name = "Liquid Chlorine (12.5%)",
                category = "Sanitizer",
                quantity = 40.0,
                unit = "Gallons",
                reorderThreshold = 5.0,
                location = "Truck #1",
                unitCost = 4.00
            )
        )

        // 1 dosing visit ($20.00 = 5 gal @ $4.00), 3 verified zero-chemical visits ($0.00), 2 missing-record visits
        val dosingVisit = ServiceReport(
            id = "rep_dosing",
            customerId = customer.id,
            customerName = customer.name,
            address = customer.address,
            serviceTimestamp = now - 7L * 86_400_000L,
            pH = 7.6,
            freeChlorine = 1.5,
            liquidChlorineOz = 640.0, // 5 gal * $4 = $20.00
            skimmerBasketsEmptied = true
        )
        val zeroVisits = (1..3).map { idx ->
            ServiceReport(
                id = "rep_zero_$idx",
                customerId = customer.id,
                customerName = customer.name,
                address = customer.address,
                serviceTimestamp = now - (idx + 1) * 7L * 86_400_000L,
                pH = 7.4,
                freeChlorine = 3.2,
                totalAlkalinity = 95,
                liquidChlorineOz = 0.0,
                muriaticAcidOz = 0.0,
                skimmerBasketsEmptied = true,
                surfaceSkimmed = true,
                technicianNotes = "Salt cell balanced; no chemicals needed."
            )
        }
        val missingVisits = (1..2).map { idx ->
            ServiceReport(
                id = "rep_missing_$idx",
                customerId = customer.id,
                customerName = customer.name,
                address = customer.address,
                serviceTimestamp = now - (idx + 5) * 7L * 86_400_000L,
                pH = 0.0,
                freeChlorine = 0.0,
                totalAlkalinity = 0,
                liquidChlorineOz = 0.0,
                muriaticAcidOz = 0.0,
                skimmerBasketsEmptied = false,
                pumpBasketEmptied = false,
                surfaceSkimmed = false,
                wallsBrushed = false,
                vacuumedOrRoboticChecked = false,
                equipmentInspected = false,
                gateLockedOnDeparture = false,
                technicianNotes = ""
            )
        }

        assertEquals(VisitChemicalRecordStatus.VERIFIED_DOSING, CustomerProfitabilityEngine.classifyVisitChemicalRecord(dosingVisit))
        zeroVisits.forEach {
            assertEquals(VisitChemicalRecordStatus.VERIFIED_ZERO_CONSUMPTION, CustomerProfitabilityEngine.classifyVisitChemicalRecord(it))
        }
        missingVisits.forEach {
            assertEquals(VisitChemicalRecordStatus.MISSING_CHEMICAL_RECORD, CustomerProfitabilityEngine.classifyVisitChemicalRecord(it))
        }

        val mixedReport = CustomerProfitabilityEngine.analyzeCustomerAccount(
            customer = customer,
            historicalReports = listOf(dosingVisit) + zeroVisits + missingVisits,
            chemicalInventory = chemInventory,
            serviceFrequencyOverride = ServiceFrequency.WEEKLY
        )
        val mixedProv = mixedReport.provenance!!
        // Average over 4 verified visits = $20 / 4 = $5.00/visit -> $5 * 4.3333 = $21.67/mo
        assertEquals(4, mixedProv.verifiedChemicalVisitCount)
        assertEquals(3, mixedProv.verifiedZeroChemicalVisitCount)
        assertEquals(2, mixedProv.missingChemicalRecordCount)
        assertEquals(5.0 * ServiceFrequency.WEEKLY.visitsPerMonth, mixedReport.inputs.monthlyChemicalCost, 0.05)

        // All verified zero-chemical visits -> $0.00 monthly chemical cost with ACTUAL provenance
        val allZeroReport = CustomerProfitabilityEngine.analyzeCustomerAccount(
            customer = customer,
            historicalReports = zeroVisits,
            chemicalInventory = chemInventory,
            serviceFrequencyOverride = ServiceFrequency.WEEKLY
        )
        val allZeroProv = allZeroReport.provenance!!
        assertEquals(0.0, allZeroReport.inputs.monthlyChemicalCost, 0.001)
        assertEquals(3, allZeroProv.verifiedZeroChemicalVisitCount)
        assertEquals(FinancialDataProvenance.ACTUAL, allZeroProv.chemicalProvenance)

        // All missing chemical records -> NOT falsely reported as $0.00 ACTUAL
        val allMissingReport = CustomerProfitabilityEngine.analyzeCustomerAccount(
            customer = customer,
            historicalReports = missingVisits,
            chemicalInventory = chemInventory,
            serviceFrequencyOverride = ServiceFrequency.WEEKLY
        )
        val allMissingProv = allMissingReport.provenance!!
        assertTrue(
            "Missing chemical logs must NEVER be labelled ACTUAL $0",
            allMissingProv.chemicalProvenance != FinancialDataProvenance.ACTUAL
        )
        assertEquals(2, allMissingProv.missingChemicalRecordCount)
    }

    // =========================================================================
    // 7. Cross-Tenant Authorization & Isolation
    // =========================================================================

    @Test
    fun regression7_crossTenantAuthorizationBlocksUnauthorizedSwitchingWritesDaoLeakageAndAdminEscalation() = runBlocking {
        val repo = PoolRepository(context, db)
        try {
            repo.awaitInitialization()
            val tenantFounding = TenantConstants.FOUNDING_TENANT_ID
            val tenantUnauthorized = "tenant_rival_unauthorized"

            // 7A. Attempting to switch into a tenant without active membership MUST be blocked
            assertFalse(
                "Unauthorized tenant switch MUST return false",
                repo.switchActiveTenant(tenantUnauthorized)
            )
            assertEquals(tenantFounding, repo.activeTenantId.value)

            // 7B. Attempting to save an entity tagged with an unauthorized cross-tenant ID MUST clamp to active tenant
            repo.saveCustomer(
                Customer(
                    id = "cust_cross_tenant_attempt",
                    tenantId = tenantUnauthorized,
                    name = "Attempted Cross-Tenant Write",
                    phone = "813-555-9000",
                    email = "x@example.com",
                    address = "900 Boundary Ln",
                    latitude = 27.95,
                    longitude = -82.45,
                    serviceDayOfWeek = "Monday"
                )
            )
            val rivalList = db.customerDao().getAllActiveCustomersForTenant(tenantUnauthorized).first()
            assertTrue("Unauthorized tenant partition must stay empty", rivalList.isEmpty())
            val savedCust = db.customerDao().getCustomerById("cust_cross_tenant_attempt")
            assertNotNull(savedCust)
            assertEquals("Write must be clamped to authorized active tenant", tenantFounding, savedCust!!.tenantId)

            // 7C. Direct DAO queries across Module B/C/D tables strictly isolate tenants
            db.poolEquipmentDao().insertEquipment(
                PoolEquipment(id = "eq_a", tenantId = tenantFounding, customerId = "c_a", category = EquipmentCategory.PUMP, manufacturer = "Pentair")
            )
            db.poolEquipmentDao().insertEquipment(
                PoolEquipment(id = "eq_b", tenantId = tenantUnauthorized, customerId = "c_b", category = EquipmentCategory.PUMP, manufacturer = "Hayward")
            )
            assertEquals(listOf("eq_a"), db.poolEquipmentDao().getAllEquipmentForTenant(tenantFounding).first().map { it.id })
            assertEquals(listOf("eq_b"), db.poolEquipmentDao().getAllEquipmentForTenant(tenantUnauthorized).first().map { it.id })

            db.serviceQaDao().insert(
                ServiceQaReviewEntity(id = "qa_a", tenantId = tenantFounding, reportId = "r_a", customerId = "c_a", customerName = "A", technicianName = "TechA", serviceTimestamp = 1000L, severity = "WARNING", exceptionsJson = "[]", checklistCompletionPercent = 80, photoVerified = true)
            )
            db.serviceQaDao().insert(
                ServiceQaReviewEntity(id = "qa_b", tenantId = tenantUnauthorized, reportId = "r_b", customerId = "c_b", customerName = "B", technicianName = "TechB", serviceTimestamp = 1000L, severity = "WARNING", exceptionsJson = "[]", checklistCompletionPercent = 80, photoVerified = true)
            )
            assertEquals(listOf("qa_a"), db.serviceQaDao().getReviewsForTenantDirect(tenantFounding).map { it.id })
            assertEquals(listOf("qa_b"), db.serviceQaDao().getReviewsForTenantDirect(tenantUnauthorized).map { it.id })

            db.automationDao().insertRule(
                AutomationRuleEntity(id = "rule_a", tenantId = tenantFounding, name = "Rule A", description = "", triggerType = AutomationTriggerType.INVOICE_OVERDUE, conditionJson = "{}", actionType = AutomationActionType.QUEUE_CUSTOMER_NOTIFICATION)
            )
            db.automationDao().insertRule(
                AutomationRuleEntity(id = "rule_b", tenantId = tenantUnauthorized, name = "Rule B", description = "", triggerType = AutomationTriggerType.INVOICE_OVERDUE, conditionJson = "{}", actionType = AutomationActionType.QUEUE_CUSTOMER_NOTIFICATION)
            )
            assertEquals(listOf("rule_a"), db.automationDao().getRulesForTenantDirect(tenantFounding).map { it.id })
            assertEquals(listOf("rule_b"), db.automationDao().getRulesForTenantDirect(tenantUnauthorized).map { it.id })

            // 7D. Non-Admin actor cannot execute or cancel sensitive automations
            val sensitiveExec = AutomationExecutionEntity(
                id = OperationalAutomationEngine.deterministicExecutionId(tenantFounding, "sens_rbac_key"),
                tenantId = tenantFounding,
                ruleId = "rule_a",
                ruleName = "Invoice Draft",
                triggerType = AutomationTriggerType.INVOICE_OVERDUE,
                actionType = AutomationActionType.CREATE_INVOICE_DRAFT,
                targetEntityId = "inv_1",
                targetEntityName = "Client 1",
                idempotencyKey = "sens_rbac_key",
                status = AutomationExecutionStatus.AWAITING_APPROVAL,
                requiresAuthorization = true
            )
            db.automationDao().insertExecution(sensitiveExec)
            val executor = AutomationActionExecutor(db.automationDao())
            val deniedExec = executor.execute(sensitiveExec, "FieldTech", isAdminAuthorized = false) { "Forbidden" }
            assertTrue(deniedExec is AutomationExecutionOutcome.RejectedUnauthorized)
            val deniedCancel = executor.cancel(sensitiveExec, "FieldTech", "Try cancel", isAdminActor = false)
            assertTrue(deniedCancel.isFailure)

            // 7E. LocalWebAdminServer field tech tokens become invalid across authorized tenant switch
            val webServer = LocalWebAdminServer(context, db, repo)
            val foundingToken = webServer.createFieldTechSessionForTest("tech_1", "Alex", tenantFounding)
            assertTrue(webServer.isFieldTechSessionValidForTest(foundingToken))
            val secondTenant = repo.registerCompanyTenant(companyName = "Clearwater Commercial Pools")
            assertEquals(secondTenant.tenantId, repo.activeTenantId.value)
            assertFalse("Founding tenant field token must be rejected after switching to second company", webServer.isFieldTechSessionValidForTest(foundingToken))
            assertTrue("Authorized switch back to founding tenant must succeed", repo.switchActiveTenant(tenantFounding))
            assertTrue(webServer.isFieldTechSessionValidForTest(foundingToken))
        } finally {
            repo.close()
        }
    }

    // =========================================================================
    // 8. Offline Synchronization Conflicts
    // =========================================================================

    @Test
    fun regression8_offlineSyncConflictsProtectPendingEditsTombstonesAndMergeReportCollisions() = runBlocking {
        // 8A. Unified SyncTimestampPolicy conflict decision matrix
        val tOld = 1_765_000_000_000L
        val tNew = 1_765_000_060_000L

        assertFalse(
            "Seeded default (<=1000) must never overwrite real local edit",
            SyncTimestampPolicy.shouldAdoptIncoming(localTs = tOld, incomingTs = 500L)
        )
        assertTrue(
            "Real incoming edit must overwrite unedited seed row",
            SyncTimestampPolicy.shouldAdoptIncoming(localTs = 0L, incomingTs = tOld)
        )
        assertFalse(
            "Pending unsynced local edit must resist equal-timestamp remote payload",
            SyncTimestampPolicy.shouldAdoptIncoming(localTs = tNew, incomingTs = tNew, localUnsynced = true)
        )
        assertFalse(
            "Pending unsynced local edit must resist older remote payload",
            SyncTimestampPolicy.shouldAdoptIncoming(localTs = tNew, incomingTs = tOld, localUnsynced = true)
        )
        assertTrue(
            "Strictly newer non-cache authoritative remote edit wins over older unsynced edit",
            SyncTimestampPolicy.shouldAdoptIncoming(localTs = tOld, incomingTs = tNew, localUnsynced = true, fromCache = false)
        )
        assertFalse(
            "Stale Firestore cache snapshot (fromCache=true) must never overwrite equal-or-newer local record",
            SyncTimestampPolicy.shouldAdoptIncoming(localTs = tNew, incomingTs = tNew, fromCache = true)
        )
        assertTrue(
            "Deletion tombstone must block stale resurrection",
            SyncTimestampPolicy.isDeletedByTombstone(deletedAtMillis = tNew, incomingTimestampMillis = tOld)
        )
        assertFalse(
            "Deletion tombstone must allow genuinely newer re-creation",
            SyncTimestampPolicy.isDeletedByTombstone(deletedAtMillis = tOld, incomingTimestampMillis = tNew)
        )

        // 8B. Real Room + BackupManager conflict test: offline customer edit + offline chemical deduction + deletion tombstone
        val baseCustomer = Customer(
            id = "cust_conflict_1",
            name = "Original Name",
            phone = "813-555-1111",
            email = "orig@example.com",
            address = "100 Conflict Ave",
            latitude = 27.95,
            longitude = -82.45,
            monthlyRate = 175.0,
            serviceDayOfWeek = "Monday",
            syncStatus = SyncStatus.SYNCED,
            lastModified = tOld
        )
        val deletedCustomer = baseCustomer.copy(
            id = "cust_tombstoned_1",
            name = "Deleted Client"
        )
        val baseChem = ChemicalEntity(
            id = "chem_conflict_1",
            name = "Liquid Chlorine (12.5%)",
            category = "Sanitizer",
            quantity = 40.0,
            unit = "Gallons",
            reorderThreshold = 10.0,
            location = "Truck #1",
            lastRestocked = tOld,
            unitCost = 2.00
        )
        db.customerDao().insertCustomers(listOf(baseCustomer, deletedCustomer))
        db.chemicalDao().insertChemical(baseChem)

        // Capture older remote snapshot BEFORE offline edits & deletion
        val olderRemoteSnapshot = BackupManager.buildSnapshotJson(context, db)

        // Perform offline edits & deletion locally (strictly newer timestamps + tombstone)
        db.customerDao().insertCustomer(
            baseCustomer.copy(
                name = "Offline Edited Name",
                monthlyRate = 215.0,
                syncStatus = SyncStatus.PENDING_SYNC,
                lastModified = tNew
            )
        )
        db.chemicalDao().insertChemical(
            baseChem.copy(quantity = 35.0, lastRestocked = tNew)
        )
        BackupManager.markEntityCloudDirty(context, "chemicals", baseChem.id)
        db.customerDao().deleteCustomer(deletedCustomer)
        BackupManager.recordDeletion(context, "customers", deletedCustomer.id, deletedAtMillis = tNew)

        // Older remote snapshot arrives during reconnect merge -> must NOT clobber offline edits or resurrect deleted row
        BackupManager.restoreFromJson(
            context = context,
            database = db,
            rootJson = olderRemoteSnapshot,
            preserveNewerLocal = true,
            markDirtyOnAdopt = false
        )

        val resolvedCust = db.customerDao().getCustomerById(baseCustomer.id)!!
        assertEquals("Offline customer edit must survive stale remote snapshot", "Offline Edited Name", resolvedCust.name)
        assertEquals(215.0, resolvedCust.monthlyRate, 0.001)
        assertEquals("Offline chemical deduction must survive stale remote snapshot", 35.0, db.chemicalDao().getChemicalById(baseChem.id)!!.quantity, 0.001)
        assertNull("Deleted customer with newer tombstone must NOT be resurrected by older snapshot", db.customerDao().getCustomerById(deletedCustomer.id))

        // 8C. Same-day multi-device service report offline collision merges readings + proof photo + tombstones duplicate
        val repo = PoolRepository(context, db)
        try {
            repo.awaitInitialization()
            val dayTs = 1_765_320_000_000L
            val canonicalId = ServiceReportDeduplicator.canonicalDailyReportId(baseCustomer.id, dayTs)
            db.serviceReportDao().insertReport(
                ServiceReport(
                    id = "rep_device_a_uuid",
                    customerId = baseCustomer.id,
                    customerName = resolvedCust.name,
                    address = resolvedCust.address,
                    serviceTimestamp = dayTs,
                    pH = 7.7,
                    freeChlorine = 1.8,
                    photoUri = "file:///photos/proof_from_device_a.jpg",
                    technicianNotes = "Initial test",
                    syncStatus = SyncStatus.SYNCED,
                    lastModified = dayTs
                )
            )
            db.serviceReportDao().insertReport(
                ServiceReport(
                    id = canonicalId,
                    customerId = baseCustomer.id,
                    customerName = resolvedCust.name,
                    address = resolvedCust.address,
                    serviceTimestamp = dayTs + 120_000L,
                    pH = 7.4,
                    freeChlorine = 3.3,
                    photoUri = "",
                    technicianNotes = "Dosed and verified offline",
                    syncStatus = SyncStatus.PENDING_SYNC,
                    lastModified = dayTs + 120_000L
                )
            )
            val removed = repo.deduplicateServiceReports(awaitCloud = false)
            assertEquals(1, removed)
            val remaining = db.serviceReportDao().getAllReportsDirect()
            assertEquals(1, remaining.size)
            assertEquals(canonicalId, remaining.first().id)
            assertEquals(7.4, remaining.first().pH, 0.001)
            assertEquals("file:///photos/proof_from_device_a.jpg", remaining.first().photoUri)
            assertTrue(BackupManager.getDeletedTimestamp(context, "service_reports", "rep_device_a_uuid") > 0L)
        } finally {
            repo.close()
        }
    }

    // =========================================================================
    // 9. Existing Database Migrations (v15->v16, v13->v14->v15->v16, v7->v16)
    // =========================================================================

    @Test
    fun regression9_migration15To16PreservesLegacyEnterpriseDataAndEnablesImmutableAttempts() = runBlocking {
        val dbName = "p5_migration_v15_v16.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.delete()

        val v15Helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(15) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        createV15Schema(db)
                        db.execSQL(
                            """
                            INSERT INTO `customers` (
                                `id`, `tenantId`, `name`, `phone`, `email`, `address`, `latitude`, `longitude`,
                                `gateCode`, `petWarning`, `poolGallons`, `poolType`, `surfaceType`, `equipmentNotes`,
                                `notes`, `monthlyRate`, `serviceDayOfWeek`, `stopOrder`, `assignedTechnician`,
                                `assignedTechnicianId`, `propertyType`, `commercialFacilityName`, `pumpRoomCode`,
                                `isActive`, `syncStatus`, `lastModified`
                            ) VALUES (
                                'cust_v15_1', 'tenant_rainbow_pools', 'V15 Founding Account', '813-555-0100', 'v15@test.com',
                                '150 Poolside Way', 27.95, -82.45, '#1515', 'None', 20000, 'Saltwater', 'Pebble', 'Pentair VSF',
                                'Keep gate latched', 200.0, 'Thursday', 1, 'Robert Offenbacker', 'tech_1', 'RESIDENTIAL', '', '',
                                1, 'SYNCED', 1760000000000
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO `pool_equipment` VALUES (
                                'eq_v15_1', 'tenant_rainbow_pools', 'cust_v15_1', 'Pump', 'Pentair', 'IntelliFlo3', 'SN-1515',
                                '230V', '3.0 HP', '', 1700000000000, 1790000000000, '[]', '[]', '[]', 1, 'Quiet', 'SYNCED', 1760000000000
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO `automation_executions` VALUES (
                                'aex_v15_legacy_1', 'tenant_rainbow_pools', 'rule_v15', 'Legacy Rule', 'INVOICE_OVERDUE',
                                'QUEUE_CUSTOMER_NOTIFICATION', 'inv_1', 'V15 Founding Account', 'rule_v15__inv_1__2026-12-08',
                                'PENDING_APPROVAL', 1, '', NULL, 0, 3, NULL, '[]', 'Awaiting review', 1760000000000, 1760000000000, 'SYNCED'
                            )
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        v15Helper.writableDatabase.close()
        v15Helper.close()

        val migrated = Room.databaseBuilder(context, PoolDatabase::class.java, dbName)
            .addMigrations(*PoolDatabase.allMigrations())
            .allowMainThreadQueries()
            .build()
        try {
            val cust = migrated.customerDao().getCustomerById("cust_v15_1")
            assertNotNull("Existing v15 customer must survive MIGRATION_15_16", cust)
            assertEquals("V15 Founding Account", cust!!.name)
            assertEquals("tech_1", cust.assignedTechnicianId)

            val eq = migrated.poolEquipmentDao().getAllEquipmentForTenant(TenantConstants.FOUNDING_TENANT_ID).first()
            assertEquals(1, eq.size)
            assertEquals("SN-1515", eq.first().serialNumber)

            val legacyExec = migrated.automationDao().getExecutionById(TenantConstants.FOUNDING_TENANT_ID, "aex_v15_legacy_1")
            assertNotNull("Pre-existing v15 automation execution must survive MIGRATION_15_16", legacyExec)
            assertEquals("PENDING_APPROVAL", legacyExec!!.status)
            assertEquals(AutomationExecutionStatus.AWAITING_APPROVAL, AutomationExecutionStatus.normalize(legacyExec.status))
            assertEquals("", legacyExec.claimToken)
            assertEquals("ANDROID_APP", legacyExec.executionHost)
            assertEquals("[]", legacyExec.attemptHistoryJson)

            // Verify new v16 automation_execution_attempts table & unique index work cleanly
            val attempt = AutomationExecutionAttemptEntity(
                id = "aex_v15_legacy_1_att_1",
                tenantId = TenantConstants.FOUNDING_TENANT_ID,
                executionId = "aex_v15_legacy_1",
                idempotencyKey = legacyExec.idempotencyKey,
                attemptNumber = 1,
                claimToken = "clm_mig_1",
                workerId = "Admin",
                executionHost = AutomationExecutionHost.ANDROID_APP,
                startedAtMillis = 1765000000000L,
                finishedAtMillis = 1765000001000L,
                outcomeStatus = AutomationExecutionStatus.SUCCEEDED,
                resultSummary = "Verified post-migration"
            )
            assertTrue(migrated.automationDao().insertAttemptImmutable(attempt) >= 0L)
            assertEquals(
                "Duplicate attemptNumber for same execution must be ignored by unique index",
                -1L,
                migrated.automationDao().insertAttemptImmutable(attempt.copy(id = "aex_v15_legacy_1_att_dup"))
            )
            assertEquals(1, migrated.automationDao().getAttemptsForExecution(TenantConstants.FOUNDING_TENANT_ID, "aex_v15_legacy_1").size)
        } finally {
            migrated.close()
            dbFile.delete()
        }
    }

    @Test
    fun regression9_directJumpMigrationV7ToV16ViaAllMigrationsPreservesProductionData() = runBlocking {
        val dbName = "p5_migration_v7_direct_v16.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.delete()

        val v7Helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(7) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        createV7Schema(db)
                        db.execSQL(
                            """
                            INSERT INTO `customers` VALUES (
                                'cust_jump_v7', 'Direct Jump Client', '813-555-7777', 'jump@test.com', '777 Jump Rd',
                                27.95, -82.45, '#7777', 'None', 16000, 'Chlorine', 'Plaster', 'Hayward Pump', 'Notes',
                                180.0, 'Friday', 1, 'Robert Offenbacker', 1, 'SYNCED', 1730000000000
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO `chemical_inventory` VALUES (
                                'chem_jump_v7', 'Liquid Chlorine', 'Sanitizer', 22.0, 'Gallons', 5.0, 'Truck #1', 1730000000000
                            )
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        v7Helper.writableDatabase.close()
        v7Helper.close()

        val migrated = Room.databaseBuilder(context, PoolDatabase::class.java, dbName)
            .addMigrations(*PoolDatabase.allMigrations())
            .allowMainThreadQueries()
            .build()
        try {
            val cust = migrated.customerDao().getCustomerById("cust_jump_v7")
            assertNotNull(cust)
            assertEquals(TenantConstants.FOUNDING_TENANT_ID, cust!!.tenantId)
            assertEquals("", cust.assignedTechnicianId)

            val chem = migrated.chemicalDao().getChemicalById("chem_jump_v7")
            assertNotNull(chem)
            assertEquals(22.0, chem!!.quantity, 0.001)
            assertEquals(0.0, chem.unitCost, 0.001)

            // Verify all v14/v15/v16 tables exist and accept writes immediately after direct v7 -> v16 jump
            migrated.poolEquipmentDao().insertEquipment(
                PoolEquipment(id = "eq_after_jump", tenantId = TenantConstants.FOUNDING_TENANT_ID, customerId = "cust_jump_v7", category = EquipmentCategory.FILTER, manufacturer = "Pentair")
            )
            migrated.serviceQaDao().insert(
                ServiceQaReviewEntity(id = "qa_after_jump", tenantId = TenantConstants.FOUNDING_TENANT_ID, reportId = "rep_1", customerId = "cust_jump_v7", customerName = cust.name, technicianName = "Rob", serviceTimestamp = 1765000000000L, severity = "INFO", exceptionsJson = "[]", checklistCompletionPercent = 100, photoVerified = true)
            )
            migrated.automationDao().insertRules(OperationalAutomationEngine.defaultStarterRules(TenantConstants.FOUNDING_TENANT_ID))

            assertEquals(1, migrated.poolEquipmentDao().getAllEquipmentForTenant(TenantConstants.FOUNDING_TENANT_ID).first().size)
            assertEquals(1, migrated.serviceQaDao().getReviewsForTenantDirect(TenantConstants.FOUNDING_TENANT_ID).size)
            assertEquals(5, migrated.automationDao().getRulesForTenantDirect(TenantConstants.FOUNDING_TENANT_ID).size)
        } finally {
            migrated.close()
            dbFile.delete()
        }
    }

    private fun createV7Schema(sqDb: SupportSQLiteDatabase) {
        sqDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `customers` (
                `id` TEXT NOT NULL, `name` TEXT NOT NULL, `phone` TEXT NOT NULL, `email` TEXT NOT NULL,
                `address` TEXT NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL,
                `gateCode` TEXT NOT NULL, `petWarning` TEXT NOT NULL, `poolGallons` INTEGER NOT NULL,
                `poolType` TEXT NOT NULL, `surfaceType` TEXT NOT NULL, `equipmentNotes` TEXT NOT NULL,
                `notes` TEXT NOT NULL, `monthlyRate` REAL NOT NULL, `serviceDayOfWeek` TEXT NOT NULL,
                `stopOrder` INTEGER NOT NULL, `assignedTechnician` TEXT NOT NULL,
                `isActive` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL, `lastModified` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        sqDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `route_stops` (
                `id` TEXT NOT NULL, `customerId` TEXT NOT NULL, `dayOfWeek` TEXT NOT NULL,
                `stopOrder` INTEGER NOT NULL, `isCompleted` INTEGER NOT NULL,
                `completedAt` INTEGER, `notes` TEXT NOT NULL, `syncStatus` TEXT NOT NULL,
                `lastModified` INTEGER NOT NULL, PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        sqDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `service_reports` (
                `id` TEXT NOT NULL, `customerId` TEXT NOT NULL, `customerName` TEXT NOT NULL,
                `address` TEXT NOT NULL, `serviceTimestamp` INTEGER NOT NULL, `technicianName` TEXT NOT NULL,
                `freeChlorine` REAL NOT NULL, `totalChlorine` REAL NOT NULL, `pH` REAL NOT NULL,
                `totalAlkalinity` INTEGER NOT NULL, `calciumHardness` INTEGER NOT NULL,
                `cyanuricAcid` INTEGER NOT NULL, `saltPpm` INTEGER NOT NULL, `waterTempF` INTEGER NOT NULL,
                `waterClarity` TEXT NOT NULL, `liquidChlorineOz` REAL NOT NULL, `muriaticAcidOz` REAL NOT NULL,
                `trichlorTabsCount` INTEGER NOT NULL, `shockLbs` REAL NOT NULL,
                `bakingSodaLbs` REAL NOT NULL, `saltLbs` REAL NOT NULL, `algaecideOz` REAL NOT NULL,
                `skimmerBasketsEmptied` INTEGER NOT NULL, `pumpBasketEmptied` INTEGER NOT NULL,
                `surfaceSkimmed` INTEGER NOT NULL, `wallsBrushed` INTEGER NOT NULL,
                `vacuumedOrRoboticChecked` INTEGER NOT NULL, `filterBackwashed` INTEGER NOT NULL,
                `filterPressurePsi` INTEGER NOT NULL, `equipmentInspected` INTEGER NOT NULL,
                `gateLockedOnDeparture` INTEGER NOT NULL, `technicianNotes` TEXT NOT NULL,
                `photoProofLabel` TEXT NOT NULL, `photoUri` TEXT NOT NULL,
                `sentToCustomerTimestamp` INTEGER, `syncStatus` TEXT NOT NULL,
                `lastModified` INTEGER NOT NULL, PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        sqDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `invoices` (
                `id` TEXT NOT NULL, `invoiceNumber` TEXT NOT NULL, `customerId` TEXT NOT NULL,
                `customerName` TEXT NOT NULL, `customerEmail` TEXT NOT NULL, `amount` REAL NOT NULL,
                `description` TEXT NOT NULL, `issueDate` INTEGER NOT NULL, `dueDate` INTEGER NOT NULL,
                `status` TEXT NOT NULL, `stripeCheckoutUrl` TEXT NOT NULL,
                `stripePaymentIntentId` TEXT NOT NULL, `paymentMethod` TEXT NOT NULL,
                `paidDate` INTEGER, `syncStatus` TEXT NOT NULL, `lastModified` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        sqDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `stripe_config` (
                `id` INTEGER NOT NULL, `stripeAccountId` TEXT NOT NULL, `publishableKey` TEXT NOT NULL,
                `secretKey` TEXT NOT NULL, `isConnected` INTEGER NOT NULL, `isLiveMode` INTEGER NOT NULL,
                `autoInvoicingEnabled` INTEGER NOT NULL, `sendReceiptOnPayment` INTEGER NOT NULL,
                `biometricLockEnabled` INTEGER NOT NULL, `masterPin` TEXT NOT NULL, `companyName` TEXT NOT NULL,
                `companyEmail` TEXT NOT NULL, `companyPhone` TEXT NOT NULL, `syncStatus` TEXT NOT NULL,
                `lastModified` INTEGER NOT NULL, PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        sqDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `technicians` (
                `id` TEXT NOT NULL, `name` TEXT NOT NULL, `pin` TEXT NOT NULL, `phone` TEXT NOT NULL,
                `email` TEXT NOT NULL, `truckNumber` TEXT NOT NULL, `assignedDays` TEXT NOT NULL,
                `isActive` INTEGER NOT NULL, `isLead` INTEGER NOT NULL,
                `homeAddress` TEXT NOT NULL, `startLat` REAL, `startLon` REAL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        sqDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `chemical_inventory` (
                `id` TEXT NOT NULL, `name` TEXT NOT NULL, `category` TEXT NOT NULL,
                `quantity` REAL NOT NULL, `unit` TEXT NOT NULL, `reorderThreshold` REAL NOT NULL,
                `location` TEXT NOT NULL, `lastRestocked` INTEGER NOT NULL, PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        sqDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `water_chemistry_readings` (
                `id` TEXT NOT NULL, `userId` TEXT NOT NULL, `customerId` TEXT NOT NULL,
                `customerName` TEXT NOT NULL, `poolGallons` INTEGER NOT NULL, `poolType` TEXT NOT NULL,
                `ph` REAL NOT NULL, `freeChlorine` REAL NOT NULL, `totalAlkalinity` INTEGER NOT NULL,
                `technicianName` TEXT NOT NULL, `notes` TEXT NOT NULL, `statusSummary` TEXT NOT NULL,
                `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL,
                `syncStatus` TEXT NOT NULL, `lastModified` INTEGER NOT NULL, PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
    }

    private fun createV15Schema(sqDb: SupportSQLiteDatabase) {
        createV7Schema(sqDb)
        PoolDatabase.MIGRATION_7_8.migrate(sqDb)
        PoolDatabase.MIGRATION_8_9.migrate(sqDb)
        PoolDatabase.MIGRATION_9_10.migrate(sqDb)
        PoolDatabase.MIGRATION_10_11.migrate(sqDb)
        PoolDatabase.MIGRATION_11_12.migrate(sqDb)
        PoolDatabase.MIGRATION_12_13.migrate(sqDb)
        PoolDatabase.MIGRATION_13_14.migrate(sqDb)
        PoolDatabase.MIGRATION_14_15.migrate(sqDb)
    }
}
