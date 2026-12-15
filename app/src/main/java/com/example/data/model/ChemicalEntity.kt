package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "chemical_inventory",
    indices = [
        Index(value = ["tenantId"], name = "index_chemical_inventory_tenantId"),
        Index(value = ["tenantId", "category", "name"], name = "index_chemical_inventory_tenant_cat_name"),
        Index(value = ["tenantId", "location"], name = "index_chemical_inventory_tenant_location")
    ]
)
data class ChemicalEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String, // Sanitizer, pH Balancer, Alkalinity, Shock, Salt, Specialty
    val quantity: Double,
    val unit: String,
    val reorderThreshold: Double,
    val location: String = "Truck #1",
    val unitCost: Double = 0.0,
    val tenantId: String = "tenant_rainbow_pools",
    val lastRestocked: Long = System.currentTimeMillis()
)
