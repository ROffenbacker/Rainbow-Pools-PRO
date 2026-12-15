package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.local.CustomerDao
import com.example.data.model.Customer
import com.example.data.model.FirestoreCustomer
import com.example.data.model.SyncStatus
import com.example.data.model.toFirestoreCustomer
import com.example.data.model.toFirestoreCustomerOrNull
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.tasks.await
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

class FirestoreCustomerRepository(
    private val db: FirebaseFirestore,
    private val localDao: CustomerDao? = null,
    private val onLocalDataChanged: (() -> Unit)? = null
) {
    constructor(
        context: Context,
        localDao: CustomerDao? = null,
        onLocalDataChanged: (() -> Unit)? = null
    ) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        localDao = localDao,
        onLocalDataChanged = onLocalDataChanged
    )

    private fun customersCollection(userId: String) =
        db.collection("users").document(userId).collection("customers")

    fun observeCustomers(userId: String): Flow<List<FirestoreCustomer>> {
        if (userId.isBlank()) {
            val dao = localDao ?: return flowOf(emptyList())
            return dao.getAllCustomers().map { localList ->
                localList.map { it.toFirestoreCustomer(userId = "") }
                    .sortedWith(compareBy<FirestoreCustomer> { !it.isActive }.thenBy { it.name.lowercase() })
            }
        }
        return customersCollection(userId)
            .snapshots()
            .map { snapshot ->
                snapshot.documents
                    .mapNotNull { doc -> doc.toFirestoreCustomerOrNull(fallbackUserId = userId) }
                    .sortedWith(compareBy<FirestoreCustomer> { !it.isActive }.thenBy { it.name.lowercase() })
            }
            .onEach { remoteCustomers ->
                reconcileRemoteIntoLocal(remoteCustomers)
            }
    }

    private suspend fun reconcileRemoteIntoLocal(remoteCustomers: List<FirestoreCustomer>) {
        val dao = localDao ?: return
        if (remoteCustomers.isEmpty()) return
        val toUpsert = remoteCustomers.mapNotNull { remote ->
            if (remote.id.isBlank()) return@mapNotNull null
            val existing = dao.getCustomerById(remote.id)
            val remoteTs = remote.lastModified
            if (existing != null && existing.syncStatus != SyncStatus.SYNCED && existing.lastModified > remoteTs) {
                null
            } else {
                remote.toRoomCustomer(syncStatus = SyncStatus.SYNCED)
            }
        }
        if (toUpsert.isNotEmpty()) {
            dao.insertCustomers(toUpsert)
        }
    }

    suspend fun getCustomerById(
        userId: String,
        customerId: String
    ): Result<FirestoreCustomer?> {
        if (customerId.isBlank()) {
            return Result.failure(IllegalArgumentException("customerId is required"))
        }
        if (userId.isBlank()) {
            val local = localDao?.getCustomerById(customerId)?.toFirestoreCustomer(userId = "")
            return Result.success(local)
        }
        val docRef = customersCollection(userId).document(customerId)
        return try {
            val snap = docRef.get().await()
            Result.success(snap.toFirestoreCustomerOrNull(fallbackUserId = userId))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun addCustomer(
        userId: String,
        customer: FirestoreCustomer
    ): Result<String> {
        val cleanName = customer.name.trim()
        val cleanAddress = customer.address.trim()
        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("Customer name is required"))
        }
        if (cleanAddress.isEmpty()) {
            return Result.failure(IllegalArgumentException("Service address is required"))
        }

        val docId = if (customer.id.isNotBlank() && customer.id.matches(VALID_ID_REGEX)) {
            customer.id
        } else {
            "cust_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        }

        val nowMs = System.currentTimeMillis()
        val normalized = customer.copy(
            id = docId,
            userId = userId,
            name = cleanName,
            address = cleanAddress,
            lastModified = nowMs
        )

        if (userId.isBlank()) {
            val dao = localDao
                ?: return Result.failure(IllegalStateException("Local database unavailable"))
            dao.insertCustomer(normalized.toRoomCustomer(syncStatus = SyncStatus.PENDING_SYNC))
            onLocalDataChanged?.invoke()
            return Result.success(docId)
        }

        val payload = buildCreatePayload(
            docId = docId,
            userId = userId,
            customer = normalized
        )

        val docRef = customersCollection(userId).document(docId)
        return try {
            docRef.set(payload).await()
            localDao?.let { dao ->
                dao.insertCustomer(normalized.toRoomCustomer(syncStatus = SyncStatus.SYNCED))
                onLocalDataChanged?.invoke()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateCustomer(
        userId: String,
        customer: FirestoreCustomer
    ): Result<Unit> {
        if (customer.id.isBlank()) {
            return Result.failure(IllegalArgumentException("customer.id is required for update"))
        }
        val cleanName = customer.name.trim()
        val cleanAddress = customer.address.trim()
        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("Customer name is required"))
        }
        if (cleanAddress.isEmpty()) {
            return Result.failure(IllegalArgumentException("Service address is required"))
        }

        val nowMs = System.currentTimeMillis()
        val normalized = customer.copy(
            userId = userId,
            name = cleanName,
            address = cleanAddress,
            lastModified = nowMs
        )

        if (userId.isBlank()) {
            val dao = localDao
                ?: return Result.failure(IllegalStateException("Local database unavailable"))
            dao.insertCustomer(normalized.toRoomCustomer(syncStatus = SyncStatus.PENDING_SYNC))
            onLocalDataChanged?.invoke()
            return Result.success(Unit)
        }

        val updatePayload = buildUpdatePayload(normalized)
        val docRef = customersCollection(userId).document(customer.id)

        return try {
            docRef.update(updatePayload).await()
            localDao?.let { dao ->
                dao.insertCustomer(normalized.toRoomCustomer(syncStatus = SyncStatus.SYNCED))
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

    suspend fun deleteCustomer(
        userId: String,
        customerId: String
    ): Result<Unit> {
        if (customerId.isBlank()) {
            return Result.failure(IllegalArgumentException("customerId is required for delete"))
        }
        if (userId.isBlank()) {
            val dao = localDao
                ?: return Result.failure(IllegalStateException("Local database unavailable"))
            dao.getCustomerById(customerId)?.let { dao.deleteCustomer(it) }
            onLocalDataChanged?.invoke()
            return Result.success(Unit)
        }
        val docRef = customersCollection(userId).document(customerId)
        return try {
            docRef.delete().await()
            localDao?.let { dao ->
                dao.getCustomerById(customerId)?.let { dao.deleteCustomer(it) }
                onLocalDataChanged?.invoke()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun importLocalCustomers(
        userId: String,
        customers: List<Customer>
    ): Result<Int> {
        if (userId.isBlank()) {
            return Result.failure(IllegalStateException("Connect a Google account in Account settings to upload to Cloud Firestore"))
        }
        var importedCount = 0
        for (c in customers) {
            if (!c.id.matches(VALID_ID_REGEX) || c.name.isBlank() || c.address.isBlank()) continue
            val fc = c.toFirestoreCustomer(userId)
            val docRef = customersCollection(userId).document(c.id)
            try {
                val remoteSnap = docRef.get().await()
                if (remoteSnap.exists()) {
                    docRef.update(buildUpdatePayload(fc)).await()
                } else {
                    val payload = buildCreatePayload(c.id, userId, fc)
                    docRef.set(payload).await()
                }
                importedCount++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, docRef.path)
                return Result.failure(e)
            }
        }
        return Result.success(importedCount)
    }

    private fun buildCreatePayload(
        docId: String,
        userId: String,
        customer: FirestoreCustomer
    ): Map<String, Any> {
        return linkedMapOf<String, Any?>(
            "id" to docId,
            "userId" to userId,
            "name" to customer.name.take(120),
            "phone" to customer.phone.trim().take(40),
            "email" to customer.email.trim().take(160),
            "address" to customer.address.take(250),
            "latitude" to customer.latitude.coerceIn(-90.0, 90.0),
            "longitude" to customer.longitude.coerceIn(-180.0, 180.0),
            "gateCode" to customer.gateCode.trim().take(60),
            "petWarning" to customer.petWarning.trim().take(160),
            "poolGallons" to customer.poolGallons.coerceIn(0, 500000),
            "poolType" to customer.poolType.trim().take(40).ifBlank { "Chlorine" },
            "surfaceType" to customer.surfaceType.trim().take(40).ifBlank { "Plaster" },
            "equipmentNotes" to customer.equipmentNotes.trim().take(500),
            "notes" to customer.notes.trim().take(1000),
            "monthlyRate" to customer.monthlyRate.coerceIn(0.0, 100000.0),
            "serviceDayOfWeek" to customer.serviceDayOfWeek.trim().take(30).ifBlank { "Monday" },
            "stopOrder" to customer.stopOrder.coerceIn(0, 500),
            "assignedTechnician" to customer.assignedTechnician.trim().take(100),
            "isActive" to customer.isActive,
            "lastModified" to customer.lastModified.coerceAtLeast(0L),
            "createdAt" to (customer.createdAt ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp()
        ).entries.mapNotNull { (k, v) -> v?.let { k to it } }.toMap()
    }

    private fun buildUpdatePayload(customer: FirestoreCustomer): Map<String, Any> {
        return linkedMapOf<String, Any>(
            "name" to customer.name.take(120),
            "phone" to customer.phone.trim().take(40),
            "email" to customer.email.trim().take(160),
            "address" to customer.address.take(250),
            "latitude" to customer.latitude.coerceIn(-90.0, 90.0),
            "longitude" to customer.longitude.coerceIn(-180.0, 180.0),
            "gateCode" to customer.gateCode.trim().take(60),
            "petWarning" to customer.petWarning.trim().take(160),
            "poolGallons" to customer.poolGallons.coerceIn(0, 500000),
            "poolType" to customer.poolType.trim().take(40).ifBlank { "Chlorine" },
            "surfaceType" to customer.surfaceType.trim().take(40).ifBlank { "Plaster" },
            "equipmentNotes" to customer.equipmentNotes.trim().take(500),
            "notes" to customer.notes.trim().take(1000),
            "monthlyRate" to customer.monthlyRate.coerceIn(0.0, 100000.0),
            "serviceDayOfWeek" to customer.serviceDayOfWeek.trim().take(30).ifBlank { "Monday" },
            "stopOrder" to customer.stopOrder.coerceIn(0, 500),
            "assignedTechnician" to customer.assignedTechnician.trim().take(100),
            "isActive" to customer.isActive,
            "lastModified" to customer.lastModified.coerceAtLeast(0L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    private companion object {
        val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
    }
}
