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
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import com.example.data.model.Customer
import com.example.data.model.DigitalDocumentCategory
import com.example.data.model.DigitalDocumentRecord
import com.example.data.model.PoolEquipment
import com.example.data.model.ServiceReport
import com.example.util.EquipmentProfileEngine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DocGreen = Color(0xFF059669)
private val DocBlue = Color(0xFF0284C7)
private val DocAmber = Color(0xFFD97706)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocumentManagementTab(
    documents: List<DigitalDocumentRecord>,
    customers: List<Customer>,
    equipmentList: List<PoolEquipment>,
    recentReports: List<ServiceReport>,
    hasAdminAccess: Boolean,
    onCreateDocument: (DigitalDocumentRecord) -> Unit,
    onSignDocument: (String, String, String) -> Unit,
    onResetSignature: (String) -> Unit = {},
    onShareForCustomer: (DigitalDocumentRecord) -> Unit = {},
    onPrintDocument: (DigitalDocumentRecord) -> Unit,
    onPrintServiceReport: (ServiceReport) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableStateOf<DigitalDocumentCategory?>(null) }
    var signingDoc by remember { mutableStateOf<DigitalDocumentRecord?>(null) }
    var resetConfirmDoc by remember { mutableStateOf<DigitalDocumentRecord?>(null) }
    var viewingDoc by remember { mutableStateOf<DigitalDocumentRecord?>(null) }
    var showNewDocDialog by remember { mutableStateOf(false) }

    val visibleDocs = remember(documents, selectedCategory, hasAdminAccess) {
        documents.filter { doc ->
            val allowedByRole = hasAdminAccess || doc.category != DigitalDocumentCategory.EMPLOYEE_DOCUMENT || doc.id == "doc_emp_handbook"
            allowedByRole && (selectedCategory == null || doc.category == selectedCategory)
        }
    }
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy", Locale.US) }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("document_management_tab")
    ) {
        // Vault Header
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            border = BorderStroke(1.25.dp, DocBlue.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = DocBlue, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("Digital Document Vault", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                            Text(
                                text = "Agreements • E-Signatures • Warranties • OSHA SDS • Branded PDFs",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Button(
                        onClick = { showNewDocDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("docs_new_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Doc", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(ElevateTokens.ChipGap),
                    verticalArrangement = Arrangement.spacedBy(ElevateTokens.ChipRowGap)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                    DigitalDocumentCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.label, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                }
            }
        }

        // Document Vault Cards (Agreements, SDS, Employee Docs, Custom Warranties)
        if (selectedCategory != DigitalDocumentCategory.BRANDED_REPORT) {
            visibleDocs.forEach { doc ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, if (doc.isSigned) DocGreen.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth().testTag("doc_card_${doc.id}")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(doc.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                                Text(
                                    text = "${doc.category.label} • ${doc.relatedEntityName.ifBlank { "Company" }} • v${doc.version}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (doc.isSigned) {
                                Surface(shape = RoundedCornerShape(999.dp), color = DocGreen.copy(alpha = 0.14f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Icon(Icons.Default.Verified, contentDescription = null, tint = DocGreen, modifier = Modifier.size(13.dp))
                                        Text("Signed", color = DocGreen, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    }
                                }
                            } else if (doc.requiresSignature) {
                                val badgeLabel = when (doc.category) {
                                    DigitalDocumentCategory.SERVICE_AGREEMENT -> "Customer Signature"
                                    DigitalDocumentCategory.EMPLOYEE_DOCUMENT -> "Employee Signature"
                                    else -> "Needs Signature"
                                }
                                Surface(shape = RoundedCornerShape(999.dp), color = DocAmber.copy(alpha = 0.14f)) {
                                    Text(
                                        text = badgeLabel,
                                        color = DocAmber,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.5.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                        if (doc.summary.isNotBlank()) {
                            Text(doc.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (doc.requiresSignature && !doc.isSigned && doc.category == DigitalDocumentCategory.SERVICE_AGREEMENT) {
                            Text(
                                text = "For customer review & signature — send to the client, or hand this device to the customer in person.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (doc.isSigned) {
                            Text(
                                text = "Signed by ${doc.signedByName} on ${dateFmt.format(Date(doc.signedAtMillis))} • Digest ${doc.signatureDigest}",
                                style = MaterialTheme.typography.labelSmall,
                                color = DocGreen,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(ElevateTokens.ChipGap),
                            verticalArrangement = Arrangement.spacedBy(ElevateTokens.ChipRowGap),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = { viewingDoc = doc },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("Read", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                            if (doc.category == DigitalDocumentCategory.SERVICE_AGREEMENT && !doc.isSigned) {
                                Button(
                                    onClick = { onShareForCustomer(doc) },
                                    colors = ButtonDefaults.buttonColors(containerColor = DocBlue),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("doc_send_customer_btn_${doc.id}")
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Send to Customer", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            if (doc.requiresSignature && !doc.isSigned) {
                                val signBtnLabel = when (doc.category) {
                                    DigitalDocumentCategory.SERVICE_AGREEMENT -> "Customer Sign"
                                    DigitalDocumentCategory.EMPLOYEE_DOCUMENT -> "Employee Sign"
                                    else -> "Collect Signature"
                                }
                                OutlinedButton(
                                    onClick = { signingDoc = doc },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, DocGreen.copy(alpha = 0.65f)),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("doc_sign_btn_${doc.id}")
                                ) {
                                    Icon(Icons.Default.Draw, contentDescription = null, tint = DocGreen, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(signBtnLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = DocGreen)
                                }
                            }
                            if (doc.isSigned && hasAdminAccess) {
                                OutlinedButton(
                                    onClick = { resetConfirmDoc = doc },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("doc_reset_sig_btn_${doc.id}")
                                ) {
                                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Reset Signature", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            OutlinedButton(
                                onClick = { onPrintDocument(doc) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("PDF", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Live Equipment Warranties Feed (from Equipment Profiles)
        if (selectedCategory == null || selectedCategory == DigitalDocumentCategory.WARRANTY) {
            if (equipmentList.isNotEmpty()) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Equipment Warranties Registry (${equipmentList.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                        equipmentList.take(8).forEach { eq ->
                            val custName = customers.find { it.id == eq.customerId }?.name ?: "Pool Asset"
                            val warranty = EquipmentProfileEngine.evaluateWarrantyStatus(eq.warrantyExpirationMillis)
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
                                        Text("${EquipmentProfileEngine.formatDisplayTitle(eq)} ($custName)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                        Text(
                                            text = "S/N: ${eq.serialNumber.ifBlank { "Not recorded" }} • ${warranty.statusLabel}",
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
        }

        // Branded Customer Reports Quick PDF Export
        if (selectedCategory == null || selectedCategory == DigitalDocumentCategory.BRANDED_REPORT) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Branded Customer Service Reports (Save PDF)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                    if (recentReports.isEmpty()) {
                        Text("Completed service reports appear here for 1-tap branded PDF printing.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        recentReports.sortedByDescending { it.serviceTimestamp }.take(6).forEach { rep ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rep.customerName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        text = "${dateFmt.format(Date(rep.serviceTimestamp))} • Tech: ${rep.technicianName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onPrintServiceReport(rep) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Branded PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Read Document Dialog
    viewingDoc?.let { doc ->
        AlertDialog(
            onDismissRequest = { viewingDoc = null },
            title = { Text(doc.title, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${doc.category.label} • v${doc.version}", style = MaterialTheme.typography.labelSmall, color = DocBlue, fontWeight = FontWeight.Bold)
                    Text(doc.bodyContent.ifBlank { doc.summary }, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(onClick = { onPrintDocument(doc); viewingDoc = null }) {
                    Text("Print / Save PDF", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewingDoc = null }) { Text("Close") }
            }
        )
    }

    // Electronic Signature Dialog (In-Person Customer / Employee Handoff)
    signingDoc?.let { doc ->
        var signerName by remember(doc.id) { mutableStateOf("") }
        var strokes by remember(doc.id) { mutableStateOf("") }
        val isCustomerAgreement = doc.category == DigitalDocumentCategory.SERVICE_AGREEMENT
        val isEmployeeDoc = doc.category == DigitalDocumentCategory.EMPLOYEE_DOCUMENT
        val dialogTitle = when {
            isCustomerAgreement -> "In-Person Customer Signature"
            isEmployeeDoc -> "Employee Acknowledgment Signature"
            else -> "Collect Signature: ${doc.title}"
        }
        val handoffNote = when {
            isCustomerAgreement -> "Hand this device to the customer to review and sign. Office/admin staff should not sign service agreements on the customer's behalf."
            isEmployeeDoc -> "Hand this device to the employee to review and acknowledge."
            else -> "Ask the authorized signer to enter their full legal name and sign below."
        }
        val signerFieldLabel = when {
            isCustomerAgreement -> "Customer Full Legal Name"
            isEmployeeDoc -> "Employee Full Legal Name"
            else -> "Signer Full Legal Name"
        }
        AlertDialog(
            onDismissRequest = { signingDoc = null },
            title = { Text(dialogTitle, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = DocAmber.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = handoffNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = DocAmber,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Text(doc.title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Text(doc.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = signerName,
                        onValueChange = { signerName = it },
                        label = { Text(signerFieldLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("doc_signer_name_input")
                    )
                    DigitalSignaturePad(
                        signatureStrokeData = strokes,
                        onSignatureChanged = { strokes = it },
                        padHeightDp = 120
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSignDocument(doc.id, signerName, strokes)
                        signingDoc = null
                    },
                    enabled = signerName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = DocGreen),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("doc_confirm_sign_btn")
                ) { Text("Verify & Save Signature", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = { signingDoc = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Cancel") }
            }
        )
    }

    // Confirm Signature Reset Dialog (Undo test / erroneous signature)
    resetConfirmDoc?.let { doc ->
        AlertDialog(
            onDismissRequest = { resetConfirmDoc = null },
            title = { Text("Reset Signature?", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    text = "This clears the signature from \"${doc.title}\" (currently signed by ${doc.signedByName}) so you can send it to the customer to sign.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onResetSignature(doc.id)
                        resetConfirmDoc = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("doc_confirm_reset_sig_btn")
                ) { Text("Clear Signature", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = { resetConfirmDoc = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Keep") }
            }
        )
    }

    // Create New Document Dialog
    if (showNewDocDialog) {
        var newTitle by remember { mutableStateOf("") }
        var newCategory by remember { mutableStateOf(DigitalDocumentCategory.SERVICE_AGREEMENT) }
        var newEntity by remember { mutableStateOf(customers.firstOrNull()?.name.orEmpty()) }
        var newBody by remember { mutableStateOf("") }
        var needsSig by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showNewDocDialog = false },
            title = { Text("Add Digital Document", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(ElevateTokens.ChipGap),
                        verticalArrangement = Arrangement.spacedBy(ElevateTokens.ChipRowGap)
                    ) {
                        listOf(
                            DigitalDocumentCategory.SERVICE_AGREEMENT,
                            DigitalDocumentCategory.WARRANTY,
                            DigitalDocumentCategory.SAFETY_DATA_SHEET,
                            DigitalDocumentCategory.EMPLOYEE_DOCUMENT
                        ).forEach { cat ->
                            FilterChip(
                                selected = newCategory == cat,
                                onClick = {
                                    newCategory = cat
                                    needsSig = cat == DigitalDocumentCategory.SERVICE_AGREEMENT || cat == DigitalDocumentCategory.EMPLOYEE_DOCUMENT
                                },
                                label = { Text(cat.label, fontSize = 10.sp) }
                            )
                        }
                    }
                    OutlinedTextField(value = newTitle, onValueChange = { newTitle = it }, label = { Text("Document Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = newEntity, onValueChange = { newEntity = it }, label = { Text("Customer / Employee / Chemical") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = newBody, onValueChange = { newBody = it }, label = { Text("Agreement Terms / Document Body") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateDocument(
                            DigitalDocumentRecord(
                                title = newTitle.trim(),
                                category = newCategory,
                                relatedEntityName = newEntity.trim(),
                                summary = newBody.trim().take(140),
                                bodyContent = newBody.trim(),
                                requiresSignature = needsSig
                            )
                        )
                        showNewDocDialog = false
                    },
                    enabled = newTitle.isNotBlank() && newBody.isNotBlank()
                ) { Text("Save to Vault", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showNewDocDialog = false }) { Text("Cancel") }
            }
        )
    }
}
