package com.example.util

import android.content.Context
import com.example.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

enum class ReleaseChannel(val label: String) {
    PRODUCTION("Production"),
    STAGED_ROLLOUT("Staged Rollout"),
    BETA("Beta / Preview");

    companion object {
        fun fromRaw(raw: String?): ReleaseChannel =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: PRODUCTION
    }
}

/**
 * Centralized feature flag registry controlling incremental rollout, release channel,
 * and safe rollback of platform modules per tenant without altering existing dispatch workflows.
 */
enum class PlatformFeatureFlag(
    val key: String,
    val displayName: String,
    val moduleCode: String,
    val description: String,
    val defaultEnabled: Boolean,
    val releaseStage: String = "GA"
) {
    MODULE_A_BUSINESS_INTELLIGENCE(
        key = "flag_module_a_bi",
        displayName = "Business Intelligence Dashboard",
        moduleCode = "Module A",
        description = "Executive MRR, operating expenses, retention, invoice aging, and customer profitability analytics.",
        defaultEnabled = true,
        releaseStage = "GA"
    ),
    MODULE_B_EQUIPMENT_WORKORDER_LINK(
        key = "flag_module_b_equip_wo",
        displayName = "Equipment & Work Order Integration",
        moduleCode = "Module B",
        description = "Link pool equipment profiles directly to repair work orders and auto-log maintenance history.",
        defaultEnabled = true,
        releaseStage = "GA"
    ),
    MODULE_C_SERVICE_QA(
        key = "flag_module_c_qa",
        displayName = "Service Quality Assurance",
        moduleCode = "Module C",
        description = "Configurable checklists, exception detection, and non-punitive administrator review workflows.",
        defaultEnabled = true,
        releaseStage = "GA"
    ),
    MODULE_D_OPERATIONAL_AUTOMATION(
        key = "flag_module_d_automation",
        displayName = "Operational Automation Engine",
        moduleCode = "Module D",
        description = "Trigger-condition-action workflows with idempotency, retries, authorization gates, and audit logs.",
        defaultEnabled = true,
        releaseStage = "GA"
    ),
    MODULE_E_CENTRAL_AI_GATEWAY(
        key = "flag_module_e_ai_gateway",
        displayName = "Central AI Gateway",
        moduleCode = "Module E",
        description = "Provider-independent AI routing, PII redaction, spending limits, and usage monitoring.",
        defaultEnabled = true,
        releaseStage = "GA"
    ),
    MODULE_C_QA_AI_ASSIST(
        key = "flag_module_c_qa_ai",
        displayName = "QA AI Observation Summaries",
        moduleCode = "Module C (Optional)",
        description = "Advisory AI summaries for QA reviews (never auto-penalizes technicians).",
        defaultEnabled = false,
        releaseStage = "BETA"
    ),
    PHASE4_ENTERPRISE_CONTROL_CENTER(
        key = "flag_phase4_control_center",
        displayName = "Enterprise Control Center",
        moduleCode = "Phase 4 • Module 1",
        description = "Centralized live system health, security posture, Firebase sync, disaster recovery, AI spend, and tenant governance.",
        defaultEnabled = true,
        releaseStage = "GA"
    ),
    PHASE4_CLOUD_INDEPENDENT_PORTAL(
        key = "flag_phase4_cloud_portal",
        displayName = "Cloud-Independent Web & Customer Portal",
        moduleCode = "Phase 4 • Module 2",
        description = "Independently hosted Firebase Web Admin & Customer Portal operating 24/7 when Android devices are offline.",
        defaultEnabled = true,
        releaseStage = "GA"
    ),
    PHASE4_CLOUD_AUTOMATION_EXECUTOR(
        key = "flag_phase4_cloud_automation",
        displayName = "Trusted Cloud Automation Executor",
        moduleCode = "Phase 4 • Module 2",
        description = "Prefer Cloud Functions scheduled scans & server-verified Admin execution over on-device WorkManager.",
        defaultEnabled = true,
        releaseStage = "STAGED"
    ),
    PHASE4_INTELLIGENT_ESTIMATOR(
        key = "flag_phase4_intelligent_estimator",
        displayName = "Intelligent Repair Estimating Engine",
        moduleCode = "Phase 4 • Commercial",
        description = "Margin-based repair calculator connected to equipment assets, supplier SKUs, inventory holds, and digital signatures.",
        defaultEnabled = true,
        releaseStage = "GA"
    )
}

