package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.PoolEquipment
import com.example.data.model.TenantConstants
import kotlinx.coroutines.flow.Flow

@Dao
interface PoolEquipmentDao {

    @Query("SELECT * FROM pool_equipment WHERE tenantId = :tenantId ORDER BY category ASC, manufacturer ASC, modelNumber ASC")
    fun getAllEquipmentForTenant(tenantId: String = TenantConstants.FOUNDING_TENANT_ID): Flow<List<PoolEquipment>>

    @Query("SELECT * FROM pool_equipment WHERE tenantId = :tenantId AND customerId = :customerId ORDER BY category ASC, manufacturer ASC, modelNumber ASC")
    fun getEquipmentForCustomer(
        customerId: String,
        tenantId: String = TenantConstants.FOUNDING_TENANT_ID
    ): Flow<List<PoolEquipment>>

    @Query("SELECT * FROM pool_equipment WHERE tenantId = :tenantId AND customerId = :customerId ORDER BY category ASC, manufacturer ASC")
    suspend fun getEquipmentForCustomerDirect(
        customerId: String,
        tenantId: String = TenantConstants.FOUNDING_TENANT_ID
    ): List<PoolEquipment>

    @Query("SELECT * FROM pool_equipment ORDER BY customerId ASC, category ASC")
    suspend fun getAllEquipmentDirect(): List<PoolEquipment>

    @Query("SELECT * FROM pool_equipment WHERE id = :id LIMIT 1")
    suspend fun getEquipmentById(id: String): PoolEquipment?

    @Query("SELECT * FROM pool_equipment WHERE tenantId = :tenantId AND syncStatus != 'SYNCED'")
    suspend fun getPendingSyncEquipment(tenantId: String = TenantConstants.FOUNDING_TENANT_ID): List<PoolEquipment>

    @Query("SELECT * FROM pool_equipment WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSyncEquipmentAll(): List<PoolEquipment>

    @Query("SELECT COUNT(*) FROM pool_equipment WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSyncCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEquipment(equipment: PoolEquipment)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEquipmentList(items: List<PoolEquipment>)

    @Delete
    suspend fun deleteEquipment(equipment: PoolEquipment)

    @Query("DELETE FROM pool_equipment WHERE id = :id")
    suspend fun deleteEquipmentById(id: String)
}
