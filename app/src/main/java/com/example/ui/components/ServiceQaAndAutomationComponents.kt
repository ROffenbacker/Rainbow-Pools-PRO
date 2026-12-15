package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AutomationExecutionEntity
import com.example.data.model.AutomationExecutionStatus
import com.example.data.model.AutomationRuleEntity
import com.example.data.model.QaReviewStatus
import com.example.data.model.QaSeverity
import com.example.data.model.ServiceQaReviewEntity
import com.example.util.OperationalAutomationEngine
import com.example.util.QaChecklistTemplateItem
import com.example.util.ServiceQualityAssuranceEngine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ServiceQaTabContent(
    reviews: List<ServiceQaReviewEntity>,
    checklistTemplates: List<QaChecklistTemplateItem>,
    aiQaAssistEnabled: Boolean,
    onRunQaAuditScan: () -> Unit,
    onUpdateReviewStatus: (review: ServiceQaReviewEntity, newStatus: String, notes: String) -> Unit,
    onRequestAiAdvisory: (ServiceQaReviewEntity) -> Unit,
    onSaveChecklistTemplates: (List<QaChecklistTemplateItem>) -> Unit,
    modifier: Modifier = Modifier
) {
    var showChecklistConfig by remember { mutableStateOf(false) }
    var activeNoteReviewId by remember { mutableStateOf<String?>(null) }
    var adminNoteDraft by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("service_qa_tab"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hard Non-Punitive Policy Safeguard Banner
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF0369A1).copy(alpha = 0.10f),
            border = BorderStroke(1.dp, Color(0xFF0369A1).copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Default.GppGood,
                    contentDescription = "Non-punitive QA safeguard",
                    tint = Color(0xFF0369A1),
                    modifier = Modifier.size(22.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Non-Punitive Quality Assurance Policy",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0369A1)
                    )
                    Text(
                        text = ServiceQualityAssuranceEngine.NON_PUNITIVE_POLICY_NOTICE,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Actions Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onRunQaAuditScan,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("qa_run_scan_btn")
            ) {
                Icon(Icons.Default.FactCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Scan Reports", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { showChecklistConfig = !showChecklistConfig },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("qa_checklist_config_btn")
            ) {
                Text(if (showChecklistConfig) "Hide Checklists" else "Checklists", fontWeight = FontWeight.Bold)
            }
        }

        if (showChecklistConfig) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Configurable Required Completion Checklists",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    checklistTemplates.forEachIndexed { index, item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = item.isRequired,
                                onCheckedChange = { checked ->
                                    val updated = checklistTemplates.toMutableList()
                                    updated[index] = item.copy(isRequired = checked)
                                    onSaveChecklistTemplates(updated)
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "${item.propertyType} template",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // Summary Stats
        val pendingCount = reviews.count { it.reviewStatus == QaReviewStatus.PENDING_REVIEW }
        val highCount = reviews.count { it.severity == QaSeverity.HIGH && it.reviewStatus == QaReviewStatus.PENDING_REVIEW }
        Text(
            text = "Admin QA Review Queue • $pendingCount pending ($highCount high priority)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold
        )

        if (reviews.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No QA reviews generated yet. Tap 'Scan Reports' to audit recent service reports against your configured completion checklists, photo verification, and chemistry safety bounds.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            reviews.take(25).forEach { review ->
                val findings = remember(review.exceptionsJson) {
                    ServiceQualityAssuranceEngine.parseFindings(review.exceptionsJson)
                }
                val sevColor = when (review.severity) {
                    QaSeverity.HIGH -> MaterialTheme.colorScheme.error
                    QaSeverity.WARNING -> Color(0xFFD97706)
                    else -> Color(0xFF15803D)
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, sevColor.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(review.customerName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${review.technicianName} • ${formatShortTimestamp(review.serviceTimestamp)} • Checklist ${review.checklistCompletionPercent}% • Photo ${if (review.photoVerified) "✓" else "Missing"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(text = review.reviewStatus.replace("_", " "), color = sevColor)
                        }

                        findings.forEach { finding ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = if (finding.severity == QaSeverity.HIGH) MaterialTheme.colorScheme.error else Color(0xFFD97706),
                                    modifier = Modifier.size(15.dp)
                                )
                                Column {
                                    Text(finding.title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    Text(finding.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        if (review.aiAdvisorySummary.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "AI Advisory (Non-Punitive): ${review.aiAdvisorySummary}",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }

                        if (review.adminNotes.isNotBlank()) {
                            Text(
                                text = "Admin Review Note (${review.reviewedBy}): ${review.adminNotes}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        if (activeNoteReviewId == review.id) {
                            OutlinedTextField(
                                value = adminNoteDraft,
                                onValueChange = { adminNoteDraft = it },
                                label = { Text("Coaching or follow-up note (optional)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    onClick = {
                                        onUpdateReviewStatus(review, QaReviewStatus.APPROVED, adminNoteDraft)
                                        activeNoteReviewId = null
                                        adminNoteDraft = ""
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) { Text("Approve", fontSize = 12.sp) }
                                OutlinedButton(
                                    onClick = {
                                        onUpdateReviewStatus(review, QaReviewStatus.COACHING_NOTE, adminNoteDraft)
                                        activeNoteReviewId = null
                                        adminNoteDraft = ""
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) { Text("Coach", fontSize = 12.sp) }
                                OutlinedButton(
                                    onClick = {
                                        onUpdateReviewStatus(review, QaReviewStatus.FOLLOW_UP_NEEDED, adminNoteDraft)
                                        activeNoteReviewId = null
                                        adminNoteDraft = ""
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) { Text("Follow Up", fontSize = 12.sp) }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                if (aiQaAssistEnabled) {
                                    TextButton(
                                        onClick = { onRequestAiAdvisory(review) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("AI Advisory")
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        activeNoteReviewId = review.id
                                        adminNoteDraft = review.adminNotes
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("qa_review_action_${review.id}")
                                ) {
                                    Text("Review", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun OperationalAutomationTabContent(
    rules: List<AutomationRuleEntity>,
    executions: List<AutomationExecutionEntity>,
    onToggleRule: (AutomationRuleEntity, Boolean) -> Unit,
    onRunScheduledScan: () -> Unit,
    onApproveExecution: (AutomationExecutionEntity) -> Unit,
    onRejectExecution: (AutomationExecutionEntity) -> Unit,
    onRetryExecution: (AutomationExecutionEntity) -> Unit,
    scheduleIntervalHours: Int = com.example.util.AutomationScheduleConfig.DEFAULT_INTERVAL_HOURS,
    onUpdateScheduleInterval: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val pendingApprovals = remember(executions) {
        executions.filter { AutomationExecutionStatus.isAwaitingApproval(it.status) }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("operational_automation_tab"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Safeguard, Per-Tenant Schedule & Run Now Header
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Trigger–Condition–Action Engine", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                        Text(
                            text = "Explicit 7-state lifecycle (QUEUED → AWAITING APPROVAL → RUNNING → SUCCEEDED / RETRYING / FAILED / CANCELLED) with atomic cross-device leases and preserved retry history. Sensitive actions enforce server-side Admin authorization.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = "Company Scan Cadence (Independent Per Tenant)",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    com.example.util.AutomationScheduleConfig.SUPPORTED_INTERVAL_HOURS.forEach { hours ->
                        androidx.compose.material3.FilterChip(
                            selected = scheduleIntervalHours == hours,
                            onClick = { onUpdateScheduleInterval(hours) },
                            label = { Text("Every ${hours}h", fontSize = 11.sp) },
                            modifier = Modifier.testTag("automation_interval_${hours}h")
                        )
                    }
                }
                Text(
                    text = "Execution hosts: Trusted Cloud Functions scheduler (runs independently of Android devices) + Android WorkManager offline fallback using shared SHA-256 idempotency keys & transactional leases.",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onRunScheduledScan,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("automation_run_scan_btn")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Run Scheduled Automation Scan Now", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Pending Admin Authorization Queue
        if (pendingApprovals.isNotEmpty()) {
            Text(
                text = "Awaiting Admin Authorization (${pendingApprovals.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFFD97706)
            )
            pendingApprovals.forEach { exec ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFD97706).copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, Color(0xFFD97706).copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(exec.ruleName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.ExtraBold)
                        Text(
                            text = "${exec.targetEntityName} • Action: ${exec.actionType.replace("_", " ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(exec.resultSummary, style = MaterialTheme.typography.bodySmall)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onApproveExecution(exec) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("automation_approve_${exec.id}")
                            ) {
                                Text("Authorize & Execute", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { onRejectExecution(exec) },
                                modifier = Modifier
                                    .weight(0.7f)
                                    .heightIn(min = 48.dp)
                                    .testTag("automation_reject_${exec.id}")
                            ) {
                                Text("Reject")
                            }
                        }
                    }
                }
            }
        }

        // Configurable Rules List
        Text(
            text = "Automation Rules (${rules.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold
        )
        rules.forEach { rule ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(rule.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        Text(rule.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "Trigger: ${rule.triggerType} • ${if (rule.requiresAdminApproval) "Admin Approval Gate" else "Auto Advisory"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 10.sp
                        )
                    }
                    Switch(
                        checked = rule.isEnabled,
                        onCheckedChange = { onToggleRule(rule, it) },
                        modifier = Modifier.testTag("automation_rule_toggle_${rule.id}")
                    )
                }
            }
        }

        HorizontalDivider()

        // Persistent Execution History & Audit Trail
        Text(
            text = "Execution History & Audit Log (${executions.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold
        )
        if (executions.isEmpty()) {
            Text(
                text = "No executions recorded yet. Events fire automatically on service reports or when scheduled scans run.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            executions.take(20).forEach { exec ->
                val auditLogs = remember(exec.auditLogJson) {
                    OperationalAutomationEngine.parseAuditLog(exec.auditLogJson)
                }
                val attemptHistory = remember(exec.attemptHistoryJson) {
                    OperationalAutomationEngine.parseAttemptHistory(exec.attemptHistoryJson)
                }
                val normalizedStatus = AutomationExecutionStatus.normalize(exec.status)
                val statusColor = when (normalizedStatus) {
                    AutomationExecutionStatus.SUCCEEDED -> Color(0xFF15803D)
                    AutomationExecutionStatus.QUEUED -> Color(0xFF0284C7)
                    AutomationExecutionStatus.RUNNING -> Color(0xFF0F766E)
                    AutomationExecutionStatus.AWAITING_APPROVAL -> Color(0xFFD97706)
                    AutomationExecutionStatus.RETRYING -> Color(0xFFEA580C)
                    AutomationExecutionStatus.CANCELLED -> Color(0xFF64748B)
                    else -> MaterialTheme.colorScheme.error
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(exec.ruleName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            StatusPill(text = AutomationExecutionStatus.displayLabel(exec.status), color = statusColor)
                        }
                        Text(exec.resultSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "Host: ${exec.executionHost} • Attempts: ${attemptHistory.size} • Retries: ${exec.retryCount}/${exec.maxRetries}",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (attemptHistory.isNotEmpty()) {
                            attemptHistory.takeLast(2).forEach { att ->
                                val detail = att.errorMessage.ifBlank { att.resultSummary }.take(72)
                                Text(
                                    text = "Attempt #${att.attemptNumber} (${att.outcomeStatus}): $detail",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = if (att.errorMessage.isNotBlank()) MaterialTheme.colorScheme.error else Color(0xFF15803D)
                                )
                            }
                        }
                        auditLogs.lastOrNull()?.let { last ->
                            Text(
                                text = "Audit: ${last.event} by ${last.actor} (${formatShortTimestamp(last.timestampMillis)})",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        val canRetry = AutomationExecutionStatus.isRetryable(exec.status)
                        val canCancel = !AutomationExecutionStatus.isTerminal(exec.status) &&
                            !AutomationExecutionStatus.isAwaitingApproval(exec.status) &&
                            normalizedStatus != AutomationExecutionStatus.RUNNING
                        if (canRetry || canCancel) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (canRetry) {
                                    TextButton(
                                        onClick = { onRetryExecution(exec) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Retry Now")
                                    }
                                }
                                if (canCancel) {
                                    TextButton(
                                        onClick = { onRejectExecution(exec) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Cancel", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPill(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.14f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = color,
            fontSize = 10.sp,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

private fun formatShortTimestamp(millis: Long): String =
    SimpleDateFormat("MMM d, h:mm a", Locale.US).format(Date(millis))
