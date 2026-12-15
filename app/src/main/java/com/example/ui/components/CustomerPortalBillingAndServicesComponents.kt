package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BodyOfWater
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.WorkOrder
import com.example.util.CommercialComplianceSummary
import com.example.util.CustomerAutopaySettings
import com.example.util.CustomerPortalEngine
import com.example.util.CustomerVacationNotice
import com.example.util.PortalEstimateStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val PortalGreen = Color(0xFF15803D)
private val PortalAmber = Color(0xFFD97706)
private val PortalRed = Color(0xFFDC2626)

/**
 * Billing & Repair Estimates Inbox:
 * - Unpaid balance summary + Pay Now (Stripe)
 * - Repair Estimates with 1-tap Digital Estimate Approval & Change Requests
 * - Invoices list with OVERDUE / PENDING / PAID badges
 * - Autopay Management card
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PortalBillingAndEstimatesSection(
    customer: Customer,
    invoices: List<Invoice>,
    workOrders: List<WorkOrder>,
    autopaySettings: CustomerAutopaySettings,
    onPayInvoice: (Invoice?) -> Unit,
    onApproveEstimate: (WorkOrder, String, String) -> Unit,
    onRequestEstimateChanges: (WorkOrder, String) -> Unit,
    onSaveAutopay: (CustomerAutopaySettings) -> Unit,
    modifier: Modifier = Modifier
) {
    val unpaidInvoices = remember(invoices) {
        invoices.filter { !it.status.equals("PAID", ignoreCase = true) }
    }
    val unpaidTotal = remember(unpaidInvoices) { unpaidInvoices.sumOf { it.amount } }
    val activeEstimates = remember(workOrders) {
        workOrders.filter { !it.status.equals("ARCHIVED", ignoreCase = true) }
            .sortedByDescending { it.lastModified }
    }
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy", Locale.US) }

    var approvingWorkOrder by remember { mutableStateOf<WorkOrder?>(null) }
    var decliningWorkOrder by remember { mutableStateOf<WorkOrder?>(null) }

    var autopayEnabled by remember(customer.id, autopaySettings) { mutableStateOf(autopaySettings.enabled) }
    var autopayMethod by remember(customer.id, autopaySettings) { mutableStateOf(autopaySettings.paymentMethod) }
    var autopayDay by remember(customer.id, autopaySettings) { mutableStateOf(autopaySettings.billingDay) }
    var autopayHint by remember(customer.id, autopaySettings) { mutableStateOf(autopaySettings.accountHint) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Inbox Balance Hero (matching reference UI)
        ElevatedCard(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("portal_billing_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val firstName = customer.name.trim().split(" ").firstOrNull().orEmpty().ifBlank { "Valued Client" }
                Text(
                    text = "Hi $firstName, welcome to your billing inbox",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (unpaidInvoices.isEmpty()) {
                                "All invoices are paid in full"
                            } else {
                                "${unpaidInvoices.size} unpaid invoice${if (unpaidInvoices.size == 1) "" else "s"} • $%,.2f due".format(Locale.US, unpaidTotal)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (unpaidTotal > 0.0) PortalAmber else PortalGreen
                        )
                        val awaitingCount = activeEstimates.count {
                            CustomerPortalEngine.resolveEstimatePortalStatus(it) == PortalEstimateStatus.AWAITING_APPROVAL
                        }
                        if (awaitingCount > 0) {
                            Text(
                                text = "$awaitingCount repair estimate${if (awaitingCount == 1) "" else "s"} awaiting your digital approval",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (unpaidTotal > 0.0) {
                        Button(
                            onClick = { onPayInvoice(unpaidInvoices.firstOrNull()) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("portal_stripe_pay_btn")
                        ) {
                            Icon(Icons.Default.CreditCard, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pay Now", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Repair Estimates & Digital Approval Inbox
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("portal_estimates_inbox_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Description, contentDescription = "Repair estimates", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Text(
                        text = "Repair Estimates & Work Orders (${activeEstimates.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                if (activeEstimates.isEmpty()) {
                    Text(
                        text = "No open repair estimates right now. When your technician quotes an equipment repair or filter cleaning, you can review and digitally approve it here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    activeEstimates.forEach { wo ->
                        val estStatus = CustomerPortalEngine.resolveEstimatePortalStatus(wo)
                        val badgeColor = when (estStatus) {
                            PortalEstimateStatus.AWAITING_APPROVAL -> PortalAmber
                            PortalEstimateStatus.APPROVED, PortalEstimateStatus.COMPLETED, PortalEstimateStatus.BILLED -> PortalGreen
                            PortalEstimateStatus.CHANGE_REQUESTED -> PortalRed
                            PortalEstimateStatus.IN_PROGRESS -> MaterialTheme.colorScheme.primary
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("portal_estimate_card_${wo.id}")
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
                                        Text(
                                            text = wo.category,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = "Estimate #${wo.id.takeLast(6).uppercase(Locale.US)} • ${dateFmt.format(Date(wo.createdAt))}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = badgeColor.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = estStatus.label,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = badgeColor,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                val eb = wo.estimateBreakdown
                                if (eb != null) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (eb.equipmentSummary.isNotBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer
                                            ) {
                                                Text(
                                                    text = eb.equipmentSummary,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        if (eb.lineItems.isNotEmpty()) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.secondaryContainer
                                            ) {
                                                Text(
                                                    text = "${eb.lineItems.size} part${if (eb.lineItems.size == 1) "" else "s"} • ${eb.installationLaborHours}h install",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        if (eb.equipmentReserved) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = PortalGreen.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    text = "Equipment Reserved",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    fontWeight = FontWeight.Bold,
                                                    color = PortalGreen,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        if (eb.hasDigitalSignature) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = PortalGreen.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    text = "Signed by ${eb.signedByName}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    fontWeight = FontWeight.Bold,
                                                    color = PortalGreen,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                if (wo.notes.isNotBlank()) {
                                    Text(
                                        text = wo.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (wo.estimate > 0.0) {
                                            "Estimate Total: $%,.2f".format(Locale.US, wo.estimate)
                                        } else {
                                            "Quote Pending Inspection"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (wo.scheduledDate.isNotBlank()) {
                                        Text(
                                            text = "Target: ${wo.scheduledDate}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (estStatus == PortalEstimateStatus.AWAITING_APPROVAL ||
                                    estStatus == PortalEstimateStatus.CHANGE_REQUESTED
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { approvingWorkOrder = wo },
                                            colors = ButtonDefaults.buttonColors(containerColor = PortalGreen),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1.25f)
                                                .heightIn(min = 48.dp)
                                                .testTag("portal_approve_estimate_btn")
                                        ) {
                                            Icon(Icons.Default.ThumbUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Approve Estimate", fontWeight = FontWeight.Bold, maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = { decliningWorkOrder = wo },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("portal_request_changes_btn")
                                        ) {
                                            Text("Ask / Revise", fontWeight = FontWeight.Bold, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Invoices Inbox
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Invoices (${invoices.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold
                )
                if (invoices.isEmpty()) {
                    Text(
                        text = "No invoices issued yet for this account.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    invoices.sortedByDescending { it.issueDate }.forEach { inv ->
                        val isPaid = inv.status.equals("PAID", ignoreCase = true)
                        val isOverdue = CustomerPortalEngine.isInvoiceOverdue(inv)
                        val badgeColor = when {
                            isPaid -> PortalGreen
                            isOverdue -> PortalRed
                            else -> PortalAmber
                        }
                        val statusLabel = when {
                            isPaid -> "PAID"
                            isOverdue -> "OVERDUE"
                            else -> inv.status.uppercase(Locale.US)
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = inv.invoiceNumber,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = inv.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Issued ${dateFmt.format(Date(inv.issueDate))} • Due ${dateFmt.format(Date(inv.dueDate))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "$%,.2f".format(Locale.US, inv.amount),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = badgeColor.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = statusLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = badgeColor,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (!isPaid) {
                                        TextButton(
                                            onClick = { onPayInvoice(inv) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            modifier = Modifier.heightIn(min = 36.dp)
                                        ) {
                                            Text("Pay", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Autopay Management Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("portal_autopay_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Autorenew, contentDescription = "Autopay management", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Column {
                            Text("Autopay Management", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                            Text(
                                text = if (autopayEnabled) "Active • $autopayMethod on Day $autopayDay" else "Enable automatic monthly billing",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = autopayEnabled,
                        onCheckedChange = { autopayEnabled = it },
                        modifier = Modifier.testTag("portal_autopay_switch")
                    )
                }

                if (autopayEnabled) {
                    Text("Preferred Payment Method", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        CustomerPortalEngine.AUTOPAY_METHODS.forEach { method ->
                            FilterChip(
                                selected = autopayMethod == method,
                                onClick = { autopayMethod = method },
                                label = { Text(method, fontSize = 11.sp) }
                            )
                        }
                    }

                    Text("Monthly Billing Day", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1, 5, 15, 25).forEach { day ->
                            FilterChip(
                                selected = autopayDay == day,
                                onClick = { autopayDay = day },
                                label = { Text("${day}${if (day == 1) "st" else "th"}", fontSize = 12.sp) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = autopayHint,
                        onValueChange = { autopayHint = it },
                        label = { Text("Card / Account Label (e.g., Visa ending 4242)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Button(
                    onClick = {
                        onSaveAutopay(
                            CustomerAutopaySettings(
                                enabled = autopayEnabled,
                                paymentMethod = autopayMethod,
                                billingDay = autopayDay,
                                accountHint = autopayHint
                            )
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("portal_autopay_save_btn")
                ) {
                    Text("Save Autopay Preference", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // Digital Estimate Approval Confirmation Dialog with Touch Signature Pad
    approvingWorkOrder?.let { wo ->
        var signerName by remember(wo.id) { mutableStateOf(customer.name) }
        var signatureStrokeData by remember(wo.id) { mutableStateOf("") }
        var confirmedTerms by remember(wo.id) { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { approvingWorkOrder = null },
            title = {
                Text("Digital Estimate Approval", fontWeight = FontWeight.ExtraBold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${wo.category} — $%,.2f".format(Locale.US, wo.estimate),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    wo.estimateBreakdown?.let { eb ->
                        if (eb.equipmentSummary.isNotBlank()) {
                            Text(
                                text = "Asset: ${eb.equipmentSummary}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (eb.lineItems.isNotEmpty()) {
                            Text(
                                text = "Includes ${eb.lineItems.joinToString(", ") { "${it.quantity}× ${it.title}" }} + ${eb.installationLaborHours}h installation.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } ?: if (wo.notes.isNotBlank()) {
                        Text(wo.notes, style = MaterialTheme.typography.bodySmall)
                    } else Unit
                    OutlinedTextField(
                        value = signerName,
                        onValueChange = { signerName = it },
                        label = { Text("Type Your Full Name to Sign") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("portal_estimate_signer_input")
                    )
                    DigitalSignaturePad(
                        signatureStrokeData = signatureStrokeData,
                        onSignatureChanged = { encoded -> signatureStrokeData = encoded },
                        padHeightDp = 110
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = confirmedTerms,
                            onCheckedChange = { confirmedTerms = it }
                        )
                        Text(
                            text = "I authorize this repair work, equipment reservation, and estimate total to be scheduled.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onApproveEstimate(wo, signerName, signatureStrokeData)
                        approvingWorkOrder = null
                    },
                    enabled = confirmedTerms && signerName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = PortalGreen),
                    modifier = Modifier.testTag("portal_confirm_estimate_approval_btn")
                ) {
                    Text("Sign & Approve", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { approvingWorkOrder = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Estimate Change Request Dialog
    decliningWorkOrder?.let { wo ->
        var reason by remember(wo.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { decliningWorkOrder = null },
            title = { Text("Ask Question / Request Changes", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Let our repair coordinator know what you'd like adjusted on ${wo.category}.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Your question or requested changes") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRequestEstimateChanges(wo, reason)
                        decliningWorkOrder = null
                    },
                    enabled = reason.isNotBlank()
                ) {
                    Text("Send Feedback", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { decliningWorkOrder = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

/**
 * Self-Service Controls Tab:
 * - Structured Service Request Composer
 * - Gate-Access & Pet Instructions Updater
 * - Vacation Notification Manager
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PortalSelfServiceControlsSection(
    customer: Customer,
    vacationNotice: CustomerVacationNotice,
    prefillRequestCategory: String,
    prefillRequestDetails: String,
    brandName: String,
    onSubmitServiceRequest: (category: String, preferredDate: String, details: String) -> Unit,
    onUpdateGateAccess: (gateCode: String, accessNotes: String, petWarning: String) -> Unit,
    onSaveVacationNotice: (CustomerVacationNotice) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember(prefillRequestCategory) {
        mutableStateOf(
            prefillRequestCategory.ifBlank { CustomerPortalEngine.SERVICE_REQUEST_CATEGORIES.first() }
        )
    }
    var preferredDate by remember { mutableStateOf("") }
    var requestDetails by remember(prefillRequestDetails) { mutableStateOf(prefillRequestDetails) }

    var gateCode by remember(customer.id, customer.gateCode) { mutableStateOf(customer.gateCode) }
    var petWarning by remember(customer.id, customer.petWarning) { mutableStateOf(customer.petWarning) }
    var accessNotes by remember(customer.id, customer.notes) {
        val existingLine = customer.notes.lines()
            .firstOrNull { it.trim().startsWith(CustomerPortalEngine.GATE_ACCESS_NOTE_PREFIX, ignoreCase = true) }
            ?.removePrefix(CustomerPortalEngine.GATE_ACCESS_NOTE_PREFIX)
            ?.removeSuffix("]")
            ?.trim()
            .orEmpty()
        mutableStateOf(existingLine)
    }

    var vacEnabled by remember(customer.id, vacationNotice) { mutableStateOf(vacationNotice.enabled) }
    var vacStart by remember(customer.id, vacationNotice) { mutableStateOf(vacationNotice.startDateIso) }
    var vacEnd by remember(customer.id, vacationNotice) { mutableStateOf(vacationNotice.endDateIso) }
    var vacInstructions by remember(customer.id, vacationNotice) { mutableStateOf(vacationNotice.instructions) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Structured Service Request Card
        ElevatedCard(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("portal_request_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.EditNote, contentDescription = "Service request", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Column {
                        Text("Submit a Service Request", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                        Text(
                            text = "Creates an instant ticket on the $brandName dispatch board",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CustomerPortalEngine.SERVICE_REQUEST_CATEGORIES.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat, fontSize = 11.sp) }
                        )
                    }
                }

                OutlinedTextField(
                    value = preferredDate,
                    onValueChange = { preferredDate = it },
                    label = { Text("Preferred Date (optional, e.g., This Friday)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = requestDetails,
                    onValueChange = { requestDetails = it },
                    label = { Text("Request Details") },
                    placeholder = { Text("Describe what you need (extra shock, filter clean, leak check)...") },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("portal_request_text_input")
                )

                Button(
                    onClick = {
                        if (requestDetails.isNotBlank()) {
                            onSubmitServiceRequest(selectedCategory, preferredDate, requestDetails)
                            requestDetails = ""
                            preferredDate = ""
                        }
                    },
                    enabled = requestDetails.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("portal_submit_request_btn")
                ) {
                    Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Send Request to $brandName", fontWeight = FontWeight.Bold)
                }
            }
        }

        // 2. Gate-Access & Pet Instructions Update Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("portal_gate_access_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Key, contentDescription = "Gate access updates", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Column {
                        Text("Gate-Access & Yard Updates", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                        Text(
                            text = "Updates sync directly to your technician's route card",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = gateCode,
                    onValueChange = { gateCode = it },
                    label = { Text("Gate Code / Lockbox PIN") },
                    placeholder = { Text("e.g., #4829 or Side Gate Unlocked") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("portal_gate_code_input")
                )
                OutlinedTextField(
                    value = petWarning,
                    onValueChange = { petWarning = it },
                    label = { Text("Pets in Yard Notice") },
                    placeholder = { Text("e.g., Friendly Golden Retriever — keep gate latched") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = accessNotes,
                    onValueChange = { accessNotes = it },
                    label = { Text("Entry & Equipment Pad Instructions") },
                    placeholder = { Text("e.g., Enter through left wood gate, call on arrival") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = { onUpdateGateAccess(gateCode, accessNotes, petWarning) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("portal_gate_update_btn")
                ) {
                    Text("Update Gate Access", fontWeight = FontWeight.Bold)
                }
            }
        }

        // 3. Vacation Notification Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("portal_vacation_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.FlightTakeoff, contentDescription = "Vacation notifications", tint = PortalAmber, modifier = Modifier.size(20.dp))
                        Column {
                            Text("Vacation Notification", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                            Text(
                                text = "Alert your tech about travel dates & gate/cover instructions",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = vacEnabled,
                        onCheckedChange = { vacEnabled = it },
                        modifier = Modifier.testTag("portal_vacation_switch")
                    )
                }

                if (vacEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = vacStart,
                            onValueChange = { vacStart = it },
                            label = { Text("Depart (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = vacEnd,
                            onValueChange = { vacEnd = it },
                            label = { Text("Return (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = vacInstructions,
                        onValueChange = { vacInstructions = it },
                        label = { Text("While-Away Instructions") },
                        placeholder = { Text("e.g., Continue weekly service, cover will be on, check water level") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Button(
                    onClick = {
                        onSaveVacationNotice(
                            CustomerVacationNotice(
                                enabled = vacEnabled,
                                startDateIso = vacStart,
                                endDateIso = vacEnd,
                                instructions = vacInstructions
                            )
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("portal_vacation_save_btn")
                ) {
                    Text(
                        text = if (vacEnabled) "Save Vacation Notification" else "Clear Vacation Notice",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * Commercial Multi-Property Management & Health-Department Compliance Records Section.
 */
