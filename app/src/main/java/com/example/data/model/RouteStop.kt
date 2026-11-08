package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "route_stops")
data class RouteStop(
    @PrimaryKey val id: String,
    val customerId: String,
    val dayOfWeek: String, // Monday, Tuesday, Wednesday, etc.
    val stopOrder: Int,
    val isCompleted: Boolean = false,
    val completedAt: Long? = null,
    val notes: String = "",
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val lastModified: Long = System.currentTimeMillis()
)
