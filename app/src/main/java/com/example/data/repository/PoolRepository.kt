package com.example.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import com.example.BuildConfig
import com.example.R
import androidx.room.withTransaction
import com.example.data.local.PoolDatabase
import com.example.data.model.ChemicalEntity
import com.example.data.model.CompanyChemicalParameters
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.RouteStop
import com.example.data.model.ServiceReport
import com.example.data.model.StripeConfig
import com.example.data.model.SyncStatus
import com.example.data.model.Technician
import com.example.data.model.WaterChemistryReadingEntity
import com.example.data.model.WeeklyTargetMode
import com.example.data.model.WorkOrder
import com.example.data.model.WorkOrderJsonCodec
import com.example.data.model.WorkOrderServiceReport
import com.example.data.model.WorkOrdersSyncSource
import com.example.data.model.WorkOrdersSyncState
import com.example.data.model.toEntity
import com.example.util.BackupManager
import com.example.util.SyncTimestampPolicy
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class SyncInfo(
    val isOnline: Boolean = true,
    val pendingCount: Int = 0,
    val pendingReportsCount: Int = 0,
    val pendingReadingsCount: Int = 0,
    val pendingPhotosCount: Int = 0,
    val pendingStopsCount: Int = 0,
    val pendingEmailsCount: Int = 0,
    val cachedDispatchStopsCount: Int = 0,
    val cachedDispatchDay: String = "",
    val lastDispatchCachedAt: Long = 0L,
    val isSyncing: Boolean = false,
    val lastSyncTimestamp: Long = 0L,
    val message: String = "All data synchronized with cloud"
)

enum class DispatchSyncState(val label: String) {
    LOCAL_SAVED("Locally Saved"),
    CLOUD_PENDING("Cloud Pending"),
    CLOUD_CONFIRMED("Cloud Confirmed"),
    CONFLICT_DETECTED("Conflict Detected")
}

data class QueuedDispatchOperation(
    val operationId: String,
    val tenantId: String,
    val dayOfWeek: String,
    val serviceDate: String,
    val technicianId: String,
    val technicianName: String,
    val expectedRevision: Long,
    val newRevision: Long,
    val orderedCustomerIds: List<String>,
    val queuedAtMillis: Long
)

data class DispatchConflictRecord(
    val operation: QueuedDispatchOperation,
    val remoteRevision: Long,
    val remoteUpdatedAtMillis: Long,
    val detectedAtMillis: Long
)

class StaleCloudRouteException(
    val remoteRevision: Long,
    val remoteUpdatedAtMillis: Long
) : Exception("Stale route revision: remote=$remoteRevision")

sealed class RouteReorderOutcome {
    data class Applied(
        val dayOfWeek: String,
        val technicianName: String,
        val updatedCount: Int,
        val newRevision: Long,
        val technicianId: String = "",
        val syncState: DispatchSyncState = DispatchSyncState.LOCAL_SAVED
    ) : RouteReorderOutcome()

    data class StaleRouteDetected(
        val dayOfWeek: String,
        val technicianName: String,
        val expectedRevision: Long,
        val currentRevision: Long,
        val latestModifiedMillis: Long,
        val technicianId: String = ""
    ) : RouteReorderOutcome()

    data class CrossScopeDenied(
        val dayOfWeek: String,
        val technicianId: String,
        val reason: String
    ) : RouteReorderOutcome()
}

private suspend fun <T> Task<T>.awaitResult(): T =
    suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(it) }
        addOnFailureListener { cont.resumeWithException(it) }
    }

class PoolRepository(
    private val context: Context,
    private val database: PoolDatabase,
    private val currentAppVersionCode: Int = BuildConfig.VERSION_CODE
) {
    private val TAG = "PoolRepository"
    private val customerDao = database.customerDao()
    private val routeStopDao = database.routeStopDao()
    private val serviceReportDao = database.serviceReportDao()
    private val invoiceDao = database.invoiceDao()
    private val stripeConfigDao = database.stripeConfigDao()
    private val technicianDao = database.technicianDao()
    private val chemicalDao = database.chemicalDao()
    private val waterChemistryDao = database.waterChemistryDao()
    private val bodyOfWaterDao = database.bodyOfWaterDao()
    private val poolEquipmentDao = database.poolEquipmentDao()
    private val serviceQaDao = database.serviceQaDao()
    private val automationDao = database.automationDao()
    private val listenerReconcileGuard = java.util.concurrent.ConcurrentHashMap<String, Pair<String, Long>>()

    @Volatile
    private var quotaCooldownUntilMillis: Long = 0L

    @Volatile
    private var lastForegroundSyncCheckAtMs: Long = 0L

    @Volatile
    private var quotaCooldownStreak: Int = 0

    @Volatile
    private var quotaAutoRetryJob: kotlinx.coroutines.Job? = null

    @Volatile
    private var lastObservedCloudInvoicesCount: Int? = null

    @Volatile
    private var lastObservedCloudInvoicesAtMs: Long = 0L

    @Volatile
    private var lastObservedCloudChemicalsCount: Int? = null

    @Volatile
    private var lastSuppressedCloudInvoicesCount: Int = 0

    @Volatile
    private var lastSuppressedCloudChemicalsCount: Int = 0

    fun getLastObservedCloudInvoicesTelemetry(): Pair<Int?, Long> =
        lastObservedCloudInvoicesCount to lastObservedCloudInvoicesAtMs

    fun getLastObservedCloudChemicalsCount(): Int? = lastObservedCloudChemicalsCount

    fun getLastSuppressedCloudCounts(): Pair<Int, Int> =
        lastSuppressedCloudInvoicesCount to lastSuppressedCloudChemicalsCount

    fun getPendingDeletesSummary(limit: Int = 5): List<String> =
        BackupManager.getPendingCloudDeletes(context)
            .take(limit.coerceAtLeast(0))
            .map { (col, id) -> "$col:$id" }

    private fun collectionDocPrefix(collectionName: String): String = when (collectionName.trim()) {
        "invoices" -> "inv"
        "chemicals" -> "chem"
        "customers" -> "cust"
        "service_reports", "reports" -> "rep"
        "bodies_of_water" -> "bow"
        "pool_equipment" -> "eq"
        "technicians" -> "tech"
        "route_stops" -> "stop"
        "water_chemistry_readings" -> "chem"
        else -> "doc"
    }

    suspend fun clearLocalTombstonesAndResync(
        collections: Set<String> = emptySet(),
        forcePushMissing: Boolean = false
    ): Pair<Int, Boolean> {
        val cleared = BackupManager.clearCollectionTombstones(context, collections)
        if (collections.isEmpty() || "invoices" in collections) {
            lastSuppressedCloudInvoicesCount = 0
        }
        if (collections.isEmpty() || "chemicals" in collections) {
            lastSuppressedCloudChemicalsCount = 0
        }
        updatePendingSyncCount()
        val synced = syncPendingDataNow(forcePushMissing = forcePushMissing)
        updatePendingSyncCount()
        return cleared to synced
    }

    suspend fun purgeExtraCloudDocsToMatchLocal(
        collections: Set<String> = setOf("invoices", "chemicals")
    ): Pair<Int, Boolean> {
        val uid = if (FirebaseApp.getApps(context).isNotEmpty()) Firebase.auth.currentUser?.uid else null
        if (uid.isNullOrBlank()) return 0 to false
        val targetCols = collections.filter { it == "invoices" || it == "chemicals" }.ifEmpty {
            listOf("invoices", "chemicals")
        }
        var deletedCount = 0
        for (colName in targetCols) {
            val prefix = collectionDocPrefix(colName)
            val localIds = mutableSetOf<String>()
            var localCount = 0
            when (colName) {
                "invoices" -> {
                    val active = invoiceDao.getAllInvoicesDirect()
                        .filter { inv ->
                            !SyncTimestampPolicy.isDeletedByTombstone(
                                BackupManager.getDeletedTimestamp(context, "invoices", inv.id),
                                inv.lastModified
                            )
                        }
                    localCount = active.size
                    active.forEach { inv ->
                        localIds.add(inv.id)
                        localIds.add(safeFirestoreId(inv.id, prefix))
                        localIds.add(safeFirestoreId(inv.id, "doc"))
                    }
                }
                "chemicals" -> {
                    val active = chemicalDao.getAllChemicalsList()
                        .filter { chem ->
                            !SyncTimestampPolicy.isDeletedByTombstone(
                                BackupManager.getDeletedTimestamp(context, "chemicals", chem.id),
                                maxOf(chem.lastRestocked, 0L)
                            )
                        }
                    localCount = active.size
                    active.forEach { chem ->
                        localIds.add(chem.id)
                        localIds.add(safeFirestoreId(chem.id, prefix))
                        localIds.add(safeFirestoreId(chem.id, "doc"))
                    }
                }
            }
            val colRef = operationalCollectionRef(uid, colName)
            val snap = fetchCollectionAuthoritative(colRef)
            val mirrorRef = mirrorCollectionRefIfDualWrite(uid, colName)
            for (doc in snap.documents) {
                val embeddedId = doc.getString("id")?.trim().orEmpty()
                val docId = doc.id
                val keep = docId in localIds || (embeddedId.isNotEmpty() && embeddedId in localIds)
                if (!keep) {
                    runCatching { colRef.document(docId).delete().awaitResult() }
                    if (mirrorRef != null) {
                        runCatching { mirrorRef.document(docId).delete().awaitResult() }
                    }
                    BackupManager.removeCloudConfirmedId(context, colName, docId, uid)
                    if (embeddedId.isNotEmpty()) {
                        BackupManager.removeCloudConfirmedId(context, colName, embeddedId, uid)
                        BackupManager.recordDeletion(context, colName, embeddedId, queueForCloud = false)
                    }
                    BackupManager.recordDeletion(context, colName, docId, queueForCloud = false)
                    deletedCount++
                }
            }
            if (colName == "invoices") {
                lastSuppressedCloudInvoicesCount = 0
                lastObservedCloudInvoicesCount = localCount
            } else if (colName == "chemicals") {
                lastSuppressedCloudChemicalsCount = 0
                lastObservedCloudChemicalsCount = localCount
            }
        }
        updatePendingSyncCount()
        val synced = syncPendingDataNow(forcePushMissing = false)
        updatePendingSyncCount()
        return deletedCount to synced
    }

    private suspend fun fetchCollectionAuthoritative(
        ref: com.google.firebase.firestore.CollectionReference
    ): com.google.firebase.firestore.QuerySnapshot {
        return try {
            ref.get(com.google.firebase.firestore.Source.SERVER).awaitResult()
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (_: Exception) {
            ref.get().awaitResult()
        }
    }

    private fun isQuotaCooldownActive(): Boolean {
        val until = quotaCooldownUntilMillis
        if (until > 0L && System.currentTimeMillis() >= until) {
            quotaCooldownUntilMillis = 0L
            return false
        }
        return System.currentTimeMillis() < until
    }

    private fun resetQuotaCooldownState() {
        quotaCooldownUntilMillis = 0L
        quotaCooldownStreak = 0
        quotaAutoRetryJob?.cancel()
        quotaAutoRetryJob = null
    }

    private fun isQuotaExhaustedError(t: Throwable?): Boolean {
        if (t == null) return false
        var cur: Throwable? = t
        var depth = 0
        while (cur != null && depth < 5) {
            if (cur is com.google.firebase.firestore.FirebaseFirestoreException &&
                cur.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED
            ) {
                return true
            }
            val msg = cur.message?.lowercase().orEmpty()
            if (msg.contains("resource_exhausted") || msg.contains("resource-exhausted") || msg.contains("quota exceeded")) {
                return true
            }
            cur = cur.cause
            depth++
        }
        return false
    }

    private fun recordQuotaExhausted(t: Throwable?) {
        if (isQuotaExhaustedError(t)) {
            val nextStreak = (quotaCooldownStreak + 1).coerceAtMost(3)
            quotaCooldownStreak = nextStreak
            val cooldownMs = when (nextStreak) {
                1 -> 30_000L
                2 -> 60_000L
                else -> 120_000L
            }
            quotaCooldownUntilMillis = System.currentTimeMillis() + cooldownMs
            Log.w(TAG, "Firestore quota auto-heal pause activated for ${cooldownMs / 1000}s")
            quotaAutoRetryJob?.cancel()
            quotaAutoRetryJob = scope.launch {
                kotlinx.coroutines.delay(cooldownMs + 1_000L)
                if (!isQuotaCooldownActive() && isGoogleSignedIn() && checkNetworkConnection() && hasQueuedOfflineItems()) {
                    runCatching { syncPendingDataNow() }
                }
            }
        }
    }

    private fun waterReadingMatchesRemote(
        local: WaterChemistryReadingEntity,
        remoteDoc: DocumentSnapshot
    ): Boolean {
        val safeName = local.customerName.trim().take(120).ifBlank { "Pool Customer" }
        val safeGallons = local.poolGallons.coerceIn(0, 500000)
        val safeType = local.poolType.trim().take(40).ifBlank { "Chlorine" }
        val safePh = (local.ph.takeIf { it.isFinite() } ?: 7.4).coerceIn(0.0, 14.0)
        val safeCl = (local.freeChlorine.takeIf { it.isFinite() } ?: 3.0).coerceIn(0.0, 50.0)
        val safeAlk = local.totalAlkalinity.coerceIn(0, 500)
        val safeTech = local.technicianName.trim().take(100)
        val safeNotes = local.notes.trim().take(1000)
        val safeSummary = local.statusSummary.trim().take(60)
        val rPh = remoteDoc.getDouble("ph") ?: Double.NaN
        val rCl = remoteDoc.getDouble("freeChlorine") ?: Double.NaN
        return (remoteDoc.getString("customerName") ?: "") == safeName &&
            (remoteDoc.getLong("poolGallons")?.toInt() ?: -1) == safeGallons &&
            (remoteDoc.getString("poolType") ?: "") == safeType &&
            rPh.isFinite() && kotlin.math.abs(rPh - safePh) < 0.001 &&
            rCl.isFinite() && kotlin.math.abs(rCl - safeCl) < 0.001 &&
            (remoteDoc.getLong("totalAlkalinity")?.toInt() ?: -1) == safeAlk &&
            (remoteDoc.getString("technicianName") ?: "") == safeTech &&
            (remoteDoc.getString("notes") ?: "") == safeNotes &&
            (remoteDoc.getString("statusSummary") ?: "") == safeSummary
    }

    /**
     * Prevents Firestore snapshot listeners from ping-ponging identical or recently pushed payloads
     * back to Firestore in a tight loop when another device (e.g. Web Portal) is connected.
     */
    private fun shouldAllowListenerReconcilePush(
        key: String,
        fingerprint: String,
        cooldownMs: Long = 15_000L
    ): Boolean {
        if (isQuotaCooldownActive()) return false
        val now = System.currentTimeMillis()
        val prev = listenerReconcileGuard[key]
        if (prev != null && prev.first == fingerprint && (now - prev.second) < cooldownMs) {
            return false
        }
        listenerReconcileGuard[key] = fingerprint to now
        return true
    }

    val tenantContext = com.example.util.TenantContextManager(context)
    val activeTenantId: StateFlow<String> = tenantContext.activeTenantId
    val activeBranding: StateFlow<com.example.data.model.CompanyBranding> = tenantContext.activeBranding
    val activeTenantRole: StateFlow<com.example.data.model.TenantRole> = tenantContext.activeRole
    val availableTenantMemberships: StateFlow<List<com.example.data.model.TenantMembership>> =
        tenantContext.availableMemberships
    val activeTenantProfile: StateFlow<com.example.data.model.TenantProfile> =
        tenantContext.activeTenantProfile

    private val _foundingTenantPathEnabled = MutableStateFlow(
        com.example.util.TenantFirestoreRouter.isFoundingTenantPathEnabled(context)
    )
    val foundingTenantPathEnabled: StateFlow<Boolean> = _foundingTenantPathEnabled.asStateFlow()

    private val _foundingDualWriteEnabled = MutableStateFlow(
        com.example.util.TenantFirestoreRouter.isFoundingDualWriteEnabled(context)
    )
    val foundingDualWriteEnabled: StateFlow<Boolean> = _foundingDualWriteEnabled.asStateFlow()

    fun setFoundingTenantPathEnabled(enabled: Boolean) {
        com.example.util.TenantFirestoreRouter.setFoundingTenantPathEnabled(context, enabled)
        _foundingTenantPathEnabled.value = enabled
        val uid = runCatching {
            if (FirebaseApp.getApps(context).isNotEmpty()) Firebase.auth.currentUser?.uid else null
        }.getOrNull()
        if (!uid.isNullOrBlank()) {
            detachUserCloudListeners()
            attachUserCloudListeners(uid)
        }
    }

    fun setFoundingDualWriteEnabled(enabled: Boolean) {
        com.example.util.TenantFirestoreRouter.setFoundingDualWriteEnabled(context, enabled)
        _foundingDualWriteEnabled.value = enabled
    }

    fun switchActiveTenant(tenantId: String): Boolean {
        val safeTenantId = com.example.util.TenantContextManager.sanitizeTenantId(tenantId)
        if (!tenantContext.hasActiveMembership(safeTenantId)) {
            Log.w(TAG, "Blocked unauthorized tenant switch attempt to '$safeTenantId'")
            return false
        }
        tenantContext.switchTenant(safeTenantId)
        val uid = runCatching {
            if (FirebaseApp.getApps(context).isNotEmpty()) Firebase.auth.currentUser?.uid else null
        }.getOrNull()
        if (!uid.isNullOrBlank()) {
            detachUserCloudListeners()
            attachUserCloudListeners(uid)
            scope.launch { refreshActiveTenantProfileFromCloud(safeTenantId) }
        }
        return true
    }

    fun updateCompanyBranding(branding: com.example.data.model.CompanyBranding) {
        val tenantId = activeTenantId.value
        val normalized = com.example.data.model.CompanyBranding.fromJson(branding.toJson())
        tenantContext.updateActiveBranding(normalized)
        val updatedMemberships = tenantContext.availableMemberships.value.map { membership ->
            if (membership.tenantId == tenantId) {
                membership.copy(
                    companyName = normalized.companyName,
                    branding = normalized,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                membership
            }
        }
        tenantContext.setMemberships(updatedMemberships)
        pushTenantBrandingToCloudIfSignedIn(tenantId, normalized)
    }

    fun resetActiveBrandingToDefault() {
        val currentTenant = activeTenantId.value
        val currentMembership = tenantContext.availableMemberships.value.firstOrNull { it.tenantId == currentTenant }
        val defaultName = if (currentTenant == com.example.data.model.TenantConstants.FOUNDING_TENANT_ID) {
            com.example.data.model.TenantConstants.FOUNDING_COMPANY_NAME
        } else {
            currentMembership?.companyName?.ifBlank { com.example.data.model.TenantConstants.FOUNDING_COMPANY_NAME }
                ?: com.example.data.model.TenantConstants.FOUNDING_COMPANY_NAME
        }
        updateCompanyBranding(
            com.example.data.model.CompanyBranding(
                companyName = defaultName,
                isCustomThemeEnabled = false
            )
        )
    }

    fun registerCompanyTenant(
        companyName: String,
        primaryColorHex: String = "#0284C7",
        secondaryColorHex: String = "#0F172A",
        accentColorHex: String = "#F59E0B",
        logoUrl: String = "",
        enableCustomTheme: Boolean = true
    ): com.example.data.model.TenantMembership {
        val cleanName = companyName.trim().take(80).ifBlank { "New Pool Company" }
        val slugBase = cleanName.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(28)
            .ifBlank { "company" }
        val uniqueSuffix = UUID.randomUUID().toString().take(6)
        val tenantId = com.example.util.TenantContextManager.sanitizeTenantId("tenant_${slugBase}_$uniqueSuffix")
        val now = System.currentTimeMillis()
        val branding = com.example.data.model.CompanyBranding(
            companyName = cleanName,
            logoUrl = logoUrl,
            primaryColorHex = primaryColorHex,
            secondaryColorHex = secondaryColorHex,
            accentColorHex = accentColorHex,
            customerPortalTitle = "$cleanName Portal",
            isCustomThemeEnabled = enableCustomTheme
        )
        val uid = runCatching {
            if (FirebaseApp.getApps(context).isNotEmpty()) Firebase.auth.currentUser?.uid.orEmpty() else ""
        }.getOrDefault("")
        val membership = com.example.data.model.TenantMembership(
            tenantId = tenantId,
            userId = uid,
            companyName = cleanName,
            role = com.example.data.model.TenantRole.COMPANY_OWNER.name,
            status = "ACTIVE",
            branding = branding,
            updatedAt = now
        )
        val existing = tenantContext.availableMemberships.value.filterNot { it.tenantId == tenantId }
        val trialProfile = com.example.data.model.TenantProfile.trialDefaultFor(
            tenantId = tenantId,
            companyName = cleanName,
            branding = branding
        )
        tenantContext.updateTenantProfile(trialProfile)
        tenantContext.setMemberships(existing + membership)
        tenantContext.switchTenant(
            tenantId = tenantId,
            role = com.example.data.model.TenantRole.COMPANY_OWNER,
            branding = branding,
            profile = trialProfile
        )
        pushNewTenantToCloudIfSignedIn(membership)
        return membership
    }

    private fun resolveWriteTenantId(entityTenantId: String): String {
        val active = activeTenantId.value.ifBlank { com.example.data.model.TenantConstants.FOUNDING_TENANT_ID }
        val normalizedEntity = entityTenantId.trim()
        return when {
            normalizedEntity.isBlank() -> active
            normalizedEntity == com.example.data.model.TenantConstants.FOUNDING_TENANT_ID &&
                active != com.example.data.model.TenantConstants.FOUNDING_TENANT_ID -> active
            !tenantContext.hasActiveMembership(normalizedEntity) -> {
                Log.w(TAG, "Clamped unauthorized cross-tenant write '$normalizedEntity' to active tenant '$active'")
                active
            }
            else -> com.example.util.TenantContextManager.sanitizeTenantId(normalizedEntity)
        }
    }

    private fun pushTenantBrandingToCloudIfSignedIn(
        tenantId: String,
        branding: com.example.data.model.CompanyBranding
    ) {
        if (!checkNetworkConnection()) return
        scope.launch {
            runCatching {
                if (FirebaseApp.getApps(context).isEmpty()) return@runCatching
                val user = Firebase.auth.currentUser ?: return@runCatching
                val db = getFirestore()
                val now = System.currentTimeMillis()
                val brandingMap = mapOf(
                    "companyName" to branding.companyName,
                    "logoUrl" to branding.logoUrl,
                    "primaryColorHex" to branding.primaryColorHex,
                    "secondaryColorHex" to branding.secondaryColorHex,
                    "accentColorHex" to branding.accentColorHex,
                    "customerPortalTitle" to branding.customerPortalTitle,
                    "supportEmail" to branding.supportEmail,
                    "supportPhone" to branding.supportPhone,
                    "isCustomThemeEnabled" to branding.isCustomThemeEnabled,
                    "updatedAt" to now,
                    "updatedBy" to user.uid
                )
                db.collection("tenants")
                    .document(tenantId)
                    .collection("settings")
                    .document("branding")
                    .set(brandingMap, SetOptions.merge())
                    .awaitResult()
                db.collection("users")
                    .document(user.uid)
                    .collection("tenant_memberships")
                    .document(tenantId)
                    .set(
                        mapOf(
                            "tenantId" to tenantId,
                            "companyName" to branding.companyName,
                            "branding" to brandingMap,
                            "updatedAt" to now
                        ),
                        SetOptions.merge()
                    )
                    .awaitResult()
            }.onFailure { e ->
                Log.w(TAG, "Tenant branding cloud sync skipped/deferred: ${e.message}")
            }
        }
    }

    private fun pushNewTenantToCloudIfSignedIn(membership: com.example.data.model.TenantMembership) {
        if (!checkNetworkConnection()) return
        scope.launch {
            runCatching {
                if (FirebaseApp.getApps(context).isEmpty()) return@runCatching
                val user = Firebase.auth.currentUser ?: return@runCatching
                val db = getFirestore()
                val now = System.currentTimeMillis()
                val tenantId = membership.tenantId
                val branding = membership.branding
                val brandingMap = mapOf(
                    "companyName" to branding.companyName,
                    "logoUrl" to branding.logoUrl,
                    "primaryColorHex" to branding.primaryColorHex,
                    "secondaryColorHex" to branding.secondaryColorHex,
                    "accentColorHex" to branding.accentColorHex,
                    "customerPortalTitle" to branding.customerPortalTitle,
                    "supportEmail" to branding.supportEmail,
                    "supportPhone" to branding.supportPhone,
                    "isCustomThemeEnabled" to branding.isCustomThemeEnabled,
                    "updatedAt" to now
                )
                db.collection("tenants")
                    .document(tenantId)
                    .set(
                        mapOf(
                            "id" to tenantId,
                            "name" to membership.companyName,
                            "ownerUid" to user.uid,
                            "isFoundingTenant" to false,
                            "subscriptionTier" to com.example.data.model.SubscriptionTier.SOLO.name,
                            "subscriptionStatus" to com.example.data.model.SubscriptionStatus.TRIALING.name,
                            "limits" to mapOf(
                                "maxTechnicians" to com.example.data.model.SubscriptionTier.SOLO.maxTechnicians,
                                "maxCustomers" to com.example.data.model.SubscriptionTier.SOLO.maxCustomers,
                                "allowCommercialPools" to false,
                                "allowDirectEmail" to true,
                                "allowGeminiAi" to false
                            ),
                            "createdAt" to now,
                            "updatedAt" to now
                        ),
                        SetOptions.merge()
                    )
                    .awaitResult()
                db.collection("tenants")
                    .document(tenantId)
                    .collection("members")
                    .document(user.uid)
                    .set(
                        mapOf(
                            "tenantId" to tenantId,
                            "userId" to user.uid,
                            "email" to (user.email ?: ""),
                            "displayName" to (user.displayName ?: ""),
                            "role" to membership.role,
                            "status" to "ACTIVE",
                            "updatedAt" to now
                        ),
                        SetOptions.merge()
                    )
                    .awaitResult()
                db.collection("tenants")
                    .document(tenantId)
                    .collection("settings")
                    .document("branding")
                    .set(brandingMap, SetOptions.merge())
                    .awaitResult()
                db.collection("users")
                    .document(user.uid)
                    .collection("tenant_memberships")
                    .document(tenantId)
                    .set(
                        mapOf(
                            "tenantId" to tenantId,
                            "userId" to user.uid,
                            "companyName" to membership.companyName,
                            "role" to membership.role,
                            "status" to "ACTIVE",
                            "branding" to brandingMap,
                            "updatedAt" to now
                        ),
                        SetOptions.merge()
                    )
                    .awaitResult()
                recordTenantAuditLog(
                    tenantId = tenantId,
                    action = "TENANT_CREATED",
                    targetPath = "tenants/$tenantId",
                    summary = "Provisioned new company workspace ${membership.companyName}"
                )
            }.onFailure { e ->
                Log.w(TAG, "New tenant cloud provisioning skipped/deferred: ${e.message}")
            }
        }
    }

    suspend fun refreshActiveTenantProfileFromCloud(tenantId: String = activeTenantId.value): Result<com.example.data.model.TenantProfile> {
        val safeTenantId = com.example.util.TenantContextManager.sanitizeTenantId(tenantId)
        return try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                return Result.success(tenantContext.activeTenantProfile.value)
            }
            val uid = Firebase.auth.currentUser?.uid
            if (uid.isNullOrBlank()) {
                return Result.success(tenantContext.activeTenantProfile.value)
            }
            val doc = getFirestore().collection("tenants").document(safeTenantId).get().awaitResult()
            if (!doc.exists()) {
                return Result.success(tenantContext.activeTenantProfile.value)
            }
            val tier = com.example.data.model.SubscriptionTier.fromString(doc.getString("subscriptionTier"))
            val status = com.example.data.model.SubscriptionStatus.fromString(doc.getString("subscriptionStatus"))
            val limitsMap = doc.get("limits") as? Map<*, *>
            val defaultLimits = com.example.data.model.TenantLimits.forTier(tier)
            val resolvedLimits = if (limitsMap != null) {
                com.example.data.model.TenantLimits(
                    maxTechnicians = (limitsMap["maxTechnicians"] as? Number)?.toInt() ?: defaultLimits.maxTechnicians,
                    maxCustomers = (limitsMap["maxCustomers"] as? Number)?.toInt() ?: defaultLimits.maxCustomers,
                    allowCommercialPools = (limitsMap["allowCommercialPools"] as? Boolean) ?: defaultLimits.allowCommercialPools,
                    allowDirectEmail = (limitsMap["allowDirectEmail"] as? Boolean) ?: defaultLimits.allowDirectEmail,
                    allowGeminiAi = (limitsMap["allowGeminiAi"] as? Boolean) ?: defaultLimits.allowGeminiAi
                )
            } else {
                defaultLimits
            }
            val isFounding = doc.getBoolean("isFoundingTenant")
                ?: (safeTenantId == com.example.data.model.TenantConstants.FOUNDING_TENANT_ID)
            val updatedProfile = tenantContext.activeTenantProfile.value.copy(
                id = safeTenantId,
                name = doc.getString("name")?.takeIf { it.isNotBlank() } ?: tenantContext.activeBranding.value.companyName,
                subscriptionTier = tier.name,
                subscriptionStatus = status.name,
                isFoundingTenant = isFounding,
                limits = resolvedLimits,
                billingProvider = doc.getString("billingProvider") ?: "",
                externalCustomerId = doc.getString("externalCustomerId") ?: "",
                currentPeriodEnd = (doc.get("currentPeriodEnd") as? Number)?.toLong() ?: 0L,
                updatedAt = (doc.get("updatedAt") as? Number)?.toLong() ?: System.currentTimeMillis()
            )
            tenantContext.updateTenantProfile(updatedProfile)
            Result.success(updatedProfile)
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "tenants/$safeTenantId")
            Result.failure(e)
        }
    }

    suspend fun createTenantInvitation(
        email: String,
        role: com.example.data.model.TenantRole
    ): Result<com.example.data.model.TenantInvitation> {
        val tenantId = activeTenantId.value
        val companyName = activeBranding.value.companyName
        val normalizedEmail = email.trim().lowercase().take(160)
        val safeRole = when (role) {
            com.example.data.model.TenantRole.COMPANY_OWNER,
            com.example.data.model.TenantRole.PLATFORM_ADMIN -> com.example.data.model.TenantRole.COMPANY_ADMIN
            else -> role
        }
        val now = System.currentTimeMillis()
        val inviteId = "inv_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val inviteCode = "$tenantId:$inviteId"
        return try {
            val uid = Firebase.auth.currentUser?.uid
                ?: return Result.failure(IllegalStateException("Sign in with Google to issue team invitations."))
            val invitation = com.example.data.model.TenantInvitation(
                id = inviteId,
                tenantId = tenantId,
                companyName = companyName,
                email = normalizedEmail,
                role = safeRole.name,
                status = "PENDING",
                inviteCode = inviteCode,
                createdByUid = uid,
                createdAt = now,
                expiresAt = now + 7L * 24L * 60L * 60L * 1000L
            )
            val payload = mapOf(
                "id" to invitation.id,
                "tenantId" to invitation.tenantId,
                "companyName" to invitation.companyName,
                "email" to invitation.email,
                "role" to invitation.role,
                "status" to "PENDING",
                "inviteCode" to invitation.inviteCode,
                "createdByUid" to uid,
                "createdAt" to now,
                "expiresAt" to invitation.expiresAt
            )
            getFirestore().collection("tenants").document(tenantId)
                .collection("invitations").document(inviteId)
                .set(payload)
                .awaitResult()
            recordTenantAuditLog(
                tenantId = tenantId,
                action = "INVITATION_CREATED",
                targetPath = "tenants/$tenantId/invitations/$inviteId",
                summary = "Invited ${normalizedEmail.ifBlank { "team member" }} as ${safeRole.name}"
            )
            Result.success(invitation)
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "tenants/$tenantId/invitations/$inviteId")
            Result.failure(e)
        }
    }

    suspend fun fetchTenantInvitations(tenantId: String = activeTenantId.value): Result<List<com.example.data.model.TenantInvitation>> {
        val safeTenantId = com.example.util.TenantContextManager.sanitizeTenantId(tenantId)
        return try {
            if (FirebaseApp.getApps(context).isEmpty()) return Result.success(emptyList())
            val uid = Firebase.auth.currentUser?.uid ?: return Result.success(emptyList())
            if (uid.isBlank()) return Result.success(emptyList())
            val snap = getFirestore().collection("tenants").document(safeTenantId)
                .collection("invitations").get().awaitResult()
            val list = snap.documents.mapNotNull { doc ->
                val id = doc.getString("id") ?: doc.id
                com.example.data.model.TenantInvitation(
                    id = id,
                    tenantId = doc.getString("tenantId") ?: safeTenantId,
                    companyName = doc.getString("companyName") ?: activeBranding.value.companyName,
                    email = doc.getString("email") ?: "",
                    role = doc.getString("role") ?: com.example.data.model.TenantRole.FIELD_TECHNICIAN.name,
                    status = doc.getString("status") ?: "PENDING",
                    inviteCode = doc.getString("inviteCode") ?: "$safeTenantId:$id",
                    createdByUid = doc.getString("createdByUid") ?: "",
                    createdAt = (doc.get("createdAt") as? Number)?.toLong() ?: 0L,
                    expiresAt = (doc.get("expiresAt") as? Number)?.toLong() ?: 0L
                )
            }.sortedByDescending { it.createdAt }
            Result.success(list)
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "tenants/$safeTenantId/invitations")
            Result.failure(e)
        }
    }

    suspend fun revokeTenantInvitation(inviteId: String, tenantId: String = activeTenantId.value): Result<Unit> {
        val safeTenantId = com.example.util.TenantContextManager.sanitizeTenantId(tenantId)
        val safeInviteId = safeFirestoreId(inviteId, "inv")
        return try {
            getFirestore().collection("tenants").document(safeTenantId)
                .collection("invitations").document(safeInviteId)
                .update("status", "REVOKED")
                .awaitResult()
            recordTenantAuditLog(
                tenantId = safeTenantId,
                action = "INVITATION_REVOKED",
                targetPath = "tenants/$safeTenantId/invitations/$safeInviteId",
                summary = "Revoked invitation $safeInviteId"
            )
            Result.success(Unit)
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "tenants/$safeTenantId/invitations/$safeInviteId")
            Result.failure(e)
        }
    }

    suspend fun acceptTenantInvitation(rawInviteCode: String): Result<com.example.data.model.TenantMembership> {
        val parts = rawInviteCode.trim().split(":")
        if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid invite code format. Expected tenantId:inviteId."))
        }
        val targetTenantId = com.example.util.TenantContextManager.sanitizeTenantId(parts[0])
        val inviteId = safeFirestoreId(parts[1], "inv")
        return try {
            val user = Firebase.auth.currentUser
                ?: return Result.failure(IllegalStateException("Sign in with Google before accepting an invitation."))
            val db = getFirestore()
            val inviteRef = db.collection("tenants").document(targetTenantId)
                .collection("invitations").document(inviteId)
            val inviteDoc = inviteRef.get().awaitResult()
            if (!inviteDoc.exists()) {
                return Result.failure(IllegalStateException("Invitation not found or access denied."))
            }
            val status = inviteDoc.getString("status") ?: ""
            val expiresAt = (inviteDoc.get("expiresAt") as? Number)?.toLong() ?: 0L
            val now = System.currentTimeMillis()
            if (!status.equals("PENDING", ignoreCase = true) || (expiresAt > 0L && expiresAt < now)) {
                return Result.failure(IllegalStateException("This invitation has expired or was already used."))
            }
            val roleStr = inviteDoc.getString("role") ?: com.example.data.model.TenantRole.FIELD_TECHNICIAN.name
            val companyName = inviteDoc.getString("companyName") ?: targetTenantId

            // 1. Create active member record validated by Firestore rule `isValidPendingInviteClaim`
            db.collection("tenants").document(targetTenantId)
                .collection("members").document(user.uid)
                .set(
                    mapOf(
                        "tenantId" to targetTenantId,
                        "userId" to user.uid,
                        "email" to (user.email ?: ""),
                        "displayName" to (user.displayName ?: ""),
                        "role" to roleStr,
                        "status" to "ACTIVE",
                        "inviteId" to inviteId,
                        "updatedAt" to now
                    )
                )
                .awaitResult()

            // 2. Mark invitation accepted
            inviteRef.update(
                mapOf(
                    "status" to "ACCEPTED",
                    "acceptedByUid" to user.uid,
                    "acceptedAt" to now
                )
            ).awaitResult()

            // 3. Index membership under /users/{uid}/tenant_memberships/{tenantId}
            val branding = com.example.data.model.CompanyBranding(companyName = companyName)
            db.collection("users").document(user.uid)
                .collection("tenant_memberships").document(targetTenantId)
                .set(
                    mapOf(
                        "tenantId" to targetTenantId,
                        "userId" to user.uid,
                        "companyName" to companyName,
                        "role" to roleStr,
                        "status" to "ACTIVE",
                        "updatedAt" to now
                    ),
                    SetOptions.merge()
                )
                .awaitResult()

            val membership = com.example.data.model.TenantMembership(
                tenantId = targetTenantId,
                userId = user.uid,
                companyName = companyName,
                role = roleStr,
                status = "ACTIVE",
                branding = branding,
                updatedAt = now
            )
            val merged = tenantContext.availableMemberships.value.filterNot { it.tenantId == targetTenantId } + membership
            tenantContext.setMemberships(merged)
            switchActiveTenant(targetTenantId)
            recordTenantAuditLog(
                tenantId = targetTenantId,
                action = "INVITATION_ACCEPTED",
                targetPath = "tenants/$targetTenantId/members/${user.uid}",
                summary = "${user.email ?: user.uid} joined as $roleStr"
            )
            Result.success(membership)
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "tenants/$targetTenantId/invitations/$inviteId")
            Result.failure(e)
        }
    }

    suspend fun recordTenantAuditLog(
        tenantId: String = activeTenantId.value,
        action: String,
        targetPath: String,
        summary: String
    ) {
        runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) return
            val user = Firebase.auth.currentUser ?: return
            val safeTenantId = com.example.util.TenantContextManager.sanitizeTenantId(tenantId)
            val logId = "aud_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
            getFirestore().collection("tenants").document(safeTenantId)
                .collection("audit_logs").document(logId)
                .set(
                    mapOf(
                        "id" to logId,
                        "tenantId" to safeTenantId,
                        "actorUid" to user.uid,
                        "actorName" to (user.displayName ?: user.email ?: "Operator"),
                        "action" to action.trim().take(80),
                        "targetPath" to targetPath.trim().take(200),
                        "summary" to summary.trim().take(300),
                        "createdAt" to System.currentTimeMillis()
                    )
                )
                .awaitResult()
        }.onFailure { e ->
            Log.d(TAG, "Audit log skipped: ${e.message}")
        }
    }

    /**
     * Zero-downtime idempotent backfill & checksum verification for the founding Rainbow Pools tenant.
     * Copies legacy `/users/{uid}/{collection}` documents into `/tenants/tenant_rainbow_pools/{collection}`
     * preserving original IDs and stamping `tenantId = "tenant_rainbow_pools"`, without ever deleting
     * or altering legacy `/users/{uid}` records.
     */
    suspend fun backfillFoundingTenantToTenantPath(dryRun: Boolean = false): com.example.util.TenantFirestoreRouter.FoundingBackfillReport {
        val foundingId = com.example.data.model.TenantConstants.FOUNDING_TENANT_ID
        val user = runCatching {
            if (FirebaseApp.getApps(context).isNotEmpty()) Firebase.auth.currentUser else null
        }.getOrNull() ?: return com.example.util.TenantFirestoreRouter.FoundingBackfillReport(
            tenantId = foundingId,
            dryRun = dryRun,
            errorMessage = "Sign in with Google first to run Rainbow Pools cloud backfill."
        )

        var failingPath = "tenants/$foundingId/members/${user.uid}"
        return try {
            val db = getFirestore()
            val uid = user.uid
            val now = System.currentTimeMillis()
            if (!dryRun) {
                // Check self membership first: firestore.rules allows `get` on own member doc,
                // whereas `tenants/{id}.get()` requires isActiveMember() and causes a catch-22 PERMISSION_DENIED.
                val tenantRef = db.collection("tenants").document(foundingId)
                val memberRef = tenantRef.collection("members").document(uid)
                val existingMember = memberRef.get().awaitResult()
                val adminRoles = setOf(
                    com.example.data.model.TenantRole.COMPANY_OWNER.name,
                    com.example.data.model.TenantRole.COMPANY_ADMIN.name,
                    com.example.data.model.TenantRole.COMPANY_MANAGER.name
                )
                val existingStatus = existingMember.getString("status").orEmpty()
                val existingRole = existingMember.getString("role").orEmpty()
                val hasActiveAdmin = existingMember.exists() &&
                    existingStatus == "ACTIVE" &&
                    existingRole in adminRoles

                if (!hasActiveAdmin) {
                    if (existingMember.exists()) {
                        return com.example.util.TenantFirestoreRouter.FoundingBackfillReport(
                            tenantId = foundingId,
                            dryRun = dryRun,
                            errorMessage = "Member tenants/$foundingId/members/$uid has status='$existingStatus' role='$existingRole' — must be ACTIVE owner/admin."
                        )
                    }
                    val ownerMemberPayload = mapOf(
                        "tenantId" to foundingId,
                        "userId" to uid,
                        "email" to (user.email ?: ""),
                        "displayName" to (user.displayName ?: "Rainbow Pools Owner"),
                        "role" to com.example.data.model.TenantRole.COMPANY_OWNER.name,
                        "status" to "ACTIVE",
                        "updatedAt" to now
                    )
                    // 1) Try creating the member doc directly first (succeeds when tenant root already exists with ownerUid == uid).
                    val createdDirectly = try {
                        memberRef.set(ownerMemberPayload).awaitResult()
                        true
                    } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Direct owner member create deferred (will create tenant root if missing): ${e.message}")
                        false
                    }
                    if (!createdDirectly) {
                        // 2) Tenant root does not exist yet — create it (matches allow create rule) then create owner member doc.
                        failingPath = "tenants/$foundingId"
                        tenantRef.set(
                            mapOf(
                                "id" to foundingId,
                                "name" to com.example.data.model.TenantConstants.FOUNDING_COMPANY_NAME,
                                "ownerUid" to uid,
                                "createdAt" to now,
                                "updatedAt" to now
                            )
                        ).awaitResult()
                        failingPath = "tenants/$foundingId/members/$uid"
                        memberRef.set(ownerMemberPayload).awaitResult()
                    }
                }
            }

            val summaries = mutableListOf<com.example.util.TenantFirestoreRouter.BackfillCollectionSummary>()
            for (collection in com.example.util.TenantFirestoreRouter.OPERATIONAL_COLLECTIONS) {
                failingPath = "users/$uid/$collection"
                val sourceSnap = db.collection("users").document(uid).collection(collection).get().awaitResult()
                val targetCol = db.collection("tenants").document(foundingId).collection(collection)
                var copied = 0
                if (!dryRun) {
                    for (doc in sourceSnap.documents) {
                        val data = doc.data?.toMutableMap() ?: continue
                        data["tenantId"] = foundingId
                        // Never copy forbidden secrets
                        data.remove("smtpPassword")
                        data.remove("appPassword")
                        data.remove("emailPassword")
                        if (data.containsKey("secretKey")) data["secretKey"] = ""
                        failingPath = "tenants/$foundingId/$collection/${doc.id}"
                        targetCol.document(doc.id).set(data, SetOptions.merge()).awaitResult()
                        copied++
                    }
                }
                val targetSnap = runCatching { targetCol.get().awaitResult() }.getOrNull()
                val targetCount = targetSnap?.size() ?: 0
                val sourceCount = sourceSnap.size()
                summaries += com.example.util.TenantFirestoreRouter.BackfillCollectionSummary(
                    collection = collection,
                    sourceCount = sourceCount,
                    targetCount = targetCount,
                    copiedCount = copied,
                    matched = targetCount >= sourceCount
                )
            }
            if (!dryRun) {
                recordTenantAuditLog(
                    tenantId = foundingId,
                    action = "FOUNDING_TENANT_BACKFILL",
                    targetPath = "tenants/$foundingId",
                    summary = "Backfilled ${summaries.sumOf { it.copiedCount }} Rainbow Pools records to tenant hierarchy"
                )
            }
            com.example.util.TenantFirestoreRouter.FoundingBackfillReport(
                tenantId = foundingId,
                completedAtMs = System.currentTimeMillis(),
                dryRun = dryRun,
                collections = summaries
            )
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, failingPath)
            val baseMsg = e.message ?: "Backfill failed"
            com.example.util.TenantFirestoreRouter.FoundingBackfillReport(
                tenantId = foundingId,
                dryRun = dryRun,
                errorMessage = "$baseMsg (path: $failingPath)"
            )
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getBodiesOfWaterForCustomer(customerId: String): Flow<List<com.example.data.model.BodyOfWater>> =
        activeTenantId.flatMapLatest { tid ->
            bodyOfWaterDao.getBodiesForCustomer(
                customerId = customerId,
                tenantId = tid
            )
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getAllBodiesOfWaterForActiveTenant(): Flow<List<com.example.data.model.BodyOfWater>> =
        activeTenantId.flatMapLatest { tid ->
            bodyOfWaterDao.getAllBodiesForTenant(tid)
        }

    suspend fun saveBodyOfWater(body: com.example.data.model.BodyOfWater) {
        val existing = if (body.id.isNotBlank()) bodyOfWaterDao.getBodyById(body.id) else null
        val now = maxOf(System.currentTimeMillis(), (existing?.lastModified ?: 0L) + 1L)
        val targetTenantId = resolveWriteTenantId(body.tenantId)
        val resolvedId = body.id.ifBlank { "bow_${now}" }
        val normalized = body.copy(
            id = resolvedId,
            tenantId = targetTenantId,
            name = body.name.trim().take(80).ifBlank { "Main Pool" },
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = now
        )
        BackupManager.clearDeletion(context, "bodies_of_water", resolvedId)
        bodyOfWaterDao.insertBody(normalized)
        updatePendingSyncCount()
        scheduleAutoBackup()
        if (normalized.customerId.isNotBlank()) {
            pushBodyOfWaterToCloudIfOnline(normalized)
        }
    }

    private fun pushBodyOfWaterToCloudIfOnline(body: com.example.data.model.BodyOfWater) {
        scope.launch {
            if (FirebaseApp.getApps(context).isEmpty()) return@launch
            val uid = Firebase.auth.currentUser?.uid
            if (uid.isNullOrBlank() || !checkNetworkConnection()) {
                scheduleBackgroundReconnectSync()
                updatePendingSyncCount()
                return@launch
            }
            val targetTenantId = resolveWriteTenantId(body.tenantId)
            val safeBodyId = safeFirestoreId(body.id, "bow")
            try {
                val payload = bodyOfWaterToMap(body.copy(tenantId = targetTenantId), uid)
                operationalCollectionRef(uid, "bodies_of_water", targetTenantId)
                    .document(safeBodyId)
                    .set(payload, SetOptions.merge())
                    .awaitResult()
                mirrorCollectionRefIfDualWrite(uid, "bodies_of_water", targetTenantId)?.let { mirror ->
                    runCatching { mirror.document(safeBodyId).set(payload, SetOptions.merge()).awaitResult() }
                }
                val current = bodyOfWaterDao.getBodyById(body.id)
                if (current != null && current.lastModified <= body.lastModified) {
                    bodyOfWaterDao.insertBody(current.copy(syncStatus = SyncStatus.SYNCED))
                }
                markSingleRecordCloudSynced()
                updatePendingSyncCount()
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Cloud sync body of water queued for retry: ${e.message}")
                scheduleBackgroundReconnectSync()
                updatePendingSyncCount()
            }
        }
    }

    suspend fun deleteBodyOfWater(body: com.example.data.model.BodyOfWater) {
        BackupManager.recordDeletion(context, "bodies_of_water", body.id)
        bodyOfWaterDao.deleteBody(body)
        updatePendingSyncCount()
        scheduleAutoBackup()
        deleteEntityFromCloudIfOnline("bodies_of_water", body.id, "bow")
    }

    // ---- Digital Pool Equipment Profiles ----

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getEquipmentForCustomer(customerId: String): Flow<List<com.example.data.model.PoolEquipment>> =
        activeTenantId.flatMapLatest { tid ->
            poolEquipmentDao.getEquipmentForCustomer(
                customerId = customerId,
                tenantId = tid
            )
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getAllEquipmentForActiveTenant(): Flow<List<com.example.data.model.PoolEquipment>> =
        activeTenantId.flatMapLatest { tid ->
            poolEquipmentDao.getAllEquipmentForTenant(tid)
        }

    suspend fun savePoolEquipment(equipment: com.example.data.model.PoolEquipment) {
        val existing = if (equipment.id.isNotBlank()) poolEquipmentDao.getEquipmentById(equipment.id) else null
        val now = maxOf(System.currentTimeMillis(), (existing?.lastModified ?: 0L) + 1L)
        val targetTenantId = resolveWriteTenantId(equipment.tenantId)
        val resolvedId = equipment.id.ifBlank { "eq_${now}" }
        val normalized = equipment.copy(
            id = resolvedId,
            tenantId = targetTenantId,
            category = equipment.category.trim().take(60).ifBlank { com.example.data.model.EquipmentCategory.PUMP },
            manufacturer = equipment.manufacturer.trim().take(100),
            modelNumber = equipment.modelNumber.trim().take(120),
            serialNumber = equipment.serialNumber.trim().take(120),
            voltage = equipment.voltage.trim().take(60),
            horsepowerOrCapacity = equipment.horsepowerOrCapacity.trim().take(80),
            additionalSpecs = equipment.additionalSpecs.trim().take(400),
            notes = equipment.notes.trim().take(600),
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = now
        )
        BackupManager.clearDeletion(context, "pool_equipment", resolvedId)
        poolEquipmentDao.insertEquipment(normalized)
        updatePendingSyncCount()
        scheduleAutoBackup()
        if (normalized.customerId.isNotBlank()) {
            syncCustomerEquipmentSummary(normalized.customerId, targetTenantId)
            pushPoolEquipmentToCloudIfOnline(normalized)
        }
    }

    suspend fun syncCustomerEquipmentSummary(customerId: String, tenantId: String = activeTenantId.value) {
        if (customerId.isBlank()) return
        val targetTenantId = resolveWriteTenantId(tenantId)
        val cust = customerDao.getCustomerById(customerId) ?: return
        val allEquip = poolEquipmentDao.getEquipmentForCustomerDirect(customerId, targetTenantId)
        if (allEquip.isEmpty()) return
        val synthesized = com.example.util.EquipmentProfileEngine.synthesizeEquipmentNotes(allEquip)
        if (synthesized.isNotBlank() && synthesized != cust.equipmentNotes) {
            val updated = cust.copy(
                equipmentNotes = synthesized,
                syncStatus = SyncStatus.PENDING_SYNC,
                lastModified = maxOf(System.currentTimeMillis(), cust.lastModified + 1L)
            )
            customerDao.insertCustomer(updated)
            pushCustomerToCloudIfOnline(updated)
        }
    }

    suspend fun syncAllCustomerEquipmentSummaries() {
        val allEquip = poolEquipmentDao.getAllEquipmentDirect()
        if (allEquip.isEmpty()) return
        val byCust = allEquip.groupBy { it.customerId }
        for ((custId, equipList) in byCust) {
            if (custId.isBlank() || equipList.isEmpty()) continue
            val cust = customerDao.getCustomerById(custId) ?: continue
            val synthesized = com.example.util.EquipmentProfileEngine.synthesizeEquipmentNotes(equipList)
            if (synthesized.isNotBlank() && synthesized != cust.equipmentNotes) {
                val updated = cust.copy(
                    equipmentNotes = synthesized,
                    syncStatus = SyncStatus.PENDING_SYNC,
                    lastModified = maxOf(System.currentTimeMillis(), cust.lastModified + 1L)
                )
                customerDao.insertCustomer(updated)
                pushCustomerToCloudIfOnline(updated)
            }
        }
    }

    private fun pushPoolEquipmentToCloudIfOnline(equipment: com.example.data.model.PoolEquipment) {
        scope.launch {
            if (FirebaseApp.getApps(context).isEmpty()) return@launch
            val uid = Firebase.auth.currentUser?.uid
            if (uid.isNullOrBlank() || !checkNetworkConnection()) {
                scheduleBackgroundReconnectSync()
                updatePendingSyncCount()
                return@launch
            }
            val targetTenantId = resolveWriteTenantId(equipment.tenantId)
            val safeEqId = safeFirestoreId(equipment.id, "eq")
            try {
                val payload = poolEquipmentToMap(equipment.copy(tenantId = targetTenantId), uid)
                operationalCollectionRef(uid, "pool_equipment", targetTenantId)
                    .document(safeEqId)
                    .set(payload, SetOptions.merge())
                    .awaitResult()
                mirrorCollectionRefIfDualWrite(uid, "pool_equipment", targetTenantId)?.let { mirror ->
                    runCatching { mirror.document(safeEqId).set(payload, SetOptions.merge()).awaitResult() }
                }
                val current = poolEquipmentDao.getEquipmentById(equipment.id)
                if (current != null && current.lastModified <= equipment.lastModified) {
                    poolEquipmentDao.insertEquipment(current.copy(syncStatus = SyncStatus.SYNCED))
                }
                markSingleRecordCloudSynced()
                updatePendingSyncCount()
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Cloud sync pool equipment queued for retry: ${e.message}")
                scheduleBackgroundReconnectSync()
                updatePendingSyncCount()
            }
        }
    }

    suspend fun deletePoolEquipment(equipment: com.example.data.model.PoolEquipment) {
        BackupManager.recordDeletion(context, "pool_equipment", equipment.id)
        poolEquipmentDao.deleteEquipment(equipment)
        updatePendingSyncCount()
        scheduleAutoBackup()
        deleteEntityFromCloudIfOnline("pool_equipment", equipment.id, "eq")
    }

    /**
     * Module B — Automatically logs a completed equipment-linked repair work order
     * into the equipment's preventive/repair maintenance history (idempotent by workOrderId).
     */
    private suspend fun recordCompletedWorkOrderOnEquipment(workOrder: WorkOrder) {
        if (workOrder.equipmentId.isBlank()) return
        if (workOrder.status !in listOf("COMPLETED", "BILLED")) return
        val equipment = poolEquipmentDao.getEquipmentById(workOrder.equipmentId) ?: return
        val existingLogs = com.example.util.EquipmentProfileEngine.parseMaintenanceHistory(equipment.maintenanceHistoryJson)
        val logId = "wo_log_${workOrder.id}"
        if (existingLogs.any { it.id == logId }) return

        val report = workOrder.effectiveReport()
        val summary = buildString {
            append("Repair Completed: ")
            append(workOrder.category.ifBlank { "Equipment Service" })
            if (report.workPerformed.isNotBlank()) {
                append(" — ")
                append(report.workPerformed.trim().take(160))
            }
        }
        val notes = listOfNotNull(
            report.partsReplaced.takeIf { it.isNotBlank() }?.let { "Parts: $it" },
            workOrder.notes.takeIf { it.isNotBlank() && report.workPerformed.isBlank() }
        ).joinToString(" | ").take(300)

        val newEntry = com.example.util.EquipmentMaintenanceLog(
            id = logId,
            dateMillis = report.completedAt ?: System.currentTimeMillis(),
            technicianName = report.technicianName.ifBlank { workOrder.assignedTechnician.ifBlank { "Technician" } },
            taskSummary = summary,
            nextDueDateMillis = null,
            notes = notes
        )
        val updated = equipment.copy(
            maintenanceHistoryJson = com.example.util.EquipmentProfileEngine.serializeMaintenanceHistory(
                listOf(newEntry) + existingLogs
            )
        )
        savePoolEquipment(updated)
    }

    // ---- Module C: Service Quality Assurance Reviews ----

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getServiceQaReviewsForActiveTenant(): Flow<List<com.example.data.model.ServiceQaReviewEntity>> =
        activeTenantId.flatMapLatest { tid ->
            serviceQaDao.getReviewsForTenant(tid)
        }

    suspend fun getServiceQaReviewByReportId(reportId: String): com.example.data.model.ServiceQaReviewEntity? =
        serviceQaDao.getByReportId(activeTenantId.value, reportId)

    suspend fun saveServiceQaReview(review: com.example.data.model.ServiceQaReviewEntity) {
        val targetTenantId = resolveWriteTenantId(review.tenantId)
        val normalized = review.copy(
            tenantId = targetTenantId,
            nonPunitivePolicyEnforced = true,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = System.currentTimeMillis()
        )
        serviceQaDao.insert(normalized)
        updatePendingSyncCount()
        pushServiceQaReviewToCloudIfOnline(normalized)
    }

    private fun pushServiceQaReviewToCloudIfOnline(review: com.example.data.model.ServiceQaReviewEntity) {
        scope.launch {
            if (FirebaseApp.getApps(context).isEmpty()) return@launch
            val uid = Firebase.auth.currentUser?.uid
            if (uid.isNullOrBlank() || !checkNetworkConnection()) return@launch
            val targetTenantId = resolveWriteTenantId(review.tenantId)
            val safeId = safeFirestoreId(review.id, "qa")
            try {
                val payload = mapOf(
                    "id" to review.id,
                    "userId" to uid,
                    "tenantId" to targetTenantId,
                    "reportId" to review.reportId,
                    "customerId" to review.customerId,
                    "customerName" to review.customerName,
                    "technicianName" to review.technicianName,
                    "serviceTimestamp" to review.serviceTimestamp,
                    "severity" to review.severity,
                    "exceptionsJson" to review.exceptionsJson,
                    "checklistCompletionPercent" to review.checklistCompletionPercent,
                    "photoVerified" to review.photoVerified,
                    "aiAdvisorySummary" to review.aiAdvisorySummary,
                    "nonPunitivePolicyEnforced" to true,
                    "reviewStatus" to review.reviewStatus,
                    "reviewedBy" to review.reviewedBy,
                    "reviewedAtMillis" to review.reviewedAtMillis,
                    "adminNotes" to review.adminNotes,
                    "lastModified" to review.lastModified
                )
                operationalCollectionRef(uid, "service_qa_reviews", targetTenantId)
                    .document(safeId)
                    .set(payload, SetOptions.merge())
                    .awaitResult()
                serviceQaDao.insert(review.copy(syncStatus = SyncStatus.SYNCED))
                updatePendingSyncCount()
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Service QA review cloud sync queued: ${e.message}")
            }
        }
    }

    // ---- Module D: Operational Automation Rules & Execution History ----

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getAutomationRulesForActiveTenant(): Flow<List<com.example.data.model.AutomationRuleEntity>> =
        activeTenantId.flatMapLatest { tid ->
            automationDao.getRulesForTenant(tid)
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getAutomationExecutionsForActiveTenant(): Flow<List<com.example.data.model.AutomationExecutionEntity>> =
        activeTenantId.flatMapLatest { tid ->
            automationDao.getExecutionsForTenant(tid)
        }

    suspend fun ensureDefaultAutomationRulesSeeded(tenantId: String = activeTenantId.value): List<com.example.data.model.AutomationRuleEntity> {
        val existing = automationDao.getRulesForTenantDirect(tenantId)
        if (existing.isNotEmpty()) return existing
        val starter = com.example.util.OperationalAutomationEngine.defaultStarterRules(tenantId)
        automationDao.insertRules(starter)
        return starter
    }

    suspend fun getAutomationExecutionsDirect(tenantId: String = activeTenantId.value): List<com.example.data.model.AutomationExecutionEntity> =
        automationDao.getExecutionsForTenantDirect(tenantId, limit = 500)

    suspend fun hasAutomationExecutionForKey(tenantId: String, idempotencyKey: String): Boolean =
        automationDao.hasExecutionForIdempotencyKey(tenantId, idempotencyKey)

    suspend fun saveAutomationRule(rule: com.example.data.model.AutomationRuleEntity) {
        val targetTenantId = resolveWriteTenantId(rule.tenantId)
        val normalized = rule.copy(
            tenantId = targetTenantId,
            requiresAdminApproval = rule.requiresAdminApproval ||
                com.example.util.OperationalAutomationEngine.isSensitiveAction(rule.actionType),
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = System.currentTimeMillis()
        )
        automationDao.insertRule(normalized)
        updatePendingSyncCount()
        pushAutomationRuleToCloudIfOnline(normalized)
    }

    suspend fun saveAutomationExecution(execution: com.example.data.model.AutomationExecutionEntity) {
        val targetTenantId = resolveWriteTenantId(execution.tenantId)
        val normalized = execution.copy(
            tenantId = targetTenantId,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = System.currentTimeMillis()
        )
        automationDao.insertExecution(normalized)
        updatePendingSyncCount()
        pushAutomationExecutionToCloudIfOnline(normalized)
    }

    private fun buildAutomationExecutor(): com.example.util.AutomationActionExecutor =
        com.example.util.AutomationActionExecutor(
            automationDao = automationDao,
            distributedClaimAcquirer = { runningCandidate ->
                tryAcquireDistributedCloudLeaseIfOnline(runningCandidate)
            },
            onExecutionPersisted = { persistedExec, persistedAttempt ->
                updatePendingSyncCount()
                pushAutomationExecutionToCloudIfOnline(persistedExec)
                if (persistedAttempt != null) {
                    pushAutomationAttemptToCloudIfOnline(persistedAttempt)
                }
            }
        )

    /**
     * Authoritative atomic enqueue for pure rule evaluation candidates.
     * Enforces local unique `(tenantId, idempotencyKey)` AND cross-device Firestore
     * deterministic document creation (`aex_<sha256>`) via transaction when online.
     */
    suspend fun claimAndPersistAutomationExecutions(
        executions: List<com.example.data.model.AutomationExecutionEntity>
    ): List<com.example.data.model.AutomationExecutionEntity> {
        if (executions.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        val normalizedList = executions.map { exec ->
            val targetTenantId = resolveWriteTenantId(exec.tenantId)
            val deterministicId = com.example.util.OperationalAutomationEngine.deterministicExecutionId(
                targetTenantId,
                exec.idempotencyKey
            )
            exec.copy(
                id = deterministicId,
                tenantId = targetTenantId,
                syncStatus = SyncStatus.PENDING_SYNC,
                lastModified = now
            )
        }
        val executor = buildAutomationExecutor()
        val created = executor.enqueueEvaluatedCandidates(
            candidates = normalizedList,
            distributedCreateGate = { candidate ->
                tryCreateExecutionInCloudAtomicallyIfOnline(candidate)
            }
        )
        if (created.isNotEmpty()) {
            updatePendingSyncCount()
        }
        return created
    }

    suspend fun saveAutomationExecutions(executions: List<com.example.data.model.AutomationExecutionEntity>) {
        claimAndPersistAutomationExecutions(executions)
    }

    suspend fun getAutomationAttemptsForExecution(
        tenantId: String = activeTenantId.value,
        executionId: String
    ): List<com.example.data.model.AutomationExecutionAttemptEntity> =
        automationDao.getAttemptsForExecution(tenantId, executionId)

    /**
     * Executes any automation (sensitive Admin-authorized or non-sensitive) through the separated
     * [com.example.util.AutomationActionExecutor] with distributed cross-device atomic leasing,
     * immutable attempt history preservation, and confirmed-completion-only transitions.
     */
    suspend fun executeAutomationWithAtomicClaim(
        execution: com.example.data.model.AutomationExecutionEntity,
        workerId: String,
        executionHost: String = com.example.data.model.AutomationExecutionHost.ANDROID_APP,
        isAdminAuthorized: Boolean,
        actionHandler: suspend (com.example.data.model.AutomationExecutionEntity) -> String
    ): com.example.util.AutomationExecutionOutcome {
        return buildAutomationExecutor().execute(
            execution = execution,
            workerId = workerId,
            executionHost = executionHost,
            isAdminAuthorized = isAdminAuthorized,
            actionHandler = actionHandler
        )
    }

    /**
     * Executes a non-sensitive queued/retrying automation through the hardened atomic lease lifecycle.
     * Refuses to auto-run any sensitive or approval-gated action.
     */
    suspend fun executeNonSensitiveAutomationExecution(
        execution: com.example.data.model.AutomationExecutionEntity,
        actor: String = "AutomationExecutor"
    ): com.example.data.model.AutomationExecutionEntity {
        if (!com.example.util.OperationalAutomationEngine.isNonSensitiveAutoRunnable(execution)) {
            return execution
        }
        val outcome = executeAutomationWithAtomicClaim(
            execution = execution,
            workerId = actor,
            executionHost = com.example.data.model.AutomationExecutionHost.ANDROID_APP,
            isAdminAuthorized = false
        ) { target ->
            when (target.actionType) {
                com.example.data.model.AutomationActionType.CREATE_ADMIN_ALERT -> {
                    "Confirmed advisory Admin alert recorded for ${target.targetEntityName}"
                }
                com.example.data.model.AutomationActionType.CREATE_QA_REVIEW -> {
                    "Confirmed QA review follow-up queued for ${target.targetEntityName}"
                }
                else -> throw IllegalStateException(
                    "Sensitive action '${target.actionType}' requires verified Admin authorization."
                )
            }
        }
        return when (outcome) {
            is com.example.util.AutomationExecutionOutcome.Succeeded -> outcome.execution
            is com.example.util.AutomationExecutionOutcome.RetryScheduled -> outcome.execution
            is com.example.util.AutomationExecutionOutcome.FailedPermanent -> outcome.execution
            is com.example.util.AutomationExecutionOutcome.SkippedAlreadyClaimedOrFinal -> outcome.currentExecution ?: execution
            is com.example.util.AutomationExecutionOutcome.RejectedUnauthorized -> execution
        }
    }

    /**
     * Atomically cancels a non-terminal execution (`QUEUED`, `AWAITING_APPROVAL`, `RETRYING`).
     */
    suspend fun cancelAutomationExecution(
        execution: com.example.data.model.AutomationExecutionEntity,
        actor: String,
        reason: String,
        isAdminActor: Boolean
    ): Result<com.example.data.model.AutomationExecutionEntity> {
        return buildAutomationExecutor().cancel(
            execution = execution,
            actor = actor,
            reason = reason,
            isAdminActor = isAdminActor
        )
    }

    /**
     * Cross-device atomic create gate: runs a Firestore transaction on the deterministic document ID
     * (`aex_<sha256>`). Returns true if this device won creation (or is offline); returns false if
     * another device or Cloud Function already created the execution in Firestore.
     */
    private suspend fun tryCreateExecutionInCloudAtomicallyIfOnline(
        execution: com.example.data.model.AutomationExecutionEntity
    ): Boolean {
        if (FirebaseApp.getApps(context).isEmpty()) return true
        val uid = Firebase.auth.currentUser?.uid
        if (uid.isNullOrBlank() || !checkNetworkConnection()) return true
        val targetTenantId = resolveWriteTenantId(execution.tenantId)
        val docRef = operationalCollectionRef(uid, "automation_executions", targetTenantId)
            .document(execution.id)
        return try {
            val payload = buildAutomationExecutionFirestoreMap(execution, uid, targetTenantId)
            val created = getFirestore().runTransaction { tx ->
                val snap = tx.get(docRef)
                if (snap.exists()) {
                    false
                } else {
                    tx.set(docRef, payload)
                    true
                }
            }.awaitResult()
            if (created) {
                automationDao.insertExecution(execution.copy(syncStatus = SyncStatus.SYNCED))
            }
            created
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Cross-device atomic create deferred offline: ${e.message}")
            true
        }
    }

    /**
     * Cross-device atomic lease transaction: ensures two devices or cloud workers cannot simultaneously
     * run the same automation execution. Returns true if this worker acquired the cloud lease (or is offline).
     */
    private suspend fun tryAcquireDistributedCloudLeaseIfOnline(
        runningCandidate: com.example.data.model.AutomationExecutionEntity
    ): Boolean {
        if (FirebaseApp.getApps(context).isEmpty()) return true
        val uid = Firebase.auth.currentUser?.uid
        if (uid.isNullOrBlank() || !checkNetworkConnection()) return true
        val targetTenantId = resolveWriteTenantId(runningCandidate.tenantId)
        val docRef = operationalCollectionRef(uid, "automation_executions", targetTenantId)
            .document(runningCandidate.id)
        val nowMillis = runningCandidate.claimedAtMillis ?: System.currentTimeMillis()
        return try {
            val wonLease = getFirestore().runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) {
                    // Doc not yet pushed to cloud; allow local execution and subsequent sync
                    return@runTransaction true
                }
                val remoteStatus = com.example.data.model.AutomationExecutionStatus.normalize(
                    snap.getString("status").orEmpty()
                )
                if (com.example.data.model.AutomationExecutionStatus.isTerminal(remoteStatus)) {
                    return@runTransaction false
                }
                if (remoteStatus == com.example.data.model.AutomationExecutionStatus.RUNNING) {
                    val remoteLeaseExp = snap.getLong("leaseExpiresAtMillis") ?: Long.MAX_VALUE
                    if (remoteLeaseExp > nowMillis) {
                        return@runTransaction false
                    }
                }
                tx.update(
                    docRef,
                    mapOf(
                        "status" to com.example.data.model.AutomationExecutionStatus.RUNNING,
                        "claimToken" to runningCandidate.claimToken,
                        "claimedBy" to runningCandidate.claimedBy,
                        "claimedAtMillis" to nowMillis,
                        "leaseExpiresAtMillis" to (runningCandidate.leaseExpiresAtMillis
                            ?: (nowMillis + com.example.util.OperationalAutomationEngine.DEFAULT_LEASE_DURATION_MS)),
                        "executionHost" to runningCandidate.executionHost,
                        "authorizedBy" to runningCandidate.authorizedBy,
                        "authorizedAtMillis" to runningCandidate.authorizedAtMillis,
                        "auditLogJson" to runningCandidate.auditLogJson,
                        "resultSummary" to runningCandidate.resultSummary,
                        "lastModified" to runningCandidate.lastModified
                    )
                )
                true
            }.awaitResult()
            wonLease
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            // If Firestore rules reject unauthorized sensitive action update, deny execution!
            val msg = e.message.orEmpty()
            if (msg.contains("PERMISSION_DENIED", ignoreCase = true)) {
                Log.w(TAG, "Server-side authorization denied automation execution ${runningCandidate.id}: $msg")
                return false
            }
            Log.w(TAG, "Distributed lease check unavailable offline; falling back to local atomic lease: $msg")
            true
        }
    }

    private fun buildAutomationExecutionFirestoreMap(
        execution: com.example.data.model.AutomationExecutionEntity,
        uid: String,
        targetTenantId: String
    ): Map<String, Any?> = mapOf(
        "id" to execution.id,
        "userId" to uid,
        "tenantId" to targetTenantId,
        "ruleId" to execution.ruleId,
        "ruleName" to execution.ruleName,
        "triggerType" to execution.triggerType,
        "actionType" to execution.actionType,
        "targetEntityId" to execution.targetEntityId,
        "targetEntityName" to execution.targetEntityName,
        "idempotencyKey" to execution.idempotencyKey,
        "status" to execution.status,
        "requiresAuthorization" to execution.requiresAuthorization,
        "authorizedBy" to execution.authorizedBy,
        "authorizedAtMillis" to execution.authorizedAtMillis,
        "retryCount" to execution.retryCount,
        "maxRetries" to execution.maxRetries,
        "nextRetryAtMillis" to execution.nextRetryAtMillis,
        "auditLogJson" to execution.auditLogJson,
        "attemptHistoryJson" to execution.attemptHistoryJson,
        "resultSummary" to execution.resultSummary,
        "claimToken" to execution.claimToken,
        "claimedBy" to execution.claimedBy,
        "claimedAtMillis" to execution.claimedAtMillis,
        "leaseExpiresAtMillis" to execution.leaseExpiresAtMillis,
        "executionHost" to execution.executionHost,
        "createdAtMillis" to execution.createdAtMillis,
        "lastModified" to execution.lastModified
    )

    /**
     * Synchronizes company-wide Central AI Gateway policy and cumulative daily/monthly usage counters
     * across authorized devices via tenant-scoped Firestore settings documents (zero API keys stored).
     */
    fun syncAiGatewayPolicyAndUsage(tenantId: String = activeTenantId.value) {
        scope.launch {
            if (FirebaseApp.getApps(context).isEmpty()) return@launch
            val uid = Firebase.auth.currentUser?.uid
            if (uid.isNullOrBlank() || !checkNetworkConnection()) return@launch
            val targetTenantId = resolveWriteTenantId(tenantId)
            try {
                val settingsCol = operationalCollectionRef(uid, "settings", targetTenantId)
                val remotePolicy = runCatching { settingsCol.document("ai_gateway").get().awaitResult().data }.getOrNull()
                val remoteUsage = runCatching { settingsCol.document("ai_gateway_usage").get().awaitResult().data }.getOrNull()
                com.example.util.CentralAiGateway.mergeCloudPolicyAndUsage(
                    context = context,
                    tenantId = targetTenantId,
                    policyData = remotePolicy,
                    usageData = remoteUsage
                )
                pushAiGatewayPolicyAndUsageIfOnline(targetTenantId)
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "AI Gateway cloud sync skipped: ${e.message}")
            }
        }
    }

    fun pushAiGatewayPolicyAndUsageIfOnline(tenantId: String = activeTenantId.value) {
        scope.launch {
            if (FirebaseApp.getApps(context).isEmpty()) return@launch
            val uid = Firebase.auth.currentUser?.uid
            if (uid.isNullOrBlank() || !checkNetworkConnection()) return@launch
            val targetTenantId = resolveWriteTenantId(tenantId)
            try {
                val settingsCol = operationalCollectionRef(uid, "settings", targetTenantId)
                val policyPayload = com.example.util.CentralAiGateway.exportPolicyForCloud() + ("userId" to uid)
                val usagePayload = com.example.util.CentralAiGateway.exportCumulativeCountersForCloud() + ("userId" to uid)
                runCatching {
                    settingsCol.document("ai_gateway").set(policyPayload, SetOptions.merge()).awaitResult()
                }.onFailure {
                    Log.w(TAG, "AI Gateway policy push skipped (may require Admin role): ${it.message}")
                }
                runCatching {
                    settingsCol.document("ai_gateway_usage").set(usagePayload, SetOptions.merge()).awaitResult()
                }.onFailure {
                    Log.w(TAG, "AI Gateway usage push skipped: ${it.message}")
                }
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "AI Gateway cloud push failed: ${e.message}")
            }
        }
    }

    private fun pushAutomationRuleToCloudIfOnline(rule: com.example.data.model.AutomationRuleEntity) {
        scope.launch {
            if (FirebaseApp.getApps(context).isEmpty()) return@launch
            val uid = Firebase.auth.currentUser?.uid
            if (uid.isNullOrBlank() || !checkNetworkConnection()) return@launch
            val targetTenantId = resolveWriteTenantId(rule.tenantId)
            val safeId = safeFirestoreId(rule.id, "arule")
            try {
                val payload = mapOf(
                    "id" to rule.id,
                    "userId" to uid,
                    "tenantId" to targetTenantId,
                    "name" to rule.name,
                    "description" to rule.description,
                    "triggerType" to rule.triggerType,
                    "conditionJson" to rule.conditionJson,
                    "actionType" to rule.actionType,
                    "requiresAdminApproval" to rule.requiresAdminApproval,
                    "isEnabled" to rule.isEnabled,
                    "maxRetries" to rule.maxRetries,
                    "lastTriggeredAtMillis" to rule.lastTriggeredAtMillis,
                    "lastModified" to rule.lastModified
                )
                operationalCollectionRef(uid, "automation_rules", targetTenantId)
                    .document(safeId)
                    .set(payload, SetOptions.merge())
                    .awaitResult()
                automationDao.insertRule(rule.copy(syncStatus = SyncStatus.SYNCED))
                updatePendingSyncCount()
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Automation rule cloud sync queued: ${e.message}")
            }
        }
    }

    private fun pushAutomationExecutionToCloudIfOnline(execution: com.example.data.model.AutomationExecutionEntity) {
        scope.launch {
            if (FirebaseApp.getApps(context).isEmpty()) return@launch
            val uid = Firebase.auth.currentUser?.uid
            if (uid.isNullOrBlank() || !checkNetworkConnection()) return@launch
            val targetTenantId = resolveWriteTenantId(execution.tenantId)
            val safeId = safeFirestoreId(execution.id, "aex")
            try {
                val payload = buildAutomationExecutionFirestoreMap(execution, uid, targetTenantId)
                operationalCollectionRef(uid, "automation_executions", targetTenantId)
                    .document(safeId)
                    .set(payload, SetOptions.merge())
                    .awaitResult()
                automationDao.insertExecution(execution.copy(syncStatus = SyncStatus.SYNCED))
                updatePendingSyncCount()
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Automation execution cloud sync queued: ${e.message}")
            }
        }
    }

    /**
     * Mirrors an immutable attempt record to `automation_executions/{executionId}/attempts/attempt_{n}`
     * using create-only semantics so retry history is durably preserved across devices.
     */
    private fun pushAutomationAttemptToCloudIfOnline(attempt: com.example.data.model.AutomationExecutionAttemptEntity) {
        scope.launch {
            if (FirebaseApp.getApps(context).isEmpty()) return@launch
            val uid = Firebase.auth.currentUser?.uid
            if (uid.isNullOrBlank() || !checkNetworkConnection()) return@launch
            val targetTenantId = resolveWriteTenantId(attempt.tenantId)
            val execDocId = safeFirestoreId(attempt.executionId, "aex")
            val attemptDocId = "attempt_${attempt.attemptNumber}"
            try {
                val payload = mapOf(
                    "id" to attempt.id,
                    "userId" to uid,
                    "tenantId" to targetTenantId,
                    "executionId" to attempt.executionId,
                    "idempotencyKey" to attempt.idempotencyKey,
                    "attemptNumber" to attempt.attemptNumber,
                    "claimToken" to attempt.claimToken,
                    "workerId" to attempt.workerId,
                    "executionHost" to attempt.executionHost,
                    "startedAtMillis" to attempt.startedAtMillis,
                    "finishedAtMillis" to (attempt.finishedAtMillis ?: System.currentTimeMillis()),
                    "outcomeStatus" to attempt.outcomeStatus,
                    "resultSummary" to attempt.resultSummary,
                    "errorMessage" to attempt.errorMessage
                )
                val attemptRef = operationalCollectionRef(uid, "automation_executions", targetTenantId)
                    .document(execDocId)
                    .collection("attempts")
                    .document(attemptDocId)
                getFirestore().runTransaction { tx ->
                    if (!tx.get(attemptRef).exists()) {
                        tx.set(attemptRef, payload)
                    }
                }.awaitResult()
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Immutable attempt cloud sync skipped: ${e.message}")
            }
        }
    }

    private val prefs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
    private val _syncInfo = MutableStateFlow(
        run {
            val cacheStatus = com.example.util.DailyDispatchCacheManager.getDispatchCacheStatus(context)
            SyncInfo(
                isOnline = checkNetworkConnection(),
                cachedDispatchStopsCount = cacheStatus.stopCount,
                cachedDispatchDay = cacheStatus.cachedDay,
                lastDispatchCachedAt = cacheStatus.cachedAtMillis,
                lastSyncTimestamp = prefs.getLong(KEY_LAST_SUCCESSFUL_SYNC_TS, 0L)
            )
        }
    )
    val syncInfo: StateFlow<SyncInfo> = _syncInfo.asStateFlow()
    private val _companyParameters = MutableStateFlow(
        CompanyChemicalParameters.fromJson(prefs.getString("chemical_parameters", null))
    )
    val companyParameters: StateFlow<CompanyChemicalParameters> = _companyParameters.asStateFlow()

    private val _dailyPoolTarget = MutableStateFlow(prefs.getInt(KEY_DAILY_POOL_TARGET, 4).coerceIn(1, 30))
    val dailyPoolTarget: StateFlow<Int> = _dailyPoolTarget.asStateFlow()

    private val _weeklyTargetMode = MutableStateFlow(
        runCatching {
            WeeklyTargetMode.valueOf(prefs.getString(KEY_WEEKLY_TARGET_MODE, WeeklyTargetMode.DAILY_GOAL.name) ?: WeeklyTargetMode.DAILY_GOAL.name)
        }.getOrDefault(WeeklyTargetMode.DAILY_GOAL)
    )
    val weeklyTargetMode: StateFlow<WeeklyTargetMode> = _weeklyTargetMode.asStateFlow()

    private val _includeSaturdayTarget = MutableStateFlow(prefs.getBoolean(KEY_INCLUDE_SATURDAY_TARGET, false))
    val includeSaturdayTarget: StateFlow<Boolean> = _includeSaturdayTarget.asStateFlow()

    private val _workOrders = MutableStateFlow(
        WorkOrderJsonCodec.fromJsonArrayString(prefs.getString("desktop_work_orders", null))
    )
    val workOrders: StateFlow<List<WorkOrder>> = _workOrders.asStateFlow()

    private val _workOrdersSyncState = MutableStateFlow(
        buildWorkOrdersSyncState(
            orders = _workOrders.value,
            source = WorkOrdersSyncSource.LOCAL_ONLY,
            lastSyncedAtMillis = prefs.getLong("desktop_work_orders_updated_at", 0L),
            isSyncing = false
        )
    )
    val workOrdersSyncState: StateFlow<WorkOrdersSyncState> = _workOrdersSyncState.asStateFlow()

    private val _routeNotes = MutableStateFlow(
        com.example.data.model.RouteStatusNoteJsonCodec.fromJsonArrayString(
            prefs.getString("desktop_route_notes", null)
        )
    )
    val routeNotes: StateFlow<List<com.example.data.model.RouteStatusNote>> = _routeNotes.asStateFlow()

    private val _dispatchConflicts = MutableStateFlow(loadDispatchConflictsFromPrefs())
    val dispatchConflicts: StateFlow<List<DispatchConflictRecord>> = _dispatchConflicts.asStateFlow()

    private val _dispatchSyncState = MutableStateFlow(
        when {
            _dispatchConflicts.value.isNotEmpty() -> DispatchSyncState.CONFLICT_DETECTED
            prefs.getString(KEY_PENDING_ROUTE_REORDERS, "[]") != "[]" &&
                !prefs.getString(KEY_PENDING_ROUTE_REORDERS, "[]").isNullOrBlank() -> DispatchSyncState.CLOUD_PENDING
            else -> DispatchSyncState.LOCAL_SAVED
        }
    )
    val dispatchSyncState: StateFlow<DispatchSyncState> = _dispatchSyncState.asStateFlow()

    private val companyPrefsListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "desktop_work_orders") {
            val loaded = WorkOrderJsonCodec.fromJsonArrayString(prefs.getString("desktop_work_orders", null))
            _workOrders.value = loaded
            _workOrdersSyncState.value = buildWorkOrdersSyncState(
                orders = loaded,
                source = _workOrdersSyncState.value.source,
                lastSyncedAtMillis = prefs.getLong("desktop_work_orders_updated_at", System.currentTimeMillis()),
                isSyncing = _workOrdersSyncState.value.isSyncing,
                lastError = _workOrdersSyncState.value.lastError
            )
        } else if (key == "desktop_route_notes") {
            _routeNotes.value = com.example.data.model.RouteStatusNoteJsonCodec.fromJsonArrayString(
                prefs.getString("desktop_route_notes", null)
            )
        }
    }

    private fun buildWorkOrdersSyncState(
        orders: List<WorkOrder>,
        source: WorkOrdersSyncSource,
        lastSyncedAtMillis: Long,
        isSyncing: Boolean = false,
        lastError: String? = null
    ): WorkOrdersSyncState {
        val summary = WorkOrder.computeSummary(orders)
        return WorkOrdersSyncState(
            isSyncing = isSyncing,
            source = source,
            lastSyncedAtMillis = lastSyncedAtMillis,
            totalCount = summary.totalCount,
            openAndScheduledCount = summary.openAndScheduledCount,
            lastError = lastError
        )
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var autoBackupJob: kotlinx.coroutines.Job? = null
    private var autoCloudBackupJob: kotlinx.coroutines.Job? = null
    @Volatile
    private var lastAutoCloudBackupAtMs: Long = 0L
    @Volatile
    private var initJob: kotlinx.coroutines.Job? = null
    private val initMutex = Mutex()
    private val syncMutex = Mutex()
    private val workOrdersSyncMutex = Mutex()
    private val listenerLock = Any()
    private val userCloudListeners = mutableListOf<ListenerRegistration>()
    private var companyParamsListener: ListenerRegistration? = null
    private var authStateListener: FirebaseAuth.AuthStateListener? = null
    private var activeListeningUid: String? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private val emailOutboxRelay by lazy { com.example.util.FirestoreEmailOutboxRelay(context) }

    init {
        prefs.registerOnSharedPreferenceChangeListener(companyPrefsListener)
        updatePendingSyncCount()
        checkAndSeedIfEmpty()
        listenToCompanyParameters()
        observeAuthAndAttachCloudListeners()
        registerNetworkCallback()
    }

    suspend fun awaitInitialization() {
        initJob?.join()
    }

    fun close() {
        runCatching { prefs.unregisterOnSharedPreferenceChangeListener(companyPrefsListener) }
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            networkCallback?.let { cb -> cm?.unregisterNetworkCallback(cb) }
            networkCallback = null
        }
        synchronized(listenerLock) {
            authStateListener?.let { listener ->
                runCatching {
                    if (FirebaseApp.getApps(context).isNotEmpty()) {
                        Firebase.auth.removeAuthStateListener(listener)
                    }
                }
            }
            authStateListener = null
            runCatching { companyParamsListener?.remove() }
            companyParamsListener = null
            userCloudListeners.forEach { reg -> runCatching { reg.remove() } }
            userCloudListeners.clear()
        }
        autoBackupJob?.cancel()
        autoBackupJob = null
        autoCloudBackupJob?.cancel()
        autoCloudBackupJob = null
        scope.cancel()
    }

    private fun isGoogleSignedIn(): Boolean = try {
        if (FirebaseApp.getApps(context).isEmpty()) false else Firebase.auth.currentUser != null
    } catch (_: Exception) {
        false
    }

    private fun getFirestore(): FirebaseFirestore {
        val databaseId = context.getString(R.string.firestore_database_id)
        return FirebaseFirestore.getInstance(FirebaseApp.getInstance(), databaseId)
    }

    fun scheduleAutoBackup() {
        BackupManager.bumpRevision(context)
        autoBackupJob?.cancel()
        autoBackupJob = scope.launch {
            try {
                kotlinx.coroutines.delay(250L)
                BackupManager.createAutoBackup(context, database)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Auto-backup warning: ${e.message}")
            }
        }
        scheduleAutoCloudBackupSnapshot()
    }

    /**
     * Debounced + throttled background refresh of `/users/{uid}/backups/latest` so the cloud
     * backup snapshot automatically stays current with real-time operational edits.
     */
    private fun scheduleAutoCloudBackupSnapshot() {
        if (!prefs.getBoolean("auto_cloud_sync_on_change", true)) return
        if (!isGoogleSignedIn() || !checkNetworkConnection()) return
        autoCloudBackupJob?.cancel()
        autoCloudBackupJob = scope.launch {
            try {
                kotlinx.coroutines.delay(15_000L)
                val now = System.currentTimeMillis()
                if (now - lastAutoCloudBackupAtMs < 120_000L) return@launch
                if (!isGoogleSignedIn() || !checkNetworkConnection()) return@launch
                lastAutoCloudBackupAtMs = now
                BackupManager.backupAllToCloud(context, database)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d(TAG, "Auto cloud snapshot deferred: ${e.message}")
            }
        }
    }

    /**
     * Flushes SQLite WAL + local JSON backup immediately when the app goes to the background
     * and enqueues WorkManager retry if any unsynced cloud edits remain.
     */
    fun flushOnAppBackground() {
        scope.launch {
            runCatching {
                BackupManager.checkpointDatabase(database)
                BackupManager.createAutoBackup(context, database, bumpRevision = false)
                if (hasQueuedOfflineItems()) {
                    if (isGoogleSignedIn() && checkNetworkConnection()) {
                        syncPendingDataNow()
                    } else {
                        scheduleBackgroundReconnectSync()
                    }
                }
            }.onFailure { e ->
                Log.w(TAG, "Background flush warning: ${e.message}")
            }
        }
    }

    /**
     * Wakes up Firestore transport immediately when the app returns to the foreground and pulls
     * fresh route stop completions directly from the server (throttled to max once every 2s) so
     * check-offs from the web portal appear on the phone in under a second even after Doze/idle.
     */
    fun onAppForeground() {
        val now = System.currentTimeMillis()
        if (now - lastForegroundSyncCheckAtMs < 2_000L) return
        lastForegroundSyncCheckAtMs = now
        scope.launch {
            runCatching {
                awaitInitialization()
                val online = checkNetworkConnection()
                val uid = currentFirebaseUidOrNull()
                if (uid == null || !online || isQuotaCooldownActive()) {
                    updatePendingSyncCount()
                    return@launch
                }
                getFirestore().enableNetwork()
                attachUserCloudListeners(uid)
                reconcileRouteStopsFromServerFast(uid)
                if (hasQueuedOfflineItems()) {
                    syncPendingDataNow()
                }
            }.onFailure { e ->
                if (isQuotaExhaustedError(e)) {
                    recordQuotaExhausted(e)
                } else {
                    Log.d(TAG, "Foreground route_stops refresh deferred: ${e.message}")
                }
            }
        }
    }

    private suspend fun reconcileRouteStopsFromServerFast(uid: String) {
        val targetTenant = activeTenantId.value
        val colRef = operationalCollectionRef(uid, "route_stops", targetTenant)
        // Push any locally pending stops first so we don't wait on a full sync pass
        val pendingLocal = routeStopDao.getPendingSyncStops()
        if (pendingLocal.isNotEmpty()) {
            for (s in pendingLocal) {
                val safeId = safeFirestoreId(s.id, "stop")
                val payload = stopToMap(s.copy(tenantId = resolveWriteTenantId(s.tenantId)), uid)
                colRef.document(safeId).set(payload, SetOptions.merge()).awaitResult()
                mirrorCollectionRefIfDualWrite(uid, "route_stops", targetTenant)?.let { mirror ->
                    runCatching { mirror.document(safeId).set(payload, SetOptions.merge()).awaitResult() }
                }
                val current = routeStopDao.getStopById(s.id)
                if (current != null && current.lastModified <= s.lastModified) {
                    routeStopDao.insertStop(current.copy(syncStatus = SyncStatus.SYNCED))
                }
            }
        }

        val remoteSnap = colRef.get(com.google.firebase.firestore.Source.SERVER).awaitResult()
        val changed = applyRemoteRouteStopSnapshotDocs(
            docs = remoteSnap.documents,
            uid = uid,
            fromCache = false,
            isAuthoritativeSnapshot = true,
            hasExplicitRemoved = false,
            pushTargetCollection = colRef
        )
        if (changed) {
            refreshDailyDispatchCache()
            updatePendingSyncCount()
            scheduleAutoBackup()
        }
    }

    private suspend fun applyRemoteRouteStopSnapshotDocs(
        docs: List<DocumentSnapshot>,
        uid: String,
        fromCache: Boolean,
        isAuthoritativeSnapshot: Boolean,
        hasExplicitRemoved: Boolean,
        pushTargetCollection: com.google.firebase.firestore.CollectionReference,
        allowDeleteMissingWhenRemoteEmpty: Boolean = true,
        forcePushMissing: Boolean = false
    ): Boolean {
        val remoteIds = mutableSetOf<String>()
        val remoteTsById = mutableMapOf<String, Long>()
        val existingStops = routeStopDao.getAllStopsDirect()
        val existingById = existingStops.associateBy { it.id }
        val prevConfirmed = BackupManager.getConfirmedCloudIds(context, uid, "route_stops")
        val toUpsert = mutableListOf<RouteStop>()
        val toDelete = mutableListOf<RouteStop>()
        val adoptedKeys = mutableListOf<Pair<String, String>>()
        var anyPushFailure = false

        for (doc in docs) {
            val id = doc.getString("id") ?: doc.id
            remoteIds.add(id)
            remoteIds.add(doc.id)
            val remoteMod = doc.getLong("lastModified")
                ?: (doc.get("lastModified") as? Number)?.toLong()
                ?: doc.getTimestamp("updatedAt")?.toDate()?.time
                ?: 0L
            remoteTsById[id] = remoteMod
            remoteTsById[doc.id] = remoteMod
            val delTs = BackupManager.getDeletedTimestamp(context, "route_stops", id)
            if (SyncTimestampPolicy.isDeletedByTombstone(delTs, remoteMod)) continue
            val existing = existingById[id]
            if (!SyncTimestampPolicy.shouldAdoptIncoming(
                    localTs = existing?.lastModified,
                    incomingTs = remoteMod,
                    localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED,
                    fromCache = fromCache
                )
            ) continue

            val customerId = doc.getString("customerId") ?: ""
            val dayOfWeek = doc.getString("dayOfWeek") ?: "Monday"
            val effectiveMod = SyncTimestampPolicy.effectiveIncomingTimestamp(remoteMod, existing?.lastModified)
            val incomingStop = RouteStop(
                id = id,
                tenantId = doc.getString("tenantId")?.takeIf { it.isNotBlank() }
                    ?: com.example.data.model.TenantConstants.FOUNDING_TENANT_ID,
                customerId = customerId,
                dayOfWeek = dayOfWeek,
                stopOrder = doc.getLong("stopOrder")?.toInt() ?: 1,
                isCompleted = doc.getBoolean("isCompleted") ?: false,
                completedAt = doc.getLong("completedAt")?.takeIf { it > 0 },
                notes = doc.getString("notes") ?: "",
                syncStatus = SyncStatus.SYNCED,
                lastModified = effectiveMod
            )
            if (existing != incomingStop) {
                toUpsert += incomingStop
            }
            if (isAuthoritativeSnapshot && !SyncTimestampPolicy.isSeededOrDefault(effectiveMod) && customerId.isNotBlank()) {
                adoptedKeys += customerId to dayOfWeek
            }
        }

        if (adoptedKeys.isNotEmpty()) {
            val adoptedIds = toUpsert.map { it.id }.toSet()
            for (local in existingStops) {
                if (local.id in adoptedIds || local.syncStatus != SyncStatus.SYNCED) continue
                if (!SyncTimestampPolicy.isSeededOrDefault(local.lastModified)) continue
                val shadowed = adoptedKeys.any { (cid, day) ->
                    local.customerId == cid && com.example.data.model.WeeklyProgressCalculator.matchesDay(local.dayOfWeek, day)
                }
                if (shadowed) {
                    toDelete += local
                }
            }
        }

        if (isAuthoritativeSnapshot) {
            val remoteWasEmpty = remoteIds.isEmpty()
            for (local in existingStops) {
                if (local in toDelete) continue
                val safeId = safeFirestoreId(local.id, "stop")
                val delTs = BackupManager.getDeletedTimestamp(context, "route_stops", local.id)
                if (SyncTimestampPolicy.isDeletedByTombstone(delTs, local.lastModified)) {
                    toDelete += local
                    BackupManager.removeCloudConfirmedId(context, "route_stops", local.id, uid)
                    BackupManager.removeCloudConfirmedId(context, "route_stops", safeId, uid)
                    continue
                }
                val remoteTs = remoteTsById[local.id] ?: remoteTsById[safeId]
                val wasConfirmed = local.id in prevConfirmed || safeId in prevConfirmed
                val shouldPush = if (remoteTs != null) {
                    SyncTimestampPolicy.shouldPushLocalToRemote(
                        local.lastModified,
                        remoteTs,
                        local.syncStatus != SyncStatus.SYNCED
                    )
                } else {
                    val isUneditedSeeded = SyncTimestampPolicy.isSeededOrDefault(local.lastModified) && local.syncStatus == SyncStatus.SYNCED
                    forcePushMissing ||
                        (!isUneditedSeeded && !wasConfirmed) ||
                        (remoteWasEmpty && isUneditedSeeded && !wasConfirmed) ||
                        local.syncStatus != SyncStatus.SYNCED
                }
                if (shouldPush && !isQuotaCooldownActive() && (forcePushMissing || !wasConfirmed || shouldAllowListenerReconcilePush(
                        key = "listener:route_stops:$safeId",
                        fingerprint = "${local.lastModified}:${remoteTs ?: 0L}",
                        cooldownMs = 60_000L
                    ))
                ) {
                    try {
                        val tenant = resolveWriteTenantId(local.tenantId)
                        setOperationalDocWithOptionalMirror(
                            uid = uid,
                            collection = "route_stops",
                            docId = safeId,
                            payload = stopToMap(local.copy(tenantId = tenant), uid),
                            tenantId = tenant,
                            rawId = local.id
                        )
                        if (local.syncStatus != SyncStatus.SYNCED) {
                            toUpsert += local.copy(syncStatus = SyncStatus.SYNCED)
                        }
                        remoteIds.add(local.id)
                        remoteIds.add(safeId)
                    } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        anyPushFailure = true
                        recordQuotaExhausted(e)
                    }
                } else if (!forcePushMissing &&
                    wasConfirmed &&
                    (remoteIds.isNotEmpty() || hasExplicitRemoved || (allowDeleteMissingWhenRemoteEmpty && remoteWasEmpty && existingStops.size <= 1)) &&
                    !(!allowDeleteMissingWhenRemoteEmpty && remoteWasEmpty && existingStops.size > 1) &&
                    local.syncStatus == SyncStatus.SYNCED && local.id !in remoteIds && safeId !in remoteIds
                ) {
                    BackupManager.recordDeletion(context, "route_stops", local.id, queueForCloud = false)
                    toDelete += local
                }
            }
            if (!anyPushFailure) {
                BackupManager.replaceCloudConfirmedIds(context, uid, "route_stops", remoteIds)
            } else if (remoteIds.isNotEmpty()) {
                BackupManager.addCloudConfirmedIds(context, uid, "route_stops", remoteIds)
            }
        }

        if (toUpsert.isNotEmpty() || toDelete.isNotEmpty()) {
            database.withTransaction {
                if (toUpsert.isNotEmpty()) {
                    routeStopDao.insertStops(toUpsert)
                }
                for (del in toDelete) {
                    routeStopDao.deleteStop(del)
                }
            }
            return true
        }
        return false
    }

    private fun registerNetworkCallback() {
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val callback = object : ConnectivityManager.NetworkCallback() {
                private fun triggerReconnectSync() {
                    val wasOffline = !_syncInfo.value.isOnline
                    _syncInfo.value = _syncInfo.value.copy(isOnline = true)
                    scope.launch {
                        awaitInitialization()
                        initMutex.withLock { /* wait for startup reconciliation before syncing */ }
                        val hasQueued = hasQueuedOfflineItems()
                        if (isGoogleSignedIn()) {
                            runCatching { syncWorkOrdersWithCloudAndLocal() }
                            runCatching { syncPendingDataNow() }
                        } else {
                            updatePendingSyncCount()
                        }
                        if (wasOffline || hasQueued) {
                            scheduleBackgroundReconnectSync()
                        }
                    }
                }

                override fun onAvailable(network: Network) {
                    triggerReconnectSync()
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities
                ) {
                    val hasInternet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                        networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    if (hasInternet && !_syncInfo.value.isOnline) {
                        triggerReconnectSync()
                    }
                }

                override fun onLost(network: Network) {
                    updatePendingSyncCount()
                }
            }
            cm.registerDefaultNetworkCallback(callback)
            networkCallback = callback
        }
    }

    fun scheduleBackgroundReconnectSync() {
        com.example.service.OfflineSyncWorker.enqueueOnReconnect(context)
    }

    suspend fun hasQueuedOfflineItems(): Boolean {
        if (prefs.getBoolean(KEY_WORK_ORDERS_CLOUD_DIRTY, false)) return true
        if (prefs.getBoolean(KEY_ROUTE_NOTES_CLOUD_DIRTY, false)) return true
        if (prefs.getBoolean(KEY_COMPANY_PARAMS_CLOUD_DIRTY, false)) return true
        if (BackupManager.getPendingCloudDeletes(context).isNotEmpty()) return true
        if (BackupManager.getAllDirtyCloudEntityCount(context) > 0) return true
        if (invoiceDao.getPendingSyncInvoices().isNotEmpty()) return true
        if (stripeConfigDao.getConfigDirect()?.syncStatus == SyncStatus.PENDING_SYNC) return true
        if (customerDao.getPendingSyncCustomers().isNotEmpty()) return true
        if (bodyOfWaterDao.getPendingSyncBodiesAll().isNotEmpty()) return true
        if (poolEquipmentDao.getPendingSyncEquipmentAll().isNotEmpty()) return true
        if (routeStopDao.getPendingSyncStops().isNotEmpty()) return true
        if (serviceReportDao.getPendingSyncReports().isNotEmpty()) return true
        if (waterChemistryDao.getPendingSyncReadings().isNotEmpty()) return true
        val activeTid = activeTenantId.value
        if (com.example.util.DailyDispatchCacheManager.getPendingPhotoUploads(context, activeTid).isNotEmpty()) return true
        if (com.example.util.DailyDispatchCacheManager.getPendingEmailDispatches(context, activeTid).isNotEmpty()) return true
        return false
    }

    private suspend fun hasPendingSyncOrPostUpdateWork(): Boolean {
        if (prefs.getInt(KEY_LAST_BILLING_CLOUD_SYNC_VERSION, 0) != currentAppVersionCode) return true
        return hasQueuedOfflineItems()
    }

    suspend fun refreshDailyDispatchCache(
        dayOfWeek: String = defaultTodayDayName()
    ): com.example.util.DailyDispatchCacheManager.DispatchCacheStatus {
        val customers = customerDao.getAllCustomersDirect()
        val stops = routeStopDao.getAllStopsDirect()
        val status = com.example.util.DailyDispatchCacheManager.cacheDailyDispatch(
            context = context,
            dayOfWeek = dayOfWeek,
            customers = customers,
            routeStops = stops
        )
        _syncInfo.value = _syncInfo.value.copy(
            cachedDispatchStopsCount = status.stopCount,
            cachedDispatchDay = status.cachedDay,
            lastDispatchCachedAt = status.cachedAtMillis
        )
        return status
    }

    private fun defaultTodayDayName(): String {
        val cal = java.util.Calendar.getInstance()
        return when (cal.get(java.util.Calendar.DAY_OF_WEEK)) {
            java.util.Calendar.MONDAY -> "Monday"
            java.util.Calendar.TUESDAY -> "Tuesday"
            java.util.Calendar.WEDNESDAY -> "Wednesday"
            java.util.Calendar.THURSDAY -> "Thursday"
            java.util.Calendar.FRIDAY -> "Friday"
            java.util.Calendar.SATURDAY -> "Saturday"
            else -> "Monday"
        }
    }

    suspend fun reconcileBillingOnAppUpdate(): Int = initMutex.withLock {
        reconcileBillingOnAppUpdateLocked()
    }

    private suspend fun reconcileBillingOnAppUpdateLocked(): Int {
        val storedAppVersion = prefs.getInt(KEY_LAST_APP_VERSION, 0)
        if (storedAppVersion == currentAppVersionCode) return 0

        val mergedCount = BackupManager.mergeAllFromAutoBackupAfterUpdate(context, database)
        if (mergedCount > 0) {
            refreshWorkOrdersFromPrefs()
            refreshRouteNotesFromPrefs()
            reloadCompanyParametersFromPrefs()
        }
        val dupsRemoved = deduplicateDuplicateInvoices(awaitCloud = false)
        prefs.edit().putInt(KEY_LAST_APP_VERSION, currentAppVersionCode).apply()
        updatePendingSyncCount()
        Log.i(
            TAG,
            "Post-update full SQL reconciliation complete (prev=$storedAppVersion, curr=$currentAppVersionCode, merged=$mergedCount, dupsRemoved=$dupsRemoved)"
        )
        return mergedCount
    }

    private fun checkAndSeedIfEmpty() {
        initJob = scope.launch {
            var shouldTriggerCloudSync = false
            initMutex.withLock {
                try {
                    val count = customerDao.getCustomerCount()
                    val alreadySeeded = prefs.getBoolean(KEY_INITIAL_SEED_DONE, false)
                    if (count == 0) {
                        Log.i(TAG, "No customers found. Attempting auto-restore from local backup...")
                        val restored = BackupManager.restoreAutoBackup(context, database)
                        if (!restored && !alreadySeeded) {
                            Log.i(TAG, "No local backup found. Seeding initial accounts & route stops...")
                            PoolDatabase.seedDatabase(database, forceOverwrite = false)
                        }
                    }
                    // Ensure empty reference tables get initial seed ONLY on first run, never overwriting deleted items later
                    if (!alreadySeeded) {
                        PoolDatabase.seedDatabase(database, forceOverwrite = false)
                        prefs.edit().putBoolean(KEY_INITIAL_SEED_DONE, true).apply()
                    }
                    reconcileBillingOnAppUpdateLocked()
                    refreshDailyDispatchCache()
                    BackupManager.createAutoBackup(context, database)
                    updatePendingSyncCount()
                    shouldTriggerCloudSync = prefs.getInt(KEY_LAST_BILLING_CLOUD_SYNC_VERSION, 0) != currentAppVersionCode
                } catch (e: Exception) {
                    Log.w(TAG, "Database seed check error: ${e.message}")
                }
            }
            if (shouldTriggerCloudSync && checkNetworkConnection() && isGoogleSignedIn()) {
                scope.launch {
                    runCatching { syncPendingDataNow() }
                }
            }
        }
    }

    fun isOnline(): Boolean = checkNetworkConnection()

    private fun checkNetworkConnection(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    // Technicians (tenant-scoped via activeTenantId)
    @OptIn(ExperimentalCoroutinesApi::class)
    fun getAllTechnicians(): Flow<List<Technician>> =
        activeTenantId.flatMapLatest { tid -> technicianDao.getAllTechniciansForTenant(tid) }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getAllActiveTechnicians(): Flow<List<Technician>> =
        activeTenantId.flatMapLatest { tid -> technicianDao.getAllActiveTechniciansForTenant(tid) }

    suspend fun getTechnicianById(id: String): Technician? = technicianDao.getTechnicianById(id)
    suspend fun getTechnicianByPin(pin: String): Technician? {
        val cleanPin = pin.trim()
        if (cleanPin.isEmpty()) return null
        val techs = technicianDao.getAllTechniciansDirectForTenant(activeTenantId.value).filter { it.isActive }
        for (tech in techs) {
            if (com.example.util.CredentialHasher.verifyPin(cleanPin, tech.pin)) {
                if (!com.example.util.CredentialHasher.isHashed(tech.pin)) {
                    val upgraded = tech.copy(
                        pin = com.example.util.CredentialHasher.hashPin(cleanPin),
                        lastModified = maxOf(System.currentTimeMillis(), tech.lastModified + 1L)
                    )
                    BackupManager.markEntityCloudDirty(context, "technicians", upgraded.id)
                    technicianDao.insertTechnician(upgraded)
                    updatePendingSyncCount()
                    pushTechnicianToCloudIfOnline(upgraded)
                }
                return tech
            }
        }
        return null
    }

    suspend fun saveTechnician(technician: Technician) {
        BackupManager.clearDeletion(context, "technicians", technician.id)
        val existing = technicianDao.getTechnicianById(technician.id)
        val hashedPin = com.example.util.CredentialHasher.hashPin(technician.pin)
        val stamped = technician.copy(
            tenantId = resolveWriteTenantId(technician.tenantId),
            pin = hashedPin,
            lastModified = maxOf(System.currentTimeMillis(), (existing?.lastModified ?: 0L) + 1L)
        )
        BackupManager.markEntityCloudDirty(context, "technicians", stamped.id)
        technicianDao.insertTechnician(stamped)
        updatePendingSyncCount()
        scheduleAutoBackup()
        pushTechnicianToCloudIfOnline(stamped)
    }

    suspend fun deleteTechnician(technician: Technician) {
        val targetName = technician.name.trim()
        if (targetName.isNotEmpty()) {
            val now = System.currentTimeMillis()
            val affectedCustomers = customerDao.getAllCustomersDirect().filter {
                (technician.tenantId.isBlank() || it.tenantId == technician.tenantId) &&
                    it.assignedTechnician.trim().equals(targetName, ignoreCase = true)
            }
            for (cust in affectedCustomers) {
                saveCustomer(
                    cust.copy(
                        assignedTechnician = "",
                        syncStatus = SyncStatus.PENDING_SYNC,
                        lastModified = now
                    )
                )
            }
        }
        BackupManager.clearEntityCloudDirty(context, "technicians", technician.id)
        BackupManager.recordDeletion(context, "technicians", technician.id)
        technicianDao.deleteTechnician(technician)
        updatePendingSyncCount()
        scheduleAutoBackup()
        deleteTechnicianFromCloudIfOnline(technician.id)
    }

    suspend fun assignTechnicianToCustomer(customerId: String, technicianName: String) {
        val customer = customerDao.getCustomerById(customerId) ?: return
        val updated = customer.copy(
            assignedTechnician = technicianName,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = System.currentTimeMillis()
        )
        saveCustomer(updated)
    }

    // Chemicals SQLite Persistence (tenant-scoped via activeTenantId)
    @OptIn(ExperimentalCoroutinesApi::class)
    fun getAllChemicals(): Flow<List<ChemicalEntity>> =
        activeTenantId.flatMapLatest { tid -> chemicalDao.getAllChemicalsForTenant(tid) }

    suspend fun saveChemical(chemical: ChemicalEntity) {
        BackupManager.clearDeletion(context, "chemicals", chemical.id)
        val existing = chemicalDao.getChemicalById(chemical.id)
        val toSave = chemical.copy(
            tenantId = resolveWriteTenantId(chemical.tenantId),
            lastRestocked = maxOf(System.currentTimeMillis(), (existing?.lastRestocked ?: 0L) + 1L)
        )
        BackupManager.markEntityCloudDirty(context, "chemicals", toSave.id)
        chemicalDao.insertChemical(toSave)
        updatePendingSyncCount()
        scheduleAutoBackup()
        pushChemicalToCloudIfOnline(toSave)
    }

    suspend fun updateChemicalStock(id: String, newQuantity: Double) {
        val existing = chemicalDao.getChemicalById(id) ?: return
        BackupManager.clearDeletion(context, "chemicals", id)
        val updated = existing.copy(
            quantity = newQuantity,
            lastRestocked = maxOf(System.currentTimeMillis(), existing.lastRestocked + 1L)
        )
        BackupManager.markEntityCloudDirty(context, "chemicals", updated.id)
        chemicalDao.updateChemical(updated)
        updatePendingSyncCount()
        scheduleAutoBackup()
        pushChemicalToCloudIfOnline(updated)
    }

    suspend fun restockChemical(id: String, addedAmount: Double) {
        val existing = chemicalDao.getChemicalById(id) ?: return
        BackupManager.clearDeletion(context, "chemicals", id)
        val updated = existing.copy(
            quantity = existing.quantity + addedAmount,
            lastRestocked = maxOf(System.currentTimeMillis(), existing.lastRestocked + 1L)
        )
        BackupManager.markEntityCloudDirty(context, "chemicals", updated.id)
        chemicalDao.updateChemical(updated)
        updatePendingSyncCount()
        scheduleAutoBackup()
        pushChemicalToCloudIfOnline(updated)
    }

    suspend fun deleteChemical(chemical: ChemicalEntity) {
        BackupManager.clearEntityCloudDirty(context, "chemicals", chemical.id)
        BackupManager.recordDeletion(context, "chemicals", chemical.id)
        chemicalDao.deleteChemical(chemical)
        updatePendingSyncCount()
        scheduleAutoBackup()
        deleteChemicalFromCloudIfOnline(chemical.id)
    }

    suspend fun seedTruckChemicalLoadout(truckLocation: String): Int {
        val targetTenantId = resolveWriteTenantId("")
        val existing = chemicalDao.getAllChemicalsListForTenant(targetTenantId)
        val now = System.currentTimeMillis()
        val toAdd = com.example.util.ChemicalInventoryDeductionEngine.buildStandardTruckLoadout(
            truckLocation = truckLocation,
            tenantId = targetTenantId,
            existingInventory = existing,
            nowMillis = now
        )
        if (toAdd.isEmpty()) return 0
        for (chem in toAdd) {
            BackupManager.clearDeletion(context, "chemicals", chem.id)
            BackupManager.markEntityCloudDirty(context, "chemicals", chem.id)
        }
        chemicalDao.insertChemicals(toAdd)
        BackupManager.bumpRevision(context, now)
        updatePendingSyncCount()
        scheduleAutoBackup()
        for (chem in toAdd) {
            pushChemicalToCloudIfOnline(chem)
        }
        return toAdd.size
    }

    suspend fun applySupplierInvoicePrices(
        lineItems: List<com.example.util.ParsedInvoiceLineItem>,
        includeTax: Boolean = false,
        taxRate: Double = com.example.util.SupplierInvoicePriceParser.DEFAULT_FL_TAX_RATE,
        onlyOverwriteLegacyDefaults: Boolean = false,
        addPurchasedQtyToLocation: String? = null,
        createMissingSkusAtLocation: String? = "Truck #1"
    ): com.example.util.InvoicePriceApplicationResult {
        val targetTenantId = resolveWriteTenantId("")
        val existing = chemicalDao.getAllChemicalsListForTenant(targetTenantId)
        val now = System.currentTimeMillis()
        val result = com.example.util.SupplierInvoicePriceParser.applyInvoicePricesToInventory(
            lineItems = lineItems,
            existingInventory = existing,
            tenantId = targetTenantId,
            includeTax = includeTax,
            taxRate = taxRate,
            onlyOverwriteLegacyDefaults = onlyOverwriteLegacyDefaults,
            addPurchasedQtyToLocation = addPurchasedQtyToLocation,
            createMissingSkusAtLocation = createMissingSkusAtLocation,
            nowMillis = now
        )
        if (result.allAffected.isEmpty()) return result
        val isSilentDefaultCalibration = onlyOverwriteLegacyDefaults && addPurchasedQtyToLocation == null
        for (chem in result.updatedChemicals) {
            BackupManager.clearDeletion(context, "chemicals", chem.id)
            if (!isSilentDefaultCalibration) {
                BackupManager.markEntityCloudDirty(context, "chemicals", chem.id)
            }
            chemicalDao.updateChemical(chem)
        }
        if (result.newlyCreatedChemicals.isNotEmpty()) {
            for (chem in result.newlyCreatedChemicals) {
                BackupManager.clearDeletion(context, "chemicals", chem.id)
                if (!isSilentDefaultCalibration) {
                    BackupManager.markEntityCloudDirty(context, "chemicals", chem.id)
                }
            }
            chemicalDao.insertChemicals(result.newlyCreatedChemicals)
        }
        BackupManager.bumpRevision(context, now)
        updatePendingSyncCount()
        scheduleAutoBackup()
        if (!isSilentDefaultCalibration) {
            for (chem in result.allAffected) {
                pushChemicalToCloudIfOnline(chem)
            }
        }
        return result
    }

    suspend fun calibrateScpInvoicePricesIfNeeded() {
        val prefs = context.getSharedPreferences("pool_pro_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("scp_invoice_prices_v1_applied", false)) return
        val targetTenantId = resolveWriteTenantId("")
        val existing = chemicalDao.getAllChemicalsListForTenant(targetTenantId)
        if (existing.isEmpty()) return
        val latestLines = com.example.util.SupplierInvoicePriceParser.consolidateLatestLineItems(
            com.example.util.SupplierInvoicePriceParser.BUNDLED_SCP_INVOICES
        )
        applySupplierInvoicePrices(
            lineItems = latestLines,
            includeTax = false,
            taxRate = com.example.util.SupplierInvoicePriceParser.DEFAULT_FL_TAX_RATE,
            onlyOverwriteLegacyDefaults = true,
            addPurchasedQtyToLocation = null,
            createMissingSkusAtLocation = "Truck #1"
        )
        prefs.edit().putBoolean("scp_invoice_prices_v1_applied", true).apply()
    }

    // Customers (tenant-scoped via activeTenantId)
    @OptIn(ExperimentalCoroutinesApi::class)
    fun getAllActiveCustomers(): Flow<List<Customer>> =
        activeTenantId.flatMapLatest { tid -> customerDao.getAllActiveCustomersForTenant(tid) }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getAllCustomers(): Flow<List<Customer>> =
        activeTenantId.flatMapLatest { tid -> customerDao.getAllCustomersForTenant(tid) }

    suspend fun getCustomerById(id: String): Customer? = customerDao.getCustomerById(id)

    suspend fun saveCustomer(customer: Customer) {
        BackupManager.clearDeletion(context, "customers", customer.id)
        val toSave = customer.copy(
            tenantId = resolveWriteTenantId(customer.tenantId),
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = System.currentTimeMillis()
        )
        customerDao.insertCustomer(toSave)
        updatePendingSyncCount()
        scheduleAutoBackup()

        if (checkNetworkConnection()) {
            pushCustomerToCloudIfOnline(toSave)
        }
    }

    suspend fun deleteCustomer(customer: Customer) {
        BackupManager.recordDeletion(context, "customers", customer.id)
        customerDao.deleteCustomer(customer)
        updatePendingSyncCount()
        scheduleAutoBackup()
        deleteCustomerFromCloudIfOnline(customer.id)
    }

    suspend fun reassignCustomerRoute(customerId: String, newDayOfWeek: String, newStopOrder: Int) {
        val now = System.currentTimeMillis()
        customerDao.updateRouteDayAndOrder(
            customerId = customerId,
            dayOfWeek = newDayOfWeek,
            stopOrder = newStopOrder,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = now
        )
        val updated = customerDao.getCustomerById(customerId)
        if (updated != null && checkNetworkConnection()) {
            pushCustomerToCloudIfOnline(updated)
        }
        updatePendingSyncCount()
        scheduleAutoBackup()
    }

    suspend fun resolveCanonicalTechnicianId(
        technicianId: String? = null,
        technicianName: String? = null
    ): String {
        val explicitId = technicianId?.trim().orEmpty()
        if (explicitId.isNotBlank() && !explicitId.equals("ALL", ignoreCase = true)) {
            return explicitId
        }
        val cleanName = technicianName?.trim().orEmpty()
        if (cleanName.isBlank() || cleanName.equals("ALL", ignoreCase = true)) {
            return "ALL"
        }
        val allTechs = runCatching { technicianDao.getAllTechniciansDirect() }.getOrDefault(emptyList())
        val matched = allTechs.firstOrNull { it.id.equals(cleanName, ignoreCase = true) }
            ?: allTechs.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
            ?: allTechs.firstOrNull { com.example.data.model.WeeklyProgressCalculator.matchesTechnician(it.name, cleanName) }
        return matched?.id ?: "tech_${cleanName.lowercase(java.util.Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "unassigned" }}"
    }

    fun buildAuthoritativeRouteDocId(
        tenantId: String,
        technicianId: String,
        dayOfWeek: String,
        serviceDate: String = ""
    ): String {
        val cleanTenant = tenantId.trim().lowercase(java.util.Locale.US)
            .replace(Regex("[^a-z0-9_\\-]"), "_").ifBlank { "tenant_rainbow_pools" }
        val cleanDay = dayOfWeek.trim().lowercase(java.util.Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_").ifBlank { "monday" }
        val cleanTech = technicianId.trim().lowercase(java.util.Locale.US)
            .replace(Regex("[^a-z0-9_\\-]"), "_").trim('_').ifBlank { "all" }
        val cleanDate = serviceDate.trim().replace(Regex("[^0-9\\-]"), "")
        return if (cleanDate.isNotBlank()) {
            safeFirestoreId("route_${cleanTenant}_${cleanDay}_${cleanDate}_$cleanTech", "route")
        } else {
            safeFirestoreId("route_${cleanTenant}_${cleanDay}_$cleanTech", "route")
        }
    }

    private fun buildRouteRevisionKey(
        dayOfWeek: String,
        technicianKey: String? = null,
        tenantId: String = activeTenantId.value
    ): String {
        val cleanTenant = tenantId.trim().lowercase(java.util.Locale.US)
            .replace(Regex("[^a-z0-9_\\-]"), "_").ifBlank { "tenant_rainbow_pools" }
        val cleanDay = dayOfWeek.trim().lowercase(java.util.Locale.US).ifBlank { "monday" }
        val cleanTech = technicianKey?.trim()?.lowercase(java.util.Locale.US)
            ?.replace(Regex("[^a-z0-9_\\-]+"), "_")
            ?.trim('_')
            ?.takeIf { it.isNotBlank() && it != "all" }
            ?: "all"
        return "route_revision_${cleanTenant}_${cleanDay}_$cleanTech"
    }

    fun getRouteRevision(
        dayOfWeek: String,
        technicianKey: String? = null,
        tenantId: String = activeTenantId.value
    ): Long {
        val specificRev = prefs.getLong(buildRouteRevisionKey(dayOfWeek, technicianKey, tenantId), 0L)
        val legacyRev = prefs.getLong(
            "route_revision_${dayOfWeek.trim().lowercase(java.util.Locale.US).ifBlank { "monday" }}_${
                technicianKey?.trim()?.lowercase(java.util.Locale.US)?.replace(Regex("[^a-z0-9]+"), "_")?.trim('_')?.ifBlank { "all" } ?: "all"
            }",
            0L
        )
        val dayWideRev = prefs.getLong(buildRouteRevisionKey(dayOfWeek, "ALL", tenantId), 0L)
        return maxOf(specificRev, legacyRev, dayWideRev)
    }

    fun bumpRouteRevision(
        dayOfWeek: String,
        technicianKey: String? = null,
        revisionTimestamp: Long = System.currentTimeMillis(),
        tenantId: String = activeTenantId.value
    ): Long {
        val current = getRouteRevision(dayOfWeek, technicianKey, tenantId)
        val nextRev = maxOf(current + 1L, revisionTimestamp)
        val legacyDay = dayOfWeek.trim().lowercase(java.util.Locale.US).ifBlank { "monday" }
        val legacyTech = technicianKey?.trim()?.lowercase(java.util.Locale.US)
            ?.replace(Regex("[^a-z0-9]+"), "_")?.trim('_')?.ifBlank { "all" } ?: "all"
        prefs.edit()
            .putLong(buildRouteRevisionKey(dayOfWeek, technicianKey, tenantId), nextRev)
            .putLong(buildRouteRevisionKey(dayOfWeek, "ALL", tenantId), nextRev)
            .putLong("route_revision_${legacyDay}_$legacyTech", nextRev)
            .apply()
        return nextRev
    }

    fun getQueuedDispatchOperations(): List<QueuedDispatchOperation> {
        val raw = prefs.getString(KEY_PENDING_ROUTE_REORDERS, "[]") ?: "[]"
        if (raw.isBlank() || raw == "[]") return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val idsArr = obj.optJSONArray("orderedCustomerIds") ?: org.json.JSONArray()
                    val ids = buildList {
                        for (j in 0 until idsArr.length()) {
                            val id = idsArr.optString(j).trim()
                            if (id.isNotBlank()) add(id)
                        }
                    }
                    add(
                        QueuedDispatchOperation(
                            operationId = obj.optString("operationId").ifBlank { "op_$i" },
                            tenantId = obj.optString("tenantId").ifBlank { activeTenantId.value },
                            dayOfWeek = obj.optString("dayOfWeek").ifBlank { "Monday" },
                            serviceDate = obj.optString("serviceDate", ""),
                            technicianId = obj.optString("technicianId").ifBlank { "ALL" },
                            technicianName = obj.optString("technicianName").ifBlank { "ALL" },
                            expectedRevision = obj.optLong("expectedRevision", 0L),
                            newRevision = obj.optLong("newRevision", 0L),
                            orderedCustomerIds = ids,
                            queuedAtMillis = obj.optLong("queuedAtMillis", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveQueuedDispatchOperations(ops: List<QueuedDispatchOperation>) {
        val arr = org.json.JSONArray()
        for (op in ops) {
            val obj = org.json.JSONObject()
            obj.put("operationId", op.operationId)
            obj.put("tenantId", op.tenantId)
            obj.put("dayOfWeek", op.dayOfWeek)
            obj.put("serviceDate", op.serviceDate)
            obj.put("technicianId", op.technicianId)
            obj.put("technicianName", op.technicianName)
            obj.put("expectedRevision", op.expectedRevision)
            obj.put("newRevision", op.newRevision)
            val idsArr = org.json.JSONArray()
            op.orderedCustomerIds.forEach { idsArr.put(it) }
            obj.put("orderedCustomerIds", idsArr)
            obj.put("queuedAtMillis", op.queuedAtMillis)
            arr.put(obj)
        }
        prefs.edit().putString(KEY_PENDING_ROUTE_REORDERS, arr.toString()).commit()
    }

    fun enqueueOfflineDispatchOperation(op: QueuedDispatchOperation) {
        val existing = getQueuedDispatchOperations().filterNot {
            it.tenantId.equals(op.tenantId, ignoreCase = true) &&
                it.dayOfWeek.equals(op.dayOfWeek, ignoreCase = true) &&
                it.technicianId.equals(op.technicianId, ignoreCase = true) &&
                it.serviceDate == op.serviceDate
        }
        saveQueuedDispatchOperations(existing + op)
        _dispatchSyncState.value = DispatchSyncState.CLOUD_PENDING
    }

    fun clearQueuedDispatchOperations() {
        prefs.edit().putString(KEY_PENDING_ROUTE_REORDERS, "[]").commit()
        if (_dispatchConflicts.value.isNotEmpty()) {
            _dispatchSyncState.value = DispatchSyncState.CONFLICT_DETECTED
        } else if (_dispatchSyncState.value == DispatchSyncState.CLOUD_PENDING) {
            _dispatchSyncState.value = DispatchSyncState.LOCAL_SAVED
        }
    }

    private fun loadDispatchConflictsFromPrefs(): List<DispatchConflictRecord> {
        val raw = prefs.getString(KEY_DISPATCH_CONFLICTS, "[]") ?: "[]"
        if (raw.isBlank() || raw == "[]") return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val idsArr = obj.optJSONArray("orderedCustomerIds") ?: org.json.JSONArray()
                    val ids = buildList {
                        for (j in 0 until idsArr.length()) {
                            val id = idsArr.optString(j, "").trim()
                            if (id.isNotBlank()) add(id)
                        }
                    }
                    val op = QueuedDispatchOperation(
                        operationId = obj.optString("operationId", "").ifBlank { "conflict_$i" },
                        tenantId = obj.optString("tenantId", com.example.data.model.TenantConstants.FOUNDING_TENANT_ID)
                            .ifBlank { com.example.data.model.TenantConstants.FOUNDING_TENANT_ID },
                        dayOfWeek = obj.optString("dayOfWeek", "Monday").ifBlank { "Monday" },
                        serviceDate = obj.optString("serviceDate", ""),
                        technicianId = obj.optString("technicianId", ""),
                        technicianName = obj.optString("technicianName", ""),
                        expectedRevision = obj.optLong("expectedRevision", 0L),
                        newRevision = obj.optLong("newRevision", 0L),
                        orderedCustomerIds = ids,
                        queuedAtMillis = obj.optLong("queuedAtMillis", 0L)
                    )
                    add(
                        DispatchConflictRecord(
                            operation = op,
                            remoteRevision = obj.optLong("remoteRevision", 0L),
                            remoteUpdatedAtMillis = obj.optLong("remoteUpdatedAtMillis", 0L),
                            detectedAtMillis = obj.optLong("detectedAtMillis", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveDispatchConflictsToPrefs(conflicts: List<DispatchConflictRecord>) {
        val arr = org.json.JSONArray()
        for (c in conflicts) {
            val obj = org.json.JSONObject()
            val op = c.operation
            obj.put("operationId", op.operationId)
            obj.put("tenantId", op.tenantId)
            obj.put("dayOfWeek", op.dayOfWeek)
            obj.put("serviceDate", op.serviceDate)
            obj.put("technicianId", op.technicianId)
            obj.put("technicianName", op.technicianName)
            obj.put("expectedRevision", op.expectedRevision)
            obj.put("newRevision", op.newRevision)
            obj.put("queuedAtMillis", op.queuedAtMillis)
            val idsArr = org.json.JSONArray()
            op.orderedCustomerIds.forEach { idsArr.put(it) }
            obj.put("orderedCustomerIds", idsArr)
            obj.put("remoteRevision", c.remoteRevision)
            obj.put("remoteUpdatedAtMillis", c.remoteUpdatedAtMillis)
            obj.put("detectedAtMillis", c.detectedAtMillis)
            arr.put(obj)
        }
        prefs.edit().putString(KEY_DISPATCH_CONFLICTS, arr.toString()).commit()
        _dispatchConflicts.value = conflicts
    }

    fun getDispatchConflicts(tenantId: String? = null): List<DispatchConflictRecord> {
        val target = tenantId?.trim()?.ifBlank { null }
        val all = _dispatchConflicts.value
        return if (target == null) all else all.filter {
            it.operation.tenantId.ifBlank { com.example.data.model.TenantConstants.FOUNDING_TENANT_ID } == target
        }
    }

    fun dismissDispatchConflict(operationId: String) {
        val remaining = _dispatchConflicts.value.filterNot { it.operation.operationId == operationId }
        saveDispatchConflictsToPrefs(remaining)
        _dispatchSyncState.value = when {
            remaining.isNotEmpty() -> DispatchSyncState.CONFLICT_DETECTED
            getQueuedDispatchOperations().isNotEmpty() -> DispatchSyncState.CLOUD_PENDING
            else -> DispatchSyncState.LOCAL_SAVED
        }
    }

    suspend fun retryDispatchConflictWithLatestRevision(
        operationId: String,
        customCommitter: (suspend (QueuedDispatchOperation, List<Customer>) -> Long)? = null
    ): Int {
        val conflict = _dispatchConflicts.value.firstOrNull { it.operation.operationId == operationId } ?: return 0
        val rebasedOp = conflict.operation.copy(
            expectedRevision = conflict.remoteRevision,
            newRevision = maxOf(conflict.operation.newRevision, conflict.remoteRevision + 1L),
            queuedAtMillis = System.currentTimeMillis()
        )
        val remainingConflicts = _dispatchConflicts.value.filterNot { it.operation.operationId == operationId }
        saveDispatchConflictsToPrefs(remainingConflicts)
        enqueueOfflineDispatchOperation(rebasedOp)
        return reconcilePendingRouteReordersWithCloud(customCommitter)
    }

    /**
     * Validates that a dispatch reorder operation does not cross tenant boundaries or
     * modify stops belonging to another technician's route.
     */
    fun validateDispatchScope(
        targetTenantId: String,
        targetTechnicianId: String?,
        targetTechnicianName: String?,
        customersToReorder: List<Customer>,
        allowCrossTechnicianReassignment: Boolean = false
    ): String? {
        val normalizedTenant = targetTenantId.trim().ifBlank { com.example.data.model.TenantConstants.FOUNDING_TENANT_ID }
        val crossTenantStop = customersToReorder.firstOrNull { cust ->
            val custTenant = cust.tenantId.trim().ifBlank { com.example.data.model.TenantConstants.FOUNDING_TENANT_ID }
            !custTenant.equals(normalizedTenant, ignoreCase = true)
        }
        if (crossTenantStop != null) {
            return "Cross-tenant dispatch modification denied: stop ${crossTenantStop.id} belongs to ${crossTenantStop.tenantId}, active tenant is $normalizedTenant"
        }

        val cleanTechId = targetTechnicianId?.trim().orEmpty()
        if (!allowCrossTechnicianReassignment &&
            cleanTechId.isNotBlank() &&
            !cleanTechId.equals("ALL", ignoreCase = true)
        ) {
            val crossTechStop = customersToReorder.firstOrNull { cust ->
                if (cust.assignedTechnicianId.isNotBlank()) {
                    !cust.assignedTechnicianId.equals(cleanTechId, ignoreCase = true)
                } else if (!targetTechnicianName.isNullOrBlank() && !targetTechnicianName.equals("ALL", ignoreCase = true)) {
                    cust.assignedTechnician.isNotBlank() &&
                        !com.example.data.model.WeeklyProgressCalculator.matchesTechnician(cust.assignedTechnician, targetTechnicianName)
                } else {
                    false
                }
            }
            if (crossTechStop != null) {
                return "Cross-technician route modification denied: stop ${crossTechStop.id} is assigned to ${crossTechStop.assignedTechnicianId.ifBlank { crossTechStop.assignedTechnician }} (target=$cleanTechId)"
            }
        }
        return null
    }

    /**
     * Commits a route dispatch revision and customer stop sequence inside an authoritative
     * Firestore Transaction (`firestore.runTransaction`), verifying that the remote route
     * document revision has not advanced past `expectedRevision`.
     */
    private suspend fun commitRouteDispatchTransactionToCloud(
        uid: String,
        tenantId: String,
        dayOfWeek: String,
        serviceDate: String,
        technicianId: String,
        technicianName: String,
        expectedRevision: Long?,
        newRevision: Long,
        updatedCustomers: List<Customer>
    ): Long {
        val firestore = getFirestore()
        val routeDocId = buildAuthoritativeRouteDocId(
            tenantId = tenantId,
            technicianId = technicianId,
            dayOfWeek = dayOfWeek,
            serviceDate = serviceDate
        )
        val routeDocRef = operationalCollectionRef(uid, "route_dispatch", tenantId).document(routeDocId)
        val customersColRef = operationalCollectionRef(uid, "customers", tenantId)

        val committedRevision = firestore.runTransaction { transaction ->
            val remoteSnap = transaction.get(routeDocRef)
            val remoteRevision = if (remoteSnap.exists()) {
                remoteSnap.getLong("revision") ?: 0L
            } else {
                0L
            }
            val remoteUpdatedAt = if (remoteSnap.exists()) {
                remoteSnap.getLong("updatedAtMillis") ?: remoteRevision
            } else {
                0L
            }
            if (expectedRevision != null && expectedRevision > 0L && remoteRevision > expectedRevision) {
                throw StaleCloudRouteException(
                    remoteRevision = remoteRevision,
                    remoteUpdatedAtMillis = remoteUpdatedAt
                )
            }

            val authoritativeRevision = maxOf(newRevision, remoteRevision + 1L)
            val dispatchPayload = mapOf<String, Any>(
                "userId" to uid,
                "tenantId" to tenantId,
                "dayOfWeek" to dayOfWeek.trim().take(30).ifBlank { "Monday" },
                "serviceDate" to serviceDate.trim().take(32),
                "technicianId" to technicianId.trim().take(128).ifBlank { "ALL" },
                "technicianName" to technicianName.trim().take(120).ifBlank { "ALL" },
                "revision" to authoritativeRevision,
                "orderedCustomerIds" to updatedCustomers.map { it.id }.distinct().take(500),
                "updatedAtMillis" to authoritativeRevision,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            transaction.set(routeDocRef, dispatchPayload, SetOptions.merge())

            if (updatedCustomers.size <= 200) {
                for (cust in updatedCustomers) {
                    val custDocId = safeFirestoreId(cust.id, "cust")
                    val payload = customerToMap(cust.copy(tenantId = tenantId), uid)
                    transaction.set(customersColRef.document(custDocId), payload, SetOptions.merge())
                }
            }
            authoritativeRevision
        }.awaitResult()

        if (updatedCustomers.size > 200) {
            pushCustomersBatchToCloudIfOnline(updatedCustomers)
        } else {
            mirrorCollectionRefIfDualWrite(uid, "route_dispatch", tenantId)?.let { mirror ->
                val dispatchPayload = mapOf<String, Any>(
                    "userId" to uid,
                    "tenantId" to tenantId,
                    "dayOfWeek" to dayOfWeek.trim().take(30).ifBlank { "Monday" },
                    "serviceDate" to serviceDate.trim().take(32),
                    "technicianId" to technicianId.trim().take(128).ifBlank { "ALL" },
                    "technicianName" to technicianName.trim().take(120).ifBlank { "ALL" },
                    "revision" to committedRevision,
                    "orderedCustomerIds" to updatedCustomers.map { it.id }.distinct().take(500),
                    "updatedAtMillis" to committedRevision,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                runCatching { mirror.document(routeDocId).set(dispatchPayload, SetOptions.merge()).awaitResult() }
            }
            database.withTransaction {
                val existingById = customerDao.getAllCustomersDirectForTenant(tenantId)
                    .associateBy { it.id }
                val syncedList = updatedCustomers.mapNotNull { pushed ->
                    val current = existingById[pushed.id]
                    if (current != null && current.lastModified <= pushed.lastModified) {
                        current.copy(syncStatus = SyncStatus.SYNCED)
                    } else null
                }
                if (syncedList.isNotEmpty()) {
                    customerDao.insertCustomers(syncedList)
                }
            }
        }
        return committedRevision
    }

    suspend fun reconcilePendingRouteReordersWithCloud(
        customCommitter: (suspend (QueuedDispatchOperation, List<Customer>) -> Long)? = null
    ): Int {
        val queued = getQueuedDispatchOperations()
        if (queued.isEmpty()) return 0
        val uid = currentFirebaseUidOrNull()
        if (customCommitter == null && (uid.isNullOrBlank() || !checkNetworkConnection())) {
            _dispatchSyncState.value = DispatchSyncState.CLOUD_PENDING
            return 0
        }

        val allCustomersByTenantAndId = customerDao.getAllCustomersDirect()
            .associateBy { it.tenantId.ifBlank { com.example.data.model.TenantConstants.FOUNDING_TENANT_ID } to it.id }
        val remaining = mutableListOf<QueuedDispatchOperation>()
        var reconciledCount = 0
        var sawConflict = false

        for (op in queued) {
            val opTenant = op.tenantId.ifBlank { com.example.data.model.TenantConstants.FOUNDING_TENANT_ID }
            val uniqueIds = op.orderedCustomerIds.distinct()
            val missingIds = uniqueIds.filter { allCustomersByTenantAndId[opTenant to it] == null }
            if (missingIds.isNotEmpty()) {
                Log.w(TAG, "Dispatch op ${op.operationId} references ${missingIds.size} missing customer ID(s) in tenant $opTenant")
            }
            val orderedCusts = uniqueIds.mapNotNull { allCustomersByTenantAndId[opTenant to it] }
            try {
                val committedRev = if (customCommitter != null) {
                    customCommitter(op, orderedCusts)
                } else {
                    commitRouteDispatchTransactionToCloud(
                        uid = uid!!,
                        tenantId = op.tenantId,
                        dayOfWeek = op.dayOfWeek,
                        serviceDate = op.serviceDate,
                        technicianId = op.technicianId,
                        technicianName = op.technicianName,
                        expectedRevision = op.expectedRevision.takeIf { it > 0L },
                        newRevision = op.newRevision,
                        updatedCustomers = orderedCusts
                    )
                }
                bumpRouteRevision(op.dayOfWeek, op.technicianId, committedRev, op.tenantId)
                if (op.technicianName.isNotBlank()) {
                    bumpRouteRevision(op.dayOfWeek, op.technicianName, committedRev, op.tenantId)
                }
                reconciledCount++
            } catch (stale: StaleCloudRouteException) {
                sawConflict = true
                bumpRouteRevision(op.dayOfWeek, op.technicianId, stale.remoteRevision, op.tenantId)
                if (op.technicianName.isNotBlank()) {
                    bumpRouteRevision(op.dayOfWeek, op.technicianName, stale.remoteRevision, op.tenantId)
                }
                val updatedConflicts = _dispatchConflicts.value
                    .filterNot {
                        it.operation.operationId == op.operationId || (
                            it.operation.tenantId == op.tenantId &&
                                it.operation.dayOfWeek.equals(op.dayOfWeek, ignoreCase = true) &&
                                it.operation.technicianId.equals(op.technicianId, ignoreCase = true) &&
                                it.operation.serviceDate == op.serviceDate
                            )
                    } + DispatchConflictRecord(
                    operation = op,
                    remoteRevision = stale.remoteRevision,
                    remoteUpdatedAtMillis = stale.remoteUpdatedAtMillis,
                    detectedAtMillis = System.currentTimeMillis()
                )
                saveDispatchConflictsToPrefs(updatedConflicts)
                Log.w(TAG, "Queued dispatch op ${op.operationId} preserved in conflict review queue (remoteRev=${stale.remoteRevision})")
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                remaining.add(op)
                Log.w(TAG, "Queued dispatch op ${op.operationId} kept in offline queue: ${e.message}")
            }
        }

        saveQueuedDispatchOperations(remaining)
        val hasPersistedConflicts = _dispatchConflicts.value.isNotEmpty()
        _dispatchSyncState.value = when {
            sawConflict || hasPersistedConflicts -> DispatchSyncState.CONFLICT_DETECTED
            remaining.isNotEmpty() -> DispatchSyncState.CLOUD_PENDING
            else -> DispatchSyncState.CLOUD_CONFIRMED
        }
        return reconciledCount
    }

    suspend fun reorderCustomerRouteStops(
        dayOfWeek: String,
        orderedCustomerIds: List<String>,
        technicianName: String? = null,
        expectedRouteRevision: Long? = null,
        technicianId: String? = null,
        serviceDate: String = "",
        allowCrossTechnicianReassignment: Boolean = false
    ): RouteReorderOutcome {
        val targetTenantId = resolveWriteTenantId("")
        val resolvedTechId = resolveCanonicalTechnicianId(technicianId, technicianName)
        val resolvedTechLabel = technicianName?.trim()?.ifBlank { resolvedTechId } ?: resolvedTechId
        val distinctIds = orderedCustomerIds.distinct()
        if (distinctIds.isEmpty()) {
            return RouteReorderOutcome.Applied(
                dayOfWeek = dayOfWeek,
                technicianName = resolvedTechLabel,
                updatedCount = 0,
                newRevision = getRouteRevision(dayOfWeek, resolvedTechId, targetTenantId),
                technicianId = resolvedTechId,
                syncState = _dispatchSyncState.value
            )
        }

        val allCurrent = customerDao.getAllCustomersDirect().associateBy { it.id }
        val targetCustomers = distinctIds.mapNotNull { allCurrent[it] }

        // Cross-tenant and cross-technician protection
        val scopeViolation = validateDispatchScope(
            targetTenantId = targetTenantId,
            targetTechnicianId = resolvedTechId,
            targetTechnicianName = technicianName,
            customersToReorder = targetCustomers,
            allowCrossTechnicianReassignment = allowCrossTechnicianReassignment
        )
        if (scopeViolation != null) {
            return RouteReorderOutcome.CrossScopeDenied(
                dayOfWeek = dayOfWeek,
                technicianId = resolvedTechId,
                reason = scopeViolation
            )
        }

        // Stale-route detection: check if route revision (by techId or techName) or any stop's lastModified advanced since caller's snapshot
        val currentRev = maxOf(
            getRouteRevision(dayOfWeek, resolvedTechId, targetTenantId),
            getRouteRevision(dayOfWeek, technicianName, targetTenantId)
        )
        if (expectedRouteRevision != null && expectedRouteRevision > 0L) {
            val latestCustomerMod = targetCustomers.maxOfOrNull { it.lastModified } ?: 0L
            if (currentRev > expectedRouteRevision || latestCustomerMod > expectedRouteRevision) {
                _dispatchSyncState.value = DispatchSyncState.CONFLICT_DETECTED
                return RouteReorderOutcome.StaleRouteDetected(
                    dayOfWeek = dayOfWeek,
                    technicianName = resolvedTechLabel,
                    expectedRevision = expectedRouteRevision,
                    currentRevision = maxOf(currentRev, latestCustomerMod),
                    latestModifiedMillis = latestCustomerMod,
                    technicianId = resolvedTechId
                )
            }
        }

        val now = maxOf(System.currentTimeMillis(), currentRev + 1L)
        val updatedCustomers = mutableListOf<Customer>()

        // Atomic Room SQLite transaction across all reordered stops
        database.withTransaction {
            val existingById = customerDao.getAllCustomersDirect().associateBy { it.id }
            distinctIds.forEachIndexed { index, id ->
                val existing = existingById[id]
                if (existing != null) {
                    val effectiveTechId = when {
                        !resolvedTechId.equals("ALL", ignoreCase = true) -> resolvedTechId
                        existing.assignedTechnicianId.isNotBlank() -> existing.assignedTechnicianId
                        else -> resolveCanonicalTechnicianId(null, existing.assignedTechnician)
                    }
                    val updated = existing.copy(
                        serviceDayOfWeek = dayOfWeek,
                        stopOrder = index + 1,
                        assignedTechnicianId = effectiveTechId,
                        isActive = true,
                        syncStatus = SyncStatus.PENDING_SYNC,
                        lastModified = now
                    )
                    updatedCustomers.add(updated)
                } else {
                    customerDao.updateRouteDayAndOrder(
                        customerId = id,
                        dayOfWeek = dayOfWeek,
                        stopOrder = index + 1,
                        syncStatus = SyncStatus.PENDING_SYNC,
                        lastModified = now
                    )
                }
            }
            if (updatedCustomers.isNotEmpty()) {
                customerDao.insertCustomers(updatedCustomers)
            }
        }

        var newRev = bumpRouteRevision(dayOfWeek, resolvedTechId, now, targetTenantId)
        if (!technicianName.isNullOrBlank()) {
            bumpRouteRevision(dayOfWeek, technicianName, newRev, targetTenantId)
        }

        val uid = currentFirebaseUidOrNull()
        val isOnlineAndSignedIn = !uid.isNullOrBlank() && checkNetworkConnection()
        var resultingSyncState = DispatchSyncState.LOCAL_SAVED

        if (updatedCustomers.isNotEmpty()) {
            val queuedOp = QueuedDispatchOperation(
                operationId = "dispatch_${targetTenantId}_${dayOfWeek}_${resolvedTechId}_$now",
                tenantId = targetTenantId,
                dayOfWeek = dayOfWeek,
                serviceDate = serviceDate,
                technicianId = resolvedTechId,
                technicianName = resolvedTechLabel,
                expectedRevision = expectedRouteRevision ?: 0L,
                newRevision = newRev,
                orderedCustomerIds = distinctIds,
                queuedAtMillis = now
            )
            if (isOnlineAndSignedIn) {
                try {
                    val cloudRev = commitRouteDispatchTransactionToCloud(
                        uid = uid!!,
                        tenantId = targetTenantId,
                        dayOfWeek = dayOfWeek,
                        serviceDate = serviceDate,
                        technicianId = resolvedTechId,
                        technicianName = resolvedTechLabel,
                        expectedRevision = expectedRouteRevision,
                        newRevision = newRev,
                        updatedCustomers = updatedCustomers
                    )
                    newRev = bumpRouteRevision(dayOfWeek, resolvedTechId, cloudRev, targetTenantId)
                    if (!technicianName.isNullOrBlank()) {
                        bumpRouteRevision(dayOfWeek, technicianName, cloudRev, targetTenantId)
                    }
                    resultingSyncState = DispatchSyncState.CLOUD_CONFIRMED
                    _dispatchSyncState.value = DispatchSyncState.CLOUD_CONFIRMED
                    markSingleRecordCloudSynced()
                } catch (stale: StaleCloudRouteException) {
                    bumpRouteRevision(dayOfWeek, resolvedTechId, stale.remoteRevision, targetTenantId)
                    if (!technicianName.isNullOrBlank()) {
                        bumpRouteRevision(dayOfWeek, technicianName, stale.remoteRevision, targetTenantId)
                    }
                    _dispatchSyncState.value = DispatchSyncState.CONFLICT_DETECTED
                    return RouteReorderOutcome.StaleRouteDetected(
                        dayOfWeek = dayOfWeek,
                        technicianName = resolvedTechLabel,
                        expectedRevision = expectedRouteRevision ?: currentRev,
                        currentRevision = stale.remoteRevision,
                        latestModifiedMillis = stale.remoteUpdatedAtMillis,
                        technicianId = resolvedTechId
                    )
                } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    enqueueOfflineDispatchOperation(queuedOp)
                    resultingSyncState = DispatchSyncState.CLOUD_PENDING
                    scheduleBackgroundReconnectSync()
                    Log.w(TAG, "Route dispatch transaction deferred to offline queue: ${e.message}")
                }
            } else {
                enqueueOfflineDispatchOperation(queuedOp)
                resultingSyncState = if (!uid.isNullOrBlank()) {
                    DispatchSyncState.CLOUD_PENDING
                } else {
                    DispatchSyncState.LOCAL_SAVED
                }
                _dispatchSyncState.value = resultingSyncState
                if (!uid.isNullOrBlank()) {
                    scheduleBackgroundReconnectSync()
                }
            }
        }

        updatePendingSyncCount()
        scheduleAutoBackup()
        return RouteReorderOutcome.Applied(
            dayOfWeek = dayOfWeek,
            technicianName = resolvedTechLabel,
            updatedCount = updatedCustomers.size,
            newRevision = newRev,
            technicianId = resolvedTechId,
            syncState = resultingSyncState
        )
    }

    /**
     * Atomically reorders multiple technicians' independent route stop sequences for a weekday
     * keyed by immutable technician ID (or name fallback) without ever merging different
     * technicians' routes into a single shared sequence.
     */
    suspend fun reorderTechnicianRoutesAtomically(
        dayOfWeek: String,
        orderedIdsByTechnician: Map<String, List<String>>,
        expectedDayRevision: Long? = null,
        technicianNamesById: Map<String, String> = emptyMap(),
        serviceDate: String = ""
    ): RouteReorderOutcome {
        val targetTenantId = resolveWriteTenantId("")
        val currentRev = getRouteRevision(dayOfWeek, "ALL", targetTenantId)
        val allCurrent = customerDao.getAllCustomersDirect().associateBy { it.id }
        val allTargetIds = orderedIdsByTechnician.values.flatten().distinct()
        val allTargetCustomers = allTargetIds.mapNotNull { allCurrent[it] }

        // Enforce cross-tenant isolation
        val tenantViolation = validateDispatchScope(
            targetTenantId = targetTenantId,
            targetTechnicianId = "ALL",
            targetTechnicianName = "ALL",
            customersToReorder = allTargetCustomers,
            allowCrossTechnicianReassignment = true
        )
        if (tenantViolation != null) {
            return RouteReorderOutcome.CrossScopeDenied(
                dayOfWeek = dayOfWeek,
                technicianId = "ALL",
                reason = tenantViolation
            )
        }

        if (expectedDayRevision != null && expectedDayRevision > 0L) {
            val latestCustomerMod = allTargetCustomers.maxOfOrNull { it.lastModified } ?: 0L
            val maxTechRev = orderedIdsByTechnician.keys.maxOfOrNull { techKey ->
                getRouteRevision(dayOfWeek, techKey, targetTenantId)
            } ?: 0L
            val highestKnownRev = maxOf(currentRev, maxTechRev, latestCustomerMod)
            if (highestKnownRev > expectedDayRevision) {
                _dispatchSyncState.value = DispatchSyncState.CONFLICT_DETECTED
                return RouteReorderOutcome.StaleRouteDetected(
                    dayOfWeek = dayOfWeek,
                    technicianName = "ALL",
                    expectedRevision = expectedDayRevision,
                    currentRevision = highestKnownRev,
                    latestModifiedMillis = latestCustomerMod,
                    technicianId = "ALL"
                )
            }
        }

        val now = maxOf(System.currentTimeMillis(), currentRev + 1L)
        val updatedCustomers = mutableListOf<Customer>()
        val updatedByCanonicalTechId = linkedMapOf<String, MutableList<Customer>>()
        val displayNamesByCanonicalTechId = linkedMapOf<String, String>()

        database.withTransaction {
            val existingById = customerDao.getAllCustomersDirect().associateBy { it.id }
            orderedIdsByTechnician.forEach { (rawTechKey, techStopIds) ->
                val displayNameHint = technicianNamesById[rawTechKey]
                val canonicalTechId = resolveCanonicalTechnicianId(rawTechKey, displayNameHint ?: rawTechKey)
                val resolvedDisplayName = displayNameHint
                    ?: existingById[techStopIds.firstOrNull()]?.assignedTechnician?.takeIf { it.isNotBlank() }
                    ?: rawTechKey
                displayNamesByCanonicalTechId[canonicalTechId] = resolvedDisplayName
                val bucket = updatedByCanonicalTechId.getOrPut(canonicalTechId) { mutableListOf() }

                techStopIds.distinct().forEachIndexed { index, id ->
                    val existing = existingById[id] ?: return@forEachIndexed
                    val updated = existing.copy(
                        serviceDayOfWeek = dayOfWeek,
                        stopOrder = index + 1,
                        assignedTechnicianId = canonicalTechId,
                        isActive = true,
                        syncStatus = SyncStatus.PENDING_SYNC,
                        lastModified = now
                    )
                    updatedCustomers.add(updated)
                    bucket.add(updated)
                }
            }
            if (updatedCustomers.isNotEmpty()) {
                customerDao.insertCustomers(updatedCustomers)
            }
        }

        updatedByCanonicalTechId.keys.forEach { techId ->
            bumpRouteRevision(dayOfWeek, techId, now, targetTenantId)
            displayNamesByCanonicalTechId[techId]?.let { name ->
                bumpRouteRevision(dayOfWeek, name, now, targetTenantId)
            }
        }
        var newRev = bumpRouteRevision(dayOfWeek, "ALL", now, targetTenantId)

        val uid = currentFirebaseUidOrNull()
        val isOnlineAndSignedIn = !uid.isNullOrBlank() && checkNetworkConnection()
        var resultingSyncState = DispatchSyncState.LOCAL_SAVED

        if (updatedCustomers.isNotEmpty()) {
            if (isOnlineAndSignedIn) {
                var allCloudConfirmed = true
                for ((techId, techCusts) in updatedByCanonicalTechId) {
                    val techName = displayNamesByCanonicalTechId[techId] ?: techId
                    val queuedOp = QueuedDispatchOperation(
                        operationId = "dispatch_${targetTenantId}_${dayOfWeek}_${techId}_$now",
                        tenantId = targetTenantId,
                        dayOfWeek = dayOfWeek,
                        serviceDate = serviceDate,
                        technicianId = techId,
                        technicianName = techName,
                        expectedRevision = expectedDayRevision ?: 0L,
                        newRevision = newRev,
                        orderedCustomerIds = techCusts.map { it.id },
                        queuedAtMillis = now
                    )
                    try {
                        val cloudRev = commitRouteDispatchTransactionToCloud(
                            uid = uid!!,
                            tenantId = targetTenantId,
                            dayOfWeek = dayOfWeek,
                            serviceDate = serviceDate,
                            technicianId = techId,
                            technicianName = techName,
                            expectedRevision = expectedDayRevision,
                            newRevision = newRev,
                            updatedCustomers = techCusts
                        )
                        newRev = maxOf(newRev, bumpRouteRevision(dayOfWeek, techId, cloudRev, targetTenantId))
                    } catch (stale: StaleCloudRouteException) {
                        bumpRouteRevision(dayOfWeek, techId, stale.remoteRevision, targetTenantId)
                        bumpRouteRevision(dayOfWeek, "ALL", stale.remoteRevision, targetTenantId)
                        _dispatchSyncState.value = DispatchSyncState.CONFLICT_DETECTED
                        return RouteReorderOutcome.StaleRouteDetected(
                            dayOfWeek = dayOfWeek,
                            technicianName = techName,
                            expectedRevision = expectedDayRevision ?: currentRev,
                            currentRevision = stale.remoteRevision,
                            latestModifiedMillis = stale.remoteUpdatedAtMillis,
                            technicianId = techId
                        )
                    } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        allCloudConfirmed = false
                        enqueueOfflineDispatchOperation(queuedOp)
                        Log.w(TAG, "Per-tech route transaction deferred to offline queue ($techId): ${e.message}")
                    }
                }
                resultingSyncState = if (allCloudConfirmed) {
                    DispatchSyncState.CLOUD_CONFIRMED
                } else {
                    DispatchSyncState.CLOUD_PENDING
                }
                _dispatchSyncState.value = resultingSyncState
            } else {
                for ((techId, techCusts) in updatedByCanonicalTechId) {
                    val techName = displayNamesByCanonicalTechId[techId] ?: techId
                    enqueueOfflineDispatchOperation(
                        QueuedDispatchOperation(
                            operationId = "dispatch_${targetTenantId}_${dayOfWeek}_${techId}_$now",
                            tenantId = targetTenantId,
                            dayOfWeek = dayOfWeek,
                            serviceDate = serviceDate,
                            technicianId = techId,
                            technicianName = techName,
                            expectedRevision = expectedDayRevision ?: 0L,
                            newRevision = newRev,
                            orderedCustomerIds = techCusts.map { it.id },
                            queuedAtMillis = now
                        )
                    )
                }
                resultingSyncState = if (!uid.isNullOrBlank()) {
                    DispatchSyncState.CLOUD_PENDING
                } else {
                    DispatchSyncState.LOCAL_SAVED
                }
                _dispatchSyncState.value = resultingSyncState
            }
        }

        updatePendingSyncCount()
        scheduleAutoBackup()
        return RouteReorderOutcome.Applied(
            dayOfWeek = dayOfWeek,
            technicianName = "ALL",
            updatedCount = updatedCustomers.size,
            newRevision = newRev,
            technicianId = "ALL",
            syncState = resultingSyncState
        )
    }

    // Route Stops (tenant-scoped via activeTenantId)
    @OptIn(ExperimentalCoroutinesApi::class)
    fun getStopsForDay(dayOfWeek: String): Flow<List<RouteStop>> =
        activeTenantId.flatMapLatest { tid -> routeStopDao.getStopsForDayForTenant(tid, dayOfWeek) }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getAllRouteStops(): Flow<List<RouteStop>> =
        activeTenantId.flatMapLatest { tid -> routeStopDao.getAllStopsForTenant(tid) }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getAllWaterChemistryReadings(): Flow<List<WaterChemistryReadingEntity>> =
        activeTenantId.flatMapLatest { tid -> waterChemistryDao.observeAllReadingsForTenant(tid) }

    fun updateDailyPoolTarget(target: Int) {
        val clamped = target.coerceIn(1, 30)
        prefs.edit().putInt(KEY_DAILY_POOL_TARGET, clamped).apply()
        _dailyPoolTarget.value = clamped
    }

    fun updateWeeklyTargetMode(mode: WeeklyTargetMode) {
        prefs.edit().putString(KEY_WEEKLY_TARGET_MODE, mode.name).apply()
        _weeklyTargetMode.value = mode
    }

    fun updateIncludeSaturdayTarget(include: Boolean) {
        prefs.edit().putBoolean(KEY_INCLUDE_SATURDAY_TARGET, include).apply()
        _includeSaturdayTarget.value = include
    }

    suspend fun saveRouteStop(stop: RouteStop) {
        val toSave = stop.copy(
            tenantId = resolveWriteTenantId(stop.tenantId),
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = System.currentTimeMillis()
        )
        routeStopDao.insertStop(toSave)
        updatePendingSyncCount()
        scheduleAutoBackup()
        if (checkNetworkConnection()) {
            pushRouteStopToCloudIfOnline(toSave)
        }
    }

    suspend fun saveRouteStops(stops: List<RouteStop>) {
        val now = System.currentTimeMillis()
        val updatedStops = stops.map {
            it.copy(syncStatus = SyncStatus.PENDING_SYNC, lastModified = now)
        }
        routeStopDao.insertStops(updatedStops)
        updatePendingSyncCount()
        scheduleAutoBackup()
        if (checkNetworkConnection()) {
            updatedStops.forEach { pushRouteStopToCloudIfOnline(it) }
        }
    }

    suspend fun markStopCompleted(stopId: String, completed: Boolean) {
        val now = System.currentTimeMillis()
        routeStopDao.markStopCompleted(
            stopId = stopId,
            completed = completed,
            completedAt = if (completed) now else null,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = now
        )
        val updated = routeStopDao.getStopById(stopId)
        if (updated != null && checkNetworkConnection()) {
            pushRouteStopToCloudIfOnline(updated)
        }
        BackupManager.bumpRevision(context, now)
        updatePendingSyncCount()
        scheduleAutoBackup()
    }

    suspend fun setCustomerStopCompleted(customer: Customer, dayOfWeek: String, completed: Boolean) {
        val now = System.currentTimeMillis()
        val effectiveDay = dayOfWeek.ifBlank { customer.serviceDayOfWeek.ifBlank { "Monday" } }
        val existingStops = routeStopDao.getStopsByCustomer(customer.id)
        val matchingDayStops = existingStops.filter {
            com.example.data.model.WeeklyProgressCalculator.matchesDay(it.dayOfWeek, effectiveDay)
        }
        val targets = matchingDayStops.ifEmpty { existingStops }
        if (targets.isNotEmpty()) {
            for (stop in targets) {
                val cleanedNotes = if (completed && com.example.util.FieldTechWorkflowHelper.isSkipStopNote(stop.notes)) {
                    ""
                } else {
                    stop.notes
                }
                val updated = stop.copy(
                    dayOfWeek = effectiveDay,
                    isCompleted = completed,
                    completedAt = if (completed) now else null,
                    notes = cleanedNotes,
                    syncStatus = SyncStatus.PENDING_SYNC,
                    lastModified = now
                )
                routeStopDao.insertStop(updated)
                if (checkNetworkConnection()) {
                    pushRouteStopToCloudIfOnline(updated)
                }
            }
        } else {
            val newStop = RouteStop(
                id = "stop_${customer.id}",
                customerId = customer.id,
                dayOfWeek = effectiveDay,
                stopOrder = customer.stopOrder,
                isCompleted = completed,
                completedAt = if (completed) now else null,
                notes = "",
                syncStatus = SyncStatus.PENDING_SYNC,
                lastModified = now
            )
            routeStopDao.insertStop(newStop)
            if (checkNetworkConnection()) {
                pushRouteStopToCloudIfOnline(newStop)
            }
        }
        BackupManager.bumpRevision(context, now)
        updatePendingSyncCount()
        scheduleAutoBackup()
    }

    suspend fun setCustomerStopSkipped(
        customer: Customer,
        dayOfWeek: String,
        reason: String,
        note: String = "",
        photoUri: String = "",
        technicianName: String = ""
    ) {
        val now = System.currentTimeMillis()
        val effectiveDay = dayOfWeek.ifBlank { customer.serviceDayOfWeek.ifBlank { "Monday" } }
        val techLabel = technicianName.ifBlank { customer.assignedTechnician.ifBlank { "Field Tech" } }
        val encodedSkip = com.example.util.FieldTechWorkflowHelper.encodeSkipStopNote(
            reason = reason,
            note = note,
            photoUri = photoUri,
            skippedAtMillis = now,
            skippedByTech = techLabel
        )
        val existingStops = routeStopDao.getStopsByCustomer(customer.id)
        val matchingDayStops = existingStops.filter {
            com.example.data.model.WeeklyProgressCalculator.matchesDay(it.dayOfWeek, effectiveDay)
        }
        val targets = matchingDayStops.ifEmpty { existingStops }
        if (targets.isNotEmpty()) {
            for (stop in targets) {
                val updated = stop.copy(
                    dayOfWeek = effectiveDay,
                    isCompleted = false,
                    completedAt = null,
                    notes = encodedSkip,
                    syncStatus = SyncStatus.PENDING_SYNC,
                    lastModified = now
                )
                routeStopDao.insertStop(updated)
                if (checkNetworkConnection()) {
                    pushRouteStopToCloudIfOnline(updated)
                }
            }
        } else {
            val newStop = RouteStop(
                id = "stop_${customer.id}",
                customerId = customer.id,
                dayOfWeek = effectiveDay,
                stopOrder = customer.stopOrder,
                isCompleted = false,
                completedAt = null,
                notes = encodedSkip,
                syncStatus = SyncStatus.PENDING_SYNC,
                lastModified = now
            )
            routeStopDao.insertStop(newStop)
            if (checkNetworkConnection()) {
                pushRouteStopToCloudIfOnline(newStop)
            }
        }

        // Notify Admin in Route Notes & Executive Briefing (synced to Firestore & Web Portal)
        val noteMsg = buildString {
            append("${customer.name} (${customer.address}) skipped — $reason")
            if (note.isNotBlank()) append(": ${note.trim()}")
            if (photoUri.isNotBlank()) append(" [Proof photo attached]")
        }
        addRouteStatusNote(
            dayOfWeek = effectiveDay,
            technicianName = techLabel,
            statusTag = "Skipped Stop",
            message = noteMsg,
            source = "android",
            awaitCloudSync = false
        )

        BackupManager.bumpRevision(context, now)
        updatePendingSyncCount()
        scheduleAutoBackup()
    }

    suspend fun clearCustomerStopSkipped(customer: Customer, dayOfWeek: String) {
        val now = System.currentTimeMillis()
        val effectiveDay = dayOfWeek.ifBlank { customer.serviceDayOfWeek.ifBlank { "Monday" } }
        val existingStops = routeStopDao.getStopsByCustomer(customer.id)
        val targets = existingStops.filter {
            com.example.data.model.WeeklyProgressCalculator.matchesDay(it.dayOfWeek, effectiveDay)
        }.ifEmpty { existingStops }
        for (stop in targets) {
            if (com.example.util.FieldTechWorkflowHelper.isSkipStopNote(stop.notes)) {
                val updated = stop.copy(
                    notes = "",
                    syncStatus = SyncStatus.PENDING_SYNC,
                    lastModified = now
                )
                routeStopDao.insertStop(updated)
                if (checkNetworkConnection()) {
                    pushRouteStopToCloudIfOnline(updated)
                }
            }
        }
        BackupManager.bumpRevision(context, now)
        updatePendingSyncCount()
        scheduleAutoBackup()
    }

    // Service Reports (tenant-scoped via activeTenantId)
    @OptIn(ExperimentalCoroutinesApi::class)
    fun getAllServiceReports(): Flow<List<ServiceReport>> =
        activeTenantId.flatMapLatest { tid -> serviceReportDao.getAllServiceReportsForTenant(tid) }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getServiceReportsWindowed(windowDays: Int): Flow<List<ServiceReport>> =
        activeTenantId.flatMapLatest { tid ->
            if (windowDays <= 0) {
                serviceReportDao.getAllServiceReportsForTenant(tid)
            } else {
                val cutoff = com.example.util.DatabaseScalingHelper.computeHistoryWindowStartMillis(windowDays)
                serviceReportDao.getRecentServiceReportsForTenant(tid, cutoff)
            }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getTotalServiceReportCount(): Flow<Int> =
        activeTenantId.flatMapLatest { tid -> serviceReportDao.getReportCountForTenant(tid) }

    suspend fun getCustomerReportsPaged(
        customerId: String,
        limit: Int = 25,
        offset: Int = 0
    ): List<ServiceReport> =
        serviceReportDao.getReportsForCustomerPagedForTenant(
            tenantId = activeTenantId.value,
            customerId = customerId,
            limit = limit,
            offset = offset
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getReportsForCustomer(customerId: String): Flow<List<ServiceReport>> =
        activeTenantId.flatMapLatest { tid -> serviceReportDao.getReportsForCustomerForTenant(tid, customerId) }

    suspend fun submitServiceReport(
        report: ServiceReport,
        markStopAsComplete: Boolean = true
    ): com.example.util.ChemicalDeductionResult {
        val now = System.currentTimeMillis()
        val targetTenantId = resolveWriteTenantId(report.tenantId)
        val canonicalId = if (report.customerId.isNotBlank()) {
            com.example.util.ServiceReportDeduplicator.canonicalDailyReportId(
                customerId = report.customerId,
                serviceTimestamp = report.serviceTimestamp,
                tenantId = targetTenantId,
                bodyOfWaterId = report.bodyOfWaterId
            )
        } else {
            report.id
        }
        val targetDayKey = com.example.util.ServiceReportDeduplicator.dayKey(report.serviceTimestamp)
        val targetBodyKey = report.bodyOfWaterId.trim()
        val existingAll = serviceReportDao.getAllReportsDirectForTenant(targetTenantId)
        val sameDayOthers = existingAll.filter { existing ->
            existing.id != report.id &&
                existing.id != canonicalId &&
                existing.customerId.equals(report.customerId, ignoreCase = true) &&
                existing.bodyOfWaterId.trim().equals(targetBodyKey, ignoreCase = true) &&
                com.example.util.ServiceReportDeduplicator.dayKey(existing.serviceTimestamp) == targetDayKey
        }
        val sameDayCanonicalExists = existingAll.any { it.id == canonicalId }
        val resolvedId = when {
            report.id.isBlank() -> canonicalId
            sameDayOthers.isNotEmpty() || sameDayCanonicalExists -> canonicalId
            else -> report.id
        }
        val sameDayCollisions = existingAll.filter { existing ->
            existing.id != resolvedId &&
                existing.customerId.equals(report.customerId, ignoreCase = true) &&
                existing.bodyOfWaterId.trim().equals(targetBodyKey, ignoreCase = true) &&
                com.example.util.ServiceReportDeduplicator.dayKey(existing.serviceTimestamp) == targetDayKey
        }
        // Capture previous same-day report (if editing/re-saving) so inventory adjusts strictly by delta (never double-deducts)
        val previousSameDayReport = existingAll.firstOrNull { it.id == resolvedId }
            ?: sameDayCollisions.maxByOrNull { it.lastModified }

        val inheritedPhoto = report.photoUri.ifBlank {
            sameDayCollisions.firstNotNullOfOrNull { it.photoUri.takeIf(String::isNotBlank) }.orEmpty()
        }
        val inheritedSentTs = report.sentToCustomerTimestamp
            ?: sameDayCollisions.mapNotNull { it.sentToCustomerTimestamp }.maxOrNull()

        BackupManager.clearDeletion(context, "service_reports", resolvedId)
        val updatedReport = report.copy(
            id = resolvedId,
            tenantId = targetTenantId,
            photoUri = inheritedPhoto,
            sentToCustomerTimestamp = inheritedSentTs,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = now
        )
        serviceReportDao.insertReport(updatedReport)

        // Automatically deduct chemical usage delta from the technician's truck inventory (or depot fallback)
        val currentInventory = chemicalDao.getAllChemicalsListForTenant(targetTenantId)
        val tenantTechnicians = technicianDao.getAllTechniciansDirectForTenant(targetTenantId)
        val deductionResult = com.example.util.ChemicalInventoryDeductionEngine.computeDeductionPlan(
            previousReport = previousSameDayReport,
            newReport = updatedReport,
            inventory = currentInventory,
            technicians = tenantTechnicians,
            saltBagWeightLbs = companyParameters.value.saltBagWeightLbs,
            nowMillis = now
        )
        if (deductionResult.updatedChemicals.isNotEmpty()) {
            val prevById = currentInventory.associateBy { it.id }
            for (updatedChem in deductionResult.updatedChemicals) {
                val prevTs = prevById[updatedChem.id]?.lastRestocked ?: 0L
                val stampedChem = updatedChem.copy(
                    lastRestocked = maxOf(updatedChem.lastRestocked, prevTs + 1L)
                )
                BackupManager.clearDeletion(context, "chemicals", stampedChem.id)
                BackupManager.markEntityCloudDirty(context, "chemicals", stampedChem.id)
                chemicalDao.insertChemical(stampedChem)
                pushChemicalToCloudIfOnline(stampedChem)
            }
        }

        // Remove any legacy/UUID same-day duplicates locally & queue cloud delete so duplicates never sync
        for (dup in sameDayCollisions) {
            BackupManager.recordDeletion(context, "service_reports", dup.id)
            serviceReportDao.deleteReport(dup)
            com.example.util.DailyDispatchCacheManager.markPhotoSynced(context, dup.id)
            deleteEntityFromCloudIfOnline("service_reports", dup.id, "rep")
        }

        // Queue local proof photo for compressed cloud sync so office/web sees it once signal returns
        if (updatedReport.photoUri.isNotBlank()) {
            com.example.util.DailyDispatchCacheManager.enqueuePhotoSync(
                context = context,
                reportId = updatedReport.id,
                customerId = updatedReport.customerId,
                photoUri = updatedReport.photoUri,
                nowMillis = now
            )
        }

        if (markStopAsComplete) {
            val customer = customerDao.getCustomerById(report.customerId)
            val scheduledDay = customer?.serviceDayOfWeek?.ifBlank { "Monday" } ?: "Monday"
            val existingStops = routeStopDao.getStopsByCustomer(report.customerId)
            var matchedScheduledDay = false
            if (existingStops.isNotEmpty()) {
                for (stop in existingStops) {
                    if (com.example.data.model.WeeklyProgressCalculator.matchesDay(stop.dayOfWeek, scheduledDay)) {
                        matchedScheduledDay = true
                    }
                    BackupManager.clearDeletion(context, "route_stops", stop.id)
                    val completedStop = stop.copy(
                        isCompleted = true,
                        completedAt = report.serviceTimestamp,
                        notes = report.technicianNotes.ifBlank { stop.notes },
                        syncStatus = SyncStatus.PENDING_SYNC,
                        lastModified = maxOf(now, report.serviceTimestamp)
                    )
                    routeStopDao.insertStop(completedStop)
                    if (checkNetworkConnection()) {
                        pushRouteStopToCloudIfOnline(completedStop)
                    }
                }
            }
            if (!matchedScheduledDay) {
                val defaultStopId = "stop_${report.customerId}"
                BackupManager.clearDeletion(context, "route_stops", defaultStopId)
                val newStop = RouteStop(
                    id = defaultStopId,
                    customerId = report.customerId,
                    dayOfWeek = scheduledDay,
                    stopOrder = customer?.stopOrder ?: 1,
                    isCompleted = true,
                    completedAt = report.serviceTimestamp,
                    notes = report.technicianNotes,
                    syncStatus = SyncStatus.PENDING_SYNC,
                    lastModified = maxOf(now, report.serviceTimestamp)
                )
                routeStopDao.insertStop(newStop)
                if (checkNetworkConnection()) {
                    pushRouteStopToCloudIfOnline(newStop)
                }
            }
        }

        BackupManager.bumpRevision(context, now)
        refreshDailyDispatchCache()
        updatePendingSyncCount()
        scheduleAutoBackup()

        if (checkNetworkConnection()) {
            pushReportToCloudIfOnline(updatedReport)
        } else {
            scheduleBackgroundReconnectSync()
        }
        return deductionResult
    }

    /**
     * Reconciles any same-day duplicate service reports (e.g., offline mobile submission + web
     * or legacy UUID report for the same customer on the same date) into a single canonical daily
     * record (`rep_<customerId>_<yyyyMMdd>`), deleting obsolete duplicate IDs both locally and in
     * Firestore with tombstones so duplicates never resurrect across devices.
     */
    suspend fun deduplicateServiceReports(awaitCloud: Boolean = false): Int {
        val allReports = serviceReportDao.getAllReportsDirect()
        val plan = com.example.util.ServiceReportDeduplicator.buildDeduplicationPlan(allReports)
        if (!plan.hasChanges) return 0

        for (canonical in plan.canonicalUpdates) {
            BackupManager.clearDeletion(context, "service_reports", canonical.id)
            serviceReportDao.insertReport(
                canonical.copy(syncStatus = SyncStatus.PENDING_SYNC)
            )
            if (canonical.photoUri.isNotBlank()) {
                com.example.util.DailyDispatchCacheManager.enqueuePhotoSync(
                    context = context,
                    reportId = canonical.id,
                    customerId = canonical.customerId,
                    photoUri = canonical.photoUri
                )
            }
            if (awaitCloud && checkNetworkConnection() && isGoogleSignedIn()) {
                val uid = currentFirebaseUidOrNull()
                if (uid != null) {
                    runCatching {
                        val safeId = safeFirestoreId(canonical.id, "rep")
                        getFirestore().collection("users").document(uid)
                            .collection("service_reports").document(safeId)
                            .set(reportToMap(canonical, uid), SetOptions.merge()).awaitResult()
                        serviceReportDao.insertReport(canonical.copy(syncStatus = SyncStatus.SYNCED))
                        com.example.util.DailyDispatchCacheManager.markPhotoSynced(context, canonical.id)
                    }
                }
            } else if (checkNetworkConnection()) {
                pushReportToCloudIfOnline(canonical)
            }
        }

        for (dupId in plan.duplicateIdsToDelete) {
            val dupEntity = serviceReportDao.getReportById(dupId)
            BackupManager.recordDeletion(context, "service_reports", dupId)
            com.example.util.DailyDispatchCacheManager.markPhotoSynced(context, dupId)
            if (dupEntity != null) {
                serviceReportDao.deleteReport(dupEntity)
            }
            if (awaitCloud) {
                deleteEntityFromCloudSuspend("service_reports", dupId, "rep")
            } else {
                deleteEntityFromCloudIfOnline("service_reports", dupId, "rep")
            }
        }

        updatePendingSyncCount()
        scheduleAutoBackup()
        return plan.duplicateIdsToDelete.size
    }

    private suspend fun ensureRouteStopCheckedOffForReport(report: ServiceReport) {
        if (report.customerId.isBlank()) return
        val now = System.currentTimeMillis()
        val weekStartMillis = com.example.data.model.WeeklyProgressCalculator.weekStartCalendar(now, 0).timeInMillis
        if (report.serviceTimestamp < weekStartMillis) return

        val customer = customerDao.getCustomerById(report.customerId)
        val scheduledDay = customer?.serviceDayOfWeek?.ifBlank { "Monday" } ?: "Monday"
        val existingStops = routeStopDao.getStopsByCustomer(report.customerId)
        val matchingStop = existingStops
            .filter { com.example.data.model.WeeklyProgressCalculator.matchesDay(it.dayOfWeek, scheduledDay) }
            .maxByOrNull { it.lastModified }
            ?: existingStops.maxByOrNull { it.lastModified }

        if (matchingStop != null) {
            val explicitlyUncheckedAfterReport =
                !matchingStop.isCompleted && matchingStop.lastModified > report.serviceTimestamp
            if (explicitlyUncheckedAfterReport) return
            if (matchingStop.isCompleted && (matchingStop.completedAt == null || matchingStop.completedAt >= weekStartMillis)) {
                return
            }
            BackupManager.clearDeletion(context, "route_stops", matchingStop.id)
            val completedStop = matchingStop.copy(
                isCompleted = true,
                completedAt = report.serviceTimestamp,
                notes = report.technicianNotes.ifBlank { matchingStop.notes },
                syncStatus = SyncStatus.PENDING_SYNC,
                lastModified = maxOf(now, report.serviceTimestamp)
            )
            routeStopDao.insertStop(completedStop)
            if (checkNetworkConnection()) {
                pushRouteStopToCloudIfOnline(completedStop)
            }
        } else {
            val defaultStopId = "stop_${report.customerId}"
            BackupManager.clearDeletion(context, "route_stops", defaultStopId)
            val newStop = RouteStop(
                id = defaultStopId,
                customerId = report.customerId,
                dayOfWeek = scheduledDay,
                stopOrder = customer?.stopOrder ?: 1,
                isCompleted = true,
                completedAt = report.serviceTimestamp,
                notes = report.technicianNotes,
                syncStatus = SyncStatus.PENDING_SYNC,
                lastModified = maxOf(now, report.serviceTimestamp)
            )
            routeStopDao.insertStop(newStop)
            if (checkNetworkConnection()) {
                pushRouteStopToCloudIfOnline(newStop)
            }
        }
    }

    fun refreshWorkOrdersFromPrefs(sourceOverride: WorkOrdersSyncSource? = null) {
        val loaded = WorkOrderJsonCodec.fromJsonArrayString(prefs.getString("desktop_work_orders", null))
            .sortedByDescending { it.createdAt }
        _workOrders.value = loaded
        _workOrdersSyncState.value = buildWorkOrdersSyncState(
            orders = loaded,
            source = sourceOverride ?: _workOrdersSyncState.value.source,
            lastSyncedAtMillis = prefs.getLong("desktop_work_orders_updated_at", _workOrdersSyncState.value.lastSyncedAtMillis),
            isSyncing = false,
            lastError = null
        )
    }

    /**
     * Unified reconciliation for the 'Repairs & Work Orders' tab across:
     * 1) Local SharedPreferences (`company_settings/desktop_work_orders`)
     * 2) Local persistent Auto-Backup JSON (`crm_auto_backup.json`)
     * 3) Live Firestore (`users/{uid}/backups/desktop_state` and `users/{uid}/backups/latest`)
     *
     * Guarantees zero discrepancy between the Admin Website webview, Firestore, and Android Repairs UI.
     */
    suspend fun syncWorkOrdersWithCloudAndLocal(): List<WorkOrder> = workOrdersSyncMutex.withLock {
        _workOrdersSyncState.value = _workOrdersSyncState.value.copy(isSyncing = true, lastError = null)
        val now = System.currentTimeMillis()
        var effectiveSource = WorkOrdersSyncSource.LOCAL_ONLY
        var syncError: String? = null

        try {
            val localPrefsJson = prefs.getString("desktop_work_orders", null)
            val localPrefsList = WorkOrderJsonCodec.fromJsonArrayString(localPrefsJson)

            // Step 1: Reconcile against local auto-backup file in case prefs missed anything
            val autoBackupJson = runCatching { BackupManager.readAutoBackupWorkOrdersJson(context) }.getOrNull()
            var reconciledList = if (!autoBackupJson.isNullOrBlank()) {
                val mergedWithBackup = mergeWorkOrdersJsonById(localPrefsJson, autoBackupJson)
                if (mergedWithBackup.size > localPrefsList.size) {
                    effectiveSource = WorkOrdersSyncSource.AUTO_BACKUP_RECOVERED
                }
                mergedWithBackup
            } else {
                mergeWorkOrdersJsonById(localPrefsJson, null)
            }

            // Step 2: Reconcile with Firestore live desktop_state + backups/latest when signed in
            var cloudHadOrders = false
            var cloudNeedsUpdate = false
            if (isGoogleSignedIn() && checkNetworkConnection()) {
                try {
                    val uid = Firebase.auth.currentUser?.uid
                    if (!uid.isNullOrBlank()) {
                        val backupsCol = getFirestore().collection("users").document(uid).collection("backups")
                        val desktopSnap = runCatching { backupsCol.document("desktop_state").get().awaitResult() }.getOrNull()
                        val latestSnap = runCatching { backupsCol.document("latest").get().awaitResult() }.getOrNull()

                        val desktopRemoteJson = desktopSnap?.takeIf { it.exists() }?.getString("workOrdersJson")
                        val desktopRemoteUpdated = desktopSnap?.takeIf { it.exists() }?.getLong("updatedAtMillis") ?: 0L
                        val remoteDeletedWoIds = desktopSnap?.takeIf { it.exists() }?.let { snap ->
                            (snap.get("deletedWorkOrderIds") as? List<*>)
                                ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                        }.orEmpty()
                        val latestRemoteJson = latestSnap?.takeIf { it.exists() }?.getString("workOrdersJson")

                        ingestRemoteWorkOrderTombstones(
                            remoteDeletedIds = remoteDeletedWoIds,
                            remoteUpdatedAt = desktopRemoteUpdated,
                            localOrders = reconciledList
                        )

                        var cloudMerged = mergeWorkOrdersJsonById(
                            WorkOrderJsonCodec.toJsonArrayString(reconciledList),
                            null
                        )
                        if (!desktopRemoteJson.isNullOrBlank()) {
                            cloudHadOrders = true
                            cloudMerged = mergeWorkOrdersJsonById(WorkOrderJsonCodec.toJsonArrayString(cloudMerged), desktopRemoteJson)
                        }
                        if (!latestRemoteJson.isNullOrBlank()) {
                            cloudHadOrders = true
                            cloudMerged = mergeWorkOrdersJsonById(WorkOrderJsonCodec.toJsonArrayString(cloudMerged), latestRemoteJson)
                        }
                        reconciledList = cloudMerged
                        effectiveSource = WorkOrdersSyncSource.LOCAL_AND_CLOUD

                        val mergedSerialized = WorkOrderJsonCodec.toJsonArrayString(reconciledList)
                        val safeCloudWorkOrdersJson = com.example.util.DatabaseScalingHelper
                            .sanitizeWorkOrdersJsonForCloud(mergedSerialized)
                        val canonicalRemoteWorkOrdersJson = canonicalizeWorkOrdersJsonForCloudCompare(desktopRemoteJson)
                        val localDeletedWoIds = BackupManager.getRecentDeletedIds(context, "work_orders", 200)
                        val deletedIdsDiffer = localDeletedWoIds.toSet() != remoteDeletedWoIds.toSet()
                        val workOrdersDirty = prefs.getBoolean(KEY_WORK_ORDERS_CLOUD_DIRTY, false)
                        if (workOrdersDirty || deletedIdsDiffer || (safeCloudWorkOrdersJson != canonicalRemoteWorkOrdersJson && (reconciledList.isNotEmpty() || cloudHadOrders))) {
                            cloudNeedsUpdate = true
                        }
                        if (cloudNeedsUpdate) {
                            backupsCol.document("desktop_state").set(
                                mapOf(
                                    "workOrdersJson" to safeCloudWorkOrdersJson,
                                    "deletedWorkOrderIds" to localDeletedWoIds,
                                    "updatedAtMillis" to now,
                                    "userId" to uid
                                ),
                                SetOptions.merge()
                            ).awaitResult()
                        }
                        prefs.edit().putBoolean(KEY_WORK_ORDERS_CLOUD_DIRTY, false).commit()
                        markSingleRecordCloudSynced(now)
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    syncError = "Offline/Cloud check skipped: ${e.message}"
                    Log.w(TAG, "Work orders cloud reconciliation warning: ${e.message}")
                }
            }

            // Step 3: Commit unified canonical list to SharedPreferences + StateFlow
            val finalSerialized = WorkOrderJsonCodec.toJsonArrayString(reconciledList)
            val changedLocally = finalSerialized != (localPrefsJson ?: "[]")
            if (changedLocally) {
                prefs.edit()
                    .putString("desktop_work_orders", finalSerialized)
                    .putLong("desktop_work_orders_updated_at", now)
                    .commit()
                BackupManager.bumpRevision(context, now)
                scheduleAutoBackup()
            }
            _workOrders.value = reconciledList
            val syncedToCloudNow = effectiveSource == WorkOrdersSyncSource.LOCAL_AND_CLOUD && syncError == null
            _workOrdersSyncState.value = buildWorkOrdersSyncState(
                orders = reconciledList,
                source = effectiveSource,
                lastSyncedAtMillis = if (syncedToCloudNow) now else _workOrdersSyncState.value.lastSyncedAtMillis,
                isSyncing = false,
                lastError = syncError
            )
            reconciledList
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val fallback = WorkOrderJsonCodec.fromJsonArrayString(prefs.getString("desktop_work_orders", null))
                .sortedByDescending { it.createdAt }
            _workOrders.value = fallback
            _workOrdersSyncState.value = buildWorkOrdersSyncState(
                orders = fallback,
                source = WorkOrdersSyncSource.LOCAL_ONLY,
                lastSyncedAtMillis = prefs.getLong("desktop_work_orders_updated_at", 0L),
                isSyncing = false,
                lastError = e.message ?: "Unable to sync work orders"
            )
            fallback
        }
    }

    internal fun ingestRemoteWorkOrderTombstones(
        remoteDeletedIds: List<String>,
        remoteUpdatedAt: Long,
        localOrders: List<WorkOrder>
    ): Boolean {
        if (remoteDeletedIds.isEmpty()) return false
        val delStamp = remoteUpdatedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
        val localById = localOrders.associateBy { it.id }
        var changed = false
        for (rawId in remoteDeletedIds) {
            val delId = rawId.trim()
            if (delId.isEmpty()) continue
            val localOrder = localById[delId]
            val localMod = localOrder?.let { maxOf(it.lastModified, it.createdAt) } ?: 0L
            if (localOrder != null && localMod > delStamp) {
                continue
            }
            val existingDel = BackupManager.getDeletedTimestamp(context, "work_orders", delId)
            if (existingDel < delStamp) {
                BackupManager.recordDeletion(
                    context = context,
                    collection = "work_orders",
                    id = delId,
                    deletedAtMillis = delStamp,
                    queueForCloud = false
                )
                changed = true
            }
        }
        return changed
    }

    /**
     * ID-based zero-data-loss merge for work orders between local SharedPreferences and Firestore `desktop_state`.
     * Prevents an empty or older cloud `workOrdersJson` from ever wiping local/web-synced repair work orders,
     * while respecting explicit deletion tombstones.
     */
    internal fun mergeWorkOrdersJsonById(localJson: String?, remoteJson: String?): List<WorkOrder> {
        val localList = WorkOrderJsonCodec.fromJsonArrayString(localJson)
        val remoteList = WorkOrderJsonCodec.fromJsonArrayString(remoteJson)
        val mergedById = LinkedHashMap<String, WorkOrder>()

        for (wo in localList) {
            val woMod = maxOf(wo.lastModified, wo.createdAt)
            val delTs = BackupManager.getDeletedTimestamp(context, "work_orders", wo.id)
            if (delTs > 0L && delTs >= woMod) continue
            mergedById[wo.id] = wo
        }
        for (wo in remoteList) {
            val woMod = maxOf(wo.lastModified, wo.createdAt)
            val delTs = BackupManager.getDeletedTimestamp(context, "work_orders", wo.id)
            if (SyncTimestampPolicy.isDeletedByTombstone(delTs, woMod)) continue
            val existing = mergedById[wo.id]
            val existingMod = existing?.let { maxOf(it.lastModified, it.createdAt) }
            if (SyncTimestampPolicy.shouldAdoptIncoming(localTs = existingMod, incomingTs = woMod)) {
                mergedById[wo.id] = wo
            }
        }
        return mergedById.values.sortedWith(
            compareByDescending<WorkOrder> { it.createdAt }.thenBy { it.id }
        )
    }

    suspend fun saveWorkOrdersList(list: List<WorkOrder>) {
        val now = System.currentTimeMillis()
        val sorted = list.sortedByDescending { it.createdAt }
        val serialized = WorkOrderJsonCodec.toJsonArrayString(sorted)
        prefs.edit()
            .putString("desktop_work_orders", serialized)
            .putLong("desktop_work_orders_updated_at", now)
            .putBoolean(KEY_WORK_ORDERS_CLOUD_DIRTY, true)
            .commit()
        _workOrders.value = sorted
        BackupManager.bumpRevision(context, now)
        updatePendingSyncCount()
        scheduleAutoBackup()
        var syncedCloud = false
        var syncErr: String? = null
        if (checkNetworkConnection() && isGoogleSignedIn()) {
            try {
                val uid = Firebase.auth.currentUser?.uid
                if (uid != null) {
                    val safeCloudWorkOrdersJson = com.example.util.DatabaseScalingHelper
                        .sanitizeWorkOrdersJsonForCloud(serialized)
                    getFirestore().collection("users").document(uid)
                        .collection("backups").document("desktop_state")
                        .set(
                            mapOf(
                                "workOrdersJson" to safeCloudWorkOrdersJson,
                                "deletedWorkOrderIds" to BackupManager.getRecentDeletedIds(context, "work_orders", 200),
                                "updatedAtMillis" to now,
                                "userId" to uid
                            ),
                            SetOptions.merge()
                        ).awaitResult()
                    prefs.edit().putBoolean(KEY_WORK_ORDERS_CLOUD_DIRTY, false).commit()
                    syncedCloud = true
                    markSingleRecordCloudSynced(now)
                }
            } catch (e: Exception) {
                syncErr = "Cloud push queued (will retry automatically)"
                Log.w(TAG, "Cloud workOrders push deferred: ${e.message}")
            }
        }
        _workOrdersSyncState.value = buildWorkOrdersSyncState(
            orders = sorted,
            source = if (syncedCloud) WorkOrdersSyncSource.LOCAL_AND_CLOUD else WorkOrdersSyncSource.LOCAL_ONLY,
            lastSyncedAtMillis = if (syncedCloud) now else _workOrdersSyncState.value.lastSyncedAtMillis,
            isSyncing = false,
            lastError = syncErr
        )
    }

    fun refreshRouteNotesFromPrefs() {
        _routeNotes.value = com.example.data.model.RouteStatusNoteJsonCodec.fromJsonArrayString(
            prefs.getString("desktop_route_notes", null)
        )
    }

    internal fun mergeRouteNotesJsonById(
        localJson: String?,
        remoteJson: String?
    ): List<com.example.data.model.RouteStatusNote> {
        val localList = com.example.data.model.RouteStatusNoteJsonCodec.fromJsonArrayString(localJson)
        val remoteList = com.example.data.model.RouteStatusNoteJsonCodec.fromJsonArrayString(remoteJson)
        val mergedById = LinkedHashMap<String, com.example.data.model.RouteStatusNote>()

        for (note in localList) {
            val noteMod = maxOf(note.lastModified, note.createdAtMillis)
            val delTs = BackupManager.getDeletedTimestamp(context, "route_notes", note.id)
            if (delTs > 0L && delTs >= noteMod) continue
            mergedById[note.id] = note
        }
        for (note in remoteList) {
            val noteMod = maxOf(note.lastModified, note.createdAtMillis)
            val delTs = BackupManager.getDeletedTimestamp(context, "route_notes", note.id)
            if (SyncTimestampPolicy.isDeletedByTombstone(delTs, noteMod)) continue
            val existing = mergedById[note.id]
            val existingMod = existing?.let { maxOf(it.lastModified, it.createdAtMillis) }
            if (SyncTimestampPolicy.shouldAdoptIncoming(localTs = existingMod, incomingTs = noteMod)) {
                mergedById[note.id] = note
            }
        }
        return mergedById.values.sortedWith(
            compareByDescending<com.example.data.model.RouteStatusNote> { it.createdAtMillis }.thenBy { it.id }
        )
    }

    suspend fun saveRouteNotesList(
        list: List<com.example.data.model.RouteStatusNote>,
        awaitCloudSync: Boolean = true
    ) {
        val now = System.currentTimeMillis()
        val sorted = list.sortedByDescending { it.createdAtMillis }
        val serialized = com.example.data.model.RouteStatusNoteJsonCodec.toJsonArrayString(sorted)
        prefs.edit()
            .putString("desktop_route_notes", serialized)
            .putLong("desktop_route_notes_updated_at", now)
            .putBoolean(KEY_ROUTE_NOTES_CLOUD_DIRTY, true)
            .commit()
        _routeNotes.value = sorted
        BackupManager.bumpRevision(context, now)
        updatePendingSyncCount()
        scheduleAutoBackup()

        suspend fun pushNotesToCloud() {
            if (checkNetworkConnection() && isGoogleSignedIn()) {
                try {
                    val uid = Firebase.auth.currentUser?.uid
                    if (uid != null) {
                        getFirestore().collection("users").document(uid)
                            .collection("backups").document("desktop_state")
                            .set(
                                mapOf(
                                    "routeNotesJson" to serialized,
                                    "routeNotesUpdatedAt" to now,
                                    "updatedAtMillis" to now,
                                    "userId" to uid
                                ),
                                SetOptions.merge()
                            ).awaitResult()
                        prefs.edit().putBoolean(KEY_ROUTE_NOTES_CLOUD_DIRTY, false).commit()
                        markSingleRecordCloudSynced(now)
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Cloud routeNotes push deferred: ${e.message}")
                }
            }
        }

        if (awaitCloudSync) {
            pushNotesToCloud()
        } else {
            scope.launch { pushNotesToCloud() }
        }
    }

    suspend fun addRouteStatusNote(
        dayOfWeek: String,
        technicianName: String,
        statusTag: String,
        message: String,
        source: String = "android",
        awaitCloudSync: Boolean = true
    ): com.example.data.model.RouteStatusNote? {
        val cleanedMessage = message.trim().take(600)
        if (cleanedMessage.isEmpty()) return null
        val now = System.currentTimeMillis()
        val note = com.example.data.model.RouteStatusNote(
            dayOfWeek = dayOfWeek.trim().ifBlank { "Monday" },
            technicianName = technicianName.trim().ifBlank { "Field Tech" },
            statusTag = statusTag.trim().ifBlank { "Update" },
            message = cleanedMessage,
            createdAtMillis = now,
            lastModified = now,
            source = source,
            isResolved = false
        )
        BackupManager.clearDeletion(context, "route_notes", note.id)
        val current = _routeNotes.value.ifEmpty {
            com.example.data.model.RouteStatusNoteJsonCodec.fromJsonArrayString(
                prefs.getString("desktop_route_notes", null)
            )
        }
        saveRouteNotesList(listOf(note) + current, awaitCloudSync = awaitCloudSync)
        return note
    }

    suspend fun toggleRouteNoteResolved(noteId: String) {
        val current = _routeNotes.value.ifEmpty {
            com.example.data.model.RouteStatusNoteJsonCodec.fromJsonArrayString(
                prefs.getString("desktop_route_notes", null)
            )
        }
        val now = System.currentTimeMillis()
        val updated = current.map { n ->
            if (n.id == noteId) n.copy(isResolved = !n.isResolved, lastModified = now) else n
        }
        saveRouteNotesList(updated)
    }

    suspend fun deleteRouteStatusNote(noteId: String) {
        BackupManager.recordDeletion(context, "route_notes", noteId, queueForCloud = false)
        val current = _routeNotes.value.ifEmpty {
            com.example.data.model.RouteStatusNoteJsonCodec.fromJsonArrayString(
                prefs.getString("desktop_route_notes", null)
            )
        }
        saveRouteNotesList(current.filterNot { it.id == noteId })
    }

    suspend fun upsertWorkOrder(workOrder: WorkOrder): Result<WorkOrder> {
        val now = System.currentTimeMillis()
        val normalizedReport = workOrder.effectiveReport().copy(
            workOrderId = workOrder.id,
            customerId = workOrder.customerId,
            customerName = workOrder.customerName,
            category = workOrder.category,
            lastModified = now
        )
        val normalized = workOrder.copy(
            lastModified = now,
            serviceReport = normalizedReport
        )
        if (normalized.status in listOf("COMPLETED", "BILLED") && !normalized.isRepairReportCompleteReady()) {
            val missing = normalized.missingCompletionRequirements().joinToString(" & ")
            return Result.failure(
                IllegalStateException("Cannot mark repair ${normalized.status.lowercase()} yet — assigned Repair Service Report requires: $missing.")
            )
        }
        BackupManager.clearDeletion(context, "work_orders", normalized.id)
        val current = _workOrders.value.ifEmpty {
            WorkOrderJsonCodec.fromJsonArrayString(prefs.getString("desktop_work_orders", null))
        }.toMutableList()
        val idx = current.indexOfFirst { it.id == normalized.id }
        if (idx >= 0) current[idx] = normalized else current.add(0, normalized)
        saveWorkOrdersList(current)
        if (normalized.equipmentId.isNotBlank() && normalized.status in listOf("COMPLETED", "BILLED")) {
            runCatching { recordCompletedWorkOrderOnEquipment(normalized) }
        }
        return Result.success(normalized)
    }

    suspend fun deleteWorkOrder(workOrderId: String) {
        BackupManager.recordDeletion(context, "work_orders", workOrderId, queueForCloud = false)
        val current = _workOrders.value.ifEmpty {
            WorkOrderJsonCodec.fromJsonArrayString(prefs.getString("desktop_work_orders", null))
        }.filterNot { it.id == workOrderId }
        saveWorkOrdersList(current)
    }

    suspend fun saveRepairServiceReport(
        workOrderId: String,
        report: WorkOrderServiceReport,
        markWorkOrderComplete: Boolean
    ): Result<WorkOrder> {
        val current = _workOrders.value.ifEmpty {
            WorkOrderJsonCodec.fromJsonArrayString(prefs.getString("desktop_work_orders", null))
        }.toMutableList()
        val idx = current.indexOfFirst { it.id == workOrderId }
        if (idx < 0) {
            return Result.failure(IllegalArgumentException("Work order not found"))
        }
        val existing = current[idx]
        val now = System.currentTimeMillis()
        val cleanedPhotos = report.photos.map { it.trim() }.filter { it.isNotEmpty() }
        val finalizedReport = report.copy(
            id = report.id.ifBlank { "wo_rep_$workOrderId" },
            workOrderId = existing.id,
            customerId = existing.customerId,
            customerName = existing.customerName,
            category = existing.category,
            photos = cleanedPhotos,
            completedAt = if (markWorkOrderComplete) (report.completedAt ?: now) else report.completedAt,
            lastModified = now
        )

        if (markWorkOrderComplete) {
            val missing = mutableListOf<String>()
            if (!finalizedReport.hasRequiredWorkDetails()) missing += "Work Performed summary"
            if (!finalizedReport.hasRequiredPhotos()) missing += "at least 1 repair completion photo"
            if (missing.isNotEmpty()) {
                return Result.failure(
                    IllegalStateException("To complete this repair / work order, its Repair Service Report requires: ${missing.joinToString(" and ")}.")
                )
            }
        }

        val nextStatus = when {
            existing.status == "ARCHIVED" -> "ARCHIVED"
            existing.status == "BILLED" -> "BILLED"
            markWorkOrderComplete -> "COMPLETED"
            existing.status == "OPEN" && (finalizedReport.hasRequiredWorkDetails() || cleanedPhotos.isNotEmpty()) -> "IN_PROGRESS"
            else -> existing.status
        }
        val updatedWo = existing.copy(
            status = nextStatus,
            lastModified = now,
            serviceReport = finalizedReport
        )
        current[idx] = updatedWo
        saveWorkOrdersList(current)
        if (updatedWo.equipmentId.isNotBlank() && updatedWo.status in listOf("COMPLETED", "BILLED")) {
            runCatching { recordCompletedWorkOrderOnEquipment(updatedWo) }
        }
        return Result.success(updatedWo)
    }

    suspend fun deleteServiceReport(report: ServiceReport) {
        BackupManager.recordDeletion(context, "service_reports", report.id)
        serviceReportDao.deleteReport(report)
        updatePendingSyncCount()
        scheduleAutoBackup()
        deleteEntityFromCloudIfOnline("service_reports", report.id, "rep")
    }

    suspend fun markReportSent(reportId: String) {
        val now = System.currentTimeMillis()
        serviceReportDao.markReportSent(
            reportId = reportId,
            sentTimestamp = now,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = now
        )
        updatePendingSyncCount()
        scheduleAutoBackup()
        val rep = serviceReportDao.getReportById(reportId)
        if (rep != null && checkNetworkConnection()) {
            pushReportToCloudIfOnline(rep)
        }
    }

    // Invoices & Stripe (tenant-scoped via activeTenantId)
    @OptIn(ExperimentalCoroutinesApi::class)
    fun getAllInvoices(): Flow<List<Invoice>> =
        activeTenantId.flatMapLatest { tid -> invoiceDao.getAllInvoicesForTenant(tid) }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getInvoicesWindowed(windowDays: Int): Flow<List<Invoice>> =
        activeTenantId.flatMapLatest { tid ->
            if (windowDays <= 0) {
                invoiceDao.getAllInvoicesForTenant(tid)
            } else {
                val cutoff = com.example.util.DatabaseScalingHelper.computeHistoryWindowStartMillis(windowDays)
                invoiceDao.getRecentOrOpenInvoicesForTenant(tid, cutoff)
            }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getTotalInvoiceCount(): Flow<Int> =
        activeTenantId.flatMapLatest { tid -> invoiceDao.getInvoiceCountForTenant(tid) }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getInvoicesForCustomer(customerId: String): Flow<List<Invoice>> =
        activeTenantId.flatMapLatest { tid -> invoiceDao.getInvoicesForCustomerForTenant(tid, customerId) }

    suspend fun createInvoice(
        customerId: String,
        customerName: String,
        customerEmail: String,
        amount: Double,
        description: String,
        dueDays: Int = 14,
        issueDateMillis: Long = System.currentTimeMillis(),
        idOverride: String? = null,
        invoiceNumberOverride: String? = null
    ): Invoice {
        val now = issueDateMillis
        val invNumber = invoiceNumberOverride?.takeIf { it.isNotBlank() }
            ?: "INV-${now.toString().takeLast(6)}"
        val randomSuffix = UUID.randomUUID().toString().take(8)
        val checkoutUrl = "https://checkout.stripe.com/c/pay/cs_live_$randomSuffix"
        val paymentIntentId = "pi_3Mv$randomSuffix"

        val invoice = Invoice(
            id = idOverride?.takeIf { it.isNotBlank() } ?: "inv_${UUID.randomUUID()}",
            tenantId = activeTenantId.value.ifBlank { com.example.data.model.TenantConstants.FOUNDING_TENANT_ID },
            invoiceNumber = invNumber,
            customerId = customerId,
            customerName = customerName,
            customerEmail = customerEmail,
            amount = amount,
            issueDate = now,
            dueDate = now + (dueDays * 86400000L),
            status = "PENDING",
            description = description,
            stripeCheckoutUrl = checkoutUrl,
            stripePaymentIntentId = paymentIntentId,
            paymentMethod = com.example.util.DirectFundingConfig.DEFAULT_PAYMENT_METHOD,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = System.currentTimeMillis()
        )
        BackupManager.clearDeletion(context, "invoices", invoice.id)
        invoiceDao.insertInvoice(invoice)
        updatePendingSyncCount()
        scheduleAutoBackup()

        if (checkNetworkConnection()) {
            pushInvoiceToCloudIfOnline(invoice)
        }
        return invoice
    }

    suspend fun deleteInvoice(invoice: Invoice) {
        BackupManager.recordDeletion(context, "invoices", invoice.id)
        if (com.example.util.MonthlyBillingPlanner.isMonthlyServiceInvoice(invoice) && invoice.customerId.isNotBlank()) {
            val (year, month) = com.example.util.MonthlyBillingPlanner.invoiceBillingYearMonth(invoice)
            val canonicalId = com.example.util.MonthlyBillingPlanner.canonicalMonthlyInvoiceId(
                customerId = invoice.customerId,
                year = year,
                monthZeroBased = month
            )
            if (canonicalId != invoice.id) {
                BackupManager.recordDeletion(context, "invoices", canonicalId)
            }
        }
        invoiceDao.deleteInvoice(invoice)
        updatePendingSyncCount()
        scheduleAutoBackup()
        deleteEntityFromCloudIfOnline("invoices", invoice.id, "inv")
    }

    /**
     * Finds and removes any duplicate monthly invoices (more than 1 monthly service invoice
     * per customer per calendar month) or exact-duplicate invoice copies, keeping the canonical
     * winner (PAID > OVERDUE > PENDING) and syncing removals cleanly to Firestore.
     */
    suspend fun deduplicateDuplicateInvoices(awaitCloud: Boolean = false): Int {
        val customers = customerDao.getAllCustomersDirect()
        val invoices = invoiceDao.getAllInvoicesDirect()
        val duplicates = com.example.util.MonthlyBillingPlanner.findDuplicateInvoices(
            invoices = invoices,
            customers = customers
        )
        if (duplicates.isEmpty()) return 0

        for (dup in duplicates) {
            BackupManager.recordDeletion(context, "invoices", dup.id)
            invoiceDao.deleteInvoice(dup)
            if (awaitCloud) {
                deleteEntityFromCloudSuspend("invoices", dup.id, "inv")
            } else {
                deleteEntityFromCloudIfOnline("invoices", dup.id, "inv")
            }
        }
        updatePendingSyncCount()
        scheduleAutoBackup()
        return duplicates.size
    }

    /**
     * Generates recurring monthly invoices at most once per calendar month per active customer,
     * anchored to the 1st day of the target month with deterministic IDs so concurrent devices
     * never create duplicate monthly invoices.
     */
    suspend fun generateMonthlyInvoices(
        dueDays: Int = 14,
        nowMillis: Long = System.currentTimeMillis(),
        respectDeletedCanonicalIds: Boolean = false
    ): com.example.util.MonthlyBillingResult {
        val duplicatesRemoved = deduplicateDuplicateInvoices()
        val customers = customerDao.getAllCustomersDirect()
        val existingInvoices = invoiceDao.getAllInvoicesDirect()
        val preview = com.example.util.MonthlyBillingPlanner.buildPreview(
            customers = customers,
            invoices = existingInvoices,
            nowMillis = nowMillis
        )
        val created = preview.customersDue.mapNotNull { customer ->
            val canonicalId = com.example.util.MonthlyBillingPlanner.canonicalMonthlyInvoiceId(
                customerId = customer.id,
                year = preview.year,
                monthZeroBased = preview.monthZeroBased
            )
            if (respectDeletedCanonicalIds && BackupManager.getDeletedTimestamp(context, "invoices", canonicalId) > 0L) {
                return@mapNotNull null
            }
            val canonicalNum = com.example.util.MonthlyBillingPlanner.canonicalMonthlyInvoiceNumber(
                customerId = customer.id,
                year = preview.year,
                monthZeroBased = preview.monthZeroBased
            )
            createInvoice(
                customerId = customer.id,
                customerName = customer.name,
                customerEmail = customer.email,
                amount = customer.monthlyRate,
                description = "Monthly Pool Service — ${preview.monthLabel}",
                dueDays = dueDays,
                issueDateMillis = preview.billingDateMillis,
                idOverride = canonicalId,
                invoiceNumberOverride = canonicalNum
            )
        }
        return com.example.util.MonthlyBillingResult(
            monthLabel = preview.monthLabel,
            createdInvoices = created,
            skippedAlreadyBilledCount = preview.alreadyBilledCount,
            duplicatesRemovedCount = duplicatesRemoved
        )
    }

    suspend fun markInvoicePaid(
        invoiceId: String,
        paymentMethod: String = com.example.util.DirectFundingConfig.DEFAULT_MARK_PAID_METHOD
    ) {
        val now = System.currentTimeMillis()
        invoiceDao.markInvoicePaid(
            invoiceId = invoiceId,
            status = "PAID",
            paidDate = now,
            method = paymentMethod,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = now
        )
        updatePendingSyncCount()
        scheduleAutoBackup()
        val updated = invoiceDao.getInvoiceById(invoiceId)
        if (updated != null && checkNetworkConnection()) {
            pushInvoiceToCloudIfOnline(updated)
        }
    }

    // Stripe Config
    fun getStripeConfig(): Flow<StripeConfig?> = stripeConfigDao.getConfig()

    suspend fun saveStripeConfig(config: StripeConfig) {
        val now = System.currentTimeMillis()
        val hashedMaster = com.example.util.CredentialHasher.hashPin(config.masterPin)
        val toSave = config.copy(
            masterPin = hashedMaster,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = now
        )
        stripeConfigDao.insertConfig(toSave)
        BackupManager.bumpRevision(context, now)
        updatePendingSyncCount()
        scheduleAutoBackup()
        if (checkNetworkConnection()) {
            pushStripeConfigToCloudIfOnline(toSave)
        }
    }

    // Cloud Synchronization Helper
    fun updatePendingSyncCount() {
        scope.launch {
            try {
                val pendingCust = customerDao.getPendingSyncCount()
                val pendingBodies = bodyOfWaterDao.getPendingSyncCount()
                val pendingEquipment = poolEquipmentDao.getPendingSyncCount()
                val activeTid = activeTenantId.value
                val pendingQaReviews = serviceQaDao.countPendingSync(activeTid)
                val pendingAutoRules = automationDao.countPendingSyncRules(activeTid)
                val pendingAutoExecs = automationDao.countPendingSyncExecutions(activeTid)
                val pendingStops = routeStopDao.getPendingSyncCount()
                val pendingReps = serviceReportDao.getPendingSyncCount()
                val pendingInvs = invoiceDao.getPendingSyncCount()
                val pendingWater = waterChemistryDao.getPendingSyncCount()
                val pendingChems = BackupManager.getDirtyCloudEntityIds(context, "chemicals").size
                val pendingTechs = BackupManager.getDirtyCloudEntityIds(context, "technicians").size
                val pendingPhotos = com.example.util.DailyDispatchCacheManager.getPendingPhotoUploads(context).size
                val pendingEmails = com.example.util.DailyDispatchCacheManager.getPendingEmailDispatches(context).size
                val pendingStripe = if (stripeConfigDao.getConfigDirect()?.syncStatus == SyncStatus.PENDING_SYNC) 1 else 0
                val pendingParams = if (prefs.getBoolean(KEY_COMPANY_PARAMS_CLOUD_DIRTY, false)) 1 else 0
                val pendingDeletes = BackupManager.getPendingCloudDeletes(context).size
                val pendingWorkOrders = if (prefs.getBoolean(KEY_WORK_ORDERS_CLOUD_DIRTY, false)) 1 else 0
                val pendingRouteNotes = if (prefs.getBoolean(KEY_ROUTE_NOTES_CLOUD_DIRTY, false)) 1 else 0
                val uid = currentFirebaseUidOrNull()
                val unconfirmedCloud = if (!uid.isNullOrBlank()) {
                    var count = 0
                    val custConf = BackupManager.getConfirmedCloudIds(context, uid, "customers")
                    if (custConf.isNotEmpty()) {
                        for (c in customerDao.getAllCustomersDirect()) {
                            if (c.syncStatus == SyncStatus.SYNCED) {
                                val delTs = BackupManager.getDeletedTimestamp(context, "customers", c.id)
                                if (!SyncTimestampPolicy.isDeletedByTombstone(delTs, c.lastModified) &&
                                    c.id !in custConf && safeFirestoreId(c.id, "cust") !in custConf
                                ) count++
                            }
                        }
                    }
                    val invConf = BackupManager.getConfirmedCloudIds(context, uid, "invoices")
                    if (invConf.isNotEmpty()) {
                        for (i in invoiceDao.getAllInvoicesDirect()) {
                            if (i.syncStatus == SyncStatus.SYNCED) {
                                val delTs = BackupManager.getDeletedTimestamp(context, "invoices", i.id)
                                if (!SyncTimestampPolicy.isDeletedByTombstone(delTs, i.lastModified) &&
                                    i.id !in invConf && safeFirestoreId(i.id, "inv") !in invConf
                                ) count++
                            }
                        }
                    }
                    val repConf = BackupManager.getConfirmedCloudIds(context, uid, "service_reports")
                    if (repConf.isNotEmpty()) {
                        for (r in serviceReportDao.getAllReportsDirect()) {
                            if (r.syncStatus == SyncStatus.SYNCED) {
                                val delTs = BackupManager.getDeletedTimestamp(context, "service_reports", r.id)
                                if (!SyncTimestampPolicy.isDeletedByTombstone(delTs, r.lastModified) &&
                                    r.id !in repConf && safeFirestoreId(r.id, "rep") !in repConf
                                ) count++
                            }
                        }
                    }
                    val chemConf = BackupManager.getConfirmedCloudIds(context, uid, "chemicals")
                    val dirtyChemSet = BackupManager.getDirtyCloudEntityIds(context, "chemicals")
                    if (chemConf.isNotEmpty()) {
                        for (ch in chemicalDao.getAllChemicalsList()) {
                            if (ch.id !in dirtyChemSet) {
                                val delTs = BackupManager.getDeletedTimestamp(context, "chemicals", ch.id)
                                if (!SyncTimestampPolicy.isDeletedByTombstone(delTs, ch.lastRestocked) &&
                                    ch.id !in chemConf && safeFirestoreId(ch.id, "chem") !in chemConf
                                ) count++
                            }
                        }
                    }
                    val techConf = BackupManager.getConfirmedCloudIds(context, uid, "technicians")
                    val dirtyTechSet = BackupManager.getDirtyCloudEntityIds(context, "technicians")
                    if (techConf.isNotEmpty()) {
                        for (t in technicianDao.getAllTechniciansDirect()) {
                            if (t.id !in dirtyTechSet) {
                                val delTs = BackupManager.getDeletedTimestamp(context, "technicians", t.id)
                                if (!SyncTimestampPolicy.isDeletedByTombstone(delTs, t.lastModified) &&
                                    t.id !in techConf && safeFirestoreId(t.id, "tech") !in techConf
                                ) count++
                            }
                        }
                    }
                    count
                } else 0
                val totalPending = pendingCust + pendingBodies + pendingEquipment + pendingQaReviews +
                    pendingAutoRules + pendingAutoExecs + pendingStops + pendingReps + pendingInvs +
                    pendingWater + pendingChems + pendingTechs + pendingPhotos + pendingEmails +
                    pendingStripe + pendingParams + pendingDeletes + pendingWorkOrders + pendingRouteNotes +
                    unconfirmedCloud

                val cacheStatus = com.example.util.DailyDispatchCacheManager.getDispatchCacheStatus(context)
                val online = checkNetworkConnection()
                val isGoogleConnected = !uid.isNullOrBlank()
                val needsPostUpdateCloudSync =
                    prefs.getInt(KEY_LAST_BILLING_CLOUD_SYNC_VERSION, 0) != currentAppVersionCode
                val msg = when {
                    !online && totalPending > 0 ->
                        "Offline Mode • $totalPending queued ($pendingReps reports, $pendingChems stock, $pendingWater readings)"
                    !online ->
                        "Offline Mode • ${cacheStatus.stopCount} daily stops cached locally"
                    !isGoogleConnected && totalPending > 0 ->
                        "Local Device Mode • $totalPending unsynced (Sign in to back up)"
                    !isGoogleConnected ->
                        "Local Device Mode (${cacheStatus.stopCount} stops cached • Sign in for cloud backup)"
                    totalPending > 0 ->
                        "$totalPending items queued for automatic cloud sync"
                    needsPostUpdateCloudSync ->
                        "App updated — cloud check queued"
                    else ->
                        "Cloud synced • ${cacheStatus.stopCount} daily stops cached offline"
                }

                _syncInfo.value = _syncInfo.value.copy(
                    isOnline = online,
                    pendingCount = totalPending,
                    pendingReportsCount = pendingReps,
                    pendingReadingsCount = pendingWater,
                    pendingPhotosCount = pendingPhotos,
                    pendingStopsCount = pendingStops,
                    pendingEmailsCount = pendingEmails,
                    cachedDispatchStopsCount = cacheStatus.stopCount,
                    cachedDispatchDay = cacheStatus.cachedDay,
                    lastDispatchCachedAt = cacheStatus.cachedAtMillis,
                    message = msg
                )

                if (totalPending > 0 && !online) {
                    scheduleBackgroundReconnectSync()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error computing pending sync count: ${e.message}")
            }
        }
    }

    private fun persistLastSuccessfulSync(timestampMillis: Long): Long {
        val effectiveTs = maxOf(_syncInfo.value.lastSyncTimestamp, timestampMillis)
        if (effectiveTs > 0L) {
            prefs.edit().putLong(KEY_LAST_SUCCESSFUL_SYNC_TS, effectiveTs).apply()
        }
        return effectiveTs
    }

    private fun markSingleRecordCloudSynced(timestampMillis: Long = System.currentTimeMillis()) {
        val syncedAt = persistLastSuccessfulSync(timestampMillis)
        _syncInfo.value = _syncInfo.value.copy(
            isOnline = true,
            lastSyncTimestamp = syncedAt
        )
        updatePendingSyncCount()
    }

    private fun safeFirestoreId(rawId: String, prefix: String): String {
        val cleaned = rawId.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
        return if (cleaned.isNotEmpty() && cleaned.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
            cleaned
        } else {
            "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        }
    }

    private fun customerToMap(customer: Customer, uid: String): Map<String, Any> {
        val safeId = safeFirestoreId(customer.id, "cust")
        return mapOf(
            "id" to safeId,
            "userId" to uid,
            "tenantId" to customer.tenantId.trim().take(64).ifBlank { com.example.data.model.TenantConstants.FOUNDING_TENANT_ID },
            "name" to customer.name.trim().take(120).ifBlank { "Pool Customer" },
            "phone" to customer.phone.trim().take(40),
            "email" to customer.email.trim().take(160),
            "address" to customer.address.trim().take(250).ifBlank { "Service Address Pending" },
            "latitude" to (customer.latitude.takeIf { it.isFinite() }?.coerceIn(-90.0, 90.0) ?: 27.9506),
            "longitude" to (customer.longitude.takeIf { it.isFinite() }?.coerceIn(-180.0, 180.0) ?: -82.4572),
            "gateCode" to customer.gateCode.trim().take(60),
            "petWarning" to customer.petWarning.trim().take(160),
            "poolGallons" to customer.poolGallons.coerceIn(0, 500000),
            "poolType" to customer.poolType.trim().take(40).ifBlank { "Chlorine" },
            "surfaceType" to customer.surfaceType.trim().take(40).ifBlank { "Plaster" },
            "propertyType" to customer.propertyType.trim().take(30).ifBlank { com.example.data.model.PropertyType.RESIDENTIAL.name },
            "commercialFacilityName" to customer.commercialFacilityName.trim().take(120),
            "pumpRoomCode" to customer.pumpRoomCode.trim().take(60),
            "equipmentNotes" to customer.equipmentNotes.trim().take(500),
            "notes" to customer.notes.trim().take(1000),
            "monthlyRate" to (customer.monthlyRate.takeIf { it.isFinite() }?.coerceIn(0.0, 100000.0) ?: 0.0),
            "serviceDayOfWeek" to customer.serviceDayOfWeek.trim().take(30).ifBlank { "Monday" },
            "stopOrder" to customer.stopOrder.coerceIn(0, 500),
            "assignedTechnician" to customer.assignedTechnician.trim().take(100),
            "assignedTechnicianId" to customer.assignedTechnicianId.trim().take(128),
            "isActive" to customer.isActive,
            "lastModified" to customer.lastModified.coerceAtLeast(0L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    private fun reportToMap(report: ServiceReport, uid: String): Map<String, Any> {
        val safeId = safeFirestoreId(report.id, "rep")
        val map = mutableMapOf<String, Any>(
            "id" to safeId,
            "userId" to uid,
            "tenantId" to resolveWriteTenantId(report.tenantId),
            "customerId" to report.customerId.trim().take(128),
            "customerName" to report.customerName.trim().take(120).ifBlank { "Pool Customer" },
            "address" to report.address.trim().take(250),
            "serviceTimestamp" to report.serviceTimestamp.coerceAtLeast(0L),
            "technicianName" to report.technicianName.trim().take(100),
            "freeChlorine" to (report.freeChlorine.takeIf { it.isFinite() } ?: 3.0).coerceIn(0.0, 100.0),
            "totalChlorine" to (report.totalChlorine.takeIf { it.isFinite() } ?: 3.0).coerceIn(0.0, 100.0),
            "pH" to (report.pH.takeIf { it.isFinite() } ?: 7.4).coerceIn(0.0, 14.0),
            "totalAlkalinity" to report.totalAlkalinity.coerceIn(0, 500),
            "calciumHardness" to report.calciumHardness.coerceIn(0, 2000),
            "cyanuricAcid" to report.cyanuricAcid.coerceIn(0, 500),
            "saltPpm" to report.saltPpm.coerceIn(0, 20000),
            "waterTempF" to report.waterTempF.coerceIn(0, 140),
            "waterClarity" to report.waterClarity.trim().take(60),
            "liquidChlorineOz" to (report.liquidChlorineOz.takeIf { it.isFinite() } ?: 0.0).coerceAtLeast(0.0),
            "muriaticAcidOz" to (report.muriaticAcidOz.takeIf { it.isFinite() } ?: 0.0).coerceAtLeast(0.0),
            "trichlorTabsCount" to report.trichlorTabsCount.coerceIn(0, 100),
            "shockLbs" to (report.shockLbs.takeIf { it.isFinite() } ?: 0.0).coerceAtLeast(0.0),
            "bakingSodaLbs" to (report.bakingSodaLbs.takeIf { it.isFinite() } ?: 0.0).coerceAtLeast(0.0),
            "saltLbs" to (report.saltLbs.takeIf { it.isFinite() } ?: 0.0).coerceAtLeast(0.0),
            "algaecideOz" to (report.algaecideOz.takeIf { it.isFinite() } ?: 0.0).coerceAtLeast(0.0),
            "skimmerBasketsEmptied" to report.skimmerBasketsEmptied,
            "pumpBasketEmptied" to report.pumpBasketEmptied,
            "surfaceSkimmed" to report.surfaceSkimmed,
            "wallsBrushed" to report.wallsBrushed,
            "vacuumedOrRoboticChecked" to report.vacuumedOrRoboticChecked,
            "filterBackwashed" to report.filterBackwashed,
            "filterPressurePsi" to report.filterPressurePsi.coerceIn(0, 150),
            "flowRateGpm" to (report.flowRateGpm.takeIf { it.isFinite() } ?: 0.0).coerceIn(0.0, 10_000.0),
            "bodyOfWaterId" to report.bodyOfWaterId.take(64),
            "bodyOfWaterName" to report.bodyOfWaterName.take(80),
            "equipmentInspected" to report.equipmentInspected,
            "gateLockedOnDeparture" to report.gateLockedOnDeparture,
            "technicianNotes" to report.technicianNotes.trim().take(2000),
            "photoProofLabel" to report.photoProofLabel.trim().take(200),
            "photoUri" to com.example.util.DatabaseScalingHelper.sanitizePhotoUriForCloud(report.photoUri).let { clean ->
                if (clean.startsWith("data:image/", ignoreCase = true)) "" else clean.take(512)
            },
            "sentToCustomerTimestamp" to (report.sentToCustomerTimestamp ?: 0L).coerceAtLeast(0L),
            "serviceDurationMinutes" to report.serviceDurationMinutes.coerceIn(0, 600),
            "lastModified" to report.lastModified.coerceAtLeast(0L)
        )
        val compactPhoto = com.example.util.DailyDispatchCacheManager.buildCompactPhotoDataUrl(
            context = context,
            photoUri = report.photoUri
        )
        if (!compactPhoto.isNullOrBlank() &&
            compactPhoto.length <= com.example.util.DatabaseScalingHelper.MAX_INLINE_PHOTO_URI_CHARS
        ) {
            map["photoDataUrl"] = compactPhoto
        }
        return map
    }

    private fun resolveIncomingReportPhotoUri(
        doc: com.google.firebase.firestore.DocumentSnapshot,
        reportId: String,
        existingPhotoUri: String?
    ): String {
        val rawUri = doc.getString("photoUri").orEmpty().trim()
        val rawDataUrl = doc.getString("photoDataUrl").orEmpty().trim()
        val isLocalFilePresent = when {
            rawUri.startsWith("file://", ignoreCase = true) -> {
                val path = android.net.Uri.parse(rawUri).path
                !path.isNullOrBlank() && java.io.File(path).isFile
            }
            rawUri.startsWith("/") -> java.io.File(rawUri).isFile
            rawUri.startsWith("https://", ignoreCase = true) -> true
            rawUri.startsWith("content://", ignoreCase = true) -> existingPhotoUri == rawUri
            else -> false
        }
        return when {
            rawUri.startsWith("data:image/", ignoreCase = true) ->
                com.example.util.DatabaseScalingHelper.externalizeInlinePhotoToFileUri(context, rawUri, "rep_$reportId")
            isLocalFilePresent -> rawUri
            rawDataUrl.startsWith("data:image/", ignoreCase = true) ->
                com.example.util.DatabaseScalingHelper.externalizeInlinePhotoToFileUri(context, rawDataUrl, "rep_$reportId")
            !existingPhotoUri.isNullOrBlank() -> existingPhotoUri
            else -> rawUri
        }
    }

    suspend fun countConfirmedLocalInvoices(uid: String?): Int {
        val cleanUid = uid?.trim().orEmpty()
        if (cleanUid.isEmpty()) return 0
        val confirmed = BackupManager.getConfirmedCloudIds(context, cleanUid, "invoices")
        if (confirmed.isEmpty()) return 0
        return invoiceDao.getAllInvoicesDirect().count { inv ->
            inv.id in confirmed || safeFirestoreId(inv.id, "inv") in confirmed
        }
    }

    private fun invoiceToMap(invoice: Invoice, uid: String): Map<String, Any> {
        val safeId = safeFirestoreId(invoice.id, "inv")
        val paidMillis = (invoice.paidDate ?: 0L).coerceAtLeast(0L)
        val safeAmount = (invoice.amount.takeIf { it.isFinite() } ?: 0.0).coerceAtLeast(0.0)
        return mapOf(
            "id" to safeId,
            "invoiceNumber" to invoice.invoiceNumber.trim().take(60),
            "userId" to uid,
            "tenantId" to resolveWriteTenantId(invoice.tenantId),
            "customerId" to invoice.customerId.trim().take(128),
            "customerName" to invoice.customerName.trim().take(120),
            "customerEmail" to invoice.customerEmail.trim().take(160),
            "amount" to safeAmount,
            "description" to invoice.description.trim().take(500),
            "issueDate" to invoice.issueDate.coerceAtLeast(0L),
            "issuedTimestamp" to invoice.issueDate.coerceAtLeast(0L),
            "dueDate" to invoice.dueDate.coerceAtLeast(0L),
            "dueDateTimestamp" to invoice.dueDate.coerceAtLeast(0L),
            "status" to invoice.status.trim().take(32).ifBlank { "PENDING" },
            "stripeCheckoutUrl" to invoice.stripeCheckoutUrl.trim().take(500),
            "paymentMethod" to invoice.paymentMethod.trim().take(80),
            "paidDate" to paidMillis,
            "paidTimestamp" to paidMillis,
            "stripePaymentIntentId" to invoice.stripePaymentIntentId.trim().take(160),
            "stripeChargeId" to invoice.stripePaymentIntentId.trim().take(160),
            "lastModified" to invoice.lastModified.coerceAtLeast(0L)
        )
    }

    private fun parseInvoiceDoc(doc: DocumentSnapshot): Invoice {
        val id = doc.getString("id") ?: doc.id
        val issueMillis = doc.getLong("issueDate")?.takeIf { it > 0L }
            ?: doc.getLong("issuedTimestamp")?.takeIf { it > 0L }
            ?: System.currentTimeMillis()
        val dueMillis = doc.getLong("dueDate")?.takeIf { it > 0L }
            ?: doc.getLong("dueDateTimestamp")?.takeIf { it > 0L }
            ?: (issueMillis + 14L * 86_400_000L)
        val paidMillis = (doc.getLong("paidDate")?.takeIf { it > 0L }
            ?: doc.getLong("paidTimestamp")?.takeIf { it > 0L })
        val remoteModified = doc.getLong("lastModified")?.takeIf { it > 0L }
            ?: paidMillis
            ?: doc.getLong("issueDate")?.takeIf { it > 0L }
            ?: doc.getLong("issuedTimestamp")?.takeIf { it > 0L }
            ?: 0L
        val stripePi = doc.getString("stripePaymentIntentId")?.takeIf { it.isNotBlank() }
            ?: doc.getString("stripeChargeId") ?: ""
        return Invoice(
            id = id,
            tenantId = doc.getString("tenantId")?.takeIf { it.isNotBlank() } ?: com.example.data.model.TenantConstants.FOUNDING_TENANT_ID,
            invoiceNumber = doc.getString("invoiceNumber") ?: "INV-${id.takeLast(6)}",
            customerId = doc.getString("customerId") ?: "",
            customerName = doc.getString("customerName") ?: "",
            customerEmail = doc.getString("customerEmail") ?: "",
            amount = doc.getDouble("amount") ?: 160.0,
            issueDate = issueMillis,
            dueDate = dueMillis,
            status = doc.getString("status") ?: "PENDING",
            description = doc.getString("description") ?: "Monthly Pool Service",
            stripeCheckoutUrl = doc.getString("stripeCheckoutUrl") ?: "",
            stripePaymentIntentId = stripePi,
            paymentMethod = doc.getString("paymentMethod") ?: "",
            paidDate = paidMillis,
            syncStatus = SyncStatus.SYNCED,
            lastModified = remoteModified
        )
    }

    private fun shouldApplyRemoteInvoice(
        existing: Invoice?,
        incoming: Invoice,
        fromCache: Boolean = false
    ): Boolean {
        if (!SyncTimestampPolicy.shouldAdoptIncoming(
                localTs = existing?.lastModified,
                incomingTs = incoming.lastModified,
                localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED,
                fromCache = fromCache
            )
        ) {
            return false
        }
        if (existing != null &&
            !SyncTimestampPolicy.isSeededOrDefault(existing.lastModified) &&
            existing.status.equals("PAID", ignoreCase = true) &&
            !incoming.status.equals("PAID", ignoreCase = true) &&
            existing.lastModified >= incoming.lastModified
        ) {
            return false
        }
        return true
    }

    private fun chemicalToMap(chem: ChemicalEntity, uid: String): Map<String, Any> {
        val safeId = safeFirestoreId(chem.id, "chem")
        val safeTs = chem.lastRestocked.coerceAtLeast(0L)
        return mapOf(
            "id" to safeId,
            "userId" to uid,
            "tenantId" to resolveWriteTenantId(chem.tenantId),
            "name" to chem.name.trim().take(120).ifBlank { "Chemical" },
            "category" to chem.category.trim().take(60).ifBlank { "General" },
            "quantity" to (chem.quantity.takeIf { it.isFinite() } ?: 0.0).coerceAtLeast(0.0),
            "unit" to chem.unit.trim().take(40).ifBlank { "Gallons" },
            "reorderThreshold" to (chem.reorderThreshold.takeIf { it.isFinite() } ?: 0.0).coerceAtLeast(0.0),
            "location" to chem.location.trim().take(120).ifBlank { "Truck #1" },
            "unitCost" to (chem.unitCost.takeIf { it.isFinite() } ?: 0.0).coerceAtLeast(0.0),
            "lastRestocked" to safeTs,
            "lastModified" to safeTs
        )
    }

    private suspend fun pushWaterReadingDoc(
        waterColRef: com.google.firebase.firestore.CollectionReference,
        uid: String,
        w: WaterChemistryReadingEntity,
        existsRemotely: Boolean? = null
    ) {
        val docId = safeFirestoreId(w.id, "chem")
        val docRef = waterColRef.document(docId)
        val safeCustId = safeFirestoreId(w.customerId.ifBlank { "cust_general" }, "cust")
        val safeName = w.customerName.trim().take(120).ifBlank { "Pool Customer" }
        val safeGallons = w.poolGallons.coerceIn(0, 500000)
        val safeType = w.poolType.trim().take(40).ifBlank { "Chlorine" }
        val safePh = (w.ph.takeIf { it.isFinite() } ?: 7.4).coerceIn(0.0, 14.0)
        val safeCl = (w.freeChlorine.takeIf { it.isFinite() } ?: 3.0).coerceIn(0.0, 50.0)
        val safeAlk = w.totalAlkalinity.coerceIn(0, 500)
        val safeTech = w.technicianName.trim().take(100)
        val safeNotes = w.notes.trim().take(1000)
        val safeSummary = w.statusSummary.trim().take(60)
        val hasDoc = existsRemotely ?: (docRef.get().awaitResult()?.exists() == true)
        if (hasDoc) {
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
            ).awaitResult()
        } else {
            docRef.set(
                mapOf<String, Any>(
                    "userId" to uid,
                    "customerId" to safeCustId,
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
            ).awaitResult()
        }
    }

    private fun parseStripeConfigDoc(doc: DocumentSnapshot): StripeConfig {
        val remoteModified = doc.getLong("lastModified")?.takeIf { it > 0L } ?: 0L
        return StripeConfig(
            id = 1,
            tenantId = doc.getString("tenantId")?.takeIf { it.isNotBlank() } ?: com.example.data.model.TenantConstants.FOUNDING_TENANT_ID,
            stripeAccountId = doc.getString("stripeAccountId") ?: "acct_1N9PoolPro789",
            publishableKey = doc.getString("publishableKey") ?: "",
            secretKey = doc.getString("secretKey") ?: "",
            isConnected = doc.getBoolean("isConnected") ?: true,
            isLiveMode = doc.getBoolean("isLiveMode") ?: false,
            autoInvoicingEnabled = doc.getBoolean("autoInvoicingEnabled") ?: true,
            sendReceiptOnPayment = doc.getBoolean("sendReceiptOnPayment") ?: true,
            biometricLockEnabled = doc.getBoolean("biometricLockEnabled") ?: false,
            masterPin = doc.getString("masterPin") ?: "1234",
            companyName = doc.getString("companyName") ?: "Rainbow Pools",
            companyEmail = doc.getString("companyEmail") ?: "service@rainbowpools.com",
            companyPhone = doc.getString("companyPhone") ?: "(555) 438-7665",
            syncStatus = SyncStatus.SYNCED,
            lastModified = remoteModified
        )
    }

    private fun stripeConfigToMap(config: StripeConfig, uid: String): Map<String, Any> = mapOf(
        "id" to config.id,
        "userId" to uid,
        "tenantId" to resolveWriteTenantId(config.tenantId),
        "stripeAccountId" to config.stripeAccountId,
        "publishableKey" to config.publishableKey,
        // Keep Stripe secret keys strictly device-local; never upload to Firestore
        "secretKey" to "",
        "isConnected" to config.isConnected,
        "isLiveMode" to config.isLiveMode,
        "autoInvoicingEnabled" to config.autoInvoicingEnabled,
        "sendReceiptOnPayment" to config.sendReceiptOnPayment,
        "biometricLockEnabled" to config.biometricLockEnabled,
        "masterPin" to com.example.util.CredentialHasher.hashPin(config.masterPin).take(128),
        "companyName" to config.companyName,
        "companyEmail" to config.companyEmail,
        "companyPhone" to config.companyPhone,
        "lastModified" to config.lastModified.coerceAtLeast(0L),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun stopToMap(stop: RouteStop, uid: String): Map<String, Any> = mapOf(
        "id" to stop.id,
        "userId" to uid,
        "tenantId" to resolveWriteTenantId(stop.tenantId),
        "customerId" to stop.customerId,
        "dayOfWeek" to stop.dayOfWeek,
        "stopOrder" to stop.stopOrder,
        "isCompleted" to stop.isCompleted,
        "completedAt" to (stop.completedAt ?: 0L),
        "notes" to stop.notes,
        "lastModified" to stop.lastModified,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun bodyOfWaterToMap(body: com.example.data.model.BodyOfWater, uid: String): Map<String, Any> = mapOf(
        "id" to body.id,
        "userId" to uid,
        "tenantId" to resolveWriteTenantId(body.tenantId),
        "customerId" to body.customerId,
        "name" to body.name.trim().take(120).ifBlank { "Main Pool" },
        "waterType" to body.waterType.trim().take(40).ifBlank { "POOL" },
        "gallons" to body.gallons.coerceIn(0, 5_000_000),
        "surfaceType" to body.surfaceType.trim().take(40).ifBlank { "Plaster" },
        "sanitizerType" to body.sanitizerType.trim().take(40).ifBlank { "Chlorine" },
        "targetPh" to body.targetPh.coerceIn(0.0, 14.0),
        "targetChlorine" to body.targetChlorine.coerceIn(0.0, 50.0),
        "minFlowRateGpm" to body.minFlowRateGpm.coerceIn(0.0, 10_000.0),
        "maxFilterPressurePsi" to body.maxFilterPressurePsi.coerceIn(0.0, 150.0),
        "requiresDailyLog" to body.requiresDailyLog,
        "lastModified" to body.lastModified.coerceAtLeast(0L)
    )

    private fun parseBodyOfWaterDoc(doc: DocumentSnapshot): com.example.data.model.BodyOfWater? {
        val custId = (doc.getString("customerId") ?: "").trim()
        if (custId.isEmpty()) return null
        val id = doc.getString("id")?.takeIf { it.isNotBlank() } ?: doc.id
        return com.example.data.model.BodyOfWater(
            id = id,
            tenantId = doc.getString("tenantId")?.takeIf { it.isNotBlank() } ?: com.example.data.model.TenantConstants.FOUNDING_TENANT_ID,
            customerId = custId,
            name = doc.getString("name")?.takeIf { it.isNotBlank() } ?: "Main Pool",
            waterType = doc.getString("waterType")?.takeIf { it.isNotBlank() } ?: "POOL",
            gallons = doc.getLong("gallons")?.toInt()?.coerceAtLeast(100) ?: 15000,
            surfaceType = doc.getString("surfaceType") ?: "Plaster",
            sanitizerType = doc.getString("sanitizerType") ?: "Chlorine",
            targetPh = doc.getDouble("targetPh") ?: 7.4,
            targetChlorine = doc.getDouble("targetChlorine") ?: 3.0,
            minFlowRateGpm = doc.getDouble("minFlowRateGpm") ?: 0.0,
            maxFilterPressurePsi = doc.getDouble("maxFilterPressurePsi") ?: 30.0,
            requiresDailyLog = doc.getBoolean("requiresDailyLog") ?: false,
            syncStatus = SyncStatus.SYNCED,
            lastModified = doc.getLong("lastModified") ?: 0L
        )
    }

    private fun poolEquipmentToMap(
        equipment: com.example.data.model.PoolEquipment,
        uid: String
    ): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "id" to equipment.id,
            "userId" to uid,
            "tenantId" to resolveWriteTenantId(equipment.tenantId),
            "customerId" to equipment.customerId,
            "category" to equipment.category.trim().take(60).ifBlank { "Pump" },
            "manufacturer" to equipment.manufacturer.trim().take(100),
            "modelNumber" to equipment.modelNumber.trim().take(120),
            "serialNumber" to equipment.serialNumber.trim().take(120),
            "voltage" to equipment.voltage.trim().take(60),
            "horsepowerOrCapacity" to equipment.horsepowerOrCapacity.trim().take(80),
            "additionalSpecs" to equipment.additionalSpecs.trim().take(400),
            "photoUrisJson" to equipment.photoUrisJson.take(200_000),
            "replacementPartsJson" to equipment.replacementPartsJson.take(8000),
            "maintenanceHistoryJson" to equipment.maintenanceHistoryJson.take(16000),
            "aiScannedDataPlate" to equipment.aiScannedDataPlate,
            "notes" to equipment.notes.trim().take(600),
            "lastModified" to equipment.lastModified.coerceAtLeast(0L)
        )
        equipment.installDateMillis?.takeIf { it > 0L }?.let { map["installDateMillis"] = it }
        equipment.warrantyExpirationMillis?.takeIf { it > 0L }?.let { map["warrantyExpirationMillis"] = it }
        return map
    }

    private fun parsePoolEquipmentDoc(doc: DocumentSnapshot): com.example.data.model.PoolEquipment? {
        val custId = (doc.getString("customerId") ?: "").trim()
        if (custId.isEmpty()) return null
        val id = doc.getString("id")?.takeIf { it.isNotBlank() } ?: doc.id
        return com.example.data.model.PoolEquipment(
            id = id,
            tenantId = doc.getString("tenantId")?.takeIf { it.isNotBlank() }
                ?: com.example.data.model.TenantConstants.FOUNDING_TENANT_ID,
            customerId = custId,
            category = doc.getString("category")?.takeIf { it.isNotBlank() } ?: "Pump",
            manufacturer = doc.getString("manufacturer") ?: "",
            modelNumber = doc.getString("modelNumber") ?: "",
            serialNumber = doc.getString("serialNumber") ?: "",
            voltage = doc.getString("voltage") ?: "",
            horsepowerOrCapacity = doc.getString("horsepowerOrCapacity") ?: "",
            additionalSpecs = doc.getString("additionalSpecs") ?: "",
            installDateMillis = doc.getLong("installDateMillis")?.takeIf { it > 0L },
            warrantyExpirationMillis = doc.getLong("warrantyExpirationMillis")?.takeIf { it > 0L },
            photoUrisJson = doc.getString("photoUrisJson")?.takeIf { it.isNotBlank() } ?: "[]",
            replacementPartsJson = doc.getString("replacementPartsJson")?.takeIf { it.isNotBlank() } ?: "[]",
            maintenanceHistoryJson = doc.getString("maintenanceHistoryJson")?.takeIf { it.isNotBlank() } ?: "[]",
            aiScannedDataPlate = doc.getBoolean("aiScannedDataPlate") ?: false,
            notes = doc.getString("notes") ?: "",
            syncStatus = SyncStatus.SYNCED,
            lastModified = doc.getLong("lastModified") ?: 0L
        )
    }

    private fun operationalCollectionRef(
        uid: String,
        collection: String,
        tenantId: String = activeTenantId.value
    ): com.google.firebase.firestore.CollectionReference {
        return com.example.util.TenantFirestoreRouter.primaryCollection(
            firestore = getFirestore(),
            tenantId = tenantId,
            uid = uid,
            collection = collection,
            useTenantPathForFounding = _foundingTenantPathEnabled.value
        )
    }

    private fun mirrorCollectionRefIfDualWrite(
        uid: String,
        collection: String,
        tenantId: String = activeTenantId.value
    ): com.google.firebase.firestore.CollectionReference? {
        return com.example.util.TenantFirestoreRouter.mirrorCollectionIfDualWrite(
            firestore = getFirestore(),
            tenantId = tenantId,
            uid = uid,
            collection = collection,
            useTenantPathForFounding = _foundingTenantPathEnabled.value,
            dualWriteFounding = _foundingDualWriteEnabled.value
        )
    }

    private suspend fun setOperationalDocWithOptionalMirror(
        uid: String,
        collection: String,
        docId: String,
        payload: Map<String, Any>,
        tenantId: String = activeTenantId.value,
        rawId: String? = null
    ) {
        val docRef = operationalCollectionRef(uid, collection, tenantId).document(docId)
        try {
            docRef.set(payload, SetOptions.merge()).awaitResult()
        } catch (e: Exception) {
            val isPermDenied = (e as? com.google.firebase.firestore.FirebaseFirestoreException)?.code ==
                com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                e.message?.contains("PERMISSION_DENIED", ignoreCase = true) == true
            if (!isPermDenied) throw e
            val snap = runCatching { docRef.get().awaitResult() }.getOrNull()
            val cleanPayload = payload.filterValues { it != FieldValue.delete() }.toMutableMap()
            snap?.takeIf { it.exists() }?.get("createdAt")?.let { existingCreated ->
                cleanPayload.putIfAbsent("createdAt", existingCreated)
            }
            docRef.set(cleanPayload).awaitResult()
        }
        BackupManager.addCloudConfirmedIds(
            context,
            uid,
            collection,
            listOfNotNull(docId, rawId?.takeIf { it.isNotBlank() })
        )
        mirrorCollectionRefIfDualWrite(uid, collection, tenantId)?.let { mirror ->
            runCatching {
                val mirrorRef = mirror.document(docId)
                try {
                    mirrorRef.set(payload, SetOptions.merge()).awaitResult()
                } catch (_: Exception) {
                    val snap = runCatching { mirrorRef.get().awaitResult() }.getOrNull()
                    val cleanPayload = payload.filterValues { it != FieldValue.delete() }.toMutableMap()
                    snap?.takeIf { it.exists() }?.get("createdAt")?.let { existingCreated ->
                        cleanPayload.putIfAbsent("createdAt", existingCreated)
                    }
                    mirrorRef.set(cleanPayload).awaitResult()
                }
            }
        }
    }

    private suspend fun setCustomerDocWithLegacySelfHeal(
        uid: String,
        docId: String,
        payload: Map<String, Any>,
        tenantId: String = activeTenantId.value,
        rawId: String? = null
    ) {
        val docRef = operationalCollectionRef(uid, "customers", tenantId).document(docId)
        try {
            docRef.set(payload, SetOptions.merge()).awaitResult()
        } catch (e: Exception) {
            val isPermDenied = (e as? com.google.firebase.firestore.FirebaseFirestoreException)?.code ==
                com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                e.message?.contains("PERMISSION_DENIED", ignoreCase = true) == true
            if (!isPermDenied) throw e
            val snap = runCatching { docRef.get().awaitResult() }.getOrNull()
            val cleanPayload = payload.filterValues { it != FieldValue.delete() }.toMutableMap()
            snap?.takeIf { it.exists() }?.get("createdAt")?.let { existingCreated ->
                cleanPayload["createdAt"] = existingCreated
            }
            docRef.set(cleanPayload).awaitResult()
        }
        BackupManager.addCloudConfirmedIds(
            context,
            uid,
            "customers",
            listOfNotNull(docId, rawId?.takeIf { it.isNotBlank() })
        )
        mirrorCollectionRefIfDualWrite(uid, "customers", tenantId)?.let { mirror ->
            runCatching {
                val mirrorRef = mirror.document(docId)
                try {
                    mirrorRef.set(payload, SetOptions.merge()).awaitResult()
                } catch (_: Exception) {
                    val snap = runCatching { mirrorRef.get().awaitResult() }.getOrNull()
                    val cleanPayload = payload.filterValues { it != FieldValue.delete() }.toMutableMap()
                    snap?.takeIf { it.exists() }?.get("createdAt")?.let { existingCreated ->
                        cleanPayload["createdAt"] = existingCreated
                    }
                    mirrorRef.set(cleanPayload).awaitResult()
                }
            }
        }
    }

    // Direct Cloud Push helpers (routed via TenantFirestoreRouter with optional founding dual-write)
    private fun pushCustomerToCloudIfOnline(customer: Customer) {
        scope.launch {
            val uid = Firebase.auth.currentUser?.uid ?: return@launch
            val targetTenant = resolveWriteTenantId(customer.tenantId)
            val docId = safeFirestoreId(customer.id, "cust")
            val docPath = com.example.util.TenantFirestoreRouter.operationalDocPath(
                tenantId = targetTenant,
                uid = uid,
                collection = "customers",
                docId = docId,
                useTenantPathForFounding = _foundingTenantPathEnabled.value
            )
            try {
                val payload = customerToMap(customer.copy(tenantId = targetTenant), uid)
                setCustomerDocWithLegacySelfHeal(uid, docId, payload, targetTenant, rawId = customer.id)
                val current = customerDao.getCustomerById(customer.id)
                if (current != null && current.lastModified <= customer.lastModified) {
                    customerDao.insertCustomer(current.copy(syncStatus = SyncStatus.SYNCED))
                }
                markSingleRecordCloudSynced()
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, docPath)
                Log.w(TAG, "Cloud sync customer error: ${e.message}")
            }
        }
    }

    /**
     * Coordinated atomic Firestore WriteBatch commit for route stop reordering so all stops
     * in a route update together in a single batch commit instead of one-at-a-time writes.
     */
    private fun pushCustomersBatchToCloudIfOnline(customers: List<Customer>) {
        if (customers.isEmpty()) return
        scope.launch {
            val uid = Firebase.auth.currentUser?.uid ?: return@launch
            try {
                val ops = mutableListOf<com.example.util.DatabaseScalingHelper.FirestoreBatchOp>()
                for (customer in customers) {
                    val targetTenant = resolveWriteTenantId(customer.tenantId)
                    val docId = safeFirestoreId(customer.id, "cust")
                    val payload = customerToMap(customer.copy(tenantId = targetTenant), uid)
                    val primaryRef = operationalCollectionRef(uid, "customers", targetTenant).document(docId)
                    ops += com.example.util.DatabaseScalingHelper.FirestoreBatchOp.Set(
                        ref = primaryRef,
                        data = payload,
                        merge = true
                    )
                    mirrorCollectionRefIfDualWrite(uid, "customers", targetTenant)?.let { mirror ->
                        ops += com.example.util.DatabaseScalingHelper.FirestoreBatchOp.Set(
                            ref = mirror.document(docId),
                            data = payload,
                            merge = true
                        )
                    }
                }
                try {
                    com.example.util.DatabaseScalingHelper.commitFirestoreBatches(getFirestore(), ops)
                } catch (batchErr: Exception) {
                    val isPermDenied = (batchErr as? com.google.firebase.firestore.FirebaseFirestoreException)?.code ==
                        com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                        batchErr.message?.contains("PERMISSION_DENIED", ignoreCase = true) == true
                    if (!isPermDenied) throw batchErr
                    for (customer in customers) {
                        val targetTenant = resolveWriteTenantId(customer.tenantId)
                        val docId = safeFirestoreId(customer.id, "cust")
                        val payload = customerToMap(customer.copy(tenantId = targetTenant), uid)
                        setCustomerDocWithLegacySelfHeal(uid, docId, payload, targetTenant, rawId = customer.id)
                    }
                }
                BackupManager.addCloudConfirmedIds(
                    context,
                    uid,
                    "customers",
                    customers.flatMap { listOf(it.id, safeFirestoreId(it.id, "cust")) }
                )

                database.withTransaction {
                    val existingById = customerDao.getAllCustomersDirect().associateBy { it.id }
                    val syncedList = customers.mapNotNull { pushed ->
                        val current = existingById[pushed.id]
                        if (current != null && current.lastModified <= pushed.lastModified) {
                            current.copy(syncStatus = SyncStatus.SYNCED)
                        } else {
                            null
                        }
                    }
                    if (syncedList.isNotEmpty()) {
                        customerDao.insertCustomers(syncedList)
                    }
                }
                markSingleRecordCloudSynced()
                updatePendingSyncCount()
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                _dispatchSyncState.value = DispatchSyncState.CLOUD_PENDING
                scheduleBackgroundReconnectSync()
                updatePendingSyncCount()
                handleFirestoreError(e, OperationType.WRITE, "users/$uid/customers[route_batch]")
                Log.w(TAG, "Coordinated route batch cloud sync deferred: ${e.message}")
            }
        }
    }

    private suspend fun deleteEntityFromCloudSuspend(collectionName: String, rawId: String, prefix: String) {
        try {
            val uid = Firebase.auth.currentUser?.uid ?: return
            val targetTenant = activeTenantId.value
            val colRef = operationalCollectionRef(uid, collectionName, targetTenant)
            val safeId = safeFirestoreId(rawId, prefix)
            colRef.document(safeId).delete().awaitResult()
            if (safeId != rawId && rawId.isNotBlank()) {
                colRef.document(rawId).delete().awaitResult()
            }
            mirrorCollectionRefIfDualWrite(uid, collectionName, targetTenant)?.let { mirror ->
                runCatching { mirror.document(safeId).delete().awaitResult() }
            }
            BackupManager.removeCloudConfirmedId(context, collectionName, rawId, uid)
            BackupManager.removeCloudConfirmedId(context, collectionName, safeId, uid)
            BackupManager.markCloudDeleteSynced(context, collectionName, rawId)
            markSingleRecordCloudSynced()
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Cloud delete $collectionName/$rawId queued for next sync: ${e.message}")
        }
    }

    private fun deleteEntityFromCloudIfOnline(collectionName: String, rawId: String, prefix: String) {
        scope.launch {
            deleteEntityFromCloudSuspend(collectionName, rawId, prefix)
            updatePendingSyncCount()
        }
    }

    private fun deleteCustomerFromCloudIfOnline(customerId: String) {
        deleteEntityFromCloudIfOnline("customers", customerId, "cust")
    }

    private fun technicianToMap(technician: Technician, uid: String): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "id" to technician.id,
            "userId" to uid,
            "tenantId" to resolveWriteTenantId(technician.tenantId),
            "name" to technician.name.trim().take(120).ifBlank { "Technician" },
            "pin" to com.example.util.CredentialHasher.hashPin(technician.pin).take(128).ifBlank { com.example.util.CredentialHasher.hashPin("1234") },
            "phone" to technician.phone.trim().take(40),
            "email" to technician.email.trim().take(160),
            "truckNumber" to technician.truckNumber.trim().take(40),
            "assignedDays" to technician.assignedDays.trim().take(120),
            "isActive" to technician.isActive,
            "isLead" to technician.isLead,
            "homeAddress" to technician.homeAddress.trim().take(250),
            "lastModified" to technician.lastModified.coerceAtLeast(0L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        map["startLat"] = technician.startLat?.takeIf { it.isFinite() }?.coerceIn(-90.0, 90.0) ?: FieldValue.delete()
        map["startLon"] = technician.startLon?.takeIf { it.isFinite() }?.coerceIn(-180.0, 180.0) ?: FieldValue.delete()
        return map
    }

    private fun parseTechnicianDoc(doc: DocumentSnapshot): Technician {
        val id = doc.getString("id") ?: doc.id
        val lat = doc.getDouble("startLat")?.takeIf { it.isFinite() && it != 0.0 }
        val lon = doc.getDouble("startLon")?.takeIf { it.isFinite() && it != 0.0 }
        val mod = doc.getLong("lastModified")?.takeIf { it > 0L }
            ?: doc.getTimestamp("updatedAt")?.toDate()?.time
            ?: 0L
        return Technician(
            id = id,
            tenantId = doc.getString("tenantId")?.trim()?.takeIf { it.isNotEmpty() } ?: activeTenantId.value,
            name = doc.getString("name") ?: "Technician",
            pin = doc.getString("pin") ?: "1234",
            phone = doc.getString("phone") ?: "",
            email = doc.getString("email") ?: "",
            truckNumber = doc.getString("truckNumber") ?: "Truck #1",
            assignedDays = doc.getString("assignedDays") ?: "Monday",
            isActive = doc.getBoolean("isActive") ?: true,
            isLead = doc.getBoolean("isLead") ?: false,
            homeAddress = doc.getString("homeAddress") ?: "",
            startLat = lat,
            startLon = lon,
            lastModified = mod
        )
    }

    private fun pushRouteStopToCloudIfOnline(stop: RouteStop) {
        scope.launch {
            if (FirebaseApp.getApps(context).isEmpty()) return@launch
            val uid = Firebase.auth.currentUser?.uid ?: return@launch
            val targetTenant = resolveWriteTenantId(stop.tenantId)
            val docId = safeFirestoreId(stop.id, "stop")
            val docPath = com.example.util.TenantFirestoreRouter.operationalDocPath(
                tenantId = targetTenant,
                uid = uid,
                collection = "route_stops",
                docId = docId,
                useTenantPathForFounding = _foundingTenantPathEnabled.value
            )
            try {
                val payload = stopToMap(stop.copy(tenantId = targetTenant), uid)
                setOperationalDocWithOptionalMirror(uid, "route_stops", docId, payload, targetTenant, rawId = stop.id)
                val current = routeStopDao.getStopById(stop.id)
                if (current != null && current.lastModified <= stop.lastModified) {
                    routeStopDao.insertStop(current.copy(syncStatus = SyncStatus.SYNCED))
                }
                markSingleRecordCloudSynced()
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, docPath)
                Log.w(TAG, "Cloud sync route stop error: ${e.message}")
            }
        }
    }

    private fun pushReportToCloudIfOnline(report: ServiceReport) {
        scope.launch {
            if (FirebaseApp.getApps(context).isEmpty()) return@launch
            val uid = Firebase.auth.currentUser?.uid ?: return@launch
            val targetTenant = resolveWriteTenantId(report.tenantId)
            val docId = safeFirestoreId(report.id, "rep")
            val docPath = com.example.util.TenantFirestoreRouter.operationalDocPath(
                tenantId = targetTenant,
                uid = uid,
                collection = "service_reports",
                docId = docId,
                useTenantPathForFounding = _foundingTenantPathEnabled.value
            )
            try {
                val payload = reportToMap(report.copy(tenantId = targetTenant), uid)
                setOperationalDocWithOptionalMirror(uid, "service_reports", docId, payload, targetTenant, rawId = report.id)
                val current = serviceReportDao.getReportById(report.id)
                if (current != null && current.lastModified <= report.lastModified) {
                    serviceReportDao.insertReport(current.copy(syncStatus = SyncStatus.SYNCED))
                }
                com.example.util.DailyDispatchCacheManager.markPhotoSynced(context, report.id)
                markSingleRecordCloudSynced()
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, docPath)
                Log.w(TAG, "Cloud sync report error: ${e.message}")
                scheduleBackgroundReconnectSync()
            }
        }
    }

    private fun pushInvoiceToCloudIfOnline(invoice: Invoice) {
        scope.launch {
            if (FirebaseApp.getApps(context).isEmpty()) return@launch
            val uid = Firebase.auth.currentUser?.uid ?: return@launch
            val targetTenant = resolveWriteTenantId(invoice.tenantId)
            val docId = safeFirestoreId(invoice.id, "inv")
            val docPath = com.example.util.TenantFirestoreRouter.operationalDocPath(
                tenantId = targetTenant,
                uid = uid,
                collection = "invoices",
                docId = docId,
                useTenantPathForFounding = _foundingTenantPathEnabled.value
            )
            try {
                val payload = invoiceToMap(invoice.copy(tenantId = targetTenant), uid)
                setOperationalDocWithOptionalMirror(uid, "invoices", docId, payload, targetTenant, rawId = invoice.id)
                val current = invoiceDao.getInvoiceById(invoice.id)
                if (current != null && current.lastModified <= invoice.lastModified) {
                    invoiceDao.insertInvoice(current.copy(syncStatus = SyncStatus.SYNCED))
                }
                markSingleRecordCloudSynced()
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, docPath)
                Log.w(TAG, "Cloud sync invoice error: ${e.message}")
            }
        }
    }

    private fun pushChemicalToCloudIfOnline(chemical: ChemicalEntity) {
        scope.launch {
            if (FirebaseApp.getApps(context).isEmpty()) return@launch
            val uid = Firebase.auth.currentUser?.uid
            if (uid.isNullOrBlank() || !checkNetworkConnection()) {
                scheduleBackgroundReconnectSync()
                updatePendingSyncCount()
                return@launch
            }
            val targetTenant = resolveWriteTenantId(chemical.tenantId)
            val docId = safeFirestoreId(chemical.id, "chem")
            val docPath = com.example.util.TenantFirestoreRouter.operationalDocPath(
                tenantId = targetTenant,
                uid = uid,
                collection = "chemicals",
                docId = docId,
                useTenantPathForFounding = _foundingTenantPathEnabled.value
            )
            try {
                val map = chemicalToMap(chemical.copy(tenantId = targetTenant), uid)
                setOperationalDocWithOptionalMirror(uid, "chemicals", docId, map, targetTenant, rawId = chemical.id)
                val latestLocal = chemicalDao.getChemicalById(chemical.id)
                if (latestLocal == null || latestLocal.lastRestocked <= chemical.lastRestocked) {
                    BackupManager.clearEntityCloudDirty(context, "chemicals", chemical.id)
                }
                markSingleRecordCloudSynced()
                updatePendingSyncCount()
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, docPath)
                Log.w(TAG, "Cloud sync chemical error (kept dirty for retry): ${e.message}")
                scheduleBackgroundReconnectSync()
                updatePendingSyncCount()
            }
        }
    }

    private fun deleteChemicalFromCloudIfOnline(chemicalId: String) {
        deleteEntityFromCloudIfOnline("chemicals", chemicalId, "chem")
    }

    private fun pushTechnicianToCloudIfOnline(technician: Technician) {
        scope.launch {
            if (FirebaseApp.getApps(context).isEmpty()) return@launch
            val uid = Firebase.auth.currentUser?.uid
            if (uid.isNullOrBlank() || !checkNetworkConnection()) {
                scheduleBackgroundReconnectSync()
                updatePendingSyncCount()
                return@launch
            }
            val targetTenant = resolveWriteTenantId(technician.tenantId)
            val docId = safeFirestoreId(technician.id, "tech")
            val docPath = com.example.util.TenantFirestoreRouter.operationalDocPath(
                tenantId = targetTenant,
                uid = uid,
                collection = "technicians",
                docId = docId,
                useTenantPathForFounding = _foundingTenantPathEnabled.value
            )
            try {
                val payload = technicianToMap(technician.copy(tenantId = targetTenant), uid)
                setOperationalDocWithOptionalMirror(uid, "technicians", docId, payload, targetTenant, rawId = technician.id)
                val latestLocal = technicianDao.getTechnicianById(technician.id)
                if (latestLocal == null || latestLocal.lastModified <= technician.lastModified) {
                    BackupManager.clearEntityCloudDirty(context, "technicians", technician.id)
                }
                markSingleRecordCloudSynced()
                updatePendingSyncCount()
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, docPath)
                Log.w(TAG, "Cloud sync technician error (kept dirty for retry): ${e.message}")
                scheduleBackgroundReconnectSync()
                updatePendingSyncCount()
            }
        }
    }

    private fun deleteTechnicianFromCloudIfOnline(technicianId: String) {
        deleteEntityFromCloudIfOnline("technicians", technicianId, "tech")
    }

    private fun pushStripeConfigToCloudIfOnline(config: StripeConfig) {
        scope.launch {
            if (FirebaseApp.getApps(context).isEmpty()) return@launch
            val uid = Firebase.auth.currentUser?.uid ?: return@launch
            val targetTenant = resolveWriteTenantId(config.tenantId)
            val docPath = com.example.util.TenantFirestoreRouter.operationalDocPath(
                tenantId = targetTenant,
                uid = uid,
                collection = "stripe_config",
                docId = "1",
                useTenantPathForFounding = _foundingTenantPathEnabled.value
            )
            try {
                val payload = stripeConfigToMap(config.copy(tenantId = targetTenant), uid)
                setOperationalDocWithOptionalMirror(uid, "stripe_config", "1", payload, targetTenant)
                val current = stripeConfigDao.getConfigDirect()
                if (current != null && current.lastModified <= config.lastModified) {
                    stripeConfigDao.insertConfig(current.copy(syncStatus = SyncStatus.SYNCED))
                }
                markSingleRecordCloudSynced()
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, docPath)
                Log.w(TAG, "Cloud sync stripe config error: ${e.message}")
            }
        }
    }

    // Full 2-Way Sync between Local SQLite and Firebase Firestore
    suspend fun syncPendingDataNow(forcePushMissing: Boolean = false): Boolean = syncMutex.withLock {
        awaitInitialization()
        initMutex.withLock {
            runCatching { reconcileBillingOnAppUpdateLocked() }
        }
        _syncInfo.value = _syncInfo.value.copy(
            isSyncing = true,
            message = "Synchronizing SQLite with Firebase Cloud..."
        )

        val currentUser = Firebase.auth.currentUser
        if (currentUser == null) {
            _syncInfo.value = _syncInfo.value.copy(
                isSyncing = false,
                message = "Sign in with Google to synchronize with Firebase"
            )
            return@withLock false
        }

        if (isQuotaCooldownActive()) {
            _syncInfo.value = _syncInfo.value.copy(
                isSyncing = false,
                message = "Cloud sync paused briefly — edits saved safely on device"
            )
            return@withLock false
        }

        return@withLock try {
            val uid = currentUser.uid
            val firestore = getFirestore()
            val userDocRef = firestore.collection("users").document(uid)
            val stepWarnings = mutableListOf<String>()
            val isPostUpdateBillingSync =
                prefs.getInt(KEY_LAST_BILLING_CLOUD_SYNC_VERSION, 0) != currentAppVersionCode

            suspend fun runSyncStep(section: String, opType: OperationType, block: suspend () -> Unit) {
                if (isQuotaCooldownActive()) {
                    if ("QUOTA_EXHAUSTED" !in stepWarnings) stepWarnings.add("QUOTA_EXHAUSTED")
                    return
                }
                try {
                    block()
                } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (isQuotaExhaustedError(e)) {
                        recordQuotaExhausted(e)
                        if ("QUOTA_EXHAUSTED" !in stepWarnings) stepWarnings.add("QUOTA_EXHAUSTED")
                        Log.w(TAG, "Cloud sync paused in $section due to Firestore quota limit")
                    } else {
                        handleFirestoreError(e, opType, "users/$uid/$section")
                        Log.w(TAG, "Cloud sync warning in $section: ${e.message}", e)
                        stepWarnings.add("$section (${e.localizedMessage ?: "sync error"})")
                    }
                }
            }

            suspend fun runSyncItem(
                section: String,
                itemId: String,
                opType: OperationType,
                block: suspend () -> Unit
            ): Boolean {
                if (isQuotaCooldownActive()) {
                    if ("QUOTA_EXHAUSTED" !in stepWarnings) stepWarnings.add("QUOTA_EXHAUSTED")
                    return false
                }
                return try {
                    block()
                    true
                } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (isQuotaExhaustedError(e)) {
                        recordQuotaExhausted(e)
                        if ("QUOTA_EXHAUSTED" !in stepWarnings) stepWarnings.add("QUOTA_EXHAUSTED")
                        Log.w(TAG, "Cloud sync paused in $section/$itemId due to Firestore quota limit")
                    } else {
                        handleFirestoreError(e, opType, "users/$uid/$section/$itemId")
                        Log.w(TAG, "Cloud sync item warning in $section/$itemId: ${e.message}", e)
                        stepWarnings.add("$section/$itemId (${e.localizedMessage ?: "sync error"})")
                    }
                    false
                }
            }

            // 0. Flush any queued local deletions to Firestore first so deleted items never resurrect on pull
            runSyncStep("pending_deletes", OperationType.DELETE) {
                val pendingDeletes = BackupManager.getPendingCloudDeletes(context)
                for ((colName, rawId) in pendingDeletes) {
                    runSyncItem("pending_deletes", rawId, OperationType.DELETE) {
                        val safeId = safeFirestoreId(rawId, collectionDocPrefix(colName))
                        val colRef = operationalCollectionRef(uid, colName)
                        colRef.document(safeId).delete().awaitResult()
                        if (safeId != rawId && rawId.isNotBlank()) {
                            colRef.document(rawId).delete().awaitResult()
                        }
                        val fallbackDocId = safeFirestoreId(rawId, "doc")
                        if (fallbackDocId != safeId && fallbackDocId != rawId) {
                            runCatching { colRef.document(fallbackDocId).delete().awaitResult() }
                        }
                        mirrorCollectionRefIfDualWrite(uid, colName)?.let { mirror ->
                            runCatching { mirror.document(safeId).delete().awaitResult() }
                        }
                        BackupManager.removeCloudConfirmedId(context, colName, rawId, uid)
                        BackupManager.removeCloudConfirmedId(context, colName, safeId, uid)
                        BackupManager.markCloudDeleteSynced(context, colName, rawId)
                    }
                }
            }

            // 1. Push all pending SQLite records & queued offline route reorders to Firestore
            runSyncStep("route_dispatch_queue", OperationType.WRITE) {
                reconcilePendingRouteReordersWithCloud()
            }

            runSyncStep("customers", OperationType.WRITE) {
                runCatching { syncAllCustomerEquipmentSummaries() }
                val pendingCust = customerDao.getPendingSyncCustomers()
                for (c in pendingCust) {
                    runSyncItem("customers", c.id, OperationType.WRITE) {
                        val docId = safeFirestoreId(c.id, "cust")
                        val tenant = resolveWriteTenantId(c.tenantId)
                        setCustomerDocWithLegacySelfHeal(uid, docId, customerToMap(c.copy(tenantId = tenant), uid), tenant, rawId = c.id)
                        customerDao.insertCustomer(c.copy(syncStatus = SyncStatus.SYNCED))
                    }
                }
            }

            runSyncStep("route_stops", OperationType.WRITE) {
                val pendingStops = routeStopDao.getPendingSyncStops()
                for (s in pendingStops) {
                    runSyncItem("route_stops", s.id, OperationType.WRITE) {
                        val docId = safeFirestoreId(s.id, "stop")
                        val tenant = resolveWriteTenantId(s.tenantId)
                        setOperationalDocWithOptionalMirror(uid, "route_stops", docId, stopToMap(s.copy(tenantId = tenant), uid), tenant, rawId = s.id)
                        routeStopDao.insertStop(s.copy(syncStatus = SyncStatus.SYNCED))
                    }
                }
            }

            runSyncStep("service_reports", OperationType.WRITE) {
                // Deduplicate same-day local reports before pushing so only 1 canonical report uploads per customer/day
                deduplicateServiceReports(awaitCloud = false)
                val pendingReps = serviceReportDao.getPendingSyncReports()
                val pendingPhotoMap = com.example.util.DailyDispatchCacheManager
                    .getPendingPhotoUploads(context)
                    .associateBy { it.reportId }
                val idsToPush = (pendingReps.map { it.id } + pendingPhotoMap.keys).distinct()
                for (repId in idsToPush) {
                    val r = serviceReportDao.getReportById(repId) ?: run {
                        com.example.util.DailyDispatchCacheManager.markPhotoSynced(context, repId)
                        continue
                    }
                    runSyncItem("service_reports", r.id, OperationType.WRITE) {
                        val docId = safeFirestoreId(r.id, "rep")
                        val tenant = resolveWriteTenantId(r.tenantId)
                        setOperationalDocWithOptionalMirror(uid, "service_reports", docId, reportToMap(r.copy(tenantId = tenant), uid), tenant, rawId = r.id)
                        if (r.syncStatus != SyncStatus.SYNCED) {
                            serviceReportDao.insertReport(r.copy(syncStatus = SyncStatus.SYNCED))
                        }
                        com.example.util.DailyDispatchCacheManager.markPhotoSynced(context, r.id)
                    }
                }
            }

            runSyncStep("invoices", OperationType.WRITE) {
                val pendingInvs = invoiceDao.getPendingSyncInvoices()
                for (inv in pendingInvs) {
                    runSyncItem("invoices", inv.id, OperationType.WRITE) {
                        val docId = safeFirestoreId(inv.id, "inv")
                        val tenant = resolveWriteTenantId(inv.tenantId)
                        setOperationalDocWithOptionalMirror(uid, "invoices", docId, invoiceToMap(inv.copy(tenantId = tenant), uid), tenant, rawId = inv.id)
                        invoiceDao.insertInvoice(inv.copy(syncStatus = SyncStatus.SYNCED))
                    }
                }
            }

            runSyncStep("water_chemistry_readings", OperationType.WRITE) {
                val pendingWater = waterChemistryDao.getPendingSyncReadings()
                val waterColRef = operationalCollectionRef(uid, "water_chemistry_readings")
                for (w in pendingWater) {
                    runSyncItem("water_chemistry_readings", w.id, OperationType.WRITE) {
                        val docId = safeFirestoreId(w.id, "chem")
                        val docRef = waterColRef.document(docId)
                        val safeCustId = safeFirestoreId(w.customerId.ifBlank { "cust_general" }, "cust")
                        val safeName = w.customerName.trim().take(120).ifBlank { "Pool Customer" }
                        val safeGallons = w.poolGallons.coerceIn(0, 500000)
                        val safeType = w.poolType.trim().take(40).ifBlank { "Chlorine" }
                        val safePh = (w.ph.takeIf { it.isFinite() } ?: 7.4).coerceIn(0.0, 14.0)
                        val safeCl = (w.freeChlorine.takeIf { it.isFinite() } ?: 3.0).coerceIn(0.0, 50.0)
                        val safeAlk = w.totalAlkalinity.coerceIn(0, 500)
                        val safeTech = w.technicianName.trim().take(100)
                        val safeNotes = w.notes.trim().take(1000)
                        val safeSummary = w.statusSummary.trim().take(60)
                        val remoteSnap = docRef.get().awaitResult()
                        if (remoteSnap != null && remoteSnap.exists()) {
                            val remoteServerTs = maxOf(
                                remoteSnap.getTimestamp("updatedAt")?.toDate()?.time ?: 0L,
                                remoteSnap.getTimestamp("createdAt")?.toDate()?.time ?: 0L
                            )
                            if (waterReadingMatchesRemote(w, remoteSnap)) {
                                BackupManager.addCloudConfirmedIds(context, uid, "water_chemistry_readings", listOf(w.id, docId))
                                waterChemistryDao.markSyncStatus(
                                    w.id,
                                    SyncStatus.SYNCED,
                                    if (remoteServerTs > 0L) remoteServerTs else w.lastModified
                                )
                                return@runSyncItem
                            }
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
                            ).awaitResult()
                        } else {
                            docRef.set(
                                mapOf<String, Any>(
                                    "userId" to uid,
                                    "customerId" to safeCustId,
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
                            ).awaitResult()
                        }
                        BackupManager.addCloudConfirmedIds(context, uid, "water_chemistry_readings", listOf(w.id, docId))
                        waterChemistryDao.markSyncStatus(w.id, SyncStatus.SYNCED, w.lastModified)
                    }
                }
            }

            runSyncStep("bodies_of_water", OperationType.WRITE) {
                val pendingBodies = bodyOfWaterDao.getPendingSyncBodiesAll()
                for (b in pendingBodies) {
                    runSyncItem("bodies_of_water", b.id, OperationType.WRITE) {
                        val safeId = safeFirestoreId(b.id, "bow")
                        val tenant = resolveWriteTenantId(b.tenantId)
                        setOperationalDocWithOptionalMirror(uid, "bodies_of_water", safeId, bodyOfWaterToMap(b.copy(tenantId = tenant), uid), tenant, rawId = b.id)
                        bodyOfWaterDao.insertBody(b.copy(syncStatus = SyncStatus.SYNCED))
                    }
                }
            }

            runSyncStep("pool_equipment", OperationType.WRITE) {
                val pendingEquip = poolEquipmentDao.getPendingSyncEquipmentAll()
                for (eq in pendingEquip) {
                    runSyncItem("pool_equipment", eq.id, OperationType.WRITE) {
                        val safeId = safeFirestoreId(eq.id, "eq")
                        val tenant = resolveWriteTenantId(eq.tenantId)
                        setOperationalDocWithOptionalMirror(uid, "pool_equipment", safeId, poolEquipmentToMap(eq.copy(tenantId = tenant), uid), tenant, rawId = eq.id)
                        poolEquipmentDao.insertEquipment(eq.copy(syncStatus = SyncStatus.SYNCED))
                    }
                }
            }

            runSyncStep("chemicals (dirty push)", OperationType.WRITE) {
                val dirtyChemIds = BackupManager.getDirtyCloudEntityIds(context, "chemicals")
                for (chemId in dirtyChemIds) {
                    val localChem = chemicalDao.getChemicalById(chemId)
                    if (localChem == null) {
                        BackupManager.clearEntityCloudDirty(context, "chemicals", chemId)
                        continue
                    }
                    val delTs = BackupManager.getDeletedTimestamp(context, "chemicals", localChem.id)
                    if (SyncTimestampPolicy.isDeletedByTombstone(delTs, localChem.lastRestocked)) {
                        BackupManager.clearEntityCloudDirty(context, "chemicals", chemId)
                        continue
                    }
                    runSyncItem("chemicals", localChem.id, OperationType.WRITE) {
                        val safeId = safeFirestoreId(localChem.id, "chem")
                        val tenant = resolveWriteTenantId(localChem.tenantId)
                        setOperationalDocWithOptionalMirror(uid, "chemicals", safeId, chemicalToMap(localChem.copy(tenantId = tenant), uid), tenant, rawId = localChem.id)
                        val afterPush = chemicalDao.getChemicalById(chemId)
                        if (afterPush == null || afterPush.lastRestocked <= localChem.lastRestocked) {
                            BackupManager.clearEntityCloudDirty(context, "chemicals", chemId)
                        }
                    }
                }
            }

            runSyncStep("technicians (dirty push)", OperationType.WRITE) {
                val dirtyTechIds = BackupManager.getDirtyCloudEntityIds(context, "technicians")
                for (techId in dirtyTechIds) {
                    val localTech = technicianDao.getTechnicianById(techId)
                    if (localTech == null) {
                        BackupManager.clearEntityCloudDirty(context, "technicians", techId)
                        continue
                    }
                    val delTs = BackupManager.getDeletedTimestamp(context, "technicians", localTech.id)
                    if (SyncTimestampPolicy.isDeletedByTombstone(delTs, localTech.lastModified)) {
                        BackupManager.clearEntityCloudDirty(context, "technicians", techId)
                        continue
                    }
                    runSyncItem("technicians", localTech.id, OperationType.WRITE) {
                        val safeId = safeFirestoreId(localTech.id, "tech")
                        val tenant = resolveWriteTenantId(localTech.tenantId)
                        setOperationalDocWithOptionalMirror(uid, "technicians", safeId, technicianToMap(localTech.copy(tenantId = tenant), uid), tenant, rawId = localTech.id)
                        val afterPush = technicianDao.getTechnicianById(techId)
                        if (afterPush == null || afterPush.lastModified <= localTech.lastModified) {
                            BackupManager.clearEntityCloudDirty(context, "technicians", techId)
                        }
                    }
                }
            }

            runSyncStep("stripe_config", OperationType.WRITE) {
                val localStripe = stripeConfigDao.getConfigDirect()
                if (localStripe != null && localStripe.syncStatus != SyncStatus.SYNCED) {
                    val tenant = resolveWriteTenantId(localStripe.tenantId)
                    setOperationalDocWithOptionalMirror(uid, "stripe_config", "1", stripeConfigToMap(localStripe.copy(tenantId = tenant), uid), tenant)
                    stripeConfigDao.insertConfig(localStripe.copy(syncStatus = SyncStatus.SYNCED))
                }
            }

            // 2. Fetch and pull down remote records into local Room SQLite (with unified timestamp protection & bidirectional push-back)
            runSyncStep("customers (pull)", OperationType.LIST) {
                val remoteCustSnap = fetchCollectionAuthoritative(operationalCollectionRef(uid, "customers"))
                val fromCache = remoteCustSnap.metadata.isFromCache
                val prevConfirmed = BackupManager.getConfirmedCloudIds(context, uid, "customers")
                val remoteIds = mutableSetOf<String>()
                val remoteTsById = mutableMapOf<String, Long>()
                var anyPushFailure = false
                for (doc in remoteCustSnap.documents) {
                    val id = doc.getString("id") ?: doc.id
                    remoteIds.add(id)
                    remoteIds.add(doc.id)
                    val remoteModified = doc.getLong("lastModified") ?: 0L
                    remoteTsById[id] = remoteModified
                    remoteTsById[doc.id] = remoteModified
                    val delTs = BackupManager.getDeletedTimestamp(context, "customers", id)
                    if (SyncTimestampPolicy.isDeletedByTombstone(delTs, remoteModified)) continue
                    val existing = customerDao.getCustomerById(id)
                    if (!SyncTimestampPolicy.shouldAdoptIncoming(
                            localTs = existing?.lastModified,
                            incomingTs = remoteModified,
                            localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED,
                            fromCache = fromCache
                        )
                    ) {
                        continue
                    }
                    val cust = Customer(
                        id = id,
                        tenantId = doc.getString("tenantId")?.takeIf { it.isNotBlank() } ?: com.example.data.model.TenantConstants.FOUNDING_TENANT_ID,
                        name = doc.getString("name") ?: "",
                        phone = doc.getString("phone") ?: "",
                        email = doc.getString("email") ?: "",
                        address = doc.getString("address") ?: "",
                        latitude = doc.getDouble("latitude") ?: 27.9506,
                        longitude = doc.getDouble("longitude") ?: -82.4572,
                        gateCode = doc.getString("gateCode") ?: "",
                        petWarning = doc.getString("petWarning") ?: "",
                        poolGallons = doc.getLong("poolGallons")?.toInt() ?: 15000,
                        poolType = doc.getString("poolType") ?: "Chlorine",
                        surfaceType = doc.getString("surfaceType") ?: "Plaster",
                        propertyType = doc.getString("propertyType")?.takeIf { it.isNotBlank() } ?: com.example.data.model.PropertyType.RESIDENTIAL.name,
                        commercialFacilityName = doc.getString("commercialFacilityName") ?: "",
                        pumpRoomCode = doc.getString("pumpRoomCode") ?: "",
                        equipmentNotes = doc.getString("equipmentNotes") ?: "",
                        notes = doc.getString("notes") ?: "",
                        monthlyRate = doc.getDouble("monthlyRate") ?: 165.0,
                        serviceDayOfWeek = doc.getString("serviceDayOfWeek") ?: "Monday",
                        stopOrder = doc.getLong("stopOrder")?.toInt() ?: 1,
                        assignedTechnician = doc.getString("assignedTechnician") ?: "Robert Offenbacker",
                        assignedTechnicianId = doc.getString("assignedTechnicianId") ?: "",
                        isActive = doc.getBoolean("isActive") ?: true,
                        syncStatus = SyncStatus.SYNCED,
                        lastModified = SyncTimestampPolicy.effectiveIncomingTimestamp(remoteModified, existing?.lastModified)
                    )
                    customerDao.insertCustomer(cust)
                }
                val localCusts = customerDao.getAllCustomersDirect()
                val remoteWasEmpty = remoteIds.isEmpty()
                for (local in localCusts) {
                    val safeId = safeFirestoreId(local.id, "cust")
                    val delTs = BackupManager.getDeletedTimestamp(context, "customers", local.id)
                    if (SyncTimestampPolicy.isDeletedByTombstone(delTs, local.lastModified)) {
                        customerDao.deleteCustomer(local)
                        BackupManager.removeCloudConfirmedId(context, "customers", local.id, uid)
                        BackupManager.removeCloudConfirmedId(context, "customers", safeId, uid)
                        continue
                    }
                    val remoteTs = remoteTsById[local.id] ?: remoteTsById[safeId]
                    val wasConfirmed = local.id in prevConfirmed || safeId in prevConfirmed
                    val isUneditedSeeded = SyncTimestampPolicy.isSeededOrDefault(local.lastModified) && local.syncStatus == SyncStatus.SYNCED
                    val shouldPushBack = if (remoteTs != null) {
                        SyncTimestampPolicy.shouldPushLocalToRemote(local.lastModified, remoteTs, local.syncStatus != SyncStatus.SYNCED)
                    } else {
                        forcePushMissing ||
                            (!isUneditedSeeded && !wasConfirmed) ||
                            (remoteWasEmpty && isUneditedSeeded && !wasConfirmed) ||
                            local.syncStatus != SyncStatus.SYNCED
                    }
                    if (shouldPushBack) {
                        val pushed = runSyncItem("customers (push-back)", local.id, OperationType.WRITE) {
                            val tenant = resolveWriteTenantId(local.tenantId)
                            setCustomerDocWithLegacySelfHeal(uid, safeId, customerToMap(local.copy(tenantId = tenant), uid), tenant, rawId = local.id)
                            if (local.syncStatus != SyncStatus.SYNCED) {
                                customerDao.insertCustomer(local.copy(syncStatus = SyncStatus.SYNCED))
                            }
                        }
                        if (pushed) {
                            remoteIds.add(local.id)
                            remoteIds.add(safeId)
                        } else {
                            anyPushFailure = true
                        }
                    } else if (!forcePushMissing && !fromCache && (wasConfirmed || (!remoteWasEmpty && isUneditedSeeded)) &&
                        !(remoteWasEmpty && localCusts.size > 1) &&
                        local.syncStatus == SyncStatus.SYNCED && local.id !in remoteIds && safeId !in remoteIds
                    ) {
                        BackupManager.recordDeletion(context, "customers", local.id, queueForCloud = false)
                        customerDao.deleteCustomer(local)
                    }
                }
                if (!fromCache) {
                    if (!anyPushFailure) {
                        BackupManager.replaceCloudConfirmedIds(context, uid, "customers", remoteIds)
                    } else if (remoteIds.isNotEmpty()) {
                        BackupManager.addCloudConfirmedIds(context, uid, "customers", remoteIds)
                    }
                }
            }

            runSyncStep("bodies_of_water (pull)", OperationType.LIST) {
                val remoteBodySnap = fetchCollectionAuthoritative(operationalCollectionRef(uid, "bodies_of_water"))
                val fromCache = remoteBodySnap.metadata.isFromCache
                val prevConfirmed = BackupManager.getConfirmedCloudIds(context, uid, "bodies_of_water")
                val remoteIds = mutableSetOf<String>()
                val remoteTsById = mutableMapOf<String, Long>()
                var anyPushFailure = false
                for (doc in remoteBodySnap.documents) {
                    val parsed = parseBodyOfWaterDoc(doc) ?: continue
                    remoteIds.add(parsed.id)
                    remoteIds.add(doc.id)
                    remoteTsById[parsed.id] = parsed.lastModified
                    remoteTsById[doc.id] = parsed.lastModified
                    val delTs = BackupManager.getDeletedTimestamp(context, "bodies_of_water", parsed.id)
                    if (SyncTimestampPolicy.isDeletedByTombstone(delTs, parsed.lastModified)) continue
                    if (customerDao.getCustomerById(parsed.customerId) == null) continue
                    val existing = bodyOfWaterDao.getBodyById(parsed.id)
                    if (!SyncTimestampPolicy.shouldAdoptIncoming(
                            localTs = existing?.lastModified,
                            incomingTs = parsed.lastModified,
                            localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED,
                            fromCache = fromCache
                        )
                    ) continue
                    bodyOfWaterDao.insertBody(
                        parsed.copy(
                            lastModified = SyncTimestampPolicy.effectiveIncomingTimestamp(parsed.lastModified, existing?.lastModified)
                        )
                    )
                }
                val localBodies = bodyOfWaterDao.getAllBodiesDirect()
                val remoteWasEmpty = remoteIds.isEmpty()
                for (local in localBodies) {
                    val safeId = safeFirestoreId(local.id, "bow")
                    val delTs = BackupManager.getDeletedTimestamp(context, "bodies_of_water", local.id)
                    if (SyncTimestampPolicy.isDeletedByTombstone(delTs, local.lastModified)) {
                        bodyOfWaterDao.deleteBody(local)
                        BackupManager.removeCloudConfirmedId(context, "bodies_of_water", local.id, uid)
                        BackupManager.removeCloudConfirmedId(context, "bodies_of_water", safeId, uid)
                        continue
                    }
                    val remoteTs = remoteTsById[local.id] ?: remoteTsById[safeId]
                    val wasConfirmed = local.id in prevConfirmed || safeId in prevConfirmed
                    val isUneditedSeeded = SyncTimestampPolicy.isSeededOrDefault(local.lastModified) && local.syncStatus == SyncStatus.SYNCED
                    val shouldPushBack = if (remoteTs != null) {
                        SyncTimestampPolicy.shouldPushLocalToRemote(local.lastModified, remoteTs, local.syncStatus != SyncStatus.SYNCED)
                    } else {
                        forcePushMissing ||
                            (!isUneditedSeeded && !wasConfirmed) ||
                            (remoteWasEmpty && isUneditedSeeded && !wasConfirmed) ||
                            local.syncStatus != SyncStatus.SYNCED
                    }
                    if (shouldPushBack) {
                        val pushed = runSyncItem("bodies_of_water (push-back)", local.id, OperationType.WRITE) {
                            val tenant = resolveWriteTenantId(local.tenantId)
                            setOperationalDocWithOptionalMirror(uid, "bodies_of_water", safeId, bodyOfWaterToMap(local.copy(tenantId = tenant), uid), tenant, rawId = local.id)
                            if (local.syncStatus != SyncStatus.SYNCED) {
                                bodyOfWaterDao.insertBody(local.copy(syncStatus = SyncStatus.SYNCED))
                            }
                        }
                        if (pushed) {
                            remoteIds.add(local.id)
                            remoteIds.add(safeId)
                        } else {
                            anyPushFailure = true
                        }
                    } else if (!forcePushMissing && !fromCache && (wasConfirmed || isUneditedSeeded) && !remoteWasEmpty &&
                        local.syncStatus == SyncStatus.SYNCED && local.id !in remoteIds && safeId !in remoteIds
                    ) {
                        BackupManager.recordDeletion(context, "bodies_of_water", local.id, queueForCloud = false)
                        bodyOfWaterDao.deleteBody(local)
                    }
                }
                if (!fromCache) {
                    if (!anyPushFailure) {
                        BackupManager.replaceCloudConfirmedIds(context, uid, "bodies_of_water", remoteIds)
                    } else if (remoteIds.isNotEmpty()) {
                        BackupManager.addCloudConfirmedIds(context, uid, "bodies_of_water", remoteIds)
                    }
                }
            }

            runSyncStep("pool_equipment (pull)", OperationType.LIST) {
                val remoteEqSnap = fetchCollectionAuthoritative(operationalCollectionRef(uid, "pool_equipment"))
                val fromCache = remoteEqSnap.metadata.isFromCache
                val prevConfirmed = BackupManager.getConfirmedCloudIds(context, uid, "pool_equipment")
                val remoteIds = mutableSetOf<String>()
                val remoteTsById = mutableMapOf<String, Long>()
                var anyPushFailure = false
                for (doc in remoteEqSnap.documents) {
                    val parsed = parsePoolEquipmentDoc(doc) ?: continue
                    remoteIds.add(parsed.id)
                    remoteIds.add(doc.id)
                    remoteTsById[parsed.id] = parsed.lastModified
                    remoteTsById[doc.id] = parsed.lastModified
                    val delTs = BackupManager.getDeletedTimestamp(context, "pool_equipment", parsed.id)
                    if (SyncTimestampPolicy.isDeletedByTombstone(delTs, parsed.lastModified)) continue
                    if (customerDao.getCustomerById(parsed.customerId) == null) continue
                    val existing = poolEquipmentDao.getEquipmentById(parsed.id)
                    if (!SyncTimestampPolicy.shouldAdoptIncoming(
                            localTs = existing?.lastModified,
                            incomingTs = parsed.lastModified,
                            localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED,
                            fromCache = fromCache
                        )
                    ) continue
                    poolEquipmentDao.insertEquipment(
                        parsed.copy(
                            lastModified = SyncTimestampPolicy.effectiveIncomingTimestamp(parsed.lastModified, existing?.lastModified)
                        )
                    )
                }
                val localItems = poolEquipmentDao.getAllEquipmentDirect()
                val remoteWasEmpty = remoteIds.isEmpty()
                for (local in localItems) {
                    val safeId = safeFirestoreId(local.id, "eq")
                    val delTs = BackupManager.getDeletedTimestamp(context, "pool_equipment", local.id)
                    if (SyncTimestampPolicy.isDeletedByTombstone(delTs, local.lastModified)) {
                        poolEquipmentDao.deleteEquipment(local)
                        BackupManager.removeCloudConfirmedId(context, "pool_equipment", local.id, uid)
                        BackupManager.removeCloudConfirmedId(context, "pool_equipment", safeId, uid)
                        continue
                    }
                    val remoteTs = remoteTsById[local.id] ?: remoteTsById[safeId]
                    val wasConfirmed = local.id in prevConfirmed || safeId in prevConfirmed
                    val isUneditedSeeded = SyncTimestampPolicy.isSeededOrDefault(local.lastModified) && local.syncStatus == SyncStatus.SYNCED
                    val shouldPushBack = if (remoteTs != null) {
                        SyncTimestampPolicy.shouldPushLocalToRemote(local.lastModified, remoteTs, local.syncStatus != SyncStatus.SYNCED)
                    } else {
                        forcePushMissing ||
                            (!isUneditedSeeded && !wasConfirmed) ||
                            (remoteWasEmpty && isUneditedSeeded && !wasConfirmed) ||
                            local.syncStatus != SyncStatus.SYNCED
                    }
                    if (shouldPushBack) {
                        val pushed = runSyncItem("pool_equipment (push-back)", local.id, OperationType.WRITE) {
                            val tenant = resolveWriteTenantId(local.tenantId)
                            setOperationalDocWithOptionalMirror(uid, "pool_equipment", safeId, poolEquipmentToMap(local.copy(tenantId = tenant), uid), tenant, rawId = local.id)
                            if (local.syncStatus != SyncStatus.SYNCED) {
                                poolEquipmentDao.insertEquipment(local.copy(syncStatus = SyncStatus.SYNCED))
                            }
                        }
                        if (pushed) {
                            remoteIds.add(local.id)
                            remoteIds.add(safeId)
                        } else {
                            anyPushFailure = true
                        }
                    } else if (!forcePushMissing && !fromCache && (wasConfirmed || isUneditedSeeded) && !remoteWasEmpty &&
                        local.syncStatus == SyncStatus.SYNCED && local.id !in remoteIds && safeId !in remoteIds
                    ) {
                        BackupManager.recordDeletion(context, "pool_equipment", local.id, queueForCloud = false)
                        poolEquipmentDao.deleteEquipment(local)
                    }
                }
                if (!fromCache) {
                    if (!anyPushFailure) {
                        BackupManager.replaceCloudConfirmedIds(context, uid, "pool_equipment", remoteIds)
                    } else if (remoteIds.isNotEmpty()) {
                        BackupManager.addCloudConfirmedIds(context, uid, "pool_equipment", remoteIds)
                    }
                }
            }

            runSyncStep("route_stops (pull)", OperationType.LIST) {
                val routeStopCol = operationalCollectionRef(uid, "route_stops")
                val remoteStopSnap = fetchCollectionAuthoritative(routeStopCol)
                applyRemoteRouteStopSnapshotDocs(
                    docs = remoteStopSnap.documents,
                    uid = uid,
                    fromCache = remoteStopSnap.metadata.isFromCache,
                    isAuthoritativeSnapshot = !remoteStopSnap.metadata.isFromCache,
                    hasExplicitRemoved = false,
                    pushTargetCollection = routeStopCol,
                    allowDeleteMissingWhenRemoteEmpty = false,
                    forcePushMissing = forcePushMissing
                )
            }

            runSyncStep("service_reports (pull)", OperationType.LIST) {
                val remoteRepSnap = fetchCollectionAuthoritative(operationalCollectionRef(uid, "service_reports"))
                val fromCache = remoteRepSnap.metadata.isFromCache
                val prevConfirmed = BackupManager.getConfirmedCloudIds(context, uid, "service_reports")
                val remoteIds = mutableSetOf<String>()
                val remoteTsById = mutableMapOf<String, Long>()
                var anyPushFailure = false
                for (doc in remoteRepSnap.documents) {
                    val id = doc.getString("id") ?: doc.id
                    remoteIds.add(id)
                    remoteIds.add(doc.id)
                    val remoteModified = doc.getLong("lastModified") ?: 0L
                    remoteTsById[id] = remoteModified
                    remoteTsById[doc.id] = remoteModified
                    val delTs = BackupManager.getDeletedTimestamp(context, "service_reports", id)
                    if (SyncTimestampPolicy.isDeletedByTombstone(delTs, remoteModified)) continue
                    val existing = serviceReportDao.getReportById(id)
                    if (!SyncTimestampPolicy.shouldAdoptIncoming(
                            localTs = existing?.lastModified,
                            incomingTs = remoteModified,
                            localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED,
                            fromCache = fromCache
                        )
                    ) {
                        continue
                    }
                    val rep = ServiceReport(
                        id = id,
                        tenantId = doc.getString("tenantId")?.takeIf { it.isNotBlank() } ?: com.example.data.model.TenantConstants.FOUNDING_TENANT_ID,
                        customerId = doc.getString("customerId") ?: "",
                        customerName = doc.getString("customerName") ?: "",
                        address = doc.getString("address") ?: "",
                        serviceTimestamp = doc.getLong("serviceTimestamp") ?: System.currentTimeMillis(),
                        technicianName = doc.getString("technicianName") ?: "Lead Technician",
                        freeChlorine = doc.getDouble("freeChlorine") ?: 3.0,
                        totalChlorine = doc.getDouble("totalChlorine") ?: 3.0,
                        pH = doc.getDouble("pH") ?: 7.4,
                        totalAlkalinity = doc.getLong("totalAlkalinity")?.toInt() ?: 100,
                        calciumHardness = doc.getLong("calciumHardness")?.toInt() ?: 250,
                        cyanuricAcid = doc.getLong("cyanuricAcid")?.toInt() ?: 40,
                        saltPpm = doc.getLong("saltPpm")?.toInt() ?: 3000,
                        waterTempF = doc.getLong("waterTempF")?.toInt() ?: 78,
                        waterClarity = doc.getString("waterClarity") ?: "Crystal Clear",
                        liquidChlorineOz = doc.getDouble("liquidChlorineOz") ?: 0.0,
                        muriaticAcidOz = doc.getDouble("muriaticAcidOz") ?: 0.0,
                        trichlorTabsCount = doc.getLong("trichlorTabsCount")?.toInt() ?: 0,
                        shockLbs = doc.getDouble("shockLbs") ?: 0.0,
                        bakingSodaLbs = doc.getDouble("bakingSodaLbs") ?: 0.0,
                        saltLbs = doc.getDouble("saltLbs") ?: 0.0,
                        algaecideOz = doc.getDouble("algaecideOz") ?: 0.0,
                        skimmerBasketsEmptied = doc.getBoolean("skimmerBasketsEmptied") ?: true,
                        pumpBasketEmptied = doc.getBoolean("pumpBasketEmptied") ?: true,
                        surfaceSkimmed = doc.getBoolean("surfaceSkimmed") ?: true,
                        wallsBrushed = doc.getBoolean("wallsBrushed") ?: true,
                        vacuumedOrRoboticChecked = doc.getBoolean("vacuumedOrRoboticChecked") ?: true,
                        filterBackwashed = doc.getBoolean("filterBackwashed") ?: false,
                        filterPressurePsi = doc.getLong("filterPressurePsi")?.toInt() ?: 14,
                        flowRateGpm = doc.getDouble("flowRateGpm") ?: 0.0,
                        bodyOfWaterId = doc.getString("bodyOfWaterId") ?: "",
                        bodyOfWaterName = doc.getString("bodyOfWaterName") ?: "",
                        equipmentInspected = doc.getBoolean("equipmentInspected") ?: true,
                        gateLockedOnDeparture = doc.getBoolean("gateLockedOnDeparture") ?: true,
                        technicianNotes = doc.getString("technicianNotes") ?: "",
                        photoProofLabel = doc.getString("photoProofLabel") ?: "Water clear & gate secured",
                        photoUri = resolveIncomingReportPhotoUri(doc, id, existing?.photoUri),
                        sentToCustomerTimestamp = doc.getLong("sentToCustomerTimestamp")?.takeIf { it > 0 },
                        serviceDurationMinutes = doc.getLong("serviceDurationMinutes")?.toInt()?.coerceIn(0, 600) ?: 0,
                        syncStatus = SyncStatus.SYNCED,
                        lastModified = SyncTimestampPolicy.effectiveIncomingTimestamp(remoteModified, existing?.lastModified)
                    )
                    serviceReportDao.insertReport(rep)
                    ensureRouteStopCheckedOffForReport(rep)
                }
                val localReps = serviceReportDao.getAllReportsDirect()
                val remoteWasEmpty = remoteIds.isEmpty()
                for (local in localReps) {
                    val safeId = safeFirestoreId(local.id, "rep")
                    val delTs = BackupManager.getDeletedTimestamp(context, "service_reports", local.id)
                    if (SyncTimestampPolicy.isDeletedByTombstone(delTs, local.lastModified)) {
                        serviceReportDao.deleteReport(local)
                        BackupManager.removeCloudConfirmedId(context, "service_reports", local.id, uid)
                        BackupManager.removeCloudConfirmedId(context, "service_reports", safeId, uid)
                        continue
                    }
                    val remoteTs = remoteTsById[local.id] ?: remoteTsById[safeId]
                    val wasConfirmed = local.id in prevConfirmed || safeId in prevConfirmed
                    val isUneditedSeeded = SyncTimestampPolicy.isSeededOrDefault(local.lastModified) && local.syncStatus == SyncStatus.SYNCED
                    val shouldPushBack = if (remoteTs != null) {
                        SyncTimestampPolicy.shouldPushLocalToRemote(local.lastModified, remoteTs, local.syncStatus != SyncStatus.SYNCED)
                    } else {
                        forcePushMissing ||
                            (!isUneditedSeeded && !wasConfirmed) ||
                            (remoteWasEmpty && isUneditedSeeded && !wasConfirmed) ||
                            local.syncStatus != SyncStatus.SYNCED
                    }
                    if (shouldPushBack) {
                        val pushed = runSyncItem("service_reports (push-back)", local.id, OperationType.WRITE) {
                            val tenant = resolveWriteTenantId(local.tenantId)
                            setOperationalDocWithOptionalMirror(uid, "service_reports", safeId, reportToMap(local.copy(tenantId = tenant), uid), tenant, rawId = local.id)
                            if (local.syncStatus != SyncStatus.SYNCED) {
                                serviceReportDao.insertReport(local.copy(syncStatus = SyncStatus.SYNCED))
                            }
                            com.example.util.DailyDispatchCacheManager.markPhotoSynced(context, local.id)
                        }
                        if (pushed) {
                            remoteIds.add(local.id)
                            remoteIds.add(safeId)
                        } else {
                            anyPushFailure = true
                        }
                    } else if (!forcePushMissing && !fromCache && (wasConfirmed || (!remoteWasEmpty && isUneditedSeeded)) &&
                        !(remoteWasEmpty && localReps.size > 1) &&
                        local.syncStatus == SyncStatus.SYNCED && local.id !in remoteIds && safeId !in remoteIds
                    ) {
                        BackupManager.recordDeletion(context, "service_reports", local.id, queueForCloud = false)
                        serviceReportDao.deleteReport(local)
                    }
                }
                if (!fromCache) {
                    if (!anyPushFailure) {
                        BackupManager.replaceCloudConfirmedIds(context, uid, "service_reports", remoteIds)
                    } else if (remoteIds.isNotEmpty()) {
                        BackupManager.addCloudConfirmedIds(context, uid, "service_reports", remoteIds)
                    }
                }
                deduplicateServiceReports(awaitCloud = true)
            }

            runSyncStep("invoices (pull)", OperationType.LIST) {
                val remoteInvSnap = fetchCollectionAuthoritative(operationalCollectionRef(uid, "invoices"))
                val fromCache = remoteInvSnap.metadata.isFromCache
                if (!fromCache) {
                    lastObservedCloudInvoicesCount = remoteInvSnap.size()
                    lastObservedCloudInvoicesAtMs = System.currentTimeMillis()
                }
                val prevConfirmed = BackupManager.getConfirmedCloudIds(context, uid, "invoices")
                val remoteById = mutableMapOf<String, Invoice>()
                val remoteIds = mutableSetOf<String>()
                var anyPushFailure = false
                var suppressedInvCount = 0
                for (doc in remoteInvSnap.documents) {
                    val inv = parseInvoiceDoc(doc)
                    remoteIds.add(inv.id)
                    remoteIds.add(doc.id)
                    remoteById[inv.id] = inv
                    remoteById[doc.id] = inv
                    val delTs = BackupManager.getDeletedTimestamp(context, "invoices", inv.id)
                    if (SyncTimestampPolicy.isDeletedByTombstone(delTs, inv.lastModified)) {
                        suppressedInvCount++
                        continue
                    }
                    val existing = invoiceDao.getInvoiceById(inv.id)
                    if (!shouldApplyRemoteInvoice(existing, inv, fromCache = fromCache)) {
                        continue
                    }
                    invoiceDao.insertInvoice(
                        inv.copy(
                            lastModified = SyncTimestampPolicy.effectiveIncomingTimestamp(inv.lastModified, existing?.lastModified)
                        )
                    )
                }

                val localInvs = invoiceDao.getAllInvoicesDirect()
                val remoteWasEmpty = remoteIds.isEmpty()
                for (local in localInvs) {
                    val safeId = safeFirestoreId(local.id, "inv")
                    val delTs = BackupManager.getDeletedTimestamp(context, "invoices", local.id)
                    if (SyncTimestampPolicy.isDeletedByTombstone(delTs, local.lastModified)) {
                        invoiceDao.deleteInvoice(local)
                        BackupManager.removeCloudConfirmedId(context, "invoices", local.id, uid)
                        BackupManager.removeCloudConfirmedId(context, "invoices", safeId, uid)
                        continue
                    }
                    val remoteInv = remoteById[local.id] ?: remoteById[safeId]
                    val wasConfirmed = local.id in prevConfirmed || safeId in prevConfirmed
                    val isUneditedSeeded = SyncTimestampPolicy.isSeededOrDefault(local.lastModified) && local.syncStatus == SyncStatus.SYNCED
                    val shouldPushLocal = if (remoteInv != null) {
                        SyncTimestampPolicy.shouldPushLocalToRemote(
                            localTs = local.lastModified,
                            remoteTs = remoteInv.lastModified,
                            localUnsynced = local.syncStatus != SyncStatus.SYNCED
                        ) || (
                            !SyncTimestampPolicy.isSeededOrDefault(local.lastModified) &&
                                local.status.equals("PAID", ignoreCase = true) &&
                                !remoteInv.status.equals("PAID", ignoreCase = true) &&
                                local.lastModified >= remoteInv.lastModified
                            )
                    } else {
                        forcePushMissing ||
                            (!isUneditedSeeded && !wasConfirmed) ||
                            (remoteWasEmpty && isUneditedSeeded && !wasConfirmed) ||
                            local.syncStatus != SyncStatus.SYNCED
                    }
                    if (shouldPushLocal) {
                        val pushed = runSyncItem("invoices (push-back)", local.id, OperationType.WRITE) {
                            val tenant = resolveWriteTenantId(local.tenantId)
                            setOperationalDocWithOptionalMirror(uid, "invoices", safeId, invoiceToMap(local.copy(tenantId = tenant), uid), tenant, rawId = local.id)
                            if (local.syncStatus != SyncStatus.SYNCED) {
                                invoiceDao.insertInvoice(local.copy(syncStatus = SyncStatus.SYNCED))
                            }
                        }
                        if (pushed) {
                            remoteIds.add(local.id)
                            remoteIds.add(safeId)
                        } else {
                            anyPushFailure = true
                        }
                    } else if (!forcePushMissing && !fromCache && (wasConfirmed || (!remoteWasEmpty && isUneditedSeeded)) &&
                        !(remoteWasEmpty && localInvs.size > 1) &&
                        local.syncStatus == SyncStatus.SYNCED && local.id !in remoteIds && safeId !in remoteIds
                    ) {
                        BackupManager.recordDeletion(context, "invoices", local.id, queueForCloud = false)
                        invoiceDao.deleteInvoice(local)
                    }
                }
                if (!fromCache) {
                    if (!anyPushFailure) {
                        BackupManager.replaceCloudConfirmedIds(context, uid, "invoices", remoteIds)
                    } else if (remoteIds.isNotEmpty()) {
                        BackupManager.addCloudConfirmedIds(context, uid, "invoices", remoteIds)
                    }
                    lastObservedCloudInvoicesCount = remoteInvSnap.size()
                    lastObservedCloudInvoicesAtMs = System.currentTimeMillis()
                    lastSuppressedCloudInvoicesCount = suppressedInvCount
                }
                deduplicateDuplicateInvoices(awaitCloud = true)
            }

            runSyncStep("chemicals", OperationType.WRITE) {
                val remoteChemSnap = fetchCollectionAuthoritative(operationalCollectionRef(uid, "chemicals"))
                val fromCache = remoteChemSnap.metadata.isFromCache
                if (!fromCache) {
                    lastObservedCloudChemicalsCount = remoteChemSnap.size()
                }
                val prevConfirmed = BackupManager.getConfirmedCloudIds(context, uid, "chemicals")
                val remoteChemMap = remoteChemSnap.documents.associateBy { it.getString("id") ?: it.id }
                val remoteIds = mutableSetOf<String>()
                var anyPushFailure = false
                var suppressedChemCount = 0
                for (doc in remoteChemSnap.documents) {
                    val id = doc.getString("id") ?: doc.id
                    remoteIds.add(id)
                    remoteIds.add(doc.id)
                    val remoteModified = maxOf(doc.getLong("lastRestocked") ?: 0L, doc.getLong("lastModified") ?: 0L)
                    if (SyncTimestampPolicy.isDeletedByTombstone(BackupManager.getDeletedTimestamp(context, "chemicals", id), remoteModified)) {
                        suppressedChemCount++
                        continue
                    }
                    val existing = chemicalDao.getChemicalById(id)
                    val isDirty = BackupManager.isEntityCloudDirty(context, "chemicals", id)
                    if (!SyncTimestampPolicy.shouldAdoptIncoming(
                            localTs = existing?.lastRestocked,
                            incomingTs = remoteModified,
                            localUnsynced = isDirty,
                            fromCache = fromCache
                        )
                    ) {
                        continue
                    }
                    BackupManager.clearEntityCloudDirty(context, "chemicals", id)
                    val chem = ChemicalEntity(
                        id = id,
                        tenantId = doc.getString("tenantId")?.takeIf { it.isNotBlank() } ?: com.example.data.model.TenantConstants.FOUNDING_TENANT_ID,
                        name = doc.getString("name") ?: "Chemical",
                        category = doc.getString("category") ?: "General",
                        quantity = doc.getDouble("quantity") ?: 0.0,
                        unit = doc.getString("unit") ?: "Gallons",
                        reorderThreshold = doc.getDouble("reorderThreshold") ?: 2.0,
                        location = doc.getString("location") ?: "Truck #1",
                        unitCost = (doc.getDouble("unitCost") ?: existing?.unitCost ?: 0.0).coerceAtLeast(0.0),
                        lastRestocked = SyncTimestampPolicy.effectiveIncomingTimestamp(remoteModified, existing?.lastRestocked)
                    )
                    chemicalDao.insertChemical(chem)
                }
                val remoteWasEmpty = remoteIds.isEmpty()
                for (localChem in chemicalDao.getAllChemicalsList()) {
                    val safeId = safeFirestoreId(localChem.id, "chem")
                    val delTs = BackupManager.getDeletedTimestamp(context, "chemicals", localChem.id)
                    if (SyncTimestampPolicy.isDeletedByTombstone(delTs, localChem.lastRestocked)) {
                        chemicalDao.deleteChemical(localChem)
                        BackupManager.clearEntityCloudDirty(context, "chemicals", localChem.id)
                        BackupManager.removeCloudConfirmedId(context, "chemicals", localChem.id, uid)
                        BackupManager.removeCloudConfirmedId(context, "chemicals", safeId, uid)
                        continue
                    }
                    val isDirty = BackupManager.isEntityCloudDirty(context, "chemicals", localChem.id)
                    val remoteDoc = remoteChemMap[localChem.id] ?: remoteChemSnap.documents.find { it.id == safeId }
                    val remoteRestocked = remoteDoc?.let {
                        maxOf(it.getLong("lastRestocked") ?: 0L, it.getLong("lastModified") ?: 0L)
                    }
                    val wasConfirmed = localChem.id in prevConfirmed || safeId in prevConfirmed
                    val shouldPush = if (remoteDoc == null) {
                        forcePushMissing || !wasConfirmed || isDirty || remoteWasEmpty || !SyncTimestampPolicy.isSeededOrDefault(localChem.lastRestocked)
                    } else {
                        SyncTimestampPolicy.shouldPushLocalToRemote(
                            localTs = localChem.lastRestocked,
                            remoteTs = remoteRestocked,
                            localUnsynced = isDirty
                        )
                    }
                    if (shouldPush) {
                        val pushed = runSyncItem("chemicals (push-back)", localChem.id, OperationType.WRITE) {
                            val tenant = resolveWriteTenantId(localChem.tenantId)
                            setOperationalDocWithOptionalMirror(uid, "chemicals", safeId, chemicalToMap(localChem.copy(tenantId = tenant), uid), tenant, rawId = localChem.id)
                            BackupManager.clearEntityCloudDirty(context, "chemicals", localChem.id)
                        }
                        if (pushed) {
                            remoteIds.add(localChem.id)
                            remoteIds.add(safeId)
                        } else {
                            anyPushFailure = true
                        }
                    } else if (!forcePushMissing && !fromCache && wasConfirmed && !remoteWasEmpty &&
                        !isDirty && localChem.id !in remoteIds && safeId !in remoteIds
                    ) {
                        BackupManager.recordDeletion(context, "chemicals", localChem.id, queueForCloud = false)
                        chemicalDao.deleteChemical(localChem)
                    }
                }
                if (!fromCache) {
                    lastSuppressedCloudChemicalsCount = suppressedChemCount
                    if (!anyPushFailure) {
                        BackupManager.replaceCloudConfirmedIds(context, uid, "chemicals", remoteIds)
                    } else if (remoteIds.isNotEmpty()) {
                        BackupManager.addCloudConfirmedIds(context, uid, "chemicals", remoteIds)
                    }
                }
            }

            runSyncStep("technicians", OperationType.WRITE) {
                val remoteTechSnap = fetchCollectionAuthoritative(operationalCollectionRef(uid, "technicians"))
                val fromCache = remoteTechSnap.metadata.isFromCache
                val prevConfirmed = BackupManager.getConfirmedCloudIds(context, uid, "technicians")
                val remoteTechMap = mutableMapOf<String, Technician>()
                val remoteIds = mutableSetOf<String>()
                var anyPushFailure = false
                for (doc in remoteTechSnap.documents) {
                    val tech = parseTechnicianDoc(doc)
                    remoteIds.add(tech.id)
                    remoteIds.add(doc.id)
                    val delTs = BackupManager.getDeletedTimestamp(context, "technicians", tech.id)
                    if (SyncTimestampPolicy.isDeletedByTombstone(delTs, tech.lastModified)) continue
                    remoteTechMap[tech.id] = tech
                    remoteTechMap[doc.id] = tech
                    val existing = technicianDao.getTechnicianById(tech.id)
                    val isDirty = BackupManager.isEntityCloudDirty(context, "technicians", tech.id)
                    if (!SyncTimestampPolicy.shouldAdoptIncoming(
                            localTs = existing?.lastModified,
                            incomingTs = tech.lastModified,
                            localUnsynced = isDirty,
                            fromCache = fromCache
                        )
                    ) {
                        continue
                    }
                    BackupManager.clearEntityCloudDirty(context, "technicians", tech.id)
                    val effectiveMod = SyncTimestampPolicy.effectiveIncomingTimestamp(tech.lastModified, existing?.lastModified)
                    val mergedTech = if (existing != null && SyncTimestampPolicy.isSeededOrDefault(tech.lastModified)) {
                        tech.copy(
                            homeAddress = tech.homeAddress.ifBlank { existing.homeAddress },
                            startLat = tech.startLat ?: existing.startLat,
                            startLon = tech.startLon ?: existing.startLon,
                            lastModified = effectiveMod
                        )
                    } else {
                        tech.copy(lastModified = effectiveMod)
                    }
                    technicianDao.insertTechnician(mergedTech)
                }
                val remoteWasEmpty = remoteIds.isEmpty()
                for (t in technicianDao.getAllTechniciansDirect()) {
                    val safeId = safeFirestoreId(t.id, "tech")
                    val remoteTech = remoteTechMap[t.id] ?: remoteTechMap[safeId]
                    val delTs = BackupManager.getDeletedTimestamp(context, "technicians", t.id)
                    if (SyncTimestampPolicy.isDeletedByTombstone(delTs, t.lastModified)) {
                        technicianDao.deleteTechnician(t)
                        BackupManager.clearEntityCloudDirty(context, "technicians", t.id)
                        BackupManager.removeCloudConfirmedId(context, "technicians", t.id, uid)
                        BackupManager.removeCloudConfirmedId(context, "technicians", safeId, uid)
                        continue
                    }
                    val isDirty = BackupManager.isEntityCloudDirty(context, "technicians", t.id)
                    val wasConfirmed = t.id in prevConfirmed || safeId in prevConfirmed
                    val shouldPushLocal = if (remoteTech == null) {
                        forcePushMissing || !wasConfirmed || isDirty || remoteWasEmpty || !SyncTimestampPolicy.isSeededOrDefault(t.lastModified)
                    } else {
                        SyncTimestampPolicy.shouldPushLocalToRemote(
                            localTs = t.lastModified,
                            remoteTs = remoteTech.lastModified,
                            localUnsynced = isDirty
                        )
                    }
                    if (shouldPushLocal) {
                        val pushed = runSyncItem("technicians (push-back)", t.id, OperationType.WRITE) {
                            val tenant = resolveWriteTenantId(t.tenantId)
                            setOperationalDocWithOptionalMirror(uid, "technicians", safeId, technicianToMap(t.copy(tenantId = tenant), uid), tenant, rawId = t.id)
                            BackupManager.clearEntityCloudDirty(context, "technicians", t.id)
                        }
                        if (pushed) {
                            remoteIds.add(t.id)
                            remoteIds.add(safeId)
                        } else {
                            anyPushFailure = true
                        }
                    } else if (!forcePushMissing && !fromCache && wasConfirmed && !remoteWasEmpty &&
                        !isDirty && t.id !in remoteIds && safeId !in remoteIds
                    ) {
                        BackupManager.recordDeletion(context, "technicians", t.id, queueForCloud = false)
                        technicianDao.deleteTechnician(t)
                    }
                }
                if (!fromCache) {
                    if (!anyPushFailure) {
                        BackupManager.replaceCloudConfirmedIds(context, uid, "technicians", remoteIds)
                    } else if (remoteIds.isNotEmpty()) {
                        BackupManager.addCloudConfirmedIds(context, uid, "technicians", remoteIds)
                    }
                }
            }

            runSyncStep("stripe_config (pull)", OperationType.GET) {
                val remoteStripeDoc = operationalCollectionRef(uid, "stripe_config").document("1").get().awaitResult()
                val curStripe = stripeConfigDao.getConfigDirect()
                if (remoteStripeDoc != null && remoteStripeDoc.exists()) {
                    val remoteConfig = parseStripeConfigDoc(remoteStripeDoc)
                    val fromCache = remoteStripeDoc.metadata.isFromCache
                    val shouldPullRemote = SyncTimestampPolicy.shouldAdoptIncoming(
                        localTs = curStripe?.lastModified,
                        incomingTs = remoteConfig.lastModified,
                        localUnsynced = curStripe != null && curStripe.syncStatus != SyncStatus.SYNCED,
                        fromCache = fromCache
                    )
                    if (shouldPullRemote) {
                        stripeConfigDao.insertConfig(
                            remoteConfig.copy(
                                secretKey = remoteConfig.secretKey.ifBlank { curStripe?.secretKey.orEmpty() },
                                lastModified = SyncTimestampPolicy.effectiveIncomingTimestamp(
                                    remoteConfig.lastModified,
                                    curStripe?.lastModified
                                )
                            )
                        )
                    } else if (curStripe != null && (
                            isPostUpdateBillingSync ||
                                SyncTimestampPolicy.shouldPushLocalToRemote(
                                    localTs = curStripe.lastModified,
                                    remoteTs = remoteConfig.lastModified,
                                    localUnsynced = curStripe.syncStatus != SyncStatus.SYNCED
                                )
                            )
                    ) {
                        val tenant = resolveWriteTenantId(curStripe.tenantId)
                        setOperationalDocWithOptionalMirror(uid, "stripe_config", "1", stripeConfigToMap(curStripe.copy(tenantId = tenant), uid), tenant)
                        if (curStripe.syncStatus != SyncStatus.SYNCED) {
                            stripeConfigDao.insertConfig(curStripe.copy(syncStatus = SyncStatus.SYNCED))
                        }
                    }
                } else if (curStripe != null && (
                        forcePushMissing ||
                            curStripe.syncStatus != SyncStatus.SYNCED ||
                            !SyncTimestampPolicy.isSeededOrDefault(curStripe.lastModified) ||
                            isPostUpdateBillingSync
                        )
                ) {
                    val tenant = resolveWriteTenantId(curStripe.tenantId)
                    setOperationalDocWithOptionalMirror(uid, "stripe_config", "1", stripeConfigToMap(curStripe.copy(tenantId = tenant), uid), tenant)
                    if (curStripe.syncStatus != SyncStatus.SYNCED) {
                        stripeConfigDao.insertConfig(curStripe.copy(syncStatus = SyncStatus.SYNCED))
                    }
                }
            }

            runSyncStep("work_orders", OperationType.WRITE) {
                val desktopDocRef = userDocRef.collection("backups").document("desktop_state")
                val remoteDesktopSnap = desktopDocRef.get().awaitResult()
                val localUpdatedAt = prefs.getLong("desktop_work_orders_updated_at", 0L)
                val remoteUpdatedAt = remoteDesktopSnap?.getLong("updatedAtMillis") ?: 0L
                val localWorkOrdersStr = prefs.getString("desktop_work_orders", null)
                val remoteJson = remoteDesktopSnap?.getString("workOrdersJson")
                val remoteDeletedWoIds = remoteDesktopSnap?.takeIf { it.exists() }?.let { snap ->
                    (snap.get("deletedWorkOrderIds") as? List<*>)
                        ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                }.orEmpty()
                ingestRemoteWorkOrderTombstones(
                    remoteDeletedIds = remoteDeletedWoIds,
                    remoteUpdatedAt = remoteUpdatedAt,
                    localOrders = WorkOrderJsonCodec.fromJsonArrayString(localWorkOrdersStr)
                )
                val mergedList = mergeWorkOrdersJsonById(localWorkOrdersStr, remoteJson)
                val mergedJson = WorkOrderJsonCodec.toJsonArrayString(mergedList)
                val safeCloudWorkOrdersJson = com.example.util.DatabaseScalingHelper
                    .sanitizeWorkOrdersJsonForCloud(mergedJson)
                val canonicalRemoteWorkOrdersJson = canonicalizeWorkOrdersJsonForCloudCompare(remoteJson)
                val localDeletedWoIds = BackupManager.getRecentDeletedIds(context, "work_orders", 200)
                val deletedIdsDiffer = localDeletedWoIds.toSet() != remoteDeletedWoIds.toSet()
                val adoptedUpdatedAt = maxOf(localUpdatedAt, remoteUpdatedAt)
                val shouldPushCloud = prefs.getBoolean(KEY_WORK_ORDERS_CLOUD_DIRTY, false) ||
                    deletedIdsDiffer ||
                    remoteDesktopSnap == null ||
                    !remoteDesktopSnap.exists() ||
                    remoteJson.isNullOrBlank() ||
                    safeCloudWorkOrdersJson != canonicalRemoteWorkOrdersJson
                val effectiveUpdatedAt = if (shouldPushCloud) {
                    maxOf(adoptedUpdatedAt, System.currentTimeMillis())
                } else {
                    adoptedUpdatedAt
                }

                if (mergedJson != (localWorkOrdersStr ?: "[]") || _workOrders.value != mergedList) {
                    prefs.edit()
                        .putString("desktop_work_orders", mergedJson)
                        .putLong("desktop_work_orders_updated_at", effectiveUpdatedAt)
                        .commit()
                    _workOrders.value = mergedList
                }
                if (shouldPushCloud) {
                    desktopDocRef.set(
                        mapOf(
                            "workOrdersJson" to safeCloudWorkOrdersJson,
                            "deletedWorkOrderIds" to localDeletedWoIds,
                            "updatedAtMillis" to effectiveUpdatedAt,
                            "userId" to uid
                        ),
                        SetOptions.merge()
                    ).awaitResult()
                }
                prefs.edit().putBoolean(KEY_WORK_ORDERS_CLOUD_DIRTY, false).commit()
                _workOrdersSyncState.value = buildWorkOrdersSyncState(
                    orders = mergedList,
                    source = WorkOrdersSyncSource.LOCAL_AND_CLOUD,
                    lastSyncedAtMillis = maxOf(effectiveUpdatedAt, System.currentTimeMillis()),
                    isSyncing = false,
                    lastError = null
                )
            }

            runSyncStep("route_notes", OperationType.WRITE) {
                val desktopDocRef = userDocRef.collection("backups").document("desktop_state")
                val remoteDesktopSnap = desktopDocRef.get().awaitResult()
                val localUpdatedAt = prefs.getLong("desktop_route_notes_updated_at", 0L)
                val remoteUpdatedAt = remoteDesktopSnap?.getLong("routeNotesUpdatedAt")
                    ?: remoteDesktopSnap?.getLong("updatedAtMillis") ?: 0L
                val localNotesStr = prefs.getString("desktop_route_notes", null)
                val remoteNotesJson = remoteDesktopSnap?.getString("routeNotesJson")
                val mergedNotesList = mergeRouteNotesJsonById(localNotesStr, remoteNotesJson)
                val mergedNotesJson = com.example.data.model.RouteStatusNoteJsonCodec.toJsonArrayString(mergedNotesList)
                val canonicalRemoteNotesJson = canonicalizeRouteNotesJsonForCloudCompare(remoteNotesJson)
                val adoptedUpdatedAt = maxOf(localUpdatedAt, remoteUpdatedAt)
                val shouldPushCloud = prefs.getBoolean(KEY_ROUTE_NOTES_CLOUD_DIRTY, false) ||
                    remoteDesktopSnap == null ||
                    !remoteDesktopSnap.exists() ||
                    remoteNotesJson.isNullOrBlank() ||
                    mergedNotesJson != canonicalRemoteNotesJson
                val effectiveUpdatedAt = if (shouldPushCloud) {
                    maxOf(adoptedUpdatedAt, System.currentTimeMillis())
                } else {
                    adoptedUpdatedAt
                }

                if (mergedNotesJson != (localNotesStr ?: "[]") || _routeNotes.value != mergedNotesList) {
                    prefs.edit()
                        .putString("desktop_route_notes", mergedNotesJson)
                        .putLong("desktop_route_notes_updated_at", effectiveUpdatedAt)
                        .commit()
                    _routeNotes.value = mergedNotesList
                }
                if (shouldPushCloud) {
                    desktopDocRef.set(
                        mapOf(
                            "routeNotesJson" to mergedNotesJson,
                            "routeNotesUpdatedAt" to effectiveUpdatedAt,
                            "updatedAtMillis" to effectiveUpdatedAt,
                            "userId" to uid
                        ),
                        SetOptions.merge()
                    ).awaitResult()
                }
                prefs.edit().putBoolean(KEY_ROUTE_NOTES_CLOUD_DIRTY, false).commit()
            }

            runSyncStep("water_chemistry_readings (pull)", OperationType.LIST) {
                val waterColRef = operationalCollectionRef(uid, "water_chemistry_readings")
                val remoteWaterSnap = fetchCollectionAuthoritative(waterColRef)
                val fromCache = remoteWaterSnap.metadata.isFromCache
                val prevConfirmed = BackupManager.getConfirmedCloudIds(context, uid, "water_chemistry_readings")
                val remoteTsById = mutableMapOf<String, Long>()
                val remoteDocById = mutableMapOf<String, DocumentSnapshot>()
                val remoteIds = mutableSetOf<String>()
                var anyPushFailure = false
                for (doc in remoteWaterSnap.documents) {
                    val reading = doc.toObject(
                        com.example.data.model.WaterChemistryReading::class.java,
                        com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: continue
                    val docId = doc.id
                    remoteIds.add(docId)
                    remoteDocById[docId] = doc
                    val ts = maxOf(
                        doc.getLong("lastModified") ?: 0L,
                        doc.getLong("updatedAtMillis") ?: 0L,
                        reading.updatedAt?.toDate()?.time ?: 0L,
                        reading.createdAt?.toDate()?.time ?: 0L
                    )
                    remoteTsById[docId] = ts
                    if (SyncTimestampPolicy.isDeletedByTombstone(
                            BackupManager.getDeletedTimestamp(context, "water_chemistry_readings", docId),
                            ts
                        )
                    ) continue
                    val existing = waterChemistryDao.getReadingById(docId)
                    if (existing != null && waterReadingMatchesRemote(existing, doc)) {
                        if (existing.syncStatus != SyncStatus.SYNCED || (ts > 0L && existing.lastModified != ts)) {
                            waterChemistryDao.markSyncStatus(existing.id, SyncStatus.SYNCED, if (ts > 0L) ts else existing.lastModified)
                        }
                        continue
                    }
                    if (!SyncTimestampPolicy.shouldAdoptIncoming(
                            localTs = existing?.lastModified,
                            incomingTs = ts,
                            localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED,
                            fromCache = fromCache
                        )
                    ) {
                        continue
                    }
                    waterChemistryDao.insertReading(
                        reading.toEntity(
                            overrideId = docId,
                            overrideUserId = reading.userId.ifBlank { uid },
                            syncStatus = SyncStatus.SYNCED,
                            lastModified = if (ts > 0L) ts else SyncTimestampPolicy.effectiveIncomingTimestamp(ts, existing?.lastModified)
                        )
                    )
                }
                val localWater = waterChemistryDao.getAllReadingsDirect()
                val remoteWasEmpty = remoteIds.isEmpty()
                for (local in localWater) {
                    if (isQuotaCooldownActive()) break
                    val safeId = safeFirestoreId(local.id, "chem")
                    val delTs = BackupManager.getDeletedTimestamp(context, "water_chemistry_readings", local.id)
                    if (SyncTimestampPolicy.isDeletedByTombstone(delTs, local.lastModified)) {
                        waterChemistryDao.deleteReadingById(local.id)
                        BackupManager.removeCloudConfirmedId(context, "water_chemistry_readings", local.id, uid)
                        BackupManager.removeCloudConfirmedId(context, "water_chemistry_readings", safeId, uid)
                        continue
                    }
                    val remoteTs = remoteTsById[local.id] ?: remoteTsById[safeId]
                    val remoteDoc = remoteDocById[local.id] ?: remoteDocById[safeId]
                    if (remoteDoc != null && waterReadingMatchesRemote(local, remoteDoc)) {
                        val alignedTs = if ((remoteTs ?: 0L) > 0L) remoteTs!! else local.lastModified
                        if (local.syncStatus != SyncStatus.SYNCED || local.lastModified != alignedTs) {
                            waterChemistryDao.markSyncStatus(local.id, SyncStatus.SYNCED, alignedTs)
                        }
                        continue
                    }
                    val wasConfirmed = local.id in prevConfirmed || safeId in prevConfirmed
                    val shouldPushBack = if (remoteTs != null) {
                        local.syncStatus != SyncStatus.SYNCED ||
                            (local.lastModified > remoteTs + 15_000L &&
                                SyncTimestampPolicy.shouldPushLocalToRemote(local.lastModified, remoteTs, false))
                    } else {
                        forcePushMissing ||
                            !wasConfirmed ||
                            (remoteWasEmpty && !SyncTimestampPolicy.isSeededOrDefault(local.lastModified)) ||
                            local.syncStatus != SyncStatus.SYNCED
                    }
                    if (shouldPushBack) {
                        val pushed = runSyncItem("water_chemistry_readings (push-back)", local.id, OperationType.WRITE) {
                            pushWaterReadingDoc(waterColRef, uid, local, existsRemotely = remoteTs != null)
                            if (local.syncStatus != SyncStatus.SYNCED) {
                                waterChemistryDao.markSyncStatus(local.id, SyncStatus.SYNCED, local.lastModified)
                            }
                            BackupManager.addCloudConfirmedIds(context, uid, "water_chemistry_readings", listOf(local.id, safeId))
                        }
                        if (pushed) {
                            remoteIds.add(local.id)
                            remoteIds.add(safeId)
                        } else {
                            anyPushFailure = true
                        }
                    }
                }
                if (!fromCache) {
                    if (!anyPushFailure) {
                        BackupManager.replaceCloudConfirmedIds(context, uid, "water_chemistry_readings", remoteIds)
                    } else if (remoteIds.isNotEmpty()) {
                        BackupManager.addCloudConfirmedIds(context, uid, "water_chemistry_readings", remoteIds)
                    }
                }
            }

            val billingSections = setOf(
                "pending_deletes",
                "invoices",
                "invoices (pull)",
                "invoices (push-back)",
                "stripe_config",
                "stripe_config (pull)",
                "work_orders"
            )
            val billingSyncSucceeded = stepWarnings.none { w -> billingSections.any { w.startsWith("$it ") || w.startsWith("$it/") } }
            if (billingSyncSucceeded) {
                prefs.edit().putInt(KEY_LAST_BILLING_CLOUD_SYNC_VERSION, currentAppVersionCode).apply()
            }

            syncCompanyParametersFromCloud()
            refreshDailyDispatchCache()
            BackupManager.createAutoBackup(context, database)
            updatePendingSyncCount()

            if (stepWarnings.isEmpty()) {
                resetQuotaCooldownState()
                val syncedAt = persistLastSuccessfulSync(System.currentTimeMillis())
                val cacheStatus = com.example.util.DailyDispatchCacheManager.getDispatchCacheStatus(context)
                _syncInfo.value = _syncInfo.value.copy(
                    isSyncing = false,
                    pendingCount = 0,
                    pendingReportsCount = 0,
                    pendingReadingsCount = 0,
                    pendingPhotosCount = 0,
                    pendingStopsCount = 0,
                    cachedDispatchStopsCount = cacheStatus.stopCount,
                    cachedDispatchDay = cacheStatus.cachedDay,
                    lastDispatchCachedAt = cacheStatus.cachedAtMillis,
                    lastSyncTimestamp = syncedAt,
                    message = "Cloud sync complete • ${cacheStatus.stopCount} daily stops cached offline"
                )
                true
            } else {
                val quotaHit = stepWarnings.any { it == "QUOTA_EXHAUSTED" }
                if (!quotaHit) {
                    scheduleBackgroundReconnectSync()
                }
                _syncInfo.value = _syncInfo.value.copy(
                    isSyncing = false,
                    pendingCount = maxOf(_syncInfo.value.pendingCount, if (quotaHit) 0 else 1),
                    message = if (quotaHit) {
                        "Cloud sync paused briefly — edits saved safely on device"
                    } else {
                        "Sync partial warning: ${stepWarnings.first()}"
                    }
                )
                false
            }
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            recordQuotaExhausted(e)
            Log.e(TAG, "Sync error: ${e.message}", e)
            _syncInfo.value = _syncInfo.value.copy(
                isSyncing = false,
                message = if (isQuotaExhaustedError(e)) {
                    "Cloud sync paused briefly — edits saved safely on device"
                } else {
                    "Sync warning: ${e.localizedMessage ?: "Offline or network error"}"
                }
            )
            false
        }
    }

    suspend fun resetToSampleData() {
        PoolDatabase.seedDatabase(database, forceOverwrite = true)
        prefs.edit().putBoolean(KEY_INITIAL_SEED_DONE, true).apply()
        BackupManager.createAutoBackup(context, database)
        updatePendingSyncCount()
    }

    suspend fun backupAllToCloud(forceFullSync: Boolean = false): Result<BackupManager.BackupStats> {
        if (isGoogleSignedIn() && checkNetworkConnection()) {
            runCatching { syncPendingDataNow(forcePushMissing = forceFullSync) }
        }
        val result = BackupManager.backupAllToCloud(context, database, forceFullSync = forceFullSync)
        if (result.isSuccess) {
            lastAutoCloudBackupAtMs = System.currentTimeMillis()
            markSingleRecordCloudSynced(lastAutoCloudBackupAtMs)
        }
        return result
    }

    suspend fun restoreAllFromCloud(): Result<Int> {
        val result = BackupManager.restoreAllFromCloud(context, database)
        if (result.isSuccess) {
            refreshWorkOrdersFromPrefs()
            refreshRouteNotesFromPrefs()
            reloadCompanyParametersFromPrefs()
            markSingleRecordCloudSynced(System.currentTimeMillis())
        }
        return result
    }

    suspend fun exportLocalBackup(): java.io.File? {
        return BackupManager.createAutoBackup(context, database)
    }

    suspend fun restoreLocalBackup(): Boolean {
        val restored = BackupManager.restoreAutoBackup(context, database)
        if (restored) {
            refreshWorkOrdersFromPrefs()
            refreshRouteNotesFromPrefs()
            reloadCompanyParametersFromPrefs()
            updatePendingSyncCount()
        }
        return restored
    }

    suspend fun restoreFromUri(uri: Uri): Boolean {
        val restored = BackupManager.restoreFromUri(context, database, uri)
        if (restored) {
            refreshWorkOrdersFromPrefs()
            refreshRouteNotesFromPrefs()
            reloadCompanyParametersFromPrefs()
            updatePendingSyncCount()
        }
        return restored
    }

    suspend fun applyJsonFromDesktop(rootJson: org.json.JSONObject): Boolean {
        val preserveLocal = rootJson.optBoolean("isLiveWifiPush", false)
        val restored = BackupManager.restoreFromJson(
            context = context,
            database = database,
            rootJson = rootJson,
            preserveNewerLocal = preserveLocal,
            markDirtyOnAdopt = true
        )
        val deletedObj = rootJson.optJSONObject("deleted")
        if (deletedObj != null) {
            val uid = runCatching {
                if (FirebaseApp.getApps(context).isEmpty()) null else Firebase.auth.currentUser?.uid
            }.getOrNull()
            if (!uid.isNullOrBlank()) {
                val collectionMappings = listOf(
                    "customers" to "customers",
                    "bodies_of_water" to "bodies_of_water",
                    "pool_equipment" to "pool_equipment",
                    "technicians" to "technicians",
                    "chemicals" to "chemicals",
                    "invoices" to "invoices",
                    "service_reports" to "service_reports",
                    "reports" to "service_reports",
                    "route_stops" to "route_stops",
                    "water_chemistry_readings" to "water_chemistry_readings"
                )
                for ((jsonKey, firestoreCol) in collectionMappings) {
                    val arr = deletedObj.optJSONArray(jsonKey) ?: continue
                    for (i in 0 until arr.length()) {
                        val rawId = arr.optString(i).trim()
                        if (rawId.isBlank()) continue
                        val safeId = safeFirestoreId(rawId, "doc")
                        try {
                            val colRef = operationalCollectionRef(uid, firestoreCol)
                            colRef.document(safeId).delete().awaitResult()
                            if (safeId != rawId) {
                                colRef.document(rawId).delete().awaitResult()
                            }
                            mirrorCollectionRefIfDualWrite(uid, firestoreCol)?.let { mirror ->
                                runCatching { mirror.document(safeId).delete().awaitResult() }
                            }
                            BackupManager.markCloudDeleteSynced(context, firestoreCol, rawId)
                        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w(TAG, "Desktop delete sync warning for $firestoreCol/$rawId: ${e.message}")
                        }
                    }
                }
            }
        }
        if (restored) {
            val activeWeekCutoff = System.currentTimeMillis() - (8L * 24L * 60L * 60L * 1000L)
            for (rep in serviceReportDao.getReportsSinceDirect(activeWeekCutoff)) {
                ensureRouteStopCheckedOffForReport(rep)
            }
            BackupManager.createAutoBackup(context, database, bumpRevision = true)
            refreshWorkOrdersFromPrefs(sourceOverride = WorkOrdersSyncSource.WIFI_ADMIN_SYNCED)
            refreshRouteNotesFromPrefs()
            reloadCompanyParametersFromPrefs()
            updatePendingSyncCount()
            val autoCloudSync = prefs.getBoolean("auto_cloud_sync_on_change", true)
            if (autoCloudSync && isGoogleSignedIn() && checkNetworkConnection()) {
                scope.launch {
                    runCatching { syncWorkOrdersWithCloudAndLocal() }
                    runCatching { syncPendingDataNow(forcePushMissing = false) }
                }
            } else if (hasQueuedOfflineItems()) {
                scheduleBackgroundReconnectSync()
            }
        } else {
            refreshWorkOrdersFromPrefs()
            refreshRouteNotesFromPrefs()
            BackupManager.createAutoBackup(context, database, bumpRevision = false)
            val autoCloudSync = prefs.getBoolean("auto_cloud_sync_on_change", true)
            if (autoCloudSync && isGoogleSignedIn() && checkNetworkConnection()) {
                scope.launch {
                    runCatching { syncWorkOrdersWithCloudAndLocal() }
                    runCatching { syncPendingDataNow(forcePushMissing = false) }
                }
            }
        }
        return restored
    }

    fun reloadCompanyParametersFromPrefs() {
        _companyParameters.value =
            CompanyChemicalParameters.fromJson(prefs.getString("chemical_parameters", null))
    }

    private fun currentFirebaseUidOrNull(): String? = runCatching {
        if (FirebaseApp.getApps(context).isEmpty()) null
        else Firebase.auth.currentUser?.uid?.takeIf { it.isNotBlank() }
    }.getOrNull()

    suspend fun updateCompanyParameters(params: CompanyChemicalParameters) {
        val prevTs = _companyParameters.value.lastUpdatedTimestamp.coerceAtLeast(0L)
        val stamped = params.copy(
            lastUpdatedTimestamp = maxOf(
                params.lastUpdatedTimestamp,
                prevTs + 1L,
                System.currentTimeMillis()
            )
        )
        prefs.edit()
            .putString("chemical_parameters", stamped.toJson())
            .putBoolean(KEY_COMPANY_PARAMS_CLOUD_DIRTY, true)
            .commit()
        _companyParameters.value = stamped
        BackupManager.bumpRevision(context)
        updatePendingSyncCount()
        runCatching { BackupManager.createAutoBackup(context, database, bumpRevision = false) }
        val uid = currentFirebaseUidOrNull()
        if (uid.isNullOrBlank() || !checkNetworkConnection()) {
            scheduleBackgroundReconnectSync()
            return
        }
        scope.launch {
            try {
                getFirestore().collection("users")
                    .document(uid)
                    .collection("settings")
                    .document("chemical_parameters")
                    .set(stamped.toMap())
                    .awaitResult()
                // Only clear dirty flag if no newer local edit happened while in flight
                if (_companyParameters.value.lastUpdatedTimestamp <= stamped.lastUpdatedTimestamp) {
                    prefs.edit().putBoolean(KEY_COMPANY_PARAMS_CLOUD_DIRTY, false).commit()
                }
                markSingleRecordCloudSynced()
                updatePendingSyncCount()
                Log.i(TAG, "Company chemical parameters synced to owner cloud path (targetCl=${stamped.targetChlorine}, ts=${stamped.lastUpdatedTimestamp})")
            } catch (e: Exception) {
                Log.w(TAG, "Cloud sync company parameters postponed (kept dirty for retry): ${e.message}")
                scheduleBackgroundReconnectSync()
                updatePendingSyncCount()
            }
        }
    }

    /**
     * Reconciles local CompanyChemicalParameters against a Firestore snapshot or fetch result.
     * Never allows an older or default cloud document to overwrite a newer or unsynced local edit.
     * Returns true if local parameters are newer/dirty and should be pushed up to Firestore.
     */
    internal fun reconcileCompanyParametersWithRemote(
        remoteParams: CompanyChemicalParameters?,
        fromCache: Boolean = false
    ): Boolean {
        val rawLocal = prefs.getString("chemical_parameters", null)
        val hasLocalPersisted = !rawLocal.isNullOrBlank()
        val localParams = CompanyChemicalParameters.fromJson(rawLocal)
        val isLocalDirty = prefs.getBoolean(KEY_COMPANY_PARAMS_CLOUD_DIRTY, false)

        if (remoteParams == null) {
            return hasLocalPersisted || isLocalDirty
        }

        val localTs = localParams.lastUpdatedTimestamp.coerceAtLeast(0L)
        val remoteTs = remoteParams.lastUpdatedTimestamp.coerceAtLeast(0L)

        // Local dirty or strictly newer local timestamp ALWAYS wins and must be pushed up to cloud
        if (isLocalDirty && (localTs >= remoteTs || remoteTs == 0L)) {
            if (_companyParameters.value != localParams) {
                _companyParameters.value = localParams
            }
            return true
        }
        if (hasLocalPersisted && localTs > remoteTs) {
            if (_companyParameters.value != localParams) {
                _companyParameters.value = localParams
            }
            return true
        }

        // Ignore stale offline cache when we already have a persisted local value of equal/older age
        if (fromCache && hasLocalPersisted && remoteTs <= localTs) {
            return false
        }

        val shouldAdoptRemote = when {
            !hasLocalPersisted -> true
            remoteTs > localTs -> true
            remoteTs == localTs && !isLocalDirty && remoteParams != localParams && !fromCache -> true
            else -> false
        }
        if (shouldAdoptRemote) {
            prefs.edit()
                .putString("chemical_parameters", remoteParams.toJson())
                .putBoolean(KEY_COMPANY_PARAMS_CLOUD_DIRTY, false)
                .commit()
            _companyParameters.value = remoteParams
            BackupManager.bumpRevision(context)
            Log.i(TAG, "Updated company parameters from cloud: targetCl=${remoteParams.targetChlorine}, units=${remoteParams.liquidChlorineUnit}")
        }
        return false
    }

    suspend fun syncCompanyParametersFromCloud() {
        val uid = currentFirebaseUidOrNull() ?: return
        try {
            val docRef = getFirestore().collection("users")
                .document(uid)
                .collection("settings")
                .document("chemical_parameters")
            val doc = docRef.get().awaitResult()
            val remoteParams = if (doc != null && doc.exists()) {
                doc.data?.let { CompanyChemicalParameters.fromMap(it) }
            } else null
            val fromCache = doc?.metadata?.isFromCache == true

            val shouldPushLocal = reconcileCompanyParametersWithRemote(
                remoteParams = remoteParams,
                fromCache = fromCache
            )
            if (shouldPushLocal) {
                val localToPush = CompanyChemicalParameters.fromJson(prefs.getString("chemical_parameters", null))
                val stampedPush = if (localToPush.lastUpdatedTimestamp <= 0L) {
                    localToPush.copy(lastUpdatedTimestamp = System.currentTimeMillis()).also {
                        prefs.edit().putString("chemical_parameters", it.toJson()).commit()
                        _companyParameters.value = it
                    }
                } else localToPush
                docRef.set(stampedPush.toMap()).awaitResult()
                if (_companyParameters.value.lastUpdatedTimestamp <= stampedPush.lastUpdatedTimestamp) {
                    prefs.edit().putBoolean(KEY_COMPANY_PARAMS_CLOUD_DIRTY, false).commit()
                }
                Log.i(TAG, "Pushed newer local company parameters to cloud: targetCl=${stampedPush.targetChlorine}, ts=${stampedPush.lastUpdatedTimestamp}")
            }
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Could not reconcile company parameters with cloud: ${e.message}")
        }
    }

    private fun observeAuthAndAttachCloudListeners() {
        try {
            if (FirebaseApp.getApps(context).isEmpty()) return
            val listener = FirebaseAuth.AuthStateListener { auth ->
                val uid = auth.currentUser?.uid
                if (uid.isNullOrBlank()) {
                    detachUserCloudListeners()
                } else {
                    attachUserCloudListeners(uid)
                    listenToCompanyParameters(uid)
                    emailOutboxRelay.startForUser(uid)
                    scope.launch {
                        runCatching { syncWorkOrdersWithCloudAndLocal() }
                        runCatching { syncPendingDataNow() }
                    }
                }
            }
            synchronized(listenerLock) {
                authStateListener?.let { prev ->
                    runCatching { Firebase.auth.removeAuthStateListener(prev) }
                }
                authStateListener = listener
            }
            Firebase.auth.addAuthStateListener(listener)
        } catch (e: Exception) {
            Log.d(TAG, "Auth listener setup skipped: ${e.message}")
        }
    }

    private fun detachUserCloudListeners() {
        emailOutboxRelay.stop()
        synchronized(listenerLock) {
            userCloudListeners.forEach { runCatching { it.remove() } }
            userCloudListeners.clear()
            runCatching { companyParamsListener?.remove() }
            companyParamsListener = null
            activeListeningUid = null
        }
    }

    private fun attachUserCloudListeners(uid: String) {
        synchronized(listenerLock) {
            if (activeListeningUid == uid && userCloudListeners.isNotEmpty()) return
            userCloudListeners.forEach { runCatching { it.remove() } }
            userCloudListeners.clear()
            activeListeningUid = uid
            try {
                val currentTenant = activeTenantId.value
                val useTenantPath = com.example.util.TenantFirestoreRouter.shouldUseTenantPath(
                    tenantId = currentTenant,
                    useTenantPathForFounding = _foundingTenantPathEnabled.value
                )
                val userRef = if (useTenantPath) {
                    getFirestore().collection("tenants").document(currentTenant)
                } else {
                    getFirestore().collection("users").document(uid)
                }

                userCloudListeners += userRef.collection("customers").addSnapshotListener { snap, err ->
                    if (err != null || snap == null) {
                        recordQuotaExhausted(err)
                        return@addSnapshotListener
                    }
                    if (snap.metadata.hasPendingWrites()) return@addSnapshotListener
                    val fromCache = snap.metadata.isFromCache
                    val isAuthoritativeSnapshot = !fromCache && !snap.metadata.hasPendingWrites()
                    scope.launch {
                        val prevConfirmed = BackupManager.getConfirmedCloudIds(context, uid, "customers")
                        val remoteIds = mutableSetOf<String>()
                        val remoteTsById = mutableMapOf<String, Long>()
                        val existingById = customerDao.getAllCustomersDirect().associateBy { it.id }
                        val toUpsert = mutableListOf<Customer>()
                        for (doc in snap.documents) {
                            val id = doc.getString("id") ?: doc.id
                            remoteIds.add(id)
                            remoteIds.add(doc.id)
                            val remoteMod = doc.getLong("lastModified") ?: 0L
                            remoteTsById[id] = remoteMod
                            remoteTsById[doc.id] = remoteMod
                            val delTs = BackupManager.getDeletedTimestamp(context, "customers", id)
                            if (SyncTimestampPolicy.isDeletedByTombstone(delTs, remoteMod)) continue
                            val existing = existingById[id]
                            if (!SyncTimestampPolicy.shouldAdoptIncoming(
                                    localTs = existing?.lastModified,
                                    incomingTs = remoteMod,
                                    localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED,
                                    fromCache = fromCache
                                )
                            ) continue
                            toUpsert += Customer(
                                id = id,
                                tenantId = doc.getString("tenantId")?.takeIf { it.isNotBlank() } ?: com.example.data.model.TenantConstants.FOUNDING_TENANT_ID,
                                name = doc.getString("name") ?: "",
                                phone = doc.getString("phone") ?: "",
                                email = doc.getString("email") ?: "",
                                address = doc.getString("address") ?: "",
                                latitude = doc.getDouble("latitude") ?: 27.9506,
                                longitude = doc.getDouble("longitude") ?: -82.4572,
                                gateCode = doc.getString("gateCode") ?: "",
                                petWarning = doc.getString("petWarning") ?: "",
                                poolGallons = doc.getLong("poolGallons")?.toInt() ?: 15000,
                                poolType = doc.getString("poolType") ?: "Chlorine",
                                surfaceType = doc.getString("surfaceType") ?: "Plaster",
                                propertyType = doc.getString("propertyType")?.takeIf { it.isNotBlank() } ?: com.example.data.model.PropertyType.RESIDENTIAL.name,
                                commercialFacilityName = doc.getString("commercialFacilityName") ?: "",
                                pumpRoomCode = doc.getString("pumpRoomCode") ?: "",
                                equipmentNotes = doc.getString("equipmentNotes") ?: "",
                                notes = doc.getString("notes") ?: "",
                                monthlyRate = doc.getDouble("monthlyRate") ?: 165.0,
                                serviceDayOfWeek = doc.getString("serviceDayOfWeek") ?: "Monday",
                                stopOrder = doc.getLong("stopOrder")?.toInt() ?: 1,
                                assignedTechnician = doc.getString("assignedTechnician") ?: "Robert Offenbacker",
                                assignedTechnicianId = doc.getString("assignedTechnicianId") ?: "",
                                isActive = doc.getBoolean("isActive") ?: true,
                                syncStatus = SyncStatus.SYNCED,
                                lastModified = SyncTimestampPolicy.effectiveIncomingTimestamp(remoteMod, existing?.lastModified)
                            )
                        }
                        if (toUpsert.isNotEmpty()) {
                            customerDao.insertCustomers(toUpsert)
                            toUpsert.forEach { incoming ->
                                val prev = existingById[incoming.id]
                                if (prev == null ||
                                    prev.stopOrder != incoming.stopOrder ||
                                    !prev.serviceDayOfWeek.equals(incoming.serviceDayOfWeek, ignoreCase = true) ||
                                    !prev.assignedTechnician.equals(incoming.assignedTechnician, ignoreCase = true) ||
                                    !prev.assignedTechnicianId.equals(incoming.assignedTechnicianId, ignoreCase = true)
                                ) {
                                    val techKey = incoming.assignedTechnicianId.ifBlank { incoming.assignedTechnician }
                                    bumpRouteRevision(incoming.serviceDayOfWeek, techKey, incoming.lastModified, incoming.tenantId)
                                }
                            }
                        }
                        val hasExplicitRemoved = snap.documentChanges.any {
                            it.type == com.google.firebase.firestore.DocumentChange.Type.REMOVED
                        }
                        if (isAuthoritativeSnapshot) {
                            val pushOps = mutableListOf<com.example.util.DatabaseScalingHelper.FirestoreBatchOp>()
                            val pushTargets = mutableListOf<Customer>()
                            val markSynced = mutableListOf<Customer>()
                            var anyPushFailure = false
                            val remoteWasEmpty = remoteIds.isEmpty()
                            for (local in customerDao.getAllCustomersDirect()) {
                                val safeId = safeFirestoreId(local.id, "cust")
                                val delTs = BackupManager.getDeletedTimestamp(context, "customers", local.id)
                                if (SyncTimestampPolicy.isDeletedByTombstone(delTs, local.lastModified)) {
                                    customerDao.deleteCustomer(local)
                                    BackupManager.removeCloudConfirmedId(context, "customers", local.id, uid)
                                    BackupManager.removeCloudConfirmedId(context, "customers", safeId, uid)
                                    continue
                                }
                                val remoteTs = remoteTsById[local.id] ?: remoteTsById[safeId]
                                val wasConfirmed = local.id in prevConfirmed || safeId in prevConfirmed
                                val isUneditedSeeded = SyncTimestampPolicy.isSeededOrDefault(local.lastModified) && local.syncStatus == SyncStatus.SYNCED
                                val shouldPush = if (remoteTs != null) {
                                    SyncTimestampPolicy.shouldPushLocalToRemote(
                                        local.lastModified,
                                        remoteTs,
                                        local.syncStatus != SyncStatus.SYNCED
                                    )
                                } else {
                                    (!isUneditedSeeded && !wasConfirmed) || local.syncStatus != SyncStatus.SYNCED
                                }
                                if (shouldPush && !isQuotaCooldownActive() && (!wasConfirmed || shouldAllowListenerReconcilePush(
                                        key = "listener:customers:$safeId",
                                        fingerprint = "${local.lastModified}:${remoteTs ?: 0L}",
                                        cooldownMs = 60_000L
                                    ))
                                ) {
                                    val tenant = resolveWriteTenantId(local.tenantId)
                                    val stamped = local.copy(tenantId = tenant)
                                    val payload = customerToMap(stamped, uid)
                                    pushTargets += stamped
                                    pushOps += com.example.util.DatabaseScalingHelper.FirestoreBatchOp.Set(
                                        ref = operationalCollectionRef(uid, "customers", tenant).document(safeId),
                                        data = payload,
                                        merge = true
                                    )
                                    mirrorCollectionRefIfDualWrite(uid, "customers", tenant)?.let { mirror ->
                                        pushOps += com.example.util.DatabaseScalingHelper.FirestoreBatchOp.Set(
                                            ref = mirror.document(safeId),
                                            data = payload,
                                            merge = true
                                        )
                                    }
                                    if (local.syncStatus != SyncStatus.SYNCED) {
                                        markSynced += local.copy(syncStatus = SyncStatus.SYNCED)
                                    }
                                } else if ((wasConfirmed || (!remoteWasEmpty && isUneditedSeeded)) && (remoteIds.isNotEmpty() || hasExplicitRemoved) &&
                                    local.syncStatus == SyncStatus.SYNCED && local.id !in remoteIds && safeId !in remoteIds
                                ) {
                                    BackupManager.recordDeletion(context, "customers", local.id, queueForCloud = false)
                                    customerDao.deleteCustomer(local)
                                }
                            }
                            if (pushOps.isNotEmpty() && !isQuotaCooldownActive()) {
                                val batchResult = runCatching {
                                    com.example.util.DatabaseScalingHelper.commitFirestoreBatches(getFirestore(), pushOps)
                                }
                                if (batchResult.isSuccess) {
                                    if (markSynced.isNotEmpty()) customerDao.insertCustomers(markSynced)
                                    pushTargets.forEach { pushed ->
                                        remoteIds.add(pushed.id)
                                        remoteIds.add(safeFirestoreId(pushed.id, "cust"))
                                    }
                                } else {
                                    val batchErr = batchResult.exceptionOrNull()
                                    if (batchErr is kotlin.coroutines.cancellation.CancellationException) throw batchErr
                                    recordQuotaExhausted(batchErr)
                                    val succeededMarkSynced = mutableListOf<Customer>()
                                    for (cust in pushTargets) {
                                        if (isQuotaCooldownActive()) {
                                            anyPushFailure = true
                                            break
                                        }
                                        val safeId = safeFirestoreId(cust.id, "cust")
                                        val tenant = resolveWriteTenantId(cust.tenantId)
                                        val singleRes = runCatching {
                                            setCustomerDocWithLegacySelfHeal(uid, safeId, customerToMap(cust, uid), tenant, rawId = cust.id)
                                        }
                                        if (singleRes.isSuccess) {
                                            remoteIds.add(cust.id)
                                            remoteIds.add(safeId)
                                            if (cust.syncStatus != SyncStatus.SYNCED) {
                                                succeededMarkSynced += cust.copy(syncStatus = SyncStatus.SYNCED)
                                            }
                                        } else {
                                            anyPushFailure = true
                                            singleRes.exceptionOrNull()?.let { ex ->
                                                if (ex is kotlin.coroutines.cancellation.CancellationException) throw ex
                                                recordQuotaExhausted(ex)
                                            }
                                        }
                                    }
                                    if (succeededMarkSynced.isNotEmpty()) {
                                        customerDao.insertCustomers(succeededMarkSynced)
                                    }
                                }
                            }
                            if (!anyPushFailure) {
                                BackupManager.replaceCloudConfirmedIds(context, uid, "customers", remoteIds)
                            } else if (remoteIds.isNotEmpty()) {
                                BackupManager.addCloudConfirmedIds(context, uid, "customers", remoteIds)
                            }
                        }
                        updatePendingSyncCount()
                        scheduleAutoBackup()
                    }
                }

                userCloudListeners += userRef.collection("pool_equipment").addSnapshotListener { snap, err ->
                    if (err != null || snap == null) {
                        recordQuotaExhausted(err)
                        return@addSnapshotListener
                    }
                    if (snap.metadata.hasPendingWrites()) return@addSnapshotListener
                    val fromCache = snap.metadata.isFromCache
                    val isAuthoritativeSnapshot = !fromCache && !snap.metadata.hasPendingWrites()
                    scope.launch {
                        val prevConfirmed = BackupManager.getConfirmedCloudIds(context, uid, "pool_equipment")
                        val remoteIds = mutableSetOf<String>()
                        val remoteTsById = mutableMapOf<String, Long>()
                        var anyPushFailure = false
                        for (doc in snap.documents) {
                            val parsed = parsePoolEquipmentDoc(doc) ?: continue
                            remoteIds.add(parsed.id)
                            remoteIds.add(doc.id)
                            remoteTsById[parsed.id] = parsed.lastModified
                            remoteTsById[doc.id] = parsed.lastModified
                            val delTs = BackupManager.getDeletedTimestamp(context, "pool_equipment", parsed.id)
                            if (SyncTimestampPolicy.isDeletedByTombstone(delTs, parsed.lastModified)) continue
                            if (customerDao.getCustomerById(parsed.customerId) == null) continue
                            val existing = poolEquipmentDao.getEquipmentById(parsed.id)
                            if (!SyncTimestampPolicy.shouldAdoptIncoming(
                                    localTs = existing?.lastModified,
                                    incomingTs = parsed.lastModified,
                                    localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED,
                                    fromCache = fromCache
                                )
                            ) continue
                            poolEquipmentDao.insertEquipment(
                                parsed.copy(
                                    lastModified = SyncTimestampPolicy.effectiveIncomingTimestamp(parsed.lastModified, existing?.lastModified)
                                )
                            )
                        }
                        val hasExplicitRemoved = snap.documentChanges.any {
                            it.type == com.google.firebase.firestore.DocumentChange.Type.REMOVED
                        }
                        if (isAuthoritativeSnapshot) {
                            val remoteWasEmpty = remoteIds.isEmpty()
                            for (local in poolEquipmentDao.getAllEquipmentDirect()) {
                                val safeId = safeFirestoreId(local.id, "eq")
                                val delTs = BackupManager.getDeletedTimestamp(context, "pool_equipment", local.id)
                                if (SyncTimestampPolicy.isDeletedByTombstone(delTs, local.lastModified)) {
                                    poolEquipmentDao.deleteEquipment(local)
                                    BackupManager.removeCloudConfirmedId(context, "pool_equipment", local.id, uid)
                                    BackupManager.removeCloudConfirmedId(context, "pool_equipment", safeId, uid)
                                    continue
                                }
                                val remoteTs = remoteTsById[local.id] ?: remoteTsById[safeId]
                                val wasConfirmed = local.id in prevConfirmed || safeId in prevConfirmed
                                val isUneditedSeeded = SyncTimestampPolicy.isSeededOrDefault(local.lastModified) && local.syncStatus == SyncStatus.SYNCED
                                val shouldPush = if (remoteTs != null) {
                                    SyncTimestampPolicy.shouldPushLocalToRemote(
                                        local.lastModified,
                                        remoteTs,
                                        local.syncStatus != SyncStatus.SYNCED
                                    )
                                } else {
                                    (!isUneditedSeeded && !wasConfirmed) || local.syncStatus != SyncStatus.SYNCED
                                }
                                if (shouldPush && !isQuotaCooldownActive() && (!wasConfirmed || shouldAllowListenerReconcilePush(
                                        key = "listener:pool_equipment:$safeId",
                                        fingerprint = "${local.lastModified}:${remoteTs ?: 0L}",
                                        cooldownMs = 60_000L
                                    ))
                                ) {
                                    val pushRes = runCatching {
                                        val tenant = resolveWriteTenantId(local.tenantId)
                                        setOperationalDocWithOptionalMirror(uid, "pool_equipment", safeId, poolEquipmentToMap(local.copy(tenantId = tenant), uid), tenant, rawId = local.id)
                                        if (local.syncStatus != SyncStatus.SYNCED) {
                                            poolEquipmentDao.insertEquipment(local.copy(syncStatus = SyncStatus.SYNCED))
                                        }
                                    }
                                    if (pushRes.isSuccess) {
                                        remoteIds.add(local.id)
                                        remoteIds.add(safeId)
                                    } else {
                                        anyPushFailure = true
                                        pushRes.exceptionOrNull()?.let { ex ->
                                            if (ex is kotlin.coroutines.cancellation.CancellationException) throw ex
                                            recordQuotaExhausted(ex)
                                        }
                                    }
                                } else if ((wasConfirmed || (!remoteWasEmpty && isUneditedSeeded)) && (remoteIds.isNotEmpty() || hasExplicitRemoved) &&
                                    local.syncStatus == SyncStatus.SYNCED && local.id !in remoteIds && safeId !in remoteIds
                                ) {
                                    BackupManager.recordDeletion(context, "pool_equipment", local.id, queueForCloud = false)
                                    poolEquipmentDao.deleteEquipment(local)
                                }
                            }
                            if (!anyPushFailure) {
                                BackupManager.replaceCloudConfirmedIds(context, uid, "pool_equipment", remoteIds)
                            } else if (remoteIds.isNotEmpty()) {
                                BackupManager.addCloudConfirmedIds(context, uid, "pool_equipment", remoteIds)
                            }
                        }
                        updatePendingSyncCount()
                        scheduleAutoBackup()
                    }
                }

                userCloudListeners += userRef.collection("bodies_of_water").addSnapshotListener { snap, err ->
                    if (err != null || snap == null) {
                        recordQuotaExhausted(err)
                        return@addSnapshotListener
                    }
                    if (snap.metadata.hasPendingWrites()) return@addSnapshotListener
                    val fromCache = snap.metadata.isFromCache
                    val isAuthoritativeSnapshot = !fromCache && !snap.metadata.hasPendingWrites()
                    scope.launch {
                        val prevConfirmed = BackupManager.getConfirmedCloudIds(context, uid, "bodies_of_water")
                        val remoteIds = mutableSetOf<String>()
                        val remoteTsById = mutableMapOf<String, Long>()
                        var anyPushFailure = false
                        for (doc in snap.documents) {
                            val parsed = parseBodyOfWaterDoc(doc) ?: continue
                            remoteIds.add(parsed.id)
                            remoteIds.add(doc.id)
                            remoteTsById[parsed.id] = parsed.lastModified
                            remoteTsById[doc.id] = parsed.lastModified
                            val delTs = BackupManager.getDeletedTimestamp(context, "bodies_of_water", parsed.id)
                            if (SyncTimestampPolicy.isDeletedByTombstone(delTs, parsed.lastModified)) continue
                            if (customerDao.getCustomerById(parsed.customerId) == null) continue
                            val existing = bodyOfWaterDao.getBodyById(parsed.id)
                            if (!SyncTimestampPolicy.shouldAdoptIncoming(
                                    localTs = existing?.lastModified,
                                    incomingTs = parsed.lastModified,
                                    localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED,
                                    fromCache = fromCache
                                )
                            ) continue
                            bodyOfWaterDao.insertBody(
                                parsed.copy(
                                    lastModified = SyncTimestampPolicy.effectiveIncomingTimestamp(parsed.lastModified, existing?.lastModified)
                                )
                            )
                        }
                        val hasExplicitRemoved = snap.documentChanges.any {
                            it.type == com.google.firebase.firestore.DocumentChange.Type.REMOVED
                        }
                        if (isAuthoritativeSnapshot) {
                            val remoteWasEmpty = remoteIds.isEmpty()
                            for (local in bodyOfWaterDao.getAllBodiesDirect()) {
                                val safeId = safeFirestoreId(local.id, "bow")
                                val delTs = BackupManager.getDeletedTimestamp(context, "bodies_of_water", local.id)
                                if (SyncTimestampPolicy.isDeletedByTombstone(delTs, local.lastModified)) {
                                    bodyOfWaterDao.deleteBody(local)
                                    BackupManager.removeCloudConfirmedId(context, "bodies_of_water", local.id, uid)
                                    BackupManager.removeCloudConfirmedId(context, "bodies_of_water", safeId, uid)
                                    continue
                                }
                                val remoteTs = remoteTsById[local.id] ?: remoteTsById[safeId]
                                val wasConfirmed = local.id in prevConfirmed || safeId in prevConfirmed
                                val isUneditedSeeded = SyncTimestampPolicy.isSeededOrDefault(local.lastModified) && local.syncStatus == SyncStatus.SYNCED
                                val shouldPush = if (remoteTs != null) {
                                    SyncTimestampPolicy.shouldPushLocalToRemote(
                                        local.lastModified,
                                        remoteTs,
                                        local.syncStatus != SyncStatus.SYNCED
                                    )
                                } else {
                                    (!isUneditedSeeded && !wasConfirmed) || local.syncStatus != SyncStatus.SYNCED
                                }
                                if (shouldPush && !isQuotaCooldownActive() && (!wasConfirmed || shouldAllowListenerReconcilePush(
                                        key = "listener:bodies_of_water:$safeId",
                                        fingerprint = "${local.lastModified}:${remoteTs ?: 0L}",
                                        cooldownMs = 60_000L
                                    ))
                                ) {
                                    val pushRes = runCatching {
                                        val tenant = resolveWriteTenantId(local.tenantId)
                                        setOperationalDocWithOptionalMirror(uid, "bodies_of_water", safeId, bodyOfWaterToMap(local.copy(tenantId = tenant), uid), tenant, rawId = local.id)
                                        if (local.syncStatus != SyncStatus.SYNCED) {
                                            bodyOfWaterDao.insertBody(local.copy(syncStatus = SyncStatus.SYNCED))
                                        }
                                    }
                                    if (pushRes.isSuccess) {
                                        remoteIds.add(local.id)
                                        remoteIds.add(safeId)
                                    } else {
                                        anyPushFailure = true
                                        pushRes.exceptionOrNull()?.let { ex ->
                                            if (ex is kotlin.coroutines.cancellation.CancellationException) throw ex
                                            recordQuotaExhausted(ex)
                                        }
                                    }
                                } else if ((wasConfirmed || (!remoteWasEmpty && isUneditedSeeded)) && (remoteIds.isNotEmpty() || hasExplicitRemoved) &&
                                    local.syncStatus == SyncStatus.SYNCED && local.id !in remoteIds && safeId !in remoteIds
                                ) {
                                    BackupManager.recordDeletion(context, "bodies_of_water", local.id, queueForCloud = false)
                                    bodyOfWaterDao.deleteBody(local)
                                }
                            }
                            if (!anyPushFailure) {
                                BackupManager.replaceCloudConfirmedIds(context, uid, "bodies_of_water", remoteIds)
                            } else if (remoteIds.isNotEmpty()) {
                                BackupManager.addCloudConfirmedIds(context, uid, "bodies_of_water", remoteIds)
                            }
                        }
                        updatePendingSyncCount()
                        scheduleAutoBackup()
                    }
                }

                userCloudListeners += userRef.collection("invoices").addSnapshotListener { snap, err ->
                    if (err != null || snap == null) {
                        recordQuotaExhausted(err)
                        return@addSnapshotListener
                    }
                    if (snap.metadata.hasPendingWrites()) return@addSnapshotListener
                    val fromCache = snap.metadata.isFromCache
                    val isAuthoritativeSnapshot = !fromCache && !snap.metadata.hasPendingWrites()
                    scope.launch {
                        val prevConfirmed = BackupManager.getConfirmedCloudIds(context, uid, "invoices")
                        val remoteIds = mutableSetOf<String>()
                        val remoteById = mutableMapOf<String, Invoice>()
                        val existingById = invoiceDao.getAllInvoicesDirect().associateBy { it.id }
                        val toUpsert = mutableListOf<Invoice>()
                        var suppressedInvListenerCount = 0
                        for (doc in snap.documents) {
                            val inv = parseInvoiceDoc(doc)
                            remoteIds.add(inv.id)
                            remoteIds.add(doc.id)
                            remoteById[inv.id] = inv
                            remoteById[doc.id] = inv
                            val delTs = BackupManager.getDeletedTimestamp(context, "invoices", inv.id)
                            if (SyncTimestampPolicy.isDeletedByTombstone(delTs, inv.lastModified)) {
                                suppressedInvListenerCount++
                                continue
                            }
                            val existing = existingById[inv.id]
                            if (!shouldApplyRemoteInvoice(existing, inv, fromCache = fromCache)) continue
                            toUpsert += inv.copy(
                                lastModified = SyncTimestampPolicy.effectiveIncomingTimestamp(inv.lastModified, existing?.lastModified)
                            )
                        }
                        if (toUpsert.isNotEmpty()) {
                            invoiceDao.insertInvoices(toUpsert)
                        }
                        val hasExplicitRemoved = snap.documentChanges.any {
                            it.type == com.google.firebase.firestore.DocumentChange.Type.REMOVED
                        }
                        if (isAuthoritativeSnapshot) {
                            lastObservedCloudInvoicesCount = snap.size()
                            lastObservedCloudInvoicesAtMs = System.currentTimeMillis()
                            lastSuppressedCloudInvoicesCount = suppressedInvListenerCount
                            val remoteWasEmpty = remoteIds.isEmpty()
                            val pushOps = mutableListOf<com.example.util.DatabaseScalingHelper.FirestoreBatchOp>()
                            val pushTargets = mutableListOf<Invoice>()
                            val markSynced = mutableListOf<Invoice>()
                            var anyPushFailure = false
                            for (local in invoiceDao.getAllInvoicesDirect()) {
                                val safeId = safeFirestoreId(local.id, "inv")
                                val delTs = BackupManager.getDeletedTimestamp(context, "invoices", local.id)
                                if (SyncTimestampPolicy.isDeletedByTombstone(delTs, local.lastModified)) {
                                    invoiceDao.deleteInvoice(local)
                                    BackupManager.removeCloudConfirmedId(context, "invoices", local.id, uid)
                                    BackupManager.removeCloudConfirmedId(context, "invoices", safeId, uid)
                                    continue
                                }
                                val remoteInv = remoteById[local.id] ?: remoteById[safeId]
                                val wasConfirmed = local.id in prevConfirmed || safeId in prevConfirmed
                                val isUneditedSeeded = SyncTimestampPolicy.isSeededOrDefault(local.lastModified) && local.syncStatus == SyncStatus.SYNCED
                                val shouldPush = if (remoteInv != null) {
                                    SyncTimestampPolicy.shouldPushLocalToRemote(
                                        local.lastModified,
                                        remoteInv.lastModified,
                                        local.syncStatus != SyncStatus.SYNCED
                                    ) || (
                                        !SyncTimestampPolicy.isSeededOrDefault(local.lastModified) &&
                                            local.status.equals("PAID", ignoreCase = true) &&
                                            !remoteInv.status.equals("PAID", ignoreCase = true) &&
                                            local.lastModified >= remoteInv.lastModified
                                        )
                                } else {
                                    (!isUneditedSeeded && !wasConfirmed) || local.syncStatus != SyncStatus.SYNCED
                                }
                                if (shouldPush && !isQuotaCooldownActive() && (!wasConfirmed || shouldAllowListenerReconcilePush(
                                        key = "listener:invoices:$safeId",
                                        fingerprint = "${local.lastModified}:${remoteInv?.lastModified ?: 0L}:${local.status}",
                                        cooldownMs = 60_000L
                                    ))
                                ) {
                                    val tenant = resolveWriteTenantId(local.tenantId)
                                    val stamped = local.copy(tenantId = tenant)
                                    val payload = invoiceToMap(stamped, uid)
                                    pushTargets += stamped
                                    pushOps += com.example.util.DatabaseScalingHelper.FirestoreBatchOp.Set(
                                        ref = operationalCollectionRef(uid, "invoices", tenant).document(safeId),
                                        data = payload,
                                        merge = true
                                    )
                                    mirrorCollectionRefIfDualWrite(uid, "invoices", tenant)?.let { mirror ->
                                        pushOps += com.example.util.DatabaseScalingHelper.FirestoreBatchOp.Set(
                                            ref = mirror.document(safeId),
                                            data = payload,
                                            merge = true
                                        )
                                    }
                                    if (local.syncStatus != SyncStatus.SYNCED) {
                                        markSynced += local.copy(syncStatus = SyncStatus.SYNCED)
                                    }
                                } else if ((wasConfirmed || (!remoteWasEmpty && isUneditedSeeded)) && (remoteIds.isNotEmpty() || hasExplicitRemoved) &&
                                    local.syncStatus == SyncStatus.SYNCED && local.id !in remoteIds && safeId !in remoteIds
                                ) {
                                    BackupManager.recordDeletion(context, "invoices", local.id, queueForCloud = false)
                                    invoiceDao.deleteInvoice(local)
                                }
                            }
                            if (pushOps.isNotEmpty() && !isQuotaCooldownActive()) {
                                val batchResult = runCatching {
                                    com.example.util.DatabaseScalingHelper.commitFirestoreBatches(getFirestore(), pushOps)
                                }
                                if (batchResult.isSuccess) {
                                    if (markSynced.isNotEmpty()) invoiceDao.insertInvoices(markSynced)
                                    pushTargets.forEach { pushed ->
                                        remoteIds.add(pushed.id)
                                        remoteIds.add(safeFirestoreId(pushed.id, "inv"))
                                    }
                                } else {
                                    val batchErr = batchResult.exceptionOrNull()
                                    if (batchErr is kotlin.coroutines.cancellation.CancellationException) throw batchErr
                                    recordQuotaExhausted(batchErr)
                                    val succeededMarkSynced = mutableListOf<Invoice>()
                                    for (inv in pushTargets) {
                                        if (isQuotaCooldownActive()) {
                                            anyPushFailure = true
                                            break
                                        }
                                        val safeId = safeFirestoreId(inv.id, "inv")
                                        val tenant = resolveWriteTenantId(inv.tenantId)
                                        val singleRes = runCatching {
                                            setOperationalDocWithOptionalMirror(uid, "invoices", safeId, invoiceToMap(inv, uid), tenant, rawId = inv.id)
                                        }
                                        if (singleRes.isSuccess) {
                                            remoteIds.add(inv.id)
                                            remoteIds.add(safeId)
                                            if (inv.syncStatus != SyncStatus.SYNCED) {
                                                succeededMarkSynced += inv.copy(syncStatus = SyncStatus.SYNCED)
                                            }
                                        } else {
                                            anyPushFailure = true
                                            singleRes.exceptionOrNull()?.let { ex ->
                                                if (ex is kotlin.coroutines.cancellation.CancellationException) throw ex
                                                recordQuotaExhausted(ex)
                                            }
                                        }
                                    }
                                    if (succeededMarkSynced.isNotEmpty()) {
                                        invoiceDao.insertInvoices(succeededMarkSynced)
                                    }
                                }
                            }
                            if (!anyPushFailure) {
                                BackupManager.replaceCloudConfirmedIds(context, uid, "invoices", remoteIds)
                            } else if (remoteIds.isNotEmpty()) {
                                BackupManager.addCloudConfirmedIds(context, uid, "invoices", remoteIds)
                            }
                        }
                        deduplicateDuplicateInvoices(awaitCloud = false)
                        updatePendingSyncCount()
                        scheduleAutoBackup()
                    }
                }

                userCloudListeners += userRef.collection("stripe_config").document("1")
                    .addSnapshotListener { snap, err ->
                        if (err != null || snap == null) {
                            recordQuotaExhausted(err)
                            return@addSnapshotListener
                        }
                        if (snap.metadata.hasPendingWrites()) return@addSnapshotListener
                        val fromCache = snap.metadata.isFromCache
                        scope.launch {
                            val curStripe = stripeConfigDao.getConfigDirect()
                            if (snap.exists()) {
                                val remoteConfig = parseStripeConfigDoc(snap)
                                val shouldApply = SyncTimestampPolicy.shouldAdoptIncoming(
                                    localTs = curStripe?.lastModified,
                                    incomingTs = remoteConfig.lastModified,
                                    localUnsynced = curStripe != null && curStripe.syncStatus != SyncStatus.SYNCED,
                                    fromCache = fromCache
                                )
                                if (shouldApply) {
                                    stripeConfigDao.insertConfig(
                                        remoteConfig.copy(
                                            secretKey = remoteConfig.secretKey.ifBlank { curStripe?.secretKey.orEmpty() },
                                            lastModified = SyncTimestampPolicy.effectiveIncomingTimestamp(
                                                remoteConfig.lastModified,
                                                curStripe?.lastModified
                                            )
                                        )
                                    )
                                    updatePendingSyncCount()
                                    scheduleAutoBackup()
                                } else if (!fromCache && curStripe != null && SyncTimestampPolicy.shouldPushLocalToRemote(
                                        localTs = curStripe.lastModified,
                                        remoteTs = remoteConfig.lastModified,
                                        localUnsynced = curStripe.syncStatus != SyncStatus.SYNCED
                                    ) && shouldAllowListenerReconcilePush(
                                        key = "stripe_config:1",
                                        fingerprint = "${curStripe.lastModified}:${remoteConfig.lastModified}"
                                    )
                                ) {
                                    runCatching {
                                        val tenant = resolveWriteTenantId(curStripe.tenantId)
                                        setOperationalDocWithOptionalMirror(uid, "stripe_config", "1", stripeConfigToMap(curStripe.copy(tenantId = tenant), uid), tenant)
                                        if (curStripe.syncStatus != SyncStatus.SYNCED) {
                                            stripeConfigDao.insertConfig(curStripe.copy(syncStatus = SyncStatus.SYNCED))
                                        }
                                    }.onFailure { recordQuotaExhausted(it) }
                                }
                            } else if (!fromCache && !isQuotaCooldownActive() && curStripe != null &&
                                (curStripe.syncStatus != SyncStatus.SYNCED || !SyncTimestampPolicy.isSeededOrDefault(curStripe.lastModified)) &&
                                shouldAllowListenerReconcilePush(
                                    key = "stripe_config:1:create",
                                    fingerprint = "${curStripe.lastModified}",
                                    cooldownMs = 60_000L
                                )
                            ) {
                                runCatching {
                                    val tenant = resolveWriteTenantId(curStripe.tenantId)
                                    setOperationalDocWithOptionalMirror(uid, "stripe_config", "1", stripeConfigToMap(curStripe.copy(tenantId = tenant), uid), tenant)
                                    if (curStripe.syncStatus != SyncStatus.SYNCED) {
                                        stripeConfigDao.insertConfig(curStripe.copy(syncStatus = SyncStatus.SYNCED))
                                    }
                                }.onFailure { recordQuotaExhausted(it) }
                            }
                        }
                    }

                userCloudListeners += userRef.collection("service_reports").addSnapshotListener { snap, err ->
                    if (err != null || snap == null) {
                        recordQuotaExhausted(err)
                        return@addSnapshotListener
                    }
                    if (snap.metadata.hasPendingWrites()) return@addSnapshotListener
                    val fromCache = snap.metadata.isFromCache
                    val isAuthoritativeSnapshot = !fromCache && !snap.metadata.hasPendingWrites()
                    scope.launch {
                        val prevConfirmed = BackupManager.getConfirmedCloudIds(context, uid, "service_reports")
                        val remoteIds = mutableSetOf<String>()
                        val remoteTsById = mutableMapOf<String, Long>()
                        val existingById = serviceReportDao.getAllReportsDirect().associateBy { it.id }
                        val toUpsert = mutableListOf<ServiceReport>()
                        for (doc in snap.documents) {
                            val id = doc.getString("id") ?: doc.id
                            remoteIds.add(id)
                            remoteIds.add(doc.id)
                            val remoteMod = doc.getLong("lastModified") ?: 0L
                            remoteTsById[id] = remoteMod
                            remoteTsById[doc.id] = remoteMod
                            val delTs = BackupManager.getDeletedTimestamp(context, "service_reports", id)
                            if (SyncTimestampPolicy.isDeletedByTombstone(delTs, remoteMod)) continue
                            val existing = existingById[id]
                            if (!SyncTimestampPolicy.shouldAdoptIncoming(
                                    localTs = existing?.lastModified,
                                    incomingTs = remoteMod,
                                    localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED,
                                    fromCache = fromCache
                                )
                            ) continue
                            val incomingReport = ServiceReport(
                                id = id,
                                tenantId = doc.getString("tenantId")?.takeIf { it.isNotBlank() } ?: com.example.data.model.TenantConstants.FOUNDING_TENANT_ID,
                                customerId = doc.getString("customerId") ?: "",
                                customerName = doc.getString("customerName") ?: "",
                                address = doc.getString("address") ?: "",
                                serviceTimestamp = doc.getLong("serviceTimestamp") ?: System.currentTimeMillis(),
                                technicianName = doc.getString("technicianName") ?: "Lead Technician",
                                freeChlorine = doc.getDouble("freeChlorine") ?: 3.0,
                                totalChlorine = doc.getDouble("totalChlorine") ?: 3.0,
                                pH = doc.getDouble("pH") ?: 7.4,
                                totalAlkalinity = doc.getLong("totalAlkalinity")?.toInt() ?: 100,
                                calciumHardness = doc.getLong("calciumHardness")?.toInt() ?: 250,
                                cyanuricAcid = doc.getLong("cyanuricAcid")?.toInt() ?: 40,
                                saltPpm = doc.getLong("saltPpm")?.toInt() ?: 3000,
                                waterTempF = doc.getLong("waterTempF")?.toInt() ?: 78,
                                waterClarity = doc.getString("waterClarity") ?: "Crystal Clear",
                                liquidChlorineOz = doc.getDouble("liquidChlorineOz") ?: 0.0,
                                muriaticAcidOz = doc.getDouble("muriaticAcidOz") ?: 0.0,
                                trichlorTabsCount = doc.getLong("trichlorTabsCount")?.toInt() ?: 0,
                                shockLbs = doc.getDouble("shockLbs") ?: 0.0,
                                bakingSodaLbs = doc.getDouble("bakingSodaLbs") ?: 0.0,
                                saltLbs = doc.getDouble("saltLbs") ?: 0.0,
                                algaecideOz = doc.getDouble("algaecideOz") ?: 0.0,
                                skimmerBasketsEmptied = doc.getBoolean("skimmerBasketsEmptied") ?: true,
                                pumpBasketEmptied = doc.getBoolean("pumpBasketEmptied") ?: true,
                                surfaceSkimmed = doc.getBoolean("surfaceSkimmed") ?: true,
                                wallsBrushed = doc.getBoolean("wallsBrushed") ?: true,
                                vacuumedOrRoboticChecked = doc.getBoolean("vacuumedOrRoboticChecked") ?: true,
                                filterBackwashed = doc.getBoolean("filterBackwashed") ?: false,
                                filterPressurePsi = doc.getLong("filterPressurePsi")?.toInt() ?: 14,
                                flowRateGpm = doc.getDouble("flowRateGpm") ?: 0.0,
                                bodyOfWaterId = doc.getString("bodyOfWaterId") ?: "",
                                bodyOfWaterName = doc.getString("bodyOfWaterName") ?: "",
                                equipmentInspected = doc.getBoolean("equipmentInspected") ?: true,
                                gateLockedOnDeparture = doc.getBoolean("gateLockedOnDeparture") ?: true,
                                technicianNotes = doc.getString("technicianNotes") ?: "",
                                photoProofLabel = doc.getString("photoProofLabel") ?: "Water clear & gate secured",
                                photoUri = resolveIncomingReportPhotoUri(doc, id, existing?.photoUri),
                                sentToCustomerTimestamp = doc.getLong("sentToCustomerTimestamp")?.takeIf { it > 0 },
                                serviceDurationMinutes = doc.getLong("serviceDurationMinutes")?.toInt()?.coerceIn(0, 600) ?: 0,
                                syncStatus = SyncStatus.SYNCED,
                                lastModified = SyncTimestampPolicy.effectiveIncomingTimestamp(remoteMod, existing?.lastModified)
                            )
                            toUpsert += incomingReport
                        }
                        if (toUpsert.isNotEmpty()) {
                            serviceReportDao.insertReports(toUpsert)
                            for (incomingReport in toUpsert) {
                                ensureRouteStopCheckedOffForReport(incomingReport)
                            }
                        }
                        val hasExplicitRemoved = snap.documentChanges.any {
                            it.type == com.google.firebase.firestore.DocumentChange.Type.REMOVED
                        }
                        if (isAuthoritativeSnapshot) {
                            val pushOps = mutableListOf<com.example.util.DatabaseScalingHelper.FirestoreBatchOp>()
                            val pushTargets = mutableListOf<ServiceReport>()
                            val markSynced = mutableListOf<ServiceReport>()
                            var anyPushFailure = false
                            val remoteWasEmpty = remoteIds.isEmpty()
                            for (local in serviceReportDao.getAllReportsDirect()) {
                                val safeId = safeFirestoreId(local.id, "rep")
                                val delTs = BackupManager.getDeletedTimestamp(context, "service_reports", local.id)
                                if (SyncTimestampPolicy.isDeletedByTombstone(delTs, local.lastModified)) {
                                    serviceReportDao.deleteReport(local)
                                    BackupManager.removeCloudConfirmedId(context, "service_reports", local.id, uid)
                                    BackupManager.removeCloudConfirmedId(context, "service_reports", safeId, uid)
                                    continue
                                }
                                val remoteTs = remoteTsById[local.id] ?: remoteTsById[safeId]
                                val wasConfirmed = local.id in prevConfirmed || safeId in prevConfirmed
                                val isUneditedSeeded = SyncTimestampPolicy.isSeededOrDefault(local.lastModified) && local.syncStatus == SyncStatus.SYNCED
                                val shouldPush = if (remoteTs != null) {
                                    SyncTimestampPolicy.shouldPushLocalToRemote(
                                        local.lastModified,
                                        remoteTs,
                                        local.syncStatus != SyncStatus.SYNCED
                                    )
                                } else {
                                    (!isUneditedSeeded && !wasConfirmed) || local.syncStatus != SyncStatus.SYNCED
                                }
                                if (shouldPush && !isQuotaCooldownActive() && (!wasConfirmed || shouldAllowListenerReconcilePush(
                                        key = "listener:service_reports:$safeId",
                                        fingerprint = "${local.lastModified}:${remoteTs ?: 0L}",
                                        cooldownMs = 60_000L
                                    ))
                                ) {
                                    val tenant = resolveWriteTenantId(local.tenantId)
                                    val stamped = local.copy(tenantId = tenant)
                                    val payload = reportToMap(stamped, uid)
                                    pushTargets += stamped
                                    pushOps += com.example.util.DatabaseScalingHelper.FirestoreBatchOp.Set(
                                        ref = operationalCollectionRef(uid, "service_reports", tenant).document(safeId),
                                        data = payload,
                                        merge = true
                                    )
                                    mirrorCollectionRefIfDualWrite(uid, "service_reports", tenant)?.let { mirror ->
                                        pushOps += com.example.util.DatabaseScalingHelper.FirestoreBatchOp.Set(
                                            ref = mirror.document(safeId),
                                            data = payload,
                                            merge = true
                                        )
                                    }
                                    if (local.syncStatus != SyncStatus.SYNCED) {
                                        markSynced += local.copy(syncStatus = SyncStatus.SYNCED)
                                    }
                                } else if ((wasConfirmed || (!remoteWasEmpty && isUneditedSeeded)) && (remoteIds.isNotEmpty() || hasExplicitRemoved) &&
                                    local.syncStatus == SyncStatus.SYNCED && local.id !in remoteIds && safeId !in remoteIds
                                ) {
                                    BackupManager.recordDeletion(context, "service_reports", local.id, queueForCloud = false)
                                    serviceReportDao.deleteReport(local)
                                }
                            }
                            if (pushOps.isNotEmpty() && !isQuotaCooldownActive()) {
                                val batchResult = runCatching {
                                    com.example.util.DatabaseScalingHelper.commitFirestoreBatches(getFirestore(), pushOps)
                                }
                                if (batchResult.isSuccess) {
                                    if (markSynced.isNotEmpty()) {
                                        serviceReportDao.insertReports(markSynced)
                                        markSynced.forEach { rep ->
                                            com.example.util.DailyDispatchCacheManager.markPhotoSynced(context, rep.id)
                                        }
                                    }
                                    pushTargets.forEach { pushed ->
                                        remoteIds.add(pushed.id)
                                        remoteIds.add(safeFirestoreId(pushed.id, "rep"))
                                    }
                                } else {
                                    val batchErr = batchResult.exceptionOrNull()
                                    if (batchErr is kotlin.coroutines.cancellation.CancellationException) throw batchErr
                                    recordQuotaExhausted(batchErr)
                                    val succeededMarkSynced = mutableListOf<ServiceReport>()
                                    for (rep in pushTargets) {
                                        if (isQuotaCooldownActive()) {
                                            anyPushFailure = true
                                            break
                                        }
                                        val safeId = safeFirestoreId(rep.id, "rep")
                                        val tenant = resolveWriteTenantId(rep.tenantId)
                                        val singleRes = runCatching {
                                            setOperationalDocWithOptionalMirror(uid, "service_reports", safeId, reportToMap(rep, uid), tenant, rawId = rep.id)
                                        }
                                        if (singleRes.isSuccess) {
                                            remoteIds.add(rep.id)
                                            remoteIds.add(safeId)
                                            com.example.util.DailyDispatchCacheManager.markPhotoSynced(context, rep.id)
                                            if (rep.syncStatus != SyncStatus.SYNCED) {
                                                succeededMarkSynced += rep.copy(syncStatus = SyncStatus.SYNCED)
                                            }
                                        } else {
                                            anyPushFailure = true
                                            singleRes.exceptionOrNull()?.let { ex ->
                                                if (ex is kotlin.coroutines.cancellation.CancellationException) throw ex
                                                recordQuotaExhausted(ex)
                                            }
                                        }
                                    }
                                    if (succeededMarkSynced.isNotEmpty()) {
                                        serviceReportDao.insertReports(succeededMarkSynced)
                                    }
                                }
                            }
                            if (!anyPushFailure) {
                                BackupManager.replaceCloudConfirmedIds(context, uid, "service_reports", remoteIds)
                            } else if (remoteIds.isNotEmpty()) {
                                BackupManager.addCloudConfirmedIds(context, uid, "service_reports", remoteIds)
                            }
                            deduplicateServiceReports(awaitCloud = false)
                        }
                        updatePendingSyncCount()
                        scheduleAutoBackup()
                    }
                }

                userCloudListeners += userRef.collection("route_stops").addSnapshotListener { snap, err ->
                    if (err != null || snap == null) {
                        recordQuotaExhausted(err)
                        return@addSnapshotListener
                    }
                    if (snap.metadata.hasPendingWrites()) return@addSnapshotListener
                    val fromCache = snap.metadata.isFromCache
                    val isAuthoritativeSnapshot = !fromCache && !snap.metadata.hasPendingWrites()
                    val hasExplicitRemoved = snap.documentChanges.any {
                        it.type == com.google.firebase.firestore.DocumentChange.Type.REMOVED
                    }
                    scope.launch {
                        val changed = applyRemoteRouteStopSnapshotDocs(
                            docs = snap.documents,
                            uid = uid,
                            fromCache = fromCache,
                            isAuthoritativeSnapshot = isAuthoritativeSnapshot,
                            hasExplicitRemoved = hasExplicitRemoved,
                            pushTargetCollection = userRef.collection("route_stops")
                        )
                        if (changed || isAuthoritativeSnapshot) {
                            refreshDailyDispatchCache()
                            updatePendingSyncCount()
                            scheduleAutoBackup()
                        }
                    }
                }

                userCloudListeners += userRef.collection("chemicals").addSnapshotListener { snap, err ->
                    if (err != null || snap == null) {
                        recordQuotaExhausted(err)
                        return@addSnapshotListener
                    }
                    if (snap.metadata.hasPendingWrites()) return@addSnapshotListener
                    val fromCache = snap.metadata.isFromCache
                    val isAuthoritativeSnapshot = !fromCache && !snap.metadata.hasPendingWrites()
                    scope.launch {
                        val prevConfirmed = BackupManager.getConfirmedCloudIds(context, uid, "chemicals")
                        val remoteIds = mutableSetOf<String>()
                        val remoteTsById = mutableMapOf<String, Long>()
                        var anyPushFailure = false
                        var suppressedChemListenerCount = 0
                        for (doc in snap.documents) {
                            val id = doc.getString("id") ?: doc.id
                            remoteIds.add(id)
                            remoteIds.add(doc.id)
                            val remoteMod = maxOf(doc.getLong("lastRestocked") ?: 0L, doc.getLong("lastModified") ?: 0L)
                            remoteTsById[id] = remoteMod
                            remoteTsById[doc.id] = remoteMod
                            if (SyncTimestampPolicy.isDeletedByTombstone(BackupManager.getDeletedTimestamp(context, "chemicals", id), remoteMod)) {
                                suppressedChemListenerCount++
                            }
                        }
                        if (isAuthoritativeSnapshot) {
                            lastObservedCloudChemicalsCount = snap.size()
                            lastSuppressedCloudChemicalsCount = suppressedChemListenerCount
                        }
                        for (change in snap.documentChanges) {
                            val doc = change.document
                            val id = doc.getString("id") ?: doc.id
                            if (change.type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) {
                                val wasConfirmed = id in prevConfirmed || safeFirestoreId(id, "chem") in prevConfirmed
                                if (isAuthoritativeSnapshot && wasConfirmed && !BackupManager.isEntityCloudDirty(context, "chemicals", id)) {
                                    BackupManager.recordDeletion(context, "chemicals", id, queueForCloud = false)
                                    chemicalDao.getChemicalById(id)?.let { chemicalDao.deleteChemical(it) }
                                }
                            } else {
                                val remoteMod = maxOf(doc.getLong("lastRestocked") ?: 0L, doc.getLong("lastModified") ?: 0L)
                                val delTs = BackupManager.getDeletedTimestamp(context, "chemicals", id)
                                if (SyncTimestampPolicy.isDeletedByTombstone(delTs, remoteMod)) continue
                                val existing = chemicalDao.getChemicalById(id)
                                val isDirty = BackupManager.isEntityCloudDirty(context, "chemicals", id)
                                if (!SyncTimestampPolicy.shouldAdoptIncoming(
                                        localTs = existing?.lastRestocked,
                                        incomingTs = remoteMod,
                                        localUnsynced = isDirty,
                                        fromCache = fromCache
                                    )
                                ) continue
                                BackupManager.clearEntityCloudDirty(context, "chemicals", id)
                                chemicalDao.insertChemical(
                                    ChemicalEntity(
                                        id = id,
                                        tenantId = doc.getString("tenantId")?.takeIf { it.isNotBlank() } ?: com.example.data.model.TenantConstants.FOUNDING_TENANT_ID,
                                        name = doc.getString("name") ?: "Chemical",
                                        category = doc.getString("category") ?: "General",
                                        quantity = doc.getDouble("quantity") ?: 0.0,
                                        unit = doc.getString("unit") ?: "Gallons",
                                        reorderThreshold = doc.getDouble("reorderThreshold") ?: 2.0,
                                        location = doc.getString("location") ?: "Truck #1",
                                        unitCost = (doc.getDouble("unitCost") ?: existing?.unitCost ?: 0.0).coerceAtLeast(0.0),
                                        lastRestocked = SyncTimestampPolicy.effectiveIncomingTimestamp(remoteMod, existing?.lastRestocked)
                                    )
                                )
                            }
                        }
                        if (isAuthoritativeSnapshot) {
                            for (local in chemicalDao.getAllChemicalsList()) {
                                val safeId = safeFirestoreId(local.id, "chem")
                                val delTs = BackupManager.getDeletedTimestamp(context, "chemicals", local.id)
                                if (SyncTimestampPolicy.isDeletedByTombstone(delTs, local.lastRestocked)) {
                                    chemicalDao.deleteChemical(local)
                                    BackupManager.clearEntityCloudDirty(context, "chemicals", local.id)
                                    BackupManager.removeCloudConfirmedId(context, "chemicals", local.id, uid)
                                    BackupManager.removeCloudConfirmedId(context, "chemicals", safeId, uid)
                                    continue
                                }
                                val isDirty = BackupManager.isEntityCloudDirty(context, "chemicals", local.id)
                                val remoteTs = remoteTsById[local.id] ?: remoteTsById[safeId]
                                val wasConfirmed = local.id in prevConfirmed || safeId in prevConfirmed
                                val shouldPush = if (remoteTs != null) {
                                    SyncTimestampPolicy.shouldPushLocalToRemote(
                                        localTs = local.lastRestocked,
                                        remoteTs = remoteTs,
                                        localUnsynced = isDirty
                                    )
                                } else {
                                    !wasConfirmed || isDirty || !SyncTimestampPolicy.isSeededOrDefault(local.lastRestocked)
                                }
                                if (shouldPush && !isQuotaCooldownActive() && (!wasConfirmed || shouldAllowListenerReconcilePush(
                                        key = "listener:chemicals:$safeId",
                                        fingerprint = "${local.lastRestocked}:${remoteTs ?: 0L}",
                                        cooldownMs = 60_000L
                                    ))
                                ) {
                                    val pushRes = runCatching {
                                        val tenant = resolveWriteTenantId(local.tenantId)
                                        setOperationalDocWithOptionalMirror(uid, "chemicals", safeId, chemicalToMap(local.copy(tenantId = tenant), uid), tenant, rawId = local.id)
                                        BackupManager.clearEntityCloudDirty(context, "chemicals", local.id)
                                    }
                                    if (pushRes.isSuccess) {
                                        remoteIds.add(local.id)
                                        remoteIds.add(safeId)
                                    } else {
                                        anyPushFailure = true
                                        pushRes.exceptionOrNull()?.let { ex ->
                                            if (ex is kotlin.coroutines.cancellation.CancellationException) throw ex
                                            recordQuotaExhausted(ex)
                                        }
                                    }
                                }
                            }
                            if (!anyPushFailure) {
                                BackupManager.replaceCloudConfirmedIds(context, uid, "chemicals", remoteIds)
                            } else if (remoteIds.isNotEmpty()) {
                                BackupManager.addCloudConfirmedIds(context, uid, "chemicals", remoteIds)
                            }
                        }
                        updatePendingSyncCount()
                        scheduleAutoBackup()
                    }
                }

                userCloudListeners += userRef.collection("technicians").addSnapshotListener { snap, err ->
                    if (err != null || snap == null) {
                        recordQuotaExhausted(err)
                        return@addSnapshotListener
                    }
                    if (snap.metadata.hasPendingWrites()) return@addSnapshotListener
                    val fromCache = snap.metadata.isFromCache
                    val isAuthoritativeSnapshot = !fromCache && !snap.metadata.hasPendingWrites()
                    scope.launch {
                        val prevConfirmed = BackupManager.getConfirmedCloudIds(context, uid, "technicians")
                        val remoteIds = mutableSetOf<String>()
                        val remoteTsById = mutableMapOf<String, Long>()
                        var anyPushFailure = false
                        for (doc in snap.documents) {
                            val parsed = parseTechnicianDoc(doc)
                            remoteIds.add(parsed.id)
                            remoteIds.add(doc.id)
                            remoteTsById[parsed.id] = parsed.lastModified
                            remoteTsById[doc.id] = parsed.lastModified
                        }
                        for (change in snap.documentChanges) {
                            val doc = change.document
                            val tech = parseTechnicianDoc(doc)
                            if (change.type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) {
                                val wasConfirmed = tech.id in prevConfirmed || safeFirestoreId(tech.id, "tech") in prevConfirmed
                                if (isAuthoritativeSnapshot && wasConfirmed && !BackupManager.isEntityCloudDirty(context, "technicians", tech.id)) {
                                    BackupManager.recordDeletion(context, "technicians", tech.id, queueForCloud = false)
                                    technicianDao.getTechnicianById(tech.id)?.let { technicianDao.deleteTechnician(it) }
                                }
                            } else {
                                val delTs = BackupManager.getDeletedTimestamp(context, "technicians", tech.id)
                                if (SyncTimestampPolicy.isDeletedByTombstone(delTs, tech.lastModified)) continue
                                val existing = technicianDao.getTechnicianById(tech.id)
                                val isDirty = BackupManager.isEntityCloudDirty(context, "technicians", tech.id)
                                if (!SyncTimestampPolicy.shouldAdoptIncoming(
                                        localTs = existing?.lastModified,
                                        incomingTs = tech.lastModified,
                                        localUnsynced = isDirty,
                                        fromCache = fromCache
                                    )
                                ) continue
                                BackupManager.clearEntityCloudDirty(context, "technicians", tech.id)
                                val effectiveMod = SyncTimestampPolicy.effectiveIncomingTimestamp(tech.lastModified, existing?.lastModified)
                                val mergedTech = if (existing != null && SyncTimestampPolicy.isSeededOrDefault(tech.lastModified)) {
                                    tech.copy(
                                        homeAddress = tech.homeAddress.ifBlank { existing.homeAddress },
                                        startLat = tech.startLat ?: existing.startLat,
                                        startLon = tech.startLon ?: existing.startLon,
                                        lastModified = effectiveMod
                                    )
                                } else {
                                    tech.copy(lastModified = effectiveMod)
                                }
                                technicianDao.insertTechnician(mergedTech)
                            }
                        }
                        if (isAuthoritativeSnapshot) {
                            for (local in technicianDao.getAllTechniciansDirect()) {
                                val safeId = safeFirestoreId(local.id, "tech")
                                val delTs = BackupManager.getDeletedTimestamp(context, "technicians", local.id)
                                if (SyncTimestampPolicy.isDeletedByTombstone(delTs, local.lastModified)) {
                                    technicianDao.deleteTechnician(local)
                                    BackupManager.clearEntityCloudDirty(context, "technicians", local.id)
                                    BackupManager.removeCloudConfirmedId(context, "technicians", local.id, uid)
                                    BackupManager.removeCloudConfirmedId(context, "technicians", safeId, uid)
                                    continue
                                }
                                val isDirty = BackupManager.isEntityCloudDirty(context, "technicians", local.id)
                                val remoteTs = remoteTsById[local.id] ?: remoteTsById[safeId]
                                val wasConfirmed = local.id in prevConfirmed || safeId in prevConfirmed
                                val shouldPush = if (remoteTs != null) {
                                    SyncTimestampPolicy.shouldPushLocalToRemote(
                                        localTs = local.lastModified,
                                        remoteTs = remoteTs,
                                        localUnsynced = isDirty
                                    )
                                } else {
                                    !wasConfirmed || isDirty || !SyncTimestampPolicy.isSeededOrDefault(local.lastModified)
                                }
                                if (shouldPush && !isQuotaCooldownActive() && (!wasConfirmed || shouldAllowListenerReconcilePush(
                                        key = "listener:technicians:$safeId",
                                        fingerprint = "${local.lastModified}:${remoteTs ?: 0L}",
                                        cooldownMs = 60_000L
                                    ))
                                ) {
                                    val pushRes = runCatching {
                                        val tenant = resolveWriteTenantId(local.tenantId)
                                        setOperationalDocWithOptionalMirror(uid, "technicians", safeId, technicianToMap(local.copy(tenantId = tenant), uid), tenant, rawId = local.id)
                                        BackupManager.clearEntityCloudDirty(context, "technicians", local.id)
                                    }
                                    if (pushRes.isSuccess) {
                                        remoteIds.add(local.id)
                                        remoteIds.add(safeId)
                                    } else {
                                        anyPushFailure = true
                                        pushRes.exceptionOrNull()?.let { ex ->
                                            if (ex is kotlin.coroutines.cancellation.CancellationException) throw ex
                                            recordQuotaExhausted(ex)
                                        }
                                    }
                                }
                            }
                            if (!anyPushFailure) {
                                BackupManager.replaceCloudConfirmedIds(context, uid, "technicians", remoteIds)
                            } else if (remoteIds.isNotEmpty()) {
                                BackupManager.addCloudConfirmedIds(context, uid, "technicians", remoteIds)
                            }
                        }
                        updatePendingSyncCount()
                        scheduleAutoBackup()
                    }
                }

                userCloudListeners += userRef.collection("water_chemistry_readings").addSnapshotListener { snap, err ->
                    if (err != null || snap == null) {
                        recordQuotaExhausted(err)
                        return@addSnapshotListener
                    }
                    if (snap.metadata.hasPendingWrites()) return@addSnapshotListener
                    val fromCache = snap.metadata.isFromCache
                    val isAuthoritativeSnapshot = !fromCache && !snap.metadata.hasPendingWrites()
                    scope.launch {
                        val prevConfirmed = BackupManager.getConfirmedCloudIds(context, uid, "water_chemistry_readings")
                        val remoteIds = mutableSetOf<String>()
                        val remoteTsById = mutableMapOf<String, Long>()
                        val remoteDocById = mutableMapOf<String, DocumentSnapshot>()
                        var anyPushFailure = false
                        for (doc in snap.documents) {
                            val reading = doc.toObject(
                                com.example.data.model.WaterChemistryReading::class.java,
                                com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            ) ?: continue
                            val docId = doc.id
                            remoteIds.add(docId)
                            remoteDocById[docId] = doc
                            val ts = maxOf(
                                doc.getLong("lastModified") ?: 0L,
                                doc.getLong("updatedAtMillis") ?: 0L,
                                reading.updatedAt?.toDate()?.time ?: 0L,
                                reading.createdAt?.toDate()?.time ?: 0L
                            )
                            remoteTsById[docId] = ts
                            val delTs = BackupManager.getDeletedTimestamp(context, "water_chemistry_readings", docId)
                            if (SyncTimestampPolicy.isDeletedByTombstone(delTs, ts)) continue
                            val existing = waterChemistryDao.getReadingById(docId)
                            if (existing != null && waterReadingMatchesRemote(existing, doc)) {
                                if (existing.syncStatus != SyncStatus.SYNCED || (ts > 0L && existing.lastModified != ts)) {
                                    waterChemistryDao.markSyncStatus(existing.id, SyncStatus.SYNCED, if (ts > 0L) ts else existing.lastModified)
                                }
                                continue
                            }
                            if (!SyncTimestampPolicy.shouldAdoptIncoming(
                                    localTs = existing?.lastModified,
                                    incomingTs = ts,
                                    localUnsynced = existing != null && existing.syncStatus != SyncStatus.SYNCED,
                                    fromCache = fromCache
                                )
                            ) continue
                            waterChemistryDao.insertReading(
                                reading.toEntity(
                                    overrideId = docId,
                                    overrideUserId = reading.userId.ifBlank { uid },
                                    syncStatus = SyncStatus.SYNCED,
                                    lastModified = if (ts > 0L) ts else SyncTimestampPolicy.effectiveIncomingTimestamp(ts, existing?.lastModified)
                                )
                            )
                        }
                        if (isAuthoritativeSnapshot && !isQuotaCooldownActive()) {
                            for (local in waterChemistryDao.getAllReadingsDirect()) {
                                if (isQuotaCooldownActive()) break
                                val safeId = safeFirestoreId(local.id, "chem")
                                val delTs = BackupManager.getDeletedTimestamp(context, "water_chemistry_readings", local.id)
                                if (SyncTimestampPolicy.isDeletedByTombstone(delTs, local.lastModified)) {
                                    waterChemistryDao.deleteReadingById(local.id)
                                    BackupManager.removeCloudConfirmedId(context, "water_chemistry_readings", local.id, uid)
                                    BackupManager.removeCloudConfirmedId(context, "water_chemistry_readings", safeId, uid)
                                    continue
                                }
                                val remoteTs = remoteTsById[local.id] ?: remoteTsById[safeId]
                                val remoteDoc = remoteDocById[local.id] ?: remoteDocById[safeId]
                                if (remoteDoc != null && waterReadingMatchesRemote(local, remoteDoc)) {
                                    val alignedTs = if ((remoteTs ?: 0L) > 0L) remoteTs!! else local.lastModified
                                    if (local.syncStatus != SyncStatus.SYNCED || local.lastModified != alignedTs) {
                                        waterChemistryDao.markSyncStatus(local.id, SyncStatus.SYNCED, alignedTs)
                                    }
                                    continue
                                }
                                val wasConfirmed = local.id in prevConfirmed || safeId in prevConfirmed
                                val shouldPush = if (remoteTs != null) {
                                    (local.syncStatus != SyncStatus.SYNCED || local.lastModified > remoteTs + 15_000L) &&
                                        SyncTimestampPolicy.shouldPushLocalToRemote(
                                            local.lastModified,
                                            remoteTs,
                                            local.syncStatus != SyncStatus.SYNCED
                                        )
                                } else {
                                    !wasConfirmed || local.syncStatus != SyncStatus.SYNCED
                                }
                                if (shouldPush && (!wasConfirmed || shouldAllowListenerReconcilePush(
                                        key = "listener:water_chemistry_readings:$safeId",
                                        fingerprint = "${local.ph}:${local.freeChlorine}:${local.totalAlkalinity}:${local.notes.hashCode()}",
                                        cooldownMs = 120_000L
                                    ))
                                ) {
                                    val pushRes = runCatching {
                                        pushWaterReadingDoc(operationalCollectionRef(uid, "water_chemistry_readings"), uid, local, existsRemotely = remoteTs != null)
                                        if (local.syncStatus != SyncStatus.SYNCED) {
                                            waterChemistryDao.markSyncStatus(local.id, SyncStatus.SYNCED, local.lastModified)
                                        }
                                        BackupManager.addCloudConfirmedIds(context, uid, "water_chemistry_readings", listOf(local.id, safeId))
                                    }
                                    if (pushRes.isSuccess) {
                                        remoteIds.add(local.id)
                                        remoteIds.add(safeId)
                                    } else {
                                        anyPushFailure = true
                                        pushRes.exceptionOrNull()?.let { ex ->
                                            if (ex is kotlin.coroutines.cancellation.CancellationException) throw ex
                                            recordQuotaExhausted(ex)
                                        }
                                    }
                                }
                            }
                            if (!anyPushFailure) {
                                BackupManager.replaceCloudConfirmedIds(context, uid, "water_chemistry_readings", remoteIds)
                            } else if (remoteIds.isNotEmpty()) {
                                BackupManager.addCloudConfirmedIds(context, uid, "water_chemistry_readings", remoteIds)
                            }
                        }
                        scheduleAutoBackup()
                    }
                }

                userCloudListeners += userRef.collection("backups").document("desktop_state")
                    .addSnapshotListener { snap, err ->
                        if (err != null || snap == null) {
                            recordQuotaExhausted(err)
                            return@addSnapshotListener
                        }
                        if (snap.metadata.hasPendingWrites()) return@addSnapshotListener
                        val fromCache = snap.metadata.isFromCache
                        val remoteJson = if (snap.exists()) snap.getString("workOrdersJson") else null
                        val remoteUpdated = if (snap.exists()) snap.getLong("updatedAtMillis") ?: 0L else 0L
                        val remoteNotesJson = if (snap.exists()) snap.getString("routeNotesJson") else null
                        val remoteNotesUpdated = if (snap.exists()) (snap.getLong("routeNotesUpdatedAt") ?: remoteUpdated) else 0L
                        val remoteDeletedWoIds = if (snap.exists()) {
                            (snap.get("deletedWorkOrderIds") as? List<*>)
                                ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                                .orEmpty()
                        } else emptyList()
                        scope.launch {
                            val localUpdated = prefs.getLong("desktop_work_orders_updated_at", 0L)
                            val localJson = prefs.getString("desktop_work_orders", null)
                            ingestRemoteWorkOrderTombstones(
                                remoteDeletedIds = remoteDeletedWoIds,
                                remoteUpdatedAt = remoteUpdated,
                                localOrders = WorkOrderJsonCodec.fromJsonArrayString(localJson)
                            )
                            if (remoteJson != null) {
                                val mergedList = mergeWorkOrdersJsonById(localJson, remoteJson)
                                val mergedJson = WorkOrderJsonCodec.toJsonArrayString(mergedList)
                                val safeCloudWorkOrdersJson = com.example.util.DatabaseScalingHelper
                                    .sanitizeWorkOrdersJsonForCloud(mergedJson)
                                val canonicalRemoteWorkOrdersJson = canonicalizeWorkOrdersJsonForCloudCompare(remoteJson)
                                val localDeletedWoIds = BackupManager.getRecentDeletedIds(context, "work_orders", 200)
                                val deletedIdsDiffer = localDeletedWoIds.toSet() != remoteDeletedWoIds.toSet()
                                val effectiveUpdated = maxOf(localUpdated, remoteUpdated)
                                if (mergedJson != (localJson ?: "[]") || _workOrders.value != mergedList) {
                                    prefs.edit()
                                        .putString("desktop_work_orders", mergedJson)
                                        .putLong("desktop_work_orders_updated_at", effectiveUpdated)
                                        .commit()
                                    _workOrders.value = mergedList
                                    BackupManager.bumpRevision(context, maxOf(effectiveUpdated, System.currentTimeMillis()))
                                    scheduleAutoBackup()
                                }
                                val woDirty = prefs.getBoolean(KEY_WORK_ORDERS_CLOUD_DIRTY, false)
                                val woDiffers = safeCloudWorkOrdersJson != canonicalRemoteWorkOrdersJson
                                if (!fromCache && (woDiffers || deletedIdsDiffer || woDirty) &&
                                    shouldAllowListenerReconcilePush(
                                        key = "desktop_state:work_orders",
                                        fingerprint = "${safeCloudWorkOrdersJson.hashCode()}:${safeCloudWorkOrdersJson.length}:${localDeletedWoIds.size}"
                                    )
                                ) {
                                    val pushTs = maxOf(effectiveUpdated, System.currentTimeMillis())
                                    runCatching {
                                        userRef.collection("backups").document("desktop_state")
                                            .set(
                                                mapOf(
                                                    "workOrdersJson" to safeCloudWorkOrdersJson,
                                                    "deletedWorkOrderIds" to localDeletedWoIds,
                                                    "updatedAtMillis" to pushTs,
                                                    "userId" to uid
                                                ),
                                                SetOptions.merge()
                                            ).awaitResult()
                                        prefs.edit()
                                            .putLong("desktop_work_orders_updated_at", pushTs)
                                            .putBoolean(KEY_WORK_ORDERS_CLOUD_DIRTY, false)
                                            .commit()
                                    }.onFailure { recordQuotaExhausted(it) }
                                }
                                _workOrdersSyncState.value = buildWorkOrdersSyncState(
                                    orders = mergedList,
                                    source = WorkOrdersSyncSource.LOCAL_AND_CLOUD,
                                    lastSyncedAtMillis = maxOf(effectiveUpdated, System.currentTimeMillis()),
                                    isSyncing = false,
                                    lastError = null
                                )
                            }
                            val localNotesUpdated = prefs.getLong("desktop_route_notes_updated_at", 0L)
                            val localNotesJson = prefs.getString("desktop_route_notes", null)
                            if (remoteNotesJson != null) {
                                val mergedNotes = mergeRouteNotesJsonById(localNotesJson, remoteNotesJson)
                                val mergedNotesJson = com.example.data.model.RouteStatusNoteJsonCodec.toJsonArrayString(mergedNotes)
                                val canonicalRemoteNotesJson = canonicalizeRouteNotesJsonForCloudCompare(remoteNotesJson)
                                val effectiveNotesUpdated = maxOf(localNotesUpdated, remoteNotesUpdated)
                                if (mergedNotesJson != (localNotesJson ?: "[]") || _routeNotes.value != mergedNotes) {
                                    prefs.edit()
                                        .putString("desktop_route_notes", mergedNotesJson)
                                        .putLong("desktop_route_notes_updated_at", effectiveNotesUpdated)
                                        .commit()
                                    _routeNotes.value = mergedNotes
                                    BackupManager.bumpRevision(context, maxOf(effectiveNotesUpdated, System.currentTimeMillis()))
                                    scheduleAutoBackup()
                                }
                                val notesDirty = prefs.getBoolean(KEY_ROUTE_NOTES_CLOUD_DIRTY, false)
                                val notesDiffers = mergedNotesJson != canonicalRemoteNotesJson
                                if (!fromCache && (notesDiffers || notesDirty) &&
                                    shouldAllowListenerReconcilePush(
                                        key = "desktop_state:route_notes",
                                        fingerprint = "${mergedNotesJson.hashCode()}:${mergedNotesJson.length}"
                                    )
                                ) {
                                    val pushTs = maxOf(effectiveNotesUpdated, System.currentTimeMillis())
                                    runCatching {
                                        userRef.collection("backups").document("desktop_state")
                                            .set(
                                                mapOf(
                                                    "routeNotesJson" to mergedNotesJson,
                                                    "routeNotesUpdatedAt" to pushTs,
                                                    "updatedAtMillis" to pushTs,
                                                    "userId" to uid
                                                ),
                                                SetOptions.merge()
                                            ).awaitResult()
                                        prefs.edit()
                                            .putLong("desktop_route_notes_updated_at", pushTs)
                                            .putBoolean(KEY_ROUTE_NOTES_CLOUD_DIRTY, false)
                                            .commit()
                                    }.onFailure { recordQuotaExhausted(it) }
                                }
                            }
                        }
                    }
                userCloudListeners += userRef.collection("route_dispatch").addSnapshotListener { snap, err ->
                    if (err != null || snap == null) return@addSnapshotListener
                    val fromCache = snap.metadata.isFromCache
                    scope.launch {
                        for (doc in snap.documents) {
                            val docTenant = doc.getString("tenantId")?.takeIf { it.isNotBlank() } ?: currentTenant
                            val day = doc.getString("dayOfWeek") ?: continue
                            val techId = doc.getString("technicianId") ?: "ALL"
                            val techName = doc.getString("technicianName").orEmpty()
                            val rev = doc.getLong("revision") ?: 0L
                            if (rev > 0L) {
                                bumpRouteRevision(day, techId, rev, docTenant)
                                if (techName.isNotBlank()) {
                                    bumpRouteRevision(day, techName, rev, docTenant)
                                }
                            }
                        }
                        if (!fromCache && getQueuedDispatchOperations().isEmpty()) {
                            _dispatchSyncState.value = DispatchSyncState.CLOUD_CONFIRMED
                        }
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "User cloud listeners notice: ${e.message}")
            }
        }
    }

    private fun listenToCompanyParameters(explicitUid: String? = null) {
        val uid = explicitUid?.takeIf { it.isNotBlank() } ?: currentFirebaseUidOrNull() ?: return
        scope.launch {
            syncCompanyParametersFromCloud()
            try {
                val registration = getFirestore().collection("users")
                    .document(uid)
                    .collection("settings")
                    .document("chemical_parameters")
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) {
                            Log.d(TAG, "Company parameters listener notice: ${error.message}")
                            return@addSnapshotListener
                        }
                        if (snapshot != null && snapshot.exists()) {
                            val data = snapshot.data
                            if (data != null) {
                                val remoteParams = CompanyChemicalParameters.fromMap(data)
                                val fromCache = snapshot.metadata.isFromCache
                                val shouldPushLocal = reconcileCompanyParametersWithRemote(
                                    remoteParams = remoteParams,
                                    fromCache = fromCache
                                )
                                if (shouldPushLocal && !fromCache) {
                                    scope.launch {
                                        runCatching { syncCompanyParametersFromCloud() }
                                    }
                                }
                            }
                        }
                    }
                synchronized(listenerLock) {
                    runCatching { companyParamsListener?.remove() }
                    companyParamsListener = registration
                }
            } catch (e: Exception) {
                Log.d(TAG, "Realtime listener not attached: ${e.message}")
            }
        }
    }

    private fun canonicalizeWorkOrdersJsonForCloudCompare(rawJson: String?): String {
        val parsed = WorkOrderJsonCodec.fromJsonArrayString(rawJson)
            .sortedWith(compareByDescending<WorkOrder> { it.createdAt }.thenBy { it.id })
        val encoded = WorkOrderJsonCodec.toJsonArrayString(parsed)
        return com.example.util.DatabaseScalingHelper.sanitizeWorkOrdersJsonForCloud(encoded)
    }

    private fun canonicalizeRouteNotesJsonForCloudCompare(rawJson: String?): String {
        val parsed = com.example.data.model.RouteStatusNoteJsonCodec.fromJsonArrayString(rawJson)
            .sortedWith(compareByDescending<com.example.data.model.RouteStatusNote> { it.createdAtMillis }.thenBy { it.id })
        return com.example.data.model.RouteStatusNoteJsonCodec.toJsonArrayString(parsed)
    }

    private companion object {
        const val KEY_INITIAL_SEED_DONE = "initial_seed_completed"
        const val KEY_LAST_APP_VERSION = "last_reconciled_app_version_code"
        const val KEY_LAST_BILLING_CLOUD_SYNC_VERSION = "last_billing_cloud_sync_version_code"
        const val KEY_DAILY_POOL_TARGET = "weekly_daily_pool_target"
        const val KEY_WEEKLY_TARGET_MODE = "weekly_target_mode"
        const val KEY_INCLUDE_SATURDAY_TARGET = "weekly_include_saturday"
        const val KEY_WORK_ORDERS_CLOUD_DIRTY = "desktop_work_orders_cloud_dirty"
        const val KEY_ROUTE_NOTES_CLOUD_DIRTY = "desktop_route_notes_cloud_dirty"
        const val KEY_COMPANY_PARAMS_CLOUD_DIRTY = "company_parameters_cloud_dirty"
        const val KEY_LAST_SUCCESSFUL_SYNC_TS = "last_successful_sync_ts"
        const val KEY_PENDING_ROUTE_REORDERS = "pending_route_reorders_v1"
        const val KEY_DISPATCH_CONFLICTS = "dispatch_route_conflicts_v1"
    }
}
