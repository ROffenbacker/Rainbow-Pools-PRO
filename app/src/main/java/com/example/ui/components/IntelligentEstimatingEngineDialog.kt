package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ChemicalEntity
import com.example.data.model.CompanyBranding
import com.example.data.model.Customer
import com.example.data.model.EstimateApprovalStatus
import com.example.data.model.EstimateLineItem
import com.example.data.model.EstimatingSettings
import com.example.data.model.Invoice
import com.example.data.model.PartReservationStatus
import com.example.data.model.PoolEquipment
import com.example.data.model.RepairEstimateBreakdown
import com.example.data.model.RepairEstimateCalculation
import com.example.data.model.SupplierCatalogItem
import com.example.data.model.Technician
import com.example.data.model.WorkOrder
import com.example.util.EquipmentProfileEngine
import com.example.util.IntelligentEstimatingEngine
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.round

private val CalcDarkCard = Color(0xFF16191D)
private val CalcBorder = Color(0xFF2E343D)
private val CalcEmerald = Color(0xFF22C55E)
private val CalcMuted = Color(0xFF9CA3AF)

/**
 * End-to-End Intelligent Estimating Engine Dialog:
 * Connects Equipment Database -> Wholesale Supplier Pricing -> Live Inventory Stock & Reservations ->
 * Interactive Gross-Margin Calculator -> On-Site / Portal Digital Signatures -> Repair Dispatch -> Invoicing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IntelligentEstimatingEngineDialog(
    initialCustomer: Customer?,
    initialEquipment: PoolEquipment?,
    existingWorkOrder: WorkOrder?,
    allCustomers: List<Customer>,
    allEquipment: List<PoolEquipment>,
    inventory: List<ChemicalEntity>,
    technicians: List<Technician>,
    defaultTechnicianName: String,
    defaultBurdenedHourlyRate: Double,
    canSendEmailDirectly: Boolean,
    estimatingSettings: EstimatingSettings = EstimatingSettings(),
    branding: CompanyBranding = CompanyBranding(),
    invoices: List<Invoice> = emptyList(),
    onUpdateEstimatingSettings: ((EstimatingSettings) -> Unit)? = null,
    onAddCustomSupplierItem: ((SupplierCatalogItem) -> Unit)? = null,
    onRecordActuals: ((WorkOrder, Double, Double, Double, Double, Double, String) -> Unit)? = null,
    onConvertEstimateToWorkOrder: ((WorkOrder, String, String) -> Unit)? = null,
    onEmailBrandedProposal: ((WorkOrder) -> Unit)? = null,
    onDismiss: () -> Unit,
    onSaveEstimate: (
        customer: Customer,
        equipment: PoolEquipment?,
        category: String,
        priority: String,
        assignedInstaller: String,
        scheduledInstallDate: String,
        scopeNotes: String,
        breakdown: RepairEstimateBreakdown,
        reserveEquipmentNow: Boolean,
        sendEmailToCustomer: Boolean,
        createInvoiceMode: String
    ) -> Unit
) {
    val existingBreakdown = existingWorkOrder?.estimateBreakdown
    val currency = remember { NumberFormat.getCurrencyInstance(Locale.US) }

    // 1. Customer & Equipment Context
    var selectedCustomerId by remember {
        mutableStateOf(
            initialCustomer?.id
                ?: existingWorkOrder?.customerId?.takeIf { it.isNotBlank() }
                ?: allCustomers.firstOrNull()?.id.orEmpty()
        )
    }
    val selectedCustomer = remember(selectedCustomerId, allCustomers, initialCustomer) {
        allCustomers.firstOrNull { it.id == selectedCustomerId } ?: initialCustomer ?: allCustomers.firstOrNull()
    }
    val customerEquipment = remember(selectedCustomer?.id, allEquipment) {
        if (selectedCustomer == null) emptyList()
        else allEquipment.filter { it.customerId == selectedCustomer.id }
    }
    var selectedEquipmentId by remember(selectedCustomer?.id) {
        mutableStateOf(
            initialEquipment?.takeIf { it.customerId == selectedCustomer?.id }?.id
                ?: existingBreakdown?.equipmentId?.takeIf { id -> customerEquipment.any { it.id == id } }
                ?: existingWorkOrder?.equipmentId?.takeIf { id -> customerEquipment.any { it.id == id } }
                ?: customerEquipment.firstOrNull()?.id.orEmpty()
        )
    }
    val selectedEquipment = remember(selectedEquipmentId, customerEquipment, initialEquipment) {
        customerEquipment.firstOrNull { it.id == selectedEquipmentId }
            ?: initialEquipment?.takeIf { it.id == selectedEquipmentId }
    }

    var showCustomerMenu by remember { mutableStateOf(false) }

    // 2. Category, Priority, Installer, Schedule, Notes
    var category by remember {
        mutableStateOf(
            existingWorkOrder?.category?.takeIf { it.isNotBlank() }
                ?: selectedEquipment?.let { WorkOrder.suggestCategoryForEquipment(it.category) }
                ?: "Pump / Motor Repair"
        )
    }
    var priority by remember {
        mutableStateOf(existingWorkOrder?.priority?.takeIf { it.isNotBlank() } ?: "High")
    }
    var assignedInstaller by remember {
        mutableStateOf(
            existingBreakdown?.assignedInstaller?.takeIf { it.isNotBlank() }
                ?: existingWorkOrder?.assignedTechnician?.takeIf { it.isNotBlank() }
                ?: selectedCustomer?.assignedTechnician?.takeIf { it.isNotBlank() }
                ?: defaultTechnicianName.ifBlank { "Robert Offenbacker" }
        )
    }
    var scheduledDate by remember {
        mutableStateOf(
            existingBreakdown?.scheduledInstallDate?.takeIf { it.isNotBlank() }
                ?: existingWorkOrder?.scheduledDate.orEmpty()
        )
    }
    var scopeNotes by remember {
        mutableStateOf(
            existingWorkOrder?.notes?.lines()
                ?.filterNot {
                    val t = it.trim()
                    t.startsWith("[ESTIMATE SUMMARY:") ||
                        t.startsWith("[EQUIPMENT RESERVED:") ||
                        t.startsWith("[DIGITAL SIGNATURE:") ||
                        t.startsWith("[PORTAL APPROVED")
                }
                ?.joinToString("\n")
                ?.trim()
                .orEmpty()
        )
    }

    // 3. Supplier Catalog & Line Items (merged with tenant custom SKUs & wholesale price overrides)
    var lineItems by remember {
        mutableStateOf(existingBreakdown?.lineItems ?: emptyList())
    }
    var catalogSearch by remember { mutableStateOf("") }
    var supplierFilter by remember { mutableStateOf("ALL") } // ALL, IN_STOCK, SCP, HERITAGE, HORNER, CUSTOM
    var showSupplierPicker by remember { mutableStateOf(selectedEquipment != null && lineItems.isEmpty()) }
    var showAddCustomSkuForm by remember { mutableStateOf(false) }
    var customSkuName by remember { mutableStateOf("") }
    var customSkuCode by remember { mutableStateOf("") }
    var customSkuSupplier by remember { mutableStateOf("SCP Distributors") }
    var customSkuCostStr by remember { mutableStateOf("") }
    var customSkuHoursStr by remember { mutableStateOf("1.5") }

    val recommendations = remember(selectedEquipment, category, inventory, estimatingSettings.customSupplierItems) {
        IntelligentEstimatingEngine.recommendCatalogForEquipment(
            equipment = selectedEquipment,
            categoryHint = category,
            inventory = inventory,
            customSupplierItems = estimatingSettings.customSupplierItems
        )
    }
    val customSkuIds = remember(estimatingSettings.customSupplierItems) {
        estimatingSettings.customSupplierItems.map { it.id }.toSet()
    }
    val filteredRecs = remember(recommendations, catalogSearch, supplierFilter, customSkuIds) {
        val q = catalogSearch.trim()
        recommendations.filter { rec ->
            val supplierOk = when (supplierFilter) {
                "IN_STOCK" -> rec.isInStock
                "SCP" -> rec.catalogItem.supplierName.contains("SCP", ignoreCase = true)
                "HERITAGE" -> rec.catalogItem.supplierName.contains("Heritage", ignoreCase = true)
                "HORNER" -> rec.catalogItem.supplierName.contains("Horner", ignoreCase = true)
                "CUSTOM" -> rec.catalogItem.id in customSkuIds
                else -> true
            }
            val queryOk = q.isEmpty() ||
                rec.catalogItem.name.contains(q, ignoreCase = true) ||
                rec.catalogItem.sku.contains(q, ignoreCase = true) ||
                rec.catalogItem.manufacturer.contains(q, ignoreCase = true) ||
                rec.catalogItem.supplierName.contains(q, ignoreCase = true) ||
                rec.catalogItem.equipmentCategory.contains(q, ignoreCase = true)
            supplierOk && queryOk
        }.take(10)
    }

    // 4. Interactive Calculator Inputs (defaulting to configurable category margin or existing values)
    val initialHourly = existingBreakdown?.hourlyLaborCost
        ?: defaultBurdenedHourlyRate.takeIf { it in 20.0..150.0 }
        ?: IntelligentEstimatingEngine.DEFAULT_HOURLY_LABOR_COST
    var partsCost by remember {
        mutableDoubleStateOf(existingBreakdown?.equipmentAndPartsCost ?: IntelligentEstimatingEngine.DEFAULT_PARTS_COST)
    }
    var laborHours by remember {
        mutableDoubleStateOf(existingBreakdown?.installationLaborHours ?: IntelligentEstimatingEngine.DEFAULT_LABOR_HOURS)
    }
    var hourlyLaborCost by remember { mutableDoubleStateOf(initialHourly) }
    var additionalExpenses by remember {
        mutableDoubleStateOf(existingBreakdown?.additionalExpenses ?: IntelligentEstimatingEngine.DEFAULT_ADDITIONAL_EXPENSES)
    }
    var targetMarginPct by remember {
        mutableDoubleStateOf(
            existingBreakdown?.targetGrossMarginPercent
                ?: estimatingSettings.marginForCategory(category)
        )
    }

    val calc = remember(partsCost, laborHours, hourlyLaborCost, additionalExpenses, targetMarginPct) {
        IntelligentEstimatingEngine.calculateEstimate(
            equipmentAndPartsCost = partsCost,
            installationLaborHours = laborHours,
            hourlyLaborCost = hourlyLaborCost,
            additionalExpenses = additionalExpenses,
            targetGrossMarginPercent = targetMarginPct
        )
    }

    // 5. Branded Proposal Terms, Approval, Digital Signature, Reservation & Invoice Controls
    val initialEstId = remember { existingBreakdown?.estimateId ?: "est_${System.currentTimeMillis()}" }
    var proposalNumber by remember {
        mutableStateOf(
            existingBreakdown?.proposalNumber?.takeIf { it.isNotBlank() }
                ?: IntelligentEstimatingEngine.generateProposalNumber(initialEstId)
        )
    }
    var proposalValidUntilDate by remember {
        mutableStateOf(
            existingBreakdown?.proposalValidUntilDate?.takeIf { it.isNotBlank() }
                ?: IntelligentEstimatingEngine.defaultValidUntilDate(estimatingSettings.defaultProposalValidDays)
        )
    }
    var warrantyTerms by remember {
        mutableStateOf(
            existingBreakdown?.warrantyTerms?.takeIf { it.isNotBlank() }
                ?: estimatingSettings.defaultWarrantyTerms
        )
    }
    var depositPercent by remember {
        mutableIntStateOf(
            (existingBreakdown?.depositPercent ?: estimatingSettings.defaultDepositPercent).coerceIn(10, 100)
        )
    }
    var showProposalPreview by remember { mutableStateOf(false) }
    var showActualsDialog by remember { mutableStateOf(false) }

    var captureSignatureOnSite by remember { mutableStateOf(existingBreakdown?.hasDigitalSignature == true) }
    var signerName by remember(selectedCustomer?.id) {
        mutableStateOf(existingBreakdown?.signedByName?.takeIf { it.isNotBlank() } ?: selectedCustomer?.name.orEmpty())
    }
    var signatureStrokeData by remember { mutableStateOf(existingBreakdown?.signatureStrokeData.orEmpty()) }
    var customerAuthorizedTerms by remember { mutableStateOf(true) }

    var reserveEquipmentNow by remember {
        mutableStateOf(existingBreakdown?.equipmentReserved ?: true)
    }
    var warehouseLocation by remember {
        mutableStateOf(existingBreakdown?.reservedWarehouseLocation?.ifBlank { "Main Depot" } ?: "Main Depot")
    }
    var sendEmailToCustomer by remember { mutableStateOf(canSendEmailDirectly) }
    LaunchedEffect(canSendEmailDirectly) {
        if (canSendEmailDirectly) sendEmailToCustomer = true
    }
    var invoiceMode by remember { mutableStateOf("NONE") } // NONE, DEPOSIT, FULL

    val existingVariance = remember(existingWorkOrder, invoices) {
        existingWorkOrder?.let { IntelligentEstimatingEngine.calculateJobProfitabilityVariance(it, invoices) }
    }

    fun syncPartsCostFromLines(updated: List<EstimateLineItem>) {
        lineItems = updated
        if (updated.isNotEmpty()) {
            partsCost = IntelligentEstimatingEngine.roundCents(updated.sumOf { it.lineCost })
        }
    }

    fun buildCurrentBreakdown(nowMillis: Long): RepairEstimateBreakdown {
        val approvalStatus = when {
            captureSignatureOnSite && scheduledDate.isNotBlank() -> EstimateApprovalStatus.SCHEDULED
            captureSignatureOnSite -> EstimateApprovalStatus.APPROVED
            sendEmailToCustomer -> EstimateApprovalStatus.SENT_TO_CUSTOMER
            else -> existingBreakdown?.approvalStatus ?: EstimateApprovalStatus.DRAFT
        }
        val effectiveSigner = if (captureSignatureOnSite) signerName.trim() else existingBreakdown?.signedByName.orEmpty()
        val effectiveSignedAt = if (captureSignatureOnSite) nowMillis else existingBreakdown?.signedAtMillis
        val effectiveDigest = if (effectiveSigner.isNotBlank()) {
            IntelligentEstimatingEngine.computeSignatureDigest(
                workOrderId = existingWorkOrder?.id ?: initialEstId,
                customerId = selectedCustomer?.id.orEmpty(),
                signerName = effectiveSigner,
                signedAtMillis = effectiveSignedAt ?: nowMillis
            )
        } else {
            existingBreakdown?.signatureVerificationDigest.orEmpty()
        }
        return RepairEstimateBreakdown(
            estimateId = initialEstId,
            equipmentId = selectedEquipment?.id.orEmpty(),
            equipmentSummary = selectedEquipment?.let { EquipmentProfileEngine.formatDisplayTitle(it) }.orEmpty(),
            supplierName = lineItems.firstOrNull()?.supplierName ?: "SCP Distributors",
            lineItems = lineItems,
            equipmentAndPartsCost = calc.equipmentAndPartsCost,
            installationLaborHours = calc.installationLaborHours,
            hourlyLaborCost = calc.hourlyLaborCost,
            additionalExpenses = calc.additionalExpenses,
            targetGrossMarginPercent = calc.targetGrossMarginPercent,
            totalJobCost = calc.totalJobCost,
            suggestedSellingPrice = calc.suggestedSellingPrice,
            estimatedGrossProfit = calc.estimatedGrossProfit,
            achievedGrossMarginPercent = calc.achievedGrossMarginPercent,
            approvalStatus = approvalStatus,
            signedByName = effectiveSigner,
            signedAtMillis = effectiveSignedAt,
            signatureStrokeData = if (captureSignatureOnSite) signatureStrokeData else existingBreakdown?.signatureStrokeData.orEmpty(),
            signatureVerificationDigest = effectiveDigest,
            approvalChannel = if (captureSignatureOnSite) "ON_SITE_SIGNATURE" else existingBreakdown?.approvalChannel.orEmpty(),
            proposalNumber = proposalNumber.trim().ifBlank { IntelligentEstimatingEngine.generateProposalNumber(initialEstId, nowMillis) },
            proposalValidUntilDate = proposalValidUntilDate.trim().ifBlank { IntelligentEstimatingEngine.defaultValidUntilDate(estimatingSettings.defaultProposalValidDays, nowMillis) },
            warrantyTerms = warrantyTerms.trim().ifBlank { estimatingSettings.defaultWarrantyTerms },
            equipmentReserved = existingBreakdown?.equipmentReserved ?: false,
            reservedAtMillis = existingBreakdown?.reservedAtMillis,
            reservationReference = existingBreakdown?.reservationReference.orEmpty(),
            reservedWarehouseLocation = warehouseLocation.trim().ifBlank { "Main Depot" },
            scheduledInstallDate = scheduledDate.trim(),
            assignedInstaller = assignedInstaller.trim(),
            convertedToWorkOrderAtMillis = existingBreakdown?.convertedToWorkOrderAtMillis,
            linkedInvoiceId = existingBreakdown?.linkedInvoiceId.orEmpty(),
            depositInvoiceId = existingBreakdown?.depositInvoiceId.orEmpty(),
            depositPercent = depositPercent,
            actualPartsCost = existingBreakdown?.actualPartsCost,
            actualLaborHours = existingBreakdown?.actualLaborHours,
            actualHourlyLaborCost = existingBreakdown?.actualHourlyLaborCost,
            actualAdditionalExpenses = existingBreakdown?.actualAdditionalExpenses,
            actualBilledRevenue = existingBreakdown?.actualBilledRevenue,
            actualRecordedAtMillis = existingBreakdown?.actualRecordedAtMillis,
            actualCostNotes = existingBreakdown?.actualCostNotes.orEmpty(),
            createdAtMillis = existingBreakdown?.createdAtMillis ?: nowMillis,
            updatedAtMillis = nowMillis
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                shadowElevation = 14.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .heightIn(max = 780.dp)
                    .testTag("intelligent_estimator_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    // Header Banner
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF0A1F44), Color(0xFF0E4A7B), Color(0xFF0284C7))
                                )
                            )
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.16f),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Calculate,
                                            contentDescription = "Intelligent estimating engine",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = "Intelligent Estimating Engine",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Equipment • Supplier Pricing • Margin • Signature • Dispatch",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFBAE6FD),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("estimator_close_btn")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close estimator", tint = Color.White)
                            }
                        }
                    }

                    // Scrollable Body
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // SECTION 1: CUSTOMER & EQUIPMENT ASSET LINK
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = "1. Customer & Equipment",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Box {
                                        TextButton(
                                            onClick = { showCustomerMenu = true },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("estimator_customer_picker_btn")
                                        ) {
                                            Text(
                                                text = selectedCustomer?.name ?: "Select Customer",
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = showCustomerMenu,
                                            onDismissRequest = { showCustomerMenu = false }
                                        ) {
                                            allCustomers.forEach { cust ->
                                                DropdownMenuItem(
                                                    text = { Text("${cust.name} (${cust.serviceDayOfWeek})") },
                                                    onClick = {
                                                        selectedCustomerId = cust.id
                                                        signerName = cust.name
                                                        showCustomerMenu = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                if (customerEquipment.isNotEmpty()) {
                                    Text(
                                        text = "Linked Pool Pad Equipment:",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        customerEquipment.forEach { eq ->
                                            val title = EquipmentProfileEngine.formatDisplayTitle(eq)
                                            FilterChip(
                                                selected = selectedEquipmentId == eq.id,
                                                onClick = {
                                                    selectedEquipmentId = eq.id
                                                    category = WorkOrder.suggestCategoryForEquipment(eq.category)
                                                },
                                                label = { Text(title, fontSize = 11.sp, maxLines = 1) },
                                                leadingIcon = {
                                                    Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(14.dp))
                                                },
                                                modifier = Modifier.testTag("estimator_equip_chip_${eq.id}")
                                            )
                                        }
                                    }
                                }

                                // Repair Category Quick Row
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    WorkOrder.REPAIR_CATEGORIES.forEach { cat ->
                                        FilterChip(
                                            selected = category == cat,
                                            onClick = { category = cat },
                                            label = { Text(cat, fontSize = 11.sp, maxLines = 1) }
                                        )
                                    }
                                }
                            }
                        }

                        // SECTION 2: SUPPLIER PRICING & INVENTORY CATALOG
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Default.Inventory2, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = "2. Supplier Parts (${lineItems.size})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = { showSupplierPicker = !showSupplierPicker },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("estimator_toggle_catalog_btn")
                                    ) {
                                        Icon(
                                            imageVector = if (showSupplierPicker) Icons.Default.Close else Icons.Default.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (showSupplierPicker) "Hide" else "Add Parts",
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }

                                // Selected Line Items
                                if (lineItems.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        lineItems.forEachIndexed { idx, item ->
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.surface,
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = item.title,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "${item.supplierName} • ${item.sku.ifBlank { "Part" }} • ${currency.format(item.unitCost)} ea",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        IconButton(
                                                            onClick = {
                                                                val nextQty = (item.quantity - 1).coerceAtLeast(1)
                                                                val updated = lineItems.toMutableList()
                                                                updated[idx] = item.copy(quantity = nextQty)
                                                                syncPartsCostFromLines(updated)
                                                            },
                                                            modifier = Modifier.size(34.dp)
                                                        ) {
                                                            Icon(Icons.Default.Remove, contentDescription = "Decrease qty", modifier = Modifier.size(16.dp))
                                                        }
                                                        Text(
                                                            text = "${item.quantity}",
                                                            fontWeight = FontWeight.ExtraBold,
                                                            fontSize = 13.sp
                                                        )
                                                        IconButton(
                                                            onClick = {
                                                                val updated = lineItems.toMutableList()
                                                                updated[idx] = item.copy(quantity = item.quantity + 1)
                                                                syncPartsCostFromLines(updated)
                                                            },
                                                            modifier = Modifier.size(34.dp)
                                                        ) {
                                                            Icon(Icons.Default.Add, contentDescription = "Increase qty", modifier = Modifier.size(16.dp))
                                                        }
                                                        IconButton(
                                                            onClick = {
                                                                val updated = lineItems.filterIndexed { i, _ -> i != idx }
                                                                syncPartsCostFromLines(updated)
                                                            },
                                                            modifier = Modifier.size(34.dp)
                                                        ) {
                                                            Icon(
                                                                Icons.Default.Delete,
                                                                contentDescription = "Remove item",
                                                                tint = MaterialTheme.colorScheme.error,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Expandable Wholesale Supplier Catalog Picker
                                if (showSupplierPicker) {
                                    OutlinedTextField(
                                        value = catalogSearch,
                                        onValueChange = { catalogSearch = it },
                                        placeholder = {
                                            Text(
                                                text = "Search pump, motor, Pentair, SKU…",
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("estimator_catalog_search")
                                    )
                                    // Supplier & Stock Filter Pills
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf(
                                            "ALL" to "All",
                                            "IN_STOCK" to "In Stock",
                                            "SCP" to "SCP",
                                            "HERITAGE" to "Heritage",
                                            "HORNER" to "HornerXpress",
                                            "CUSTOM" to "Custom (${estimatingSettings.customSupplierItems.size})"
                                        ).forEach { (key, label) ->
                                            FilterChip(
                                                selected = supplierFilter == key,
                                                onClick = { supplierFilter = key },
                                                label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                                modifier = Modifier.testTag("estimator_supplier_filter_${key.lowercase(Locale.US)}")
                                            )
                                        }
                                    }

                                    // Inline Custom Supplier SKU / Wholesale Override Entry
                                    if (onAddCustomSupplierItem != null) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            TextButton(
                                                onClick = { showAddCustomSkuForm = !showAddCustomSkuForm },
                                                modifier = Modifier.testTag("estimator_toggle_custom_sku_btn")
                                            ) {
                                                Icon(
                                                    imageVector = if (showAddCustomSkuForm) Icons.Default.Close else Icons.Default.Add,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    if (showAddCustomSkuForm) "Hide Custom SKU" else "Add Custom Supplier SKU",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        if (showAddCustomSkuForm) {
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.surface,
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Text(
                                                        "Add Custom Wholesale SKU or Price Override",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.ExtraBold
                                                    )
                                                    OutlinedTextField(
                                                        value = customSkuName,
                                                        onValueChange = { customSkuName = it },
                                                        label = { Text("Part / Equipment Name") },
                                                        singleLine = true,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .testTag("estimator_custom_sku_name")
                                                    )
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        OutlinedTextField(
                                                            value = customSkuCode,
                                                            onValueChange = { customSkuCode = it },
                                                            label = { Text("SKU #") },
                                                            singleLine = true,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        OutlinedTextField(
                                                            value = customSkuSupplier,
                                                            onValueChange = { customSkuSupplier = it },
                                                            label = { Text("Supplier") },
                                                            singleLine = true,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        OutlinedTextField(
                                                            value = customSkuCostStr,
                                                            onValueChange = { customSkuCostStr = it },
                                                            label = { Text("Wholesale ($)") },
                                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                            singleLine = true,
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .testTag("estimator_custom_sku_cost")
                                                        )
                                                        OutlinedTextField(
                                                            value = customSkuHoursStr,
                                                            onValueChange = { customSkuHoursStr = it },
                                                            label = { Text("Est. Labor (h)") },
                                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                            singleLine = true,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                    Button(
                                                        onClick = {
                                                            val parsedCost = customSkuCostStr.toDoubleOrNull() ?: 0.0
                                                            val parsedHours = (customSkuHoursStr.toDoubleOrNull() ?: 1.5).coerceIn(0.5, 12.0)
                                                            if (customSkuName.isNotBlank() && parsedCost > 0.0) {
                                                                val now = System.currentTimeMillis()
                                                                val newSku = SupplierCatalogItem(
                                                                    id = "custom_sku_$now",
                                                                    sku = customSkuCode.trim().ifBlank { "CUST-${now % 10000}" },
                                                                    name = customSkuName.trim(),
                                                                    equipmentCategory = selectedEquipment?.category ?: "Pump",
                                                                    manufacturer = "Custom",
                                                                    supplierName = customSkuSupplier.trim().ifBlank { "SCP Distributors" },
                                                                    wholesaleCost = IntelligentEstimatingEngine.roundCents(parsedCost),
                                                                    typicalLaborHours = parsedHours,
                                                                    leadTimeDays = 1
                                                                )
                                                                onAddCustomSupplierItem(newSku)
                                                                val newLine = EstimateLineItem(
                                                                    id = "line_$now",
                                                                    title = newSku.name,
                                                                    sku = newSku.sku,
                                                                    supplierName = newSku.supplierName,
                                                                    quantity = 1,
                                                                    unitCost = newSku.wholesaleCost,
                                                                    reservationStatus = PartReservationStatus.NOT_RESERVED
                                                                )
                                                                syncPartsCostFromLines(lineItems + newLine)
                                                                customSkuName = ""
                                                                customSkuCode = ""
                                                                customSkuCostStr = ""
                                                                showAddCustomSkuForm = false
                                                            }
                                                        },
                                                        enabled = customSkuName.isNotBlank() && (customSkuCostStr.toDoubleOrNull() ?: 0.0) > 0.0,
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .heightIn(min = 48.dp)
                                                            .testTag("estimator_save_custom_sku_btn")
                                                    ) {
                                                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text("Save Supplier SKU & Add to Estimate", fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        filteredRecs.forEach { rec ->
                                            val catItem = rec.catalogItem
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.surface,
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (rec.isInStock) Color(0xFF10B981).copy(alpha = 0.5f)
                                                    else MaterialTheme.colorScheme.outlineVariant
                                                ),
                                                modifier = Modifier.fillMaxWidth()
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
                                                            text = catItem.name,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Row(
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Text(
                                                                text = "${currency.format(catItem.wholesaleCost)} • ${catItem.typicalLaborHours}h • ${catItem.supplierName}",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.primary,
                                                                fontWeight = FontWeight.SemiBold
                                                            )
                                                        }
                                                        Text(
                                                            text = if (rec.isInStock) {
                                                                "✓ In Stock (${rec.inStockQuantity.toInt()} @ ${rec.stockLocation}) • ${rec.matchReason}"
                                                            } else {
                                                                "Lead time: ${if (catItem.leadTimeDays == 0) "Same-day pickup" else "${catItem.leadTimeDays}d"} • ${rec.matchReason}"
                                                            },
                                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                            color = if (rec.isInStock) Color(0xFF059669) else MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    OutlinedButton(
                                                        onClick = {
                                                            val newItem = IntelligentEstimatingEngine.toLineItem(rec, quantity = 1)
                                                            syncPartsCostFromLines(lineItems + newItem)
                                                            if (lineItems.size == 1) {
                                                                laborHours = catItem.typicalLaborHours
                                                            }
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier
                                                            .heightIn(min = 40.dp)
                                                            .testTag("estimator_add_item_${catItem.id}")
                                                    ) {
                                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                                        Spacer(modifier = Modifier.width(3.dp))
                                                        Text("Add", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // CONFIGURABLE MARGIN TARGETS BAR
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Configurable Margin Targets",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = "Default for $category: ${estimatingSettings.marginForCategory(category).toInt()}% GM",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (onUpdateEstimatingSettings != null) {
                                        OutlinedButton(
                                            onClick = {
                                                val updatedCategories = estimatingSettings.categoryTargetMargins.toMutableMap()
                                                updatedCategories[category] = targetMarginPct
                                                onUpdateEstimatingSettings(
                                                    estimatingSettings.copy(
                                                        defaultTargetGrossMarginPercent = targetMarginPct,
                                                        categoryTargetMargins = updatedCategories,
                                                        defaultDepositPercent = depositPercent,
                                                        defaultWarrantyTerms = warrantyTerms.trim().ifBlank { estimatingSettings.defaultWarrantyTerms }
                                                    )
                                                )
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .heightIn(min = 40.dp)
                                                .testTag("estimator_save_margin_default_btn")
                                        ) {
                                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Save Default", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        "Commercial 30%" to 30.0,
                                        "Standard 35%" to 35.0,
                                        "Target 40%" to 40.0,
                                        "Premium 45%" to 45.0,
                                        "Emergency 50%" to 50.0
                                    ).forEach { (label, pct) ->
                                        FilterChip(
                                            selected = kotlin.math.abs(targetMarginPct - pct) < 0.5,
                                            onClick = { targetMarginPct = pct },
                                            label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                            modifier = Modifier.testTag("estimator_margin_preset_${pct.toInt()}")
                                        )
                                    }
                                }
                            }
                        }

                        // SECTION 3: INTERACTIVE REPAIR ESTIMATE CALCULATOR (Dark Precision Studio Card)
                        RepairEstimateCalculatorCard(
                            partsCost = partsCost,
                            onPartsCostChange = { partsCost = it },
                            laborHours = laborHours,
                            onLaborHoursChange = { laborHours = it },
                            hourlyLaborCost = hourlyLaborCost,
                            onHourlyLaborCostChange = { hourlyLaborCost = it },
                            additionalExpenses = additionalExpenses,
                            onAdditionalExpensesChange = { additionalExpenses = it },
                            targetMarginPct = targetMarginPct,
                            onTargetMarginPctChange = { targetMarginPct = it },
                            calculation = calc
                        )

                        // SECTION 4: SCOPE NOTES & EQUIPMENT RESERVATION + DISPATCH SCHEDULE
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    Text("3. Reserve Equipment & Schedule Install", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                                }

                                OutlinedTextField(
                                    value = scopeNotes,
                                    onValueChange = { scopeNotes = it },
                                    label = { Text("Diagnostic Findings & Installation Scope") },
                                    placeholder = { Text("e.g., Failing pump bearings & leaking shaft seal; replace motor/pump and pressure test.") },
                                    minLines = 2,
                                    maxLines = 4,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("estimator_scope_notes_input")
                                )

                                // Reserve Equipment Toggle
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (reserveEquipmentNow) Color(0xFF059669).copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (reserveEquipmentNow) Color(0xFF10B981).copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (existingBreakdown?.equipmentReserved == true) {
                                                    "Equipment Reserved (${existingBreakdown.reservationReference})"
                                                } else {
                                                    "Reserve Required Equipment & Parts"
                                                },
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "Holds warehouse/truck inventory or logs supplier order upon save",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = reserveEquipmentNow,
                                            onCheckedChange = { reserveEquipmentNow = it },
                                            modifier = Modifier.testTag("estimator_reserve_switch")
                                        )
                                    }
                                }

                                // Quick Schedule Date Chips
                                val quickDates = remember {
                                    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                                    val cal = Calendar.getInstance()
                                    cal.add(Calendar.DAY_OF_YEAR, 1)
                                    val tomorrow = fmt.format(cal.time)
                                    cal.add(Calendar.DAY_OF_YEAR, 1)
                                    val plus2 = fmt.format(cal.time)
                                    cal.add(Calendar.DAY_OF_YEAR, 3)
                                    val plus5 = fmt.format(cal.time)
                                    listOf("Tomorrow" to tomorrow, "+2 Days" to plus2, "+5 Days" to plus5)
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    quickDates.forEach { (label, iso) ->
                                        FilterChip(
                                            selected = scheduledDate == iso,
                                            onClick = { scheduledDate = if (scheduledDate == iso) "" else iso },
                                            label = { Text("$label ($iso)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = scheduledDate,
                                        onValueChange = { scheduledDate = it },
                                        label = { Text("Install Date (YYYY-MM-DD)") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("estimator_schedule_date_input")
                                    )
                                    OutlinedTextField(
                                        value = warehouseLocation,
                                        onValueChange = { warehouseLocation = it },
                                        label = { Text("Depot / Truck") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(0.9f)
                                    )
                                }

                                // Installer & Priority Selection
                                val techNames = remember(technicians, assignedInstaller) {
                                    (technicians.filter { it.isActive }.map { it.name } + assignedInstaller)
                                        .filter { it.isNotBlank() }
                                        .distinct()
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    techNames.forEach { tech ->
                                        FilterChip(
                                            selected = assignedInstaller == tech,
                                            onClick = { assignedInstaller = tech },
                                            label = { Text(tech.substringBefore(' '), fontSize = 11.sp) }
                                        )
                                    }
                                    WorkOrder.PRIORITIES.forEach { p ->
                                        FilterChip(
                                            selected = priority == p,
                                            onClick = { priority = p },
                                            label = { Text(p, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                        )
                                    }
                                }
                            }
                        }

                        // SECTION 5: DIGITAL CUSTOMER SIGNATURE & INVOICING
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                        Icon(Icons.Default.Verified, contentDescription = null, tint = Color(0xFF059669), modifier = Modifier.size(18.dp))
                                        Text("4. Customer Approval & Invoicing", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = !captureSignatureOnSite,
                                        onClick = { captureSignatureOnSite = false },
                                        label = { Text("Send to Portal / Email", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                                        modifier = Modifier.testTag("estimator_mode_portal_chip")
                                    )
                                    FilterChip(
                                        selected = captureSignatureOnSite,
                                        onClick = { captureSignatureOnSite = true },
                                        label = { Text("Sign On-Site Now", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                                        modifier = Modifier.testTag("estimator_mode_onsite_chip")
                                    )
                                }

                                if (captureSignatureOnSite) {
                                    OutlinedTextField(
                                        value = signerName,
                                        onValueChange = { signerName = it },
                                        label = { Text("Customer Full Name (Signer)") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("estimator_signer_name_input")
                                    )
                                    DigitalSignaturePad(
                                        signatureStrokeData = signatureStrokeData,
                                        onSignatureChanged = { signatureStrokeData = it }
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(
                                            checked = customerAuthorizedTerms,
                                            onCheckedChange = { customerAuthorizedTerms = it }
                                        )
                                        Text(
                                            text = "Customer authorizes ${currency.format(calc.suggestedSellingPrice)} estimate & equipment order.",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }

                                // Proposal Metadata & Branded Proposal Preview
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = proposalNumber,
                                        onValueChange = { proposalNumber = it },
                                        label = { Text("Proposal #") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = proposalValidUntilDate,
                                        onValueChange = { proposalValidUntilDate = it },
                                        label = { Text("Valid Until") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                OutlinedTextField(
                                    value = warrantyTerms,
                                    onValueChange = { warrantyTerms = it },
                                    label = { Text("Proposal Warranty Terms") },
                                    minLines = 1,
                                    maxLines = 2,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedButton(
                                    onClick = { showProposalPreview = true },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("estimator_preview_proposal_btn")
                                ) {
                                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Preview Branded Customer Proposal & Export HTML", fontWeight = FontWeight.Bold)
                                }

                                // Email & Invoice Triggers
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Email, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = "Email branded proposal to customer",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Switch(
                                        checked = sendEmailToCustomer,
                                        onCheckedChange = { sendEmailToCustomer = it },
                                        modifier = Modifier.testTag("estimator_email_switch")
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.Receipt, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                    Text("Deposit % & Linked Invoice:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    listOf(25, 50, 75, 100).forEach { pct ->
                                        FilterChip(
                                            selected = depositPercent == pct,
                                            onClick = { depositPercent = pct },
                                            label = { Text("$pct% Dep", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                        )
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        "NONE" to "Invoice After Install",
                                        "DEPOSIT" to "$depositPercent% Equipment Deposit (${currency.format(IntelligentEstimatingEngine.roundCents(calc.suggestedSellingPrice * (depositPercent / 100.0)))})",
                                        "FULL" to "Full Invoice Now"
                                    ).forEach { (key, label) ->
                                        FilterChip(
                                            selected = invoiceMode == key,
                                            onClick = { invoiceMode = key },
                                            label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                            modifier = Modifier.testTag("estimator_invoice_mode_${key.lowercase(Locale.US)}")
                                        )
                                    }
                                }
                            }
                        }

                        // SECTION 6: WORK ORDER CONVERSION & ACTUAL VS. ESTIMATED PROFITABILITY (for saved estimates)
                        if (existingWorkOrder != null) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Default.Analytics, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(18.dp))
                                        Text("5. Work Order Conversion & Realized Profitability", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                                    }

                                    if (onConvertEstimateToWorkOrder != null &&
                                        existingBreakdown?.isConvertedToWorkOrder != true &&
                                        existingWorkOrder.status !in listOf("COMPLETED", "BILLED", "ARCHIVED")
                                    ) {
                                        Button(
                                            onClick = {
                                                onConvertEstimateToWorkOrder(existingWorkOrder, scheduledDate, assignedInstaller)
                                                onDismiss()
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("estimator_convert_to_wo_btn")
                                        ) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Convert Estimate to Scheduled Work Order", fontWeight = FontWeight.ExtraBold)
                                        }
                                    } else if (existingBreakdown?.isConvertedToWorkOrder == true) {
                                        Text(
                                            text = "✓ Converted to Scheduled Work Order (${existingWorkOrder.status})",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF059669)
                                        )
                                    }

                                    if (existingVariance != null) {
                                        Text(
                                            text = if (existingVariance.hasRecordedActuals) {
                                                "Realized GM: ${existingVariance.actualGrossMarginPercent}% vs Est ${existingVariance.estimatedGrossMarginPercent}% (${if (existingVariance.marginVariancePoints >= 0) "+" else ""}${existingVariance.marginVariancePoints}pp) • ${existingVariance.status.label}"
                                            } else {
                                                "Estimated Profit: ${currency.format(existingVariance.estimatedGrossProfit)} (${existingVariance.estimatedGrossMarginPercent}% GM) • No realized costs logged yet"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    if (onRecordActuals != null) {
                                        OutlinedButton(
                                            onClick = { showActualsDialog = true },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("estimator_log_actuals_btn")
                                        ) {
                                            Icon(Icons.Default.Analytics, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                if (existingBreakdown?.hasRecordedActuals == true) "Update Actual Job Costs & Variance" else "Log Actual Job Costs vs. Estimate",
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Sticky Footer Action Bar
                    HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Cancel", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                        val canSubmit = selectedCustomer != null &&
                            (!captureSignatureOnSite || (signerName.isNotBlank() && customerAuthorizedTerms))
                        Button(
                            onClick = {
                                val cust = selectedCustomer ?: return@Button
                                val now = System.currentTimeMillis()
                                val breakdown = buildCurrentBreakdown(now)
                                onSaveEstimate(
                                    cust,
                                    selectedEquipment,
                                    category,
                                    priority,
                                    assignedInstaller,
                                    scheduledDate,
                                    scopeNotes,
                                    breakdown,
                                    reserveEquipmentNow,
                                    sendEmailToCustomer,
                                    invoiceMode
                                )
                            },
                            enabled = canSubmit,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (captureSignatureOnSite) Color(0xFF059669) else MaterialTheme.colorScheme.primary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("estimator_submit_btn")
                        ) {
                            Icon(
                                imageVector = if (captureSignatureOnSite) Icons.Default.CheckCircle else Icons.Default.Calculate,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when {
                                    captureSignatureOnSite && scheduledDate.isNotBlank() ->
                                        "Approve & Schedule (${currency.format(calc.suggestedSellingPrice)})"
                                    captureSignatureOnSite ->
                                        "Approve (${currency.format(calc.suggestedSellingPrice)})"
                                    else ->
                                        "Save & Send (${currency.format(calc.suggestedSellingPrice)})"
                                },
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    if (showProposalPreview && selectedCustomer != null) {
        val now = System.currentTimeMillis()
        val previewBreakdown = buildCurrentBreakdown(now)
        val previewWo = (existingWorkOrder ?: WorkOrder(
            id = "wo_preview_$now",
            customerId = selectedCustomer.id,
            customerName = selectedCustomer.name,
            category = category,
            priority = priority,
            status = "OPEN",
            assignedTechnician = assignedInstaller,
            scheduledDate = scheduledDate,
            estimate = calc.suggestedSellingPrice,
            notes = scopeNotes,
            equipmentId = selectedEquipment?.id.orEmpty(),
            equipmentSummary = selectedEquipment?.let { EquipmentProfileEngine.formatDisplayTitle(it) }.orEmpty()
        )).copy(
            category = category,
            estimate = calc.suggestedSellingPrice,
            notes = scopeNotes,
            scheduledDate = scheduledDate,
            assignedTechnician = assignedInstaller,
            estimateBreakdown = previewBreakdown
        )
        BrandedProposalPreviewDialog(
            workOrder = previewWo,
            breakdown = previewBreakdown,
            branding = branding,
            customerAddress = selectedCustomer.address,
            canSendEmailDirectly = canSendEmailDirectly,
            onDismiss = { showProposalPreview = false },
            onEmailProposal = if (existingWorkOrder != null && onEmailBrandedProposal != null) {
                { onEmailBrandedProposal(existingWorkOrder.copy(estimateBreakdown = previewBreakdown)) }
            } else null
        )
    }

    if (showActualsDialog && existingWorkOrder != null && onRecordActuals != null) {
        JobActualProfitabilityDialog(
            workOrder = existingWorkOrder,
            invoices = invoices,
            onDismiss = { showActualsDialog = false },
            onSaveActuals = { actParts, actHours, actHourly, actExpenses, actRevenue, actNotes ->
                onRecordActuals(existingWorkOrder, actParts, actHours, actHourly, actExpenses, actRevenue, actNotes)
                showActualsDialog = false
            }
        )
    }
}

/**
 * Interactive Repair Estimate Calculator Card modeled directly after the user's precision
 * dark-slate margin calculator layout with live sliders, exact gross-margin math, and
 * 4-KPI cost/price/profit/margin readout.
 */
