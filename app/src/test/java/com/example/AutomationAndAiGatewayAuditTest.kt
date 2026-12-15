package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PoolDatabase
import com.example.data.model.AutomationActionType
import com.example.data.model.AutomationExecutionEntity
import com.example.data.model.AutomationExecutionHost
import com.example.data.model.AutomationExecutionStatus
import com.example.data.model.AutomationTriggerType
import com.example.util.AiGatewayPolicyConfig
import com.example.util.AiGatewayRequest
import com.example.util.AiModelRouteConfig
import com.example.util.AiProvider
import com.example.util.AiProviderResult
import com.example.util.AiTaskType
import com.example.util.AutomationActionExecutor
import com.example.util.AutomationEventContext
import com.example.util.AutomationExecutionOutcome
import com.example.util.AutomationScheduleConfig
import com.example.util.CentralAiGateway
import com.example.util.FeatureFlagRegistry
import com.example.util.FirebaseAiLogicProvider
import com.example.util.OperationalAutomationEngine
import com.example.util.PlatformFeatureFlag
import com.google.firebase.ai.type.Schema
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verification suite for Section 5 (Operational Automation Engine architecture)
 * and Section 6 (Central AI Gateway cumulative quota, token tracking, PII & model validation).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AutomationAndAiGatewayAuditTest {

    private lateinit var context: Context
    private lateinit var db: PoolDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, PoolDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        context.getSharedPreferences("rainbow_central_ai_gateway", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("rainbow_automation_schedule", Context.MODE_PRIVATE).edit().clear().commit()
        CentralAiGateway.resetUsageForTesting()
        FeatureFlagRegistry.setFlag(context, "tenant_rainbow_pools", PlatformFeatureFlag.MODULE_E_CENTRAL_AI_GATEWAY, true)
    }

    @After
    fun tearDown() {
        CentralAiGateway.resetUsageForTesting()
        db.close()
    }

    // -------------------------------------------------------------------------
    // Section 6 — Central AI Gateway Tests
    // -------------------------------------------------------------------------

    @Test
    fun testCentralAiGateway200RequestsEnforces150DailyCapDespite40LogRetention() = runBlocking {
        val fakeProvider = object : AiProvider {
            override val providerId: String = "test_fake_provider"
            override val displayName: String = "Test Fake Provider"
            override val usesServerSideAuthOnly: Boolean = true
            override val supportedModels: Set<String> = setOf(
                CentralAiGateway.MODEL_GEMINI_4_HYDROGEN,
                CentralAiGateway.MODEL_GEMINI_35_FLASH_LITE
            )
            var callCount = 0

            override suspend fun generate(
                modelName: String,
                promptText: String,
                imageBitmap: Bitmap?,
                responseSchema: Schema?,
                maxOutputTokens: Int
            ): AiProviderResult {
                callCount++
                return AiProviderResult(
                    text = "Diagnostic response #$callCount",
                    inputTokens = 120,
                    outputTokens = 80,
                    totalTokens = 200
                )
            }
        }

        CentralAiGateway.resetUsageForTesting(
            AiGatewayPolicyConfig(
                tenantId = "tenant_rainbow_pools",
                activeProviderId = fakeProvider.providerId,
                dailyCallLimit = 150,
                monthlySpendLimitUsd = 25.0
            )
        )

        var succeeded = 0
        var blocked = 0
        val fixedNow = 1_765_320_000_000L

        for (i in 1..200) {
            val result = CentralAiGateway.execute(
                request = AiGatewayRequest(
                    taskType = AiTaskType.GENERAL_CHAT,
                    promptText = "Pool check #$i"
                ),
                providerOverride = fakeProvider,
                nowMillis = fixedNow + i * 1000L
            )
            if (result.isSuccess) {
                succeeded++
            } else {
                blocked++
            }
        }

        assertEquals("Exactly 150 calls must succeed before the daily limit trips", 150, succeeded)
        assertEquals("Calls 151..200 MUST be blocked by the cumulative daily counter", 50, blocked)
        assertEquals("Provider must never be invoked past the 150-call cap", 150, fakeProvider.callCount)
        assertEquals("Recent display log remains bounded at 40 entries", CentralAiGateway.MAX_STORED_LOGS, CentralAiGateway.storedRecentLogCountForTesting())

        val summary = CentralAiGateway.usageSummary.value
        assertEquals("Cumulative todayCalls must equal 150 (not 40)", 150, summary.todayCalls)
        assertEquals("Cumulative monthCalls must equal 150", 150, summary.monthCalls)
        assertTrue("Daily quota must be flagged as reached", summary.isDailyQuotaReached)
        assertEquals("Cumulative input tokens must match 150 * 120", 18_000L, summary.todayInputTokens)
        assertEquals("Cumulative output tokens must match 150 * 80", 12_000L, summary.todayOutputTokens)
        assertEquals("All 150 calls should record actual token metering", 150, summary.actualTokenTrackedCalls)
        assertTrue("Token-calculated spend must be > 0", summary.monthEstimatedSpendUsd > 0.0)
    }

    @Test
    fun testCentralAiGatewayValidatesModelIdsAgainstActiveProvider() = runBlocking {
        val strictProvider = object : AiProvider {
            override val providerId: String = "strict_provider"
            override val displayName: String = "Strict Provider"
            override val usesServerSideAuthOnly: Boolean = true
            override val supportedModels: Set<String> = setOf("approved-model-v1")

            override suspend fun generate(
                modelName: String,
                promptText: String,
                imageBitmap: Bitmap?,
                responseSchema: Schema?,
                maxOutputTokens: Int
            ): AiProviderResult = AiProviderResult(text = "OK", inputTokens = 10, outputTokens = 10, totalTokens = 20)
        }
        CentralAiGateway.registerProvider(strictProvider)
        CentralAiGateway.resetUsageForTesting(
            AiGatewayPolicyConfig(
                tenantId = "tenant_rainbow_pools",
                activeProviderId = strictProvider.providerId,
                taskRoutes = AiTaskType.entries.associateWith {
                    AiModelRouteConfig(it, primaryModel = "unsupported-legacy-model", fallbackModel = "approved-model-v1")
                }
            )
        )

        val execResult = CentralAiGateway.execute(
            request = AiGatewayRequest(AiTaskType.GENERAL_CHAT, "Hello"),
            providerOverride = strictProvider
        )
        assertTrue("Unsupported configured model must be rejected before calling backend", execResult.isFailure)
        assertTrue(execResult.exceptionOrNull()?.message.orEmpty().contains("not supported"))

        val routeUpdate = CentralAiGateway.updateTaskModelRoute(
            context = context,
            taskType = AiTaskType.GENERAL_CHAT,
            primaryModel = "nonexistent-model-xyz",
            fallbackModel = "approved-model-v1"
        )
        assertTrue("updateTaskModelRoute must reject models outside provider.supportedModels", routeUpdate.isFailure)
    }

    @Test
    fun testCentralAiGatewayExpandedPiiRedactionPhotoGuardrailAndMaxOutputTokens() = runBlocking {
        val prompt = "Owner Elena Vance at 5350 Bogdonoff Dr, email elena@example.com, " +
            "phone (813) 555-0192, gate code #4412, SSN 123-45-6789, card 4111-1111-1111-1111, " +
            "routing number 021000021. Pump serial 011075."
        val (scrubbed, count) = CentralAiGateway.redactCustomerPii(
            rawPrompt = prompt,
            knownSensitiveTerms = listOf("Elena Vance")
        )

        assertTrue("At least 7 PII items must be redacted (was $count)", count >= 7)
        assertFalse(scrubbed.contains("Elena Vance"))
        assertFalse(scrubbed.contains("5350 Bogdonoff Dr"))
        assertFalse(scrubbed.contains("elena@example.com"))
        assertFalse(scrubbed.contains("555-0192"))
        assertFalse(scrubbed.contains("#4412"))
        assertFalse(scrubbed.contains("123-45-6789"))
        assertFalse(scrubbed.contains("4111-1111-1111-1111"))
        assertFalse(scrubbed.contains("021000021"))
        assertTrue("Technical pump serial must remain intact", scrubbed.contains("011075"))

        // Verify unstructured maxOutputTokens clamping and photo privacy guardrail forwarding
        val firebaseProvider = FirebaseAiLogicProvider()
        assertEquals(256, firebaseProvider.clampMaxOutputTokens(50))
        assertEquals(1024, firebaseProvider.clampMaxOutputTokens(1024))
        assertEquals(8192, firebaseProvider.clampMaxOutputTokens(99999))

        var capturedPrompt = ""
        var capturedMaxTokens = -1
        val capturingProvider = object : AiProvider {
            override val providerId: String = "capture_provider"
            override val displayName: String = "Capture Provider"
            override val usesServerSideAuthOnly: Boolean = true
            override val supportedModels: Set<String> = setOf(CentralAiGateway.MODEL_GEMINI_4_HYDROGEN)
            override suspend fun generate(
                modelName: String,
                promptText: String,
                imageBitmap: Bitmap?,
                responseSchema: Schema?,
                maxOutputTokens: Int
            ): AiProviderResult {
                capturedPrompt = promptText
                capturedMaxTokens = maxOutputTokens
                return AiProviderResult("Pentair IntelliFlo", inputTokens = 500, outputTokens = 50, totalTokens = 550)
            }
        }
        CentralAiGateway.resetUsageForTesting(
            AiGatewayPolicyConfig(
                tenantId = "tenant_rainbow_pools",
                activeProviderId = capturingProvider.providerId,
                redactCustomerPii = true,
                enforcePhotoPiiGuardrail = true
            )
        )
        val bmp = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        val res = CentralAiGateway.execute(
            request = AiGatewayRequest(
                taskType = AiTaskType.EQUIPMENT_DATA_PLATE,
                promptText = "Read plate at 742 Evergreen Terrace",
                imageBitmap = bmp,
                maxOutputTokens = 768
            ),
            providerOverride = capturingProvider
        )
        assertTrue(res.isSuccess)
        assertTrue("Photo privacy guardrail prefix must be applied when image is attached", capturedPrompt.contains("[PRIVACY GUARDRAIL]"))
        assertFalse("Street address must be redacted even on photo requests", capturedPrompt.contains("742 Evergreen Terrace"))
        assertEquals(768, capturedMaxTokens)
        assertTrue(res.getOrThrow().photoPrivacyApplied)
        assertEquals(1, CentralAiGateway.usageSummary.value.photoPrivacyGuardrailCount)
    }

    @Test
    fun testCentralAiGatewayCloudUsageMergePreventsCrossDeviceRegression() {
        val now = System.currentTimeMillis()
        CentralAiGateway.initialize(context, "tenant_sync_test")
        CentralAiGateway.mergeCloudPolicyAndUsage(
            context = context,
            tenantId = "tenant_sync_test",
            policyData = mapOf(
                "dailyCallLimit" to 120,
                "monthlySpendLimitUsd" to 18.5,
                "redactCustomerPii" to true
            ),
            usageData = mapOf(
                "dayKey" to com.example.util.AiCumulativeCounters.currentDayKey(now),
                "monthKey" to com.example.util.AiCumulativeCounters.currentMonthKey(now),
                "todayCalls" to 88,
                "monthCalls" to 310,
                "monthSpendUsd" to 6.75,
                "monthInputTokens" to 150_000L,
                "monthOutputTokens" to 42_000L
            ),
            nowMillis = now
        )
        assertEquals(120, CentralAiGateway.policy.value.dailyCallLimit)
        assertEquals(88, CentralAiGateway.usageSummary.value.todayCalls)
        assertEquals(310, CentralAiGateway.usageSummary.value.monthCalls)
        assertEquals(6.75, CentralAiGateway.usageSummary.value.monthEstimatedSpendUsd, 0.001)
    }

    // -------------------------------------------------------------------------
    // Section 5 / Priority 1 — Hardened Operational Automation Engine Tests
    // -------------------------------------------------------------------------

    @Test
    fun testRuleEvaluationSeparatedFromExecutionAndRequiresRunningLeaseBeforeSucceeded() {
        val tenantId = "tenant_rainbow_pools"
        val rules = OperationalAutomationEngine.defaultStarterRules(tenantId)
        val qaEvent = AutomationEventContext(
            triggerType = AutomationTriggerType.QA_EXCEPTION_DETECTED,
            targetEntityId = "rep_qa_1",
            targetEntityName = "Sunrise Estates",
            severity = "WARNING",
            detailSummary = "Missing gate latch photo",
            dayBucket = "2026-12-09"
        )

        val candidates = OperationalAutomationEngine.evaluateEvent(
            tenantId = tenantId,
            rules = rules,
            event = qaEvent
        )
        assertEquals(1, candidates.size)
        val queued = candidates.first()
        assertFalse("QA Admin Alert is non-sensitive", queued.requiresAuthorization)
        assertEquals(
            "Non-sensitive rule evaluation MUST start in QUEUED, never directly SUCCEEDED",
            AutomationExecutionStatus.QUEUED,
            queued.status
        )
        assertTrue(
            "Deterministic cross-device ID must use aex_ SHA-256 prefix",
            queued.id.startsWith("aex_") && queued.id.length == 36
        )

        // Attempting to mark SUCCEEDED directly from QUEUED without RUNNING + claimToken must fail
        var skippedLifecycleFailed = false
        try {
            OperationalAutomationEngine.markSucceeded(queued, "fake_token", "Worker", "Skipped")
        } catch (_: IllegalArgumentException) {
            skippedLifecycleFailed = true
        }
        assertTrue("Cannot jump directly from QUEUED to SUCCEEDED without RUNNING lease", skippedLifecycleFailed)

        val running = OperationalAutomationEngine.beginRunningWithLease(
            execution = queued,
            workerId = "WorkerA",
            executionHost = AutomationExecutionHost.ANDROID_WORKMANAGER,
            isAdminAuthorization = false,
            nowMillis = 10_000L
        )
        assertEquals(AutomationExecutionStatus.RUNNING, running.status)
        assertTrue(running.claimToken.isNotBlank())

        // Wrong claimToken must be rejected
        var wrongTokenRejected = false
        try {
            OperationalAutomationEngine.markSucceeded(running, "wrong_token", "WorkerB", "Hijacked")
        } catch (_: IllegalArgumentException) {
            wrongTokenRejected = true
        }
        assertTrue("Mismatched claimToken must be rejected", wrongTokenRejected)

        val succeeded = OperationalAutomationEngine.markSucceeded(
            runningExecution = running,
            claimToken = running.claimToken,
            actor = "WorkerA",
            resultSummary = "Alert persisted",
            nowMillis = 12_000L
        )
        assertEquals(AutomationExecutionStatus.SUCCEEDED, succeeded.status)
        assertEquals("", succeeded.claimToken)
        val auditEvents = OperationalAutomationEngine.parseAuditLog(succeeded.auditLogJson).map { it.event }
        assertEquals(
            listOf("EVALUATED_QUEUED", "LEASE_CLAIMED_RUNNING", "ACTION_SUCCEEDED"),
            auditEvents
        )
    }

    @Test
    fun testExecutorPreservesImmutableRetryHistoryAcrossFailuresAndEventualSuccess() = runBlocking {
        val dao = db.automationDao()
        val tenantId = "tenant_retry_history"
        val rules = OperationalAutomationEngine.defaultStarterRules(tenantId)
        val executor = AutomationActionExecutor(automationDao = dao)

        val qaEvent = AutomationEventContext(
            triggerType = AutomationTriggerType.QA_EXCEPTION_DETECTED,
            targetEntityId = "rep_retry_1",
            targetEntityName = "Crystal Cove HOA",
            severity = "HIGH",
            detailSummary = "Free chlorine 0.0 ppm",
            dayBucket = "2026-12-09"
        )
        val candidates = OperationalAutomationEngine.evaluateEvent(tenantId, rules, qaEvent, nowMillis = 1_000L)
        val enqueued = executor.enqueueEvaluatedCandidates(candidates)
        assertEquals(1, enqueued.size)
        val exec = enqueued.first()
        assertEquals(AutomationExecutionStatus.QUEUED, exec.status)

        // Attempt 1: actionHandler fails -> must transition to RETRYING (never SUCCEEDED)
        val outcome1 = executor.execute(
            execution = exec,
            workerId = "Worker-1",
            executionHost = AutomationExecutionHost.ANDROID_WORKMANAGER,
            isAdminAuthorized = false,
            nowMillis = 2_000L
        ) { runningExec ->
            // While inside handler, DB status MUST be RUNNING (never SUCCEEDED)
            val inFlight = dao.getExecutionById(tenantId, runningExec.id)
            assertEquals(AutomationExecutionStatus.RUNNING, inFlight?.status)
            throw IllegalStateException("Transient Firestore timeout #1")
        }
        assertTrue(outcome1 is AutomationExecutionOutcome.RetryScheduled)
        val afterAttempt1 = dao.getExecutionById(tenantId, exec.id)!!
        assertEquals(AutomationExecutionStatus.RETRYING, afterAttempt1.status)
        assertEquals(1, afterAttempt1.retryCount)
        assertNotNull(afterAttempt1.nextRetryAtMillis)

        // Attempt 2: fails again -> RETRYING with retryCount = 2
        val outcome2 = executor.execute(
            execution = afterAttempt1,
            workerId = "Worker-2",
            executionHost = AutomationExecutionHost.ANDROID_WORKMANAGER,
            isAdminAuthorized = false,
            nowMillis = 400_000L
        ) {
            throw IllegalStateException("Transient gateway 503 #2")
        }
        assertTrue(outcome2 is AutomationExecutionOutcome.RetryScheduled)
        val afterAttempt2 = dao.getExecutionById(tenantId, exec.id)!!
        assertEquals(AutomationExecutionStatus.RETRYING, afterAttempt2.status)
        assertEquals(2, afterAttempt2.retryCount)

        // Attempt 3: succeeds -> SUCCEEDED while preserving Attempts 1, 2, AND 3
        val outcome3 = executor.execute(
            execution = afterAttempt2,
            workerId = "CloudScheduler",
            executionHost = AutomationExecutionHost.CLOUD_FUNCTION,
            isAdminAuthorized = false,
            nowMillis = 1_500_000L
        ) {
            "Admin QA alert delivered on attempt #3"
        }
        assertTrue(outcome3 is AutomationExecutionOutcome.Succeeded)
        val finalExec = dao.getExecutionById(tenantId, exec.id)!!
        assertEquals(AutomationExecutionStatus.SUCCEEDED, finalExec.status)

        // Verify immutable Room table preserved all 3 attempts without overwriting any prior attempt
        val dbAttempts = dao.getAttemptsForExecution(tenantId, exec.id)
        assertEquals("Room automation_execution_attempts must preserve all 3 attempts", 3, dbAttempts.size)
        assertEquals(1, dbAttempts[0].attemptNumber)
        assertEquals(AutomationExecutionStatus.RETRYING, dbAttempts[0].outcomeStatus)
        assertTrue(dbAttempts[0].errorMessage.contains("timeout #1"))
        assertEquals(2, dbAttempts[1].attemptNumber)
        assertEquals(AutomationExecutionStatus.RETRYING, dbAttempts[1].outcomeStatus)
        assertTrue(dbAttempts[1].errorMessage.contains("503 #2"))
        assertEquals(3, dbAttempts[2].attemptNumber)
        assertEquals(AutomationExecutionStatus.SUCCEEDED, dbAttempts[2].outcomeStatus)
        assertEquals(AutomationExecutionHost.CLOUD_FUNCTION, dbAttempts[2].executionHost)
        assertEquals("Admin QA alert delivered on attempt #3", dbAttempts[2].resultSummary)

        // Verify JSON history also preserved all 3 attempts
        val jsonAttempts = OperationalAutomationEngine.parseAttemptHistory(finalExec.attemptHistoryJson)
        assertEquals(3, jsonAttempts.size)
        assertEquals(3, jsonAttempts.map { it.claimToken }.toSet().size)

        // Re-running a terminal SUCCEEDED execution MUST be skipped with zero duplicate side-effects
        var sideEffectRan = false
        val rerun = executor.execute(
            execution = finalExec,
            workerId = "Worker-Dup",
            isAdminAuthorized = false,
            nowMillis = 2_000_000L
        ) {
            sideEffectRan = true
            "Should never run"
        }
        assertTrue(rerun is AutomationExecutionOutcome.SkippedAlreadyClaimedOrFinal)
        assertFalse("Terminal SUCCEEDED execution must never run again", sideEffectRan)
    }

    @Test
    fun testCrossDeviceDeduplicationExpiredLeaseRecoveryAuthorizationAndCancellation() = runBlocking {
        val dao = db.automationDao()
        val tenantId = "tenant_cross_device"
        val rules = OperationalAutomationEngine.defaultStarterRules(tenantId)

        // 1. Cross-device deterministic ID: Device A and Device B produce the EXACT same ID
        val event = AutomationEventContext(
            triggerType = AutomationTriggerType.SERVICE_REPORT_SAVED,
            targetEntityId = "cust_psi_99",
            targetEntityName = "Bayside Pool",
            numericMetric = 30.0,
            detailSummary = "Filter pressure 30 PSI",
            dayBucket = "2026-12-09"
        )
        val deviceACandidate = OperationalAutomationEngine.evaluateEvent(tenantId, rules, event).single()
        val deviceBCandidate = OperationalAutomationEngine.evaluateEvent(tenantId, rules, event).single()
        assertEquals("Both devices must derive identical deterministic execution IDs", deviceACandidate.id, deviceBCandidate.id)
        assertEquals(AutomationExecutionStatus.AWAITING_APPROVAL, deviceACandidate.status)

        // Simulate shared cloud registry preventing Device B from executing what Device A already claimed
        val cloudClaimedIds = mutableSetOf<String>()
        val deviceAExecutor = AutomationActionExecutor(
            automationDao = dao,
            distributedClaimAcquirer = { exec -> cloudClaimedIds.add(exec.id) }
        )
        val deviceBExecutor = AutomationActionExecutor(
            automationDao = dao,
            distributedClaimAcquirer = { exec -> cloudClaimedIds.add(exec.id) }
        )

        assertEquals(1, deviceAExecutor.enqueueEvaluatedCandidates(listOf(deviceACandidate)).size)
        assertEquals(0, deviceBExecutor.enqueueEvaluatedCandidates(listOf(deviceBCandidate)).size)

        // 2. Non-Admin attempting to execute sensitive action MUST be rejected
        var unauthorizedSideEffect = false
        val unauthOutcome = deviceAExecutor.execute(
            execution = deviceACandidate,
            workerId = "Tech-Bob",
            isAdminAuthorized = false,
            nowMillis = 50_000L
        ) {
            unauthorizedSideEffect = true
            "Unauthorized work order"
        }
        assertTrue("Non-Admin must be rejected for sensitive actions", unauthOutcome is AutomationExecutionOutcome.RejectedUnauthorized)
        assertFalse(unauthorizedSideEffect)

        // 3. Admin executes on Device A -> succeeds; Device B attempting same ID is blocked by distributed claim
        val adminOutcomeA = deviceAExecutor.execute(
            execution = deviceACandidate,
            workerId = "Admin-Robert",
            isAdminAuthorized = true,
            nowMillis = 60_000L
        ) { "Work order WO-77 created" }
        assertTrue(adminOutcomeA is AutomationExecutionOutcome.Succeeded)

        val dupOutcomeB = deviceBExecutor.execute(
            execution = deviceBCandidate,
            workerId = "Admin-Backup",
            isAdminAuthorized = true,
            nowMillis = 61_000L
        ) { "Duplicate work order" }
        assertTrue("Device B must be prevented from duplicate execution", dupOutcomeB is AutomationExecutionOutcome.SkippedAlreadyClaimedOrFinal)

        // 4. Expired RUNNING lease recovery: crashed worker leaves RUNNING row whose lease expired -> new worker recovers it
        val crashedExec = AutomationExecutionEntity(
            id = OperationalAutomationEngine.deterministicExecutionId(tenantId, "crash_recovery_key"),
            tenantId = tenantId,
            ruleId = "rule_qa",
            ruleName = "QA Alert",
            triggerType = AutomationTriggerType.QA_EXCEPTION_DETECTED,
            actionType = AutomationActionType.CREATE_ADMIN_ALERT,
            targetEntityId = "rep_crash_1",
            targetEntityName = "Oak Ridge",
            idempotencyKey = "crash_recovery_key",
            status = AutomationExecutionStatus.RUNNING,
            requiresAuthorization = false,
            claimToken = "clm_crashed_worker",
            claimedBy = "CrashedWorker",
            claimedAtMillis = 10_000L,
            leaseExpiresAtMillis = 20_000L,
            createdAtMillis = 9_000L,
            lastModified = 10_000L
        )
        dao.insertExecution(crashedExec)

        // Before lease expires (t = 15_000L), recovery must be blocked
        val plainExecutor = AutomationActionExecutor(automationDao = dao)
        val activeLeaseResult = plainExecutor.execute(
            execution = crashedExec,
            workerId = "RecoveryWorker",
            isAdminAuthorized = false,
            nowMillis = 15_000L
        ) { "Should not run while lease active" }
        assertTrue("Active lease must not be stolen before expiration", activeLeaseResult is AutomationExecutionOutcome.SkippedAlreadyClaimedOrFinal)

        // After lease expires (t = 25_000L), due query finds it and RecoveryWorker takes over and succeeds
        val dueRecoverable = dao.getDueRetryOrExpiredLeaseExecutions(tenantId, nowMillis = 25_000L)
        assertTrue("Expired RUNNING lease must appear in due recovery query", dueRecoverable.any { it.id == crashedExec.id })
        val recovered = plainExecutor.execute(
            execution = crashedExec,
            workerId = "RecoveryWorker",
            isAdminAuthorized = false,
            nowMillis = 25_000L
        ) { "Recovered orphaned execution cleanly" }
        assertTrue("Expired lease must be recoverable by healthy worker", recovered is AutomationExecutionOutcome.Succeeded)

        // 5. Cancellation: non-Admin cannot cancel sensitive execution; Admin cancels cleanly -> CANCELLED
        val cancelTarget = deviceACandidate.copy(
            id = OperationalAutomationEngine.deterministicExecutionId(tenantId, "cancel_test_key"),
            idempotencyKey = "cancel_test_key",
            status = AutomationExecutionStatus.AWAITING_APPROVAL
        )
        dao.insertExecution(cancelTarget)

        val nonAdminCancel = plainExecutor.cancel(cancelTarget, "Tech-Bob", "Try cancel", isAdminActor = false)
        assertTrue("Non-Admin must not cancel sensitive automation", nonAdminCancel.isFailure)

        val adminCancel = plainExecutor.cancel(cancelTarget, "Admin-Robert", "Duplicate customer request", isAdminActor = true)
        assertTrue(adminCancel.isSuccess)
        assertEquals(AutomationExecutionStatus.CANCELLED, dao.getExecutionById(tenantId, cancelTarget.id)?.status)
    }

    @Test
    fun testAtomicRoomIdempotencyClaimsWorkBeyond500RowsAndPreventConcurrentDoubleClaim() = runBlocking {
        val dao = db.automationDao()
        val tenantId = "tenant_scale_test"

        // Insert 550 historical execution records (exceeding the old 500-row scan limit)
        val seedExecs = (1..550).map { idx ->
            AutomationExecutionEntity(
                id = "aex_seed_$idx",
                tenantId = tenantId,
                ruleId = "rule_1",
                ruleName = "Rule 1",
                triggerType = AutomationTriggerType.INVOICE_OVERDUE,
                actionType = AutomationActionType.QUEUE_CUSTOMER_NOTIFICATION,
                targetEntityId = "inv_$idx",
                targetEntityName = "Customer $idx",
                idempotencyKey = "rule_1__inv_${idx}__2026-12-09",
                status = AutomationExecutionStatus.AWAITING_APPROVAL,
                createdAtMillis = 1_700_000_000_000L + idx * 1000L
            )
        }
        val seedResults = dao.tryClaimExecutions(seedExecs)
        assertEquals(550, seedResults.count { it >= 0L })

        // Attempt to re-claim the VERY FIRST (oldest, outside latest 500 window!) execution key
        val duplicateOfOldest = seedExecs.first().copy(id = "aex_dup_new_id")
        val duplicateClaimRowId = dao.tryClaimExecution(duplicateOfOldest)
        assertEquals(
            "Authoritative Room unique index MUST reject duplicate even beyond 500 rows",
            -1L,
            duplicateClaimRowId
        )
        assertTrue(dao.hasExecutionForIdempotencyKey(tenantId, seedExecs.first().idempotencyKey))

        // Verify atomic lease acquisition allows only ONE worker to claim a QUEUED execution
        val queued = AutomationExecutionEntity(
            id = "aex_cas_1",
            tenantId = tenantId,
            ruleId = "rule_qa",
            ruleName = "QA Alert",
            triggerType = AutomationTriggerType.QA_EXCEPTION_DETECTED,
            actionType = AutomationActionType.CREATE_ADMIN_ALERT,
            targetEntityId = "rep_99",
            targetEntityName = "Palm Villa",
            idempotencyKey = "rule_qa__rep_99__2026-12-09",
            status = AutomationExecutionStatus.QUEUED,
            requiresAuthorization = false
        )
        assertTrue(dao.tryClaimExecution(queued) >= 0L)

        val w1 = OperationalAutomationEngine.beginRunningWithLease(queued, "Worker-1", nowMillis = 10_000L)
        val w2 = OperationalAutomationEngine.beginRunningWithLease(queued, "Worker-2", nowMillis = 10_000L)

        val worker1Won = dao.tryAcquireExecutionLease(
            tenantId = tenantId,
            id = queued.id,
            allowedSourceStatuses = listOf(AutomationExecutionStatus.QUEUED),
            claimToken = w1.claimToken,
            claimedBy = w1.claimedBy,
            claimedAtMillis = w1.claimedAtMillis ?: 10_000L,
            leaseExpiresAtMillis = w1.leaseExpiresAtMillis ?: 310_000L,
            executionHost = w1.executionHost,
            authorizedBy = w1.authorizedBy,
            authorizedAtMillis = w1.authorizedAtMillis,
            auditLogJson = w1.auditLogJson,
            resultSummary = w1.resultSummary,
            lastModified = w1.lastModified
        )
        val worker2Won = dao.tryAcquireExecutionLease(
            tenantId = tenantId,
            id = queued.id,
            allowedSourceStatuses = listOf(AutomationExecutionStatus.QUEUED),
            claimToken = w2.claimToken,
            claimedBy = w2.claimedBy,
            claimedAtMillis = w2.claimedAtMillis ?: 10_000L,
            leaseExpiresAtMillis = w2.leaseExpiresAtMillis ?: 310_000L,
            executionHost = w2.executionHost,
            authorizedBy = w2.authorizedBy,
            authorizedAtMillis = w2.authorizedAtMillis,
            auditLogJson = w2.auditLogJson,
            resultSummary = w2.resultSummary,
            lastModified = w2.lastModified
        )
        assertEquals("First worker must win atomic lease claim", 1, worker1Won)
        assertEquals("Second concurrent worker must lose atomic lease claim", 0, worker2Won)

        // Verify per-tenant independent schedule configuration persistence
        AutomationScheduleConfig.save(context, "tenant_alpha", 1)
        AutomationScheduleConfig.save(context, "tenant_beta", 24)
        assertEquals(1, AutomationScheduleConfig.load(context, "tenant_alpha").intervalHours)
        assertEquals(24, AutomationScheduleConfig.load(context, "tenant_beta").intervalHours)
        assertNotNull(dao.getExecutionById(tenantId, queued.id))
    }
}
