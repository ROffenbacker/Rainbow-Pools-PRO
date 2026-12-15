package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.ServiceReport
import kotlinx.coroutines.flow.Flow

@Dao
interface ServiceReportDao {
    @Query("SELECT * FROM service_reports ORDER BY serviceTimestamp DESC")
    fun getAllServiceReports(): Flow<List<ServiceReport>>

    @Query("SELECT * FROM service_reports WHERE customerId = :customerId ORDER BY serviceTimestamp DESC")
    fun getReportsForCustomer(customerId: String): Flow<List<ServiceReport>>

    @Query("SELECT * FROM service_reports WHERE id = :id LIMIT 1")
    suspend fun getReportById(id: String): ServiceReport?

    @Query("SELECT * FROM service_reports")
    suspend fun getAllReportsDirect(): List<ServiceReport>

    @Query("SELECT * FROM service_reports WHERE serviceTimestamp >= :sinceTimestamp ORDER BY serviceTimestamp DESC")
    suspend fun getReportsSinceDirect(sinceTimestamp: Long): List<ServiceReport>

    @Query("SELECT * FROM service_reports WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSyncReports(): List<ServiceReport>

    @Query("SELECT COUNT(*) FROM service_reports WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSyncCount(): Int

    @Query("SELECT * FROM service_reports WHERE tenantId = :tenantId ORDER BY serviceTimestamp DESC")
    fun getAllServiceReportsForTenant(tenantId: String): Flow<List<ServiceReport>>

    @Query("SELECT * FROM service_reports WHERE tenantId = :tenantId AND serviceTimestamp >= :sinceTimestamp ORDER BY serviceTimestamp DESC")
    fun getRecentServiceReportsForTenant(tenantId: String, sinceTimestamp: Long): Flow<List<ServiceReport>>

    @Query("SELECT COUNT(*) FROM service_reports WHERE tenantId = :tenantId")
    fun getReportCountForTenant(tenantId: String): Flow<Int>

    @Query("SELECT * FROM service_reports WHERE tenantId = :tenantId AND customerId = :customerId ORDER BY serviceTimestamp DESC")
    fun getReportsForCustomerForTenant(tenantId: String, customerId: String): Flow<List<ServiceReport>>

    @Query("SELECT * FROM service_reports WHERE tenantId = :tenantId AND customerId = :customerId ORDER BY serviceTimestamp DESC LIMIT :limit OFFSET :offset")
    suspend fun getReportsForCustomerPagedForTenant(
        tenantId: String,
        customerId: String,
        limit: Int = 25,
        offset: Int = 0
    ): List<ServiceReport>

    @Query("SELECT * FROM service_reports WHERE tenantId = :tenantId")
    suspend fun getAllReportsDirectForTenant(tenantId: String): List<ServiceReport>

    @Query("SELECT * FROM service_reports WHERE tenantId = :tenantId AND syncStatus != 'SYNCED'")
    suspend fun getPendingSyncReportsForTenant(tenantId: String): List<ServiceReport>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReport(report: ServiceReport)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReports(reports: List<ServiceReport>)

    @Update
    suspend fun updateReport(report: ServiceReport)

    @Query("UPDATE service_reports SET sentToCustomerTimestamp = :sentTimestamp, syncStatus = :syncStatus, lastModified = :lastModified WHERE id = :reportId")
    suspend fun markReportSent(
        reportId: String,
        sentTimestamp: Long,
        syncStatus: com.example.data.model.SyncStatus = com.example.data.model.SyncStatus.PENDING_SYNC,
        lastModified: Long = System.currentTimeMillis()
    )

    @Delete
    suspend fun deleteReport(report: ServiceReport)
}