@Composable
fun RepairEstimateCalculatorCard(
    partsCost: Double,
    onPartsCostChange: (Double) -> Unit,
    laborHours: Double,
    onLaborHoursChange: (Double) -> Unit,
    hourlyLaborCost: Double,
    onHourlyLaborCostChange: (Double) -> Unit,
    additionalExpenses: Double,
    onAdditionalExpensesChange: (Double) -> Unit,
    targetMarginPct: Double,
    onTargetMarginPctChange: (Double) -> Unit,
    calculation: RepairEstimateCalculation,
    modifier: Modifier = Modifier
) {
    val currency = remember { NumberFormat.getCurrencyInstance(Locale.US) }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CalcDarkCard),
        border = BorderStroke(1.2.dp, CalcBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("repair_estimate_calculator_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Repair estimate calculator",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Text(
                    text = "Live supplier cost, burdened labor & gross-margin pricing",
                    style = MaterialTheme.typography.bodySmall,
                    color = CalcMuted
                )
            }

            // 1. Equipment and parts cost
            CalculatorSliderRow(
                label = "Equipment and parts cost",
                valueText = "$${String.format(Locale.US, "%,.0f", partsCost)}",
                value = partsCost.toFloat().coerceIn(0f, 5000f),
                valueRange = 0f..5000f,
                onValueChange = { onPartsCostChange((round(it / 10.0) * 10.0).coerceAtLeast(0.0)) },
                sliderTag = "calc_slider_parts_cost"
            )

            // 2. Installation labor
            CalculatorSliderRow(
                label = "Installation labor",
                valueText = "${String.format(Locale.US, "%.1f", laborHours)} hours",
                value = laborHours.toFloat().coerceIn(0.5f, 12f),
                valueRange = 0.5f..12f,
                onValueChange = { onLaborHoursChange((round(it * 2.0) / 2.0).coerceIn(0.5, 12.0)) },
                sliderTag = "calc_slider_labor_hours"
            )

            // 3. Hourly labor cost
            CalculatorSliderRow(
                label = "Hourly labor cost",
                valueText = "$${String.format(Locale.US, "%.0f", hourlyLaborCost)}",
                value = hourlyLaborCost.toFloat().coerceIn(20f, 150f),
                valueRange = 20f..150f,
                onValueChange = { onHourlyLaborCostChange((round(it / 5.0) * 5.0).coerceIn(20.0, 150.0)) },
                sliderTag = "calc_slider_hourly_rate"
            )

            // 4. Additional expenses
            CalculatorSliderRow(
                label = "Additional expenses",
                valueText = "$${String.format(Locale.US, "%.0f", additionalExpenses)}",
                value = additionalExpenses.toFloat().coerceIn(0f, 500f),
                valueRange = 0f..500f,
                onValueChange = { onAdditionalExpensesChange((round(it / 5.0) * 5.0).coerceIn(0.0, 500.0)) },
                sliderTag = "calc_slider_additional_expenses"
            )

            // 5. Target gross margin
            CalculatorSliderRow(
                label = "Target gross margin",
                valueText = "${String.format(Locale.US, "%.0f", targetMarginPct)}%",
                value = targetMarginPct.toFloat().coerceIn(5f, 70f),
                valueRange = 5f..70f,
                onValueChange = { onTargetMarginPctChange(round(it.toDouble()).coerceIn(5.0, 70.0)) },
                sliderTag = "calc_slider_target_margin"
            )

            HorizontalDivider(color = CalcBorder, thickness = 1.dp)

            // 2x2 Financial Summary Readout
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Total job cost", style = MaterialTheme.typography.bodySmall, color = CalcMuted)
                    Text(
                        text = currency.format(calculation.totalJobCost),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        modifier = Modifier.testTag("calc_total_job_cost")
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Suggested selling price", style = MaterialTheme.typography.bodySmall, color = CalcMuted)
                    Text(
                        text = currency.format(calculation.suggestedSellingPrice),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = CalcEmerald,
                        modifier = Modifier.testTag("calc_suggested_selling_price")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Estimated gross profit", style = MaterialTheme.typography.bodySmall, color = CalcMuted)
                    Text(
                        text = currency.format(calculation.estimatedGrossProfit),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF38BDF8),
                        modifier = Modifier.testTag("calc_estimated_gross_profit")
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Gross margin", style = MaterialTheme.typography.bodySmall, color = CalcMuted)
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${String.format(Locale.US, "%.0f", calculation.achievedGrossMarginPercent)}%",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.testTag("calc_achieved_gross_margin")
                        )
                        Text(
                            text = "(+${String.format(Locale.US, "%.0f", calculation.markupPercent)}% markup)",
                            style = MaterialTheme.typography.labelSmall,
                            color = CalcMuted,
                            modifier = Modifier.padding(bottom = 3.dp)
                        )
                    }
                }
            }

            Text(
                text = "Excludes taxes and any overhead not entered above.",
                style = MaterialTheme.typography.labelSmall,
                color = CalcMuted
            )
        }
    }
}

@Composable
private fun CalculatorSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    sliderTag: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFE5E7EB)
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color(0xFF38BDF8),
                inactiveTrackColor = Color(0xFF2D333B)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(sliderTag)
        )
    }
}
