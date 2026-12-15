package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "service_reports",
    indices = [
        Index(value = ["tenantId"], name = "index_service_reports_tenantId"),
        Index(value = ["tenantId", "customerId", "serviceTimestamp"], name = "index_service_reports_tenant_cust_time"),
        Index(value = ["tenantId", "serviceTimestamp"], name = "index_service_reports_tenant_time"),
        Index(value = ["tenantId", "syncStatus"], name = "index_service_reports_tenant_syncStatus")
    ]
)
data class ServiceReport(
    @PrimaryKey val id: String,
    val customerId: String,
    val customerName: String,
    val address: String,
    val serviceTimestamp: Long = System.currentTimeMillis(),
    val technicianName: String = "Lead Technician",

    // Water chemistry readings
    val freeChlorine: Double = 3.0,     // ppm (target 2.0 - 4.0)
    val totalChlorine: Double = 3.0,    // ppm
    val pH: Double = 7.4,               // target 7.2 - 7.6
    val totalAlkalinity: Int = 100,     // ppm (target 80 - 120)
    val calciumHardness: Int = 250,     // ppm (target 200 - 400)
    val cyanuricAcid: Int = 40,         // ppm (target 30 - 50)
    val saltPpm: Int = 3000,            // ppm (target 2700 - 3400 for saltwater)
    val waterTempF: Int = 78,           // Fahrenheit
    val waterClarity: String = "Crystal Clear", // Crystal Clear, Slightly Cloudy, Cloudy, Algae Bloom

    // Chemicals added
    val liquidChlorineOz: Double = 0.0,
    val muriaticAcidOz: Double = 0.0,
    val trichlorTabsCount: Int = 0,
    val shockLbs: Double = 0.0,
    val bakingSodaLbs: Double = 0.0,
    val saltLbs: Double = 0.0,
    val algaecideOz: Double = 0.0,

    // Checklist items
    val skimmerBasketsEmptied: Boolean = true,
    val pumpBasketEmptied: Boolean = true,
    val surfaceSkimmed: Boolean = true,
    val wallsBrushed: Boolean = true,
    val vacuumedOrRoboticChecked: Boolean = true,
    val filterBackwashed: Boolean = false,
    val filterPressurePsi: Int = 14,
    val flowRateGpm: Double = 0.0,
    val bodyOfWaterId: String = "",
    val bodyOfWaterName: String = "",
    val equipmentInspected: Boolean = true,
    val gateLockedOnDeparture: Boolean = true,

    // Notes & Proof
    val technicianNotes: String = "",
    val photoProofLabel: String = "Water clear & gate secured",
    val photoUri: String = "",
    val sentToCustomerTimestamp: Long? = null,
    val serviceDurationMinutes: Int = 0,
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val tenantId: String = "tenant_rainbow_pools",
    val lastModified: Long = System.currentTimeMillis()
)
