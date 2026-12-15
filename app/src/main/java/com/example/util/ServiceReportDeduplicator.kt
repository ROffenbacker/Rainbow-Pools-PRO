package com.example.util

import com.example.data.model.ServiceReport
import com.example.data.model.TenantConstants
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Deterministic canonical ID generator and deduplication engine for [ServiceReport] records.
 *
 * Ensures that offline submissions, flaky cellular retries, double-taps, and concurrent
 * mobile/web edits for the same customer on the same calendar day always converge onto a
 * single canonical daily record without losing photos, notes, or customer-sent timestamps,
 * while strictly isolating companies by `tenantId`.
 */
object ServiceReportDeduplicator {

    private val dayKeyFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyyMMdd", Locale.US)
    }

    fun dayKey(timestampMillis: Long): String {
        val safeTs = if (timestampMillis > 0L) timestampMillis else System.currentTimeMillis()
        return dayKeyFormat.get()?.format(Date(safeTs)) ?: "00000000"
    }

    fun canonicalDailyReportId(
        customerId: String,
        serviceTimestamp: Long,
        tenantId: String = TenantConstants.FOUNDING_TENANT_ID,
        bodyOfWaterId: String = ""
    ): String {
        val safeCust = customerId.trim()
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .take(64)
            .ifBlank { "cust" }
        val normalizedTenant = tenantId.trim().ifBlank { TenantConstants.FOUNDING_TENANT_ID }
        val baseId = if (normalizedTenant == TenantConstants.FOUNDING_TENANT_ID) {
            "rep_${safeCust}_${dayKey(serviceTimestamp)}"
        } else {
            val safeTenant = normalizedTenant
                .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                .take(32)
                .ifBlank { "tenant" }
            "rep_${safeTenant}_${safeCust}_${dayKey(serviceTimestamp)}"
        }
        val safeBody = bodyOfWaterId.trim()
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .take(32)
        return if (safeBody.isBlank()) baseId else "${baseId}_${safeBody}"
    }

    data class DeduplicationPlan(
        val canonicalUpdates: List<ServiceReport>,
        val duplicateIdsToDelete: List<String>
    ) {
        val hasChanges: Boolean
            get() = canonicalUpdates.isNotEmpty() || duplicateIdsToDelete.isNotEmpty()
    }

    /**
     * Groups reports by `(normalizedTenantId, normalizedCustomerId, normalizedBodyOfWaterId, yyyyMMdd)`
     * and resolves any multi-record same-day collisions into a single canonical report while preserving
     * separate commercial multi-body daily logs, newest data, and non-blank proof photos / notes.
     */
    fun buildDeduplicationPlan(reports: List<ServiceReport>): DeduplicationPlan {
        if (reports.isEmpty()) return DeduplicationPlan(emptyList(), emptyList())

        val grouped = reports
            .filter { it.customerId.isNotBlank() }
            .groupBy { report ->
                val tenantKey = report.tenantId.trim().ifBlank { TenantConstants.FOUNDING_TENANT_ID }.lowercase(Locale.US)
                val bodyKey = report.bodyOfWaterId.trim().lowercase(Locale.US)
                "$tenantKey|${report.customerId.trim().lowercase(Locale.US)}|$bodyKey|${dayKey(report.serviceTimestamp)}"
            }

        val canonicalUpdates = mutableListOf<ServiceReport>()
        val duplicateIdsToDelete = mutableListOf<String>()

        for ((_, group) in grouped) {
            if (group.size <= 1) continue

            val groupTenantId = group.first().tenantId.trim().ifBlank { TenantConstants.FOUNDING_TENANT_ID }
            val groupBodyId = group.first().bodyOfWaterId.trim()
            val canonicalId = canonicalDailyReportId(
                customerId = group.first().customerId,
                serviceTimestamp = group.maxOf { it.serviceTimestamp },
                tenantId = groupTenantId,
                bodyOfWaterId = groupBodyId
            )

            // Prefer newest lastModified, then newest serviceTimestamp, then non-blank photo, then canonical ID
            val sorted = group.sortedWith(
                compareByDescending<ServiceReport> { it.lastModified }
                    .thenByDescending { it.serviceTimestamp }
                    .thenByDescending { if (it.photoUri.isNotBlank()) 1 else 0 }
                    .thenByDescending { if (it.id == canonicalId) 1 else 0 }
            )

            val winner = sorted.first()
            val mergedPhotoUri = winner.photoUri.ifBlank {
                sorted.firstNotNullOfOrNull { it.photoUri.takeIf(String::isNotBlank) }.orEmpty()
            }
            val mergedNotes = winner.technicianNotes.ifBlank {
                sorted.firstNotNullOfOrNull { it.technicianNotes.takeIf(String::isNotBlank) }.orEmpty()
            }
            val mergedSentTs = winner.sentToCustomerTimestamp
                ?: sorted.mapNotNull { it.sentToCustomerTimestamp }.maxOrNull()
            val mergedLastMod = sorted.maxOf { it.lastModified }

            val canonicalRecord = winner.copy(
                id = canonicalId,
                photoUri = mergedPhotoUri,
                technicianNotes = mergedNotes,
                sentToCustomerTimestamp = mergedSentTs,
                lastModified = mergedLastMod
            )

            canonicalUpdates.add(canonicalRecord)

            for (item in sorted) {
                if (item.id != canonicalId) {
                    duplicateIdsToDelete.add(item.id)
                }
            }
        }

        return DeduplicationPlan(
            canonicalUpdates = canonicalUpdates,
            duplicateIdsToDelete = duplicateIdsToDelete.distinct()
        )
    }
}
