package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chemical_inventory")
data class ChemicalEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String, // Sanitizer, pH Balancer, Alkalinity, Shock, Salt, Specialty
    val quantity: Double,
    val unit: String,
    val reorderThreshold: Double,
    val location: String = "Truck #1",
    val lastRestocked: Long = System.currentTimeMillis()
)
