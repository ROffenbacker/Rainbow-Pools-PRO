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

    @Query("SELECT COUNT(*) FROM water_chemistry_readings WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSyncCount(): Int

    @Query("SELECT * FROM water_chemistry_readings WHERE tenantId = :tenantId ORDER BY createdAtMillis DESC")
    fun observeAllReadingsForTenant(tenantId: String): Flow<List<WaterChemistryReadingEntity>>

    @Query("SELECT * FROM water_chemistry_readings WHERE tenantId = :tenantId AND createdAtMillis >= :sinceTimestamp ORDER BY createdAtMillis DESC")
    fun observeRecentReadingsForTenant(tenantId: String, sinceTimestamp: Long): Flow<List<WaterChemistryReadingEntity>>

    @Query("SELECT COUNT(*) FROM water_chemistry_readings WHERE tenantId = :tenantId")
    fun observeReadingCountForTenant(tenantId: String): Flow<Int>

    @Query("SELECT * FROM water_chemistry_readings WHERE tenantId = :tenantId AND customerId = :customerId ORDER BY createdAtMillis DESC")
    fun observeReadingsForCustomerForTenant(tenantId: String, customerId: String): Flow<List<WaterChemistryReadingEntity>>

    @Query("SELECT * FROM water_chemistry_readings WHERE tenantId = :tenantId ORDER BY createdAtMillis DESC")
    suspend fun getAllReadingsDirectForTenant(tenantId: String): List<WaterChemistryReadingEntity>

    @Query("SELECT * FROM water_chemistry_readings WHERE tenantId = :tenantId AND syncStatus != 'SYNCED'")
    suspend fun getPendingSyncReadingsForTenant(tenantId: String): List<WaterChemistryReadingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReading(reading: WaterChemistryReadingEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReadings(readings: List<WaterChemistryReadingEntity>)

    @Query("UPDATE water_chemistry_readings SET syncStatus = :syncStatus, lastModified = :lastModified WHERE id = :id")
    suspend fun markSyncStatus(id: String, syncStatus: SyncStatus, lastModified: Long = System.currentTimeMillis())

    @Query("DELETE FROM water_chemistry_readings WHERE id = :id")
    suspend fun deleteReadingById(id: String)
}
