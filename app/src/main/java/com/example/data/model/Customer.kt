package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "customers",
    indices = [
        Index(value = ["tenantId"], name = "index_customers_tenantId"),
        Index(value = ["tenantId", "serviceDayOfWeek", "isActive", "stopOrder"], name = "index_customers_tenant_day_active_order"),
        Index(value = ["tenantId", "syncStatus"], name = "index_customers_tenant_syncStatus"),
        Index(value = ["tenantId", "isActive", "name"], name = "index_customers_tenant_active_name"),
        Index(value = ["tenantId", "assignedTechnician", "serviceDayOfWeek"], name = "index_customers_tenant_tech_day"),
        Index(value = ["tenantId", "assignedTechnicianId", "serviceDayOfWeek"], name = "index_customers_tenant_techId_day")
    ]
)
data class Customer(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String,
    val email: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val gateCode: String = "",
    val petWarning: String = "",
    val poolGallons: Int = 15000,
    val poolType: String = "Chlorine", // Chlorine, Saltwater, Mineral
    val surfaceType: String = "Plaster", // Plaster, Pebble, Fiberglass, Vinyl
    val equipmentNotes: String = "Hayward 1.5HP pump, Pentair Sand Filter",
    val notes: String = "",
    val monthlyRate: Double = 165.0,
    val serviceDayOfWeek: String = "Monday", // Monday, Tuesday, Wednesday, Thursday, Friday, Saturday
    val stopOrder: Int = 1,
    val assignedTechnician: String = "Robert Offenbacker",
    val assignedTechnicianId: String = "",
    val isActive: Boolean = true,
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val tenantId: String = TenantConstants.FOUNDING_TENANT_ID,
    val propertyType: String = PropertyType.RESIDENTIAL.name, // RESIDENTIAL or COMMERCIAL
    val commercialFacilityName: String = "",
    val pumpRoomCode: String = "",
    val lastModified: Long = System.currentTimeMillis()
)
