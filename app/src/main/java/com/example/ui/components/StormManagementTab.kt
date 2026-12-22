package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Customer
import com.example.data.model.CustomerCommunicationConsent
import com.example.data.model.StormAlertLevel
import com.example.data.model.StormEventState
import com.example.data.model.Technician
import com.example.util.AffectedStormCustomer
import com.example.util.LiveWeatherSnapshot
import com.example.util.StormManagementEngine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val StormAmber = Color(0xFFD97706)
private val StormRed = Color(0xFFDC2626)
private val StormGreen = Color(0xFF059669)
private val StormSky = Color(0xFF0284C7)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StormManagementTab(
    stormEvent: StormEventState,
    customers: List<Customer>,
    technicians: List<Technician>,
    consents: Map<String, CustomerCommunicationConsent>,
    liveWeather: LiveWeatherSnapshot?,
    companyName: String,
    hasAdminAccess: Boolean,
    canSendEmailDirectly: Boolean,
    onUpdateStormEvent: (String, StormAlertLevel, String, List<String>, String) -> Unit,
    onToggleChecklistItem: (String) -> Unit,
    onResetChecklists: () -> Unit,
    onBulkReschedule: (List<Customer>, String) -> Unit,
    onSendEmergencyBroadcast: (List<AffectedStormCustomer>, String, Boolean) -> Unit,
    onDispatchRecoveryWorkOrders: (List<AffectedStormCustomer>, String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var stormName by remember(stormEvent.stormName) { mutableStateOf(stormEvent.stormName) }
    var alertLevel by remember(stormEvent.alertLevel) { mutableStateOf(stormEvent.alertLevel) }
    var targetAreasCsv by remember(stormEvent.targetAreasCsv) { mutableStateOf(stormEvent.targetAreasCsv) }
    var targetDays by remember(stormEvent.targetDays) { mutableStateOf(stormEvent.targetDays) }
    var expectedLandfall by remember(stormEvent.expectedLandfallText) { mutableStateOf(stormEvent.expectedLandfallText) }
    var checklistPhase by remember { mutableStateOf("PRE_STORM") }
    var rescheduleToDay by remember { mutableStateOf("Monday") }
    var advisoryTemplate by remember { mutableStateOf("PRE_STORM") }
    var sendEmailAlso by remember { mutableStateOf(canSendEmailDirectly) }
    var recoveryTech by remember { mutableStateOf(technicians.firstOrNull { it.isActive }?.name.orEmpty()) }
    var recoveryDate by remember {
        mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()))
    }

    val liveDraftStorm = remember(stormName, alertLevel, targetAreasCsv, targetDays, expectedLandfall, stormEvent) {
        stormEvent.copy(
            stormName = stormName,
            alertLevel = alertLevel,
            targetAreasCsv = targetAreasCsv,
            targetDays = targetDays,
            expectedLandfallText = expectedLandfall
        )
    }

    val affectedCustomers = remember(customers, liveDraftStorm, consents) {
        StormManagementEngine.identifyAffectedCustomers(customers, liveDraftStorm, consents)
    }
    var customBroadcastMessage by remember(advisoryTemplate, stormName, rescheduleToDay) {
        mutableStateOf(
            StormManagementEngine.buildEmergencyAdvisoryText(
                storm = liveDraftStorm,
                templateType = advisoryTemplate,
                companyName = companyName,
                rescheduledDay = rescheduleToDay
            )
        )
    }

    val alertAccent = when (alertLevel) {
        StormAlertLevel.ALL_CLEAR -> StormGreen
        StormAlertLevel.TROPICAL_WATCH -> StormSky
        StormAlertLevel.HURRICANE_WATCH -> StormAmber
        StormAlertLevel.HURRICANE_WARNING -> StormRed
        StormAlertLevel.POST_STORM_RECOVERY -> Color(0xFF7C3AED)
    }
    val allDays = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    val preDone = stormEvent.checklists.count { it.phase == "PRE_STORM" && it.completed }
    val preTotal = stormEvent.checklists.count { it.phase == "PRE_STORM" }.coerceAtLeast(1)
    val postDone = stormEvent.checklists.count { it.phase == "POST_STORM" && it.completed }
    val postTotal = stormEvent.checklists.count { it.phase == "POST_STORM" }.coerceAtLeast(1)

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("storm_management_tab")
    ) {
        // 1. Live Readiness & Weather Telemetry Header
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            border = BorderStroke(1.5.dp, alertAccent.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.Thunderstorm,
                            contentDescription = "Hurricane command",
                            tint = alertAccent,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Florida Hurricane & Storm Command",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = liveWeather?.let {
                                    "Live Radar: ${it.temperatureF}°F • ${it.conditionLabel} • Gusts ${it.windGustsMph} mph"
                                } ?: "Configure storm zones, checklists & recovery dispatch",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = alertAccent.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = alertLevel.badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Black,
                            color = alertAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                // KPI Summary Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StormMetricPill("Affected Pools", "${affectedCustomers.size}", alertAccent, Modifier.weight(1f))
                    StormMetricPill("Rescheduled", "${stormEvent.rescheduledCustomerCount}", StormSky, Modifier.weight(1f))
                    StormMetricPill("Alerts Sent", "${stormEvent.emergencyAlertsSentCount}", StormAmber, Modifier.weight(1f))
                    StormMetricPill("Recovery WOs", "${stormEvent.recoveryWorkOrdersCreated}", StormGreen, Modifier.weight(1f))
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StormAlertLevel.entries.forEach { lvl ->
                        FilterChip(
                            selected = alertLevel == lvl,
                            onClick = { alertLevel = lvl },
                            label = { Text(lvl.badgeText, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.testTag("storm_level_${lvl.name.lowercase(Locale.US)}")
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = stormName,
                        onValueChange = { stormName = it },
                        label = { Text("Named Storm / Event") },
                        placeholder = { Text("e.g., Hurricane Milton") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("storm_name_input")
                    )
                    OutlinedTextField(
                        value = expectedLandfall,
                        onValueChange = { expectedLandfall = it },
                        label = { Text("Window / ETA") },
                        placeholder = { Text("Thu 6pm") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = targetAreasCsv,
                    onValueChange = { targetAreasCsv = it },
                    label = { Text("Affected ZIPs / Cities / Counties (comma-separated, optional)") },
                    placeholder = { Text("e.g., Tampa, 33609, Clearwater, Sarasota") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Affected Route Days (leave unselected for all active routes):",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    allDays.forEach { day ->
                        val selected = day in targetDays
                        FilterChip(
                            selected = selected,
                            onClick = {
                                targetDays = if (selected) targetDays - day else targetDays + day
                            },
                            label = { Text(day.take(3), fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                }

                Button(
                    onClick = {
                        onUpdateStormEvent(stormName, alertLevel, targetAreasCsv, targetDays, expectedLandfall)
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("storm_save_event_btn")
                ) {
                    Text("Save Storm Posture & Affected Zone", fontWeight = FontWeight.Bold)
                }
            }
        }

        // 2. Pre-Storm & Post-Storm Interactive Checklists
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Florida Storm Checklists",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    TextButton(onClick = onResetChecklists) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset", fontSize = 12.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = checklistPhase == "PRE_STORM",
                        onClick = { checklistPhase = "PRE_STORM" },
                        label = { Text("Pre-Storm ($preDone/$preTotal)", fontWeight = FontWeight.Bold) }
                    )
                    FilterChip(
                        selected = checklistPhase == "POST_STORM",
                        onClick = { checklistPhase = "POST_STORM" },
                        label = { Text("Post-Storm ($postDone/$postTotal)", fontWeight = FontWeight.Bold) }
                    )
                }
                val activeList = stormEvent.checklists.filter { it.phase == checklistPhase }
                val progress = if (activeList.isNotEmpty()) activeList.count { it.completed }.toFloat() / activeList.size else 0f
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(6.dp)
                )
                activeList.forEach { item ->
                    Surface(
                        onClick = { onToggleChecklistItem(item.id) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (item.completed) StormGreen.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            1.dp,
                            if (item.completed) StormGreen.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("storm_checklist_${item.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Checkbox(
                                checked = item.completed,
                                onCheckedChange = { onToggleChecklistItem(item.id) }
                            )
                            Column(modifier = Modifier.weight(1f).padding(top = 4.dp)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = item.guidance,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (item.completed && item.completedBy.isNotBlank()) {
                                    Text(
                                        text = "Verified by ${item.completedBy}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StormGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Affected Customer Identification + Bulk Rescheduling
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = StormAmber, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Affected Customers (${affectedCustomers.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                if (affectedCustomers.isEmpty()) {
                    Text(
                        text = "No active accounts match the selected storm days/areas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    affectedCustomers.take(8).forEach { aff ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(aff.customer.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = if (aff.hasEmergencyConsent) "Alert Opt-In" else "Opted Out",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (aff.hasEmergencyConsent) StormGreen else StormRed,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = aff.customer.address.ifBlank { "No address on file" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    aff.riskTags.forEach { tag ->
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer
                                        ) {
                                            Text(
                                                text = tag,
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (affectedCustomers.size > 8) {
                        Text(
                            text = "+ ${affectedCustomers.size - 8} additional matched pool account(s) included in bulk actions.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (hasAdminAccess && affectedCustomers.isNotEmpty()) {
                    Text(
                        text = "Bulk Reschedule Affected Customers To:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        allDays.forEach { day ->
                            FilterChip(
                                selected = rescheduleToDay == day,
                                onClick = { rescheduleToDay = day },
                                label = { Text(day.take(3), fontSize = 11.sp) }
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { onBulkReschedule(affectedCustomers.map { it.customer }, rescheduleToDay) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("storm_bulk_reschedule_btn")
                    ) {
                        Icon(Icons.Default.EventRepeat, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reschedule ${affectedCustomers.size} Pool(s) to $rescheduleToDay", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 4. Emergency Communications Broadcast (Consent-Aware)
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Campaign, contentDescription = null, tint = StormRed, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Emergency Customer Broadcast", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("PRE_STORM" to "Prep Advisory", "SUSPENDED" to "Route Shift", "RECOVERY" to "Recovery ETA").forEach { (key, lbl) ->
                        FilterChip(
                            selected = advisoryTemplate == key,
                            onClick = { advisoryTemplate = key },
                            label = { Text(lbl, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                }
                OutlinedTextField(
                    value = customBroadcastMessage,
                    onValueChange = { customBroadcastMessage = it },
                    label = { Text("Emergency SMS / Email Message") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (canSendEmailDirectly) "Also dispatch direct HTML email alert" else "Direct SMTP email not configured (SMS only)",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = sendEmailAlso && canSendEmailDirectly,
                        enabled = canSendEmailDirectly,
                        onCheckedChange = { sendEmailAlso = it }
                    )
                }
                val consentedCount = affectedCustomers.count { it.hasEmergencyConsent }
                Button(
                    onClick = { onSendEmergencyBroadcast(affectedCustomers, customBroadcastMessage, sendEmailAlso) },
                    enabled = consentedCount > 0 && customBroadcastMessage.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = StormRed),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("storm_send_broadcast_btn")
                ) {
                    Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Broadcast to $consentedCount Consented Account(s)", fontWeight = FontWeight.Bold)
                }
            }
        }

        // 5. Post-Storm Recovery Dispatch
        if (hasAdminAccess) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, StormGreen.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Build, contentDescription = null, tint = StormGreen, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Post-Storm Recovery Dispatch", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                    }
                    Text(
                        text = "Automatically generates prioritized Recovery Work Orders (Commercial pools flagged Urgent) in your Repairs & Dispatch board.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = recoveryTech,
                            onValueChange = { recoveryTech = it },
                            label = { Text("Lead Recovery Tech") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = recoveryDate,
                            onValueChange = { recoveryDate = it },
                            label = { Text("Recovery Date") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Button(
                        onClick = { onDispatchRecoveryWorkOrders(affectedCustomers, recoveryTech, recoveryDate) },
                        enabled = affectedCustomers.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = StormGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("storm_dispatch_recovery_btn")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Queue ${affectedCustomers.size} Recovery Work Order(s)", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun StormMetricPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.11f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Black, color = accent)
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}