data class FeatureFlagSnapshot(
    val tenantId: String,
    val flags: Map<PlatformFeatureFlag, Boolean>,
    val releaseChannel: ReleaseChannel = ReleaseChannel.PRODUCTION,
    val releaseVersion: String = BuildConfig.VERSION_NAME,
    val versionCode: Int = BuildConfig.VERSION_CODE,
    val lastUpdatedMillis: Long = 0L,
    val lastUpdatedBy: String = ""
) {
    fun isEnabled(flag: PlatformFeatureFlag): Boolean = flags[flag] ?: flag.defaultEnabled

    fun enabledCount(): Int = PlatformFeatureFlag.entries.count { isEnabled(it) }

    fun toCloudPayload(): Map<String, Any> = mapOf(
        "tenantId" to tenantId,
        "releaseChannel" to releaseChannel.name,
        "releaseVersion" to releaseVersion,
        "versionCode" to versionCode,
        "lastUpdatedMillis" to lastUpdatedMillis,
        "lastUpdatedBy" to lastUpdatedBy,
        "flagsJson" to JSONObject().apply {
            PlatformFeatureFlag.entries.forEach { flag ->
                put(flag.key, isEnabled(flag))
            }
        }.toString()
    )
}

object FeatureFlagRegistry {
    private const val PREFS_NAME = "rainbow_platform_feature_flags"

    private val _snapshot = MutableStateFlow(
        FeatureFlagSnapshot(
            tenantId = "tenant_rainbow_pools",
            flags = PlatformFeatureFlag.entries.associateWith { it.defaultEnabled }
        )
    )
    val snapshot: StateFlow<FeatureFlagSnapshot> = _snapshot.asStateFlow()

    fun loadForTenant(context: Context, tenantId: String): FeatureFlagSnapshot {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val map = PlatformFeatureFlag.entries.associateWith { flag ->
            prefs.getBoolean("${tenantId}_${flag.key}", flag.defaultEnabled)
        }
        val channel = ReleaseChannel.fromRaw(prefs.getString("${tenantId}_release_channel", ReleaseChannel.PRODUCTION.name))
        val updatedAt = prefs.getLong("${tenantId}_flags_updated_at", 0L)
        val updatedBy = prefs.getString("${tenantId}_flags_updated_by", "").orEmpty()
        val snap = FeatureFlagSnapshot(
            tenantId = tenantId,
            flags = map,
            releaseChannel = channel,
            releaseVersion = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            lastUpdatedMillis = updatedAt,
            lastUpdatedBy = updatedBy
        )
        _snapshot.value = snap
        return snap
    }

    fun setFlag(
        context: Context,
        tenantId: String,
        flag: PlatformFeatureFlag,
        enabled: Boolean,
        updatedBy: String = "Admin"
    ): FeatureFlagSnapshot {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean("${tenantId}_${flag.key}", enabled)
            .putLong("${tenantId}_flags_updated_at", System.currentTimeMillis())
            .putString("${tenantId}_flags_updated_by", updatedBy)
            .apply()
        return loadForTenant(context, tenantId)
    }

    fun setReleaseChannel(
        context: Context,
        tenantId: String,
        channel: ReleaseChannel,
        updatedBy: String = "Admin"
    ): FeatureFlagSnapshot {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString("${tenantId}_release_channel", channel.name)
            .putLong("${tenantId}_flags_updated_at", System.currentTimeMillis())
            .putString("${tenantId}_flags_updated_by", updatedBy)
            .apply()
        return loadForTenant(context, tenantId)
    }

    fun resetDefaults(
        context: Context,
        tenantId: String,
        updatedBy: String = "Admin"
    ): FeatureFlagSnapshot {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        PlatformFeatureFlag.entries.forEach { flag ->
            editor.putBoolean("${tenantId}_${flag.key}", flag.defaultEnabled)
        }
        editor.putString("${tenantId}_release_channel", ReleaseChannel.PRODUCTION.name)
        editor.putLong("${tenantId}_flags_updated_at", System.currentTimeMillis())
        editor.putString("${tenantId}_flags_updated_by", updatedBy)
        editor.apply()
        return loadForTenant(context, tenantId)
    }

    fun isEnabled(flag: PlatformFeatureFlag): Boolean = _snapshot.value.isEnabled(flag)
}
