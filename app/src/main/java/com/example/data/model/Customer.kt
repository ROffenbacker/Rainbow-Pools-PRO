package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "customers")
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
    val isActive: Boolean = true,
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val lastModified: Long = System.currentTimeMillis()
)
