package com.example.util

import android.content.Context
import androidx.compose.runtime.Immutable
import com.example.data.model.TenantConstants
import org.json.JSONObject

@Immutable
data class ServiceReportDraft(
    val customerId: String,
    val tenantId: String,
    val freeChlorine: Double = 3.0,
    val totalChlorine: Double = 3.0,
    val phLevel: Double = 7.4,
    val alkalinity: Int = 100,
    val calciumHardness: Int = 275,
    val cyanuricAcid: Int = 40,
    val saltPpm: Int = 3100,
    val waterTempF: Int = 78,
    val waterClarity: String = "Crystal Clear",
    val liquidChlorineOz: Double = 0.0,
    val muriaticAcidOz: Double = 0.0,
    val trichlorTabs: Int = 0,
    val shockLbs: Double = 0.0,
    val bakingSodaLbs: Double = 0.0,
    val saltLbs: Double = 0.0,
    val algaecideOz: Double = 0.0,
    val filterPsi: Int = 14,
    val flowRateGpm: Double = 0.0,
    val bodyOfWaterId: String = "",
    val filterBackwashed: Boolean = false,
    val skimmersChecked: Boolean = true,
    val pumpBasketChecked: Boolean = true,
    val surfaceSkimmed: Boolean = true,
    val wallsBrushed: Boolean = true,
    val vacuumChecked: Boolean = true,
    val equipmentInspected: Boolean = true,
    val gateLocked: Boolean = true,
    val techNotes: String = "",
    val photoProofLabel: String = "Water clear & gate secured",
    val servicePhotoUri: String? = null,
    val serviceDurationMinutes: Int = 25,
    val visitStartMillis: Long = 0L,
    val savedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Tenant-scoped persistent offline auto-save manager for in-progress Service Reports.
 * Protects field technicians against app termination, navigation interruptions, or signal drops
 * without touching the Room schema.
 */
object ServiceDraftManager {

    private const val PREFS_PREFIX = "rp_service_drafts_v1"
    const val DRAFT_MAX_AGE_MILLIS: Long = 24L * 60L * 60L * 1000L

    private fun prefs(context: Context, tenantId: String) =
        context.getSharedPreferences(
            "${PREFS_PREFIX}_${tenantId.ifBlank { TenantConstants.FOUNDING_TENANT_ID }}",
            Context.MODE_PRIVATE
        )

    fun saveDraft(context: Context, draft: ServiceReportDraft): Long {
        if (draft.customerId.isBlank()) return 0L
        val timestamp = if (draft.savedAtMillis > 0L) draft.savedAtMillis else System.currentTimeMillis()
        val json = JSONObject().apply {
            put("customerId", draft.customerId)
            put("tenantId", draft.tenantId)
            put("freeChlorine", draft.freeChlorine)
            put("totalChlorine", draft.totalChlorine)
            put("phLevel", draft.phLevel)
            put("alkalinity", draft.alkalinity)
            put("calciumHardness", draft.calciumHardness)
            put("cyanuricAcid", draft.cyanuricAcid)
            put("saltPpm", draft.saltPpm)
            put("waterTempF", draft.waterTempF)
            put("waterClarity", draft.waterClarity)
            put("liquidChlorineOz", draft.liquidChlorineOz)
            put("muriaticAcidOz", draft.muriaticAcidOz)
            put("trichlorTabs", draft.trichlorTabs)
            put("shockLbs", draft.shockLbs)
            put("bakingSodaLbs", draft.bakingSodaLbs)
            put("saltLbs", draft.saltLbs)
            put("algaecideOz", draft.algaecideOz)
            put("filterPsi", draft.filterPsi)
            put("flowRateGpm", draft.flowRateGpm)
            put("bodyOfWaterId", draft.bodyOfWaterId)
            put("filterBackwashed", draft.filterBackwashed)
            put("skimmersChecked", draft.skimmersChecked)
            put("pumpBasketChecked", draft.pumpBasketChecked)
            put("surfaceSkimmed", draft.surfaceSkimmed)
            put("wallsBrushed", draft.wallsBrushed)
            put("vacuumChecked", draft.vacuumChecked)
            put("equipmentInspected", draft.equipmentInspected)
            put("gateLocked", draft.gateLocked)
            put("techNotes", draft.techNotes)
            put("photoProofLabel", draft.photoProofLabel)
            put("servicePhotoUri", draft.servicePhotoUri.orEmpty())
            put("serviceDurationMinutes", draft.serviceDurationMinutes)
            put("visitStartMillis", draft.visitStartMillis)
            put("savedAtMillis", timestamp)
        }
        prefs(context, draft.tenantId).edit()
            .putString("draft_${draft.customerId}", json.toString())
            .apply()
        return timestamp
    }

    fun loadDraft(
        context: Context,
        tenantId: String,
        customerId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): ServiceReportDraft? {
        if (customerId.isBlank()) return null
        val raw = prefs(context, tenantId).getString("draft_$customerId", null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val savedAt = obj.optLong("savedAtMillis", 0L)
            if (savedAt <= 0L || (nowMillis - savedAt) > DRAFT_MAX_AGE_MILLIS) {
                clearDraft(context, tenantId, customerId)
                return null
            }
            ServiceReportDraft(
                customerId = obj.optString("customerId", customerId),
                tenantId = obj.optString("tenantId", tenantId),
                freeChlorine = obj.optDouble("freeChlorine", 3.0),
                totalChlorine = obj.optDouble("totalChlorine", 3.0),
                phLevel = obj.optDouble("phLevel", 7.4),
                alkalinity = obj.optInt("alkalinity", 100),
                calciumHardness = obj.optInt("calciumHardness", 275),
                cyanuricAcid = obj.optInt("cyanuricAcid", 40),
                saltPpm = obj.optInt("saltPpm", 3100),
                waterTempF = obj.optInt("waterTempF", 78),
                waterClarity = obj.optString("waterClarity", "Crystal Clear"),
                liquidChlorineOz = obj.optDouble("liquidChlorineOz", 0.0),
                muriaticAcidOz = obj.optDouble("muriaticAcidOz", 0.0),
                trichlorTabs = obj.optInt("trichlorTabs", 0),
                shockLbs = obj.optDouble("shockLbs", 0.0),
                bakingSodaLbs = obj.optDouble("bakingSodaLbs", 0.0),
                saltLbs = obj.optDouble("saltLbs", 0.0),
                algaecideOz = obj.optDouble("algaecideOz", 0.0),
                filterPsi = obj.optInt("filterPsi", 14),
                flowRateGpm = obj.optDouble("flowRateGpm", 0.0),
                bodyOfWaterId = obj.optString("bodyOfWaterId", ""),
                filterBackwashed = obj.optBoolean("filterBackwashed", false),
                skimmersChecked = obj.optBoolean("skimmersChecked", true),
                pumpBasketChecked = obj.optBoolean("pumpBasketChecked", true),
                surfaceSkimmed = obj.optBoolean("surfaceSkimmed", true),
                wallsBrushed = obj.optBoolean("wallsBrushed", true),
                vacuumChecked = obj.optBoolean("vacuumChecked", true),
                equipmentInspected = obj.optBoolean("equipmentInspected", true),
                gateLocked = obj.optBoolean("gateLocked", true),
                techNotes = obj.optString("techNotes", ""),
                photoProofLabel = obj.optString("photoProofLabel", "Water clear & gate secured"),
                servicePhotoUri = obj.optString("servicePhotoUri", "").ifBlank { null },
                serviceDurationMinutes = obj.optInt("serviceDurationMinutes", 25),
                visitStartMillis = obj.optLong("visitStartMillis", 0L),
                savedAtMillis = savedAt
            )
        }.getOrNull()
    }

    fun clearDraft(context: Context, tenantId: String, customerId: String) {
        if (customerId.isBlank()) return
        prefs(context, tenantId).edit().remove("draft_$customerId").apply()
    }

    fun listDraftCustomerIds(context: Context, tenantId: String, nowMillis: Long = System.currentTimeMillis()): Set<String> {
        val all = prefs(context, tenantId).all
        val active = mutableSetOf<String>()
        for ((key, value) in all) {
            if (!key.startsWith("draft_") || value !is String) continue
            val cid = key.removePrefix("draft_")
            if (loadDraft(context, tenantId, cid, nowMillis) != null) {
                active.add(cid)
            }
        }
        return active
    }
}
