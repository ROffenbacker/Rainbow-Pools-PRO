package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.model.Customer
import com.example.data.model.Technician
import com.example.data.model.WorkOrder
import com.example.data.model.WorkOrderServiceReport
import com.example.ui.theme.LocalIsDarkTheme
import com.example.util.ReportShareHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Compact banner shown on Route and Service Report tabs whenever there are active
 * Repairs / Work Orders requiring their own dedicated Repair Service Report with photos.
 */
@Composable
fun AssignedRepairsQuickBanner(
    workOrders: List<WorkOrder>,
    onOpenRepairReport: (WorkOrder) -> Unit,
    onQuickStartWorkOrder: ((WorkOrder) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val activeRepairs = remember(workOrders) {
        workOrders.filter {
            val st = it.status.trim().uppercase()
            st != "COMPLETED" && st != "BILLED" && st != "ARCHIVED" && st != "CANCELLED"
        }
    }
    val completedRepairs = remember(workOrders) {
        workOrders.filter {
            val st = it.status.trim().uppercase()
            st == "COMPLETED" || st == "BILLED"
        }
    }
    if (activeRepairs.isEmpty() && completedRepairs.isEmpty()) return

    var showAllActive by remember { mutableStateOf(false) }
    var showCompleted by remember { mutableStateOf(false) }
    val urgentCount = remember(activeRepairs) {
        activeRepairs.count { it.priority.equals("Urgent", ignoreCase = true) }
    }
    val visibleList = if (showCompleted) {
        completedRepairs
    } else if (showAllActive) {
        activeRepairs
    } else {
        activeRepairs.take(3)
    }

    val isDark = LocalIsDarkTheme.current
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isDark) Color(0xFF1E1B4B).copy(alpha = 0.72f) else Color(0xFFEEF2FF)
        ),
        border = BorderStroke(1.2.dp, Color(0xFF4F46E5).copy(alpha = 0.5f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("assigned_repairs_banner")
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Default.Build,
                        contentDescription = null,
                        tint = if (isDark) Color(0xFFA5B4FC) else Color(0xFF4338CA),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Repairs & Work Orders (${activeRepairs.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp),
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isDark) Color(0xFFE0E7FF) else Color(0xFF1E1B4B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (urgentCount > 0) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFFDC2626)
                        ) {
                            Text(
                                text = "$urgentCount Urgent",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                if (completedRepairs.isNotEmpty()) {
                    Surface(
                        onClick = { showCompleted = !showCompleted },
                        shape = RoundedCornerShape(999.dp),
                        color = if (showCompleted) Color(0xFF059669) else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, if (showCompleted) Color(0xFF059669) else Color(0xFF4F46E5).copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = if (showCompleted) "Active (${activeRepairs.size})" else "Done (${completedRepairs.size})",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.Bold,
                            color = if (showCompleted) Color.White else (if (isDark) Color(0xFFC7D2FE) else Color(0xFF3730A3)),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    Text(
                        text = "Report + Photos",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Bold,
                        color = if (isDark) Color(0xFFA5B4FC) else Color(0xFF4338CA),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            visibleList.forEach { wo ->
                val rep = wo.effectiveReport()
                val (prioColor, _) = workOrderPriorityStyle(wo.priority)
                val dueBadge = remember(wo.scheduledDate, wo.status) {
                    resolveScheduleUrgencyBadge(wo.scheduledDate, wo.status)
                }
                val normSt = wo.status.trim().uppercase(Locale.US)
                val canStart = (normSt == "OPEN" || normSt == "SCHEDULED") && onQuickStartWorkOrder != null
                Surface(
                    onClick = { onOpenRepairReport(wo) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, prioColor.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (normSt == "COMPLETED" || normSt == "BILLED") Color(0xFF059669) else prioColor)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${wo.category} • ${wo.customerName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (dueBadge != null) {
                                        Surface(
                                            shape = RoundedCornerShape(5.dp),
                                            color = dueBadge.color.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = dueBadge.label,
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                                fontWeight = FontWeight.Black,
                                                color = dueBadge.color,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "${wo.status.replace('_', ' ')} • ${rep.photos.size} photo(s) • ${if (rep.isCompleteReady()) "Report ready" else if (rep.hasRequiredWorkDetails()) "Draft saved" else "Needs report & photo"}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                    color = if (rep.isCompleteReady()) Color(0xFF047857) else Color(0xFFB45309),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        val displayNotes = remember(wo.notes) {
                            wo.notes
                                .replace(Regex("\\[(?:ESTIMATE SUMMARY|PROPOSAL[^\\]]*)[^\\]]*\\]", RegexOption.IGNORE_CASE)) { match ->
                                    match.value
                                        .removePrefix("[")
                                        .removeSuffix("]")
                                        .replace(Regex("^ESTIMATE SUMMARY:\\s*", RegexOption.IGNORE_CASE), "Estimate: ")
                                }
                                .trim()
                        }
                        if (displayNotes.isNotBlank()) {
                            Text(
                                text = displayNotes,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 16.dp)
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                        ) {
                            if (canStart) {
                                OutlinedButton(
                                    onClick = { onQuickStartWorkOrder?.invoke(wo) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 40.dp),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Start Job", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            FilledTonalButton(
                                onClick = { onOpenRepairReport(wo) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 40.dp)
                                    .testTag("open_repair_report_btn_${wo.id}"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Repair Report", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            if (!showCompleted && activeRepairs.size > 3) {
                TextButton(
                    onClick = { showAllActive = !showAllActive },
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .heightIn(min = 40.dp)
                        .testTag("assigned_repairs_expand_btn")
                ) {
                    Icon(
                        imageVector = if (showAllActive) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (showAllActive) "Show Fewer" else "View All ${activeRepairs.size} Assigned Repairs",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

private data class WorkOrderPresetTemplate(
    val label: String,
    val category: String,
    val estimate: Double,
    val priority: String,
    val notes: String
)

private val WORK_ORDER_PRESETS = listOf(
    WorkOrderPresetTemplate("Filter Clean • $145", "Filter Clean", 145.0, "Normal", "Full filter breakdown, cartridge/grid rinse, O-ring lube, and PSI check."),
    WorkOrderPresetTemplate("Pump / Motor • $285", "Pump / Motor Repair", 285.0, "High", "Inspect pump motor, shaft seal, capacitor, and flow rate; restore prime."),
    WorkOrderPresetTemplate("Salt Cell • $95", "Salt Cell Service", 95.0, "Normal", "Inspect salt cell plates, perform gentle acid descaling wash, verify salinity."),
    WorkOrderPresetTemplate("Green-to-Clean • $325", "Green-to-Clean", 325.0, "High", "Shock algae bloom, brush walls/steps, vacuum to waste, and rebalance water."),
    WorkOrderPresetTemplate("Heater Repair • $165", "Heater Repair", 165.0, "Normal", "Diagnostic check on igniter, pressure switch, thermal regulator, and flow."),
    WorkOrderPresetTemplate("Leak Check • $135", "Leak / Plumbing", 135.0, "Urgent", "Inspect return/suction unions, multiport gasket, and equipment pad plumbing.")
)

private val REPAIR_REPORT_QUICK_SNIPPETS = listOf(
    "Filter Clean" to "Disassembled filter housing, thoroughly rinsed cartridges/grids, lubricated tank O-ring, reassembled, bled air, and verified normal operating PSI.",
    "Shaft Seal / Pump" to "Replaced pump shaft seal and diffuser O-ring, re-primed circulation pump, and verified strong flow with zero leaks at the equipment pad.",
    "Salt Cell Wash" to "Removed salt chlorine generator cell, performed gentle descaling acid wash, rinsed clean, reinstalled, and verified normal salinity and chlorine production.",
    "Heater Check" to "Inspected heater pressure switch, igniter, and thermal regulator; cleared debris, verified proper water flow, and confirmed stable burner ignition.",
    "Leak / Union Fix" to "Replaced worn plumbing union O-ring and re-sealed fittings on equipment pad; pressure-tested system under full flow with zero active drips."
)

internal fun workOrderPriorityStyle(priority: String): Pair<Color, String> = when (priority.lowercase(Locale.US)) {
    "urgent" -> Color(0xFFDC2626) to "URGENT"
    "high" -> Color(0xFFD97706) to "HIGH"
    else -> Color(0xFF0284C7) to "NORMAL"
}

private data class ScheduleUrgencyBadge(
    val label: String,
    val color: Color
)

private fun resolveScheduleUrgencyBadge(scheduledDate: String, status: String): ScheduleUrgencyBadge? {
    val normStatus = status.trim().uppercase(Locale.US)
    if (normStatus == "COMPLETED" || normStatus == "BILLED" || normStatus == "ARCHIVED") return null
    val trimmed = scheduledDate.trim()
    if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(trimmed)) return null
    return runCatching {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val sched = fmt.parse(trimmed) ?: return null
        val todayStr = fmt.format(Date())
        val today = fmt.parse(todayStr) ?: return null
        when {
            sched.before(today) -> ScheduleUrgencyBadge("OVERDUE", Color(0xFFDC2626))
            sched == today -> ScheduleUrgencyBadge("DUE TODAY", Color(0xFFD97706))
            else -> null
        }
    }.getOrNull()
}

private fun formatOffsetDate(daysFromToday: Int): String {
    val cal = Calendar.getInstance()
    cal.add(Calendar.DAY_OF_YEAR, daysFromToday)
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
}

private fun workOrderLifecycleStep(wo: WorkOrder, isReportReady: Boolean): Int = when (wo.status.uppercase(Locale.US)) {
    "ARCHIVED", "BILLED" -> 3
    "COMPLETED" -> 2
    "IN_PROGRESS" -> if (isReportReady) 2 else 1
    "SCHEDULED" -> 0
    else -> 0
}

@Composable
private fun WorkOrderLifecycleStepper(
    activeStep: Int,
    accentColor: Color,
    isBilled: Boolean
) {
    val labels = listOf("Dispatch", "In Progress", "Report Proof", "Billed")
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        labels.forEachIndexed { idx, label ->
            val reached = isBilled || activeStep >= idx
            val current = !isBilled && activeStep == idx
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.5.dp)
                            .background(
                                if (idx == 0) Color.Transparent
                                else if (reached) accentColor else MaterialTheme.colorScheme.outlineVariant
                            )
                    )
                    Box(
                        modifier = Modifier
                            .size(if (current) 12.dp else 9.dp)
                            .clip(CircleShape)
                            .background(if (reached) accentColor else MaterialTheme.colorScheme.outlineVariant)
                            .then(
                                if (current) Modifier.border(2.dp, accentColor.copy(alpha = 0.28f), CircleShape)
                                else Modifier
                            )
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.5.dp)
                            .background(
                                if (idx == labels.lastIndex) Color.Transparent
                                else if (isBilled || activeStep > idx) accentColor else MaterialTheme.colorScheme.outlineVariant
                            )
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    fontWeight = if (current || isBilled) FontWeight.ExtraBold else FontWeight.Medium,
                    color = if (reached) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RepairWorkOrderCard(
    workOrder: WorkOrder,
    hasAdminAccess: Boolean,
    onOpenRepairReport: () -> Unit,
    onEditWorkOrder: () -> Unit,
    onBillWorkOrder: () -> Unit,
    onDeleteWorkOrder: () -> Unit,
    onQuickStartWorkOrder: (() -> Unit)? = null,
    onArchiveWorkOrder: (() -> Unit)? = null,
    onRestoreWorkOrder: (() -> Unit)? = null,
    onEmailRepairReport: (() -> Unit)? = null,
    onOpenCustomerProfile: (() -> Unit)? = null,
    customerAddress: String = "",
    customerPhone: String = "",
    onNavigateClick: (() -> Unit)? = null,
    onCallClick: (() -> Unit)? = null,
    onOpenEstimator: (() -> Unit)? = null,
    jobVariance: com.example.data.model.JobProfitabilityVariance? = null,
    onPreviewProposal: (() -> Unit)? = null,
    onLogActuals: (() -> Unit)? = null,
    onConvertToWorkOrder: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val themeMode = com.example.ui.theme.LocalAppThemeMode.current
    val rep = workOrder.effectiveReport()
    val isReady = workOrder.isRepairReportCompleteReady()
    val photoCount = rep.photos.size
    val isEmailed = (rep.sentToCustomerAt ?: 0L) > 0L
    val normStatus = workOrder.status.trim().uppercase(Locale.US)
    val isArchived = normStatus == "ARCHIVED"
    val isBilled = normStatus == "BILLED" || isArchived
    val isDone = normStatus == "COMPLETED" || isBilled
    val canQuickStart = (normStatus == "OPEN" || normStatus == "SCHEDULED") && onQuickStartWorkOrder != null
    val scheduleUrgency = remember(workOrder.scheduledDate, workOrder.status) {
        resolveScheduleUrgencyBadge(workOrder.scheduledDate, workOrder.status)
    }
    var lightboxPhotoIndex by remember { mutableStateOf<Int?>(null) }

    val statusColor = when (normStatus) {
        "ARCHIVED" -> if (isDark) Color(0xFF94A3B8) else Color(0xFF475569)
        "COMPLETED", "BILLED" -> if (isDark) Color(0xFF34D399) else Color(0xFF047857)
        "IN_PROGRESS" -> MaterialTheme.colorScheme.primary
        else -> Color(0xFFD97706)
    }
    val (priorityColor, priorityLabel) = workOrderPriorityStyle(workOrder.priority)
    val ribbonGradient = when {
        isDone -> listOf(Color(0xFF059669), Color(0xFF10B981), Color(0xFF34D399))
        workOrder.priority.equals("Urgent", ignoreCase = true) ->
            listOf(Color(0xFFB91C1C), Color(0xFFDC2626), Color(0xFFF97316))
        workOrder.priority.equals("High", ignoreCase = true) ->
            listOf(Color(0xFFB45309), Color(0xFFF59E0B), Color(0xFFFBBF24))
        else ->
            com.example.ui.theme.resolveCardHeroGradientColors(themeMode, isDark)
    }
    val lifecycleStep = workOrderLifecycleStep(workOrder, isReady)
    val currencyStr = remember(workOrder.estimate) {
        NumberFormat.getCurrencyInstance(Locale.US).format(workOrder.estimate)
    }
    val statusDisplayLabel = remember(normStatus) {
        when (normStatus) {
            "IN_PROGRESS" -> "IN PROGRESS"
            else -> normStatus
        }
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (workOrder.priority.equals("Urgent", ignoreCase = true) && !isDone) 1.5.dp else 1.dp,
            color = if (workOrder.priority.equals("Urgent", ignoreCase = true) && !isDone) {
                priorityColor.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable {
                if (hasAdminAccess) onEditWorkOrder() else onOpenRepairReport()
            }
            .testTag("work_order_card_${workOrder.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Priority / Status Gradient Top Accent Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .background(Brush.horizontalGradient(ribbonGradient))
            )

            Column(modifier = Modifier.padding(14.dp)) {
                // Top Row: Category/Status Badges on left, Prominent Estimate Pill on right
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = workOrder.category,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = priorityColor.copy(alpha = if (isDark) 0.24f else 0.13f),
                            border = BorderStroke(0.8.dp, priorityColor.copy(alpha = 0.4f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                if (workOrder.priority.equals("Urgent", ignoreCase = true) ||
                                    workOrder.priority.equals("High", ignoreCase = true)
                                ) {
                                    Icon(
                                        imageVector = if (workOrder.priority.equals("Urgent", ignoreCase = true)) {
                                            Icons.Default.LocalFireDepartment
                                        } else {
                                            Icons.Default.Bolt
                                        },
                                        contentDescription = null,
                                        tint = priorityColor,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                }
                                Text(
                                    text = priorityLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                    fontWeight = FontWeight.Black,
                                    color = priorityColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = statusColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = statusDisplayLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                fontWeight = FontWeight.Black,
                                color = statusColor,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                        if (scheduleUrgency != null) {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = scheduleUrgency.color.copy(alpha = if (isDark) 0.25f else 0.14f),
                                border = BorderStroke(0.8.dp, scheduleUrgency.color.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = scheduleUrgency.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    fontWeight = FontWeight.Black,
                                    color = scheduleUrgency.color,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                        workOrder.estimateBreakdown?.let { eb ->
                            if (hasAdminAccess && eb.achievedGrossMarginPercent > 0.0) {
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = Color(0xFF059669).copy(alpha = if (isDark) 0.24f else 0.13f),
                                    border = BorderStroke(0.8.dp, Color(0xFF10B981).copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = "${String.format(Locale.US, "%.0f", eb.achievedGrossMarginPercent)}% GM",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        fontWeight = FontWeight.Black,
                                        color = if (isDark) Color(0xFF6EE7B7) else Color(0xFF047857),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            if (eb.hasDigitalSignature) {
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = Color(0xFF0284C7).copy(alpha = if (isDark) 0.24f else 0.13f)
                                ) {
                                    Text(
                                        text = "Signed",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        fontWeight = FontWeight.Black,
                                        color = if (isDark) Color(0xFF7DD3FC) else Color(0xFF0369A1),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            if (eb.equipmentReserved) {
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = Color(0xFF7C3AED).copy(alpha = if (isDark) 0.24f else 0.13f)
                                ) {
                                    Text(
                                        text = "Parts Reserved",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        fontWeight = FontWeight.Black,
                                        color = if (isDark) Color(0xFFC4B5FD) else Color(0xFF6D28D9),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            if (eb.isConvertedToWorkOrder) {
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = Color(0xFF0284C7).copy(alpha = if (isDark) 0.24f else 0.13f)
                                ) {
                                    Text(
                                        text = "WO Converted",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        fontWeight = FontWeight.Black,
                                        color = if (isDark) Color(0xFF7DD3FC) else Color(0xFF0369A1),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            if (hasAdminAccess && jobVariance?.hasRecordedActuals == true) {
                                val varGood = jobVariance.marginVariancePoints >= -1.0
                                val varColor = if (varGood) Color(0xFF059669) else Color(0xFFDC2626)
                                val deltaStr = "${if (jobVariance.marginVariancePoints >= 0) "+" else ""}${String.format(Locale.US, "%.1f", jobVariance.marginVariancePoints)}pp"
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = varColor.copy(alpha = if (isDark) 0.26f else 0.13f),
                                    border = BorderStroke(0.8.dp, varColor.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = "Act ${String.format(Locale.US, "%.0f", jobVariance.actualGrossMarginPercent)}% ($deltaStr)",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        fontWeight = FontWeight.Black,
                                        color = if (isDark) (if (varGood) Color(0xFF6EE7B7) else Color(0xFFFCA5A5)) else varColor,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (hasAdminAccess) {
                        Spacer(modifier = Modifier.width(10.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isDark) statusColor.copy(alpha = 0.18f) else statusColor.copy(alpha = 0.09f),
                            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.3f))
                        ) {
                            Column(
                                horizontalAlignment = Alignment.End,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = if (isBilled) "BILLED" else "ESTIMATE",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, letterSpacing = 0.7.sp),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = currencyStr,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    color = statusColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Full-width Customer Name + Ticket ID (never cramped beside the price pill)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (onOpenCustomerProfile != null) {
                                Modifier.clickable { onOpenCustomerProfile() }
                            } else Modifier
                        )
                ) {
                    Text(
                        text = workOrder.customerName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "#${workOrder.id.takeLast(6).uppercase(Locale.US)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Spacer(modifier = Modifier.height(3.dp))

                // Full-width Technician + Scheduled Date (tech name yields space so full date always stays visible)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = workOrder.assignedTechnician.ifBlank { "Unassigned" },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Icon(
                        imageVector = Icons.Default.CalendarToday,
                        contentDescription = null,
                        tint = scheduleUrgency?.color ?: MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = workOrder.scheduledDate.ifBlank { "Flexible" },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (scheduleUrgency != null) FontWeight.Bold else FontWeight.Normal,
                        color = scheduleUrgency?.color ?: MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                if (customerAddress.isNotBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = customerAddress,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }

                if (workOrder.notes.isNotBlank()) {
                    Spacer(modifier = Modifier.height(7.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = workOrder.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 4-Step Visual Workflow Stepper
                WorkOrderLifecycleStepper(
                    activeStep = lifecycleStep,
                    accentColor = statusColor,
                    isBilled = isBilled
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Dedicated Assigned Repair Service Report Status Pill + Inline Photo Strip
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = when {
                        isReady && isDark -> Color(0xFF064E3B).copy(alpha = 0.45f)
                        isReady -> Color(0xFFECFDF5)
                        isDark -> Color(0xFF78350F).copy(alpha = 0.35f)
                        else -> Color(0xFFFFFBEB)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isReady) Color(0xFF10B981).copy(alpha = 0.55f) else Color(0xFFF59E0B).copy(alpha = 0.55f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenRepairReport() }
                        .testTag("wo_assigned_report_status_${workOrder.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = (if (isReady) Color(0xFF10B981) else Color(0xFFF59E0B)).copy(alpha = 0.2f),
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isReady) Icons.Default.CheckCircle else Icons.Default.PhotoCamera,
                                            contentDescription = null,
                                            tint = if (isReady) Color(0xFF059669) else Color(0xFFD97706),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "Repair Report ${rep.id.take(14)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (isEmailed) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = Color(0xFF059669).copy(alpha = 0.20f)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.MarkEmailRead,
                                                        contentDescription = null,
                                                        tint = if (isDark) Color(0xFF6EE7B7) else Color(0xFF047857),
                                                        modifier = Modifier.size(11.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text(
                                                        text = "Emailed",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (isDark) Color(0xFF6EE7B7) else Color(0xFF047857),
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Text(
                                        text = if (isReady) {
                                            "Documented • $photoCount photo(s) attached${if (rep.equipmentTested) " • Pressure tested" else ""}"
                                        } else {
                                            "Needs: ${workOrder.missingCompletionRequirements().joinToString(" + ")}"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                        color = if (isReady) {
                                            if (isDark) Color(0xFF6EE7B7) else Color(0xFF047857)
                                        } else {
                                            if (isDark) Color(0xFFFCD34D) else Color(0xFFB45309)
                                        },
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PhotoCamera,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "$photoCount",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Black,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        // Inline thumbnail preview strip when repair proof photos are attached (tap any photo to inspect fullscreen)
                        if (rep.photos.isNotEmpty()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                rep.photos.take(4).forEachIndexed { idx, photo ->
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF0F172A))
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                                            .clickable { lightboxPhotoIndex = idx }
                                    ) {
                                        AsyncImage(
                                            model = ReportShareHelper.decodePhotoModelForCompose(photo),
                                            contentDescription = "Inspect repair photo ${idx + 1}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                if (rep.photos.size > 4) {
                                    Surface(
                                        onClick = { lightboxPhotoIndex = 4 },
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "+${rep.photos.size - 4}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Black,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Clean 2-Tier Action Toolbar (Primary Workflow Row + Evenly Spaced Utility Row; zero orphaned icons)
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = onOpenRepairReport,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1.35f)
                                .height(44.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("wo_open_report_button_${workOrder.id}")
                        ) {
                            Icon(Icons.Default.Assignment, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (isReady) "Repair Report" else "Complete",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (canQuickStart) {
                            FilledTonalButton(
                                onClick = { onQuickStartWorkOrder?.invoke() },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(0.85f)
                                    .height(44.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("wo_quick_start_button_${workOrder.id}")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("Start", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }

                        if (hasAdminAccess && isReady && onEmailRepairReport != null) {
                            OutlinedButton(
                                onClick = onEmailRepairReport,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(0.95f)
                                    .height(44.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("wo_email_report_button_${workOrder.id}")
                            ) {
                                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isEmailed) "Resend" else "Email",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        if (hasAdminAccess && !isBilled) {
                            FilledTonalButton(
                                onClick = onBillWorkOrder,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = if (isReady) Color(0xFF059669).copy(alpha = if (isDark) 0.28f else 0.14f) else MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = if (isReady) (if (isDark) Color(0xFF6EE7B7) else Color(0xFF047857)) else MaterialTheme.colorScheme.onSecondaryContainer
                                ),
                                modifier = Modifier
                                    .weight(0.8f)
                                    .height(44.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("wo_bill_button_${workOrder.id}")
                            ) {
                                Icon(Icons.Default.Receipt, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("Bill", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        } else if (hasAdminAccess && normStatus == "BILLED" && onArchiveWorkOrder != null) {
                            FilledTonalButton(
                                onClick = onArchiveWorkOrder,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(0.95f)
                                    .height(44.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("wo_archive_button_${workOrder.id}")
                            ) {
                                Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("Archive", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        } else if (hasAdminAccess && isArchived && onRestoreWorkOrder != null) {
                            OutlinedButton(
                                onClick = onRestoreWorkOrder,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(0.95f)
                                    .height(44.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("wo_restore_button_${workOrder.id}")
                            ) {
                                Icon(Icons.Default.Unarchive, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("Restore", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }
                    }

                    val ebForActions = workOrder.estimateBreakdown
                    val showProposalBtn = ebForActions != null && onPreviewProposal != null
                    val showConvertBtn = hasAdminAccess && ebForActions != null && !ebForActions.isConvertedToWorkOrder && !isDone && onConvertToWorkOrder != null
                    val showActualsBtn = hasAdminAccess && ebForActions != null && onLogActuals != null
                    if (showProposalBtn || showConvertBtn || showActualsBtn) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (showProposalBtn) {
                                OutlinedButton(
                                    onClick = { onPreviewProposal?.invoke() },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .minimumInteractiveComponentSize()
                                        .testTag("wo_proposal_btn_${workOrder.id}")
                                ) {
                                    Text("Proposal", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }
                            if (showConvertBtn) {
                                FilledTonalButton(
                                    onClick = { onConvertToWorkOrder?.invoke() },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1.1f)
                                        .height(40.dp)
                                        .minimumInteractiveComponentSize()
                                        .testTag("wo_convert_btn_${workOrder.id}")
                                ) {
                                    Text("Convert WO", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }
                            if (showActualsBtn) {
                                OutlinedButton(
                                    onClick = { onLogActuals?.invoke() },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .minimumInteractiveComponentSize()
                                        .testTag("wo_actuals_btn_${workOrder.id}")
                                ) {
                                    Text(
                                        text = if (ebForActions?.hasRecordedActuals == true) "Variance" else "Actuals",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    val hasNav = customerAddress.isNotBlank() && onNavigateClick != null
                    val hasCall = customerPhone.isNotBlank() && onCallClick != null
                    if (hasNav || hasCall || hasAdminAccess || onOpenEstimator != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (onOpenEstimator != null) {
                                OutlinedButton(
                                    onClick = onOpenEstimator,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1.1f)
                                        .height(40.dp)
                                        .minimumInteractiveComponentSize()
                                        .testTag("wo_open_estimator_btn_${workOrder.id}")
                                ) {
                                    Text(
                                        text = if (workOrder.estimateBreakdown != null) "Estimate" else "Price",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            if (hasNav) {
                                OutlinedButton(
                                    onClick = { onNavigateClick?.invoke() },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.Directions, contentDescription = "Navigate to pool", modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Nav", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                                }
                            }

                            if (hasCall) {
                                OutlinedButton(
                                    onClick = { onCallClick?.invoke() },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.Call, contentDescription = "Call customer", modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Call", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                                }
                            }

                            if (hasAdminAccess) {
                                OutlinedButton(
                                    onClick = onEditWorkOrder,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit work order", modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Edit", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                                }
                                OutlinedButton(
                                    onClick = onDeleteWorkOrder,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .width(48.dp)
                                        .height(40.dp)
                                        .minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Delete work order",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Fullscreen Interactive Photo Lightbox when tapping any repair photo thumbnail
    val activeIdx = lightboxPhotoIndex
    if (activeIdx != null && rep.photos.isNotEmpty()) {
        val safeIdx = activeIdx.coerceIn(0, rep.photos.lastIndex)
        Dialog(
            onDismissRequest = { lightboxPhotoIndex = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                color = Color(0xFF020617).copy(alpha = 0.96f),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    AsyncImage(
                        model = ReportShareHelper.decodePhotoModelForCompose(rep.photos[safeIdx]),
                        contentDescription = "Repair proof photo ${safeIdx + 1} of ${rep.photos.size}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 52.dp)
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${workOrder.category} • ${workOrder.customerName}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Photo ${safeIdx + 1} of ${rep.photos.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF94A3B8)
                            )
                        }
                        IconButton(
                            onClick = { lightboxPhotoIndex = null },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close photo", tint = Color.White)
                        }
                    }
                    if (rep.photos.size > 1) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalButton(
                                onClick = { lightboxPhotoIndex = if (safeIdx > 0) safeIdx - 1 else rep.photos.lastIndex },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous photo")
                                Text("Prev", fontWeight = FontWeight.Bold)
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            FilledTonalButton(
                                onClick = { lightboxPhotoIndex = (safeIdx + 1) % rep.photos.size },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Next", fontWeight = FontWeight.Bold)
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next photo")
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Sleek high-density row view for scanning large repair dispatch queues rapidly.
 */
@Composable
fun CompactRepairWorkOrderRow(
    workOrder: WorkOrder,
    hasAdminAccess: Boolean,
    onOpenRepairReport: () -> Unit,
    onEditWorkOrder: () -> Unit,
    onQuickStartWorkOrder: (() -> Unit)? = null,
    onBillWorkOrder: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val rep = workOrder.effectiveReport()
    val isReady = workOrder.isRepairReportCompleteReady()
    val normStatus = workOrder.status.trim().uppercase(Locale.US)
    val isBilled = normStatus == "BILLED"
    val isDone = normStatus == "COMPLETED" || isBilled
    val canQuickStart = (normStatus == "OPEN" || normStatus == "SCHEDULED") && onQuickStartWorkOrder != null
    val (priorityColor, _) = workOrderPriorityStyle(workOrder.priority)
    val dueBadge = remember(workOrder.scheduledDate, workOrder.status) {
        resolveScheduleUrgencyBadge(workOrder.scheduledDate, workOrder.status)
    }
    val statusColor = when (normStatus) {
        "COMPLETED", "BILLED" -> if (isDark) Color(0xFF34D399) else Color(0xFF047857)
        "IN_PROGRESS" -> MaterialTheme.colorScheme.primary
        else -> Color(0xFFD97706)
    }
    val currencyStr = remember(workOrder.estimate) {
        NumberFormat.getCurrencyInstance(Locale.US).format(workOrder.estimate)
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (workOrder.priority.equals("Urgent", ignoreCase = true) && !isDone) {
                priorityColor.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable { if (hasAdminAccess) onEditWorkOrder() else onOpenRepairReport() }
            .testTag("work_order_compact_row_${workOrder.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(44.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (isDone) Color(0xFF10B981) else priorityColor)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = workOrder.customerName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (dueBadge != null) {
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = dueBadge.color.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = dueBadge.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                fontWeight = FontWeight.Black,
                                color = dueBadge.color,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "${workOrder.category} • ${workOrder.assignedTechnician} • ${workOrder.scheduledDate.ifBlank { "Flexible" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = normStatus.replace('_', ' '),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.ExtraBold,
                        color = statusColor
                    )
                    Text("•", fontSize = 10.sp, color = MaterialTheme.colorScheme.outline)
                    Text(
                        text = if (isReady) "✓ ${rep.photos.size} photo(s)" else "📷 ${rep.photos.size} pending",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Bold,
                        color = if (isReady) Color(0xFF059669) else Color(0xFFD97706)
                    )
                }
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (hasAdminAccess) {
                    Text(
                        text = currencyStr,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Black,
                        color = statusColor
                    )
                }
                when {
                    canQuickStart -> FilledTonalButton(
                        onClick = { onQuickStartWorkOrder?.invoke() },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.heightIn(min = 38.dp)
                    ) {
                        Text("Start", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    hasAdminAccess && normStatus == "COMPLETED" -> FilledTonalButton(
                        onClick = onBillWorkOrder,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFF059669).copy(alpha = 0.18f),
                            contentColor = if (isDark) Color(0xFF6EE7B7) else Color(0xFF047857)
                        ),
                        modifier = Modifier.heightIn(min = 38.dp)
                    ) {
                        Text("Bill", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    else -> OutlinedButton(
                        onClick = onOpenRepairReport,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.heightIn(min = 38.dp)
                    ) {
                        Text("Report", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * Compact, high-density spreadsheet-style table for Repairs & Work Orders.
 * Replaces bulky vertical cards so multiple work orders are scannable at a glance
 * with instant 1-tap lifecycle actions (Start -> Report -> Bill -> Archive / Restore).
 */
@Composable
fun RepairWorkOrderTable(
    orders: List<WorkOrder>,
    hasAdminAccess: Boolean,
    onOpenRepairReport: (WorkOrder) -> Unit,
    onEditWorkOrder: (WorkOrder) -> Unit,
    onQuickStartWorkOrder: (WorkOrder) -> Unit,
    onBillWorkOrder: (WorkOrder) -> Unit,
    onArchiveWorkOrder: (WorkOrder) -> Unit,
    onRestoreWorkOrder: (WorkOrder) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val headerBg = if (isDark) {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    }
    val altRowBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.22f else 0.25f)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("repairs_work_orders_table")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Table Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "CUSTOMER / REPAIR",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.5.sp),
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(1.85f)
                )
                Text(
                    text = "STATUS",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.5.sp),
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.width(68.dp)
                )
                if (hasAdminAccess) {
                    Text(
                        text = "EST.",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.5.sp),
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                        modifier = Modifier.width(54.dp)
                    )
                }
                Text(
                    text = "ACTION",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.5.sp),
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                    modifier = Modifier.width(80.dp)
                )
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Table Data Rows
            orders.forEachIndexed { index, wo ->
                val normStatus = wo.status.trim().uppercase(Locale.US)
                val rep = wo.effectiveReport()
                val isReady = wo.isRepairReportCompleteReady()
                val isArchived = normStatus == "ARCHIVED"
                val isBilled = normStatus == "BILLED"
                val isDone = normStatus == "COMPLETED" || isBilled || isArchived
                val (prioColor, _) = workOrderPriorityStyle(wo.priority)
                val dueBadge = resolveScheduleUrgencyBadge(wo.scheduledDate, wo.status)
                val statusColor = when (normStatus) {
                    "ARCHIVED" -> if (isDark) Color(0xFF94A3B8) else Color(0xFF475569)
                    "COMPLETED", "BILLED" -> if (isDark) Color(0xFF34D399) else Color(0xFF047857)
                    "IN_PROGRESS" -> MaterialTheme.colorScheme.primary
                    else -> Color(0xFFD97706)
                }
                val shortStatusLabel = when (normStatus) {
                    "OPEN" -> "OPEN"
                    "SCHEDULED" -> "SCHED"
                    "IN_PROGRESS" -> "ACTIVE"
                    "COMPLETED" -> "READY"
                    "BILLED" -> "BILLED"
                    "ARCHIVED" -> "ARCHIVED"
                    else -> normStatus.take(7)
                }
                val estCompact = if (wo.estimate == wo.estimate.toLong().toDouble()) {
                    "$${String.format(Locale.US, "%,d", wo.estimate.toLong())}"
                } else {
                    "$${String.format(Locale.US, "%,.0f", wo.estimate)}"
                }
                val techFirst = wo.assignedTechnician.substringBefore(' ').ifBlank { "Unassigned" }
                val dateShort = wo.scheduledDate.takeIf { it.length >= 10 }?.substring(5) ?: wo.scheduledDate.ifBlank { "Flex" }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (index % 2 == 1) altRowBg else Color.Transparent)
                        .clickable { if (hasAdminAccess) onEditWorkOrder(wo) else onOpenRepairReport(wo) }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("work_order_table_row_${wo.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Left priority/status bar + Customer / Category / Tech
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.weight(1.85f)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.5.dp)
                                .height(34.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    when {
                                        isArchived -> Color(0xFF94A3B8)
                                        isDone -> Color(0xFF10B981)
                                        else -> prioColor
                                    }
                                )
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = wo.customerName,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isArchived) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (dueBadge != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(dueBadge.color)
                                    )
                                }
                            }
                            Text(
                                text = "${wo.category} • $techFirst • $dateShort",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isReady) "✓ ${rep.photos.size} photo${if (rep.photos.size == 1) "" else "s"}" else "📷 Needs report",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                fontWeight = FontWeight.SemiBold,
                                color = if (isReady) Color(0xFF059669) else Color(0xFFD97706),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Status Pill Column
                    Box(
                        modifier = Modifier.width(68.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = statusColor.copy(alpha = if (isDark) 0.22f else 0.13f),
                            border = BorderStroke(0.75.dp, statusColor.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = shortStatusLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                fontWeight = FontWeight.ExtraBold,
                                color = statusColor,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }

                    // Estimate Amount Column
                    if (hasAdminAccess) {
                        Text(
                            text = estCompact,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = statusColor,
                            maxLines = 1,
                            softWrap = false,
                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                            modifier = Modifier.width(54.dp)
                        )
                    }

                    // Primary 1-Tap Action Column
                    Box(
                        modifier = Modifier.width(80.dp),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        when {
                            normStatus == "OPEN" || normStatus == "SCHEDULED" -> {
                                FilledTonalButton(
                                    onClick = { onQuickStartWorkOrder(wo) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .height(34.dp)
                                        .minimumInteractiveComponentSize()
                                        .testTag("wo_table_start_${wo.id}")
                                ) {
                                    Text("Start", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }
                            hasAdminAccess && normStatus == "COMPLETED" -> {
                                FilledTonalButton(
                                    onClick = { onBillWorkOrder(wo) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = Color(0xFF059669).copy(alpha = if (isDark) 0.28f else 0.16f),
                                        contentColor = if (isDark) Color(0xFF6EE7B7) else Color(0xFF047857)
                                    ),
                                    modifier = Modifier
                                        .height(34.dp)
                                        .minimumInteractiveComponentSize()
                                        .testTag("wo_table_bill_${wo.id}")
                                ) {
                                    Text("Bill", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }
                            hasAdminAccess && isBilled -> {
                                OutlinedButton(
                                    onClick = { onArchiveWorkOrder(wo) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .height(34.dp)
                                        .minimumInteractiveComponentSize()
                                        .testTag("wo_table_archive_${wo.id}")
                                ) {
                                    Text("Archive", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }
                            hasAdminAccess && isArchived -> {
                                OutlinedButton(
                                    onClick = { onRestoreWorkOrder(wo) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .height(34.dp)
                                        .minimumInteractiveComponentSize()
                                        .testTag("wo_table_restore_${wo.id}")
                                ) {
                                    Text("Restore", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }
                            else -> {
                                OutlinedButton(
                                    onClick = { onOpenRepairReport(wo) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .height(34.dp)
                                        .minimumInteractiveComponentSize()
                                        .testTag("wo_table_report_${wo.id}")
                                ) {
                                    Text("Report", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }

                if (index < orders.lastIndex) {
                    androidx.compose.material3.HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkOrderEditDialog(
    initial: WorkOrder?,
    customers: List<Customer>,
    technicians: List<Technician>,
    onDismiss: () -> Unit,
    onSave: (WorkOrder) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val woId = remember(initial) { initial?.id ?: "wo_${UUID.randomUUID().toString().take(8)}" }
    val defaultCust = remember(initial, customers) {
        customers.find { it.id == initial?.customerId } ?: customers.firstOrNull()
    }
    var selectedCustomer by remember { mutableStateOf(defaultCust) }
    var customerExpanded by remember { mutableStateOf(false) }

    var category by remember { mutableStateOf(initial?.category ?: "Pump / Motor Repair") }
    var categoryExpanded by remember { mutableStateOf(false) }

    var priority by remember { mutableStateOf(initial?.priority ?: "Normal") }
    var assignedTech by remember {
        mutableStateOf(
            initial?.assignedTechnician?.ifBlank { technicians.firstOrNull()?.name ?: "Robert Offenbacker" }
                ?: technicians.firstOrNull()?.name ?: "Robert Offenbacker"
        )
    }
    var techExpanded by remember { mutableStateOf(false) }
    var scheduledDate by remember {
        mutableStateOf(
            initial?.scheduledDate?.ifBlank {
                formatOffsetDate(0)
            } ?: formatOffsetDate(0)
        )
    }
    var estimateText by remember { mutableStateOf((initial?.estimate ?: 145.0).toString()) }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var status by remember { mutableStateOf(initial?.status ?: "OPEN") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val (prioColor, prioBadge) = workOrderPriorityStyle(priority)
    val previewEstimate = estimateText.toDoubleOrNull() ?: 0.0
    val headerBrush = when (priority.lowercase(Locale.US)) {
        "urgent" -> Brush.linearGradient(listOf(Color(0xFF450A0A), Color(0xFF991B1B), Color(0xFFDC2626)))
        "high" -> Brush.linearGradient(listOf(Color(0xFF451A03), Color(0xFF92400E), Color(0xFFD97706)))
        else -> Brush.linearGradient(
            com.example.ui.theme.resolveCardHeroGradientColors(
                com.example.ui.theme.LocalAppThemeMode.current,
                com.example.ui.theme.LocalIsDarkTheme.current
            )
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                shadowElevation = 12.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .fillMaxHeight(0.94f)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                // Branded Dispatch Studio Header + Live Work Order Ticket Preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerBrush)
                        .padding(horizontal = 18.dp, vertical = 16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White.copy(alpha = 0.18f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Build,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = if (initial == null) "Create Repair / Work Order" else "Edit Work Order",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "Ticket #${woId.take(12).uppercase(Locale.US)} • $prioBadge PRIORITY",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                            }
                        }

                        // Live Dispatch Ticket Preview Strip
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.13f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = category.uppercase(Locale.US),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, letterSpacing = 0.7.sp),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFFBAE6FD)
                                    )
                                    Text(
                                        text = selectedCustomer?.name ?: initial?.customerName ?: "Select Customer",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$assignedTech • ${scheduledDate.ifBlank { "Flexible" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.82f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = NumberFormat.getCurrencyInstance(Locale.US).format(previewEstimate),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Black,
                                        color = Color(0xFFFDE68A)
                                    )
                                    Text(
                                        text = status.replace('_', ' '),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White.copy(alpha = 0.9f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Scrollable Form Fields Body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    // Quick Job Preset Chips
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Quick Job Templates",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(WORK_ORDER_PRESETS) { preset ->
                                Surface(
                                    onClick = {
                                        category = preset.category
                                        estimateText = "%.2f".format(Locale.US, preset.estimate)
                                        priority = preset.priority
                                        if (notes.isBlank()) notes = preset.notes
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                                ) {
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }

                    ExposedDropdownMenuBox(
                        expanded = customerExpanded,
                        onExpandedChange = { customerExpanded = !customerExpanded }
                    ) {
                        OutlinedTextField(
                            value = selectedCustomer?.name ?: initial?.customerName ?: "Select Customer",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Customer") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = customerExpanded) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor()
                        )
                        ExposedDropdownMenu(
                            expanded = customerExpanded,
                            onDismissRequest = { customerExpanded = false }
                        ) {
                            customers.forEach { cust ->
                                DropdownMenuItem(
                                    text = { Text(cust.name) },
                                    onClick = {
                                        selectedCustomer = cust
                                        customerExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    ExposedDropdownMenuBox(
                        expanded = categoryExpanded,
                        onExpandedChange = { categoryExpanded = !categoryExpanded }
                    ) {
                        OutlinedTextField(
                            value = category,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Repair / Job Category") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor()
                        )
                        ExposedDropdownMenu(
                            expanded = categoryExpanded,
                            onDismissRequest = { categoryExpanded = false }
                        ) {
                            WorkOrder.REPAIR_CATEGORIES.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(cat) },
                                    onClick = {
                                        category = cat
                                        categoryExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    ExposedDropdownMenuBox(
                        expanded = techExpanded,
                        onExpandedChange = { techExpanded = !techExpanded }
                    ) {
                        OutlinedTextField(
                            value = assignedTech,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Assigned Technician") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = techExpanded) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor()
                        )
                        ExposedDropdownMenu(
                            expanded = techExpanded,
                            onDismissRequest = { techExpanded = false }
                        ) {
                            technicians.map { it.name }.distinct().forEach { name ->
                                DropdownMenuItem(
                                    text = { Text(name) },
                                    onClick = {
                                        assignedTech = name
                                        techExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = scheduledDate,
                            onValueChange = { scheduledDate = it },
                            label = { Text("Scheduled") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = estimateText,
                            onValueChange = { estimateText = it },
                            label = { Text("Estimate $") },
                            prefix = { Text("$", fontWeight = FontWeight.Bold) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Quick Schedule Date Chips
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val quickDates = listOf(
                            "Today" to formatOffsetDate(0),
                            "Tomorrow" to formatOffsetDate(1),
                            "+3 Days" to formatOffsetDate(3),
                            "+1 Week" to formatOffsetDate(7)
                        )
                        items(quickDates) { (label, dateStr) ->
                            val isSelected = scheduledDate == dateStr
                            Surface(
                                onClick = { scheduledDate = dateStr },
                                shape = RoundedCornerShape(999.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    // Semantic Priority Pills
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WorkOrder.PRIORITIES.forEach { p ->
                            val (pCol, _) = workOrderPriorityStyle(p)
                            val isSelected = priority == p
                            FilledTonalButton(
                                onClick = { priority = p },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = if (isSelected) pCol else MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                            ) {
                                Text(p, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }

                    // Workflow Status Selector
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = "Workflow Status",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(WorkOrder.STATUSES) { st ->
                                val selected = status.equals(st, ignoreCase = true)
                                Surface(
                                    onClick = {
                                        status = st
                                        validationError = null
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier.testTag("wo_edit_status_${st.lowercase(Locale.US)}")
                                ) {
                                    Text(
                                        text = st.replace('_', ' '),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Scope / Issue Description") },
                        minLines = 2,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = prioColor.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, prioColor.copy(alpha = 0.3f))
                    ) {
                        Text(
                            text = "Every work order gets its own separate Repair Service Report (wo_rep_${woId.take(10)}) requiring work details + photo proof before completion.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                }

                // Pinned Sticky Save Footer (always visible without scrolling)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        validationError?.let { errText ->
                            Text(
                                text = errText,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (initial != null && onDelete != null) {
                                OutlinedButton(
                                    onClick = onDelete,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .widthIn(min = 48.dp)
                                        .heightIn(min = 48.dp)
                                        .testTag("delete_work_order_edit_btn")
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete Work Order", modifier = Modifier.size(18.dp))
                                }
                            }
                            OutlinedButton(
                                onClick = onDismiss,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(0.8f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("Cancel", fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = {
                                    val cust = selectedCustomer
                                    val candidate = WorkOrder(
                                        id = woId,
                                        customerId = cust?.id ?: initial?.customerId ?: "general",
                                        customerName = cust?.name ?: initial?.customerName ?: "Pool Client",
                                        category = category,
                                        priority = priority,
                                        assignedTechnician = assignedTech,
                                        scheduledDate = scheduledDate.trim(),
                                        estimate = estimateText.toDoubleOrNull() ?: 0.0,
                                        status = status,
                                        notes = notes.trim(),
                                        createdAt = initial?.createdAt ?: System.currentTimeMillis(),
                                        lastModified = System.currentTimeMillis(),
                                        serviceReport = initial?.effectiveReport()?.copy(
                                            customerId = cust?.id ?: initial.customerId,
                                            customerName = cust?.name ?: initial.customerName,
                                            category = category,
                                            technicianName = assignedTech
                                        )
                                    )
                                    if (candidate.status in listOf("COMPLETED", "BILLED") && !candidate.isRepairReportCompleteReady()) {
                                        validationError = "Complete the assigned Repair Service Report with photos before marking ${candidate.status}."
                                    } else {
                                        onSave(candidate)
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1.4f)
                                    .heightIn(min = 48.dp)
                                    .testTag("save_work_order_confirm_btn")
                            ) {
                                Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save Work Order", fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
                }
            }
        }
    }
}

/**
 * Dedicated, separate Service Report Studio Dialog assigned exclusively to a single Repair / Work Order.
 * Requires Work Performed summary + at least 1 Photo Proof to mark the Repair / Work Order COMPLETED.
 */
@Composable
fun RepairServiceReportDialog(
    workOrder: WorkOrder,
    defaultTechName: String,
    onDismiss: () -> Unit,
    onSaveDraft: (WorkOrderServiceReport) -> Unit,
    onCompleteRepair: (WorkOrderServiceReport) -> Unit,
    onEmailRepairReport: ((WorkOrder) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalIsDarkTheme.current
    val themeMode = com.example.ui.theme.LocalAppThemeMode.current
    val initialReport = remember(workOrder.id) { workOrder.effectiveReport() }

    var technicianName by remember {
        mutableStateOf(initialReport.technicianName.ifBlank { defaultTechName.ifBlank { workOrder.assignedTechnician } })
    }
    var workPerformed by remember { mutableStateOf(initialReport.workPerformed) }
    var partsReplaced by remember { mutableStateOf(initialReport.partsReplaced) }
    var equipmentTested by remember { mutableStateOf(initialReport.equipmentTested) }
    var customerNotified by remember { mutableStateOf(initialReport.customerNotified) }
    var photos by remember { mutableStateOf(initialReport.photos) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var zoomedPhoto by remember { mutableStateOf<String?>(null) }

    val hasWorkSummary = workPerformed.trim().isNotEmpty()
    val hasPhotoProof = photos.any { it.isNotBlank() }
    val readyCount = (if (hasWorkSummary) 1 else 0) + (if (hasPhotoProof) 1 else 0)
    val isEmailed = (initialReport.sentToCustomerAt ?: 0L) > 0L

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    uris.mapNotNull { uri ->
                        ReportShareHelper.uriToCompactDataUrl(context, uri) ?: uri.toString()
                    }
                }
                if (encoded.isNotEmpty()) {
                    photos = (photos + encoded).distinct().take(8)
                    errorMessage = null
                }
            }
        }
    }

    val takePhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bmp ->
        if (bmp != null) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    ReportShareHelper.bitmapToCompactDataUrl(bmp)
                }
                photos = (photos + encoded).take(8)
                errorMessage = null
            }
        }
    }

    fun buildCurrentReport(): WorkOrderServiceReport {
        return initialReport.copy(
            workOrderId = workOrder.id,
            customerId = workOrder.customerId,
            customerName = workOrder.customerName,
            category = workOrder.category,
            technicianName = technicianName.trim().ifBlank { workOrder.assignedTechnician },
            workPerformed = workPerformed.trim(),
            partsReplaced = partsReplaced.trim(),
            equipmentTested = equipmentTested,
            customerNotified = customerNotified,
            photos = photos,
            lastModified = System.currentTimeMillis()
        )
    }

    val headerGradient = if (readyCount == 2) {
        Brush.linearGradient(listOf(Color(0xFF064E3B), Color(0xFF047857), Color(0xFF10B981)))
    } else {
        Brush.linearGradient(com.example.ui.theme.resolveCardHeroGradientColors(themeMode, isDark))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                shadowElevation = 12.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .fillMaxHeight(0.94f)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                // Branded Repair Report Studio Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerGradient)
                        .padding(horizontal = 18.dp, vertical = 16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White.copy(alpha = 0.18f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.32f)),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Assignment,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Repair Service Report",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "${workOrder.category} • ${workOrder.customerName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.88f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                            }
                        }

                        // Live Completion Readiness Checklist Strip
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White.copy(alpha = if (hasWorkSummary) 0.22f else 0.12f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = if (hasWorkSummary) 0.48f else 0.2f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (hasWorkSummary) Icons.Default.CheckCircle else Icons.Default.Edit,
                                        contentDescription = null,
                                        tint = if (hasWorkSummary) Color(0xFF6EE7B7) else Color(0xFFFDE68A),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = if (hasWorkSummary) "Work Notes ✓" else "Work Notes *",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White.copy(alpha = if (hasPhotoProof) 0.22f else 0.12f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = if (hasPhotoProof) 0.48f else 0.2f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (hasPhotoProof) Icons.Default.CheckCircle else Icons.Default.PhotoCamera,
                                        contentDescription = null,
                                        tint = if (hasPhotoProof) Color(0xFF6EE7B7) else Color(0xFFFDE68A),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = if (hasPhotoProof) "Photos (${photos.size}) ✓" else "Photo Required *",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // Scrollable Body Fields
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    if (isEmailed) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isDark) Color(0xFF064E3B).copy(alpha = 0.4f) else Color(0xFFECFDF5),
                            border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MarkEmailRead,
                                    contentDescription = null,
                                    tint = Color(0xFF059669),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(7.dp))
                                Text(
                                    text = "Repair report sent to customer • ID ${initialReport.id.take(16)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDark) Color(0xFF6EE7B7) else Color(0xFF047857)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = technicianName,
                        onValueChange = { technicianName = it },
                        label = { Text("Repair Technician") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Quick Field Note Templates
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Quick Field Notes",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(REPAIR_REPORT_QUICK_SNIPPETS) { (label, snippet) ->
                                Surface(
                                    onClick = {
                                        workPerformed = if (workPerformed.isBlank()) snippet else "${workPerformed.trim()}\n$snippet"
                                        errorMessage = null
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                                ) {
                                    Text(
                                        text = "+ $label",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = workPerformed,
                        onValueChange = {
                            workPerformed = it
                            errorMessage = null
                        },
                        label = { Text("Work Performed & Diagnosis *") },
                        placeholder = { Text("e.g., Replaced shaft seal & primed Jandy VS pump; verified zero leaks") },
                        minLines = 3,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("repair_report_work_performed_input")
                    )

                    OutlinedTextField(
                        value = partsReplaced,
                        onValueChange = { partsReplaced = it },
                        label = { Text("Parts & Materials Replaced") },
                        placeholder = { Text("e.g., Go-Kit Viton seal, 2\" union O-ring") },
                        minLines = 2,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("repair_report_parts_input")
                    )

                    // Verification Checkboxes
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { equipmentTested = !equipmentTested }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Checkbox(
                                    checked = equipmentTested,
                                    onCheckedChange = { equipmentTested = it }
                                )
                                Icon(
                                    imageVector = Icons.Default.VerifiedUser,
                                    contentDescription = null,
                                    tint = if (equipmentTested) Color(0xFF059669) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Equipment pressure-tested & verified safe",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { customerNotified = !customerNotified }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Checkbox(
                                    checked = customerNotified,
                                    onCheckedChange = { customerNotified = it }
                                )
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = if (customerNotified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Customer notified of repair completion",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    // Mandatory Photos Section
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Repair Completion Photos * (${photos.size}/8)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = if (photos.isEmpty()) "At least 1 required" else "Proof Ready ✓",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (photos.isEmpty()) MaterialTheme.colorScheme.error else Color(0xFF047857)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { takePhotoLauncher.launch(null) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("repair_take_photo_btn")
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Take Photo", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                multiPhotoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("repair_pick_photos_btn")
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Gallery", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    AnimatedVisibility(visible = photos.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("repair_photos_strip")
                        ) {
                            itemsIndexed(photos) { idx, photo ->
                                Box(
                                    modifier = Modifier
                                        .size(96.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF0F172A))
                                        .clickable { zoomedPhoto = photo }
                                ) {
                                    AsyncImage(
                                        model = ReportShareHelper.decodePhotoModelForCompose(photo),
                                        contentDescription = "Repair photo ${idx + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Surface(
                                        onClick = {
                                            photos = photos.toMutableList().also { it.removeAt(idx) }
                                        },
                                        shape = CircleShape,
                                        color = Color.Black.copy(alpha = 0.72f),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(24.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = "Remove repair photo",
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (onEmailRepairReport != null && workPerformed.isNotBlank() && photos.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                val rep = buildCurrentReport()
                                onEmailRepairReport(workOrder.copy(serviceReport = rep))
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isEmailed) "Resend Repair Report w/ Photos" else "Email Repair Report w/ Photos",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                }

                // Pinned Sticky Action Footer (Save Draft & Complete Repair always visible)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        errorMessage?.let { errText ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = errText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onSaveDraft(buildCurrentReport()) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(0.9f)
                                    .heightIn(min = 48.dp)
                                    .testTag("repair_save_draft_btn")
                            ) {
                                Text("Save Draft", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            Button(
                                onClick = {
                                    val rep = buildCurrentReport()
                                    val missing = mutableListOf<String>()
                                    if (!rep.hasRequiredWorkDetails()) missing += "Work Performed details"
                                    if (!rep.hasRequiredPhotos()) missing += "at least 1 completion photo"
                                    if (missing.isNotEmpty()) {
                                        errorMessage = "Required to complete: ${missing.joinToString(" and ")}."
                                    } else {
                                        onCompleteRepair(rep)
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (readyCount == 2) Color(0xFF059669) else MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .heightIn(min = 48.dp)
                                    .testTag("repair_complete_btn")
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Complete Repair", fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp)
                            }
                        }
                    }
                }
                }
            }
        }
    }

    // Tap-to-Zoom Fullscreen Photo Lightbox
    zoomedPhoto?.let { photo ->
        Dialog(
            onDismissRequest = { zoomedPhoto = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.92f))
                    .clickable { zoomedPhoto = null }
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = ReportShareHelper.decodePhotoModelForCompose(photo),
                    contentDescription = "Zoomed repair photo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                )
                IconButton(
                    onClick = { zoomedPhoto = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close photo preview", tint = Color.White)
                }
            }
        }
    }
}
