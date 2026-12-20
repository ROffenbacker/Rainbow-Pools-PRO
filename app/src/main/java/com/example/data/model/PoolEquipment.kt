package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Digital equipment profile record representing an individual piece of pool system hardware
 * (pump, filter, heater, salt chlorinator, automation, cleaner, lighting, etc.) attached to a customer.
 */
@Entity(
    tableName = "pool_equipment",
    indices = [
        Index(value = ["tenantId"], name = "index_pool_equipment_tenantId"),
        Index(value = ["customerId"], name = "index_pool_equipment_customerId"),
        Index(value = ["tenantId", "customerId", "category"], name = "index_pool_equipment_tenant_cust_cat"),
        Index(value = ["tenantId", "warrantyExpirationMillis"], name = "index_pool_equipment_tenant_warranty"),
        Index(value = ["tenantId", "syncStatus"], name = "index_pool_equipment_tenant_syncStatus")
    ]
)
data class PoolEquipment(
    @PrimaryKey val id: String,
    val tenantId: String = TenantConstants.FOUNDING_TENANT_ID,
    val customerId: String,
    val category: String = "Pump",
    val manufacturer: String = "",
    val modelNumber: String = "",
    val serialNumber: String = "",
    val voltage: String = "",
    val horsepowerOrCapacity: String = "",
    val additionalSpecs: String = "",
    val installDateMillis: Long? = null,
    val warrantyExpirationMillis: Long? = null,
    val photoUrisJson: String = "[]",
    val replacementPartsJson: String = "[]",
    val maintenanceHistoryJson: String = "[]",
    val aiScannedDataPlate: Boolean = false,
    val notes: String = "",
    val syncStatus: SyncStatus = SyncStatus.PENDING_SYNC,
    val lastModified: Long = System.currentTimeMillis()
)

object EquipmentCategory {
    const val PUMP = "Pump"
    const val FILTER = "Filter"
    const val HEATER = "Heater"
    const val SALT_CHLORINATOR = "Salt Chlorinator"
    const val AUTOMATION = "Automation"
    const val CLEANER = "Cleaner"
    const val LIGHTING = "Lighting"
    const val VALVE_ACTUATOR = "Valve / Actuator"
    const val CHEMICAL_FEEDER = "Chemical Feeder"
    const val OTHER = "Other"

    /** Reserved category for permanent customer location & equipment reference photos (separate from weekly service report photos). */
    const val SITE_LOCATION_PHOTO = "__SITE_LOCATION_PHOTO__"

    fun sitePhotoRecordId(customerId: String): String = "site_ref_${customerId.trim()}"

    fun isSitePhotoRecord(equipment: PoolEquipment): Boolean =
        equipment.category.equals(SITE_LOCATION_PHOTO, ignoreCase = true) ||
            equipment.id.startsWith("site_ref_")

    val ALL: List<String> = listOf(
        PUMP,
        FILTER,
        HEATER,
        SALT_CHLORINATOR,
        AUTOMATION,
        CLEANER,
        LIGHTING,
        VALVE_ACTUATOR,
        CHEMICAL_FEEDER,
        OTHER
    )
}
