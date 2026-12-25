package com.example.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.TechnicianTrainingProgress
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CloudAcademySyncClientTest {

    @Test
    fun endpointUrls_matchProductionProjectAndRegionContract() {
        assertEquals(
            "https://us-central1-gen-lang-client-0208933751.cloudfunctions.net/submitAcademyQuizAttempt",
            CloudAcademySyncClient.endpointUrl(CloudAcademySyncClient.FN_SUBMIT_ACADEMY_QUIZ)
        )
        assertEquals(
            "https://us-central1-gen-lang-client-0208933751.cloudfunctions.net/acknowledgeSafetyProcedure",
            CloudAcademySyncClient.endpointUrl(CloudAcademySyncClient.FN_ACK_SAFETY_PROCEDURE)
        )
    }

    @Test
    fun requestPayloads_useFirebaseCallableDataEnvelopeWithOperationIdAndCurriculumVersion() {
        val quizJson = JSONObject(
            CloudAcademySyncClient.buildQuizAttemptRequestJson(
                tenantId = "tenant_rainbow_pools",
                moduleId = "mod_water_chem_lsi",
                answers = mapOf("q_lsi_1" to 1, "q_lsi_2" to 1, "q_lsi_3" to 2),
                operationId = "quiz_op_abc12345",
                curriculumVersion = "v2.0"
            )
        )
        val quizData = quizJson.getJSONObject("data")
        assertEquals("tenant_rainbow_pools", quizData.getString("tenantId"))
        assertEquals("mod_water_chem_lsi", quizData.getString("moduleId"))
        assertEquals("quiz_op_abc12345", quizData.getString("operationId"))
        assertEquals("v2.0", quizData.getString("curriculumVersion"))
        assertEquals(1, quizData.getJSONObject("answers").getInt("q_lsi_1"))
        assertEquals(2, quizData.getJSONObject("answers").getInt("q_lsi_3"))

        val ackJson = JSONObject(
            CloudAcademySyncClient.buildSafetyAckRequestJson(
                tenantId = "tenant_rainbow_pools",
                procedureId = "safe_muriatic_acid",
                operationId = "sack_op_xyz67890",
                curriculumVersion = "v2.0"
            )
        )
        val ackData = ackJson.getJSONObject("data")
        assertEquals("tenant_rainbow_pools", ackData.getString("tenantId"))
        assertEquals("safe_muriatic_acid", ackData.getString("procedureId"))
        assertEquals("sack_op_xyz67890", ackData.getString("operationId"))
        assertEquals("v2.0", ackData.getString("curriculumVersion"))
    }

    @Test
    fun parseResponses_handlesAuthoritativeSuccessIdempotentReplayAndCallableErrors() {
        val rawSuccess = """
            {
              "result": {
                "ok": true,
                "syncStatus": "CONFIRMED_SERVER",
                "authoritative": true,
                "idempotentReplay": true,
                "operationId": "quiz_op_abc12345",
                "tenantId": "tenant_rainbow_pools",
                "technicianId": "uid_abc123",
                "technicianName": "Alex Rivera",
                "moduleId": "mod_water_chem_lsi",
                "curriculumVersion": "v2.0",
                "attemptId": "att_server_99",
                "scorePercent": 100,
                "bestQuizScorePercent": 100,
                "correctCount": 3,
                "totalQuestions": 3,
                "passThresholdPercent": 80,
                "passed": true,
                "alreadyCertified": false,
                "certificateCode": "RPTA-CORE-MLSI-AR-BEEF01",
                "completedAtMillis": 1766620000000
              }
            }
        """.trimIndent()
        val parsed = CloudAcademySyncClient.parseQuizAttemptResponse(rawSuccess).getOrThrow()
        assertEquals(CloudAcademySyncClient.SYNC_STATUS_CONFIRMED_FIREBASE, parsed.syncStatus)
        assertEquals("uid_abc123", parsed.technicianId)
        assertEquals("quiz_op_abc12345", parsed.operationId)
        assertEquals("RPTA-CORE-MLSI-AR-BEEF01", parsed.certificateCode)
        assertTrue(parsed.passed)
        assertTrue(parsed.authoritative)
        assertTrue(parsed.idempotentReplay)

        val rawError = """
            {
              "error": {
                "status": "PERMISSION_DENIED",
                "message": "User is not an active member of this tenant."
              }
            }
        """.trimIndent()
        val errRes = CloudAcademySyncClient.parseQuizAttemptResponse(rawError)
        assertTrue(errRes.isFailure)
        val ex = errRes.exceptionOrNull() as CloudAcademySyncClient.CloudFunctionCallException
        assertEquals("PERMISSION_DENIED", ex.statusCode)
        assertTrue(ex.isPermanentRejection)
    }

    @Test
    fun mergeProgressRecords_promotesFirebaseAuthorityStripsUnverifiedLocalCertsAndIsolatesTenants() {
        val localPending = TechnicianTrainingProgress(
            id = "prog_t1_tech002_mod_lsi",
            tenantId = "tenant_a",
            technicianId = "tech_002",
            technicianName = "Alex Rivera",
            moduleId = "mod_water_chem_lsi",
            attemptId = "att_local",
            bestQuizScorePercent = 80,
            passed = true,
            passedAtMillis = 1000L,
            completedAtMillis = 1000L,
            certificateCode = "LOCAL-CERT-1",
            syncStatus = CloudAcademySyncClient.SYNC_STATUS_PENDING_CLOUD
        )
        val localUnverifiedOtherModule = TechnicianTrainingProgress(
            id = "prog_t1_tech002_mod_vsp",
            tenantId = "tenant_a",
            technicianId = "tech_002",
            technicianName = "Alex Rivera",
            moduleId = "mod_vsp_hydraulics",
            attemptId = "att_local_2",
            bestQuizScorePercent = 100,
            passed = true,
            passedAtMillis = 1500L,
            completedAtMillis = 1500L,
            certificateCode = "FORGED-LOCAL-CERT",
            syncStatus = CloudAcademySyncClient.SYNC_STATUS_PRACTICE_COMPLETED
        )
        val wrongTenantRecord = TechnicianTrainingProgress(
            id = "prog_other",
            tenantId = "tenant_b",
            technicianId = "tech_002",
            technicianName = "Alex Rivera",
            moduleId = "mod_water_chem_lsi",
            bestQuizScorePercent = 100,
            passed = true,
            syncStatus = CloudAcademySyncClient.SYNC_STATUS_CONFIRMED_FIREBASE
        )
        val remoteConfirmed = TechnicianTrainingProgress(
            id = "prog_server_hash",
            tenantId = "tenant_a",
            technicianId = "uid_firebase_alex",
            technicianName = "Alex Rivera",
            moduleId = "mod_water_chem_lsi",
            attemptId = "att_server_1",
            bestQuizScorePercent = 100,
            passed = true,
            passedAtMillis = 2000L,
            completedAtMillis = 2000L,
            certificateCode = "RPTA-CORE-MLSI-AR-999999",
            syncStatus = "CONFIRMED_SERVER"
        )

        val merged = CloudAcademySyncClient.mergeProgressRecords(
            local = listOf(localPending, localUnverifiedOtherModule, wrongTenantRecord),
            remote = listOf(remoteConfirmed),
            targetTenantId = "tenant_a",
            linkedLocalTechId = "tech_002",
            linkedAuthUid = "uid_firebase_alex"
        )

        assertEquals(2, merged.size)
        val lsi = merged.first { it.moduleId == "mod_water_chem_lsi" }
        assertEquals("tenant_a", lsi.tenantId)
        assertEquals("uid_firebase_alex", lsi.technicianId)
        assertEquals(CloudAcademySyncClient.SYNC_STATUS_CONFIRMED_FIREBASE, lsi.syncStatus)
        assertEquals("RPTA-CORE-MLSI-AR-999999", lsi.certificateCode)
        assertEquals(100, lsi.bestQuizScorePercent)
        assertTrue(TrainingAcademyEngine.isAuthoritativelyCertified(lsi))

        // Local practice/provisional record MUST have forged passed/certificate stripped until Firebase confirms
        val vsp = merged.first { it.moduleId == "mod_vsp_hydraulics" }
        assertFalse("Unconfirmed local record must not carry passed=true", vsp.passed)
        assertEquals("Unconfirmed local record must not carry certificateCode", "", vsp.certificateCode)
        assertFalse(TrainingAcademyEngine.isAuthoritativelyCertified(vsp))
    }

    @Test
    fun gradePracticeQuiz_neverMintsAuthoritativeCertificateCode() {
        val module = TrainingAcademyEngine.MODULES.first()
        val perfectAnswers = module.quiz.associate { it.id to it.correctIndex }
        val practice = TrainingAcademyEngine.gradePracticeQuiz(module, perfectAnswers)
        assertTrue(practice.passed)
        assertEquals(100, practice.scorePercent)
        assertEquals("Practice grading must never mint a certificate code", "", practice.certificateCode)
    }

    @Test
    fun trainingAcademyEngine_matchesLinkedAuthUidForProgressAndSafetyWithoutCrossLeak() {
        val cloudRecord = TechnicianTrainingProgress(
            id = "prog_cloud_1",
            tenantId = "tenant_rainbow_pools",
            technicianId = "uid_alex_99",
            technicianName = "Alex Rivera",
            moduleId = "mod_water_chem_lsi",
            bestQuizScorePercent = 100,
            passed = true,
            certificateCode = "RPTA-SERVER-01",
            syncStatus = CloudAcademySyncClient.SYNC_STATUS_CONFIRMED_FIREBASE
        )

        assertTrue(
            TrainingAcademyEngine.matchesTechnician(
                record = cloudRecord,
                technicianName = "Alex Rivera",
                technicianId = "tech_002",
                tenantId = "tenant_rainbow_pools",
                linkedAuthUid = "uid_alex_99"
            )
        )
        assertFalse(
            TrainingAcademyEngine.matchesTechnician(
                record = cloudRecord,
                technicianName = "Alex Rivera",
                technicianId = "tech_003",
                tenantId = "tenant_rainbow_pools",
                linkedAuthUid = ""
            )
        )

        val acks = mapOf("tenant_rainbow_pools::uid_alex_99::safe_muriatic_acid" to 1766620123456L)
        assertNotNull(
            TrainingAcademyEngine.getSafetyAckTimestamp(
                safetyAcknowledgments = acks,
                procedureId = "safe_muriatic_acid",
                technicianName = "Alex Rivera",
                technicianId = "tech_002",
                tenantId = "tenant_rainbow_pools",
                linkedAuthUid = "uid_alex_99"
            )
        )
        assertNull(
            TrainingAcademyEngine.getSafetyAckTimestamp(
                safetyAcknowledgments = acks,
                procedureId = "safe_muriatic_acid",
                technicianName = "Another Tech",
                technicianId = "tech_other",
                tenantId = "tenant_rainbow_pools",
                linkedAuthUid = ""
            )
        )
    }

    @Test
    fun pendingAcademySyncQueue_enforcesStrictActorIsolationAndProvisionalQuarantineAcrossAccountSwitch() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val tenant = "tenant_actor_isolation_test"

        // Tech A queues quiz + safety ack offline with verified Firebase actorUid
        val techAQuiz = CloudAcademySyncClient.PendingAcademySyncQueue.enqueueQuiz(
            context = ctx,
            tenantId = tenant,
            moduleId = "mod_vsp_hydraulics",
            answers = mapOf("q_vsp_1" to 1, "q_vsp_2" to 1),
            techId = "tech_a",
            techName = "Alex Tech",
            actorUid = "uid_tech_a",
            operationId = "quiz_tech_a_0001",
            curriculumVersion = "v2.0",
            createdAtMillis = 1766620100000L
        )
        val techAAck = CloudAcademySyncClient.PendingAcademySyncQueue.enqueueSafetyAck(
            context = ctx,
            tenantId = tenant,
            procedureId = "safe_muriatic_acid",
            techId = "tech_a",
            techName = "Alex Tech",
            actorUid = "uid_tech_a",
            operationId = "sack_tech_a_0001",
            curriculumVersion = "v2.0",
            createdAtMillis = 1766620105000L
        )

        // Unverified offline local practice (blank actorUid) MUST remain provisional and NEVER replay under any user
        val unverifiedQuiz = CloudAcademySyncClient.PendingAcademySyncQueue.enqueueQuiz(
            context = ctx,
            tenantId = tenant,
            moduleId = "mod_water_chem_lsi",
            answers = mapOf("q_lsi_1" to 1),
            techId = "tech_offline",
            techName = "Offline Tech",
            actorUid = "",
            operationId = "quiz_unverified_0001"
        )
        assertTrue(unverifiedQuiz.isProvisionalUnverified)

        // Verify immutable metadata fields persisted accurately
        val allQuizzes = CloudAcademySyncClient.PendingAcademySyncQueue.getPendingQuizzes(ctx, tenant)
        assertEquals(2, allQuizzes.size)
        val persistedA = allQuizzes.first { it.operationId == "quiz_tech_a_0001" }
        assertEquals("uid_tech_a", persistedA.actorUid)
        assertEquals("tech_a", persistedA.localTechnicianId)
        assertEquals("Alex Tech", persistedA.localTechnicianName)
        assertEquals("v2.0", persistedA.curriculumVersion)
        assertEquals(1766620100000L, persistedA.createdAtMillis)

        // Account switch: Tech B signs in -> MUST receive ZERO operations belonging to Tech A or unverified actor
        assertTrue(
            "Tech B must NEVER replay Tech A's or unverified pending quizzes",
            CloudAcademySyncClient.PendingAcademySyncQueue.getPendingQuizzesForActor(ctx, tenant, "uid_tech_b").isEmpty()
        )
        assertTrue(
            "Tech B must NEVER replay Tech A's pending safety acks",
            CloudAcademySyncClient.PendingAcademySyncQueue.getPendingSafetyAcksForActor(ctx, tenant, "uid_tech_b").isEmpty()
        )
        assertFalse(CloudAcademySyncClient.isReplayEligibleForActor("", "uid_tech_b"))
        assertFalse(CloudAcademySyncClient.isReplayEligibleForActor("uid_tech_a", "uid_tech_b"))
        assertTrue(CloudAcademySyncClient.isReplayEligibleForActor("uid_tech_a", "uid_tech_a"))

        // Tech A signs back in -> ONLY Tech A's verified ops are eligible; unverified op stays quarantined
        val eligibleAQuizzes = CloudAcademySyncClient.PendingAcademySyncQueue.getPendingQuizzesForActor(ctx, tenant, "uid_tech_a")
        val eligibleAAcks = CloudAcademySyncClient.PendingAcademySyncQueue.getPendingSafetyAcksForActor(ctx, tenant, "uid_tech_a")
        assertEquals(1, eligibleAQuizzes.size)
        assertEquals(techAQuiz.operationId, eligibleAQuizzes.first().operationId)
        assertEquals(1, eligibleAAcks.size)
        assertEquals(techAAck.operationId, eligibleAAcks.first().operationId)

        // Removing by immutable operationId removes ONLY that exact operation and leaves others untouched
        CloudAcademySyncClient.PendingAcademySyncQueue.removeQuizByOperationId(ctx, tenant, techAQuiz.operationId)
        CloudAcademySyncClient.PendingAcademySyncQueue.removeSafetyAckByOperationId(ctx, tenant, techAAck.operationId)
        assertTrue(CloudAcademySyncClient.PendingAcademySyncQueue.getPendingQuizzesForActor(ctx, tenant, "uid_tech_a").isEmpty())
        assertTrue(CloudAcademySyncClient.PendingAcademySyncQueue.getPendingSafetyAcksForActor(ctx, tenant, "uid_tech_a").isEmpty())
        // Quarantined unverified op remains safely on disk for manual reconciliation
        val remaining = CloudAcademySyncClient.PendingAcademySyncQueue.getPendingQuizzes(ctx, tenant)
        assertEquals(1, remaining.size)
        assertEquals(unverifiedQuiz.operationId, remaining.first().operationId)

        // Cleanup
        CloudAcademySyncClient.PendingAcademySyncQueue.removeQuizByOperationId(ctx, tenant, unverifiedQuiz.operationId)
        assertTrue(CloudAcademySyncClient.PendingAcademySyncQueue.getPendingQuizzes(ctx, tenant).isEmpty())
    }
}
