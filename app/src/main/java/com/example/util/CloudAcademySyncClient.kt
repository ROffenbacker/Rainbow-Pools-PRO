package com.example.util

import android.content.Context
import com.example.R
import com.example.data.model.TechnicianTrainingProgress
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Authoritative Cloud Functions & Firestore synchronization client for the Rainbow Pools Training Academy.
 * Uses Firebase HTTPS Callable v1 protocol against `us-central1` on project `gen-lang-client-0208933751`
 * and reconciles authoritative `CONFIRMED_FIREBASE` records with offline local attempts.
 *
 * Security guarantees:
 * - Every queued offline operation carries an immutable operationId, tenantId, original Firebase actorUid,
 *   verified local technician identity mapping, curriculumVersion, and creation timestamp.
 * - Queued operations are NEVER replayed using a different Firebase user's auth token.
 * - Operations without a verified actorUid remain provisional until safely reconciled.
 */
object CloudAcademySyncClient {
    const val CLOUD_FUNCTIONS_REGION = "us-central1"
    const val CLOUD_FUNCTIONS_PROJECT_ID = "gen-lang-client-0208933751"
    const val FN_SUBMIT_ACADEMY_QUIZ = "submitAcademyQuizAttempt"
    const val FN_ACK_SAFETY_PROCEDURE = "acknowledgeSafetyProcedure"

    const val SYNC_STATUS_PRACTICE_COMPLETED = "PRACTICE_COMPLETED"
    const val SYNC_STATUS_SAVED_LOCAL = "SAVED_LOCAL"
    const val SYNC_STATUS_PENDING_CLOUD = "PENDING_SYNC"
    const val SYNC_STATUS_CONFIRMED_FIREBASE = "CONFIRMED_FIREBASE"
    const val SYNC_STATUS_CLOUD_FAILED = "CLOUD_VERIFICATION_FAILED"
    const val LEGACY_CONFIRMED_SERVER = "CONFIRMED_SERVER"

    private const val QUEUE_PREFS_NAME = "academy_pending_sync_v1"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val ADMIN_ROLES = setOf("COMPANY_OWNER", "COMPANY_ADMIN", "COMPANY_MANAGER")

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    fun endpointUrl(functionName: String): String =
        "https://$CLOUD_FUNCTIONS_REGION-$CLOUD_FUNCTIONS_PROJECT_ID.cloudfunctions.net/$functionName"

    fun isFirebaseConfirmedStatus(status: String): Boolean {
        val clean = status.trim()
        return clean == SYNC_STATUS_CONFIRMED_FIREBASE || clean == LEGACY_CONFIRMED_SERVER
    }

    fun normalizeFirebaseConfirmedStatus(status: String): String {
        val clean = status.trim()
        return if (isFirebaseConfirmedStatus(clean)) SYNC_STATUS_CONFIRMED_FIREBASE else clean.ifBlank { SYNC_STATUS_SAVED_LOCAL }
    }

    /**
     * Strict actor-isolation guard: a queued operation may ONLY be replayed when it was enqueued
     * with a non-blank Firebase actor UID that exactly matches the currently authenticated user.
     */
    fun isReplayEligibleForActor(operationActorUid: String, currentAuthUid: String): Boolean {
        val opUid = operationActorUid.trim()
        val curUid = currentAuthUid.trim()
        return opUid.isNotBlank() && curUid.isNotBlank() && opUid == curUid
    }

    fun newOperationId(prefix: String): String {
        val safePrefix = prefix.trim().replace(Regex("[^a-zA-Z0-9]"), "").ifBlank { "op" }.take(12)
        val suffix = java.util.UUID.randomUUID().toString().replace("-", "").take(20)
        return "op_${safePrefix}_$suffix"
    }

    data class CloudQuizSubmissionOutcome(
        val tenantId: String,
        val technicianId: String,
        val technicianName: String,
        val moduleId: String,
        val curriculumVersion: String,
        val attemptId: String,
        val operationId: String = "",
        val scorePercent: Int,
        val bestQuizScorePercent: Int,
        val correctCount: Int,
        val totalQuestions: Int,
        val passThresholdPercent: Int,
        val passed: Boolean,
        val alreadyCertified: Boolean,
        val certificateCode: String,
        val completedAtMillis: Long,
        val syncStatus: String,
        val authoritative: Boolean = true,
        val idempotentReplay: Boolean = false
    )

    data class CloudSafetyAckOutcome(
        val tenantId: String,
        val technicianId: String,
        val technicianName: String,
        val procedureId: String,
        val curriculumVersion: String,
        val ackId: String,
        val operationId: String = "",
        val acknowledgedAtMillis: Long,
        val syncStatus: String,
        val authoritative: Boolean = true,
        val idempotentReplay: Boolean = false
    )

