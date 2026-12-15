package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.local.WaterChemistryDao
import com.example.data.model.SyncStatus
import com.example.data.model.WaterChemistryReading
import com.example.data.model.toEntity
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.tasks.await
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

class WaterChemistryRepository(
    private val db: FirebaseFirestore,
    private val localDao: WaterChemistryDao? = null,
    private val onLocalDataChanged: (() -> Unit)? = null
) {
    constructor(
        context: Context,
        localDao: WaterChemistryDao? = null,
        onLocalDataChanged: (() -> Unit)? = null
    ) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        localDao = localDao,
        onLocalDataChanged = onLocalDataChanged
    )

    private fun readingsCollection(userId: String) =
        db.collection("users").document(userId).collection("water_chemistry_readings")

    fun observeAllReadings(userId: String): Flow<List<WaterChemistryReading>> {
        if (userId.isBlank()) {
            val dao = localDao ?: return flowOf(emptyList())
            return dao.observeAllReadings().map { list -> list.map { it.toDomain() } }
        }
        val remoteFlow = readingsCollection(userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    WaterChemistryReading::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }

        val dao = localDao ?: return remoteFlow

        val syncedRemoteFlow = remoteFlow
            .onEach { remoteReadings ->
                reconcileRemoteIntoLocal(dao, remoteReadings, userId)
            }
            .onStart { emit(emptyList()) }
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w("WaterChemRepo", "Remote water chemistry listener fallback to SQLite: ${error.message}")
                emit(emptyList())
            }

        return combine(dao.observeAllReadings(), syncedRemoteFlow) { localEntities, _ ->
            localEntities.map { it.toDomain() }
        }
    }

    fun observeReadingsForCustomer(
        userId: String,
        customerId: String
    ): Flow<List<WaterChemistryReading>> {
        if (userId.isBlank()) {
            val dao = localDao ?: return flowOf(emptyList())
            return dao.observeReadingsForCustomer(customerId).map { list -> list.map { it.toDomain() } }
        }
        val remoteFlow = readingsCollection(userId)
            .whereEqualTo("customerId", customerId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    WaterChemistryReading::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }

        val dao = localDao ?: return remoteFlow

        val syncedRemoteFlow = remoteFlow
            .onEach { remoteReadings ->
                reconcileRemoteIntoLocal(dao, remoteReadings, userId)
            }
            .onStart { emit(emptyList()) }
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w("WaterChemRepo", "Remote customer chemistry listener fallback to SQLite: ${error.message}")
                emit(emptyList())
            }

        return combine(dao.observeReadingsForCustomer(customerId), syncedRemoteFlow) { localEntities, _ ->
            localEntities.map { it.toDomain() }
        }
    }

    private suspend fun reconcileRemoteIntoLocal(
        dao: WaterChemistryDao,
        remoteReadings: List<WaterChemistryReading>,
        userId: String
    ) {
        if (remoteReadings.isEmpty()) return
        val entitiesToUpsert = remoteReadings.mapNotNull { remote ->
            if (remote.id.isBlank()) return@mapNotNull null
            val existing = dao.getReadingById(remote.id)
            val remoteTs = remote.updatedAt?.toDate()?.time
                ?: remote.createdAt?.toDate()?.time
                ?: System.currentTimeMillis()
            if (existing != null && existing.syncStatus != SyncStatus.SYNCED && existing.lastModified > remoteTs) {
                null
            } else {
                remote.toEntity(
                    overrideId = remote.id,
                    overrideUserId = remote.userId.ifBlank { userId },
                    syncStatus = SyncStatus.SYNCED,
                    lastModified = remoteTs
                )
            }
        }
        if (entitiesToUpsert.isNotEmpty()) {
            dao.insertReadings(entitiesToUpsert)
        }
    }

    suspend fun getReadingById(
        userId: String,
        readingId: String
    ): Result<WaterChemistryReading?> {
        if (readingId.isBlank()) {
            return Result.failure(IllegalArgumentException("readingId is required"))
        }
        if (userId.isBlank()) {
            return Result.success(localDao?.getReadingById(readingId)?.toDomain())
        }
        val docRef = readingsCollection(userId).document(readingId)
        return try {
            val snap = docRef.get().await()
            val item = snap.toObject(
                WaterChemistryReading::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: localDao?.getReadingById(readingId)?.toDomain()
            Result.success(item)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val cached = localDao?.getReadingById(readingId)?.toDomain()
            if (cached != null) {
                Result.success(cached)
            } else {
                handleFirestoreError(e, OperationType.GET, docRef.path)
                Result.failure(e)
            }
        }
    }

    suspend fun saveReading(
        userId: String,
        reading: WaterChemistryReading
    ): Result<String> {
        val docId = if (reading.id.isNotBlank() && reading.id.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
            reading.id
        } else {
            "chem_${UUID.randomUUID().toString().replace("-", "")}"
        }
        val now = System.currentTimeMillis()
        localDao?.let { dao ->
            dao.insertReading(
                reading.toEntity(
                    overrideId = docId,
                    overrideUserId = userId,
                    syncStatus = SyncStatus.PENDING_SYNC,
                    lastModified = now
                )
            )
            onLocalDataChanged?.invoke()
        }

        if (userId.isBlank()) {
            return Result.success(docId)
        }

        val docRef = readingsCollection(userId).document(docId)
        val safeCustomerId = reading.customerId.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
            .ifBlank { "cust_general" }
        val safeName = reading.customerName.trim().take(120).ifBlank { "Pool Customer" }
        val safeGallons = reading.poolGallons.coerceIn(0, 500000)
        val safeType = reading.poolType.trim().take(40).ifBlank { "Chlorine" }
        val safePh = (reading.ph.takeIf { it.isFinite() } ?: 7.4).coerceIn(0.0, 14.0)
        val safeCl = (reading.freeChlorine.takeIf { it.isFinite() } ?: 3.0).coerceIn(0.0, 50.0)
        val safeAlk = reading.totalAlkalinity.coerceIn(0, 500)
        val safeTech = reading.technicianName.trim().take(100)
        val safeNotes = reading.notes.trim().take(1000)
        val safeSummary = reading.statusSummary.trim().take(60)
        val payloadMap = mapOf<String, Any>(
            "userId" to userId,
            "customerId" to safeCustomerId,
            "customerName" to safeName,
            "poolGallons" to safeGallons,
            "poolType" to safeType,
            "ph" to safePh,
            "freeChlorine" to safeCl,
            "totalAlkalinity" to safeAlk,
            "technicianName" to safeTech,
            "notes" to safeNotes,
            "statusSummary" to safeSummary,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        return try {
            docRef.set(payloadMap).await()
            localDao?.let { dao ->
                dao.markSyncStatus(docId, SyncStatus.SYNCED, System.currentTimeMillis())
                onLocalDataChanged?.invoke()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            val firestoreCode = (e as? FirebaseFirestoreException)?.code
            val isHardRejection = firestoreCode == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                firestoreCode == FirebaseFirestoreException.Code.UNAUTHENTICATED ||
                firestoreCode == FirebaseFirestoreException.Code.INVALID_ARGUMENT
            if (localDao != null && !isHardRejection) {
                // Saved durably to local Room SQLite as PENDING_SYNC; queued for cloud sync.
                Result.success(docId)
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun updateReading(
        userId: String,
        reading: WaterChemistryReading
    ): Result<Unit> {
        require(reading.id.isNotBlank()) { "Reading ID must not be blank for update" }
        requireNotNull(reading.createdAt) { "Reading createdAt must not be null for update" }

        localDao?.let { dao ->
            dao.insertReading(
                reading.toEntity(
                    overrideId = reading.id,
                    overrideUserId = userId,
                    syncStatus = SyncStatus.PENDING_SYNC,
                    lastModified = System.currentTimeMillis()
                )
            )
            onLocalDataChanged?.invoke()
        }

        if (userId.isBlank()) {
            return Result.success(Unit)
        }

        val docRef = readingsCollection(userId).document(reading.id)
        return try {
            val safeName = reading.customerName.trim().take(120).ifBlank { "Pool Customer" }
            val safeGallons = reading.poolGallons.coerceIn(0, 500000)
            val safeType = reading.poolType.trim().take(40).ifBlank { "Chlorine" }
            val safePh = (reading.ph.takeIf { it.isFinite() } ?: 7.4).coerceIn(0.0, 14.0)
            val safeCl = (reading.freeChlorine.takeIf { it.isFinite() } ?: 3.0).coerceIn(0.0, 50.0)
            val safeAlk = reading.totalAlkalinity.coerceIn(0, 500)
            val safeTech = reading.technicianName.trim().take(100)
            val safeNotes = reading.notes.trim().take(1000)
            val safeSummary = reading.statusSummary.trim().take(60)
            val existingRemote = docRef.get().await()
            if (existingRemote.exists()) {
                docRef.update(
                    mapOf(
                        "customerName" to safeName,
                        "poolGallons" to safeGallons,
                        "poolType" to safeType,
                        "ph" to safePh,
                        "freeChlorine" to safeCl,
                        "totalAlkalinity" to safeAlk,
                        "technicianName" to safeTech,
                        "notes" to safeNotes,
                        "statusSummary" to safeSummary,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val safeCustomerId = reading.customerId.trim()
                    .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                    .take(128)
                    .ifBlank { "cust_general" }
                val payloadMap = mapOf<String, Any>(
                    "userId" to userId,
                    "customerId" to safeCustomerId,
                    "customerName" to safeName,
                    "poolGallons" to safeGallons,
                    "poolType" to safeType,
                    "ph" to safePh,
                    "freeChlorine" to safeCl,
                    "totalAlkalinity" to safeAlk,
                    "technicianName" to safeTech,
                    "notes" to safeNotes,
                    "statusSummary" to safeSummary,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payloadMap).await()
            }
            localDao?.let { dao ->
                dao.markSyncStatus(reading.id, SyncStatus.SYNCED, System.currentTimeMillis())
                onLocalDataChanged?.invoke()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteReading(
        userId: String,
        readingId: String
    ): Result<Unit> {
        localDao?.let { dao ->
            dao.deleteReadingById(readingId)
            onLocalDataChanged?.invoke()
        }

        if (userId.isBlank()) {
            return Result.success(Unit)
        }

        val docRef = readingsCollection(userId).document(readingId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            if (localDao != null && (e as? FirebaseFirestoreException)?.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                Result.success(Unit)
            } else {
                Result.failure(e)
            }
        }
    }
}
