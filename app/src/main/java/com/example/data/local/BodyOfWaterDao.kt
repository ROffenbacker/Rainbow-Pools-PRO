package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.BodyOfWater
import com.example.data.model.TenantConstants
import kotlinx.coroutines.flow.Flow

@Dao
interface BodyOfWaterDao {
    @Query("SELECT * FROM bodies_of_water WHERE tenantId = :tenantId ORDER BY customerId ASC, name ASC")
    fun getAllBodiesForTenant(tenantId: String = TenantConstants.FOUNDING_TENANT_ID): Flow<List<BodyOfWater>>

    @Query("SELECT * FROM bodies_of_water WHERE tenantId = :tenantId AND customerId = :customerId ORDER BY name ASC")
    fun getBodiesForCustomer(
        customerId: String,
        tenantId: String = TenantConstants.FOUNDING_TENANT_ID
    ): Flow<List<BodyOfWater>>

    @Query("SELECT * FROM bodies_of_water WHERE tenantId = :tenantId AND customerId = :customerId ORDER BY name ASC")
    suspend fun getBodiesForCustomerDirect(
        customerId: String,
        tenantId: String = TenantConstants.FOUNDING_TENANT_ID
    ): List<BodyOfWater>

    @Query("SELECT * FROM bodies_of_water ORDER BY customerId ASC, name ASC")
    suspend fun getAllBodiesDirect(): List<BodyOfWater>

    @Query("SELECT * FROM bodies_of_water WHERE id = :id LIMIT 1")
    suspend fun getBodyById(id: String): BodyOfWater?

    @Query("SELECT * FROM bodies_of_water WHERE tenantId = :tenantId AND syncStatus != 'SYNCED'")
    suspend fun getPendingSyncBodies(tenantId: String = TenantConstants.FOUNDING_TENANT_ID): List<BodyOfWater>

    @Query("SELECT * FROM bodies_of_water WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSyncBodiesAll(): List<BodyOfWater>

    @Query("SELECT COUNT(*) FROM bodies_of_water WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSyncCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBody(body: BodyOfWater)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBodies(bodies: List<BodyOfWater>)

    @Update
    suspend fun updateBody(body: BodyOfWater)

    @Delete
    suspend fun deleteBody(body: BodyOfWater)

    @Query("DELETE FROM bodies_of_water WHERE id = :id")
    suspend fun deleteBodyById(id: String)
}
