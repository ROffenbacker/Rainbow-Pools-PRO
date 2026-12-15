package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.RouteStop
import kotlinx.coroutines.flow.Flow

@Dao
interface RouteStopDao {
    @Query("SELECT * FROM route_stops WHERE dayOfWeek = :dayOfWeek ORDER BY stopOrder ASC")
    fun getStopsForDay(dayOfWeek: String): Flow<List<RouteStop>>

    @Query("SELECT * FROM route_stops ORDER BY dayOfWeek ASC, stopOrder ASC")
    fun getAllStops(): Flow<List<RouteStop>>

    @Query("SELECT * FROM route_stops ORDER BY dayOfWeek ASC, stopOrder ASC")
    suspend fun getAllStopsDirect(): List<RouteStop>

    @Query("SELECT * FROM route_stops WHERE id = :id LIMIT 1")
    suspend fun getStopById(id: String): RouteStop?

    @Query("SELECT * FROM route_stops WHERE customerId = :customerId")
    suspend fun getStopsByCustomer(customerId: String): List<RouteStop>

    @Query("SELECT * FROM route_stops WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSyncStops(): List<RouteStop>

    @Query("SELECT COUNT(*) FROM route_stops WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSyncCount(): Int

    @Query("SELECT * FROM route_stops WHERE tenantId = :tenantId AND dayOfWeek = :dayOfWeek ORDER BY stopOrder ASC")
    fun getStopsForDayForTenant(tenantId: String, dayOfWeek: String): Flow<List<RouteStop>>

    @Query("SELECT * FROM route_stops WHERE tenantId = :tenantId ORDER BY dayOfWeek ASC, stopOrder ASC")
    fun getAllStopsForTenant(tenantId: String): Flow<List<RouteStop>>

    @Query("SELECT * FROM route_stops WHERE tenantId = :tenantId ORDER BY dayOfWeek ASC, stopOrder ASC")
    suspend fun getAllStopsDirectForTenant(tenantId: String): List<RouteStop>

    @Query("SELECT * FROM route_stops WHERE tenantId = :tenantId AND syncStatus != 'SYNCED'")
    suspend fun getPendingSyncStopsForTenant(tenantId: String): List<RouteStop>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStop(stop: RouteStop)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStops(stops: List<RouteStop>)

    @Update
    suspend fun updateStop(stop: RouteStop)

    @Query("UPDATE route_stops SET isCompleted = :completed, completedAt = :completedAt, syncStatus = :syncStatus, lastModified = :lastModified WHERE id = :stopId")
    suspend fun markStopCompleted(
        stopId: String,
        completed: Boolean,
        completedAt: Long?,
        syncStatus: com.example.data.model.SyncStatus = com.example.data.model.SyncStatus.PENDING_SYNC,
        lastModified: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM route_stops WHERE dayOfWeek = :dayOfWeek")
    suspend fun clearStopsForDay(dayOfWeek: String)

    @Delete
    suspend fun deleteStop(stop: RouteStop)
}
