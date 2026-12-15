package com.example.util

import android.content.Context
import com.example.data.model.EmailConfig
import com.example.data.model.PlatformUpgradesJsonCodec
import com.example.data.model.PlatformUpgradesState
import com.example.data.model.StormEventState
import com.example.data.model.StripeConfig

/**
 * Tenant-scoped persistent storage for the six Enterprise Platform Upgrades:
 * Florida Hurricane & Storm Management, Commercial Pool Compliance, Rainbow Pools Training Academy,
 * Unified Communications Center, Integration Marketplace, and Digital Document Management.
 */
object PlatformUpgradesStore {
    private const val PREFS_NAME = "platform_upgrades_suite_v1"

    private fun keyForTenant(tenantId: String): String {
        val safe = tenantId.trim().ifBlank { "default_tenant" }
        return "suite_state_$safe"
    }

    fun load(
        context: Context,
        tenantId: String,
        companyName: String,
        stripeConfig: StripeConfig = StripeConfig(),
        emailConfig: EmailConfig = EmailConfig()
    ): PlatformUpgradesState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(keyForTenant(tenantId), null)
        val decoded = PlatformUpgradesJsonCodec.decode(raw)
        val base = decoded ?: PlatformUpgradesState()

        val checklists = base.stormEvent.checklists.ifEmpty {
            StormManagementEngine.defaultFloridaChecklists()
        }
        val docs = base.documents.ifEmpty {
            DocumentManagementEngine.defaultDocuments(companyName.ifBlank { "Rainbow Pools" })
        }
        val mergedIntegrations = IntegrationMarketplaceEngine.mergeWithLiveStatuses(
            saved = base.integrations,
            stripeConfig = stripeConfig,
            emailConfig = emailConfig
        )

        return base.copy(
            stormEvent = base.stormEvent.copy(checklists = checklists),
            integrations = mergedIntegrations,
            documents = docs
        )
    }

    fun save(
        context: Context,
        tenantId: String,
        state: PlatformUpgradesState
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(keyForTenant(tenantId), PlatformUpgradesJsonCodec.encode(state))
            .apply()
    }

    /**
     * Serializes all tenant-scoped enterprise upgrade entries into a compact JSON string
     * for local auto-backups and Firebase Cloud backups (capped safely for Firestore document limits).
     */
    fun exportAllJson(context: Context, maxChars: Int = 220_000): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val root = org.json.JSONObject()
        for ((k, v) in prefs.all) {
            if (k.startsWith("suite_state_") && v is String && v.isNotBlank()) {
                root.put(k, v)
            }
        }
        val encoded = root.toString()
        return if (encoded.length <= maxChars) encoded else "{}"
    }

    /**
     * Restores tenant-scoped enterprise upgrade entries from a backup JSON string.
     * When [overwriteExisting] is false, preserves any tenant entry that already exists locally.
     */
    fun importAllJson(
        context: Context,
        rawJson: String?,
        overwriteExisting: Boolean = false
    ): Int {
        if (rawJson.isNullOrBlank()) return 0
        val root = runCatching { org.json.JSONObject(rawJson) }.getOrNull() ?: return 0
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        var restored = 0
        val keys = root.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (!k.startsWith("suite_state_")) continue
            val value = root.optString(k, "")
            if (value.isBlank()) continue
            val hasLocal = !prefs.getString(k, null).isNullOrBlank()
            if (overwriteExisting || !hasLocal) {
                editor.putString(k, value)
                restored += 1
            }
        }
        if (restored > 0) {
            editor.commit()
        }
        return restored
    }
}
