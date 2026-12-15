package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.google.firebase.Timestamp
import java.util.Date

@Entity(
    tableName = "water_chemistry_readings",
    indices = [
        Index(value = ["tenantId"], name = "index_water_chemistry_readings_tenantId"),
        Index(value = ["tenantId", "customerId", "createdAtMillis"], name = "index_water_chemistry_tenant_cust_time"),
        Index(value = ["tenantId", "createdAtMillis"], name = "index_water_chemistry_tenant_time"),
        Index(value = ["tenantId", "syncStatus"], name = "index_water_chemistry_tenant_syncStatus")
    ]
)
data class WaterChemistryReadingEntity(
    @PrimaryKey val id: String,
    val userId: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val poolGallons: Int = 15000,
    val poolType: String = "Chlorine",
    val ph: Double = 7.4,
    val freeChlorine: Double = 3.0,
    val totalAlkalinity: Int = 100,
    val technicianName: String = "",
    val notes: String = "",
    val statusSummary: String = "Balanced",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val tenantId: String = "tenant_rainbow_pools",
    val lastModified: Long = System.currentTimeMillis()
) {
    fun toDomain(): WaterChemistryReading = WaterChemistryReading(
        id = id,
        userId = userId,
        customerId = customerId,
        customerName = customerName,
        poolGallons = poolGallons,
        poolType = poolType,
        ph = ph,
        freeChlorine = freeChlorine,
        totalAlkalinity = totalAlkalinity,
        technicianName = technicianName,
        notes = notes,
        statusSummary = statusSummary,
        createdAt = Timestamp(Date(createdAtMillis)),
        updatedAt = Timestamp(Date(updatedAtMillis))
    )
}

fun WaterChemistryReading.toEntity(
    overrideId: String = id,
    overrideUserId: String = userId,
    syncStatus: SyncStatus = SyncStatus.SYNCED,
    lastModified: Long = System.currentTimeMillis()
): WaterChemistryReadingEntity {
    val createdMs = createdAt?.toDate()?.time ?: lastModified
    val updatedMs = updatedAt?.toDate()?.time ?: createdMs
    return WaterChemistryReadingEntity(
        id = overrideId,
        userId = overrideUserId,
        customerId = customerId,
        customerName = customerName,
        poolGallons = poolGallons,
        poolType = poolType,
        ph = ph,
        freeChlorine = freeChlorine,
        totalAlkalinity = totalAlkalinity,
        technicianName = technicianName,
        notes = notes,
        statusSummary = statusSummary,
        createdAtMillis = createdMs,
        updatedAtMillis = updatedMs,
        syncStatus = syncStatus,
        lastModified = lastModified
    )
}
