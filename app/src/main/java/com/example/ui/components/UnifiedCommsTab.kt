package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppointmentCallbackRequest
import com.example.data.model.CommChannel
import com.example.data.model.Customer
import com.example.data.model.CustomerCommunicationConsent
import com.example.data.model.UnifiedCommMessage
import com.example.util.UnifiedCommsEngine
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val CommGreen = Color(0xFF059669)
private val CommBlue = Color(0xFF0284C7)
private val CommPurple = Color(0xFF7C3AED)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnifiedCommsTab(
    customers: List<Customer>,
    messages: List<UnifiedCommMessage>,
    appointmentRequests: List<AppointmentCallbackRequest>,
    consents: Map<String, CustomerCommunicationConsent>,
    onSendAndLog: (Customer, CommChannel, String, String, Boolean) -> Unit,
    onDraftAiReply: suspend (Customer, CommChannel, String) -> Pair<String, Boolean>,
    onCreateAppointmentRequest: (Customer, String, String, String) -> Unit,
    onUpdateAppointmentStatus: (String, String) -> Unit,
    onConvertAppointmentToWo: (AppointmentCallbackRequest) -> Unit,
    onUpdateConsent: (CustomerCommunicationConsent) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeCustomers = remember(customers) { customers.filter { it.isActive } }
    var selectedCustomerId by remember(activeCustomers) { mutableStateOf(activeCustomers.firstOrNull()?.id.orEmpty()) }
    val selectedCustomer = remember(activeCustomers, selectedCustomerId) {
        activeCustomers.find { it.id == selectedCustomerId } ?: activeCustomers.firstOrNull()
    }

    var subTab by remember { mutableStateOf("COMPOSE") } // COMPOSE, APPOINTMENTS, CONSENT
    var selectedChannel by remember { mutableStateOf(CommChannel.SMS) }
    var subject by remember { mutableStateOf("") }
    var inquiryContext by remember { mutableStateOf(UnifiedCommsEngine.AI_REPLY_SCENARIOS.first().second) }
    var messageBody by remember { mutableStateOf("") }
    var isAiAssisted by remember { mutableStateOf(false) }
    var isDraftingAi by remember { mutableStateOf(false) }

    // Appointment form
    var apptType by remember { mutableStateOf("Repair Visit") }
    var apptDate by remember { mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())) }
    var apptNotes by remember { mutableStateOf("") }

    val scope = rememberCoroutineScope()
    val dateFmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.US) }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("unified_comms_tab")
    ) {
        // Header + Customer Selector
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            border = BorderStroke(1.25.dp, CommBlue.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Forum, contentDescription = null, tint = CommBlue, modifier = Modifier.size(22.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("Unified Communications Center", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                        Text(
                            text = "SMS • Email • Phone Logs • AI Replies • Consent Governance",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    activeCustomers.take(8).forEach { cust ->
                        FilterChip(
                            selected = selectedCustomer?.id == cust.id,
                            onClick = { selectedCustomerId = cust.id },
                            label = { Text(cust.name, fontSize = 11.sp, maxLines = 1) }
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(selected = subTab == "COMPOSE", onClick = { subTab = "COMPOSE" }, label = { Text("Inbox & AI Reply (${messages.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold) })
                    FilterChip(selected = subTab == "APPOINTMENTS", onClick = { subTab = "APPOINTMENTS" }, label = { Text("Appointments (${appointmentRequests.count { it.status == "PENDING" }})", fontSize = 11.sp, fontWeight = FontWeight.Bold) })
                    FilterChip(selected = subTab == "CONSENT", onClick = { subTab = "CONSENT" }, label = { Text("Consent Rules", fontSize = 11.sp, fontWeight = FontWeight.Bold) })
                }
            }
        }

        when (subTab) {
            "COMPOSE" -> {
                if (selectedCustomer != null) {
                    val consent = consents[selectedCustomer.id]
                    val channelAllowed = UnifiedCommsEngine.isChannelPermitted(consent, selectedChannel)

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Compose to ${selectedCustomer.name}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CommChannel.entries.forEach { ch ->
                                    FilterChip(
                                        selected = selectedChannel == ch,
                                        onClick = { selectedChannel = ch },
                                        label = { Text(ch.label, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                    )
                                }
                            }
                            if (!channelAllowed) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFDC2626).copy(alpha = 0.12f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Consent Alert: ${selectedCustomer.name} opted out of ${selectedChannel.label}. Switch channels or update Consent Rules.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFDC2626),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            }

                            // AI-Assisted Reply Generator (powered by CentralAiGateway)
                            Text("AI-Assisted Reply Scenario:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                UnifiedCommsEngine.AI_REPLY_SCENARIOS.forEach { (label, promptCtx) ->
                                    FilterChip(
                                        selected = inquiryContext == promptCtx,
                                        onClick = { inquiryContext = promptCtx },
                                        label = { Text(label, fontSize = 10.5.sp) }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = inquiryContext,
                                onValueChange = { inquiryContext = it },
                                label = { Text("Customer Question / Context for AI") },
                                maxLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedButton(
                                onClick = {
                                    isDraftingAi = true
                                    scope.launch {
                                        val (draft, usedAi) = onDraftAiReply(selectedCustomer, selectedChannel, inquiryContext)
                                        messageBody = draft
                                        isAiAssisted = usedAi
                                        if (selectedChannel == CommChannel.EMAIL && subject.isBlank()) {
                                            subject = "Pool Service Follow-Up — ${selectedCustomer.name}"
                                        }
                                        isDraftingAi = false
                                    }
                                },
                                enabled = !isDraftingAi && inquiryContext.isNotBlank(),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag("comms_ai_draft_btn")
                            ) {
                                if (isDraftingAi) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = CommPurple, modifier = Modifier.size(18.dp))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isDraftingAi) "Drafting via AI Gateway..." else "Draft AI-Assisted ${selectedChannel.label} Reply", fontWeight = FontWeight.Bold)
                            }

                            if (selectedChannel == CommChannel.EMAIL) {
                                OutlinedTextField(
                                    value = subject,
                                    onValueChange = { subject = it },
                                    label = { Text("Email Subject") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            OutlinedTextField(
                                value = messageBody,
                                onValueChange = { messageBody = it },
                                label = { Text(if (selectedChannel == CommChannel.PHONE) "Call Summary / Notes to Log" else "Message Body") },
                                minLines = 3,
                                maxLines = 6,
                                modifier = Modifier.fillMaxWidth().testTag("comms_message_body_input")
                            )
                            Button(
                                onClick = {
                                    onSendAndLog(selectedCustomer, selectedChannel, subject, messageBody.trim(), isAiAssisted)
                                    messageBody = ""
                                    isAiAssisted = false
                                },
                                enabled = channelAllowed && messageBody.isNotBlank(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("comms_send_log_btn")
                            ) {
                                Icon(
                                    imageVector = when (selectedChannel) {
                                        CommChannel.SMS -> Icons.Default.Sms
                                        CommChannel.EMAIL -> Icons.Default.Email
                                        CommChannel.PHONE -> Icons.Default.Call
                                        CommChannel.PORTAL -> Icons.Default.Send
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (selectedChannel == CommChannel.PHONE) "Dial Customer & Log Call" else "Send ${selectedChannel.label} & Log History",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Multi-Channel Timeline
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Unified Communication History (${messages.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                        if (messages.isEmpty()) {
                            Text("No messages logged yet. SMS, emails, phone calls, and storm broadcasts appear in one unified thread here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            messages.take(15).forEach { msg ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("${msg.customerName} • ${msg.channel.label}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                            Text(dateFmt.format(Date(msg.timestampMillis)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        if (msg.subject.isNotBlank()) {
                                            Text(msg.subject, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                        }
                                        Text(msg.body, style = MaterialTheme.typography.bodySmall)
                                        Text(
                                            text = "${msg.status} • By ${msg.authorName}${if (msg.aiAssisted) " • AI-Assisted" else ""}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (msg.aiAssisted) CommPurple else CommGreen,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "APPOINTMENTS" -> {
                if (selectedCustomer != null) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Log Appointment / Callback Request", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("Repair Visit", "Filter Clean", "Green Pool Recovery", "Callback", "Quote Review").forEach { t ->
                                    FilterChip(selected = apptType == t, onClick = { apptType = t }, label = { Text(t, fontSize = 11.sp) })
                                }
                            }
                            OutlinedTextField(value = apptDate, onValueChange = { apptDate = it }, label = { Text("Preferred Date / Window") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = apptNotes, onValueChange = { apptNotes = it }, label = { Text("Customer Request Details") }, modifier = Modifier.fillMaxWidth())
                            Button(
                                onClick = {
                                    onCreateAppointmentRequest(selectedCustomer, apptType, apptDate, apptNotes)
                                    apptNotes = ""
                                },
                                enabled = apptNotes.isNotBlank(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("Save Request for ${selectedCustomer.name}", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                appointmentRequests.forEach { req ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${req.customerName} — ${req.requestType}", fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleSmall)
                                Text(req.status, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black, color = if (req.status == "PENDING") Color(0xFFD97706) else CommGreen)
                            }
                            Text("Preferred: ${req.preferredDate} • ${req.notes}", style = MaterialTheme.typography.bodySmall)
                            if (req.status == "PENDING") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onUpdateAppointmentStatus(req.id, "CONFIRMED") },
                                        colors = ButtonDefaults.buttonColors(containerColor = CommGreen),
                                        modifier = Modifier.weight(1f).heightIn(min = 42.dp)
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Confirm", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = { onConvertAppointmentToWo(req) },
                                        modifier = Modifier.weight(1.2f).heightIn(min = 42.dp)
                                    ) {
                                        Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("To Work Order", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                // Communication Consent Management (TCPA / CAN-SPAM)
                if (selectedCustomer != null) {
                    val current = consents[selectedCustomer.id] ?: CustomerCommunicationConsent(customerId = selectedCustomer.id)
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Consent Preferences — ${selectedCustomer.name}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                            Text("Enforced automatically across SMS, Direct Email, and Hurricane Emergency Broadcasts.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            ConsentToggleRow("SMS Service & ETA Alerts (TCPA)", current.smsServiceAlertsOptIn) {
                                onUpdateConsent(current.copy(smsServiceAlertsOptIn = it))
                            }
                            ConsentToggleRow("Email Service Reports & Invoices", current.emailReportsAndBillingOptIn) {
                                onUpdateConsent(current.copy(emailReportsAndBillingOptIn = it))
                            }
                            ConsentToggleRow("Hurricane & Severe Storm Emergency Alerts", current.stormEmergencyAlertsOptIn) {
                                onUpdateConsent(current.copy(stormEmergencyAlertsOptIn = it))
                            }
                            ConsentToggleRow("Seasonal Upgrade & Promotional Offers", current.marketingOffersOptIn) {
                                onUpdateConsent(current.copy(marketingOffersOptIn = it))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsentToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
