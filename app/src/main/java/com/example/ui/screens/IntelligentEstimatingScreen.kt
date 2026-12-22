package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.Customer
import com.example.data.model.EstimateApprovalStatus
import com.example.data.model.EstimateLineItem
import com.example.data.model.PartReservationStatus
import com.example.data.model.PoolEquipment
import com.example.data.model.RepairEstimateBreakdown
import com.example.data.model.SupplierCatalogItem
import com.example.data.model.WorkOrder
import com.example.ui.MainViewModel
import com.example.ui.components.BrandedProposalPreviewDialog
import com.example.ui.components.DigitalSignaturePad
import com.example.ui.components.EstimatingPortfolioScorecardCard
import com.example.ui.components.JobActualProfitabilityDialog
import com.example.ui.components.RepairEstimateCalculatorCard
import com.example.util.EquipmentProfileEngine
import com.example.util.IntelligentEstimatingEngine
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

/**
 * Dedicated Full-Screen Intelligent Estimating Workspace:
 * - Tab 0: Create Estimate (Interactive Repair Estimate Calculator front-and-center, customer & equipment
 *   linker, supplier pricing & live inventory reservations, branded proposals, digital signatures, dispatch & invoicing)
 * - Tab 1: Active Estimates & Proposals pipeline (edit in calculator, preview proposal, convert to WO, log actuals, bill)
 * - Tab 2: Actual vs. Estimated Profitability scorecard & configurable tenant margin/proposal defaults
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IntelligentEstimatingScreen(
    viewModel: MainViewModel,
    hasAdminAccess: Boolean,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onNavigateBack() }
    val context = LocalContext.current
    val currency = remember { NumberFormat.getCurrencyInstance(Locale.US) }

    val allCustomers by viewModel.visibleCustomers.collectAsStateWithLifecycle()
    val allEquipment by viewModel.allPoolEquipment.collectAsStateWithLifecycle()
    val inventory by viewModel.chemicalInventory.collectAsStateWithLifecycle()
    val allTechs by viewModel.allTechnicians.collectAsStateWithLifecycle()
    val currentTech by viewModel.currentTechnician.collectAsStateWithLifecycle()
    val allWorkOrders by viewModel.allWorkOrders.collectAsStateWithLifecycle()
    val allInvoices by viewModel.allInvoices.collectAsStateWithLifecycle()
    val biConfig by viewModel.biFinancialConfig.collectAsStateWithLifecycle()
    val emailConfig by viewModel.emailConfig.collectAsStateWithLifecycle()
    val estimatingSettings by viewModel.estimatingSettings.collectAsStateWithLifecycle()
    val activeBranding by viewModel.activeBranding.collectAsStateWithLifecycle()
    val launchRequest by viewModel.estimatorPageRequest.collectAsStateWithLifecycle()

    val activeTechs = remember(allTechs) { allTechs.filter { it.isActive } }
    val estimatedOrders = remember(allWorkOrders) {
        allWorkOrders
            .filter { it.estimateBreakdown != null && !it.status.equals("ARCHIVED", ignoreCase = true) }
            .sortedByDescending { it.lastModified }
    }
    val portfolioSummary = remember(allWorkOrders, allInvoices) {
        IntelligentEstimatingEngine.calculatePortfolioVariance(allWorkOrders, allInvoices)
    }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var editingWorkOrder by remember { mutableStateOf<WorkOrder?>(null) }

    // Form state for Tab 0 (defaults to the exact interactive Repair Estimate Calculator benchmark)
    var selectedCustomerId by remember { mutableStateOf(allCustomers.firstOrNull()?.id.orEmpty()) }
    var selectedEquipmentId by remember { mutableStateOf("") }
    var showCustomerMenu by remember { mutableStateOf(false) }

    var category by remember { mutableStateOf("Pump / Motor Repair") }
    var priority by remember { mutableStateOf("High") }
    var assignedInstaller by remember { mutableStateOf(currentTech.name.ifBlank { "Robert Offenbacker" }) }
    var scheduledDate by remember { mutableStateOf("") }
    var scopeNotes by remember { mutableStateOf("") }

    var lineItems by remember { mutableStateOf<List<EstimateLineItem>>(emptyList()) }
    var catalogSearch by remember { mutableStateOf("") }
    var supplierFilter by remember { mutableStateOf("ALL") }
    var showSupplierPicker by remember { mutableStateOf(false) }
    var showAddCustomSkuForm by remember { mutableStateOf(false) }
    var customSkuName by remember { mutableStateOf("") }
    var customSkuCode by remember { mutableStateOf("") }
    var customSkuSupplier by remember { mutableStateOf("SCP Distributors") }
    var customSkuCostStr by remember { mutableStateOf("") }
    var customSkuHoursStr by remember { mutableStateOf("1.5") }

    var partsCost by remember { mutableDoubleStateOf(IntelligentEstimatingEngine.DEFAULT_PARTS_COST) }
    var laborHours by remember { mutableDoubleStateOf(IntelligentEstimatingEngine.DEFAULT_LABOR_HOURS) }
    var hourlyLaborCost by remember {
        mutableDoubleStateOf(
            biConfig.laborBurdenConfig.fullyBurdenedHourlyRate
                .takeIf { it in 20.0..150.0 }
                ?: IntelligentEstimatingEngine.DEFAULT_HOURLY_LABOR_COST
        )
    }
    var additionalExpenses by remember { mutableDoubleStateOf(IntelligentEstimatingEngine.DEFAULT_ADDITIONAL_EXPENSES) }
    var targetMarginPct by remember { mutableDoubleStateOf(IntelligentEstimatingEngine.DEFAULT_TARGET_MARGIN_PERCENT) }

    var activeEstimateId by remember { mutableStateOf("est_${System.currentTimeMillis()}") }
    var proposalNumber by remember { mutableStateOf(IntelligentEstimatingEngine.generateProposalNumber(activeEstimateId)) }
    var proposalValidUntilDate by remember {
        mutableStateOf(IntelligentEstimatingEngine.defaultValidUntilDate(estimatingSettings.defaultProposalValidDays))
    }
    var warrantyTerms by remember { mutableStateOf(estimatingSettings.defaultWarrantyTerms) }
    var depositPercent by remember { mutableIntStateOf(estimatingSettings.defaultDepositPercent.coerceIn(10, 100)) }

    var captureSignatureOnSite by remember { mutableStateOf(false) }
    var signerName by remember { mutableStateOf("") }
    var signatureStrokeData by remember { mutableStateOf("") }
    var customerAuthorizedTerms by remember { mutableStateOf(true) }
    var reserveEquipmentNow by remember { mutableStateOf(true) }
    var warehouseLocation by remember { mutableStateOf("Main Depot") }
    var sendEmailToCustomer by remember { mutableStateOf(true) }
    var userToggledSendEmail by remember { mutableStateOf(false) }
    LaunchedEffect(emailConfig.isConfiguredForDirectSend) {
        if (!userToggledSendEmail) {
            sendEmailToCustomer = emailConfig.isConfiguredForDirectSend
        }
    }
    var invoiceMode by remember { mutableStateOf("NONE") }

    // Pipeline & dialog overlays
    var pipelineFilter by remember { mutableStateOf("ALL") }
    var proposalPreviewPair by remember { mutableStateOf<Pair<WorkOrder, RepairEstimateBreakdown>?>(null) }
    var actualsDialogWorkOrder by remember { mutableStateOf<WorkOrder?>(null) }

    fun loadWorkOrderIntoBuilder(wo: WorkOrder?, custOverride: Customer? = null, equipOverride: PoolEquipment? = null) {
        editingWorkOrder = wo
        val eb = wo?.estimateBreakdown
        val resolvedCustomer = custOverride
            ?: wo?.customerId?.let { cid -> allCustomers.firstOrNull { it.id == cid } }
            ?: allCustomers.firstOrNull()
        selectedCustomerId = resolvedCustomer?.id.orEmpty()
        val custEquips = if (resolvedCustomer == null) emptyList() else allEquipment.filter { it.customerId == resolvedCustomer.id }
        val resolvedEquip = equipOverride
            ?: eb?.equipmentId?.let { eid -> custEquips.firstOrNull { it.id == eid } }
            ?: wo?.equipmentId?.let { eid -> custEquips.firstOrNull { it.id == eid } }
            ?: custEquips.firstOrNull()
        selectedEquipmentId = resolvedEquip?.id.orEmpty()

        category = wo?.category?.takeIf { it.isNotBlank() }
            ?: resolvedEquip?.let { WorkOrder.suggestCategoryForEquipment(it.category) }
            ?: "Pump / Motor Repair"
        priority = wo?.priority?.takeIf { it.isNotBlank() } ?: "High"
        assignedInstaller = eb?.assignedInstaller?.takeIf { it.isNotBlank() }
            ?: wo?.assignedTechnician?.takeIf { it.isNotBlank() }
            ?: resolvedCustomer?.assignedTechnician?.takeIf { it.isNotBlank() }
            ?: currentTech.name.ifBlank { "Robert Offenbacker" }
        scheduledDate = eb?.scheduledInstallDate?.takeIf { it.isNotBlank() } ?: wo?.scheduledDate.orEmpty()
        scopeNotes = wo?.notes?.lines()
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

        lineItems = eb?.lineItems ?: emptyList()
        partsCost = eb?.equipmentAndPartsCost ?: IntelligentEstimatingEngine.DEFAULT_PARTS_COST
        laborHours = eb?.installationLaborHours ?: IntelligentEstimatingEngine.DEFAULT_LABOR_HOURS
        hourlyLaborCost = eb?.hourlyLaborCost
            ?: biConfig.laborBurdenConfig.fullyBurdenedHourlyRate.takeIf { it in 20.0..150.0 }
            ?: IntelligentEstimatingEngine.DEFAULT_HOURLY_LABOR_COST
        additionalExpenses = eb?.additionalExpenses ?: IntelligentEstimatingEngine.DEFAULT_ADDITIONAL_EXPENSES
        targetMarginPct = eb?.targetGrossMarginPercent
            ?: if (wo == null) IntelligentEstimatingEngine.DEFAULT_TARGET_MARGIN_PERCENT else estimatingSettings.marginForCategory(category)

        val now = System.currentTimeMillis()
        activeEstimateId = eb?.estimateId?.takeIf { it.isNotBlank() } ?: "est_$now"
        proposalNumber = eb?.proposalNumber?.takeIf { it.isNotBlank() }
            ?: IntelligentEstimatingEngine.generateProposalNumber(activeEstimateId, eb?.createdAtMillis ?: now)
        proposalValidUntilDate = eb?.proposalValidUntilDate?.takeIf { it.isNotBlank() }
            ?: IntelligentEstimatingEngine.defaultValidUntilDate(estimatingSettings.defaultProposalValidDays, eb?.createdAtMillis ?: now)
        warrantyTerms = eb?.warrantyTerms?.takeIf { it.isNotBlank() } ?: estimatingSettings.defaultWarrantyTerms
        depositPercent = (eb?.depositPercent ?: estimatingSettings.defaultDepositPercent).coerceIn(10, 100)

        captureSignatureOnSite = eb?.hasDigitalSignature == true
        signerName = eb?.signedByName?.takeIf { it.isNotBlank() } ?: resolvedCustomer?.name.orEmpty()
        signatureStrokeData = eb?.signatureStrokeData.orEmpty()
        reserveEquipmentNow = eb?.equipmentReserved ?: true
        warehouseLocation = eb?.reservedWarehouseLocation?.ifBlank { "Main Depot" } ?: "Main Depot"
        invoiceMode = "NONE"
        selectedTab = 0
    }

    // Consume incoming pre-seeded request if navigated from Customer/Equipment/Repair
    LaunchedEffect(launchRequest) {
        val req = launchRequest ?: return@LaunchedEffect
        loadWorkOrderIntoBuilder(
            wo = req.existingWorkOrder,
            custOverride = req.customer,
            equipOverride = req.equipment
        )
        viewModel.clearEstimatePageRequest()
    }

    // Ensure valid initial customer once list loads
    LaunchedEffect(allCustomers) {
        if (selectedCustomerId.isBlank() && allCustomers.isNotEmpty()) {
            selectedCustomerId = allCustomers.first().id
            signerName = allCustomers.first().name
        }
    }

    val selectedCustomer = remember(selectedCustomerId, allCustomers) {
        allCustomers.firstOrNull { it.id == selectedCustomerId } ?: allCustomers.firstOrNull()
    }
    val customerEquipment = remember(selectedCustomer?.id, allEquipment) {
        if (selectedCustomer == null) emptyList() else allEquipment.filter { it.customerId == selectedCustomer.id }
    }
    val selectedEquipment = remember(selectedEquipmentId, customerEquipment) {
        customerEquipment.firstOrNull { it.id == selectedEquipmentId }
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

    fun syncPartsCostFromLines(updated: List<EstimateLineItem>) {
        lineItems = updated
        if (updated.isNotEmpty()) {
            partsCost = IntelligentEstimatingEngine.roundCents(updated.sumOf { it.lineCost })
        }
    }

    fun buildCurrentBreakdown(nowMillis: Long): RepairEstimateBreakdown {
        val existingBreakdown = editingWorkOrder?.estimateBreakdown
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
                workOrderId = editingWorkOrder?.id ?: activeEstimateId,
                customerId = selectedCustomer?.id.orEmpty(),
                signerName = effectiveSigner,
                signedAtMillis = effectiveSignedAt ?: nowMillis
            )
        } else {
            existingBreakdown?.signatureVerificationDigest.orEmpty()
        }
        return RepairEstimateBreakdown(
            estimateId = activeEstimateId,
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
            proposalNumber = proposalNumber.trim().ifBlank { IntelligentEstimatingEngine.generateProposalNumber(activeEstimateId, nowMillis) },
            proposalValidUntilDate = proposalValidUntilDate.trim().ifBlank {
                IntelligentEstimatingEngine.defaultValidUntilDate(estimatingSettings.defaultProposalValidDays, nowMillis)
            },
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("intelligent_estimating_screen")
    ) {
        // Branded Page Header Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF0A1F44), Color(0xFF0E4A7B), Color(0xFF0284C7))
                    )
                )
                .padding(horizontal = 12.dp, vertical = 12.dp)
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
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("estimating_page_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.16f),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Calculate,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Intelligent Estimating",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${estimatedOrders.size} estimates • ${currency.format(portfolioSummary.totalEstimatedPipelineValue)} pipeline",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFBAE6FD),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (editingWorkOrder != null) {
                    TextButton(
                        onClick = { loadWorkOrderIntoBuilder(null) },
                        modifier = Modifier.testTag("estimating_page_reset_btn")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 3-Tab Workspace Switcher
        val tabs = listOf(
            if (editingWorkOrder != null) "Edit Estimate" else "Create Estimate",
            "Estimates (${estimatedOrders.size})",
            if (hasAdminAccess) "Profit & Margins" else "Profitability"
        )
        TabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = {
                        Text(
                            text = title,
                            fontWeight = if (selectedTab == index) FontWeight.ExtraBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.testTag("estimating_page_tab_$index")
                )
            }
        }

        // Centered Responsive Content Container
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    // 1. HERO INTERACTIVE REPAIR ESTIMATE CALCULATOR (Immediate visual match to user prototype!)
                    item(key = "est_hero_calculator") {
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
                    }

                    // 1b. Configurable Margin Target Presets
                    item(key = "est_margin_presets") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                                        Text("Target Margin Presets", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
                                        Text(
                                            text = "$category default: ${estimatingSettings.marginForCategory(category).toInt()}% GM",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (hasAdminAccess) {
                                        OutlinedButton(
                                            onClick = {
                                                val updatedCats = estimatingSettings.categoryTargetMargins.toMutableMap()
                                                updatedCats[category] = targetMarginPct
                                                viewModel.updateEstimatingSettings(
                                                    estimatingSettings.copy(
                                                        defaultTargetGrossMarginPercent = targetMarginPct,
                                                        categoryTargetMargins = updatedCats,
                                                        defaultDepositPercent = depositPercent,
                                                        defaultWarrantyTerms = warrantyTerms.trim().ifBlank { estimatingSettings.defaultWarrantyTerms }
                                                    )
                                                )
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .heightIn(min = 40.dp)
                                                .testTag("est_page_save_margin_btn")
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
                                            selected = abs(targetMarginPct - pct) < 0.5,
                                            onClick = { targetMarginPct = pct },
                                            label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                            modifier = Modifier.testTag("est_page_margin_${pct.toInt()}")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 2. Customer & Pool Equipment Link
                    item(key = "est_customer_equipment") {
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
                                        Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        Text("Customer & Equipment Asset", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                                    }
                                    Box {
                                        TextButton(
                                            onClick = { showCustomerMenu = true },
                                            modifier = Modifier.testTag("est_page_customer_picker")
                                        ) {
                                            Text(
                                                text = selectedCustomer?.name ?: "Select Customer",
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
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
                                                        val firstEq = allEquipment.firstOrNull { it.customerId == cust.id }
                                                        selectedEquipmentId = firstEq?.id.orEmpty()
                                                        showCustomerMenu = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                if (customerEquipment.isNotEmpty()) {
                                    Text(
                                        text = "Pool Pad Equipment:",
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
                                                leadingIcon = { Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                            )
                                        }
                                    }
                                }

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
                    }

                    // 3. Supplier Pricing & Live Inventory Catalog
                    item(key = "est_supplier_parts") {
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
                                            text = "Supplier Parts (${lineItems.size})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = { showSupplierPicker = !showSupplierPicker },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("est_page_toggle_catalog_btn")
                                    ) {
                                        Icon(if (showSupplierPicker) Icons.Default.Close else Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (showSupplierPicker) "Hide" else "Browse Parts",
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }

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
                                                        Text(item.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                        Text(
                                                            text = "${item.supplierName} • ${item.sku.ifBlank { "Part" }} • ${currency.format(item.unitCost)} ea",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        IconButton(
                                                            onClick = {
                                                                val updated = lineItems.toMutableList()
                                                                updated[idx] = item.copy(quantity = (item.quantity - 1).coerceAtLeast(1))
                                                                syncPartsCostFromLines(updated)
                                                            },
                                                            modifier = Modifier.size(34.dp)
                                                        ) { Icon(Icons.Default.Remove, contentDescription = "Decrease qty", modifier = Modifier.size(16.dp)) }
                                                        Text("${item.quantity}", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                                                        IconButton(
                                                            onClick = {
                                                                val updated = lineItems.toMutableList()
                                                                updated[idx] = item.copy(quantity = item.quantity + 1)
                                                                syncPartsCostFromLines(updated)
                                                            },
                                                            modifier = Modifier.size(34.dp)
                                                        ) { Icon(Icons.Default.Add, contentDescription = "Increase qty", modifier = Modifier.size(16.dp)) }
                                                        IconButton(
                                                            onClick = { syncPartsCostFromLines(lineItems.filterIndexed { i, _ -> i != idx }) },
                                                            modifier = Modifier.size(34.dp)
                                                        ) {
                                                            Icon(Icons.Default.Delete, contentDescription = "Remove item", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                if (showSupplierPicker) {
                                    OutlinedTextField(
                                        value = catalogSearch,
                                        onValueChange = { catalogSearch = it },
                                        placeholder = { Text("Search pump, motor, seal, Pentair, Hayward, SKU…", fontSize = 12.sp) },
                                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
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
                                                label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                                            )
                                        }
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                        TextButton(onClick = { showAddCustomSkuForm = !showAddCustomSkuForm }) {
                                            Icon(if (showAddCustomSkuForm) Icons.Default.Close else Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(if (showAddCustomSkuForm) "Hide Custom SKU" else "Add Custom Supplier SKU", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    if (showAddCustomSkuForm) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedTextField(
                                                    value = customSkuName,
                                                    onValueChange = { customSkuName = it },
                                                    label = { Text("Part / Equipment Name") },
                                                    singleLine = true,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    OutlinedTextField(value = customSkuCode, onValueChange = { customSkuCode = it }, label = { Text("SKU #") }, singleLine = true, modifier = Modifier.weight(1f))
                                                    OutlinedTextField(value = customSkuSupplier, onValueChange = { customSkuSupplier = it }, label = { Text("Supplier") }, singleLine = true, modifier = Modifier.weight(1f))
                                                }
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    OutlinedTextField(value = customSkuCostStr, onValueChange = { customSkuCostStr = it }, label = { Text("Wholesale ($)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                                                    OutlinedTextField(value = customSkuHoursStr, onValueChange = { customSkuHoursStr = it }, label = { Text("Labor (h)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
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
                                                            viewModel.addCustomSupplierCatalogItem(newSku)
                                                            syncPartsCostFromLines(
                                                                lineItems + EstimateLineItem(
                                                                    id = "line_$now",
                                                                    title = newSku.name,
                                                                    sku = newSku.sku,
                                                                    supplierName = newSku.supplierName,
                                                                    quantity = 1,
                                                                    unitCost = newSku.wholesaleCost,
                                                                    reservationStatus = PartReservationStatus.NOT_RESERVED
                                                                )
                                                            )
                                                            customSkuName = ""
                                                            customSkuCode = ""
                                                            customSkuCostStr = ""
                                                            showAddCustomSkuForm = false
                                                        }
                                                    },
                                                    enabled = customSkuName.isNotBlank() && (customSkuCostStr.toDoubleOrNull() ?: 0.0) > 0.0,
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                                ) {
                                                    Text("Save Supplier SKU & Add to Estimate", fontWeight = FontWeight.Bold)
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
                                                border = BorderStroke(1.dp, if (rec.isInStock) Color(0xFF10B981).copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant),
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
                                                        Text(catItem.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                        Text(
                                                            text = "${currency.format(catItem.wholesaleCost)} • ${catItem.typicalLaborHours}h • ${catItem.supplierName}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        Text(
                                                            text = if (rec.isInStock) "✓ In Stock (${rec.inStockQuantity.toInt()} @ ${rec.stockLocation})" else "Lead time: ${if (catItem.leadTimeDays == 0) "Same-day pickup" else "${catItem.leadTimeDays}d"}",
                                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                            color = if (rec.isInStock) Color(0xFF059669) else MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    OutlinedButton(
                                                        onClick = {
                                                            val newItem = IntelligentEstimatingEngine.toLineItem(rec, quantity = 1)
                                                            syncPartsCostFromLines(lineItems + newItem)
                                                            if (lineItems.size == 1) laborHours = catItem.typicalLaborHours
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier.heightIn(min = 40.dp)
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
                    }

                    // 4. Equipment Reservation & Dispatch Schedule
                    item(key = "est_dispatch_schedule") {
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
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    Text("Reserve Equipment & Schedule Install", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                                }

                                OutlinedTextField(
                                    value = scopeNotes,
                                    onValueChange = { scopeNotes = it },
                                    label = { Text("Diagnostic Findings & Installation Scope") },
                                    placeholder = { Text("e.g., Failing pump bearings & leaking shaft seal; replace pump and pressure test.") },
                                    minLines = 2,
                                    maxLines = 4,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (reserveEquipmentNow) Color(0xFF059669).copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, if (reserveEquipmentNow) Color(0xFF10B981).copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Reserve Required Equipment & Parts", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                            Text("Holds warehouse/truck stock or logs supplier order upon save", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Switch(checked = reserveEquipmentNow, onCheckedChange = { reserveEquipmentNow = it })
                                    }
                                }

                                val quickDates = remember {
                                    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                                    val cal = Calendar.getInstance()
                                    cal.add(Calendar.DAY_OF_YEAR, 1); val tomorrow = fmt.format(cal.time)
                                    cal.add(Calendar.DAY_OF_YEAR, 1); val plus2 = fmt.format(cal.time)
                                    cal.add(Calendar.DAY_OF_YEAR, 3); val plus5 = fmt.format(cal.time)
                                    listOf("Tomorrow" to tomorrow, "+2 Days" to plus2, "+5 Days" to plus5)
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    quickDates.forEach { (label, iso) ->
                                        FilterChip(
                                            selected = scheduledDate == iso,
                                            onClick = { scheduledDate = if (scheduledDate == iso) "" else iso },
                                            label = { Text("$label ($iso)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                                        )
                                    }
                                }

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(value = scheduledDate, onValueChange = { scheduledDate = it }, label = { Text("Install Date") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
                                    OutlinedTextField(value = warehouseLocation, onValueChange = { warehouseLocation = it }, label = { Text("Depot / Truck") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(0.9f))
                                }

                                val techNames = remember(activeTechs, assignedInstaller) {
                                    (activeTechs.map { it.name } + assignedInstaller).filter { it.isNotBlank() }.distinct()
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    techNames.forEach { tech ->
                                        FilterChip(selected = assignedInstaller == tech, onClick = { assignedInstaller = tech }, label = { Text(tech.substringBefore(' '), fontSize = 11.sp) })
                                    }
                                    WorkOrder.PRIORITIES.forEach { p ->
                                        FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(p, fontSize = 11.sp, fontWeight = FontWeight.Bold) })
                                    }
                                }
                            }
                        }
                    }

                    // 5. Branded Proposal, Digital Signature & Invoicing + Save CTA
                    item(key = "est_proposal_signature_submit") {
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
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.Verified, contentDescription = null, tint = Color(0xFF059669), modifier = Modifier.size(18.dp))
                                    Text("Branded Proposal, Approval & Invoicing", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                                }

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(value = proposalNumber, onValueChange = { proposalNumber = it }, label = { Text("Proposal #") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
                                    OutlinedTextField(value = proposalValidUntilDate, onValueChange = { proposalValidUntilDate = it }, label = { Text("Valid Until") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
                                }
                                OutlinedTextField(
                                    value = warrantyTerms,
                                    onValueChange = { warrantyTerms = it },
                                    label = { Text("Warranty Terms") },
                                    minLines = 1,
                                    maxLines = 2,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedButton(
                                    onClick = {
                                        val cust = selectedCustomer ?: return@OutlinedButton
                                        val now = System.currentTimeMillis()
                                        val previewBreakdown = buildCurrentBreakdown(now)
                                        val previewWo = (editingWorkOrder ?: WorkOrder(
                                            id = "wo_preview_$now",
                                            customerId = cust.id,
                                            customerName = cust.name,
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
                                            estimateBreakdown = previewBreakdown
                                        )
                                        proposalPreviewPair = previewWo to previewBreakdown
                                    },
                                    enabled = selectedCustomer != null,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("est_page_preview_proposal_btn")
                                ) {
                                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Preview Branded Customer Proposal & Export HTML", fontWeight = FontWeight.Bold)
                                }

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = !captureSignatureOnSite,
                                        onClick = { captureSignatureOnSite = false },
                                        label = { Text("Send to Portal / Email", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                                    )
                                    FilterChip(
                                        selected = captureSignatureOnSite,
                                        onClick = { captureSignatureOnSite = true },
                                        label = { Text("Sign On-Site Now", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                                    )
                                }

                                if (captureSignatureOnSite) {
                                    OutlinedTextField(
                                        value = signerName,
                                        onValueChange = { signerName = it },
                                        label = { Text("Customer Full Name (Signer)") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    DigitalSignaturePad(
                                        signatureStrokeData = signatureStrokeData,
                                        onSignatureChanged = { signatureStrokeData = it }
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(checked = customerAuthorizedTerms, onCheckedChange = { customerAuthorizedTerms = it })
                                        Text(
                                            text = "Customer authorizes ${currency.format(calc.suggestedSellingPrice)} estimate & equipment order.",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Default.Email, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                        Text("Email branded proposal to customer", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    }
                                    Switch(
                                        checked = sendEmailToCustomer,
                                        onCheckedChange = {
                                            userToggledSendEmail = true
                                            sendEmailToCustomer = it
                                        }
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                    listOf(25, 50, 75, 100).forEach { pct ->
                                        FilterChip(selected = depositPercent == pct, onClick = { depositPercent = pct }, label = { Text("$pct% Dep", fontSize = 11.sp, fontWeight = FontWeight.Bold) })
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        "NONE" to "Invoice After Install",
                                        "DEPOSIT" to "$depositPercent% Deposit (${currency.format(IntelligentEstimatingEngine.roundCents(calc.suggestedSellingPrice * (depositPercent / 100.0)))})",
                                        "FULL" to "Full Invoice Now"
                                    ).forEach { (key, label) ->
                                        FilterChip(selected = invoiceMode == key, onClick = { invoiceMode = key }, label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) })
                                    }
                                }

                                val canSubmit = selectedCustomer != null && (!captureSignatureOnSite || (signerName.isNotBlank() && customerAuthorizedTerms))
                                Button(
                                    onClick = {
                                        val cust = selectedCustomer ?: return@Button
                                        val now = System.currentTimeMillis()
                                        val breakdown = buildCurrentBreakdown(now)
                                        viewModel.saveIntelligentEstimate(
                                            context = context,
                                            customer = cust,
                                            equipment = selectedEquipment,
                                            existingWorkOrder = editingWorkOrder,
                                            category = category,
                                            priority = priority,
                                            assignedInstaller = assignedInstaller,
                                            scheduledInstallDate = scheduledDate,
                                            scopeNotes = scopeNotes,
                                            breakdown = breakdown,
                                            reserveEquipmentNow = reserveEquipmentNow,
                                            sendEmailToCustomer = sendEmailToCustomer,
                                            createInvoiceMode = invoiceMode,
                                            onComplete = {
                                                editingWorkOrder = null
                                                selectedTab = 1
                                            }
                                        )
                                    },
                                    enabled = canSubmit,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (captureSignatureOnSite) Color(0xFF059669) else MaterialTheme.colorScheme.primary
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("est_page_save_estimate_btn")
                                ) {
                                    Icon(if (captureSignatureOnSite) Icons.Default.CheckCircle else Icons.Default.Calculate, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = when {
                                            captureSignatureOnSite && scheduledDate.isNotBlank() ->
                                                "Approve, Reserve & Schedule (${currency.format(calc.suggestedSellingPrice)})"
                                            captureSignatureOnSite ->
                                                "Approve & Save Estimate (${currency.format(calc.suggestedSellingPrice)})"
                                            else ->
                                                "Save & Send Estimate (${currency.format(calc.suggestedSellingPrice)})"
                                        },
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // TAB 1: ACTIVE ESTIMATES & PROPOSALS PIPELINE
                    item(key = "est_pipeline_filters") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "ALL" to "All (${estimatedOrders.size})",
                                "PENDING" to "Pending",
                                "APPROVED" to "Approved",
                                "CONVERTED" to "Work Order",
                                "INVOICED" to "Invoiced"
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = pipelineFilter == key,
                                    onClick = { pipelineFilter = key },
                                    label = { Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold) }
                                )
                            }
                        }
                    }

                    val filteredEstimates = estimatedOrders.filter { wo ->
                        val eb = wo.estimateBreakdown!!
                        when (pipelineFilter) {
                            "PENDING" -> eb.approvalStatus in listOf(EstimateApprovalStatus.DRAFT, EstimateApprovalStatus.SENT_TO_CUSTOMER)
                            "APPROVED" -> eb.approvalStatus in listOf(EstimateApprovalStatus.APPROVED, EstimateApprovalStatus.SCHEDULED) || eb.hasDigitalSignature
                            "CONVERTED" -> eb.isConvertedToWorkOrder || wo.status in listOf("SCHEDULED", "IN_PROGRESS", "COMPLETED", "BILLED")
                            "INVOICED" -> wo.status == "BILLED" || eb.linkedInvoiceId.isNotBlank() || eb.depositInvoiceId.isNotBlank()
                            else -> true
                        }
                    }

                    if (filteredEstimates.isEmpty()) {
                        item(key = "est_pipeline_empty") {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp).fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.Calculate, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
                                    Text("No Estimates in This View Yet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Use the Repair Estimate Calculator to build a quote with supplier parts, margin targets, and digital customer approval.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(onClick = { loadWorkOrderIntoBuilder(null) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                        Text("Create Estimate", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    } else {
                        items(filteredEstimates, key = { it.id }) { wo ->
                            val eb = wo.estimateBreakdown!!
                            val variance = remember(wo, allInvoices) {
                                IntelligentEstimatingEngine.calculateJobProfitabilityVariance(wo, allInvoices)
                            }
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth().testTag("estimate_pipeline_card_${wo.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(wo.customerName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                                            Text(
                                                text = "${wo.category}${if (eb.equipmentSummary.isNotBlank()) " • ${eb.equipmentSummary}" else ""}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (eb.proposalNumber.isNotBlank()) {
                                                Text(
                                                    text = "${eb.proposalNumber}${if (eb.proposalValidUntilDate.isNotBlank()) " • Valid thru ${eb.proposalValidUntilDate}" else ""}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = currency.format(eb.suggestedSellingPrice.takeIf { it > 0 } ?: wo.estimate),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Black,
                                                color = Color(0xFF059669)
                                            )
                                            Text(
                                                text = if (variance.hasRecordedActuals) {
                                                    "Act ${variance.actualGrossMarginPercent}% GM (${if (variance.marginVariancePoints >= 0) "+" else ""}${variance.marginVariancePoints}pp)"
                                                } else {
                                                    "${String.format(Locale.US, "%.0f", eb.achievedGrossMarginPercent)}% Est GM"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (variance.hasRecordedActuals && variance.marginVariancePoints < -1.0) Color(0xFFDC2626) else Color(0xFF059669)
                                            )
                                        }
                                    }

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        EstimateBadgePill(eb.approvalStatus.label, Color(0xFF0284C7))
                                        if (eb.hasDigitalSignature) EstimateBadgePill("Signed by ${eb.signedByName}", Color(0xFF059669))
                                        if (eb.equipmentReserved) EstimateBadgePill("Parts Reserved", Color(0xFF7C3AED))
                                        if (eb.isConvertedToWorkOrder) EstimateBadgePill("WO: ${wo.status}", Color(0xFF0F766E))
                                    }

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        OutlinedButton(
                                            onClick = { loadWorkOrderIntoBuilder(wo) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.heightIn(min = 40.dp)
                                        ) { Text("Edit", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }

                                        OutlinedButton(
                                            onClick = { proposalPreviewPair = wo to eb },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.heightIn(min = 40.dp)
                                        ) { Text("Proposal", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }

                                        if (!eb.isConvertedToWorkOrder && wo.status !in listOf("COMPLETED", "BILLED")) {
                                            Button(
                                                onClick = { viewModel.convertEstimateToWorkOrder(wo) },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.heightIn(min = 40.dp)
                                            ) { Text("Convert WO", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                                        }

                                        if (hasAdminAccess) {
                                            OutlinedButton(
                                                onClick = { actualsDialogWorkOrder = wo },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.heightIn(min = 40.dp)
                                            ) { Text(if (eb.hasRecordedActuals) "Variance" else "Actuals", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }

                                            if (wo.status != "BILLED") {
                                                OutlinedButton(
                                                    onClick = { viewModel.billWorkOrder(wo) },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.heightIn(min = 40.dp)
                                                ) {
                                                    Icon(Icons.Default.Receipt, contentDescription = null, modifier = Modifier.size(14.dp))
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text("Invoice", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    // TAB 2: PROFITABILITY SCORECARD & CONFIGURABLE MARGIN SETTINGS
                    item(key = "est_tab2_scorecard") {
                        EstimatingPortfolioScorecardCard(
                            summary = portfolioSummary,
                            onOpenNewEstimate = { loadWorkOrderIntoBuilder(null) },
                            onSelectJobVariance = { jv ->
                                actualsDialogWorkOrder = allWorkOrders.firstOrNull { it.id == jv.workOrderId }
                            }
                        )
                    }

                    if (hasAdminAccess) {
                        item(key = "est_tab2_margin_settings") {
                            var defaultGm by remember(estimatingSettings) {
                                mutableDoubleStateOf(estimatingSettings.defaultTargetGrossMarginPercent)
                            }
                            var defaultDep by remember(estimatingSettings) {
                                mutableIntStateOf(estimatingSettings.defaultDepositPercent)
                            }
                            var validDaysStr by remember(estimatingSettings) {
                                mutableStateOf(estimatingSettings.defaultProposalValidDays.toString())
                            }
                            var defaultWarranty by remember(estimatingSettings) {
                                mutableStateOf(estimatingSettings.defaultWarrantyTerms)
                            }
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Column {
                                            Text("Company Estimating Defaults", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                                            Text("Default gross margin targets, deposit schedule & proposal terms", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }

                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Default Target Gross Margin", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                        Text("${defaultGm.toInt()}%", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                                    }
                                    Slider(
                                        value = defaultGm.toFloat().coerceIn(10f, 70f),
                                        onValueChange = { defaultGm = round(it.toDouble()) },
                                        valueRange = 10f..70f
                                    )

                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                        listOf(25, 50, 75, 100).forEach { pct ->
                                            FilterChip(selected = defaultDep == pct, onClick = { defaultDep = pct }, label = { Text("$pct% Deposit", fontSize = 11.sp, fontWeight = FontWeight.Bold) })
                                        }
                                    }

                                    OutlinedTextField(
                                        value = validDaysStr,
                                        onValueChange = { validDaysStr = it.filter { c -> c.isDigit() } },
                                        label = { Text("Proposal Valid Days (e.g. 14 or 30)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = defaultWarranty,
                                        onValueChange = { defaultWarranty = it },
                                        label = { Text("Default Proposal Warranty Terms") },
                                        minLines = 2,
                                        maxLines = 3,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    Button(
                                        onClick = {
                                            viewModel.updateEstimatingSettings(
                                                estimatingSettings.copy(
                                                    defaultTargetGrossMarginPercent = defaultGm,
                                                    defaultDepositPercent = defaultDep,
                                                    defaultProposalValidDays = (validDaysStr.toIntOrNull() ?: 14).coerceIn(1, 90),
                                                    defaultWarrantyTerms = defaultWarranty.trim().ifBlank { estimatingSettings.defaultWarrantyTerms }
                                                )
                                            )
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("est_page_save_company_defaults_btn")
                                    ) {
                                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Save Company Estimating Defaults", fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    // Overlays
    proposalPreviewPair?.let { (wo, bd) ->
        val cust = allCustomers.firstOrNull { it.id == wo.customerId }
        BrandedProposalPreviewDialog(
            workOrder = wo,
            breakdown = bd,
            branding = activeBranding,
            customerAddress = cust?.address.orEmpty(),
            canSendEmailDirectly = emailConfig.isConfiguredForDirectSend,
            onDismiss = { proposalPreviewPair = null },
            onEmailProposal = if (allWorkOrders.any { it.id == wo.id }) {
                { viewModel.emailBrandedProposal(wo) }
            } else null
        )
    }

    actualsDialogWorkOrder?.let { wo ->
        JobActualProfitabilityDialog(
            workOrder = wo,
            invoices = allInvoices,
            onDismiss = { actualsDialogWorkOrder = null },
            onSaveActuals = { actParts, actHours, actHourly, actExpenses, actRev, actNotes ->
                viewModel.recordActualJobProfitability(
                    workOrder = wo,
                    actualPartsCost = actParts,
                    actualLaborHours = actHours,
                    actualHourlyLaborCost = actHourly,
                    actualAdditionalExpenses = actExpenses,
                    actualBilledRevenue = actRev,
                    actualCostNotes = actNotes
                )
                actualsDialogWorkOrder = null
            }
        )
    }
}

@Composable
private fun EstimateBadgePill(label: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.13f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}
