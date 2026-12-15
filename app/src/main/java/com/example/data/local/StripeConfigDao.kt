package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.StripeConfig
import kotlinx.coroutines.flow.Flow

@Dao
interface StripeConfigDao {
    @Query("SELECT * FROM stripe_config WHERE id = 1 LIMIT 1")
    fun getConfig(): Flow<StripeConfig?>

    @Query("SELECT * FROM stripe_config WHERE id = 1 LIMIT 1")
    suspend fun getConfigDirect(): StripeConfig?

    @Query("SELECT * FROM stripe_config WHERE tenantId = :tenantId LIMIT 1")
    fun getConfigForTenant(tenantId: String): Flow<StripeConfig?>

    @Query("SELECT * FROM stripe_config WHERE tenantId = :tenantId LIMIT 1")
    suspend fun getConfigDirectForTenant(tenantId: String): StripeConfig?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConfig(config: StripeConfig)

    @Update
    suspend fun updateConfig(config: StripeConfig)
}
