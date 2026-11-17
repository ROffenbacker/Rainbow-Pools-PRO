package com.example.data.local

import androidx.room.Dao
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

    @Query("SELECT * FROM service_reports WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSyncReports(): List<ServiceReport>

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
}
