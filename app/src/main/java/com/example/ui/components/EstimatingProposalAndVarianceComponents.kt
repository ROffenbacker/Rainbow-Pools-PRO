package com.example.ui.components

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.CompanyBranding
import com.example.data.model.Invoice
import com.example.data.model.JobProfitabilityVariance
import com.example.data.model.JobProfitabilityVarianceStatus
import com.example.data.model.PartReservationStatus
import com.example.data.model.PortfolioEstimatingVarianceSummary
import com.example.data.model.RepairEstimateBreakdown
import com.example.data.model.WorkOrder
import com.example.util.IntelligentEstimatingEngine
import java.io.File
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ProfitEmerald = Color(0xFF059669)
private val ProfitSky = Color(0xFF0284C7)
private val ProfitAmber = Color(0xFFD97706)
private val ProfitCrimson = Color(0xFFDC2626)

private fun parseHexOrDefault(hex: String?, fallback: Color): Color {
    val clean = hex?.trim().orEmpty()
    if (!Regex("^#[0-9a-fA-F]{6}$").matches(clean)) return fallback
    return runCatching { Color(android.graphics.Color.parseColor(clean)) }.getOrDefault(fallback)
}

/**
 * Professional Branded Proposal Preview & Export Dialog.
 * Renders the customer-facing proposal using tenant [CompanyBranding], proposal number,
 * validity date, itemized scope, deposit schedule, warranty terms, and digital signature block.
 */