@Composable
fun PortalCommercialComplianceSection(
    activeCustomer: Customer,
    managedProperties: List<Customer>,
    bodiesOfWater: List<BodyOfWater>,
    complianceSummary: CommercialComplianceSummary,
    onSelectProperty: (Customer) -> Unit,
    onDownloadCompliancePdf: () -> Unit,
    onDownloadComplianceCsv: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Multi-Property Portfolio Switcher
        ElevatedCard(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("portal_commercial_properties_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Apartment, contentDescription = "Commercial properties", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Column {
                        Text(
                            text = "Multi-Property Commercial Management (${managedProperties.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Switch properties to inspect bodies of water & compliance logs",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    managedProperties.forEach { prop ->
                        val selected = prop.id == activeCustomer.id
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectProperty(prop) },
                            label = {
                                Text(
                                    text = prop.commercialFacilityName.ifBlank { prop.name },
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        )
                    }
                }

                if (bodiesOfWater.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "Bodies of Water at ${complianceSummary.facilityName} (${bodiesOfWater.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    bodiesOfWater.forEach { body ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${body.name} (${body.waterType})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "%,d gal • ${body.sanitizerType} • Target pH ${body.targetPh}, Cl ${body.targetChlorine} ppm".format(Locale.US, body.gallons),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    if (body.minFlowRateGpm > 0) {
                                        Text(
                                            text = "Min ${body.minFlowRateGpm.toInt()} GPM",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = "Max ${body.maxFilterPressurePsi.toInt()} PSI",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Downloadable Health-Department Compliance Records Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.25.dp, PortalGreen.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("portal_commercial_compliance_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Verified, contentDescription = "Health department compliance", tint = PortalGreen, modifier = Modifier.size(22.dp))
                        Column {
                            Text("Health-Department Compliance Log", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                            Text(
                                text = "${complianceSummary.compliantLogs}/${complianceSummary.totalLogs} inspections passed code",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (complianceSummary.complianceRatePercent >= 90.0) PortalGreen.copy(alpha = 0.14f) else PortalAmber.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "${String.format(Locale.US, "%.0f", complianceSummary.complianceRatePercent)}%",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (complianceSummary.complianceRatePercent >= 90.0) PortalGreen else PortalAmber,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                // Export Buttons (PDF & CSV)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onDownloadCompliancePdf,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1.2f)
                            .heightIn(min = 48.dp)
                            .testTag("portal_download_compliance_pdf_btn")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Compliance PDF", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onDownloadComplianceCsv,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("portal_download_compliance_csv_btn")
                    ) {
                        Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export CSV", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }

                if (complianceSummary.rows.isEmpty()) {
                    Text(
                        text = "No commercial water logs recorded yet. Completed visits will populate this audit table automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    complianceSummary.rows.take(10).forEach { row ->
                        val rowColor = if (row.isCompliant) PortalGreen else PortalRed
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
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
                                    Text(
                                        text = "${row.bodyOfWaterName} • ${row.formattedDateTime}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = rowColor.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = if (row.isCompliant) "PASS" else "FLAG",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = rowColor,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Cl ${String.format(Locale.US, "%.1f", row.freeChlorine)} ppm • pH ${String.format(Locale.US, "%.2f", row.pH)} • Alk ${row.totalAlkalinity} • ${row.waterTempF}°F • ${row.filterPressurePsi} PSI" +
                                        if (row.flowRateGpm > 0) " • ${row.flowRateGpm.toInt()} GPM" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (row.flags.isNotEmpty()) {
                                    Text(
                                        text = "Flags: ${row.flags.joinToString(" • ")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PortalRed
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
