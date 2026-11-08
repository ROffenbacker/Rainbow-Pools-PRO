package com.example.data.local

import androidx.room.Dao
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

    @Query("SELECT * FROM route_stops WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSyncStops(): List<RouteStop>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStop(stop: RouteStop)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStops(stops: List<RouteStop>)

    @Update
    suspend fun updateStop(stop: RouteStop)

    @Query("UPDATE route_stops SET isCompleted = :completed, completedAt = :completedAt WHERE id = :stopId")
    suspend fun markStopCompleted(stopId: String, completed: Boolean, completedAt: Long?)

    @Query("DELETE FROM route_stops WHERE dayOfWeek = :dayOfWeek")
    suspend fun clearStopsForDay(dayOfWeek: String)
}
