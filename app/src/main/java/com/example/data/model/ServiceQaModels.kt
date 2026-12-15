package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object QaReviewStatus {
    const val PENDING_REVIEW = "PENDING_REVIEW"
    const val APPROVED = "APPROVED"
    const val COACHING_NOTE = "COACHING_NOTE"
    const val FOLLOW_UP_NEEDED = "FOLLOW_UP_NEEDED"
    const val DISMISSED = "DISMISSED"

    val ALL = listOf(PENDING_REVIEW, APPROVED, COACHING_NOTE, FOLLOW_UP_NEEDED, DISMISSED)
}

object QaSeverity {
    const val INFO = "INFO"
    const val WARNING = "WARNING"
    const val HIGH = "HIGH"
}

/**
 * Module C — Service Quality Assurance persistent review record.
 *
 * Strictly enforces non-punitive AI policy: [nonPunitivePolicyEnforced] is always true,
 * and AI assessments are strictly advisory for human administrators.
 */
@Entity(
    tableName = "service_qa_reviews",
    indices = [
        Index(value = ["tenantId"], name = "index_service_qa_reviews_tenantId"),
        Index(value = ["tenantId", "reportId"], name = "index_service_qa_reviews_tenant_report"),
        Index(value = ["tenantId", "reviewStatus", "serviceTimestamp"], name = "index_service_qa_reviews_tenant_status_time"),
        Index(value = ["tenantId", "syncStatus"], name = "index_service_qa_reviews_tenant_syncStatus")
    ]
)
data class ServiceQaReviewEntity(
    @PrimaryKey val id: String,
    val tenantId: String = "tenant_rainbow_pools",
    val reportId: String,
    val customerId: String,
    val customerName: String,
    val technicianName: String,
    val serviceTimestamp: Long,
    val severity: String = QaSeverity.INFO,
    val exceptionsJson: String = "[]",
    val checklistCompletionPercent: Int = 100,
    val photoVerified: Boolean = false,
    val aiAdvisorySummary: String = "",
    val nonPunitivePolicyEnforced: Boolean = true,
    val reviewStatus: String = QaReviewStatus.PENDING_REVIEW,
    val reviewedBy: String = "",
    val reviewedAtMillis: Long? = null,
    val adminNotes: String = "",
    val syncStatus: SyncStatus = SyncStatus.PENDING_SYNC,
    val lastModified: Long = System.currentTimeMillis()
)
