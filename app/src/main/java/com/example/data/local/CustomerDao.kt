package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.Customer
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomerDao {
    @Query("SELECT * FROM customers WHERE isActive = 1 ORDER BY name ASC")
    fun getAllActiveCustomers(): Flow<List<Customer>>

    @Query("SELECT * FROM customers ORDER BY name ASC")
    fun getAllCustomers(): Flow<List<Customer>>

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    suspend fun getCustomerById(id: String): Customer?

    @Query("SELECT COUNT(*) FROM customers")
    suspend fun getCustomerCount(): Int

    @Query("SELECT * FROM customers")
    suspend fun getAllCustomersDirect(): List<Customer>

    @Query("SELECT * FROM customers WHERE serviceDayOfWeek = :dayOfWeek AND isActive = 1 ORDER BY stopOrder ASC")
    fun getCustomersForDay(dayOfWeek: String): Flow<List<Customer>>

    @Query("SELECT * FROM customers WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSyncCustomers(): List<Customer>

    @Query("SELECT COUNT(*) FROM customers WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSyncCount(): Int

    @Query("SELECT * FROM customers WHERE tenantId = :tenantId AND isActive = 1 ORDER BY name ASC")
    fun getAllActiveCustomersForTenant(tenantId: String): Flow<List<Customer>>

    @Query("SELECT * FROM customers WHERE tenantId = :tenantId ORDER BY name ASC")
    fun getAllCustomersForTenant(tenantId: String): Flow<List<Customer>>

    @Query("SELECT * FROM customers WHERE tenantId = :tenantId")
    suspend fun getAllCustomersDirectForTenant(tenantId: String): List<Customer>

    @Query("SELECT * FROM customers WHERE tenantId = :tenantId AND serviceDayOfWeek = :dayOfWeek AND isActive = 1 ORDER BY stopOrder ASC")
    fun getCustomersForDayForTenant(tenantId: String, dayOfWeek: String): Flow<List<Customer>>

    @Query("SELECT * FROM customers WHERE tenantId = :tenantId AND syncStatus != 'SYNCED'")
    suspend fun getPendingSyncCustomersForTenant(tenantId: String): List<Customer>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomer(customer: Customer)

    @Query("UPDATE customers SET serviceDayOfWeek = :dayOfWeek, stopOrder = :stopOrder, isActive = 1, syncStatus = :syncStatus, lastModified = :lastModified WHERE id = :customerId")
    suspend fun updateRouteDayAndOrder(
        customerId: String,
        dayOfWeek: String,
        stopOrder: Int,
        syncStatus: com.example.data.model.SyncStatus = com.example.data.model.SyncStatus.PENDING_SYNC,
        lastModified: Long = System.currentTimeMillis()
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomers(customers: List<Customer>)

    @Update
    suspend fun updateCustomer(customer: Customer)

    @Delete
    suspend fun deleteCustomer(customer: Customer)
}