@Composable
fun BrandedProposalPreviewDialog(
    workOrder: WorkOrder,
    breakdown: RepairEstimateBreakdown,
    branding: CompanyBranding,
    customerAddress: String,
    canSendEmailDirectly: Boolean,
    onDismiss: () -> Unit,
    onEmailProposal: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val currency = remember { NumberFormat.getCurrencyInstance(Locale.US) }
    val primaryColor = remember(branding.primaryColorHex) { parseHexOrDefault(branding.primaryColorHex, Color(0xFF0B2257)) }
    val accentColor = remember(branding.secondaryColorHex) { parseHexOrDefault(branding.secondaryColorHex, ProfitSky) }

    val companyName = branding.companyName.ifBlank { "Rainbow Pools Unlimited LLC" }
    val companyPhone = branding.supportPhone.ifBlank { "(813) 701-4485" }
    val companyEmail = branding.supportEmail.ifBlank { "service@rainbowpools.com" }
    val proposalNo = breakdown.proposalNumber.ifBlank {
        IntelligentEstimatingEngine.generateProposalNumber(breakdown.estimateId, breakdown.createdAtMillis)
    }
    val validUntil = breakdown.proposalValidUntilDate.ifBlank {
        IntelligentEstimatingEngine.defaultValidUntilDate(14, breakdown.createdAtMillis)
    }
    val warranty = breakdown.warrantyTerms.ifBlank {
        "1-year installation workmanship warranty; manufacturer warranty applies to new OEM equipment."
    }
    val depositPct = breakdown.depositPercent.coerceIn(10, 100)
    val depositAmt = IntelligentEstimatingEngine.roundCents(breakdown.suggestedSellingPrice * (depositPct / 100.0))
    val balanceAmt = IntelligentEstimatingEngine.roundCents((breakdown.suggestedSellingPrice - depositAmt).coerceAtLeast(0.0))

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .heightIn(max = 760.dp)
                    .testTag("branded_proposal_preview_dialog")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Branded Company Header
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(listOf(primaryColor, accentColor))
                            )
                            .padding(horizontal = 16.dp, vertical = 16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${companyName.uppercase(Locale.US)} • OFFICIAL PROPOSAL",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFFE0F2FE),
                                        letterSpacing = 0.8.sp
                                    )
                                    Text(
                                        text = workOrder.category,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White
                                    )
                                }
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.testTag("proposal_preview_close_btn")
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Close proposal preview", tint = Color.White)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Proposal #$proposalNo",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "Valid thru $validUntil",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFFE0F2FE)
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Customer & Equipment Block
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "PREPARED FOR",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = workOrder.customerName.ifBlank { "Valued Customer" },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                if (customerAddress.isNotBlank()) {
                                    Text(
                                        text = customerAddress,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                val equipSummary = breakdown.equipmentSummary.ifBlank { workOrder.equipmentSummary }
                                if (equipSummary.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Target Equipment: $equipSummary",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = accentColor
                                    )
                                }
                            }
                        }

                        // Itemized Scope Table (Hides internal wholesale costs & margins from customer!)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "SCOPE OF WORK & EQUIPMENT",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "ALLOCATION",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                if (breakdown.lineItems.isEmpty()) {
                                    ProposalScopeRow("Equipment & Replacement Parts Package", "OEM-grade parts & seals", "Included")
                                } else {
                                    breakdown.lineItems.forEach { item ->
                                        val statusLabel = when (item.reservationStatus) {
                                            PartReservationStatus.RESERVED_IN_STOCK -> " • Reserved In Stock"
                                            PartReservationStatus.ON_SUPPLIER_ORDER -> " • Supplier Hold"
                                            PartReservationStatus.CONSUMED -> " • Installed"
                                            else -> ""
                                        }
                                        ProposalScopeRow(
                                            title = item.title,
                                            subtitle = "Qty ${item.quantity}${if (item.sku.isNotBlank()) " • SKU ${item.sku}" else ""}$statusLabel",
                                            allocation = "Included"
                                        )
                                    }
                                }
                                ProposalScopeRow(
                                    title = "Certified Installation & Commissioning",
                                    subtitle = "Estimated ${breakdown.installationLaborHours} hrs technician install, leak & startup test",
                                    allocation = "Included"
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(accentColor.copy(alpha = 0.10f))
                                        .padding(horizontal = 12.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Total Proposal Investment",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = currency.format(breakdown.suggestedSellingPrice),
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Black,
                                        color = ProfitEmerald
                                    )
                                }
                            }
                        }

                        // Deposit Schedule & Warranty
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Payment Schedule: $depositPct% Deposit (${currency.format(depositAmt)}) upon approval • Balance (${currency.format(balanceAmt)}) due upon completion.",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Warranty: $warranty",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Contact: $companyPhone • $companyEmail",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Approval & Verification Digest Block
                        if (breakdown.hasDigitalSignature) {
                            val stamp = SimpleDateFormat("MMM d, yyyy 'at' h:mm a", Locale.US)
                                .format(Date(breakdown.signedAtMillis ?: breakdown.updatedAtMillis))
                            val digest = breakdown.signatureVerificationDigest.ifBlank {
                                IntelligentEstimatingEngine.computeSignatureDigest(
                                    workOrder.id,
                                    workOrder.customerId,
                                    breakdown.signedByName,
                                    breakdown.signedAtMillis ?: breakdown.updatedAtMillis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = ProfitEmerald.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, ProfitEmerald.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Verified, contentDescription = null, tint = ProfitEmerald)
                                    Column {
                                        Text(
                                            text = "Digitally Approved by ${breakdown.signedByName}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = ProfitEmerald
                                        )
                                        Text(
                                            text = "$stamp • Digest $digest",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val html = IntelligentEstimatingEngine.formatBrandedProposalHtml(
                                    workOrder = workOrder,
                                    breakdown = breakdown.copy(proposalNumber = proposalNo, proposalValidUntilDate = validUntil, warrantyTerms = warranty),
                                    branding = branding,
                                    customerAddress = customerAddress,
                                    senderEmail = companyEmail
                                )
                                runCatching {
                                    val dir = File(context.filesDir, "proposals").apply { mkdirs() }
                                    val safeFileName = proposalNo.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".html"
                                    val outFile = File(dir, safeFileName)
                                    outFile.writeText(html, Charsets.UTF_8)
                                    Toast.makeText(context, "Saved branded proposal to ${outFile.name}", Toast.LENGTH_LONG).show()
                                }.onFailure {
                                    Toast.makeText(context, "Unable to export proposal file", Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("proposal_export_html_btn")
                        ) {
                            Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Save HTML", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = {
                                val plain = IntelligentEstimatingEngine.formatEstimatePlainText(
                                    workOrder = workOrder,
                                    breakdown = breakdown.copy(proposalNumber = proposalNo, proposalValidUntilDate = validUntil, warrantyTerms = warranty),
                                    companyName = companyName,
                                    companyPhone = companyPhone
                                )
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Proposal $proposalNo — $companyName")
                                    putExtra(Intent.EXTRA_TEXT, plain)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(sendIntent, "Share Branded Proposal"))
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("proposal_share_btn")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Share", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }

                        if (onEmailProposal != null && canSendEmailDirectly) {
                            Button(
                                onClick = {
                                    onEmailProposal()
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1.1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("proposal_email_btn")
                            ) {
                                Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Email", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProposalScopeRow(title: String, subtitle: String, allocation: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(allocation, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    }
}

/**
 * Interactive Dialog for Recording Realized Post-Installation Job Costs & Comparing
 * Actual vs. Estimated Job Profitability.
 */
@Composable
fun JobActualProfitabilityDialog(
    workOrder: WorkOrder,
    invoices: List<Invoice>,
    onDismiss: () -> Unit,
    onSaveActuals: (
        actualPartsCost: Double,
        actualLaborHours: Double,
        actualHourlyLaborCost: Double,
        actualAdditionalExpenses: Double,
        actualBilledRevenue: Double,
        actualCostNotes: String
    ) -> Unit
) {
    val currency = remember { NumberFormat.getCurrencyInstance(Locale.US) }
    val eb = workOrder.estimateBreakdown
    val baselineVariance = remember(workOrder, invoices) {
        IntelligentEstimatingEngine.calculateJobProfitabilityVariance(workOrder, invoices)
    }

    var actualPartsStr by remember {
        mutableStateOf(String.format(Locale.US, "%.2f", eb?.actualPartsCost ?: baselineVariance.estimatedPartsCost))
    }
    var actualHoursStr by remember {
        mutableStateOf(String.format(Locale.US, "%.2f", eb?.actualLaborHours ?: baselineVariance.estimatedLaborHours))
    }
    var actualHourlyStr by remember {
        mutableStateOf(String.format(Locale.US, "%.2f", eb?.actualHourlyLaborCost ?: (eb?.hourlyLaborCost ?: IntelligentEstimatingEngine.DEFAULT_HOURLY_LABOR_COST)))
    }
    var actualExpensesStr by remember {
        mutableStateOf(String.format(Locale.US, "%.2f", eb?.actualAdditionalExpenses ?: baselineVariance.estimatedAdditionalExpenses))
    }
    var actualRevenueStr by remember {
        mutableStateOf(String.format(Locale.US, "%.2f", eb?.actualBilledRevenue ?: baselineVariance.actualRevenue))
    }
    var notes by remember { mutableStateOf(eb?.actualCostNotes.orEmpty()) }

    val parsedParts = actualPartsStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val parsedHours = actualHoursStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val parsedHourly = actualHourlyStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val parsedExpenses = actualExpensesStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val parsedRevenue = actualRevenueStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

    val previewWo = remember(parsedParts, parsedHours, parsedHourly, parsedExpenses, parsedRevenue, workOrder) {
        val base = workOrder.estimateBreakdown ?: RepairEstimateBreakdown(
            estimateId = "est_${workOrder.id}",
            suggestedSellingPrice = workOrder.estimate.coerceAtLeast(0.0)
        )
        workOrder.copy(
            estimateBreakdown = base.copy(
                actualPartsCost = parsedParts,
                actualLaborHours = parsedHours,
                actualHourlyLaborCost = parsedHourly,
                actualAdditionalExpenses = parsedExpenses,
                actualBilledRevenue = parsedRevenue,
                actualRecordedAtMillis = System.currentTimeMillis()
            )
        )
    }
    val liveVariance = remember(previewWo, invoices) {
        IntelligentEstimatingEngine.calculateJobProfitabilityVariance(previewWo, invoices)
    }
    val statusColor = varianceStatusColor(liveVariance.status)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .heightIn(max = 760.dp)
                    .testTag("job_actual_profitability_dialog")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Actual vs. Estimated Profitability",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "${workOrder.customerName} • ${workOrder.category}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close actual profitability dialog")
                        }
                    }

                    HorizontalDivider()

                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Live Variance Scorecard
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = statusColor.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.40f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (liveVariance.profitVarianceDollars >= 0.0) Icons.Default.TrendingUp else Icons.Default.TrendingDown,
                                            contentDescription = null,
                                            tint = statusColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = liveVariance.status.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = statusColor
                                        )
                                    }
                                    Text(
                                        text = "Driver: ${liveVariance.primaryOverrunDriver}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                VarianceCompareRow(
                                    label = "Revenue",
                                    est = currency.format(liveVariance.estimatedRevenue),
                                    act = currency.format(liveVariance.actualRevenue),
                                    delta = formatSignedCurrency(liveVariance.actualRevenue - liveVariance.estimatedRevenue, currency),
                                    positiveIsGood = true,
                                    deltaNumeric = liveVariance.actualRevenue - liveVariance.estimatedRevenue
                                )
                                VarianceCompareRow(
                                    label = "Total Job Cost",
                                    est = currency.format(liveVariance.estimatedTotalCost),
                                    act = currency.format(liveVariance.actualTotalCost),
                                    delta = formatSignedCurrency(liveVariance.costVarianceDollars, currency),
                                    positiveIsGood = false,
                                    deltaNumeric = liveVariance.costVarianceDollars
                                )
                                VarianceCompareRow(
                                    label = "Gross Profit",
                                    est = currency.format(liveVariance.estimatedGrossProfit),
                                    act = currency.format(liveVariance.actualGrossProfit),
                                    delta = formatSignedCurrency(liveVariance.profitVarianceDollars, currency),
                                    positiveIsGood = true,
                                    deltaNumeric = liveVariance.profitVarianceDollars
                                )
                                VarianceCompareRow(
                                    label = "Gross Margin",
                                    est = "${liveVariance.estimatedGrossMarginPercent}%",
                                    act = "${liveVariance.actualGrossMarginPercent}%",
                                    delta = "${if (liveVariance.marginVariancePoints >= 0.0) "+" else ""}${liveVariance.marginVariancePoints}pp",
                                    positiveIsGood = true,
                                    deltaNumeric = liveVariance.marginVariancePoints
                                )
                            }
                        }

                        Text(
                            text = "Enter Realized Post-Installation Job Costs",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = actualPartsStr,
                                onValueChange = { actualPartsStr = it },
                                label = { Text("Actual Parts ($)") },
                                supportingText = { Text("Est: ${currency.format(liveVariance.estimatedPartsCost)}") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("actual_parts_cost_input")
                            )
                            OutlinedTextField(
                                value = actualExpensesStr,
                                onValueChange = { actualExpensesStr = it },
                                label = { Text("Actual Addl ($)") },
                                supportingText = { Text("Est: ${currency.format(liveVariance.estimatedAdditionalExpenses)}") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("actual_expenses_input")
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = actualHoursStr,
                                onValueChange = { actualHoursStr = it },
                                label = { Text("Actual Labor (hrs)") },
                                supportingText = { Text("Est: ${liveVariance.estimatedLaborHours} hrs") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("actual_labor_hours_input")
                            )
                            OutlinedTextField(
                                value = actualHourlyStr,
                                onValueChange = { actualHourlyStr = it },
                                label = { Text("Labor Rate ($/hr)") },
                                supportingText = { Text("Burdened hourly") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("actual_hourly_rate_input")
                            )
                        }

                        OutlinedTextField(
                            value = actualRevenueStr,
                            onValueChange = { actualRevenueStr = it },
                            label = { Text("Actual Billed Revenue ($)") },
                            supportingText = { Text("Estimated Quote: ${currency.format(liveVariance.estimatedRevenue)}") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("actual_revenue_input")
                        )

                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text("Variance Notes (e.g. extra PVC fittings, seized bolts)") },
                            minLines = 2,
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("actual_variance_notes_input")
                        )
                    }

                    HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Cancel", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                onSaveActuals(
                                    parsedParts,
                                    parsedHours,
                                    parsedHourly,
                                    parsedExpenses,
                                    parsedRevenue,
                                    notes
                                )
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ProfitEmerald),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("save_actual_profitability_btn")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save Actual Job Costs", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VarianceCompareRow(
    label: String,
    est: String,
    act: String,
    delta: String,
    positiveIsGood: Boolean,
    deltaNumeric: Double
) {
    val isGood = if (positiveIsGood) deltaNumeric >= -0.01 else deltaNumeric <= 0.01
    val deltaColor = when {
        kotlin.math.abs(deltaNumeric) < 0.01 -> MaterialTheme.colorScheme.onSurfaceVariant
        isGood -> ProfitEmerald
        else -> ProfitCrimson
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1.1f))
        Text("Est $est", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.9f))
        Text("Act $act", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.9f))
        Text(delta, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black, color = deltaColor)
    }
}

