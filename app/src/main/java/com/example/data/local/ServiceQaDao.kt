package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.ServiceQaReviewEntity
import com.example.data.model.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface ServiceQaDao {

    @Query("SELECT * FROM service_qa_reviews WHERE tenantId = :tenantId ORDER BY serviceTimestamp DESC LIMIT :limit")
    fun getReviewsForTenant(tenantId: String, limit: Int = 200): Flow<List<ServiceQaReviewEntity>>

    @Query("SELECT * FROM service_qa_reviews WHERE tenantId = :tenantId ORDER BY serviceTimestamp DESC LIMIT :limit")
    suspend fun getReviewsForTenantDirect(tenantId: String, limit: Int = 200): List<ServiceQaReviewEntity>

    @Query("SELECT * FROM service_qa_reviews WHERE tenantId = :tenantId AND reportId = :reportId LIMIT 1")
    suspend fun getByReportId(tenantId: String, reportId: String): ServiceQaReviewEntity?

    @Query("SELECT * FROM service_qa_reviews WHERE tenantId = :tenantId AND id = :id LIMIT 1")
    suspend fun getById(tenantId: String, id: String): ServiceQaReviewEntity?

    @Query("SELECT * FROM service_qa_reviews WHERE tenantId = :tenantId AND syncStatus = :status")
    suspend fun getPendingSync(tenantId: String, status: SyncStatus = SyncStatus.PENDING_SYNC): List<ServiceQaReviewEntity>

    @Query("SELECT COUNT(*) FROM service_qa_reviews WHERE tenantId = :tenantId AND syncStatus = :status")
    suspend fun countPendingSync(tenantId: String, status: SyncStatus = SyncStatus.PENDING_SYNC): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(review: ServiceQaReviewEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(reviews: List<ServiceQaReviewEntity>)

    @Query("DELETE FROM service_qa_reviews WHERE tenantId = :tenantId AND id = :id")
    suspend fun deleteById(tenantId: String, id: String)
}
