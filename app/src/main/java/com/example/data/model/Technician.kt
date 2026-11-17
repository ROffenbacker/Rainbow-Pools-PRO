package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "technicians")
data class Technician(
    @PrimaryKey val id: String,
    val name: String,
    val pin: String = "1234",
    val phone: String = "(813) 701-4485",
    val email: String = "Robert.Offenbacker@gmail.com",
    val truckNumber: String = "Truck #1",
    val assignedDays: String = "Monday,Wednesday,Friday",
    val isActive: Boolean = true,
    val isLead: Boolean = false
)