    data class CloudAcademySnapshot(
        val tenantId: String,
        val viewerUid: String,
        val isAdmin: Boolean,
        val progressList: List<TechnicianTrainingProgress>,
        val safetyAcknowledgments: Map<String, Long>
    )

    data class PendingQuizSubmission(
        val operationId: String,
        val tenantId: String,
        val actorUid: String,
        val localTechnicianId: String,
        val localTechnicianName: String,
        val moduleId: String,
        val answers: Map<String, Int>,
        val curriculumVersion: String,
        val createdAtMillis: Long
    ) {
        val techId: String get() = localTechnicianId
        val techName: String get() = localTechnicianName
        val queuedAtMillis: Long get() = createdAtMillis
        val isProvisionalUnverified: Boolean get() = actorUid.isBlank()
    }

    data class PendingSafetyAck(
        val operationId: String,
        val tenantId: String,
        val actorUid: String,
        val localTechnicianId: String,
        val localTechnicianName: String,
        val procedureId: String,
        val curriculumVersion: String,
        val createdAtMillis: Long
    ) {
        val techId: String get() = localTechnicianId
        val techName: String get() = localTechnicianName
        val queuedAtMillis: Long get() = createdAtMillis
        val isProvisionalUnverified: Boolean get() = actorUid.isBlank()
    }

    class CloudFunctionCallException(
        val statusCode: String,
        override val message: String
    ) : Exception(message) {
        val isPermanentRejection: Boolean
            get() = statusCode in setOf(
                "INVALID_ARGUMENT",
                "NOT_FOUND",
                "PERMISSION_DENIED",
                "FAILED_PRECONDITION"
            )
    }

    fun buildQuizAttemptRequestJson(
        tenantId: String,
        moduleId: String,
        answers: Map<String, Int>,
        operationId: String = newOperationId("quiz"),
        curriculumVersion: String = TrainingAcademyEngine.CURRICULUM_VERSION
    ): String {
        val answersObj = JSONObject()
        answers.forEach { (qId, optionIdx) ->
            answersObj.put(qId, optionIdx)
        }
        val data = JSONObject()
            .put("tenantId", tenantId.trim())
            .put("moduleId", moduleId.trim())
            .put("answers", answersObj)
            .put("operationId", operationId.trim().ifBlank { newOperationId("quiz") })
            .put("curriculumVersion", curriculumVersion.trim().ifBlank { TrainingAcademyEngine.CURRICULUM_VERSION })
        return JSONObject().put("data", data).toString()
    }

    fun buildSafetyAckRequestJson(
        tenantId: String,
        procedureId: String,
        operationId: String = newOperationId("sack"),
        curriculumVersion: String = TrainingAcademyEngine.CURRICULUM_VERSION
    ): String {
        val data = JSONObject()
            .put("tenantId", tenantId.trim())
            .put("procedureId", procedureId.trim())
            .put("operationId", operationId.trim().ifBlank { newOperationId("sack") })
            .put("curriculumVersion", curriculumVersion.trim().ifBlank { TrainingAcademyEngine.CURRICULUM_VERSION })
        return JSONObject().put("data", data).toString()
    }

    fun parseQuizAttemptResponse(rawBody: String): Result<CloudQuizSubmissionOutcome> {
        return runCatching {
            val root = JSONObject(rawBody)
            if (root.has("error")) {
                val errObj = root.optJSONObject("error")
                val status = errObj?.optString("status", "UNKNOWN").orEmpty().ifBlank { "UNKNOWN" }
                val message = errObj?.optString("message", "Cloud quiz grading rejected")
                    .orEmpty().ifBlank { "Cloud quiz grading rejected" }
                throw CloudFunctionCallException(status, message)
            }
            val result = root.optJSONObject("result") ?: root
            if (!result.optBoolean("ok", true)) {
                throw CloudFunctionCallException(
                    "INTERNAL",
                    result.optString("error", "Cloud quiz grading failed")
                )
            }
            val rawSyncStatus = result.optString("syncStatus", SYNC_STATUS_CONFIRMED_FIREBASE)
                .ifBlank { SYNC_STATUS_CONFIRMED_FIREBASE }
            CloudQuizSubmissionOutcome(
                tenantId = result.optString("tenantId"),
                technicianId = result.optString("technicianId"),
                technicianName = result.optString("technicianName"),
                moduleId = result.optString("moduleId"),
                curriculumVersion = result.optString("curriculumVersion", TrainingAcademyEngine.CURRICULUM_VERSION),
                attemptId = result.optString("attemptId"),
                operationId = result.optString("operationId"),
                scorePercent = result.optInt("scorePercent", 0),
                bestQuizScorePercent = result.optInt("bestQuizScorePercent", result.optInt("scorePercent", 0)),
                correctCount = result.optInt("correctCount", 0),
                totalQuestions = result.optInt("totalQuestions", 0),
                passThresholdPercent = result.optInt("passThresholdPercent", 80),
                passed = result.optBoolean("passed", false),
                alreadyCertified = result.optBoolean("alreadyCertified", false),
                certificateCode = result.optString("certificateCode"),
                completedAtMillis = result.optLong("completedAtMillis", System.currentTimeMillis()),
                syncStatus = normalizeFirebaseConfirmedStatus(rawSyncStatus),
                authoritative = result.optBoolean("authoritative", true),
                idempotentReplay = result.optBoolean("idempotentReplay", false)
            )
        }
    }

