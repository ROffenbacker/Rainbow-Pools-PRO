package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "route_stops",
    indices = [
        Index(value = ["tenantId"], name = "index_route_stops_tenantId"),
        Index(value = ["tenantId", "dayOfWeek", "stopOrder"], name = "index_route_stops_tenant_day_order"),
        Index(value = ["tenantId", "customerId"], name = "index_route_stops_tenant_customer"),
        Index(value = ["tenantId", "syncStatus"], name = "index_route_stops_tenant_syncStatus")
    ]
)
data class RouteStop(
    @PrimaryKey val id: String,
    val customerId: String,
    val dayOfWeek: String, // Monday, Tuesday, Wednesday, etc.
    val stopOrder: Int,
    val isCompleted: Boolean = false,
    val completedAt: Long? = null,
    val notes: String = "",
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val tenantId: String = "tenant_rainbow_pools",
    val lastModified: Long = System.currentTimeMillis()
)
