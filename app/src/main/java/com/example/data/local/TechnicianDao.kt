package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.Technician
import kotlinx.coroutines.flow.Flow

@Dao
interface TechnicianDao {
    @Query("SELECT * FROM technicians WHERE isActive = 1 ORDER BY isLead DESC, name ASC")
    fun getAllActiveTechnicians(): Flow<List<Technician>>

    @Query("SELECT * FROM technicians ORDER BY isLead DESC, name ASC")
    fun getAllTechnicians(): Flow<List<Technician>>

    @Query("SELECT * FROM technicians WHERE id = :id LIMIT 1")
    suspend fun getTechnicianById(id: String): Technician?

    @Query("SELECT * FROM technicians")
    suspend fun getAllTechniciansDirect(): List<Technician>

    @Query("SELECT * FROM technicians WHERE pin = :pin AND isActive = 1 LIMIT 1")
    suspend fun getTechnicianByPin(pin: String): Technician?

    @Query("SELECT * FROM technicians WHERE tenantId = :tenantId AND isActive = 1 ORDER BY isLead DESC, name ASC")
    fun getAllActiveTechniciansForTenant(tenantId: String): Flow<List<Technician>>

    @Query("SELECT * FROM technicians WHERE tenantId = :tenantId ORDER BY isLead DESC, name ASC")
    fun getAllTechniciansForTenant(tenantId: String): Flow<List<Technician>>

    @Query("SELECT * FROM technicians WHERE tenantId = :tenantId")
    suspend fun getAllTechniciansDirectForTenant(tenantId: String): List<Technician>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTechnician(technician: Technician)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTechnicians(technicians: List<Technician>)

    @Update
    suspend fun updateTechnician(technician: Technician)

    @Delete
    suspend fun deleteTechnician(technician: Technician)
}