    fun parseSafetyAckResponse(rawBody: String): Result<CloudSafetyAckOutcome> {
        return runCatching {
            val root = JSONObject(rawBody)
            if (root.has("error")) {
                val errObj = root.optJSONObject("error")
                val status = errObj?.optString("status", "UNKNOWN").orEmpty().ifBlank { "UNKNOWN" }
                val message = errObj?.optString("message", "Cloud safety acknowledgment rejected")
                    .orEmpty().ifBlank { "Cloud safety acknowledgment rejected" }
                throw CloudFunctionCallException(status, message)
            }
            val result = root.optJSONObject("result") ?: root
            if (!result.optBoolean("ok", true)) {
                throw CloudFunctionCallException(
                    "INTERNAL",
                    result.optString("error", "Cloud safety acknowledgment failed")
                )
            }
            val rawSyncStatus = result.optString("syncStatus", SYNC_STATUS_CONFIRMED_FIREBASE)
                .ifBlank { SYNC_STATUS_CONFIRMED_FIREBASE }
            CloudSafetyAckOutcome(
                tenantId = result.optString("tenantId"),
                technicianId = result.optString("technicianId"),
                technicianName = result.optString("technicianName"),
                procedureId = result.optString("procedureId"),
                curriculumVersion = result.optString("curriculumVersion", TrainingAcademyEngine.CURRICULUM_VERSION),
                ackId = result.optString("ackId"),
                operationId = result.optString("operationId"),
                acknowledgedAtMillis = result.optLong("acknowledgedAtMillis", System.currentTimeMillis()),
                syncStatus = normalizeFirebaseConfirmedStatus(rawSyncStatus),
                authoritative = result.optBoolean("authoritative", true),
                idempotentReplay = result.optBoolean("idempotentReplay", false)
            )
        }
    }

    /**
     * Reconciles local & Firestore Academy progress records within [targetTenantId], enforcing
     * Firebase `CONFIRMED_FIREBASE` authority for certification & certificate codes while bridging
     * [linkedLocalTechId] <-> [linkedAuthUid] for the active device operator.
     */
    fun mergeProgressRecords(
        local: List<TechnicianTrainingProgress>,
        remote: List<TechnicianTrainingProgress>,
        targetTenantId: String,
        linkedLocalTechId: String = "",
        linkedAuthUid: String = ""
    ): List<TechnicianTrainingProgress> {
        val cleanTenant = targetTenantId.trim()
        val cleanLocalTech = linkedLocalTechId.trim()
        val cleanAuthUid = linkedAuthUid.trim()

        fun canonicalKey(rec: TechnicianTrainingProgress): String {
            val tid = rec.tenantId.trim().ifBlank { cleanTenant }
            val rawTechId = rec.technicianId.trim()
            val unifiedTech = when {
                cleanAuthUid.isNotBlank() && (rawTechId == cleanAuthUid || (cleanLocalTech.isNotBlank() && rawTechId == cleanLocalTech)) ->
                    cleanAuthUid
                rawTechId.isNotBlank() -> rawTechId
                else -> "name:${rec.technicianName.trim().lowercase(Locale.US)}"
            }
            return "$tid|$unifiedTech|${rec.moduleId.trim()}"
        }

        val merged = linkedMapOf<String, TechnicianTrainingProgress>()

        local.forEach { rec ->
            val recTenant = rec.tenantId.trim().ifBlank { cleanTenant }
            if (cleanTenant.isNotBlank() && rec.tenantId.isNotBlank() && recTenant != cleanTenant) {
                return@forEach
            }
            val normalizedLocal = if (isFirebaseConfirmedStatus(rec.syncStatus)) {
                rec.copy(tenantId = recTenant, syncStatus = SYNC_STATUS_CONFIRMED_FIREBASE)
            } else {
                // Local/provisional records must never carry authoritative certification prior to Firebase confirmation.
                rec.copy(
                    tenantId = recTenant,
                    passed = false,
                    passedAtMillis = 0L,
                    certificateCode = "",
                    syncStatus = rec.syncStatus.ifBlank { SYNC_STATUS_SAVED_LOCAL }
                )
            }
            val key = canonicalKey(normalizedLocal)
            val existing = merged[key]
            merged[key] = if (existing == null) normalizedLocal else combineRecordPair(existing, normalizedLocal, preferredRemote = null)
        }

        remote.forEach { rec ->
            val recTenant = rec.tenantId.trim().ifBlank { cleanTenant }
            if (cleanTenant.isNotBlank() && rec.tenantId.isNotBlank() && recTenant != cleanTenant) {
                return@forEach
            }
            val confirmedRec = rec.copy(
                tenantId = recTenant,
                syncStatus = SYNC_STATUS_CONFIRMED_FIREBASE
            )
            val key = canonicalKey(confirmedRec)
            val existing = merged[key]
            merged[key] = if (existing == null) {
                confirmedRec
            } else {
                combineRecordPair(existing, confirmedRec, preferredRemote = confirmedRec)
            }
        }

        return merged.values.sortedByDescending { maxOf(it.completedAtMillis, it.passedAtMillis) }
    }

