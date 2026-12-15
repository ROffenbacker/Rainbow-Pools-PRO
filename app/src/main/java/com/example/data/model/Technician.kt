package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "technicians",
    indices = [
        Index(value = ["tenantId"], name = "index_technicians_tenantId"),
        Index(value = ["tenantId", "isActive", "isLead", "name"], name = "index_technicians_tenant_active_lead_name")
    ]
)
data class Technician(
    @PrimaryKey val id: String,
    val name: String,
    val pin: String = "1234",
    val phone: String = "(813) 701-4485",
    val email: String = "Robert.Offenbacker@gmail.com",
    val truckNumber: String = "Truck #1",
    val assignedDays: String = "Monday,Wednesday,Friday",
    val isActive: Boolean = true,
    val isLead: Boolean = false,
    val homeAddress: String = "",
    val startLat: Double? = null,
    val startLon: Double? = null,
    val tenantId: String = "tenant_rainbow_pools",
    val lastModified: Long = 0L
)
