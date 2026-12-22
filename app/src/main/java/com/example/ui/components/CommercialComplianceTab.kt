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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CommercialInspectionPolicy
import com.example.data.model.CommercialInspectionRecord
import com.example.data.model.ComplianceCorrectiveAction
import com.example.data.model.CorrectiveActionSeverity
import com.example.data.model.Customer
import com.example.data.model.OperatorCertification
import com.example.data.model.ServiceReport
import com.example.data.model.Technician
import com.example.util.CertExpirationStatus
import com.example.util.CommercialComplianceEngine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val CompGreen = Color(0xFF059669)
private val CompAmber = Color(0xFFD97706)
private val CompRed = Color(0xFFDC2626)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommercialComplianceTab(
    policy: CommercialInspectionPolicy,
    inspections: List<CommercialInspectionRecord>,
    correctiveActions: List<ComplianceCorrectiveAction>,
    certifications: List<OperatorCertification>,
    customers: List<Customer>,
    reports: List<ServiceReport>,
    technicians: List<Technician>,
    currentTechnicianName: String,
    hasAdminAccess: Boolean,
    onUpdatePolicy: (CommercialInspectionPolicy) -> Unit,
    onRecordInspection: (CommercialInspectionRecord) -> Unit,
    onResolveCorrectiveAction: (String, String) -> Unit,
    onCreateWorkOrderForAction: (ComplianceCorrectiveAction) -> Unit,
    onSaveCertification: (OperatorCertification) -> Unit,
    onDeleteCertification: (String) -> Unit,
    onExportRegulatoryPacket: () -> Unit,
    modifier: Modifier = Modifier
) {
    val commercialCustomers = remember(customers) {
        customers.filter { it.propertyType.equals("COMMERCIAL", ignoreCase = true) }
            .ifEmpty { customers.filter { it.isActive } }
    }
    var section by remember { mutableStateOf("INSPECTIONS") } // INSPECTIONS, ACTIONS, CERTS, STANDARDS
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy", Locale.US) }

    // Inspection logger state
    var selectedCustomerId by remember(commercialCustomers) {
        mutableStateOf(commercialCustomers.firstOrNull()?.id.orEmpty())
    }
    var bodyName by remember { mutableStateOf("Main Commercial Pool") }
    var fcText by remember { mutableStateOf("3.0") }
    var phText by remember { mutableStateOf("7.4") }
    var cyaText by remember { mutableStateOf("30") }
    var flowText by remember { mutableStateOf("140") }
    var mainDrainVisible by remember { mutableStateOf(true) }
    var vgbCompliant by remember { mutableStateOf(true) }
    var safetyGearOk by remember { mutableStateOf(true) }
    var gateOk by remember { mutableStateOf(true) }
    var phoneOk by remember { mutableStateOf(true) }
    var inspNotes by remember { mutableStateOf("") }

    // Policy editor state
    var jurisdiction by remember(policy) { mutableStateOf(policy.jurisdictionLabel) }
    var poolFcMin by remember(policy) { mutableStateOf(policy.poolFreeChlorineMin.toString()) }
    var poolFcMax by remember(policy) { mutableStateOf(policy.poolFreeChlorineMax.toString()) }
    var phMin by remember(policy) { mutableStateOf(policy.phMin.toString()) }
    var phMax by remember(policy) { mutableStateOf(policy.phMax.toString()) }
    var maxCya by remember(policy) { mutableStateOf(policy.maxCyanuricAcidPpm.toInt().toString()) }

    // CPO certification form state
    var certHolder by remember { mutableStateOf(technicians.firstOrNull()?.name ?: currentTechnicianName) }
    var certTitle by remember { mutableStateOf("Certified Pool Operator (CPO)") }
    var certLicense by remember { mutableStateOf("") }
    var certAgency by remember { mutableStateOf("PHTA / Florida DOH") }
    var certYearsValid by remember { mutableStateOf("5") }

    val openActionsCount = correctiveActions.count { !it.resolved }
    val expiringCertsCount = certifications.count {
        CommercialComplianceEngine.evaluateCertificationStatus(it) != CertExpirationStatus.VALID
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("commercial_compliance_tab")
    ) {
        // Summary & Export Header
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            border = BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("Commercial Pool Compliance", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                            Text(
                                text = "${policy.jurisdictionLabel} • FC ${policy.poolFreeChlorineMin}–${policy.poolFreeChlorineMax} • pH ${policy.phMin}–${policy.phMax} • CYA ≤${policy.maxCyanuricAcidPpm.toInt()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Button(
                        onClick = onExportRegulatoryPacket,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 42.dp).testTag("compliance_export_pdf_btn")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("PDF Packet", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = section == "INSPECTIONS",
                        onClick = { section = "INSPECTIONS" },
                        label = { Text("Inspections (${inspections.size})", fontWeight = FontWeight.Bold, fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = section == "ACTIONS",
                        onClick = { section = "ACTIONS" },
                        label = { Text("Corrective ($openActionsCount)", fontWeight = FontWeight.Bold, fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = section == "CERTS",
                        onClick = { section = "CERTS" },
                        label = { Text("CPO Certs (${certifications.size}${if (expiringCertsCount > 0) " • $expiringCertsCount!" else ""})", fontWeight = FontWeight.Bold, fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = section == "STANDARDS",
                        onClick = { section = "STANDARDS" },
                        label = { Text("Requirements", fontWeight = FontWeight.Bold, fontSize = 11.sp) }
                    )
                }
            }
        }

        when (section) {
            "INSPECTIONS" -> {
                // New Commercial Inspection Form
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Log Commercial Health Inspection", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            commercialCustomers.take(8).forEach { cust ->
                                FilterChip(
                                    selected = selectedCustomerId == cust.id,
                                    onClick = { selectedCustomerId = cust.id },
                                    label = { Text(cust.name, fontSize = 11.sp, maxLines = 1) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = bodyName,
                            onValueChange = { bodyName = it },
                            label = { Text("Body of Water (e.g., Main Pool, Heated Spa)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(value = fcText, onValueChange = { fcText = it }, label = { Text("FC ppm") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = phText, onValueChange = { phText = it }, label = { Text("pH") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = cyaText, onValueChange = { cyaText = it }, label = { Text("CYA") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = flowText, onValueChange = { flowText = it }, label = { Text("GPM") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        SafetyCheckRow("Main drain clearly visible & water clear", mainDrainVisible) { mainDrainVisible = it }
                        SafetyCheckRow("VGB anti-entrapment drain covers intact & current", vgbCompliant) { vgbCompliant = it }
                        SafetyCheckRow("Shepherd's hook, life ring & depth markers present", safetyGearOk) { safetyGearOk = it }
                        SafetyCheckRow("Perimeter barrier & self-latching gate verified", gateOk) { gateOk = it }
                        SafetyCheckRow("Poolside emergency phone / 911 signage working", phoneOk) { phoneOk = it }
                        OutlinedTextField(
                            value = inspNotes,
                            onValueChange = { inspNotes = it },
                            label = { Text("Inspector Observations") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                val target = commercialCustomers.find { it.id == selectedCustomerId }
                                if (target != null) {
                                    onRecordInspection(
                                        CommercialInspectionRecord(
                                            customerId = target.id,
                                            customerName = target.name,
                                            bodyName = bodyName.ifBlank { "Main Commercial Pool" },
                                            inspectorName = currentTechnicianName.ifBlank { "CPO Inspector" },
                                            freeChlorine = fcText.toDoubleOrNull(),
                                            ph = phText.toDoubleOrNull(),
                                            cyanuricAcid = cyaText.toDoubleOrNull(),
                                            flowRateGpm = flowText.toDoubleOrNull(),
                                            waterClarityClear = mainDrainVisible,
                                            mainDrainVisible = mainDrainVisible,
                                            safetyEquipmentPresent = safetyGearOk,
                                            selfLatchingGateOk = gateOk,
                                            emergencyPhoneWorking = phoneOk,
                                            vgbCoversCompliant = vgbCompliant,
                                            notes = inspNotes.trim()
                                        )
                                    )
                                    inspNotes = ""
                                }
                            },
                            enabled = selectedCustomerId.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("compliance_submit_inspection_btn")
                        ) {
                            Text("Evaluate & Save Regulatory Log", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Recent Commercial Service Report Chemical Audit + Logged Inspections
                val recentCommercialReports = remember(reports, commercialCustomers) {
                    val commIds = commercialCustomers.map { it.id }.toSet()
                    reports.filter { it.customerId in commIds }.sortedByDescending { it.serviceTimestamp }.take(6)
                }
                if (inspections.isNotEmpty() || recentCommercialReports.isNotEmpty()) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Recent Inspections & Chemical Logs", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                            inspections.take(10).forEach { rec ->
                                val tint = if (rec.passed) CompGreen else CompRed
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = tint.copy(alpha = 0.08f),
                                    border = BorderStroke(1.dp, tint.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("${rec.customerName} • ${rec.bodyName}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                            Text(if (rec.passed) "PASS" else "ACTION REQ", color = tint, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelSmall)
                                        }
                                        Text(
                                            text = "FC ${rec.freeChlorine ?: "—"} • pH ${rec.ph ?: "—"} • CYA ${rec.cyanuricAcid ?: "—"} • ${dateFmt.format(Date(rec.inspectedAtMillis))} (${rec.inspectorName})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (rec.findings.isNotEmpty()) {
                                            Text(
                                                text = rec.findings.joinToString(" • "),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = CompRed
                                            )
                                        }
                                    }
                                }
                            }
                            recentCommercialReports.forEach { rep ->
                                val eval = CommercialComplianceEngine.evaluateServiceReportAgainstPolicy(rep, policy)
                                val tint = if (eval.passed) CompGreen else CompAmber
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${rep.customerName} (Service Chem Log)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                            Text(
                                                text = "FC ${rep.freeChlorine} • pH ${rep.pH} • CYA ${rep.cyanuricAcid} • ${dateFmt.format(Date(rep.serviceTimestamp))}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = if (eval.passed) "OK" else "FLAG",
                                            color = tint,
                                            fontWeight = FontWeight.Black,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "ACTIONS" -> {
                if (correctiveActions.isEmpty()) {
                    Text(
                        text = "Zero open corrective actions. Any out-of-range chemical or safety inspection finding automatically opens a tracked corrective action here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    correctiveActions.forEach { action ->
                        var resNotes by remember(action.id) { mutableStateOf("") }
                        val sevColor = when {
                            action.resolved -> CompGreen
                            action.severity == CorrectiveActionSeverity.IMMEDIATE_CLOSURE -> CompRed
                            else -> CompAmber
                        }
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.2.dp, sevColor.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(action.customerName, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = if (action.resolved) "RESOLVED" else action.severity.label,
                                        color = sevColor,
                                        fontWeight = FontWeight.Black,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                Text(action.issueSummary, style = MaterialTheme.typography.bodySmall)
                                if (action.resolved) {
                                    Text(
                                        text = "Resolved by ${action.resolvedBy}: ${action.resolutionNotes}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CompGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                } else {
                                    OutlinedTextField(
                                        value = resNotes,
                                        onValueChange = { resNotes = it },
                                        label = { Text("Corrective action taken & retest reading") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        Button(
                                            onClick = { onResolveCorrectiveAction(action.id, resNotes) },
                                            colors = ButtonDefaults.buttonColors(containerColor = CompGreen),
                                            modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                                        ) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Mark Resolved", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        if (action.linkedWorkOrderId.isBlank()) {
                                            OutlinedButton(
                                                onClick = { onCreateWorkOrderForAction(action) },
                                                modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                                            ) {
                                                Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Dispatch WO", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "CERTS" -> {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Add CPO / Operator Certification", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = certHolder, onValueChange = { certHolder = it }, label = { Text("Operator Name") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = certLicense, onValueChange = { certLicense = it }, label = { Text("License / Cert #") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = certTitle, onValueChange = { certTitle = it }, label = { Text("Certification") }, singleLine = true, modifier = Modifier.weight(1.4f))
                            OutlinedTextField(value = certYearsValid, onValueChange = { certYearsValid = it }, label = { Text("Valid Yrs") }, singleLine = true, modifier = Modifier.weight(0.6f))
                        }
                        Button(
                            onClick = {
                                val yrs = (certYearsValid.toLongOrNull() ?: 5L).coerceIn(1L, 10L)
                                val now = System.currentTimeMillis()
                                onSaveCertification(
                                    OperatorCertification(
                                        holderName = certHolder.trim(),
                                        certificationTitle = certTitle.trim().ifBlank { "Certified Pool Operator (CPO)" },
                                        licenseNumber = certLicense.trim().ifBlank { "CPO-PENDING" },
                                        issuingBody = certAgency,
                                        issuedAtMillis = now,
                                        expiresAtMillis = now + yrs * 365L * 24L * 60L * 60L * 1000L
                                    )
                                )
                                certLicense = ""
                            },
                            enabled = certHolder.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("compliance_add_cert_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save Operator Certification", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                certifications.forEach { cert ->
                    val status = CommercialComplianceEngine.evaluateCertificationStatus(cert)
                    val color = when (status) {
                        CertExpirationStatus.VALID -> CompGreen
                        CertExpirationStatus.EXPIRING_SOON -> CompAmber
                        CertExpirationStatus.EXPIRED -> CompRed
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Badge, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${cert.holderName} — ${cert.certificationTitle}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "License #${cert.licenseNumber} • Expires ${dateFmt.format(Date(cert.expiresAtMillis))} (${status.label})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = color
                                )
                            }
                            if (hasAdminAccess) {
                                IconButton(onClick = { onDeleteCertification(cert.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete certification", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                // Configurable Inspection Standards
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Configurable Inspection Requirements", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                        OutlinedTextField(value = jurisdiction, onValueChange = { jurisdiction = it }, label = { Text("Jurisdiction / Code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = poolFcMin, onValueChange = { poolFcMin = it }, label = { Text("Min FC") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = poolFcMax, onValueChange = { poolFcMax = it }, label = { Text("Max FC") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = maxCya, onValueChange = { maxCya = it }, label = { Text("Max CYA") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = phMin, onValueChange = { phMin = it }, label = { Text("Min pH") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = phMax, onValueChange = { phMax = it }, label = { Text("Max pH") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        Button(
                            onClick = {
                                onUpdatePolicy(
                                    policy.copy(
                                        jurisdictionLabel = jurisdiction.trim().ifBlank { "Florida DOH FAC 64E-9" },
                                        poolFreeChlorineMin = poolFcMin.toDoubleOrNull() ?: policy.poolFreeChlorineMin,
                                        poolFreeChlorineMax = poolFcMax.toDoubleOrNull() ?: policy.poolFreeChlorineMax,
                                        phMin = phMin.toDoubleOrNull() ?: policy.phMin,
                                        phMax = phMax.toDoubleOrNull() ?: policy.phMax,
                                        maxCyanuricAcidPpm = maxCya.toDoubleOrNull() ?: policy.maxCyanuricAcidPpm
                                    )
                                )
                            },
                            enabled = hasAdminAccess,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(if (hasAdminAccess) "Save Regulatory Standards" else "Admin Access Required to Edit", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SafetyCheckRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (checked) MaterialTheme.colorScheme.onSurface else CompRed,
            fontWeight = if (checked) FontWeight.Normal else FontWeight.Bold
        )
    }
}