    private fun combineRecordPair(
        a: TechnicianTrainingProgress,
        b: TechnicianTrainingProgress,
        preferredRemote: TechnicianTrainingProgress?
    ): TechnicianTrainingProgress {
        val remoteWin = preferredRemote
            ?: if (isFirebaseConfirmedStatus(b.syncStatus)) b
            else if (isFirebaseConfirmedStatus(a.syncStatus)) a
            else null
        val newer = if (b.completedAtMillis >= a.completedAtMillis) b else a

        if (remoteWin != null) {
            // Firebase-confirmed record is authoritative for certification, score, and certificate code.
            return remoteWin.copy(
                tenantId = remoteWin.tenantId.ifBlank { a.tenantId.ifBlank { b.tenantId } },
                technicianId = remoteWin.technicianId.ifBlank { newer.technicianId },
                technicianName = remoteWin.technicianName.ifBlank { newer.technicianName },
                completedLessonsCount = maxOf(a.completedLessonsCount, b.completedLessonsCount),
                bestQuizScorePercent = remoteWin.bestQuizScorePercent,
                passed = remoteWin.passed,
                passedAtMillis = remoteWin.passedAtMillis,
                completedAtMillis = maxOf(remoteWin.completedAtMillis, newer.completedAtMillis),
                certificateCode = remoteWin.certificateCode,
                syncStatus = SYNC_STATUS_CONFIRMED_FIREBASE
            )
        }

        val chosenSyncStatus = when {
            a.syncStatus == SYNC_STATUS_PENDING_CLOUD || b.syncStatus == SYNC_STATUS_PENDING_CLOUD -> SYNC_STATUS_PENDING_CLOUD
            newer.syncStatus == SYNC_STATUS_CLOUD_FAILED || newer.syncStatus == "FAILED" -> SYNC_STATUS_CLOUD_FAILED
            newer.syncStatus == SYNC_STATUS_PRACTICE_COMPLETED -> SYNC_STATUS_PRACTICE_COMPLETED
            else -> newer.syncStatus.ifBlank { SYNC_STATUS_SAVED_LOCAL }
        }
        return newer.copy(
            tenantId = newer.tenantId.ifBlank { a.tenantId.ifBlank { b.tenantId } },
            completedLessonsCount = maxOf(a.completedLessonsCount, b.completedLessonsCount),
            bestQuizScorePercent = maxOf(a.bestQuizScorePercent, b.bestQuizScorePercent),
            passed = false,
            passedAtMillis = 0L,
            completedAtMillis = maxOf(a.completedAtMillis, b.completedAtMillis),
            certificateCode = "",
            syncStatus = chosenSyncStatus
        )
    }

    fun mergeSafetyAcknowledgments(
        local: Map<String, Long>,
        remote: Map<String, Long>
    ): Map<String, Long> {
        val merged = linkedMapOf<String, Long>()
        local.forEach { (k, v) -> if (v > 0L) merged[k] = v }
        remote.forEach { (k, v) ->
            if (v > 0L) {
                val existing = merged[k] ?: 0L
                merged[k] = maxOf(existing, v)
            }
        }
        return merged
    }

    suspend fun submitQuizAttempt(
        context: Context,
        tenantId: String,
        moduleId: String,
        answers: Map<String, Int>,
        operationId: String = newOperationId("quiz"),
        curriculumVersion: String = TrainingAcademyEngine.CURRICULUM_VERSION,
        expectedActorUid: String = ""
    ): Result<CloudQuizSubmissionOutcome> = withContext(Dispatchers.IO) {
        val payload = buildQuizAttemptRequestJson(
            tenantId = tenantId,
            moduleId = moduleId,
            answers = answers,
            operationId = operationId,
            curriculumVersion = curriculumVersion
        )
        invokeCallable(context, FN_SUBMIT_ACADEMY_QUIZ, payload, expectedActorUid).mapCatching { body ->
            parseQuizAttemptResponse(body).getOrThrow()
        }
    }

