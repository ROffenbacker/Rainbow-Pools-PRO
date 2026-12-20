package com.example.util

import android.content.Context
import com.example.data.model.CompanyBranding
import com.example.data.model.TenantConstants
import com.example.data.model.TenantMembership
import com.example.data.model.TenantProfile
import com.example.data.model.TenantRole
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Manages the active company tenant context, subscription profile, and white-label branding configuration.
 *
 * Always defaults to the founding Rainbow Pools tenant (`tenant_rainbow_pools`) so
 * existing Rainbow Pools production installations continue operating seamlessly with
 * zero disruption while multi-company accounts can switch isolated contexts safely.
 */
class TenantContextManager(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _activeTenantId = MutableStateFlow(loadStoredTenantId())
    val activeTenantId: StateFlow<String> = _activeTenantId.asStateFlow()

    private val _activeBranding = MutableStateFlow(loadStoredBranding(_activeTenantId.value))
    val activeBranding: StateFlow<CompanyBranding> = _activeBranding.asStateFlow()

    private val _activeRole = MutableStateFlow(loadStoredRole())
    val activeRole: StateFlow<TenantRole> = _activeRole.asStateFlow()

    private val _availableMemberships = MutableStateFlow(loadStoredMemberships())
    val availableMemberships: StateFlow<List<TenantMembership>> = _availableMemberships.asStateFlow()

    private val _activeTenantProfile = MutableStateFlow(loadStoredProfile(_activeTenantId.value))
    val activeTenantProfile: StateFlow<TenantProfile> = _activeTenantProfile.asStateFlow()

    fun currentTenantId(): String = _activeTenantId.value.ifBlank { TenantConstants.FOUNDING_TENANT_ID }

    fun hasActiveMembership(tenantId: String): Boolean {
        val safeTenantId = sanitizeTenantId(tenantId)
        return _availableMemberships.value.any {
            sanitizeTenantId(it.tenantId) == safeTenantId && it.isActiveMembership()
        }
    }

    fun switchTenant(
        tenantId: String,
        role: TenantRole? = null,
        branding: CompanyBranding? = null,
        profile: TenantProfile? = null
    ) {
        val safeTenantId = sanitizeTenantId(tenantId)
        val membership = _availableMemberships.value.firstOrNull {
            sanitizeTenantId(it.tenantId) == safeTenantId
        }
        val resolvedRole = role
            ?: membership?.takeIf { it.isActiveMembership() }?.resolvedRole()
            ?: TenantRole.FIELD_TECHNICIAN
        val rawBranding = branding ?: membership?.branding ?: loadStoredBranding(safeTenantId)
        val resolvedBranding = CompanyBranding.fromJson(rawBranding.toJson())
        val resolvedProfile = profile ?: loadStoredProfile(
            tenantId = safeTenantId,
            fallbackName = membership?.companyName ?: resolvedBranding.companyName,
            fallbackBranding = resolvedBranding
        )
        prefs.edit()
            .putString(KEY_ACTIVE_TENANT_ID, safeTenantId)
            .putString(KEY_ACTIVE_ROLE, resolvedRole.name)
            .putString(brandingKey(safeTenantId), resolvedBranding.toJson().toString())
            .putString(profileKey(safeTenantId), resolvedProfile.toJson().toString())
            .apply()
        _activeTenantId.value = safeTenantId
        _activeRole.value = resolvedRole
        _activeBranding.value = resolvedBranding
        _activeTenantProfile.value = resolvedProfile
    }

    fun updateActiveBranding(branding: CompanyBranding) {
        val tenantId = currentTenantId()
        val normalized = CompanyBranding.fromJson(branding.toJson())
        val updatedProfile = _activeTenantProfile.value.copy(
            name = normalized.companyName,
            branding = normalized,
            updatedAt = System.currentTimeMillis()
        )
        prefs.edit()
            .putString(brandingKey(tenantId), normalized.toJson().toString())
            .putString(profileKey(tenantId), updatedProfile.toJson().toString())
            .apply()
        _activeBranding.value = normalized
        _activeTenantProfile.value = updatedProfile
    }

    fun updateTenantProfile(profile: TenantProfile) {
        val safeTenantId = sanitizeTenantId(profile.id)
        val normalized = TenantProfile.fromJson(profile.toJson())
        prefs.edit()
            .putString(profileKey(safeTenantId), normalized.toJson().toString())
            .apply()
        if (safeTenantId == currentTenantId()) {
            _activeTenantProfile.value = normalized
        }
    }

    fun setMemberships(memberships: List<TenantMembership>) {
        val activeOnly = memberships.filter { it.isActiveMembership() && it.tenantId.isNotBlank() }
        val normalized = if (activeOnly.isEmpty()) {
            listOf(defaultFoundingMembership())
        } else {
            activeOnly
        }
        val arr = JSONArray()
        for (m in normalized) {
            arr.put(
                JSONObject().apply {
                    put("tenantId", sanitizeTenantId(m.tenantId))
                    put("userId", m.userId)
                    put("companyName", m.companyName)
                    put("role", m.role)
                    put("status", m.status)
                    put("technicianId", m.technicianId)
                    put("branding", m.branding.toJson())
                    put("updatedAt", m.updatedAt)
                }
            )
        }
        prefs.edit().putString(KEY_MEMBERSHIPS_JSON, arr.toString()).apply()
        _availableMemberships.value = normalized

        // Auto-align active tenant if current selection is no longer in memberships
        val matching = normalized.firstOrNull { it.tenantId == currentTenantId() } ?: normalized.first()
        switchTenant(
            tenantId = matching.tenantId,
            role = matching.resolvedRole(),
            branding = matching.branding
        )
    }

    fun resetToFoundingTenant() {
        switchTenant(
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            role = TenantRole.COMPANY_OWNER,
            branding = CompanyBranding(),
            profile = TenantProfile.foundingDefault()
        )
    }

    private fun loadStoredTenantId(): String {
        return sanitizeTenantId(prefs.getString(KEY_ACTIVE_TENANT_ID, TenantConstants.FOUNDING_TENANT_ID))
    }

    private fun loadStoredRole(): TenantRole {
        return TenantRole.fromString(prefs.getString(KEY_ACTIVE_ROLE, TenantRole.COMPANY_OWNER.name))
    }

    private fun loadStoredBranding(tenantId: String): CompanyBranding {
        val raw = prefs.getString(brandingKey(tenantId), null) ?: return CompanyBranding()
        return runCatching { CompanyBranding.fromJson(JSONObject(raw)) }
            .getOrDefault(CompanyBranding())
    }

    private fun loadStoredProfile(
        tenantId: String,
        fallbackName: String = TenantConstants.FOUNDING_COMPANY_NAME,
        fallbackBranding: CompanyBranding = CompanyBranding()
    ): TenantProfile {
        val safeTenantId = sanitizeTenantId(tenantId)
        val raw = prefs.getString(profileKey(safeTenantId), null)
        if (raw != null) {
            val parsed = runCatching { TenantProfile.fromJson(JSONObject(raw)) }.getOrNull()
            if (parsed != null) return parsed
        }
        return if (safeTenantId == TenantConstants.FOUNDING_TENANT_ID) {
            TenantProfile.foundingDefault()
        } else {
            TenantProfile.trialDefaultFor(safeTenantId, fallbackName, fallbackBranding)
        }
    }

    private fun loadStoredMemberships(): List<TenantMembership> {
        val raw = prefs.getString(KEY_MEMBERSHIPS_JSON, null) ?: return listOf(defaultFoundingMembership())
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val rawTid = obj.optString("tenantId", "").trim()
                    if (rawTid.isBlank()) continue
                    val tid = sanitizeTenantId(rawTid)
                    add(
                        TenantMembership(
                            tenantId = tid,
                            userId = obj.optString("userId", ""),
                            companyName = obj.optString("companyName", TenantConstants.FOUNDING_COMPANY_NAME),
                            role = obj.optString("role", TenantRole.FIELD_TECHNICIAN.name)
                                .ifBlank { TenantRole.FIELD_TECHNICIAN.name },
                            status = obj.optString("status", "SUSPENDED")
                                .ifBlank { "SUSPENDED" },
                            technicianId = obj.optString("technicianId", ""),
                            branding = CompanyBranding.fromJson(obj.optJSONObject("branding")),
                            updatedAt = obj.optLong("updatedAt", 0L)
                        )
                    )
                }
            }.filter { it.isActiveMembership() }.ifEmpty { listOf(defaultFoundingMembership()) }
        }.getOrDefault(listOf(defaultFoundingMembership()))
    }

    private fun defaultFoundingMembership(): TenantMembership = TenantMembership(
        tenantId = TenantConstants.FOUNDING_TENANT_ID,
        companyName = TenantConstants.FOUNDING_COMPANY_NAME,
        role = TenantRole.COMPANY_OWNER.name,
        status = "ACTIVE",
        branding = CompanyBranding()
    )

    private fun brandingKey(tenantId: String): String = "tenant_branding_${sanitizeTenantId(tenantId)}"
    private fun profileKey(tenantId: String): String = "tenant_profile_${sanitizeTenantId(tenantId)}"

    companion object {
        private const val PREFS_NAME = "tenant_context_prefs"
        private const val KEY_ACTIVE_TENANT_ID = "active_tenant_id"
        private const val KEY_ACTIVE_ROLE = "active_tenant_role"
        private const val KEY_MEMBERSHIPS_JSON = "tenant_memberships_json"

        fun sanitizeTenantId(raw: String?): String {
            val cleaned = raw?.trim().orEmpty()
                .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                .take(64)
            return cleaned.ifBlank { TenantConstants.FOUNDING_TENANT_ID }
        }
    }
}
