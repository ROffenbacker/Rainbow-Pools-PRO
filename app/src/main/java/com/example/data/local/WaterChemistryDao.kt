package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.SyncStatus
import com.example.data.model.WaterChemistryReadingEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WaterChemistryDao {
    @Query("SELECT * FROM water_chemistry_readings ORDER BY createdAtMillis DESC")
    fun observeAllReadings(): Flow<List<WaterChemistryReadingEntity>>

    @Query("SELECT * FROM water_chemistry_readings WHERE customerId = :customerId ORDER BY createdAtMillis DESC")
    fun observeReadingsForCustomer(customerId: String): Flow<List<WaterChemistryReadingEntity>>

    @Query("SELECT * FROM water_chemistry_readings ORDER BY createdAtMillis DESC")
    suspend fun getAllReadingsDirect(): List<WaterChemistryReadingEntity>

    @Query("SELECT * FROM water_chemistry_readings WHERE id = :id LIMIT 1")
    suspend fun getReadingById(id: String): WaterChemistryReadingEntity?

    @Query("SELECT * FROM water_chemistry_readings WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSyncReadings(): List<WaterChemistryReadingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReading(reading: WaterChemistryReadingEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReadings(readings: List<WaterChemistryReadingEntity>)

    @Query("UPDATE water_chemistry_readings SET syncStatus = :syncStatus, lastModified = :lastModified WHERE id = :id")
    suspend fun markSyncStatus(id: String, syncStatus: SyncStatus, lastModified: Long = System.currentTimeMillis())

    @Query("DELETE FROM water_chemistry_readings WHERE id = :id")
    suspend fun deleteReadingById(id: String)
}
