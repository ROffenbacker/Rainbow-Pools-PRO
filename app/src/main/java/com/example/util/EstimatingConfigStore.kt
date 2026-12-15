package com.example.util

import android.content.Context
import com.example.data.model.EstimatingSettings
import com.example.data.model.SupplierCatalogItem
import org.json.JSONArray
import org.json.JSONObject

/**
 * Per-tenant persistent store for configurable estimating margin targets,
 * proposal terms, deposit rules, and custom supplier catalog pricing overrides.
 */
object EstimatingConfigStore {
    private const val PREFS_NAME = "rainbow_intelligent_estimating_config"

    fun load(context: Context, tenantId: String): EstimatingSettings {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString("config_$tenantId", null)
        if (raw.isNullOrBlank()) {
            return EstimatingSettings(tenantId = tenantId)
        }
        return runCatching {
            val obj = JSONObject(raw)
            val catObj = obj.optJSONObject("categoryTargetMargins")
            val defaults = EstimatingSettings(tenantId = tenantId)
            val catMap = defaults.categoryTargetMargins.toMutableMap()
            if (catObj != null) {
                val keys = catObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = catObj.optDouble(k, Double.NaN)
                    if (v.isFinite() && v in 5.0..85.0) {
                        catMap[k] = v
                    }
                }
            }
            val customArr = obj.optJSONArray("customSupplierItems")
            val customItems = buildList {
                if (customArr != null) {
                    for (i in 0 until customArr.length()) {
                        val itemObj = customArr.optJSONObject(i) ?: continue
                        val name = itemObj.optString("name", "").trim()
                        if (name.isBlank()) continue
                        add(
                            SupplierCatalogItem(
                                id = itemObj.optString("id", "custom_sup_$i"),
                                sku = itemObj.optString("sku", "").trim(),
                                name = name,
                                equipmentCategory = itemObj.optString("equipmentCategory", "Other"),
                                manufacturer = itemObj.optString("manufacturer", "Custom OEM"),
                                supplierName = itemObj.optString("supplierName", "Custom Supplier"),
                                wholesaleCost = itemObj.optDouble("wholesaleCost", 0.0).coerceAtLeast(0.0),
                                typicalLaborHours = itemObj.optDouble("typicalLaborHours", 1.5).coerceAtLeast(0.0),
                                leadTimeDays = itemObj.optInt("leadTimeDays", 0).coerceAtLeast(0),
                                isFullReplacement = itemObj.optBoolean("isFullReplacement", false),
                                notes = itemObj.optString("notes", "")
                            )
                        )
                    }
                }
            }
            EstimatingSettings(
                tenantId = tenantId,
                defaultTargetGrossMarginPercent = obj.optDouble(
                    "defaultTargetGrossMarginPercent",
                    defaults.defaultTargetGrossMarginPercent
                ).coerceIn(5.0, 85.0),
                categoryTargetMargins = catMap,
                defaultDepositPercent = obj.optInt("defaultDepositPercent", defaults.defaultDepositPercent).coerceIn(10, 100),
                defaultProposalValidDays = obj.optInt("defaultProposalValidDays", defaults.defaultProposalValidDays).coerceIn(3, 90),
                defaultWarrantyTerms = obj.optString("defaultWarrantyTerms", defaults.defaultWarrantyTerms).ifBlank { defaults.defaultWarrantyTerms },
                defaultTaxRatePercent = obj.optDouble("defaultTaxRatePercent", 0.0).coerceIn(0.0, 20.0),
                customSupplierItems = customItems,
                updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis())
            )
        }.getOrElse { EstimatingSettings(tenantId = tenantId) }
    }

    fun save(context: Context, settings: EstimatingSettings): EstimatingSettings {
        val now = System.currentTimeMillis()
        val clean = settings.copy(
            defaultTargetGrossMarginPercent = settings.defaultTargetGrossMarginPercent.coerceIn(5.0, 85.0),
            defaultDepositPercent = settings.defaultDepositPercent.coerceIn(10, 100),
            defaultProposalValidDays = settings.defaultProposalValidDays.coerceIn(3, 90),
            defaultTaxRatePercent = settings.defaultTaxRatePercent.coerceIn(0.0, 20.0),
            updatedAtMillis = now
        )
        val obj = JSONObject().apply {
            put("tenantId", clean.tenantId)
            put("defaultTargetGrossMarginPercent", clean.defaultTargetGrossMarginPercent)
            put("categoryTargetMargins", JSONObject().apply {
                clean.categoryTargetMargins.forEach { (k, v) -> put(k, v) }
            })
            put("defaultDepositPercent", clean.defaultDepositPercent)
            put("defaultProposalValidDays", clean.defaultProposalValidDays)
            put("defaultWarrantyTerms", clean.defaultWarrantyTerms)
            put("defaultTaxRatePercent", clean.defaultTaxRatePercent)
            put("customSupplierItems", JSONArray().apply {
                clean.customSupplierItems.forEach { item ->
                    put(
                        JSONObject().apply {
                            put("id", item.id)
                            put("sku", item.sku)
                            put("name", item.name)
                            put("equipmentCategory", item.equipmentCategory)
                            put("manufacturer", item.manufacturer)
                            put("supplierName", item.supplierName)
                            put("wholesaleCost", item.wholesaleCost)
                            put("typicalLaborHours", item.typicalLaborHours)
                            put("leadTimeDays", item.leadTimeDays)
                            put("isFullReplacement", item.isFullReplacement)
                            put("notes", item.notes)
                        }
                    )
                }
            })
            put("updatedAtMillis", clean.updatedAtMillis)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("config_${clean.tenantId}", obj.toString())
            .apply()
        return clean
    }
}