    suspend fun acknowledgeSafety(
        context: Context,
        tenantId: String,
        procedureId: String,
        operationId: String = newOperationId("sack"),
        curriculumVersion: String = TrainingAcademyEngine.CURRICULUM_VERSION,
        expectedActorUid: String = ""
    ): Result<CloudSafetyAckOutcome> = withContext(Dispatchers.IO) {
        val payload = buildSafetyAckRequestJson(
            tenantId = tenantId,
            procedureId = procedureId,
            operationId = operationId,
            curriculumVersion = curriculumVersion
        )
        invokeCallable(context, FN_ACK_SAFETY_PROCEDURE, payload, expectedActorUid).mapCatching { body ->
            parseSafetyAckResponse(body).getOrThrow()
        }
    }

    private suspend fun invokeCallable(
        context: Context,
        functionName: String,
        requestJson: String,
        expectedActorUid: String = ""
    ): Result<String> {
        return runCatching {
            val user = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
                ?: throw CloudFunctionCallException("UNAUTHENTICATED", "Sign in to Firebase to sync training progress")
            if (expectedActorUid.isNotBlank() && user.uid != expectedActorUid.trim()) {
                throw CloudFunctionCallException(
                    "ACTOR_MISMATCH",
                    "Authenticated Firebase account changed; refusing to replay another technician's operation"
                )
            }
            val idToken = user.getIdToken(false).await()?.token
                ?.takeIf { it.isNotBlank() }
                ?: throw CloudFunctionCallException("UNAUTHENTICATED", "Firebase ID token unavailable")
            val appCheckToken = runCatching {
                FirebaseAppCheck.getInstance().getAppCheckToken(false).await().token
            }.getOrNull()?.takeIf { it.isNotBlank() }

            val reqBuilder = Request.Builder()
                .url(endpointUrl(functionName))
                .post(requestJson.toRequestBody(JSON_MEDIA_TYPE))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer $idToken")
            if (appCheckToken != null) {
                reqBuilder.header("X-Firebase-AppCheck", appCheckToken)
            }

            httpClient.newCall(reqBuilder.build()).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    if (body.trimStart().startsWith("{")) {
                        val parsedErr = runCatching {
                            val err = JSONObject(body).optJSONObject("error")
                            val status = err?.optString("status", "HTTP_${response.code}")
                                .orEmpty().ifBlank { "HTTP_${response.code}" }
                            val msg = err?.optString("message", "HTTP ${response.code}")
                                .orEmpty().ifBlank { "HTTP ${response.code}" }
                            CloudFunctionCallException(status, msg)
                        }.getOrNull()
                        if (parsedErr != null) throw parsedErr
                    }
                    throw CloudFunctionCallException("HTTP_${response.code}", "Cloud request failed (HTTP ${response.code})")
                }
                body
            }
        }
    }

    suspend fun fetchCloudAcademyState(
        context: Context,
        tenantId: String,
        expectedActorUid: String = ""
    ): Result<CloudAcademySnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanTenant = tenantId.trim()
            require(cleanTenant.isNotBlank()) { "tenantId is required" }
            val user = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
                ?: throw CloudFunctionCallException("UNAUTHENTICATED", "Sign in to Firebase to sync training progress")
            if (expectedActorUid.isNotBlank() && user.uid != expectedActorUid.trim()) {
                throw CloudFunctionCallException("ACTOR_MISMATCH", "Authenticated Firebase account changed during sync")
            }
            val databaseId = context.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(FirebaseApp.getInstance(), databaseId)

            val memberSnap = runCatching {
                db.collection("tenants").document(cleanTenant)
                    .collection("members").document(user.uid)
                    .get().await()
            }.getOrNull()

            if (memberSnap == null || !memberSnap.exists()) {
                throw CloudFunctionCallException("PERMISSION_DENIED", "Active tenant membership not found for cloud sync")
            }
            val memberStatus = memberSnap.getString("status").orEmpty()
            val memberRole = memberSnap.getString("role").orEmpty()
            if (memberStatus != "ACTIVE") {
                throw CloudFunctionCallException("PERMISSION_DENIED", "Tenant membership is not ACTIVE")
            }
            val isAdmin = memberRole in ADMIN_ROLES

            val progressQuery = db.collection("tenants").document(cleanTenant).collection("academy_progress")
            val progressSnap = if (isAdmin) {
                progressQuery.get().await()
            } else {
                progressQuery.whereEqualTo("technicianId", user.uid).get().await()
            }

            val progressList = progressSnap.documents.mapNotNull { doc ->
                val moduleId = doc.getString("moduleId").orEmpty().trim()
                val techId = doc.getString("technicianId").orEmpty().trim()
                if (moduleId.isBlank() || techId.isBlank()) return@mapNotNull null
                val modDef = TrainingAcademyEngine.MODULES.firstOrNull { it.id == moduleId }
                val rawStatus = doc.getString("syncStatus").orEmpty().ifBlank { SYNC_STATUS_CONFIRMED_FIREBASE }
                TechnicianTrainingProgress(
                    id = doc.getString("progressId")?.ifBlank { doc.id } ?: doc.id,
                    tenantId = doc.getString("tenantId")?.ifBlank { cleanTenant } ?: cleanTenant,
                    technicianId = techId,
                    technicianName = doc.getString("technicianName").orEmpty().ifBlank { "Technician" },
                    moduleId = moduleId,
                    curriculumVersion = doc.getString("curriculumVersion")
                        ?.ifBlank { TrainingAcademyEngine.CURRICULUM_VERSION }
                        ?: TrainingAcademyEngine.CURRICULUM_VERSION,
                    attemptId = doc.getString("attemptId").orEmpty(),
                    completedLessonsCount = modDef?.keyLessons?.size ?: 0,
                    bestQuizScorePercent = (doc.getLong("bestQuizScorePercent") ?: 0L).toInt(),
                    passed = doc.getBoolean("passed") == true,
                    passedAtMillis = doc.getLong("passedAtMillis") ?: 0L,
                    completedAtMillis = doc.getLong("completedAtMillis") ?: 0L,
                    certificateCode = doc.getString("certificateCode").orEmpty(),
                    syncStatus = normalizeFirebaseConfirmedStatus(rawStatus)
                )
            }

            val safetyQuery = db.collection("tenants").document(cleanTenant).collection("safety_acknowledgments")
            val safetySnap = if (isAdmin) {
                safetyQuery.get().await()
            } else {
                safetyQuery.whereEqualTo("technicianId", user.uid).get().await()
            }

            val safetyAcks = linkedMapOf<String, Long>()
            safetySnap.documents.forEach { doc ->
                val procId = doc.getString("procedureId").orEmpty().trim()
                val techId = doc.getString("technicianId").orEmpty().trim()
                val techName = doc.getString("technicianName").orEmpty().trim()
                val ackMillis = doc.getLong("acknowledgedAtMillis") ?: 0L
                if (procId.isNotBlank() && ackMillis > 0L) {
                    val key = TrainingAcademyEngine.safetyAckKey(
                        procedureId = procId,
                        technicianId = techId,
                        technicianName = techName,
                        tenantId = cleanTenant
                    )
                    safetyAcks[key] = maxOf(safetyAcks[key] ?: 0L, ackMillis)
                }
            }

            CloudAcademySnapshot(
                tenantId = cleanTenant,
                viewerUid = user.uid,
                isAdmin = isAdmin,
                progressList = progressList,
                safetyAcknowledgments = safetyAcks
            )
        }
    }

    object PendingAcademySyncQueue {
        private fun quizKey(tenantId: String) = "pending_quizzes_${tenantId.trim().ifBlank { "default_tenant" }}"
        private fun safetyKey(tenantId: String) = "pending_safety_${tenantId.trim().ifBlank { "default_tenant" }}"

        fun enqueueQuiz(
            context: Context,
            tenantId: String,
            moduleId: String,
            answers: Map<String, Int>,
            techId: String,
            techName: String,
            actorUid: String = "",
            operationId: String = newOperationId("quiz"),
            curriculumVersion: String = TrainingAcademyEngine.CURRICULUM_VERSION,
            createdAtMillis: Long = System.currentTimeMillis()
        ): PendingQuizSubmission {
            val cleanTenant = tenantId.trim()
            val cleanActor = actorUid.trim()
            val cleanTechId = techId.trim()
            val cleanOpId = operationId.trim().ifBlank { newOperationId("quiz") }
            val prefs = context.getSharedPreferences(QUEUE_PREFS_NAME, Context.MODE_PRIVATE)
            val existing = getPendingQuizzes(context, cleanTenant).filterNot {
                it.operationId == cleanOpId ||
                    (it.moduleId == moduleId && it.localTechnicianId == cleanTechId && it.actorUid == cleanActor)
            }
            val record = PendingQuizSubmission(
                operationId = cleanOpId,
                tenantId = cleanTenant,
                actorUid = cleanActor,
                localTechnicianId = cleanTechId,
                localTechnicianName = techName.trim(),
                moduleId = moduleId.trim(),
                answers = answers.toMap(),
                curriculumVersion = curriculumVersion.trim().ifBlank { TrainingAcademyEngine.CURRICULUM_VERSION },
                createdAtMillis = createdAtMillis
            )
            saveQuizList(prefs, cleanTenant, existing + record)
            return record
        }

        fun removeQuizByOperationId(context: Context, tenantId: String, operationId: String) {
            val cleanTenant = tenantId.trim()
            val cleanOpId = operationId.trim()
            if (cleanOpId.isBlank()) return
            val prefs = context.getSharedPreferences(QUEUE_PREFS_NAME, Context.MODE_PRIVATE)
            val next = getPendingQuizzes(context, cleanTenant).filterNot { it.operationId == cleanOpId }
            saveQuizList(prefs, cleanTenant, next)
        }

        fun removeQuiz(
            context: Context,
            tenantId: String,
            moduleId: String,
            techId: String? = null,
            actorUid: String? = null
        ) {
            val cleanTenant = tenantId.trim()
            val prefs = context.getSharedPreferences(QUEUE_PREFS_NAME, Context.MODE_PRIVATE)
            val next = getPendingQuizzes(context, cleanTenant).filterNot {
                it.moduleId == moduleId &&
                    (techId == null || it.localTechnicianId == techId) &&
                    (actorUid == null || it.actorUid == actorUid.trim())
            }
            saveQuizList(prefs, cleanTenant, next)
        }

        fun getPendingQuizzesForActor(
            context: Context,
            tenantId: String,
            currentAuthUid: String
        ): List<PendingQuizSubmission> {
            val cleanTenant = tenantId.trim()
            return getPendingQuizzes(context, cleanTenant).filter { item ->
                item.tenantId.trim() == cleanTenant &&
                    isReplayEligibleForActor(item.actorUid, currentAuthUid)
            }
        }

        fun getPendingQuizzes(context: Context, tenantId: String): List<PendingQuizSubmission> {
            val cleanTenant = tenantId.trim()
            val prefs = context.getSharedPreferences(QUEUE_PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(quizKey(cleanTenant), null) ?: return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val moduleId = obj.optString("moduleId").trim()
                        if (moduleId.isBlank()) continue
                        val ansObj = obj.optJSONObject("answers") ?: JSONObject()
                        val ansMap = linkedMapOf<String, Int>()
                        val keys = ansObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            ansMap[k] = ansObj.optInt(k, -1)
                        }
                        val created = obj.optLong("createdAtMillis", obj.optLong("queuedAtMillis", 0L))
                        val localTechId = obj.optString("localTechnicianId", obj.optString("techId")).trim()
                        val localTechName = obj.optString("localTechnicianName", obj.optString("techName")).trim()
                        val opId = obj.optString("operationId").trim().ifBlank {
                            "legacy_quiz_${cleanTenant}_${localTechId}_${moduleId}_$created"
                                .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                                .take(64)
                        }
                        add(
                            PendingQuizSubmission(
                                operationId = opId,
                                tenantId = obj.optString("tenantId", cleanTenant).trim(),
                                // Legacy entries without actorUid remain blank -> provisional, NEVER replayed under another actor.
                                actorUid = obj.optString("actorUid", "").trim(),
                                localTechnicianId = localTechId,
                                localTechnicianName = localTechName,
                                moduleId = moduleId,
                                answers = ansMap,
                                curriculumVersion = obj.optString("curriculumVersion", TrainingAcademyEngine.CURRICULUM_VERSION)
                                    .trim().ifBlank { TrainingAcademyEngine.CURRICULUM_VERSION },
                                createdAtMillis = created
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

        fun enqueueSafetyAck(
            context: Context,
            tenantId: String,
            procedureId: String,
            techId: String,
            techName: String,
            actorUid: String = "",
            operationId: String = newOperationId("sack"),
            curriculumVersion: String = TrainingAcademyEngine.CURRICULUM_VERSION,
            createdAtMillis: Long = System.currentTimeMillis()
        ): PendingSafetyAck {
            val cleanTenant = tenantId.trim()
            val cleanActor = actorUid.trim()
            val cleanTechId = techId.trim()
            val cleanOpId = operationId.trim().ifBlank { newOperationId("sack") }
            val prefs = context.getSharedPreferences(QUEUE_PREFS_NAME, Context.MODE_PRIVATE)
            val existing = getPendingSafetyAcks(context, cleanTenant).filterNot {
                it.operationId == cleanOpId ||
                    (it.procedureId == procedureId && it.localTechnicianId == cleanTechId && it.actorUid == cleanActor)
            }
            val record = PendingSafetyAck(
                operationId = cleanOpId,
                tenantId = cleanTenant,
                actorUid = cleanActor,
                localTechnicianId = cleanTechId,
                localTechnicianName = techName.trim(),
                procedureId = procedureId.trim(),
                curriculumVersion = curriculumVersion.trim().ifBlank { TrainingAcademyEngine.CURRICULUM_VERSION },
                createdAtMillis = createdAtMillis
            )
            saveSafetyList(prefs, cleanTenant, existing + record)
            return record
        }

        fun removeSafetyAckByOperationId(context: Context, tenantId: String, operationId: String) {
            val cleanTenant = tenantId.trim()
            val cleanOpId = operationId.trim()
            if (cleanOpId.isBlank()) return
            val prefs = context.getSharedPreferences(QUEUE_PREFS_NAME, Context.MODE_PRIVATE)
            val next = getPendingSafetyAcks(context, cleanTenant).filterNot { it.operationId == cleanOpId }
            saveSafetyList(prefs, cleanTenant, next)
        }

        fun removeSafetyAck(
            context: Context,
            tenantId: String,
            procedureId: String,
            techId: String? = null,
            actorUid: String? = null
        ) {
            val cleanTenant = tenantId.trim()
            val prefs = context.getSharedPreferences(QUEUE_PREFS_NAME, Context.MODE_PRIVATE)
            val next = getPendingSafetyAcks(context, cleanTenant).filterNot {
                it.procedureId == procedureId &&
                    (techId == null || it.localTechnicianId == techId) &&
                    (actorUid == null || it.actorUid == actorUid.trim())
            }
            saveSafetyList(prefs, cleanTenant, next)
        }

        fun getPendingSafetyAcksForActor(
            context: Context,
            tenantId: String,
            currentAuthUid: String
        ): List<PendingSafetyAck> {
            val cleanTenant = tenantId.trim()
            return getPendingSafetyAcks(context, cleanTenant).filter { item ->
                item.tenantId.trim() == cleanTenant &&
                    isReplayEligibleForActor(item.actorUid, currentAuthUid)
            }
        }

        fun getPendingSafetyAcks(context: Context, tenantId: String): List<PendingSafetyAck> {
            val cleanTenant = tenantId.trim()
            val prefs = context.getSharedPreferences(QUEUE_PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(safetyKey(cleanTenant), null) ?: return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val procId = obj.optString("procedureId").trim()
                        if (procId.isBlank()) continue
                        val created = obj.optLong("createdAtMillis", obj.optLong("queuedAtMillis", 0L))
                        val localTechId = obj.optString("localTechnicianId", obj.optString("techId")).trim()
                        val localTechName = obj.optString("localTechnicianName", obj.optString("techName")).trim()
                        val opId = obj.optString("operationId").trim().ifBlank {
                            "legacy_sack_${cleanTenant}_${localTechId}_${procId}_$created"
                                .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                                .take(64)
                        }
                        add(
                            PendingSafetyAck(
                                operationId = opId,
                                tenantId = obj.optString("tenantId", cleanTenant).trim(),
                                actorUid = obj.optString("actorUid", "").trim(),
                                localTechnicianId = localTechId,
                                localTechnicianName = localTechName,
                                procedureId = procId,
                                curriculumVersion = obj.optString("curriculumVersion", TrainingAcademyEngine.CURRICULUM_VERSION)
                                    .trim().ifBlank { TrainingAcademyEngine.CURRICULUM_VERSION },
                                createdAtMillis = created
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

        private fun saveQuizList(
            prefs: android.content.SharedPreferences,
            tenantId: String,
            list: List<PendingQuizSubmission>
        ) {
            val arr = JSONArray()
            list.forEach { item ->
                val ansObj = JSONObject()
                item.answers.forEach { (k, v) -> ansObj.put(k, v) }
                arr.put(
                    JSONObject()
                        .put("operationId", item.operationId)
                        .put("tenantId", item.tenantId)
                        .put("actorUid", item.actorUid)
                        .put("localTechnicianId", item.localTechnicianId)
                        .put("localTechnicianName", item.localTechnicianName)
                        .put("techId", item.localTechnicianId)
                        .put("techName", item.localTechnicianName)
                        .put("moduleId", item.moduleId)
                        .put("answers", ansObj)
                        .put("curriculumVersion", item.curriculumVersion)
                        .put("createdAtMillis", item.createdAtMillis)
                        .put("queuedAtMillis", item.createdAtMillis)
                )
            }
            prefs.edit().putString(quizKey(tenantId), arr.toString()).apply()
        }

        private fun saveSafetyList(
            prefs: android.content.SharedPreferences,
            tenantId: String,
            list: List<PendingSafetyAck>
        ) {
            val arr = JSONArray()
            list.forEach { item ->
                arr.put(
                    JSONObject()
                        .put("operationId", item.operationId)
                        .put("tenantId", item.tenantId)
                        .put("actorUid", item.actorUid)
                        .put("localTechnicianId", item.localTechnicianId)
                        .put("localTechnicianName", item.localTechnicianName)
                        .put("techId", item.localTechnicianId)
                        .put("techName", item.localTechnicianName)
                        .put("procedureId", item.procedureId)
                        .put("curriculumVersion", item.curriculumVersion)
                        .put("createdAtMillis", item.createdAtMillis)
                        .put("queuedAtMillis", item.createdAtMillis)
                )
            }
            prefs.edit().putString(safetyKey(tenantId), arr.toString()).apply()
        }
    }
}
