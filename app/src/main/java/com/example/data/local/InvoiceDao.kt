package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.Invoice
import kotlinx.coroutines.flow.Flow

@Dao
interface InvoiceDao {
    @Query("SELECT * FROM invoices ORDER BY issueDate DESC")
    fun getAllInvoices(): Flow<List<Invoice>>

    @Query("SELECT * FROM invoices WHERE customerId = :customerId ORDER BY issueDate DESC")
    fun getInvoicesForCustomer(customerId: String): Flow<List<Invoice>>

    @Query("SELECT * FROM invoices WHERE id = :id LIMIT 1")
    suspend fun getInvoiceById(id: String): Invoice?

    @Query("SELECT * FROM invoices")
    suspend fun getAllInvoicesDirect(): List<Invoice>

    @Query("SELECT * FROM invoices WHERE status = :status ORDER BY issueDate DESC")
    fun getInvoicesByStatus(status: String): Flow<List<Invoice>>

    @Query("SELECT * FROM invoices WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSyncInvoices(): List<Invoice>

    @Query("SELECT COUNT(*) FROM invoices WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSyncCount(): Int

    @Query("SELECT * FROM invoices WHERE tenantId = :tenantId ORDER BY issueDate DESC")
    fun getAllInvoicesForTenant(tenantId: String): Flow<List<Invoice>>

    /**
     * Returns all open/unpaid invoices regardless of age plus paid invoices issued on or after
     * [sinceTimestamp], keeping active receivables 100% visible while capping archived paid history.
     */
    @Query("SELECT * FROM invoices WHERE tenantId = :tenantId AND (UPPER(status) != 'PAID' OR issueDate >= :sinceTimestamp) ORDER BY issueDate DESC")
    fun getRecentOrOpenInvoicesForTenant(tenantId: String, sinceTimestamp: Long): Flow<List<Invoice>>

    @Query("SELECT COUNT(*) FROM invoices WHERE tenantId = :tenantId")
    fun getInvoiceCountForTenant(tenantId: String): Flow<Int>

    @Query("SELECT * FROM invoices WHERE tenantId = :tenantId AND customerId = :customerId ORDER BY issueDate DESC")
    fun getInvoicesForCustomerForTenant(tenantId: String, customerId: String): Flow<List<Invoice>>

    @Query("SELECT * FROM invoices WHERE tenantId = :tenantId")
    suspend fun getAllInvoicesDirectForTenant(tenantId: String): List<Invoice>

    @Query("SELECT * FROM invoices WHERE tenantId = :tenantId AND syncStatus != 'SYNCED'")
    suspend fun getPendingSyncInvoicesForTenant(tenantId: String): List<Invoice>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvoice(invoice: Invoice)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvoices(invoices: List<Invoice>)

    @Update
    suspend fun updateInvoice(invoice: Invoice)

    @Query("UPDATE invoices SET status = :status, paidDate = :paidDate, paymentMethod = :method, syncStatus = :syncStatus, lastModified = :lastModified WHERE id = :invoiceId")
    suspend fun markInvoicePaid(
        invoiceId: String,
        status: String = "PAID",
        paidDate: Long = System.currentTimeMillis(),
        method: String = "Stripe Card",
        syncStatus: com.example.data.model.SyncStatus = com.example.data.model.SyncStatus.PENDING_SYNC,
        lastModified: Long = System.currentTimeMillis()
    )

    @Delete
    suspend fun deleteInvoice(invoice: Invoice)
}
