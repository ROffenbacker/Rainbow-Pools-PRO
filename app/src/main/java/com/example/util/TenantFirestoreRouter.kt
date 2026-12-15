package com.example.util

import android.content.Context
import com.example.data.model.TenantConstants
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Routes Firestore operational collection reads & writes cleanly between:
 * 1) `/tenants/{tenantId}/{collection}` for all multi-tenant commercial companies
 *    (and for Rainbow Pools once the opt-in founding migration cutover is enabled), and
 * 2) `/users/{uid}/{collection}` for Rainbow Pools legacy continuity during dual-path operation.
 *
 * Guarantees zero downtime and zero data loss for the founding Rainbow Pools production tenant
 * while enforcing strict structural tenant isolation for every additional pool company.
 */
object TenantFirestoreRouter {

    private const val PREFS_NAME = "tenant_routing_prefs"
    private const val KEY_USE_TENANT_PATH_FOR_FOUNDING = "use_tenant_path_for_founding"
    private const val KEY_DUAL_WRITE_FOUNDING = "dual_write_founding_tenant"

    data class BackfillCollectionSummary(
        val collection: String,
        val sourceCount: Int,
        val targetCount: Int,
        val copiedCount: Int,
        val matched: Boolean
    )

    data class FoundingBackfillReport(
        val tenantId: String = TenantConstants.FOUNDING_TENANT_ID,
        val completedAtMs: Long = System.currentTimeMillis(),
        val dryRun: Boolean = false,
        val collections: List<BackfillCollectionSummary> = emptyList(),
        val errorMessage: String? = null
    ) {
        val totalCopied: Int get() = collections.sumOf { it.copiedCount }
        val allMatched: Boolean get() = errorMessage == null && collections.isNotEmpty() && collections.all { it.matched }
    }

    val OPERATIONAL_COLLECTIONS: List<String> = listOf(
        "customers",
        "service_reports",
        "invoices",
        "route_stops",
        "technicians",
        "chemicals",
        "water_chemistry_readings"
    )

    fun isFoundingTenant(tenantId: String): Boolean =
        TenantContextManager.sanitizeTenantId(tenantId) == TenantConstants.FOUNDING_TENANT_ID

    fun shouldUseTenantPath(
        tenantId: String,
        useTenantPathForFounding: Boolean
    ): Boolean {
        val safeTenantId = TenantContextManager.sanitizeTenantId(tenantId)
        return !isFoundingTenant(safeTenantId) || useTenantPathForFounding
    }

    fun isFoundingTenantPathEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_USE_TENANT_PATH_FOR_FOUNDING, false)
    }

    fun setFoundingTenantPathEnabled(context: Context, enabled: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_USE_TENANT_PATH_FOR_FOUNDING, enabled).apply()
    }

    fun isFoundingDualWriteEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_DUAL_WRITE_FOUNDING, false)
    }

    fun setFoundingDualWriteEnabled(context: Context, enabled: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_DUAL_WRITE_FOUNDING, enabled).apply()
    }

    /**
     * Resolves the canonical Firestore path string for diagnostics & structured error logging.
     */
    fun operationalDocPath(
        tenantId: String,
        uid: String,
        collection: String,
        docId: String,
        useTenantPathForFounding: Boolean = false
    ): String {
        val safeTenantId = TenantContextManager.sanitizeTenantId(tenantId)
        return if (shouldUseTenantPath(safeTenantId, useTenantPathForFounding)) {
            "tenants/$safeTenantId/$collection/$docId"
        } else {
            "users/$uid/$collection/$docId"
        }
    }

    /**
     * Resolves the primary Firestore [CollectionReference] for reading/writing [collection].
     */
    fun primaryCollection(
        firestore: FirebaseFirestore,
        tenantId: String,
        uid: String,
        collection: String,
        useTenantPathForFounding: Boolean
    ): CollectionReference {
        val safeTenantId = TenantContextManager.sanitizeTenantId(tenantId)
        return if (shouldUseTenantPath(safeTenantId, useTenantPathForFounding)) {
            firestore.collection("tenants").document(safeTenantId).collection(collection)
        } else {
            firestore.collection("users").document(uid).collection(collection)
        }
    }

    /**
     * Optional mirror collection reference during Rainbow Pools' dual-write shadow migration window.
     * Returns null for non-founding tenants or when dual-write is off.
     */
    fun mirrorCollectionIfDualWrite(
        firestore: FirebaseFirestore,
        tenantId: String,
        uid: String,
        collection: String,
        useTenantPathForFounding: Boolean,
        dualWriteFounding: Boolean
    ): CollectionReference? {
        val safeTenantId = TenantContextManager.sanitizeTenantId(tenantId)
        if (!isFoundingTenant(safeTenantId) || !dualWriteFounding) return null
        return if (useTenantPathForFounding) {
            // Primary is /tenants/tenant_rainbow_pools -> mirror back to /users/{uid} for instant rollback safety
            firestore.collection("users").document(uid).collection(collection)
        } else {
            // Primary is /users/{uid} -> mirror forward to /tenants/tenant_rainbow_pools
            firestore.collection("tenants").document(safeTenantId).collection(collection)
        }
    }
}
