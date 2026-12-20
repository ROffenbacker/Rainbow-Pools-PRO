package com.example.util

import android.content.Context
import androidx.compose.runtime.Immutable
import com.example.data.model.AutomationExecutionEntity
import com.example.data.model.AutomationExecutionStatus
import com.example.data.model.ChemicalEntity
import com.example.data.model.Invoice
import com.example.data.model.QaReviewStatus
import com.example.data.model.QaSeverity
import com.example.data.model.RouteStatusNote
import com.example.data.model.ServiceQaReviewEntity
import com.example.data.model.TenantConstants
import com.example.data.model.WorkOrder
import com.example.data.repository.SyncInfo
import java.util.Locale

enum class NotificationCategory(
    val id: String,
    val label: String,
    val description: String
) {
    OVERDUE_INVOICE("OVERDUE_INVOICE", "Overdue Invoices", "Past-due client balances requiring follow-up"),
    REPAIR_DISPATCH("REPAIR_DISPATCH", "Repairs & Dispatch", "Urgent work orders and completed jobs ready to bill"),
    LOW_CHEMICAL("LOW_CHEMICAL", "Low Chemical Stock", "Truck or warehouse inventory below reorder level"),
    SERVICE_QA("SERVICE_QA", "Service QA", "Service reports flagged for quality assurance review"),
    AUTOMATION("AUTOMATION", "Automation Queue", "Queued approvals or retryable automation executions"),
    SYNC_AND_ROUTE("SYNC_AND_ROUTE", "Sync & Route Notes", "Offline queue alerts and unresolved field dispatch notes")
}

enum class NotificationPriority(
    val rank: Int,
    val label: String
) {
    URGENT(0, "Urgent"),
    HIGH(1, "High"),
    NORMAL(2, "Normal")
}

@Immutable
data class UnifiedNotificationItem(
    val id: String,
    val category: NotificationCategory,
    val priority: NotificationPriority,
    val title: String,
    val detail: String,
    val timestampMillis: Long,
    val actionLabel: String,
    val isRead: Boolean
)

@Immutable
data class NotificationCenterSnapshot(
    val items: List<UnifiedNotificationItem>,
    val categoryPreferences: Map<NotificationCategory, Boolean>,
    val totalActiveCount: Int,
    val unreadCount: Int,
    val urgentUnreadCount: Int
)

/**
 * Unified Notification Feed Consolidation engine (Project Elevate Phase 5).
 * Aggregates real operational alerts across Billing, Repairs, Inventory, Service QA,
 * Automation, and Sync/Dispatch into a single prioritized feed with tenant-scoped
 * read/unread persistence and per-category mute preferences.
 */
object NotificationCenterEngine {

    private const val PREFS_PREFIX = "rp_unified_notif_center_v1"
    private const val KEY_READ_IDS = "read_ids"
    private const val KEY_DISABLED_CATEGORIES = "disabled_categories"

    private fun prefs(context: Context, tenantId: String) =
        context.getSharedPreferences(
            "${PREFS_PREFIX}_${tenantId.ifBlank { TenantConstants.FOUNDING_TENANT_ID }}",
            Context.MODE_PRIVATE
        )

    fun loadReadIds(context: Context, tenantId: String): Set<String> {
        return prefs(context, tenantId).getStringSet(KEY_READ_IDS, emptySet())?.toSet() ?: emptySet()
    }

    fun loadCategoryPreferences(context: Context, tenantId: String): Map<NotificationCategory, Boolean> {
        val disabled = prefs(context, tenantId).getStringSet(KEY_DISABLED_CATEGORIES, emptySet()) ?: emptySet()
        return NotificationCategory.entries.associateWith { cat -> !disabled.contains(cat.id) }
    }

    fun markRead(context: Context, tenantId: String, notificationId: String, read: Boolean = true) {
        val current = loadReadIds(context, tenantId).toMutableSet()
        if (read) current.add(notificationId) else current.remove(notificationId)
        prefs(context, tenantId).edit().putStringSet(KEY_READ_IDS, current).apply()
    }

    fun markAllRead(context: Context, tenantId: String, notificationIds: Collection<String>) {
        val current = loadReadIds(context, tenantId).toMutableSet()
        current.addAll(notificationIds)
        prefs(context, tenantId).edit().putStringSet(KEY_READ_IDS, current).apply()
    }

    fun clearAllReadMarks(context: Context, tenantId: String) {
        prefs(context, tenantId).edit().remove(KEY_READ_IDS).apply()
    }