/**
 * Portfolio-wide Estimating & Actual vs. Estimated Profitability Executive Scorecard.
 * Used inside Executive BI Hub and Repairs Tab.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EstimatingPortfolioScorecardCard(
    summary: PortfolioEstimatingVarianceSummary,
    onOpenNewEstimate: (() -> Unit)? = null,
    onSelectJobVariance: ((JobProfitabilityVariance) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val currency = remember { NumberFormat.getCurrencyInstance(Locale.US) }
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("estimating_portfolio_scorecard")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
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
                    Icon(Icons.Default.Analytics, contentDescription = null, tint = ProfitSky)
                    Column {
                        Text(
                            text = "Intelligent Estimating • Actual vs. Estimated",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Realized job margin tracking & estimate-to-work-order funnel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (onOpenNewEstimate != null) {
                    OutlinedButton(
                        onClick = onOpenNewEstimate,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("scorecard_new_estimate_btn")
                    ) {
                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Estimate", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Funnel Pills
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ScorecardPill("Estimates: ${summary.totalEstimatesCount}", ProfitSky)
                ScorecardPill("Approved: ${summary.approvedEstimatesCount} (${summary.approvalRatePercent}%)", ProfitEmerald)
                ScorecardPill("Work Orders: ${summary.convertedWorkOrdersCount}", Color(0xFF7C3AED))
                ScorecardPill("Invoiced: ${summary.invoicedJobsCount}", ProfitAmber)
                ScorecardPill("Actuals Logged: ${summary.jobsWithActualsCount}", MaterialTheme.colorScheme.primary)
            }

            // Realized vs Estimated KPI Trio
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScorecardKpi(
                    label = "Pipeline Value",
                    value = currency.format(summary.totalEstimatedPipelineValue),
                    sub = "${summary.totalEstimatesCount} active quotes",
                    modifier = Modifier.weight(1f)
                )
                ScorecardKpi(
                    label = "Est vs Act GM",
                    value = if (summary.jobsWithActualsCount > 0) {
                        "${summary.avgEstimatedMarginPercent}% → ${summary.avgActualMarginPercent}%"
                    } else {
                        "${summary.avgEstimatedMarginPercent}% Est"
                    },
                    sub = if (summary.jobsWithActualsCount > 0) {
                        "${if (summary.marginVariancePoints >= 0) "+" else ""}${summary.marginVariancePoints}pp variance"
                    } else {
                        "Log actuals on completed jobs"
                    },
                    valueColor = when {
                        summary.jobsWithActualsCount == 0 -> MaterialTheme.colorScheme.onSurface
                        summary.marginVariancePoints >= -1.0 -> ProfitEmerald
                        else -> ProfitCrimson
                    },
                    modifier = Modifier.weight(1f)
                )
                ScorecardKpi(
                    label = "Cost Driver",
                    value = summary.topOverrunDriver,
                    sub = if (summary.jobsWithActualsCount > 0) {
                        "${summary.jobsBeatingOrMeetingTarget} on target / ${summary.jobsOverBudget} over"
                    } else {
                        "Realized audit ready"
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            if (summary.jobVariances.isNotEmpty()) {
                HorizontalDivider()
                summary.jobVariances.take(4).forEach { jv ->
                    val chipColor = varianceStatusColor(jv.status)
                    Surface(
                        onClick = { onSelectJobVariance?.invoke(jv) },
                        enabled = onSelectJobVariance != null,
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${jv.customerName} • ${jv.category}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (jv.hasRecordedActuals) {
                                        "Est ${currency.format(jv.estimatedGrossProfit)} (${jv.estimatedGrossMarginPercent}%) vs Act ${currency.format(jv.actualGrossProfit)} (${jv.actualGrossMarginPercent}%)"
                                    } else {
                                        "Est Quote ${currency.format(jv.estimatedRevenue)} • Est GM ${jv.estimatedGrossMarginPercent}% • Tap to log actuals"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = chipColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = if (jv.hasRecordedActuals) {
                                        "${if (jv.marginVariancePoints >= 0) "+" else ""}${jv.marginVariancePoints}pp"
                                    } else {
                                        "Log Actuals"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Black,
                                    color = chipColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScorecardPill(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.13f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ScorecardKpi(
    label: String,
    value: String,
    sub: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun varianceStatusColor(status: JobProfitabilityVarianceStatus): Color = when (status) {
    JobProfitabilityVarianceStatus.PENDING_ACTUALS -> ProfitSky
    JobProfitabilityVarianceStatus.BEAT_TARGET -> ProfitEmerald
    JobProfitabilityVarianceStatus.ON_TARGET -> ProfitEmerald
    JobProfitabilityVarianceStatus.SLIGHT_OVERRUN -> ProfitAmber
    JobProfitabilityVarianceStatus.MARGIN_EROSION -> ProfitCrimson
}

private fun formatSignedCurrency(amount: Double, fmt: NumberFormat): String {
    val prefix = if (amount >= 0.0) "+" else "-"
    return "$prefix${fmt.format(kotlin.math.abs(amount))}"
}