    fun setCategoryEnabled(context: Context, tenantId: String, category: NotificationCategory, enabled: Boolean) {
        val disabled = (prefs(context, tenantId).getStringSet(KEY_DISABLED_CATEGORIES, emptySet()) ?: emptySet()).toMutableSet()
        if (enabled) disabled.remove(category.id) else disabled.add(category.id)
        prefs(context, tenantId).edit().putStringSet(KEY_DISABLED_CATEGORIES, disabled).apply()
    }

    fun buildConsolidatedFeed(
        context: Context,
        tenantId: String,
        invoices: List<Invoice>,
        workOrders: List<WorkOrder>,
        chemicals: List<ChemicalEntity>,
        qaReviews: List<ServiceQaReviewEntity>,
        automationExecutions: List<AutomationExecutionEntity>,
        routeNotes: List<RouteStatusNote>,
        syncInfo: SyncInfo,
        nowMillis: Long = System.currentTimeMillis()
    ): NotificationCenterSnapshot {
        val readIds = loadReadIds(context, tenantId)
        val categoryPrefs = loadCategoryPreferences(context, tenantId)
        val allItems = mutableListOf<UnifiedNotificationItem>()

        // 1. Overdue & unpaid invoices
        invoices
            .filter { inv ->
                val st = inv.status.trim().uppercase(Locale.US)
                st != "PAID" && (st == "OVERDUE" || (inv.dueDate in 1 until nowMillis))
            }
            .sortedBy { it.dueDate }
            .forEach { inv ->
                val daysLate = ((nowMillis - inv.dueDate).coerceAtLeast(0L) / 86_400_000L).toInt()
                val prio = if (daysLate >= 14) NotificationPriority.URGENT else NotificationPriority.HIGH
                val id = "inv_${inv.id}"
                allItems.add(
                    UnifiedNotificationItem(
                        id = id,
                        category = NotificationCategory.OVERDUE_INVOICE,
                        priority = prio,
                        title = "Overdue ${inv.invoiceNumber} • ${inv.customerName}",
                        detail = "$${String.format(Locale.US, "%.2f", inv.amount)} • ${if (daysLate > 0) "${daysLate}d past due" else "Due today"}",
                        timestampMillis = inv.dueDate,
                        actionLabel = "Invoices",
                        isRead = readIds.contains(id)
                    )
                )
            }

        // 2. Urgent active repairs + completed repairs awaiting billing
        workOrders.forEach { wo ->
            val normStatus = wo.status.trim().uppercase(Locale.US)
            val isUrgent = wo.priority.equals("Urgent", ignoreCase = true)
            if (isUrgent && normStatus in setOf("OPEN", "SCHEDULED", "IN_PROGRESS")) {
                val id = "wo_urg_${wo.id}"
                allItems.add(
                    UnifiedNotificationItem(
                        id = id,
                        category = NotificationCategory.REPAIR_DISPATCH,
                        priority = NotificationPriority.URGENT,
                        title = "Urgent Repair • ${wo.customerName}",
                        detail = "${wo.category} • ${wo.assignedTechnician.ifBlank { "Unassigned" }} (${wo.status})",
                        timestampMillis = wo.createdAt,
                        actionLabel = "Dispatch",
                        isRead = readIds.contains(id)
                    )
                )
            } else if (normStatus == "COMPLETED") {
                val id = "wo_bill_${wo.id}"
                allItems.add(
                    UnifiedNotificationItem(
                        id = id,
                        category = NotificationCategory.REPAIR_DISPATCH,
                        priority = NotificationPriority.NORMAL,
                        title = "Ready to Bill • ${wo.customerName}",
                        detail = "${wo.category} • $${String.format(Locale.US, "%.0f", wo.estimate)} completed",
                        timestampMillis = wo.lastModified,
                        actionLabel = "Dispatch",
                        isRead = readIds.contains(id)
                    )
                )
            }
        }

        // 3. Low chemical inventory
        chemicals
            .filter { it.quantity <= it.reorderThreshold }
            .sortedBy { it.quantity }
            .forEach { chem ->
                val prio = if (chem.quantity <= 0.0) NotificationPriority.URGENT else NotificationPriority.HIGH
                val id = "chem_${chem.id}"
                allItems.add(
                    UnifiedNotificationItem(
                        id = id,
                        category = NotificationCategory.LOW_CHEMICAL,
                        priority = prio,
                        title = "Low Chemical • ${chem.name}",
                        detail = "${String.format(Locale.US, "%.1f", chem.quantity)} ${chem.unit} left (min ${String.format(Locale.US, "%.1f", chem.reorderThreshold)}) • ${chem.location}",
                        timestampMillis = chem.lastRestocked,
                        actionLabel = "Chemicals",
                        isRead = readIds.contains(id)
                    )
                )
            }

        // 4. Service QA exceptions pending human review
        qaReviews
            .filter { it.reviewStatus == QaReviewStatus.PENDING_REVIEW || it.reviewStatus == QaReviewStatus.FOLLOW_UP_NEEDED }
            .sortedByDescending { it.serviceTimestamp }
            .forEach { qa ->
                val prio = when (qa.severity) {
                    QaSeverity.HIGH -> NotificationPriority.HIGH
                    QaSeverity.WARNING -> NotificationPriority.HIGH
                    else -> NotificationPriority.NORMAL
                }
                val id = "qa_${qa.id}"
                allItems.add(
                    UnifiedNotificationItem(
                        id = id,
                        category = NotificationCategory.SERVICE_QA,
                        priority = prio,
                        title = "QA Review • ${qa.customerName}",
                        detail = "${qa.technicianName} • ${qa.checklistCompletionPercent}% checklist${if (!qa.photoVerified) " • photo pending" else ""}",
                        timestampMillis = qa.serviceTimestamp,
                        actionLabel = "Open QA",
                        isRead = readIds.contains(id)
                    )
                )
            }

        // 5. Automation approvals & failed runs
        automationExecutions
            .filter { exec ->
                val st = AutomationExecutionStatus.normalize(exec.status)
                st == AutomationExecutionStatus.AWAITING_APPROVAL ||
                    st == AutomationExecutionStatus.FAILED ||
                    st == AutomationExecutionStatus.RETRYING
            }
            .sortedByDescending { it.createdAtMillis }
            .forEach { exec ->
                val st = AutomationExecutionStatus.normalize(exec.status)
                val prio = if (st == AutomationExecutionStatus.FAILED) NotificationPriority.HIGH else NotificationPriority.NORMAL
                val id = "auto_${exec.id}"
                allItems.add(
                    UnifiedNotificationItem(
                        id = id,
                        category = NotificationCategory.AUTOMATION,
                        priority = prio,
                        title = "${if (st == AutomationExecutionStatus.AWAITING_APPROVAL) "Approval Needed" else "Automation Retry"} • ${exec.ruleName}",
                        detail = exec.targetEntityName.ifBlank { exec.resultSummary.ifBlank { exec.actionType } },
                        timestampMillis = exec.createdAtMillis,
                        actionLabel = "Automation",
                        isRead = readIds.contains(id)
                    )
                )
            }

        // 6. Sync queue & unresolved route dispatch notes
        if (syncInfo.pendingCount > 0) {
            val id = "sync_pending_${syncInfo.pendingCount}"
            allItems.add(
                UnifiedNotificationItem(
                    id = id,
                    category = NotificationCategory.SYNC_AND_ROUTE,
                    priority = if (!syncInfo.isOnline) NotificationPriority.HIGH else NotificationPriority.NORMAL,
                    title = if (!syncInfo.isOnline) "Offline Sync Queue (${syncInfo.pendingCount})" else "Pending Cloud Upload (${syncInfo.pendingCount})",
                    detail = if (!syncInfo.isOnline) "Changes saved safely in Room — syncs when online" else "Tap Sync Now to flush queued changes immediately",
                    timestampMillis = nowMillis,
                    actionLabel = "Sync Now",
                    isRead = readIds.contains(id)
                )
            )
        }
        routeNotes
            .filter { !it.isResolved }
            .sortedByDescending { it.createdAtMillis }
            .take(10)
            .forEach { note ->
                val isDispatchUrgent = note.statusTag.equals(NotificationHelper.ROUTE_DISPATCH_TAG, ignoreCase = true) ||
                    note.statusTag.contains("URGENT", ignoreCase = true)
                val id = "note_${note.id}"
                allItems.add(
                    UnifiedNotificationItem(
                        id = id,
                        category = NotificationCategory.SYNC_AND_ROUTE,
                        priority = if (isDispatchUrgent) NotificationPriority.HIGH else NotificationPriority.NORMAL,
                        title = "Route Note (${note.dayOfWeek}) • ${note.statusTag.ifBlank { "Dispatch" }}",
                        detail = note.message,
                        timestampMillis = note.createdAtMillis,
                        actionLabel = "Dispatch",
                        isRead = readIds.contains(id)
                    )
                )
            }

        val enabledItems = allItems
            .filter { categoryPrefs[it.category] != false }
            .sortedWith(
                compareBy<UnifiedNotificationItem> { it.isRead }
                    .thenBy { it.priority.rank }
                    .thenByDescending { it.timestampMillis }
            )

        return NotificationCenterSnapshot(
            items = enabledItems,
            categoryPreferences = categoryPrefs,
            totalActiveCount = enabledItems.size,
            unreadCount = enabledItems.count { !it.isRead },
            urgentUnreadCount = enabledItems.count { !it.isRead && it.priority == NotificationPriority.URGENT }
        )
    }
}
